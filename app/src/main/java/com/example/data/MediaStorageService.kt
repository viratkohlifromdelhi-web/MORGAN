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
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class UploadResult(
    val publicUrl: String,
    val providerLabel: String
)

@androidx.compose.runtime.Immutable
data class GifItem(
    val id: String,
    val title: String,
    val url: String,
    val tags: List<String> = emptyList(),
    val emojiBadge: String = "",
    val previewUrl: String = url,
    val width: Int = 0,
    val height: Int = 0
) {
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) {
            (width.toFloat() / height.toFloat()).coerceIn(0.7f, 1.6f)
        } else {
            1.2f
        }
}

class MediaStorageService {
    private suspend fun storageToken(): String {
        if (!BuildConfig.FIREBASE_STORAGE_AUTH) return supabasePublishableKey
        return FirebaseProvider.getAuth().getOrThrow()
            .currentUser?.getIdToken(false)?.await()?.token?.trim()?.takeIf { it.isNotBlank() }
            ?: error("Sign in to manage media")
    }

    fun storageAuthModeLabel(): String =
        if (BuildConfig.FIREBASE_STORAGE_AUTH) "firebase_jwt" else "supabase_publishable_key"

    private fun ownerFolder(): String = FirebaseProvider.getAuth().getOrThrow().currentUser?.uid
        ?: error("Sign in to upload media")


    private val client = MorganHttpClient.base.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val supabaseUrl: String
        get() = SupabaseConfig.url()

    private val supabasePublishableKey: String
        get() = SupabaseConfig.publishableKey()

    val b2PresignUrl: String
        get() = BuildConfig.B2_PRESIGN_URL.trim().let { raw ->
            if (raw.isBlank() ||
                raw.equals(PLACEHOLDER_B2_PRESIGN_URL, ignoreCase = true) ||
                raw.startsWith("YOUR_", ignoreCase = true) ||
                raw.startsWith("PASTE_", ignoreCase = true)
            ) {
                ""
            } else {
                raw
            }
        }

    val isBackblazeConfigured: Boolean
        get() = b2PresignUrl.startsWith("https://", ignoreCase = true)

    val giphyApiKey: String
        get() = BuildConfig.GIPHY_API_KEY.trim().let { raw ->
            if (raw.isBlank() ||
                raw.equals(PLACEHOLDER_GIPHY_KEY, ignoreCase = true) ||
                raw.startsWith("YOUR_", ignoreCase = true) ||
                raw.startsWith("PASTE_", ignoreCase = true)
            ) {
                ""
            } else {
                raw
            }
        }

    val isGiphyConfigured: Boolean
        get() = giphyApiKey.isNotBlank()

    val maxVideoBytes: Long
        get() = if (isBackblazeConfigured) MAX_B2_BYTES else MAX_SUPABASE_VIDEO_BYTES

    val maxFileBytes: Long
        get() = if (isBackblazeConfigured) MAX_B2_BYTES else MAX_SUPABASE_FILE_BYTES

