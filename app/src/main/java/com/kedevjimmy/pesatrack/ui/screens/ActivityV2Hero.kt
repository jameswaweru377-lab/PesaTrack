package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.ActivityLedgerSnapshot
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

@Composable
internal fun ActivityV2Hero(
    snapshot: ActivityLedgerSnapshot,
    payCycleMode: Boolean,
    balance: ActivityRecordedBalance?,
    ready: Boolean,
    showBalance: Boolean,
    range: ActivityV2Data?,
    reviewCount: Int,
    onIncome: () -> Unit,
    onReview: () -> Unit,
    onRetry: () -> Unit
) {
    val p = homeColors()
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = p.cream) {
        Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Text(stringResource(if (payCycleMode) R.string.activity_v2_cycle_total else R.string.activity_v2_spent),
                style = MaterialTheme.typography.titleSmall, color = p.muted)
            if (!ready) {
                Text(stringResource(if (range?.failed == true) R.string.activity_v2_load_error
                    else R.string.activity_v2_loading), color = p.ink)
                if (range?.failed == true) TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.activity_v2_retry))
                }
            } else {
                val total = activityTickerMoneyOut(snapshot.summary)
                Text(total?.let(::activityKesLabel) ?: stringResource(R.string.activity_v2_unavailable),
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold, color = p.ink)
                ActivityV2Comparison(range, total)
                var expanded by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.activity_v2_hide_breakdown
                        else R.string.activity_v2_show_breakdown))
                }
                if (expanded) ActivityV2Breakdown(snapshot, balance, showBalance)
                Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                    ActivityV2MetricChip(stringResource(R.string.activity_v2_income), activityKesLabel(snapshot.summary.incomeMinor),
                        onIncome, Modifier.weight(1f))
                    ActivityV2MetricChip(stringResource(R.string.activity_v2_to_review), reviewCount.toString(),
                        onReview, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ActivityV2Comparison(range: ActivityV2Data?, total: Long?) {
    if (range == null) return
    val p = homeColors()
    val prior = range.previous?.summary?.let(::activityTickerMoneyOut)
    Text(when {
        range.snapshot == null && !range.failed -> stringResource(R.string.activity_v2_comparison_loading)
        prior == null -> stringResource(R.string.activity_v2_no_comparison)
        else -> stringResource(R.string.activity_v2_prior, activityKesLabel(prior))
    },
        style = MaterialTheme.typography.bodyMedium, color = p.muted)
    val curve = range.curve?.takeIf { it.current.lastOrNull() == total && it.previous.lastOrNull() == prior }
    if (curve != null) ActivityV2CurveChart(curve)
}

@Composable
private fun ActivityV2Breakdown(snapshot: ActivityLedgerSnapshot, balance: ActivityRecordedBalance?, showBalance: Boolean) {
    val p = homeColors()
    if (snapshot.summary.purchasesMinor > 0L) Text(
        stringResource(R.string.activity_v2_excluded, activityKesLabel(snapshot.summary.purchasesMinor)),
        style = MaterialTheme.typography.bodyMedium, color = p.muted)
    Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        ActivityV2Amount(stringResource(R.string.activity_v2_expenses), activityKesLabel(snapshot.summary.spentMinor),
            Modifier.weight(1f))
        ActivityV2Amount(stringResource(R.string.activity_v2_fees), activityKesLabel(snapshot.summary.feesMinor),
            Modifier.weight(1f))
    }
    if (snapshot.summary.unresolvedCreditsMinor > 0L) Text(
        stringResource(R.string.activity_v2_unclassified, activityKesLabel(snapshot.summary.unresolvedCreditsMinor)),
        style = MaterialTheme.typography.bodyMedium, color = p.muted)
    if (showBalance) ActivityV2Amount(
        stringResource(if (balance?.partial == true) R.string.activity_v2_partial_balance else R.string.activity_v2_balance),
        if (balanceMaskState().value) "••••" else balance?.amountMinor?.let(::activityKesLabel)
            ?: stringResource(R.string.activity_v2_unavailable), Modifier.fillMaxWidth())
}

@Composable
private fun ActivityV2Amount(label: String, value: String, modifier: Modifier) {
    val p = homeColors()
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = p.muted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = p.ink)
    }
}

@Composable
private fun ActivityV2MetricChip(label: String, value: String, onClick: () -> Unit, modifier: Modifier) {
    val p = homeColors()
    Surface(onClick = onClick, modifier = modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget),
        shape = RoundedCornerShape(PesaDesignTokens.chipRadius), color = p.white) {
        Column(Modifier.padding(PesaDesignTokens.compactGap)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = p.muted)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = p.ink)
        }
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
