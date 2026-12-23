package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import com.kedevjimmy.pesatrack.R
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory
import com.kedevjimmy.pesatrack.ingestion.HistoricalImportProgress
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Invented people and accounts only. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w360dp-h800dp-mdpi")
class OnboardingWaveTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(page: @Composable () -> Unit) = compose.setContent { PesaTrackTheme { page() } }
    private fun label(id: Int) = RuntimeEnvironment.getApplication().getString(id)
    private fun tap(id: Int) = compose.onNodeWithText(label(id)).performScrollTo().performClick()
    private fun fill(id: Int, value: String) =
        compose.onNode(hasText(label(id)) and hasSetTextAction()).performScrollTo().performTextInput(value)

    private fun type(pin: String) = pin.forEach { digit ->
        compose.onNodeWithText(digit.toString()).performScrollTo().performClick()
    }
    private fun back() =
        compose.onNodeWithContentDescription(label(R.string.onboarding_back)).performScrollTo().performClick()

    private fun reachPin() {
        fill(R.string.profile_setup_full_name, "Example Owner")
        tap(R.string.emerald_profile_next)
    }
    private fun choosePin(repeated: String) {
        type("246810")
        tap(R.string.profile_setup_pin_next)
        type(repeated)
        tap(R.string.emerald_profile_next)
    }

    @Test fun getStartedIsStillReachableAtTheLargestText() {
        var started = 0
        show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                PesaTrackWelcomePage { started++ }
            }
        }
        tap(R.string.welcome_safe_spend_get_started)
        compose.runOnIdle { assertEquals(1, started) }
    }

    @Test fun everyConversationIsReadOutAndLeadsOn() {
        val questions = listOf(R.string.welcome_talk_where, R.string.welcome_talk_yesterday, R.string.welcome_talk_salary,
            R.string.welcome_talk_nothing, R.string.welcome_talk_together)
        assertEquals(questions.size, moneyTalkCount)
        val talk = mutableIntStateOf(0)
        var started = 0
        show { PesaTrackWelcomePage(talk.intValue) { started++ } }
        questions.forEachIndexed { index, question ->
            compose.runOnIdle { talk.intValue = index }
            compose.onNodeWithContentDescription(label(question).replace('\n', ' '), substring = true).assertExists()
            tap(R.string.welcome_safe_spend_get_started)
        }
        compose.runOnIdle { assertEquals(questions.size, started) }
    }

    @Test fun theConversationStaysTheSameWhenThePhoneIsTurned() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { PesaTrackTheme { PesaTrackWelcomePage {} } }
        fun heard() = compose.onNodeWithContentDescription("PesaTrack answers", substring = true)
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        val before = heard()
        restoration.emulateSavedInstanceStateRestore()
        assertEquals(before, heard())
    }

    @Test fun oneNameIsNotEnough() {
        show { OnboardingLocalProfilePage {} }
        fill(R.string.profile_setup_full_name, "Example")
        tap(R.string.emerald_profile_next)
        compose.onNodeWithText(label(R.string.profile_setup_error_name)).assertExists()
        compose.onAllNodesWithText(label(R.string.profile_setup_pin)).assertCountEquals(0)
    }

    @Test fun aShortPinCannotContinue() {
        show { OnboardingLocalProfilePage {} }
        reachPin()
        type("24681")
        tap(R.string.profile_setup_pin_next)
        compose.onNodeWithText(label(R.string.profile_setup_error_pin)).assertExists()
        compose.onAllNodesWithText(label(R.string.profile_setup_confirm_pin)).assertCountEquals(0)
    }

    @Test fun differentPinsDoNotReachTheMessagesPage() {
        show { OnboardingLocalProfilePage {} }
        reachPin()
        choosePin("135791")
        compose.onNodeWithText(label(R.string.profile_setup_error_confirmation)).assertExists()
        compose.onNodeWithContentDescription(lockPinProgressDescription(0)).assertExists()
        compose.onAllNodesWithText(label(R.string.emerald_sms_title)).assertCountEquals(0)
    }

    @Test fun nothingIsAgreedUntilThePersonAgrees() {
        val app = RuntimeEnvironment.getApplication()
        var proceeded: Boolean? = null
        show { OnboardingLocalProfilePage { proceeded = it } }
        reachPin()
        choosePin("246810")
        compose.onNodeWithText(label(R.string.emerald_sms_title)).assertExists()
        compose.runOnIdle {
            assertNull(proceeded)
            assertFalse(SmsAccessConsentStore.hasConsent(app))
        }
        tap(R.string.profile_setup_start_scan)
        compose.runOnIdle {
            assertEquals(true, proceeded)
            assertTrue(SmsAccessConsentStore.hasConsent(app))
            assertTrue(AppLockManager(app).verifyPin("246810"))
        }
    }

    @Test fun notNowKeepsMessagesUnread() {
        var proceeded: Boolean? = null
        show { OnboardingLocalProfilePage { proceeded = it } }
        reachPin()
        choosePin("246810")
        tap(R.string.profile_setup_continue_without_sms)
        compose.runOnIdle {
            assertEquals(false, proceeded)
            assertFalse(SmsAccessConsentStore.hasConsent(RuntimeEnvironment.getApplication()))
        }
    }

    @Test fun backGoesOnePageAndStartsThePinAgain() {
        var left = 0
        show { OnboardingLocalProfilePage(onBack = { left++ }) {} }
        reachPin()
        choosePin("246810")
        back()
        compose.onNodeWithText(label(R.string.profile_setup_pin)).assertExists()
        compose.onNodeWithContentDescription(lockPinProgressDescription(0)).assertExists()
        back()
        compose.onNodeWithText("Example Owner").assertExists()
        compose.runOnIdle { assertEquals(0, left) }
        back()
        compose.runOnIdle { assertEquals(1, left) }
    }

    @Test fun fingerprintIsOfferedOnlyWhenThePhoneHasIt() {
        var chosen: Boolean? = null
        show {
            OnboardingPinPage(R.string.profile_setup_pin, R.string.profile_setup_pin_hint, "", {}, null,
                R.string.profile_setup_pin_next, onBack = {}, fingerprint = true, onFingerprint = { chosen = it }) {}
        }
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(false, chosen) }
    }

    private fun accounts(sources: List<DetectedSetupSource>, selected: Set<String>, phone: String = "") = show {
        ReviewDiscoveryPage(sources, selected,
            onToggleAccount = { _, _ -> }, onSelectInstitution = { _, _ -> }, onContinue = {}, mpesaPhone = phone)
    }
    private fun counted(id: Int, count: Int) = RuntimeEnvironment.getApplication().resources.getQuantityString(id, count, count)
    private val bank = FinancialInstitutionDirectory.search("Equity").first().let {
        DetectedSetupSource(it.reference.displayName, "Bank", 48, it.reference)
    }

    @Test fun aBankThatWroteIsNeverChosenForThePerson() {
        accounts(listOf(bank), emptySet())
        compose.onNodeWithText(label(R.string.onboarding_accounts_found)).assertExists()
        compose.onNodeWithTag("detected-account-${bank.reference.entityKey}").assertIsOff()
        compose.onNodeWithText(label(R.string.onboarding_accounts_none)).assertIsNotEnabled()
    }

    @Test fun aChosenBankCanBeConfirmed() {
        accounts(listOf(bank), setOf(bank.reference.entityKey))
        compose.onNodeWithText(counted(R.plurals.onboarding_accounts_continue, 1)).assertIsEnabled()
    }

    @Test fun withoutMessagesThePageDoesNotClaimItFoundAny() {
        accounts(emptyList(), emptySet())
        compose.onNodeWithText(label(R.string.onboarding_accounts_choose)).assertExists()
        compose.onAllNodesWithText(label(R.string.onboarding_accounts_found)).assertCountEquals(0)
    }

    private val mpesa = FinancialInstitutionDirectory.options.first { it.reference.providerKey == "SAFARICOM_MPESA" }.reference

    @Test fun theNumberIsAskedOnlyWhenMpesaIsChosen() {
        accounts(listOf(bank), setOf(bank.reference.entityKey))
        compose.onAllNodesWithText(label(R.string.onboarding_accounts_no_number)).assertCountEquals(0)
        compose.onAllNodesWithText(label(R.string.profile_setup_mpesa_phone)).assertCountEquals(0)
    }

    @Test fun mpesaCanBeConfirmedWithoutANumber() {
        accounts(emptyList(), setOf(mpesa.entityKey))
        compose.onNodeWithText(counted(R.plurals.onboarding_accounts_continue, 1)).assertIsEnabled()
        tap(R.string.onboarding_accounts_add_number)
        compose.onNode(hasText(label(R.string.profile_setup_mpesa_phone)) and hasSetTextAction()).assertExists()
    }

    @Test fun aNumberFromMessagesIsShownAndCanBeChanged() {
        accounts(emptyList(), setOf(mpesa.entityKey), "+254712345678")
        compose.onNodeWithText("+254712345678").assertExists()
        tap(R.string.onboarding_accounts_change_number)
        compose.onNode(hasText("+254712345678") and hasSetTextAction()).assertExists()
    }

    @Test fun anUnreadableNumberOpensForCorrection() {
        accounts(emptyList(), setOf(mpesa.entityKey), "0712")
        compose.onNode(hasText("0712") and hasSetTextAction()).assertExists()
    }

    @Test fun onePaymentIsNotCalledPayments() {
        accounts(listOf(DetectedSetupSource(bank.name, "Bank", 1, bank.reference)), emptySet())
        compose.onNodeWithText("1 payment").assertExists()
    }

    @Test fun aBankFoundBySearchStaysInSightOnceTicked() {
        val selected = mutableStateOf(emptySet<String>())
        show {
            ReviewDiscoveryPage(listOf(DetectedSetupSource("M-Pesa", "Wallet", 5, mpesa)), selected.value,
                onToggleAccount = { _, _ -> }, onSelectInstitution = { reference, on ->
                    selected.value = if (on) selected.value + reference.entityKey else selected.value - reference.entityKey
                }, onContinue = {})
        }
        compose.onAllNodesWithTag("onboarding-institution-search").assertCountEquals(0)
        tap(R.string.onboarding_accounts_add)
        val row = "detected-account-${bank.reference.entityKey}"
        compose.onNodeWithTag("onboarding-institution-search").performScrollTo().performTextInput("Equity")
        compose.onNodeWithTag(row).performScrollTo().performClick()
        compose.onNodeWithTag("onboarding-institution-search").performScrollTo().performTextClearance()
        compose.onNodeWithTag(row).assertIsOn()
    }

    private fun progress(scanned: Int, total: Int) = HistoricalImportProgress(scanned, total, 0, 0, 0, 0)

    @Test fun workingShowsProgressAndNeverAProblem() {
        show { OnboardingSortingPage(progress(212, 1_339), savedAccounts = 3) }
        compose.onNodeWithText("212").assertExists()
        compose.onNodeWithText("of 1,339 messages").assertExists()
        compose.onNodeWithText(counted(R.plurals.onboarding_sorting_saved, 3)).assertExists()
        compose.onAllNodesWithText(label(R.string.onboarding_stopped_title)).assertCountEquals(0)
        compose.onAllNodesWithText(label(R.string.onboarding_stopped_retry)).assertCountEquals(0)
    }

    @Test fun accountsAreNotCalledSavedBeforeTheyAre() {
        show { OnboardingSortingPage(null, savedAccounts = null) }
        compose.onAllNodesWithText(counted(R.plurals.onboarding_sorting_saved, 3)).assertCountEquals(0)
        compose.onAllNodesWithText("of", substring = true).assertCountEquals(0)
    }

    @Test fun aRealStopOffersBothWaysOnWithoutAKnownCount() {
        var retried = 0
        var opened = 0
        show { OnboardingStoppedPage(null, onRetry = { retried++ }, onOpenAnyway = { opened++ }) }
        tap(R.string.onboarding_stopped_retry)
        tap(R.string.onboarding_stopped_open)
        compose.runOnIdle { assertEquals(1 to 1, retried to opened) }
    }
}
