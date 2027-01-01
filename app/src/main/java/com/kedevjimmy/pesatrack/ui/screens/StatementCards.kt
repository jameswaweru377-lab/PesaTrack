package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.everyday.StatementGroupTotal
import com.kedevjimmy.pesatrack.domain.everyday.StatementMark
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy.sum
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/** A soft box of rows with a thin line between them. */
@Composable
internal fun RowsCard(rows: List<@Composable () -> Unit>) =
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column {
            rows.forEachIndexed { index, row ->
                row()
                if (index != rows.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .2f))
            }
        }
    }

/** What a row is, one line about it, and its amount. With very large text the amount goes under the words. */
@Composable
internal fun MoneyRow(title: String, amount: String, onClick: (() -> Unit)?, line: String? = null, lineTint: Color = Color.Unspecified, below: String? = null,
    amountTint: Color = Color.Unspecified, side: String? = null, arrow: Boolean = onClick != null, end: (@Composable () -> Unit)? = null, mark: (@Composable () -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val large = planLargeText()
    val figures = @Composable { align: Alignment.Horizontal ->
        if (amount.isNotEmpty()) Column(horizontalAlignment = align) {
            Text(amount, color = amountTint.takeOrElse { scheme.onSurface }, style = type.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
            if (below != null) Text(below, color = planGood(), style = type.bodySmall, maxLines = 1)
        }
    }
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 54.dp)
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        mark?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, color = lineTint.takeOrElse { scheme.onSurfaceVariant }, style = type.bodySmall)
            if (large) figures(Alignment.Start)
        }
        if (!large) figures(Alignment.End)
        if (side != null) Text(side, Modifier.padding(start = 2.dp), color = scheme.onSurfaceVariant, style = type.bodySmall, textAlign = TextAlign.End)
        end?.invoke()
        if (arrow) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
    }
}

/** The ink for something that still needs the person. */
@Composable
internal fun warnInk(): Color = if (isWaveDark()) PesaDesignTokens.spentMoreDark else PesaDesignTokens.spentMore

/** One coloured part of the money out. [group] is null for everything that did not fit. */
internal class WentPart(val label: String, val totalMinor: Long, val tint: Color, private val group: StatementGroupTotal?) {
    fun open(months: Set<String>, account: String?): StatementRoute = group?.open(months, account) ?: StatementRoute.Went(months, account, byName = false)
}

internal fun StatementGroupTotal.open(months: Set<String>, account: String?): StatementRoute =
    if (mark == StatementMark.UNSORTED) StatementRoute.Went(months, account, unsorted = true) else StatementRoute.Lines(months, account, mark, categoryId, moneyOut = true)

/** The five biggest groups and the rest. The parts always add up to every group given. */
@Composable
internal fun wentParts(groups: List<StatementGroupTotal>, labels: Map<String, String>): List<WentPart> {
    val scheme = MaterialTheme.colorScheme
    val tints = listOf(scheme.primary) + (if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts) + planGood()
    val top = if (groups.size <= 6) groups else groups.take(5)
    val rest = sum(groups.drop(top.size).map { it.totalMinor })
    return top.mapIndexed { index, group -> WentPart(markLabel(group.mark, group.categoryId, labels), group.totalMinor,
        if (group.mark == StatementMark.UNSORTED) PesaDesignTokens.notSorted else if (index < tints.size) tints[index] else scheme.onSurfaceVariant, group) } +
        listOfNotNull(WentPart(stringResource(R.string.rpt_ring_other), rest, scheme.outline, null).takeIf { rest > 0L })
}

/** The parts as one bar. The rows under it say the same in words. */
@Composable
internal fun PartsBar(parts: List<WentPart>) = Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).height(14.dp).clip(CircleShape).clearAndSetSemantics {}, Arrangement.spacedBy(2.dp)) {
    val total = sum(parts.map { it.totalMinor }).coerceAtLeast(1L)
    parts.forEach { part -> Box(Modifier.weight((part.totalMinor.toDouble() / total).toFloat().coerceAtLeast(.008f)).height(14.dp).background(part.tint)) }
}

@Composable
internal fun percent(part: Long, total: Long): String {
    val share = if (total <= 0L) 0 else Math.round(part.toDouble() / total * 100).toInt()
    return if (share == 0) stringResource(R.string.stm_percent_small) else stringResource(R.string.stm_percent, share)
}

/** What still has no group, with the quickest way to answer. */
@Composable
internal fun SortCard(title: String, line: String, onOpen: () -> Unit, onSort: () -> Unit) {
    val sort = @Composable { modifier: Modifier ->
        Button(onSort, modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget), shape = MaterialTheme.shapes.medium) { Text(stringResource(R.string.stm_sort), fontWeight = FontWeight.Bold) }
    }
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { SoftCard(onClick = onOpen) { CardWords(title, line) }; sort(Modifier.fillMaxWidth()) }
    else SoftCard(onClick = onOpen) {
        Icon(Icons.AutoMirrored.Rounded.HelpOutline, null, tint = warnInk())
        CardWords(title, line)
        sort(Modifier)
    }
}

/** A few choices as chips that scroll sideways. */
@Composable
internal fun <T> ChipChoices(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val on = value == chosen
            Box(Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget).clip(MaterialTheme.shapes.medium).background(if (on) scheme.primary else scheme.surfaceVariant)
                .selectable(on, role = Role.RadioButton) { onChoose(value) }.padding(horizontal = 16.dp), Alignment.Center) {
                Text(label, color = if (on) scheme.onPrimary else scheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}
