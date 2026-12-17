package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Share of a limit used, 0..1 for the arc; null when there is nothing to measure against. */
internal fun ringFraction(percent: Int?): Float? = percent?.let { (it / 100f).coerceIn(0f, 1f) }

/** True when the used amount is past its limit, so the ring should warn instead of reassure. */
internal fun ringOverLimit(percent: Int?): Boolean = percent != null && percent > 100

/** One round-capped progress ring; [content] sits in the centre. [fraction] null draws the track only. */
@Composable
internal fun ProgressRing(
    fraction: Float?, color: Color, track: Color, description: String,
    diameter: Dp = 92.dp, content: @Composable () -> Unit
) {
    Box(Modifier.size(diameter).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            drawArc(track, -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            if (fraction != null && fraction > 0f) {
                drawArc(color, -90f, 360f * fraction, false, topLeft, arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        content()
    }
}
