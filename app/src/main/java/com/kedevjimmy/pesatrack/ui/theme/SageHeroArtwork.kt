package com.kedevjimmy.pesatrack.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** Reuse the transparent category still lifes, without shipping duplicate banner images. */
@Composable
internal fun BoxScope.SageHeroArtwork(@DrawableRes artwork: Int) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background == PremiumVisualTokens.darkCanvas
    val start = if (dark) colors.surface else PremiumVisualTokens.sand
    val end = if (dark) colors.surfaceVariant else if (AppColorThemes.selected == AppColorTheme.SAGE) start
        else PremiumVisualTokens.gold.copy(alpha = .40f)
    Box(Modifier.matchParentSize().background(colors.surface)
        .background(Brush.horizontalGradient(listOf(start, end))))
    Box(Modifier.matchParentSize()) {
        Image(
            painter = painterResource(artwork),
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(.42f)
                .fillMaxHeight().padding(8.dp),
            contentScale = ContentScale.Fit,
            alpha = if (dark) .18f else .72f
        )
    }
    // Keep the text readable even where long amounts extend into the decorative art.
    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
        0f to start, .58f to start.copy(alpha = .94f),
        1f to start.copy(alpha = .48f)
    )))
}
