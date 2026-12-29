package com.example.audio

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.FirebaseProvider
import com.example.data.MediaStorageService
import java.io.File
import java.util.UUID

/**
 * Legacy background uploader for Game Recordings.
 *
 * Music Vault recordings are now strictly **local-only** and are saved directly via
 * [VaultRecordingRepository.saveLocalRecording]. Server upload is disabled by default so
 * neither new saves nor previously queued WorkManager jobs upload recordings to any server.
 */
class RecordingUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val explicitRetry = inputData.getBoolean(KEY_EXPLICIT_RETRY, false)
        val allowUpload = explicitRetry ||
            (SERVER_UPLOAD_ENABLED && inputData.getBoolean(KEY_ALLOW_SERVER_UPLOAD, false))
        if (!allowUpload) {
            val recordingId = inputData.getString(KEY_RECORDING_ID).orEmpty()
            val filePath = inputData.getString(KEY_FILE_PATH).orEmpty()
            Log.i(TAG, "Server upload disabled; preserving recording locally only (id=$recordingId).")
            // If an older app version enqueued an upload before this policy change, ensure the
            // recording is preserved inside the local Music Vault manifest without uploading.
            val sourceFile = File(filePath)
            if (filePath.isNotBlank() && sourceFile.exists() && sourceFile.length() > 0L) {
                val pending = PendingSavedRecording(
                    localFilePath = filePath,
                    suggestedTitle = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "Game Recording" },
                    gameType = inputData.getString(KEY_GAME_TYPE).orEmpty().ifBlank { "GAME" },
                    roomCode = inputData.getString(KEY_ROOM_CODE).orEmpty(),
                    matchId = inputData.getString(KEY_MATCH_ID).orEmpty(),
                    captureMode = RecordingCaptureMode.fromWire(inputData.getString(KEY_CAPTURE_MODE)),
                    quality = if (inputData.getString(KEY_FILE_EXT).equals("wav", ignoreCase = true)) {
                        RecordingQualityPreset.LOSSLESS_WAV
                    } else {
                        RecordingQualityPreset.HQ_AAC_256
                    },
                    durationMs = inputData.getLong(KEY_DURATION_MS, 0L),
                    fileSizeBytes = sourceFile.length(),
                    mimeType = inputData.getString(KEY_MIME_TYPE).orEmpty().ifBlank { "audio/mp4" },
                    fileExtension = inputData.getString(KEY_FILE_EXT).orEmpty().ifBlank { "m4a" },
                    recordedAtMs = inputData.getLong(KEY_CREATED_AT_MS, System.currentTimeMillis()),
                    participantNames = inputData.getStringArray(KEY_PARTICIPANTS)?.toList().orEmpty()
                )
                VaultRecordingRepository.saveLocalRecording(
                    context = applicationContext,
                    pending = pending,
                    editedTitle = pending.suggestedTitle,
                    recorderUsername = inputData.getString(KEY_RECORDER_USERNAME).orEmpty().ifBlank { "me" },
                    recorderPhotoUrl = inputData.getString(KEY_RECORDER_PHOTO).orEmpty(),
                    linkToMatch = inputData.getBoolean(KEY_LINK_TO_MATCH, true),
                    recordingId = recordingId.takeIf { it.isNotBlank() }
                )
            }
            return Result.success()
        }

        val recordingId = inputData.getString(KEY_RECORDING_ID).orEmpty()
        val filePath = inputData.getString(KEY_FILE_PATH).orEmpty()
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "Game Recording" }
        val gameType = inputData.getString(KEY_GAME_TYPE).orEmpty().ifBlank { "GAME" }
        val roomCode = inputData.getString(KEY_ROOM_CODE).orEmpty()
        val matchId = inputData.getString(KEY_MATCH_ID).orEmpty()
        val captureMode = inputData.getString(KEY_CAPTURE_MODE).orEmpty()
        val qualityLabel = inputData.getString(KEY_QUALITY_LABEL).orEmpty()
        val mimeType = inputData.getString(KEY_MIME_TYPE).orEmpty().ifBlank { "audio/mp4" }
        val fileExt = inputData.getString(KEY_FILE_EXT).orEmpty().ifBlank { "m4a" }
        val durationMs = inputData.getLong(KEY_DURATION_MS, 0L)
        val bitrateKbps = inputData.getInt(KEY_BITRATE_KBPS, 256)
        val sampleRateHz = inputData.getInt(KEY_SAMPLE_RATE_HZ, 48_000)
        val recordedByUsername = inputData.getString(KEY_RECORDER_USERNAME).orEmpty().ifBlank { "member" }
        val recordedByPhotoUrl = inputData.getString(KEY_RECORDER_PHOTO).orEmpty()
        val participants = inputData.getStringArray(KEY_PARTICIPANTS)?.toList().orEmpty()
        val linkToMatch = inputData.getBoolean(KEY_LINK_TO_MATCH, true)
        val createdAtMs = inputData.getLong(KEY_CREATED_AT_MS, System.currentTimeMillis())

        val sourceFile = File(filePath)
        if (recordingId.isBlank() || !sourceFile.exists() || sourceFile.length() <= 0L) {
            Log.w(TAG, "Missing local recording file for upload: $filePath")
            return Result.failure()
        }
        val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
        if (authUid.isBlank()) {
            return Result.retry()
        }

        VaultRecordingRepository.init(applicationContext)
        val vaultDir = VaultRecordingRepository.vaultDir(applicationContext)
        VaultRecordingRepository.markSyncStateInDir(
            dir = vaultDir,
            recordingId = recordingId,
            syncState = RecordingSyncState.UPLOADING,
            uploadProgress = 2,
            errorMessage = ""
        )

        val draftItem = VaultRecordingItem(
            id = recordingId,
            title = title,
            gameType = gameType,
            roomCode = roomCode,
            matchId = matchId,
            captureMode = captureMode,
            qualityLabel = qualityLabel,
            mimeType = mimeType,
            fileExtension = fileExt,
            durationMs = durationMs,
            fileSizeBytes = sourceFile.length(),
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            recordedByUid = authUid,
            recordedByUsername = recordedByUsername,
            recordedByPhotoUrl = recordedByPhotoUrl,
            participantNames = participants,
            createdAtMs = createdAtMs,
            uploadStatus = "UPLOADING",
            syncState = RecordingSyncState.UPLOADING.wire,
            localFilePath = sourceFile.absolutePath
        )

        val storage = MediaStorageService()
        val uploadRes = storage.uploadVaultRecordingStream(
            recordingId = recordingId,
            sourceFile = sourceFile,
            fileExtension = fileExt,
            contentType = mimeType,
            onProgress = { pct ->
                val intPct = (pct * 100).toInt().coerceIn(0, 100)
                VaultRecordingRepository.markSyncStateInDir(
                    dir = vaultDir,
                    recordingId = recordingId,
                    syncState = RecordingSyncState.UPLOADING,
                    uploadProgress = intPct,
                    errorMessage = ""
                )
                setProgressAsync(
                    androidx.work.Data.Builder()
                        .putInt(KEY_PROGRESS, intPct)
                        .build()
                )
            }
        )

        val uploaded = uploadRes.getOrElse { err ->
            Log.w(TAG, "Recording upload attempt failed for $recordingId: ${err.message}")
            VaultRecordingRepository.markSyncStateInDir(
                dir = vaultDir,
                recordingId = recordingId,
                syncState = RecordingSyncState.UPLOAD_FAILED,
                uploadProgress = 0,
                errorMessage = err.message?.take(140) ?: "Upload failed — saved locally."
            )
            return if (runAttemptCount < 2) Result.retry() else Result.failure()
        }

        val readyItem = draftItem.copy(
            audioUrl = uploaded.publicUrl,
            remoteUrl = uploaded.publicUrl,
            storageProvider = uploaded.storageProvider,
            storagePath = uploaded.storagePath,
            storageKey = uploaded.storagePath,
            uploadStatus = "READY",
            syncState = RecordingSyncState.SYNCED.wire,
            uploadProgress = 100,
            errorMessage = ""
        )
        VaultRecordingRepository.saveRecordingMetadata(readyItem, linkToMatch = linkToMatch)
        VaultRecordingRepository.markSyncStateInDir(
            dir = vaultDir,
            recordingId = recordingId,
            syncState = RecordingSyncState.SYNCED,
            uploadProgress = 100,
            remoteUrl = uploaded.publicUrl,
            storageKey = uploaded.storagePath,
            errorMessage = ""
        )
        return Result.success()
    }

    companion object {
        private const val TAG = "RecordingUploadWorker"
        const val SERVER_UPLOAD_ENABLED = false
        const val KEY_ALLOW_SERVER_UPLOAD = "allow_server_upload"
        const val KEY_EXPLICIT_RETRY = "explicit_retry"
        const val KEY_PROGRESS = "progress"
        private const val KEY_RECORDING_ID = "recording_id"
        private const val KEY_FILE_PATH = "file_path"
        private const val KEY_TITLE = "title"
        private const val KEY_GAME_TYPE = "game_type"
        private const val KEY_ROOM_CODE = "room_code"
        private const val KEY_MATCH_ID = "match_id"
        private const val KEY_CAPTURE_MODE = "capture_mode"
        private const val KEY_QUALITY_LABEL = "quality_label"
        private const val KEY_MIME_TYPE = "mime_type"
        private const val KEY_FILE_EXT = "file_ext"
        private const val KEY_DURATION_MS = "duration_ms"
        private const val KEY_BITRATE_KBPS = "bitrate_kbps"
        private const val KEY_SAMPLE_RATE_HZ = "sample_rate_hz"
        private const val KEY_RECORDER_USERNAME = "recorder_username"
        private const val KEY_RECORDER_PHOTO = "recorder_photo"
        private const val KEY_PARTICIPANTS = "participants"
        private const val KEY_LINK_TO_MATCH = "link_to_match"
        private const val KEY_CREATED_AT_MS = "created_at_ms"

        /**
         * Kept strictly compatible with existing callers, but decoupled from network uploads:
         * saves the recording locally into [VaultRecordingRepository] and NEVER enqueues a
         * server upload job while [SERVER_UPLOAD_ENABLED] is `false`.
         */
        fun enqueue(
            context: Context,
            pending: PendingSavedRecording,
            editedTitle: String,
            recorderUsername: String,
            recorderPhotoUrl: String,
            linkToMatch: Boolean
        ): String {
            val recordingId = "rec_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            Log.i(TAG, "enqueue() redirected to local-only Music Vault save (no server upload).")
            VaultRecordingRepository.saveLocalRecordingBlocking(
                context = context,
                pending = pending,
                editedTitle = editedTitle,
                recorderUsername = recorderUsername,
                recorderPhotoUrl = recorderPhotoUrl,
                linkToMatch = linkToMatch
            ).getOrNull()?.let { return it.id }
            return recordingId
        }
    }
}
