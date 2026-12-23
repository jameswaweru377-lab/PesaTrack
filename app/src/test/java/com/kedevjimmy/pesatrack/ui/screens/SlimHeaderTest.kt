package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SlimHeaderTest {
    @Test fun theBarTakesOverOnlyAsTheAmountLeaves() {
        assertEquals("Still on screen", 0f, slimShare(80f, 40f), 0f)
        assertEquals(0f, slimShare(40f, 40f), 0f)
        assertEquals("Half gone", 0.5f, slimShare(20f, 40f), 0f)
        assertEquals("Just gone", 1f, slimShare(0f, 40f), 0f)
        assertEquals("Long gone", 1f, slimShare(-500f, 40f), 0f)
    }
}
