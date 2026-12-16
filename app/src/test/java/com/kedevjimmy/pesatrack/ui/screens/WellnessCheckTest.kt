package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.*
import org.junit.Test

class WellnessCheckTest {
    @Test fun unavailableIsDifferentFromLow() {
        assertEquals(1, supportedChecks(listOf(HomeSignal("Debt", null, ""), HomeSignal("Spending", 0, ""))))
        assertEquals(0, supportedChecks(emptyList()))
    }
    @Test fun checkDestinationsAreDistinct() {
        assertEquals("reports", checkDestination("Spending"))
        assertEquals("goals", checkDestination("Savings"))
        assertEquals("debts", checkDestination("Debt"))
        assertEquals("activity", checkDestination("Cash flow"))
        assertEquals("plan", checkDestination("Unknown"))
    }
}
