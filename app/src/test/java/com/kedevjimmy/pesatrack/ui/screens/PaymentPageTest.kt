package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which page a payment gets and what it asks. Invented records only. */
class PaymentPageTest {
    private fun row(direction: String = "EXPENSE", type: String = "BUY_GOODS", review: String = "AUTO_CLASSIFIED",
        category: String = "SHOPPING", relation: String? = null) = StoredTransaction(
        id = 1, transactionCode = "SAMPLE0001", fingerprint = "f", type = type, amountMinor = 124_000, feeMinor = 0, balanceMinor = null,
        counterparty = "Sample Mart", counterpartyPhone = null, occurredAtText = null, occurredAtEpochMs = 1, receivedAtEpochMs = 1,
        sourcePackage = null, sourceKind = "sms", direction = direction, category = category, reviewState = review, ruleId = null,
        planningMonth = null, reversalOfCode = null, accountId = null, linkedAccountId = null, payCycleId = null,
        cycleCandidateReason = null, cycleOverride = null, relationType = relation)

    @Test fun eachRecordGetsItsOwnPage() {
        assertEquals(PaymentKind.OUT, paymentKind(row(), false))
        assertEquals(PaymentKind.IN, paymentKind(row("INCOME", "RECEIVED"), false))
        assertEquals(PaymentKind.MOVED, paymentKind(row("TRANSFER"), false))
        assertEquals("A confirmed pair is moved money on both sides", PaymentKind.MOVED, paymentKind(row("INCOME", "RECEIVED"), true))
        assertEquals("A refund comes in", PaymentKind.IN, paymentKind(row("NEUTRAL", "OTHER", relation = "REFUND"), false))
        assertEquals("Never called paid or received without knowing", PaymentKind.OTHER, paymentKind(row("NEUTRAL", "OTHER"), false))
    }

    @Test fun onlyAnUnexplainedPaymentIsAskedAbout() {
        assertTrue(needsGroup(row(review = "NEEDS_REVIEW"), PaymentKind.OUT, false))
        assertTrue(needsGroup(row(category = "UNCATEGORIZED"), PaymentKind.OUT, false))
        assertFalse(needsGroup(row(), PaymentKind.OUT, false))
        assertFalse(needsGroup(row(category = "UNCATEGORIZED"), PaymentKind.OUT, true))
        assertFalse(needsGroup(row(review = "EXCLUDED", category = "UNCATEGORIZED"), PaymentKind.OUT, false))
        assertFalse(needsGroup(row("INCOME", review = "NEEDS_REVIEW"), PaymentKind.IN, false))
        assertFalse(needsGroup(row(review = "NEEDS_REVIEW", relation = "DEBT_REPAYMENT"), PaymentKind.OUT, false))
    }

    @Test fun aSlipIsStampedOnlyWithWhatIsKnown() {
        assertEquals(R.string.slip_paid, slipStamp(row(), PaymentKind.OUT, false))
        assertEquals(R.string.slip_received, slipStamp(row("INCOME", "RECEIVED"), PaymentKind.IN, false))
        assertEquals(R.string.slip_moved, slipStamp(row("TRANSFER"), PaymentKind.MOVED, false))
        assertEquals("Money that went back is never stamped as paid", R.string.slip_returned, slipStamp(row(), PaymentKind.OUT, true))
        assertEquals(R.string.slip_returned, slipStamp(row("INCOME", "REVERSAL"), PaymentKind.IN, false))
        assertEquals(null, slipStamp(row(review = "NEEDS_REVIEW"), PaymentKind.OUT, false))
        assertEquals(null, slipStamp(row("NEUTRAL", "OTHER"), PaymentKind.OTHER, false))
    }

    @Test fun anUnknownAccountIsNeverDrawnAsARealOne() {
        assertEquals(PaymentPlace.UNKNOWN, accountPlace(null))
        assertEquals(PaymentPlace.KIOSK, accountPlace(MoneyAccount("a", "M-Pesa", AccountType.MOBILE_WALLET)))
        assertEquals("KCB M-Pesa is a bank product", PaymentPlace.BANK, accountPlace(MoneyAccount("b", "KCB M-Pesa", AccountType.MOBILE_WALLET)))
        assertEquals(PaymentPlace.JAR, accountPlace(MoneyAccount("c", "Sample savings", AccountType.SAVINGS)))
        assertEquals(PaymentPlace.PERSON, otherPlace("SENT_MONEY"))
        assertEquals(PaymentPlace.SHOP, otherPlace("PAY_BILL"))
    }
}
