package com.kedevjimmy.pesatrack.domain.interpretation

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.rules.MirrorTransactionMatcher
import com.kedevjimmy.pesatrack.domain.rules.MirrorTransactionObservation
import com.kedevjimmy.pesatrack.domain.rules.OwnedMirrorObservation
import com.kedevjimmy.pesatrack.domain.rules.OwnedMirrorTransfer
import com.kedevjimmy.pesatrack.domain.rules.OwnedMirrorTransferPolicy
import com.kedevjimmy.pesatrack.domain.rules.OwnedTransferRecipientPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankToWalletEvidenceBaselineTest {
    @Test
    fun equityRedactedPaymentRetainsExplicitRecipientPhoneAndName() {
        val fixture = fixture(3, "equity_transfer_mpesa_reference")
        val payment = interpret(fixture).events.single() as PaymentEventFact
        assertEquals("KENYAN_BANK_EQUITY", payment.source.providerKey)
        assertEquals(fixture.fields()["COUNTERPARTY"].asString, payment.counterparty)
        assertEquals("+254700000001", payment.counterpartyPhone)
    }

    @Test
    fun equityPaymentWithBothRefsButNoRecipientPhoneDoesNotInventOne() {
        val fixture = fixture(3, "equity_transfer_long_currency_wording")
        val payment = interpret(fixture).events.single() as PaymentEventFact
        assertEquals("KENYAN_BANK_EQUITY", payment.source.providerKey)
        assertEquals(fixture.fields()["COUNTERPARTY"].asString, payment.counterparty)
        assertNull(payment.counterpartyPhone)
    }

    @Test
    fun equityRedactedBodyDoesNotCollapseBankAndWalletReferences() {
        val fixture = fixture(3, "equity_transfer_mpesa_reference")
        val references = checkNotNull(interpret(fixture).semanticAssessment).references
        val expected = fixture.fields()
        assertTrue("Independently labeled bank reference missing",
            references.any { it.value == expected["BANK_REFERENCE"].asString && !isWalletLabel(it.label) })
        assertTrue("Independently labeled M-PESA reference missing",
            references.any { it.value == expected["EXTERNAL_REFERENCE"].asString && isWalletLabel(it.label) })
    }

    @Test
    fun kcbPublicAnchorReferenceAndFeeDoNotEstablishRecipientOwnership() {
        val fixture = fixture(4, "kcb_send_to_mpesa_public_template")
        val result = interpret(fixture)
        // A parser-level transfer candidate is not a decision to post both owned legs.
        val transfer = result.events.filterIsInstance<TransferEventFact>().single()
        assertEquals("KENYAN_BANK_KCB", transfer.source.providerKey)
        assertEquals("SAFARICOM_MPESA", transfer.destination.providerKey)
        assertEquals(150_000L, transfer.amountMinor)
        assertEquals(2_000L, transfer.feeMinor)
        assertNull(transfer.recipientPhone)
        assertNull(transfer.recipientName)
        assertTrue(checkNotNull(result.semanticAssessment).references.any {
            it.value == fixture.fields()["REFERENCE"].asString
        })
        val wallet = MoneyAccount(
            id = "example-wallet",
            name = "Example mobile wallet",
            type = AccountType.MOBILE_WALLET,
            identifier = "+254700000001"
        )
        assertEquals(OwnedTransferRecipientPolicy.Verdict.UNCERTAIN,
            OwnedTransferRecipientPolicy.assess(
                transfer.recipientPhone, transfer.recipientName, wallet.id,
                listOf(wallet), "Sample Beneficiary"
            ))
    }

    @Test
    fun exactArchivedRecipientPhoneIsOwnershipEvidenceOnlyForTheConfirmedWallet() {
        val payment = interpret(fixture(3, "equity_transfer_mpesa_reference")).events.single() as PaymentEventFact
        val wallet = MoneyAccount(
            id = "example-wallet",
            name = "Example mobile wallet",
            type = AccountType.MOBILE_WALLET,
            identifier = "+254700000001"
        )
        fun assess(phone: String?, accounts: List<MoneyAccount>) =
            OwnedTransferRecipientPolicy.assess(
                phone, payment.counterparty, wallet.id, accounts, payment.counterparty
            )

        assertEquals(OwnedTransferRecipientPolicy.Verdict.OWNED,
            assess(payment.counterpartyPhone, listOf(wallet)))
        assertEquals(OwnedTransferRecipientPolicy.Verdict.EXTERNAL,
            assess(payment.counterpartyPhone, listOf(wallet.copy(identifier = "+254700000002"))))
        assertEquals(OwnedTransferRecipientPolicy.Verdict.UNCERTAIN,
            assess("***0001", listOf(wallet)))
        assertEquals(OwnedTransferRecipientPolicy.Verdict.UNCERTAIN,
            assess(payment.counterpartyPhone, emptyList()))
    }

    @Test
    fun bankReferenceAloneDoesNotCorroborateTheDistinctWalletReceiptReference() {
        val fields = fixture(3, "equity_transfer_mpesa_reference").fields()
        val bankRef = fields["BANK_REFERENCE"].asString
        val walletRef = fields["EXTERNAL_REFERENCE"].asString
        val debit = mirrorObservation(bankRef, "EXPENSE", "example-bank")
        val credit = mirrorObservation(walletRef, "INCOME", "example-wallet")
        assertFalse(MirrorTransactionMatcher.isMirror(debit, credit))
        assertFalse(MirrorTransactionMatcher.isMirror(debit.copy(transactionCode = null), credit))
        val debitWithSharedWalletEvidence = debit.copy(externalReferences = setOf(walletRef))
        assertTrue(MirrorTransactionMatcher.isMirror(debitWithSharedWalletEvidence, credit))
        assertTrue(MirrorTransactionMatcher.isMirror(credit, debitWithSharedWalletEvidence))
    }

    @Test
    fun exactSharedReferenceStillRequiresConfirmedEndpointsAndUnprotectedMovements() {
        val ref = fixture(3, "equity_transfer_mpesa_reference").fields()["EXTERNAL_REFERENCE"].asString
        val debit = OwnedMirrorObservation(2_000_000L, "EXPENSE", "example-bank", null, setOf(ref))
        val credit = OwnedMirrorObservation(2_000_000L, "INCOME", "example-wallet", null, setOf(ref))
        val confirmed = setOf("example-bank", "example-wallet")
        val expected = OwnedMirrorTransfer("example-bank", "example-wallet")
        assertNull(OwnedMirrorTransferPolicy.resolve(debit, credit, setOf("example-bank")))
        assertNull(OwnedMirrorTransferPolicy.resolve(debit, credit.copy(protected = true), confirmed))
        assertNull(OwnedMirrorTransferPolicy.resolve(debit, credit.copy(references = emptySet()), confirmed))
        assertEquals(expected, OwnedMirrorTransferPolicy.resolve(debit, credit, confirmed))
        assertEquals(expected, OwnedMirrorTransferPolicy.resolve(credit, debit, confirmed))
    }

    private fun mirrorObservation(code: String?, direction: String, account: String) =
        MirrorTransactionObservation(
            amountMinor = 2_000_000L,
            occurredAtEpochMs = 1_000_000L,
            receivedAtEpochMs = 1_000_000L,
            sourceKind = "interpreted_financial_notification",
            sourcePackage = null,
            transactionCode = code,
            type = if (direction == "EXPENSE") "PAID" else "RECEIVED",
            counterparty = null,
            counterpartyPhone = null,
            direction = direction,
            accountIds = setOf(account)
        )

    private fun isWalletLabel(label: String?): Boolean = label.orEmpty().replace("-", "").startsWith("MPESA ", ignoreCase = true)

    private fun fixture(version: Int, id: String): JsonObject {
        val path = "/message-packs/ke/fixtures-v$version.json"
        return checkNotNull(javaClass.getResourceAsStream(path)).bufferedReader().use { reader ->
            JsonParser.parseReader(reader).asJsonArray.map { it.asJsonObject }
                .single { it["id"].asString == id }
        }
    }

    private fun JsonObject.fields() = getAsJsonObject("expectedFields")

    private fun interpret(fixture: JsonObject) = FinancialMessageInterpreter.interpret(
        title = fixture["title"].asString,
        body = fixture["body"].asString
    )
}
