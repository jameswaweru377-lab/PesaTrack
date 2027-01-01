package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.planning.BillSchedules
import java.time.Instant
import com.kedevjimmy.pesatrack.planning.ScheduledBill
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What Home and Plan take off everyday money. All names and amounts are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class MoneyLeftCommitmentsTest {
    private lateinit var app: Context
    private val now = 1_800_000_000_000L
    private val payday = now + TimeUnit.DAYS.toMillis(10)

    @Before fun setup() {
        app = RuntimeEnvironment.getApplication()
        clear()
    }

    @After fun clear() {
        resetIngestionStores()
        app.deleteDatabase("pesatrack.db")
        app.getSharedPreferences("salary_forecast_inputs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("bill_schedules", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun commitment(id: String, category: TransactionCategory, remaining: Long) =
        CommitmentProgress(id, id, category.name, remaining, 0L, remaining)

    private fun snapshot(cycleStart: Long) = PayCycleSnapshot(
        cycle = PayCycle("cycle-$cycleStart", cycleStart, now, null, 5_000_000L, 0L, null, "OPEN"),
        startingFundsMinor = 5_000_000L, additionalIncomeMinor = 0L, spentMinor = 0L, feesMinor = 0L,
        savingsMinor = 0L, remainingCommitmentsMinor = 1_700_000L, availableToLiveMinor = 0L,
        safeTodayMinor = null, estimatedDaysRemaining = null,
        commitments = listOf(
            commitment("rent", TransactionCategory.RENT, 1_000_000L),
            commitment("water", TransactionCategory.WATER, 200_000L),
            commitment("goal", TransactionCategory.SAVINGS, 500_000L),
            commitment("paid", TransactionCategory.INTERNET, 0L)
        ),
        pendingSalary = null, userProtectedMinor = 300_000L
    )

    @Test fun scheduledBillsAreNotCountedTwiceAndPlannedSavingsAreNotTakenOff() {
        val water = ScheduledBill(
            SmartRule("water", "Fictional Water", TransactionCategory.WATER, plannedAmountMinor = 200_000L),
            remainingMinor = 150_000L, dueDay = 15, reminders = false, paidMinor = 50_000L
        )
        val value = SalaryForecastRepository(app).moneyLeftCommitments(snapshot(7L), listOf(water))
        assertEquals(listOf(1_000_000L), value.undatedMinor)
        assertEquals(listOf("water"), value.bills.map { it.id })
        assertEquals(200_000L, value.bills.single().amountPerOccurrenceMinor)
        assertEquals(50_000L, value.bills.single().paidMinorThisMonth)
        assertEquals(15, value.bills.single().dayOfMonth)
        assertEquals(300_000L, value.setAsideMinor)
        assertNull(value.confirmedPaydayEpochMs)
    }

    @Test fun confirmedPaydayBelongsToItsPayCycleAndRefreshesTheScreens() {
        val repository = SalaryForecastRepository(app)
        val before = LedgerUpdateBus.state.value.revision
        repository.confirm(payday, 5_000_000L, null, null, 7L, now)
        assertNotEquals(before, LedgerUpdateBus.state.value.revision)
        assertEquals(payday, repository.moneyLeftCommitments(snapshot(7L), emptyList()).confirmedPaydayEpochMs)
        assertNull(repository.moneyLeftCommitments(snapshot(8L), emptyList()).confirmedPaydayEpochMs)
    }

    @Test fun loanRepaymentsEnteredWithThePaydayAreReservedUntilRepaid() {
        val db = PesaTrackDatabase.get(app).writableDatabase
        val repository = SalaryForecastRepository(app)
        fun reserved(cycle: Long = 7L) =
            repository.moneyLeftCommitments(snapshot(cycle), emptyList()).undatedMinor.sum() - 1_200_000L
        repository.confirm(payday, 5_000_000L, null, 800_000L, 7L, now)
        assertEquals(0L, reserved()) // Nothing is owed.
        db.execSQL("UPDATE debt_accounts SET outstanding_minor = 900000 WHERE id = 'debt-fuliza-mpesa'")
        assertEquals(800_000L, reserved())
        repayment("before", 100_000L, now - 1)
        repayment("after", 300_000L, now + 1)
        assertEquals(500_000L, reserved())
        repayment("rest", 900_000L, now + 2)
        assertEquals(0L, reserved())
        assertEquals(0L, reserved(cycle = 8L)) // The next salary needs a new answer.
    }

    private fun repayment(key: String, amount: Long, at: Long) {
        PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("debt_events", null, ContentValues().apply {
            put("event_key", key); put("debt_account_id", "debt-fuliza-mpesa"); put("event_type", "REPAYMENT")
            put("amount_minor", amount); put("source_kind", "historical_sms")
            put("occurred_at_epoch_ms", at); put("created_at_epoch_ms", at)
        })
    }

    @Test fun moneySetAsideStaysUntilThePersonChangesIt() {
        val store = CycleProtectionStore.get(app)
        assertEquals(0L, store.currentAmountMinor())
        store.set(7L, 2_000_000L)
        assertEquals(2_000_000L, store.currentAmountMinor())
        val db = PesaTrackDatabase.get(app).writableDatabase
        db.insertOrThrow("smart_rules", null, ContentValues().apply {
            put("id", "salary"); put("name", "Fictional wages"); put("category", "INCOME")
            put("direction", "INCOME"); put("starts_pay_cycle", 1)
            put("created_at_epoch_ms", 1L); put("updated_at_epoch_ms", 1L)
        })
        db.insertOrThrow("transactions", null, ContentValues().apply {
            put("rule_id", "salary"); put("id", 8L); put("transaction_code", "SYN-SALARY"); put("fingerprint", "SYN-SALARY")
            put("type", "RECEIVED"); put("amount_minor", 5_000_000L); put("fee_minor", 0L)
            put("counterparty", "Fictional Employer"); put("source_kind", "historical_sms")
            put("occurred_at_epoch_ms", now); put("received_at_epoch_ms", now); put("created_at_epoch_ms", now)
            put("direction", "INCOME"); put("category", "INCOME"); put("review_state", "USER_CLASSIFIED")
            put("cycle_override", "FORCE_START")
        })
        PayCycleStore.get(app).rebuild()
        val next = PayCycleStore.get(app).snapshot(now + 1)
        assertEquals(8L, next.cycle?.startTransactionId)
        assertEquals(2_000_000L, next.userProtectedMinor)
        db.execSQL("UPDATE cycle_protections SET updated_at_epoch_ms = 1")
        store.set(8L, 0L)
        assertEquals(0L, PayCycleStore.get(app).snapshot(now + 1).userProtectedMinor)
    }

    @Test fun lastMonthsBillPaymentIsReadFromTheLedger() {
        val rule = SmartRule("water", "Fictional Water", TransactionCategory.WATER, plannedAmountMinor = 200_000L)
        val bill = ScheduledBill(rule, remainingMinor = 200_000L, dueDay = 28, reminders = false)
        fun paidLastMonth() = SalaryForecastRepository(app)
            .moneyLeftCommitments(snapshot(7L), listOf(bill), now).bills.single().paidMinorLastMonth
        assertEquals(0L, paidLastMonth())
        payment("this-month", now, 50_000L)
        payment("two-months-ago", now - TimeUnit.DAYS.toMillis(60), 70_000L)
        assertEquals(0L, paidLastMonth())
        payment("last-month", now - TimeUnit.DAYS.toMillis(20), 120_000L)
        assertEquals(120_000L, paidLastMonth())
    }

    @Test fun aBillPaidEarlyIsNotAskedForAgainNextMonth() {
        app.getSharedPreferences("bill_schedules", Context.MODE_PRIVATE).edit()
            .putBoolean("bill:water", true).putString("cadence:water", "MONTHLY").putInt("day:water", 5).commit()
        PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("smart_rules", null, ContentValues().apply {
            put("id", "water"); put("name", "Fictional Water"); put("category", "WATER")
            put("direction", "EXPENSE"); put("preset", "OTHER_RECURRING"); put("planned_amount_minor", 200_000L)
            put("created_at_epoch_ms", 1L); put("updated_at_epoch_ms", 1L)
        })
        // December's water, then January's a day before the month ends (times in Kenya).
        payment("early-1", Instant.parse("2026-12-05T09:00:00Z").toEpochMilli(), 200_000L)
        payment("early-2", Instant.parse("2026-12-31T09:00:00Z").toEpochMilli(), 200_000L)
        val january = Instant.parse("2027-01-01T09:00:00Z").toEpochMilli()
        val bill = BillSchedules(app).list(january).single()
        assertEquals(0L, bill.remainingMinor)
        assertEquals(200_000L, bill.paidMinor)
        // February is still asked for.
        val february = Instant.parse("2027-02-02T09:00:00Z").toEpochMilli()
        assertEquals(200_000L, BillSchedules(app).list(february).single().remainingMinor)
    }

    private fun waterBill() {
        app.getSharedPreferences("bill_schedules", Context.MODE_PRIVATE).edit()
            .putBoolean("bill:water", true).putString("cadence:water", "MONTHLY").putInt("day:water", 5).commit()
        PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("smart_rules", null, ContentValues().apply {
            put("id", "water"); put("name", "Fictional Water"); put("category", "WATER")
            put("counterparty_exact", "Fictional Water")
            put("direction", "EXPENSE"); put("preset", "OTHER_RECURRING"); put("planned_amount_minor", 200_000L)
            put("created_at_epoch_ms", 1L); put("updated_at_epoch_ms", 1L)
        })
    }

    @Test fun markingABillPaidOrNotPaidMovesNoMoney() {
        waterBill()
        val bills = BillSchedules(app)
        val at = Instant.parse("2027-01-03T09:00:00Z").toEpochMilli()
        fun bill() = bills.list(at).single()
        bills.markPaid("water", at)
        assertEquals(0L, bill().remainingMinor)
        bills.markNotPaid(bill(), at)
        assertEquals(200_000L, bill().remainingMinor)
        // Paid twice over: "Not paid" still leaves this month's one to pay.
        bills.markPaid("water", at)
        bills.markPaid("water", at)
        bills.markNotPaid(bill(), at)
        assertEquals(200_000L, bill().remainingMinor)
        assertEquals(0, TransactionStore.get(app).recent().size)
    }

    @Test fun aPaymentToANewNameIsAskedAboutAndThenRemembered() {
        waterBill()
        val bills = BillSchedules(app)
        val at = Instant.parse("2027-01-03T09:00:00Z").toEpochMilli()
        fun send(code: String, name: String, amount: Long, time: Long) {
            PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
                put("transaction_code", code); put("fingerprint", code); put("type", "SEND_MONEY")
                put("amount_minor", amount); put("fee_minor", 0L); put("counterparty", name)
                put("occurred_at_epoch_ms", time); put("received_at_epoch_ms", time); put("created_at_epoch_ms", time)
                put("source_kind", "historical_sms"); put("direction", "EXPENSE"); put("category", "OTHER")
                put("review_state", "AUTO_CLASSIFIED")
            })
        }
        send("far", "Someone Else", 900_000L, at - 2000)
        assertNull(bills.question(at))
        send("near", "Example Caretaker", 205_000L, at - 1000)
        val asked = requireNotNull(bills.question(at))
        assertEquals("Example Caretaker", asked.payee)
        bills.answer(asked, true)
        assertNull(bills.question(at))
        assertEquals(0L, bills.list(at).single().remainingMinor)
        // Next month the same name pays the bill without being asked about.
        val february = Instant.parse("2027-02-03T09:00:00Z").toEpochMilli()
        send("again", "Example Caretaker", 200_000L, february - 1000)
        assertNull(bills.question(february))
        assertEquals(0L, bills.list(february).single().remainingMinor)
    }

    @Test fun sayingNoStopsTheQuestionForThatPayment() {
        waterBill()
        val bills = BillSchedules(app)
        val at = Instant.parse("2027-01-03T09:00:00Z").toEpochMilli()
        PesaTrackDatabase.get(app).writableDatabase.execSQL("INSERT INTO transactions (transaction_code, fingerprint, type, amount_minor, fee_minor, counterparty, occurred_at_epoch_ms, received_at_epoch_ms, created_at_epoch_ms, source_kind, direction, category, review_state) VALUES ('n', 'n', 'SEND_MONEY', 200000, 0, 'Example Friend', ${at - 1000}, ${at - 1000}, ${at - 1000}, 'historical_sms', 'EXPENSE', 'OTHER', 'AUTO_CLASSIFIED')")
        bills.answer(requireNotNull(bills.question(at)), false)
        assertNull(bills.question(at))
        assertEquals(200_000L, bills.list(at).single().remainingMinor)
    }

    private fun payment(code: String, at: Long, amount: Long) {
        PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", code); put("fingerprint", code); put("type", "PAY_BILL")
            put("amount_minor", amount); put("fee_minor", 0L); put("counterparty", "Fictional Water")
            put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at); put("created_at_epoch_ms", at)
            put("source_kind", "historical_sms"); put("direction", "EXPENSE"); put("category", "WATER")
            put("review_state", "USER_CLASSIFIED"); put("rule_id", "water")
        })
    }
}
