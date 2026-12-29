package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AudioQualityMode
import com.example.data.FeedbackManager
import com.example.data.VoiceCallManager
import com.example.ui.theme.MorganTheme
import com.example.video.LocalScreenRecorder

/**
 * Unified immutable player descriptor passed into [GameVoiceControlSheet] and
 * [GamePlayerActionSheet] from Ludo, Chess, Snakes & Ladders, and Dots & Boxes.
 */
@Immutable
data class GameVoicePlayer(
    val uid: String,
    val name: String,
    val handle: String,
    val photoUrl: String,
    val accentColor: Color,
    val isSelf: Boolean,
    val isHost: Boolean,
    val isBot: Boolean = false,
    val isLeft: Boolean = false,
    val isOfflineAi: Boolean = false
) {
    val cleanHandle: String
        get() = handle.trim().removePrefix("@").ifBlank {
            name.trim().replace(" ", "").lowercase().take(12).ifBlank { "player" }
        }
}

/**
 * Isolated leaf composable collecting [VoiceCallManager.speakingAgoraUidsFlow] so speaking
 * indicators animate smoothly without forcing parent game board Canvases to recompose.
 */
@Composable
fun rememberIsPlayerSpeaking(uid: String, isInVoice: Boolean): Boolean {
    if (!isInVoice || uid.isBlank()) return false
    val speakingUids by VoiceCallManager.speakingAgoraUidsFlow.collectAsStateWithLifecycle()
    val agoraUid = remember(uid) { VoiceCallManager.toAgoraUid(uid) }
    return agoraUid in speakingUids
}

/**
 * Tiny corner badge rendered over any in-game player avatar whenever that player is:
 * - Muted for everyone by the Room Host (crimson mic-off badge), OR
 * - Muted locally on this device only (slate speaker-off badge).
 * Collects mute sets directly at the leaf so parent game boards never recompose.
 */
@Composable
fun VoiceAvatarMuteBadge(
    uid: String,
    isInVoice: Boolean,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 15.dp
) {
    if (!isInVoice || uid.isBlank()) return
    val locallyMuted by VoiceCallManager.locallyMutedUids.collectAsStateWithLifecycle()
    val hostMuted by VoiceCallManager.hostMutedUids.collectAsStateWithLifecycle()

    val isHostMuted = uid in hostMuted
    val isLocallyMuted = uid in locallyMuted
    if (!isHostMuted && !isLocallyMuted) return

    val bgColor = if (isHostMuted) MorganTheme.colors.danger else MorganTheme.colors.surfaceElevated
    val icon = if (isHostMuted) Icons.Rounded.MicOff else Icons.AutoMirrored.Rounded.VolumeOff
    val desc = if (isHostMuted) "Muted by host for everyone" else "Muted for you"

    Box(
        modifier = modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.2.dp, MorganTheme.colors.canvas, CircleShape)
            .testTag("voice_avatar_mute_badge_$uid"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (isHostMuted) Color.White else MorganTheme.colors.textPrimary,
            modifier = Modifier.size(badgeSize * 0.62f)
        )
    }
}

/**
 * Leaf speaking ring wrapper around a player avatar inside [GameVoiceControlSheet] or game pods.
 */
