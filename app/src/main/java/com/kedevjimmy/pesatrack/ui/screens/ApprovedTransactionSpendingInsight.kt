package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.BudgetSpendingProjection
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.isLivingExpense
import java.util.Calendar

/** Same canonical principal-only category projection as Reports; never invent sample totals. */
internal fun groupSpending(context: Context, item: StoredTransaction): GroupSpending? {
    if (!item.isLivingExpense()) return null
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
    val window = reportComparisonWindow(ReportPeriod.MONTH, reportPeriodRange(ReportPeriod.MONTH, now), now)
    val current = total(month.timeInMillis, window.endExclusive)
    val previous = window.priorEndExclusive?.let { total(prior.timeInMillis, it) }
    return GroupSpending(current, previous)
}
