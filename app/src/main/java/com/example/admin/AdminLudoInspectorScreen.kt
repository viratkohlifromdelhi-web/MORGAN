package com.example.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.ludo.LudoBoardCanvas
import com.example.ludo.LudoSeat
import com.example.ui.theme.AdminGoldAccent
import com.example.ui.theme.MorganCard
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirGradientAmber
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Super Admin Live Ludo Room Spectator & Live Controls screen.
 * Streams real-time board state, player presence, and in-game chat from RTDB,
 * with optional next-dice override, Token Shield toggle, and Force-Close Room action.
 */
@Composable
fun AdminLudoInspectorScreen(
    roomCode: String,
    inspectorRepo: AdminInspectorRepository,
    onClose: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val chatColors = MorganThemeDefaults.chatColors

    var liveState by remember(roomCode) { mutableStateOf<AdminLudoRoomLiveState?>(null) }
    var isLoading by remember(roomCode) { mutableStateOf(true) }
    var errorText by remember(roomCode) { mutableStateOf<String?>(null) }
    var showCloseRoomConfirm by remember { mutableStateOf(false) }

    val timeFmt = remember { SimpleDateFormat("hh:mm:ss a", Locale.getDefault()) }

    BackHandler(enabled = true) { onClose() }

    LaunchedEffect(roomCode) {
        ActivityLogger.log(
            eventType = ActivityLogEvent.ADMIN_GAME_INSPECTED,
            screen = "AdminLudoInspector",
            payload = mapOf("roomCode" to roomCode)
        )
        inspectorRepo.observeLudoRoomLive(roomCode).collect { res ->
            isLoading = false
            res.onSuccess { state ->
                liveState = state
                errorText = if (state == null) "Room $roomCode has ended or been removed." else null
            }.onFailure { err ->
                errorText = err.localizedMessage ?: "Couldn't spectate room $roomCode."
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_ludo_inspector_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, chatColors.hairlineBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_ludo_inspector_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.close_desc),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Room $roomCode",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            liveState?.snapshot?.meta?.status?.let { st ->
                                Surface(
                                    shape = CircleShape,
                                    color = AdminGoldAccent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = st.wire.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = AdminGoldAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Live Spectator • Turn: ${
                                liveState?.snapshot?.game?.turnSeat?.let { LudoSeat.fromIndex(it).label } ?: "—"
                            } • Dice: ${liveState?.snapshot?.game?.diceValue ?: 0}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = NoirGradientAmber.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, NoirGradientAmber.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = NoirGradientAmber,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = NoirGradientAmber
                            )
                        }
                    }
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (liveState == null || !errorText.isNullOrBlank()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = errorText ?: "Room unavailable.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                val state = liveState!!
                val snap = state.snapshot
                val controlsAndChat: @Composable (Modifier) -> Unit = { paneMod ->
                    Column(
                        modifier = paneMod
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Players & Live Controls
                        MorganCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Casino,
                                        contentDescription = null,
                                        tint = AdminGoldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Live Room Controls (${snap.orderedPlayers.size}/${snap.meta.maxPlayers} players)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }

                                snap.orderedPlayers.forEach { player ->
                                    val seatEnum = player.seatEnum
                                    val isTurn = snap.game.turnSeat == player.seat
                                    val queuedDice = state.adminOverrides.nextDice[player.seat]
                                    val isShielded = player.seat in state.adminOverrides.shieldedSeats

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(
                                            width = if (isTurn) 1.5.dp else 1.dp,
                                            color = if (isTurn) seatEnum.color else chatColors.hairlineBorder
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(12.dp)
                                                            .clip(CircleShape)
                                                            .background(seatEnum.color)
                                                    )
                                                    Text(
                                                        text = "${seatEnum.label} • ${player.handle}",
                                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(if (player.online) Color(0xFF22C55E) else Color.Gray)
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Shield,
                                                        contentDescription = "Token shield",
                                                        tint = if (isShielded) AdminGoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Switch(
                                                        checked = isShielded,
                                                        onCheckedChange = { checked ->
                                                            scope.launch {
                                                                inspectorRepo.setRoomTokenShield(roomCode, player.seat, checked)
                                                                    .onSuccess {
                                                                        onShowSnackbar("${seatEnum.label} Shield ${if (checked) "ON" else "OFF"}")
                                                                    }
                                                                    .onFailure { err ->
                                                                        onShowSnackbar(err.localizedMessage ?: "Shield update failed")
                                                                    }
                                                            }
                                                        }
                                                    )
                                                }
                                            }

                                            // Next Dice 1..6 Override Row
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Next:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                (1..6).forEach { value ->
                                                    val selected = queuedDice == value
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (selected) seatEnum.color else MaterialTheme.colorScheme.surfaceContainer,
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (selected) seatEnum.color else chatColors.hairlineBorder
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(34.dp)
                                                            .clickable {
                                                                val next = if (selected) null else value
                                                                scope.launch {
                                                                    inspectorRepo.setRoomNextDiceOverride(roomCode, player.seat, next)
                                                                        .onSuccess {
                                                                            onShowSnackbar(
                                                                                if (next == null) "Cleared ${seatEnum.label} dice override"
                                                                                else "Queued $next for ${seatEnum.label}"
                                                                            )
                                                                        }
                                                                        .onFailure { err ->
                                                                            onShowSnackbar(err.localizedMessage ?: "Dice override failed")
                                                                        }
                                                                }
                                                            }
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(
                                                                text = value.toString(),
                                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { showCloseRoomConfirm = true },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("admin_force_close_room_button")
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Force-Close / Clean Up Room", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Live In-Game Chat (Read-Only)
                        MorganCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Live In-Game Chat (${state.chatMessages.size})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                if (state.chatMessages.isEmpty()) {
                                    Text(
                                        text = "No in-game chat messages yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 220.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp)
                                    ) {
                                        items(state.chatMessages, key = { it.id }) { msg ->
                                            val seatColor = LudoSeat.fromIndex(msg.seat).color
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(seatColor)
                                                )
                                                Text(
                                                    text = "${msg.senderName}: ${msg.text}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (msg.ts > 0L) {
                                                    Text(
                                                        text = timeFmt.format(Date(msg.ts)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            HorizontalDivider(
                                                color = chatColors.hairlineBorder.copy(alpha = 0.5f),
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val isWide = maxWidth >= 840.dp
                    if (isWide) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1.1f)
                                    .fillMaxHeight()
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                LudoBoardCanvas(
                                    game = snap.game,
                                    activeSeats = snap.activeSeats,
                                    mySeat = null,
                                    isMyMovePhase = false,
                                    validTokenIndices = emptyList(),
                                    onTokenTapped = {},
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .aspectRatio(1f)
                                )
                            }
                            controlsAndChat(Modifier.weight(0.9f).fillMaxHeight())
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                LudoBoardCanvas(
                                    game = snap.game,
                                    activeSeats = snap.activeSeats,
                                    mySeat = null,
                                    isMyMovePhase = false,
                                    validTokenIndices = emptyList(),
                                    onTokenTapped = {},
                                    modifier = Modifier
                                        .fillMaxWidth(0.92f)
                                        .aspectRatio(1f)
                                )
                            }
                            controlsAndChat(Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
            }
        }
    }

    if (showCloseRoomConfirm) {
        AlertDialog(
            onDismissRequest = { showCloseRoomConfirm = false },
            title = { Text("Force-Close Room $roomCode?") },
            text = {
                Text("This permanently deletes the room from Realtime Database and disconnects any remaining players.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCloseRoomConfirm = false
                        scope.launch {
                            inspectorRepo.forceCloseLudoRoom(roomCode)
                                .onSuccess {
                                    ActivityLogger.log(
                                        eventType = ActivityLogEvent.ADMIN_ROOM_CLOSED,
                                        screen = "AdminLudoInspector",
                                        payload = mapOf("roomCode" to roomCode)
                                    )
                                    onShowSnackbar("Room $roomCode closed")
                                    onClose()
                                }
                                .onFailure { err ->
                                    onShowSnackbar(err.localizedMessage ?: "Couldn't close room")
                                }
                        }
                    }
                ) {
                    Text("Force Close", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseRoomConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
