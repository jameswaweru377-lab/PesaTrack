package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyStoryTest {
    private val full = MoneyStory(true, 0L, true, null, emptyList(), 1000L, 2, null, 900L, StoryPayment("Sample Shop", 500L, 0L),
        listOf("Rent" to 500L), List(7) { it.toLong() }, 20L, 4)

    @Test fun aPageWithNothingToSayIsLeftOut() {
        assertEquals(StoryPage.entries.toList(), full.pages)
        assertEquals(listOf(StoryPage.COVER, StoryPage.SLIP), full.copy(incomeMinor = 0L, outMinor = 0L, biggest = null, groups = emptyList(),
            weekdays = null, feesMinor = 0L).pages)
        assertEquals(listOf(StoryPage.COVER, StoryPage.MONEY_OUT, StoryPage.BIGGEST, StoryPage.CHAPATI, StoryPage.SLIP), full.copy(ofYear = false).pages)
    }

    @Test fun anUnknownTotalStaysUnknown() {
        assertNull(full.copy(outMinor = null).leftMinor)
        assertEquals(-100L, full.copy(outMinor = 1100L).leftMinor)
        assertNull(perHundred(5L, 0L))
        assertEquals(94, perHundred(92_150_000L, 98_400_000L))
        assertEquals(100, perHundred(Long.MAX_VALUE, Long.MAX_VALUE))
    }

    @Test fun missingMonthsAreNamedAndAMonthStillRunningIsNot() {
        fun month(at: Long, total: Long?, finished: Boolean = true) = ReportMonth(at, "", total, null, finished)
        assertEquals(2L to listOf(4L), storyGaps(listOf(month(1, null), month(2, 10), month(3, 20), month(4, null), month(5, 5), month(6, null, false))))
        assertEquals(null to emptyList<Long>(), storyGaps(listOf(month(1, 10), month(2, 20))))
        assertEquals(null to emptyList<Long>(), storyGaps(listOf(month(1, null))))
    }

    @Test fun weekdaysAddUpFromMondayAndOneUnknownDayMakesAllUnknown() {
        // 2 November 2026 was a Monday, at midnight in Nairobi.
        val monday = 1_793_566_800_000L
        fun day(plus: Int, spent: Long?) = HomeDay(monday + plus * 86_400_000L, spent, 0L, emptyList(), true)
        assertEquals(listOf(12L, 0L, 0L, 0L, 5L, 0L, 1L), weekdayTotals(listOf(day(0, 10), day(4, 5), day(6, 1), day(7, 2))))
        assertNull(weekdayTotals(listOf(day(0, 10), day(1, null))))
    }
}
