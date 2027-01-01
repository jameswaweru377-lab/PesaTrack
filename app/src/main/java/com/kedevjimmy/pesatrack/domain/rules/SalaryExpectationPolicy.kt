package com.kedevjimmy.pesatrack.domain.rules

import java.util.Calendar
import java.util.TimeZone

data class ExpectedPayWindow(
    val startEpochMs: Long,
    val endEpochMs: Long
)

/** A salary belongs to the window nearest to it, so one that comes late or early never skips a payday. */
object SalaryExpectationPolicy {
    /** The first window after the one [lastSalaryEpochMs] belongs to. */
    fun nextWindow(
        lastSalaryEpochMs: Long,
        payWindowStartDay: Int?,
        payWindowEndDay: Int?,
        timeZone: TimeZone = LedgerClock.zone
    ): ExpectedPayWindow? = nearest(lastSalaryEpochMs, payWindowStartDay, payWindowEndDay, 1, timeZone)

    /** The window [salaryEpochMs] belongs to. */
    fun windowOf(
        salaryEpochMs: Long,
        payWindowStartDay: Int?,
        payWindowEndDay: Int?,
        timeZone: TimeZone = LedgerClock.zone
    ): ExpectedPayWindow? = nearest(salaryEpochMs, payWindowStartDay, payWindowEndDay, 0, timeZone)

    private fun nearest(atMs: Long, startDay: Int?, endDay: Int?, monthsOn: Int, zone: TimeZone): ExpectedPayWindow? {
        if (startDay == null || endDay == null || startDay !in 1..31 || endDay !in 1..31) return null
        fun gap(window: ExpectedPayWindow) = maxOf(window.startEpochMs - atMs, atMs - window.endEpochMs, 0L)
        val month = (-1..1).minBy { gap(window(atMs, it, startDay, endDay, zone)) }
        return window(atMs, month + monthsOn, startDay, endDay, zone)
    }

    /** The window that starts [monthsOn] months from the month of [atMs]. A window such as 24 to 1 ends the month after. */
    private fun window(atMs: Long, monthsOn: Int, startDay: Int, endDay: Int, zone: TimeZone): ExpectedPayWindow {
        val day = Calendar.getInstance(zone).apply {
            timeInMillis = atMs
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, monthsOn)
        }
        fun Calendar.toDay(wanted: Int) = set(Calendar.DAY_OF_MONTH, minOf(wanted, getActualMaximum(Calendar.DAY_OF_MONTH)))
        day.toDay(startDay)
        val start = day.timeInMillis
        if (endDay < startDay) { day.set(Calendar.DAY_OF_MONTH, 1); day.add(Calendar.MONTH, 1) }
        day.toDay(endDay)
        day.add(Calendar.DAY_OF_MONTH, 1)
        return ExpectedPayWindow(start, day.timeInMillis - 1L)
    }
}
