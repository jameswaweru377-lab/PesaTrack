package com.kedevjimmy.pesatrack.ui

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.ui.screens.*
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class SalaryCompactUiTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var context: Context
    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PesaTrackDatabase.resetForTests(); context.deleteDatabase("pesatrack.db")
    }
    @After fun clean() { compose.runOnIdle { }; PesaTrackDatabase.resetForTests(); context.deleteDatabase("pesatrack.db") }
    private fun at(date: String) = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!.time
    private fun salaryRule() = RuleStore.get(context).save(name = "Salary", counterpartyContains = "",
        counterpartyExact = "XYZ SCHOOL", displayLabel = "XYZ SCHOOL", category = TransactionCategory.INCOME,
        direction = MoneyDirection.INCOME, preset = RulePreset.SALARY, startsPayCycle = true,
        accountId = AccountStore.DEFAULT_MPESA_ID, payWindowStartDay = 24, payWindowEndDay = 28)
    @Test fun setupAsksForTheAccountAndTheDays() {
        var saved: SalarySetup? = null
        compose.setContent { PesaTrackTheme(darkTheme = true) {
            SalarySetupPage(null, "XYZ SCHOOL", 5_000_000, listOf(MoneyAccount("a", "M-Pesa", AccountType.MOBILE_WALLET),
                MoneyAccount("b", "Example bank", AccountType.BANK)), "a", false, false, null, PaddingValues(), {}) { saved = it }
        } }
        compose.onNodeWithTag("salary-account").performClick()
        compose.onNodeWithTag("salary-account-b").performClick()
        compose.onNodeWithTag("salary-page").performScrollToNode(hasTestTag("salary-day-25"))
        compose.onNodeWithTag("salary-day-25").performClick()
        compose.onNodeWithTag("salary-day-28").performClick()
        compose.onNodeWithTag("salary-page").performScrollToNode(hasTestTag("salary-save"))
        compose.onNodeWithTag("salary-save").performClick()
        assertEquals(SalarySetup("XYZ SCHOOL", "b", 5_000_000, 25, 28, false), saved)
    }
    @Test fun receiptDateOpensCalendarAndKeepsSelectedDay() {
        val original = at("2025-09-28"); var selected = 0L
        compose.setContent { PesaTrackTheme(darkTheme = false) { SalaryReceiptDateButton(original, true) { selected = it } } }
        compose.onNodeWithTag("salary-receipt-date").performClick()
        compose.onNodeWithText("Receipt date").assertIsDisplayed()
        compose.onNodeWithTag("salary-date-confirm").performClick()
        assertEquals(original, selected)
    }
    @Test fun salaryTabsRecordAndConfirmRemovalWithoutLosingSource() {
        val rule = salaryRule()
        compose.setContent { PesaTrackTheme { SalaryScreen(PaddingValues()) } }
        val page = compose.onNodeWithTag("salary-page")
        compose.waitUntil(10000) { compose.onAllNodesWithTag("salary-paid").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("salary-paid").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithTag("salary-amount").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("salary-amount").performTextInput("50000")
        compose.onNodeWithTag("salary-record").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Last salary").fetchSemanticsNodes().isNotEmpty() }
        page.performScrollToNode(hasText("See all"))
        compose.onNodeWithText("See all").performClick()
        page.performScrollToNode(hasContentDescription("Remove salary entry"))
        compose.onNodeWithContentDescription("Remove salary entry").performClick()
        compose.onNodeWithText("Remove this salary?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, SalaryReceiptRepository(context).receipts(rule.id).size)
        compose.onNodeWithContentDescription("Remove salary entry").performClick()
        compose.onNodeWithTag("salary-remove-confirm").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("No salary recorded yet").fetchSemanticsNodes().isNotEmpty() }
        assertNull(PayCycleStore.get(context).currentCycle())
        assertTrue(RuleStore.get(context).getById(rule.id)!!.enabled)
        page.performScrollToNode(hasTestTag("salary-source"))
        compose.onNodeWithTag("salary-source").performClick()
        compose.onNodeWithText("M-Pesa").assertIsDisplayed()
    }
}
