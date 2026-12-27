package com.example.data

import android.net.Uri
import androidx.compose.runtime.Immutable

/**
 * Community Music Vault track stored in Firestore (`shared_music/{trackId}`) and backed by
 * Backblaze B2 (`B2_PRESIGN_URL`) with automatic Supabase Storage fallback.
 */
@Immutable
data class SharedTrack(
    val id: String = "",
    val title: String = "",
    val artist: String = "Unknown Artist",
    val durationSec: Int = 0,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val audioUrl: String = "",
    val storageProvider: String = "b2",
    val storagePath: String = "",
    val mimeType: String = "audio/mpeg",
    val fileExtension: String = "mp3",
    val bitrateKbps: Int = 0,
    val uploadedByUid: String = "",
    val uploadedByUsername: String = "",
    val createdAt: Long = 0L,
    val playCount: Long = 0L
) {
    val effectiveDurationMs: Long
        get() = if (durationMs > 0L) durationMs else durationSec.coerceAtLeast(0) * 1000L

    fun toDjTrack(): DjTrack {
        val cleanArtist = artist.trim().ifBlank { "Unknown Artist" }
        val cleanUploader = uploadedByUsername.trim().ifBlank { "member" }
        return DjTrack(
            id = id,
            title = title.trim().ifBlank { "Untitled Track" },
            subtitle = "$cleanArtist · Added by @$cleanUploader",
            artworkUrl = "",
            streamUrl = audioUrl,
            sourceType = DjSourceType.VAULT,
            durationSec = if (durationSec > 0) durationSec else (durationMs / 1000L).toInt().coerceAtLeast(0),
            tags = "Community Vault",
            storageProvider = storageProvider,
            storagePath = storagePath,
            fileExtension = fileExtension.ifBlank { "mp3" },
            mimeType = mimeType.ifBlank { "audio/mpeg" },
            bitrateKbps = bitrateKbps
        )
    }
}

@Immutable
data class PickedMp3Draft(
    val uri: Uri,
    val fileName: String,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val durationMs: Long = durationSec.coerceAtLeast(0) * 1000L,
    val fileSizeBytes: Long,
    val mimeType: String = "audio/mpeg",
    val fileExtension: String = "mp3",
    val bitrateKbps: Int = 0
)

@Immutable
data class VaultUploadProgress(
    val fileName: String,
    val progress: Float
)
