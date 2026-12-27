package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class DjSourceType(val wireValue: String) {
    VAULT("vault"),
    RADIO("RADIO"),
    AUDIUS("AUDIUS");

    companion object {
        fun fromWire(value: String?): DjSourceType = when {
            value.equals("vault", ignoreCase = true) -> VAULT
            value.equals("AUDIUS", ignoreCase = true) -> AUDIUS
            else -> RADIO
        }
    }
}

enum class DjPlaybackStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    FAILED
}

data class DjTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String = "",
    val streamUrl: String,
    val sourceType: DjSourceType,
    val durationSec: Int = 0,
    val tags: String = "",
    val storageProvider: String = "",
    val storagePath: String = "",
    val fileExtension: String = "mp3",
    val mimeType: String = "audio/mpeg",
    val bitrateKbps: Int = 0
) {
    val isRadio: Boolean
        get() = sourceType == DjSourceType.RADIO
}

data class RoomDjState(
    val channelId: String = "",
    val trackId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val sourceType: DjSourceType = DjSourceType.RADIO,
    val djUid: String = "",
    val djUsername: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val volume: Int = 40,
    val updatedAt: Long = 0L,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val positionUpdatedAt: Long = 0L,
    val seekSeq: Long = 0L,
    val volumeUpdatedBy: String = "",
    val volumeUpdatedAt: Long = 0L,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val isRoomSynced: Boolean = true,
    val fileExtension: String = "mp3",
    val storageProvider: String = "",
    val storagePath: String = ""
) {
    val isActive: Boolean
        get() = title.isNotBlank() && (isPlaying || isBuffering || trackId.isNotBlank())

    val volumeFloat: Float
        get() = (volume.coerceIn(0, 100) / 100f)

    fun estimatedPositionMs(serverNowMs: Long): Long {
        val base = positionMs.coerceAtLeast(0L)
        val raw = if (isPlaying && !isBuffering && positionUpdatedAt > 0L && serverNowMs > positionUpdatedAt) {
            base + (serverNowMs - positionUpdatedAt).coerceAtLeast(0L)
        } else {
            base
        }
        return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw
    }

    fun toDjTrack(): DjTrack = DjTrack(
        id = trackId,
        title = title,
        subtitle = subtitle,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        sourceType = sourceType,
        durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else 0,
        tags = if (sourceType == DjSourceType.VAULT) "Community Vault" else "",
        storageProvider = storageProvider,
        storagePath = storagePath,
        fileExtension = fileExtension.ifBlank { "mp3" }
    )
}

data class LocalDjControlState(
    val activeTrack: DjTrack? = null,
    val activeChannelId: String? = null,
    val status: DjPlaybackStatus = DjPlaybackStatus.IDLE,
    val musicVolume: Int = 40,
    val localMuted: Boolean = false,
    val errorMessage: String? = null,
    val toastMessage: String? = null
) {
    val isBroadcasting: Boolean
        get() = activeTrack != null && (
            status == DjPlaybackStatus.BUFFERING ||
                status == DjPlaybackStatus.PLAYING ||
                status == DjPlaybackStatus.PAUSED
            )
}

/**
 * Free, API-key-free online music & live radio catalog for Morgan's Agora Room DJ.
 *
 * - Live Radio: Radio Browser API (primary `de1.api.radio-browser.info`, fallback `fr1.api.radio-browser.info`).
 * - On-Demand Tracks: Audius Public API (`https://discoveryprovider.audius.co/v1` with `app_name=Morgan`).
 * - Zero local file pickers, zero storage permissions, 5-minute in-memory TTL cache per category/query.
 */
object RoomDjRepository {
    private const val TAG = "RoomDjRepository"
    private const val CACHE_TTL_MS = 5L * 60L * 1000L
    private const val RADIO_USER_AGENT = "MorganAndroid/1.0"
    private const val AUDIUS_APP_NAME = "Morgan"

    private val RADIO_HOSTS = listOf(
        "https://de1.api.radio-browser.info/json/stations/search",
        "https://fr1.api.radio-browser.info/json/stations/search",
        "https://nl1.api.radio-browser.info/json/stations/search",
        "https://at1.api.radio-browser.info/json/stations/search",
        "https://all.api.radio-browser.info/json/stations/search"
    )

