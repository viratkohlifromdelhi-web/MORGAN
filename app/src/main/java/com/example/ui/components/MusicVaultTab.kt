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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.LocalDjControlState
import com.example.data.PickedMp3Draft
import com.example.data.RoomDjRepository
import com.example.data.RoomDjState
import com.example.data.SharedMusicRepository
import com.example.data.SharedTrack
import com.example.data.SoloMusicPlayer
import com.example.data.SoloPlaybackState
import com.example.data.VaultUploadProgress
import com.example.data.VoiceCallManager
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Collaborative Community Music Vault tab inside [RoomDjSheet].
 *
 * - Dual-Mode Playback: broadcasts live via Agora when connected to voice/GC/game room,
 *   or plays immediately in Solo Listening mode via [SoloMusicPlayer] when outside a call.
 * - Any signed-in user can pick a local `.mp3` (`<= 15 MB`) via zero-permission SAF
 *   [ActivityResultContracts.OpenDocument], review Title & Artist, and upload to Backblaze B2
 *   (with Supabase Storage fallback) + Firestore `shared_music`.
 * - ONLY Admin (`jbycNE0K3rT07ZJvW8fksmkRyUz2`) sees the Crimson delete button.
 */
@Composable
fun MusicVaultTab(
    djUsername: String,
    isInActiveVoice: Boolean,
    localDj: LocalDjControlState,
    roomDjState: RoomDjState?,
    soloState: SoloPlaybackState,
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
    var failedUploadInfo by remember { mutableStateOf<Triple<PickedMp3Draft, String, String>?>(null) }
    var trackPendingDelete by remember { mutableStateOf<SharedTrack?>(null) }
    var isDeletingTrack by remember { mutableStateOf(false) }

    val filteredTracks = remember(allTracks, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) {
            allTracks
        } else {
            allTracks.filter { track ->
                track.title.lowercase().contains(q) ||
                    cleanTrackDisplayName(track.title).lowercase().contains(q) ||
                    track.artist.lowercase().contains(q) ||
                    cleanTrackDisplayName(track.artist).lowercase().contains(q) ||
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
                openMp3Launcher.launch(SharedMusicRepository.SUPPORTED_PICKER_MIME_TYPES)
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Could not open audio picker: ${err.localizedMessage ?: "unavailable"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    remember(context) {
        com.example.audio.VaultRecordingRepository.init(context)
        true
    }
    val vaultRecordingsFlow = remember { com.example.audio.VaultRecordingRepository.observeRecordings() }
    val allVaultRecordings by vaultRecordingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.audio.VaultRecordingRepository.getLastCached()
    )
    var selectedVaultSection by remember { mutableStateOf(0) } // 0 = Songs, 1 = Game Recordings

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isDualColumn = maxWidth >= 600.dp
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isDualColumn) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { selectedVaultSection = 0 },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedVaultSection == 0) palette.accent.copy(alpha = 0.16f) else palette.surfaceInput,
                        border = BorderStroke(
                            1.dp,
                            if (selectedVaultSection == 0) palette.accent else Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("music_vault_section_songs")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = "Songs (${allTracks.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (selectedVaultSection == 0) palette.accent else palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        onClick = { selectedVaultSection = 1 },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedVaultSection == 1) palette.accent.copy(alpha = 0.16f) else palette.surfaceInput,
                        border = BorderStroke(
                            1.dp,
                            if (selectedVaultSection == 1) palette.accent else Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("music_vault_section_recordings")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = "Game Recordings (${allVaultRecordings.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (selectedVaultSection == 1) palette.accent else palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (MorganTheme.colors.isNothing) {
                // Follow the sheet palette polarity so dark chat sheets never get a white Nothing card.
                val tokens = nothingTokensFor(palette.isDark, MorganTheme.appearanceStudio.accentMode)
                val soloPlaying = SoloMusicPlayer.state.collectAsStateWithLifecycle().value.isPlaying
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.surfaceCard)
                        .border(1.dp, tokens.hairline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NothingEqualizerBars(
                        isPlaying = soloPlaying,
                        columns = 7,
                        rows = 5,
                        tokens = tokens,
                        modifier = Modifier.width(68.dp).height(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (soloPlaying) "VAULT OUTPUT • LIVE" else "AUDIO VAULT • READY",
                            style = NothingTextStyles.MonoPill,
                            color = if (soloPlaying) tokens.nothingRed else tokens.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${allTracks.size} SONGS • ${allVaultRecordings.size} RECORDINGS",
                            style = NothingTextStyles.MonoTimestamp,
                            color = tokens.inkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!isDualColumn && selectedVaultSection == 1) {
                GameRecordingsColumn(
                    palette = palette,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
    Column(modifier = Modifier.weight(1f).fillMaxSize()) {
        // 1. Borderless Tonal Search Bar + Accented "+ Add MP3" Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceInput,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 13.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(17.dp)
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
                            onClick = { searchQuery = "" }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear vault search",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                }
            }

            Surface(
                onClick = launchMp3Picker,
                enabled = !isInspectingFile && uploadProgress == null,
                shape = RoundedCornerShape(14.dp),
                color = palette.accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("vault_add_mp3_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isInspectingFile) {
                        NothingMatrixLoader(
                            sizeDp = 16.dp,
                            tokens = remember(palette) { palette.toNothingTokens() }
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add MP3 to Vault",
                            tint = palette.accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = "Add Audio",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        ),
                        color = palette.accent,
                        maxLines = 1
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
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
                                fontSize = 12.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HardwareProgressBar(
                        progress = activeUpload.progress.coerceIn(0f, 1f),
                        fillColor = palette.accent,
                        trackColor = palette.borderSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                    )
                }
            }
        }

        // 2b. Inline retry chip when an upload drops so user can retry immediately
        val retryUpload = failedUploadInfo
        AnimatedVisibility(
            visible = retryUpload != null && uploadProgress == null,
            enter = expandVertically(tween(180)) + fadeIn(tween(150)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
        ) {
            val info = retryUpload ?: return@AnimatedVisibility
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MorganTheme.colors.danger.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MorganTheme.colors.danger.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Upload failed: \"${info.second}\"",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            failedUploadInfo = null
                            uploadProgress = VaultUploadProgress(fileName = info.first.fileName, progress = 0.02f)
                            scope.launch {
                                val res = SharedMusicRepository.uploadMp3ToVault(
                                    context = context,
                                    draft = info.first,
                                    editedTitle = info.second,
                                    editedArtist = info.third,
                                    uploadedByUsername = djUsername,
                                    onProgress = { p ->
                                        uploadProgress = VaultUploadProgress(fileName = info.first.fileName, progress = p)
                                    }
                                )
                                uploadProgress = null
                                res.fold(
                                    onSuccess = { saved ->
                                        Toast.makeText(context, "Added \"${saved.title}\" to Vault!", Toast.LENGTH_SHORT).show()
                                    },
                                    onFailure = { err ->
                                        failedUploadInfo = info
                                        Toast.makeText(context, err.message ?: "Upload failed.", Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        }
                    ) {
                        Text("Retry", color = palette.accent, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 3. Community Vault Track List or Empty State (crafted vinyl/cassette hardware deck)
        if (filteredTracks.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VaultEmptyDeckArtwork(
                    palette = palette,
                    modifier = Modifier.size(116.dp)
                )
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
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("vault_upload_first_cta")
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
                                text = "Upload HQ Audio",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = palette.onAccent
                            )
                        }
                    }
                }
            }
        } else {
            val dividerColor = if (palette.isDark) {
                Color.White.copy(alpha = 0.05f)
            } else {
                palette.borderSubtle.copy(alpha = 0.55f)
            }
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 10.dp,
                    end = 10.dp,
                    top = 4.dp,
                    bottom = 14.dp
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = filteredTracks,
                    key = { _, it -> it.id },
                    contentType = { _, _ -> "vault_track_row" }
                ) { index, track ->
                    val isCurrentVoice = isInActiveVoice && (
                        localDj.activeTrack?.id == track.id ||
                            (roomDjState?.trackId == track.id && roomDjState.isActive)
                        )
                    val isCurrentSolo = !isInActiveVoice &&
                        soloState.isActive &&
                        soloState.activeTrack?.id == track.id
                    val isCurrent = isCurrentVoice || isCurrentSolo

                    val isBufferingThis = if (isInActiveVoice) {
                        (localDj.activeTrack?.id == track.id && localDj.status == DjPlaybackStatus.BUFFERING) ||
                            (localDj.activeTrack?.id != track.id && roomDjState?.trackId == track.id && roomDjState.isBuffering)
                    } else {
                        isCurrentSolo && soloState.isBuffering
                    }
                    val isPlayingThis = if (isInActiveVoice) {
                        (localDj.activeTrack?.id == track.id && localDj.status == DjPlaybackStatus.PLAYING) ||
                            (localDj.activeTrack?.id != track.id && roomDjState?.trackId == track.id && roomDjState.isPlaying)
                    } else {
                        isCurrentSolo && soloState.isPlaying
                    }

                    VaultTrackRowCard(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isPlayingThis,
                        isBuffering = isBufferingThis,
                        showAdminDelete = isAdmin,
                        palette = palette,
                        onPlayClick = {
                            FeedbackManager.playUiTap()
                            if (isInActiveVoice) {
                                val isSameLocal = localDj.activeTrack?.id == track.id &&
                                    (localDj.status == DjPlaybackStatus.PLAYING || localDj.status == DjPlaybackStatus.PAUSED)
                                val isSameRemote = roomDjState?.trackId == track.id &&
                                    roomDjState.isActive &&
                                    !roomDjState.isBuffering
                                if (isSameLocal || isSameRemote) {
                                    VoiceCallManager.toggleRoomDjPauseResume(roomDjState)
                                } else {
                                    VoiceCallManager.playVaultTrack(track = track, djUsername = djUsername)
                                }
                            } else {
                                if (isCurrentSolo &&
                                    (soloState.status == DjPlaybackStatus.PLAYING || soloState.status == DjPlaybackStatus.PAUSED)
                                ) {
                                    SoloMusicPlayer.togglePauseResume()
                                } else {
                                    SoloMusicPlayer.playVaultTrack(context = context, track = track)
                                }
                            }
                        },
                        onAdminDeleteClick = {
                            FeedbackManager.playUiTap()
                            trackPendingDelete = track
                        }
                    )

                    if (!isCurrent && index < filteredTracks.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = dividerColor,
                            modifier = Modifier.padding(start = 70.dp, end = 12.dp)
                        )
                    }
                }

                // Dashed Squad Upload Drop-Zone whenever Vault has fewer than 5 tracks
                if (allTracks.size < 5 && searchQuery.isBlank()) {
                    item(key = "vault_squad_upload_drop_zone") {
                        SquadUploadDropZoneCard(
                            palette = palette,
                            enabled = !isInspectingFile && uploadProgress == null,
                            onClick = launchMp3Picker,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp)
                        )
                    }
                }
            }
        }
    }
            if (isDualColumn) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxSize()
                        .background(palette.textPrimary.copy(alpha = 0.08f))
                )
                GameRecordingsColumn(
                    palette = palette,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                )
            }
            } // end Row
            } // end else
        } // end outer Column
    } // end BoxWithConstraints

    // 4. Upload Confirmation Dialog (Edit Title & Artist before uploading)
    val draft = pendingDraft
    if (draft != null) {
        AlertDialog(
            onDismissRequest = { pendingDraft = null },
            shape = RoundedCornerShape(20.dp),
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
                                    append(draft.fileExtension.uppercase())
                                    if (draft.bitrateKbps > 0) {
                                        append(" · ")
                                        append("${draft.bitrateKbps} kbps")
                                    }
                                    if (draft.durationSec > 0) {
                                        append(" · ")
                                        append(RoomDjRepository.formatDuration(draft.durationSec))
                                    }
                                    append(" · ")
                                    append(SharedMusicRepository.formatFileSize(draft.fileSizeBytes))
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = draft.fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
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
                            unfocusedLabelColor = palette.textSecondary,
                            cursorColor = palette.accent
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
                            unfocusedLabelColor = palette.textSecondary,
                            cursorColor = palette.accent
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
                        failedUploadInfo = null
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
                                    failedUploadInfo = null
                                    Toast.makeText(
                                        context,
                                        "Added \"${saved.title}\" to Community Vault!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onFailure = { err ->
                                    failedUploadInfo = Triple(chosenDraft, finalTitle, finalArtist)
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Upload failed. Tap Retry to try again.",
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
            shape = RoundedCornerShape(20.dp),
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
                                    if (localDj.activeTrack?.id == deleteTarget.id ||
                                        (isInActiveVoice && roomDjState?.trackId == deleteTarget.id)
                                    ) {
                                        VoiceCallManager.stopDj()
                                    }
                                    if (soloState.activeTrack?.id == deleteTarget.id) {
                                        SoloMusicPlayer.stop()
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
                        containerColor = MorganTheme.colors.danger,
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

private val WEB_RIP_BRACKETED_TAG_REGEX = Regex(
    """(?i)[\(\[]([^)\]]*(?:\.(?:com|co|in|org|net|fm|pk|cc|me|info|xyz)|kbps|320k|128k|djpunjab|pagalworld|pagalnew|mp3song|songspk|mr[-_\s]?jatt|pendujatt|koshalworld|djjohal|wapking|downloadming|webmusic|mrjatt|sensongs|masstamilan|naasongs)[^)\]]*)[\)\]]"""
)
private val WEB_RIP_UNCLOSED_TAG_REGEX = Regex(
    """(?i)[\(\[][^)\]]*(?:\.(?:com|co|in|org|net|fm|pk|cc)|kbps|djpunjab|pagalworld|pagalnew|mp3song|songspk|mr[-_\s]?jatt|pendujatt|koshalworld|djjohal|wapking|webmusic).*$"""
)
private val WEB_RIP_BARE_TOKEN_REGEX = Regex(
    """(?i)\b(?:www\.)?(?:djpunjab|pagalworld|pagalnew|mp3song|songspk|mr[-_]?jatt|pendujatt|koshalworld|djjohal|wapking|downloadming|webmusic)(?:\.[a-z]{2,4})+\b|\b(?:320|256|192|128)\s*kbps\b"""
)
private val AUDIO_EXT_REGEX = Regex("""(?i)\.(?:mp3|m4a|wav|aac|flac|ogg)$""")

/**
 * Display-only formatter that strips common web-rip MP3 suffixes such as
 * `(DjPunjab.CoM)`, `(Pagalworld.Com.co)`, `[320kbps]`, `(Mp3Song)`, `.mp3`,
 * and trailing separator clutter without modifying stored Firestore records.
 */
internal fun cleanTrackDisplayName(raw: String): String {
    if (raw.isBlank()) return ""
    var cleaned = raw.trim()
    cleaned = AUDIO_EXT_REGEX.replace(cleaned, "")
    cleaned = WEB_RIP_BRACKETED_TAG_REGEX.replace(cleaned, " ")
    cleaned = WEB_RIP_UNCLOSED_TAG_REGEX.replace(cleaned, " ")
    cleaned = WEB_RIP_BARE_TOKEN_REGEX.replace(cleaned, " ")
    cleaned = cleaned
        .replace('_', ' ')
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
        .trimEnd('-', '|', '.', ',', ':', ';', '(', '[')
        .trim()
    return cleaned
}

@Composable
internal fun HardwareProgressBar(
    progress: Float,
    fillColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .fillMaxSize()
                .clip(CircleShape)
                .background(fillColor)
        )
    }
}

@Composable
private fun VaultEmptyDeckArtwork(
    palette: RoomDjPalette,
    modifier: Modifier = Modifier
) {
    val ringColor = palette.textSecondary.copy(alpha = 0.25f)
    val rimColor = palette.borderSubtle
    val housingColor = palette.cardBg
    val accent = palette.accent
    val ink = palette.textPrimary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(housingColor)
            .border(BorderStroke(1.dp, rimColor), RoundedCornerShape(24.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val center = Offset(size.width * 0.44f, size.height * 0.54f)
            val vinylR = size.minDimension * 0.40f
            // Vinyl grooves
            drawCircle(color = ink.copy(alpha = 0.14f), radius = vinylR, center = center)
            drawCircle(
                color = ringColor,
                radius = vinylR * 0.80f,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawCircle(
                color = ringColor,
                radius = vinylR * 0.62f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
            // Center label & spindle
            drawCircle(color = accent, radius = vinylR * 0.34f, center = center)
            drawCircle(color = housingColor, radius = vinylR * 0.11f, center = center)
            // Corner machined tonearm pivot + arm
            val pivot = Offset(size.width * 0.84f, size.height * 0.18f)
            drawCircle(color = ink.copy(alpha = 0.5f), radius = 4.dp.toPx(), center = pivot)
            drawLine(
                color = ink.copy(alpha = 0.68f),
                start = pivot,
                end = Offset(size.width * 0.72f, size.height * 0.56f),
                strokeWidth = 2.4.dp.toPx()
            )
            drawCircle(color = accent, radius = 2.6.dp.toPx(), center = Offset(size.width * 0.72f, size.height * 0.56f))
            // Corner screw dots
            val screwR = 1.8.dp.toPx()
            val inset = 4.dp.toPx()
            drawCircle(color = ringColor, radius = screwR, center = Offset(inset, inset))
            drawCircle(color = ringColor, radius = screwR, center = Offset(size.width - inset, size.height - inset))
        }
    }
}

@Composable
private fun SquadUploadDropZoneCard(
    palette: RoomDjPalette,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dashColor = palette.accent.copy(alpha = 0.36f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surfaceInput.copy(alpha = 0.45f))
            .drawBehind {
                val strokePx = 1.2.dp.toPx()
                val radiusPx = 18.dp.toPx()
                drawRoundRect(
                    color = dashColor,
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
                    ),
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp)
            .testTag("vault_squad_upload_drop_zone"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudUpload,
                    contentDescription = "Upload an MP3 for your squad",
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = "Upload HQ audio for your squad",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                ),
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "MP3, M4A, AAC, WAV, FLAC, OGG · Up to 50 MB lossless",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = palette.textSecondary,
                textAlign = TextAlign.Center
            )
        }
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
    val displayTitle = remember(track.title) {
        cleanTrackDisplayName(track.title).ifBlank { track.title.trim().ifBlank { "Untitled Track" } }
    }
    val displayArtist = remember(track.artist) {
        cleanTrackDisplayName(track.artist).ifBlank { "Community Vault" }
    }
    val artStyle = remember(track.id, displayTitle) {
        resolveGenreArtStyle(
            title = displayTitle,
            subtitle = displayArtist,
            tags = "vault",
            sourceType = DjSourceType.VAULT,
            seedKey = track.id
        )
    }
    val durationLabel = if (track.durationSec > 0) RoomDjRepository.formatDuration(track.durationSec) else ""
    val rowTokens = remember(palette) { palette.toNothingTokens() }

    Surface(
        onClick = onPlayClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrent) palette.cardActiveBg else Color.Transparent,
        border = if (isCurrent) BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (isCurrent) 2.dp else 0.dp)
            .testTag("vault_track_card_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 46.dp Crafted Vinyl Badge (Live Equalizer overlay when playing)
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(artStyle.brush),
                contentAlignment = Alignment.Center
            ) {
                // Subtle etched vinyl groove rings behind badge glyph
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = size.minDimension * 0.42f,
                        center = c,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.16f),
                        radius = size.minDimension * 0.28f,
                        center = c,
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }
                when {
                    isBuffering -> {
                        NothingMatrixLoader(
                            sizeDp = 20.dp,
                            tokens = remember(palette) { palette.toNothingTokens(invertForAccentButton = true) }
                        )
                    }
                    isPlaying -> {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            barColor = Color.White,
                            barCount = 4,
                            barWidth = 2.8.dp,
                            maxHeight = 16.dp
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = artStyle.icon,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        ),
                        color = if (isCurrent) palette.accent else palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (durationLabel.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.surfaceInput)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = durationLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.textSecondary
                            )
                        }
                    }
                }
                Text(
                    text = displayArtist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = palette.textPrimary.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "@${track.uploadedByUsername.ifBlank { "member" }}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (track.fileExtension.isNotBlank()) {
                        val badgeLabel = buildString {
                            append(track.fileExtension.uppercase())
                            if (track.bitrateKbps > 0) append(" ${track.bitrateKbps}k")
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(palette.accentSoft.copy(alpha = 0.7f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.accent
                            )
                        }
                    }
                    Text(
                        text = "▶ ${track.playCount}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.textSecondary.copy(alpha = 0.85f)
                    )
                }
            }

            // Active-only equalizer / buffering / paused badge (no repetitive idle Play circles!)
            if (isBuffering || isPlaying || isCurrent) {
                Spacer(modifier = Modifier.width(8.dp))
                when {
                    isBuffering -> {
                        NothingMatrixLoader(
                            sizeDp = 18.dp,
                            tokens = rowTokens,
                            modifier = Modifier.testTag("vault_track_play_pause_${track.id}")
                        )
                    }
                    isPlaying -> {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            barColor = palette.accent,
                            barCount = 4,
                            barWidth = 2.8.dp,
                            maxHeight = 16.dp,
                            modifier = Modifier.testTag("vault_track_play_pause_${track.id}")
                        )
                    }
                    isCurrent -> {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(palette.accentSoft)
                                .testTag("vault_track_play_pause_${track.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume $displayTitle",
                                tint = palette.accent,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            if (showAdminDelete) {
                Spacer(modifier = Modifier.width(2.dp))
                IconButton(
                    onClick = onAdminDeleteClick,
                    modifier = Modifier.testTag("vault_admin_delete_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete track (Admin only)",
                        tint = if (palette.isDark) Color(0xFFEF4444) else Color(0xFFD71921),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
