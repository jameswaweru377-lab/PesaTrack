package com.kedevjimmy.pesatrack.domain.ingestion

import kotlin.math.abs

/** A recorded row, as far as it can show which message it came from. */
data class RecordedMessageRow(
    val sourceKind: String,
    val receivedAtEpochMs: Long,
    val amountMinor: Long,
    val transactionCode: String?,
    val accountId: String?,
    val ruleId: String?,
    /** The row's fingerprint proves it was made from the same words, amount and party. */
    val sameText: Boolean
)

/** Decides whether a taught message was already recorded: by a custom rule, or from its other copy (SMS or alert). */
object TaughtMessageCopyPolicy {
    const val WINDOW_MS = 2 * 60_000L
    const val RULE_SMS = "historical_sms"
    private val ruleKinds = setOf(RULE_SMS, "configured_notification")

    fun isFromRule(sourceKind: String) = sourceKind in ruleKinds
    fun isFromSms(sourceKind: String) = "historical" in sourceKind

    /** [matchingRuleIds] are the custom rules that match the incoming message itself. */
    fun isCopy(row: RecordedMessageRow, incoming: RecordedMessageRow, matchingRuleIds: Set<String>): Boolean {
        val fromRule = isFromRule(row.sourceKind)
        if (!fromRule && !row.sourceKind.startsWith("interpreted_")) return false
        if (row.amountMinor != incoming.amountMinor) return false
        val codes = listOfNotNull(row.transactionCode, incoming.transactionCode).map { it.trim().uppercase() }
        if (codes.distinct().size > 1) return false
        val gap = abs(row.receivedAtEpochMs - incoming.receivedAtEpochMs)
        // Within one channel only the very same delivery is a copy: two equal payments a minute apart are both real.
        if (isFromSms(row.sourceKind) == isFromSms(incoming.sourceKind)) {
            return gap == 0L && (fromRule || row.accountId == incoming.accountId)
        }
        return gap <= WINDOW_MS && if (fromRule) row.ruleId in matchingRuleIds else row.sameText
    }
}
