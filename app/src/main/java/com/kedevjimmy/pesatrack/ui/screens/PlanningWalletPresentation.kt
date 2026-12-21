package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import java.math.BigInteger

internal data class PlanBudgetPace(val spent: Long, val limit: Long, val plannedPerDay: Long) {
    val overLimit: Boolean get() = spent > limit
}

internal fun planBudgetPace(spent: List<Long>, limits: List<Long>, days: Int): PlanBudgetPace? {
    if (days !in 28..31 || spent.isEmpty() || spent.size != limits.size) return null
    val used = CheckedMoney.orNull { CheckedMoney.sum(spent.asSequence()) } ?: return null
    val limit = CheckedMoney.orNull { CheckedMoney.sum(limits.asSequence()) } ?: return null
    if (limit <= 0L || used < 0L) return null
    return PlanBudgetPace(used, limit, limit / days)
}

internal fun planProgressPercent(saved: Long, target: Long): Int? {
    if (target <= 0L) return null
    return BigInteger.valueOf(saved.coerceAtLeast(0L)).multiply(BigInteger.valueOf(100L))
        .divide(BigInteger.valueOf(target)).min(BigInteger.valueOf(Int.MAX_VALUE.toLong())).toInt()
}

internal enum class WalletEvidence(val label: Int) {
    UNKNOWN(R.string.phase3_balance_unknown),
    OLDER(R.string.phase3_balance_older),
    ESTIMATED(R.string.phase3_balance_estimated),
    RECORDED(R.string.phase3_balance_recorded)
}

internal fun walletEvidence(
    amount: Long?, quality: PaydayBalanceQuality?, observedAt: Long?, now: Long
): WalletEvidence = when {
    amount == null || quality == null || quality == PaydayBalanceQuality.UNKNOWN -> WalletEvidence.UNKNOWN
    quality == PaydayBalanceQuality.RECONSTRUCTED -> WalletEvidence.ESTIMATED
    VerifiedAccountBalancePolicy.isOlderEvidence(observedAt, now) -> WalletEvidence.OLDER
    else -> WalletEvidence.RECORDED
}
