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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import com.kedevjimmy.pesatrack.ui.theme.lockHeaderHeight
import com.kedevjimmy.pesatrack.ui.theme.lockWaves
import kotlin.math.min

internal const val OPENING_MS = 3_300
/** The opening's own clock, in seconds; the header's waves start to sweep up at [SWEEP]. */
private const val LENGTH = 3.3f
private const val SWEEP = 1.9f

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
 * Ribbons spiral into the middle and the logo turns out of them. The unlock header's waves then sweep up from the
 * lower left and the page rises under them. Nothing of the person's money is on it.
 */
@Composable
internal fun StartupOpening(modifier: Modifier = Modifier, progress: () -> Float) {
    val density = LocalDensity.current
    val name = rememberTextMeasurer().measure("PesaTrack", MaterialTheme.typography.titleLarge.copy(
        color = PesaDesignTokens.waveOnHeader, fontWeight = FontWeight.Bold))
    val pieces = rememberWaveMark()
    val ribbons = remember { SwirlRibbons() }
    val headerHeight = lockHeaderHeight()
    val navy = if (isWaveDark()) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader
    val strength = if (isWaveDark()) 0.62f else 1f
    val page = MaterialTheme.colorScheme.background
    val statusBar = WindowInsets.statusBars.getTop(density).toFloat()
    Canvas(modifier.fillMaxSize().semantics { contentDescription = "PesaTrack" }) {
        val now = progress() * LENGTH
        // Drawn on a board 390 wide on a phone; wider screens get a wider board, not a giant swirl.
        val unit = min(size.width / 390f, size.height / 700f)
        val middle = Offset(size.width / 2f, size.height * 0.44f)
        drawRect(navy)
        withTransform({ scale(unit, unit, Offset.Zero) }) { ribbons.run { draw(now, middle / unit, strength) } }
        val header = headerHeight.toPx()
        val curve = PesaDesignTokens.waveCurveHeight.toPx()
        val arrived = openingPart(now, 2.3f, LENGTH)
        // With very large text the PIN page has no waves, so these leave as the page arrives.
        lockWaves(statusBar, header, navy, strength * if (fontScale > 1.35f) 1f - arrived else 1f) {
            openingPart(now, SWEEP + 0.05f * it, 2.9f + 0.06f * it)
        }
        if (arrived > 0f) pageBelow(lerp(size.height, statusBar + header - curve, arrived), page)
        mark(now, middle, unit, statusBar, name, pieces)
        // The phone's own start screen is this blue; fade from it rather than jump.
        val start = 1f - openingPart(now, 0f, 0.3f)
        if (start > 0f) drawRect(PesaDesignTokens.waveOpening, alpha = start)
    }
}

/** How far a step that runs from [from] to [to] has come. */
internal fun openingPart(now: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(((now - from) / (to - from)).coerceIn(0f, 1f))

/** The page below the header, in the same curve as the header's edge, [from] down. It rises into its place. */
private fun DrawScope.pageBelow(from: Float, page: Color) {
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
    }, page)
}

/** The logo turns out of the swirl, the name fades in beside it, and both glide to where the PIN page has them. */
private fun DrawScope.mark(now: Float, middle: Offset, unit: Float, statusBar: Float, name: TextLayoutResult, pieces: List<Path>) {
    val born = part(now, 0.9f, 1.55f)
    if (born <= 0f) return
    val out = 1f - (1f - born) * (1f - born) * (1f - born)
    val logo = PesaDesignTokens.compactWordmarkLogoSize.toPx()
    val gap = 6.dp.toPx()
    val named = openingPart(now, 1.35f, 1.75f)
    val glide = openingPart(now, SWEEP, 2.8f)
    val big = 2.3f * unit / this.density
    val scale = lerp(big, 1f, glide)
    val left = lerp(middle.x - lerp(logo, logo + gap + name.size.width, named) * big / 2f, PesaDesignTokens.screenHorizontalPadding.toPx(), glide)
    val centre = lerp(middle.y, statusBar + 12.dp.toPx() + logo / 2f, glide)
    val grown = lerp(0.15f, 1f, out)
    withTransform({ translate(left, centre - logo * scale / 2f); scale(scale, scale, Offset.Zero) }) {
        withTransform({
            rotate(lerp(-200f, 0f, out), Offset(logo / 2f, logo / 2f))
            scale(grown, grown, Offset(logo / 2f, logo / 2f))
            scale(logo / LOGO_BOARD, logo / LOGO_BOARD, Offset.Zero)
        }) {
            pieces.forEachIndexed { index, piece -> drawPath(piece, PesaDesignTokens.openingLogo[index], alpha = part(now, 0.9f, 1.15f)) }
        }
        if (named > 0f) translate(logo + gap + (1f - named) * 14.dp.toPx(), (logo - name.size.height) / 2f) { drawText(name, alpha = named) }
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
