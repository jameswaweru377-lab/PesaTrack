package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ActivityV2DataTest {
    @Test fun selectablePeriodsUseExistingReportRanges() {
        val zone = TimeZone.getTimeZone("Africa/Nairobi")
        val anchor = Calendar.getInstance(zone).apply { clear(); set(2026, Calendar.DECEMBER, 18) }.timeInMillis
        assertEquals(listOf(ReportPeriod.WEEK, ReportPeriod.MONTH, ReportPeriod.YEAR), activityV2Periods)
        val week = reportPeriodRange(ReportPeriod.WEEK, anchor, zone)
        val month = reportPeriodRange(ReportPeriod.MONTH, anchor, zone)
        val year = reportPeriodRange(ReportPeriod.YEAR, anchor, zone)
        assertTrue(anchor in week.startEpochMs until week.endExclusiveEpochMs)
        assertTrue(anchor in month.startEpochMs until month.endExclusiveEpochMs)
        assertTrue(anchor in year.startEpochMs until year.endExclusiveEpochMs)
        assertTrue(year.startEpochMs < month.startEpochMs)
    }

    @Test fun curveQueriesStrictlyIncreasingEndpointsAndExactEnd() {
        assertEquals(listOf(12L, 14L, 16L, 18L, 21L), activityCurveEnds(10L, 21L))
        assertEquals(listOf(11L), activityCurveEnds(10L, 11L))
        assertTrue(activityCurveEnds(10L, 10L).isEmpty())
        assertTrue(activityCurveEnds(11L, 10L).isEmpty())
    }
}
