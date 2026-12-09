package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class UploadResult(
    val publicUrl: String,
    val providerLabel: String
)

data class GifItem(
    val id: String,
    val title: String,
    val url: String,
    val tags: List<String> = emptyList(),
    val emojiBadge: String = ""
)

class MediaStorageService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL
            .trim()
            .trimEnd('/')
            .let { if (it.isBlank() || it == "YOUR_SUPABASE_URL") DEFAULT_SUPABASE_URL else it }

    private val supabasePublishableKey: String
        get() {
            val fromConfig = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()
            return if (fromConfig.isBlank() || fromConfig == PLACEHOLDER_SUPABASE_KEY) {
                DEFAULT_SUPABASE_PUBLISHABLE_KEY
            } else {
                fromConfig
            }
        }

    val b2PresignUrl: String
        get() = BuildConfig.B2_PRESIGN_URL.trim().let { raw ->
            if (raw == PLACEHOLDER_B2_PRESIGN_URL) "" else raw
        }

    val isBackblazeConfigured: Boolean
        get() = b2PresignUrl.startsWith("http://") || b2PresignUrl.startsWith("https://")

    val resolvedGiphyApiKey: String
        get() {
            val raw = BuildConfig.GIPHY_API_KEY.trim()
            return if (
                raw.isBlank() ||
                raw.equals("NONE", ignoreCase = true) ||
                raw == PLACEHOLDER_GIPHY_KEY
            ) "" else raw
        }

    val isGiphyConfigured: Boolean
        get() = resolvedGiphyApiKey.isNotBlank()

    val maxVideoBytes: Long
        get() = if (isBackblazeConfigured) MAX_B2_BYTES else MAX_SUPABASE_VIDEO_BYTES

    val maxFileBytes: Long
        get() = if (isBackblazeConfigured) MAX_B2_BYTES else MAX_SUPABASE_FILE_BYTES

    /**
     * Hybrid free-tier upload router:
     * - Heavy videos or files (> 5 MB) route to Backblaze B2 presigned PUT when B2_PRESIGN_URL is set.
     * - Images, doodles, voice notes, thumbnails, and small files (or fallback when B2 is unset)
     *   upload directly to the public Supabase Storage bucket `chat`.
     */
    suspend fun uploadMedia(
        chatId: String,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
        preferHeavyStorage: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadResult> = withContext(Dispatchers.IO) {
        try {
            val safeName = sanitizeFileName(fileName)
            val shouldUseBackblaze = isBackblazeConfigured &&
                (preferHeavyStorage || bytes.size > HEAVY_FILE_THRESHOLD_BYTES)

            if (shouldUseBackblaze) {
                if (bytes.size > MAX_B2_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("File exceeds the 50 MB Backblaze B2 limit.")
                    )
                }
                val b2Result = uploadViaBackblazePresign(
                    chatId = chatId,
                    safeFileName = safeName,
                    contentType = contentType,
                    bytes = bytes,
                    onProgress = onProgress
                )
                if (b2Result.isSuccess) return@withContext b2Result
                // Fallback to Supabase if file fits within Supabase free-tier cap
                if (bytes.size <= MAX_SUPABASE_VIDEO_BYTES) {
                    Log.w(TAG, "Backblaze presign failed, falling back to Supabase Storage", b2Result.exceptionOrNull())
                } else {
                    return@withContext b2Result
                }
            }

            uploadToSupabase(
                chatId = chatId,
                safeFileName = safeName,
                contentType = contentType,
                bytes = bytes,
                onProgress = onProgress
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Media upload error", e)
            Result.failure(IllegalStateException(DiagnosticErrorFormatter.format(e, "Media upload failed"), e))
        }
    }

    data class SupabaseCheckResult(
        val isReachable: Boolean,
        val detail: String
    )

    suspend fun checkSupabaseBucketReachability(): SupabaseCheckResult = withContext(Dispatchers.IO) {
        val listEndpoint = "$supabaseUrl/storage/v1/object/list/$SUPABASE_BUCKET"
        try {
            val body = """{"prefix":"","limit":1,"offset":0}"""
                .toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            val request = Request.Builder()
                .url(listEndpoint)
                .post(body)
                .addHeader("apikey", supabasePublishableKey)
                .addHeader("Authorization", "Bearer $supabasePublishableKey")
                .addHeader("Content-Type", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string()?.take(240).orEmpty()
                if (response.isSuccessful) {
                    SupabaseCheckResult(
                        isReachable = true,
                        detail = "HTTP ${response.code} OK | bucket='$SUPABASE_BUCKET' @ $supabaseUrl"
                    )
                } else {
                    SupabaseCheckResult(
                        isReachable = false,
                        detail = "HTTP ${response.code} on $listEndpoint | body=$rawBody"
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SupabaseCheckResult(
                isReachable = false,
                detail = "${DiagnosticErrorFormatter.format(e)} | url=$listEndpoint"
            )
        }
    }

    private suspend fun uploadToSupabase(
        chatId: String,
        safeFileName: String,
        contentType: String,
        bytes: ByteArray,
        onProgress: (Float) -> Unit
    ): Result<UploadResult> {
        val objectPath = "$chatId/${System.currentTimeMillis()}-$safeFileName"
        val encodedPath = objectPath.split("/").joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        val uploadEndpoint = "$supabaseUrl/storage/v1/object/$SUPABASE_BUCKET/$encodedPath"
        val publicUrl = "$supabaseUrl/storage/v1/object/public/$SUPABASE_BUCKET/$encodedPath"

        val body = ProgressRequestBody(
            bytes = bytes,
            mediaType = contentType.toMediaTypeOrNull(),
            onProgress = onProgress
        )

        val request = Request.Builder()
            .url(uploadEndpoint)
            .post(body)
            .addHeader("apikey", supabasePublishableKey)
            .addHeader("Authorization", "Bearer $supabasePublishableKey")
            .addHeader("Content-Type", contentType)
            .addHeader("x-upsert", "true")
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code != 200 && response.code != 201) {
                val errBody = response.body?.string()?.take(400).orEmpty()
                return Result.failure(
                    IllegalStateException(
                        "Supabase Storage HTTP ${response.code} on POST $uploadEndpoint: ${errBody.ifBlank { response.message }}"
                    )
                )
            }
        }
        onProgress(1f)
        return Result.success(UploadResult(publicUrl = publicUrl, providerLabel = "Supabase Storage"))
    }

    private suspend fun uploadViaBackblazePresign(
        chatId: String,
        safeFileName: String,
        contentType: String,
        bytes: ByteArray,
        onProgress: (Float) -> Unit
    ): Result<UploadResult> {
        val idToken = try {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        } catch (_: Exception) {
            null
        }

        val jsonPayload = JSONObject().apply {
            put("fileName", safeFileName)
            put("contentType", contentType)
            put("fileSize", bytes.size)
            put("chatId", chatId)
        }.toString()

        val presignReqBuilder = Request.Builder()
            .url(b2PresignUrl)
            .post(jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
        if (!idToken.isNullOrBlank()) {
            presignReqBuilder.addHeader("Authorization", "Bearer $idToken")
        }

        val (uploadUrl, publicUrl) = client.newCall(presignReqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return Result.failure(
                    IllegalStateException("Backblaze presign failed (${resp.code}): ${raw.take(200)}")
                )
            }
            val parsed = JSONObject(raw)
            val signedUrl = parsed.optString("uploadUrl")
            val finalUrl = parsed.optString("publicUrl")
            if (signedUrl.isBlank() || finalUrl.isBlank()) {
                return Result.failure(IllegalStateException("Presign endpoint did not return uploadUrl and publicUrl"))
            }
            signedUrl to finalUrl
        }

        val putBody = ProgressRequestBody(
            bytes = bytes,
            mediaType = contentType.toMediaTypeOrNull(),
            onProgress = onProgress
        )
        val putReq = Request.Builder()
            .url(uploadUrl)
            .put(putBody)
            .addHeader("Content-Type", contentType)
            .build()

        client.newCall(putReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                val raw = resp.body?.string()?.take(200).orEmpty()
                return Result.failure(IllegalStateException("Backblaze B2 upload failed (${resp.code}): $raw"))
            }
        }
        onProgress(1f)
        return Result.success(UploadResult(publicUrl = publicUrl, providerLabel = "Backblaze B2"))
    }

    suspend fun searchGifs(query: String): List<GifItem> = withContext(Dispatchers.IO) {
        val apiKey = resolvedGiphyApiKey
        val trimmed = query.trim()

        if (apiKey.isNotBlank()) {
            try {
                val url = if (trimmed.isBlank()) {
                    "https://api.giphy.com/v1/gifs/trending?api_key=$apiKey&limit=18&rating=g"
                } else {
                    val encoded = URLEncoder.encode(trimmed, "UTF-8")
                    "https://api.giphy.com/v1/gifs/search?api_key=$apiKey&q=$encoded&limit=18&rating=g"
                }
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val root = JSONObject(response.body?.string().orEmpty())
                        val data = root.optJSONArray("data")
                        if (data != null && data.length() > 0) {
                            return@withContext buildList {
                                for (i in 0 until data.length()) {
                                    val item = data.optJSONObject(i) ?: continue
                                    val images = item.optJSONObject("images")
                                    val fixedWidth = images?.optJSONObject("fixed_width")
                                        ?: images?.optJSONObject("downsized")
                                    val gifUrl = fixedWidth?.optString("url").orEmpty()
                                    if (gifUrl.isNotBlank()) {
                                        add(
                                            GifItem(
                                                id = item.optString("id", "giphy_$i"),
                                                title = item.optString("title", "GIF").ifBlank { "Reaction GIF" },
                                                url = gifUrl
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Giphy fetch failed, using built-in reaction library", e)
            }
        }

        // Built-in searchable curated reaction stickers/cards (always available offline/keyless)
        if (trimmed.isBlank()) {
            BUILT_IN_REACTIONS
        } else {
            val lower = trimmed.lowercase()
            BUILT_IN_REACTIONS.filter { item ->
                item.title.lowercase().contains(lower) ||
                    item.tags.any { it.contains(lower) }
            }
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return cleaned.take(120).ifBlank { "attachment.bin" }
    }

    private class ProgressRequestBody(
        private val bytes: ByteArray,
        private val mediaType: MediaType?,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType? = mediaType
        override fun contentLength(): Long = bytes.size.toLong()
        override fun writeTo(sink: BufferedSink) {
            val total = bytes.size.coerceAtLeast(1)
            var offset = 0
            val chunkSize = 8192
            while (offset < bytes.size) {
                val count = minOf(chunkSize, bytes.size - offset)
                sink.write(bytes, offset, count)
                offset += count
                onProgress((offset.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
            }
        }
    }

    companion object {
        private const val TAG = "MediaStorageService"
        private const val SUPABASE_BUCKET = "chat"
        private const val DEFAULT_SUPABASE_URL = "https://tjzgdzsasqrqukgmacho.supabase.co"
        private const val PLACEHOLDER_SUPABASE_KEY = "YOUR_SUPABASE_PUBLISHABLE_KEY"
        private const val PLACEHOLDER_B2_PRESIGN_URL = "YOUR_B2_PRESIGN_URL"
        private const val PLACEHOLDER_GIPHY_KEY = "YOUR_GIPHY_API_KEY"
        private const val DEFAULT_SUPABASE_PUBLISHABLE_KEY =
            "sb_publishable_GiLSel7MhyJbEk4JqFGGnQ_hWskzdod"

        const val HEAVY_FILE_THRESHOLD_BYTES = 5L * 1024L * 1024L // 5 MB
        const val MAX_SUPABASE_VIDEO_BYTES = 25L * 1024L * 1024L // 25 MB
        const val MAX_SUPABASE_FILE_BYTES = 15L * 1024L * 1024L // 15 MB
        const val MAX_B2_BYTES = 50L * 1024L * 1024L // 50 MB

        val BUILT_IN_REACTIONS = listOf(
            GifItem("r_celebrate", "Let's Go!", "sticker://celebrate", listOf("party", "win", "happy", "yay", "celebrate"), "🎉"),
            GifItem("r_coffee", "Coffee Break", "sticker://coffee", listOf("coffee", "morning", "work", "tea"), "☕"),
            GifItem("r_fire", "That's Fire", "sticker://fire", listOf("fire", "lit", "awesome", "cool", "wow"), "🔥"),
            GifItem("r_laugh", "Haha LOL", "sticker://laugh", listOf("lol", "haha", "funny", "laugh"), "😂"),
            GifItem("r_thumbs", "Sounds Good", "sticker://thumbs", listOf("ok", "yes", "great", "approve", "good"), "👍"),
            GifItem("r_heart", "Love This", "sticker://heart", listOf("love", "thanks", "heart", "sweet"), "💚"),
            GifItem("r_think", "Hmm Thinking", "sticker://think", listOf("think", "hmm", "idea", "question"), "🤔"),
            GifItem("r_rocket", "Ship It!", "sticker://rocket", listOf("ship", "launch", "code", "dev", "fast"), "🚀"),
            GifItem("r_clap", "Well Done", "sticker://clap", listOf("clap", "bravo", "congrats", "nice"), "👏"),
            GifItem("r_wave", "Hey There!", "sticker://wave", listOf("hi", "hello", "hey", "wave"), "👋"),
            GifItem("r_mindblown", "Mind Blown", "sticker://mindblown", listOf("wow", "shock", "amazing", "omg"), "🤯"),
            GifItem("r_chill", "All Chill", "sticker://chill", listOf("calm", "chill", "relax", "vibe"), "🌿")
        )
    }
}
