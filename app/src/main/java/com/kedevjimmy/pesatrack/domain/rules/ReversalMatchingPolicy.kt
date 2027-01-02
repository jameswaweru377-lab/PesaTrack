package com.kedevjimmy.pesatrack.domain.rules

import java.util.Locale

data class ReversalOriginal(
    val id: Long,
    val code: String,
    val amountMinor: Long,
    val accountId: String?,
    val occurredAtEpochMs: Long,
    /** Only money paid out can come back in part. */
    val isSpending: Boolean = true
)

data class ReversalEvidence(
    val originalCode: String,
    val amountMinor: Long,
    val accountId: String?,
    val occurredAtEpochMs: Long,
    val id: Long = 0L
)

/**
 * [reversed] payments came back in full. [partly] says which payment each smaller reversal belongs to.
 * [unplaced] reversals fit no payment, so a person has to look at them.
 */
data class ReversalMatches(
    val reversed: Set<Long> = emptySet(),
    val partly: Map<Long, Long> = emptyMap(),
    val unplaced: Set<Long> = emptySet()
)

/** An unproven or partial reversal must not erase an original cash movement. */
object ReversalMatchingPolicy {
    fun match(reversal: ReversalEvidence, candidates: List<ReversalOriginal>): Long? {
        return only(reversal, candidates.filter { it.amountMinor == reversal.amountMinor })?.id
    }

    /** Smaller reversals are taken in the order they happened, and never add up to more than was paid. */
    fun matchAll(reversals: List<ReversalEvidence>, candidates: (String) -> List<ReversalOriginal>): ReversalMatches {
        val (whole, rest) = reversals.partition { match(it, candidates(it.originalCode)) != null }
        val reversed = whole.mapNotNull { match(it, candidates(it.originalCode)) }.toSet()
        val left = mutableMapOf<Long, Long>()
        val partly = mutableMapOf<Long, Long>()
        val unplaced = mutableSetOf<Long>()
        rest.sortedWith(compareBy({ it.occurredAtEpochMs }, { it.id })).forEach { reversal ->
            val original = only(reversal, candidates(reversal.originalCode))?.takeIf { it.isSpending && it.id !in reversed }
            val remaining = original?.let { left[it.id] ?: it.amountMinor }
            if (original == null || remaining == null || reversal.amountMinor > remaining) unplaced += reversal.id
            else {
                left[original.id] = remaining - reversal.amountMinor
                partly[reversal.id] = original.id
            }
        }
        return ReversalMatches(reversed, partly, unplaced)
    }

    private fun only(reversal: ReversalEvidence, candidates: List<ReversalOriginal>): ReversalOriginal? {
        if (reversal.amountMinor <= 0L || reversal.originalCode.isBlank()) return null
        val matching = candidates.filter { original ->
            original.occurredAtEpochMs <= reversal.occurredAtEpochMs &&
                original.code.trim().uppercase(Locale.ROOT) ==
                    reversal.originalCode.trim().uppercase(Locale.ROOT) &&
                (original.accountId == null || reversal.accountId == null ||
                    original.accountId == reversal.accountId)
        }
        // Prefer a verified same-account identity over unknown account metadata.
        val exactAccount = matching.filter {
            reversal.accountId != null && it.accountId == reversal.accountId
        }
        return (exactAccount.ifEmpty { matching }).singleOrNull()
    }
}
