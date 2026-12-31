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
import androidx.compose.ui.test.performScrollTo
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
    private var tapped: HomeDay? = null

    private fun show(data: HomeSafeHeroData, week: List<HomeDay>? = days, failed: Boolean = false) = compose.setContent {
        PesaTrackTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                HomeMoneyHero(data, week, failed, hidden, {}, { tapped = it })
            }
        }
    }

    @Test fun aTapOnABarGivesThatDay() {
        show(known)
        compose.onNodeWithText("KES 3,100 a day").assertExists()
        compose.onNodeWithText("days to payday", substring = true).assertExists()
        compose.onNodeWithText("Only 1,300 today.\nKeep it up!").assertExists()
        compose.onNodeWithContentDescription("Saturday 2 Jan, spent KES 1,300").assertExists()
        compose.onNodeWithContentDescription("Thursday 31 Dec, spent KES 1,100").performScrollTo().performClick()
        assertEquals(days[4], tapped)
    }

    @Test fun praiseChangesFromOneDayToTheNext() {
        val start = days.last().startMs
        assertEquals(3, (0..2).map { underLine(start + it * 86_400_000L) }.toSet().size)
        assertEquals(underLine(start), underLine(start + 86_399_999L))
    }

    @Test fun theWeekTotalIsTheSumOfTheSevenJars() {
        // 700 + 800 + 900 + 1,000 + 1,100 + 1,200 + 1,300.
        assertEquals(7, days.size)
        assertEquals(700_000L, homeWeekSpent(days))
        show(known)
        compose.onNodeWithText("KES 7,000", useUnmergedTree = true).assertExists()
    }

    @Test fun aWeekWithAnUnknownOrHugeDayHasNoTotal() {
        assertNull(homeWeekSpent(days.dropLast(1) + days.last().copy(spentMinor = null)))
        assertNull(homeWeekSpent(days.dropLast(1) + days.last().copy(spentMinor = Long.MAX_VALUE)))
    }

    @Test fun hidingBalancesLeavesNoAmountOnScreenOrForAScreenReader() {
        hidden = true
        show(known)
        listOf("KES", "1,300", "3,100").forEach { amount ->
            assertTrue(compose.onAllNodesWithText(amount, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            compose.onNodeWithContentDescription(amount, substring = true).assertDoesNotExist()
        }
        compose.onNodeWithContentDescription("Saturday 2 Jan, amount hidden").assertExists()
        compose.onNodeWithText("My eyes are closed. I see nothing.").assertExists()
    }

    @Test fun missingFiguresAreSaidNotGuessed() {
        val week = listOf(days.first().copy(spentMinor = null)) + days.drop(1)
        show(known.copy(moneyLeftMinor = null, perDayMinor = null, daysToPayday = null, partial = true), week)
        // The money left and the week total.
        assertEquals(2, compose.onAllNodesWithText("Unavailable", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Some balances are missing or old, so they are left out.").assertDoesNotExist()
        // The warning is one tap away, behind the triangle.
        compose.onNodeWithContentDescription("Some money may be missing").performClick()
        compose.onNodeWithText("Some balances are missing or old, so they are left out.").assertExists()
        compose.onNodeWithContentDescription("Sunday 27 Dec, spending unavailable").assertExists()
    }

    @Test fun daysThatCannotBeReadAreNotShownAsZero() {
        show(known, week = null, failed = true)
        compose.onNodeWithText("Daily spending is unavailable right now.").assertExists()
        compose.onNodeWithText("I can’t add up today yet.").assertExists()
        compose.onNodeWithText("0").assertDoesNotExist()
    }

    @Test fun aShortfallIsSaidUnderTheFigure() {
        show(known.copy(moneyLeftMinor = 0L, perDayMinor = 0L, shortfallMinor = 90_000L))
        compose.onNodeWithText("KES 900 short", substring = true).assertExists()
        compose.onNodeWithText("a day until payday", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Not enough for bills.\nSlow down.").assertExists()
    }

    @Test fun homeNeverAsksForAPayday() {
        show(known.copy(perDayMinor = null, daysToPayday = null))
        // What the bars mean is one tap away, not a line on the page.
        compose.onNodeWithText("taller bar", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("About these bars").performClick()
        compose.onNodeWithText("taller bar", substring = true).assertExists()
        compose.onNodeWithText("payday", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("a day until", substring = true).assertDoesNotExist()
        compose.onNodeWithText("1,300 today.\nSlow down a little.").assertExists()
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
        } finally {
            PesaTrackDatabase.resetForTests()
            app.deleteDatabase("pesatrack.db")
        }
    }
}
