package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Collaborative Community Music Vault repository:
 * - Real-time Firestore listener on `shared_music` in Morgan's named Firestore DB.
 * - Lossless raw-byte HQ audio uploads (ZERO client-side transcoding/re-encoding) supporting
 *   MP3, M4A, MP4, AAC, WAV, FLAC, and OGG up to 50 MB with temp-file streaming.
 * - Extracts `durationMs`, `durationSec`, `bitrateKbps`, `mimeType`, `fileExtension`, `title`, and `artist`.
 * - Uploads via Backblaze B2 (`B2_PRESIGN_URL`) with Supabase Storage fallback and retry on drop.
 * - Strict Admin-only deletion (`jbycNE0K3rT07ZJvW8fksmkRyUz2`) with storage + local cache cleanup.
 */
object SharedMusicRepository {
    private const val TAG = "SharedMusicRepository"
    const val COLLECTION_SHARED_MUSIC = "shared_music"
    const val ADMIN_UID = "jbycNE0K3rT07ZJvW8fksmkRyUz2"
    const val MAX_AUDIO_BYTES = 50L * 1024L * 1024L // 50 MB (52,428,800 bytes)
    const val MAX_MP3_BYTES = MAX_AUDIO_BYTES
    const val MAX_MP3_ERROR_MESSAGE = "Max audio file size is 50 MB"

    val SUPPORTED_PICKER_MIME_TYPES = arrayOf(
        "audio/mpeg",
        "audio/mp3",
        "audio/mp4",
        "audio/x-m4a",
        "audio/m4a",
        "audio/aac",
        "audio/wav",
        "audio/x-wav",
        "audio/flac",
        "audio/x-flac",
        "audio/ogg"
    )

    private val SUPPORTED_EXTENSIONS = setOf("mp3", "m4a", "mp4", "aac", "wav", "flac", "ogg")
    private val EXT_REGEX = Regex("""\.([A-Za-z0-9]{2,5})$""")

    private val storageService: MediaStorageService by lazy { MediaStorageService() }

    @Volatile
    private var cachedTracks: List<SharedTrack> = emptyList()

    fun isVaultAdmin(uid: String?): Boolean = uid?.trim() == ADMIN_UID

    fun cacheFileName(trackId: String, fileExtension: String = "mp3"): String {
        val safeId = trackId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
        val safeExt = fileExtension.trim().lowercase().removePrefix(".")
            .takeIf { it in SUPPORTED_EXTENSIONS } ?: "mp3"
        return "music_${safeId}.$safeExt"
    }

    fun getLastCachedTracks(): List<SharedTrack> = cachedTracks

    suspend fun refreshTrackPlaybackUrl(track: DjTrack): Result<String> {
        if (track.sourceType != DjSourceType.VAULT) {
            return Result.failure(IllegalArgumentException("Not a Vault track"))
        }
        return storageService.refreshVaultDownloadUrl(
            objectPath = track.storagePath,
            storageProvider = track.storageProvider,
            currentUrl = track.streamUrl
        )
    }

