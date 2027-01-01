package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import com.kedevjimmy.pesatrack.domain.everyday.StatementActivityLine
import com.kedevjimmy.pesatrack.domain.everyday.StatementFinancialPolicy
import com.kedevjimmy.pesatrack.domain.everyday.StatementHistoryReport
import com.kedevjimmy.pesatrack.domain.everyday.StatementLine
import com.kedevjimmy.pesatrack.domain.everyday.StatementMark
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfMonth
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.statements.StatementBankHistoryPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementSourceCoveragePolicy
import java.util.Calendar

internal enum class PaperState { CHECKED, SAVED, KEPT_APART, NUMBER_DIFFERS, OTHER_MONEY }

/** One saved file. Only M-Pesa files can be taken out, so only they carry a [batch]. */
internal data class StatementPaper(
    val id: String, val accountId: String, val firstAt: Long, val lastAt: Long, val lines: Int, val state: PaperState,
    val batch: StatementActivityStore.Batch? = null, val source: StatementBankArchiveStore.Source? = null
)

/** How these lines and names were sorted before. */
internal class StatementUndo(val wallet: Map<StatementLine, String?>, val bank: Map<StatementLine, String?>, val names: Map<String, String?>)

internal class StatementShelf(
    val accounts: Map<String, String>, val months: List<StatementShelfMonth>, val lines: List<StatementLine>,
    val papers: List<StatementPaper>, val labels: Map<String, String>, val kinds: Map<String, String>
) {
    override fun toString(): String = "[private statement shelf]"
}

/** Every saved statement as one shelf. Reading never changes a paper, Activity or a balance. */
internal class StatementShelfReader(context: Context) {
    private val app = context.applicationContext
    private val wallets = StatementActivityStore(app)
    private val banks = StatementBankArchiveStore(app)

    fun read(): StatementShelf {
        val accounts = EverydayMoneyStore(app).ownedAccounts()
        val names = accounts.associate { it.id to it.name }
        val bridge = StatementCategoryBridge(app)
        val walletMonths = wallets.sourceMonths().filter { it.accountId in names }
        val bankSources = accounts.filter { it.type == AccountType.BANK }.flatMap { banks.sourcesFor(it.id) }
        val kesSources = bankSources.filter { it.currency.equals("KES", ignoreCase = true) }

        // One list for each account, month and paper.
        val lines = HashMap<Triple<String, String, String>, List<StatementLine>>()
        val fuller = HashMap<Pair<String, String>, String>()
        walletMonths.groupBy { it.accountId }.forEach { (account, sources) ->
            StatementReportReader(app).read(sources.map { StatementHistoryReport.SelectedMonth(it, 1) }).map { row ->
                StatementLine(account, row.batchId, row.line.page, row.line.row, row.line.occurredAt, row.line.description, row.line.reference,
                    row.line.paidInMinor, row.line.withdrawnMinor, row.line.balanceMinor, StatementShelfPolicy.mark(row), row.categoryId, row,
                    row.line.sourceCells)
            }.groupByTo(lines)
            StatementHistoryReport.selectForAccount(sources, account).forEach { fuller[account to it.key] = it.source.batchId }
        }
        kesSources.groupBy { it.accountId }.forEach { (account, sources) ->
            val legs = sources.flatMap { source -> banks.legsFor(source.id).map { source to it } }
            legs.map { (source, leg) ->
                StatementLine(account, source.id, leg.page, leg.number, leg.occurredAt, leg.description, leg.reference.orEmpty(),
                    maxOf(0L, leg.movementMinor), maxOf(0L, Math.negateExact(leg.movementMinor)), leg.runningBalanceMinor,
                    StatementShelfPolicy.bankMark(leg.movementMinor, leg.categoryId, leg.description), leg.categoryId, null, leg.originalCells)
            }.groupByTo(lines)
            StatementBankHistoryPolicy.selectForAccount(legs.map { (source, leg) ->
                StatementBankHistoryPolicy.SourceLeg(source.id, account, source.providerKey, source.importedAt, leg.occurredAt, leg.movementMinor)
            }, account).forEach { fuller[account to it.key] = it.sourceId }
        }

        val coverage = lines.keys.map { it.second.substringBefore('-').toInt() }.distinct().flatMap(::coverageOf)
            .associateBy { it.accountId to it.monthKey }
        val chosen = ArrayList<StatementLine>()
        val months = lines.entries.groupBy({ it.key.first to it.key.second }, { it.key.third to it.value }).map { (at, papers) ->
            val known = coverage[at]
            val review = known == null || known.status == StatementSourceCoveragePolicy.Status.NEEDS_REVIEW
            val (picked, joined) = StatementShelfPolicy.joinMonth(papers.toMap(), fuller.getValue(at),
                known?.safeMoneyInMinor.takeUnless { review }, known?.safeMoneyOutMinor.takeUnless { review })
            chosen += picked
            StatementShelfMonth(at.first, at.second, papers.size, joined,
                review || StatementShelfPolicy.fallsShort(picked, known?.safeMoneyInMinor, known?.safeMoneyOutMinor))
        }

        val spans = walletMonths.groupBy { it.batchId }
        val differing = accounts.filter { it.type == AccountType.BANK }.flatMap { account ->
            val matching = banks.sourceIdsMatchingIdentity(account.id, account.identifier)
            bankSources.filter { it.accountId == account.id && it.id !in matching }.map { it.id }
        }.toSet()
        val papers = wallets.batches().filter { it.id in spans }.map { batch ->
            val span = spans.getValue(batch.id)
            StatementPaper(batch.id, batch.accountId, span.minOf { it.firstTransactionAt }, span.maxOf { it.lastTransactionAt }, batch.rows,
                if (batch.totalsIndependentlyVerified) PaperState.CHECKED else PaperState.SAVED, batch = batch)
        } + bankSources.map { source ->
            StatementPaper(source.id, source.accountId, source.firstAt, source.lastAt, source.rows, when {
                source !in kesSources -> PaperState.OTHER_MONEY
                source.id in differing -> PaperState.NUMBER_DIFFERS
                else -> PaperState.CHECKED
            }, source = source)
        } + accounts.filter { it.type == AccountType.BANK }.flatMap { banks.limitedSourcesFor(it.id) }.map { source ->
            StatementPaper(source.id, source.accountId, source.firstAt, source.lastAt, source.rows, PaperState.KEPT_APART, source = source)
        }
        return StatementShelf(names, months.sortedByDescending { it.key }, StatementShelfPolicy.joinMoves(chosen).sortedByDescending { it.at },
            papers.sortedByDescending { it.lastAt }, bridge.categoryLabels(), bridge.categoryKinds())
    }

