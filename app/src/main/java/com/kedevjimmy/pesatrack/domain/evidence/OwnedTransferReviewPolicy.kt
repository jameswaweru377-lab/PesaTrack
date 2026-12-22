package com.kedevjimmy.pesatrack.domain.evidence

import java.util.Locale
import kotlin.math.abs

data class TransferReviewObservation(
    val id: Long,
    val accountId: String,
    val accountType: String,
    val direction: String,
    val amountMinor: Long,
    val feeMinor: Long,
    val currency: String,
    val epochMs: Long,
    val references: Set<String>,
    val name: String?,
    val phone: String?,
    val snapshotHash: String,
    val protected: Boolean = false,
    val identityRejected: Boolean = false,
    val primaryReference: String? = null
)

data class TransferReviewCandidate(
    val source: TransferReviewObservation,
    val destination: TransferReviewObservation,
    val sourceOwnershipRevision: Long,
    val destinationOwnershipRevision: Long,
    val clues: Set<TransferClue>
) {
    val pairKey: String get() = OwnedTransferReviewPolicy.pairKey(source, destination)
}

enum class TransferPairDecision { CONFIRMED, REJECTED, DEFERRED }
enum class TransferDecisionResult { APPLIED, STALE }

/**
 * Finds the two messages of one transfer between the person's own accounts, from any account to any other.
 * Each clue adds points, and the best-supported pair takes its two messages. It only ever asks: names,
 * numbers and codes cannot prove ownership or change the ledger by themselves.
 */
object OwnedTransferReviewPolicy {
    private const val MINUTE_MS = 60_000L
    const val MAX_DELTA_MS = 48L * 60L * MINUTE_MS
    /** Senders round and delay their times, so money may seem to arrive slightly before it left. */
    private const val EARLY_ARRIVAL_MS = 10L * MINUTE_MS
    private const val CODE_POINTS = 100
    private val ownMoneyTypes = setOf("BANK", "MOBILE_WALLET", "SAVINGS")

    fun pairKey(one: TransferReviewObservation, other: TransferReviewObservation) = "${minOf(one.id, other.id)}:${maxOf(one.id, other.id)}"

    private class Pair(val source: TransferReviewObservation, val destination: TransferReviewObservation,
        val points: Int, val clues: Set<TransferClue>)

    fun candidates(
        observations: List<TransferReviewObservation>,
        confirmedRevisions: Map<String, Long>,
        profileName: String?,
        accounts: List<OwnAccount>,
        answers: List<TransferAnswer> = emptyList(),
        refusedPairs: Set<String> = emptySet()
    ): List<TransferReviewCandidate> {
        if (observations.any { it.id <= 0 } || observations.map { it.id }.distinct().size != observations.size) return emptyList()
        val own = accounts.associateBy { it.id }
        val labels = TransferLabelEvidence(profileName, answers)
        val incoming = observations.filter { it.direction == "INCOME" && it.accountType in ownMoneyTypes }.groupBy { it.amountMinor }
        // Rows the person already settled still compete here, so a convenient second-best pair is never chosen instead.
        val pairs = observations.filter { it.direction == "EXPENSE" && it.accountType in ownMoneyTypes }
            .flatMap { source -> incoming[source.amountMinor].orEmpty().mapNotNull { weigh(source, it, own, labels) } }
            .filter { pairKey(it.source, it.destination) !in refusedPairs }
        return strongestFirst(pairs).mapNotNull { pair ->
            val from = confirmedRevisions[pair.source.accountId] ?: return@mapNotNull null
            val to = confirmedRevisions[pair.destination.accountId] ?: return@mapNotNull null
            if (from <= 0 || to <= 0 || pair.isSettled()) return@mapNotNull null
            TransferReviewCandidate(pair.source, pair.destination, from, to, pair.clues)
        }
    }

    private fun Pair.isSettled() = source.protected || destination.protected || source.identityRejected || destination.identityRejected

