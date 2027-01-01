package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class EmeraldActivityFlowBucketsTest {
    private val zone = TimeZone.getTimeZone("Africa/Nairobi")
    private fun date(day: Int, hour: Int = 0) = Calendar.getInstance(zone).apply {
        clear()
        set(2026, Calendar.DECEMBER, day, hour, 0, 0)
    }.timeInMillis

    @Test fun currentMonthBinsCoverRecordedDaysExactlyWithoutFutureValues() {
        val buckets = activityFlowBuckets(ReportPeriod.MONTH, date(1), date(22, 12), zone)
        assertEquals(listOf("1–7", "8–14", "15–21", "22–28"), buckets.map { it.label })
        assertEquals(date(1), buckets.first().startEpochMs)
        assertEquals(date(22, 12) + 1, buckets.last().endExclusiveEpochMs)
        assertTrue(buckets.zipWithNext().all { (a, b) -> a.endExclusiveEpochMs == b.startEpochMs })
    }

    @Test fun futureMonthHasNoInventedZeroBins() {
        assertTrue(activityFlowBuckets(ReportPeriod.MONTH, date(1), date(1) - 1, zone).isEmpty())
    }
}
