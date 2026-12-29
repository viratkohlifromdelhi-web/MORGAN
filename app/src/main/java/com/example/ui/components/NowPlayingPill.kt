package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.FeedbackManager
import com.example.data.RoomDjState
import com.example.data.SoloMusicPlayer
import com.example.data.SoloPlaybackState
import com.example.data.VoiceCallManager
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingDarkTokens
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.nothingTokensFor

/**
 * Extra bottom scroll clearance provided by [MorganWorkspaceScreen] whenever the floating
 * [SoloMiniPlayerBar] is stacked above the bottom navigation dock, so tab lists always scroll
 * cleanly past the mini-player.
 */
val LocalBottomMiniPlayerPadding = compositionLocalOf<Dp> { 0.dp }

private val MidnightSheetBg = Color(0xFF0D1D27)
private val MidnightActiveBg = Color(0xFF103335)
private val MidnightPillBg = Color(0xFF0D1E29)
private val MidnightAccent = Color(0xFF34D399)
private val MidnightOnAccent = Color(0xFF042218)
private val MidnightTextPrimary = Color(0xFFF4F9FB)
private val MidnightTextSecondary = Color(0xFF93AEBE)
private val MidnightDeckBg = Color(0xFF112633)

private val EspressoSheetBg = Color(0xFF161210)
private val EspressoActiveBg = Color(0xFF311B13)
private val EspressoPillBg = Color(0xFF1E1815)
private val EspressoAccent = Color(0xFFE85D2A)
private val EspressoTextPrimary = Color(0xFFF7F0E8)
private val EspressoTextSecondary = Color(0xFFB5A497)
private val EspressoDeckBg = Color(0xFF211A16)

private val VaultArtPalettes = listOf(
    Triple(Color(0xFF10B981), Color(0xFF0F766E), Color(0xFF34D399)),
    Triple(Color(0xFFE85D2A), Color(0xFFB45309), Color(0xFFFB923C)),
    Triple(Color(0xFF6366F1), Color(0xFF7C3AED), Color(0xFF818CF8)),
    Triple(Color(0xFF0EA5E9), Color(0xFF1D4ED8), Color(0xFF38BDF8)),
    Triple(Color(0xFFEC4899), Color(0xFFBE185D), Color(0xFFF472B6))
)

private val FallbackArtPairs = listOf(
    Color(0xFF0EA5E9) to Color(0xFF4F46E5),
    Color(0xFFF97316) to Color(0xFFDC2626),
    Color(0xFF10B981) to Color(0xFF0284C7),
    Color(0xFF8B5CF6) to Color(0xFFEC4899)
)

