package com.example.ui.components

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Shared Coil ImageLoader configured with:
 * - 25% of available app RAM for instant memory-cached avatars & photos
 * - 200 MB persistent disk cache (`morgan_img_cache`) with `respectCacheHeaders(false)`
 *   so avatars, chat photos, and GIFs never re-download across restarts or tab switches
 * - Native animated GIF decoding (ImageDecoderDecoder on API 28+, GifDecoder on API 26-27)
 */
object MorganGifImageLoader {
    private const val DISK_CACHE_MAX_BYTES = 200L * 1024L * 1024L

    @Volatile
    private var cachedLoader: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        cachedLoader?.let { return it }
        return synchronized(this) {
            cachedLoader?.let { return@synchronized it }
            val appCtx = context.applicationContext
            ImageLoader.Builder(appCtx)
                .memoryCache {
                    MemoryCache.Builder(appCtx)
                        .maxSizePercent(0.25)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(appCtx.cacheDir.resolve("morgan_img_cache"))
                        .maxSizeBytes(DISK_CACHE_MAX_BYTES)
                        .build()
                }
                .respectCacheHeaders(false)
                .components {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        add(ImageDecoderDecoder.Factory())
                    } else {
                        add(GifDecoder.Factory())
                    }
                }
                .crossfade(150)
                .build()
                .also { cachedLoader = it }
        }
    }
}

@Composable
fun rememberMorganGifImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) { MorganGifImageLoader.get(context) }
}
