package com.example.ui.components

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageResult
import coil.request.SuccessResult
import coil.transition.CrossfadeTransition
import coil.transition.Transition
import coil.transition.TransitionTarget
import java.io.File

/**
 * Shared Coil ImageLoader configured for an install-once, low-data offline experience:
 * - 15% of available app RAM for fast memory-cached avatars & photos without OOM pressure
 * - 250 MB permanent disk cache in `context.filesDir/morgan_media_cache` (survives OS cache sweeps!)
 * - `respectCacheHeaders(false)` + `CachePolicy.ENABLED` so cached avatars & chat photos load straight
 *   from disk without network revalidation
 * - 0 ms instant paint for Memory & Disk hits; crisp 100 ms crossfade ONLY for fresh Network fetches
 * - Native animated GIF decoding (ImageDecoderDecoder on API 28+, GifDecoder on API 26-27)
 */
object MorganGifImageLoader {
    private const val DISK_CACHE_MAX_BYTES = 250L * 1024L * 1024L
    const val PERSISTENT_CACHE_DIR_NAME = "morgan_media_cache"
    private const val LEGACY_CACHE_DIR_NAME = "morgan_img_cache"

    @Volatile
    private var cachedLoader: ImageLoader? = null

    /**
     * Paints memory AND disk cache hits instantly (0 ms) with zero fade flash, while keeping a
     * subtle 100 ms crossfade for fresh network downloads.
     */
    private class NetworkOnlyCrossfadeFactory(
        private val durationMillis: Int = 100
    ) : Transition.Factory {
        override fun create(target: TransitionTarget, result: ImageResult): Transition {
            if (result !is SuccessResult) return Transition.Factory.NONE.create(target, result)
            if (result.drawable is android.graphics.drawable.Animatable) {
                return Transition.Factory.NONE.create(target, result)
            }
            return if (result.dataSource == DataSource.NETWORK) {
                CrossfadeTransition(target, result, durationMillis = durationMillis, preferExactIntrinsicSize = false)
            } else {
                Transition.Factory.NONE.create(target, result)
            }
        }
    }

    fun cacheDirectory(context: Context): File =
        File(context.applicationContext.filesDir, PERSISTENT_CACHE_DIR_NAME)

    fun get(context: Context): ImageLoader {
        cachedLoader?.let { return it }
        return synchronized(this) {
            cachedLoader?.let { return@synchronized it }
            val appCtx = context.applicationContext
            ImageLoader.Builder(appCtx)
                .memoryCache {
                    MemoryCache.Builder(appCtx)
                        .maxSizePercent(0.15)
                        .build()
                }
                .diskCache {
                    // Invoked lazily by Coil on Dispatchers.IO when the first image hits disk — never on Main thread.
                    runCatching {
                        val legacy = File(appCtx.cacheDir, LEGACY_CACHE_DIR_NAME)
                        if (legacy.exists()) legacy.deleteRecursively()
                    }
                    val persistentDir = cacheDirectory(appCtx).apply { if (!exists()) mkdirs() }
                    DiskCache.Builder()
                        .directory(persistentDir)
                        .maxSizeBytes(DISK_CACHE_MAX_BYTES)
                        .build()
                }
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .respectCacheHeaders(false)
                .transitionFactory(NetworkOnlyCrossfadeFactory(durationMillis = 100))
                .components {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        add(ImageDecoderDecoder.Factory())
                    } else {
                        add(GifDecoder.Factory())
                    }
                }
                .build()
                .also { cachedLoader = it }
        }
    }

    fun diskCacheSizeBytes(context: Context): Long = runCatching {
        val dir = cacheDirectory(context)
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    fun clearTempDiskAndMemoryCache(context: Context) {
        runCatching {
            cachedLoader?.memoryCache?.clear()
            cachedLoader?.diskCache?.clear()
            val legacy = File(context.applicationContext.cacheDir, LEGACY_CACHE_DIR_NAME)
            if (legacy.exists()) legacy.deleteRecursively()
        }
    }
}

@Composable
fun rememberMorganGifImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) { MorganGifImageLoader.get(context) }
}
