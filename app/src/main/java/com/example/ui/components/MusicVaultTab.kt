package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DjPlaybackStatus
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.LocalDjControlState
import com.example.data.PickedMp3Draft
import com.example.data.RoomDjRepository
import com.example.data.RoomDjState
import com.example.data.SharedMusicRepository
import com.example.data.SharedTrack
import com.example.data.VaultUploadProgress
import com.example.data.VoiceCallManager
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Collaborative Community Music Vault tab inside [RoomDjSheet].
 *
 * - Any signed-in Morgan user can pick a local `.mp3` (`<= 15 MB`) via zero-permission SAF
 *   [ActivityResultContracts.OpenDocument], review/edit Title & Artist, and upload to Backblaze B2
 *   (with automatic Supabase Storage fallback) + Firestore `shared_music`.
 * - ONLY Admin (`jbycNE0K3rT07ZJvW8fksmkRyUz2`) sees the Crimson delete button and can remove tracks.
 * - Tapping any track in an active voice/game room broadcasts via Agora `startAudioMixing` with
 *   local `MediaFileCache` caching for instant zero-bandwidth repeat playback.
 */
@Composable
fun MusicVaultTab(
    djUsername: String,
    isInActiveVoice: Boolean,
    localDj: LocalDjControlState,
    roomDjState: RoomDjState?,
    palette: RoomDjPalette,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentUid = remember {
        FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
    }
    val isAdmin = remember(currentUid) { SharedMusicRepository.isVaultAdmin(currentUid) }

    val vaultFlow = remember { SharedMusicRepository.observeSharedTracks() }
    val allTracks by vaultFlow.collectAsStateWithLifecycle(
        initialValue = SharedMusicRepository.getLastCachedTracks()
    )

    var searchQuery by remember { mutableStateOf("") }
    var isInspectingFile by remember { mutableStateOf(false) }
    var pendingDraft by remember { mutableStateOf<PickedMp3Draft?>(null) }
    var draftTitle by remember { mutableStateOf("") }
    var draftArtist by remember { mutableStateOf("") }
    var uploadProgress by remember { mutableStateOf<VaultUploadProgress?>(null) }
    var trackPendingDelete by remember { mutableStateOf<SharedTrack?>(null) }
    var isDeletingTrack by remember { mutableStateOf(false) }

    val filteredTracks = remember(allTracks, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) {
            allTracks
        } else {
            allTracks.filter { track ->
                track.title.lowercase().contains(q) ||
                    track.artist.lowercase().contains(q) ||
                    track.uploadedByUsername.lowercase().contains(q)
            }
        }
    }

    // Zero-permission Storage Access Framework MP3 document picker
    val openMp3Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isInspectingFile = true
        scope.launch {
            val result = SharedMusicRepository.inspectPickedMp3(context, uri)
            isInspectingFile = false
            result.fold(
                onSuccess = { draft ->
                    pendingDraft = draft
                    draftTitle = draft.title
                    draftArtist = draft.artist
                },
                onFailure = { err ->
                    Toast.makeText(
                        context,
                        err.message ?: SharedMusicRepository.MAX_MP3_ERROR_MESSAGE,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    val launchMp3Picker: () -> Unit = {
        FeedbackManager.playUiTap()
        if (uploadProgress != null) {
            Toast.makeText(context, "Finish current upload before adding another track.", Toast.LENGTH_SHORT).show()
        } else {
            runCatching {
                openMp3Launcher.launch(arrayOf("audio/mpeg", "audio/mp3"))
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Could not open MP3 picker: ${err.localizedMessage ?: "unavailable"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 1. Top Action Bar: Compact Pill Search + Accented "+ Add MP3" Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search Vault songs or uploaders...",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = palette.textSecondary.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = palette.textPrimary,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear vault search",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = launchMp3Picker,
                enabled = !isInspectingFile && uploadProgress == null,
                shape = CircleShape,
                color = palette.accent,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .height(44.dp)
                    .testTag("vault_add_mp3_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isInspectingFile) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = palette.onAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add MP3 to Vault",
                            tint = palette.onAccent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = "Add MP3",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp
                        ),
                        color = palette.onAccent
                    )
                }
            }
        }

        // 2. Animated Upload Progress Banner
        AnimatedVisibility(
            visible = uploadProgress != null,
            enter = expandVertically(tween(180)) + fadeIn(tween(150)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
        ) {
            val activeUpload = uploadProgress ?: return@AnimatedVisibility
            val pct = (activeUpload.progress * 100f).roundToInt().coerceIn(0, 100)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.accentSoft,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .testTag("vault_upload_progress_banner")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Uploading \"${activeUpload.fileName}\" · $pct%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { activeUpload.progress.coerceIn(0f, 1f) },
                        color = palette.accent,
                        trackColor = palette.borderSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 3. Community Vault Track List or Empty State
        if (filteredTracks.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        "No Vault tracks match \"$searchQuery\""
                    } else {
                        "No tracks in the Vault yet — upload the first .MP3 for your squad!"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        lineHeight = 20.sp
                    ),
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
                if (searchQuery.isBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        onClick = launchMp3Picker,
                        shape = CircleShape,
                        color = palette.accent,
                        modifier = Modifier.testTag("vault_upload_first_cta")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                tint = palette.onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Upload First MP3",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = palette.onAccent
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 4.dp,
                    bottom = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredTracks, key = { it.id }) { track ->
                    val isCurrentLocal = localDj.activeTrack?.id == track.id
                    val isCurrentRoom = roomDjState?.trackId == track.id && roomDjState.isActive
                    val isCurrent = isCurrentLocal || isCurrentRoom
                    val isBufferingThis = isCurrentLocal && localDj.status == DjPlaybackStatus.BUFFERING
                    val isPlayingThis = (isCurrentLocal && localDj.status == DjPlaybackStatus.PLAYING) ||
                        (!isCurrentLocal && isCurrentRoom && roomDjState?.isPlaying == true)

                    VaultTrackRowCard(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isPlayingThis,
                        isBuffering = isBufferingThis,
                        showAdminDelete = isAdmin,
                        palette = palette,
                        onPlayClick = {
                            FeedbackManager.playUiTap()
                            if (!isInActiveVoice) {
                                Toast.makeText(
                                    context,
                                    "Join a game or voice chat to play as Room DJ",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else if (isCurrentLocal &&
                                (localDj.status == DjPlaybackStatus.PLAYING || localDj.status == DjPlaybackStatus.PAUSED)
                            ) {
                                VoiceCallManager.togglePauseResume()
                            } else {
                                VoiceCallManager.playVaultTrack(track = track, djUsername = djUsername)
                            }
                        },
                        onAdminDeleteClick = {
                            FeedbackManager.playUiTap()
                            trackPendingDelete = track
                        }
                    )
                }
            }
        }
    }

    // 4. Upload Confirmation Dialog (Edit Title & Artist before uploading)
    val draft = pendingDraft
    if (draft != null) {
        AlertDialog(
            onDismissRequest = { pendingDraft = null },
            containerColor = palette.sheetBg,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    text = "Add Song to Vault",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = palette.accentSoft
                        ) {
                            Text(
                                text = buildString {
                                    if (draft.durationSec > 0) {
                                        append(RoomDjRepository.formatDuration(draft.durationSec))
                                        append(" · ")
                                    }
                                    append(SharedMusicRepository.formatFileSize(draft.fileSizeBytes))
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = draft.fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it.take(80) },
                        label = { Text("Song Title") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.borderSubtle,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedLabelColor = palette.accent,
                            unfocusedLabelColor = palette.textSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_upload_title_input")
                    )
                    OutlinedTextField(
                        value = draftArtist,
                        onValueChange = { draftArtist = it.take(60) },
                        label = { Text("Artist") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.borderSubtle,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedLabelColor = palette.accent,
                            unfocusedLabelColor = palette.textSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_upload_artist_input")
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDraft = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosenDraft = draft
                        val finalTitle = draftTitle.trim().ifBlank { chosenDraft.title }
                        val finalArtist = draftArtist.trim().ifBlank { "Unknown Artist" }
                        pendingDraft = null
                        uploadProgress = VaultUploadProgress(fileName = chosenDraft.fileName, progress = 0.02f)
                        scope.launch {
                            val res = SharedMusicRepository.uploadMp3ToVault(
                                context = context,
                                draft = chosenDraft,
                                editedTitle = finalTitle,
                                editedArtist = finalArtist,
                                uploadedByUsername = djUsername,
                                onProgress = { p ->
                                    uploadProgress = VaultUploadProgress(fileName = chosenDraft.fileName, progress = p)
                                }
                            )
                            uploadProgress = null
                            res.fold(
                                onSuccess = { saved ->
                                    Toast.makeText(
                                        context,
                                        "Added \"${saved.title}\" to Community Vault!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Upload failed. Please try again.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    ),
                    modifier = Modifier.testTag("vault_confirm_upload_button")
                ) {
                    Text("Upload to Vault", fontWeight = FontWeight.ExtraBold)
                }
            }
        )
    }

    // 5. Admin-Only Delete Confirmation Dialog
    val deleteTarget = trackPendingDelete
    if (isAdmin && deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingTrack) trackPendingDelete = null },
            containerColor = palette.sheetBg,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    text = "Delete Track?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                Text(
                    text = "Remove \"${deleteTarget.title}\" by ${deleteTarget.artist} from the Community Music Vault for everyone?"
                )
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingTrack,
                    onClick = { trackPendingDelete = null }
                ) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    enabled = !isDeletingTrack,
                    onClick = {
                        isDeletingTrack = true
                        scope.launch {
                            val res = SharedMusicRepository.deleteTrackAsAdmin(context, deleteTarget)
                            isDeletingTrack = false
                            trackPendingDelete = null
                            res.fold(
                                onSuccess = {
                                    if (localDj.activeTrack?.id == deleteTarget.id) {
                                        VoiceCallManager.stopDj()
                                    }
                                    Toast.makeText(
                                        context,
                                        "Removed \"${deleteTarget.title}\" from Vault.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Could not delete track.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("vault_confirm_delete_button")
                ) {
                    Text(if (isDeletingTrack) "Deleting…" else "Delete", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun VaultTrackRowCard(
    track: SharedTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    showAdminDelete: Boolean,
    palette: RoomDjPalette,
    onPlayClick: () -> Unit,
    onAdminDeleteClick: () -> Unit
) {
    val playsLabel = if (track.playCount == 1L) "1 play" else "${track.playCount} plays"
    val metaLine = buildString {
        if (track.durationSec > 0) {
            append(RoomDjRepository.formatDuration(track.durationSec))
            append(" · ")
        }
        append("Added by @${track.uploadedByUsername.ifBlank { "member" }}")
        append(" · ")
        append(playsLabel)
    }

    Surface(
        onClick = onPlayClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) palette.cardActiveBg else palette.cardBg,
        border = BorderStroke(
            width = if (isCurrent) 1.4.dp else 1.dp,
            color = if (isCurrent) palette.accent.copy(alpha = 0.8f) else palette.borderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_track_card_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 46.dp Tinted Vinyl/Music Icon Badge (Live Equalizer when playing)
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (isCurrent) {
                                listOf(palette.accent, palette.accent.copy(alpha = 0.55f))
                            } else {
                                listOf(palette.accent.copy(alpha = 0.25f), palette.accent.copy(alpha = 0.10f))
                            }
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isBuffering -> {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = if (isCurrent) palette.onAccent else palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    isPlaying -> {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            barColor = palette.onAccent,
                            barWidth = 3.dp,
                            maxHeight = 18.dp
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = if (isCurrent) palette.onAccent else palette.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    color = if (isCurrent) palette.accent else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist.ifBlank { "Unknown Artist" },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    ),
                    color = palette.textPrimary.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showAdminDelete) {
                IconButton(
                    onClick = onAdminDeleteClick,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("vault_admin_delete_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete track (Admin only)",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (!isPlaying && !isBuffering) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isCurrent) palette.accent else palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${track.title}",
                        tint = if (isCurrent) palette.onAccent else palette.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
