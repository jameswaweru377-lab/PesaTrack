package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What M-Pesa advertises after the balance says nothing about the payment. All messages are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class AdvertTextCategoryTest {
    private lateinit var context: Context
    private val at = 1_794_000_000_000L
    private val advert = " Buy airtime and data bundles on the M-PESA app. Get 500MB free data bundle today."

    @Before fun setup() = reset()
    @After fun cleanup() = reset()

    private fun reset() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun read(code: String, body: String): StoredTransaction {
        FinancialMessageIngestionCoordinator.get(context).ingest(title = "MPESA", body = body, sourcePackage = null,
            sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, receivedAtEpochMs = at, rebuildPayCycles = false)
        return requireNotNull(TransactionStore.get(context).findByTransactionCode(code)) { body }
    }

    @Test fun moneyReceivedStaysMoneyIn() {
        val row = read("TST45ADV01", "TST45ADV01 Confirmed. You have received Ksh 2,000.00 from SAMPLE PERSON 0700000001 on 28/9/26 " +
            "at 7:30 PM. New M-PESA balance is Ksh 2,990.00.$advert")
        assertEquals("INCOME", row.direction)
        assertNotEquals("PHONE_AND_DATA", row.category)
        assertEquals(0L, TransactionStore.get(context).activitySnapshot(at).summary.spentMinor)
    }

    @Test fun moneySentToAPersonIsNotPhoneAndData() {
        val row = read("TST45ADV02", "TST45ADV02 Confirmed. Ksh 650.00 sent to SAMPLE FRIEND 0700000002 on 28/9/26 at 7:10 PM. " +
            "New M-PESA balance is Ksh 950.00. Transaction cost, Ksh 7.00.$advert")
        assertEquals("EXPENSE", row.direction)
        assertNotEquals("PHONE_AND_DATA", row.category)
    }

    @Test fun aKnownShopKeepsItsCategory() {
        val row = read("TST45ADV03", "TST45ADV03 Confirmed. Ksh 650.00 paid to NAIVAS SUPERMARKET. on 28/9/26 at 7:10 PM. " +
            "New M-PESA balance is Ksh 950.00. Transaction cost, Ksh 0.00.$advert")
        assertEquals("GROCERIES", row.category)
    }

    @Test fun bundlesAndAirtimeBoughtAreStillPhoneAndData() {
        assertEquals("PHONE_AND_DATA", read("TST45ADV04", "TST45ADV04 Confirmed. Ksh 99.00 sent to SAFARICOM DATA BUNDLES for account " +
            "0700000002 on 28/9/26 at 7:10 PM. New M-PESA balance is Ksh 950.00. Transaction cost, Ksh 0.00.").category)
        assertEquals("PHONE_AND_DATA", read("TST45ADV05", "TST45ADV05 Confirmed. You bought Ksh50.00 of airtime on 28/9/26 at 7:12 PM. " +
            "New M-PESA balance is Ksh 900.00. Transaction cost, Ksh0.00.").category)
        assertEquals("PHONE_AND_DATA", read("TST45ADV06", "TST45ADV06 Confirmed. Ksh 20.00 sent to Safaricom offers for account Tunukiwa " +
            "on 28/9/26 at 7:14 PM. New M-PESA balance is Ksh 880.00. Transaction cost, Ksh 0.00.").category)
    }
}
