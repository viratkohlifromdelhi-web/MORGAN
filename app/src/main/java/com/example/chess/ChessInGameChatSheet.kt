package com.example.chess

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.FeedbackManager
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerPack
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CHESS_QUICK_CHIPS = listOf(
    "GG",
    "Nice move!",
    "Oops 😅",
    "Rematch?",
    "Good luck!"
)

/**
 * Non-blocking half-height in-game Chess Chat Sheet with full Swipe-Right & Tap Reply-to-Message,
 * quoted reply bubbles, 1-tap quick chess reactions, stickers, and proper `imePadding()`.
 */
@Composable
fun ChessInGameChatSheet(
    messages: List<ChessChatMessage>,
    currentUserId: String,
    opponentName: String,
    initialReplyTarget: ChessChatMessage? = null,
    onSendMessage: (text: String, stickerId: String, replyTo: ChessChatMessage?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    var draft by remember { mutableStateOf("") }
    var showStickers by remember { mutableStateOf(false) }
    var replyingTo by remember(initialReplyTarget?.id) { mutableStateOf(initialReplyTarget) }

    LaunchedEffect(initialReplyTarget?.id) {
        if (initialReplyTarget != null) {
            replyingTo = initialReplyTarget
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    fun sendNow(overrideText: String? = null) {
        val clean = (overrideText ?: draft).trim()
        if (clean.isEmpty()) return
        FeedbackManager.playMessageSent()
        onSendMessage(clean, "", replyingTo)
        if (overrideText == null) {
            draft = ""
        }
        replyingTo = null
        showStickers = false
    }

    fun dismissClean() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(80L)
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    BackHandler(enabled = true) { dismissClean() }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissClean() }
            )
            .imePadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f)),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.56f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("chess_in_game_chat_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 8.dp)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.hairline)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Table Chat",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Swipe or tap ↩ on any message to reply to $opponentName",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = { dismissClean() },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("chess_chat_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close chat",
                            tint = colors.textSecondary
                        )
                    }
                }

                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Say good luck or drop a quick chip below!",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            ChessChatBubbleRow(
                                msg = msg,
                                isMine = msg.senderUid == currentUserId,
                                onReply = {
                                    FeedbackManager.playUiTap()
                                    replyingTo = msg
                                    runCatching { focusRequester.requestFocus() }
                                }
                            )
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(CHESS_QUICK_CHIPS) { chip ->
                        Surface(
                            onClick = { sendNow(overrideText = chip) },
                            shape = CircleShape,
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.75f)),
                            modifier = Modifier.testTag("chess_quick_chip_$chip")
                        ) {
                            Text(
                                text = chip,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                ),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showStickers) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(KineticStickerPack.all.take(10), key = { it.id }) { st ->
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        FeedbackManager.playEmojiPop()
                                        onSendMessage("", st.id, replyingTo)
                                        replyingTo = null
                                        showStickers = false
                                    }
                            ) {
                                KineticStickerCard(
                                    sticker = st,
                                    compact = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = replyingTo != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    val target = replyingTo
                    if (target != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceElevated)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("chess_reply_preview_bar"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(30.dp)
                                    .clip(CircleShape)
                                    .background(colors.primary)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replying to ${target.senderName}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp
                                    ),
                                    color = colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = target.text.ifBlank { "Sticker ✨" },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { replyingTo = null },
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("chess_cancel_reply_btn")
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { showStickers = !showStickers },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "Stickers",
                            tint = if (showStickers) colors.primary else colors.textSecondary
                        )
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(240) },
                        placeholder = {
                            Text(
                                text = if (replyingTo != null) "Write a reply…" else "Message $opponentName…",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline.copy(alpha = 0.7f)
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendNow() }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("chess_chat_input")
                    )
                    Surface(
                        onClick = { sendNow() },
                        shape = CircleShape,
                        color = if (draft.trim().isNotEmpty()) colors.primary else colors.surfaceElevated,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("chess_chat_send_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = if (draft.trim().isNotEmpty()) colors.onPrimary else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChessChatBubbleRow(
    msg: ChessChatMessage,
    isMine: Boolean,
    onReply: () -> Unit
) {
    val colors = MorganTheme.colors
    if (msg.isSystem || msg.senderUid == "system") {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = msg.text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
        return
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val triggerPx = with(density) { 46.dp.toPx() }
    val maxDragPx = with(density) { 68.dp.toPx() }
    val dragX = remember(msg.id) { Animatable(0f) }
    var hapticFired by remember(msg.id) { mutableStateOf(false) }

    val kinetic = remember(msg.stickerId) {
        if (msg.stickerId.isNotBlank()) {
            KineticStickerPack.all.firstOrNull { it.id == msg.stickerId }
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(msg.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val reached = dragX.value >= triggerPx
                        hapticFired = false
                        scope.launch {
                            dragX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f))
                        }
                        if (reached) onReply()
                    },
                    onDragCancel = {
                        hapticFired = false
                        scope.launch {
                            dragX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f))
                        }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (dragX.value + dragAmount * 0.6f).coerceIn(0f, maxDragPx)
                        scope.launch { dragX.snapTo(next) }
                        if (next >= triggerPx && !hapticFired) {
                            hapticFired = true
                            FeedbackManager.playUiTap()
                        }
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 2.dp)
                .size(28.dp)
                .graphicsLayer {
                    val p = (dragX.value / triggerPx).coerceIn(0f, 1f)
                    alpha = if (p > 0.12f) p else 0f
                    scaleX = 0.7f + 0.3f * p
                    scaleY = 0.7f + 0.3f * p
                }
                .clip(CircleShape)
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Reply,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(16.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragX.value.roundToInt(), 0) },
            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isMine) {
                IconButton(
                    onClick = onReply,
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("chess_reply_btn_${msg.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "Reply to message",
                        tint = colors.textSecondary.copy(alpha = 0.65f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                modifier = Modifier.widthIn(max = 268.dp)
            ) {
                if (!isMine) {
                    Text(
                        text = msg.senderName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = colors.accentGold,
                        modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
                    )
                }

                if (kinetic != null) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        KineticStickerCard(sticker = kinetic, compact = true, modifier = Modifier.fillMaxSize())
                    }
                } else if (msg.stickerId.startsWith("http", ignoreCase = true)) {
                    AsyncImage(
                        model = msg.stickerId,
                        contentDescription = "Sticker",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isMine) 16.dp else 4.dp,
                            bottomEnd = if (isMine) 4.dp else 16.dp
                        ),
                        color = if (isMine) colors.primary else colors.surfaceElevated,
                        border = if (!isMine) BorderStroke(0.8.dp, colors.hairline.copy(alpha = 0.65f)) else null
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (msg.replyToText.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isMine) Color.Black.copy(alpha = 0.20f)
                                            else colors.canvas.copy(alpha = 0.65f)
                                        )
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .height(24.dp)
                                            .clip(CircleShape)
                                            .background(if (isMine) Color.White.copy(alpha = 0.9f) else colors.primary)
                                    )
                                    Column {
                                        Text(
                                            text = msg.replyToSenderName.ifBlank { "Player" },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp
                                            ),
                                            color = if (isMine) Color.White.copy(alpha = 0.92f) else colors.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = msg.replyToText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = if (isMine) Color.White.copy(alpha = 0.78f) else colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.5.sp,
                                    lineHeight = 18.sp
                                ),
                                color = if (isMine) colors.onPrimary else colors.textPrimary
                            )
                        }
                    }
                }
            }

            if (!isMine) {
                IconButton(
                    onClick = onReply,
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("chess_reply_btn_${msg.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "Reply to message",
                        tint = colors.textSecondary.copy(alpha = 0.65f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
