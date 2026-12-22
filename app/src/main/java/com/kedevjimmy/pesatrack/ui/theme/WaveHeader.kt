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

    /** Keeps the status bar icons white while this page is on screen. */
    @Composable
    fun LightIcons() = DisposableEffect(Unit) {
        pages++
        onDispose { pages-- }
    }
}

@Composable
internal fun isWaveDark(): Boolean = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas

/** The navy header. [ribbons] stay on the right, and are left out at large text sizes where text needs the width. */
@Composable
internal fun Modifier.waveHeader(ribbons: Boolean = false): Modifier {
    val dark = isWaveDark()
    val drawRibbons = ribbons && LocalDensity.current.fontScale <= 1.35f
    return background(if (dark) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader)
        .drawBehind { if (drawRibbons) waveRibbons(if (dark) 0.62f else 1f) }
}

/** The page's rounded top edge, laid over the bottom of the header. */
@Composable
internal fun WaveSheetEdge() = Box(Modifier.fillMaxWidth().height(PesaDesignTokens.heroRadius).background(
    MaterialTheme.colorScheme.background,
    RoundedCornerShape(topStart = PesaDesignTokens.heroRadius, topEnd = PesaDesignTokens.heroRadius)))

/** Drawn on a 390 by 300 board and stretched to the header. */
private fun DrawScope.waveRibbons(strength: Float) = clipRect {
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
            0.45f to from.copy(alpha = 0f), 0.8f to from.copy(alpha = 0.75f * strength), 1f to to.copy(alpha = strength)
        ))
    }
}
