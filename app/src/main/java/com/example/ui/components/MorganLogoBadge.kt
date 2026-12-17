package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.example.R

private val MorganLauncherBackdrop = Color(0xFF161210)

/**
 * Renders Morgan's actual adaptive app launcher icon (`R.mipmap.ic_launcher`) in full fidelity
 * with zero color-filter or monochrome tint overrides.
 */
@Composable
fun MorganLogoBadge(
    size: Dp = 20.dp,
    cornerRadius: Dp = 6.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = with(density) { (size * 2.5f).roundToPx().coerceIn(48, 256) }

    val launcherBitmap = remember(context, targetPx) {
        runCatching {
            ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
                ?.toBitmap(
                    width = targetPx,
                    height = targetPx,
                    config = Bitmap.Config.ARGB_8888
                )
                ?.asImageBitmap()
        }.getOrNull()
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MorganLauncherBackdrop)
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), shape)
            .semantics { contentDescription = "Morgan logo" },
        contentAlignment = Alignment.Center
    ) {
        if (launcherBitmap != null) {
            Image(
                bitmap = launcherBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.ic_morgan_bg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = null,
                modifier = Modifier.fillMaxSize()
            )
            Image(
                painter = painterResource(id = R.drawable.ic_morgan_fg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = null,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
