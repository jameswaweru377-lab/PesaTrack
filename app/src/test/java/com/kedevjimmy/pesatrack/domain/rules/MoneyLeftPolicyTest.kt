package com.kedevjimmy.pesatrack.domain.rules

import java.util.Calendar
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Owner rule, 22 December 2026. All names and amounts are invented. */
class MoneyLeftPolicyTest {
    private val phoneZone = TimeZone.getDefault()

    @Before fun phoneSetToUtc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    @After fun restorePhoneZone() = TimeZone.setDefault(phoneZone)

    private fun eat(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        Calendar.getInstance(LedgerClock.zone).apply {
            clear(); set(year, month - 1, day, hour, minute)
        }.timeInMillis

    private val now = eat(2026, 12, 10)
    private val wallet = PlanSpendableAccount("wallet", 1_500_000L, isProtected = false)
    private val bank = PlanSpendableAccount("bank", 2_000_000L, isProtected = false)
    private val savings = PlanSpendableAccount("savings", 9_000_000L, isProtected = true)

    private fun monthly(id: String, amount: Long, day: Int, paid: Long = 0L, paidLast: Long = 0L) = SalaryForecastBill(
        id, id, amount, SalaryForecastBillCadence.MONTHLY, dayOfMonth = day, paidMinorThisMonth = paid,
        paidMinorLastMonth = paidLast)

    private fun left(
        accounts: List<PlanSpendableAccount> = listOf(wallet, bank, savings),
        bills: List<SalaryForecastBill> = emptyList(),
        undated: List<Long> = emptyList(),
        setAside: Long = 0L,
        payday: Long? = eat(2026, 12, 25),
        at: Long = now,
        cycleStart: Long? = null
    ) = MoneyLeftPolicy.calculate(accounts, MoneyLeftCommitments(bills, undated, setAside, payday, cycleStart), at)

    @Test fun `money left is everyday money minus bills before payday minus money set aside`() {
        val value = left(
            bills = listOf(monthly("water", 120_000L, 15), monthly("internet", 300_000L, 28)),
            undated = listOf(1_000_000L), setAside = 580_000L
        )
        assertEquals(3_500_000L, value.everydayMinor)
        assertEquals(1_120_000L, value.billsMinor) // Internet on the 28th falls after payday.
        assertEquals(580_000L, value.setAsideMinor)
        assertEquals(1_800_000L, value.leftMinor)
        assertEquals(15, value.daysToPayday)
        assertEquals(120_000L, value.perDayMinor)
        assertEquals(0L, value.shortfallMinor)
        assertFalse(value.partial)
        assertEquals(value.leftMinor, value.everydayMinor!! - value.billsMinor!! - value.setAsideMinor)
    }

    private val usual = SalaryOutlook(ExpectedPayWindow(eat(2026, 12, 25, 0), eat(2026, 12, 28, 23, 59)), SalaryStage.WAITING)

    private fun salaried(salary: SalaryOutlook?, confirmed: Long? = null, byMonth: Boolean = false, at: Long = now) = MoneyLeftPolicy.calculate(
        listOf(wallet, bank), MoneyLeftCommitments(listOf(monthly("internet", 300_000L, 26)), confirmedPaydayEpochMs = confirmed,
            salary = salary, byMonth = byMonth), at)

    @Test fun `the usual days count to the last one so the money lasts`() {
        val value = salaried(usual)
        assertEquals(18, value.daysToPayday)
        assertEquals(300_000L, value.billsMinor)
        assertEquals(3_200_000L / 18, value.perDayMinor)
        assertEquals(usual.window, value.payday)
        // Salary that is only expected is never in the money left.
        assertEquals(3_200_000L, value.leftMinor)
    }

    @Test fun `a confirmed day comes before the usual days`() {
        val value = salaried(usual, confirmed = eat(2026, 12, 20))
        assertEquals(10, value.daysToPayday)
        assertEquals(eat(2026, 12, 20), value.payday?.endEpochMs)
    }

    @Test fun `a late salary gives no daily amount`() {
        val value = salaried(usual.copy(stage = SalaryStage.LATE), at = eat(2026, 12, 29))
        assertNull(value.daysToPayday)
        assertNull(value.perDayMinor)
        assertNull(value.payday)
        assertEquals(3_200_000L, value.leftMinor)
    }

    @Test fun `by month counts to the last day and ignores payday`() {
        val value = salaried(usual, confirmed = eat(2026, 12, 20), byMonth = true)
        assertNull(value.daysToPayday)
        assertEquals(22, value.daysLeftInMonth)
        assertEquals(3_200_000L / 22, value.perDayMinor)
        assertEquals(1, salaried(null, byMonth = true, at = eat(2026, 12, 31, 23)).daysLeftInMonth)
    }

    @Test fun `listed bills are the dated part of the bills taken off`() {
        val value = left(bills = listOf(monthly("internet", 300_000L, 20), monthly("water", 120_000L, 15, paid = 20_000L),
            monthly("after-payday", 90_000L, 28), monthly("paid", 50_000L, 12, paid = 50_000L)), undated = listOf(40_000L))
        assertEquals(listOf("water" to 100_000L, "internet" to 300_000L), value.dueBills.map { it.label to it.amountMinor })
        assertEquals(440_000L, value.billsMinor)
        // Last month's unpaid bill keeps the day it was due.
        val late = left(bills = listOf(monthly("rent", 1_000_000L, 28)), payday = eat(2027, 1, 5),
            at = eat(2027, 1, 2), cycleStart = eat(2026, 12, 25)).dueBills.single()
        assertEquals(eat(2026, 12, 28, 0), late.dueEpochMs)
        assertEquals(1_000_000L, late.amountMinor)
    }

    @Test fun `bill due on payday waits for the salary but an overdue one does not`() {
        val value = left(bills = listOf(monthly("payday-bill", 70_000L, 25),
            monthly("day-before", 40_000L, 24), monthly("overdue", 30_000L, 3)))
        assertEquals(70_000L, value.billsMinor)
    }

    @Test fun `paid bills are not reserved again and part payments leave the rest`() {
        val value = left(bills = listOf(monthly("paid", 50_000L, 15, paid = 50_000L),
            monthly("part", 80_000L, 15, paid = 30_000L)))
        assertEquals(50_000L, value.billsMinor)
    }

    @Test fun `payday next year reserves both sides of the year end`() {
        val value = left(bills = listOf(monthly("rent", 100_000L, 5)), payday = eat(2027, 1, 6))
        assertEquals(200_000L, value.billsMinor) // Overdue 5 December and 5 January.
        assertEquals(27, value.daysToPayday)
    }

    @Test fun `payday today keeps the whole amount for today and still counts overdue bills`() {
        val value = left(bills = listOf(monthly("overdue", 100_000L, 3), monthly("today", 60_000L, 10)),
            payday = eat(2026, 12, 10, 0, 0))
        assertEquals(0, value.daysToPayday)
        assertEquals(100_000L, value.billsMinor)
        assertEquals(3_400_000L, value.perDayMinor)
    }

    @Test fun `days change at midnight in Kenya even when the phone is on UTC`() {
        val payday = eat(2027, 1, 1)
        assertEquals(1, left(payday = payday, at = eat(2026, 12, 31, 23, 59)).daysToPayday)
        assertEquals(0, left(payday = payday, at = eat(2027, 1, 1, 0, 0)).daysToPayday)
    }

    @Test fun `no current payday means no daily amount and this month's unpaid bills are reserved`() {
        val bills = listOf(monthly("month-end", 200_000L, 31), monthly("early", 100_000L, 2))
        listOf(null, eat(2026, 12, 9), eat(2027, 3, 1)).forEach { payday ->
            val value = left(bills = bills, payday = payday)
            assertNull(value.daysToPayday)
            assertNull(value.perDayMinor)
            assertEquals(300_000L, value.billsMinor)
            assertEquals(3_200_000L, value.leftMinor)
        }
    }

    @Test fun `a missing or old balance is left out and reported`() {
        val old = bank.copy(freshThroughEpochMs = now - 1)
        val value = left(accounts = listOf(wallet, old))
        assertEquals(1_500_000L, value.leftMinor)
        assertTrue(value.partial)
        val unknown = left(accounts = listOf(old, wallet.copy(balanceMinor = null)))
        assertNull(unknown.leftMinor)
        assertNull(unknown.perDayMinor)
        assertNull(left(accounts = emptyList()).leftMinor)
    }

    @Test fun `overspending shows zero left and the exact shortfall`() {
        val value = left(accounts = listOf(wallet), undated = listOf(1_400_000L), setAside = 300_000L)
        assertEquals(0L, value.leftMinor)
        assertEquals(200_000L, value.shortfallMinor)
        assertEquals(0L, value.perDayMinor)
        assertEquals(50_000L, left(accounts = listOf(wallet.copy(balanceMinor = -50_000L))).shortfallMinor)
    }

    @Test fun `an unpaid bill stays reserved when the month changes`() {
        val payday = eat(2027, 1, 5)
        val salary = eat(2026, 12, 25, 9)
        fun billsOn(at: Long, vararg bills: SalaryForecastBill) =
            left(bills = bills.toList(), payday = payday, at = at, cycleStart = salary).billsMinor
        val newYear = eat(2027, 1, 1, 0, 0)
        assertEquals(1_000_000L, billsOn(eat(2026, 12, 31, 23, 59), monthly("rent", 1_000_000L, 28)))
        assertEquals(1_000_000L, billsOn(newYear, monthly("rent", 1_000_000L, 28)))
        assertEquals(0L, billsOn(newYear, monthly("rent", 1_000_000L, 28, paidLast = 1_000_000L)))
        // Paid late, in January.
        assertEquals(0L, billsOn(newYear, monthly("rent", 1_000_000L, 28, paid = 1_000_000L)))
        // One January payment covers December's bill, so January's is still due.
        assertEquals(1_000_000L, left(bills = listOf(monthly("rent", 1_000_000L, 28, paid = 1_000_000L)),
            payday = eat(2027, 1, 30), at = newYear, cycleStart = salary).billsMinor)
        // Due on salary day counts; due before this pay cycle does not.
        assertEquals(1_000_000L, billsOn(newYear, monthly("salary-day", 1_000_000L, 25)))
        assertEquals(0L, billsOn(newYear, monthly("last-cycle", 1_000_000L, 24)))
        assertEquals(0L, left(bills = listOf(monthly("rent", 1_000_000L, 28)), payday = payday,
            at = newYear).billsMinor)
    }

    @Test fun `an old balance is never reported as an exact shortfall`() {
        val old = bank.copy(balanceMinor = 10_000_000L, freshThroughEpochMs = now - 1)
        val unsure = left(accounts = listOf(wallet, old), undated = listOf(2_000_000L))
        assertEquals(0L, unsure.leftMinor)
        assertNull(unsure.statedShortfallMinor)
        assertTrue(unsure.partialShort)
        val sure = left(accounts = listOf(wallet), undated = listOf(2_000_000L))
        assertEquals(500_000L, sure.statedShortfallMinor)
        assertFalse(sure.partialShort)
        assertNull(left().statedShortfallMinor)
    }

    @Test fun `amounts that cannot be trusted give no figure`() {
        assertNull(left(undated = listOf(-1L)).leftMinor)
        assertNull(left(setAside = -1L).leftMinor)
        assertNull(left(undated = listOf(Long.MAX_VALUE, Long.MAX_VALUE)).leftMinor)
        assertNull(left(accounts = listOf(wallet, wallet.copy(balanceMinor = 1L))).leftMinor)
    }
}
