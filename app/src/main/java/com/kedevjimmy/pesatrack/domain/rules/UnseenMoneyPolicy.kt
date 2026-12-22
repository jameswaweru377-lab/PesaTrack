package com.kedevjimmy.pesatrack.domain.rules

/** Money that entered or left one account. */
data class AccountMovement(val key: String, val atEpochMs: Long, val inMinor: Long = 0L, val outMinor: Long = 0L)

/** A balance the person typed after the movements. */
data class BalanceCheck(val key: String, val balanceMinor: Long)

/**
 * Money that must have reached an account without a message, because the numbers can't add up otherwise
 * (owner decision, 22 December 2026): more left than was there, or a typed balance is higher than expected.
 * Only a known starting balance can prove this; callers never pass zero for an unknown one.
 */
object UnseenMoneyPolicy {
    /** Senders round and delay their times, so money reported slightly after a payment may have paid for it. */
    private const val LATE_REPORT_MS = 10L * 60_000L
    /** The same amount leaving again this soon may be one payment seen twice, which proves nothing. */
    private const val SAME_PAYMENT_MS = 30L * 60_000L

    /** The missing amount for each movement, or for the [check], that could not be covered. */
    fun gaps(openingMinor: Long, movements: List<AccountMovement>, check: BalanceCheck? = null): Map<String, Long> {
        if (openingMinor < 0L) return emptyMap()
        val gaps = linkedMapOf<String, Long>()
        val lastPaid = mutableMapOf<Long, Long>()
        var held = openingMinor
        movements.sortedBy { if (it.inMinor > 0L) it.atEpochMs - LATE_REPORT_MS else it.atEpochMs }.forEach { move ->
            held = Math.addExact(held, move.inMinor)
            if (move.outMinor <= 0L) return@forEach
            val previous = lastPaid.put(move.outMinor, move.atEpochMs)
            if (previous != null && move.atEpochMs - previous <= SAME_PAYMENT_MS) return@forEach
            held = Math.subtractExact(held, move.outMinor)
            if (held < 0L) {
                gaps[move.key] = Math.negateExact(held)
                held = 0L
            }
        }
        if (check != null && check.balanceMinor > held) gaps[check.key] = Math.subtractExact(check.balanceMinor, held)
        return gaps
    }
}
