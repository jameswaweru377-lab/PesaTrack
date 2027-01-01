package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import java.time.Instant
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Savings paid back are money in, but never income, salary or new saving. Invented figures. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class SavingsMoneyInTest {
    private lateinit var app: Context
    private lateinit var store: TransactionStore
    private lateinit var decisions: TransactionCategoryDecisions
    private val payday = at("2026-11-26T04:42:00Z")

    @Before fun setup() {
        app = RuntimeEnvironment.getApplication(); clear()
        store = TransactionStore.get(app); decisions = TransactionCategoryDecisions(app)
    }
    @After fun clear() { resetIngestionStores(); app.deleteDatabase("pesatrack.db") }

    private fun at(time: String) = Instant.parse(time).toEpochMilli()
    private fun payment(name: String, direction: String, time: String): StoredTransaction {
        val id = PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "SAVE$time"); put("fingerprint", "synthetic-savings-$time"); put("type", if (direction == "INCOME") "RECEIVED" else "SENT_MONEY")
            put("amount_minor", 2_000_000L); put("fee_minor", 0L); put("counterparty", name); put("account_id", AccountStore.DEFAULT_MPESA_ID)
            listOf("occurred_at_epoch_ms", "received_at_epoch_ms", "created_at_epoch_ms").forEach { put(it, at(time)) }
            put("source_kind", "sms"); put("direction", direction); put("category", "UNCATEGORIZED"); put("review_state", "NEEDS_REVIEW")
        })
        return store.getById(id)!!
    }
    private fun totals() = PayCycleStore.get(app).snapshot()
    private fun extraIncome() = totals().additionalIncomeMinor
    private fun sort(item: StoredTransaction, answer: MoneyInAnswer) { decisions.classifyOnly(item, answer.categoryId!!, answer.direction) }

    @Test fun savingsPaidBackAreMoneyInButNotIncomeOrSaving() {
        val salaries = SalaryReceiptRepository(app)
        val rule = salaries.saveSource(null, "Example employer", AccountStore.DEFAULT_MPESA_ID, 6_500_000, 25, 28)
        salaries.recordManualSalary(6_500_000, payday, rule)
        val payout = payment("Example savings plan", "INCOME", "2026-12-10T08:00:00Z")
        sort(payout, MoneyInAnswer.SAVINGS)
        val saved = store.getById(payout.id)!!
        assertEquals("INCOME" to "SAVINGS", saved.direction to saved.category)
        assertEquals(IncomeRecognitionReason.SAVINGS_RETURNED, IncomeRecognitionPolicy.classify(saved, setOf(AccountStore.DEFAULT_MPESA_ID)).reason)
        assertEquals(0L, extraIncome())
        assertEquals("Not counted as money put aside", 0L, totals().savingsMinor)
        // The same payment called Other does count, so the answer is what makes the difference.
        sort(saved, MoneyInAnswer.OTHER)
        assertEquals(2_000_000L, extraIncome())
    }

    @Test fun choosingSavingsOnThePaymentPageKeepsTheDirection() {
        val payout = payment("Example savings plan", "INCOME", "2026-12-10T08:00:00Z")
        decisions.classifyOnly(payout, "SAVINGS")
        assertEquals(MoneyDirection.INCOME.name, store.getById(payout.id)!!.direction)
        // Money going out to savings is still money put aside.
        val put = payment("Example savings plan", "EXPENSE", "2026-12-11T08:00:00Z")
        decisions.classifyOnly(put, "SAVINGS")
        assertEquals(MoneyDirection.TRANSFER.name, store.getById(put.id)!!.direction)
    }

    @Test fun savingsOrALoanFromTheEmployerIsNotAPayday() {
        val salaries = SalaryReceiptRepository(app)
        val rule = salaries.saveSource(null, "Example employer", AccountStore.DEFAULT_MPESA_ID, 6_500_000, 25, 28)
        salaries.recordManualSalary(6_500_000, payday, rule)
        val payout = payment("Example employer", "INCOME", "2026-12-26T08:00:00Z")
        assertTrue(store.applyRuleToTransaction(payout.id, rule))
        PayCycleStore.get(app).confirmNewCycle(payout.id)
        assertEquals(2, PayCycleStore.get(app).listCycles().size)
        listOf(MoneyInAnswer.SAVINGS, MoneyInAnswer.LOAN_TO_ME).forEach { answer ->
            sort(store.getById(payout.id)!!, answer)
            assertEquals(answer.name, listOf(payday), PayCycleStore.get(app).listCycles().map { it.startEpochMs })
            assertEquals(listOf(payday), salaries.receipts(rule.id).map { it.receivedAtEpochMs })
            assertEquals(payday, store.latestSalaryReceipt(rule.id)?.occurredAtEpochMs)
            assertTrue(store.salaryHistoryCandidates("Example employer", at("2026-12-01T00:00:00Z")).isEmpty())
        }
        // Calling it income again brings the payday back.
        sort(store.getById(payout.id)!!, MoneyInAnswer.INCOME)
        assertEquals(2, PayCycleStore.get(app).listCycles().size)
    }
}
