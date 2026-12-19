package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V2ChartsTest {
    @Test
    fun ringGroupsTheTailIntoOtherAndFractionsAddToOne() {
        val slices = ringSlices(
            listOf("Food" to 500L, "Rent" to 300L, "Fuel" to 100L, "Airtime" to 50L,
                "Fun" to 30L, "Gifts" to 20L, "Nothing" to 0L, "Refund" to -40L),
            otherLabel = "Other"
        )
        assertEquals(listOf("Food", "Rent", "Fuel", "Airtime", "Other"), slices.map { it.label })
        assertEquals(50L, slices.last().amountMinor)
        assertEquals(1f, slices.sumOf { it.fraction.toDouble() }.toFloat(), 0.0001f)
    }

    @Test
    fun ringIsEmptyWhenNothingWasSpent() {
        assertTrue(ringSlices(emptyList(), "Other").isEmpty())
        assertTrue(ringSlices(listOf("Food" to 0L), "Other").isEmpty())
    }

    @Test
    fun daysBucketByTheirOwnBoundariesAndIgnoreOutsiders() {
        val day = 86_400_000L
        val starts = List(8) { it * day }
        val sums = bucketByDay(
            listOf(
                0L to 100L,            // first millisecond of day 0
                day - 1 to 50L,        // last millisecond of day 0
                day to 70L,            // first millisecond of day 1
                6 * day + 5 to 30L,    // today
                7 * day to 999L,       // after the window
                -1L to 999L,           // before the window
                2 * day to 0L,         // zero is ignored
                3 * day to -20L        // refunds are not spending
            ),
            starts
        )
        assertEquals(listOf(150L, 70L, 0L, 0L, 0L, 0L, 30L), sums)
    }

    @Test
    fun weekBoundariesCoverSevenDaysEndingToday() {
        val starts = homeWeekDayStarts(1_800_000_000_000L)
        assertEquals(8, starts.size)
        assertTrue(starts.zipWithNext().all { (a, b) -> b > a })
        assertTrue(1_800_000_000_000L in starts[6] until starts[7])
    }

    @Test
    fun hiddenWeekBarsHaveOneHeightWhateverWasSpent() {
        val quiet = weekBarShares(listOf(0L, 100L, 0L, 0L, 0L, 0L, 50L), hidden = true)
        val busy = weekBarShares(listOf(900_000L, 1L, 45_000L, 0L, 7L, 300L, 2_000_000L), hidden = true)
        assertEquals(7, quiet.size)
        assertEquals(quiet, busy)
        assertEquals(1, quiet.toSet().size)
    }

    @Test
    fun visibleWeekBarsFollowSpendingWithAVisibleFloor() {
        val shares = weekBarShares(listOf(200L, 100L, 0L, 50L, 0L, 0L, 400L), hidden = false)
        assertEquals(listOf(0.5f, 0.25f, 0.06f, 0.125f, 0.06f, 0.06f, 1f), shares)
        assertTrue(weekBarShares(emptyList(), hidden = false).isEmpty())
    }
}