    private val AUDIUS_HOSTS = listOf(
        "https://api.audius.co/v1",
        "https://discoveryprovider.audius.co/v1",
        "https://discoveryprovider2.audius.co/v1"
    )

    data class DjMoodChip(
        val label: String,
        val apiValue: String
    )

    val RADIO_MOOD_CHIPS = listOf(
        DjMoodChip("Bollywood", "bollywood"),
        DjMoodChip("Lo-Fi", "lofi"),
        DjMoodChip("Hindi", "hindi"),
        DjMoodChip("Punjabi", "punjabi"),
        DjMoodChip("Chill", "chill"),
        DjMoodChip("Gaming", "gaming"),
        DjMoodChip("Pop", "pop")
    )

    val AUDIUS_MOOD_CHIPS = listOf(
        DjMoodChip("Trending", ""),
        DjMoodChip("Lo-Fi", "Lo-Fi"),
        DjMoodChip("Electronic", "Electronic"),
        DjMoodChip("Hip-Hop", "Hip-Hop/Rap"),
        DjMoodChip("Chill", "Ambient")
    )

    private data class CacheEntry(
        val fetchedAtMs: Long,
        val tracks: List<DjTrack>
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val httpClient: OkHttpClient by lazy {
        MorganHttpClient.base.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val noRedirectHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    internal fun isPlaylistStreamUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').trim().lowercase()
        return path.endsWith(".m3u8") ||
            path.endsWith(".pls") ||
            path.endsWith(".m3u") ||
            path.endsWith(".asx") ||
            path.endsWith(".xspf")
    }

    internal fun cacheFileNameForTrack(track: DjTrack): String = when (track.sourceType) {
        DjSourceType.VAULT -> SharedMusicRepository.cacheFileName(track.id, track.fileExtension)
        DjSourceType.AUDIUS -> {
            val safeId = track.id.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
            "audius_${safeId}.mp3"
        }
        DjSourceType.RADIO -> ""
    }

    /**
     * Resolves HTTP 301/302/303/307/308 redirects (such as Audius `/v1/tracks/{id}/stream` and
     * Radio Browser redirectors) by following `Location` headers hop-by-hop without opening or
     * consuming the live media body. This avoids tripping single-connection limits on Icecast/
     * Shoutcast radio servers while keeping direct HTTPS Vault MP3 URLs zero-overhead.
     */
    suspend fun resolvePlayableStreamUrl(
        rawUrl: String,
        sourceType: DjSourceType? = null
    ): String = withContext(Dispatchers.IO) {
        val clean = rawUrl.trim()
        if (!clean.startsWith("http://", ignoreCase = true) &&
            !clean.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext clean
        }
        if (sourceType == DjSourceType.VAULT) {
            return@withContext clean
        }

        val visited = HashSet<String>()
        var current = clean
        for (hop in 0 until 5) {
            if (!visited.add(current)) break
            val nextLocation = runCatching {
                val parsed = current.toHttpUrlOrNull() ?: return@runCatching null
                val headReq = Request.Builder()
                    .url(parsed)
                    .header("User-Agent", RADIO_USER_AGENT)
                    .header("Accept", "*/*")
                    .header("Icy-MetaData", "0")
                    .head()
                    .build()
                noRedirectHttpClient.newCall(headReq).execute().use { resp ->
                    if (resp.code in setOf(301, 302, 303, 307, 308)) {
                        val loc = resp.header("Location")?.trim().orEmpty()
                        return@runCatching if (loc.isNotBlank()) parsed.resolve(loc)?.toString() else null
                    }
                    // If server rejects HEAD, fall back once to Range GET solely to inspect 3xx Location.
                    if (resp.code in setOf(400, 403, 405, 501)) {
                        val getReq = Request.Builder()
                            .url(parsed)
                            .header("User-Agent", RADIO_USER_AGENT)
                            .header("Accept", "*/*")
                            .header("Range", "bytes=0-1")
                            .header("Icy-MetaData", "0")
                            .header("Connection", "close")
                            .get()
                            .build()
                        noRedirectHttpClient.newCall(getReq).execute().use { getResp ->
                            if (getResp.code in setOf(301, 302, 303, 307, 308)) {
                                val loc = getResp.header("Location")?.trim().orEmpty()
                                return@runCatching if (loc.isNotBlank()) parsed.resolve(loc)?.toString() else null
                            }
                        }
                    }
                    null
                }
            }.onFailure { err ->
                Log.d(TAG, "Stream redirect probe skipped for $current: ${err.message}")
            }.getOrNull()

            if (nextLocation.isNullOrBlank()) break
            val isHttp = nextLocation.startsWith("http://", ignoreCase = true) ||
                nextLocation.startsWith("https://", ignoreCase = true)
            if (!isHttp || isPlaylistStreamUrl(nextLocation)) break
            current = nextLocation
        }
        current
    }

    suspend fun fetchRadioStations(
        categoryTag: String = "bollywood",
        searchQuery: String = "",
        forceRefresh: Boolean = false
    ): Result<List<DjTrack>> = withContext(Dispatchers.IO) {
        val trimmedQuery = searchQuery.trim()
        val normalizedTag = categoryTag.trim().lowercase().ifBlank { "bollywood" }
        val cacheKey = if (trimmedQuery.isNotBlank()) {
            "radio:q:${trimmedQuery.lowercase()}"
        } else {
            "radio:tag:$normalizedTag"
        }

        if (!forceRefresh) {
            getCached(cacheKey)?.let { return@withContext Result.success(it) }
        }

        var lastError: Throwable? = null
        for (baseEndpoint in RADIO_HOSTS) {
            val attempt = runCatching {
                val results = if (trimmedQuery.isNotBlank()) {
                    val byName = queryRadioHost(
                        baseEndpoint = baseEndpoint,
                        nameParam = trimmedQuery,
                        tagParam = null
                    )
                    if (byName.size >= 8) {
                        byName
                    } else {
                        val byTag = queryRadioHost(
                            baseEndpoint = baseEndpoint,
                            nameParam = null,
                            tagParam = trimmedQuery.lowercase()
                        )
                        (byName + byTag).distinctBy { it.streamUrl }.take(25)
                    }
                } else {
                    queryRadioHost(
                        baseEndpoint = baseEndpoint,
                        nameParam = null,
                        tagParam = normalizedTag
                    )
                }
                results
            }
            if (attempt.isSuccess) {
                val list = attempt.getOrNull().orEmpty()
                if (list.isNotEmpty() || trimmedQuery.isNotBlank()) {
                    putCached(cacheKey, list)
                    return@withContext Result.success(list)
                }
            } else {
                lastError = attempt.exceptionOrNull()
                Log.w(TAG, "Radio Browser host failed ($baseEndpoint): ${lastError?.message}")
            }
        }

        Result.failure(lastError ?: IllegalStateException("Could not load live radio stations right now."))
    }

    suspend fun fetchAudiusTracks(
        genreChip: String = "",
        searchQuery: String = "",
        forceRefresh: Boolean = false
    ): Result<List<DjTrack>> = withContext(Dispatchers.IO) {
        val trimmedQuery = searchQuery.trim()
        val trimmedGenre = genreChip.trim()
        val cacheKey = if (trimmedQuery.isNotBlank()) {
            "audius:q:${trimmedQuery.lowercase()}"
        } else {
            "audius:genre:${trimmedGenre.lowercase()}"
        }

        if (!forceRefresh) {
            getCached(cacheKey)?.let { return@withContext Result.success(it) }
        }

        var lastError: Throwable? = null
        for (baseHost in AUDIUS_HOSTS) {
            val attempt = runCatching {
                val tracks = if (trimmedQuery.isNotBlank()) {
                    queryAudiusSearch(baseHost, trimmedQuery)
                } else if (trimmedGenre.equals("Lo-Fi", ignoreCase = true) || trimmedGenre.equals("Ambient", ignoreCase = true)) {
                    // Try genre trending first; supplement with search so Chill/Lo-Fi always feel rich.
                    val trending = queryAudiusTrending(baseHost, trimmedGenre)
                    if (trending.size >= 6) {
                        trending
                    } else {
                        val fallbackQuery = if (trimmedGenre.equals("Ambient", ignoreCase = true)) "chill" else "lofi"
                        (trending + queryAudiusSearch(baseHost, fallbackQuery))
                            .distinctBy { it.id }
                            .take(25)
                    }
                } else {
                    queryAudiusTrending(baseHost, trimmedGenre)
                }
                tracks
            }
            if (attempt.isSuccess) {
                val list = attempt.getOrNull().orEmpty()
                if (list.isNotEmpty() || trimmedQuery.isNotBlank()) {
                    putCached(cacheKey, list)
                    return@withContext Result.success(list)
                }
            } else {
                lastError = attempt.exceptionOrNull()
                Log.w(TAG, "Audius host failed ($baseHost): ${lastError?.message}")
            }
        }

        Result.failure(lastError ?: IllegalStateException("Could not load Audius tracks right now."))
    }

    private fun queryRadioHost(
        baseEndpoint: String,
        nameParam: String?,
        tagParam: String?
    ): List<DjTrack> {
        val urlBuilder = baseEndpoint.toHttpUrlOrNull()?.newBuilder()
            ?: error("Invalid Radio Browser URL")
        urlBuilder
            .addQueryParameter("hidebroken", "true")
            .addQueryParameter("lastcheckok", "1")
            .addQueryParameter("order", "clickcount")
            .addQueryParameter("reverse", "true")
            .addQueryParameter("limit", "45")
        if (!nameParam.isNullOrBlank()) {
            urlBuilder.addQueryParameter("name", nameParam)
        }
        if (!tagParam.isNullOrBlank()) {
            urlBuilder.addQueryParameter("tag", tagParam)
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", RADIO_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        val bodyString = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}")
            }
            response.body?.string().orEmpty()
        }
        if (bodyString.isBlank()) return emptyList()

