package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.IncomeRecognitionProjection
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.learning.RememberedCategoryMatchPolicy
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import java.util.Calendar

internal enum class StoryPage { COVER, MONEY_IN, MONEY_OUT, BIGGEST, CHAPATI, BUSY_DAY, FEES, SLIP }

internal data class StoryPayment(val name: String?, val amountMinor: Long, val atMs: Long)

/** A month or a year told one fact at a time. The totals are the ones Reports shows; null means it cannot be said for sure. */
internal data class MoneyStory(
    val ofYear: Boolean, val startMs: Long, val finished: Boolean,
    /** The first month with records, when the year starts without any. */
    val recordsFromMs: Long?,
    /** Months without records after the first one that has some. */
    val missingMs: List<Long>,
    val incomeMinor: Long, val incomePlaces: Int, val bestMonth: Pair<Long, Long>?, val outMinor: Long?, val biggest: StoryPayment?,
    val groups: List<Pair<String, Long>>,
    /** Monday to Sunday. */
    val weekdays: List<Long>?,
    val feesMinor: Long,
    /** How many payments were charged a fee, only when those charges are all of [feesMinor]. */
    val feeCount: Int?
) {
    val leftMinor: Long? = outMinor?.let { CheckedMoney.orNull { CheckedMoney.subtract(incomeMinor, it) } }

    /** A page with nothing true to say is left out. A month is short: its slip already has money in and fees. */
    val pages: List<StoryPage> = StoryPage.entries.filter { page -> when (page) {
        StoryPage.COVER, StoryPage.SLIP -> true
        StoryPage.MONEY_IN -> ofYear && incomeMinor > 0L
        StoryPage.MONEY_OUT -> (outMinor ?: 0L) > 0L
        StoryPage.BIGGEST -> biggest != null
        StoryPage.CHAPATI -> groups.isNotEmpty()
        StoryPage.BUSY_DAY -> ofYear && weekdays != null && weekdays.any { it > 0L }
        StoryPage.FEES -> ofYear && feesMinor > 0L
    } }
}

/** Shillings out of every 100, rounded to the nearest. Null when there is no whole to take a share of. */
internal fun perHundred(partMinor: Long, wholeMinor: Long): Int? =
    if (wholeMinor <= 0L || partMinor < 0L) null else java.math.BigDecimal.valueOf(partMinor).multiply(java.math.BigDecimal.valueOf(100L))
        .divide(java.math.BigDecimal.valueOf(wholeMinor), 0, java.math.RoundingMode.HALF_UP).toInt()

/** Where records start, and the finished months after that which have none. */
internal fun storyGaps(months: List<ReportMonth>): Pair<Long?, List<Long>> {
    val first = months.indexOfFirst { it.totalMinor != null }
    if (first < 0) return null to emptyList()
    return months[first].startMs.takeIf { first > 0 } to months.drop(first).filter { it.finished && it.totalMinor == null }.map { it.startMs }
}

/** What went out on each day of the week, Monday first. One day that cannot be added up makes the whole answer unknown. */
internal fun weekdayTotals(days: List<HomeDay>): List<Long>? {
    val totals = LongArray(7)
    days.forEach { day ->
        val spent = day.spentMinor ?: return null
        val at = (Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = day.startMs }.get(Calendar.DAY_OF_WEEK) + 5) % 7
        totals[at] = CheckedMoney.orNull { CheckedMoney.add(totals[at], spent) } ?: return null
    }
    return totals.toList()
}

/** Read only. */
internal fun readMoneyStory(context: Context, ofYear: Boolean, atMs: Long): MoneyStory = synchronized(CanonicalStoreLock.monitor) {
    val data = ReportsInsightsReader(context).load(if (ofYear) ReportPeriod.YEAR else ReportPeriod.MONTH, atMs)
    val store = TransactionStore.get(context)
    val shares = PersonalReceivableStore(context).linkedShares()
    val rows = data.current.trustedTransactions
    val income = rows.filter { IncomeRecognitionProjection.confirmedIncomeMinor(listOf(it), data.current.confirmedOwnedAccountIds) { id -> shares[id]?.repaidMinor ?: 0L } > 0L }
    val biggest = data.reviewCandidates.filter { it.isExpense && !it.isRefund }.maxByOrNull { it.amountMinor }?.takeIf { it.amountMinor > 0L }
    val weekdays = if (!ofYear) null else {
        val day = Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = data.range.startEpochMs }
        val starts = generateSequence(day.timeInMillis) { day.add(Calendar.DAY_OF_YEAR, 1); day.timeInMillis }
            .takeWhile { it < data.comparisonWindow.endExclusive }.toList() + data.comparisonWindow.endExclusive
        weekdayTotals(homeDays(rows, starts, store::trustedRefundOriginal, { shares[it]?.lentMinor ?: 0L }, DebtStore.get(context)::sumFeesBetween))
    }
    val charged = rows.filter { it.feeMinor > 0L }
    val fees = data.current.summary.feesMinor
    val gaps = storyGaps(data.months)
    MoneyStory(ofYear, data.range.startEpochMs, !data.comparisonWindow.partial, gaps.first, gaps.second, data.current.summary.incomeMinor,
        income.map { RememberedCategoryMatchPolicy.key(it.counterparty, it.counterpartyPhone) ?: "id:${it.id}" }.distinct().size,
        data.months.filter { it.incomeMinor > 0L }.takeIf { it.size > 1 }?.maxByOrNull { it.incomeMinor }?.let { it.startMs to it.incomeMinor },
        data.totalWithFees, biggest?.let { StoryPayment((it.title ?: it.counterparty)?.trim()?.takeIf(String::isNotEmpty), it.amountMinor, it.atMs) },
        data.spending.filter { it.second > 0L }, weekdays, fees,
        charged.size.takeIf { it > 0 && CheckedMoney.orNull { CheckedMoney.sum(charged.asSequence().map { row -> row.feeMinor }) } == fees })
}
