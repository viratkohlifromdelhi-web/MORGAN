package com.example.strikepitch

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChatRoom
import com.example.data.FeedbackManager
import com.example.data.UserProfile
import com.example.data.VoiceCallManager
import com.example.games.GameWaitingRoomView
import com.example.games.WaitingRoomChatMessage
import com.example.games.WaitingRoomSeat
import com.example.ui.components.MorganPillButton
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.safeCutoutTopPadding

/**
 * Full-screen host for 2-player online **Strike Pitch**:
 * - While `status == waiting`: displays Morgan's shared [GameWaitingRoomView] with Invite Friends,
 *   live RTDB chat, Agora Voice, and Host Kickoff button.
 * - While `status == playing`: launches the hardware-accelerated [StrikePitchGameScreen] Pitch WebView
 *   synced in real time over RTDB between Host (P1) and Guest (P2).
 */
@Composable
fun StrikePitchOnlineOverlay(
    uiState: StrikePitchOnlineUiState,
    repository: StrikePitchRepository,
    currentUserId: String,
    currentUserName: String,
    availableChats: List<ChatRoom>,
    directoryUsers: List<UserProfile>,
    onStartMatch: () -> Unit,
    onSendChatMessage: (text: String, stickerId: String) -> Unit,
    onSendInviteToChat: (chatId: String, roomCode: String) -> Unit,
    onMinimizeToChat: () -> Unit,
    onLeaveRoom: () -> Unit,
    onCopyCodeFeedback: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val context = LocalContext.current
    val room = uiState.room
    var showInviteSheet by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (room != null && room.meta.statusEnum == StrikePitchRoomStatus.PLAYING) {
            showLeaveDialog = true
        } else {
            onLeaveRoom()
        }
    }

    if (room == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.canvas)
                .safeCutoutTopPadding(extraTop = 10.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = colors.primary)
                Text(
                    text = "Connecting to Strike Pitch #${uiState.activeRoomCode.orEmpty()}...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                MorganPillButton(text = "Leave Room", onClick = onLeaveRoom)
            }
        }
        return
    }

    if (room.meta.statusEnum == StrikePitchRoomStatus.CLOSED) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.canvas)
                .safeCutoutTopPadding(extraTop = 10.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = room.meta.closedReason.ifBlank { "Strike Pitch room closed." },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                MorganPillButton(text = "Back to Games", onClick = onLeaveRoom)
            }
        }
        return
    }

    if (room.meta.statusEnum == StrikePitchRoomStatus.WAITING) {
        val hostPlayer = room.players[room.meta.hostUid] ?: room.orderedPlayers.firstOrNull()
        val stadium = room.meta.stadiumEnum
        val p1Club = StrikePitchClub.fromCode(room.meta.p1Club, StrikePitchClub.REAL_MADRID)
        val p2Club = StrikePitchClub.fromCode(room.meta.p2Club, StrikePitchClub.BARCELONA)
        val seats = remember(room.players, room.meta.hostUid) {
            room.orderedPlayers.map { p ->
                val club = p.club
                WaitingRoomSeat(
                    uid = p.uid,
                    displayName = p.bestName,
                    avatarUrl = p.avatarUrl,
                    teamColor = Color(club.primaryHex),
                    isHost = p.uid == room.meta.hostUid,
                    badgeText = club.tag
                )
            }
        }
        val waitingMessages = remember(room.chat) {
            room.chat.map {
                WaitingRoomChatMessage(
                    id = it.id,
                    senderUid = it.senderUid,
                    senderName = it.senderName,
                    text = it.text,
                    stickerId = it.stickerId,
                    isSystem = it.isSystem,
                    timestamp = it.timestamp
                )
            }
        }
        val voiceChannelId = remember(room.meta.roomCode) {
            VoiceCallManager.sanitizeChannelId("strike_${room.meta.roomCode.uppercase()}")
        }
        GameWaitingRoomView(
            gameTitle = "Strike Pitch",
            configPill = "${p1Club.tag} vs ${p2Club.tag} · ${stadium.label}",
            roomCode = room.meta.roomCode,
            voiceChannelId = voiceChannelId,
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            hostUid = room.meta.hostUid,
            hostName = hostPlayer?.bestName ?: "Host",
            maxPlayers = 2,
            seats = seats,
            messages = waitingMessages,
            autoStartsOnFull = false,
            onBack = onMinimizeToChat,
            onInviteFriends = { showInviteSheet = true },
            onSendMessage = onSendChatMessage,
            onStartMatch = onStartMatch,
            onLeaveRoom = onLeaveRoom,
            onCopyCodeFeedback = onCopyCodeFeedback,
            modifier = modifier
        )

        if (showInviteSheet) {
            StrikePitchInviteFriendSheet(
                roomCode = room.meta.roomCode,
                currentUserId = currentUserId,
                availableChats = availableChats,
                directoryUsers = directoryUsers,
                onInviteChat = { chatId ->
                    onSendInviteToChat(chatId, room.meta.roomCode)
                    Toast.makeText(context, "Strike Pitch invite sent!", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showInviteSheet = false }
            )
        }
        return
    }

    val onlineRole = if (room.meta.hostUid == currentUserId) {
        StrikePitchOnlineRole.HOST
    } else {
        StrikePitchOnlineRole.GUEST
    }
    val launchConfig = remember(room.meta, onlineRole) {
        StrikePitchLaunchConfig(
            mode = StrikePitchMode.TWO_PLAYER,
            difficulty = StrikePitchDifficulty.PRO,
            stadium = room.meta.stadiumEnum,
            p1Club = StrikePitchClub.fromCode(room.meta.p1Club, StrikePitchClub.REAL_MADRID),
            p2Club = StrikePitchClub.fromCode(room.meta.p2Club, StrikePitchClub.BARCELONA),
            powerUpsEnabled = room.meta.powerUps,
            autoStart = true,
            onlineRole = onlineRole,
            roomCode = room.meta.roomCode
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        StrikePitchGameScreen(
            launchConfig = launchConfig,
            onExit = { showLeaveDialog = true },
            repository = repository,
            isRealtimeConnected = uiState.isConnected,
            modifier = Modifier.fillMaxSize()
        )

        if (showLeaveDialog) {
            AlertDialog(
                onDismissRequest = { showLeaveDialog = false },
                title = {
                    Text(
                        text = "Leave Strike Pitch?",
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = { Text("Leaving will end this online 2P match for both players.") },
                confirmButton = {
                    Button(
                        onClick = {
                            showLeaveDialog = false
                            onLeaveRoom()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                    ) {
                        Text("Leave Match")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLeaveDialog = false }) {
                        Text("Stay")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StrikePitchInviteFriendSheet(
    roomCode: String,
    currentUserId: String,
    availableChats: List<ChatRoom>,
    directoryUsers: List<UserProfile>,
    onInviteChat: (chatId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val friends = remember(directoryUsers, currentUserId) {
        directoryUsers.filter { (it.uid.ifBlank { it.id }) != currentUserId && !it.hiddenFromWorld }
    }
    val groups = remember(availableChats) {
        availableChats.filter { it.isGroup && !it.isDemoChat }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Invite to Strike Pitch #$roomCode",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            ) {
                items(groups.take(10), key = { "grp_${it.id}" }) { chat ->
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onInviteChat(chat.id)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MorganSquircleAvatar(
                                name = chat.displayTitle(currentUserId),
                                photoUrl = chat.groupIconUrl,
                                size = 36.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chat.displayTitle(currentUserId),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Group Chat · ${chat.participantIds.size} members",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send invite",
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                items(friends.take(25), key = { "usr_${it.uid.ifBlank { it.id }}" }) { user ->
                    val targetUid = user.uid.ifBlank { user.id }
                    val matchingDm = availableChats.firstOrNull { !it.isGroup && targetUid in it.participantIds }
                    if (matchingDm != null) {
                        Surface(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onInviteChat(matchingDm.id)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MorganSquircleAvatar(
                                    name = user.displayName.ifBlank { user.username },
                                    photoUrl = user.photoURL,
                                    size = 36.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName.ifBlank { user.username },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (user.username.isNotBlank()) {
                                        Text(
                                            text = "@${user.username}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send invite",
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
