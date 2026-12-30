package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// MORGAN EDITORIAL PALETTE
// Primary Dark: Espresso & Terracotta
// Primary Light: Rice Paper & Cinnabar
// Zero pure #000000, zero electric blue/purple/indigo gradients.
// =========================================================================

// --- Ran (Obsidian Ink, Burnished Vermilion & Imperial Brass) ---
val EspressoCanvas = Color(0xFF0E0B0A)
val EspressoSurface = Color(0xFF191412)
val EspressoSurfaceElevated = Color(0xFF251E1B)
val EspressoSurfaceSubtle = Color(0xFF130F0D)
val EspressoSurfaceHighest = Color(0xFF332924)
val EspressoPrimary = Color(0xFFF2734E)
val EspressoPrimaryContainer = Color(0xFF472017)
val EspressoOnPrimary = Color(0xFF240903)
val EspressoSecondary = Color(0xFF7FC4AC)
val EspressoSecondaryContainer = Color(0xFF17362D)
val EspressoAccentGold = Color(0xFFEBC16E)
val EspressoDanger = Color(0xFFFF8F8A)
val EspressoDangerContainer = Color(0xFF461A1D)
val EspressoFocus = Color(0xFFFFD096)
val EspressoTextPrimary = Color(0xFFFBF3E8)
val EspressoTextSecondary = Color(0xFFC4B6A8)
val EspressoHairline = Color(0xFF332924)         // Crisp warm espresso hairline

// --- Rice Paper & Cinnabar (Warm Washi Daylight Mode) ---
val OatCanvas = Color(0xFFF6EFE2)
val OatSurface = Color(0xFFFDFBF6)
val OatSurfaceElevated = Color(0xFFEDE3D1)
val OatSurfaceSubtle = Color(0xFFF1E8D8)
val OatSurfaceHighest = Color(0xFFE2D5BC)
val OatPrimary = Color(0xFF9E2A22)
val OatPrimaryContainer = Color(0xFFF9D8D1)
val OatOnPrimary = Color(0xFFFFFCF7)
val OatSecondary = Color(0xFF244B7A)
val OatSecondaryContainer = Color(0xFFDCE7F7)
val OatAccentGold = Color(0xFF8F6224)
val OatDanger = Color(0xFFA82C28)
val OatDangerContainer = Color(0xFFFFDDD9)
val OatFocus = Color(0xFF28558F)
val OatTextPrimary = Color(0xFF1E1B18)
val OatTextSecondary = Color(0xFF5A5147)
val OatHairline = Color(0xFFD5C8B3)              // Crisp warm washi hairline

// --- Golden Valley (Deep Indigo, Lantern Gold & Sapphire Blue) ---
val CarnivalCanvas = Color(0xFF080E18)
val CarnivalSurface = Color(0xFF111B2B)
val CarnivalSurfaceElevated = Color(0xFF1E304B)
val CarnivalSurfaceSubtle = Color(0xFF0D1624)
val CarnivalSurfaceHighest = Color(0xFF284166)
val CarnivalPrimary = Color(0xFFF7C968)
val CarnivalPrimaryContainer = Color(0xFF4A3112)
val CarnivalOnPrimary = Color(0xFF261603)
val CarnivalSecondary = Color(0xFF7CB8FF)
val CarnivalSecondaryContainer = Color(0xFF13335D)
val CarnivalAccentGold = Color(0xFFF8D68D)
val CarnivalDanger = Color(0xFFFF8E9E)
val CarnivalDangerContainer = Color(0xFF481B27)
val CarnivalFocus = Color(0xFF8EDCFF)
val CarnivalTextPrimary = Color(0xFFF4F8FD)
val CarnivalTextSecondary = Color(0xFFA5BFCF)
val CarnivalHairline = Color(0xFF263B59)         // Crisp moonlit slate hairline
val CarnivalFeedBackdrop = Color(0xFF071122)
val CarnivalOutgoingBubble = Color(0xFFF7C968)
val CarnivalOnOutgoingBubble = Color(0xFF241504)
val CarnivalOutgoingTimestamp = Color(0xFF5A3714)
val CarnivalOutgoingReadTick = Color(0xFF0047B3) // Vivid cobalt blue tick (high contrast on gold)
val CarnivalIncomingBubble = Color(0xFF192B47)
val CarnivalOnIncomingBubble = Color(0xFFF4F8FD)
val CarnivalIncomingTimestamp = Color(0xFFA8C1D6)
val CarnivalQuotedBubbleBg = Color(0xC8122238)   // Translucent deep navy quoted preview pill
val CarnivalComposerFill = Color(0xFF0C1524)

// --- Warm Editorial Earth Avatar Swatches ---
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
