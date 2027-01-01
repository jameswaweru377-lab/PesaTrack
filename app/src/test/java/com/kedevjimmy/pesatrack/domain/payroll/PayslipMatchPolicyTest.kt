package com.kedevjimmy.pesatrack.domain.payroll

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

/** Invented salaries. Times are in UTC; Kenya is three hours ahead. */
class PayslipMatchPolicyTest {
    private fun at(date: String) = Instant.parse("${date}T05:00:00Z").toEpochMilli()
    private fun found(period: String, net: Long, vararg salaries: Pair<String, Long>, start: Int? = 25, end: Int? = 28) =
        PayslipMatchPolicy.received(period, net, salaries.toList(), start, end, { at(it.first) }, { it.second })

    @Test fun aSalaryBelongsToTheMonthItsPaydayRangeStartsIn() {
        assertEquals("2026-12", PayslipMatchPolicy.salaryMonth(at("2026-12-26"), 25, 28))
        // It came late, on the 1st, and is still December's salary.
        assertEquals("2026-12", PayslipMatchPolicy.salaryMonth(at("2027-01-01"), 25, 28))
        // Without usual days it is only the month it came in, by the Kenyan day.
        assertEquals("2027-01", PayslipMatchPolicy.salaryMonth(Instant.parse("2026-12-31T22:00:00Z").toEpochMilli(), null, null))
    }

    @Test fun findsTheSalaryOfTheSameMonth() {
        assertEquals("2026-12-26", found("2026-12", 7_000_000, "2026-12-26" to 7_000_000, "2026-11-26" to 7_000_000)?.first)
        // A different amount is still that month's salary, so the page can say how far apart they are.
        assertEquals(6_500_000L, found("2026-12", 7_000_000, "2026-12-26" to 6_500_000, "2026-11-26" to 7_000_000)?.second)
    }

    @Test fun aSalaryPaidEarlyInTheNextMonthCountsOnlyForTheSameAmount() {
        assertEquals("2027-01-04", found("2026-12", 7_000_000, "2027-01-04" to 7_000_000, start = null, end = null)?.first)
        assertNull(found("2026-12", 7_000_000, "2027-01-04" to 6_900_000, start = null, end = null))
        assertNull(found("2026-12", 7_000_000, "2027-01-20" to 7_000_000, start = null, end = null))
    }

    @Test fun nothingIsFoundForAMonthWithoutSalaryOrADamagedMonth() {
        assertNull(found("2026-08", 7_000_000, "2026-12-26" to 7_000_000))
        assertNull(found("2026-13", 7_000_000, "2026-12-26" to 7_000_000))
        assertNull(found("", 7_000_000, "2026-12-26" to 7_000_000))
    }
}
