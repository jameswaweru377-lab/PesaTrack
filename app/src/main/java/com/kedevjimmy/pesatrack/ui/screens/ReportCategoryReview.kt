package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.domain.learning.RememberedCategoryMatchPolicy
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney

/** Read-only review hints; amounts are transaction principal, not report totals. */
internal data class ReportReviewCandidate(
    val id: Long,
    val counterparty: String?,
    val amountMinor: Long,
    val category: String,
    val isExpense: Boolean,
    val isRefund: Boolean,
    val hasAllocations: Boolean,
    val phone: String? = null,
    val title: String? = null,
    val type: String = "",
    val atMs: Long = 0L
)

/** Unsorted payments that one answer may cover. [name] is null when the record names nobody. */
internal data class UnsortedPayee(val key: String, val name: String?, val payments: List<ReportReviewCandidate>) {
    val totalMinor: Long = CheckedMoney.sum(payments.asSequence().map { it.amountMinor })
    val canRemember: Boolean get() = !key.startsWith("id:")
    val type: String? = payments.map { it.type }.distinct().singleOrNull()
}

/** Biggest first. Only payments the app would also remember as the same payee share an answer; the rest stand alone. */
internal fun unsortedPayees(rows: List<ReportReviewCandidate>): List<UnsortedPayee> =
    reportUncategorizedExpenses(rows)
        .groupBy { RememberedCategoryMatchPolicy.key(it.counterparty, it.phone) ?: "id:${it.id}" }
        .map { (key, payments) -> UnsortedPayee(key, payments.firstNotNullOfOrNull { row -> (row.title ?: row.counterparty)?.trim()?.takeIf(String::isNotEmpty) }, payments) }
        .sortedWith(compareByDescending<UnsortedPayee> { it.totalMinor }.thenBy { it.key })

internal fun reportCategoryReview(rows: List<ReportReviewCandidate>): List<ReportReviewCandidate> =
    rows.asSequence()
        .filter { it.isExpense && !it.isRefund && !it.hasAllocations && it.amountMinor > 0L }
        .filter { it.category == "OTHER" || it.category == "UNCATEGORIZED" }
        .sortedWith(compareByDescending<ReportReviewCandidate> { it.amountMinor }.thenBy { it.id })
        .take(3)
        .toList()

/** Recorded expense legs only. Split allocations require their own review route. */
internal fun reportLargestExpenses(rows: List<ReportReviewCandidate>): List<ReportReviewCandidate> =
    rows.asSequence()
        .filter { it.isExpense && !it.isRefund && !it.hasAllocations && it.amountMinor > 0L }
        .sortedWith(compareByDescending<ReportReviewCandidate> { it.amountMinor }.thenBy { it.id })
        .toList()

internal fun reportUncategorizedExpenses(rows: List<ReportReviewCandidate>): List<ReportReviewCandidate> =
    reportLargestExpenses(rows).filter { it.category == "UNCATEGORIZED" }

internal fun reportBroadCategoryExpenses(rows: List<ReportReviewCandidate>): List<ReportReviewCandidate> =
    reportLargestExpenses(rows).filter { it.category == "OTHER" || it.category == "UNCATEGORIZED" }
