package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.isNotSorted
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class NotSortedTest {
    private lateinit var context: Context
    private lateinit var store: TransactionStore
    private val at = 1_788_000_000_000L

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores(); context.deleteDatabase("pesatrack.db")
        store = TransactionStore.get(context)
    }

    @After fun cleanup() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }

    private fun pay(code: String, amount: String, payee: String) = FinancialMessageIngestionCoordinator.get(context).ingest(
        title = "MPESA", body = "$code Confirmed. Ksh$amount sent to $payee on 3/9/26 at 8:15 AM New M-PESA balance is Ksh9,000.00. Transaction cost, Ksh0.00.",
        sourcePackage = null, sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, receivedAtEpochMs = at, rebuildPayCycles = false)

    private fun row(code: String) = store.findByTransactionCode(code)!!
    private fun update(code: String, set: String) = PesaTrackDatabase.get(context).writableDatabase.execSQL(
        "UPDATE transactions SET $set WHERE transaction_code = '$code'")

    @Test fun unknownSpendingIsNotSortedUntilThePersonSaysWhatItWas() {
        pay("TST88NSA01", "500.00", "SAMPLE PERSON")
        assertEquals(true, row("TST88NSA01").isNotSorted())
        update("TST88NSA01", "category = 'OTHER', review_state = 'AUTO_CLASSIFIED'")
        assertEquals("Other picked by the app still needs an answer", true, row("TST88NSA01").isNotSorted())
        store.classifyManually(row("TST88NSA01").id, TransactionCategory.OTHER, MoneyDirection.EXPENSE, markTransfer = false)
        assertEquals("Other picked by the person is an answer", false, row("TST88NSA01").isNotSorted())
    }

    @Test fun savingsAndMoneyInAreNeverNotSorted() {
        pay("TST88NSA02", "500.00", "SAMPLE PERSON")
        update("TST88NSA02", "direction = 'TRANSFER', category = 'SAVINGS'")
        assertEquals(false, row("TST88NSA02").isNotSorted())
        update("TST88NSA02", "direction = 'INCOME', category = 'UNCATEGORIZED'")
        assertEquals(false, row("TST88NSA02").isNotSorted())
    }

    @Test fun aBanksReceiptNamesAPaymentSentThroughItsAccount() {
        pay("TST88NSC01", "700.00", "IM BANK C2B for account 123456")
        assertEquals("Another bank", false, store.attachPartnerLabel("TST88NSC01", 70_000L, "equity", "EXAMPLE NAME"))
        assertEquals(true, store.attachPartnerLabel("TST88NSC01", 70_000L, "i-and-m", "EXAMPLE NAME"))
        assertEquals("EXAMPLE NAME", store.reviewQuestions().single().label)
    }

    @Test fun reviewAsksAboutTheBiggestFirstAndLeavesAnsweredOnesOut() {
        pay("TST88NSB01", "400.00", "EXAMPLE KIOSK")
        pay("TST88NSB02", "2,600.00", "EXAMPLE SHOP")
        pay("TST88NSB03", "900.00", "SAMPLE CAFE")
        pay("TST88NSB04", "100.00", "SAMPLE CAFE")
        fun asked() = store.reviewQuestions().map { store.getById(it.representativeTransactionId)!!.amountMinor to it.transactionCount }
        assertEquals(listOf(260_000L to 1, 90_000L to 2, 40_000L to 1), asked())
        store.classifyManually(row("TST88NSB02").id, TransactionCategory.SHOPPING, MoneyDirection.EXPENSE, markTransfer = false)
        assertEquals(listOf(90_000L to 2, 40_000L to 1), asked())
    }
}
