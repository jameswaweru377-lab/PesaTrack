package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/** [period] is null for a calendar-month budget; other budgets name their own period. */
internal data class BudgetLine(
    val id: String, val name: String, val spentMinor: Long, val limitMinor: Long, val period: String?, val todayShare: Float?
) {
    val over: Boolean get() = spentMinor > limitMinor
}

/** The part of a budget's period gone by the end of today. Null when its dates are not known. */
internal fun budgetTodayShare(nowMs: Long, startMs: Long, endMs: Long): Float? {
    val start = planDay(startMs)
    val days = planDay(endMs) - start
    val today = planDay(nowMs) - start
    if (startMs <= 0L || days <= 0L || today !in 0 until days) return null
    return (today + 1f) / days
}

/** Only calendar-month budgets add up to one figure. Null when there are none. */
internal fun budgetMonthTotal(lines: List<BudgetLine>, daysInMonth: Int): PlanBudgetPace? =
    lines.filter { it.period == null }.let { month -> planBudgetPace(month.map { it.spentMinor }, month.map { it.limitMinor }, daysInMonth) }

@Composable
internal fun budgetsHead(lines: List<BudgetLine>, total: PlanBudgetPace?, loaded: Boolean, nowMs: Long): PlanPageHead {
    val month = planDate(nowMs, "MMMM")
    val left = stringResource(R.string.budgets_left_in, month)
    return when {
        !loaded -> PlanPageHead(left, stringResource(R.string.money_left_unknown), "")
        total != null -> PlanPageHead(
            if (total.overLimit) stringResource(R.string.budgets_over_in, month) else left,
            KesMoneyFormat.amount(if (total.overLimit) total.spent - total.limit else total.limit - total.spent),
            stringResource(R.string.budgets_spent_of, KesMoneyFormat.number(total.spent), KesMoneyFormat.number(total.limit)))
        lines.isEmpty() -> PlanPageHead(left, stringResource(R.string.budgets_none), stringResource(R.string.budgets_none_line))
        // Money that cannot be added up is never shown as zero.
        lines.any { it.period == null } -> PlanPageHead(left, stringResource(R.string.money_left_unknown), "")
        else -> PlanPageHead(left, stringResource(R.string.budgets_no_month), stringResource(R.string.budgets_no_month_line))
    }
}

@Composable
internal fun BudgetsLegend(nowMs: Long, monthOnly: Boolean) = Row(Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
    Box(Modifier.size(width = 3.dp, height = 20.dp).background(MaterialTheme.colorScheme.onSurface))
    Text(stringResource(if (monthOnly) R.string.budgets_legend else R.string.budgets_legend_period, planDate(nowMs, "d MMMM")),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun BudgetWaveRow(line: BudgetLine, index: Int, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val parts = listOf(scheme.primary) + if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts
    val share = if (line.limitMinor <= 0L) 0f else (line.spentMinor.toDouble() / line.limitMinor).coerceIn(0.0, 1.0).toFloat()
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.budgets_edit), onClick = onOpen)
        .padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        CategoryMark(categoryIconVisual(line.name))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val left = if (line.over) stringResource(R.string.plan_over, KesMoneyFormat.number(line.spentMinor - line.limitMinor))
                else stringResource(R.string.plan_left, KesMoneyFormat.number(line.limitMinor - line.spentMinor))
            val leftColor = if (line.over) scheme.error else scheme.onSurface
            if (planLargeText()) {
                Text(line.name, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                Text(left, color = leftColor, style = type.titleSmall, fontWeight = FontWeight.Bold)
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(line.name, Modifier.weight(1f), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                Text(left, color = leftColor, style = type.titleSmall, fontWeight = FontWeight.Bold)
            }
            BudgetPaceBar(share, line.todayShare, if (line.over) scheme.error else parts[index % parts.size])
            val spent = stringResource(R.string.budgets_of, KesMoneyFormat.number(line.spentMinor), KesMoneyFormat.number(line.limitMinor))
            Text(listOfNotNull(spent, line.period).joinToString(" "), color = scheme.onSurfaceVariant, style = type.bodySmall)
        }
    }
}

/** Decoration: the same figures are written above and below it. */
@Composable
private fun BudgetPaceBar(share: Float, today: Float?, color: Color) = Box(Modifier.fillMaxWidth().height(24.dp),
    contentAlignment = Alignment.CenterStart) {
    val round = RoundedCornerShape(PesaDesignTokens.barRadius)
    Box(Modifier.fillMaxWidth().height(16.dp).clip(round).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (share > 0f) Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(color, round))
    }
    if (today != null) Box(Modifier.align(BiasAlignment(today * 2f - 1f, 0f)).size(width = 7.dp, height = 24.dp)
        .background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 3.dp, height = 24.dp).background(MaterialTheme.colorScheme.onSurface))
    }
}

/** Says which month budgets ran over, so the total above is easy to trust. */
@Composable
internal fun BudgetsOverNote(lines: List<BudgetLine>, total: PlanBudgetPace?) {
    val over = lines.filter { it.period == null && it.over }
    val by = CheckedMoney.orNull { CheckedMoney.sum(over.asSequence().map { it.spentMinor - it.limitMinor }) }
    if (over.isEmpty() || by == null || total == null || total.overLimit) return
    val amount = KesMoneyFormat.amount(by)
    Text(if (over.size == 1) stringResource(R.string.budgets_one_over, over.first().name, amount)
        else stringResource(R.string.budgets_some_over, over.size, amount),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}
