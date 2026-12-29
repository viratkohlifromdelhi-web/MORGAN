package com.example.audio

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Locale

enum class RecordingCaptureMode(val wire: String, val label: String, val badge: String) {
    CHANNEL_MIX("CHANNEL_MIX", "Voice Channel Mix", "Voice Mix"),
    MIC_ONLY("MIC_ONLY", "Mic Only", "Mic Only");

    companion object {
        fun fromWire(raw: String?): RecordingCaptureMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: MIC_ONLY
    }
}

enum class RecordingQualityPreset(
    val wire: String,
    val label: String,
    val badge: String,
    val extension: String,
    val mimeType: String,
    val sampleRateHz: Int,
    val bitrateKbps: Int
) {
    HQ_AAC_256(
        wire = "HQ_AAC_256",
        label = "HQ AAC • 48 kHz / 256 kbps (~1.9 MB/min)",
        badge = "AAC 256k",
        extension = "m4a",
        mimeType = "audio/mp4",
        sampleRateHz = 48_000,
        bitrateKbps = 256
    ),
    LOSSLESS_WAV(
        wire = "LOSSLESS_WAV",
        label = "Lossless WAV • 48 kHz 16-bit PCM (~5.8 MB/min)",
        badge = "WAV 48k",
        extension = "wav",
        mimeType = "audio/wav",
        sampleRateHz = 48_000,
        bitrateKbps = 768
    );

    companion object {
        fun fromWire(raw: String?): RecordingQualityPreset =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: HQ_AAC_256
    }
}

/**
 * Durable sync state tracked in the local Vault index (`manifest.json`) for every recording.
 */
enum class RecordingSyncState(val wire: String, val badgeLabel: String) {
    LOCAL_ONLY("LOCAL_ONLY", "ON DEVICE"),
    UPLOADING("UPLOADING", "UPLOADING"),
    SYNCED("SYNCED", "SYNCED"),
    UPLOAD_FAILED("UPLOAD_FAILED", "RETRY"),
    CLOUD_ONLY("CLOUD_ONLY", "CLOUD ONLY");

    companion object {
        fun fromWire(raw: String?, fallback: RecordingSyncState = LOCAL_ONLY): RecordingSyncState =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: fallback
    }
}

enum class VaultRecordingSort(val label: String) {
    NEWEST("Newest"),
    LONGEST("Longest"),
    BY_GAME("By Game")
}

enum class VaultRecordingFilter(val label: String) {
    ALL("All"),
    ON_DEVICE("On Device"),
    SAVED_BY_ME("Saved by Me"),
    FAVORITES("Favorites")
}

@Immutable
data class VaultAudioMetadata(
    val durationMs: Long = 0L,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val mimeType: String = ""
)

@Immutable
data class VaultStorageSummary(
    val localClipCount: Int = 0,
    val localTotalBytes: Long = 0L,
    val freeSpaceBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val pendingUploadCount: Int = 0
)

@Keep
@IgnoreExtraProperties
@Immutable
data class VaultRecordingItem(
    val id: String = "",
    val title: String = "",
    val gameType: String = "GAME",
    val roomCode: String = "",
    val matchId: String = "",
    val captureMode: String = RecordingCaptureMode.MIC_ONLY.wire,
    val qualityLabel: String = "AAC 256k",
    val mimeType: String = "audio/mp4",
    val fileExtension: String = "m4a",
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val bitrateKbps: Int = 256,
    val sampleRateHz: Int = 48_000,
    val audioUrl: String = "",
    val storageProvider: String = LOCAL_STORAGE_PROVIDER,
    val storagePath: String = "",
    val recordedByUid: String = "",
    val recordedByUsername: String = "",
    val recordedByPhotoUrl: String = "",
    val participantNames: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val uploadStatus: String = "READY", // "READY" | "UPLOADING" | "FAILED"
    val syncState: String = RecordingSyncState.LOCAL_ONLY.wire,
    val localFilePath: String = "",
    val mediaStoreUri: String = "",
    val remoteUrl: String = "",
    val storageKey: String = "",
    val uploadProgress: Int = 0,
    val isFavorite: Boolean = false,
    val errorMessage: String = ""
) {
    @get:Exclude
    val isLocal: Boolean
        get() = storageProvider.equals(LOCAL_STORAGE_PROVIDER, ignoreCase = true) ||
            audioUrl.startsWith("file:", ignoreCase = true)

    @get:Exclude
    val effectiveLocalPath: String
        get() = localFilePath.ifBlank {
            if (isLocal && storagePath.startsWith("/")) storagePath else ""
        }

    @get:Exclude
    val effectiveRemoteUrl: String
        get() = remoteUrl.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: audioUrl.takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty()

    @get:Exclude
    val hasLocalCopy: Boolean
        get() = effectiveLocalPath.isNotBlank() || audioUrl.startsWith("file:", ignoreCase = true)

    @get:Exclude
    val hasRemoteCopy: Boolean
        get() = effectiveRemoteUrl.isNotBlank()

    @get:Exclude
    val hasMediaStoreCopy: Boolean
        get() = mediaStoreUri.isNotBlank()

    @get:Exclude
    val isShareableToCloud: Boolean
        get() = hasRemoteCopy

    @get:Exclude
    val syncStateEnum: RecordingSyncState
        get() = when {
            syncState.isNotBlank() -> RecordingSyncState.fromWire(
                syncState,
                fallback = inferSyncState()
            )
            else -> inferSyncState()
        }

    private fun inferSyncState(): RecordingSyncState = when {
        uploadStatus.equals("UPLOADING", ignoreCase = true) -> RecordingSyncState.UPLOADING
        uploadStatus.equals("FAILED", ignoreCase = true) -> RecordingSyncState.UPLOAD_FAILED
        hasLocalCopy && hasRemoteCopy -> RecordingSyncState.SYNCED
        hasLocalCopy -> RecordingSyncState.LOCAL_ONLY
        hasRemoteCopy -> RecordingSyncState.CLOUD_ONLY
        else -> RecordingSyncState.LOCAL_ONLY
    }

    @get:Exclude
    val captureModeEnum: RecordingCaptureMode
        get() = RecordingCaptureMode.fromWire(captureMode)

    @get:Exclude
    val qualityBadge: String
        get() = qualityLabel.ifBlank {
            if (fileExtension.equals("wav", ignoreCase = true)) "WAV 48k" else "HQ ${bitrateKbps}k"
        }

    @get:Exclude
    val formattedDuration: String
        get() = formatRecordingDuration(durationMs)

    @get:Exclude
    val formattedSize: String
        get() = formatRecordingBytes(fileSizeBytes)

    companion object {
        const val LOCAL_STORAGE_PROVIDER = "local"
    }
}

