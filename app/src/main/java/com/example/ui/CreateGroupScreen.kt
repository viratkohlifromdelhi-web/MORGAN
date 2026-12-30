package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganSquircleShape
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme

/**
 * Full-screen 2-step WhatsApp-grade Create Group flow styled in MorganTheme:
 * Step 0: Searchable member checklist + selected chips strip.
 * Step 1: Group icon picker (Supabase upload), Group Name (required, <= 40),
 *         Group Description (optional, <= 200), and Create Group CTA.
 */
@Composable
fun CreateGroupScreen(
    currentUserId: String,
    allUsers: List<UserProfile>,
    deletedUserIds: Set<String>,
    onlineUserIds: Set<String>,
    isCreating: Boolean,
    onClose: () -> Unit,
    onSubmitCreateGroup: (
        groupName: String,
        groupDescription: String,
        selectedMembers: List<UserProfile>,
        iconUri: Uri?,
        onError: (String) -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    var step by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var groupName by remember { mutableStateOf("") }
    var groupDescription by remember { mutableStateOf("") }
    var selectedIconUri by remember { mutableStateOf<Uri?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = !isCreating) {
        if (step > 0) {
            step = 0
            errorMessage = null
        } else {
            onClose()
        }
    }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedIconUri = uri
            errorMessage = null
        }
    }

    val selectableUsers = remember(allUsers, currentUserId, deletedUserIds) {
        allUsers
            .filter { u ->
                val uid = u.uid.ifBlank { u.id }
                uid.isNotBlank() &&
                    uid != currentUserId &&
                    uid != ChatSchemaConstants.DEMO_ARIA_UID &&
                    uid !in deletedUserIds &&
                    !u.hiddenFromWorld
            }
            .distinctBy { it.uid.ifBlank { it.id } }
            .sortedBy { it.displayName.ifBlank { it.username }.lowercase() }
    }

    val usersByUid = remember(selectableUsers) {
        selectableUsers.associateBy { it.uid.ifBlank { it.id } }
    }

    val selectedUsers = remember(selectedIds, usersByUid) {
        selectedIds.mapNotNull { usersByUid[it] }
    }

    val filteredUsers = remember(selectableUsers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) selectableUsers
        else selectableUsers.filter { u ->
            u.displayName.lowercase().contains(q) ||
                u.username.lowercase().contains(q) ||
                u.handleLabel.lowercase().contains(q)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.canvas)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (!isCreating) {
                                FeedbackManager.playUiTap()
                                if (step > 0) {
                                    step = 0
                                    errorMessage = null
                                } else {
                                    onClose()
                                }
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("create_group_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (step == 0) "New Group" else "Group Details",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = DisplayFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (step == 0) {
                                if (selectedUsers.isEmpty()) "Add members (${selectableUsers.size} available)"
                                else "${selectedUsers.size} selected"
                            } else {
                                "${selectedUsers.size + 1} members including you"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                    // Step pill indicator
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceElevated,
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Text(
                            text = "Step ${step + 1} of 2",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "create_group_step",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { currentStep ->
                if (currentStep == 0) {
                    // STEP 1: Member Selection
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MorganTonalTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it.take(40) },
                                placeholder = "Search people by name or @username",
                                leadingIcon = Icons.Rounded.Search,
                                trailingContent = if (searchQuery.isNotEmpty()) {
                                    {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear search",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else null,
                                modifier = Modifier.testTag("create_group_member_search")
                            )

                            AnimatedVisibility(
                                visible = selectedUsers.isNotEmpty(),
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(selectedUsers, key = { "chip_${it.uid.ifBlank { it.id }}" }, contentType = { "selected_chip" }) { member ->
                                        val uid = member.uid.ifBlank { member.id }
                                        val label = member.displayName.substringBefore(" ").ifBlank { member.username }
                                        Surface(
                                            onClick = {
                                                FeedbackManager.playUiTap()
                                                selectedIds = selectedIds - uid
                                            },
                                            shape = CircleShape,
                                            color = colors.primaryContainer,
                                            modifier = Modifier.testTag("selected_member_chip_$uid")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                MorganSquircleAvatar(
                                                    name = member.displayName.ifBlank { member.username },
                                                    photoUrl = member.photoURL,
                                                    size = 24.dp,
                                                    seed = uid
                                                )
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = colors.primary,
                                                    maxLines = 1
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove $label",
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (filteredUsers.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.6f),
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = if (searchQuery.isBlank()) "No people loaded yet" else "No matching people",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (searchQuery.isBlank()) {
                                            "People from World appear here once synced."
                                        } else {
                                            "Try searching another name or @username."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                items(filteredUsers, key = { "pick_${it.uid.ifBlank { it.id }}" }, contentType = { "user_pick" }) { user ->
                                    val uid = user.uid.ifBlank { user.id }
                                    val isSelected = uid in selectedIds
                                    MemberSelectionRow(
                                        user = user,
                                        isOnline = uid in onlineUserIds,
                                        isSelected = isSelected,
                                        onToggle = {
                                            FeedbackManager.playUiTap()
                                            selectedIds = if (isSelected) {
                                                selectedIds - uid
                                            } else if (selectedIds.size < 49) {
                                                selectedIds + uid
                                            } else {
                                                selectedIds
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Step 1 Bottom Bar
                        Surface(
                            color = colors.canvas,
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .imePadding()
                            ) {
                                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    MorganPillButton(
                                        text = if (selectedUsers.isEmpty()) "Select at least 1 member" else "Next (${selectedUsers.size})",
                                        icon = if (selectedUsers.isNotEmpty()) Icons.AutoMirrored.Rounded.ArrowForward else null,
                                        enabled = selectedUsers.isNotEmpty(),
                                        onClick = {
                                            step = 1
                                            errorMessage = null
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("create_group_next_button")
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // STEP 2: Group Identity (Icon, Name, Description)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .imePadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Tappable 84dp Group Icon Picker
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clickable(enabled = !isCreating) {
                                        FeedbackManager.playUiTap()
                                        iconPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("create_group_icon_picker"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selectedIconUri != null) {
                                    AsyncImage(
                                        model = selectedIconUri,
                                        contentDescription = "Selected group icon",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(MorganSquircleShape)
                                    )
                                } else {
                                    MorganSquircleAvatar(
                                        name = groupName.ifBlank { "Group" },
                                        photoUrl = "",
                                        size = 84.dp,
                                        seed = groupName.ifBlank { "new_group" },
                                        isGroup = true
                                    )
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = colors.primary,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddAPhoto,
                                            contentDescription = "Choose group photo",
                                            tint = colors.onPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = if (selectedIconUri != null) "Tap to change group icon" else "Add group icon (optional)",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                        }

                        MorganTonalCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = colors.surface
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                MorganTonalTextField(
                                    value = groupName,
                                    onValueChange = {
                                        groupName = it.take(ChatSchemaConstants.MAX_GROUP_NAME_LENGTH)
                                        errorMessage = null
                                    },
                                    label = "Group name",
                                    placeholder = "e.g. Weekend Crew, Design Team",
                                    supportingText = "${groupName.length} / ${ChatSchemaConstants.MAX_GROUP_NAME_LENGTH}",
                                    enabled = !isCreating,
                                    singleLine = true,
                                    modifier = Modifier.testTag("create_group_name_input")
                                )

                                MorganTonalTextField(
                                    value = groupDescription,
                                    onValueChange = {
                                        groupDescription = it.take(ChatSchemaConstants.MAX_GROUP_DESCRIPTION_LENGTH)
                                        errorMessage = null
                                    },
                                    label = "Description (optional)",
                                    placeholder = "What is this group about?",
                                    supportingText = "${groupDescription.length} / ${ChatSchemaConstants.MAX_GROUP_DESCRIPTION_LENGTH}",
                                    enabled = !isCreating,
                                    singleLine = false,
                                    maxLines = 4,
                                    modifier = Modifier.testTag("create_group_description_input")
                                )
                            }
                        }

                        // Selected Members Preview Card
                        MorganTonalCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = colors.surface
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Members (${selectedUsers.size})",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Edit",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !isCreating) { step = 0 }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(selectedUsers, key = { "preview_${it.uid.ifBlank { it.id }}" }, contentType = { "preview_avatar" }) { member ->
                                        val uid = member.uid.ifBlank { member.id }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.width(56.dp)
                                        ) {
                                            MorganSquircleAvatar(
                                                name = member.displayName.ifBlank { member.username },
                                                photoUrl = member.photoURL,
                                                size = 44.dp,
                                                seed = uid
                                            )
                                            Text(
                                                text = member.displayName.substringBefore(" ").ifBlank { member.username },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.dangerContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.danger,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }

                        MorganPillButton(
                            text = if (isCreating) "Creating Group…" else "Create Group",
                            icon = Icons.Rounded.Groups,
                            isLoading = isCreating,
                            enabled = !isCreating && groupName.isNotBlank() && selectedUsers.isNotEmpty(),
                            onClick = {
                                errorMessage = null
                                onSubmitCreateGroup(
                                    groupName.trim(),
                                    groupDescription.trim(),
                                    selectedUsers,
                                    selectedIconUri
                                ) { err -> errorMessage = err }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_group_submit_button")
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MemberSelectionRow(
    user: UserProfile,
    isOnline: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val uid = user.uid.ifBlank { user.id }
    val displayName = user.displayName.ifBlank { user.username.ifBlank { "Morgan User" } }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("member_select_row_$uid"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MorganSquircleAvatar(
            name = displayName,
            photoUrl = user.photoURL,
            size = 46.dp,
            seed = uid,
            isOnline = isOnline
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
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
        Surface(
            shape = CircleShape,
            color = if (isSelected) colors.primary else colors.surfaceElevated,
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
