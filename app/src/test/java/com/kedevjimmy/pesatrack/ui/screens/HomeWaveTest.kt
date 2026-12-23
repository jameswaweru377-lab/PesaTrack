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
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kedevjimmy.pesatrack.R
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
        HomeDay(start, if (index == 0) null else index * 10_000L, if (index == 13) 3_400L else 0L, emptyList(), true)
    }
    private val known = HomeSafeHeroData("KES 12,400", 4, "KES 3,100", "KES 4,800", "KES 2,000", null, false, false)

    private var chosen by mutableStateOf(days.last())
    private var hidden by mutableStateOf(false)

    private fun show(data: HomeSafeHeroData) = compose.setContent {
        PesaTrackTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                HomeMoneyHero(data, hidden) {}
                HomeSpending(data, days, false, chosen, hidden, { chosen = it }, {})
            }
        }
    }

    @Test fun opensOnTodayAndATapShowsThatDay() {
        show(known)
        compose.onNodeWithText("Today, you spent").assertExists()
        compose.onNodeWithText("KES 1,300").assertExists()
        compose.onNodeWithText("KES 34 of it was fees.").assertExists()
        compose.onNodeWithContentDescription("Saturday 2 Jan, spent KES 1,300").assertIsSelected()

        compose.onNodeWithContentDescription("Thursday 31 Dec, spent KES 1,100").performScrollTo().performClick()
        compose.onNodeWithText("Thursday 31 Dec, you spent").assertExists()
        compose.onNodeWithText("KES 1,100").assertExists()
        compose.onNodeWithText("of it was fees", substring = true).assertDoesNotExist()
    }

    @Test fun theWeekAddsUpTheLastSevenDaysOnly() {
        // Days 7 to 13 of the strip: 700 + 800 + 900 + 1,000 + 1,100 + 1,200 + 1,300.
        assertEquals(700_000L, homeWeekSpent(days))
        show(known)
        compose.onNodeWithText("Spent in the last 7 days").assertExists()
        compose.onNodeWithText("KES 7,000").assertExists()
    }

    @Test fun aWeekWithAnUnknownOrHugeDayHasNoTotal() {
        assertNull(homeWeekSpent(days.dropLast(1) + days.last().copy(spentMinor = null)))
        assertNull(homeWeekSpent(days.dropLast(1) + days.last().copy(spentMinor = Long.MAX_VALUE)))
    }

    @Test fun hidingBalancesLeavesNoAmountOnScreenOrForAScreenReader() {
        hidden = true
        show(known)
        compose.onAllNodesWithText("KES", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        compose.onNodeWithContentDescription("Saturday 2 Jan, amount hidden").assertExists()
        compose.onNodeWithContentDescription("KES", substring = true).assertDoesNotExist()
    }

    @Test fun missingFiguresAreSaidNotGuessed() {
        chosen = days.first()
        show(known.copy(moneyLeft = null, bills = null, perDay = null, daysToPayday = null, partial = true))
        assertEquals(3, compose.onAllNodesWithText("Unavailable", substring = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Some balances are missing or old, so they are left out.").assertExists()
    }

    @Test fun aShortfallIsSaidUnderTheFigure() {
        show(known.copy(shortfall = "KES 900"))
        compose.onNodeWithText("KES 900 short", substring = true).assertExists()
    }

    @Test fun theSayingFitsTheMoment() {
        fun saying(data: HomeSafeHeroData) = homeSaying(data).first
        assertEquals(R.string.saying_little, saying(known))
        assertEquals(R.string.saying_patience, saying(known.copy(daysToPayday = 3)))
        assertEquals(R.string.saying_little, saying(known.copy(daysToPayday = 0)))
        assertEquals(R.string.saying_little, saying(known.copy(daysToPayday = null)))
        // Money being short wins, even just before payday.
        assertEquals(R.string.saying_hurry, saying(known.copy(daysToPayday = 1, shortfall = "KES 900")))
        assertEquals(R.string.saying_hurry, saying(known.copy(partialShort = true)))
        show(known)
        compose.onNodeWithText("Haba na haba hujaza kibaba").assertExists()
    }

    @Test fun theStripReachesBackIntoLastMonth() {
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
            pay("SAMPLE0003", "2026-12-01T09:00:00Z", 90_000L, 0L)     // before the strip

            val read = readHomeDays(app, now)
            assertEquals(listOf(51_000L, 20_000L, 0L), read.takeLast(3).map { it.spentMinor })
            assertEquals(71_000L, read.sumOf { it.spentMinor ?: 0L })
        } finally {
            PesaTrackDatabase.resetForTests()
            app.deleteDatabase("pesatrack.db")
        }
    }
}
