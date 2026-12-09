package com.example.notifilter.service

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.util.Log
import android.service.notification.StatusBarNotification
import com.example.notifilter.data.DeliveryMode
import com.example.notifilter.data.HistoryItem
import com.example.notifilter.data.HistoryStatus
import com.example.notifilter.data.Prefs
import com.example.notifilter.data.Repo
import com.example.notifilter.data.Schedule
import com.example.notifilter.ui.AppInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * 모든 알림을 받아보고, 차단 규칙에 걸린 앱의 알림을 즉시 지운 뒤 히스토리에 기록한다.
 */
class FilterListenerService : NotificationListenerService() {
    private companion object {
        const val TAG = "NotiFilter"
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    override fun onListenerConnected() {
        Log.i(TAG, "listener connected")
        ListenerState.setConnected(true)
        scope.launch { Releaser.releaseDue(applicationContext) }
    }

    override fun onListenerDisconnected() {
        Log.w(TAG, "listener disconnected, requesting rebind")
        ListenerState.setConnected(false)
        requestRebind(ComponentName(this, FilterListenerService::class.java))
    }

    override fun onDestroy() {
        ListenerState.setConnected(false)
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Log.d(TAG, "posted pkg=${sbn.packageName} key=${sbn.key} flags=${sbn.notification?.flags} clearable=${sbn.isClearable}")
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        // 진행 중(음악 재생, 통화, 포그라운드 서비스 등) 알림은 건드리지 않는다
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
            !sbn.isClearable
        ) {
            record(sbn.packageName, "진행 중 알림이라 차단 대상에서 제외")
            return
        }

        val rules = Repo.getRules()
        val rule = Schedule.activeRuleFor(sbn.packageName, rules, LocalDateTime.now())
        Log.d(TAG, "rules=${rules.size} matched=${rule?.id}")
        if (rule == null) {
            record(sbn.packageName, if (rules.any { sbn.packageName in it.packages }) "규칙은 있지만 지금은 차단 시간이 아님" else "이 앱에 대한 규칙 없음")
            return
        }
        // 가능한 한 빨리 지운다
        cancelNotification(sbn.key)
        record(sbn.packageName, "차단됨 (${rule.name.ifBlank { "규칙 #${rule.id}" }})")

        // 그룹 요약 알림은 내용이 중복이라 기록하지 않음
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = n.extras
        val title = (extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))?.toString()?.trim()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim()
        if (title.isNullOrEmpty() && text.isNullOrEmpty()) return

        val contentIntent = n.contentIntent
        val key = sbn.key
        val pkg = sbn.packageName
        val postedAt = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()

        scope.launch {
            // 같은 알림이 같은 내용으로 갱신되는 경우(진행률 등) 중복 기록하지 않음
            val last = Repo.lastForKey(key)
            if (last != null && last.title == title && last.text == text &&
                last.status != HistoryStatus.DELIVERED
            ) return@launch

            val status = if (Prefs.deliveryMode == DeliveryMode.BATCH) HistoryStatus.PENDING else HistoryStatus.DROPPED
            val id = Repo.addHistory(
                HistoryItem(
                    packageName = pkg,
                    appLabel = AppInfo.label(applicationContext, pkg),
                    title = title,
                    text = text,
                    postedAt = postedAt,
                    ruleId = rule.id,
                    status = status,
                    notifKey = key,
                )
            )
            if (contentIntent != null) Releaser.rememberIntent(id, contentIntent)
        }
    }

    private fun record(pkg: String, result: String) {
        ListenerState.record(LastEvent(pkg, AppInfo.label(applicationContext, pkg), System.currentTimeMillis(), result))
    }
}
