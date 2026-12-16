package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// MORGAN EDITORIAL PALETTE
// Primary Dark: Espresso & Terracotta
// Primary Light: Rice Paper & Cinnabar
// Zero pure #000000, zero electric blue/purple/indigo gradients.
// =========================================================================

// --- Espresso & Terracotta (Warm Editorial Dark Default) ---
val EspressoCanvas = Color(0xFF0C111B)
val EspressoSurface = Color(0xFF171F2D)
val EspressoSurfaceElevated = Color(0xFF252F40)
val EspressoSurfaceSubtle = Color(0xFF121A27)
val EspressoSurfaceHighest = Color(0xFF343D52)
val EspressoPrimary = Color(0xFFFF886B)
val EspressoPrimaryContainer = Color(0xFF52251F)
val EspressoOnPrimary = Color(0xFF300E08)
val EspressoSecondary = Color(0xFF91BBFF)
val EspressoSecondaryContainer = Color(0xFF183662)
val EspressoAccentGold = Color(0xFFFFD16A)
val EspressoDanger = Color(0xFFFF9D91)
val EspressoDangerContainer = Color(0xFF451F25)
val EspressoFocus = Color(0xFFFFCE97)
val EspressoTextPrimary = Color(0xFFFFF6EC)
val EspressoTextSecondary = Color(0xFFC9BEB9)
val EspressoHairline = Color(0x1AF5F0E6)         // 10% warm cream hairline

// --- Rice Paper & Cinnabar (Editorial Daylight Mode) ---
val OatCanvas = Color(0xFFF8F1E1)
val OatSurface = Color(0xFFFFFEF9)
val OatSurfaceElevated = Color(0xFFF1E6D3)
val OatSurfaceSubtle = Color(0xFFF4EBD9)
val OatSurfaceHighest = Color(0xFFE5D9BF)
val OatPrimary = Color(0xFFA32D1B)
val OatPrimaryContainer = Color(0xFFFFDACD)
val OatOnPrimary = Color(0xFFFFFFF9)
val OatSecondary = Color(0xFF214E91)
val OatSecondaryContainer = Color(0xFFDCE7FC)
val OatAccentGold = Color(0xFF83520D)
val OatDanger = Color(0xFFA43632)
val OatDangerContainer = Color(0xFFFFE3DF)
val OatFocus = Color(0xFF305999)
val OatTextPrimary = Color(0xFF211E1C)
val OatTextSecondary = Color(0xFF625952)
val OatHairline = Color(0x14191C1A)              // 8% soft ink hairline

// --- Golden Valley (indigo, cobalt and saffron) ---
val CarnivalCanvas = Color(0xFF0A101B)
val CarnivalSurface = Color(0xFF131D2D)
val CarnivalSurfaceElevated = Color(0xFF233553)
val CarnivalSurfaceSubtle = Color(0xFF101926)
val CarnivalSurfaceHighest = Color(0xFF29446D)
val CarnivalPrimary = Color(0xFFFFD070)
val CarnivalPrimaryContainer = Color(0xFF543817)
val CarnivalOnPrimary = Color(0xFF2D1A04)
val CarnivalSecondary = Color(0xFF9ABFFF)
val CarnivalSecondaryContainer = Color(0xFF173668)
val CarnivalAccentGold = Color(0xFFF6CE85)
val CarnivalDanger = Color(0xFFFF96A3)
val CarnivalDangerContainer = Color(0xFF481D2A)
val CarnivalFocus = Color(0xFFA9E5FF)
val CarnivalTextPrimary = Color(0xFFF3F8FD)
val CarnivalTextSecondary = Color(0xFFABC4D7)
val CarnivalHairline = Color(0x26FFFFFF)         // Crisp subtle hairline
val CarnivalFeedBackdrop = Color(0xFF091326)
val CarnivalOutgoingBubble = Color(0xFFFFD070)
val CarnivalOnOutgoingBubble = Color(0xFF281806)
val CarnivalOutgoingTimestamp = Color(0xFF583514)
val CarnivalOutgoingReadTick = Color(0xFF442500)
val CarnivalIncomingBubble = Color(0xFF1D304F)
val CarnivalOnIncomingBubble = Color(0xFFF5FAFF)
val CarnivalIncomingTimestamp = Color(0xFFB3CCDC)
val CarnivalQuotedBubbleBg = Color(0xC217283D)   // Translucent deep navy quoted preview pill
val CarnivalComposerFill = Color(0xFF0F1828)

