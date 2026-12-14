package com.kedevjimmy.pesatrack.security

import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * One rule for biometric unlock: strong (Class 3) biometrics only.
 *
 * On Android 11+ weaker biometrics such as some 2D face unlocks are refused, so
 * those phones fall back to the app PIN or phone lock. Android 10 BiometricPrompt
 * already only offers strong biometrics; Android 9 offers fingerprint only.
 */
internal object StrongBiometrics {
    @Suppress("DEPRECATION") // canAuthenticate() is the only check on Android 10.
    fun available(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardSecure != true) return false
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                context.getSystemService(BiometricManager::class.java)
                    ?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                    BiometricManager.BIOMETRIC_SUCCESS
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                context.getSystemService(BiometricManager::class.java)
                    ?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            else -> context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        }
    }

    /** Restrict a prompt to strong biometrics where Android lets us say so. */
    @RequiresApi(Build.VERSION_CODES.P)
    fun restrict(builder: BiometricPrompt.Builder): BiometricPrompt.Builder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        } else {
            builder
        }
}
