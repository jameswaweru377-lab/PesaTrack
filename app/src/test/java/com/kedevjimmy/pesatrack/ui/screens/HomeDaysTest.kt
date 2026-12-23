package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invented payments only. */
class HomeDaysTest {
    private val day = 86_400_000L
    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    private fun row(id: Long, time: Long, amount: Long, fee: Long = 0L,
        direction: MoneyDirection = MoneyDirection.EXPENSE, relation: String? = null, related: Long? = null) =
        StoredTransaction(
            id = id, transactionCode = "SAMPLE$id", fingerprint = "sample-$id", type = MpesaTransactionType.BUY_GOODS.name,
            amountMinor = amount, counterparty = "Invented shop", counterpartyPhone = null, feeMinor = fee, balanceMinor = null,
            occurredAtText = null, occurredAtEpochMs = time, receivedAtEpochMs = time,
            sourcePackage = null, sourceKind = "test", direction = direction.name, category = "GROCERIES",
            reviewState = ReviewState.AUTO_CLASSIFIED.name, ruleId = null, planningMonth = null,
            reversalOfCode = null, accountId = null, linkedAccountId = null, payCycleId = null,
            cycleCandidateReason = null, cycleOverride = null, relationType = relation, relatedTransactionId = related
        )

    @Test fun daysFollowNairobiMidnightAcrossTheYearEndWhateverThePhoneZone() {
        val before = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            // 00:00 EAT on 1 January is 21:00 UTC the day before.
            val starts = homeDayStarts(at("2026-12-31T21:00:00Z"))
            assertEquals(HOME_DAYS + 1, starts.size)
            assertEquals(at("2026-12-31T21:00:00Z"), starts[HOME_DAYS - 1])
            assertEquals(at("2026-12-25T21:00:00Z"), starts.first())
            // One millisecond earlier is still 31 December.
            assertEquals(at("2026-12-30T21:00:00Z"), homeDayStarts(at("2026-12-31T20:59:59.999Z"))[HOME_DAYS - 1])
        } finally {
            TimeZone.setDefault(before)
        }
    }

    @Test fun eachDayAddsItsOwnSpendingAndFees() {
        val starts = listOf(0L, day, 2 * day)
        val days = homeDays(
            listOf(
                row(1, 0L, 10_000L, fee = 500L),
                row(2, day - 1, 5_000L),
                row(3, day, 7_000L),
                row(4, 2 * day, 99_000L),
                row(5, -1L, 99_000L)
            ), starts, { null }, { 0L }
        ) { from, _ -> if (from == day) 300L else 0L }

        assertEquals(listOf(15_500L, 7_300L), days.map { it.spentMinor })
        assertEquals(listOf(500L, 300L), days.map { it.feesMinor })
        assertEquals(listOf(listOf(2L, 1L), listOf(3L)), days.map { d -> d.rows.map { it.id } })
        assertTrue(days.all { it.allCounted })
    }

    @Test fun transfersIncomeAndMoneyLentAreListedButNotSpent() {
        val days = homeDays(
            listOf(
                row(1, 1L, 20_000L, direction = MoneyDirection.TRANSFER),
                row(2, 2L, 30_000L, direction = MoneyDirection.INCOME),
                row(3, 3L, 10_000L)
            ), listOf(0L, day), { null }, { if (it == 3L) 4_000L else 0L }
        ) { _, _ -> 0L }

        assertEquals(6_000L, days.single().spentMinor)
        assertEquals(3, days.single().rows.size)
        assertFalse(days.single().allCounted)
    }

    @Test fun aRefundLowersItsDayButNeverBelowZero() {
        val bought = row(1, -5L, 9_000L)
        val refund = row(2, 5L, 9_000L, direction = MoneyDirection.TRANSFER,
            relation = TransactionStore.RELATION_REFUND, related = 1L)
        val days = homeDays(listOf(refund, row(3, 6L, 2_000L)), listOf(0L, day), { bought }, { 0L }) { _, _ -> 0L }
        assertEquals(0L, days.single().spentMinor)
    }

    @Test fun aDayThatCannotBeAddedUpIsUnknownInsteadOfWrong() {
        val badShare = homeDays(listOf(row(1, 1L, 100L)), listOf(0L, day), { null }, { 200L }) { _, _ -> 0L }
        assertNull(badShare.single().spentMinor)
        val tooBig = homeDays(listOf(row(1, 1L, Long.MAX_VALUE), row(2, 2L, 1L)), listOf(0L, day),
            { null }, { 0L }) { _, _ -> 0L }
        assertNull(tooBig.single().spentMinor)
    }

    @Test fun withoutADailyAmountOneHugeDayDoesNotFlattenTheRest() {
        val jars = homeJars(listOf(1_000L, 2_000L, 3_000L, 0L, null, 60_000L), dailyMinor = null, hidden = false)
        // The middle spending day is 2,000, so a jar holds 6,000.
        assertEquals(1f / 6f, jars[0].fill, 0.001f)
        assertEquals(0.5f, jars[2].fill, 0.001f)
        assertEquals(0f, jars[3].fill, 0f)
        assertEquals(0f, jars[4].fill, 0f)
        assertEquals(1f, jars[5].fill, 0f)
        assertEquals(listOf(false, false, false, false, false, true), jars.map { it.spills })
    }

    @Test fun theDailyAmountIsHalfAJarAndTwiceItSpills() {
        val jars = homeJars(listOf(108_500L, 217_000L, 217_001L, 0L, null), dailyMinor = 108_500L, hidden = false)
        assertEquals(listOf(0.5f, 1f, 1f, 0f, 0f), jars.map { it.fill })
        assertEquals(listOf(false, false, true, false, false), jars.map { it.spills })
        // A daily amount too big to double must not wrap round to a tiny jar.
        assertFalse(homeJars(listOf(5_000L), dailyMinor = Long.MAX_VALUE, hidden = false).single().spills)
    }

    @Test fun hiddenJarsRevealNothing() {
        val quiet = homeJars(listOf(0L, null, 5L), dailyMinor = 100L, hidden = true)
        val busy = homeJars(listOf(900_000L, 1L, 60L), dailyMinor = null, hidden = true)
        assertEquals(quiet, busy)
        assertEquals(1, quiet.toSet().size)
    }

    @Test fun aConfirmedPaydayWinsAndAnUsualOneHasNoCount() {
        val now = at("2027-01-30T09:00:00Z")
        val confirmed = at("2027-02-09T00:00:00Z")
        assertEquals(confirmed to 10, homePayday(confirmed, 10, 28, now))
        fun usual(salaryDay: Int, nowMs: Long) = homePayday(confirmed, null, salaryDay, nowMs)?.let { (date, days) ->
            assertNull(days)
            homeDayName(date, java.util.Locale.ENGLISH, "yyyy-MM-dd")
        }
        // The 31st is the last day of a short month, and a day already gone moves to the next month.
        assertEquals("2027-01-31", usual(31, now))
        assertEquals("2027-02-28", usual(31, at("2027-02-01T09:00:00Z")))
        assertEquals("2027-02-28", usual(28, now))
        assertEquals("2027-01-30", usual(30, now))
        assertNull(homePayday(null, null, null, now))
    }
}
