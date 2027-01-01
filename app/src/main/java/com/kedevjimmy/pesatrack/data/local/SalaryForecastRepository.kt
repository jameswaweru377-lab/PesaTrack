package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.rules.ExpectedPayWindow
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftCommitments
import com.kedevjimmy.pesatrack.domain.rules.SalaryBalanceValidityPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalaryExpectationPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastBill
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastBillCadence
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastBillPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastFacts
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastResult
import com.kedevjimmy.pesatrack.domain.rules.SalaryReminderPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalarySpendingCycle
import com.kedevjimmy.pesatrack.planning.BillCadence
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.planning.ScheduledBill
import java.util.concurrent.TimeUnit

data class SalaryForecastConfirmation(val dateEpochMs: Long, val amountMinor: Long)

data class SalaryForecastRead(
    val result: SalaryForecastResult,
    val confirmation: SalaryForecastConfirmation?,
    val balanceSource: String,
    val allowsBlankBalance: Boolean,
    val hasActiveDebt: Boolean,
    val confirmedDebtDueMinor: Long?,
    /** An observation or manual confirmation that passed the freshness and ownership policy. */
    val hasFreshSpendableBalance: Boolean = false,
    /** True only for a stored payday that passes the same 45-day/date policy as the forecast. */
    val confirmedPaydayIsCurrent: Boolean = false
)

/** Read-only evidence adapter; user forecast preferences never create salary or ledger entries. */
class SalaryForecastRepository(context: Context) {
    private val appContext = context.applicationContext
    private val database = PesaTrackDatabase.get(appContext)
    private val prefs = appContext.getSharedPreferences("salary_forecast_inputs", Context.MODE_PRIVATE)

    fun read(
        snapshot: PayCycleSnapshot,
        nowEpochMs: Long = System.currentTimeMillis()
    ): SalaryForecastRead {
        val currentStart = snapshot.cycle?.startTransactionId
        val matchingCycle = prefs.getLong("next_cycle_start", -1L) == (currentStart ?: -1L)
        val confirmation = if (matchingCycle) storedConfirmation() else null
        val rules = RuleStore.get(appContext).listRules(enabledOnly = true)
            .filter { it.startsPayCycle }
        val expected = rules.singleOrNull()?.let { rule ->
            snapshot.cycle?.let { cycle ->
                SalaryExpectationPolicy.nextWindow(
                    cycle.startEpochMs, rule.payWindowStartDay, rule.payWindowEndDay
                )
            }
        }
        val manual = confirmedBalance(nowEpochMs, currentStart, matchingCycle)
        val debtDue = confirmedDebtDue(nowEpochMs, currentStart, matchingCycle)
        val activeDebt = hasOutstandingDebtWithoutSchedule()
        val direct = observedSpendableBalance(nowEpochMs)
        val balance = manual ?: direct
        val bills = BillSchedules(appContext)
        val scheduled = bills.list(nowEpochMs)
        val paydayEnd = confirmation?.dateEpochMs ?: expected?.endEpochMs ?: nowEpochMs
        val commitments = commitments(snapshot, scheduled, paydayEnd, nowEpochMs) +
            if (activeDebt && debtDue != null) listOf(SalaryForecastCommitment(
                "forecast:debt", "User-confirmed loan/Fuliza repayments due before payday",
                debtDue, null
            )) else emptyList()
        val fixedIds = snapshot.commitments.map { it.ruleId }.toSet() +
            scheduled.map { it.rule.id }.toSet()
        val facts = SalaryForecastFacts(
            nowEpochMs = nowEpochMs,
            confirmedPaydayEpochMs = confirmation?.dateEpochMs,
            confirmedSalaryAmountMinor = confirmation?.amountMinor,
            expectedWindow = expected,
            balanceMinor = balance,
            balanceAsOfEpochMs = when {
                manual != null -> prefs.getLong("balance_confirmed_at", 0L)
                direct != null -> nowEpochMs
                else -> null
            },
            cycles = spendingHistory(fixedIds, nowEpochMs),
            commitments = commitments,
            hasUnscheduledDebt = activeDebt && debtDue == null,
            hasUnscheduledBills = bills.unconfiguredRecurringRules().isNotEmpty(),
            balanceLabel = if (manual != null) "Your confirmed spendable balance" else "Directly observed spendable accounts"
        )
        return SalaryForecastRead(
            result = SalaryForecastPolicy.evaluate(facts),
            confirmation = confirmation,
            balanceSource = when {
                manual != null -> "You confirmed the total across your spendable accounts."
                direct != null -> "All enabled spendable accounts have fresh direct observations."
                else -> "No complete fresh spendable balance is available."
            },
            allowsBlankBalance = direct != null,
            hasActiveDebt = activeDebt,
            confirmedDebtDueMinor = debtDue,
            hasFreshSpendableBalance = balance != null,
            confirmedPaydayIsCurrent = confirmation != null &&
                SalaryForecastPolicy.paydayWindowProblem(
                    confirmation.dateEpochMs, confirmation.dateEpochMs, nowEpochMs
                ) == null
        )
    }

