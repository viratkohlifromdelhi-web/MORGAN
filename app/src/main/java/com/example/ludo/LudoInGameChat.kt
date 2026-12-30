package com.example.ludo

import android.content.Context
import android.net.Uri
import android.view.View
import android.view.inputmethod.InputMethodManager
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.components.DockedTypingIndicatorPill
import com.example.ui.components.DockedTypingMember
import com.example.ui.components.ScrollToBottomActionCluster
import com.example.ui.components.UnreadMessagePreview
import com.example.ui.components.distanceFromBottomPxReversed
import com.example.ui.components.isItemHalfVisible
import com.example.ui.components.scrollToTrueBottomReversed
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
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
import com.example.ui.theme.safeCutoutTopPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import android.os.SystemClock
import androidx.compose.animation.core.Spring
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

    val isNothing = colors.isNothing
    val nothingTokens = com.example.ui.theme.nothingTokensFor(colors.isDark)
    val amberAccent = if (colors.isDark) Color(0xFFF59E0B) else Color(0xFFD97706)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = if (isNothing) {
                nothingTokens.surfaceCard.copy(alpha = 0.96f)
            } else if (colors.isDark) {
                Color(0xF526221E)
            } else {
                colors.surface.copy(alpha = 0.98f)
            },
            shape = RoundedCornerShape(25.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (showSoundboardStrip) {
                    amberAccent.copy(alpha = 0.65f)
                } else if (isNothing) {
                    nothingTokens.hairline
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
                    val gameEmojis by com.example.data.ReactionPreferences.gameEmojis.collectAsStateWithLifecycle()
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        gameEmojis.forEachIndexed { idx, emoji ->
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
                                modifier = Modifier.testTag("ludo_quick_reaction_${idx}_$emoji")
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
 * Full In-Game Room Chat rendered as a keyboard-aware Material 3 ModalBottomSheet.
 * Expands up to 88% of viewport height (clearing safe cutout top padding), uses `reverseLayout = true`
 * + `Modifier.weight(1f)` for generous message room, and auto-collapses the single 36.dp Quick Bar
 * the instant the keyboard opens (`WindowInsets.isImeVisible`).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LudoInGameChatModalSheet(
    chatMessagesFlow: StateFlow<List<LudoChatMessage>>,
    isChatExpandedFlow: StateFlow<Boolean>,
    roomBadgeText: String = "",
    currentUserUid: String = "",
    replyTarget: LudoChatMessage? = null,
    onClearReplyTarget: () -> Unit = {},
    onSelectReplyTarget: (LudoChatMessage) -> Unit = {},
    onDismiss: () -> Unit,
    onSendQuickReaction: (String) -> Unit,
    onSendTextMessage: (text: String, replyToSender: String, replyToPreview: String) -> Unit,
    typingMembers: List<DockedTypingMember> = emptyList()
) {
    val isExpanded by isChatExpandedFlow.collectAsStateWithLifecycle()
    val hostKeyboardController = LocalSoftwareKeyboardController.current
    val hostFocusManager = LocalFocusManager.current
    val hostView = LocalView.current
    var modalWindowView by remember { mutableStateOf<View?>(null) }
    var modalFocusManager by remember { mutableStateOf(hostFocusManager) }
    var modalKeyboardController by remember { mutableStateOf(hostKeyboardController) }

    fun dismissKeyboardNow() {
        modalFocusManager.clearFocus(force = true)
        hostFocusManager.clearFocus(force = true)
        modalKeyboardController?.hide()
        hostKeyboardController?.hide()
        val imm = hostView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        modalWindowView?.windowToken?.let { token ->
            imm?.hideSoftInputFromWindow(token, 0)
        }
        imm?.hideSoftInputFromWindow(hostView.windowToken, 0)
    }

    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            dismissKeyboardNow()
        }
    }
    if (!isExpanded) return

    val chatMessages by chatMessagesFlow.collectAsStateWithLifecycle()
    val reversedMessages = remember(chatMessages) { chatMessages.asReversed() }
    val colors = MorganTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inputFocusRequester = remember { FocusRequester() }
    var draft by rememberSaveable { mutableStateOf("") }
    var showGifSheet by rememberSaveable { mutableStateOf(false) }
    var isInputFocused by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val isImeVisible = WindowInsets.isImeVisible
    var manualQuickBarOverride by remember { mutableStateOf<Boolean?>(null) }

    // Auto-collapse Quick Bar immediately whenever keyboard opens so messages keep full breathing room
    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            manualQuickBarOverride = null
        }
    }
    val showQuickBar = manualQuickBarOverride ?: !isImeVisible

    val density = LocalDensity.current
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
    val isInlineTypingVisible by remember(listState, showTypingBubble) {
        derivedStateOf { showTypingBubble && listState.isItemHalfVisible("typing_indicator_bubble") }
    }

    var unseenWhileScrolledCount by remember { mutableIntStateOf(0) }
    var latestUnreadPreview by remember { mutableStateOf<UnreadMessagePreview?>(null) }
    var wasNearBottom by remember { mutableStateOf(true) }
    var hasPerformedInitialScroll by remember { mutableStateOf(false) }
    val latestMessageKey = chatMessages.lastOrNull()?.id
    var previousLatestKey by remember { mutableStateOf<String?>(null) }

    val showJumpButton by remember(listState, showFabThresholdPx) {
        derivedStateOf {
            listState.layoutInfo.totalItemsCount > 0 &&
                (distanceFromBottomPx > showFabThresholdPx || unseenWhileScrolledCount > 0)
        }
    }
    val feedAlpha by animateFloatAsState(
        targetValue = if (hasPerformedInitialScroll || chatMessages.isEmpty()) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "ludo_chat_anchor_alpha"
    )

    // Keep wasNearBottom synced when user scroll settles
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to isNearBottom }
            .collect { (scrolling, nearNow) ->
                if (!scrolling && hasPerformedInitialScroll) {
                    wasNearBottom = nearNow
                }
            }
    }

    // Guaranteed open-to-latest jump without interrupting early scrolls
    LaunchedEffect(chatMessages.isNotEmpty()) {
        if (chatMessages.isEmpty() || hasPerformedInitialScroll) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        val alreadyAtBottom = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        if (!alreadyAtBottom && !listState.isScrollInProgress) {
            listState.scrollToItem(0, 0)
        }
        unseenWhileScrolledCount = 0
        latestUnreadPreview = null
        wasNearBottom = true
        previousLatestKey = chatMessages.lastOrNull()?.id
        hasPerformedInitialScroll = true
    }

    // Keep pinned on real IME / Quick Bar resize
    LaunchedEffect(showQuickBar) {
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
                if (hasPerformedInitialScroll && !listState.isScrollInProgress && chatMessages.isNotEmpty() &&
                    listState.distanceFromBottomPxReversed() <= strictBottomPx
                ) {
                    unseenWhileScrolledCount = 0
                    latestUnreadPreview = null
                    listState.scrollToTrueBottomReversed(animated = false)
                }
            }
    }

    // Smart auto-scroll keyed on latest message ID (never .size)
    LaunchedEffect(latestMessageKey, hasPerformedInitialScroll) {
        if (!hasPerformedInitialScroll || chatMessages.isEmpty()) return@LaunchedEffect
        val latest = chatMessages.lastOrNull() ?: return@LaunchedEffect
        val prevKey = previousLatestKey
        previousLatestKey = latest.id
        if (prevKey == null || latest.id == prevKey) return@LaunchedEffect

        if (latest.senderUid == currentUserUid && currentUserUid.isNotBlank()) {
            unseenWhileScrolledCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            listState.scrollToTrueBottomReversed(animated = true)
        } else if (!listState.isScrollInProgress && (isNearBottom || wasNearBottom)) {
            unseenWhileScrolledCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            listState.scrollToTrueBottomReversed(animated = true)
        } else {
            val prevIdx = if (prevKey != null) chatMessages.indexOfLast { it.id == prevKey } else -1
            unseenWhileScrolledCount += if (prevIdx < 0) 1 else (chatMessages.size - prevIdx - 1).coerceAtLeast(1)
            val snippet = when {
                latest.isStickerOrGif -> "Sticker"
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

    val dismissClean: () -> Unit = {
        dismissKeyboardNow()
        onDismiss()
    }

    BackHandler(enabled = true) { dismissClean() }

    DisposableEffect(Unit) {
        onDispose {
            dismissKeyboardNow()
        }
    }

    val ludoBanterStickers = remember {
        KineticStickerPack.byCategory(KineticStickerCategory.LUDO_BANTER)
    }

    // Auto-focus reply composer only when opened directly from a reply tap
    LaunchedEffect(replyTarget?.id) {
        if (replyTarget != null) {
            withFrameNanos { }
            delay(60L)
            runCatching { inputFocusRequester.requestFocus() }
            (modalKeyboardController ?: hostKeyboardController)?.show()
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
            unseenWhileScrolledCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            scope.launch { listState.scrollToTrueBottomReversed(animated = true) }
        }
    }

    val safeTop = safeCutoutTopPadding(extraTop = 12.dp)
    val pillSurfaceColor = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.surfaceElevated
    val hairlineColor = if (colors.isDark) Color.White.copy(alpha = 0.07f) else colors.hairline.copy(alpha = 0.55f)
    val resolvedRoomBadge = roomBadgeText.ifBlank { "Live Room" }

    ModalBottomSheet(
        onDismissRequest = dismissClean,
        sheetState = sheetState,
        dragHandle = null,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier
            .padding(top = safeTop)
            .testTag("ludo_chat_drawer")
    ) {
        val sheetView = LocalView.current
        val sheetFocusManager = LocalFocusManager.current
        val sheetKeyboardController = LocalSoftwareKeyboardController.current
        SideEffect {
            modalWindowView = sheetView
            modalFocusManager = sheetFocusManager
            modalKeyboardController = sheetKeyboardController
        }
        BackHandler(enabled = true) { dismissClean() }
        DisposableEffect(Unit) {
            onDispose {
                sheetFocusManager.clearFocus(force = true)
                sheetKeyboardController?.hide()
                val imm = sheetView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(sheetView.windowToken, 0)
                dismissKeyboardNow()
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .imePadding()
                .navigationBarsPadding()
        ) {
            // Compact drag handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 8.dp, bottom = 2.dp)
                    .size(width = 36.dp, height = 3.5.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color.White.copy(alpha = 0.18f) else colors.hairline)
            )

            // 1. Slim Polished Header (48.dp) with tucked room status pill + 32.dp circular close button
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
                    text = stringResource(R.string.ludo_chat_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1
                )
                Surface(
                    shape = CircleShape,
                    color = colors.accentGold.copy(alpha = if (colors.isDark) 0.14f else 0.16f),
                    border = BorderStroke(0.8.dp, colors.accentGold.copy(alpha = 0.42f)),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(colors.accentGold)
                        )
                        Text(
                            text = resolvedRoomBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = colors.accentGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    onClick = dismissClean,
                    shape = CircleShape,
                    color = pillSurfaceColor,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("ludo_chat_collapse_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.ludo_chat_close_desc),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.8.dp, color = hairlineColor)

            // 2. Generous Weighted Message Feed (reverseLayout = true, 55%–70%+ height even while typing)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (reversedMessages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (colors.isDark) Color.White.copy(alpha = 0.06f) else colors.surfaceElevated
                        ) {
                            Text(
                                text = stringResource(R.string.ludo_chat_empty),
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = feedAlpha }
                    ) {
                        if (showTypingBubble) {
                            item(key = "typing_indicator_bubble", contentType = "typing_indicator") {
                                val label = com.example.ui.components.formatDockedTypingLabel(typingMembers)
                                if (colors.isNothing) {
                                    val tokens = com.example.ui.theme.nothingTokensFor(colors.isDark)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .padding(top = 4.dp, start = 6.dp, bottom = 2.dp)
                                            .testTag("typing_indicator_bubble")
                                    ) {
                                        com.example.ui.components.NothingTypingWaveBubble(tokens = tokens, compact = true)
                                        Text(
                                            text = label.uppercase(),
                                            style = com.example.ui.theme.NothingTextStyles.MonoPill,
                                            color = tokens.inkSecondary
                                        )
                                    }
                                } else {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp
                                        ),
                                        color = colors.primary,
                                        modifier = Modifier
                                            .padding(top = 4.dp, start = 4.dp)
                                            .testTag("typing_indicator_bubble")
                                    )
                                }
                            }
                        }
                        items(
                            items = reversedMessages,
                            key = { it.id },
                            contentType = { if (it.isQuickEmoji) "ludo_emoji" else "ludo_msg" }
                        ) { msg ->
                            LudoChatRow(
                                message = msg,
                                currentUserUid = currentUserUid,
                                onTapToReply = { onSelectReplyTarget(msg) }
                            )
                        }
                    }
                }

                // Floating Scroll-to-Bottom Arrow Button + unread badge + clickable preview pill
                ScrollToBottomActionCluster(
                    visible = showJumpButton && chatMessages.isNotEmpty(),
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
                        scope.launch { listState.scrollToTrueBottomReversed(animated = true) }
                    },
                    fabTestTag = "ludo_chat_jump_bottom_pill",
                    badgeTestTag = "ludo_chat_unread_badge",
                    previewPillTestTag = "ludo_chat_new_message_preview",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 8.dp)
                )
            }

            DockedTypingIndicatorPill(
                visible = showTypingBubble && !isInlineTypingVisible,
                members = typingMembers,
                onClick = {
                    FeedbackManager.playUiTap()
                    unseenWhileScrolledCount = 0
                    latestUnreadPreview = null
                    wasNearBottom = true
                    scope.launch { listState.scrollToTrueBottomReversed(animated = true) }
                },
                modifier = Modifier
                    .align(Alignment.Start)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )

            // 3. Auto-Collapsing Single 36.dp Quick Bar (Emojis + Refined Tonal Quick Taunts)
            AnimatedVisibility(
                visible = showQuickBar,
                enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                val gameEmojis by com.example.data.ReactionPreferences.gameEmojis.collectAsStateWithLifecycle()
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp)
                        .height(36.dp)
                        .testTag("ludo_chat_quick_bar")
                ) {
                    items(
                        items = gameEmojis,
                        key = { "quick_emoji_$it" },
                        contentType = { "quick_emoji" }
                    ) { emoji ->
                        Surface(
                            onClick = {
                                FeedbackManager.playEmojiPop()
                                onSendQuickReaction(emoji)
                            },
                            shape = CircleShape,
                            color = pillSurfaceColor,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("ludo_quick_emoji_$emoji")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 16.sp)
                            }
                        }
                    }
                    items(
                        items = ludoBanterStickers,
                        key = { "taunt_${it.id}" },
                        contentType = { "quick_taunt" }
                    ) { sticker ->
                        Surface(
                            onClick = {
                                FeedbackManager.playEmojiPop()
                                onSendQuickReaction(sticker.stickerUrl)
                            },
                            shape = RoundedCornerShape(50),
                            color = colors.primary.copy(alpha = if (colors.isDark) 0.14f else 0.12f),
                            border = BorderStroke(0.9.dp, colors.primary.copy(alpha = 0.36f)),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("ludo_quick_taunt_${sticker.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(text = sticker.emoji, fontSize = 13.sp)
                                Text(
                                    text = sticker.headline,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (replyTarget != null) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    LudoReplyPreviewBanner(
                        replyTarget = replyTarget,
                        onClear = onClearReplyTarget
                    )
                }
            }

            // 4. Sleek Borderless Tonal Composer Bar (44.dp input + 36.dp GIF, Bolt, Send buttons)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        showGifSheet = true
                    },
                    shape = CircleShape,
                    color = pillSurfaceColor,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("ludo_chat_gif_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.GifBox,
                            contentDescription = "Open GIF and Stickers picker",
                            tint = colors.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Compact Quick-Taunts toggle button right beside GIF
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        manualQuickBarOverride = !showQuickBar
                    },
                    shape = CircleShape,
                    color = if (showQuickBar) {
                        colors.primary.copy(alpha = if (colors.isDark) 0.22f else 0.16f)
                    } else {
                        pillSurfaceColor
                    },
                    border = if (showQuickBar) {
                        BorderStroke(0.9.dp, colors.primary.copy(alpha = 0.55f))
                    } else null,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("ludo_chat_quick_taunts_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Toggle quick reactions and taunts",
                            tint = if (showQuickBar) colors.primary else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Slim 44.dp borderless tonal text input with Terracotta focus ring only when typing
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = pillSurfaceColor,
                    border = if (isInputFocused) {
                        BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.85f))
                    } else null,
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
                                text = if (replyTarget != null) {
                                    "Reply to ${replyTarget.senderName.ifBlank { "player" }}…"
                                } else {
                                    stringResource(R.string.ludo_chat_input_placeholder)
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = colors.textSecondary.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { if (it.length <= 180) draft = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                color = colors.textPrimary
                            ),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendDraft() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(inputFocusRequester)
                                .onFocusChanged { isInputFocused = it.isFocused }
                                .testTag("ludo_chat_input")
                        )
                    }
                }

                Surface(
                    onClick = sendDraft,
                    enabled = draft.isNotBlank(),
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) colors.primary else pillSurfaceColor,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("ludo_chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chats_send_desc),
                            tint = if (draft.isNotBlank()) colors.onPrimary else colors.textSecondary.copy(alpha = 0.65f),
                            modifier = Modifier.size(17.dp)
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

private fun formatRoomChatTime(ts: Long): String {
    if (ts <= 0L) return ""
    return runCatching {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts))
    }.getOrDefault("")
}

