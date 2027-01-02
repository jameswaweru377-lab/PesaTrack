package com.kedevjimmy.pesatrack.data.local

import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState

data class StoredTransaction(
    val id: Long,
    val transactionCode: String?,
    val fingerprint: String,
    val type: String,
    val amountMinor: Long,
    val feeMinor: Long,
    val balanceMinor: Long?,
    val counterparty: String?,
    val counterpartyPhone: String?,
    val occurredAtText: String?,
    val occurredAtEpochMs: Long,
    val receivedAtEpochMs: Long,
    val sourcePackage: String?,
    val sourceKind: String,
    val direction: String,
    val category: String,
    val reviewState: String,
    val ruleId: String?,
    val planningMonth: String?,
    val reversalOfCode: String?,
    val accountId: String?,
    val linkedAccountId: String?,
    val payCycleId: String?,
    val cycleCandidateReason: String?,
    val cycleOverride: String?,
    val fulizaFinancedMinor: Long = 0L,
    val fulizaAccessFeeMinor: Long = 0L,
    val fulizaOutstandingMinor: Long? = null,
    val fulizaEventCode: String? = null,
    val evidenceLabel: String? = null,
    val evidenceSource: String? = null,
    val evidenceConfidence: String? = null,
    val evidenceTimeDeltaMs: Long? = null,
    val relationType: String? = null,
    val relatedTransactionId: Long? = null
)

/** What is left of a payment that came back in full: M-Pesa keeps its fee, and nothing else of it counts. */
internal fun StoredTransaction.keptFee(): StoredTransaction? = takeIf { it.feeMinor > 0L }?.copy(
    amountMinor = 0L, direction = MoneyDirection.NEUTRAL.name, relationType = null, relatedTransactionId = null)

internal val StoredTransaction.isKeptFee: Boolean
    get() = direction == MoneyDirection.NEUTRAL.name && amountMinor == 0L && feeMinor > 0L

data class LedgerSnapshot(
    val transactionCount: Int,
    val latestTransaction: StoredTransaction?,
    val latestBalanceMinor: Long?,
    val latestBalanceObservedAtEpochMs: Long?
)

data class ActivitySummary(
    val incomeMinor: Long,
    val spentMinor: Long,
    val feesMinor: Long,
    val transferMinor: Long,
    val netMinor: Long,
    val needsReviewCount: Int,
    val refundMinor: Long = 0L,
    /** Observed incoming credits whose economic origin remains unconfirmed. */
    val unresolvedCreditsMinor: Long = 0L,
    val purchasesMinor: Long = 0L,
    val grossExpensesMinor: Long = spentMinor,
    val expenseRefundsMinor: Long = refundMinor,
    val lentMinor: Long = 0L,
    val cashReceiptsMinor: Long = incomeMinor,
    val cashPaymentsMinor: Long = spentMinor
)

data class ReviewGroup(
    val key: String,
    val label: String,
    val representativeTransactionId: Long,
    val transactionCount: Int,
    val totalMinor: Long,
    val latestEpochMs: Long,
    val ids: List<Long> = emptyList()
)

data class ActivityLedgerSnapshot(
    val transactions: List<StoredTransaction>,
    val summary: ActivitySummary,
    val reviewGroups: List<ReviewGroup> = emptyList(),
    val possibleDuplicates: List<PossibleDuplicateGroup> = emptyList(),
    val trustedTransactions: List<StoredTransaction> = emptyList(),
    /** Existing account-ownership decisions, never inferred from a receipt name. */
    val confirmedOwnedAccountIds: Set<String> = emptySet(),
    /** Explicit receivable principal allocation for matching row presentation. */
    val repaidReceivableMinorById: Map<Long, Long> = emptyMap()
)

data class PossibleDuplicateGroup(
    val key: String,
    val first: StoredTransaction,
    val second: StoredTransaction,
    val timeDeltaMs: Long
) {
    val amountMinor: Long
        get() = first.amountMinor

    /** The copies kept out of totals until the person answers. A copy that already counts stays counted. */
    val heldIds: Set<Long>
        get() = listOf(first, second).filter { it.reviewState == ReviewState.NEEDS_REVIEW.name }.map { it.id }.toSet()
}

data class ActivityMonthBucket(
    val monthStartEpochMs: Long,
    val transactionCount: Int
)

data class ActivityReviewOverview(
    val reviewGroups: List<ReviewGroup>,
    val possibleDuplicates: List<PossibleDuplicateGroup>
)

