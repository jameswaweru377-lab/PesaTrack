package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.PeriodSpending
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import java.util.Calendar

/** The days behind Home's figures, ending today. */
internal const val HOME_DAYS = 7

/**
 * One day on Home. [spentMinor] follows the month total: spending after refunds, plus fees.
 * It is null when the day cannot be added up. [allCounted] means [rows] and fees add up to it.
 */
internal data class HomeDay(
    val startMs: Long, val spentMinor: Long?, val feesMinor: Long,
    val rows: List<StoredTransaction>, val allCounted: Boolean
)

/** Nairobi midnights: one per day, then the end of today. */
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

/** The middle one of the days with spending, so one rent day does not make every other day look cheap. */
internal fun homeUsualDay(days: List<HomeDay>): Long? = middleDay(days.mapNotNull { it.spentMinor }.filter { it > 0L }.sorted())
private fun middleDay(sorted: List<Long>): Long? = sorted.getOrNull((sorted.size - 1) / 2)
