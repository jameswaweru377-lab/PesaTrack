package com.kedevjimmy.pesatrack.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceChainTest {
    private val hour = 3_600_000L
    private fun at(hours: Int, seconds: Int = 0) = 1_788_000_000_000L + hours * hour + seconds * 1_000L
    private fun stated(hours: Int, balance: Long, move: Long?, seconds: Int = 0) = StatedBalance(at(hours, seconds), balance, move)
    private fun differences(vararg steps: StatedBalance, loose: List<LooseMove> = emptyList(), uncertain: List<Long> = emptyList()) =
        BalanceChain.gaps(steps.toList(), loose, uncertain).map { it.differenceMinor }

    @Test fun paymentsThatFollowEachOtherAddUp() =
        assertTrue(differences(stated(0, 1_000, 1_000), stated(1, 700, -300), stated(2, 1_200, 500)).isEmpty())

    @Test fun aMissingPaymentIsFoundOnceAndOnlyWhereItHappened() {
        val gap = BalanceChain.gaps(listOf(stated(0, 1_000, 0), stated(1, 700, -300), stated(5, 400, -100), stated(6, 300, -100))).single()
        assertEquals(-200L, gap.differenceMinor)
        assertEquals(at(1), gap.fromEpochMs); assertEquals(at(5), gap.toEpochMs)
    }

    @Test fun missingMoneyInIsFound() = assertEquals(listOf(250L), differences(stated(0, 1_000, 0), stated(1, 1_150, -100)))

    @Test fun oneBalanceAloneProvesNothing() = assertTrue(differences(stated(0, 1_000, -50)).isEmpty())

    @Test fun paymentsInTheSameMinuteMayArriveInAnyOrder() =
        assertTrue(differences(stated(0, 1_000, 0), stated(1, 500, -100, 1), stated(1, 600, -300, 2), stated(1, 900, -100, 3)).isEmpty())

    @Test fun oneMessageOutOfOrderIsNotMissingMoney() =
        assertTrue(differences(stated(0, 1_000, 0), stated(2, 600, -100), stated(3, 700, -300), stated(4, 500, -100)).isEmpty())

    @Test fun theSameBalanceTwiceIsOneMessageSeenTwice() =
        assertTrue(differences(stated(0, 1_000, 0), stated(1, 700, -300), stated(1, 700, -300)).isEmpty())

    @Test fun aPaymentTypedByHandExplainsTheDifference() {
        val typed = listOf(LooseMove(at(1), -200L), LooseMove(at(1), -50L))
        assertTrue(differences(stated(0, 1_000, 0), stated(2, 700, -100), loose = typed).isEmpty())
        assertEquals("Only one of them was needed, and it is used once", listOf(-200L),
            differences(stated(0, 1_000, 0), stated(1, 700, -100), stated(2, 400, -100), loose = typed))
        assertEquals("Typed for another day", listOf(-200L),
            differences(stated(0, 1_000, 0), stated(2, 700, -100), loose = listOf(LooseMove(at(30), -200L))))
    }

    @Test fun nothingIsClaimedWhereTheAmountIsNotCertain() {
        assertTrue(differences(stated(0, 1_000, 0), stated(2, 300, -100), uncertain = listOf(at(1))).isEmpty())
        assertTrue(differences(stated(0, 1_000, 0), stated(2, 300, null)).isEmpty())
        assertTrue("An overdraft paid the rest", differences(stated(0, 1_000, 0), stated(1, 0, -3_000)).isEmpty())
        assertEquals("An earlier doubt does not hide a later gap", listOf(-200L),
            differences(stated(0, 1_000, 0), stated(2, 300, -100), stated(4, 50, -50), uncertain = listOf(at(1))))
    }
}
