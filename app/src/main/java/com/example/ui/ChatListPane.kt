package com.example.ui

import com.example.ui.theme.morganArrival
import com.example.ui.components.MorganLogoBadge
import com.example.ui.components.TabHeaderArtwork
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.morganEngraving
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.MarkEmailUnread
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
import com.example.ui.theme.morganDisplayFont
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
import kotlinx.coroutines.withTimeoutOrNull

enum class ChatHubFilter {
    ALL,
    UNREAD,
    PERSONAL,
    GROUPS,
    VOICE_LIVE,
    LOCKED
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
    typingByChatIdFlow: StateFlow<Map<String, List<TypingMemberInfo>>>? = null,
    stableUnreadCountFlow: StateFlow<Int>? = null,
    isInteractionEnabled: Boolean = true,
    activeVoiceByChannel: Map<String, List<VoiceParticipant>> = emptyMap(),
    incomingRequestsCount: Int = 0,
    onOpenRequestsSheet: () -> Unit = {},
    uiChatRows: List<UiChatRow>? = null,
    selectedTabIndex: Int = 0,
    showGlyphStrip: Boolean = false,
    glyphAutoCycle: Boolean = true,
    glyphItems: List<com.example.ui.components.GlyphNotificationItem> = emptyList(),
    onTapGlyphItem: (com.example.ui.components.GlyphNotificationItem) -> Unit = {},
    onLongPressGlyphItem: (com.example.ui.components.GlyphNotificationItem) -> Unit = {},
    onDismissGlyphItem: (com.example.ui.components.GlyphNotificationItem) -> Unit = {},
    glyphUserDisplayName: String? = null,
    glyphGreetingOnOpen: Boolean = true,
    glyphAutoSwitchMode: Boolean = true,
    glyphGreetingSessionKey: Int = 0,
    glyphMediaSnapshot: com.example.ui.components.GlyphMediaSnapshot = com.example.ui.components.GlyphMediaSnapshot(),
    glyphGameSnapshot: com.example.ui.components.GlyphGameSnapshot = com.example.ui.components.GlyphGameSnapshot(),
    glyphVoiceRecSnapshot: com.example.ui.components.GlyphVoiceRecSnapshot = com.example.ui.components.GlyphVoiceRecSnapshot(),
    glyphUploadSnapshot: com.example.ui.components.GlyphUploadSnapshot = com.example.ui.components.GlyphUploadSnapshot(),
    onGlyphMediaPlayPause: () -> Unit = {},
    onGlyphMediaSkipNext: () -> Unit = {},
    onGlyphResumeGame: (com.example.ui.components.GlyphGameSnapshot) -> Unit = {},
    onGlyphToggleVoiceMute: () -> Unit = {},
    onGlyphToggleRecordingPause: () -> Unit = {},
    onGlyphStopRecording: () -> Unit = {},
    onGlyphOpenUpdate: () -> Unit = {},
    onGlyphOpenQuickHub: ((com.example.ui.components.GlyphMode, com.example.ui.components.GlyphNotificationItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isAdmin = SuperAdminIdentity.isSuperAdminUser(currentUser)
    val haptics = LocalHapticFeedback.current
    var replaySky by remember { mutableIntStateOf(0) }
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
    val showLockedFilter = homeLists.lockedCount >= 1
    val filterPageCount = if (showLockedFilter) 6 else 5
    val selectedFilterIndex = when (resolvedFilter) {
        ChatHubFilter.ALL -> 0
        ChatHubFilter.UNREAD -> 1
        ChatHubFilter.PERSONAL -> 2
        ChatHubFilter.GROUPS -> 3
        ChatHubFilter.VOICE_LIVE -> 4
        ChatHubFilter.LOCKED -> if (showLockedFilter) 5 else 0
    }
    val filterPagerState = rememberPagerState(
        initialPage = selectedFilterIndex,
        pageCount = { filterPageCount }
    )

    val pagerOffscreenLimit = 0
    val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
    val latestFilter by androidx.compose.runtime.rememberUpdatedState(resolvedFilter)
    val latestShowLocked by androidx.compose.runtime.rememberUpdatedState(showLockedFilter)
    LaunchedEffect(showLockedFilter, resolvedFilter) {
        if (!showLockedFilter && resolvedFilter == ChatHubFilter.LOCKED) {
            onSelectFilter(ChatHubFilter.ALL)
        }
    }
    LaunchedEffect(selectedFilterIndex, reducedMotion) {
        if (filterPagerState.currentPage != selectedFilterIndex) {
            if (reducedMotion) filterPagerState.scrollToPage(selectedFilterIndex)
            else filterPagerState.animateScrollToPage(
                page = selectedFilterIndex,
                animationSpec = androidx.compose.animation.core.tween(210)
            )
        }
    }

    // Sync horizontal user swipes back into ViewModel filter state cleanly
    LaunchedEffect(filterPagerState) {
        snapshotFlow { filterPagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                val targetFilter = chatHubFilterForPage(settled, latestShowLocked)
                if (targetFilter != latestFilter) {
                    onSelectFilter(targetFilter)
                }
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        TabHeaderArtwork(
            tabOffset = 0,
            bottomFadeColor = colors.canvas,
            selectedTabIndex = selectedTabIndex,
            height = 158.dp,
            extraFadeTail = 0.dp,
            isDarkSurface = colors.isDark,
            enableGyroParallax = true,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        // Locked outer Column: fixed top header, fixed filter row, presence-only live rail,
        // and weight(1f) content viewport with zero animateContentSize().
        Column(modifier = Modifier.fillMaxSize()) {
            // Home masthead (pushed cleanly below status bar & dynamic pill cutouts)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .safeCutoutTopPadding(extraTop = 14.dp)
                    .morganArrival()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MorganLogoBadge(size = 22.dp)
                            Text(
                                text = "MORGAN",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = if (colors.isNothing) com.example.ui.theme.DotoDisplayFontFamily else morganDisplayFont(),
                                    fontSize = if (colors.isNothing) 10.sp else 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = if (colors.isNothing) 2.0.sp else 1.5.sp
                                ),
                                color = if (colors.isNothing) colors.textPrimary else colors.primary
                            )
                            if (colors.isNothing) {
                                com.example.ui.theme.NothingWordmarkDot(sizeDp = 5.dp)
                            }
                        }
                        Text(
                            text = stringResource(R.string.nav_tab_chats),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = when {
                                    colors.isNothing -> com.example.ui.theme.DotoDisplayFontFamily
                                    colors.isCinematicTheme -> com.example.ui.theme.morganDisplayFont()
                                    else -> com.example.ui.theme.MorganEditorial
                                },
                                fontSize = if (colors.isCinematicTheme || colors.isNothing) 34.sp else 42.sp,
                                lineHeight = if (colors.isCinematicTheme || colors.isNothing) 38.sp else 46.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = if (colors.isNothing) 0.8.sp else (-0.8).sp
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
                                            FeedbackManager.dispatchUi(
                                                com.example.data.feedback.FeedbackEventKind.UI_LONG_PRESS,
                                                id = "admin_title_3tap"
                                            )
                                            onOpenAdminPanel()
                                        }
                                    }
                                } else if (!reducedMotion) {
                                    Modifier.clickable(onClickLabel = "Replay sky animation") {
                                        FeedbackManager.playUiTap()
                                        replaySky++
                                    }
                                } else Modifier
                            )
                        )
                    }

                    GamesTicket(
                        active = hasOngoingLudoRoom,
                        onOpen = onOpenLudo,
                        onAdmin = if (isAdmin) onOpenAdminPanel else null
                    )
                }

                if (showGlyphStrip) {
                    Spacer(modifier = Modifier.height(10.dp))
                    com.example.ui.components.GlyphMatrixPreviewStrip(
                        items = glyphItems,
                        autoCycleEnabled = glyphAutoCycle,
                        isInteractionEnabled = isInteractionEnabled,
                        onTapItem = onTapGlyphItem,
                        onLongPressItem = onLongPressGlyphItem,
                        onDismissItem = onDismissGlyphItem,
                        userDisplayName = glyphUserDisplayName ?: currentUser?.displayName ?: currentUser?.username,
                        greetingOnOpen = glyphGreetingOnOpen,
                        autoSwitchMode = glyphAutoSwitchMode,
                        greetingSessionKey = glyphGreetingSessionKey,
                        mediaSnapshot = glyphMediaSnapshot,
                        gameSnapshot = glyphGameSnapshot,
                        voiceRecSnapshot = glyphVoiceRecSnapshot,
                        uploadSnapshot = glyphUploadSnapshot,
                        isDarkTheme = colors.isDark,
                        onMediaPlayPause = onGlyphMediaPlayPause,
                        onMediaSkipNext = onGlyphMediaSkipNext,
                        onOpenGames = onOpenLudo,
                        onResumeGame = onGlyphResumeGame,
                        onToggleVoiceMute = onGlyphToggleVoiceMute,
                        onToggleRecordingPause = onGlyphToggleRecordingPause,
                        onStopRecording = onGlyphStopRecording,
                        onOpenUpdate = onGlyphOpenUpdate,
                        onNewChat = onOpenNewChat,
                        onJoinCode = onOpenLudo,
                        onToggleTheme = onCycleTheme,
                        onOpenQuickHub = onGlyphOpenQuickHub
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                } else {
                    Spacer(modifier = Modifier.height(if (colors.isCinematicTheme) 12.dp else 24.dp))
                }

                // GPU-only drawBehind GentleDeckSpring sliding pill bar with fixed labels & reserved badge slots
                val unreadChatsCount = if (stableUnreadCountFlow != null) {
                    stableUnreadCountFlow.collectAsStateWithLifecycle().value
                } else {
                    homeLists.unreadCount
                }
                val personalChatsCount = homeLists.personal.size
                val groupsChatsCount = homeLists.groups.size
                val liveVoiceChatsCount = homeLists.voiceLiveCount
                val lockedChatsCount = homeLists.lockedCount
                val allFilterLabel = stringResource(R.string.chats_filter_all)
                val filterItems = remember(
                    allFilterLabel,
                    unreadChatsCount,
                    personalChatsCount,
                    groupsChatsCount,
                    liveVoiceChatsCount,
                    lockedChatsCount,
                    colors.secondary
                ) {
                    buildList {
                        add(
                            SlidingFilterPillItem(
                                key = "filter_all",
                                label = allFilterLabel,
                                testTag = "chat_filter_all"
                            )
                        )
                        add(
                            SlidingFilterPillItem(
                                key = "filter_unread",
                                label = "Unread",
                                badgeCount = unreadChatsCount,
                                reserveBadgeSlot = true,
                                testTag = "chat_filter_unread"
                            )
                        )
                        add(
                            SlidingFilterPillItem(
                                key = "filter_personal",
                                label = "Personal",
                                badgeCount = personalChatsCount,
                                reserveBadgeSlot = false,
                                testTag = "chat_filter_personal"
                            )
                        )
                        add(
                            SlidingFilterPillItem(
                                key = "filter_groups",
                                label = "Groups",
                                badgeCount = groupsChatsCount,
                                reserveBadgeSlot = false,
                                testTag = "chat_filter_groups"
                            )
                        )
                        add(
                            SlidingFilterPillItem(
                                key = "filter_voice",
                                label = "Voice Live",
                                leadingDotColor = if (liveVoiceChatsCount > 0) colors.secondary else null,
                                reserveLeadingDot = true,
                                badgeCount = liveVoiceChatsCount,
                                reserveBadgeSlot = true,
                                testTag = "chat_filter_voice_live"
                            )
                        )
                        if (lockedChatsCount >= 1) {
                            add(
                                SlidingFilterPillItem(
                                    key = "filter_locked",
                                    label = "Locked",
                                    badgeCount = lockedChatsCount,
                                    reserveBadgeSlot = true,
                                    testTag = "chat_filter_locked"
                                )
                            )
                        }
                    }
                }
                SlidingFilterPillBar(
                    items = filterItems,
                    selectedIndex = filterPagerState.currentPage.coerceIn(0, (filterItems.size - 1).coerceAtLeast(0)),
                    pagerProgressProvider = {
                        filterPagerState.currentPage + filterPagerState.currentPageOffsetFraction
                    },
                    onSelect = { idx ->
                        val next = chatHubFilterForPage(idx, lockedChatsCount >= 1)
                        onSelectFilter(next)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (incomingRequestsCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onOpenRequestsSheet()
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = colors.primaryContainer,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.30f)),
                            modifier = Modifier.testTag("messages_requests_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MarkEmailUnread,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Requests ($incomingRequestsCount)",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ).withTabularDigits(),
                                    color = colors.primary
                                )
                            }
                        }
                    }
                }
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
                            // Rows already have unique chat IDs from UiDisplayModelMapper.
                            HorizontalPager(
                                state = filterPagerState,
                                beyondViewportPageCount = pagerOffscreenLimit,
                                key = { it },
                                modifier = Modifier.fillMaxSize()
                            ) { pageIndex ->
                                val pageFilter = chatHubFilterForPage(pageIndex, showLockedFilter)
                                val pageListState = rememberLazyListState()
                                val rowsForPage = homeLists.rowsFor(pageFilter)
                                FilterChatListPage(
                                    pageFilter = pageFilter,
                                    rows = rowsForPage,
                                    listState = pageListState,
                                    currentUserId = currentUserId,
                                    selectedChatId = selectedChatId,
                                    typingByChatId = typingByChatId,
                                    typingByChatIdFlow = typingByChatIdFlow,
                                    isInteractionEnabled = isInteractionEnabled,
                                    onSelectChat = onSelectChat,
                                    onLongPressChat = onLongPressChat,
                                    onOpenCreateGroup = onOpenCreateGroup,
                                    onOpenWorld = onOpenWorld,
                                    onShowAllChats = {
                                        onSelectFilter(ChatHubFilter.ALL)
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

private fun chatHubFilterForPage(pageIndex: Int, showLocked: Boolean = false): ChatHubFilter = when (pageIndex) {
    1 -> ChatHubFilter.UNREAD
    2 -> ChatHubFilter.PERSONAL
    3 -> ChatHubFilter.GROUPS
    4 -> ChatHubFilter.VOICE_LIVE
    5 -> if (showLocked) ChatHubFilter.LOCKED else ChatHubFilter.ALL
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
    typingByChatIdFlow: StateFlow<Map<String, List<TypingMemberInfo>>>? = null,
    isInteractionEnabled: Boolean = true,
    onSelectChat: (String) -> Unit,
    onLongPressChat: (ChatRoom) -> Unit,
    onOpenCreateGroup: () -> Unit,
    onOpenWorld: () -> Unit,
    onShowAllChats: () -> Unit
) {
    val resolvedTypingByChatId = if (typingByChatIdFlow != null) {
        typingByChatIdFlow.collectAsStateWithLifecycle().value
    } else {
        typingByChatId
    }
    val colors = MorganTheme.colors
    val haptics = LocalHapticFeedback.current

    val reduced = com.example.ui.theme.LocalReducedMotion.current
    val arrival = remember { androidx.compose.animation.core.Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (reduced || listState.firstVisibleItemIndex > 0) arrival.snapTo(1f)
        else arrival.animateTo(1f, tween(325, easing = androidx.compose.animation.core.LinearEasing))
    }

    val topRow = rows.firstOrNull()
    val topChatId = topRow?.chatId
    val topChatTimestamp = topRow?.sortTimestampMs ?: 0L
    var previousTopChatId by remember(pageFilter) { mutableStateOf(topChatId) }
    var previousTopTimestamp by remember(pageFilter) { mutableLongStateOf(topChatTimestamp) }
    var previousSelectedChatId by remember(pageFilter) { mutableStateOf(selectedChatId) }
    var hasPendingTopBumpWhileInChat by remember(pageFilter) { mutableStateOf(false) }
    val isFeedFingerDownRef = remember(pageFilter) { booleanArrayOf(false) }
    val lastFeedTouchMsRef = remember(pageFilter) { longArrayOf(0L) }
    val isUserInteractingWithFeed: () -> Boolean = remember(pageFilter, listState) {
        {
            isFeedFingerDownRef[0] ||
                listState.isScrollInProgress ||
                (android.os.SystemClock.elapsedRealtime() - lastFeedTouchMsRef[0]) < 900L
        }
    }

    LaunchedEffect(topChatId, topChatTimestamp) {
        val hadPreviousTop = previousTopChatId != null
        val topChanged = topChatId != null && (
            topChatId != previousTopChatId ||
                (topChatTimestamp > previousTopTimestamp && previousTopTimestamp > 0L)
            )
        previousTopChatId = topChatId
        previousTopTimestamp = topChatTimestamp
        if (topChanged && hadPreviousTop) {
            if (selectedChatId != null) {
                hasPendingTopBumpWhileInChat = true
            } else if (!isUserInteractingWithFeed() &&
                listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset == 0
            ) {
                if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
            }
        }
    }

    LaunchedEffect(selectedChatId) {
        val returnedChatId = previousSelectedChatId
        val justReturnedFromChat = returnedChatId != null && selectedChatId == null
        previousSelectedChatId = selectedChatId
        if (justReturnedFromChat) {
            val shouldScrollTop = hasPendingTopBumpWhileInChat ||
                (returnedChatId != null && rows.firstOrNull()?.chatId == returnedChatId)
            hasPendingTopBumpWhileInChat = false
            if (shouldScrollTop &&
                !isUserInteractingWithFeed() &&
                (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
            ) {
                if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
            }
        }
    }

    com.example.ui.components.ProvideGentleVerticalScrollSlop {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pageFilter) {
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
            start = 14.dp,
            end = 14.dp,
            top = 6.dp,
            bottom = 120.dp + com.example.ui.components.LocalBottomMiniPlayerPadding.current
        ),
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
                                    fontFamily = morganDisplayFont(),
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
                    ChatHubFilter.PERSONAL -> FilterEmptySpec(
                        Icons.Rounded.Public,
                        "No direct chats yet",
                        "Start a one-on-one chat with someone in the World tab.",
                        stringResource(R.string.world_explore_cta),
                        onOpenWorld
                    )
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
                    ChatHubFilter.LOCKED -> FilterEmptySpec(
                        Icons.Rounded.Lock,
                        "No locked chats",
                        "Long-press any conversation to protect it with a 4-digit PIN.",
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
                key = { index -> rows[index].chatId },
                contentType = { index -> rows[index].contentType }
            ) { index ->
                val row = rows[index]
                val chat = row.chat
                MorganChatThreadRow(
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null,
                            placementSpec = if (reduced) null else tween(220)
                        )
                        .then(
                            if (index >= 6 || reduced) Modifier else Modifier.graphicsLayer {
                                val fraction = ((arrival.value - index * .065f) / .675f).coerceIn(0f, 1f)
                                val rest = 1f - androidx.compose.animation.core.LinearOutSlowInEasing.transform(fraction)
                                translationY = 12.dp.toPx() * rest
                                alpha = 1f - .34f * rest
                            }
                        ),
                    chat = chat,
                    precomputed = row,
                    currentUserId = currentUserId,
                    isSelected = row.chatId == selectedChatId,
                    isOnline = row.isOnline,
                    liveVoiceCount = row.liveVoiceCount,
                    enabled = isInteractionEnabled,
                    typingMembers = resolvedTypingByChatId[row.chatId].orEmpty(),
                    onClick = { onSelectChat(row.chatId) },
                    onLongClick = { onLongPressChat(chat) }
                )
            }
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
    val liveRingBrush = remember(colors) {
        Brush.linearGradient(listOf(colors.primary, colors.secondary))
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
                            pressedScale = 0.968f,
                            haptic = false,
                            playSound = false,
                            feedbackEvent = com.example.data.feedback.FeedbackEventKind.UI_ROW_OPEN,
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
                                color = colors.primary,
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
                                        tint = colors.onPrimary,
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
                                        color = colors.onPrimary,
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
internal fun GameInvitePreviewBadge(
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
        ChatPreviewBadgeKind.TICTACTOE -> Triple(
            Color(0x1FD71921),
            if (isDark) Color(0xFFFF8A8F) else Color(0xFFB31217),
            "✕○ TTT Invite"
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

private val ChatTileShape = RoundedCornerShape(22.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MorganChatThreadRow(
    chat: ChatRoom,
    precomputed: UiChatRow? = null,
    currentUserId: String,
    isSelected: Boolean,
    isOnline: Boolean,
    liveVoiceCount: Int = 0,
    enabled: Boolean = true,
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
    val typingPreview = remember(typingMembers, chat.isGroup, chat.participantInfo) {
        formatHomeTypingPreview(typingMembers, chat)
    } ?: precomputed?.typingPreview
    val fallbackPreview = remember(chat.id, chat.lastMessageText, chat.lastMessageSenderId, chat.isGroup, currentUserId, precomputed) {
        if (precomputed == null) UiDisplayModelMapper.resolveChatPreview(chat, currentUserId) else null
    }
    val preview = precomputed?.previewText ?: fallbackPreview?.text.orEmpty()
    val previewBadgeKind = precomputed?.previewBadgeKind ?: fallbackPreview?.badgeKind
    val previewSenderPrefix = precomputed?.previewSenderPrefix ?: fallbackPreview?.senderPrefix
    val isPreviewEmpty = precomputed?.isPreviewEmpty ?: (fallbackPreview?.isEmptyPlaceholder == true)

    val isDeletedSummary = remember(chat.lastMessageText) {
        val trimmed = chat.lastMessageText.trim()
        trimmed.equals("🚫 Message deleted", ignoreCase = true) ||
            trimmed.equals("This message was deleted", ignoreCase = true) ||
            trimmed.equals("You deleted this message", ignoreCase = true)
    }
    val hasLastMessageContent = chat.lastMessageText.isNotBlank() ||
        chat.lastMessageTimestampMs > 0L ||
        chat.lastMessageAt != null
    val isLastMessageOutgoing = precomputed?.isLastMessageOutgoing
        ?: (chat.lastMessageSenderId == currentUserId && hasLastMessageContent && !isDeletedSummary)
    val lastReceiptStatus = precomputed?.lastReceiptStatus ?: if (isLastMessageOutgoing) {
        chat.receiptStatusFor(
            currentUserId = currentUserId,
            messageTimestampMs = maxOf(chat.lastMessageTimestampMs, chat.lastMessageAt?.toDate()?.time ?: 0L),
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
        isSelected -> androidx.compose.ui.graphics.lerp(colors.surface, colors.primary, .14f)
        hasUnread -> androidx.compose.ui.graphics.lerp(colors.surface, colors.primary, .075f)
        else -> Color.Transparent
    }
    val tileBorder = when {
        isVoiceLive -> colors.success.copy(alpha = .46f)
        hasUnread -> colors.primary.copy(alpha = .18f)
        isSelected -> colors.primary.copy(alpha = .46f)
        else -> Color.Transparent
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(ChatTileShape)
            .background(tileBg)
            .border(1.dp, tileBorder, ChatTileShape)
            .morganBounceCombinedClick(
                pressedScale = 0.987f,
                haptic = false,
                playSound = true,
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp)
            .testTag("chat_item_${chat.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isLocked = precomputed?.isLocked == true
        // Left: 50.dp MorganSquircleAvatar (hairline rim + warm default group gradient + optional 14.dp padlock badge)
        Box(modifier = Modifier.size(52.dp)) {
            MorganSquircleAvatar(
                name = title,
                photoUrl = photoUrl,
                seed = chat.id,
                size = 52.dp,
                isGroup = chat.isGroup,
                isOnline = isOnline,
                isVoiceActive = isVoiceLive
            )
            if (isLocked) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colors.canvas)
                        .padding(1.dp)
                        .clip(CircleShape)
                        .background(colors.primary)
                        .testTag("chat_lock_badge_${chat.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked chat",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(9.dp)
                    )
                }
            }
        }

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
                        fontFamily = morganDisplayFont(),
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isLocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_locked_preview_${chat.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = colors.primary.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Locked chat",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (hasUnread) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    val isTypingNow = typingPreview != null
                    Crossfade(
                        targetState = isTypingNow,
                        animationSpec = tween(durationMillis = 140),
                        label = "row_subtitle_crossfade_${chat.id}"
                    ) { showTyping ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showTyping && typingPreview != null) {
                                MiniTypingDots(
                                    color = colors.secondary,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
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
                                if (precomputed?.hasDraft == true) {
                                    Text(
                                        text = "Draft",
                                        color = colors.primary,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .testTag("home_draft_${chat.id}")
                                    )
                                }
                                if (isLastMessageOutgoing) {
                                    val seenBlue = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0057D9)
                                    val (tickIcon, tickTint, tickDesc) = when (lastReceiptStatus) {
                                        MessageDeliveryStatus.SEEN -> Triple(
                                            Icons.Rounded.DoneAll,
                                            seenBlue,
                                            "Seen"
                                        )
                                        MessageDeliveryStatus.DELIVERED -> Triple(
                                            Icons.Rounded.DoneAll,
                                            colors.textSecondary.copy(alpha = 0.68f),
                                            "Delivered"
                                        )
                                        else -> Triple(
                                            Icons.Rounded.Done,
                                            colors.textSecondary.copy(alpha = 0.56f),
                                            "Sent"
                                        )
                                    }
                                    Icon(
                                        imageVector = tickIcon,
                                        contentDescription = tickDesc,
                                        tint = tickTint,
                                        modifier = Modifier.size(15.5.dp)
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
                }
            }
        }

        // Right: Fixed min-width (54.dp) Timestamp + LIVE micro-pill & draw-phase alpha unread slot
        val unreadAlpha by animateFloatAsState(
            targetValue = if (hasUnread) 1f else 0f,
            animationSpec = tween(durationMillis = 140),
            label = "row_unread_alpha_${chat.id}"
        )
        var lastNonZeroUnread by remember(chat.id) { mutableIntStateOf(unread.coerceAtLeast(1)) }
        if (unread > 0) {
            lastNonZeroUnread = unread
        }
        Column(
            modifier = Modifier.widthIn(min = 54.dp),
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
                            .background(colors.secondary.copy(alpha = if (colors.isDark) 0.16f else 0.20f))
                            .border(
                                width = 0.8.dp,
                                color = colors.secondary.copy(alpha = 0.42f),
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
                            tint = colors.secondary,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = if (liveVoiceCount > 1) "LIVE $liveVoiceCount" else "LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            ).withTabularDigits(),
                            color = colors.secondary,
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
                        color = if (hasUnread) colors.primary else colors.textSecondary,
                        maxLines = 1
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 20.dp)
                    .height(20.dp)
                    .graphicsLayer { alpha = unreadAlpha }
                    .clip(CircleShape)
                    .background(colors.primary)
                    .padding(horizontal = 6.dp)
            ) {
                Text(
                    text = if (lastNonZeroUnread > 99) "99+" else lastNonZeroUnread.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold
                    ).withTabularDigits(),
                    color = colors.onPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Leaf draw-phase animated 3-dot typing indicator. Zero parent recomposition on animation ticks.
 */
@Composable
private fun MiniTypingDots(
    color: Color,
    modifier: Modifier = Modifier
) {
    if (MorganTheme.colors.isNothing) {
        com.example.ui.components.NothingCompactTypingDots(modifier = modifier)
        return
    }
    val transition = rememberInfiniteTransition(label = "mini_typing_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mini_typing_phase"
    )
    Canvas(modifier = modifier.size(width = 16.dp, height = 8.dp)) {
        val radius = 2.dp.toPx()
        val cy = size.height / 2f
        val step = size.width / 3f
        for (i in 0 until 3) {
            val dist = kotlin.math.abs((phase - i.toFloat() + 3f) % 3f)
            val wave = if (dist < 1f) 1f - dist else if (dist > 2f) dist - 2f else 0f
            val dotAlpha = 0.35f + 0.65f * wave
            val dotY = cy - (1.4.dp.toPx() * wave)
            drawCircle(
                color = color.copy(alpha = dotAlpha),
                radius = radius * (0.85f + 0.15f * wave),
                center = Offset(x = step * i + step / 2f, y = dotY)
            )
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
