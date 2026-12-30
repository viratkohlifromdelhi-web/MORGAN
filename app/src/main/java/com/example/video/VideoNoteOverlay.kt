package com.example.video

import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

/**
 * Telegram/WhatsApp-style circular live Video Note recording overlay rendered above the chat.
 *
 * - Consumes all pointer touches on its dimmed backdrop so underlying messages never scroll or click.
 * - Uses `PreviewView.ImplementationMode.COMPATIBLE` (`TextureView`) inside `CircleShape`.
 * - Displays a `4.5.dp` radial `Canvas` progress arc up to 60s, pulsing record dot, slide-left
 *   Cancel pill, and slide-up Lock (`🔒`) hands-free action bar (Flip, Torch, Pause/Resume, Delete, Send).
 */
@Composable
fun VideoNoteOverlay(
    state: VideoNoteSessionState,
    onPreviewReady: (PreviewView) -> Unit,
    onFlipCamera: () -> Unit,
    onToggleTorch: () -> Unit,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val pulseTransition = rememberInfiniteTransition(label = "video_note_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_dot_alpha"
    )

    AnimatedVisibility(
        visible = state.isActive,
        enter = fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.9f),
        exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.9f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .pointerInput(Unit) {
                    detectTapGestures { /* Swallow taps so underlying chat never reacts */ }
                }
                .testTag("video_note_overlay")
        ) {
            // Centered circular live camera viewfinder + radial progress arc + timer pill
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(256.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Radial 4.5.dp progress ring
                    val cancelColor = Color(0xFFEF4444)
                    val trackColor = Color.White.copy(alpha = 0.22f)
                    val ringBrush = if (state.isCancelArmed) {
                        Brush.sweepGradient(listOf(cancelColor, cancelColor))
                    } else {
                        Brush.sweepGradient(listOf(accent, Color(0xFFF5B041), accent))
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 4.5.dp.toPx()
                        val inset = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx)
                        )
                        drawArc(
                            brush = ringBrush,
                            startAngle = -90f,
                            sweepAngle = 360f * state.progressFraction,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }

                    // 236.dp circular TextureView camera feed
                    Box(
                        modifier = Modifier
                            .size(236.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF101318)),
                        contentAlignment = Alignment.Center
                    ) {
                        var isStreaming by remember(state.clientTempId) { mutableStateOf(false) }
                        var previewRef by remember(state.clientTempId) { mutableStateOf<PreviewView?>(null) }
                        DisposableEffect(previewRef) {
                            val pv = previewRef
                            val observer = androidx.lifecycle.Observer<PreviewView.StreamState> { stream ->
                                isStreaming = stream == PreviewView.StreamState.STREAMING
                            }
                            pv?.previewStreamState?.observeForever(observer)
                            onDispose {
                                pv?.previewStreamState?.removeObserver(observer)
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                    previewRef = this
                                    onPreviewReady(this)
                                }
                            },
                            update = { pv ->
                                if (previewRef !== pv) {
                                    previewRef = pv
                                    onPreviewReady(pv)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (!isStreaming) {
                            NothingMatrixLoader(
                                sizeDp = 30.dp,
                                tokens = nothingTokensFor(true, MorganTheme.appearanceStudio.accentMode).copy(
                                    dotMatrixActive = Color.White,
                                    dotMatrixInactive = Color.White.copy(alpha = 0.25f)
                                )
                            )
                        }
                        if (state.isCancelArmed) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(nothingTokensFor(true).nothingRed.copy(alpha = 0.30f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Release to cancel",
                                    tint = Color.White,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Tabular timer pill with pulsing red indicator
                val overlayTokens = nothingTokensFor(true, MorganTheme.appearanceStudio.accentMode)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = overlayTokens.surfaceGlass,
                    border = androidx.compose.foundation.BorderStroke(1.dp, overlayTokens.hairline),
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .graphicsLayer {
                                    alpha = if (state.phase == VideoNotePhase.PAUSED) 0.45f else dotAlpha
                                }
                                .clip(CircleShape)
                                .background(
                                    if (state.phase == VideoNotePhase.PAUSED) overlayTokens.nothingYellow else overlayTokens.nothingRed
                                )
                        )
                        Text(
                            text = "${VideoNoteConstants.formatTimer(state.elapsedMs)} / 01:00",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                                letterSpacing = 0.4.sp
                            ),
                            color = Color.White
                        )
                        if (state.phase == VideoNotePhase.PAUSED) {
                            Text(
                                text = "PAUSED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFFBBF24)
                            )
                        }
                    }
                }
            }

            // Bottom gesture hints OR hands-free locked control bar
            if (state.isLockedOrPaused) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("video_note_locked_bar"),
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xFF171C24).copy(alpha = 0.96f),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("video_note_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete video note",
                                tint = Color(0xFFF87171)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onFlipCamera,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_note_flip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Cameraswitch,
                                    contentDescription = "Flip camera",
                                    tint = Color.White
                                )
                            }

                            if (state.facing == VideoNoteFacing.BACK && state.hasTorchAvailable) {
                                IconButton(
                                    onClick = onToggleTorch,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("video_note_torch_button")
                                ) {
                                    Icon(
                                        imageVector = if (state.torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                        contentDescription = if (state.torchEnabled) "Turn torch off" else "Turn torch on",
                                        tint = if (state.torchEnabled) Color(0xFFFBBF24) else Color.White
                                    )
                                }
                            }

                            IconButton(
                                onClick = onTogglePause,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_note_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (state.phase == VideoNotePhase.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    contentDescription = if (state.phase == VideoNotePhase.PAUSED) "Resume recording" else "Pause recording",
                                    tint = Color.White
                                )
                            }
                        }

                        // Send CTA button
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .clickable(onClick = onSend)
                                .testTag("video_note_send_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = "Send video note",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            } else {
                // Slide-left cancel hint + slide-up lock badge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    // Slide up lock indicator
                    Surface(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset { IntOffset(0, (-124 + state.dragYdp.coerceAtLeast(-56f)).dp.roundToPx()) }
                            .border(
                                width = 1.dp,
                                color = if (state.isLockArmed) Color(0xFFF5B041) else Color.White.copy(alpha = 0.2f),
                                shape = CircleShape
                            ),
                        shape = CircleShape,
                        color = Color(0xFF171C24).copy(alpha = 0.9f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Slide up to lock hands-free",
                                tint = if (state.isLockArmed) Color(0xFFF5B041) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "↑ Lock",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    // Slide left to cancel pill
                    Surface(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(state.dragXdp.coerceAtLeast(-70f).dp.roundToPx(), 0) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (state.isCancelArmed) Color(0xFFDC2626) else Color(0xFF171C24).copy(alpha = 0.88f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isCancelArmed) "Release to cancel" else "Slide to cancel",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
