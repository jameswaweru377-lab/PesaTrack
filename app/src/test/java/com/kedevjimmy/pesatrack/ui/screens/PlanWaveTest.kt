package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.DebtBalanceQuality
import com.kedevjimmy.pesatrack.data.local.SalaryReceipt
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftCommitments
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftPolicy
import com.kedevjimmy.pesatrack.domain.rules.PlanSpendableAccount
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastBill
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastBillCadence
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Invented names, dates and amounts only. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w360dp-h800dp-mdpi")
class PlanWaveTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun at(text: String) = Instant.parse(text).toEpochMilli()
    private val now = at("2026-12-23T09:00:00Z")
    private val salaryDay = at("2026-12-10T06:00:00Z")
    private val payday = at("2027-01-09T06:00:00Z")
    private fun due(name: String, day: String) = SalaryForecastCommitment(name, name, 100_000L, at("${day}T00:00:00Z"))

    @Test fun theMatatuMovesForwardEveryDayAndReachesTheFlagOnPayday() {
        val fronts = (0..30L).map { planRoad(salaryDay + it * 86_400_000L, salaryDay, payday, emptyList()).front }
        assertTrue(fronts.zipWithNext().all { (before, after) -> after > before })
        assertEquals(104f, fronts.first(), 0.01f)
        assertEquals(344f, fronts.last(), 0.01f)
    }

    @Test fun billsStandInDateOrderBetweenTodayAndPayday() {
        val road = planRoad(now, salaryDay, payday,
            listOf(due("Club", "2027-01-05"), due("Wi-Fi", "2026-12-28"), due("Water", "2026-12-31")))
        assertEquals(listOf("Wi-Fi", "Water", "Club"), road.pins.map { it.label })
        assertTrue(road.pins.all { it.x > road.front && it.x < PLAN_ROAD_FLAG })
    }

    @Test fun crowdedAndOverdueBillsNeverOverlapOrFallBehindTheMatatu() {
        val road = planRoad(now, salaryDay, payday,
            (1..28).map { due("Bill $it", "2026-12-%02d".format(it)) } + due("Late", "2026-11-28"))
        assertTrue(road.pins.isNotEmpty())
        assertTrue(road.pins.all { it.x > road.front })
        assertTrue(road.pins.zipWithNext().all { (a, b) -> b.x - a.x >= 16f && a.y != b.y })
        // The day before payday there is no room left, and that must not fail.
        assertTrue(planRoad(payday - 86_400_000L, salaryDay, payday, listOf(due("Late", "2027-01-01"))).pins.isEmpty())
    }

    @Test fun aRoadWithoutAPaydayHasNoStopsAndNoEnd() {
        val road = planRoad(now, salaryDay, null, listOf(due("Water", "2026-12-30")))
        assertFalse(road.hasPayday)
        assertTrue(road.pins.isEmpty())
    }

    @Test fun aPaydayWithoutAKnownSalaryStartsTheRoadToday() {
        assertEquals(104f, planRoad(now, null, payday, emptyList()).front, 0.01f)
        assertEquals(344f, planRoad(payday, null, payday, emptyList()).front, 0.01f)
    }

    private fun debt(owed: Long, quality: DebtBalanceQuality = DebtBalanceQuality.OBSERVED, unresolved: Boolean = false,
        seen: Long? = now) = DebtAccountSnapshot("id$owed$quality", "LENDER", "Example lender", owed, quality, seen, null, null, unresolved)

    @Test fun debtsAreAddedOnlyWhenEveryOpenOneIsKnown() {
        assertEquals(PlanDebts(PlanDebtState.OWED, 770_000L), planDebts(listOf(debt(650_000L), debt(120_000L), debt(0L))))
        assertTrue(planDebts(listOf(debt(650_000L), debt(120_000L, DebtBalanceQuality.ESTIMATED))).estimated)
        assertEquals(PlanDebtState.UNSURE, planDebts(listOf(debt(650_000L), debt(0L, DebtBalanceQuality.UNKNOWN))).state)
        assertEquals(PlanDebtState.UNSURE, planDebts(listOf(debt(650_000L, unresolved = true))).state)
        assertEquals(PlanDebtState.UNSURE, planDebts(listOf(debt(Long.MAX_VALUE), debt(5L))).state)
    }

    @Test fun nothingOwedNeedsAMessageThatSaysSo() {
        assertEquals(PlanDebtState.CLEAR, planDebts(listOf(debt(0L))).state)
        assertEquals(PlanDebtState.NONE, planDebts(emptyList()).state)
        assertEquals(PlanDebtState.NONE, planDebts(listOf(debt(0L, DebtBalanceQuality.UNKNOWN, seen = null))).state)
    }

    private fun left(cash: Long?, planned: Boolean = true) = MoneyLeftPolicy.calculate(
        listOf(PlanSpendableAccount("wallet", cash, false)),
        MoneyLeftCommitments(listOf(SalaryForecastBill("water", "Water", 620_000L, SalaryForecastBillCadence.MONTHLY, 30)),
            setAsideMinor = 200_000L, confirmedPaydayEpochMs = payday.takeIf { planned }, cycleStartEpochMs = salaryDay), now)

    private val tiles = PlanTiles(PlanBudgetPace(4_020_000L, 4_750_000L, 0L), listOf(4_020_000L), true, 1_200_000L, 4_000_000L, true,
        PlanDebts(PlanDebtState.OWED, 770_000L), listOf(SalaryReceipt(1L, 6_500_000L, salaryDay, "Example", null, false)))

    private fun show(cash: Long?, planned: Boolean = true, hidden: Boolean = false, data: PlanTiles = tiles, onPayday: () -> Unit = {}) {
        val money = left(cash, planned)
        compose.setContent {
            PesaTrackTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    PlanWaveHero(money, planRoad(now, salaryDay, payday.takeIf { planned }, money.dueBills),
                        salaryDay.takeIf { planned }, payday.takeIf { planned }, hidden, {}, onPayday)
                    PlanWaveParts(money, hidden) {}
                    PlanWaveTiles(data, hidden, {}, {}, {}, {})
                    PlanWaveBills(money.dueBills, planned, true, now, hidden, {}, {})
                }
            }
        }
    }

    @Test fun showsThePartsThatMakeTheAmount() {
        show(2_665_000L)
        listOf("KES 18,450", "KES 1,085.29 a day. 17 days to payday.", "10 Dec", "9 Jan", "26,650", "\u22126,200", "\u22122,000",
            "7,300 left", "12,000 saved", "7,700 to pay back", "65,000 on 10 Dec", "Wed 30 December").forEach {
            compose.onNodeWithText(it).assertExists()
        }
        compose.onNodeWithText("Tell us your payday").assertDoesNotExist()
    }

    @Test fun withoutAPaydayItAsksAndGivesNoDailyAmount() {
        var asked = false
        show(2_665_000L, planned = false) { asked = true }
        compose.onNodeWithText("When is payday? Then we can say how much a day.").assertDoesNotExist()
        compose.onNodeWithContentDescription("About your money left").performClick()
        compose.onNodeWithText("When is payday? Then we can say how much a day.").assertExists()
        compose.onNodeWithText("Got it").performClick()
        compose.onNodeWithText("Unpaid bills").assertExists()
        assertTrue(compose.onAllNodesWithText("to payday", substring = true).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Tell us your payday").performScrollTo().performClick()
        assertTrue(asked)
    }

    @Test fun beingShortSaysHowMuch() {
        show(500_000L)
        compose.onNodeWithText("KES 0").assertExists()
        compose.onNodeWithText("KES 3,200 short for your bills and the money you set aside.").assertExists()
    }

    @Test fun unreadFiguresAreNeverShownAsZero() {
        show(null, data = PlanTiles(hasBudgets = true, hasGoals = true))
        // The amount, "In accounts" and all four tiles.
        assertEquals(6, compose.onAllNodesWithText("Unavailable").fetchSemanticsNodes().size)
        compose.onNodeWithText("Nothing owed").assertDoesNotExist()
    }

    @Test fun anEmptyPlanInvitesTheFirstStep() {
        show(2_665_000L, data = PlanTiles(debts = PlanDebts(PlanDebtState.NONE), salaries = emptyList()))
        listOf("Set your first one", "Start your first jar", "None found yet", "Add your salary").forEach {
            compose.onNodeWithText(it).performScrollTo().assertHasClickAction()
        }
    }

    @Test fun hidingAmountsLeavesNoneOnThePage() {
        show(2_665_000L, hidden = true)
        listOf("KES", ",").forEach {
            assertTrue(compose.onAllNodesWithText(it, substring = true).fetchSemanticsNodes().isEmpty())
        }
    }
}
