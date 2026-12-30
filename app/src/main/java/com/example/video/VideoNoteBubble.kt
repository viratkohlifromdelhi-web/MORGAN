package com.example.video

import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import com.example.data.ChatMessage
import com.example.data.SoloMusicPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Circular inline Video Note bubble (`204.dp` resting → `258.dp` expanded with sound).
 *
 * - Plays muted auto-loop (`volume = 0f`) via [VideoNotePlayerPool] (`TextureView`) when in view
 *   and Data Saver is off; falls back gracefully to its `320×320` poster JPEG otherwise.
 * - Tapping expands smoothly, restarts from `0ms` with audio, ducks [SoloMusicPlayer], and shows
 *   a circular progress ring + auto-fading center Play/Pause badge.
 * - Upload progress and failed-upload Retry overlay are driven exclusively by caller-provided
 *   isolated state so `HomeScreen` never re-renders during uploads.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoNoteBubble(
    message: ChatMessage,
    isMine: Boolean,
    isDecoderAllowed: Boolean,
    isExpanded: Boolean,
    uploadProgress: Float?,
    uploadFailed: Boolean,
    onToggleExpand: () -> Unit,
    onRetryUpload: (() -> Unit)?,
    onLongPress: () -> Unit,
    timestampContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val dataSaver = remember(context) { VideoNotePlayerPool.isDataSaverEnabled(context) }

    val bubbleSize by animateDpAsState(
        targetValue = if (isExpanded) 258.dp else 204.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "video_note_size"
    )

    val videoUrl = remember(message.mediaUrl, message.mediaUrls) {
        message.mediaUrl?.takeIf { it.isNotBlank() } ?: message.mediaUrls.firstOrNull().orEmpty()
    }
    val posterUrl = remember(message.thumbnailUrl, message.mediaThumbnailUrl) {
        message.mediaThumbnailUrl.ifBlank { message.thumbnailUrl.orEmpty() }
    }
    val durationMs = remember(message.mediaDurationMs, message.durationSec) {
        when {
            message.mediaDurationMs > 0L -> message.mediaDurationMs
            (message.durationSec ?: 0L) > 0L -> (message.durationSec ?: 0L) * 1000L
            else -> 0L
        }
    }

    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var isPausedByUser by remember { mutableStateOf(false) }
    var showCenterControl by remember { mutableStateOf(false) }
    var isSavingVideo by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val canAttachPlayer = isDecoderAllowed && videoUrl.isNotBlank() && (!dataSaver || isExpanded)

    LaunchedEffect(canAttachPlayer, videoUrl, isExpanded, textureViewRef) {
        val tv = textureViewRef ?: return@LaunchedEffect
        if (canAttachPlayer) {
            VideoNotePlayerPool.acquireAndBind(
                context = context,
                messageId = message.id,
                url = videoUrl,
                storageKey = message.storageKey,
                textureView = tv,
                playMutedAuto = !dataSaver,
                isExpanded = isExpanded
            )
            if (isExpanded) {
                isPausedByUser = false
                SoloMusicPlayer.setVoiceSpeechDucking(true)
            }
        }
    }

    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            SoloMusicPlayer.setVoiceSpeechDucking(false)
            showCenterControl = false
        } else {
            showCenterControl = true
            delay(1800L)
            if (!isPausedByUser) showCenterControl = false
        }
    }

    LaunchedEffect(isExpanded, canAttachPlayer, isPausedByUser) {
        if (!isExpanded || !canAttachPlayer) return@LaunchedEffect
        while (true) {
            val player = VideoNotePlayerPool.getPlayer(message.id)
            if (player != null && player.duration > 0L) {
                currentPosMs = player.currentPosition.coerceAtLeast(0L)
                progress = (currentPosMs.toFloat() / player.duration.toFloat()).coerceIn(0f, 1f)
            }
            delay(120L)
        }
    }

    DisposableEffect(message.id) {
        onDispose {
            if (isExpanded) {
                SoloMusicPlayer.setVoiceSpeechDucking(false)
            }
        }
    }

    Column(
        modifier = modifier.testTag("video_note_bubble_${message.id}"),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .size(bubbleSize)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onLongClick = { onLongPress() },
                    onClick = {
                        if (uploadFailed) {
                            onRetryUpload?.invoke()
                        } else if (!isExpanded) {
                            onToggleExpand()
                        } else {
                            val player = VideoNotePlayerPool.getPlayer(message.id)
                            if (player != null) {
                                if (player.isPlaying) {
                                    player.pause()
                                    isPausedByUser = true
                                    showCenterControl = true
                                } else {
                                    player.play()
                                    isPausedByUser = false
                                    showCenterControl = false
                                }
                            } else {
                                onToggleExpand()
                            }
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            // Circular video & poster frame
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF101318))
                    .border(
                        width = 2.dp,
                        color = if (isMine) accent.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape
                    )
            ) {
                if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = "Video note preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (canAttachPlayer) {
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                isOpaque = false
                                isClickable = false
                                isFocusable = false
                                setOnTouchListener { _, _ -> false }
                                textureViewRef = this
                            }
                        },
                        update = { tv ->
                            if (textureViewRef !== tv) textureViewRef = tv
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Upload progress overlay or Retry pill
                if (uploadProgress != null && uploadProgress in 0f..0.99f && !uploadFailed) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(44.dp)) {
                            val strokePx = 3.dp.toPx()
                            val inset = strokePx / 2f
                            val arcSize = Size(size.width - strokePx, size.height - strokePx)
                            drawArc(
                                color = Color.White.copy(alpha = 0.25f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokePx)
                            )
                            drawArc(
                                color = Color.White,
                                startAngle = -90f,
                                sweepAngle = 360f * uploadProgress.coerceIn(0f, 1f),
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                } else if (uploadFailed) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Retry video note upload",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = "Tap to retry",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }

                // Center Play/Pause glyph when expanded (auto-fading) or when paused/Data Saver
                androidx.compose.animation.AnimatedVisibility(
                    visible = (isExpanded && (showCenterControl || isPausedByUser)) ||
                        (!isExpanded && dataSaver && !uploadFailed && uploadProgress == null),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isExpanded && !isPausedByUser) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isExpanded && !isPausedByUser) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            // Playback ring when expanded
            if (isExpanded) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 3.dp.toPx()
                    val inset = strokePx / 2f
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }

            // Bottom-left duration & mute pill
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 10.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = if (isExpanded) "Sound on" else "Muted preview",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = VideoNoteConstants.formatTimer(if (isExpanded && currentPosMs > 0L) currentPosMs else durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White
                    )
                }
            }

            // Bottom-right Save to Gallery button when expanded
            if (isExpanded && videoUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 4.dp)
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .clickable(enabled = !isSavingVideo) {
                            isSavingVideo = true
                            scope.launch {
                                val res = LocalScreenRecorder.saveVideoNoteToGallery(
                                    context = context,
                                    sourceUrl = videoUrl,
                                    titleHint = "video_note"
                                )
                                isSavingVideo = false
                                res.onSuccess {
                                    Toast.makeText(context, "Saved to Movies/Morgan", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message?.takeIf { m -> m.isNotBlank() } ?: "Could not save video",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        .testTag("video_note_save_${message.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSavingVideo) {
                        NothingMatrixLoader(
                            sizeDp = 18.dp,
                            tokens = nothingTokensFor(true, MorganTheme.appearanceStudio.accentMode).copy(
                                dotMatrixActive = Color.White,
                                dotMatrixInactive = Color.White.copy(alpha = 0.25f)
                            )
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Save video note to gallery",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Timestamp + receipt ticks tucked cleanly outside bottom-right curve
        Box(modifier = Modifier.padding(top = 3.dp, end = 6.dp, start = 6.dp)) {
            timestampContent()
        }
    }
}

/**
 * Compact call-log timeline bubble (`MessageType.CALL_EVENT`) with one-tap Call Back action.
 */
@Composable
fun CallEventBubble(
    message: ChatMessage,
    isMine: Boolean,
    onCallBack: (isVideo: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val isVideo = message.callType.equals("video", ignoreCase = true)
    val stateUpper = message.callState.orEmpty().uppercase()
    val isMissed = stateUpper == "MISSED" || stateUpper == "DECLINED" || stateUpper == "BUSY"
    val badgeColor = if (isMissed) colors.danger else tokens.sageGreenTint

    Surface(
        modifier = modifier
            .clickable { onCallBack(isVideo) }
            .testTag("call_event_bubble_${message.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isMissed -> Icons.Filled.CallMissed
                        isMine -> Icons.Filled.CallMade
                        else -> Icons.Filled.CallReceived
                    },
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = message.previewSnippet(),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isMissed) badgeColor else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isVideo) "Tap to video call back" else "Tap to call back",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                contentDescription = if (isVideo) "Video call back" else "Voice call back",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
