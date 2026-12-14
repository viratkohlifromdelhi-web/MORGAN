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
    val fileSizeBytes: Long = 0L,
    val audioUrl: String = "",
    val storageProvider: String = "b2",
    val storagePath: String = "",
    val uploadedByUid: String = "",
    val uploadedByUsername: String = "",
    val createdAt: Long = 0L,
    val playCount: Long = 0L
) {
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
            durationSec = durationSec,
            tags = "Community Vault"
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
    val fileSizeBytes: Long
)

@Immutable
data class VaultUploadProgress(
    val fileName: String,
    val progress: Float
)
