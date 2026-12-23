package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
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

/** Plays the opening once, then calls [onDone]. A phone with animations turned off goes straight on. */
@Composable
fun StartupSplashScreen(returningUser: Boolean, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(StartupSplashPolicy.durationMs(returningUser), easing = LinearEasing))
        done()
    }
    StartupOpening { progress.value }
}

/**
 * The logo comes together, its name slides out, then navy and the ribbons sweep over and settle into the header the
 * next page starts with. Nothing of the person's money is on it.
 */
@Composable
internal fun StartupOpening(progress: () -> Float) {
    val density = LocalDensity.current
    val name = rememberTextMeasurer().measure("PesaTrack", MaterialTheme.typography.headlineLarge.copy(
        color = PesaDesignTokens.waveOnHeader, fontWeight = FontWeight.Bold, fontSize = with(density) { 34.dp.toSp() }))
    val pieces = rememberWaveMark()
    val navy = if (isWaveDark()) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader
    val strength = if (isWaveDark()) 0.62f else 1f
    val page = MaterialTheme.colorScheme.background
    val statusBar = WindowInsets.statusBars.getTop(density).toFloat()
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = "PesaTrack" }) {
        val now = progress()
        val headerHeight = 300.dp.toPx()
        drawRect(PesaDesignTokens.waveOpening)
        navySweep(openingPart(now, 0.5f, 0.78f), navy)
        val settle = openingPart(now, 0.55f, 0.94f)
        // Three pages wide while they pour in from the top right corner, so their left end is never on screen.
        if (settle > 0f) withTransform({
            translate(top = lerp(-size.height * 1.5f, 0f, settle))
            rotate(lerp(-30f, 0f, settle), Offset(size.width, 0f))
        }) { inset(size.width * lerp(-2.4f, 0f, settle), 0f, 0f, size.height - lerp(size.height * 1.5f, headerHeight, settle)) { waveRibbons(strength, 0f) } }
        risingPage(openingPart(now, 0.62f, 0.96f), headerHeight - 14.dp.toPx(), page)
        logo(now, settle, statusBar, name, pieces)
    }
}

/** How far a step that runs from [from] to [to] has come. */
internal fun openingPart(now: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(((now - from) / (to - from)).coerceIn(0f, 1f))

private fun DrawScope.navySweep(sweep: Float, navy: Color) {
    if (sweep <= 0f) return
    val foot = size.width * lerp(-0.1f, 2.3f, sweep)
    val top = foot - size.width
    drawPath(Path().apply {
        moveTo(-size.width * 2, 0f)
        lineTo(top, 0f)
        cubicTo(top + size.width * 0.1f, size.height * 0.4f, foot - size.width * 0.5f, size.height * 0.6f, foot, size.height)
        lineTo(-size.width * 2, size.height)
        close()
    }, navy)
}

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

private fun DrawScope.logo(now: Float, settle: Float, statusBar: Float, name: TextLayoutResult, pieces: List<Path>) {
    val join = openingPart(now, 0f, 0.3f)
    val spell = openingPart(now, 0.26f, 0.46f)
    val mark = 64.dp.toPx()
    val gap = 10.dp.toPx()
    val shown = (gap + name.size.width) * spell
    val scale = lerp(1f, 0.62f, settle)
    val x = lerp((size.width - mark - shown) / 2f, 16.dp.toPx(), settle)
    val y = lerp((size.height - mark) / 2f, statusBar + 12.dp.toPx(), settle)
    withTransform({ translate(x, y); scale(scale, scale, Offset.Zero) }) {
        withTransform({
            scale(mark / LOGO_BOARD, mark / LOGO_BOARD, Offset.Zero)
            rotate(lerp(-70f, 0f, join), Offset(LOGO_BOARD / 2, LOGO_BOARD / 2))
        }) {
            pieces.forEachIndexed { index, piece ->
                val (fromX, fromY) = logoStarts[index]
                withTransform({ translate(fromX * (1f - join), fromY * (1f - join)) }) {
                    drawPath(piece, PesaDesignTokens.openingLogo[index], alpha = (join * 1.6f).coerceAtMost(1f))
                }
            }
        }
        if (spell > 0f) clipRect(left = mark, top = 0f, right = mark + shown, bottom = mark) {
            drawText(name, topLeft = Offset(mark + gap, (mark - name.size.height) / 2f), alpha = spell)
        }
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

/** The three parts of ic_pesatrack_home_mark, on its 100 by 100 board, and where each one flies in from. */
private const val LOGO_BOARD = 100f
private val logoPieces = listOf(
    "M14,38 L14,31 C14,19 23,12 35,12 L61,12 C74,12 83,21 83,35 L83,38 Z",
    "M14,39 C23,48 32,56 42,64 L42,80 C42,84 40,86 36,86 L21,86 C17,86 14,83 14,79 Z",
    "M42,64 C42,51 54,43 83,39 C83,55 72,64 55,64 Z"
)
private val logoStarts = listOf(60f to -90f, -110f to 50f, 110f to 80f)
