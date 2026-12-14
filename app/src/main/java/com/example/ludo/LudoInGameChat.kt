package com.example.ludo

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.R
import com.example.data.FeedbackManager
import com.example.data.MediaStorageService
import com.example.ui.GifPickerState
import com.example.ui.GifStickerSheet
import com.example.ui.components.KineticStickerCategory
import com.example.ui.components.KineticStickerMiniPill
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.rememberMorganGifImageLoader
import com.example.ui.components.rememberShimmerModifier
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.sp

val LUDO_EMOJI_REACTIONS = listOf(
    "🙏",
    "🔥",
    "💀",
    "😂",
    "😤",
    "👏"
)

private const val EMOJI_REACTION_COOLDOWN_MS = 800L

/**
 * Compact 50.dp 6-Emoji Reaction Dock for Portrait / Phone Ludo mode.
 * Sits inside Scaffold(bottomBar = ...) cleanly below the bottom Player HUD row
 * with zero text pills and zero board overlap.
 */
@Composable
fun LudoInGameChatBottomBar(
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    isChatExpandedFlow: StateFlow<Boolean>,
    unreadCountFlow: StateFlow<Int>,
    onToggleExpanded: () -> Unit,
    onSendQuickReaction: (String) -> Unit,
    onSendBoardReaction: (String) -> Unit = onSendQuickReaction,
    onSendSoundboardSting: (LudoSoundboardSting) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isExpanded by isChatExpandedFlow.collectAsStateWithLifecycle()
    val unreadCount by unreadCountFlow.collectAsStateWithLifecycle()
    val colors = MorganTheme.colors

    var lastReactionSentMs by remember { mutableStateOf(0L) }
    var lastStingSentMs by remember { mutableStateOf(0L) }
    var showSoundboardStrip by remember { mutableStateOf(false) }
    val hasUnreadGlow = unreadCount > 0 && !isExpanded

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = if (colors.isDark) Color(0xF526221E) else colors.surface.copy(alpha = 0.98f),
            shape = RoundedCornerShape(25.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (showSoundboardStrip) {
                    Color(0xFFF59E0B).copy(alpha = 0.65f)
                } else if (colors.isDark) {
                    Color(0x24F5F0E6)
                } else {
                    colors.hairline
                }
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("ludo_emoji_reaction_dock")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showSoundboardStrip) {
                    // Scrollable 14-sound Google + Arcade Soundboard Strip
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(LudoSoundboardSting.entries, key = { it.key }) { sting ->
                            Surface(
                                onClick = {
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastStingSentMs >= 1_200L) {
                                        lastStingSentMs = now
                                        onSendSoundboardSting(sting)
                                    }
                                },
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .height(36.dp)
                                    .testTag("ludo_soundboard_${sting.key}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(text = sting.emoji, fontSize = 15.sp)
                                    Text(
                                        text = sting.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LUDO_EMOJI_REACTIONS.forEach { emoji ->
                            LudoEmojiReactionButton(
                                emoji = emoji,
                                isDarkSurface = colors.isDark,
                                onClick = {
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastReactionSentMs >= EMOJI_REACTION_COOLDOWN_MS) {
                                        lastReactionSentMs = now
                                        onSendBoardReaction(emoji)
                                    }
                                },
                                modifier = Modifier.testTag("ludo_quick_reaction_$emoji")
                            )
                        }
                    }
                }

                // Compact Mini Soundboard toggle button (🔊)
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        showSoundboardStrip = !showSoundboardStrip
                    },
                    shape = CircleShape,
                    color = if (showSoundboardStrip) {
                        Color(0xFFF59E0B).copy(alpha = 0.28f)
                    } else {
                        colors.surfaceElevated.copy(alpha = 0.72f)
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (showSoundboardStrip) Color(0xFFF59E0B) else colors.hairline
                    ),
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("ludo_soundboard_toggle_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (showSoundboardStrip) "😀" else "🔊",
                            fontSize = 16.sp
                        )
                    }
                }

                // Signature Terracotta-tinted circular chat sheet toggle with vivid unread badge
                Box(contentAlignment = Alignment.TopEnd) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onToggleExpanded()
                        },
                        shape = CircleShape,
                        color = colors.primary.copy(alpha = if (hasUnreadGlow) 0.28f else 0.18f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = colors.primary.copy(alpha = if (hasUnreadGlow) 0.85f else 0.48f)
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("ludo_chat_toggle_pill")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubble,
                                contentDescription = stringResource(R.string.ludo_chat_title),
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (hasUnreadGlow) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(colors.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (unreadCount > 9) "9" else unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                ),
                                color = colors.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LudoEmojiReactionButton(
    emoji: String,
    isDarkSurface: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "emoji_btn_scale"
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = colors.surfaceElevated,
        modifier = modifier
            .size(40.dp)
            .scale(scale)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = emoji,
                fontSize = 19.sp
            )
        }
    }
}

