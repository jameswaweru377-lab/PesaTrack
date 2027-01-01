package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import android.provider.Telephony
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.ingestion.FinancialSmsSenderPolicy
import com.kedevjimmy.pesatrack.domain.interpretation.*

data class TransactionMessageEvidenceResult(
    val message: TransactionMessageEvidence? = null,
    val unavailableReason: String? = null,
    val all: List<TransactionMessageEvidence> = emptyList()
)

/** Every trusted message carrying this payment's code: M-Pesa's own first, then the banks'. */
internal fun TransactionMessageEvidenceReader.readAll(transaction: StoredTransaction): List<TransactionMessageEvidence> =
    read(transaction, everything = true).all.distinctBy { it.sender to it.body }
        .sortedBy { FinancialSmsSenderPolicy.normalize(it.sender) != "MPESA" }

/** Reads only on demand. Original messages are never copied into the ledger. */
class TransactionMessageEvidenceReader(private val context: Context) {
    fun read(transaction: StoredTransaction, everything: Boolean = false): TransactionMessageEvidenceResult {
        val code = transaction.transactionCode?.trim()?.takeIf { it.isNotEmpty() }
            ?: return TransactionMessageEvidenceResult(unavailableReason = "This payment has no code, so we cannot look for its message.")
        if (!com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore.canRead(context)) {
            return TransactionMessageEvidenceResult(unavailableReason = "PesaTrack is not reading messages, so this one cannot be shown. You can turn it on in Profile, under Money messages.")
        }
        return try {
            val candidates = mutableListOf<TransactionMessageEvidence>()
            SelectiveSmsInboxReader(context).scan(
                selection = Telephony.Sms.DATE + " >= ?",
                selectionArgs = arrayOf("0"),
                sortOrder = Telephony.Sms.DATE + " DESC",
                bodyContainsReference = code
            ) { row, _ ->
                    val sender = row.sender.orEmpty()
                    val body = row.body.orEmpty()
                    if (!body.contains(code, ignoreCase = true)) return@scan true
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
                    candidates += TransactionMessageEvidence(sender, body, row.receivedAtEpochMs, interpretation.transactionCode, amounts)
                    true
            }
            val match = matchingTransactionMessage(code, transaction.amountMinor, candidates)
            TransactionMessageEvidenceResult(all = if (everything) candidates else emptyList(), message = match, unavailableReason = if (match == null) "We could not find this exact message on your phone. It may have been deleted, or it came as a notification." else null)
        } catch (_: SecurityException) {
            TransactionMessageEvidenceResult(unavailableReason = "Your phone did not allow PesaTrack to read messages. Check Money messages in Profile.")
        } catch (_: Exception) {
            TransactionMessageEvidenceResult(unavailableReason = "The message could not be read right now.")
        }
    }
}
