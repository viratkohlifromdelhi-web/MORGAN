package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

/**
 * Renders Morgan's actual installed Android launcher icon via [PackageManager.getApplicationIcon]
 * so Adaptive Icons render cleanly in full color with zero tint overrides.
 */
@Composable
fun MorganLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    cornerRadius: Dp = 6.dp
) {
    val context = LocalContext.current
    val appIconBitmap = remember(context) {
        runCatching {
            context.packageManager
                .getApplicationIcon(context.applicationInfo)
                .toBitmap(width = 128, height = 128)
                .asImageBitmap()
        }.getOrNull()
    }

    if (appIconBitmap != null) {
        val shape = RoundedCornerShape(cornerRadius)
        Image(
            bitmap = appIconBitmap,
            contentDescription = "Morgan",
            contentScale = ContentScale.Crop,
            colorFilter = null,
            modifier = modifier
                .size(size)
                .clip(shape)
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
        )
    }
}
