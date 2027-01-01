package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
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
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import java.util.Locale

/** Where a person can be inside Statements. */
internal sealed interface StatementRoute {
    data object Shelf : StatementRoute
    data class Bank(val account: String) : StatementRoute
    data class Went(val months: Set<String>? = null, val account: String? = null, val unsorted: Boolean = false, val byName: Boolean = true) : StatementRoute
    data class Name(val names: List<String>, val at: Int) : StatementRoute
    data class Regroup(val line: String) : StatementRoute
    data class Month(val key: String) : StatementRoute
    data class Lines(val months: Set<String>? = null, val account: String? = null, val mark: StatementMark? = null, val category: String? = null,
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
internal fun kes(minor: Long, hidden: Boolean): String = if (hidden) PLAN_MASK else KesMoneyFormat.amount(minor)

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
internal fun RangeChoices(range: StatementRange, onRange: (StatementRange) -> Unit) =
    WaveChoices(listOf(StatementRange.MONTH to stringResource(R.string.stm_month), StatementRange.SIX_MONTHS to stringResource(R.string.stm_six),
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
internal fun listed(names: List<String>): String = if (names.size < 2) names.firstOrNull().orEmpty()
    else stringResource(R.string.stm_and, names.dropLast(1).joinToString(", "), names.last())

@Composable
internal fun HeaderArrow(icon: ImageVector, label: Int, onClick: (() -> Unit)?) = IconButton({ onClick?.invoke() }, enabled = onClick != null) {
    Icon(icon, stringResource(label), tint = PesaDesignTokens.waveOnHeader.copy(alpha = if (onClick == null) .35f else 1f))
}

/** Everything the person's statements add up to. Money moved between their own accounts is in no total here. */
@Composable
internal fun StatementShelfPage(shelf: StatementShelf, year: Int, onYear: (Int) -> Unit, range: StatementRange, onRange: (StatementRange) -> Unit, now: String,
    twins: Boolean?, padding: PaddingValues, onBack: () -> Unit, onAdd: () -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    if (shelf.months.isEmpty() && shelf.papers.isEmpty()) return EmptyShelfPage(padding, onBack, onAdd)
    val scheme = MaterialTheme.colorScheme
    val keys = remember(shelf, year, range) { shelf.monthsIn(year, range) }
    val months = shelf.months.filter { it.key in keys }
    val lines = remember(shelf, keys) { shelf.lines.filter { it.month in keys } }
    val spent = remember(lines) { StatementShelfPolicy.left(lines) }
    val held = months.filter { it.check }
    val bars = statementBars(shelf, null, year, range, now, hidden, onYear, go)
    WavePage(stringResource(R.string.stm_title), when {
        months.isEmpty() -> PlanPageHead("", "", stringResource(R.string.stm_no_totals))
        held.isNotEmpty() -> PlanPageHead("", "", stringResource(R.string.stm_held))
        else -> PlanPageHead(stringResource(R.string.stm_you_spent_in, rangeName(months.map { it.key })), kes(sum(spent.map { it.outMinor }), hidden),
            stringResource(R.string.stm_in_total, shownMoney(sum(StatementShelfPolicy.cameIn(lines).map { it.inMinor }), hidden)))
    }, padding, onBack, stringResource(R.string.stm_add), onAdd, "statement-shelf", barActions = {
        HeaderArrow(Icons.Rounded.Search, R.string.stm_search) { go(StatementRoute.Lines()) }
        HideAmountsButton()
    }, scene = if (bars.isEmpty()) null else ({ MonthBars(bars, legend = true) })) {
        if (months.isNotEmpty()) {
            item(key = "range") { RangeChoices(range, onRange) }
            if (held.isNotEmpty()) item(key = "held") { HeldCard(held.map { it.key }, go) }
            item(key = "accounts") {
                Column {
                    PlanPageHeading(stringResource(R.string.stm_your_accounts))
                    RowsCard(months.groupBy { it.accountId }.map { (account, mine) -> {
                        val name = shelf.accounts[account].orEmpty()
                        val there = mine.mapTo(HashSet()) { it.key }
                        val missing = keys.filter { it !in there && it < now }
                        val all = lines.filter { it.accountId == account }
                        val check = mine.any { it.check }
                        val warns = check || missing.size == 1
                        MoneyRow(shortAccountName(name), if (check) "" else shownMoney(sum(all.map { it.outMinor }), hidden), { go(StatementRoute.Bank(account)) },
                            line = when {
                                check -> stringResource(R.string.stm_check_short)
                                missing.size == 1 -> stringResource(R.string.stm_one_missing, monthName(missing.single()))
                                range.months == null -> pluralStringResource(R.plurals.stm_months, mine.size, mine.size)
                                else -> stringResource(R.string.stm_months_of, mine.size, range.months)
                            }, lineTint = if (warns) warnInk() else Color.Unspecified, below = if (check) null else "+" + shownMoney(sum(all.map { it.inMinor }), hidden)) { AccountProviderMark(name) }
                    } })
                }
            }
            val moved = StatementShelfPolicy.movedMinor(lines)
            if (moved > 0L) item(key = "moved") { QuietText(stringResource(R.string.stm_moved_note, shownMoney(moved, hidden))) }
            val unsorted = StatementShelfPolicy.biggestFirst(lines)
            item(key = "unsorted") {
                if (unsorted.isEmpty()) SoftCard { Icon(Icons.Rounded.Check, null, tint = planGood()); CardWords(stringResource(R.string.stm_all_sorted), stringResource(R.string.stm_all_sorted_line)) }
                else SortCard(stringResource(R.string.stm_unsorted_amount, shownMoney(sum(unsorted.map { it.totalMinor }), hidden)),
                    if (unsorted.size <= 5) pluralStringResource(R.plurals.stm_names, unsorted.size, unsorted.size)
                    else stringResource(R.string.stm_names_hold, unsorted.size, StatementShelfPolicy.shareOfFirst(unsorted, 5)),
                    { go(StatementRoute.Went(unsorted = true)) }) { go(StatementRoute.Name(unsorted.map { it.name }, 0)) }
            }
            if (held.isEmpty() && spent.isNotEmpty()) item(key = "where") {
                val parts = wentParts(StatementShelfPolicy.moneyOut(spent), shelf.labels)
                val total = sum(parts.map { it.totalMinor })
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlanPageHeading(stringResource(R.string.stm_where)) {
                        TextButton({ go(StatementRoute.Went(byName = false)) }) { Text(stringResource(R.string.stm_see_all), fontWeight = FontWeight.Bold) }
                    }
                    PartsBar(parts)
                    RowsCard(parts.map { part -> {
                        MoneyRow(part.label, shownMoney(part.totalMinor, hidden), { go(part.open(keys, null)) }, side = percent(part.totalMinor, total), arrow = false) {
                            Box(Modifier.size(12.dp).background(part.tint, MaterialTheme.shapes.extraSmall))
                        }
                    } })
                }
            }
        }
        item(key = "more") {
            val apart = shelf.papers.count { it.state == PaperState.KEPT_APART || it.state == PaperState.OTHER_MONEY }
            Column {
                PlanPageHeading(stringResource(R.string.stm_more))
                RowBox(*listOfNotNull(
                    ProfileItem(Icons.Rounded.Description, stringResource(R.string.stm_papers), pluralStringResource(R.plurals.stm_papers_count, shelf.papers.size, shelf.papers.size) +
                        if (apart > 0) stringResource(R.string.stm_apart_count, apart) else "", { go(StatementRoute.Papers) }),
                    ProfileItem(Icons.Rounded.PeopleAlt, stringResource(R.string.stm_twins), stringResource(if (twins == true) R.string.stm_twins_waiting else R.string.stm_twins_none),
                        { go(StatementRoute.Twins) }).takeIf { twins != null },
                    ProfileItem(Icons.AutoMirrored.Rounded.HelpOutline, stringResource(R.string.stm_loans_found), stringResource(R.string.stm_loans_short), { go(StatementRoute.Loans) })
                        .takeIf { shelf.lines.any { it.isLoan() } }).toTypedArray())
            }
        }
    }
}

/**
 * The bars for a range that ends where [monthsIn] ends. One month alone says little, so Month still draws six.
 * More than a year of statements is drawn as years, and a year opens with a tap.
 */
@Composable
private fun statementBars(shelf: StatementShelf, account: String?, year: Int, range: StatementRange, now: String, hidden: Boolean, onYear: (Int) -> Unit,
    go: (StatementRoute) -> Unit): List<MonthBar> {
    val mine = shelf.months.filter { account == null || it.accountId == account }
    // The same months as the figures above, so a bank that has no statement for the newest one shows a gap.
    val last = shelf.monthsIn(year, StatementRange.MONTH).firstOrNull() ?: return emptyList()
    val byMonth = remember(shelf, account) {
        shelf.lines.filter { account == null || it.accountId == account }.groupBy { it.month }
            .mapValues { (_, all) ->
                if (account != null) sum(all.map { it.outMinor }) to null
                else sum(StatementShelfPolicy.left(all).map { it.outMinor }) to sum(StatementShelfPolicy.cameIn(all).map { it.inMinor })
            }
    }
    val held = mine.filter { it.check }.mapTo(HashSet()) { it.key }
    val onFile = mine.map { it.key }.distinct().sorted()
    val said = @Composable { name: String, out: Long, into: Long? ->
        if (into == null) stringResource(R.string.stm_bar_out, name, kes(out, hidden)) else stringResource(R.string.stm_bar_both, name, kes(out, hidden), kes(into, hidden))
    }
    val year12 = StatementShelfPolicy.months(last, StatementRange.YEAR).orEmpty()
    if (range == StatementRange.ALL && onFile.any { it !in year12 }) {
        val years = onFile.groupBy { it.take(4) }.toList().takeLast(12)
        return years.map { (each, keys) ->
            if (keys.any { it in held }) MonthBar(each, stringResource(R.string.stm_bar_held, each), null, now = each == years.last().first, sign = "!") { onYear(each.toInt()) }
            else {
                val out = sum(keys.mapNotNull { byMonth[it]?.first })
                val into = if (account != null) null else sum(keys.mapNotNull { byMonth[it]?.second })
                MonthBar(each, said(each, out, into), out, into, each == years.last().first) { onYear(each.toInt()) }
            }
        }
    }
    val keys = (if (range == StatementRange.MONTH) StatementShelfPolicy.months(last, StatementRange.SIX_MONTHS) else if (range == StatementRange.ALL) year12.filter { it >= (onFile.firstOrNull() ?: last) }
        else StatementShelfPolicy.months(last, range)).orEmpty().sorted()
    return keys.map { key ->
        val name = monthName(key, "MMMM yyyy")
        val short = monthName(key, "MMM")
        val amounts = byMonth[key]
        when {
            key !in onFile -> MonthBar(short, stringResource(if (key >= now) R.string.stm_book_waiting else R.string.stm_book_missing, name), null, now = key == last, sign = if (key >= now) "…" else "?")
            key in held -> MonthBar(short, stringResource(R.string.stm_bar_held, name), null, now = key == last, sign = "!") { go(StatementRoute.Month(key)) }
            else -> MonthBar(short, said(name, amounts?.first ?: 0L, if (account == null) amounts?.second ?: 0L else null), amounts?.first ?: 0L, if (account == null) amounts?.second ?: 0L else null,
                key == last) { go(StatementRoute.Month(key)) }
        }
    }
}

/** One account alone: everything that left it and entered it, its own moves too. */
@Composable
internal fun StatementBankPage(shelf: StatementShelf, account: String, year: Int, onYear: (Int) -> Unit, range: StatementRange, onRange: (StatementRange) -> Unit, now: String,
    padding: PaddingValues, onBack: () -> Unit, onAdd: () -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    val name = shelf.accounts[account].orEmpty()
    val keys = remember(shelf, year, range) { shelf.monthsIn(year, range) }
    val months = shelf.months.filter { it.accountId == account && it.key in keys }
    val mine = remember(shelf, account) { shelf.lines.filter { it.accountId == account } }
    val lines = remember(mine, keys) { mine.filter { it.month in keys } }
    val held = months.filter { it.check }
    val bars = statementBars(shelf, account, year, range, now, hidden, onYear, go)
    WavePage(shortAccountName(name), PlanPageHead("", "", when { held.isNotEmpty() -> stringResource(R.string.stm_held); months.isEmpty() -> stringResource(R.string.stm_none_here); else -> rangeName(months.map { it.key }) }), padding, onBack,
        stringResource(R.string.stm_add), onAdd, "statement-bank", barActions = {
            HeaderArrow(Icons.Rounded.Search, R.string.stm_search) { go(StatementRoute.Lines(account = account)) }
            HideAmountsButton()
        }, mark = { AccountProviderMark(name, Modifier.size(36.dp), small = true) }, above = if (held.isNotEmpty() || months.isEmpty()) null else ({
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 2.dp), Arrangement.spacedBy(24.dp)) {
                HeadFigure(R.string.stm_money_out, shownMoney(sum(lines.map { it.outMinor }), hidden), PesaDesignTokens.waveOnHeader, if (planLargeText()) Modifier.fillMaxWidth() else Modifier.weight(1f))
                HeadFigure(R.string.stm_money_in, shownMoney(sum(lines.map { it.inMinor }), hidden), PesaDesignTokens.waveIn, if (planLargeText()) Modifier.fillMaxWidth() else Modifier.weight(1f))
            }
        }), scene = { MonthBars(bars) }) {
        item(key = "range") { RangeChoices(range, onRange) }
        if (held.isNotEmpty()) item(key = "held") { HeldCard(held.map { it.key }, go) }
        item(key = "facts") {
            val newest = StatementShelfPolicy.newest(mine)
            val charges = sum(lines.filter { it.outMinor > 0L && StatementShelfPolicy.isCharge(it) }.map { it.outMinor })
            RowsCard(listOfNotNull(
                newest?.let { { MoneyRow(stringResource(R.string.stm_last_balance), shownMoney(it.balanceMinor, hidden), { go(StatementRoute.Line(it.key)) }, line = planDate(it.at, "d MMMM yyyy"), arrow = false) } },
                // Banks name their charges in many ways, so none found is not the same as none paid.
                if (charges > 0L && held.isEmpty()) ({ MoneyRow(stringResource(R.string.stm_charges), shownMoney(charges, hidden), null) }) else null,
                { MoneyRow(stringResource(R.string.stm_on_file), if (range.months == null) months.size.toString() else stringResource(R.string.stm_count_of, months.size, range.months), null) }))
        }
        val out = lines.filter { it.outMinor > 0L }
        if (held.isEmpty() && out.isNotEmpty()) item(key = "where") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_where)) {
                    TextButton({ go(StatementRoute.Went(account = account)) }) { Text(stringResource(R.string.stm_see_all), fontWeight = FontWeight.Bold) }
                }
                RowsCard(wentParts(StatementShelfPolicy.moneyOut(out), shelf.labels).map { part -> {
                    MoneyRow(part.label, shownMoney(part.totalMinor, hidden), { go(part.open(keys, account)) }) { CategoryMark(categoryIconVisual(part.label)) }
                } })
            }
        }
        if (lines.isNotEmpty()) item(key = "latest") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_latest)) {
                    TextButton({ go(StatementRoute.Lines(keys, account)) }) { Text(stringResource(R.string.stm_see_all_count, lines.size), fontWeight = FontWeight.Bold) }
                }
                RowsCard(lines.take(4).map { line -> {
                    val into = line.inMinor > 0L
                    MoneyRow(line.title(), (if (into) "+" else "") + shownMoney(line.inMinor + line.outMinor, hidden), { go(StatementRoute.Line(line.key)) },
                        line = stringResource(R.string.stm_date_group, planDate(line.at, "d MMMM"), markLabel(line.mark, line.categoryId, shelf.labels)),
                        amountTint = if (into) planGood() else Color.Unspecified, arrow = false)
                } })
            }
        }
    }
}