data class RoomDjPalette(
    val sheetBg: Color,
    val cardBg: Color,
    val surfaceInput: Color,
    val cardActiveBg: Color,
    val pillBg: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderSubtle: Color,
    val deckBg: Color,
    val isDark: Boolean = true
) {
    internal fun toNothingTokens(invertForAccentButton: Boolean = false): NothingPaletteTokens {
        val base = nothingTokensFor(isDark)
        return if (invertForAccentButton) {
            base.copy(
                nothingRed = onAccent,
                dotMatrixActive = onAccent,
                dotMatrixInactive = onAccent.copy(alpha = 0.28f),
                hairlineStrong = onAccent.copy(alpha = 0.45f)
            )
        } else {
            base.copy(
                nothingRed = accent,
                dotMatrixActive = accent,
                dotMatrixInactive = borderSubtle.copy(alpha = 0.5f),
                hairline = borderSubtle,
                hairlineStrong = textSecondary.copy(alpha = 0.45f),
                inkPrimary = textPrimary,
                inkSecondary = textSecondary,
                surfaceCard = cardBg,
                surfaceElevated = deckBg
            )
        }
    }

    companion object {
        fun midnightCarnival(): RoomDjPalette = RoomDjPalette(
            sheetBg = MidnightSheetBg,
            cardBg = Color.White.copy(alpha = 0.055f),
            surfaceInput = Color.White.copy(alpha = 0.07f),
            cardActiveBg = MidnightActiveBg,
            pillBg = MidnightPillBg.copy(alpha = 0.96f),
            accent = MidnightAccent,
            accentSoft = MidnightAccent.copy(alpha = 0.16f),
            onAccent = MidnightOnAccent,
            textPrimary = MidnightTextPrimary,
            textSecondary = MidnightTextSecondary,
            borderSubtle = Color.White.copy(alpha = 0.09f),
            deckBg = MidnightDeckBg,
            isDark = true
        )

        fun espressoGame(): RoomDjPalette = RoomDjPalette(
            sheetBg = EspressoSheetBg,
            cardBg = Color.White.copy(alpha = 0.055f),
            surfaceInput = Color.White.copy(alpha = 0.075f),
            cardActiveBg = EspressoActiveBg,
            pillBg = EspressoPillBg.copy(alpha = 0.96f),
            accent = EspressoAccent,
            accentSoft = EspressoAccent.copy(alpha = 0.18f),
            onAccent = Color.White,
            textPrimary = EspressoTextPrimary,
            textSecondary = EspressoTextSecondary,
            borderSubtle = Color.White.copy(alpha = 0.09f),
            deckBg = EspressoDeckBg,
            isDark = true
        )

        fun nothingOs(tokens: NothingPaletteTokens): RoomDjPalette = RoomDjPalette(
            sheetBg = tokens.surfaceCard,
            cardBg = tokens.surfaceElevated,
            surfaceInput = if (tokens.isDark) tokens.bgBase else tokens.surfaceElevated,
            cardActiveBg = tokens.nothingRedDim,
            pillBg = tokens.surfaceGlass,
            accent = tokens.nothingRed,
            accentSoft = tokens.nothingRedDim,
            onAccent = Color.White,
            textPrimary = tokens.inkPrimary,
            textSecondary = tokens.inkSecondary,
            borderSubtle = tokens.hairline,
            deckBg = tokens.surfaceElevated,
            isDark = tokens.isDark
        )

        @Composable
        fun forCurrentTheme(isChatMidnight: Boolean): RoomDjPalette {
            val colors = MorganTheme.colors
            if (colors.isNothing) {
                val studio = MorganTheme.appearanceStudio
                val tokens = nothingTokensFor(colors.isDark, studio.accentMode)
                return nothingOs(tokens)
            }
            if (isChatMidnight) return midnightCarnival()
            return RoomDjPalette(
                sheetBg = colors.surface,
                cardBg = colors.surfaceElevated,
                surfaceInput = colors.surfaceSubtle,
                cardActiveBg = colors.primary.copy(alpha = if (colors.isDark) 0.18f else 0.12f),
                pillBg = colors.surface.copy(alpha = 0.97f),
                accent = colors.primary,
                accentSoft = colors.primary.copy(alpha = if (colors.isDark) 0.18f else 0.13f),
                onAccent = colors.onPrimary,
                textPrimary = colors.textPrimary,
                textSecondary = colors.textSecondary,
                borderSubtle = colors.hairline.copy(alpha = if (colors.isDark) 0.72f else 0.6f),
                deckBg = colors.surfaceElevated,
                isDark = colors.isDark
            )
        }
    }
}

data class GenreArtStyle(
    val brush: Brush,
    val icon: ImageVector,
    val badgeAccent: Color
)

/**
 * Generates vibrant genre-coded gradients & iconography for stations and tracks without artwork
 * so the track list has immediate visual variety instead of repetitive flat icons.
 */