    /**
     * Hybrid free-tier upload router:
     * - When `B2_PRESIGN_URL` is configured (HTTPS), routes ALL chat media (photos, videos,
     *   voice notes, doodles, GIFs, and files up to 50 MB) to Backblaze B2 presigned PUT first.
     * - Automatically falls back to the public Supabase Storage `chat` bucket if `B2_PRESIGN_URL`
     *   is unset/placeholder or temporarily unreachable (for files within Supabase's size cap),
     *   and preserves reading/deleting existing Supabase URLs with zero breakage.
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

            if (isBackblazeConfigured) {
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
                // Zero-breakage fallback to Supabase Storage if file fits within Supabase cap
                val fallbackCap = if (preferHeavyStorage) MAX_SUPABASE_VIDEO_BYTES else MAX_SUPABASE_FILE_BYTES
                if (bytes.size <= fallbackCap) {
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

    data class VaultUploadResult(
        val publicUrl: String,
        val storageProvider: String,
        val storagePath: String
    )

    /**
     * Uploads a Community Music Vault audio track (`<= 50 MB`) with lossless raw bytes, preserving
     * original extension & MIME type, streaming directly from [sourceFile] (or [bytes]) to
     * Backblaze B2 (`B2_PRESIGN_URL`) under `music/{trackId}.{ext}` with Supabase Storage fallback.
     */
    suspend fun uploadVaultTrack(
        trackId: String,
        bytes: ByteArray? = null,
        sourceFile: File? = null,
        fileExtension: String = "mp3",
        contentType: String = "audio/mpeg",
        onProgress: (Float) -> Unit = {}
    ): Result<VaultUploadResult> = withContext(Dispatchers.IO) {
        try {
            val payloadSize = sourceFile?.length() ?: bytes?.size?.toLong() ?: 0L
            if (payloadSize <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Audio file is empty."))
            }
            val safeTrackId = trackId.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "${System.currentTimeMillis()}" }
            val safeExt = fileExtension.trim().lowercase().removePrefix(".")
                .replace(Regex("[^a-z0-9]"), "")
                .ifBlank { "mp3" }
            val safeMime = contentType.trim().ifBlank { "audio/mpeg" }
            val objectPath = "music/$safeTrackId.$safeExt"
            val fileName = "$safeTrackId.$safeExt"

            val buildBody: () -> RequestBody = {
                if (sourceFile != null && sourceFile.exists()) {
                    FileProgressRequestBody(
                        file = sourceFile,
                        mediaType = safeMime.toMediaTypeOrNull(),
                        onProgress = onProgress
                    )
                } else {
                    ProgressRequestBody(
                        bytes = requireNotNull(bytes),
                        mediaType = safeMime.toMediaTypeOrNull(),
                        onProgress = onProgress
                    )
                }
            }

            if (isBackblazeConfigured) {
                val b2Attempt = uploadVaultToBackblaze(
                    objectPath = objectPath,
                    fileName = fileName,
                    contentType = safeMime,
                    payloadSize = payloadSize,
                    bodyFactory = buildBody,
                    onProgress = onProgress
                )
                if (b2Attempt.isSuccess) return@withContext b2Attempt
                Log.w(TAG, "Vault B2 upload failed, falling back to Supabase Storage", b2Attempt.exceptionOrNull())
            }

            val directAttempt = uploadVaultToSupabaseAtPath(
                objectPath = objectPath,
                contentType = safeMime,
                bodyFactory = buildBody,
                onProgress = onProgress
            )
            if (directAttempt.isSuccess) return@withContext directAttempt

            val ownerScopedPath = "${ownerFolder()}/music/$safeTrackId.$safeExt"
            uploadVaultToSupabaseAtPath(
                objectPath = ownerScopedPath,
                contentType = safeMime,
                bodyFactory = buildBody,
                onProgress = onProgress
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Music vault upload error", e)
            Result.failure(IllegalStateException(DiagnosticErrorFormatter.format(e, "Vault upload failed"), e))
        }
    }

