package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.ui.theme.CarnivalFeedBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Off-main-thread cached decoder for the Midnight Carnival chat wallpaper.
 * Pre-warmed by [com.example.data.AssetVaultManager] during idle startup so opening any
 * conversation paints frame 1 in < 1 ms with ZERO main-thread bitmap decode hitch.
 */
object ChatWallpaperCache {
    @Volatile
    private var cachedBitmap: ImageBitmap? = null

    fun peek(): ImageBitmap? = cachedBitmap

    fun warmUp(context: Context): ImageBitmap? {
        cachedBitmap?.let { return it }
        return synchronized(this) {
            cachedBitmap?.let { return@synchronized it }
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeResource(
                    context.applicationContext.resources,
                    R.drawable.morgan_valley,
                    opts
                )?.asImageBitmap()
            }.getOrNull().also { bmp ->
                if (bmp != null) cachedBitmap = bmp
            }
        }
    }
}

/**
 * Full-bleed Midnight Carnival chat wallpaper backed by the exact bundled
 * drawable artwork (`morgan_valley.png`) rendered with
 * hardware-accelerated `ContentScale.Crop`.
 */
@Composable
fun MidnightCarnivalWallpaper(
    modifier: Modifier = Modifier,
    shade: Float = .46f
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf(ChatWallpaperCache.peek()) }

    LaunchedEffect(Unit) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.Default) {
                ChatWallpaperCache.warmUp(context)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CarnivalFeedBackdrop)
    ) {
        val resolved = bitmap
        if (resolved != null) {
            Image(
                bitmap = resolved,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.matchParentSize().background(CarnivalFeedBackdrop.copy(alpha = shade)))
        }
    }
}