    fun confirm(
        nextPaydayEpochMs: Long,
        expectedAmountMinor: Long,
        spendableBalanceMinor: Long?,
        debtDueBeforePaydayMinor: Long?,
        currentCycleStartId: Long?,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        require(nextPaydayEpochMs >= nowEpochMs - TimeUnit.DAYS.toMillis(1)) {
            "Choose today or a future payday."
        }
        require(nextPaydayEpochMs <= nowEpochMs + TimeUnit.DAYS.toMillis(45)) {
            "Choose a payday within the next 45 days."
        }
        require(expectedAmountMinor > 0L) { "Enter a positive expected salary amount." }
        require(debtDueBeforePaydayMinor == null || debtDueBeforePaydayMinor >= 0L) {
            "Enter a non-negative loan/Fuliza repayment amount."
        }
        val edit = prefs.edit()
            .putLong("next_payday", nextPaydayEpochMs)
            .putLong("next_amount", expectedAmountMinor)
            .putLong("next_cycle_start", currentCycleStartId ?: -1L)
        if (spendableBalanceMinor != null) {
            edit.putLong("balance_minor", spendableBalanceMinor)
                .putLong("balance_confirmed_at", nowEpochMs)
                .putString("balance_ledger_fingerprint", ledgerFingerprint())
        } else {
            edit.remove("balance_minor").remove("balance_confirmed_at")
                .remove("balance_ledger_fingerprint")
        }
        if (debtDueBeforePaydayMinor != null) {
            edit.putLong("debt_due_minor", debtDueBeforePaydayMinor)
                .putLong("debt_confirmed_at", nowEpochMs)
                .putString("debt_ledger_fingerprint", ledgerFingerprint())
        } else {
            edit.remove("debt_due_minor").remove("debt_confirmed_at")
                .remove("debt_ledger_fingerprint")
        }
        edit.apply()
        // Home and Plan show the days and daily amount until this payday.
        LedgerUpdateBus.notifyChanged()
    }

    /** What Home and Plan take off everyday money; planned savings stay a plan until set aside. */
    fun moneyLeftCommitments(
        snapshot: PayCycleSnapshot, bills: List<ScheduledBill>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): MoneyLeftCommitments {
        val matchingCycle = prefs.getLong("next_cycle_start", -1L) ==
            (snapshot.cycle?.startTransactionId ?: -1L)
        val confirmed = if (matchingCycle) storedConfirmation()?.dateEpochMs else null
        val rule = RuleStore.get(appContext).listRules(enabledOnly = true).filter { it.startsPayCycle }.singleOrNull()
        val salary = rule?.let {
            SalaryReminderPolicy.outlook(TransactionStore.get(appContext).latestSalaryReceipt(it.id)?.occurredAtEpochMs,
                it.payWindowStartDay, it.payWindowEndDay, nowEpochMs)
        }
        val paidLastMonth = if (snapshot.cycle == null || bills.isEmpty()) emptyMap()
            else BillSchedules(appContext).paidLastMonth(bills, nowEpochMs)
        return MoneyLeftCommitments(
            bills = bills.map {
                it.toForecastBill().copy(paidMinorLastMonth = paidLastMonth[it.rule.id] ?: 0L)
            },
            undatedMinor = undatedCommitments(snapshot, bills)
                .filter { it.category != TransactionCategory.SAVINGS.name }
                .map { it.remainingMinor } +
                listOf(loanRepaymentsStillDue(matchingCycle)).filter { it > 0L },
            setAsideMinor = snapshot.userProtectedMinor,
            confirmedPaydayEpochMs = confirmed,
            cycleStartEpochMs = snapshot.cycle?.startEpochMs,
            salary = salary,
            byMonth = MoneyPeriod.byMonth(appContext, hasPayday = rule != null || confirmed != null)
        )
    }

