package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.PeriodSpending
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import java.util.Calendar

/** Jars on Home, ending today. */
internal const val HOME_DAYS = 7

/**
 * One day on Home. [spentMinor] follows the month total: spending after refunds, plus fees.
 * It is null when the day cannot be added up. [allCounted] means [rows] and fees add up to it.
 */
internal data class HomeDay(
    val startMs: Long, val spentMinor: Long?, val feesMinor: Long,
    val rows: List<StoredTransaction>, val allCounted: Boolean
)

/** Nairobi midnights: one per jar, then the end of today. */
internal fun homeDayStarts(nowMs: Long): List<Long> {
    val day = Calendar.getInstance(LedgerClock.zone).apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, 1 - HOME_DAYS)
    }
    return List(HOME_DAYS + 1) { day.timeInMillis.also { day.add(Calendar.DAY_OF_YEAR, 1) } }
}

/** [rows] are trusted ledger rows. [otherFees] adds fees kept outside them, such as Fuliza fees. */
internal fun homeDays(
    rows: List<StoredTransaction>, starts: List<Long>, original: (Long) -> StoredTransaction?,
    lentShare: (Long) -> Long, otherFees: (Long, Long) -> Long
): List<HomeDay> = starts.zipWithNext { from, until ->
    val today = rows.filter { it.occurredAtEpochMs in from until until }
        .sortedByDescending { it.occurredAtEpochMs }
    val fees = CheckedMoney.orNull {
        CheckedMoney.add(CheckedMoney.sum(today.asSequence().map { it.feeMinor }), otherFees(from, until))
    }
    val spent = fees?.let {
        val spending = try { PeriodSpending.from(today, original, lentShare) } catch (_: ArithmeticException) { null }
        spending?.let { RecordedOutflowPolicy.available(it.expenses, fees) }
    }
    val listed = fees?.let {
        CheckedMoney.orNull { CheckedMoney.add(CheckedMoney.sum(today.asSequence().map { it.amountMinor }), fees) }
    }
    HomeDay(from, spent, fees ?: 0L, today, spent != null && listed == spent)
}

/** All the days added up; null when one of them cannot be. */
internal fun homeWeekSpent(days: List<HomeDay>): Long? {
    val week = days.map { it.spentMinor ?: return null }
    return CheckedMoney.orNull { CheckedMoney.sum(week.asSequence()) }
}

/**
 * The next payday and the days left to it. A confirmed payday comes with its days. Without one, the usual
 * [salaryDay] gives an expected date and no count, because nobody has confirmed it.
 */
internal fun homePayday(confirmedMs: Long?, daysToPayday: Int?, salaryDay: Int?, nowMs: Long): Pair<Long, Int?>? {
    if (confirmedMs != null && daysToPayday != null) return confirmedMs to daysToPayday
    if (salaryDay == null) return null
    val today = Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = nowMs }
    fun inMonth(ahead: Int) = (today.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, ahead)
        set(Calendar.DAY_OF_MONTH, salaryDay.coerceIn(1, getActualMaximum(Calendar.DAY_OF_MONTH)))
    }
    val next = inMonth(0).takeIf { it.get(Calendar.DAY_OF_MONTH) >= today.get(Calendar.DAY_OF_MONTH) } ?: inMonth(1)
    return next.timeInMillis to null
}

/** The middle one of the days with spending, so one rent day does not make every other day look cheap. */
internal fun homeUsualDay(days: List<HomeDay>): Long? = middleDay(days.mapNotNull { it.spentMinor }.filter { it > 0L }.sorted())
private fun middleDay(sorted: List<Long>): Long? = sorted.getOrNull((sorted.size - 1) / 2)

/** How full a day's jar is. A jar that [spills] stands for more than it can hold. */
internal data class HomeJar(val fill: Float, val spills: Boolean)

private const val TOP_TIMES_MIDDLE_DAY = 3L
private const val HIDDEN_FILL = 0.5f

/**
 * With a daily amount, half a jar is one day's money, so the dotted line crosses every jar at the same height.
 * Without one the days are compared with each other: a jar holds three times the middle spending day,
 * so one rent day does not flatten the rest.
 */
internal fun homeJars(values: List<Long?>, dailyMinor: Long?, hidden: Boolean): List<HomeJar> {
    if (hidden) return List(values.size) { HomeJar(HIDDEN_FILL, false) }
    val spent = values.filterNotNull().filter { it > 0L }.sorted()
    if (spent.isEmpty()) return List(values.size) { HomeJar(0f, false) }
    fun times(amount: Long, by: Long) = amount.coerceAtMost(Long.MAX_VALUE / by) * by
    val top = if (dailyMinor != null) times(dailyMinor, 2L)
        else minOf(spent.last(), times(middleDay(spent)!!, TOP_TIMES_MIDDLE_DAY))
    return values.map { value ->
        val amount = value ?: 0L
        HomeJar((amount.toDouble() / top).toFloat().coerceIn(0f, 1f), amount > top)
    }
}
