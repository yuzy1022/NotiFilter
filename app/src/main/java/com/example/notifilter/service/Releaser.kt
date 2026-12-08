package com.example.notifilter.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.notifilter.R
import com.example.notifilter.data.HistoryItem
import com.example.notifilter.data.Prefs
import com.example.notifilter.data.Repo
import com.example.notifilter.data.Schedule
import com.example.notifilter.ui.AppInfo
import com.example.notifilter.ui.MainActivity
import java.time.LocalDateTime

/**
 * 차단이 끝난 앱의 보류 알림을 한번에 다시 보낸다.
 */
object Releaser {
    const val CHANNEL_ID = "released"
    private const val MAX_CHILDREN_PER_APP = 20

    /** 원래 알림의 클릭 동작. 프로세스가 살아 있는 동안만 유지된다. */
    private val intents = object : LinkedHashMap<Long, PendingIntent>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, PendingIntent>?) = size > 300
    }

    fun rememberIntent(historyId: Long, pi: PendingIntent) = synchronized(intents) { intents[historyId] = pi }
    private fun takeIntent(historyId: Long): PendingIntent? = synchronized(intents) { intents.remove(historyId) }

    fun ensureChannel(ctx: Context) {
        val ch = NotificationChannel(
            CHANNEL_ID, "차단 해제 후 전달된 알림", NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "차단 시간 동안 쌓였던 알림을 차단이 끝났을 때 모아서 보여줍니다." }
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    /** 차단이 끝난 앱의 보류 알림을 보내고, 다음 차단 종료 알람을 예약한다. */
    @Synchronized
    fun releaseDue(ctx: Context) {
        prune()
        val rules = Repo.getRules()
        val now = LocalDateTime.now()
        val due = Repo.pending().filter { Schedule.activeRuleFor(it.packageName, rules, now) == null }
        deliver(ctx, due)
        ReleaseScheduler.schedule(ctx)
    }

    /** 차단 중이더라도 보류 알림을 지금 모두 받기 */
    @Synchronized
    fun releaseAllNow(ctx: Context) {
        deliver(ctx, Repo.pending())
    }

    private fun prune() {
        val days = Prefs.retentionDays
        if (days > 0) Repo.pruneBefore(System.currentTimeMillis() - days * 24L * 60 * 60 * 1000)
    }

    @SuppressLint("MissingPermission")
    private fun deliver(ctx: Context, items: List<HistoryItem>) {
        if (items.isEmpty()) return
        val nm = NotificationManagerCompat.from(ctx)
        // 알림 권한이 없으면 보내지 않고 보류 상태로 둔다 (권한을 켜면 다음 기회에 전달)
        if (!nm.areNotificationsEnabled()) return

        items.groupBy { it.packageName }.forEach { (pkg, list) ->
            val label = list.last().appLabel
            val largeIcon = AppInfo.bitmap(ctx, pkg)
            val groupKey = "released:$pkg"
            val single = list.size == 1

            list.takeLast(MAX_CHILDREN_PER_APP).forEach { item ->
                val b = NotificationCompat.Builder(ctx, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_filter)
                    .setLargeIcon(largeIcon)
                    .setContentTitle(item.title?.takeIf { it.isNotEmpty() } ?: label)
                    .setContentText(item.text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(item.text))
                    .setSubText(label)
                    .setWhen(item.postedAt)
                    .setShowWhen(true)
                    .setAutoCancel(true)
                    .setContentIntent(takeIntent(item.id) ?: launchIntent(ctx, pkg, item.id.toInt()))
                if (!single) {
                    b.setGroup(groupKey).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
                }
                nm.notify(childId(item), b.build())
            }

            if (!single) {
                val inbox = NotificationCompat.InboxStyle()
                    .setBigContentTitle("$label · 알림 ${list.size}개")
                list.takeLast(6).reversed().forEach { inbox.addLine(lineOf(it)) }
                if (list.size > 6) inbox.setSummaryText("외 ${list.size - 6}개")
                val summary = NotificationCompat.Builder(ctx, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_filter)
                    .setLargeIcon(largeIcon)
                    .setContentTitle("$label · 알림 ${list.size}개")
                    .setContentText("차단 시간 동안 쌓인 알림")
                    .setSubText(label)
                    .setStyle(inbox)
                    .setGroup(groupKey)
                    .setGroupSummary(true)
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
                    .setAutoCancel(true)
                    .setContentIntent(launchIntent(ctx, pkg, groupKey.hashCode()))
                    .build()
                nm.notify(groupKey.hashCode(), summary)
            }
        }
        Repo.markDelivered(items.map { it.id }, System.currentTimeMillis())
    }

    private fun childId(item: HistoryItem): Int = (item.id and 0x3FFFFFFF).toInt()

    private fun lineOf(item: HistoryItem): String = listOfNotNull(
        item.title?.takeIf { it.isNotEmpty() },
        item.text?.takeIf { it.isNotEmpty() },
    ).joinToString(": ")

    /** 원래 앱을 여는 인텐트. 런처가 없는 앱이면 이 앱의 히스토리를 연다. */
    fun launchIntent(ctx: Context, pkg: String, requestCode: Int): PendingIntent {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)
            ?: Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_HISTORY)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            ctx, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
