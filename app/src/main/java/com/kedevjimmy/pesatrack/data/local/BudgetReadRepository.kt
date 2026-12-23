package com.kedevjimmy.pesatrack.data.local

import android.content.Context

/** Category spending derived only from the ledger's canonical eligible rows. */
object BudgetSpendingProjection {
    fun calculate(
        trustedRows: List<StoredTransaction>,
        trustedOriginal: (Long) -> StoredTransaction?,
        canonicalCategoryId: (String) -> String,
        receivableLent: (Long) -> Long = { 0L },
        allocations: (Long) -> List<com.kedevjimmy.pesatrack.domain.everyday.MoneyPart> = { emptyList() }
    ): Map<String, Long> {
        val totals = linkedMapOf<String, Long>()
        fun add(category: String, amount: Long) {
            val id = canonicalCategoryId(category)
            totals[id] = Math.addExact(totals[id] ?: 0L, amount)
        }
        trustedRows.forEach { row ->
            if (row.relationType == TransactionStore.RELATION_REFUND) {
                val original = row.relatedTransactionId?.let(trustedOriginal)
                if (original?.isLivingExpense() == true) {
                    val parts = allocations(original.id)
                    if (parts.isEmpty()) {
                        // A refund of a loan-linked payment suspends the loan link
                        // until reviewed; the original full cash refund is accounted here.
                        add(original.category, Math.negateExact(row.amountMinor))
                    }
                    else com.kedevjimmy.pesatrack.domain.everyday.EverydayMoneyPolicy.apportion(row.amountMinor, parts).forEach { add(it.category, Math.negateExact(it.minor)) }
                }
            } else if (row.isLivingExpense()) {
                val parts = allocations(row.id)
                if (parts.isEmpty()) {
                    val lent = receivableLent(row.id)
                    require(lent in 0L..row.amountMinor) { "Invalid personal-loan share." }
                    add(row.category, Math.subtractExact(row.amountMinor, lent))
                } else {
                    // The write path rejects a simultaneous old category split and
                    // personal-loan allocation. Never count those principal parts twice.
                    check(receivableLent(row.id) == 0L) { "Review overlapping allocations." }
                    parts.forEach { add(it.category, it.minor) }
                }
            }
            // Transfers do not consume a budget's principal, but their fees do.
            if (row.feeMinor != 0L) add(row.category, row.feeMinor)
        }
        return totals.mapValues { (_, amount) -> amount.coerceAtLeast(0L) }
    }
}

class BudgetReadRepository(private val context: Context) {
    private val transactions = TransactionStore.get(context.applicationContext)
    private val categories = CategoryStore.get(context.applicationContext)

    /** What each group took in one whole month, [monthsAgo] before this one. It leaves out any period a budget chose. */
    fun monthSpending(monthsAgo: Int): Map<String, Long> = synchronized(CanonicalStoreLock.monitor) { calendarMonth(monthsAgo) }

    private fun calendarMonth(monthsAgo: Int): Map<String, Long> {
        val start = java.util.Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone).apply { set(java.util.Calendar.DAY_OF_MONTH,1); set(java.util.Calendar.HOUR_OF_DAY,0); set(java.util.Calendar.MINUTE,0); set(java.util.Calendar.SECOND,0); set(java.util.Calendar.MILLISECOND,0); add(java.util.Calendar.MONTH, -monthsAgo) }
        val end = (start.clone() as java.util.Calendar).apply { add(java.util.Calendar.MONTH,1) }
        val allocations = EverydayMoneyStore(context).allAllocations()
        val shares = PersonalReceivableStore(context).linkedShares()
        return BudgetSpendingProjection.calculate(
            trustedRows = transactions.activitySnapshotBetween(start.timeInMillis, end.timeInMillis, System.currentTimeMillis(), performMaintenance = false).trustedTransactions,
            trustedOriginal = transactions::trustedRefundOriginal,
            canonicalCategoryId = categories::canonicalId,
            receivableLent = { shares[it]?.lentMinor ?: 0L },
            allocations = { allocations[it].orEmpty() }
        )
    }

    fun spendingByCategory(): Map<String, Long> = synchronized(CanonicalStoreLock.monitor) {
        val out = calendarMonth(0).toMutableMap()
        val repository = FlexibleBudgetRepository(context)
        val db = PesaTrackDatabase.get(context).readableDatabase
        db.rawQuery("SELECT category,limit_minor FROM category_budgets", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = repository.status(c.getString(0), c.getLong(1)).spent
        }
        out
    }
}
