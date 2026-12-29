package com.example.ui.components

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import com.example.audio.MediaStoreAudioExporter
import com.example.audio.RecordingSyncState
import com.example.audio.VaultRecordingFilter
import com.example.audio.VaultRecordingItem
import com.example.audio.VaultRecordingPlayer
import com.example.audio.VaultRecordingRepository
import com.example.audio.VaultRecordingSort
import com.example.audio.formatPlaybackSpeed
import com.example.audio.formatRecordingDuration
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.morganLucentPanel
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Hardware-deck "Game Recordings" column/tab inside the Music Vault.
 *
 * - Runs integrity check on open (downgrades missing files with remote backup to `CLOUD_ONLY`).
 * - Debounced search + Sort (`Newest`, `Longest`, `By Game`) & Filter (`All`, `On Device`,
 *   `Saved by Me`, `Favorites ★`) chips.
 * - Crisp sync badges (`● ON DEVICE`, `● SYNCED`, `↑ UPLOADING X%`, `☁ CLOUD ONLY`, `! RETRY`),
 *   one-tap `Save to Device` MediaStore export, `Retry Upload`, `Re-download`, inline expanding
 *   seek deck, and `⋮` overflow menu (`Send in Chat`, `Play in Room DJ`, `Save Copy to Device`,
 *   `View Match Analysis`, `Rename`, `Delete`).
 */
