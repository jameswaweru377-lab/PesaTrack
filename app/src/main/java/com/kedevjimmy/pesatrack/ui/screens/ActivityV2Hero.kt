package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.ActivityLedgerSnapshot
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveSheetEdge
import com.kedevjimmy.pesatrack.ui.theme.waveHeader

/** The navy total for the chosen period with its bars. The breakdown opens on the page below. */
@Composable
internal fun ActivityV2Hero(
    snapshot: ActivityLedgerSnapshot,
    payCycleMode: Boolean,
    balance: ActivityRecordedBalance?,
    ready: Boolean,
    showBalance: Boolean,
    range: ActivityV2Data?,
    onRetry: () -> Unit
) {
    val ink = PesaDesignTokens.waveOnHeader
    val pale = PesaDesignTokens.waveOnHeaderMuted
    val shown = ready && !balanceMaskState().value
    val total = activityTickerMoneyOut(snapshot.summary)
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        Column(Modifier.fillMaxWidth().waveHeader()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 16.dp)) {
                if (!ready) {
                    Text(stringResource(if (range?.failed == true) R.string.activity_v2_load_error
                        else R.string.activity_v2_loading), color = ink)
                    if (range?.failed == true) HeaderTextButton(R.string.activity_v2_retry, onRetry)
                } else if (!shown) {
                    Text(stringResource(R.string.phase2_amounts_hidden), color = ink, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(stringResource(if (payCycleMode) R.string.activity_v2_cycle_total else R.string.activity_v2_spent),
                        color = pale, style = MaterialTheme.typography.titleSmall)
                    Text(total?.let(::activityKesLabel) ?: stringResource(R.string.activity_v2_unavailable),
                        color = ink, style = MaterialTheme.typography.displaySmall)
                    if (snapshot.summary.feesMinor > 0L) Text(
                        stringResource(R.string.activity_fees_part, activityKesLabel(snapshot.summary.feesMinor)),
                        color = pale, style = MaterialTheme.typography.bodyMedium)
                    range?.weekBars?.let {
                        ActivityHeaderBars(it, range.range.endExclusiveEpochMs > System.currentTimeMillis())
                    }
                    HeaderTextButton(if (expanded) R.string.activity_v2_hide_breakdown
                        else R.string.activity_v2_show_breakdown) { expanded = !expanded }
                }
            }
            WaveSheetEdge()
        }
        if (shown && expanded) Column(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            ActivityV2Comparison(range, total)
            ActivityV2Breakdown(snapshot, balance, showBalance)
        }
    }
}

@Composable
private fun HeaderTextButton(label: Int, onClick: () -> Unit) = TextButton(onClick = onClick,
    contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
    Text(stringResource(label), color = PesaDesignTokens.waveOnHeader)
}

@Composable
private fun BreakdownCard(content: @Composable ColumnScope.() -> Unit) = Surface(Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap), content = content)
}

/** The period before, with both running totals. */
@Composable
private fun ActivityV2Comparison(range: ActivityV2Data?, total: Long?) {
    if (range == null) return
    val prior = range.previous?.summary?.let(::activityTickerMoneyOut)
    BreakdownCard {
        if (prior != null) BreakdownLine(stringResource(R.string.activity_v2_before), activityKesLabel(prior))
        else Text(stringResource(if (range.snapshot == null && !range.failed) R.string.activity_v2_comparison_loading
            else R.string.activity_v2_no_comparison), style = MaterialTheme.typography.bodyMedium, color = homeColors().muted)
        val curve = range.curve?.takeIf { it.current.lastOrNull() == total && it.previous.lastOrNull() == prior }
        if (curve != null) ActivityV2CurveChart(curve)
    }
}

