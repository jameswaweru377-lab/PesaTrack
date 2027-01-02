package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.FingerprintConflictStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Issue #757. Invented M-Pesa and bank messages only, isolated local ledger.
 * A real movement must never be silently lost, and one movement must never count twice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class DuplicateDetectionRegressionTest {
    private lateinit var context: Context
    private val t0 = 1_797_000_000_000L

    private val send = "QDA1234567 Confirmed. Ksh500.00 sent to SAMPLE SHOP 0712000002 on 10/12/26 at 2:15 PM. " +
        "New M-PESA balance is Ksh9,500.00. Transaction cost, Ksh7.00."
    private val secondSendSameMinute = "QDA1234568 Confirmed. Ksh500.00 sent to SAMPLE SHOP 0712000002 on 10/12/26 at 2:15 PM. " +
        "New M-PESA balance is Ksh8,993.00. Transaction cost, Ksh7.00."
    private val differentEventReusingCode = "QDA1234567 Confirmed. Ksh 2,500.00 transferred to M-Shwari account on 10/12/26 at 2:20 PM. " +
        "M-Shwari balance is Ksh 3,043.00. New M-PESA balance is Ksh 6,493.00."
    // Same shape as BankReceiptOwnershipReplayRegressionTest, minus reference and balance.
    private val bankCreditWithoutReference =
        "Your account has been credited with KES 500.00 from XYZ COMPANY on 26/09/2026."

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetLedger()
    }

    @After fun cleanup() = resetLedger()

    /** Each test gets a fresh Application, so cached stores must not keep the previous database. */
    private fun resetLedger() {
        PesaTrackDatabase.resetForTests()
        for (name in listOf(
            "data.local.TransactionStore", "data.local.AccountStore", "data.local.FinancialUnderstandingStore",
            "data.local.PayCycleStore", "data.local.PaydaySnapshotStore", "data.local.RuleStore",
            "data.local.CategoryStore", "data.local.DebtStore", "data.local.BudgetStore",
            "data.local.RecurringPatternStore", "data.local.RelationshipReviewStore",
            "data.local.PersonalLearningStore", "data.local.IdentityGraphStore",
            "data.local.TransactionAnnotationStore", "data.local.InvestmentStore",
            "data.local.CycleProtectionStore", "data.local.SavingGoalMetadataStore",
            "ingestion.FinancialMessageIngestionCoordinator", "ingestion.MessageLabStore",
            "ingestion.FinancialIngestionDiagnosticsStore"
        )) {
            runCatching {
                Class.forName("com.kedevjimmy.pesatrack.$name").getDeclaredField("instance")
                    .apply { isAccessible = true }.set(null, null)
            }
        }
        context.deleteDatabase("pesatrack.db")
    }

    private fun ingest(sender: String, body: String, sourceKind: String, at: Long) =
        FinancialMessageIngestionCoordinator.get(context).ingest(
            title = sender, body = body, sourcePackage = null, sourceKind = sourceKind,
            receivedAtEpochMs = at, rebuildPayCycles = false
        )

    private fun rows() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE)

    private fun pendingConflicts() = FingerprintConflictStore.listPending(
        PesaTrackDatabase.get(context).readableDatabase
    )

    @Test fun theSameSmsSeenAsSmsAndAsANotificationCountsOnce() {
        ingest("MPESA", send, HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, t0)
        ingest("M-PESA", send, MpesaNotificationListenerService.SOURCE_MPESA_NOTIFICATION, t0 + 30_000L)
        assertEquals(1, rows().size)
    }

    @Test fun replayingTheSameSmsCountsOnce() {
        repeat(3) { ingest("MPESA", send, HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, t0) }
        assertEquals(1, rows().size)
    }

    @Test fun twoRealPaymentsWithTheSameAmountInTheSameMinuteAreBothKept() {
        ingest("MPESA", send, HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, t0)
        ingest("MPESA", secondSendSameMinute, HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, t0 + 5_000L)
        val stored = rows()
        assertEquals(2, stored.size)
        assertEquals(setOf("QDA1234567", "QDA1234568"), stored.mapNotNull { it.transactionCode }.toSet())
    }

    @Test fun aDifferentMovementReusingAKnownCodeIsKeptForReviewNotSilentlyDropped() {
        ingest("MPESA", send, HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, t0)
        ingest("MPESA", differentEventReusingCode, HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, t0 + 300_000L)
        val stored = rows()
        val kept = stored.size == 2 || pendingConflicts().isNotEmpty()
        assertTrue(
            "Second movement with code QDA1234567 vanished: rows=${stored.size}, conflicts=${pendingConflicts().size}",
            kept
        )
        assertEquals(50_000L, stored.first { it.transactionCode == "QDA1234567" }.amountMinor)
    }

    @Test fun identicalBankCreditsWithoutReferenceAreNotSilentlyCollapsed() {
        val first = ingest("My Bank", bankCreditWithoutReference, HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, t0)
        assertEquals("fixture must be ledgered for this test to mean anything", 1, first.insertedTransactions)
        val second = ingest("My Bank", bankCreditWithoutReference, HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, t0 + 60_000L)
        val visible = rows().size == 2 || second.pendingReviewEvents > 0 || pendingConflicts().isNotEmpty()
        assertTrue(
            "Two identical reference-less credits a minute apart: rows=${rows().size}, " +
                "secondPending=${second.pendingReviewEvents}, conflicts=${pendingConflicts().size}",
            visible
        )
    }
}
