package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.ContentValues
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.PaydaySalaryAnchor
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.data.local.PaydaySpendability
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.domain.model.AccountType
import java.time.Instant
import java.util.TimeZone
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class PeriodReconciliationTest {
    @Test fun reportsActivityAndPdfAgreeAndRepeatedReadsLeaveSourceRowsIntact() {
        val context = RuntimeEnvironment.getApplication()
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
        try {
            val db = PesaTrackDatabase.get(context).writableDatabase
            val at = 1_700_000_000_000L
            var count = 0
            fun post(direction: String, amount: Long, fee: Long = 0L, relation: String? = null,
                original: Long? = null, review: String = "USER_CLASSIFIED"): Long {
                count++
                return db.insertOrThrow("transactions", null, ContentValues().apply {
                    put("transaction_code", "SAMPLE000" + count)
                    put("fingerprint", "synthetic-period-" + count)
                    put("type", "SENT_MONEY")
                    put("amount_minor", amount)
                    put("fee_minor", fee)
                    put("occurred_at_epoch_ms", at + count)
                    put("received_at_epoch_ms", at + count)
                    put("created_at_epoch_ms", at + count)
                    put("source_kind", "manual_entry")
                    put("direction", direction)
                    put("category", "OTHER")
                    put("review_state", review)
                    put("relation_type", relation)
                    put("related_transaction_id", original)
                })
            }
            val meal = post("EXPENSE", 4000, 50)
            post("EXPENSE", 20000, 40, TransactionStore.RELATION_INVESTMENT_BUY)
            post("TRANSFER", 30000, 10)
            post("TRANSFER", 500, relation = TransactionStore.RELATION_REFUND, original = meal)
            post("EXPENSE", 800, 200, review = "NEEDS_REVIEW")
            post("EXPENSE", 1100, 300, review = "EXCLUDED")
            val store = TransactionStore.get(context)
            val before = store.transactionsBetween(0L, Long.MAX_VALUE)
            repeat(2) {
                val report = ReportsInsightsReader(context).load(ReportPeriod.MONTH, at)
                val summary = report.current.summary
                assertEquals(3500L, activityDesign3Totals(report.current).expensesMinor)
                assertEquals(3500L, report.currentSpent)
                assertEquals(3500L, report.trend.last().spentMinor)
                assertEquals(3600L, report.totalWithFees)
                assertEquals(report.totalWithFees, activityTickerMoneyOut(summary))
                assertEquals(report.totalWithFees, report.pdfContent.totalWithFees)
                assertEquals(30000L, summary.transferMinor)
                assertEquals(20000L, summary.purchasesMinor)
                assertEquals(-23600L, summary.netMinor)
                assertEquals(0L, report.pdfContent.categoryDifferenceMinor)
                assertEquals(1, report.pdfContent.largestExpenses.size)
                assertEquals(1, summary.needsReviewCount)
                val half = ReportsInsightsReader(context).load(ReportPeriod.SIX_MONTHS, at)
                assertEquals(listOf(null, null, null, null, null, 3600L), half.months.map { it.totalMinor })
                assertEquals(half.totalWithFees, half.months.mapNotNull { it.totalMinor }.sum())
                assertTrue(half.months.all { it.finished })
                assertTrue(report.months.isEmpty())
                assertTrue(before == store.transactionsBetween(0L, Long.MAX_VALUE))
            }
        } finally {
            PesaTrackDatabase.resetForTests()
            context.deleteDatabase("pesatrack.db")
        }
    }

    @Test fun ledgerAllocatesEachSideOfNairobiMidnightToItsOwnYear() = withEmptyLedger { context ->
        val before = Instant.parse("2024-12-31T20:59:00Z").toEpochMilli()
        val midnight = Instant.parse("2024-12-31T21:00:00Z").toEpochMilli()
        val lastYear = postExpense(context, "old-year", before, 2_000L)
        val thisYear = postExpense(context, "new-year", midnight, 3_000L)
        val originalZone = TimeZone.getDefault()
        try {
            for (hostZone in listOf("UTC", "America/New_York")) {
                TimeZone.setDefault(TimeZone.getTimeZone(hostZone))
                val nairobi = TimeZone.getTimeZone("Africa/Nairobi")
                val old = reportPeriodRange(ReportPeriod.YEAR, before, nairobi)
                val next = reportPeriodRange(ReportPeriod.YEAR, midnight, nairobi)
                assertEquals(hostZone, midnight, old.endExclusiveEpochMs)
                assertEquals(hostZone, midnight, next.startEpochMs)
                val store = TransactionStore.get(context)
                val priorSnapshot = store.activitySnapshotBetween(old.startEpochMs, old.endExclusiveEpochMs,
                    performMaintenance = false)
                val nextSnapshot = store.activitySnapshotBetween(next.startEpochMs, next.endExclusiveEpochMs,
                    performMaintenance = false)
                assertEquals(hostZone, listOf(lastYear), priorSnapshot.transactions.map { it.id })
                assertEquals(hostZone, listOf(thisYear), nextSnapshot.transactions.map { it.id })
                assertEquals(hostZone, 2_000L, priorSnapshot.summary.spentMinor)
                assertEquals(hostZone, 3_000L, nextSnapshot.summary.spentMinor)
            }
        } finally {
            TimeZone.setDefault(originalZone)
        }
    }

    @Test fun sharedBillPrincipalIsNotSpendingButStillLeavesTheWallet() = withEmptyLedger { context ->
        val at = 1_700_000_000_000L
        val payment = postExpense(context, "shared-meal", at, 10_000L, fee = 1_000L)
        val receivables = PersonalReceivableStore(context)
        receivables.record(null, "Synthetic Borrower", null, PersonalReceivableStore.LENT,
            4_000L, at, payment, sharedBill = true)

        val snapshot = TransactionStore.get(context).activitySnapshotBetween(at, at + 1,
            performMaintenance = false)
        assertEquals(4_000L, receivables.linkedShares().getValue(payment).lentMinor)
        assertEquals(6_000L, snapshot.summary.spentMinor)
        assertEquals(1_000L, snapshot.summary.feesMinor)
        assertEquals(7_000L, activityTickerMoneyOut(snapshot.summary))
        assertEquals(-11_000L, snapshot.summary.netMinor)
    }

    @Test fun paydaySeparatesLiquidCashProtectedSavingsAndFulizaOutstanding() = withEmptyLedger { context ->
        val at = 1_700_000_000_000L
        val accounts = AccountStore.get(context)
        val wallet = accounts.save("Synthetic liquid wallet", AccountType.BANK, "sample-wallet")
        val savings = accounts.save("Synthetic protected savings", AccountType.SAVINGS, "sample-savings")
        accounts.updateDetails(wallet.id, null, 30_000L, at - 300)
        accounts.updateDetails(savings.id, null, 80_000L, at - 300)
        // Exercise the payday read model against persisted evidence in this exact test DB.
        // Ingestion and provider matching have their own tests and are not part of this fixture.
        val db = PesaTrackDatabase.get(context).writableDatabase
        val fulizaAccountId = db.rawQuery(
            "SELECT id FROM debt_accounts WHERE provider_key = ?", arrayOf("SAFARICOM_FULIZA")
        ).use { cursor ->
            check(cursor.moveToFirst()) { "Expected the seeded Fuliza liability account" }
            cursor.getString(0)
        }
        db.insertOrThrow("debt_events", null, ContentValues().apply {
            put("event_key", "synthetic-payday-fuliza")
            put("debt_account_id", fulizaAccountId)
            put("event_type", "DRAWDOWN")
            put("amount_minor", 12_000L)
            put("outstanding_after_minor", 12_000L)
            put("source_kind", "TEST")
            put("occurred_at_epoch_ms", at - 100)
            put("created_at_epoch_ms", at - 100)
        })
        val salary = insertMovement(context, "salary", at, 150_000L, 0L, "INCOME", wallet.id)
        val store = PaydaySnapshotStore.get(context)
        store.rebuildForSalaryAnchors(listOf(PaydaySalaryAnchor(salary, at, 150_000L, wallet.id)))
        val snapshot = requireNotNull(store.snapshotForSalaryTransaction(salary))
        assertEquals(30_000L, snapshot.liquidCarryoverMinor)
        assertEquals(80_000L, snapshot.protectedSavingsMinor)
        assertEquals(12_000L, snapshot.debtOutstandingMinor)
        assertEquals(
            mapOf(wallet.id to PaydaySpendability.SPENDABLE, savings.id to PaydaySpendability.PROTECTED),
            snapshot.accounts.associate { it.accountId to it.spendability }
        )
    }

    private fun withEmptyLedger(test: (Application) -> Unit) {
        val context = RuntimeEnvironment.getApplication()
        com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        try {
            test(context)
        } finally {
            com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()
            context.deleteDatabase("pesatrack.db")
        }
    }

    private fun postExpense(context: Application, key: String, at: Long, amount: Long, fee: Long = 0L) =
        insertMovement(context, key, at, amount, fee, "EXPENSE", AccountStore.DEFAULT_MPESA_ID)

    private fun insertMovement(
        context: Application, key: String, at: Long, amount: Long, fee: Long, direction: String, accountId: String
    ): Long = PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null,
        ContentValues().apply {
            put("transaction_code", "PHASE0-$key")
            put("fingerprint", "synthetic-phase0-$key")
            put("type", if (direction == "EXPENSE") "SENT_MONEY" else "RECEIVED")
            put("amount_minor", amount)
            put("fee_minor", fee)
            put("occurred_at_epoch_ms", at)
            put("received_at_epoch_ms", at)
            put("created_at_epoch_ms", at)
            put("source_kind", "manual_entry")
            put("direction", direction)
            put("category", "OTHER")
            put("review_state", "USER_CLASSIFIED")
            put("account_id", accountId)
        })
}
