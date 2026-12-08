package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.ThemeMode
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.ChatListSkeleton
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ScallopedStickerBadge
import com.example.ui.components.StoryRingAvatar
import com.example.ui.components.UserAvatar
import com.example.ui.theme.CandyAcidLime
import com.example.ui.theme.CandyAcidLimeInk
import com.example.ui.theme.CandyInk
import com.example.ui.theme.CandyOrange
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirCard
import com.example.ui.theme.NoirCardElevated
import com.example.ui.theme.NoirGradientAmber
import com.example.ludo.LudoTopBarEmblem
import com.example.ui.theme.NoirGradientPurple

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
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val isAdmin = currentUser?.isAdmin == true
    val haptics = LocalHapticFeedback.current
    var titleTapCount by remember { mutableIntStateOf(0) }
    var lastTitleTapMs by remember { mutableLongStateOf(0L) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Editorial Top Header (Chats + Filter Pills + Noir/Candy Quick Switch)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (!chatColors.isNoirDark) {
                            Text(
                                text = stringResource(R.string.chats_welcome_banner),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Black
                                ),
                                color = CandyOrange
                            )
                        }
                        Text(
                            text = stringResource(R.string.chats_hub_title),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = if (isAdmin) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    val now = System.currentTimeMillis()
                                    if (now - lastTitleTapMs <= 1200L) {
                                        titleTapCount += 1
                                    } else {
                                        titleTapCount = 1
                                    }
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
                    }

                    // Quick Noir <-> Candy mode toggle chip
                    Surface(
                        onClick = onCycleTheme,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (chatColors.isNoirDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                                contentDescription = stringResource(R.string.chats_theme_toggle_desc),
                                tint = chatColors.displayAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (chatColors.isNoirDark) "Noir" else "Candy",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Custom-drawn Ludo Board/Dice Top Bar Action (1.5s hold opens Admin Panel strictly for admins)
                    if (isAdmin) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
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
                                .testTag("header_ludo_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            LudoTopBarEmblem(
                                hasActiveRoom = hasOngoingLudoRoom,
                                size = 24.dp
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onOpenLudo,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("header_ludo_button")
                        ) {
                            LudoTopBarEmblem(
                                hasActiveRoom = hasOngoingLudoRoom,
                                size = 24.dp
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenNewChat,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("header_search_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.chats_new_chat),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Filter Pills Row: All | Personal | Groups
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
                        val selected = activeFilter == filter
                        val pillBg = when {
                            selected && chatColors.isNoirDark -> Color.White
                            selected && !chatColors.isNoirDark -> CandyOrange
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        }
                        val pillFg = when {
                            selected && chatColors.isNoirDark -> Color(0xFF0B0B0E)
                            selected && !chatColors.isNoirDark -> Color.White
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            onClick = { onSelectFilter(filter) },
                            shape = CircleShape,
                            color = pillBg,
                            border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("chat_filter_${filter.name.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = pillFg,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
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
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = chatsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(20.dp)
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
                            contentPadding = PaddingValues(bottom = 118.dp)
                        ) {
                            // 1. Horizontal Story-Ring Active Avatars Strip
                            item(key = "story_rings_strip") {
                                ActiveStoryStrip(
                                    chats = allChats,
                                    currentUserId = currentUserId,
                                    onSelectChat = onSelectChat,
                                    onStartDemoChat = onStartDemoChat
                                )
                            }

                            // 2. Noir Social Editorial Featured Cards Carousel (Dark Mode Signature!)
                            if (chatColors.isNoirDark) {
                                item(key = "noir_editorial_carousel") {
                                    NoirEditorialCarousel(
                                        chats = filteredChats.ifEmpty { allChats },
                                        currentUserId = currentUserId,
                                        onSelectChat = onSelectChat,
                                        onStartDemoChat = onStartDemoChat
                                    )
                                }
                            }

                            // 3. Section Header
                            item(key = "threads_section_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = when (activeFilter) {
                                            ChatHubFilter.ALL -> if (chatColors.isNoirDark) "Active Threads" else "Explore Your Chats"
                                            ChatHubFilter.PERSONAL -> "Direct Messages"
                                            ChatHubFilter.GROUPS -> "Communities & Groups"
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (!chatColors.isNoirDark) {
                                        ScallopedStickerBadge(
                                            label = "${filteredChats.size} LIVE",
                                            compact = true,
                                            tiltDegrees = 3f
                                        )
                                    }
                                }
                            }

                            if (filteredChats.isEmpty()) {
                                item(key = "empty_filter_state") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 28.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (activeFilter == ChatHubFilter.GROUPS) {
                                                "No group chats yet — tap + below to spin up a community!"
                                            } else {
                                                "No direct messages yet — tap + to find someone by email."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else if (!chatColors.isNoirDark) {
                                // CANDY POP LIGHT MODE: Overlapping Tactile Stacked Pastel Folder Cards!
                                itemsIndexed(
                                    items = filteredChats,
                                    key = { _, chat -> "candy_${chat.id}" }
                                ) { index, chat ->
                                    CandyPastelFolderCard(
                                        chat = chat,
                                        index = index,
                                        currentUserId = currentUserId,
                                        isSelected = chat.id == selectedChatId,
                                        onClick = { onSelectChat(chat.id) }
                                    )
                                }
                            } else {
                                // NOIR SOCIAL DARK MODE: Sleek dark cards with story rings & unread badges
                                items(
                                    items = filteredChats,
                                    key = { chat -> "noir_${chat.id}" }
                                ) { chat ->
                                    NoirChatThreadRow(
                                        chat = chat,
                                        currentUserId = currentUserId,
                                        isSelected = chat.id == selectedChatId,
                                        onClick = { onSelectChat(chat.id) },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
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
private fun ActiveStoryStrip(
    chats: List<ChatRoom>,
    currentUserId: String,
    onSelectChat: (String) -> Unit,
    onStartDemoChat: () -> Unit
) {
    val hasAria = chats.any { it.isDemoChat }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!hasAria) {
            item(key = "story_demo_aria") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(68.dp)
                ) {
                    StoryRingAvatar(
                        name = ChatSchemaConstants.DEMO_ARIA_NAME,
                        photoUrl = "",
                        size = 56.dp,
                        hasActiveRing = true,
                        unreadCount = 1,
                        onClick = onStartDemoChat,
                        modifier = Modifier.testTag("story_aria_demo")
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Aria",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        items(
            items = chats.take(10),
            key = { "story_${it.id}" }
        ) { chat ->
            val title = chat.displayTitle(currentUserId)
            val shortName = title.substringBefore(" ").ifBlank { title }
            val unread = chat.unreadCountFor(currentUserId)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(68.dp)
            ) {
                StoryRingAvatar(
                    name = title,
                    photoUrl = chat.displayPhotoUrl(currentUserId),
                    size = 56.dp,
                    hasActiveRing = unread > 0 || chat.isDemoChat,
                    unreadCount = unread,
                    isGroup = chat.isGroup,
                    onClick = { onSelectChat(chat.id) }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = shortName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NoirEditorialCarousel(
    chats: List<ChatRoom>,
    currentUserId: String,
    onSelectChat: (String) -> Unit,
    onStartDemoChat: () -> Unit
) {
    val gradients = listOf(
        listOf(Color(0xFF0E3F42), Color(0xFF0A1D2B), Color(0xFF0B0B0E)),
        listOf(Color(0xFF2B2E8F), Color(0xFF161646), Color(0xFF0B0B0E)),
        listOf(Color(0xFF7A1E3A), Color(0xFF3A0E22), Color(0xFF0B0B0E)),
        listOf(Color(0xFF4F267A), Color(0xFF1F1238), Color(0xFF0B0B0E))
    )

    Column(modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)) {
        Text(
            text = "Spotlight",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = chats.take(6),
                key = { _, chat -> "editorial_${chat.id}" }
            ) { idx, chat ->
                val title = chat.displayTitle(currentUserId)
                val photoUrl = chat.displayPhotoUrl(currentUserId)
                val preview = chat.lastMessageText.ifBlank {
                    if (chat.isGroup) "${chat.participantIds.size} members active" else "Tap to start chatting"
                }

                Surface(
                    onClick = { onSelectChat(chat.id) },
                    shape = RoundedCornerShape(26.dp),
                    color = NoirCard,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .width(172.dp)
                        .height(206.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (photoUrl.isNotBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.verticalGradient(gradients[idx % gradients.size]))
                            )
                        }

                        // Moody dark editorial scrim for crisp typography
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.18f),
                                        0.48f to Color.Black.copy(alpha = 0.32f),
                                        1f to Color.Black.copy(alpha = 0.88f)
                                    )
                                )
                        )

                        // Top badge row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                                .align(Alignment.TopStart),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Text(
                                    text = when {
                                        chat.isDemoChat -> "DEMO"
                                        chat.isGroup -> "${chat.participantIds.size} IN"
                                        else -> "LIVE"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (chat.isDemoChat) CandyAcidLime else Color.White,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        // Bottom overlaid title & preview
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = preview,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.74f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (chats.none { it.isDemoChat }) {
                item(key = "editorial_try_aria") {
                    Surface(
                        onClick = onStartDemoChat,
                        shape = RoundedCornerShape(26.dp),
                        color = NoirCard,
                        border = BorderStroke(1.dp, NoirGradientPurple.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .width(172.dp)
                            .height(206.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(NoirGradientPurple.copy(alpha = 0.65f), NoirGradientAmber.copy(alpha = 0.55f))
                                    )
                                )
                                .padding(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .size(26.dp)
                                    .align(Alignment.TopEnd)
                            )
                            Column(modifier = Modifier.align(Alignment.BottomStart)) {
                                Text(
                                    text = "Try Aria Demo",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Test voice orb, polls & photos live.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tactile overlapping pastel folder card for Candy Pop Light Mode (EchoAI inspired).
 */
@Composable
private fun CandyPastelFolderCard(
    chat: ChatRoom,
    index: Int,
    currentUserId: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val chatColors = MorganThemeDefaults.chatColors
    val folderColor = chatColors.pastelFolders[index % chatColors.pastelFolders.size]
    val title = chat.displayTitle(currentUserId)
    val timestampText = ChatSchemaConstants.formatRelativeTimestamp(chat.lastMessageAt ?: chat.createdAt)
    val unread = chat.unreadCountFor(currentUserId)
    val preview = formatChatPreview(chat, currentUserId)

    // Mixed Bold + Italic title styling (EchoAI signature)
    val mixedTitle = remember(title) {
        val parts = title.trim().split(" ", limit = 2)
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Normal)) {
                append(parts.firstOrNull().orEmpty())
            }
            if (parts.size > 1) {
                append(" ")
                withStyle(SpanStyle(fontWeight = FontWeight.Normal, fontStyle = FontStyle.Italic)) {
                    append(parts[1])
                }
            }
        }
    }

    val topOverlapOffset = if (index == 0) 0.dp else (-14).dp
    val sideInset = (14 + (index % 2) * 4).dp

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
        color = folderColor,
        shadowElevation = if (isSelected) 8.dp else 3.dp,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) CandyOrange else CandyInk.copy(alpha = 0.08f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = sideInset)
            .offset(y = topOverlapOffset)
            .testTag("chat_item_${chat.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                name = title,
                photoUrl = chat.displayPhotoUrl(currentUserId),
                size = 46.dp,
                isGroup = chat.isGroup
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = mixedTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = CandyInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (timestampText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = timestampText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = CandyInk.copy(alpha = 0.65f)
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
                        style = MaterialTheme.typography.bodyMedium,
                        color = CandyInk.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (unread > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = CandyAcidLime
                        ) {
                            Text(
                                text = if (unread > 99) "99+" else unread.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = CandyAcidLimeInk,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    } else if (chat.isGroup) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = "Group",
                            tint = CandyInk.copy(alpha = 0.55f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoirChatThreadRow(
    chat: ChatRoom,
    currentUserId: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = chat.displayTitle(currentUserId)
    val photoUrl = chat.displayPhotoUrl(currentUserId)
    val timestampText = ChatSchemaConstants.formatRelativeTimestamp(chat.lastMessageAt ?: chat.createdAt)
    val preview = formatChatPreview(chat, currentUserId)
    val unread = chat.unreadCountFor(currentUserId)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (isSelected) NoirCardElevated else NoirCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) NoirGradientAmber.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("chat_item_${chat.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                name = title,
                photoUrl = photoUrl,
                size = 48.dp,
                isGroup = chat.isGroup
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (unread > 0 || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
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
                            color = CandyAcidLime.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, CandyAcidLime.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = stringResource(R.string.chats_demo_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CandyAcidLime,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (timestampText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = timestampText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unread > 0) NoirGradientAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontStyle = if (chat.lastMessageText.isBlank()) FontStyle.Italic else FontStyle.Normal
                        ),
                        color = if (unread > 0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (unread > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MorganThemeDefaults.chatColors.ctaGradientBrush)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (unread > 99) "99+" else unread.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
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
    onStartDemoChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    Column(
        modifier = modifier.padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ScallopedStickerBadge(
            label = "WELCOME BACK!",
            compact = false,
            tiltDegrees = -3f
        )
        Spacer(modifier = Modifier.height(18.dp))
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .widthIn(max = 220.dp)
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_chat_1796446417801),
                contentDescription = stringResource(R.string.empty_illustration_desc),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.chats_empty_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = if (chatColors.isNoirDark) Color.White else CandyOrange,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.chats_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp)
        )
        Spacer(modifier = Modifier.height(20.dp))
        GradientActionButton(
            text = stringResource(R.string.chats_demo_button),
            icon = Icons.Rounded.AutoAwesome,
            onClick = onStartDemoChat,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .testTag("start_demo_chat_button")
        )
    }
}
