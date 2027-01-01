package com.kedevjimmy.pesatrack.domain.rules

/** A balance the wallet stated. [moveMinor] is what the same message moved; null when that is not certain. */
data class StatedBalance(val atEpochMs: Long, val balanceMinor: Long, val moveMinor: Long?)

/** Money known to have moved without a balance of its own, such as a payment typed by hand. */
data class LooseMove(val atEpochMs: Long, val moveMinor: Long)

/** Between two stated balances, [differenceMinor] moved that nothing explains. Below zero, money left. */
data class BalanceGap(val fromEpochMs: Long, val toEpochMs: Long, val differenceMinor: Long) {
    val key: String get() = "gap:$toEpochMs:$differenceMinor"
}

/**
 * Follows a wallet from one stated balance to the next. It changes nothing, and it reports a difference only when
 * nothing known could explain it.
 */
object BalanceChain {
    private const val MINUTE = 60_000L
    private const val DAY = 86_400_000L
    private const val SLACK = 10 * MINUTE
    private const val MAX_LOOSE = 10

    /** [uncertainAt] are moments when money moved by an amount that is not certain, such as Fuliza. */
    fun gaps(stated: List<StatedBalance>, loose: List<LooseMove> = emptyList(), uncertainAt: List<Long> = emptyList()): List<BalanceGap> {
        val unused = loose.toMutableList()
        val found = mutableListOf<BalanceGap>()
        var before: StatedBalance? = null
        inOrder(stated).forEach { now ->
            val last = before
            before = now
            if (last == null || now.moveMinor == null || now.balanceMinor == last.balanceMinor) return@forEach
            val from = last.atEpochMs / MINUTE
            val to = now.atEpochMs / MINUTE
            if (uncertainAt.any { it / MINUTE in from + 1..to || (from == to && it / MINUTE == to) }) return@forEach
            val difference = now.balanceMinor - last.balanceMinor - now.moveMinor
            // At zero an overdraft may have paid the rest.
            if (difference == 0L || (now.balanceMinor == 0L && difference > 0L)) return@forEach
            val near = unused.filter { it.atEpochMs in last.atEpochMs - SLACK..now.atEpochMs + SLACK }
            if (near.size > MAX_LOOSE) return@forEach
            val explained = (1 until (1 shl near.size)).firstOrNull { pick -> chosen(near, pick).sumOf { it.moveMinor } == difference }
            if (explained != null) chosen(near, explained).forEach(unused::remove)
            else found += BalanceGap(last.atEpochMs, now.atEpochMs, difference)
        }
        return withoutPairs(found)
    }

    private fun chosen(moves: List<LooseMove>, pick: Int) = moves.filterIndexed { index, _ -> pick and (1 shl index) != 0 }

    /** M-Pesa gives the time to the minute, so payments within one are put in the order their balances fit. */
    private fun inOrder(stated: List<StatedBalance>): List<StatedBalance> {
        val ordered = mutableListOf<StatedBalance>()
        stated.sortedBy { it.atEpochMs }.groupBy { it.atEpochMs / MINUTE }.values.forEach { minute ->
            val left = minute.toMutableList()
            while (left.isNotEmpty()) {
                fun opening(step: StatedBalance) = step.balanceMinor - (step.moveMinor ?: 0L)
                val next = left.firstOrNull { ordered.isNotEmpty() && opening(it) == ordered.last().balanceMinor }
                    ?: left.firstOrNull { step -> left.none { it !== step && it.balanceMinor == opening(step) } } ?: left.first()
                left.remove(next)
                ordered += next
            }
        }
        return ordered
    }

    /** A message out of order looks like money gone and then back, so differences that cancel within a day are dropped. */
    private fun withoutPairs(gaps: List<BalanceGap>): List<BalanceGap> {
        val kept = mutableListOf<BalanceGap>()
        gaps.forEach { gap ->
            kept += gap
            var sum = 0L
            val start = kept.indices.reversed().firstOrNull { index ->
                sum += kept[index].differenceMinor
                sum == 0L && gap.toEpochMs - kept[index].toEpochMs <= DAY
            }
            if (start != null) kept.subList(start, kept.size).clear()
        }
        return kept
    }
}
