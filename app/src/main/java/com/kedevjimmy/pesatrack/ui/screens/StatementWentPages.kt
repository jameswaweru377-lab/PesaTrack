package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.StatementShelf
import com.kedevjimmy.pesatrack.domain.everyday.StatementLine
import com.kedevjimmy.pesatrack.domain.everyday.StatementMark
import com.kedevjimmy.pesatrack.domain.everyday.StatementRange
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy.sum
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

private const val EVERYTHING = ""
private const val UNSORTED = "?"

/** All money that left the person, by group or by name. [only] is the way they came in. */
@Composable
internal fun StatementWentPage(shelf: StatementShelf, only: StatementRoute.Went, year: Int, range: StatementRange, onRange: (StatementRange) -> Unit,
    padding: PaddingValues, onBack: () -> Unit, go: (StatementRoute) -> Unit) {
    val hidden by balanceMaskState()
    var byName by rememberSaveable(only.toString()) { mutableStateOf(only.byName) }
    var pick by rememberSaveable(only.toString()) { mutableStateOf(if (only.unsorted) UNSORTED else only.account ?: EVERYTHING) }
    val keys = remember(shelf, only, year, range) { only.months ?: shelf.monthsIn(year, range) }
    // Someone who came for one account's unsorted names sees only those.
    val account = pick.takeIf { it != EVERYTHING && it != UNSORTED } ?: only.account.takeIf { only.unsorted && pick == UNSORTED }
    val within = remember(shelf, keys, account) { StatementShelfPolicy.left(shelf.lines.filter { it.month in keys && (account == null || it.accountId == account) }) }
    val waiting = remember(within) { StatementShelfPolicy.biggestFirst(within) }
    val lines = if (pick == UNSORTED) within.filter { it.mark == StatementMark.UNSORTED } else within
    val names = remember(lines) { StatementShelfPolicy.paidNames(lines) }
    val months = shelf.months.filter { it.key in keys && (account == null || it.accountId == account) }
    val held = months.filter { it.check }
    val accounts = shelf.months.filter { it.key in keys }.map { it.accountId }.distinct()
    WavePage(stringResource(R.string.stm_where), if (held.isNotEmpty()) PlanPageHead("", "", stringResource(R.string.stm_held)) else
        PlanPageHead(stringResource(if (pick == UNSORTED) R.string.stm_not_sorted_in else R.string.stm_you_spent_in, rangeName(months.map { it.key })), kes(sum(lines.map { it.outMinor }), hidden),
            account?.let { shortAccountName(shelf.accounts[it].orEmpty()) } ?: stringResource(R.string.stm_every_account)),
        padding, onBack, if (waiting.isEmpty()) null else pluralStringResource(R.plurals.stm_sort_names, waiting.size, waiting.size), { go(StatementRoute.Name(waiting.map { it.name }, 0)) },
        "statement-went", barActions = {
            HeaderArrow(Icons.Rounded.Search, R.string.stm_search) { go(StatementRoute.Lines(keys, account, moneyOut = true)) }
            HideAmountsButton()
        }) {
        if (only.months == null) item(key = "range") { RangeChoices(range, onRange) }
        if (held.isNotEmpty()) item(key = "held") { HeldCard(held.map { it.key }, go) }
        item(key = "ways") { WaveChoices(listOf(false to stringResource(R.string.stm_by_group), true to stringResource(R.string.stm_by_name)), byName) { byName = it } }
        item(key = "which") {
            ChipChoices(listOfNotNull(EVERYTHING to stringResource(R.string.stm_all),
                (UNSORTED to stringResource(R.string.stm_not_sorted_count, waiting.size)).takeIf { waiting.isNotEmpty() || pick == UNSORTED }) +
                if (accounts.size > 1) accounts.map { it to shortAccountName(shelf.accounts[it].orEmpty()) } else emptyList(), pick) { pick = it }
        }
        if (lines.isEmpty()) item(key = "none") {
            if (pick == UNSORTED) SoftCard { Icon(Icons.Rounded.Check, null, tint = planGood()); CardWords(stringResource(R.string.stm_all_sorted), stringResource(R.string.stm_all_sorted_line)) }
            else QuietText(stringResource(R.string.stm_no_lines))
        }
        if (byName) items(names, key = { "name:" + it.name }) { each ->
            val count = each.lines.size
            val tag = when {
                each.mark != null -> markLabel(each.mark, each.categoryId, shelf.labels)
                each.unsorted -> stringResource(R.string.stm_some_not)
                else -> stringResource(R.string.stm_mixed)
            }
            BarRow(statementName(each.name), shownMoney(each.totalMinor, hidden), each.totalMinor.toDouble() / names.first().totalMinor, tag, pluralStringResource(R.plurals.stm_payments, count, count),
                each.unsorted) { go(StatementRoute.Name(names.map { it.name }, names.indexOf(each))) }
        } else {
            val groups = StatementShelfPolicy.moneyOut(lines)
            val total = sum(groups.map { it.totalMinor })
            items(groups, key = { "group:${it.mark}:${it.categoryId}" }) { group ->
                val count = lines.count { it.mark == group.mark && (group.mark != StatementMark.SORTED || it.categoryId == group.categoryId) }
                BarRow(markLabel(group.mark, group.categoryId, shelf.labels), shownMoney(group.totalMinor, hidden), group.totalMinor.toDouble() / groups.first().totalMinor, percent(group.totalMinor, total),
                    pluralStringResource(R.plurals.stm_payments, count, count), group.mark == StatementMark.UNSORTED) {
                    if (group.mark == StatementMark.UNSORTED) { byName = true; pick = UNSORTED } else go(group.open(keys, account))
                }
            }
        }
        if (waiting.isNotEmpty()) item(key = "note") { QuietText(stringResource(R.string.stm_rank_note)) }
    }
}

