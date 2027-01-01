package com.kedevjimmy.pesatrack.planning

import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.rules.SmartRuleEngine

/** Keeps one explicitly classified ledger payment from satisfying multiple bills. */
internal object BillPaymentMatchingPolicy {
    fun matches(
        transactionRuleId: String?,
        rule: SmartRule,
        counterparty: String?,
        counterpartyPhone: String?,
        amountMinor: Long,
        candidateBills: List<SmartRule> = listOf(rule)
    ): Boolean {
        if (transactionRuleId == rule.id) return true
        if (!transactionRuleId.isNullOrBlank()) return false

        val matchingBills = candidateBills.filter { candidate ->
            SmartRuleEngine.matchTransaction(
                counterparty = counterparty,
                counterpartyPhone = counterpartyPhone,
                amountMinor = amountMinor,
                rules = listOf(candidate)
            )?.id == candidate.id
        }
        return matchingBills.singleOrNull()?.id == rule.id
    }
}

/** What was paid ahead, so rent paid early counts for the month it was meant for. */
internal object BillAdvancePolicy {
    /**
     * [months] holds what was due and what was paid in each earlier month, oldest first. Only whole
     * bills are carried forward or owed, so a price change or a fee never piles up into a free month.
     * shortcut: half a bill paid early is not counted; carry part payments if people pay that way.
     */
    fun ahead(months: List<Pair<Long, Long>>, each: Long): Long {
        if (each <= 0L) return 0L
        var ahead = 0L
        var owed = 0L
        // Nothing is owed for the months before the first payment we know of.
        months.dropWhile { it.second <= 0L }.forEach { (due, paid) ->
            val balance = paid + ahead - owed - due
            ahead = if (balance > 0L) balance / each * each else 0L
            owed = if (balance < 0L) minOf(-balance / each * each, due) else 0L
        }
        return ahead
    }
}