fun resolveGenreArtStyle(
    title: String,
    subtitle: String,
    tags: String,
    sourceType: DjSourceType,
    seedKey: String = title
): GenreArtStyle {
    val haystack = "$title $subtitle $tags".lowercase()
    return when {
        sourceType == DjSourceType.VAULT -> {
            val pick = VaultArtPalettes[(seedKey.hashCode() and 0x7FFFFFFF) % VaultArtPalettes.size]
            GenreArtStyle(
                brush = Brush.linearGradient(listOf(pick.first, pick.second)),
                icon = Icons.Rounded.Album,
                badgeAccent = pick.third
            )
        }
        haystack.contains("bollywood") || haystack.contains("hindi") || haystack.contains("filmi") -> GenreArtStyle(
            brush = Brush.linearGradient(listOf(VaultArtPalettes[1].first, Color(0xFFF59E0B))),
            icon = Icons.Rounded.MusicNote,
            badgeAccent = Color(0xFFFBBF24)
        )
        haystack.contains("lofi") || haystack.contains("lo-fi") || haystack.contains("study") || haystack.contains("jazz") -> GenreArtStyle(
            brush = Brush.linearGradient(listOf(VaultArtPalettes[2].first, Color(0xFF9333EA))),
            icon = Icons.Rounded.Headphones,
            badgeAccent = Color(0xFFA78BFA)
        )
        haystack.contains("punjabi") || haystack.contains("bhangra") || haystack.contains("desi") -> GenreArtStyle(
            brush = Brush.linearGradient(listOf(VaultArtPalettes[0].first, Color(0xFFD97706))),
            icon = Icons.Rounded.GraphicEq,
            badgeAccent = VaultArtPalettes[0].third
        )
        haystack.contains("gaming") || haystack.contains("electronic") || haystack.contains("edm") || haystack.contains("synth") || haystack.contains("dubstep") -> GenreArtStyle(
            brush = Brush.linearGradient(listOf(Color(0xFF06B6D4), VaultArtPalettes[2].first)),
            icon = Icons.Rounded.SportsEsports,
            badgeAccent = Color(0xFF22D3EE)
        )
        haystack.contains("chill") || haystack.contains("ambient") || haystack.contains("acoustic") || haystack.contains("relax") -> GenreArtStyle(
            brush = Brush.linearGradient(listOf(Color(0xFF14B8A6), VaultArtPalettes[3].first)),
            icon = Icons.Rounded.Waves,
            badgeAccent = Color(0xFF2DD4BF)
        )
        haystack.contains("hip") || haystack.contains("rap") || haystack.contains("pop") || haystack.contains("dance") -> GenreArtStyle(
            brush = Brush.linearGradient(listOf(VaultArtPalettes[4].first, Color(0xFFF97316))),
            icon = Icons.Rounded.MusicNote,
            badgeAccent = VaultArtPalettes[4].third
        )
        else -> {
            val pair = FallbackArtPairs[(seedKey.hashCode() and 0x7FFFFFFF) % FallbackArtPairs.size]
            GenreArtStyle(
                brush = Brush.linearGradient(listOf(pair.first, pair.second)),
                icon = if (sourceType == DjSourceType.RADIO) Icons.Rounded.Radio else Icons.Rounded.MusicNote,
                badgeAccent = pair.first
            )
        }
    }
}

/**
 * Compact tonal Room DJ entry button placed next to live voice controls (and Group Chat header).
 * Pulses softly while music is actively playing.
 */
@Composable
fun DjTriggerButton(
    isPlaying: Boolean,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    compactCircle: Boolean = false,
    subtleNeutralIdle: Boolean = false,
    neutralIconTint: Color = Color.White,
    testTag: String = "room_dj_trigger_button"
) {
    val pulseScale: Float
    val glowAlpha: Float
    if (isPlaying) {
        val pulseTransition = rememberInfiniteTransition(label = "dj_trigger_pulse")
        val s by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dj_pulse_scale"
        )
        val a by pulseTransition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.80f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dj_glow_alpha"
        )
        pulseScale = s
        glowAlpha = a
    } else {
        pulseScale = 1f
        glowAlpha = 0.42f
    }

    val shape = if (compactCircle) CircleShape else RoundedCornerShape(12.dp)
    val bgColor = when {
        isPlaying -> accentColor.copy(alpha = 0.22f)
        isActive -> accentColor.copy(alpha = 0.16f)
        subtleNeutralIdle -> Color.White.copy(alpha = 0.07f)
        else -> accentColor.copy(alpha = 0.14f)
    }
    val borderStroke = when {
        isPlaying -> BorderStroke(1.2.dp, accentColor.copy(alpha = glowAlpha))
        isActive -> BorderStroke(1.dp, accentColor.copy(alpha = 0.42f))
        subtleNeutralIdle -> null
        else -> BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    }
    val iconTint = if (subtleNeutralIdle && !isPlaying && !isActive) neutralIconTint else accentColor

    Surface(
        onClick = onClick,
        shape = shape,
        color = bgColor,
        border = borderStroke,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                if (isPlaying) {
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
            }
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.LibraryMusic,
                contentDescription = if (isPlaying) "Open Room DJ (Music playing)" else "Open Room DJ",
                tint = iconTint,
                modifier = Modifier.size(if (size >= 38.dp) 19.dp else 18.dp)
            )
        }
    }
}

