package com.example.notifilter.data

/** 차단 시간 동안 들어온 알림을 어떻게 처리할지 */
enum class DeliveryMode {
    /** 차단이 끝나는 순간 한번에 다시 보내기 */
    BATCH,

    /** 아예 보내지 않기 (히스토리에만 남김) */
    DROP,
}

enum class HistoryStatus {
    /** 차단되어 해제를 기다리는 중 */
    PENDING,

    /** 차단 해제 후 전달됨 */
    DELIVERED,

    /** 차단되고 전달하지 않음 */
    DROPPED,
}

/**
 * 차단 규칙.
 * - startMinute/endMinute: 0~1439 (자정 기준 분)
 * - end <= start 이면 다음날 end 까지 (start == end 이면 24시간)
 * - days: 비트마스크, bit0=월 ... bit6=일. 자정을 넘는 규칙은 "시작한 요일" 기준
 */
data class Rule(
    val id: Long = 0,
    val name: String = "",
    val packages: Set<String> = emptySet(),
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
    val days: Int = ALL_DAYS,
    val enabled: Boolean = true,
) {
    companion object {
        const val ALL_DAYS = 0b1111111
        const val WEEKDAYS = 0b0011111
        const val WEEKEND = 0b1100000
    }
}

data class HistoryItem(
    val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val title: String?,
    val text: String?,
    val postedAt: Long,
    val ruleId: Long,
    val status: HistoryStatus,
    val notifKey: String?,
    val releasedAt: Long? = null,
)
