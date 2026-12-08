package com.example.notifilter.service

import android.app.Notification
import android.service.notification.NotificationListenerService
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

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    override fun onListenerConnected() {
        scope.launch { Releaser.releaseDue(applicationContext) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        // 진행 중(음악 재생, 통화, 포그라운드 서비스 등) 알림은 건드리지 않는다
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0) return
        if (!sbn.isClearable) return

        val rule = Schedule.activeRuleFor(sbn.packageName, Repo.getRules(), LocalDateTime.now()) ?: return

        // 가능한 한 빨리 지운다
        cancelNotification(sbn.key)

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
}
