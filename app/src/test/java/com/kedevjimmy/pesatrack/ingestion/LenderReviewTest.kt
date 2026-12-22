package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMessageInterpreter
import com.kedevjimmy.pesatrack.domain.interpretation.DebtDrawdownEventFact
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Synthetic bank SMS and an isolated local ledger; no instrumentation or real messages. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class LenderReviewTest {
    private lateinit var context: Context

    private val at = 1_794_000_000_000L

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    @After fun cleanup() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun ingest(body: String) = FinancialMessageIngestionCoordinator.get(context).ingest(
        title = "MPESA", body = body, sourcePackage = null,
        sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE,
        receivedAtEpochMs = at, rebuildPayCycles = false
    )

    private fun checkReview(code: String, message: String, amount: Long, fee: Long) {
        val first = ingest(message)
        assertEquals(1, first.pendingReviewEvents)
        assertEquals(0, first.insertedFinancialEvents)
        val row = requireNotNull(TransactionStore.get(context).findByTransactionCode(code))
        assertEquals("NEEDS_REVIEW", row.reviewState)
        assertEquals(amount, row.amountMinor)
        assertEquals(fee, row.feeMinor)
        assertEquals(0, ingest(message).insertedTransactions)
        assertEquals(row.id, TransactionStore.get(context).findByTransactionCode(code)?.id)
        PesaTrackDatabase.get(context).readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM debt_events", null
        ).use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
    }

    @Test fun unnamedRepaymentDoesNotSettleNamedDebt() {
        checkReview("TST45REP01", "TST45REP01 Confirmed. Loan of Ksh360.00 repaid from M-PESA " +
            "on 2/10/26 at 7:33 AM. Loan balance is Ksh0.00. Transaction cost Kshs 2.00", 36_000L, 200L)
    }

    @Test fun overpaidLoanIsSavedOnceAsDebtAndNeverAsSpending() {
        val body = "TST45LRP01 Confirmed. Loan of Ksh1,500.00 repaid from your M-PESA account on 3/12/26. " +
            "M-PESA balance is Ksh820.00. Your loan is repaid in full, and the overpayment has been moved to your " +
            "Savings Account. New M-Shwari balance is Ksh45.00. Transaction cost Ksh0.00"
        assertEquals(1, ingest(body).insertedFinancialEvents)
        assertEquals(0, ingest(body).insertedFinancialEvents)
        assertNull(TransactionStore.get(context).findByTransactionCode("TST45LRP01"))
        PesaTrackDatabase.get(context).readableDatabase.rawQuery(
            "SELECT COUNT(*), SUM(amount_minor), MAX(outstanding_after_minor) FROM debt_events", null
        ).use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0)); assertEquals(150_000L, it.getLong(1)); assertEquals(0L, it.getLong(2))
        }
        assertEquals(0L, DebtStore.get(context).accounts().single { it.providerKey == "NCBA_MSHWARI_LOAN" }.outstandingMinor)
    }

    @Test fun branchPaymentKeepsTheFeeAndWaitsForPurpose() {
        checkReview("TST45OUT01", "TST45OUT01 Confirmed. Ksh 650.00 sent to BRANCH MICROFINANCE BANK LIMITED " +
            "0712000000 on 28/9/26 at 7:10 PM. New M-PESA balance is Ksh 950.00. Transaction cost, Ksh 7.00.",
            65_000L, 700L)
    }

    @Test fun branchReceiptAloneIsNeitherSalaryNorAnotherLoan() {
        checkReview("TST45INC01", "TST45INC01 Confirmed. You have received Ksh 890.00 from BRANCH BANK LIMITED " +
            "3000000 on 28/9/26 at 7:30 PM. New M-PESA balance is Ksh 990.00.", 89_000L, 0L)
    }

    @Test fun replayKeepsConfirmedSavingsChoice() {
        val body = "TST45SAV01 Confirmed. Ksh 635.00 sent to BRANCH MICROFINANCE BANK LIMITED " +
            "0712000000 on 28/9/26 at 7:10 PM. New M-PESA balance is Ksh 950.00. Transaction cost, Ksh 7.00."
        val store = TransactionStore.get(context)
        assertEquals(1, ingest(body).pendingReviewEvents)
        val first = requireNotNull(store.findByTransactionCode("TST45SAV01"))
        store.classifyManually(first.id, TransactionCategory.SAVINGS, MoneyDirection.TRANSFER)
        assertEquals(0, ingest(body).insertedTransactions)
        val saved = requireNotNull(store.findByTransactionCode("TST45SAV01"))
        assertEquals("USER_CLASSIFIED", saved.reviewState)
        assertEquals("SAVINGS", saved.category)
        assertEquals("TRANSFER", saved.direction)
    }

    @Test fun shortBranchDisbursementDoesNotImplyAWalletDepositOrACertainPrincipal() {
        val result = FinancialMessageInterpreter.interpret(
            title = "BRANCH", body = "Your loan of KES 3,700 has been disbursed."
        )
        val event = result.events.single() as DebtDrawdownEventFact
        assertEquals("BRANCH_LOAN", event.liability.providerKey)
        assertEquals(370_000L, event.amountMinor)
        assertTrue(event.amountIsNetProceeds)
        assertNull(event.outstandingAfterMinor)
        assertNull(event.proceedsAccount)
        val status = FinancialMessageInterpreter.interpret(
            title = "BRANCH", body = "Your transfer of 3,400 has been processed."
        )
        assertTrue(status.events.none { it is DebtDrawdownEventFact })
    }

    @Test fun unrelatedNameIsNotALender() {
        val result = ingest("TST45OUT02 Confirmed. Ksh 650.00 sent to OLIVE BRANCH MARKET " +
            "0712000000 on 28/9/26 at 7:10 PM. New M-PESA balance is Ksh 950.00. Transaction cost, Ksh 7.00.")
        assertEquals(0, result.pendingReviewEvents)
    }
}
