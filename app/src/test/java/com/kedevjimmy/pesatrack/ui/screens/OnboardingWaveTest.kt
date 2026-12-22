package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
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

    private fun fillProfile(confirmation: String) {
        fill(R.string.profile_setup_full_name, "Example Owner")
        fill(R.string.profile_setup_mpesa_phone, "0700000000")
        fill(R.string.profile_setup_pin, "246810")
        fill(R.string.profile_setup_confirm_pin, confirmation)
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

    @Test fun messagesNeedATickAndBackReturnsToTheProfile() {
        var proceeded: Boolean? = null
        var left = 0
        show { OnboardingLocalProfilePage(onBack = { left++ }) { proceeded = it } }
        fillProfile("246810")
        compose.onNode(isToggleable()).performScrollTo().assertIsOff()
        tap(R.string.profile_setup_start_scan)
        compose.onNodeWithText(label(R.string.profile_setup_error_consent)).assertExists()
        compose.runOnIdle { assertNull(proceeded) }

        compose.onNodeWithContentDescription(label(R.string.onboarding_back)).performScrollTo().performClick()
        compose.onNodeWithText("Example Owner").assertExists()
        compose.runOnIdle { assertEquals(0, left) }
        compose.onNodeWithContentDescription(label(R.string.onboarding_back)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, left) }
    }

    @Test fun differentPinsDoNotReachTheMessagesPage() {
        show { OnboardingLocalProfilePage {} }
        fillProfile("135791")
        compose.onNodeWithText(label(R.string.profile_setup_error_confirmation)).assertExists()
        compose.onAllNodesWithText(label(R.string.emerald_sms_title)).assertCountEquals(0)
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
}
