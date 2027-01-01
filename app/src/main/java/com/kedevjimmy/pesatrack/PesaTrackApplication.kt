package com.kedevjimmy.pesatrack

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.StrictMode
import androidx.core.content.ContextCompat
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.security.BackupRecoveryStatus

class PesaTrackApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // The PDF sandbox must not initialize backup recovery or open the ledger.
        if (android.os.Build.VERSION.SDK_INT >= 28 && android.os.Process.isIsolated()) return
        useKenyanTime()
        ContextCompat.registerReceiver(this, object : BroadcastReceiver() {
            // "time-zone" is Intent.EXTRA_TIMEZONE, which older phones send without the constant.
            override fun onReceive(context: Context, intent: Intent) = useKenyanTime(intent.getStringExtra("time-zone"))
        }, IntentFilter(Intent.ACTION_TIMEZONE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        com.kedevjimmy.pesatrack.documents.PdfTextReviewReader.clearAbandonedFiles(this)
        // Restore must reconcile before activities or workers read restored settings.
        BackupRecoveryStatus.retry(this)
        com.kedevjimmy.pesatrack.data.local.TaughtMessageStore(this).connect()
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

    companion object {
        /** Left alone in tests on a computer, where one test would change the zone for all the others. */
        fun useKenyanTime(changedTo: String? = null) {
            if (android.os.Build.FINGERPRINT != "robolectric") LedgerClock.useKenyanTime(changedTo)
        }
    }
}
