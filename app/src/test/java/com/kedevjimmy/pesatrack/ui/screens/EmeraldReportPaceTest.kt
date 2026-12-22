package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmeraldReportPaceTest {
    @Test fun terminalSamplesUseActualComparableCutoffAndNeverExtrapolate() {
        val range = ReportPeriodRange(100, 200, 0, "period")
        val window = ReportComparisonWindow(160, 60, true)
        val reads = mutableListOf<Pair<Long, Long>>()
        val pace = reportPaceSeries(range, window) { start, end -> reads.add(start to end); end - start }
        assertEquals(listOf(0L, 15L, 30L, 45L, 60L), pace?.current)
        assertEquals(listOf(0L, 15L, 30L, 45L, 60L), pace?.prior)
        assertEquals(160L, reads.filter { it.first == 100L }.maxOf { it.second })
        assertEquals(60L, reads.filter { it.first == 0L }.maxOf { it.second })
    }

    @Test fun unavailablePriorIsNotInventedAsZero() {
        val range = ReportPeriodRange(100, 200, 0, "period")
        assertNull(reportPaceSeries(range, ReportComparisonWindow(150, null, true)) { _, _ -> 500L }?.prior)
        assertNull(reportPaceSeries(range, ReportComparisonWindow(100, null, true)) { _, _ -> error("No future reads") })
    }
}
