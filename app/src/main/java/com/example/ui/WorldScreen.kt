package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChatSchemaConstants
import com.example.data.UserProfile
import com.example.ui.components.GradientActionButton
import com.example.ui.components.MorganAvatar
import com.example.ui.components.WorldDirectorySkeleton
import com.example.ui.theme.CandyAcidLime
import com.example.ui.theme.CandyAcidLimeInk
import com.example.ui.theme.MorganCard
import com.example.ui.theme.MorganEmptyState
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.OnlinePresenceGreen

enum class WorldFilter {
    ALL,
    ONLINE,
    NEWEST
}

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
    onSelectFilter: (WorldFilter) -> Unit,
    onStartChatWithUser: (UserProfile) -> Unit,
    onOpenUserProfile: (UserProfile) -> Unit,
    onDismissUserProfile: () -> Unit,
    onInviteUserToLudo: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val gridState = rememberLazyGridState()

    LaunchedEffect(Unit) {
        onScreenVisible()
    }

    val cleanedQuery = state.searchQuery.trim().lowercase()
    val displayedUsers = remember(
        state.users,
        state.remoteSearchUsers,
        cleanedQuery,
        state.activeFilter,
        onlineUserIds,
        currentUserId
    ) {
        val merged = LinkedHashMap<String, UserProfile>()
        state.users.forEach { merged[it.uid] = it }
        if (cleanedQuery.isNotEmpty()) {
            state.remoteSearchUsers.forEach { merged[it.uid] = it }
        }
        val filtered = merged.values.filter { user ->
            if (user.hiddenFromWorld) return@filter false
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

    val shouldTriggerInfiniteScroll by remember(state.hasMore, state.isLoadingMore, state.isLoadingInitial, cleanedQuery) {
        derivedStateOf {
            if (cleanedQuery.isNotEmpty() || !state.hasMore || state.isLoadingMore || state.isLoadingInitial) {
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

    val onlineCount = remember(state.users, onlineUserIds) {
        state.users.count { !it.hiddenFromWorld && it.uid in onlineUserIds }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("world_screen")
    ) {
        // 1. Clean Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MorganSpacing.md, vertical = MorganSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MorganSpacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.world_title),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val badgeText = when {
                        state.totalRegisteredCount != null && state.totalRegisteredCount > 0L ->
                            "${state.users.size} / ${state.totalRegisteredCount} users"
                        state.users.isNotEmpty() -> "${state.users.size} users"
                        else -> stringResource(R.string.world_subtitle_fallback)
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (chatColors.isNoirDark) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            CandyAcidLime.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(1.dp, chatColors.hairlineBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = if (chatColors.isNoirDark) chatColors.displayAccent else CandyAcidLimeInk,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (chatColors.isNoirDark) MaterialTheme.colorScheme.onSurface else CandyAcidLimeInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (onlineCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(OnlinePresenceGreen)
                            )
                            Text(
                                text = "$onlineCount online",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            MorganHeaderIconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("world_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.world_refresh_desc),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // 2. Rounded Search Input
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.world_search_placeholder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (state.isSearchingRemote) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_desc),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = chatColors.displayAccent,
                unfocusedBorderColor = chatColors.hairlineBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MorganSpacing.md)
                .testTag("world_search_input")
        )

        Spacer(modifier = Modifier.height(MorganSpacing.sm))

        // 3. Filter Chips Row: All Users | Online Now | Newest
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MorganSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(MorganSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MorganFilterChip(
                label = stringResource(R.string.world_filter_all),
                selected = state.activeFilter == WorldFilter.ALL,
                onClick = { onSelectFilter(WorldFilter.ALL) },
                modifier = Modifier.testTag("world_filter_all")
            )
            MorganFilterChip(
                label = if (onlineCount > 0) {
                    "${stringResource(R.string.world_filter_online)} ($onlineCount)"
                } else {
                    stringResource(R.string.world_filter_online)
                },
                selected = state.activeFilter == WorldFilter.ONLINE,
                onClick = { onSelectFilter(WorldFilter.ONLINE) },
                leadingDotColor = OnlinePresenceGreen,
                modifier = Modifier.testTag("world_filter_online")
            )
            MorganFilterChip(
                label = stringResource(R.string.world_filter_newest),
                selected = state.activeFilter == WorldFilter.NEWEST,
                onClick = { onSelectFilter(WorldFilter.NEWEST) },
                modifier = Modifier.testTag("world_filter_newest")
            )
        }

        Spacer(modifier = Modifier.height(MorganSpacing.sm))

        // 4. Error Banner if any
        if (!state.errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(MorganRadii.card),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MorganSpacing.md, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Retry",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.clickable(onClick = onRefresh)
                    )
                }
            }
        }

        // 5. Responsive Adaptive Grid (1 col phone, 2 cols medium tablet, 3 cols Redmi Pad 2 Pro landscape)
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
                            start = MorganSpacing.md,
                            end = MorganSpacing.md,
                            top = 4.dp,
                            bottom = 112.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(MorganSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(MorganSpacing.sm),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = displayedUsers,
                            key = { user -> "world_${user.uid}" }
                        ) { user ->
                            WorldUserCard(
                                user = user,
                                isSelf = user.uid == currentUserId,
                                isOnline = user.uid in onlineUserIds,
                                isStartingChat = state.startingDmUid == user.uid,
                                onStartChat = { onStartChatWithUser(user) },
                                onOpenProfile = { onOpenUserProfile(user) }
                            )
                        }

                        if (state.hasMore && cleanedQuery.isEmpty()) {
                            item(
                                key = "world_load_more",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = MorganSpacing.sm),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadMore,
                                        enabled = !state.isLoadingMore,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, chatColors.hairlineBorder),
                                        modifier = Modifier.testTag("world_load_more_button")
                                    ) {
                                        if (state.isLoadingMore) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.world_loading_more))
                                        } else {
                                            Text(
                                                text = stringResource(R.string.world_load_more),
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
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
    }

    // Magazine-style Public Profile Preview Sheet (strictly ZERO private details exposed)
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
    isStartingChat: Boolean,
    onStartChat: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val displayName = user.displayName.ifBlank { user.username.ifBlank { "Morgan Member" } }
    val joinedLabel = remember(user.createdAt) { ChatSchemaConstants.formatJoinedRelative(user.createdAt) }

    MorganCard(
        onClick = onOpenProfile,
        modifier = modifier
            .fillMaxWidth()
            .testTag("world_user_card_${user.uid}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MorganSpacing.md),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MorganSpacing.sm)
            ) {
                MorganAvatar(
                    name = displayName,
                    photoUrl = user.photoURL,
                    seed = user.uid.ifBlank { user.username },
                    size = 52.dp,
                    isOnline = isOnline,
                    hasGradientRing = isOnline
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSelf) {
                            Surface(
                                shape = CircleShape,
                                color = chatColors.displayAccent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, chatColors.displayAccent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = stringResource(R.string.world_you_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = chatColors.displayAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = user.handleLabel,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (user.city.isNotBlank()) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            Text(
                                text = user.city,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (user.bio.isNotBlank()) {
                Text(
                    text = user.bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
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
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, chatColors.hairlineBorder)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                horizontalArrangement = Arrangement.spacedBy(MorganSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isSelf) {
                    Button(
                        onClick = onStartChat,
                        enabled = !isStartingChat,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (chatColors.isNoirDark) Color.White else MaterialTheme.colorScheme.primary,
                            contentColor = if (chatColors.isNoirDark) Color(0xFF09090D) else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("world_message_btn_${user.uid}")
                    ) {
                        if (isStartingChat) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Chat,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.world_message_cta),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenProfile,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, chatColors.hairlineBorder),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(if (isSelf) 1f else 0.9f)
                        .height(40.dp)
                        .testTag("world_profile_btn_${user.uid}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.world_profile_cta),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WorldUserProfileSheet(
    user: UserProfile,
    isSelf: Boolean,
    isOnline: Boolean,
    isStartingChat: Boolean,
    onDismiss: () -> Unit,
    onStartChat: () -> Unit,
    onInviteLudo: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val chatColors = MorganThemeDefaults.chatColors
    val displayName = user.displayName.ifBlank { user.username.ifBlank { "Morgan Member" } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = MorganSpacing.lg)
                .padding(bottom = MorganSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MorganSpacing.md)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MorganSpacing.md)
            ) {
                MorganAvatar(
                    name = displayName,
                    photoUrl = user.photoURL,
                    seed = user.uid.ifBlank { user.username },
                    size = 72.dp,
                    isOnline = isOnline,
                    hasGradientRing = true
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (user.isAdmin) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = chatColors.displayAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = user.handleLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = ChatSchemaConstants.formatJoinedRelative(user.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (user.city.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = user.city,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (user.statusMessage.isNotBlank() || user.bio.isNotBlank()) {
                MorganCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(MorganSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (user.statusMessage.isNotBlank()) {
                            Text(
                                text = "“${user.statusMessage}”",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = chatColors.displayAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (user.bio.isNotBlank()) {
                            Text(
                                text = user.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Public Stats Strip (zero private info)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MorganSpacing.xs)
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
                    value = user.ludoWins.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            if (user.interests.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    user.interests.take(8).forEach { tag ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, chatColors.hairlineBorder)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (!isSelf) {
                GradientActionButton(
                    text = stringResource(R.string.world_start_chat_cta),
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    isLoading = isStartingChat,
                    onClick = onStartChat,
                    modifier = Modifier.testTag("world_sheet_start_chat")
                )

                OutlinedButton(
                    onClick = onInviteLudo,
                    shape = RoundedCornerShape(MorganRadii.card),
                    border = BorderStroke(1.dp, chatColors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("world_sheet_invite_ludo")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Casino,
                        contentDescription = null,
                        tint = chatColors.displayAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.world_invite_ludo_cta),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun PublicStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    MorganCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
