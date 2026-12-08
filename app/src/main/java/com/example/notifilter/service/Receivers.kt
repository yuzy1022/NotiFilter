package com.example.notifilter.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlin.concurrent.thread

private fun BroadcastReceiver.releaseInBackground(ctx: Context) {
    val pending = goAsync()
    val app = ctx.applicationContext
    thread {
        try {
            Releaser.releaseDue(app)
        } finally {
            pending.finish()
        }
    }
}

/** 차단 종료 시각 알람 */
class ReleaseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = releaseInBackground(context)
}

/** 재부팅, 앱 업데이트, 시간 변경 시 알람 재등록 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = releaseInBackground(context)
}
