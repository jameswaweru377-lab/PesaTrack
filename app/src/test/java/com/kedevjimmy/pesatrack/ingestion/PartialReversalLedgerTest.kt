package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.BudgetReadRepository
import com.kedevjimmy.pesatrack.data.local.PayCycleStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.ui.screens.AccountFlow
import com.kedevjimmy.pesatrack.ui.screens.ReportPeriod
import com.kedevjimmy.pesatrack.ui.screens.ReportsInsightsReader
import com.kedevjimmy.pesatrack.ui.screens.accountFlow
import com.kedevjimmy.pesatrack.ui.screens.activityDesign3DailyNet
import com.kedevjimmy.pesatrack.ui.screens.dayStart
import java.time.ZoneId
import java.time.ZonedDateTime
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

/** Invented messages. Part of a payment that came back lowers spending; one that fits no payment is asked about. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class PartialReversalLedgerTest {
    private lateinit var context: Context
    private val zone = TimeZone.getDefault()
    // The first of this month at noon, so the budget page, which reads the month running now, sees it too.
    private val day = ZonedDateTime.now(ZoneId.of("Africa/Nairobi")).withDayOfMonth(1).withHour(12).withMinute(0).withSecond(0).withNano(0)
    private val paidAt = day.toInstant().toEpochMilli()
    private val wallet = AccountStore.DEFAULT_MPESA_ID
    private val store get() = TransactionStore.get(context)
    private val db get() = PesaTrackDatabase.get(context).writableDatabase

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

    private fun receive(body: String, at: Long) =
        FinancialMessageIngestionCoordinator.get(context).ingest(title = "MPESA", body = body, sourcePackage = null,
            sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, receivedAtEpochMs = at, rebuildPayCycles = false)

    private val on = "on ${day.dayOfMonth}/${day.monthValue}/${day.year % 100} at"
    private fun paid(code: String = "TST77PAY01") = receive("$code Confirmed. Ksh1,000.00 paid to SAMPLE SHOP. $on 12:00 PM." +
        "New M-PESA balance is Ksh5,000.00. Transaction cost, Ksh13.00.", paidAt)
    private fun cameBack(amount: String, code: String, minute: Int, of: String = "TST77PAY01") =
        receive("$code Confirmed. Transaction $of has been reversed $on 12:%02d PM and Ksh$amount is credited to your M-PESA account. New M-PESA account balance is Ksh9,000.00."
            .format(minute), paidAt + minute * 60_000L)

    private fun month() = store.activitySnapshot(paidAt)
    private fun spent() = month().summary.spentMinor
    private fun saved() = db.rawQuery("SELECT * FROM transactions ORDER BY id", null).use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).map { if (c.isNull(it)) null else c.getString(it) }) } }

    @Test fun everyTotalTakesOffThePartThatCameBack() {
        paid(); cameBack("400.00", "TST77REV01", 5)
        month()
        val before = saved()
        val summary = month().summary
        assertEquals(60_000L, summary.spentMinor)
        assertEquals(1_300L, summary.feesMinor)
        assertEquals(0L, summary.incomeMinor)
        assertEquals(0L, summary.unresolvedCreditsMinor)
        assertEquals(0L, summary.transferMinor)
        assertEquals(-61_300L, summary.netMinor)
        assertEquals(0, summary.needsReviewCount)
        val report = ReportsInsightsReader(context).load(ReportPeriod.MONTH, paidAt)
        assertEquals(61_300L, report.totalWithFees)
        assertEquals(listOf(60_000L), report.spending.map { it.second })
        assertEquals("The group's own total", 61_300L, BudgetReadRepository(context).monthSpending(0).values.sum())
        val rows = month().trustedTransactions
        assertEquals(-61_300L, activityDesign3DailyNet(dayStart(paidAt), rows))
        assertEquals(AccountFlow(40_000L, 101_300L), accountFlow(rows, wallet, paidAt, paidAt + 3_600_000L))
        assertEquals("Nothing saved was changed", before, saved())
    }

    @Test fun twoPartsCanReturnTheWholePaymentInAnyOrder() {
        cameBack("600.00", "TST77REV02", 9); cameBack("400.00", "TST77REV01", 5); paid()
        assertEquals(0L, spent())
        assertEquals(1_300L, month().summary.feesMinor)
        assertTrue(store.activityReviewOverview().reviewGroups.isEmpty())
    }

    @Test fun theSameMessageAgainChangesNothing() {
        paid(); repeat(2) { cameBack("400.00", "TST77REV01", 5) }
        assertEquals(60_000L, spent())
    }

    @Test fun aFullReversalCountsAsNothingSpentButItsFeeIsKept() {
        paid(); cameBack("1,000.00", "TST77REV01", 5)
        val summary = month().summary
        assertEquals(0L, summary.spentMinor)
        assertEquals(0L, summary.incomeMinor)
        assertEquals(0L, summary.transferMinor)
        assertEquals(1_300L, summary.feesMinor)
        assertEquals(-1_300L, summary.netMinor)
        assertEquals(0, summary.needsReviewCount)
        val report = ReportsInsightsReader(context).load(ReportPeriod.MONTH, paidAt)
        assertEquals(1_300L, report.totalWithFees)
        assertTrue("No empty payment is listed", report.reviewCandidates.none { it.isExpense })
        assertEquals(1_300L, BudgetReadRepository(context).monthSpending(0).values.sum())
        val rows = month().trustedTransactions
        assertEquals(-1_300L, activityDesign3DailyNet(dayStart(paidAt), rows))
        assertEquals(AccountFlow(0L, 1_300L), accountFlow(rows, wallet, paidAt, paidAt + 3_600_000L))
    }

    @Test fun aPaymentLeftOutKeepsItsFeeOutToo() {
        paid(); cameBack("1,000.00", "TST77REV01", 5)
        db.execSQL("UPDATE transactions SET review_state = 'EXCLUDED' WHERE transaction_code = 'TST77PAY01'")
        assertEquals(0L, month().summary.feesMinor)
    }

    @Test fun whatFitsNoPaymentIsAskedAboutOnceAndChangesNoTotal() {
        paid(); cameBack("1,400.00", "TST77REV01", 5); cameBack("250.00", "TST77REV02", 6, of = "TST77GONE1")
        assertEquals(100_000L, spent())
        assertEquals(2, month().summary.needsReviewCount)
        assertEquals(2, store.activityReviewOverview().reviewGroups.size)
        val asked = store.reviewQuestions().map { it.representativeTransactionId }
            .filter { store.getById(it)!!.type == "REVERSAL" }
        assertEquals(2, asked.size)
        asked.forEach { store.classifyManually(it, "OTHER", MoneyDirection.NEUTRAL) }
        assertEquals(0, month().summary.needsReviewCount)
        assertEquals(100_000L, spent())
        // The missing payment turning up later still settles it.
        paid("TST77GONE1")
        assertEquals(175_000L, spent())
    }

    @Test fun aPaymentLeftOutOrUnsureIsNotLowered() {
        paid(); cameBack("400.00", "TST77REV01", 5)
        // Read without the tidying that would sort the payment again.
        fun net() = store.activitySnapshot(paidAt, performMaintenance = false).summary.netMinor
        db.execSQL("UPDATE transactions SET review_state = 'NEEDS_REVIEW' WHERE transaction_code = 'TST77PAY01'")
        assertEquals(0L, net())
        db.execSQL("UPDATE transactions SET review_state = 'EXCLUDED' WHERE transaction_code = 'TST77PAY01'")
        assertEquals(0L, net())
        assertEquals("Nothing to ask about a payment already left out", 0, month().summary.needsReviewCount)
    }

    private fun left(): Long {
        PayCycleStore.get(context).rebuild()
        return PayCycleStore.get(context).snapshot(paidAt + 3_600_000L).availableToLiveMinor
    }

    private fun startSalary(): Long {
        db.insertOrThrow("smart_rules", null, ContentValues().apply {
            put("id", "sample-salary"); put("name", "Sample wages"); put("category", "INCOME"); put("direction", "INCOME")
            put("starts_pay_cycle", 1); put("created_at_epoch_ms", paidAt); put("updated_at_epoch_ms", paidAt)
        })
        db.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "TST77SAL01"); put("fingerprint", "sample-salary"); put("type", "RECEIVED")
            put("amount_minor", 5_000_000L); put("fee_minor", 0L); put("counterparty", "Sample Employer")
            put("occurred_at_epoch_ms", paidAt - 60_000L); put("received_at_epoch_ms", paidAt - 60_000L)
            put("created_at_epoch_ms", paidAt); put("source_kind", "historical_sms"); put("direction", "INCOME")
            put("category", "INCOME"); put("review_state", "AUTO_CLASSIFIED"); put("account_id", wallet)
            put("rule_id", "sample-salary"); put("cycle_override", "FORCE_START")
        })
        return left()
    }

    @Test fun theSalaryCycleAgrees() {
        val start = startSalary()
        paid(); assertEquals(start - 101_300L, left())
        cameBack("400.00", "TST77REV01", 5); assertEquals(start - 61_300L, left())
        cameBack("600.00", "TST77REV02", 9); assertEquals(start - 1_300L, left())
    }

    @Test fun theSalaryCycleKeepsTheFeeOfAFullReversal() {
        val start = startSalary()
        paid(); cameBack("1,000.00", "TST77REV01", 5)
        assertEquals(start - 1_300L, left())
    }
}
