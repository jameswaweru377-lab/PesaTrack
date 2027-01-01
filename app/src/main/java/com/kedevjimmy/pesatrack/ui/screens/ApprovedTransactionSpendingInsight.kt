package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.BudgetSpendingProjection
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.isLivingExpense
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock

/** What went on this payment's group in the month it was paid. The same principal-only figure as Reports. */
internal fun groupSpending(context: Context, item: StoredTransaction): Long? {
    if (!item.isLivingExpense()) return null
    val now = System.currentTimeMillis()
    val start = nairobiMonthStart(item.occurredAtEpochMs)
    val finish = nairobiMonthStart(start + 40L * 86_400_000L)
    val store = TransactionStore.get(context)
    val categories = CategoryStore.get(context)
    val id = categories.canonicalId(item.category)
    val shares = PersonalReceivableStore(context).linkedShares()
    val allocations = EverydayMoneyStore(context).allAllocations()
    return BudgetSpendingProjection.calculate(
        trustedRows = store.activitySnapshotBetween(start, finish, now, LedgerClock.zone, performMaintenance = false)
            .trustedTransactions.map { it.copy(feeMinor = 0L) },
        trustedOriginal = store::trustedRefundOriginal,
        canonicalCategoryId = categories::canonicalId,
        receivableLent = { shares[it]?.lentMinor ?: 0L },
        allocations = { allocations[it].orEmpty() }
    )[id] ?: 0L
}