    /** Every line of the account's saved papers, repeats included, to say what a new paper brings again. */
    fun saved(accountId: String): List<StatementLine> =
        wallets.batches().filter { it.accountId == accountId }.flatMap { batch -> wallets.lines(batch.id).map { line(accountId, batch.id, it) } } +
            banks.sourcesFor(accountId).flatMap { source -> banks.legsFor(source.id).map { leg ->
                line(accountId, source.id, leg.occurredAt, leg.description, leg.reference.orEmpty(), leg.movementMinor)
            } }

    /**
     * Saves one answer for these exact lines. [remember] also teaches later statements the name. [inActivity] is the one
     * line whose payment code was found in Activity; its answer is then shared with Activity too.
     */
    fun sort(lines: List<StatementLine>, categoryId: String, remember: Boolean, inActivity: Pair<StatementLine, Long>? = null): StatementUndo {
        val (bank, wallet) = lines.partition { it.bank }
        val labels = wallet.map { it.sourceId }.distinct().associateWith(wallets::categoriesFor)
        val rules = wallets.categoryRules()
        val names = if (remember) wallet.mapNotNull { StatementFinancialPolicy.merchantKey(it.description) }.distinct() else emptyList()
        val undo = StatementUndo(wallet.associateWith { labels.getValue(it.sourceId)[it.page to it.number] },
            bank.groupBy { it.sourceId }.flatMap { (source, rows) ->
                val given = banks.legsFor(source).associate { it.number to it.categoryId }
                rows.map { it to given[it.number] }
            }.toMap(), names.associateWith(rules::get))
        try {
            inActivity?.let { (line, activityId) ->
                StatementCrossCategoryRepository(app).rememberBoth(requireNotNull(line.row), line.accountId, categoryId, activityId)
            }
            lines.filter { it.key != inActivity?.first?.key }.forEach { line ->
                if (line.bank) banks.labelLeg(line.sourceId, line.number, categoryId)
                else wallets.categorize(line.sourceId, line.page, line.number, categoryId,
                    remember && StatementFinancialPolicy.merchantKey(line.description) != null)
            }
        } catch (failure: Exception) {
            // All of the lines, or none of them.
            if (inActivity == null) undo(undo)
            throw failure
        }
        return undo
    }

    fun undo(before: StatementUndo) {
        before.bank.forEach { (line, category) -> banks.labelLeg(line.sourceId, line.number, category) }
        wallets.restoreCategories(before.wallet.entries.map { (line, category) -> Triple(line.sourceId, line.page to line.number, category) }, before.names)
    }

    /** The first of these lines whose exact payment code is in Activity and may share its answer. */
    fun activityMatch(lines: List<StatementLine>, categoryId: String): Pair<StatementLine, StatementCrossCategoryRepository.Preview>? {
        val repository = StatementCrossCategoryRepository(app)
        // shortcut: only the three newest are looked up, raise it if people miss the choice
        return lines.filterNot { it.bank }.take(3).firstNotNullOfOrNull { line ->
            repository.preview(requireNotNull(line.row), line.accountId, categoryId)?.let { line to it }
        }
    }

    private fun coverageOf(year: Int): List<StatementSourceCoveragePolicy.MonthCoverage> {
        val from = Calendar.getInstance(LedgerClock.zone).apply { clear(); set(year, Calendar.JANUARY, 1) }
        val start = from.timeInMillis
        from.add(Calendar.YEAR, 1)
        // A year too large to compare is left unchecked, which holds its totals back.
        return try { StatementEvidenceReadModel(app).read(start, from.timeInMillis).coverage } catch (_: IllegalArgumentException) { emptyList() }
    }

    private fun List<StatementLine>.groupByTo(target: HashMap<Triple<String, String, String>, List<StatementLine>>) {
        target.putAll(groupBy { Triple(it.accountId, it.month, it.sourceId) })
    }

    companion object {
        fun line(accountId: String, paper: String, line: StatementActivityLine) =
            line(accountId, paper, line.occurredAt, line.description, line.reference, line.movementMinor)

        fun line(accountId: String, paper: String, at: Long, text: String, reference: String, movement: Long) =
            StatementLine(accountId, paper, 0, 0, at, text, reference, maxOf(0L, movement), maxOf(0L, Math.negateExact(movement)), 0L, StatementMark.NOTE)
    }
}
