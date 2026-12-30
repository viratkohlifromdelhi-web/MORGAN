package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import kotlin.math.roundToInt

/**
 * Shared stable cache-key and explicit downsampled request builder used by BOTH
 * UI composables (`MorganCachedImage`, `MorganAvatar`, `WhatsAppMediaGrid`) and
 * background pre-warmers (`AppPreloader`) so warmed avatars & thumbnails hit Coil's
 * MemoryCache and DiskCache on Frame 0 with zero re-decoding or full-res GC churn.
 */
object MorganImageRequests {
    const val AVATAR_SMALL_PX = 120
    const val AVATAR_MEDIUM_PX = 192
    const val AVATAR_LARGE_PX = 288
    const val CHAT_THUMB_MAX_PX = 540

    /**
     * Quantizes avatar pixel sizes into 3 clean cache buckets (`120px`, `192px`, `288px`)
     * so pre-warmed avatars in `AppPreloader` match the exact `memoryCacheKey` requested
     * by `MorganAvatar` across Chat List, Active Friends Rail, Conversation Header, and Profiles.
     */
    fun avatarBucketPx(targetSizeDp: Dp): Int = when {
        targetSizeDp.value <= 44f -> AVATAR_SMALL_PX
        targetSizeDp.value <= 64f -> AVATAR_MEDIUM_PX
        else -> AVATAR_LARGE_PX
    }

    /**
     * Produces a deterministic cache key that preserves the immutable path and explicit version
     * parameters (`v`, `version`, `updated`, `rev`) while stripping volatile signed query tokens
     * (`token=`, `sig=`, `signature=`, `expires=`, `x-amz-*`, etc.).
     */
    fun stableCacheKey(rawUrl: String, bucketTag: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val normalized = runCatching {
            val uri = Uri.parse(trimmed)
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme == "http" || scheme == "https") {
                val retained = uri.encodedQuery.orEmpty().split('&').filter { pair ->
                    val name = Uri.decode(pair.substringBefore('=')).lowercase()
                    pair.isNotBlank() && name !in setOf("token", "signature", "expires", "access_token") &&
                        !name.startsWith("x-amz-") && !name.startsWith("x-goog-")
                }
                uri.buildUpon().fragment(null).encodedQuery(retained.joinToString("&").ifBlank { null }).build().toString()
            } else {
                trimmed
            }
        }.getOrDefault(trimmed.substringBefore('?'))
        return "${bucketTag}_$normalized"
    }

    fun buildRequest(
        context: Context,
        url: String,
        targetSizePx: Int,
        bucketTag: String,
        enableVideoFrameDecoder: Boolean = false,
        placeholderMemoryCacheKey: String? = null,
        scale: Scale = Scale.FILL
    ): ImageRequest {
        val safePx = targetSizePx.coerceIn(48, 1440)
        val cacheKey = stableCacheKey(url, bucketTag)
        return ImageRequest.Builder(context)
            .data(url)
            .size(safePx, safePx)
            .scale(scale)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .crossfade(false)
            .apply {
                if (!placeholderMemoryCacheKey.isNullOrBlank()) {
                    placeholderMemoryCacheKey(placeholderMemoryCacheKey)
                }
                if (enableVideoFrameDecoder) {
                    decoderFactory(VideoFrameDecoder.Factory())
                }
            }
            .build()
    }

    fun buildAvatarRequest(
        context: Context,
        url: String,
        bucketPx: Int = AVATAR_MEDIUM_PX
    ): ImageRequest = buildRequest(
        context = context,
        url = url,
        targetSizePx = bucketPx,
        bucketTag = "av$bucketPx"
    )

    fun buildChatThumbnailRequest(
        context: Context,
        url: String,
        maxPx: Int = CHAT_THUMB_MAX_PX,
        enableVideoFrameDecoder: Boolean = false
    ): ImageRequest = buildRequest(
        context = context,
        url = url,
        targetSizePx = maxPx,
        bucketTag = "th$maxPx",
        enableVideoFrameDecoder = enableVideoFrameDecoder
    )
}

/**
 * High-performance cached image composable that avoids `SubcomposeAsyncImage` subcomposition
 * overhead, enforces explicit pixel downsampling (`targetSizeDp` / `maxPxCap`), binds stable
 * memory & disk cache keys, and renders cached frames immediately without crossfade delay.
 */
@Composable
fun MorganCachedImage(
    url: String,
    targetSizeDp: Dp,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxPxCap: Int = MorganImageRequests.CHAT_THUMB_MAX_PX,
    useAvatarBuckets: Boolean = false,
    enableVideoFrameDecoder: Boolean = false,
    fallbackUrl: String = "",
    fallback: (@Composable BoxScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = remember(targetSizeDp, density.density, maxPxCap, useAvatarBuckets) {
        if (useAvatarBuckets) {
            MorganImageRequests.avatarBucketPx(targetSizeDp)
        } else {
            with(density) { targetSizeDp.toPx().roundToInt() }.coerceIn(64, maxPxCap)
        }
    }
    val bucketTag = remember(targetPx, useAvatarBuckets) {
        if (useAvatarBuckets) "av$targetPx" else "th$targetPx"
    }
    val imageLoader = rememberMorganGifImageLoader()

    var usedFallback by remember(url, fallbackUrl) { mutableStateOf(false) }
    val activeUrl = if (usedFallback && fallbackUrl.isNotBlank()) fallbackUrl else url
    var loadFailed by remember(activeUrl, bucketTag, enableVideoFrameDecoder) { mutableStateOf(false) }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (fallback != null && (loadFailed || activeUrl.isBlank())) {
            fallback()
        }
        if (activeUrl.isNotBlank()) {
            val placeholderKey = remember(activeUrl, targetPx, useAvatarBuckets) {
                if (useAvatarBuckets && targetPx > MorganImageRequests.AVATAR_MEDIUM_PX) {
                    MorganImageRequests.stableCacheKey(activeUrl, "av${MorganImageRequests.AVATAR_MEDIUM_PX}")
                } else {
                    null
                }
            }
            val request = remember(activeUrl, targetPx, bucketTag, enableVideoFrameDecoder, placeholderKey) {
                MorganImageRequests.buildRequest(
                    context = context,
                    url = activeUrl,
                    targetSizePx = targetPx,
                    bucketTag = bucketTag,
                    enableVideoFrameDecoder = enableVideoFrameDecoder,
                    placeholderMemoryCacheKey = placeholderKey
                )
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onSuccess = { loadFailed = false },
                onError = {
                    if (!usedFallback && fallbackUrl.isNotBlank() && fallbackUrl != url) {
                        usedFallback = true
                    } else {
                        loadFailed = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
