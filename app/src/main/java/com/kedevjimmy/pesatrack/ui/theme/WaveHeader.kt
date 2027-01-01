package com.kedevjimmy.pesatrack.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity

/** Pages with a navy header on screen. Two pages overlap while one tab replaces another. */
internal object WaveStatusBar {
    var pages by mutableIntStateOf(0)
        private set

    /** Pages that are a light colour even in dark mode. */
    var lightPages by mutableIntStateOf(0)
        private set

    @Composable
    fun DarkIcons() = DisposableEffect(Unit) {
        lightPages++
        onDispose { lightPages-- }
    }

    /** Keeps the status bar icons white while this page is on screen. */
    @Composable
    fun LightIcons() = DisposableEffect(Unit) {
        pages++
        onDispose { pages-- }
    }
}

@Composable
internal fun isWaveDark(): Boolean = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas

/**
 * The navy header. [ribbons] fade in from [fadeFrom] of the width so text on the left stays clear, or cross the whole
 * width when it is 0. They are left out at large text sizes where text needs the width.
 */
@Composable
internal fun Modifier.waveHeader(ribbons: Boolean = false, fadeFrom: Float = 0.45f, strength: Float = 1f): Modifier {
    val dark = isWaveDark()
    val drawRibbons = ribbons && LocalDensity.current.fontScale <= 1.35f
    return background(if (dark) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader)
        .drawBehind { if (drawRibbons) waveRibbons(strength * if (dark) 0.62f else 1f, fadeFrom) }
}

/** The page's rounded top edge, laid over the bottom of the header. */
@Composable
internal fun WaveSheetEdge(radius: androidx.compose.ui.unit.Dp = PesaDesignTokens.heroRadius) = Box(Modifier.fillMaxWidth().height(radius).background(
    MaterialTheme.colorScheme.background,
    RoundedCornerShape(topStart = radius, topEnd = radius)))

/** First-run pages meet the header in a curve instead of [WaveSheetEdge]. Drawn on a 390 by 50 board. */
@Composable
internal fun WaveCurveEdge() {
    val page = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxWidth().height(PesaDesignTokens.waveCurveHeight).drawBehind {
        fun x(value: Float) = size.width * value / 390f
        fun y(value: Float) = size.height * value / 50f
        drawPath(Path().apply {
            moveTo(0f, y(34f))
            cubicTo(x(90f), y(48f), x(170f), y(34f), x(240f), y(18f))
            cubicTo(x(310f), y(2f), x(350f), y(0f), x(390f), y(6f))
            lineTo(x(390f), y(50f))
            lineTo(0f, y(50f))
            close()
        }, page)
    })
}

/** Drawn on a 390 by 300 board and stretched to the header. */
internal fun DrawScope.waveRibbons(strength: Float, fadeFrom: Float) = clipRect {
    fun x(value: Float) = size.width * value / 390f
    fun y(value: Float) = size.height * value / 300f
    PesaDesignTokens.waveRibbons.forEachIndexed { index, (from, to) ->
        val top = 70f + 50f * index
        val depth = 70f - 6f * index
        drawPath(Path().apply {
            moveTo(x(-10f), y(top + 90f))
            cubicTo(x(90f), y(top + 10f), x(150f), y(top + 150f), x(250f), y(top + 60f))
            cubicTo(x(350f), y(top - 30f), x(350f), y(top - 60f), x(400f), y(top - 30f))
            lineTo(x(400f), y(top - 30f + depth))
            cubicTo(x(330f), y(top - 30f + depth), x(300f), y(top + 60f + depth), x(240f), y(top + 70f + depth))
            cubicTo(x(180f), y(top + 80f + depth), x(90f), y(top + 20f + depth), x(-10f), y(top + 90f + depth))
            close()
        }, Brush.horizontalGradient(
            fadeFrom to from.copy(alpha = if (fadeFrom > 0f) 0f else 0.75f * strength), 0.8f to from.copy(alpha = 0.75f * strength), 1f to to.copy(alpha = strength)
        ))
    }
}