@Composable
fun GameRecordingsColumn(
    palette: RoomDjPalette,
    onSendInChat: ((VaultRecordingItem) -> Unit)? = null,
    onViewMatch: ((String) -> Unit)? = null,
    onPlayInRoomDj: ((VaultRecordingItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUid = remember { FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty() }
    val currentUsername = remember {
        com.example.data.AppPreloader.cachedCurrentUserProfile.value?.username
            ?.trim()?.removePrefix("@").orEmpty()
    }
    val tokens = nothingTokensFor(palette.isDark, MorganTheme.appearanceStudio.accentMode)
    val dangerTint = if (palette.isDark) Color(0xFFFF453A) else Color(0xFFD71921)

    var isIntegrityLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retryNonce by remember { mutableStateOf(0) }

    LaunchedEffect(context, retryNonce) {
        isIntegrityLoading = true
        loadError = null
        runCatching {
            VaultRecordingRepository.init(context)
            VaultRecordingRepository.verifyIntegrity(context)
        }.onFailure { err ->
            loadError = err.message ?: "Could not load local Vault recordings."
        }
        isIntegrityLoading = false
    }

    val recordingsFlow = remember { VaultRecordingRepository.observeRecordings() }
    val allRecordings by recordingsFlow.collectAsStateWithLifecycle(
        initialValue = VaultRecordingRepository.getLastCached()
    )
    val playback by VaultRecordingPlayer.state.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        delay(220L)
        debouncedQuery = searchQuery
    }

    var sortMode by remember { mutableStateOf(VaultRecordingSort.NEWEST) }
    var filterMode by remember { mutableStateOf(VaultRecordingFilter.ALL) }
    val downloadProgress = remember { mutableStateMapOf<String, Int>() }
    val exportingIds = remember { mutableStateMapOf<String, Boolean>() }

    var renameTarget by remember { mutableStateOf<VaultRecordingItem?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<VaultRecordingItem?>(null) }
    var sendTarget by remember { mutableStateOf<VaultRecordingItem?>(null) }
    val cachedChats by com.example.data.AppPreloader.cachedChats.collectAsStateWithLifecycle()

    val filtered = remember(allRecordings, debouncedQuery, sortMode, filterMode, currentUid, currentUsername) {
        val q = debouncedQuery.trim().lowercase()
        val byFilter = allRecordings.filter { rec ->
            when (filterMode) {
                VaultRecordingFilter.ALL -> true
                VaultRecordingFilter.ON_DEVICE -> rec.hasLocalCopy && rec.syncStateEnum != RecordingSyncState.CLOUD_ONLY
                VaultRecordingFilter.SAVED_BY_ME ->
                    (currentUid.isNotBlank() && rec.recordedByUid == currentUid) ||
                        rec.recordedByUid == "local" ||
                        (currentUsername.isNotBlank() && rec.recordedByUsername.equals(currentUsername, ignoreCase = true))
                VaultRecordingFilter.FAVORITES -> rec.isFavorite
            }
        }
        val bySearch = if (q.isBlank()) byFilter else byFilter.filter { rec ->
            rec.title.lowercase().contains(q) ||
                rec.gameType.lowercase().contains(q) ||
                rec.recordedByUsername.lowercase().contains(q) ||
                rec.participantNames.any { it.lowercase().contains(q) } ||
                rec.roomCode.lowercase().contains(q)
        }
        when (sortMode) {
            VaultRecordingSort.NEWEST -> bySearch.sortedWith(
                compareByDescending<VaultRecordingItem> { it.createdAtMs }.thenBy { it.id }
            )
            VaultRecordingSort.LONGEST -> bySearch.sortedWith(
                compareByDescending<VaultRecordingItem> { it.durationMs }.thenByDescending { it.createdAtMs }
            )
            VaultRecordingSort.BY_GAME -> bySearch.sortedWith(
                compareBy<VaultRecordingItem> { it.gameType.uppercase() }.thenByDescending { it.createdAtMs }
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 1. Debounced Hardware Search Bar (48.dp min target)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.surfaceInput,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .heightIn(min = 48.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search recordings, game, @player...",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_recordings_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }
        }

        // 2. Sort & Filter Chips Row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = VaultRecordingSort.entries,
                key = { "sort_${it.name}" },
                contentType = { "recording_sort_chip" }
            ) { option ->
                val selected = sortMode == option
                VaultFilterChip(
                    label = option.label,
                    selected = selected,
                    palette = palette,
                    isAccent = true,
                    onClick = {
                        FeedbackManager.playUiTap()
                        sortMode = option
                    }
                )
            }
            items(
                items = VaultRecordingFilter.entries.filter { it != VaultRecordingFilter.ALL },
                key = { "filter_${it.name}" },
                contentType = { "recording_filter_chip" }
            ) { option ->
                val selected = filterMode == option
                val label = if (option == VaultRecordingFilter.FAVORITES) "Favorites ★" else option.label
                VaultFilterChip(
                    label = label,
                    selected = selected,
                    palette = palette,
                    isAccent = false,
                    onClick = {
                        FeedbackManager.playUiTap()
                        filterMode = if (selected) VaultRecordingFilter.ALL else option
                    }
                )
            }
        }

        // 3. Loading / Error / Empty / Recordings List
        when {
            isIntegrityLoading && allRecordings.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NothingMatrixLoader(sizeDp = 34.dp, tokens = tokens)
                        Text(
                            text = "SCANNING LOCAL VAULT…",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = palette.textSecondary
                        )
                    }
                }
            }
            loadError != null && allRecordings.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = dangerTint,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = loadError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Surface(
                            onClick = { retryNonce++ },
                            shape = CircleShape,
                            color = palette.accent,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = palette.onAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Retry",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = palette.onAccent
                                )
                            }
                        }
                    }
                }
            }
            filtered.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DotMatrixRecordingIllustration(
                            palette = palette,
                            modifier = Modifier.size(104.dp)
                        )
                        Text(
                            text = if (debouncedQuery.isNotBlank() || filterMode != VaultRecordingFilter.ALL) {
                                "No matching recordings"
                            } else {
                                "Record your first match moment"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (debouncedQuery.isNotBlank() || filterMode != VaultRecordingFilter.ALL) {
                                "Try clearing search or filter chips."
                            } else {
                                "Capture mic or voice channel clips from any game room — saved durably on device."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = filtered,
                        key = { it.id },
                        contentType = { "game_recording_card" }
                    ) { rec ->
                        val isActive = playback.activeRecordingId == rec.id
                        val isPlaying = isActive && playback.isPlaying
                        val canManage = VaultRecordingRepository.canManage(rec, currentUid)
                        val dlPct = downloadProgress[rec.id]
                        val isExporting = exportingIds[rec.id] == true

                        GameRecordingCard(
                            item = rec,
                            isActive = isActive,
                            isPlaying = isPlaying,
                            isBuffering = isActive && playback.isBuffering,
                            playbackError = if (isActive) playback.error else null,
                            positionMs = if (isActive) playback.positionMs else 0L,
                            durationMs = if (isActive && playback.durationMs > 0L) playback.durationMs else rec.durationMs,
                            speed = playback.speed,
                            canManage = canManage,
                            isExporting = isExporting,
                            downloadPercent = dlPct,
                            palette = palette,
                            tokens = tokens,
                            onTogglePlay = {
                                VaultRecordingPlayer.togglePlay(context, rec, filtered)
                            },
                            onSeek = { ms -> VaultRecordingPlayer.seekTo(rec.id, ms) },
                            onCycleSpeed = { VaultRecordingPlayer.cycleSpeed() },
                            onPrev = { VaultRecordingPlayer.playPrevious(context) },
                            onNext = { VaultRecordingPlayer.playNext(context) },
                            onToggleFavorite = {
                                FeedbackManager.playUiTap()
                                scope.launch {
                                    VaultRecordingRepository.toggleFavorite(context, rec.id)
                                }
                            },
                            onSaveToDevice = {
                                if (isExporting) return@GameRecordingCard
                                exportingIds[rec.id] = true
                                scope.launch {
                                    val res = VaultRecordingRepository.exportRecordingToDevice(context, rec)
                                    exportingIds.remove(rec.id)
                                    res.onSuccess {
                                        Toast.makeText(
                                            context,
                                            "Saved copy to ${MediaStoreAudioExporter.exportDirectoryLabel()}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Device export failed",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            onRetryUpload = {
                                FeedbackManager.playUiTap()
                                scope.launch {
                                    val res = VaultRecordingRepository.uploadRecordingToCloud(context, rec)
                                    res.onSuccess {
                                        Toast.makeText(context, "Synced \"${rec.title}\"", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Upload failed — still playable locally.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            onDownload = {
                                if (dlPct != null) return@GameRecordingCard
                                downloadProgress[rec.id] = 1
                                scope.launch {
                                    val res = VaultRecordingRepository.downloadCloudRecording(
                                        context = context,
                                        item = rec,
                                        onProgress = { pct -> downloadProgress[rec.id] = pct }
                                    )
                                    downloadProgress.remove(rec.id)
                                    res.onSuccess {
                                        Toast.makeText(context, "Downloaded to local Vault", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Download failed",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            onSendInChat = if (rec.isShareableToCloud) {
                                {
                                    if (onSendInChat != null) onSendInChat(rec)
                                    else sendTarget = rec
                                }
                            } else null,
                            onPlayInRoomDj = onPlayInRoomDj?.let { cb -> { cb(rec) } },
                            onViewMatch = if (rec.matchId.isNotBlank() && onViewMatch != null) {
                                { onViewMatch(rec.matchId) }
                            } else null,
                            onRename = {
                                renameTarget = rec
                                renameDraft = rec.title
                            },
                            onDelete = { deleteTarget = rec }
                        )
                    }
                }
            }
        }
    }

    // Rename dialog
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = palette.sheetBg,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    "Rename Recording",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it.take(120) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.borderSubtle,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameDraft.isNotBlank(),
                    onClick = {
                        val title = renameDraft.trim()
                        renameTarget = null
                        scope.launch {
                            VaultRecordingRepository.renameRecording(target.id, title)
                                .onSuccess { Toast.makeText(context, "Recording renamed", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "Rename failed", Toast.LENGTH_SHORT).show() }
                        }
                    }
                ) {
                    Text(
                        text = "Save",
                        color = if (renameDraft.isNotBlank()) palette.accent else palette.textSecondary.copy(alpha = 0.5f),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    // Delete confirmation ("Delete from Music Vault only" vs "Also delete saved device copy")
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = palette.sheetBg,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    "Delete Recording?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (target.hasMediaStoreCopy) {
                            "\"${target.title}\" also has a copy saved in ${MediaStoreAudioExporter.exportDirectoryLabel()}."
                        } else if (target.hasLocalCopy) {
                            "Delete \"${target.title}\" from this device's Music Vault?"
                        } else {
                            "Remove \"${target.title}\" permanently from the Music Vault?"
                        }
                    )
                    if (target.hasMediaStoreCopy) {
                        Button(
                            onClick = {
                                deleteTarget = null
                                scope.launch {
                                    VaultRecordingRepository.deleteRecording(target, deleteDeviceCopy = false)
                                        .onSuccess { Toast.makeText(context, "Removed from Vault (device copy kept)", Toast.LENGTH_SHORT).show() }
                                        .onFailure { Toast.makeText(context, it.message ?: "Delete failed", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.surfaceInput,
                                contentColor = palette.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Delete from Music Vault only", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                deleteTarget = null
                                scope.launch {
                                    VaultRecordingRepository.deleteRecording(target, deleteDeviceCopy = true)
                                        .onSuccess { Toast.makeText(context, "Deleted from Vault & device", Toast.LENGTH_SHORT).show() }
                                        .onFailure { Toast.makeText(context, it.message ?: "Delete failed", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            border = BorderStroke(1.dp, dangerTint.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = dangerTint),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Also delete saved device copy", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                if (!target.hasMediaStoreCopy) {
                    TextButton(
                        onClick = {
                            deleteTarget = null
                            scope.launch {
                                VaultRecordingRepository.deleteRecording(target, deleteDeviceCopy = false)
                                    .onSuccess { Toast.makeText(context, "Recording deleted", Toast.LENGTH_SHORT).show() }
                                    .onFailure { Toast.makeText(context, it.message ?: "Delete failed", Toast.LENGTH_SHORT).show() }
                            }
                        }
                    ) { Text("Delete", color = dangerTint, fontWeight = FontWeight.Bold) }
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    // Send in Chat dialog
    sendTarget?.let { target ->
        val rooms = cachedChats.take(25)
        AlertDialog(
            onDismissRequest = { sendTarget = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = palette.sheetBg,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    "Send in Chat",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                if (rooms.isEmpty()) {
                    Text("No recent chats found.")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = rooms,
                            key = { it.id },
                            contentType = { "send_room_row" }
                        ) { room ->
                            val title = room.displayTitle(currentUid)
                            Surface(
                                onClick = {
                                    sendTarget = null
                                    val profile = com.example.data.AppPreloader.cachedCurrentUserProfile.value
                                    val senderName = profile?.displayName?.ifBlank { profile.username }.orEmpty().ifBlank { "Member" }
                                    val others = room.participantIds.filter { it != currentUid }
                                    scope.launch {
                                        com.example.data.ChatRepository(context).sendVaultRecordingMessage(
                                            chatId = room.id,
                                            senderId = currentUid,
                                            senderName = senderName,
                                            recording = target,
                                            otherParticipantIds = others
                                        ).onSuccess {
                                            Toast.makeText(context, "Sent to $title", Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Could not send", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.cardBg,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sendTarget = null }) {
                    Text("Close", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun VaultFilterChip(
    label: String,
    selected: Boolean,
    palette: RoomDjPalette,
    isAccent: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        selected && isAccent -> palette.accent.copy(alpha = 0.18f)
        selected -> palette.textPrimary.copy(alpha = 0.14f)
        else -> palette.surfaceInput
    }
    val borderColor = when {
        selected && isAccent -> palette.accent.copy(alpha = 0.72f)
        selected -> palette.textPrimary.copy(alpha = 0.42f)
        else -> palette.borderSubtle
    }
    val fg = when {
        selected && isAccent -> palette.accent
        selected -> palette.textPrimary
        else -> palette.textSecondary
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.heightIn(min = 38.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DotMatrixRecordingIllustration(
    palette: RoomDjPalette,
    modifier: Modifier = Modifier
) {
    val ink = palette.textPrimary
    val muted = palette.textSecondary.copy(alpha = 0.25f)
    val accent = palette.accent
    Box(
        modifier = modifier
            .morganLucentPanel(
                shape = RoundedCornerShape(22.dp),
                isDark = palette.isDark,
                borderColor = palette.borderSubtle,
                accentTint = accent
            )
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .drawWithCache {
                    val cols = 9
                    val rows = 7
                    val stepX = size.width / cols
                    val stepY = size.height / rows
                    val dotR = minOf(stepX, stepY) * 0.27f
                    onDrawBehind {
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                val cx = c * stepX + stepX / 2f
                                val cy = r * stepY + stepY / 2f
                                val isBorder = (r == 0 || r == rows - 1 || c == 0 || c == cols - 1) &&
                                    !((r == 0 || r == rows - 1) && (c == 0 || c == cols - 1))
                                val isReel = (r in 2..3) && (c == 2 || c == 6)
                                val isWave = (r == 5 && c in 2..6)
                                val isCenterRec = r == 3 && c == 4
                                val dotColor = when {
                                    isCenterRec -> accent
                                    isReel -> ink
                                    isWave -> ink.copy(alpha = 0.65f)
                                    isBorder -> ink.copy(alpha = 0.35f)
                                    else -> muted
                                }
                                drawCircle(
                                    color = dotColor,
                                    radius = if (isCenterRec) dotR * 1.25f else dotR,
                                    center = Offset(cx, cy)
                                )
                            }
                        }
                    }
                }
        )
    }
}

@Composable
private fun GameRecordingCard(
    item: VaultRecordingItem,
    isActive: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playbackError: String?,
    positionMs: Long,
    durationMs: Long,
    speed: Float,
    canManage: Boolean,
    isExporting: Boolean,
    downloadPercent: Int?,
    palette: RoomDjPalette,
    tokens: NothingPaletteTokens,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSaveToDevice: () -> Unit,
    onRetryUpload: () -> Unit,
    onDownload: () -> Unit,
    onSendInChat: (() -> Unit)?,
    onPlayInRoomDj: (() -> Unit)?,
    onViewMatch: (() -> Unit)?,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val cardTokens = remember(palette) { palette.toNothingTokens() }
    val modeTint = cardTokens.frostedBlueTint
    val qualityTint = if (palette.isDark) cardTokens.sageGreenTint else cardTokens.inkSecondary
    val dangerTint = if (palette.isDark) Color(0xFFFF453A) else Color(0xFFD71921)
    val syncState = item.syncStateEnum
    var menuExpanded by remember { mutableStateOf(false) }

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isActive) {
                    Modifier.morganLucentPanel(
                        shape = shape,
                        isDark = palette.isDark,
                        borderColor = palette.accent.copy(alpha = 0.72f),
                        accentTint = palette.accent
                    )
                } else {
                    Modifier
                        .clip(shape)
                        .background(palette.cardBg)
                        .border(BorderStroke(1.dp, palette.borderSubtle), shape)
                }
            )
            .testTag("vault_recording_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Procedural Art + Play/Pause + Title/Meta + Overflow ⋮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onTogglePlay()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ProceduralAudioArtwork(
                            seedKey = "${item.id}_${item.title}",
                            accentColor = palette.accent,
                            isDark = palette.isDark,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = if (isPlaying || isBuffering) 0.36f else 0.24f)),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isBuffering -> NothingMatrixLoader(
                                    sizeDp = 20.dp,
                                    tokens = cardTokens.copy(
                                        nothingRed = Color.White,
                                        dotMatrixActive = Color.White,
                                        dotMatrixInactive = Color.White.copy(alpha = 0.28f)
                                    )
                                )
                                isPlaying -> Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = "Pause recording",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play recording",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isActive) palette.accent else palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.isFavorite) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Favorite",
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = "@${item.recordedByUsername} • ${item.formattedDuration} • ${item.formattedSize}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Recording options",
                            tint = palette.textSecondary
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = palette.sheetBg
                    ) {
                        if (onSendInChat != null) {
                            DropdownMenuItem(
                                text = { Text("Send in Chat", color = palette.textPrimary) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Send, null, tint = palette.accent) },
                                onClick = {
                                    menuExpanded = false
                                    onSendInChat()
                                }
                            )
                        }
                        if (onPlayInRoomDj != null) {
                            DropdownMenuItem(
                                text = { Text("Play in Room DJ", color = palette.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Cast, null, tint = palette.accent) },
                                onClick = {
                                    menuExpanded = false
                                    onPlayInRoomDj()
                                }
                            )
                        }
                        if (item.hasLocalCopy && syncState != RecordingSyncState.CLOUD_ONLY) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (item.hasMediaStoreCopy) "Save Another Copy to Device" else "Save Copy to Device",
                                        color = palette.textPrimary
                                    )
                                },
                                leadingIcon = { Icon(Icons.Rounded.SaveAlt, null, tint = palette.textPrimary) },
                                onClick = {
                                    menuExpanded = false
                                    onSaveToDevice()
                                }
                            )
                        }
                        if (item.hasRemoteCopy && (!item.hasLocalCopy || syncState == RecordingSyncState.CLOUD_ONLY)) {
                            DropdownMenuItem(
                                text = { Text("Download to Device", color = palette.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Download, null, tint = palette.accent) },
                                onClick = {
                                    menuExpanded = false
                                    onDownload()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (item.isFavorite) "Remove Favorite" else "Add to Favorites", color = palette.textPrimary) },
                            leadingIcon = {
                                Icon(
                                    if (item.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    null,
                                    tint = palette.accent
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleFavorite()
                            }
                        )
                        if (onViewMatch != null) {
                            DropdownMenuItem(
                                text = { Text("View Match Analysis", color = palette.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.History, null, tint = palette.textPrimary) },
                                onClick = {
                                    menuExpanded = false
                                    onViewMatch()
                                }
                            )
                        }
                        if (canManage) {
                            DropdownMenuItem(
                                text = { Text("Rename", color = palette.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = palette.textPrimary) },
                                onClick = {
                                    menuExpanded = false
                                    onRename()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", color = dangerTint) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = dangerTint) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }

            // Badges row (Game • Mode • Quality • Sync badge)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "sync") {
                    SyncStatusBadge(
                        syncState = syncState,
                        uploadProgress = item.uploadProgress,
                        downloadPercent = downloadPercent,
                        accent = palette.accent,
                        successTint = if (palette.isDark) Color(0xFF34D399) else Color(0xFF047857),
                        warningTint = dangerTint,
                        neutralTint = palette.textSecondary
                    )
                }
                item(key = "game") { RecordingMiniBadge(item.gameType.uppercase(), palette.accent) }
                item(key = "mode") { RecordingMiniBadge(item.captureModeEnum.badge, modeTint) }
                item(key = "quality") { RecordingMiniBadge(item.qualityBadge, qualityTint) }
            }

            // Missing-local / Error / Upload-failed diagnostic notice
            val shownNotice = playbackError?.takeIf { it.isNotBlank() }
                ?: item.errorMessage.takeIf { it.isNotBlank() }
            if (shownNotice != null) {
                Text(
                    text = shownNotice,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = dangerTint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Inline Expanding Seek Bar + Speed + Prev/Next when active
            AnimatedVisibility(
                visible = isActive && durationMs > 0L,
                enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatRecordingDuration(positionMs),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.textSecondary
                        )
                        NothingSeekSlider(
                            progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            onSeek = { frac -> onSeek((frac * durationMs).toLong()) },
                            tokens = cardTokens,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                        )
                        Text(
                            text = formatRecordingDuration(durationMs),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.textSecondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onPrev) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous recording", tint = palette.textPrimary)
                            }
                            IconButton(onClick = onNext) {
                                Icon(Icons.Rounded.SkipNext, "Next recording", tint = palette.textPrimary)
                            }
                        }
                        NothingEqualizerBars(
                            isPlaying = isPlaying,
                            columns = 7,
                            rows = 4,
                            tokens = cardTokens,
                            modifier = Modifier.width(56.dp).height(18.dp)
                        )
                        Surface(
                            onClick = onCycleSpeed,
                            shape = RoundedCornerShape(8.dp),
                            color = palette.surfaceInput,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.heightIn(min = 36.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = formatPlaybackSpeed(speed),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Bottom quick action chips: One-tap Save to Device / Download / Retry Upload
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.hasLocalCopy && syncState != RecordingSyncState.CLOUD_ONLY) {
                    Surface(
                        onClick = onSaveToDevice,
                        enabled = !isExporting,
                        shape = RoundedCornerShape(10.dp),
                        color = if (item.hasMediaStoreCopy) palette.surfaceInput else palette.accent.copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            if (item.hasMediaStoreCopy) palette.borderSubtle else palette.accent.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("vault_save_device_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isExporting) {
                                NothingMatrixLoader(sizeDp = 14.dp, tokens = cardTokens)
                            } else {
                                Icon(
                                    imageVector = if (item.hasMediaStoreCopy) Icons.Rounded.CheckCircle else Icons.Rounded.SaveAlt,
                                    contentDescription = "Save to device",
                                    tint = if (item.hasMediaStoreCopy) palette.textSecondary else palette.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = if (item.hasMediaStoreCopy) "Saved ✓" else "Save to Device",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (item.hasMediaStoreCopy) palette.textSecondary else palette.accent,
                                maxLines = 1
                            )
                        }
                    }
                } else if (item.hasRemoteCopy) {
                    Surface(
                        onClick = onDownload,
                        enabled = downloadPercent == null,
                        shape = RoundedCornerShape(10.dp),
                        color = palette.accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (downloadPercent != null) {
                                NothingMatrixLoader(sizeDp = 14.dp, tokens = cardTokens)
                                Text(
                                    text = "$downloadPercent%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = palette.accent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Re-download recording",
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (item.errorMessage.contains("missing", ignoreCase = true)) "Re-download" else "Download",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.accent
                                )
                            }
                        }
                    }
                }

                if (syncState == RecordingSyncState.UPLOAD_FAILED) {
                    Surface(
                        onClick = onRetryUpload,
                        shape = RoundedCornerShape(10.dp),
                        color = dangerTint.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, dangerTint.copy(alpha = 0.6f)),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Retry upload",
                                tint = dangerTint,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Retry Upload",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = dangerTint,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (onSendInChat != null) {
                    IconButton(onClick = onSendInChat) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send in Chat",
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncStatusBadge(
    syncState: RecordingSyncState,
    uploadProgress: Int,
    downloadPercent: Int?,
    accent: Color,
    successTint: Color,
    warningTint: Color,
    neutralTint: Color
) {
    val (label, tint) = when {
        downloadPercent != null -> "↓ DL $downloadPercent%" to accent
        syncState == RecordingSyncState.LOCAL_ONLY -> "● ON DEVICE" to successTint
        syncState == RecordingSyncState.SYNCED -> "● SYNCED" to successTint
        syncState == RecordingSyncState.UPLOADING -> "↑ UPLOADING $uploadProgress%" to accent
        syncState == RecordingSyncState.UPLOAD_FAILED -> "! RETRY" to warningTint
        syncState == RecordingSyncState.CLOUD_ONLY -> "☁ CLOUD ONLY" to neutralTint
        else -> "● ON DEVICE" to neutralTint
    }
    RecordingMiniBadge(label, tint)
}

@Composable
private fun RecordingMiniBadge(text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = tint.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                fontFeatureSettings = "tnum"
            ),
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
