package com.example.audio

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import java.util.UUID

/**
 * Legacy background worker preserved strictly for compatibility with previously enqueued
 * WorkManager jobs.
 *
 * Game Recordings are **strictly device-only** — this worker NEVER uploads recorded audio
 * to Backblaze, Supabase, Firestore, or any remote server regardless of input flags.
 */
class RecordingUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val recordingId = inputData.getString(KEY_RECORDING_ID).orEmpty()
        val filePath = inputData.getString(KEY_FILE_PATH).orEmpty()
        Log.i(TAG, "Device-only policy active: server upload disabled; preserving recording locally only (id=$recordingId).")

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
                recordingId = recordingId.takeIf { it.isNotBlank() },
                exportToDevice = false
            )
        }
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
         * Kept compatible with existing callers, strictly local-only:
         * saves directly into [VaultRecordingRepository] and NEVER enqueues a network upload.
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
            Log.i(TAG, "enqueue() redirected to strictly local-only Music Vault save (no server upload).")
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
