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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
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
import kotlin.math.min

internal const val OPENING_MS = 2_550
/** The swirl has its own clock, in seconds. The opening joins it here, and the logo starts to settle at [SETTLE]. */
private const val START = 0.45f
private const val SETTLE = 2.3f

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
 * The header's ribbons bend round a ring and wind into it, the circle they make unwinds into the logo, and the logo
 * settles into the header the next page starts with. Nothing of the person's money is on it.
 */
@Composable
internal fun StartupOpening(modifier: Modifier = Modifier, progress: () -> Float) {
    val density = LocalDensity.current
    val name = rememberTextMeasurer().measure("PesaTrack", MaterialTheme.typography.headlineLarge.copy(
        color = PesaDesignTokens.waveOnHeader, fontWeight = FontWeight.Bold, fontSize = with(density) { 27.dp.toSp() }))
    val pieces = rememberWaveMark()
    val logo = remember { TwistedLogo(pieces) }
    val ribbons = remember { SwirlRibbons() }
    val navy = if (isWaveDark()) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader
    val strength = if (isWaveDark()) 0.62f else 1f
    val page = MaterialTheme.colorScheme.background
    val statusBar = WindowInsets.statusBars.getTop(density).toFloat()
    Canvas(modifier.fillMaxSize().semantics { contentDescription = "PesaTrack" }) {
        val now = lerp(START, SETTLE + 0.7f, progress())
        // Drawn on a board 390 wide on a phone; wider screens get a wider board, not a giant ring.
        val unit = min(size.width / 390f, size.height / 700f)
        val board = Size(size.width / unit, size.height / unit)
        val middle = Offset(board.width / 2f, board.height * 0.44f)
        val settle = openingPart(now, SETTLE, SETTLE + 0.7f)
        drawRect(navy)
        withTransform({ scale(unit, unit, Offset.Zero) }) {
            ribbons.run { draw(now, board, middle, statusBar / unit, strength) }
            ring(now, middle)
            if (now < SETTLE) logo.run { draw(now, middle, navy) }
        }
        val headerHeight = 300.dp.toPx()
        // Three pages wide while they pour in from the top right corner, so their left end is never on screen.
        if (settle > 0f) withTransform({
            translate(top = lerp(-size.height * 1.5f, 0f, settle))
            rotate(lerp(-30f, 0f, settle), Offset(size.width, 0f))
        }) { inset(size.width * lerp(-2.4f, 0f, settle), 0f, 0f, size.height - lerp(size.height * 1.5f, headerHeight, settle)) { waveRibbons(strength, 0f) } }
        risingPage(settle, headerHeight - 14.dp.toPx(), page)
        mark(now, settle, middle * unit, unit, statusBar, name, pieces)
        // The phone's own start screen is this blue; fade from it rather than jump.
        val start = 1f - openingPart(now, START, START + 0.25f)
        if (start > 0f) drawRect(PesaDesignTokens.waveOpening, alpha = start)
    }
}

/** How far a step that runs from [from] to [to] has come. */
internal fun openingPart(now: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(((now - from) / (to - from)).coerceIn(0f, 1f))

private fun DrawScope.risingPage(rise: Float, headerHeight: Float, page: Color) {
    if (rise <= 0f) return
    val curve = 44.dp.toPx()
    val top = lerp(size.height + curve, headerHeight, rise)
    // Steeper while it moves, the first-run curve when it rests.
    val swing = curve * lerp(2.5f, 1f, rise)
    drawPath(Path().apply {
        moveTo(0f, top)
        cubicTo(size.width * 0.23f, top + swing * 0.3f, size.width * 0.44f, top, size.width * 0.62f, top - swing * 0.35f)
        cubicTo(size.width * 0.8f, top - swing * 0.7f, size.width * 0.9f, top - swing * 0.75f, size.width, top - swing * 0.6f)
        lineTo(size.width, size.height + swing)
        lineTo(0f, size.height + swing)
        close()
    }, page)
}

/**
 * The name appears under the finished logo from its first letter to its last; then both move to the header, side by
 * side. [middle] is where the ring is, in pixels, and [unit] the size of one step of the swirl's board.
 */
private fun DrawScope.mark(now: Float, settle: Float, middle: Offset, unit: Float, statusBar: Float, name: TextLayoutResult, pieces: List<Path>) {
    val shown = part(now, 1.95f, SETTLE)
    if (shown <= 0f) return
    val endSize = 64.dp.toPx() * 0.62f
    val end = Offset(16.dp.toPx(), statusBar + 12.dp.toPx())
    if (now >= SETTLE) {
        // The twisted logo is exactly this once unwound: 1.12 board steps for each of the logo's own, round (46, 47).
        val from = middle - Offset(46f, 47f) * (1.12f * unit)
        val scale = lerp(1.12f * unit, endSize / LOGO_BOARD, settle)
        withTransform({ translate(lerp(from.x, end.x, settle), lerp(from.y, end.y, settle)); scale(scale, scale, Offset.Zero) }) {
            pieces.forEachIndexed { index, piece -> drawPath(piece, PesaDesignTokens.openingLogo[index]) }
        }
    }
    val width = name.size.width.toFloat()
    val height = name.size.height.toFloat()
    val scale = lerp(1f, 0.78f, settle)
    val x = lerp(middle.x - width / 2f, end.x + endSize + 6.dp.toPx(), settle)
    val y = lerp(middle.y + 82f * unit - height / 2f, end.y + (endSize - height * scale) / 2f, settle)
    val front = shown * width * 1.4f
    withTransform({ translate(x, y); scale(scale, scale, Offset.Zero) }) {
        drawText(name, Brush.horizontalGradient(listOf(PesaDesignTokens.waveOnHeader, PesaDesignTokens.waveOnHeader.copy(alpha = 0f)), front - width * 0.4f, front))
    }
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
