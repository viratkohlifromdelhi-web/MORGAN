package com.example.games

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.FeedbackManager
import com.example.ui.components.DockedTypingIndicatorPill
import com.example.ui.components.KineticStickerCard
import com.example.ui.components.KineticStickerPack
import com.example.ui.components.MessageActionPopup
import com.example.ui.components.MessagePopupAction
import com.example.ui.components.ScrollToBottomActionCluster
import com.example.ui.components.UnreadMessagePreview
import com.example.ui.components.distanceFromBottomPxReversed
import com.example.ui.components.rememberMorganGifImageLoader
import com.example.ui.components.scrollToTrueBottomReversed
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Immutable
data class ModernRoomChatMessage(
    val id: String,
    val senderUid: String,
    val senderName: String,
    val text: String,
    val stickerId: String = "",
    val mediaUrl: String = "",
    val timestampMs: Long = 0L,
    val isSystem: Boolean = false,
    val accentColorHex: String = "",
    val photoUrl: String = "",
    val replyToSenderName: String = "",
    val replyToText: String = ""
)

private const val MESSAGE_GROUP_WINDOW_MS = 60_000L

private fun parseAccentColor(hex: String, fallback: Color): Color {
    val clean = hex.trim()
    if (clean.isEmpty()) return fallback
    return runCatching { Color(android.graphics.Color.parseColor(clean)) }.getOrDefault(fallback)
}

private val SHORT_CLOCK_FORMATTER: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
}

private fun formatShortClock(tsMs: Long): String {
    if (tsMs <= 0L) return ""
    return runCatching {
        SHORT_CLOCK_FORMATTER.get()?.format(Date(tsMs)).orEmpty()
    }.getOrDefault("")
}