/**
 * Live GPU-accelerated animated equalizer (`graphicsLayer { scaleY }`) for micro-pills,
 * NowPlayingPill, and active RoomDjSheet cards. Supports 3 or 4 bars.
 */
@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    barColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 4,
    barWidth: Dp = 3.dp,
    maxHeight: Dp = 16.dp
) {
    val allFractions = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "dj_eq_bars")
        val bar1 by transition.animateFloat(
            initialValue = 0.24f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_1"
        )
        val bar2 by transition.animateFloat(
            initialValue = 0.85f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(530, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_2"
        )
        val bar3 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(
                animation = tween(370, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_3"
        )
        val bar4 by transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(480, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_4"
        )
        listOf(bar1, bar2, bar3, bar4)
    } else {
        listOf(0.28f, 0.44f, 0.34f, 0.24f)
    }
    val fractions = allFractions.take(barCount.coerceIn(3, 4))

    Row(
        modifier = modifier.height(maxHeight),
        horizontalArrangement = Arrangement.spacedBy(if (barCount == 3) 1.5.dp else 2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        fractions.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxHeight)
                    .graphicsLayer {
                        scaleY = frac.coerceIn(0.18f, 1f)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}

/**
 * Spinning circular vinyl / cover-art disc that rotates smoothly on the GPU while playing
 * and pauses cleanly at its exact angle when paused.
 */
@Composable
fun SpinningVinylDisc(
    artworkUrl: String,
    sourceType: DjSourceType,
    isPlaying: Boolean,
    accentColor: Color,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                val start = rotation.value % 360f
                rotation.snapTo(start)
                rotation.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(durationMillis = 6200, easing = LinearEasing)
                )
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation.value }
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.90f),
                        NothingDarkTokens.surfaceElevated,
                        accentColor.copy(alpha = 0.48f)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (artworkUrl.isNotBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = "Track artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            Icon(
                imageVector = when (sourceType) {
                    DjSourceType.VAULT -> Icons.Rounded.Album
                    DjSourceType.RADIO -> Icons.Rounded.Radio
                    DjSourceType.AUDIUS -> Icons.Rounded.MusicNote
                },
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.52f)
            )
        }
        // Subtle vinyl spindle hub dot
        Box(
            modifier = Modifier
                .size(size * 0.22f)
                .clip(CircleShape)
                .background(NothingDarkTokens.bgBase)
                .border(0.8.dp, Color.White.copy(alpha = 0.35f), CircleShape)
        )
    }
}

/**
 * Ultra-slim (`28.dp`) in-game music micro-pill tucked directly inside Ludo, Chess, Snakes & Ladders,
 * and Dots & Boxes top bars beside the Voice/DJ button — zero extra banner row, zero board shrink,
 * and strictly isolated state collection so progress ticks NEVER recompose the game board.
 */
