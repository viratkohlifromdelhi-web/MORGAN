package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.admin.SuperAdminIdentity
import com.example.data.AppPreloader
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.MessageDeliveryStatus
import com.example.data.ThemeMode
import com.example.data.TypingMemberInfo
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VoiceCallManager
import com.example.data.VoiceParticipant
import com.example.ludo.LudoTopBarEmblem
import com.example.ui.components.ChatListSkeleton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganSquircleShape
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganEmptyState
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.SlidingFilterPillBar
import com.example.ui.theme.SlidingFilterPillItem
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganBounceCombinedClick
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class ChatHubFilter {
    ALL,
    UNREAD,
    PERSONAL,
    GROUPS,
    VOICE_LIVE
}

@Composable
fun ChatListPane(
    currentUserId: String,
    currentUser: UserProfile?,
    chatsState: UiState<List<ChatRoom>>,
    selectedChatId: String?,
    themeMode: ThemeMode,
    activeFilter: ChatHubFilter = ChatHubFilter.ALL,
    selectedFilterFlow: StateFlow<ChatHubFilter>? = null,
    homeFilteredListsFlow: StateFlow<HomeFilteredLists>? = null,
    onSelectFilter: (ChatHubFilter) -> Unit,
    onSelectChat: (String) -> Unit,
    onLongPressChat: (ChatRoom) -> Unit = {},
    onOpenNewChat: () -> Unit,
    onOpenCreateGroup: () -> Unit = onOpenNewChat,
    onStartDemoChat: () -> Unit,
    onOpenProfile: () -> Unit,
    onCycleTheme: () -> Unit,
    hasOngoingLudoRoom: Boolean = false,
    onOpenLudo: () -> Unit = {},
    onOpenAdminPanel: () -> Unit = {},
    onOpenWorld: () -> Unit = {},
    onlineUserIds: Set<String> = emptySet(),
    typingByChatId: Map<String, List<TypingMemberInfo>> = emptyMap(),
    activeVoiceByChannel: Map<String, List<VoiceParticipant>> = emptyMap(),
    uiChatRows: List<UiChatRow>? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isAdmin = SuperAdminIdentity.isSuperAdminUser(currentUser)
    val isLiveSyncing by AppPreloader.isLiveSyncing.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var titleTapCount by remember { mutableIntStateOf(0) }
    var lastTitleTapMs by remember { mutableLongStateOf(0L) }

    // Collect filter & pre-computed slices strictly inside ChatListPane so filter pill taps
    // never recompose MorganWorkspaceScreen, bottom navigation dock, or sibling tabs.
    val resolvedFilter = if (selectedFilterFlow != null) {
        selectedFilterFlow.collectAsStateWithLifecycle().value
    } else {
        activeFilter
    }
    val precomputedHomeLists = homeFilteredListsFlow?.collectAsStateWithLifecycle()?.value
    val fallbackHomeLists = remember(
        precomputedHomeLists,
        chatsState,
        currentUserId,
        onlineUserIds,
        typingByChatId,
        activeVoiceByChannel
    ) {
        if (precomputedHomeLists != null) {
            null
        } else {
            val allChats = (chatsState as? UiState.Success)?.data.orEmpty()
            UiDisplayModelMapper.buildHomeFilteredLists(
                chats = allChats,
                currentUserId = currentUserId,
                onlineUserIds = onlineUserIds,
                typingByChatId = typingByChatId,
                activeVoiceByChannel = activeVoiceByChannel
            )
        }
    }
    val homeLists = precomputedHomeLists ?: fallbackHomeLists ?: HomeFilteredLists()
    val pagerScope = rememberCoroutineScope()
    val selectedFilterIndex = when (resolvedFilter) {
        ChatHubFilter.ALL -> 0
        ChatHubFilter.UNREAD -> 1
        ChatHubFilter.GROUPS -> 2
        ChatHubFilter.VOICE_LIVE -> 3
        ChatHubFilter.PERSONAL -> 0
    }
    val filterPagerState = rememberPagerState(
        initialPage = selectedFilterIndex,
        pageCount = { 4 }
    )

    // Cold-start protection: Frame 0 composes ONLY Page 0 (All), then flips beyondViewportPageCount -> 3
    // right after Frame 1 + main-thread idle so Unread/Groups/Voice Live are warm with zero launch penalty.
    var pagerOffscreenLimit by remember { mutableIntStateOf(if (selectedFilterIndex == 0) 0 else 3) }
    if (selectedFilterIndex != 0 && pagerOffscreenLimit < 3) {
        pagerOffscreenLimit = 3
    }
    LaunchedEffect(Unit) {
        if (pagerOffscreenLimit < 3) {
            awaitFirstFrameAndIdle()
            pagerOffscreenLimit = 3
        }
    }

    // Sync external filter updates (e.g., tapping bottom Groups/Chats tab) into HorizontalPager
    LaunchedEffect(selectedFilterIndex) {
        if (filterPagerState.currentPage != selectedFilterIndex && !filterPagerState.isScrollInProgress) {
            filterPagerState.animateScrollToPage(
                page = selectedFilterIndex,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
            )
        }
    }

    // Sync horizontal user swipes back into ViewModel filter state cleanly
    LaunchedEffect(filterPagerState) {
        snapshotFlow { filterPagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                val targetFilter = chatHubFilterForPage(settled)
                if (targetFilter != resolvedFilter && !(resolvedFilter == ChatHubFilter.PERSONAL && settled == 0)) {
                    onSelectFilter(targetFilter)
                }
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        // Locked outer Column: fixed top header, fixed filter row, presence-only live rail,
        // and weight(1f) content viewport with zero animateContentSize().
        Column(modifier = Modifier.fillMaxSize()) {
            // Fixed Editorial Top Header ("Messages")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 12.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Messages",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = DisplayFontFamily,
                                fontSize = 28.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.then(
                                if (isAdmin) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        val now = System.currentTimeMillis()
                                        titleTapCount = if (now - lastTitleTapMs <= 1200L) titleTapCount + 1 else 1
                                        lastTitleTapMs = now
                                        if (titleTapCount >= 3) {
                                            titleTapCount = 0
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onOpenAdminPanel()
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                        )

                        // Subtle non-blocking live sync pill while background Firestore catches up
                        AnimatedVisibility(
                            visible = isLiveSyncing,
                            enter = fadeIn(tween(140)),
                            exit = fadeOut(tween(240))
                        ) {
                            val pulseTransition = rememberInfiniteTransition(label = "live_sync_dot_pulse")
                            val dotAlpha by pulseTransition.animateFloat(
                                initialValue = 0.35f,
                                targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(680, easing = EaseInOutSine),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "live_sync_dot_alpha"
                            )
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceElevated,
                                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f)),
                                modifier = Modifier.testTag("messages_live_sync_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .graphicsLayer { alpha = dotAlpha }
                                            .clip(CircleShape)
                                            .background(colors.primary)
                                    )
                                    Text(
                                        text = "Syncing…",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.5.sp
                                        ),
                                        color = colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // 3-icon header cluster: Search | Vibrant 4-Color Ludo Games Hub | New Chat (+)
                    MorganHeaderIconButton(
                        onClick = onOpenNewChat,
                        modifier = Modifier.testTag("header_search_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.chats_new_chat),
                            tint = if (colors.isDark) Color(0xFFF4EBDC) else colors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Restored classic 4-color Ludo board emblem (preserves 1.5s hold admin shortcut for admins)
                    if (isAdmin) {
                        val gamesBg = when {
                            hasOngoingLudoRoom -> colors.primaryContainer
                            colors.isDark -> Color(0xFF221D1A)
                            else -> Color(0xFFECE4D6)
                        }
                        val gamesBorder = when {
                            hasOngoingLudoRoom -> colors.primary.copy(alpha = 0.28f)
                            colors.isDark -> Color(0x16FFFFFF)
                            else -> Color(0x14000000)
                        }
                        var isGamesPressed by remember { mutableStateOf(false) }
                        val gamesScale by animateFloatAsState(
                            targetValue = if (isGamesPressed) 0.90f else 1f,
                            animationSpec = MorganMotion.TactilePressSpring,
                            label = "admin_games_bounce_scale"
                        )
                        Surface(
                            shape = CircleShape,
                            color = gamesBg,
                            border = BorderStroke(1.dp, gamesBorder),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .size(38.dp)
                                .graphicsLayer {
                                    scaleX = gamesScale
                                    scaleY = gamesScale
                                }
                                .clip(CircleShape)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        isGamesPressed = true
                                        try {
                                            var heldForAdmin = false
                                            val releasedEarly = withTimeoutOrNull(1500L) {
                                                waitForUpOrCancellation()
                                            }
                                            if (releasedEarly == null) {
                                                heldForAdmin = true
                                                isGamesPressed = false
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onOpenAdminPanel()
                                                waitForUpOrCancellation()
                                            }
                                            if (!heldForAdmin && releasedEarly != null) {
                                                FeedbackManager.playUiTap()
                                                onOpenLudo()
                                            }
                                        } finally {
                                            isGamesPressed = false
                                        }
                                    }
                                }
                                .testTag("header_ludo_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                LudoTopBarEmblem(
                                    hasActiveRoom = hasOngoingLudoRoom,
                                    size = 22.dp
                                )
                            }
                        }
                    } else {
                        MorganHeaderIconButton(
                            onClick = onOpenLudo,
                            highlighted = hasOngoingLudoRoom,
                            modifier = Modifier.testTag("header_ludo_button")
                        ) {
                            LudoTopBarEmblem(
                                hasActiveRoom = hasOngoingLudoRoom,
                                size = 22.dp
                            )
                        }
                    }

                    MorganHeaderIconButton(
                        onClick = {
                            if (resolvedFilter == ChatHubFilter.GROUPS) {
                                onOpenCreateGroup()
                            } else {
                                onOpenNewChat()
                            }
                        },
                        accentFilled = true,
                        modifier = Modifier.testTag("header_compose_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = if (resolvedFilter == ChatHubFilter.GROUPS) {
                                "Create Group"
                            } else {
                                stringResource(R.string.chats_new_chat)
                            },
                            tint = Color(0xFFFFF8F2),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // GPU-only drawBehind GentleDeckSpring sliding pill bar: All | Unread | Groups | Voice Live
                val unreadChatsCount = homeLists.unreadCount
                val liveVoiceChatsCount = homeLists.voiceLiveCount
                val allFilterLabel = stringResource(R.string.chats_filter_all)
                val groupsFilterLabel = stringResource(R.string.chats_filter_groups)
                val filterItems = remember(allFilterLabel, groupsFilterLabel, unreadChatsCount, liveVoiceChatsCount) {
                    listOf(
                        SlidingFilterPillItem(
                            key = "filter_all",
                            label = allFilterLabel,
                            testTag = "chat_filter_all"
                        ),
                        SlidingFilterPillItem(
                            key = "filter_unread",
                            label = if (unreadChatsCount > 0) "Unread · $unreadChatsCount" else "Unread",
                            testTag = "chat_filter_unread"
                        ),
                        SlidingFilterPillItem(
                            key = "filter_groups",
                            label = groupsFilterLabel,
                            testTag = "chat_filter_groups"
                        ),
                        SlidingFilterPillItem(
                            key = "filter_voice",
                            label = if (liveVoiceChatsCount > 0) "Voice Live · $liveVoiceChatsCount" else "Voice Live",
                            leadingDotColor = if (liveVoiceChatsCount > 0) Color(0xFF4ADE80) else null,
                            testTag = "chat_filter_voice_live"
                        )
                    )
                }
                SlidingFilterPillBar(
                    items = filterItems,
                    selectedIndex = filterPagerState.currentPage,
                    pagerProgressProvider = {
                        filterPagerState.currentPage + filterPagerState.currentPageOffsetFraction
                    },
                    onSelect = { idx ->
                        val next = chatHubFilterForPage(idx)
                        onSelectFilter(next)
                        pagerScope.launch {
                            filterPagerState.animateScrollToPage(
                                page = idx,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Presence-driven Live Voice & Online Now strip — OUTSIDE the filter Crossfade so
            // switching filter pills NEVER collapses/expands the rail or causes vertical layout jumps.
            if (chatsState is UiState.Success && homeLists.activeRailChats.isNotEmpty()) {
                ActiveFriendsRail(
                    chats = homeLists.activeRailChats,
                    currentUserId = currentUserId,
                    onlineUserIds = onlineUserIds,
                    activeVoiceByChannel = activeVoiceByChannel,
                    onSelectChat = onSelectChat
                )
            }

            // Locked Body Viewport (weight 1f, zero animateContentSize)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (chatsState) {
                    UiState.Loading -> {
                        ChatListSkeleton(modifier = Modifier.fillMaxSize())
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(MorganSpacing.lg),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(MorganRadii.card),
                                color = colors.dangerContainer
                            ) {
                                Text(
                                    text = chatsState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(MorganSpacing.md)
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        if (chatsState.data.isEmpty()) {
                            EmptyChatsList(
                                onOpenWorld = onOpenWorld,
                                onStartDemoChat = onStartDemoChat,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            // Keep-Alive 4-Page HorizontalPager (All | Unread | Groups | Voice Live):
                            // Frame 0 starts at offscreen = 0 for fast cold start, then flips to 3 after idle
                            // so all 4 filter lists stay warm in memory with independent LazyListStates.
                            HorizontalPager(
                                state = filterPagerState,
                                beyondViewportPageCount = pagerOffscreenLimit,
                                key = { it },
                                modifier = Modifier.fillMaxSize()
                            ) { pageIndex ->
                                val pageFilter = chatHubFilterForPage(pageIndex)
                                val pageListState = rememberLazyListState()
                                val rowsForPage = remember(homeLists, pageFilter) {
                                    homeLists.rowsFor(pageFilter).distinctBy { it.chatId }
                                }
                                FilterChatListPage(
                                    pageFilter = pageFilter,
                                    rows = rowsForPage,
                                    listState = pageListState,
                                    currentUserId = currentUserId,
                                    selectedChatId = selectedChatId,
                                    typingByChatId = typingByChatId,
                                    onSelectChat = onSelectChat,
                                    onLongPressChat = onLongPressChat,
                                    onOpenCreateGroup = onOpenCreateGroup,
                                    onOpenWorld = onOpenWorld,
                                    onShowAllChats = {
                                        onSelectFilter(ChatHubFilter.ALL)
                                        pagerScope.launch {
                                            filterPagerState.animateScrollToPage(
                                                page = 0,
                                                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
                                            )
                                        }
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

private fun chatHubFilterForPage(pageIndex: Int): ChatHubFilter = when (pageIndex) {
    1 -> ChatHubFilter.UNREAD
    2 -> ChatHubFilter.GROUPS
    3 -> ChatHubFilter.VOICE_LIVE
    else -> ChatHubFilter.ALL
}

@Composable
private fun FilterChatListPage(
    pageFilter: ChatHubFilter,
    rows: List<UiChatRow>,
    listState: LazyListState,
    currentUserId: String,
    selectedChatId: String?,
    typingByChatId: Map<String, List<TypingMemberInfo>>,
    onSelectChat: (String) -> Unit,
    onLongPressChat: (ChatRoom) -> Unit,
    onOpenCreateGroup: () -> Unit,
    onOpenWorld: () -> Unit,
    onShowAllChats: () -> Unit
) {
    val colors = MorganTheme.colors
    val haptics = LocalHapticFeedback.current

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (pageFilter == ChatHubFilter.GROUPS) {
            item(key = "groups_new_group_cta", contentType = "new_group_cta") {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onOpenCreateGroup()
                    },
                    shape = ChatTileShape,
                    color = colors.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .testTag("groups_tab_new_group_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = MorganSquircleShape,
                            color = colors.primary,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.GroupAdd,
                                    contentDescription = null,
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "New Group",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Pick members, icon, and permissions",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        if (rows.isEmpty()) {
            item(key = "empty_filter_state_${pageFilter.name}", contentType = "empty_filter") {
                val (icon, title, subtitle, actionLabel, action) = when (pageFilter) {
                    ChatHubFilter.GROUPS -> FilterEmptySpec(
                        Icons.Rounded.Groups,
                        "No group chats yet",
                        "Create a group with friends or browse World to invite members.",
                        "Create Group",
                        onOpenCreateGroup
                    )
                    ChatHubFilter.UNREAD -> FilterEmptySpec(
                        Icons.Rounded.MarkChatUnread,
                        "All caught up",
                        "You have zero unread messages right now.",
                        "Show All Chats",
                        onShowAllChats
                    )
                    ChatHubFilter.VOICE_LIVE -> FilterEmptySpec(
                        Icons.Rounded.GraphicEq,
                        "No live voice rooms",
                        "Open any conversation and tap the headset icon to start live voice.",
                        "Show All Chats",
                        onShowAllChats
                    )
                    else -> FilterEmptySpec(
                        Icons.Rounded.Public,
                        "No conversations yet",
                        "Explore everyone on Morgan in the World tab and start chatting in one tap.",
                        stringResource(R.string.world_explore_cta),
                        onOpenWorld
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillParentMaxHeight(if (pageFilter == ChatHubFilter.GROUPS) 0.62f else 0.78f),
                    contentAlignment = Alignment.Center
                ) {
                    MorganEmptyState(
                        icon = icon,
                        title = title,
                        subtitle = subtitle,
                        primaryActionLabel = actionLabel,
                        onPrimaryAction = action,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            items(
                count = rows.size,
                key = { index -> "thread_${pageFilter.name}_${rows[index].chatId}" },
                contentType = { index -> rows[index].contentType }
            ) { index ->
                val row = rows[index]
                val chat = row.chat
                MorganChatThreadRow(
                    chat = chat,
                    precomputed = row,
                    currentUserId = currentUserId,
                    isSelected = row.chatId == selectedChatId,
                    isOnline = row.isOnline,
                    liveVoiceCount = row.liveVoiceCount,
                    typingMembers = typingByChatId[row.chatId].orEmpty(),
                    onClick = { onSelectChat(row.chatId) },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressChat(chat)
                    }
                )
            }
        }
    }
}

private data class FilterEmptySpec(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val action: () -> Unit
)

@Composable
private fun ActiveFriendsRail(
    chats: List<ChatRoom>,
    currentUserId: String,
    onlineUserIds: Set<String>,
    activeVoiceByChannel: Map<String, List<VoiceParticipant>>,
    onSelectChat: (String) -> Unit
) {
    val colors = MorganTheme.colors
    val pulseTransition = rememberInfiniteTransition(label = "rail_live_ring_pulse")
    val liveRingAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rail_live_ring_alpha"
    )
    val liveRingBrush = remember {
        Brush.linearGradient(listOf(Color(0xFFE4582E), Color(0xFF4ADE80)))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 10.dp)
            .testTag("active_live_friends_rail")
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(
                items = chats,
                key = { "rail_${it.id}" },
                contentType = { "active_friend_rail" }
            ) { chat ->
                val fullName = chat.displayTitle(currentUserId)
                val firstName = fullName.substringBefore(" ").ifBlank { fullName }
                val photoUrl = chat.displayPhotoUrl(currentUserId)
                val otherUid = if (!chat.isGroup) chat.participantIds.firstOrNull { it != currentUserId } else null
                val isOnline = otherUid != null && otherUid in onlineUserIds
                val isVoiceLive = !chat.isDemoChat &&
                    activeVoiceByChannel[VoiceCallManager.chatChannelId(chat.id)].orEmpty().isNotEmpty()

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .widthIn(min = 58.dp, max = 62.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .morganBounceClick(
                            pressedScale = 0.94f,
                            playSound = true,
                            onClick = { onSelectChat(chat.id) }
                        )
                        .padding(vertical = 2.dp)
                ) {
                    Box(
                        modifier = Modifier.size(58.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isVoiceLive) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .graphicsLayer { alpha = liveRingAlpha }
                                    .border(2.dp, liveRingBrush, MorganSquircleShape)
                            )
                        }

                        MorganSquircleAvatar(
                            name = fullName,
                            photoUrl = photoUrl,
                            size = 52.dp,
                            seed = chat.id,
                            isGroup = chat.isGroup,
                            isOnline = isOnline && !isVoiceLive
                        )

                        if (isVoiceLive) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFE4582E),
                                border = BorderStroke(1.5.dp, colors.canvas),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 2.dp, y = 2.dp)
                                    .height(17.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = "Live voice",
                                        tint = Color(0xFFFFF8F2),
                                        modifier = Modifier.size(9.5.dp)
                                    )
                                    Text(
                                        text = "LIVE",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 8.sp,
                                            lineHeight = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.2.sp
                                        ),
                                        color = Color(0xFFFFF8F2),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = firstName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.textPrimary.copy(alpha = if (isVoiceLive) 1f else 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 60.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GameInvitePreviewBadge(
    kind: ChatPreviewBadgeKind,
    isDark: Boolean
) {
    val (bg, fg, label) = when (kind) {
        ChatPreviewBadgeKind.LUDO -> Triple(
            Color(0x29E4582E),
            if (isDark) Color(0xFFF59E7A) else Color(0xFFC5411A),
            "🎲 Ludo Invite"
        )
        ChatPreviewBadgeKind.SNAKES -> Triple(
            Color(0x244ADE80),
            if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D),
            "🐍 Snakes Invite"
        )
        ChatPreviewBadgeKind.CHESS -> Triple(
            Color(0x26E6B866),
            if (isDark) Color(0xFFF3D18E) else Color(0xFF9A6B16),
            "♟ Chess Invite"
        )
        ChatPreviewBadgeKind.DOTS -> Triple(
            Color(0x2660A5FA),
            if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
            "⬜ Dots Invite"
        )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

private val ChatTileShape = RoundedCornerShape(18.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MorganChatThreadRow(
    chat: ChatRoom,
    precomputed: UiChatRow? = null,
    currentUserId: String,
    isSelected: Boolean,
    isOnline: Boolean,
    liveVoiceCount: Int = 0,
    typingMembers: List<TypingMemberInfo>,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val title = precomputed?.title ?: chat.displayTitle(currentUserId)
    val photoUrl = precomputed?.photoUrl ?: chat.displayPhotoUrl(currentUserId)
    val timestampText = precomputed?.formattedTimestamp
        ?: ChatSchemaConstants.formatRelativeTimestamp(chat.lastMessageAt ?: chat.createdAt)
    val typingPreview = precomputed?.typingPreview ?: remember(typingMembers, chat.isGroup, chat.participantInfo) {
        formatHomeTypingPreview(typingMembers, chat)
    }
    val fallbackPreview = remember(chat.id, chat.lastMessageText, chat.lastMessageSenderId, chat.isGroup, currentUserId, precomputed) {
        if (precomputed == null) UiDisplayModelMapper.resolveChatPreview(chat, currentUserId) else null
    }
    val preview = precomputed?.previewText ?: fallbackPreview?.text.orEmpty()
    val previewBadgeKind = precomputed?.previewBadgeKind ?: fallbackPreview?.badgeKind
    val previewSenderPrefix = precomputed?.previewSenderPrefix ?: fallbackPreview?.senderPrefix
    val isPreviewEmpty = precomputed?.isPreviewEmpty ?: (fallbackPreview?.isEmptyPlaceholder == true)

    val isLastMessageOutgoing = precomputed?.isLastMessageOutgoing
        ?: (chat.lastMessageSenderId == currentUserId && chat.lastMessageText.isNotBlank())
    val lastReceiptStatus = precomputed?.lastReceiptStatus ?: if (isLastMessageOutgoing) {
        chat.receiptStatusFor(
            currentUserId = currentUserId,
            messageTimestampMs = chat.lastMessageTimestampMs,
            useRoomLastStatusFallback = true
        )
    } else {
        MessageDeliveryStatus.SENT
    }
    val unread = precomputed?.unreadCount ?: chat.unreadCountFor(currentUserId)
    val hasUnread = unread > 0
    val isVoiceLive = liveVoiceCount > 0
    val hasPinned = !chat.pinnedMessageId.isNullOrBlank()

    // Theme-matched Floating Tonal Tile tokens (zero blurred shadow() or Card elevation inside LazyColumn)
    val tileBg = when {
        isSelected && colors.isDark -> Color(0xFF28221E)
        isSelected && !colors.isDark -> Color(0xFFEBE2D4)
        hasUnread && colors.isDark -> Color(0xFF241916)
        hasUnread && !colors.isDark -> Color(0xFFFBF0E8)
        colors.isDark -> Color(0xFF1C1816)
        else -> Color(0xFFF4EDE2)
    }
    val tileBorder = when {
        isVoiceLive -> Color(0xFF4ADE80).copy(alpha = 0.35f)
        hasUnread && colors.isDark -> Color(0xFFE4582E).copy(alpha = 0.34f)
        hasUnread && !colors.isDark -> Color(0xFFE4582E).copy(alpha = 0.30f)
        isSelected -> colors.primary.copy(alpha = 0.28f)
        colors.isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.07f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ChatTileShape)
            .background(tileBg)
            .border(1.dp, tileBorder, ChatTileShape)
            .morganBounceCombinedClick(
                pressedScale = 0.985f,
                onClick = {
                    FeedbackManager.playUiTap()
                    onClick()
                },
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("chat_item_${chat.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: 50.dp MorganSquircleAvatar (hairline rim + warm default group gradient)
        MorganSquircleAvatar(
            name = title,
            photoUrl = photoUrl,
            seed = chat.id,
            size = 50.dp,
            isGroup = chat.isGroup,
            isOnline = isOnline,
            isVoiceActive = isVoiceLive
        )

        // Middle: Display Name + Pin/Muted/Demo metadata & Preview / Game Invite badge
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 8.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontSize = 15.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.1).sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (hasPinned) {
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = "Pinned",
                        tint = colors.textSecondary.copy(alpha = 0.72f),
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (chat.isDemoChat) {
                    Surface(
                        shape = CircleShape,
                        color = colors.primaryContainer,
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp
                    ) {
                        Text(
                            text = stringResource(R.string.chats_demo_badge),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (chat.isMutedBy(currentUserId)) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsOff,
                        contentDescription = "Muted",
                        tint = colors.textSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (typingPreview != null) {
                    Text(
                        text = typingPreview,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            fontStyle = FontStyle.Italic
                        ),
                        color = colors.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_typing_${chat.id}")
                    )
                } else {
                    if (isLastMessageOutgoing) {
                        val (tickIcon, tickTint, tickDesc) = when (lastReceiptStatus) {
                            MessageDeliveryStatus.SEEN -> Triple(
                                Icons.Rounded.DoneAll,
                                colors.accentGold,
                                "Seen"
                            )
                            MessageDeliveryStatus.DELIVERED -> Triple(
                                Icons.Rounded.DoneAll,
                                colors.textSecondary.copy(alpha = 0.68f),
                                "Delivered"
                            )
                            else -> Triple(
                                Icons.Rounded.Done,
                                colors.textSecondary.copy(alpha = 0.68f),
                                "Sent"
                            )
                        }
                        Icon(
                            imageVector = tickIcon,
                            contentDescription = tickDesc,
                            tint = tickTint,
                            modifier = Modifier.size(14.5.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    if (previewBadgeKind != null) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (!previewSenderPrefix.isNullOrBlank()) {
                                Text(
                                    text = previewSenderPrefix,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    ),
                                    color = if (hasUnread) colors.textPrimary else colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                            GameInvitePreviewBadge(
                                kind = previewBadgeKind,
                                isDark = colors.isDark
                            )
                        }
                    } else {
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontStyle = if (isPreviewEmpty) FontStyle.Italic else FontStyle.Normal
                            ),
                            color = if (hasUnread) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Right: Compact LIVE micro-pill + Timestamp (top) & Terracotta unread pill (bottom)
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isVoiceLive) {
                    val pulse = rememberInfiniteTransition(label = "chat_row_voice_pulse")
                    val badgeAlpha by pulse.animateFloat(
                        initialValue = 0.68f,
                        targetValue = 1.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 820, easing = EaseInOutSine),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "voice_badge_alpha"
                    )
                    Row(
                        modifier = Modifier
                            .graphicsLayer { alpha = badgeAlpha }
                            .clip(CircleShape)
                            .background(Color(0xFF4ADE80).copy(alpha = if (colors.isDark) 0.16f else 0.20f))
                            .border(
                                width = 0.8.dp,
                                color = Color(0xFF4ADE80).copy(alpha = 0.42f),
                                shape = CircleShape
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("chat_live_voice_badge_${chat.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Live voice active",
                            tint = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D),
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = if (liveVoiceCount > 1) "LIVE $liveVoiceCount" else "LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            ).withTabularDigits(),
                            color = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D),
                            maxLines = 1
                        )
                    }
                }
                if (timestampText.isNotBlank()) {
                    Text(
                        text = timestampText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal
                        ).withTabularDigits(),
                        color = if (hasUnread) Color(0xFFE4582E) else colors.textSecondary,
                        maxLines = 1
                    )
                }
            }

            if (hasUnread) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 20.dp)
                        .height(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE4582E))
                        .padding(horizontal = 6.dp)
                ) {
                    Text(
                        text = if (unread > 99) "99+" else unread.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold
                        ).withTabularDigits(),
                        color = Color(0xFFFFF8F2),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun formatHomeTypingPreview(
    members: List<TypingMemberInfo>,
    chat: ChatRoom
): String? {
    if (members.isEmpty()) return null
    if (!chat.isGroup) return "typing..."
    val names = members.map { m ->
        m.name.ifBlank {
            chat.participantInfo[m.uid]?.displayName.orEmpty()
        }.substringBefore(" ").ifBlank { "Someone" }
    }
    return when (names.size) {
        1 -> "${names[0]} is typing..."
        2 -> "${names[0]} and ${names[1]} are typing..."
        else -> "${names[0]} and ${names.size - 1} others are typing..."
    }
}

@Composable
private fun EmptyChatsList(
    onOpenWorld: () -> Unit,
    onStartDemoChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    MorganEmptyState(
        icon = Icons.Rounded.Public,
        title = stringResource(R.string.chats_empty_title),
        subtitle = stringResource(R.string.chats_empty_subtitle),
        primaryActionLabel = stringResource(R.string.world_explore_cta),
        onPrimaryAction = onOpenWorld,
        secondaryActionLabel = stringResource(R.string.chats_demo_button),
        onSecondaryAction = onStartDemoChat,
        primaryActionTag = "empty_explore_world_button",
        secondaryActionTag = "start_demo_chat_button",
        modifier = modifier
    )
}
