package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatSchemaConstants
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.EarthAvatarClay
import com.example.ui.theme.EarthAvatarMoss
import com.example.ui.theme.EarthAvatarOchre
import com.example.ui.theme.EarthAvatarPlum
import com.example.ui.theme.EarthAvatarSage
import com.example.ui.theme.EarthAvatarSienna
import com.example.ui.theme.EarthAvatarSlate
import com.example.ui.theme.EarthAvatarTerracotta
import com.example.ui.theme.EspressoOnPrimary
import com.example.ui.theme.MorganTheme
import kotlin.math.abs

private val EditorialEarthAvatarColors: List<Color> = listOf(
    EarthAvatarTerracotta,
    EarthAvatarSage,
    EarthAvatarOchre,
    EarthAvatarClay,
    EarthAvatarMoss,
    EarthAvatarPlum,
    EarthAvatarSienna,
    EarthAvatarSlate
)

private val DefaultGroupGradientTop = Color(0xFF382E29)
private val DefaultGroupGradientBottom = Color(0xFF241E1B)
private val DefaultGroupGlyphTint = Color(0xFFEBE1D0)
private val EmeraldOnlineDot = Color(0xFF52C99A)

/**
 * Deterministic warm earth-toned fill for a user handle/name (zero neon blue/purple).
 */
fun avatarColorForSeed(seed: String): Color {
    val clean = seed.trim().lowercase()
    if (clean.isEmpty()) return EditorialEarthAvatarColors.first()
    var hash = 0
    for (ch in clean) {
        hash = 31 * hash + ch.code
    }
    return EditorialEarthAvatarColors[Math.floorMod(hash, EditorialEarthAvatarColors.size)]
}

fun avatarGradientForSeed(seed: String): List<Color> {
    val base = avatarColorForSeed(seed)
    val ink = Color(0xFF201419)
    return listOf(lerp(base, ink, .33f), lerp(base, ink, .56f))
}

/**
 * Editorial Squircle Avatar (`RoundedCornerShape(34%)`) with crisp 1.dp hairline rim,
 * subtle vertical tonal gradient monogram fallback, warm espresso-slate default group container,
 * and crisp 11.dp emerald online dot with canvas cutout.
 */
@Composable
fun MorganAvatar(
    name: String,
    photoUrl: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    seed: String = name,
    isGroup: Boolean = false,
    isOnline: Boolean = false,
    hasGradientRing: Boolean = false
) {
    val colors = MorganTheme.colors
    val monogramBrush = remember(seed, name) {
        Brush.linearGradient(avatarGradientForSeed(seed.ifBlank { name }))
    }
    val groupBrush = remember {
        Brush.verticalGradient(listOf(DefaultGroupGradientTop, DefaultGroupGradientBottom))
    }
    val hairlineRimColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }
    val outerSize = if (hasGradientRing) size + 6.dp else size

    Box(
        modifier = modifier.size(outerSize),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(outerSize)
                .then(
                    if (hasGradientRing) {
                        Modifier
                            .clip(MorganSquircleShape)
                            .border(width = 2.dp, color = colors.secondary, shape = MorganSquircleShape)
                            .padding(3.dp)
                    } else {
                        Modifier
                    }
                )
                .clip(MorganSquircleShape)
                .background(if (isGroup && photoUrl.isBlank()) groupBrush else monogramBrush),
            contentAlignment = Alignment.Center
        ) {
            when {
                isGroup && photoUrl.isBlank() -> {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = "$name group avatar",
                        tint = DefaultGroupGlyphTint,
                        modifier = Modifier.size(size * 0.48f)
                    )
                }

                photoUrl.isNotBlank() -> {
                    MorganCachedImage(
                        url = photoUrl,
                        targetSizeDp = size,
                        contentDescription = if (isGroup) "$name group avatar" else "$name profile picture",
                        contentScale = ContentScale.Crop,
                        useAvatarBuckets = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(MorganSquircleShape),
                        fallback = {
                            if (isGroup) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(groupBrush),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = "$name group avatar",
                                        tint = DefaultGroupGlyphTint,
                                        modifier = Modifier.size(size * 0.48f)
                                    )
                                }
                            } else {
                                MonogramInitials(name = name, size = size)
                            }
                        }
                    )
                }

                else -> {
                    MonogramInitials(name = name, size = size)
                }
            }

            // Crisp 1.dp subtle hairline rim drawn above photo/monogram so dark photos never blend into canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(width = 1.dp, color = hairlineRimColor, shape = MorganSquircleShape)
            )
        }

        if (isOnline && !isGroup) {
            val dotSize = if (size >= 48.dp) 11.dp else (size * 0.24f).coerceIn(9.dp, 11.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(dotSize + 4.dp)
                    .clip(CircleShape)
                    .background(colors.canvas)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(EmeraldOnlineDot)
            )
        }
    }
}

@Composable
private fun MonogramInitials(
    name: String,
    size: Dp
) {
    val fontSize = (size.value * 0.36f).coerceIn(11f, 26f).sp
    Text(
        text = ChatSchemaConstants.initialsFor(name),
        style = MaterialTheme.typography.titleSmall.copy(
            fontFamily = DisplayFontFamily,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp
        ),
        color = Color(0xFFFFFAF1),
        maxLines = 1
    )
}

/**
 * Backwards-compatible wrapper delegating cleanly to squircle MorganAvatar across all screens.
 */
@Composable
fun UserAvatar(
    name: String,
    photoUrl: String,
    size: Dp = 44.dp,
    isGroup: Boolean = false,
    isOnline: Boolean = false,
    hasGradientRing: Boolean = false,
    modifier: Modifier = Modifier
) {
    MorganAvatar(
        name = name,
        photoUrl = photoUrl,
        size = size,
        seed = name,
        isGroup = isGroup,
        isOnline = isOnline,
        hasGradientRing = hasGradientRing,
        modifier = modifier
    )
}
