package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/** One arc of the spending ring; [fraction] is the share of the total, 0..1. */
internal data class RingSlice(val label: String, val amountMinor: Long, val fraction: Float)

/**
 * Groups [spending] into at most [maxNamed] named slices plus one [otherLabel] slice.
 * Non-positive amounts are ignored, so the fractions always add up to 1 (or the list is empty).
 */
internal fun ringSlices(
    spending: List<Pair<String, Long>>, otherLabel: String, maxNamed: Int = 4
): List<RingSlice> {
    val positive = spending.filter { it.second > 0L }.sortedByDescending { it.second }
    val total = positive.sumOf { it.second }
    if (total <= 0L) return emptyList()
    val named = positive.take(maxNamed)
    val restMinor = positive.drop(maxNamed).sumOf { it.second }
    val all = named + if (restMinor > 0L) listOf(otherLabel to restMinor) else emptyList()
    return all.map { RingSlice(it.first, it.second, it.second.toFloat() / total.toFloat()) }
}

/**
 * Sums each [points] pair (epochMs, amountMinor) into the day that contains it.
 * [dayStartsMs] holds N+1 ascending boundaries for N days; points outside them are ignored.
 */
internal fun bucketByDay(points: List<Pair<Long, Long>>, dayStartsMs: List<Long>): List<Long> {
    if (dayStartsMs.size < 2) return emptyList()
    val sums = LongArray(dayStartsMs.size - 1)
    points.forEach { (at, amount) ->
        if (amount <= 0L || at < dayStartsMs.first() || at >= dayStartsMs.last()) return@forEach
        val day = dayStartsMs.indexOfLast { it <= at }
        if (day in sums.indices) sums[day] += amount
    }
    return sums.toList()
}

/**
 * One colour per slice: the category's own tint when it is distinct, otherwise the next unused
 * accent, and [muted] for the grouped remainder, so two slices never share a colour.
 */
internal fun ringColors(labels: List<String>, otherLabel: String, muted: Color): List<Color> {
    val fallback = listOf(
        PremiumVisualTokens.darkCoffee, PremiumVisualTokens.gold, PremiumVisualTokens.forestMid,
        PremiumVisualTokens.transfer, PremiumVisualTokens.leafReadable
    )
    val used = mutableListOf<Color>()
    return labels.map { label ->
        if (label == otherLabel) return@map muted
        val own = categoryIconVisual(label).tint
        val pick = if (own !in used && label.lowercase() !in setOf("other", "uncategorized")) own
            else fallback.firstOrNull { it !in used } ?: own
        used += pick
        pick
    }
}

/** Donut drawn from [slices]; [content] sits in the centre. Colours come from the caller's tokens. */
@Composable
internal fun SpendingRing(
    slices: List<RingSlice>, colors: List<Color>, diameter: Dp = 168.dp,
    description: String, content: @Composable BoxScope.() -> Unit
) {
    Box(Modifier.size(diameter).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 22.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val gap = if (slices.size > 1) 3f else 0f
            var start = -90f
            slices.forEachIndexed { index, slice ->
                val sweep = slice.fraction * 360f
                drawArc(
                    color = colors[index % colors.size],
                    startAngle = start + gap / 2f,
                    sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                    useCenter = false,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = arcSize,
                    style = Stroke(width = stroke)
                )
                start += sweep
            }
        }
        content()
    }
}

private const val MIN_BAR_SHARE = 0.06f
private const val HIDDEN_BAR_SHARE = 0.5f

/**
 * Each bar's height as a share of the tallest day. When balances are [hidden], every bar gets the
 * same placeholder height, so the chart cannot reveal how much was spent on one day against another.
 */
internal fun weekBarShares(values: List<Long>, hidden: Boolean): List<Float> {
    if (hidden) return List(values.size) { HIDDEN_BAR_SHARE }
    val top = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    return values.map { (it.toFloat() / top.toFloat()).coerceIn(MIN_BAR_SHARE, 1f) }
}

/** Seven rounded bars; the bar at [todayIndex] uses the accent, the rest a soft tint of it. */
@Composable
internal fun WeekBars(
    values: List<Long>, labels: List<String>, todayIndex: Int, description: String,
    hidden: Boolean, modifier: Modifier = Modifier
) {
    val shares = weekBarShares(values, hidden)
    val accent = MaterialTheme.colorScheme.primary
    Row(modifier.fillMaxWidth().height(112.dp).semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shares.forEachIndexed { index, share ->
            Column(Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(share)
                        .background(
                            if (index == todayIndex) accent else accent.copy(alpha = 0.28f),
                            RoundedCornerShape(PesaDesignTokens.chipRadius)
                        ))
                }
                Text(labels.getOrElse(index) { "" }, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    modifier = Modifier.height(18.dp))
            }
        }
    }
}