    fun observeSharedTracks(): Flow<List<SharedTrack>> = callbackFlow {
        val initial = cachedTracks
        if (initial.isNotEmpty()) {
            trySend(initial)
        }

        val firestore = FirebaseProvider.getFirestore().getOrNull()
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
        if (firestore == null || authUser == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }

        val registration = firestore
            .collection(COLLECTION_SHARED_MUSIC)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "shared_music listener error: ${error.message}")
                    return@addSnapshotListener
                }
                val parsed = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        val audioUrl = doc.getString("audioUrl")?.trim().orEmpty()
                        val title = doc.getString("title")?.trim().orEmpty()
                        if (audioUrl.isBlank() || title.isBlank()) return@runCatching null
                        val durationSec = (doc.getLong("durationSec") ?: 0L).toInt().coerceAtLeast(0)
                        val durationMs = (doc.getLong("durationMs") ?: 0L).coerceAtLeast(0L)
                            .let { if (it > 0L) it else durationSec * 1000L }
                        val storagePath = doc.getString("storagePath")?.trim().orEmpty()
                        val ext = doc.getString("fileExtension")?.trim()?.lowercase()
                            ?.takeIf { it in SUPPORTED_EXTENSIONS }
                            ?: inferExtensionFromPath(storagePath.ifBlank { audioUrl })
                        val mime = doc.getString("mimeType")?.trim().orEmpty()
                            .ifBlank { mimeForExtension(ext) }
                        SharedTrack(
                            id = doc.getString("id")?.trim().takeIf { !it.isNullOrBlank() } ?: doc.id,
                            title = title,
                            artist = doc.getString("artist")?.trim().orEmpty().ifBlank { "Unknown Artist" },
                            durationSec = if (durationSec > 0) durationSec else (durationMs / 1000L).toInt(),
                            durationMs = durationMs,
                            fileSizeBytes = (doc.getLong("fileSizeBytes") ?: 0L).coerceAtLeast(0L),
                            audioUrl = audioUrl,
                            storageProvider = doc.getString("storageProvider")?.trim().orEmpty().ifBlank { "b2" },
                            storagePath = storagePath,
                            mimeType = mime,
                            fileExtension = ext,
                            bitrateKbps = (doc.getLong("bitrateKbps") ?: 0L).toInt().coerceAtLeast(0),
                            uploadedByUid = doc.getString("uploadedByUid")?.trim().orEmpty(),
                            uploadedByUsername = doc.getString("uploadedByUsername")?.trim().orEmpty().ifBlank { "member" },
                            createdAt = doc.getLong("createdAt") ?: 0L,
                            playCount = (doc.getLong("playCount") ?: 0L).coerceAtLeast(0L)
                        )
                    }.getOrNull()
                }.orEmpty()

                cachedTracks = parsed
                trySend(parsed)
            }

        awaitClose {
            runCatching { registration.remove() }
        }
    }

    /**
     * Validates a SAF-picked document URI (`OpenDocument`) across HQ audio formats up to 50 MB
     * and extracts embedded metadata (`title`, `artist`, `durationMs`, `bitrateKbps`) losslessly.
     */
    suspend fun inspectPickedMp3(context: Context, uri: Uri): Result<PickedMp3Draft> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.applicationContext.contentResolver
            val rawMime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty().lowercase().trim()

            var displayName = "Track.mp3"
            var reportedSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

            val extFromName = EXT_REGEX.find(displayName)?.groupValues?.getOrNull(1)?.lowercase()
            val resolvedExt = when {
                extFromName != null && extFromName in SUPPORTED_EXTENSIONS -> extFromName
                rawMime.contains("flac") -> "flac"
                rawMime.contains("wav") || rawMime.contains("wave") -> "wav"
                rawMime.contains("ogg") || rawMime.contains("vorbis") -> "ogg"
                rawMime.contains("m4a") || rawMime.contains("mp4") -> "m4a"
                rawMime.contains("aac") -> "aac"
                rawMime == "audio/mpeg" || rawMime == "audio/mp3" || rawMime == "audio/x-mpeg" -> "mp3"
                else -> null
            } ?: return@withContext Result.failure(
                IllegalArgumentException("Supported formats: MP3, M4A, MP4, AAC, WAV, FLAC, OGG.")
            )

            val resolvedMime = when {
                rawMime.startsWith("audio/") && rawMime != "audio/x-mpeg" && rawMime != "audio/mp3" -> rawMime
                else -> mimeForExtension(resolvedExt)
            }

            if (reportedSize > MAX_AUDIO_BYTES) {
                return@withContext Result.failure(IllegalArgumentException(MAX_MP3_ERROR_MESSAGE))
            }

            var metaTitle: String? = null
            var metaArtist: String? = null
            var durationMs = 0L
            var bitrateKbps = 0
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context.applicationContext, uri)
                metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val rawBitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toLongOrNull() ?: 0L
                bitrateKbps = if (rawBitrateBps > 0L) (rawBitrateBps / 1000L).toInt() else 0
            } catch (e: Throwable) {
                Log.w(TAG, "MediaMetadataRetriever fallback for $displayName: ${e.message}")
            } finally {
                runCatching { retriever.release() }
            }

            val finalSize = if (reportedSize > 0L) {
                reportedSize
            } else {
                var measured = 0L
                resolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        measured += read
                        if (measured > MAX_AUDIO_BYTES) {
                            return@withContext Result.failure(IllegalArgumentException(MAX_MP3_ERROR_MESSAGE))
                        }
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open selected audio file."))
                measured
            }

            if (finalSize <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Selected audio file is empty."))
            }
            if (finalSize > MAX_AUDIO_BYTES) {
                return@withContext Result.failure(IllegalArgumentException(MAX_MP3_ERROR_MESSAGE))
            }

            // Compute estimated bitrate from file size & duration if container omitted BITRATE tag.
            if (bitrateKbps <= 0 && durationMs > 0L) {
                bitrateKbps = ((finalSize * 8L) / durationMs).toInt().coerceAtLeast(0)
            }

            val durationSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
            val fallbackTitle = displayName
                .replace(EXT_REGEX, "")
                .replace('_', ' ')
                .trim()
                .ifBlank { "Untitled Track" }

            Result.success(
                PickedMp3Draft(
                    uri = uri,
                    fileName = displayName,
                    title = metaTitle ?: fallbackTitle,
                    artist = metaArtist ?: "Unknown Artist",
                    durationSec = durationSec,
                    durationMs = durationMs.coerceAtLeast(0L),
                    fileSizeBytes = finalSize,
                    mimeType = resolvedMime,
                    fileExtension = resolvedExt,
                    bitrateKbps = bitrateKbps
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inspect picked audio file", e)
            Result.failure(IllegalStateException(e.message ?: "Could not read selected audio file."))
        }
    }

    /**
     * Streams the validated raw audio file losslessly to a temporary cache file (no RAM bloat),
     * uploads to Backblaze B2 (fallback Supabase Storage) with automatic transient retry,
     * saves full metadata to Firestore `shared_music/{trackId}`, and promotes into local cache.
     */
    suspend fun uploadMp3ToVault(
        context: Context,
        draft: PickedMp3Draft,
        editedTitle: String,
        editedArtist: String,
        uploadedByUsername: String,
        onProgress: (Float) -> Unit
    ): Result<SharedTrack> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val trackId = UUID.randomUUID().toString().replace("-", "").take(16)
        val tempFile = File(appCtx.cacheDir, "vault_upload_${trackId}.${draft.fileExtension}")
        try {
            val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Sign in to upload tracks to the Vault."))
            val firestore = FirebaseProvider.getFirestore().getOrThrow()

            val copiedBytes = copyUriToTempFile(appCtx, draft.uri, tempFile, MAX_AUDIO_BYTES)
                ?: return@withContext Result.failure(IllegalArgumentException(MAX_MP3_ERROR_MESSAGE))
            if (copiedBytes <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Selected audio file is empty."))
            }

            onProgress(0.03f)

            // Retry up to 2 attempts on transient network drop with short backoff.
            var lastErr: Throwable? = null
            var uploadResult: MediaStorageService.VaultUploadResult? = null
            for (attempt in 0..1) {
                if (attempt > 0) {
                    delay(900L)
                    onProgress(0.04f)
                }
                val res = storageService.uploadVaultTrack(
                    trackId = trackId,
                    sourceFile = tempFile,
                    fileExtension = draft.fileExtension,
                    contentType = draft.mimeType,
                    onProgress = { pct -> onProgress((0.05f + pct * 0.88f).coerceIn(0.05f, 0.93f)) }
                )
                if (res.isSuccess) {
                    uploadResult = res.getOrNull()
                    break
                } else {
                    lastErr = res.exceptionOrNull()
                }
            }
            val uploaded = uploadResult
                ?: return@withContext Result.failure(
                    lastErr ?: IllegalStateException("Upload failed. Please try again.")
                )

            val finalTitle = editedTitle.trim().take(80).ifBlank { draft.title.ifBlank { "Untitled Track" } }
            val finalArtist = editedArtist.trim().take(60).ifBlank { "Unknown Artist" }
            val cleanUsername = uploadedByUsername.trim().removePrefix("@").ifBlank { "member" }
            val nowMs = System.currentTimeMillis()
            val finalBitrate = if (draft.bitrateKbps > 0) {
                draft.bitrateKbps
            } else if (draft.durationMs > 0L) {
                ((copiedBytes * 8L) / draft.durationMs).toInt().coerceAtLeast(0)
            } else 0

            val track = SharedTrack(
                id = trackId,
                title = finalTitle,
                artist = finalArtist,
                durationSec = draft.durationSec,
                durationMs = draft.durationMs,
                fileSizeBytes = copiedBytes,
                audioUrl = uploaded.publicUrl,
                storageProvider = uploaded.storageProvider,
                storagePath = uploaded.storagePath,
                mimeType = draft.mimeType,
                fileExtension = draft.fileExtension,
                bitrateKbps = finalBitrate,
                uploadedByUid = authUser.uid,
                uploadedByUsername = cleanUsername,
                createdAt = nowMs,
                playCount = 0L
            )

            val docPayload = mapOf(
                "id" to track.id,
                "title" to track.title,
                "artist" to track.artist,
                "durationSec" to track.durationSec,
                "durationMs" to track.durationMs,
                "fileSizeBytes" to track.fileSizeBytes,
                "audioUrl" to track.audioUrl,
                "storageProvider" to track.storageProvider,
                "storagePath" to track.storagePath,
                "mimeType" to track.mimeType,
                "fileExtension" to track.fileExtension,
                "bitrateKbps" to track.bitrateKbps,
                "uploadedByUid" to track.uploadedByUid,
                "uploadedByUsername" to track.uploadedByUsername,
                "createdAt" to track.createdAt,
                "playCount" to 0L
            )

            firestore.collection(COLLECTION_SHARED_MUSIC)
                .document(trackId)
                .set(docPayload)
                .await()

            // Pre-seed local named file cache for zero-bandwidth instant replay.
            runCatching {
                val targetName = cacheFileName(trackId, draft.fileExtension)
                val destDir = File(appCtx.cacheDir, "media_named_cache").apply { mkdirs() }
                val destFile = File(destDir, targetName)
                tempFile.copyTo(destFile, overwrite = true)
            }

            onProgress(1f)
            Result.success(track)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vault audio upload failed", e)
            Result.failure(IllegalStateException(DiagnosticErrorFormatter.format(e, "Could not upload audio to Vault"), e))
        } finally {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    suspend fun incrementPlayCount(trackId: String) = withContext(Dispatchers.IO) {
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return@withContext
        runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrNull() ?: return@runCatching
            firestore.collection(COLLECTION_SHARED_MUSIC)
                .document(cleanId)
                .update("playCount", FieldValue.increment(1L))
                .await()
        }.onFailure { err ->
            Log.d(TAG, "playCount increment skipped for $cleanId: ${err.message}")
        }
    }

    /**
     * Strictly Admin-only deletion (`jbycNE0K3rT07ZJvW8fksmkRyUz2`).
     * Removes Firestore document, backing B2/Supabase object, and local cache.
     */
    suspend fun deleteTrackAsAdmin(context: Context, track: SharedTrack): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
            if (!isVaultAdmin(authUser?.uid)) {
                return@withContext Result.failure(
                    SecurityException("Only Admin can delete tracks from the Music Vault.")
                )
            }

            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            firestore.collection(COLLECTION_SHARED_MUSIC)
                .document(track.id)
                .delete()
                .await()

            val supabasePath = storageService.extractStoragePathFromUrl(track.audioUrl)
                ?: track.storagePath.takeIf { track.storageProvider.equals("supabase", ignoreCase = true) && it.isNotBlank() }
            if (!supabasePath.isNullOrBlank()) {
                runCatching { storageService.deleteMediaFiles(listOf(supabasePath)) }
            } else if (track.storageProvider.equals("b2", ignoreCase = true) && track.storagePath.isNotBlank()) {
                val b2Delete = storageService.deleteVaultTrackFromBackblaze(
                    objectPath = track.storagePath,
                    publicUrl = track.audioUrl
                )
                if (b2Delete.isFailure) {
                    Log.w(TAG, "Vault B2 object cleanup pending/unsupported for ${track.storagePath}: ${b2Delete.exceptionOrNull()?.message}")
                }
            }

            MediaFileCache.evictNamedFile(context.applicationContext, cacheFileName(track.id, track.fileExtension))
            MediaFileCache.evictNamedFile(context.applicationContext, cacheFileName(track.id, "mp3"))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Admin delete track failed for ${track.id}", e)
            Result.failure(IllegalStateException(DiagnosticErrorFormatter.format(e, "Delete failed"), e))
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) "%.1f MB".format(mb) else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }

    fun mimeForExtension(ext: String): String = when (ext.trim().lowercase().removePrefix(".")) {
        "m4a", "mp4" -> "audio/mp4"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "ogg" -> "audio/ogg"
        else -> "audio/mpeg"
    }

    private fun inferExtensionFromPath(path: String): String {
        val clean = path.substringBefore('?').substringBefore('#')
        val ext = EXT_REGEX.find(clean)?.groupValues?.getOrNull(1)?.lowercase()
        return if (ext != null && ext in SUPPORTED_EXTENSIONS) ext else "mp3"
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, target: File, maxBytes: Long): Long? {
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        runCatching { target.delete() }
                        return null
                    }
                    output.write(buf, 0, read)
                }
                output.flush()
                return total
            }
        } ?: error("Could not read selected audio file.")
    }
}
