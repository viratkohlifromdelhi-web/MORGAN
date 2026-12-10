package com.example.admin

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
import com.example.data.ActivityLogEntry
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.UserProfile
import com.example.ludo.LudoRoomStatus
import com.example.ludo.LudoSeat
import com.example.ui.components.MorganAvatar
import com.example.ui.theme.AdminGoldAccent
import com.example.ui.theme.MorganCard
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirGradientAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val EXACT_TIMESTAMP_FORMAT: SimpleDateFormat
    get() = SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault())

// =========================================================================
// TAB 1: USERS & DETAILS
// =========================================================================

@Composable
internal fun AdminUsersDataTab(
    users: List<UserProfile>,
    onlineUserIds: Set<String>,
    isLoading: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onInspectUser: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val filtered = remember(users, searchQuery) {
        val q = searchQuery.trim().lowercase().removePrefix("@")
        if (q.isEmpty()) users
        else users.filter { u ->
            u.username.lowercase().contains(q) ||
                u.displayName.lowercase().contains(q) ||
                u.city.lowercase().contains(q) ||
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
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = "Loaded: ${users.size} users",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = Color(0xFF22C55E).copy(alpha = 0.16f)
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
                            .background(Color(0xFF22C55E))
                    )
                    Text(
                        text = "$onlineCount online now",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF22C55E)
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
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search @userId, name, city…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_users_search")
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh users")
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            AdminErrorBanner(errorMessage)
        }

        if (isLoading && users.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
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
                    MorganCard(
                        onClick = { onInspectUser(user) },
                        modifier = Modifier.testTag("admin_user_row_${user.uid}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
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
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (user.isSuperAdmin || user.isAdmin) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = "Admin",
                                            tint = AdminGoldAccent,
                                            modifier = Modifier.size(15.dp)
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
                                    text = "Logins ${user.totalLogins} • Msgs ${user.totalMessagesSent} • Chats ${user.totalChats} • Ludo ${user.ludoWins}/${user.ludoMatchesPlayed}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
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
                        Text(
                            text = "Username: ${profile.username.ifBlank { creds["username"].orEmpty().ifBlank { "—" } }}\n" +
                                "Auth Email: ${authEmail.ifBlank { "—" }}\n" +
                                "Password: ${plainPass.ifBlank { "Not recorded yet" }}\n" +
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
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search participant, group, or text…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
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
            AdminErrorBanner(errorMessage)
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
    onOpenRoomInspector: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    var statusFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(rooms, statusFilter) {
        when (statusFilter) {
            "PLAYING" -> rooms.filter { it.meta.status == LudoRoomStatus.PLAYING }
            "WAITING" -> rooms.filter { it.meta.status == LudoRoomStatus.WAITING }
            "FINISHED" -> rooms.filter { it.meta.status == LudoRoomStatus.FINISHED }
            else -> rooms
        }
    }

    Column(modifier = modifier.padding(horizontal = MorganSpacing.md)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "ALL" to "All (${rooms.size})",
                "PLAYING" to "Playing (${rooms.count { it.meta.status == LudoRoomStatus.PLAYING }})",
                "WAITING" to "Waiting (${rooms.count { it.meta.status == LudoRoomStatus.WAITING }})",
                "FINISHED" to "Finished (${rooms.count { it.meta.status == LudoRoomStatus.FINISHED }})"
            ).forEach { (key, label) ->
                MorganFilterChip(
                    label = label,
                    selected = statusFilter == key,
                    onClick = { statusFilter = key }
                )
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            AdminErrorBanner(errorMessage)
        }

        if (isLoading && rooms.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.roomCode }) { room ->
                    val statusColor = when (room.meta.status) {
                        LudoRoomStatus.PLAYING -> Color(0xFF22C55E)
                        LudoRoomStatus.WAITING -> NoirGradientAmber
                        LudoRoomStatus.FINISHED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val createdLabel = if (room.meta.createdAt > 0L) timeFmt.format(Date(room.meta.createdAt)) else "—"

                    MorganCard(
                        onClick = { onOpenRoomInspector(room.roomCode) },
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                            text = room.meta.status.wire.uppercase(),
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

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                room.players.forEach { p ->
                                    val seatEnum = p.seatEnum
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
                                                    .background(if (p.online) Color(0xFF22C55E) else Color.Gray)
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

                            Text(
                                text = "Turn: ${LudoSeat.fromIndex(room.turnSeat).label} (${room.phase.wire}) • Last Dice: ${if (room.lastDice > 0) room.lastDice else "—"} • Chat: ${room.messageCount} • Created $createdLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
    val exactFmt = remember { EXACT_TIMESTAMP_FORMAT }
    var showRecentLoginsSummary by remember { mutableStateOf(false) }

    val recentLogins = remember(logs) {
        logs.filter { it.eventType in setOf("LOGIN_SUCCESS", "SIGN_UP", "LOGIN_FAILED") }
    }

    val filtered = remember(logs, categoryFilter, searchQuery) {
        val q = searchQuery.trim().lowercase().removePrefix("@")
        logs.filter { entry ->
            val matchesCat = when (categoryFilter) {
                "AUTH" -> entry.eventType in setOf("APP_OPEN", "SIGN_UP", "LOGIN_SUCCESS", "LOGIN_FAILED", "LOGOUT", "GMAIL_VERIFY_SENT", "GMAIL_VERIFIED")
                "CHAT" -> entry.eventType.startsWith("MESSAGE_") || entry.eventType in setOf("MEDIA_UPLOADED", "POLL_CREATED", "POLL_VOTED", "DM_CREATED", "GROUP_CREATED", "GROUP_JOINED", "CHAT_EXPORTED")
                "LUDO" -> entry.eventType.startsWith("LUDO_")
                "ADMIN" -> entry.eventType.startsWith("ADMIN_")
                "ERRORS" -> entry.eventType.endsWith("_ERROR") || entry.eventType == "CRASH_RECOVERED" || entry.eventType == "LOGIN_FAILED"
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                entry.username.lowercase().contains(q) ||
                entry.eventType.lowercase().contains(q) ||
                entry.screen.lowercase().contains(q) ||
                entry.uid.lowercase().contains(q)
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
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Filter @userId or event…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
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

        // Category Filters + Recent Logins Summary Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MorganFilterChip(
                label = "Recent Logins (${recentLogins.size})",
                selected = showRecentLoginsSummary,
                onClick = { showRecentLoginsSummary = !showRecentLoginsSummary },
                modifier = Modifier.testTag("admin_recent_logins_toggle")
            )
            listOf(
                "ALL" to "All",
                "AUTH" to "Logins & Auth",
                "CHAT" to "Chats & Media",
                "LUDO" to "Ludo",
                "ADMIN" to "Admin",
                "ERRORS" to "Errors"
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
        }

        if (!errorMessage.isNullOrBlank()) {
            AdminErrorBanner(errorMessage)
        }

        if (isLoading && logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val displayList = if (showRecentLoginsSummary) recentLogins else filtered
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
                                    text = "RECENT LOGINS & SIGNUPS TRACKER",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = AdminGoldAccent
                                )
                                Text(
                                    text = "Showing ${recentLogins.size} auth events with exact date, time, handle, and device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(displayList, key = { it.logId }) { entry ->
                    val expanded = expandedLogId == entry.logId
                    val tsDate = entry.timestamp?.toDate() ?: if (entry.clientTimeMs > 0L) Date(entry.clientTimeMs) else null
                    val tsText = tsDate?.let { exactFmt.format(it) } ?: "Now"
                    val isErrorEvent = entry.eventType.endsWith("_ERROR") || entry.eventType == "LOGIN_FAILED" || entry.eventType == "CRASH_RECOVERED"
                    val deviceSummary = "${entry.deviceInfo["manufacturer"] ?: ""} ${entry.deviceInfo["model"] ?: ""} (Android ${entry.deviceInfo["androidVersion"] ?: "?"})".trim()

                    MorganCard(
                        onClick = { onToggleExpand(entry.logId) },
                        borderColor = if (isErrorEvent) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else chatColors.hairlineBorder
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isErrorEvent) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Text(
                                        text = entry.eventType,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = if (isErrorEvent) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            chatColors.displayAccent
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = tsText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (entry.username.isNotBlank()) "@${entry.username}" else entry.uid.take(14),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.screen,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (showRecentLoginsSummary && deviceSummary.isNotBlank()) {
                                Text(
                                    text = deviceSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (expanded) {
                                HorizontalDivider(
                                    color = chatColors.hairlineBorder,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                                Text(
                                    text = "UID: ${entry.uid}\nSession: ${entry.sessionId.take(18)}\n" +
                                        "Device: $deviceSummary\n" +
                                        "Payload: ${entry.payload}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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

@Composable
internal fun AdminErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(MorganRadii.card),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp)
        )
    }
}
