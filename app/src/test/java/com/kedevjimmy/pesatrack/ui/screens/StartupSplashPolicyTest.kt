package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class StartupSplashPolicyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun everydayOpeningIsShorterThanTheFirstOne() {
        assertTrue(StartupSplashPolicy.durationMs(true) <= 1_300)
        assertTrue(StartupSplashPolicy.durationMs(true) < StartupSplashPolicy.durationMs(false))
    }

    @Test fun theOpeningEndsOnceAndNotEarly() {
        var done = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { PesaTrackTheme { StartupSplashScreen(returningUser = true) { done++ } } }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("PesaTrack").assertExists()
        assertEquals(0, done)
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(1, done)
    }
}
