package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// MORGAN EDITORIAL PALETTE
// Primary Dark: Espresso & Terracotta
// Primary Light: Oat Paper & Matcha
// Zero pure #000000, zero electric blue/purple/indigo gradients.
// =========================================================================

// --- Espresso & Terracotta (Warm Editorial Dark Default) ---
val EspressoCanvas = Color(0xFF131110)
val EspressoSurface = Color(0xFF211D1A)
val EspressoSurfaceElevated = Color(0xFF2D2723)
val EspressoSurfaceSubtle = Color(0xFF191614)
val EspressoSurfaceHighest = Color(0xFF332E29)
val EspressoPrimary = Color(0xFFF08A5D)          // Signature Terracotta
val EspressoPrimaryContainer = Color(0xFF3A2218)
val EspressoOnPrimary = Color(0xFF141210)        // High-contrast ink on Terracotta
val EspressoSecondary = Color(0xFF7FA88B)        // Muted Sage (online / live voice / success)
val EspressoSecondaryContainer = Color(0xFF1E2D23)
val EspressoAccentGold = Color(0xFFE2B866)       // Warm Champagne (crowns / read receipts)
val EspressoDanger = Color(0xFFFF9188)           // Accessible Coral Danger
val EspressoDangerContainer = Color(0xFF3A1E1E)
val EspressoFocus = Color(0xFFF3C589)            // Keyboard focus ring
val EspressoTextPrimary = Color(0xFFF5F0E6)      // Warm Cream
val EspressoTextSecondary = Color(0xFFBDB1A7)    // Warm Sand
val EspressoHairline = Color(0x1AF5F0E6)         // 10% warm cream hairline

// --- Oat Paper & Matcha (Editorial Daylight Mode) ---
val OatCanvas = Color(0xFFF8F5EE)
val OatSurface = Color(0xFFFFFFFF)
val OatSurfaceElevated = Color(0xFFECE7DC)
val OatSurfaceSubtle = Color(0xFFF0ECE3)
val OatSurfaceHighest = Color(0xFFE3DDD0)
val OatPrimary = Color(0xFF1D4D3B)               // Deep Editorial Matcha
val OatPrimaryContainer = Color(0xFFDCEBE3)
val OatOnPrimary = Color(0xFFFAF8F4)
val OatSecondary = Color(0xFF276348)             // Forest Success
val OatSecondaryContainer = Color(0xFFDCEBE3)
val OatAccentGold = Color(0xFF865A0C)            // Deep Ochre Gold
val OatDanger = Color(0xFFA3342A)                // Editorial Brick Danger
val OatDangerContainer = Color(0xFFFBE5E2)
val OatFocus = Color(0xFF345A9A)                 // Keyboard focus ring
val OatTextPrimary = Color(0xFF191C1A)           // Soft Ink
val OatTextSecondary = Color(0xFF6B665E)         // Warm Slate
val OatHairline = Color(0x14191C1A)              // 8% soft ink hairline

// --- Midnight Carnival (Exact Sampled Deep Ocean Blue, Luminous Neon Mint & Charcoal-Indigo) ---
val CarnivalCanvas = Color(0xFF102A43)           // Deep Midnight Ocean-Navy app background
val CarnivalSurface = Color(0xFF1A3E60)          // Exact sampled top/bottom bar & chrome (#1A3E60)
val CarnivalSurfaceElevated = Color(0xFF214A70)  // Elevated Ocean Blue (cards, menus, pinned bar)
val CarnivalSurfaceSubtle = Color(0xFF143350)
val CarnivalSurfaceHighest = Color(0xFF2B5B85)
val CarnivalPrimary = Color(0xFF89FF9A)          // Exact sampled Luminous Neon-Mint (#89FF9A)
val CarnivalPrimaryContainer = Color(0xFF174B3A)
val CarnivalOnPrimary = Color(0xFF081B0F)        // Crisp near-black ink on neon mint
val CarnivalSecondary = Color(0xFF6EF594)        // Vivid Mint-Emerald presence/active accent
val CarnivalSecondaryContainer = Color(0xFF143C38)
val CarnivalAccentGold = Color(0xFFF6D97A)       // Warm Carnival Star Gold
val CarnivalDanger = Color(0xFFFF8D99)
val CarnivalDangerContainer = Color(0xFF421C2A)
val CarnivalFocus = Color(0xFFB8E9FF)            // Keyboard focus ring
val CarnivalTextPrimary = Color(0xFFF3F8FC)
val CarnivalTextSecondary = Color(0xFF93ADC4)
val CarnivalHairline = Color(0x26FFFFFF)         // Crisp subtle hairline
val CarnivalFeedBackdrop = Color(0xFF0A395B)     // Deep ocean base behind carnival wallpaper
val CarnivalOutgoingBubble = Color(0xFF89FF9A)   // Exact sampled Neon-Mint outgoing bubble (#89FF9A)
val CarnivalOnOutgoingBubble = Color(0xFF081B0F) // Crisp near-black serif text
val CarnivalOutgoingTimestamp = Color(0xFF1B4A28)// Muted dark-green timestamp
val CarnivalOutgoingReadTick = Color(0xFF072B12) // Deep forest read check
val CarnivalIncomingBubble = Color(0xFF1E2030)   // Exact Midnight Charcoal-Indigo incoming bubble
val CarnivalOnIncomingBubble = Color(0xFFF4F6FB) // Crisp off-white serif text
val CarnivalIncomingTimestamp = Color(0xFF9DA7BE)// Subtle slate timestamp
val CarnivalQuotedBubbleBg = Color(0xC217283D)   // Translucent deep navy quoted preview pill
val CarnivalComposerFill = Color(0xFF0F2B45)     // Exact sampled recessed composer pill (#0F2B45)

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
