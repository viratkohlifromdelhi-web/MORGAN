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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Collaborative Community Music Vault repository:
 * - Real-time Firestore listener on `shared_music` in Morgan's named Firestore DB.
 * - Safe `.mp3` metadata inspection (`MediaMetadataRetriever`) + 15 MB size enforcement.
 * - Uploads via Backblaze B2 (`B2_PRESIGN_URL`) with automatic Supabase Storage fallback.
 * - Strict Admin-only deletion (`jbycNE0K3rT07ZJvW8fksmkRyUz2`) with storage + local cache cleanup.
 */
object SharedMusicRepository {
    private const val TAG = "SharedMusicRepository"
    const val COLLECTION_SHARED_MUSIC = "shared_music"
    const val ADMIN_UID = "jbycNE0K3rT07ZJvW8fksmkRyUz2"
    const val MAX_MP3_BYTES = 15L * 1024L * 1024L // 15 MB (15,728,640 bytes)
    const val MAX_MP3_ERROR_MESSAGE = "Max MP3 size is 15 MB"

    private val storageService: MediaStorageService by lazy { MediaStorageService() }

    @Volatile
    private var cachedTracks: List<SharedTrack> = emptyList()

    fun isVaultAdmin(uid: String?): Boolean = uid?.trim() == ADMIN_UID

    fun cacheFileName(trackId: String): String {
        val safeId = trackId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
        return "music_${safeId}.mp3"
    }

    fun getLastCachedTracks(): List<SharedTrack> = cachedTracks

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
                        SharedTrack(
                            id = doc.getString("id")?.trim().takeIf { !it.isNullOrBlank() } ?: doc.id,
                            title = title,
                            artist = doc.getString("artist")?.trim().orEmpty().ifBlank { "Unknown Artist" },
                            durationSec = (doc.getLong("durationSec") ?: 0L).toInt().coerceAtLeast(0),
                            fileSizeBytes = (doc.getLong("fileSizeBytes") ?: 0L).coerceAtLeast(0L),
                            audioUrl = audioUrl,
                            storageProvider = doc.getString("storageProvider")?.trim().orEmpty().ifBlank { "b2" },
                            storagePath = doc.getString("storagePath")?.trim().orEmpty(),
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
     * Validates a SAF-picked document URI (`OpenDocument`) to ensure it is a valid `.mp3`
     * under 15 MB and extracts embedded ID3 `title`, `artist`, and `durationSec` on `Dispatchers.IO`.
     */
    suspend fun inspectPickedMp3(context: Context, uri: Uri): Result<PickedMp3Draft> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.applicationContext.contentResolver
            val mimeType = runCatching { resolver.getType(uri) }.getOrNull().orEmpty().lowercase()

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

            val isMp3Mime = mimeType == "audio/mpeg" || mimeType == "audio/mp3" || mimeType == "audio/x-mpeg"
            val isMp3Extension = displayName.lowercase().endsWith(".mp3")
            if (!isMp3Mime && !isMp3Extension) {
                return@withContext Result.failure(IllegalArgumentException("Please select an .MP3 audio file."))
            }

            if (reportedSize > MAX_MP3_BYTES) {
                return@withContext Result.failure(IllegalArgumentException(MAX_MP3_ERROR_MESSAGE))
            }

            var metaTitle: String? = null
            var metaArtist: String? = null
            var durationSec = 0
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
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                durationSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
            } catch (e: Throwable) {
                Log.w(TAG, "MediaMetadataRetriever fallback for $displayName: ${e.message}")
            } finally {
                runCatching { retriever.release() }
            }

