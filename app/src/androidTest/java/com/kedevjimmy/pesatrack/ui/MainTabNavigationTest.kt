package com.kedevjimmy.pesatrack.ui

import android.content.Context
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import com.kedevjimmy.pesatrack.R
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainTabNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tabSelectionReturnsToExpectedRoots() {
        compose.setContent {
            PesaTrackTheme {
                PesaTrackApp(
                    themeMode = ThemeMode.SYSTEM,
                    onThemeModeChange = {},
                    setupComplete = true,
                    onSetupComplete = {}
                )
            }
        }

        val tabs = listOf(R.string.nav_home, R.string.nav_activity, R.string.nav_plan, R.string.nav_accounts)
        assertRoot(R.string.nav_home)
        compose.onAllNodes(tabRole).assertCountEquals(tabs.size)
        compose.onNode(tabRole and named(R.string.nav_profile)).assertDoesNotExist()

        for (destination in tabs.drop(1) + listOf(R.string.nav_home, R.string.nav_activity, R.string.nav_home)) {
            compose.onNode(tabRole and named(destination) and hasClickAction()).performClick()
            assertRoot(destination)
        }

        compose.onNodeWithContentDescription(label(R.string.nav_add)).performClick()
        compose.onNodeWithText(label(R.string.emerald_quick_log_title)).assertIsDisplayed()
    }

    @Test
    fun headerProfileOpensLocalProfile() {
        compose.setContent {
            PesaTrackTheme {
                PesaTrackApp(
                    themeMode = ThemeMode.SYSTEM,
                    onThemeModeChange = {},
                    setupComplete = true,
                    onSetupComplete = {}
                )
            }
        }
        assertSelected(R.string.nav_home)
        compose.onNode(hasContentDescription(label(R.string.nav_profile)) and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Change profile photo", useUnmergedTree = true).assertExists()
    }

    private val tabRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun label(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

    private fun named(id: Int) = hasText(label(id)) or hasContentDescription(label(id))

    private fun assertRoot(id: Int) {
        assertSelected(id)
        val marker = when (id) {
            R.string.nav_home -> hasContentDescription("Notifications", substring = true)
            R.string.nav_activity -> hasContentDescription("Search transactions")
            else -> return
        }
        compose.waitUntil(15_000L) { compose.onAllNodes(marker).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(marker).assertIsDisplayed()
    }

    private fun assertSelected(id: Int) {
        val selected = tabRole and named(id) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        compose.waitUntil(15_000L) { compose.onAllNodes(selected).fetchSemanticsNodes().size == 1 }
        compose.onNode(selected).assertIsDisplayed()
    }
}
