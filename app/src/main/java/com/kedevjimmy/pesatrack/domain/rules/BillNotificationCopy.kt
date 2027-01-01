package com.kedevjimmy.pesatrack.domain.rules

import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import java.util.Locale
import java.util.Calendar

/** Display-only copy: never changes the user's rule, category or ledger. */
object BillNotificationCopy {
    fun badge(category: TransactionCategory): String = when (category) {
        TransactionCategory.OTHER, TransactionCategory.UNCATEGORIZED -> "BILL"
        else -> category.name.replace('_', ' ')
    }

    fun description(category: TransactionCategory, late: Boolean = false): String = when {
        late -> "No payment seen yet. If you paid another way, mark it as paid."
        category == TransactionCategory.RENT -> "Your scheduled rent is coming up."
        else -> "Your scheduled bill is coming up."
    }

    fun headline(category: TransactionCategory, late: Boolean = false): String =
        badge(category).lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) } +
            if (late) " not paid yet?" else " due soon"

    /** Calendar days, not 24-hour blocks, so tomorrow is not labelled today. */
    fun dueLabel(nowEpochMs: Long, dueEpochMs: Long): String {
        val today = Calendar.getInstance(LedgerClock.zone).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val due = Calendar.getInstance(LedgerClock.zone).apply {
            timeInMillis = dueEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (due.before(today)) {
            var late = 0
            while (due.before(today) && late < 31) { due.add(Calendar.DAY_OF_MONTH, 1); late++ }
            return if (late == 1) "Was due yesterday" else "Was due $late days ago"
        }
        var days = 0
        while (today.before(due) && days < 31) {
            today.add(Calendar.DAY_OF_MONTH, 1)
            days++
        }
        return when (days) {
            0 -> "Due today"
            1 -> "Due tomorrow"
            else -> "Due in $days days"
        }
    }

    fun merchant(displayLabel: String?, name: String): String {
        val raw = (displayLabel?.takeIf { it.isNotBlank() } ?: name)
            .replace(Regex("(^|\\s+)for account\\b.*$", RegexOption.IGNORE_CASE), "")
            .trim().trimEnd('.', '…', '-', ' ')
        if (raw.isEmpty()) return "Scheduled bill"
        if (raw.any { it.isLetter() } && raw.filter { it.isLetter() }.all { it.isUpperCase() }) {
            return raw.lowercase(Locale.ROOT).split(Regex("\\s+"))
                .joinToString(" ") { it.replaceFirstChar { char -> char.titlecase(Locale.ROOT) } }
        }
        return raw
    }
}
