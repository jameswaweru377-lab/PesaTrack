package com.kedevjimmy.pesatrack.ui.screens

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportMonthsTest {
    private val zone = TimeZone.getTimeZone("Africa/Nairobi")
    private fun day(year: Int, month: Int, day: Int) = Calendar.getInstance(zone).apply { clear(); set(year, month - 1, day, 12, 0) }.timeInMillis
    private fun month(total: Long?, finished: Boolean = true) = ReportMonth(0L, "", total, null, finished)

    @Test fun usualMonthLeavesOutMissingAndUnfinishedMonths() {
        assertEquals(700L, usualMonth(listOf(month(600), month(null), month(800), month(50, finished = false))))
        assertNull(usualMonth(listOf(month(600), month(50, finished = false))))
        assertNull(usualMonth(listOf(month(Long.MAX_VALUE), month(1))))
    }

    @Test fun aMonthIsComparedOnlyWithRecordsRightBeforeIt() {
        val months = listOf(month(600), month(800), month(null), month(500), month(100), month(20, finished = false))
        assertEquals(listOf(null, 200L, null, null, -400L, null), months.indices.map { monthChange(months, it) })
    }

    @Test fun arrowsMoveOnePeriodAndStopAtToday() {
        val now = day(2026, 12, 23)
        fun label(period: ReportPeriod, at: Long) = reportPeriodRange(period, at, zone)
        val november = reportStep(ReportPeriod.MONTH, now, false, now, zone)!!
        assertEquals(label(ReportPeriod.MONTH, day(2026, 11, 5)), label(ReportPeriod.MONTH, november))
        assertEquals(label(ReportPeriod.MONTH, now), label(ReportPeriod.MONTH, reportStep(ReportPeriod.MONTH, november, true, now, zone)!!))
        ReportPeriod.entries.forEach { assertNull(it.name, reportStep(it, now, true, now, zone)) }

        val june = reportStep(ReportPeriod.SIX_MONTHS, now, false, now, zone)!!
        assertEquals(label(ReportPeriod.SIX_MONTHS, day(2026, 6, 30)), label(ReportPeriod.SIX_MONTHS, june))
        assertEquals(label(ReportPeriod.SIX_MONTHS, now), label(ReportPeriod.SIX_MONTHS, reportStep(ReportPeriod.SIX_MONTHS, june, true, now, zone)!!))
        // The next six months would end after today, so they end this month.
        val september = day(2026, 9, 1)
        assertEquals(now, reportStep(ReportPeriod.SIX_MONTHS, september, true, now, zone))
    }
}
