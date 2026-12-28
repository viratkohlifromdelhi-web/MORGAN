package com.example.ui

import com.example.ui.theme.morganEngraving
import com.example.ui.theme.morganHorizon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChatRequestRecord
import com.example.data.ChatSchemaConstants
import com.example.data.ConnectionRepository
import com.example.data.ConnectionStatus
import com.example.data.FeedbackManager
import com.example.data.ThemeMode
import com.example.data.UserProfile
import com.example.data.feedback.FeedbackEventKind
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganSquircleShape
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.MorganTonalTextField
import com.example.ui.components.WorldDirectorySkeleton
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.MorganEmptyState
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.components.TabHeaderArtwork
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.SlidingFilterPillItem
import com.example.ui.theme.profileAccentForTheme
import com.example.ui.theme.withTabularDigits

enum class WorldFilter {
    ALL,
    ONLINE,
    NEWEST
}

@androidx.compose.runtime.Immutable
data class WorldDirectoryState(
    val users: List<UserProfile> = emptyList(),
    val remoteSearchUsers: List<UserProfile> = emptyList(),
    val totalRegisteredCount: Long? = null,
    val searchQuery: String = "",
    val activeFilter: WorldFilter = WorldFilter.ALL,
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isSearchingRemote: Boolean = false,
    val hasMore: Boolean = true,
    val errorMessage: String? = null,
    val selectedPreviewUser: UserProfile? = null,
    val startingDmUid: String? = null
)

