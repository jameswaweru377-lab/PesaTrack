package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.util.lerp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private const val TURN = 2f * PI.toFloat()

internal fun part(now: Float, from: Float, to: Float) = ((now - from) / (to - from)).coerceIn(0f, 1f)
internal fun soft(t: Float) = t * t * (3f - 2f * t)
/**
 * Three ribbons and three thin ones, each one unbroken spiral from off the screen into the middle. The front runs in
 * and the end follows it, both tapered to a point, so there is never a second piece or a corner.
 */
internal class SwirlRibbons {
    private val path = Path()
    private val leftX = FloatArray(STEPS + 1)
    private val leftY = FloatArray(STEPS + 1)
    private val rightX = FloatArray(STEPS + 1)
    private val rightY = FloatArray(STEPS + 1)

    fun DrawScope.draw(now: Float, middle: Offset, strength: Float) {
        RIBBONS.forEachIndexed { index, ribbon ->
            val late = index * 0.025f
            val front = soft(part(now, 0.02f + late, 1.1f + late))
            val tail = soft(part(now, 0.42f + late, 1.48f + late))
            if (front - tail < 0.004f) return@forEachIndexed
            for (step in 0..STEPS) {
                val along = tail + (front - tail) * step / STEPS
                val angle = ribbon.start + along * TURN * 2.2f + now * 0.9f
                val reach = ribbon.lane * exp(-0.30f * TURN * 2.2f * along)
                // Pointed at both ends, over a fixed share of what is on screen.
                val taper = soft(min(1f, step / (STEPS * 0.6f))) * soft(min(1f, (STEPS - step) / (STEPS * 0.4f)))
                // Levels off at 34 without a corner.
                val half = 38f * (1f - exp(-reach * ribbon.width / 38f)) * taper
                val x = middle.x + cos(angle) * reach
                val y = middle.y + sin(angle) * reach
                leftX[step] = x + cos(angle) * half
                leftY[step] = y + sin(angle) * half
                rightX[step] = x - cos(angle) * half
                rightY[step] = y - sin(angle) * half
            }
            path.rewind()
            path.moveTo(leftX[0], leftY[0])
            for (step in 1..STEPS) path.lineTo(leftX[step], leftY[step])
            for (step in STEPS downTo 0) path.lineTo(rightX[step], rightY[step])
            path.close()
            val (from, to) = PesaDesignTokens.waveRibbons[ribbon.colour]
            drawPath(path, Brush.linearGradient(listOf(from, to), Offset(middle.x - 180f, middle.y - 180f), Offset(middle.x + 180f, middle.y + 180f)),
                alpha = strength * ribbon.alpha)
        }
    }

    private class Ribbon(val colour: Int, val start: Float, val lane: Float, val width: Float, val alpha: Float)

    private companion object {
        const val STEPS = 180
        val RIBBONS = listOf(
            Ribbon(0, 2.5f, 520f, 0.17f, 1f), Ribbon(0, 3.3f, 545f, 0.025f, 0.7f),
            Ribbon(1, 2.8f, 430f, 0.15f, 1f), Ribbon(1, 3.7f, 465f, 0.022f, 0.8f),
            Ribbon(2, 3.1f, 350f, 0.14f, 1f), Ribbon(2, 2.2f, 385f, 0.02f, 0.8f))
    }
}
