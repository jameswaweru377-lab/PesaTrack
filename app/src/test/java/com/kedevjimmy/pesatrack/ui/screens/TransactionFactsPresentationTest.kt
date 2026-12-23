package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class TransactionFactsPresentationTest {
    @Test fun payeeIsNeverInferredWhenMissing() {
        assertEquals("Not identified", transactionFactsPayee(null))
        assertEquals("Not identified", transactionFactsPayee("  "))
        assertEquals("Erick Odhiambo", transactionFactsPayee(" Erick Odhiambo "))
    }

    @Test fun financialMeaningIsNotFlattenedIntoEverydayExpense() {
        assertEquals("Payment amount", transactionFactsAmountTitle("EXPENSE", false))
        assertEquals("Transfer amount", transactionFactsAmountTitle("TRANSFER", false))
        assertEquals("Amount received", transactionFactsAmountTitle("INCOME", false))
        assertEquals("Amount received", transactionFactsAmountTitle("EXPENSE", true))
        assertEquals("Refund", transactionFactsKind("BUY_GOODS", "REFUND"))
        assertEquals("Money sent", transactionFactsKind("SEND_MONEY", null))
    }

    @Test fun sourceNeverClaimsAnUnknownProvider() {
        assertEquals("M-Pesa", transactionFactsChannel("M-Pesa", "SMS"))
        assertEquals("SMS record", transactionFactsChannel("Not identified", "SMS"))
        assertEquals("Notification", transactionFactsChannel("Not identified", "NOTIFICATION"))
        assertEquals("Not identified", transactionFactsChannel("", "UNKNOWN"))
    }

    @Test fun everySavedSourceNameIsRecognised() {
        listOf("sms", "live_sms", "historical_sms", "historical_financial_message")
            .forEach { assertEquals(it, "SMS record", transactionSourceLabel(it)) }
        listOf("mpesa_notification", "financial_notification", "configured_notification")
            .forEach { assertEquals(it, "Notification", transactionSourceLabel(it)) }
        assertEquals("Statement", transactionSourceLabel("statement_import"))
        listOf("manual_entry", "manual_setup").forEach { assertEquals(it, "Manual entry", transactionSourceLabel(it)) }
        assertEquals("Worked out from your balance", transactionSourceLabel("unseen_money"))
        listOf("", "test", "something_new").forEach { assertEquals(it, "Not identified", transactionSourceLabel(it)) }
    }

    @Test fun balanceIsHistoricalAndMayBeMissing() {
        assertEquals("Balance unknown", formatTransactionDetailBalance(null))
        assertTrue(transactionFactsBalanceHelp(null).contains("No balance"))
        assertTrue(transactionFactsBalanceHelp(351322L).contains("may no longer be current"))
    }

    @Test fun dateNeverSubstitutesCurrentTimeForMissingTimestamp() {
        assertEquals("Not provided", transactionFactsDate(0L, Locale.ENGLISH))
        assertEquals("Not provided", transactionFactsDate(-1L, Locale.ENGLISH))
        assertTrue(transactionFactsDate(1760000000000L, Locale.ENGLISH).contains("2025"))
    }
}
