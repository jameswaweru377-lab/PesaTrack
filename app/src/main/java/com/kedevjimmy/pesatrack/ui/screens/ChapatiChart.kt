package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import kotlin.math.cos
import kotlin.math.sin

/** Brown spots on the dough: distance from the middle, angle and width, on a chapati 200 across. */
private val SPOTS = listOf(Triple(30f, 23f, 6f), Triple(52f, 63f, 5f), Triple(44f, 120f, 7f), Triple(60f, 166f, 5f), Triple(34f, 206f, 6f),
    Triple(58f, 246f, 6f), Triple(48f, 298f, 7f), Triple(62f, 6f, 4f), Triple(62f, 332f, 4f), Triple(20f, 281f, 4f))

/** "Who ate the chapati?": each slice is one group's share. The amounts are written under it. */
@Composable
internal fun ChapatiChart(spending: List<Pair<String, Long>>, onAll: () -> Unit) {
    val other = stringResource(R.string.rpt_ring_other)
    val slices = remember(spending, other) { ringSlices(spending, other) }
    if (slices.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val named = listOf(scheme.primary) + if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts
    val colors = slices.mapIndexed { index, slice -> if (slice.label == other) scheme.onSurfaceVariant else named[index % named.size] }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PlanPageHeading(stringResource(R.string.rpt_chapati)) { androidx.compose.material3.TextButton(onAll) { Text(stringResource(R.string.rpt_see_all)) } }
        val chapati = @Composable { size: Dp -> Chapati(slices.map { it.fraction }, colors, size) }
        val words = @Composable { modifier: Modifier -> Column(modifier) {
            slices.forEachIndexed { index, slice ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(12.dp).background(colors[index], MaterialTheme.shapes.extraSmall))
                    Text(groupName(slice.label), Modifier.weight(1f), scheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(KesMoneyFormat.number(slice.amountMinor), color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }
        } }
        if (planLargeText()) { chapati(204.dp); words(Modifier.padding(top = 8.dp)) }
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { chapati(124.dp); words(Modifier.weight(1f)) }
    }
}

/** Payments nobody has sorted are called the same thing everywhere on Reports. */
@Composable
internal fun groupName(label: String): String = if (label == "Uncategorized") stringResource(R.string.rpt_not_sorted) else label

/** The chapati itself, cut into [fractions] that add up to one. Decoration: the amounts are written beside it. */
@Composable
internal fun Chapati(fractions: List<Float>, colors: List<Color>, size: Dp = 204.dp) =
    Canvas(Modifier.size(size).clearAndSetSemantics {}) {
        val unit = this.size.width / 200f
        var start = -90f
        fractions.forEachIndexed { index, fraction ->
            val sweep = fraction * 360f
            val middle = Math.toRadians(start + sweep / 2.0)
            val away = if (fractions.size > 1) Offset(cos(middle).toFloat(), sin(middle).toFloat()) * (4f * unit) else Offset.Zero
            val gap = if (fractions.size > 1) minOf(4f, sweep / 3f) else 0f
            fun box(radius: Float) = Offset((100f - radius) * unit, (100f - radius) * unit) + away to Size(2 * radius * unit, 2 * radius * unit)
            box(91f).let { (at, area) -> drawArc(PesaDesignTokens.chapatiEdge, start, sweep, true, at, area) }
            box(88f).let { (at, area) -> drawArc(PesaDesignTokens.chapatiDough, start, sweep, true, at, area) }
            box(81f).let { (at, area) ->
                drawArc(colors[index], start + gap / 2, sweep - gap, false, at, area, style = Stroke(13f * unit))
            }
            start += sweep
        }
        SPOTS.forEach { (far, angle, wide) ->
            val turn = Math.toRadians(angle.toDouble())
            val at = Offset((100f + far * cos(turn).toFloat()) * unit, (100f + far * sin(turn).toFloat()) * unit)
            rotate(angle, at) {
                drawOval(PesaDesignTokens.chapatiSpot, at - Offset(wide * unit, wide * .65f * unit), Size(2 * wide * unit, 1.3f * wide * unit), alpha = .55f)
            }
        }
    }
