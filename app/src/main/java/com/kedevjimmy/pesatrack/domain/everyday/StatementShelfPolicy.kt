package com.kedevjimmy.pesatrack.domain.everyday

import java.util.Locale

/** What a saved statement line counts as on the Statements pages. */
enum class StatementMark { UNSORTED, SORTED, OWN_ACCOUNT, FEE, LOAN, SAVING, INVESTING, REFUND, LEFT_OUT, TO_CHECK, MONEY_IN, NOTE }

/** One line of a saved statement, from M-Pesa or a bank. [row] is only known for M-Pesa. */
data class StatementLine(
    val accountId: String, val sourceId: String, val page: Int, val number: Int, val at: Long,
    val description: String, val reference: String, val inMinor: Long, val outMinor: Long, val balanceMinor: Long,
    val mark: StatementMark, val categoryId: String? = null, val row: StatementClassified? = null, val cells: List<String> = emptyList()
) {
    val month: String = StatementMonthlyUsage.monthKey(at)
    val key: String get() = "$sourceId:$page:$number"
    val bank: Boolean get() = row == null
}

/**
 * One account's month that has a statement. When several papers cover it, [joined] says whether their lines were put
 * together without repeats; otherwise only the fuller paper is read. [check] holds back every total that includes it.
 */
data class StatementShelfMonth(val accountId: String, val key: String, val papers: Int, val joined: Boolean, val check: Boolean)

/** Every unsorted payment to one name. */
data class UnsortedName(val name: String, val lines: List<StatementLine>, val totalMinor: Long)

/** Everybody money went to, with what it was for. [mark] and [categoryId] are null when the payments are in more than one group. */
data class PaidName(val name: String, val lines: List<StatementLine>, val totalMinor: Long, val mark: StatementMark?, val categoryId: String?) {
    val unsorted: Boolean get() = lines.any { it.mark == StatementMark.UNSORTED }
}

data class StatementGroupTotal(val mark: StatementMark, val categoryId: String?, val totalMinor: Long)

enum class StatementRange(val months: Int?) { MONTH(1), SIX_MONTHS(6), YEAR(12), ALL(null) }

/**
 * The shelf of monthly books. Reads saved statement lines only: it never writes, never adds a missing month as zero,
 * and never guesses what a payment was for.
 */
object StatementShelfPolicy {
    private val notYetSaid = setOf(StatementFinancialPolicy.PURPOSE_UNKNOWN, StatementFinancialPolicy.PERSON_PAYMENT,
        StatementFinancialPolicy.MERCHANT_PAYMENT)
    private val numbered = Regex("(?i)^(?:pay\\s?bill|merchant payment|customer payment|buy goods|business payment)\\b.{0,40}?\\bto (?:\\d{4,9} ?- ?)?(.*[a-z].*)$")
    private val charge = Regex("(?i)\\bcharges?$")
    private val spaces = Regex("\\s+")

    fun mark(row: StatementClassified): StatementMark = when {
        row.line.informational -> StatementMark.NOTE
        // "Pay Bill Charge" and "Customer Transfer of Funds Charge" are the cost of the line beside them, not a payment to ask about.
        row.line.withdrawnMinor > 0L && row.debtProvider == null && row.evidence in notYetSaid ->
            if (charge.containsMatchIn(row.line.description.trim())) StatementMark.FEE else StatementMark.UNSORTED
        row.flow == StatementFlow.DEBT -> StatementMark.LOAN
        row.flow == StatementFlow.FEE -> StatementMark.FEE
        row.flow == StatementFlow.SAVINGS -> StatementMark.SAVING
        row.flow == StatementFlow.INVESTMENT -> StatementMark.INVESTING
        row.flow == StatementFlow.REFUND -> StatementMark.REFUND
        row.flow == StatementFlow.EXCLUDED -> StatementMark.LEFT_OUT
        row.flow == StatementFlow.TRANSFER && row.categoryId == "TRANSFER" && row.evidence != StatementFinancialPolicy.PERSON_PAYMENT ->
            StatementMark.OWN_ACCOUNT
        row.categoryId != null && row.flow != StatementFlow.UNKNOWN && row.evidence != StatementFinancialPolicy.PERSON_PAYMENT -> StatementMark.SORTED
        row.line.paidInMinor > 0L -> StatementMark.MONEY_IN
        else -> StatementMark.TO_CHECK
    }

