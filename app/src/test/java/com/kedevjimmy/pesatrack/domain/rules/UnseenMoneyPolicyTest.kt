package com.kedevjimmy.pesatrack.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invented amounts, in cents. */
class UnseenMoneyPolicyTest {
    private val minute = 60_000L
    private fun paidIn(key: String, at: Long, amount: Long) = AccountMovement(key, at, inMinor = amount)
    private fun paidOut(key: String, at: Long, amount: Long) = AccountMovement(key, at, outMinor = amount)
    private fun gaps(opening: Long, vararg rows: AccountMovement, check: BalanceCheck? = null) =
        UnseenMoneyPolicy.gaps(opening, rows.toList(), check)

    @Test fun theWholeTransferIsNewWhenTheAccountWasEmpty() =
        assertEquals(mapOf("move" to 500_000L), gaps(0L, paidOut("move", 100 * minute, 500_000L)))

    @Test fun onlyTheDifferenceIsNewWhenSomeWasThere() =
        assertEquals(mapOf("move" to 300_000L), gaps(200_000L, paidOut("move", 100 * minute, 500_000L)))

    @Test fun nothingIsAskedWhenTheAccountCanCoverIt() {
        assertTrue(gaps(500_000L, paidOut("move", 100 * minute, 500_000L)).isEmpty())
        assertTrue(gaps(0L, paidIn("pay", minute, 500_000L), paidOut("move", 100 * minute, 500_000L)).isEmpty())
    }

    @Test fun aSecondShortfallStartsFromZeroNotFromTheFirst() =
        assertEquals(mapOf("one" to 100L, "two" to 250L),
            gaps(0L, paidOut("one", 100 * minute, 100L), paidOut("two", 200 * minute, 250L)))

    @Test fun moneyReportedMinutesLateStillCoversTheTransfer() {
        assertTrue(gaps(0L, paidOut("move", 100 * minute, 500L), paidIn("pay", 105 * minute, 500L)).isEmpty())
        assertEquals("Money that came much later did not pay for it", mapOf("move" to 500L),
            gaps(0L, paidOut("move", 100 * minute, 500L), paidIn("pay", 180 * minute, 500L)))
    }

    @Test fun onePaymentSeenTwiceIsNotTwoShortfalls() {
        assertTrue(gaps(500L, paidOut("sms", 100 * minute, 500L), paidOut("alert", 101 * minute, 500L)).isEmpty())
        assertEquals(mapOf("later" to 500L),
            gaps(500L, paidOut("first", 100 * minute, 500L), paidOut("later", 200 * minute, 500L)))
    }

    @Test fun anOverdrawnAccountProvesNothing() =
        assertTrue(gaps(-1L, paidOut("move", 100 * minute, 500L)).isEmpty())

    @Test fun aHigherBalanceThanExpectedIsUnseenMoneyToo() {
        val check = BalanceCheck("check", 800L)
        assertEquals(mapOf("check" to 300L), gaps(1_000L, paidOut("move", 100 * minute, 500L), check = check))
        assertEquals("Both kinds together", mapOf("move" to 500L, "check" to 800L),
            gaps(0L, paidOut("move", 100 * minute, 500L), check = check))
        assertTrue("A lower balance is not money in", gaps(900L, check = check).isEmpty())
        assertTrue(gaps(800L, check = check).isEmpty())
    }

    @Test(expected = ArithmeticException::class)
    fun impossibleTotalsAreRefusedNotWrapped() {
        gaps(Long.MAX_VALUE, paidIn("pay", minute, 1L))
    }
}
