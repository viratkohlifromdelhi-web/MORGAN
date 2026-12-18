package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Real animated GIF repository powered by the configured GIPHY API key (`BuildConfig.GIPHY_API_KEY`).
 * - Fetches Trending GIFs, live debounced Search GIFs, and Category quick-chip queries on [Dispatchers.IO].
 * - Caches results in memory for 5 minutes so reopening the sheet or switching categories is instant.
 * - Parses lightweight `previewUrl` (for fast 2-column grid scrolling), `url` (medium animated GIF
 *   for sending in chat), and intrinsic `width`/`height` for aspect-ratio-preserving bubbles.
 */
class GifRepository(
    private val httpClient: OkHttpClient = sharedClient
) {
    private data class CacheEntry(
        val items: List<GifItem>,
        val cachedAtMs: Long
    )

    private val apiKey: String
        get() = BuildConfig.GIPHY_API_KEY.trim().let { raw ->
            if (raw.isBlank() ||
                raw.equals(PLACEHOLDER_KEY, ignoreCase = true) ||
                raw.startsWith("YOUR_", ignoreCase = true) ||
                raw.startsWith("PASTE_", ignoreCase = true)
            ) {
                ""
            } else {
                raw
            }
        }

    val isConfigured: Boolean
        get() = apiKey.isNotBlank()

    fun getCached(cacheKey: String): List<GifItem>? {
        val normalized = normalizeCacheKey(cacheKey)
        val entry = memoryCache[normalized] ?: return null
        val age = System.currentTimeMillis() - entry.cachedAtMs
        return if (age in 0L..CACHE_TTL_MS) entry.items else null
    }

    suspend fun fetchTrending(forceRefresh: Boolean = false): Result<List<GifItem>> {
        val key = apiKey
        if (key.isBlank()) {
            return Result.failure(
                IllegalStateException("GIPHY_API_KEY is not configured. Add it in AI Studio Secrets or switch to Stickers.")
            )
        }
        val cacheKey = CACHE_KEY_TRENDING
        if (!forceRefresh) {
            getCached(cacheKey)?.let { return Result.success(it) }
        }
        val encodedKey = URLEncoder.encode(key, "UTF-8")
        val endpoint = "$GIPHY_BASE_URL/trending?api_key=$encodedKey&limit=$DEFAULT_LIMIT&rating=pg-13&bundle=messaging_non_clips"
        return executeGiphyRequest(endpoint, cacheKey)
    }

    suspend fun searchGifs(query: String, forceRefresh: Boolean = false): Result<List<GifItem>> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return fetchTrending(forceRefresh = forceRefresh)
        }
        val key = apiKey
        if (key.isBlank()) {
            return Result.failure(
                IllegalStateException("GIPHY_API_KEY is not configured. Add it in AI Studio Secrets or switch to Stickers.")
            )
        }
        val cacheKey = normalizeCacheKey("q:$trimmed")
        if (!forceRefresh) {
            getCached(cacheKey)?.let { return Result.success(it) }
        }
        val encodedKey = URLEncoder.encode(key, "UTF-8")
        val encodedQuery = URLEncoder.encode(trimmed, "UTF-8")
        val endpoint = "$GIPHY_BASE_URL/search?api_key=$encodedKey&q=$encodedQuery&limit=$DEFAULT_LIMIT&rating=pg-13&lang=en&bundle=messaging_non_clips"
        return executeGiphyRequest(endpoint, cacheKey)
    }

    suspend fun fetchByCategory(category: String, forceRefresh: Boolean = false): Result<List<GifItem>> {
        val clean = category.trim()
        if (clean.isBlank() || clean.equals(CATEGORY_TRENDING, ignoreCase = true)) {
            return fetchTrending(forceRefresh = forceRefresh)
        }
        val mappedQuery = when (clean.lowercase()) {
            "reactions" -> "reaction"
            "funny" -> "funny"
            "gaming" -> "gaming gg"
            "love" -> "love heart"
            else -> clean
        }
        return searchGifs(mappedQuery, forceRefresh = forceRefresh)
    }

    private suspend fun executeGiphyRequest(
        endpoint: String,
        cacheKey: String
    ): Result<List<GifItem>> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(endpoint)
                .get()
                .addHeader("Accept", "application/json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val reason = when (resp.code) {
                        401, 403 -> "GIF API key was rejected (${resp.code}). Verify GIPHY_API_KEY."
                        429 -> "GIF rate limit reached. Try again in a moment."
                        else -> "Couldn't load GIFs (HTTP ${resp.code})."
                    }
                    Log.w(TAG, "GIPHY request failed (${resp.code}): ${rawBody.take(180)}")
                    return@withContext Result.failure(IllegalStateException(reason))
                }

                val parsed = parseGiphyResponse(rawBody)
                if (parsed.isNotEmpty()) {
                    memoryCache[normalizeCacheKey(cacheKey)] = CacheEntry(
                        items = parsed,
                        cachedAtMs = System.currentTimeMillis()
                    )
                }
                Result.success(parsed)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (err: Exception) {
            Log.w(TAG, "GIPHY request error: ${err.message}")
            Result.failure(
                IllegalStateException("Network unavailable. Check your connection and retry.")
            )
        }
    }

    private fun parseGiphyResponse(rawJson: String): List<GifItem> {
        if (rawJson.isBlank()) return emptyList()
        val root = JSONObject(rawJson)
        val data = root.optJSONArray("data") ?: return emptyList()
        val out = ArrayList<GifItem>(data.length())
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isBlank()) continue
            val title = obj.optString("title").trim().ifBlank { "GIF" }
            val images = obj.optJSONObject("images") ?: continue

            val previewObj = images.optJSONObject("fixed_width")
                ?.takeIf { it.optString("url").startsWith("http") }
                ?: images.optJSONObject("fixed_width_downsampled")
                    ?.takeIf { it.optString("url").startsWith("http") }
                ?: images.optJSONObject("downsized_medium")
                    ?.takeIf { it.optString("url").startsWith("http") }
                ?: images.optJSONObject("downsized")
                    ?.takeIf { it.optString("url").startsWith("http") }

            val fullObj = images.optJSONObject("downsized_medium")
                ?.takeIf { it.optString("url").startsWith("http") }
                ?: images.optJSONObject("fixed_width")
                    ?.takeIf { it.optString("url").startsWith("http") }
                ?: images.optJSONObject("downsized")
                    ?.takeIf { it.optString("url").startsWith("http") }
                ?: images.optJSONObject("original")
                    ?.takeIf { it.optString("url").startsWith("http") }
                ?: previewObj

            val fullUrl = fullObj?.optString("url")?.trim().orEmpty()
            val previewUrl = previewObj?.optString("url")?.trim().orEmpty().ifBlank { fullUrl }
            if (!fullUrl.startsWith("http")) continue

            val width = fullObj?.optString("width")?.toIntOrNull()
                ?: previewObj?.optString("width")?.toIntOrNull()
                ?: 240
            val height = fullObj?.optString("height")?.toIntOrNull()
                ?: previewObj?.optString("height")?.toIntOrNull()
                ?: 200

            out.add(
                GifItem(
                    id = id,
                    title = title,
                    url = fullUrl,
                    previewUrl = previewUrl,
                    width = width.coerceAtLeast(1),
                    height = height.coerceAtLeast(1)
                )
            )
        }
        return out
    }

    private fun normalizeCacheKey(raw: String): String = raw.trim().lowercase()

    companion object {
        private const val TAG = "GifRepository"
        private const val GIPHY_BASE_URL = "https://api.giphy.com/v1/gifs"
        private const val PLACEHOLDER_KEY = "YOUR_GIPHY_API_KEY"
        private const val DEFAULT_LIMIT = 30
        private const val CACHE_TTL_MS = 5L * 60L * 1000L
        private const val CACHE_KEY_TRENDING = "__trending__"

        const val CATEGORY_TRENDING = "Trending"
        val QUICK_CATEGORIES = listOf(
            "Trending",
            "Reactions",
            "Funny",
            "Gaming",
            "Love"
        )

        private val memoryCache = ConcurrentHashMap<String, CacheEntry>()

        private val sharedClient: OkHttpClient by lazy {
            MorganHttpClient.base.newBuilder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
