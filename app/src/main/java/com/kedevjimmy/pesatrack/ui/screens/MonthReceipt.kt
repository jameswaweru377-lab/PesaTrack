package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.ActivitySummary
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.isLivingExpense
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import java.util.Calendar

/** One month as a shop receipt. [lines] and [feesMinor] always add up to [outMinor]; a null total is unknown. */
internal data class MonthReceipt(
    val monthMs: Long, val finished: Boolean, val incomeMinor: Long, val lines: List<Pair<String, Long>>, val feesMinor: Long,
    val outMinor: Long?, val leftMinor: Long?, val biggestDayMs: Long?, val oftenName: String?, val oftenCount: Int
)

private const val RECEIPT_GROUPS = 5

/** [days] follow Home's daily totals. [rows] are the month's trusted payments. */
internal fun monthReceipt(
    monthMs: Long, finished: Boolean, summary: ActivitySummary, spending: List<Pair<String, Long>>, rows: List<StoredTransaction>,
    days: List<HomeDay>, other: String, refunds: String
): MonthReceipt {
    val groups = spending.filter { it.second > 0L }.sortedByDescending { it.second }
    val rest = groups.drop(RECEIPT_GROUPS).asSequence().map { it.second }
    // Groups stop at zero when refunds are larger, so the slip says how much came back instead of not adding up.
    val gap = CheckedMoney.orNull { CheckedMoney.subtract(summary.spentMinor, CheckedMoney.sum(groups.asSequence().map { it.second })) }
    val extra = CheckedMoney.orNull { CheckedMoney.add(CheckedMoney.sum(rest), (gap ?: 0L).coerceAtLeast(0L)) } ?: 0L
    val lines = groups.take(RECEIPT_GROUPS) + listOfNotNull((other to extra).takeIf { extra > 0L }, (refunds to (gap ?: 0L)).takeIf { (gap ?: 0L) < 0L })
    val out = RecordedOutflowPolicy.available(summary.spentMinor, summary.feesMinor)
    val often = rows.filter { it.isLivingExpense() && !it.counterparty.isNullOrBlank() }
        .groupBy { it.counterparty.orEmpty().trim().lowercase() }.values.sortedByDescending { it.size }
    val winner = often.firstOrNull()?.takeIf { it.size > 1 && it.size > (often.getOrNull(1)?.size ?: 0) }
    return MonthReceipt(monthMs, finished, summary.incomeMinor, lines, summary.feesMinor, out,
        out?.let { CheckedMoney.orNull { CheckedMoney.subtract(summary.incomeMinor, it) } },
        days.takeIf { all -> all.all { it.spentMinor != null } }?.maxByOrNull { it.spentMinor ?: 0L }?.takeIf { (it.spentMinor ?: 0L) > 0L }?.startMs,
        winner?.first()?.counterparty?.trim(), winner?.size ?: 0)
}

private fun monthStart(atMs: Long, plus: Int): Calendar = Calendar.getInstance(LedgerClock.zone).apply {
    timeInMillis = atMs
    set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    add(Calendar.MONTH, plus)
}

/** This month first, then the eleven before it. */
internal fun monthsForReceipts(nowMs: Long): List<Long> = List(12) { monthStart(nowMs, -it).timeInMillis }

private val SWAHILI_MONTHS = listOf("Januari", "Februari", "Machi", "Aprili", "Mei", "Juni", "Julai", "Agosti", "Septemba", "Oktoba", "Novemba", "Desemba")

internal fun swahiliMonth(atMs: Long, plus: Int = 0): String = SWAHILI_MONTHS[monthStart(atMs, plus).get(Calendar.MONTH)]

/** Read only. The month's figures are the ones Reports shows. */
internal fun readMonthReceipt(context: Context, monthMs: Long, other: String, refunds: String, nowMs: Long = System.currentTimeMillis()): MonthReceipt =
    synchronized(CanonicalStoreLock.monitor) {
        val data = ReportsInsightsReader(context).load(ReportPeriod.MONTH, monthMs)
        val store = TransactionStore.get(context)
        val shares = PersonalReceivableStore(context).linkedShares()
        val next = monthStart(monthMs, 1).timeInMillis
        val day = monthStart(monthMs, 0)
        val starts = generateSequence(day.timeInMillis) { day.add(Calendar.DAY_OF_YEAR, 1); day.timeInMillis }.takeWhile { it <= next }.toList()
        val rows = data.current.trustedTransactions
        val days = homeDays(rows, starts, store::trustedRefundOriginal, { shares[it]?.lentMinor ?: 0L }, DebtStore.get(context)::sumFeesBetween)
        monthReceipt(starts.first(), next <= nowMs, data.current.summary, data.spending, rows, days, other, refunds)
    }
