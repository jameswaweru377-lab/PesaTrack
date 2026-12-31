package com.kedevjimmy.pesatrack.domain.rules

import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageScanRangeTest {
    private val nairobi = TimeZone.getTimeZone("Africa/Nairobi")
    private fun from(range: MessageScanRange, now: String = "2026-12-31T15:30:00Z") =
        Instant.ofEpochMilli(range.startEpochMs(Instant.parse(now).toEpochMilli(), nairobi)).toString()

    @Test fun eachChoiceStartsAtMidnightInNairobi() {
        assertEquals("2026-12-23T21:00:00Z", from(MessageScanRange.WEEK))
        assertEquals("2026-11-29T21:00:00Z", from(MessageScanRange.MONTH))
        assertEquals("2026-10-30T21:00:00Z", from(MessageScanRange.TWO_MONTHS))
        assertEquals("2026-09-29T21:00:00Z", from(MessageScanRange.THREE_MONTHS))
        assertEquals("2025-12-30T21:00:00Z", from(MessageScanRange.YEAR))
    }

    @Test fun allReadsFromTheFirstMessage() = assertEquals(0L, MessageScanRange.ALL.startEpochMs(1L, nairobi))
}
