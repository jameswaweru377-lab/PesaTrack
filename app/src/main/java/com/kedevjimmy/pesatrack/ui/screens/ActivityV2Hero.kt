package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.ActivityLedgerSnapshot
import com.kedevjimmy.pesatrack.data.local.ActivitySummary
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveSheetEdge
import com.kedevjimmy.pesatrack.ui.theme.waveHeader

/** The navy total for the chosen period, its bars, and what came in, moved and went on fees. */
@Composable
internal fun ActivityV2Hero(
    snapshot: ActivityLedgerSnapshot,
    payCycleMode: Boolean,
    ready: Boolean,
    range: ActivityV2Data?,
    onRetry: () -> Unit
) {
    val ink = PesaDesignTokens.waveOnHeader
    val shown = ready && !balanceMaskState().value
    Column(Modifier.fillMaxWidth().waveHeader()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 20.dp)) {
            if (!ready) {
                Text(stringResource(if (range?.failed == true) R.string.activity_v2_load_error
                    else R.string.activity_v2_loading), color = ink)
                if (range?.failed == true) HeaderTextButton(R.string.activity_v2_retry, onRetry)
            } else if (!shown) {
                Text(stringResource(R.string.phase2_amounts_hidden), color = ink, style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(stringResource(if (payCycleMode) R.string.activity_v2_cycle_total else R.string.activity_v2_spent),
                    color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.titleSmall)
                Text(activityTickerMoneyOut(snapshot.summary)?.let(::activityKesLabel) ?: stringResource(R.string.activity_v2_unavailable),
                    color = ink, style = MaterialTheme.typography.displaySmall)
                range?.weekBars?.let { ActivityHeaderBars(it) }
                ActivityFacts(snapshot.summary)
            }
        }
        WaveSheetEdge(PesaDesignTokens.innerRadius)
    }
}

@Composable
private fun HeaderTextButton(label: Int, onClick: () -> Unit) = TextButton(onClick = onClick,
    contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
    Text(stringResource(label), color = PesaDesignTokens.waveOnHeader)
}

/** Received money nobody has named is not in "Money in"; the Review filter asks about it. Fees are already in the total above. */
@Composable
private fun ActivityFacts(summary: ActivitySummary) {
    val facts = listOf(Triple(R.string.activity_v2_income, summary.incomeMinor, PremiumVisualTokens.darkMoneyIn),
        Triple(R.string.activity_moved, summary.transferMinor, PesaDesignTokens.waveOnHeader),
        Triple(R.string.activity_fees, summary.feesMinor, PesaDesignTokens.waveOnHeader))
    Surface(Modifier.padding(top = 16.dp).fillMaxWidth(), color = PesaDesignTokens.waveTrack, shape = MaterialTheme.shapes.large) {
        if (planLargeText()) Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            facts.forEach { (label, minor, color) -> ActivityFact(label, minor, color, Modifier.fillMaxWidth(), TextAlign.Start) }
        } else Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            facts.forEachIndexed { index, (label, minor, color) ->
                if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(PesaDesignTokens.waveTrunk))
                ActivityFact(label, minor, color, Modifier.weight(1f).padding(horizontal = 4.dp), TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ActivityFact(label: Int, minor: Long, color: Color, modifier: Modifier, align: TextAlign) =
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(KesMoneyFormat.number(minor), Modifier.fillMaxWidth(), color = color, textAlign = align,
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(stringResource(label), Modifier.fillMaxWidth(), color = PesaDesignTokens.waveOnHeaderMuted, textAlign = align,
            style = MaterialTheme.typography.bodySmall)
    }

/** The bar to light up: the one with the most spending, or none when nothing was spent. */
internal fun biggestBar(bars: List<ActivityWeekBar>): Int {
    val peak = bars.maxOfOrNull { it.outflow } ?: 0L
    return if (peak > 0L) bars.indexOfFirst { it.outflow == peak } else -1
}

/** Spending and fees per day, week or month, with the biggest one lit. */
@Composable
private fun ActivityHeaderBars(bars: ActivityWeekBars) {
    val biggest = biggestBar(bars.days)
    if (biggest < 0) return
    val peak = bars.days[biggest].outflow
    val large = planLargeText()
    // Twelve months, or large text, leave no room for an amount on each bar; a screen reader still gets every one.
    val places = bars.days.size + bars.ahead.size
    val amounts = places <= 7 && !large
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(if (places <= 5) 10.dp else 6.dp), Alignment.Bottom) {
        bars.days.forEachIndexed { index, day ->
            val lit = index == biggest
            val ink = if (lit) PesaDesignTokens.waveOnHeader else PesaDesignTokens.waveOnHeaderMuted
            val description = stringResource(R.string.home_day_desc, day.label, activityKesLabel(day.outflow))
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (amounts) Text(KesMoneyFormat.short(day.outflow), Modifier.padding(bottom = 4.dp), color = ink, maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                val share = (day.outflow.toDouble() / peak).toFloat().coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height((72 * share).coerceAtLeast(6f).dp)
                    .background(if (lit) PesaDesignTokens.waveHeaderBarNow else PesaDesignTokens.waveHeaderBar, RoundedCornerShape(PesaDesignTokens.barRadius)))
                BarLabel(day.label, places, large, lit)
            }
        }
        bars.ahead.forEach { label ->
            Column(Modifier.weight(1f).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) { BarLabel(label, places, large, false) }
        }
    }
}

/** Large text keeps only the first letter of a day or the first date of a week, and drops a twelve-month row it cannot fit. */
@Composable
private fun BarLabel(label: String, places: Int, large: Boolean, lit: Boolean) {
    if (!large || places <= 7) Text(if (!large) label else if (places == 7) label.take(1) else label.substringBefore('–'), Modifier.padding(top = 6.dp), maxLines = 1, softWrap = false,
        color = if (lit) PesaDesignTokens.waveOnHeader else PesaDesignTokens.waveOnHeaderMuted,
        style = MaterialTheme.typography.labelMedium, fontWeight = if (lit) FontWeight.Bold else FontWeight.Medium)
}
