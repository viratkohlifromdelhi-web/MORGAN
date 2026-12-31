package com.example.ludo.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ludo.desktop.*
import java.util.Locale

private enum class VaultTab(val label: String) {
    COMMUNITY("Community Tracks"),
    CLOUD_RECORDINGS("Cloud Recordings"),
    LOCAL_RECORDINGS("This PC")
}

@Composable
fun DesktopMusicVaultScreen(
    session: SavedDesktopSession?,
    tracks: List<DesktopSharedTrack>,
    cloudRecordings: List<DesktopVaultRecording>,
    localRecordings: List<DesktopVaultRecording>,
    bridgeState: BridgeLiveState,
    activeOnlineRoomCode: String?,
    isLoading: Boolean,
    statusMessage: String?,
    onRefresh: () -> Unit,
    onPlayTrack: (DesktopSharedTrack, Boolean) -> Unit, // asRoomDj
    onPlayRecording: (DesktopVaultRecording) -> Unit,
    onTogglePause: () -> Unit,
    onStopAudio: () -> Unit,
    onSeekAudio: (Double) -> Unit,
    onSetVolume: (Double) -> Unit,
    onDownloadTrack: (DesktopSharedTrack) -> Unit,
    onDeleteTrackAsAdmin: (DesktopSharedTrack) -> Unit,
    onOpenCompanion: () -> Unit,
    onRequestSignIn: () -> Unit,
    onTypingChanged: (Boolean) -> Unit
) {
    val palette = LocalNothingPalette.current
    var activeTab by remember { mutableStateOf(VaultTab.COMMUNITY) }
    var search by remember { mutableStateOf("") }
    var volume by remember { mutableStateOf(0.8f) }
    val isAdmin = DesktopMusicVaultRepository.isVaultAdmin(session?.uid)

    val filteredTracks = remember(tracks, search) {
        val q = search.trim().lowercase(Locale.US)
        if (q.isEmpty()) tracks else tracks.filter {
            it.title.lowercase(Locale.US).contains(q) ||
                it.artist.lowercase(Locale.US).contains(q) ||
                it.uploadedByUsername.lowercase(Locale.US).contains(q)
        }
    }

    DisposableEffect(Unit) {
        onDispose { onTypingChanged(false) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surfaceCard)
                .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(palette.nothingRed))
                Column {
                    Text("MUSIC VAULT", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp), color = palette.inkPrimary)
                    Text(
                        "Streams MP3, M4A, AAC, WAV, FLAC & OGG via local Audio Bridge",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onOpenCompanion, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("AUDIO WINDOW", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh vault", tint = palette.inkPrimary)
                }
            }
        }

        // Tabs & Search Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VaultTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.inkPrimary else palette.surfaceCard)
                            .border(1.dp, if (selected) palette.inkPrimary else palette.hairline, RoundedCornerShape(10.dp))
                            .clickable { activeTab = tab }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) palette.surfaceCard else palette.inkPrimary
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (activeTab == VaultTab.COMMUNITY) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search title, artist, @user", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(260.dp).onFocusChanged { onTypingChanged(it.isFocused) }
                )
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = palette.nothingRedText)
        }

        // Main Content Card
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surfaceCard)
                .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            if (session == null && activeTab != VaultTab.LOCAL_RECORDINGS) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.LibraryMusic, null, tint = palette.nothingRed, modifier = Modifier.size(36.dp))
                        Text("Sign in to browse Morgan's shared Music Vault.", style = MaterialTheme.typography.bodyMedium, color = palette.inkSecondary)
                        Button(
                            onClick = onRequestSignIn,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.surfaceCard)
                        ) { Text("SIGN IN", style = MaterialTheme.typography.labelMedium) }
                    }
                }
            } else if (isLoading && filteredTracks.isEmpty() && cloudRecordings.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            } else {
                when (activeTab) {
                    VaultTab.COMMUNITY -> {
                        if (filteredTracks.isEmpty()) {
                            EmptyVaultNotice("No tracks found in Community Music Vault.")
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(filteredTracks, key = { it.id }) { track ->
                                    val isCurrent = bridgeState.audioTrackId == track.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isCurrent) palette.nothingRedDim else palette.surfaceLow)
                                            .border(1.dp, if (isCurrent) palette.nothingRed else palette.hairline, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        IconButton(
                                            onClick = { if (isCurrent) onTogglePause() else onPlayTrack(track, false) }
                                        ) {
                                            Icon(
                                                if (isCurrent && bridgeState.audioPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                                contentDescription = "Play ${track.title}",
                                                tint = if (isCurrent) palette.nothingRed else palette.inkPrimary,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    track.title,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                                    color = palette.inkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(palette.surfaceCard)
                                                        .border(1.dp, palette.hairline, RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(track.fileExtension.uppercase(Locale.US), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = palette.inkSecondary)
                                                }
                                            }
                                            Text(
                                                "${track.artist} · @${track.uploadedByUsername} · ${track.formattedDuration}" +
                                                    (if (track.formattedSize.isNotBlank()) " · ${track.formattedSize}" else "") +
                                                    " · ${track.playCount} plays",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.inkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!activeOnlineRoomCode.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = { onPlayTrack(track, true) },
                                                modifier = Modifier.height(36.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp)
                                            ) {
                                                Text("DJ IN ROOM", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        IconButton(onClick = { onDownloadTrack(track) }) {
                                            Icon(Icons.Default.Download, contentDescription = "Save to Downloads", tint = palette.inkSecondary)
                                        }
                                        if (isAdmin) {
                                            IconButton(onClick = { onDeleteTrackAsAdmin(track) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Admin delete track", tint = palette.nothingRedText)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    VaultTab.CLOUD_RECORDINGS, VaultTab.LOCAL_RECORDINGS -> {
                        val list = if (activeTab == VaultTab.CLOUD_RECORDINGS) cloudRecordings else localRecordings
                        if (list.isEmpty()) {
                            EmptyVaultNotice(
                                if (activeTab == VaultTab.LOCAL_RECORDINGS) {
                                    "Drop audio files into ${DesktopMusicVaultRepository.localRecordingsDir()} to play them here."
                                } else {
                                    "No cloud game recordings synced yet."
                                }
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(list, key = { it.id }) { rec ->
                                    val isCurrent = bridgeState.audioTrackId == rec.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isCurrent) palette.nothingRedDim else palette.surfaceLow)
                                            .border(1.dp, if (isCurrent) palette.nothingRed else palette.hairline, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        IconButton(onClick = { if (isCurrent) onTogglePause() else onPlayRecording(rec) }) {
                                            Icon(
                                                if (isCurrent && bridgeState.audioPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                                contentDescription = "Play ${rec.title}",
                                                tint = if (isCurrent) palette.nothingRed else palette.inkPrimary,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(rec.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = palette.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${rec.gameType}" + (if (rec.roomCode.isNotBlank()) " #${rec.roomCode}" else "") +
                                                    " · ${rec.recordedByUsername} · ${rec.formattedDuration} · ${rec.fileExtension.uppercase(Locale.US)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.inkSecondary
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

        // Docked Now-Playing Mini Bar
        if (bridgeState.audioTitle.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surfaceCard)
                    .border(1.dp, palette.hairlineStrong, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (bridgeState.audioPlaying) palette.nothingRed else palette.inkTertiary))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bridgeState.audioTitle, style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp), color = palette.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bridgeState.audioArtist.ifBlank { "Music Vault" }, style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                    }
                    Text(
                        "${fmtSec(bridgeState.audioPositionSec)} / ${fmtSec(bridgeState.audioDurationSec)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkSecondary
                    )
                    Icon(Icons.Default.VolumeUp, contentDescription = null, tint = palette.inkSecondary, modifier = Modifier.size(18.dp))
                    Slider(
                        value = volume,
                        onValueChange = { volume = it; onSetVolume(it.toDouble()) },
                        modifier = Modifier.width(96.dp)
                    )
                    IconButton(onClick = onTogglePause) {
                        Icon(if (bridgeState.audioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = palette.inkPrimary)
                    }
                    IconButton(onClick = onStopAudio) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = palette.inkSecondary)
                    }
                }
                if (bridgeState.audioDurationSec > 0.0) {
                    Slider(
                        value = bridgeState.audioPositionSec.coerceIn(0.0, bridgeState.audioDurationSec).toFloat(),
                        onValueChange = { onSeekAudio(it.toDouble()) },
                        valueRange = 0f..bridgeState.audioDurationSec.toFloat(),
                        modifier = Modifier.fillMaxWidth().height(20.dp)
                    )
                }
                if (bridgeState.audioError.isNotBlank()) {
                    Text(bridgeState.audioError, style = MaterialTheme.typography.bodySmall, color = palette.nothingRedText)
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultNotice(text: String) {
    val palette = LocalNothingPalette.current
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = palette.inkSecondary)
    }
}

private fun fmtSec(sec: Double): String {
    val total = sec.toInt().coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
