package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganBounceCombinedClick
import com.example.ui.theme.withTabularDigits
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
    activeFilter: ChatHubFilter,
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
    val precomputedRowsById = remember(uiChatRows) {
        uiChatRows?.associateBy { it.chatId }.orEmpty()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Editorial Top Header ("Messages")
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
                            text = if (activeFilter == ChatHubFilter.GROUPS) "Groups" else "Messages",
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

                    // Harmonized 3-icon header cluster: Search | Games Hub | New Chat (+)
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

                    // Harmonized warm-editorial Games Hub dice button (preserves 1.5s hold admin shortcut for admins)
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
                        Surface(
                            shape = CircleShape,
                            color = gamesBg,
                            border = BorderStroke(1.dp, gamesBorder),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        var heldForAdmin = false
                                        val releasedEarly = withTimeoutOrNull(1500L) {
                                            waitForUpOrCancellation()
                                        }
                                        if (releasedEarly == null) {
                                            heldForAdmin = true
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onOpenAdminPanel()
                                            waitForUpOrCancellation()
                                        }
                                        if (!heldForAdmin && releasedEarly != null) {
                                            FeedbackManager.playUiTap()
                                            onOpenLudo()
                                        }
                                    }
                                }
                                .testTag("header_ludo_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                HarmonizedGamesDiceIcon(
                                    hasActiveRoom = hasOngoingLudoRoom,
                                    isDark = colors.isDark,
                                    size = 19.dp
                                )
                            }
                        }
                    } else {
                        MorganHeaderIconButton(
                            onClick = onOpenLudo,
                            highlighted = hasOngoingLudoRoom,
                            modifier = Modifier.testTag("header_ludo_button")
                        ) {
                            HarmonizedGamesDiceIcon(
                                hasActiveRoom = hasOngoingLudoRoom,
                                isDark = colors.isDark,
                                size = 19.dp
                            )
                        }
                    }

                    MorganHeaderIconButton(
                        onClick = {
                            if (activeFilter == ChatHubFilter.GROUPS) {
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
                            contentDescription = if (activeFilter == ChatHubFilter.GROUPS) {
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

                // Crisp Hairline-Bordered Filter Pills: All | Unread | Groups | Voice Live
                val allChatsForCounts = (chatsState as? UiState.Success)?.data.orEmpty()
                val unreadChatsCount = remember(allChatsForCounts, currentUserId) {
                    allChatsForCounts.count { it.unreadCountFor(currentUserId) > 0 }
                }
                val liveVoiceChatsCount = remember(allChatsForCounts, activeVoiceByChannel) {
                    allChatsForCounts.count { chat ->
                        !chat.isDemoChat && activeVoiceByChannel[VoiceCallManager.chatChannelId(chat.id)].orEmpty().isNotEmpty()
                    }
                }

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "filter_all") {
                        MorganFilterChip(
                            label = stringResource(R.string.chats_filter_all),
                            selected = activeFilter == ChatHubFilter.ALL,
                            onClick = { onSelectFilter(ChatHubFilter.ALL) },
                            modifier = Modifier.testTag("chat_filter_all")
                        )
                    }
                    item(key = "filter_unread") {
                        MorganFilterChip(
                            label = if (unreadChatsCount > 0) "Unread · $unreadChatsCount" else "Unread",
                            selected = activeFilter == ChatHubFilter.UNREAD,
                            onClick = { onSelectFilter(ChatHubFilter.UNREAD) },
                            modifier = Modifier.testTag("chat_filter_unread")
                        )
                    }
                    item(key = "filter_groups") {
                        MorganFilterChip(
                            label = stringResource(R.string.chats_filter_groups),
                            selected = activeFilter == ChatHubFilter.GROUPS,
                            onClick = { onSelectFilter(ChatHubFilter.GROUPS) },
                            modifier = Modifier.testTag("chat_filter_groups")
                        )
                    }
                    item(key = "filter_voice") {
                        MorganFilterChip(
                            label = if (liveVoiceChatsCount > 0) "Voice Live · $liveVoiceChatsCount" else "Voice Live",
                            selected = activeFilter == ChatHubFilter.VOICE_LIVE,
                            onClick = { onSelectFilter(ChatHubFilter.VOICE_LIVE) },
                            leadingDotColor = if (liveVoiceChatsCount > 0) Color(0xFF4ADE80) else null,
                            modifier = Modifier.testTag("chat_filter_voice_live")
                        )
                    }
                }
            }

            // Body Content
            when (chatsState) {
                UiState.Loading -> {
                    ChatListSkeleton(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                    )
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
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
                    val allChats = chatsState.data
                    val filteredChats = remember(allChats, activeFilter, currentUserId, activeVoiceByChannel) {
                        when (activeFilter) {
                            ChatHubFilter.ALL -> allChats
                            ChatHubFilter.PERSONAL -> allChats.filter { !it.isGroup }
                            ChatHubFilter.UNREAD -> allChats.filter { it.unreadCountFor(currentUserId) > 0 }
                            ChatHubFilter.GROUPS -> allChats.filter { it.isGroup }
                            ChatHubFilter.VOICE_LIVE -> allChats.filter { chat ->
                                !chat.isDemoChat && activeVoiceByChannel[VoiceCallManager.chatChannelId(chat.id)].orEmpty().isNotEmpty()
                            }
                        }
                    }

                    // Purpose-Driven Live Strip ONLY: Active Agora Voice Calls first, then currently online friends.
                    // Never duplicates offline recent contacts; smoothly auto-collapses when empty.
                    val activeRailChats = remember(allChats, onlineUserIds, activeVoiceByChannel, currentUserId) {
                        val liveVoice = allChats.filter { chat ->
                            !chat.isDemoChat &&
                                activeVoiceByChannel[VoiceCallManager.chatChannelId(chat.id)].orEmpty().isNotEmpty()
                        }
                        val liveIds = liveVoice.mapTo(HashSet(liveVoice.size)) { it.id }
                        val onlineFriends = allChats.filter { chat ->
                            !chat.isGroup &&
                                chat.id !in liveIds &&
                                chat.participantIds.any { uid -> uid != currentUserId && uid in onlineUserIds }
                        }
                        (liveVoice + onlineFriends).take(14)
                    }

                    if (allChats.isEmpty()) {
                        EmptyChatsList(
                            onOpenWorld = onOpenWorld,
                            onStartDemoChat = onStartDemoChat,
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            // Auto-collapsing Live Voice & Online Now strip
                            item(key = "active_friends_rail", contentType = "friends_rail") {
                                AnimatedVisibility(
                                    visible = activeFilter == ChatHubFilter.ALL && activeRailChats.isNotEmpty(),
                                    enter = expandVertically(animationSpec = spring(dampingRatio = 0.85f, stiffness = 480f)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.85f, stiffness = 480f)) + fadeOut(tween(140))
                                ) {
                                    ActiveFriendsRail(
                                        chats = activeRailChats,
                                        currentUserId = currentUserId,
                                        onlineUserIds = onlineUserIds,
                                        activeVoiceByChannel = activeVoiceByChannel,
                                        onSelectChat = onSelectChat
                                    )
                                }
                            }

                            // Prominent "New Group" button at top when Groups tab is active
                            if (activeFilter == ChatHubFilter.GROUPS) {
                                item(key = "groups_new_group_cta", contentType = "new_group_cta") {
                                    Surface(
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            onOpenCreateGroup()
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                        color = colors.primaryContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp)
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

                            if (filteredChats.isEmpty()) {
                                item(key = "empty_filter_state", contentType = "empty_filter") {
                                    val (icon, title, subtitle, actionLabel, action) = when (activeFilter) {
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
                                            "Show All Chats"
                                        ) { onSelectFilter(ChatHubFilter.ALL) }
                                        ChatHubFilter.VOICE_LIVE -> FilterEmptySpec(
                                            Icons.Rounded.GraphicEq,
                                            "No live voice rooms",
                                            "Open any conversation and tap the headset icon to start live voice.",
                                            "Show All Chats"
                                        ) { onSelectFilter(ChatHubFilter.ALL) }
                                        else -> FilterEmptySpec(
                                            Icons.Rounded.Public,
                                            "No conversations yet",
                                            "Explore everyone on Morgan in the World tab and start chatting in one tap.",
                                            stringResource(R.string.world_explore_cta),
                                            onOpenWorld
                                        )
                                    }
                                    MorganEmptyState(
                                        icon = icon,
                                        title = title,
                                        subtitle = subtitle,
                                        primaryActionLabel = actionLabel,
                                        onPrimaryAction = action,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = MorganSpacing.lg)
                                    )
                                }
                            } else {
                                items(
                                    count = filteredChats.size,
                                    key = { index -> "thread_${filteredChats[index].id}" },
                                    contentType = { index -> if (filteredChats[index].isGroup) "group_thread" else "dm_thread" }
                                ) { index ->
                                    val chat = filteredChats[index]
                                    val precomputed = precomputedRowsById[chat.id]
                                    val otherUid = if (!chat.isGroup && precomputed == null) {
                                        chat.participantIds.firstOrNull { it != currentUserId }
                                    } else {
                                        null
                                    }
                                    val isOnline = precomputed?.isOnline ?: (otherUid != null && otherUid in onlineUserIds)
                                    val liveVoiceCount = if (chat.isDemoChat) {
                                        0
                                    } else {
                                        activeVoiceByChannel[VoiceCallManager.chatChannelId(chat.id)].orEmpty().size
                                    }
                                    MorganChatThreadRow(
                                        chat = chat,
                                        precomputed = precomputed,
                                        currentUserId = currentUserId,
                                        isSelected = chat.id == selectedChatId,
                                        isOnline = isOnline,
                                        liveVoiceCount = liveVoiceCount,
                                        typingMembers = typingByChatId[chat.id].orEmpty(),
                                        showDivider = index < filteredChats.lastIndex,
                                        onClick = { onSelectChat(chat.id) },
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onLongPressChat(chat)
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

private data class FilterEmptySpec(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val action: () -> Unit
)

/**
 * Harmonized warm-editorial vector dice icon in Warm Oat Cream (#F4EBDC in dark / warm espresso in light)
 * with a crisp tiny Terracotta (#E4582E) accent dot so the Games Hub button blends seamlessly into the header.
 */
@Composable
private fun HarmonizedGamesDiceIcon(
    hasActiveRoom: Boolean,
    isDark: Boolean,
    size: Dp = 19.dp
) {
    val strokeInk = if (isDark) Color(0xFFF4EBDC) else Color(0xFF2B221D)
    val terracotta = Color(0xFFE4582E)

    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val pad = w * 0.10f
            val bodySize = w - pad * 2f
            val corner = bodySize * 0.28f

            // Rounded die outline
            drawRoundRect(
                color = strokeInk,
                topLeft = Offset(pad, pad),
                size = Size(bodySize, bodySize),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = w * 0.085f)
            )

            // Crisp classic 5-pip diagonal + center pattern (center pip in signature Terracotta)
            val pipR = w * 0.072f
            val leftX = pad + bodySize * 0.28f
            val rightX = pad + bodySize * 0.72f
            val topY = pad + bodySize * 0.28f
            val bottomY = pad + bodySize * 0.72f
            val cx = w / 2f
            val cy = h / 2f

            drawCircle(color = strokeInk, radius = pipR, center = Offset(leftX, topY))
            drawCircle(color = strokeInk, radius = pipR, center = Offset(rightX, topY))
            drawCircle(color = strokeInk, radius = pipR, center = Offset(leftX, bottomY))
            drawCircle(color = strokeInk, radius = pipR, center = Offset(rightX, bottomY))
            drawCircle(
                color = terracotta,
                radius = if (hasActiveRoom) pipR * 1.32f else pipR * 1.12f,
                center = Offset(cx, cy)
            )
        }

        // Subtle tiny terracotta live indicator dot at top-right when an active game room is open
        if (hasActiveRoom) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(terracotta)
            )
        }
    }
}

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
    showDivider: Boolean,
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

    val rowBg = if (isSelected) colors.surfaceElevated.copy(alpha = 0.85f) else Color.Transparent
    val dividerColor = if (colors.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.06f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(rowBg)
            .morganBounceCombinedClick(
                pressedScale = 0.985f,
                onClick = {
                    FeedbackManager.playUiTap()
                    onClick()
                },
                onLongClick = onLongClick
            )
            .testTag("chat_item_${chat.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MorganSquircleAvatar(
                name = title,
                photoUrl = photoUrl,
                seed = chat.id,
                size = 52.dp,
                isGroup = chat.isGroup,
                isOnline = isOnline,
                isVoiceActive = liveVoiceCount > 0
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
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
                        modifier = Modifier.weight(1f)
                    )
                    if (liveVoiceCount > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val pulse = rememberInfiniteTransition(label = "chat_row_voice_pulse")
                        val badgeAlpha by pulse.animateFloat(
                            initialValue = 0.65f,
                            targetValue = 1.0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 820, easing = EaseInOutSine),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "voice_badge_alpha"
                        )
                        Surface(
                            shape = CircleShape,
                            color = colors.secondaryContainer,
                            modifier = Modifier
                                .graphicsLayer { alpha = badgeAlpha }
                                .testTag("chat_live_voice_badge_${chat.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = "Live voice active",
                                    tint = colors.secondary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = if (liveVoiceCount > 1) "LIVE $liveVoiceCount" else "LIVE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ).withTabularDigits(),
                                    color = colors.secondary
                                )
                            }
                        }
                    }
                    if (chat.isDemoChat) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = colors.primaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.chats_demo_badge),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (chat.isMutedBy(currentUserId)) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = "Muted",
                            tint = colors.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (timestampText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = timestampText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (unread > 0) FontWeight.Medium else FontWeight.Normal
                            ).withTabularDigits(),
                            color = if (unread > 0) Color(0xFFE4582E) else colors.textSecondary,
                            maxLines = 1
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
                                        color = if (unread > 0) colors.textPrimary else colors.textSecondary,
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
                                color = if (unread > 0) colors.textPrimary else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (unread > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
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

        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = dividerColor,
                modifier = Modifier.padding(start = 82.dp, end = 16.dp)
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
