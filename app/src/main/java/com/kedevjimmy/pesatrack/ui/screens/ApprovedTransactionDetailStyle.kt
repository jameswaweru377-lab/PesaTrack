package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import java.util.Locale

internal data class ApprovedDetailColors(
    val canvas: Color, val sage: Color, val gold: Color, val paper: Color,
    val ink: Color, val muted: Color, val action: Color, val onAction: Color,
    val iconBackground: Color, val icon: Color, val statusBackground: Color, val status: Color
)

/** The owner-approved generated mockup, scoped to transaction details only. */
@Composable
internal fun approvedDetailColors(): ApprovedDetailColors =
    if (homeColors().canvas == PremiumVisualTokens.darkCanvas) ApprovedDetailColors(
        Color(0xFF171E19), Color(0xFF263B31), Color(0xFF3D3927), Color(0xFF222923),
        Color(0xFFF2F3EB), Color(0xFFC5CEC3), Color(0xFFD1E8C5), Color(0xFF192719),
        Color(0xFF344636), Color(0xFFD1E8C5), Color(0xFF30442C), Color(0xFFC7E6B6)
    ) else ApprovedDetailColors(
        Color(0xFFF8F5EE), Color(0xFFD4E8C8), Color(0xFFFFEBB0), Color(0xFFFFFFFF),
        Color(0xFF202121), Color(0xFF62615D), Color(0xFF192B20), Color.White,
        Color(0xFFF0F3E3), Color(0xFF183D29), Color(0xFFE7F1D6), Color(0xFF195B27)
    )

internal fun isGroceryHeroCategory(id: String, label: String): Boolean {
    val names = listOf(id, label).map { it.trim().lowercase(Locale.ROOT) }
    return names.any { it == "groceries" || it == "grocery" || it == "fruit" ||
        it == "fruits" || it == "vegetables" || it == "fruits and vegetables" }
}


internal fun Modifier.approvedDetailBackground(p: ApprovedDetailColors): Modifier = drawBehind {
    drawRect(p.canvas)
    val radius = 340.dp.toPx()
    drawRect(Brush.radialGradient(listOf(p.sage, p.sage.copy(alpha = 0f)),
        center = Offset(0f, 0f), radius = radius))
    drawRect(Brush.radialGradient(listOf(p.gold, p.gold.copy(alpha = 0f)),
        center = Offset(size.width, 0f), radius = radius))
}
