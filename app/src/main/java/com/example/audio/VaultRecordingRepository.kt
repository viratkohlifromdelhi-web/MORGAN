package com.example.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.StatFs
import android.util.Log
import com.example.data.FirebaseProvider
import com.example.data.MediaFileCache
import com.example.data.MediaStorageService
import com.example.data.MorganHttpClient
import com.example.data.SharedMusicRepository
import com.example.history.MatchHistoryRepository
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local-first Music Vault Game Recordings repository.
 *
 * - Saving a game recording stores the primary copy durably inside
 *   `filesDir/music_vault_recordings/` (never `cacheDir`), extracts real audio metadata via
 *   [MediaMetadataRetriever] (with `.release()` in `finally`), and indexes it atomically via
 *   temp-file + `renameTo` in `manifest.json` with full [RecordingSyncState] tracking.
 * - Optional scoped-storage device copy export is delegated to [MediaStoreAudioExporter].
 * - `observeRecordings()` emits local recordings immediately (even offline or signed out)
 *   and merges remote Firestore `vaultRecordings` by `recordingId`.
 * - Missing local files downgrade gracefully to `CLOUD_ONLY` when a remote URL exists, or
 *   prune cleanly when purely local.
 */
object VaultRecordingRepository {
    private const val TAG = "VaultRecordingRepo"
    const val COLLECTION_VAULT_RECORDINGS = "vaultRecordings"
    const val LOCAL_STORAGE_PROVIDER = VaultRecordingItem.LOCAL_STORAGE_PROVIDER
    const val LOCAL_DIR_NAME = "music_vault_recordings"
    const val MANIFEST_FILE_NAME = "manifest.json"
    const val FAVORITES_FILE_NAME = "favorites.json"
    const val MIN_RECORDING_BYTES = 1024L
    private const val STREAM_BUFFER_BYTES = 8 * 1024
    private const val MAX_TITLE_LEN = 120
    private val ALLOWED_EXTENSIONS = setOf("m4a", "aac", "wav", "mp4", "mp3", "ogg", "flac")

    private val storageService by lazy { MediaStorageService() }
    private val downloadClient by lazy {
        MorganHttpClient.base.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
    private val manifestLock = Any()
    private val localLoaded = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var loadedVaultDirPath: String? = null

    private val _localRecordings = MutableStateFlow<List<VaultRecordingItem>>(emptyList())
    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    @Volatile
    private var cachedRemoteRecordings: List<VaultRecordingItem> = emptyList()

    @Volatile
    private var cachedRecordings: List<VaultRecordingItem> = emptyList()

    fun vaultDir(context: Context): File =
        File(context.applicationContext.filesDir, LOCAL_DIR_NAME).apply { mkdirs() }

    /**
     * Initializes the local manifest store from `filesDir/music_vault_recordings/manifest.json`.
     * Safe to call repeatedly; reloads automatically if the app context directory changes.
     */
    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val dir = vaultDir(ctx)
        if (!localLoaded.get() || loadedVaultDirPath != dir.absolutePath) {
            reloadLocalManifestFromDir(dir)
        }
    }

    /**
     * Re-runs local file integrity checks (e.g., when opening the Music Vault tab) so any
     * externally deleted files downgrade gracefully to `CLOUD_ONLY` without crashing.
     */
    suspend fun verifyIntegrity(context: Context): List<VaultRecordingItem> =
        withContext(Dispatchers.IO) {
            val ctx = context.applicationContext
            appContext = ctx
            reloadLocalManifestFromDir(vaultDir(ctx))
        }

    fun getLastCached(): List<VaultRecordingItem> = cachedRecordings

    fun listLocalRecordings(context: Context): List<VaultRecordingItem> {
        init(context)
        return _localRecordings.value
    }

    fun getLocalRecordingsForMatch(context: Context, matchId: String): List<VaultRecordingItem> {
        val cleanMatch = matchId.trim()
        if (cleanMatch.isBlank()) return emptyList()
        init(context)
        return _localRecordings.value.filter { it.matchId == cleanMatch }
    }

