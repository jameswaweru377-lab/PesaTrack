package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.interpretation.*
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory

/** A wallet receipt identifies the institution but does not establish the product or who owns it. */
internal object LenderReview {
    private val names = setOf(
        "BRANCH BANK LIMITED", "BRANCH BANK LTD", "BRANCH MICROFINANCE BANK LIMITED",
        "BRANCH MICROFINANCE BANK LTD", "BRANCH MICROFINANCE BANK"
    )
    private val spaces = Regex("\\s+")
    private val namedProduct = Regex("""(?i)\bm[ -]?shwari\b""")

    private data class Candidate(
        val amount: Long, val fee: Long, val direction: MoneyDirection,
        val party: String? = null, val phone: String? = null
    )

    private fun candidate(
        event: FinancialEventFact, message: FinancialMessageInterpretation, body: String
    ): Candidate? {
        val value = when (event) {
            is PaymentEventFact -> {
                if (event.source.providerKey != "SAFARICOM_MPESA") return null
                Candidate(event.amountMinor, event.feeMinor, MoneyDirection.EXPENSE,
                    event.counterparty, event.counterpartyPhone)
            }
            is ReceiptEventFact -> {
                if (event.destination.providerKey != "SAFARICOM_MPESA") return null
                Candidate(event.amountMinor, event.feeMinor, MoneyDirection.INCOME,
                    event.counterparty, event.counterpartyPhone)
            }
            is DebtRepaymentEventFact -> {
                val evidence = message.parseProvenance
                if (evidence.templateId != "ke.mshwari.loan.repaid-from-mpesa" ||
                    namedProduct.containsMatchIn(body)) return null
                val fee = evidence.extractedFields.firstOrNull { it.field == "FEE" }
                    ?.let { MessagePackCandidateBridge.amountToMinor(it.value) } ?: 0L
                return Candidate(event.amountMinor, fee, MoneyDirection.EXPENSE)
            }
            else -> return null
        }
        val party = value.party?.trim()?.trimEnd('.')?.uppercase()?.replace(spaces, " ")
        return value.takeIf { party != null && party in names }
    }

    /** Called under the ingestion monitor and inside its SQLite transaction. */
    fun recordIfAmbiguous(
        context: Context, message: FinancialMessageInterpretation, body: String, fingerprint: String,
        sourcePackage: String?, sourceKind: String, received: Long, occurred: Long,
        rebuild: Boolean, references: Set<String>
    ): FinancialMessageIngestionResult? {
        val event = message.events.singleOrNull() ?: return null
        val pending = candidate(event, message, body) ?: return null
        val code = message.transactionCode
        val store = TransactionStore.get(context)
        // Do not reinterpret previously posted debt or overwrite a confirmed wallet entry on replay.
        if (event is DebtRepaymentEventFact &&
            DebtStore.get(context).alreadyPostedRepayment(event, code, fingerprint)) return unchanged()
        val previous = code?.let(store::findByTransactionCode)
        if (previous != null && previous.amountMinor == pending.amount &&
            previous.accountId == AccountStore.DEFAULT_MPESA_ID && previous.occurredAtEpochMs == occurred) return unchanged()

        val wallet = message.balances.firstOrNull { it.account.providerKey == "SAFARICOM_MPESA" }
        val observed = wallet != null && FinancialUnderstandingStore.get(context).recordBalance(
            fact = wallet, messageFingerprint = fingerprint, observedAtEpochMs = occurred,
            sourcePackage = sourcePackage, sourceKind = sourceKind
        )
        val inserted = store.insertInterpretedMoneyMovementIfNew(
            kind = CanonicalFinancialRecordKind.UNRESOLVED_MOVEMENT, transactionCode = code,
            amountMinor = pending.amount, counterparty = pending.party, counterpartyPhone = pending.phone,
            feeMinor = pending.fee, balanceMinor = wallet?.balanceMinor, occurredAtText = message.occurredAtText,
            rawMessage = body, sourcePackage = sourcePackage,
            sourceKind = FinancialMessageIngestionCoordinator.SOURCE_INTERPRETED_PREFIX + sourceKind,
            receivedAtEpochMs = received, occurredAtEpochMs = occurred, rebuildPayCycles = rebuild,
            accountIdOverride = AccountStore.DEFAULT_MPESA_ID, directionOverride = pending.direction,
            categoryOverride = TransactionCategory.UNCATEGORIZED, reviewStateOverride = ReviewState.NEEDS_REVIEW,
            externalReferences = references
        )
        val saved = code?.let(store::findByTransactionCode)
        return unchanged().copy(changed = inserted || observed, insertedTransactions = if (inserted) 1 else 0,
            pendingReviewEvents = if (inserted && (saved == null || saved.reviewState == ReviewState.NEEDS_REVIEW.name)) 1 else 0)
    }

    private fun unchanged() = FinancialMessageIngestionResult(
        recognized = true, consumesLegacyTransactionParsing = true, changed = false,
        insertedTransactions = 0, insertedFinancialEvents = 0, pendingReviewEvents = 0
    )
}