    /**
     * Streams a local file (e.g. Video Note MP4 or JPEG poster) straight off disk via
     * [FileProgressRequestBody] — zero `file.readBytes()` allocations for 4G / low-RAM stability.
     * Routes to Backblaze B2 (`B2_PRESIGN_URL`) first, falling back to Supabase `chat` bucket.
     */
    suspend fun uploadFileStream(
        chatId: String,
        objectPath: String,
        file: File,
        contentType: String,
        onProgress: (Float) -> Unit = {}
    ): Result<VaultUploadResult> = withContext(Dispatchers.IO) {
        try {
            if (!file.exists() || file.length() <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Upload file is missing or empty."))
            }
            val payloadSize = file.length()
            if (payloadSize > MAX_B2_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("File exceeds 50 MB upload cap."))
            }
            val cleanPath = objectPath.trim().trimStart('/')
                .replace(Regex("[^A-Za-z0-9._/-]"), "_")
                .ifBlank { "chats/${sanitizeFileName(chatId)}/${System.currentTimeMillis()}_${sanitizeFileName(file.name)}" }
            val safeMime = contentType.trim().ifBlank { "application/octet-stream" }
            val safeFileName = sanitizeFileName(file.name)
            val bodyFactory: () -> RequestBody = {
                FileProgressRequestBody(
                    file = file,
                    mediaType = safeMime.toMediaTypeOrNull(),
                    onProgress = onProgress
                )
            }

            if (isBackblazeConfigured) {
                val b2Attempt = uploadVaultToBackblaze(
                    objectPath = cleanPath,
                    fileName = safeFileName,
                    contentType = safeMime,
                    payloadSize = payloadSize,
                    bodyFactory = bodyFactory,
                    onProgress = onProgress
                )
                if (b2Attempt.isSuccess) return@withContext b2Attempt
                if (payloadSize > MAX_SUPABASE_VIDEO_BYTES) {
                    return@withContext b2Attempt
                }
                Log.w(TAG, "Stream B2 upload failed, falling back to Supabase Storage", b2Attempt.exceptionOrNull())
            }

            val directAttempt = uploadVaultToSupabaseAtPath(
                objectPath = cleanPath,
                contentType = safeMime,
                bodyFactory = bodyFactory,
                onProgress = onProgress
            )
            if (directAttempt.isSuccess) return@withContext directAttempt

            val ownerScopedPath = "${ownerFolder()}/$cleanPath"
            uploadVaultToSupabaseAtPath(
                objectPath = ownerScopedPath,
                contentType = safeMime,
                bodyFactory = bodyFactory,
                onProgress = onProgress
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Streaming file upload error", e)
            Result.failure(IllegalStateException(DiagnosticErrorFormatter.format(e, "Upload failed"), e))
        }
    }

