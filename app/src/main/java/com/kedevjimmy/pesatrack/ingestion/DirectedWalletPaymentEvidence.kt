package com.kedevjimmy.pesatrack.ingestion

import android.database.sqlite.SQLiteDatabase
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialField
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMessageInterpretation
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialSemanticIntent
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialSemanticRole
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentRouteHint
import com.kedevjimmy.pesatrack.domain.interpretation.TransferEventFact
import com.kedevjimmy.pesatrack.domain.messagepack.MessageParseRoute
import com.kedevjimmy.pesatrack.domain.model.AccountType
import java.util.Locale

/** Single-notice direction and rail evidence. Never infers account ownership. */
internal object DirectedWalletPaymentEvidence {
    private val completeKenyanPhone = Regex("""(?:\+?254[17]\d{8}|0[17]\d{8})""")
    private val stableReference = Regex("[A-Z0-9][A-Z0-9-]{4,31}")
    private const val DIRECTION_RULE = "payment.transaction_credited_to.counterparty"
    private val transferOnlyIntents = setOf(
        FinancialSemanticIntent.TRANSFER,
        FinancialSemanticIntent.PAYMENT,
        FinancialSemanticIntent.FEE,
        FinancialSemanticIntent.BALANCE_UPDATE
    )

    fun hasCompletePhone(value: String?): Boolean = value?.trim()?.matches(completeKenyanPhone) == true

    /** Even an ambiguous reviewed wallet payment must not take the older phone-only shortcut. */
    fun isReviewedPayment(payment: PaymentEventFact, result: FinancialMessageInterpretation): Boolean {
        val provenance = result.parseProvenance
        return payment.source.accountTypeHint == AccountType.BANK &&
            payment.source.providerKey != null &&
            payment.source.providerKey == provenance.productIdentity &&
            provenance.route == MessageParseRoute.TEMPLATE &&
            provenance.eventKind == "PAYMENT" &&
            provenance.extractedFields.any { it.field == "BANK_REFERENCE" } &&
            provenance.extractedFields.any { it.field == "EXTERNAL_REFERENCE" }
    }

    fun candidate(payment: PaymentEventFact, result: FinancialMessageInterpretation): DirectedWalletPayment? {
        if (!isReviewedPayment(payment, result) || result.events.singleOrNull() != payment ||
            payment.routeHint != PaymentRouteHint.PERSON_TO_PERSON || payment.amountMinor <= 0L ||
            payment.feeMinor < 0L || !payment.accountReference.isNullOrBlank() ||
            payment.evidence.none { it.field == FinancialField.COUNTERPARTY && it.ruleId == DIRECTION_RULE }) return null

        val phone = payment.counterpartyPhone?.takeIf(completeKenyanPhone::matches) ?: return null
        val semantic = result.semanticAssessment ?: return null
        if (semantic.primaryIntent != FinancialSemanticIntent.TRANSFER ||
            semantic.role != FinancialSemanticRole.NEW_EVENT ||
            !transferOnlyIntents.containsAll(semantic.intents)) return null
        val fields = result.parseProvenance.extractedFields
        val bankRef = fields.singleOrNull { it.field == "BANK_REFERENCE" }?.value?.let(::reference) ?: return null
        val walletRef = fields.singleOrNull { it.field == "EXTERNAL_REFERENCE" }?.value?.let(::reference) ?: return null
        if (bankRef == walletRef ||
            semantic.references.none { it.value == bankRef && !isMpesaRef(it.label) } ||
            semantic.references.none { it.value == walletRef && isMpesaRef(it.label) }) return null

        val wallet = FinancialProviderRegistry.referenceForProviderKey("SAFARICOM_MPESA") ?: return null
        return DirectedWalletPayment(
            transfer = TransferEventFact(
                amountMinor = payment.amountMinor,
                source = payment.source,
                destination = wallet,
                feeMinor = payment.feeMinor,
                confidence = payment.confidence,
                evidence = payment.evidence,
                recipientPhone = phone,
                recipientName = payment.counterparty
            ),
            bankReference = bankRef,
            references = setOf(bankRef, walletRef)
        )
    }

    private fun reference(raw: String): String? =
        raw.trim().uppercase(Locale.ROOT).takeIf(stableReference::matches)

    private fun isMpesaRef(label: String?): Boolean =
        label.orEmpty().uppercase(Locale.ROOT).filter(Char::isLetterOrDigit) in
            setOf("MPESAREF", "MPESAREFERENCE", "MPESAREFID", "MPESAREFERENCEID")
}

internal data class DirectedWalletPayment(
    val transfer: TransferEventFact,
    val bankReference: String,
    val references: Set<String>
) {
    /** Run under the existing canonical transaction; a reference is a search key, not identity. */
    fun priorLedgerEvidence(
        db: SQLiteDatabase,
        originalCode: String?,
        sourceAccountId: String,
        walletAccountId: String,
        occurredAtEpochMs: Long
    ): DirectedPriorLedgerEvidence {
        val sourceCode = originalCode?.trim()?.uppercase(Locale.ROOT)
        val walletReference = references.single { it != bankReference }
        val keys = references + listOfNotNull(sourceCode)
        val values = keys.toTypedArray()
        val parameters = keys.joinToString(",") { "?" }
        return db.rawQuery(
            """
            SELECT transaction_code, amount_minor, fee_minor, type, direction, account_id,
                   linked_account_id, occurred_at_epoch_ms, counterparty_phone
            FROM transactions
            WHERE id IN (
                SELECT id FROM transactions WHERE transaction_code IN ($parameters)
                UNION
                SELECT transaction_id FROM transaction_external_references WHERE reference_value IN ($parameters)
            )
            LIMIT 2
            """.trimIndent(),
            values + values
        ).use { rows ->
            if (!rows.moveToFirst()) return@use DirectedPriorLedgerEvidence.NEW
            if (rows.count != 1 || rows.getLong(1) != transfer.amountMinor) {
                return@use DirectedPriorLedgerEvidence.CONFLICT
            }

            val code = rows.getString(0)
            val feeMatches = rows.getLong(2) == transfer.feeMinor
            val type = rows.getString(3)
            val direction = rows.getString(4)
            val accountId = rows.getString(5)
            val linkedAccountId = rows.getString(6)
            val priorTime = rows.getLong(7)
            val sameMinute = priorTime > 0L && occurredAtEpochMs > 0L &&
                kotlin.math.abs(priorTime - occurredAtEpochMs) <=
                com.kedevjimmy.pesatrack.domain.rules.MirrorTransactionMatcher.MAX_TIME_DELTA_MS
            val sameBankTransfer = code == bankReference && feeMatches && direction == "TRANSFER" &&
                accountId == sourceAccountId && linkedAccountId == walletAccountId && priorTime == occurredAtEpochMs
            val sameBankPayment = sourceCode != null && code == sourceCode && feeMatches &&
                direction == "EXPENSE" && accountId == sourceAccountId && linkedAccountId == null &&
                priorTime == occurredAtEpochMs && rows.getString(8) == transfer.recipientPhone
            val sameWalletReceipt = code == walletReference && type == "RECEIVED" && direction == "INCOME" &&
                accountId == walletAccountId && linkedAccountId == null && sameMinute

            if (sameBankTransfer || sameBankPayment || sameWalletReceipt) DirectedPriorLedgerEvidence.MATCHED_EXISTING
            else DirectedPriorLedgerEvidence.CONFLICT
        }
    }
}

internal enum class DirectedPriorLedgerEvidence { NEW, MATCHED_EXISTING, CONFLICT }