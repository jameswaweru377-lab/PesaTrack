package com.kedevjimmy.pesatrack.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.screens.OnboardingLocalProfilePage
import com.kedevjimmy.pesatrack.ui.screens.PesaTrackWelcomePage
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PesaTrackWelcomePageTest {
    @get:Rule val compose = createComposeRule()

    @Test fun userCanStartWithoutTriggeringImportOrConsentUntilNextStep() {
        var events = 0
        compose.setContent {
            PesaTrackTheme(darkTheme = true) {
                PesaTrackWelcomePage(onGetStarted = { events++ })
            }
        }
        compose.onNodeWithText(label(R.string.welcome_safe_spend_title)).assertExists()
        compose.onNodeWithText("Welcome to Home").assertDoesNotExist()
        compose.onNodeWithText(label(R.string.welcome_safe_spend_description)).assertExists()
        compose.onNodeWithText(label(R.string.welcome_safe_spend_get_started)).performClick()
        compose.runOnIdle { assertEquals(1, events) }
    }

    @Test fun splashHasNoSkipThatBypassesRequiredLocalPin() {
        compose.setContent {
            PesaTrackTheme(darkTheme = false) {
                PesaTrackWelcomePage(onGetStarted = {})
            }
        }
        compose.onNodeWithText("Set up later").assertDoesNotExist()
        compose.onNodeWithText(label(R.string.welcome_safe_spend_get_started)).assertIsDisplayed()
    }

    @Test fun manualSetupDoesNotAdvanceWithMissingPin() {
        var proceeded = false
        compose.setContent { PesaTrackTheme { OnboardingLocalProfilePage { proceeded = true } } }
        compose.onNode(hasText(label(R.string.profile_setup_full_name)) and hasSetTextAction())
            .performScrollTo().performTextInput("Synthetic Owner")
        compose.onNode(hasText(label(R.string.profile_setup_mpesa_phone)) and hasSetTextAction())
            .performScrollTo().performTextInput("0700000000")
        compose.onNodeWithText(label(R.string.emerald_profile_next))
            .performScrollTo().performClick()
        compose.onNodeWithText(label(R.string.profile_setup_error_pin)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(label(R.string.profile_setup_continue_without_sms)).assertDoesNotExist()
        compose.runOnIdle { assertEquals(false, proceeded) }
    }

    @Test fun optionalQuickSetupOnlyOpensExistingChoicesOrHome() {
        var chosen = ""
        compose.setContent {
            PesaTrackTheme {
                com.kedevjimmy.pesatrack.ui.screens.PhaseFourQuickSetup(
                    salary = { chosen = "salary" }, payCycle = { chosen = "cycle" },
                    budget = { chosen = "budget" }, done = { chosen = "home" }
                )
            }
        }
        compose.onNodeWithText(label(R.string.phase4_salary)).performClick()
        compose.runOnIdle { assertEquals("salary", chosen) }
        compose.onNodeWithText(label(R.string.phase4_pay_cycle)).performClick()
        compose.runOnIdle { assertEquals("cycle", chosen) }
        compose.onNodeWithText(label(R.string.phase4_budget)).performClick()
        compose.runOnIdle { assertEquals("budget", chosen) }
        compose.onNodeWithText(label(R.string.phase4_go_home)).performClick()
        compose.runOnIdle { assertEquals("home", chosen) }
    }

    private fun label(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)
}
