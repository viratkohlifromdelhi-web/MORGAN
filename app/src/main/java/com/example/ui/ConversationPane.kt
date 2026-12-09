package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.DoNotDisturb
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AudioPlaybackUiState
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.MessageType
import com.example.data.ReplyPreview
import com.example.data.VoiceNoteRecorder
import com.example.data.VoicePlaybackManager
import com.example.ui.components.AudioMessageBlock
import com.example.ui.components.FileMessageBlock
import com.example.ui.components.FloatingPillComposer
import com.example.ui.components.GifMessageBlock
import com.example.ui.components.ImageMessageBlock
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.components.MessageContextOverlay
import com.example.ui.components.MessageFeedSkeleton
import com.example.ui.components.PollMessageBlock
import com.example.ui.components.UploadingMediaBubble
import com.example.ui.components.UserAvatar
import com.example.ui.components.VideoMessageBlock
import com.example.ui.theme.MorganThemeDefaults
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Color
import com.example.data.ChatWallpaper
import com.example.data.UserPresenceInfo
import com.example.ui.components.GlowingVoiceOrb
import com.example.ui.components.NoirMoodyWallpaperBackdrop
import com.example.ludo.LudoInviteCodec
import com.example.ludo.LudoTopBarEmblem
import com.example.ui.components.ScallopedStickerBadge
import com.example.ui.theme.OnlinePresenceGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ConversationPane(
    chat: ChatRoom,
    currentUserId: String,
    messagesState: ActiveMessagesState,
    uploadState: MediaUploadState,
    composerText: String,
    replyTarget: ChatMessage?,
    editingTarget: ChatMessage?,
    chatWallpaper: ChatWallpaper,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onCycleWallpaper: () -> Unit,
    onComposerTextChanged: (String) -> Unit,
    onSendMessage: () -> Unit,
    onLoadOlderMessages: () -> Unit,
    onStartReply: (ChatMessage) -> Unit,
    onCancelReply: () -> Unit,
    onStartEditing: (ChatMessage) -> Unit,
    onCancelEditing: () -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onToggleReaction: (String, String) -> Unit,
    onPinMessage: (ChatMessage) -> Unit,
    onUnpinMessage: () -> Unit,
    onCopyMessage: (String) -> Unit,
    onCopyCode: () -> Unit,
    onTogglePollVote: (String, String) -> Unit,
    onPickPhotoUris: (List<Uri>) -> Unit,
    onPickVideoUri: (Uri) -> Unit,
    onPickDocumentUri: (Uri) -> Unit,
    onCancelUpload: () -> Unit,
    onSendVoiceNote: (File, Int) -> Unit,
    onOpenPollModal: () -> Unit,
    onOpenDoodleModal: () -> Unit,
    onOpenGifPicker: () -> Unit,
    onOpenPhotoLightbox: (String) -> Unit,
    onOpenVideoPlayer: (String) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onJoinLudoInvite: (String) -> Unit = {},
    dmPresence: UserPresenceInfo = UserPresenceInfo(),
    isOtherTyping: Boolean = false,
    onRetryFailedMessage: (String) -> Unit = {},
    onInviteToLudo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chatColors = MorganThemeDefaults.chatColors
    val listState = rememberLazyListState()
    val clipboardManager = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current

    var actionTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var isAttachSheetOpen by remember { mutableStateOf(false) }
    var showQuickMediaStrip by remember(chat.id) { mutableStateOf(false) }
    var isSearchOpen by remember(chat.id) { mutableStateOf(false) }
    var searchQuery by remember(chat.id) { mutableStateOf("") }
    var isChatLocked by remember(chat.id) { mutableStateOf(false) }

    // Voice recording & playback + live amplitude for GlowingVoiceOrb
    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }
    val playbackManager = remember(scope) { VoicePlaybackManager(scope) }
    val audioState by playbackManager.state.collectAsStateWithLifecycle()
    var isRecordingVoice by remember { mutableStateOf(false) }
    var isVoiceLocked by remember { mutableStateOf(false) }
    var recordingElapsedSec by remember { mutableIntStateOf(0) }
    var voiceAmplitude by remember { mutableFloatStateOf(0f) }
    val micDeniedMsg = stringResource(R.string.chats_voice_permission_denied)

    DisposableEffect(chat.id) {
        onDispose {
            voiceRecorder.cancelAndDelete()
            playbackManager.release()
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            recordingElapsedSec = 0
            voiceAmplitude = 0.25f
            var elapsedMs = 0L
            while (isRecordingVoice) {
                delay(80L)
                elapsedMs += 80L
                voiceAmplitude = voiceRecorder.getAmplitudeFraction().coerceAtLeast(0.18f)
                recordingElapsedSec = (elapsedMs / 1000L).toInt()
            }
        } else {
            voiceAmplitude = 0f
        }
    }

    // Zero-permission PickMultipleVisualMedia (1-4 photos for mosaic grid), Video Picker, SAF Document Picker
    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        if (uris.isNotEmpty()) onPickPhotoUris(uris)
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickVideoUri(uri)
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickDocumentUri(uri)
    }

    val startVoiceRecording: (Boolean) -> Unit = { lockedImmediately ->
        playbackManager.release()
        voiceRecorder.startRecording()
            .onSuccess {
                isRecordingVoice = true
                isVoiceLocked = lockedImmediately
            }
            .onFailure { err ->
                onShowSnackbar(err.localizedMessage ?: "Unable to start microphone recording")
            }
    }

    var pendingVoiceLock by remember { mutableStateOf(true) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecording(pendingVoiceLock)
        } else {
            onShowSnackbar(micDeniedMsg)
        }
    }

    val ensureMicAndStart: (Boolean) -> Unit = { locked ->
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startVoiceRecording(locked)
        } else {
            pendingVoiceLock = locked
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val messages = messagesState.messages
    val filteredMessages = remember(messages, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) messages
        else messages.filter { msg ->
            !msg.deleted && (
                msg.text.contains(q, ignoreCase = true) ||
                    msg.senderName.contains(q, ignoreCase = true) ||
                    (msg.fileName?.contains(q, ignoreCase = true) == true)
                )
        }
    }
    val reversedMessages = remember(filteredMessages) { filteredMessages.asReversed() }
    val newestMessageKey = messages.lastOrNull()?.id

    // ReverseLayout = true: index 0 is the bottom-most (newest) item!
    val isAtBottom by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex <= 1
        }
    }
    var unreadWhileScrolledUp by remember(chat.id) { mutableIntStateOf(0) }
    var lastSeenMessageId by remember(chat.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(isAtBottom) {
        if (isAtBottom) unreadWhileScrolledUp = 0
    }

    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)

    LaunchedEffect(imeBottom, messages.size) {
        if (imeBottom > 0 && messages.isNotEmpty()) {
            unreadWhileScrolledUp = 0
            listState.animateScrollToItem(index = 0)
        }
    }

    LaunchedEffect(chat.id, newestMessageKey, uploadState.isUploading) {
        if (messages.isEmpty()) return@LaunchedEffect
        val latest = messages.lastOrNull()
        val isNewArrival = latest != null && latest.id != lastSeenMessageId
        val wasFirstLoad = lastSeenMessageId == null
        lastSeenMessageId = latest?.id

        if (wasFirstLoad || isAtBottom || latest?.senderId == currentUserId || uploadState.isUploading) {
            unreadWhileScrolledUp = 0
            listState.animateScrollToItem(index = 0)
        } else if (isNewArrival) {
            unreadWhileScrolledUp += 1
        }
    }

    // Floating scroll-only Sticky Date Pill (for reverseLayout, top visible is last visible item in viewport)
    var showFloatingDatePill by remember { mutableStateOf(false) }
    val floatingDateLabel by remember(reversedMessages, uploadState.isUploading) {
        derivedStateOf {
            val uploadOffset = if (uploadState.isUploading) 1 else 0
            val topVisibleRevIdx = (
                (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: listState.firstVisibleItemIndex) - uploadOffset
                ).coerceIn(0, (reversedMessages.size - 1).coerceAtLeast(0))
            reversedMessages.getOrNull(topVisibleRevIdx)?.let {
                ChatSchemaConstants.formatDayHeader(it.createdAt)
            }.orEmpty()
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && reversedMessages.isNotEmpty()) {
            showFloatingDatePill = true
        } else if (showFloatingDatePill) {
            delay(1050L)
            showFloatingDatePill = false
        }
    }

    val title = chat.displayTitle(currentUserId)
    val photoUrl = chat.displayPhotoUrl(currentUserId)
    val dmHandle = chat.displayHandle(currentUserId)
    val subtitle = when {
        chat.isDemoChat -> stringResource(R.string.chats_demo_subtitle)
        chat.isGroup -> stringResource(R.string.chats_members_count, chat.participantIds.size)
        dmHandle.isNotBlank() -> dmHandle
        else -> stringResource(R.string.chats_direct_message_label)
    }

    val recentMediaUrls = remember(messages) {
        messages.asReversed()
            .filter { !it.deleted }
            .flatMap { msg ->
                when (msg.messageType) {
                    MessageType.IMAGE -> msg.resolvedImageUrls
                    MessageType.VIDEO -> listOfNotNull(msg.thumbnailUrl)
                    else -> emptyList()
                }
            }
            .distinct()
            .take(8)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(chatColors.chatFeedCanvas)
    ) {
        // Full-bleed atmospheric chat wallpaper with dark readability scrim in Noir Social
        NoirMoodyWallpaperBackdrop(
            wallpaper = chatWallpaper,
            modifier = Modifier.fillMaxSize()
        )

        // Single vertical Column so message list shrinks dynamically above keyboard with ZERO composer overlap
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .then(
                    if (actionTargetMessage != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(12.dp)
                    } else {
                        Modifier
                    }
                )
        ) {
            // 1. Fixed Top Bar + Compact Quick Action Pills + Optional Search & Pinned Strip
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = chatColors.translucentBarBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showBackButton) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("chat_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.chats_back_desc),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(10.dp))
                            }

                            Box {
                                UserAvatar(
                                    name = title,
                                    photoUrl = photoUrl,
                                    size = 40.dp,
                                    isGroup = chat.isGroup
                                )
                                if (!chat.isGroup && (dmPresence.isOnline || chat.isDemoChat)) {
                                    PulsingOnlineDot(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .offset(x = 1.dp, y = 1.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                when {
                                    isOtherTyping -> {
                                        TypingDotsWaveform()
                                    }
                                    !chat.isGroup && (dmPresence.isOnline || chat.isDemoChat) -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(OnlinePresenceGreen)
                                            )
                                            Text(
                                                text = "Online",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = OnlinePresenceGreen,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    !chat.isGroup && dmPresence.lastChangedMs > 0L -> {
                                        Text(
                                            text = formatRelativeLastSeen(dmPresence.lastChangedMs),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (audioState.isPlaying) {
                                GlowingVoiceOrb(
                                    amplitudeFraction = 0.55f,
                                    isActive = true,
                                    size = 34.dp,
                                    modifier = Modifier.padding(end = 2.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    onCycleWallpaper()
                                    onShowSnackbar("Backdrop: ${chatWallpaper.next().label}")
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("chat_wallpaper_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Palette,
                                    contentDescription = stringResource(R.string.chats_wallpaper_desc),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        // Compact Quick Action Pills: Search • Pin • Ludo Invite • Chat Lock
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HeaderQuickActionPill(
                                icon = Icons.Rounded.Search,
                                label = "Search",
                                isActive = isSearchOpen,
                                onClick = {
                                    isSearchOpen = !isSearchOpen
                                    if (!isSearchOpen) searchQuery = ""
                                },
                                modifier = Modifier.testTag("header_pill_search")
                            )
                            HeaderQuickActionPill(
                                icon = Icons.Outlined.PushPin,
                                label = if (!chat.pinnedMessageText.isNullOrBlank()) "Pinned" else "Pin",
                                isActive = !chat.pinnedMessageText.isNullOrBlank(),
                                onClick = {
                                    val pinnedId = chat.pinnedMessageId
                                    if (pinnedId != null) {
                                        val idx = reversedMessages.indexOfFirst { it.id == pinnedId }
                                        if (idx >= 0) {
                                            scope.launch { listState.animateScrollToItem(idx) }
                                        } else {
                                            onShowSnackbar("Pinned: ${chat.pinnedMessageText.orEmpty()}")
                                        }
                                    } else {
                                        onShowSnackbar("Long-press any message to pin it to this chat.")
                                    }
                                },
                                modifier = Modifier.testTag("header_pill_pin")
                            )
                            HeaderQuickActionPill(
                                icon = Icons.Rounded.Casino,
                                label = "Ludo Invite",
                                isActive = false,
                                onClick = onInviteToLudo,
                                modifier = Modifier.testTag("header_pill_ludo")
                            )
                            HeaderQuickActionPill(
                                icon = if (isChatLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                label = if (isChatLocked) "Locked" else "Chat Lock",
                                isActive = isChatLocked,
                                onClick = { isChatLocked = !isChatLocked },
                                modifier = Modifier.testTag("header_pill_lock")
                            )
                        }

                        // Collapsible Inline Search Bar
                        AnimatedVisibility(
                            visible = isSearchOpen,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it.take(80) },
                                placeholder = {
                                    Text("Search in this chat…", style = MaterialTheme.typography.bodySmall)
                                },
                                singleLine = true,
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (searchQuery.isNotBlank()) {
                                            Text(
                                                text = "${filteredMessages.size}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = chatColors.displayAccent
                                            )
                                        }
                                        IconButton(onClick = {
                                            searchQuery = ""
                                            isSearchOpen = false
                                        }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Close search", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 8.dp)
                                    .testTag("chat_inline_search_input")
                            )
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            thickness = 1.dp
                        )
                    }
                }

                // Pinned Message Translucent Bar
                if (!chat.pinnedMessageText.isNullOrBlank()) {
                    Surface(
                        color = chatColors.translucentBarBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pinned_message_banner")
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PushPin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.chats_pinned_label),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = chat.pinnedMessageText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = onUnpinMessage,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("unpin_message_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.chats_unpin_desc),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                thickness = 1.dp
                            )
                        }
                    }
                }
            }

            // 2. Dynamically sized Message Feed (weight(1f)) sitting cleanly between TopBar and Composer
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    messagesState.isLoading && messages.isEmpty() -> {
                        MessageFeedSkeleton(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 12.dp)
                        )
                    }

                    messagesState.errorMessage != null && messages.isEmpty() -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        ) {
                            Text(
                                text = messagesState.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }

                    messages.isEmpty() && !uploadState.isUploading -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = stringResource(R.string.chats_no_messages_yet),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 12.dp,
                                bottom = 10.dp
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (isChatLocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Modifier.blur(20.dp)
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                        // Index 0 (bottom): Blurry Media Preview Bubble while uploading
                        if (uploadState.isUploading) {
                            item(key = "uploading_media_preview") {
                                UploadingMediaBubble(
                                    previewUri = uploadState.previewUri,
                                    progress = uploadState.progress,
                                    statusLabel = uploadState.statusLabel,
                                    onCancel = onCancelUpload,
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                            }
                        }

                        // Reversed items: index 0 = newest message at bottom, zero scroll-jump jitter!
                        items(
                            count = reversedMessages.size,
                            key = { revIdx -> reversedMessages[revIdx].id }
                        ) { revIdx ->
                            val chronoIndex = filteredMessages.size - 1 - revIdx
                            val msg = reversedMessages[revIdx]
                            val prev = filteredMessages.getOrNull(chronoIndex - 1)
                            val next = filteredMessages.getOrNull(chronoIndex + 1)

                            val currentDay = ChatSchemaConstants.dayBucketKey(msg.createdAt)
                            val prevDay = prev?.let { ChatSchemaConstants.dayBucketKey(it.createdAt) }
                            val showDayDivider = prev == null || currentDay != prevDay

                            // Smart 2-minute bubble grouping
                            val groupedWithPrev = !showDayDivider &&
                                prev != null &&
                                prev.senderId == msg.senderId &&
                                ChatSchemaConstants.isWithinGroupingWindow(prev.createdAt, msg.createdAt)
                            val groupedWithNext = next != null &&
                                ChatSchemaConstants.dayBucketKey(next.createdAt) == currentDay &&
                                next.senderId == msg.senderId &&
                                ChatSchemaConstants.isWithinGroupingWindow(msg.createdAt, next.createdAt)

                            val topGap = if (groupedWithPrev) 2.dp else 10.dp
                            val senderPhoto = chat.participantInfo[msg.senderId]?.photoURL.orEmpty()
                            val msgTimeMs = msg.createdAt?.toDate()?.time ?: 0L
                            val isSeenByOther = msg.senderId == currentUserId &&
                                !msg.isSendingLocal &&
                                !msg.isFailedLocal &&
                                msgTimeMs > 0L &&
                                chat.lastReadAt.any { (uid, readTs) ->
                                    uid != currentUserId && readTs.toDate().time >= msgTimeMs
                                }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (showDayDivider) {
                                    DayDividerPill(
                                        label = ChatSchemaConstants.formatDayHeader(msg.createdAt),
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    )
                                }

                                SwipeableMessageBubbleRow(
                                    message = msg,
                                    currentUserId = currentUserId,
                                    senderPhotoUrl = senderPhoto,
                                    isOwnMessage = msg.senderId == currentUserId,
                                    isSeenByOther = isSeenByOther,
                                    showSenderName = chat.isGroup && msg.senderId != currentUserId && !groupedWithPrev,
                                    isFirstInGroup = !groupedWithPrev,
                                    isLastInGroup = !groupedWithNext,
                                    audioState = audioState,
                                    onToggleAudioPlay = { msgId, url -> playbackManager.togglePlay(msgId, url) },
                                    onAudioSeek = { msgId, frac -> playbackManager.seekToFraction(msgId, frac) },
                                    onAudioCycleSpeed = { msgId -> playbackManager.cycleSpeed(msgId) },
                                    onTogglePollVote = onTogglePollVote,
                                    onOpenPhotoLightbox = onOpenPhotoLightbox,
                                    onOpenVideoPlayer = onOpenVideoPlayer,
                                    onCopyCode = { onCopyCode() },
                                    onSwipeReply = {
                                        if (!msg.deleted && !msg.isSendingLocal && !msg.isFailedLocal) onStartReply(msg)
                                    },
                                    onDoubleTapHeart = {
                                        if (!msg.deleted && !msg.isSendingLocal && !msg.isFailedLocal) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onToggleReaction(msg.id, "❤️")
                                        }
                                    },
                                    onReactionChipClick = { emoji ->
                                        if (!msg.deleted && !msg.isSendingLocal && !msg.isFailedLocal) {
                                            onToggleReaction(msg.id, emoji)
                                        }
                                    },
                                    onLongPressActions = {
                                        if (!msg.isSendingLocal && !msg.isFailedLocal) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            actionTargetMessage = msg
                                        }
                                    },
                                    onRetryFailed = { onRetryFailedMessage(msg.id) },
                                    onJoinLudoInvite = onJoinLudoInvite,
                                    modifier = Modifier.padding(top = topGap)
                                )
                            }
                        }

                        // Top of list (last item in reverseLayout): Load Older button
                        if (messagesState.canLoadOlder && searchQuery.isBlank()) {
                            item(key = "load_older_header") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadOlderMessages,
                                        enabled = !messagesState.isLoadingOlder,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.testTag("load_older_button")
                                    ) {
                                        if (messagesState.isLoadingOlder) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.chats_loading_older))
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.ExpandLess,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.chats_load_older))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

                // Local Session Privacy Shield overlay when Chat Lock is toggled on
                androidx.compose.animation.AnimatedVisibility(
                    visible = isChatLocked,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (chatColors.isNoirDark) Color(0xE009090D) else Color(0xE8F7F6F2)
                            )
                            .clickable { isChatLocked = false }
                            .testTag("chat_lock_privacy_overlay"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 10.dp,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Chat locked",
                                    tint = chatColors.displayAccent,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "Privacy Shield Active",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Messages are blurred for privacy. Tap anywhere to unlock.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Floating Scalloped Sticky Date Sticker (visible ONLY while scrolling, fades out when idle)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showFloatingDatePill && floatingDateLabel.isNotBlank(),
                    enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                    exit = fadeOut() + scaleOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                ) {
                    ScallopedStickerBadge(
                        label = floatingDateLabel,
                        compact = true,
                        tiltDegrees = -2f,
                        modifier = Modifier.testTag("floating_sticky_date_pill")
                    )
                }

                // Scroll-to-Bottom FAB with Live Unread Badge (always anchored neatly above the composer)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isAtBottom && messages.isNotEmpty(),
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 12.dp)
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        SmallFloatingActionButton(
                            onClick = {
                                unreadWhileScrolledUp = 0
                                scope.launch {
                                    listState.animateScrollToItem(0)
                                }
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("scroll_to_bottom_fab")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.chats_scroll_bottom_desc)
                            )
                        }
                        if (unreadWhileScrolledUp > 0) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .offset(x = 4.dp, y = (-6).dp)
                                    .testTag("unread_count_badge")
                            ) {
                                Text(
                                    text = if (unreadWhileScrolledUp > 99) "99+" else unreadWhileScrolledUp.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Bottom Composer sitting at the bottom of the Column, rising smoothly with the keyboard
            FloatingPillComposer(
                composerText = composerText,
                replyTarget = replyTarget,
                editingTarget = editingTarget,
                isUploading = uploadState.isUploading,
                isRecordingVoice = isRecordingVoice,
                isVoiceLocked = isVoiceLocked,
                recordingElapsedSec = recordingElapsedSec,
                voiceAmplitude = voiceAmplitude,
                recentMediaUrls = recentMediaUrls,
                showQuickMediaStrip = showQuickMediaStrip,
                onToggleQuickMediaStrip = { showQuickMediaStrip = !showQuickMediaStrip },
                onQuickPickPhoto = {
                    showQuickMediaStrip = false
                    multiPhotoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onQuickPickVideo = {
                    showQuickMediaStrip = false
                    videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                onQuickOpenDoodle = {
                    showQuickMediaStrip = false
                    onOpenDoodleModal()
                },
                onQuickOpenPoll = {
                    showQuickMediaStrip = false
                    onOpenPollModal()
                },
                onOpenPhotoPreview = onOpenPhotoLightbox,
                onComposerTextChanged = onComposerTextChanged,
                onSendMessage = onSendMessage,
                onCancelReply = onCancelReply,
                onCancelEditing = onCancelEditing,
                onOpenAttachments = { isAttachSheetOpen = true },
                onOpenGifPicker = onOpenGifPicker,
                onStartVoiceTap = { ensureMicAndStart(true) },
                onStartVoiceHold = { ensureMicAndStart(false) },
                onLockVoiceRecording = { isVoiceLocked = true },
                onCancelVoiceRecording = {
                    voiceRecorder.cancelAndDelete()
                    isRecordingVoice = false
                    isVoiceLocked = false
                },
                onSendVoiceRecording = {
                    isRecordingVoice = false
                    isVoiceLocked = false
                    voiceRecorder.stopAndCollect()
                        .onSuccess { (file, sec) -> onSendVoiceNote(file, sec) }
                        .onFailure { err ->
                            onShowSnackbar(err.localizedMessage ?: "Recording was too short")
                        }
                },
                applyBottomInsets = false,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 5. Blurred Dimmed Long-Press Context Overlay (Floating Emoji Pill Bar + Actions)
        MessageContextOverlay(
            target = actionTargetMessage,
            currentUserId = currentUserId,
            isPinned = actionTargetMessage?.id != null && actionTargetMessage?.id == chat.pinnedMessageId,
            onDismiss = { actionTargetMessage = null },
            onReact = { msg, emoji -> onToggleReaction(msg.id, emoji) },
            onReply = { msg -> onStartReply(msg) },
            onCopy = { msg ->
                val payload = msg.text.ifBlank { msg.mediaUrl.orEmpty() }
                if (payload.isNotBlank()) {
                    clipboardManager.setText(AnnotatedString(payload))
                    onCopyMessage(payload)
                }
            },
            onEdit = { msg -> onStartEditing(msg) },
            onPinToggle = { msg ->
                if (chat.pinnedMessageId == msg.id) onUnpinMessage() else onPinMessage(msg)
            },
            onDelete = { msg -> onDeleteMessage(msg) }
        )
    }

    if (isAttachSheetOpen) {
        AttachmentPickerSheet(
            onDismiss = { isAttachSheetOpen = false },
            onPickPhoto = {
                multiPhotoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickVideo = {
                videoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            onPickFile = {
                documentPickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "text/plain",
                        "application/zip",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    )
                )
            },
            onCreatePoll = onOpenPollModal,
            onOpenDoodle = onOpenDoodleModal
        )
    }
}

@Composable
private fun DayDividerPill(
    label: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        ScallopedStickerBadge(
            label = label,
            compact = true,
            tiltDegrees = -2f
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeableMessageBubbleRow(
    message: ChatMessage,
    currentUserId: String,
    senderPhotoUrl: String,
    isOwnMessage: Boolean,
    isSeenByOther: Boolean,
    showSenderName: Boolean,
    isFirstInGroup: Boolean,
    isLastInGroup: Boolean,
    audioState: AudioPlaybackUiState,
    onToggleAudioPlay: (String, String) -> Unit,
    onAudioSeek: (String, Float) -> Unit,
    onAudioCycleSpeed: (String) -> Unit,
    onTogglePollVote: (String, String) -> Unit,
    onOpenPhotoLightbox: (String) -> Unit,
    onOpenVideoPlayer: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onSwipeReply: () -> Unit,
    onDoubleTapHeart: () -> Unit,
    onReactionChipClick: (String) -> Unit,
    onLongPressActions: () -> Unit,
    onRetryFailed: () -> Unit = {},
    onJoinLudoInvite: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }
    var hapticTriggered by remember { mutableStateOf(false) }

    val triggerThresholdPx = 110f
    val maxSwipePx = 160f

    // Modern asymmetric message bubble corners: 20dp outer, 6dp inner grouped
    val bubbleShape = if (isOwnMessage) {
        RoundedCornerShape(
            topStart = 20.dp,
            topEnd = if (isFirstInGroup) 20.dp else 6.dp,
            bottomStart = 20.dp,
            bottomEnd = 6.dp
        )
    } else {
        RoundedCornerShape(
            topStart = if (isFirstInGroup) 20.dp else 6.dp,
            topEnd = 20.dp,
            bottomStart = 6.dp,
            bottomEnd = 20.dp
        )
    }

    val bubbleColor = if (isOwnMessage) chatColors.outgoingBubble else chatColors.incomingBubble
    val textColor = if (isOwnMessage) chatColors.onOutgoingBubble else chatColors.onIncomingBubble
    val timeColor = if (isOwnMessage) chatColors.outgoingTimestamp else chatColors.incomingTimestamp
    val border = when {
        message.isFailedLocal -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.error)
        !isOwnMessage -> BorderStroke(1.dp, chatColors.hairlineBorder)
        chatColors.isNoirDark -> BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
        else -> null
    }

    val minWidth = when (message.messageType) {
        MessageType.POLL, MessageType.AUDIO, MessageType.FILE, MessageType.VIDEO -> 248.dp
        MessageType.IMAGE, MessageType.GIF -> 196.dp
        MessageType.TEXT -> 76.dp
    }

    val swipeProgress = (abs(dragOffsetX.value) / triggerThresholdPx).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(message.id, message.deleted, isOwnMessage) {
                if (message.deleted || message.isSendingLocal || message.isFailedLocal) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val reached = abs(dragOffsetX.value) >= triggerThresholdPx
                        hapticTriggered = false
                        scope.launch {
                            dragOffsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                        if (reached) onSwipeReply()
                    },
                    onDragCancel = {
                        hapticTriggered = false
                        scope.launch { dragOffsetX.animateTo(0f, spring()) }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = if (isOwnMessage) {
                            (dragOffsetX.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                        } else {
                            (dragOffsetX.value + dragAmount).coerceIn(0f, maxSwipePx)
                        }
                        scope.launch { dragOffsetX.snapTo(next) }
                        if (abs(next) >= triggerThresholdPx && !hapticTriggered) {
                            hapticTriggered = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                )
            }
    ) {
        // Curved Swipe-to-Reply Indicator behind bubble
        if (swipeProgress > 0.08f) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .align(if (isOwnMessage) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 8.dp)
                    .size(34.dp)
                    .scale(0.6f + 0.4f * swipeProgress)
                    .alpha(swipeProgress)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "Swipe to reply",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffsetX.value.roundToInt(), 0) },
            horizontalArrangement = if (isOwnMessage) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            // Shared Incoming Avatar ONLY on the last bubble of a 2-minute cluster
            if (!isOwnMessage) {
                if (isLastInGroup) {
                    UserAvatar(
                        name = message.senderName.ifBlank { "Member" },
                        photoUrl = senderPhotoUrl,
                        size = 30.dp
                    )
                } else {
                    Spacer(modifier = Modifier.width(30.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Column(
                horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start
            ) {
                if (showSenderName) {
                    Text(
                        text = message.senderName.ifBlank { "Member" },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 10.dp, bottom = 3.dp)
                    )
                }

                Surface(
                    shape = bubbleShape,
                    color = bubbleColor,
                    border = border,
                    tonalElevation = if (isOwnMessage) 0.dp else 1.dp,
                    modifier = Modifier
                        .widthIn(min = minWidth, max = 520.dp)
                        .alpha(if (message.isSendingLocal) 0.78f else 1f)
                        .clip(bubbleShape)
                        .pointerInput(message.id, message.deleted) {
                            detectTapGestures(
                                onDoubleTap = { onDoubleTapHeart() },
                                onLongPress = { onLongPressActions() }
                            )
                        }
                        .testTag("message_bubble_${message.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        if (message.replyTo != null && !message.deleted) {
                            QuotedReplyBox(
                                reply = message.replyTo,
                                isOwnMessage = isOwnMessage,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }

                        if (message.deleted) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DoNotDisturb,
                                    contentDescription = null,
                                    tint = timeColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.chats_deleted_message),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                    color = timeColor
                                )
                            }
                        } else {
                            when (message.messageType) {
                                MessageType.TEXT -> {
                                    val ludoInviteCode = LudoInviteCodec.extractRoomCode(message.text)
                                    if (ludoInviteCode != null) {
                                        LudoInviteMessageCard(
                                            roomCode = ludoInviteCode,
                                            isOwnMessage = isOwnMessage,
                                            textColor = textColor,
                                            onTapJoin = { onJoinLudoInvite(ludoInviteCode) }
                                        )
                                    } else {
                                        MarkdownMessageContent(
                                            text = message.text,
                                            isOwnMessage = isOwnMessage,
                                            textColor = textColor,
                                            onCopyCode = onCopyCode
                                        )
                                    }
                                }
                                MessageType.IMAGE -> {
                                    ImageMessageBlock(
                                        message = message,
                                        isOwnMessage = isOwnMessage,
                                        textColor = textColor,
                                        onOpenLightbox = onOpenPhotoLightbox,
                                        onCopyCode = onCopyCode
                                    )
                                }
                                MessageType.VIDEO -> {
                                    VideoMessageBlock(
                                        message = message,
                                        isOwnMessage = isOwnMessage,
                                        textColor = textColor,
                                        onPlayVideo = onOpenVideoPlayer,
                                        onCopyCode = onCopyCode
                                    )
                                }
                                MessageType.AUDIO -> {
                                    AudioMessageBlock(
                                        message = message,
                                        isOwnMessage = isOwnMessage,
                                        textColor = textColor,
                                        audioState = audioState,
                                        onTogglePlay = onToggleAudioPlay,
                                        onSeek = onAudioSeek,
                                        onCycleSpeed = onAudioCycleSpeed
                                    )
                                }
                                MessageType.FILE -> {
                                    FileMessageBlock(
                                        message = message,
                                        isOwnMessage = isOwnMessage,
                                        textColor = textColor
                                    )
                                }
                                MessageType.POLL -> {
                                    val poll = message.poll
                                    if (poll != null) {
                                        PollMessageBlock(
                                            message = message,
                                            poll = poll,
                                            currentUserId = currentUserId,
                                            isOwnMessage = isOwnMessage,
                                            textColor = textColor,
                                            onToggleVote = onTogglePollVote
                                        )
                                    } else {
                                        MarkdownMessageContent(
                                            text = message.text,
                                            isOwnMessage = isOwnMessage,
                                            textColor = textColor,
                                            onCopyCode = onCopyCode
                                        )
                                    }
                                }
                                MessageType.GIF -> {
                                    GifMessageBlock(
                                        message = message,
                                        isOwnMessage = isOwnMessage,
                                        textColor = textColor
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (message.edited && !message.deleted) {
                                Text(
                                    text = stringResource(R.string.chats_edited_tag),
                                    style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                    color = timeColor.copy(alpha = 0.85f)
                                )
                            }
                            Text(
                                text = ChatSchemaConstants.formatMessageTime(message.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = timeColor
                            )
                            when {
                                message.isFailedLocal -> {
                                    Surface(
                                        onClick = onRetryFailed,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.testTag("retry_message_${message.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Retry sending",
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "Retry",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                                message.isSendingLocal -> {
                                    Icon(
                                        imageVector = Icons.Outlined.Schedule,
                                        contentDescription = "Sending",
                                        tint = timeColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                isOwnMessage && !message.deleted -> {
                                    Icon(
                                        imageVector = if (isSeenByOther) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                        contentDescription = if (isSeenByOther) "Seen" else "Sent",
                                        tint = if (isSeenByOther) chatColors.displayAccent else timeColor.copy(alpha = 0.75f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Spring-animated Reaction Chips tucked neatly under the bubble
                if (message.reactions.isNotEmpty() && !message.deleted) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .padding(top = 3.dp, start = 4.dp, end = 4.dp)
                            .testTag("message_reactions_${message.id}")
                    ) {
                        message.reactions.entries.forEach { (emoji, uids) ->
                            val reactedByMe = currentUserId in uids
                            Surface(
                                shape = CircleShape,
                                color = if (reactedByMe) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (reactedByMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onReactionChipClick(emoji) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(text = emoji, style = MaterialTheme.typography.labelSmall)
                                    if (uids.size > 1) {
                                        Text(
                                            text = uids.size.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (reactedByMe) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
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

@Composable
private fun QuotedReplyBox(
    reply: ReplyPreview,
    isOwnMessage: Boolean,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val bgColor = if (isOwnMessage) chatColors.outgoingReplyBg else chatColors.incomingReplyBg
    val barColor = if (isOwnMessage) chatColors.outgoingReplyBar else chatColors.incomingReplyBar
    val titleColor = if (isOwnMessage) chatColors.outgoingReplyBar else MaterialTheme.colorScheme.primary
    val bodyColor = if (isOwnMessage) {
        chatColors.onOutgoingBubble.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(barColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = reply.senderName.ifBlank { "Member" },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = reply.textSnippet,
                style = MaterialTheme.typography.bodySmall,
                color = bodyColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EmptyConversationPane(modifier: Modifier = Modifier) {
    val chatColors = MorganThemeDefaults.chatColors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(chatColors.chatFeedCanvas)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_chat_1796446417801),
                    contentDescription = stringResource(R.string.empty_illustration_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.chats_select_prompt_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.chats_select_prompt_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LudoInviteMessageCard(
    roomCode: String,
    isOwnMessage: Boolean,
    textColor: Color,
    onTapJoin: () -> Unit
) {
    Surface(
        onClick = onTapJoin,
        shape = RoundedCornerShape(16.dp),
        color = if (isOwnMessage) {
            Color.Black.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        modifier = Modifier
            .widthIn(min = 210.dp)
            .testTag("ludo_invite_bubble_$roomCode")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LudoTopBarEmblem(hasActiveRoom = true, size = 30.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Join my Ludo Room: $roomCode",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = textColor
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.ludo_invite_tap_join),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isOwnMessage) textColor.copy(alpha = 0.82f) else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun HeaderQuickActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isActive) {
            chatColors.displayAccent.copy(alpha = 0.18f)
        } else if (chatColors.isNoirDark) {
            Color.White.copy(alpha = 0.06f)
        } else {
            Color.Black.copy(alpha = 0.05f)
        },
        border = BorderStroke(
            1.dp,
            if (isActive) chatColors.displayAccent.copy(alpha = 0.65f) else chatColors.hairlineBorder
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) chatColors.displayAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isActive) chatColors.displayAccent else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PulsingOnlineDot(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "online_pulse")
    val scale by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "online_scale"
    )
    Box(
        modifier = modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(2.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(OnlinePresenceGreen)
    )
}

@Composable
private fun TypingDotsWaveform(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val d0 by transition.animateFloat(
        initialValue = 0f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(tween(420, delayMillis = 0, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "dot0"
    )
    val d1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(tween(420, delayMillis = 140, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "dot1"
    )
    val d2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(tween(420, delayMillis = 280, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "dot2"
    )
    val accent = MorganThemeDefaults.chatColors.displayAccent
    Row(
        modifier = modifier.testTag("typing_indicator_waveform"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = "typing",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = accent
        )
        listOf(d0, d1, d2).forEach { dy ->
            Box(
                modifier = Modifier
                    .offset(y = dy.dp)
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
    }
}

private fun formatRelativeLastSeen(lastSeenMs: Long): String {
    val diffMs = (System.currentTimeMillis() - lastSeenMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    return when {
        mins < 1L -> "Last seen just now"
        mins < 60L -> "Last seen ${mins}m ago"
        mins < 24L * 60L -> "Last seen ${mins / 60L}h ago"
        else -> "Last seen ${mins / (24L * 60L)}d ago"
    }
}

