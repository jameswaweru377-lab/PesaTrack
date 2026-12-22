package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Invented messages. The bank of the person who was paid confirms a payment M-Pesa already reported. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class BankPaymentReceiptIngestionTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val noon = 1_798_880_400_000L
    private val payment = "DEMO11AAA6 Confirmed. Ksh250.00 sent to KCB Paybill AC for account 000111 on 2/1/27 at 12:00 PM. " +
        "New M-PESA balance is Ksh1,000.00. Transaction cost, Ksh5.00."
    private val receipt = "Ksh 250.00 sent to KCB Pay Bill 000000 for account 000***0111 JANE DEMO PERSON has been received " +
        "on 02/01/2027 at 12:00 PM. M-PESA ref DEMO11AAA6. To reverse this transaction, SMS this message to 00000."

    @Before @After fun reset() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun receive(sender: String, body: String, at: Long) = FinancialMessageIngestionCoordinator.get(context).ingest(
        title = sender, body = body, sourcePackage = null,
        sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE,
        receivedAtEpochMs = at, rebuildPayCycles = false
    )

    private fun rows() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE)

    @Test fun paymentThenReceiptIsOnePaymentFromMpesa() {
        receive("MPESA", payment, noon)
        receive("KCB", receipt, noon + 5_000)
        val row = rows().single()
        assertEquals(25_000L, row.amountMinor)
        assertEquals(MoneyDirection.EXPENSE.name, row.direction)
        assertEquals(AccountStore.DEFAULT_MPESA_ID, row.accountId)
    }

    @Test fun receiptThenPaymentIsOnePaymentFromMpesa() {
        receive("KCB", receipt, noon - 5_000)
        assertTrue("A receipt alone is not a payment", rows().isEmpty())
        receive("MPESA", payment, noon)
        assertEquals(AccountStore.DEFAULT_MPESA_ID, rows().single().accountId)
    }

    @Test fun aReceiptNeverWaitsForReviewAsAnotherPayment() {
        val result = receive("KCB", receipt, noon)
        assertEquals(0, result.insertedTransactions + result.insertedFinancialEvents + result.pendingReviewEvents)
        assertTrue(result.handledWithoutLedgerMovement)
    }
}
