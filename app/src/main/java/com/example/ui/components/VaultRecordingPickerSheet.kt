package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.RecordingSyncState
import com.example.audio.VaultRecordingItem
import com.example.audio.VaultRecordingPlayer
import com.example.audio.VaultRecordingRepository
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor

/**
 * Zero-reupload picker sheet letting users share cloud-synced Music Vault Game Recordings
 * inside normal DM or Group chats. Local-only recordings stay strictly on device and are
 * excluded so private `file://` paths are never sent into chat servers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultRecordingPickerSheet(
    onSelectRecording: (VaultRecordingItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    remember(context) {
        VaultRecordingRepository.init(context)
        true
    }
    val recFlow = remember { VaultRecordingRepository.observeRecordings() }
    val allRecordings by recFlow.collectAsStateWithLifecycle(initialValue = VaultRecordingRepository.getLastCached())
    val readyRecordings = remember(allRecordings) {
        allRecordings.filter { it.isShareableToCloud }
    }
    val hasLocalOnly = remember(allRecordings) {
        allRecordings.any { !it.isShareableToCloud }
    }
    val playback by VaultRecordingPlayer.state.collectAsStateWithLifecycle()

    ModalBottomSheet(
        onDismissRequest = {
            VaultRecordingPlayer.stop()
            onDismiss()
        },
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.textSecondary.copy(alpha = 0.4f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = colors.primary
                )
                Text(
                    text = "Share Game Recording (HQ)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Local-only recordings stay private on this device until backed up to cloud.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )

            if (readyRecordings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (hasLocalOnly) {
                            "No cloud-synced Game Recordings available yet.\nYour local recordings stay safely inside Music Vault."
                        } else {
                            "No ready Game Recordings in the Vault yet."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = readyRecordings,
                        key = { it.id },
                        contentType = { "picker_recording_row" }
                    ) { rec ->
                        val isActive = playback.activeRecordingId == rec.id
                        val isPlaying = isActive && playback.isPlaying
                        val isBuffering = isActive && playback.isBuffering
                        val errorText = if (isActive) playback.error else null
                        val syncLabel = when (rec.syncStateEnum) {
                            RecordingSyncState.SYNCED -> "● SYNCED"
                            else -> "☁ CLOUD"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.canvas,
                            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.8f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { VaultRecordingPlayer.togglePlay(context, rec, readyRecordings) }) {
                                        if (isBuffering) {
                                            NothingMatrixLoader(sizeDp = 18.dp, tokens = tokens)
                                        } else {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                                                tint = colors.primary
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = rec.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${rec.gameType} • ${rec.formattedDuration} • ${rec.formattedSize} • $syncLabel",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        onClick = {
                                            VaultRecordingPlayer.stop()
                                            onSelectRecording(rec)
                                            onDismiss()
                                        },
                                        shape = CircleShape,
                                        color = colors.primary,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("vault_picker_send_${rec.id}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                                contentDescription = "Send recording",
                                                tint = colors.onPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                if (!errorText.isNullOrBlank()) {
                                    Text(
                                        text = errorText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.danger,
                                        modifier = Modifier.padding(start = 12.dp, top = 2.dp)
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
