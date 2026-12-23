package com.kedevjimmy.pesatrack.domain.rules

import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Everything promised out of the everyday accounts, plus the payday the person confirmed. */
data class MoneyLeftCommitments(
    val bills: List<SalaryForecastBill> = emptyList(),
    /** Unpaid planned costs of this pay cycle that have no due date, such as rent. */
    val undatedMinor: List<Long> = emptyList(),
    val setAsideMinor: Long = 0L,
    val confirmedPaydayEpochMs: Long? = null,
    /** Last month's bills due from this day on stay reserved until they are paid. */
    val cycleStartEpochMs: Long? = null
)

/** Where known: [leftMinor] - [shortfallMinor] = [everydayMinor] - [billsMinor] - [setAsideMinor]. */
internal data class MoneyLeft(
    val leftMinor: Long?,
    val shortfallMinor: Long,
    val everydayMinor: Long?,
    val billsMinor: Long?,
    val setAsideMinor: Long,
    val daysToPayday: Int?,
    val perDayMinor: Long?,
    val accounts: PlanSpendableBalance,
    /** The bills with a date inside [billsMinor], soonest first. Costs without a date are only in the total. */
    val dueBills: List<SalaryForecastCommitment> = emptyList()
) {
    val partial: Boolean get() = leftMinor != null && accounts.spendablePartial
    /** An exact gap is only known when no everyday balance was left out. */
    val statedShortfallMinor: Long? get() = shortfallMinor.takeIf { it > 0L && !partial }
    val partialShort: Boolean get() = partial && shortfallMinor > 0L
    val needsReview: Boolean get() = leftMinor == null || shortfallMinor > 0L || accounts.needsReview
}

/**
 * The one "money left" figure (owner decision, 22 December 2026): money in everyday accounts now,
 * minus bills due before payday, minus money set aside. Per day divides it by the days to the
 * confirmed payday. Without a current confirmed payday, this month's unpaid bills are reserved
 * and no daily amount is given.
 */
internal object MoneyLeftPolicy {
    private val dayMs = TimeUnit.DAYS.toMillis(1)

    fun calculate(
        accounts: List<PlanSpendableAccount>, commitments: MoneyLeftCommitments, nowEpochMs: Long
    ): MoneyLeft {
        val balances = PlanSpendableBalancePolicy.calculate(accounts, 0L, nowEpochMs)
        val payday = commitments.confirmedPaydayEpochMs?.takeIf { isCurrent(it, nowEpochMs) }
        val dueBills = dueBills(commitments, payday, nowEpochMs)
        val bills = if (dueBills == null || commitments.undatedMinor.any { it < 0L }) null else CheckedMoney.orNull {
            CheckedMoney.sum((dueBills.map { it.amountMinor } + commitments.undatedMinor).asSequence())
        }
        val everyday = balances.freshLiquidMinor
        val net = if (everyday == null || bills == null || commitments.setAsideMinor < 0L) null
            else CheckedMoney.orNull {
                CheckedMoney.total(everyday, CheckedMoney.negate(bills),
                    CheckedMoney.negate(commitments.setAsideMinor))
            }
        val split = net?.let(PlanningAvailabilityPolicy::from)
        val days = payday?.let { (dayIndex(it) - dayIndex(nowEpochMs)).toInt() }
        return MoneyLeft(
            leftMinor = split?.availableMinor,
            shortfallMinor = split?.shortfallMinor ?: 0L,
            everydayMinor = everyday,
            billsMinor = bills,
            setAsideMinor = commitments.setAsideMinor,
            daysToPayday = days,
            // On payday itself the whole amount is for today.
            perDayMinor = if (split == null || days == null) null
                else split.availableMinor / maxOf(1, days),
            accounts = balances,
            dueBills = dueBills.orEmpty()
        )
    }

    private fun isCurrent(payday: Long, now: Long): Boolean =
        dayIndex(payday) >= dayIndex(now) && maxOf(payday, now).let {
            SalaryForecastPolicy.paydayWindowProblem(it, it, now) == null
        }

    private fun dueBills(commitments: MoneyLeftCommitments, payday: Long?, now: Long): List<SalaryForecastCommitment>? {
        val month = Calendar.getInstance(LedgerClock.zone).apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        // Starting from the 1st keeps overdue bills in, with their real due dates.
        val monthStart = month.timeInMillis
        val lastMonthStart = (month.clone() as Calendar).apply { add(Calendar.MONTH, -1) }.timeInMillis
        val until = payday?.let(::dayStart) ?: month.apply { add(Calendar.MONTH, 1) }.timeInMillis
        val cycleDay = commitments.cycleStartEpochMs?.let(::dayStart) ?: monthStart
        return try {
            commitments.bills.flatMap { bill ->
                val lastMonth = SalaryForecastBillPolicy.occurrences(
                    bill.copy(paidMinorThisMonth = bill.paidMinorLastMonth),
                    lastMonthStart, monthStart - 1L, LedgerClock.zone
                ).filter { it.dueEpochMs?.let { due -> due >= cycleDay } == true }
                val overdue = CheckedMoney.sum(lastMonth.asSequence().map { it.amountMinor })
                // Money paid this month settles last month's bill first.
                val late = minOf(overdue, bill.paidMinorThisMonth.coerceAtLeast(0L))
                val unpaid = if (overdue > late) listOf(lastMonth.first().copy(amountMinor = overdue - late)) else emptyList()
                unpaid + SalaryForecastBillPolicy.occurrences(
                    bill.copy(paidMinorThisMonth = bill.paidMinorThisMonth - late),
                    monthStart, until - 1L, LedgerClock.zone
                )
            }.sortedBy { it.dueEpochMs }
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun offset(at: Long): Long = LedgerClock.zone.getOffset(at).toLong()
    private fun dayIndex(at: Long): Long = Math.floorDiv(at + offset(at), dayMs)
    private fun dayStart(at: Long): Long = dayIndex(at) * dayMs - offset(at)
}
