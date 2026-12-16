package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertFalse

class PaletteVisibilityTest {
    @get:Rule val compose = createComposeRule()

    private fun checkPicker(mode: ThemeMode) {
        var changed = false
        compose.setContent { ProfileAppearancePage(PaddingValues(), {}, mode) { changed = true } }
        compose.onNodeWithText("Choose a color theme").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertFalse(changed) }
    }

    @Test fun darkModeKeepsPaletteAccess() = checkPicker(ThemeMode.DARK)
    @Test fun showingThePaletteDoesNotSwitchModes() = checkPicker(ThemeMode.LIGHT)
}