// --- Warm Editorial Earth Avatar Swatches (No neon blue/purple) ---
val EarthAvatarTerracotta = Color(0xFFC86443)
val EarthAvatarSage = Color(0xFF5D876A)
val EarthAvatarOchre = Color(0xFFC48F3B)
val EarthAvatarClay = Color(0xFFA66B56)
val EarthAvatarMoss = Color(0xFF3E6B59)
val EarthAvatarPlum = Color(0xFF8C5A68)
val EarthAvatarSienna = Color(0xFFB55D3D)
val EarthAvatarSlate = Color(0xFF63706B)

// =========================================================================
// COMPATIBILITY ALIASES (Mapped cleanly to Espresso & Oat editorial tokens)
// =========================================================================
val NoirCanvas = EspressoCanvas
val NoirSurface = EspressoSurfaceSubtle
val NoirCard = EspressoSurface
val NoirCardElevated = EspressoSurfaceElevated
val NoirCardHighest = EspressoSurfaceHighest
val NoirReceivedBubble = Color(0xFF24201C)
val NoirOffWhiteText = EspressoTextPrimary
val NoirMutedText = EspressoTextSecondary
val NoirOutline = Color(0xFF3A342E)
val NoirOutlineVariant = EspressoHairline
val NoirHairline = EspressoHairline
val NoirSentWhite = EspressoOnPrimary
val NoirSentInk = EspressoCanvas
val NoirFrostedGlass = Color(0x24F5F0E6)

val ObsidianBarBg = EspressoSurfaceSubtle
val ObsidianIndigoStart = EspressoPrimary
val ObsidianIndigoEnd = EspressoPrimary
val ObsidianDatePillBg = EspressoSurfaceElevated
val ObsidianDatePillText = EspressoTextSecondary
val ObsidianLudoCardBg = EspressoSurface
val ObsidianDockBg = EspressoSurface
val ObsidianDockActiveText = EspressoPrimary
val ObsidianDockInactiveText = EspressoTextSecondary
val ObsidianGhostButtonBg = EspressoSurfaceElevated
val ObsidianChipActiveBg = EspressoPrimary
val ObsidianChipActiveText = EspressoOnPrimary
val ObsidianChipInactiveBg = EspressoSurfaceElevated
val ObsidianChipInactiveText = EspressoTextSecondary
val ObsidianSeenTickTint = EspressoAccentGold
val ObsidianMutedTickTint = EspressoTextSecondary

// Warm signature accents (Terracotta / Clay / Champagne — zero electric blue/purple)
val NoirGradientPurple = EspressoPrimary
val NoirGradientMagenta = Color(0xFFC9604B)
val NoirGradientAmber = EspressoAccentGold

// Warm Atmospheric Chat Wallpaper Tones
val NoirCrimsonTop = Color(0xFF2E1A14)
val NoirCrimsonMid = Color(0xFF1F1613)
val NoirCrimsonGlow = Color(0xFFE06D44)
val NoirMidnightTop = Color(0xFF1B231E)
val NoirMidnightMid = Color(0xFF151916)
val NoirVioletTop = Color(0xFF281F1B)
val NoirVioletMid = Color(0xFF1A1613)