    /**
     * Saves a recorded audio file durably inside the app-owned Music Vault directory and
     * updates the atomic local manifest. Optionally streams a copy to device MediaStore.
     */
    suspend fun saveLocalRecording(
        context: Context,
        pending: PendingSavedRecording,
        editedTitle: String,
        recorderUsername: String,
        recorderPhotoUrl: String = "",
        linkToMatch: Boolean = false,
        recordingId: String? = null,
        exportToDevice: Boolean = false
    ): Result<VaultRecordingItem> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        init(appCtx)
        val dir = vaultDir(appCtx)
        val currentUid = runCatching {
            FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
        }.getOrDefault("")
        val saveResult = saveLocalRecordingToDir(
            dir = dir,
            pending = pending,
            editedTitle = editedTitle,
            recorderUsername = recorderUsername,
            recorderPhotoUrl = recorderPhotoUrl,
            linkToMatch = linkToMatch,
            recorderUid = currentUid,
            recordingId = recordingId,
            waitForFlush = true,
            durationResolver = { file -> probeAudioDurationMs(file) },
            metadataResolver = { file -> extractAudioMetadata(file) },
            minFileBytes = MIN_RECORDING_BYTES
        )
        if (exportToDevice && saveResult.isSuccess) {
            val saved = saveResult.getOrThrow()
            val exportRes = exportRecordingToDevice(appCtx, saved)
            if (exportRes.isSuccess) {
                val uri = exportRes.getOrThrow()
                return@withContext Result.success(saved.copy(mediaStoreUri = uri))
            }
        }
        saveResult
    }

    /**
     * Synchronous local-only save used strictly from service teardown paths (e.g. `onTaskRemoved`)
     * so an in-progress recording is preserved in the Music Vault before process exit.
     */
    fun saveLocalRecordingBlocking(
        context: Context,
        pending: PendingSavedRecording,
        editedTitle: String = pending.suggestedTitle,
        recorderUsername: String = "me",
        recorderPhotoUrl: String = "",
        linkToMatch: Boolean = pending.matchId.isNotBlank()
    ): Result<VaultRecordingItem> {
        val appCtx = context.applicationContext
        init(appCtx)
        val dir = vaultDir(appCtx)
        val currentUid = runCatching {
            FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
        }.getOrDefault("")
        return saveLocalRecordingToDir(
            dir = dir,
            pending = pending,
            editedTitle = editedTitle,
            recorderUsername = recorderUsername,
            recorderPhotoUrl = recorderPhotoUrl,
            linkToMatch = linkToMatch,
            recorderUid = currentUid,
            recordingId = null,
            waitForFlush = false,
            durationResolver = { file -> probeAudioDurationMs(file) },
            metadataResolver = { file -> extractAudioMetadata(file) },
            minFileBytes = 1L
        )
    }

    internal fun saveLocalRecordingToDir(
        dir: File,
        pending: PendingSavedRecording,
        editedTitle: String,
        recorderUsername: String,
        recorderPhotoUrl: String = "",
        linkToMatch: Boolean = false,
        recorderUid: String = "",
        recordingId: String? = null,
        waitForFlush: Boolean = false,
        durationResolver: ((File) -> Long)? = null,
        metadataResolver: ((File) -> VaultAudioMetadata)? = null,
        minFileBytes: Long = 1L
    ): Result<VaultRecordingItem> = runCatching {
        dir.mkdirs()
        val sourceFile = File(pending.localFilePath)
        if (waitForFlush && (!sourceFile.exists() || sourceFile.length() <= minFileBytes)) {
            // Agora CHANNEL_MIX flushes its AAC trailer asynchronously after stopAudioRecording().
            val deadline = System.currentTimeMillis() + 600L
            while (System.currentTimeMillis() < deadline && (!sourceFile.exists() || sourceFile.length() <= minFileBytes)) {
                runCatching { Thread.sleep(100L) }
            }
        }
        val threshold = minFileBytes.coerceAtLeast(0L)
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            throw IllegalStateException("Recording file is empty or missing.")
        }
        if (threshold > 1L && sourceFile.length() <= threshold) {
            throw IllegalStateException("Recording file is too small or corrupted (${sourceFile.length()} bytes).")
        }

        val cleanId = recordingId?.trim()?.replace(Regex("[^A-Za-z0-9_-]"), "_")
            ?.takeIf { it.isNotBlank() }
            ?: "rec_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val ext = pending.fileExtension.trim().lowercase(Locale.US).removePrefix(".")
            .takeIf { it in ALLOWED_EXTENSIONS }
            ?: sourceFile.extension.lowercase(Locale.US).takeIf { it in ALLOWED_EXTENSIONS }
            ?: pending.quality.extension
        val destFile = File(dir, "$cleanId.$ext")

        if (sourceFile.canonicalPath != destFile.canonicalPath) {
            val tmpDest = File(dir, "$cleanId.$ext.tmp")
            try {
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(tmpDest).use { output ->
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                        runCatching { output.fd.sync() }
                    }
                }
                if (!tmpDest.exists() || tmpDest.length() <= 0L || (threshold > 1L && tmpDest.length() <= threshold)) {
                    throw IllegalStateException("Failed to copy recording into local Music Vault.")
                }
                if (destFile.exists()) destFile.delete()
                if (!tmpDest.renameTo(destFile)) {
                    tmpDest.copyTo(destFile, overwrite = true)
                    tmpDest.delete()
                }
            } catch (err: Throwable) {
                runCatching { if (tmpDest.exists()) tmpDest.delete() }
                throw err
            }
        }

        if (!destFile.exists() || destFile.length() <= 0L) {
            throw IllegalStateException("Saved local recording file is empty.")
        }

        val probedMeta = metadataResolver?.let { resolver ->
            runCatching { resolver(destFile) }.getOrNull()
        } ?: VaultAudioMetadata()

        val resolvedDurationMs = when {
            pending.durationMs > 0L -> pending.durationMs
            probedMeta.durationMs > 0L -> probedMeta.durationMs
            durationResolver != null -> runCatching { durationResolver(destFile) }.getOrDefault(0L).coerceAtLeast(0L)
            else -> 0L
        }
        val resolvedBitrate = probedMeta.bitrateKbps.takeIf { it > 0 }
            ?: pending.bitrateKbps.takeIf { it > 0 }
            ?: pending.quality.bitrateKbps
        val resolvedSampleRate = probedMeta.sampleRateHz.takeIf { it > 0 }
            ?: pending.sampleRateHz.takeIf { it > 0 }
            ?: pending.quality.sampleRateHz
        val resolvedMime = probedMeta.mimeType.takeIf { it.startsWith("audio/") }
            ?: pending.mimeType.ifBlank { pending.quality.mimeType }

        val cleanTitle = editedTitle.trim().take(MAX_TITLE_LEN)
            .ifBlank { pending.suggestedTitle.trim().take(MAX_TITLE_LEN) }
            .ifBlank { "Game Recording" }
        val cleanUsername = recorderUsername.trim().removePrefix("@").ifBlank { "me" }
        val item = VaultRecordingItem(
            id = cleanId,
            title = cleanTitle,
            gameType = pending.gameType.trim().ifBlank { "GAME" },
            roomCode = pending.roomCode.trim(),
            matchId = if (linkToMatch) pending.matchId.trim() else "",
            captureMode = pending.captureMode.wire,
            qualityLabel = pending.quality.badge,
            mimeType = resolvedMime,
            fileExtension = ext,
            durationMs = resolvedDurationMs,
            fileSizeBytes = destFile.length(),
            bitrateKbps = resolvedBitrate,
            sampleRateHz = resolvedSampleRate,
            audioUrl = toFileUriString(destFile),
            storageProvider = LOCAL_STORAGE_PROVIDER,
            storagePath = destFile.absolutePath,
            recordedByUid = recorderUid.ifBlank { "local" },
            recordedByUsername = cleanUsername,
            recordedByPhotoUrl = recorderPhotoUrl,
            participantNames = pending.participantNames.filter { it.isNotBlank() }.distinct(),
            createdAtMs = pending.recordedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
            uploadStatus = "READY",
            syncState = RecordingSyncState.LOCAL_ONLY.wire,
            localFilePath = destFile.absolutePath
        )

        synchronized(manifestLock) {
            val existing = readManifestEntriesLocked(dir)
                .filterNot { it.id == item.id }
            val updated = (listOf(item) + existing).sortedByDescending { it.createdAtMs }
            writeManifestEntriesLocked(dir, updated)
            publishLocalListLocked(dir, updated)
        }

        // Remove the staging copy in recordings/ or call_recordings/ only after manifest commit.
        if (sourceFile.canonicalPath != destFile.canonicalPath) {
            val parentName = sourceFile.parentFile?.name.orEmpty()
            if (parentName == "recordings" || parentName == "call_recordings") {
                runCatching { sourceFile.delete() }
            }
        }
        item
    }

    internal fun reloadLocalManifestFromDir(dir: File): List<VaultRecordingItem> {
        synchronized(manifestLock) {
            val favs = readFavoriteIdsLocked(dir)
            _favoriteIds.value = favs
            val loaded = readManifestEntriesLocked(dir).map { item ->
                if (item.id in favs && !item.isFavorite) item.copy(isFavorite = true) else item
            }
            publishLocalListLocked(dir, loaded)
            return loaded
        }
    }

    fun observeRecordings(): Flow<List<VaultRecordingItem>> {
        if (!localLoaded.get()) {
            appContext?.let { init(it) }
        }
        val remoteFlow = callbackFlow<List<VaultRecordingItem>> {
            val initialRemote = cachedRemoteRecordings
            trySend(initialRemote)

            val firestore = runCatching { FirebaseProvider.getFirestore().getOrNull() }.getOrNull()
            val authUser = runCatching { FirebaseProvider.getAuth().getOrNull()?.currentUser }.getOrNull()
            if (firestore == null || authUser == null) {
                awaitClose {}
                return@callbackFlow
            }
            val reg = firestore.collection(COLLECTION_VAULT_RECORDINGS)
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "observeRecordings remote error: ${err.message}")
                        return@addSnapshotListener
                    }
                    val parsed = snap?.documents?.mapNotNull { doc ->
                        runCatching { parseDoc(doc.id, doc.data) }.getOrNull()
                    }.orEmpty()
                    cachedRemoteRecordings = parsed
                    trySend(parsed)
                }
            awaitClose { runCatching { reg.remove() } }
        }

        return combine(_localRecordings, remoteFlow, _favoriteIds) { local, remote, favs ->
            val merged = mergeRecordings(local, remote).map { item ->
                val fav = item.isFavorite || item.id in favs
                if (fav != item.isFavorite) item.copy(isFavorite = fav) else item
            }
            cachedRecordings = merged
            merged
        }
    }

    suspend fun fetchRecordingsByIds(ids: List<String>): List<VaultRecordingItem> =
        withContext(Dispatchers.IO) {
            val cleanIds = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return@withContext emptyList()
            if (!localLoaded.get()) {
                appContext?.let { init(it) }
            }
            val localById = _localRecordings.value.associateBy { it.id }
            val cachedById = cachedRecordings.associateBy { it.id }
            val firestore = runCatching { FirebaseProvider.getFirestore().getOrNull() }.getOrNull()
            cleanIds.mapNotNull { id ->
                localById[id]?.let { return@mapNotNull it }
                cachedById[id]?.let { return@mapNotNull it }
                if (firestore == null) return@mapNotNull null
                runCatching {
                    val doc = firestore.collection(COLLECTION_VAULT_RECORDINGS).document(id).get().await()
                    if (doc.exists()) parseDoc(doc.id, doc.data) else null
                }.getOrNull()
            }
        }

    suspend fun saveRecordingMetadata(item: VaultRecordingItem, linkToMatch: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val firestore = FirebaseProvider.getFirestore().getOrThrow()
                firestore.collection(COLLECTION_VAULT_RECORDINGS)
                    .document(item.id)
                    .set(toMap(item), SetOptions.merge())
                    .await()
                if (linkToMatch && item.matchId.isNotBlank()) {
                    MatchHistoryRepository.linkRecordingToMatch(item.matchId, item.id)
                }
                Unit
            }
        }

    suspend fun renameRecording(recordingId: String, newTitle: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanId = recordingId.trim()
                val cleanTitle = newTitle.trim().take(MAX_TITLE_LEN)
                if (cleanId.isBlank() || cleanTitle.isBlank()) {
                    throw IllegalArgumentException("Title cannot be empty.")
                }
                val dir = appContext?.let { vaultDir(it) }
                if (dir != null && _localRecordings.value.any { it.id == cleanId }) {
                    renameLocalRecordingInDir(dir, cleanId, cleanTitle).getOrThrow()
                    // Keep cloud metadata aligned when synced (best-effort).
                    if (_localRecordings.value.firstOrNull { it.id == cleanId }?.hasRemoteCopy == true) {
                        runCatching {
                            FirebaseProvider.getFirestore().getOrNull()
                                ?.collection(COLLECTION_VAULT_RECORDINGS)
                                ?.document(cleanId)
                                ?.update("title", cleanTitle)
                                ?.await()
                        }
                    }
                    return@runCatching
                }
                val firestore = FirebaseProvider.getFirestore().getOrThrow()
                firestore.collection(COLLECTION_VAULT_RECORDINGS)
                    .document(cleanId)
                    .update("title", cleanTitle)
                    .await()
                cachedRemoteRecordings = cachedRemoteRecordings.map {
                    if (it.id == cleanId) it.copy(title = cleanTitle) else it
                }
                cachedRecordings = mergeRecordings(_localRecordings.value, cachedRemoteRecordings)
                Unit
            }
        }

    internal fun renameLocalRecordingInDir(dir: File, recordingId: String, newTitle: String): Result<Unit> =
        runCatching {
            val cleanId = recordingId.trim()
            val cleanTitle = newTitle.trim().take(MAX_TITLE_LEN)
            if (cleanId.isBlank() || cleanTitle.isBlank()) {
                throw IllegalArgumentException("Title cannot be empty.")
            }
            synchronized(manifestLock) {
                val entries = readManifestEntriesLocked(dir)
                if (entries.none { it.id == cleanId }) {
                    throw NoSuchElementException("Local recording not found.")
                }
                val updated = entries.map { item ->
                    if (item.id == cleanId) item.copy(title = cleanTitle) else item
                }
                writeManifestEntriesLocked(dir, updated)
                publishLocalListLocked(dir, updated)
            }
        }

    fun canManage(item: VaultRecordingItem, currentUid: String): Boolean =
        item.isLocal || item.hasLocalCopy || (currentUid.isNotBlank() &&
            (item.recordedByUid == currentUid || SharedMusicRepository.isVaultAdmin(currentUid)))

    suspend fun toggleFavorite(context: Context, recordingId: String): Boolean =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            init(appCtx)
            toggleFavoriteInDir(vaultDir(appCtx), recordingId)
        }

    internal fun toggleFavoriteInDir(dir: File, recordingId: String): Boolean {
        val cleanId = recordingId.trim()
        if (cleanId.isBlank()) return false
        synchronized(manifestLock) {
            val currentFavs = readFavoriteIdsLocked(dir).toMutableSet()
            val nowFav = if (cleanId in currentFavs) {
                currentFavs.remove(cleanId)
                false
            } else {
                currentFavs.add(cleanId)
                true
            }
            writeFavoriteIdsLocked(dir, currentFavs)
            _favoriteIds.value = currentFavs
            val entries = readManifestEntriesLocked(dir)
            if (entries.any { it.id == cleanId }) {
                val updated = entries.map { item ->
                    if (item.id == cleanId) item.copy(isFavorite = nowFav) else item
                }
                writeManifestEntriesLocked(dir, updated)
                publishLocalListLocked(dir, updated)
            } else {
                cachedRecordings = cachedRecordings.map {
                    if (it.id == cleanId) it.copy(isFavorite = nowFav) else it
                }
            }
            return nowFav
        }
    }

    suspend fun exportRecordingToDevice(context: Context, item: VaultRecordingItem): Result<String> =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            init(appCtx)
            val localFile = resolveLocalFile(item)?.takeIf { it.exists() && it.length() > 0L }
                ?: return@withContext Result.failure(IllegalStateException("Local recording file is missing."))
            val exportRes = MediaStoreAudioExporter.exportToDevice(
                context = appCtx,
                sourceFile = localFile,
                title = item.title,
                extension = item.fileExtension,
                mimeType = item.mimeType,
                durationMs = item.durationMs,
                recorderUsername = item.recordedByUsername
            )
            exportRes.onSuccess { uri ->
                updateManifestEntryInDir(
                    dir = vaultDir(appCtx),
                    recordingId = item.id
                ) { it.copy(mediaStoreUri = uri) }
            }
            exportRes
        }

    suspend fun downloadCloudRecording(
        context: Context,
        item: VaultRecordingItem,
        onProgress: (Int) -> Unit = {}
    ): Result<VaultRecordingItem> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            init(appCtx)
            val url = item.effectiveRemoteUrl
            if (url.isBlank()) {
                throw IllegalStateException("No cloud backup URL available for this recording.")
            }
            val dir = vaultDir(appCtx)
            val ext = item.fileExtension.trim().lowercase(Locale.US).removePrefix(".")
                .takeIf { it in ALLOWED_EXTENSIONS } ?: "m4a"
            val destFile = File(dir, "${item.id}.$ext")
            val tmpFile = File(dir, "${item.id}.$ext.dl.tmp")
            val req = Request.Builder().url(url).build()
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${resp.code}).")
                }
                val body = resp.body ?: throw IllegalStateException("Empty download response.")
                val total = body.contentLength()
                var written = 0L
                var lastPct = -1
                try {
                    body.byteStream().use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buffer = ByteArray(STREAM_BUFFER_BYTES)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                written += read
                                if (total > 0L) {
                                    val pct = ((written * 100L) / total).toInt().coerceIn(0, 100)
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        onProgress(pct)
                                    }
                                }
                            }
                            output.flush()
                            runCatching { output.fd.sync() }
                        }
                    }
                    if (!tmpFile.exists() || tmpFile.length() <= 0L) {
                        throw IllegalStateException("Downloaded file was empty.")
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!tmpFile.renameTo(destFile)) {
                        tmpFile.copyTo(destFile, overwrite = true)
                        tmpFile.delete()
                    }
                } catch (err: Throwable) {
                    runCatching { if (tmpFile.exists()) tmpFile.delete() }
                    throw err
                }
            }

            val meta = extractAudioMetadata(destFile)
            val synced = item.copy(
                audioUrl = toFileUriString(destFile),
                storageProvider = LOCAL_STORAGE_PROVIDER,
                storagePath = destFile.absolutePath,
                localFilePath = destFile.absolutePath,
                remoteUrl = url,
                storageKey = item.storageKey.ifBlank { item.storagePath.takeUnless { it.startsWith("/") }.orEmpty() },
                fileSizeBytes = destFile.length(),
                durationMs = meta.durationMs.takeIf { it > 0L } ?: item.durationMs,
                bitrateKbps = meta.bitrateKbps.takeIf { it > 0 } ?: item.bitrateKbps,
                sampleRateHz = meta.sampleRateHz.takeIf { it > 0 } ?: item.sampleRateHz,
                mimeType = meta.mimeType.takeIf { it.startsWith("audio/") } ?: item.mimeType,
                syncState = RecordingSyncState.SYNCED.wire,
                uploadStatus = "READY",
                uploadProgress = 100,
                errorMessage = ""
            )
            synchronized(manifestLock) {
                val existing = readManifestEntriesLocked(dir).filterNot { it.id == synced.id }
                val updated = (listOf(synced) + existing).sortedByDescending { it.createdAtMs }
                writeManifestEntriesLocked(dir, updated)
                publishLocalListLocked(dir, updated)
            }
            synced
        }
    }

    /**
     * Explicit user-initiated cloud upload/retry for a single local recording.
     * Never deletes or hides the local copy when cloud upload fails or is unconfigured.
     */
    suspend fun uploadRecordingToCloud(
        context: Context,
        item: VaultRecordingItem,
        onProgress: (Int) -> Unit = {}
    ): Result<VaultRecordingItem> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        init(appCtx)
        val dir = vaultDir(appCtx)
        val localFile = resolveLocalFile(item)?.takeIf { it.exists() && it.length() > 0L }
            ?: return@withContext Result.failure(IllegalStateException("Local recording file is missing."))
        val authUid = runCatching { FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty() }.getOrDefault("")
        if (authUid.isBlank()) {
            val msg = "Sign in to back up recordings."
            markSyncStateInDir(dir, item.id, RecordingSyncState.UPLOAD_FAILED, 0, errorMessage = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }
        markSyncStateInDir(dir, item.id, RecordingSyncState.UPLOADING, 2, errorMessage = "")
        val uploadRes = storageService.uploadVaultRecordingStream(
            recordingId = item.id,
            sourceFile = localFile,
            fileExtension = item.fileExtension,
            contentType = item.mimeType,
            onProgress = { pct ->
                val intPct = (pct * 100f).toInt().coerceIn(0, 100)
                onProgress(intPct)
                markSyncStateInDir(dir, item.id, RecordingSyncState.UPLOADING, intPct, errorMessage = "")
            }
        )
        val uploaded = uploadRes.getOrElse { err ->
            val msg = err.message?.take(140) ?: "Upload failed — saved locally."
            markSyncStateInDir(dir, item.id, RecordingSyncState.UPLOAD_FAILED, 0, errorMessage = msg)
            return@withContext Result.failure(err)
        }

        val cloudDoc = item.copy(
            audioUrl = uploaded.publicUrl,
            remoteUrl = uploaded.publicUrl,
            storageProvider = uploaded.storageProvider,
            storagePath = uploaded.storagePath,
            storageKey = uploaded.storagePath,
            recordedByUid = authUid,
            syncState = RecordingSyncState.SYNCED.wire,
            uploadStatus = "READY",
            uploadProgress = 100,
            errorMessage = ""
        )
        saveRecordingMetadata(cloudDoc, linkToMatch = item.matchId.isNotBlank())

        val localMerged = item.copy(
            remoteUrl = uploaded.publicUrl,
            storageKey = uploaded.storagePath,
            recordedByUid = authUid,
            syncState = RecordingSyncState.SYNCED.wire,
            uploadStatus = "READY",
            uploadProgress = 100,
            errorMessage = ""
        )
        updateManifestEntryInDir(dir, item.id) { localMerged }
        Result.success(localMerged)
    }

    /**
     * Attempts to upload all `LOCAL_ONLY` / `UPLOAD_FAILED` local recordings.
     * Returns `(succeededCount, failedCount)`.
     */
    suspend fun uploadAllPending(context: Context): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        init(appCtx)
        val pending = _localRecordings.value.filter {
            val st = it.syncStateEnum
            st == RecordingSyncState.LOCAL_ONLY || st == RecordingSyncState.UPLOAD_FAILED
        }
        var ok = 0
        var fail = 0
        for (item in pending) {
            if (uploadRecordingToCloud(appCtx, item).isSuccess) ok++ else fail++
        }
        ok to fail
    }

    internal fun markSyncStateInDir(
        dir: File,
        recordingId: String,
        syncState: RecordingSyncState,
        uploadProgress: Int = 0,
        remoteUrl: String? = null,
        storageKey: String? = null,
        mediaStoreUri: String? = null,
        errorMessage: String? = null
    ) {
        val uploadStatus = when (syncState) {
            RecordingSyncState.UPLOADING -> "UPLOADING"
            RecordingSyncState.UPLOAD_FAILED -> "FAILED"
            else -> "READY"
        }
        updateManifestEntryInDir(dir, recordingId) { current ->
            current.copy(
                syncState = syncState.wire,
                uploadStatus = uploadStatus,
                uploadProgress = uploadProgress.coerceIn(0, 100),
                remoteUrl = remoteUrl ?: current.remoteUrl,
                storageKey = storageKey ?: current.storageKey,
                mediaStoreUri = mediaStoreUri ?: current.mediaStoreUri,
                errorMessage = errorMessage ?: current.errorMessage
            )
        }
    }

    private fun updateManifestEntryInDir(
        dir: File,
        recordingId: String,
        transform: (VaultRecordingItem) -> VaultRecordingItem
    ) {
        synchronized(manifestLock) {
            val entries = readManifestEntriesLocked(dir)
            if (entries.none { it.id == recordingId }) return
            val updated = entries.map { item ->
                if (item.id == recordingId) transform(item) else item
            }
            writeManifestEntriesLocked(dir, updated)
            publishLocalListLocked(dir, updated)
        }
    }

    suspend fun deleteRecording(
        item: VaultRecordingItem,
        deleteDeviceCopy: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = appContext
            if (item.isLocal || item.hasLocalCopy) {
                val dir = ctx?.let { vaultDir(it) }
                    ?: resolveLocalFile(item)?.parentFile
                    ?: throw IllegalStateException("Local Music Vault storage is unavailable.")
                runCatching { VaultRecordingPlayer.stopIfPlaying(item.id) }
                deleteLocalRecordingInDir(dir, item).getOrThrow()
                if (deleteDeviceCopy && ctx != null && item.mediaStoreUri.isNotBlank()) {
                    MediaStoreAudioExporter.deleteExportedCopy(ctx, item.mediaStoreUri)
                }
                return@runCatching
            }
            val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            if (!canManage(item, authUid)) {
                throw SecurityException("Only the recorder or Admin can delete this recording.")
            }
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            firestore.collection(COLLECTION_VAULT_RECORDINGS)
                .document(item.id)
                .delete()
                .await()
            if (item.storageProvider.equals("b2", ignoreCase = true) && item.storagePath.isNotBlank()) {
                runCatching {
                    storageService.deleteVaultTrackFromBackblaze(item.storagePath, item.effectiveRemoteUrl.ifBlank { item.audioUrl })
                }
            }
            if (deleteDeviceCopy && ctx != null && item.mediaStoreUri.isNotBlank()) {
                MediaStoreAudioExporter.deleteExportedCopy(ctx, item.mediaStoreUri)
            }
            cachedRemoteRecordings = cachedRemoteRecordings.filterNot { it.id == item.id }
            cachedRecordings = mergeRecordings(_localRecordings.value, cachedRemoteRecordings)
            Unit
        }
    }

    internal fun deleteLocalRecordingInDir(dir: File, item: VaultRecordingItem): Result<Unit> =
        runCatching {
            resolveLocalFile(item)?.let { file ->
                runCatching { if (file.exists()) file.delete() }
            }
            synchronized(manifestLock) {
                val updated = readManifestEntriesLocked(dir).filterNot { it.id == item.id }
                writeManifestEntriesLocked(dir, updated)
                publishLocalListLocked(dir, updated)
            }
        }

    fun computeStorageSummary(context: Context): VaultStorageSummary {
        val appCtx = context.applicationContext
        init(appCtx)
        val localItems = _localRecordings.value
        val onDevice = localItems.filter { it.hasLocalCopy }
        val localBytes = onDevice.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        val pendingCount = onDevice.count {
            it.syncStateEnum == RecordingSyncState.LOCAL_ONLY ||
                it.syncStateEnum == RecordingSyncState.UPLOAD_FAILED
        }
        val freeBytes = runCatching {
            val stat = StatFs(vaultDir(appCtx).absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        }.getOrDefault(0L)
        val cacheBytes = dirSizeBytes(File(appCtx.cacheDir, "music_cache")) +
            dirSizeBytes(File(appCtx.cacheDir, "vault_recordings_cache")) +
            dirSizeBytes(MediaFileCache.cacheDirectory(appCtx))
        return VaultStorageSummary(
            localClipCount = onDevice.size,
            localTotalBytes = localBytes,
            freeSpaceBytes = freeBytes,
            cacheBytes = cacheBytes,
            pendingUploadCount = pendingCount
        )
    }

    /**
     * Safely deletes disposable stream caches ONLY — never touches `filesDir/music_vault_recordings/`.
     */
    suspend fun clearCachedStreamFiles(context: Context): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        var cleared = 0L
        val safeCacheDirs = listOf(
            File(appCtx.cacheDir, "music_cache"),
            File(appCtx.cacheDir, "vault_recordings_cache"),
            MediaFileCache.cacheDirectory(appCtx)
        )
        for (dir in safeCacheDirs) {
            if (!dir.exists()) continue
            dir.walkBottomUp().forEach { f ->
                if (f.isFile) {
                    val len = f.length()
                    if (runCatching { f.delete() }.getOrDefault(false)) {
                        cleared += len
                    }
                }
            }
        }
        cleared
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    internal fun toFileUriString(file: File): String {
        val raw = file.toURI().toString()
        return if (raw.startsWith("file:/") && !raw.startsWith("file:///")) {
            "file:///" + raw.removePrefix("file:/")
        } else {
            raw
        }
    }

    internal fun resolveLocalFile(item: VaultRecordingItem): File? {
        if (item.localFilePath.isNotBlank()) {
            val f = File(item.localFilePath)
            if (f.isAbsolute) return f
        }
        if (item.storagePath.isNotBlank()) {
            val f = File(item.storagePath)
            if (f.isAbsolute) return f
        }
        if (item.audioUrl.startsWith("file:", ignoreCase = true)) {
            return runCatching {
                File(java.net.URI(item.audioUrl))
            }.getOrElse {
                runCatching { Uri.parse(item.audioUrl).path?.let(::File) }.getOrNull()
            }
        }
        return null
    }

    internal fun mergeRecordings(
        local: List<VaultRecordingItem>,
        remote: List<VaultRecordingItem>
    ): List<VaultRecordingItem> {
        val byId = LinkedHashMap<String, VaultRecordingItem>(remote.size + local.size)
        for (item in remote) {
            if (item.id.isNotBlank()) {
                val remoteUrl = item.effectiveRemoteUrl
                val normalized = item.copy(
                    remoteUrl = remoteUrl,
                    syncState = if (item.syncState.isBlank()) {
                        RecordingSyncState.CLOUD_ONLY.wire
                    } else {
                        item.syncState
                    }
                )
                byId[item.id] = normalized
            }
        }
        for (localItem in local) {
            if (localItem.id.isBlank()) continue
            val existingRemote = byId[localItem.id]
            if (existingRemote == null) {
                byId[localItem.id] = localItem
            } else {
                val combinedRemoteUrl = localItem.effectiveRemoteUrl.ifBlank { existingRemote.effectiveRemoteUrl }
                val combinedStorageKey = localItem.storageKey
                    .ifBlank { existingRemote.storageKey }
                    .ifBlank { existingRemote.storagePath.takeUnless { it.startsWith("/") }.orEmpty() }
                val localStillExists = localItem.hasLocalCopy && localItem.syncStateEnum != RecordingSyncState.CLOUD_ONLY
                val nextSyncState = when {
                    localStillExists && localItem.syncStateEnum == RecordingSyncState.UPLOADING -> RecordingSyncState.UPLOADING
                    localStillExists && combinedRemoteUrl.isNotBlank() -> RecordingSyncState.SYNCED
                    localStillExists -> localItem.syncStateEnum
                    else -> RecordingSyncState.CLOUD_ONLY
                }
                byId[localItem.id] = localItem.copy(
                    remoteUrl = combinedRemoteUrl,
                    storageKey = combinedStorageKey,
                    syncState = nextSyncState.wire,
                    isFavorite = localItem.isFavorite || existingRemote.isFavorite,
                    audioUrl = if (localStillExists) localItem.audioUrl else combinedRemoteUrl.ifBlank { localItem.audioUrl }
                )
            }
        }
        return byId.values.sortedWith(
            compareByDescending<VaultRecordingItem> { it.createdAtMs }
                .thenBy { it.id }
        )
    }

    private fun publishLocalListLocked(dir: File, items: List<VaultRecordingItem>) {
        loadedVaultDirPath = dir.absolutePath
        localLoaded.set(true)
        _localRecordings.value = items
        cachedRecordings = mergeRecordings(items, cachedRemoteRecordings)
    }

    private fun readManifestEntriesLocked(dir: File): List<VaultRecordingItem> {
        val manifestFile = File(dir, MANIFEST_FILE_NAME)
        if (!manifestFile.exists() || manifestFile.length() <= 0L) return emptyList()
        val raw = runCatching { manifestFile.readText(Charsets.UTF_8) }.getOrElse {
            runCatching { Log.w(TAG, "Failed reading local recordings manifest: ${it.message}") }
            return emptyList()
        }
        val parsed = runCatching { LocalManifestCodec.decode(raw) }.getOrElse {
            runCatching { Log.w(TAG, "Failed parsing local recordings manifest: ${it.message}") }
            return emptyList()
        }
        var changed = false
        val valid = parsed.mapNotNull { item ->
            val fallbackLocal = File(dir, "${item.id}.${item.fileExtension.ifBlank { "m4a" }}")
            val candidate = resolveLocalFile(item) ?: fallbackLocal
            val hasDiskFile = candidate.exists() && candidate.isFile && candidate.length() > 0L
            if (hasDiskFile) {
                val resolvedSync = when (item.syncStateEnum) {
                    RecordingSyncState.CLOUD_ONLY ->
                        if (item.hasRemoteCopy) RecordingSyncState.SYNCED else RecordingSyncState.LOCAL_ONLY
                    else -> item.syncStateEnum
                }
                val resolvedUploadStatus = when (resolvedSync) {
                    RecordingSyncState.UPLOADING -> "UPLOADING"
                    RecordingSyncState.UPLOAD_FAILED -> "FAILED"
                    else -> "READY"
                }
                val nextLocalPath = candidate.absolutePath
                val nextAudioUrl = toFileUriString(candidate)
                if (item.localFilePath != nextLocalPath || item.audioUrl != nextAudioUrl || item.syncState != resolvedSync.wire) {
                    changed = true
                }
                item.copy(
                    storageProvider = LOCAL_STORAGE_PROVIDER,
                    storagePath = nextLocalPath,
                    localFilePath = nextLocalPath,
                    audioUrl = nextAudioUrl,
                    fileSizeBytes = candidate.length(),
                    syncState = resolvedSync.wire,
                    uploadStatus = resolvedUploadStatus
                )
            } else {
                // Missing local file: downgrade gracefully to CLOUD_ONLY if a remote copy exists,
                // otherwise prune the orphaned local-only record.
                val remoteUrl = item.effectiveRemoteUrl
                if (remoteUrl.isNotBlank()) {
                    changed = true
                    item.copy(
                        storageProvider = if (item.storageProvider.equals(LOCAL_STORAGE_PROVIDER, ignoreCase = true)) "b2" else item.storageProvider,
                        storagePath = item.storageKey.ifBlank { item.storagePath.takeUnless { it.startsWith("/") }.orEmpty() },
                        localFilePath = "",
                        audioUrl = remoteUrl,
                        remoteUrl = remoteUrl,
                        syncState = RecordingSyncState.CLOUD_ONLY.wire,
                        uploadStatus = "READY",
                        uploadProgress = 0,
                        errorMessage = item.errorMessage.ifBlank { "Local file missing • Re-download" }
                    )
                } else {
                    changed = true
                    null
                }
            }
        }.sortedByDescending { it.createdAtMs }

        if (changed || valid.size != parsed.size) {
            runCatching { writeManifestEntriesLocked(dir, valid) }
        }
        return valid
    }

    private fun writeManifestEntriesLocked(dir: File, items: List<VaultRecordingItem>) {
        dir.mkdirs()
        val manifestFile = File(dir, MANIFEST_FILE_NAME)
        val tmpFile = File(dir, "$MANIFEST_FILE_NAME.tmp")
        val encoded = LocalManifestCodec.encode(items)
        try {
            FileOutputStream(tmpFile).use { out ->
                out.write(encoded.toByteArray(Charsets.UTF_8))
                out.flush()
                runCatching { out.fd.sync() }
            }
            if (manifestFile.exists()) manifestFile.delete()
            if (!tmpFile.renameTo(manifestFile)) {
                tmpFile.copyTo(manifestFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (err: Throwable) {
            runCatching { if (tmpFile.exists()) tmpFile.delete() }
            throw err
        }
    }

    private fun readFavoriteIdsLocked(dir: File): Set<String> {
        val favFile = File(dir, FAVORITES_FILE_NAME)
        if (!favFile.exists() || favFile.length() <= 0L) return emptySet()
        return runCatching {
            favFile.readText(Charsets.UTF_8)
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
        }.getOrDefault(emptySet())
    }

    private fun writeFavoriteIdsLocked(dir: File, ids: Set<String>) {
        dir.mkdirs()
        val favFile = File(dir, FAVORITES_FILE_NAME)
        val tmpFile = File(dir, "$FAVORITES_FILE_NAME.tmp")
        try {
            FileOutputStream(tmpFile).use { out ->
                out.write(ids.joinToString("\n").toByteArray(Charsets.UTF_8))
                out.flush()
                runCatching { out.fd.sync() }
            }
            if (favFile.exists()) favFile.delete()
            if (!tmpFile.renameTo(favFile)) {
                tmpFile.copyTo(favFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (err: Throwable) {
            runCatching { if (tmpFile.exists()) tmpFile.delete() }
        }
    }

    internal fun extractAudioMetadata(file: File): VaultAudioMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val sampleRateHz = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?.trim().orEmpty()
            VaultAudioMetadata(
                durationMs = durationMs,
                bitrateKbps = if (bitrateBps > 0) (bitrateBps / 1000).coerceAtLeast(1) else 0,
                sampleRateHz = sampleRateHz,
                mimeType = mimeType
            )
        } catch (_: Throwable) {
            VaultAudioMetadata()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun probeAudioDurationMs(file: File): Long = extractAudioMetadata(file).durationMs

    internal fun resetForTesting() {
        synchronized(manifestLock) {
            appContext = null
            loadedVaultDirPath = null
            localLoaded.set(false)
            _localRecordings.value = emptyList()
            _favoriteIds.value = emptySet()
            cachedRemoteRecordings = emptyList()
            cachedRecordings = emptyList()
        }
    }

    private fun toMap(item: VaultRecordingItem): Map<String, Any> = mapOf(
        "id" to item.id,
        "title" to item.title,
        "gameType" to item.gameType,
        "roomCode" to item.roomCode,
        "matchId" to item.matchId,
        "captureMode" to item.captureMode,
        "qualityLabel" to item.qualityLabel,
        "mimeType" to item.mimeType,
        "fileExtension" to item.fileExtension,
        "durationMs" to item.durationMs,
        "fileSizeBytes" to item.fileSizeBytes,
        "bitrateKbps" to item.bitrateKbps,
        "sampleRateHz" to item.sampleRateHz,
        "audioUrl" to item.effectiveRemoteUrl.ifBlank { item.audioUrl },
        "storageProvider" to item.storageProvider,
        "storagePath" to item.storageKey.ifBlank { item.storagePath },
        "recordedByUid" to item.recordedByUid,
        "recordedByUsername" to item.recordedByUsername,
        "recordedByPhotoUrl" to item.recordedByPhotoUrl,
        "participantNames" to item.participantNames,
        "createdAtMs" to item.createdAtMs,
        "uploadStatus" to item.uploadStatus,
        "syncState" to item.syncState,
        "remoteUrl" to item.effectiveRemoteUrl,
        "storageKey" to item.storageKey
    )

    private fun parseDoc(docId: String, data: Map<String, Any>?): VaultRecordingItem? {
        if (data == null) return null
        val title = (data["title"] as? String).orEmpty().trim()
        if (title.isBlank()) return null
        val storageProvider = (data["storageProvider"] as? String).orEmpty().ifBlank { "b2" }
        val audioUrl = (data["audioUrl"] as? String).orEmpty()
        val remoteUrl = (data["remoteUrl"] as? String).orEmpty()
            .ifBlank { audioUrl.takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty() }
        val rawSyncState = (data["syncState"] as? String).orEmpty()
        val resolvedSyncState = rawSyncState.ifBlank {
            when {
                storageProvider.equals(LOCAL_STORAGE_PROVIDER, ignoreCase = true) ||
                    audioUrl.startsWith("file:", ignoreCase = true) -> RecordingSyncState.LOCAL_ONLY.wire
                remoteUrl.isNotBlank() -> RecordingSyncState.CLOUD_ONLY.wire
                else -> RecordingSyncState.LOCAL_ONLY.wire
            }
        }
        return VaultRecordingItem(
            id = (data["id"] as? String).orEmpty().ifBlank { docId },
            title = title,
            gameType = (data["gameType"] as? String).orEmpty().ifBlank { "GAME" },
            roomCode = (data["roomCode"] as? String).orEmpty(),
            matchId = (data["matchId"] as? String).orEmpty(),
            captureMode = (data["captureMode"] as? String).orEmpty().ifBlank { RecordingCaptureMode.MIC_ONLY.wire },
            qualityLabel = (data["qualityLabel"] as? String).orEmpty(),
            mimeType = (data["mimeType"] as? String).orEmpty().ifBlank { "audio/mp4" },
            fileExtension = (data["fileExtension"] as? String).orEmpty().ifBlank { "m4a" },
            durationMs = (data["durationMs"] as? Number)?.toLong() ?: 0L,
            fileSizeBytes = (data["fileSizeBytes"] as? Number)?.toLong() ?: 0L,
            bitrateKbps = (data["bitrateKbps"] as? Number)?.toInt() ?: 256,
            sampleRateHz = (data["sampleRateHz"] as? Number)?.toInt() ?: 48_000,
            audioUrl = audioUrl,
            storageProvider = storageProvider,
            storagePath = (data["storagePath"] as? String).orEmpty(),
            recordedByUid = (data["recordedByUid"] as? String).orEmpty(),
            recordedByUsername = (data["recordedByUsername"] as? String).orEmpty().ifBlank { "member" },
            recordedByPhotoUrl = (data["recordedByPhotoUrl"] as? String).orEmpty(),
            participantNames = (data["participantNames"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            createdAtMs = (data["createdAtMs"] as? Number)?.toLong() ?: 0L,
            uploadStatus = (data["uploadStatus"] as? String).orEmpty().ifBlank { "READY" },
            syncState = resolvedSyncState,
            localFilePath = (data["localFilePath"] as? String).orEmpty(),
            mediaStoreUri = (data["mediaStoreUri"] as? String).orEmpty(),
            remoteUrl = remoteUrl,
            storageKey = (data["storageKey"] as? String).orEmpty(),
            uploadProgress = (data["uploadProgress"] as? Number)?.toInt() ?: 0,
            isFavorite = (data["isFavorite"] as? Boolean) ?: false,
            errorMessage = (data["errorMessage"] as? String).orEmpty()
        )
    }

    /**
     * Minimal dependency-free JSON codec for `manifest.json` so local persistence and unit tests
     * work identically on Android and plain JVM without `org.json` stub failures.
     */
    internal object LocalManifestCodec {
        fun encode(items: List<VaultRecordingItem>): String = buildString {
            append('[')
            items.forEachIndexed { idx, item ->
                if (idx > 0) append(',')
                append('{')
                appendStringField("id", item.id, true)
                appendStringField("title", item.title)
                appendStringField("gameType", item.gameType)
                appendStringField("roomCode", item.roomCode)
                appendStringField("matchId", item.matchId)
                appendStringField("captureMode", item.captureMode)
                appendStringField("qualityLabel", item.qualityLabel)
                appendStringField("mimeType", item.mimeType)
                appendStringField("fileExtension", item.fileExtension)
                appendLongField("durationMs", item.durationMs)
                appendLongField("fileSizeBytes", item.fileSizeBytes)
                appendLongField("bitrateKbps", item.bitrateKbps.toLong())
                appendLongField("sampleRateHz", item.sampleRateHz.toLong())
                appendStringField("audioUrl", item.audioUrl)
                appendStringField("storageProvider", item.storageProvider)
                appendStringField("storagePath", item.storagePath)
                appendStringField("recordedByUid", item.recordedByUid)
                appendStringField("recordedByUsername", item.recordedByUsername)
                appendStringField("recordedByPhotoUrl", item.recordedByPhotoUrl)
                append(",\"participantNames\":[")
                item.participantNames.forEachIndexed { pIdx, name ->
                    if (pIdx > 0) append(',')
                    appendJsonString(name)
                }
                append(']')
                appendLongField("createdAtMs", item.createdAtMs)
                appendStringField("uploadStatus", item.uploadStatus)
                appendStringField("syncState", item.syncState)
                appendStringField("localFilePath", item.localFilePath)
                appendStringField("mediaStoreUri", item.mediaStoreUri)
                appendStringField("remoteUrl", item.remoteUrl)
                appendStringField("storageKey", item.storageKey)
                appendLongField("uploadProgress", item.uploadProgress.toLong())
                appendBoolField("isFavorite", item.isFavorite)
                appendStringField("errorMessage", item.errorMessage)
                append('}')
            }
            append(']')
        }

        private fun StringBuilder.appendStringField(key: String, value: String, first: Boolean = false) {
            if (!first) append(',')
            appendJsonString(key)
            append(':')
            appendJsonString(value)
        }

        private fun StringBuilder.appendLongField(key: String, value: Long) {
            append(',')
            appendJsonString(key)
            append(':')
            append(value)
        }

        private fun StringBuilder.appendBoolField(key: String, value: Boolean) {
            append(',')
            appendJsonString(key)
            append(':')
            append(if (value) "true" else "false")
        }

        private fun StringBuilder.appendJsonString(value: String) {
            append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 0x20) {
                        append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
            append('"')
        }

        fun decode(raw: String): List<VaultRecordingItem> {
            val parser = JsonReader(raw)
            val root = parser.parseValue()
            if (root !is List<*>) return emptyList()
            return root.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val stringMap = LinkedHashMap<String, Any>()
                map.forEach { (k, v) ->
                    if (k is String && v != null) stringMap[k] = v
                }
                parseDoc(stringMap["id"]?.toString().orEmpty(), stringMap)
            }
        }

        private class JsonReader(private val s: String) {
            private var i = 0

            fun parseValue(): Any? {
                skipWs()
                if (i >= s.length) return null
                return when (s[i]) {
                    '{' -> parseObject()
                    '[' -> parseArray()
                    '"' -> parseString()
                    't' -> consumeLiteral("true", true)
                    'f' -> consumeLiteral("false", false)
                    'n' -> consumeLiteral("null", null)
                    else -> parseNumber()
                }
            }

            private fun parseObject(): Map<String, Any?> {
                i++ // '{'
                val map = LinkedHashMap<String, Any?>()
                skipWs()
                if (i < s.length && s[i] == '}') {
                    i++
                    return map
                }
                while (i < s.length) {
                    skipWs()
                    if (i >= s.length || s[i] != '"') error("Expected object key at $i")
                    val key = parseString()
                    skipWs()
                    if (i >= s.length || s[i] != ':') error("Expected ':' at $i")
                    i++
                    map[key] = parseValue()
                    skipWs()
                    when {
                        i < s.length && s[i] == ',' -> i++
                        i < s.length && s[i] == '}' -> {
                            i++
                            return map
                        }
                        else -> error("Expected ',' or '}' at $i")
                    }
                }
                error("Unterminated JSON object")
            }

            private fun parseArray(): List<Any?> {
                i++ // '['
                val list = ArrayList<Any?>()
                skipWs()
                if (i < s.length && s[i] == ']') {
                    i++
                    return list
                }
                while (i < s.length) {
                    list.add(parseValue())
                    skipWs()
                    when {
                        i < s.length && s[i] == ',' -> i++
                        i < s.length && s[i] == ']' -> {
                            i++
                            return list
                        }
                        else -> error("Expected ',' or ']' at $i")
                    }
                }
                error("Unterminated JSON array")
            }

            private fun parseString(): String {
                i++ // '"'
                val sb = StringBuilder()
                while (i < s.length) {
                    val ch = s[i++]
                    when (ch) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            if (i >= s.length) error("Unterminated escape")
                            when (val esc = s[i++]) {
                                '"' -> sb.append('"')
                                '\\' -> sb.append('\\')
                                '/' -> sb.append('/')
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (i + 4 > s.length) error("Invalid unicode escape")
                                    val code = s.substring(i, i + 4).toInt(16)
                                    sb.append(code.toChar())
                                    i += 4
                                }
                                else -> sb.append(esc)
                            }
                        }
                        else -> sb.append(ch)
                    }
                }
                error("Unterminated JSON string")
            }

            private fun consumeLiteral(lit: String, value: Any?): Any? {
                if (s.startsWith(lit, i)) {
                    i += lit.length
                    return value
                }
                error("Invalid JSON literal at $i")
            }

            private fun parseNumber(): Number {
                val start = i
                if (i < s.length && s[i] == '-') i++
                while (i < s.length && s[i].isDigit()) i++
                var isFloat = false
                if (i < s.length && s[i] == '.') {
                    isFloat = true
                    i++
                    while (i < s.length && s[i].isDigit()) i++
                }
                if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                    isFloat = true
                    i++
                    if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                    while (i < s.length && s[i].isDigit()) i++
                }
                val token = s.substring(start, i)
                return if (isFloat) token.toDouble() else token.toLong()
            }

            private fun skipWs() {
                while (i < s.length && s[i].isWhitespace()) i++
            }
        }
    }
}
