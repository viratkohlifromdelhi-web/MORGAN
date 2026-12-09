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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.ChatSchemaConstants
import com.example.ui.theme.MorganDesign
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.OnlinePresenceGreen
import kotlin.math.abs

private val MonogramGradients: List<List<Color>> = listOf(
    listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)), // Violet -> Pink
    listOf(Color(0xFF0EA5E9), Color(0xFF6366F1)), // Sky -> Indigo
    listOf(Color(0xFFF97316), Color(0xFFEF4444)), // Orange -> Coral
    listOf(Color(0xFF10B981), Color(0xFF0D9488)), // Emerald -> Teal
    listOf(Color(0xFFEC4899), Color(0xFFF59E0B)), // Pink -> Amber
    listOf(Color(0xFF3B82F6), Color(0xFF06B6D4)), // Blue -> Cyan
    listOf(Color(0xFFA855F7), Color(0xFF6366F1)), // Purple -> Indigo
    listOf(Color(0xFFE11D48), Color(0xFFF97316))  // Rose -> Orange
)

/**
 * Deterministic gradient pair for a user handle/name so monogram avatars stay consistent everywhere.
 */
fun avatarGradientForSeed(seed: String): List<Color> {
    val clean = seed.trim().lowercase()
    if (clean.isEmpty()) return MonogramGradients.first()
    var hash = 0
    for (ch in clean) {
        hash = 31 * hash + ch.code
    }
    return MonogramGradients[abs(hash) % MonogramGradients.size]
}

/**
 * Smart Avatar component:
 * - Loads photoUrl with Coil crossfade + ContentScale.Crop.
 * - Renders a deterministic vibrant gradient circle with bold 1-2 letter initials when no photo exists or on load error.
 * - Optional crisp bordered green online dot and selective signature gradient ring.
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
    val chatColors = MorganThemeDefaults.chatColors
    val gradientColors = remember(seed, name) { avatarGradientForSeed(seed.ifBlank { name }) }
    val gradientBrush = remember(gradientColors) { Brush.linearGradient(gradientColors) }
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
                            .clip(CircleShape)
                            .border(width = 2.dp, brush = chatColors.ctaGradientBrush, shape = CircleShape)
                            .padding(3.dp)
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape)
                .background(gradientBrush)
                .border(width = 1.dp, color = MorganDesign.hairlineColor(), shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                isGroup -> {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = "$name group avatar",
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.50f)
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
                            .clip(CircleShape),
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
                    .offset(x = 1.dp, y = 1.dp)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(OnlinePresenceGreen)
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
            fontWeight = FontWeight.ExtraBold
        ),
        color = Color.White,
        maxLines = 1
    )
}

/**
 * Backwards-compatible wrapper delegating cleanly to MorganAvatar across all existing screens.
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