// Oat Paper Light Aliases
val CandyCanvas = OatCanvas
val CandySurface = OatSurface
val CandySurfaceLow = OatSurfaceSubtle
val CandySurfaceHigh = OatSurfaceElevated
val CandySurfaceHighest = OatSurfaceHighest
val CandyInk = OatTextPrimary
val CandyMutedInk = OatTextSecondary
val CandyOutline = Color(0xFFD6CFC2)
val CandyOutlineVariant = OatHairline
val CandyHairline = OatHairline

val CandyOrange = EspressoPrimary
val CandyOrangeContainer = Color(0xFFFCE7DE)
val CandyOnOrangeContainer = Color(0xFF5A2512)
val CandyAcidLime = OatPrimaryContainer
val CandyAcidLimeInk = OatPrimary

// Warm Editorial Pastel Tints
val PastelMint = Color(0xFFDCEBE3)
val PastelPink = Color(0xFFF4E2DD)
val PastelYellow = Color(0xFFF7ECCE)
val PastelSky = Color(0xFFE5EAE6)
val PastelLavender = Color(0xFFEDE4DC)
val PastelPeach = Color(0xFFF6E4D8)

val CandyPastelFolders = listOf(
    PastelMint,
    PastelPeach,
    PastelYellow,
    PastelSky,
    PastelLavender,
    PastelPink
)

// Semantic Status Tokens
val OnlinePresenceGreen = EspressoSecondary      // Muted Sage #7FA88B
val AdminGoldAccent = EspressoAccentGold         // Warm Champagne #E2B866

// Warm Deep Espresso (Never raw #000000)
val OledPureBlackBackground = EspressoCanvas
val OledSurface = EspressoSurfaceSubtle
val OledSurfaceContainer = EspressoSurface
val OledSurfaceHigh = EspressoSurfaceElevated

// Optional Curated Accents (harmonized to warm editorial range)
val EmeraldPrimaryLight = OatPrimary
val EmeraldContainerLight = OatPrimaryContainer
val EmeraldOnContainerLight = Color(0xFF0E2B20)
val EmeraldPrimaryDark = EspressoSecondary
val EmeraldOnPrimaryDark = Color(0xFF102216)
val EmeraldContainerDark = EspressoSecondaryContainer
val EmeraldOnContainerDark = Color(0xFFD4E8DA)

val OceanPrimaryLight = Color(0xFF2D5E5C)
val OceanContainerLight = Color(0xFFDCEBE9)
val OceanOnContainerLight = Color(0xFF12302F)
val OceanPrimaryDark = Color(0xFF82B0AC)
val OceanOnPrimaryDark = Color(0xFF102423)
val OceanContainerDark = Color(0xFF1E3231)
val OceanOnContainerDark = Color(0xFFD6EAE8)

val RosePrimaryLight = Color(0xFF9C4B47)
val RoseContainerLight = Color(0xFFF7E2DF)
val RoseOnContainerLight = Color(0xFF421917)
val RosePrimaryDark = Color(0xFFD9847C)
val RoseOnPrimaryDark = Color(0xFF331412)
val RoseContainerDark = Color(0xFF3D2220)
val RoseOnContainerDark = Color(0xFFF9DFDC)

val VioletPrimaryLight = Color(0xFF7B574A)
val VioletContainerLight = Color(0xFFF0E4DE)
val VioletOnContainerLight = Color(0xFF34211A)
val VioletPrimaryDark = Color(0xFFD4A383)
val VioletOnPrimaryDark = Color(0xFF2B1B13)
val VioletContainerDark = Color(0xFF38271F)
val VioletOnContainerDark = Color(0xFFF5E5DB)

// Semantic Error Colors
val ErrorLight = OatDanger
val OnErrorLight = OatOnPrimary
val ErrorContainerLight = OatDangerContainer
val OnErrorContainerLight = Color(0xFF561812)

val ErrorDark = EspressoDanger
val OnErrorDark = EspressoOnPrimary
val ErrorContainerDark = EspressoDangerContainer
val OnErrorContainerDark = Color(0xFFFAD8D8)
