package com.example.games

import com.example.ui.theme.morganEngraving
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.FeedbackManager
import com.example.data.VoiceCallManager
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class WaitingRoomSeat(
    val uid: String,
    val displayName: String,
    val avatarUrl: String,
    val teamColor: Color,
    val isHost: Boolean = false,
    val badgeText: String = "",
    val seatPositionLabel: String = "",
    val colorLabel: String = "",
    val seatIndex: Int = 0
)

@Immutable
data class WaitingRoomChatMessage(
    val id: String,
    val senderUid: String,
    val senderName: String,
    val text: String,
    val stickerId: String = "",
    val isSystem: Boolean = false,
    val timestamp: Long = 0L
)

internal val WAITING_QUICK_CHIPS = listOf(
    "Ready! 👋",
    "Wait 1 min ⏳",
    "Start! 🚀",
    "Join voice 🎙️",
    "Let's go! 🔥"
)

/**
 * Reusable, chat-enabled Morgan Waiting Room shared across Ludo, Snakes & Ladders, Chess,
 * and Dots & Boxes.
 *
 * Reads and writes directly to the game's RTDB chat feed so messages sent before match start
 * remain preserved seamlessly once gameplay begins, and joins the exact room Agora voice channel
 * so voice audio continues uninterrupted when the match transitions to gameplay.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameWaitingRoomView(
    gameTitle: String,
    configPill: String,
    roomCode: String,
    voiceChannelId: String,
    currentUserId: String,
    currentUserName: String,
    hostUid: String,
    hostName: String,
    maxPlayers: Int,
    seats: List<WaitingRoomSeat>,
    messages: List<WaitingRoomChatMessage>,
    autoStartsOnFull: Boolean = false,
    showTopBackButton: Boolean = true,
    onBack: () -> Unit,
    onInviteFriends: () -> Unit,
    onSendMessage: (text: String, stickerId: String) -> Unit,
    onStartMatch: () -> Unit,
    onLeaveRoom: () -> Unit,
    onCopyCodeFeedback: () -> Unit = {},
    rivalryBadgeText: String? = null,
    extraHeaderContent: (@Composable () -> Unit)? = null,
    enableInteractiveRoster: Boolean = false,
    swapHintHost: String = "Tap a player to assign color, or tap ⇄ to swap",
    swapHintGuest: String = "Host assigns player colors & positions",
    lastSeatChange: RoomSeatChangeEvent? = null,
    firstTurnMode: FirstTurnMode? = null,
    onToggleFirstTurnMode: (() -> Unit)? = null,
    onTapPlayerSeat: ((WaitingRoomSeat) -> Unit)? = null,
    onSwapPlayers: ((uidA: String, uidB: String) -> Unit)? = null,
    onRemovePlayer: ((uid: String) -> Unit)? = null,
    isSideBySideChessMode: Boolean = false,
    onSwapChessSides: (() -> Unit)? = null,
    rosterPreviewContent: (@Composable () -> Unit)? = null,
    houseRuleBadges: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()

    val isHost = currentUserId == hostUid
    val isInVoice = voiceState.isInChannel(voiceChannelId)
    val canStart = seats.size >= 2

    var draftText by remember(roomCode) { mutableStateOf("") }
    var showStickerTray by remember(roomCode) { mutableStateOf(false) }
    var swapSourceUid by remember(roomCode) { mutableStateOf<String?>(null) }
    var initialSeatChangeSeq by remember(roomCode) { mutableStateOf(lastSeatChange?.seq) }
    var activeSeatToastText by remember(roomCode) { mutableStateOf<String?>(null) }
    var lastStartClickMs by remember(roomCode) { mutableLongStateOf(0L) }
    var lastSendClickMs by remember(roomCode) { mutableLongStateOf(0L) }
    val chatListState = rememberLazyListState()

    // Skip stale initial event on lobby entry; surface every live swap/assign banner for 2.4s
    LaunchedEffect(lastSeatChange?.seq, lastSeatChange?.summary) {
        val evt = lastSeatChange ?: return@LaunchedEffect
        val baseline = initialSeatChangeSeq
        if (baseline == null) {
            initialSeatChangeSeq = evt.seq
            return@LaunchedEffect
        }
        if (evt.seq <= baseline) return@LaunchedEffect
        initialSeatChangeSeq = evt.seq
        val message = if (currentUserId in evt.affectedUids && evt.summary.isNotBlank()) {
            "Updated: ${evt.summary}"
        } else {
            evt.summary
        }
        if (message.isNotBlank()) {
            activeSeatToastText = message
            kotlinx.coroutines.delay(2_400L)
            if (activeSeatToastText == message) {
                activeSeatToastText = null
            }
        }
    }

    // Clear quick-swap mode automatically if selected player leaves or fewer than 2 remain
    LaunchedEffect(seats, isHost) {
        if (!isHost || seats.size < 2) {
            swapSourceUid = null
        } else if (swapSourceUid != null && seats.none { it.uid == swapSourceUid }) {
            swapSourceUid = null
        }
    }

    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            VoiceCallManager.joinChannel(
                channelId = voiceChannelId,
                contextLabel = "$gameTitle #$roomCode",
                firebaseUid = currentUserId,
                displayName = currentUserName.ifBlank { "Player" },
                defaultSpeaker = true
            )
        } else {
            Toast.makeText(context, "Microphone permission is required for live voice.", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleVoice() {
        FeedbackManager.playUiTap()
        if (isInVoice) {
            VoiceCallManager.leaveChannel()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                VoiceCallManager.joinChannel(
                    channelId = voiceChannelId,
                    contextLabel = "$gameTitle #$roomCode",
                    firebaseUid = currentUserId,
                    displayName = currentUserName.ifBlank { "Player" },
                    defaultSpeaker = true
                )
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    fun dispatchDraft() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastSendClickMs < 300L) return
        val clean = draftText.trim()
        if (clean.isEmpty()) return
        lastSendClickMs = now
        FeedbackManager.playMessageSent()
        onSendMessage(clean, "")
        draftText = ""
        showStickerTray = false
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    val isImeVisible = WindowInsets.isImeVisible

    LaunchedEffect(messages.size, isImeVisible) {
        if (messages.isNotEmpty()) {
            runCatching { chatListState.animateScrollToItem(messages.lastIndex) }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "waiting_voice_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "waiting_voice_alpha"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas).morganEngraving(colors)
            .safeCutoutTopPadding(extraTop = 10.dp)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (isImeVisible) 6.dp else 10.dp)
    ) {
        // Slim 1-line bar when keyboard is open so the Room Chat gets full viewport height
        AnimatedVisibility(visible = isImeVisible) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Room $roomCode · ${seats.size}/$maxPlayers players",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ).withTabularDigits(),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                        },
                        modifier = Modifier.testTag("waiting_room_hide_keyboard")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardHide,
                            contentDescription = "Hide keyboard",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 1. Compact Room Header Card (collapses smoothly when keyboard opens)
        AnimatedVisibility(visible = !isImeVisible) {
        MorganTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showTopBackButton) {
                        MorganHeaderIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            onClick = onBack
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = gameTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = configPill,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Integrated Agora Live Voice Pill
                    Surface(
                        onClick = { toggleVoice() },
                        shape = CircleShape,
                        color = if (isInVoice) colors.secondary.copy(alpha = 0.22f) else colors.surfaceElevated,
                        border = BorderStroke(
                            width = 1.2.dp,
                            color = if (isInVoice) colors.secondary else colors.hairline.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("waiting_room_voice_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isInVoice && voiceState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = "Toggle Live Voice",
                                tint = if (isInVoice) colors.secondary else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isInVoice) "Voice On" else "Voice",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isInVoice) colors.secondary else colors.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (!rivalryBadgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("waiting_room_rivalry_badge")
                    ) {
                        Text(
                            text = rivalryBadgeText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = colors.accentGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                if (houseRuleBadges.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("waiting_room_house_rules_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        houseRuleBadges.forEach { badge ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.surfaceElevated,
                                border = BorderStroke(0.9.dp, colors.hairline.copy(alpha = 0.8f))
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ).withTabularDigits(),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                extraHeaderContent?.invoke()

                // Prominent 4-digit Room Code + Copy + Invite Friend Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "4-DIGIT CODE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        letterSpacing = 1.0.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = roomCode,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 5.sp
                                    ).withTabularDigits(),
                                    color = colors.accentGold
                                )
                            }
                            IconButton(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    clipboard.setText(AnnotatedString(roomCode))
                                    Toast.makeText(context, "Room code #$roomCode copied!", Toast.LENGTH_SHORT).show()
                                    onCopyCodeFeedback()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("waiting_room_copy_code")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy room code",
                                    tint = colors.accentGold,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onInviteFriends()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.primaryContainer,
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("waiting_room_invite_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = "Invite Friend",
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Invite",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.primary
                            )
                        }
                    }
                }
            }
        }
        }

        // Live inline toast banner for seat/color changes (all devices)
        AnimatedVisibility(
            visible = !activeSeatToastText.isNullOrBlank(),
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(240))
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.accentGold.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("waiting_room_seat_change_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = activeSeatToastText.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Seated Players Section — Chess side-by-side, Interactive Host Roster, or Compact Strip
        AnimatedVisibility(visible = !isImeVisible) {
        Column(modifier = Modifier.fillMaxWidth()) {
        val speakingAgoraUids by VoiceCallManager.speakingAgoraUidsFlow.collectAsStateWithLifecycle()
        if (isSideBySideChessMode) {
            ChessWaitingSideRoster(
                seats = seats,
                currentUserId = currentUserId,
                isHost = isHost,
                isInVoice = isInVoice,
                speakingAgoraUids = speakingAgoraUids,
                pulseAlpha = pulseAlpha,
                onSwapSides = onSwapChessSides
            )
        } else if (enableInteractiveRoster) {
            InteractiveWaitingRosterCard(
                seats = seats,
                maxPlayers = maxPlayers,
                currentUserId = currentUserId,
                isHost = isHost,
                isInVoice = isInVoice,
                speakingAgoraUids = speakingAgoraUids,
                pulseAlpha = pulseAlpha,
                swapSourceUid = swapSourceUid,
                swapHintHost = swapHintHost,
                swapHintGuest = swapHintGuest,
                onTapSeat = { seat ->
                    val source = swapSourceUid
                    if (isHost && source != null && onSwapPlayers != null) {
                        if (source != seat.uid) {
                            FeedbackManager.playUiTap()
                            onSwapPlayers(source, seat.uid)
                        }
                        swapSourceUid = null
                    } else if (isHost && onTapPlayerSeat != null) {
                        FeedbackManager.playUiTap()
                        onTapPlayerSeat(seat)
                    }
                },
                onTapSwapIcon = { seat ->
                    if (!isHost || onSwapPlayers == null) return@InteractiveWaitingRosterCard
                    val source = swapSourceUid
                    when {
                        source == null -> {
                            FeedbackManager.playUiTap()
                            swapSourceUid = seat.uid
                        }
                        source == seat.uid -> {
                            FeedbackManager.playUiTap()
                            swapSourceUid = null
                        }
                        else -> {
                            FeedbackManager.playUiTap()
                            onSwapPlayers(source, seat.uid)
                            swapSourceUid = null
                        }
                    }
                },
                onCancelSwap = { swapSourceUid = null },
                onRemovePlayer = onRemovePlayer,
                rosterPreviewContent = rosterPreviewContent
            )
        } else {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val slotsCount = maxPlayers.coerceIn(2, 6)
                    for (slotIndex in 0 until slotsCount) {
                        val seat = seats.getOrNull(slotIndex)
                        if (seat != null) {
                            val isSpeaking = isInVoice && speakingAgoraUids.contains(
                                VoiceCallManager.toAgoraUid(seat.uid)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .border(
                                                width = if (isSpeaking) 2.5.dp else 1.8.dp,
                                                color = if (isSpeaking) {
                                                    colors.secondary.copy(alpha = pulseAlpha)
                                                } else {
                                                    seat.teamColor.copy(alpha = 0.85f)
                                                },
                                                shape = RoundedCornerShape(18.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        MorganSquircleAvatar(
                                            name = seat.displayName,
                                            photoUrl = seat.avatarUrl,
                                            size = 42.dp
                                        )
                                    }
                                    if (seat.isHost) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.accentGold,
                                            modifier = Modifier.align(Alignment.TopEnd)
                                        ) {
                                            Text(
                                                text = "👑",
                                                fontSize = 9.sp,
                                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                                            )
                                        }
                                    } else if (seat.badgeText.isNotBlank()) {
                                        Surface(
                                            shape = CircleShape,
                                            color = seat.teamColor,
                                            modifier = Modifier.align(Alignment.BottomEnd)
                                        ) {
                                            Text(
                                                text = seat.badgeText,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = seat.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(44.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val dashColor = colors.textSecondary.copy(alpha = 0.45f)
                                    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawCircle(
                                            color = dashColor,
                                            radius = size.minDimension / 2f - 2.dp.toPx(),
                                            style = Stroke(
                                                width = 1.6.dp.toPx(),
                                                pathEffect = dashEffect
                                            )
                                        )
                                    }
                                    Text(
                                        text = "+",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textSecondary.copy(alpha = 0.7f)
                                    )
                                }
                                Text(
                                    text = "Open",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = colors.textSecondary.copy(alpha = 0.75f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
        }
        }

        // 3. Built-In Live Waiting Room Chat Feed (weight 1f)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Subtle chat header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Room Chat",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Carries into the match",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = colors.textSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (messages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Say hi while waiting for friends to join...",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            state = chatListState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = messages,
                                key = { it.id },
                                contentType = { msg ->
                                    when {
                                        msg.isSystem || msg.senderUid == "system" -> "system"
                                        msg.stickerId.isNotBlank() -> "sticker"
                                        else -> "text"
                                    }
                                }
                            ) { msg ->
                                WaitingRoomChatBubble(
                                    msg = msg,
                                    isMine = msg.senderUid == currentUserId,
                                    senderColor = seats.firstOrNull { it.uid == msg.senderUid }?.teamColor
                                        ?: colors.accentGold,
                                    formattedTime = if (msg.timestamp > 0L) {
                                        timeFormatter.format(Date(msg.timestamp))
                                    } else {
                                        ""
                                    }
                                )
                            }
                        }
                    }
                }

                // Optional Sticker Picker Tray
                AnimatedVisibility(visible = showStickerTray) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceElevated.copy(alpha = 0.7f))
                    ) {
                        items(KineticStickerPack.all.take(12), key = { it.id }, contentType = { "sticker_tile" }) { sticker ->
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        FeedbackManager.playEmojiPop()
                                        onSendMessage("", sticker.id)
                                        showStickerTray = false
                                    }
                            ) {
                                KineticStickerCard(
                                    sticker = sticker,
                                    compact = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // Quick-Ping Chips Row (auto-hides when keyboard opens for extra message space)
                AnimatedVisibility(visible = !isImeVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WAITING_QUICK_CHIPS.forEach { chipText ->
                        Surface(
                            onClick = {
                                FeedbackManager.playMessageSent()
                                onSendMessage(chipText, "")
                            },
                            shape = CircleShape,
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.75f))
                        ) {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp
                                ),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                }

                // Waiting Room Chat Composer (auto-growing pill so typed text is never clipped)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp, top = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showStickerTray = !showStickerTray
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "Stickers",
                            tint = if (showStickerTray) colors.primary else colors.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.75f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp, max = 96.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (draftText.isEmpty()) {
                                Text(
                                    text = "Message the room...",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = colors.textSecondary.copy(alpha = 0.75f),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = draftText,
                                onValueChange = { draftText = it.take(240) },
                                maxLines = 3,
                                cursorBrush = SolidColor(colors.primary),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { dispatchDraft() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("waiting_room_chat_input")
                            )
                        }
                    }
                    Surface(
                        onClick = { dispatchDraft() },
                        shape = CircleShape,
                        color = if (draftText.isNotBlank()) colors.primary else colors.surfaceElevated,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("waiting_room_chat_send")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = if (draftText.isNotBlank()) colors.onPrimary else colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Sticky Bottom Host / Guest Action Bar (collapses smoothly while typing)
        AnimatedVisibility(visible = !isImeVisible) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    onLeaveRoom()
                },
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                modifier = Modifier
                    .height(50.dp)
                    .testTag("waiting_room_leave_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = "Leave room",
                        tint = colors.danger,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Leave",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.danger
                    )
                }
            }

            if (autoStartsOnFull) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = "Match starts automatically when a friend joins",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else if (isHost) {
                if (firstTurnMode != null && onToggleFirstTurnMode != null) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onToggleFirstTurnMode()
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("waiting_room_first_turn_toggle")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "First Turn",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                            Text(
                                text = firstTurnMode.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                ),
                                color = colors.accentGold,
                                maxLines = 1
                            )
                        }
                    }
                }
                MorganPillButton(
                    text = if (canStart) "Start Match" else "Need 2+",
                    enabled = canStart,
                    onClick = {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastStartClickMs < 650L) return@MorganPillButton
                        lastStartClickMs = now
                        FeedbackManager.playUiTap()
                        onStartMatch()
                    },
                    height = 50.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("waiting_room_start_match_button")
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = "Waiting for @${hostName.ifBlank { "host" }} to start...",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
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
internal fun WaitingRoomChatBubble(
    msg: WaitingRoomChatMessage,
    isMine: Boolean,
    senderColor: Color,
    formattedTime: String
) {
    val colors = MorganTheme.colors
    if (msg.isSystem || msg.senderUid == "system") {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = colors.surfaceElevated.copy(alpha = 0.85f)
            ) {
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                )
            }
        }
        return
    }

    val kineticSticker = remember(msg.stickerId, msg.text) {
        val rawId = msg.stickerId.ifBlank {
            if (msg.text.startsWith(KineticStickerPack.STICKER_SCHEME)) {
                msg.text.removePrefix(KineticStickerPack.STICKER_SCHEME)
            } else {
                ""
            }
        }
        if (rawId.isNotBlank()) KineticStickerPack.all.firstOrNull { it.id == rawId } else null
    }
    val isUrlSticker = msg.stickerId.startsWith("http", ignoreCase = true)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        if (!isMine) {
            Text(
                text = msg.senderName.ifBlank { "Friend" },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp
                ),
                color = senderColor,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
            )
        }
        when {
            kineticSticker != null -> {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    KineticStickerCard(
                        sticker = kineticSticker,
                        compact = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            isUrlSticker -> {
                AsyncImage(
                    model = msg.stickerId,
                    contentDescription = "Sticker",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            }
            else -> {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isMine) 16.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 16.dp
                    ),
                    color = if (isMine) colors.primary else colors.surfaceElevated,
                    modifier = Modifier.widthIn(max = 260.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp
                            ),
                            color = if (isMine) colors.onPrimary else colors.textPrimary
                        )
                        if (formattedTime.isNotBlank()) {
                            Text(
                                text = formattedTime,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = if (isMine) {
                                    colors.onPrimary.copy(alpha = 0.72f)
                                } else {
                                    colors.textSecondary.copy(alpha = 0.75f)
                                },
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveWaitingRosterCard(
    seats: List<WaitingRoomSeat>,
    maxPlayers: Int,
    currentUserId: String,
    isHost: Boolean,
    isInVoice: Boolean,
    speakingAgoraUids: Set<Int>,
    pulseAlpha: Float,
    swapSourceUid: String?,
    swapHintHost: String,
    swapHintGuest: String,
    onTapSeat: (WaitingRoomSeat) -> Unit,
    onTapSwapIcon: (WaitingRoomSeat) -> Unit,
    onCancelSwap: () -> Unit,
    onRemovePlayer: ((String) -> Unit)?,
    rosterPreviewContent: (@Composable () -> Unit)?
) {
    val colors = MorganTheme.colors
    val swapSourceSeat = seats.firstOrNull { it.uid == swapSourceUid }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Players (${seats.size}/${maxPlayers.coerceIn(2, 6)})",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ).withTabularDigits(),
                    color = colors.textPrimary
                )
                Text(
                    text = if (isHost) swapHintHost else swapHintGuest,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (isHost) colors.accentGold else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Quick 2-tap Swap Banner
            AnimatedVisibility(visible = swapSourceSeat != null) {
                if (swapSourceSeat != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primaryContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("waiting_room_swap_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Select another player to swap with ${swapSourceSeat.displayName}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = onCancelSwap,
                                shape = CircleShape,
                                color = colors.surfaceElevated,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("waiting_room_swap_cancel")
                            ) {
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            seats.forEachIndexed { idx, seat ->
                val isSwapSource = swapSourceUid == seat.uid
                val isSpeaking = isInVoice && speakingAgoraUids.contains(VoiceCallManager.toAgoraUid(seat.uid))
                val animatedTeamColor by animateColorAsState(
                    targetValue = seat.teamColor,
                    animationSpec = tween(220),
                    label = "seat_color_${seat.uid}"
                )
                val borderColor = when {
                    isSwapSource -> colors.primary.copy(alpha = pulseAlpha)
                    isSpeaking -> colors.secondary.copy(alpha = pulseAlpha)
                    else -> colors.hairline.copy(alpha = 0.45f)
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSwapSource) colors.primaryContainer.copy(alpha = 0.45f) else colors.surfaceElevated,
                    border = BorderStroke(if (isSwapSource) 1.8.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = isHost) { onTapSeat(seat) }
                        .testTag("waiting_roster_row_${seat.uid}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Seat Position #N Pill
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, animatedTeamColor.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = seat.seatPositionLabel.ifBlank { "#${idx + 1}" },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.5.sp
                                ),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }

                        // Avatar with 2.5.dp tinted ring
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(2.5.dp, animatedTeamColor, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            MorganSquircleAvatar(
                                name = seat.displayName,
                                photoUrl = seat.avatarUrl,
                                size = 32.dp
                            )
                        }

                        // Name + Badges
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = seat.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (seat.isHost) colors.accentGold.copy(alpha = 0.22f) else colors.surface,
                                    border = if (seat.isHost) null else BorderStroke(0.8.dp, colors.hairline.copy(alpha = 0.7f))
                                ) {
                                    Text(
                                        text = if (seat.isHost) "Host" else "Guest",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = if (seat.isHost) colors.accentGold else colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                if (seat.uid == currentUserId) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.primary.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "You",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = colors.primary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Color Pill (host gets dropdown chevron; guest read-only)
                        Surface(
                            shape = CircleShape,
                            color = animatedTeamColor.copy(alpha = 0.2f),
                            border = BorderStroke(1.2.dp, animatedTeamColor.copy(alpha = 0.85f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(animatedTeamColor)
                                )
                                Text(
                                    text = seat.colorLabel.ifBlank { seat.badgeText },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1
                                )
                                if (isHost) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = "Change color",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        // Host-only Quick ⇄ Swap button (guaranteed 48dp touch target with crisp 34dp chip)
                        if (isHost && seats.size >= 2) {
                            IconButton(
                                onClick = { onTapSwapIcon(seat) },
                                modifier = Modifier.testTag("waiting_roster_swap_${seat.uid}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (isSwapSource) colors.primaryContainer else colors.surface)
                                        .border(
                                            width = if (isSwapSource) 1.4.dp else 0.9.dp,
                                            color = if (isSwapSource) colors.primary else colors.hairline.copy(alpha = 0.75f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = "Swap ${seat.displayName}",
                                        tint = if (isSwapSource) colors.primary else colors.textPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        // Host-only optional kick control (only for non-host players)
                        if (isHost && !seat.isHost && onRemovePlayer != null) {
                            IconButton(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onRemovePlayer(seat.uid)
                                },
                                modifier = Modifier.testTag("waiting_roster_remove_${seat.uid}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove ${seat.displayName}",
                                    tint = colors.danger.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (seats.size < maxPlayers) {
                Text(
                    text = "Waiting for ${maxPlayers - seats.size} more player${if (maxPlayers - seats.size == 1) "" else "s"} to join…",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            rosterPreviewContent?.invoke()
        }
    }
}

@Composable
private fun ChessWaitingSideRoster(
    seats: List<WaitingRoomSeat>,
    currentUserId: String,
    isHost: Boolean,
    isInVoice: Boolean,
    speakingAgoraUids: Set<Int>,
    pulseAlpha: Float,
    onSwapSides: (() -> Unit)?
) {
    val colors = MorganTheme.colors
    val whiteSeat = seats.firstOrNull { it.badgeText == "W" || it.colorLabel.equals("White", true) }
    val blackSeat = seats.firstOrNull { it.badgeText == "B" || it.colorLabel.equals("Black", true) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Sides",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                Text(
                    text = if (isHost) "Tap ⇄ to swap White & Black" else "Host assigns sides",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = if (isHost) colors.accentGold else colors.textSecondary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val chessIsNothing = colors.isNothing
                val whiteSlotAccent = if (chessIsNothing) {
                    com.example.ui.theme.nothingTokensFor(colors.isDark).inkPrimary
                } else {
                    colors.textPrimary
                }
                val blackSlotAccent = if (chessIsNothing) {
                    com.example.ui.theme.nothingTokensFor(colors.isDark).nothingRed
                } else {
                    colors.secondary
                }
                ChessSideSlotCard(
                    sideLabel = "WHITE",
                    sideColor = whiteSlotAccent,
                    seat = whiteSeat,
                    currentUserId = currentUserId,
                    isInVoice = isInVoice,
                    speakingAgoraUids = speakingAgoraUids,
                    pulseAlpha = pulseAlpha,
                    modifier = Modifier.weight(1f)
                )
                if (isHost && onSwapSides != null) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onSwapSides()
                        },
                        shape = CircleShape,
                        color = colors.primaryContainer,
                        border = BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chess_swap_sides_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Swap White and Black sides",
                                tint = colors.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "VS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.textSecondary
                    )
                }
                ChessSideSlotCard(
                    sideLabel = "BLACK",
                    sideColor = blackSlotAccent,
                    seat = blackSeat,
                    currentUserId = currentUserId,
                    isInVoice = isInVoice,
                    speakingAgoraUids = speakingAgoraUids,
                    pulseAlpha = pulseAlpha,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ChessSideSlotCard(
    sideLabel: String,
    sideColor: Color,
    seat: WaitingRoomSeat?,
    currentUserId: String,
    isInVoice: Boolean,
    speakingAgoraUids: Set<Int>,
    pulseAlpha: Float,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isSpeaking = seat != null && isInVoice && speakingAgoraUids.contains(VoiceCallManager.toAgoraUid(seat.uid))
    val ringColor by animateColorAsState(
        targetValue = if (seat != null) sideColor else colors.hairline.copy(alpha = 0.5f),
        animationSpec = tween(220),
        label = "chess_slot_ring_$sideLabel"
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(if (isSpeaking) 2.2.dp else 1.2.dp, if (isSpeaking) colors.secondary.copy(alpha = pulseAlpha) else ringColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = sideColor.copy(alpha = 0.22f)
            ) {
                Text(
                    text = sideLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            if (seat != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(2.2.dp, sideColor, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    MorganSquircleAvatar(
                        name = seat.displayName,
                        photoUrl = seat.avatarUrl,
                        size = 38.dp
                    )
                }
                Text(
                    text = if (seat.uid == currentUserId) "${seat.displayName} (You)" else seat.displayName,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = "Open slot",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
