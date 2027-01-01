package com.kedevjimmy.pesatrack.planning

import org.junit.Assert.assertEquals
import org.junit.Test

/** Invented amounts. Each pair is what a month's bill came to and what was paid that month. */
class BillAdvancePolicyTest {
    private val rent = 1_000_000L
    private fun ahead(vararg months: Pair<Long, Long>) = BillAdvancePolicy.ahead(months.toList(), rent)

    @Test fun aSecondPaymentInAMonthCountsForTheNext() {
        assertEquals(rent, ahead(rent to 2 * rent))
        assertEquals(0L, ahead(rent to rent))
    }

    @Test fun payingEarlyEveryMonthStaysOneAhead() {
        assertEquals(rent, ahead(rent to 2 * rent, rent to rent, rent to rent))
        // The month that was paid ahead is then skipped.
        assertEquals(0L, ahead(rent to 2 * rent, rent to 0L))
    }

    @Test fun aLateRentIsSettledBeforeAnythingIsAhead() {
        assertEquals(0L, ahead(rent to rent, rent to 0L, rent to 2 * rent))
    }

    @Test fun monthsBeforeTheFirstPaymentAreNotOwed() {
        assertEquals(rent, ahead(rent to 0L, rent to 0L, rent to 2 * rent))
    }

    @Test fun smallDifferencesNeverAddUp() {
        val over = rent to rent + 200_000L
        assertEquals(0L, ahead(over, over, over, over, over, over))
        // A dearer rent than last month's does not eat the early payment.
        assertEquals(rent, ahead(rent to rent - 20_000L, rent to 2 * rent))
    }

    @Test fun noPlannedAmountMeansNothingAhead() {
        assertEquals(0L, BillAdvancePolicy.ahead(listOf(0L to 500_000L), 0L))
    }
}
