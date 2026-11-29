package com.kedevjimmy.pesatrack.ui.theme

import androidx.compose.ui.graphics.Color

/* Legacy names are retained for compatibility, but now share the approved
 * warm premium identity. Semantic error/attention colours remain distinct. */

// Brand
val AuroraIndigo get() = PremiumVisualTokens.coffee
val AuroraIndigoDeep get() = PremiumVisualTokens.forestDeep
val AuroraIndigoDark = PremiumVisualTokens.ink
val AuroraViolet get() = PremiumVisualTokens.coffee
val AuroraAqua = PremiumVisualTokens.leafReadable
val AuroraAquaBright get() = PremiumVisualTokens.leaf

// Light surfaces
val Porcelain get() = PremiumVisualTokens.cream
val SurfaceLight = PremiumVisualTokens.card
val SurfaceSoft get() = PremiumVisualTokens.sand
val SurfaceRaised = PremiumVisualTokens.card
val OutlineLight get() = PremiumVisualTokens.sandBorder
val Ink = PremiumVisualTokens.ink
val Navy = PremiumVisualTokens.ink
val Slate = PremiumVisualTokens.muted

// Dark surfaces
val Midnight = PremiumVisualTokens.darkCanvas
val MidnightSurface = PremiumVisualTokens.darkCard
val MidnightSurfaceHigh = PremiumVisualTokens.darkSurface
val MidnightSurfaceRaised = PremiumVisualTokens.darkSurface
val MidnightOutline = PremiumVisualTokens.darkBorder
val MidnightText = PremiumVisualTokens.darkText
val MidnightMuted = PremiumVisualTokens.darkMuted
val MidnightPrimary = PremiumVisualTokens.darkCoffee

// Semantic colors
val Amber = Color(0xFFF0B74A)
val AmberSoft = Color(0xFFFFF2CF)
val Rose = Color(0xFFEF5F78)
val RoseSoft = Color(0xFFFFE9EE)
val Sky = Color(0xFF3D8DFF)
val SkySoft = Color(0xFFEAF2FF)
val Violet get() = AuroraViolet
val VioletSoft get() = PremiumVisualTokens.sand
val AquaSoft = Color(0xFFE7EFD9)

// Legacy aliases used throughout existing screens.
val Emerald get() = AuroraIndigo
val EmeraldDeep get() = AuroraIndigoDeep
val EmeraldDarker = AuroraIndigoDark
val Mint = AuroraAqua
val MintSoft = Color(0xFFE7EFD9)
val MintMist get() = PremiumVisualTokens.cream
val WarmIvory get() = Porcelain

val Night = Midnight
val NightSurface = MidnightSurface
val NightSurfaceHigh = MidnightSurfaceHigh
val NightOutline = MidnightOutline
val NightText = MidnightText
val NightMuted = MidnightMuted
val NightGreen = MidnightPrimary

val NightMintSurface = Color(0xFF2F3926)
val NightAmberSurface = Color(0xFF352B19)
val NightBlueSurface = Color(0xFF2C302C)
val NightVioletSurface = PremiumVisualTokens.darkSurface
val NightRoseSurface = Color(0xFF3A1D2A)

val NightMintText = Color(0xFFC0DCA0)
val NightAmberText = Color(0xFFF8CC72)
val NightBlueText = Color(0xFF7CC8FF)
val NightVioletText = PremiumVisualTokens.darkCoffee
val NightRoseText = Color(0xFFFF92A3)

val PremiumTeal get() = AuroraAquaBright
val PremiumCyan = Color(0xFF57C7FF)
val PremiumPurple = MidnightPrimary
val PremiumGold = Color(0xFFF4C768)
val PremiumExpense = Color(0xFFFF6B82)
