package com.example.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.example.data.FirebaseProvider
import com.example.data.MediaStorageService
import com.example.data.SharedMusicRepository
import com.example.history.MatchHistoryRepository
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local-first Music Vault Game Recordings repository.
 *
 * - Saving a game recording stores the audio file permanently inside
 *   `filesDir/music_vault_recordings/` and indexes it atomically in `manifest.json`.
 * - ZERO server upload is performed when saving a recording to the Music Vault.
 * - `observeRecordings()` reactively emits local recordings immediately (even offline or
 *   signed out) and merges any legacy remote Firestore `vaultRecordings` read-only.
 */
object VaultRecordingRepository {
    private const val TAG = "VaultRecordingRepo"
    const val COLLECTION_VAULT_RECORDINGS = "vaultRecordings"
    const val LOCAL_STORAGE_PROVIDER = VaultRecordingItem.LOCAL_STORAGE_PROVIDER
    const val LOCAL_DIR_NAME = "music_vault_recordings"
    const val MANIFEST_FILE_NAME = "manifest.json"
    private const val MAX_TITLE_LEN = 120
    private val ALLOWED_EXTENSIONS = setOf("m4a", "aac", "wav", "mp4", "mp3", "ogg", "flac")

    private val storageService by lazy { MediaStorageService() }
    private val manifestLock = Any()
    private val localLoaded = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var loadedVaultDirPath: String? = null

