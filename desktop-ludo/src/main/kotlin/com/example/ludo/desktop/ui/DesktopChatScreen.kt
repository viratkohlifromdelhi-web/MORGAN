package com.example.ludo.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ludo.desktop.DesktopChatMessage
import com.example.ludo.desktop.DesktopChatRoom
import com.example.ludo.desktop.SavedDesktopSession
import java.awt.Desktop
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DesktopChatScreen(
    session: SavedDesktopSession?,
    chats: List<DesktopChatRoom>,
    selectedChatId: String?,
    messages: List<DesktopChatMessage>,
    isLoadingChats: Boolean,
    isLoadingMessages: Boolean,
    isSending: Boolean,
    errorMessage: String?,
    onSelectChat: (DesktopChatRoom) -> Unit,
    onRefreshChats: () -> Unit,
    onStartNewDm: (String) -> Unit,
    onSendMessage: (DesktopChatRoom, String, DesktopChatMessage?) -> Unit,
    onRequestSignIn: () -> Unit,
    onTypingChanged: (Boolean) -> Unit
) {
    val palette = LocalNothingPalette.current

    if (session == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surfaceCard)
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, tint = palette.nothingRed, modifier = Modifier.size(36.dp))
                Text("MORGAN CHATS", style = MaterialTheme.typography.headlineSmall, color = palette.inkPrimary)
                Text(
                    "Sign in with your Morgan @username or email to sync your DMs and group chats on Windows.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkSecondary
                )
                Button(
                    onClick = onRequestSignIn,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.surfaceCard),
                    modifier = Modifier.height(46.dp)
                ) {
                    Text("SIGN IN TO CHAT", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var draft by remember(selectedChatId) { mutableStateOf("") }
    var replyTarget by remember(selectedChatId) { mutableStateOf<DesktopChatMessage?>(null) }
    var showNewDmDialog by remember { mutableStateOf(false) }
    var newDmHandle by remember { mutableStateOf("") }
    val selectedRoom = remember(chats, selectedChatId) { chats.firstOrNull { it.id == selectedChatId } }
    val filteredChats = remember(chats, searchQuery, session.uid) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) chats else chats.filter {
            it.displayTitle(session.uid).lowercase(Locale.US).contains(q) ||
                it.displayHandle(session.uid).lowercase(Locale.US).contains(q)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(selectedChatId, messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    DisposableEffect(Unit) {
        onDispose { onTypingChanged(false) }
    }

    Row(
        modifier = Modifier.fillMaxSize().padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // LEFT: Conversation List
        Column(
            modifier = Modifier
                .width(300.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surfaceCard)
                .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(palette.nothingRed))
                    Text("CHATS", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp), color = palette.inkPrimary)
                }
                Row {
                    IconButton(onClick = onRefreshChats) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh chats", tint = palette.inkSecondary)
                    }
                    IconButton(onClick = { newDmHandle = ""; showNewDmDialog = true }) {
                        Icon(Icons.Default.AddComment, contentDescription = "New direct message", tint = palette.inkPrimary)
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search DMs or groups", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().onFocusChanged { onTypingChanged(it.isFocused) }
            )

            if (isLoadingChats && chats.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            } else if (filteredChats.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        if (searchQuery.isBlank()) "No chats yet. Tap + to message a @username." else "No matches.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkTertiary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredChats, key = { it.id }) { room ->
                        val isSelected = room.id == selectedChatId
                        val unread = room.unreadFor(session.uid)
                        val title = room.displayTitle(session.uid)
                        val preview = when {
                            room.isLocked -> "Locked chat • Preview hidden"
                            room.lastMessageText.isNotBlank() -> room.lastMessageText
                            else -> "No messages yet"
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) palette.nothingRedDim else palette.surfaceLow)
                                .border(1.dp, if (isSelected) palette.nothingRed else palette.hairline, RoundedCornerShape(12.dp))
                                .clickable { onSelectChat(room) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (room.isLocked) {
                                        Icon(Icons.Default.Lock, contentDescription = "Locked", tint = palette.nothingRedText, modifier = Modifier.size(14.dp))
                                    } else if (room.isGroup) {
                                        Icon(Icons.Default.Group, contentDescription = "Group", tint = palette.inkSecondary, modifier = Modifier.size(14.dp))
                                    }
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                                        color = palette.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (unread > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(palette.nothingRed)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (unread > 99) "99+" else "$unread",
                                            style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontSize = 9.sp)
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (room.lastMessageAtMs > 0L) {
                                    Text(
                                        text = formatShortTime(room.lastMessageAtMs),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = palette.inkTertiary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // RIGHT: Active Conversation Thread
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surfaceCard)
                .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
        ) {
            if (selectedRoom == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Forum, contentDescription = null, tint = palette.inkTertiary, modifier = Modifier.size(38.dp))
                        Text("Select a conversation to start messaging", style = MaterialTheme.typography.bodyMedium, color = palette.inkSecondary)
                    }
                }
            } else if (selectedRoom.isLocked) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = palette.nothingRed, modifier = Modifier.size(40.dp))
                        Text("LOCKED CHAT", style = MaterialTheme.typography.headlineSmall, color = palette.inkPrimary)
                        Text(
                            "This chat is PIN-locked on your Morgan account. Message contents stay hidden on desktop.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.inkSecondary
                        )
                    }
                }
            } else {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            selectedRoom.displayTitle(session.uid),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.inkPrimary
                        )
                        val handle = selectedRoom.displayHandle(session.uid)
                        if (handle.isNotBlank()) {
                            Text(handle, style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)
                        }
                    }
                    if (isLoadingMessages) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    }
                }
                HorizontalDivider(color = palette.hairline)

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.nothingRedText,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                // Messages Feed
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isMine = msg.senderId == session.uid
                        val isSystem = msg.type.equals("system", ignoreCase = true)
                        if (isSystem) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    msg.readableBody(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.inkTertiary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surfaceLow)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = 520.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isMine) palette.inkPrimary else palette.surfaceLow)
                                        .border(1.dp, if (isMine) palette.inkPrimary else palette.hairline, RoundedCornerShape(14.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (!isMine && selectedRoom.isGroup) {
                                        Text(
                                            msg.senderName.ifBlank { "Member" },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = palette.nothingRedText
                                        )
                                    }
                                    msg.replyTo?.let { rep ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isMine) Color.White.copy(alpha = 0.12f) else palette.surfaceCard)
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(rep.senderName, style = MaterialTheme.typography.labelSmall, color = if (isMine) Color.White.copy(0.8f) else palette.inkSecondary)
                                            Text(rep.textSnippet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (isMine) Color.White.copy(0.7f) else palette.inkTertiary)
                                        }
                                    }
                                    Text(
                                        msg.readableBody(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isMine) palette.surfaceCard else palette.inkPrimary
                                    )
                                    if (msg.mediaUrl.startsWith("https://") && !msg.isDeletedEffective) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.clickable {
                                                runCatching {
                                                    if (Desktop.isDesktopSupported()) {
                                                        Desktop.getDesktop().browse(URI(msg.mediaUrl))
                                                    }
                                                }
                                            }.padding(top = 2.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = if (isMine) palette.surfaceCard else palette.nothingRedText, modifier = Modifier.size(13.dp))
                                            Text("Open attachment", style = MaterialTheme.typography.labelSmall, color = if (isMine) palette.surfaceCard else palette.nothingRedText)
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (msg.createdAtMs > 0L) {
                                            Text(
                                                formatShortTime(msg.createdAtMs),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                color = if (isMine) palette.surfaceCard.copy(alpha = 0.7f) else palette.inkTertiary
                                            )
                                        }
                                        if (!msg.isDeletedEffective) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Reply,
                                                contentDescription = "Reply",
                                                tint = if (isMine) palette.surfaceCard.copy(alpha = 0.75f) else palette.inkTertiary,
                                                modifier = Modifier.size(14.dp).clickable { replyTarget = msg }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Reply Bar
                replyTarget?.let { rep ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceLow)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Replying to ${rep.senderName}: ${rep.readableBody()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { replyTarget = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel reply", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                HorizontalDivider(color = palette.hairline)

                // Composer
                val sendNow = {
                    val text = draft.trim()
                    if (text.isNotEmpty() && !isSending && selectedRoom.canSend(session.uid)) {
                        onSendMessage(selectedRoom, text, replyTarget)
                        draft = ""
                        replyTarget = null
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        enabled = selectedRoom.canSend(session.uid),
                        placeholder = {
                            Text(
                                if (selectedRoom.canSend(session.uid)) "Write a message… (Enter to send)"
                                else "Only admins can send messages",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { onTypingChanged(it.isFocused) }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && !ev.isShiftPressed) {
                                    sendNow()
                                    true
                                } else false
                            }
                    )
                    Button(
                        onClick = sendNow,
                        enabled = draft.isNotBlank() && !isSending && selectedRoom.canSend(session.uid),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.surfaceCard),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (showNewDmDialog) {
        AlertDialog(
            onDismissRequest = { showNewDmDialog = false },
            containerColor = palette.surfaceCard,
            shape = RoundedCornerShape(20.dp),
            title = { Text("New Direct Message", style = MaterialTheme.typography.titleMedium, color = palette.inkPrimary) },
            text = {
                OutlinedTextField(
                    value = newDmHandle,
                    onValueChange = { newDmHandle = it },
                    label = { Text("@username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().onFocusChanged { onTypingChanged(it.isFocused) }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newDmHandle.isNotBlank()) {
                            onStartNewDm(newDmHandle.trim())
                            showNewDmDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.surfaceCard)
                ) { Text("START CHAT") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDmDialog = false }) { Text("Cancel", color = palette.inkSecondary) }
            }
        )
    }
}

private fun formatShortTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    return fmt.format(Date(epochMs))
}
