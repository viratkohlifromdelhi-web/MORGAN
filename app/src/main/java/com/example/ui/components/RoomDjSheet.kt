package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.DjTrack
import com.example.data.FeedbackManager
import com.example.data.LocalDjControlState
import com.example.data.RoomDjRepository
import com.example.data.RoomDjState
import com.example.data.VoiceCallManager
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * High-craft ModalBottomSheet for Morgan's Agora Room DJ with 3 tabs:
 * **Vault** (Community MP3s) | **Live Radio** (Radio Browser) | **On-Demand** (Audius).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomDjSheet(
    djUsername: String,
    roomDjState: RoomDjState?,
    palette: RoomDjPalette,
    onDismiss: () -> Unit,
    initialSource: DjSourceType = DjSourceType.VAULT
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDj by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val isInActiveVoice = voiceState.isInVoice

    var activeSource by remember(initialSource) { mutableStateOf(initialSource) }
    var selectedRadioChip by remember { mutableStateOf(RoomDjRepository.RADIO_MOOD_CHIPS.first()) }
    var selectedAudiusChip by remember { mutableStateOf(RoomDjRepository.AUDIUS_MOOD_CHIPS.first()) }
    var searchQuery by remember { mutableStateOf("") }
    var refreshNonce by remember { mutableIntStateOf(0) }

    var tracks by remember { mutableStateOf<List<DjTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(localDj.toastMessage) {
        val msg = localDj.toastMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        VoiceCallManager.clearDjToast()
    }

    // 350 ms debounced online catalog fetch across Radio Browser & Audius.
    LaunchedEffect(activeSource, selectedRadioChip, selectedAudiusChip, searchQuery, refreshNonce) {
        if (activeSource == DjSourceType.VAULT) {
            isLoading = false
            errorMessage = null
            return@LaunchedEffect
        }
        isLoading = true
        errorMessage = null
        if (searchQuery.isNotBlank()) {
            delay(350L)
        }
        val force = refreshNonce > 0
        val result = when (activeSource) {
            DjSourceType.RADIO -> RoomDjRepository.fetchRadioStations(
                categoryTag = selectedRadioChip.apiValue,
                searchQuery = searchQuery,
                forceRefresh = force
            )
            DjSourceType.AUDIUS -> RoomDjRepository.fetchAudiusTracks(
                genreChip = selectedAudiusChip.apiValue,
                searchQuery = searchQuery,
                forceRefresh = force
            )
            DjSourceType.VAULT -> Result.success(emptyList())
        }
        result.fold(
            onSuccess = { list ->
                tracks = list
                errorMessage = null
            },
            onFailure = { err ->
                tracks = emptyList()
                errorMessage = err.message ?: "Could not load streams right now."
            }
        )
        isLoading = false
    }

    val isBroadcasting = localDj.isBroadcasting || (roomDjState?.isActive == true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.sheetBg,
        contentColor = palette.textPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sheetBg)
                    .border(
                        width = 0.dp,
                        color = Color.Transparent
                    )
                    .padding(top = 10.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(palette.textSecondary.copy(alpha = 0.35f))
                )
            }
        },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("room_dj_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .border(
                    width = 1.dp,
                    color = palette.borderSubtle,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                )
                .navigationBarsPadding()
        ) {
            // 1. Header: Title + Live Broadcasting Badge + Close Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Room DJ",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 21.sp
                            ),
                            color = palette.textPrimary
                        )
                        if (isBroadcasting) {
                            Surface(
                                shape = CircleShape,
                                color = palette.accentSoft,
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                    )
                                    Text(
                                        text = "BROADCASTING TO ROOM",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 9.5.sp,
                                            letterSpacing = 0.5.sp
                                        ),
                                        color = palette.accent
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "Stream live radio & tracks directly into voice chat",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = palette.textSecondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                IconButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("room_dj_close_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.cardBg)
                            .border(1.dp, palette.borderSubtle, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Room DJ",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 2. 3-Tab Segmented Source Switcher: Vault | Live Radio | On-Demand
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.cardBg)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DjSegmentTab(
                    label = "Vault",
                    icon = Icons.Rounded.LibraryMusic,
                    selected = activeSource == DjSourceType.VAULT,
                    palette = palette,
                    onClick = {
                        if (activeSource != DjSourceType.VAULT) {
                            FeedbackManager.playUiTap()
                            activeSource = DjSourceType.VAULT
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("room_dj_tab_vault")
                )
                DjSegmentTab(
                    label = "Live Radio",
                    icon = Icons.Rounded.Radio,
                    selected = activeSource == DjSourceType.RADIO,
                    palette = palette,
                    onClick = {
                        if (activeSource != DjSourceType.RADIO) {
                            FeedbackManager.playUiTap()
                            activeSource = DjSourceType.RADIO
                            refreshNonce = 0
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("room_dj_tab_radio")
                )
                DjSegmentTab(
                    label = "On-Demand",
                    icon = Icons.Rounded.MusicNote,
                    selected = activeSource == DjSourceType.AUDIUS,
                    palette = palette,
                    onClick = {
                        if (activeSource != DjSourceType.AUDIUS) {
                            FeedbackManager.playUiTap()
                            activeSource = DjSourceType.AUDIUS
                            refreshNonce = 0
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("room_dj_tab_audius")
                )
            }

            if (activeSource == DjSourceType.VAULT) {
                MusicVaultTab(
                    djUsername = djUsername,
                    isInActiveVoice = isInActiveVoice,
                    localDj = localDj,
                    roomDjState = roomDjState,
                    palette = palette,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                // 3. Compact Pill Search Bar (Live Radio / Audius)
            Surface(
                shape = CircleShape,
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (activeSource == DjSourceType.RADIO) {
                                    "Search radio stations, Bollywood, Lo-Fi..."
                                } else {
                                    "Search Audius tracks, artists, beats..."
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = palette.textSecondary.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = palette.textPrimary,
                                fontSize = 13.5.sp
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("room_dj_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 4. Horizontal Scrollable Mood Chips
            val chips = if (activeSource == DjSourceType.RADIO) {
                RoomDjRepository.RADIO_MOOD_CHIPS
            } else {
                RoomDjRepository.AUDIUS_MOOD_CHIPS
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(chips, key = { "${activeSource.wireValue}_${it.label}" }) { chip ->
                    val isSelected = searchQuery.isBlank() && if (activeSource == DjSourceType.RADIO) {
                        selectedRadioChip == chip
                    } else {
                        selectedAudiusChip == chip
                    }
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            searchQuery = ""
                            refreshNonce = 0
                            if (activeSource == DjSourceType.RADIO) {
                                selectedRadioChip = chip
                            } else {
                                selectedAudiusChip = chip
                            }
                        },
                        shape = CircleShape,
                        color = if (isSelected) palette.accent else palette.cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) palette.accent else palette.borderSubtle
                        ),
                        modifier = Modifier.testTag("room_dj_chip_${chip.label.lowercase()}")
                    ) {
                        Text(
                            text = chip.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            ),
                            color = if (isSelected) palette.onAccent else palette.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // 5. Scrollable Station / Track List
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    isLoading -> {
                        DjTrackShimmerList(palette = palette)
                    }
                    errorMessage != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 28.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = errorMessage ?: "Unable to load music streams.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                onClick = { refreshNonce++ },
                                shape = CircleShape,
                                color = palette.accentSoft,
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Retry",
                                        tint = palette.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Retry",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = palette.accent
                                    )
                                }
                            }
                        }
                    }
                    tracks.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No stations or tracks found. Try another mood or keyword.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 20.dp,
                                end = 20.dp,
                                top = 4.dp,
                                bottom = 16.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(tracks, key = { "${it.sourceType.wireValue}_${it.id}" }) { track ->
                                val isCurrentLocal = localDj.activeTrack?.id == track.id
                                val isCurrentRoom = roomDjState?.trackId == track.id && roomDjState.isActive
                                val isCurrent = isCurrentLocal || isCurrentRoom
                                val isBufferingThis = isCurrentLocal && localDj.status == DjPlaybackStatus.BUFFERING
                                val isPlayingThis = (isCurrentLocal && localDj.status == DjPlaybackStatus.PLAYING) ||
                                    (!isCurrentLocal && isCurrentRoom && roomDjState?.isPlaying == true)

                                DjTrackRowCard(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isPlaying = isPlayingThis,
                                    isBuffering = isBufferingThis,
                                    palette = palette,
                                    onClick = {
                                        FeedbackManager.playUiTap()
                                        if (!isInActiveVoice) {
                                            Toast.makeText(
                                                context,
                                                "Join a game or voice chat to play as Room DJ",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else if (isCurrentLocal && (localDj.status == DjPlaybackStatus.PLAYING || localDj.status == DjPlaybackStatus.PAUSED)) {
                                            VoiceCallManager.togglePauseResume()
                                        } else {
                                            VoiceCallManager.playTrack(track = track, djUsername = djUsername)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
            } // end else (Live Radio / On-Demand)

            // 6. Sticky Bottom "DJ Deck" Bar
            DjDeckBar(
                localDj = localDj,
                roomDjState = roomDjState,
                palette = palette,
                onTogglePauseResume = {
                    FeedbackManager.playUiTap()
                    VoiceCallManager.togglePauseResume()
                },
                onStop = {
                    FeedbackManager.playUiTap()
                    VoiceCallManager.stopDj()
                },
                onVolumeChange = { newVolume ->
                    VoiceCallManager.setMusicVolume(newVolume)
                }
            )
        }
    }
}

@Composable
private fun DjSegmentTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    palette: RoomDjPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) palette.accent else Color.Transparent,
        animationSpec = tween(180),
        label = "dj_tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) palette.onAccent else palette.textSecondary,
        animationSpec = tween(180),
        label = "dj_tab_fg"
    )

    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                fontSize = 12.sp
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DjTrackRowCard(
    track: DjTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    palette: RoomDjPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) palette.cardActiveBg else palette.cardBg,
        border = BorderStroke(
            width = if (isCurrent) 1.4.dp else 1.dp,
            color = if (isCurrent) palette.accent.copy(alpha = 0.8f) else palette.borderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_dj_track_card_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 48.dp Cover Art or Gradient Radio/Music Emblem
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (track.isRadio) {
                                listOf(palette.accent.copy(alpha = 0.85f), Color(0xFF1F2A38))
                            } else {
                                listOf(Color(0xFF6366F1), palette.accent.copy(alpha = 0.8f))
                            }
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (track.isRadio) Icons.Rounded.Radio else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(22.dp)
                )
                if (track.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    color = if (isCurrent) palette.accent else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (track.isRadio) palette.accentSoft else palette.borderSubtle
                    ) {
                        Text(
                            text = if (track.isRadio) "LIVE" else RoomDjRepository.formatDuration(track.durationSec),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.5.sp
                            ),
                            color = if (track.isRadio) palette.accent else palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                    Text(
                        text = track.subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            when {
                isBuffering -> {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                isPlaying -> {
                    AnimatedEqualizerBars(
                        isPlaying = true,
                        barColor = palette.accent,
                        barWidth = 3.dp,
                        maxHeight = 18.dp
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isCurrent) palette.accent else palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play ${track.title}",
                            tint = if (isCurrent) palette.onAccent else palette.accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DjDeckBar(
    localDj: LocalDjControlState,
    roomDjState: RoomDjState?,
    palette: RoomDjPalette,
    onTogglePauseResume: () -> Unit,
    onStop: () -> Unit,
    onVolumeChange: (Int) -> Unit
) {
    val showLocalDeck = localDj.isBroadcasting && localDj.activeTrack != null
    val showRemoteDeck = !showLocalDeck && roomDjState != null && roomDjState.isActive

    AnimatedVisibility(
        visible = showLocalDeck || showRemoteDeck,
        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
    ) {
        Surface(
            color = palette.deckBg,
            border = BorderStroke(1.dp, palette.borderSubtle),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("room_dj_deck_bar")
        ) {
            if (showLocalDeck) {
                val track = localDj.activeTrack ?: return@Surface
                val isPlaying = localDj.status == DjPlaybackStatus.PLAYING
                val isBuffering = localDj.status == DjPlaybackStatus.BUFFERING

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SpinningVinylDisc(
                            artworkUrl = track.artworkUrl,
                            sourceType = track.sourceType,
                            isPlaying = isPlaying,
                            accentColor = palette.accent,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                            )
                            Text(
                                text = when {
                                    isBuffering -> "Buffering stream for room…"
                                    isPlaying -> "Live in voice · ${track.subtitle}"
                                    else -> "Paused · ${track.subtitle}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = if (isBuffering || isPlaying) palette.accent else palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))

                        // Play / Pause button
                        Surface(
                            onClick = onTogglePauseResume,
                            enabled = !isBuffering,
                            shape = CircleShape,
                            color = palette.accent,
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("room_dj_play_pause_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isBuffering) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = palette.onAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause music" else "Resume music",
                                        tint = palette.onAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Stop button
                        Surface(
                            onClick = onStop,
                            shape = CircleShape,
                            color = Color(0xFFFF4D6D).copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, Color(0xFFFF4D6D).copy(alpha = 0.5f)),
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("room_dj_stop_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop Room DJ",
                                    tint = Color(0xFFFF6B7A),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Music Volume Slider (0% - 100%, default 30%)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Music volume",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Music",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textSecondary
                        )
                        Slider(
                            value = localDj.musicVolume.toFloat(),
                            onValueChange = { onVolumeChange(it.roundToInt()) },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accent,
                                inactiveTrackColor = palette.borderSubtle
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .testTag("room_dj_volume_slider")
                        )
                        Text(
                            text = "${localDj.musicVolume}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp
                            ),
                            color = palette.accent,
                            modifier = Modifier.width(36.dp)
                        )
                    }
                }
            } else if (roomDjState != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SpinningVinylDisc(
                        artworkUrl = roomDjState.artworkUrl,
                        sourceType = roomDjState.sourceType,
                        isPlaying = roomDjState.isPlaying,
                        accentColor = palette.accent,
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = roomDjState.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "DJ @${roomDjState.djUsername.ifBlank { "Friend" }} is spinning · Tap any track above to play",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    AnimatedEqualizerBars(
                        isPlaying = roomDjState.isPlaying,
                        barColor = palette.accent,
                        maxHeight = 16.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun DjTrackShimmerList(palette: RoomDjPalette) {
    val shimmer = rememberShimmerModifier()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(6) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.cardBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(shimmer)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(shimmer)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(shimmer)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .then(shimmer)
                )
            }
        }
    }
}
