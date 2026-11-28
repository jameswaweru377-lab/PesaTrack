package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.BudgetSpendingProjection
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import java.util.Calendar

/** Same canonical principal-only category projection as Reports; never invent sample totals. */
internal fun approvedCategorySpendingInsight(context: Context, item: StoredTransaction): String {
    if (item.direction != MoneyDirection.EXPENSE.name) return "Spending comparisons apply to expense transactions."
    val now = System.currentTimeMillis()
    val month = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val prior = (month.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
    val store = TransactionStore.get(context)
    val categories = CategoryStore.get(context)
    val id = categories.canonicalId(item.category)
    val label = categories.labelFor(id)
    val shares = PersonalReceivableStore(context).linkedShares()
    val allocations = EverydayMoneyStore(context).allAllocations()
    fun total(start: Long, finish: Long): Long = BudgetSpendingProjection.calculate(
        trustedRows = store.activitySnapshotBetween(start, finish, now, performMaintenance = false)
            .trustedTransactions.map { it.copy(feeMinor = 0L) },
        trustedOriginal = store::trustedRefundOriginal,
        canonicalCategoryId = categories::canonicalId,
        receivableLent = { shares[it]?.lentMinor ?: 0L },
        allocations = { allocations[it].orEmpty() }
    )[id] ?: 0L
    val currentEnd = now + 1L
    val elapsed = currentEnd - month.timeInMillis
    val previousEnd = minOf(prior.timeInMillis + elapsed, month.timeInMillis)
    val current = total(month.timeInMillis, currentEnd)
    val previous = total(prior.timeInMillis, previousEnd)
    val change = reportSpendingChangePercent(current, previous)
    val comparison = when {
        change == null -> " No spending in the comparable period last month."
        change == 0 -> " About the same as this point last month."
        change < 0 -> " ${kotlin.math.abs(change.toLong())}% less than the comparable period last month."
        else -> " $change% more than the comparable period last month."
    }
    return "You've spent ${formatTransactionDetailMoney(current)} on $label this month.$comparison"
}
