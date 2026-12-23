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
    private var payday = false

    private fun show(data: HomeSafeHeroData, week: List<HomeDay>? = days, failed: Boolean = false) = compose.setContent {
        PesaTrackTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                HomeMoneyHero(data, week, failed, hidden, {}, { payday = true }, { tapped = it })
            }
        }
    }

    @Test fun aTapOnAJarGivesThatDay() {
        show(known)
        compose.onNodeWithText("KES 3,100 a day until payday").assertExists()
        compose.onNodeWithText("The dotted line is 3,100, what you have for each day.").assertExists()
        compose.onNodeWithText("Leo umetumia 1,300 tu. Endelea hivyo!").assertExists()
        compose.onNodeWithContentDescription("Saturday 2 Jan, spent KES 1,300").assertExists()
        compose.onNodeWithContentDescription("Thursday 31 Dec, spent KES 1,100").performScrollTo().performClick()
        assertEquals(days[4], tapped)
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
        compose.onNodeWithText("Nimefunga macho! Sioni kitu.").assertExists()
    }

    @Test fun missingFiguresAreSaidNotGuessed() {
        val week = listOf(days.first().copy(spentMinor = null)) + days.drop(1)
        show(known.copy(moneyLeftMinor = null, perDayMinor = null, daysToPayday = null, partial = true), week)
        // The money left and the week total.
        assertEquals(2, compose.onAllNodesWithText("Unavailable", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Some balances are missing or old, so they are left out.").assertExists()
        compose.onNodeWithContentDescription("Sunday 27 Dec, spending unavailable").assertExists()
    }

    @Test fun daysThatCannotBeReadAreNotShownAsZero() {
        show(known, week = null, failed = true)
        compose.onNodeWithText("Daily spending is unavailable right now.").assertExists()
        compose.onNodeWithText("Sijui ya leo bado.").assertExists()
        compose.onNodeWithText("0").assertDoesNotExist()
    }

    @Test fun aShortfallIsSaidUnderTheFigure() {
        show(known.copy(moneyLeftMinor = 0L, perDayMinor = 0L, shortfallMinor = 90_000L))
        compose.onNodeWithText("KES 900 short", substring = true).assertExists()
        compose.onNodeWithText("a day until payday", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Pesa haitoshi bills. Tupunguze kidogo.").assertExists()
    }

    @Test fun shoshoAsksForThePaydayAndTheBubbleOpensIt() {
        show(known.copy(perDayMinor = null, daysToPayday = null))
        compose.onNodeWithText("Tell us your payday to see a daily amount").assertExists()
        compose.onNodeWithText("A fuller jar means you spent more that day.").assertExists()
        compose.onNodeWithText("Unalipwa lini? Niambie.").performClick()
        assertTrue(payday)
    }

    @Test fun shoshoOnlyPraisesADayInsideTheDailyAmount() {
        assertEquals(ShoshoLine.UNDER, shoshoLine(known, 310_000L, false))
        assertEquals(ShoshoLine.OVER, shoshoLine(known, 310_001L, false))
        assertEquals(ShoshoLine.NOTHING_SPENT, shoshoLine(known, 0L, false))
        assertEquals(ShoshoLine.DAY_UNKNOWN, shoshoLine(known, null, false))
        assertEquals(ShoshoLine.OVER, shoshoLine(known.copy(moneyLeftMinor = 0L, perDayMinor = 0L), 100L, false))
        assertEquals(ShoshoLine.PAYDAY_TODAY, shoshoLine(known.copy(daysToPayday = 0), 100L, false))
        assertEquals(ShoshoLine.NO_BALANCE, shoshoLine(known.copy(moneyLeftMinor = null, perDayMinor = null), 100L, false))
        // Money being short wins over a cheap day, and hiding wins over everything.
        val short = known.copy(shortfallMinor = 90_000L)
        assertEquals(ShoshoLine.SHORT, shoshoLine(short, 0L, false))
        assertEquals(ShoshoLine.SHORT, shoshoLine(known.copy(partialShort = true), 100L, false))
        assertEquals(ShoshoLine.HIDDEN, shoshoLine(short, 0L, true))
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
