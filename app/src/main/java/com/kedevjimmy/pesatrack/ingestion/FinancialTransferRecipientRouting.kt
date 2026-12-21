package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import android.provider.Telephony
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMessageInterpretation
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMovementDirectionHint
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentRouteHint
import com.kedevjimmy.pesatrack.domain.interpretation.TransferEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.UnresolvedFinancialEventFact
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.KenyanBankDirectory
import com.kedevjimmy.pesatrack.domain.rules.OwnedTransferRecipientPolicy

/** Supplements the existing provider-neutral interpreter with actual account identity. */
internal class FinancialTransferRecipientRouting(context: Context) {
    private val app = context.applicationContext
    private val accounts = AccountStore.get(app)
    private val consent = AccountOwnershipConsentStore(app)
    private val understanding = FinancialUnderstandingStore.get(app)

    fun directedWalletPayment(
        payment: PaymentEventFact,
        interpretation: FinancialMessageInterpretation,
        sourceKind: String,
        sourcePackage: String?
    ): DirectedWalletPayment? {
        val proven = DirectedWalletPaymentEvidence.candidate(payment, interpretation) ?: return null
        val verifiedInbox = sourceKind == HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE
        val verifiedSmsNotice = sourceKind == MpesaNotificationListenerService.SOURCE_FINANCIAL_NOTIFICATION &&
            !sourcePackage.isNullOrBlank() &&
            sourcePackage == runCatching { Telephony.Sms.getDefaultSmsPackage(app) }.getOrNull()
        if (!verifiedInbox && !verifiedSmsNotice) return null

        val event = proven.transfer
        // Do not let accountIdFor create/provider-match an entity for this path.
        val sourceId = understanding.entityByKey(event.source.entityKey)?.confirmedAccountId ?: return null
        val destinationId = understanding.entityByKey(event.destination.entityKey)?.confirmedAccountId ?: return null
        return proven.takeIf { canApplyDirected(event, sourceId, destinationId) }
    }

    private fun canApplyDirected(event: TransferEventFact, sourceId: String, destinationId: String): Boolean {
        if (sourceId == destinationId || !understanding.isUserOwned(event.source.entityKey) ||
            !understanding.isUserOwned(event.destination.entityKey)) return false
        val provider = event.source.providerKey ?: return false
        val active = accounts.listAccounts()
        val confirmed = consent.confirmedRevisions().keys
        val source = active.singleOrNull { it.id == sourceId && it.type == AccountType.BANK && it.id in confirmed }
            ?: return false
        val wallet = active.singleOrNull { it.id == destinationId && it.type == AccountType.MOBILE_WALLET && it.id in confirmed }
            ?: return false
        if (!DirectedWalletPaymentEvidence.hasCompletePhone(wallet.identifier)) return false

        // The bank's saved display name is not its identity. Read actual
        // confirmed provider bindings, then reject known same-bank aliases.
        val mappedBanks = PesaTrackDatabase.get(app).readableDatabase.rawQuery(
            """
            SELECT DISTINCT f.confirmed_account_id
            FROM financial_entities f JOIN money_accounts a ON a.id = f.confirmed_account_id
            WHERE f.provider_key = ? AND f.ownership_hint = 'USER_OWNED' AND a.enabled = 1 AND a.type = 'BANK'
            """.trimIndent(),
            arrayOf(provider)
        ).use { rows -> buildSet { while (rows.moveToNext()) add(rows.getString(0)) } }
        if (mappedBanks != setOf(sourceId)) return false
        val catalogId = KenyanBankDirectory.matchSender(source.name)?.id
        if (active.any { other ->
            other.id != sourceId && other.type == AccountType.BANK &&
                (other.name.equals(source.name, ignoreCase = true) ||
                    FinancialProviderRegistry.resolveAccount(other.name).providerKey == provider ||
                    (catalogId != null && KenyanBankDirectory.matchSender(other.name)?.id == catalogId))
        }) return false
        return verdict(event, destinationId) == OwnedTransferRecipientPolicy.Verdict.OWNED
    }

    fun route(event: FinancialEventFact, occurredAtEpochMs: Long): FinancialEventFact {
        if (event is UnresolvedFinancialEventFact) {
            return promoteIfAlreadyConfirmedOwnTransfer(event, occurredAtEpochMs)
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

    fun canApply(
        event: TransferEventFact,
        sourceId: String?,
        destinationId: String?,
        directedPayment: Boolean = false
    ): Boolean {
        if (directedPayment) return sourceId != null && destinationId != null &&
            canApplyDirected(event, sourceId, destinationId)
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
