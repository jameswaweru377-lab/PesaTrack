package com.kedevjimmy.pesatrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kedevjimmy.pesatrack.ui.screens.HomeMonth
import com.kedevjimmy.pesatrack.ui.screens.HomeDay
import com.kedevjimmy.pesatrack.ui.screens.HomeWeek
import com.kedevjimmy.pesatrack.ui.screens.HomeWeekCard
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhaseTwoMoneyPrivacyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun hiddenMoneyDoesNotPublishAmountsOrCategoryLabelsToSemantics() {
        compose.setContent {
            PesaTrackTheme {
                Column {
                    HomeWeekCard(listOf(HomeDay(0L, 460_000L, 0L, emptyList(), true)), HomeWeek(HomeMonth(460_000L,
                        listOf("Synthetic private category" to 230_000L), 0L, 0L, 0L, 230_000L), null, emptyList()), hidden = true) {}
                }
            }
        }
        compose.onNodeWithText("Amounts are hidden.").assertIsDisplayed()
        compose.onNodeWithText("KES 4,600", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("2,300", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Synthetic private category", useUnmergedTree = true).assertDoesNotExist()
    }
}
