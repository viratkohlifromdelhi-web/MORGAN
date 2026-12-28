package com.example.audio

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
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Named-DB Firestore repository for Music Vault Game Recordings (`vaultRecordings/{recordingId}`).
 */
object VaultRecordingRepository {
    private const val TAG = "VaultRecordingRepo"
    const val COLLECTION_VAULT_RECORDINGS = "vaultRecordings"
    private val storageService by lazy { MediaStorageService() }

    @Volatile
    private var cachedRecordings: List<VaultRecordingItem> = emptyList()

    fun getLastCached(): List<VaultRecordingItem> = cachedRecordings

    fun observeRecordings(): Flow<List<VaultRecordingItem>> = callbackFlow {
        if (cachedRecordings.isNotEmpty()) {
            trySend(cachedRecordings)
        }
        val firestore = FirebaseProvider.getFirestore().getOrNull()
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
        if (firestore == null || authUser == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val reg = firestore.collection(COLLECTION_VAULT_RECORDINGS)
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeRecordings error: ${err.message}")
                    return@addSnapshotListener
                }
                val parsed = snap?.documents?.mapNotNull { doc ->
                    runCatching { parseDoc(doc.id, doc.data) }.getOrNull()
                }.orEmpty()
                cachedRecordings = parsed
                trySend(parsed)
            }
        awaitClose { runCatching { reg.remove() } }
    }

    suspend fun fetchRecordingsByIds(ids: List<String>): List<VaultRecordingItem> =
        withContext(Dispatchers.IO) {
            val cleanIds = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return@withContext emptyList()
            val firestore = FirebaseProvider.getFirestore().getOrNull() ?: return@withContext emptyList()
            cleanIds.mapNotNull { id ->
                cachedRecordings.firstOrNull { it.id == id }?.let { return@mapNotNull it }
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
                val cleanTitle = newTitle.trim().take(120)
                if (cleanId.isBlank() || cleanTitle.isBlank()) {
                    throw IllegalArgumentException("Title cannot be empty.")
                }
                val firestore = FirebaseProvider.getFirestore().getOrThrow()
                firestore.collection(COLLECTION_VAULT_RECORDINGS)
                    .document(cleanId)
                    .update("title", cleanTitle)
                    .await()
                Unit
            }
        }

    fun canManage(item: VaultRecordingItem, currentUid: String): Boolean =
        currentUid.isNotBlank() && (item.recordedByUid == currentUid || SharedMusicRepository.isVaultAdmin(currentUid))

    suspend fun deleteRecording(item: VaultRecordingItem): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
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
                Unit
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
}
