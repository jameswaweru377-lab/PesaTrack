package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.ReceivableHistoryCandidate
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney

/**
 * What the person has said about each payment: [picked] with the amount that counts, or a gift.
 * Anything else has not been decided, and is asked about again next time.
 */
internal data class LoanChoices(
    val picked: Map<Long, Long> = emptyMap(), val gifts: Set<Long> = emptySet(), private val together: Set<Long> = emptySet()
) {
    val size: Int get() = picked.size + gifts.size

    fun pick(id: Long, amountMinor: Long) = copy(picked = picked + (id to amountMinor), gifts = gifts - id, together = together - id)
    fun gift(id: Long) = copy(picked = picked - id, gifts = gifts + id, together = together - id)
    fun clear(id: Long) = copy(picked = picked - id, gifts = gifts - id, together = together - id)

    /** Ticks the rest of [rows]. Gifts, payments that cannot be linked and ones not surely theirs are left alone. */
    fun tickAll(rows: List<ReceivableHistoryCandidate>, unsureIds: Set<Long>): LoanChoices {
        val more = waiting(rows, unsureIds).associate { it.row.id to it.row.amountMinor }
        return copy(picked = picked + more, together = together + more.keys)
    }
    fun waiting(rows: List<ReceivableHistoryCandidate>, unsureIds: Set<Long>) = rows.filter {
        it.problem == null && !it.giftExcluded && it.row.id !in unsureIds && it.row.id !in gifts && it.row.id !in picked
    }
    fun untickAll(rows: List<ReceivableHistoryCandidate>) = rows.fold(this) { left, it -> if (it.row.id in left.picked) left.clear(it.row.id) else left }

    /** Unticking one that Tick all ticked says it was a gift. Unticking one ticked by hand only takes the tick back. */
    fun toggle(candidate: ReceivableHistoryCandidate): LoanChoices = candidate.row.let {
        when (it.id) {
            !in picked -> pick(it.id, it.amountMinor)
            in together -> gift(it.id)
            else -> clear(it.id)
        }
    }
    fun only(ids: Set<Long>) = LoanChoices(picked.filterKeys { it in ids }, gifts intersect ids, together intersect ids)

    fun sum(rows: List<ReceivableHistoryCandidate>): Long? = CheckedMoney.orNull { CheckedMoney.sum(rows.asSequence().mapNotNull { picked[it.row.id] }) }
}
