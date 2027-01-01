package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import android.provider.Telephony
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.ingestion.FinancialSmsSenderPolicy
import com.kedevjimmy.pesatrack.domain.interpretation.*

data class TransactionMessageEvidenceResult(
    val message: TransactionMessageEvidence? = null,
    val unavailableReason: String? = null,
    val all: List<TransactionMessageEvidence> = emptyList()
)

/** Every trusted message about this payment: M-Pesa's own first, then the banks'. */
internal fun TransactionMessageEvidenceReader.readAll(transaction: StoredTransaction): List<TransactionMessageEvidence> =
    read(transaction, everything = true).all.distinctBy { it.sender to it.body }
        .sortedBy { FinancialSmsSenderPolicy.normalize(it.sender) != "MPESA" }

/** Reads only on demand. Original messages are never copied into the ledger. */
class TransactionMessageEvidenceReader(private val context: Context) {
    fun read(transaction: StoredTransaction, everything: Boolean = false): TransactionMessageEvidenceResult {
        val code = transaction.transactionCode?.trim()?.takeIf { it.isNotEmpty() }
        if (code == null && !cameFromMessage(transaction.sourceKind))
            return TransactionMessageEvidenceResult(unavailableReason = "This payment has no code, so we cannot look for its message.")
        if (!com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore.canRead(context)) {
            return TransactionMessageEvidenceResult(unavailableReason = "PesaTrack is not reading messages, so this one cannot be shown. You can turn it on in Profile, under Money messages.")
        }
        return try {
            val received = transaction.receivedAtEpochMs
            // A bank's message has no code at its start, so its payment is known by the references inside it.
            val references = (TransactionStore.get(context).externalReferencesForTransaction(transaction.id) + listOfNotNull(code)).mapTo(linkedSetOf()) { it.uppercase() }
            val candidates = references.flatMap { inbox(Telephony.Sms.DATE + " >= ?", arrayOf("0"), it) }
            val exact = candidates.any { code != null && it.transactionCode.equals(code, true) && transaction.amountMinor in it.amountsMinor }
            val match = when {
                exact -> matchingTransactionMessage(code, transaction.amountMinor, candidates)
                else -> closestMessage(references, transaction.amountMinor, received, candidates)
            } ?: if (code == null && cameFromMessage(transaction.sourceKind)) messageByTime(transaction.amountMinor, received,
                amountTexts(transaction.amountMinor).flatMap {
                    inbox(Telephony.Sms.DATE + " BETWEEN ? AND ?", arrayOf((received - NEAR_MS).toString(), (received + NEAR_MS).toString()), it)
                }) else null
            val all = if (everything) (messagesWithReference(references, transaction.amountMinor, received, candidates) + listOfNotNull(match)).distinct() else emptyList()
            TransactionMessageEvidenceResult(all = all, message = match, unavailableReason = if (match == null) "We could not find this exact message on your phone. It may have been deleted, or it came as a notification." else null)
        } catch (_: SecurityException) {
            TransactionMessageEvidenceResult(unavailableReason = "Your phone did not allow PesaTrack to read messages. Check Money messages in Profile.")
        } catch (_: Exception) {
            TransactionMessageEvidenceResult(unavailableReason = "The message could not be read right now.")
        }
    }

    /** The phone itself leaves out every message without [reference], so no other message is read. */
    private fun inbox(selection: String, arguments: Array<String>, reference: String): List<TransactionMessageEvidence> = buildList {
        SelectiveSmsInboxReader(context).scan(
            selection = selection, selectionArgs = arguments, sortOrder = Telephony.Sms.DATE + " DESC", bodyContainsReference = reference
        ) { row, _ ->
            val sender = row.sender.orEmpty()
            val body = row.body.orEmpty()
            if (!body.contains(reference, ignoreCase = true)) return@scan true
            val interpretation = FinancialMessageInterpreter.interpret(title = sender, body = body)
            val amounts = interpretation.events.map { event ->
                when (event) {
                    is PaymentEventFact -> event.amountMinor
                    is ReceiptEventFact -> event.amountMinor
                    is TransferEventFact -> event.amountMinor
                    is CashWithdrawalEventFact -> event.amountMinor
                    is CashDepositEventFact -> event.amountMinor
                    is UnresolvedFinancialEventFact -> event.amountMinor
                    is FeeEventFact -> event.amountMinor
                    is ReversalEventFact -> event.amountMinor
                    is DebtDrawdownEventFact -> event.amountMinor
                    is DebtRepaymentEventFact -> event.amountMinor
                }
            }
            add(TransactionMessageEvidence(sender, body, row.receivedAtEpochMs, interpretation.transactionCode, amounts,
                hasReference = !interpretation.semanticAssessment?.references.isNullOrEmpty()))
            true
        }
    }
}
