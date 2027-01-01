package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import android.util.Log
import androidx.compose.runtime.*
import com.kedevjimmy.pesatrack.data.local.ActivityLedgerSnapshot
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val activityV2Periods = listOf(ReportPeriod.WEEK, ReportPeriod.MONTH, ReportPeriod.YEAR)

internal data class ActivityWeekBar(val label: String, val income: Long, val outflow: Long)
internal data class ActivityWeekBars(val startLabel: String, val days: List<ActivityWeekBar>, val period: ReportPeriod = ReportPeriod.WEEK,
    /** Names of the parts still to come. They hold their place and never claim an amount. */
    val ahead: List<String> = emptyList())
internal data class ActivityV2Data(
    val range: ReportPeriodRange,
    val snapshot: ActivityLedgerSnapshot? = null,
    val failed: Boolean = false,
    val weekBars: ActivityWeekBars? = null
)

/** Existing canonical reads; no ledger mutation or independent money calculation. */
private fun loadActivityV2Period(context: Context, range: ReportPeriodRange): ActivityV2Data {
    val current = TransactionStore.get(context).activitySnapshotBetween(
        range.startEpochMs, range.endExclusiveEpochMs, performMaintenance = false)
    return ActivityV2Data(range, current)
}

/** The days a bar covers, as "1–7" or "29". */
internal fun activityDaysLabel(firstDay: Int, lastDay: Int): String = if (firstDay == lastDay) "$firstDay" else "$firstDay–$lastDay"

/** A moment in the week [weeksBack] weeks before the one holding [nowMs]. */
internal fun activityWeekAnchor(nowMs: Long, weeksBack: Int): Long = nowMs - weeksBack.coerceAtLeast(0) * 7L * 86_400_000L

/** A week here is the seven days ending on the anchor's day, so today is always the last bar. Other periods follow the calendar. */
internal fun activityPeriodRange(period: ReportPeriod, anchor: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): ReportPeriodRange {
    if (period != ReportPeriod.WEEK) return reportPeriodRange(period, anchor, zone)
    val day = reportPeriodRange(ReportPeriod.DAY, anchor, zone)
    val start = java.util.Calendar.getInstance(zone).apply { timeInMillis = day.startEpochMs; add(java.util.Calendar.DAY_OF_MONTH, -6) }
    val range = day.copy(startEpochMs = start.timeInMillis)
    start.add(java.util.Calendar.DAY_OF_MONTH, -7)
    return range.copy(previousStartEpochMs = start.timeInMillis)
}

/** Both ends of a week, as "27 Dec – 2 Jan". */
internal fun activityWeekLabel(range: ReportPeriodRange, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
    val day = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).apply { timeZone = zone }
    return day.format(java.util.Date(range.startEpochMs)) + " – " + day.format(java.util.Date(range.endExclusiveEpochMs - 1L))
}

/** Calendar week-sized bins, clipped to the selected month, never including future dates. */
internal fun activityFlowBuckets(period: ReportPeriod, anchor: Long, now: Long,
    zone: java.util.TimeZone = java.util.TimeZone.getDefault()): List<ReportTrendBucket> {
    if (period != ReportPeriod.MONTH) return reportTrendBuckets(if (period == ReportPeriod.WEEK) ReportPeriod.DAY else period, anchor, zone)
        .filter { it.startEpochMs <= now }
        .map { it.copy(endExclusiveEpochMs = minOf(it.endExclusiveEpochMs, now + 1L)) }
    val range = reportPeriodRange(period, anchor, zone)
    val cursor = java.util.Calendar.getInstance(zone).apply { timeInMillis = range.startEpochMs }
    val result = mutableListOf<ReportTrendBucket>()
    while (cursor.timeInMillis < range.endExclusiveEpochMs && cursor.timeInMillis <= now) {
        val start = cursor.timeInMillis
        val firstDay = cursor.get(java.util.Calendar.DAY_OF_MONTH)
        val lastDay = minOf(firstDay + 6, cursor.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
        cursor.add(java.util.Calendar.DAY_OF_MONTH, 7)
        val end = minOf(cursor.timeInMillis, range.endExclusiveEpochMs, now + 1L)
        result.add(ReportTrendBucket(start, end, activityDaysLabel(firstDay, lastDay)))
    }
    return result
}

/** What follows the parts of the period that have started by [now]. */
internal fun activityLabelsAhead(period: ReportPeriod, anchor: Long, now: Long,
    zone: java.util.TimeZone = java.util.TimeZone.getDefault()): List<String> =
    activityFlowBuckets(period, anchor, activityPeriodRange(period, anchor, zone).endExclusiveEpochMs - 1L, zone)
        .drop(activityFlowBuckets(period, anchor, now, zone).size).map { it.label }

private fun loadActivityWeekBars(context: Context, period: ReportPeriod, anchor: Long): ActivityWeekBars? {
    val store = TransactionStore.get(context)
    val now = System.currentTimeMillis()
    val range = activityPeriodRange(period, anchor)
    val days = activityFlowBuckets(period, anchor, now).map { bucket ->
        val snapshot = store.activitySnapshotBetween(bucket.startEpochMs, bucket.endExclusiveEpochMs, now, performMaintenance = false)
        ActivityWeekBar(bucket.label, snapshot.summary.incomeMinor,
            activityTickerMoneyOut(snapshot.summary) ?: return null)
    }
    return days.takeIf { it.isNotEmpty() }?.let { ActivityWeekBars(range.label, it, period, activityLabelsAhead(period, anchor, now)) }
}

/** A new range starts empty. A ledger change reloads the same range behind what is shown, so the list never blanks under a tap. */
@Composable
internal fun rememberActivityV2Data(
    context: Context, period: ReportPeriod, anchor: Long, revision: Long,
    enabled: Boolean, retry: Int, cache: ActivityScreenCache? = null
): ActivityV2Data {
    val range = remember(period, anchor) { activityPeriodRange(period, anchor) }
    var data by remember(range, enabled, retry) {
        mutableStateOf(cache?.period?.takeIf { it.first == revision && it.second.range == range }?.second ?: ActivityV2Data(range)) }
    LaunchedEffect(range, revision, enabled, retry) {
        if (!enabled) return@LaunchedEffect
        try {
            val loaded = withContext(Dispatchers.IO) { loadActivityV2Period(context, range) }
            if (LedgerUpdateBus.state.value.revision != revision) return@LaunchedEffect
            // Bars already on screen stay until the new ones are ready.
            data = loaded.copy(weekBars = data.weekBars)
            try {
                val weekBars = withContext(Dispatchers.IO) { loadActivityWeekBars(context, period, anchor) }
                if (LedgerUpdateBus.state.value.revision == revision) {
                    data = loaded.copy(weekBars = weekBars)
                    cache?.period = revision to data
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { Log.w("PesaTrackActivity", "Activity comparison unavailable") }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            Log.w("PesaTrackActivity", "Activity period unavailable")
            data = ActivityV2Data(range, failed = true)
        }
    }
    return data
}

@Composable
internal fun rememberActivityCategoryFilters(
    context: Context, snapshot: ActivityLedgerSnapshot, revision: Long
): List<BrownActivityFilter> {
    var filters by remember(snapshot, revision) { mutableStateOf<List<BrownActivityFilter>>(emptyList()) }
    LaunchedEffect(snapshot, revision) {
        try {
            filters = withContext(Dispatchers.IO) {
                val store = CategoryStore.get(context)
                activityCategoryFilters(snapshot.transactions, store::labelFor)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { Log.w("PesaTrackActivity", "Activity categories unavailable") }
    }
    return filters
}
