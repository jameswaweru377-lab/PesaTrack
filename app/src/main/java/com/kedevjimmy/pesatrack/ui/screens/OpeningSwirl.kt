package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val TURN = 2f * PI.toFloat()

internal fun part(now: Float, from: Float, to: Float) = ((now - from) / (to - from)).coerceIn(0f, 1f)
internal fun soft(t: Float) = t * t * (3f - 2f * t)
private fun slowing(t: Float) = 1f - (1f - t).pow(3)
private fun quick(t: Float) = if (t < 0.5f) 2f * t * t else 1f - (2f - 2f * t).pow(2) / 2f
private fun firm(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - (2f - 2f * t).pow(3) / 2f
private fun cubic(a: Float, b: Float, c: Float, d: Float, t: Float): Float {
    val u = 1f - t
    return u * u * u * a + 3f * u * u * t * b + 3f * u * t * t * c + t * t * t * d
}

internal fun DrawScope.ring(now: Float, middle: Offset) {
    val gone = part(now, 1.2f, 1.5f)
    val drawn = firm(part(now, 0.45f, 0.75f))
    if (gone >= 1f || drawn <= 0f) return
    val radius = lerp(34f, 30f, gone)
    drawArc(PesaDesignTokens.waveRibbons[1].second, -90f, 360f * drawn, false, middle - Offset(radius, radius), Size(radius * 2, radius * 2),
        alpha = 1f - gone, style = Stroke(4f, cap = StrokeCap.Round))
}

/** The logo as points round its middle, so it can start as a small twisted circle and unwind into its own shape. */
internal class TwistedLogo(pieces: List<Path>) {
    private val angles: List<FloatArray>
    private val reaches: List<FloatArray>
    /** How far the logo reaches in each direction. */
    private val rim = FloatArray(DIRECTIONS)
    private val path = Path()

    init {
        val points = pieces.map { piece ->
            val measure = PathMeasure().apply { setPath(piece, false) }
            List(OUTLINE) { measure.getPosition(measure.length * it / OUTLINE) - Offset(46f, 47f) }
        }
        angles = points.map { piece -> FloatArray(OUTLINE) { atan2(piece[it].y, piece[it].x) } }
        reaches = points.map { piece -> FloatArray(OUTLINE) { piece[it].getDistance() } }
        angles.forEachIndexed { index, piece -> piece.forEachIndexed { at, angle ->
            val direction = (turned(angle) * DIRECTIONS).toInt().coerceAtMost(DIRECTIONS - 1)
            rim[direction] = maxOf(rim[direction], reaches[index][at])
        } }
        repeat(3) { for (at in rim.indices) if (rim[at] == 0f) rim[at] = (rim[(at + DIRECTIONS - 1) % DIRECTIONS] + rim[(at + 1) % DIRECTIONS]) / 2f }
    }

    private fun turned(angle: Float) = ((angle + TURN) % TURN) / TURN
    private fun rimAt(angle: Float): Float {
        val at = turned(angle) * DIRECTIONS - 0.5f + DIRECTIONS
        return lerp(rim[at.toInt() % DIRECTIONS], rim[(at.toInt() + 1) % DIRECTIONS], at - at.toInt()).coerceAtLeast(8f)
    }

    fun DrawScope.draw(now: Float, middle: Offset, navy: Color) {
        val grow = slowing(part(now, 1.18f, 1.95f))
        if (grow <= 0f) return
        val unwind = slowing(part(now, 1.2f, 2.15f))
        val shape = firm(part(now, 1.62f, 2.12f))
        val scale = lerp(0.04f, 1.12f, grow) * (1f + 0.05f * sin(PI.toFloat() * part(now, 2f, 2.3f)))
        val turn = lerp(-TURN * 1.35f, 0f, unwind)
        val twist = lerp(5.2f, 0f, unwind) * (1f - shape * 0.6f)
        // Keeps the ribbons from showing between the pieces.
        if (shape < 1f) drawCircle(navy, 44f * scale, middle, alpha = 1f - shape)
        angles.forEachIndexed { index, piece ->
            path.rewind()
            piece.forEachIndexed { at, angle ->
                val reach = reaches[index][at]
                val outward = (reach / rimAt(angle)).coerceAtMost(1f)
                val far = lerp(outward * 39f, reach, shape) * scale
                val direction = angle + turn + twist * (1f - outward).pow(1.25f)
                val x = middle.x + cos(direction) * far
                val y = middle.y + sin(direction) * far
                if (at == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, PesaDesignTokens.openingLogo[index])
            if (shape < 1f) drawPath(path, navy, style = Stroke(lerp(3.4f, 0f, shape) * scale))
        }
    }

    private companion object { const val OUTLINE = 150; const val DIRECTIONS = 72 }
}

/** The header's height, from the status bar down, before its ribbons start to grow. */
private const val PIN_HEADER = 190f

/**
 * The header's three ribbons and three thin ones between them. Each follows one line from the left edge, off the right
 * edge, back round the ring and into its middle. That line tightens while the ribbon's front and end run along it.
 */
internal class SwirlRibbons {
    private val x = FloatArray(STEPS + 1)
    private val y = FloatArray(STEPS + 1)
    private val wide = FloatArray(STEPS + 1)
    private val lines = arrayOf(x, y, wide)
    private val sums = FloatArray(STEPS + 2)
    private val leftX = FloatArray(STEPS + 1)
    private val leftY = FloatArray(STEPS + 1)
    private val rightX = FloatArray(STEPS + 1)
    private val rightY = FloatArray(STEPS + 1)
    private val path = Path()
    private var sway = 0f
    private var top = 0f
    private var tall = 1f
    private var boardWidth = 390f
    private var middle = Offset.Zero
    private var pointX = 0f
    private var pointY = 0f

    fun DrawScope.draw(now: Float, board: Size, centre: Offset, statusBar: Float, strength: Float) {
        val tail = part(now, 1f, 1.82f).let { it * it * (1.9f - 0.9f * it) }
        if (tail >= 0.995f) return
        sway = soft(part(now, 0.25f, 1.1f))
        top = lerp(statusBar, 0f, sway)
        tall = lerp(PIN_HEADER / 300f, 1f, sway)
        boardWidth = board.width
        middle = centre
        val tight = soft(part(now, 0.72f, 1.38f))
        val front = if (now < 0.62f) 0.42f else lerp(EDGE, 1f, 1f - (1f - part(now, 0.62f, 1.5f)).pow(1.7f))
        for (ribbon in DRAW_ORDER) {
            if (ribbon > 2 && tight <= 0f) continue
            layLine(ribbon, tail, front, tight)
            outline(now >= 0.62f, tail, front)
            fill(ribbon, tight, strength)
            if (ribbon <= 2) shine(ribbon, now)
        }
    }

    private fun layLine(ribbon: Int, tail: Float, front: Float, tight: Float) {
        for (step in 0..STEPS) {
            val along = lerp(tail, front, step / STEPS.toFloat())
            val bodyWidth: Float
            if (ribbon > 2) {
                waved(BETWEEN[ribbon - 3].first, along)
                val firstX = pointX
                val firstY = pointY
                waved(BETWEEN[ribbon - 3].second, along)
                pointX = (firstX + pointX) / 2f
                pointY = (firstY + pointY) / 2f - if (ribbon == 5) 30f else 0f
                bodyWidth = 10f
            } else {
                waved(ribbon, along)
                bodyWidth = (70f - 6f * ribbon) * tall
            }
            val angle = if (along < EDGE) lerp(-2.15f, FIRST_ANGLE, along / EDGE) else lerp(FIRST_ANGLE, LAST_ANGLE, (along - EDGE) / (1f - EDGE))
            val reach = spiral(angle, LANES[ribbon])
            x[step] = lerp(pointX, middle.x + cos(angle) * reach, tight)
            y[step] = lerp(pointY, middle.y + sin(angle) * reach, tight)
            wide[step] = lerp(if (along < EDGE) bodyWidth else min(bodyWidth, reach * 0.3f), min(reach * if (ribbon > 2) 0.05f else 0.2f, 60f), tight)
        }
        smoothBend(tail, front, tight)
    }

    /**
     * Where the header ends and the whirl begins the line would have a corner and its width would jump; averaging near
     * it takes both away. The averaging grows and fades in part steps, so it leaves no bump of its own.
     */
    private fun smoothBend(tail: Float, front: Float, tight: Float) {
        if (tight > 0f) repeat(3) {
            for (line in lines) {
                for (step in 0..STEPS) sums[step + 1] = sums[step] + line[step]
                for (step in 1 until STEPS) {
                    val away = lerp(tail, front, step / STEPS.toFloat()) - EDGE
                    val near = soft((if (away < 0f) 1f + away / 0.36f else 1f - away / 0.16f).coerceIn(0f, 1f))
                    val reach = min(min(step, STEPS - step).toFloat(), SMOOTHEST * tight * near)
                    val whole = reach.toInt()
                    line[step] = lerp(average(step, whole), average(step, min(whole + 1, min(step, STEPS - step))), reach - whole)
                }
            }
        }
    }

    private fun average(step: Int, reach: Int) = (sums[step + reach + 1] - sums[step - reach]) / (2 * reach + 1)

    private fun spiral(angle: Float, lane: Float) = lane * kotlin.math.exp(-0.29f * angle + if (angle < 0f) 0.42f * angle * angle else 0f)

    /** The header's own ribbon up to [EDGE], then its way off the screen and into a loose whirl. */
    private fun waved(ribbon: Int, along: Float) {
        if (along <= EDGE) return onHeader(ribbon, along / EDGE)
        onHeader(ribbon, 1f)
        val fromX = pointX - middle.x
        val fromY = pointY - middle.y
        val first = atan2(fromY, fromX)
        val angle = lerp(first, LAST_ANGLE, (along - EDGE) / (1f - EDGE))
        val since = angle - first
        val outside = hypot(fromX, fromY) * (1f + 0.25f * sin(PI.toFloat() * (since / 1.2f).coerceIn(0f, 1f)))
        val inside = spiral(angle, LANES[ribbon] * 1.12f)
        val reach = outside * (inside / outside).pow(soft((since / 2.1f).coerceIn(0f, 1f)))
        pointX = middle.x + cos(angle) * reach
        pointY = middle.y + sin(angle) * reach
    }

    /** The middle of the ribbon waveRibbons draws, on its 390 by 300 board, starting a little off the left edge. */
    private fun onHeader(ribbon: Int, along: Float) {
        val high = 70f + 50f * ribbon
        val half = (70f - 6f * ribbon) / 2f
        val boardX: Float
        val boardY: Float
        if (along < 0.1f) {
            boardX = lerp(-80f, -10f, along * 10f)
            boardY = lerp(high + 146f, high + 90f, along * 10f)
        } else {
            val t = (along - 0.1f) / 0.9f
            if (t < 0.61f) {
                boardX = cubic(-10f, 90f, 150f, 250f, t / 0.61f)
                boardY = cubic(high + 90f, high + 10f, high + 150f, high + 60f, t / 0.61f)
            } else {
                boardX = cubic(250f, 350f, 350f, 400f, (t - 0.61f) / 0.39f)
                boardY = cubic(high + 60f, high - 30f, high - 60f, high - 30f, (t - 0.61f) / 0.39f)
            }
            pointX = boardX * boardWidth / 390f
            pointY = top + (boardY + half) * tall + 18f * sin(t * 6f + sway * 3f + ribbon * 0.5f) * sway * soft(t)
            return
        }
        pointX = boardX * boardWidth / 390f
        pointY = top + (boardY + half) * tall
    }

    private fun outline(moving: Boolean, tail: Float, front: Float) {
        for (step in 0..STEPS) {
            val along = lerp(tail, front, step / STEPS.toFloat())
            val before = (step - 1).coerceAtLeast(0)
            val after = (step + 1).coerceAtMost(STEPS)
            val runX = x[after] - x[before]
            val runY = y[after] - y[before]
            val length = hypot(runX, runY).coerceAtLeast(0.01f)
            var half = wide[step] / 2f
            if (moving) half *= ((front - along) / 0.16f).coerceIn(0f, 1f).pow(0.75f)
            if (tail > 0f) half *= ((along - tail) / 0.22f).coerceIn(0f, 1f).pow(0.8f)
            leftX[step] = x[step] - runY / length * half
            leftY[step] = y[step] + runX / length * half
            rightX[step] = x[step] + runY / length * half
            rightY[step] = y[step] - runX / length * half
        }
    }

    private fun DrawScope.fill(ribbon: Int, tight: Float, strength: Float) {
        path.rewind()
        path.moveTo(leftX[0], leftY[0])
        for (step in 1..STEPS) path.lineTo(leftX[step], leftY[step])
        for (step in STEPS downTo 0) path.lineTo(rightX[step], rightY[step])
        path.close()
        val (from, to) = PesaDesignTokens.waveRibbons[if (ribbon > 2) BETWEEN[ribbon - 3].second else ribbon]
        val dim = from.copy(alpha = lerp(0.75f * strength, 1f, tight))
        drawPath(path, Brush.horizontalGradient(0f to dim, lerp(0.8f, 0.25f, tight) to dim, lerp(1f, 0.72f, tight) to to.copy(alpha = lerp(strength, 1f, tight)),
            startX = 0f, endX = boardWidth), alpha = if (ribbon > 2) tight * 0.9f else 1f)
    }

    /** Short bright threads that run along the ribbon. */
    private fun DrawScope.shine(ribbon: Int, now: Float) {
        val strength = 0.42f * sin(PI.toFloat() * part(now, 0.35f, 1.6f))
        if (strength <= 0.01f) return
        path.rewind()
        var joined = false
        for (step in 0..STEPS) {
            val on = (step + ribbon * 23 - (now * 115f).toInt() + 4_000) % 84 < 33
            if (on) {
                val across = 0.24f + 0.1f * sin(step / 16f + ribbon)
                val px = lerp(leftX[step], rightX[step], across)
                val py = lerp(leftY[step], rightY[step], across)
                if (joined) path.lineTo(px, py) else path.moveTo(px, py)
            }
            joined = on
        }
        drawPath(path, PesaDesignTokens.waveOnHeader, alpha = strength, style = Stroke(1.1f))
    }

    private companion object {
        const val STEPS = 164
        const val SMOOTHEST = 16f
        /** How far along its line a ribbon leaves the right edge. */
        const val EDGE = 0.4f
        const val FIRST_ANGLE = -0.86f
        const val LAST_ANGLE = TURN * 2.35f
        val LANES = floatArrayOf(158f, 124f, 94f, 140f, 108f, 176f)
        val DRAW_ORDER = intArrayOf(5, 0, 3, 1, 4, 2)
        /** The two ribbons each thin one runs between; it takes the second one's colour. */
        val BETWEEN = listOf(0 to 1, 1 to 2, 0 to 0)
    }
}
