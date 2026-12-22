package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseThreePlanningPresentationTest {
    @Test fun aOneCentBudgetOverrunIsNotRoundedAway() {
        val pace = requireNotNull(planBudgetPace(listOf(10_001L), listOf(10_000L), 31))
        assertEquals(10_001L, pace.spent)
        assertEquals(10_000L, pace.limit)
        assertEquals(322L, pace.plannedPerDay)
        assertTrue(pace.overLimit)
        assertFalse(requireNotNull(planBudgetPace(listOf(10_000L), listOf(10_000L), 31)).overLimit)
    }

    @Test fun absentOrOverflowingBudgetCannotBecomeAZeroPace() {
        assertNull(planBudgetPace(emptyList(), emptyList(), 30))
        assertNull(planBudgetPace(listOf(Long.MAX_VALUE, 1L), listOf(5L, 5L), 30))
        assertNull(planBudgetPace(listOf(0L), listOf(0L), 30))
    }

    @Test fun olderAndEstimatedEvidenceNeverBecomeUnknownOrLiveBalances() {
        val now = 20L * 24 * 60 * 60 * 1000
        assertEquals(WalletEvidence.UNKNOWN, walletEvidence(null, PaydayBalanceQuality.OBSERVED, now, now))
        assertEquals(WalletEvidence.OLDER, walletEvidence(0L, PaydayBalanceQuality.OBSERVED, 0L, now))
        assertEquals(WalletEvidence.RECORDED, walletEvidence(0L, PaydayBalanceQuality.USER_ENTERED, now, now))
        assertEquals(WalletEvidence.ESTIMATED, walletEvidence(5L, PaydayBalanceQuality.RECONSTRUCTED, now, now))
    }
}