@Composable
private fun HeadFigure(label: Int, amount: String, tint: Color, modifier: Modifier) = Column(modifier) {
    Text(stringResource(label), color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.titleSmall)
    Text(amount, color = tint, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
}

/** Says which months cannot be added up yet, and opens the saved statements. */
@Composable
internal fun HeldCard(keys: List<String>, go: (StatementRoute) -> Unit) = SoftCard(onClick = { go(StatementRoute.Papers) }) {
    WarnMark()
    CardWords(stringResource(R.string.stm_held), stringResource(R.string.stm_held_line, listed(keys.distinct().sorted().take(3).map { monthName(it, "MMMM yyyy") })))
}

@Composable
private fun EmptyShelfPage(padding: PaddingValues, onBack: () -> Unit, onAdd: () -> Unit) =
    WavePage(stringResource(R.string.stm_title), PlanPageHead(stringResource(R.string.stm_your_accounts), stringResource(R.string.stm_no_books), stringResource(R.string.stm_no_books_line)),
        padding, onBack, stringResource(R.string.stm_add_first), onAdd, "statement-shelf") {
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

/** One month of every account, beside the month before it. */
@Composable
internal fun StatementMonthPage(shelf: StatementShelf, key: String, padding: PaddingValues, onBack: () -> Unit, onMonth: (String) -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    val lines = remember(shelf, key) { shelf.lines.filter { it.month == key } }
    val papers = shelf.months.filter { it.key == key }
    val earlier = StatementShelfPolicy.before(key)
    val papersBefore = shelf.months.filter { it.key == earlier }
    val held = papers.any { it.check }
    val spent = remember(lines) { StatementShelfPolicy.left(lines) }
    val out = StatementShelfPolicy.moneyOut(spent)
    // Two months are compared only when the same accounts are on file for both, and both add up.
    val before = if (held || papersBefore.any { it.check } || papers.map { it.accountId }.toSet() != papersBefore.map { it.accountId }.toSet()) null
        else remember(shelf, earlier) { StatementShelfPolicy.moneyOut(StatementShelfPolicy.left(shelf.lines.filter { it.month == earlier })).associate { (it.mark to it.categoryId) to it.totalMinor } }
    val onFile = shelf.months.map { it.key }.distinct().sorted()
    val spentMinor = sum(spent.map { it.outMinor })
    val inMinor = sum(StatementShelfPolicy.cameIn(lines).map { it.inMinor })
    WavePage(monthName(key, if (planLargeText()) "MMM yyyy" else "MMMM yyyy"), if (held) PlanPageHead("", "", stringResource(R.string.stm_held))
        else PlanPageHead(stringResource(R.string.stm_you_spent), kes(spentMinor, hidden), stringResource(if (inMinor >= spentMinor) R.string.stm_in_left else R.string.stm_in_over,
            shownMoney(inMinor, hidden), shownMoney(if (inMinor >= spentMinor) inMinor - spentMinor else spentMinor - inMinor, hidden))), padding, onBack,
        pluralStringResource(R.plurals.stm_see_lines, lines.size, lines.size), { go(StatementRoute.Lines(setOf(key))) }, "statement-month", barActions = {
            HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, R.string.stm_earlier_month, onFile.lastOrNull { it < key }?.let { { onMonth(it) } })
            HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, R.string.stm_later_month, onFile.firstOrNull { it > key }?.let { { onMonth(it) } })
            HideAmountsButton()
        }) {
        if (held) item(key = "held") { HeldCard(listOf(key), go) }
        if (!held && out.isNotEmpty()) item(key = "where") {
            RowsCard(out.map { group -> {
                val label = markLabel(group.mark, group.categoryId, shelf.labels)
                val count = spent.count { it.mark == group.mark && (group.mark != StatementMark.SORTED || it.categoryId == group.categoryId) }
                val change = before?.takeIf { group.mark != StatementMark.UNSORTED }?.let { Math.subtractExact(group.totalMinor, it[group.mark to group.categoryId] ?: 0L) }
                MoneyRow(label, shownMoney(group.totalMinor, hidden), { go(group.open(setOf(key), null)) }, line = when {
                    change == null -> pluralStringResource(R.plurals.stm_payments, count, count)
                    change == 0L -> stringResource(R.string.stm_same_as, monthName(earlier))
                    else -> stringResource(if (change > 0L) R.string.stm_more_than else R.string.stm_less_than, shownMoney(kotlin.math.abs(change), hidden), monthName(earlier))
                }) { CategoryMark(categoryIconVisual(label)) }
            } })
        }
        val moved = StatementShelfPolicy.movedMinor(lines)
        if (moved > 0L) item(key = "moved") { QuietText(stringResource(R.string.stm_moved_note, shownMoney(moved, hidden))) }
        item(key = "papers") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_from_these))
                RowsCard(papers.map { paper -> {
                    val name = shelf.accounts[paper.accountId].orEmpty()
                    val count = lines.count { it.accountId == paper.accountId }
                    val read = pluralStringResource(R.plurals.stm_lines, count, count)
                    MoneyRow(shortAccountName(name), "", { go(StatementRoute.Lines(setOf(key), paper.accountId)) }, line = when {
                        paper.papers > 1 && paper.joined -> stringResource(R.string.stm_joined, read, paper.papers)
                        paper.papers > 1 -> stringResource(R.string.stm_fuller, read, paper.papers)
                        paper.check -> stringResource(R.string.stm_date_group, read, stringResource(R.string.stm_check_short))
                        else -> read
                    }, arrow = false, end = { if (paper.check) Icon(Icons.Rounded.PriorityHigh, null, tint = warnInk()) else Icon(Icons.Rounded.Check, stringResource(R.string.stm_adds_up), tint = planGood()) }) { AccountProviderMark(name) }
                } })
            }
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
        shelf.lines.filter { (only.months == null || it.month in only.months) && (only.account == null || it.accountId == only.account) &&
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
    WavePage(only.months?.singleOrNull()?.let { stringResource(R.string.stm_lines_of, monthName(it)) } ?: stringResource(R.string.stm_all_lines), PlanPageHead(
        only.mark?.let { markLabel(it, only.category, shelf.labels) } ?: listed(within.map { it.accountId }.distinct().map { shortAccountName(shelf.accounts[it].orEmpty()) }),
        pluralStringResource(R.plurals.stm_lines, found.size, found.size), stringResource(R.string.stm_as_printed)), padding, onBack, null, {}, "statement-lines", barActions = { HideAmountsButton() }) {
        item(key = "search") {
            OutlinedTextField(words, { words = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text(stringResource(R.string.stm_search_hint)) })
        }
        item(key = "order") {
            ChipChoices(LineOrder.entries.map { it to stringResource(it.label) }, order) { order = it }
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