@Composable
private fun VoiceSpeakingAvatarLeaf(
    player: GameVoicePlayer,
    isInVoice: Boolean,
    avatarSize: Dp = 38.dp
) {
    val isSpeaking = rememberIsPlayerSpeaking(player.uid, isInVoice)
    val speakingColor = if (MorganTheme.colors.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val ringColor by animateColorAsState(
        targetValue = if (isSpeaking) speakingColor else player.accentColor.copy(alpha = 0.45f),
        animationSpec = tween(160),
        label = "voice_leaf_ring"
    )
    Box(
        modifier = Modifier
            .size(avatarSize + 6.dp)
            .clip(RoundedCornerShape(13.dp))
            .border(
                width = if (isSpeaking) 2.2.dp else 1.2.dp,
                color = ringColor,
                shape = RoundedCornerShape(13.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        MorganSquircleAvatar(
            name = player.name,
            photoUrl = player.photoUrl,
            size = avatarSize
        )
        VoiceAvatarMuteBadge(
            uid = player.uid,
            isInVoice = isInVoice,
            badgeSize = 15.dp,
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}

/**
 * Granular In-Game Voice Control Sheet supporting all 3 controls:
 * 1. Mute/Unmute any player on THIS device only (`Mute for Me`).
 * 2. Selective "Speak To" targeting (`Everyone` OR specific player(s) in the room).
 * 3. Room Creator (Host/Admin) global `Mute for Everyone` (plus optional `Remove Player`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameVoiceControlSheet(
    channelId: String,
    players: List<GameVoicePlayer>,
    isRoomHost: Boolean,
    onDismiss: () -> Unit,
    onRemovePlayer: ((GameVoicePlayer) -> Unit)? = null
) {
    val colors = MorganTheme.colors
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val lastSavedRecording by VoiceCallManager.lastSavedRecording.collectAsStateWithLifecycle()
    val locallyMutedUids by VoiceCallManager.locallyMutedUids.collectAsStateWithLifecycle()
    val speakTargetUids by VoiceCallManager.speakTargetUids.collectAsStateWithLifecycle()
    val hostMutedUids by VoiceCallManager.hostMutedUids.collectAsStateWithLifecycle()
    val audioQualityMode by VoiceCallManager.audioQualityMode.collectAsStateWithLifecycle()
    val activeAudioTier by VoiceCallManager.activeAudioTier.collectAsStateWithLifecycle()
    val networkQualityStatus by VoiceCallManager.networkQualityStatus.collectAsStateWithLifecycle()

    val isInThisVoice = voiceState.isInChannel(channelId)
    val activePlayers = remember(players) {
        players.filter { !it.isLeft && !it.isBot }
    }
    val selectableOpponents = remember(activePlayers) {
        activePlayers.filter { !it.isSelf }
    }

    val sheetBg = colors.surface
    val cardBg = if (colors.isDark) colors.textPrimary.copy(alpha = 0.055f) else colors.surfaceElevated
    val accent = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
    val warmAccent = if (colors.isDark) Color(0xFFE85D2A) else Color(0xFFC2410C)
    val crimson = colors.danger
    val amber = if (colors.isDark) Color(0xFFF59E0B) else Color(0xFFB45309)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        modifier = Modifier.testTag("game_voice_control_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: title + quick local mic / speaker / leave controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HeadsetMic,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Voice Controls",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            ),
                            color = colors.textPrimary
                        )
                        val liveCount = (voiceState.remoteAgoraUids.size + if (isInThisVoice) 1 else 0)
                        Text(
                            text = if (voiceState.isHostMutedMe) {
                                "Your mic is muted by the Room Host"
                            } else if (isInThisVoice) {
                                "$liveCount in voice · ${voiceState.routeLabel}"
                            } else {
                                "Voice disconnected"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = if (voiceState.isHostMutedMe) crimson else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("voice_sheet_close")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(cardBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close voice controls",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Local Quick Bar: Mic (locked if host-muted), Speaker, Leave Voice
            if (isInThisVoice) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val micLocked = voiceState.isHostMutedMe
                    val micMuted = voiceState.isMuted || micLocked
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (!micLocked) VoiceCallManager.toggleMute()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            micLocked -> crimson.copy(alpha = 0.18f)
                            micMuted -> crimson.copy(alpha = 0.14f)
                            else -> accent.copy(alpha = 0.16f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                micLocked -> crimson.copy(alpha = 0.55f)
                                micMuted -> crimson.copy(alpha = 0.35f)
                                else -> accent.copy(alpha = 0.42f)
                            }
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(42.dp)
                            .testTag("voice_sheet_mic_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    micLocked -> Icons.Rounded.Lock
                                    micMuted -> Icons.Rounded.MicOff
                                    else -> Icons.Rounded.Mic
                                },
                                contentDescription = if (micLocked) "Muted by Host" else if (micMuted) "Unmute mic" else "Mute mic",
                                tint = if (micMuted) crimson else accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    micLocked -> "Muted by Host"
                                    micMuted -> "Mic Muted"
                                    else -> "Mic On"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                ),
                                color = if (micMuted) crimson else accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            VoiceCallManager.toggleSpeaker()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = cardBg,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(42.dp)
                            .testTag("voice_sheet_speaker_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (voiceState.isSpeakerOn) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.Rounded.Hearing
                                },
                                contentDescription = "Toggle speaker",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (voiceState.isHeadsetOrBluetoothActive) {
                                    voiceState.routeLabel
                                } else if (voiceState.isSpeakerOn) {
                                    "Speaker"
                                } else {
                                    "Earpiece"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            VoiceCallManager.leaveIfInChannel(channelId)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = crimson.copy(alpha = 0.16f),
                        modifier = Modifier
                            .size(width = 48.dp, height = 42.dp)
                            .testTag("voice_sheet_leave_call")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "Leave voice call",
                                tint = crimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Opt-in Video Bubbles Bar: Camera On/Off, Flip Camera, Hide All Video (Data Saver)
                val videoScope = androidx.compose.runtime.rememberCoroutineScope()
                val videoCtx = androidx.compose.ui.platform.LocalContext.current
                val videoCamLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        videoScope.launch {
                            VoiceCallManager.setLocalCameraEnabled(
                                enabled = true,
                                profile = com.example.data.VideoEncoderProfile.GAME_BUBBLE
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val camOn = voiceState.isLocalVideoEnabled
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (camOn) {
                                videoScope.launch { VoiceCallManager.setLocalCameraEnabled(false) }
                            } else {
                                val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                    videoCtx,
                                    android.Manifest.permission.CAMERA
                                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    videoScope.launch {
                                        VoiceCallManager.setLocalCameraEnabled(
                                            enabled = true,
                                            profile = com.example.data.VideoEncoderProfile.GAME_BUBBLE
                                        )
                                    }
                                } else {
                                    videoCamLauncher.launch(android.Manifest.permission.CAMERA)
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (camOn) accent.copy(alpha = 0.16f) else cardBg,
                        border = BorderStroke(1.dp, if (camOn) accent.copy(alpha = 0.45f) else colors.textPrimary.copy(alpha = 0.10f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("voice_sheet_camera_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (camOn) androidx.compose.material.icons.Icons.Rounded.Videocam else androidx.compose.material.icons.Icons.Rounded.VideocamOff,
                                contentDescription = if (camOn) "Turn camera off" else "Turn camera on",
                                tint = if (camOn) accent else colors.textPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (camOn) "Cam On" else "Cam Off",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (camOn) accent else colors.textPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    if (camOn) {
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                VoiceCallManager.switchCamera()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, colors.textPrimary.copy(alpha = 0.10f)),
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("voice_sheet_camera_flip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Rounded.Cameraswitch,
                                    contentDescription = "Flip camera",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    val hideRemote = voiceState.hideAllRemoteVideo
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            VoiceCallManager.setHideAllRemoteVideo(!hideRemote)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (hideRemote) amber.copy(alpha = 0.18f) else cardBg,
                        border = BorderStroke(1.dp, if (hideRemote) amber.copy(alpha = 0.45f) else colors.textPrimary.copy(alpha = 0.10f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("voice_sheet_hide_video_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (hideRemote) "Show Video" else "Hide All Video",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hideRemote) amber else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // In-Game Uncapped HQ Audio Recording Controls (Voice Mix OR Mic Only -> Vault)
                val gaSession by com.example.audio.GameAudioRecorder.sessionState.collectAsStateWithLifecycle()
                var recMode by remember { mutableStateOf(com.example.audio.RecordingCaptureMode.CHANNEL_MIX) }
                var recQuality by remember { mutableStateOf(com.example.audio.RecordingQualityPreset.HQ_AAC_256) }
                var recElapsedSec by remember { mutableLongStateOf(0L) }
                LaunchedEffect(gaSession.isRecording, gaSession.isPaused, gaSession.startedAtMs, gaSession.accumulatedElapsedMs) {
                    if (!gaSession.isRecording) {
                        recElapsedSec = 0L
                        return@LaunchedEffect
                    }
                    while (gaSession.isRecording) {
                        val ms = if (gaSession.isPaused) gaSession.accumulatedElapsedMs
                        else gaSession.accumulatedElapsedMs + (System.currentTimeMillis() - gaSession.startedAtMs).coerceAtLeast(0L)
                        recElapsedSec = (ms / 1000L).coerceAtLeast(0L)
                        kotlinx.coroutines.delay(500L)
                    }
                }
                val recTimerText = remember(recElapsedSec) {
                    "%02d:%02d".format(recElapsedSec / 60L, recElapsedSec % 60L)
                }
                val isRec = gaSession.isRecording
                if (!isRec) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val modes = listOf(
                            com.example.audio.RecordingCaptureMode.CHANNEL_MIX to "Voice Mix",
                            com.example.audio.RecordingCaptureMode.MIC_ONLY to "Mic Only"
                        )
                        modes.forEach { (mode, label) ->
                            val selected = recMode == mode
                            Surface(
                                onClick = { recMode = mode },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) accent.copy(alpha = 0.16f) else cardBg,
                                border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.6f) else colors.textPrimary.copy(alpha = 0.08f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .testTag("voice_sheet_rec_mode_${mode.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp
                                        ),
                                        color = if (selected) accent else colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        val presets = listOf(
                            com.example.audio.RecordingQualityPreset.HQ_AAC_256 to "AAC 256k",
                            com.example.audio.RecordingQualityPreset.LOSSLESS_WAV to "WAV"
                        )
                        presets.forEach { (preset, label) ->
                            val selected = recQuality == preset
                            Surface(
                                onClick = { recQuality = preset },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) accent.copy(alpha = 0.16f) else cardBg,
                                border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.6f) else colors.textPrimary.copy(alpha = 0.08f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .testTag("voice_sheet_rec_quality_${preset.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp
                                        ),
                                        color = if (selected) accent else colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isRec) {
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                com.example.audio.GameAudioRecorder.togglePause(videoCtx)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, colors.textPrimary.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("voice_sheet_record_pause")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (gaSession.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (gaSession.isPaused) "Resume recording" else "Pause recording",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (gaSession.isPaused) "Resume" else "Pause",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (isRec) {
                                com.example.audio.GameAudioRecorder.stopAndStage(videoCtx)
                                onDismiss()
                            } else {
                                val guessedGame = channelId.substringBefore("_").uppercase().ifBlank { "GAME" }
                                com.example.audio.GameAudioRecorder.startRecording(
                                    context = videoCtx,
                                    mode = recMode,
                                    quality = recQuality,
                                    roomId = channelId,
                                    roomCode = channelId.takeLast(6).uppercase(),
                                    gameType = guessedGame,
                                    participantNames = activePlayers.map { it.name }
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isRec) crimson.copy(alpha = 0.16f) else cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (isRec) crimson.copy(alpha = 0.55f) else colors.textPrimary.copy(alpha = 0.10f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("voice_sheet_record_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isRec) Icons.Rounded.StopCircle else Icons.Rounded.FiberManualRecord,
                                contentDescription = if (isRec) "Stop call recording" else "Record HQ game audio",
                                tint = crimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isRec) "Stop & Save · $recTimerText" else "Record HQ Audio",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                ),
                                color = if (isRec) crimson else colors.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                (gaSession.errorMessage ?: voiceState.recordingError)?.let { errMsg ->
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = crimson,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                // Full-Screen Video Recording (Screen + Mixed Call Audio -> Movies/Morgan MP4)
                val screenRecState by LocalScreenRecorder.state.collectAsStateWithLifecycle()
                val screenRecLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
                ) { res ->
                    val data = res.data
                    if (data != null) {
                        LocalScreenRecorder.startRecording(
                            context = videoCtx,
                            resultCode = res.resultCode,
                            data = data,
                            contextLabel = "game_call"
                        )
                    }
                }
                val isVidRec = screenRecState.isRecording
                val vidSec = (screenRecState.elapsedMs / 1000L).coerceAtLeast(0L)
                val vidTimerText = remember(vidSec) {
                    "%02d:%02d".format(vidSec / 60L, vidSec % 60L)
                }
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        if (isVidRec) {
                            LocalScreenRecorder.stopRecording(videoCtx)
                        } else {
                            LocalScreenRecorder.createCaptureIntent(videoCtx)?.let { intent ->
                                screenRecLauncher.launch(intent)
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isVidRec) crimson.copy(alpha = 0.16f) else cardBg,
                    border = BorderStroke(
                        1.dp,
                        if (isVidRec) crimson.copy(alpha = 0.55f) else colors.textPrimary.copy(alpha = 0.10f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("voice_sheet_record_video_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isVidRec) Icons.Rounded.StopCircle else Icons.Rounded.Videocam,
                            contentDescription = if (isVidRec) "Stop full screen video recording" else "Record video full screen",
                            tint = if (isVidRec) crimson else colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isVidRec) "Stop Video · $vidTimerText" else "Record Video (Full Screen)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            ),
                            color = if (isVidRec) crimson else colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }

                screenRecState.errorMessage?.let { errMsg ->
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = crimson,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                screenRecState.lastSavedVideo?.let { savedVid ->
                    val durSec = (savedVid.durationMs / 1000L).coerceAtLeast(1L)
                    val durLabel = "%02d:%02d".format(durSec / 60L, durSec % 60L)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_sheet_saved_video_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Video saved ($durLabel)",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp
                                    ),
                                    color = accent,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (savedVid.exportedToGallery) {
                                        "Saved to Movies/Morgan · ${savedVid.fileName}"
                                    } else {
                                        savedVid.fileName
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    runCatching {
                                        val file = File(savedVid.filePath)
                                        if (file.exists()) {
                                            val uri = FileProvider.getUriForFile(
                                                videoCtx,
                                                "${videoCtx.packageName}.fileprovider",
                                                file
                                            )
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "video/mp4"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            videoCtx.startActivity(Intent.createChooser(intent, "Share video recording"))
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("voice_sheet_share_video")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share video recording",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { LocalScreenRecorder.clearLastSavedVideo() },
                                modifier = Modifier.testTag("voice_sheet_dismiss_video")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss saved video",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Saved call recording banner with direct Share action (FileProvider)
            lastSavedRecording?.let { saved ->
                val shareCtx = androidx.compose.ui.platform.LocalContext.current
                val totalSec = (saved.durationMs / 1000L).coerceAtLeast(1L)
                val durLabel = "%02d:%02d".format(totalSec / 60L, totalSec % 60L)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_sheet_saved_recording_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Recording saved ($durLabel)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                ),
                                color = accent,
                                maxLines = 1
                            )
                            Text(
                                text = if (saved.exportedToDevice) {
                                    "Saved to Recordings/Morgan · ${saved.fileName}"
                                } else {
                                    saved.fileName
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                runCatching {
                                    val file = File(saved.filePath)
                                    if (file.exists()) {
                                        val uri = FileProvider.getUriForFile(
                                            shareCtx,
                                            "${shareCtx.packageName}.fileprovider",
                                            file
                                        )
                                        val lower = saved.fileName.lowercase()
                                        val mime = when {
                                            lower.endsWith(".wav") -> "audio/wav"
                                            lower.endsWith(".m4a") || lower.endsWith(".mp4") -> "audio/mp4"
                                            else -> "audio/aac"
                                        }
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = mime
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        shareCtx.startActivity(Intent.createChooser(intent, "Share call recording"))
                                    }
                                }
                            },
                            modifier = Modifier.testTag("voice_sheet_share_recording")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share call recording",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { VoiceCallManager.clearLastSavedRecording() },
                            modifier = Modifier.testTag("voice_sheet_dismiss_recording")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss saved recording",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Section 0: Adaptive Network-Aware Audio Quality (Auto / HD / Low-Lag)
            AudioQualitySelectorSection(
                selectedMode = audioQualityMode,
                activeTierLabel = activeAudioTier,
                networkStatusLabel = networkQualityStatus,
                cardBg = cardBg,
                accent = accent,
                onSelectMode = { mode ->
                    FeedbackManager.playUiTap()
                    VoiceCallManager.setAudioQualityMode(mode)
                }
            )

            // Section 1: "Speak To" Selective Targeting Chips
            if (isInThisVoice && selectableOpponents.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = if (speakTargetUids.isEmpty()) accent else warmAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "SPEAK TO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    fontSize = 10.5.sp
                                ),
                                color = colors.textSecondary
                            )
                        }
                        val targetHint = if (speakTargetUids.isEmpty()) {
                            "Everyone hears you"
                        } else if (speakTargetUids.size == 1) {
                            val single = selectableOpponents.firstOrNull { it.uid in speakTargetUids }
                            "Private to @${single?.cleanHandle ?: "player"}"
                        } else {
                            "Private to ${speakTargetUids.size} players"
                        }
                        Text(
                            text = targetHint,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (speakTargetUids.isEmpty()) accent else warmAccent
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        item(key = "speak_everyone") {
                            val selected = speakTargetUids.isEmpty()
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    VoiceCallManager.resetSpeakTargetsToEveryone()
                                },
                                shape = CircleShape,
                                color = if (selected) accent else cardBg,
                                border = if (selected) null else BorderStroke(1.dp, colors.textPrimary.copy(alpha = 0.10f)),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("voice_speak_target_everyone")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    val onAccent = if (colors.isDark) Color(0xFF042218) else Color.White
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = if (selected) onAccent else colors.textSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Everyone",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        ),
                                        color = if (selected) onAccent else colors.textPrimary
                                    )
                                }
                            }
                        }

                        items(selectableOpponents, key = { "speak_${it.uid}" }, contentType = { "opponent_chip" }) { opp ->
                            val selected = opp.uid in speakTargetUids
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    VoiceCallManager.toggleSpeakTarget(opp.uid)
                                },
                                shape = CircleShape,
                                color = if (selected) warmAccent else cardBg,
                                border = if (selected) {
                                    null
                                } else {
                                    BorderStroke(1.dp, opp.accentColor.copy(alpha = 0.35f))
                                },
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("voice_speak_target_${opp.uid}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) Color.White else opp.accentColor)
                                    )
                                    Text(
                                        text = "@${opp.cleanHandle}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        ),
                                        color = if (selected) Color.White else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.textPrimary.copy(alpha = 0.08f))

            // Section 2: Per-Player Voice Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "PLAYERS (${activePlayers.size})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        fontSize = 10.5.sp
                    ),
                    color = colors.textSecondary
                )
                if (isRoomHost) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = warmAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Host Controls Active",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            ),
                            color = warmAccent
                        )
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                items(activePlayers, key = { it.uid }, contentType = { "active_player" }) { player ->
                    val isLocallyMuted = player.uid in locallyMutedUids
                    val isHostMuted = player.uid in hostMutedUids

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_player_row_${player.uid}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VoiceSpeakingAvatarLeaf(
                                player = player,
                                isInVoice = isInThisVoice,
                                avatarSize = 36.dp
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = player.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (player.isSelf) {
                                        VoiceRoleTag(label = "YOU", color = accent)
                                    } else if (player.isHost) {
                                        VoiceRoleTag(label = "HOST", color = warmAccent)
                                    }
                                }

                                val statusText = when {
                                    isHostMuted -> "Muted for everyone by Host"
                                    isLocallyMuted -> "Muted for you only"
                                    player.isOfflineAi -> "Offline · AI taking turns"
                                    else -> "@${player.cleanHandle}"
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = when {
                                        isHostMuted -> crimson
                                        isLocallyMuted -> amber
                                        else -> colors.textSecondary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!player.isSelf) {
                                // 1. Mute for Me (every player can mute anyone locally)
                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        VoiceCallManager.toggleLocalMute(player.uid)
                                    },
                                    shape = CircleShape,
                                    color = if (isLocallyMuted) {
                                        amber.copy(alpha = 0.22f)
                                    } else {
                                        colors.textPrimary.copy(alpha = 0.08f)
                                    },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("voice_mute_for_me_${player.uid}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isLocallyMuted) {
                                                Icons.AutoMirrored.Rounded.VolumeOff
                                            } else {
                                                Icons.AutoMirrored.Rounded.VolumeUp
                                            },
                                            contentDescription = if (isLocallyMuted) {
                                                "Unmute ${player.name} for me"
                                            } else {
                                                "Mute ${player.name} for me"
                                            },
                                            tint = if (isLocallyMuted) amber else colors.textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                // 2. Mute for Everyone (Room Creator / Host ONLY)
                                if (isRoomHost) {
                                    Surface(
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            VoiceCallManager.setHostGlobalMute(
                                                channelId = channelId,
                                                targetUid = player.uid,
                                                muted = !isHostMuted
                                            )
                                        },
                                        shape = CircleShape,
                                        color = if (isHostMuted) {
                                            crimson.copy(alpha = 0.26f)
                                        } else {
                                            crimson.copy(alpha = 0.10f)
                                        },
                                        border = if (isHostMuted) {
                                            BorderStroke(1.dp, crimson.copy(alpha = 0.65f))
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                            .size(38.dp)
                                            .testTag("voice_host_global_mute_${player.uid}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isHostMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                                contentDescription = if (isHostMuted) {
                                                    "Unmute ${player.name} for everyone"
                                                } else {
                                                    "Mute ${player.name} for everyone"
                                                },
                                                tint = crimson,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    // 3. Optional Host Remove Player
                                    if (onRemovePlayer != null) {
                                        Surface(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                onRemovePlayer(player)
                                            },
                                            shape = CircleShape,
                                            color = colors.textPrimary.copy(alpha = 0.06f),
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("voice_host_remove_${player.uid}")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PersonRemove,
                                                    contentDescription = "Remove ${player.name} from match",
                                                    tint = crimson.copy(alpha = 0.85f),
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
        }
    }
}

/**
 * Compact 1-tap Player Action Sheet opened when tapping any player's avatar on a game board.
 * Keeps game avatars clean and uncluttered while putting Mute for Me, Speak Only To,
 * Host Global Mute, and Host Remove Player one effortless tap away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePlayerActionSheet(
    player: GameVoicePlayer,
    channelId: String?,
    isInVoice: Boolean,
    isRoomHost: Boolean,
    onJoinVoice: (() -> Unit)? = null,
    onRemovePlayer: ((GameVoicePlayer) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val locallyMutedUids by VoiceCallManager.locallyMutedUids.collectAsStateWithLifecycle()
    val speakTargetUids by VoiceCallManager.speakTargetUids.collectAsStateWithLifecycle()
    val hostMutedUids by VoiceCallManager.hostMutedUids.collectAsStateWithLifecycle()

    val isLocallyMuted = player.uid in locallyMutedUids
    val isHostMuted = player.uid in hostMutedUids
    val isSpeakingOnlyToPlayer = speakTargetUids.size == 1 && player.uid in speakTargetUids

    val sheetBg = colors.surface
    val cardBg = if (colors.isDark) colors.textPrimary.copy(alpha = 0.055f) else colors.surfaceElevated
    val accent = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
    val warmAccent = if (colors.isDark) Color(0xFFE85D2A) else Color(0xFFC2410C)
    val crimson = colors.danger
    val amber = if (colors.isDark) Color(0xFFF59E0B) else Color(0xFFB45309)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("game_player_action_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VoiceSpeakingAvatarLeaf(
                    player = player,
                    isInVoice = isInVoice,
                    avatarSize = 44.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (player.isHost) {
                            VoiceRoleTag(label = "HOST", color = warmAccent)
                        }
                    }
                    Text(
                        text = buildString {
                            append("@${player.cleanHandle}")
                            if (player.isOfflineAi) append(" · Offline (AI)")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = colors.textSecondary
                    )
                }
            }

            if (!player.isSelf && !player.isBot) {
                if (isInVoice && channelId != null) {
                    PlayerActionRow(
                        icon = if (isLocallyMuted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        title = if (isLocallyMuted) "Unmute for Me" else "Mute for Me",
                        subtitle = if (isLocallyMuted) "Hear ${player.name} again on your device" else "Silence ${player.name} on your device only",
                        tint = if (isLocallyMuted) accent else amber,
                        cardBg = cardBg,
                        testTag = "player_action_mute_for_me",
                        onClick = {
                            FeedbackManager.playUiTap()
                            VoiceCallManager.toggleLocalMute(player.uid)
                            onDismiss()
                        }
                    )

                    PlayerActionRow(
                        icon = Icons.Rounded.RecordVoiceOver,
                        title = if (isSpeakingOnlyToPlayer) "Speak to Everyone" else "Speak Only To @${player.cleanHandle}",
                        subtitle = if (isSpeakingOnlyToPlayer) {
                            "Switch your mic back to the whole room"
                        } else {
                            "Only ${player.name} will hear your voice"
                        },
                        tint = if (isSpeakingOnlyToPlayer) accent else warmAccent,
                        cardBg = cardBg,
                        testTag = "player_action_speak_only",
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (isSpeakingOnlyToPlayer) {
                                VoiceCallManager.resetSpeakTargetsToEveryone()
                            } else {
                                VoiceCallManager.setSpeakTargetUids(setOf(player.uid))
                            }
                            onDismiss()
                        }
                    )
                } else if (onJoinVoice != null && channelId != null) {
                    PlayerActionRow(
                        icon = Icons.Rounded.HeadsetMic,
                        title = "Join Live Voice",
                        subtitle = "Join room voice to mute or whisper to @${player.cleanHandle}",
                        tint = accent,
                        cardBg = cardBg,
                        testTag = "player_action_join_voice",
                        onClick = {
                            FeedbackManager.playUiTap()
                            onDismiss()
                            onJoinVoice()
                        }
                    )
                }

                // Host-Only Actions
                if (isRoomHost && channelId != null) {
                    PlayerActionRow(
                        icon = if (isHostMuted) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        title = if (isHostMuted) "Unmute for Everyone (Host)" else "Mute for Everyone (Host)",
                        subtitle = if (isHostMuted) {
                            "Restore ${player.name}'s mic in this room"
                        } else {
                            "Locks ${player.name}'s mic for all players"
                        },
                        tint = crimson,
                        cardBg = crimson.copy(alpha = 0.11f),
                        testTag = "player_action_host_mute_all",
                        onClick = {
                            FeedbackManager.playUiTap()
                            VoiceCallManager.setHostGlobalMute(
                                channelId = channelId,
                                targetUid = player.uid,
                                muted = !isHostMuted
                            )
                            onDismiss()
                        }
                    )
                }

                if (isRoomHost && onRemovePlayer != null) {
                    PlayerActionRow(
                        icon = Icons.Rounded.PersonRemove,
                        title = "Remove Player (Host)",
                        subtitle = "Remove ${player.name} from this match",
                        tint = crimson,
                        cardBg = crimson.copy(alpha = 0.08f),
                        testTag = "player_action_host_remove",
                        onClick = {
                            FeedbackManager.playUiTap()
                            onDismiss()
                            onRemovePlayer(player)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    cardBg: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = MorganTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AudioQualitySelectorSection(
    selectedMode: AudioQualityMode,
    activeTierLabel: String,
    networkStatusLabel: String,
    cardBg: Color,
    accent: Color,
    onSelectMode: (AudioQualityMode) -> Unit
) {
    val colors = MorganTheme.colors
    val isWeak = networkStatusLabel.contains("Weak", ignoreCase = true)
    val amber = if (colors.isDark) Color(0xFFF59E0B) else Color(0xFFB45309)
    val onAccent = if (colors.isDark) Color(0xFF042218) else Color.White
    val statusColor = when {
        isWeak -> amber
        selectedMode == AudioQualityMode.STANDARD -> colors.textSecondary
        else -> accent
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_audio_quality_section")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "AUDIO QUALITY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        fontSize = 10.5.sp
                    ),
                    color = colors.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Currently: $activeTierLabel · $networkStatusLabel",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .testTag("voice_audio_quality_status")
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cardBg,
            border = BorderStroke(1.dp, colors.textPrimary.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AudioQualityMode.entries.forEach { mode ->
                    val selected = mode == selectedMode
                    val modeTag = when (mode) {
                        AudioQualityMode.AUTO -> "voice_quality_auto"
                        AudioQualityMode.HIGH -> "voice_quality_high"
                        AudioQualityMode.STANDARD -> "voice_quality_standard"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectMode(mode) }
                            .testTag(modeTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    ),
                                    color = if (selected) onAccent else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun VoiceRoleTag(
    label: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 9.sp,
                letterSpacing = 0.4.sp
            ),
            color = color
        )
    }
}