    /**
     * The loan and Fuliza amount entered with the payday, less what was repaid since. Unlike the
     * forecast's one-day estimate, it stays reserved until repaid or the next salary arrives.
     */
    private fun loanRepaymentsStillDue(matchingCycle: Boolean): Long {
        var due = if (matchingCycle) prefs.getLong("debt_due_minor", 0L) else 0L
        if (due <= 0L || !hasOutstandingDebtWithoutSchedule()) return 0L
        database.readableDatabase.rawQuery(
            "SELECT amount_minor FROM debt_events WHERE event_type = 'REPAYMENT' AND occurred_at_epoch_ms >= ?",
            arrayOf(prefs.getLong("debt_confirmed_at", 0L).toString())
        ).use { rows ->
            while (rows.moveToNext()) due = (due - rows.getLong(0).coerceAtLeast(0L)).coerceAtLeast(0L)
        }
        return due
    }

    private fun undatedCommitments(
        snapshot: PayCycleSnapshot, bills: List<ScheduledBill>
    ): List<CommitmentProgress> {
        val billRuleIds = bills.map { it.rule.id }.toSet()
        return snapshot.commitments.filter { it.remainingMinor > 0L && it.ruleId !in billRuleIds }
    }

    private fun ScheduledBill.toForecastBill() = SalaryForecastBill(
        id = rule.id,
        name = rule.displayLabel ?: rule.name,
        amountPerOccurrenceMinor = rule.plannedAmountMinor ?: 0L,
        cadence = if (cadence == BillCadence.WEEKLY)
            SalaryForecastBillCadence.WEEKLY else SalaryForecastBillCadence.MONTHLY,
        dayOfMonth = dueDay,
        dayOfWeek = dueDayOfWeek,
        paidMinorThisMonth = paidMinor
    )

    private fun storedConfirmation(): SalaryForecastConfirmation? {
        val date = prefs.getLong("next_payday", 0L)
        val amount = prefs.getLong("next_amount", 0L)
        return if (date > 0L && amount > 0L) SalaryForecastConfirmation(date, amount) else null
    }

    private fun confirmedBalance(now: Long, cycleStart: Long?, matchingCycle: Boolean): Long? {
        if (!matchingCycle || !prefs.contains("balance_minor")) return null
        val confirmedAt = prefs.getLong("balance_confirmed_at", 0L)
        return prefs.getLong("balance_minor", 0L).takeIf {
            SalaryBalanceValidityPolicy.validManualBalance(
                confirmedAtEpochMs = confirmedAt,
                nowEpochMs = now,
                savedCycleStartId = prefs.getLong("next_cycle_start", -1L),
                currentCycleStartId = cycleStart ?: -1L,
                savedLedgerFingerprint = prefs.getString("balance_ledger_fingerprint", "").orEmpty(),
                currentLedgerFingerprint = ledgerFingerprint()
            )
        }
    }

    private fun confirmedDebtDue(now: Long, cycleStart: Long?, matchingCycle: Boolean): Long? {
        if (!matchingCycle || !prefs.contains("debt_due_minor")) return null
        return prefs.getLong("debt_due_minor", -1L).takeIf { it >= 0L &&
            SalaryBalanceValidityPolicy.validManualBalance(
                confirmedAtEpochMs = prefs.getLong("debt_confirmed_at", 0L),
                nowEpochMs = now,
                savedCycleStartId = prefs.getLong("next_cycle_start", -1L),
                currentCycleStartId = cycleStart ?: -1L,
                savedLedgerFingerprint = prefs.getString("debt_ledger_fingerprint", "").orEmpty(),
                currentLedgerFingerprint = ledgerFingerprint()
            )
        }
    }