/**
 * Compact, modern floating in-game Room Chat sheet shared across games.
 *
 * Features:
 * - ~60% floating sheet height (`imePadding()` + `navigationBarsPadding()`)
 * - Layered header with live `"N in chat"` pill, optional popup mute toggle, and circular `×`
 * - `AnimatedVisibility` live presence strip (ringed mini-avatars + `"Typing..."` / `"In chat"`)
 * - Consecutive sender grouping within 60s (`3.dp` / `10.dp` spacing, game-color accent, `24.dp` avatar)
 * - Docked animated 3-dot typing pill above composer (visible even when scrolled up)
 * - Collapsible quick-taunt tray behind compact Bolt toggle (auto-closes on IME open / dismiss)
 * - Guaranteed keyboard auto-hide and `inChat = false` cleanup on close
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModernRoomChatSheet(
    messages: List<ModernRoomChatMessage>,
    currentUserId: String,
    quickTaunts: List<String>,
    presenceSnapshot: GameChatPresenceSnapshot,
    playerCount: Int = 0,
    subtitleOverride: String? = null,
    isPopupsMuted: Boolean = false,
    onToggleMutePopups: (() -> Unit)? = null,
    onDraftChanged: (String) -> Unit = {},
    onClearTyping: () -> Unit = {},
    onSetInChat: (Boolean) -> Unit = {},
    replyTargetLabel: String? = null,
    replyTargetSnippet: String? = null,
    onCancelReply: (() -> Unit)? = null,
    onMessageTapForReply: ((ModernRoomChatMessage) -> Unit)? = null,
    onReactMessage: ((ModernRoomChatMessage, String) -> Unit)? = null,
    onDeleteMessage: ((ModernRoomChatMessage) -> Unit)? = null,
    onSaveMedia: ((ModernRoomChatMessage) -> Unit)? = null,
    onSendMessage: (text: String) -> Unit,
    onSendGif: ((urlOrSticker: String) -> Unit)? = null,
    gifUploadChatId: String = "game_room_chat",
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sheetTestTag: String = "modern_room_chat_sheet"
) {
    val colors = MorganTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val orderedReversed = remember(messages) {
        messages.asReversed().distinctBy { m ->
            m.id.ifBlank { "${m.senderUid}_${m.timestampMs}_${m.text}_${m.stickerId}_${m.mediaUrl}" }
        }
    }
    var draft by remember { mutableStateOf("") }
    var showQuickTray by remember { mutableStateOf(false) }
    var showGifPicker by remember { mutableStateOf(false) }
    var actionTarget by remember(sheetTestTag) { mutableStateOf<Pair<ModernRoomChatMessage, Rect?>?>(null) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && actionTarget != null) {
                actionTarget = null
            }
        }
    }

    val isImeVisible = WindowInsets.isImeVisible
    val ime = WindowInsets.ime

    LaunchedEffect(Unit) {
        onSetInChat(true)
    }

    val strictBottomPx = remember(density) { with(density) { 24.dp.roundToPx() } }
    val showFabThresholdPx = remember(density) { with(density) { 96.dp.roundToPx() } }
    val nearBottomPx = remember(density) { with(density) { 140.dp.roundToPx() } }

    val distanceFromBottomPx by remember(listState) {
        derivedStateOf { listState.distanceFromBottomPxReversed() }
    }
    val isStrictlyAtBottom by remember(listState, strictBottomPx) {
        derivedStateOf { distanceFromBottomPx <= strictBottomPx }
    }
    val isNearBottom by remember(listState, nearBottomPx) {
        derivedStateOf { distanceFromBottomPx <= nearBottomPx }
    }

    var unseenWhileScrolledCount by remember { mutableIntStateOf(0) }
    var latestUnreadPreview by remember { mutableStateOf<UnreadMessagePreview?>(null) }
    var wasNearBottom by remember { mutableStateOf(true) }
    var hasPerformedInitialScroll by remember { mutableStateOf(false) }
    val latestMessageKey = messages.lastOrNull()?.id
    var previousLatestKey by remember { mutableStateOf<String?>(null) }
    var freshlySentAnimIds by remember(sheetTestTag) { mutableStateOf<Set<String>>(emptySet()) }
    val completedSendAnimIds = remember(sheetTestTag) { HashSet<String>() }
    val isFeedFingerDownRef = remember(sheetTestTag) { booleanArrayOf(false) }
    val lastFeedTouchMsRef = remember(sheetTestTag) { longArrayOf(0L) }
    val isUserInteractingWithFeed: () -> Boolean = remember(sheetTestTag, listState) {
        {
            isFeedFingerDownRef[0] ||
                listState.isScrollInProgress ||
                (android.os.SystemClock.elapsedRealtime() - lastFeedTouchMsRef[0]) < 900L
        }
    }

    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            showQuickTray = false
            if (hasPerformedInitialScroll && messages.isNotEmpty() && !isUserInteractingWithFeed() && (isNearBottom || wasNearBottom)) {
                unseenWhileScrolledCount = 0
                latestUnreadPreview = null
                wasNearBottom = true
                listState.scrollToTrueBottomReversed(animated = true, shouldAbort = isUserInteractingWithFeed)
            }
        }
    }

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

    LaunchedEffect(latestMessageKey, hasPerformedInitialScroll) {
        if (!hasPerformedInitialScroll || messages.isEmpty()) return@LaunchedEffect
        val latest = messages.lastOrNull() ?: return@LaunchedEffect
        val prevKey = previousLatestKey
        previousLatestKey = latest.id
        if (prevKey == null || latest.id == prevKey) return@LaunchedEffect

        if (latest.senderUid == currentUserId && currentUserId.isNotBlank()) {
            if (latest.id.isNotBlank() && latest.id !in completedSendAnimIds) {
                val updated = LinkedHashSet<String>(freshlySentAnimIds.size + 1)
                updated.addAll(freshlySentAnimIds)
                updated.add(latest.id)
                while (updated.size > 6) {
                    val iter = updated.iterator()
                    if (iter.hasNext()) { iter.next(); iter.remove() }
                }
                freshlySentAnimIds = updated
            }
            if (!isFeedFingerDownRef[0]) {
                unseenWhileScrolledCount = 0
                latestUnreadPreview = null
                wasNearBottom = true
                listState.scrollToTrueBottomReversed(
                    animated = true,
                    cancelOngoing = true,
                    shouldAbort = { isFeedFingerDownRef[0] }
                )
            }
        } else if (!isUserInteractingWithFeed() && (isNearBottom || wasNearBottom)) {
            unseenWhileScrolledCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            listState.scrollToTrueBottomReversed(animated = true, shouldAbort = isUserInteractingWithFeed)
        } else {
            val prevIdx = if (prevKey != null) messages.indexOfLast { it.id == prevKey } else -1
            unseenWhileScrolledCount += if (prevIdx < 0) 1 else (messages.size - prevIdx - 1).coerceAtLeast(1)
            latestUnreadPreview = UnreadMessagePreview(
                senderName = latest.senderName,
                snippet = latest.text.ifBlank {
                    when {
                        latest.mediaUrl.isNotBlank() || latest.stickerId.startsWith("http", ignoreCase = true) -> "GIF"
                        latest.stickerId.isNotBlank() -> "Sticker"
                        else -> "New message"
                    }
                }
            )
        }
    }

    LaunchedEffect(isStrictlyAtBottom) {
        if (isStrictlyAtBottom) {
            unseenWhileScrolledCount = 0
            latestUnreadPreview = null
        }
    }

    fun dismissKeyboardNow() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    fun dismissClean() {
        showQuickTray = false
        showGifPicker = false
        onClearTyping()
        onSetInChat(false)
        dismissKeyboardNow()
        onDismiss()
    }

    val sendRecoilAnim = remember { Animatable(1f) }
    val sendLiftAnim = remember { Animatable(0f) }

    fun sendNow(overrideText: String? = null) {
        val clean = (overrideText ?: draft).trim()
        if (clean.isEmpty()) return
        FeedbackManager.playMessageSent()
        scope.launch {
            sendRecoilAnim.snapTo(1f)
            sendRecoilAnim.animateTo(0.88f, tween(50, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            sendRecoilAnim.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 560f))
        }
        scope.launch {
            sendLiftAnim.snapTo(0f)
            sendLiftAnim.animateTo(1f, tween(95, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            sendLiftAnim.animateTo(0f, tween(145, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
        onSendMessage(clean)
        onClearTyping()
        if (overrideText == null) {
            draft = ""
        }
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

    BackHandler(enabled = true) { dismissClean() }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isInputFocused by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    onClearTyping()
                    onSetInChat(false)
                }
                Lifecycle.Event.ON_RESUME -> {
                    onSetInChat(true)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onClearTyping()
            onSetInChat(false)
            dismissKeyboardNow()
        }
    }

    val emeraldTint = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
    val sheetBg = if (colors.isDark) Color(0xFF141312) else colors.surface
    val pillBg = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.surfaceElevated
    val hairlineColor = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.hairline.copy(alpha = 0.6f)
    val topHighlight = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.primary.copy(alpha = 0.12f)
    val canSend = draft.trim().isNotEmpty()
    val sendScaleState = animateFloatAsState(
        targetValue = if (canSend) 1f else 0.90f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "modern_send_scale"
    )
    val swipeDismissThresholdPx = with(density) { 42.dp.toPx() }
    val typingDockedMembers = remember(presenceSnapshot.typingMembers) {
        presenceSnapshot.toDockedTypingMembers()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (colors.isDark) 0.50f else 0.36f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissClean() }
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = sheetBg,
            border = BorderStroke(1.dp, topHighlight),
            shadowElevation = 22.dp,
            modifier = Modifier
                .safeCutoutTopPadding(extraTop = 8.dp)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .fillMaxHeight(if (isImeVisible) 0.94f else 0.62f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag(sheetTestTag)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Drag handle + Layered header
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
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color.White.copy(alpha = 0.22f) else colors.hairline)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Room Chat",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val liveInChatTotal = presenceSnapshot.inChatCount + 1
                                Surface(
                                    shape = CircleShape,
                                    color = if (presenceSnapshot.inChatCount > 0) {
                                        emeraldTint.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                                    } else {
                                        pillBg
                                    },
                                    border = if (presenceSnapshot.inChatCount > 0) {
                                        BorderStroke(0.8.dp, emeraldTint.copy(alpha = 0.45f))
                                    } else {
                                        null
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (presenceSnapshot.inChatCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(emeraldTint)
                                            )
                                        }
                                        val pillLabel = when {
                                            presenceSnapshot.isAnyoneTyping -> {
                                                val tCount = presenceSnapshot.typingMembers.size
                                                if (tCount == 1) "${presenceSnapshot.typingMembers.first().displayName.substringBefore(" ").take(10)} typing..."
                                                else "$tCount typing..."
                                            }
                                            presenceSnapshot.inChatCount > 0 -> "$liveInChatTotal in chat"
                                            !subtitleOverride.isNullOrBlank() -> subtitleOverride
                                            playerCount > 0 -> "$playerCount players"
                                            else -> "Live"
                                        }
                                        Text(
                                            text = pillLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ).withTabularDigits(),
                                            color = if (presenceSnapshot.inChatCount > 0) emeraldTint else colors.textSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        if (onToggleMutePopups != null) {
                            IconButton(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onToggleMutePopups()
                                },
                                modifier = Modifier.testTag("${sheetTestTag}_mute_toggle")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(pillBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPopupsMuted) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                                        contentDescription = if (isPopupsMuted) "Unmute chat popups" else "Mute chat popups",
                                        tint = if (isPopupsMuted) colors.textSecondary else colors.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { dismissClean() },
                            modifier = Modifier.testTag("${sheetTestTag}_close")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(pillBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close room chat",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Slim live presence strip
                    AnimatedVisibility(
                        visible = presenceSnapshot.members.isNotEmpty(),
                        enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                        exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                    ) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = presenceSnapshot.members,
                                key = { _, m -> "presence_${m.uid}" },
                                contentType = { _, _ -> "presence_member" }
                            ) { _, member ->
                                val ringColor = parseAccentColor(member.colorHex, emeraldTint)
                                Surface(
                                    shape = CircleShape,
                                    color = if (member.isTyping) {
                                        ringColor.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                                    } else {
                                        pillBg
                                    },
                                    border = BorderStroke(
                                        0.9.dp,
                                        if (member.isTyping) ringColor.copy(alpha = 0.65f) else hairlineColor
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 4.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(ringColor.copy(alpha = 0.22f))
                                                .border(1.4.dp, ringColor, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (member.photoUrl.isNotBlank()) {
                                                val avatarPx = remember(density) { with(density) { 20.dp.roundToPx() } }
                                                val avatarContext = view.context
                                                val avatarRequest = remember(avatarContext, member.photoUrl, avatarPx) {
                                                    ImageRequest.Builder(avatarContext)
                                                        .data(member.photoUrl)
                                                        .size(avatarPx, avatarPx)
                                                        .precision(Precision.INEXACT)
                                                        .crossfade(false)
                                                        .build()
                                                }
                                                AsyncImage(
                                                    model = avatarRequest,
                                                    contentDescription = member.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.matchParentSize()
                                                )
                                            } else {
                                                Text(
                                                    text = member.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ringColor
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (member.isTyping) {
                                                "${member.displayName.substringBefore(" ").take(12)} · Typing..."
                                            } else {
                                                "${member.displayName.substringBefore(" ").take(12)} · In chat"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = if (member.isTyping) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = if (member.isTyping) ringColor else colors.textSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = hairlineColor, thickness = 0.8.dp)
                }

                // Message Feed + Floating Jump-to-Bottom Button
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Say hi to the table",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Drop a quick taunt or message while you play.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    } else {
                        com.example.ui.components.ProvideGentleVerticalScrollSlop {
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = feedAlpha }
                                .pointerInput(sheetTestTag) {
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
                                },
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 10.dp,
                                bottom = if (typingDockedMembers.isNotEmpty()) 30.dp else 10.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            itemsIndexed(
                                items = orderedReversed,
                                key = { idx, m -> m.id.ifBlank { "msg_$idx" } },
                                contentType = { _, m -> if (m.isSystem) "room_system" else "room_bubble" }
                            ) { idx, msg ->
                                // In reverseLayout: index+1 is OLDER (above), index-1 is NEWER (below)
                                val older = orderedReversed.getOrNull(idx + 1)
                                val newer = orderedReversed.getOrNull(idx - 1)
                                val sameAsOlder = older != null &&
                                    !msg.isSystem && !older.isSystem &&
                                    older.senderUid.isNotBlank() &&
                                    older.senderUid == msg.senderUid &&
                                    (msg.timestampMs <= 0L || older.timestampMs <= 0L ||
                                        kotlin.math.abs(msg.timestampMs - older.timestampMs) <= MESSAGE_GROUP_WINDOW_MS)
                                val sameAsNewer = newer != null &&
                                    !msg.isSystem && !newer.isSystem &&
                                    newer.senderUid.isNotBlank() &&
                                    newer.senderUid == msg.senderUid &&
                                    (msg.timestampMs <= 0L || newer.timestampMs <= 0L ||
                                        kotlin.math.abs(newer.timestampMs - msg.timestampMs) <= MESSAGE_GROUP_WINDOW_MS)
                                val topGap = if (sameAsOlder) 3.dp else 10.dp
                                val isMine = currentUserId.isNotBlank() && msg.senderUid == currentUserId
                                val isFreshOwnSend = isMine && msg.id.isNotBlank() &&
                                    msg.id in freshlySentAnimIds && msg.id !in completedSendAnimIds

                                Box(modifier = Modifier.padding(top = topGap)) {
                                    if (msg.isSystem) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (colors.isDark) Color.White.copy(alpha = 0.06f) else colors.surfaceElevated.copy(alpha = 0.85f)
                                            ) {
                                                Text(
                                                    text = msg.text,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    color = colors.textSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        ModernRoomBubbleRow(
                                            message = msg,
                                            isMine = isMine,
                                            showHeaderAndAvatar = !sameAsOlder,
                                            isGroupedBelow = sameAsNewer,
                                            isSelectedForMenu = actionTarget?.first?.id == msg.id,
                                            shouldAnimateSendEntrance = isFreshOwnSend,
                                            onSendEntranceFinished = { completedId ->
                                                completedSendAnimIds.add(completedId)
                                                if (completedId in freshlySentAnimIds) {
                                                    freshlySentAnimIds = freshlySentAnimIds - completedId
                                                }
                                            },
                                            onTapReply = onMessageTapForReply,
                                            onLongPress = { targetMsg, bounds ->
                                                actionTarget = targetMsg to bounds
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }

                    DockedTypingIndicatorPill(
                        visible = typingDockedMembers.isNotEmpty(),
                        members = typingDockedMembers,
                        onClick = {
                            wasNearBottom = true
                            scope.launch { listState.scrollToTrueBottomReversed(animated = true, cancelOngoing = true) }
                        },
                        testTag = "${sheetTestTag}_typing_pill",
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 6.dp)
                    )

                    ScrollToBottomActionCluster(
                        visible = showJumpButton,
                        unreadCount = unseenWhileScrolledCount,
                        unreadPreview = latestUnreadPreview,
                        containerColor = if (colors.isDark) Color(0xFF201E1D) else colors.surfaceElevated,
                        borderColor = hairlineColor,
                        iconTint = colors.textPrimary,
                        contentDescription = "Jump to latest message",
                        onClick = {
                            unseenWhileScrolledCount = 0
                            latestUnreadPreview = null
                            wasNearBottom = true
                            scope.launch { listState.scrollToTrueBottomReversed(animated = true, cancelOngoing = true) }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 10.dp),
                        fabTestTag = "${sheetTestTag}_scroll_bottom_fab"
                    )
                }

                // Quote-reply preview strip
                AnimatedVisibility(
                    visible = !replyTargetSnippet.isNullOrBlank(),
                    enter = expandVertically(tween(140)) + fadeIn(tween(120)),
                    exit = shrinkVertically(tween(120)) + fadeOut(tween(100))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.primary.copy(alpha = if (colors.isDark) 0.14f else 0.09f))
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (!replyTargetLabel.isNullOrBlank()) {
                                Text(
                                    text = "Replying to $replyTargetLabel",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    color = colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = replyTargetSnippet.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (onCancelReply != null) {
                            IconButton(onClick = onCancelReply) {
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

                // Collapsible quick-taunt tray
                AnimatedVisibility(
                    visible = showQuickTray && quickTaunts.isNotEmpty(),
                    enter = expandVertically(tween(170)) + fadeIn(tween(140)),
                    exit = shrinkVertically(tween(140)) + fadeOut(tween(110))
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 4.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = quickTaunts,
                            key = { idx, t -> "taunt_${idx}_$t" },
                            contentType = { _, _ -> "quick_taunt" }
                        ) { _, taunt ->
                            Surface(
                                onClick = {
                                    sendNow(taunt)
                                    showQuickTray = false
                                },
                                shape = CircleShape,
                                color = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.surfaceElevated,
                                border = BorderStroke(0.9.dp, hairlineColor),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 36.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = taunt,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Pill Composer Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (quickTaunts.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                showQuickTray = !showQuickTray
                                if (showQuickTray) {
                                    dismissKeyboardNow()
                                }
                            },
                            modifier = Modifier.testTag("${sheetTestTag}_quick_taunt_toggle")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (showQuickTray) colors.primary.copy(alpha = 0.22f) else pillBg
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = if (showQuickTray) "Hide quick taunts" else "Show quick taunts",
                                    tint = if (showQuickTray) colors.primary else colors.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            showQuickTray = false
                            dismissKeyboardNow()
                            showGifPicker = true
                        },
                        modifier = Modifier.testTag("${sheetTestTag}_gif_toggle")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showGifPicker) colors.primary.copy(alpha = 0.22f) else pillBg
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GifBox,
                                contentDescription = "Send GIF or Sticker",
                                tint = if (showGifPicker) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.surfaceElevated,
                        border = BorderStroke(
                            width = if (isInputFocused) 1.2.dp else 0.9.dp,
                            color = if (isInputFocused) colors.primary.copy(alpha = 0.65f) else hairlineColor
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp, max = 96.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = "Message room...",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = colors.textSecondary.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { next ->
                                    val clipped = next.take(300)
                                    draft = clipped
                                    onDraftChanged(clipped)
                                },
                                singleLine = false,
                                maxLines = 3,
                                cursorBrush = SolidColor(colors.primary),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { sendNow() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { isInputFocused = it.isFocused }
                                    .testTag("${sheetTestTag}_input")
                            )
                        }
                    }

                    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
                    IconButton(
                        onClick = { sendNow() },
                        enabled = canSend,
                        modifier = Modifier
                            .graphicsLayer {
                                val s = sendScaleState.value * sendRecoilAnim.value
                                scaleX = s
                                scaleY = s
                            }
                            .testTag("${sheetTestTag}_send")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canSend) {
                                        Brush.linearGradient(
                                            listOf(colors.primary, colors.primary.copy(alpha = 0.82f))
                                        )
                                    } else {
                                        Brush.linearGradient(listOf(pillBg, pillBg))
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send message",
                                tint = if (canSend) colors.onPrimary else colors.textSecondary.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer {
                                        val lift = sendLiftAnim.value
                                        val dir = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
                                        translationX = 4.dp.toPx() * lift * dir
                                        translationY = -4.dp.toPx() * lift
                                        val iconScale = 1f + 0.12f * lift
                                        scaleX = iconScale
                                        scaleY = iconScale
                                        rotationZ = -8f * lift * dir
                                    }
                            )
                        }
                    }
                }
            }
        }

        val activePopupMsg = actionTarget?.first
        val retainedPopupMsg = remember { mutableStateOf(activePopupMsg) }
        if (activePopupMsg != null) {
            androidx.compose.runtime.SideEffect { retainedPopupMsg.value = activePopupMsg }
        }
        val popupMsg = activePopupMsg ?: retainedPopupMsg.value
        val popupIsOwn = popupMsg != null && currentUserId.isNotBlank() && popupMsg.senderUid == currentUserId
        val popupCopyPayload = popupMsg?.let { m ->
            m.text.ifBlank { m.mediaUrl.ifBlank { m.stickerId } }
        }.orEmpty()
        val popupActions = if (popupMsg != null && !popupMsg.isSystem) {
            buildList {
                if (onMessageTapForReply != null) {
                    add(
                        MessagePopupAction(
                            id = "reply",
                            label = "Reply",
                            icon = Icons.AutoMirrored.Outlined.Reply,
                            testTag = "room_msg_action_reply",
                            isHighlighted = true,
                            onClick = { onMessageTapForReply(popupMsg) }
                        )
                    )
                }
                if (popupCopyPayload.isNotBlank()) {
                    add(
                        MessagePopupAction(
                            id = "copy",
                            label = "Copy",
                            icon = Icons.Outlined.ContentCopy,
                            testTag = "room_msg_action_copy",
                            onClick = {
                                clipboardManager.setText(AnnotatedString(popupCopyPayload))
                            }
                        )
                    )
                }
                val isSaveable = popupMsg.mediaUrl.startsWith("http://") || popupMsg.mediaUrl.startsWith("https://")
                if (onSaveMedia != null && isSaveable) {
                    add(
                        MessagePopupAction(
                            id = "save",
                            label = "Save",
                            icon = Icons.Rounded.Download,
                            testTag = "room_msg_action_save",
                            onClick = { onSaveMedia(popupMsg) }
                        )
                    )
                }
            }
        } else {
            emptyList()
        }
        MessageActionPopup(
            visible = activePopupMsg != null && popupMsg != null,
            itemKey = popupMsg?.id ?: "room_none",
            targetBoundsInRoot = actionTarget?.second,
            isOwn = popupIsOwn,
            isLight = !colors.isDark,
            isNothing = colors.isNothing,
            accentColor = colors.primary,
            showReactions = onReactMessage != null && popupMsg != null && !popupMsg.isSystem,
            onReact = if (onReactMessage != null && popupMsg != null) { emoji ->
                onReactMessage(popupMsg, emoji)
            } else null,
            actions = popupActions,
            showDeleteSection = onDeleteMessage != null && popupIsOwn && popupMsg != null && !popupMsg.isSystem,
            canDeleteForEveryone = false,
            onDeleteForMe = if (onDeleteMessage != null && popupMsg != null) {
                { onDeleteMessage(popupMsg) }
            } else null,
            onDismiss = { actionTarget = null }
        )
    }

    if (showGifPicker) {
        RoomGifPickerHost(
            uploadChatId = gifUploadChatId,
            onDismiss = { showGifPicker = false },
            onSelectMedia = { selected ->
                showGifPicker = false
                FeedbackManager.playMessageSent()
                if (onSendGif != null) {
                    onSendGif(selected)
                } else {
                    onSendMessage(selected)
                }
                onClearTyping()
                unseenWhileScrolledCount = 0
                latestUnreadPreview = null
                wasNearBottom = true
                scope.launch { listState.scrollToTrueBottomReversed(animated = true) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModernRoomBubbleRow(
    message: ModernRoomChatMessage,
    isMine: Boolean,
    showHeaderAndAvatar: Boolean,
    isGroupedBelow: Boolean,
    isSelectedForMenu: Boolean = false,
    shouldAnimateSendEntrance: Boolean = false,
    onSendEntranceFinished: (String) -> Unit = {},
    onTapReply: ((ModernRoomChatMessage) -> Unit)?,
    onLongPress: ((ModernRoomChatMessage, Rect?) -> Unit)? = null
) {
    val colors = MorganTheme.colors
    val density = LocalDensity.current
    val senderAccent = parseAccentColor(message.accentColorHex, colors.primary)
    val timeLabel = remember(message.timestampMs) { formatShortClock(message.timestampMs) }
    var bubbleBoundsRef = remember(message.id) { arrayOfNulls<Rect>(1) }
    val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
    val latestOnSendFinished by rememberUpdatedState(onSendEntranceFinished)
    val shouldRunSendEntrance = remember(message.id) { shouldAnimateSendEntrance && !reducedMotion }
    var isSendEntranceActive by remember(message.id) { mutableStateOf(shouldRunSendEntrance) }
    val sendEnterAnim = if (shouldRunSendEntrance) {
        val anim = remember(message.id) { Animatable(0f) }
        LaunchedEffect(message.id) {
            try {
                if (anim.value < 1f) {
                    anim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 230,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    )
                }
            } finally {
                isSendEntranceActive = false
                latestOnSendFinished(message.id)
            }
        }
        anim
    } else {
        null
    }
    val sendStartOffsetPx = remember(density, shouldRunSendEntrance) {
        if (shouldRunSendEntrance) with(density) { 22.dp.toPx() } else 0f
    }
    val selectionScaleState = animateFloatAsState(
        targetValue = if (isSelectedForMenu) 1.02f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
        label = "room_msg_menu_scale"
    )
    val selectionRimColor = if (colors.isNothing && !colors.isDark) {
        NothingLightTokens.hairlineStrong
    } else {
        colors.primary
    }

    val bubbleShape = if (isMine) {
        RoundedCornerShape(
            topStart = 18.dp,
            topEnd = if (showHeaderAndAvatar) 18.dp else 6.dp,
            bottomStart = 18.dp,
            bottomEnd = if (isGroupedBelow) 6.dp else 18.dp
        )
    } else {
        RoundedCornerShape(
            topStart = if (showHeaderAndAvatar) 18.dp else 6.dp,
            topEnd = 18.dp,
            bottomStart = if (isGroupedBelow) 6.dp else 18.dp,
            bottomEnd = 18.dp
        )
    }

    val outgoingBg = colors.primary.copy(alpha = if (colors.isDark) 0.28f else 0.16f)
    val incomingBg = if (colors.isDark) Color.White.copy(alpha = 0.065f) else colors.surfaceElevated
    val needsLayer = (isSendEntranceActive && sendEnterAnim != null) || isSelectedForMenu
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (needsLayer) {
                    Modifier.graphicsLayer {
                        val p = if (isSendEntranceActive && sendEnterAnim != null) sendEnterAnim.value else 1f
                        val inv = 1f - p
                        translationY = sendStartOffsetPx * inv
                        val enterS = 0.94f + 0.06f * p
                        val s = enterS * selectionScaleState.value
                        scaleX = s
                        scaleY = s
                        alpha = if (isSendEntranceActive && sendEnterAnim != null) (p * 1.15f).coerceIn(0f, 1f) else 1f
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (isMine) 0.92f else 0.08f, 1f)
                    }
                } else {
                    Modifier
                }
            ),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isMine) {
            if (showHeaderAndAvatar) {
                Box(
                    modifier = Modifier
                        .padding(top = 18.dp, end = 8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(senderAccent.copy(alpha = 0.22f))
                        .border(1.2.dp, senderAccent.copy(alpha = 0.72f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (message.photoUrl.isNotBlank()) {
                        val avatarPx = remember(density) { with(density) { 24.dp.roundToPx() } }
                        val avatarRequest = remember(context, message.photoUrl, avatarPx) {
                            ImageRequest.Builder(context)
                                .data(message.photoUrl)
                                .size(avatarPx, avatarPx)
                                .precision(Precision.INEXACT)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = avatarRequest,
                            contentDescription = message.senderName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Text(
                            text = message.senderName.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = senderAccent
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.width(32.dp))
            }
        }

        Column(
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .onGloballyPositioned { coords ->
                    bubbleBoundsRef[0] = coords.boundsInRoot()
                }
        ) {
            if (!isMine && showHeaderAndAvatar) {
                Text(
                    text = message.senderName.ifBlank { "Player" },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = senderAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                )
            }

            val gifWidthPx = remember(density) { with(density) { 196.dp.roundToPx() } }
            val gifHeightPx = remember(density) { with(density) { 148.dp.roundToPx() } }
            val gifImageLoader = rememberMorganGifImageLoader()
            val resolvedMediaUrl = remember(message.mediaUrl, message.stickerId, message.text) {
                val trimmedText = message.text.trim()
                val textIsRemoteGif = (trimmedText.startsWith("http://") || trimmedText.startsWith("https://")) &&
                    !trimmedText.contains(' ') &&
                    (trimmedText.contains(".gif", ignoreCase = true) ||
                        trimmedText.contains("giphy.com", ignoreCase = true) ||
                        trimmedText.contains("tenor.com", ignoreCase = true) ||
                        trimmedText.contains("room_gif_", ignoreCase = true))
                when {
                    message.mediaUrl.startsWith("http://") || message.mediaUrl.startsWith("https://") -> message.mediaUrl
                    message.stickerId.startsWith("http://") || message.stickerId.startsWith("https://") -> message.stickerId
                    textIsRemoteGif -> trimmedText
                    else -> ""
                }
            }
            val matchedSticker = remember(message.stickerId, resolvedMediaUrl) {
                if (resolvedMediaUrl.isNotEmpty() || message.stickerId.isBlank()) null
                else KineticStickerPack.all.firstOrNull { it.id == message.stickerId }
            }
            val displayText = remember(message.text, matchedSticker, resolvedMediaUrl, message.stickerId, message.replyToText) {
                when {
                    resolvedMediaUrl.isNotEmpty() && message.text.trim() == resolvedMediaUrl -> ""
                    message.text.isNotBlank() -> message.text
                    matchedSticker == null && resolvedMediaUrl.isEmpty() && message.stickerId.isNotBlank() && message.replyToText.isBlank() -> "Sticker"
                    else -> ""
                }
            }

            val bubbleInteractionModifier = Modifier.combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onTapReply?.invoke(message) },
                onLongClick = {
                    if (onLongPress != null) {
                        FeedbackManager.playUiTap()
                        onLongPress(message, bubbleBoundsRef[0])
                    }
                }
            )

            if (matchedSticker != null) {
                KineticStickerCard(
                    sticker = matchedSticker,
                    compact = true,
                    modifier = Modifier
                        .size(78.dp)
                        .then(bubbleInteractionModifier)
                )
            } else if (resolvedMediaUrl.isNotEmpty()) {
                val isGifMedia = remember(resolvedMediaUrl) {
                    resolvedMediaUrl.contains(".gif", ignoreCase = true) ||
                        resolvedMediaUrl.contains("giphy", ignoreCase = true) ||
                        resolvedMediaUrl.contains("tenor", ignoreCase = true) ||
                        resolvedMediaUrl.contains("gif", ignoreCase = true)
                }
                val gifRequest = remember(context, resolvedMediaUrl, gifWidthPx, gifHeightPx) {
                    ImageRequest.Builder(context)
                        .data(resolvedMediaUrl)
                        .size(gifWidthPx, gifHeightPx)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .build()
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (colors.isDark) Color(0xFF1F1D1B) else colors.surfaceElevated,
                    border = if (isSelectedForMenu) {
                        BorderStroke(1.5.dp, selectionRimColor)
                    } else {
                        BorderStroke(0.8.dp, senderAccent.copy(alpha = 0.25f))
                    },
                    modifier = bubbleInteractionModifier
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 132.dp, max = 216.dp)
                            .heightIn(min = 104.dp, max = 180.dp)
                    ) {
                        AsyncImage(
                            model = gifRequest,
                            imageLoader = gifImageLoader,
                            contentDescription = if (isGifMedia) "Animated GIF" else "Room media",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 196.dp, height = 148.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        if (isGifMedia) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = "GIF",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.4.sp,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                        if (displayText.isBlank() && timeLabel.isNotEmpty() && !isGroupedBelow) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.56f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp).withTabularDigits(),
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (displayText.isNotBlank() || message.replyToText.isNotBlank()) {
                Surface(
                    shape = bubbleShape,
                    color = if (isMine) outgoingBg else incomingBg,
                    border = when {
                        isSelectedForMenu -> BorderStroke(1.5.dp, selectionRimColor)
                        isMine -> BorderStroke(0.7.dp, colors.primary.copy(alpha = 0.30f))
                        else -> BorderStroke(0.7.dp, senderAccent.copy(alpha = 0.16f))
                    },
                    modifier = bubbleInteractionModifier
                ) {
                    val stripeColor = senderAccent.copy(alpha = 0.78f)
                    Column(
                        modifier = Modifier
                            .then(
                                if (!isMine) {
                                    Modifier.drawBehind {
                                        val stripeW = 2.5.dp.toPx()
                                        drawRect(
                                            color = stripeColor,
                                            topLeft = Offset.Zero,
                                            size = Size(width = stripeW, height = size.height)
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(
                                start = if (isMine) 12.dp else 12.dp,
                                end = 12.dp,
                                top = 8.dp,
                                bottom = 7.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (message.replyToText.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (colors.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                if (message.replyToSenderName.isNotBlank()) {
                                    Text(
                                        text = message.replyToSenderName,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = senderAccent,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = message.replyToText,
                                    fontSize = 11.sp,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (displayText.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = displayText,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        lineHeight = 18.sp
                                    ),
                                    color = colors.textPrimary,
                                    softWrap = true,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (timeLabel.isNotEmpty() && !isGroupedBelow) {
                                    Text(
                                        text = timeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp
                                        ).withTabularDigits(),
                                        color = colors.textSecondary.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        } else if (timeLabel.isNotEmpty() && !isGroupedBelow) {
                            Text(
                                text = timeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp
                                ).withTabularDigits(),
                                color = colors.textSecondary.copy(alpha = 0.72f),
                                maxLines = 1,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }
        }
    }
}
