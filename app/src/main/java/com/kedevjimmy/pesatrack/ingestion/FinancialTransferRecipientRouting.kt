package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMovementDirectionHint
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentRouteHint
import com.kedevjimmy.pesatrack.domain.interpretation.ReceiptEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.TransferEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.UnresolvedFinancialEventFact
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.rules.OwnedTransferRecipientPolicy

/** Supplements the existing provider-neutral interpreter with actual account identity. */
internal class FinancialTransferRecipientRouting(context: Context) {
    private val app = context.applicationContext
    private val accounts = AccountStore.get(app)
    private val consent = AccountOwnershipConsentStore(app)
    private val understanding = FinancialUnderstandingStore.get(app)

    fun route(event: FinancialEventFact, occurredAtEpochMs: Long): FinancialEventFact {
        if (event is UnresolvedFinancialEventFact) {
            return promoteIfAlreadyConfirmedOwnTransfer(event, occurredAtEpochMs)
        }
        // Only a product already confirmed as theirs, so a name alone never starts a second "is this yours?".
        namedOwnSavings(event)?.takeIf { understanding.isUserOwned(it.candidateAccount!!.entityKey) }?.let { named ->
            return promoteIfAlreadyConfirmedOwnTransfer(named, occurredAtEpochMs) as? TransferEventFact ?: event
        }
        if (event !is TransferEventFact || !isBankToWallet(event)) return event
        val destinationId = understanding.accountIdFor(event.destination) ?: return event
        if (verdict(event, destinationId) != OwnedTransferRecipientPolicy.Verdict.EXTERNAL) return event
        // A completed bank transfer to a different full phone is an outgoing payment,
        // never movement between the user's accounts.
        return PaymentEventFact(
            amountMinor = event.amountMinor,
            source = event.source,
            counterparty = event.recipientName ?: "M-Pesa recipient",
            counterpartyPhone = event.recipientPhone,
            routeHint = PaymentRouteHint.PERSON_TO_PERSON,
            feeMinor = event.feeMinor,
            confidence = event.confidence,
            evidence = event.evidence
        )
    }

    /**
     * M-Pesa words money to or from a savings product like money to or from a person ("received from ZIIDI").
     * A phone number or an account number can belong to someone else, so those stay as they are.
     */
    private fun namedOwnSavings(event: FinancialEventFact): UnresolvedFinancialEventFact? = when (event) {
        is ReceiptEventFact -> FinancialProviderRegistry.savingsProductNamed(event.counterparty)
            ?.takeIf { event.counterpartyPhone.isNullOrBlank() }
            ?.let { UnresolvedFinancialEventFact(event.amountMinor, event.destination, event.feeMinor,
                FinancialMovementDirectionHint.INCOMING, event.confidence, event.evidence, it) }
        is PaymentEventFact -> FinancialProviderRegistry.savingsProductNamed(event.counterparty)
            ?.takeIf { event.counterpartyPhone.isNullOrBlank() && event.accountReference.isNullOrBlank() }
            ?.let { UnresolvedFinancialEventFact(event.amountMinor, event.source, event.feeMinor,
                FinancialMovementDirectionHint.OUTGOING, event.confidence, event.evidence, it) }
        else -> null
    }

    /**
     * The domain layer can only see the static provider registry, so wording
     * it cannot confirm ("...transferred to Nova Lock Savings") stays an
     * uncertain movement there (see FinancialRelationshipResolver
     * .unresolvedOwnershipFallback). But the user may have already confirmed
     * that very account as their own through the app's normal "this account
     * is mine" flow, which only this ingestion layer knows about. When that
     * is true for both ends, this really is a self-transfer, not spending,
     * so it is promoted back into a TransferEventFact and handled by the
     * existing transfer routing (route/canApply) below.
     */
    private fun promoteIfAlreadyConfirmedOwnTransfer(
        event: UnresolvedFinancialEventFact,
        occurredAtEpochMs: Long
    ): FinancialEventFact {
        val observed = event.observedAccount ?: return event
        val candidate = event.candidateAccount ?: return event
        if (observed.entityKey == candidate.entityKey) return event
        understanding.observeEntity(observed, occurredAtEpochMs)
        understanding.observeEntity(candidate, occurredAtEpochMs)
        if (!understanding.isUserOwned(observed.entityKey) ||
            !understanding.isUserOwned(candidate.entityKey)
        ) {
            return event
        }
        val (source, destination) = when (event.directionHint) {
            FinancialMovementDirectionHint.OUTGOING -> observed to candidate
            FinancialMovementDirectionHint.INCOMING -> candidate to observed
            null -> return event
        }
        return TransferEventFact(
            amountMinor = event.amountMinor,
            source = source,
            destination = destination,
            feeMinor = event.feeMinor,
            confidence = event.confidence,
            evidence = event.evidence
        )
    }

    fun canApply(event: TransferEventFact, sourceId: String?, destinationId: String?): Boolean {
        if (sourceId == null || destinationId == null || sourceId == destinationId ||
            !understanding.isUserOwned(event.source.entityKey) ||
            !understanding.isUserOwned(event.destination.entityKey)) return false
        if (!isBankToWallet(event)) return true
        val owned = consent.confirmedRevisions().keys
        val source = accounts.listAccounts().firstOrNull { it.id == sourceId }
        if (source?.type != AccountType.BANK || sourceId !in owned) return false
        // A provider title cannot identify which of several confirmed bank accounts sent money.
        val sameProvider = accounts.listAccounts().filter {
            it.type == AccountType.BANK && it.id in owned &&
                com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
                    .resolveAccount(it.name).providerKey == event.source.providerKey
        }
        if (sameProvider.size != 1 || sameProvider.single().id != sourceId) return false
        return verdict(event, destinationId) == OwnedTransferRecipientPolicy.Verdict.OWNED
    }

    private fun verdict(event: TransferEventFact, destinationId: String): OwnedTransferRecipientPolicy.Verdict {
        val owned = consent.confirmedRevisions().keys
        val wallets = accounts.listAccounts().filter { it.id in owned && it.type == AccountType.MOBILE_WALLET }
        val name = app.getSharedPreferences("pesatrack_preferences", Context.MODE_PRIVATE)
            .getString("profile_name", null)
        return OwnedTransferRecipientPolicy.assess(
            event.recipientPhone, event.recipientName, destinationId, wallets, name
        )
    }

    private fun isBankToWallet(event: TransferEventFact) =
        event.destination.accountTypeHint == AccountType.MOBILE_WALLET &&
            (event.source.accountTypeHint == AccountType.BANK ||
                // Smaller institutions can be selected as banks by the user even
                // when the provider registry has no canonical bank category.
                (event.source.accountTypeHint == AccountType.OTHER && event.recipientPhone != null))
}
