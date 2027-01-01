package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class AppLockFingerprintTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var prompts = 0

    private fun open(setUp: Boolean) {
        compose.setContent { PesaTrackTheme {
            AppLockScreen(setUp, 4, { false }, { 0L }, { prompts++ }, false, {})
        } }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    @Test fun fingerprintThatIsSetUpOpensByItselfOnce() { open(true); assertEquals(1, prompts) }

    @Test fun nothingOpensWithoutFingerprint() { open(false); assertEquals(0, prompts) }
}
