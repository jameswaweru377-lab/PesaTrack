package com.kedevjimmy.pesatrack.domain.rules

import com.kedevjimmy.pesatrack.domain.ingestion.TransactionDateResolver
import java.time.Instant
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerClockTest {
    private val computerZone = TimeZone.getDefault()
    private val zones = listOf("UTC", "Asia/Dubai", "America/New_York", "Africa/Nairobi")
    private fun at(time: String) = Instant.parse(time).toEpochMilli()
    private fun phone(id: String) = TimeZone.setDefault(TimeZone.getTimeZone(id))

    @After fun restore() {
        TimeZone.setDefault(computerZone)
        LedgerClock.useKenyanTime(computerZone.id)
        TimeZone.setDefault(computerZone)
    }

    @Test fun aMessagesTimeIsKenyanWhateverThePhoneIsSetTo() = zones.forEach {
        phone(it)
        assertEquals(it, at("2026-12-31T20:59:00Z"), TransactionDateResolver.resolve("31/12/26 at 11:59 PM", 0L))
        assertEquals(it, at("2026-12-31T21:01:00Z"), TransactionDateResolver.resolve("1/1/27 at 12:01 AM", 0L))
    }

    @Test fun theMonthTurnsAtMidnightInKenya() = zones.forEach {
        phone(it)
        assertEquals(it, "2026-12", PlanningPeriodResolver.resolve(at("2026-12-31T20:59:00Z"), 0))
        assertEquals(it, "2027-01", PlanningPeriodResolver.resolve(at("2026-12-31T21:01:00Z"), 0))
    }

    @Test fun remindersKeepToTheHourWhereThePersonIs() {
        val morningInKenya = at("2027-01-15T05:30:00Z")
        phone("America/New_York")
        LedgerClock.useKenyanTime()
        assertEquals("Africa/Nairobi", TimeZone.getDefault().id)
        assertEquals("Half past midnight in New York", 0, LedgerClock.phoneHour(morningInKenya))
        LedgerClock.useKenyanTime()
        assertEquals("Coming back to the app changes nothing", 0, LedgerClock.phoneHour(morningInKenya))

        phone("Asia/Dubai") // Android puts the phone's new zone back, and the person opens the app before the news arrives.
        LedgerClock.useKenyanTime()
        LedgerClock.useKenyanTime("Asia/Dubai")
        assertEquals(9, LedgerClock.phoneHour(morningInKenya))

        LedgerClock.useKenyanTime("Africa/Nairobi")
        assertEquals("Home again", 8, LedgerClock.phoneHour(morningInKenya))
        assertEquals("Africa/Nairobi", TimeZone.getDefault().id)
    }
}
