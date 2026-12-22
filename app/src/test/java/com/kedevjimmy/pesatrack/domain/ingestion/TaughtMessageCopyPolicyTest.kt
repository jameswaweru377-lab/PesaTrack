package com.kedevjimmy.pesatrack.domain.ingestion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaughtMessageCopyPolicyTest {
    private val sms = RecordedMessageRow("interpreted_historical_financial_message", 1_000_000L, 50_000L, null, "zuri", null, true)
    private val alert = sms.copy(sourceKind = "interpreted_financial_notification", receivedAtEpochMs = 1_002_000L)
    private val ruleAlert = alert.copy(sourceKind = "configured_notification", accountId = null, ruleId = "r1", sameText = false)
    private fun copy(row: RecordedMessageRow, incoming: RecordedMessageRow = sms, rules: Set<String> = emptySet()) =
        TaughtMessageCopyPolicy.isCopy(row, incoming, rules)

    @Test fun oneMessageSeenTwiceIsACopy() {
        assertTrue(copy(alert))
        assertTrue(copy(sms, alert))
        assertTrue(copy(ruleAlert, rules = setOf("r1")))
        assertTrue(copy(ruleAlert.copy(sourceKind = "historical_sms", receivedAtEpochMs = 1_000_000L)))
    }

    @Test fun differentPaymentsAreNotCopies() {
        assertFalse(copy(sms.copy(receivedAtEpochMs = 1_000_500L)))
        assertFalse(copy(alert.copy(receivedAtEpochMs = 1_200_000L)))
        assertFalse(copy(alert.copy(sameText = false)))
        assertFalse(copy(alert.copy(amountMinor = 50_001L)))
        assertFalse(copy(alert.copy(transactionCode = "DEMO1A"), sms.copy(transactionCode = "DEMO2B")))
        assertFalse(copy(ruleAlert, rules = setOf("another")))
        assertFalse(copy(sms.copy(sourceKind = "manual_setup")))
    }
}
