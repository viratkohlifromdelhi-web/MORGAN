package com.example.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.MessageType
import com.example.data.VoicePlaybackManager
import com.example.ui.PhotoLightboxDialog
import com.example.ui.VideoPlayerDialog
import com.example.ui.components.AudioMessageBlock
import com.example.ui.components.FileMessageBlock
import com.example.ui.components.GifMessageBlock
import com.example.ui.components.ImageMessageBlock
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.components.MorganAvatar
import com.example.ui.components.PollMessageBlock
import com.example.ui.components.VideoMessageBlock
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.MorganThemeDefaults
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Strictly READ-ONLY global conversation viewer for Super Admin (`aditya`).
 * Renders text/Markdown, Coil photos (with lightbox zoom), playable voice notes, videos,
 * files, GIFs, polls (voting disabled), replies, edited/deleted tags, and exact timestamps.
 * Performs ZERO writes to Firestore (never mutates `lastReadAt`, `unreadCount`, or `participantIds`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminChatInspectorScreen(
    chat: ChatRoom,
    inspectorRepo: AdminInspectorRepository,
    adminUid: String,
    onClose: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playbackManager = remember(scope) { VoicePlaybackManager(scope) }
    val audioState by playbackManager.state.collectAsStateWithLifecycle()
    val chatColors = MorganThemeDefaults.chatColors
    val colors = MorganTheme.colors

    var messages by remember(chat.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var isLoading by remember(chat.id) { mutableStateOf(true) }
    var errorText by remember(chat.id) { mutableStateOf<String?>(null) }
    var lightboxUrl by remember { mutableStateOf<String?>(null) }
    var videoPlayerUrl by remember { mutableStateOf<String?>(null) }
    var lockingUids by remember(chat.id) { mutableStateOf<List<String>>(emptyList()) }
    var overflowExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(chat.id, chat.participantIds) {
        lockingUids = com.example.data.ChatLockManager.adminFindLockingUsers(
            context = context,
            chatId = chat.id,
            participantIds = chat.participantIds
        )
    }

    val listState = rememberLazyListState()
    val exactFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault()) }

    BackHandler(enabled = true) { onClose() }

    DisposableEffect(playbackManager) {
        onDispose { playbackManager.release() }
    }

    LaunchedEffect(chat.id) {
        ActivityLogger.log(
            eventType = ActivityLogEvent.ADMIN_CHAT_INSPECTED,
            screen = "AdminChatInspector",
            payload = mapOf("chatId" to chat.id, "isGroup" to chat.isGroup)
        )
        isLoading = true
        errorText = null
        inspectorRepo.observeChatMessagesReadOnly(chat.id).collect { result ->
            isLoading = false
            result.onSuccess { list ->
                messages = list
                errorText = null
            }.onFailure { err ->
                errorText = err.localizedMessage ?: "Couldn't read chat messages."
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    val title = remember(chat) {
        if (chat.isGroup) {
            chat.groupName?.takeIf { it.isNotBlank() } ?: "Group Chat"
        } else {
            val names = chat.participantIds.map { pUid ->
                val info = chat.participantInfo[pUid]
                when {
                    info != null && info.username.isNotBlank() -> "@${info.username}"
                    info != null && info.displayName.isNotBlank() -> info.displayName
                    else -> "Deleted User"
                }
            }.distinct()
            if (names.isNotEmpty()) names.joinToString(" ↔ ") else "Direct Message"
        }
    }

    val participantSubtitle = remember(chat) {
        val handles = chat.participantIds.map { pUid ->
            val info = chat.participantInfo[pUid]
            when {
                info != null && info.username.isNotBlank() -> "@${info.username}"
                info != null && info.displayName.isNotBlank() -> info.displayName
                else -> "Deleted User"
            }
        }
        "${chat.participantIds.size} members • ${handles.joinToString(", ")}"
    }

    val firstParticipantUid = remember(chat) { chat.participantIds.firstOrNull().orEmpty() }

    Surface(
        color = colors.canvas,
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_chat_inspector_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Surface(color = colors.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MorganHeaderIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.close_desc),
                        onClick = onClose,
                        modifier = Modifier.testTag("admin_chat_inspector_back")
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = participantSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = colors.accentGold.copy(alpha = 0.16f),
                        modifier = Modifier.testTag("admin_inspector_status_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (lockingUids.isNotEmpty()) Icons.Rounded.Lock else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = colors.accentGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (lockingUids.isNotEmpty()) "Locked by user • Admin View" else "Spectating (Read-Only)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.accentGold,
                                maxLines = 1
                            )
                        }
                    }

                    if (lockingUids.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.testTag("admin_inspector_overflow_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Admin chat options",
                                    tint = colors.textPrimary
                                )
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false }
                            ) {
                                lockingUids.forEach { targetUid ->
                                    val targetLabel = chat.participantInfo[targetUid]?.username
                                        ?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                        ?: chat.participantInfo[targetUid]?.displayName
                                            ?.takeIf { it.isNotBlank() }
                                        ?: "user"
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (lockingUids.size > 1) "Remove $targetLabel's Chat Lock"
                                                else "Remove User's Chat Lock"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.LockOpen,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            scope.launch {
                                                val res = com.example.data.ChatLockManager.adminRemoveUserLock(
                                                    context = context,
                                                    targetUid = targetUid,
                                                    chatId = chat.id
                                                )
                                                if (res.isSuccess) {
                                                    lockingUids = lockingUids - targetUid
                                                    onShowSnackbar("Removed chat lock for $targetLabel")
                                                } else {
                                                    onShowSnackbar(
                                                        res.exceptionOrNull()?.localizedMessage
                                                            ?: "Couldn't remove chat lock"
                                                    )
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("admin_remove_user_chat_lock_$targetUid")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    !errorText.isNullOrBlank() -> {
                        Surface(
                            shape = RoundedCornerShape(MorganRadii.card),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(20.dp)
                        ) {
                            Text(
                                text = errorText.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                    messages.isEmpty() -> {
                        Text(
                            text = "No messages in this conversation yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                val isRightAligned = !chat.isGroup && msg.senderId == firstParticipantUid
                                val senderInfo = chat.participantInfo[msg.senderId]
                                val senderLabel = when {
                                    senderInfo?.username?.isNotBlank() == true -> "@${senderInfo.username}"
                                    msg.senderName.isNotBlank() -> msg.senderName
                                    senderInfo?.displayName?.isNotBlank() == true -> senderInfo.displayName
                                    else -> msg.senderId.take(12)
                                }
                                val senderPhoto = senderInfo?.photoURL.orEmpty()
                                val bubbleBg = if (isRightAligned) {
                                    chatColors.outgoingBubble
                                } else {
                                    chatColors.incomingBubble
                                }
                                val textColor = if (isRightAligned) {
                                    chatColors.onOutgoingBubble
                                } else {
                                    chatColors.onIncomingBubble
                                }
                                val metaColor = if (isRightAligned) {
                                    chatColors.outgoingTimestamp
                                } else {
                                    chatColors.incomingTimestamp
                                }
                                val tsText = msg.createdAt?.toDate()?.let { exactFormatter.format(it) } ?: "Pending"

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isRightAligned) Arrangement.End else Arrangement.Start,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    if (!isRightAligned) {
                                        MorganAvatar(
                                            name = senderLabel,
                                            photoUrl = senderPhoto,
                                            size = 28.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }

                                    Column(
                                        modifier = Modifier.widthIn(max = 310.dp),
                                        horizontalAlignment = if (isRightAligned) Alignment.End else Alignment.Start
                                    ) {
                                        Text(
                                            text = senderLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )

                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = bubbleBg,
                                            border = if (isRightAligned) null else BorderStroke(1.dp, chatColors.hairlineBorder)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                // Quoted reply preview
                                                msg.replyTo?.let { reply ->
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = textColor.copy(alpha = 0.08f)
                                                    ) {
                                                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                                            Text(
                                                                text = reply.senderName.ifBlank { "Reply" },
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                                color = textColor
                                                            )
                                                            Text(
                                                                text = reply.textSnippet,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = textColor.copy(alpha = 0.8f),
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }

                                                if (msg.deleted) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Block,
                                                            contentDescription = null,
                                                            tint = metaColor,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Text(
                                                            text = "Deleted message",
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                                            color = metaColor
                                                        )
                                                    }
                                                } else {
                                                    val copyCode: (String) -> Unit = { code ->
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("Code", code))
                                                        onShowSnackbar("Code copied")
                                                    }
                                                    when (msg.messageType) {
                                                        MessageType.TEXT -> {
                                                            MarkdownMessageContent(
                                                                text = msg.text,
                                                                isOwnMessage = isRightAligned,
                                                                textColor = textColor,
                                                                onCopyCode = copyCode
                                                            )
                                                        }
                                                        MessageType.IMAGE -> {
                                                            ImageMessageBlock(
                                                                message = msg,
                                                                isOwnMessage = isRightAligned,
                                                                textColor = textColor,
                                                                onOpenLightbox = { lightboxUrl = it },
                                                                onCopyCode = copyCode
                                                            )
                                                        }
                                                        MessageType.VIDEO -> {
                                                            VideoMessageBlock(
                                                                message = msg,
                                                                isOwnMessage = isRightAligned,
                                                                textColor = textColor,
                                                                onPlayVideo = { videoPlayerUrl = it },
                                                                onCopyCode = copyCode
                                                            )
                                                        }
                                                        MessageType.AUDIO -> {
                                                            AudioMessageBlock(
                                                                message = msg,
                                                                isOwnMessage = isRightAligned,
                                                                textColor = textColor,
                                                                audioState = audioState,
                                                                onTogglePlay = { id, url -> playbackManager.togglePlay(id, url) },
                                                                onSeek = { id, frac -> playbackManager.seekToFraction(id, frac) },
                                                                onCycleSpeed = { id -> playbackManager.cycleSpeed(id) }
                                                            )
                                                        }
                                                        MessageType.FILE -> {
                                                            FileMessageBlock(
                                                                message = msg,
                                                                isOwnMessage = isRightAligned,
                                                                textColor = textColor
                                                            )
                                                        }
                                                        MessageType.POLL -> {
                                                            val poll = msg.poll
                                                            if (poll != null) {
                                                                PollMessageBlock(
                                                                    message = msg,
                                                                    poll = poll,
                                                                    currentUserId = adminUid,
                                                                    isOwnMessage = isRightAligned,
                                                                    textColor = textColor,
                                                                    onToggleVote = { _, _ ->
                                                                        onShowSnackbar("Read-only inspector: poll voting disabled")
                                                                    }
                                                                )
                                                            } else {
                                                                MarkdownMessageContent(
                                                                    text = msg.text,
                                                                    isOwnMessage = isRightAligned,
                                                                    textColor = textColor,
                                                                    onCopyCode = copyCode
                                                                )
                                                            }
                                                        }
                                                        MessageType.GIF -> {
                                                            GifMessageBlock(
                                                                message = msg,
                                                                isOwnMessage = isRightAligned,
                                                                textColor = textColor
                                                            )
                                                        }
                                                        MessageType.SYSTEM -> {
                                                            Text(
                                                                text = msg.text.ifBlank { "System update" },
                                                                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                                                color = metaColor
                                                            )
                                                        }
                                                        MessageType.TD_LEADERBOARD -> {
                                                            val parsed = com.example.truthdare.TruthDareChallengeCodec.parseLeaderboardMessage(msg.text)
                                                            if (parsed != null) {
                                                                com.example.truthdare.TruthDareLeaderboardChatCard(
                                                                    parsed = parsed,
                                                                    onShareFlexCard = {
                                                                        onShowSnackbar("Read-only inspector: sharing disabled")
                                                                    },
                                                                    onLongPress = {}
                                                                )
                                                            } else {
                                                                Text(
                                                                    text = "🏆 Truth & Dare Leaderboard",
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    color = textColor
                                                                )
                                                            }
                                                        }
                                                        MessageType.GAME_INVITE -> {
                                                            val invite = msg.resolvedGameInvite()
                                                            val label = invite?.let { "${it.cardHeaderTitle} · Room ${it.roomCode}" }
                                                                ?: msg.text.ifBlank { "Game Room Invite" }
                                                            Text(
                                                                text = label,
                                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                                color = textColor
                                                            )
                                                        }
                                                        MessageType.VIDEO_NOTE -> {
                                                            Text(
                                                                text = msg.previewSnippet(),
                                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                                color = textColor
                                                            )
                                                        }
                                                        MessageType.CALL_EVENT -> {
                                                            Text(
                                                                text = msg.previewSnippet(),
                                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                                color = metaColor
                                                            )
                                                        }
                                                        MessageType.VAULT_RECORDING -> {
                                                            Text(
                                                                text = msg.previewSnippet(),
                                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                                color = textColor
                                                            )
                                                        }
                                                    }
                                                }

                                                Row(
                                                    modifier = Modifier.align(Alignment.End),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    if (msg.edited && !msg.deleted) {
                                                        Text(
                                                            text = "edited",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                                            color = metaColor
                                                        )
                                                    }
                                                    Text(
                                                        text = tsText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = metaColor
                                                    )
                                                }
                                            }
                                        }

                                        if (msg.reactions.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(3.dp))
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                msg.reactions.forEach { (emoji, voters) ->
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        border = BorderStroke(1.dp, chatColors.hairlineBorder)
                                                    ) {
                                                        Text(
                                                            text = "$emoji ${voters.size}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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

            // Read-Only Footer Notice
            Surface(
                color = colors.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Read-Only Audit Mode — no read receipts, unread counts, or typing signals sent",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    lightboxUrl?.let { url ->
        PhotoLightboxDialog(imageUrl = url, onDismiss = { lightboxUrl = null })
    }
    videoPlayerUrl?.let { url ->
        VideoPlayerDialog(videoUrl = url, onDismiss = { videoPlayerUrl = null })
    }
}
