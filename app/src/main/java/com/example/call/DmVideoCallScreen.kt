package com.example.call

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.CallForegroundService
import com.example.data.VoiceCallManager
import com.example.data.VoiceConnectionState
import com.example.ui.theme.NothingDarkTokens
import com.example.video.LocalScreenRecorder
import com.example.video.VideoNoteConstants
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/**
 * Full-screen & minimizable 1-on-1 DM Video/Voice Call experience.
 *
 * - Full-screen Agora `TextureView` remote stream with avatar fallback when camera is off/paused.
 * - Draggable `104×144.dp` self preview (`TextureView`, tap to flip camera).
 * - Minimize (`▾`) collapses smoothly into a draggable `88×124.dp` in-app mini card.
 * - Pause releases BOTH camera AND microphone hardware (`setCallPaused(true)`) and stops FGS
 *   camera flag so Android 12+ privacy indicators turn OFF immediately.
 */
@Composable
fun DmVideoCallScreen(
    session: DmCallSession,
    myUid: String,
    isMinimized: Boolean,
    onSetMinimized: (Boolean) -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val screenRecState by LocalScreenRecorder.state.collectAsStateWithLifecycle()

    val peerUid = session.peerUid(myUid)
    val peerAgoraUid = remember(peerUid) { VoiceCallManager.toAgoraUid(peerUid) }
    val peerName = if (session.isLockedChat) "Locked chat" else session.peerName(myUid)
    val peerPhoto = if (session.isLockedChat) "" else session.peerPhotoUrl(myUid)
    val hasRemoteVideo = peerAgoraUid in voiceState.remoteVideoEnabledUids && !voiceState.isCallPaused

    val screenRecLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (data != null) {
            LocalScreenRecorder.startRecording(
                context = context,
                resultCode = res.resultCode,
                data = data,
                contextLabel = peerName.ifBlank { "dm_call" }
            )
        }
    }

    val handleEndCall: () -> Unit = {
        if (screenRecState.isRecording) {
            LocalScreenRecorder.stopRecording(context)
        }
        onEndCall()
    }

    // Keep FGS type strictly synchronized with whether local camera is actually publishing
    LaunchedEffect(voiceState.isLocalVideoEnabled, voiceState.isCallPaused, peerName) {
        if (!voiceState.isCallPaused && voiceState.isInVoice) {
            CallForegroundService.startOrUpdate(
                context = context,
                peerName = peerName,
                isVideo = voiceState.isLocalVideoEnabled
            )
        }
    }

    var elapsedMs by remember(session.callId) { mutableLongStateOf(0L) }
    LaunchedEffect(session.status, session.answeredAtMs) {
        while (session.status == DmCallStatus.ACCEPTED) {
            val base = if (session.answeredAtMs > 0L) session.answeredAtMs else System.currentTimeMillis()
            elapsedMs = (System.currentTimeMillis() - base).coerceAtLeast(0L)
            delay(500L)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                VoiceCallManager.setLocalCameraEnabled(
                    enabled = true,
                    profile = com.example.data.VideoEncoderProfile.DM_CALL
                )
            }
        }
    }

    if (isMinimized) {
        MinimizedDmCallBubble(
            peerName = peerName,
            peerPhoto = peerPhoto,
            peerAgoraUid = peerAgoraUid,
            hasRemoteVideo = hasRemoteVideo,
            elapsedMs = elapsedMs,
            onExpand = { onSetMinimized(false) },
            onEnd = handleEndCall,
            modifier = modifier
        )
        return
    }

    BackHandler { onSetMinimized(true) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(NothingDarkTokens.bgBase)
            .testTag("dm_video_call_screen")
    ) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()

        // Remote full-screen video OR glowing avatar fallback
        if (hasRemoteVideo) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = false
                        VoiceCallManager.bindRemoteVideoView(peerAgoraUid, this)
                    }
                },
                update = { tv -> VoiceCallManager.bindRemoteVideoView(peerAgoraUid, tv) },
                modifier = Modifier.fillMaxSize()
            )
            DisposableEffect(peerAgoraUid) {
                onDispose { VoiceCallManager.bindRemoteVideoView(peerAgoraUid, null) }
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val isSpeaking = peerAgoraUid in voiceState.speakingAgoraUids
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .background(NothingDarkTokens.surfaceCard)
                        .border(
                            width = if (isSpeaking) 4.dp else 2.dp,
                            color = if (isSpeaking) NothingDarkTokens.sageGreenTint else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (peerPhoto.isNotBlank()) {
                        AsyncImage(
                            model = peerPhoto,
                            contentDescription = peerName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = peerName.take(1).uppercase(),
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        voiceState.isCallPaused -> "Call paused • mic & camera off"
                        session.status == DmCallStatus.RINGING -> "Ringing…"
                        voiceState.connectionState == VoiceConnectionState.JOINING -> "Connecting…"
                        voiceState.connectionState == VoiceConnectionState.RECONNECTING -> "Reconnecting…"
                        else -> VideoNoteConstants.formatTimer(elapsedMs)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }

        // Top bar: minimize, peer name + timer, network quality mini bars
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { onSetMinimized(true) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dm_call_minimize")
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Minimize call",
                    tint = Color.White
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
                if (screenRecState.isRecording) {
                    val recSec = (screenRecState.elapsedMs / 1000L).coerceAtLeast(0L)
                    val recStr = "%02d:%02d".format(recSec / 60L, recSec % 60L)
                    Surface(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clickable { LocalScreenRecorder.stopRecording(context) }
                            .testTag("dm_call_rec_pill"),
                        shape = RoundedCornerShape(999.dp),
                        color = NothingDarkTokens.nothingRed
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = "Stop video recording",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "REC $recStr",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (session.status == DmCallStatus.ACCEPTED) {
                            if (voiceState.isCallPaused) "PAUSED" else VideoNoteConstants.formatTimer(elapsedMs)
                        } else "Ringing…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (voiceState.isCallPaused) NothingDarkTokens.nothingYellow else Color.White.copy(alpha = 0.8f)
                    )
                }
            }
            NetworkQualityBars(quality = voiceState.networkQualityLevel)
        }

        // Saved video recording banner with Share & Dismiss
        screenRecState.lastSavedVideo?.let { saved ->
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .widthIn(max = 420.dp)
                    .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 160.dp)
                    .fillMaxWidth()
                    .testTag("dm_call_saved_video_banner"),
                shape = RoundedCornerShape(16.dp),
                color = NothingDarkTokens.surfaceGlass,
                border = androidx.compose.foundation.BorderStroke(1.dp, NothingDarkTokens.hairline),
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Video saved to Movies/Morgan",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = NothingDarkTokens.sageGreenTint,
                            maxLines = 1
                        )
                        Text(
                            text = saved.fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                val file = File(saved.filePath)
                                if (file.exists()) {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share call video"))
                                }
                            }
                        },
                        modifier = Modifier.testTag("dm_call_share_saved_video")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share saved video",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { LocalScreenRecorder.clearLastSavedVideo() },
                        modifier = Modifier.testTag("dm_call_dismiss_saved_video")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss saved video notice",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Draggable 104×144.dp self-preview card
        if (voiceState.isLocalVideoEnabled && !voiceState.isCallPaused) {
            var selfX by remember { mutableFloatStateOf(0f) }
            var selfY by remember { mutableFloatStateOf(0f) }
            val selfW = with(density) { 104.dp.toPx() }
            val selfH = with(density) { 144.dp.toPx() }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 74.dp, end = 14.dp)
                    .offset { IntOffset(selfX.roundToInt(), selfY.roundToInt()) }
                    .size(width = 104.dp, height = 144.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(NothingDarkTokens.surfaceCard)
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .pointerInput(maxW, maxH) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            selfX = (selfX + dragAmount.x).coerceIn(-(maxW - selfW - 28f).coerceAtLeast(0f), 0f)
                            selfY = (selfY + dragAmount.y).coerceIn(0f, (maxH - selfH - 220f).coerceAtLeast(0f))
                        }
                    }
                    .clickable { VoiceCallManager.switchCamera() }
                    .testTag("dm_call_self_preview")
            ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = false
                            VoiceCallManager.bindLocalVideoView(this)
                        }
                    },
                    update = { tv -> VoiceCallManager.bindLocalVideoView(tv) },
                    modifier = Modifier.fillMaxSize()
                )
                DisposableEffect(Unit) {
                    onDispose { VoiceCallManager.bindLocalVideoView(null) }
                }
            }
        }

        // Balanced two-tier glass dock (prevents overflow on ~360dp narrow portrait screens)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = NothingDarkTokens.surfaceGlass,
            border = androidx.compose.foundation.BorderStroke(1.dp, NothingDarkTokens.hairline),
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Secondary utility row: Flip camera, Record video, Pause/Resume call
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SecondaryDockToggle(
                        icon = Icons.Filled.Cameraswitch,
                        label = "Flip",
                        active = false,
                        description = "Flip camera",
                        testTag = "dm_call_flip",
                        onClick = { VoiceCallManager.switchCamera() }
                    )
                    SecondaryDockToggle(
                        icon = if (screenRecState.isRecording) Icons.Rounded.StopCircle else Icons.Rounded.FiberManualRecord,
                        label = if (screenRecState.isRecording) "Stop" else "Record",
                        active = screenRecState.isRecording,
                        activeColor = NothingDarkTokens.nothingRed,
                        description = if (screenRecState.isRecording) "Stop video recording" else "Record call video locally",
                        testTag = "dm_call_record_video",
                        onClick = {
                            if (screenRecState.isRecording) {
                                LocalScreenRecorder.stopRecording(context)
                            } else {
                                LocalScreenRecorder.createCaptureIntent(context)?.let { intent ->
                                    screenRecLauncher.launch(intent)
                                }
                            }
                        }
                    )
                    SecondaryDockToggle(
                        icon = if (voiceState.isCallPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        label = if (voiceState.isCallPaused) "Resume" else "Pause",
                        active = voiceState.isCallPaused,
                        activeColor = NothingDarkTokens.nothingYellow,
                        description = if (voiceState.isCallPaused) "Resume call" else "Pause call",
                        testTag = "dm_call_pause",
                        onClick = {
                            scope.launch { VoiceCallManager.setCallPaused(!voiceState.isCallPaused) }
                        }
                    )
                }

                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                // Primary row (max 4 buttons): Mic Mute, Camera, Speaker, End Call
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    DockToggle(
                        icon = if (voiceState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        active = voiceState.isMuted,
                        description = if (voiceState.isMuted) "Unmute microphone" else "Mute microphone",
                        testTag = "dm_call_mute",
                        onClick = { VoiceCallManager.toggleMute() }
                    )
                    DockToggle(
                        icon = if (voiceState.isLocalVideoEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                        active = !voiceState.isLocalVideoEnabled,
                        description = if (voiceState.isLocalVideoEnabled) "Turn camera off" else "Turn camera on",
                        testTag = "dm_call_camera",
                        onClick = {
                            if (voiceState.isLocalVideoEnabled) {
                                scope.launch { VoiceCallManager.setLocalCameraEnabled(false) }
                            } else {
                                val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    scope.launch {
                                        VoiceCallManager.setLocalCameraEnabled(
                                            enabled = true,
                                            profile = com.example.data.VideoEncoderProfile.DM_CALL
                                        )
                                    }
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        }
                    )
                    DockToggle(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        active = voiceState.isSpeakerOn,
                        activeColor = NothingDarkTokens.frostedBlueTint,
                        description = "Toggle speaker",
                        testTag = "dm_call_speaker",
                        onClick = { VoiceCallManager.toggleSpeaker() }
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 62.dp, height = 48.dp)
                            .clip(CircleShape)
                            .background(NothingDarkTokens.nothingRed)
                            .clickable(onClick = handleEndCall)
                            .testTag("dm_call_end"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CallEnd,
                            contentDescription = "End call",
                            tint = Color.White,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimizedDmCallBubble(
    peerName: String,
    peerPhoto: String,
    peerAgoraUid: Int,
    hasRemoteVideo: Boolean,
    elapsedMs: Long,
    onExpand: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 68.dp, end = 12.dp)
                .offset { IntOffset(dragX.roundToInt(), dragY.roundToInt()) }
                .size(width = 88.dp, height = 124.dp)
                .shadow(10.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(NothingDarkTokens.surfaceCard)
                .border(1.5.dp, NothingDarkTokens.sageGreenTint, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                    }
                }
                .clickable(onClick = onExpand)
                .testTag("dm_call_minimized_bubble")
        ) {
            if (hasRemoteVideo) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = false
                            VoiceCallManager.bindRemoteVideoView(peerAgoraUid, this)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (peerPhoto.isNotBlank()) {
                AsyncImage(
                    model = peerPhoto,
                    contentDescription = peerName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = VideoNoteConstants.formatTimer(elapsedMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .minimumInteractiveComponentSize()
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(NothingDarkTokens.nothingRed)
                    .clickable(onClick = onEnd),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CallEnd,
                    contentDescription = "End call",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun DockToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    description: String,
    testTag: String,
    activeColor: Color = Color.White,
    onClick: () -> Unit
) {
    val bg = when {
        active && activeColor == Color.White -> Color.White
        active -> activeColor
        else -> Color.White.copy(alpha = 0.14f)
    }
    val fg = if (active && activeColor == Color.White) NothingDarkTokens.bgBase else Color.White
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = fg,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun SecondaryDockToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    description: String,
    testTag: String,
    activeColor: Color = Color.White,
    onClick: () -> Unit
) {
    val bg = if (active) activeColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f)
    val fg = if (active) activeColor else Color.White.copy(alpha = 0.90f)
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NetworkQualityBars(quality: Int) {
    // Agora quality: 1-2 excellent/good, 3-4 fair/poor, 5-6 bad/down
    val activeBars = when (quality) {
        1, 2 -> 3
        3 -> 2
        4, 5 -> 1
        6 -> 0
        else -> 3
    }
    val barColor = when (activeBars) {
        3 -> NothingDarkTokens.sageGreenTint
        2 -> NothingDarkTokens.nothingYellow
        else -> NothingDarkTokens.nothingRed
    }
    Row(
        modifier = Modifier.padding(end = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(7.dp, 11.dp, 15.dp).forEachIndexed { index, height ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(height)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (index < activeBars) barColor else Color.White.copy(alpha = 0.25f))
            )
        }
    }
}
