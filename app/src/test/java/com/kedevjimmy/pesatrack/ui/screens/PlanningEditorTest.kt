package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.*
import org.junit.Test

class PlanningEditorTest {
    @Test fun bothPromptsOpenTheEditorWithoutTogglingItClosed() {
        for (action in listOf(PlanningAction.Payday, PlanningAction.Balance)) {
            assertTrue(action.opensEditor(false))
            assertTrue(action.opensEditor(true))
        }
    }

    @Test fun onlyExplicitToggleClosesAnOpenEditor() {
        assertFalse(PlanningAction.Toggle.opensEditor(true))
        assertTrue(PlanningAction.Toggle.opensEditor(false))
    }
}
