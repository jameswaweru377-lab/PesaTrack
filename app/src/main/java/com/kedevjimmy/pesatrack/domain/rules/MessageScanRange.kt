package com.kedevjimmy.pesatrack.domain.rules

import java.util.Calendar
import java.util.TimeZone

/** How far back a person asks the scan to read. */
enum class MessageScanRange(private val field: Int, private val back: Int) {
    WEEK(Calendar.DAY_OF_YEAR, 7), TWO_WEEKS(Calendar.DAY_OF_YEAR, 14), MONTH(Calendar.MONTH, 1), TWO_MONTHS(Calendar.MONTH, 2),
    THREE_MONTHS(Calendar.MONTH, 3), SIX_MONTHS(Calendar.MONTH, 6), YEAR(Calendar.YEAR, 1), ALL(Calendar.YEAR, 0);

    /** The start of that day, so a payment made earlier the same day is not missed. */
    fun startEpochMs(now: Long, zone: TimeZone): Long = if (this == ALL) 0L else Calendar.getInstance(zone).apply {
        timeInMillis = now
        add(field, -back)
        listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND).forEach { set(it, 0) }
    }.timeInMillis
}