/** A name or a group, its amount, and a bar beside the biggest one. */
@Composable
private fun BarRow(title: String, amount: String, share: Double, tag: String, count: String, warn: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = PesaDesignTokens.bottomBarHeight).padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text(title, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                    Text(amount, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.padding(vertical = 5.dp).fillMaxWidth().height(7.dp).background(scheme.surfaceVariant, MaterialTheme.shapes.extraSmall)) {
                    Box(Modifier.fillMaxWidth(share.toFloat().coerceIn(.02f, 1f)).height(7.dp).background(if (warn) PesaDesignTokens.notSorted else scheme.primary, MaterialTheme.shapes.extraSmall))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tag, color = if (warn) warnInk() else scheme.onSurfaceVariant, style = type.bodySmall, fontWeight = FontWeight.Bold)
                    Text(count, color = scheme.onSurfaceVariant, style = type.bodySmall)
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
        }
        HorizontalDivider(color = scheme.outlineVariant)
    }
}

/** The answers that every one of these lines may take, in the order of the person's own groups. */
internal fun groupsFor(lines: List<StatementLine>, shelf: StatementShelf): List<Pair<String, String>> = shelf.labels.entries.filter { (id, _) ->
    lines.isNotEmpty() && lines.all { line ->
        line.row?.let { com.kedevjimmy.pesatrack.domain.everyday.StatementFinancialPolicy.canAssignCategory(it.line, id, shelf.kinds) }
            ?: com.kedevjimmy.pesatrack.domain.statements.StatementBankCategoryLabelPolicy.canLabel(line.inMinor - line.outMinor, shelf.kinds[id].orEmpty())
    }
}.map { it.key to it.value }

/** The lines a tap changes: the ones with no group yet, or every line that can have one when none is waiting. */
internal fun linesToSort(lines: List<StatementLine>, shelf: StatementShelf): List<StatementLine> =
    lines.filter { it.mark == StatementMark.UNSORTED }.ifEmpty { lines.filter { groupsFor(listOf(it), shelf).isNotEmpty() } }

/** One answer, saved with a single tap. [inActivity] is set only when the person asked for Activity to follow. */
internal data class SortAnswer(val lines: List<StatementLine>, val categoryId: String, val remember: Boolean, val inActivity: Pair<StatementLine, Long>? = null)

/**
 * Everything paid to one name, and what it was for. Each tap on a group saves at once. [line] is set when a person came to
 * change one line alone, and nothing else then changes with it. [savingAs] is the group being saved right now.
 */
