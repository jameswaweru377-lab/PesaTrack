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
}
