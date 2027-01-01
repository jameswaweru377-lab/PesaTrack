package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** One payment a statement shows. Only a [fresh] one is ticked for the person, and one already in Activity cannot be ticked. */
internal data class ToAdd(val key: String, val check: EverydayMoneyStore.Preview, val proved: Boolean = true) {
    val fresh: Boolean get() = !check.duplicate && !check.possibleMatch
}

internal fun List<ToAdd>.fresh(): Set<String> = filter { it.fresh }.mapTo(linkedSetOf()) { it.key }

/** Payments from a statement with a tick each, and one tick for all of them. */
@Composable
internal fun AddToActivityPage(rows: List<ToAdd>?, ticked: Set<String>, onTicked: (Set<String>) -> Unit, busy: Boolean, error: String?, padding: PaddingValues, onBack: () -> Unit,
    onAdd: () -> Unit, lookAlikes: suspend (ToAdd) -> List<StoredTransaction>, listTag: String = "statement-rows", choices: LazyListScope.() -> Unit = {}) {
    val all = rows.orEmpty()
    val (fresh, others) = all.partition { it.fresh }
    val chosen = all.filter { it.key in ticked && !it.check.duplicate }
    var comparing by remember { mutableStateOf<ToAdd?>(null) }
    // Money in and money out are never added into one figure.
    val sent = StatementShelfPolicy.sum(chosen.filter { it.check.row.signedMinor < 0L }.map { Math.negateExact(it.check.row.signedMinor) })
    val got = StatementShelfPolicy.sum(chosen.filter { it.check.row.signedMinor > 0L }.map { it.check.row.signedMinor })
    WavePage(stringResource(R.string.stm_rows_title), PlanPageHead(pluralStringResource(R.plurals.add_ticked, chosen.size, chosen.size), KesMoneyFormat.amount(if (sent == 0L) got else sent),
        if (sent > 0L && got > 0L) stringResource(R.string.add_and_in, KesMoneyFormat.amount(got)) else stringResource(R.string.add_found)), padding, { if (!busy) onBack() },
        pluralStringResource(R.plurals.stm_rows_add, chosen.size, chosen.size), onAdd, listTag, actionEnabled = !busy && chosen.isNotEmpty()) {
        if (error != null) item(key = "message") { ProfileHint(error, Icons.Rounded.PriorityHigh) }
        if (rows == null || busy) item(key = "busy") { ReadingPaper() }
        choices()
        if (fresh.isNotEmpty()) item(key = "all") {
            val every = fresh.all { it.key in ticked }
            val keys = fresh.fresh()
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.toggleable(every, !busy, Role.Checkbox) { onTicked(if (it) ticked + keys else ticked - keys) }.heightIn(min = PesaDesignTokens.minimumTouchTarget)
                    .padding(horizontal = 16.dp).testTag("add-all"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                    LoanTick(every)
                    Text(stringResource(R.string.add_all, fresh.size), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                TextButton({ onTicked(if (every) ticked - keys else ticked + keys) }, enabled = !busy) { Text(stringResource(if (every) R.string.find_untick_all else R.string.find_tick_all), fontWeight = FontWeight.Bold) }
            }
        }
        val row = { each: ToAdd -> @Composable { TickRow(each, each.key in ticked, busy, { comparing = each }) { on -> onTicked(if (on) ticked + each.key else ticked - each.key) } } }
        itemsIndexed(fresh, key = { _, each -> "row:" + each.key }) { index, each -> row(each)(); if (index != fresh.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
        if (rows != null && fresh.isEmpty()) item(key = "none") { QuietText(stringResource(if (others.isEmpty()) R.string.add_nothing_here else R.string.add_nothing_new)) }
        if (others.isNotEmpty()) item(key = "others") { PlanPageHeading(stringResource(R.string.add_not_ticked)) }
        itemsIndexed(others, key = { _, each -> "other:" + each.key }) { index, each -> row(each)(); if (index != others.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
        item(key = "note") { QuietText(stringResource(R.string.stm_rows_note)) }
    }
    comparing?.let { each -> CompareDialog(each, lookAlikes, { comparing = null }) { onTicked(ticked + each.key); comparing = null } }
}

@Composable
private fun TickRow(each: ToAdd, on: Boolean, busy: Boolean, onCompare: () -> Unit, onTick: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val there = each.check.duplicate
    Column {
        Row(Modifier.fillMaxWidth().toggleable(on || there, !busy && !there, Role.Checkbox, onValueChange = onTick).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 6.dp).testTag("add-" + each.key),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            Column(Modifier.alpha(if (there) .45f else 1f)) { LoanTick(on || (there && each.proved)) }
            Column(Modifier.weight(1f)) {
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text(planDate(each.check.row.date, "d MMMM yyyy"), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                    val amount = each.check.row.signedMinor
                    Text(if (amount > 0L) "+" + KesMoneyFormat.number(amount) else KesMoneyFormat.number(Math.negateExact(amount)), color = if (amount > 0L) planGood() else scheme.onSurface,
                        style = type.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(statementName(StatementShelfPolicy.nameOf(each.check.row.description)), color = scheme.onSurfaceVariant, style = type.bodySmall)
                if (!each.fresh) Text(stringResource(if (!each.proved) R.string.find_unverified else if (there) R.string.add_there else R.string.add_maybe),
                    color = if (there) scheme.onSurfaceVariant else warnInk(), style = type.bodySmall, fontWeight = FontWeight.Bold)
            }
        }
        if (each.check.possibleMatch && !there) TextButton(onCompare, Modifier.padding(start = 42.dp), enabled = !busy) { Text(stringResource(R.string.add_compare), fontWeight = FontWeight.Bold) }
    }
}

/** The line on the statement beside what Activity has, so the person can tell. */
@Composable
private fun CompareDialog(each: ToAdd, lookAlikes: suspend (ToAdd) -> List<StoredTransaction>, onClose: () -> Unit, onDifferent: () -> Unit) {
    var found by remember(each.key) { mutableStateOf<List<StoredTransaction>?>(null) }
    LaunchedEffect(each.key) { found = lookAlikes(each) }
    val row = each.check.row
    AlertDialog(onClose, title = { Text(stringResource(R.string.add_same_one)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CompareSide(stringResource(R.string.add_on_statement), statementName(StatementShelfPolicy.nameOf(row.description)), row.date, row.signedMinor)
            found?.forEach { CompareSide(stringResource(R.string.add_in_activity), it.counterparty ?: stringResource(R.string.rpt_no_name), it.occurredAtEpochMs,
                if (it.direction == "INCOME") it.amountMinor else Math.negateExact(it.amountMinor)) }
            if (found?.isEmpty() == true) QuietText(stringResource(R.string.add_not_found))
        }
    }, confirmButton = { TextButton(onDifferent) { Text(stringResource(R.string.add_different)) } }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.add_same)) } })
}

@Composable
private fun CompareSide(where: String, name: String, at: Long, signedMinor: Long) = Column {
    Text(where, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    Text(name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Text(stringResource(R.string.stm_date_group, KesMoneyFormat.signed(signedMinor), planDate(at, "d MMM yyyy, h:mm a")), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
}
