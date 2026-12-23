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

    /** A bank line carries only the group the person gave it. */
    fun bankMark(movementMinor: Long, categoryId: String?): StatementMark = when {
        movementMinor == 0L -> StatementMark.NOTE
        categoryId != null -> StatementMark.SORTED
        movementMinor > 0L -> StatementMark.MONEY_IN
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

    /** The months a shelf could hold by [now]: a month still running only counts once it has a statement. */
    fun expected(year: Int, now: String, onFile: Set<Int>): List<Int> {
        val (nowYear, nowMonth) = parts(now)
        return when {
            year < nowYear -> (1..12).toList()
            year > nowYear -> onFile.sorted()
            else -> (1..12).filter { it < nowMonth || it in onFile }
        }
    }

    /** The groups that changed most from the month before. Empty unless both months have a statement. */
    fun moved(lines: List<StatementLine>, onFile: Set<String>, month: String, limit: Int = 2): List<Pair<String, Long>> {
        val earlier = before(month)
        if (month !in onFile || earlier !in onFile) return emptyList()
        fun totals(key: String) = moneyOut(lines.filter { it.month == key }).filter { it.mark == StatementMark.SORTED }
            .associate { it.categoryId.orEmpty() to it.totalMinor }
        val now = totals(month)
        val then = totals(earlier)
        return (now.keys + then.keys).map { it to Math.subtractExact(now[it] ?: 0L, then[it] ?: 0L) }
            .filter { it.second != 0L }.sortedByDescending { kotlin.math.abs(it.second) }.take(limit)
    }
}