@Composable
fun WorldScreen(
    currentUserId: String,
    state: WorldDirectoryState,
    onlineUserIds: Set<String>,
    onScreenVisible: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onNewChat: () -> Unit = {},
    onSelectFilter: (WorldFilter) -> Unit,
    onStartChatWithUser: (UserProfile) -> Unit,
    onOpenUserProfile: (UserProfile) -> Unit,
    onDismissUserProfile: () -> Unit,
    onInviteUserToLudo: (UserProfile) -> Unit,
    existingDmPeerUids: Set<String> = emptySet(),
    chatRequestsByPeerUid: Map<String, ChatRequestRecord> = emptyMap(),
    incomingRequests: List<ChatRequestRecord> = emptyList(),
    myFollowingUids: Set<String> = emptySet(),
    myFollowerUids: Set<String> = emptySet(),
    busyRequestPeerUids: Set<String> = emptySet(),
    onSendChatRequest: (UserProfile) -> Unit = {},
    onCancelChatRequest: (String) -> Unit = {},
    onAcceptChatRequest: (String) -> Unit = {},
    onDeclineChatRequest: (String) -> Unit = {},
    onOpenRequestsSheet: () -> Unit = {},
    precomputedDisplayedUsers: List<UserProfile>? = null,
    precomputedOnlineCount: Int? = null,
    isCurrentUserAdmin: Boolean = false,
    selectedTabIndex: Int = 1,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val gridState = rememberLazyGridState()
    val searchOpen = androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(state.searchQuery.isNotEmpty())
    }

    val cleanedQuery = state.searchQuery.trim().lowercase()
    val fallbackDisplayedUsers = remember(
        precomputedDisplayedUsers,
        state.users,
        state.remoteSearchUsers,
        cleanedQuery,
        state.activeFilter,
        onlineUserIds,
        currentUserId
    ) {
        if (precomputedDisplayedUsers != null) return@remember emptyList()
        val merged = LinkedHashMap<String, UserProfile>()
        state.users.forEach { merged[it.uid.ifBlank { it.id }] = it }
        if (cleanedQuery.isNotEmpty()) {
            state.remoteSearchUsers.forEach { merged[it.uid.ifBlank { it.id }] = it }
        }
        val filtered = merged.values.filter { user ->
            if (user.hiddenFromWorld || (!user.showInWorld && user.uid != currentUserId)) return@filter false
            val matchesQuery = if (cleanedQuery.isEmpty()) {
                true
            } else {
                val bareQuery = cleanedQuery.removePrefix("@")
                user.username.lowercase().contains(bareQuery) ||
                    user.displayName.lowercase().contains(bareQuery) ||
                    user.city.lowercase().contains(bareQuery) ||
                    user.bio.lowercase().contains(bareQuery) ||
                    user.interests.any { it.lowercase().contains(bareQuery) }
            }
            val matchesFilter = when (state.activeFilter) {
                WorldFilter.ALL -> true
                WorldFilter.ONLINE -> user.uid in onlineUserIds
                WorldFilter.NEWEST -> true
            }
            matchesQuery && matchesFilter
        }
        when (state.activeFilter) {
            WorldFilter.NEWEST, WorldFilter.ALL -> filtered.sortedWith(
                compareByDescending<UserProfile> { it.uid == currentUserId }
                    .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
            )
            WorldFilter.ONLINE -> filtered.sortedWith(
                compareByDescending<UserProfile> { it.uid == currentUserId }
                    .thenByDescending { it.lastActiveAt?.toDate()?.time ?: it.lastSeen?.toDate()?.time ?: 0L }
            )
        }
    }
    val displayedUsers = precomputedDisplayedUsers ?: fallbackDisplayedUsers

    val shouldTriggerInfiniteScroll by remember(state.hasMore, state.isLoadingMore, state.isLoadingInitial, state.errorMessage, cleanedQuery) {
        derivedStateOf {
            if (!state.errorMessage.isNullOrBlank() || cleanedQuery.isNotEmpty() || !state.hasMore || state.isLoadingMore || state.isLoadingInitial) {
                false
            } else {
                val layoutInfo = gridState.layoutInfo
                val total = layoutInfo.totalItemsCount
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                total > 0 && lastVisible >= total - 4
            }
        }
    }

    LaunchedEffect(shouldTriggerInfiniteScroll) {
        if (shouldTriggerInfiniteScroll) {
            onLoadMore()
        }
    }

    val onlineCount = precomputedOnlineCount ?: remember(state.users, onlineUserIds, currentUserId) {
        state.users.count { !it.hiddenFromWorld && (it.showInWorld || it.uid == currentUserId) && it.uid in onlineUserIds }
    }
    val visibleDirectoryCount = remember(state.users, currentUserId) {
        state.users.count { !it.hiddenFromWorld && (it.showInWorld || it.uid == currentUserId) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag("world_screen")
    ) {
        TabHeaderArtwork(
            tabOffset = 1,
            bottomFadeColor = colors.canvas,
            selectedTabIndex = selectedTabIndex,
            height = 158.dp,
            extraFadeTail = 0.dp,
            isDarkSurface = colors.isDark,
            enableGyroParallax = true,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter)
                .safeCutoutTopPadding(extraTop = 14.dp)
        ) {
        // 1. Editorial "World" Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 0.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (colors.isNothing) "WORLD" else "World",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = if (colors.isNothing) com.example.ui.theme.DotoDisplayFontFamily else com.example.ui.theme.MorganEditorial,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (colors.isNothing) 1.0.sp else (-0.5).sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val countText = when {
                        state.hasMore && state.totalRegisteredCount != null && state.totalRegisteredCount > visibleDirectoryCount.toLong() && visibleDirectoryCount > 0 ->
                            "$visibleDirectoryCount of ${state.totalRegisteredCount} members"
                        visibleDirectoryCount > 0 -> "$visibleDirectoryCount members"
                        else -> stringResource(R.string.world_subtitle_fallback)
                    }
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelMedium.withTabularDigits(),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (onlineCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondary)
                            )
                            Text(
                                text = "$onlineCount online",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold).withTabularDigits(),
                                color = colors.secondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MorganHeaderIconButton(
                    onClick = {
                        searchOpen.value = !searchOpen.value
                        if (!searchOpen.value) onSearchQueryChange("")
                    },
                    buttonSize = 38.dp,
                    modifier = Modifier.testTag("world_toggle_search")
                ) {
                    Icon(
                        imageVector = if (searchOpen.value) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = if (searchOpen.value) "Close search" else "Search members",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                MorganHeaderIconButton(
                    onClick = onNewChat,
                    buttonSize = 38.dp,
                    modifier = Modifier.testTag("world_new_chat")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonAdd,
                        contentDescription = stringResource(R.string.chats_new_chat),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                MorganHeaderIconButton(
                    onClick = onRefresh,
                    buttonSize = 38.dp,
                    modifier = Modifier.testTag("world_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.world_refresh_desc),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (searchOpen.value || state.searchQuery.isNotEmpty()) {
            MorganTonalTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = stringResource(R.string.world_search_placeholder),
                leadingIcon = Icons.Rounded.Search,
                trailingContent = {
                    if (state.isSearchingRemote) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
                    } else if (state.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close_desc),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .testTag("world_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

        }

        // 3. Tonal Filter Pills with GentleDeckSpring sliding base: All | Online | Newest
        val worldAllLabel = stringResource(R.string.world_filter_all)
        val worldOnlineLabel = stringResource(R.string.world_filter_online)
        val worldNewestLabel = stringResource(R.string.world_filter_newest)
        val worldFilterItems = remember(worldAllLabel, worldOnlineLabel, worldNewestLabel, onlineCount, colors.secondary) {
            listOf(
                SlidingFilterPillItem(
                    key = "world_all",
                    label = worldAllLabel,
                    testTag = "world_filter_all"
                ),
                SlidingFilterPillItem(
                    key = "world_online",
                    label = if (onlineCount > 0) "$worldOnlineLabel ($onlineCount)" else worldOnlineLabel,
                    leadingDotColor = colors.secondary,
                    testTag = "world_filter_online"
                ),
                SlidingFilterPillItem(
                    key = "world_newest",
                    label = worldNewestLabel,
                    testTag = "world_filter_newest"
                )
            )
        }
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("world_filter_row"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(
                items = worldFilterItems,
                key = { _, item -> item.key }
            ) { idx, item ->
                val isSelected = idx == state.activeFilter.ordinal
                Surface(
                    onClick = {
                        if (!isSelected) {
                            FeedbackManager.dispatchUi(FeedbackEventKind.UI_FILTER_SELECT, item.key)
                            onSelectFilter(WorldFilter.entries.getOrElse(idx) { WorldFilter.ALL })
                        }
                    },
                    shape = CircleShape,
                    color = if (isSelected) {
                        colors.primary
                    } else if (colors.isDark) {
                        Color.White.copy(alpha = 0.08f)
                    } else {
                        colors.surfaceElevated
                    },
                    border = if (isSelected) {
                        null
                    } else {
                        BorderStroke(
                            0.5.dp,
                            if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
                        )
                    },
                    modifier = Modifier
                        .height(34.dp)
                        .wrapContentWidth()
                        .testTag(item.testTag)
                ) {
                    Row(
                        modifier = Modifier
                            .wrapContentWidth()
                            .padding(horizontal = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (item.leadingDotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.onPrimary else item.leadingDotColor)
                            )
                        }
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.sp
                            ).withTabularDigits(),
                            color = if (isSelected) colors.onPrimary else colors.textSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3.5 Incoming Chat Requests Banner (only when pending requests exist)
        if (incomingRequests.isNotEmpty()) {
            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    onOpenRequestsSheet()
                },
                shape = RoundedCornerShape(18.dp),
                color = when {
                    colors.isNothing -> colors.surfaceElevated
                    colors.isDark -> Color(0xFF241D1A)
                    else -> Color(0xFFF6EBE2)
                },
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 10.dp)
                    .testTag("world_incoming_requests_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MarkEmailUnread,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = if (incomingRequests.size == 1) {
                                "1 incoming chat request"
                            } else {
                                "${incomingRequests.size} incoming chat requests"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.Bold
                            ).withTabularDigits(),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tap to accept or decline before messaging",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Review",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 4. Error Banner if any
        if (!state.errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.dangerContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Retry",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.danger,
                        modifier = Modifier.clickable(onClick = onRefresh)
                    )
                }
            }
        }

        // 5. Responsive Adaptive Grid
        when {
            state.isLoadingInitial && state.users.isEmpty() -> {
                WorldDirectorySkeleton(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                )
            }

            displayedUsers.isEmpty() -> {
                MorganEmptyState(
                    icon = Icons.Rounded.Public,
                    title = if (cleanedQuery.isNotEmpty()) {
                        stringResource(R.string.world_empty_search_title)
                    } else if (state.activeFilter == WorldFilter.ONLINE) {
                        stringResource(R.string.world_empty_online_title)
                    } else {
                        stringResource(R.string.world_empty_title)
                    },
                    subtitle = if (cleanedQuery.isNotEmpty()) {
                        stringResource(R.string.world_empty_search_sub)
                    } else {
                        stringResource(R.string.world_empty_sub)
                    },
                    primaryActionLabel = if (cleanedQuery.isNotEmpty() || state.activeFilter != WorldFilter.ALL) {
                        "Show All Users"
                    } else {
                        "Refresh Directory"
                    },
                    onPrimaryAction = {
                        if (cleanedQuery.isNotEmpty()) onSearchQueryChange("")
                        if (state.activeFilter != WorldFilter.ALL) onSelectFilter(WorldFilter.ALL)
                        onRefresh()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                )
            }

            else -> {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                ) {
                    val columns = when {
                        maxWidth >= 840.dp -> 3
                        maxWidth >= 560.dp -> 2
                        else -> 1
                    }

                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = 4.dp,
                            bottom = 120.dp + com.example.ui.components.LocalBottomMiniPlayerPadding.current
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = displayedUsers,
                            key = { user -> "world_${user.uid}" },
                            contentType = { "world_user_card" }
                        ) { user ->
                            val connectionStatus = ConnectionRepository.resolveStatus(
                                myUid = currentUserId,
                                targetUid = user.uid,
                                existingDmPeerUids = existingDmPeerUids,
                                requestsByPeerUid = chatRequestsByPeerUid,
                                myFollowingUids = myFollowingUids,
                                myFollowerUids = myFollowerUids,
                                isCurrentUserAdmin = isCurrentUserAdmin
                            )
                            WorldUserCard(
                                user = user,
                                isSelf = user.uid == currentUserId,
                                isOnline = user.uid in onlineUserIds,
                                connectionStatus = connectionStatus,
                                isActionBusy = state.startingDmUid == user.uid || user.uid in busyRequestPeerUids,
                                onStartChat = { onStartChatWithUser(user) },
                                onSendRequest = { onSendChatRequest(user) },
                                onCancelRequest = { onCancelChatRequest(user.uid) },
                                onAcceptRequest = { onAcceptChatRequest(user.uid) },
                                onDeclineRequest = { onDeclineChatRequest(user.uid) },
                                onInviteGame = { onInviteUserToLudo(user) },
                                onOpenProfile = { onOpenUserProfile(user) }
                            )
                        }

                        if (state.hasMore && cleanedQuery.isEmpty()) {
                            item(
                                key = "world_load_more",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "world_load_more"
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    MorganPillButton(
                                        text = if (state.isLoadingMore) {
                                            stringResource(R.string.world_loading_more)
                                        } else {
                                            stringResource(R.string.world_load_more)
                                        },
                                        onClick = onLoadMore,
                                        isLoading = state.isLoadingMore,
                                        enabled = !state.isLoadingMore,
                                        secondary = true,
                                        height = 44.dp,
                                        modifier = Modifier.testTag("world_load_more_button")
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

    // Editorial Public Profile Preview Sheet (zero private details exposed)
    state.selectedPreviewUser?.let { previewUser ->
        WorldUserProfileSheet(
            user = previewUser,
            isSelf = previewUser.uid == currentUserId,
            isOnline = previewUser.uid in onlineUserIds,
            isStartingChat = state.startingDmUid == previewUser.uid,
            onDismiss = onDismissUserProfile,
            onStartChat = {
                onDismissUserProfile()
                onStartChatWithUser(previewUser)
            },
            onInviteLudo = {
                onDismissUserProfile()
                onInviteUserToLudo(previewUser)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorldUserCard(
    user: UserProfile,
    isSelf: Boolean,
    isOnline: Boolean,
    connectionStatus: ConnectionStatus,
    isActionBusy: Boolean,
    onStartChat: () -> Unit,
    onSendRequest: () -> Unit,
    onCancelRequest: () -> Unit,
    onAcceptRequest: () -> Unit,
    onDeclineRequest: () -> Unit,
    onInviteGame: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val displayName = user.displayName.ifBlank { user.username.ifBlank { "Morgan Member" } }
    val joinedLabel = remember(user.createdAt) { ChatSchemaConstants.formatJoinedRelative(user.createdAt) }

    MorganTonalCard(
        containerColor = colors.surface,
        cornerRadius = 20.dp,
        onClick = onOpenProfile,
        modifier = modifier
            .fillMaxWidth()
            .testTag("world_user_card_${user.uid}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MorganSquircleAvatar(
                    name = displayName,
                    photoUrl = user.photoURL,
                    seed = user.uid.ifBlank { user.username },
                    size = 50.dp,
                    isOnline = isOnline
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val ludoStats = user.effectiveLudoStats
                        if (isSelf) {
                            Surface(
                                shape = CircleShape,
                                color = colors.primaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.world_you_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        } else if (ludoStats.gamesWon > 0) {
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceElevated
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EmojiEvents,
                                        contentDescription = null,
                                        tint = colors.accentGold,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "${ludoStats.gamesWon}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                                        color = colors.accentGold
                                    )
                                }
                            }
                        }
                        if (ludoStats.currentWinStreak >= 2) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0x2EFF7A1A),
                                border = BorderStroke(1.dp, Color(0xCCFF8A00))
                            ) {
                                Text(
                                    text = "🔥 ${ludoStats.currentWinStreak}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.5.sp
                                    ).withTabularDigits(),
                                    color = if (colors.isDark) Color(0xFFFFB74D) else Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = user.handleLabel,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = joinedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (user.city.isNotBlank()) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary.copy(alpha = 0.5f)
                            )
                            Text(
                                text = user.city,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val cardStats = user.effectiveLudoStats
                    if (cardStats.gamesPlayed > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceElevated.copy(alpha = 0.85f),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                text = "🎲 ${cardStats.gamesPlayed} · ${cardStats.winPercent}% Win · ✂️ ${cardStats.totalCuts}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.5.sp
                                ).withTabularDigits(),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (user.bio.isNotBlank()) {
                Text(
                    text = user.bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary.copy(alpha = 0.84f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (user.interests.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    user.interests.take(3).forEach { tag ->
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceElevated
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isSelf) {
                    when (connectionStatus) {
                        ConnectionStatus.UNLOCKED -> {
                            MorganPillButton(
                                text = stringResource(R.string.world_message_cta),
                                icon = Icons.AutoMirrored.Rounded.Chat,
                                onClick = onStartChat,
                                isLoading = isActionBusy,
                                enabled = !isActionBusy,
                                height = 40.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("world_message_btn_${user.uid}")
                            )
                        }

                        ConnectionStatus.NONE -> {
                            MorganPillButton(
                                text = "Send Request",
                                icon = Icons.Rounded.PersonAdd,
                                onClick = onSendRequest,
                                isLoading = isActionBusy,
                                enabled = !isActionBusy,
                                height = 40.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("world_send_request_btn_${user.uid}")
                            )
                        }

                        ConnectionStatus.OUTGOING_PENDING -> {
                            MorganPillButton(
                                text = "Requested",
                                icon = Icons.Rounded.Schedule,
                                onClick = onCancelRequest,
                                isLoading = isActionBusy,
                                enabled = !isActionBusy,
                                secondary = true,
                                height = 40.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("world_requested_btn_${user.uid}")
                            )
                        }

                        ConnectionStatus.INCOMING_PENDING -> {
                            MorganPillButton(
                                text = "Accept",
                                icon = Icons.Rounded.Check,
                                onClick = onAcceptRequest,
                                isLoading = isActionBusy,
                                enabled = !isActionBusy,
                                height = 40.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("world_accept_request_btn_${user.uid}")
                            )
                            Surface(
                                onClick = {
                                    if (!isActionBusy) {
                                        FeedbackManager.playUiTap()
                                        onDeclineRequest()
                                    }
                                },
                                shape = CircleShape,
                                color = colors.surfaceElevated,
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("world_decline_request_btn_${user.uid}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Decline request",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Game invites stay open regardless of chat request approval
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onInviteGame()
                        },
                        shape = CircleShape,
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("world_invite_game_btn_${user.uid}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Casino,
                                contentDescription = "Challenge to a game",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    MorganPillButton(
                        text = stringResource(R.string.world_profile_cta),
                        icon = Icons.Outlined.PersonOutline,
                        onClick = onOpenProfile,
                        secondary = true,
                        height = 40.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("world_profile_btn_${user.uid}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun WorldUserProfileSheet(
    user: UserProfile,
    isSelf: Boolean,
    isOnline: Boolean,
    isStartingChat: Boolean,
    onDismiss: () -> Unit,
    onStartChat: () -> Unit,
    onInviteLudo: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MorganTheme.colors
    val displayName = user.displayName.ifBlank { user.username.ifBlank { "Morgan Member" } }
    val peerThemeMode = remember(user.theme) { ThemeMode.fromStored(user.theme) }
    val peerSig = remember(peerThemeMode) { profileAccentForTheme(peerThemeMode) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MorganTonalCard(
                containerColor = colors.surface,
                cornerRadius = 22.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        peerSig.accentColor.copy(
                                            alpha = if (colors.isDark) 0.16f else 0.11f
                                        ),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    peerSig.headerDrawableRes?.let { headerRes ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(178.dp)
                        ) {
                            Image(
                                painter = painterResource(headerRes),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alpha = 0.16f,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                colors.surface.copy(alpha = 0.58f),
                                                colors.surface
                                            )
                                        )
                                    )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(80.dp)
                                .clip(MorganSquircleShape)
                                .border(
                                    1.75.dp,
                                    Brush.linearGradient(listOf(peerSig.accentColor, peerSig.secondaryColor)),
                                    MorganSquircleShape
                                )
                                .padding(3.dp)
                        ) {
                            MorganSquircleAvatar(
                                name = displayName,
                                photoUrl = user.photoURL,
                                seed = user.uid.ifBlank { user.username },
                                size = 74.dp,
                                isOnline = isOnline
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = morganDisplayFont(),
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (user.isAdmin) {
                                    Icon(
                                        imageVector = Icons.Rounded.Verified,
                                        contentDescription = null,
                                        tint = colors.accentGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (user.handleLabel.isNotBlank()) {
                                    Text(
                                        text = user.handleLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = peerSig.accentColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, peerSig.accentColor.copy(alpha = 0.40f)),
                                    modifier = Modifier.testTag("contact_profile_theme_badge")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(peerSig.accentColor)
                                        )
                                        Text(
                                            text = peerSig.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = colors.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = ChatSchemaConstants.formatJoinedRelative(user.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                if (user.city.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocationOn,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = user.city,
                                            style = MaterialTheme.typography.labelSmall,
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

            if (user.statusMessage.isNotBlank() || user.bio.isNotBlank()) {
                MorganTonalCard(containerColor = colors.surfaceElevated, cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (user.statusMessage.isNotBlank()) {
                            Text(
                                text = "“${user.statusMessage}”",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (user.bio.isNotBlank()) {
                            Text(
                                text = user.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PublicStatTile(
                    label = "Chats",
                    value = user.totalChats.toString(),
                    modifier = Modifier.weight(1f)
                )
                PublicStatTile(
                    label = "Messages",
                    value = user.totalMessagesSent.toString(),
                    modifier = Modifier.weight(1f)
                )
                PublicStatTile(
                    label = "Ludo Wins",
                    value = user.effectiveLudoStats.gamesWon.toString(),
                    accent = true,
                    modifier = Modifier.weight(1f)
                )
            }

            val sheetLudoStats = user.effectiveLudoStats
            MorganTonalCard(
                containerColor = colors.surfaceElevated,
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🎲 Ludo Stats",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = morganDisplayFont(),
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Best streak: ${sheetLudoStats.bestWinStreak} 🔥",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).withTabularDigits(),
                            color = colors.accentGold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PublicStatTile(
                            label = "Games",
                            value = sheetLudoStats.gamesPlayed.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        PublicStatTile(
                            label = "Win %",
                            value = "${sheetLudoStats.winPercent}%",
                            accent = true,
                            modifier = Modifier.weight(1f)
                        )
                        PublicStatTile(
                            label = "Cuts",
                            value = sheetLudoStats.totalCuts.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        PublicStatTile(
                            label = "Streak 🔥",
                            value = sheetLudoStats.currentWinStreak.toString(),
                            accent = sheetLudoStats.currentWinStreak >= 2,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (user.interests.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    user.interests.take(8).forEach { tag ->
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceElevated
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (!isSelf) {
                MorganPillButton(
                    text = stringResource(R.string.world_start_chat_cta),
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    isLoading = isStartingChat,
                    onClick = onStartChat,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("world_sheet_start_chat")
                )

                MorganPillButton(
                    text = stringResource(R.string.world_invite_ludo_cta),
                    icon = Icons.Rounded.Casino,
                    onClick = onInviteLudo,
                    secondary = true,
                    height = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("world_sheet_invite_ludo")
                )
            }
        }
    }
}

@Composable
private fun PublicStatTile(
    label: String,
    value: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    MorganTonalCard(
        containerColor = colors.surfaceElevated,
        cornerRadius = 16.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = morganDisplayFont(),
                    fontWeight = FontWeight.Bold
                ).withTabularDigits(),
                color = if (accent) colors.accentGold else colors.textPrimary,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1
            )
        }
    }
}
