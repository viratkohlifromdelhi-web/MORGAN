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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.ChatSchemaConstants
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
    return EditorialEarthAvatarColors[abs(hash) % EditorialEarthAvatarColors.size]
}

fun avatarGradientForSeed(seed: String): List<Color> {
    val base = avatarColorForSeed(seed)
    return listOf(base, base)
}

/**
 * Editorial Squircle Avatar (`RoundedCornerShape(34%)`) with Coil crossfade, warm earth-toned
 * fallback monogram initials, optional sage online dot with canvas cutout, and optional accent ring.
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
    val context = LocalContext.current
    val colors = MorganTheme.colors
    val avatarFill = remember(seed, name) { avatarColorForSeed(seed.ifBlank { name }) }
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
                .background(avatarFill),
            contentAlignment = Alignment.Center
        ) {
            when {
                isGroup -> {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = "$name group avatar",
                        tint = EspressoOnPrimary,
                        modifier = Modifier.size(size * 0.48f)
                    )
                }

                photoUrl.isNotBlank() -> {
                    val request = remember(photoUrl) {
                        ImageRequest.Builder(context)
                            .data(photoUrl)
                            .crossfade(true)
                            .build()
                    }
                    SubcomposeAsyncImage(
                        model = request,
                        contentDescription = "$name profile picture",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(MorganSquircleShape),
                        loading = {
                            MonogramInitials(name = name, size = size)
                        },
                        error = {
                            MonogramInitials(name = name, size = size)
                        }
                    )
                }

                else -> {
                    MonogramInitials(name = name, size = size)
                }
            }
        }

        if (isOnline && !isGroup) {
            val dotSize = (size * 0.27f).coerceIn(10.dp, 15.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(colors.canvas)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.secondary)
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
            fontSize = fontSize,
            fontWeight = FontWeight.Bold
        ),
        color = EspressoOnPrimary,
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
