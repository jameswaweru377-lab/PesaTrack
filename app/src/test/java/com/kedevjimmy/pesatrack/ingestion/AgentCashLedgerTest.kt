package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import java.time.Instant
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Invented messages in the wording M-Pesa uses for cash taken from, or given to, an agent. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class AgentCashLedgerTest {
    private lateinit var context: Context
    private val zone = TimeZone.getDefault()
    private val at = Instant.parse("2026-09-03T05:15:00Z").toEpochMilli()

    @Before fun setup() {
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Nairobi"))
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    @After fun cleanup() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        TimeZone.setDefault(zone)
    }

    private fun receive(body: String, title: String = "MPESA") =
        FinancialMessageIngestionCoordinator.get(context).ingest(title = title, body = body, sourcePackage = null,
            sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, receivedAtEpochMs = at, rebuildPayCycles = false)

    private fun rows() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE)
    private fun summary() = TransactionStore.get(context).activitySnapshot(at).summary

    private fun only(body: String): StoredTransaction {
        receive(body)
        return rows().single()
    }

    private val withdrawal = "TST12AGT01 Confirmed.on 3/9/26 at 8:15 AMWithdraw Ksh10,000.00 from 123456 - Example Agent Nairobi " +
        "New M-PESA balance is Ksh6,112.00. Transaction cost, Ksh115.00. Amount you can transact within the day is 490,000.00."

    @Test fun withdrawalMovesMoneyToCashAndOnlyTheFeeIsSpent() {
        val row = only(withdrawal)
        assertEquals("TST12AGT01", row.transactionCode)
        assertEquals("WITHDRAWAL", row.type)
        assertEquals("TRANSFER", row.direction)
        assertEquals(1_000_000L, row.amountMinor)
        assertEquals(11_500L, row.feeMinor)
        assertEquals(611_200L, row.balanceMinor)
        assertEquals("Example Agent Nairobi", row.counterparty)
        assertEquals("account-mpesa", row.accountId)
        assertEquals("account-cash", row.linkedAccountId)
        assertEquals(at, row.occurredAtEpochMs)
        assertEquals(0L, summary().spentMinor)
        assertEquals(0L, summary().incomeMinor)
        assertEquals(1_000_000L, summary().transferMinor)
        assertEquals(11_500L, summary().feesMinor)
        assertEquals("Only the fee left the person", -11_500L, summary().netMinor)
    }

    @Test fun depositMovesCashIntoTheWalletAndIsNotIncome() {
        val row = only("TST12AGT02 Confirmed. On 3/9/26 at 8:15 AM Give Ksh3,000.50 cash to Example Agent Nairobi New M-PESA balance is Ksh9,112.50. " +
            "You can now access M-PESA via *334#")
        assertEquals("DEPOSIT", row.type)
        assertEquals("TRANSFER", row.direction)
        assertEquals(300_050L, row.amountMinor)
        assertEquals(911_250L, row.balanceMinor)
        assertEquals("Example Agent Nairobi", row.counterparty)
        assertEquals("account-cash", row.accountId)
        assertEquals("account-mpesa", row.linkedAccountId)
        assertEquals(at, row.occurredAtEpochMs)
        assertEquals(0L, summary().incomeMinor)
        assertEquals(0L, summary().unresolvedCreditsMinor)
        assertEquals(0L, summary().spentMinor)
        assertEquals(300_050L, summary().transferMinor)
        assertEquals(0L, summary().netMinor)
    }

    @Test fun spacingDoesNotMatter() {
        receive("TST12AGT03 Confirmed. on 3/9/26 at 8:15 AM Withdraw Ksh500.00 from 123456 - Example Agent. New M-PESA balance is Ksh100.00. Transaction cost, Ksh29.00.")
        receive("TST12AGT04 Confirmed.On 3/9/26 at 8:15 AMGive Ksh700.00 cash to Example Agent New M-PESA balance is Ksh800.00. Transaction cost, Ksh0.00.")
        assertEquals(listOf("DEPOSIT" to 80_000L, "WITHDRAWAL" to 10_000L), rows().map { it.type to it.balanceMinor }.sortedBy { it.first })
    }

    @Test fun anAgentNameCannotBeTakenForTheWallet() {
        val row = only("TST12AGT05 Confirmed.on 3/9/26 at 8:15 AMWithdraw Ksh500.00 from 123456 - New Hope Co. Ltd New M-PESA balance is Ksh100.00. Transaction cost, Ksh29.00.")
        assertEquals("New Hope Co. Ltd", row.counterparty)
        assertEquals("account-mpesa", row.accountId)
        assertEquals(10_000L, row.balanceMinor)
    }

    @Test fun anAdvertDoesNotChangeWhatItIs() {
        val row = only("TST12AGT06 Confirmed.on 3/9/26 at 8:15 AMWithdraw Ksh500.00 from 123456 - Example Agent New M-PESA balance is Ksh100.00. " +
            "Transaction cost, Ksh29.00. Buy airtime and data bundles on the app.")
        assertEquals("TRANSFER", row.category)
        assertEquals("TRANSFER", row.direction)
    }

    @Test fun theSameMessageTwiceCountsOnce() {
        receive(withdrawal)
        receive(withdrawal)
        assertEquals(1, rows().size)
    }

    @Test fun aFailedPendingOrPromisedWithdrawalNeverMovesCash() {
        listOf(
            "Failed. You have insufficient funds in your M-PESA account to Withdraw Ksh500.00 from 123456 - Example Agent. Your M-PESA balance is Ksh100.00.",
            "TST12AGT07 Confirmed. Your request to Withdraw Ksh500.00 from 123456 - Example Agent is pending. New M-PESA balance is Ksh100.00.",
            "TST12AGT08 Confirmed. Your request to Withdraw Ksh500.00 from 123456 - Example Agent was cancelled. New M-PESA balance is Ksh100.00.",
            "Withdraw Ksh500.00 from any agent today and win. New M-PESA balance is Ksh100.00.",
            "Give Ksh500.00 cash to Example Agent and get more. New M-PESA balance is Ksh100.00."
        ).forEach {
            receive(it)
            assertTrue(it, rows().none { row -> row.type == "WITHDRAWAL" || row.type == "DEPOSIT" || row.direction == "TRANSFER" })
        }
        assertEquals(0L, summary().transferMinor)
    }
}