    private val _localRecordings = MutableStateFlow<List<VaultRecordingItem>>(emptyList())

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
     * Saves a recorded audio file STRICTLY LOCALLY inside the Music Vault directory and
     * updates the atomic local manifest. Never uploads audio or writes to any server.
     */
    suspend fun saveLocalRecording(
        context: Context,
        pending: PendingSavedRecording,
        editedTitle: String,
        recorderUsername: String,
        recorderPhotoUrl: String = "",
        linkToMatch: Boolean = false,
        recordingId: String? = null
    ): Result<VaultRecordingItem> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        init(appCtx)
        val dir = vaultDir(appCtx)
        val currentUid = runCatching {
            FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
        }.getOrDefault("")
        saveLocalRecordingToDir(
            dir = dir,
            pending = pending,
            editedTitle = editedTitle,
            recorderUsername = recorderUsername,
            recorderPhotoUrl = recorderPhotoUrl,
            linkToMatch = linkToMatch,
            recorderUid = currentUid,
            recordingId = recordingId,
            waitForFlush = true,
            durationResolver = { file -> probeAudioDurationMs(file) }
        )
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
            durationResolver = { file -> probeAudioDurationMs(file) }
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
        durationResolver: ((File) -> Long)? = null
    ): Result<VaultRecordingItem> = runCatching {
        dir.mkdirs()
        val sourceFile = File(pending.localFilePath)
        if (waitForFlush && (!sourceFile.exists() || sourceFile.length() <= 0L)) {
            // Agora CHANNEL_MIX flushes its AAC trailer asynchronously after stopAudioRecording().
            val deadline = System.currentTimeMillis() + 600L
            while (System.currentTimeMillis() < deadline && (!sourceFile.exists() || sourceFile.length() <= 0L)) {
                runCatching { Thread.sleep(100L) }
            }
        }
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            throw IllegalStateException("Recording file is empty or missing.")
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
                        input.copyTo(output, bufferSize = 64 * 1024)
                        output.flush()
                        runCatching { output.fd.sync() }
                    }
                }
                if (!tmpDest.exists() || tmpDest.length() <= 0L) {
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

        val resolvedDurationMs = when {
            pending.durationMs > 0L -> pending.durationMs
            durationResolver != null -> runCatching { durationResolver(destFile) }.getOrDefault(0L).coerceAtLeast(0L)
            else -> 0L
        }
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
            mimeType = pending.mimeType.ifBlank { pending.quality.mimeType },
            fileExtension = ext,
            durationMs = resolvedDurationMs,
            fileSizeBytes = destFile.length(),
            bitrateKbps = pending.quality.bitrateKbps,
            sampleRateHz = pending.quality.sampleRateHz,
            audioUrl = toFileUriString(destFile),
            storageProvider = LOCAL_STORAGE_PROVIDER,
            storagePath = destFile.absolutePath,
            recordedByUid = recorderUid.ifBlank { "local" },
            recordedByUsername = cleanUsername,
            recordedByPhotoUrl = recorderPhotoUrl,
            participantNames = pending.participantNames.filter { it.isNotBlank() }.distinct(),
            createdAtMs = pending.recordedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
            uploadStatus = "READY"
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
            val loaded = readManifestEntriesLocked(dir)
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

        return combine(_localRecordings, remoteFlow) { local, remote ->
            val merged = mergeRecordings(local, remote)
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
        item.isLocal || (currentUid.isNotBlank() &&
            (item.recordedByUid == currentUid || SharedMusicRepository.isVaultAdmin(currentUid)))

    suspend fun deleteRecording(item: VaultRecordingItem): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (item.isLocal) {
                    val dir = appContext?.let { vaultDir(it) }
                        ?: resolveLocalFile(item)?.parentFile
                        ?: throw IllegalStateException("Local Music Vault storage is unavailable.")
                    runCatching { VaultRecordingPlayer.stopIfPlaying(item.id) }
                    deleteLocalRecordingInDir(dir, item).getOrThrow()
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
                        storageService.deleteVaultTrackFromBackblaze(item.storagePath, item.audioUrl)
                    }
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

    internal fun toFileUriString(file: File): String {
        val raw = file.toURI().toString()
        return if (raw.startsWith("file:/") && !raw.startsWith("file:///")) {
            "file:///" + raw.removePrefix("file:/")
        } else {
            raw
        }
    }

    internal fun resolveLocalFile(item: VaultRecordingItem): File? {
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
            if (item.id.isNotBlank()) byId[item.id] = item
        }
        for (item in local) {
            if (item.id.isNotBlank()) byId[item.id] = item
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
        val valid = parsed.mapNotNull { item ->
            val file = resolveLocalFile(item) ?: File(dir, "${item.id}.${item.fileExtension.ifBlank { "m4a" }}")
            if (!file.exists() || !file.isFile || file.length() <= 0L) {
                null
            } else {
                item.copy(
                    storageProvider = LOCAL_STORAGE_PROVIDER,
                    storagePath = file.absolutePath,
                    audioUrl = toFileUriString(file),
                    fileSizeBytes = file.length(),
                    uploadStatus = "READY"
                )
            }
        }.sortedByDescending { it.createdAtMs }

        if (valid.size != parsed.size) {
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

    private fun probeAudioDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    internal fun resetForTesting() {
        synchronized(manifestLock) {
            appContext = null
            loadedVaultDirPath = null
            localLoaded.set(false)
            _localRecordings.value = emptyList()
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
        "audioUrl" to item.audioUrl,
        "storageProvider" to item.storageProvider,
        "storagePath" to item.storagePath,
        "recordedByUid" to item.recordedByUid,
        "recordedByUsername" to item.recordedByUsername,
        "recordedByPhotoUrl" to item.recordedByPhotoUrl,
        "participantNames" to item.participantNames,
        "createdAtMs" to item.createdAtMs,
        "uploadStatus" to item.uploadStatus
    )

    private fun parseDoc(docId: String, data: Map<String, Any>?): VaultRecordingItem? {
        if (data == null) return null
        val title = (data["title"] as? String).orEmpty().trim()
        if (title.isBlank()) return null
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
            audioUrl = (data["audioUrl"] as? String).orEmpty(),
            storageProvider = (data["storageProvider"] as? String).orEmpty().ifBlank { "b2" },
            storagePath = (data["storagePath"] as? String).orEmpty(),
            recordedByUid = (data["recordedByUid"] as? String).orEmpty(),
            recordedByUsername = (data["recordedByUsername"] as? String).orEmpty().ifBlank { "member" },
            recordedByPhotoUrl = (data["recordedByPhotoUrl"] as? String).orEmpty(),
            participantNames = (data["participantNames"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            createdAtMs = (data["createdAtMs"] as? Number)?.toLong() ?: 0L,
            uploadStatus = (data["uploadStatus"] as? String).orEmpty().ifBlank { "READY" }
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
