package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.ActivityLedgerSnapshot
import com.kedevjimmy.pesatrack.data.local.BudgetSpendingProjection
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.StatementMatchDecisionStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.isLivingExpense
import com.kedevjimmy.pesatrack.data.local.CategoryKind
import com.kedevjimmy.pesatrack.domain.statements.SharedAccountingReportScopePolicy
import com.kedevjimmy.pesatrack.domain.statements.SharedAccountingViewPolicy
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

internal data class ReportsInsightData(
    val range: ReportPeriodRange,
    val current: ActivityLedgerSnapshot,
    val previous: ActivityLedgerSnapshot?,
    val comparisonWindow: ReportComparisonWindow,
    val spending: List<Pair<String, Long>>,
    val reviewCandidates: List<ReportReviewCandidate>,
    val trend: List<ReportTrendValue>,
    val annualAccounting: SharedAccountingViewPolicy.View?,
    val merchantPayments: List<Pair<String, Long>> = emptyList(),
    val pace: ReportPaceSeries? = null,
    val months: List<ReportMonth> = emptyList(),
    val spendingGroups: List<Pair<String, String>> = emptyList()
) {
    val currentSpent: Long get() = current.summary.spentMinor
    val totalWithFees: Long? get() = RecordedOutflowPolicy.available(currentSpent, current.summary.feesMinor)
    val topCategory: Pair<String, Long>? get() = spending.firstOrNull()
    val pdfContent: ReportPdfContent = buildReportPdfContent(
        range.label, current.summary, spending, trend, reviewCandidates, current.possibleDuplicates.size
    )
}

/** Cumulative recorded period expenses, sampled from the exact canonical windows.
 * Neither forecast spending nor a missing prior zero is fabricated.
 */
internal data class ReportPaceSeries(val current: List<Long>, val prior: List<Long>?)

internal fun reportPaceSeries(range: ReportPeriodRange, window: ReportComparisonWindow,
    recordedSpent: (Long, Long) -> Long): ReportPaceSeries? {
    if (window.endExclusive <= range.startEpochMs) return null
    fun sampled(start: Long, end: Long): List<Long> {
        val width = end - start
        if (width <= 0) return emptyList()
        val cutoffs = (1L..4L).map { step -> start + width / 4L * step + (width % 4L) * step / 4L }
            .filter { it > start }.distinct()
        return listOf(0L) + cutoffs.map { recordedSpent(start, it) }
    }
    val current = sampled(range.startEpochMs, window.endExclusive)
    val prior = window.priorEndExclusive?.let { sampled(range.previousStartEpochMs, it).takeIf { values -> values.isNotEmpty() } }
    return ReportPaceSeries(current, prior)
}

internal fun reportSpendingChangePercent(current: Long, previous: Long): Int? {
    if (previous <= 0L) return null
    val percent = BigDecimal.valueOf(current).subtract(BigDecimal.valueOf(previous))
        .multiply(BigDecimal.valueOf(100L))
        .divide(BigDecimal.valueOf(previous), 0, RoundingMode.DOWN)
    return percent.coerceIn(BigDecimal.valueOf(Int.MIN_VALUE.toLong()),
        BigDecimal.valueOf(Int.MAX_VALUE.toLong())).toInt()
}

internal fun spendingChangeLabel(current: Long, previous: Long): String? {
    if (previous <= 0L) return null
    if (current == previous) return "Same"
    val magnitude = BigDecimal.valueOf(current).subtract(BigDecimal.valueOf(previous)).abs()
        .multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(previous), 0, RoundingMode.DOWN)
    val amount = if (magnitude.signum() == 0) "<1" else magnitude.toPlainString()
    return amount + if (current < previous) "% lower" else "% higher"
}

internal fun readHomeCategorySpending(context: Context, snapshot: ActivityLedgerSnapshot): List<Pair<String, Long>> =
    synchronized(CanonicalStoreLock.monitor) {
        val store = TransactionStore.get(context)
        val categories = CategoryStore.get(context)
        val shares = PersonalReceivableStore(context).linkedShares()
        val allocations = EverydayMoneyStore(context).allAllocations()
        val totals = BudgetSpendingProjection.calculate(
            snapshot.trustedTransactions.map { it.copy(feeMinor = 0L) },
            store::trustedRefundOriginal,
            categories::canonicalId,
            receivableLent = { shares[it]?.lentMinor ?: 0L },
            allocations = { allocations[it].orEmpty() }
        )
        val labels = categories.all().associate { it.id to it.label }
        totals.filterValues { it > 0L }.map { (id, amount) -> (labels[id] ?: id.replace('_', ' ')) to amount }
            .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
    }

internal fun homeCategorySlices(entries: List<Pair<String, Long>>, other: String): List<Pair<String, Long>> {
    if (entries.size <= 4) return entries
    val remainder = com.kedevjimmy.pesatrack.domain.model.CheckedMoney.orNull {
        com.kedevjimmy.pesatrack.domain.model.CheckedMoney.sum(entries.drop(3).asSequence().map { it.second })
    } ?: return emptyList()
    return entries.take(3) + (other to remainder)
}

/** Existing Activity projection and categorization are read-only sources of truth. */
internal class ReportsInsightsReader(private val context: Context) {
    fun load(period: ReportPeriod, selectedEpochMs: Long): ReportsInsightData =
        synchronized(CanonicalStoreLock.monitor) { readPeriod(period, selectedEpochMs) }

