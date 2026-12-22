package com.kedevjimmy.pesatrack.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Shared visual tokens for the core PesaTrack component system.
 * Screens should prefer these values over introducing one-off radii/gaps.
 */
object PesaDesignTokens {
    val emeraldCanvas = androidx.compose.ui.graphics.Color(0xFFF7F9FC)
    val emeraldHero = androidx.compose.ui.graphics.Color(0xFF059669)
    val emeraldHeroInk = androidx.compose.ui.graphics.Color(0xFF06140E)
    val emeraldMint = androidx.compose.ui.graphics.Color(0xFFDDF3EA)
    val emeraldReadable = androidx.compose.ui.graphics.Color(0xFF006B52)
    val emeraldDarkMint = androidx.compose.ui.graphics.Color(0xFF173F35)
    val emeraldDarkReadable = androidx.compose.ui.graphics.Color(0xFFB4F5DA)
    val emeraldAccountHero = androidx.compose.ui.graphics.Color(0xFF142E38)
    val emeraldHeroDark = androidx.compose.ui.graphics.Color(0xFF08775B)
    val screenHorizontalPadding =
        16.dp
    val screenVerticalPadding =
        16.dp

    val sectionGap =
        12.dp
    val cardContentPadding =
        16.dp
    val compactGap =
        8.dp

    val cardRadius =
        20.dp
    val elevatedRadius =
        24.dp
    val innerRadius =
        16.dp
    val controlRadius =
        16.dp
    val iconRadius =
        13.dp

    val iconBubble =
        42.dp

    // An accessible hit area can be larger than its visible icon/pill.
    val minimumTouchTarget = 48.dp
    /** v2 hero card and its caption chip. */
    val heroRadius = 28.dp
    val chipRadius = 12.dp
    val lockKeypadKeySize = 56.dp
    val bottomBarHeight = 64.dp
    val selectedTabHeight = 48.dp

    // Shared component details. These preserve the approved dimensions
    // while keeping future reuse independent of one-off literals.
    val compactWordmarkLogoSize = 36.dp
    val regularWordmarkLogoSize = 44.dp
    val dailySplashLogoSize = 80.dp
    val dailySplashTraceSize = 112.dp
    val wordmarkGap = 10.dp
    val cardOutlineWidth = 1.dp
    const val faintDividerAlpha = 0.30f
    val lightCardElevation = 1.dp
    val sectionActionIconSize = 19.dp
    val statusPillHorizontalPadding = 10.dp
    val statusPillVerticalPadding = 5.dp
}
