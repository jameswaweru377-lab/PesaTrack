package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SageSurfaceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun maskingRemovesAmountFromSemanticsAndKeepsBreakdownAccessible() {
        val hidden = mutableStateOf(false)
        var opens = 0
        compose.setContent {
            PesaTrackTheme {
                BrownHomeHero("KES 123.45", { opens++ }, true, hidden.value) {
                    hidden.value = !hidden.value
                }
            }
        }
        compose.onNodeWithText("KES 123.45").assertIsDisplayed()
        compose.onNodeWithContentDescription("Hide balances").performClick()
        compose.onNodeWithText("KES 123.45").assertDoesNotExist()
        compose.onNodeWithText(brownHomeBalanceSubtitle(true)).assertIsDisplayed()
        compose.onNodeWithText("See breakdown", substring = true).performClick()
        compose.runOnIdle { assertEquals(1, opens) }
        compose.onNodeWithContentDescription("Show balances").performClick()
        compose.onNodeWithText("KES 123.45").assertIsDisplayed()
    }

    @Test fun homeShortcutsHaveDistinctDestinations() {
        val visits = mutableListOf<String>()
        compose.setContent {
            PesaTrackTheme {
                BrownHomeShortcuts({ visits.add("add") }, { visits.add("budget") },
                    { visits.add("goals") }, { visits.add("reports") })
            }
        }
        listOf("Add", "Budgets", "Goals", "Reports").forEach {
            compose.onNodeWithText(it).performClick()
        }
        compose.runOnIdle { assertEquals(listOf("add", "budget", "goals", "reports"), visits) }
    }
}
