package com.example.audio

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.NothingToggleSwitch
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.delay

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
    val tokens = nothingTokensFor(MorganTheme.colors.isDark)
    val crimson = tokens.nothingRed

    Surface(
        onClick = onStopClick,
        shape = CircleShape,
        color = crimson.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, crimson.copy(alpha = 0.65f)),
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
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = if (MorganTheme.colors.isDark) tokens.nothingRedText else crimson
            )
            Icon(
                imageVector = Icons.Rounded.StopCircle,
                contentDescription = "Stop recording",
                tint = if (MorganTheme.colors.isDark) tokens.nothingRedText else crimson,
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
    val tokens = nothingTokensFor(MorganTheme.colors.isDark)
    val crimson = tokens.nothingRed
    val crimsonText = if (MorganTheme.colors.isDark) tokens.nothingRedText else crimson
    val label = if (recorders.size == 1) {
        "@${recorders.first().name.removePrefix("@")} is recording"
    } else {
        "${recorders.size} players recording"
    }
    Surface(
        shape = CircleShape,
        color = crimson.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, crimson.copy(alpha = 0.45f)),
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
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = crimsonText
            )
        }
    }
}

/**
 * Post-stop Save Recording sheet allowing title editing, preview playback, match linking,
 * and queueing into the uncapped background B2 upload worker.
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
    val playback by VaultRecordingPlayer.state.collectAsStateWithLifecycle()
    val isPreviewPlaying = playback.activeRecordingId == "local_preview" && playback.isPlaying

    var title by remember(pending.localFilePath) { mutableStateOf(pending.suggestedTitle) }
    var linkToMatch by remember(pending.matchId) { mutableStateOf(pending.matchId.isNotBlank()) }

    ModalBottomSheet(
        onDismissRequest = onDiscard,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Save Game Recording",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.textPrimary
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = { Text("Recording title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_recording_title_input")
            )

            // Preview + Metadata row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.canvas,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { VaultRecordingPlayer.playLocalPreview(context, pending.localFilePath) },
                        modifier = Modifier.testTag("save_recording_preview_button")
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Preview recording",
                            tint = colors.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${pending.captureMode.badge} • ${pending.quality.badge}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${formatRecordingDuration(pending.durationMs)} • ${formatRecordingBytes(pending.fileSizeBytes)} • Uncapped HQ",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.textSecondary
                        )
                    }
                }
            }

            if (pending.matchId.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Link to this match's History",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Attach audio directly inside Match Analysis",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                    NothingToggleSwitch(
                        checked = linkToMatch,
                        onCheckedChange = { linkToMatch = it },
                        useRedAccent = colors.isNothing,
                        tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode),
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
                    onClick = {
                        VaultRecordingPlayer.stop()
                        GameAudioRecorder.dismissPendingSave(deleteFile = true)
                        onDiscard()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_recording_discard_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Discard")
                }
                Button(
                    onClick = {
                        VaultRecordingPlayer.stop()
                        val recId = RecordingUploadWorker.enqueue(
                            context = context,
                            pending = pending,
                            editedTitle = title,
                            recorderUsername = recorderUsername,
                            recorderPhotoUrl = recorderPhotoUrl,
                            linkToMatch = linkToMatch
                        )
                        GameAudioRecorder.dismissPendingSave(deleteFile = false)
                        onSavedToVault(recId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("save_recording_vault_button")
                ) {
                    Text("Save to Music Vault", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
