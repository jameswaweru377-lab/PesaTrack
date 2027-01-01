package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.kedevjimmy.pesatrack.data.local.SalaryExtra
import com.kedevjimmy.pesatrack.data.local.SalaryExtraKind
import com.kedevjimmy.pesatrack.data.local.SalaryReceipt
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.domain.payroll.*
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import java.time.Instant
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Setting up a salary, answering on payday, and the payslip sums. Everything is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h2000dp")
class SalaryPagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val now = Instant.parse("2026-12-26T05:10:00Z").toEpochMilli()
    private val rule = SmartRule("salary", "", TransactionCategory.INCOME, displayLabel = "Example employer", plannedAmountMinor = 6_500_000,
        startsPayCycle = true, payWindowStartDay = 25, payWindowEndDay = 28)

    @Test fun theFirstTapIsOneDayAndTheSecondIsTheLast() {
        val one = PaydayPick().tap(25)
        assertEquals(25 to 25, one.start to one.end)
        val range = one.tap(28)
        assertEquals(25 to 28, range.start to range.end)
        assertEquals((25..28).toList(), (1..31).filter { it in range })
        // A third tap starts again, and a last day before the first runs into the next month.
        assertEquals(28 to 28, range.tap(28).let { it.start to it.end })
        assertEquals(listOf(1, 2, 28, 29, 30, 31), (1..31).filter { it in PaydayPick().tap(28).tap(2) })
        assertTrue((1..31).none { it in PaydayPick() })
    }

    @Test fun nothingIsInventedInAnEmptySetup() {
        var saved: SalarySetup? = null
        compose.setContent { PesaTrackTheme {
            SalarySetupPage(null, "", null, listOf(MoneyAccount("bank", "Example bank", AccountType.BANK)), "bank", false, false, null,
                PaddingValues(), {}) { saved = it }
        } }
        compose.onNodeWithTag("salary-payer").performTextInput("Example employer")
        compose.onNodeWithTag("salary-usual").performTextInput("65000")
        compose.onNodeWithTag("salary-save").performScrollTo().performClick()
        assertNull("No days were picked", saved)
        compose.onNodeWithTag("salary-day-25").performScrollTo().performClick()
        compose.onNodeWithTag("salary-day-28").performClick()
        compose.onNodeWithTag("count-month").performScrollTo().performClick()
        compose.onNodeWithTag("salary-save").performScrollTo().performClick()
        assertEquals(SalarySetup("Example employer", "bank", 6_500_000, 25, 28, true), saved)
    }

    private fun ask(receipts: List<SalaryReceipt> = emptyList(), usual: SmartRule = rule, onYes: (SalaryAnswer) -> Unit) = compose.setContent {
        PesaTrackTheme { SalaryQuestion(usual, "Example bank", receipts, null, false, null, {}, onYes, {}, now) }
    }

    @Test fun yesSendsTheUsualAmountTheExtraAndTheTime() {
        var answer: SalaryAnswer? = null
        ask { answer = it }
        compose.onNodeWithText("Bonus").performScrollTo().performClick()
        compose.onNodeWithTag("salary-record").performScrollTo().performClick()
        assertNull("The bonus has no amount yet", answer)
        compose.onNodeWithTag("salary-extra").performTextInput("5000")
        compose.onNodeWithText("KES 70,000").assertExists()
        compose.onNodeWithTag("salary-record").performScrollTo().performClick()
        assertEquals(SalaryAnswer(7_000_000, now, SalaryExtra(500_000, SalaryExtraKind.BONUS)), answer)
    }

    @Test fun withoutAUsualAmountItIsAsked() {
        var answer: SalaryAnswer? = null
        ask(usual = rule.copy(plannedAmountMinor = null)) { answer = it }
        compose.onNodeWithTag("salary-record").performScrollTo().performClick()
        assertNull(answer)
        compose.onNodeWithTag("salary-amount").performScrollTo().performTextInput("61000")
        compose.onNodeWithTag("salary-record").performScrollTo().performClick()
        assertEquals(SalaryAnswer(6_100_000, now, null), answer)
    }

    @Test fun moreMoneyForTheSamePaydayIsNeverFilledInAsAnotherSalary() {
        var answer: SalaryAnswer? = null
        ask(listOf(SalaryReceipt(1, 6_500_000, now - 86_400_000L, "Example employer", "bank", true))) { answer = it }
        compose.onNodeWithText("Your salary already came", substring = true).assertExists()
        compose.onNodeWithTag("salary-record").performScrollTo().performClick()
        assertNull(answer)
    }

    private fun slip(period: String, vararg lines: Pair<PayrollLineType, Long>, gross: Long = 8_850_000): PayrollRecord {
        val off = lines.sumOf { it.second }
        return PayrollRecord(period, 1, PayrollDraft("Example employer", period, gross, gross - off, PayrollSource.MANUAL,
            lines.map { PayrollLine(it.first.title, it.first, PayrollLineRole.EMPLOYEE_DEDUCTION, it.second) }), 0, 0)
    }

    @Test fun whereThePayWentAddsUpToThePayBeforeDeductions() {
        val draft = slip("2026-12", PayrollLineType.TAX to 1_095_000, PayrollLineType.NSSF to 432_000, PayrollLineType.HEALTH to 323_000).draft
        val parts = payslipParts(draft)!!
        assertEquals(draft.grossMinor, draft.netMinor + parts.sumOf { it.second })
        assertEquals(listOf(PayrollLineType.TAX, PayrollLineType.NSSF, PayrollLineType.HEALTH), parts.map { it.first })
        assertNull("Figures that do not add up show no split", payslipParts(draft.copy(netMinor = draft.netMinor - 1)))
    }

    @Test fun theYearStopsAtTheShownMonthAndLeavesOtherYearsOut() {
        val slips = listOf(slip("2025-12", PayrollLineType.TAX to 900_000), slip("2026-10", PayrollLineType.TAX to 100_000),
            slip("2026-11", PayrollLineType.TAX to 200_000, PayrollLineType.NSSF to 50_000), slip("2026-12", PayrollLineType.TAX to 400_000))
        assertEquals(listOf(PayrollLineType.TAX to 300_000L, PayrollLineType.NSSF to 50_000L), payslipYear(slips, slips[2]))
        val broken = slips[1].copy(draft = slips[1].draft.copy(netMinor = 1))
        assertNull("A month that cannot be added leaves no total", payslipYear(listOf(broken, slips[2]), slips[2]))
    }
}
