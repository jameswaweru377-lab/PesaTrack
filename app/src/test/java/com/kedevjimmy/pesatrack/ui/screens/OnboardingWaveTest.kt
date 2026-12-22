package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import com.kedevjimmy.pesatrack.R
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory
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

    private fun accounts(sources: List<DetectedSetupSource>, selected: Set<String>) = show {
        ReviewDiscoveryPage(sources, selected, null, null, applying = false,
            onToggleAccount = { _, _ -> }, onSelectInstitution = { _, _ -> }, onContinue = {})
    }
    private val bank = FinancialInstitutionDirectory.search("Equity").first().let {
        DetectedSetupSource(it.reference.displayName, "Bank", 48, it.reference)
    }

    @Test fun aBankThatWroteIsNeverChosenForThePerson() {
        accounts(listOf(bank), emptySet())
        compose.onNodeWithText(label(R.string.onboarding_accounts_found)).assertExists()
        compose.onNodeWithTag("detected-account-${bank.reference.entityKey}").assertIsOff()
        compose.onNodeWithText("Confirm my accounts").assertIsNotEnabled()
    }

    @Test fun aChosenBankCanBeConfirmed() {
        accounts(listOf(bank), setOf(bank.reference.entityKey))
        compose.onNodeWithText("Confirm my accounts").assertIsEnabled()
    }

    @Test fun withoutMessagesThePageDoesNotClaimItFoundAny() {
        accounts(emptyList(), emptySet())
        compose.onNodeWithText(label(R.string.onboarding_accounts_choose)).assertExists()
        compose.onAllNodesWithText(label(R.string.onboarding_accounts_found)).assertCountEquals(0)
    }

    private val mpesa = FinancialInstitutionDirectory.options.first { it.reference.providerKey == "SAFARICOM_MPESA" }.reference

    @Test fun theNumberIsAskedOnlyWhenMpesaIsChosen() {
        accounts(listOf(bank), setOf(bank.reference.entityKey))
        compose.onAllNodesWithText(label(R.string.profile_setup_mpesa_phone)).assertCountEquals(0)
    }

    @Test fun mpesaCanBeConfirmedWithoutANumber() {
        accounts(emptyList(), setOf(mpesa.entityKey))
        compose.onNode(hasText(label(R.string.profile_setup_mpesa_phone)) and hasSetTextAction()).assertExists()
        compose.onNodeWithText("Confirm my accounts").assertIsEnabled()
    }
}
