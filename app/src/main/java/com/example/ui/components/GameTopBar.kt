package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import kotlinx.coroutines.launch
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.scale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.FeedbackManager
import com.example.data.RoomDjState
import com.example.data.SoloMusicPlayer
import com.example.data.VoiceCallManager
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import com.example.video.LocalScreenRecorder

@Immutable
data class GameOverflowAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color? = null,
    val trailingText: String? = null,
    val onClick: () -> Unit
)

/**
 * Unified, clutter-free 48.dp notch-safe top bar shared across Ludo, Snakes & Ladders,
 * Chess, Dots & Boxes, and Strike Pitch.
 *
 * Game-mode badge pills (`LUDO · 3P`, `SNAKES · NP`, `CHESS`, `DOTS`, `PITCH`) are moved out
 * of the main top bar into a lightweight header inside the `⋮` overflow menu so the entire
 * center `weight(1f)` span is dedicated to the expanded Voice & Audio / Room DJ dock:
 * - Left: `40.dp` circular Back (`←`) button.
 * - Center (`weight(1f)`): Expanded [GameAudioTopPill] (`40.dp` height, `RoundedCornerShape(20.dp)`).
 * - Right: `40.dp` circular Room Chat (`💬` with unread dot) + `40.dp` circular Overflow (`⋮`).
 */
