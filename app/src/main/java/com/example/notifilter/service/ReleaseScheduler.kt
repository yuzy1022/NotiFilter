package com.example.notifilter.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.notifilter.data.Repo
import com.example.notifilter.data.Schedule
import java.time.ZonedDateTime

/** 가장 가까운 차단 종료 시각에 ReleaseReceiver 가 깨어나도록 알람을 건다. */
object ReleaseScheduler {
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, ReleaseReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val next = Schedule.nextEnd(Repo.getRules(), ZonedDateTime.now())
        if (next == null) {
            am.cancel(pi)
            return
        }
        val at = next.toInstant().toEpochMilli() + 1_000
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            // 정확한 알람 권한이 없으면 시스템 사정에 따라 몇 분 늦게 전달될 수 있다
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}
