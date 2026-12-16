package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens as T
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

/** Normalized display geometry only. The ledger owns all financial totals. */
internal fun categoryFractions(values: List<Long>): List<Float> {
    if (values.isEmpty() || values.any { it <= 0L }) return emptyList()
    val weights = values.map { BigDecimal.valueOf(it) }
    val scale = weights.fold(BigDecimal.ZERO) { sum, value -> sum.add(value) }
    return weights.map { it.divide(scale, 12, RoundingMode.HALF_UP).toFloat() }
}

@Composable
internal fun ReportHero(data: ReportsInsightData) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = T.forestDeep, contentColor = T.card) {
        Box(Modifier.fillMaxWidth()) {
            Image(painterResource(R.drawable.ivory_skyline), null, alpha = .16f,
                modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(.42f),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(T.card))
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.rpt_total), style = MaterialTheme.typography.titleSmall)
                Text(data.totalWithFees?.let(::formatKesAmount) ?: stringResource(R.string.home_unavailable),
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                HorizontalDivider(color = T.card.copy(alpha = .4f))
                val summary = data.current.summary
                if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) {
                    HeroAmount(R.string.rpt_expenses, summary.spentMinor)
                    HeroAmount(R.string.rpt_fees, summary.feesMinor)
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroAmount(R.string.rpt_expenses, summary.spentMinor, Modifier.weight(1f))
                    HeroAmount(R.string.rpt_fees, summary.feesMinor, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HeroAmount(label: Int, value: Long, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall)
        Text(formatKesAmount(value), fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun CategoryEntry(top: Pair<String, Long>?, open: () -> Unit) {
    Surface(onClick = open, shape = MaterialTheme.shapes.large) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.PieChart, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.rpt_categories), fontWeight = FontWeight.Bold)
                top?.let { Text(stringResource(R.string.rpt_largest, it.first, formatKesAmount(it.second)),
                    style = MaterialTheme.typography.bodySmall) }
            }
            Icon(Icons.Rounded.ChevronRight, null)
        }
    }
}

@Composable
internal fun CategoryBreakdown(data: ReportsInsightData, broad: Int, review: () -> Unit) {
    val rows = data.spending
    val fractions = remember(rows) { categoryFractions(rows.map { it.second }) }
    val palette = listOf(T.forestMid, T.sage, T.gold, T.darkCoffee, T.transfer)
    var selected by remember(rows) { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (fractions.isNotEmpty()) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxWidth(.78f).aspectRatio(1f).padding(16.dp)) {
                            var angle = -90f
                            fractions.forEachIndexed { index, fraction ->
                                val sweep = fraction * 360f
                                drawArc(palette[index % palette.size], angle, sweep, false,
                                    style = Stroke(if (selected == index) 32.dp.toPx() else 24.dp.toPx()))
                                angle += sweep
                            }
                        }
                        Icon(Icons.Rounded.PieChart, null, Modifier.size(32.dp))
                    }
                    val row = rows.getOrNull(selected)
                    Text(row?.first ?: stringResource(R.string.rpt_expenses))
                    Text(formatKesAmount(row?.second ?: data.currentSpent),
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.rpt_excludes, formatKesAmount(data.current.summary.feesMinor)))
                    if (data.pdfContent.categoryDifferenceMinor != 0L) Text(data.pdfContent.categoryNote)
                } else Text(stringResource(R.string.rpt_empty))
            }
        }
        if (fractions.isNotEmpty()) rows.forEachIndexed { index, row ->
            Surface(onClick = { selected = if (selected == index) -1 else index },
                color = if (selected == index) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(16.dp).background(palette[index % palette.size], MaterialTheme.shapes.small))
                    Column(Modifier.weight(1f)) {
                        Text(row.first, fontWeight = FontWeight.Bold)
                        val percent = (fractions[index] * 100).roundToInt()
                        Text(if (percent == 0) stringResource(R.string.rpt_small)
                            else stringResource(R.string.rpt_percent, percent))
                    }
                    Text(formatKesAmount(row.second), Modifier.weight(1f, fill = false))
                }
            }
        }
        Text(stringResource(R.string.rpt_help), style = MaterialTheme.typography.bodySmall)
        if (broad > 0) FilledTonalButton(onClick = review, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.rpt_review, broad))
        }
    }
}
