package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.admin.SuperAdminIdentity
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.ThemeMode
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ludo.LudoTopBarEmblem
import com.example.ui.components.ChatListSkeleton
import com.example.ui.components.MorganAvatar
import com.example.ui.theme.AdminGoldAccent
import com.example.ui.theme.CandyAcidLime
import com.example.ui.theme.CandyAcidLimeInk
import com.example.ui.theme.MorganCard
import com.example.ui.theme.MorganEmptyState
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganThemeDefaults
import kotlinx.coroutines.withTimeoutOrNull

enum class ChatHubFilter {
    ALL,
    PERSONAL,
    GROUPS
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
    onOpenNewChat: () -> Unit,
    onStartDemoChat: () -> Unit,
    onOpenProfile: () -> Unit,
    onCycleTheme: () -> Unit,
    hasOngoingLudoRoom: Boolean = false,
    onOpenLudo: () -> Unit = {},
    onOpenAdminPanel: () -> Unit = {},
    onOpenWorld: () -> Unit = {},
    onlineUserIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val isAdmin = SuperAdminIdentity.isSuperAdmin(currentUser)
    val haptics = LocalHapticFeedback.current
    var titleTapCount by remember { mutableIntStateOf(0) }
    var lastTitleTapMs by remember { mutableLongStateOf(0L) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Uncluttered Editorial Top Header on strict 8.dp rhythm
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = MorganSpacing.md, vertical = MorganSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MorganSpacing.xs)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .then(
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

                    // Discrete Admin Crown Icon ONLY when users/{uid}.isAdmin == true
                    if (isAdmin) {
                        MorganHeaderIconButton(
                            onClick = onOpenAdminPanel,
                            highlighted = true,
                            modifier = Modifier.testTag("header_admin_crown_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WorkspacePremium,
                                contentDescription = stringResource(R.string.admin_panel_title),
                                tint = AdminGoldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Compact Search / New Chat Button
                    MorganHeaderIconButton(
                        onClick = onOpenNewChat,
                        modifier = Modifier.testTag("header_search_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.chats_new_chat),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Compact 4-Color Ludo Button (preserves 1.5s hold admin shortcut for admins)
                    if (isAdmin) {
                        Surface(
                            shape = CircleShape,
                            color = if (hasOngoingLudoRoom) {
                                chatColors.displayAccent.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                1.dp,
                                if (hasOngoingLudoRoom) chatColors.displayAccent else chatColors.hairlineBorder
                            ),
                            modifier = Modifier
                                .size(40.dp)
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
                                            onOpenLudo()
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

                    // Compact Theme Toggle Icon
                    MorganHeaderIconButton(
                        onClick = onCycleTheme,
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (chatColors.isNoirDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            contentDescription = stringResource(R.string.chats_theme_toggle_desc),
                            tint = chatColors.displayAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(MorganSpacing.sm))

                // Filter Pills Row: All | Personal | Groups
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MorganSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val filters = listOf(
                        ChatHubFilter.ALL to stringResource(R.string.chats_filter_all),
                        ChatHubFilter.PERSONAL to stringResource(R.string.chats_filter_personal),
                        ChatHubFilter.GROUPS to stringResource(R.string.chats_filter_groups)
                    )
                    filters.forEach { (filter, label) ->
                        MorganFilterChip(
                            label = label,
                            selected = activeFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            modifier = Modifier.testTag("chat_filter_${filter.name.lowercase()}")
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
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = chatsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(MorganSpacing.md)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    val allChats = chatsState.data
                    val filteredChats = remember(allChats, activeFilter) {
                        when (activeFilter) {
                            ChatHubFilter.ALL -> allChats
                            ChatHubFilter.PERSONAL -> allChats.filter { !it.isGroup }
                            ChatHubFilter.GROUPS -> allChats.filter { it.isGroup }
                        }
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
                            contentPadding = PaddingValues(
                                start = MorganSpacing.md,
                                end = MorganSpacing.md,
                                top = 4.dp,
                                bottom = 112.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(MorganSpacing.xs)
                        ) {
                            if (filteredChats.isEmpty()) {
                                item(key = "empty_filter_state") {
                                    MorganEmptyState(
                                        icon = if (activeFilter == ChatHubFilter.GROUPS) Icons.Rounded.Groups else Icons.Rounded.Public,
                                        title = if (activeFilter == ChatHubFilter.GROUPS) {
                                            "No group chats yet"
                                        } else {
                                            "No direct messages yet"
                                        },
                                        subtitle = if (activeFilter == ChatHubFilter.GROUPS) {
                                            "Create a group with friends or browse the World directory to invite members."
                                        } else {
                                            "Explore everyone on Morgan in the World tab and start chatting in one tap."
                                        },
                                        primaryActionLabel = if (activeFilter == ChatHubFilter.GROUPS) {
                                            "Create Group"
                                        } else {
                                            stringResource(R.string.world_explore_cta)
                                        },
                                        onPrimaryAction = if (activeFilter == ChatHubFilter.GROUPS) onOpenNewChat else onOpenWorld,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = MorganSpacing.lg)
                                    )
                                }
                            } else {
                                items(
                                    items = filteredChats,
                                    key = { chat -> "thread_${chat.id}" }
                                ) { chat ->
                                    val otherUid = if (!chat.isGroup) {
                                        chat.participantIds.firstOrNull { it != currentUserId }
                                    } else {
                                        null
                                    }
                                    val isOnline = otherUid != null && otherUid in onlineUserIds
                                    MorganChatThreadRow(
                                        chat = chat,
                                        currentUserId = currentUserId,
                                        isSelected = chat.id == selectedChatId,
                                        isOnline = isOnline,
                                        onClick = { onSelectChat(chat.id) }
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

@Composable
private fun MorganChatThreadRow(
    chat: ChatRoom,
    currentUserId: String,
    isSelected: Boolean,
    isOnline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val title = chat.displayTitle(currentUserId)
    val photoUrl = chat.displayPhotoUrl(currentUserId)
    val timestampText = ChatSchemaConstants.formatRelativeTimestamp(chat.lastMessageAt ?: chat.createdAt)
    val preview = formatChatPreview(chat, currentUserId)
    val unread = chat.unreadCountFor(currentUserId)

    MorganCard(
        onClick = onClick,
        containerColor = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        borderColor = if (isSelected) {
            chatColors.displayAccent.copy(alpha = 0.6f)
        } else {
            chatColors.hairlineBorder
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag("chat_item_${chat.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MorganAvatar(
                name = title,
                photoUrl = photoUrl,
                seed = chat.id,
                size = 48.dp,
                isGroup = chat.isGroup,
                isOnline = isOnline,
                hasGradientRing = unread > 0
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (unread > 0 || isSelected) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (chat.isDemoChat) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = CandyAcidLime.copy(alpha = if (chatColors.isNoirDark) 0.16f else 0.75f)
                        ) {
                            Text(
                                text = stringResource(R.string.chats_demo_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (chatColors.isNoirDark) CandyAcidLime else CandyAcidLimeInk,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (timestampText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = timestampText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unread > 0) chatColors.displayAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontStyle = if (chat.lastMessageText.isBlank()) FontStyle.Italic else FontStyle.Normal
                        ),
                        color = if (unread > 0) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (unread > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(chatColors.ctaGradientBrush)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (unread > 99) "99+" else unread.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatChatPreview(chat: ChatRoom, currentUserId: String): String = when {
    chat.lastMessageText.isBlank() -> "No messages yet"
    chat.lastMessageSenderId == currentUserId -> "You: ${chat.lastMessageText}"
    chat.isGroup -> {
        val senderName = chat.participantInfo[chat.lastMessageSenderId]?.displayName
            ?.substringBefore(" ")
            ?.takeIf { it.isNotBlank() }
        if (senderName != null) "$senderName: ${chat.lastMessageText}" else chat.lastMessageText
    }
    else -> chat.lastMessageText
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
