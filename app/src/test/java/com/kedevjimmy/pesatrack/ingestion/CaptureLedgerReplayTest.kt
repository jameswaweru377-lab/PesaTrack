package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import com.kedevjimmy.pesatrack.data.local.FingerprintConflictStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ParsedMpesaTransaction
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class CaptureLedgerReplayTest {
    @Test fun delayedReceiptsConflictsAndReversalsSurviveRepeatedImports() {
        val app = RuntimeEnvironment.getApplication()
        PesaTrackDatabase.resetForTests()
        app.deleteDatabase("pesatrack.db")
        try {
            val store = TransactionStore.get(app)
            val at = 1_800_000_000_000L
            val sms = HistoricalSmsImporter.SOURCE_HISTORICAL_SMS
            val alert = MpesaNotificationListenerService.SOURCE_MPESA_NOTIFICATION
            fun post(code: String?, amount: Long, time: Long, source: String, reverse: String? = null) =
                store.insertIfNew(
                    parsed = ParsedMpesaTransaction(
                        transactionCode = code, amountMinor = amount,
                        type = if (reverse == null) MpesaTransactionType.SENT_MONEY else MpesaTransactionType.REVERSAL,
                        counterparty = "Synthetic shop", feeMinor = 0L, balanceMinor = null,
                        occurredAtText = null, rawMessage = "invented receipt", reversalOfCode = reverse
                    ),
                    sourcePackage = null, sourceKind = source, receivedAtEpochMs = time,
                    directionOverride = if (reverse == null) MoneyDirection.EXPENSE else MoneyDirection.NEUTRAL,
                    reviewStateOverride = ReviewState.AUTO_CLASSIFIED, rebuildPayCycles = false,
                    runRelationshipReconciliation = false, runMirrorCorrelation = false
                )
            fun read() = store.activitySnapshotBetween(at, at + 100_000_000L, performMaintenance = false)

            assertTrue(post("SAMPLE0001", 500L, at, alert))
            repeat(2) {
                assertFalse(post("SAMPLE0001", 500L, at + 86_400_000L, sms))
                assertFalse(post("SAMPLE0001", 800L, at + 1000L, sms))
            }
            val conflict = FingerprintConflictStore.listPending(PesaTrackDatabase.get(app).readableDatabase).single()
            assertEquals(800L, conflict.amountMinor)
            assertEquals(500L, read().summary.spentMinor)
            assertTrue(post("SAMPLE0002", 500L, at + 2000L, sms))
            assertTrue(post("SAMPLE0003", 200L, at + 3000L, sms, "SAMPLE0001"))
            // 200 of the first 500 came back.
            assertEquals(800L, read().summary.spentMinor)
            assertTrue(post("SAMPLE0004", 500L, at + 4000L, sms, "SAMPLE0001"))
            assertFalse(post("SAMPLE0004", 500L, at + 4000L, sms, "SAMPLE0001"))
            assertEquals(500L, read().summary.spentMinor)

            // Distinct observed times in one minute. Exact replays stay idempotent.
            for (offset in listOf(10_000L, 15_000L)) {
                assertTrue(post(null, 300L, at + offset, sms))
                assertFalse(post(null, 300L, at + offset, sms))
            }
            assertEquals(2, read().transactions.count { it.transactionCode == null })
            assertEquals(6, read().transactions.size)
        } finally {
            PesaTrackDatabase.resetForTests()
            app.deleteDatabase("pesatrack.db")
        }
    }
}
