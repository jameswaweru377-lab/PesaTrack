package com.kedevjimmy.pesatrack.ingestion

import org.junit.Assert.*
import org.junit.Test

class PartnerReceiptTest {
    private val wallet = "XZ02345678 Confirmed. Ksh85.00 sent to Equity Paybill Account for account 001234 on 2/2/26 at 6:04 PM. New M-PESA balance is Ksh915.00"
    private val bank = "Confirmed. Payment of KES 85 to Sample Supplies Till Number 001234 has been received. Ref XZ02345678 on 02/02/2026 at 18:04"
    private fun payment() = requireNotNull(PartnerReceipt.parse("MPESA", wallet))
    private fun receipt(body: String = bank) = requireNotNull(PartnerReceipt.parse("EQUITY", body))

    @Test fun oneLabelInEitherOrder() {
        val rows = listOf(payment(), receipt(), receipt())
        assertEquals("Sample Supplies", PartnerReceipt.match(rows, 8500L))
        assertEquals("Sample Supplies", PartnerReceipt.match(rows.reversed(), 8500L))
        assertTrue(receipt().acknowledgement)
        assertFalse(payment().acknowledgement)
    }

    @Test fun timeAndAmountAreInsufficient() {
        for (conflict in listOf(bank.replace("001234", "1234"), bank.replace("XZ0", "YY0"),
                bank.replace("85", "86"))) {
            assertNull(PartnerReceipt.match(listOf(payment(), receipt(conflict)), 8500L))
        }
        assertNull(PartnerReceipt.match(listOf(payment(), receipt()), 8600L))
        assertNull(PartnerReceipt.match(listOf(payment(), receipt(), receipt(bank.replace("Sample", "Other"))), 8500L))
        assertNull(PartnerReceipt.parse("UNKNOWN", bank))
        assertNull(PartnerReceipt.parse("EQUITY", bank.replace(" to ", " from ")))
        assertNull(PartnerReceipt.parse("EQUITY", bank.replace("XZ02345678", "XZ0")))
        assertNull(PartnerReceipt.match(listOf(payment(), requireNotNull(PartnerReceipt.parse("KCB", bank))), 8500L))
    }
}
