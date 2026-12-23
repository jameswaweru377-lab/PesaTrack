package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PeopleAlt
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.PaperState
import com.kedevjimmy.pesatrack.data.local.StatementPaper
import com.kedevjimmy.pesatrack.data.local.StatementShelf
import com.kedevjimmy.pesatrack.domain.everyday.StatementDebtAction
import com.kedevjimmy.pesatrack.domain.everyday.StatementLine
import com.kedevjimmy.pesatrack.domain.everyday.StatementMark
import com.kedevjimmy.pesatrack.domain.everyday.StatementRange
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy.sum
import com.kedevjimmy.pesatrack.domain.everyday.UnsortedName
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import java.util.Locale

/** Where a person can be inside Statements. */
internal sealed interface StatementRoute {
    data object Shelf : StatementRoute
    data class Biggest(val month: String? = null) : StatementRoute
    data class Sort(val names: List<String>, val at: Int, val month: String?) : StatementRoute
    data class Regroup(val line: String) : StatementRoute
    data class Month(val key: String) : StatementRoute
    data class Street(val account: String?) : StatementRoute
    data class Lines(val month: String? = null, val account: String? = null, val mark: StatementMark? = null, val category: String? = null,
        val moneyOut: Boolean = false) : StatementRoute
    data class Line(val key: String) : StatementRoute
    data class KeptApart(val paper: String) : StatementRoute
    data object Papers : StatementRoute
    data object Loans : StatementRoute
    data object Twins : StatementRoute
}

/** M-Pesa prints names in capitals. Short forms without a vowel, such as KPLC, stay as they are. */
internal fun statementName(printed: String): String = if (printed != printed.uppercase(Locale.ROOT)) printed else printed.split(' ').joinToString(" ") { word ->
    if (word.none { it in "AEIOU" }) word else word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
}

internal fun StatementLine.title(): String = statementName(StatementShelfPolicy.nameOf(description))

@Composable
internal fun markLabel(mark: StatementMark, categoryId: String?, labels: Map<String, String>): String = when (mark) {
    StatementMark.SORTED -> labels[categoryId]
    else -> null
} ?: stringResource(when (mark) {
    StatementMark.UNSORTED -> R.string.stm_not_sorted
    StatementMark.OWN_ACCOUNT -> R.string.stm_own_accounts
    StatementMark.FEE -> R.string.stm_fees
    StatementMark.LOAN -> R.string.stm_loans
    StatementMark.SAVING -> R.string.stm_savings
    StatementMark.INVESTING -> R.string.stm_investing
    StatementMark.REFUND -> R.string.stm_refund
    StatementMark.LEFT_OUT -> R.string.stm_left_out
    StatementMark.MONEY_IN -> R.string.stm_money_in
    StatementMark.NOTE -> R.string.stm_note_only
    StatementMark.SORTED, StatementMark.TO_CHECK -> R.string.stm_to_check
})

@Composable
private fun kes(minor: Long, hidden: Boolean): String = if (hidden) PLAN_MASK else KesMoneyFormat.amount(minor)

