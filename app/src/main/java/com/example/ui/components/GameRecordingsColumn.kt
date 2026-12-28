package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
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
import com.example.audio.VaultRecordingItem
import com.example.audio.VaultRecordingPlayer
import com.example.audio.VaultRecordingRepository
import com.example.audio.formatRecordingDuration
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import kotlinx.coroutines.launch

/**
 * Dedicated "Game Recordings" column/tab inside the Music Vault.
 * Shows locally saved HQ game/voice recordings (plus any legacy cloud entries) with inline
 * ExoPlayer seeking, speed toggle, recorder attribution, View Match, Rename, and Delete.
 */
@Composable
fun GameRecordingsColumn(
    palette: RoomDjPalette,
    onSendInChat: ((VaultRecordingItem) -> Unit)? = null,
    onViewMatch: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    remember(context) {
        VaultRecordingRepository.init(context)
        true
    }
    val currentUid = remember { FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty() }
    val dangerTint = if (palette.isDark) Color(0xFFEF4444) else Color(0xFFD71921)

    val recordingsFlow = remember { VaultRecordingRepository.observeRecordings() }
    val allRecordings by recordingsFlow.collectAsStateWithLifecycle(
        initialValue = VaultRecordingRepository.getLastCached()
    )
    val playback by VaultRecordingPlayer.state.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<VaultRecordingItem?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<VaultRecordingItem?>(null) }
    var sendTarget by remember { mutableStateOf<VaultRecordingItem?>(null) }
    val cachedChats by com.example.data.AppPreloader.cachedChats.collectAsStateWithLifecycle()

    val filtered = remember(allRecordings, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) allRecordings else allRecordings.filter { rec ->
            rec.title.lowercase().contains(q) ||
                rec.gameType.lowercase().contains(q) ||
                rec.recordedByUsername.lowercase().contains(q) ||
                rec.participantNames.any { it.lowercase().contains(q) }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Search bar (48.dp touch target)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.surfaceInput,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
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
                            text = "Search game recordings...",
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

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = palette.textSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "No recordings match \"$searchQuery\"."
                        } else {
                            "No game recordings yet.\nRecord any match from the ⋮ menu or Voice sheet — saved locally on this device."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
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
                        palette = palette,
                        onTogglePlay = { VaultRecordingPlayer.togglePlay(context, rec) },
                        onSeek = { ms -> VaultRecordingPlayer.seekTo(rec.id, ms) },
                        onCycleSpeed = { VaultRecordingPlayer.cycleSpeed() },
                        onSendInChat = if (!rec.isLocal && rec.audioUrl.startsWith("http", ignoreCase = true)) {
                            {
                                if (onSendInChat != null) onSendInChat(rec)
                                else sendTarget = rec
                            }
                        } else null,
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
                Text(
                    if (target.isLocal) {
                        "Delete \"${target.title}\" from this device's Music Vault?"
                    } else {
                        "Remove \"${target.title}\" permanently from the Music Vault?"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        scope.launch {
                            VaultRecordingRepository.deleteRecording(target)
                                .onSuccess { Toast.makeText(context, "Recording deleted", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "Delete failed", Toast.LENGTH_SHORT).show() }
                        }
                    }
                ) { Text("Delete", color = dangerTint, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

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
                                modifier = Modifier.fillMaxWidth()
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
    palette: RoomDjPalette,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onSendInChat: (() -> Unit)?,
    onViewMatch: (() -> Unit)?,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val cardTokens = remember(palette) { palette.toNothingTokens() }
    val modeTint = cardTokens.frostedBlueTint
    val qualityTint = if (palette.isDark) cardTokens.sageGreenTint else cardTokens.inkSecondary
    val dangerTint = if (palette.isDark) Color(0xFFEF4444) else Color(0xFFD71921)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.cardBg,
        border = BorderStroke(
            width = if (isActive) 1.2.dp else 1.dp,
            color = if (isActive) palette.accent else palette.borderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_recording_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onTogglePlay()
                    },
                    shape = CircleShape,
                    color = palette.accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isBuffering) {
                            NothingMatrixLoader(
                                sizeDp = 22.dp,
                                tokens = cardTokens
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                                tint = palette.accent
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "by @${item.recordedByUsername} • ${item.formattedDuration} • ${item.formattedSize}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.uploadStatus == "UPLOADING") {
                    Text(
                        text = "Processing…",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = palette.accent
                    )
                }
            }

            // Badges row
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RecordingMiniBadge(item.gameType.uppercase(), palette.accent)
                RecordingMiniBadge(item.captureModeEnum.badge, modeTint)
                RecordingMiniBadge(item.qualityBadge, qualityTint)
                if (item.isLocal) {
                    RecordingMiniBadge("LOCAL", palette.textSecondary)
                }
            }

            if (!playbackError.isNullOrBlank()) {
                Text(
                    text = playbackError,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = dangerTint
                )
            }

            // Inline Seek Slider & Speed toggle when active
            if (isActive && durationMs > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatRecordingDuration(positionMs),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.textSecondary
                    )
                    NothingSeekSlider(
                        progress = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                        onSeek = { frac -> onSeek((frac * durationMs).toLong()) },
                        tokens = cardTokens,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                    )
                    Surface(
                        onClick = onCycleSpeed,
                        shape = RoundedCornerShape(8.dp),
                        color = palette.surfaceInput
                    ) {
                        Text(
                            text = if (speed == 1f) "1×" else if (speed == 1.5f) "1.5×" else "2×",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.textPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Actions row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onSendInChat != null) {
                    Surface(
                        onClick = onSendInChat,
                        shape = RoundedCornerShape(10.dp),
                        color = palette.accent.copy(alpha = 0.14f),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send recording in chat",
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Send in Chat",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.accent
                            )
                        }
                    }
                } else if (item.isLocal) {
                    Text(
                        text = "Saved on device",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
                if (onViewMatch != null) {
                    Surface(
                        onClick = onViewMatch,
                        shape = RoundedCornerShape(10.dp),
                        color = palette.surfaceInput,
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = "View match analysis",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Match",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (canManage) {
                    IconButton(onClick = onRename) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Rename recording",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete recording",
                            tint = dangerTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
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
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                fontFeatureSettings = "tnum"
            ),
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
