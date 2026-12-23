package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class UnlockSwirlTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val locked = mutableStateOf(false)
    private val swirl get() = compose.onNodeWithTag("unlock-swirl")

    private fun step(value: Boolean) { compose.runOnIdle { locked.value = value }; compose.waitForIdle(); compose.mainClock.advanceTimeBy(64); compose.waitForIdle() }

    @Test fun itPlaysOnlyAfterAnUnlockAndATapSkipsAheadWithoutReachingThePage() {
        var taps = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { PesaTrackTheme { Box { Button({ taps++ }) { Text("Under") }; UnlockSwirl(locked.value) } } }
        compose.mainClock.advanceTimeBy(64)
        swirl.assertDoesNotExist()
        step(true); swirl.assertDoesNotExist()
        step(false); swirl.assertExists()
        compose.onNodeWithText("Under").performClick()
        compose.mainClock.advanceTimeBy(64)
        assertEquals("The page is still hidden, so the tap is not for it", 0, taps)
        compose.mainClock.advanceTimeBy(UNLOCK_SWIRL_MS - UNLOCK_LIFT_MS + 200L)
        swirl.assertDoesNotExist()
        compose.onNodeWithText("Under").performClick()
        compose.mainClock.advanceTimeBy(64)
        assertEquals(1, taps)
        step(true); step(false); swirl.assertExists()
        // Locking again hides it at once.
        step(true); swirl.assertDoesNotExist()
        step(false); swirl.assertExists()
        compose.mainClock.advanceTimeBy(UNLOCK_LIFT_MS - 200L)
        swirl.assertExists()
        compose.mainClock.advanceTimeBy(UNLOCK_SWIRL_MS - UNLOCK_LIFT_MS + 400L)
        swirl.assertDoesNotExist()
    }
}
