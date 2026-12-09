package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// --- Refined Noir Social (Default Dark Mode — Obsidian Editorial) ---
val NoirCanvas = Color(0xFF0A0A0E)
val NoirSurface = Color(0xFF0D0E12)
val NoirCard = Color(0xFF14151C)
val NoirCardElevated = Color(0xFF1A1B22)
val NoirCardHighest = Color(0xFF232430)
val NoirReceivedBubble = Color(0xFF1A1B22)
val NoirOffWhiteText = Color(0xFFF1F2F6)
val NoirMutedText = Color(0xFF8C8D9E)
val NoirOutline = Color(0xFF2B2C3B)
val NoirOutlineVariant = Color(0x14FFFFFF) // Color.White.copy(alpha = 0.08f) hairline
val NoirHairline = Color(0x14FFFFFF)
val NoirSentWhite = Color(0xFFFFFFFF)
val NoirSentInk = Color(0xFF0B0B0F)
val NoirFrostedGlass = Color(0x28FFFFFF)

// Obsidian Editorial Chat, Pill & Dock Tokens
val ObsidianBarBg = Color(0xFF0D0E12)
val ObsidianIndigoStart = Color(0xFF5B4CF6)
val ObsidianIndigoEnd = Color(0xFF6D5DFB)
val ObsidianDatePillBg = Color(0xFF16171E)
val ObsidianDatePillText = Color(0xFF8C8D9E)
val ObsidianLudoCardBg = Color(0xFF171824)
val ObsidianDockBg = Color(0xFF14151C)
val ObsidianDockActiveText = Color(0xFFA89CFF)
val ObsidianDockInactiveText = Color(0xFF7E8090)
val ObsidianGhostButtonBg = Color(0xFF15161D)
val ObsidianChipActiveBg = Color(0xFFECEEF4)
val ObsidianChipActiveText = Color(0xFF0B0B0F)
val ObsidianChipInactiveBg = Color(0xFF16171F)
val ObsidianChipInactiveText = Color(0xFF8E8F9E)
val ObsidianSeenTickTint = Color(0xFF38BDF8)
val ObsidianMutedTickTint = Color(0xFF8C8D9E)

// Signature Accent Gradient (#8B5CF6 -> #EC4899 -> #F59E0B) — used selectively
val NoirGradientPurple = Color(0xFF8B5CF6)
val NoirGradientMagenta = Color(0xFFEC4899)
val NoirGradientAmber = Color(0xFFF59E0B)

// Atmospheric Noir Chat Wallpaper Tones
val NoirCrimsonTop = Color(0xFF7B160E)
val NoirCrimsonMid = Color(0xFF3E0A08)
val NoirCrimsonGlow = Color(0xFFD9381E)
val NoirMidnightTop = Color(0xFF0F223D)
val NoirMidnightMid = Color(0xFF0A1324)
val NoirVioletTop = Color(0xFF2D164A)
val NoirVioletMid = Color(0xFF150A24)

// --- Refined Candy Pop (Light Mode — Warm Editorial Canvas) ---
val CandyCanvas = Color(0xFFF7F6F2)
val CandySurface = Color(0xFFFFFFFF)
val CandySurfaceLow = Color(0xFFF1EFE9)
val CandySurfaceHigh = Color(0xFFE9E6DE)
val CandySurfaceHighest = Color(0xFFDFDCD2)
val CandyInk = Color(0xFF16161D)
val CandyMutedInk = Color(0xFF686B78)
val CandyOutline = Color(0xFFD0CCC0)
val CandyOutlineVariant = Color(0x12000000) // Color.Black.copy(alpha = 0.07f) hairline
val CandyHairline = Color(0x12000000)

// Bold Sticker & Display Energy
val CandyOrange = Color(0xFFFF5500)
val CandyOrangeContainer = Color(0xFFFFE5D7)
val CandyOnOrangeContainer = Color(0xFF4D1700)
val CandyAcidLime = Color(0xFFC7FF2E)
val CandyAcidLimeInk = Color(0xFF0F1304)

// Soft Pastel Card Tints (refined, clean, high contrast)
val PastelMint = Color(0xFFDDF7E8)
val PastelPink = Color(0xFFFFE5F3)
val PastelYellow = Color(0xFFFFF6C7)
val PastelSky = Color(0xFFDEF0FF)
val PastelLavender = Color(0xFFECE3FF)
val PastelPeach = Color(0xFFFFECE0)

val CandyPastelFolders = listOf(
    PastelMint,
    PastelPink,
    PastelYellow,
    PastelSky,
    PastelLavender,
    PastelPeach
)

// Online presence & status indicators
val OnlinePresenceGreen = Color(0xFF22C55E)
val AdminGoldAccent = Color(0xFFF59E0B)

// --- Optional OLED Pure Black Surfaces ---
val OledPureBlackBackground = Color(0xFF000000)
val OledSurface = Color(0xFF09090D)
val OledSurfaceContainer = Color(0xFF111117)
val OledSurfaceHigh = Color(0xFF191922)

// --- Optional Additional Curated Accents ---
val EmeraldPrimaryLight = Color(0xFF0F513E)
val EmeraldContainerLight = Color(0xFFD5E9E0)
val EmeraldOnContainerLight = Color(0xFF082E22)
val EmeraldPrimaryDark = Color(0xFF5FD3A9)
val EmeraldOnPrimaryDark = Color(0xFF05291E)
val EmeraldContainerDark = Color(0xFF164A39)
val EmeraldOnContainerDark = Color(0xFFD4F5E8)

val OceanPrimaryLight = Color(0xFF155A9C)
val OceanContainerLight = Color(0xFFD4E6FA)
val OceanOnContainerLight = Color(0xFF092848)
val OceanPrimaryDark = Color(0xFF7CB8FF)
val OceanOnPrimaryDark = Color(0xFF072544)
val OceanContainerDark = Color(0xFF173D66)
val OceanOnContainerDark = Color(0xFFD9ECFF)

val RosePrimaryLight = Color(0xFF9F2F55)
val RoseContainerLight = Color(0xFFFADAE4)
val RoseOnContainerLight = Color(0xFF420A1E)
val RosePrimaryDark = Color(0xFFF68EAE)
val RoseOnPrimaryDark = Color(0xFF4B0C23)
val RoseContainerDark = Color(0xFF622038)
val RoseOnContainerDark = Color(0xFFFFDCE6)

val VioletPrimaryLight = Color(0xFF5A42A6)
val VioletContainerLight = Color(0xFFE5DEFB)
val VioletOnContainerLight = Color(0xFF221252)
val VioletPrimaryDark = Color(0xFFBBA8FF)
val VioletOnPrimaryDark = Color(0xFF28165E)
val VioletContainerDark = Color(0xFF3E2C78)
val VioletOnContainerDark = Color(0xFFEBE4FF)

// Semantic Error Colors
val ErrorLight = Color(0xFFD93829)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFE4E0)
val OnErrorContainerLight = Color(0xFF470C07)

val ErrorDark = Color(0xFFFF7A70)
val OnErrorDark = Color(0xFF470B08)
val ErrorContainerDark = Color(0xFF521B18)
val OnErrorContainerDark = Color(0xFFFCDAD7)
