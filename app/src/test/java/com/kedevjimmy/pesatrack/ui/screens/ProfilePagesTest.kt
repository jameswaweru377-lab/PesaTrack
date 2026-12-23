package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.kedevjimmy.pesatrack.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w390dp-h844dp-mdpi")
class ProfilePagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val opened = mutableListOf<String>()

    private fun label(id: Int) = context.getString(id)

    @Before fun fresh() {
        // The app starts the reminder scheduler itself; this test has no app class to do it.
        if (!androidx.work.WorkManager.isInitialized()) androidx.work.WorkManager.initialize(context, androidx.work.Configuration.Builder().build())
        com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        // Made now, so a page still reading when its test ends cannot hold the next test's new database.
        com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase.get(context).writableDatabase
        listOf("bill_schedules", "pesatrack_preferences").forEach { context.getSharedPreferences(it, 0).edit().clear().commit() }
    }

    /** Stores kept for the whole run would otherwise hand this test's database to the next class. */
    @org.junit.After fun leaveNothingBehind() = com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()

    private fun profile(page: String = "home", left: () -> Unit = {}) = compose.setContent {
        PesaTrackTheme {
            ProfileScreen(PaddingValues(), left, onReportsClick = { opened += "reports" }, onStatementsClick = { opened += "statements" },
                onPayCycleClick = { opened += "cycle" }, onSmartRulesClick = { opened += "rules" },
                onDataHealthClick = { opened += "records" }, onHistoricalImportClick = { opened += "history" }, initialPage = page)
        }
    }

    private fun tap(id: Int) {
        val row = hasText(label(id)) and hasClickAction()
        if (compose.onAllNodes(row).fetchSemanticsNodes().isEmpty()) compose.onNode(hasScrollAction() and hasScrollToNodeAction()).performScrollToNode(row)
        compose.onAllNodes(row).onFirst().performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test fun everyRowOnProfileOpensItsPage() {
        profile()
        listOf(R.string.pro_reports, R.string.pro_statements, R.string.pro_pay_cycle, R.string.pro_sorting).forEach(::tap)
        assertEquals(listOf("reports", "statements", "cycle", "rules"), opened)
        listOf(R.string.pro_lock to R.string.pro_askari_is, R.string.pro_backup to R.string.pro_granary_is, R.string.pro_reminders_title to R.string.rem_crows,
            R.string.pro_messages to R.string.msg_none, R.string.pro_look to R.string.look_line, R.string.pro_privacy to R.string.prv_leaves,
            R.string.pro_about to R.string.abt_version).forEach { (row, shows) ->
            tap(row)
            compose.onNodeWithText(label(shows)).assertExists()
            back()
            compose.onNodeWithTag("profile-home").assertExists()
        }
    }

    @Test fun theTopShowsTheNameOnceAndSaysWhatIsMissing() {
        context.getSharedPreferences("pesatrack_preferences", 0).edit().putString("profile_name", "Amani Baraka Otieno").commit()
        profile()
        compose.onNode(hasText("Amani") and hasText("Baraka Otieno")).assertExists()
        // Nothing protects the money yet, so each fact says so and the first one gets a card.
        compose.onNode(hasText(label(R.string.pro_lock)) and hasText(label(R.string.pro_off)) and hasClickAction()).assertExists()
        compose.onNode(hasText(label(R.string.pro_backup)) and hasText(label(R.string.pro_none)) and hasClickAction()).assertExists()
        compose.onNodeWithText(label(R.string.pro_care_lock)).assertExists()
        compose.onNodeWithContentDescription(label(R.string.pro_photo)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("profile-home").assertDoesNotExist()
    }

    @Test fun noWarningWhileEverythingIsLookedAfter() {
        val now = System.currentTimeMillis()
        val good = ProfileCare(locked = true, fingerprint = false, backupMs = now, reminders = 4, alertsAllowed = true, smsOn = true, bankAlertsOn = false)
        var care by androidx.compose.runtime.mutableStateOf(good)
        compose.setContent { PesaTrackTheme { ProfileHome(PaddingValues(), care, null, false, {}, {}, {}, {}, {}) } }
        val warnings = listOf(R.string.pro_care_lock, R.string.pro_care_messages, R.string.pro_care_backup, R.string.pro_care_old_backup)
        warnings.forEach { compose.onNodeWithText(label(it)).assertDoesNotExist() }
        compose.onNode(hasText(label(R.string.pro_reminders_title)) and hasText("4 on")).assertExists()
        // Reminders the phone blocks are never shown as working.
        compose.runOnIdle { care = good.copy(alertsAllowed = false) }
        compose.onNode(hasText(label(R.string.pro_reminders_title)) and hasText(label(R.string.pro_blocked))).assertExists()
    }

    @Test fun backWalksThePagesInOrderAndThenLeaves() {
        var left = 0
        profile { left++ }
        tap(R.string.pro_privacy)
        tap(R.string.prv_messages)
        compose.onNodeWithText(label(R.string.msg_none)).assertExists()
        back()
        compose.onNodeWithText(label(R.string.prv_leaves)).assertExists()
        back()
        compose.onNodeWithTag("profile-home").assertExists()
        assertEquals(0, left)
        back()
        assertEquals(1, left)
    }

    @Test fun aPageOpenedDirectlyLeavesProfileOnBack() {
        var left = 0
        profile("notifications") { left++ }
        compose.onNodeWithText(label(R.string.rem_crows)).assertExists()
        back()
        assertEquals(1, left)
    }

    @Test fun billReminderDaysCannotChangeWhileBillsAreOffAndAreKept() {
        BillSchedules(context).setGlobalReminderLeadDays(3, enable = false)
        profile("notifications")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label(R.string.rem_before_bill)))
        compose.onNode(hasText("3 days") and hasClickAction()).assertIsNotEnabled().assertIsSelected()
        compose.onNode(hasText("1 day") and hasClickAction()).assertIsNotEnabled()
        assertFalse(BillSchedules(context).remindersEnabled())
        assertEquals(3, BillSchedules(context).globalReminderLeadDays())
    }

    @Test fun aReminderSwitchIsSavedAtOnce() {
        BillSchedules(context).setGlobalReminderLeadDays(3, enable = false)
        profile("notifications")
        compose.onNode(hasText(label(R.string.rem_bills)) and isToggleable()).assertIsOff().performScrollTo().performClick().assertIsOn()
        assertTrue(BillSchedules(context).remindersEnabled())
        assertEquals(3, BillSchedules(context).globalReminderLeadDays())
    }

    @Test fun privacyExplainsHowDataIsHandledOnlyWhenAsked() {
        profile("privacy")
        compose.onNodeWithText(label(R.string.prv_detail_voice)).assertDoesNotExist()
        tap(R.string.prv_more)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label(R.string.prv_detail_voice)))
        compose.onNodeWithText(label(R.string.prv_detail_voice)).assertExists()
    }

    @Test fun helpFindsAnswersAndSaysWhenThereAreNone() {
        profile("support")
        compose.onNode(hasSetTextAction()).performTextInput("forgot pin")
        compose.onNodeWithText(label(R.string.help_pin)).assertExists()
        compose.onNodeWithText(label(R.string.help_balance)).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement("zzz")
        compose.onNodeWithText(label(R.string.help_none)).assertExists()
    }

    @Test fun myDetailsNeedsANameAndSaysWhenItIsSaved() {
        profile("personal")
        compose.onNodeWithText(label(R.string.me_save)).performClick()
        compose.onNodeWithText(label(R.string.me_no_name)).assertExists()
        assertEquals(null, context.getSharedPreferences("pesatrack_preferences", 0).getString("profile_name", null))
        compose.onNode(hasSetTextAction() and hasText(label(R.string.me_name))).performScrollTo().performTextInput("Sample Person")
        compose.onNodeWithText(label(R.string.me_save)).performClick()
        compose.onNodeWithText(label(R.string.me_saved)).assertExists()
        assertEquals("Sample Person", context.getSharedPreferences("pesatrack_preferences", 0).getString("profile_name", null))
    }

    @Test fun lookOffersThePhonesOwnSetting() {
        var chosen: ThemeMode? = null
        compose.setContent { PesaTrackTheme { ProfileAppearancePage(PaddingValues(), {}, ThemeMode.LIGHT) { chosen = it } } }
        compose.onNodeWithText(label(R.string.look_light)).assertIsSelected()
        compose.onNodeWithText(label(R.string.look_phone)).performClick()
        assertEquals(ThemeMode.SYSTEM, chosen)
    }

    @Test fun savingACopyOpensStraightAwayAndClosingItReturnsToTheGranary() {
        profile("backup")
        compose.onNode(hasText(label(R.string.pro_save_copy)) and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty())
        compose.onAllNodesWithContentDescription("Back").onLast().performClick()
        compose.waitForIdle()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText(label(R.string.pro_granary_is)).assertExists()
    }
}
