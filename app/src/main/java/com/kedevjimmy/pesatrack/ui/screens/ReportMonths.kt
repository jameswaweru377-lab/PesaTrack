package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.domain.model.CheckedMoney

/** One month in a 6 month or 1 year report. [totalMinor] counts fees, like the figure at the top; null means there are no records to add up. */
internal data class ReportMonth(val startMs: Long, val label: String, val totalMinor: Long?, val biggest: String?, val finished: Boolean, val incomeMinor: Long = 0L)

/** The average of finished months that have records. One month is not enough to call anything usual. */
internal fun usualMonth(months: List<ReportMonth>): Long? {
    val totals = months.filter { it.finished }.mapNotNull { it.totalMinor }
    return if (totals.size < 2) null else CheckedMoney.orNull { CheckedMoney.sum(totals.asSequence()) }?.div(totals.size)
}

/** How a month compares with the one before it. A month still running, or one without records, is not compared. */
internal fun monthChange(months: List<ReportMonth>, index: Int): Long? {
    val month = months[index]
    val now = month.totalMinor
    val before = months.getOrNull(index - 1)?.totalMinor
    return if (!month.finished || now == null || before == null) null else CheckedMoney.orNull { CheckedMoney.subtract(now, before) }
}
