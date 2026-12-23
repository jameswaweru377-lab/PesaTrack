package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val UNLOCK_SWIRL_MS = 2_900
/** When the page under it starts to show. A tap goes straight to here. */
internal const val UNLOCK_LIFT_MS = 2_420
private const val TURN = 2f * PI.toFloat()

/**
 * Plays once each time [locked] turns from true to false. Only a picture over a page that is already unlocked: it
 * decides nothing about the lock. Until the page shows, a touch skips ahead instead of reaching what is hidden.
 */
@Composable
internal fun UnlockSwirl(locked: Boolean) {
    var wasLocked by remember { mutableStateOf(locked) }
    if (locked) SideEffect { wasLocked = true }
    if (!wasLocked || locked) return
    val progress = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }
    LaunchedEffect(skipped) {
        val lift = UNLOCK_LIFT_MS / UNLOCK_SWIRL_MS.toFloat()
        if (skipped && progress.value < lift) progress.snapTo(lift)
        progress.animateTo(1f, tween(((1f - progress.value) * UNLOCK_SWIRL_MS).roundToInt(), easing = LinearEasing))
        wasLocked = false
    }
    SwirlPicture(Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); skipped = true } }) { progress.value }
}

/**
 * The PIN page's sheet falls, its ribbons bend round a ring and wind into it, and the circle they make unwinds into
 * the logo. Then a wave lifts it all off the page.
 */
@Composable
internal fun SwirlPicture(modifier: Modifier = Modifier, progress: () -> Float) {
    val density = LocalDensity.current
    val dark = isWaveDark()
    val navy = if (dark) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader
    val page = MaterialTheme.colorScheme.background
    val name = rememberTextMeasurer().measure("PesaTrack", MaterialTheme.typography.headlineLarge.copy(
        color = PesaDesignTokens.waveOnHeader, fontWeight = FontWeight.Bold, fontSize = with(density) { 27.dp.toSp() }))
    val pieces = rememberWaveMark()
    val logo = remember { TwistedLogo(pieces) }
    val ribbons = remember { SwirlRibbons() }
    val statusBar = WindowInsets.statusBars.getTop(density).toFloat()
    Canvas(modifier.fillMaxSize().testTag("unlock-swirl").clearAndSetSemantics {}) {
        val now = progress() * UNLOCK_SWIRL_MS / 1000f
        // Drawn on a board 390 wide on a phone; wider screens get a wider board, not a giant ring.
        val unit = min(size.width / 390f, size.height / 700f)
        val board = Size(size.width / unit, size.height / unit)
        val middle = Offset(board.width / 2f, board.height * 0.44f)
        withTransform({ scale(unit, unit, Offset.Zero) }) {
            val lift = quick(part(now, UNLOCK_LIFT_MS / 1000f, UNLOCK_SWIRL_MS / 1000f - 0.02f))
            val swell = sin(PI.toFloat() * lift)
            val edge = lerp(board.height + 40f, -190f, lift)
            val curtain = curtain(board, edge, 80f * swell + 20f)
            if (lift > 0f) {
                val (blue, pink) = PesaDesignTokens.waveRibbons.drop(1)
                drawPath(curtain(board, edge + 92f * swell, 80f * swell + 20f), Brush.horizontalGradient(listOf(pink.second, pink.first), 0f, board.width))
                drawPath(curtain(board, edge + 46f * swell, 80f * swell + 20f), Brush.horizontalGradient(listOf(blue.second, blue.first), 0f, board.width))
            }
            clipPath(curtain) {
                drawRect(navy, size = board)
                withTransform({ translate(0f, -150f * lift) }) {
                    ribbons.run { draw(now, board, middle, statusBar / unit, if (dark) 0.62f else 1f) }
                    fallingSheet(now, board, statusBar / unit + PIN_HEADER - 30f, page)
                    ring(now, middle, navy)
                    logo.run { draw(now, middle, navy) }
                    nameUnder(now, middle, name, unit)
                }
            }
        }
    }
}