private fun readableSeatTextColor(seatColor: Color, isDark: Boolean): Color {
    val luma = 0.299f * seatColor.red + 0.587f * seatColor.green + 0.114f * seatColor.blue
    return if (!isDark && luma > 0.58f) {
        Color(
            red = seatColor.red * 0.62f,
            green = seatColor.green * 0.62f,
            blue = seatColor.blue * 0.62f,
            alpha = 1f
        )
    } else {
        seatColor
    }
}

@Composable
private fun LudoReplyPreviewBanner(
    replyTarget: LudoChatMessage,
    onClear: () -> Unit
) {
    val colors = MorganTheme.colors
    val seat = LudoSeat.fromIndex(replyTarget.seat)
    val seatLabelColor = readableSeatTextColor(seat.color, colors.isDark)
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
                    color = seatLabelColor,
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
    currentUserUid: String = "",
    onTapToReply: () -> Unit = {}
) {
    val colors = MorganTheme.colors
    val isSystemMessage = message.senderUid.equals("system", ignoreCase = true) ||
        message.senderUid.isBlank() ||
        message.type.equals("system", ignoreCase = true) ||
        message.senderName.equals("Solo Arena", ignoreCase = true) ||
        message.senderName.equals("Arena", ignoreCase = true) ||
        message.senderName.equals("System", ignoreCase = true)

    if (isSystemMessage) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (colors.isDark) Color.White.copy(alpha = 0.06f) else colors.surfaceElevated
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
        return
    }

    val seat = LudoSeat.fromIndex(message.seat)
    val seatLabelColor = readableSeatTextColor(seat.color, colors.isDark)
    val isMine = currentUserUid.isNotBlank() && message.senderUid == currentUserUid
    val context = LocalContext.current
    val mediaUrl = message.resolvedStickerOrMediaUrl
    val sticker = remember(mediaUrl, message.text) {
        KineticStickerPack.resolveByUrl(mediaUrl.ifBlank { message.text })
    }
    val isRemoteMedia = sticker == null &&
        (mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://"))
    var retryNonce by remember(message.id) { mutableStateOf(0) }
    val timeLabel = remember(message.ts) { formatRoomChatTime(message.ts) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTapToReply() },
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Column(
            modifier = Modifier.widthIn(max = 280.dp),
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (!isMine) {
                Text(
                    text = message.senderName.ifBlank { seat.label }.take(18),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = seatLabelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }

            when {
                sticker != null -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = seat.color.copy(alpha = if (colors.isDark) 0.16f else 0.14f),
                        border = BorderStroke(0.9.dp, seat.color.copy(alpha = 0.42f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = sticker.emoji, fontSize = 15.sp)
                            Text(
                                text = sticker.headline,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp
                                ),
                                color = colors.textPrimary
                            )
                        }
                    }
                }
                isRemoteMedia -> {
                    val gifLoader = rememberMorganGifImageLoader()
                    val density = LocalDensity.current
                    val gifWidthPx = remember(density) { with(density) { 164.dp.roundToPx() } }
                    val gifHeightPx = remember(density) { with(density) { 126.dp.roundToPx() } }
                    val imageRequest = remember(context, mediaUrl, retryNonce, gifWidthPx, gifHeightPx) {
                        ImageRequest.Builder(context)
                            .data(mediaUrl)
                            .size(gifWidthPx, gifHeightPx)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .setParameter("retry", retryNonce, memoryCacheKey = null)
                            .build()
                    }
                    var loadFailed by remember(mediaUrl, retryNonce) { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .size(width = 164.dp, height = 126.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.16f))
                            .testTag("ludo_gif_message_${message.id}")
                    ) {
                        if (loadFailed) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { retryNonce++ }
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "GIF\nTap to retry",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            AsyncImage(
                                model = imageRequest,
                                imageLoader = gifLoader,
                                contentDescription = "GIF",
                                contentScale = ContentScale.Crop,
                                onError = { loadFailed = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (timeLabel.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }
                }
                else -> {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isMine) 16.dp else 5.dp,
                            bottomEnd = if (isMine) 5.dp else 16.dp
                        ),
                        color = if (isMine) {
                            colors.primary
                        } else if (colors.isDark) {
                            Color.White.copy(alpha = 0.08f)
                        } else {
                            colors.surfaceElevated
                        }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (message.replyToSender.isNotBlank() || message.replyToPreview.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isMine) colors.onPrimary.copy(alpha = 0.12f)
                                            else colors.canvas.copy(alpha = 0.55f)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 2.5.dp, height = 18.dp)
                                            .clip(CircleShape)
                                            .background(if (isMine) colors.onPrimary.copy(alpha = 0.85f) else seat.color)
                                    )
                                    Text(
                                        text = "${message.replyToSender.ifBlank { "Player" }}: ${message.replyToPreview}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = if (isMine) colors.onPrimary.copy(alpha = 0.82f) else colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = message.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp
                                    ),
                                    color = if (isMine) colors.onPrimary else colors.textPrimary,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (timeLabel.isNotBlank()) {
                                    Text(
                                        text = timeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = if (isMine) {
                                            colors.onPrimary.copy(alpha = 0.72f)
                                        } else {
                                            colors.textSecondary.copy(alpha = 0.75f)
                                        }
                                    )
                                }
                            }
                        }
                    }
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
    currentUserUid: String = "",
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
    val latestMsgId = chatMessages.lastOrNull()?.id

    LaunchedEffect(imeBottom, latestMsgId) {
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
                        items(
                            items = chatMessages,
                            key = { it.id },
                            contentType = { "ludo_chat_msg" }
                        ) { msg ->
                            LudoChatRow(
                                message = msg,
                                currentUserUid = currentUserUid,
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
                    items(
                        items = ludoBanterStickers,
                        key = { it.id },
                        contentType = { "ludo_sticker_pill" }
                    ) { sticker ->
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
            val gameEmojis by com.example.data.ReactionPreferences.gameEmojis.collectAsStateWithLifecycle()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                gameEmojis.forEach { emoji ->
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
                            imageVector = Icons.Outlined.GifBox,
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
    val maxBytes = 8L * 1024L * 1024L
    val fileName = "ludo_${System.currentTimeMillis()}.gif"
    val tempFile = java.io.File(context.cacheDir, "tmp_$fileName")
    try {
        val copiedBytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                tempFile.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        total += read
                        if (total > maxBytes) return@use -1L
                        out.write(buffer, 0, read)
                    }
                    total
                }
            } ?: -1L
        }.getOrDefault(-1L)
        if (copiedBytes <= 0L) return@withContext null

        storageService.uploadFileStream(
            chatId = "ludo_chat",
            objectPath = "chats/ludo_chat/$fileName",
            file = tempFile,
            contentType = "image/gif"
        ).getOrNull()?.publicUrl
    } finally {
        runCatching { if (tempFile.exists()) tempFile.delete() }
    }
}
