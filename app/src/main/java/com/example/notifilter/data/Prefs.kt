package com.example.notifilter.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object Prefs {
    private lateinit var sp: SharedPreferences
    private val _mode = MutableStateFlow(DeliveryMode.BATCH)
    private val _retention = MutableStateFlow(30)

    val modeFlow: StateFlow<DeliveryMode> get() = _mode
    val retentionFlow: StateFlow<Int> get() = _retention

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        _mode.value = runCatching {
            DeliveryMode.valueOf(sp.getString("delivery_mode", null) ?: "BATCH")
        }.getOrDefault(DeliveryMode.BATCH)
        _retention.value = sp.getInt("retention_days", 30)
    }

    var deliveryMode: DeliveryMode
        get() = _mode.value
        set(v) {
            sp.edit().putString("delivery_mode", v.name).apply()
            _mode.value = v
        }

    /** 히스토리 보관 기간(일). 0 = 무제한 */
    var retentionDays: Int
        get() = _retention.value
        set(v) {
            sp.edit().putInt("retention_days", v).apply()
            _retention.value = v
        }
}
