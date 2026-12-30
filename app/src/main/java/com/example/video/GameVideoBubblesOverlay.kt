package com.example.video

import android.content.Context
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.VoiceCallManager
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Immutable
data class GameVideoParticipantMeta(
    val uid: String,
    val displayName: String,
    val ringColor: Color = Color(0xFFF5B041),
    val agoraUid: Int = VoiceCallManager.toAgoraUid(uid)
)

private const val PREFS_BUBBLE_POS = "morgan_game_video_bubble_pos"
private const val MAX_VISIBLE_STREAMS = 4

/**
 * Draggable, edge-snapping circular Agora `TextureView` video bubble overlay for all 5 games.
 *
 * - Strictly opt-in: renders nothing when nobody has camera enabled.
 * - Caps visible streams at 4 (with a `"+N"` cycle chip for 5–6P rooms).
 * - Uses `LOW` dual-stream bitrate while resting at `80.dp` and promotes to `HIGH` while
 *   expanded at `148.dp`.
 * - Respects safe insets (`statusBars.union(displayCutout)` .. `navigationBars`) and persists
 *   preferred corner anchor per game key.
 */
@Composable
fun GameVideoBubblesOverlay(
    gameKey: String,
    participants: List<GameVideoParticipantMeta>,
    onToggleRemoteMute: ((uid: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val screenRecState by LocalScreenRecorder.state.collectAsStateWithLifecycle()
    val screenRecLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (data != null) {
            LocalScreenRecorder.startRecording(
                context = context,
                resultCode = res.resultCode,
                data = data,
                contextLabel = gameKey
            )
        }
    }

    val activeVideoList = remember(
        voiceState.isInVoice,
        voiceState.isLocalVideoEnabled,
        voiceState.localFirebaseUid,
        voiceState.localAgoraUid,
        voiceState.remoteVideoEnabledUids,
        participants
    ) {
        if (!voiceState.isInVoice) return@remember emptyList()
        val byAgora = participants.associateBy { it.agoraUid }
        buildList {
            if (voiceState.isLocalVideoEnabled) {
                val localMeta = participants.firstOrNull { it.uid == voiceState.localFirebaseUid }
                    ?: GameVideoParticipantMeta(
                        uid = voiceState.localFirebaseUid.orEmpty(),
                        displayName = "You",
                        ringColor = Color(0xFFF5B041),
                        agoraUid = voiceState.localAgoraUid
                    )
                add(localMeta to true)
            }
            voiceState.remoteVideoEnabledUids.sorted().forEach { remoteUid ->
                val meta = byAgora[remoteUid] ?: GameVideoParticipantMeta(
                    uid = remoteUid.toString(),
                    displayName = "Player",
                    ringColor = Color(0xFF38BDF8),
                    agoraUid = remoteUid
                )
                add(meta to false)
            }
        }
    }

    if (activeVideoList.isEmpty() && !screenRecState.isRecording) return

    val chipBg = if (colors.isDark) Color(0xFF14181F).copy(alpha = 0.92f) else colors.surface.copy(alpha = 0.96f)
    val chipFg = if (colors.isDark) Color.White else colors.textPrimary
    val chipBorder = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.hairline

    val remoteCamCount = activeVideoList.count { !it.second }
    var expandedAgoraUid by remember { mutableStateOf<Int?>(null) }
    var pinnedAgoraUid by remember { mutableStateOf<Int?>(null) }
    var pageOffset by remember { mutableIntStateOf(0) }

    LaunchedEffect(expandedAgoraUid, activeVideoList) {
        activeVideoList.forEach { (meta, isLocal) ->
            if (!isLocal) {
                VoiceCallManager.setRemoteVideoStreamType(
                    agoraUid = meta.agoraUid,
                    highQuality = meta.agoraUid == expandedAgoraUid
                )
            }
        }
    }

    // Read persisted edge/top-bottom anchor
    val prefs = remember(context) { context.getSharedPreferences(PREFS_BUBBLE_POS, Context.MODE_PRIVATE) }
    var snappedRight by remember(gameKey) { mutableStateOf(prefs.getBoolean("${gameKey}_right", true)) }
    var verticalFraction by remember(gameKey) { mutableFloatStateOf(prefs.getFloat("${gameKey}_y", 0.24f)) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val baseTopInsetPx = WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(density) + with(density) { 58.dp.toPx() }
    val showHiddenChip = voiceState.hideAllRemoteVideo && remoteCamCount > 0
    val topInsetPx = baseTopInsetPx + if (screenRecState.isRecording || showHiddenChip) with(density) { 44.dp.toPx() } else 0f
    val bottomInsetPx = WindowInsets.navigationBars.getBottom(density) + with(density) { 96.dp.toPx() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Compact live REC pill while recording full-screen gameplay/call video
        if (screenRecState.isRecording) {
            val sec = (screenRecState.elapsedMs / 1000L).coerceAtLeast(0L)
            val recText = "%02d:%02d".format(sec / 60L, sec % 60L)
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = with(density) { baseTopInsetPx.toDp() }, start = 12.dp)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 34.dp)
                    .clickable { LocalScreenRecorder.stopRecording(context) }
                    .testTag("game_screen_rec_pill"),
                shape = RoundedCornerShape(999.dp),
                color = com.example.ui.theme.NothingDarkTokens.nothingRed.copy(alpha = 0.94f),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.StopCircle,
                        contentDescription = "Stop recording and save",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "REC $recText",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White
                    )
                }
            }
        }

        if (activeVideoList.isEmpty()) return@BoxWithConstraints

        // When Data Saver / Hide All Video is active, show compact recovery chip
        if (showHiddenChip) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = with(density) { baseTopInsetPx.toDp() }, end = 12.dp)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 34.dp)
                    .clickable { VoiceCallManager.setHideAllRemoteVideo(false) }
                    .testTag("game_video_hidden_chip"),
                shape = RoundedCornerShape(999.dp),
                color = chipBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, chipBorder),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VideocamOff,
                        contentDescription = null,
                        tint = if (colors.isDark) Color(0xFFF5B041) else colors.accentGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Video Hidden ($remoteCamCount cam) • Show",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = chipFg
                    )
                }
            }
        }

        val ordered = remember(activeVideoList, pinnedAgoraUid, pageOffset) {
            val base = if (pinnedAgoraUid != null) {
                val pinned = activeVideoList.firstOrNull { it.first.agoraUid == pinnedAgoraUid }
                if (pinned != null) listOf(pinned) + activeVideoList.filterNot { it.first.agoraUid == pinnedAgoraUid }
                else activeVideoList
            } else {
                activeVideoList
            }
            if (base.size <= MAX_VISIBLE_STREAMS) base
            else {
                val start = pageOffset % base.size
                (0 until MAX_VISIBLE_STREAMS).map { i -> base[(start + i) % base.size] }
            }
        }
        val extraCount = (activeVideoList.size - MAX_VISIBLE_STREAMS).coerceAtLeast(0)

        val defaultBubblePx = with(density) { 96.dp.toPx() }
        var bubbleColWidthPx by remember { mutableIntStateOf(defaultBubblePx.roundToInt()) }
        var bubbleColHeightPx by remember { mutableIntStateOf(defaultBubblePx.roundToInt()) }
        val measuredW = bubbleColWidthPx.toFloat().coerceAtLeast(defaultBubblePx)
        val measuredH = bubbleColHeightPx.toFloat().coerceAtLeast(defaultBubblePx)

        val edgeMarginPx = with(density) { 10.dp.toPx() }
        val maxAllowedX = (maxW - measuredW - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val maxAllowedY = (maxH - bottomInsetPx - measuredH).coerceAtLeast(topInsetPx)
        val usableH = (maxAllowedY - topInsetPx).coerceAtLeast(1f)

        val baseX = if (snappedRight) maxAllowedX else edgeMarginPx
        val baseY = (topInsetPx + usableH * verticalFraction.coerceIn(0f, 1f)).coerceIn(topInsetPx, maxAllowedY)

        val targetX = if (isDragging) (baseX + dragOffsetX).coerceIn(edgeMarginPx, maxAllowedX) else baseX
        val targetY = if (isDragging) (baseY + dragOffsetY).coerceIn(topInsetPx, maxAllowedY) else baseY

        val animatedX by animateFloatAsState(
            targetValue = targetX,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
            label = "bubble_snap_x"
        )
        val animatedY by animateFloatAsState(
            targetValue = targetY,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
            label = "bubble_snap_y"
        )

        Column(
            modifier = Modifier
                .offset { IntOffset(animatedX.roundToInt(), animatedY.roundToInt()) }
                .onSizeChanged { size ->
                    bubbleColWidthPx = size.width
                    bubbleColHeightPx = size.height
                }
                .pointerInput(gameKey, maxW, maxH, maxAllowedY) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                        },
                        onDragEnd = {
                            val finalX = baseX + dragOffsetX
                            val finalY = baseY + dragOffsetY
                            snappedRight = (finalX + measuredW * 0.5f) >= maxW / 2f
                            verticalFraction = ((finalY - topInsetPx) / usableH).coerceIn(0f, 1f)
                            prefs.edit()
                                .putBoolean("${gameKey}_right", snappedRight)
                                .putFloat("${gameKey}_y", verticalFraction)
                                .apply()
                            isDragging = false
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                        },
                        onDragCancel = {
                            isDragging = false
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetX += dragAmount.x
                            dragOffsetY += dragAmount.y
                        }
                    )
                },
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = if (snappedRight) Alignment.End else Alignment.Start
        ) {
            ordered.forEach { (meta, isLocal) ->
                if (!isLocal && voiceState.hideAllRemoteVideo) return@forEach
                val isExpanded = expandedAgoraUid == meta.agoraUid
                val isSpeaking = meta.agoraUid in voiceState.speakingAgoraUids
                SingleGameVideoBubble(
                    meta = meta,
                    isLocal = isLocal,
                    isExpanded = isExpanded,
                    isSpeaking = isSpeaking,
                    actionBarBg = chipBg,
                    actionBarFg = chipFg,
                    actionBarBorder = chipBorder,
                    dangerTint = colors.danger,
                    onTap = {
                        expandedAgoraUid = if (isExpanded) null else meta.agoraUid
                    },
                    onFlip = { VoiceCallManager.switchCamera() },
                    onCamOff = {
                        scope.launch { VoiceCallManager.setLocalCameraEnabled(false) }
                    },
                    onMutePeer = { onToggleRemoteMute?.invoke(meta.uid) },
                    onPin = {
                        pinnedAgoraUid = if (pinnedAgoraUid == meta.agoraUid) null else meta.agoraUid
                    },
                    isScreenRecording = screenRecState.isRecording,
                    onToggleRecordVideo = {
                        if (screenRecState.isRecording) {
                            LocalScreenRecorder.stopRecording(context)
                        } else {
                            LocalScreenRecorder.createCaptureIntent(context)?.let { intent ->
                                screenRecLauncher.launch(intent)
                            }
                        }
                    }
                )
            }

            if (extraCount > 0) {
                Surface(
                    modifier = Modifier
                        .clickable { pageOffset = (pageOffset + 1) % activeVideoList.size }
                        .testTag("game_video_cycle_chip"),
                    shape = RoundedCornerShape(999.dp),
                    color = chipBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, chipBorder),
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = "+$extraCount cam",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = chipFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleGameVideoBubble(
    meta: GameVideoParticipantMeta,
    isLocal: Boolean,
    isExpanded: Boolean,
    isSpeaking: Boolean,
    actionBarBg: Color,
    actionBarFg: Color,
    actionBarBorder: Color,
    dangerTint: Color,
    onTap: () -> Unit,
    onFlip: () -> Unit,
    onCamOff: () -> Unit,
    onMutePeer: () -> Unit,
    onPin: () -> Unit,
    isScreenRecording: Boolean,
    onToggleRecordVideo: () -> Unit
) {
    val sizeDp by animateDpAsState(
        targetValue = if (isExpanded) 148.dp else 80.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "game_bubble_size"
    )
    val haloColor = if (isSpeaking) Color(0xFF22C55E) else meta.ringColor

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(sizeDp)
                .shadow(elevation = if (isSpeaking) 12.dp else 6.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(Color(0xFF101318))
                .border(
                    width = if (isSpeaking) 3.5.dp else 2.5.dp,
                    color = haloColor,
                    shape = CircleShape
                )
                .clickable(onClick = onTap)
                .testTag("game_video_bubble_${meta.uid}")
        ) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = true
                        isClickable = false
                        isFocusable = false
                        setOnTouchListener { _, _ -> false }
                        if (isLocal) VoiceCallManager.bindLocalVideoView(this)
                        else VoiceCallManager.bindRemoteVideoView(meta.agoraUid, this)
                    }
                },
                update = { tv ->
                    if (isLocal) VoiceCallManager.bindLocalVideoView(tv)
                    else VoiceCallManager.bindRemoteVideoView(meta.agoraUid, tv)
                },
                modifier = Modifier.fillMaxSize()
            )

            DisposableEffect(meta.agoraUid, isLocal) {
                onDispose {
                    if (isLocal) VoiceCallManager.bindLocalVideoView(null)
                    else VoiceCallManager.bindRemoteVideoView(meta.agoraUid, null)
                }
            }

            // Tiny corner name badge
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.62f)
            ) {
                Text(
                    text = if (isLocal) "You" else meta.displayName.substringBefore(" ").take(8),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        // Quick action pill bar when expanded
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                modifier = Modifier.padding(top = 4.dp),
                shape = RoundedCornerShape(999.dp),
                color = actionBarBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, actionBarBorder),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (isLocal) {
                        MiniBubbleAction(Icons.Filled.Cameraswitch, "Flip camera", onFlip, tint = actionBarFg)
                        MiniBubbleAction(Icons.Filled.VideocamOff, "Turn camera off", onCamOff, tint = dangerTint)
                    } else {
                        MiniBubbleAction(Icons.Filled.MicOff, "Mute player", onMutePeer, tint = actionBarFg)
                        MiniBubbleAction(Icons.Filled.PushPin, "Pin video", onPin, tint = actionBarFg)
                    }
                    MiniBubbleAction(
                        icon = if (isScreenRecording) Icons.Rounded.StopCircle else Icons.Rounded.FiberManualRecord,
                        description = if (isScreenRecording) "Stop recording" else "Record full screen video",
                        onClick = onToggleRecordVideo,
                        tint = dangerTint
                    )
                    MiniBubbleAction(Icons.Filled.CloseFullscreen, "Shrink bubble", onTap, tint = actionBarFg)
                }
            }
        }
    }
}

@Composable
private fun MiniBubbleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = Color.White
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}
