package com.example.audio

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.FirebaseProvider
import com.example.data.MediaStorageService
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Persistent WorkManager uploader for uncapped HQ Game Recordings.
 * Streams files straight from disk to Backblaze B2 (zero `readBytes()`, zero size/duration cap)
 * and retries automatically on transient network loss.
 */
class RecordingUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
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

        // 1) Immediately upsert UPLOADING metadata doc so the Vault shows progress.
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
            uploadStatus = "UPLOADING"
        )
        VaultRecordingRepository.saveRecordingMetadata(draftItem, linkToMatch = false)

        // 2) Uncapped streaming / multipart upload straight from disk.
        val storage = MediaStorageService()
        val uploadRes = storage.uploadVaultRecordingStream(
            recordingId = recordingId,
            sourceFile = sourceFile,
            fileExtension = fileExt,
            contentType = mimeType,
            onProgress = { pct ->
                setProgressAsync(Data.Builder().putInt(KEY_PROGRESS, (pct * 100).toInt().coerceIn(0, 100)).build())
            }
        )

        val uploaded = uploadRes.getOrElse { err ->
            Log.w(TAG, "Recording upload attempt failed for $recordingId: ${err.message}")
            return if (runAttemptCount < 3) Result.retry() else {
                VaultRecordingRepository.saveRecordingMetadata(draftItem.copy(uploadStatus = "FAILED"), false)
                Result.failure()
            }
        }

        // 3) Mark READY with final B2 URL & auto-link into matchHistory/{matchId}.recordingIds.
        val readyItem = draftItem.copy(
            audioUrl = uploaded.publicUrl,
            storageProvider = uploaded.storageProvider,
            storagePath = uploaded.storagePath,
            uploadStatus = "READY"
        )
        VaultRecordingRepository.saveRecordingMetadata(readyItem, linkToMatch = linkToMatch)
        return Result.success()
    }

    companion object {
        private const val TAG = "RecordingUploadWorker"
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

        fun enqueue(
            context: Context,
            pending: PendingSavedRecording,
            editedTitle: String,
            recorderUsername: String,
            recorderPhotoUrl: String,
            linkToMatch: Boolean
        ): String {
            val recordingId = "rec_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val data = Data.Builder()
                .putString(KEY_RECORDING_ID, recordingId)
                .putString(KEY_FILE_PATH, pending.localFilePath)
                .putString(KEY_TITLE, editedTitle.trim().take(120).ifBlank { pending.suggestedTitle })
                .putString(KEY_GAME_TYPE, pending.gameType)
                .putString(KEY_ROOM_CODE, pending.roomCode)
                .putString(KEY_MATCH_ID, pending.matchId)
                .putString(KEY_CAPTURE_MODE, pending.captureMode.wire)
                .putString(KEY_QUALITY_LABEL, pending.quality.badge)
                .putString(KEY_MIME_TYPE, pending.mimeType)
                .putString(KEY_FILE_EXT, pending.fileExtension)
                .putLong(KEY_DURATION_MS, pending.durationMs)
                .putInt(KEY_BITRATE_KBPS, pending.quality.bitrateKbps)
                .putInt(KEY_SAMPLE_RATE_HZ, pending.quality.sampleRateHz)
                .putString(KEY_RECORDER_USERNAME, recorderUsername.trim().removePrefix("@").ifBlank { "member" })
                .putString(KEY_RECORDER_PHOTO, recorderPhotoUrl)
                .putStringArray(KEY_PARTICIPANTS, pending.participantNames.toTypedArray())
                .putBoolean(KEY_LINK_TO_MATCH, linkToMatch)
                .putLong(KEY_CREATED_AT_MS, pending.recordedAtMs)
                .build()

            val request = OneTimeWorkRequestBuilder<RecordingUploadWorker>()
                .setInputData(data)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("upload_$recordingId", ExistingWorkPolicy.KEEP, request)
            return recordingId
        }
    }
}
