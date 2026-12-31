package com.example.ludo

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.data.FeedbackManager
import com.example.data.VoiceCallManager
import com.example.games.FirstTurnMode
import com.example.games.LudoMiniCornerPreview
import com.example.games.RoomSeatChangeEvent
import com.example.games.WAITING_QUICK_CHIPS
import com.example.games.WaitingRoomChatBubble
import com.example.games.WaitingRoomChatMessage
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.MorganCachedImage
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.morganEngraving
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LUDO_SLOT_CARD_HEIGHT = 116.dp
private val LUDO_SLOT_GRID_GAP = 10.dp
private val LUDO_SLOT_CORNER_RADIUS = 18.dp
private val LUDO_AVATAR_SIZE = 44.dp

/**
 * Upgraded 3-zone Ludo Waiting Room layout engineered for zero vertical jumping
 * across rapid 2 → 3 → 4 → 5 → 6 player joins on ~360dp narrow portrait phones
 * (Redmi 10 baseline) with White Nothing OS (Ceramic Matte + Lucent Glass) default
 * and high-contrast Dark OLED support.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LudoWaitingRoomLayout(
    roomCode: String,
    modeLabel: String,
    maxPlayers: Int,
    houseRuleBadges: List<String>,
    rivalryBadgeText: String?,
    voiceChannelId: String,
    currentUserId: String,
    currentUserName: String,
    hostUid: String,
    hostName: String,
    slots: List<LudoWaitingSlot>,
    seatInitials: Map<Int, String>,
    messages: List<WaitingRoomChatMessage>,
    lastSeatChange: RoomSeatChangeEvent?,
    firstTurnMode: FirstTurnMode?,
    onToggleFirstTurnMode: (() -> Unit)?,
    onBack: () -> Unit,
    onInviteFriends: () -> Unit,
    onSendMessage: (text: String, stickerId: String) -> Unit,
    onStartMatch: () -> Unit,
    onLeaveRoom: () -> Unit,
    onCopyCodeFeedback: () -> Unit,
    onTapPlayerSeat: (LudoWaitingSlot.Filled) -> Unit,
    onSwapPlayers: (uidA: String, uidB: String) -> Unit,
    onRemovePlayer: ((uid: String) -> Unit)?,
    modeBadgeText: String? = null,
    onOpenModeRules: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isNothing = colors.isNothing
    val nt = nothingTokensFor(colors.isDark)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val speakingAgoraUids by VoiceCallManager.speakingAgoraUidsFlow.collectAsStateWithLifecycle()

    val safeMaxPlayers = maxPlayers.coerceIn(2, 6)
    val filledSlots = remember(slots) { slots.filterIsInstance<LudoWaitingSlot.Filled>() }
    val activeCount = filledSlots.size
    val isHost = currentUserId.isNotBlank() && currentUserId == hostUid
    val isInVoice = voiceState.isInChannel(voiceChannelId)
    val canStart = activeCount >= 2

    val cardFill = if (isNothing) nt.surfaceCard else colors.surface
    val glassFill = if (isNothing) nt.surfaceLucent else colors.surfaceElevated.copy(alpha = 0.72f)
    val recessedFill = if (isNothing) nt.surfaceLow else colors.surfaceElevated
    val hairlineColor = if (isNothing) nt.hairline else colors.hairline.copy(alpha = 0.7f)
    val inkPrimary = if (isNothing) nt.inkPrimary else colors.textPrimary
    val inkSecondary = if (isNothing) nt.inkSecondary else colors.textSecondary
    val inkTertiary = if (isNothing) nt.inkTertiary else colors.textSecondary.copy(alpha = 0.78f)
    val accentFill = if (isNothing) nt.nothingRed else colors.primary
    val accentText = if (isNothing) nt.nothingRedText else colors.primary
    val liveGreen = if (isNothing) nt.sageGreenTint else colors.secondary

    var codeCopied by remember(roomCode) { mutableStateOf(false) }
    var swapSourceUid by remember(roomCode) { mutableStateOf<String?>(null) }
    var showChatSheet by remember(roomCode) { mutableStateOf(false) }
    var showLeaveDialog by remember(roomCode) { mutableStateOf(false) }
    var seenMessageCount by remember(roomCode) { mutableIntStateOf(messages.size) }
    var initialSeatChangeSeq by remember(roomCode) { mutableStateOf(lastSeatChange?.seq) }
    var activeSeatToastText by remember(roomCode) { mutableStateOf<String?>(null) }
    var lastStartClickMs by remember(roomCode) { mutableLongStateOf(0L) }

    val unreadChatCount = if (showChatSheet) 0 else (messages.size - seenMessageCount).coerceAtLeast(0)
    LaunchedEffect(showChatSheet, messages.size) {
        if (showChatSheet) {
            seenMessageCount = messages.size
        }
    }

    LaunchedEffect(codeCopied) {
        if (codeCopied) {
            delay(1_800L)
            codeCopied = false
        }
    }

    LaunchedEffect(lastSeatChange?.seq, lastSeatChange?.summary) {
        val evt = lastSeatChange ?: return@LaunchedEffect
        val baseline = initialSeatChangeSeq
        if (baseline == null) {
            initialSeatChangeSeq = evt.seq
            return@LaunchedEffect
        }
        if (evt.seq <= baseline) return@LaunchedEffect
        initialSeatChangeSeq = evt.seq
        val msg = if (currentUserId in evt.affectedUids && evt.summary.isNotBlank()) {
            "Updated: ${evt.summary}"
        } else {
            evt.summary
        }
        if (msg.isNotBlank()) {
            activeSeatToastText = msg
            delay(2_400L)
            if (activeSeatToastText == msg) activeSeatToastText = null
        }
    }

    LaunchedEffect(filledSlots, isHost) {
        if (!isHost || filledSlots.size < 2) {
            swapSourceUid = null
        } else if (swapSourceUid != null && filledSlots.none { it.uid == swapSourceUid }) {
            swapSourceUid = null
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            VoiceCallManager.joinChannel(
                channelId = voiceChannelId,
                contextLabel = "Ludo #$roomCode",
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
                    contextLabel = "Ludo #$roomCode",
                    firebaseUid = currentUserId,
                    displayName = currentUserName.ifBlank { "Player" },
                    defaultSpeaker = true
                )
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "ludo_lobby_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ludo_lobby_pulse_alpha"
    )

    val swapSourceSlot = filledSlots.firstOrNull { it.uid == swapSourceUid }
    val helperLineText = remember(activeCount, safeMaxPlayers, isHost, hostName) {
        ludoWaitingRoomHelperText(
            playerCount = activeCount,
            maxPlayers = safeMaxPlayers,
            isHost = isHost,
            hostName = hostName
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isNothing) nt.bgBase else colors.canvas)
            .morganEngraving(colors)
            .safeCutoutTopPadding(extraTop = 8.dp)
    ) {
        // ─────────────────────────────────────────────────────────────────────
        // ZONE 1: Fixed Compact Top Header & Room Code Card
        // ─────────────────────────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top bar: Back | Title + fixed-width X/Y counter | Voice | Chat
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onBack()
                    },
                    shape = CircleShape,
                    color = cardFill,
                    border = BorderStroke(1.dp, hairlineColor),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("waiting_room_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = inkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                ) {
                    Text(
                        text = "LUDO LOBBY",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            letterSpacing = 0.6.sp
                        ),
                        color = inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$modeLabel · ${safeMaxPlayers}P Room",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 10.5.sp
                        ),
                        color = inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Fixed-width tabular player counter so "1 / 4" -> "4 / 4" never shifts neighbors
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = recessedFill,
                    border = BorderStroke(1.dp, hairlineColor),
                    modifier = Modifier.widthIn(min = 54.dp)
                ) {
                    Text(
                        text = "$activeCount / $safeMaxPlayers",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ).withTabularDigits(),
                        color = inkPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }

                // Voice toggle button (48dp touch target)
                Surface(
                    onClick = { toggleVoice() },
                    shape = CircleShape,
                    color = if (isInVoice) liveGreen.copy(alpha = 0.18f) else cardFill,
                    border = BorderStroke(
                        width = if (isInVoice) 1.4.dp else 1.dp,
                        color = if (isInVoice) liveGreen else hairlineColor
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("waiting_room_voice_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isInVoice && voiceState.isMuted) {
                                Icons.Rounded.MicOff
                            } else {
                                Icons.Rounded.Mic
                            },
                            contentDescription = if (isInVoice) "Leave Live Voice" else "Join Live Voice",
                            tint = if (isInVoice) liveGreen else inkSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Room Chat button with live unread dot (48dp touch target)
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showChatSheet = true
                            seenMessageCount = messages.size
                        },
                        shape = CircleShape,
                        color = cardFill,
                        border = BorderStroke(1.dp, hairlineColor),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("waiting_room_chat_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = "Open Room Chat",
                                tint = inkPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (unreadChatCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(accentFill),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = unreadChatCount.coerceAtMost(9).toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Room Code + Copy (inline "Copied") + Invite card
            Surface(
                shape = RoundedCornerShape(LUDO_SLOT_CORNER_RADIUS),
                color = cardFill,
                border = BorderStroke(1.dp, hairlineColor),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Room code display + one-tap inline Copy
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = recessedFill,
                            border = BorderStroke(1.dp, hairlineColor),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.padding(vertical = 5.dp)) {
                                    Text(
                                        text = "ROOM CODE",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontSize = 9.sp,
                                            letterSpacing = 1.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = inkTertiary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = roomCode,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp,
                                            letterSpacing = 3.sp
                                        ).withTabularDigits(),
                                        color = inkPrimary,
                                        maxLines = 1
                                    )
                                }

                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        clipboard.setText(AnnotatedString(roomCode))
                                        codeCopied = true
                                        onCopyCodeFeedback()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (codeCopied) liveGreen.copy(alpha = 0.16f) else cardFill,
                                    border = BorderStroke(
                                        1.dp,
                                        if (codeCopied) liveGreen.copy(alpha = 0.6f) else hairlineColor
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("waiting_room_copy_code")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (codeCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                            contentDescription = if (codeCopied) "Room code copied" else "Copy room code",
                                            tint = if (codeCopied) liveGreen else inkPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (codeCopied) "Copied" else "Copy",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.5.sp
                                            ),
                                            color = if (codeCopied) liveGreen else inkPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Invite button (>= 48dp height)
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onInviteFriends()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isNothing) inkPrimary else colors.primaryContainer,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("waiting_room_invite_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = "Invite friends",
                                    tint = if (isNothing) nt.bgBase else colors.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Invite",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    ),
                                    color = if (isNothing) nt.bgBase else colors.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Compact fixed-height read-only mode badge + rules info + house rule chips
                    if (houseRuleBadges.isNotEmpty() || !rivalryBadgeText.isNullOrBlank() || !modeBadgeText.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("waiting_room_house_rules_row"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!modeBadgeText.isNullOrBlank()) {
                                    val isAlphaBadge = modeBadgeText.startsWith("Alpha", ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isAlphaBadge) nt.nothingRed.copy(alpha = 0.14f) else inkPrimary.copy(alpha = 0.10f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isAlphaBadge) nt.nothingRed.copy(alpha = 0.6f) else hairlineColor
                                        ),
                                        modifier = Modifier.testTag("waiting_room_mode_badge")
                                    ) {
                                        Text(
                                            text = modeBadgeText.uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = if (isAlphaBadge) nt.nothingRed else inkPrimary,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (!rivalryBadgeText.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = accentFill.copy(alpha = 0.12f),
                                        border = BorderStroke(0.9.dp, accentFill.copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("waiting_room_rivalry_badge")
                                    ) {
                                        Text(
                                            text = rivalryBadgeText,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = accentText,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                houseRuleBadges.forEach { badge ->
                                    if (badge.equals(modeBadgeText, ignoreCase = true)) return@forEach
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = recessedFill,
                                        border = BorderStroke(0.9.dp, hairlineColor)
                                    ) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ).withTabularDigits(),
                                            color = inkSecondary,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            if (onOpenModeRules != null) {
                                IconButton(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onOpenModeRules()
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("waiting_room_mode_rules_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = "Mode rules and descriptions",
                                        tint = inkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ─────────────────────────────────────────────────────────────────────
        // ZONE 2: Fixed-Height 2-Column Player Slot Grid (center, scroll fallback)
        // ─────────────────────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Single non-wrapping roster meta row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "PLAYERS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 1.1.sp
                        ),
                        color = inkSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = if (isHost) "Tap card for color · ⇄ swaps" else "Host assigns colors",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = if (isHost) accentText else inkTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Fixed-height symmetric 2-column grid (odd count centered at half width)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val slotWidth = ((maxWidth - LUDO_SLOT_GRID_GAP) / 2f).coerceAtLeast(120.dp)
                    val rows = remember(slots) { slots.chunked(2) }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(LUDO_SLOT_GRID_GAP)
                    ) {
                        rows.forEachIndexed { rowIndex, rowSlots ->
                            key("ludo_slot_row_$rowIndex") {
                                if (rowSlots.size == 1) {
                                    // Odd final slot (3P, 5P): centered at exact half-width
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LudoWaitingSlotCardItem(
                                            slot = rowSlots[0],
                                            isViewerHost = isHost,
                                            canSwap = filledSlots.size >= 2,
                                            isSwapSource = (rowSlots[0] as? LudoWaitingSlot.Filled)?.uid == swapSourceUid,
                                            isSpeaking = (rowSlots[0] as? LudoWaitingSlot.Filled)?.let {
                                                isInVoice && speakingAgoraUids.contains(VoiceCallManager.toAgoraUid(it.uid))
                                            } ?: false,
                                            pulseAlpha = pulseAlpha,
                                            cardFill = cardFill,
                                            glassFill = glassFill,
                                            recessedFill = recessedFill,
                                            hairlineColor = hairlineColor,
                                            inkPrimary = inkPrimary,
                                            inkSecondary = inkSecondary,
                                            inkTertiary = inkTertiary,
                                            accentText = accentText,
                                            accentFill = accentFill,
                                            liveGreen = liveGreen,
                                            onTapCard = { filled ->
                                                val source = swapSourceUid
                                                if (isHost && source != null) {
                                                    if (source != filled.uid) {
                                                        FeedbackManager.playUiTap()
                                                        onSwapPlayers(source, filled.uid)
                                                    }
                                                    swapSourceUid = null
                                                } else if (isHost) {
                                                    FeedbackManager.playUiTap()
                                                    onTapPlayerSeat(filled)
                                                }
                                            },
                                            onTapSwap = { filled ->
                                                if (!isHost) return@LudoWaitingSlotCardItem
                                                val source = swapSourceUid
                                                when {
                                                    source == null -> {
                                                        FeedbackManager.playUiTap()
                                                        swapSourceUid = filled.uid
                                                    }
                                                    source == filled.uid -> {
                                                        FeedbackManager.playUiTap()
                                                        swapSourceUid = null
                                                    }
                                                    else -> {
                                                        FeedbackManager.playUiTap()
                                                        onSwapPlayers(source, filled.uid)
                                                        swapSourceUid = null
                                                    }
                                                }
                                            },
                                            onRemovePlayer = onRemovePlayer,
                                            modifier = Modifier
                                                .width(slotWidth)
                                                .height(LUDO_SLOT_CARD_HEIGHT)
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(LUDO_SLOT_GRID_GAP)
                                    ) {
                                        rowSlots.forEach { slot ->
                                            LudoWaitingSlotCardItem(
                                                slot = slot,
                                                isViewerHost = isHost,
                                                canSwap = filledSlots.size >= 2,
                                                isSwapSource = (slot as? LudoWaitingSlot.Filled)?.uid == swapSourceUid,
                                                isSpeaking = (slot as? LudoWaitingSlot.Filled)?.let {
                                                    isInVoice && speakingAgoraUids.contains(VoiceCallManager.toAgoraUid(it.uid))
                                                } ?: false,
                                                pulseAlpha = pulseAlpha,
                                                cardFill = cardFill,
                                                glassFill = glassFill,
                                                recessedFill = recessedFill,
                                                hairlineColor = hairlineColor,
                                                inkPrimary = inkPrimary,
                                                inkSecondary = inkSecondary,
                                                inkTertiary = inkTertiary,
                                                accentText = accentText,
                                                accentFill = accentFill,
                                                liveGreen = liveGreen,
                                                onTapCard = { filled ->
                                                    val source = swapSourceUid
                                                    if (isHost && source != null) {
                                                        if (source != filled.uid) {
                                                            FeedbackManager.playUiTap()
                                                            onSwapPlayers(source, filled.uid)
                                                        }
                                                        swapSourceUid = null
                                                    } else if (isHost) {
                                                        FeedbackManager.playUiTap()
                                                        onTapPlayerSeat(filled)
                                                    }
                                                },
                                                onTapSwap = { filled ->
                                                    if (!isHost) return@LudoWaitingSlotCardItem
                                                    val source = swapSourceUid
                                                    when {
                                                        source == null -> {
                                                            FeedbackManager.playUiTap()
                                                            swapSourceUid = filled.uid
                                                        }
                                                        source == filled.uid -> {
                                                            FeedbackManager.playUiTap()
                                                            swapSourceUid = null
                                                        }
                                                        else -> {
                                                            FeedbackManager.playUiTap()
                                                            onSwapPlayers(source, filled.uid)
                                                            swapSourceUid = null
                                                        }
                                                    }
                                                },
                                                onRemovePlayer = onRemovePlayer,
                                                modifier = Modifier
                                                    .width(slotWidth)
                                                    .height(LUDO_SLOT_CARD_HEIGHT)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live corner map preview directly beneath the fixed slot grid
                LudoMiniCornerPreview(
                    maxPlayers = safeMaxPlayers,
                    seatInitials = seatInitials,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))
            }

            // Floating overlay banners (swap prompt & seat-change toast) — zero vertical shift!
            val showSwapBanner = swapSourceSlot != null
            val showToastBanner = !activeSeatToastText.isNullOrBlank() && !showSwapBanner
            androidx.compose.animation.AnimatedVisibility(
                visible = showSwapBanner || showToastBanner,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 2.dp)
            ) {
                if (showSwapBanner && swapSourceSlot != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isNothing) nt.surfaceGlass else colors.primaryContainer,
                        border = BorderStroke(1.2.dp, accentFill.copy(alpha = 0.7f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("waiting_room_swap_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tap another player to swap with ${swapSourceSlot.displayName}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { swapSourceUid = null },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("waiting_room_swap_cancel")
                            ) {
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accentText
                                )
                            }
                        }
                    }
                } else if (showToastBanner) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isNothing) nt.surfaceGlass else colors.surfaceElevated,
                        border = BorderStroke(1.dp, hairlineColor),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("waiting_room_seat_change_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = accentText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = activeSeatToastText.orEmpty(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // ─────────────────────────────────────────────────────────────────────
        // ZONE 3: Pinned Bottom Action Bar with Reserved Fixed-Height Helper Line
        // ─────────────────────────────────────────────────────────────────────
        Surface(
            color = if (isNothing) nt.surfaceGlass else colors.surface,
            border = BorderStroke(0.dp, Color.Transparent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.dp, Color.Transparent)
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(hairlineColor)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Reserved fixed-height line prevents button jump when status changes
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = helperLineText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp
                            ).withTabularDigits(),
                            color = if (canStart && isHost) inkPrimary else inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("ludo_waiting_helper_line")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                showLeaveDialog = true
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = cardFill,
                            border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("waiting_room_leave_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                                    contentDescription = "Leave room",
                                    tint = colors.danger,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "Leave",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    ),
                                    color = colors.danger,
                                    maxLines = 1
                                )
                            }
                        }

                        if (isHost) {
                            if (firstTurnMode != null && onToggleFirstTurnMode != null) {
                                Surface(
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onToggleFirstTurnMode()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = cardFill,
                                    border = BorderStroke(1.dp, hairlineColor),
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
                                            text = "1ST TURN",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = GeistMonoFontFamily,
                                                fontSize = 8.sp,
                                                letterSpacing = 0.5.sp
                                            ),
                                            color = inkTertiary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = firstTurnMode.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            ),
                                            color = inkPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastStartClickMs < 650L) return@Button
                                    lastStartClickMs = now
                                    FeedbackManager.playUiTap()
                                    onStartMatch()
                                },
                                enabled = canStart,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentFill,
                                    contentColor = Color.White,
                                    disabledContainerColor = recessedFill,
                                    disabledContentColor = inkTertiary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("waiting_room_start_match_button")
                            ) {
                                Text(
                                    text = "Start Game",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = recessedFill,
                                border = BorderStroke(1.dp, hairlineColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = "Waiting for host…",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        ),
                                        color = inkSecondary,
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

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = cardFill,
            title = {
                Text(
                    text = if (isHost) "Leave lobby?" else "Leave room #$roomCode?",
                    color = inkPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isHost) {
                        "Leaving will exit this waiting room for you. Other players will stay until the room closes."
                    } else {
                        "Your seat will open up for another player to join."
                    },
                    color = inkSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveRoom()
                    },
                    modifier = Modifier.testTag("waiting_room_leave_confirm")
                ) {
                    Text("Leave", color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text("Stay", color = inkPrimary)
                }
            }
        )
    }

    if (showChatSheet) {
        LudoWaitingRoomChatSheet(
            roomCode = roomCode,
            currentUserId = currentUserId,
            messages = messages,
            filledSlots = filledSlots,
            onSendMessage = onSendMessage,
            onDismiss = { showChatSheet = false }
        )
    }
}

@Composable
private fun LudoWaitingSlotCardItem(
    slot: LudoWaitingSlot,
    isViewerHost: Boolean,
    canSwap: Boolean,
    isSwapSource: Boolean,
    isSpeaking: Boolean,
    pulseAlpha: Float,
    cardFill: Color,
    glassFill: Color,
    recessedFill: Color,
    hairlineColor: Color,
    inkPrimary: Color,
    inkSecondary: Color,
    inkTertiary: Color,
    accentText: Color,
    accentFill: Color,
    liveGreen: Color,
    onTapCard: (LudoWaitingSlot.Filled) -> Unit,
    onTapSwap: (LudoWaitingSlot.Filled) -> Unit,
    onRemovePlayer: ((String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val appear = remember(slot.key) { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(slot.key, reducedMotion) {
        if (reducedMotion) {
            appear.snapTo(1f)
        } else {
            appear.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
            )
        }
    }

    val animatedModifier = modifier.graphicsLayer {
        val t = appear.value
        alpha = t
        val scale = 0.96f + 0.04f * t
        scaleX = scale
        scaleY = scale
    }

    key(slot.key) {
        when (slot) {
            is LudoWaitingSlot.Filled -> {
                val seatColor = LudoSeat.fromIndex(slot.seatIndex).color
                val animatedSeatColor by animateColorAsState(
                    targetValue = seatColor,
                    animationSpec = tween(180),
                    label = "ludo_slot_color_${slot.uid}"
                )
                val borderColor = when {
                    isSwapSource -> accentFill.copy(alpha = pulseAlpha)
                    isSpeaking -> liveGreen.copy(alpha = pulseAlpha)
                    else -> hairlineColor
                }
                val statusLabel = when {
                    slot.isHost -> "Host"
                    !slot.isOnline -> "Offline"
                    slot.isReady -> "Ready"
                    else -> "Joined"
                }
                val statusTint = when {
                    slot.isHost -> accentText
                    !slot.isOnline -> inkTertiary
                    else -> liveGreen
                }

                Surface(
                    shape = RoundedCornerShape(LUDO_SLOT_CORNER_RADIUS),
                    color = if (isSwapSource) accentFill.copy(alpha = 0.08f) else cardFill,
                    border = BorderStroke(
                        width = if (isSwapSource || isSpeaking) 1.8.dp else 1.dp,
                        color = borderColor
                    ),
                    modifier = animatedModifier
                        .clip(RoundedCornerShape(LUDO_SLOT_CORNER_RADIUS))
                        .clickable(enabled = isViewerHost) { onTapCard(slot) }
                        .testTag("waiting_roster_row_${slot.uid}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 6.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Top Row (48dp height for exact non-overlapping touch targets)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(start = 10.dp, end = if (isViewerHost && canSwap) 0.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LudoSlotCircularAvatar(
                                name = slot.displayName,
                                photoUrl = slot.photoUrl,
                                ringColor = animatedSeatColor,
                                isOnline = slot.isOnline,
                                fallbackColor = recessedFill,
                                inkColor = inkPrimary
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (isViewerHost && canSwap) {
                                IconButton(
                                    onClick = { onTapSwap(slot) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("waiting_roster_swap_${slot.uid}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(if (isSwapSource) accentFill.copy(alpha = 0.16f) else recessedFill)
                                            .border(
                                                width = 0.9.dp,
                                                color = if (isSwapSource) accentFill else hairlineColor,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = "Swap ${slot.displayName}",
                                            tint = if (isSwapSource) accentText else inkPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                if (!slot.isHost && onRemovePlayer != null) {
                                    IconButton(
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onRemovePlayer(slot.uid)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("waiting_roster_remove_${slot.uid}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove ${slot.displayName}",
                                            tint = inkSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = recessedFill,
                                    border = BorderStroke(0.8.dp, hairlineColor)
                                ) {
                                    Text(
                                        text = slot.seatPositionLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ).withTabularDigits(),
                                        color = inkSecondary,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        // Middle Row: 1-line ellipsized name + optional "You" indicator
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = slot.displayName,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                ),
                                color = inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (slot.isLocalUser) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = recessedFill,
                                    border = BorderStroke(0.8.dp, hairlineColor)
                                ) {
                                    Text(
                                        text = "You",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = inkSecondary,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        // Bottom Row: fixed-height status + color chip row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = statusTint.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = statusTint,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(animatedSeatColor)
                                )
                                Text(
                                    text = slot.colorLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = inkSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            is LudoWaitingSlot.Empty -> {
                val dashColor = hairlineColor
                val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f) }
                Box(
                    modifier = animatedModifier
                        .clip(RoundedCornerShape(LUDO_SLOT_CORNER_RADIUS))
                        .background(glassFill)
                        .testTag("waiting_roster_empty_${slot.slotIndex}"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 1.2.dp.toPx()
                        val r = LUDO_SLOT_CORNER_RADIUS.toPx() - strokePx / 2f
                        drawRoundRect(
                            color = dashColor,
                            topLeft = Offset(strokePx / 2f, strokePx / 2f),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = strokePx, pathEffect = dashEffect)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(LUDO_AVATAR_SIZE)
                                .clip(CircleShape)
                                .background(recessedFill.copy(alpha = 0.7f))
                                .border(1.dp, hairlineColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Open player slot",
                                tint = inkTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "Waiting…",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = inkTertiary,
                            maxLines = 1
                        )
                        Text(
                            text = "#${slot.slotIndex + 1} · ${slot.expectedColorLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 9.5.sp
                            ).withTabularDigits(),
                            color = inkTertiary.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LudoSlotCircularAvatar(
    name: String,
    photoUrl: String,
    ringColor: Color,
    isOnline: Boolean,
    fallbackColor: Color,
    inkColor: Color
) {
    val initials = remember(name) {
        val parts = name.trim().removePrefix("@").split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.isEmpty() -> "P"
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> "${parts[0].first()}${parts[1].first()}".uppercase()
        }
    }
    Box(
        modifier = Modifier.size(LUDO_AVATAR_SIZE),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .border(2.5.dp, ringColor, CircleShape)
                .padding(3.dp)
                .clip(CircleShape)
                .background(fallbackColor),
            contentAlignment = Alignment.Center
        ) {
            if (photoUrl.isNotBlank()) {
                MorganCachedImage(
                    url = photoUrl,
                    targetSizeDp = 38.dp,
                    contentDescription = "$name avatar",
                    contentScale = ContentScale.Crop,
                    useAvatarBuckets = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    fallback = {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            ),
                            color = inkColor,
                            maxLines = 1
                        )
                    }
                )
            } else {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    ),
                    color = inkColor,
                    maxLines = 1
                )
            }
        }
        if (!isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(inkColor.copy(alpha = 0.45f))
                    .border(1.5.dp, Color.White, CircleShape)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LudoWaitingRoomChatSheet(
    roomCode: String,
    currentUserId: String,
    messages: List<WaitingRoomChatMessage>,
    filledSlots: List<LudoWaitingSlot.Filled>,
    onSendMessage: (text: String, stickerId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val isNothing = colors.isNothing
    val nt = nothingTokensFor(colors.isDark)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val chatListState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    var draftText by remember(roomCode) { mutableStateOf("") }
    var showStickerTray by remember(roomCode) { mutableStateOf(false) }
    var lastSendClickMs by remember(roomCode) { mutableLongStateOf(0L) }

    val inkPrimary = if (isNothing) nt.inkPrimary else colors.textPrimary
    val inkSecondary = if (isNothing) nt.inkSecondary else colors.textSecondary
    val cardFill = if (isNothing) nt.surfaceCard else colors.surface
    val recessedFill = if (isNothing) nt.surfaceLow else colors.surfaceElevated
    val hairlineColor = if (isNothing) nt.hairline else colors.hairline.copy(alpha = 0.7f)
    val accentFill = if (isNothing) nt.nothingRed else colors.primary

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            runCatching { chatListState.animateScrollToItem(messages.lastIndex) }
        }
    }

    fun dispatchDraft() {
        val now = SystemClock.elapsedRealtime()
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cardFill,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 520.dp)
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.ime)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Room Chat",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ),
                        color = inkPrimary
                    )
                    Text(
                        text = "Carries into match #$roomCode",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close chat",
                        tint = inkSecondary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(hairlineColor)
            )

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
                            text = "Say hi while waiting for friends to join…",
                            style = MaterialTheme.typography.bodySmall,
                            color = inkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        state = chatListState,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = messages,
                            key = { it.id }
                        ) { msg ->
                            val seatColor = filledSlots.firstOrNull { it.uid == msg.senderUid }?.let {
                                LudoSeat.fromIndex(it.seatIndex).color
                            } ?: accentFill
                            WaitingRoomChatBubble(
                                msg = msg,
                                isMine = msg.senderUid == currentUserId,
                                senderColor = seatColor,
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

            AnimatedVisibility(visible = showStickerTray) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(recessedFill)
                ) {
                    items(KineticStickerPack.all.take(12), key = { it.id }) { sticker ->
                        Box(
                            modifier = Modifier
                                .size(68.dp)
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WAITING_QUICK_CHIPS.forEach { chipText ->
                    Surface(
                        onClick = {
                            FeedbackManager.playMessageSent()
                            onSendMessage(chipText, "")
                        },
                        shape = CircleShape,
                        color = recessedFill,
                        border = BorderStroke(1.dp, hairlineColor)
                    ) {
                        Text(
                            text = chipText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            ),
                            color = inkPrimary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 10.dp, top = 2.dp),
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
                        tint = if (showStickerTray) accentFill else inkSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = recessedFill,
                    border = BorderStroke(1.dp, hairlineColor),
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
                                text = "Message the room…",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = inkSecondary,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = draftText,
                            onValueChange = { draftText = it.take(240) },
                            maxLines = 3,
                            cursorBrush = SolidColor(accentFill),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = inkPrimary,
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
                    color = if (draftText.isNotBlank()) accentFill else recessedFill,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("waiting_room_chat_send")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send message",
                            tint = if (draftText.isNotBlank()) Color.White else inkSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}
