package com.kedevjimmy.pesatrack.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** The default theme uses solid ivory. Other selected palettes retain their gradients. */
internal fun Modifier.sageAppBackground(canvas: Color): Modifier = drawBehind {
    drawRect(canvas)
    if (AppColorThemes.selected != AppColorTheme.SAGE && canvas == PremiumVisualTokens.cream) {
        val radius = ApprovedDetailDimensions.backgroundRadius.toPx()
        drawRect(Brush.radialGradient(
            listOf(PremiumVisualTokens.sage, PremiumVisualTokens.sage.copy(alpha = 0f)),
            center = Offset(0f, 0f), radius = radius))
        drawRect(Brush.radialGradient(
            listOf(PremiumVisualTokens.gold, PremiumVisualTokens.gold.copy(alpha = 0f)),
            center = Offset(size.width, 0f), radius = radius))
    }
}

/** Opaque sticky headers never reveal scrolling text beneath them. */
internal fun Modifier.sageHeaderBackground(canvas: Color): Modifier = drawBehind {
    drawRect(canvas)
    if (AppColorThemes.selected != AppColorTheme.SAGE &&
        (canvas == PremiumVisualTokens.cream || canvas == PremiumVisualTokens.card)) {
        drawRect(Brush.horizontalGradient(listOf(
            androidx.compose.ui.graphics.lerp(canvas, PremiumVisualTokens.sage, .65f),
            canvas,
            androidx.compose.ui.graphics.lerp(canvas, PremiumVisualTokens.gold, .45f)
        )))
    }
}
