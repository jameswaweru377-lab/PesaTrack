package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.DebtBalanceQuality
import com.kedevjimmy.pesatrack.data.local.SalaryReceipt
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import com.kedevjimmy.pesatrack.planning.BillCadence
import com.kedevjimmy.pesatrack.planning.ScheduledBill
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanSubPagesTest {
    private fun at(month: Int, day: Int, year: Int = 2026) = Calendar.getInstance(LedgerClock.zone)
        .apply { clear(); set(year, month, day, 12, 0) }.timeInMillis

    private fun budget(id: String, spent: Long, limit: Long, period: String? = null) = BudgetLine(id, id, spent, limit, period, null)

    private fun bill(id: String, amount: Long, paid: Long = 0L, day: Int? = null, weekday: Int? = null, times: Int = 1, due: Long? = null) =
        ScheduledBill(rule = SmartRule(id = id, counterpartyContains = id, name = id, category = TransactionCategory.OTHER, plannedAmountMinor = amount),
            remainingMinor = (amount * times - paid).coerceAtLeast(0L), dueDay = day, reminders = false,
            cadence = if (weekday == null) BillCadence.MONTHLY else BillCadence.WEEKLY, dueDayOfWeek = weekday,
            expectedMinor = amount * times, paidMinor = paid, dueThisMonth = true, nextDueEpochMs = due)

    @Test fun todayLineFollowsEachBudgetsOwnPeriod() {
        assertEquals(23f / 31f, budgetTodayShare(at(11, 23), at(11, 1), at(0, 1, 2027))!!, .001f)
        assertEquals(3f / 7f, budgetTodayShare(at(11, 23), at(11, 21), at(11, 28))!!, .001f)
        assertEquals(1f, budgetTodayShare(at(11, 31), at(11, 1), at(0, 1, 2027))!!, .001f)
    }

    @Test fun todayLineIsLeftOutWhenThePeriodIsUnknownOrOver() {
        assertNull(budgetTodayShare(at(11, 23), 0L, 0L))
        assertNull(budgetTodayShare(at(11, 23), at(10, 1), at(11, 1)))
    }

    @Test fun onlyMonthBudgetsAddUp() {
        val total = budgetMonthTotal(listOf(budget("Home", 1_750_000, 2_000_000), budget("Out", 390_000, 350_000),
            budget("Fuel", 900_000, 100_000, "this week")), 31)!!
        assertEquals(2_140_000L, total.spent)
        assertEquals(2_350_000L, total.limit)
        assertFalse(total.overLimit)
        assertNull(budgetMonthTotal(listOf(budget("Fuel", 1, 2, "this week")), 31))
        assertNull(budgetMonthTotal(listOf(budget("A", 1, Long.MAX_VALUE), budget("B", 1, Long.MAX_VALUE)), 31))
    }

    @Test fun billsMatchPlanAndLaterOnesStayOutOfTheTotal() {
        val due = listOf(SalaryForecastCommitment("wifi:1", "Home Wi-Fi", 250_000, at(11, 28)),
            SalaryForecastCommitment("club:2", "School club", 250_000, at(0, 5, 2027)))
        val month = listOf(bill("wifi", 250_000, day = 28), bill("rent", 900_000, day = 31), bill("water", 120_000, paid = 120_000, day = 4))
        val toPay = billsToPay(due, month, beforePayday = true)
        assertEquals(listOf("wifi", "club", "rent"), toPay.lines.map { it.ruleId })
        assertEquals(500_000L, toPay.totalMinor)
        assertEquals(2, toPay.count)
        assertTrue(toPay.beforePayday)
    }

    @Test fun anotherMonthUsesItsOwnUnpaidBills() {
        val toPay = billsToPay(null, listOf(bill("wifi", 250_000, day = 28), bill("water", 120_000, paid = 120_000, day = 4)), beforePayday = true)
        assertEquals(listOf("wifi"), toPay.lines.map { it.ruleId })
        assertEquals(250_000L, toPay.totalMinor)
        assertFalse(toPay.beforePayday)
    }

    @Test fun totalsThatCannotBeAddedStayUnknown() {
        val huge = listOf(SalaryForecastCommitment("a:1", "A", Long.MAX_VALUE, null), SalaryForecastCommitment("b:1", "B", Long.MAX_VALUE, null))
        assertNull(billsToPay(huge, emptyList(), true).totalMinor)
    }

    @Test fun calendarMarksPaidAndDueDays() {
        val marks = billMarks(listOf(bill("water", 120_000, paid = 120_000, day = 4), bill("wifi", 250_000, day = 28)), 2026, 11)
        assertEquals(mapOf(4 to BillMark.PAID, 28 to BillMark.DUE), marks)
    }

    @Test fun shortMonthsUseTheirLastDayAndDueBeatsPaid() {
        assertEquals(mapOf(28 to BillMark.DUE), billMarks(listOf(bill("rent", 5, day = 31), bill("wifi", 5, paid = 5, day = 28)), 2027, 1))
    }

    @Test fun weeklyBillsMarkEveryWeekAndPayTheEarliestFirst() {
        // Mondays in December 2026: 7, 14, 21 and 28.
        val marks = billMarks(listOf(bill("milk", 100, paid = 200, weekday = Calendar.MONDAY, times = 4)), 2026, 11)
        assertEquals(mapOf(7 to BillMark.PAID, 14 to BillMark.PAID, 21 to BillMark.DUE, 28 to BillMark.DUE), marks)
    }

    @Test fun billsWithoutADayAreNotPlacedOnTheCalendar() {
        assertTrue(billMarks(listOf(bill("rent", 5)), 2026, 11).isEmpty())
    }

    private fun due(atMs: Long) = SalaryForecastCommitment("rule:$atMs", "Bill", 100_000, atMs)
    private fun debt(id: String, owed: Long, quality: DebtBalanceQuality = DebtBalanceQuality.OBSERVED, borrowed: Boolean = false) =
        DebtAccountSnapshot(id, id, id, owed, quality, at(11, 12), null, null, hasUnresolvedDrawdown = borrowed)
    private fun salary(id: Long, amount: Long, atMs: Long) = SalaryReceipt(id, amount, atMs, "Example employer", null, true)

    @Test fun oneDotForEachDayBeforePayday() {
        val dots = paydayDots(at(11, 10), at(11, 23), at(0, 9, 2027), listOf(due(at(11, 28)), due(at(0, 5, 2027))))!!
        assertEquals(30, dots.days)
        assertEquals(13, dots.today)
        assertEquals(setOf(18, 26), dots.bills)
    }

    @Test fun noDotsWithoutARealPayday() {
        assertNull(paydayDots(at(11, 10), at(11, 23), null, emptyList()))
        assertNull(paydayDots(null, at(11, 23), at(0, 9, 2027), emptyList()))
        assertNull(paydayDots(at(11, 10), at(0, 12, 2027), at(0, 9, 2027), emptyList()))
        assertNull(paydayDots(at(5, 1), at(11, 23), at(0, 9, 2027), emptyList()))
    }

    @Test fun cyclePartsAddUpToTheMoneyThatCameIn() {
        val money = cycleMoney(6_500_000, 3_400_000, 35_000, 400_000, 0, 0, 0)!!
        assertEquals(6_500_000L, money.parts.sumOf { it.second })
        assertEquals(2_665_000L, money.parts.last { it.first == CyclePart.LEFT }.second)
        assertFalse(money.parts.any { it.first == CyclePart.INVESTED })
    }

    @Test fun moreOutThanInIsSaidAndNeverShownAsMoneyLeft() {
        val money = cycleMoney(1_000_000, 1_200_000, 0, 0, 0, 0, 0)!!
        assertEquals(200_000L, money.overMinor)
        assertFalse(money.parts.any { it.first == CyclePart.LEFT })
    }

    @Test fun moneyTakenFromSavingsIsMoneyToUseNotIncome() {
        val money = cycleMoney(1_000_000, 1_100_000, 0, -300_000, 0, 0, 0)!!
        assertEquals(1_300_000L, money.totalMinor)
        assertEquals(300_000L, money.fromSavingsMinor)
        assertEquals(200_000L, money.parts.last().second)
        assertNull(cycleMoney(Long.MAX_VALUE, 0, 0, -1, 0, 0, 0))
    }

    @Test fun salaryBarsKeepEmptyMonthsAndAddTwoInOneMonth() {
        val months = salaryMonths(listOf(salary(1, 6_000_000, at(9, 10)), salary(2, 4_000_000, at(11, 1)),
            salary(3, 2_500_000, at(11, 31)), salary(4, 9_900_000, at(5, 30))), at(11, 31))
        assertEquals(listOf(0L, 0L, 0L, 6_000_000L, 0L, 6_500_000L), months.map { it.amountMinor })
    }

    @Test fun aSalaryOnTheFirstStaysWithTheMonthBefore() {
        // Usual days 25 to 28. November's came on 1 December and December's on the 26th. January's has not come.
        val months = salaryMonths(listOf(salary(1, 6_500_000, at(11, 1)), salary(2, 7_000_000, at(11, 26)).copy(
            extra = com.kedevjimmy.pesatrack.data.local.SalaryExtra(500_000, com.kedevjimmy.pesatrack.data.local.SalaryExtraKind.BONUS))),
            at(0, 2, 2027), 25, 28)
        assertEquals(listOf(0L, 0L, 0L, 0L, 6_500_000L, 7_000_000L), months.map { it.amountMinor })
        assertEquals(500_000L, months.last().extraMinor)
        assertEquals("2026-12", com.kedevjimmy.pesatrack.domain.payroll.PayslipMatchPolicy.salaryMonth(months.last().startMs, null, null))
    }

    @Test fun shortSalaryNeverRoundsUp() {
        assertEquals(listOf("65k", "62.5k", "62.9k", "999.9k", "1.2M", "950"),
            listOf(6_500_000L, 6_250_000L, 6_299_900L, 99_999_900L, 125_000_000L, 95_000L).map(::shortSalary))
        assertEquals(listOf("1st", "2nd", "3rd", "11th", "12th", "22nd", "28th"), listOf(1, 2, 3, 11, 12, 22, 28).map(::ordinalDay))
    }

    @Test fun debtTotalLeavesOutWhatIsNotKnown() {
        val totals = debtTotals(listOf(debt("a", 650_000), debt("b", 120_000), debt("c", 0, DebtBalanceQuality.UNKNOWN, true)))
        assertEquals(DebtTotals(770_000, 2, 1, false), totals)
    }

    @Test fun unconfirmedZeroIsNeverNothingOwed() {
        assertNull(debtTotals(listOf(debt("a", 0, DebtBalanceQuality.ESTIMATED))).knownMinor)
        assertTrue(debtTotals(listOf(debt("a", 650_000, DebtBalanceQuality.ESTIMATED))).estimated)
    }
}
