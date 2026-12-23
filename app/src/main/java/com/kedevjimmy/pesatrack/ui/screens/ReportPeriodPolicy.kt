package com.kedevjimmy.pesatrack.ui.screens

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal enum class ReportPeriod(val label: String) {
    DAY("Day"), WEEK("Week"), MONTH("Month"), SIX_MONTHS("6 months"), YEAR("Year")
}

internal data class ReportPeriodRange(
    val startEpochMs: Long,
    val endExclusiveEpochMs: Long,
    val previousStartEpochMs: Long,
    val label: String
)

internal data class ReportTrendBucket(
    val startEpochMs: Long,
    val endExclusiveEpochMs: Long,
    val label: String
)

/** All windows use local calendar boundaries, including leap years and DST. */
internal fun reportPeriodRange(
    period: ReportPeriod,
    selectedEpochMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): ReportPeriodRange {
    val start = Calendar.getInstance(zone).apply {
        timeInMillis = selectedEpochMs
        when (period) {
            ReportPeriod.DAY -> Unit
            ReportPeriod.WEEK -> set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
            ReportPeriod.YEAR -> set(Calendar.DAY_OF_YEAR, 1)
            else -> set(Calendar.DAY_OF_MONTH, 1)
        }
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (period == ReportPeriod.SIX_MONTHS) add(Calendar.MONTH, -5)
    }
    val end = (start.clone() as Calendar).apply { addWindow(period, forward = true) }
    val previous = (start.clone() as Calendar).apply { addWindow(period, forward = false) }
    val format = when (period) {
        ReportPeriod.DAY -> "d MMM yyyy"
        ReportPeriod.WEEK -> "d MMM yyyy"
        ReportPeriod.MONTH -> "MMMM yyyy"
        ReportPeriod.SIX_MONTHS -> "MMM yyyy"
        ReportPeriod.YEAR -> "yyyy"
    }
    val formatter = SimpleDateFormat(format, Locale.getDefault()).apply { timeZone = zone }
    val label = if (period == ReportPeriod.SIX_MONTHS) {
        formatter.format(Date(start.timeInMillis)) + " – " +
            formatter.format((start.clone() as Calendar).apply { add(Calendar.MONTH, 5) }.time)
    } else {
        formatter.format(Date(start.timeInMillis))
    }
    return ReportPeriodRange(start.timeInMillis, end.timeInMillis, previous.timeInMillis, label)
}

private fun Calendar.addWindow(period: ReportPeriod, forward: Boolean) {
    val direction = if (forward) 1 else -1
    when (period) {
        ReportPeriod.DAY -> add(Calendar.DAY_OF_MONTH, direction)
        ReportPeriod.WEEK -> add(Calendar.DAY_OF_MONTH, 7 * direction)
        ReportPeriod.MONTH -> add(Calendar.MONTH, direction)
        ReportPeriod.SIX_MONTHS -> add(Calendar.MONTH, 6 * direction)
        ReportPeriod.YEAR -> add(Calendar.YEAR, direction)
    }
}

internal fun reportTrendBuckets(
    period: ReportPeriod,
    selectedEpochMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): List<ReportTrendBucket> {
    val anchor = Calendar.getInstance(zone).apply {
        timeInMillis = selectedEpochMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        when (period) {
            ReportPeriod.DAY -> add(Calendar.DAY_OF_MONTH, -6)
            ReportPeriod.WEEK -> set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
            ReportPeriod.YEAR -> set(Calendar.DAY_OF_YEAR, 1)
            else -> {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, -5)
            }
        }
    }
    val isDaily = period == ReportPeriod.WEEK || period == ReportPeriod.DAY
    val count = when (period) {
        ReportPeriod.DAY, ReportPeriod.WEEK -> 7
        ReportPeriod.YEAR -> 12
        else -> 6
    }
    val formatter = SimpleDateFormat(if (isDaily) "EEE" else "MMM", Locale.getDefault()).apply {
        timeZone = zone
    }
    return (0 until count).map { index ->
        val start = (anchor.clone() as Calendar).apply {
            if (isDaily) add(Calendar.DAY_OF_MONTH, index) else add(Calendar.MONTH, index)
        }
        val end = (start.clone() as Calendar).apply {
            if (isDaily) add(Calendar.DAY_OF_MONTH, 1) else add(Calendar.MONTH, 1)
        }
        ReportTrendBucket(start.timeInMillis, end.timeInMillis, formatter.format(start.time))
    }
}

/** The day to show after one press of an arrow. Null when that would open a period that has not started. */
internal fun reportStep(
    period: ReportPeriod,
    selectedEpochMs: Long,
    forward: Boolean,
    now: Long,
    zone: TimeZone = TimeZone.getDefault()
): Long? {
    val range = reportPeriodRange(period, selectedEpochMs, zone)
    if (!forward) return range.startEpochMs - 1L
    if (range.endExclusiveEpochMs > now) return null
    // Six months are named by their last month, so the next six end six months later.
    return Calendar.getInstance(zone).apply {
        timeInMillis = range.endExclusiveEpochMs
        if (period == ReportPeriod.SIX_MONTHS) add(Calendar.MONTH, 5)
    }.timeInMillis.coerceAtMost(now)
}

internal data class ReportComparisonWindow(
    val endExclusive: Long,
    val priorEndExclusive: Long?,
    val partial: Boolean
)

/** Compare closed periods in full. For active periods match the local date and clock.
 * If the previous calendar has no such day, suppress the comparison instead of clamping.
 */
internal fun reportComparisonWindow(
    period: ReportPeriod,
    range: ReportPeriodRange,
    now: Long,
    zone: TimeZone = TimeZone.getDefault()
): ReportComparisonWindow {
    if (now >= range.endExclusiveEpochMs) {
        return ReportComparisonWindow(range.endExclusiveEpochMs, range.startEpochMs, false)
    }
    if (now < range.startEpochMs) return ReportComparisonWindow(range.startEpochMs, null, false)
    val current = Calendar.getInstance(zone).apply { timeInMillis = now }
    val prior = (current.clone() as Calendar).apply { addWindow(period, forward = false) }
    val validDay = period == ReportPeriod.DAY || period == ReportPeriod.WEEK ||
        current.get(Calendar.DAY_OF_MONTH) == prior.get(Calendar.DAY_OF_MONTH)
    val validClock = current.get(Calendar.HOUR_OF_DAY) == prior.get(Calendar.HOUR_OF_DAY) &&
        current.get(Calendar.MINUTE) == prior.get(Calendar.MINUTE)
    val end = prior.timeInMillis.takeIf {
        validDay && validClock && it in range.previousStartEpochMs until range.startEpochMs
    }?.plus(1L)
    return ReportComparisonWindow(now + 1L, end, true)
}