@Composable
internal fun StatementNamePage(shelf: StatementShelf, name: String, line: StatementLine?, busy: Boolean, problem: Boolean,
    findInActivity: suspend (List<StatementLine>, String) -> Triple<StatementLine, Long, Int>?, padding: PaddingValues, onBack: () -> Unit, onNext: (() -> Unit)?,
    go: (StatementRoute) -> Unit, savingAs: String? = null, onSave: (SortAnswer) -> Unit) {
    val hidden by balanceMaskState()
    val session = line?.key ?: name
    val lines = remember(shelf, session) { line?.let { one -> shelf.lines.filter { it.key == one.key } } ?: shelf.lines.filter { it.outMinor > 0L && StatementShelfPolicy.nameOf(it.description) == name } }
    // Chosen once for each name, so a second tap corrects the same payments and no others.
    val target = remember(session) { linesToSort(lines, shelf).mapTo(HashSet()) { it.key } }
    val asked = lines.filter { it.key in target }
    val groups = remember(session, shelf.labels) { groupsFor(asked, shelf) }
    val labels = groups.toMap()
    val chosen = asked.map { each -> each.categoryId.takeIf { each.mark == StatementMark.SORTED || each.mark == StatementMark.OWN_ACCOUNT } }.distinct().singleOrNull()?.takeIf { it in labels }
    val before = remember(session) { (chosen ?: shelf.lines.firstOrNull { it.mark == StatementMark.SORTED && it.outMinor > 0L && it.categoryId in labels && StatementShelfPolicy.nameOf(it.description) == name }?.categoryId) }
    var all by remember(session) { mutableStateOf(false) }
    var every by remember(session) { mutableStateOf(false) }
    var match by remember(session, chosen) { mutableStateOf<Triple<StatementLine, Long, Int>?>(null) }
    LaunchedEffect(session, chosen, shelf) { match = chosen?.takeIf { shelf.kinds[it] == "EXPENSE" }?.let { findInActivity(asked, it) } }
    val mine = "TRANSFER".takeIf { it in labels }
    val likely = remember(session, labels) { (listOfNotNull(before) + spendingTileIds(before, labels.keys.toList(), 5)).distinct().let { ids -> if (mine == null || mine in ids) ids.take(5) else ids.take(4) + mine }.ifEmpty { labels.keys.take(5) } }
    val shown = if (all) groups.sortedBy { it.second } else (likely + listOfNotNull(chosen)).distinct().map { it to labels.getValue(it) }
    val total = sum(lines.map { it.outMinor + it.inMinor })
    val months = lines.map { it.month }
    val newest = months.maxOrNull()
    val bars = if (line != null || newest == null) emptyList() else {
        // One calendar year reads January to December. Anything longer ends at the newest payment.
        val keys = if (months.all { it.take(4) == newest.take(4) }) (1..12).map { StatementShelfPolicy.key(newest.take(4).toInt(), it) }
            else StatementShelfPolicy.months(newest, StatementRange.YEAR).orEmpty().sorted()
        keys.map { key ->
            val paid = sum(lines.filter { it.month == key }.map { it.outMinor })
            MonthBar(monthName(key, "MMM").take(1), stringResource(R.string.stm_bar_out, monthName(key, "MMMM yyyy"), kes(paid, hidden)), paid, now = key == newest)
        }
    }
    val count = pluralStringResource(R.plurals.stm_payments, lines.size, lines.size)
    WavePage(statementName(name), if (line != null) PlanPageHead(planDate(line.at, "d MMMM yyyy"), kes(total, hidden), stringResource(R.string.stm_only_this))
        else PlanPageHead(stringResource(R.string.stm_paid_them, rangeName(months)), kes(total, hidden), if (lines.size < 2) count else stringResource(R.string.stm_about_each, count, shownMoney(total / lines.size, hidden))),
        padding, onBack, onNext?.let { stringResource(R.string.stm_next_name) }, { if (!busy) onNext?.invoke() }, "statement-name", barActions = { HideAmountsButton() },
        scene = if (bars.isEmpty()) null else ({ MonthBars(bars) })) {
        if (problem) item(key = "error") { ProfileHint(stringResource(R.string.stm_not_saved), Icons.Rounded.PriorityHigh) }
        item(key = "question") {
            if (groups.isEmpty()) ProfileHint(stringResource(R.string.stm_cannot_group))
            else GroupQuestion(shown, before?.takeIf { chosen == null && savingAs == null }?.let(labels::getValue), savingAs ?: chosen, !busy, { id ->
                if (id != chosen) onSave(SortAnswer(asked, id, line == null && shelf.kinds[id] == "EXPENSE"))
            }, if (all || shown.size == groups.size) null else ({ all = true }), hint = stringResource(R.string.stm_tap_saves), ownMove = stringResource(R.string.stm_my_account), working = savingAs != null)
        }
        if (groups.isNotEmpty() && asked.size < lines.size) item(key = "others") { QuietText(pluralStringResource(R.plurals.stm_only_waiting, asked.size, asked.size)) }
        match?.let { (each, id, matches) -> item(key = "activity") {
            SoftCard {
                CardWords(stringResource(R.string.stm_activity_too), stringResource(R.string.stm_activity_too_line, matches))
                TextButton({ chosen?.let { onSave(SortAnswer(asked, it, line == null, each to id)) } }, enabled = !busy) { Text(stringResource(R.string.stm_change_it), fontWeight = FontWeight.Bold) }
            }
        } }
        if (line == null) item(key = "payments") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_their_payments))
                RowsCard((if (every) lines else lines.take(SHOWN)).map { each -> {
                    val group = markLabel(each.mark, each.categoryId, shelf.labels)
                    val account = shortAccountName(shelf.accounts[each.accountId].orEmpty())
                    MoneyRow(planDate(each.at, "d MMMM yyyy"), shownMoney(each.outMinor, hidden), { go(StatementRoute.Line(each.key)) }, arrow = false,
                        line = stringResource(R.string.stm_date_group, account, group), lineTint = if (each.mark == StatementMark.UNSORTED) warnInk() else Color.Unspecified)
                } })
                if (!every && lines.size > SHOWN) TextButton({ every = true }) { Text(stringResource(R.string.stm_see_all_count, lines.size), fontWeight = FontWeight.Bold) }
            }
        }
        if (asked.any { it.bank }) item(key = "bank") { QuietText(stringResource(R.string.stm_bank_sort)) }
        item(key = "same") { QuietText(stringResource(R.string.stm_sort_note)) }
    }
}

private const val SHOWN = 12