    /** A bank line carries only the group the person gave it, or the charge its own words say it is. */
    fun bankMark(movementMinor: Long, categoryId: String?, description: String = ""): StatementMark = when {
        movementMinor == 0L -> StatementMark.NOTE
        categoryId == "TRANSFER" -> StatementMark.OWN_ACCOUNT
        categoryId != null -> StatementMark.SORTED
        movementMinor > 0L -> StatementMark.MONEY_IN
        charge.containsMatchIn(description.trim()) -> StatementMark.FEE
        else -> StatementMark.UNSORTED
    }

    /** The name alone when a paper prints "Pay Bill to 123456 - NAME". The account after it stays, as it may be another person's. */
    fun nameOf(description: String): String = (StatementFinancialPolicy.merchantKey(description) ?: description.trim().replace(spaces, " "))
        .let { numbered.find(it)?.groupValues?.get(1) ?: it }.uppercase(Locale.ROOT)

    /** Unsorted money out, one entry for each name, the biggest first. */
    fun biggestFirst(lines: List<StatementLine>): List<UnsortedName> = lines.filter { it.mark == StatementMark.UNSORTED }
        .groupBy { nameOf(it.description) }
        .map { (name, all) -> UnsortedName(name, all.sortedByDescending { it.at }, sum(all.map { it.outMinor })) }
        .sortedWith(compareByDescending<UnsortedName> { it.totalMinor }.thenBy { it.name })

    /** How much of the unsorted money the first [count] names hold, rounded down so it never says more than is true. */
    fun shareOfFirst(names: List<UnsortedName>, count: Int): Int {
        val total = sum(names.map { it.totalMinor })
        return if (total <= 0L) 0 else (sum(names.take(count).map { it.totalMinor }).toDouble() / total * 100).toInt()
    }

    /** Where money out went. The parts always add up to every line that went out. */
    fun moneyOut(lines: List<StatementLine>): List<StatementGroupTotal> = lines.filter { it.outMinor > 0L }
        .groupBy { it.mark to if (it.mark == StatementMark.SORTED) it.categoryId else null }
        .map { (group, all) -> StatementGroupTotal(group.first, group.second, sum(all.map { it.outMinor })) }
        .sortedByDescending { it.totalMinor }

    /**
     * The lines of one month that several papers cover. They are joined, each payment once, only when the result matches
     * the independently checked totals. Anything else falls back to the [fuller] paper.
     */
    fun joinMonth(bySource: Map<String, List<StatementLine>>, fuller: String, safeInMinor: Long?, safeOutMinor: Long?): Pair<List<StatementLine>, Boolean> {
        val one = bySource.getValue(fuller)
        if (bySource.size == 1 || safeInMinor == null || safeOutMinor == null) return one to false
        val seen = one.mapTo(HashSet()) { repeatKey(it) }
        val all = one.toMutableList()
        bySource.filterKeys { it != fuller }.toSortedMap().values.forEach { lines ->
            val more = lines.filter { repeatKey(it) !in seen }
            seen.addAll(more.map(::repeatKey))
            all += more
        }
        val matches = sum(all.map { it.inMinor }) == safeInMinor && sum(all.map { it.outMinor }) == safeOutMinor
        return if (matches) all to true else one to false
    }

    /** True when the lines shown for a month do not reach its checked totals, so no total may be stated. */
    fun fallsShort(lines: List<StatementLine>, safeInMinor: Long?, safeOutMinor: Long?): Boolean =
        sum(lines.map { it.inMinor }) != safeInMinor || sum(lines.map { it.outMinor }) != safeOutMinor

    /** How many of [lines] are already on another saved paper. */
    fun alsoOn(lines: List<StatementLine>, older: List<StatementLine>): Int {
        val known = older.mapTo(HashSet()) { repeatKey(it) }
        return lines.count { repeatKey(it) in known }
    }

    private fun repeatKey(line: StatementLine) =
        listOf(line.reference.trim().uppercase(Locale.ROOT).ifEmpty { line.description }, line.at, line.inMinor, line.outMinor)

