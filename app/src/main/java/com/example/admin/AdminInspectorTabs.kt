package com.example.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ActivityLogEntry
import com.example.data.AppAuditLogger
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.UserProfile
import com.example.ludo.LudoDiceEngineConfig
import com.example.ludo.LudoDiceEngineMode
import com.example.ludo.LudoRoomStatus
import com.example.ludo.LudoSeat
import com.example.ui.components.MorganAvatar
import com.example.ui.components.MorganTonalTextField
import com.example.ui.theme.AdminGoldAccent
import com.example.ui.theme.MorganCard
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.MorganThemeDefaults
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val EXACT_TIMESTAMP_FORMAT: SimpleDateFormat
    get() = SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault())

private val SHORT_LOG_TIMESTAMP_FORMAT: SimpleDateFormat
    get() = SimpleDateFormat("dd MMM, hh:mm:ss a", Locale.getDefault())

// =========================================================================
// TAB 1: USERS & DETAILS
// =========================================================================

@Composable
internal fun AdminUsersDataTab(
    users: List<UserProfile>,
    onlineUserIds: Set<String>,
    credentialsByUid: Map<String, AdminUserCredentialsRecord>,
    credentialsError: String?,
    isLoading: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    searchQuery: String,
    togglingWorldUid: String?,
    deletingUserUid: String?,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onInspectUser: (UserProfile) -> Unit,
    onToggleHiddenFromWorld: (UserProfile) -> Unit,
    onDeleteUser: (UserProfile) -> Unit,
    onSpectateUserChats: (UserProfile) -> Unit,
    onRefreshUserCredentials: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val chatColors = MorganThemeDefaults.chatColors
    val colors = MorganTheme.colors
    var expandedUserUid by remember { mutableStateOf<String?>(null) }
    var pendingDeleteUser by remember { mutableStateOf<UserProfile?>(null) }

    val filtered = remember(users, searchQuery) {
        val q = searchQuery.trim().lowercase().removePrefix("@")
        if (q.isEmpty()) users
        else users.filter { u ->
            u.username.lowercase().contains(q) ||
                u.displayName.lowercase().contains(q) ||
                u.city.lowercase().contains(q) ||
                u.contactEmail.lowercase().contains(q) ||
                u.phoneNumber.lowercase().contains(q) ||
                u.uid.lowercase().contains(q)
        }
    }
    val onlineCount = remember(users, onlineUserIds) {
        users.count { it.uid in onlineUserIds }
    }

    Column(modifier = modifier.padding(horizontal = MorganSpacing.md)) {
        // Summary strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = colors.surfaceElevated
            ) {
                Text(
                    text = "Live: ${users.size} users",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = colors.secondaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                        text = "$onlineCount online now",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.secondary
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MorganTonalTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = "Search @userId, name, email, city…",
                leadingIcon = Icons.Rounded.Search,
                trailingContent = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_users_search")
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh users", tint = colors.textPrimary)
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            AdminDiagnosticErrorCard(
                pathLabel = "Firestore: users",
                message = errorMessage,
                onCopied = { onCopyFeedback("Error copied to clipboard") }
            )
        }
        if (!credentialsError.isNullOrBlank()) {
            AdminDiagnosticErrorCard(
                pathLabel = "Firestore: users/{uid}/private/credentials",
                message = credentialsError,
                onCopied = { onCopyFeedback("Error copied to clipboard") }
            )
        }

        if (isLoading && users.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = if (searchQuery.isBlank()) "No users found in Firestore." else "No users match \"$searchQuery\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.uid }) { user ->
                    val name = user.displayName.ifBlank { user.username.ifBlank { "Morgan User" } }
                    val isOnline = user.uid in onlineUserIds
                    val isExpanded = expandedUserUid == user.uid
                    val creds = credentialsByUid[user.uid]
                    val isTargetSuperAdmin = SuperAdminIdentity.isSuperAdmin(user, firebaseUser = null)
                    val isTogglingThis = togglingWorldUid == user.uid
                    val isDeletingThis = deletingUserUid == user.uid

                    MorganCard(
                        onClick = {
                            if (isExpanded) {
                                expandedUserUid = null
                            } else {
                                expandedUserUid = user.uid
                                onRefreshUserCredentials(user.uid)
                            }
                        },
                        modifier = Modifier.testTag("admin_user_row_${user.uid}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box {
                                    MorganAvatar(
                                        name = name,
                                        photoUrl = user.photoURL,
                                        seed = user.uid,
                                        size = 44.dp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(if (isOnline) Color(0xFF22C55E) else Color.Gray.copy(alpha = 0.6f))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (user.isSuperAdmin || user.isAdmin) {
                                            Icon(
                                                imageVector = Icons.Rounded.VerifiedUser,
                                                contentDescription = "Admin",
                                                tint = AdminGoldAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = if (user.accountSetupCompleted) {
                                                colors.secondaryContainer
                                            } else {
                                                colors.accentGold.copy(alpha = 0.16f)
                                            }
                                        ) {
                                            Text(
                                                text = if (user.accountSetupCompleted) "Setup Done" else "Incomplete",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (user.accountSetupCompleted) colors.secondary else colors.accentGold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                        if (user.hiddenFromWorld) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.errorContainer
                                            ) {
                                                Text(
                                                    text = "Hidden",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${user.handleLabel} • ${ChatSchemaConstants.formatJoinedRelative(user.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Logins ${user.totalLogins} • Msgs ${user.totalMessagesSent} • Ludo ${user.ludoWins}/${user.ludoMatchesPlayed}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (isExpanded) "Collapse user details" else "Expand user details",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (isExpanded) {
                                HorizontalDivider(color = chatColors.hairlineBorder)

                                // Inline Credentials Box (Plain Text)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, AdminGoldAccent.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val plainPass = creds?.passwordPlainText.orEmpty()
                                        val confirmPass = creds?.confirmPasswordPlainText.orEmpty()
                                        val authEmail = creds?.authEmail?.takeIf { it.isNotBlank() }
                                            ?: user.authEmail.ifBlank { user.email }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Key,
                                                    contentDescription = null,
                                                    tint = AdminGoldAccent,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "CREDENTIALS BOX",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = AdminGoldAccent
                                                )
                                            }
                                            if (plainPass.isNotBlank()) {
                                                TextButton(
                                                    onClick = {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("Password", plainPass))
                                                        onCopyFeedback("Password copied for ${user.handleLabel}")
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.testTag("admin_inline_copy_pwd_${user.uid}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ContentCopy,
                                                        contentDescription = "Copy password",
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Copy", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                        if (!creds?.error.isNullOrBlank()) {
                                            Text(
                                                text = "Read error: ${creds?.error}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        Text(
                                            text = "Auth Email: ${authEmail.ifBlank { "—" }}\n" +
                                                "Password: ${plainPass.ifBlank { "Not synced yet — will capture on user's next sign-in" }}\n" +
                                                "Confirm: ${confirmPass.ifBlank { plainPass.ifBlank { "—" } }}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                // Inline Account Setup Details Box
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "ACCOUNT SETUP DETAILS",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Email: ${user.contactEmail.ifBlank { "—" }} • Phone: ${user.phoneNumber.ifBlank { "—" }}\n" +
                                                "DOB: ${user.dateOfBirth.ifBlank { "—" }} • Gender: ${user.gender.ifBlank { "—" }} • City: ${user.city.ifBlank { "—" }}\n" +
                                                "Bio: ${user.bio.ifBlank { "—" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                // Inline Action Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onInspectUser(user) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Full Profile", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onSpectateUserChats(user) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Spectate", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onToggleHiddenFromWorld(user) },
                                        enabled = !isTogglingThis && !isDeletingThis,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (user.hiddenFromWorld) Color(0xFF22C55E).copy(alpha = 0.6f)
                                            else MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (user.hiddenFromWorld) Icons.Rounded.Public else Icons.Rounded.VisibilityOff,
                                            contentDescription = null,
                                            tint = if (user.hiddenFromWorld) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (user.hiddenFromWorld) "Restore World" else "Remove World",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (user.hiddenFromWorld) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                                            maxLines = 1
                                        )
                                    }

                                    if (!isTargetSuperAdmin) {
                                        Button(
                                            onClick = { pendingDeleteUser = user },
                                            enabled = !isDeletingThis && !isTogglingThis,
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError
                                            ),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isDeletingThis) "Deleting…" else "Delete User",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (hasMore) {
                    item(key = "admin_users_load_more") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                                Text("Load More Users")
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteUser?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteUser = null },
            title = { Text("Permanently Delete User?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "This immediately kicks ${target.handleLabel} out of the app, removes their Firestore profile, credentials, and username reservation, and blocks future sign-ins."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteUser = null
                        onDeleteUser(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete Permanently", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteUser = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdminUserInspectionSheet(
    user: UserProfile,
    isOnline: Boolean,
    bundle: AdminUserInspection?,
    isLoading: Boolean,
    isTogglingWorldVisibility: Boolean = false,
    isDeletingUser: Boolean = false,
    onToggleHiddenFromWorld: (UserProfile) -> Unit = {},
    onDeleteUser: (UserProfile) -> Unit = {},
    onCopyFeedback: (String) -> Unit = {},
    onMessageUser: (UserProfile) -> Unit,
    onViewUserChats: (UserProfile) -> Unit,
    onViewUserLogs: (UserProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val exactFmt = remember { EXACT_TIMESTAMP_FORMAT }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!isDeletingUser) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = MorganSpacing.lg)
                .padding(bottom = MorganSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val profile = bundle?.profile ?: user
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box {
                    MorganAvatar(
                        name = profile.displayName.ifBlank { profile.username },
                        photoUrl = profile.photoURL,
                        seed = profile.uid,
                        size = 56.dp
                    )
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(if (isOnline) Color(0xFF22C55E) else Color.Gray)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.displayName.ifBlank { profile.username },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${profile.handleLabel} • ${if (isOnline) "Online now" else "Offline"} • UID ${profile.uid.take(12)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onMessageUser(profile) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_user_action_message")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Message", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onViewUserChats(profile) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_user_action_chats")
                ) {
                    Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Spectate", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onViewUserLogs(profile) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_user_action_logs")
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Logs", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // World Directory Visibility Toggle (Remove from World / Restore to World)
            OutlinedButton(
                onClick = { onToggleHiddenFromWorld(profile) },
                enabled = !isTogglingWorldVisibility && !isDeletingUser,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (profile.hiddenFromWorld) Color(0xFF22C55E).copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_user_toggle_world_visibility")
            ) {
                if (isTogglingWorldVisibility) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = if (profile.hiddenFromWorld) Icons.Rounded.Public else Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = if (profile.hiddenFromWorld) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (profile.hiddenFromWorld) "Restore to World Directory" else "Remove from World Directory",
                    color = if (profile.hiddenFromWorld) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }

            // Red "Delete User" button (hidden/disabled for Super Admin accounts)
            val isTargetSuperAdmin = SuperAdminIdentity.isSuperAdmin(profile, firebaseUser = null)
            if (!isTargetSuperAdmin) {
                Button(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isDeletingUser && !isTogglingWorldVisibility,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_user_delete_button")
                ) {
                    if (isDeletingUser) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Deleting User...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete User", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val priv = bundle?.privateDetails
                val creds = bundle?.credentialsMeta.orEmpty()
                val plainPass = creds["passwordPlainText"].orEmpty()
                val confirmPass = creds["confirmPasswordPlainText"].orEmpty()
                val authEmail = creds["authEmail"]
                    ?.takeIf { it.isNotBlank() }
                    ?: profile.authEmail.ifBlank { profile.email }

                // Plain-Text Credentials Record Card with Copy button
                MorganCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CREDENTIALS (PLAIN TEXT)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = AdminGoldAccent
                            )
                            if (plainPass.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Password", plainPass))
                                        onCopyFeedback("Password copied")
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("admin_copy_password_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy password",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (!bundle?.credentialsError.isNullOrBlank()) {
                            Text(
                                text = "Read error: ${bundle?.credentialsError}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            text = "Username: ${profile.username.ifBlank { creds["username"].orEmpty().ifBlank { "—" } }}\n" +
                                "Auth Email: ${authEmail.ifBlank { "—" }}\n" +
                                "Password: ${plainPass.ifBlank { "Not synced yet — will capture on user's next sign-in" }}\n" +
                                "Confirm Password: ${confirmPass.ifBlank { plainPass.ifBlank { "—" } }}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Set Up Account & Device Details Card
                val contactEmail = profile.contactEmail.ifBlank { priv?.gmail.orEmpty() }
                val phone = profile.phoneNumber.ifBlank { priv?.phoneNumber.orEmpty() }
                val dob = profile.dateOfBirth.ifBlank { priv?.dateOfBirth.orEmpty() }
                val gender = profile.gender.ifBlank { priv?.gender.orEmpty() }
                val city = profile.city.ifBlank { priv?.city.orEmpty() }

                MorganCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "SET UP ACCOUNT & DEVICE DETAILS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminGoldAccent
                        )
                        Text(
                            text = "Account Setup: ${if (profile.accountSetupCompleted) "Completed" else "Incomplete"}\n" +
                                "World Visibility: ${if (profile.hiddenFromWorld) "Hidden from World" else "Visible in World"}\n" +
                                "Email: ${contactEmail.ifBlank { "—" }}\n" +
                                "Phone: ${phone.ifBlank { "—" }}\n" +
                                "Date of Birth: ${dob.ifBlank { "—" }} • Gender: ${gender.ifBlank { "—" }}\n" +
                                "City: ${city.ifBlank { "—" }}\n" +
                                "Bio: ${profile.bio.ifBlank { "—" }}\n" +
                                "Device: ${priv?.deviceManufacturer.orEmpty()} ${priv?.deviceModel.orEmpty()} • Android ${priv?.androidVersion.orEmpty()} (SDK ${priv?.sdkInt ?: 0})\n" +
                                "Locale/TZ: ${priv?.locale.orEmpty()} • ${priv?.timeZone.orEmpty()} • App v${priv?.appVersion.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                MorganCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ACTIVITY FOOTPRINTS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminGoldAccent
                        )
                        val createdStr = profile.createdAt?.toDate()?.let { exactFmt.format(it) } ?: "—"
                        val lastSeenStr = profile.lastSeen?.toDate()?.let { exactFmt.format(it) } ?: "—"
                        Text(
                            text = "Joined: $createdStr\n" +
                                "Last Active: $lastSeenStr (${profile.lastScreen.ifBlank { "—" }})\n" +
                                "Logins: ${profile.totalLogins} • Messages: ${profile.totalMessagesSent} • Media: ${profile.totalMediaUploaded}\n" +
                                "Chats Started: ${profile.totalChatsStarted} • Ludo: ${profile.ludoWins}W / ${profile.ludoMatchesPlayed}P",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                val sessions = bundle?.sessions.orEmpty()
                MorganCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "LOGIN HISTORY (${sessions.size} SESSIONS)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminGoldAccent
                        )
                        if (sessions.isEmpty()) {
                            Text(
                                text = "No session timestamps logged yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            sessions.take(15).forEach { s ->
                                val whenStr = s.loggedInAt?.toDate()?.let { exactFmt.format(it) } ?: "—"
                                Text(
                                    text = "• $whenStr — ${s.loginMethod} • ${s.deviceModel} (Android ${s.androidVersion}) • ${s.timeZone}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                val recentLogs = bundle?.recentLogs.orEmpty()
                if (recentLogs.isNotEmpty()) {
                    Text(
                        text = "RECENT USER LOGS (${recentLogs.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    recentLogs.take(10).forEach { log ->
                        val whenStr = (log.timestamp?.toDate() ?: Date(log.clientTimeMs)).let { exactFmt.format(it) }
                        Text(
                            text = "• [$whenStr] ${log.eventType} (${log.screen}) ${if (log.payload.isNotEmpty()) log.payload.toString() else ""}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        val targetProfile = bundle?.profile ?: user
        AlertDialog(
            onDismissRequest = { if (!isDeletingUser) showDeleteConfirm = false },
            title = {
                Text(
                    text = "Permanently Delete User?",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "This will immediately kick ${targetProfile.handleLabel} out of the app, delete their profile, credentials, and username reservation, and block future logins. This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteUser(targetProfile)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("admin_user_delete_confirm_button")
                ) {
                    Text("Delete Permanently", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// =========================================================================
// TAB 2: ALL CHATS INSPECTOR (READ-ONLY)
// =========================================================================

@Composable
internal fun AdminAllChatsTab(
    chats: List<ChatRoom>,
    isLoading: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    searchQuery: String,
    typeFilter: String,
    userFilterLabel: String?,
    onSearchChange: (String) -> Unit,
    onSelectTypeFilter: (String) -> Unit,
    onClearUserFilter: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenChatInspector: (ChatRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    val exactFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    val filtered = remember(chats, searchQuery, typeFilter) {
        val q = searchQuery.trim().lowercase().removePrefix("@")
        chats.filter { room ->
            val matchesType = when (typeFilter) {
                "DM" -> !room.isGroup
                "GROUP" -> room.isGroup
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                (room.groupName?.lowercase()?.contains(q) == true) ||
                room.lastMessageText.lowercase().contains(q) ||
                room.id.lowercase().contains(q) ||
                room.participantInfo.values.any { info ->
                    info.username.lowercase().contains(q) || info.displayName.lowercase().contains(q)
                }
            matchesType && matchesQuery
        }
    }

    Column(modifier = modifier.padding(horizontal = MorganSpacing.md)) {
        if (!userFilterLabel.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = AdminGoldAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, AdminGoldAccent.copy(alpha = 0.5f)),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Filtered to user: $userFilterLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = AdminGoldAccent
                    )
                    IconButton(onClick = onClearUserFilter, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear filter", tint = AdminGoldAccent, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MorganTonalTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = "Search participant, group, or text…",
                leadingIcon = Icons.Rounded.Search,
                trailingContent = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_chats_search")
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh chats")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ALL" to "All (${chats.size})", "DM" to "DMs", "GROUP" to "Groups").forEach { (key, label) ->
                MorganFilterChip(
                    label = label,
                    selected = typeFilter == key,
                    onClick = { onSelectTypeFilter(key) }
                )
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            AdminDiagnosticErrorCard(
                pathLabel = "Firestore: chats",
                message = errorMessage
            )
        }

        if (isLoading && chats.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = "No conversations found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { room ->
                    val title = if (room.isGroup) {
                        room.groupName?.takeIf { it.isNotBlank() } ?: "Group (${room.participantIds.size})"
                    } else {
                        val names = room.participantInfo.values
                            .map { info ->
                                when {
                                    info.username.isNotBlank() -> "@${info.username}"
                                    info.displayName.isNotBlank() -> info.displayName
                                    else -> "User"
                                }
                            }
                            .distinct()
                        if (names.isNotEmpty()) names.joinToString(" ↔ ") else "DM (${room.id.take(8)})"
                    }
                    val lastTs = (room.lastMessageAt ?: room.createdAt)?.toDate()?.let { exactFmt.format(it) } ?: "—"

                    MorganCard(
                        onClick = { onOpenChatInspector(room) },
                        modifier = Modifier.testTag("admin_chat_row_${room.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (room.isGroup) AdminGoldAccent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (room.isGroup) Icons.Rounded.Group else Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = if (room.isGroup) AdminGoldAccent else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = lastTs,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = room.lastMessageText.ifBlank { "No messages yet" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${if (room.isGroup) "GROUP" else "DM"} • ${room.participantIds.size} members • Tap to inspect read-only",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AdminGoldAccent.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                if (hasMore && userFilterLabel.isNullOrBlank()) {
                    item(key = "admin_chats_load_more") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                                Text("Load More Chats")
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// TAB 3: ALL GAMES INSPECTOR (LIVE & FINISHED LUDO ROOMS)
// =========================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminAllGamesTab(
    rooms: List<AdminLudoRoomSummary>,
    isLoading: Boolean,
    errorMessage: String?,
    forcingCloseRoomCode: String?,
    diceEngineConfig: LudoDiceEngineConfig = LudoDiceEngineConfig(),
    isSavingDiceEngine: Boolean = false,
    diceEngineError: String? = null,
    onToggleDiceEngine: (Boolean) -> Unit = {},
    onSelectDiceEngineMode: (LudoDiceEngineMode) -> Unit = {},
    onOpenRoomInspector: (String) -> Unit,
    onForceCloseRoom: (String) -> Unit,
    snakesRooms: List<com.example.snakes.SnakesRoom> = emptyList(),
    snakesRoomsError: String? = null,
    forcingCloseSnakesRoomCode: String? = null,
    snakesDiceEngineConfig: com.example.snakes.SnakesDiceEngineConfig = com.example.snakes.SnakesDiceEngineConfig(),
    isSavingSnakesDiceEngine: Boolean = false,
    snakesDiceEngineError: String? = null,
    onToggleSnakesDiceEngine: (Boolean) -> Unit = {},
    onForceCloseSnakesRoom: (String) -> Unit = {},
    chessRooms: List<com.example.chess.ChessRoom> = emptyList(),
    chessRoomsError: String? = null,
    forcingCloseChessRoomCode: String? = null,
    onForceCloseChessRoom: (String) -> Unit = {},
    dotsRooms: List<com.example.dots.DotsRoom> = emptyList(),
    dotsRoomsError: String? = null,
    forcingCloseDotsRoomCode: String? = null,
    onForceCloseDotsRoom: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    var statusFilter by remember { mutableStateOf("ALL") }
    var confirmForceCloseCode by remember { mutableStateOf<String?>(null) }
    var confirmForceCloseSnakesCode by remember { mutableStateOf<String?>(null) }
    var confirmForceCloseChessCode by remember { mutableStateOf<String?>(null) }
    var confirmForceCloseDotsCode by remember { mutableStateOf<String?>(null) }

    val liveRooms = remember(rooms) { rooms.filter { it.isLiveNow() } }
    val staleOrClosedRooms = remember(rooms) { rooms.filterNot { it.isLiveNow() } }

    val showLiveSection = statusFilter == "ALL" || statusFilter == "LIVE"
    val showClosedSection = statusFilter == "ALL" || statusFilter == "CLOSED_STALE"

    LazyColumn(
        modifier = modifier.padding(horizontal = MorganSpacing.md),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "admin_ludo_dice_engine_card") {
            AdminLudoDiceEngineCard(
                config = diceEngineConfig,
                isSaving = isSavingDiceEngine,
                errorMessage = diceEngineError,
                timeFmt = timeFmt,
                onToggleEnabled = onToggleDiceEngine,
                onSelectMode = onSelectDiceEngineMode
            )
        }

        item(key = "admin_snakes_dice_engine_card") {
            AdminSnakesDiceEngineCard(
                config = snakesDiceEngineConfig,
                isSaving = isSavingSnakesDiceEngine,
                errorMessage = snakesDiceEngineError,
                timeFmt = timeFmt,
                onToggleEnabled = onToggleSnakesDiceEngine
            )
        }

        item(key = "admin_ludo_status_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All (${rooms.size})",
                    "LIVE" to "Live Now (${liveRooms.size})",
                    "CLOSED_STALE" to "Closed / Stale (${staleOrClosedRooms.size})"
                ).forEach { (key, label) ->
                    MorganFilterChip(
                        label = label,
                        selected = statusFilter == key,
                        onClick = { statusFilter = key }
                    )
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            item(key = "admin_ludo_rooms_error") {
                AdminDiagnosticErrorCard(
                    pathLabel = "RTDB: ludoRooms",
                    message = errorMessage
                )
            }
        }

        if (isLoading && rooms.isEmpty()) {
            item(key = "admin_ludo_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (rooms.isEmpty()) {
            item(key = "admin_ludo_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Casino,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No Ludo rooms in Realtime Database right now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            if (showLiveSection) {
                    item(key = "section_live_ludo_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF22C55E))
                            )
                            Text(
                                text = "LIVE NOW (${liveRooms.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color(0xFF22C55E)
                            )
                        }
                    }

                    if (liveRooms.isEmpty()) {
                        item(key = "section_live_ludo_empty") {
                            Text(
                                text = "No active live Ludo rooms right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    } else {
                        items(liveRooms, key = { "live_${it.roomCode}" }) { room ->
                            AdminLudoRoomCard(
                                room = room,
                                isLive = true,
                                timeFmt = timeFmt,
                                isForcingClose = forcingCloseRoomCode == room.roomCode,
                                onOpenRoomInspector = { onOpenRoomInspector(room.roomCode) },
                                onRequestForceClose = { confirmForceCloseCode = room.roomCode }
                            )
                        }
                    }
                }

                if (showClosedSection) {
                    item(key = "section_closed_ludo_header") {
                        Text(
                            text = "CLOSED / STALE ROOMS (${staleOrClosedRooms.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = if (showLiveSection) 8.dp else 4.dp)
                        )
                    }

                    if (staleOrClosedRooms.isEmpty()) {
                        item(key = "section_closed_ludo_empty") {
                            Text(
                                text = "No closed or stale rooms.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    } else {
                        items(staleOrClosedRooms, key = { "closed_${it.roomCode}" }) { room ->
                            AdminLudoRoomCard(
                                room = room,
                                isLive = false,
                                timeFmt = timeFmt,
                                isForcingClose = forcingCloseRoomCode == room.roomCode,
                                onOpenRoomInspector = { onOpenRoomInspector(room.roomCode) },
                                onRequestForceClose = { confirmForceCloseCode = room.roomCode }
                            )
                        }
                    }
                }
            }

            // Snakes & Ladders Rooms Section (Live & Closed)
            item(key = "admin_snakes_rooms_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Text(
                        text = "🐍 SNAKES & LADDERS ROOMS (${snakesRooms.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color(0xFF34D399)
                    )
                }
            }

            if (!snakesRoomsError.isNullOrBlank()) {
                item(key = "admin_snakes_rooms_error") {
                    AdminDiagnosticErrorCard(
                        pathLabel = "RTDB: snakesRooms",
                        message = snakesRoomsError
                    )
                }
            }

            if (snakesRooms.isEmpty()) {
                item(key = "admin_snakes_rooms_empty") {
                    Text(
                        text = "No Snakes & Ladders rooms in Realtime Database right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            } else {
                items(snakesRooms, key = { "snakes_${it.meta.roomCode}" }) { sRoom ->
                    AdminSnakesRoomCard(
                        room = sRoom,
                        timeFmt = timeFmt,
                        isForcingClose = forcingCloseSnakesRoomCode == sRoom.meta.roomCode,
                        onRequestForceClose = { confirmForceCloseSnakesCode = sRoom.meta.roomCode }
                    )
                }
            }

            // Chess Rooms Section (Live & Closed)
            item(key = "admin_chess_rooms_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Text(
                        text = "♟️ CHESS ROOMS (${chessRooms.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color(0xFFE6B555)
                    )
                }
            }

            if (!chessRoomsError.isNullOrBlank()) {
                item(key = "admin_chess_rooms_error") {
                    AdminDiagnosticErrorCard(
                        pathLabel = "RTDB: chessRooms",
                        message = chessRoomsError
                    )
                }
            }

            if (chessRooms.isEmpty()) {
                item(key = "admin_chess_rooms_empty") {
                    Text(
                        text = "No Chess rooms in Realtime Database right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            } else {
                items(chessRooms, key = { "chess_${it.meta.roomCode}" }) { cRoom ->
                    AdminChessRoomCard(
                        room = cRoom,
                        timeFmt = timeFmt,
                        isForcingClose = forcingCloseChessRoomCode == cRoom.meta.roomCode,
                        onRequestForceClose = { confirmForceCloseChessCode = cRoom.meta.roomCode }
                    )
                }
            }

            // Dots & Boxes Rooms Section (Live & Closed)
            item(key = "admin_dots_rooms_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Text(
                        text = "✏️ DOTS & BOXES ROOMS (${dotsRooms.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color(0xFFE06B58)
                    )
                }
            }

            if (!dotsRoomsError.isNullOrBlank()) {
                item(key = "admin_dots_rooms_error") {
                    AdminDiagnosticErrorCard(
                        pathLabel = "RTDB: dotsRooms",
                        message = dotsRoomsError
                    )
                }
            }

            if (dotsRooms.isEmpty()) {
                item(key = "admin_dots_rooms_empty") {
                    Text(
                        text = "No Dots & Boxes rooms in Realtime Database right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            } else {
                items(dotsRooms, key = { "dots_${it.meta.roomCode}" }) { dRoom ->
                    AdminDotsRoomCard(
                        room = dRoom,
                        timeFmt = timeFmt,
                        isForcingClose = forcingCloseDotsRoomCode == dRoom.meta.roomCode,
                        onRequestForceClose = { confirmForceCloseDotsCode = dRoom.meta.roomCode }
                    )
                }
            }
        }

    confirmForceCloseCode?.let { targetCode ->
        AlertDialog(
            onDismissRequest = { confirmForceCloseCode = null },
            title = { Text("Force Close & Delete Room $targetCode?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text("This permanently deletes ludoRooms/$targetCode from Realtime Database and logs ADMIN_FORCE_CLOSE_ROOM.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmForceCloseCode = null
                        onForceCloseRoom(targetCode)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Force Close / Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForceCloseCode = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    confirmForceCloseSnakesCode?.let { targetCode ->
        AlertDialog(
            onDismissRequest = { confirmForceCloseSnakesCode = null },
            title = { Text("Delete Snakes Room #$targetCode?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text("This permanently deletes snakesRooms/$targetCode from Realtime Database and logs SNAKES_ROOM_CLOSED.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmForceCloseSnakesCode = null
                        onForceCloseSnakesRoom(targetCode)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Force Close / Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForceCloseSnakesCode = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    confirmForceCloseChessCode?.let { targetCode ->
        AlertDialog(
            onDismissRequest = { confirmForceCloseChessCode = null },
            title = { Text("Delete Chess Room #$targetCode?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text("This permanently deletes chessRooms/$targetCode from Realtime Database and logs ADMIN_FORCE_CLOSE_CHESS_ROOM.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmForceCloseChessCode = null
                        onForceCloseChessRoom(targetCode)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Force Close / Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForceCloseChessCode = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    confirmForceCloseDotsCode?.let { targetCode ->
        AlertDialog(
            onDismissRequest = { confirmForceCloseDotsCode = null },
            title = { Text("Delete Dots & Boxes Room #$targetCode?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text("This permanently deletes dotsRooms/$targetCode from Realtime Database and logs ADMIN_FORCE_CLOSE_DOTS_ROOM.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmForceCloseDotsCode = null
                        onForceCloseDotsRoom(targetCode)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Force Close / Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForceCloseDotsCode = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AdminSnakesDiceEngineCard(
    config: com.example.snakes.SnakesDiceEngineConfig,
    isSaving: Boolean,
    errorMessage: String?,
    timeFmt: SimpleDateFormat,
    onToggleEnabled: (Boolean) -> Unit
) {
    val colors = MorganTheme.colors
    val emerald = Color(0xFF34D399)
    val activeAccent = if (config.enabled) emerald else colors.textSecondary
    val statusText = if (config.enabled) "Dynamic Pacing (ON)" else "Fair Shuffle Deck (OFF)"

    MorganCard(
        containerColor = if (config.enabled) emerald.copy(alpha = 0.12f) else colors.surface,
        borderColor = if (config.enabled) emerald.copy(alpha = 0.55f) else colors.hairline,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_snakes_dice_engine_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (config.enabled) emerald.copy(alpha = 0.18f) else colors.surfaceElevated,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = "🐍", fontSize = 20.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Snakes & Ladders Dice Engine",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = activeAccent
                    )
                }
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = emerald
                    )
                }
                Switch(
                    checked = config.enabled,
                    enabled = !isSaving,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF0A1F18),
                        checkedTrackColor = emerald
                    ),
                    modifier = Modifier.testTag("admin_snakes_dice_engine_switch")
                )
            }

            Text(
                text = if (config.enabled) {
                    "Symmetric Dynamic Pacing Director (T=2.4, [0.11..0.24], 3-roll grace, assist-parity & leader neutrality, snakes never suppressed)."
                } else {
                    "Pure 18-face Xoshiro256++ Fair Shuffle Deck (3 copies of 1..6 per player). Toggle ON for symmetric dynamic pacing."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (!errorMessage.isNullOrBlank()) {
                AdminDiagnosticErrorCard(
                    pathLabel = "RTDB: adminOverrides/snakesDiceEngine",
                    message = errorMessage
                )
            }

            val updatedFooter = remember(config.updatedAt, config.updatedBy) {
                if (config.updatedAt > 0L) {
                    val actor = config.updatedBy.ifBlank { "@${SuperAdminIdentity.SUPER_ADMIN_USERNAME}" }
                    "Updated by $actor • ${timeFmt.format(Date(config.updatedAt))}"
                } else {
                    "Synced via RTDB • adminOverrides/snakesDiceEngine"
                }
            }
            Text(
                text = updatedFooter,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.textSecondary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminSnakesRoomCard(
    room: com.example.snakes.SnakesRoom,
    timeFmt: SimpleDateFormat,
    isForcingClose: Boolean,
    onRequestForceClose: () -> Unit
) {
    val colors = MorganTheme.colors
    val isLive = room.isLiveNow()
    val statusColor = when {
        isLive -> Color(0xFF34D399)
        room.meta.status == com.example.snakes.SnakesRoomStatus.FINISHED -> colors.textSecondary
        else -> colors.danger
    }
    val activityMs = maxOf(room.meta.lastActivityAt, room.meta.createdAt)
    val activityLabel = if (activityMs > 0L) timeFmt.format(Date(activityMs)) else "—"

    MorganCard(modifier = Modifier.testTag("admin_snakes_room_${room.meta.roomCode}")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "#${room.meta.roomCode}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = room.meta.status.wire.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceElevated
                    ) {
                        Text(
                            text = room.meta.mode.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                TextButton(
                    onClick = onRequestForceClose,
                    enabled = !isForcingClose,
                    modifier = Modifier.testTag("admin_snakes_force_close_${room.meta.roomCode}")
                ) {
                    Text(
                        text = if (isForcingClose) "Closing…" else "Force Close",
                        color = colors.danger,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Text(
                text = "Theme: ${room.meta.boardTheme.label} • Players: ${room.players.size}/${room.meta.maxPlayers} • Turns: ${room.game.turnNumber} • $activityLabel",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (room.orderedPlayers.isNotEmpty()) {
                Text(
                    text = room.orderedPlayers.joinToString("  •  ") { p ->
                        "${p.bestName} (Sq ${room.positionOf(p.uid)})"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AdminChessRoomCard(
    room: com.example.chess.ChessRoom,
    timeFmt: SimpleDateFormat,
    isForcingClose: Boolean,
    onRequestForceClose: () -> Unit
) {
    val colors = MorganTheme.colors
    val phase = room.game.phaseEnum
    val isLive = phase == com.example.chess.ChessRoomStatus.PLAYING ||
        phase == com.example.chess.ChessRoomStatus.WAITING
    val statusColor = when (phase) {
        com.example.chess.ChessRoomStatus.PLAYING -> Color(0xFF22C55E)
        com.example.chess.ChessRoomStatus.WAITING -> Color(0xFFE6B555)
        else -> colors.textSecondary
    }
    val activityMs = maxOf(room.meta.lastActivityAt, room.meta.createdAt)
    val activityLabel = if (activityMs > 0L) timeFmt.format(Date(activityMs)) else "—"
    val whiteLabel = room.whitePlayer?.bestName ?: "Open"
    val blackLabel = room.blackPlayer?.bestName ?: "Open"

    MorganCard(modifier = Modifier.testTag("admin_chess_room_${room.meta.roomCode}")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "#${room.meta.roomCode}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = phase.wire.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceElevated
                    ) {
                        Text(
                            text = room.meta.timeControlEnum.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                TextButton(
                    onClick = onRequestForceClose,
                    enabled = !isForcingClose,
                    modifier = Modifier.testTag("admin_chess_force_close_${room.meta.roomCode}")
                ) {
                    Text(
                        text = if (isForcingClose) "Closing…" else if (isLive) "Force Close" else "Delete",
                        color = colors.danger,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Text(
                text = "White: $whiteLabel vs Black: $blackLabel • Moves: ${room.game.moveHistorySan.size} • $activityLabel",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun AdminDotsRoomCard(
    room: com.example.dots.DotsRoom,
    timeFmt: SimpleDateFormat,
    isForcingClose: Boolean,
    onRequestForceClose: () -> Unit
) {
    val colors = MorganTheme.colors
    val phase = room.game.phaseEnum
    val isLive = phase == com.example.dots.DotsRoomStatus.PLAYING ||
        phase == com.example.dots.DotsRoomStatus.WAITING
    val statusColor = when (phase) {
        com.example.dots.DotsRoomStatus.PLAYING -> Color(0xFF22C55E)
        com.example.dots.DotsRoomStatus.WAITING -> Color(0xFFE06B58)
        else -> colors.textSecondary
    }
    val activityMs = maxOf(room.meta.lastActivityAt, room.meta.createdAt)
    val activityLabel = if (activityMs > 0L) timeFmt.format(Date(activityMs)) else "—"

    MorganCard(modifier = Modifier.testTag("admin_dots_room_${room.meta.roomCode}")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "#${room.meta.roomCode}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = phase.wire.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceElevated
                    ) {
                        Text(
                            text = room.meta.gridSizeEnum.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                TextButton(
                    onClick = onRequestForceClose,
                    enabled = !isForcingClose,
                    modifier = Modifier.testTag("admin_dots_force_close_${room.meta.roomCode}")
                ) {
                    Text(
                        text = if (isForcingClose) "Closing…" else if (isLive) "Force Close" else "Delete",
                        color = colors.danger,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Text(
                text = "Theme: ${room.meta.boardThemeEnum.label} • Players: ${room.players.size}/${room.meta.maxPlayers} • Boxes: ${room.game.boxes.size}/${room.meta.gridSizeEnum.totalBoxes} • $activityLabel",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (room.orderedPlayers.isNotEmpty()) {
                Text(
                    text = room.orderedPlayers.joinToString("  •  ") { p ->
                        "${p.bestName} (${room.game.scores[p.uid] ?: 0} pts)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminLudoDiceEngineCard(
    config: LudoDiceEngineConfig,
    isSaving: Boolean,
    errorMessage: String?,
    timeFmt: SimpleDateFormat,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectMode: (LudoDiceEngineMode) -> Unit
) {
    val colors = MorganTheme.colors
    val activeAccent = if (config.enabled) colors.accentGold else colors.textSecondary
    val statusText = if (config.enabled) {
        when (config.engineMode) {
            LudoDiceEngineMode.PLOT_TWIST_REALISTIC -> "Plot-Twist Engine (Active)"
            LudoDiceEngineMode.FAIR_DICE_DECK -> "Fair Deck (Active)"
            LudoDiceEngineMode.PURE_XOSHIRO -> "Pure Xoshiro (Active)"
        }
    } else {
        "Standard Engine (Active)"
    }
    val descriptionText = if (config.enabled) {
        config.engineMode.description
    } else {
        "Asymmetric 24-face jittered deck, organic multi-piece pacing, fair 51..55 finish cap & extreme-outlier-only six net."
    }

    MorganCard(
        containerColor = if (config.enabled) colors.primaryContainer.copy(alpha = 0.45f) else colors.surface,
        borderColor = if (config.enabled) colors.accentGold.copy(alpha = 0.55f) else colors.hairline,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ludo_dice_engine_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (config.enabled) colors.accentGold.copy(alpha = 0.18f) else colors.surfaceElevated,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Casino,
                            contentDescription = "Ludo Dice Engine",
                            tint = if (config.enabled) colors.accentGold else colors.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Ludo Dice Engine",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (config.enabled) {
                                colors.accentGold.copy(alpha = 0.20f)
                            } else {
                                colors.surfaceElevated
                            }
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = activeAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = if (config.enabled) config.engineMode.label else "Standard Engine (Asymmetric + Multi-Piece)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentGold
                    )
                }

                Switch(
                    checked = config.enabled,
                    enabled = !isSaving,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onPrimary,
                        checkedTrackColor = colors.accentGold
                    ),
                    modifier = Modifier.testTag("admin_ludo_dice_engine_switch")
                )
            }

            AnimatedVisibility(
                visible = config.enabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LudoDiceEngineMode.entries.forEach { mode ->
                        MorganFilterChip(
                            label = mode.label,
                            selected = config.engineMode == mode,
                            onClick = { if (!isSaving) onSelectMode(mode) },
                            modifier = Modifier.testTag("admin_dice_mode_${mode.wire.lowercase()}")
                        )
                    }
                }
            }

            Text(
                text = descriptionText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (!errorMessage.isNullOrBlank()) {
                AdminDiagnosticErrorCard(
                    pathLabel = "RTDB: adminOverrides/ludoDiceEngine",
                    message = errorMessage
                )
            }

            val updatedFooter = remember(config.updatedAt, config.updatedBy) {
                if (config.updatedAt > 0L) {
                    val actor = config.updatedBy.ifBlank { "@${SuperAdminIdentity.SUPER_ADMIN_USERNAME}" }
                    "Updated by $actor • ${timeFmt.format(Date(config.updatedAt))}"
                } else {
                    "Synced via RTDB • adminOverrides/ludoDiceEngine"
                }
            }
            Text(
                text = updatedFooter,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.textSecondary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminLudoRoomCard(
    room: AdminLudoRoomSummary,
    isLive: Boolean,
    timeFmt: SimpleDateFormat,
    isForcingClose: Boolean,
    onOpenRoomInspector: () -> Unit,
    onRequestForceClose: () -> Unit
) {
    val colors = MorganTheme.colors
    val statusColor = when (room.meta.status) {
        LudoRoomStatus.PLAYING -> if (isLive) colors.secondary else colors.danger
        LudoRoomStatus.WAITING -> if (isLive) colors.accentGold else colors.textSecondary
        LudoRoomStatus.FINISHED -> colors.textSecondary
        LudoRoomStatus.CLOSED -> colors.danger
    }
    val activityMs = maxOf(room.lastActivityAt, room.meta.createdAt)
    val activityLabel = if (activityMs > 0L) timeFmt.format(Date(activityMs)) else "—"

    MorganCard(
        onClick = onOpenRoomInspector,
        modifier = Modifier.testTag("admin_ludo_room_${room.roomCode}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = room.roomCode,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                    )
                    Surface(
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (!isLive && room.meta.status != LudoRoomStatus.CLOSED && room.meta.status != LudoRoomStatus.FINISHED) {
                                "STALE"
                            } else {
                                room.meta.status.wire.uppercase()
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = room.meta.mode.wire.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = AdminGoldAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Spectate",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = AdminGoldAccent
                    )
                }
            }

            if (room.players.isEmpty()) {
                Text(
                    text = "0 active players remaining",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    room.players.forEach { p ->
                        val seatEnum = p.seatEnum
                        val isConnected = p.uid in room.connectedUids || p.online
                        Surface(
                            shape = CircleShape,
                            color = seatEnum.color.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, seatEnum.color.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isConnected) Color(0xFF22C55E) else Color.Gray)
                                )
                                Text(
                                    text = "${seatEnum.label}: ${p.handle}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            val closedSuffix = if (room.closedReason.isNotBlank()) " • Reason: ${room.closedReason}" else ""
            Text(
                text = "Turn: ${LudoSeat.fromIndex(room.turnSeat).label} (${room.phase.wire}) • Connected: ${room.connectedUids.size} • Dice: ${if (room.lastDice > 0) room.lastDice else "—"} • Active $activityLabel$closedSuffix",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val fairnessLine = room.players.mapNotNull { p ->
                val rolls = room.rollCountByUid[p.uid] ?: 0
                val sixes = room.sixCountByUid[p.uid] ?: room.sixCountBySeat[p.seat] ?: 0
                if (rolls > 0 || sixes > 0) "${p.handle}: $rolls rolls ($sixes sixes)" else null
            }.joinToString(" · ")
            if (fairnessLine.isNotBlank()) {
                Text(
                    text = "Fairness: $fairnessLine",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("admin_ludo_fairness_${room.roomCode}")
                )
            }

            OutlinedButton(
                onClick = onRequestForceClose,
                enabled = !isForcingClose,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_force_close_room_${room.roomCode}")
            ) {
                if (isForcingClose) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Closing Room…", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                } else {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Force Close / Delete Room", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

// =========================================================================
// TAB 4: LOGS & LOGIN TRACKER
// =========================================================================

@Composable
internal fun AdminLiveLogsTab(
    logs: List<ActivityLogEntry>,
    isLoading: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    categoryFilter: String,
    searchQuery: String,
    expandedLogId: String?,
    onSelectCategory: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleExpand: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onExportJson: (List<ActivityLogEntry>) -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val shortFmt = remember { SHORT_LOG_TIMESTAMP_FORMAT }
    var showRecentLoginsSummary by remember { mutableStateOf(false) }

    val recentLogins = remember(logs) {
        logs.filter { it.effectiveAction in setOf("LOGIN_SUCCESS", "SIGN_UP", "LOGIN_FAILED", "LOGOUT") }
    }

    val filtered = remember(logs, categoryFilter, searchQuery) {
        val q = searchQuery.trim().lowercase().removePrefix("@")
        logs.filter { entry ->
            val cat = entry.effectiveCategory
            val matchesCat = when (categoryFilter) {
                AppAuditLogger.CAT_AUTH -> cat == AppAuditLogger.CAT_AUTH
                AppAuditLogger.CAT_PASSWORD -> cat == AppAuditLogger.CAT_PASSWORD
                AppAuditLogger.CAT_LUDO -> cat == AppAuditLogger.CAT_LUDO
                AppAuditLogger.CAT_CHAT -> cat == AppAuditLogger.CAT_CHAT
                AppAuditLogger.CAT_ADMIN -> cat == AppAuditLogger.CAT_ADMIN
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                entry.username.lowercase().contains(q) ||
                entry.effectiveAction.lowercase().contains(q) ||
                entry.summary.lowercase().contains(q) ||
                entry.roomCode.lowercase().contains(q) ||
                entry.screen.lowercase().contains(q) ||
                entry.uid.lowercase().contains(q) ||
                entry.payload.values.any { it.toString().lowercase().contains(q) }
            matchesCat && matchesQuery
        }
    }

    Column(modifier = modifier.padding(horizontal = MorganSpacing.md)) {
        // Search + Refresh + Export JSON Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MorganTonalTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = "Search @user, room code, action…",
                leadingIcon = Icons.Rounded.Search,
                trailingContent = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_logs_search")
            )

            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh logs")
            }

            OutlinedButton(
                onClick = { onExportJson(filtered) },
                enabled = filtered.isNotEmpty(),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(44.dp)
                    .testTag("admin_export_logs_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(".json", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
        }

        // Category Filters: All | Auth | Password | Ludo | Chat | Admin + Recent Logins shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "ALL" to "All (${logs.size})",
                AppAuditLogger.CAT_AUTH to "Auth",
                AppAuditLogger.CAT_PASSWORD to "Password",
                AppAuditLogger.CAT_LUDO to "Ludo",
                AppAuditLogger.CAT_CHAT to "Chat",
                AppAuditLogger.CAT_ADMIN to "Admin"
            ).forEach { (key, label) ->
                MorganFilterChip(
                    label = label,
                    selected = !showRecentLoginsSummary && categoryFilter == key,
                    onClick = {
                        showRecentLoginsSummary = false
                        onSelectCategory(key)
                    }
                )
            }
            MorganFilterChip(
                label = "Recent Logins (${recentLogins.size})",
                selected = showRecentLoginsSummary,
                onClick = { showRecentLoginsSummary = !showRecentLoginsSummary },
                modifier = Modifier.testTag("admin_recent_logins_toggle")
            )
        }

        if (!errorMessage.isNullOrBlank()) {
            AdminDiagnosticErrorCard(
                pathLabel = "Firestore: appLogs",
                message = errorMessage
            )
        }

        if (isLoading && logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val displayList = if (showRecentLoginsSummary) recentLogins else filtered
            if (displayList.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (logs.isEmpty()) "No audit logs recorded yet." else "No logs match the current filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showRecentLoginsSummary) {
                        item(key = "recent_logins_header") {
                            MorganCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "RECENT LOGINS, SIGNUPS & LOGOUTS",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = AdminGoldAccent
                                    )
                                    Text(
                                        text = "Showing ${recentLogins.size} auth events in reverse chronological order.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    items(displayList, key = { it.logId }) { entry ->
                        val expanded = expandedLogId == entry.logId
                        val tsMs = entry.effectiveTimeMs
                        val tsText = if (tsMs > 0L) shortFmt.format(Date(tsMs)) else "Now"
                        val actionLabel = entry.effectiveAction
                        val cat = entry.effectiveCategory
                        val isErrorEvent = actionLabel.endsWith("_ERROR") || actionLabel == "LOGIN_FAILED" || actionLabel == "CRASH_RECOVERED"
                        val catColor = when {
                            isErrorEvent -> MaterialTheme.colorScheme.error
                            cat == AppAuditLogger.CAT_AUTH -> Color(0xFF38BDF8)
                            cat == AppAuditLogger.CAT_PASSWORD -> Color(0xFFF59E0B)
                            cat == AppAuditLogger.CAT_LUDO -> Color(0xFF22C55E)
                            cat == AppAuditLogger.CAT_CHAT -> Color(0xFFA855F7)
                            cat == AppAuditLogger.CAT_ADMIN -> Color(0xFFEF4444)
                            else -> AdminGoldAccent
                        }

                        MorganCard(
                            onClick = { onToggleExpand(entry.logId) },
                            borderColor = if (isErrorEvent) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else chatColors.hairlineBorder
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = catColor.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = cat,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                color = catColor,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = actionLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tsText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (entry.username.isNotBlank()) "@${entry.username}" else entry.uid.take(14),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.roomCode.isNotBlank()) {
                                        Surface(
                                            shape = CircleShape,
                                            color = AdminGoldAccent.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "Room ${entry.roomCode}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = AdminGoldAccent,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (entry.screen.isNotBlank()) {
                                        Text(
                                            text = entry.screen,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (entry.summary.isNotBlank()) {
                                    Text(
                                        text = entry.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = if (expanded) 4 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (expanded) {
                                    HorizontalDivider(
                                        color = chatColors.hairlineBorder,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "actorUid: ${entry.uid}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (entry.targetUid.isNotBlank()) {
                                                Text(
                                                    text = "targetUid: ${entry.targetUid}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (entry.payload.isEmpty()) {
                                                Text(
                                                    text = "details: (none)",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            } else {
                                                entry.payload.entries.sortedBy { it.key }.forEach { (k, v) ->
                                                    val highlight = k.contains("password", ignoreCase = true) || k == "roomCode" || k == "winner"
                                                    Text(
                                                        text = "$k: $v",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal
                                                        ),
                                                        color = if (highlight) AdminGoldAccent else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (hasMore && !showRecentLoginsSummary) {
                        item(key = "admin_logs_load_more") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                OutlinedButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                                    Text("Load More Logs")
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
internal fun AdminDiagnosticErrorCard(
    pathLabel: String,
    message: String,
    onCopied: () -> Unit = {}
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(MorganRadii.card),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("admin_diagnostic_error_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Query / Listener Failed • $pathLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Admin Error", "$pathLabel\n$message"))
                        onCopied()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("admin_copy_error_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy error",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Copy Error",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
internal fun AdminErrorBanner(message: String) {
    AdminDiagnosticErrorCard(pathLabel = "Admin Inspector", message = message)
}
