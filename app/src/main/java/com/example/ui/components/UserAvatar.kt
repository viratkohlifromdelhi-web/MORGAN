package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.ChatSchemaConstants

@Composable
fun UserAvatar(
    name: String,
    photoUrl: String,
    size: Dp = 44.dp,
    isGroup: Boolean = false,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isGroup) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = if (isGroup) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .border(width = 1.dp, color = borderColor, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (isGroup) {
            Icon(
                imageVector = Icons.Rounded.Groups,
                contentDescription = "$name group avatar",
                tint = contentColor,
                modifier = Modifier.size(size * 0.52f)
            )
        } else if (photoUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = photoUrl,
                contentDescription = "$name profile picture",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape),
                loading = {
                    AvatarInitials(name = name, size = size, tint = contentColor)
                },
                error = {
                    AvatarInitials(name = name, size = size, tint = contentColor)
                }
            )
        } else {
            AvatarInitials(name = name, size = size, tint = contentColor)
        }
    }
}

@Composable
private fun AvatarInitials(
    name: String,
    size: Dp,
    tint: androidx.compose.ui.graphics.Color
) {
    val fontSize = (size.value * 0.36f).coerceIn(11f, 24f).sp
    Text(
        text = ChatSchemaConstants.initialsFor(name),
        style = MaterialTheme.typography.titleSmall.copy(
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold
        ),
        color = tint
    )
}
