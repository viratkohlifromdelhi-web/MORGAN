package com.example.call

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage

/**
 * Activity-level incoming 1-on-1 DM call overlay with pre-answer camera preview
 * and mic / video mute toggles so users can choose how they join before answering.
 *
 * - Never mutates `activeChatId` until the user explicitly taps Answer.
 * - Masks caller name and avatar whenever [DmCallSession.isLockedChat] is true.
 * - Preview uses CameraX video-only (`Preview`) without opening the microphone while ringing,
 *   and cleanly unbinds before Agora acquires the camera hardware.
 */
@Composable
fun DmIncomingCallOverlay(
    session: DmCallSession?,
    onDecline: (DmCallSession) -> Unit,
    onAcceptAudio: (DmCallSession, startMuted: Boolean) -> Unit,
    onAcceptVideo: (DmCallSession, startMuted: Boolean, withVideo: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ringScale: Float
    val ringAlpha: Float
    if (session != null) {
        val pulse = rememberInfiniteTransition(label = "incoming_call_pulse")
        val s by pulse.animateFloat(
            initialValue = 1f,
            targetValue = 1.28f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
            label = "ring_scale"
        )
        val a by pulse.animateFloat(
            initialValue = 0.55f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
            label = "ring_alpha"
        )
        ringScale = s
        ringAlpha = a
    } else {
        ringScale = 1f
        ringAlpha = 0f
    }

    AnimatedVisibility(
        visible = session != null,
        enter = fadeIn(tween(180)) + slideInVertically { -it / 4 },
        exit = fadeOut(tween(160)) + slideOutVertically { -it / 4 },
        modifier = modifier
    ) {
        val active = session ?: return@AnimatedVisibility
        val isLocked = active.isLockedChat
        val displayTitle = if (isLocked) "Locked chat" else active.callerName.ifBlank { "Morgan Friend" }

        var startMicMuted by remember(active.callId) { mutableStateOf(false) }
        var startWithVideo by remember(active.callId) { mutableStateOf(active.isVideoCall) }
        var useFrontCamera by remember(active.callId) { mutableStateOf(true) }
        var previewError by remember(active.callId) { mutableStateOf(false) }
        var releasingPreviewForAccept by remember(active.callId) { mutableStateOf(false) }
        var hasCameraPerm by remember(active.callId) {
            mutableStateOf(
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
            )
        }
        val cameraPermLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasCameraPerm = granted
            if (granted) previewError = false
        }

        val showLivePreview = active.isVideoCall &&
            startWithVideo &&
            hasCameraPerm &&
            !previewError &&
            !releasingPreviewForAccept

        val subtitle = when {
            isLocked -> "Incoming call • Locked chat"
            active.isVideoCall && !startWithVideo -> "Joining with video off"
            active.isVideoCall -> "Incoming video call…"
            else -> "Incoming voice call…"
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0D1419), Color(0xFF090C10))
                    )
                )
                .testTag("dm_incoming_call_overlay")
        ) {
            if (showLivePreview) {
                IncomingCallCameraPreview(
                    useFrontCamera = useFrontCamera,
                    onPreviewError = { previewError = true },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Readability scrim over camera preview (light in center so user sees themselves clearly)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = if (showLivePreview) {
                                arrayOf(
                                    0f to Color(0xB8090C10),
                                    0.38f to Color(0x38090C10),
                                    0.68f to Color(0x66090C10),
                                    1f to Color(0xE0090C10)
                                )
                            } else {
                                arrayOf(
                                    0f to Color.Transparent,
                                    1f to Color.Transparent
                                )
                            }
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top chrome: call type badge + flip camera toggle when preview is active
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x88090C10),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = if (showLivePreview) "Preview before answering" else if (active.isVideoCall) "Video call" else "Voice call",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    if (showLivePreview) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x88090C10),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                        ) {
                            IconButton(
                                onClick = { useFrontCamera = !useFrontCamera },
                                modifier = Modifier.testTag("incoming_call_flip_camera")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "Switch preview camera",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Caller identity header — higher when camera preview is live so user sees their face
                Column(
                    modifier = Modifier
                        .align(if (showLivePreview) Alignment.TopCenter else Alignment.Center)
                        .padding(
                            top = if (showLivePreview) 76.dp else 0.dp,
                            start = 24.dp,
                            end = 24.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val avatarBoxSize = if (showLivePreview) 104.dp else 156.dp
                    val avatarSize = if (showLivePreview) 78.dp else 112.dp
                    Box(
                        modifier = Modifier.size(avatarBoxSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(avatarSize + 4.dp)
                                .graphicsLayer {
                                    scaleX = ringScale
                                    scaleY = ringScale
                                    alpha = ringAlpha
                                }
                                .border(3.dp, Color(0xFF10B981), CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .size(avatarSize)
                                .clip(CircleShape)
                                .background(Color(0xFF1E293B))
                                .border(2.5.dp, Color(0xFF10B981), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "Locked chat",
                                    tint = Color(0xFFF5B041),
                                    modifier = Modifier.size(if (showLivePreview) 30.dp else 44.dp)
                                )
                            } else if (active.callerPhotoUrl.isNotBlank()) {
                                AsyncImage(
                                    model = active.callerPhotoUrl,
                                    contentDescription = displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = displayTitle.take(1).uppercase(),
                                    style = (if (showLivePreview) {
                                        MaterialTheme.typography.headlineMedium
                                    } else {
                                        MaterialTheme.typography.headlineLarge
                                    }).copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (showLivePreview) 10.dp else 20.dp))
                    Text(
                        text = displayTitle,
                        style = (if (showLivePreview) {
                            MaterialTheme.typography.headlineSmall
                        } else {
                            MaterialTheme.typography.headlineMedium
                        }).copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.80f)
                    )

                    if (active.isVideoCall && startWithVideo && !hasCameraPerm) {
                        Spacer(modifier = Modifier.height(18.dp))
                        Surface(
                            onClick = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.7f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("incoming_call_enable_preview")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = Color(0xFF6EE7B7),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Enable camera preview",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    } else if (active.isVideoCall && startWithVideo && previewError) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0x991E293B),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            Text(
                                text = "Camera preview unavailable",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Bottom pre-answer toggles + Decline / Answer controls
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    // Pre-answer mute toggles
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PreAnswerTogglePill(
                            label = if (startMicMuted) "Mic muted" else "Mic on",
                            icon = if (startMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            isOff = startMicMuted,
                            testTag = "incoming_call_pre_mute_mic",
                            onClick = { startMicMuted = !startMicMuted }
                        )
                        if (active.isVideoCall) {
                            PreAnswerTogglePill(
                                label = if (startWithVideo) "Video on" else "Video off",
                                icon = if (startWithVideo) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                isOff = !startWithVideo,
                                testTag = "incoming_call_pre_mute_video",
                                onClick = {
                                    startWithVideo = !startWithVideo
                                    if (startWithVideo) previewError = false
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallCircleAction(
                            label = "Decline",
                            background = Color(0xFFEF4444),
                            icon = Icons.Filled.CallEnd,
                            testTag = "incoming_call_decline",
                            onClick = { onDecline(active) }
                        )
                        if (active.isVideoCall) {
                            CallCircleAction(
                                label = if (startWithVideo) "Answer" else "Audio only",
                                background = if (startWithVideo) Color(0xFF10B981) else Color(0xFF0EA5E9),
                                icon = if (startWithVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                                testTag = "incoming_call_accept_video",
                                onClick = {
                                    releasingPreviewForAccept = true
                                    onAcceptVideo(active, startMicMuted, startWithVideo)
                                }
                            )
                        } else {
                            CallCircleAction(
                                label = "Answer",
                                background = Color(0xFF10B981),
                                icon = Icons.Filled.Call,
                                testTag = "incoming_call_accept_audio",
                                onClick = {
                                    onAcceptAudio(active, startMicMuted)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IncomingCallCameraPreview(
    useFrontCamera: Boolean,
    onPreviewError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, useFrontCamera, previewView) {
        var boundProvider: ProcessCameraProvider? = null
        var boundPreview: Preview? = null
        var disposed = false
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        future.addListener({
            if (disposed) return@addListener
            runCatching {
                val provider = future.get()
                boundProvider = provider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                boundPreview = preview
                val preferredSelector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                val selector = when {
                    provider.hasCamera(preferredSelector) -> preferredSelector
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        onPreviewError()
                        return@runCatching
                    }
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview)
            }.onFailure { err ->
                Log.w("DmIncomingCallOverlay", "Pre-answer camera preview failed", err)
                onPreviewError()
            }
        }, executor)

        onDispose {
            disposed = true
            runCatching {
                boundPreview?.let { boundProvider?.unbind(it) }
                boundProvider?.unbindAll()
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun PreAnswerTogglePill(
    label: String,
    icon: ImageVector,
    isOff: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (isOff) Color(0xCCDC2626) else Color(0x991E293B),
        border = BorderStroke(
            width = 1.dp,
            color = if (isOff) Color(0xFFFCA5A5).copy(alpha = 0.7f) else Color.White.copy(alpha = 0.24f)
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
        }
    }
}

@Composable
private fun CallCircleAction(
    label: String,
    background: Color,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(background)
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.90f)
        )
    }
}
