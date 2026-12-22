package com.kedevjimmy.pesatrack.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The selected light palette supplies the visual identity
 * for PesaTrack's light, dark and nested screens. Green is decorative unless
 * the darker readable green is explicitly selected for foreground content.
 */
internal data class ApprovedDetailColors(
    val canvas: Color, val sage: Color, val gold: Color, val paper: Color,
    val ink: Color, val muted: Color, val action: Color, val onAction: Color,
    val iconBackground: Color, val icon: Color, val statusBackground: Color, val status: Color
)

object PremiumVisualTokens {
    val sage get() = AppColorThemes.palette.highlight
    val gold get() = AppColorThemes.palette.glow
    val forestMid get() = AppColorThemes.palette.mid
    val forestDeep get() = AppColorThemes.palette.deep
    val coffee get() = AppColorThemes.palette.primary
    val cream get() = AppColorThemes.palette.canvas
    val card = Color(0xFFFFFFFF)
    val primaryAction get() = if (AppColorThemes.selected == AppColorTheme.EMERALD)
        PesaDesignTokens.emeraldHero else coffee
    val onAction get() = if (AppColorThemes.selected == AppColorTheme.EMERALD)
        PesaDesignTokens.emeraldHeroInk else card
    val sand get() = AppColorThemes.palette.soft
    val sandBorder get() = AppColorThemes.palette.border
    val leaf get() = AppColorThemes.palette.accent
    val leafReadable = Color(0xFF195B27)
    val ink = Color(0xFF202121)
    val muted = Color(0xFF62615D)

    // Semantic movement colors, shared across Home, Activity and Accounts.
    val moneyIn = leafReadable
    val moneyOut = Color(0xFFB4233D)
    val transfer = Color(0xFF285C90)

    val darkCanvas = Color(0xFF0C0F0E)
    val darkCard = Color(0xFF161B1A)
    val darkSurface = Color(0xFF222A28)
    val darkBorder = Color(0xFF2C3533)
    val darkText = Color(0xFFF2F5F3)
    val darkMuted = Color(0xFFA7B3AE)
    val darkCoffee = Color(0xFF34D399)

    // Contrast-safe movement colours on the v2 near-black canvas.
    val darkMoneyIn = Color(0xFF34D399)
    val darkMoneyOut = Color(0xFFFF9CA6)
    val darkTransfer = Color(0xFF9FCAFF)


    // Owner-approved transaction detail variant, with matching light and dark tokens.
    internal val transactionDetailDark = ApprovedDetailColors(
        Color(0xFF171E19), Color(0xFF263B31), Color(0xFF3D3927), Color(0xFF222923),
        Color(0xFFF2F3EB), Color(0xFFC5CEC3), Color(0xFFD1E8C5), Color(0xFF192719),
        Color(0xFF344636), Color(0xFFD1E8C5), Color(0xFF30442C), Color(0xFFC7E6B6)
    )
    internal val transactionDetailLight get() = ApprovedDetailColors(
        cream, sage, gold, card,
        ink, muted, coffee, Color.White,
        sand, forestDeep, Color(0xFFE7F1D6), leafReadable
    )
}

/** Shared measurements for the approved transaction detail variant. */
internal object ApprovedDetailDimensions {
    val actionHeight = 52.dp
    val illustrationWidth = 156.dp
    val illustrationHeight = 116.dp
    val fallbackTileSize = 108.dp
    val statusInset = 6.dp
    val statusIconSize = 17.dp
    val cardRadius = 22.dp
    val insightIconTileSize = 42.dp
    val cardInset = 14.dp
    val dividerInset = 44.dp
    val factVerticalInset = 5.dp
    val minimumRowHeight = 48.dp
    val cardElevation = 3.dp
    val factIconSize = 20.dp
    val titleInset = 52.dp
    val fallbackIconSize = 52.dp
    val insightDividerHeight = 44.dp
    val insightIconRadius = 14.dp
    val backgroundRadius = 340.dp
    val titleText = 17.sp
    val actionText = 15.sp
    val merchantText = 21.sp
    val amountText = 34.sp
    val bodyText = 13.sp
    val insightTitleText = 14.sp
    val insightLineHeight = 18.sp
}
