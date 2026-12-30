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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.example.audio.VaultRecordingPlayer
import com.example.audio.VaultRecordingRepository
import com.example.audio.VaultStorageSummary
import com.example.audio.formatPlaybackSpeed
import com.example.audio.formatRecordingBytes
import com.example.data.DjPlaybackStatus
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.LocalDjControlState
import com.example.data.PickedMp3Draft
import com.example.data.RepeatMode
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
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.morganLucentPanel
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Hardware-deck Community Music Vault & Local Game Recordings tab inside [RoomDjSheet].
 *
 * - Phone (`< 600.dp`): segmented pill (`SONGS [N]` | `GAME RECORDINGS [N]` with fixed-width `tnum` count slots).
 * - Tablet (`>= 600.dp`): side-by-side dual column with independent scroll & search.
 * - Hero Mini-Deck header (`morganLucentPanel`) with procedural deterministic cover art,
 *   live 7-column `NothingEqualizerBars`, `NothingSeekSlider`, Prev/Play-Pause/Next, Shuffle,
 *   Repeat (`OFF`/`ALL`/`ONE`), Speed (`1×`/`1.25×`/`1.5×`/`2×`), Queue sheet, and Room DJ handoff.
 * - Storage telemetry pill (`Local Vault: X clips • Y MB`) -> storage manager dialog.
 * - ONLY Admin (`jbycNE0K3rT07ZJvW8fksmkRyUz2`) sees the delete button on Community Vault songs.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val tokens = nothingTokensFor(palette.isDark, MorganTheme.appearanceStudio.accentMode)

    val currentUid = remember {
        FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
    }
    val isAdmin = remember(currentUid) { SharedMusicRepository.isVaultAdmin(currentUid) }

    val vaultFlow = remember { SharedMusicRepository.observeSharedTracks() }
    val allTracks by vaultFlow.collectAsStateWithLifecycle(
        initialValue = SharedMusicRepository.getLastCachedTracks()
    )

    remember(context) {
        VaultRecordingRepository.init(context)
        true
    }
    val vaultRecordingsFlow = remember { VaultRecordingRepository.observeRecordings() }
    val allVaultRecordings by vaultRecordingsFlow.collectAsStateWithLifecycle(
        initialValue = VaultRecordingRepository.getLastCached()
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
    var selectedVaultSection by remember { mutableStateOf(0) } // 0 = Songs, 1 = Game Recordings

    // Storage manager & Queue sheet state
    var storageDialogVisible by remember { mutableStateOf(false) }
    var storageSummary by remember { mutableStateOf(VaultStorageSummary()) }
    var isClearingCache by remember { mutableStateOf(false) }
    var isDeckExpanded by remember { mutableStateOf(false) }
    var queueSheetVisible by remember { mutableStateOf(false) }

    LaunchedEffect(allVaultRecordings, storageDialogVisible) {
        storageSummary = withContext(Dispatchers.IO) {
            VaultRecordingRepository.computeStorageSummary(context)
        }
    }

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

    // Zero-permission Storage Access Framework audio picker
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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isDualColumn = maxWidth >= 600.dp
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Slim Single-Line Docked Mini-Player Bar (~54.dp collapsed; expands full deck on tap)
            VaultHeroMiniDeckHeader(
                allTracks = allTracks,
                isInActiveVoice = isInActiveVoice,
                soloState = soloState,
                palette = palette,
                tokens = tokens,
                expanded = isDeckExpanded,
                onToggleExpanded = { isDeckExpanded = !isDeckExpanded },
                onOpenQueue = { queueSheetVisible = true },
                onShareActiveToRoomDj = {
                    val activeId = soloState.activeTrack?.id
                    val matchingTrack = allTracks.firstOrNull { it.id == activeId }
                    if (matchingTrack != null && isInActiveVoice) {
                        VoiceCallManager.playVaultTrack(track = matchingTrack, djUsername = djUsername)
                    } else {
                        Toast.makeText(context, "Join a voice channel to broadcast to Room DJ.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp)
            )

            // 2. Segmented Pill Row (Phone) with merged compact Storage Telemetry button
            if (!isDualColumn) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VaultSegmentPill(
                        label = "SONGS",
                        count = allTracks.size,
                        selected = selectedVaultSection == 0,
                        palette = palette,
                        onClick = { selectedVaultSection = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_vault_section_songs")
                    )
                    VaultSegmentPill(
                        label = "RECORDINGS",
                        count = allVaultRecordings.size,
                        selected = selectedVaultSection == 1,
                        palette = palette,
                        onClick = { selectedVaultSection = 1 },
                        modifier = Modifier
                            .weight(1.12f)
                            .testTag("music_vault_section_recordings")
                    )
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            storageDialogVisible = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surfaceInput,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("vault_storage_telemetry_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = "Manage local Vault storage",
                                tint = palette.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = formatRecordingBytes(storageSummary.localTotalBytes),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                // Tablet dual-column compact storage link inline
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            storageDialogVisible = true
                        },
                        shape = CircleShape,
                        color = palette.surfaceInput,
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("vault_storage_telemetry_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = "Manage local Vault storage",
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Local: ${storageSummary.localClipCount} clips • ${formatRecordingBytes(storageSummary.localTotalBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 3. Body: single column on phone, dual side-by-side column on tablet >= 600.dp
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
                        // Compact Search Bar + "+ Add Audio" Pill (~44.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(13.dp),
                                color = palette.surfaceInput,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search Vault songs...",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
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
                                                fontSize = 12.5.sp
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
                                shape = RoundedCornerShape(13.dp),
                                color = palette.accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .testTag("vault_add_mp3_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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

                        // Upload progress banner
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
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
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
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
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

                        // Upload retry chip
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
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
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

                        Spacer(modifier = Modifier.height(4.dp))

                        // Songs list or Empty State
                        if (filteredTracks.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 28.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                ProceduralAudioArtwork(
                                    seedKey = "empty_vault_deck",
                                    accentColor = palette.accent,
                                    isDark = palette.isDark,
                                    forceMotif = 0,
                                    modifier = Modifier.size(104.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        "No Vault tracks match \"$searchQuery\""
                                    } else {
                                        "Upload HQ audio for your squad"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = palette.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        "Try another keyword or clear search."
                                    } else {
                                        "MP3, M4A, AAC, WAV, FLAC, OGG • plays solo or live in Room DJ."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 4.dp)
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
                                                    SoloMusicPlayer.playVaultTrackFromQueue(
                                                        context = context,
                                                        tracks = filteredTracks,
                                                        track = track
                                                    )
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

                    // Tablet dual column right pane: independent GameRecordingsColumn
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
                }
            }
        }
    }

    // Storage Manager Dialog (strictly device-only recordings)
    if (storageDialogVisible) {
        AlertDialog(
            onDismissRequest = { if (!isClearingCache) storageDialogVisible = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = palette.sheetBg,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    text = "Local Vault Storage",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Game recordings are saved strictly on this device and are never uploaded to any server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    StorageMetricRow("Local Recordings", "${storageSummary.localClipCount} clips • ${formatRecordingBytes(storageSummary.localTotalBytes)}", palette)
                    StorageMetricRow("Device Free Space", formatRecordingBytes(storageSummary.freeSpaceBytes), palette)
                    StorageMetricRow("Cached Stream Files", formatRecordingBytes(storageSummary.cacheBytes), palette)

                    Button(
                        enabled = !isClearingCache,
                        onClick = {
                            isClearingCache = true
                            scope.launch {
                                val cleared = VaultRecordingRepository.clearCachedStreamFiles(context)
                                storageSummary = withContext(Dispatchers.IO) {
                                    VaultRecordingRepository.computeStorageSummary(context)
                                }
                                isClearingCache = false
                                Toast.makeText(
                                    context,
                                    "Cleared ${formatRecordingBytes(cleared)} of stream cache (recordings untouched).",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.surfaceInput,
                            contentColor = palette.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        if (isClearingCache) {
                            NothingMatrixLoader(sizeDp = 16.dp, tokens = tokens)
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Rounded.CleaningServices, null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Clear Cached Stream Files", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isClearingCache,
                    onClick = { storageDialogVisible = false }
                ) {
                    Text("Done", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Queue / Up Next Sheet
    if (queueSheetVisible) {
        VaultQueueSheet(
            soloState = soloState,
            palette = palette,
            onDismiss = { queueSheetVisible = false }
        )
    }

    // Upload Confirmation Dialog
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
                                    fontFamily = GeistMonoFontFamily,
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

    // Admin-Only Delete Confirmation Dialog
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

@Composable
private fun VaultSegmentPill(
    label: String,
    count: Int,
    selected: Boolean,
    palette: RoomDjPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.surfaceInput,
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.borderSubtle),
        modifier = modifier.height(42.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.35.sp
                ),
                color = if (selected) palette.accent else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(5.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .widthIn(min = 22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.textPrimary.copy(alpha = 0.08f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 9.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (selected) palette.accent else palette.textPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun VaultHeroMiniDeckHeader(
    allTracks: List<SharedTrack>,
    isInActiveVoice: Boolean,
    soloState: SoloPlaybackState,
    palette: RoomDjPalette,
    tokens: NothingPaletteTokens,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onOpenQueue: () -> Unit,
    onShareActiveToRoomDj: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTrack = soloState.activeTrack
    val isPlaying = soloState.isPlaying
    val isBuffering = soloState.isBuffering
    val deckTokens = remember(palette) { palette.toNothingTokens() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .morganLucentPanel(
                shape = RoundedCornerShape(14.dp),
                isDark = palette.isDark,
                borderColor = if (isPlaying) palette.accent.copy(alpha = 0.55f) else palette.borderSubtle,
                accentTint = palette.accent
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Slim single-line docked mini-player bar (~54.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onToggleExpanded)
                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                    .testTag("vault_mini_deck_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProceduralAudioArtwork(
                    seedKey = activeTrack?.id ?: "vault_hero_idle",
                    accentColor = palette.accent,
                    isDark = palette.isDark,
                    modifier = Modifier.size(36.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = activeTrack?.let { cleanTrackDisplayName(it.title).ifBlank { it.title } }
                            ?: "Audio Deck",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeTrack?.let { cleanTrackDisplayName(it.subtitle).ifBlank { "Community Vault" } }
                            ?: "${allTracks.size} tracks • tap to play",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 9.5.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (isPlaying) palette.accent else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        if (activeTrack != null) {
                            SoloMusicPlayer.togglePauseResume()
                        } else if (allTracks.isNotEmpty()) {
                            SoloMusicPlayer.setQueue(allTracks.map { it.toDjTrack() }, 0)
                            SoloMusicPlayer.playTrack(allTracks.first().toDjTrack())
                        }
                    },
                    shape = CircleShape,
                    color = palette.accent,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isBuffering) {
                            NothingMatrixLoader(
                                sizeDp = 16.dp,
                                tokens = palette.toNothingTokens(invertForAccentButton = true)
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = palette.onAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { SoloMusicPlayer.playNext() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("vault_mini_deck_expand")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse audio deck" else "Expand audio deck",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // On-demand expanded deck: EQ, isolated seek bar, Shuffle/Repeat/Speed/Queue/Room DJ
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(200)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isPlaying) "OUTPUT • LIVE" else "OUTPUT • STANDBY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.6.sp
                            ),
                            color = if (isPlaying) palette.accent else palette.textSecondary
                        )
                        NothingEqualizerBars(
                            isPlaying = isPlaying,
                            columns = 7,
                            rows = 5,
                            tokens = deckTokens,
                            modifier = Modifier.width(62.dp).height(22.dp)
                        )
                    }

                    if (activeTrack != null && !activeTrack.isRadio) {
                        IsolatedVaultHeroSeekRow(
                            soloState = soloState,
                            palette = palette,
                            deckTokens = deckTokens
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { SoloMusicPlayer.toggleShuffle() }) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Toggle shuffle",
                                tint = if (soloState.shuffleEnabled) palette.accent else palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { SoloMusicPlayer.playPrevious() }) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous track",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = { SoloMusicPlayer.cycleRepeatMode() }) {
                            Icon(
                                imageVector = if (soloState.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat mode ${soloState.repeatMode.label}",
                                tint = if (soloState.repeatMode != RepeatMode.OFF) palette.accent else palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Surface(
                            onClick = { SoloMusicPlayer.cyclePlaybackSpeed() },
                            shape = RoundedCornerShape(8.dp),
                            color = palette.surfaceInput,
                            modifier = Modifier.heightIn(min = 32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(
                                    text = formatPlaybackSpeed(soloState.playbackSpeed),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = palette.textPrimary
                                )
                            }
                        }
                        IconButton(onClick = onOpenQueue) {
                            Icon(
                                imageVector = Icons.Rounded.QueueMusic,
                                contentDescription = "Open Up Next queue",
                                tint = if (soloState.queue.isNotEmpty()) palette.textPrimary else palette.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        if (isInActiveVoice && activeTrack != null) {
                            IconButton(onClick = onShareActiveToRoomDj) {
                                Icon(
                                    imageVector = Icons.Rounded.Cast,
                                    contentDescription = "Share to Room DJ",
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IsolatedVaultHeroSeekRow(
    soloState: SoloPlaybackState,
    palette: RoomDjPalette,
    deckTokens: NothingPaletteTokens
) {
    val progress by SoloMusicPlayer.progress.collectAsStateWithLifecycle()
    val durationMs = progress.durationMs.takeIf { it > 0L } ?: soloState.durationMs
    val positionMs = progress.positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = SoloMusicPlayer.formatMillis(positionMs),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontSize = 10.sp,
                fontFeatureSettings = "tnum"
            ),
            color = palette.textSecondary
        )
        NothingSeekSlider(
            progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
            onSeek = { frac -> if (durationMs > 0L) SoloMusicPlayer.seekTo((frac * durationMs).toLong()) },
            enabled = soloState.isSeekable,
            tokens = deckTokens,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
        )
        Text(
            text = if (durationMs > 0L) SoloMusicPlayer.formatMillis(durationMs) else "--:--",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontSize = 10.sp,
                fontFeatureSettings = "tnum"
            ),
            color = palette.textSecondary
        )
    }
}

@Composable
private fun StorageMetricRow(
    label: String,
    value: String,
    palette: RoomDjPalette
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = palette.textPrimary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VaultQueueSheet(
    soloState: SoloPlaybackState,
    palette: RoomDjPalette,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.sheetBg,
        contentColor = palette.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.textSecondary.copy(alpha = 0.4f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Up Next (${soloState.queue.size})",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.textPrimary
                )
                if (soloState.queue.size > 1) {
                    TextButton(onClick = { SoloMusicPlayer.clearQueue() }) {
                        Text("Clear", color = palette.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (soloState.queue.isEmpty()) {
                Text(
                    text = "Queue is empty. Tap any track to populate Up Next.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(
                        items = soloState.queue,
                        key = { idx, t -> "${t.id}_$idx" },
                        contentType = { _, _ -> "queue_track_row" }
                    ) { idx, track ->
                        val isCurrent = idx == soloState.queueIndex || track.id == soloState.activeTrack?.id
                        Surface(
                            onClick = { SoloMusicPlayer.jumpToQueueIndex(idx) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) palette.cardActiveBg else palette.cardBg,
                            border = BorderStroke(1.dp, if (isCurrent) palette.accent else palette.borderSubtle),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (isCurrent) palette.accent else palette.textSecondary,
                                    modifier = Modifier.width(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cleanTrackDisplayName(track.title).ifBlank { track.title },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isCurrent) palette.accent else palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { SoloMusicPlayer.removeFromQueue(track.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove from queue",
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Deterministic procedural Canvas cover art keyed by track/recording ID — zero generic flat icons!
 * Alternates cleanly across Vinyl Groove Disc (0), Cassette Dual-Reel Deck (1), and Dot-Matrix VU Cover (2).
 */
@Composable
internal fun ProceduralAudioArtwork(
    seedKey: String,
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    forceMotif: Int? = null
) {
    val hash = remember(seedKey) { abs(seedKey.hashCode()) }
    val motif = forceMotif ?: (hash % 3)
    val baseA = remember(hash, isDark) {
        val palettes = if (isDark) {
            listOf(
                Color(0xFF1A1F26),
                Color(0xFF20191C),
                Color(0xFF16201D),
                Color(0xFF1D1A24),
                Color(0xFF221D15)
            )
        } else {
            listOf(
                Color(0xFFE7E8EA),
                Color(0xFFECE6E7),
                Color(0xFFE4ECE9),
                Color(0xFFE9E6F0),
                Color(0xFFEEE9E1)
            )
        }
        palettes[hash % palettes.size]
    }
    val ink = if (isDark) Color.White else Color(0xFF0B0B0D)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(baseA, accentColor.copy(alpha = if (isDark) 0.28f else 0.20f))
                )
            )
            .border(0.8.dp, ink.copy(alpha = if (isDark) 0.14f else 0.12f), RoundedCornerShape(12.dp))
            .drawWithCache {
                val w = size.width
                val h = size.height
                val minD = size.minDimension
                val center = Offset(w / 2f, h / 2f)
                onDrawBehind {
                    when (motif) {
                        0 -> {
                            // Vinyl groove disc + spindle label + corner screw
                            val rOuter = minD * 0.42f
                            drawCircle(color = ink.copy(alpha = 0.10f), radius = rOuter, center = center)
                            drawCircle(
                                color = ink.copy(alpha = 0.24f),
                                radius = rOuter * 0.78f,
                                center = center,
                                style = Stroke(width = 1.dp.toPx())
                            )
                            drawCircle(
                                color = ink.copy(alpha = 0.18f),
                                radius = rOuter * 0.56f,
                                center = center,
                                style = Stroke(width = 0.9.dp.toPx())
                            )
                            drawCircle(color = accentColor, radius = rOuter * 0.32f, center = center)
                            drawCircle(color = baseA, radius = rOuter * 0.10f, center = center)
                        }
                        1 -> {
                            // Cassette dual-reel hardware deck
                            val bodyInsetX = w * 0.12f
                            val bodyInsetY = h * 0.20f
                            val bw = w - bodyInsetX * 2f
                            val bh = h - bodyInsetY * 2f
                            drawRoundRect(
                                color = ink.copy(alpha = 0.14f),
                                topLeft = Offset(bodyInsetX, bodyInsetY),
                                size = Size(bw, bh),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                            val reelY = bodyInsetY + bh * 0.48f
                            val leftX = bodyInsetX + bw * 0.30f
                            val rightX = bodyInsetX + bw * 0.70f
                            val reelR = bh * 0.20f
                            drawLine(
                                color = accentColor.copy(alpha = 0.75f),
                                start = Offset(leftX, reelY),
                                end = Offset(rightX, reelY),
                                strokeWidth = 1.5.dp.toPx()
                            )
                            drawCircle(color = ink.copy(alpha = 0.85f), radius = reelR, center = Offset(leftX, reelY))
                            drawCircle(color = ink.copy(alpha = 0.85f), radius = reelR, center = Offset(rightX, reelY))
                            drawCircle(color = baseA, radius = reelR * 0.42f, center = Offset(leftX, reelY))
                            drawCircle(color = baseA, radius = reelR * 0.42f, center = Offset(rightX, reelY))
                            drawCircle(color = accentColor, radius = 1.8.dp.toPx(), center = Offset(bodyInsetX + bw * 0.5f, bodyInsetY + bh * 0.82f))
                        }
                        else -> {
                            // 7x7 Dot-Matrix VU pattern keyed deterministically from hash bits
                            val cols = 5
                            val rows = 5
                            val pad = minD * 0.14f
                            val stepX = (w - pad * 2f) / cols
                            val stepY = (h - pad * 2f) / rows
                            val r = (minOf(stepX, stepY) * 0.28f).coerceAtLeast(1.dp.toPx())
                            for (c in 0 until cols) {
                                val level = ((hash ushr (c * 3)) % rows) + 1
                                for (row in 0 until rows) {
                                    val fromBottom = rows - 1 - row
                                    val lit = fromBottom < level
                                    val isPeak = lit && fromBottom == level - 1 && level >= 4
                                    drawCircle(
                                        color = when {
                                            isPeak -> accentColor
                                            lit -> ink.copy(alpha = 0.82f)
                                            else -> ink.copy(alpha = 0.14f)
                                        },
                                        radius = r,
                                        center = Offset(pad + c * stepX + stepX / 2f, pad + row * stepY + stepY / 2f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
    )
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
                    contentDescription = "Upload audio for your squad",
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
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 10.5.sp,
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
            Box(
                modifier = Modifier.size(46.dp),
                contentAlignment = Alignment.Center
            ) {
                ProceduralAudioArtwork(
                    seedKey = "${track.id}_$displayTitle",
                    accentColor = palette.accent,
                    isDark = palette.isDark,
                    modifier = Modifier.fillMaxSize()
                )
                if (isBuffering) {
                    NothingMatrixLoader(sizeDp = 20.dp, tokens = rowTokens)
                } else if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            barColor = Color.White,
                            barCount = 4,
                            barWidth = 2.8.dp,
                            maxHeight = 16.dp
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
                                    fontFamily = GeistMonoFontFamily,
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
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.textSecondary.copy(alpha = 0.85f)
                    )
                }
            }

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
                        tint = if (palette.isDark) Color(0xFFFF453A) else Color(0xFFD71921),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
