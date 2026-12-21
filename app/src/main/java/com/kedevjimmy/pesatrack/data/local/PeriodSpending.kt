package com.kedevjimmy.pesatrack.data.local

import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection

/** Only a confirmed relation establishes a buy. Category and merchant names are insufficient. */
internal fun StoredTransaction.isConfirmedPurchase(): Boolean =
    direction == MoneyDirection.EXPENSE.name && relationType == TransactionStore.RELATION_INVESTMENT_BUY

internal fun StoredTransaction.isLivingExpense(): Boolean =
    direction == MoneyDirection.EXPENSE.name && !isConfirmedPurchase() &&
        relationType != TransactionStore.RELATION_REFUND

/** Read only. Callers supply eligible rows, after reversals, duplicate holds and review exclusions. */
internal data class PeriodSpending(
    val grossExpenses: Long,
    val expenseRefunds: Long,
    val purchases: Long,
    val cashRefunds: Long,
    val lent: Long
) {
    val expenses: Long get() = CheckedMoney.subtract(grossExpenses, expenseRefunds).coerceAtLeast(0L)

    companion object {
        fun from(
            rows: List<StoredTransaction>,
            original: (Long) -> StoredTransaction?,
            lentShare: (Long) -> Long
        ): PeriodSpending? {
            var gross = 0L
            var refunds = 0L
            var cashRefunds = 0L
            var purchases = 0L
            var lent = 0L
            for (row in rows) {
                when {
                    row.relationType == TransactionStore.RELATION_REFUND -> {
                        val source = row.relatedTransactionId?.let(original) ?: continue
                        cashRefunds = CheckedMoney.add(cashRefunds, row.amountMinor)
                        if (source.isLivingExpense()) refunds = CheckedMoney.add(refunds, row.amountMinor)
                    }
                    row.isConfirmedPurchase() -> purchases = CheckedMoney.add(purchases, row.amountMinor)
                    row.isLivingExpense() -> {
                        val share = lentShare(row.id)
                        // Do not publish partial spending or turn invalid evidence into a zero share.
                        if (share !in 0L..row.amountMinor) return null
                        lent = CheckedMoney.add(lent, share)
                        gross = CheckedMoney.add(gross, CheckedMoney.subtract(row.amountMinor, share))
                    }
                }
            }
            return PeriodSpending(gross, refunds, purchases, cashRefunds, lent)
        }
    }
}
