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
    val emeraldAccountHero = androidx.compose.ui.graphics.Color(0xFF142E38)
    val emeraldHeroDark = androidx.compose.ui.graphics.Color(0xFF08775B)
    /** Wave colours, chosen by the owner on 22 December 2026. The navy header is the same in every palette. */
    val waveHeader = androidx.compose.ui.graphics.Color(0xFF15105C)
    val waveHeaderDark = androidx.compose.ui.graphics.Color(0xFF0E0A45)
    val waveOnHeader = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
    val waveOnHeaderMuted = androidx.compose.ui.graphics.Color(0xFFDAD8FF)
    val waveTrack = androidx.compose.ui.graphics.Color(0xFF2B2580)
    val waveHeaderBar = androidx.compose.ui.graphics.Color(0xFF6A60E0)
    /** The manager's thought bubble on the navy header, and the line across it. */
    val thought = androidx.compose.ui.graphics.Color(0xFF4B3FC4)
    val thoughtLine = androidx.compose.ui.graphics.Color(0xFF8C82EA)
    val waveHeaderBarNow = androidx.compose.ui.graphics.Color(0xFF8FD0FF)
    val waveBar = androidx.compose.ui.graphics.Color(0xFFC9C5FA)
    val waveBarDark = androidx.compose.ui.graphics.Color(0xFF3E3A78)
    /** Each ribbon runs from the first colour to the second, left to right. */
    /** The opening starts on this blue; res/values/themes.xml repeats it for the moment before the app draws. */
    val waveOpening = androidx.compose.ui.graphics.Color(0xFF4B3FE4)
    internal val openingLogo = listOf(waveOnHeader, waveHeaderBarNow, androidx.compose.ui.graphics.Color(0xFFF2A6F5))
    internal val waveRibbons = listOf(
        androidx.compose.ui.graphics.Color(0xFF2A22A8) to androidx.compose.ui.graphics.Color(0xFF4F6BFF),
        androidx.compose.ui.graphics.Color(0xFF3D55F0) to androidx.compose.ui.graphics.Color(0xFF62C6FF),
        androidx.compose.ui.graphics.Color(0xFF7A5CF5) to androidx.compose.ui.graphics.Color(0xFFF0A2F2)
    )
    /** The road on Plan. */
    val waveRoad = androidx.compose.ui.graphics.Color(0xFF2F2A86)
    val waveTree = androidx.compose.ui.graphics.Color(0xFF3B34A0)
    val waveTrunk = androidx.compose.ui.graphics.Color(0xFF4A43A8)
    val waveSun = androidx.compose.ui.graphics.Color(0xFFFFC22E)
    val waveCoinEdge = androidx.compose.ui.graphics.Color(0xFFC98A00)
    /** The jars on Home, and the fifth part of the month's bar. */
    val homeWater = androidx.compose.ui.graphics.Color(0xFF3E9BE8)
    val homeSplash = androidx.compose.ui.graphics.Color(0xFF7CC8FF)
    val homeFifthPart = androidx.compose.ui.graphics.Color(0xFF1FA37A)
    val homeRibbonHeight = 250.dp
    /** The street, wallet and scale on Accounts. */
    val streetKerb = androidx.compose.ui.graphics.Color(0xFF4A43A8)
    val streetGround = androidx.compose.ui.graphics.Color(0xFF211B78)
    val shambaSoil = androidx.compose.ui.graphics.Color(0xFF5A3520)
    val shambaFurrow = androidx.compose.ui.graphics.Color(0xFF7A4A2B)
    val walletFront = androidx.compose.ui.graphics.Color(0xFF0A5E42)
    val walletClasp = androidx.compose.ui.graphics.Color(0xFF0E7A56)
    val walletStitch = androidx.compose.ui.graphics.Color(0xFF5BD6A4)
    val walletMuted = androidx.compose.ui.graphics.Color(0xFFD5F5E8)
    internal val walletCards = listOf(androidx.compose.ui.graphics.Color(0xFF12805B), androidx.compose.ui.graphics.Color(0xFF1A7DA3),
        androidx.compose.ui.graphics.Color(0xFFB345B5), androidx.compose.ui.graphics.Color(0xFF6A5AF0))
    val putAwayBox = androidx.compose.ui.graphics.Color(0xFF6C6A8C)
    /** One page of a story: its colour, its ground, the line where they meet, and the ink. The same in light and dark. */
    internal data class StoryColors(val sky: androidx.compose.ui.graphics.Color, val ground: androidx.compose.ui.graphics.Color,
        val edge: androidx.compose.ui.graphics.Color, val ink: androidx.compose.ui.graphics.Color)
    private val storyInk = androidx.compose.ui.graphics.Color(0xFF15133A)
    internal val storyCover = StoryColors(waveHeader, waveHeader, waveHeader, waveOnHeader)
    internal val storyIn = StoryColors(androidx.compose.ui.graphics.Color(0xFF39C28C), androidx.compose.ui.graphics.Color(0xFF2BA877), androidx.compose.ui.graphics.Color(0xFF1D8C61), storyInk)
    internal val storyOut = StoryColors(androidx.compose.ui.graphics.Color(0xFFF0A2F2), androidx.compose.ui.graphics.Color(0xFFE58AE8), androidx.compose.ui.graphics.Color(0xFFC765CB), storyInk)
    internal val storyBiggest = StoryColors(waveSun, androidx.compose.ui.graphics.Color(0xFFEDAE12), waveCoinEdge, storyInk)
    internal val storyChapati = StoryColors(androidx.compose.ui.graphics.Color(0xFFBFE3FF), androidx.compose.ui.graphics.Color(0xFFBFE3FF), androidx.compose.ui.graphics.Color(0xFFBFE3FF), storyInk)
    internal val storyBusy = StoryColors(waveOpening, waveOpening, androidx.compose.ui.graphics.Color(0xFFA59DF1), waveOnHeader)
    internal val storyFees = StoryColors(waveHeader, waveHeaderDark, waveHeaderDark, waveOnHeader)
    internal val storySlip = StoryColors(androidx.compose.ui.graphics.Color(0xFF62C6FF), androidx.compose.ui.graphics.Color(0xFF62C6FF), androidx.compose.ui.graphics.Color(0xFF62C6FF), storyInk)
    /** Under the words the card stays dark enough for white. */
    internal val storyCard = listOf(waveOpening, waveOpening, androidx.compose.ui.graphics.Color(0xFF7A5CF5), androidx.compose.ui.graphics.Color(0xFFF0A2F2))
    val storyBuilding = androidx.compose.ui.graphics.Color(0xFF8E82FF)
    val storyWindow = androidx.compose.ui.graphics.Color(0xFF8A5535)
    // The month receipt is white paper in both themes, like the one from a shop.
    val receiptPaper = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
    val receiptInk = androidx.compose.ui.graphics.Color(0xFF15133A)
    val receiptMuted = androidx.compose.ui.graphics.Color(0xFF5F5D7E)
    val receiptStamp = androidx.compose.ui.graphics.Color(0xFFB3261E)
    val receiptAccent = androidx.compose.ui.graphics.Color(0xFF4B3FE4)
    val receiptLine = androidx.compose.ui.graphics.Color(0xFFC9C5DA)
    /** The shelf of exercise books, the coins and the street of months on Statements. */
    internal val bookCovers = listOf(androidx.compose.ui.graphics.Color(0xFF19B27D), androidx.compose.ui.graphics.Color(0xFFE5484D),
        androidx.compose.ui.graphics.Color(0xFF62C6FF), androidx.compose.ui.graphics.Color(0xFFFFC22E),
        androidx.compose.ui.graphics.Color(0xFFD86BDA), androidx.compose.ui.graphics.Color(0xFFE8743B))
    val bookIn = androidx.compose.ui.graphics.Color(0xFF0B7A55)
    val bookOut = androidx.compose.ui.graphics.Color(0xFFB93338)
    val towerDeep = androidx.compose.ui.graphics.Color(0xFF6A5AF0)
    val towerLight = androidx.compose.ui.graphics.Color(0xFF8E82FF)
    /** A month still running, and a month that cost more than the one before. */
    val monthRunning = androidx.compose.ui.graphics.Color(0xFF4A8FD6)
    val spentMore = androidx.compose.ui.graphics.Color(0xFFB4470E)
    val spentMoreDark = androidx.compose.ui.graphics.Color(0xFFFFB27A)
    val towerWindow = androidx.compose.ui.graphics.Color(0xFFFFD98A)
    val chapatiDough = androidx.compose.ui.graphics.Color(0xFFF2CB8C)
    val chapatiEdge = androidx.compose.ui.graphics.Color(0xFFE9B872)
    val chapatiSpot = androidx.compose.ui.graphics.Color(0xFFB9722F)
    /** Parts of one bar, after the main colour. */
    internal val waveParts = listOf(androidx.compose.ui.graphics.Color(0xFF2F9BE8),
        androidx.compose.ui.graphics.Color(0xFFD86BDA), androidx.compose.ui.graphics.Color(0xFFF2A33A))
    internal val wavePartsDark = listOf(androidx.compose.ui.graphics.Color(0xFF62C6FF),
        androidx.compose.ui.graphics.Color(0xFFF0A2F2), androidx.compose.ui.graphics.Color(0xFFFFC46B))
    val barRadius = 7.dp
    val homeActionSize = 52.dp
    /** First-run pages: the navy band above a step, the ribbons on the intro, and the curve under both. */
    val waveBandHeight = 96.dp
    val profilePhoto = 112.dp
    val waveCurveHeight = 44.dp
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
    val wordmarkGap = 10.dp
    val cardOutlineWidth = 1.dp
    const val faintDividerAlpha = 0.30f
    val lightCardElevation = 1.dp
    val sectionActionIconSize = 19.dp
    val statusPillHorizontalPadding = 10.dp
    val statusPillVerticalPadding = 5.dp
}
