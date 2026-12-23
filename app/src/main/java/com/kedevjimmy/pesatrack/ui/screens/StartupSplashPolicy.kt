package com.kedevjimmy.pesatrack.ui.screens

/** How long the opening plays. Someone who opens the app every day waits less than someone seeing it for the first time. */
internal object StartupSplashPolicy {
    fun durationMs(setupComplete: Boolean): Int = if (setupComplete) 1_300 else 2_000
}
