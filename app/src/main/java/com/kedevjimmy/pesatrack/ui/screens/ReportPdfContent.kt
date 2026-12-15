package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.ActivitySummary

internal data class ReportTrendValue(val label: String, val spentMinor: Long)

internal data class ReportPdfCategory(val label: String, val amountMinor: Long)

internal data class ReportPdfExpense(
    val label: String,
    val category: String,
    val amountMinor: Long
)

/** A print-ready, immutable view of the same Activity summary used on-screen. */
internal data class ReportPdfContent(
    val periodLabel: String,
    val incomeMinor: Long,
    val spentMinor: Long,
    val feesMinor: Long,
    val transferMinor: Long,
    val needsReviewCount: Int,
    val categories: List<ReportPdfCategory>,
    val trend: List<ReportTrendValue>,
    val largestExpenses: List<ReportPdfExpense>,
    val coverageNote: String,
    val totalWithFees: Long?,
    val duplicatePairs: Int,
    val reconciliation: List<Pair<String, Long>>,
    val explanation: String
) {
    val categoryDifferenceMinor: Long get() = Math.subtractExact(
        com.kedevjimmy.pesatrack.domain.model.CheckedMoney.sum(categories.asSequence().map { it.amountMinor }),
        spentMinor
    )
    val categoryNote: String get() = "Category total minus expenses is " + formatKesAmount(categoryDifferenceMinor) +
        ". Category amounts stop at zero when refunds exceed spending in one category. Review linked refunds."
}

internal fun buildReportPdfContent(
    periodLabel: String,
    summary: ActivitySummary,
    categories: List<Pair<String, Long>>,
    trend: List<ReportTrendValue>,
    candidates: List<ReportReviewCandidate>,
    duplicatePairs: Int = 0
): ReportPdfContent = ReportPdfContent(
    periodLabel = periodLabel,
    incomeMinor = summary.incomeMinor,
    spentMinor = summary.spentMinor,
    feesMinor = summary.feesMinor,
    transferMinor = summary.transferMinor,
    needsReviewCount = summary.needsReviewCount,
    categories = categories.filter { it.second > 0L }
        .sortedByDescending { it.second }
        .map { ReportPdfCategory(it.first, it.second) },
    trend = trend.toList(),
    largestExpenses = reportLargestExpenses(candidates).take(12).map {
        ReportPdfExpense(
            label = it.counterparty?.takeIf(String::isNotBlank) ?: "Unnamed expense",
            category = it.category,
            amountMinor = it.amountMinor
        )
    },
    totalWithFees = RecordedOutflowPolicy.available(summary.spentMinor, summary.feesMinor),
    duplicatePairs = duplicatePairs,
    reconciliation = buildList {
        add("Expenses before refunds" to summary.grossExpensesMinor)
        add("Less expense refunds" to summary.expenseRefundsMinor)
        if (summary.purchasesMinor > 0L) add("Investment purchases excluded" to summary.purchasesMinor)
        if (summary.lentMinor > 0L) add("Money lent excluded" to summary.lentMinor)
        add("Cash receipts" to summary.cashReceiptsMinor)
        add("Plus refunds" to summary.refundMinor)
        add("Less cash payments" to summary.cashPaymentsMinor)
        add("Less fees" to summary.feesMinor)
        add("Net cash flow" to summary.netMinor)
        add("Confirmed income" to summary.incomeMinor)
        add("Transfers" to summary.transferMinor)
        if (summary.unresolvedCreditsMinor > 0L) add("Unclassified receipts" to summary.unresolvedCreditsMinor)
    },
    explanation = "Cash payments include investments and money lent. Transfers are separate. " +
        "Expenses stop at zero. Cash flow includes the full linked refund. " +
        "Unclassified receipts are not confirmed income.",
    coverageNote = "Based on trusted Activity entries in this period. " +
        "Unreviewed evidence and separately imported bank statements are not added. " +
        "Own-account transfers are not spending; fees are shown separately."
)
