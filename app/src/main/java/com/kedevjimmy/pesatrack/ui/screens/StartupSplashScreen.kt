package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import com.kedevjimmy.pesatrack.ui.theme.waveRibbons
import kotlin.math.hypot
import kotlin.math.min

internal const val OPENING_MS = 3_000
/** The opening's own clock, in seconds; the logo starts to unravel into the waves at [UNRAVEL]. */
private const val LENGTH = 3f
private const val UNRAVEL = 1.9f

/**
 * Plays the opening once, then calls [onDone]. A tap ends it. A phone with animations turned off goes straight on.
 * It comes before the PIN page and decides nothing about the lock.
 */
@Composable
fun StartupSplashScreen(onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val done by rememberUpdatedState(onDone)
    var skipped by remember { mutableStateOf(false) }
    LaunchedEffect(skipped) {
        if (!skipped) progress.animateTo(1f, tween(OPENING_MS, easing = LinearEasing))
        done()
    }
    StartupOpening(Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); skipped = true } }) { progress.value }
}

/**
 * Ribbons spiral into the middle and the logo turns out of them. The logo then unravels into the header's three
 * waves, and only once they rest does the page appear under them, without moving. Nothing of the person's money is on it.
 */
@Composable
internal fun StartupOpening(modifier: Modifier = Modifier, progress: () -> Float) {
    val density = LocalDensity.current
    val name = rememberTextMeasurer().measure("PesaTrack", MaterialTheme.typography.titleLarge.copy(
        color = PesaDesignTokens.waveOnHeader, fontWeight = FontWeight.Bold))
    val pieces = rememberWaveMark()
    val ribbons = remember { SwirlRibbons() }
    val waves = remember { UnravelWaves() }
    val navy = if (isWaveDark()) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader
    val strength = if (isWaveDark()) 0.62f else 1f
    val page = MaterialTheme.colorScheme.background
    val statusBar = WindowInsets.statusBars.getTop(density).toFloat()
    Canvas(modifier.fillMaxSize().semantics { contentDescription = "PesaTrack" }) {
        val now = progress() * LENGTH
        // Drawn on a board 390 wide on a phone; wider screens get a wider board, not a giant swirl.
        val unit = min(size.width / 390f, size.height / 700f)
        val middle = Offset(size.width / 2f, size.height * 0.44f)
        val arrived = openingPart(now, 2.6f, LENGTH)
        drawRect(navy)
        withTransform({ scale(unit, unit, Offset.Zero) }) { ribbons.run { draw(now, middle / unit, strength) } }
        val header = statusBar + PesaDesignTokens.lockHeaderHeight.toPx()
        val curve = PesaDesignTokens.waveCurveHeight.toPx()
        // The flying waves hand over to the header's own once they are in place.
        val landed = openingPart(now, 2.4f, 2.65f)
        // Where the logo sits beside the name: the waves leave from there.
        val big = 2.3f * unit / this.density
        val logoAt = Offset(middle.x - (6.dp.toPx() + name.size.width) * big / 2f, middle.y)
        waves.run { draw(now, logoAt, header - curve, strength * (1f - landed)) }
        if (landed > 0f) inset(0f, 0f, 0f, size.height - (header - curve)) {
            // With very large text the PIN page has no waves, so these leave as the page arrives.
            waveRibbons(strength * landed * if (fontScale > 1.35f) 1f - arrived else 1f, 0.45f)
        }
        if (arrived > 0f) pageBelow(arrived, header - curve, page)
        mark(now, arrived, middle, unit, statusBar, name, pieces)
        // The phone's own start screen is this blue; fade from it rather than jump.
        val start = 1f - openingPart(now, 0f, 0.3f)
        if (start > 0f) drawRect(PesaDesignTokens.waveOpening, alpha = start)
    }
}