    private fun readPeriod(period: ReportPeriod, selectedEpochMs: Long): ReportsInsightData {
        val now = System.currentTimeMillis()
        val range = reportPeriodRange(period, selectedEpochMs)
        val store = TransactionStore.get(context)
        val window = reportComparisonWindow(period, range, now)
        require(window.endExclusive > range.startEpochMs) { "Future period" }
        val snapshots = mutableMapOf<Pair<Long, Long>, ActivityLedgerSnapshot>()
        fun snapshot(start: Long, end: Long) = snapshots.getOrPut(start to end) {
            store.activitySnapshotBetween(start, end, now, performMaintenance = false)
        }
        val current = snapshot(range.startEpochMs, window.endExclusive)
        val previous = window.priorEndExclusive?.let { snapshot(range.previousStartEpochMs, it) }
        val categoryStore = CategoryStore.get(context)
        val allocations = EverydayMoneyStore(context).allAllocations()
        val shares = PersonalReceivableStore(context).linkedShares()
        val labels = categoryStore.all().associate { it.id to it.label }
        fun groups(ledger: ActivityLedgerSnapshot) = BudgetSpendingProjection.calculate(
            ledger.trustedTransactions.map { it.copy(feeMinor = 0L) },
            store::trustedRefundOriginal,
            categoryStore::canonicalId,
            receivableLent = { shares[it]?.lentMinor ?: 0L },
            allocations = { allocations[it].orEmpty() }
        ).filterValues { it > 0L }
            .map { (id, amount) -> (labels[id] ?: id.replace('_', ' ')) to amount }
            .sortedByDescending { it.second }
        val spending = groups(current)
        val candidates = current.trustedTransactions.map { row ->
            ReportReviewCandidate(
                id = row.id,
                counterparty = row.counterparty,
                amountMinor = Math.subtractExact(row.amountMinor, shares[row.id]?.lentMinor ?: 0L),
                category = categoryStore.canonicalId(row.category),
                isExpense = row.isLivingExpense(),
                isRefund = row.relationType == TransactionStore.RELATION_REFUND,
                hasAllocations = allocations[row.id].orEmpty().isNotEmpty(),
                phone = row.counterpartyPhone,
                title = row.paymentDisplayName(),
                type = row.type,
                atMs = row.occurredAtEpochMs
            )
        }
        val trend = reportTrendBuckets(period, selectedEpochMs)
            .filter { it.startEpochMs < window.endExclusive }
            .map { bucket ->
                val end = minOf(bucket.endExclusiveEpochMs, window.endExclusive)
                val ledger = when {
                    bucket.startEpochMs == range.startEpochMs && end == window.endExclusive -> current
                    bucket.startEpochMs == range.previousStartEpochMs &&
                        end == window.priorEndExclusive && previous != null -> previous
                    else -> snapshot(bucket.startEpochMs, end)
                }
                ReportTrendValue(bucket.label, ledger.summary.spentMinor)
            }
        val months = if (period != ReportPeriod.SIX_MONTHS && period != ReportPeriod.YEAR) emptyList() else
            reportTrendBuckets(period, selectedEpochMs).filter { it.startEpochMs < window.endExclusive }.map { bucket ->
                val ledger = snapshot(bucket.startEpochMs, minOf(bucket.endExclusiveEpochMs, window.endExclusive))
                val recorded = ledger.trustedTransactions.isNotEmpty()
                ReportMonth(bucket.startEpochMs, bucket.label,
                    if (recorded) RecordedOutflowPolicy.available(ledger.summary.spentMinor, ledger.summary.feesMinor) else null,
                    if (recorded) groups(ledger).firstOrNull()?.first else null, bucket.endExclusiveEpochMs <= now, ledger.summary.incomeMinor)
            }
        val annualAccounting = if (period == ReportPeriod.YEAR) {
            val year = Calendar.getInstance().apply { timeInMillis = selectedEpochMs }.get(Calendar.YEAR)
            try {
                SharedAccountingReportScopePolicy.forPeriod(
                    "Year", year, StatementMatchDecisionStore(context).read(year).sharedAccounting
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                android.util.Log.w("PesaTrackReports", "Annual accounting evidence unavailable")
                null
            }
        } else null
        val payees = current.trustedTransactions.asSequence()
            .filter { it.type == "BUY_GOODS" || it.type == "PAY_BILL" }
            .filter { it.isLivingExpense() }
            .mapNotNull { row -> row.counterparty?.trim()?.takeIf(String::isNotEmpty)?.let {
                it to com.kedevjimmy.pesatrack.domain.model.CheckedMoney.subtract(
                    row.amountMinor, shares[row.id]?.lentMinor ?: 0L)
            } }
            .filter { it.second > 0L }
            .groupBy({ it.first }, { it.second })
            .map { (payee, payments) -> payee to com.kedevjimmy.pesatrack.domain.model.CheckedMoney.sum(payments.asSequence()) }
            .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first }).take(5)
        val pace = try { reportPaceSeries(range, window) { start, end -> snapshot(start, end).summary.spentMinor } }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { android.util.Log.w("PesaTrackReports", "Period pace chart unavailable"); null }
        return ReportsInsightData(range, current, previous, window, spending, candidates, trend, annualAccounting, payees, pace, months,
            categoryStore.activityCategories().filter { it.kind == CategoryKind.EXPENSE }.map { it.id to it.label })
    }
}
