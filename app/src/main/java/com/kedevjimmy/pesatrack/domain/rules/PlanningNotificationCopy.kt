package com.kedevjimmy.pesatrack.domain.rules

import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat

/** Display-only copy sourced from existing trusted Plan progress. */
object PlanningNotificationCopy {
    fun budgetHeadline(name: String, level: String): String {
        val label = name.trim().ifBlank { "Your" }
        val withBudget = if (label.endsWith("budget", ignoreCase = true)) label else "$label budget"
        return if (level == "over") "$withBudget limit reached" else "$withBudget almost full"
    }

    fun budgetUsage(spentMinor: Long, limitMinor: Long): String =
        "${KesMoneyFormat.amount(spentMinor)} of ${KesMoneyFormat.amount(limitMinor)} used"
}
