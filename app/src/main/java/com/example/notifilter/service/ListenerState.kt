package com.example.notifilter.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 진단용: 마지막으로 받은 알림과 처리 결과 */
data class LastEvent(val pkg: String, val label: String, val time: Long, val result: String)

/** 알림 리스너가 실제로 시스템에 연결되어 있는지와 최근 처리 내역 */
object ListenerState {
    private val _connected = MutableStateFlow(false)
    private val _last = MutableStateFlow<LastEvent?>(null)

    val connected: StateFlow<Boolean> get() = _connected
    val lastEvent: StateFlow<LastEvent?> get() = _last

    fun setConnected(v: Boolean) {
        _connected.value = v
    }

    fun record(e: LastEvent) {
        _last.value = e
    }
}
