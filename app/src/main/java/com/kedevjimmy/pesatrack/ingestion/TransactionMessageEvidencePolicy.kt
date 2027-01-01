package com.kedevjimmy.pesatrack.ingestion

import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat

data class TransactionMessageEvidence(
    val sender: String,
    val body: String,
    val receivedAtEpochMs: Long,
    val transactionCode: String?,
    val amountsMinor: List<Long>,
    val hasReference: Boolean = false
)

private const val DAY_MS = 86_400_000L
internal const val NEAR_MS = 120_000L

/** The whole shillings as a bank may write them, with and without a comma. */
internal fun amountTexts(amountMinor: Long): Set<String> =
    KesMoneyFormat.number(amountMinor).substringBefore('.').let { setOf(it, it.replace(",", "")) }

/** Whether an SMS or a notification made this record, so a message is worth looking for. */
internal fun cameFromMessage(sourceKind: String): Boolean {
    val kind = sourceKind.trim().lowercase().removePrefix("interpreted_")
    return kind == "sms" || kind.endsWith("_sms") || kind == "notification" || kind.endsWith("_notification") ||
        kind == "historical_financial_message"
}

/**
 * Messages that carry one of the payment's own references as a whole word. A bank writes its reference and
 * M-Pesa's in the middle of the message. A reference of digits alone could also be an account number, so it
 * needs the same amount on about the same day.
 */
internal fun messagesWithReference(
    references: Set<String>, amountMinor: Long, receivedAtEpochMs: Long, candidates: List<TransactionMessageEvidence>
): List<TransactionMessageEvidence> = candidates.filter { message ->
    references.any { reference ->
        message.carries(reference) && (reference.any(Char::isLetter) && reference.any(Char::isDigit) ||
            amountMinor in message.amountsMinor && kotlin.math.abs(message.receivedAtEpochMs - receivedAtEpochMs) <= DAY_MS)
    }
}.distinctBy { it.sender to it.body }

private fun TransactionMessageEvidence.carries(reference: String) =
    Regex("(?<![A-Z0-9])" + Regex.escape(reference) + "(?![A-Z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(body)

/**
 * Of the messages about a payment, the one that says most about it and came at its time. A message with a
 * different M-Pesa code of its own, such as a later reversal, only mentions the payment.
 */
internal fun closestMessage(
    references: Set<String>, amountMinor: Long, receivedAtEpochMs: Long, candidates: List<TransactionMessageEvidence>
): TransactionMessageEvidence? = messagesWithReference(references, amountMinor, receivedAtEpochMs, candidates)
    .filter { amountMinor in it.amountsMinor && (it.transactionCode == null || it.transactionCode.uppercase() in references) }
    .maxWithOrNull(compareBy({ message -> references.count { message.carries(it) } }, { -kotlin.math.abs(it.receivedAtEpochMs - receivedAtEpochMs) }))

/**
 * For a bank message with no reference at all: the same amount, arriving when the record says it did.
 * Two that fit are never guessed between, and a message with its own M-Pesa code belongs to another payment.
 */
internal fun messageByTime(
    amountMinor: Long, receivedAtEpochMs: Long, candidates: List<TransactionMessageEvidence>
): TransactionMessageEvidence? {
    val possible = candidates.filter { it.transactionCode == null && amountMinor in it.amountsMinor }.distinctBy { it.sender to it.body }
    val exact = possible.filter { it.receivedAtEpochMs == receivedAtEpochMs }
    if (exact.isNotEmpty()) return exact.singleOrNull()
    return possible.filter { !it.hasReference && kotlin.math.abs(it.receivedAtEpochMs - receivedAtEpochMs) <= NEAR_MS }.singleOrNull()
}

internal fun matchingTransactionMessage(
    code: String?,
    amountMinor: Long,
    candidates: List<TransactionMessageEvidence>
): TransactionMessageEvidence? {
    val reference = code?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return candidates.filter {
        it.transactionCode?.trim()?.equals(reference, ignoreCase = true) == true &&
            amountMinor in it.amountsMinor
    }.distinctBy { it.sender to it.body }.singleOrNull()
}
