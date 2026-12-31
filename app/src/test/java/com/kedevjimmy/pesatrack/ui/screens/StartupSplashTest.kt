package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class StartupSplashTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var done = 0

    private fun open() {
        compose.mainClock.autoAdvance = false
        compose.setContent { PesaTrackTheme { StartupSplashScreen { done++ } } }
    }

    @Test fun theOpeningEndsOnceAndNotEarly() {
        open()
        compose.mainClock.advanceTimeBy(OPENING_MS - 300L)
        compose.onNodeWithContentDescription("PesaTrack").assertExists()
        assertEquals(0, done)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1, done)
    }

    @Test fun aTapEndsItAtOnceAndOnlyOnce() {
        open()
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithContentDescription("PesaTrack").performClick()
        compose.mainClock.advanceTimeBy(200)
        assertEquals(1, done)
        compose.mainClock.advanceTimeBy(OPENING_MS.toLong())
        assertEquals(1, done)
    }
}
