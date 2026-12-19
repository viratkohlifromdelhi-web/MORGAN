package com.example.games

import com.example.ui.theme.morganEngraving
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontFamily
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
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding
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
    val badgeText: String = ""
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

private val WAITING_QUICK_CHIPS = listOf(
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
    val chatListState = rememberLazyListState()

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
        val clean = draftText.trim()
        if (clean.isEmpty()) return
        FeedbackManager.playMessageSent()
        onSendMessage(clean, "")
        draftText = ""
        showStickerTray = false
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    LaunchedEffect(messages.size) {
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
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Compact Room Header Card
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
                                fontFamily = DisplayFontFamily,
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
                            .height(38.dp)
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
                                color = if (isInVoice) colors.secondary else colors.textPrimary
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
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 5.sp
                                    ),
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
                                    .size(36.dp)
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

        // 2. Compact Seated Players Strip (~84dp)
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
                val speakingAgoraUids by VoiceCallManager.speakingAgoraUidsFlow.collectAsStateWithLifecycle()
                val slotsCount = maxPlayers.coerceIn(2, 4)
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
                            fontFamily = DisplayFontFamily,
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
                            items(messages, key = { it.id }) { msg ->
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
                        items(KineticStickerPack.all.take(12), key = { it.id }) { sticker ->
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

                // Quick-Ping Chips Row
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

                // Waiting Room Chat Composer (52dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showStickerTray = !showStickerTray
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "Stickers",
                            tint = if (showStickerTray) colors.primary else colors.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it.take(240) },
                        placeholder = {
                            Text(
                                text = "Message the room...",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.textPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline.copy(alpha = 0.75f),
                            focusedContainerColor = colors.surfaceElevated,
                            unfocusedContainerColor = colors.surfaceElevated
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { dispatchDraft() }),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("waiting_room_chat_input")
                    )
                    Surface(
                        onClick = { dispatchDraft() },
                        shape = CircleShape,
                        color = if (draftText.isNotBlank()) colors.primary else colors.surfaceElevated,
                        modifier = Modifier
                            .size(46.dp)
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

        // 4. Sticky Bottom Host / Guest Action Bar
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
                MorganPillButton(
                    text = if (canStart) "Start Match" else "Waiting for 1 more player...",
                    enabled = canStart,
                    onClick = {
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

@Composable
private fun WaitingRoomChatBubble(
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
