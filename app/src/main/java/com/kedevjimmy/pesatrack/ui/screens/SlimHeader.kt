package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import com.kedevjimmy.pesatrack.ui.theme.waveRibbons
import kotlinx.coroutines.launch

/** What Home tells the bar above it, which belongs to the app frame. Without a [figure] the greeting stays. */
@Stable
internal class SlimHome {
    var figure by mutableStateOf<String?>(null)
    var face by mutableStateOf(ManagerFace.HAPPY)
    var progress by mutableStateOf<() -> Float>({ 0f })
    var toTop by mutableStateOf({})
}

internal val LocalSlimHome = staticCompositionLocalOf<SlimHome?> { null }

/** 0 while the big amount in item [key] is on screen, 1 once its foot, [figureFoot] down the item, is under the bar. */
internal fun slimProgress(state: LazyListState, key: Any, figureFoot: Float, span: Float): Float {
    val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
        ?: return if (state.firstVisibleItemIndex > 0) 1f else 0f
    return slimShare(item.offset + figureFoot, span)
}

internal fun slimShare(stillShowing: Float, span: Float): Float = (1f - stillShowing / span).coerceIn(0f, 1f)

/** Reads the scroll only while drawing, so the page is not composed again for every pixel. */
@Composable
internal fun rememberSlimProgress(state: LazyListState, key: Any, above: Int, text: Int): () -> Float {
    val density = LocalDensity.current
    return remember(state, key, density) {
        val foot = with(density) { above.dp.toPx() + text.sp.toPx() }
        val span = with(density) { 40.dp.toPx() };
        { slimProgress(state, key, foot, span) }
    }
}

/** The figure a bar shows once the big one has scrolled away. Without a [figure] the title stays. */
@Stable
internal class SlimFigure(val progress: () -> Float, val label: String, val figure: String?, val onTop: () -> Unit)

/** For Plan and Accounts, whose big amount sits under one line of words at the top of item [key]. */
@Composable
internal fun rememberSlimFigure(state: LazyListState, key: Any, label: String, figure: String?): SlimFigure {
    val scope = rememberCoroutineScope()
    val progress = rememberSlimProgress(state, key, above = 44, text = 40)
    return SlimFigure(progress, label, figure) { scope.launch { state.animateScrollToItem(0) } }
}

/** The title, until [figure] scrolls away under the bar. Then the figure takes its place, and a tap goes back to the top. */
@Composable
internal fun RowScope.SlimTitle(
    progress: () -> Float, label: String, figure: String?, onTop: () -> Unit,
    face: ManagerFace? = null, title: @Composable () -> Unit
) {
    val past by remember(progress) { derivedStateOf { progress() > 0.5f } }
    val slim = past && figure != null
    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.graphicsLayer { alpha = if (figure == null) 1f else (1f - 2f * progress()).coerceIn(0f, 1f) }
            .then(if (slim) Modifier.clearAndSetSemantics {} else Modifier)) { title() }
        if (slim) Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.slim_to_top), onClick = onTop)
            .semantics { contentDescription = "$label, $figure" }
            .graphicsLayer {
                val shown = (2f * progress() - 1f).coerceIn(0f, 1f)
                alpha = shown
                translationY = (1f - shown) * 14.dp.toPx()
                scaleX = 1.3f - 0.3f * shown
                scaleY = scaleX
                transformOrigin = TransformOrigin(0f, 0.5f)
            }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            // Large text needs the width and the height for the figure.
            val large = planLargeText()
            if (face != null && !large) ManagerHead(face)
            Column(Modifier.weight(1f)) {
                if (!large) Text(label, color = PesaDesignTokens.waveOnHeaderMuted, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                Text(figure.orEmpty(), color = PesaDesignTokens.waveOnHeader, maxLines = 1, fontWeight = FontWeight.ExtraBold,
                    autoSize = TextAutoSize.StepBased(12.sp, 22.sp), style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
internal fun ManagerHead(face: ManagerFace, scale: Float = 1f) =
    Box(Modifier.size(40.dp * scale).clip(CircleShape).background(PesaDesignTokens.waveTrack)) {
        Manager(face, Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset((-38).dp * scale, (-6).dp * scale), 95.dp * scale)
    }

/** The bar's ribbons and shadow, which arrive with the figure. */
@Composable
internal fun Modifier.slimBar(progress: () -> Float): Modifier {
    val strength = if (isWaveDark()) 0.62f else 0.85f
    val large = planLargeText()
    return graphicsLayer { shadowElevation = 6.dp.toPx() * progress() }
        .drawBehind { if (!large) progress().let { if (it > 0f) waveRibbons(strength * it, 0.6f) } }
}

/** Keeps a button clear of the ribbons behind it. */
internal fun Modifier.slimButton(progress: () -> Float): Modifier =
    drawBehind { drawCircle(PesaDesignTokens.waveHeader, size.minDimension * 0.46f, alpha = 0.65f * progress()) }
