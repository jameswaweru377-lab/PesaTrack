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

/** Four equally spaced elapsed-time samples, plus the exact period end. */
internal fun activityCurveEnds(start: Long, end: Long): List<Long> {
    if (end <= start) return emptyList()
    val width = end - start
    return (1L..5L).map { start + width / 5L * it + (width % 5L) * it / 5L }
        .filter { it > start }.distinct()
}

internal data class ActivityWeekBar(val label: String, val income: Long, val outflow: Long)
internal data class ActivityWeekBars(val startLabel: String, val days: List<ActivityWeekBar>, val period: ReportPeriod = ReportPeriod.WEEK)
internal data class ActivityV2Curve(val current: List<Long>, val previous: List<Long>)
internal data class ActivityV2Data(
    val range: ReportPeriodRange,
    val snapshot: ActivityLedgerSnapshot? = null,
    val previous: ActivityLedgerSnapshot? = null,
    val curve: ActivityV2Curve? = null,
    val failed: Boolean = false,
    val weekBars: ActivityWeekBars? = null
)

/** Existing canonical reads; no ledger mutation or independent money calculation. */
private fun loadActivityV2Period(context: Context, range: ReportPeriodRange): ActivityV2Data {
    val store = TransactionStore.get(context)
    fun snapshot(start: Long, end: Long) =
        store.activitySnapshotBetween(start, end, performMaintenance = false)
    val current = snapshot(range.startEpochMs, range.endExclusiveEpochMs)
    val previous = try { snapshot(range.previousStartEpochMs, range.startEpochMs) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            Log.w("PesaTrackActivity", "Prior Activity period unavailable")
            null
        }
    return ActivityV2Data(range, current, previous)
}

private fun loadActivityV2Curve(context: Context, data: ActivityV2Data): ActivityV2Curve? {
    val store = TransactionStore.get(context)
    fun series(start: Long, end: Long, full: ActivityLedgerSnapshot?): List<Long>? {
        val points = mutableListOf(0L)
        for (cutoff in activityCurveEnds(start, end)) {
            val ledger = if (cutoff == end) full ?: return null
                else store.activitySnapshotBetween(start, cutoff, performMaintenance = false)
            points.add(activityTickerMoneyOut(ledger.summary) ?: return null)
        }
        return points
    }
    val range = data.range
    val current = series(range.startEpochMs, range.endExclusiveEpochMs, data.snapshot) ?: return null
    val previous = series(range.previousStartEpochMs, range.startEpochMs, data.previous) ?: return null
    return ActivityV2Curve(current, previous)
}

/** Calendar week-sized bins, clipped to the selected month, never including future dates. */
internal fun activityFlowBuckets(period: ReportPeriod, anchor: Long, now: Long,
    zone: java.util.TimeZone = java.util.TimeZone.getDefault()): List<ReportTrendBucket> {
    if (period != ReportPeriod.MONTH) return reportTrendBuckets(period, anchor, zone)
        .filter { it.startEpochMs <= now }
        .map { it.copy(endExclusiveEpochMs = minOf(it.endExclusiveEpochMs, now + 1L)) }
    val range = reportPeriodRange(period, anchor, zone)
    val cursor = java.util.Calendar.getInstance(zone).apply { timeInMillis = range.startEpochMs }
    val result = mutableListOf<ReportTrendBucket>()
    while (cursor.timeInMillis < range.endExclusiveEpochMs && cursor.timeInMillis <= now) {
        val start = cursor.timeInMillis
        cursor.add(java.util.Calendar.DAY_OF_MONTH, 7)
        val end = minOf(cursor.timeInMillis, range.endExclusiveEpochMs, now + 1L)
        result.add(ReportTrendBucket(start, end, "W${result.size + 1}"))
    }
    return result
}

private fun loadActivityWeekBars(context: Context, period: ReportPeriod, anchor: Long): ActivityWeekBars? {
    val store = TransactionStore.get(context)
    val now = System.currentTimeMillis()
    val range = reportPeriodRange(period, anchor)
    val days = activityFlowBuckets(period, anchor, now).map { bucket ->
        val snapshot = store.activitySnapshotBetween(bucket.startEpochMs, bucket.endExclusiveEpochMs, now, performMaintenance = false)
        ActivityWeekBar(bucket.label, snapshot.summary.incomeMinor,
            activityTickerMoneyOut(snapshot.summary) ?: return null)
    }
    return days.takeIf { it.isNotEmpty() }?.let { ActivityWeekBars(range.label, it, period) }
}

/** Changing range or ledger revision immediately invalidates the old totals and chart. */
@Composable
internal fun rememberActivityV2Data(
    context: Context, period: ReportPeriod, anchor: Long, revision: Long,
    enabled: Boolean, retry: Int
): ActivityV2Data {
    val range = remember(period, anchor) { reportPeriodRange(period, anchor) }
    var data by remember(range, revision, enabled, retry) { mutableStateOf(ActivityV2Data(range)) }
    LaunchedEffect(range, revision, enabled, retry) {
        if (!enabled) return@LaunchedEffect
        try {
            val loaded = withContext(Dispatchers.IO) { loadActivityV2Period(context, range) }
            if (LedgerUpdateBus.state.value.revision != revision) return@LaunchedEffect
            data = loaded
            try {
                val weekBars = withContext(Dispatchers.IO) { loadActivityWeekBars(context, period, anchor) }
                if (LedgerUpdateBus.state.value.revision == revision) data = loaded.copy(weekBars = weekBars)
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