@Immutable
data class ActiveRecordingSessionState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val mode: RecordingCaptureMode = RecordingCaptureMode.MIC_ONLY,
    val quality: RecordingQualityPreset = RecordingQualityPreset.HQ_AAC_256,
    val startedAtMs: Long = 0L,
    val accumulatedElapsedMs: Long = 0L,
    val filePath: String = "",
    val roomId: String = "",
    val roomCode: String = "",
    val gameType: String = "GAME",
    val matchId: String = "",
    val freeDiskBytes: Long = Long.MAX_VALUE,
    val errorMessage: String? = null,
    val lowDiskWarning: String? = null
)

@Immutable
data class PendingSavedRecording(
    val localFilePath: String,
    val suggestedTitle: String,
    val gameType: String,
    val roomCode: String,
    val matchId: String,
    val captureMode: RecordingCaptureMode,
    val quality: RecordingQualityPreset,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val mimeType: String,
    val fileExtension: String,
    val recordedAtMs: Long,
    val participantNames: List<String> = emptyList(),
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0
)

@Immutable
data class ActiveRoomRecorderInfo(
    val uid: String = "",
    val name: String = "",
    val startedAtMs: Long = 0L
)

private val ALLOWED_AUDIO_EXTENSIONS = setOf("m4a", "aac", "wav", "mp4", "mp3", "ogg", "flac")
private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]+""")
private val WHITESPACE_RUN = Regex("""\s+""")

/**
 * Produces a cross-API safe filename with guaranteed audio extension (`.m4a`/`.wav`/etc.),
 * stripping path traversal segments, illegal filesystem characters, and trailing dots/spaces.
 */
fun sanitizeAudioFileName(
    rawTitle: String,
    extension: String,
    maxBaseLength: Int = 72
): String {
    val cleanExt = extension.trim().lowercase(Locale.US)
        .removePrefix(".")
        .takeIf { it in ALLOWED_AUDIO_EXTENSIONS }
        ?: "m4a"
    val baseInput = rawTitle
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .replace(Regex("""(?i)\.(?:m4a|aac|wav|mp4|mp3|ogg|flac)$"""), "")
        .replace(ILLEGAL_FILENAME_CHARS, " ")
        .replace("..", " ")
        .replace(WHITESPACE_RUN, " ")
        .trim(' ', '.', '-', '_')
    val safeBase = baseInput
        .take(maxBaseLength.coerceAtLeast(16))
        .trim(' ', '.', '-', '_')
        .ifBlank { "Morgan_Recording" }
    return "$safeBase.$cleanExt"
}

fun formatPlaybackSpeed(speed: Float): String = when {
    kotlin.math.abs(speed - 1.25f) < 0.05f -> "1.25×"
    kotlin.math.abs(speed - 1.5f) < 0.05f -> "1.5×"
    kotlin.math.abs(speed - 2f) < 0.05f -> "2×"
    else -> "1×"
}

fun formatRecordingDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun formatRecordingBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }
}
