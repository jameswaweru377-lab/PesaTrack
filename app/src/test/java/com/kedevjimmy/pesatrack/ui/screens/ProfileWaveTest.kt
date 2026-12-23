package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.ActivitySummary
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** All names and amounts here are invented. */
class ProfileWaveTest {
    private val day = 86_400_000L
    private val now = 1_798_000_000_000L
    private val good = ProfileCare(locked = true, fingerprint = true, backupMs = now - 3 * day, reminders = 4,
        alertsAllowed = true, smsOn = true, bankAlertsOn = false)

    @Test fun nothingIsCalledLookedAfterWhileSomethingIsMissing() {
        assertNull(nextCare(good, now))
        assertEquals(CareNeed.LOCK, nextCare(good.copy(locked = false, backupMs = null), now))
        assertEquals(CareNeed.MESSAGES, nextCare(good.copy(smsOn = false), now))
        assertEquals(CareNeed.BACKUP, nextCare(good.copy(backupMs = null), now))
        assertEquals(CareNeed.OLD_BACKUP, nextCare(good.copy(backupMs = now - 32 * day), now))
    }

    @Test fun theGreetingFollowsTheClock() {
        assertEquals(R.string.pro_morning, swahiliGreeting(5))
        assertEquals(R.string.pro_afternoon, swahiliGreeting(12))
        assertEquals(R.string.pro_evening, swahiliGreeting(18))
        assertEquals(R.string.pro_night, swahiliGreeting(19))
        assertEquals(R.string.pro_night, swahiliGreeting(4))
    }

    @Test fun missingDetailsAreMistNeverSunshine() {
        assertEquals(MoneySky.MISTY, checkSky(null))
        assertEquals(MoneySky.CLOUDY, checkSky(59))
        assertEquals(MoneySky.SUNNY, checkSky(60))
        assertEquals(MoneySky.MISTY, moneySky(ProfileMoneyHabitsKind.NEEDS_INFORMATION))
        assertEquals(MoneySky.CLOUDY, moneySky(ProfileMoneyHabitsKind.AT_RISK))
    }

    private fun at(dayOfMonth: Int, hour: Int = 12): Long = Calendar.getInstance(LedgerClock.zone).apply {
        clear(); set(2026, Calendar.DECEMBER, dayOfMonth, hour, 0)
    }.timeInMillis

    private fun row(id: Long, amount: Long, name: String?, at: Long, direction: String = MoneyDirection.EXPENSE.name) =
        StoredTransaction(id = id, transactionCode = "FAKE$id", fingerprint = "synthetic-$id", type = "SYNTHETIC", amountMinor = amount,
            feeMinor = 0, balanceMinor = null, counterparty = name, counterpartyPhone = null, occurredAtText = null, occurredAtEpochMs = at,
            receivedAtEpochMs = at, sourcePackage = null, sourceKind = "TEST", direction = direction, category = "OTHER",
            reviewState = "AUTO_CLASSIFIED", ruleId = null, planningMonth = null, reversalOfCode = null, accountId = null,
            linkedAccountId = null, payCycleId = null, cycleCandidateReason = null, cycleOverride = null)

    private fun summary(income: Long, spent: Long, fees: Long) = ActivitySummary(incomeMinor = income, spentMinor = spent, feesMinor = fees,
        transferMinor = 0, netMinor = 0, needsReviewCount = 0)

    private fun receipt(income: Long, spent: Long, fees: Long, spending: List<Pair<String, Long>>, rows: List<StoredTransaction> = emptyList(),
        days: List<HomeDay> = emptyList()) = monthReceipt(at(1, 0), finished = true, summary(income, spent, fees), spending, rows, days, "Everything else", "Refunds")

    @Test fun paperOnlyEverComesOutAndTheStampLandsAfterIt() {
        val steps = (0..200).map { it / 200f }
        steps.map(::paperOut).zipWithNext().forEach { (before, after) -> assertTrue(after >= before) }
        assertEquals(0f, paperOut(0f))
        assertEquals(1f, paperOut(1f))
        steps.filter { stampLanded(it) > 0f }.forEach { assertEquals(1f, paperOut(it)) }
        assertEquals(1f, stampLanded(1f))
    }

    @Test fun theReceiptAddsUp() {
        val receipt = receipt(6_500_000, 4_000_000, 48_000, listOf("Rent" to 3_000_000L, "Food" to 1_000_000L))
        assertEquals(4_048_000L, receipt.outMinor)
        assertEquals(2_452_000L, receipt.leftMinor)
        assertEquals(receipt.outMinor, receipt.lines.sumOf { it.second } + receipt.feesMinor)
    }

    @Test fun refundsAndExtraGroupsStillAddUp() {
        val receipt = receipt(0, 2_600L, 0, (1..7).map { "Group $it" to it * 100L })
        assertEquals("Refunds" to -200L, receipt.lines.last())
        assertEquals("Everything else" to 300L, receipt.lines[receipt.lines.size - 2])
        assertEquals(2_600L, receipt.lines.sumOf { it.second })
        assertEquals(-2_600L, receipt.leftMinor)
        assertEquals(2_600L, receipt(0, 2_600L, 0, listOf("Food" to 2_000L)).lines.sumOf { it.second })
    }

    @Test fun aTotalThatCannotBeAddedIsNeverGuessed() {
        val receipt = receipt(100, Long.MAX_VALUE, 1, emptyList())
        assertNull(receipt.outMinor)
        assertNull(receipt.leftMinor)
    }

    @Test fun theBiggestDayUsesTheSameDailyTotalsAsHome() {
        val days = listOf(HomeDay(at(3, 0), 500, 0, emptyList(), true), HomeDay(at(4, 0), 900, 0, emptyList(), true))
        assertEquals(at(4, 0), receipt(0, 1_400, 0, emptyList(), days = days).biggestDayMs)
        assertNull(receipt(0, 0, 0, emptyList(), days = days.map { it.copy(spentMinor = 0) }).biggestDayMs)
        assertNull("One unknown day could be the biggest",
            receipt(0, 0, 0, emptyList(), days = days + HomeDay(at(5, 0), null, 0, emptyList(), false)).biggestDayMs)
    }

    @Test fun thePlacePaidMostOftenNeedsAClearWinner() {
        val twice = listOf(row(1, 100, "Sample Shop", at(1)), row(2, 100, "SAMPLE SHOP ", at(2)), row(3, 900, "Example Stage", at(2)))
        assertEquals(2, receipt(0, 0, 0, emptyList(), twice).oftenCount)
        assertEquals("Sample Shop", receipt(0, 0, 0, emptyList(), twice).oftenName)
        assertNull(receipt(0, 0, 0, emptyList(), twice.drop(1)).oftenName)
        assertNull(receipt(0, 0, 0, emptyList(), twice + row(4, 100, "Example Stage", at(3))).oftenName)
        assertNull(receipt(0, 0, 0, emptyList(), twice.map { it.copy(direction = MoneyDirection.INCOME.name) }).oftenName)
        assertNull(receipt(0, 0, 0, emptyList(), twice.map { it.copy(counterparty = null) }).oftenName)
    }

    @Test fun aMonthStillRunningIsNotWelcomedOut() {
        assertEquals(at(1, 0), monthsForReceipts(at(23)).first())
        assertEquals(12, monthsForReceipts(at(23)).size)
        assertEquals("Desemba", swahiliMonth(at(1, 0)))
        assertEquals("Januari", swahiliMonth(at(1, 0), 1))
    }
}
