package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.BudgetReadRepository
import com.kedevjimmy.pesatrack.data.local.BudgetStore
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.FlexibleBudgetRepository
import com.kedevjimmy.pesatrack.domain.everyday.BudgetCadence
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.KesMoneyInput
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock

/** One group in the three-step budget. [savedMinor] is the limit it already has. */
internal data class BudgetPlanGroup(val id: String, val name: String, val lastMonthMinor: Long, val savedMinor: Long?)

internal data class BudgetPlanStart(
    val lastIncomeMinor: Long?, val usualIncomeMinor: Long?, val groups: List<BudgetPlanGroup>,
    /** Limits that follow a week or a pay period. A month's share does not fit them, so they are left as they are. */
    val ownPeriod: List<String>
) {
    /** Where the sliders begin: the limit a group has, or what it took last month. */
    fun firstShares(): Map<String, Long> = groups.filter { it.savedMinor != null || it.lastMonthMinor > 0L }
        .associate { it.id to (it.savedMinor ?: it.lastMonthMinor) }
}

/** What is left of [incomeMinor], below zero when more was shared than comes in. Null when it cannot be added up. */
internal fun leftToShare(incomeMinor: Long, shares: Map<String, Long>): Long? =
    CheckedMoney.orNull { CheckedMoney.subtract(incomeMinor, CheckedMoney.sum(shares.values.asSequence())) }

private const val SMALL_INCOME = 20_000_00L

/** A slider moves by 100 bob, or by 500 when more comes in, so it can stop on a round figure. */
internal fun shareStep(incomeMinor: Long): Long = if (incomeMinor < SMALL_INCOME) 100_00L else 500_00L

/** The round figure nearest to where the slider stopped. A group that has a limit is never slid down to none. */
internal fun roundShare(minor: Long, stepMinor: Long, hasLimit: Boolean): Long =
    ((minor.coerceAtLeast(0L) + stepMinor / 2) / stepMinor * stepMinor).coerceAtLeast(if (hasLimit) stepMinor else 0L)

/** Whole shillings typed on the page's own keys. A key that would make the number too long does nothing. */
internal fun typeShillings(minor: Long, key: String): Long {
    val shown = KesMoneyFormat.number(minor).substringBefore('.').replace(",", "")
    val typed = (if (key == ERASE) shown.dropLast(1) else shown + key).trimStart('0').ifEmpty { "0" }
    return if (typed.length > 9) minor else KesMoneyInput.parse(typed) ?: minor
}

internal const val ERASE = "erase"

/** Read only. */
internal fun readBudgetPlan(context: Context): BudgetPlanStart {
    val reads = BudgetReadRepository(context)
    // The same Kenyan months as the spending below, or a phone on another zone would mix two months.
    val months = ReportsInsightsReader(context).load(ReportPeriod.SIX_MONTHS, System.currentTimeMillis(), LedgerClock.zone).months
    val income = months.filter { it.finished }.map { it.incomeMinor }
    val earned = income.filter { it > 0L }
    val last = reads.monthSpending(1)
    val saved = BudgetStore.get(context).list().associateBy { it.categoryId }
    val periods = FlexibleBudgetRepository(context)
    val (monthly, own) = CategoryStore.get(context).budgetCategories().partition { it.id !in saved || periods.options(it.id).cadence == BudgetCadence.MONTHLY }
    return BudgetPlanStart(
        income.lastOrNull()?.takeIf { it > 0L },
        // One month is not enough to call anything usual.
        if (earned.size < 2) null else CheckedMoney.orNull { CheckedMoney.sum(earned.asSequence()) }?.div(earned.size),
        monthly.map { BudgetPlanGroup(it.id, it.label, last[it.id] ?: 0L, saved[it.id]?.baseLimitMinor) }
            .sortedByDescending { it.savedMinor ?: it.lastMonthMinor },
        own.map { it.label })
}