    private fun observedSpendableBalance(now: Long): Long? {
        val accounts = AccountStore.get(appContext).listAccounts()
        val spendable = PaydaySnapshotStore.get(appContext)
            .currentAccountSnapshots(accounts, now)
            .filter { it.spendability == PaydaySpendability.SPENDABLE }
        if (spendable.isEmpty() || spendable.any {
            it.balanceMinor == null || it.quality != PaydayBalanceQuality.OBSERVED ||
                it.referenceEpochMs == null || now - it.referenceEpochMs !in 0L..TimeUnit.DAYS.toMillis(1)
        }) return null
        return spendable.fold(0L) { sum, row -> Math.addExact(sum, requireNotNull(row.balanceMinor)) }
    }

    private fun spendingHistory(fixedIds: Set<String>, now: Long): List<SalarySpendingCycle> =
        PayCycleStore.get(appContext).listCycles()
            .filter { it.endEpochMs != null && it.endEpochMs <= now }.take(3)
            .map { cycle ->
                val history = TransactionStore.get(appContext).activitySnapshotBetween(
                    cycle.startEpochMs, requireNotNull(cycle.endEpochMs),
                    nowEpochMs = now, performMaintenance = false
                )
                val repayments = repaymentTransactionIds(cycle.startEpochMs, cycle.endEpochMs)
                // Gross variable spending is deliberately conservative: refunds and
                // receivable adjustments must not make the forecast too optimistic.
                val variableSpent = history.trustedTransactions.filter {
                    it.direction == MoneyDirection.EXPENSE.name &&
                        it.ruleId !in fixedIds && it.id !in repayments
                }.fold(0L) { total, row -> Math.addExact(total, row.amountMinor) }
                val variable = Math.addExact(variableSpent, history.summary.feesMinor)
                SalarySpendingCycle(
                    cycle.startEpochMs, cycle.endEpochMs, variable,
                    unreviewedCount = history.summary.needsReviewCount + history.possibleDuplicates.size,
                    variableTransactionCount = history.trustedTransactions.count {
                        it.direction == MoneyDirection.EXPENSE.name &&
                            it.ruleId !in fixedIds && it.id !in repayments
                    }
                )
            }

    private fun commitments(
        snapshot: PayCycleSnapshot,
        bills: List<ScheduledBill>,
        paydayEnd: Long,
        now: Long
    ): List<SalaryForecastCommitment> {
        val planned = undatedCommitments(snapshot, bills)
            .map { SalaryForecastCommitment(it.ruleId, it.name, it.remainingMinor, null) }
        val due = bills.flatMap { bill ->
            SalaryForecastBillPolicy.occurrences(
                bill.toForecastBill(), now, minOf(paydayEnd, now + TimeUnit.DAYS.toMillis(46))
            )
        }
        return planned + due
    }

    private fun repaymentTransactionIds(start: Long, end: Long?): Set<Long> =
        database.readableDatabase.rawQuery(
            """SELECT linked_transaction_id FROM debt_events
               WHERE event_type = 'REPAYMENT' AND linked_transaction_id IS NOT NULL
                 AND occurred_at_epoch_ms >= ? AND occurred_at_epoch_ms < ?""".trimIndent(),
            arrayOf(start.toString(), (end ?: Long.MAX_VALUE).toString())
        ).use { rows -> buildSet { while (rows.moveToNext()) add(rows.getLong(0)) } }

    private fun hasOutstandingDebtWithoutSchedule(): Boolean =
        database.readableDatabase.rawQuery(
            "SELECT 1 FROM debt_accounts WHERE outstanding_minor > 0 LIMIT 1", null
        ).use { it.moveToFirst() } ||
            database.readableDatabase.rawQuery(
                """SELECT fuliza_outstanding_minor FROM transactions
                   WHERE fuliza_outstanding_minor IS NOT NULL
                   ORDER BY occurred_at_epoch_ms DESC, id DESC LIMIT 1""".trimIndent(), null
            ).use { it.moveToFirst() && it.getLong(0) > 0L }

    private fun ledgerFingerprint(): String =
        database.readableDatabase.rawQuery(
            """SELECT (SELECT COUNT(*) FROM transactions),
                      (SELECT COALESCE(MAX(id), 0) FROM transactions),
                      (SELECT COUNT(*) FROM debt_events),
                      (SELECT COALESCE(MAX(id), 0) FROM debt_events)""".trimIndent(), null
        ).use { cursor ->
            if (!cursor.moveToFirst()) "" else (0..3).joinToString(":") { cursor.getLong(it).toString() }
        }
}
