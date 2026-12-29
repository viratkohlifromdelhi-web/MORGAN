package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.RemoveModerator
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.data.feedback.FeedbackEventKind
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganTonalCard
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding

private data class GroupMemberEntry(
    val uid: String,
    val displayName: String,
    val username: String,
    val photoUrl: String,
    val isSelf: Boolean,
    val isAdmin: Boolean,
    val isCreator: Boolean,
    val isOnline: Boolean,
    val resolvedProfile: UserProfile?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    chat: ChatRoom,
    currentUserId: String,
    isSuperAdmin: Boolean,
    allUsers: List<UserProfile>,
    deletedUserIds: Set<String>,
    onlineUserIds: Set<String>,
    isUploadingIcon: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onOpenPhotoLightbox: (String) -> Unit,
    onUploadGroupIcon: (Uri) -> Unit,
    onRemoveGroupIcon: () -> Unit,
    onUpdateGroupInfo: (name: String, description: String) -> Unit,
    onUpdatePermission: (
        onlyAdminsCanSend: Boolean?,
        onlyAdminsCanEditInfo: Boolean?,
        onlyAdminsCanAddMembers: Boolean?
    ) -> Unit,
    onAddMembers: (List<UserProfile>) -> Unit,
    onRemoveMember: (uid: String, displayName: String) -> Unit,
    onMakeAdmin: (uid: String, displayName: String) -> Unit,
    onDismissAdmin: (uid: String, displayName: String) -> Unit,
    onMessageMember: (UserProfile) -> Unit,
    onViewMemberProfile: (UserProfile) -> Unit,
    onStartGroupVoiceCall: () -> Unit,
    onToggleMute: () -> Unit,
    onSearchInChat: () -> Unit,
    onExitGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val isAdmin = chat.isGroupAdmin(currentUserId) || isSuperAdmin
    val canEditInfo = chat.canEditGroupInfo(currentUserId, isSuperAdmin)
    val canAddMembers = chat.canAddMembers(currentUserId, isSuperAdmin)
    val isMuted = chat.isMutedBy(currentUserId)
    val groupTitle = chat.displayTitle(currentUserId)

    var memberSearchQuery by remember(chat.id) { mutableStateOf("") }
    var isEditInfoOpen by remember { mutableStateOf(false) }
    var isIconOptionsOpen by remember { mutableStateOf(false) }
    var isAddMembersOpen by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<GroupMemberEntry?>(null) }
    var confirmRemoveMember by remember { mutableStateOf<GroupMemberEntry?>(null) }
    var confirmExitGroup by remember { mutableStateOf(false) }
    var confirmDeleteGroup by remember { mutableStateOf(false) }

    BackHandler(enabled = LocalWarmOverlayActive.current) {
        onBack()
    }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadGroupIcon(uri)
    }

    val usersByUid = remember(allUsers) {
        allUsers.associateBy { it.uid.ifBlank { it.id } }
    }

    // Sorted: You -> Admins (Creator first) -> Remaining alphabetically
    val sortedMembers = remember(chat.participantIds, chat.participantInfo, chat.adminIds, chat.createdBy, usersByUid, onlineUserIds, currentUserId) {
        chat.participantIds
            .distinct()
            .filter { it.isNotBlank() }
            .map { uid ->
                val info = chat.participantInfo[uid]
                val profile = usersByUid[uid]
                val name = info?.displayName?.takeIf { it.isNotBlank() }
                    ?: profile?.displayName?.takeIf { it.isNotBlank() }
                    ?: info?.username?.takeIf { it.isNotBlank() }
                    ?: profile?.username?.takeIf { it.isNotBlank() }
                    ?: "Member"
                val uname = info?.username?.takeIf { it.isNotBlank() }
                    ?: profile?.username.orEmpty()
                val photo = info?.photoURL?.takeIf { it.isNotBlank() }
                    ?: profile?.photoURL.orEmpty()
                GroupMemberEntry(
                    uid = uid,
                    displayName = name,
                    username = uname,
                    photoUrl = photo,
                    isSelf = uid == currentUserId,
                    isAdmin = chat.isGroupAdmin(uid),
                    isCreator = chat.isCreator(uid),
                    isOnline = uid in onlineUserIds,
                    resolvedProfile = profile ?: UserProfile(
                        id = uid,
                        uid = uid,
                        username = uname,
                        displayName = name,
                        photoURL = photo
                    )
                )
            }
            .sortedWith(
                compareByDescending<GroupMemberEntry> { it.isSelf }
                    .thenByDescending { it.isCreator }
                    .thenByDescending { it.isAdmin }
                    .thenBy { it.displayName.lowercase() }
            )
    }

    val filteredMembers = remember(sortedMembers, memberSearchQuery) {
        val q = memberSearchQuery.trim().lowercase()
        if (q.isEmpty()) sortedMembers
        else sortedMembers.filter { m ->
            m.displayName.lowercase().contains(q) || m.username.lowercase().contains(q)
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
                    .safeCutoutTopPadding(extraTop = 4.dp)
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
                            FeedbackManager.playUiClose()
                            onBack()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("group_info_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Group Info",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = DisplayFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (canEditInfo) {
                        IconButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                isEditInfoOpen = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("group_info_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit group name and description",
                                tint = colors.primary
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Hero Header Card (Avatar, Name, Count, Description, Quick Actions)
                item(key = "group_header_card") {
                    MorganTonalCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = colors.surface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(102.dp)
                                    .clickable(enabled = !isUploadingIcon) {
                                        FeedbackManager.playUiTap()
                                        if (canEditInfo || chat.groupIconUrl.isNotBlank()) {
                                            isIconOptionsOpen = true
                                        }
                                    }
                                    .testTag("group_info_avatar_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                MorganSquircleAvatar(
                                    name = groupTitle,
                                    photoUrl = chat.groupIconUrl,
                                    size = 96.dp,
                                    seed = chat.id,
                                    isGroup = true
                                )
                                if (isUploadingIcon) {
                                    Box(
                                        modifier = Modifier
                                            .size(96.dp)
                                            .clip(RoundedCornerShape(percent = 34))
                                            .background(Color.Black.copy(alpha = 0.48f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        com.example.ui.components.NothingMatrixLoader(sizeDp = 28.dp)
                                    }
                                } else if (canEditInfo) {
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
                                                contentDescription = "Change group photo",
                                                tint = colors.onPrimary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = groupTitle,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("group_info_title")
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "Group • ${sortedMembers.size} member${if (sortedMembers.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // Description Pill / Card
                            Surface(
                                onClick = {
                                    if (canEditInfo) {
                                        FeedbackManager.playUiTap()
                                        isEditInfoOpen = true
                                    }
                                },
                                enabled = canEditInfo,
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("group_info_description_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Description",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.primary
                                        )
                                        if (canEditInfo) {
                                            Text(
                                                text = "Edit",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                    Text(
                                        text = chat.groupDescription.ifBlank {
                                            if (canEditInfo) "Add a group description…" else "No description added."
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontStyle = if (chat.groupDescription.isBlank()) FontStyle.Italic else FontStyle.Normal
                                        ),
                                        color = if (chat.groupDescription.isBlank()) colors.textSecondary else colors.textPrimary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Quick Action Row: Voice | Add | Mute | Search
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GroupQuickActionTile(
                                    icon = Icons.Rounded.HeadsetMic,
                                    label = "Voice",
                                    tint = colors.secondary,
                                    onClick = onStartGroupVoiceCall,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("group_action_voice")
                                )
                                if (canAddMembers) {
                                    GroupQuickActionTile(
                                        icon = Icons.Rounded.GroupAdd,
                                        label = "Add",
                                        tint = colors.primary,
                                        onClick = { isAddMembersOpen = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("group_action_add")
                                    )
                                }
                                GroupQuickActionTile(
                                    icon = if (isMuted) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsActive,
                                    label = if (isMuted) "Unmute" else "Mute",
                                    tint = if (isMuted) colors.accentGold else colors.textPrimary,
                                    onClick = onToggleMute,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("group_action_mute")
                                )
                                GroupQuickActionTile(
                                    icon = Icons.Rounded.Search,
                                    label = "Search",
                                    tint = colors.textPrimary,
                                    onClick = onSearchInChat,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("group_action_search")
                                )
                            }
                        }
                    }
                }

                // 2. Group Permissions Card (Admins & Super Admins only)
                if (isAdmin) {
                    item(key = "group_permissions_card") {
                        MorganTonalCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = colors.surface
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Group Permissions",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                }
                                Text(
                                    text = "Control who can manage details, send messages, or invite members.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))

                                GroupPermissionToggleRow(
                                    title = "Only Admins can edit group info",
                                    subtitle = "Name, icon, description, and pinned messages",
                                    checked = chat.onlyAdminsCanEditInfo,
                                    onCheckedChange = { checked ->
                                        onUpdatePermission(null, checked, null)
                                    },
                                    testTag = "perm_edit_info_switch"
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                                GroupPermissionToggleRow(
                                    title = "Only Admins can send messages",
                                    subtitle = "Turns this group into an announcement channel",
                                    checked = chat.onlyAdminsCanSend,
                                    onCheckedChange = { checked ->
                                        onUpdatePermission(checked, null, null)
                                    },
                                    testTag = "perm_send_messages_switch"
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                                GroupPermissionToggleRow(
                                    title = "Only Admins can add members",
                                    subtitle = "Restricts who can add new people to this group",
                                    checked = chat.onlyAdminsCanAddMembers,
                                    onCheckedChange = { checked ->
                                        onUpdatePermission(null, null, checked)
                                    },
                                    testTag = "perm_add_members_switch"
                                )
                            }
                        }
                    }
                }

                // 3. Members Card (Search + Add Members row + Sorted Member List)
                item(key = "group_members_card") {
                    MorganTonalCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = colors.surface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp)
                        ) {
                            Text(
                                text = "${sortedMembers.size} Member${if (sortedMembers.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            if (sortedMembers.size >= 4) {
                                MorganTonalTextField(
                                    value = memberSearchQuery,
                                    onValueChange = { memberSearchQuery = it.take(40) },
                                    placeholder = "Search members",
                                    leadingIcon = Icons.Rounded.Search,
                                    trailingContent = if (memberSearchQuery.isNotEmpty()) {
                                        {
                                            IconButton(
                                                onClick = { memberSearchQuery = "" },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear",
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    } else null,
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .testTag("group_member_search")
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            if (canAddMembers) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            FeedbackManager.playUiTap()
                                            isAddMembersOpen = true
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .testTag("group_add_members_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(percent = 34),
                                        color = colors.primaryContainer,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.GroupAdd,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Add members",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = colors.primary
                                    )
                                }
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = colors.hairline,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }

                            filteredMembers.forEachIndexed { index, member ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !member.isSelf) {
                                            FeedbackManager.playUiTap()
                                            selectedMember = member
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .testTag("group_member_row_${member.uid}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    MorganSquircleAvatar(
                                        name = member.displayName,
                                        photoUrl = member.photoUrl,
                                        size = 44.dp,
                                        seed = member.uid,
                                        isOnline = member.isOnline
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = if (member.isSelf) "You" else member.displayName,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 15.sp
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (member.isCreator) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colors.accentGold.copy(alpha = 0.2f)
                                                ) {
                                                    Text(
                                                        text = "Creator",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = colors.accentGold,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (member.isAdmin) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colors.primaryContainer
                                                ) {
                                                    Text(
                                                        text = "Admin",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = colors.primary,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (member.username.isNotBlank()) {
                                            Text(
                                                text = "@${member.username}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (index < filteredMembers.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = colors.hairline,
                                        modifier = Modifier.padding(start = 72.dp, end = 16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Bottom Danger Card (Exit Group & Admin-only Delete Group)
                item(key = "group_danger_card") {
                    MorganTonalCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        containerColor = colors.surface
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isBusy) {
                                        FeedbackManager.playUiTap()
                                        confirmExitGroup = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 15.dp)
                                    .testTag("group_exit_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                                    contentDescription = null,
                                    tint = colors.danger,
                                    modifier = Modifier.size(21.dp)
                                )
                                Text(
                                    text = "Exit Group",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    ),
                                    color = colors.danger
                                )
                            }

                            if (isAdmin) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = colors.hairline,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isBusy) {
                                            FeedbackManager.playUiTap()
                                            confirmDeleteGroup = true
                                        }
                                        .padding(horizontal = 16.dp, vertical = 15.dp)
                                        .testTag("group_delete_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteForever,
                                        contentDescription = null,
                                        tint = colors.danger,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Delete Group",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp
                                            ),
                                            color = colors.danger
                                        )
                                        Text(
                                            text = "Closes this group for all members",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Icon Options Sheet
    if (isIconOptionsOpen) {
        ModalBottomSheet(
            onDismissRequest = { isIconOptionsOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
            ) {
                val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
                if (chat.groupIconUrl.isNotBlank()) {
                    ListItem(
                        headlineContent = { Text("View group icon", color = colors.textPrimary) },
                        leadingContent = {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.textPrimary)
                        },
                        colors = itemColors,
                        modifier = Modifier.clickable {
                            isIconOptionsOpen = false
                            onOpenPhotoLightbox(chat.groupIconUrl)
                        }
                    )
                }
                if (canEditInfo) {
                    ListItem(
                        headlineContent = { Text("Change group icon", color = colors.textPrimary) },
                        leadingContent = {
                            Icon(Icons.Rounded.AddAPhoto, contentDescription = null, tint = colors.primary)
                        },
                        colors = itemColors,
                        modifier = Modifier.clickable {
                            isIconOptionsOpen = false
                            iconPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    if (chat.groupIconUrl.isNotBlank()) {
                        ListItem(
                            headlineContent = { Text("Remove group icon", color = colors.danger) },
                            leadingContent = {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.danger)
                            },
                            colors = itemColors,
                            modifier = Modifier.clickable {
                                isIconOptionsOpen = false
                                onRemoveGroupIcon()
                            }
                        )
                    }
                }
            }
        }
    }

    // Edit Name & Description Dialog
    if (isEditInfoOpen) {
        var nameInput by remember(chat.groupName) { mutableStateOf(chat.groupName.orEmpty()) }
        var descInput by remember(chat.groupDescription) { mutableStateOf(chat.groupDescription) }
        AlertDialog(
            onDismissRequest = { isEditInfoOpen = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.surface,
            title = {
                Text(
                    text = "Edit Group Info",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MorganTonalTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(ChatSchemaConstants.MAX_GROUP_NAME_LENGTH) },
                        label = "Group name",
                        placeholder = "Enter group name",
                        supportingText = "${nameInput.length} / ${ChatSchemaConstants.MAX_GROUP_NAME_LENGTH}",
                        singleLine = true,
                        modifier = Modifier.testTag("edit_group_name_input")
                    )
                    MorganTonalTextField(
                        value = descInput,
                        onValueChange = { descInput = it.take(ChatSchemaConstants.MAX_GROUP_DESCRIPTION_LENGTH) },
                        label = "Description",
                        placeholder = "What is this group about?",
                        supportingText = "${descInput.length} / ${ChatSchemaConstants.MAX_GROUP_DESCRIPTION_LENGTH}",
                        singleLine = false,
                        maxLines = 4,
                        modifier = Modifier.testTag("edit_group_desc_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nameInput.isNotBlank() && !isBusy,
                    onClick = {
                        isEditInfoOpen = false
                        onUpdateGroupInfo(nameInput.trim(), descInput.trim())
                    },
                    modifier = Modifier.testTag("edit_group_save_button")
                ) {
                    Text("Save", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { isEditInfoOpen = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Add Members Bottom Sheet
    if (isAddMembersOpen) {
        AddGroupMembersSheet(
            existingMemberIds = chat.participantIds.toSet(),
            allUsers = allUsers,
            deletedUserIds = deletedUserIds,
            onlineUserIds = onlineUserIds,
            isBusy = isBusy,
            onDismiss = { isAddMembersOpen = false },
            onConfirmAdd = { picked ->
                isAddMembersOpen = false
                onAddMembers(picked)
            }
        )
    }

    // Member Action Sheet
    selectedMember?.let { member ->
        ModalBottomSheet(
            onDismissRequest = { selectedMember = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
            val canModerateTarget = isAdmin && !member.isSelf && (!member.isCreator || isSuperAdmin)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MorganSquircleAvatar(
                        name = member.displayName,
                        photoUrl = member.photoUrl,
                        size = 46.dp,
                        seed = member.uid,
                        isOnline = member.isOnline
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = member.displayName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        if (member.username.isNotBlank()) {
                            Text(
                                text = "@${member.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

                ListItem(
                    headlineContent = { Text("Message ${member.displayName}", color = colors.textPrimary) },
                    leadingContent = {
                        Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, tint = colors.primary)
                    },
                    colors = itemColors,
                    modifier = Modifier
                        .clickable {
                            val profile = member.resolvedProfile
                            selectedMember = null
                            if (profile != null) onMessageMember(profile)
                        }
                        .testTag("member_action_message")
                )

                ListItem(
                    headlineContent = { Text("View Profile", color = colors.textPrimary) },
                    leadingContent = {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.textPrimary)
                    },
                    colors = itemColors,
                    modifier = Modifier
                        .clickable {
                            val profile = member.resolvedProfile
                            selectedMember = null
                            if (profile != null) onViewMemberProfile(profile)
                        }
                        .testTag("member_action_profile")
                )

                if (isAdmin && !member.isSelf) {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                    if (!member.isAdmin) {
                        ListItem(
                            headlineContent = { Text("Make Group Admin", color = colors.textPrimary) },
                            leadingContent = {
                                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = colors.secondary)
                            },
                            colors = itemColors,
                            modifier = Modifier
                                .clickable {
                                    selectedMember = null
                                    onMakeAdmin(member.uid, member.displayName)
                                }
                                .testTag("member_action_make_admin")
                        )
                    } else if (canModerateTarget) {
                        ListItem(
                            headlineContent = { Text("Dismiss as Admin", color = colors.textPrimary) },
                            leadingContent = {
                                Icon(Icons.Rounded.RemoveModerator, contentDescription = null, tint = colors.accentGold)
                            },
                            colors = itemColors,
                            modifier = Modifier
                                .clickable {
                                    selectedMember = null
                                    onDismissAdmin(member.uid, member.displayName)
                                }
                                .testTag("member_action_dismiss_admin")
                        )
                    }

                    if (canModerateTarget) {
                        ListItem(
                            headlineContent = { Text("Remove from Group", color = colors.danger) },
                            leadingContent = {
                                Icon(Icons.Rounded.PersonRemove, contentDescription = null, tint = colors.danger)
                            },
                            colors = itemColors,
                            modifier = Modifier
                                .clickable {
                                    selectedMember = null
                                    confirmRemoveMember = member
                                }
                                .testTag("member_action_remove")
                        )
                    } else if (member.isCreator) {
                        Text(
                            text = "The group creator cannot be dismissed or removed.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    // Confirm Remove Member Dialog
    confirmRemoveMember?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmRemoveMember = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.surface,
            title = {
                Text(
                    "Remove ${target.displayName}?",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "${target.displayName} will be removed from $groupTitle and won't receive new messages.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemoveMember = null
                        FeedbackManager.dispatchUi(FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM)
                        onRemoveMember(target.uid, target.displayName)
                    }
                ) {
                    Text("Remove", color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveMember = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Confirm Exit Group Dialog
    if (confirmExitGroup) {
        AlertDialog(
            onDismissRequest = { confirmExitGroup = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.surface,
            title = {
                Text(
                    "Exit $groupTitle?",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            },
            text = {
                val extraNote = if (chat.isGroupAdmin(currentUserId) && chat.adminIds.size <= 1 && chat.participantIds.size > 1) {
                    " Another member will automatically become group admin."
                } else {
                    ""
                }
                Text(
                    text = "You will no longer receive messages from this group.$extraNote",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmExitGroup = false
                        FeedbackManager.dispatchUi(FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM)
                        onExitGroup()
                    }
                ) {
                    Text("Exit", color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmExitGroup = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Confirm Delete Group Dialog
    if (confirmDeleteGroup) {
        AlertDialog(
            onDismissRequest = { confirmDeleteGroup = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.surface,
            title = {
                Text(
                    "Delete $groupTitle?",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "This permanently closes the group for everyone and removes it from all chat lists.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteGroup = false
                        FeedbackManager.dispatchUi(FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM)
                        onDeleteGroup()
                    }
                ) {
                    Text("Delete Group", color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteGroup = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun GroupQuickActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Surface(
        onClick = {
            FeedbackManager.playUiTap()
            onClick()
        },
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GroupPermissionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
        com.example.ui.components.NothingToggleSwitch(
            checked = checked,
            useRedAccent = colors.isNothing,
            onCheckedChange = { newValue ->
                if (newValue != checked) {
                    if (newValue) FeedbackManager.playUiSelect() else FeedbackManager.playUiClose()
                }
                onCheckedChange(newValue)
            },
            modifier = Modifier.testTag(testTag)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddGroupMembersSheet(
    existingMemberIds: Set<String>,
    allUsers: List<UserProfile>,
    deletedUserIds: Set<String>,
    onlineUserIds: Set<String>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmAdd: (List<UserProfile>) -> Unit
) {
    val colors = MorganTheme.colors
    var query by remember { mutableStateOf("") }
    var pickedIds by remember { mutableStateOf<List<String>>(emptyList()) }

    val candidates = remember(allUsers, existingMemberIds, deletedUserIds) {
        allUsers
            .filter { u ->
                val uid = u.uid.ifBlank { u.id }
                uid.isNotBlank() &&
                    uid !in existingMemberIds &&
                    uid != ChatSchemaConstants.DEMO_ARIA_UID &&
                    uid !in deletedUserIds &&
                    !u.hiddenFromWorld
            }
            .distinctBy { it.uid.ifBlank { it.id } }
            .sortedBy { it.displayName.ifBlank { it.username }.lowercase() }
    }

    val filtered = remember(candidates, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) candidates
        else candidates.filter { u ->
            u.displayName.lowercase().contains(q) || u.username.lowercase().contains(q)
        }
    }

    val selectedUsers = remember(candidates, pickedIds) {
        val byId = candidates.associateBy { it.uid.ifBlank { it.id } }
        pickedIds.mapNotNull { byId[it] }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add Members",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                }
            }

            MorganTonalTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                placeholder = "Search people to add",
                leadingIcon = Icons.Rounded.Search,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (candidates.isEmpty()) "Everyone is already in this group." else "No matching people.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                ) {
                    items(filtered, key = { "add_${it.uid.ifBlank { it.id }}" }, contentType = { "add_member_row" }) { user ->
                        val uid = user.uid.ifBlank { user.id }
                        val selected = uid in pickedIds
                        MemberSelectionRow(
                            user = user,
                            isOnline = uid in onlineUserIds,
                            isSelected = selected,
                            onToggle = {
                                if (selected) FeedbackManager.playUiClose() else FeedbackManager.playUiSelect()
                                pickedIds = if (selected) pickedIds - uid else pickedIds + uid
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                MorganPillButton(
                    text = if (selectedUsers.isEmpty()) "Select members" else "Add (${selectedUsers.size})",
                    icon = Icons.Rounded.GroupAdd,
                    isLoading = isBusy,
                    enabled = !isBusy && selectedUsers.isNotEmpty(),
                    onClick = { onConfirmAdd(selectedUsers) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_add_members_button")
                )
            }
        }
    }
}
