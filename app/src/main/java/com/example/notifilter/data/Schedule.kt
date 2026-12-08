package com.example.notifilter.data

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZonedDateTime

object Schedule {
    fun dayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    private fun usable(rule: Rule) = rule.enabled && rule.packages.isNotEmpty() && rule.days != 0

    /** 규칙이 지금 차단 중인지 */
    fun isActive(rule: Rule, now: LocalDateTime): Boolean {
        if (!usable(rule)) return false
        val m = now.hour * 60 + now.minute
        val today = rule.days and dayBit(now.dayOfWeek) != 0
        val yesterday = rule.days and dayBit(now.dayOfWeek.minus(1)) != 0
        val s = rule.startMinute
        val e = rule.endMinute
        return if (s < e) {
            today && m >= s && m < e
        } else {
            // 자정을 넘는 규칙 (s == e 이면 24시간)
            (today && m >= s) || (yesterday && m < e)
        }
    }

    fun activeRuleFor(pkg: String, rules: List<Rule>, now: LocalDateTime): Rule? =
        rules.firstOrNull { pkg in it.packages && isActive(it, now) }

    /** 지금 이후 가장 가까운 차단 종료 시각 */
    fun nextEnd(rules: List<Rule>, now: ZonedDateTime): ZonedDateTime? {
        var best: ZonedDateTime? = null
        for (r in rules) {
            if (!usable(r)) continue
            for (offset in -1L..7L) {
                val startDay = now.toLocalDate().plusDays(offset)
                if (r.days and dayBit(startDay.dayOfWeek) == 0) continue
                val endDay = if (r.endMinute <= r.startMinute) startDay.plusDays(1) else startDay
                val end = endDay.atTime(r.endMinute / 60, r.endMinute % 60).atZone(now.zone)
                if (end.isAfter(now) && (best == null || end.isBefore(best))) best = end
            }
        }
        return best
    }

    fun formatMinute(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

    fun formatRange(rule: Rule): String = when {
        rule.startMinute == rule.endMinute -> "${formatMinute(rule.startMinute)}부터 24시간"
        rule.endMinute < rule.startMinute ->
            "${formatMinute(rule.startMinute)} – 다음날 ${formatMinute(rule.endMinute)}"
        else -> "${formatMinute(rule.startMinute)} – ${formatMinute(rule.endMinute)}"
    }

    val DAY_NAMES = listOf("월", "화", "수", "목", "금", "토", "일")

    fun formatDays(days: Int): String = when (days) {
        Rule.ALL_DAYS -> "매일"
        Rule.WEEKDAYS -> "평일"
        Rule.WEEKEND -> "주말"
        0 -> "요일 없음"
        else -> DAY_NAMES.filterIndexed { i, _ -> days and (1 shl i) != 0 }.joinToString(" ")
    }
}
