package com.example.audio

import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.components.NothingToggleSwitch
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Compact pulsing red `● REC HH:MM:SS` indicator pill rendered during active audio recording.
 */
@Composable
fun RecordingLivePill(
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by GameAudioRecorder.sessionState.collectAsStateWithLifecycle()
    if (!state.isRecording) return
    val colors = MorganTheme.colors

    var elapsedMs by remember { mutableLongStateOf(GameAudioRecorder.currentElapsedMs()) }
    LaunchedEffect(state.isRecording, state.isPaused, state.startedAtMs) {
        while (state.isRecording) {
            elapsedMs = GameAudioRecorder.currentElapsedMs()
            delay(500L)
        }
    }
    val dotAlpha = if (!state.isPaused) {
        val pulse = rememberInfiniteTransition(label = "rec_pulse")
        val animated by pulse.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
            label = "rec_dot_alpha"
        )
        animated
    } else {
        0.5f
    }
    val tokens = nothingTokensFor(colors.isDark)
    val crimson = tokens.nothingRed

    Surface(
        onClick = onStopClick,
        shape = CircleShape,
        color = colors.dangerContainer,
        border = BorderStroke(1.dp, crimson.copy(alpha = 0.72f)),
        modifier = modifier
            .heightIn(min = 36.dp)
            .testTag("active_recording_live_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(dotAlpha)
                    .background(crimson, CircleShape)
            )
            Text(
                text = if (state.isPaused) "PAUSED ${formatRecordingDuration(elapsedMs)}"
                else "REC ${formatRecordingDuration(elapsedMs)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = if (colors.isDark) tokens.nothingRedText else crimson,
                maxLines = 1
            )
            Icon(
                imageVector = Icons.Rounded.StopCircle,
                contentDescription = "Stop recording",
                tint = if (colors.isDark) tokens.nothingRedText else crimson,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Compact badge notifying room members when someone in the voice channel is recording.
 */
@Composable
fun RoomRecordingBanner(
    recorders: List<ActiveRoomRecorderInfo>,
    modifier: Modifier = Modifier
) {
    if (recorders.isEmpty()) return
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark)
    val crimson = tokens.nothingRed
    val crimsonText = if (colors.isDark) tokens.nothingRedText else crimson
    val label = if (recorders.size == 1) {
        "@${recorders.first().name.removePrefix("@")} is recording"
    } else {
        "${recorders.size} players recording"
    }
    Surface(
        shape = CircleShape,
        color = colors.dangerContainer,
        border = BorderStroke(1.dp, crimson.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = crimsonText,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = crimsonText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Post-stop Save Recording sheet allowing title editing, preview playback, match linking,
 * durable local saving in `filesDir/music_vault_recordings/`, and optional scoped-storage
 * export to device `Recordings/Morgan/` (API 31+) or `Music/MorganRecordings/` (API <= 30).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveRecordingSheet(
    pending: PendingSavedRecording,
    recorderUsername: String,
    recorderPhotoUrl: String,
    onSavedToVault: (String) -> Unit,
    onDiscard: () -> Unit
) {
    val context = LocalContext.current
    val colors = MorganTheme.colors
    val studioAccent = MorganTheme.appearanceStudio.accentMode
    val tokens = nothingTokensFor(colors.isDark, studioAccent)
    val scope = rememberCoroutineScope()
    val playback by VaultRecordingPlayer.state.collectAsStateWithLifecycle()
    val isPreviewActive = playback.activeRecordingId == "local_preview"
    val isPreviewPlaying = isPreviewActive && playback.isPlaying
    val previewError = if (isPreviewActive) playback.error else null
    val exportFolder = remember { MediaStoreAudioExporter.exportDirectoryLabel() }

    var title by remember(pending.localFilePath) { mutableStateOf(pending.suggestedTitle) }
    var linkToMatch by remember(pending.matchId) { mutableStateOf(pending.matchId.isNotBlank()) }
    var saveDeviceCopy by remember(pending.localFilePath) { mutableStateOf(true) }
    var actualSizeBytes by remember(pending.localFilePath) { mutableLongStateOf(pending.fileSizeBytes) }
    var isSaving by remember(pending.localFilePath) { mutableStateOf(false) }
    var saveError by remember(pending.localFilePath) { mutableStateOf<String?>(null) }
    var confirmDiscardVisible by remember(pending.localFilePath) { mutableStateOf(false) }

    // Refresh size once Agora CHANNEL_MIX finishes flushing its AAC trailer to disk.
    LaunchedEffect(pending.localFilePath) {
        if (actualSizeBytes <= 0L) {
            val resolved = withContext(Dispatchers.IO) {
                val f = File(pending.localFilePath)
                var size = if (f.exists()) f.length() else 0L
                val deadline = System.currentTimeMillis() + 600L
                while (size <= 0L && System.currentTimeMillis() < deadline) {
                    delay(100L)
                    size = if (f.exists()) f.length() else 0L
                }
                size
            }
            actualSizeBytes = resolved
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!isSaving) {
                confirmDiscardVisible = true
            }
        },
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.textSecondary.copy(alpha = 0.4f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Save Game Recording",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.textPrimary
                )
                Text(
                    text = "Primary copy stored in Music Vault on this device. Optional copy exported to $exportFolder.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(120)
                    saveError = null
                },
                label = { Text("Recording title") },
                singleLine = true,
                enabled = !isSaving,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.hairline,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedLabelColor = colors.primary,
                    unfocusedLabelColor = colors.textSecondary,
                    cursorColor = colors.primary,
                    disabledTextColor = colors.textSecondary,
                    disabledBorderColor = colors.hairline.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_recording_title_input")
            )

            // Preview + Metadata row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.canvas,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.8f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = !isSaving,
                        onClick = { VaultRecordingPlayer.playLocalPreview(context, pending.localFilePath) },
                        modifier = Modifier.testTag("save_recording_preview_button")
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPreviewPlaying) "Pause preview" else "Play preview",
                            tint = colors.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${pending.captureMode.badge} • ${pending.quality.badge}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatRecordingDuration(pending.durationMs)} • ${formatRecordingBytes(actualSizeBytes)} • ${pending.fileExtension.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val shownError = saveError ?: previewError
            if (!shownError.isNullOrBlank()) {
                Text(
                    text = shownError,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.danger
                )
            }

            // Scoped Storage device copy toggle (default ON)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Also save copy to device Music/Recordings",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Visible in phone Files & audio players ($exportFolder)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                NothingToggleSwitch(
                    checked = saveDeviceCopy,
                    enabled = !isSaving,
                    onCheckedChange = { saveDeviceCopy = it },
                    useRedAccent = colors.isNothing,
                    tokens = tokens,
                    modifier = Modifier.testTag("save_recording_device_copy_switch")
                )
            }

            if (pending.matchId.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Link to this match locally",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Remember this match ID inside the local Vault",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                    NothingToggleSwitch(
                        checked = linkToMatch,
                        enabled = !isSaving,
                        onCheckedChange = { linkToMatch = it },
                        useRedAccent = colors.isNothing,
                        tokens = tokens,
                        modifier = Modifier.testTag("save_recording_link_match_switch")
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = !isSaving,
                    onClick = {
                        VaultRecordingPlayer.stop()
                        GameAudioRecorder.dismissPendingSave(deleteFile = true)
                        onDiscard()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_recording_discard_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Discard", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        VaultRecordingPlayer.stop()
                        isSaving = true
                        saveError = null
                        scope.launch {
                            val result = VaultRecordingRepository.saveLocalRecording(
                                context = context,
                                pending = pending.copy(fileSizeBytes = actualSizeBytes),
                                editedTitle = title,
                                recorderUsername = recorderUsername,
                                recorderPhotoUrl = recorderPhotoUrl,
                                linkToMatch = linkToMatch,
                                exportToDevice = saveDeviceCopy
                            )
                            isSaving = false
                            result.onSuccess { saved ->
                                if (saveDeviceCopy && !saved.hasMediaStoreCopy) {
                                    Toast.makeText(
                                        context,
                                        "Saved in Vault (device copy export skipped — retry from card).",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else if (saveDeviceCopy) {
                                    Toast.makeText(
                                        context,
                                        "Saved to Vault & $exportFolder",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                GameAudioRecorder.dismissPendingSave(deleteFile = false)
                                onSavedToVault(saved.id)
                            }.onFailure { err ->
                                saveError = err.message ?: "Could not save recording locally."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.primary.copy(alpha = 0.5f),
                        disabledContentColor = colors.onPrimary.copy(alpha = 0.8f)
                    ),
                    modifier = Modifier
                        .weight(1.45f)
                        .heightIn(min = 48.dp)
                        .testTag("save_recording_vault_button")
                ) {
                    if (isSaving) {
                        NothingMatrixLoader(
                            sizeDp = 18.dp,
                            tokens = tokens.copy(
                                nothingRed = colors.onPrimary,
                                dotMatrixActive = colors.onPrimary,
                                dotMatrixInactive = colors.onPrimary.copy(alpha = 0.25f)
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Saving…", fontWeight = FontWeight.Bold, maxLines = 1)
                    } else {
                        Text(
                            text = "Save to Music Vault",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (confirmDiscardVisible) {
        AlertDialog(
            onDismissRequest = { confirmDiscardVisible = false },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Discard recording?", fontWeight = FontWeight.Bold) },
            text = { Text("This unsaved audio recording will be deleted from your device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscardVisible = false
                        VaultRecordingPlayer.stop()
                        GameAudioRecorder.dismissPendingSave(deleteFile = true)
                        onDiscard()
                    }
                ) {
                    Text("Discard", color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscardVisible = false }) {
                    Text("Keep", color = colors.textPrimary)
                }
            }
        )
    }
}