/**
 * Full In-Game Chat Drawer rendered as a dismissible Material 3 ModalBottomSheet
 * so normal board play always remains unobstructed until the player taps the chat bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LudoInGameChatModalSheet(
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    isChatExpandedFlow: StateFlow<Boolean>,
    replyTarget: LudoChatMessage? = null,
    onClearReplyTarget: () -> Unit = {},
    onSelectReplyTarget: (LudoChatMessage) -> Unit = {},
    onDismiss: () -> Unit,
    onSendQuickReaction: (String) -> Unit,
    onSendTextMessage: (text: String, replyToSender: String, replyToPreview: String) -> Unit
) {
    val isExpanded by isChatExpandedFlow.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    if (!isExpanded) return

    val chatMessages by chatMessagesFlow.collectAsStateWithLifecycle()
    val colors = MorganTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inputFocusRequester = remember { FocusRequester() }
    var draft by rememberSaveable { mutableStateOf("") }
    var showGifSheet by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val dismissClean: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(80L)
        runCatching { inputFocusRequester.requestFocus() }
        keyboardController?.show()
    }

    BackHandler(enabled = true) { dismissClean() }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val ludoBanterStickers = remember {
        KineticStickerPack.byCategory(KineticStickerCategory.LUDO_BANTER)
    }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)

    LaunchedEffect(imeBottom, chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    // Auto-focus reply composer when opened via tapping a floating Ludo message bubble
    LaunchedEffect(replyTarget?.id) {
        if (replyTarget != null) {
            runCatching { inputFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val sendDraft = {
        val clean = draft.trim().take(180)
        if (clean.isNotEmpty()) {
            val preview = replyTarget?.let { target ->
                if (target.isStickerOrGif) "Sticker" else target.text.take(60)
            }.orEmpty()
            val targetSender = replyTarget?.senderName.orEmpty()
            onSendTextMessage(clean, targetSender, preview)
            draft = ""
            onClearReplyTarget()
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = dismissClean,
        sheetState = sheetState,
        scrimColor = Color.Black.copy(alpha = 0.68f),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        modifier = Modifier.testTag("ludo_chat_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 420.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubble,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.ludo_chat_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = dismissClean,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_chat_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ludo_chat_close_desc),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (chatMessages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.ludo_chat_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 230.dp)
                ) {
                    items(
                        items = chatMessages,
                        key = { it.id },
                        contentType = { if (it.isQuickEmoji) "ludo_emoji" else "ludo_msg" }
                    ) { msg ->
                        LudoChatRow(
                            message = msg,
                            onTapToReply = { onSelectReplyTarget(msg) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Compact 6-emoji quick-tap strip right above the keyboard-first input bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LUDO_EMOJI_REACTIONS.forEach { emoji ->
                    LudoEmojiReactionButton(
                        emoji = emoji,
                        isDarkSurface = colors.isDark,
                        onClick = {
                            onSendQuickReaction(emoji)
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            onDismiss()
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick banter stickers row inside the sheet
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(
                    items = ludoBanterStickers,
                    key = { it.id },
                    contentType = { "ludo_sticker" }
                ) { sticker ->
                    KineticStickerMiniPill(
                        sticker = sticker,
                        modifier = Modifier.clickable {
                            onSendQuickReaction(sticker.stickerUrl)
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            onDismiss()
                        }
                    )
                }
            }

            if (replyTarget != null) {
                Spacer(modifier = Modifier.height(6.dp))
                LudoReplyPreviewBanner(
                    replyTarget = replyTarget,
                    onClear = onClearReplyTarget
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { showGifSheet = true },
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_chat_gif_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GifBox,
                            contentDescription = "Open GIF and Stickers picker",
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 180) draft = it },
                    placeholder = {
                        Text(
                            text = if (replyTarget != null) {
                                "Reply to ${replyTarget.senderName.ifBlank { "player" }}…"
                            } else {
                                stringResource(R.string.ludo_chat_input_placeholder)
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendDraft() }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(inputFocusRequester)
                        .testTag("ludo_chat_input")
                )
                Surface(
                    onClick = sendDraft,
                    enabled = draft.isNotBlank(),
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chats_send_desc),
                            tint = if (draft.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showGifSheet) {
        LudoGifPickerSheetHost(
            onDismiss = { showGifSheet = false },
            onSendGifOrSticker = { payload ->
                onSendQuickReaction(payload)
                showGifSheet = false
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
                onDismiss()
            }
        )
    }
}

@Composable
private fun LudoReplyPreviewBanner(
    replyTarget: LudoChatMessage,
    onClear: () -> Unit
) {
    val colors = MorganTheme.colors
    val seat = LudoSeat.fromIndex(replyTarget.seat)
    val preview = if (replyTarget.isStickerOrGif) "Sticker" else replyTarget.text.take(64)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, seat.color.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ludo_reply_preview_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = 26.dp)
                    .clip(CircleShape)
                    .background(seat.color)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Replying to ${replyTarget.senderName.ifBlank { seat.label }}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = seat.color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onClear,
                modifier = Modifier
                    .size(32.dp)
                    .testTag("ludo_reply_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel reply",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun LudoChatRow(
    message: LudoChatMessage,
    onTapToReply: () -> Unit = {}
) {
    val seat = LudoSeat.fromIndex(message.seat)
    val context = LocalContext.current
    val mediaUrl = message.resolvedStickerOrMediaUrl
    val sticker = remember(mediaUrl, message.text) {
        KineticStickerPack.resolveByUrl(mediaUrl.ifBlank { message.text })
    }
    val isRemoteMedia = sticker == null &&
        (mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://"))
    var retryNonce by remember(message.id) { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onTapToReply() }
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (message.replyToSender.isNotBlank() || message.replyToPreview.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                modifier = Modifier.padding(start = 4.dp)
            ) {
                Text(
                    text = "↩ ${message.replyToSender.ifBlank { "Player" }}: ${message.replyToPreview}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = seat.color.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, seat.color.copy(alpha = 0.85f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(seat.color)
                    )
                    Text(
                        text = message.senderName.take(14),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = seat.color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            when {
                sticker != null -> {
                    KineticStickerMiniPill(sticker = sticker)
                }
                isRemoteMedia -> {
                    val gifLoader = rememberMorganGifImageLoader()
                    val imageRequest = remember(mediaUrl, retryNonce) {
                        ImageRequest.Builder(context)
                            .data(mediaUrl)
                            .size(Size.ORIGINAL)
                            .crossfade(false)
                            .setParameter("retry", retryNonce, memoryCacheKey = null)
                            .build()
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.10f),
                        modifier = Modifier
                            .size(112.dp)
                            .testTag("ludo_gif_message_${message.id}")
                    ) {
                        SubcomposeAsyncImage(
                            model = imageRequest,
                            imageLoader = gifLoader,
                            contentDescription = "Sticker",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(rememberShimmerModifier())
                                )
                            },
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable { retryNonce++ }
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Sticker\nTap to retry",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        )
                    }
                }
                else -> {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Permanently docked Live In-Game Chat + Quick Reactions + Banter Stickers side panel
 * for Expanded Landscape tablets (e.g., Redmi Pad 2 Pro 12.1-inch).
 */