/** One choice out of a few, side by side. */
@Composable
internal fun <T> WaveChoices(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
        val scroll = if (planLargeText()) Modifier.horizontalScroll(rememberScrollState()) else Modifier
        Row(Modifier.fillMaxWidth().padding(4.dp).then(scroll).selectableGroup(), Arrangement.spacedBy(6.dp)) {
            options.forEach { (value, label) ->
                val on = value == chosen
                Box((if (planLargeText()) Modifier else Modifier.weight(1f)).heightIn(min = PesaDesignTokens.minimumTouchTarget)
                    .background(if (on) scheme.primary else Color.Transparent, MaterialTheme.shapes.small)
                    .selectable(on, role = Role.RadioButton) { onChoose(value) }.padding(horizontal = 8.dp), Alignment.Center) {
                    Text(label, color = if (on) scheme.onPrimary else scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun RangeChoices(range: StatementRange, onRange: (StatementRange) -> Unit, first: Int = R.string.stm_month, withMonth: Boolean = true) =
    WaveChoices(listOfNotNull((StatementRange.MONTH to stringResource(first)).takeIf { withMonth }, StatementRange.SIX_MONTHS to stringResource(R.string.stm_six),
        StatementRange.YEAR to stringResource(R.string.stm_year), StatementRange.ALL to stringResource(R.string.stm_all)), range, onRange)

@Composable
private fun RowScope.MoneyFigure(label: Int, amount: String, tint: Color) = Column(Modifier.weight(1f)) {
    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    Text(amount, color = tint, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
}

@Composable
internal fun MoneyInOut(moneyIn: String, moneyOut: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    MoneyFigure(R.string.stm_money_in, moneyIn, planGood())
    MoneyFigure(R.string.stm_money_out, moneyOut, MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun QuietText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

@Composable
internal fun PrivateNote() = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(Icons.Rounded.Lock, null, Modifier.size(20.dp), tint = planGood())
    QuietText(stringResource(R.string.stm_private))
}

@Composable
internal fun WarnMark() = Box(Modifier.size(PesaDesignTokens.iconBubble).background(PesaDesignTokens.waveSun, MaterialTheme.shapes.small), Alignment.Center) {
    Icon(Icons.Rounded.PriorityHigh, null, tint = PesaDesignTokens.receiptInk)
}

/** Months a range covers, counted back from the newest month on file in the shown year. */
internal fun StatementShelf.monthsIn(year: Int, range: StatementRange): Set<String> {
    val onFile = months.map { it.key }.distinct()
    val end = onFile.filter { it.startsWith("$year-") }.maxOrNull() ?: onFile.maxOrNull() ?: return emptySet()
    return StatementShelfPolicy.months(end, range) ?: onFile.toSet()
}

@Composable
internal fun rangeName(keys: Collection<String>): String {
    val first = keys.minOrNull() ?: return ""
    val last = keys.max()
    if (first == last) return monthName(first, "MMMM yyyy")
    return stringResource(R.string.stm_from_to, monthName(first, if (first.take(4) == last.take(4)) "MMMM" else "MMMM yyyy"), monthName(last, "MMMM yyyy"))
}

@Composable
private fun listed(names: List<String>): String = if (names.size < 2) names.firstOrNull().orEmpty()
    else stringResource(R.string.stm_and, names.dropLast(1).joinToString(", "), names.last())

@Composable
internal fun HeaderArrow(icon: ImageVector, label: Int, onClick: (() -> Unit)?) = IconButton({ onClick?.invoke() }, enabled = onClick != null) {
    Icon(icon, stringResource(label), tint = PesaDesignTokens.waveOnHeader.copy(alpha = if (onClick == null) .35f else 1f))
}

/** The shelf: one book a month, what came in and went out, and what still has no name. */
@Composable
internal fun StatementShelfPage(shelf: StatementShelf, year: Int, onYear: (Int) -> Unit, range: StatementRange, onRange: (StatementRange) -> Unit, now: String,
    twins: Boolean?, padding: PaddingValues, onBack: () -> Unit, onAdd: () -> Unit, go: (StatementRoute) -> Unit) {
    var hidden by balanceMaskState()
    if (shelf.months.isEmpty() && shelf.papers.isEmpty()) return EmptyShelfPage(year, now, padding, onBack, onAdd)
    val years = shelf.months.map { it.key.take(4).toInt() }.distinct().sorted()
    val onFile = shelf.months.filter { it.key.startsWith("$year-") }.map { it.key.takeLast(2).toInt() }.toSet()
    val expected = StatementShelfPolicy.expected(year, now, onFile)
    val missing = (expected - onFile).map { monthName(StatementShelfPolicy.key(year, it)) }
    WavePage(stringResource(R.string.stm_title), PlanPageHead(stringResource(R.string.stm_daftari, year.toString()),
        stringResource(R.string.stm_months_of, onFile.size, expected.size.coerceAtLeast(onFile.size)), when (missing.size) {
            0 -> stringResource(R.string.stm_none_missing)
            1 -> stringResource(R.string.stm_one_missing, missing.first())
            in 2..3 -> stringResource(R.string.stm_some_missing, listed(missing))
            else -> stringResource(R.string.stm_many_missing, missing.size)
        }), padding, onBack, stringResource(R.string.stm_add), onAdd, "statement-shelf",
        barActions = {
            if (years.size > 1) {
                HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, R.string.stm_earlier_year, years.lastOrNull { it < year }?.let { { onYear(it) } })
                HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, R.string.stm_later_year, years.firstOrNull { it > year }?.let { { onYear(it) } })
            }
            HeaderArrow(Icons.Rounded.Search, R.string.stm_search) { go(StatementRoute.Lines()) }
        }, scene = {
            BookShelf(year, onFile, now) { go(StatementRoute.Month(it)) }
            SceneCaption(stringResource(R.string.stm_tap_book))
        }) {
        if (shelf.months.isNotEmpty()) {
            val keys = shelf.monthsIn(year, range)
            val lines = shelf.lines.filter { it.month in keys }
            val held = shelf.months.filter { it.key in keys && it.check }
            item(key = "range") { RangeChoices(range, onRange) }
            item(key = "totals") {
                if (held.isEmpty()) MoneyInOut(shownMoney(sum(lines.map { it.inMinor }), hidden), shownMoney(sum(lines.map { it.outMinor }), hidden))
                else SoftCard(onClick = { go(StatementRoute.Papers) }) {
                    WarnMark()
                    CardWords(stringResource(R.string.stm_held), stringResource(R.string.stm_held_line, listed(held.map { it.key }.distinct().sorted().take(3).map { monthName(it) })))
                }
            }
            val unsorted = StatementShelfPolicy.biggestFirst(lines)
            item(key = "unsorted") {
                if (unsorted.isEmpty()) SoftCard { Icon(Icons.Rounded.Check, null, tint = planGood()); CardWords(stringResource(R.string.stm_all_sorted), stringResource(R.string.stm_all_sorted_line)) }
                else SoftCard(onClick = { go(StatementRoute.Biggest()) }) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.stm_where_went), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.stm_unsorted_amount, kes(sum(unsorted.map { it.totalMinor }), hidden)), color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        QuietText(stringResource(R.string.stm_start_with, statementName(unsorted.first().name), shownMoney(unsorted.first().totalMinor, hidden)))
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            val accounts = shelf.months.filter { it.key in keys }.groupBy { it.accountId }.toList()
            item(key = "accounts") {
                Column {
                    accounts.forEachIndexed { index, (account, months) ->
                        val name = shelf.accounts[account].orEmpty()
                        AccountTotalRow(name, if (range.months == null) pluralStringResource(R.plurals.stm_months, months.size, months.size)
                            else stringResource(R.string.stm_months_of, months.size, range.months),
                            if (months.any { it.check }) stringResource(R.string.stm_check_short) else shownMoney(sum(lines.filter { it.accountId == account }.map { it.outMinor }), hidden),
                            index == accounts.lastIndex) { go(StatementRoute.Street(account)) }
                    }
                }
            }
            if (accounts.size > 1) item(key = "both-papers") { QuietText(stringResource(R.string.stm_both_papers)) }
        }
        item(key = "more") {
            val apart = shelf.papers.count { it.state == PaperState.KEPT_APART || it.state == PaperState.OTHER_MONEY }
            ProfileRows(*listOfNotNull(
                ProfileItem(Icons.Rounded.BarChart, stringResource(R.string.stm_street), stringResource(R.string.stm_street_line), { go(StatementRoute.Street(null)) })
                    .takeIf { shelf.months.isNotEmpty() },
                ProfileItem(Icons.Rounded.PeopleAlt, stringResource(R.string.stm_twins), stringResource(if (twins == true) R.string.stm_twins_waiting else R.string.stm_twins_line),
                    { go(StatementRoute.Twins) }).takeIf { twins != null },
                ProfileItem(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(R.string.stm_loans_found), stringResource(R.string.stm_loans_line), { go(StatementRoute.Loans) })
                    .takeIf { shelf.lines.any { it.isLoan() } },
                ProfileItem(Icons.Rounded.FolderOpen, stringResource(R.string.stm_papers), pluralStringResource(R.plurals.stm_papers_count, shelf.papers.size, shelf.papers.size) +
                    if (apart > 0) stringResource(R.string.stm_apart_count, apart) else "", { go(StatementRoute.Papers) })
            ).toTypedArray())
        }
    }
}

@Composable
private fun AccountTotalRow(name: String, line: String, amount: String, last: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        AccountProviderMark(name)
        Column(Modifier.weight(1f)) {
            Text(shortAccountName(name), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Text(amount, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun EmptyShelfPage(year: Int, now: String, padding: PaddingValues, onBack: () -> Unit, onAdd: () -> Unit) =
    WavePage(stringResource(R.string.stm_title), PlanPageHead(stringResource(R.string.stm_your_shelf), stringResource(R.string.stm_no_books), stringResource(R.string.stm_no_books_line)),
        padding, onBack, stringResource(R.string.stm_add_first), onAdd, "statement-shelf", scene = {
            BookShelf(year, emptySet(), now) {}
            SceneCaption(stringResource(R.string.stm_bring_one))
        }) {
        item(key = "tells") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_can_tell))
                ProfileRows(ProfileItem(Icons.Rounded.CalendarMonth, stringResource(R.string.stm_tell_before), stringResource(R.string.stm_tell_before_line)),
                    ProfileItem(Icons.Rounded.BarChart, stringResource(R.string.stm_tell_cost), stringResource(R.string.stm_tell_cost_line)),
                    ProfileItem(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(R.string.stm_tell_big), stringResource(R.string.stm_tell_big_line)))
            }
        }
        item(key = "saying") { SwahiliSaying(R.string.stm_saying, R.string.stm_saying_line) }
        item(key = "private") { PrivateNote() }
    }

/** Everything without a group, from the biggest name down. */
@Composable
internal fun BiggestFirstPage(shelf: StatementShelf, year: Int, range: StatementRange, onRange: (StatementRange) -> Unit, month: String?,
    padding: PaddingValues, onBack: () -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    val keys = month?.let(::setOf) ?: shelf.monthsIn(year, range)
    val names = StatementShelfPolicy.biggestFirst(shelf.lines.filter { it.month in keys })
    val payments = names.sumOf { it.lines.size }
    val open = { at: Int -> go(StatementRoute.Sort(names.map { it.name }, at, month)) }
    WavePage(stringResource(R.string.stm_biggest), PlanPageHead(stringResource(R.string.stm_not_sorted_in, rangeName(keys)), kes(sum(names.map { it.totalMinor }), hidden),
        if (names.isEmpty()) stringResource(R.string.stm_all_sorted) else stringResource(R.string.stm_payments_to, pluralStringResource(R.plurals.stm_payments, payments, payments),
            pluralStringResource(R.plurals.stm_names, names.size, names.size))),
        padding, onBack, if (names.isEmpty()) null else stringResource(R.string.stm_start_one), { open(0) }, "statement-biggest", barActions = { HideAmountsButton() },
        scene = if (names.isEmpty()) null else ({
            val top = names.take(5)
            CoinStacks(top.map { it.totalMinor })
            SceneCaption(if (names.size <= 5) stringResource(R.string.stm_sort_all) else stringResource(R.string.stm_sort_five, StatementShelfPolicy.shareOfFirst(names, 5)))
        })) {
        if (month == null) item(key = "range") { RangeChoices(range, onRange) }
        if (names.isEmpty()) item(key = "done") { SoftCard { Icon(Icons.Rounded.Check, null, tint = planGood()); CardWords(stringResource(R.string.stm_all_sorted), stringResource(R.string.stm_all_sorted_line)) } }
        itemsIndexed(names, key = { _, name -> "name:${name.name}" }) { index, name -> RankedName(index, statementName(name.name), name.totalMinor, names.first().totalMinor, pluralStringResource(R.plurals.stm_payments, name.lines.size, name.lines.size), hidden, index == names.lastIndex) { open(index) } }
        if (names.isNotEmpty()) item(key = "note") { QuietText(stringResource(R.string.stm_rank_note)) }
    }
}

@Composable
internal fun RankedName(index: Int, name: String, totalMinor: Long, largest: Long, line: String, hidden: Boolean, last: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary) + (if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts) + planGood()
    Column {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = PesaDesignTokens.bottomBarHeight).padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${index + 1}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Column(Modifier.weight(1f)) {
                val amount = shownMoney(totalMinor, hidden)
                if (planLargeText()) { RankText(name); RankText(amount) }
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { RankText(name, Modifier.weight(1f)); RankText(amount) }
                Box(Modifier.padding(vertical = 3.dp).fillMaxWidth((totalMinor.toDouble() / largest).toFloat().coerceIn(.02f, 1f)).height(8.dp)
                    .background(colors[index % colors.size], MaterialTheme.shapes.extraSmall))
                Text(line, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
        }
        if (!last) HorizontalDivider(color = scheme.outlineVariant)
    }
}

@Composable
private fun RankText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

/** How far through the names a person is. */
@Composable
internal fun QueueDashes(at: Int, of: Int) = Column(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 16.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        // Too many names would leave no room for the dashes, so they then stand for equal parts of the queue.
        val dashes = of.coerceAtMost(20)
        repeat(dashes) { Box(Modifier.weight(1f).height(6.dp).background(if (it <= at * dashes / of) PesaDesignTokens.waveSun else PesaDesignTokens.streetKerb, MaterialTheme.shapes.extraSmall)) }
    }
    Text(stringResource(R.string.stm_name_of, at + 1, of), Modifier.padding(top = 8.dp), color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodyMedium)
}

/** What a person decided about one name. [inActivity] is set only when they asked for Activity to follow. */
internal data class SortAnswer(val lines: List<StatementLine>, val categoryId: String, val remember: Boolean, val inActivity: Pair<StatementLine, Long>?)

/** The answers that every one of these lines may take, likeliest first. */
internal fun groupsFor(lines: List<StatementLine>, shelf: StatementShelf): List<Pair<String, String>> = shelf.labels.entries.filter { (id, _) ->
    lines.isNotEmpty() && lines.all { line ->
        line.row?.let { com.kedevjimmy.pesatrack.domain.everyday.StatementFinancialPolicy.canAssignCategory(it.line, id, shelf.kinds) }
            ?: com.kedevjimmy.pesatrack.domain.statements.StatementBankCategoryLabelPolicy.canLabel(line.inMinor - line.outMinor, shelf.kinds[id].orEmpty())
    }
}.map { it.key to it.value }

/** One name, its payments and one question. [progress] is the place in the queue, or null when changing a single line. */
@Composable
internal fun SortNamePage(shelf: StatementShelf, name: String, lines: List<StatementLine>, progress: Pair<Int, Int>?, busy: Boolean, error: String?,
    findInActivity: suspend (List<StatementLine>, String) -> Pair<StatementLine, Int>?, activityId: (StatementLine) -> Long?,
    padding: PaddingValues, onBack: () -> Unit, onSkip: () -> Unit, onSave: (SortAnswer) -> Unit) {
    val hidden by balanceMaskState()
    val session = lines.map { it.key }
    val groups = remember(session, shelf.labels) { groupsFor(lines, shelf) }
    val before = remember(session, shelf) {
        if (progress == null) lines.firstOrNull()?.categoryId
        else shelf.lines.firstOrNull { it.mark == StatementMark.SORTED && it.outMinor > 0L && StatementShelfPolicy.nameOf(it.description) == name }?.categoryId
    }?.takeIf { id -> groups.any { it.first == id } }
    var chosen by remember(session) { mutableStateOf(before) }
    var all by remember(session) { mutableStateOf(false) }
    var keep by remember(session) { mutableStateOf(true) }
    var both by remember(session, chosen) { mutableStateOf(false) }
    var match by remember(session, chosen) { mutableStateOf<Pair<StatementLine, Int>?>(null) }
    LaunchedEffect(session, chosen) { chosen?.takeIf { shelf.kinds[it] == "EXPENSE" }?.let { match = findInActivity(lines, it) } }
    val labels = groups.toMap()
    val likely = (spendingTileIds(before, labels.keys.toList(), 5) + "TRANSFER".takeIf { it in labels }).filterNotNull().distinct().ifEmpty { labels.keys.take(5) }
    val shown = if (all) groups.sortedBy { it.second } else (likely + listOfNotNull(chosen)).distinct().map { it to labels.getValue(it) }
    val teachable = lines.any { it.row != null && com.kedevjimmy.pesatrack.domain.everyday.StatementFinancialPolicy.merchantKey(it.description) != null } &&
        shelf.kinds[chosen] == "EXPENSE"
    val total = sum(lines.map { it.outMinor + it.inMinor })
    WavePage(stringResource(if (progress == null) R.string.stm_change_group else R.string.stm_biggest), PlanPageHead(statementName(name), kes(total, hidden),
        pluralStringResource(R.plurals.stm_payments, lines.size, lines.size)), padding, onBack,
        chosen?.let { stringResource(R.string.det_save_as, labels.getValue(it)) } ?: stringResource(R.string.det_pick_one),
        { chosen?.let { onSave(SortAnswer(lines, it, keep && teachable && progress != null, if (both) match?.first?.let { line -> activityId(line)?.let { id -> line to id } } else null)) } },
        "statement-sort", actionEnabled = chosen != null && !busy, barActions = { HideAmountsButton() },
        other = if (progress == null) null else stringResource(R.string.stm_skip) to { if (!busy) onSkip() },
        scene = progress?.let { (at, of) -> { QueueDashes(at, of) } }) {
        if (error != null) item(key = "error") { ProfileHint(error, Icons.Rounded.PriorityHigh) }
        item(key = "question") {
            if (groups.isEmpty()) ProfileHint(stringResource(R.string.stm_cannot_group))
            else GroupQuestion(shown, before?.takeIf { progress != null }?.let(labels::getValue), chosen, !busy, { chosen = it }, if (all || shown.size == groups.size) null else ({ all = true }))
        }
        item(key = "payments") {
            Column { lines.forEachIndexed { index, line -> PlanFactRow(planDate(line.at, "d MMMM yyyy"), kes(line.outMinor + line.inMinor, hidden), last = index == lines.lastIndex) } }
        }
        item(key = "remember") {
            ProfileRows(*listOfNotNull(
                ProfileItem(null, stringResource(R.string.det_remember, statementName(name)), stringResource(R.string.stm_remember_line), checked = keep, enabled = !busy, onToggle = { keep = it })
                    .takeIf { teachable && progress != null },
                match?.let { ProfileItem(null, stringResource(R.string.stm_activity_too), stringResource(R.string.stm_activity_too_line, it.second), checked = both, enabled = !busy, onToggle = { on -> both = on }) }
            ).toTypedArray())
        }
        if (lines.any { it.bank }) item(key = "bank") { QuietText(stringResource(R.string.stm_bank_sort)) }
        item(key = "same") { QuietText(stringResource(R.string.stm_sort_note)) }
    }
}

/** A month's open book. */
@Composable
internal fun StatementMonthPage(shelf: StatementShelf, key: String, padding: PaddingValues, onBack: () -> Unit, onMonth: (String) -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    val lines = shelf.lines.filter { it.month == key }
    val papers = shelf.months.filter { it.key == key }
    val out = StatementShelfPolicy.moneyOut(lines)
    val unsorted = lines.any { it.mark == StatementMark.UNSORTED }
    val onFile = shelf.months.map { it.key }.distinct().sorted()
    WavePage(monthName(key, if (planLargeText()) "MMM yyyy" else "MMMM yyyy"), PlanPageHead("", "", ""), padding, onBack,
        if (unsorted) stringResource(R.string.stm_sort_month) else pluralStringResource(R.plurals.stm_see_lines, lines.size, lines.size),
        { go(if (unsorted) StatementRoute.Biggest(key) else StatementRoute.Lines(key)) }, "statement-month", barActions = {
            HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, R.string.stm_earlier_month, onFile.lastOrNull { it < key }?.let { { onMonth(it) } })
            HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, R.string.stm_later_month, onFile.firstOrNull { it > key }?.let { { onMonth(it) } })
        }, scene = { OpenBook(shownMoney(sum(lines.map { it.inMinor }), hidden), shownMoney(sum(lines.map { it.outMinor }), hidden)) },
        other = if (unsorted) pluralStringResource(R.plurals.stm_see_lines, lines.size, lines.size) to { go(StatementRoute.Lines(key)) } else null) {
        if (papers.any { it.check }) item(key = "check") {
            SoftCard(onClick = { go(StatementRoute.Papers) }) { WarnMark(); CardWords(stringResource(R.string.stm_month_check), stringResource(R.string.stm_month_check_line)) }
        }
        if (out.isNotEmpty()) item(key = "where") {
            val scheme = MaterialTheme.colorScheme
            val named = listOf(scheme.primary) + (if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts) + planGood()
            val top = if (out.size <= 6) out else out.take(5)
            val rest = sum(out.drop(top.size).map { it.totalMinor })
            val total = sum(out.map { it.totalMinor })
            val slices = top.mapIndexed { index, group -> Triple(markLabel(group.mark, group.categoryId, shelf.labels), group.totalMinor,
                if (group.mark == StatementMark.UNSORTED) scheme.onSurfaceVariant else named[index % named.size]) } +
                listOfNotNull(Triple(stringResource(R.string.rpt_ring_other), rest, scheme.outline).takeIf { rest > 0L })
            val legend = @Composable { modifier: Modifier ->
                Column(modifier) {
                    slices.forEachIndexed { index, (label, amount, color) ->
                        val group = top.getOrNull(index)
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { go(if (group == null) StatementRoute.Lines(key, moneyOut = true)
                            else StatementRoute.Lines(key, mark = group.mark, category = group.categoryId, moneyOut = true)) }.heightIn(min = 36.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(11.dp).background(color, MaterialTheme.shapes.extraSmall))
                            Text(label, Modifier.weight(1f), color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                            Text(shownMoney(amount, hidden), color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            val fractions = slices.map { (it.second.toDouble() / total).toFloat() }
            if (planLargeText()) Column(horizontalAlignment = Alignment.CenterHorizontally) { Chapati(fractions, slices.map { it.third }); legend(Modifier.fillMaxWidth()) }
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Chapati(fractions, slices.map { it.third }, 132.dp)
                legend(Modifier.weight(1f))
            }
        }
        item(key = "facts") {
            val biggest = lines.filter { it.outMinor > 0L && it.mark != StatementMark.OWN_ACCOUNT }.maxByOrNull { it.outMinor }
            val fees = out.firstOrNull { it.mark == StatementMark.FEE }
            val own = out.firstOrNull { it.mark == StatementMark.OWN_ACCOUNT }
            Column {
                biggest?.let { PlanFactRow(stringResource(R.string.stm_biggest_payment), stringResource(R.string.stm_amount_to, shownMoney(it.outMinor, hidden), it.title()),
                    last = fees == null && own == null, onClick = { go(StatementRoute.Line(it.key)) }) }
                fees?.let { PlanFactRow(stringResource(R.string.stm_fees), kes(it.totalMinor, hidden), last = own == null, onClick = { go(StatementRoute.Lines(key, mark = StatementMark.FEE)) }) }
                own?.let { PlanFactRow(stringResource(R.string.stm_own_accounts), kes(it.totalMinor, hidden), last = true, onClick = { go(StatementRoute.Lines(key, mark = StatementMark.OWN_ACCOUNT)) }) }
            }
        }
        item(key = "papers") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_month_papers))
                ProfileRows(*papers.map { paper ->
                    val count = lines.count { it.accountId == paper.accountId }
                    val read = pluralStringResource(R.plurals.stm_lines, count, count)
                    ProfileItem(Icons.Rounded.Description, stringResource(R.string.stm_paper_of, shortAccountName(shelf.accounts[paper.accountId].orEmpty())), when {
                        paper.papers > 1 && paper.joined -> stringResource(R.string.stm_joined, read, paper.papers)
                        paper.papers > 1 -> stringResource(R.string.stm_fuller, read, paper.papers)
                        paper.check -> read
                        else -> stringResource(R.string.stm_all_match, read)
                    }, { go(StatementRoute.Lines(key, paper.accountId)) })
                }.toTypedArray())
            }
        }
        if (papers.size > 1) item(key = "both-papers") { QuietText(stringResource(R.string.stm_both_papers)) }
    }
}

