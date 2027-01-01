package com.kedevjimmy.pesatrack.domain.payroll

import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.rules.SalaryExpectationPolicy
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Puts a payslip beside the salary that came in. It only compares; a payslip never adds or changes money. */
object PayslipMatchPolicy {
    /** The month a salary is for, as yyyy-MM: the month its payday range starts in, or its own month when no range is set. */
    fun salaryMonth(receivedAtMs: Long, startDay: Int?, endDay: Int?): String {
        val from = SalaryExpectationPolicy.windowOf(receivedAtMs, startDay, endDay)?.startEpochMs ?: receivedAtMs
        val day = calendar(from)
        return String.format(Locale.US, "%04d-%02d", day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1)
    }

    /** The 1st of a yyyy-MM month in Kenya. Null when it is not a month. */
    fun monthStart(period: String): Long? {
        val (year, month) = period.split('-').mapNotNull(String::toIntOrNull).takeIf { it.size == 2 && it[1] in 1..12 } ?: return null
        return calendar(0L).apply { clear(); set(year, month - 1, 1) }.timeInMillis
    }

    /**
     * The salary for the payslip's month. Some employers pay early in the next month, so the same amount
     * arriving by the 10th also counts when the month itself has no such payment.
     */
    fun <T> received(
        period: String, netMinor: Long, salaries: List<T>, startDay: Int?, endDay: Int?,
        receivedAtMs: (T) -> Long, amountMinor: (T) -> Long
    ): T? {
        val start = monthStart(period) ?: return null
        val end = calendar(start).apply { add(Calendar.MONTH, 1) }.timeInMillis + TimeUnit.DAYS.toMillis(10)
        val (own, others) = salaries.partition { salaryMonth(receivedAtMs(it), startDay, endDay) == period }
        return own.firstOrNull { amountMinor(it) == netMinor }
            ?: others.firstOrNull { amountMinor(it) == netMinor && receivedAtMs(it) in start until end }.takeIf { own.isEmpty() }
            ?: own.maxByOrNull(amountMinor)
    }

    private fun calendar(at: Long) = Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = at }
}