            // If cursor did not expose exact byte size, measure quickly up to MAX_MP3_BYTES + 1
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
                        if (measured > MAX_MP3_BYTES) {
                            return@withContext Result.failure(IllegalArgumentException(MAX_MP3_ERROR_MESSAGE))
                        }
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open selected MP3 file."))
                measured
            }

            if (finalSize <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Selected MP3 file is empty."))
            }
            if (finalSize > MAX_MP3_BYTES) {
                return@withContext Result.failure(IllegalArgumentException(MAX_MP3_ERROR_MESSAGE))
            }

            val fallbackTitle = displayName
                .replace(Regex("\\.mp3$", RegexOption.IGNORE_CASE), "")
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
                    fileSizeBytes = finalSize
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inspect picked MP3", e)
            Result.failure(IllegalStateException(e.message ?: "Could not read selected MP3 file."))
        }
    }

    /**
     * Reads the validated `.mp3` bytes, uploads to Backblaze B2 (fallback Supabase Storage),
     * saves the track metadata to Firestore `shared_music/{trackId}`, and pre-seeds `MediaFileCache`.
     */
    suspend fun uploadMp3ToVault(
        context: Context,
        draft: PickedMp3Draft,
        editedTitle: String,
        editedArtist: String,
        uploadedByUsername: String,
        onProgress: (Float) -> Unit
    ): Result<SharedTrack> = withContext(Dispatchers.IO) {
        try {
            val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Sign in to upload tracks to the Vault."))
            val firestore = FirebaseProvider.getFirestore().getOrThrow()

            val bytes = readUriBytesWithCap(context.applicationContext, draft.uri, MAX_MP3_BYTES)
                ?: return@withContext Result.failure(IllegalArgumentException(MAX_MP3_ERROR_MESSAGE))
            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Selected MP3 file is empty."))
            }

            val trackId = UUID.randomUUID().toString().replace("-", "").take(16)
            onProgress(0.03f)

            val uploadResult = storageService.uploadVaultTrack(
                trackId = trackId,
                bytes = bytes,
                onProgress = { pct -> onProgress((0.05f + pct * 0.88f).coerceIn(0.05f, 0.93f)) }
            ).getOrElse { err ->
                return@withContext Result.failure(err)
            }

            val finalTitle = editedTitle.trim().take(80).ifBlank { draft.title.ifBlank { "Untitled Track" } }
            val finalArtist = editedArtist.trim().take(60).ifBlank { "Unknown Artist" }
            val cleanUsername = uploadedByUsername.trim().removePrefix("@").ifBlank { "member" }
            val nowMs = System.currentTimeMillis()

            val track = SharedTrack(
                id = trackId,
                title = finalTitle,
                artist = finalArtist,
                durationSec = draft.durationSec,
                fileSizeBytes = bytes.size.toLong(),
                audioUrl = uploadResult.publicUrl,
                storageProvider = uploadResult.storageProvider,
                storagePath = uploadResult.storagePath,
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
                "fileSizeBytes" to track.fileSizeBytes,
                "audioUrl" to track.audioUrl,
                "storageProvider" to track.storageProvider,
                "storagePath" to track.storagePath,
                "uploadedByUid" to track.uploadedByUid,
                "uploadedByUsername" to track.uploadedByUsername,
                "createdAt" to track.createdAt,
                "playCount" to 0L
            )

            firestore.collection(COLLECTION_SHARED_MUSIC)
                .document(trackId)
                .set(docPayload)
                .await()

            // Pre-seed local cache so immediate replay uses 0 KB bandwidth.
            MediaFileCache.writeNamedFileBytes(
                context = context.applicationContext,
                fileName = cacheFileName(trackId),
                bytes = bytes
            )

            onProgress(1f)
            Result.success(track)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vault MP3 upload failed", e)
            Result.failure(IllegalStateException(DiagnosticErrorFormatter.format(e, "Could not upload MP3 to Vault"), e))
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
     * Removes Firestore document, removes backing Supabase file if applicable, and evicts local cache.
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

            // Remove backing file from Supabase Storage or Backblaze B2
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

            // Evict any locally cached MP3 copy
            MediaFileCache.evictNamedFile(context.applicationContext, cacheFileName(track.id))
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

    private fun readUriBytesWithCap(context: Context, uri: Uri, maxBytes: Long): ByteArray? {
        val output = ByteArrayOutputStream()
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                output.write(buf, 0, read)
            }
        } ?: error("Could not read selected MP3 file.")
        return output.toByteArray()
    }
}
