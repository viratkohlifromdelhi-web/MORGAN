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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.audio.formatPlaybackSpeed
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.DjTrack
import com.example.data.RepeatMode
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.data.FeedbackManager
import com.example.data.LocalDjControlState
import com.example.data.RoomDjRepository
import com.example.data.RoomDjState
import com.example.data.SoloMusicPlayer
import com.example.data.SoloPlaybackState
import com.example.data.VoiceCallManager
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * High-craft ModalBottomSheet for Morgan's Room DJ & Community Music Vault with 3 tabs:
 * **Vault** (Community MP3s) | **Live Radio** (Radio Browser) | **On-Demand** (Audius).
 *
 * Supports Dual-Mode Playback:
 * - **Mode A (Live Room / GC Broadcast):** Streams via Agora `startAudioMixing` when in voice.
 * - **Mode B (Solo Listening):** Streams immediately via [SoloMusicPlayer] when outside a call,
 *   with interactive track seeking and optional 1-tap GC voice handoff chip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomDjSheet(
    djUsername: String,
    roomDjState: RoomDjState?,
    palette: RoomDjPalette,
    onDismiss: () -> Unit,
    initialSource: DjSourceType = DjSourceType.VAULT,
    onJoinGroupVoice: (() -> Unit)? = null,
    joinVoiceLabel: String = "Join GC Voice to broadcast to everyone"
) {
    val context = LocalContext.current
    remember(context) {
        SoloMusicPlayer.init(context)
        VoiceCallManager.init(context)
        true
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDj by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val soloState by SoloMusicPlayer.state.collectAsStateWithLifecycle()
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

    LaunchedEffect(soloState.toastMessage) {
        val msg = soloState.toastMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        SoloMusicPlayer.clearToast()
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

    val isLiveRoomMode = isInActiveVoice || localDj.isBroadcasting || (roomDjState?.isActive == true)
    val isAnyPlaying = (isInActiveVoice && localDj.status == DjPlaybackStatus.PLAYING) ||
        soloState.isPlaying ||
        (roomDjState?.isPlaying == true)

    // Smooth top radial ambient glow tinted by the active playing track's artwork/genre palette
    val activeGlowTarget = remember(
        isInActiveVoice,
        localDj.activeTrack,
        roomDjState?.trackId,
        roomDjState?.title,
        roomDjState?.isActive,
        soloState.activeTrack,
        soloState.isActive,
        palette.accent
    ) {
        val activeLocalTrack = if (isInActiveVoice && localDj.isBroadcasting) localDj.activeTrack else null
        val activeRemoteRoom = isInActiveVoice && roomDjState != null && roomDjState.isActive
        val activeSoloTrack = if (activeLocalTrack == null && !activeRemoteRoom && soloState.isActive) soloState.activeTrack else null
        when {
            activeLocalTrack != null -> resolveTrackAmbientColor(activeLocalTrack)
            activeSoloTrack != null -> resolveTrackAmbientColor(activeSoloTrack)
            isInActiveVoice && roomDjState != null && roomDjState.isActive -> {
                if (roomDjState.sourceType == DjSourceType.RADIO) {
                    resolveRadioStationTileStyle(roomDjState.title, roomDjState.trackId).accentColor
                } else {
                    resolveGenreArtStyle(
                        title = roomDjState.title,
                        subtitle = roomDjState.subtitle,
                        tags = "",
                        sourceType = roomDjState.sourceType,
                        seedKey = roomDjState.trackId
                    ).badgeAccent
                }
            }
            else -> palette.accent
        }
    }
    val ambientGlowColor by animateColorAsState(
        targetValue = activeGlowTarget,
        animationSpec = tween(durationMillis = 420),
        label = "dj_sheet_ambient_glow"
    )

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
                    .drawBehind {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ambientGlowColor.copy(alpha = 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 2.4f),
                                radius = size.width * 0.85f
                            )
                        )
                    }
                    .padding(top = 6.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(palette.textSecondary.copy(alpha = 0.34f))
                )
            }
        },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("room_dj_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .drawBehind {
                    val glowRadius = (size.width * 0.85f).coerceAtLeast(1f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ambientGlowColor.copy(alpha = 0.14f),
                                ambientGlowColor.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, 0f),
                            radius = glowRadius
                        )
                    )
                }
                .imePadding()
                .navigationBarsPadding()
        ) {
            // 1. Compact Header: Equalizer + Room DJ / Music Vault + Live Badge + Close Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp, top = 0.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    if (isAnyPlaying) {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            barColor = palette.accent,
                            barWidth = 2.4.dp,
                            maxHeight = 14.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Room DJ",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.5.sp,
                                letterSpacing = (-0.25).sp
                            ),
                            color = palette.textPrimary
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (isLiveRoomMode) palette.accentSoft else palette.surfaceInput
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isLiveRoomMode) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Headphones,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                                Text(
                                    text = if (isLiveRoomMode) "LIVE IN ROOM" else "SOLO LISTEN",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 9.sp,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = palette.accent
                                )
                            }
                        }
                    }
                    if (activeSource != DjSourceType.VAULT) {
                        Text(
                            text = when {
                                isLiveRoomMode && roomDjState?.isActive == true && roomDjState.djUsername.isNotBlank() ->
                                    "DJ: @${roomDjState.djUsername} · Any member can control"
                                isLiveRoomMode -> "Broadcasting live to room"
                                else -> "Solo mode · Join voice to broadcast"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("room_dj_close_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceInput),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Room DJ",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 2. Slim Recessed 3-Tab Pill Track: Vault | Live Radio | On-Demand
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(palette.surfaceInput)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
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
                    soloState = soloState,
                    palette = palette,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                // 3. Borderless Tonal Search Bar (42.dp)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.surfaceInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(17.dp)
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
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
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
                                    fontSize = 13.sp
                                ),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("room_dj_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Borderless Mood Chips (32.dp)
                val chips = if (activeSource == DjSourceType.RADIO) {
                    RoomDjRepository.RADIO_MOOD_CHIPS
                } else {
                    RoomDjRepository.AUDIUS_MOOD_CHIPS
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(chips, key = { "${activeSource.wireValue}_${it.label}" }, contentType = { "dj_filter_chip" }) { chip ->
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
                            color = if (isSelected) palette.accent else palette.surfaceInput,
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("room_dj_chip_${chip.label.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 13.dp)
                            ) {
                                Text(
                                    text = chip.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    ),
                                    color = if (isSelected) palette.onAccent else palette.textPrimary
                                )
                            }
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
                            DjTrackShimmerList(
                                palette = palette,
                                isRadioGrid = activeSource == DjSourceType.RADIO
                            )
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
                                    color = palette.accentSoft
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
                        activeSource == DjSourceType.RADIO -> {
                            // Distinct 2-Column Visual Card Grid for Live Radio
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(
                                    start = 18.dp,
                                    end = 18.dp,
                                    top = 4.dp,
                                    bottom = 14.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("room_dj_radio_grid")
                            ) {
                                items(tracks, key = { "${it.sourceType.wireValue}_${it.id}" }, contentType = { "dj_track" }) { track ->
                                    val isCurrentVoice = isInActiveVoice && (
                                        localDj.activeTrack?.id == track.id ||
                                            (roomDjState?.trackId == track.id && roomDjState.isActive)
                                        )
                                    val isCurrentSolo = !isInActiveVoice &&
                                        soloState.isActive &&
                                        soloState.activeTrack?.id == track.id
                                    val isCurrent = isCurrentVoice || isCurrentSolo

                                    val isBufferingThis = if (isInActiveVoice) {
                                        (localDj.activeTrack?.id == track.id && localDj.status == DjPlaybackStatus.BUFFERING) ||
                                            (localDj.activeTrack?.id != track.id && roomDjState?.trackId == track.id && roomDjState.isBuffering)
                                    } else {
                                        isCurrentSolo && soloState.isBuffering
                                    }
                                    val isPlayingThis = if (isInActiveVoice) {
                                        (localDj.activeTrack?.id == track.id && localDj.status == DjPlaybackStatus.PLAYING) ||
                                            (localDj.activeTrack?.id != track.id && roomDjState?.trackId == track.id && roomDjState.isPlaying)
                                    } else {
                                        isCurrentSolo && soloState.isPlaying
                                    }

                                    LiveRadioGridCard(
                                        track = track,
                                        isCurrent = isCurrent,
                                        isPlaying = isPlayingThis,
                                        isBuffering = isBufferingThis,
                                        palette = palette,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            if (isInActiveVoice) {
                                                val isSameLocal = localDj.activeTrack?.id == track.id &&
                                                    (localDj.status == DjPlaybackStatus.PLAYING || localDj.status == DjPlaybackStatus.PAUSED)
                                                val isSameRemote = roomDjState?.trackId == track.id &&
                                                    roomDjState.isActive &&
                                                    !roomDjState.isBuffering
                                                if (isSameLocal || isSameRemote) {
                                                    VoiceCallManager.toggleRoomDjPauseResume(roomDjState)
                                                } else {
                                                    VoiceCallManager.playTrack(track = track, djUsername = djUsername)
                                                }
                                            } else {
                                                if (isCurrentSolo &&
                                                    (soloState.status == DjPlaybackStatus.PLAYING || soloState.status == DjPlaybackStatus.PAUSED)
                                                ) {
                                                    SoloMusicPlayer.togglePauseResume()
                                                } else {
                                                    SoloMusicPlayer.playTrack(track = track)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        else -> {
                            // Continuous sleek borderless list rows for On-Demand tracks
                            val dividerColor = if (palette.isDark) {
                                Color.White.copy(alpha = 0.05f)
                            } else {
                                palette.borderSubtle.copy(alpha = 0.55f)
                            }
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = 4.dp,
                                    bottom = 14.dp
                                ),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    items = tracks,
                                    key = { _, it -> "${it.sourceType.wireValue}_${it.id}" },
                                    contentType = { _, _ -> "dj_track_row" }
                                ) { index, track ->
                                    val isCurrentVoice = isInActiveVoice && (
                                        localDj.activeTrack?.id == track.id ||
                                            (roomDjState?.trackId == track.id && roomDjState.isActive)
                                        )
                                    val isCurrentSolo = !isInActiveVoice &&
                                        soloState.isActive &&
                                        soloState.activeTrack?.id == track.id
                                    val isCurrent = isCurrentVoice || isCurrentSolo

                                    val isBufferingThis = if (isInActiveVoice) {
                                        (localDj.activeTrack?.id == track.id && localDj.status == DjPlaybackStatus.BUFFERING) ||
                                            (localDj.activeTrack?.id != track.id && roomDjState?.trackId == track.id && roomDjState.isBuffering)
                                    } else {
                                        isCurrentSolo && soloState.isBuffering
                                    }
                                    val isPlayingThis = if (isInActiveVoice) {
                                        (localDj.activeTrack?.id == track.id && localDj.status == DjPlaybackStatus.PLAYING) ||
                                            (localDj.activeTrack?.id != track.id && roomDjState?.trackId == track.id && roomDjState.isPlaying)
                                    } else {
                                        isCurrentSolo && soloState.isPlaying
                                    }

                                    DjTrackRowCard(
                                        track = track,
                                        isCurrent = isCurrent,
                                        isPlaying = isPlayingThis,
                                        isBuffering = isBufferingThis,
                                        palette = palette,
                                        onClick = {
                                            FeedbackManager.playUiTap()
                                            if (isInActiveVoice) {
                                                val isSameLocal = localDj.activeTrack?.id == track.id &&
                                                    (localDj.status == DjPlaybackStatus.PLAYING || localDj.status == DjPlaybackStatus.PAUSED)
                                                val isSameRemote = roomDjState?.trackId == track.id &&
                                                    roomDjState.isActive &&
                                                    !roomDjState.isBuffering
                                                if (isSameLocal || isSameRemote) {
                                                    VoiceCallManager.toggleRoomDjPauseResume(roomDjState)
                                                } else {
                                                    VoiceCallManager.playTrack(track = track, djUsername = djUsername)
                                                }
                                            } else {
                                                if (isCurrentSolo &&
                                                    (soloState.status == DjPlaybackStatus.PLAYING || soloState.status == DjPlaybackStatus.PAUSED)
                                                ) {
                                                    SoloMusicPlayer.togglePauseResume()
                                                } else {
                                                    SoloMusicPlayer.playTrack(track = track)
                                                }
                                            }
                                        }
                                    )

                                    if (!isCurrent && index < tracks.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.8.dp,
                                            color = dividerColor,
                                            modifier = Modifier.padding(start = 72.dp, end = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            var queueSheetVisible by remember { mutableStateOf(false) }

            // 6. Upgraded Frosted Floating "DJ Deck" (Collaborative Room Mode A & Solo Mode B + Seek)
            DjDeckBar(
                djUsername = djUsername,
                isInActiveVoice = isInActiveVoice,
                localDj = localDj,
                roomDjState = roomDjState,
                soloState = soloState,
                palette = palette,
                onTogglePauseResume = {
                    FeedbackManager.playUiTap()
                    if (isInActiveVoice) {
                        VoiceCallManager.toggleRoomDjPauseResume(roomDjState)
                    } else {
                        SoloMusicPlayer.togglePauseResume()
                    }
                },
                onStop = {
                    FeedbackManager.playUiTap()
                    if (isInActiveVoice) {
                        VoiceCallManager.stopDj()
                    } else {
                        SoloMusicPlayer.stop()
                    }
                },
                onVolumeChange = { newVolume ->
                    if (isInActiveVoice) {
                        VoiceCallManager.setMusicVolume(newVolume)
                    } else {
                        SoloMusicPlayer.setVolume(newVolume)
                    }
                },
                onVolumeChangeFinished = { committedVolume ->
                    if (isInActiveVoice) {
                        VoiceCallManager.setMusicVolume(committedVolume, forceRtdbSync = true)
                    }
                },
                onSeekSolo = { targetMs ->
                    SoloMusicPlayer.seekTo(targetMs)
                },
                onSeekRoom = { targetMs ->
                    VoiceCallManager.seekRoomDj(targetMs, roomDjState)
                },
                onToggleLocalMute = {
                    FeedbackManager.playUiTap()
                    if (isInActiveVoice) {
                        VoiceCallManager.toggleLocalMusicMute()
                    } else {
                        SoloMusicPlayer.toggleLocalMute()
                    }
                },
                onRetry = {
                    FeedbackManager.playUiTap()
                    SoloMusicPlayer.retryActiveTrack()
                },
                onJoinGroupVoice = if (!isInActiveVoice) onJoinGroupVoice else null,
                joinVoiceLabel = joinVoiceLabel,
                onOpenQueue = { queueSheetVisible = true }
            )

            if (queueSheetVisible) {
                VaultQueueSheet(
                    soloState = soloState,
                    palette = palette,
                    onDismiss = { queueSheetVisible = false }
                )
            }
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
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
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

private data class RadioStationTileStyle(
    val brush: Brush,
    val accentColor: Color,
    val monogram: String
)

private val RADIO_STOP_WORDS = setOf(
    "radio", "station", "live", "online", "music", "the", "of", "and",
    "india", "hindi", "bollywood", "stream", "channel", "hd"
)

private val RADIO_DECADE_REGEX = Regex("""(?i)\b(?:19|20)?([5-9]0|00|10|20)'?s\b""")

/**
 * Extracts a crisp 2–3 character station monogram from a radio station name
 * (e.g., "Bollywood 2010's" -> "10s", "Nostalgic Bollywood 90s" -> "90s",
 * "Radio Udaan" -> "UD", "Hum FM 106.2" -> "FM", "Kumar Sanu Radio" -> "KS").
 */
internal fun extractRadioMonogram(stationName: String): String {
    val trimmed = stationName.trim()
    if (trimmed.isEmpty()) return "FM"

    val decadeMatch = RADIO_DECADE_REGEX.find(trimmed)
    if (decadeMatch != null) {
        return "${decadeMatch.groupValues[1]}s"
    }

    val rawTokens = trimmed
        .split(Regex("""[^A-Za-z0-9]+"""))
        .filter { it.isNotBlank() }

    val letterTokens = rawTokens.filter { token -> token.any { it.isLetter() } }
    val meaningful = letterTokens.filterNot { it.lowercase() in RADIO_STOP_WORDS }
    val pool = if (meaningful.isNotEmpty()) meaningful else letterTokens

    if (pool.isEmpty()) return "FM"
    if (pool.any { it.equals("fm", ignoreCase = true) } && pool.size <= 2) {
        val nonFm = pool.firstOrNull { !it.equals("fm", ignoreCase = true) }
        return if (nonFm != null && nonFm.length <= 2) "FM" else "FM"
    }
    if (pool.size == 1) {
        val word = pool.first()
        return word.take(2).uppercase()
    }
    return "${pool[0].first().uppercaseChar()}${pool[1].first().uppercaseChar()}"
}

private val RadioTilePalettes = listOf(
    Triple(Color(0xFFE85D2A), Color(0xFFB91C1C), Color(0xFFFB923C)), // Sunset Terracotta
    Triple(Color(0xFF7C3AED), Color(0xFF4338CA), Color(0xFFA78BFA)), // Deep Violet
    Triple(Color(0xFF059669), Color(0xFF0F766E), Color(0xFF34D399)), // Emerald Teal
    Triple(Color(0xFF2563EB), Color(0xFF4F46E5), Color(0xFF60A5FA)), // Royal Indigo
    Triple(Color(0xFFDC2626), Color(0xFFD97706), Color(0xFFFBBF24)), // Crimson Gold
    Triple(Color(0xFFDB2777), Color(0xFF9333EA), Color(0xFFF472B6)), // Magenta Rose
    Triple(Color(0xFF0891B2), Color(0xFF1D4ED8), Color(0xFF22D3EE)), // Ocean Cyan
    Triple(Color(0xFFEA580C), Color(0xFFBE185D), Color(0xFFFDBA74))  // Amber Berry
)

/**
 * Deterministic multi-color gradient tile hashed from the station name so adjacent
 * stations never display the same fallback artwork.
 */
private fun resolveRadioStationTileStyle(
    stationName: String,
    seedKey: String
): RadioStationTileStyle {
    val hash = (stationName.trim().lowercase().hashCode() * 31 + seedKey.hashCode()) and 0x7FFFFFFF
    val pick = RadioTilePalettes[hash % RadioTilePalettes.size]
    return RadioStationTileStyle(
        brush = Brush.linearGradient(listOf(pick.first, pick.second)),
        accentColor = pick.third,
        monogram = extractRadioMonogram(stationName)
    )
}

private fun resolveTrackAmbientColor(track: DjTrack): Color {
    return if (track.sourceType == DjSourceType.RADIO) {
        resolveRadioStationTileStyle(track.title, track.id).accentColor
    } else {
        resolveGenreArtStyle(
            title = track.title,
            subtitle = track.subtitle,
            tags = track.tags,
            sourceType = track.sourceType,
            seedKey = track.id
        ).badgeAccent
    }
}

/**
 * Distinct 2-column visual station card for Live Radio with deterministic gradient monogram tiles,
 * tap-anywhere playback (zero repetitive idle play circles), and active-only glow + equalizer.
 */
@Composable
private fun LiveRadioGridCard(
    track: DjTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    palette: RoomDjPalette,
    onClick: () -> Unit
) {
    val tileStyle = remember(track.id, track.title) {
        resolveRadioStationTileStyle(stationName = track.title, seedKey = track.id)
    }
    val cardTokens = remember(palette) { palette.toNothingTokens() }
    val dangerColor = MorganTheme.colors.danger
    var artworkLoaded by remember(track.artworkUrl) { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (isCurrent) palette.cardActiveBg else palette.cardBg,
        border = if (isCurrent) {
            BorderStroke(1.dp, palette.accent.copy(alpha = 0.68f))
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_dj_track_card_${track.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 52.dp Station Artwork or Unique Multi-Color Monogram Tile + Subtle LIVE Corner Dot
                Box(modifier = Modifier.size(52.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tileStyle.brush),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!artworkLoaded) {
                            Text(
                                text = tileStyle.monogram,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    fontSize = if (tileStyle.monogram.length >= 3) 16.sp else 18.sp,
                                    letterSpacing = (-0.5).sp
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                        if (track.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = track.artworkUrl,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                onSuccess = { artworkLoaded = true },
                                onError = { artworkLoaded = false },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    }

                    // Tiny subtle LIVE indicator corner dot
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) palette.accent else dangerColor)
                    )
                }

                // Active-only equalizer / buffering / paused badge (no idle play button clutter!)
                when {
                    isBuffering -> {
                        NothingMatrixLoader(
                            sizeDp = 18.dp,
                            tokens = cardTokens,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    isPlaying -> {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            barColor = palette.accent,
                            barCount = 4,
                            barWidth = 2.8.dp,
                            maxHeight = 16.dp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    isCurrent -> {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(palette.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume ${track.title}",
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.surfaceInput)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 8.5.sp,
                                    letterSpacing = 0.4.sp
                                ),
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        lineHeight = 17.sp
                    ),
                    color = if (isCurrent) palette.accent else palette.textPrimary,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.subtitle.ifBlank { "Live Radio" },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean tap-anywhere borderless row for On-Demand tracks.
 * Idle rows stay continuous & uncluttered without repetitive Play circles; the currently playing
 * track stands out with an elevated tinted surface, soft accent border, and animated 4-bar equalizer.
 */
@Composable
private fun DjTrackRowCard(
    track: DjTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    palette: RoomDjPalette,
    onClick: () -> Unit
) {
    val artStyle = remember(track.id, track.title, track.tags) {
        resolveGenreArtStyle(
            title = track.title,
            subtitle = track.subtitle,
            tags = track.tags,
            sourceType = track.sourceType,
            seedKey = track.id
        )
    }
    val rowTokens = remember(palette) { palette.toNothingTokens() }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrent) palette.cardActiveBg else Color.Transparent,
        border = if (isCurrent) BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (isCurrent) 2.dp else 0.dp)
            .testTag("room_dj_track_card_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 48.dp Cover Art or Vibrant Genre-Coded Gradient Badge
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(artStyle.brush),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = artStyle.icon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.94f),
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
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (track.isRadio) palette.accentSoft else palette.surfaceInput)
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = if (track.isRadio) "LIVE" else RoomDjRepository.formatDuration(track.durationSec),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (track.isRadio) palette.accent else palette.textSecondary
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

            // Show indicator ONLY on the currently active track (frees ~48.dp for idle titles)
            if (isBuffering || isPlaying || isCurrent) {
                Spacer(modifier = Modifier.width(10.dp))
                when {
                    isBuffering -> {
                        NothingMatrixLoader(
                            sizeDp = 18.dp,
                            tokens = rowTokens
                        )
                    }
                    isPlaying -> {
                        AnimatedEqualizerBars(
                            isPlaying = true,
                            barColor = palette.accent,
                            barCount = 4,
                            barWidth = 2.8.dp,
                            maxHeight = 16.dp
                        )
                    }
                    isCurrent -> {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(palette.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume ${track.title}",
                                tint = palette.accent,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DjDeckBar(
    djUsername: String,
    isInActiveVoice: Boolean,
    localDj: LocalDjControlState,
    roomDjState: RoomDjState?,
    soloState: SoloPlaybackState,
    palette: RoomDjPalette,
    onTogglePauseResume: () -> Unit,
    onStop: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onVolumeChangeFinished: (Int) -> Unit,
    onSeekSolo: (Long) -> Unit,
    onSeekRoom: (Long) -> Unit,
    onToggleLocalMute: () -> Unit,
    onRetry: () -> Unit,
    onJoinGroupVoice: (() -> Unit)?,
    joinVoiceLabel: String,
    onOpenQueue: () -> Unit
) {
    val dangerColor = MorganTheme.colors.danger
    val invertedTokens = remember(palette) { palette.toNothingTokens(invertForAccentButton = true) }
    val showLocalVoiceDeck = isInActiveVoice && localDj.activeTrack != null && (localDj.isBroadcasting || localDj.status == DjPlaybackStatus.FAILED)
    val showRemoteVoiceDeck = isInActiveVoice && !showLocalVoiceDeck && roomDjState != null && roomDjState.isActive
    val showSoloDeck = !showLocalVoiceDeck && !showRemoteVoiceDeck && soloState.isActive && soloState.activeTrack != null
    val isVoiceDeck = showLocalVoiceDeck || showRemoteVoiceDeck
    var isDeckExpanded by remember { mutableStateOf(false) }

    val deckSurfaceColor = if (palette.isDark) {
        palette.deckBg.copy(alpha = 0.90f)
    } else {
        Color(0xE8F6F6F2)
    }

    AnimatedVisibility(
        visible = isVoiceDeck || showSoloDeck,
        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
    ) {
        Surface(
            color = deckSurfaceColor,
            border = BorderStroke(1.dp, palette.borderSubtle),
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("room_dj_deck_bar")
        ) {
            val rawTitle = when {
                showLocalVoiceDeck -> localDj.activeTrack?.title.orEmpty()
                showRemoteVoiceDeck -> roomDjState.title
                else -> soloState.activeTrack?.title.orEmpty()
            }
            val rawSubtitle = when {
                showLocalVoiceDeck -> localDj.activeTrack?.subtitle.orEmpty()
                showRemoteVoiceDeck -> roomDjState.subtitle
                else -> soloState.activeTrack?.subtitle.orEmpty()
            }
            val artworkUrl = when {
                showLocalVoiceDeck -> localDj.activeTrack?.artworkUrl.orEmpty()
                showRemoteVoiceDeck -> roomDjState.artworkUrl
                else -> soloState.activeTrack?.artworkUrl.orEmpty()
            }
            val sourceType = when {
                showLocalVoiceDeck -> localDj.activeTrack?.sourceType ?: DjSourceType.RADIO
                showRemoteVoiceDeck -> roomDjState.sourceType
                else -> soloState.activeTrack?.sourceType ?: DjSourceType.RADIO
            }
            if (rawTitle.isBlank()) return@Surface

            val isPlaying = when {
                showLocalVoiceDeck -> localDj.status == DjPlaybackStatus.PLAYING
                showRemoteVoiceDeck -> roomDjState.isPlaying
                else -> soloState.isPlaying
            }
            val isBuffering = when {
                showLocalVoiceDeck -> localDj.status == DjPlaybackStatus.BUFFERING
                showRemoteVoiceDeck -> roomDjState.isBuffering
                else -> soloState.isBuffering
            }
            val volumePercent = if (isVoiceDeck) localDj.musicVolume else soloState.volume
            val displayTitle = if (sourceType == DjSourceType.VAULT) {
                cleanTrackDisplayName(rawTitle).ifBlank { rawTitle }
            } else {
                rawTitle
            }
            val displaySubtitle = if (sourceType == DjSourceType.VAULT) {
                cleanTrackDisplayName(rawSubtitle).ifBlank { "Community Vault" }
            } else {
                rawSubtitle
            }
            val activeDjHandle = when {
                showRemoteVoiceDeck -> roomDjState.djUsername.trim().ifBlank { "Friend" }
                showLocalVoiceDeck -> roomDjState?.djUsername?.trim().orEmpty().ifBlank { djUsername.trim().ifBlank { "You" } }
                else -> ""
            }
            val statusSubtitle = when {
                isVoiceDeck && isBuffering -> "DJ: @$activeDjHandle · Buffering…"
                isVoiceDeck && isPlaying -> "DJ: @$activeDjHandle · $displaySubtitle"
                isVoiceDeck -> "DJ: @$activeDjHandle · Paused"
                isBuffering -> "Solo · Buffering…"
                isPlaying -> "Solo · $displaySubtitle"
                else -> "Solo · Paused"
            }
            val isFailed = (showLocalVoiceDeck && localDj.status == DjPlaybackStatus.FAILED) ||
                (showSoloDeck && soloState.isFailed)
            val isFiniteTrack = sourceType != DjSourceType.RADIO
            val fallbackDurMs = when {
                soloState.durationMs > 0L -> soloState.durationMs
                (roomDjState?.durationMs ?: 0L) > 0L -> roomDjState?.durationMs ?: 0L
                else -> 0L
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Drag handle visible when expanded to collapse cleanly
                AnimatedVisibility(
                    visible = isDeckExpanded,
                    enter = expandVertically(tween(150)) + fadeIn(tween(140)),
                    exit = shrinkVertically(tween(140)) + fadeOut(tween(120))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isDeckExpanded = false }
                            .padding(top = 2.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(palette.textSecondary.copy(alpha = 0.35f))
                        )
                    }
                }

                // Compact primary mini-player row (~44dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SpinningVinylDisc(
                        artworkUrl = artworkUrl,
                        sourceType = sourceType,
                        isPlaying = isPlaying,
                        accentColor = palette.accent,
                        size = 34.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { isDeckExpanded = !isDeckExpanded }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                        ) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        velocity = 32.dp,
                                        initialDelayMillis = 1200
                                    )
                            )
                        }
                        Text(
                            text = statusSubtitle,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = if (isBuffering || isPlaying) palette.accent else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Play / Pause button
                    IconButton(
                        onClick = onTogglePauseResume,
                        enabled = !isBuffering,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("room_dj_play_pause_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(palette.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBuffering) {
                                NothingMatrixLoader(
                                    sizeDp = 16.dp,
                                    tokens = invertedTokens
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause music" else "Resume music",
                                    tint = palette.onAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Next / Skip (solo mode) or compact Stop (live voice mode)
                    if (showSoloDeck) {
                        IconButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                SoloMusicPlayer.playNext()
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("room_dj_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onStop,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("room_dj_stop_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(dangerColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop music",
                                    tint = dangerColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // Explicit Expand (^) / Collapse (v) button
                    IconButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            isDeckExpanded = !isDeckExpanded
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("room_dj_expand_toggle")
                    ) {
                        Icon(
                            imageVector = if (isDeckExpanded) {
                                Icons.Rounded.KeyboardArrowDown
                            } else {
                                Icons.Rounded.KeyboardArrowUp
                            },
                            contentDescription = if (isDeckExpanded) "Collapse DJ controls" else "Expand DJ controls",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Thin interactive shared timeline slider kept visible in compact bar
                if (isFiniteTrack && (fallbackDurMs > 0L || isBuffering)) {
                    IsolatedSoloSeekRow(
                        fallbackDurationMs = fallbackDurMs,
                        isBufferingIndeterminate = isBuffering && fallbackDurMs <= 0L,
                        palette = palette,
                        onSeekCommit = if (isVoiceDeck) onSeekRoom else onSeekSolo
                    )
                }

                // Retry chip stays visible if stream failed
                if (isFailed) {
                    val failText = (if (isVoiceDeck) localDj.errorMessage else soloState.errorMessage)
                        ?.takeIf { it.isNotBlank() } ?: "Couldn't load track • Tap to retry"
                    Surface(
                        onClick = onRetry,
                        shape = RoundedCornerShape(10.dp),
                        color = dangerColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, dangerColor.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .testTag("room_dj_error_retry_chip")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = dangerColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = failText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = palette.accent
                            )
                        }
                    }
                }

                // Extended controls inside explicitly expandable/collapsible drawer
                AnimatedVisibility(
                    visible = isDeckExpanded,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(170)) + fadeOut(tween(130))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = palette.borderSubtle.copy(alpha = 0.65f)
                        )

                        // Shared Room Volume Slider (0% - 100%) + Personal Local Mute Toggle
                        val isLocalMuted = if (isVoiceDeck) localDj.localMuted else soloState.localMuted
                        var isVolDragging by remember { mutableStateOf(false) }
                        var dragVol by remember { mutableIntStateOf(volumePercent) }
                        val shownVol = if (isVolDragging) dragVol else volumePercent
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onToggleLocalMute,
                                modifier = Modifier.testTag("room_dj_local_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (isLocalMuted || shownVol == 0) {
                                        Icons.AutoMirrored.Rounded.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    },
                                    contentDescription = if (isLocalMuted) "Unmute music for me" else "Mute music for me",
                                    tint = if (isLocalMuted) dangerColor else palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            SlimDjSlider(
                                value = shownVol.toFloat(),
                                valueRange = 0f..100f,
                                onValueChange = {
                                    isVolDragging = true
                                    val next = it.roundToInt().coerceIn(0, 100)
                                    dragVol = next
                                    onVolumeChange(next)
                                },
                                onValueChangeFinished = {
                                    val committed = dragVol
                                    isVolDragging = false
                                    onVolumeChangeFinished(committed)
                                },
                                activeColor = if (isLocalMuted) palette.textSecondary.copy(alpha = 0.45f) else palette.accent,
                                inactiveColor = palette.surfaceInput,
                                thumbColor = if (isLocalMuted) palette.textSecondary else palette.accent,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("room_dj_volume_slider")
                            )
                            Text(
                                text = if (isLocalMuted) "MUTE" else "${shownVol}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (isLocalMuted) dangerColor else palette.accent,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .width(36.dp)
                            )
                        }

                        // Solo Mode transport controls: Shuffle, Prev, Repeat, Speed, Queue, Stop
                        if (showSoloDeck) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(onClick = { SoloMusicPlayer.toggleShuffle() }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Toggle shuffle",
                                        tint = if (soloState.shuffleEnabled) palette.accent else palette.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { SoloMusicPlayer.playPrevious() }) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = "Previous track",
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { SoloMusicPlayer.cycleRepeatMode() }) {
                                    Icon(
                                        imageVector = if (soloState.repeatMode == RepeatMode.ONE) {
                                            Icons.Rounded.RepeatOne
                                        } else {
                                            Icons.Rounded.Repeat
                                        },
                                        contentDescription = "Repeat ${soloState.repeatMode.label}",
                                        tint = if (soloState.repeatMode != RepeatMode.OFF) palette.accent else palette.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Surface(
                                    onClick = { SoloMusicPlayer.cyclePlaybackSpeed() },
                                    shape = RoundedCornerShape(8.dp),
                                    color = palette.surfaceInput
                                ) {
                                    Text(
                                        text = formatPlaybackSpeed(soloState.playbackSpeed),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = palette.textPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                IconButton(onClick = onOpenQueue) {
                                    Icon(
                                        imageVector = Icons.Rounded.QueueMusic,
                                        contentDescription = "Open Up Next queue",
                                        tint = if (soloState.queue.isNotEmpty()) palette.accent else palette.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onStop,
                                    modifier = Modifier.testTag("room_dj_stop_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(dangerColor.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Stop,
                                            contentDescription = "Stop music",
                                            tint = dangerColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Optional 1-tap GC Voice Broadcast handoff chip when playing solo inside a Group Chat
                        if (showSoloDeck && onJoinGroupVoice != null) {
                            Surface(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onJoinGroupVoice()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = palette.accentSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("room_dj_join_gc_voice_chip")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Headphones,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = joinVoiceLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp
                                        ),
                                        color = palette.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

/**
 * Isolated Solo seek bar that collects [SoloMusicPlayer.progress] locally so 500 ms position ticks
 * never trigger recompositions of [RoomDjSheet] or the track list.
 */
@Composable
private fun IsolatedSoloSeekRow(
    fallbackDurationMs: Long,
    isBufferingIndeterminate: Boolean = false,
    palette: RoomDjPalette,
    onSeekCommit: (Long) -> Unit
) {
    val progress by SoloMusicPlayer.progress.collectAsStateWithLifecycle()
    val effectiveDuration = progress.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val durationFloat = effectiveDuration.coerceAtLeast(1L).toFloat()
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableLongStateOf(0L) }
    val shownPositionMs = if (isDragging) dragPositionMs else progress.positionMs
    val positionFloat = shownPositionMs.coerceIn(0L, effectiveDuration.coerceAtLeast(0L)).toFloat()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = SoloMusicPlayer.formatMillis(shownPositionMs),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontSize = 10.sp,
                fontFeatureSettings = "tnum"
            ),
            color = palette.textSecondary,
            modifier = Modifier.width(34.dp)
        )
        if (isBufferingIndeterminate || effectiveDuration <= 0L) {
            HardwareProgressBar(
                progress = 0.35f,
                fillColor = palette.accent,
                trackColor = palette.surfaceInput,
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
            )
        } else {
            SlimDjSlider(
                value = positionFloat,
                valueRange = 0f..durationFloat,
                onValueChange = {
                    isDragging = true
                    dragPositionMs = it.toLong()
                },
                onValueChangeFinished = {
                    val commitMs = dragPositionMs
                    isDragging = false
                    onSeekCommit(commitMs)
                },
                activeColor = palette.accent,
                inactiveColor = palette.surfaceInput,
                thumbColor = palette.accent,
                modifier = Modifier
                    .weight(1f)
                    .testTag("room_dj_seek_slider")
            )
        }
        Text(
            text = if (effectiveDuration > 0L) SoloMusicPlayer.formatMillis(effectiveDuration) else "--:--",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontSize = 10.sp,
                fontFeatureSettings = "tnum"
            ),
            color = palette.textSecondary,
            modifier = Modifier.width(34.dp)
        )
    }
}

/**
 * Sleek custom 4.dp track + 12.dp circular thumb slider replacing the bulky default Material 3 Slider
 * inside [DjDeckBar]. Keeps vertical deck footprint ~30% tighter while supporting tap & drag scrubbing.
 */
@Composable
private fun SlimDjSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val latestRange by rememberUpdatedState(valueRange)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .height(22.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val pad = 6.dp.toPx()
                    val usable = (width - pad * 2f).coerceAtLeast(1f)
                    val frac = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                    val target = latestRange.start + frac * (latestRange.endInclusive - latestRange.start)
                    latestOnValueChange(target)
                    latestOnValueChangeFinished?.invoke()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { latestOnValueChangeFinished?.invoke() },
                    onDragCancel = { latestOnValueChangeFinished?.invoke() }
                ) { change, _ ->
                    change.consume()
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val pad = 6.dp.toPx()
                    val usable = (width - pad * 2f).coerceAtLeast(1f)
                    val frac = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                    val target = latestRange.start + frac * (latestRange.endInclusive - latestRange.start)
                    latestOnValueChange(target)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackHeightPx = 4.dp.toPx()
            val thumbRadiusPx = 6.dp.toPx()
            val centerY = size.height / 2f
            val startX = thumbRadiusPx
            val endX = (size.width - thumbRadiusPx).coerceAtLeast(startX)
            val thumbX = startX + (endX - startX) * fraction

            // Inactive background track
            drawLine(
                color = inactiveColor,
                start = Offset(startX, centerY),
                end = Offset(endX, centerY),
                strokeWidth = trackHeightPx,
                cap = StrokeCap.Round
            )
            // Active filled track
            drawLine(
                color = activeColor,
                start = Offset(startX, centerY),
                end = Offset(thumbX, centerY),
                strokeWidth = trackHeightPx,
                cap = StrokeCap.Round
            )
            // Subtle outer halo + crisp 12.dp circular thumb
            drawCircle(
                color = thumbColor.copy(alpha = 0.24f),
                radius = thumbRadiusPx + 2.5.dp.toPx(),
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = thumbColor,
                radius = thumbRadiusPx,
                center = Offset(thumbX, centerY)
            )
        }
    }
}

@Composable
private fun DjTrackShimmerList(
    palette: RoomDjPalette,
    isRadioGrid: Boolean = false
) {
    val shimmer = rememberShimmerModifier()
    if (isRadioGrid) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    repeat(2) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(palette.cardBg)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .then(shimmer)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.82f)
                                        .height(13.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(shimmer)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.55f)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(shimmer)
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            repeat(6) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                .fillMaxWidth(0.72f)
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
                }
            }
        }
    }
}