/** How far a step that runs from [from] to [to] has come. */
internal fun openingPart(now: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(((now - from) / (to - from)).coerceIn(0f, 1f))

/** The page below the header, in the same curve as the header's edge, [from] down. It fades in where it will stay. */
private fun DrawScope.pageBelow(shown: Float, from: Float, page: Color) {
    val curve = PesaDesignTokens.waveCurveHeight.toPx()
    fun x(value: Float) = size.width * value / 390f
    fun y(value: Float) = from + curve * value / 50f
    drawPath(Path().apply {
        moveTo(0f, y(34f))
        cubicTo(x(90f), y(48f), x(170f), y(34f), x(240f), y(18f))
        cubicTo(x(310f), y(2f), x(350f), y(0f), x(390f), y(6f))
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }, page, alpha = shown)
}

/**
 * The three waves unravel from the logo: each flies out of the middle on one smooth line that joins its own wave in
 * the header, its end following until only the wave is left.
 */
private class UnravelWaves {
    private val x = FloatArray(LEAD + ALONG + 1)
    private val y = FloatArray(LEAD + ALONG + 1)
    private val path = Path()

    /** [height] is the height the header's waves are drawn in. */
    fun DrawScope.draw(now: Float, logoAt: Offset, height: Float, strength: Float) {
        if (strength <= 0f) return
        PesaDesignTokens.waveRibbons.forEachIndexed { index, (from, to) ->
            val late = (2 - index) * 0.07f
            val front = soft(part(now, UNRAVEL + late, 2.4f + late))
            if (front <= 0f) return@forEachIndexed
            val tail = soft(part(now, UNRAVEL + 0.2f + late, 2.52f + late))
            lay(index, logoAt, height)
            val thick = (70f - 6f * index) * height / 300f
            val first = (tail * LEAD).toInt()
            val last = (front * (LEAD + ALONG)).toInt()
            if (last - first < 2) return@forEachIndexed
            path.rewind()
            for (side in intArrayOf(1, -1)) {
                val steps: IntProgression = if (side == 1) first..last else last downTo first
                for (step in steps) {
                    val before = (step - 1).coerceAtLeast(0)
                    val after = (step + 1).coerceAtMost(LEAD + ALONG)
                    val runX = x[after] - x[before]
                    val runY = y[after] - y[before]
                    val length = hypot(runX, runY).coerceAtLeast(0.01f)
                    // Pointed at both ends while it flies.
                    val half = thick / 2f * soft(min(1f, (step - first) / 40f)) * soft(min(1f, (last - step) / 34f + if (front >= 1f) 1f else 0f))
                    val px = x[step] - side * runY / length * half
                    val py = y[step] + side * runX / length * half
                    if (side == 1 && step == first) path.moveTo(px, py) else path.lineTo(px, py)
                }
            }
            path.close()
            val left = from.copy(alpha = lerp(0.9f, 0f, front * tail))
            drawPath(path, Brush.horizontalGradient(0.45f to left, 0.8f to from.copy(alpha = 0.8f), 1f to to, startX = 0f, endX = size.width), alpha = strength)
        }
    }

    /** From the logo to the middle of wave [index] halfway across, then along that wave off the right edge. */
    private fun DrawScope.lay(index: Int, logoAt: Offset, height: Float) {
        val top = 70f + 50f * index + (70f - 6f * index) / 2f
        fun at(boardX: Float, boardY: Float) = Offset(boardX * size.width / 390f, (top + boardY) * height / 300f)
        // The wave's first curve from its half: the board points of waveRibbons.
        val a = at(-10f, 90f); val b = at(90f, 10f); val c = at(150f, 150f); val d = at(250f, 60f)
        val ab = (a + b) / 2f; val bc = (b + c) / 2f; val cd = (c + d) / 2f
        val abc = (ab + bc) / 2f; val bcd = (bc + cd) / 2f
        val join = (abc + bcd) / 2f
        val onward = (bcd - join) / (bcd - join).getDistance()
        // Up out of the logo and round into the wave, arriving the way the wave runs.
        val start = logoAt + Offset(8f * index - 8f, 8f * index - 8f)
        val rise = start + Offset(-size.width * (0.05f - 0.02f * index), -size.height * 0.16f)
        val turn = join - onward * (size.width * 0.3f)
        for (step in 0..LEAD) set(step, cubic(start, rise, turn, join, step / LEAD.toFloat()))
        val half = ALONG / 2
        for (step in 1..half) set(LEAD + step, cubic(join, bcd, cd, d, step / half.toFloat()))
        for (step in 1..ALONG - half) set(LEAD + half + step,
            cubic(d, at(350f, -30f), at(350f, -60f), at(400f, -30f), step / (ALONG - half).toFloat()))
    }

    private fun set(step: Int, point: Offset) { x[step] = point.x; y[step] = point.y }

    private fun cubic(a: Offset, b: Offset, c: Offset, d: Offset, t: Float): Offset {
        val u = 1f - t
        return a * (u * u * u) + b * (3f * u * u * t) + c * (3f * u * t * t) + d * (t * t * t)
    }

    private companion object { const val LEAD = 80; const val ALONG = 80 }
}

/**
 * The logo turns out of the swirl and slides aside as the name fades in beside it. It then draws in as the waves
 * leave it, and returns, small, where the PIN page has it once the page arrives.
 */
private fun DrawScope.mark(now: Float, arrived: Float, middle: Offset, unit: Float, statusBar: Float, name: TextLayoutResult, pieces: List<Path>) {
    val born = part(now, 0.9f, 1.55f)
    if (born <= 0f) return
    val out = 1f - (1f - born) * (1f - born) * (1f - born)
    val logo = PesaDesignTokens.compactWordmarkLogoSize.toPx()
    val gap = 6.dp.toPx()
    val gone = openingPart(now, UNRAVEL, UNRAVEL + 0.4f)
    val named = openingPart(now, 1.35f, 1.75f)
    val big = 2.3f * unit / this.density
    fun lockup(left: Float, centre: Float, scale: Float, turn: Float, grown: Float, logoShown: Float, nameShown: Float, slide: Float) =
        withTransform({ translate(left, centre - logo * scale / 2f); scale(scale, scale, Offset.Zero) }) {
            withTransform({
                rotate(turn, Offset(logo / 2f, logo / 2f))
                scale(grown, grown, Offset(logo / 2f, logo / 2f))
                scale(logo / LOGO_BOARD, logo / LOGO_BOARD, Offset.Zero)
            }) {
                pieces.forEachIndexed { index, piece -> drawPath(piece, PesaDesignTokens.openingLogo[index], alpha = logoShown) }
            }
            if (nameShown > 0f) translate(logo + gap + slide, (logo - name.size.height) / 2f) { drawText(name, alpha = nameShown) }
        }
    if (gone < 1f) {
        val left = middle.x - lerp(logo, logo + gap + name.size.width, named) * big / 2f
        lockup(left, middle.y, big, lerp(-200f, 0f, out) + 90f * gone, lerp(0.15f, 1f, out) * lerp(1f, 0.2f, gone),
            part(now, 0.9f, 1.15f) * (1f - gone), named * (1f - gone), (1f - named) * 14.dp.toPx())
    }
    if (arrived > 0f) lockup(PesaDesignTokens.screenHorizontalPadding.toPx(), statusBar + 12.dp.toPx() + logo / 2f, 1f, 0f, 1f, arrived, arrived, 0f)
}

/** The logo in the Wave colours, for the navy header. */
@Composable
internal fun WaveMark(size: Dp) {
    val pieces = rememberWaveMark()
    Canvas(Modifier.size(size)) {
        withTransform({ scale(this@Canvas.size.width / LOGO_BOARD, this@Canvas.size.width / LOGO_BOARD, Offset.Zero) }) {
            pieces.forEachIndexed { index, piece -> drawPath(piece, PesaDesignTokens.openingLogo[index]) }
        }
    }
}

@Composable
internal fun rememberWaveMark(): List<Path> = remember { logoPieces.map { PathParser().parsePathString(it).toPath() } }

/** The three parts of ic_pesatrack_home_mark, on its 100 by 100 board. */
private const val LOGO_BOARD = 100f
private val logoPieces = listOf(
    "M14,38 L14,31 C14,19 23,12 35,12 L61,12 C74,12 83,21 83,35 L83,38 Z",
    "M14,39 C23,48 32,56 42,64 L42,80 C42,84 40,86 36,86 L21,86 C17,86 14,83 14,79 Z",
    "M42,64 C42,51 54,43 83,39 C83,55 72,64 55,64 Z"
)
