package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** All amounts here are invented. */
class ActivityPolishTest {
    private val zone = TimeZone.getTimeZone("Africa/Nairobi")
    private fun date(year: Int, month: Int, day: Int, hour: Int = 0) = Calendar.getInstance(zone).apply {
        clear(); set(year, month, day, hour, 0, 0)
    }.timeInMillis

    @Test fun reviewShowsHowManyWaitAndNeverHidesUnsortedMoney() {
        assertNull("Nothing waits, so there is no mark", activityReviewBadge(0L, 0))
        assertEquals("2", activityReviewBadge(0L, 2))
        assertEquals("2", activityReviewBadge(10_00L, 2))
        assertEquals("Received money nobody has named still asks", "!", activityReviewBadge(1_781_555L, 0))
        assertEquals("99+", activityReviewBadge(0L, 120))
    }

    @Test fun everyFilterThatLeftTheMainRowIsStillBehindTheFilterButton() {
        assertEquals(listOf("All", "Money Out", "Money In", "Transfers", "Needs Review"), brownActivityWaveFilters.map { it.key })
        assertEquals(listOf("M-Pesa", "Fees", "Unresolved Credits", "Owed to me", "Repayments"), brownActivitySecondaryFilters.map { it.key })
    }

    @Test fun barsNameTheirDaysAndStopAtTheEndOfTheMonth() {
        fun labels(year: Int, month: Int) = activityFlowBuckets(ReportPeriod.MONTH, date(year, month, 1), date(year + 1, month, 1), zone).map { it.label }
        assertEquals(listOf("1–7", "8–14", "15–21", "22–28", "29–31"), labels(2026, Calendar.DECEMBER))
        assertEquals(listOf("1–7", "8–14", "15–21", "22–28"), labels(2026, Calendar.FEBRUARY))
        assertEquals("29", labels(2028, Calendar.FEBRUARY).last())
    }

    @Test fun weeksStillToComeHoldTheirPlaceWithoutAnAmount() {
        val start = date(2027, Calendar.JANUARY, 1)
        assertEquals(listOf("8–14", "15–21", "22–28", "29–31"), activityLabelsAhead(ReportPeriod.MONTH, start, start + 1, zone))
        assertEquals("A finished month has nothing ahead", emptyList<String>(), activityLabelsAhead(ReportPeriod.MONTH, start, date(2027, Calendar.FEBRUARY, 2), zone))
    }

    @Test fun theBiggestBarIsLitAndNoneWhenNothingWasSpent() {
        fun bars(vararg spent: Long) = spent.map { ActivityWeekBar("", 0L, it) }
        assertEquals(1, biggestBar(bars(500, 900, 100)))
        assertEquals("The first of two equal ones", 0, biggestBar(bars(900, 900)))
        assertEquals(-1, biggestBar(bars(0, 0)))
        assertEquals(-1, biggestBar(emptyList()))
    }

    @Test fun barAmountsAreShortAndRounded() {
        assertEquals("0", KesMoneyFormat.short(0))
        assertEquals("540", KesMoneyFormat.short(54_000))
        assertEquals("999", KesMoneyFormat.short(99_949))
        assertEquals("1K", KesMoneyFormat.short(99_950))
        assertEquals("3.9K", KesMoneyFormat.short(385_000))
        assertEquals("14.2K", KesMoneyFormat.short(1_420_000))
        assertEquals("200K", KesMoneyFormat.short(20_000_000))
        assertEquals("1M", KesMoneyFormat.short(99_995_000))
        assertEquals("1.5M", KesMoneyFormat.short(150_000_000))
    }

    @Test fun earlierWeeksAreSevenDaysApart() {
        val now = date(2027, Calendar.JANUARY, 1, 12)
        val seven = activityPeriodRange(ReportPeriod.WEEK, date(2027, Calendar.JANUARY, 1), zone)
        assertEquals("It ends today, not on a Saturday", date(2026, Calendar.DECEMBER, 26) to date(2027, Calendar.JANUARY, 2),
            seven.startEpochMs to seven.endExclusiveEpochMs)
        assertEquals(seven.startEpochMs, activityPeriodRange(ReportPeriod.WEEK, activityWeekAnchor(date(2027, Calendar.JANUARY, 1), 1), zone).endExclusiveEpochMs)
        assertEquals(7, activityFlowBuckets(ReportPeriod.WEEK, date(2027, Calendar.JANUARY, 1), date(2027, Calendar.JANUARY, 1) + 1, zone).size)
        assertEquals(emptyList<String>(), activityLabelsAhead(ReportPeriod.WEEK, date(2027, Calendar.JANUARY, 1), date(2027, Calendar.JANUARY, 1) + 1, zone))
        assertEquals(now, activityWeekAnchor(now, 0))
        val week = reportPeriodRange(ReportPeriod.WEEK, now, zone)
        val before = reportPeriodRange(ReportPeriod.WEEK, activityWeekAnchor(now, 1), zone)
        assertEquals("Last week ends where this one starts", week.startEpochMs, before.endExclusiveEpochMs)
        assertEquals("27 Dec – 2 Jan", activityWeekLabel(week.copy(
            startEpochMs = date(2026, Calendar.DECEMBER, 27), endExclusiveEpochMs = date(2027, Calendar.JANUARY, 3)), zone))
        assertEquals("Never a week that has not come", now, activityWeekAnchor(now, -3))
    }
}