private fun part(now: Float, from: Float, to: Float) = ((now - from) / (to - from)).coerceIn(0f, 1f)
private fun soft(t: Float) = t * t * (3f - 2f * t)
private fun slowing(t: Float) = 1f - (1f - t).pow(3)
private fun quick(t: Float) = if (t < 0.5f) 2f * t * t else 1f - (2f - 2f * t).pow(2) / 2f
private fun firm(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - (2f - 2f * t).pow(3) / 2f
private fun cubic(a: Float, b: Float, c: Float, d: Float, t: Float): Float {
    val u = 1f - t
    return u * u * u * a + 3f * u * u * t * b + 3f * u * t * t * c + t * t * t * d
}

/** Everything above a waving edge. */
private fun curtain(board: Size, y: Float, wave: Float) = Path().apply {
    fun x(value: Float) = board.width * value / 390f
    moveTo(x(-5f), -400f)
    lineTo(x(-5f), y + wave * 0.4f)
    cubicTo(x(90f), y + wave, x(150f), y + wave * 0.9f, x(215f), y + wave * 0.3f)
    cubicTo(x(290f), y - wave * 0.4f, x(340f), y - wave * 0.3f, x(395f), y + wave * 0.1f)
    lineTo(x(395f), -400f)
    close()
}

private fun DrawScope.fallingSheet(now: Float, board: Size, start: Float, page: Color) {
    val fall = part(now, 0.3f, 0.86f).let { it * it * (2.2f - 1.2f * it) }
    if (fall >= 1f) return
    val y = lerp(start, board.height + 190f, fall)
    val bend = lerp(14f, 95f, sin(PI.toFloat() * (fall * 1.1f).coerceAtMost(1f)))
    val band = 58f * sin(PI.toFloat() * fall * 0.9f)
    fun x(value: Float) = board.width * value / 390f
    fun sheet(top: Float) = Path().apply {
        moveTo(x(-5f), top + bend * 0.55f)
        cubicTo(x(90f), top - bend * 0.1f, x(150f), top - bend * 0.6f, x(215f), top - bend * 0.6f)
        cubicTo(x(290f), top - bend * 0.6f, x(340f), top, x(395f), top + bend * 0.35f)
        lineTo(x(395f), board.height + 400f)
        lineTo(x(-5f), board.height + 400f)
        close()
    }
    val (blue, pink) = PesaDesignTokens.waveRibbons.drop(1)
    drawPath(sheet(y - 2f * band), Brush.horizontalGradient(listOf(blue.first, blue.second), 0f, board.width))
    drawPath(sheet(y - band), Brush.horizontalGradient(listOf(pink.second, pink.first), 0f, board.width))
    drawPath(sheet(y), page)
}

private fun DrawScope.ring(now: Float, middle: Offset, navy: Color) {
    val gone = part(now, 1.2f, 1.5f)
    if (gone >= 1f) return
    val drawn = firm(part(now, 0f, 0.26f))
    val radius = lerp(34f, 30f, gone)
    val colour = lerp(PesaDesignTokens.unlockRing, PesaDesignTokens.waveRibbons[1].second, part(now, 0.95f, 1.2f))
    val stroke = Stroke(4f, cap = StrokeCap.Round)
    drawCircle(navy, radius + 4f, middle, alpha = drawn * (1f - firm(part(now, 0.7f, 0.95f))))
    drawArc(colour, -90f, 360f * drawn, false, middle - Offset(radius, radius), Size(radius * 2, radius * 2), alpha = 1f - gone, style = stroke)
    val on = firm(part(now, 0.16f, 0.4f)) * TICK_LENGTH
    val off = firm(part(now, 0.66f, 0.86f)) * TICK_LENGTH
    if (on <= off) return
    drawPath(Path().apply {
        val from = middle + tick(off)
        moveTo(from.x, from.y)
        if (off < TICK_SHORT && on > TICK_SHORT) (middle + tick(TICK_SHORT)).let { lineTo(it.x, it.y) }
        (middle + tick(on)).let { lineTo(it.x, it.y) }
    }, colour, style = stroke)
}

private const val TICK_SHORT = 13.5f
private const val TICK_LENGTH = 42.7f
private fun tick(along: Float) = if (along < TICK_SHORT) lerpOffset(Offset(-13f, 1f), Offset(-4f, 11f), along / TICK_SHORT)
    else lerpOffset(Offset(-4f, 11f), Offset(14f, -12f), (along - TICK_SHORT) / (TICK_LENGTH - TICK_SHORT))
private fun lerpOffset(a: Offset, b: Offset, t: Float) = Offset(lerp(a.x, b.x, t), lerp(a.y, b.y, t))

/** The name appears from its first letter to its last. */
private fun DrawScope.nameUnder(now: Float, middle: Offset, name: TextLayoutResult, unit: Float) {
    val shown = part(now, 1.95f, 2.3f)
    if (shown <= 0f) return
    val width = name.size.width.toFloat()
    val front = shown * width * 1.4f
    withTransform({ translate(middle.x - width / unit / 2f, middle.y + 82f - name.size.height / unit / 2f); scale(1f / unit, 1f / unit, Offset.Zero) }) {
        drawText(name, Brush.horizontalGradient(listOf(PesaDesignTokens.waveOnHeader, PesaDesignTokens.waveOnHeader.copy(alpha = 0f)), front - width * 0.4f, front))
    }
}

/** The logo as points round its middle, so it can start as a small twisted circle and unwind into its own shape. */
private class TwistedLogo(pieces: List<Path>) {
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

/** The PIN page's header, from the status bar down, before its ribbons start to grow. */
private const val PIN_HEADER = 190f

/**
 * The header's three ribbons and three thin ones between them. Each follows one line from the left edge, off the right
 * edge, back round the ring and into its middle. That line tightens while the ribbon's front and end run along it.
 */
private class SwirlRibbons {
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
