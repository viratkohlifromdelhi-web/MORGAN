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
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.admin.SuperAdminIdentity
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.MessageDeliveryStatus
import com.example.data.ThemeMode
import com.example.data.TypingMemberInfo
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VoiceCallManager
import com.example.data.VoiceParticipant
import com.example.ludo.LudoTopBarEmblem
import com.example.ui.components.ChatListSkeleton
import com.example.ui.components.MorganAvatar
import com.example.ui.theme.AdminGoldAccent
import com.example.ui.theme.CandyAcidLime
import com.example.ui.theme.CandyAcidLimeInk
import com.example.ui.theme.MorganEmptyState
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.ObsidianGhostButtonBg
import com.example.ui.theme.ObsidianIndigoEnd
import com.example.ui.theme.ObsidianMutedTickTint
import com.example.ui.theme.ObsidianSeenTickTint
import com.example.ui.theme.OnlinePresenceGreen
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
    typingByChatId: Map<String, List<TypingMemberInfo>> = emptyMap(),
    activeVoiceByChannel: Map<String, List<VoiceParticipant>> = emptyMap(),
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
            // Refined Editorial Top Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.3).sp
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
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Borderless 36dp Search / New Chat Button
                    MorganHeaderIconButton(
                        onClick = onOpenNewChat,
                        modifier = Modifier.testTag("header_search_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.chats_new_chat),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Borderless 36dp 4-Color Ludo Button (preserves 1.5s hold admin shortcut for admins)
                    if (isAdmin) {
                        Surface(
                            shape = CircleShape,
                            color = when {
                                hasOngoingLudoRoom -> ObsidianIndigoEnd.copy(alpha = if (chatColors.isNoirDark) 0.18f else 0.12f)
                                chatColors.isNoirDark -> ObsidianGhostButtonBg
                                else -> Color(0xFFECEAE2)
                            },
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .size(36.dp)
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
                            LudoTopBarEmblem(
                                hasActiveRoom = hasOngoingLudoRoom,
                                size = 19.dp
                            )
                        }
                    }

                    // Borderless 36dp Theme Toggle Icon
                    MorganHeaderIconButton(
                        onClick = onCycleTheme,
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (chatColors.isNoirDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            contentDescription = stringResource(R.string.chats_theme_toggle_desc),
                            tint = chatColors.displayAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Sleek 30dp Borderless Filter Pills Row: All | Personal | Groups
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                top = 4.dp,
                                bottom = 96.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            if (filteredChats.isEmpty()) {
                                item(key = "empty_filter_state", contentType = "empty_filter") {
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
                                    count = filteredChats.size,
                                    key = { index -> "thread_${filteredChats[index].id}" },
                                    contentType = { index -> if (filteredChats[index].isGroup) "group_thread" else "dm_thread" }
                                ) { index ->
                                    val chat = filteredChats[index]
                                    val otherUid = if (!chat.isGroup) {
                                        chat.participantIds.firstOrNull { it != currentUserId }
                                    } else {
                                        null
                                    }
                                    val isOnline = otherUid != null && otherUid in onlineUserIds
                                    val liveVoiceCount = if (chat.isDemoChat) {
                                        0
                                    } else {
                                        activeVoiceByChannel[VoiceCallManager.chatChannelId(chat.id)].orEmpty().size
                                    }
                                    MorganChatThreadRow(
                                        chat = chat,
                                        currentUserId = currentUserId,
                                        isSelected = chat.id == selectedChatId,
                                        isOnline = isOnline,
                                        liveVoiceCount = liveVoiceCount,
                                        typingMembers = typingByChatId[chat.id].orEmpty(),
                                        showDivider = index < filteredChats.lastIndex,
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
    liveVoiceCount: Int = 0,
    typingMembers: List<TypingMemberInfo>,
    showDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val title = chat.displayTitle(currentUserId)
    val photoUrl = chat.displayPhotoUrl(currentUserId)
    val timestampText = ChatSchemaConstants.formatRelativeTimestamp(chat.lastMessageAt ?: chat.createdAt)
    val typingPreview = remember(typingMembers, chat.isGroup, chat.participantInfo) {
        formatHomeTypingPreview(typingMembers, chat)
    }
    val preview = formatChatPreview(chat, currentUserId)
    val isLastMessageOutgoing = chat.lastMessageSenderId == currentUserId && chat.lastMessageText.isNotBlank()
    val lastReceiptStatus = if (isLastMessageOutgoing) {
        chat.receiptStatusFor(
            currentUserId = currentUserId,
            messageTimestampMs = chat.lastMessageTimestampMs
        )
    } else {
        MessageDeliveryStatus.SENT
    }
    val unread = chat.unreadCountFor(currentUserId)

    val rowBg = when {
        isSelected && chatColors.isNoirDark -> Color.White.copy(alpha = 0.05f)
        isSelected -> Color.Black.copy(alpha = 0.04f)
        else -> Color.Transparent
    }
    val dividerColor = if (chatColors.isNoirDark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .testTag("chat_item_${chat.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(horizontal = 16.dp),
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
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 15.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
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
                            color = OnlinePresenceGreen.copy(alpha = 0.16f * badgeAlpha),
                            border = BorderStroke(1.dp, OnlinePresenceGreen.copy(alpha = 0.72f * badgeAlpha)),
                            modifier = Modifier.testTag("chat_live_voice_badge_${chat.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = "Live voice active",
                                    tint = OnlinePresenceGreen,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = if (liveVoiceCount > 1) "LIVE $liveVoiceCount" else "LIVE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = OnlinePresenceGreen
                                )
                            }
                        }
                    }
                    if (chat.isDemoChat) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = CandyAcidLime.copy(alpha = if (chatColors.isNoirDark) 0.16f else 0.75f)
                        ) {
                            Text(
                                text = stringResource(R.string.chats_demo_badge),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (chatColors.isNoirDark) CandyAcidLime else CandyAcidLimeInk,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (timestampText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = timestampText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.sp
                            ),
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
                    if (typingPreview != null) {
                        Text(
                            text = typingPreview,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.sp
                            ),
                            color = chatColors.displayAccent,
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
                                    ObsidianSeenTickTint,
                                    "Seen"
                                )
                                MessageDeliveryStatus.DELIVERED -> Triple(
                                    Icons.Rounded.DoneAll,
                                    ObsidianMutedTickTint,
                                    "Delivered"
                                )
                                else -> Triple(
                                    Icons.Rounded.Done,
                                    ObsidianMutedTickTint,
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

                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontStyle = if (chat.lastMessageText.isBlank()) FontStyle.Italic else FontStyle.Normal,
                                letterSpacing = 0.sp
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
                    }

                    if (unread > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(chatColors.outgoingBubbleBrush)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (unread > 99) "99+" else unread.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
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
                modifier = Modifier.padding(start = 76.dp)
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
    if (members.size == 1) {
        val m = members.first()
        val firstName = m.name.ifBlank {
            chat.participantInfo[m.uid]?.displayName.orEmpty()
        }.substringBefore(" ").ifBlank { "Someone" }
        return "$firstName is typing..."
    }
    return "${members.size} people are typing..."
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
