package com.kedevjimmy.pesatrack.domain.everyday

import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementShelfPolicyTest {
    private var row = 0
    private val kinds = mapOf("GROCERIES" to "EXPENSE", "OTHER" to "EXPENSE", "TRANSFER" to "TRANSFER", "INCOME" to "INCOME")

    private fun at(month: Int, day: Int = 4, year: Int = 2026) = Calendar.getInstance(LedgerClock.zone)
        .apply { clear(); set(year, month - 1, day, 12, 0) }.timeInMillis

    private fun line(text: String, out: Long = 0L, into: Long = 0L, month: Int = 9, category: String? = null): StatementLine {
        val source = StatementActivityLine(1, ++row, "TEST%06d".format(row), at(month), text, into, out, 0L)
        val classified = StatementFinancialPolicy.classify("batch", source, assignedCategory = category, categoryKinds = kinds)
        return StatementLine("wallet", "batch", 1, row, source.occurredAt, text, source.reference, into, out, 0L,
            StatementShelfPolicy.mark(classified), classified.categoryId, classified)
    }

    @Test fun unsortedNamesAreRankedFromTheBiggestDown() {
        val names = StatementShelfPolicy.biggestFirst(listOf(
            line("Merchant Payment to SAMPLE STORE", 2_000), line("Customer Transfer to 0700000000 - SAMPLE PERSON", 9_000),
            line("Merchant Payment to SAMPLE STORE", 8_000), line("Pay Bill to SAMPLE HOMES", 5_000)))
        assertEquals(listOf(10_000L, 9_000L, 5_000L), names.map { it.totalMinor })
        assertEquals(2, names.first().lines.size)
        assertEquals("SAMPLE PERSON", names[1].name)
        assertEquals(79, StatementShelfPolicy.shareOfFirst(names, 2))
    }

    @Test fun loansFeesSavingsAndMoneyInAreNeverAskedAbout() {
        val lines = listOf(line("Fuliza loan repayment", 4_000), line("Fuliza unclear event", 4_000), line("Withdrawal Charge", 100),
            line("M-Shwari Lock deposit", 3_000), line("Funds received from SAMPLE PERSON", into = 7_000), line("Balance note"))
        assertTrue(StatementShelfPolicy.biggestFirst(lines).isEmpty())
        assertEquals(listOf(StatementMark.LOAN, StatementMark.TO_CHECK, StatementMark.FEE, StatementMark.SAVING,
            StatementMark.MONEY_IN, StatementMark.NOTE), lines.map { it.mark })
        assertEquals(0, StatementShelfPolicy.shareOfFirst(emptyList(), 5))
    }

    @Test fun anAnswerTakesALineOutOfTheQueue() {
        assertEquals(StatementMark.UNSORTED, line("Merchant Payment to SAMPLE STORE", 2_000).mark)
        assertEquals(StatementMark.SORTED, line("Merchant Payment to SAMPLE STORE", 2_000, category = "GROCERIES").mark)
        assertEquals(StatementMark.OWN_ACCOUNT, line("Pay Bill to SAMPLE HOMES", 2_000, category = "TRANSFER").mark)
        assertEquals(StatementMark.SORTED, line("Merchant Payment to SAMPLE STORE", 2_000, category = "OTHER").mark)
    }

    @Test fun bankLinesUseOnlyThePersonsOwnGroup() {
        assertEquals(StatementMark.UNSORTED, StatementShelfPolicy.bankMark(-5, null))
        assertEquals(StatementMark.SORTED, StatementShelfPolicy.bankMark(-5, "GROCERIES"))
        assertEquals(StatementMark.MONEY_IN, StatementShelfPolicy.bankMark(5, null))
        assertEquals(StatementMark.OWN_ACCOUNT, StatementShelfPolicy.bankMark(-5, "TRANSFER"))
        assertEquals(StatementMark.FEE, StatementShelfPolicy.bankMark(-5, null, "SAMPLE TRANSFER CHARGE"))
        assertEquals(StatementMark.UNSORTED, StatementShelfPolicy.bankMark(-5, null, "CHARGED BY SAMPLE SHOP"))
    }

    @Test fun partsOfMoneyOutAddUpToEveryLineThatWentOut() {
        val lines = listOf(line("Merchant Payment to SAMPLE STORE", 2_000, category = "GROCERIES"), line("Withdrawal Charge", 100),
            line("Pay Bill to SAMPLE HOMES", 5_000), line("Funds received from SAMPLE PERSON", into = 7_000))
        assertEquals(7_100L, StatementShelfPolicy.moneyOut(lines).sumOf { it.totalMinor })
    }

    @Test fun rangesCrossTheYearAndAllHasNoLimit() {
        assertEquals(setOf("2026-02", "2026-01", "2025-12", "2025-11", "2025-10", "2025-09"),
            StatementShelfPolicy.months("2026-02", StatementRange.SIX_MONTHS))
        assertEquals(setOf("2026-02"), StatementShelfPolicy.months("2026-02", StatementRange.MONTH))
        assertNull(StatementShelfPolicy.months("2026-02", StatementRange.ALL))
    }

    private fun side(account: String, out: Long = 0, into: Long = 0, code: String = "SAMPLE0001", day: Int = 4, mark: StatementMark = if (out > 0) StatementMark.UNSORTED else StatementMark.MONEY_IN) =
        StatementLine(account, "paper-$account", 1, ++row, at(9, day), "SAMPLE LINE", code, into, out, 0L, mark)

    @Test fun aMoveBetweenOwnAccountsIsNotSpendingOrIncome() {
        val lines = StatementShelfPolicy.joinMoves(listOf(side("bank", out = 5_000), side("wallet", into = 5_000), side("bank", out = 700, code = "SAMPLE0002")))
        assertEquals(listOf(StatementMark.OWN_ACCOUNT, StatementMark.OWN_ACCOUNT, StatementMark.UNSORTED), lines.map { it.mark })
        assertEquals(700L, StatementShelfPolicy.left(lines).sumOf { it.outMinor })
        assertTrue(StatementShelfPolicy.cameIn(lines).isEmpty())
        assertEquals("Two sides are one move", 5_000L, StatementShelfPolicy.movedMinor(lines))
    }

    @Test fun anythingLessThanACertainMoveIsLeftAlone() {
        listOf(
            listOf(side("bank", out = 5_000), side("bank", into = 5_000)),
            listOf(side("bank", out = 5_000), side("wallet", out = 5_000)),
            listOf(side("bank", out = 5_000), side("wallet", into = 4_990)),
            listOf(side("bank", out = 5_000, day = 4), side("wallet", into = 5_000, day = 8)),
            listOf(side("bank", out = 5_000), side("wallet", into = 5_000), side("other", into = 5_000)),
            listOf(side("bank", out = 5_000, code = "12345678"), side("wallet", into = 5_000, code = "12345678")),
            listOf(side("bank", out = 5_000, mark = StatementMark.SORTED), side("wallet", into = 5_000))
        ).forEach { lines -> assertEquals(lines, StatementShelfPolicy.joinMoves(lines)) }
    }

    @Test fun aNameInTwoGroupsIsNotGivenOne() {
        val names = StatementShelfPolicy.paidNames(listOf(line("Merchant Payment to SAMPLE STORE", 2_000, category = "GROCERIES"), line("Merchant Payment to SAMPLE STORE", 3_000),
            line("Pay Bill to SAMPLE HOMES", 1_000, category = "GROCERIES")))
        assertEquals(listOf(5_000L to null, 1_000L to StatementMark.SORTED), names.map { it.totalMinor to it.mark })
        assertEquals(listOf(true, false), names.map { it.unsorted })
    }

    @Test fun theLastBalanceFollowsTheOrderOfThePaper() {
        fun printed(number: Int, day: Int, balance: Long) = StatementLine("bank", "paper", 1, number, at(9, day), "SAMPLE LINE", "", 0L, 1L, balance, StatementMark.UNSORTED)
        assertEquals(30L, StatementShelfPolicy.newest(listOf(printed(1, 3, 10), printed(2, 4, 20), printed(3, 4, 30)))?.balanceMinor)
        assertEquals(30L, StatementShelfPolicy.newest(listOf(printed(1, 4, 30), printed(2, 4, 20), printed(3, 3, 10)))?.balanceMinor)
        assertNull("One day alone does not show which way it runs", StatementShelfPolicy.newest(listOf(printed(1, 4, 20), printed(2, 4, 30))))
        assertNull(StatementShelfPolicy.newest(emptyList()))
    }

    @Test fun twoPapersForOneMonthAreJoinedOnlyWhenTheTotalsAgree() {
        val shared = line("Merchant Payment to SAMPLE STORE", 2_000)
        val early = line("Pay Bill to SAMPLE HOMES", 5_000)
        val late = line("Withdrawal Charge", 100)
        val papers = mapOf("a" to listOf(early, shared), "b" to listOf(shared.copy(sourceId = "b"), late.copy(sourceId = "b")))
        val (joined, together) = StatementShelfPolicy.joinMonth(papers, "a", 0L, 7_100L)
        assertTrue(together)
        assertEquals(7_100L, joined.sumOf { it.outMinor })
        listOf(StatementShelfPolicy.joinMonth(papers, "a", 0L, 9_999L), StatementShelfPolicy.joinMonth(papers, "a", null, null)).forEach {
            assertEquals(papers.getValue("a") to false, it)
        }
        assertFalse(StatementShelfPolicy.fallsShort(joined, 0L, 7_100L))
        assertTrue("A smaller total is never shown as the whole month", StatementShelfPolicy.fallsShort(papers.getValue("a"), 0L, 7_100L))
        assertTrue(StatementShelfPolicy.fallsShort(joined, null, null))
        assertEquals(1, StatementShelfPolicy.alsoOn(papers.getValue("b"), papers.getValue("a")))
    }

    @Test fun aNumberedPaybillShowsItsNameAndKeepsTheAccountApart() {
        assertEquals("SAMPLE POWER ACC. 11", StatementShelfPolicy.nameOf("Pay Bill Online to 123456 - SAMPLE POWER Acc. 11"))
        assertEquals("SAMPLE POWER ACC. 22", StatementShelfPolicy.nameOf("Pay Bill to 123456 - SAMPLE POWER Acc. 22"))
        assertEquals("SAMPLE HOMES", StatementShelfPolicy.nameOf("Pay Bill to SAMPLE HOMES"))
        assertEquals("SAMPLE MART", StatementShelfPolicy.nameOf("Merchant Payment to 654321 - SAMPLE MART"))
        assertEquals("PAY BILL TO 123456 - 99", StatementShelfPolicy.nameOf("Pay Bill to 123456 - 99"))
    }

    @Test fun aChargeBesideAPaymentIsAFeeAndAPaymentIsStillAsked() {
        assertEquals(StatementMark.FEE, line("Pay Bill Charge", 60).mark)
        assertEquals(StatementMark.FEE, line("Customer Transfer of Funds Charge", 13).mark)
        assertEquals(StatementMark.UNSORTED, line("Merchant Payment to CHARGE SAMPLE SHOP", 500).mark)
    }
}
