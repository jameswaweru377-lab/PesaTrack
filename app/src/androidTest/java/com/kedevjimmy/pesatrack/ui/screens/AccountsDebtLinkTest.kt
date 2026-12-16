package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccountsDebtLinkTest {
    @get:Rule val compose = createComposeRule()

    @Test fun opensDebtsOnce() {
        var clicks = 0
        compose.setContent { AccountsDebtLink { clicks++ } }
        compose.onNodeWithText("Debts and repayments").performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test fun noDeadLinkWithoutDestination() {
        compose.setContent { AccountsDebtLink(null) }
        compose.onNodeWithText("Debts and repayments").assertDoesNotExist()
    }
}
