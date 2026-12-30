package com.example.ui

import com.example.ui.components.TabHeaderArtwork
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.morganEngraving
import com.example.ui.theme.morganHorizon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChatRoom
import com.example.data.DjSourceType
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.MessageDeliveryStatus
import com.example.data.SharedMusicRepository
import com.example.data.SoloMusicPlayer
import com.example.data.TypingMemberInfo
import com.example.data.UiState
import com.example.data.VoiceCallManager
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ChatListSkeleton
import com.example.ui.components.LocalBottomMiniPlayerPadding
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganEmptyState
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganBounceCombinedClick
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.flow.StateFlow

private val GroupTileShape = RoundedCornerShape(18.dp)

/**
 * Dedicated Group Chats workspace mounted as Tab 2 inside the Keep-Alive root host.
 *
 * Replaces the old duplicate Messages/Groups filter view with its own editorial header,
 * prominent Terracotta "+ New Group" CTA, Floating Tonal Tiles strictly for group chats
 * (member count badge, live voice lounge pill, last group message), and a focused
 * "Create Your First Group" empty state.
 */
@Composable
fun GroupsScreen(
    currentUserId: String,
    chatsState: UiState<List<ChatRoom>>,
    selectedChatId: String?,
    homeFilteredListsFlow: StateFlow<HomeFilteredLists>,
    typingByChatId: Map<String, List<TypingMemberInfo>> = emptyMap(),
    typingByChatIdFlow: StateFlow<Map<String, List<TypingMemberInfo>>>? = null,
    isInteractionEnabled: Boolean = true,
    onSelectChat: (String) -> Unit,
    onLongPressChat: (ChatRoom) -> Unit,
    onOpenCreateGroup: () -> Unit,
    selectedTabIndex: Int = 2,
    modifier: Modifier = Modifier
) {
    val resolvedTypingByChatId = if (typingByChatIdFlow != null) {
        typingByChatIdFlow.collectAsStateWithLifecycle().value
    } else {
        typingByChatId
    }
    val colors = MorganTheme.colors
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val homeLists = homeFilteredListsFlow.collectAsStateWithLifecycle().value
    val groupRows = remember(homeLists.groups) {
        homeLists.groups.distinctBy { it.chatId }
    }
    val liveGroupVoiceCount = remember(groupRows) {
        groupRows.count { it.liveVoiceCount > 0 }
    }
    val reduced = com.example.ui.theme.LocalReducedMotion.current
    val topGroupRow = groupRows.firstOrNull()
    val topGroupChatId = topGroupRow?.chatId
    val topGroupTimestamp = topGroupRow?.sortTimestampMs ?: 0L
    var previousTopGroupId by remember { mutableStateOf(topGroupChatId) }
    var previousTopGroupTimestamp by remember { mutableLongStateOf(topGroupTimestamp) }
    var previousSelectedGroupId by remember { mutableStateOf(selectedChatId) }
    var hasPendingGroupBumpWhileInChat by remember { mutableStateOf(false) }
    var showVaultSheet by remember { mutableStateOf(false) }

    val vaultTracksFlow = remember { SharedMusicRepository.observeSharedTracks() }
    val vaultTracks by vaultTracksFlow.collectAsStateWithLifecycle(
        initialValue = SharedMusicRepository.getLastCachedTracks()
    )
    val soloState by SoloMusicPlayer.state.collectAsStateWithLifecycle()
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val djPalette = RoomDjPalette.forCurrentTheme(isChatMidnight = false)
    val djUsername = remember(groupRows, currentUserId) {
        groupRows.firstNotNullOfOrNull { row ->
            row.chat.participantInfo[currentUserId]?.username?.takeIf { it.isNotBlank() }
        } ?: FirebaseProvider.getAuth().getOrNull()?.currentUser?.displayName
            ?.takeIf { it.isNotBlank() }
            ?: "member"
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

    LaunchedEffect(topGroupChatId, topGroupTimestamp) {
        val hadPreviousTop = previousTopGroupId != null
        val topChanged = topGroupChatId != null && (
            topGroupChatId != previousTopGroupId ||
                (topGroupTimestamp > previousTopGroupTimestamp && previousTopGroupTimestamp > 0L)
            )
        previousTopGroupId = topGroupChatId
        previousTopGroupTimestamp = topGroupTimestamp
        if (topChanged && hadPreviousTop) {
            if (selectedChatId != null) {
                hasPendingGroupBumpWhileInChat = true
            } else if (!isUserInteractingWithFeed() &&
                listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset == 0
            ) {
                if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
            }
        }
    }

    LaunchedEffect(selectedChatId) {
        val returnedChatId = previousSelectedGroupId
        val justReturnedFromChat = returnedChatId != null && selectedChatId == null
        previousSelectedGroupId = selectedChatId
        if (justReturnedFromChat) {
            val shouldScrollTop = hasPendingGroupBumpWhileInChat ||
                (returnedChatId != null && groupRows.firstOrNull()?.chatId == returnedChatId)
            hasPendingGroupBumpWhileInChat = false
            if (shouldScrollTop &&
                !isUserInteractingWithFeed() &&
                (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
            ) {
                if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag("groups_screen")
    ) {
        TabHeaderArtwork(
            tabOffset = 2,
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
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
        // Pinned Editorial Top Header ("Groups" + compact "+ New Group" button)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .safeCutoutTopPadding(extraTop = 14.dp)
                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (colors.isNothing) "GROUPS" else "Groups",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = if (colors.isNothing) com.example.ui.theme.DotoDisplayFontFamily else com.example.ui.theme.MorganEditorial,
                            fontSize = 32.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = if (colors.isNothing) 1.0.sp else (-0.5).sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val groupCountWord = if (groupRows.size == 1) "group" else "groups"
                    val subtitleText = if (liveGroupVoiceCount > 0) {
                        "${groupRows.size} $groupCountWord · $liveGroupVoiceCount live voice"
                    } else {
                        "${groupRows.size} $groupCountWord"
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium.withTabularDigits(),
                        color = if (liveGroupVoiceCount > 0) colors.secondary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Compact "+ New Group" pill CTA (48.dp touch target, never clips text)
                Surface(
                    shape = CircleShape,
                    color = colors.primary,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .height(48.dp)
                        .wrapContentWidth()
                        .padding(vertical = 4.dp)
                        .clip(CircleShape)
                        .morganBounceClick(
                            pressedScale = 0.94f,
                            playSound = true,
                            onClick = onOpenCreateGroup
                        )
                        .testTag("groups_screen_new_group_button")
                ) {
                    Row(
                        modifier = Modifier
                            .wrapContentWidth()
                            .padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New Group",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "New Group",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            ),
                            color = colors.onPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Sleek Hardware Tonal Community Music Vault & DJ Banner
            Spacer(modifier = Modifier.height(10.dp))
            val vaultCount = vaultTracks.size
            val vaultTrackWord = if (vaultCount == 1) "track" else "tracks"
            val vaultSubtitle = when {
                soloState.isActive && soloState.activeTrack != null ->
                    "Playing solo · ${soloState.activeTrack?.title.orEmpty()}"
                vaultCount > 0 ->
                    "Community Music Vault · $vaultCount $vaultTrackWord"
                else ->
                    "Community Music Vault · Add squad MP3s & Radio"
            }
            val vaultBadgeFg = com.example.ui.theme.resolveContrastForeground(djPalette.accent)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (colors.isNothing) {
                    if (colors.isDark) colors.surface else colors.surface
                } else if (colors.isDark) {
                    colors.surfaceElevated.copy(alpha = 0.72f)
                } else {
                    colors.surface
                },
                border = if (soloState.isPlaying) {
                    BorderStroke(1.dp, djPalette.accent.copy(alpha = 0.65f))
                } else {
                    BorderStroke(1.dp, colors.hairline.copy(alpha = if (colors.isDark) 0.75f else 0.65f))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .morganBounceClick(
                        pressedScale = 0.98f,
                        playSound = true,
                        onClick = { showVaultSheet = true }
                    )
                    .testTag("groups_music_vault_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    colors = listOf(djPalette.accent, djPalette.accent.copy(alpha = 0.80f))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (soloState.isPlaying) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                barColor = vaultBadgeFg,
                                barWidth = 2.6.dp,
                                maxHeight = 16.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = "Open Community Music Vault",
                                tint = vaultBadgeFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(11.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Music Vault & DJ",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = vaultSubtitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (soloState.isPlaying) djPalette.accent else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(djPalette.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (vaultCount == 0) "+ Add MP3" else "Listen",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            ),
                            color = djPalette.accent
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.textSecondary.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Group Floating Tonal Tiles Body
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
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chatsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }

                is UiState.Success -> {
                    val miniPlayerClearance = LocalBottomMiniPlayerPadding.current
                    if (groupRows.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 120.dp + miniPlayerClearance),
                            contentAlignment = Alignment.Center
                        ) {
                            MorganEmptyState(
                                icon = Icons.Rounded.Groups,
                                title = "Create Your First Group",
                                subtitle = "Bring friends together for group chats, live voice lounges, and quick game invites.",
                                primaryActionLabel = "+ New Group",
                                onPrimaryAction = onOpenCreateGroup,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("groups_empty_state")
                            )
                        }
                    } else {
                        com.example.ui.components.ProvideGentleVerticalScrollSlop {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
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
                                .testTag("groups_lazy_list"),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 120.dp + miniPlayerClearance),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                count = groupRows.size,
                                key = { index -> groupRows[index].chatId },
                                contentType = { "group_tile" }
                            ) { index ->
                                val row = groupRows[index]
                                val chat = row.chat
                                GroupFloatingTonalTile(
                                    row = row,
                                    isSelected = selectedChatId == chat.id,
                                    enabled = isInteractionEnabled,
                                    typingMembers = resolvedTypingByChatId[chat.id].orEmpty(),
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        onSelectChat(chat.id)
                                    },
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

        if (showVaultSheet) {
            RoomDjSheet(
                djUsername = djUsername,
                roomDjState = null,
                palette = djPalette,
                onDismiss = { showVaultSheet = false },
                initialSource = DjSourceType.VAULT
            )
        }
    }
}

@Composable
private fun GroupFloatingTonalTile(
    row: UiChatRow,
    isSelected: Boolean,
    enabled: Boolean = true,
    typingMembers: List<TypingMemberInfo>,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = MorganTheme.colors
    val chat = row.chat
    val hasUnread = row.unreadCount > 0
    val isVoiceLive = row.liveVoiceCount > 0
    val memberCount = chat.participantIds.size.coerceAtLeast(1)

    val tileBg = when {
        isSelected -> if (colors.isNothing) {
            colors.surfaceElevated
        } else {
            androidx.compose.ui.graphics.lerp(
                colors.surfaceElevated,
                colors.primary,
                if (colors.isDark) 0.14f else 0.10f
            )
        }
        isVoiceLive -> if (colors.isNothing) {
            colors.secondaryContainer
        } else {
            androidx.compose.ui.graphics.lerp(
                colors.surface,
                colors.secondary,
                if (colors.isDark) 0.12f else 0.08f
            )
        }
        hasUnread -> if (colors.isNothing) {
            colors.surfaceElevated
        } else {
            androidx.compose.ui.graphics.lerp(
                colors.surface,
                colors.primary,
                if (colors.isDark) 0.07f else 0.05f
            )
        }
        else -> colors.surface
    }
    val tileBorderColor = when {
        isSelected -> colors.primary.copy(alpha = 0.45f)
        isVoiceLive -> colors.secondary.copy(alpha = if (colors.isDark) 0.42f else 0.36f)
        hasUnread -> colors.primary.copy(alpha = if (colors.isDark) 0.26f else 0.22f)
        else -> colors.hairline.copy(alpha = if (colors.isDark) 0.65f else 0.72f)
    }

    val typingText = remember(row.typingPreview, typingMembers) {
        val precomputed = row.typingPreview.orEmpty().trim()
        when {
            precomputed.isNotBlank() -> precomputed
            typingMembers.size == 1 -> "${typingMembers.first().name} is typing…"
            typingMembers.size > 1 -> "${typingMembers.first().name} +${typingMembers.size - 1} typing…"
            else -> ""
        }
    }
    val isTyping = typingText.isNotBlank()

    Surface(
        shape = GroupTileShape,
        color = tileBg,
        border = BorderStroke(if (isSelected || isVoiceLive) 1.dp else 0.75.dp, tileBorderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(GroupTileShape)
            .morganBounceCombinedClick(
                pressedScale = 0.985f,
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("group_tile_${chat.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val isLocked = row.isLocked
            Box(modifier = Modifier.size(52.dp)) {
                MorganSquircleAvatar(
                    name = row.title,
                    photoUrl = row.photoUrl,
                    size = 52.dp,
                    seed = row.chatId,
                    isGroup = true,
                    isOnline = false,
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
                            .testTag("group_lock_badge_${chat.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked group",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(9.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Top row: Group Title + Timestamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = row.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (row.formattedTimestamp.isNotBlank()) {
                        Text(
                            text = row.formattedTimestamp,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Normal
                            ).withTabularDigits(),
                            color = if (hasUnread) colors.primary else colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }

                // Middle badge strip: Member Count Pill + Live Voice Pill (if active)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceElevated
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PeopleOutline,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "$memberCount ${if (memberCount == 1) "member" else "members"}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ).withTabularDigits(),
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }

                    if (isVoiceLive) {
                        Surface(
                            shape = CircleShape,
                            color = colors.secondary.copy(alpha = if (colors.isDark) 0.22f else 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = colors.secondary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "Live · ${row.liveVoiceCount}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ).withTabularDigits(),
                                    color = colors.secondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Bottom row: Last Group Message (with live receipt tick) / Typing + Mute & Unread Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isLocked) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("group_locked_preview_${chat.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = colors.primary.copy(alpha = 0.85f),
                                modifier = Modifier.size(12.5.dp)
                            )
                            Text(
                                text = "Locked chat",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (hasUnread) colors.textPrimary.copy(alpha = 0.90f) else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        if (!isTyping && row.isLastMessageOutgoing) {
                            val (tickIcon, tickTint, tickDesc) = when (row.lastReceiptStatus) {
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
                        }

                        if (!isTyping && row.previewBadgeKind != null) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (!row.previewSenderPrefix.isNullOrBlank()) {
                                    Text(
                                        text = row.previewSenderPrefix,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 13.sp,
                                            fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal
                                        ),
                                        color = if (hasUnread) colors.textPrimary.copy(alpha = 0.90f) else colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                                GameInvitePreviewBadge(
                                    kind = row.previewBadgeKind,
                                    isDark = colors.isDark
                                )
                            }
                        } else {
                            Text(
                                text = when {
                                    isTyping -> typingText
                                    row.previewText.isNotBlank() -> row.previewText
                                    else -> "Tap to start chatting in this group"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal,
                                    fontStyle = if (isTyping) FontStyle.Italic else FontStyle.Normal
                                ),
                                color = when {
                                    isTyping -> colors.primary
                                    hasUnread -> colors.textPrimary.copy(alpha = 0.90f)
                                    else -> colors.textSecondary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (row.isMuted) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = "Muted",
                            tint = colors.textSecondary.copy(alpha = 0.65f),
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    if (hasUnread) {
                        Surface(
                            shape = CircleShape,
                            color = colors.primary,
                            modifier = Modifier.defaultMinSize(minWidth = 21.dp, minHeight = 21.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Text(
                                    text = if (row.unreadCount > 99) "99+" else row.unreadCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ).withTabularDigits(),
                                    color = colors.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
