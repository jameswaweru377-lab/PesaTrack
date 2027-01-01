package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftCommitments
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftPolicy
import com.kedevjimmy.pesatrack.domain.rules.PlanSpendableAccount
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Invented groups and amounts only. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w360dp-h800dp-mdpi")
class HomeMonthTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun month(spending: Map<String, Long>, total: Long?, fees: Long = 0L) = homeMonth(spending, { it.lowercase() }, total, fees)
    private fun HomeMonth.rows() = groups.sumOf { it.second } + restMinor + unsortedMinor + feesMinor + adjustmentMinor

    @Test fun everyRowAddsUpToTheTotal() {
        val spending = mapOf("RENT" to 1_750_000L, "SHOPPING" to 1_270_000L, "TRANSPORT" to 460_000L, "FOOD" to 390_000L,
            "FUN" to 40_000L, "GIFTS" to 20_000L, "OTHER" to 100_000L, "UNCATEGORIZED" to 50_000L)
        val month = month(spending, 4_115_000L, fees = 35_000L)!!
        assertEquals(listOf("rent", "shopping", "transport", "food"), month.groups.map { it.first })
        assertEquals(60_000L, month.restMinor)
        assertEquals(150_000L, month.unsortedMinor)
        assertEquals(0L, month.adjustmentMinor)
        assertEquals(month.totalMinor, month.rows())
    }

    @Test fun aFifthGroupIsNamedInsteadOfCalledOther() {
        val month = month(mapOf("A" to 5L, "B" to 4L, "C" to 3L, "D" to 2L, "E" to 1L), 15L)!!
        assertEquals(5, month.groups.size)
        assertEquals(0L, month.restMinor)
    }

    @Test fun aRefundLargerThanItsGroupIsSaidInItsOwnRow() {
        val month = month(mapOf("SHOPPING" to 500_000L, "TRANSPORT" to -80_000L), 420_000L)!!
        assertEquals(listOf("shopping" to 500_000L), month.groups)
        assertEquals(-80_000L, month.adjustmentMinor)
        assertEquals(420_000L, month.rows())
    }

    @Test fun figuresThatCannotBeAddedUpAreNotShown() {
        assertNull(month(mapOf("A" to 1L), null))
        assertNull(month(mapOf("A" to Long.MAX_VALUE, "B" to 1L, "OTHER" to 1L), 5L))
    }

    /** Seven made-up days with everything spent on the last. */
    private fun week(total: Long) = homeDayStarts(System.currentTimeMillis()).dropLast(1).mapIndexed { index, start ->
        HomeDay(start, if (index == HOME_DAYS - 1) total else 0L, 0L, emptyList(), true)
    }

    @Test fun theWeekSaysHowItComparesWithTheOneBefore() {
        compose.setContent { PesaTrackTheme { Column { HomeWeekCard(week(900_000L), HomeWeek(null, 1_130_000L, emptyList()), false) {} } } }
        compose.onNodeWithText("KES 2,300 less than the week before", useUnmergedTree = true).assertExists()
    }

    @Test fun theSectionShowsItsRowsAndHidesThemOnRequest() {
        var hidden by mutableStateOf(false)
        var opened = false
        val month = month(mapOf("RENT" to 1_750_000L, "OTHER" to 150_000L), 1_935_000L, fees = 35_000L)
        compose.setContent { PesaTrackTheme { Column { HomeWeekCard(week(1_935_000L), HomeWeek(month, null, emptyList()), hidden) { opened = true } } } }
        compose.onNodeWithText("Fees", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("See everything").performClick()
        listOf("KES 19,350", "17,500", "1,500", "350", "rent", "Not sorted", "Fees").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
        compose.onNodeWithText("Reports").performClick()
        assertTrue(opened)
        compose.runOnIdle { hidden = true }
        listOf("KES 19,350", "17,500", "1,500", "350", "rent").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist()
        }
        compose.onNodeWithText("Amounts are hidden.").assertExists()
    }

    @Test fun rowsOfAnotherMonthAreNeverShownUnderThisTotal() {
        val old = month(mapOf("RENT" to 1_750_000L), 1_750_000L)
        compose.setContent { PesaTrackTheme { Column { HomeWeekCard(week(900_000L), HomeWeek(old, null, emptyList()), false) {} } } }
        compose.onNodeWithText("KES 9,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("rent", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun theMoneyLeftSheetAddsUp() {
        val now = System.currentTimeMillis()
        val left = MoneyLeftPolicy.calculate(listOf(PlanSpendableAccount("wallet", 2_665_000L, false)),
            MoneyLeftCommitments(undatedMinor = listOf(620_000L), setAsideMinor = 200_000L), now)
        assertEquals(1_845_000L, left.leftMinor)
        compose.setContent { PesaTrackTheme { HomeMoneyLeftSheet(left, false, {}, {}, {}) } }
        listOf("KES 26,650", "\u2212KES 6,200", "\u2212KES 2,000", "KES 18,450", "Change money set aside", "See your accounts").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
    }

    @Test fun theSheetGivesAnExactGapOnlyWhenEveryBalanceIsKnown() {
        val now = System.currentTimeMillis()
        val bills = MoneyLeftCommitments(undatedMinor = listOf(620_000L))
        val known = MoneyLeftPolicy.calculate(listOf(PlanSpendableAccount("wallet", 500_000L, false)), bills, now)
        val unsure = MoneyLeftPolicy.calculate(listOf(PlanSpendableAccount("wallet", 500_000L, false),
            PlanSpendableAccount("bank", 0L, false, provisional = true)), bills, now)
        var money by mutableStateOf(known)
        compose.setContent { PesaTrackTheme { HomeMoneyLeftSheet(money, false, null, {}, {}) } }
        compose.onNodeWithText("Short by", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("KES 1,200", useUnmergedTree = true).assertExists()
        assertTrue(unsure.partialShort)
        compose.runOnIdle { money = unsure }
        compose.onNodeWithText("KES 1,200", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("do not cover your bills", substring = true, useUnmergedTree = true).assertExists()
    }
}