@Composable
private fun ActivityV2Breakdown(snapshot: ActivityLedgerSnapshot, balance: ActivityRecordedBalance?, showBalance: Boolean) {
    val summary = snapshot.summary
    BreakdownCard {
        BreakdownHeading(stringResource(R.string.activity_v2_money_out))
        BreakdownLine(stringResource(R.string.activity_v2_expenses), activityKesLabel(summary.spentMinor))
        BreakdownLine(stringResource(R.string.activity_v2_fees), activityKesLabel(summary.feesMinor))
        if (summary.purchasesMinor > 0L) Text(stringResource(R.string.activity_v2_excluded, activityKesLabel(summary.purchasesMinor)),
            style = MaterialTheme.typography.bodySmall, color = homeColors().muted)
    }
    BreakdownCard {
        BreakdownHeading(stringResource(R.string.activity_v2_income))
        BreakdownLine(stringResource(R.string.activity_v2_income_sorted), activityKesLabel(summary.incomeMinor))
        if (summary.unresolvedCreditsMinor > 0L) BreakdownLine(stringResource(R.string.activity_v2_unsorted),
            activityKesLabel(summary.unresolvedCreditsMinor))
    }
    if (showBalance) BreakdownCard {
        BreakdownLine(stringResource(if (balance?.partial == true) R.string.activity_v2_partial_balance else R.string.activity_v2_balance),
            if (balanceMaskState().value) "••••" else balance?.amountMinor?.let(::activityKesLabel)
                ?: stringResource(R.string.activity_v2_unavailable))
    }
}

@Composable
private fun BreakdownHeading(title: String) = Text(title, Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

/** A name on the left and its amount on the right; large text puts the amount underneath. */
@Composable
private fun BreakdownLine(label: String, value: String) {
    val p = homeColors()
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium, color = p.muted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = p.ink)
    }
}

@Composable
private fun ActivityV2CurveChart(curve: ActivityV2Curve) {
    val p = homeColors()
    val peak = (curve.current + curve.previous).maxOrNull()?.coerceAtLeast(0L) ?: return
    val description = stringResource(R.string.activity_v2_chart_description)
    val accent = MaterialTheme.colorScheme.primary
    Text(activityKesLabel(peak), style = MaterialTheme.typography.bodyMedium, color = p.muted)
    Canvas(Modifier.fillMaxWidth().height(64.dp).semantics { contentDescription = description }) {
        fun path(points: List<Long>): Path = Path().apply {
            points.forEachIndexed { index, value ->
                val x = size.width * index / (points.size - 1).coerceAtLeast(1)
                val fraction = if (peak == 0L) 0f else value.toDouble().div(peak).toFloat().coerceIn(0f, 1f)
                val y = size.height * (1f - fraction)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawLine(p.outline, Offset(0f, size.height), Offset(size.width, size.height))
        drawPath(path(curve.previous), p.muted, style = Stroke(width = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 4.dp.toPx()))))
        drawPath(path(curve.current), accent, style = Stroke(width = 2.dp.toPx()))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(activityKesLabel(0L), style = MaterialTheme.typography.bodyMedium, color = p.muted)
        Text(stringResource(R.string.activity_v2_chart_legend), style = MaterialTheme.typography.bodyMedium, color = p.muted)
    }
}

/** Spending and fees per day, week or month. [current] lights the bar that is still filling up. */
@Composable
private fun ActivityHeaderBars(bars: ActivityWeekBars, current: Boolean) {
    val peak = bars.days.maxOfOrNull { it.outflow }?.takeIf { it > 0L } ?: return
    // Twelve months do not fit under their bars at large text sizes; a screen reader still names each one.
    val labelled = bars.days.size <= 7 || LocalDensity.current.fontScale <= 1.35f
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        bars.days.forEachIndexed { index, day ->
            val now = current && index == bars.days.lastIndex
            val description = stringResource(R.string.home_day_desc, day.label, activityKesLabel(day.outflow))
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally) {
                val color = if (now) PesaDesignTokens.waveHeaderBarNow else PesaDesignTokens.waveHeaderBar
                Canvas(Modifier.fillMaxWidth().height(72.dp)) {
                    val share = (day.outflow.toDouble() / peak).toFloat().coerceIn(0f, 1f)
                    val height = (size.height * share).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(color, Offset(0f, size.height - height), Size(size.width, height),
                        CornerRadius(PesaDesignTokens.barRadius.toPx()))
                }
                if (labelled) Text(day.label, Modifier.padding(top = 6.dp), maxLines = 1,
                    color = if (now) PesaDesignTokens.waveOnHeader else PesaDesignTokens.waveOnHeaderMuted,
                    style = MaterialTheme.typography.labelMedium, fontWeight = if (now) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}
