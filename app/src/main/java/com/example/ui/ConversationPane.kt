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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.DoNotDisturb
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AudioPlaybackUiState
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.ChatWallpaper
import com.example.data.FeedbackManager
import com.example.data.MessageDeliveryStatus
import com.example.data.MessageType
import com.example.data.ReplyPreview
import com.example.data.TypingMemberInfo
import com.example.data.UserPresenceInfo
import com.example.data.VoiceCallManager
import com.example.data.VoiceCallUiState
import com.example.data.VoiceConnectionState
import com.example.data.VoiceNoteRecorder
import com.example.data.VoiceParticipant
import com.example.data.VoicePlaybackManager
import kotlinx.coroutines.flow.flowOf
import com.example.ludo.LudoInviteCodec
import com.example.ludo.LudoTopBarEmblem
import com.example.ui.components.AudioMessageBlock
import com.example.ui.components.FileMessageBlock
import com.example.ui.components.FloatingPillComposer
import com.example.ui.components.GifMessageBlock
import com.example.ui.components.GlowingVoiceOrb
import com.example.ui.components.ImageMessageBlock
import com.example.ui.components.InlineChatTextWithMeta
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.components.MessageContextOverlay
import com.example.ui.components.MessageFeedSkeleton
import com.example.ui.components.NoirMoodyWallpaperBackdrop
import com.example.ui.components.PollMessageBlock
import com.example.ui.components.UploadingMediaBubble
import com.example.ui.components.UserAvatar
import com.example.ui.components.VideoMessageBlock
import com.example.ui.components.canRenderInlineTimestamp
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.ObsidianIndigoEnd
import com.example.ui.theme.ObsidianLudoCardBg
import com.example.ui.theme.ObsidianMutedTickTint
import com.example.ui.theme.ObsidianSeenTickTint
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
    typingMembers: List<TypingMemberInfo> = emptyList(),
    onLifecycleResumedChanged: (Boolean) -> Unit = {},
    onClearTypingOnLeave: () -> Unit = {},
    onRetryFailedMessage: (String) -> Unit = {},
    onInviteToLudo: () -> Unit = {},
    currentUserDisplayName: String = "",
    isAdminSpectating: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val chatColors = MorganThemeDefaults.chatColors
    val listState = rememberLazyListState()
    val clipboardManager = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current

    DisposableEffect(lifecycleOwner, chat.id) {
        onLifecycleResumedChanged(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        )
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> onLifecycleResumedChanged(true)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    onLifecycleResumedChanged(false)
                    onClearTypingOnLeave()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onLifecycleResumedChanged(false)
            onClearTypingOnLeave()
        }
    }

    val typingLabel = remember(typingMembers, chat.isGroup, chat.participantInfo) {
        formatConversationTypingLabel(typingMembers, chat)
    }

    // Play subtle incoming-message blip when a new message from another participant arrives live
    var seededIncomingChatId by remember(chat.id) { mutableStateOf(false) }
    var lastSeenIncomingMsgId by remember(chat.id) { mutableStateOf<String?>(null) }
    val latestMessage = messagesState.messages.lastOrNull()
    LaunchedEffect(chat.id, latestMessage?.id, messagesState.isLoading) {
        if (messagesState.isLoading) return@LaunchedEffect
        val latest = latestMessage
        if (!seededIncomingChatId) {
            seededIncomingChatId = true
            lastSeenIncomingMsgId = latest?.id
            return@LaunchedEffect
        }
        if (latest != null &&
            latest.id != lastSeenIncomingMsgId &&
            latest.senderId != currentUserId &&
            !latest.deleted
        ) {
            lastSeenIncomingMsgId = latest.id
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                FeedbackManager.playMessageReceived()
            }
        } else if (latest != null) {
            lastSeenIncomingMsgId = latest.id
        }
    }

    var actionTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var isAttachSheetOpen by remember { mutableStateOf(false) }
    var showQuickMediaStrip by remember(chat.id) { mutableStateOf(false) }
    var isSearchOpen by remember(chat.id) { mutableStateOf(false) }
    var searchQuery by remember(chat.id) { mutableStateOf("") }
    var isChatLocked by remember(chat.id) { mutableStateOf(false) }
    var isOverflowMenuOpen by remember(chat.id) { mutableStateOf(false) }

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

    LaunchedEffect(typingMembers.isNotEmpty()) {
        if (typingMembers.isNotEmpty() && isAtBottom) {
            listState.animateScrollToItem(index = 0)
        }
    }

    val dayKeys = remember(filteredMessages) {
        filteredMessages.map { ChatSchemaConstants.dayBucketKey(it.createdAt) }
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

    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val chatVoiceChannelId = remember(chat.id) { VoiceCallManager.chatChannelId(chat.id) }
    val canUseLiveVoice = !isAdminSpectating && !chat.isDemoChat
    val voicePresenceFlow = remember(chatVoiceChannelId, canUseLiveVoice) {
        if (canUseLiveVoice) VoiceCallManager.observeChannelPresence(chatVoiceChannelId)
        else flowOf(emptyList())
    }
    val channelVoiceParticipants by voicePresenceFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val isInThisChatVoice = canUseLiveVoice && voiceState.isInChannel(chatVoiceChannelId)
    val otherVoiceParticipants = remember(channelVoiceParticipants, currentUserId) {
        channelVoiceParticipants.filter { it.uid != currentUserId }
    }

    LaunchedEffect(voiceState.errorMessage) {
        val err = voiceState.errorMessage ?: return@LaunchedEffect
        onShowSnackbar(err)
        VoiceCallManager.clearError()
    }

    val startJoinChatVoice: () -> Unit = {
        val resolvedName = currentUserDisplayName.ifBlank {
            chat.participantInfo[currentUserId]?.displayName?.ifBlank {
                chat.participantInfo[currentUserId]?.username
            } ?: "You"
        }
        VoiceCallManager.joinChannel(
            channelId = chatVoiceChannelId,
            contextLabel = title,
            firebaseUid = currentUserId,
            displayName = resolvedName,
            defaultSpeaker = true
        )
    }

    val chatVoicePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startJoinChatVoice()
        } else {
            onShowSnackbar("Microphone permission is needed to join live voice.")
        }
    }

    val requestJoinChatVoice: () -> Unit = {
        FeedbackManager.playUiTap()
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            startJoinChatVoice()
        } else {
            chatVoicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(chatColors.opaqueBarBg)
    ) {
        // Strict 3-tier vertical layout: Opaque Top Bar -> Clipped Message Feed -> Opaque Bottom Composer.
        // Guarantees messages NEVER bleed behind the header or system navigation bar.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (actionTargetMessage != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(12.dp)
                    } else {
                        Modifier
                    }
                )
        ) {
            // 1. Single-Row Opaque Top Header (extends behind status bar, 58dp main row, 0.5dp hairline)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(chatColors.opaqueBarBg)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .padding(horizontal = 4.dp),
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
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(12.dp))
                    }

                    Box {
                        UserAvatar(
                            name = title,
                            photoUrl = photoUrl,
                            size = 36.dp,
                            isGroup = chat.isGroup
                        )
                        if (!chat.isGroup && (dmPresence.isOnline || chat.isDemoChat)) {
                            PulsingOnlineDot(
                                bgColor = chatColors.opaqueBarBg,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 1.dp, y = 1.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 16.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        when {
                            typingLabel != null -> {
                                Text(
                                    text = typingLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.sp
                                    ),
                                    color = chatColors.displayAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("chat_topbar_typing_status")
                                )
                            }
                            !chat.isGroup && (dmPresence.isOnline || chat.isDemoChat) -> {
                                Text(
                                    text = "Online",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.sp
                                    ),
                                    color = OnlinePresenceGreen,
                                    maxLines = 1
                                )
                            }
                            !chat.isGroup && dmPresence.lastChangedMs > 0L -> {
                                Text(
                                    text = formatRelativeLastSeen(dmPresence.lastChangedMs),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            else -> {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        letterSpacing = 0.sp
                                    ),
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
                            size = 30.dp,
                            modifier = Modifier.padding(end = 2.dp)
                        )
                    }

                    if (canUseLiveVoice) {
                        IconButton(
                            onClick = {
                                if (isInThisChatVoice) {
                                    FeedbackManager.playUiTap()
                                    VoiceCallManager.toggleMute()
                                } else {
                                    requestJoinChatVoice()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("header_pill_voice_call")
                        ) {
                            Icon(
                                imageVector = if (isInThisChatVoice || otherVoiceParticipants.isNotEmpty()) {
                                    Icons.Rounded.GraphicEq
                                } else {
                                    Icons.Rounded.HeadsetMic
                                },
                                contentDescription = if (isInThisChatVoice) "Live voice active" else "Start or join live voice",
                                tint = when {
                                    isInThisChatVoice -> OnlinePresenceGreen
                                    otherVoiceParticipants.isNotEmpty() -> OnlinePresenceGreen
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    // Single crisp Ludo icon button
                    IconButton(
                        onClick = onInviteToLudo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("header_pill_ludo")
                    ) {
                        LudoTopBarEmblem(
                            hasActiveRoom = false,
                            size = 21.dp
                        )
                    }

                    // Overflow menu button (Search, Pin, Chat Lock, Theme)
                    Box {
                        IconButton(
                            onClick = { isOverflowMenuOpen = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_overflow_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Chat options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = isOverflowMenuOpen,
                            onDismissRequest = { isOverflowMenuOpen = false },
                            containerColor = if (chatColors.isNoirDark) Color(0xFF171822) else Color.White
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isSearchOpen) "Close Search" else "Search",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    isOverflowMenuOpen = false
                                    isSearchOpen = !isSearchOpen
                                    if (!isSearchOpen) searchQuery = ""
                                },
                                modifier = Modifier.testTag("header_pill_search")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (!chat.pinnedMessageText.isNullOrBlank()) "Jump to Pinned" else "Pin Message",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    isOverflowMenuOpen = false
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
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isChatLocked) "Unlock Chat" else "Chat Lock",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isChatLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    isOverflowMenuOpen = false
                                    isChatLocked = !isChatLocked
                                },
                                modifier = Modifier.testTag("header_pill_lock")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Theme: ${chatWallpaper.label}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Palette,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    isOverflowMenuOpen = false
                                    onCycleWallpaper()
                                    onShowSnackbar("Backdrop: ${chatWallpaper.next().label}")
                                },
                                modifier = Modifier.testTag("chat_wallpaper_button")
                            )
                        }
                    }
                }

                // Live Voice Banner (Joinable) or Slim Floating Active Voice Bar
                AnimatedVisibility(
                    visible = canUseLiveVoice && !isInThisChatVoice && otherVoiceParticipants.isNotEmpty(),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    LiveVoiceJoinBanner(
                        participants = otherVoiceParticipants,
                        onJoinClick = requestJoinChatVoice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                AnimatedVisibility(
                    visible = isInThisChatVoice,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    ActiveChatVoiceBar(
                        voiceState = voiceState,
                        participants = channelVoiceParticipants,
                        chat = chat,
                        currentUserId = currentUserId,
                        onToggleMute = {
                            FeedbackManager.playUiTap()
                            VoiceCallManager.toggleMute()
                        },
                        onToggleSpeaker = {
                            FeedbackManager.playUiTap()
                            VoiceCallManager.toggleSpeaker()
                        },
                        onLeaveVoice = {
                            FeedbackManager.playUiTap()
                            VoiceCallManager.leaveChannel()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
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
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 8.dp)
                            .testTag("chat_inline_search_input")
                    )
                }

                // Pinned Message Opaque Bar
                if (!chat.pinnedMessageText.isNullOrBlank()) {
                    HorizontalDivider(
                        color = chatColors.barHairline,
                        thickness = 0.5.dp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("pinned_message_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PushPin,
                            contentDescription = null,
                            tint = chatColors.displayAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.chats_pinned_label),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                ),
                                color = chatColors.displayAccent
                            )
                            Text(
                                text = chat.pinnedMessageText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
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
                }

                HorizontalDivider(
                    color = chatColors.barHairline,
                    thickness = 0.5.dp
                )
            }

            // 2. Clipped Message Feed sitting cleanly between Opaque TopBar and Opaque Composer
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(chatColors.chatFeedCanvas)
                    .clipToBounds()
            ) {
                NoirMoodyWallpaperBackdrop(
                    wallpaper = chatWallpaper,
                    modifier = Modifier.fillMaxSize()
                )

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
                            shape = RoundedCornerShape(16.dp),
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

                    messages.isEmpty() && !uploadState.isUploading && typingMembers.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = chatColors.datePillBg
                            ) {
                                Text(
                                    text = stringResource(R.string.chats_no_messages_yet),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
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
                                top = 10.dp,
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
                            // Index 0 (bottom): Instagram-style 3-dot animated incoming typing bubble
                            if (typingMembers.isNotEmpty() && searchQuery.isBlank()) {
                                item(key = "typing_indicator_bubble", contentType = "typing_indicator") {
                                    IncomingTypingBubble(
                                        groupTypingLabel = if (chat.isGroup) typingLabel else null,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }
                            }

                            // Blurry Media Preview Bubble while uploading
                            if (uploadState.isUploading) {
                                item(key = "uploading_media_preview", contentType = "uploading_media") {
                                    UploadingMediaBubble(
                                        previewUri = uploadState.previewUri,
                                        progress = uploadState.progress,
                                        statusLabel = uploadState.statusLabel,
                                        onCancel = onCancelUpload,
                                        modifier = Modifier.padding(top = 10.dp)
                                    )
                                }
                            }

                            // Reversed items: index 0 = newest message at bottom
                            items(
                                count = reversedMessages.size,
                                key = { revIdx -> reversedMessages[revIdx].id },
                                contentType = { revIdx ->
                                    val m = reversedMessages[revIdx]
                                    "${m.type}_${m.senderId == currentUserId}"
                                }
                            ) { revIdx ->
                                val chronoIndex = filteredMessages.size - 1 - revIdx
                                val msg = reversedMessages[revIdx]
                                val prev = filteredMessages.getOrNull(chronoIndex - 1)
                                val next = filteredMessages.getOrNull(chronoIndex + 1)

                                // Deduplicate date headers strictly by calendar day (yyyy-MM-dd)
                                val currentDay = dayKeys[chronoIndex]
                                val prevDay = if (chronoIndex > 0) dayKeys[chronoIndex - 1] else null
                                val nextDay = if (chronoIndex + 1 < dayKeys.size) dayKeys[chronoIndex + 1] else null
                                val showDayDivider = chronoIndex == 0 || currentDay != prevDay

                                // Tight 2-minute consecutive message grouping
                                val groupedWithPrev = !showDayDivider &&
                                    prev != null &&
                                    prev.senderId == msg.senderId &&
                                    ChatSchemaConstants.isWithinGroupingWindow(prev.createdAt, msg.createdAt)
                                val groupedWithNext = next != null &&
                                    nextDay == currentDay &&
                                    next.senderId == msg.senderId &&
                                    ChatSchemaConstants.isWithinGroupingWindow(msg.createdAt, next.createdAt)

                                val topGap = if (groupedWithPrev) 2.dp else 10.dp
                                val senderPhoto = chat.participantInfo[msg.senderId]?.photoURL.orEmpty()
                                val receiptStatus = if (msg.senderId == currentUserId) {
                                    chat.receiptStatusFor(
                                        currentUserId = currentUserId,
                                        messageTimestampMs = msg.serverTimestampMs,
                                        isSendingLocal = msg.isSendingLocal,
                                        isFailedLocal = msg.isFailedLocal
                                    )
                                } else {
                                    MessageDeliveryStatus.SENT
                                }

                                Column(modifier = Modifier.fillMaxWidth()) {
                                    if (showDayDivider) {
                                        DayDividerPill(
                                            label = ChatSchemaConstants.formatDayHeader(msg.createdAt),
                                            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
                                        )
                                    }

                                    SwipeableMessageBubbleRow(
                                        message = msg,
                                        currentUserId = currentUserId,
                                        senderPhotoUrl = senderPhoto,
                                        isGroupChat = chat.isGroup,
                                        isOwnMessage = msg.senderId == currentUserId,
                                        receiptStatus = receiptStatus,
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

                            // Top of list (last item in reverseLayout): sleek borderless Load Older pill
                            if (messagesState.canLoadOlder && searchQuery.isBlank()) {
                                item(key = "load_older_header") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp, bottom = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            onClick = onLoadOlderMessages,
                                            enabled = !messagesState.isLoadingOlder,
                                            shape = CircleShape,
                                            color = chatColors.datePillBg,
                                            modifier = Modifier.testTag("load_older_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (messagesState.isLoadingOlder) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(13.dp),
                                                        strokeWidth = 1.8.dp,
                                                        color = chatColors.datePillText
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.chats_loading_older),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Medium
                                                        ),
                                                        color = chatColors.datePillText
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ExpandLess,
                                                        contentDescription = null,
                                                        tint = chatColors.datePillText,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.chats_load_older),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Medium
                                                        ),
                                                        color = chatColors.datePillText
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
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.5.dp, chatColors.barHairline),
                            shadowElevation = 6.dp,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 26.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Chat locked",
                                    tint = chatColors.displayAccent,
                                    modifier = Modifier.size(32.dp)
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

                // Compact 34dp Scroll-to-Bottom Pill anchored 12dp above the composer
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isAtBottom && messages.isNotEmpty(),
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 12.dp)
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Surface(
                            onClick = {
                                unreadWhileScrolledUp = 0
                                scope.launch {
                                    listState.animateScrollToItem(0)
                                }
                            },
                            shape = CircleShape,
                            color = if (chatColors.isNoirDark) Color(0xFF1A1B24) else Color.White,
                            border = BorderStroke(0.5.dp, chatColors.barHairline),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("scroll_to_bottom_fab")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.chats_scroll_bottom_desc),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (unreadWhileScrolledUp > 0) {
                            Surface(
                                shape = CircleShape,
                                color = ObsidianIndigoEnd,
                                modifier = Modifier
                                    .offset(x = 4.dp, y = (-6).dp)
                                    .testTag("unread_count_badge")
                            ) {
                                Text(
                                    text = if (unreadWhileScrolledUp > 99) "99+" else unreadWhileScrolledUp.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Opaque Bottom Composer with navigationBarsPadding + imePadding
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
                applyBottomInsets = true,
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
    val chatColors = MorganThemeDefaults.chatColors
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = chatColors.datePillBg,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp
                ),
                color = chatColors.datePillText,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeableMessageBubbleRow(
    message: ChatMessage,
    currentUserId: String,
    senderPhotoUrl: String,
    isGroupChat: Boolean,
    isOwnMessage: Boolean,
    receiptStatus: MessageDeliveryStatus,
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

    // Adaptive grouped corners: 18dp outer, 5dp inner facing edge within a cluster
    val bubbleShape = if (isOwnMessage) {
        RoundedCornerShape(
            topStart = 18.dp,
            topEnd = if (isFirstInGroup) 18.dp else 5.dp,
            bottomStart = 18.dp,
            bottomEnd = if (isLastInGroup) 18.dp else 5.dp
        )
    } else {
        RoundedCornerShape(
            topStart = if (isFirstInGroup) 18.dp else 5.dp,
            topEnd = 18.dp,
            bottomStart = if (isLastInGroup) 18.dp else 5.dp,
            bottomEnd = 18.dp
        )
    }

    val textColor = if (isOwnMessage) chatColors.onOutgoingBubble else chatColors.onIncomingBubble
    val timeColor = if (isOwnMessage) chatColors.outgoingTimestamp else chatColors.incomingTimestamp
    val ludoInviteCode = if (!message.deleted && message.messageType == MessageType.TEXT) {
        LudoInviteCodec.extractRoomCode(message.text)
    } else {
        null
    }

    val isRichMediaBubble = message.messageType != MessageType.TEXT || message.deleted
    val minWidth = when (message.messageType) {
        MessageType.POLL, MessageType.AUDIO, MessageType.FILE, MessageType.VIDEO -> 244.dp
        MessageType.IMAGE, MessageType.GIF -> 196.dp
        MessageType.TEXT -> 52.dp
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
                    .size(32.dp)
                    .scale(0.6f + 0.4f * swipeProgress)
                    .alpha(swipeProgress)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "Swipe to reply",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(17.dp)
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
            // Hide avatars in 1-on-1 chats; show a compact 26dp avatar ONLY on the last bubble of a group cluster
            if (isGroupChat && !isOwnMessage) {
                if (isLastInGroup) {
                    UserAvatar(
                        name = message.senderName.ifBlank { "Member" },
                        photoUrl = senderPhotoUrl,
                        size = 26.dp
                    )
                } else {
                    Spacer(modifier = Modifier.width(26.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Column(
                horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start
            ) {
                if (showSenderName) {
                    Text(
                        text = message.senderName.ifBlank { "Member" },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp
                        ),
                        color = chatColors.displayAccent,
                        modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
                    )
                }

                if (ludoInviteCode != null) {
                    // Sleek standalone Ludo Invite Card — NEVER wrapped inside an outer bubble!
                    Column(
                        horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start,
                        modifier = Modifier.alpha(if (message.isSendingLocal) 0.78f else 1f)
                    ) {
                        StandaloneLudoInviteCard(
                            roomCode = ludoInviteCode,
                            onTapJoin = { onJoinLudoInvite(ludoInviteCode) },
                            onLongPress = onLongPressActions,
                            modifier = Modifier.testTag("message_bubble_${message.id}")
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        MessageMetaStamp(
                            message = message,
                            isOwnMessage = isOwnMessage,
                            receiptStatus = receiptStatus,
                            timeColor = chatColors.incomingTimestamp,
                            isStandalone = true,
                            onRetryFailed = onRetryFailed,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else {
                    // Obsidian Editorial Borderless Bubble (Indigo-Violet gradient for sent, matte charcoal for received)
                    val bubbleBgModifier = if (isOwnMessage) {
                        Modifier.background(chatColors.outgoingBubbleBrush, shape = bubbleShape)
                    } else {
                        Modifier.background(chatColors.incomingBubble, shape = bubbleShape)
                    }

                    val errorBorderModifier = if (message.isFailedLocal) {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.error, bubbleShape)
                    } else {
                        Modifier
                    }

                    val useInlineMeta = !message.deleted &&
                        message.messageType == MessageType.TEXT &&
                        message.replyTo == null &&
                        canRenderInlineTimestamp(message.text)

                    Box(
                        modifier = Modifier
                            .widthIn(min = minWidth, max = 304.dp)
                            .alpha(if (message.isSendingLocal) 0.78f else 1f)
                            .clip(bubbleShape)
                            .then(bubbleBgModifier)
                            .then(errorBorderModifier)
                            .pointerInput(message.id, message.deleted) {
                                detectTapGestures(
                                    onDoubleTap = { onDoubleTapHeart() },
                                    onLongPress = { onLongPressActions() }
                                )
                            }
                            .testTag("message_bubble_${message.id}")
                    ) {
                        if (useInlineMeta) {
                            Box(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                InlineChatTextWithMeta(
                                    text = message.text,
                                    isOwnMessage = isOwnMessage,
                                    textColor = textColor,
                                    metaContent = {
                                        MessageMetaStamp(
                                            message = message,
                                            isOwnMessage = isOwnMessage,
                                            receiptStatus = receiptStatus,
                                            timeColor = timeColor,
                                            onRetryFailed = onRetryFailed
                                        )
                                    }
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = if (isRichMediaBubble) 9.dp else 11.dp,
                                    vertical = if (isRichMediaBubble) 8.dp else 6.dp
                                )
                            ) {
                                if (message.replyTo != null && !message.deleted) {
                                    QuotedReplyBox(
                                        reply = message.replyTo,
                                        isOwnMessage = isOwnMessage,
                                        modifier = Modifier.padding(bottom = 5.dp)
                                    )
                                }

                                if (message.deleted) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DoNotDisturb,
                                            contentDescription = null,
                                            tint = timeColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.chats_deleted_message),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = FontFamily.SansSerif,
                                                fontSize = 13.5.sp,
                                                fontStyle = FontStyle.Italic
                                            ),
                                            color = timeColor
                                        )
                                    }
                                } else {
                                    when (message.messageType) {
                                        MessageType.TEXT -> {
                                            MarkdownMessageContent(
                                                text = message.text,
                                                isOwnMessage = isOwnMessage,
                                                textColor = textColor,
                                                onCopyCode = onCopyCode
                                            )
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

                                Spacer(modifier = Modifier.height(2.dp))

                                MessageMetaStamp(
                                    message = message,
                                    isOwnMessage = isOwnMessage,
                                    receiptStatus = receiptStatus,
                                    timeColor = timeColor,
                                    onRetryFailed = onRetryFailed,
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                    }
                }

                // Compact Reaction Chips tucked neatly under the bubble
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
                                    ObsidianIndigoEnd.copy(alpha = 0.22f)
                                } else {
                                    chatColors.datePillBg
                                },
                                border = if (reactedByMe) {
                                    BorderStroke(0.5.dp, ObsidianIndigoEnd.copy(alpha = 0.55f))
                                } else {
                                    null
                                },
                                shadowElevation = 0.dp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onReactionChipClick(emoji) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(text = emoji, fontSize = 11.5.sp)
                                    if (uids.size > 1) {
                                        Text(
                                            text = uids.size.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = if (reactedByMe) {
                                                chatColors.displayAccent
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
private fun MessageMetaStamp(
    message: ChatMessage,
    isOwnMessage: Boolean,
    receiptStatus: MessageDeliveryStatus,
    timeColor: Color,
    onRetryFailed: () -> Unit,
    isStandalone: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (message.edited && !message.deleted) {
            Text(
                text = stringResource(R.string.chats_edited_tag),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 0.sp
                ),
                color = timeColor.copy(alpha = 0.85f)
            )
        }
        Text(
            text = ChatSchemaConstants.formatMessageTime(message.createdAt),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.sp
            ),
            color = timeColor,
            maxLines = 1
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
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Retry sending",
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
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
                    modifier = Modifier.size(11.dp)
                )
            }
            isOwnMessage && !message.deleted -> {
                val mutedTickColor = if (isStandalone) {
                    ObsidianMutedTickTint
                } else {
                    Color(0xFFD2D3E0).copy(alpha = 0.88f)
                }
                val (tickIcon, tickTint, tickDesc) = when (receiptStatus) {
                    MessageDeliveryStatus.SEEN -> Triple(
                        Icons.Rounded.DoneAll,
                        ObsidianSeenTickTint,
                        "Seen"
                    )
                    MessageDeliveryStatus.DELIVERED -> Triple(
                        Icons.Rounded.DoneAll,
                        mutedTickColor,
                        "Delivered"
                    )
                    else -> Triple(
                        Icons.Rounded.Done,
                        mutedTickColor,
                        "Sent"
                    )
                }
                Icon(
                    imageVector = tickIcon,
                    contentDescription = tickDesc,
                    tint = tickTint,
                    modifier = Modifier.size(13.5.dp)
                )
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
private fun StandaloneLudoInviteCard(
    roomCode: String,
    onTapJoin: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val cardBg = if (chatColors.isNoirDark) ObsidianLudoCardBg else Color.White
    val iconTileBg = if (chatColors.isNoirDark) Color(0xFF212336) else Color(0xFFF3F2FA)
    val labelColor = if (chatColors.isNoirDark) Color(0xFF8C8D9E) else Color(0xFF6B6E7B)
    val codeColor = if (chatColors.isNoirDark) Color(0xFFF3F4F8) else Color(0xFF14151F)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, ObsidianIndigoEnd.copy(alpha = 0.25f)),
        shadowElevation = if (chatColors.isNoirDark) 0.dp else 2.dp,
        modifier = modifier
            .widthIn(min = 224.dp, max = 256.dp)
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(roomCode) {
                detectTapGestures(
                    onTap = { onTapJoin() },
                    onLongPress = { onLongPress() }
                )
            }
            .testTag("ludo_invite_bubble_$roomCode")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconTileBg),
                contentAlignment = Alignment.Center
            ) {
                // hasActiveRoom = false avoids drawing the misaligned black status dot
                LudoTopBarEmblem(hasActiveRoom = false, size = 24.dp)
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = "LUDO ROOM",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    ),
                    color = labelColor,
                    maxLines = 1
                )
                Text(
                    text = roomCode,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = codeColor,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(chatColors.outgoingBubbleBrush)
                    .clickable(onClick = onTapJoin)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Join",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PulsingOnlineDot(
    bgColor: Color = MaterialTheme.colorScheme.surface,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "online_pulse")
    val scale by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "online_scale"
    )
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(bgColor)
            .padding(1.5.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(OnlinePresenceGreen)
    )
}

private fun formatConversationTypingLabel(
    members: List<TypingMemberInfo>,
    chat: ChatRoom
): String? {
    if (members.isEmpty()) return null
    if (!chat.isGroup) return "typing..."
    if (members.size == 1) {
        val m = members.first()
        val resolvedName = m.name.ifBlank {
            chat.participantInfo[m.uid]?.displayName.orEmpty()
        }.substringBefore(" ").ifBlank { "Someone" }
        return "$resolvedName is typing..."
    }
    return "${members.size} people are typing..."
}

@Composable
private fun IncomingTypingBubble(
    groupTypingLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val transition = rememberInfiniteTransition(label = "typing_pill_dots")
    val d0 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, delayMillis = 0, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typing_dot_0"
    )
    val d1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, delayMillis = 160, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typing_dot_1"
    )
    val d2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, delayMillis = 320, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typing_dot_2"
    )
    val dotBaseColor = if (chatColors.isNoirDark) Color(0xFFD5D7E4) else Color(0xFF5D6070)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("typing_indicator_bubble"),
        horizontalAlignment = Alignment.Start
    ) {
        if (!groupTypingLabel.isNullOrBlank()) {
            Text(
                text = groupTypingLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = chatColors.displayAccent,
                modifier = Modifier.padding(start = 8.dp, bottom = 3.dp)
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(chatColors.incomingBubble)
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf(d0, d1, d2).forEach { progress ->
                    Box(
                        modifier = Modifier
                            .offset(y = (-4.5f * progress).dp)
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(dotBaseColor.copy(alpha = 0.42f + 0.58f * progress))
                    )
                }
            }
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

@Composable
private fun LiveVoiceJoinBanner(
    participants: List<VoiceParticipant>,
    onJoinClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val firstName = participants.firstOrNull()?.displayName?.ifBlank { "Someone" } ?: "Someone"
    val extraCount = (participants.size - 1).coerceAtLeast(0)
    val bannerLabel = if (extraCount > 0) {
        "🔊 $firstName +$extraCount in live voice • Tap to Join"
    } else {
        "🔊 $firstName is in live voice • Tap to Join"
    }
    val pulse = rememberInfiniteTransition(label = "chat_voice_join_banner_pulse")
    val borderAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "banner_border_alpha"
    )

    Surface(
        onClick = onJoinClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0E291F),
        border = BorderStroke(1.2.dp, OnlinePresenceGreen.copy(alpha = borderAlpha)),
        modifier = modifier.testTag("chat_voice_join_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(OnlinePresenceGreen.copy(alpha = borderAlpha))
            )
            Text(
                text = bannerLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp
                ),
                color = Color(0xFFD1FAE5),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = CircleShape,
                color = OnlinePresenceGreen
            ) {
                Text(
                    text = "Join",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color(0xFF062116),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveChatVoiceBar(
    voiceState: VoiceCallUiState,
    participants: List<VoiceParticipant>,
    chat: ChatRoom,
    currentUserId: String,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onLeaveVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayParticipants = remember(participants, currentUserId, voiceState.localAgoraUid) {
        if (participants.isNotEmpty()) {
            participants
        } else {
            val localName = chat.participantInfo[currentUserId]?.displayName?.ifBlank {
                chat.participantInfo[currentUserId]?.username
            } ?: "You"
            listOf(
                VoiceParticipant(
                    uid = currentUserId,
                    displayName = localName,
                    agoraUid = voiceState.localAgoraUid
                )
            )
        }
    }
    val statusText = when (voiceState.connectionState) {
        VoiceConnectionState.JOINING -> "Joining voice…"
        VoiceConnectionState.RECONNECTING -> "Reconnecting…"
        else -> {
            val count = displayParticipants.size
            if (count > 1) "Live Voice • $count" else "Live Voice"
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0E241C),
        border = BorderStroke(
            1.2.dp,
            if (voiceState.isMuted) Color(0xFFF59E0B).copy(alpha = 0.72f) else OnlinePresenceGreen.copy(alpha = 0.80f)
        ),
        shadowElevation = 4.dp,
        modifier = modifier.testTag("chat_active_voice_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Live speaker avatars with pulsing green rings
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                displayParticipants.take(4).forEach { p ->
                    val isSpeaking = p.agoraUid in voiceState.speakingAgoraUids
                    val photoUrl = chat.participantInfo[p.uid]?.photoURL
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (isSpeaking) 2.2.dp else 1.dp,
                                color = if (isSpeaking) OnlinePresenceGreen else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        UserAvatar(
                            name = p.displayName,
                            photoUrl = photoUrl.orEmpty(),
                            size = 24.dp
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFFD1FAE5),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (voiceState.isMuted) "Mic muted" else if (voiceState.isSpeakerOn) "Speaker on" else "Earpiece",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = if (voiceState.isMuted) Color(0xFFFBBF24) else Color(0xFFA7F3D0).copy(alpha = 0.85f),
                    maxLines = 1
                )
            }

            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (voiceState.isMuted) Color(0xFF3A280A) else Color(0xFF15382B))
                    .testTag("chat_voice_mute_button")
            ) {
                Icon(
                    imageVector = if (voiceState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = if (voiceState.isMuted) "Unmute mic" else "Mute mic",
                    tint = if (voiceState.isMuted) Color(0xFFFBBF24) else OnlinePresenceGreen,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onToggleSpeaker,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF15382B))
                    .testTag("chat_voice_speaker_button")
            ) {
                Icon(
                    imageVector = if (voiceState.isSpeakerOn) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.Rounded.Hearing
                    },
                    contentDescription = if (voiceState.isSpeakerOn) "Switch to earpiece" else "Switch to speaker",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onLeaveVoice,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4A1520))
                    .testTag("chat_voice_end_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = "End live voice",
                    tint = Color(0xFFFF4D6D),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}


