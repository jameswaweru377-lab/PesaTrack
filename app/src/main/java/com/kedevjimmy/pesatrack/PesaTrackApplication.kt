package com.kedevjimmy.pesatrack

import android.app.Application
import android.os.StrictMode
import com.kedevjimmy.pesatrack.security.BackupRecoveryStatus

class PesaTrackApplication : Application() {
    /**
     * Every date calculation runs in Nairobi time (see LedgerClock). Android resets the
     * process zone when the phone's zone changes, so re-apply it then too. Skipped under
     * Robolectric so one test cannot change the zone for the rest of the JVM.
     */
    private fun pinLedgerClock() {
        if (android.os.Build.FINGERPRINT == "robolectric") return
        com.kedevjimmy.pesatrack.domain.rules.LedgerClock.pinProcessDefault()
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                com.kedevjimmy.pesatrack.domain.rules.LedgerClock.pinProcessDefault()
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this, receiver, android.content.IntentFilter(android.content.Intent.ACTION_TIMEZONE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onCreate() {
        super.onCreate()
        // The PDF sandbox must not initialize backup recovery or open the ledger.
        if (android.os.Build.VERSION.SDK_INT >= 28 && android.os.Process.isIsolated()) return
        pinLedgerClock()
        com.kedevjimmy.pesatrack.documents.PdfTextReviewReader.clearAbandonedFiles(this)
        // Restore must reconcile before activities or workers read restored settings.
        BackupRecoveryStatus.retry(this)
        com.kedevjimmy.pesatrack.planning.SmartNoticeLifecycle.start(this)
        // T4: report main-thread disk access in debug builds; never crash or log in release.
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .penaltyLog()
                    .build()
            )
        }
    }
}
