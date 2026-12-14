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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.DjSourceType
import com.example.data.RoomDjState
import com.example.ui.theme.MorganTheme

data class RoomDjPalette(
    val sheetBg: Color,
    val cardBg: Color,
    val cardActiveBg: Color,
    val pillBg: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderSubtle: Color,
    val deckBg: Color
) {
    companion object {
        fun midnightCarnival(): RoomDjPalette = RoomDjPalette(
            sheetBg = Color(0xFF0F212C),
            cardBg = Color(0xFF152C3A),
            cardActiveBg = Color(0xFF133A3A),
            pillBg = Color(0xFF0F212C).copy(alpha = 0.94f),
            accent = Color(0xFF34D399),
            accentSoft = Color(0xFF34D399).copy(alpha = 0.16f),
            onAccent = Color(0xFF05241A),
            textPrimary = Color(0xFFF3F8FA),
            textSecondary = Color(0xFF9BB4C2),
            borderSubtle = Color.White.copy(alpha = 0.10f),
            deckBg = Color(0xFF0B1922)
        )

        fun espressoGame(): RoomDjPalette = RoomDjPalette(
            sheetBg = Color(0xFF161210),
            cardBg = Color(0xFF211B18),
            cardActiveBg = Color(0xFF301C15),
            pillBg = Color(0xFF1C1613).copy(alpha = 0.94f),
            accent = Color(0xFFE85D2A),
            accentSoft = Color(0xFFE85D2A).copy(alpha = 0.18f),
            onAccent = Color.White,
            textPrimary = Color(0xFFF7F0E8),
            textSecondary = Color(0xFFB5A497),
            borderSubtle = Color.White.copy(alpha = 0.10f),
            deckBg = Color(0xFF100D0B)
        )

        @Composable
        fun forCurrentTheme(isChatMidnight: Boolean): RoomDjPalette {
            if (isChatMidnight) return midnightCarnival()
            val colors = MorganTheme.colors
            return if (colors.isDark) {
                espressoGame()
            } else {
                RoomDjPalette(
                    sheetBg = Color(0xFFF5EDE0),
                    cardBg = Color(0xFFFFFFFF),
                    cardActiveBg = Color(0xFFFFEFE8),
                    pillBg = Color(0xFFFFFFFF).copy(alpha = 0.96f),
                    accent = Color(0xFFE85D2A),
                    accentSoft = Color(0xFFE85D2A).copy(alpha = 0.14f),
                    onAccent = Color.White,
                    textPrimary = Color(0xFF1A1412),
                    textSecondary = Color(0xFF6B5D54),
                    borderSubtle = Color(0xFF1A1412).copy(alpha = 0.10f),
                    deckBg = Color(0xFFEDE2D1)
                )
            }
        }
    }
}

/**
 * Compact tonal Room DJ entry button placed right next to live voice controls whenever
 * the user is connected to an Agora voice channel. Pulses softly while music is playing.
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
    testTag: String = "room_dj_trigger_button"
) {
    val pulseTransition = rememberInfiniteTransition(label = "dj_trigger_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dj_pulse_scale"
    )
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.30f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dj_glow_alpha"
    )

    val shape = if (compactCircle) CircleShape else RoundedCornerShape(12.dp)
    val bgColor = when {
        isPlaying -> accentColor.copy(alpha = 0.22f)
        isActive -> accentColor.copy(alpha = 0.14f)
        else -> accentColor.copy(alpha = 0.12f)
    }
    val borderColor = if (isPlaying) {
        accentColor.copy(alpha = glowAlpha)
    } else {
        accentColor.copy(alpha = 0.45f)
    }

    Surface(
        onClick = onClick,
        shape = shape,
        color = bgColor,
        border = BorderStroke(if (isPlaying) 1.3.dp else 1.dp, borderColor),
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
                tint = accentColor,
                modifier = Modifier.size(if (size >= 38.dp) 19.dp else 17.dp)
            )
        }
    }
}

/**
 * Live 4-bar GPU-accelerated animated equalizer (`graphicsLayer { scaleY }`) for the
 * NowPlayingPill and active RoomDjSheet cards.
 */
@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    barColor: Color,
    modifier: Modifier = Modifier,
    barWidth: Dp = 3.dp,
    maxHeight: Dp = 16.dp
) {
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

    val fractions = if (isPlaying) {
        listOf(bar1, bar2, bar3, bar4)
    } else {
        listOf(0.28f, 0.44f, 0.34f, 0.24f)
    }

    Row(
        modifier = modifier.height(maxHeight),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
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
                        accentColor.copy(alpha = 0.85f),
                        Color(0xFF1A1E24),
                        accentColor.copy(alpha = 0.45f)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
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
                    DjSourceType.VAULT -> Icons.Rounded.LibraryMusic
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
                .background(Color(0xFF0E1216))
                .border(0.8.dp, Color.White.copy(alpha = 0.35f), CircleShape)
        )
    }
}

/**
 * Floating compact Now Playing capsule tucked neatly below the Chat or Game top bar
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
                    palette.accent.copy(alpha = 0.55f)
                } else {
                    palette.borderSubtle
                }
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("room_dj_now_playing_pill")
        ) {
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
                    Text(
                        text = active.title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            velocity = 36.dp
                        )
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (active.isBuffering) palette.accent else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                when {
                    active.isBuffering -> {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = palette.accent,
                            modifier = Modifier.size(16.dp)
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
        }
    }
}
