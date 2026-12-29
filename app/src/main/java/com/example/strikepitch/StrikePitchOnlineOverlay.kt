package com.example.strikepitch

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.theme.nothingTokensFor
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * - While `status == waiting`: displays Morgan's shared [GameWaitingRoomView] with live Club & Kit
 *   switching, Invite Friends (DMs, Groups, and direct World friend invites), RTDB chat, Agora Voice,
 *   and Host Kickoff.
 * - While `status == playing` or `status == finished`: renders the pure native 60fps
 *   [StrikePitchGameScreen] Canvas arena synced over RTDB with Guest perspective mirroring,
 *   post-match Shots/Saves summary, and symmetric rematch voting.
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
    onSwitchClubKit: (StrikePitchClub, StrikePitchKitStyle) -> Unit = { _, _ -> },
    onSendChatMessage: (text: String, stickerId: String) -> Unit,
    onSendReaction: (emoji: String) -> Unit = {},
    onSendInviteToChat: (chatId: String, roomCode: String) -> Unit,
    onSendDirectInvite: (targetUid: String) -> Unit = {},
    onFinishOnlineMatch: (
        winnerUid: String,
        p1Score: Int,
        p2Score: Int,
        p1Shots: Int,
        p2Shots: Int,
        p1Saves: Int,
        p2Saves: Int,
        reason: String
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRequestRematch: () -> Unit = {},
    onRecordStats: (
        matchId: String,
        opponentName: String,
        myScore: Int,
        opponentScore: Int,
        shots: Int,
        saves: Int,
        stadiumLabel: String,
        formatBadge: String,
        isOnline: Boolean
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onPingMeasured: (Int?) -> Unit = {},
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
        val st = room?.meta?.statusEnum
        if (st == StrikePitchRoomStatus.PLAYING || st == StrikePitchRoomStatus.FINISHED) {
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
                NothingMatrixLoader(
                    sizeDp = 28.dp,
                    tokens = nothingTokensFor(colors.isDark).copy(
                        inkPrimary = colors.primary,
                        nothingRed = colors.primary
                    )
                )
                Text(
                    text = "Connecting to Strike Pitch #${uiState.activeRoomCode.orEmpty()}...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                MorganPillButton(
                    text = "Leave Room",
                    onClick = onLeaveRoom,
                    modifier = Modifier.testTag("strike_connecting_leave_button")
                )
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Text(
                    text = room.meta.closedReason.ifBlank { "Strike Pitch room closed." },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                MorganPillButton(
                    text = "Back to Games",
                    onClick = onLeaveRoom,
                    modifier = Modifier.testTag("strike_closed_back_button")
                )
            }
        }
        return
    }

    if (room.meta.statusEnum == StrikePitchRoomStatus.WAITING) {
        val hostPlayer = room.players[room.meta.hostUid] ?: room.orderedPlayers.firstOrNull()
        val myPlayer = room.players[currentUserId]
        val stadium = room.meta.stadiumEnum
        val format = room.meta.matchFormatEnum
        val p1Kit = room.meta.p1KitStyle
        val p2Kit = room.meta.p2KitStyle
        val kitClash = p1Kit.primaryHex == p2Kit.primaryHex
        val myCurrentClub = myPlayer?.club ?: if (currentUserId == room.meta.hostUid) {
            StrikePitchClub.fromCode(room.meta.p1Club, StrikePitchClub.REAL_MADRID)
        } else {
            StrikePitchClub.fromCode(room.meta.p2Club, StrikePitchClub.BARCELONA)
        }

        val seats = remember(room.players, room.meta.hostUid) {
            room.orderedPlayers.map { p ->
                val kit = p.kitStyle
                WaitingRoomSeat(
                    uid = p.uid,
                    displayName = p.bestName,
                    avatarUrl = p.avatarUrl,
                    teamColor = Color(kit.primaryHex),
                    isHost = p.uid == room.meta.hostUid,
                    badgeText = kit.tag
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
            gameTitle = "⚽ Strike Pitch",
            configPill = "${p1Kit.tag} vs ${p2Kit.tag} · ${format.shortBadge} · ${stadium.label}",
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
            extraHeaderContent = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Switch Your Club Kit",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textSecondary
                        )
                        if (kitClash) {
                            Text(
                                text = "Kit clash · pick another color",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = colors.accentGold
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StrikePitchClub.standardClubs, key = { "wr_club_${it.code}" }, contentType = { "club" }) { club ->
                            val selected = myCurrentClub == club
                            val kit = remember(club) { StrikePitchKitStyle.fromClub(club) }
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiSelect()
                                    onSwitchClubKit(club, kit)
                                },
                                shape = CircleShape,
                                color = if (selected) Color(kit.primaryHex).copy(alpha = 0.22f) else colors.surfaceElevated,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) Color(kit.primaryHex) else colors.hairline.copy(alpha = 0.7f)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("waiting_room_club_${club.code}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(kit.primaryHex))
                                            .border(1.5.dp, Color(kit.secondaryHex), CircleShape)
                                    )
                                    Text(
                                        text = club.tag,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = if (selected) colors.textPrimary else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            },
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
                onDirectInviteUser = { targetUid ->
                    onSendDirectInvite(targetUid)
                    Toast.makeText(context, "Live game invite sent!", Toast.LENGTH_SHORT).show()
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
            matchFormat = room.meta.matchFormatEnum,
            stadium = room.meta.stadiumEnum,
            p1Club = StrikePitchClub.fromCode(room.meta.p1Club, StrikePitchClub.REAL_MADRID),
            p2Club = StrikePitchClub.fromCode(room.meta.p2Club, StrikePitchClub.BARCELONA),
            p1Kit = room.meta.p1KitStyle,
            p2Kit = room.meta.p2KitStyle,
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
            room = room,
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            repository = repository,
            isRealtimeConnected = uiState.isConnected,
            pingMs = uiState.pingMs,
            onSendChatMessage = onSendChatMessage,
            onSendReaction = onSendReaction,
            onFinishOnlineMatch = onFinishOnlineMatch,
            onRequestRematch = onRequestRematch,
            onRecordStats = onRecordStats,
            onPingMeasured = onPingMeasured,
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
                text = { Text("Leaving will close this online 2P room for both players.") },
                confirmButton = {
                    Button(
                        onClick = {
                            showLeaveDialog = false
                            onLeaveRoom()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                        modifier = Modifier.testTag("strike_confirm_leave_button")
                    ) {
                        Text("Leave Match")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showLeaveDialog = false },
                        modifier = Modifier.testTag("strike_cancel_leave_button")
                    ) {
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
    onDirectInviteUser: (targetUid: String) -> Unit,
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
                    .height(320.dp)
            ) {
                items(groups.take(10), key = { "grp_${it.id}" }, contentType = { "group_invite" }) { chat ->
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onInviteChat(chat.id)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("strike_invite_group_${chat.id}")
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
                                contentDescription = "Send group invite",
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                items(friends.take(30), key = { "usr_${it.uid.ifBlank { it.id }}" }, contentType = { "friend_invite" }) { user ->
                    val targetUid = user.uid.ifBlank { user.id }
                    val matchingDm = availableChats.firstOrNull { !it.isGroup && targetUid in it.participantIds }
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            if (matchingDm != null) {
                                onInviteChat(matchingDm.id)
                            } else {
                                onDirectInviteUser(targetUid)
                            }
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("strike_invite_user_$targetUid")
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
                                val sub = buildString {
                                    if (user.username.isNotBlank()) append("@${user.username}")
                                    if (matchingDm == null) {
                                        if (isNotEmpty()) append(" · ")
                                        append("Direct live invite")
                                    }
                                }
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (matchingDm != null) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.NotificationsActive,
                                contentDescription = if (matchingDm != null) "Send DM invite" else "Send direct live invite",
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
