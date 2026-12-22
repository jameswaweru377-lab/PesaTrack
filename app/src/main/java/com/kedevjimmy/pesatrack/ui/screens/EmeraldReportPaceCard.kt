package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens as D

/** Real cumulative values only. All monetary data comes from ReportsInsightsReader. */
@Composable
internal fun EmeraldReportPaceCard(pace: ReportPaceSeries) {
    val scheme = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale > 1.35f
    Surface(shape = MaterialTheme.shapes.medium, color = scheme.surface,
        border = BorderStroke(D.cardOutlineWidth, scheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(D.cardContentPadding), verticalArrangement = Arrangement.spacedBy(D.compactGap)) {
            Text(stringResource(R.string.emerald_pace_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (large) Column {
                PaceAmount(R.string.emerald_pace_current, pace.current.last(), scheme.secondary, Modifier.fillMaxWidth())
                PaceAmount(R.string.emerald_pace_prior, pace.prior?.lastOrNull(), scheme.onSurfaceVariant, Modifier.fillMaxWidth())
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(D.compactGap)) {
                PaceAmount(R.string.emerald_pace_current, pace.current.last(), scheme.secondary, Modifier.weight(1f))
                PaceAmount(R.string.emerald_pace_prior, pace.prior?.lastOrNull(), scheme.onSurfaceVariant, Modifier.weight(1f))
            }
            PacePlot(pace)
            Text(stringResource(R.string.emerald_pace_note), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PaceAmount(title: Int, value: Long?, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(stringResource(title), style = MaterialTheme.typography.labelMedium, color = color)
        Text(value?.let(KesMoneyFormat::amount) ?: stringResource(R.string.emerald_pace_unavailable),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun PacePlot(pace: ReportPaceSeries) {
    val colors = MaterialTheme.colorScheme
    val values = pace.current + pace.prior.orEmpty()
    val minimum = minOf(0L, values.minOrNull() ?: 0L)
    val maximum = maxOf(0L, values.maxOrNull() ?: 0L)
    val chartSpan = (maximum.toDouble() - minimum.toDouble()).coerceAtLeast(1.0)
    val description = stringResource(R.string.emerald_pace_description)
    Text(KesMoneyFormat.amount(maximum), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    Canvas(Modifier.fillMaxWidth().height(112.dp).semantics { contentDescription = description }) {
        val bottom = size.height - 4.dp.toPx()
        val top = 4.dp.toPx()
        repeat(5) { i ->
            val y = top + (bottom - top) * i / 4f
            drawLine(colors.outlineVariant, Offset(0f,y), Offset(size.width,y), 1.dp.toPx())
        }
        fun points(series: List<Long>) = series.mapIndexed { i,v ->
            Offset(size.width * i / (series.size - 1).coerceAtLeast(1),
                bottom - ((v.toDouble() - minimum.toDouble()) / chartSpan).toFloat() * (bottom - top))
        }
        fun line(series: List<Long>, color: Color, fill: Boolean) {
            if (series.size < 2) return
            val pts = points(series)
            val path = Path().apply { moveTo(pts.first().x, pts.first().y); pts.drop(1).forEach { lineTo(it.x,it.y) } }
            if (fill) {
                val area = Path().apply {
                    moveTo(pts.first().x, bottom); pts.forEach { lineTo(it.x, it.y) }
                    lineTo(pts.last().x, bottom); close()
                }
                drawPath(area, color.copy(alpha = .12f))
            }
            drawPath(path, color, style = Stroke(2.dp.toPx()))
            drawCircle(color, 3.dp.toPx(), pts.last())
        }
        pace.prior?.let { line(it, colors.onSurfaceVariant, false) }
        line(pace.current, colors.secondary, true)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(KesMoneyFormat.amount(minimum), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Text(stringResource(R.string.emerald_pace_end), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}
