package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal const val UNLOCK_SWIRL_MS = 750
private const val ARM_STEPS = 160

/**
 * Plays once each time [locked] turns from true to false. Only a picture over a page that is already unlocked: it
 * decides nothing about the lock, and touches go through it.
 */
@Composable
internal fun UnlockSwirl(locked: Boolean) {
    var wasLocked by remember { mutableStateOf(locked) }
    if (locked) SideEffect { wasLocked = true }
    if (!wasLocked || locked) return
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(UNLOCK_SWIRL_MS, easing = LinearEasing))
        wasLocked = false
    }
    SwirlPicture { progress.value }
}

/** The three ribbons wind into the middle, the logo stands there for a moment, then the page shows through. */
@Composable
internal fun SwirlPicture(progress: () -> Float) {
    val pieces = rememberWaveMark()
    val navy = if (isWaveDark()) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - openingPart(progress(), 0.74f, 1f) }.testTag("unlock-swirl").clearAndSetSemantics {}) {
        val now = progress()
        drawRect(navy)
        val wind = openingPart(now, 0f, 0.62f)
        if (wind < 1f) PesaDesignTokens.waveRibbons.forEachIndexed { arm, (_, colour) ->
            arm(arm * 0.5f, wind) { from, to, width -> drawLine(colour, from, to, width, StrokeCap.Round) }
        }
        val stand = openingPart(now, 0.4f, 0.66f)
        val mark = 84.dp.toPx() * lerp(0.3f, 1f, stand) * lerp(1f, 1.25f, openingPart(now, 0.74f, 1f))
        if (stand > 0f) withTransform({ translate((size.width - mark) / 2f, (size.height - mark) / 2f); scale(mark / 100f, mark / 100f, Offset.Zero) }) {
            pieces.forEachIndexed { index, piece -> drawPath(piece, PesaDesignTokens.openingLogo[index], alpha = stand) }
        }
    }
}

/** One ribbon as a spiral: thin at the middle, wide at its outer end, turning while it shrinks. */
private fun DrawScope.arm(start: Float, wind: Float, line: (Offset, Offset, Float) -> Unit) {
    val reach = hypot(size.width, size.height) * lerp(0.75f, 0f, wind)
    val wide = 64.dp.toPx() * (1f - wind)
    fun point(along: Float): Offset {
        val angle = start + along * 1.6f * 2f * PI.toFloat() + wind * 5f
        return Offset(center.x + cos(angle) * reach * along * along, center.y + sin(angle) * reach * along * along)
    }
    repeat(ARM_STEPS) { step ->
        line(point(step / ARM_STEPS.toFloat()), point((step + 1) / ARM_STEPS.toFloat()), wide * (step + 1) / ARM_STEPS + 1f)
    }
}