@Composable
fun LudoDockedChatPanel(
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    replyTarget: LudoChatMessage? = null,
    onClearReplyTarget: () -> Unit = {},
    onSelectReplyTarget: (LudoChatMessage) -> Unit = {},
    onSendQuickReaction: (String) -> Unit,
    onSendTextMessage: (text: String, replyToSender: String, replyToPreview: String) -> Unit,
    onSendBoardReaction: (String) -> Unit = onSendQuickReaction,
    modifier: Modifier = Modifier
) {
    val chatMessages by chatMessagesFlow.collectAsStateWithLifecycle()
    val colors = MorganTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val inputFocusRequester = remember { FocusRequester() }
    var draft by rememberSaveable { mutableStateOf("") }
    var showStickerStrip by rememberSaveable { mutableStateOf(false) }
    var showGifSheet by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val ludoBanterStickers = remember {
        KineticStickerPack.byCategory(KineticStickerCategory.LUDO_BANTER) +
            KineticStickerPack.byCategory(KineticStickerCategory.TRENDING).take(4)
    }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)

    LaunchedEffect(imeBottom, chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    LaunchedEffect(replyTarget?.id) {
        if (replyTarget != null) {
            runCatching { inputFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val sendDraft = {
        val clean = draft.trim().take(180)
        if (clean.isNotEmpty()) {
            val preview = replyTarget?.let { target ->
                if (target.isStickerOrGif) "Sticker" else target.text.take(60)
            }.orEmpty()
            val targetSender = replyTarget?.senderName.orEmpty()
            onSendTextMessage(clean, targetSender, preview)
            draft = ""
            onClearReplyTarget()
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("ludo_docked_chat_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubble,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.ludo_chat_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Scrollable live room chat feed
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (chatMessages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.ludo_chat_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(chatMessages, key = { it.id }) { msg ->
                            LudoChatRow(
                                message = msg,
                                onTapToReply = { onSelectReplyTarget(msg) }
                            )
                        }
                    }
                }
            }

            // Optional inline sticker picker strip inside docked panel
            AnimatedVisibility(visible = showStickerStrip) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(ludoBanterStickers, key = { it.id }) { sticker ->
                        KineticStickerMiniPill(
                            sticker = sticker,
                            modifier = Modifier.clickable {
                                onSendQuickReaction(sticker.stickerUrl)
                                showStickerStrip = false
                            }
                        )
                    }
                }
            }

            // Pure 6-emoji reaction bar (zero text pills, 800ms cooldown)
            var lastDockedReactionMs by remember { mutableStateOf(0L) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LUDO_EMOJI_REACTIONS.forEach { emoji ->
                    LudoEmojiReactionButton(
                        emoji = emoji,
                        isDarkSurface = colors.isDark,
                        onClick = {
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastDockedReactionMs >= EMOJI_REACTION_COOLDOWN_MS) {
                                lastDockedReactionMs = now
                                onSendBoardReaction(emoji)
                            }
                        },
                        modifier = Modifier.testTag("ludo_docked_reaction_$emoji")
                    )
                }
            }

            if (replyTarget != null) {
                LudoReplyPreviewBanner(
                    replyTarget = replyTarget,
                    onClear = onClearReplyTarget
                )
            }

            // Always-ready message composer with GIF/Sticker button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { showGifSheet = true },
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("ludo_docked_chat_gif_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GifBox,
                            contentDescription = "Open GIF and Stickers picker",
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 180) draft = it },
                    placeholder = {
                        Text(
                            text = if (replyTarget != null) {
                                "Reply to ${replyTarget.senderName.ifBlank { "player" }}…"
                            } else {
                                stringResource(R.string.ludo_chat_input_placeholder)
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendDraft() }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(inputFocusRequester)
                        .testTag("ludo_docked_chat_input")
                )
                Surface(
                    onClick = sendDraft,
                    enabled = draft.isNotBlank(),
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_docked_chat_send")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chats_send_desc),
                            tint = if (draft.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showGifSheet) {
        LudoGifPickerSheetHost(
            onDismiss = { showGifSheet = false },
            onSendGifOrSticker = { payload ->
                onSendQuickReaction(payload)
                showGifSheet = false
            }
        )
    }
}

/**
 * Shared Ludo In-Game GIF & Animated Reaction Cards bottom sheet host.
 * Supports all 40 built-in animated reaction cards PLUS "Pick GIF from Device"
 * uploaded directly to Supabase Storage bucket `chat` (`image/gif`).
 */
@Composable
private fun LudoGifPickerSheetHost(
    onDismiss: () -> Unit,
    onSendGifOrSticker: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storageService = remember { MediaStorageService() }
    val gifRepository = remember { com.example.data.GifRepository() }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(com.example.data.GifRepository.CATEGORY_TRENDING) }
    var items by remember { mutableStateOf<List<com.example.data.GifItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isUploading by remember { mutableStateOf(false) }

    LaunchedEffect(query, selectedCategory, reloadNonce) {
        if (!gifRepository.isConfigured) {
            isLoading = false
            items = emptyList()
            errorMessage = "GIF API key not configured. Add GIPHY_API_KEY in Secrets or use the Stickers tab."
            return@LaunchedEffect
        }
        val trimmed = query.trim()
        if (trimmed.isNotBlank()) {
            kotlinx.coroutines.delay(350L)
        }
        isLoading = true
        errorMessage = null
        val res = if (trimmed.isNotBlank()) {
            gifRepository.searchGifs(trimmed, forceRefresh = reloadNonce > 0)
        } else {
            gifRepository.fetchByCategory(selectedCategory, forceRefresh = reloadNonce > 0)
        }
        res.onSuccess { fetched ->
            items = fetched
            errorMessage = null
        }.onFailure { err ->
            errorMessage = err.localizedMessage ?: "Couldn't load GIFs right now."
        }
        isLoading = false
    }

    val state = remember(query, selectedCategory, items, isLoading, isUploading, errorMessage) {
        GifPickerState(
            isOpen = true,
            query = query,
            selectedCategory = selectedCategory,
            isLoading = isLoading || isUploading,
            errorMessage = errorMessage,
            isGiphyConfigured = gifRepository.isConfigured,
            items = items
        )
    }

    GifStickerSheet(
        state = state,
        onDismiss = {
            if (!isUploading) onDismiss()
        },
        onQueryChanged = { query = it },
        onSelectCategory = { cat ->
            selectedCategory = cat
            query = ""
        },
        onRetry = { reloadNonce++ },
        onSelectGif = { gif ->
            onSendGifOrSticker(gif.url)
        },
        onUploadCustomGifUri = { uri ->
            if (isUploading) return@GifStickerSheet
            scope.launch {
                isUploading = true
                val uploadedUrl = uploadLudoGifToSupabase(context, storageService, uri)
                isUploading = false
                if (uploadedUrl != null) {
                    onSendGifOrSticker(uploadedUrl)
                }
            }
        }
    )
}

private suspend fun uploadLudoGifToSupabase(
    context: Context,
    storageService: MediaStorageService,
    uri: Uri
): String? = withContext(Dispatchers.IO) {
    val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val raw = stream.readBytes()
            if (raw.isEmpty() || raw.size > 8 * 1024 * 1024) null else raw
        }
    }.getOrNull() ?: return@withContext null

    storageService.uploadMedia(
        chatId = "ludo_chat",
        fileName = "ludo_${System.currentTimeMillis()}.gif",
        contentType = "image/gif",
        bytes = bytes,
        preferHeavyStorage = false
    ).getOrNull()?.publicUrl
}
