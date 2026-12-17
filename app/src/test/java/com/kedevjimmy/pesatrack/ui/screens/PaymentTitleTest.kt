package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentTitleTest {
    @Test fun paymentSuffixIsEvidenceOnly() {
        assertEquals("Sample Traders Ltd", paymentTitle("PAY_BILL", "Sample Traders Ltd FOR Account 00073"))
        assertEquals("Sample School", paymentTitle("SENT_MONEY", "Sample School for account Lab supplies"))
        assertEquals("Sample", paymentTitle("PAY_BILL", "Sample for account"))
    }

    @Test fun preserveOtherWordsAndNonPayments() {
        val name = "Tools for Accountants"
        assertEquals(name, paymentTitle("PAY_BILL", name))
        val memo = "Sample for account 77"
        assertEquals(memo, paymentTitle("RECEIVED", memo))
        assertEquals("For Account", paymentTitle("PAY_BILL", "For Account"))
        assertEquals(null, paymentTitle("PAY_BILL", null))
    }
}
