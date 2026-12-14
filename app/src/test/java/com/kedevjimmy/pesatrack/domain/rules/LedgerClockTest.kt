package com.kedevjimmy.pesatrack.domain.rules

import com.kedevjimmy.pesatrack.domain.ingestion.TransactionDateResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class LedgerClockTest {
    // 31 Dec 2026 23:30 EAT = 31 Dec 20:30 UTC; 1 Jan 2027 00:30 EAT = 31 Dec 21:30 UTC.
    private val lateOnNewYearsEveEat = 1_798_749_000_000L
    private val justAfterMidnightEat = 1_798_752_600_000L

    private fun <T> withPhoneZone(id: String, block: () -> T): T {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(id))
        try { return block() } finally { TimeZone.setDefault(saved) }
    }

    @Test fun planningMonthFollowsNairobiNotThePhoneZone() {
        for (phone in listOf("UTC", "Asia/Dubai", "America/New_York", "Africa/Nairobi")) {
            withPhoneZone(phone) {
                assertEquals(phone, "2026-12", PlanningPeriodResolver.resolve(lateOnNewYearsEveEat, 0))
                assertEquals(phone, "2027-01", PlanningPeriodResolver.resolve(justAfterMidnightEat, 0))
            }
        }
    }

    @Test fun smsTimesAreReadAsNairobiTime() {
        for (phone in listOf("UTC", "Asia/Dubai", "Africa/Nairobi")) {
            withPhoneZone(phone) {
                assertEquals(phone, justAfterMidnightEat,
                    TransactionDateResolver.resolve("1/1/27 at 12:30 AM", fallbackEpochMs = 0L))
            }
        }
    }

    @Test fun pinningMakesNairobiTheDefaultAndIsIdempotent() {
        withPhoneZone("UTC") {
            assertTrue(LedgerClock.pinProcessDefault())
            assertEquals(LedgerClock.ZONE_ID, TimeZone.getDefault().id)
            assertFalse(LedgerClock.pinProcessDefault())
        }
    }
}