@Composable
fun GameMusicMicroPill(
    isInVoice: Boolean,
    roomDjState: RoomDjState?,
    palette: RoomDjPalette,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "game_music_micro_pill"
) {
    // Low-frequency state only — SoloMusicPlayer.progress is NEVER collected here.
    val localDj by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val soloState by SoloMusicPlayer.state.collectAsStateWithLifecycle()

    val isLocalVoiceDj = isInVoice && localDj.isBroadcasting && localDj.activeTrack != null
    val isRemoteVoiceDj = isInVoice && !isLocalVoiceDj && roomDjState != null && roomDjState.isActive
    val isSoloActive = !isLocalVoiceDj && !isRemoteVoiceDj && soloState.isActive && soloState.activeTrack != null

    val visible = isLocalVoiceDj || isRemoteVoiceDj || isSoloActive
    if (!visible) return

    val rawTitle = when {
        isLocalVoiceDj -> localDj.activeTrack?.title.orEmpty()
        isRemoteVoiceDj -> roomDjState.title
        else -> soloState.activeTrack?.title.orEmpty()
    }
    val activeSourceType = when {
        isLocalVoiceDj -> localDj.activeTrack?.sourceType
        isRemoteVoiceDj -> roomDjState.sourceType
        else -> soloState.activeTrack?.sourceType
    }
    val title = if (activeSourceType == DjSourceType.VAULT) {
        cleanTrackDisplayName(rawTitle).ifBlank { rawTitle }
    } else {
        rawTitle
    }
    if (title.isBlank()) return

    val isPlaying = when {
        isLocalVoiceDj -> localDj.status == DjPlaybackStatus.PLAYING
        isRemoteVoiceDj -> roomDjState.isPlaying
        else -> soloState.isPlaying
    }
    val isBuffering = when {
        isLocalVoiceDj -> localDj.status == DjPlaybackStatus.BUFFERING
        isRemoteVoiceDj -> roomDjState.isBuffering
        else -> soloState.isBuffering
    }
    val canTogglePlayPause = isLocalVoiceDj || isRemoteVoiceDj || isSoloActive

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable {
                FeedbackManager.playUiTap()
                onOpenSheet()
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = palette.pillBg.copy(alpha = 0.94f),
            border = BorderStroke(
                width = 1.dp,
                color = if (isPlaying) palette.accent.copy(alpha = 0.55f) else palette.borderSubtle
            ),
            modifier = Modifier.height(28.dp)
        ) {
            Row(
                modifier = Modifier.padding(start = 7.dp, end = if (canTogglePlayPause) 3.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when {
                    isBuffering -> {
                        NothingMatrixLoader(
                            sizeDp = 12.dp,
                            tokens = palette.toNothingTokens()
                        )
                    }
                    isPlaying -> {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            barColor = palette.accent,
                            barCount = 3,
                            barWidth = 2.2.dp,
                            maxHeight = 12.dp
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 1.dp)
                )

                if (canTogglePlayPause) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft)
                            .clickable(enabled = !isBuffering) {
                                FeedbackManager.playUiTap()
                                if (isLocalVoiceDj || isRemoteVoiceDj) {
                                    VoiceCallManager.toggleRoomDjPauseResume(roomDjState)
                                } else {
                                    SoloMusicPlayer.togglePauseResume()
                                }
                            }
                            .testTag("${testTag}_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause music" else "Resume music",
                            tint = palette.accent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating compact Now Playing capsule tucked neatly below the Chat top bar
 * whenever a Room DJ track or radio station is active. Tapping opens [RoomDjSheet].
 */
@Composable
fun NowPlayingPill(
    djState: RoomDjState?,
    palette: RoomDjPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = djState != null && djState.isActive
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f)
        ) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        val active = djState ?: return@AnimatedVisibility
        val sourceLabel = when (active.sourceType) {
            DjSourceType.VAULT -> "Music Vault"
            DjSourceType.RADIO -> "Live Radio"
            DjSourceType.AUDIUS -> "Audius"
        }
        val djHandle = active.djUsername.trim().ifBlank { "DJ" }
        val subtitleText = when {
            active.isBuffering -> "DJ @$djHandle · Buffering stream…"
            !active.isPlaying -> "DJ @$djHandle · Paused"
            active.subtitle.isNotBlank() && (active.sourceType == DjSourceType.VAULT || active.sourceType == DjSourceType.AUDIUS) ->
                "DJ @$djHandle · ${active.subtitle}"
            else -> "DJ @$djHandle · $sourceLabel"
        }

        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = palette.pillBg,
            border = BorderStroke(
                width = 1.dp,
                color = if (active.isPlaying) {
                    palette.accent.copy(alpha = 0.50f)
                } else {
                    palette.borderSubtle
                }
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("room_dj_now_playing_pill")
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SpinningVinylDisc(
                        artworkUrl = active.artworkUrl,
                        sourceType = active.sourceType,
                        isPlaying = active.isPlaying && !active.isBuffering,
                        accentColor = palette.accent,
                        size = 28.dp
                    )

                    Spacer(modifier = Modifier.width(9.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                        ) {
                            val pillTitle = if (active.sourceType == DjSourceType.VAULT) {
                                cleanTrackDisplayName(active.title).ifBlank { active.title }
                            } else {
                                active.title
                            }
                            Text(
                                text = pillTitle,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .padding(start = 2.dp, end = 4.dp)
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        velocity = 34.dp,
                                        initialDelayMillis = 1200
                                    )
                            )
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (active.isBuffering) palette.accent else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    when {
                        active.isBuffering -> {
                            NothingMatrixLoader(
                                sizeDp = 18.dp,
                                tokens = palette.toNothingTokens()
                            )
                        }
                        active.isPlaying -> {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                barColor = palette.accent,
                                barWidth = 2.6.dp,
                                maxHeight = 14.dp
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = "Paused",
                                    tint = palette.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                // Razor-thin 2.dp live progress bar pinned to bottom edge (leaf-isolated ticks)
                if (active.sourceType != DjSourceType.RADIO) {
                    NowPlayingBottomProgressBar(
                        fallbackDurationMs = active.durationMs,
                        accentColor = palette.accent,
                        trackColor = palette.borderSubtle.copy(alpha = 0.35f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NowPlayingBottomProgressBar(
    fallbackDurationMs: Long,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    val progress by SoloMusicPlayer.progress.collectAsStateWithLifecycle()
    val effectiveDuration = progress.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val fraction = if (effectiveDuration > 0L) {
        (progress.positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
    } else 0f
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(2.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
    }
}

/**
 * Floating compact Solo Listening mini-bar stacked cleanly above the bottom navigation dock
 * across Home, World, Groups, and Profile tabs (and tucked under the top bar inside chats).
 * Progress ticks are isolated inside [SoloMiniProgressSubtitle] so the bar itself does not recompose.
 */
@Composable
fun SoloMiniPlayerBar(
    soloState: SoloPlaybackState,
    palette: RoomDjPalette,
    onOpenSheet: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = soloState.isActive && soloState.activeTrack != null
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f)
        ) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        val track = soloState.activeTrack ?: return@AnimatedVisibility

        Surface(
            onClick = onOpenSheet,
            shape = RoundedCornerShape(18.dp),
            color = palette.deckBg.copy(alpha = 0.97f),
            border = BorderStroke(
                width = 1.dp,
                color = if (soloState.isPlaying) {
                    palette.accent.copy(alpha = 0.48f)
                } else {
                    palette.borderSubtle
                }
            ),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("solo_mini_player_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpinningVinylDisc(
                    artworkUrl = track.artworkUrl,
                    sourceType = track.sourceType,
                    isPlaying = soloState.isPlaying,
                    accentColor = palette.accent,
                    size = 34.dp
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                    ) {
                        val soloDisplayTitle = if (track.sourceType == DjSourceType.VAULT) {
                            cleanTrackDisplayName(track.title).ifBlank { track.title }
                        } else {
                            track.title
                        }
                        Text(
                            text = soloDisplayTitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .padding(start = 2.dp, end = 4.dp)
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    velocity = 32.dp,
                                    initialDelayMillis = 1200
                                )
                        )
                    }
                    Row(
                        modifier = Modifier.padding(start = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "SOLO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.4.sp
                                ),
                                color = palette.accent
                            )
                        }
                        SoloMiniProgressSubtitle(
                            soloState = soloState,
                            fallbackLabel = if (track.isRadio) "Live Radio" else track.subtitle.ifBlank { "Music Vault" },
                            color = palette.textSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onTogglePauseResume,
                    enabled = !soloState.isBuffering,
                    modifier = Modifier.testTag("solo_mini_play_pause")
                ) {
                    if (soloState.isBuffering) {
                        NothingMatrixLoader(
                            sizeDp = 18.dp,
                            tokens = palette.toNothingTokens()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(palette.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (soloState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (soloState.isPlaying) "Pause solo music" else "Resume solo music",
                                tint = palette.onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onStop,
                    modifier = Modifier.testTag("solo_mini_stop")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Stop solo music",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SoloMiniProgressSubtitle(
    soloState: SoloPlaybackState,
    fallbackLabel: String,
    color: Color
) {
    val progress by SoloMusicPlayer.progress.collectAsStateWithLifecycle()
    val text = when {
        soloState.isBuffering -> "Buffering…"
        soloState.isSeekable && progress.durationMs > 0L ->
            "${SoloMusicPlayer.formatMillis(progress.positionMs)} / ${SoloMusicPlayer.formatMillis(progress.durationMs)}"
        else -> fallbackLabel
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = com.example.ui.theme.GeistMonoFontFamily,
            fontSize = 10.5.sp,
            fontFeatureSettings = "tnum"
        ),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