@Composable
fun GameTopBar(
    titleLabel: String,
    voiceChannelId: String?,
    voicePlayers: List<GameVoicePlayer>,
    isSoloMode: Boolean,
    roomDjState: RoomDjState?,
    djPalette: RoomDjPalette,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    unreadChatCount: Int = 0,
    isAnyoneTypingInChat: Boolean = false,
    inChatCount: Int = 0,
    onBack: () -> Unit,
    onJoinVoice: () -> Unit,
    onOpenVoiceSheet: () -> Unit,
    onOpenRoomDj: () -> Unit,
    onOpenChat: (() -> Unit)? = null,
    onOpenTheme: (() -> Unit)? = null,
    onToggleSound: () -> Unit,
    onToggleHaptics: () -> Unit,
    extraOverflowActions: List<GameOverflowAction> = emptyList(),
    onLeaveMatch: () -> Unit = onBack,
    onLeaveVoice: () -> Unit = { VoiceCallManager.leaveChannel() },
    applyCutoutPadding: Boolean = true,
    isOnDarkSurface: Boolean = MorganTheme.colors.isDark,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    var overflowExpanded by remember { mutableStateOf(false) }

    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDj by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val soloState by SoloMusicPlayer.state.collectAsStateWithLifecycle()
    val canUseVoice = !isSoloMode && voiceChannelId != null
    val isInVoice = canUseVoice && voiceState.isInChannel(voiceChannelId)
    val isVoiceConnecting = canUseVoice && voiceState.isVoiceConnecting && voiceState.activeChannelId == VoiceCallManager.sanitizeChannelId(voiceChannelId)
    val liveVoiceCount = (1 + voiceState.remoteAgoraUids.size).coerceAtLeast(1)
    val isLocalVoiceDj = isInVoice && localDj.isBroadcasting && localDj.activeTrack != null
    val isRemoteVoiceDj = isInVoice && !isLocalVoiceDj && roomDjState != null && roomDjState.isActive
    val isSoloMusicActive = !isLocalVoiceDj && !isRemoteVoiceDj && soloState.isActive && soloState.activeTrack != null
    val isMusicActive = isLocalVoiceDj || isRemoteVoiceDj || isSoloMusicActive

    val isNothing = colors.isNothing
    val nothingTokens = nothingTokensFor(isOnDarkSurface)
    val matchesThemePolarity = isOnDarkSurface == colors.isDark
    val barFg = when {
        isNothing -> nothingTokens.inkPrimary
        matchesThemePolarity -> colors.textPrimary
        isOnDarkSurface -> nothingTokensFor(true).inkPrimary
        else -> nothingTokensFor(false).inkPrimary
    }
    val surfacePill = when {
        isNothing -> nothingTokens.surfaceGlass
        matchesThemePolarity -> colors.surfaceElevated.copy(alpha = if (isOnDarkSurface) 0.72f else 0.88f)
        isOnDarkSurface -> nothingTokensFor(true).surfaceGlass
        else -> nothingTokensFor(false).surfaceGlass
    }
    val borderPill = when {
        isNothing -> nothingTokens.hairline
        matchesThemePolarity -> colors.hairline.copy(alpha = if (isOnDarkSurface) 0.65f else 0.75f)
        isOnDarkSurface -> nothingTokensFor(true).hairline
        else -> nothingTokensFor(false).hairline
    }
    val cutoutColor = when {
        isNothing -> nothingTokens.bgBase
        matchesThemePolarity -> colors.canvas
        isOnDarkSurface -> nothingTokensFor(true).bgBase
        else -> nothingTokensFor(false).bgBase
    }
    val menuBg = if (isNothing) nothingTokens.surfaceGlass.copy(alpha = 0.96f) else colors.surfaceElevated
    val menuBorder = if (isNothing) nothingTokens.hairline else colors.hairline.copy(alpha = 0.6f)
    val emeraldTint = if (isNothing) nothingTokens.monoSuccess else if (matchesThemePolarity) colors.success else if (isOnDarkSurface) Color(0xFF34D399) else Color(0xFF047857)
    val skyTint = if (isNothing) nothingTokens.inkPrimary else if (matchesThemePolarity) colors.secondary else if (isOnDarkSurface) Color(0xFF38BDF8) else Color(0xFF0369A1)
    val errorTint = if (isNothing) nothingTokens.nothingRed else if (matchesThemePolarity) colors.danger else if (isOnDarkSurface) Color(0xFFF87171) else Color(0xFFB91C1C)
    val unreadBadgeTint = if (isNothing) nothingTokens.nothingRed else if (matchesThemePolarity) colors.accentGold else if (isOnDarkSurface) Color(0xFFF97316) else Color(0xFFC2410C)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyCutoutPadding) Modifier.safeCutoutTopPadding(extraTop = 8.dp) else Modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp)
            .testTag("unified_game_top_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // 1. Left: 40.dp circular Back button inside 48.dp accessible touch target
        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onBack()
            },
            modifier = Modifier.testTag("game_top_bar_back")
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(40.dp)
                    .clip(CircleShape)
                    .background(surfacePill)
                    .border(0.8.dp, borderPill, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = barFg,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // 2. Center (weight(1f)): Expanded Voice & Audio / Room DJ Playback Dock
        GameAudioTopPill(
            isSoloMode = isSoloMode,
            voiceChannelId = voiceChannelId,
            voicePlayers = voicePlayers,
            roomDjState = roomDjState,
            djPalette = djPalette,
            surfacePill = surfacePill,
            onJoinVoice = onJoinVoice,
            onOpenVoiceSheet = onOpenVoiceSheet,
            onOpenRoomDj = onOpenRoomDj,
            isOnDarkSurface = isOnDarkSurface,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
        )

        // 3. Right: 40.dp circular Chat button + crisp unread count pill, presence dot, and non-overflowing typing dots
        if (onOpenChat != null) {
            val chatRingColor = emeraldTint
            val hasActiveChatState = unreadChatCount > 0 || isAnyoneTypingInChat || inChatCount > 0
            val typingPulsePhase = if (isAnyoneTypingInChat) {
                val pulse = rememberInfiniteTransition(label = "top_bar_chat_typing_pulse")
                val p by pulse.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 720, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "top_bar_chat_typing_phase"
                )
                p
            } else {
                0f
            }
            val typingBorderAlpha = if (isAnyoneTypingInChat) {
                0.55f + 0.45f * kotlin.math.sin(typingPulsePhase * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
            } else {
                0.52f
            }
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onOpenChat()
                },
                modifier = Modifier.testTag("game_top_bar_chat")
            ) {
                Box(
                    modifier = Modifier.requiredSize(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = surfacePill,
                        border = BorderStroke(
                            width = if (isAnyoneTypingInChat) 1.5.dp else if (inChatCount > 0) 1.2.dp else 0.8.dp,
                            color = when {
                                isAnyoneTypingInChat -> chatRingColor.copy(alpha = typingBorderAlpha.coerceIn(0f, 1f))
                                inChatCount > 0 -> chatRingColor.copy(alpha = 0.60f)
                                else -> borderPill
                            }
                        ),
                        modifier = Modifier.requiredSize(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (hasActiveChatState) {
                                    Icons.Rounded.ChatBubble
                                } else {
                                    Icons.Rounded.ChatBubbleOutline
                                },
                                contentDescription = when {
                                    unreadChatCount > 0 && isAnyoneTypingInChat ->
                                        "Open Room Chat, $unreadChatCount unread, someone is typing"
                                    unreadChatCount > 0 -> "Open Room Chat, $unreadChatCount unread"
                                    isAnyoneTypingInChat -> "Open Room Chat, someone is typing"
                                    inChatCount > 0 -> "Open Room Chat, $inChatCount in chat"
                                    else -> "Open Room Chat"
                                },
                                tint = when {
                                    isAnyoneTypingInChat -> chatRingColor
                                    else -> barFg
                                },
                                modifier = Modifier
                                    .size(18.dp)
                                    .then(if (isAnyoneTypingInChat) Modifier.offset(y = (-2).dp) else Modifier)
                            )
                        }
                    }

                    if (unreadChatCount > 0) {
                        val unreadLabel = if (unreadChatCount > 9) "9+" else unreadChatCount.toString()
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .heightIn(min = 16.dp)
                                .widthIn(min = 16.dp)
                                .clip(CircleShape)
                                .background(unreadBadgeTint)
                                .border(1.5.dp, cutoutColor, CircleShape)
                                .padding(horizontal = if (unreadChatCount > 9) 4.dp else 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = unreadLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 10.sp
                                ).withTabularDigits(),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else if (inChatCount > 0 && !isAnyoneTypingInChat) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-1).dp, y = 1.dp)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(chatRingColor)
                                .border(1.5.dp, cutoutColor, CircleShape)
                                .testTag("game_top_bar_chat_in_chat_dot")
                        )
                    }

                    if (isAnyoneTypingInChat) {
                        if (isNothing) {
                            NothingMiniTypingPip(
                                color = nothingTokens.nothingRed,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 2.dp, y = (-2).dp)
                                    .testTag("game_top_bar_chat_typing_dot")
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 1.dp)
                                    .clip(CircleShape)
                                    .background(cutoutColor.copy(alpha = 0.94f))
                                    .border(1.dp, chatRingColor.copy(alpha = typingBorderAlpha.coerceIn(0f, 1f)), CircleShape)
                                    .padding(horizontal = 4.5.dp, vertical = 2.5.dp)
                                    .testTag("game_top_bar_chat_typing_dot"),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(3) { idx ->
                                    val shifted = ((typingPulsePhase + idx * 0.22f) % 1f)
                                    val dotScale = 0.72f + 0.36f * kotlin.math.sin(shifted * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                    val dotAlpha = 0.45f + 0.55f * kotlin.math.sin(shifted * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .size(3.5.dp)
                                            .graphicsLayer {
                                                scaleX = dotScale
                                                scaleY = dotScale
                                                alpha = dotAlpha
                                            }
                                            .clip(CircleShape)
                                            .background(chatRingColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Right: 40.dp circular Overflow menu (`⋮`) inside 48.dp touch target
        val topBarContext = LocalContext.current
        val screenRecState by LocalScreenRecorder.state.collectAsStateWithLifecycle()
        val screenRecLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
        ) { res ->
            val data = res.data
            if (data != null) {
                LocalScreenRecorder.startRecording(
                    context = topBarContext,
                    resultCode = res.resultCode,
                    data = data,
                    contextLabel = titleLabel.ifBlank { "game" }
                )
            }
        }
        val videoRecLabel = remember(screenRecState.elapsedMs) {
            val totalSec = (screenRecState.elapsedMs / 1000L).coerceAtLeast(0L)
            "%02d:%02d".format(totalSec / 60L, totalSec % 60L)
        }
        var recElapsedSec by remember { mutableLongStateOf(0L) }
        LaunchedEffect(voiceState.isRecordingCall, voiceState.recordingStartedAtMs) {
            if (!voiceState.isRecordingCall || voiceState.recordingStartedAtMs <= 0L) {
                recElapsedSec = 0L
                return@LaunchedEffect
            }
            while (voiceState.isRecordingCall) {
                recElapsedSec = ((System.currentTimeMillis() - voiceState.recordingStartedAtMs) / 1000L).coerceAtLeast(0L)
                kotlinx.coroutines.delay(500L)
            }
        }
        val recLabel = remember(recElapsedSec) {
            val mins = recElapsedSec / 60L
            val secs = recElapsedSec % 60L
            "%02d:%02d".format(mins, secs)
        }
        val gameRecSession by com.example.audio.GameAudioRecorder.sessionState.collectAsStateWithLifecycle()
        var gameRecElapsedSec by remember { mutableLongStateOf(0L) }
        LaunchedEffect(gameRecSession.isRecording, gameRecSession.isPaused, gameRecSession.startedAtMs) {
            if (!gameRecSession.isRecording) {
                gameRecElapsedSec = 0L
                return@LaunchedEffect
            }
            while (gameRecSession.isRecording) {
                gameRecElapsedSec = (com.example.audio.GameAudioRecorder.currentElapsedMs() / 1000L).coerceAtLeast(0L)
                kotlinx.coroutines.delay(500L)
            }
        }
        val activeRecLabel = remember(gameRecSession.isRecording, gameRecElapsedSec, recLabel) {
            if (gameRecSession.isRecording) {
                "%02d:%02d".format(gameRecElapsedSec / 60L, gameRecElapsedSec % 60L)
            } else {
                recLabel
            }
        }
        val pendingSavedRec by com.example.audio.GameAudioRecorder.pendingSave.collectAsStateWithLifecycle()
        val isAnyRecording = gameRecSession.isRecording || voiceState.isRecordingCall || screenRecState.isRecording
        if (gameRecSession.isRecording) {
            com.example.audio.RecordingLivePill(
                onStopClick = { com.example.audio.GameAudioRecorder.stopAndStage(topBarContext) },
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        pendingSavedRec?.let { pending ->
            val currentAuthUser = remember {
                com.example.data.FirebaseProvider.getAuth().getOrNull()?.currentUser
            }
            com.example.audio.SaveRecordingSheet(
                pending = pending,
                recorderUsername = currentAuthUser?.displayName?.ifBlank { "member" } ?: "member",
                recorderPhotoUrl = currentAuthUser?.photoUrl?.toString().orEmpty(),
                onSavedToVault = {
                    android.widget.Toast.makeText(
                        topBarContext,
                        "Saved recording to Music Vault",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                onDiscard = {
                    com.example.audio.GameAudioRecorder.dismissPendingSave(deleteFile = true)
                }
            )
        }
        Box {
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    overflowExpanded = true
                },
                modifier = Modifier.testTag("game_top_bar_overflow")
            ) {
                Box(
                    modifier = Modifier
                        .requiredSize(40.dp)
                        .clip(CircleShape)
                        .background(surfacePill)
                        .border(0.8.dp, borderPill, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = when {
                            screenRecState.isRecording -> "Game menu (Video recording $videoRecLabel)"
                            gameRecSession.isRecording -> "Game menu (Audio recording $activeRecLabel)"
                            voiceState.isRecordingCall -> "Game menu (Recording $recLabel)"
                            else -> "Game menu"
                        },
                        tint = barFg,
                        modifier = Modifier.size(19.dp)
                    )
                    if (isAnyRecording) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(errorTint)
                                .testTag("game_top_bar_recording_dot")
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = { overflowExpanded = false },
                containerColor = menuBg,
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(0.9.dp, menuBorder),
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 248.dp)
                    .testTag("game_top_bar_overflow_menu")
            ) {
                // Retain match mode / player count cleanly as a lightweight menu header
                if (titleLabel.isNotBlank()) {
                    Text(
                        text = titleLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.7.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("game_overflow_mode_header")
                    )
                    HorizontalDivider(
                        thickness = 0.7.dp,
                        color = menuBorder.copy(alpha = 0.7f),
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                // Always-available single-line Voice Chat toggle right at the top of the overflow menu
                if (canUseVoice) {
                    val toggleVoiceAction: () -> Unit = {
                        if (!isVoiceConnecting) {
                            overflowExpanded = false
                            FeedbackManager.playUiTap()
                            if (isInVoice) {
                                onLeaveVoice()
                            } else {
                                onJoinVoice()
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(enabled = !isVoiceConnecting, onClick = toggleVoiceAction)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("game_overflow_voice_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isVoiceConnecting) {
                                NothingMatrixLoader(
                                    sizeDp = 16.dp,
                                    tokens = nothingTokens.copy(
                                        dotMatrixActive = emeraldTint,
                                        dotMatrixInactive = emeraldTint.copy(alpha = 0.25f)
                                    )
                                )
                            } else {
                                Icon(
                                    imageVector = if (isInVoice) Icons.Rounded.Mic else Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = if (isInVoice) emeraldTint else colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Text(
                            text = if (isInVoice) "Voice ($liveVoiceCount)" else "Voice Chat",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = if (isInVoice) emeraldTint else colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        NothingToggleSwitch(
                            checked = isInVoice,
                            onCheckedChange = { toggleVoiceAction() },
                            enabled = !isVoiceConnecting,
                            useRedAccent = isNothing,
                            modifier = Modifier
                                .scale(0.82f)
                                .testTag("game_overflow_voice_switch")
                        )
                    }

                    if (isInVoice) {
                        val camScope = androidx.compose.runtime.rememberCoroutineScope()
                        val camCtx = androidx.compose.ui.platform.LocalContext.current
                        val camLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                        ) { granted ->
                            if (granted) {
                                camScope.launch {
                                    VoiceCallManager.setLocalCameraEnabled(
                                        enabled = true,
                                        profile = com.example.data.VideoEncoderProfile.GAME_BUBBLE
                                    )
                                }
                            }
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (voiceState.isLocalVideoEnabled) "Turn Camera Off" else "Turn Camera On",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = if (voiceState.isLocalVideoEnabled) emeraldTint else colors.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (voiceState.isLocalVideoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                    contentDescription = null,
                                    tint = if (voiceState.isLocalVideoEnabled) emeraldTint else colors.textPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                if (voiceState.isLocalVideoEnabled) {
                                    camScope.launch { VoiceCallManager.setLocalCameraEnabled(false) }
                                } else {
                                    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                        camCtx,
                                        android.Manifest.permission.CAMERA
                                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        camScope.launch {
                                            VoiceCallManager.setLocalCameraEnabled(
                                                enabled = true,
                                                profile = com.example.data.VideoEncoderProfile.GAME_BUBBLE
                                            )
                                        }
                                    } else {
                                        camLauncher.launch(android.Manifest.permission.CAMERA)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("game_overflow_camera_toggle")
                        )
                        if (voiceState.remoteVideoEnabledUids.isNotEmpty() || voiceState.hideAllRemoteVideo) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (voiceState.hideAllRemoteVideo) "Show Video" else "Hide Video",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.VideocamOff,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    FeedbackManager.playUiTap()
                                    VoiceCallManager.setHideAllRemoteVideo(!voiceState.hideAllRemoteVideo)
                                },
                                modifier = Modifier.testTag("game_overflow_hide_video")
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = when {
                                        voiceState.isHostMutedMe -> "Mic Locked by Host"
                                        voiceState.isMuted -> "Unmute Mic"
                                        else -> "Mute Mic"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = if (voiceState.isMuted || voiceState.isHostMutedMe) errorTint else colors.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = when {
                                        voiceState.isHostMutedMe -> Icons.Rounded.Lock
                                        voiceState.isMuted -> Icons.Rounded.MicOff
                                        else -> Icons.Rounded.Mic
                                    },
                                    contentDescription = null,
                                    tint = if (voiceState.isMuted || voiceState.isHostMutedMe) errorTint else emeraldTint,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                if (voiceState.isHostMutedMe) {
                                    onOpenVoiceSheet()
                                } else {
                                    VoiceCallManager.toggleMute()
                                }
                            },
                            modifier = Modifier.testTag("game_overflow_voice_mute")
                        )

                        val isGameRecActive = gameRecSession.isRecording || voiceState.isRecordingCall
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isGameRecActive) "Stop Recording ($activeRecLabel)" else "Record Game Audio",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = if (isGameRecActive) errorTint else colors.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isGameRecActive) Icons.Rounded.StopCircle else Icons.Rounded.FiberManualRecord,
                                    contentDescription = null,
                                    tint = errorTint,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                if (gameRecSession.isRecording) {
                                    com.example.audio.GameAudioRecorder.stopAndStage(topBarContext)
                                } else if (voiceState.isRecordingCall) {
                                    VoiceCallManager.stopCallRecording(exportToMediaStore = true)
                                } else {
                                    val recMode = if (voiceState.isInVoice) {
                                        com.example.audio.RecordingCaptureMode.CHANNEL_MIX
                                    } else {
                                        com.example.audio.RecordingCaptureMode.MIC_ONLY
                                    }
                                    com.example.audio.GameAudioRecorder.startRecording(
                                        context = topBarContext,
                                        mode = recMode,
                                        quality = com.example.audio.RecordingQualityPreset.HQ_AAC_256,
                                        roomId = voiceState.activeChannelId.orEmpty(),
                                        roomCode = voiceState.activeContextLabel,
                                        gameType = voiceState.activeContextLabel.ifBlank { "GAME" }
                                    )
                                }
                            },
                            modifier = Modifier.testTag("game_overflow_record_call")
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Voice Controls",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = skyTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                onOpenVoiceSheet()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("game_overflow_voice_controls")
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.7.dp,
                        color = menuBorder.copy(alpha = 0.7f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }

                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (screenRecState.isRecording) {
                                "Stop Rec ($videoRecLabel)"
                            } else {
                                "Record Video"
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = if (screenRecState.isRecording) errorTint else colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (screenRecState.isRecording) Icons.Rounded.StopCircle else Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = if (screenRecState.isRecording) errorTint else skyTint,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        if (screenRecState.isRecording) {
                            LocalScreenRecorder.stopRecording(topBarContext)
                        } else {
                            LocalScreenRecorder.createCaptureIntent(topBarContext)?.let { intent ->
                                screenRecLauncher.launch(intent)
                            }
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("game_overflow_record_video")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Room DJ",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = djPalette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        onOpenRoomDj()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("game_overflow_room_dj")
                )

                if (onOpenTheme != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Board Theme",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = colors.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = skyTint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            FeedbackManager.playUiTap()
                            onOpenTheme()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("game_overflow_theme")
                    )
                }

                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (soundEnabled) "Sound FX · On" else "Sound FX · Off",
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = if (soundEnabled) emeraldTint else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        onToggleSound()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("game_overflow_sound")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (hapticsEnabled) "Haptics · On" else "Haptics · Off",
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = if (hapticsEnabled) emeraldTint else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        onToggleHaptics()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("game_overflow_haptics")
                )

                extraOverflowActions.forEach { action ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = action.label,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = action.tint ?: colors.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (!action.trailingText.isNullOrBlank()) {
                                    Text(
                                        text = action.trailingText,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = action.tint ?: colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            FeedbackManager.playUiTap()
                            action.onClick()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("game_overflow_${action.id}")
                    )
                }

                HorizontalDivider(
                    thickness = 0.7.dp,
                    color = menuBorder.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Leave Match",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = errorTint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                            contentDescription = null,
                            tint = errorTint,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        overflowExpanded = false
                        FeedbackManager.playUiTap()
                        onLeaveMatch()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("game_overflow_leave")
                )
            }
        }
    }
}

/**
 * Leaf-isolated center dock occupying the full reclaimed `weight(1f)` span inside [GameTopBar].
 * Collects ONLY low-frequency Voice & playback state (never `SoloMusicPlayer.progress`) so game
 * boards suffer zero recompositions during music playback.
 */
@Composable
fun GameAudioTopPill(
    isSoloMode: Boolean,
    voiceChannelId: String?,
    voicePlayers: List<GameVoicePlayer>,
    roomDjState: RoomDjState?,
    djPalette: RoomDjPalette,
    surfacePill: Color,
    onJoinVoice: () -> Unit,
    onOpenVoiceSheet: () -> Unit,
    onOpenRoomDj: () -> Unit,
    isOnDarkSurface: Boolean = MorganTheme.colors.isDark,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isNothing = colors.isNothing
    val nothingTokens = nothingTokensFor(isOnDarkSurface)
    val matchesPolarity = isOnDarkSurface == colors.isDark
    val barFg = when {
        isNothing -> nothingTokens.inkPrimary
        matchesPolarity -> colors.textPrimary
        isOnDarkSurface -> nothingTokensFor(true).inkPrimary
        else -> nothingTokensFor(false).inkPrimary
    }
    val borderPill = when {
        isNothing -> nothingTokens.hairline
        matchesPolarity -> colors.hairline.copy(alpha = if (isOnDarkSurface) 0.65f else 0.75f)
        isOnDarkSurface -> nothingTokensFor(true).hairline
        else -> nothingTokensFor(false).hairline
    }
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDj by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val soloState by SoloMusicPlayer.state.collectAsStateWithLifecycle()
    val speakTargets by VoiceCallManager.speakTargetUids.collectAsStateWithLifecycle()
    val speakingUids by VoiceCallManager.speakingAgoraUidsFlow.collectAsStateWithLifecycle()

    val canUseVoice = !isSoloMode && voiceChannelId != null
    val isInVoice = canUseVoice && voiceState.isInChannel(voiceChannelId)
    val isVoiceConnecting = canUseVoice &&
        voiceState.isVoiceConnecting &&
        voiceState.activeChannelId == VoiceCallManager.sanitizeChannelId(voiceChannelId)
    val anyoneSpeaking = isInVoice && speakingUids.isNotEmpty()
    val hasSelectiveTarget = isInVoice && speakTargets.isNotEmpty()
    val liveVoiceCount = (1 + voiceState.remoteAgoraUids.size).coerceAtLeast(1)

    val isLocalVoiceDj = isInVoice && localDj.isBroadcasting && localDj.activeTrack != null
    val isRemoteVoiceDj = isInVoice && !isLocalVoiceDj && roomDjState != null && roomDjState.isActive
    // Keep SoloMusicPlayer visible and controllable even after enabling Voice Chat unless Room DJ takes over.
    val isSoloActive = !isLocalVoiceDj && !isRemoteVoiceDj && soloState.isActive && soloState.activeTrack != null
    val isMusicActive = isLocalVoiceDj || isRemoteVoiceDj || isSoloActive

    val rawTitle = when {
        isLocalVoiceDj -> localDj.activeTrack?.title.orEmpty()
        isRemoteVoiceDj -> roomDjState.title
        isSoloActive -> soloState.activeTrack?.title.orEmpty()
        else -> ""
    }
    val activeSourceType = when {
        isLocalVoiceDj -> localDj.activeTrack?.sourceType
        isRemoteVoiceDj -> roomDjState.sourceType
        isSoloActive -> soloState.activeTrack?.sourceType
        else -> null
    }
    val trackTitle = if (activeSourceType == DjSourceType.VAULT) {
        cleanTrackDisplayName(rawTitle).ifBlank { rawTitle }
    } else {
        rawTitle
    }
    val showMusicBar = isMusicActive && trackTitle.isNotBlank()

    val isPlaying = when {
        isLocalVoiceDj -> localDj.status == DjPlaybackStatus.PLAYING
        isRemoteVoiceDj -> roomDjState.isPlaying
        isSoloActive -> soloState.isPlaying
        else -> false
    }
    val isBuffering = when {
        isLocalVoiceDj -> localDj.status == DjPlaybackStatus.BUFFERING
        isRemoteVoiceDj -> roomDjState.isBuffering
        isSoloActive -> soloState.isBuffering
        else -> false
    }

    val emerald = when {
        isNothing -> nothingTokens.monoSuccess
        matchesPolarity -> colors.success
        isOnDarkSurface -> Color(0xFF34D399)
        else -> Color(0xFF047857)
    }
    val warmAccent = when {
        isNothing -> nothingTokens.inkPrimary
        matchesPolarity -> colors.accentGold
        isOnDarkSurface -> Color(0xFFF97316)
        else -> Color(0xFFC2410C)
    }
    val crimson = when {
        isNothing -> nothingTokens.nothingRed
        matchesPolarity -> colors.danger
        isOnDarkSurface -> Color(0xFFF87171)
        else -> Color(0xFFB91C1C)
    }

    val voiceTint by animateColorAsState(
        targetValue = when {
            !isInVoice -> emerald
            voiceState.isHostMutedMe || voiceState.isMuted -> crimson
            hasSelectiveTarget -> warmAccent
            else -> emerald
        },
        animationSpec = tween(180),
        label = "audio_top_pill_voice_tint"
    )

    val voiceStatusText = when {
        isVoiceConnecting -> "Connecting…"
        !isInVoice -> "Voice"
        voiceState.isHostMutedMe -> "Host muted"
        voiceState.isMuted -> "Muted • $liveVoiceCount live"
        hasSelectiveTarget && speakTargets.size == 1 -> {
            val targetUid = speakTargets.first()
            val handle = voicePlayers.firstOrNull { it.uid == targetUid }?.cleanHandle
            if (!handle.isNullOrBlank()) "To @$handle" else "To 1 player"
        }
        hasSelectiveTarget -> "To ${speakTargets.size} players"
        anyoneSpeaking -> "Voice • $liveVoiceCount live"
        else -> "Voice • $liveVoiceCount live"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        when {
            // State A & B: Music playing (Solo Music or Room DJ)
            // - State A (Voice OFF): Marquee Music pill (weight 1f) + dedicated 40.dp circular Voice Join button
            // - State B (Voice ON):  Marquee Music pill (weight 1f) + dedicated 40.dp circular Live Mic button
            showMusicBar -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = djPalette.pillBg.copy(alpha = 0.94f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isPlaying) djPalette.accent.copy(alpha = 0.55f) else djPalette.borderSubtle
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .testTag("game_top_bar_music_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    FeedbackManager.playUiTap()
                                    onOpenRoomDj()
                                }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    isBuffering -> {
                                        NothingMatrixLoader(
                                            sizeDp = 15.dp,
                                            tokens = nothingTokens.copy(
                                                dotMatrixActive = djPalette.accent,
                                                dotMatrixInactive = djPalette.accent.copy(alpha = 0.25f)
                                            )
                                        )
                                    }
                                    isPlaying -> {
                                        AnimatedEqualizerBars(
                                            isPlaying = true,
                                            barColor = djPalette.accent,
                                            barCount = 3,
                                            barWidth = 2.4.dp,
                                            maxHeight = 14.dp
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = "Music paused",
                                            tint = djPalette.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = trackTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (isInVoice) 11.5.sp else 12.5.sp,
                                        lineHeight = if (isInVoice) 13.sp else 15.sp
                                    ),
                                    color = djPalette.textPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee()
                                )
                                if (isInVoice) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (anyoneSpeaking && !voiceState.isMuted && !voiceState.isHostMutedMe) {
                                            SpeakingPulseDot(color = voiceTint, dotSize = 5.5.dp)
                                        }
                                        Text(
                                            text = voiceStatusText,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 9.5.sp,
                                                lineHeight = 11.sp
                                            ).withTabularDigits(),
                                            color = voiceTint.copy(alpha = 0.92f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Compact inline Play/Pause toggle (32.dp visual inside 48.dp touch target)
                        IconButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                if (isLocalVoiceDj || isRemoteVoiceDj) {
                                    VoiceCallManager.toggleRoomDjPauseResume(roomDjState)
                                } else {
                                    SoloMusicPlayer.togglePauseResume()
                                }
                            },
                            enabled = !isBuffering,
                            modifier = Modifier
                                .semantics {
                                    contentDescription = if (isPlaying) "Pause music" else "Resume music"
                                }
                                .testTag("game_top_bar_music_pill_toggle")
                        ) {
                            Box(
                                modifier = Modifier
                                    .requiredSize(32.dp)
                                    .clip(CircleShape)
                                    .background(djPalette.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = djPalette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // State B: Voice ON -> dedicated 40.dp circular Live Mic button beside Music pill
                if (isInVoice) {
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (voiceState.isHostMutedMe) {
                                onOpenVoiceSheet()
                            } else {
                                VoiceCallManager.toggleMute()
                            }
                        },
                        modifier = Modifier
                            .semantics {
                                contentDescription = when {
                                    voiceState.isHostMutedMe -> "Muted by host — open voice controls"
                                    voiceState.isMuted -> "Unmute microphone"
                                    else -> "Mute microphone"
                                }
                            }
                            .testTag("game_top_bar_mic_toggle")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = voiceTint.copy(alpha = 0.20f),
                            border = BorderStroke(
                                width = if (anyoneSpeaking && !voiceState.isMuted && !voiceState.isHostMutedMe) 1.5.dp else 1.dp,
                                color = voiceTint.copy(alpha = if (anyoneSpeaking) 0.90f else 0.55f)
                            ),
                            modifier = Modifier.requiredSize(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        voiceState.isHostMutedMe -> Icons.Rounded.Lock
                                        voiceState.isMuted -> Icons.Rounded.MicOff
                                        hasSelectiveTarget -> Icons.Rounded.RecordVoiceOver
                                        else -> Icons.Rounded.Mic
                                    },
                                    contentDescription = null,
                                    tint = voiceTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                } else if (canUseVoice) {
                    // State A: Voice OFF while Music plays -> ALWAYS show dedicated 40.dp circular Voice Join button
                    IconButton(
                        onClick = {
                            if (!isVoiceConnecting) {
                                FeedbackManager.playUiTap()
                                onJoinVoice()
                            }
                        },
                        enabled = !isVoiceConnecting,
                        modifier = Modifier
                            .semantics {
                                contentDescription = if (isVoiceConnecting) "Connecting Voice Chat" else "Enable Voice Chat"
                            }
                            .testTag("game_top_bar_voice_join_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = emerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, emerald.copy(alpha = 0.52f)),
                            modifier = Modifier.requiredSize(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isVoiceConnecting) {
                                    NothingMatrixLoader(
                                        sizeDp = 16.dp,
                                        tokens = nothingTokens.copy(
                                            dotMatrixActive = emerald,
                                            dotMatrixInactive = emerald.copy(alpha = 0.25f)
                                        )
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Headphones,
                                        contentDescription = null,
                                        tint = emerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // State C: Voice Chat ON, Music OFF -> Voice pill (weight 1f) + dedicated 40.dp circular Music/DJ button
            isInVoice -> {
                val bgColor = when {
                    voiceState.isHostMutedMe || voiceState.isMuted -> crimson.copy(alpha = 0.16f)
                    hasSelectiveTarget -> warmAccent.copy(alpha = 0.20f)
                    else -> emerald.copy(alpha = 0.16f)
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = bgColor,
                    border = BorderStroke(
                        width = 1.dp,
                        color = voiceTint.copy(alpha = if (anyoneSpeaking) 0.72f else 0.36f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .testTag("game_top_bar_voice_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    FeedbackManager.playUiTap()
                                    onOpenVoiceSheet()
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (isVoiceConnecting) {
                                NothingMatrixLoader(
                                    sizeDp = 15.dp,
                                    tokens = nothingTokens.copy(
                                        dotMatrixActive = voiceTint,
                                        dotMatrixInactive = voiceTint.copy(alpha = 0.25f)
                                    )
                                )
                            } else if (anyoneSpeaking && !voiceState.isMuted && !voiceState.isHostMutedMe) {
                                SpeakingPulseDot(color = voiceTint, dotSize = 8.dp)
                            } else {
                                Icon(
                                    imageVector = when {
                                        voiceState.isHostMutedMe -> Icons.Rounded.Lock
                                        voiceState.isMuted -> Icons.Rounded.MicOff
                                        hasSelectiveTarget -> Icons.Rounded.RecordVoiceOver
                                        else -> Icons.Rounded.Mic
                                    },
                                    contentDescription = "Open voice controls",
                                    tint = voiceTint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Text(
                                text = voiceStatusText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                ).withTabularDigits(),
                                color = voiceTint,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .basicMarquee()
                            )
                        }

                        if (hasSelectiveTarget) {
                            IconButton(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    VoiceCallManager.resetSpeakTargetsToEveryone()
                                },
                                modifier = Modifier.testTag("game_voice_pill_reset_everyone")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .requiredSize(26.dp)
                                        .clip(CircleShape)
                                        .background(warmAccent.copy(alpha = if (isOnDarkSurface) 0.28f else 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Reset speak to Everyone",
                                        tint = if (isOnDarkSurface) Color.White else warmAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                if (voiceState.isHostMutedMe) {
                                    onOpenVoiceSheet()
                                } else {
                                    VoiceCallManager.toggleMute()
                                }
                            },
                            modifier = Modifier
                                .semantics {
                                    contentDescription = when {
                                        voiceState.isHostMutedMe -> "Muted by host — open voice controls"
                                        voiceState.isMuted -> "Unmute microphone"
                                        else -> "Mute microphone"
                                    }
                                }
                                .testTag("game_top_bar_mic_toggle")
                        ) {
                            Box(
                                modifier = Modifier
                                    .requiredSize(32.dp)
                                    .clip(CircleShape)
                                    .background(voiceTint.copy(alpha = 0.20f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        voiceState.isHostMutedMe -> Icons.Rounded.Lock
                                        voiceState.isMuted -> Icons.Rounded.MicOff
                                        else -> Icons.Rounded.Mic
                                    },
                                    contentDescription = null,
                                    tint = voiceTint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Dedicated 40.dp circular Music / DJ button beside active Voice pill
                IconButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onOpenRoomDj()
                    },
                    modifier = Modifier
                        .semantics { contentDescription = "Open Music and Room DJ" }
                        .testTag("game_top_bar_music_pill")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = surfacePill,
                        border = BorderStroke(1.dp, djPalette.accent.copy(alpha = 0.42f)),
                        modifier = Modifier.requiredSize(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = djPalette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // State D: Both Idle — balanced twin Voice & Music pills
            else -> {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canUseVoice) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = surfacePill,
                            border = BorderStroke(0.8.dp, borderPill),
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(min = 76.dp)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(enabled = !isVoiceConnecting) {
                                    FeedbackManager.playUiTap()
                                    onJoinVoice()
                                }
                                .testTag("game_top_bar_voice_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                            ) {
                                if (isVoiceConnecting) {
                                    NothingMatrixLoader(
                                        sizeDp = 15.dp,
                                        tokens = nothingTokens.copy(
                                            dotMatrixActive = emerald,
                                            dotMatrixInactive = emerald.copy(alpha = 0.25f)
                                        )
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.HeadsetMic,
                                        contentDescription = "Join live voice",
                                        tint = emerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (isVoiceConnecting) "Joining…" else "Voice",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp
                                    ),
                                    color = barFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = surfacePill,
                        border = BorderStroke(0.8.dp, borderPill),
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 76.dp)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                FeedbackManager.playUiTap()
                                onOpenRoomDj()
                            }
                            .testTag("game_top_bar_music_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = "Open Music and Room DJ",
                                tint = djPalette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Music",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                ),
                                color = barFg,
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

@Composable
private fun SpeakingPulseDot(
    color: Color,
    dotSize: androidx.compose.ui.unit.Dp = 8.dp
) {
    val transition = rememberInfiniteTransition(label = "voice_pulse_dot")
    val scale by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    Box(
        modifier = Modifier
            .size(dotSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(color)
    )
}
