package com.example.notifilter.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private class Db(ctx: Context) : SQLiteOpenHelper(ctx, "notifilter.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE rules(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                packages TEXT NOT NULL,
                start_min INTEGER NOT NULL,
                end_min INTEGER NOT NULL,
                days INTEGER NOT NULL,
                enabled INTEGER NOT NULL)"""
        )
        db.execSQL(
            """CREATE TABLE history(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                pkg TEXT NOT NULL,
                app_label TEXT NOT NULL,
                title TEXT,
                body TEXT,
                posted_at INTEGER NOT NULL,
                rule_id INTEGER NOT NULL,
                status TEXT NOT NULL,
                notif_key TEXT,
                released_at INTEGER)"""
        )
        db.execSQL("CREATE INDEX idx_history_status ON history(status)")
        db.execSQL("CREATE INDEX idx_history_key ON history(notif_key)")
        db.execSQL("CREATE INDEX idx_history_posted ON history(posted_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}

/** 규칙과 히스토리 저장소. 서비스와 UI가 같은 프로세스에서 공유한다. */
object Repo {
    private lateinit var db: Db
    private val rulesVersion = MutableStateFlow(0)
    private val historyVersion = MutableStateFlow(0)

    @Volatile
    private var rulesCache: List<Rule>? = null

    fun init(ctx: Context) {
        if (!::db.isInitialized) db = Db(ctx.applicationContext)
    }

    fun rulesFlow(): Flow<List<Rule>> = rulesVersion.map { getRules() }.flowOn(Dispatchers.IO)
    fun historyFlow(): Flow<List<HistoryItem>> = historyVersion.map { getHistory() }.flowOn(Dispatchers.IO)

    // ---------- 규칙 ----------

    @Synchronized
    fun getRules(): List<Rule> {
        rulesCache?.let { return it }
        val list = db.readableDatabase.rawQuery(
            "SELECT id,name,packages,start_min,end_min,days,enabled FROM rules ORDER BY id", null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Rule(
                            id = c.getLong(0),
                            name = c.getString(1),
                            packages = c.getString(2).split('\n').filter { it.isNotBlank() }.toSet(),
                            startMinute = c.getInt(3),
                            endMinute = c.getInt(4),
                            days = c.getInt(5),
                            enabled = c.getInt(6) != 0,
                        )
                    )
                }
            }
        }
        rulesCache = list
        return list
    }

    @Synchronized
    fun saveRule(rule: Rule): Long {
        val cv = ContentValues().apply {
            put("name", rule.name)
            put("packages", rule.packages.joinToString("\n"))
            put("start_min", rule.startMinute)
            put("end_min", rule.endMinute)
            put("days", rule.days)
            put("enabled", if (rule.enabled) 1 else 0)
        }
        val id = if (rule.id == 0L) {
            db.writableDatabase.insert("rules", null, cv)
        } else {
            db.writableDatabase.update("rules", cv, "id=?", arrayOf(rule.id.toString()))
            rule.id
        }
        rulesChanged()
        return id
    }

    @Synchronized
    fun setRuleEnabled(id: Long, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        db.writableDatabase.update("rules", cv, "id=?", arrayOf(id.toString()))
        rulesChanged()
    }

    @Synchronized
    fun deleteRule(id: Long) {
        db.writableDatabase.delete("rules", "id=?", arrayOf(id.toString()))
        rulesChanged()
    }

    private fun rulesChanged() {
        rulesCache = null
        rulesVersion.update { it + 1 }
    }

    // ---------- 히스토리 ----------

    private const val H_COLS = "id,pkg,app_label,title,body,posted_at,rule_id,status,notif_key,released_at"

    private fun Cursor.toHistory() = HistoryItem(
        id = getLong(0),
        packageName = getString(1),
        appLabel = getString(2),
        title = getString(3),
        text = getString(4),
        postedAt = getLong(5),
        ruleId = getLong(6),
        status = runCatching { HistoryStatus.valueOf(getString(7)) }.getOrDefault(HistoryStatus.DROPPED),
        notifKey = getString(8),
        releasedAt = if (isNull(9)) null else getLong(9),
    )

    private fun queryHistory(sql: String, args: Array<String>? = null): List<HistoryItem> =
        db.readableDatabase.rawQuery(sql, args).use { c ->
            buildList { while (c.moveToNext()) add(c.toHistory()) }
        }

    fun getHistory(limit: Int = 3000): List<HistoryItem> =
        queryHistory("SELECT $H_COLS FROM history ORDER BY posted_at DESC, id DESC LIMIT $limit")

    fun pending(): List<HistoryItem> =
        queryHistory("SELECT $H_COLS FROM history WHERE status='PENDING' ORDER BY posted_at, id")

    fun lastForKey(key: String): HistoryItem? =
        queryHistory("SELECT $H_COLS FROM history WHERE notif_key=? ORDER BY id DESC LIMIT 1", arrayOf(key))
            .firstOrNull()

    fun addHistory(h: HistoryItem): Long {
        val cv = ContentValues().apply {
            put("pkg", h.packageName)
            put("app_label", h.appLabel)
            put("title", h.title)
            put("body", h.text)
            put("posted_at", h.postedAt)
            put("rule_id", h.ruleId)
            put("status", h.status.name)
            put("notif_key", h.notifKey)
            if (h.releasedAt != null) put("released_at", h.releasedAt) else putNull("released_at")
        }
        val id = db.writableDatabase.insert("history", null, cv)
        historyChanged()
        return id
    }

    fun markDelivered(ids: List<Long>, at: Long) {
        if (ids.isEmpty()) return
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            ids.chunked(500).forEach { chunk ->
                w.execSQL(
                    "UPDATE history SET status='DELIVERED', released_at=? WHERE id IN (${chunk.joinToString(",")})",
                    arrayOf(at)
                )
            }
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        historyChanged()
    }

    fun deleteHistory(id: Long) {
        db.writableDatabase.delete("history", "id=?", arrayOf(id.toString()))
        historyChanged()
    }

    /** 보류 중인 항목은 남기고 나머지 히스토리를 지운다 */
    fun clearHistory() {
        db.writableDatabase.delete("history", "status != 'PENDING'", null)
        historyChanged()
    }

    fun pruneBefore(time: Long) {
        val n = db.writableDatabase.delete(
            "history", "posted_at < ? AND status != 'PENDING'", arrayOf(time.toString())
        )
        if (n > 0) historyChanged()
    }

    private fun historyChanged() = historyVersion.update { it + 1 }
}