    /**
     * Uncapped streaming upload for Music Vault Game Recordings (`vault_recordings/{id}.{ext}`).
     * - ZERO app-level file-size cap and ZERO `readBytes()` allocation.
     * - Attempts S3/B2 multipart upload (6 MB chunks) if `B2_PRESIGN_URL` returns `multipart: true`
     *   with `uploadId` and `partUrls`; otherwise falls back cleanly to single-request streaming PUT
     *   via [FileProgressRequestBody] (and Supabase Storage fallback for small files).
     */
    suspend fun uploadVaultRecordingStream(
        recordingId: String,
        sourceFile: File,
        fileExtension: String,
        contentType: String,
        onProgress: (Float) -> Unit
    ): Result<VaultUploadResult> = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists() || sourceFile.length() <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Recording file is missing or empty."))
            }
            val safeId = recordingId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "rec" }
            val safeExt = fileExtension.trim().lowercase().removePrefix(".").ifBlank { "m4a" }
            val safeMime = contentType.trim().ifBlank { "audio/mp4" }
            val objectPath = "game_recordings/${safeId}.$safeExt"
            val totalBytes = sourceFile.length()
            val bodyFactory: () -> RequestBody = {
                FileProgressRequestBody(
                    file = sourceFile,
                    mediaType = safeMime.toMediaTypeOrNull(),
                    onProgress = onProgress
                )
            }

            if (isBackblazeConfigured) {
                val multipartAttempt = tryMultipartBackblazeUpload(
                    objectPath = objectPath,
                    sourceFile = sourceFile,
                    contentType = safeMime,
                    onProgress = onProgress
                )
                if (multipartAttempt != null && multipartAttempt.isSuccess) {
                    return@withContext multipartAttempt
                }

                val streamPutAttempt = uploadVaultToBackblaze(
                    objectPath = objectPath,
                    fileName = "${safeId}.$safeExt",
                    contentType = safeMime,
                    payloadSize = totalBytes,
                    bodyFactory = bodyFactory,
                    onProgress = onProgress
                )
                if (streamPutAttempt.isSuccess) {
                    return@withContext streamPutAttempt
                }
                Log.w(TAG, "B2 recording stream upload failed: ${streamPutAttempt.exceptionOrNull()?.message}")
                if (totalBytes > 50L * 1024L * 1024L) {
                    return@withContext streamPutAttempt
                }
            }

            // Fallback for <=50 MB recordings when B2 is unconfigured or transiently unavailable
            val ownerScopedPath = "${ownerFolder()}/$objectPath"
            uploadVaultToSupabaseAtPath(
                objectPath = ownerScopedPath,
                contentType = safeMime,
                bodyFactory = bodyFactory,
                onProgress = onProgress
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Uncapped vault recording upload failed", e)
            Result.failure(IllegalStateException(DiagnosticErrorFormatter.format(e, "Recording upload failed"), e))
        }
    }

    private suspend fun tryMultipartBackblazeUpload(
        objectPath: String,
        sourceFile: File,
        contentType: String,
        onProgress: (Float) -> Unit
    ): Result<VaultUploadResult>? {
        val totalBytes = sourceFile.length()
        val chunkBytes = 6L * 1024L * 1024L // 6 MB parts
        if (totalBytes <= chunkBytes) return null
        val partCount = ((totalBytes + chunkBytes - 1L) / chunkBytes).toInt()
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: Firebase.auth.currentUser
        val idToken = runCatching { authUser?.getIdToken(false)?.await()?.token }.getOrNull()

        val initPayload = JSONObject().apply {
            put("action", "multipart_init")
            put("objectPath", objectPath)
            put("contentType", contentType)
            put("fileSize", totalBytes)
            put("partCount", partCount)
            put("chatId", "game_recordings")
        }.toString()

        val initReq = Request.Builder()
            .url(b2PresignUrl)
            .post(initPayload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
            .apply { if (!idToken.isNullOrBlank()) addHeader("Authorization", "Bearer $idToken") }
            .build()

        val (uploadId, partUrls, publicUrl) = runCatching {
            client.newCall(initReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val parsed = JSONObject(resp.body?.string().orEmpty())
                if (!parsed.optBoolean("multipart", false)) return null
                val uid = parsed.optString("uploadId").trim()
                val arr = parsed.optJSONArray("partUrls") ?: return null
                val urls = (0 until arr.length()).map { arr.optString(it).trim() }
                val pub = parsed.optString("publicUrl").trim()
                if (uid.isBlank() || urls.size < partCount || !pub.startsWith("https://")) return null
                Triple(uid, urls, pub)
            }
        }.getOrNull() ?: return null

        val completedParts = mutableListOf<JSONObject>()
        var uploadedSoFar = 0L
        java.io.RandomAccessFile(sourceFile, "r").use { raf ->
            for (partIdx in 0 until partCount) {
                val offset = partIdx * chunkBytes
                val len = minOf(chunkBytes, totalBytes - offset).toInt()
                val partBody = object : RequestBody() {
                    override fun contentType() = "application/octet-stream".toMediaTypeOrNull()
                    override fun contentLength() = len.toLong()
                    override fun writeTo(sink: okio.BufferedSink) {
                        val buf = ByteArray(64 * 1024)
                        var remaining = len
                        raf.seek(offset)
                        while (remaining > 0) {
                            val toRead = minOf(buf.size, remaining)
                            val read = raf.read(buf, 0, toRead)
                            if (read <= 0) break
                            sink.write(buf, 0, read)
                            remaining -= read
                        }
                    }
                }
                val partReq = Request.Builder().url(partUrls[partIdx]).put(partBody).build()
                val eTag = client.newCall(partReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return Result.failure(IllegalStateException("Multipart chunk ${partIdx + 1} failed (${resp.code})"))
                    }
                    resp.header("ETag").orEmpty().trim()
                }
                completedParts.add(
                    JSONObject()
                        .put("partNumber", partIdx + 1)
                        .put("etag", eTag)
                )
                uploadedSoFar += len
                onProgress((uploadedSoFar.toFloat() / totalBytes.toFloat()).coerceIn(0.02f, 0.96f))
            }
        }

        val completePayload = JSONObject().apply {
            put("action", "multipart_complete")
            put("objectPath", objectPath)
            put("uploadId", uploadId)
            put("parts", org.json.JSONArray(completedParts))
            put("chatId", "game_recordings")
        }.toString()
        val completeReq = Request.Builder()
            .url(b2PresignUrl)
            .post(completePayload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
            .apply { if (!idToken.isNullOrBlank()) addHeader("Authorization", "Bearer $idToken") }
            .build()

        client.newCall(completeReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                return Result.failure(IllegalStateException("Multipart finalize failed (${resp.code})"))
            }
        }
        onProgress(1f)
        return Result.success(
            VaultUploadResult(
                publicUrl = publicUrl,
                storageProvider = "b2",
                storagePath = objectPath
            )
        )
    }

    /**
     * Refreshes an expired B2 or Supabase download URL (HTTP 401/403) using existing vault refresh logic.
     */
    suspend fun refreshMediaDownloadUrl(
        objectPath: String,
        storageProvider: String,
        currentUrl: String
    ): Result<String> = refreshVaultDownloadUrl(
        objectPath = objectPath,
        storageProvider = storageProvider,
        currentUrl = currentUrl
    )

    /**
     * Attempts to refresh an expired presigned B2/Supabase download URL after an HTTP 401/403
     * playback failure so the player can retry seamlessly once with backoff.
     */
    suspend fun refreshVaultDownloadUrl(
        objectPath: String,
        storageProvider: String,
        currentUrl: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanPath = objectPath.trim().trimStart('/')
                .ifBlank { extractStoragePathFromUrl(currentUrl).orEmpty() }
            if (cleanPath.isBlank() || cleanPath.split('/').any { it == ".." || it == "." }) {
                return@withContext Result.failure(IllegalArgumentException("Missing object path for URL refresh"))
            }

            val isSupabase = storageProvider.equals("supabase", ignoreCase = true) ||
                currentUrl.contains("/storage/v1/object/", ignoreCase = true)
            if (isSupabase) {
                val encodedPath = cleanPath.split("/").joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
                // Try signed URL endpoint first, then fall back to public URL.
                val signEndpoint = "$supabaseUrl/storage/v1/object/sign/$SUPABASE_BUCKET/$encodedPath"
                val signPayload = JSONObject().put("expiresIn", 3600).toString()
                val req = Request.Builder()
                    .url(signEndpoint)
                    .post(signPayload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                    .addHeader("apikey", supabasePublishableKey)
                    .addHeader("Authorization", "Bearer ${storageToken()}")
                    .build()
                runCatching {
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val raw = resp.body?.string().orEmpty()
                            val signed = JSONObject(raw).optString("signedURL").trim()
                            if (signed.isNotBlank()) {
                                val full = if (signed.startsWith("http")) signed else "$supabaseUrl/storage/v1$signed"
                                return@withContext Result.success(full)
                            }
                        }
                    }
                }
                val publicUrl = "$supabaseUrl/storage/v1/object/public/$SUPABASE_BUCKET/$encodedPath"
                return@withContext Result.success(publicUrl)
            }

            if (!isBackblazeConfigured) {
                return@withContext Result.failure(IllegalStateException("Backblaze presign endpoint unavailable"))
            }
            val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: Firebase.auth.currentUser
            val idToken = runCatching { authUser?.getIdToken(false)?.await()?.token }.getOrNull()
            val payload = JSONObject().apply {
                put("action", "download")
                put("objectPath", cleanPath)
                if (currentUrl.startsWith("https://", ignoreCase = true)) {
                    put("publicUrl", currentUrl.trim())
                }
                put("chatId", "music_vault")
            }.toString()

            val reqBuilder = Request.Builder()
                .url(b2PresignUrl)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
            if (!idToken.isNullOrBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $idToken")
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("URL refresh failed (${resp.code})")
                    )
                }
                val parsed = JSONObject(resp.body?.string().orEmpty())
                val freshUrl = parsed.optString("downloadUrl")
                    .ifBlank { parsed.optString("signedUrl") }
                    .ifBlank { parsed.optString("publicUrl") }
                    .trim()
                if (freshUrl.startsWith("https://", ignoreCase = true)) {
                    Result.success(freshUrl)
                } else {
                    Result.failure(IllegalStateException("No refreshed URL returned"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun uploadVaultToBackblaze(
        objectPath: String,
        fileName: String,
        contentType: String,
        payloadSize: Long,
        bodyFactory: () -> RequestBody,
        onProgress: (Float) -> Unit
    ): Result<VaultUploadResult> {
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: Firebase.auth.currentUser
        val idToken = try {
            authUser?.getIdToken(false)?.await()?.token
        } catch (_: Exception) {
            null
        }
        val jsonPayload = JSONObject().apply {
            put("objectPath", objectPath)
            put("fileName", fileName)
            put("contentType", contentType)
            put("fileSize", payloadSize)
            put("chatId", "music_vault")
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
            val signedUrl = parsed.optString("uploadUrl").trim()
            val finalUrl = parsed.optString("publicUrl").trim()
            if (!signedUrl.startsWith("https://", ignoreCase = true) ||
                !finalUrl.startsWith("https://", ignoreCase = true)
            ) {
                return Result.failure(IllegalStateException("Invalid B2 presign URL response"))
            }
            signedUrl to finalUrl
        }

        val putReq = Request.Builder()
            .url(uploadUrl)
            .put(bodyFactory())
            .addHeader("Content-Type", contentType)
            .build()

        client.newCall(putReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                val raw = resp.body?.string()?.take(200).orEmpty()
                return Result.failure(IllegalStateException("Backblaze B2 upload failed (${resp.code}): $raw"))
            }
        }
        onProgress(1f)
        return Result.success(
            VaultUploadResult(
                publicUrl = publicUrl,
                storageProvider = "b2",
                storagePath = objectPath
            )
        )
    }

    private suspend fun uploadVaultToSupabaseAtPath(
        objectPath: String,
        contentType: String,
        bodyFactory: () -> RequestBody,
        onProgress: (Float) -> Unit
    ): Result<VaultUploadResult> {
        val encodedPath = objectPath.split("/").joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        val uploadEndpoint = "$supabaseUrl/storage/v1/object/$SUPABASE_BUCKET/$encodedPath"
        val publicUrl = "$supabaseUrl/storage/v1/object/public/$SUPABASE_BUCKET/$encodedPath"

        val request = Request.Builder()
            .url(uploadEndpoint)
            .post(bodyFactory())
            .addHeader("apikey", supabasePublishableKey)
            .addHeader("Authorization", "Bearer ${storageToken()}")
            .addHeader("Content-Type", contentType)
            .addHeader("x-upsert", "true")
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code != 200 && response.code != 201) {
                val errBody = response.body?.string()?.take(300).orEmpty()
                return Result.failure(
                    IllegalStateException(
                        "Supabase Storage HTTP ${response.code}: ${errBody.ifBlank { response.message }}"
                    )
                )
            }
        }
        onProgress(1f)
        return Result.success(
            VaultUploadResult(
                publicUrl = publicUrl,
                storageProvider = "supabase",
                storagePath = objectPath
            )
        )
    }

    /**
     * Requests deletion of a Backblaze B2 object through the configured `B2_PRESIGN_URL` backend
     * (`POST { action: "delete", objectPath, publicUrl }` with Firebase ID token).
     * Returns failure gracefully when `B2_PRESIGN_URL` is unset or does not implement deletes yet.
     */
    suspend fun deleteVaultTrackFromBackblaze(
        objectPath: String,
        publicUrl: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!isBackblazeConfigured) {
                return@withContext Result.failure(IllegalStateException("Backblaze B2 presign endpoint not configured"))
            }
            val cleanPath = objectPath.trim().trimStart('/')
            if (cleanPath.isBlank() || cleanPath.split('/').any { it == ".." || it == "." }) {
                return@withContext Result.failure(IllegalArgumentException("Invalid Backblaze object path"))
            }
            val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Sign in to delete Backblaze media"))
            val idToken = authUser.getIdToken(false).await()?.token?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(IllegalStateException("Missing Firebase auth token"))

            val payload = JSONObject().apply {
                put("action", "delete")
                put("objectPath", cleanPath)
                if (publicUrl.startsWith("https://", ignoreCase = true)) {
                    put("publicUrl", publicUrl.trim())
                }
                put("chatId", "music_vault")
            }.toString()

            val req = Request.Builder()
                .url(b2PresignUrl)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .addHeader("Authorization", "Bearer $idToken")
                .addHeader("Content-Type", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 404) {
                    Result.success(Unit)
                } else {
                    val body = resp.body?.string()?.take(200).orEmpty()
                    Log.w(TAG, "Backblaze B2 delete HTTP ${resp.code} for $cleanPath: $body")
                    Result.failure(IllegalStateException("Backblaze B2 delete HTTP ${resp.code}"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Backblaze B2 delete failed for $objectPath: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Uploads a compressed group icon directly to Supabase Storage (`bucket = "chat"`)
     * at `group_icons/${chatId}_${timestamp}.jpg`.
     */
    suspend fun uploadGroupIcon(
        chatId: String,
        bytes: ByteArray,
        contentType: String = "image/jpeg",
        onProgress: (Float) -> Unit = {}
    ): Result<UploadResult> = withContext(Dispatchers.IO) {
        try {
            val safeId = chatId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "group" }
            val objectPath = "${ownerFolder()}/group_icons/${safeId}_${System.currentTimeMillis()}.jpg"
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
                .addHeader("Authorization", "Bearer ${storageToken()}")
                .addHeader("Content-Type", contentType)
                .addHeader("x-upsert", "false")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code != 200 && response.code != 201) {
                    val errBody = response.body?.string()?.take(400).orEmpty()
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Supabase Storage HTTP ${response.code}: ${errBody.ifBlank { response.message }}"
                        )
                    )
                }
            }
            onProgress(1f)
            Result.success(UploadResult(publicUrl = publicUrl, providerLabel = "Supabase Storage"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Group icon upload error", e)
            Result.failure(IllegalStateException(DiagnosticErrorFormatter.format(e, "Group icon upload failed"), e))
        }
    }

    /**
     * Extracts the bucket-relative object path from any Supabase Storage URL belonging to
     * `bucket = "chat"` (`/storage/v1/object/public/chat/...` or `/storage/v1/object/sign/chat/...`).
     */
    fun extractStoragePathFromUrl(url: String?): String? {
        val raw = url?.trim().orEmpty()
        if (raw.isBlank()) return null
        val markers = listOf(
            "/storage/v1/object/public/$SUPABASE_BUCKET/",
            "/storage/v1/object/sign/$SUPABASE_BUCKET/",
            "/storage/v1/object/authenticated/$SUPABASE_BUCKET/"
        )
        for (marker in markers) {
            val idx = raw.indexOf(marker, ignoreCase = true)
            if (idx >= 0) {
                val afterMarker = raw.substring(idx + marker.length)
                val withoutQuery = afterMarker.substringBefore("?").substringBefore("#").trim('/')
                if (withoutQuery.isNotBlank()) {
                    val decoded = runCatching {
                        java.net.URLDecoder.decode(withoutQuery, "UTF-8")
                    }.getOrDefault(withoutQuery).trimStart('/')
                    if (decoded.isBlank() || decoded.split('/').any { it == ".." || it == "." }) {
                        return null
                    }
                    return decoded
                }
            }
        }
        return null
    }

    /**
     * Bulk-deletes media objects from Supabase Storage (`bucket = "chat"`) in chunks of 50.
     * Falls back per-file on non-2xx responses and ignores 404s so already-removed files never
     * block a full chat deletion.
     */
    suspend fun deleteMediaFiles(paths: List<String>): Int = withContext(Dispatchers.IO) {
        val uniquePaths = paths
            .map { it.trim().trimStart('/') }
            .filter { it.isNotBlank() }
            .distinct()
        if (uniquePaths.isEmpty()) return@withContext 0

        var deletedCount = 0
        val bulkEndpoint = "$supabaseUrl/storage/v1/object/$SUPABASE_BUCKET"

        for (batch in uniquePaths.chunked(50)) {
            var batchSucceeded = false
            try {
                val prefixesArr = org.json.JSONArray()
                batch.forEach { prefixesArr.put(it) }
                val payload = JSONObject().put("prefixes", prefixesArr).toString()
                val req = Request.Builder()
                    .url(bulkEndpoint)
                    .delete(payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                    .addHeader("apikey", supabasePublishableKey)
                    .addHeader("Authorization", "Bearer ${storageToken()}")
                    .addHeader("Content-Type", "application/json")
                    .build()

                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        deletedCount += batch.size
                        batchSucceeded = true
                    } else {
                        val err = res.body?.string()?.take(200).orEmpty()
                        Log.w(TAG, "Supabase bulk delete HTTP ${res.code}: $err")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Supabase bulk delete error: ${e.message}")
            }

            if (!batchSucceeded) {
                for (path in batch) {
                    try {
                        val encoded = path.split("/").joinToString("/") { seg ->
                            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
                        }
                        val singleUrl = "$supabaseUrl/storage/v1/object/$SUPABASE_BUCKET/$encoded"
                        val req = Request.Builder()
                            .url(singleUrl)
                            .delete()
                            .addHeader("apikey", supabasePublishableKey)
                            .addHeader("Authorization", "Bearer ${storageToken()}")
                            .build()
                        client.newCall(req).execute().use { res ->
                            if (res.isSuccessful || res.code == 404) {
                                deletedCount++
                            } else {
                                Log.w(TAG, "Supabase single delete HTTP ${res.code} for $path")
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Supabase single delete failed for $path: ${e.message}")
                    }
                }
            }
        }
        deletedCount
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
                .addHeader("Authorization", "Bearer ${storageToken()}")
                .addHeader("Content-Type", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string()?.take(240).orEmpty()
                if (response.isSuccessful) {
                    SupabaseCheckResult(
                        isReachable = true,
                        detail = "HTTP ${response.code} OK | bucket='$SUPABASE_BUCKET' | auth=${storageAuthModeLabel()} @ $supabaseUrl"
                    )
                } else {
                    SupabaseCheckResult(
                        isReachable = false,
                        detail = "HTTP ${response.code} on $listEndpoint (auth=${storageAuthModeLabel()}) | body=$rawBody"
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
        val objectPath = "${ownerFolder()}/$chatId/${System.currentTimeMillis()}-$safeFileName"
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
            .addHeader("Authorization", "Bearer ${storageToken()}")
            .addHeader("Content-Type", contentType)
            .addHeader("x-upsert", "false")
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
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser ?: Firebase.auth.currentUser
        val idToken = try {
            authUser?.getIdToken(false)?.await()?.token
        } catch (_: Exception) {
            null
        }
        val uidSegment = authUser?.uid?.takeIf { it.isNotBlank() } ?: "user"
        val safeChatId = chatId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "chat" }
        val objectPath = "$uidSegment/$safeChatId/${System.currentTimeMillis()}-$safeFileName"

        val jsonPayload = JSONObject().apply {
            put("objectPath", objectPath)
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
            val signedUrl = parsed.optString("uploadUrl").trim()
            val finalUrl = parsed.optString("publicUrl").trim()
            if (!signedUrl.startsWith("https://", ignoreCase = true) ||
                !finalUrl.startsWith("https://", ignoreCase = true)
            ) {
                return Result.failure(IllegalStateException("Presign endpoint did not return valid HTTPS uploadUrl and publicUrl"))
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

    fun searchGifs(query: String): List<GifItem> {
        val trimmed = query.trim()
        // Built-in searchable curated reaction stickers/cards (always instant, offline/keyless)
        return if (trimmed.isBlank()) {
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

    private class FileProgressRequestBody(
        private val file: File,
        private val mediaType: MediaType?,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType? = mediaType
        override fun contentLength(): Long = file.length()
        override fun writeTo(sink: BufferedSink) {
            val total = file.length().coerceAtLeast(1L)
            var sent = 0L
            val buffer = ByteArray(16 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    sink.write(buffer, 0, read)
                    sent += read
                    onProgress((sent.toFloat() / total.toFloat()).coerceIn(0f, 0.99f))
                }
            }
        }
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
        private const val PLACEHOLDER_B2_PRESIGN_URL = "YOUR_B2_PRESIGN_URL"
        private const val PLACEHOLDER_GIPHY_KEY = "YOUR_GIPHY_API_KEY"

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
