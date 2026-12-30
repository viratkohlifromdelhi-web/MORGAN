package com.example.chess

import android.content.Context
import android.view.inputmethod.InputMethodManager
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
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
import com.example.ui.theme.safeCutoutTopPadding
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import com.example.ui.components.DockedTypingIndicatorPill
import com.example.ui.components.DockedTypingMember
import com.example.ui.components.ScrollToBottomActionCluster
import com.example.ui.components.UnreadMessagePreview
import com.example.ui.components.distanceFromBottomPxReversed
import com.example.ui.components.scrollToTrueBottomReversed
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChessInGameChatSheet(
    messages: List<ChessChatMessage>,
    currentUserId: String,
    opponentName: String,
    initialReplyTarget: ChessChatMessage? = null,
    onSendMessage: (text: String, stickerId: String, replyTo: ChessChatMessage?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    typingMembers: List<DockedTypingMember> = emptyList()
) {
    val colors = MorganTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val reversedMessages = remember(messages) { messages.asReversed() }

    var draft by remember { mutableStateOf("") }
    var showStickers by remember { mutableStateOf(false) }
    var selectedEmojiCategory by remember { mutableIntStateOf(0) }
    var isInputFocused by remember { mutableStateOf(false) }
    var replyingTo by remember(initialReplyTarget?.id) { mutableStateOf(initialReplyTarget) }
    val isImeVisible = WindowInsets.isImeVisible
    var manualQuickBarOverride by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            manualQuickBarOverride = null
            showStickers = false
        }
    }
    val showQuickBar = manualQuickBarOverride ?: !isImeVisible

    LaunchedEffect(initialReplyTarget?.id) {
        if (initialReplyTarget != null) {
            replyingTo = initialReplyTarget
            withFrameNanos { }
            delay(60L)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val strictBottomPx = remember(density) { with(density) { 24.dp.roundToPx() } }
    val showFabThresholdPx = remember(density) { with(density) { 100.dp.roundToPx() } }
    val nearBottomPx = remember(density) { with(density) { 140.dp.roundToPx() } }
    val ime = WindowInsets.ime
    val showTypingBubble = typingMembers.isNotEmpty()

    val distanceFromBottomPx by remember(listState) {
        derivedStateOf { listState.distanceFromBottomPxReversed() }
    }
    val isStrictlyAtBottom by remember(listState, strictBottomPx) {
        derivedStateOf { distanceFromBottomPx <= strictBottomPx }
    }
    val isNearBottom by remember(listState, nearBottomPx) {
        derivedStateOf { distanceFromBottomPx <= nearBottomPx }
    }

    val isFeedFingerDownRef = remember { booleanArrayOf(false) }
    val lastFeedTouchMsRef = remember { longArrayOf(0L) }
    val isUserInteractingWithFeed: () -> Boolean = remember(listState) {
        {
            isFeedFingerDownRef[0] ||
                listState.isScrollInProgress ||
                (android.os.SystemClock.elapsedRealtime() - lastFeedTouchMsRef[0]) < 900L
        }
    }

    var unseenWhileScrolledCount by remember { mutableIntStateOf(0) }
    var latestUnreadPreview by remember { mutableStateOf<UnreadMessagePreview?>(null) }
    var wasNearBottom by remember { mutableStateOf(true) }
    var hasPerformedInitialScroll by remember { mutableStateOf(false) }
    val latestMessageKey = messages.lastOrNull()?.id
    var previousLatestKey by remember { mutableStateOf<String?>(null) }

    val showJumpButton by remember(listState, showFabThresholdPx) {
        derivedStateOf {
            listState.layoutInfo.totalItemsCount > 0 &&
                (distanceFromBottomPx > showFabThresholdPx || unseenWhileScrolledCount > 0)
        }
    }
    val feedAlpha = 1f

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to isNearBottom }
            .collect { (scrolling, nearNow) ->
                if (!scrolling && hasPerformedInitialScroll) {
                    wasNearBottom = nearNow
                }
            }
    }

    // Guaranteed open-to-latest anchoring without interrupting early scrolls
    LaunchedEffect(messages.isNotEmpty()) {
        if (messages.isEmpty() || hasPerformedInitialScroll) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        val alreadyAtBottom = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        if (!alreadyAtBottom && !isUserInteractingWithFeed()) {
            listState.scrollToItem(0, 0)
        }
        unseenWhileScrolledCount = 0
        latestUnreadPreview = null
        wasNearBottom = !isUserInteractingWithFeed() || isNearBottom
        previousLatestKey = messages.lastOrNull()?.id
        hasPerformedInitialScroll = true
    }

    // Keep pinned on real IME / Quick Bar resize
    LaunchedEffect(Unit) {
        val strictBottomPx = with(density) { 32.dp.roundToPx() }
        val minViewportDeltaPx = with(density) { 28.dp.roundToPx() }
        var previousViewportEnd: Int? = null
        var previousImeBottom: Int? = null
        snapshotFlow { listState.layoutInfo.viewportEndOffset to ime.getBottom(density) }
            .distinctUntilChanged()
            .collect { (viewportEnd, imeBottom) ->
                val prevViewport = previousViewportEnd
                val prevIme = previousImeBottom
                previousViewportEnd = viewportEnd
                previousImeBottom = imeBottom
                if (prevViewport == null || prevIme == null) return@collect
                val imeChanged = imeBottom != prevIme
                val viewportResizedMeaningfully = kotlin.math.abs(viewportEnd - prevViewport) >= minViewportDeltaPx
                if (!imeChanged && !viewportResizedMeaningfully) return@collect
                if (hasPerformedInitialScroll && !isUserInteractingWithFeed() && messages.isNotEmpty() &&
                    listState.distanceFromBottomPxReversed() <= strictBottomPx
                ) {
                    unseenWhileScrolledCount = 0
                    latestUnreadPreview = null
                    listState.scrollToTrueBottomReversed(animated = false, shouldAbort = isUserInteractingWithFeed)
                }
            }
    }

    // Smart auto-scroll keyed strictly on latest message ID
    LaunchedEffect(latestMessageKey, hasPerformedInitialScroll) {
        if (!hasPerformedInitialScroll || messages.isEmpty()) return@LaunchedEffect
        val latest = messages.lastOrNull() ?: return@LaunchedEffect
        val prevKey = previousLatestKey
        previousLatestKey = latest.id
        if (prevKey == null || latest.id == prevKey) return@LaunchedEffect

        if (latest.senderUid == currentUserId && currentUserId.isNotBlank() && !isFeedFingerDownRef[0]) {
            unseenWhileScrolledCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            listState.scrollToTrueBottomReversed(
                animated = true,
                cancelOngoing = true,
                shouldAbort = { isFeedFingerDownRef[0] }
            )
        } else if (!isUserInteractingWithFeed() && (isNearBottom || wasNearBottom)) {
            unseenWhileScrolledCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            listState.scrollToTrueBottomReversed(animated = true, shouldAbort = isUserInteractingWithFeed)
        } else {
            val prevIdx = if (prevKey != null) messages.indexOfLast { it.id == prevKey } else -1
            unseenWhileScrolledCount += if (prevIdx < 0) 1 else (messages.size - prevIdx - 1).coerceAtLeast(1)
            val snippet = when {
                latest.stickerId.isNotBlank() -> "Sticker"
                latest.text.isNotBlank() -> latest.text
                else -> "New message"
            }
            latestUnreadPreview = UnreadMessagePreview(senderName = latest.senderName, snippet = snippet)
        }
    }

    LaunchedEffect(isStrictlyAtBottom) {
        if (isStrictlyAtBottom) {
            unseenWhileScrolledCount = 0
            latestUnreadPreview = null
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
        unseenWhileScrolledCount = 0
        latestUnreadPreview = null
        wasNearBottom = true
        scope.launch {
            listState.scrollToTrueBottomReversed(
                animated = true,
                cancelOngoing = true,
                shouldAbort = { isFeedFingerDownRef[0] }
            )
        }
    }

    fun dismissKeyboardNow() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    fun dismissClean() {
        dismissKeyboardNow()
        onDismiss()
    }

    BackHandler(enabled = true) {
        if (showStickers) {
            showStickers = false
        } else {
            dismissClean()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            dismissKeyboardNow()
        }
    }

    val pillSurfaceColor = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.surfaceElevated
    val hairlineColor = if (colors.isDark) Color.White.copy(alpha = 0.07f) else colors.hairline.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissClean() }
            )
            .safeCutoutTopPadding(extraTop = 12.dp)
            .imePadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = colors.surface,
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("chess_in_game_chat_sheet")
        ) {
            val swipeDismissThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            var dragSum = 0f
                            var dismissed = false
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragSum = 0f
                                    dismissed = false
                                },
                                onDragEnd = {
                                    dragSum = 0f
                                    dismissed = false
                                },
                                onDragCancel = {
                                    dragSum = 0f
                                    dismissed = false
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    if (!dismissed && dragAmount > 0f) {
                                        dragSum += dragAmount
                                        if (dragSum >= swipeDismissThresholdPx) {
                                            dismissed = true
                                            dismissClean()
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 8.dp, bottom = 2.dp)
                            .width(36.dp)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color.White.copy(alpha = 0.18f) else colors.hairline)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubble,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Room Chat",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        ),
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = CircleShape,
                        color = colors.accentGold.copy(alpha = if (colors.isDark) 0.14f else 0.16f),
                        border = BorderStroke(0.8.dp, colors.accentGold.copy(alpha = 0.42f))
                    ) {
                        Text(
                            text = "vs ${opponentName.ifBlank { "Opponent" }}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = colors.accentGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        onClick = { dismissClean() },
                        shape = CircleShape,
                        color = pillSurfaceColor,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("chess_chat_close_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close chat",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
                }

                HorizontalDivider(thickness = 0.8.dp, color = hairlineColor)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (reversedMessages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (colors.isDark) Color.White.copy(alpha = 0.06f) else colors.surfaceElevated
                            ) {
                                Text(
                                    text = "Say good luck or drop a quick taunt below!",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    } else {
                        com.example.ui.components.ProvideGentleVerticalScrollSlop {
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 10.dp,
                                bottom = if (showTypingBubble) 30.dp else 10.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = feedAlpha }
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                            val anyPressed = event.changes.any { it.pressed }
                                            isFeedFingerDownRef[0] = anyPressed
                                            if (anyPressed) {
                                                lastFeedTouchMsRef[0] = android.os.SystemClock.elapsedRealtime()
                                            }
                                        }
                                    }
                                }
                        ) {
                            items(
                                items = reversedMessages,
                                key = { it.id },
                                contentType = { if (it.isSystem) "chess_sys" else "chess_msg" }
                            ) { msg ->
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

                        ScrollToBottomActionCluster(
                            visible = showJumpButton && messages.isNotEmpty(),
                            unreadCount = unseenWhileScrolledCount,
                            unreadPreview = latestUnreadPreview,
                            containerColor = colors.surfaceElevated,
                            borderColor = hairlineColor,
                            iconTint = colors.textPrimary,
                            contentDescription = "Jump to latest",
                            onClick = {
                                FeedbackManager.playUiTap()
                                unseenWhileScrolledCount = 0
                                latestUnreadPreview = null
                                wasNearBottom = true
                                scope.launch { listState.scrollToTrueBottomReversed(animated = true, cancelOngoing = true) }
                            },
                            fabTestTag = "chess_chat_jump_bottom_fab",
                            badgeTestTag = "chess_chat_unread_badge",
                            previewPillTestTag = "chess_chat_new_message_preview",
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 12.dp, bottom = 8.dp)
                        )
                    }

                    DockedTypingIndicatorPill(
                        visible = showTypingBubble,
                        members = typingMembers,
                        testTag = "typing_indicator_bubble",
                        onClick = {
                            FeedbackManager.playUiTap()
                            unseenWhileScrolledCount = 0
                            latestUnreadPreview = null
                            wasNearBottom = true
                            scope.launch { listState.scrollToTrueBottomReversed(animated = true, cancelOngoing = true) }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 6.dp)
                    )
                }

                // Auto-collapsing single 36.dp Quick Bar
                AnimatedVisibility(
                    visible = showQuickBar,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp)
                            .height(36.dp)
                    ) {
                        items(CHESS_QUICK_CHIPS, key = { it }, contentType = { "chess_quick_chip" }) { chip ->
                            Surface(
                                onClick = { sendNow(overrideText = chip) },
                                shape = RoundedCornerShape(50),
                                color = colors.primary.copy(alpha = if (colors.isDark) 0.14f else 0.12f),
                                border = BorderStroke(0.9.dp, colors.primary.copy(alpha = 0.36f)),
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("chess_quick_chip_$chip")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 11.dp)
                                ) {
                                    Text(
                                        text = chip,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp
                                        ),
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showStickers) {
                    val categories = remember { CHESS_EMOJI_CATEGORIES }
                    val stickersTabIndex = categories.size
                    val safeIdx = selectedEmojiCategory.coerceIn(0, stickersTabIndex)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .background(colors.surfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("chess_chat_emoji_drawer"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                itemsIndexed(categories) { idx, cat ->
                                    val selected = safeIdx == idx
                                    Surface(
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            selectedEmojiCategory = idx
                                        },
                                        shape = CircleShape,
                                        color = if (selected) colors.primary.copy(alpha = 0.18f) else colors.surface,
                                        border = BorderStroke(
                                            width = if (selected) 1.dp else 0.7.dp,
                                            color = if (selected) colors.primary else hairlineColor
                                        )
                                    ) {
                                        Text(
                                            text = "${cat.icon} ${cat.label}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                fontSize = 11.sp
                                            ),
                                            color = if (selected) colors.primary else colors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                item {
                                    val selected = safeIdx == stickersTabIndex
                                    Surface(
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            selectedEmojiCategory = stickersTabIndex
                                        },
                                        shape = CircleShape,
                                        color = if (selected) colors.primary.copy(alpha = 0.18f) else colors.surface,
                                        border = BorderStroke(
                                            width = if (selected) 1.dp else 0.7.dp,
                                            color = if (selected) colors.primary else hairlineColor
                                        )
                                    ) {
                                        Text(
                                            text = "✨ Stickers",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                fontSize = 11.sp
                                            ),
                                            color = if (selected) colors.primary else colors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { showStickers = false },
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("chess_chat_emoji_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close emoji panel",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (safeIdx == stickersTabIndex) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(4),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                gridItems(KineticStickerPack.all, key = { it.id }) { st ->
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                FeedbackManager.playEmojiPop()
                                                onSendMessage("", st.id, replyingTo)
                                                replyingTo = null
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
                        } else {
                            val activeCategory = categories[safeIdx]
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(7),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                gridItems(activeCategory.emojis) { emoji ->
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                FeedbackManager.playEmojiPop()
                                                if (draft.length + emoji.length <= 240) {
                                                    draft += emoji
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 22.sp)
                                    }
                                }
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
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Surface(
                        onClick = {
                            val opening = !showStickers
                            if (opening) dismissKeyboardNow()
                            showStickers = opening
                        },
                        shape = CircleShape,
                        color = if (showStickers) colors.primary.copy(alpha = 0.2f) else pillSurfaceColor,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("chess_chat_emoji_toggle_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEmotions,
                                contentDescription = "Stickers",
                                tint = if (showStickers) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = { manualQuickBarOverride = !showQuickBar },
                        shape = CircleShape,
                        color = if (showQuickBar) colors.primary.copy(alpha = 0.2f) else pillSurfaceColor,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("chess_quick_taunts_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Toggle quick chips",
                                tint = if (showQuickBar) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = pillSurfaceColor,
                        border = if (isInputFocused) BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.85f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = if (replyingTo != null) "Write a reply…" else "Message $opponentName…",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = colors.textSecondary.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it.take(240) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    color = colors.textPrimary
                                ),
                                cursorBrush = SolidColor(colors.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { sendNow() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { isInputFocused = it.isFocused }
                                    .testTag("chess_chat_input")
                            )
                        }
                    }
                    Surface(
                        onClick = { sendNow() },
                        shape = CircleShape,
                        color = if (draft.trim().isNotEmpty()) colors.primary else pillSurfaceColor,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("chess_chat_send_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = if (draft.trim().isNotEmpty()) colors.onPrimary else colors.textSecondary,
                                modifier = Modifier.size(17.dp)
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
    var dragX by remember(msg.id) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var dragReleaseJob by remember(msg.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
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
                val minSystemSlopPx = 8.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val effectiveSlop = maxOf(viewConfiguration.touchSlop, minSystemSlopPx)
                    var engagedHorizontal = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) break
                        if (!engagedHorizontal && change.isConsumed) break
                        val dx = change.position.x - change.previousPosition.x
                        if (!engagedHorizontal) {
                            val totalDx = change.position.x - down.position.x
                            val totalDy = change.position.y - down.position.y
                            val absDx = kotlin.math.abs(totalDx)
                            val absDy = kotlin.math.abs(totalDy)
                            if (absDy >= effectiveSlop * 0.4f && absDy >= absDx * 0.65f) {
                                return@awaitEachGesture
                            }
                            if (totalDx <= -effectiveSlop) {
                                return@awaitEachGesture
                            }
                            if (totalDx > effectiveSlop * 1.5f && absDy < effectiveSlop * 0.65f && totalDx > absDy * 2.4f) {
                                engagedHorizontal = true
                                dragReleaseJob?.cancel()
                                change.consume()
                                val next = (dragX + totalDx * 0.6f).coerceIn(0f, maxDragPx)
                                dragX = next
                                if (next >= triggerPx && !hapticFired) {
                                    hapticFired = true
                                    FeedbackManager.playUiTap()
                                }
                            }
                        } else {
                            change.consume()
                            val next = (dragX + dx * 0.6f).coerceIn(0f, maxDragPx)
                            dragX = next
                            if (next >= triggerPx && !hapticFired) {
                                hapticFired = true
                                FeedbackManager.playUiTap()
                            }
                        }
                    }
                    if (engagedHorizontal) {
                        val startOffset = dragX
                        val reached = startOffset >= triggerPx
                        hapticFired = false
                        dragReleaseJob?.cancel()
                        dragReleaseJob = scope.launch {
                            androidx.compose.animation.core.animate(
                                initialValue = startOffset,
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f)
                            ) { value, _ ->
                                dragX = value
                            }
                        }
                        if (reached) onReply()
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 2.dp)
                .size(28.dp)
                .graphicsLayer {
                    val p = (dragX / triggerPx).coerceIn(0f, 1f)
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
                .graphicsLayer { translationX = dragX },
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
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val stickerSizePx = remember(density) { with(density) { 84.dp.roundToPx() } }
                    val stickerRequest = remember(context, msg.stickerId, stickerSizePx) {
                        coil.request.ImageRequest.Builder(context)
                            .data(msg.stickerId)
                            .size(stickerSizePx, stickerSizePx)
                            .precision(coil.size.Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = stickerRequest,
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
