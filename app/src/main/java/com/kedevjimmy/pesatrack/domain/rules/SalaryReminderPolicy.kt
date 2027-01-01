package com.kedevjimmy.pesatrack.domain.rules

import java.util.Calendar
import java.util.TimeZone

enum class SalaryStage { WAITING, DUE, LATE }

/** The payday to look at now: the one coming, the one that is open, or the one that passed with nothing. */
data class SalaryOutlook(val window: ExpectedPayWindow, val stage: SalaryStage)

/** A missing message is uncertainty, never evidence that someone was not paid. */
object SalaryReminderPolicy {
    /** The latest window that has begun since the last salary. Null while the next one has not begun. */
    fun dueWindow(lastSalaryEpochMs: Long?, startDay: Int?, endDay: Int?, now: Long,
                  timeZone: TimeZone = LedgerClock.zone): ExpectedPayWindow? {
        if (lastSalaryEpochMs != null && lastSalaryEpochMs > now) return null
        val anchor = lastSalaryEpochMs ?: Calendar.getInstance(timeZone).apply {
            timeInMillis = now
            add(Calendar.MONTH, -2)
        }.timeInMillis
        var window = SalaryExpectationPolicy.nextWindow(anchor, startDay, endDay, timeZone) ?: return null
        var due: ExpectedPayWindow? = null
        // Advance old schedules to the most recent window, without posting a backlog.
        repeat(2400) {
            if (now < window.startEpochMs) return due
            due = window
            window = SalaryExpectationPolicy.nextWindow(window.endEpochMs, startDay, endDay, timeZone)
                ?: return due
        }
        return due
    }

    /** Someone who never recorded a salary is not late; they wait for the next payday. */
    fun outlook(lastSalaryEpochMs: Long?, startDay: Int?, endDay: Int?, now: Long,
                timeZone: TimeZone = LedgerClock.zone): SalaryOutlook? {
        val due = dueWindow(lastSalaryEpochMs, startDay, endDay, now, timeZone)
        if (due != null && now <= due.endEpochMs) return SalaryOutlook(due, SalaryStage.DUE)
        if (due != null && lastSalaryEpochMs != null) return SalaryOutlook(due, SalaryStage.LATE)
        val from = due?.endEpochMs ?: lastSalaryEpochMs ?: now
        return SalaryExpectationPolicy.nextWindow(from, startDay, endDay, timeZone)?.let { SalaryOutlook(it, SalaryStage.WAITING) }
    }
}
