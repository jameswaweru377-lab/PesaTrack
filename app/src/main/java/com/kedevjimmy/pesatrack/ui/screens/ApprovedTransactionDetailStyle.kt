package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.kedevjimmy.pesatrack.ui.theme.ApprovedDetailDimensions
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.ApprovedDetailColors
import java.util.Locale

/** The owner-approved palette is maintained centrally with the theme tokens. */
@Composable
internal fun approvedDetailColors(): ApprovedDetailColors =
    if (homeColors().canvas == PremiumVisualTokens.darkCanvas)
        PremiumVisualTokens.transactionDetailDark else PremiumVisualTokens.transactionDetailLight

internal fun isGroceryHeroCategory(id: String, label: String): Boolean {
    val names = listOf(id, label).map { it.trim().lowercase(Locale.ROOT) }
    return names.any { it == "groceries" || it == "grocery" || it == "fruit" ||
        it == "fruits" || it == "vegetables" || it == "fruits and vegetables" }
}


internal fun Modifier.approvedDetailBackground(p: ApprovedDetailColors): Modifier = drawBehind {
    drawRect(p.canvas)
    val radius = ApprovedDetailDimensions.backgroundRadius.toPx()
    drawRect(Brush.radialGradient(listOf(p.sage, p.sage.copy(alpha = 0f)),
        center = Offset(0f, 0f), radius = radius))
    drawRect(Brush.radialGradient(listOf(p.gold, p.gold.copy(alpha = 0f)),
        center = Offset(size.width, 0f), radius = radius))
}
