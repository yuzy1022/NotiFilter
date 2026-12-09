package com.example.notifilter.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.notifilter.ui.Perms
import kotlin.concurrent.thread

private fun BroadcastReceiver.releaseInBackground(ctx: Context, rebind: Boolean = false) {
    val pending = goAsync()
    val app = ctx.applicationContext
    thread {
        try {
            if (rebind && Perms.listenerEnabled(app)) {
                // 재부팅/업데이트 직후 시스템이 리스너를 붙여주지 않는 기기가 있어 잠시 기다렸다가 직접 다시 연결한다
                Thread.sleep(2_000)
                if (!ListenerState.connected.value) Perms.rebindListener(app)
            }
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
    override fun onReceive(context: Context, intent: Intent) = releaseInBackground(
        context,
        rebind = intent.action in setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
        ),
    )
}