    private fun weigh(source: TransferReviewObservation, destination: TransferReviewObservation,
        own: Map<String, OwnAccount>, labels: TransferLabelEvidence): Pair? {
        if (source.id == destination.id || source.accountId == destination.accountId || source.amountMinor <= 0 ||
            source.feeMinor < 0 || destination.feeMinor != 0L || source.amountMinor > Long.MAX_VALUE - source.feeMinor ||
            source.currency != "KES" || destination.currency != "KES" || source.epochMs < 0 || destination.epochMs < 0) return null
        val delay = destination.epochMs - source.epochMs
        if (abs(delay) > MAX_DELTA_MS) return null
        val from = own[source.accountId] ?: OwnAccount(source.accountId, "")
        val to = own[destination.accountId] ?: OwnAccount(destination.accountId, "")

        val quoted = quotes(source, destination) || quotes(destination, source)
        val out = labels.read(source.name, outgoing = true, account = from, other = to)
        val into = labels.read(destination.name, outgoing = false, account = to, other = from)
        val phones = own.values.mapNotNull { TransferLabelEvidence.phone(it.phone) }.toSet()
        val named = listOf(source.phone, destination.phone).mapNotNull(TransferLabelEvidence::phone)
        val clues = buildSet {
            addAll(out.clues); addAll(into.clues)
            if (named.any(phones::contains)) add(TransferClue.OWN_PHONE)
        }
        if (quoted) return Pair(source, destination, CODE_POINTS, clues + TransferClue.SHARED_CODE)

        // Without a quoted code, any sign of another payment or another person rules the pair out.
        if (delay < -EARLY_ARRIVAL_MS || quotesAnother(source, destination) || quotesAnother(destination, source) ||
            phones.isNotEmpty() && named.any { it !in phones } || goesToAnotherWallet(source, to) ||
            labels.isRefused(source.name, from.id, destination.name, to.id)) return null
        val sharesReference = references(source).intersect(references(destination)).any(::looksUnique)
        fun side(evidence: LabelEvidence, phone: String?) =
            if (TransferLabelEvidence.phone(phone) in phones) 2 else evidence.points
        val points = side(out, source.phone) + side(into, destination.phone) + if (sharesReference) 2 else 0
        val needed = when {
            delay <= 15 * MINUTE_MS -> 1
            delay <= 120 * MINUTE_MS -> 2
            else -> 4
        }
        if (points < needed) return null
        return Pair(source, destination, points, if (sharesReference) clues + TransferClue.SHARED_REFERENCE else clues)
    }

    /** Each message belongs to one transfer at most. A tie is left alone unless every way to settle it gives the same totals. */
    private fun strongestFirst(pairs: List<Pair>): List<Pair> {
        val used = mutableSetOf<Long>()
        return pairs.groupBy { it.points }.toSortedMap(compareByDescending { it }).flatMap { (points, level) ->
            val open = level.filter { it.source.id !in used && it.destination.id !in used }.toMutableList()
            val chosen = mutableListOf<Pair>()
            while (open.isNotEmpty()) {
                val group = mutableListOf(open.removeAt(0))
                while (true) {
                    val touching = open.filter { next -> group.any { it.source.id == next.source.id || it.destination.id == next.destination.id } }
                    if (touching.isEmpty()) break
                    group += touching; open -= touching.toSet()
                }
                if (group.size == 1) chosen += group else if (points < CODE_POINTS) chosen += inTimeOrder(group)
                group.forEach { used += it.source.id; used += it.destination.id }
            }
            chosen
        }
    }

    /** Equal amounts sent several times between the same two accounts, all of which arrived. */
    private fun inTimeOrder(group: List<Pair>): List<Pair> {
        val sources = group.map { it.source }.distinctBy { it.id }.sortedWith(compareBy({ it.epochMs }, { it.id }))
        val destinations = group.map { it.destination }.distinctBy { it.id }.sortedWith(compareBy({ it.epochMs }, { it.id }))
        if (sources.size != destinations.size || sources.map { it.accountId }.distinct().size > 1 ||
            destinations.map { it.accountId }.distinct().size > 1 || group.any { it.isSettled() }) return emptyList()
        val matched = sources.zip(destinations).mapNotNull { (from, to) -> group.find { it.source.id == from.id && it.destination.id == to.id } }
        return if (matched.size == sources.size) matched else emptyList()
    }

    private fun goesToAnotherWallet(source: TransferReviewObservation, to: OwnAccount): Boolean {
        val sent = TransferLabelEvidence.phone(source.phone) ?: return false
        val wallet = TransferLabelEvidence.phone(to.phone) ?: return false
        return sent != wallet
    }

    /** One message carries the other message's own transaction code. A customer or account number shared by both does not count. */
    private fun quotes(one: TransferReviewObservation, other: TransferReviewObservation): Boolean {
        val code = other.primaryReference?.let(::reference) ?: return false
        return code == one.primaryReference?.let(::reference) || code in references(one)
    }

    /** It carries a code from the same issuer and period as the other message's code, but for a different payment. */
    private fun quotesAnother(one: TransferReviewObservation, other: TransferReviewObservation): Boolean {
        val code = other.primaryReference?.let(::reference) ?: return false
        val ownCode = one.primaryReference?.let(::reference)
        return references(one).any { it != ownCode && it != code && it.length == code.length && it.take(2) == code.take(2) }
    }

    private fun references(row: TransferReviewObservation): Set<String> = row.references.mapNotNull(::reference).toSet()

    private fun looksUnique(code: String) = code.length >= 8 && code.any(Char::isLetter) && code.any(Char::isDigit)

    private fun reference(raw: String): String? = raw.trim().uppercase(Locale.ROOT)
        .takeIf { it.length in 5..80 && it.matches(Regex("[A-Z0-9-]+")) }
}
