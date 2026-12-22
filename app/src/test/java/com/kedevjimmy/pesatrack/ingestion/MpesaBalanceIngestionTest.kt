package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Invented messages in M-Pesa's wording, from the message to the saved balance. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class MpesaBalanceIngestionTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before @After fun reset() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun receive(body: String, at: Long) = FinancialMessageIngestionCoordinator.get(context).ingest(
        title = "MPESA", body = body, sourcePackage = null,
        sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE,
        receivedAtEpochMs = at, rebuildPayCycles = false
    )

    private fun balances() = FinancialUnderstandingStore.get(context).latestBalances().map { it.balanceMinor }

    @Test fun theBalanceFollowsEachMessageEvenWithoutAFullStopBeforeIt() {
        val first = "DEMO11AAA2 Confirmed. Ksh300.00 sent to DEMO TRADERS LIMITED for account DEMO0001 on 2/1/27 at 5:43 PM " +
            "New M-PESA balance is Ksh2,100.10. Transaction cost, Ksh5.00."
        val second = "DEMO11AAA1 Confirmed.You have received Ksh7,000.00 from Demo Bulk Account 111222 on 2/1/27 at 6:31 PM " +
            "New M-PESA balance is Ksh9,100.10.  See all your balances now"
        receive(first, 1_798_900_980_000L)
        assertEquals(listOf(210_010L), balances())
        receive(second, 1_798_903_860_000L)
        assertEquals(listOf(910_010L), balances())
        // Reading an older message again must not bring the old balance back.
        receive(first, 1_798_900_980_000L)
        assertEquals(listOf(910_010L), balances())
    }
}