        val jsonArray = JSONArray(bodyString)
        val preferred = mutableListOf<DjTrack>()
        val secondary = mutableListOf<DjTrack>()
        val seenUrls = HashSet<String>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.optJSONObject(i) ?: continue
            val resolvedUrl = obj.optString("url_resolved").trim()
                .ifBlank { obj.optString("url").trim() }
            if (!resolvedUrl.startsWith("https://", ignoreCase = true) &&
                !resolvedUrl.startsWith("http://", ignoreCase = true)
            ) continue
            val isHlsFlag = obj.optInt("hls", 0) == 1
            val lowerUrl = resolvedUrl.lowercase()
            // Skip HLS/playlist wrappers that direct progressive MP3/AAC players & Agora cannot open directly.
            if (isHlsFlag ||
                lowerUrl.contains(".m3u8") ||
                lowerUrl.endsWith(".pls") ||
                lowerUrl.endsWith(".m3u") ||
                lowerUrl.endsWith(".asx") ||
                lowerUrl.endsWith(".xspf")
            ) continue
            if (!seenUrls.add(resolvedUrl)) continue

            val title = obj.optString("name").trim()
                .replace(Regex("\\s+"), " ")
            if (title.isBlank()) continue

            val codec = obj.optString("codec").trim().uppercase()
            if (codec == "HLS" || codec == "UNKNOWN") continue
            val bitrate = obj.optInt("bitrate", 0)
            val country = obj.optString("country").trim()
            val rawTags = obj.optString("tags").trim()
            val cleanTags = rawTags.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString(" · ")
            val subtitleParts = buildList {
                if (country.isNotBlank()) add(country)
                if (cleanTags.isNotBlank()) add(cleanTags)
                else if (codec.isNotBlank()) add(if (bitrate > 0) "$codec ${bitrate}k" else codec)
            }
            val favicon = obj.optString("favicon").trim()
                .takeIf { it.startsWith("https://", ignoreCase = true) }
                .orEmpty()
            val stationId = obj.optString("stationuuid").trim()
                .ifBlank { "radio_${resolvedUrl.hashCode()}" }