    fun sum(amounts: List<Long>): Long = amounts.fold(0L, Math::addExact)

    /** [end] and the months before it, newest first. Null means every month. */
    fun months(end: String, range: StatementRange): Set<String>? = range.months?.let { count ->
        generateSequence(end, ::before).take(count).toSet()
    }

    fun before(key: String): String {
        val (year, month) = parts(key)
        return if (month == 1) key(year - 1, 12) else key(year, month - 1)
    }

    fun key(year: Int, month: Int): String = String.format(Locale.ROOT, "%04d-%02d", year, month)

    fun parts(key: String): Pair<Int, Int> = key.substringBefore('-').toInt() to key.substringAfter('-').toInt()

    private val code = Regex("(?=.*[A-Z])(?=.*[0-9])[A-Z0-9]{8,48}")

    /**
     * A move between two of the person's accounts that both statements prove: one code, one amount, out of one account and
     * into the other within a day. Two lines only, or nothing is joined. An answer the person gave stays.
     */
    fun joinMoves(lines: List<StatementLine>): List<StatementLine> {
        val open = setOf(StatementMark.UNSORTED, StatementMark.MONEY_IN, StatementMark.TO_CHECK, StatementMark.OWN_ACCOUNT)
        val moves = lines.filter { it.inMinor + it.outMinor > 0L && code.matches(it.reference.trim().uppercase(Locale.ROOT)) }
            .groupBy { it.reference.trim().uppercase(Locale.ROOT) to it.inMinor + it.outMinor }.values
            .filter { pair ->
                pair.size == 2 && pair[0].accountId != pair[1].accountId && (pair[0].inMinor > 0L) != (pair[1].inMinor > 0L) &&
                    kotlin.math.abs(pair[0].at - pair[1].at) <= 86_400_000L && pair.all { it.mark in open }
            }.flatten().mapTo(HashSet()) { it.key }
        return if (moves.isEmpty()) lines else lines.map { if (it.key in moves) it.copy(mark = StatementMark.OWN_ACCOUNT, categoryId = "TRANSFER") else it }
    }

    /** Money that left the person. A move to another account of theirs did not. */
    fun left(lines: List<StatementLine>): List<StatementLine> = lines.filter { it.outMinor > 0L && it.mark != StatementMark.OWN_ACCOUNT }

    fun cameIn(lines: List<StatementLine>): List<StatementLine> = lines.filter { it.inMinor > 0L && it.mark != StatementMark.OWN_ACCOUNT }

    /** What was moved between the person's own accounts. One side is enough to know it, so the two are never added. */
    fun movedMinor(lines: List<StatementLine>): Long = lines.filter { it.mark == StatementMark.OWN_ACCOUNT }
        .let { own -> maxOf(sum(own.map { it.outMinor }), sum(own.map { it.inMinor })) }

    /** Everybody money went to, the most first. */
    fun paidNames(lines: List<StatementLine>): List<PaidName> = left(lines).groupBy { nameOf(it.description) }.map { (name, all) ->
        val group = all.map { it.mark to if (it.mark == StatementMark.SORTED) it.categoryId else null }.distinct().singleOrNull()
        PaidName(name, all.sortedByDescending { it.at }, sum(all.map { it.outMinor }), group?.first, group?.second)
    }.sortedWith(compareByDescending<PaidName> { it.totalMinor }.thenBy { it.name })

    /**
     * The line that holds the newest printed balance. Banks often print the day alone, so the order on the paper decides
     * between lines of one day. Null when a paper does not show which way it runs.
     */
    fun newest(lines: List<StatementLine>): StatementLine? {
        val last = lines.maxByOrNull { it.at } ?: return null
        val paper = lines.filter { it.sourceId == last.sourceId }.sortedWith(compareBy({ it.page }, { it.number }))
        val tied = paper.filter { it.at == last.at }
        return when {
            tied.size == 1 -> last
            paper.first().at < paper.last().at -> tied.last()
            paper.first().at > paper.last().at -> tied.first()
            else -> null
        }
    }

    /** Money a provider or bank kept for a service. */
    fun isCharge(line: StatementLine): Boolean = line.mark == StatementMark.FEE || line.mark == StatementMark.SORTED && line.categoryId == "FEES"
}
