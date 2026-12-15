package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.ContentValues
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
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
                assertTrue(before == store.transactionsBetween(0L, Long.MAX_VALUE))
            }
        } finally {
            PesaTrackDatabase.resetForTests()
            context.deleteDatabase("pesatrack.db")
        }
    }
}
