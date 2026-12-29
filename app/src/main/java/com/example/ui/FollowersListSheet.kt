package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.MorganTonalTextField
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.SlidingFilterPillBar
import com.example.ui.theme.SlidingFilterPillItem
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.withTabularDigits

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowersListSheet(
    targetProfile: UserProfile,
    initialTab: Int,
    currentUserId: String,
    myFollowingUids: Set<String>,
    myFollowerUids: Set<String>,
    busyFollowTargetUids: Set<String>,
    onlineUserIds: Set<String>,
    onLoadFollowers: suspend (String) -> List<UserProfile>,
    onLoadFollowing: suspend (String) -> List<UserProfile>,
    onToggleFollow: (UserProfile) -> Unit,
    onOpenUserProfile: (UserProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MorganTheme.colors

    var selectedTab by remember(targetProfile.uid, initialTab) {
        mutableIntStateOf(initialTab.coerceIn(0, 1))
    }
    var searchQuery by remember(targetProfile.uid) { mutableStateOf("") }
    var followers by remember(targetProfile.uid) { mutableStateOf<List<UserProfile>>(emptyList()) }
    var following by remember(targetProfile.uid) { mutableStateOf<List<UserProfile>>(emptyList()) }
    var isLoadingFollowers by remember(targetProfile.uid) { mutableStateOf(true) }
    var isLoadingFollowing by remember(targetProfile.uid) { mutableStateOf(true) }

    LaunchedEffect(targetProfile.uid) {
        isLoadingFollowers = true
        followers = runCatching { onLoadFollowers(targetProfile.uid) }.getOrDefault(emptyList())
        isLoadingFollowers = false
    }

    LaunchedEffect(targetProfile.uid) {
        isLoadingFollowing = true
        following = runCatching { onLoadFollowing(targetProfile.uid) }.getOrDefault(emptyList())
        isLoadingFollowing = false
    }

    val targetDisplayName = targetProfile.displayName.ifBlank {
        targetProfile.username.ifBlank { "Morgan Member" }
    }
    val followersDisplayCount = if (isLoadingFollowers) targetProfile.followersCount else followers.size
    val followingDisplayCount = if (isLoadingFollowing) targetProfile.followingCount else following.size

    val tabItems = remember(followersDisplayCount, followingDisplayCount) {
        listOf(
            SlidingFilterPillItem(
                key = "sheet_followers",
                label = "Followers ($followersDisplayCount)",
                testTag = "followers_sheet_tab_followers"
            ),
            SlidingFilterPillItem(
                key = "sheet_following",
                label = "Following ($followingDisplayCount)",
                testTag = "followers_sheet_tab_following"
            )
        )
    }

    val activeList = if (selectedTab == 0) followers else following
    val isLoadingActive = if (selectedTab == 0) isLoadingFollowers else isLoadingFollowing
    val cleanQuery = searchQuery.trim().lowercase().removePrefix("@")
    val filteredUsers = remember(activeList, cleanQuery) {
        if (cleanQuery.isEmpty()) {
            activeList
        } else {
            activeList.filter { u ->
                u.displayName.lowercase().contains(cleanQuery) ||
                    u.username.lowercase().contains(cleanQuery)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
                .testTag("followers_list_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = targetDisplayName,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = targetProfile.handleLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            SlidingFilterPillBar(
                items = tabItems,
                selectedIndex = selectedTab,
                onSelect = { idx -> selectedTab = idx },
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            MorganTonalTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search by name or @username",
                leadingIcon = Icons.Rounded.Search,
                trailingContent = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("followers_sheet_search_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            when {
                isLoadingActive -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        NothingMatrixLoader(
                            sizeDp = 30.dp
                        )
                    }
                }

                filteredUsers.isEmpty() -> {
                    MorganTonalCard(
                        containerColor = colors.surfaceElevated,
                        cornerRadius = 18.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(colors.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = when {
                                    cleanQuery.isNotEmpty() -> "No matches for \"$searchQuery\""
                                    selectedTab == 0 -> "No followers yet"
                                    else -> "Not following anyone yet"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = when {
                                    cleanQuery.isNotEmpty() -> "Try a different name or username."
                                    selectedTab == 0 -> "People who follow $targetDisplayName will appear here."
                                    else -> "People $targetDisplayName follows will appear here."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                else -> {
                    val loaderTokens = nothingTokensFor(colors.isDark)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = filteredUsers,
                            key = { user -> "follow_row_${selectedTab}_${user.uid}" },
                            contentType = { "follow_user_row" }
                        ) { user ->
                            val isSelf = user.uid == currentUserId
                            val isFollowing = user.uid in myFollowingUids
                            val followsMe = user.uid in myFollowerUids
                            val isBusy = user.uid in busyFollowTargetUids
                            val name = user.displayName.ifBlank { user.username.ifBlank { "Morgan Member" } }

                            MorganTonalCard(
                                containerColor = colors.surfaceElevated,
                                cornerRadius = 16.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("follow_list_row_${user.uid}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            FeedbackManager.playUiTap()
                                            onDismiss()
                                            onOpenUserProfile(user)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    MorganSquircleAvatar(
                                        name = name,
                                        photoUrl = user.photoURL,
                                        seed = user.uid.ifBlank { user.username },
                                        size = 46.dp,
                                        isOnline = user.uid in onlineUserIds
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = DisplayFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = user.handleLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (!isSelf) {
                                        if (isFollowing) {
                                            OutlinedButton(
                                                onClick = {
                                                    FeedbackManager.playUiTap()
                                                    onToggleFollow(user)
                                                },
                                                enabled = !isBusy,
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, colors.hairline),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 40.dp)
                                                    .testTag("follow_list_toggle_${user.uid}")
                                            ) {
                                                if (isBusy) {
                                                    NothingMatrixLoader(
                                                        sizeDp = 16.dp,
                                                        tokens = loaderTokens.copy(
                                                            dotMatrixActive = colors.textPrimary,
                                                            dotMatrixInactive = colors.textPrimary.copy(alpha = 0.25f)
                                                        )
                                                    )
                                                } else {
                                                    Text(
                                                        text = "Following",
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 12.sp
                                                        ),
                                                        color = colors.textPrimary,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    FeedbackManager.playUiTap()
                                                    onToggleFollow(user)
                                                },
                                                enabled = !isBusy,
                                                shape = RoundedCornerShape(999.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = colors.primary,
                                                    contentColor = colors.onPrimary
                                                ),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 40.dp)
                                                    .testTag("follow_list_toggle_${user.uid}")
                                            ) {
                                                if (isBusy) {
                                                    NothingMatrixLoader(
                                                        sizeDp = 16.dp,
                                                        tokens = loaderTokens.copy(
                                                            dotMatrixActive = colors.onPrimary,
                                                            dotMatrixInactive = colors.onPrimary.copy(alpha = 0.25f),
                                                            nothingRed = colors.onPrimary
                                                        )
                                                    )
                                                } else {
                                                    Text(
                                                        text = if (followsMe) "Follow Back" else "Follow",
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp
                                                        ),
                                                        maxLines = 1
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
        }
    }
}

@Composable
internal fun InstagramProfileStatColumn(
    count: Int,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = DisplayFontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            ).withTabularDigits(),
            color = colors.textPrimary,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp
            ),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

