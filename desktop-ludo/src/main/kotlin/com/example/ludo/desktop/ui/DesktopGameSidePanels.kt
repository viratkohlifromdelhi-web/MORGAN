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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ludo.LudoSeat
import com.example.ludo.desktop.*

@Composable
fun InGameRoomChatPanel(
    messages: List<DesktopLudoChatMessage>,
    currentUid: String,
    isOnline: Boolean,
    onSendText: (text: String, isQuickEmoji: Boolean, replyToSender: String, replyToPreview: String) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNothingPalette.current
    var draft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<DesktopLudoChatMessage?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }

    DisposableEffect(Unit) {
        onDispose { onTypingChanged(false) }
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!isOnline) {
            Text(
                "Offline match — messages stay local.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkTertiary
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        Text("No messages yet. Say hi!", style = MaterialTheme.typography.bodySmall, color = palette.inkTertiary)
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderUid == currentUid
                val seatColor = LudoSeat.fromIndex(msg.seat).composeColor()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isMine) palette.nothingRedDim else palette.surfaceLow)
                        .border(1.dp, if (isMine) palette.nothingRed.copy(alpha = 0.45f) else palette.hairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(seatColor))
                            Text(
                                msg.senderName.ifBlank { LudoSeat.fromIndex(msg.seat).label },
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.Reply,
                            contentDescription = "Reply",
                            tint = palette.inkTertiary,
                            modifier = Modifier.size(13.dp).clickable { replyTarget = msg }
                        )
                    }
                    if (msg.replyToPreview.isNotBlank()) {
                        Text(
                            "↳ ${msg.replyToSender}: ${msg.replyToPreview}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = palette.inkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (msg.isStickerOrMedia) "Sticker / Media" else msg.text,
                        style = if (msg.isQuickEmoji) MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp) else MaterialTheme.typography.bodySmall,
                        color = palette.inkPrimary
                    )
                }
            }
        }

        // Quick emojis row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("🔥", "😂", "👏", "💀", "😤", "🙏").forEach { emoji ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceLow)
                        .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
                        .clickable { onSendText(emoji, true, "", "") }
                ) {
                    Text(emoji, fontSize = 15.sp)
                }
            }
        }

        replyTarget?.let { rep ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceLow)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Reply to ${rep.senderName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.Close, contentDescription = "Cancel", modifier = Modifier.size(14.dp).clickable { replyTarget = null })
            }
        }

        val sendNow = {
            val clean = draft.trim()
            if (clean.isNotEmpty()) {
                val rep = replyTarget
                onSendText(clean, false, rep?.senderName.orEmpty(), rep?.text?.take(60).orEmpty())
                draft = ""
                replyTarget = null
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(180) },
                placeholder = { Text("Room chat…", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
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
            IconButton(onClick = sendNow, enabled = draft.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send room message", tint = palette.nothingRed)
            }
        }
    }
}

@Composable
fun InGameVoicePanel(
    channelId: String,
    isOnline: Boolean,
    isAgoraConfigured: Boolean,
    isHost: Boolean,
    currentUid: String,
    participants: List<DesktopVoiceParticipant>,
    voiceControls: DesktopVoiceControls,
    bridgeState: BridgeLiveState,
    onJoinVoice: () -> Unit,
    onLeaveVoice: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleDeafen: () -> Unit,
    onToggleHostMute: (targetUid: String, muted: Boolean) -> Unit,
    onOpenCompanion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNothingPalette.current
    val inVoice = bridgeState.voiceStatus == "connected" || bridgeState.voiceStatus == "joining"
    val amHostMuted = currentUid in voiceControls.hostMutedUids

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Status pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (bridgeState.voiceStatus == "connected") palette.nothingRedDim else palette.surfaceLow)
                .border(1.dp, if (bridgeState.voiceStatus == "connected") palette.nothingRed else palette.hairline, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (bridgeState.voiceStatus == "connected") palette.nothingRed else palette.inkTertiary))
                Text(
                    when (bridgeState.voiceStatus) {
                        "connected" -> "VOICE LIVE"
                        "joining" -> "CONNECTING…"
                        "error" -> "VOICE ERROR"
                        else -> "VOICE IDLE"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (bridgeState.voiceStatus == "connected") palette.nothingRedText else palette.inkPrimary
                )
            }
            Text(
                if (isOnline) "Channel: $channelId" else "Offline — join an online room for voice",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (bridgeState.voiceError.isNotBlank()) {
                Text(bridgeState.voiceError, style = MaterialTheme.typography.bodySmall, color = palette.nothingRedText)
            } else if (!isAgoraConfigured && isOnline) {
                Text(
                    "Build missing AGORA_APP_ID / AGORA_APP_CERTIFICATE secrets — presence & host mute still sync live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
            }
        }

        if (isOnline) {
            if (!inVoice) {
                Button(
                    onClick = onJoinVoice,
                    enabled = isAgoraConfigured,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.nothingRed, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("JOIN VOICE CALL", style = MaterialTheme.typography.labelMedium)
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onToggleMute, modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(0.dp)) {
                        Icon(if (bridgeState.voiceMuted || amHostMuted) Icons.Default.MicOff else Icons.Default.Mic, null, modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(onClick = onToggleDeafen, modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(0.dp)) {
                        Icon(if (bridgeState.voiceDeafened) Icons.Default.HeadsetOff else Icons.Default.Headset, null, modifier = Modifier.size(16.dp))
                    }
                    Button(
                        onClick = onLeaveVoice,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.nothingRed, contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(38.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Default.CallEnd, null, modifier = Modifier.size(16.dp))
                    }
                }
                OutlinedButton(onClick = onOpenCompanion, modifier = Modifier.fillMaxWidth().height(34.dp)) {
                    Text("OPEN VOICE WINDOW", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (amHostMuted) {
            Text("You are muted by the room host.", style = MaterialTheme.typography.labelSmall, color = palette.nothingRedText)
        }

        HorizontalDivider(color = palette.hairline)
        Text("IN VOICE (${participants.size})", style = MaterialTheme.typography.labelSmall, color = palette.inkTertiary)

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (participants.isEmpty()) {
                item {
                    Text("Nobody in voice yet.", style = MaterialTheme.typography.bodySmall, color = palette.inkTertiary)
                }
            }
            items(participants, key = { it.uid }) { p ->
                val isSpeaking = p.agoraUid in bridgeState.speakingAgoraUids
                val isHostMuted = p.uid in voiceControls.hostMutedUids
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSpeaking) palette.nothingRedDim else palette.surfaceLow)
                        .border(1.dp, if (isSpeaking) palette.nothingRed else palette.hairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (isSpeaking) palette.nothingRed else if (isHostMuted) palette.inkTertiary else Color(0xFF16A34A)))
                        Text(p.displayName, style = MaterialTheme.typography.bodySmall, color = palette.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (isHost && p.uid != currentUid) {
                        IconButton(onClick = { onToggleHostMute(p.uid, !isHostMuted) }) {
                            Icon(
                                if (isHostMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = if (isHostMuted) "Unmute player" else "Host mute player",
                                tint = if (isHostMuted) palette.nothingRedText else palette.inkSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else if (isHostMuted) {
                        Icon(Icons.Default.MicOff, contentDescription = "Muted by host", tint = palette.nothingRedText, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}
