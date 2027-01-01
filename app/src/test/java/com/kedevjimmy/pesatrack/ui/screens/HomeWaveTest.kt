package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ParsedMpesaTransaction
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Invented payments and balances only. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w360dp-h800dp-mdpi")
class HomeWaveTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = Instant.parse("2027-01-02T09:00:00Z").toEpochMilli()
    private val days = homeDayStarts(now).dropLast(1).mapIndexed { index, start ->
        HomeDay(start, (index + 7) * 10_000L, if (index == 6) 3_400L else 0L, emptyList(), true)
    }
    private val known = HomeSafeHeroData(1_240_000L, 4, 310_000L, null, false, false)

    private var hidden by mutableStateOf(false)
    private var spent by mutableStateOf<HomeSpent?>(HomeSpent(4_250_000L, 31_875_000L))

    private fun show(data: HomeSafeHeroData, week: List<HomeDay>? = days, failed: Boolean = false) = compose.setContent {
        PesaTrackTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                HomeMoneyHero(data, week, failed, spent, hidden, {})
            }
        }
    }

    @Test fun todayIsWrittenAndTheBarsAreGone() {
        show(known)
        compose.onNodeWithText("KES 3,100 a day").assertExists()
        compose.onNodeWithText("days to payday", substring = true).assertExists()
        compose.onNodeWithText("1,300 spent today", substring = true).assertExists()
        // The days live on Activity now.
        compose.onNodeWithContentDescription("Saturday 2 Jan", substring = true).assertDoesNotExist()
    }

    private val window = com.kedevjimmy.pesatrack.domain.rules.ExpectedPayWindow(
        Instant.parse("2027-01-24T21:00:00Z").toEpochMilli(), Instant.parse("2027-01-28T20:59:00Z").toEpochMilli())

    @Test fun beforeTheUsualDaysItSaysAboutHowMuchADay() {
        show(known.copy(payday = window, stage = com.kedevjimmy.pesatrack.domain.rules.SalaryStage.WAITING))
        compose.onNodeWithText("About KES 3,100 a day").assertExists()
        compose.onNodeWithText("Payday 25 to 28 Jan").assertDoesNotExist()
    }

    @Test fun onceItIsDueOrLateThereIsNoDailyAmount() {
        var data by mutableStateOf(known.copy(payday = window, stage = com.kedevjimmy.pesatrack.domain.rules.SalaryStage.DUE))
        compose.setContent { PesaTrackTheme { HomeMoneyHero(data, days, false, spent, false, {}) } }
        compose.onNodeWithText("Payday any day now").assertExists()
        compose.onNodeWithText("a day", substring = true).assertDoesNotExist()
        data = known.copy(daysToPayday = null, perDayMinor = null, stage = com.kedevjimmy.pesatrack.domain.rules.SalaryStage.LATE)
        compose.onNodeWithText("Salary is late").assertExists()
        compose.onNodeWithText("a day", substring = true).assertDoesNotExist()
    }

    @Test fun byMonthItCountsToTheEndOfTheMonth() {
        show(known.copy(daysToPayday = null, daysLeftInMonth = 30))
        compose.onNodeWithText("KES 3,100 a day").assertExists()
        compose.onNodeWithText("30 days left this month").assertExists()
    }

    @Test fun theWeekTotalIsTheSumOfTheSevenJars() {
        // 700 + 800 + 900 + 1,000 + 1,100 + 1,200 + 1,300.
        assertEquals(7, days.size)
        assertEquals(700_000L, homeWeekSpent(days))
        show(known)
        compose.onNodeWithText("7,000 last 7 days", useUnmergedTree = true).assertExists()
    }

    @Test fun aWeekWithAnUnknownOrHugeDayHasNoTotal() {
        assertNull(homeWeekSpent(days.dropLast(1) + days.last().copy(spentMinor = null)))
        assertNull(homeWeekSpent(days.dropLast(1) + days.last().copy(spentMinor = Long.MAX_VALUE)))
    }

    @Test fun hidingBalancesLeavesNoAmountOnScreenOrForAScreenReader() {
        hidden = true
        show(known)
        listOf("KES", "1,300", "3,100", "42,500", "318,750").forEach { amount ->
            assertTrue(compose.onAllNodesWithText(amount, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            compose.onNodeWithContentDescription(amount, substring = true).assertDoesNotExist()
        }
        compose.onNodeWithText("•••••• spent today", substring = true).assertExists()
    }

    @Test fun missingFiguresAreSaidNotGuessed() {
        val week = listOf(days.first().copy(spentMinor = null)) + days.drop(1)
        show(known.copy(moneyLeftMinor = null, perDayMinor = null, daysToPayday = null, partial = true), week)
        // The money left, and the week total on its card.
        compose.onNodeWithText("Unavailable", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Unavailable last 7 days", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Some balances are missing or old, so they are left out.").assertDoesNotExist()
        // The warning is one tap away, behind the triangle.
        compose.onNodeWithContentDescription("Some money may be missing").performClick()
        compose.onNodeWithText("Some balances are missing or old, so they are left out.").assertExists()
    }

    @Test fun theSecondCardWaitsThenSaysMonthAndYear() {
        spent = null
        show(known)
        compose.onNodeWithText("… this month", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("0 this month", useUnmergedTree = true).assertDoesNotExist()
        spent = HomeSpent(4_250_000L, null)
        compose.onNodeWithText("42,500 this month", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Unavailable this year", useUnmergedTree = true).assertExists()
    }

    @Test fun daysThatCannotBeReadAreNotShownAsZero() {
        show(known, week = null, failed = true)
        compose.onNodeWithText("Unavailable spent today", substring = true).assertExists()
        compose.onNodeWithText("0").assertDoesNotExist()
    }

    @Test fun aShortfallIsSaidUnderTheFigure() {
        show(known.copy(moneyLeftMinor = 0L, perDayMinor = 0L, shortfallMinor = 90_000L))
        compose.onNodeWithText("KES 900 short", substring = true).assertExists()
        compose.onNodeWithText("a day until payday", substring = true).assertDoesNotExist()
    }

    @Test fun withoutAPaydayHomeAsksForTheSalary() {
        show(known.copy(perDayMinor = null, daysToPayday = null))
        compose.onNodeWithText("Add salary to see how much a day").assertExists()
        compose.onNodeWithText("a day until", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Slow down", substring = true).assertDoesNotExist()
    }

    /** The days before today, then today. */
    private fun line(data: HomeSafeHeroData, today: Long?, before: List<Long?> = listOf(20_000L), hidden: Boolean = false) =
        managerLine(data, (before + today).map { HomeDay(0L, it, 0L, emptyList(), true) }, hidden)

    @Test fun heOnlyPraisesADayInsideTheDailyAmount() {
        assertEquals(ManagerLine.UNDER, line(known, 310_000L))
        assertEquals(ManagerLine.OVER, line(known, 310_001L))
        assertEquals(ManagerLine.NOTHING_SPENT, line(known, 0L))
        assertEquals(ManagerLine.DAY_UNKNOWN, line(known, null))
        assertEquals(ManagerLine.DAY_UNKNOWN, managerLine(known, null, false))
        assertEquals(ManagerLine.OVER, line(known.copy(moneyLeftMinor = 0L, perDayMinor = 0L), 100L))
        assertEquals(ManagerLine.PAYDAY_TODAY, line(known.copy(daysToPayday = 0), 100L))
        assertEquals(ManagerLine.NO_BALANCE, line(known.copy(moneyLeftMinor = null, perDayMinor = null), 100L))
        // Money being short wins over a cheap day, and hiding wins over everything.
        val short = known.copy(shortfallMinor = 90_000L)
        assertEquals(ManagerLine.SHORT, line(short, 0L))
        assertEquals(ManagerLine.SHORT, line(known.copy(partialShort = true), 100L))
        assertEquals(ManagerLine.HIDDEN, line(short, 0L, hidden = true))
    }

    @Test fun withoutAPaydayTodayIsHeldAgainstAUsualDay() {
        val noPayday = known.copy(perDayMinor = null, daysToPayday = null)
        // One rent day does not make an ordinary day look cheap: the middle of 300, 500 and 40,000 is 500.
        val week = listOf<Long?>(30_000L, 0L, null, 4_000_000L, 50_000L)
        assertEquals(ManagerLine.UNDER, line(noPayday, 50_000L, week))
        assertEquals(ManagerLine.OVER, line(noPayday, 50_001L, week))
        // Nothing to compare with: he says the amount and gives no opinion.
        assertEquals(ManagerLine.SPENT, line(noPayday, 50_000L, listOf(0L, null)))
        // No praise when nothing is left.
        assertEquals(ManagerLine.OVER, line(noPayday.copy(moneyLeftMinor = 0L), 100L, week))
    }

    @Test fun theLineIsOnlyDrawnForADailyAmount() {
        assertEquals(310_000L, known.dailyMinor)
        assertNull(known.copy(daysToPayday = 0).dailyMinor)
        assertNull(known.copy(shortfallMinor = 90_000L).dailyMinor)
        assertNull(known.copy(perDayMinor = 0L).dailyMinor)
    }

    @Test fun theJarsReachBackIntoLastMonth() {
        val app = RuntimeEnvironment.getApplication()
        PesaTrackDatabase.resetForTests()
        app.deleteDatabase("pesatrack.db")
        try {
            fun pay(code: String, iso: String, amount: Long, fee: Long) {
                val at = Instant.parse(iso).toEpochMilli()
                assertTrue(TransactionStore.get(app).insertIfNew(
                    parsed = ParsedMpesaTransaction(
                        transactionCode = code, amountMinor = amount, type = MpesaTransactionType.BUY_GOODS,
                        counterparty = "Synthetic shop $code", feeMinor = fee, balanceMinor = null,
                        occurredAtText = null, rawMessage = "invented receipt $code"
                    ),
                    sourcePackage = null, sourceKind = "test", receivedAtEpochMs = at, occurredAtEpochMs = at,
                    directionOverride = MoneyDirection.EXPENSE, reviewStateOverride = ReviewState.USER_CLASSIFIED,
                    rebuildPayCycles = false, runRelationshipReconciliation = false, runMirrorCorrelation = false
                ))
            }
            pay("SAMPLE0001", "2026-12-31T20:59:00Z", 50_000L, 1_000L) // 23:59 on 31 December
            pay("SAMPLE0002", "2026-12-31T21:00:00Z", 20_000L, 0L)     // 00:00 on 1 January
            pay("SAMPLE0003", "2026-12-01T09:00:00Z", 90_000L, 0L)     // before the jars

            val read = readHomeDays(app, now)
            assertEquals(listOf(51_000L, 20_000L, 0L), read.takeLast(3).map { it.spentMinor })
            assertEquals(71_000L, read.sumOf { it.spentMinor ?: 0L })
            // The month and the year begin at midnight in Nairobi, and December belongs to neither.
            assertEquals(HomeSpent(20_000L, 20_000L), readHomeSpent(app, now))
            assertEquals(HomeSpent(141_000L, 141_000L), readHomeSpent(app, Instant.parse("2026-12-31T20:59:59Z").toEpochMilli()))
            // Activity opens on the same seven days, so both pages say the same amount.
            val week = activityPeriodRange(ReportPeriod.WEEK, now, com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone)
            assertEquals(homeDayStarts(now).let { it.first() to it.last() }, week.startEpochMs to week.endExclusiveEpochMs)
            assertEquals(homeWeekSpent(read), activityTickerMoneyOut(TransactionStore.get(app)
                .activitySnapshotBetween(week.startEpochMs, week.endExclusiveEpochMs, now, performMaintenance = false).summary))
        } finally {
            PesaTrackDatabase.resetForTests()
            app.deleteDatabase("pesatrack.db")
        }
    }
}
