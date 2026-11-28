package com.kedevjimmy.pesatrack.domain.interpretation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invented messages, no real names, phones or reference IDs. */
class GenericTransferMessageShapesTest {
    @Test fun genericBankToWalletTransferIdentifiesTwoAccountLegs() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Example Bank",
            body = "Bank to M-Pesa transfer of KES 5,000 to +254700000001 " +
                "(SAMPLE OWNER) successfully processed. Reference ID TXN123456; " +
                "M-Pesa reference ID ABC123XYZ9."
        )
        val transfer = result.events.single() as TransferEventFact
        assertEquals(500_000L, transfer.amountMinor)
        assertEquals("Example Bank", transfer.source.displayName)
        assertEquals("SAFARICOM_MPESA", transfer.destination.providerKey)
        assertTrue(result.semanticAssessment!!.references.any { it.value == "ABC123XYZ9" })
        assertEquals("+254700000001", transfer.recipientPhone)
        assertEquals("SAMPLE OWNER", transfer.recipientName)
    }

    @Test fun providerNeutralWalletTransferKeepsFullRecipientEvidenceWithoutParentheses() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Example Bank",
            body = "Bank to M-Pesa transfer of KES 2,900 to 0711111111 " +
                "SAMPLE OWNER PERSON successfully processed. Transaction reference RFI1234567, " +
                "M-Pesa reference ID WLT123XYZ9."
        )
        val transfer = result.events.single() as TransferEventFact
        assertEquals(290_000L, transfer.amountMinor)
        assertEquals("+254711111111", transfer.recipientPhone)
        assertEquals("SAMPLE OWNER PERSON", transfer.recipientName)
        assertTrue(result.semanticAssessment!!.references.any { it.value == "WLT123XYZ9" })
    }

    @Test fun genericReceivedMessageStopsCounterpartyAtReferenceMetadata() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Example Wallet",
            body = "You've received KES 3,000 from SAMPLE SENDER. " +
                "Transaction reference ID TXN567890, M-Pesa reference ID ABC123XYZ9."
        )
        val receipt = result.events.single() as ReceiptEventFact
        assertEquals(300_000L, receipt.amountMinor)
        assertEquals("SAMPLE SENDER", receipt.counterparty)
    }

    @Test fun genericPaidToMessageSeparatesBeneficiaryAccountFromMerchantName() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Example Bank",
            body = "KES 5,000 paid to SAMPLE MERCHANT account 5391 on 27/10/2026 at 11:42. " +
                "Reference ABC123XYZ9."
        )
        val payment = result.events.single() as PaymentEventFact
        assertEquals(500_000L, payment.amountMinor)
        assertEquals("SAMPLE MERCHANT", payment.counterparty)
        assertEquals("5391", payment.accountReference)
    }

    @Test fun aBankToWalletRequestWithoutCompletionDoesNotPostTransfer() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Example Bank",
            body = "Bank to M-Pesa transfer of KES 5,000 to +254700000001 " +
                "is pending approval. Reference ID TXN123456."
        )
        assertFalse(result.events.any { it is TransferEventFact })
    }

    @Test fun bankWordingFromUnidentifiedSourceDoesNotProveItsAccount() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Unidentified Service",
            body = "Bank to M-Pesa transfer of KES 5,000 to +254700000001 " +
                "successfully processed. Reference ID TXN123456."
        )
        assertFalse(result.events.any { it is TransferEventFact })
    }

    /**
     * Regression for a classification audit finding: "...transferred to
     * account X" wording alone was enough to post a neutral TRANSFER even
     * when X's ownership could not be confirmed, which could hide a real
     * third-party payment from spending. The destination here ("998877")
     * is not a recognized provider, so ownershipHint stays UNKNOWN; this
     * must stay an uncertain movement rather than a confident TRANSFER
     * (and must not silently become a confident PAYMENT either).
     */
    @Test fun transferToUnconfirmedAccountWordingStaysUncertainInsteadOfTransfer() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Example Bank",
            body = "KES 15,000 has been transferred to 998877 account " +
                "on 28/11/2026. Reference ABC123XYZ9."
        )
        assertFalse(result.events.any { it is TransferEventFact })
        assertFalse(result.events.any { it is PaymentEventFact })
        val movement = result.events.single() as UnresolvedFinancialEventFact
        assertEquals(1_500_000L, movement.amountMinor)
        assertEquals(FinancialMovementDirectionHint.OUTGOING, movement.directionHint)
        assertEquals(InterpretationConfidence.LOW, movement.confidence)
        assertEquals("Example Bank", movement.observedAccount?.displayName)
    }

    /**
     * Companion regression: a destination the registry *can* confirm as
     * user-owned (M-Pesa here) must keep posting as a neutral TRANSFER, with
     * no income or spending created, exactly as before this fix.
     */
    @Test fun transferToConfirmedOwnWalletStillPostsAsNeutralTransfer() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Example Bank",
            body = "KES 5,000 has been transferred to M-Pesa account " +
                "on 28/11/2026. Reference ABC123XYZ9."
        )
        val transfer = result.events.single() as TransferEventFact
        assertEquals(500_000L, transfer.amountMinor)
        assertEquals("Example Bank", transfer.source.displayName)
        assertEquals("SAFARICOM_MPESA", transfer.destination.providerKey)
        assertEquals(AccountOwnershipHint.USER_OWNED, transfer.destination.ownershipHint)
        assertEquals(InterpretationConfidence.HIGH, transfer.confidence)
    }
}
