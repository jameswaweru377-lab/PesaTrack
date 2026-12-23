package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import java.time.Instant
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

/** Money to and from the person's own savings products. Every message here is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class OwnSavingsProductLedgerTest {
    private lateinit var context: Context
    private val at = Instant.parse("2026-09-03T05:15:00Z").toEpochMilli()

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    @After fun cleanup() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun own(key: String) = checkNotNull(FinancialUnderstandingStore.get(context)
        .setInstitutionOwned(checkNotNull(FinancialProviderRegistry.referenceForProviderKey(key))))

    private fun receive(body: String) = FinancialMessageIngestionCoordinator.get(context).ingest(title = "MPESA", body = body,
        sourcePackage = null, sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, receivedAtEpochMs = at, rebuildPayCycles = false)

    private fun from(name: String) = "TST12ZDA01 Confirmed.You have received Ksh1,500.00 from $name on 3/9/26 at 8:15 AM. " +
        "New M-PESA balance is Ksh1,720.00.  See all your balances now https://example.com/sample."

    private fun sentTo(name: String) = "TST12ZDB02 Confirmed. Ksh900.00 sent to $name on 3/9/26 at 9:00 AM. New M-PESA balance is Ksh820.00. Transaction cost, Ksh0.00."

    private fun row(): StoredTransaction = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE).single()

    private fun isMove(from: String, to: String) = row().let {
        assertEquals("TRANSFER", it.direction)
        assertEquals(from, it.accountId)
        assertEquals(to, it.linkedAccountId)
        val summary = TransactionStore.get(context).activitySnapshot(at).summary
        assertEquals("Not income", 0L, summary.incomeMinor + summary.cashReceiptsMinor)
        assertEquals("Not spending", 0L, summary.spentMinor)
    }

    @Test fun moneyBackFromYourOwnSavingsIsAMoveForEveryProduct() {
        listOf("SAFARICOM_ZIIDI" to "ZIIDI", "SAFARICOM_ZIIDI_SHARIAH" to "ZIIDI SHARIAH", "NCBA_MSHWARI_SAVINGS" to "M-SHWARI").forEach { (key, name) ->
            setup()
            val product = own(key)
            receive(from(name))
            isMove(product, AccountStore.DEFAULT_MPESA_ID)
            assertEquals("The balance is M-Pesa's", 172_000L, row().balanceMinor)
        }
    }

    @Test fun moneySentToYourOwnSavingsIsAMove() {
        val ziidi = own("SAFARICOM_ZIIDI")
        receive(sentTo("ZIIDI"))
        isMove(AccountStore.DEFAULT_MPESA_ID, ziidi)
    }

    @Test fun sayingItIsYoursCorrectsTheSavedMessageOnce() {
        receive(from("ZIIDI"))
        assertEquals("Not yours until you say so", "INCOME", row().direction)
        assertEquals("Engine keeps it on M-Pesa", AccountStore.DEFAULT_MPESA_ID, row().accountId)
        assertTrue("The services page asks, nothing else does",
            FinancialUnderstandingStore.get(context).pendingEntities().none { it.providerKey == "SAFARICOM_ZIIDI" })
        val ziidi = own("SAFARICOM_ZIIDI")
        repeat(2) { receive(from("ZIIDI")) }
        isMove(ziidi, AccountStore.DEFAULT_MPESA_ID)
    }

    @Test fun yourOwnAnswerIsKept() {
        receive(from("ZIIDI"))
        TransactionStore.get(context).classifyManually(row().id, TransactionCategory.OTHER, MoneyDirection.INCOME, markTransfer = false)
        own("SAFARICOM_ZIIDI")
        receive(from("ZIIDI"))
        assertEquals("INCOME", row().direction)
    }

    @Test fun otherNamesAreNotYourSavings() {
        listOf("ZIIDI TRADER", "ZIIDI SHARIAH", "ZIIDIANA SHOP", "MALI SAMPLE", "ZIIDI 0712000001", "AMINA SAMPLE 0712000001").forEach { name ->
            setup()
            own("SAFARICOM_ZIIDI")
            own("SAFARICOM_MALI")
            receive(from(name))
            assertEquals(name, "INCOME", row().direction)
        }
    }

    @Test fun anAccountNumberCanBeSomeoneElses() {
        own("SAFARICOM_ZIIDI")
        receive("TST12ZDC03 Confirmed. Ksh900.00 paid to ZIIDI for account 0011223 on 3/9/26 at 9:00 AM. New M-PESA balance is Ksh820.00. Transaction cost, Ksh0.00.")
        assertEquals("EXPENSE", row().direction)
    }

    @Test fun onlyAWholeSavingsNameCounts() {
        assertNotNull(FinancialProviderRegistry.savingsProductNamed(" ziidi "))
        listOf("", "M-Pesa", "Fuliza", "Faraja", "Ziidi Trader", "Malindi").forEach { assertNull(it, FinancialProviderRegistry.savingsProductNamed(it)) }
    }
}
