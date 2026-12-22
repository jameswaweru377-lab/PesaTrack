package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class ReportPeriodPolicyTest {
    private val zone = TimeZone.getTimeZone("Africa/Nairobi")

    @Test fun `month scope uses local calendar boundaries and previous month`() {
        val range = reportPeriodRange(ReportPeriod.MONTH, epoch(2026, 11, 4), zone)
        assertEquals(epoch(2026, 11, 1), range.startEpochMs)
        assertEquals(epoch(2026, 12, 1), range.endExclusiveEpochMs)
        assertEquals(epoch(2026, 10, 1), range.previousStartEpochMs)
        assertEquals("November 2026", range.label)
    }

    @Test fun `six month scope includes selected calendar month and compares equal duration`() {
        val range = reportPeriodRange(ReportPeriod.SIX_MONTHS, epoch(2026, 11, 4), zone)
        assertEquals(epoch(2026, 6, 1), range.startEpochMs)
        assertEquals(epoch(2026, 12, 1), range.endExclusiveEpochMs)
        assertEquals(epoch(2025, 12, 1), range.previousStartEpochMs)
    }

    @Test fun `year and week follow calendar boundaries not fixed day durations`() {
        val year = reportPeriodRange(ReportPeriod.YEAR, epoch(2024, 2, 29), zone)
        assertEquals(epoch(2024, 1, 1), year.startEpochMs)
        assertEquals(epoch(2025, 1, 1), year.endExclusiveEpochMs)
        assertEquals(epoch(2023, 1, 1), year.previousStartEpochMs)

        val week = reportPeriodRange(ReportPeriod.WEEK, epoch(2026, 11, 4), zone)
        assertTrue(week.startEpochMs < epoch(2026, 11, 4))
        assertEquals(7L * 24 * 60 * 60 * 1000, week.endExclusiveEpochMs - week.startEpochMs)
        assertEquals(7L * 24 * 60 * 60 * 1000, week.startEpochMs - week.previousStartEpochMs)
    }

    @Test fun `trend scale retains fractional thousands and rounds small values`() {
        assertEquals("1.67K", reportsTrendAxisLabel(5_000.0 / 3.0, Locale.US))
        assertEquals("3.33K", reportsTrendAxisLabel(10_000.0 / 3.0, Locale.US))
        assertEquals("5.00K", reportsTrendAxisLabel(5_000.0, Locale.US))
        assertEquals("667", reportsTrendAxisLabel(2_000.0 / 3.0, Locale.US))
        assertEquals("1.50M", reportsTrendAxisLabel(1_500_000.0, Locale.US))
    }

    @Test fun partialMonthUsesTheSameLocalTimeAndClosedMonthsStayWhole() {
        val now = epoch(2026, 12, 15) + 9 * 3600000L
        val current = reportPeriodRange(ReportPeriod.MONTH, now, zone)
        val window = reportComparisonWindow(ReportPeriod.MONTH, current, now, zone)
        assertEquals(now + 1, window.endExclusive)
        assertEquals(epoch(2026, 11, 15) + 9 * 3600000L + 1, window.priorEndExclusive)
        val closed = reportPeriodRange(ReportPeriod.MONTH, epoch(2026, 11, 1), zone)
        assertEquals(closed.startEpochMs, reportComparisonWindow(ReportPeriod.MONTH, closed, now, zone).priorEndExclusive)
    }

    @Test fun noFalseBaselineForShortMonthFutureOrLeapDay() {
        for (date in listOf(epoch(2026, 3, 31), epoch(2024, 2, 29))) {
            val period = if (date == epoch(2024, 2, 29)) ReportPeriod.YEAR else ReportPeriod.MONTH
            val range = reportPeriodRange(period, date, zone)
            assertNull(reportComparisonWindow(period, range, date, zone).priorEndExclusive)
        }
        val future = reportPeriodRange(ReportPeriod.MONTH, epoch(2027, 1, 1), zone)
        assertNull(reportComparisonWindow(ReportPeriod.MONTH, future, epoch(2026, 12, 1), zone).priorEndExclusive)
    }

    @Test fun fractionalChangesKeepDirection() {
        assertEquals("<1% higher", spendingChangeLabel(10001, 10000))
        assertEquals("<1% lower", spendingChangeLabel(9999, 10000))
        assertEquals("Same", spendingChangeLabel(10000, 10000))
        assertNull(spendingChangeLabel(50, 0))
    }

    private fun epoch(year: Int, month: Int, day: Int): Long = Calendar.getInstance(zone).apply {
        clear()
        set(year, month - 1, day)
    }.timeInMillis

    @Test fun `comparison is unavailable without an actual previous spending baseline`() {
        assertNull(reportSpendingChangePercent(10_000, 0))
        assertEquals(-25, reportSpendingChangePercent(15_000, 20_000))
        assertEquals(50, reportSpendingChangePercent(30_000, 20_000))
    }

    @Test fun `trend buckets stay inside expected period and preserve six months`() {
        val months = reportTrendBuckets(ReportPeriod.SIX_MONTHS, epoch(2026, 11, 4), zone)
        assertEquals(6, months.size)
        assertEquals(epoch(2026, 6, 1), months.first().startEpochMs)
        assertEquals(epoch(2026, 12, 1), months.last().endExclusiveEpochMs)

        val year = reportTrendBuckets(ReportPeriod.YEAR, epoch(2024, 2, 29), zone)
        assertEquals(12, year.size)
        assertEquals(epoch(2024, 1, 1), year.first().startEpochMs)
        assertEquals(epoch(2025, 1, 1), year.last().endExclusiveEpochMs)
    }

    @Test fun phaseTwoDayRangeHasExclusiveBoundaryAndAlignedPreviousDay() {
        val zone = java.util.TimeZone.getTimeZone("UTC")
        val before = java.time.Instant.parse("2026-11-04T00:00:00Z").toEpochMilli()
        val midday = java.time.Instant.parse("2026-11-04T12:00:00Z").toEpochMilli()
        val after = java.time.Instant.parse("2026-11-05T00:00:00Z").toEpochMilli()
        val previous = java.time.Instant.parse("2026-11-03T00:00:00Z").toEpochMilli()
        val period = ReportPeriod.valueOf("DAY")
        val range = reportPeriodRange(period, midday, zone)
        assertEquals(before, range.startEpochMs)
        assertEquals(after, range.endExclusiveEpochMs)
        assertEquals(previous, range.previousStartEpochMs)
        val trend = reportTrendBuckets(period, midday, zone)
        assertEquals(7, trend.size)
        assertEquals(before, trend.last().startEpochMs)
        assertEquals(after, trend.last().endExclusiveEpochMs)
    }
}