/** A street of months. The tallest building is the month that cost the most. */
@Composable
internal fun StatementStreetPage(shelf: StatementShelf, account: String?, year: Int, range: StatementRange, onRange: (StatementRange) -> Unit, now: String,
    padding: PaddingValues, onBack: () -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    val months = shelf.months.filter { account == null || it.accountId == account }
    val lines = shelf.lines.filter { account == null || it.accountId == account }
    val onFile = months.map { it.key }.toSet()
    val shownRange = if (range == StatementRange.MONTH) StatementRange.SIX_MONTHS else range
    val end = onFile.filter { it.startsWith("$year-") }.maxOrNull() ?: onFile.maxOrNull() ?: return
    // A year on file reads January to December, like the shelf.
    val keys = when (shownRange) {
        StatementRange.ALL -> onFile
        StatementRange.YEAR -> (1..12).map { StatementShelfPolicy.key(end.take(4).toInt(), it) }.toSet()
        else -> StatementShelfPolicy.months(end, shownRange).orEmpty()
    }
    val spent = onFile.filter { it in keys }.sorted().associateWith { key -> sum(lines.filter { it.month == key }.map { it.outMinor }) }
    val held = months.filter { it.key in keys && it.check }
    val plots = if (shownRange == StatementRange.ALL) spent.entries.groupBy { it.key.take(4) }.entries.toList().takeLast(12).map { (each, all) ->
        val amount = sum(all.map { it.value })
        MonthPlot(each, stringResource(R.string.stm_plot_said, each, kes(amount, hidden)), amount, false, null)
    } else keys.sorted().map { key ->
        val amount = spent[key]
        val name = monthName(key, "MMMM yyyy")
        MonthPlot(monthName(key, "MMM"), if (amount == null) stringResource(if (key >= now) R.string.stm_book_waiting else R.string.stm_book_missing, name)
            else stringResource(R.string.stm_plot_said, name, kes(amount, hidden)), amount, key >= now, amount?.let { { go(StatementRoute.Month(key)) } })
    }
    WavePage(stringResource(R.string.stm_street), PlanPageHead(
        account?.let { stringResource(R.string.stm_out_of, shortAccountName(shelf.accounts[it].orEmpty()), rangeName(spent.keys)) } ?: stringResource(R.string.stm_out_in, rangeName(spent.keys)),
        kes(sum(spent.values.toList()), hidden), pluralStringResource(R.plurals.stm_from_months, spent.size, spent.size)), padding, onBack, null, {}, "statement-street",
        barActions = { HideAmountsButton() }, scene = { MonthStreet(plots, hidden) }) {
        item(key = "range") { RangeChoices(shownRange, onRange, withMonth = false) }
        if (held.isNotEmpty()) item(key = "check") {
            SoftCard(onClick = { go(StatementRoute.Papers) }) { WarnMark(); CardWords(stringResource(R.string.stm_month_check), stringResource(R.string.stm_month_check_line)) }
        }
        val high = spent.maxByOrNull { it.value }
        val low = spent.minByOrNull { it.value }
        if (high != null && low != null) item(key = "facts") {
            Column {
                PlanFactRow(stringResource(R.string.stm_highest), stringResource(R.string.stm_month_amount, monthName(high.key), shownMoney(high.value, hidden)), onClick = { go(StatementRoute.Month(high.key)) })
                PlanFactRow(stringResource(R.string.stm_lowest), stringResource(R.string.stm_month_amount, monthName(low.key), shownMoney(low.value, hidden)), onClick = { go(StatementRoute.Month(low.key)) })
                PlanFactRow(stringResource(R.string.stm_usual), shownMoney(sum(spent.values.toList()) / spent.size, hidden), last = true)
            }
        }
        val latest = spent.keys.maxOrNull()
        val moved = latest?.let { StatementShelfPolicy.moved(lines, onFile, it) }.orEmpty()
        if (latest != null && moved.isNotEmpty()) item(key = "moved") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_moved))
                QuietText(stringResource(R.string.stm_moved_line, monthName(latest), monthName(StatementShelfPolicy.before(latest))))
                moved.forEachIndexed { index, (id, change) ->
                    val label = shelf.labels[id].orEmpty()
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { go(StatementRoute.Lines(latest, account, StatementMark.SORTED, id)) }
                        .heightIn(min = PesaDesignTokens.bottomBarHeight), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                        CategoryMark(categoryIconVisual(label))
                        CardWords(label, stringResource(if (change > 0L) R.string.stm_more_than else R.string.stm_less_than, monthName(StatementShelfPolicy.before(latest))))
                        Text(if (hidden) PLAN_MASK else (if (change > 0L) "+" else "") + KesMoneyFormat.number(change), color = if (change > 0L) MaterialTheme.colorScheme.onSurface else planGood(),
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    if (index != moved.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        item(key = "dotted") { QuietText(stringResource(R.string.stm_dotted)) }
        if (shownRange == StatementRange.ALL) item(key = "years") {
            ProfileRows(*spent.entries.reversed().map { (key, amount) -> ProfileItem(null, monthName(key, "MMMM yyyy"), "", { go(StatementRoute.Month(key)) }, value = shownMoney(amount, hidden)) }.toTypedArray())
        }
    }
}

private enum class LineOrder(val label: Int) { BIGGEST(R.string.stm_biggest), NEWEST(R.string.stm_newest), IN(R.string.stm_money_in), UNSORTED(R.string.stm_not_sorted_chip) }

/** Every line, as printed, with a search. */
@Composable
internal fun StatementLinesPage(shelf: StatementShelf, only: StatementRoute.Lines, padding: PaddingValues, onBack: () -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    var words by rememberSaveable(only.toString()) { mutableStateOf("") }
    var order by rememberSaveable(only.toString()) { mutableStateOf(LineOrder.BIGGEST) }
    val within = remember(shelf, only) {
        shelf.lines.filter { (only.month == null || it.month == only.month) && (only.account == null || it.accountId == only.account) &&
            (only.mark == null || it.mark == only.mark) && (only.category == null || it.categoryId == only.category) && (!only.moneyOut || it.outMinor > 0L) }
    }
    val found = remember(within, words, order) {
        val text = words.trim()
        within.filter { line -> (text.isEmpty() || line.description.contains(text, true) || line.reference.contains(text, true)) && when (order) {
            LineOrder.IN -> line.inMinor > 0L
            LineOrder.UNSORTED -> line.mark == StatementMark.UNSORTED
            else -> true
        } }.let { rows -> if (order == LineOrder.NEWEST) rows else rows.sortedByDescending { it.inMinor + it.outMinor } }
    }
    WavePage(only.month?.let { stringResource(R.string.stm_lines_of, monthName(it)) } ?: stringResource(R.string.stm_all_lines), PlanPageHead(
        only.mark?.let { markLabel(it, only.category, shelf.labels) } ?: listed(within.map { it.accountId }.distinct().map { shortAccountName(shelf.accounts[it].orEmpty()) }),
        pluralStringResource(R.plurals.stm_lines, found.size, found.size), stringResource(R.string.stm_as_printed)), padding, onBack, null, {}, "statement-lines", barActions = { HideAmountsButton() }) {
        item(key = "search") {
            OutlinedTextField(words, { words = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text(stringResource(R.string.stm_search_hint)) })
        }
        item(key = "order") {
            Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(8.dp)) {
                LineOrder.entries.forEach { each ->
                    val on = each == order
                    Box(Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                        .selectable(on, role = Role.RadioButton) { order = each }.padding(horizontal = 14.dp), Alignment.Center) {
                        Text(stringResource(each.label), color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (found.isEmpty()) item(key = "none") { QuietText(stringResource(R.string.stm_no_lines)) }
        items(found, key = { it.key }) { line -> StatementLineRow(line, shelf, hidden) { go(StatementRoute.Line(line.key)) } }
    }
}

@Composable
private fun StatementLineRow(line: StatementLine, shelf: StatementShelf, hidden: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val label = markLabel(line.mark, line.categoryId, shelf.labels)
    val amount = when {
        hidden -> PLAN_MASK
        line.inMinor > 0L -> "+" + KesMoneyFormat.number(line.inMinor)
        else -> KesMoneyFormat.number(line.outMinor)
    }
    val tint = when { line.inMinor > 0L -> planGood(); line.mark == StatementMark.OWN_ACCOUNT -> scheme.onSurfaceVariant; else -> scheme.onSurface }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        CategoryMark(categoryIconVisual(label))
        Column(Modifier.weight(1f)) {
            Text(line.title(), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.stm_date_group, planDate(line.at, "d MMM yyyy"), label), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (planLargeText()) Text(amount, color = tint, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        if (!planLargeText()) Text(amount, color = tint, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** One line of a paper, exactly as it was printed. */
@Composable
internal fun StatementLinePage(shelf: StatementShelf, line: StatementLine, activityId: Long?, padding: PaddingValues, onBack: () -> Unit,
    onOpenActivity: (Long) -> Unit, onChange: () -> Unit) {
    val hidden by balanceMaskState()
    var printed by remember(line.key) { mutableStateOf(false) }
    val groupable = remember(line.key, shelf) { groupsFor(listOf(line), shelf).isNotEmpty() }
    val moved = line.inMinor + line.outMinor
    WavePage(stringResource(R.string.stm_line), PlanPageHead(line.title(), kes(moved, hidden), stringResource(when {
        line.inMinor > 0L -> R.string.stm_came_in
        line.outMinor > 0L -> R.string.stm_went_out
        else -> R.string.stm_note_line
    }, planDate(line.at, "d MMMM yyyy, h:mm a"))), padding, onBack,
        if (groupable) stringResource(if (line.mark == StatementMark.UNSORTED) R.string.stm_sort_this else R.string.stm_change_group) else null, onChange, "statement-line",
        barActions = { HideAmountsButton() }) {
        item(key = "facts") {
            Column {
                PlanFactRow(stringResource(R.string.stm_group), markLabel(line.mark, line.categoryId, shelf.labels))
                line.row?.takeIf { it.reportAmountMinor != it.amountMinor }?.let { PlanFactRow(stringResource(R.string.stm_your_share), kes(it.reportAmountMinor, hidden)) }
                PlanFactRow(stringResource(R.string.stm_paper), shortAccountName(shelf.accounts[line.accountId].orEmpty()))
                if (line.reference.isNotBlank()) PlanFactRow(stringResource(R.string.stm_code), if (line.reference.length < 7) line.reference else line.reference.take(4) + "••" + line.reference.takeLast(2))
                PlanFactRow(stringResource(R.string.stm_balance), kes(line.balanceMinor, hidden))
                PlanFactRow(stringResource(R.string.stm_place), stringResource(R.string.stm_page_line, line.page, line.number), last = true)
            }
        }
        if (activityId != null) item(key = "activity") {
            SoftCard(onClick = { onOpenActivity(activityId) }) { Icon(Icons.Rounded.Check, null, tint = planGood()); CardWords(stringResource(R.string.stm_in_activity), stringResource(R.string.stm_in_activity_line)) }
        }
        item(key = "words") {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding), Arrangement.spacedBy(8.dp)) {
                    Text(line.description, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                    if (line.cells.isNotEmpty() && !hidden) {
                        TextButton({ printed = !printed }) { Text(stringResource(if (printed) R.string.stm_hide_cells else R.string.stm_show_cells)) }
                        if (printed) line.cells.filter { it.isNotBlank() }.forEach { QuietText(it) }
                    }
                }
            }
        }
        if (line.bank) item(key = "bank") { QuietText(stringResource(R.string.stm_bank_sort)) }
    }
}

/** What each saved file is, and the ones kept out of every total. */
@Composable
internal fun SavedPapersPage(shelf: StatementShelf, padding: PaddingValues, onBack: () -> Unit, onAdd: () -> Unit, onRemove: (StatementPaper) -> Unit, go: (StatementRoute) -> Unit) {
    val total = shelf.papers.sumOf { it.lines }
    val oldest = shelf.papers.minOfOrNull { it.firstAt }
    WavePage(stringResource(R.string.stm_papers), PlanPageHead(stringResource(R.string.stm_on_phone), pluralStringResource(R.plurals.stm_papers_count, shelf.papers.size, shelf.papers.size),
        if (oldest == null) "" else stringResource(R.string.stm_back_to, pluralStringResource(R.plurals.stm_lines, total, total), planDate(oldest, "MMMM yyyy"))),
        padding, onBack, stringResource(R.string.stm_add), onAdd, "statement-papers") {
        val apart = shelf.papers.filter { it.state == PaperState.KEPT_APART || it.state == PaperState.OTHER_MONEY }
        val kept = shelf.papers - apart.toSet()
        if (kept.isNotEmpty()) item(key = "papers") { Column { kept.forEachIndexed { index, paper -> PaperRow(paper, shelf, index == kept.lastIndex, onRemove.takeIf { paper.batch != null }) } } }
        val checks = shelf.months.filter { it.check }
        if (checks.isNotEmpty()) item(key = "checks") {
            SoftCard {
                WarnMark()
                CardWords(stringResource(R.string.stm_needs_look), stringResource(if (checks.any { it.papers > 1 }) R.string.stm_overlap_line else R.string.stm_unproved_line,
                    listed(checks.map { it.key }.distinct().sorted().take(3).map { monthName(it, "MMMM yyyy") })))
            }
        }
        if (apart.isNotEmpty()) item(key = "apart") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_apart))
                QuietText(stringResource(R.string.stm_apart_line))
                ProfileRows(*apart.map { paper -> ProfileItem(Icons.Rounded.Description, paperSpan(paper), stringResource(if (paper.state == PaperState.OTHER_MONEY) R.string.stm_other_money
                    else R.string.stm_paper_line, shortAccountName(shelf.accounts[paper.accountId].orEmpty()), pluralStringResource(R.plurals.stm_lines, paper.lines, paper.lines)),
                    { go(StatementRoute.KeptApart(paper.id)) }.takeIf { paper.state == PaperState.KEPT_APART }) }.toTypedArray())
            }
        }
        item(key = "note") { QuietText(stringResource(R.string.stm_take_out_note)) }
    }
}

@Composable
internal fun paperSpan(paper: StatementPaper): String {
    val first = planDate(paper.firstAt, "yyyy-MM")
    val last = planDate(paper.lastAt, "yyyy-MM")
    return rangeName(listOf(first, last))
}

@Composable
private fun PaperRow(paper: StatementPaper, shelf: StatementShelf, last: Boolean, onRemove: ((StatementPaper) -> Unit)?) {
    val name = shelf.accounts[paper.accountId].orEmpty()
    val large = planLargeText()
    val takeOut = @Composable { if (onRemove != null) TextButton({ onRemove(paper) }) { Text(stringResource(R.string.stm_take_out), fontWeight = FontWeight.Bold) } }
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            AccountProviderMark(name)
            Column(Modifier.weight(1f)) {
                Text(paperSpan(paper), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.stm_paper_line, shortAccountName(name), pluralStringResource(R.plurals.stm_lines, paper.lines, paper.lines)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (paper.state == PaperState.NUMBER_DIFFERS) Text(stringResource(R.string.stm_number_differs), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (large) takeOut()
            }
            if (!large) takeOut()
        }
        if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A loan, or money lent to someone, that a paper shows. */
internal fun StatementLine.isLoan(): Boolean = row?.debtProvider != null || categoryId == "MONEY_LENT" || categoryId == "RECEIVABLE_REPAYMENT"

/** What the papers say was borrowed, paid back and lent. History only. */
@Composable
internal fun StatementLoansPage(shelf: StatementShelf, padding: PaddingValues, onBack: () -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    val lines = shelf.lines.filter { it.isLoan() }
    val loans = lines.filter { it.row?.debtProvider != null }.groupBy { it.row?.debtProvider.orEmpty() }
    fun total(rows: List<StatementLine>, action: StatementDebtAction) = sum(rows.filter { it.row?.debtAction == action }.map { it.inMinor + it.outMinor })
    WavePage(stringResource(R.string.stm_loans_found), PlanPageHead(stringResource(R.string.stm_on_papers), pluralStringResource(R.plurals.stm_lines, lines.size, lines.size),
        stringResource(R.string.stm_loans_history)), padding, onBack, null, {}, "statement-loans", barActions = { HideAmountsButton() }) {
        val lent = lines.filter { it.categoryId == "MONEY_LENT" }
        val back = lines.filter { it.categoryId == "RECEIVABLE_REPAYMENT" }
        if (lent.isNotEmpty() || back.isNotEmpty()) item(key = "lent") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_you_lent))
                PlanFactRow(stringResource(R.string.stm_lent), kes(sum(lent.map { it.outMinor }), hidden))
                PlanFactRow(stringResource(R.string.stm_paid_back), kes(sum(back.map { it.inMinor }), hidden), last = true)
            }
        }
        items(loans.entries.toList(), key = { "loan:${it.key}" }) { (lender, rows) ->
            Column {
                PlanPageHeading(lender)
                PlanFactRow(stringResource(R.string.stm_borrowed), kes(total(rows, StatementDebtAction.BORROWED), hidden))
                PlanFactRow(stringResource(R.string.stm_you_paid_back), kes(total(rows, StatementDebtAction.REPAID), hidden))
                PlanFactRow(stringResource(R.string.stm_loan_cost), kes(total(rows, StatementDebtAction.CHARGE), hidden), last = true)
                rows.forEach { line ->
                    PlanFactRow(stringResource(R.string.stm_date_group, planDate(line.at, "d MMM yyyy"), stringResource(when (line.row?.debtAction) {
                        StatementDebtAction.BORROWED -> R.string.stm_borrowed
                        StatementDebtAction.REPAID -> R.string.stm_you_paid_back
                        StatementDebtAction.CHARGE -> R.string.stm_loan_cost
                        null -> R.string.stm_to_check
                    })), kes(line.inMinor + line.outMinor, hidden), onClick = { go(StatementRoute.Line(line.key)) })
                }
            }
        }
        item(key = "note") { QuietText(stringResource(R.string.stm_loans_note)) }
    }
}