            val track = DjTrack(
                id = stationId,
                title = title,
                subtitle = subtitleParts.joinToString(" · ").ifBlank { "Live Radio" },
                artworkUrl = favicon,
                streamUrl = resolvedUrl,
                sourceType = DjSourceType.RADIO,
                durationSec = 0,
                tags = cleanTags
            )

            val isPreferredCodec = codec.contains("MP3") || codec.contains("AAC")
            if (isPreferredCodec) {
                preferred.add(track)
            } else {
                secondary.add(track)
            }
        }

        return (preferred + secondary).take(25)
    }

    private fun queryAudiusTrending(baseHost: String, genre: String): List<DjTrack> {
        val urlBuilder = "$baseHost/tracks/trending".toHttpUrlOrNull()?.newBuilder()
            ?: error("Invalid Audius URL")
        urlBuilder.addQueryParameter("app_name", AUDIUS_APP_NAME)
        if (genre.isNotBlank()) {
            urlBuilder.addQueryParameter("genre", genre)
        }
        return executeAudiusTrackRequest(baseHost, urlBuilder.build().toString())
    }

    private fun queryAudiusSearch(baseHost: String, query: String): List<DjTrack> {
        val urlBuilder = "$baseHost/tracks/search".toHttpUrlOrNull()?.newBuilder()
            ?: error("Invalid Audius URL")
        urlBuilder
            .addQueryParameter("query", query)
            .addQueryParameter("app_name", AUDIUS_APP_NAME)
        return executeAudiusTrackRequest(baseHost, urlBuilder.build().toString())
    }

    private fun executeAudiusTrackRequest(baseHost: String, url: String): List<DjTrack> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", RADIO_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        val bodyString = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}")
            }
            response.body?.string().orEmpty()
        }
        if (bodyString.isBlank()) return emptyList()

        val root = JSONObject(bodyString)
        val data = root.optJSONArray("data") ?: return emptyList()
        val tracks = mutableListOf<DjTrack>()
        val seenIds = HashSet<String>()

        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val isStreamable = if (obj.has("is_streamable")) obj.optBoolean("is_streamable", true) else true
            if (!isStreamable) continue

            val id = obj.optString("id").trim()
            val title = obj.optString("title").trim()
            if (id.isBlank() || title.isBlank() || !seenIds.add(id)) continue

            val userObj = obj.optJSONObject("user")
            val artist = userObj?.optString("name")?.trim()
                ?.ifBlank { userObj.optString("handle").trim() }
                .orEmpty()
                .ifBlank { "Audius Artist" }
            val genre = obj.optString("genre").trim()
            val durationSec = obj.optInt("duration", 0).coerceAtLeast(0)

            val artworkObj = obj.optJSONObject("artwork")
            val artworkUrl = listOf(
                artworkObj?.optString("480x480").orEmpty(),
                artworkObj?.optString("150x150").orEmpty(),
                artworkObj?.optString("1000x1000").orEmpty()
            ).firstOrNull { it.startsWith("https://", ignoreCase = true) }.orEmpty()

            val streamUrl = "$baseHost/tracks/$id/stream?app_name=$AUDIUS_APP_NAME"
            val subtitle = buildString {
                append(artist)
                if (genre.isNotBlank()) {
                    append(" · ")
                    append(genre)
                }
            }

            tracks.add(
                DjTrack(
                    id = id,
                    title = title,
                    subtitle = subtitle,
                    artworkUrl = artworkUrl,
                    streamUrl = streamUrl,
                    sourceType = DjSourceType.AUDIUS,
                    durationSec = durationSec,
                    tags = genre
                )
            )
            if (tracks.size >= 25) break
        }

        return tracks
    }

    private fun getCached(key: String): List<DjTrack>? {
        val entry = cache[key] ?: return null
        return if (System.currentTimeMillis() - entry.fetchedAtMs <= CACHE_TTL_MS) {
            entry.tracks
        } else {
            cache.remove(key)
            null
        }
    }

    private fun putCached(key: String, tracks: List<DjTrack>) {
        cache[key] = CacheEntry(System.currentTimeMillis(), tracks)
    }

    fun formatDuration(durationSec: Int): String {
        if (durationSec <= 0) return "LIVE"
        val mins = durationSec / 60
        val secs = durationSec % 60
        return "%d:%02d".format(mins, secs)
    }
}
