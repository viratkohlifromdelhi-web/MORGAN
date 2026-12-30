package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoNotDisturb
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stairs
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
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
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.AudioPlaybackUiState
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.MediaItem
import com.example.data.MessageDeliveryStatus
import com.example.data.MessageType
import com.example.data.MorganChatTheme
import com.example.data.ReplyPreview
import com.example.data.TypingMemberInfo
import com.example.data.UserPresenceInfo
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.SoloMusicPlayer
import com.example.data.VoiceCallManager
import com.example.data.VoiceCallUiState
import com.example.data.VoiceConnectionState
import com.example.data.VoiceNoteRecorder
import com.example.data.VoiceParticipant
import com.example.data.VoicePlaybackManager
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.tasks.await
import com.example.truthdare.TruthDareStatus
import com.example.ludo.LudoInviteCodec
import com.example.ludo.LudoTopBarEmblem
import com.example.ui.components.AudioMessageBlock
import com.example.ui.components.FileMessageBlock
import com.example.ui.components.FloatingPillComposer
import com.example.ui.components.FullScreenMediaViewer
import com.example.ui.components.GifMessageBlock
import com.example.ui.components.GlowingVoiceOrb
import com.example.ui.components.ImageMessageBlock
import com.example.ui.components.InlineChatTextWithMeta
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.components.MediaPreviewOverlay
import com.example.ui.components.MediaPreviewOverlayRequest
import com.example.ui.components.MessageContextOverlay
import com.example.ui.components.isSaveableMedia
import com.example.ui.components.saveChatMessageMediaToDevice
import com.example.ui.components.PhotoPreviewMode
import com.example.ui.components.DockedTypingIndicatorPill
import com.example.ui.components.DockedTypingMember
import com.example.ui.components.MessageFeedSkeleton
import com.example.ui.components.ScrollToBottomActionCluster
import com.example.ui.components.UnreadMessagePreview
import com.example.ui.components.distanceFromBottomPxReversed
import com.example.ui.components.isItemHalfVisible
import com.example.ui.components.scrollToTrueBottomReversed
import com.example.ui.components.MidnightCarnivalWallpaper
import com.example.ui.components.NowPlayingPill
import com.example.ui.components.PollMessageBlock
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.MorganSquircleShape
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.components.SoloMiniPlayerBar
import com.example.ui.components.UploadingMediaBubble
import com.example.ui.components.UserAvatar
import com.example.ui.components.VideoMessageBlock
import com.example.ui.components.WhatsAppMediaGrid
import com.example.ui.components.canRenderInlineTimestamp
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.FloatingHeartBurst
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.chatThemePreviewColors
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.safeCutoutTopPadding
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.text.BreakIterator
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ConversationPane(
    chat: ChatRoom,
    currentUserId: String,
    messagesState: ActiveMessagesState,
    uploadState: MediaUploadState,
    composerTextFlow: StateFlow<String>,
    replyTargetFlow: StateFlow<ChatMessage?>,
    editingTargetFlow: StateFlow<ChatMessage?>,
    showBackButton: Boolean,
    onBack: () -> Unit,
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
    onRetryUpload: () -> Unit = {},
    onSendVoiceNote: (File, Int) -> Unit,
    onOpenPollModal: () -> Unit,
    onOpenDoodleModal: () -> Unit,
    onOpenGifPicker: () -> Unit,
    onOpenPhotoLightbox: (String) -> Unit,
    onOpenVideoPlayer: (String) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onJoinLudoInvite: (String) -> Unit = {},
    onJoinGameInvite: (com.example.data.ResolvedGameInvite, onComplete: () -> Unit) -> Unit = { invite, done ->
        if (invite.normalizedType == com.example.data.GameInviteCodec.TYPE_LUDO) {
            onJoinLudoInvite(invite.roomId)
        }
        done()
    },
    dmPresence: UserPresenceInfo = UserPresenceInfo(),
    typingMembers: List<TypingMemberInfo> = emptyList(),
    inChatMembers: List<TypingMemberInfo> = emptyList(),
    onLifecycleResumedChanged: (Boolean) -> Unit = {},
    onVisibleLatest: (String, String?) -> Unit = { _, _ -> },
    onClearTypingOnLeave: () -> Unit = {},
    onRetryFailedMessage: (String) -> Unit = {},
    onInviteToLudo: () -> Unit = {},
    currentUserDisplayName: String = "",
    isAdminSpectating: Boolean = false,
    isSuperAdmin: Boolean = false,
    allChats: List<ChatRoom> = emptyList(),
    onOpenGroupInfo: () -> Unit = {},
    onDeleteMessageForMe: (ChatMessage) -> Unit = {},
    onForwardMessage: (ChatMessage, ChatRoom) -> Unit = { _, _ -> },
    onSendMediaBatch: (List<PendingMediaDraft>, String) -> Unit = { _, _ -> },
    onDeleteChat: () -> Unit = {},
    chatTheme: MorganChatTheme = MorganChatTheme.MIDNIGHT_CARNIVAL,
    onSelectChatTheme: (MorganChatTheme) -> Unit = {},
    openSearchTrigger: Int = 0,
    startVoiceTrigger: Int = 0,
    isOtherUserBlockedByMe: Boolean = false,
    isCurrentUserBlockedByOther: Boolean = false,
    onUnblockOtherUser: () -> Unit = {},
    onOpenContactProfile: () -> Unit = {},
    isChatMuted: Boolean = false,
    onToggleMuteChat: () -> Unit = {},
    connectionStatus: com.example.data.ConnectionStatus = com.example.data.ConnectionStatus.UNLOCKED,
    isConnectionActionBusy: Boolean = false,
    peerHandleLabel: String = "",
    onSendChatRequest: () -> Unit = {},
    onCancelChatRequest: () -> Unit = {},
    onAcceptChatRequest: () -> Unit = {},
    onDeclineChatRequest: () -> Unit = {},
    onSendTruthDareChallengeMessage: (String) -> Unit = {},
    onSendTruthDareLeaderboardMessage: (String) -> Unit = {},
    precomputedMessageList: UiMessageList? = null,
    precomputedMessageItems: List<UiMessageItem>? = null,
    onMediaPreviewStateChanged: ((MediaPreviewOverlayRequest?) -> Unit)? = null,
    onOpenChatLockFlow: (ChatRoom, com.example.data.PinFlowMode) -> Unit = { _, _ -> },
    onSendVideoNote: (com.example.video.VideoNoteCaptureResult) -> Unit = {},
    onRetryVideoNote: (String) -> Unit = {},
    pendingVideoNotes: List<ChatMessage> = emptyList(),
    videoNoteUploadProgress: Map<String, Float> = emptyMap(),
    videoNoteUploadFailed: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val chatColors = MorganThemeDefaults.chatColors
    val isOverlayActive = LocalWarmOverlayActive.current
    val scrollStatesByChatId = remember {
        object : LinkedHashMap<String, androidx.compose.foundation.lazy.LazyListState>(24, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, androidx.compose.foundation.lazy.LazyListState>?
            ): Boolean = size > 20
        }
    }
    val listState = remember(chat.id) {
        scrollStatesByChatId.getOrPut(chat.id) {
            androidx.compose.foundation.lazy.LazyListState(0, 0)
        }
    }
    val clipboardManager = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current

    DisposableEffect(lifecycleOwner, chat.id, isOverlayActive) {
        val isRealChat = chat.id.isNotBlank() && !chat.id.startsWith("__warm_")
        if (!isOverlayActive || !isRealChat) {
            onLifecycleResumedChanged(false)
            FeedbackManager.setForegroundConversation(null)
            FeedbackManager.setTypingDraftNonEmpty(false)
            if (isRealChat) {
                com.example.data.ActiveChatTracker.clearActiveChatIfMatches(chat.id)
                onClearTypingOnLeave()
            }
            onDispose { }
        } else {
            val initiallyResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            onLifecycleResumedChanged(initiallyResumed)
            FeedbackManager.setForegroundConversation(if (initiallyResumed) chat.id else null)
            if (initiallyResumed) {
                com.example.data.ActiveChatTracker.setActiveChat(context, chat.id)
            }
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        onLifecycleResumedChanged(true)
                        FeedbackManager.setForegroundConversation(chat.id)
                        com.example.data.ActiveChatTracker.setActiveChat(context, chat.id)
                    }
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                        onLifecycleResumedChanged(false)
                        FeedbackManager.setForegroundConversation(null)
                        FeedbackManager.setTypingDraftNonEmpty(false)
                        com.example.data.ActiveChatTracker.clearActiveChatIfMatches(chat.id)
                        onClearTypingOnLeave()
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                onLifecycleResumedChanged(false)
                FeedbackManager.setForegroundConversation(null)
                FeedbackManager.setTypingDraftNonEmpty(false)
                com.example.data.ActiveChatTracker.clearActiveChatIfMatches(chat.id)
                onClearTypingOnLeave()
            }
        }
    }

    val typingLabel = remember(typingMembers, chat.isGroup, chat.participantInfo) {
        formatConversationTypingLabel(typingMembers, chat)
    }
    val inChatLabel = remember(inChatMembers, chat.isGroup, chat.participantInfo) {
        when {
            inChatMembers.isEmpty() -> null
            !chat.isGroup -> "In chat"
            inChatMembers.size == 1 -> {
                val m = inChatMembers.first()
                val raw = m.name.ifBlank {
                    chat.participantInfo[m.uid]?.displayName
                        ?.ifBlank { chat.participantInfo[m.uid]?.username.orEmpty() }
                        .orEmpty()
                }.substringBefore(" ").trim()
                if (raw.isNotBlank()) "$raw in chat" else "1 in chat"
            }
            else -> "${inChatMembers.size} in chat"
        }
    }

    var actionTarget by remember(chat.id) { mutableStateOf<Pair<ChatMessage, Rect?>?>(null) }
    var deleteDialogTarget by remember(chat.id) { mutableStateOf<ChatMessage?>(null) }
    var isCustomEmojiInputActive by remember(chat.id) { mutableStateOf(false) }
    var isMultiSelectMode by remember(chat.id) { mutableStateOf(false) }
    var selectedMessageIds by remember(chat.id) { mutableStateOf<Set<String>>(emptySet()) }
    var multiDeleteDialogOpen by remember(chat.id) { mutableStateOf(false) }
    val exitMultiSelect: () -> Unit = {
        isMultiSelectMode = false
        selectedMessageIds = emptySet()
        multiDeleteDialogOpen = false
    }
    val toggleMultiSelectId: (String) -> Unit = { msgId ->
        val next = com.example.data.MessageMultiSelectHelper.toggleId(selectedMessageIds, msgId)
        selectedMessageIds = next
        if (next.isEmpty()) {
            isMultiSelectMode = false
        }
    }
    LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling && actionTarget != null && !isCustomEmojiInputActive) {
                    actionTarget = null
                }
            }
    }
    BackHandler(enabled = actionTarget != null && deleteDialogTarget == null) {
        actionTarget = null
    }
    BackHandler(enabled = isMultiSelectMode && !multiDeleteDialogOpen) {
        exitMultiSelect()
    }
    var infoTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var pollVotesTarget by remember { mutableStateOf<com.example.data.PollData?>(null) }
    var isAttachSheetOpen by remember { mutableStateOf(false) }
    var showQuickMediaStrip by remember(chat.id) { mutableStateOf(false) }
    var isSearchOpen by remember(chat.id) { mutableStateOf(false) }
    var searchQuery by remember(chat.id) { mutableStateOf("") }
    val lockedChatIds by com.example.data.ChatLockManager.lockedChatIds.collectAsStateWithLifecycle()
    val isChatLocked = chat.id in lockedChatIds
    var showChatLockSettingsSheet by remember(chat.id) { mutableStateOf(false) }
    var isLockedByUserForAdmin by remember(chat.id, isSuperAdmin) { mutableStateOf(false) }
    LaunchedEffect(chat.id, isSuperAdmin, chat.participantIds) {
        if (isSuperAdmin && !chat.isDemoChat) {
            isLockedByUserForAdmin = com.example.data.ChatLockManager
                .adminFindLockingUsers(context, chat.id, chat.participantIds)
                .any { it != currentUserId }
        } else {
            isLockedByUserForAdmin = false
        }
    }
    var isOverflowMenuOpen by remember(chat.id) { mutableStateOf(false) }
    var paneTopInWindowPx by remember { mutableFloatStateOf(0f) }
    var overflowAnchorBottomInWindowPx by remember { mutableFloatStateOf(0f) }
    var isChatThemeDialogOpen by remember(chat.id) { mutableStateOf(false) }
    var highlightedMessageId by remember(chat.id) { mutableStateOf<String?>(null) }

    // --- Live Group Chat–Only Truth & Dare Mode (1-icon docked stage right inside ConversationPane) ---
    val truthDareRepo = remember { com.example.truthdare.TruthDareRepository() }
    val canRunTruthDare = chat.isGroup && !chat.isDemoChat && chat.id.isNotBlank() && !chat.id.startsWith("__warm_")
    val truthDareFlow = remember(chat.id, isOverlayActive, canRunTruthDare) {
        if (isOverlayActive && canRunTruthDare) {
            truthDareRepo.observeSession(chat.id)
        } else {
            flowOf(null)
        }
    }
    val truthDareSession by truthDareFlow.collectAsStateWithLifecycle(initialValue = null)
    val isTruthDareActive = canRunTruthDare && truthDareSession?.chatId == chat.id &&
        truthDareSession?.status != TruthDareStatus.IDLE
    var isTruthDareCollapsed by remember(chat.id) { mutableStateOf(false) }
    var lastExpandedLeaderboardTs by remember(chat.id) { mutableStateOf(0L) }
    var lastPostedResultKey by remember(chat.id) { mutableStateOf("") }
    var truthDareFlexData by remember(chat.id) { mutableStateOf<com.example.ui.flex.FlexCardData?>(null) }

    val truthDarePlayers = remember(chat.participantIds, chat.participantInfo, currentUserId, currentUserDisplayName) {
        chat.participantIds
            .filter { it.isNotBlank() }
            .distinct()
            .map { uid ->
                val info = chat.participantInfo[uid]
                com.example.truthdare.TruthDarePlayer(
                    uid = uid,
                    displayName = info?.displayName?.ifBlank {
                        if (uid == currentUserId) currentUserDisplayName else info.username
                    } ?: if (uid == currentUserId) currentUserDisplayName.ifBlank { "You" } else "Player",
                    username = info?.username.orEmpty(),
                    photoUrl = info?.photoURL.orEmpty()
                )
            }
    }

    // Settlement lives above the collapsible stage so keyboard and collapse transitions cannot cancel it.
    LaunchedEffect(chat.id, truthDareSession?.status, truthDareSession?.currentRound?.spinStartAtMs, currentUserId) {
        val active = truthDareSession ?: return@LaunchedEffect
        val round = active.currentRound
        if (currentUserId != active.hostUid && currentUserId != round.performerUid) return@LaunchedEffect
        when (active.status) {
            com.example.truthdare.TruthDareStatus.SPINNING_PLAYER -> {
                delay((round.spinStartAtMs + round.spinDurationMs + 900L - System.currentTimeMillis())
                    .coerceIn(0L, round.spinDurationMs + 900L))
                truthDareRepo.finishSpin(active)
            }
            com.example.truthdare.TruthDareStatus.ROUND_RESULT -> if (active.allPlayersCompleted()) {
                delay(2200L)
                truthDareRepo.finishLeaderboard(active)
            }
            else -> Unit
        }
    }

    LaunchedEffect(truthDareSession?.status, truthDareSession?.updatedAtMs) {
        val active = truthDareSession ?: return@LaunchedEffect
        if (active.status == com.example.truthdare.TruthDareStatus.LEADERBOARD &&
            active.updatedAtMs != lastExpandedLeaderboardTs
        ) {
            lastExpandedLeaderboardTs = active.updatedAtMs
            // Stay 100% non-blocking: expand the Docked Stage inline leaderboard instead of covering chat
            isTruthDareCollapsed = false
        }
        if (active.status == com.example.truthdare.TruthDareStatus.ROUND_RESULT &&
            active.hostUid == currentUserId
        ) {
            val round = active.currentRound
            val key = "${round.roundNumber}_${round.performerUid}_${round.spinStartAtMs}"
            if (key != lastPostedResultKey) {
                lastPostedResultKey = key
                val performerName = active.playerByUid(round.performerUid)?.shortFirstName ?: "Player"
                val encodedResult = com.example.truthdare.TruthDareChallengeCodec.encodeResultMessage(
                    roundNumber = round.roundNumber,
                    choice = round.choice,
                    performerName = performerName,
                    scoreLabel = round.formattedAvgRating(),
                    passed = true,
                    skipped = false,
                    pointsAwarded = (round.avgRating * 10.0).toInt()
                )
                onSendTruthDareChallengeMessage(encodedResult)
            }
        }
    }

    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(950L)
            highlightedMessageId = null
        }
    }

    LaunchedEffect(openSearchTrigger) {
        if (openSearchTrigger > 0) {
            isSearchOpen = true
        }
    }

    // Voice recording & playback + live amplitude for GlowingVoiceOrb
    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }
    val playbackManager = remember(scope, context) { VoicePlaybackManager(scope, context.applicationContext) }
    val audioState by playbackManager.state.collectAsStateWithLifecycle()
    var isRecordingVoice by remember { mutableStateOf(false) }
    var isVoiceLocked by remember { mutableStateOf(false) }
    var recordingElapsedSec by remember { mutableIntStateOf(0) }
    var voiceAmplitude by remember { mutableFloatStateOf(0f) }
    val micDeniedMsg = stringResource(R.string.chats_voice_permission_denied)

    DisposableEffect(chat.id, isOverlayActive) {
        onDispose {
            isRecordingVoice = false
            isVoiceLocked = false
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

    // Direct Camera capture + Multi-select Gallery review overlay + Full-screen viewer state
    var pendingMediaDrafts by remember(chat.id) { mutableStateOf<List<PendingMediaDraft>>(emptyList()) }
    var previewSessionNonce by remember(chat.id) { mutableIntStateOf(0) }
    val applyPendingDrafts: (List<PendingMediaDraft>) -> Unit = { next ->
        val wasEmpty = pendingMediaDrafts.isEmpty()
        pendingMediaDrafts = next
        if (wasEmpty && next.isNotEmpty()) {
            previewSessionNonce++
        }
    }
    var mediaViewerPayload by remember(chat.id) { mutableStateOf<MediaViewerPayload?>(null) }
    var activeCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraAction by remember { mutableStateOf<String?>(null) }

    // Zero-permission PickMultipleVisualMedia (up to 10 photos/videos), plus dedicated 5-item '+' add-more picker
    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val picked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    uris.distinct().take(10).map { uri ->
                        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                        PendingMediaDraft(uri = uri, isVideo = mime.startsWith("video/", ignoreCase = true))
                    }
                }
                val combined = (pendingMediaDrafts + picked).distinctBy { it.uri }
                applyPendingDrafts(combined.take(10))
                if (combined.size > 10 || uris.size > 10) onShowSnackbar("You can send up to 10 items at once.")
            }
        }
    }

    val addMorePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val picked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    uris.distinct().take(5).map { uri ->
                        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                        PendingMediaDraft(uri = uri, isVideo = mime.startsWith("video/", ignoreCase = true))
                    }
                }
                val combined = (pendingMediaDrafts + picked).distinctBy { it.uri }
                applyPendingDrafts(combined.take(10))
                if (combined.size > 10) onShowSnackbar("You can send up to 10 items at once.")
            }
        }
    }

    val launchGalleryPicker: () -> Unit = {
        showQuickMediaStrip = false
        if (pendingMediaDrafts.size >= 10) {
            onShowSnackbar("Remove an item before adding more. The limit is 10.")
        } else runCatching {
            multiPhotoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        }.onFailure { err ->
            onShowSnackbar("Gallery unavailable: ${err.localizedMessage ?: "Unable to open picker"}")
        }
    }

    val launchAddMoreGalleryPicker: () -> Unit = {
        if (pendingMediaDrafts.size >= 10) {
            onShowSnackbar("Remove an item before adding more. The limit is 10.")
        } else runCatching {
            addMorePhotoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        }.onFailure { err ->
            onShowSnackbar("Gallery unavailable: ${err.localizedMessage ?: "Unable to open picker"}")
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            applyPendingDrafts(
                (pendingMediaDrafts + PendingMediaDraft(uri = uri, isVideo = true))
                    .distinctBy { it.uri.toString() }
                    .take(10)
            )
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        val captured = activeCaptureUri
        activeCaptureUri = null
        if (saved && captured != null) {
            applyPendingDrafts(
                (pendingMediaDrafts + PendingMediaDraft(uri = captured, isVideo = false))
                    .distinctBy { it.uri.toString() }
                    .take(10)
            )
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = CaptureVideoWithLimits()
    ) { saved ->
        val captured = activeCaptureUri
        activeCaptureUri = null
        if (saved && captured != null) {
            applyPendingDrafts(
                (pendingMediaDrafts + PendingMediaDraft(uri = captured, isVideo = true))
                    .distinctBy { it.uri.toString() }
                    .take(10)
            )
        }
    }

    val launchCameraPhotoNow: () -> Unit = {
        runCatching {
            val uri = createCameraTempUri(context, isVideo = false)
            activeCaptureUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            onShowSnackbar("Camera unavailable: ${err.localizedMessage ?: "error"}")
        }
    }

    val launchCameraVideoNow: () -> Unit = {
        runCatching {
            val uri = createCameraTempUri(context, isVideo = true)
            activeCaptureUri = uri
            captureVideoLauncher.launch(uri)
        }.onFailure { err ->
            onShowSnackbar("Video camera unavailable: ${err.localizedMessage ?: "error"}")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (granted) {
            if (action == "video") launchCameraVideoNow() else launchCameraPhotoNow()
        } else {
            onShowSnackbar("Camera permission is needed to capture photos and videos.")
        }
    }

    val ensureCameraAndLaunch: (Boolean) -> Unit = { isVideo ->
        val hasCam = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCam) {
            if (isVideo) launchCameraVideoNow() else launchCameraPhotoNow()
        } else {
            pendingCameraAction = if (isVideo) "video" else "photo"
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickDocumentUri(uri)
    }

    val startVoiceRecording: (Boolean) -> Unit = { lockedImmediately ->
        playbackManager.release()
        FeedbackManager.dispatchUi(
            com.example.data.feedback.FeedbackEventKind.VOICE_RECORD_START,
            id = "vn_rec_start"
        )
        voiceRecorder.startRecording()
            .onSuccess {
                FeedbackManager.setMicRecordingActive(true)
                isRecordingVoice = true
                isVoiceLocked = lockedImmediately
            }
            .onFailure { err ->
                FeedbackManager.setMicRecordingActive(false)
                onShowSnackbar(err.localizedMessage ?: "Unable to start microphone recording")
            }
    }

    LaunchedEffect(isRecordingVoice) {
        FeedbackManager.setMicRecordingActive(isRecordingVoice)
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

    var isVideoNoteMode by remember { mutableStateOf(false) }
    val videoNoteRecorder = remember(context) { com.example.video.VideoNoteRecorderController(context) }
    val videoNoteState by videoNoteRecorder.state.collectAsStateWithLifecycle()
    val videoNoteError by videoNoteRecorder.errorMessage.collectAsStateWithLifecycle()
    val vnLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var vnPreviewViewRef by remember { mutableStateOf<androidx.camera.view.PreviewView?>(null) }

    LaunchedEffect(videoNoteError) {
        videoNoteError?.let {
            onShowSnackbar(it)
            videoNoteRecorder.clearError()
        }
    }

    LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow {
            if (!com.example.video.VideoNotePlayerPool.hasActiveSlots()) 0L
            else if (listState.isScrollInProgress) -1L
            else {
                val info = listState.layoutInfo
                (info.visibleItemsInfo.size.toLong() shl 32) xor
                    (listState.firstVisibleItemIndex.toLong() shl 16) xor
                    (info.visibleItemsInfo.lastOrNull()?.index ?: 0).toLong()
            }
        }.distinctUntilChanged().collectLatest { signature ->
            if (signature == -1L) return@collectLatest
            if (signature != 0L) {
                kotlinx.coroutines.delay(140L)
            }
            if (!com.example.video.VideoNotePlayerPool.hasActiveSlots()) return@collectLatest
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            val visibleKeys = HashSet<String>(visibleItems.size)
            for (i in visibleItems.indices) {
                visibleKeys.add(visibleItems[i].key.toString())
            }
            com.example.video.VideoNotePlayerPool.trimOutside(visibleKeys)
        }
    }

    DisposableEffect(chat.id) {
        onDispose {
            videoNoteRecorder.forceStopOnLifecycleExit()
            com.example.video.VideoNotePlayerPool.releaseAll()
        }
    }

    var pendingVideoNoteScrollTick by remember(chat.id) { mutableIntStateOf(0) }

    val startVideoNoteCapture: () -> Unit = {
        playbackManager.release()
        scope.launch {
            videoNoteRecorder.startSession(
                lifecycleOwner = vnLifecycleOwner,
                previewView = vnPreviewViewRef,
                initialFacing = com.example.video.VideoNoteFacing.FRONT,
                onAutoSent = { result ->
                    onSendVideoNote(result)
                    pendingVideoNoteScrollTick += 1
                }
            )
        }
    }

    val videoNotePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val camOk = results[Manifest.permission.CAMERA] == true
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true
        if (camOk && micOk) {
            startVideoNoteCapture()
        } else {
            onShowSnackbar("Camera & microphone permissions are required for video notes.")
        }
    }

    val ensureCamMicAndStartVideoNote: () -> Unit = {
        val camOk = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (camOk && micOk) startVideoNoteCapture()
        else videoNotePermLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    }

    val messages = remember(messagesState.messages, pendingVideoNotes, currentUserId) {
        val base = messagesState.messages.filter { currentUserId !in it.deletedForUids }
        if (pendingVideoNotes.isEmpty()) base
        else {
            val serverTempIds = base.mapNotNull { it.clientTempId }.toSet()
            base + pendingVideoNotes.filter { it.id !in serverTempIds }
        }
    }
    val filteredMessages = remember(messages, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) messages
        else messages.filter { msg ->
            !msg.isDeletedEffective && !msg.isSystemMessage && (
                msg.text.contains(q, ignoreCase = true) ||
                    msg.senderName.contains(q, ignoreCase = true) ||
                    (msg.fileName?.contains(q, ignoreCase = true) == true)
                )
        }
    }
    val reversedMessages = remember(filteredMessages) { filteredMessages.asReversed() }
    val latestMessageStableId = messages.lastOrNull()?.id

    val density = LocalDensity.current
    val strictBottomThresholdPx = remember(density) { with(density) { 24.dp.roundToPx() } }
    val showFabThresholdPx = remember(density) { with(density) { 100.dp.roundToPx() } }
    val nearBottomThresholdPx = remember(density) { with(density) { 140.dp.roundToPx() } }
    val showTypingBubble = typingMembers.isNotEmpty() && searchQuery.isBlank()
    val showUploadBubble = uploadState.isUploading || !uploadState.failedError.isNullOrBlank()
    val feedHeaderItemCount = if (showUploadBubble) 1 else 0

    // ReverseLayout = true: index 0 is the bottom-most (newest) item.
    val distanceFromBottomPx by remember(listState) {
        derivedStateOf { listState.distanceFromBottomPxReversed() }
    }
    val isStrictlyAtBottom by remember(listState, strictBottomThresholdPx) {
        derivedStateOf { distanceFromBottomPx <= strictBottomThresholdPx }
    }
    val isNearBottom by remember(listState, nearBottomThresholdPx, feedHeaderItemCount) {
        derivedStateOf {
            val info = listState.layoutInfo
            if (info.totalItemsCount == 0) {
                true
            } else if (distanceFromBottomPx <= nearBottomThresholdPx) {
                true
            } else {
                feedHeaderItemCount > 0 &&
                    listState.firstVisibleItemIndex <= feedHeaderItemCount &&
                    listState.firstVisibleItemScrollOffset <= nearBottomThresholdPx
            }
        }
    }
    val dockedTypingMembers = remember(typingMembers, chat.participantInfo) {
        typingMembers.map { m ->
            val info = chat.participantInfo[m.uid]
            DockedTypingMember(
                id = m.uid,
                name = info?.username?.takeIf { it.isNotBlank() }
                    ?: info?.displayName?.takeIf { it.isNotBlank() }
                    ?: m.name,
                photoUrl = info?.photoURL.orEmpty()
            )
        }
    }

    val quietMotion = com.example.ui.theme.LocalReducedMotion.current
    var unseenWhileScrolledUpCount by remember(chat.id) { mutableIntStateOf(0) }
    var latestUnreadPreview by remember(chat.id) { mutableStateOf<UnreadMessagePreview?>(null) }
    var wasNearBottom by remember(chat.id, isOverlayActive) { mutableStateOf(true) }
    var hasPerformedInitialScroll by remember(chat.id, isOverlayActive) { mutableStateOf(false) }
    var previousLatestMessageId by remember(chat.id, isOverlayActive) { mutableStateOf<String?>(null) }
    var freshlySentAnimIds by remember(chat.id) { mutableStateOf<Set<String>>(emptySet()) }
    val completedSendAnimIds = remember(chat.id) { HashSet<String>() }
    val isFeedFingerDownRef = remember(chat.id) { booleanArrayOf(false) }
    val lastFeedTouchMsRef = remember(chat.id) { longArrayOf(0L) }
    val isUserInteractingWithFeed: () -> Boolean = remember(chat.id, listState) {
        {
            isFeedFingerDownRef[0] ||
                listState.isScrollInProgress ||
                (android.os.SystemClock.elapsedRealtime() - lastFeedTouchMsRef[0]) < 900L
        }
    }
    val showScrollToBottomButton by remember(listState, showFabThresholdPx) {
        derivedStateOf {
            listState.layoutInfo.totalItemsCount > 0 &&
                (distanceFromBottomPx > showFabThresholdPx || unseenWhileScrolledUpCount > 0)
        }
    }

    // Keep wasNearBottom updated strictly when user scrolling settles so dynamic layout
    // resizes (tall messages, image decode, IME opening) never falsely clear it.
    LaunchedEffect(listState, chat.id, isOverlayActive) {
        androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress to isNearBottom }
            .collect { (scrolling, nearBottomNow) ->
                if (!scrolling && hasPerformedInitialScroll) {
                    wasNearBottom = nearBottomNow
                }
            }
    }

    suspend fun scrollToTrueBottom(
        animated: Boolean,
        respectUserTouch: Boolean = true,
        cancelOngoing: Boolean = false
    ) {
        listState.scrollToTrueBottomReversed(
            animated = animated,
            quietMotion = quietMotion,
            cancelOngoing = cancelOngoing,
            shouldAbort = if (respectUserTouch) isUserInteractingWithFeed else ({ false })
        )
    }

    // Clear unread badge & preview strictly when reaching true bottom (<= 24.dp)
    LaunchedEffect(isStrictlyAtBottom) {
        if (isStrictlyAtBottom) {
            unseenWhileScrolledUpCount = 0
            latestUnreadPreview = null
        }
    }

    LaunchedEffect(pendingVideoNoteScrollTick) {
        if (pendingVideoNoteScrollTick > 0) {
            unseenWhileScrolledUpCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            scrollToTrueBottom(animated = true, respectUserTouch = false, cancelOngoing = true)
        }
    }

    val ime = WindowInsets.ime
    val hasDraft by remember(composerTextFlow) {
        composerTextFlow.map { it.isNotEmpty() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = composerTextFlow.value.isNotEmpty())

    LaunchedEffect(isOverlayActive, hasDraft) {
        FeedbackManager.setTypingDraftNonEmpty(isOverlayActive && hasDraft)
    }
    var peekDraft by remember(chat.id, isTruthDareActive) { mutableStateOf<String?>(null) }
    LaunchedEffect(peekDraft, composerTextFlow) {
        val original = peekDraft ?: return@LaunchedEffect
        composerTextFlow.first { it != original }
        peekDraft = null
    }
    val showTypingPill = hasDraft && peekDraft == null
    val toggleStage: () -> Unit = {
        if (hasDraft) peekDraft = if (peekDraft == null) composerTextFlow.value else null
        else isTruthDareCollapsed = !isTruthDareCollapsed
    }

    // Guaranteed open-to-latest anchoring without hijacking early vertical scrolls
    LaunchedEffect(chat.id, isOverlayActive, isSearchOpen, messages.isNotEmpty()) {
        if (!isOverlayActive || isSearchOpen) return@LaunchedEffect
        if (messages.isEmpty()) {
            previousLatestMessageId = null
            return@LaunchedEffect
        }
        if (hasPerformedInitialScroll) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { listState.layoutInfo.totalItemsCount }
            .first { it > 0 }
        val alreadyAtBottom = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        if (!alreadyAtBottom && !isUserInteractingWithFeed()) {
            listState.scrollToItem(index = 0, scrollOffset = 0)
        }
        unseenWhileScrolledUpCount = 0
        latestUnreadPreview = null
        wasNearBottom = !isUserInteractingWithFeed() || isNearBottom
        previousLatestMessageId = messages.lastOrNull()?.id
        hasPerformedInitialScroll = true
    }

    // Keep pinned to latest message strictly on real IME changes or meaningful viewport resizes
    LaunchedEffect(chat.id, isOverlayActive, isSearchOpen) {
        if (!isOverlayActive || isSearchOpen) return@LaunchedEffect
        val minViewportDeltaPx = with(density) { 28.dp.roundToPx() }
        var previousViewportEnd: Int? = null
        var previousImeBottom: Int? = null
        androidx.compose.runtime.snapshotFlow {
            listState.layoutInfo.viewportEndOffset to ime.getBottom(density)
        }.distinctUntilChanged().collect { (viewportEnd, imeBottom) ->
            val prevViewport = previousViewportEnd
            val prevIme = previousImeBottom
            previousViewportEnd = viewportEnd
            previousImeBottom = imeBottom
            if (prevViewport == null || prevIme == null) return@collect
            val imeChanged = imeBottom != prevIme
            val viewportResizedMeaningfully = kotlin.math.abs(viewportEnd - prevViewport) >= minViewportDeltaPx
            if (!imeChanged && !viewportResizedMeaningfully) return@collect
            if (hasPerformedInitialScroll && isStrictlyAtBottom && !isUserInteractingWithFeed() && messages.isNotEmpty()) {
                unseenWhileScrolledUpCount = 0
                latestUnreadPreview = null
                scrollToTrueBottom(animated = false)
            }
        }
    }

    LaunchedEffect(chat.id, uploadState.isUploading) {
        if (uploadState.isUploading && isOverlayActive && !isSearchOpen && !isUserInteractingWithFeed()) {
            unseenWhileScrolledUpCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            scrollToTrueBottom(animated = true)
        }
    }

    // Strict Smart Auto-Scroll Policy keyed strictly on (chat.id, latestMessageStableId).
    // Never scrolls on read receipts, reactions, delta-sync re-emissions, or while user is touching/scrolling.
    LaunchedEffect(chat.id, latestMessageStableId, isOverlayActive, hasPerformedInitialScroll) {
        if (!isOverlayActive || isSearchOpen || !hasPerformedInitialScroll || messages.isEmpty()) return@LaunchedEffect
        val latest = messages.lastOrNull() ?: return@LaunchedEffect
        val previousId = previousLatestMessageId
        val isGenuineNewMessage = previousId != null && latest.id != previousId
        previousLatestMessageId = latest.id

        if (!isGenuineNewMessage) return@LaunchedEffect

        if (latest.senderId == currentUserId) {
            val freshKey = latest.clientTempId?.takeIf { it.isNotBlank() } ?: latest.id
            if (freshKey.isNotBlank() && freshKey !in completedSendAnimIds) {
                val updated = LinkedHashSet<String>(freshlySentAnimIds.size + 2)
                updated.addAll(freshlySentAnimIds)
                updated.add(freshKey)
                updated.add(latest.id)
                while (updated.size > 8) {
                    val iter = updated.iterator()
                    if (iter.hasNext()) { iter.next(); iter.remove() }
                }
                freshlySentAnimIds = updated
            }
            if (!isFeedFingerDownRef[0]) {
                unseenWhileScrolledUpCount = 0
                latestUnreadPreview = null
                wasNearBottom = true
                scrollToTrueBottom(animated = true, respectUserTouch = false, cancelOngoing = true)
            }
        } else if (!isUserInteractingWithFeed() && (isNearBottom || wasNearBottom)) {
            unseenWhileScrolledUpCount = 0
            latestUnreadPreview = null
            wasNearBottom = true
            scrollToTrueBottom(animated = true)
        } else {
            val previousIndex = messages.indexOfLast { it.id == previousId }
            unseenWhileScrolledUpCount += if (previousIndex < 0) 1 else (messages.size - previousIndex - 1).coerceAtLeast(1)
            val senderInfo = chat.participantInfo[latest.senderId]
            val senderLabel = senderInfo?.username?.takeIf { it.isNotBlank() }
                ?: senderInfo?.displayName?.takeIf { it.isNotBlank() }
                ?: latest.senderName
            val snippet = when {
                latest.isDeletedEffective -> ""
                latest.text.isNotBlank() -> latest.text
                latest.messageType == MessageType.IMAGE -> "Photo"
                latest.messageType == MessageType.VIDEO -> "Video"
                latest.messageType == MessageType.AUDIO -> "Voice message"
                latest.messageType == MessageType.FILE -> latest.fileName?.ifBlank { "Document" } ?: "Document"
                latest.messageType == MessageType.GIF -> "GIF"
                else -> "New message"
            }
            latestUnreadPreview = UnreadMessagePreview(senderName = senderLabel, snippet = snippet)
        }
    }

    val uiMessageList = remember(
        precomputedMessageList,
        precomputedMessageItems,
        searchQuery,
        filteredMessages,
        chat.id,
        chat.isGroup,
        chat.participantInfo,
        chat.readCursors,
        chat.deliveryCursors,
        currentUserId
    ) {
        when {
            searchQuery.isBlank() && precomputedMessageList != null -> precomputedMessageList
            searchQuery.isBlank() && precomputedMessageItems != null -> UiMessageList(precomputedMessageItems)
            else -> UiMessageList(
                UiDisplayModelMapper.buildReversedUiMessageItems(
                    messages = filteredMessages,
                    chat = chat,
                    currentUserId = currentUserId
                )
            )
        }
    }
    val uiItems = uiMessageList.items
    val latestRow = uiItems.firstOrNull()?.takeIf { row ->
        latestMessageStableId != null && row.containsMessageId(latestMessageStableId)
    }
    val canSeeFeed = isOverlayActive && !isSearchOpen &&
        pendingMediaDrafts.isEmpty() && mediaViewerPayload == null && !isAttachSheetOpen
    LaunchedEffect(listState, canSeeFeed, latestRow?.stableId, latestMessageStableId) {
        if (!canSeeFeed || latestRow == null) {
            onVisibleLatest(chat.id, null)
        } else {
            androidx.compose.runtime.snapshotFlow {
                listState.layoutInfo.visibleItemsInfo.any { it.key == latestRow.stableId }
            }.distinctUntilChanged().collect { visible ->
                onVisibleLatest(chat.id, latestMessageStableId.takeIf { visible })
            }
        }
    }

    val title = chat.displayTitle(currentUserId)
    val photoUrl = chat.displayPhotoUrl(currentUserId)
    val dmHandle = chat.displayHandle(currentUserId)
    val subtitle = when {
        chat.isDemoChat -> stringResource(R.string.chats_demo_subtitle)
        chat.isGroup -> chat.memberNamesPreview(currentUserId)
        dmHandle.isNotBlank() -> dmHandle
        else -> stringResource(R.string.chats_direct_message_label)
    }

    val peerLatestMessageMs = remember(messages, currentUserId, chat.isGroup) {
        if (chat.isGroup) {
            0L
        } else {
            messages.asReversed()
                .firstOrNull { !it.isSystemMessage && it.senderId.isNotBlank() && it.senderId != currentUserId }
                ?.let { it.serverTimestampMs.takeIf { ts -> ts > 0L } ?: it.createdAt?.toDate()?.time ?: 0L }
                ?: 0L
        }
    }
    val effectiveDmLastSeenMs = maxOf(dmPresence.lastChangedMs, peerLatestMessageMs)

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

    val voiceBundle = rememberChatVoiceUiBundle(
        chat = chat,
        title = title,
        currentUserId = currentUserId,
        currentUserDisplayName = currentUserDisplayName,
        isAdminSpectating = isAdminSpectating,
        chatColors = chatColors,
        context = context,
        startVoiceTrigger = startVoiceTrigger,
        onShowSnackbar = onShowSnackbar
    )
    val voiceState = voiceBundle.voiceState
    val soloMusicState = voiceBundle.soloMusicState
    val canUseLiveVoice = voiceBundle.canUseLiveVoice
    val channelVoiceParticipants = voiceBundle.channelVoiceParticipants
    val roomDjState = voiceBundle.roomDjState
    var showRoomDjSheet by voiceBundle.showRoomDjSheetState
    var showGamesAndPartySheet by remember(chat.id) { mutableStateOf(false) }
    val isInThisChatVoice = voiceBundle.isInThisChatVoice
    val isChatDjPlaying = voiceBundle.isChatDjPlaying
    val isChatDjActive = voiceBundle.isChatDjActive
    val activeDjTrackTitle = voiceBundle.activeDjTrackTitle
    val djPalette = voiceBundle.djPalette
    val resolvedDjUsername = voiceBundle.resolvedDjUsername
    val otherVoiceParticipants = voiceBundle.otherVoiceParticipants
    val requestJoinChatVoice = voiceBundle.requestJoinChatVoice

    val contextTarget = remember(actionTarget, messages) {
        actionTarget?.let { (target, _) ->
            messages.firstOrNull { it.id == target.id } ?: target
        }
    }
    val contextTargetBounds = actionTarget?.second
    val contextReceiptStatus = remember(contextTarget, chat.readCursors, chat.deliveryCursors, chat.participantIds, currentUserId) {
        if (contextTarget != null && contextTarget.senderId == currentUserId && !contextTarget.isSystemMessage) {
            chat.resolveOutgoingTickState(msg = contextTarget, myUid = currentUserId)
        } else {
            MessageDeliveryStatus.SENT
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { paneTopInWindowPx = it.positionInWindow().y }
            .background(chatColors.chatFeedCanvas)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final)
                        event.changes.forEach { change ->
                            if (!change.isConsumed) {
                                change.consume()
                            }
                        }
                    }
                }
            }
    ) {
        // Strict 3-tier vertical layout: Opaque Top Bar -> Clipped Message Feed -> Opaque Bottom Composer.
        // Guarantees messages NEVER bleed behind the header or system navigation bar.
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Elevated Single-Row Opaque Top Header (morphs into WhatsApp-style contextual action bar on long-press)
            ConversationTopBarSection(
                chat = chat,
                chatTheme = chatTheme,
                chatColors = chatColors,
                title = title,
                subtitle = subtitle,
                photoUrl = photoUrl,
                currentUserId = currentUserId,
                currentUserDisplayName = currentUserDisplayName,
                showBackButton = showBackButton,
                isOtherUserBlockedByMe = isOtherUserBlockedByMe,
                isCurrentUserBlockedByOther = isCurrentUserBlockedByOther,
                isSuperAdmin = isSuperAdmin,
                isLockedByUserForAdmin = isLockedByUserForAdmin,
                isAdminSpectating = isAdminSpectating,
                dmPresence = dmPresence,
                effectiveDmLastSeenMs = effectiveDmLastSeenMs,
                typingLabel = typingLabel,
                inChatLabel = inChatLabel,
                isOverlayActive = isOverlayActive,
                audioState = audioState,
                playbackManager = playbackManager,
                canUseLiveVoice = canUseLiveVoice,
                isInThisChatVoice = isInThisChatVoice,
                voiceState = voiceState,
                otherVoiceParticipants = otherVoiceParticipants,
                channelVoiceParticipants = channelVoiceParticipants,
                isChatDjPlaying = isChatDjPlaying,
                isChatDjActive = isChatDjActive,
                activeDjTrackTitle = activeDjTrackTitle,
                roomDjState = roomDjState,
                djPalette = djPalette,
                resolvedDjUsername = resolvedDjUsername,
                soloMusicState = soloMusicState,
                canRunTruthDare = canRunTruthDare,
                isTruthDareActive = isTruthDareActive,
                isTruthDareCollapsed = isTruthDareCollapsed,
                showTypingPill = showTypingPill,
                peekDraft = peekDraft,
                truthDareSession = truthDareSession,
                truthDarePlayers = truthDarePlayers,
                truthDareRepo = truthDareRepo,
                showGamesAndPartySheet = showGamesAndPartySheet,
                showRoomDjSheet = showRoomDjSheet,
                isSearchOpen = isSearchOpen,
                searchQuery = searchQuery,
                filteredMessageCount = filteredMessages.size,
                reversedMessages = reversedMessages,
                listState = listState,
                scope = scope,
                context = context,
                toggleStage = toggleStage,
                requestJoinChatVoice = requestJoinChatVoice,
                onBack = onBack,
                onOpenGroupInfo = onOpenGroupInfo,
                onOpenContactProfile = onOpenContactProfile,
                onShowSnackbar = onShowSnackbar,
                onInviteToLudo = onInviteToLudo,
                onUnpinMessage = onUnpinMessage,
                onSendTruthDareChallengeMessage = onSendTruthDareChallengeMessage,
                onSendTruthDareLeaderboardMessage = onSendTruthDareLeaderboardMessage,
                onOverflowAnchorBottomChanged = { overflowAnchorBottomInWindowPx = it },
                onOverflowMenuOpenChanged = { isOverflowMenuOpen = it },
                onShowGamesAndPartySheetChanged = { showGamesAndPartySheet = it },
                onShowRoomDjSheetChanged = { showRoomDjSheet = it },
                onIsTruthDareCollapsedChanged = { isTruthDareCollapsed = it },
                onSearchQueryChanged = { searchQuery = it },
                onIsSearchOpenChanged = { isSearchOpen = it },
                onSetFlexData = { truthDareFlexData = it },
                selectedMessage = contextTarget,
                selectedReceiptStatus = contextReceiptStatus,
                clipboardManager = clipboardManager,
                onClearSelection = { actionTarget = null },
                isMultiSelectMode = isMultiSelectMode,
                multiSelectCount = selectedMessageIds.size,
                onEnterMultiSelect = { msg ->
                    actionTarget = null
                    isMultiSelectMode = true
                    selectedMessageIds = setOf(msg.id)
                },
                onExitMultiSelect = exitMultiSelect,
                onCopyMultiSelected = {
                    val chosen = messages.filter { it.id in selectedMessageIds }
                    val joined = com.example.data.MessageMultiSelectHelper.formatCopyText(chosen)
                    if (joined.isNotBlank()) {
                        clipboardManager.setText(AnnotatedString(joined))
                        onCopyMessage(joined)
                    } else {
                        onShowSnackbar("No text to copy")
                    }
                    exitMultiSelect()
                },
                onRequestMultiDelete = {
                    if (selectedMessageIds.isNotEmpty()) multiDeleteDialogOpen = true
                },
                onStartReply = onStartReply,
                onStartEditing = onStartEditing,
                onCopyMessage = onCopyMessage,
                onRequestDeleteMessage = { msg -> deleteDialogTarget = msg },
                onInfoMessage = { msg -> infoTargetMessage = msg },
                onForwardMessageTarget = { msg -> forwardTargetMessage = msg },
                onPinMessage = onPinMessage,
                onSaveMessage = { msg ->
                    scope.launch {
                        val result = saveChatMessageMediaToDevice(context, msg)
                        result.onSuccess { label ->
                            onShowSnackbar(label)
                        }.onFailure { err ->
                            onShowSnackbar(err.message?.takeIf { it.isNotBlank() } ?: "Could not save media.")
                        }
                    }
                }
            )

            // 2. Clipped Message Feed sitting cleanly between Opaque TopBar and Opaque Composer
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(chatColors.chatFeedCanvas)
                    .clipToBounds()
            ) {
                if (MorganTheme.colors.isCinematicTheme) {
                    com.example.ui.theme.GraphiteBackdrop(MorganTheme.colors)
                } else {
                    com.example.ui.components.ChatThemeWallpaper(
                        chatTheme = chatTheme,
                        isPaused = { listState.isScrollInProgress },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (isTruthDareActive && !hasDraft) {
                    com.example.truthdare.TruthDareBackgroundAura(
                        isDark = MorganTheme.colors.isDark,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                val hasPlaceholderState = (messagesState.isLoading && messages.isEmpty()) ||
                    (messagesState.errorMessage != null && messages.isEmpty()) ||
                    (messages.isEmpty() && !uploadState.isUploading && uploadState.failedError.isNullOrBlank() && typingMembers.isEmpty()) ||
                    (searchQuery.isNotBlank() && filteredMessages.isEmpty())
                if (hasPlaceholderState) {
                    ConversationFeedPlaceholderOverlay(
                        isLoading = messagesState.isLoading && messages.isEmpty(),
                        errorMessage = messagesState.errorMessage?.takeIf { messages.isEmpty() },
                        isEmptyChat = messages.isEmpty() && !uploadState.isUploading && uploadState.failedError.isNullOrBlank() && typingMembers.isEmpty(),
                        searchQuery = searchQuery,
                        datePillBg = chatColors.datePillBg
                    )
                } else {
                        ConversationMessageFeedBody(
                            uiMessageList = uiMessageList,
                            listState = listState,
                            title = title,
                            chat = chat,
                            currentUserId = currentUserId,
                            currentUserDisplayName = currentUserDisplayName,
                            isOtherUserBlockedByMe = isOtherUserBlockedByMe,
                            isCurrentUserBlockedByOther = isCurrentUserBlockedByOther,
                            messagesState = messagesState,
                            searchQuery = searchQuery,
                            showTypingBubble = showTypingBubble,
                            typingLabel = typingLabel,
                            uploadState = uploadState,
                            highlightedMessageId = highlightedMessageId,
                            selectedMenuMessageId = actionTarget?.first?.id,
                            isMultiSelectMode = isMultiSelectMode,
                            selectedMessageIds = selectedMessageIds,
                            onToggleMultiSelect = toggleMultiSelectId,
                            audioState = audioState,
                            playbackManager = playbackManager,
                            haptics = haptics,
                            scope = scope,
                            context = context,
                            isFeedFingerDownRef = isFeedFingerDownRef,
                            lastFeedTouchMsRef = lastFeedTouchMsRef,
                            freshlySentAnimIds = freshlySentAnimIds,
                            completedSendAnimIds = completedSendAnimIds,
                            onSendAnimCompleted = { completedId ->
                                completedSendAnimIds.add(completedId)
                                if (completedId in freshlySentAnimIds) {
                                    freshlySentAnimIds = freshlySentAnimIds - completedId
                                }
                            },
                            videoNoteUploadProgress = videoNoteUploadProgress,
                            videoNoteUploadFailed = videoNoteUploadFailed,
                            onTogglePollVote = onTogglePollVote,
                            onOpenPhotoLightbox = onOpenPhotoLightbox,
                            onOpenVideoPlayer = onOpenVideoPlayer,
                            onCopyCode = onCopyCode,
                            onStartReply = onStartReply,
                            onToggleReaction = onToggleReaction,
                            onRetryFailedMessage = onRetryFailedMessage,
                            onRetryVideoNote = onRetryVideoNote,
                            onJoinLudoInvite = onJoinLudoInvite,
                            onJoinGameInvite = onJoinGameInvite,
                            onShowSnackbar = onShowSnackbar,
                            onCancelUpload = onCancelUpload,
                            onRetryUpload = onRetryUpload,
                            onLoadOlderMessages = onLoadOlderMessages,
                            onPollVotesTarget = { pollVotesTarget = it },
                            onMediaViewerPayload = { mediaViewerPayload = it },
                            onHighlightedMessageId = { highlightedMessageId = it },
                            onActionTarget = { actionTarget = it },
                            onTruthDareFlexData = { truthDareFlexData = it }
                        )
                }

                ConversationFeedOverlaysSection(
                    showTypingBubble = showTypingBubble,
                    dockedTypingMembers = dockedTypingMembers,
                    typingLabel = typingLabel,
                    showScrollToBottomButton = showScrollToBottomButton && messages.isNotEmpty(),
                    unseenWhileScrolledUpCount = unseenWhileScrolledUpCount,
                    latestUnreadPreview = latestUnreadPreview,
                    chatColors = chatColors,
                    chat = chat,
                    chatTheme = chatTheme,
                    messages = messages,
                    contextTarget = contextTarget,
                    contextTargetBounds = contextTargetBounds,
                    contextReceiptStatus = contextReceiptStatus,
                    currentUserId = currentUserId,
                    isSuperAdmin = isSuperAdmin,
                    clipboardManager = clipboardManager,
                    multiDeleteDialogOpen = multiDeleteDialogOpen,
                    selectedMessageIds = selectedMessageIds,
                    context = context,
                    scope = scope,
                    onJumpToBottom = {
                        unseenWhileScrolledUpCount = 0
                        latestUnreadPreview = null
                        wasNearBottom = true
                        scope.launch {
                            scrollToTrueBottom(animated = true, respectUserTouch = false, cancelOngoing = true)
                        }
                    },
                    onDismissContext = { actionTarget = null },
                    onToggleReaction = onToggleReaction,
                    onInfo = { msg -> infoTargetMessage = msg },
                    onStartReply = onStartReply,
                    onForward = { msg -> forwardTargetMessage = msg },
                    onCopyMessage = onCopyMessage,
                    onStartEditing = onStartEditing,
                    onPinMessage = onPinMessage,
                    onUnpinMessage = onUnpinMessage,
                    onShowSnackbar = onShowSnackbar,
                    onDeleteMessageForMe = onDeleteMessageForMe,
                    onDeleteMessage = onDeleteMessage,
                    onCustomEmojiInputActiveChanged = { isCustomEmojiInputActive = it },
                    onExitMultiSelect = exitMultiSelect,
                    onDismissMultiDelete = { multiDeleteDialogOpen = false }
                )
            }

            // 3. Opaque Bottom Composer with @mention autocomplete OR Blocked / Announcement Lock Banner
            ConversationBottomBarHost(
                chat = chat,
                title = title,
                currentUserId = currentUserId,
                isSuperAdmin = isSuperAdmin,
                isOtherUserBlockedByMe = isOtherUserBlockedByMe,
                isCurrentUserBlockedByOther = isCurrentUserBlockedByOther,
                connectionStatus = connectionStatus,
                peerHandleLabel = peerHandleLabel,
                isConnectionActionBusy = isConnectionActionBusy,
                composerTextFlow = composerTextFlow,
                replyTargetFlow = replyTargetFlow,
                editingTargetFlow = editingTargetFlow,
                uploadState = uploadState,
                isRecordingVoice = isRecordingVoice,
                isVoiceLocked = isVoiceLocked,
                recordingElapsedSec = recordingElapsedSec,
                voiceAmplitude = voiceAmplitude,
                recentMediaUrls = recentMediaUrls,
                showQuickMediaStrip = showQuickMediaStrip,
                isVideoNoteMode = isVideoNoteMode,
                voiceRecorder = voiceRecorder,
                videoNoteRecorder = videoNoteRecorder,
                scope = scope,
                onUnblockOtherUser = onUnblockOtherUser,
                onSendChatRequest = onSendChatRequest,
                onCancelChatRequest = onCancelChatRequest,
                onAcceptChatRequest = onAcceptChatRequest,
                onDeclineChatRequest = onDeclineChatRequest,
                onToggleQuickMediaStrip = { showQuickMediaStrip = !showQuickMediaStrip },
                onQuickPickPhoto = { launchGalleryPicker() },
                onQuickPickVideo = {
                    showQuickMediaStrip = false
                    videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                onTakePhoto = {
                    showQuickMediaStrip = false
                    ensureCameraAndLaunch(false)
                },
                onRecordVideo = {
                    showQuickMediaStrip = false
                    ensureCameraAndLaunch(true)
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
                onRecordingActiveChanged = { recording ->
                    isRecordingVoice = recording
                    if (!recording) isVoiceLocked = false
                },
                onSendVoiceNote = onSendVoiceNote,
                onShowSnackbar = onShowSnackbar,
                onToggleVideoNoteMode = { isVideoNoteMode = !isVideoNoteMode },
                onStartVideoNoteHold = { ensureCamMicAndStartVideoNote() },
                onSendVideoNote = onSendVideoNote,
                onResetUnreadAndScrollToBottom = {
                    unseenWhileScrolledUpCount = 0
                    latestUnreadPreview = null
                    wasNearBottom = true
                    scope.launch {
                        scrollToTrueBottom(animated = true, respectUserTouch = false, cancelOngoing = true)
                    }
                }
            )
        }

        // Circular CameraX Video Note live overlay above chat
        VideoNoteOverlayHost(
            state = videoNoteState,
            videoNoteRecorder = videoNoteRecorder,
            scope = scope,
            onPreviewRefChanged = { pv -> vnPreviewViewRef = pv },
            onAutoSent = { result ->
                onSendVideoNote(result)
                pendingVideoNoteScrollTick += 1
            }
        )

        ConversationOverflowActionHost(
            isOverflowMenuOpen = isOverflowMenuOpen,
            isChatThemeDialogOpen = isChatThemeDialogOpen,
            chat = chat,
            chatTheme = chatTheme,
            currentUserId = currentUserId,
            isSearchOpen = isSearchOpen,
            isChatMuted = isChatMuted,
            isChatLocked = isChatLocked,
            isAdminSpectating = isAdminSpectating,
            isSuperAdmin = isSuperAdmin,
            canUseLiveVoice = canUseLiveVoice,
            anchorTopPx = (
                (overflowAnchorBottomInWindowPx - paneTopInWindowPx).roundToInt() +
                    with(density) { 6.dp.roundToPx() }
                ).coerceAtLeast(with(density) { 64.dp.roundToPx() }),
            reversedMessages = reversedMessages,
            listState = listState,
            searchQuery = searchQuery,
            scope = scope,
            onOverflowMenuOpenChanged = { isOverflowMenuOpen = it },
            onIsSearchOpenChanged = { isSearchOpen = it },
            onSearchQueryChanged = { searchQuery = it },
            onShowChatLockSettingsChanged = { showChatLockSettingsSheet = it },
            onIsChatThemeDialogOpenChanged = { isChatThemeDialogOpen = it },
            onShowRoomDjSheetChanged = { showRoomDjSheet = it },
            onToggleMuteChat = onToggleMuteChat,
            onOpenGroupInfo = onOpenGroupInfo,
            onOpenContactProfile = onOpenContactProfile,
            onOpenChatLockFlow = onOpenChatLockFlow,
            onDeleteChat = onDeleteChat,
            onSelectChatTheme = onSelectChatTheme,
            onShowSnackbar = onShowSnackbar
        )

        ConversationSingleDeleteDialogHost(
            pendingDelete = deleteDialogTarget,
            currentUserId = currentUserId,
            chat = chat,
            isSuperAdmin = isSuperAdmin,
            onDeleteMessageForMe = onDeleteMessageForMe,
            onDeleteMessage = onDeleteMessage,
            onClearActionTarget = { actionTarget = null },
            onDismiss = { deleteDialogTarget = null }
        )
    }

    ConversationSecondarySheetsHost(
        infoTargetMessage = infoTargetMessage,
        forwardTargetMessage = forwardTargetMessage,
        pollVotesTarget = pollVotesTarget,
        messages = messages,
        chat = chat,
        allChats = allChats,
        currentUserId = currentUserId,
        isSuperAdmin = isSuperAdmin,
        onDismissInfo = { infoTargetMessage = null },
        onForwardMessage = onForwardMessage,
        onDismissForward = { forwardTargetMessage = null },
        onDismissPollVotes = { pollVotesTarget = null }
    )

    ConversationTrailingDialogsHost(
        chat = chat,
        title = title,
        isOverlayActive = isOverlayActive,
        isSuperAdmin = isSuperAdmin,
        showChatLockSettingsSheet = showChatLockSettingsSheet,
        onDismissChatLockSheet = { showChatLockSettingsSheet = false },
        onOpenChatLockFlow = onOpenChatLockFlow,
        isAttachSheetOpen = isAttachSheetOpen,
        onDismissAttachSheet = { isAttachSheetOpen = false },
        onTakePhoto = { ensureCameraAndLaunch(false) },
        onRecordVideo = { ensureCameraAndLaunch(true) },
        onPickPhoto = launchGalleryPicker,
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
        onOpenDoodle = onOpenDoodleModal,
        uploadState = uploadState,
        pendingMediaDrafts = pendingMediaDrafts,
        onUpdatePendingMediaDrafts = { pendingMediaDrafts = it },
        previewSessionNonce = previewSessionNonce,
        composerTextFlow = composerTextFlow,
        onAddMoreGallery = launchAddMoreGalleryPicker,
        onSendMediaBatch = onSendMediaBatch,
        onMediaPreviewStateChanged = onMediaPreviewStateChanged,
        mediaViewerPayload = mediaViewerPayload,
        onDismissMediaViewer = { mediaViewerPayload = null },
        truthDareFlexData = truthDareFlexData,
        onDismissFlexData = { truthDareFlexData = null },
        onShowSnackbar = onShowSnackbar
    )
}

@Composable
private fun ConversationOverflowAndThemeHost(
    isOverflowMenuOpen: Boolean,
    isChatThemeDialogOpen: Boolean,
    chat: ChatRoom,
    chatTheme: MorganChatTheme,
    currentUserId: String,
    isSearchOpen: Boolean,
    isChatMuted: Boolean,
    isChatLocked: Boolean,
    isAdminSpectating: Boolean,
    isSuperAdmin: Boolean,
    canUseLiveVoice: Boolean,
    anchorTopPx: Int,
    onDismissOverflow: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenProfileOrGroupInfo: () -> Unit,
    onPinnedMessages: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenChatTheme: () -> Unit,
    onOpenRoomDj: (() -> Unit)?,
    onDeleteChat: () -> Unit,
    onSelectChatTheme: (MorganChatTheme) -> Unit,
    onDismissChatTheme: () -> Unit
) {
    if (isOverflowMenuOpen) {
        ChatOverflowGlassPopover(
            chat = chat,
            chatTheme = chatTheme,
            isSearchOpen = isSearchOpen,
            isChatMuted = isChatMuted,
            isChatLocked = isChatLocked,
            hasPinnedMessage = !chat.pinnedMessageText.isNullOrBlank(),
            isAdminSpectating = isAdminSpectating,
            isExitAndDelete = chat.isGroup && !chat.isGroupAdmin(currentUserId) && !isSuperAdmin,
            anchorTopPx = anchorTopPx,
            onDismiss = onDismissOverflow,
            onToggleSearch = onToggleSearch,
            onToggleMute = onToggleMute,
            onOpenProfileOrGroupInfo = onOpenProfileOrGroupInfo,
            onPinnedMessages = onPinnedMessages,
            onToggleLock = onToggleLock,
            onOpenChatTheme = onOpenChatTheme,
            onOpenRoomDj = if (canUseLiveVoice) onOpenRoomDj else null,
            onDeleteChat = onDeleteChat
        )
    }

    if (isChatThemeDialogOpen) {
        com.example.ui.components.ChatThemePickerSheet(
            currentTheme = chatTheme,
            onSelectTheme = onSelectChatTheme,
            onDismiss = onDismissChatTheme
        )
    }
}

@Composable
private fun ConversationHeaderSubtitle(
    isOtherUserBlockedByMe: Boolean,
    isCurrentUserBlockedByOther: Boolean,
    typingLabel: String?,
    inChatLabel: String?,
    isGroup: Boolean,
    isPeerOnline: Boolean,
    effectiveDmLastSeenMs: Long,
    isOverlayActive: Boolean,
    subtitle: String,
    headerOnlineMint: Color,
    headerSecondaryTextColor: Color
) {
    val subtitleMode = when {
        isOtherUserBlockedByMe -> "blocked_by_me"
        isCurrentUserBlockedByOther -> "blocked_by_other"
        typingLabel != null -> "typing:$typingLabel"
        inChatLabel != null -> "in_chat:$inChatLabel"
        !isGroup && isPeerOnline -> "online"
        !isGroup && effectiveDmLastSeenMs > 0L -> "last_seen"
        else -> "default"
    }
    AnimatedContent(
        targetState = subtitleMode,
        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
        label = "chat_topbar_subtitle_crossfade"
    ) { mode ->
        when {
            mode == "blocked_by_me" -> {
                Text(
                    text = "Blocked",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp
                    ),
                    color = MorganTheme.colors.danger.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }
            mode == "blocked_by_other" -> {
                Text(
                    text = "Morgan Chat",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        letterSpacing = 0.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            mode.startsWith("typing:") -> {
                Text(
                    text = mode.removePrefix("typing:"),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 0.sp
                    ),
                    color = headerOnlineMint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("chat_topbar_typing_status")
                )
            }
            mode.startsWith("in_chat:") -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.testTag("chat_topbar_in_chat_status")
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(headerOnlineMint)
                    )
                    Text(
                        text = mode.removePrefix("in_chat:"),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp
                        ),
                        color = headerOnlineMint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            mode == "online" -> {
                Text(
                    text = "Online",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp
                    ),
                    color = headerOnlineMint,
                    maxLines = 1
                )
            }
            mode == "last_seen" -> {
                LiveLastSeenText(
                    lastSeenMs = effectiveDmLastSeenMs,
                    isActive = isOverlayActive,
                    color = headerSecondaryTextColor
                )
            }
            else -> {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp
                    ),
                    color = headerSecondaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ConversationPinnedMessageBanner(
    pinnedText: String,
    barHairline: Color,
    displayAccent: Color,
    canUnpin: Boolean,
    onClick: () -> Unit,
    onUnpin: () -> Unit
) {
    HorizontalDivider(color = barHairline, thickness = 0.5.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("pinned_message_banner"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.PushPin,
            contentDescription = null,
            tint = displayAccent,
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
                color = displayAccent
            )
            Text(
                text = pinnedText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (canUnpin) {
            IconButton(
                onClick = onUnpin,
                modifier = Modifier
                    .size(48.dp)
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
}

@Composable
private fun ConversationDmConnectionLockBar(
    connectionStatus: com.example.data.ConnectionStatus,
    targetLabel: String,
    isConnectionActionBusy: Boolean,
    opaqueBarBg: Color,
    barHairline: Color,
    onSendChatRequest: () -> Unit,
    onCancelChatRequest: () -> Unit,
    onAcceptChatRequest: () -> Unit,
    onDeclineChatRequest: () -> Unit
) {
    Surface(
        color = opaqueBarBg,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("dm_connection_lock_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = barHairline, thickness = 0.5.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (connectionStatus) {
                    com.example.data.ConnectionStatus.NONE -> {
                        Text(
                            text = "Send a request to start chatting with $targetLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MorganTheme.colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onSendChatRequest()
                            },
                            enabled = !isConnectionActionBusy,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MorganTheme.colors.primary,
                                contentColor = MorganTheme.colors.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 42.dp)
                                .testTag("dm_lock_send_request_button")
                        ) {
                            if (isConnectionActionBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MorganTheme.colors.onPrimary
                                )
                            } else {
                                Text(
                                    text = "Send Request",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }

                    com.example.data.ConnectionStatus.OUTGOING_PENDING -> {
                        Text(
                            text = "Request sent — waiting for $targetLabel to accept",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MorganTheme.colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onCancelChatRequest()
                            },
                            enabled = !isConnectionActionBusy,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MorganTheme.colors.hairline),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("dm_lock_cancel_request_button")
                        ) {
                            Text(
                                text = if (isConnectionActionBusy) "Canceling..." else "Requested · Cancel",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MorganTheme.colors.textPrimary
                            )
                        }
                    }

                    com.example.data.ConnectionStatus.INCOMING_PENDING -> {
                        Text(
                            text = "$targetLabel wants to chat with you",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MorganTheme.colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onAcceptChatRequest()
                                },
                                enabled = !isConnectionActionBusy,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MorganTheme.colors.primary,
                                    contentColor = MorganTheme.colors.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("dm_lock_accept_request_button")
                            ) {
                                Text(
                                    text = "Accept",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onDeclineChatRequest()
                                },
                                enabled = !isConnectionActionBusy,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, MorganTheme.colors.hairline),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("dm_lock_decline_request_button")
                            ) {
                                Text(
                                    text = "Decline",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MorganTheme.colors.textPrimary
                                )
                            }
                        }
                    }

                    com.example.data.ConnectionStatus.UNLOCKED -> Unit
                }
            }
        }
    }
}

@Composable
private fun TruthDareDockedStageHost(
    chat: ChatRoom,
    currentUserId: String,
    currentUserDisplayName: String,
    isTruthDareActive: Boolean,
    isOverlayActive: Boolean,
    showTypingPill: Boolean,
    isTruthDareCollapsed: Boolean,
    peekDraft: String?,
    truthDareSession: com.example.truthdare.TruthDareSession?,
    truthDarePlayers: List<com.example.truthdare.TruthDarePlayer>,
    truthDareRepo: com.example.truthdare.TruthDareRepository,
    audioState: AudioPlaybackUiState,
    playbackManager: VoicePlaybackManager,
    scope: kotlinx.coroutines.CoroutineScope,
    toggleStage: () -> Unit,
    onExpandStage: () -> Unit,
    onSendTruthDareChallengeMessage: (String) -> Unit,
    onSendTruthDareLeaderboardMessage: (String) -> Unit,
    onSetFlexData: (com.example.ui.flex.FlexCardData?) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    var tdPrepCompletedForKey by remember(chat.id) { mutableStateOf<String?>(null) }
    DisposableEffect(isTruthDareActive) {
        onDispose {
            if (isTruthDareActive) {
                com.example.games.ScopedGameAssetLoader.release(com.example.games.MorganGameKind.TRUTH_DARE)
            }
        }
    }
    val promptDraft = androidx.compose.runtime.saveable.rememberSaveable(
        chat.id, truthDareSession?.currentRound?.spinStartAtMs, truthDareSession?.currentRound?.askerUid
    ) { mutableStateOf("") }
    val approvalSession = truthDareSession?.takeIf {
        isTruthDareActive && isOverlayActive && it.status == TruthDareStatus.PERFORMING_APPROVAL
    }
    val approvalRound = approvalSession?.currentRound
    val responseId = androidx.compose.runtime.key(
        chat.id, approvalRound?.spinStartAtMs,
        approvalRound?.promptAtMs, approvalRound?.performerUid
    ) {
        val responses = remember {
            when {
                approvalSession == null || approvalRound == null -> flowOf<String?>(null)
                approvalRound.promptAtMs <= 0L -> flowOf<String?>(null)
                else -> truthDareRepo.observeResponse(chat.id, approvalRound).catch {
                    emit(null)
                    onShowSnackbar("Could not verify replies. Reopen the chat to retry.")
                }
            }
        }
        LaunchedEffect(Unit) {
            if (approvalSession != null && approvalRound?.promptAtMs == 0L)
                truthDareRepo.initializePromptTime(approvalSession)
        }
        responses.collectAsStateWithLifecycle(initialValue = null).value
    }
    DockedStageHost(isTruthDareActive, showTypingPill, pill = {
        truthDareSession?.let { session ->
            com.example.truthdare.TruthDareTypingPill(session, responseId != null, toggleStage)
        }
    }) {
        truthDareSession?.let { activeTd ->
            val tdPrepKey = "${activeTd.chatId}_${activeTd.hostUid}_${activeTd.participants.size}"
            val needsTdPrep = activeTd.status == com.example.truthdare.TruthDareStatus.SPINNING_PLAYER &&
                tdPrepCompletedForKey != tdPrepKey &&
                activeTd.completedPerformers.isEmpty() &&
                activeTd.currentRound.roundNumber <= 1
            if (needsTdPrep) {
                val sanitizedTdChatId = chat.id.trim().replace(Regex("[.#$\\[\\]/]"), "_")
                com.example.games.GamePrepOverlay(
                    gameKind = com.example.games.MorganGameKind.TRUTH_DARE,
                    myUid = currentUserId,
                    activePlayerUids = activeTd.participants,
                    rtdbReadyPath = "truth_or_dare/$sanitizedTdChatId/readyPlayers",
                    participantAvatarUrls = activeTd.players.map { it.photoUrl },
                    compact = true,
                    onPrepComplete = { tdPrepCompletedForKey = tdPrepKey }
                )
            } else {
                com.example.truthdare.TruthDareDockedStageCard(
                    session = activeTd,
                    currentUserId = currentUserId,
                    promptDraft = promptDraft,
                    isCollapsed = isTruthDareCollapsed && peekDraft == null,
                    audioState = audioState,
                    onToggleAudioPlay = { msgId, url -> playbackManager.togglePlay(msgId, url) },
                    onToggleCollapsed = toggleStage,
                    onSelectChoice = { choice ->
                        val performerHandle = activeTd.playerByUid(activeTd.currentRound.performerUid)?.mentionHandle
                            ?: currentUserDisplayName.substringBefore(" ").ifBlank { "Player" }
                        val encodedChoice = com.example.truthdare.TruthDareChallengeCodec.encodeChoiceAnnouncement(
                            roundNumber = activeTd.currentRound.roundNumber,
                            performerName = performerHandle,
                            choice = choice
                        )
                        scope.launch {
                            truthDareRepo.selectChoice(activeTd, choice)
                                .onSuccess { onSendTruthDareChallengeMessage(encodedChoice) }
                                .onFailure { onShowSnackbar(it.localizedMessage ?: "Choice failed") }
                        }
                    },
                    onPickRandomAsker = {
                        scope.launch {
                            truthDareRepo.pickRandomAsker(activeTd).onFailure { err ->
                                onShowSnackbar(err.localizedMessage ?: "Couldn't pick asker")
                            }
                        }
                    },
                    onSubmitAskerPrompt = { promptText, audioUrl, durationSec ->
                        val performerName = activeTd.playerByUid(activeTd.currentRound.performerUid)?.shortFirstName ?: "Player"
                        val askerName = activeTd.playerByUid(activeTd.currentRound.askerUid)?.shortFirstName
                            ?: currentUserDisplayName.substringBefore(" ").ifBlank { "Asker" }
                        val encodedCard = com.example.truthdare.TruthDareChallengeCodec.encodeChallengeMessage(
                            roundNumber = activeTd.currentRound.roundNumber,
                            choice = activeTd.currentRound.choice,
                            performerName = performerName,
                            askerName = askerName,
                            promptText = promptText,
                            audioUrl = audioUrl,
                            audioDurationSec = durationSec
                        )
                        scope.launch {
                            truthDareRepo.submitAskerPrompt(
                                session = activeTd,
                                promptText = promptText,
                                promptAudioUrl = audioUrl,
                                promptAudioDurationSec = durationSec
                            ).onSuccess { onSendTruthDareChallengeMessage(encodedCard) }.onFailure { err ->
                                onShowSnackbar(err.localizedMessage ?: "Couldn't send challenge")
                            }
                        }
                    },
                    responseReady = responseId != null,
                    onApproveCompletion = {
                        responseId?.let { id ->
                            scope.launch {
                                truthDareRepo.approveCompletion(activeTd, currentUserId, id)
                                    .onFailure { onShowSnackbar(it.localizedMessage ?: "Could not verify the reply.") }
                            }
                        }
                    },
                    onSubmitRating = { rating ->
                        scope.launch { truthDareRepo.submitRating(activeTd, currentUserId, rating) }
                    },
                    onSpinNextPlayer = {
                        scope.launch { truthDareRepo.spinNextPlayer(activeTd) }
                    },
                    onOpenLeaderboard = {
                        scope.launch { truthDareRepo.openLeaderboard(activeTd.chatId) }
                    },
                    onSaveLeaderboardToChat = {
                        val encodedLb = com.example.truthdare.TruthDareChallengeCodec.encodeLeaderboardMessage(
                            session = activeTd,
                            groupName = chat.displayTitle(currentUserId)
                        )
                        onSendTruthDareLeaderboardMessage(encodedLb)
                        scope.launch { truthDareRepo.markLeaderboardSaved(activeTd.chatId) }
                    },
                    onShareFlexCard = {
                        val myHandle = chat.participantInfo[currentUserId]?.username
                            ?.takeIf { it.isNotBlank() }
                            ?.let { "@${it.removePrefix("@")}" }
                            .orEmpty()
                        onSetFlexData(
                            com.example.ui.flex.FlexCardData.TabletopMatchFlex.fromTruthDareSession(
                                session = activeTd,
                                currentUserId = currentUserId,
                                currentUserHandle = myHandle
                            )
                        )
                    },
                    onPlayAgain = {
                        onExpandStage()
                        scope.launch {
                            truthDareRepo.startGroupSession(
                                chatId = chat.id,
                                hostUid = currentUserId,
                                players = truthDarePlayers
                            ).onFailure { err ->
                                onShowSnackbar(err.localizedMessage ?: "Couldn't restart Truth & Dare")
                            }
                        }
                    },
                    onCloseArena = {
                        scope.launch { truthDareRepo.closeSession(activeTd.chatId) }
                    },
                    onShowToast = onShowSnackbar
                )
            }
        }
    }
}

@Composable
private fun ConversationTrailingDialogsHost(
    chat: ChatRoom,
    title: String,
    isOverlayActive: Boolean,
    isSuperAdmin: Boolean,
    showChatLockSettingsSheet: Boolean,
    onDismissChatLockSheet: () -> Unit,
    onOpenChatLockFlow: (ChatRoom, com.example.data.PinFlowMode) -> Unit,
    isAttachSheetOpen: Boolean,
    onDismissAttachSheet: () -> Unit,
    onTakePhoto: () -> Unit,
    onRecordVideo: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit,
    onPickFile: () -> Unit,
    onCreatePoll: () -> Unit,
    onOpenDoodle: () -> Unit,
    uploadState: MediaUploadState,
    pendingMediaDrafts: List<PendingMediaDraft>,
    onUpdatePendingMediaDrafts: (List<PendingMediaDraft>) -> Unit,
    previewSessionNonce: Int,
    composerTextFlow: kotlinx.coroutines.flow.StateFlow<String>,
    onAddMoreGallery: () -> Unit,
    onSendMediaBatch: (List<PendingMediaDraft>, String) -> Unit,
    onMediaPreviewStateChanged: ((MediaPreviewOverlayRequest?) -> Unit)?,
    mediaViewerPayload: MediaViewerPayload?,
    onDismissMediaViewer: () -> Unit,
    truthDareFlexData: com.example.ui.flex.FlexCardData?,
    onDismissFlexData: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    if (showChatLockSettingsSheet) {
        ChatLockSettingsSheet(
            isSuperAdmin = isSuperAdmin,
            onDismiss = onDismissChatLockSheet,
            onChangePin = {
                onDismissChatLockSheet()
                onOpenChatLockFlow(chat, com.example.data.PinFlowMode.VERIFY_FOR_CHANGE)
            },
            onRemovePin = {
                onDismissChatLockSheet()
                onOpenChatLockFlow(chat, com.example.data.PinFlowMode.VERIFY_FOR_DELETE)
            }
        )
    }

    if (isAttachSheetOpen) {
        AttachmentPickerSheet(
            onDismiss = onDismissAttachSheet,
            onTakePhoto = onTakePhoto,
            onRecordVideo = onRecordVideo,
            onPickPhoto = onPickPhoto,
            onPickVideo = onPickVideo,
            onPickFile = onPickFile,
            onCreatePoll = onCreatePoll,
            onOpenDoodle = onOpenDoodle
        )
    }

    var awaitingMediaSendClose by remember(chat.id) { mutableStateOf(false) }
    var sawUploadActiveDuringSend by remember(chat.id) { mutableStateOf(false) }

    LaunchedEffect(chat.id, awaitingMediaSendClose, uploadState.isUploading, uploadState.failedError) {
        if (!awaitingMediaSendClose) {
            sawUploadActiveDuringSend = false
            return@LaunchedEffect
        }
        if (uploadState.isUploading) {
            sawUploadActiveDuringSend = true
        } else if (!uploadState.failedError.isNullOrBlank()) {
            awaitingMediaSendClose = false
            sawUploadActiveDuringSend = false
            onShowSnackbar(uploadState.failedError)
        } else if (sawUploadActiveDuringSend) {
            onUpdatePendingMediaDrafts(emptyList())
            awaitingMediaSendClose = false
            sawUploadActiveDuringSend = false
        } else {
            kotlinx.coroutines.delay(500L)
            if (awaitingMediaSendClose && !uploadState.isUploading) {
                onUpdatePendingMediaDrafts(emptyList())
                awaitingMediaSendClose = false
                sawUploadActiveDuringSend = false
            }
        }
    }

    val isSendingMedia = awaitingMediaSendClose || uploadState.isUploading
    val shouldShowMediaPreview = isOverlayActive && pendingMediaDrafts.isNotEmpty()
    val latestPreviewStateCallback by rememberUpdatedState(onMediaPreviewStateChanged)
    val previewRequest = if (shouldShowMediaPreview) {
        val initialCaptionSnapshot = remember(chat.id, previewSessionNonce) { composerTextFlow.value }
        MediaPreviewOverlayRequest(
            sessionKey = "${chat.id}_$previewSessionNonce",
            items = pendingMediaDrafts,
            recipientTitle = title,
            initialCaption = initialCaptionSnapshot,
            isSending = isSendingMedia,
            mode = PhotoPreviewMode.COMPOSE,
            onRemoveAt = { idx ->
                if (!isSendingMedia) {
                    onUpdatePendingMediaDrafts(pendingMediaDrafts.filterIndexed { i, _ -> i != idx })
                }
            },
            onAddMore = onAddMoreGallery,
            onDismiss = {
                if (!isSendingMedia) {
                    onUpdatePendingMediaDrafts(emptyList())
                }
            },
            onSend = { drafts, caption ->
                if (!isSendingMedia) {
                    awaitingMediaSendClose = true
                    onSendMediaBatch(drafts, caption)
                }
            }
        )
    } else {
        null
    }

    if (onMediaPreviewStateChanged != null) {
        LaunchedEffect(
            isOverlayActive,
            chat.id,
            previewSessionNonce,
            pendingMediaDrafts,
            isSendingMedia,
            title
        ) {
            latestPreviewStateCallback?.invoke(previewRequest)
        }
        DisposableEffect(chat.id, onMediaPreviewStateChanged) {
            onDispose {
                latestPreviewStateCallback?.invoke(null)
            }
        }
    } else if (previewRequest != null) {
        MediaPreviewOverlay(
            items = previewRequest.items,
            recipientTitle = previewRequest.recipientTitle,
            initialCaption = previewRequest.initialCaption,
            isSending = previewRequest.isSending,
            mode = previewRequest.mode,
            onRemoveAt = previewRequest.onRemoveAt,
            onAddMore = previewRequest.onAddMore,
            onDismiss = previewRequest.onDismiss,
            onSend = previewRequest.onSend
        )
    }

    mediaViewerPayload?.let { payload ->
        FullScreenMediaViewer(
            items = payload.items,
            initialIndex = payload.initialIndex,
            senderName = payload.senderName,
            timestampLabel = payload.timestampLabel,
            caption = payload.caption,
            onDismiss = onDismissMediaViewer
        )
    }

    truthDareFlexData?.let { flexData ->
        com.example.ui.flex.FlexCardPreviewSheet(
            data = flexData,
            onDismiss = onDismissFlexData,
            initialPalette = com.example.ui.flex.FlexCardPalette.TERRACOTTA_ZINE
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

@Composable
private fun SystemEventPill(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceElevated.copy(alpha = 0.88f),
            border = BorderStroke(0.5.dp, colors.hairline.copy(alpha = 0.7f)),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Text(
                text = text.ifBlank { "Group updated" },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

private val IDLE_AUDIO_PLAYBACK_STATE = AudioPlaybackUiState()

/**
 * Strictly `@Immutable` callback container hoisted ONCE per chat inside `ConversationPane`
 * so `ChatMessageList` never allocates fresh lambdas per item and Compose skips 100% of
 * unchanged historical message bubbles when a new message is sent.
 */
@Immutable
private class MessageRowCallbacks(
    val onToggleAudioPlay: (String, String) -> Unit,
    val onAudioSeek: (String, Float) -> Unit,
    val onAudioCycleSpeed: (String) -> Unit,
    val onTogglePollVote: (String, String) -> Unit,
    val onViewPollVotes: (com.example.data.PollData) -> Unit,
    val onOpenPhotoLightbox: (String) -> Unit,
    val onOpenVideoPlayer: (String) -> Unit,
    val onOpenMediaViewer: (List<MediaItem>, Int, ChatMessage, String, Boolean) -> Unit,
    val onCopyCode: (String) -> Unit,
    val onJumpToQuotedMessage: (String) -> Unit,
    val onSwipeReply: (ChatMessage) -> Unit,
    val onDoubleTapHeart: (ChatMessage) -> Unit,
    val onReactionChipClick: (ChatMessage, String) -> Unit,
    val onLongPressActions: (ChatMessage, Rect?) -> Unit,
    val onRetryFailed: (String) -> Unit,
    val onRetryVideoNote: (String) -> Unit,
    val onStartCallBack: (Boolean) -> Unit,
    val onJoinLudoInvite: (String) -> Unit,
    val onJoinGameInvite: (com.example.data.ResolvedGameInvite, () -> Unit) -> Unit,
    val onShareTruthDareLeaderboardFlex: (com.example.truthdare.ParsedTruthDareLeaderboard) -> Unit
)

/**
 * Isolated, strictly skippable Message List Composable (`LazyColumn`).
 * Never reads composer `draftText`, never uses `.animateItem()` across shifted historical bubbles,
 * and keys strictly by unchanging `item.stableId` (`clientMessageId` / Firestore doc ID).
 */
@Composable
private fun ChatMessageList(
    uiMessageList: UiMessageList,
    listState: LazyListState,
    currentUserId: String,
    isGroupChat: Boolean,
    showTypingBubble: Boolean,
    typingLabel: String?,
    uploadState: MediaUploadState,
    canLoadOlder: Boolean,
    isLoadingOlder: Boolean,
    highlightedMessageId: String?,
    selectedMenuMessageId: String? = null,
    isMultiSelectMode: Boolean = false,
    selectedMessageIds: Set<String> = emptySet(),
    onToggleMultiSelect: (String) -> Unit = {},
    audioState: AudioPlaybackUiState,
    callbacks: MessageRowCallbacks,
    onCancelUpload: () -> Unit,
    onRetryUpload: (() -> Unit)?,
    onLoadOlderMessages: () -> Unit,
    freshlySentAnimIds: Set<String> = emptySet(),
    completedSendAnimIds: Set<String> = emptySet(),
    onSendAnimCompleted: (String) -> Unit = {},
    videoNoteUploadProgress: Map<String, Float> = emptyMap(),
    videoNoteUploadFailed: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val listScope = rememberCoroutineScope()
    val expandedVideoNoteId by com.example.video.VideoNotePlayerPool.expandedMessageId.collectAsStateWithLifecycle()
    var allowVideoDecoders by remember(listState) { mutableStateOf(true) }
    LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collectLatest { scrolling ->
                if (scrolling) {
                    allowVideoDecoders = false
                } else {
                    kotlinx.coroutines.delay(160L)
                    allowVideoDecoders = true
                }
            }
    }
    com.example.ui.components.ProvideGentleVerticalScrollSlop {
    LazyColumn(
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 10.dp,
            bottom = if (showTypingBubble) 30.dp else 10.dp
        ),
        modifier = modifier
    ) {
        if (uploadState.isUploading || !uploadState.failedError.isNullOrBlank()) {
            item(key = "uploading_media_preview", contentType = "uploading_media") {
                UploadingMediaBubble(
                    previewUri = uploadState.previewUri,
                    progress = uploadState.progress,
                    statusLabel = uploadState.statusLabel,
                    onCancel = onCancelUpload,
                    failedError = uploadState.failedError,
                    onRetry = onRetryUpload,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        items(
            items = uiMessageList.items,
            key = { it.stableId },
            contentType = { it.contentType }
        ) { item ->
            val topGap = if (!item.isFirstInGroup) 3.dp else 12.dp
            val needsAudioUpdates = item.message.messageType == MessageType.AUDIO ||
                com.example.truthdare.TruthDareChallengeCodec.isVoiceChallengePayload(item.message.text)
            val rowAudioState = if (needsAudioUpdates) audioState else IDLE_AUDIO_PLAYBACK_STATE
            val isFreshOwnSend = item.isOwnMessage &&
                item.stableId !in completedSendAnimIds && (
                    item.message.isSendingLocal ||
                        item.stableId in freshlySentAnimIds ||
                        item.message.id in freshlySentAnimIds ||
                        (item.message.clientTempId != null && item.message.clientTempId in freshlySentAnimIds)
                )

            Column(modifier = Modifier.fillMaxWidth()) {
                if (item.showDayDivider) {
                    DayDividerPill(
                        label = item.dayHeaderLabel,
                        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
                    )
                }

                if (item.isSystemMessage) {
                    SystemEventPill(
                        text = item.message.text.ifBlank { "Group updated" },
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else {
                    SwipeableMessageBubbleRow(
                        item = item,
                        currentUserId = currentUserId,
                        isHighlighted = highlightedMessageId == item.message.id,
                        isSelectedForMenu = selectedMenuMessageId == item.message.id,
                        isMultiSelectMode = isMultiSelectMode,
                        isMultiSelected = item.message.id in selectedMessageIds,
                        onToggleMultiSelect = { onToggleMultiSelect(item.message.id) },
                        shouldAnimateSendEntrance = isFreshOwnSend,
                        onSendEntranceFinished = onSendAnimCompleted,
                        audioState = rowAudioState,
                        callbacks = callbacks,
                        rowScope = listScope,
                        expandedVideoNoteId = if (item.message.messageType == MessageType.VIDEO_NOTE) expandedVideoNoteId else null,
                        allowVideoNoteDecoder = allowVideoDecoders,
                        videoNoteProgress = if (item.message.messageType == MessageType.VIDEO_NOTE) videoNoteUploadProgress[item.message.id] else null,
                        videoNoteFailed = item.message.messageType == MessageType.VIDEO_NOTE && (item.message.isFailedLocal || item.message.id in videoNoteUploadFailed),
                        modifier = Modifier.padding(top = topGap)
                    )
                }
            }
        }

        if (canLoadOlder) {
            item(key = "load_older_header", contentType = "load_older") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        onClick = onLoadOlderMessages,
                        enabled = !isLoadingOlder,
                        shape = CircleShape,
                        color = chatColors.datePillBg,
                        modifier = Modifier.testTag("load_older_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isLoadingOlder) {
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

/**
 * Isolated Bottom Composer Bar: collects `composerTextFlow`, `replyTargetFlow`, and
 * `editingTargetFlow` locally so keystrokes, mention suggestions, and clearing the draft on send
 * NEVER recompose `ConversationPane` or `ChatMessageList`.
 */
@Composable
private fun ChatComposerBar(
    chat: ChatRoom,
    currentUserId: String,
    composerTextFlow: StateFlow<String>,
    replyTargetFlow: StateFlow<ChatMessage?>,
    editingTargetFlow: StateFlow<ChatMessage?>,
    isUploading: Boolean,
    isRecordingVoice: Boolean,
    isVoiceLocked: Boolean,
    recordingElapsedSec: Int,
    voiceAmplitude: Float,
    recentMediaUrls: List<String>,
    showQuickMediaStrip: Boolean,
    onToggleQuickMediaStrip: () -> Unit,
    onQuickPickPhoto: () -> Unit,
    onQuickPickVideo: () -> Unit,
    onTakePhoto: () -> Unit,
    onRecordVideo: () -> Unit,
    onQuickOpenDoodle: () -> Unit,
    onQuickOpenPoll: () -> Unit,
    onOpenPhotoPreview: (String) -> Unit,
    onComposerTextChanged: (String) -> Unit,
    onSendMessage: () -> Unit,
    onCancelReply: () -> Unit,
    onCancelEditing: () -> Unit,
    onOpenAttachments: () -> Unit,
    onOpenGifPicker: () -> Unit,
    onStartVoiceTap: () -> Unit,
    onStartVoiceHold: () -> Unit,
    onLockVoiceRecording: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onSendVoiceRecording: () -> Unit,
    isVideoNoteMode: Boolean = false,
    onToggleVideoNoteMode: () -> Unit = {},
    onStartVideoNoteHold: () -> Unit = {},
    onVideoNoteDrag: (Float, Float) -> Unit = { _, _ -> },
    onVideoNoteRelease: () -> Unit = {}
) {
    val chatColors = MorganThemeDefaults.chatColors
    val composerText by composerTextFlow.collectAsStateWithLifecycle()
    val replyTarget by replyTargetFlow.collectAsStateWithLifecycle()
    val editingTarget by editingTargetFlow.collectAsStateWithLifecycle()

    val activeMentionQuery = remember(composerText, chat.isGroup) {
        if (!chat.isGroup) null else extractTrailingMentionQuery(composerText)
    }
    val mentionSuggestions = remember(activeMentionQuery, chat.participantIds, chat.participantInfo, currentUserId) {
        if (activeMentionQuery == null) emptyList()
        else chat.participantIds
            .distinct()
            .filter { it.isNotBlank() && it != currentUserId }
            .mapNotNull { uid ->
                val info = chat.participantInfo[uid] ?: return@mapNotNull null
                val handle = info.username.ifBlank { info.displayName.lowercase().replace(" ", "_") }
                val name = info.displayName.ifBlank { handle }
                if (activeMentionQuery.isEmpty() ||
                    handle.contains(activeMentionQuery, ignoreCase = true) ||
                    name.contains(activeMentionQuery, ignoreCase = true)
                ) {
                    Triple(uid, name, Pair(handle, info.photoURL))
                } else {
                    null
                }
            }
            .take(5)
    }

    AnimatedVisibility(
        visible = mentionSuggestions.isNotEmpty(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Surface(
            color = MorganTheme.colors.surface,
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("group_mention_suggestions")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = chatColors.barHairline, thickness = 0.5.dp)
                mentionSuggestions.forEachIndexed { idx, (uid, name, handleAndPhoto) ->
                    val (handle, photo) = handleAndPhoto
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                FeedbackManager.playUiTap()
                                val updated = replaceTrailingMention(composerText, handle)
                                onComposerTextChanged(updated)
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("mention_suggestion_$handle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MorganSquircleAvatar(
                            name = name,
                            photoUrl = photo,
                            size = 30.dp,
                            seed = uid
                        )
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MorganTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "@$handle",
                            style = MaterialTheme.typography.labelSmall,
                            color = MorganTheme.colors.primary,
                            maxLines = 1
                        )
                    }
                    if (idx < mentionSuggestions.lastIndex) {
                        HorizontalDivider(
                            color = chatColors.barHairline,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 56.dp)
                        )
                    }
                }
            }
        }
    }

    FloatingPillComposer(
        composerText = composerText,
        replyTarget = replyTarget,
        editingTarget = editingTarget,
        isUploading = isUploading,
        isRecordingVoice = isRecordingVoice,
        isVoiceLocked = isVoiceLocked,
        recordingElapsedSec = recordingElapsedSec,
        voiceAmplitude = voiceAmplitude,
        recentMediaUrls = recentMediaUrls,
        showQuickMediaStrip = showQuickMediaStrip,
        onToggleQuickMediaStrip = onToggleQuickMediaStrip,
        onQuickPickPhoto = onQuickPickPhoto,
        onQuickPickVideo = onQuickPickVideo,
        onTakePhoto = onTakePhoto,
        onRecordVideo = onRecordVideo,
        onQuickOpenDoodle = onQuickOpenDoodle,
        onQuickOpenPoll = onQuickOpenPoll,
        onOpenPhotoPreview = onOpenPhotoPreview,
        onComposerTextChanged = onComposerTextChanged,
        onSendMessage = onSendMessage,
        onCancelReply = onCancelReply,
        onCancelEditing = onCancelEditing,
        onOpenAttachments = onOpenAttachments,
        onOpenGifPicker = onOpenGifPicker,
        onStartVoiceTap = onStartVoiceTap,
        onStartVoiceHold = onStartVoiceHold,
        onLockVoiceRecording = onLockVoiceRecording,
        onCancelVoiceRecording = onCancelVoiceRecording,
        onSendVoiceRecording = onSendVoiceRecording,
        isVideoNoteMode = isVideoNoteMode,
        onToggleVideoNoteMode = onToggleVideoNoteMode,
        onStartVideoNoteHold = onStartVideoNoteHold,
        onVideoNoteDrag = onVideoNoteDrag,
        onVideoNoteRelease = onVideoNoteRelease,
        applyBottomInsets = true,
        modifier = Modifier.fillMaxWidth()
    )
}

private val BUBBLE_SHAPE_OWN_SINGLE = RoundedCornerShape(22.dp)
private val BUBBLE_SHAPE_OWN_FIRST = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 5.dp)
private val BUBBLE_SHAPE_OWN_MIDDLE = RoundedCornerShape(topStart = 22.dp, topEnd = 5.dp, bottomStart = 22.dp, bottomEnd = 5.dp)
private val BUBBLE_SHAPE_OWN_LAST = RoundedCornerShape(topStart = 22.dp, topEnd = 5.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
private val BUBBLE_SHAPE_OTHER_SINGLE = RoundedCornerShape(22.dp)
private val BUBBLE_SHAPE_OTHER_FIRST = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 5.dp, bottomEnd = 22.dp)
private val BUBBLE_SHAPE_OTHER_MIDDLE = RoundedCornerShape(topStart = 5.dp, topEnd = 22.dp, bottomStart = 5.dp, bottomEnd = 22.dp)
private val BUBBLE_SHAPE_OTHER_LAST = RoundedCornerShape(topStart = 5.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
private val BUBBLE_SHAPE_FRAMELESS_GIF = RoundedCornerShape(18.dp)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun SwipeableMessageBubbleRow(
    item: UiMessageItem,
    currentUserId: String,
    isHighlighted: Boolean,
    isSelectedForMenu: Boolean = false,
    isMultiSelectMode: Boolean = false,
    isMultiSelected: Boolean = false,
    onToggleMultiSelect: () -> Unit = {},
    shouldAnimateSendEntrance: Boolean = false,
    onSendEntranceFinished: (String) -> Unit = {},
    audioState: AudioPlaybackUiState,
    callbacks: MessageRowCallbacks,
    rowScope: kotlinx.coroutines.CoroutineScope,
    expandedVideoNoteId: String? = null,
    allowVideoNoteDecoder: Boolean = true,
    videoNoteProgress: Float? = null,
    videoNoteFailed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val message = item.message
    val overrideMediaItems = item.groupedMediaItems
    val precomputedTime = item.formattedTime
    val precomputedEmojiOnlyCount = item.emojiOnlyCount
    val precomputedLudoCode = item.ludoInviteCode
    val precomputedGameInvite = item.gameInvite
    val precomputedResolvedMedia = item.resolvedMediaItems
    val senderPhotoUrl = item.senderPhotoUrl
    val isGroupChat = item.isGroupChat
    val isOwnMessage = item.isOwnMessage
    val receiptStatus = item.receiptStatus
    val showSenderName = item.showSenderName
    val isFirstInGroup = item.isFirstInGroup
    val isLastInGroup = item.isLastInGroup

    val onToggleAudioPlay = callbacks.onToggleAudioPlay
    val onAudioSeek = callbacks.onAudioSeek
    val onAudioCycleSpeed = callbacks.onAudioCycleSpeed
    val onTogglePollVote = callbacks.onTogglePollVote
    val onViewPollVotes = callbacks.onViewPollVotes
    val onOpenPhotoLightbox = callbacks.onOpenPhotoLightbox
    val onOpenVideoPlayer = callbacks.onOpenVideoPlayer
    val onOpenMediaViewer: (List<MediaItem>, Int, ChatMessage) -> Unit = remember(item.stableId, callbacks) {
        { mediaList, tappedIndex, sourceMsg ->
            callbacks.onOpenMediaViewer(mediaList, tappedIndex, sourceMsg, item.formattedTime, item.groupedMediaItems != null)
        }
    }
    val onCopyCode = callbacks.onCopyCode
    val onJumpToQuotedMessage = callbacks.onJumpToQuotedMessage
    val onSwipeReply: () -> Unit = remember(item.message, callbacks) { { callbacks.onSwipeReply(item.message) } }
    val latestOnSwipeReply by rememberUpdatedState(onSwipeReply)
    val onDoubleTapHeart: () -> Unit = remember(item.message, callbacks) { { callbacks.onDoubleTapHeart(item.message) } }
    val onReactionChipClick: (String) -> Unit = remember(item.message, callbacks) {
        { emoji -> callbacks.onReactionChipClick(item.message, emoji) }
    }
    val bubbleBoundsRef = remember(item.stableId) { arrayOfNulls<Rect>(1) }
    val onLongPressActions: () -> Unit = remember(item.message, callbacks) {
        { callbacks.onLongPressActions(item.message, bubbleBoundsRef[0]) }
    }
    val onRetryFailed: () -> Unit = remember(item.message.id, callbacks) { { callbacks.onRetryFailed(item.message.id) } }
    val onJoinGameInvite = callbacks.onJoinGameInvite
    val onShareTruthDareLeaderboardFlex = callbacks.onShareTruthDareLeaderboardFlex

    val chatColors = MorganThemeDefaults.chatColors
    val density = LocalDensity.current
    val scope = rowScope
    var dragOffsetPx by remember(item.stableId) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var dragReleaseJob by remember(item.stableId) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var hapticTriggered by remember(item.stableId) { mutableStateOf(false) }

    // One-shot silky bubble entrance strictly for freshly sent own messages:
    // latched so flipping isSendingLocal -> false mid-flight never snaps, and Animatable.value
    // is read ONLY inside Modifier.graphicsLayer (zero per-frame bubble recomposition!).
    val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
    val latestOnSendEntranceFinished by rememberUpdatedState(onSendEntranceFinished)
    val shouldRunSendEntrance = remember(item.stableId) { shouldAnimateSendEntrance && !reducedMotion }
    var isSendEntranceActive by remember(item.stableId) { mutableStateOf(shouldRunSendEntrance) }
    val sendEnterAnim = if (shouldRunSendEntrance) {
        val anim = remember(item.stableId) { Animatable(0f) }
        LaunchedEffect(item.stableId) {
            try {
                if (anim.value < 1f) {
                    anim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 240,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    )
                }
            } finally {
                isSendEntranceActive = false
                latestOnSendEntranceFinished(item.stableId)
            }
        }
        anim
    } else {
        null
    }
    val startTranslationPx = remember(density, shouldRunSendEntrance) {
        if (shouldRunSendEntrance) with(density) { 26.dp.toPx() } else 0f
    }

    // Double-tap heart burst trigger (runs strictly in GPU graphicsLayer inside FloatingHeartBurst)
    var heartBurstCount by remember(message.id) { mutableIntStateOf(0) }
    val latestOnDoubleTapHeart by rememberUpdatedState(onDoubleTapHeart)
    val latestOnLongPressActions by rememberUpdatedState(onLongPressActions)
    val triggerHeartBurst = {
        latestOnDoubleTapHeart()
        heartBurstCount += 1
    }

    // Subtle highlight pulse only when actually jumping to a quoted message (zero animation objects on resting rows)
    val highlightScale = if (isHighlighted) {
        animateFloatAsState(
            targetValue = 1.035f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
            label = "quote_jump_pulse"
        ).value
    } else {
        1f
    }
    val menuSelectionScale = if (isSelectedForMenu) {
        animateFloatAsState(
            targetValue = 1.02f,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
            label = "menu_selection_scale"
        ).value
    } else {
        1f
    }

    val triggerThresholdPx = remember(density) { with(density) { 40.dp.toPx() } }
    val maxSwipePx = remember(density) { with(density) { 58.dp.toPx() } }
    val rearmThresholdPx = remember(density, triggerThresholdPx) {
        (triggerThresholdPx - with(density) { 12.dp.toPx() }).coerceAtLeast(0f)
    }

    // Pre-allocated Instagram-inspired clustered pill corners (zero allocations during scroll)
    val bubbleShape = if (isOwnMessage) {
        when {
            isFirstInGroup && isLastInGroup -> BUBBLE_SHAPE_OWN_SINGLE
            isFirstInGroup -> BUBBLE_SHAPE_OWN_FIRST
            isLastInGroup -> BUBBLE_SHAPE_OWN_LAST
            else -> BUBBLE_SHAPE_OWN_MIDDLE
        }
    } else {
        when {
            isFirstInGroup && isLastInGroup -> BUBBLE_SHAPE_OTHER_SINGLE
            isFirstInGroup -> BUBBLE_SHAPE_OTHER_FIRST
            isLastInGroup -> BUBBLE_SHAPE_OTHER_LAST
            else -> BUBBLE_SHAPE_OTHER_MIDDLE
        }
    }

    val textColor = if (isOwnMessage) chatColors.onOutgoingBubble else chatColors.onIncomingBubble
    val timeColor = if (isOwnMessage) chatColors.outgoingTimestamp else chatColors.incomingTimestamp
    val isDeleted = message.isDeletedEffective
    val latestCanSwipeReply by rememberUpdatedState(
        !isMultiSelectMode && !isDeleted && !(isOwnMessage && (message.isSendingLocal || message.isFailedLocal))
    )
    val resolvedGameInvite = remember(message.id, message.type, message.gameType, message.roomCode, message.roomId, message.metaLabel, message.text, isDeleted, precomputedGameInvite, precomputedLudoCode) {
        if (isDeleted) {
            null
        } else {
            precomputedGameInvite ?: message.resolvedGameInvite() ?: precomputedLudoCode?.let { code ->
                com.example.data.ResolvedGameInvite(
                    gameType = com.example.data.GameInviteCodec.TYPE_LUDO,
                    roomCode = code,
                    roomId = code,
                    hostUid = message.senderId
                )
            }
        }
    }
    val hasTruthDareMarker = !isDeleted &&
        (message.messageType == MessageType.TEXT || message.messageType == MessageType.TD_LEADERBOARD) &&
        com.example.truthdare.TruthDareChallengeCodec.isGameAnnouncement(message.text)
    val parsedTruthDareChoice = remember(message.id, message.text, hasTruthDareMarker) {
        if (hasTruthDareMarker && message.messageType == MessageType.TEXT) {
            com.example.truthdare.TruthDareChallengeCodec.parseChoiceAnnouncement(message.text)
        } else null
    }
    val parsedTruthDareCard = remember(message.id, message.text, hasTruthDareMarker) {
        if (hasTruthDareMarker && message.messageType == MessageType.TEXT) {
            com.example.truthdare.TruthDareChallengeCodec.parseChallengeMessage(message.text)
        } else null
    }
    val parsedTruthDareResult = remember(message.id, message.text, hasTruthDareMarker) {
        if (hasTruthDareMarker && message.messageType == MessageType.TEXT) {
            com.example.truthdare.TruthDareChallengeCodec.parseResultMessage(message.text)
        } else null
    }
    val parsedTruthDareLeaderboard = remember(message.id, message.text, message.type, hasTruthDareMarker) {
        if (hasTruthDareMarker) {
            com.example.truthdare.TruthDareChallengeCodec.parseLeaderboardMessage(message.text)
        } else null
    }

    val resolvedMedia = precomputedResolvedMedia
    val isCompactMediaGrid = !isDeleted && resolvedMedia.isNotEmpty()
    val isCaptionlessMedia = isCompactMediaGrid && (overrideMediaItems != null || message.text.isBlank())

    // Bubbleless large emoji-only messages (1..5 emojis only, no reply/forward/media)
    val emojiOnlyCount = if (isDeleted) 0 else precomputedEmojiOnlyCount
    val isBubblelessEmoji = emojiOnlyCount in 1..5

    val isRichMediaBubble = message.messageType != MessageType.TEXT || isDeleted
    val minWidth = when {
        isCompactMediaGrid -> 184.dp
        message.messageType == MessageType.POLL ||
            message.messageType == MessageType.AUDIO ||
            message.messageType == MessageType.FILE ||
            message.messageType == MessageType.VIDEO -> 244.dp
        message.messageType == MessageType.IMAGE ||
            message.messageType == MessageType.GIF -> 196.dp
        else -> 58.dp
    }

    val needsRowLayer = (isSendEntranceActive && sendEnterAnim != null) || isHighlighted || isSelectedForMenu
    val rowLayerModifier = if (needsRowLayer) {
        Modifier.graphicsLayer {
            val p = if (isSendEntranceActive && sendEnterAnim != null) sendEnterAnim.value else 1f
            val inv = 1f - p
            translationY = startTranslationPx * inv
            val enterS = 0.94f + 0.06f * p
            val combinedScale = enterS * highlightScale * menuSelectionScale
            scaleX = combinedScale
            scaleY = combinedScale
            alpha = if (isSendEntranceActive && sendEnterAnim != null) (p * 1.15f).coerceIn(0f, 1f) else 1f
            transformOrigin = if (isOwnMessage) {
                TransformOrigin(0.92f, 1f)
            } else {
                TransformOrigin(0.08f, 1f)
            }
        }
    } else {
        Modifier
    }

    val isVisuallySelected = isSelectedForMenu || (isMultiSelectMode && isMultiSelected)
    val selectionRowTint = when {
        !isVisuallySelected -> Color.Transparent
        chatColors.isNothing && !chatColors.isNoirDark -> chatColors.displayAccent.copy(alpha = if (isMultiSelectMode) 0.10f else 0.09f)
        chatColors.isNothing -> chatColors.displayAccent.copy(alpha = 0.18f)
        MorganTheme.colors.isDark -> MorganTheme.colors.primary.copy(alpha = 0.18f)
        else -> MorganTheme.colors.primary.copy(alpha = 0.12f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isVisuallySelected) {
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(selectionRowTint)
                } else {
                    Modifier
                }
            )
            .then(
                if (isMultiSelectMode) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            FeedbackManager.playUiTap()
                            onToggleMultiSelect()
                        }
                    )
                } else {
                    Modifier
                }
            )
            .then(rowLayerModifier)
            .pointerInput(item.stableId) {
                val minSystemSlopPx = 8.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestCanSwipeReply) return@awaitEachGesture
                    val pointerId = down.id
                    val effectiveSlop = maxOf(viewConfiguration.touchSlop, minSystemSlopPx)
                    var engagedHorizontal = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                        if (!change.pressed) break
                        if (!latestCanSwipeReply) break
                        if (change.isConsumed && !engagedHorizontal) break

                        val dx = change.position.x - change.previousPosition.x

                        if (!engagedHorizontal) {
                            val totalDx = change.position.x - down.position.x
                            val totalDy = change.position.y - down.position.y
                            val absDx = kotlin.math.abs(totalDx)
                            val absDy = kotlin.math.abs(totalDy)
                            // Yield immediately to LazyColumn on gentle/vertical, curved-thumb, or leftward drags (zero consume!).
                            if (absDy >= effectiveSlop * 0.4f && absDy >= absDx * 0.65f) {
                                return@awaitEachGesture
                            }
                            if (totalDx <= -effectiveSlop) {
                                return@awaitEachGesture
                            }
                            if (totalDx > effectiveSlop * 1.5f && absDy < effectiveSlop * 0.65f && totalDx > absDy * 2.4f) {
                                engagedHorizontal = true
                                dragReleaseJob?.cancel()
                                change.consume()
                                val resistance = if (dragOffsetPx > triggerThresholdPx) 0.35f else 0.55f
                                val next = (dragOffsetPx + totalDx * resistance).coerceIn(0f, maxSwipePx)
                                dragOffsetPx = next
                                if (next >= triggerThresholdPx && !hapticTriggered) {
                                    hapticTriggered = true
                                    FeedbackManager.dispatchUi(
                                        com.example.data.feedback.FeedbackEventKind.UI_SWIPE_THRESHOLD,
                                        id = "swipe_${message.id}"
                                    )
                                }
                            }
                        } else {
                            change.consume()
                            val resistance = if (dragOffsetPx > triggerThresholdPx) 0.35f else 0.55f
                            val next = (dragOffsetPx + dx * resistance).coerceIn(0f, maxSwipePx)
                            dragOffsetPx = next
                            if (next >= triggerThresholdPx && !hapticTriggered) {
                                hapticTriggered = true
                                FeedbackManager.dispatchUi(
                                    com.example.data.feedback.FeedbackEventKind.UI_SWIPE_THRESHOLD,
                                    id = "swipe_${message.id}"
                                )
                            } else if (next < rearmThresholdPx && hapticTriggered) {
                                hapticTriggered = false
                            }
                        }
                    }

                    if (engagedHorizontal) {
                        val startOffset = dragOffsetPx
                        val reached = startOffset >= triggerThresholdPx && latestCanSwipeReply
                        hapticTriggered = false
                        dragReleaseJob?.cancel()
                        dragReleaseJob = scope.launch {
                            androidx.compose.animation.core.animate(
                                initialValue = startOffset,
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f)
                            ) { value, _ ->
                                dragOffsetPx = value
                            }
                        }
                        if (reached) latestOnSwipeReply()
                    }
                }
            }
    ) {
        // Circular Swipe-to-Reply Indicator — mounted strictly while actively swiping (0 idle nodes per row)
        if (dragOffsetPx > 1f) {
            val swipeProgress = (dragOffsetPx / triggerThresholdPx).coerceIn(0f, 1f)
            val indicatorScale = 0.62f + 0.38f * swipeProgress
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(34.dp)
                    .graphicsLayer {
                        scaleX = indicatorScale
                        scaleY = indicatorScale
                        alpha = if (swipeProgress > 0.06f) swipeProgress else 0f
                    }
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
                .graphicsLayer { translationX = dragOffsetPx },
            horizontalArrangement = if (isOwnMessage) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            // Strictly hide avatars next to 1-on-1 incoming bubbles; show compact 26dp avatar ONLY on last bubble of group clusters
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
                horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start,
                modifier = Modifier.onGloballyPositioned { coords ->
                    bubbleBoundsRef[0] = coords.boundsInRoot()
                }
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
                        color = groupSenderColor(message.senderId, MorganTheme.colors.isDark),
                        modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
                    )
                }

                if (resolvedGameInvite != null) {
                    // Interactive 1-Tap Join Game Invite Card across Ludo, Chess, Snakes & Ladders, and Dots & Boxes
                    StandaloneGameInviteCard(
                        invite = resolvedGameInvite,
                        currentUserId = currentUserId,
                        message = message,
                        precomputedTime = precomputedTime,
                        isOwnMessage = isOwnMessage,
                        receiptStatus = receiptStatus,
                        onJoinRoom = { onComplete -> onJoinGameInvite(resolvedGameInvite, onComplete) },
                        onLongPress = onLongPressActions,
                        onRetryFailed = onRetryFailed,
                        modifier = Modifier
                            .alpha(if (isOwnMessage && message.isSendingLocal) 0.84f else 1f)
                            .then(
                                if (isSelectedForMenu) {
                                    Modifier.border(
                                        1.5.dp,
                                        if (chatColors.isNothing && !chatColors.isNoirDark) {
                                            com.example.ui.theme.NothingLightTokens.hairlineStrong
                                        } else {
                                            chatColors.displayAccent
                                        },
                                        RoundedCornerShape(18.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("message_bubble_${message.id}")
                    )
                } else if (parsedTruthDareChoice != null) {
                    Column(
                        horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start,
                        modifier = Modifier.alpha(if (isOwnMessage && message.isSendingLocal) 0.84f else 1f)
                    ) {
                        com.example.truthdare.TruthDareChoiceChatPill(
                            parsed = parsedTruthDareChoice,
                            onLongPress = onLongPressActions,
                            modifier = Modifier.testTag("message_bubble_${message.id}")
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        MessageMetaStamp(
                            message = message,
                            precomputedTime = precomputedTime,
                            isOwnMessage = isOwnMessage,
                            receiptStatus = receiptStatus,
                            timeColor = chatColors.incomingTimestamp,
                            isStandalone = true,
                            onRetryFailed = onRetryFailed,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else if (parsedTruthDareCard != null) {
                    // Styled standalone Truth & Dare Challenge Card (text + playable VN!) inside the message stream
                    Column(
                        horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start,
                        modifier = Modifier.alpha(if (isOwnMessage && message.isSendingLocal) 0.84f else 1f)
                    ) {
                        com.example.truthdare.TruthDareChallengeChatCard(
                            messageId = message.id,
                            parsed = parsedTruthDareCard,
                            audioState = audioState,
                            onToggleAudioPlay = onToggleAudioPlay,
                            onLongPress = onLongPressActions,
                            modifier = Modifier.testTag("message_bubble_${message.id}")
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        MessageMetaStamp(
                            message = message,
                            precomputedTime = precomputedTime,
                            isOwnMessage = isOwnMessage,
                            receiptStatus = receiptStatus,
                            timeColor = chatColors.incomingTimestamp,
                            isStandalone = true,
                            onRetryFailed = onRetryFailed,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else if (parsedTruthDareResult != null) {
                    // Compact styled Truth & Dare Round Result milestone card in the chat timeline
                    Column(
                        horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start,
                        modifier = Modifier.alpha(if (isOwnMessage && message.isSendingLocal) 0.84f else 1f)
                    ) {
                        com.example.truthdare.TruthDareResultChatPill(
                            parsed = parsedTruthDareResult,
                            onLongPress = onLongPressActions,
                            modifier = Modifier.testTag("message_bubble_${message.id}")
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        MessageMetaStamp(
                            message = message,
                            precomputedTime = precomputedTime,
                            isOwnMessage = isOwnMessage,
                            receiptStatus = receiptStatus,
                            timeColor = chatColors.incomingTimestamp,
                            isStandalone = true,
                            onRetryFailed = onRetryFailed,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else if (parsedTruthDareLeaderboard != null) {
                    // Permanent Saved Truth & Dare Final Leaderboard Card (`type = "td_leaderboard"`)
                    Column(
                        horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start,
                        modifier = Modifier.alpha(if (isOwnMessage && message.isSendingLocal) 0.84f else 1f)
                    ) {
                        com.example.truthdare.TruthDareLeaderboardChatCard(
                            parsed = parsedTruthDareLeaderboard,
                            onShareFlexCard = { onShareTruthDareLeaderboardFlex(parsedTruthDareLeaderboard) },
                            onLongPress = onLongPressActions,
                            modifier = Modifier.testTag("message_bubble_${message.id}")
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        MessageMetaStamp(
                            message = message,
                            precomputedTime = precomputedTime,
                            isOwnMessage = isOwnMessage,
                            receiptStatus = receiptStatus,
                            timeColor = chatColors.incomingTimestamp,
                            isStandalone = true,
                            onRetryFailed = onRetryFailed,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else if (isBubblelessEmoji) {
                    // Large bubbleless floating emoji-only message (1-3 -> 34.sp, 4-5 -> 28.sp)
                    Box(contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start,
                            modifier = Modifier
                                .alpha(if (isOwnMessage && message.isSendingLocal) 0.84f else 1f)
                                .then(
                                    if (isSelectedForMenu) {
                                        Modifier.border(
                                            1.5.dp,
                                            if (chatColors.isNothing && !chatColors.isNoirDark) {
                                                com.example.ui.theme.NothingLightTokens.hairlineStrong
                                            } else {
                                                chatColors.displayAccent
                                            },
                                            RoundedCornerShape(16.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        if (isMultiSelectMode) {
                                            FeedbackManager.playUiTap()
                                            onToggleMultiSelect()
                                        }
                                    },
                                    onDoubleClick = { if (!isMultiSelectMode) triggerHeartBurst() },
                                    onLongClick = { if (!isMultiSelectMode) latestOnLongPressActions() }
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("message_bubble_${message.id}")
                        ) {
                            Text(
                                text = message.text.trim(),
                                fontSize = if (emojiOnlyCount <= 3) 34.sp else 28.sp,
                                lineHeight = if (emojiOnlyCount <= 3) 40.sp else 34.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Surface(
                                shape = CircleShape,
                                color = chatColors.datePillBg.copy(alpha = 0.72f)
                            ) {
                                MessageMetaStamp(
                                    message = message,
                                    precomputedTime = precomputedTime,
                                    isOwnMessage = isOwnMessage,
                                    receiptStatus = receiptStatus,
                                    timeColor = chatColors.datePillText,
                                    isStandalone = true,
                                    onRetryFailed = onRetryFailed,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        FloatingHeartBurst(
                            burstTrigger = heartBurstCount,
                            fontSizeSp = 32f
                        )
                    }
                } else {
                    val hasNestedReply = message.replyTo != null && !isDeleted
                    val isRemoteGif = !isDeleted &&
                        message.messageType == MessageType.GIF &&
                        (message.mediaUrl.orEmpty().startsWith("http://") || message.mediaUrl.orEmpty().startsWith("https://"))
                    val isFramelessGif = isRemoteGif && !hasNestedReply

                    val bubbleBgModifier = when {
                        isFramelessGif -> Modifier
                        isCaptionlessMedia && chatColors.isMidnightCarnival -> Modifier
                            .background(Color(0xFF0E1A26), shape = bubbleShape)
                            .border(1.dp, Color(0x28FFFFFF), bubbleShape)
                        isOwnMessage -> Modifier
                            .background(chatColors.outgoingBubbleBrush, shape = bubbleShape)
                            .border(
                                width = 0.6.dp,
                                color = if (chatColors.isNothing && !chatColors.isNoirDark) {
                                    Color(0xFF28282E)
                                } else {
                                    Color.White.copy(alpha = 0.16f)
                                },
                                shape = bubbleShape
                            )
                        chatColors.isMidnightCarnival -> Modifier
                            .background(Color(0xFF132538).copy(alpha = 0.92f), shape = bubbleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.13f), bubbleShape)
                        chatColors.isNoirDark -> Modifier
                            .background(chatColors.incomingBubble.copy(alpha = 0.94f), shape = bubbleShape)
                            .border(1.dp, chatColors.hairlineBorder, bubbleShape)
                        chatColors.isNothing -> Modifier
                            .background(chatColors.incomingBubble, shape = bubbleShape)
                            .border(0.8.dp, chatColors.hairlineBorder.copy(alpha = 0.72f), bubbleShape)
                        else -> Modifier
                            .background(chatColors.incomingBubble, shape = bubbleShape)
                            .border(0.75.dp, chatColors.hairlineBorder.copy(alpha = 0.45f), bubbleShape)
                    }

                    val highlightBorderModifier = when {
                        isOwnMessage && message.isFailedLocal -> Modifier.border(1.dp, MaterialTheme.colorScheme.error, bubbleShape)
                        isSelectedForMenu -> Modifier.border(
                            1.5.dp,
                            if (chatColors.isNothing && !chatColors.isNoirDark) {
                                com.example.ui.theme.NothingLightTokens.hairlineStrong
                            } else {
                                chatColors.displayAccent
                            },
                            if (isFramelessGif) BUBBLE_SHAPE_FRAMELESS_GIF else bubbleShape
                        )
                        isHighlighted -> Modifier.border(1.5.dp, MorganTheme.colors.primary, bubbleShape)
                        else -> Modifier
                    }

                    val isCompactReplyBubble = hasNestedReply &&
                        !isDeleted &&
                        message.messageType == MessageType.TEXT &&
                        !isCompactMediaGrid
                    val isShortInlineReplyText = isCompactReplyBubble &&
                        message.text.length <= 22 &&
                        !message.text.contains('\n') &&
                        !message.text.contains("```")
                    val useInlineMeta = !isDeleted &&
                        !hasNestedReply &&
                        !message.forwarded &&
                        message.messageType == MessageType.TEXT &&
                        canRenderInlineTimestamp(message.text)
                    val effectiveMinWidth = when {
                        isCompactReplyBubble -> 128.dp
                        isRemoteGif -> 228.dp
                        else -> minWidth
                    }
                    val effectiveMaxWidth = when {
                        isCompactReplyBubble -> 276.dp
                        isFramelessGif -> 228.dp
                        else -> 306.dp
                    }

                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = effectiveMinWidth, max = effectiveMaxWidth)
                                .then(
                                    if (!isRichMediaBubble && !isCompactReplyBubble) Modifier.defaultMinSize(minHeight = 40.dp) else Modifier
                                )
                                .then(
                                    if (isOwnMessage && message.isSendingLocal) Modifier.alpha(0.84f) else Modifier
                                )
                                .then(
                                    if (isFramelessGif) Modifier.clip(BUBBLE_SHAPE_FRAMELESS_GIF)
                                    else if (isRichMediaBubble || isCompactMediaGrid) Modifier.clip(bubbleShape)
                                    else Modifier
                                )
                                .then(bubbleBgModifier)
                                .then(highlightBorderModifier)
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        if (isMultiSelectMode) {
                                            FeedbackManager.playUiTap()
                                            onToggleMultiSelect()
                                        }
                                    },
                                    onDoubleClick = { if (!isMultiSelectMode && !isDeleted) triggerHeartBurst() },
                                    onLongClick = { if (!isMultiSelectMode) latestOnLongPressActions() }
                                )
                                .testTag("message_bubble_${message.id}"),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (useInlineMeta) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
                                ) {
                                    InlineChatTextWithMeta(
                                        text = message.text,
                                        isOwnMessage = isOwnMessage,
                                        textColor = textColor,
                                        metaContent = {
                                            MessageMetaStamp(
                                                message = message,
                                                precomputedTime = precomputedTime,
                                                isOwnMessage = isOwnMessage,
                                                receiptStatus = receiptStatus,
                                                timeColor = timeColor,
                                                onRetryFailed = onRetryFailed
                                            )
                                        }
                                    )
                                }
                            } else {
                                val compactMediaWidth = if (resolvedMedia.size == 1) 236.dp else 252.dp
                                val usesOverlayFooter = isCaptionlessMedia || isRemoteGif
                                Column(
                                    modifier = Modifier
                                        .then(
                                            when {
                                                isCompactMediaGrid -> Modifier.width(compactMediaWidth)
                                                isFramelessGif -> Modifier.width(228.dp)
                                                isCompactReplyBubble -> Modifier.width(IntrinsicSize.Max)
                                                else -> Modifier
                                            }
                                        )
                                        .padding(
                                            horizontal = when {
                                                isFramelessGif -> 0.dp
                                                isCaptionlessMedia && !hasNestedReply -> 2.dp
                                                isCompactMediaGrid && !hasNestedReply -> 3.dp
                                                isCompactReplyBubble -> 10.dp
                                                isRichMediaBubble -> 10.dp
                                                else -> 13.dp
                                            },
                                            vertical = when {
                                                isFramelessGif -> 0.dp
                                                isCaptionlessMedia && !hasNestedReply -> 2.dp
                                                isCompactMediaGrid && !hasNestedReply -> 3.dp
                                                isCompactReplyBubble -> 7.dp
                                                isRichMediaBubble -> 9.dp
                                                else -> 10.dp
                                            }
                                        )
                                ) {
                                    if (message.forwarded && !isDeleted) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(
                                                start = if (isCompactMediaGrid) 7.dp else 0.dp,
                                                top = if (isCompactMediaGrid) 3.dp else 0.dp,
                                                bottom = 3.dp
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Forward,
                                                contentDescription = null,
                                                tint = timeColor.copy(alpha = 0.85f),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "Forwarded",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.5.sp,
                                                    fontStyle = FontStyle.Italic,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = timeColor.copy(alpha = 0.85f)
                                            )
                                        }
                                    }

                                    val replyTarget = message.replyTo
                                    if (!isDeleted && replyTarget != null) {
                                        NestedQuotedReplyBlock(
                                            reply = replyTarget,
                                            isOwnMessage = isOwnMessage,
                                            currentUserId = currentUserId,
                                            bubbleTextColor = textColor,
                                            onClick = { onJumpToQuotedMessage(replyTarget.messageId) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 5.dp)
                                        )
                                    }

                                    if (isDeleted) {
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
                                                text = message.deletedDisplayText(),
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontSize = 13.5.sp,
                                                    fontStyle = FontStyle.Italic
                                                ),
                                                color = timeColor
                                            )
                                        }
                                    } else if (isCompactMediaGrid) {
                                        WhatsAppMediaGrid(
                                            items = resolvedMedia,
                                            onItemClick = { index ->
                                                if (isMultiSelectMode) {
                                                    FeedbackManager.playUiTap()
                                                    onToggleMultiSelect()
                                                } else {
                                                    onOpenMediaViewer(resolvedMedia, index, message)
                                                }
                                            },
                                            onItemLongClick = {
                                                if (!isMultiSelectMode) latestOnLongPressActions()
                                            },
                                            onItemDoubleClick = {
                                                if (!isMultiSelectMode && !isDeleted) triggerHeartBurst()
                                            },
                                            overlayFooter = if (isCaptionlessMedia) {
                                                {
                                                    MessageMetaStamp(
                                                        message = message,
                                                        precomputedTime = precomputedTime,
                                                        isOwnMessage = isOwnMessage,
                                                        receiptStatus = receiptStatus,
                                                        timeColor = Color.White,
                                                        onRetryFailed = onRetryFailed
                                                    )
                                                }
                                            } else {
                                                null
                                            }
                                        )
                                        if (!isCaptionlessMedia) {
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                                                MarkdownMessageContent(
                                                    text = message.text,
                                                    isOwnMessage = isOwnMessage,
                                                    textColor = textColor,
                                                    onCopyCode = onCopyCode
                                                )
                                            }
                                        }
                                    } else {
                                        when (message.messageType) {
                                            MessageType.TEXT -> {
                                                if (isShortInlineReplyText) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.Bottom
                                                    ) {
                                                        Box(modifier = Modifier.padding(end = 8.dp)) {
                                                            MarkdownMessageContent(
                                                                text = message.text,
                                                                isOwnMessage = isOwnMessage,
                                                                textColor = textColor,
                                                                onCopyCode = onCopyCode
                                                            )
                                                        }
                                                        MessageMetaStamp(
                                                            message = message,
                                                            precomputedTime = precomputedTime,
                                                            isOwnMessage = isOwnMessage,
                                                            receiptStatus = receiptStatus,
                                                            timeColor = timeColor,
                                                            onRetryFailed = onRetryFailed
                                                        )
                                                    }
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
                                                        onToggleVote = onTogglePollVote,
                                                        onViewVotes = { onViewPollVotes(poll) }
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
                                                    textColor = textColor,
                                                    overlayFooter = if (isRemoteGif) {
                                                        {
                                                            MessageMetaStamp(
                                                                message = message,
                                                                precomputedTime = precomputedTime,
                                                                isOwnMessage = isOwnMessage,
                                                                receiptStatus = receiptStatus,
                                                                timeColor = Color.White,
                                                                onRetryFailed = onRetryFailed
                                                            )
                                                        }
                                                    } else {
                                                        null
                                                    }
                                                )
                                            }
                                            MessageType.SYSTEM -> {
                                                Text(
                                                    text = message.text.ifBlank { "System update" },
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.SansSerif,
                                                        fontStyle = FontStyle.Italic
                                                    ),
                                                    color = timeColor
                                                )
                                            }
                                            MessageType.TD_LEADERBOARD -> {
                                                Text(
                                                    text = "🏆 Truth & Dare Leaderboard",
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = textColor
                                                )
                                            }
                                            MessageType.GAME_INVITE -> {
                                                Text(
                                                    text = message.text.ifBlank { "Game Room Invite" },
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = textColor
                                                )
                                            }
                                            MessageType.VIDEO_NOTE -> {
                                                val isVnExpanded = expandedVideoNoteId == message.id
                                                val isVnFailed = videoNoteFailed || message.isFailedLocal
                                                com.example.video.VideoNoteBubble(
                                                    message = message,
                                                    isMine = isOwnMessage,
                                                    isDecoderAllowed = allowVideoNoteDecoder || isVnExpanded,
                                                    isExpanded = isVnExpanded,
                                                    uploadProgress = videoNoteProgress,
                                                    uploadFailed = isVnFailed,
                                                    onToggleExpand = {
                                                        val next = if (isVnExpanded) null else message.id
                                                        com.example.video.VideoNotePlayerPool.setExpandedMessage(next)
                                                    },
                                                    onRetryUpload = {
                                                        if (videoNoteFailed && !message.isFailedLocal) {
                                                            callbacks.onRetryVideoNote(message.id)
                                                        } else {
                                                            onRetryFailed()
                                                        }
                                                    },
                                                    onLongPress = { onLongPressActions() },
                                                    timestampContent = {
                                                        MessageMetaStamp(
                                                            message = message,
                                                            precomputedTime = precomputedTime,
                                                            isOwnMessage = isOwnMessage,
                                                            receiptStatus = receiptStatus,
                                                            timeColor = timeColor,
                                                            onRetryFailed = onRetryFailed
                                                        )
                                                    }
                                                )
                                            }
                                            MessageType.CALL_EVENT -> {
                                                com.example.video.CallEventBubble(
                                                    message = message,
                                                    isMine = isOwnMessage,
                                                    onCallBack = { isVideo -> callbacks.onStartCallBack(isVideo) }
                                                )
                                            }
                                            MessageType.VAULT_RECORDING -> {
                                                com.example.ui.components.ChatRecordingBubble(
                                                    message = message,
                                                    isOutgoing = isOwnMessage
                                                )
                                            }
                                        }
                                    }

                                    if (!usesOverlayFooter && !isShortInlineReplyText) {
                                        Spacer(modifier = Modifier.height(if (hasNestedReply) 2.dp else 3.dp))

                                        MessageMetaStamp(
                                            message = message,
                                            precomputedTime = precomputedTime,
                                            isOwnMessage = isOwnMessage,
                                            receiptStatus = receiptStatus,
                                            timeColor = timeColor,
                                            onRetryFailed = onRetryFailed,
                                            modifier = Modifier
                                                .align(Alignment.End)
                                                .padding(
                                                    end = if (isCompactMediaGrid) 7.dp else 0.dp,
                                                    bottom = if (isCompactMediaGrid) 3.dp else 0.dp
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        FloatingHeartBurst(
                            burstTrigger = heartBurstCount,
                            fontSizeSp = 30f
                        )
                    }
                }

                // Overlapping Frosted Capsule Reaction Pills with GPU-deferred spring pop entrance
                if (message.reactions.isNotEmpty() && !isDeleted) {
                    val capsuleCutoutColor = chatColors.chatFeedCanvas
                    val capsuleSurfaceColor = when {
                        chatColors.isMidnightCarnival -> Color(0xFF142A38)
                        chatColors.isNothing && !chatColors.isNoirDark -> com.example.ui.theme.NothingLightTokens.surfaceCard
                        else -> MorganTheme.colors.surfaceElevated
                    }
                    val activeReactionTint = if (chatColors.isMidnightCarnival) {
                        Color(0xFF34D399)
                    } else {
                        chatColors.displayAccent
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .offset(y = (-9).dp)
                            .zIndex(2f)
                            .padding(start = 8.dp, end = 8.dp)
                            .testTag("message_reactions_${message.id}")
                    ) {
                        message.reactions.entries.forEach { (emoji, uids) ->
                            val reactedByMe = currentUserId in uids
                            Surface(
                                shape = CircleShape,
                                color = capsuleSurfaceColor,
                                border = BorderStroke(
                                    width = 1.25.dp,
                                    color = capsuleCutoutColor
                                ),
                                shadowElevation = 0.dp,
                                modifier = Modifier
                                    .morganBounceClick(
                                        pressedScale = 0.90f,
                                        haptic = true,
                                        onClick = { onReactionChipClick(emoji) }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .then(
                                            if (reactedByMe) {
                                                Modifier.background(activeReactionTint.copy(alpha = 0.18f))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(text = emoji, fontSize = 12.5.sp)
                                    if (uids.size > 1) {
                                        Text(
                                            text = uids.size.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (reactedByMe) {
                                                activeReactionTint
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
        if (isMultiSelectMode) {
            val checkAlpha by animateFloatAsState(
                targetValue = if (isMultiSelected) 1f else 0.72f,
                animationSpec = tween(120),
                label = "multiselect_check_alpha"
            )
            val checkScale by animateFloatAsState(
                targetValue = if (isMultiSelected) 1f else 0.88f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
                label = "multiselect_check_scale"
            )
            val badgeAccent = if (chatColors.isNothing && !chatColors.isNoirDark) {
                com.example.ui.theme.NothingLightTokens.signalAccent
            } else {
                chatColors.displayAccent
            }
            val badgeBorder = if (isMultiSelected) {
                badgeAccent
            } else if (chatColors.isNoirDark || MorganTheme.colors.isDark) {
                Color.White.copy(alpha = 0.42f)
            } else {
                Color(0xFF111113).copy(alpha = 0.28f)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(22.dp)
                    .graphicsLayer {
                        alpha = checkAlpha
                        scaleX = checkScale
                        scaleY = checkScale
                    }
                    .clip(CircleShape)
                    .background(if (isMultiSelected) badgeAccent else Color.Transparent)
                    .border(1.5.dp, badgeBorder, CircleShape)
                    .testTag("message_multiselect_check_${message.id}"),
                contentAlignment = Alignment.Center
            ) {
                if (isMultiSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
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
    precomputedTime: String? = null,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (message.isEditedEffective && !message.isDeletedEffective) {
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
            text = precomputedTime ?: ChatSchemaConstants.formatMessageTime(message.createdAt),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.sp
            ).withTabularDigits(),
            color = timeColor.copy(alpha = if (isOwnMessage && !isStandalone) 0.76f else 0.82f),
            maxLines = 1,
            softWrap = false
        )
        // Strictly render pending clock (🕒), retry, single tick (✓), and double tick (✓✓)
        // ONLY on outgoing messages (`isOwnMessage == true`). Received messages render only the timestamp.
        // Outgoing status icons share a fixed 16.dp slot so 🕒 -> ✓ -> ✓✓ never shifts bubble width.
        if (isOwnMessage) {
            when {
                message.isFailedLocal -> {
                    Surface(
                        onClick = onRetryFailed,
                        shape = CircleShape,
                        color = MorganTheme.colors.danger,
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
                                tint = MorganTheme.colors.onPrimary,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MorganTheme.colors.onPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                !message.isDeletedEffective -> {
                    val isPendingStatus = message.isSendingLocal || receiptStatus == MessageDeliveryStatus.SENDING
                    Box(
                        modifier = Modifier.widthIn(min = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isPendingStatus) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = "Sending",
                                tint = timeColor.copy(alpha = 0.64f),
                                modifier = Modifier.size(11.dp)
                            )
                        } else {
                            val colors = MorganTheme.colors
                            val sentTickColor = when {
                                isStandalone -> colors.textSecondary.copy(alpha = 0.58f)
                                chatColors.isMidnightCarnival -> chatColors.outgoingTimestamp.copy(alpha = 0.58f)
                                else -> chatColors.onOutgoingBubble.copy(alpha = 0.58f)
                            }
                            val deliveredTickColor = when {
                                isStandalone -> colors.textSecondary.copy(alpha = 0.72f)
                                chatColors.isMidnightCarnival -> chatColors.outgoingTimestamp.copy(alpha = 0.72f)
                                else -> chatColors.onOutgoingBubble.copy(alpha = 0.72f)
                            }
                            val seenTickColor = if (isStandalone) {
                                if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0057D9)
                            } else {
                                chatColors.outgoingReadTick
                            }
                            if (receiptStatus == MessageDeliveryStatus.SEEN) {
                                val isTickBright = (
                                    0.299f * seenTickColor.red +
                                        0.587f * seenTickColor.green +
                                        0.114f * seenTickColor.blue
                                    ) > 0.45f
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (isTickBright) Color.Black.copy(alpha = 0.22f)
                                            else Color.White.copy(alpha = 0.72f)
                                        )
                                        .padding(horizontal = 2.5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = "Seen",
                                        tint = seenTickColor,
                                        modifier = Modifier.size(15.5.dp)
                                    )
                                }
                            } else {
                                val (tickIcon, tickTint, tickDesc) = if (receiptStatus == MessageDeliveryStatus.DELIVERED) {
                                    Triple(Icons.Rounded.DoneAll, deliveredTickColor, "Delivered")
                                } else {
                                    Triple(Icons.Rounded.Done, sentTickColor, "Sent")
                                }
                                Icon(
                                    imageVector = tickIcon,
                                    contentDescription = tickDesc,
                                    tint = tickTint,
                                    modifier = Modifier.size(14.5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Instagram-style quoted reply block rendered above the main reply bubble:
 * micro-label ("You replied" / "Replied to you") + muted translucent preview pill
 * Cohesive Quoted Reply Block nested directly inside the top of the message bubble:
 * translucent tonal surface + crisp 3.dp vertical left accent bar + sender label + 1-2 line preview.
 */
@Composable
private fun NestedQuotedReplyBlock(
    reply: ReplyPreview,
    isOwnMessage: Boolean,
    currentUserId: String,
    bubbleTextColor: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val colors = MorganTheme.colors
    val senderLabel = when {
        reply.senderId == currentUserId -> "You"
        reply.senderName.isNotBlank() -> reply.senderName
        else -> "Replied"
    }
    val containerColor = when {
        isOwnMessage -> bubbleTextColor.copy(alpha = 0.12f)
        chatColors.isMidnightCarnival -> Color.White.copy(alpha = 0.08f)
        colors.isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.06f)
    }
    val accentBarColor = if (isOwnMessage) {
        bubbleTextColor.copy(alpha = 0.78f)
    } else {
        colors.primary
    }
    val labelColor = if (isOwnMessage) {
        bubbleTextColor.copy(alpha = 0.92f)
    } else {
        colors.primary
    }
    val snippetColor = bubbleTextColor.copy(alpha = 0.78f)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("nested_quoted_reply_${reply.messageId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accentBarColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = senderLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = reply.textSnippet.ifBlank { "Message" },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = chatColors.bubbleFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 15.sp
                    ),
                    color = snippetColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Returns the emoji grapheme count (1..5) if [raw] contains strictly 1 to 5 emojis
 * (with optional spaces) and zero regular text, digits, or punctuation; otherwise 0.
 */
private fun countEmojiOnlyGraphemes(raw: String): Int {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.length > 48) return 0
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(trimmed)
    var start = iterator.first()
    var end = iterator.next()
    var emojiCount = 0
    while (end != BreakIterator.DONE) {
        val cluster = trimmed.substring(start, end)
        if (!cluster.all { it.isWhitespace() }) {
            if (!isEmojiCluster(cluster)) return 0
            emojiCount++
            if (emojiCount > 5) return 0
        }
        start = end
        end = iterator.next()
    }
    return emojiCount
}

private fun isEmojiCluster(cluster: String): Boolean {
    var hasEmojiCore = false
    var i = 0
    while (i < cluster.length) {
        val cp = cluster.codePointAt(i)
        i += Character.charCount(cp)
        val isModifierOrJoiner = cp == 0x200D ||
            cp == 0xFE0F ||
            cp == 0xFE0E ||
            cp == 0x20E3 ||
            cp in 0x1F3FB..0x1F3FF
        if (isModifierOrJoiner) continue
        val isEmojiCp = cp in 0x1F300..0x1FAFF ||
            cp in 0x2600..0x27BF ||
            cp in 0x2300..0x23FF ||
            cp in 0x1F1E6..0x1F1FF ||
            cp == 0x2B50 ||
            cp == 0x2B55 ||
            cp == 0x3030 ||
            cp == 0x303D ||
            cp == 0x3297 ||
            cp == 0x3299 ||
            cp == 0x203C ||
            cp == 0x2049 ||
            cp in 0x2194..0x21AA ||
            cp in 0x2934..0x2935 ||
            cp in 0x2B05..0x2B07
        if (!isEmojiCp) return false
        hasEmojiCore = true
    }
    return hasEmojiCore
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

private const val GAME_INVITE_EXPIRY_MS = 10L * 60L * 1000L

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StandaloneGameInviteCard(
    invite: com.example.data.ResolvedGameInvite,
    currentUserId: String,
    message: ChatMessage,
    precomputedTime: String?,
    isOwnMessage: Boolean,
    receiptStatus: MessageDeliveryStatus,
    onJoinRoom: (onComplete: () -> Unit) -> Unit,
    onLongPress: () -> Unit,
    onRetryFailed: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val roomCode = invite.roomCode
    val roomId = invite.roomId
    val normalizedType = invite.normalizedType
    val isHost = isOwnMessage || (invite.hostUid.isNotBlank() && invite.hostUid == currentUserId)

    val createdAtMs = remember(message.id, message.createdAt, message.serverTimestampMs) {
        message.createdAt?.toDate()?.time ?: message.serverTimestampMs
    }
    val initialCachedEntry = remember(normalizedType, roomCode) {
        com.example.data.RoomStateCache.get(normalizedType, roomCode)
    }
    var isTimeExpired by remember(message.id, createdAtMs) {
        val expiredNow = createdAtMs > 0L && (System.currentTimeMillis() - createdAtMs) > GAME_INVITE_EXPIRY_MS
        if (expiredNow) {
            com.example.data.RoomStateCache.markClosed(normalizedType, roomCode, "EXPIRED")
        }
        mutableStateOf(expiredNow)
    }
    var isRoomExpired by remember(normalizedType, roomCode, initialCachedEntry) {
        mutableStateOf(initialCachedEntry?.isClosedOrEnded == true)
    }
    var isJoining by remember(message.id, roomId) { mutableStateOf(false) }

    // SWR check: never flash closed rooms as OPEN; only hit RTDB when cache entry is missing or stale.
    LaunchedEffect(invite.rtdbRootNode, normalizedType, roomCode, roomId, createdAtMs) {
        if (isTimeExpired) {
            com.example.data.RoomStateCache.markClosed(normalizedType, roomCode, "EXPIRED")
            return@LaunchedEffect
        }
        val latestCached = com.example.data.RoomStateCache.get(normalizedType, roomCode)
        if (latestCached?.isClosedOrEnded == true) {
            isRoomExpired = true
            return@LaunchedEffect
        }
        val normalizedId = roomId.trim().uppercase()
        if (normalizedId.isNotEmpty() && com.example.data.RoomStateCache.shouldRevalidate(latestCached)) {
            val fetched = runCatching {
                val db = FirebaseProvider.getRealtimeDatabase().getOrNull() ?: return@runCatching null
                val snap = db.getReference(invite.rtdbRootNode)
                    .child(normalizedId)
                    .child("meta")
                    .child("status")
                    .get()
                    .await()
                val notFound = !snap.exists()
                val rawStatus = if (notFound) "MISSING" else snap.getValue(String::class.java).orEmpty()
                com.example.data.RoomStateCache.put(
                    gameType = normalizedType,
                    roomCode = roomCode,
                    rawStatus = rawStatus,
                    notFound = notFound
                )
            }.getOrNull()
            if (fetched?.isClosedOrEnded == true) {
                isRoomExpired = true
                return@LaunchedEffect
            }
        }
        if (createdAtMs > 0L) {
            val remainingMs = GAME_INVITE_EXPIRY_MS - (System.currentTimeMillis() - createdAtMs)
            if (remainingMs > 0L) {
                delay(remainingMs)
            }
            com.example.data.RoomStateCache.markClosed(normalizedType, roomCode, "EXPIRED")
            isTimeExpired = true
        }
    }

    val isExpired = isTimeExpired || isRoomExpired
    val triggerJoin: () -> Unit = {
        if (!isExpired && !isJoining) {
            isJoining = true
            onJoinRoom {
                isJoining = false
            }
        }
    }

    val badgeContainerColor = when {
        isExpired -> colors.surfaceElevated
        normalizedType == com.example.data.GameInviteCodec.TYPE_CHESS ->
            if (colors.isDark) Color(0x33E6B866) else Color(0x26C7922E)
        normalizedType == com.example.data.GameInviteCodec.TYPE_SNAKES ->
            if (colors.isDark) Color(0x2E4ADE80) else Color(0x2216A34A)
        normalizedType == com.example.data.GameInviteCodec.TYPE_DOTS ->
            if (colors.isDark) Color(0x2E60A5FA) else Color(0x222563EB)
        normalizedType == com.example.data.GameInviteCodec.TYPE_STRIKE ->
            if (colors.isDark) Color(0x2E4ADE80) else Color(0x2216A34A)
        else -> colors.primaryContainer
    }
    val badgeIconTint = when {
        isExpired -> colors.textSecondary
        normalizedType == com.example.data.GameInviteCodec.TYPE_CHESS ->
            if (colors.isDark) Color(0xFFF3D18E) else Color(0xFF9A6B16)
        normalizedType == com.example.data.GameInviteCodec.TYPE_SNAKES ->
            if (colors.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
        normalizedType == com.example.data.GameInviteCodec.TYPE_DOTS ->
            if (colors.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
        normalizedType == com.example.data.GameInviteCodec.TYPE_STRIKE ->
            if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF15803D)
        else -> colors.primary
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isExpired) colors.hairline else colors.primary.copy(alpha = 0.24f)
        ),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = modifier
            .widthIn(min = 252.dp, max = 286.dp)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { triggerJoin() },
                onLongClick = { onLongPress() }
            )
            .testTag("game_invite_bubble_${normalizedType.lowercase()}_$roomCode")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // 1. Top Row: Game Emblem + Title + Room Code Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(MorganSquircleShape)
                        .background(badgeContainerColor),
                    contentAlignment = Alignment.Center
                ) {
                    when (normalizedType) {
                        com.example.data.GameInviteCodec.TYPE_LUDO -> {
                            LudoTopBarEmblem(hasActiveRoom = false, size = 24.dp)
                        }
                        com.example.data.GameInviteCodec.TYPE_CHESS -> {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Chess",
                                tint = badgeIconTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        com.example.data.GameInviteCodec.TYPE_SNAKES -> {
                            Icon(
                                imageVector = Icons.Rounded.Stairs,
                                contentDescription = "Snakes & Ladders",
                                tint = badgeIconTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        com.example.data.GameInviteCodec.TYPE_STRIKE -> {
                            Icon(
                                imageVector = Icons.Rounded.SportsSoccer,
                                contentDescription = "Strike Pitch",
                                tint = badgeIconTint,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.GridOn,
                                contentDescription = "Dots & Boxes",
                                tint = badgeIconTint,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = invite.cardHeaderTitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.75.sp
                        ),
                        color = if (isExpired) colors.textSecondary else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.85f))
                    ) {
                        Text(
                            text = "Room: $roomCode",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = if (isExpired) colors.textSecondary else colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // 2. Action Row: Join Room (Recipient) / Open Room (Host) / Expired (fixed 42.dp slot to avoid height jump)
            if (isExpired) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("game_invite_expired_$roomCode")
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Expired",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp
                            ),
                            color = colors.textSecondary.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    }
                }
            } else if (isHost) {
                Surface(
                    onClick = triggerJoin,
                    enabled = !isJoining,
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.36f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("game_invite_open_$roomCode")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        if (isJoining) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = if (isJoining) "Opening…" else "Open Room",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                Surface(
                    onClick = triggerJoin,
                    enabled = !isJoining,
                    shape = RoundedCornerShape(12.dp),
                    color = if (isJoining) colors.primary.copy(alpha = 0.78f) else colors.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("game_invite_join_$roomCode")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        if (isJoining) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = if (isJoining) "Joining…" else "Join Room",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.onPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 3. Timestamp & delivery/read ticks cleanly nested inside the bottom-right corner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MessageMetaStamp(
                    message = message,
                    precomputedTime = precomputedTime,
                    isOwnMessage = isOwnMessage,
                    receiptStatus = receiptStatus,
                    timeColor = colors.textSecondary,
                    isStandalone = false,
                    onRetryFailed = { onRetryFailed?.invoke() }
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
            .background(MorganTheme.colors.secondary)
    )
}

private fun formatConversationTypingLabel(
    members: List<TypingMemberInfo>,
    chat: ChatRoom
): String? {
    if (members.isEmpty()) return null
    if (!chat.isGroup) return "typing..."
    fun shortName(m: TypingMemberInfo): String =
        m.name.ifBlank { chat.participantInfo[m.uid]?.displayName.orEmpty() }
            .substringBefore(" ")
            .ifBlank { "Someone" }
    return when (members.size) {
        1 -> "${shortName(members[0])} is typing..."
        2 -> "${shortName(members[0])} and ${shortName(members[1])} are typing..."
        else -> "${shortName(members[0])} and ${members.size - 1} others are typing..."
    }
}

private val GROUP_SENDER_DARK_PALETTE = listOf(
    Color(0xFFE07A5F),
    Color(0xFF81B29A),
    Color(0xFFF2CC8F),
    Color(0xFF93C5FD),
    Color(0xFFC4B5FD),
    Color(0xFFF9A8D4),
    Color(0xFF67E8F9),
    Color(0xFFFDBA74)
)

private val GROUP_SENDER_LIGHT_PALETTE = listOf(
    Color(0xFFB45309),
    Color(0xFF047857),
    Color(0xFF1D4ED8),
    Color(0xFF7C3AED),
    Color(0xFFBE185D),
    Color(0xFF0E7490),
    Color(0xFFC2410C),
    Color(0xFF4338CA)
)

private fun groupSenderColor(senderId: String, isDark: Boolean): Color {
    val palette = if (isDark) GROUP_SENDER_DARK_PALETTE else GROUP_SENDER_LIGHT_PALETTE
    val hash = senderId.hashCode() and 0x7FFFFFFF
    return palette[hash % palette.size]
}

private fun extractTrailingMentionQuery(text: String): String? {
    if (text.isEmpty()) return null
    val atIdx = text.lastIndexOf('@')
    if (atIdx < 0) return null
    if (atIdx > 0 && !text[atIdx - 1].isWhitespace()) return null
    val token = text.substring(atIdx + 1)
    if (token.any { it.isWhitespace() }) return null
    return token
}

private fun replaceTrailingMention(text: String, handle: String): String {
    val atIdx = text.lastIndexOf('@')
    if (atIdx < 0) return "$text@$handle "
    val prefix = text.substring(0, atIdx)
    return "$prefix@$handle "
}

@Composable
private fun IncomingTypingBubble(
    groupTypingLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    if (MorganTheme.colors.isNothing) {
        val tokens = com.example.ui.theme.nothingTokensFor(MorganTheme.colors.isDark)
        Column(
            modifier = modifier
                .fillMaxWidth()
                .testTag("typing_indicator_bubble"),
            horizontalAlignment = Alignment.Start
        ) {
            if (!groupTypingLabel.isNullOrBlank()) {
                Text(
                    text = groupTypingLabel.uppercase(),
                    style = com.example.ui.theme.NothingTextStyles.MonoPill,
                    color = tokens.nothingRed,
                    modifier = Modifier.padding(start = 6.dp, bottom = 3.dp)
                )
            }
            com.example.ui.components.NothingTypingWaveBubble(
                tokens = tokens,
                modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 2.dp)
            )
        }
        return
    }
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
    val dotBaseColor = MorganTheme.colors.textSecondary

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
                    fontWeight = FontWeight.Medium,
                    fontStyle = FontStyle.Italic
                ),
                color = MorganTheme.colors.secondary,
                modifier = Modifier.padding(start = 8.dp, bottom = 3.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 2.dp)
        ) {
            listOf(d0, d1, d2).forEach { progress ->
                Box(
                    modifier = Modifier
                        .offset(y = (-3.5f * progress).dp)
                        .size(5.5.dp)
                        .clip(CircleShape)
                        .background(dotBaseColor.copy(alpha = 0.42f + 0.58f * progress))
                )
            }
        }
    }
}

@Composable
private fun LiveLastSeenText(
    lastSeenMs: Long,
    isActive: Boolean,
    color: Color
) {
    var clockTickMs by remember(lastSeenMs) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastSeenMs, isActive) {
        if (!isActive) return@LaunchedEffect
        clockTickMs = System.currentTimeMillis()
        while (true) {
            delay(30_000L)
            clockTickMs = System.currentTimeMillis()
        }
    }
    Text(
        text = formatRelativeLastSeen(lastSeenMs, nowMs = clockTickMs),
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.sp
        ),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

private fun formatRelativeLastSeen(
    lastSeenMs: Long,
    nowMs: Long = System.currentTimeMillis()
): String {
    val diffMs = (nowMs - lastSeenMs).coerceAtLeast(0L)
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
    val colors = MorganTheme.colors
    val firstName = participants.firstOrNull()?.displayName?.ifBlank { "Someone" } ?: "Someone"
    val extraCount = (participants.size - 1).coerceAtLeast(0)
    val bannerLabel = if (extraCount > 0) {
        "$firstName +$extraCount in live voice"
    } else {
        "$firstName is in live voice"
    }
    val pulse = rememberInfiniteTransition(label = "chat_voice_join_banner_pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "banner_dot_alpha"
    )

    val glassFill = if (colors.isDark) Color(0xE8141418) else Color(0xE8F9F9F6)
    val glassBorder = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF111113).copy(alpha = 0.10f)

    Box(modifier = modifier.background(Color.Transparent)) {
        Surface(
            onClick = onJoinClick,
            shape = RoundedCornerShape(16.dp),
            color = glassFill,
            border = BorderStroke(1.dp, glassBorder),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.testTag("chat_voice_join_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.secondary.copy(alpha = dotAlpha))
                )
                Text(
                    text = bannerLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = colors.secondary,
                    shadowElevation = 0.dp
                ) {
                    Text(
                        text = "Join",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.canvas,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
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
    isDjPlaying: Boolean,
    isDjActive: Boolean,
    activeDjTitle: String? = null,
    djAccentColor: Color,
    onOpenRoomDj: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onLeaveVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val speakingAgoraUids by VoiceCallManager.speakingAgoraUidsFlow.collectAsStateWithLifecycle()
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
    val statusTitle = when (voiceState.connectionState) {
        VoiceConnectionState.JOINING -> "Joining voice…"
        VoiceConnectionState.RECONNECTING -> "Reconnecting…"
        else -> "Live Voice"
    }
    val subtitleText = when {
        voiceState.connectionState == VoiceConnectionState.RECONNECTING -> "Restoring 48 kHz audio"
        isDjPlaying && !activeDjTitle.isNullOrBlank() -> "Playing: $activeDjTitle"
        voiceState.isMuted -> "Mic muted · ${voiceState.routeLabel}"
        else -> "${voiceState.routeLabel} · ${displayParticipants.size} in call"
    }
    val subtitleColor = when {
        voiceState.connectionState == VoiceConnectionState.RECONNECTING || voiceState.isMuted -> colors.accentGold
        isDjPlaying && !activeDjTitle.isNullOrBlank() -> djAccentColor
        else -> colors.secondary
    }

    val controlBg = if (colors.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)
    val mutedCrimsonBg = Color(0xFFDC2626).copy(alpha = if (colors.isDark) 0.22f else 0.14f)
    val mutedCrimsonFg = Color(0xFFEF4444)
    val voiceBarFill = if (colors.isDark) Color(0xE8141418) else Color(0xE8F9F9F6)
    val voiceBarBorder = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF111113).copy(alpha = 0.10f)

    Box(modifier = modifier.background(Color.Transparent)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = voiceBarFill,
            border = BorderStroke(1.dp, voiceBarBorder),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.testTag("chat_active_voice_bar")
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                displayParticipants.take(3).forEach { p ->
                    val isSpeaking = p.agoraUid in speakingAgoraUids
                    val photoUrl = chat.participantInfo[p.uid]?.photoURL
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(MorganSquircleShape)
                            .border(
                                width = if (isSpeaking) 2.dp else 1.dp,
                                color = if (isSpeaking) colors.secondary else if (colors.isDark) Color.White.copy(alpha = 0.10f) else colors.hairline,
                                shape = MorganSquircleShape
                            )
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        UserAvatar(
                            name = p.displayName,
                            photoUrl = photoUrl.orEmpty(),
                            size = 28.dp
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = statusTitle,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    ).withTabularDigits(),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = if (isDjPlaying) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 4 Uniform 36.dp Circular Tonal Buttons: Music (MusicNote), Mic, Speaker, End Call
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDjPlaying) djAccentColor.copy(alpha = 0.22f)
                            else if (isDjActive) djAccentColor.copy(alpha = 0.13f)
                            else controlBg
                        )
                        .then(
                            if (isDjPlaying) {
                                Modifier.border(1.dp, djAccentColor.copy(alpha = 0.55f), CircleShape)
                            } else Modifier
                        )
                        .morganBounceClick(
                            pressedScale = 0.90f,
                            playSound = false,
                            onClick = onOpenRoomDj
                        )
                        .testTag("chat_room_dj_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = "Open Room DJ and Music Vault",
                        tint = if (isDjPlaying || isDjActive) djAccentColor else colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (voiceState.isMuted) colors.accentGold.copy(alpha = 0.22f)
                            else controlBg
                        )
                        .morganBounceClick(
                            pressedScale = 0.90f,
                            playSound = false,
                            onClick = onToggleMute
                        )
                        .testTag("chat_voice_mute_button")
                ) {
                    Icon(
                        imageVector = if (voiceState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (voiceState.isMuted) "Unmute mic" else "Mute mic",
                        tint = if (voiceState.isMuted) colors.accentGold else colors.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .morganBounceClick(
                            pressedScale = 0.90f,
                            playSound = false,
                            onClick = onToggleSpeaker
                        )
                        .testTag("chat_voice_speaker_button")
                ) {
                    Icon(
                        imageVector = if (voiceState.isSpeakerOn) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.Rounded.Hearing
                        },
                        contentDescription = if (voiceState.isSpeakerOn) "Switch to earpiece" else "Switch to speaker",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(mutedCrimsonBg)
                        .morganBounceClick(
                            pressedScale = 0.90f,
                            playSound = false,
                            onClick = onLeaveVoice
                        )
                        .testTag("chat_voice_end_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "End live voice",
                        tint = mutedCrimsonFg,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupGamesAndPartySheet(
    isTruthDareActive: Boolean,
    canUseRoomDj: Boolean,
    djAccent: Color,
    onLaunchTruthDare: () -> Unit,
    onLaunchArcadeGames: () -> Unit,
    onOpenRoomDj: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val sheetBg = when {
        colors.isNothing -> colors.surface
        colors.isDark -> Color(0xFF141C24)
        else -> Color(0xFFFBF6EE)
    }
    val cardBg = when {
        colors.isNothing -> colors.surfaceElevated
        colors.isDark -> Color.White.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.045f)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("group_games_party_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Games & Party",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                ),
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )

            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    onLaunchTruthDare()
                },
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("party_sheet_truth_dare")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFE85D2A).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        com.example.truthdare.TruthDareHeaderEmblem(
                            isActive = isTruthDareActive,
                            size = 22.dp
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isTruthDareActive) "Truth & Dare · Live Now" else "Truth & Dare",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isTruthDareActive) "Resume or collapse the live group wheel" else "Spin the bottle live with everyone in this group",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                onClick = {
                    FeedbackManager.playUiTap()
                    onLaunchArcadeGames()
                },
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("party_sheet_arcade_games")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.secondary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        LudoTopBarEmblem(
                            hasActiveRoom = false,
                            size = 22.dp
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Arcade Games",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Start Ludo (up to 6P), Snakes & Ladders, Chess, or Dots",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (canUseRoomDj) {
                Surface(
                    onClick = {
                        FeedbackManager.playUiTap()
                        onOpenRoomDj()
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_sheet_room_dj")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(djAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = djAccent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Room DJ & Music Vault",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Listen solo or stream tracks live to group voice",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = colors.textSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class MediaViewerPayload(
    val items: List<MediaItem>,
    val initialIndex: Int,
    val senderName: String,
    val timestampLabel: String,
    val caption: String
)

private sealed interface ChatDisplayItem {
    val key: String
    val kindTag: String
    val dayKey: String
    val firstMessage: ChatMessage
    val representative: ChatMessage

    fun containsMessageId(id: String): Boolean

    data class Single(
        val message: ChatMessage,
        override val dayKey: String
    ) : ChatDisplayItem {
        override val key: String get() = message.id
        override val kindTag: String get() = "single"
        override val firstMessage: ChatMessage get() = message
        override val representative: ChatMessage get() = message
        override fun containsMessageId(id: String): Boolean = message.id == id
    }

    data class MediaAlbumCluster(
        val messages: List<ChatMessage>,
        val items: List<MediaItem>,
        override val dayKey: String
    ) : ChatDisplayItem {
        override val key: String get() = "album_${messages.first().id}_${messages.last().id}"
        override val kindTag: String get() = "album"
        override val firstMessage: ChatMessage get() = messages.first()
        override val representative: ChatMessage get() = messages.last()
        override fun containsMessageId(id: String): Boolean = messages.any { it.id == id }
    }
}

private fun ChatMessage.isClusterableCaptionlessMedia(): Boolean {
    if (isDeletedEffective || isSystemMessage || replyTo != null || forwarded) return false
    if (messageType != MessageType.IMAGE && messageType != MessageType.VIDEO) return false
    if (text.isNotBlank()) return false
    return resolvedMediaItems().isNotEmpty()
}

private fun buildChatDisplayItems(
    messages: List<ChatMessage>,
    dayKeys: List<String>
): List<ChatDisplayItem> {
    if (messages.isEmpty()) return emptyList()
    val result = ArrayList<ChatDisplayItem>(messages.size)
    var i = 0
    while (i < messages.size) {
        val current = messages[i]
        val currentDay = dayKeys[i]
        if (!current.isClusterableCaptionlessMedia()) {
            result.add(ChatDisplayItem.Single(current, currentDay))
            i++
            continue
        }
        val run = mutableListOf(current)
        var j = i + 1
        while (j < messages.size) {
            val candidate = messages[j]
            val candidateDay = dayKeys[j]
            val prevInRun = run.last()
            val canMerge = candidateDay == currentDay &&
                candidate.isClusterableCaptionlessMedia() &&
                candidate.senderId == current.senderId &&
                ChatSchemaConstants.isWithinGroupingWindow(prevInRun.createdAt, candidate.createdAt, maxGapMillis = 120_000L)
            if (canMerge) {
                run.add(candidate)
                j++
            } else {
                break
            }
        }
        if (run.size >= 2) {
            val allItems = run.flatMap { it.resolvedMediaItems() }
            result.add(ChatDisplayItem.MediaAlbumCluster(messages = run, items = allItems, dayKey = currentDay))
        } else {
            result.add(ChatDisplayItem.Single(current, currentDay))
        }
        i = j
    }
    return result
}

private class CaptureVideoWithLimits : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent {
        return Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, input)
            putExtra(MediaStore.EXTRA_DURATION_LIMIT, 60)
            putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
            putExtra(MediaStore.EXTRA_SIZE_LIMIT, 25L * 1024L * 1024L)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean {
        return resultCode == Activity.RESULT_OK
    }
}

private fun createCameraTempUri(context: Context, isVideo: Boolean): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val prefix = if (isVideo) "VID" else "IMG"
    val ext = if (isVideo) "mp4" else "jpg"
    val file = File(dir, "${prefix}_${System.currentTimeMillis()}.$ext")
    return FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
}





/** Limit the live game to a scrollable part of the window, including on landscape devices. */
@Composable
internal fun DockedStageHost(
    active: Boolean,
    hasDraft: Boolean,
    pill: @Composable () -> Unit = {},
    composerReservedDp: Float = 88f,
    insetsReservedDp: Float = 48f,
    content: @Composable () -> Unit
) {
    // Dispose the full stage immediately. Its exit animation must not occupy space above the pill.
    if (!showDockedStage(active, hasDraft)) {
        if (active) pill()
        return
    }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.toFloat()
    val maxStageDp = screenHeightDp * 0.38f
    val remainingForMessages = screenHeightDp - composerReservedDp - insetsReservedDp - maxStageDp
    if (remainingForMessages < 96f) {
        val remainingWithExpandRow = screenHeightDp - composerReservedDp - insetsReservedDp - 48f
        if (remainingWithExpandRow >= 96f) {
            pill()
        }
        return
    }
    Box(Modifier.fillMaxWidth().heightIn(max = maxStageDp.dp).verticalScroll(rememberScrollState())) {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatLockSettingsSheet(
    isSuperAdmin: Boolean,
    onDismiss: () -> Unit,
    onChangePin: () -> Unit,
    onRemovePin: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MorganTheme.colors.surfaceElevated,
        contentColor = MorganTheme.colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("chat_lock_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MorganTheme.colors.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MorganTheme.colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chat Lock Settings",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MorganTheme.colors.textPrimary
                    )
                    Text(
                        text = "Protected by your 4-digit PIN on this account",
                        style = MaterialTheme.typography.labelSmall,
                        color = MorganTheme.colors.textSecondary
                    )
                }
            }

            HorizontalDivider(color = MorganTheme.colors.hairline.copy(alpha = 0.6f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        FeedbackManager.playUiTap()
                        onChangePin()
                    }
                    .padding(horizontal = 12.dp, vertical = 14.dp)
                    .testTag("chat_lock_sheet_change_pin")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MorganTheme.colors.primary,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = "Change 4-Digit PIN",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MorganTheme.colors.textPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        FeedbackManager.playUiTap()
                        onRemovePin()
                    }
                    .padding(horizontal = 12.dp, vertical = 14.dp)
                    .testTag("chat_lock_sheet_remove_pin")
            ) {
                Icon(
                    imageVector = Icons.Outlined.LockOpen,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = "Remove PIN",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFEF4444)
                )
            }

            if (isSuperAdmin) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MorganTheme.colors.accentGold.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Admin bypass active: you can open locked chats directly and remove user locks from Admin Inspector.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MorganTheme.colors.accentGold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

private fun launchOutgoingDmCall(
    scope: kotlinx.coroutines.CoroutineScope,
    context: android.content.Context,
    chat: ChatRoom,
    currentUserId: String,
    currentUserDisplayName: String,
    isDmBlocked: Boolean,
    isVideo: Boolean,
    onShowSnackbar: (String) -> Unit
) {
    if (chat.isGroup || chat.id == ChatSchemaConstants.buildDemoChatId(currentUserId)) return
    if (isDmBlocked) {
        onShowSnackbar("Action unavailable")
        return
    }
    val otherUid = chat.participantIds.firstOrNull { it != currentUserId }.orEmpty()
    if (otherUid.isBlank()) return
    val otherInfo = chat.participantInfo[otherUid]
    val myInfo = chat.participantInfo[currentUserId]
    scope.launch {
        com.example.call.CallSignalingRepository.startOutgoingCall(
            context = context,
            chatId = chat.id,
            callerUid = currentUserId,
            callerName = currentUserDisplayName.ifBlank { myInfo?.displayName.orEmpty() }.ifBlank { "Morgan Friend" },
            callerPhotoUrl = myInfo?.photoURL.orEmpty(),
            calleeUid = otherUid,
            calleeName = otherInfo?.displayName.orEmpty().ifBlank { chat.displayTitle(currentUserId) },
            calleePhotoUrl = otherInfo?.photoURL.orEmpty(),
            isVideo = isVideo
        ).onFailure { err ->
            onShowSnackbar(err.localizedMessage ?: "Could not start call")
        }
    }
}

@Composable
private fun DmVideoCallHeaderPill(
    actionPillBg: Color,
    isDmBlocked: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = actionPillBg,
        modifier = Modifier
            .size(36.dp)
            .testTag("header_pill_video_call")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = "Start video call",
                tint = if (isDmBlocked) MorganTheme.colors.textSecondary.copy(alpha = 0.4f)
                else MorganTheme.colors.textPrimary.copy(alpha = 0.90f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun VideoNoteOverlayHost(
    state: com.example.video.VideoNoteSessionState,
    videoNoteRecorder: com.example.video.VideoNoteRecorderController,
    scope: kotlinx.coroutines.CoroutineScope,
    onPreviewRefChanged: (androidx.camera.view.PreviewView) -> Unit,
    onAutoSent: (com.example.video.VideoNoteCaptureResult) -> Unit
) {
    com.example.video.VideoNoteOverlay(
        state = state,
        onPreviewReady = { pv ->
            onPreviewRefChanged(pv)
            videoNoteRecorder.attachPreview(pv)
        },
        onFlipCamera = { videoNoteRecorder.flipCamera() },
        onToggleTorch = { videoNoteRecorder.toggleTorch() },
        onTogglePause = {
            if (state.phase == com.example.video.VideoNotePhase.PAUSED) {
                videoNoteRecorder.resumeRecording()
            } else {
                videoNoteRecorder.pauseRecording()
            }
        },
        onCancel = { scope.launch { videoNoteRecorder.cancelAndCleanup() } },
        onSend = {
            scope.launch {
                val result = videoNoteRecorder.sendNow()
                if (result != null) onAutoSent(result)
            }
        }
    )
}

@Composable
private fun ConversationContextOverlayHost(
    contextTarget: ChatMessage?,
    contextTargetBounds: Rect?,
    contextReceiptStatus: MessageDeliveryStatus,
    chat: ChatRoom,
    currentUserId: String,
    isSuperAdmin: Boolean,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager,
    chatTheme: MorganChatTheme,
    onDismiss: () -> Unit,
    onToggleReaction: (String, String) -> Unit,
    onInfo: (ChatMessage) -> Unit,
    onStartReply: (ChatMessage) -> Unit,
    onForward: (ChatMessage) -> Unit,
    onCopyMessage: (String) -> Unit,
    onStartEditing: (ChatMessage) -> Unit,
    onPinMessage: (ChatMessage) -> Unit,
    onUnpinMessage: () -> Unit,
    onSaveMessage: (ChatMessage) -> Unit,
    onDeleteMessageForMe: (ChatMessage) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onCustomEmojiInputActiveChanged: (Boolean) -> Unit = {}
) {
    val seenSummaryText = remember(contextTarget, contextReceiptStatus, chat.readCursors, chat.participantIds, chat.isGroup) {
        if (contextTarget == null || contextTarget.isDeletedEffective || contextTarget.isSystemMessage) {
            null
        } else if (chat.isGroup) {
            val (seen, total) = chat.seenCountFor(contextTarget)
            if (total > 0) "Seen $seen/$total" else null
        } else if (contextTarget.senderId == currentUserId) {
            when (contextReceiptStatus) {
                MessageDeliveryStatus.SEEN -> "Seen"
                MessageDeliveryStatus.DELIVERED -> "Delivered"
                else -> "Sent"
            }
        } else {
            null
        }
    }
    MessageContextOverlay(
        target = contextTarget,
        currentUserId = currentUserId,
        isPinned = contextTarget?.id != null && contextTarget.id == chat.pinnedMessageId,
        isGroupChat = chat.isGroup,
        canEdit = contextTarget?.canBeEditedBy(currentUserId) == true,
        canPin = chat.canPinMessages(currentUserId, isSuperAdmin),
        canSave = contextTarget?.isSaveableMedia() == true,
        canDeleteForEveryone = contextTarget != null &&
            !contextTarget.isDeletedEffective &&
            !contextTarget.isSystemMessage &&
            (contextTarget.senderId == currentUserId || chat.isGroupAdmin(currentUserId) || isSuperAdmin),
        receiptStatus = contextReceiptStatus,
        seenSummary = seenSummaryText,
        targetBoundsInRoot = contextTargetBounds,
        onDismiss = onDismiss,
        onReact = { msg, emoji -> onToggleReaction(msg.id, emoji) },
        onInfo = onInfo,
        onReply = onStartReply,
        onForward = onForward,
        onCopy = { msg ->
            val payload = msg.text.ifBlank { msg.mediaUrl.orEmpty() }
            if (payload.isNotBlank()) {
                clipboardManager.setText(AnnotatedString(payload))
                onCopyMessage(payload)
            }
        },
        onEdit = onStartEditing,
        onPinToggle = { msg ->
            if (chat.pinnedMessageId == msg.id) onUnpinMessage() else onPinMessage(msg)
        },
        onSave = onSaveMessage,
        onDeleteForMe = onDeleteMessageForMe,
        onDelete = onDeleteMessage,
        chatTheme = chatTheme,
        useRootInsets = false,
        onCustomEmojiInputActiveChanged = onCustomEmojiInputActiveChanged
    )
}

@Composable
private fun ConversationSecondarySheetsHost(
    infoTargetMessage: ChatMessage?,
    forwardTargetMessage: ChatMessage?,
    pollVotesTarget: com.example.data.PollData?,
    messages: List<ChatMessage>,
    chat: ChatRoom,
    allChats: List<ChatRoom>,
    currentUserId: String,
    isSuperAdmin: Boolean,
    onDismissInfo: () -> Unit,
    onForwardMessage: (ChatMessage, ChatRoom) -> Unit,
    onDismissForward: () -> Unit,
    onDismissPollVotes: () -> Unit
) {
    val liveInfoTarget = remember(infoTargetMessage, messages) {
        infoTargetMessage?.let { target ->
            messages.firstOrNull { it.id == target.id } ?: target
        }
    }
    liveInfoTarget?.let { msg ->
        MessageInfoSheet(
            message = msg,
            chat = chat,
            currentUserId = currentUserId,
            onDismiss = onDismissInfo
        )
    }
    forwardTargetMessage?.let { msg ->
        ForwardMessageSheet(
            sourceMessage = msg,
            chats = allChats,
            currentUserId = currentUserId,
            isSuperAdmin = isSuperAdmin,
            onSelectChat = { targetChat -> onForwardMessage(msg, targetChat) },
            onDismiss = onDismissForward
        )
    }
    pollVotesTarget?.let { poll ->
        PollVotesDialog(
            poll = poll,
            chat = chat,
            currentUserId = currentUserId,
            onDismiss = onDismissPollVotes
        )
    }
}

@Composable
private fun ConversationMessageFeedBody(
    uiMessageList: UiMessageList,
    listState: LazyListState,
    title: String,
    chat: ChatRoom,
    currentUserId: String,
    currentUserDisplayName: String,
    isOtherUserBlockedByMe: Boolean,
    isCurrentUserBlockedByOther: Boolean,
    messagesState: ActiveMessagesState,
    searchQuery: String,
    showTypingBubble: Boolean,
    typingLabel: String?,
    uploadState: MediaUploadState,
    highlightedMessageId: String?,
    selectedMenuMessageId: String?,
    isMultiSelectMode: Boolean = false,
    selectedMessageIds: Set<String> = emptySet(),
    onToggleMultiSelect: (String) -> Unit = {},
    audioState: AudioPlaybackUiState,
    playbackManager: VoicePlaybackManager,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
    scope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    isFeedFingerDownRef: BooleanArray,
    lastFeedTouchMsRef: LongArray,
    freshlySentAnimIds: Set<String> = emptySet(),
    completedSendAnimIds: Set<String> = emptySet(),
    onSendAnimCompleted: (String) -> Unit = {},
    videoNoteUploadProgress: Map<String, Float>,
    videoNoteUploadFailed: Set<String>,
    onTogglePollVote: (String, String) -> Unit,
    onOpenPhotoLightbox: (String) -> Unit,
    onOpenVideoPlayer: (String) -> Unit,
    onCopyCode: () -> Unit,
    onStartReply: (ChatMessage) -> Unit,
    onToggleReaction: (String, String) -> Unit,
    onRetryFailedMessage: (String) -> Unit,
    onRetryVideoNote: (String) -> Unit,
    onJoinLudoInvite: (String) -> Unit,
    onJoinGameInvite: (com.example.data.ResolvedGameInvite, onComplete: () -> Unit) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onCancelUpload: () -> Unit,
    onRetryUpload: () -> Unit,
    onLoadOlderMessages: () -> Unit,
    onPollVotesTarget: (com.example.data.PollData) -> Unit,
    onMediaViewerPayload: (MediaViewerPayload) -> Unit,
    onHighlightedMessageId: (String?) -> Unit,
    onActionTarget: (Pair<ChatMessage, Rect?>) -> Unit,
    onTruthDareFlexData: (com.example.ui.flex.FlexCardData.TabletopMatchFlex) -> Unit
) {
    val latestUiItems by rememberUpdatedState(uiMessageList.items)
    val latestTitle by rememberUpdatedState(title)
    val latestChat by rememberUpdatedState(chat)
    val latestOnTogglePollVote by rememberUpdatedState(onTogglePollVote)
    val latestOnOpenPhotoLightbox by rememberUpdatedState(onOpenPhotoLightbox)
    val latestOnOpenVideoPlayer by rememberUpdatedState(onOpenVideoPlayer)
    val latestOnCopyCode by rememberUpdatedState(onCopyCode)
    val latestOnStartReply by rememberUpdatedState(onStartReply)
    val latestOnToggleReaction by rememberUpdatedState(onToggleReaction)
    val latestOnRetryFailedMessage by rememberUpdatedState(onRetryFailedMessage)
    val latestOnRetryVideoNote by rememberUpdatedState(onRetryVideoNote)
    val latestOnJoinLudoInvite by rememberUpdatedState(onJoinLudoInvite)
    val latestOnJoinGameInvite by rememberUpdatedState(onJoinGameInvite)
    val latestOnShowSnackbar by rememberUpdatedState(onShowSnackbar)
    val latestIsDmBlocked by rememberUpdatedState(
        !chat.isGroup && !chat.isDemoChat &&
            (isOtherUserBlockedByMe || isCurrentUserBlockedByOther)
    )
    val latestCurrentDisplayName by rememberUpdatedState(currentUserDisplayName)

    val stableMessageCallbacks = remember(playbackManager, listState, currentUserId, haptics, scope) {
        MessageRowCallbacks(
            onToggleAudioPlay = { msgId, url -> playbackManager.togglePlay(msgId, url) },
            onAudioSeek = { msgId, frac -> playbackManager.seekToFraction(msgId, frac) },
            onAudioCycleSpeed = { msgId -> playbackManager.cycleSpeed(msgId) },
            onTogglePollVote = { msgId, optId -> latestOnTogglePollVote(msgId, optId) },
            onViewPollVotes = { poll -> onPollVotesTarget(poll) },
            onOpenPhotoLightbox = { url -> latestOnOpenPhotoLightbox(url) },
            onOpenVideoPlayer = { url -> latestOnOpenVideoPlayer(url) },
            onOpenMediaViewer = { mediaList, tappedIndex, sourceMsg, formattedTime, isAlbum ->
                onMediaViewerPayload(
                    MediaViewerPayload(
                        items = mediaList,
                        initialIndex = tappedIndex,
                        senderName = if (sourceMsg.senderId == currentUserId) "You" else sourceMsg.senderName.ifBlank { latestTitle },
                        timestampLabel = formattedTime,
                        caption = if (isAlbum) "" else sourceMsg.text
                    )
                )
            },
            onCopyCode = { _ -> latestOnCopyCode() },
            onJumpToQuotedMessage = { quotedId ->
                val targetIdx = latestUiItems.indexOfFirst { it.containsMessageId(quotedId) }
                if (targetIdx >= 0) {
                    onHighlightedMessageId(quotedId)
                    scope.launch { listState.animateScrollToItem(targetIdx) }
                }
            },
            onSwipeReply = { msg ->
                if (!msg.isDeletedEffective && !msg.isSendingLocal && !msg.isFailedLocal) {
                    latestOnStartReply(msg)
                }
            },
            onDoubleTapHeart = { msg ->
                if (!msg.isDeletedEffective && !msg.isSendingLocal && !msg.isFailedLocal) {
                    val alreadyHearted = msg.reactions["❤️"]?.contains(currentUserId) == true
                    FeedbackManager.dispatchUi(
                        if (alreadyHearted) com.example.data.feedback.FeedbackEventKind.MSG_REACTION_REMOVE
                        else com.example.data.feedback.FeedbackEventKind.MSG_REACTION_ADD,
                        id = "dbl_react_${msg.id}"
                    )
                    latestOnToggleReaction(msg.id, "❤️")
                }
            },
            onReactionChipClick = { msg, emoji ->
                if (!msg.isDeletedEffective && !msg.isSendingLocal && !msg.isFailedLocal) {
                    val alreadyReacted = msg.reactions[emoji]?.contains(currentUserId) == true
                    FeedbackManager.dispatchUi(
                        if (alreadyReacted) com.example.data.feedback.FeedbackEventKind.MSG_REACTION_REMOVE
                        else com.example.data.feedback.FeedbackEventKind.MSG_REACTION_ADD,
                        id = "chip_react_${msg.id}_$emoji"
                    )
                    latestOnToggleReaction(msg.id, emoji)
                }
            },
            onLongPressActions = { msg, bounds ->
                if (!msg.isSendingLocal && !msg.isFailedLocal) {
                    FeedbackManager.dispatchUi(
                        com.example.data.feedback.FeedbackEventKind.UI_LONG_PRESS,
                        id = "msg_long_${msg.id}"
                    )
                    onActionTarget(msg to bounds)
                }
            },
            onRetryFailed = { msgId -> latestOnRetryFailedMessage(msgId) },
            onRetryVideoNote = { msgId -> latestOnRetryVideoNote(msgId) },
            onStartCallBack = { isVideo ->
                launchOutgoingDmCall(
                    scope = scope,
                    context = context,
                    chat = latestChat,
                    currentUserId = currentUserId,
                    currentUserDisplayName = latestCurrentDisplayName,
                    isDmBlocked = latestIsDmBlocked,
                    isVideo = isVideo,
                    onShowSnackbar = latestOnShowSnackbar
                )
            },
            onJoinLudoInvite = { code -> latestOnJoinLudoInvite(code) },
            onJoinGameInvite = { invite, done -> latestOnJoinGameInvite(invite, done) },
            onShareTruthDareLeaderboardFlex = { parsedLb ->
                val myHandle = latestChat.participantInfo[currentUserId]?.username
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "@${it.removePrefix("@")}" }
                    .orEmpty()
                onTruthDareFlexData(
                    com.example.ui.flex.FlexCardData.TabletopMatchFlex.fromTruthDareLeaderboard(
                        parsed = parsedLb,
                        currentUserHandle = myHandle
                    )
                )
            }
        )
    }

    ChatMessageList(
        uiMessageList = uiMessageList,
        listState = listState,
        currentUserId = currentUserId,
        isGroupChat = chat.isGroup,
        showTypingBubble = showTypingBubble,
        typingLabel = typingLabel,
        uploadState = uploadState,
        canLoadOlder = messagesState.canLoadOlder && searchQuery.isBlank(),
        isLoadingOlder = messagesState.isLoadingOlder,
        highlightedMessageId = highlightedMessageId,
        selectedMenuMessageId = selectedMenuMessageId,
        isMultiSelectMode = isMultiSelectMode,
        selectedMessageIds = selectedMessageIds,
        onToggleMultiSelect = onToggleMultiSelect,
        audioState = audioState,
        callbacks = stableMessageCallbacks,
        onCancelUpload = onCancelUpload,
        onRetryUpload = if (uploadState.canRetry) onRetryUpload else null,
        onLoadOlderMessages = onLoadOlderMessages,
        freshlySentAnimIds = freshlySentAnimIds,
        completedSendAnimIds = completedSendAnimIds,
        onSendAnimCompleted = onSendAnimCompleted,
        videoNoteUploadProgress = videoNoteUploadProgress,
        videoNoteUploadFailed = videoNoteUploadFailed,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(chat.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val anyPressed = event.changes.any { it.pressed }
                        isFeedFingerDownRef[0] = anyPressed
                        if (anyPressed) {
                            lastFeedTouchMsRef[0] = android.os.SystemClock.elapsedRealtime()
                        }
                    }
                }
            }
    )
}

@Composable
private fun ConversationBottomBarHost(
    chat: ChatRoom,
    title: String,
    currentUserId: String,
    isSuperAdmin: Boolean,
    isOtherUserBlockedByMe: Boolean,
    isCurrentUserBlockedByOther: Boolean,
    connectionStatus: com.example.data.ConnectionStatus,
    peerHandleLabel: String,
    isConnectionActionBusy: Boolean,
    composerTextFlow: StateFlow<String>,
    replyTargetFlow: StateFlow<ChatMessage?>,
    editingTargetFlow: StateFlow<ChatMessage?>,
    uploadState: MediaUploadState,
    isRecordingVoice: Boolean,
    isVoiceLocked: Boolean,
    recordingElapsedSec: Int,
    voiceAmplitude: Float,
    recentMediaUrls: List<String>,
    showQuickMediaStrip: Boolean,
    isVideoNoteMode: Boolean,
    voiceRecorder: VoiceNoteRecorder,
    videoNoteRecorder: com.example.video.VideoNoteRecorderController,
    scope: kotlinx.coroutines.CoroutineScope,
    onUnblockOtherUser: () -> Unit,
    onSendChatRequest: () -> Unit,
    onCancelChatRequest: () -> Unit,
    onAcceptChatRequest: () -> Unit,
    onDeclineChatRequest: () -> Unit,
    onToggleQuickMediaStrip: () -> Unit,
    onQuickPickPhoto: () -> Unit,
    onQuickPickVideo: () -> Unit,
    onTakePhoto: () -> Unit,
    onRecordVideo: () -> Unit,
    onQuickOpenDoodle: () -> Unit,
    onQuickOpenPoll: () -> Unit,
    onOpenPhotoPreview: (String) -> Unit,
    onComposerTextChanged: (String) -> Unit,
    onSendMessage: () -> Unit,
    onCancelReply: () -> Unit,
    onCancelEditing: () -> Unit,
    onOpenAttachments: () -> Unit,
    onOpenGifPicker: () -> Unit,
    onStartVoiceTap: () -> Unit,
    onStartVoiceHold: () -> Unit,
    onLockVoiceRecording: () -> Unit,
    onRecordingActiveChanged: (Boolean) -> Unit,
    onSendVoiceNote: (File, Int) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onToggleVideoNoteMode: () -> Unit,
    onStartVideoNoteHold: () -> Unit,
    onSendVideoNote: (com.example.video.VideoNoteCaptureResult) -> Unit,
    onResetUnreadAndScrollToBottom: () -> Unit
) {
    val chatColors = MorganThemeDefaults.chatColors
    val canSendInChat = chat.canSendMessages(currentUserId, isSuperAdmin)
    val isDmBlockedBottom = !chat.isGroup && !chat.isDemoChat &&
        (isOtherUserBlockedByMe || isCurrentUserBlockedByOther)
    if (isDmBlockedBottom) {
        Surface(
            color = chatColors.opaqueBarBg,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("dm_blocked_bottom_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = chatColors.barHairline, thickness = 0.5.dp)
                if (isOtherUserBlockedByMe) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = null,
                            tint = MorganTheme.colors.danger,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "You blocked $title.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MorganTheme.colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                FeedbackManager.playUiTap()
                                onUnblockOtherUser()
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MorganTheme.colors.primary,
                                contentColor = MorganTheme.colors.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("dm_blocked_unblock_button")
                        ) {
                            Text(
                                text = "Unblock",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = null,
                            tint = MorganTheme.colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "You can't send messages to this user.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MorganTheme.colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    } else if (!chat.isGroup && !chat.isDemoChat && !isSuperAdmin && connectionStatus != com.example.data.ConnectionStatus.UNLOCKED) {
        ConversationDmConnectionLockBar(
            connectionStatus = connectionStatus,
            targetLabel = peerHandleLabel.ifBlank { title },
            isConnectionActionBusy = isConnectionActionBusy,
            opaqueBarBg = chatColors.opaqueBarBg,
            barHairline = chatColors.barHairline,
            onSendChatRequest = onSendChatRequest,
            onCancelChatRequest = onCancelChatRequest,
            onAcceptChatRequest = onAcceptChatRequest,
            onDeclineChatRequest = onDeclineChatRequest
        )
    } else if (!canSendInChat) {
        Surface(
            color = chatColors.opaqueBarBg,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("group_announcement_lock_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = chatColors.barHairline, thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MorganTheme.colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Only admins can send messages in this group",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MorganTheme.colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    } else {
        ChatComposerBar(
            chat = chat,
            currentUserId = currentUserId,
            composerTextFlow = composerTextFlow,
            replyTargetFlow = replyTargetFlow,
            editingTargetFlow = editingTargetFlow,
            isUploading = uploadState.isUploading,
            isRecordingVoice = isRecordingVoice,
            isVoiceLocked = isVoiceLocked,
            recordingElapsedSec = recordingElapsedSec,
            voiceAmplitude = voiceAmplitude,
            recentMediaUrls = recentMediaUrls,
            showQuickMediaStrip = showQuickMediaStrip,
            onToggleQuickMediaStrip = onToggleQuickMediaStrip,
            onQuickPickPhoto = onQuickPickPhoto,
            onQuickPickVideo = onQuickPickVideo,
            onTakePhoto = onTakePhoto,
            onRecordVideo = onRecordVideo,
            onQuickOpenDoodle = onQuickOpenDoodle,
            onQuickOpenPoll = onQuickOpenPoll,
            onOpenPhotoPreview = onOpenPhotoPreview,
            onComposerTextChanged = onComposerTextChanged,
            onSendMessage = {
                val isEditingExisting = editingTargetFlow.value != null
                onSendMessage()
                if (!isEditingExisting) {
                    onResetUnreadAndScrollToBottom()
                }
            },
            onCancelReply = onCancelReply,
            onCancelEditing = onCancelEditing,
            onOpenAttachments = onOpenAttachments,
            onOpenGifPicker = onOpenGifPicker,
            onStartVoiceTap = onStartVoiceTap,
            onStartVoiceHold = onStartVoiceHold,
            onLockVoiceRecording = onLockVoiceRecording,
            onCancelVoiceRecording = {
                voiceRecorder.cancelAndDelete()
                FeedbackManager.setMicRecordingActive(false)
                onRecordingActiveChanged(false)
            },
            onSendVoiceRecording = {
                onRecordingActiveChanged(false)
                val stopped = voiceRecorder.stopAndCollect()
                FeedbackManager.setMicRecordingActive(false)
                stopped
                    .onSuccess { (file, sec) ->
                        onSendVoiceNote(file, sec)
                        onResetUnreadAndScrollToBottom()
                    }
                    .onFailure { err ->
                        onShowSnackbar(err.localizedMessage ?: "Recording was too short")
                    }
            },
            isVideoNoteMode = isVideoNoteMode,
            onToggleVideoNoteMode = onToggleVideoNoteMode,
            onStartVideoNoteHold = onStartVideoNoteHold,
            onVideoNoteDrag = { dx, dy -> videoNoteRecorder.onDrag(dx, dy) },
            onVideoNoteRelease = {
                scope.launch {
                    val result = videoNoteRecorder.onRelease()
                    if (result != null) {
                        onSendVideoNote(result)
                        onResetUnreadAndScrollToBottom()
                    }
                }
            }
        )
    }
}

@Composable
private fun ConversationTopBarSection(
    chat: ChatRoom,
    chatTheme: MorganChatTheme,
    chatColors: com.example.ui.theme.MorganChatColors,
    title: String,
    subtitle: String,
    photoUrl: String,
    currentUserId: String,
    currentUserDisplayName: String,
    showBackButton: Boolean,
    isOtherUserBlockedByMe: Boolean,
    isCurrentUserBlockedByOther: Boolean,
    isSuperAdmin: Boolean,
    isLockedByUserForAdmin: Boolean,
    isAdminSpectating: Boolean,
    dmPresence: UserPresenceInfo,
    effectiveDmLastSeenMs: Long,
    typingLabel: String?,
    inChatLabel: String?,
    isOverlayActive: Boolean,
    audioState: AudioPlaybackUiState,
    playbackManager: VoicePlaybackManager,
    canUseLiveVoice: Boolean,
    isInThisChatVoice: Boolean,
    voiceState: VoiceCallUiState,
    otherVoiceParticipants: List<VoiceParticipant>,
    channelVoiceParticipants: List<VoiceParticipant>,
    isChatDjPlaying: Boolean,
    isChatDjActive: Boolean,
    activeDjTrackTitle: String?,
    roomDjState: com.example.data.RoomDjState?,
    djPalette: RoomDjPalette,
    resolvedDjUsername: String,
    soloMusicState: com.example.data.SoloPlaybackState,
    canRunTruthDare: Boolean,
    isTruthDareActive: Boolean,
    isTruthDareCollapsed: Boolean,
    showTypingPill: Boolean,
    peekDraft: String?,
    truthDareSession: com.example.truthdare.TruthDareSession?,
    truthDarePlayers: List<com.example.truthdare.TruthDarePlayer>,
    truthDareRepo: com.example.truthdare.TruthDareRepository,
    showGamesAndPartySheet: Boolean,
    showRoomDjSheet: Boolean,
    isSearchOpen: Boolean,
    searchQuery: String,
    filteredMessageCount: Int,
    reversedMessages: List<ChatMessage>,
    listState: LazyListState,
    scope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    toggleStage: () -> Unit,
    requestJoinChatVoice: () -> Unit,
    onBack: () -> Unit,
    onOpenGroupInfo: () -> Unit,
    onOpenContactProfile: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onInviteToLudo: () -> Unit,
    onUnpinMessage: () -> Unit,
    onSendTruthDareChallengeMessage: (String) -> Unit,
    onSendTruthDareLeaderboardMessage: (String) -> Unit,
    onOverflowAnchorBottomChanged: (Float) -> Unit,
    onOverflowMenuOpenChanged: (Boolean) -> Unit,
    onShowGamesAndPartySheetChanged: (Boolean) -> Unit,
    onShowRoomDjSheetChanged: (Boolean) -> Unit,
    onIsTruthDareCollapsedChanged: (Boolean) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onIsSearchOpenChanged: (Boolean) -> Unit,
    onSetFlexData: (com.example.ui.flex.FlexCardData?) -> Unit,
    selectedMessage: ChatMessage? = null,
    selectedReceiptStatus: MessageDeliveryStatus = MessageDeliveryStatus.SENT,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager? = null,
    onClearSelection: () -> Unit = {},
    isMultiSelectMode: Boolean = false,
    multiSelectCount: Int = 0,
    onEnterMultiSelect: (ChatMessage) -> Unit = {},
    onExitMultiSelect: () -> Unit = {},
    onCopyMultiSelected: () -> Unit = {},
    onRequestMultiDelete: () -> Unit = {},
    onStartReply: (ChatMessage) -> Unit = {},
    onStartEditing: (ChatMessage) -> Unit = {},
    onCopyMessage: (String) -> Unit = {},
    onRequestDeleteMessage: (ChatMessage) -> Unit = {},
    onInfoMessage: (ChatMessage) -> Unit = {},
    onForwardMessageTarget: (ChatMessage) -> Unit = {},
    onPinMessage: (ChatMessage) -> Unit = {},
    onSaveMessage: (ChatMessage) -> Unit = {}
) {
    val isCinematicGlobal = MorganTheme.colors.isCinematicTheme
    val headerAccentColor = if (isCinematicGlobal) {
        MorganTheme.colors.primary
    } else {
        chatColors.headerAccent
    }
    val topBarSurfaceColor = chatColors.headerGradientEnd
    val headerGradientBrush = remember(chatColors.headerGradientStart, chatColors.headerGradientEnd) {
        Brush.verticalGradient(
            colors = listOf(chatColors.headerGradientStart, chatColors.headerGradientEnd)
        )
    }
    val headerSheenBrush = remember(headerAccentColor, chatTheme.isLight) {
        Brush.horizontalGradient(
            0.0f to headerAccentColor.copy(alpha = if (chatTheme.isLight) 0.14f else 0.20f),
            0.42f to headerAccentColor.copy(alpha = if (chatTheme.isLight) 0.05f else 0.08f),
            1.0f to Color.Transparent
        )
    }
    val headerDividerBrush = remember(headerAccentColor, chatTheme.isLight) {
        Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                headerAccentColor.copy(alpha = if (chatTheme.isLight) 0.45f else 0.58f),
                headerAccentColor.copy(alpha = if (chatTheme.isLight) 0.22f else 0.28f),
                Color.Transparent
            )
        )
    }
    val actionPillBg = when {
        chatColors.isNothing && !chatTheme.isLight -> Color(0xFF141416)
        chatColors.isNothing -> MorganTheme.colors.surfaceElevated
        chatTheme.isLight -> headerAccentColor.copy(alpha = 0.09f)
        else -> headerAccentColor.copy(alpha = 0.12f)
    }
    val chatThemeAccentTint = if (isCinematicGlobal) {
        headerAccentColor
    } else {
        when (chatTheme) {
            MorganChatTheme.MIDNIGHT_CARNIVAL -> Color(0xFF34D399)
            MorganChatTheme.ESPRESSO_DARK -> Color(0xFFF2734E)
            MorganChatTheme.OAT_LIGHT -> Color(0xFF9E2A22)
            MorganChatTheme.SAKURA_DUSK -> Color(0xFFF49AC1)
            MorganChatTheme.MATCHA_PAPER -> Color(0xFF2E5A44)
            MorganChatTheme.OCEAN_ABYSS -> Color(0xFF4CC9F0)
            MorganChatTheme.AMBER_VINYL -> Color(0xFFE3A857)
            MorganChatTheme.NOTHING,
            MorganChatTheme.NOTHING_LIGHT -> Color(0xFFD71921)
        }
    }
    val headerOnlineMint = when {
        isCinematicGlobal -> headerAccentColor
        chatTheme == MorganChatTheme.OAT_LIGHT -> Color(0xFF1F8A5B)
        chatTheme == MorganChatTheme.SAKURA_DUSK -> Color(0xFFF49AC1)
        chatTheme == MorganChatTheme.MATCHA_PAPER -> Color(0xFF2E5A44)
        chatTheme == MorganChatTheme.OCEAN_ABYSS -> Color(0xFF4CC9F0)
        chatTheme == MorganChatTheme.AMBER_VINYL -> Color(0xFFE3A857)
        chatTheme == MorganChatTheme.NOTHING || chatTheme == MorganChatTheme.NOTHING_LIGHT -> Color(0xFFD71921)
        else -> Color(0xFF34D399)
    }
    val onlineDotColor = when {
        isCinematicGlobal -> headerAccentColor
        chatTheme == MorganChatTheme.SAKURA_DUSK -> Color(0xFFF49AC1)
        chatTheme == MorganChatTheme.MATCHA_PAPER -> Color(0xFF2E5A44)
        chatTheme == MorganChatTheme.OCEAN_ABYSS -> Color(0xFF4CC9F0)
        chatTheme == MorganChatTheme.AMBER_VINYL -> Color(0xFFE3A857)
        chatTheme == MorganChatTheme.NOTHING || chatTheme == MorganChatTheme.NOTHING_LIGHT -> Color(0xFFD71921)
        else -> Color(0xFF34D399)
    }
    val headerSecondaryTextColor = if (chatTheme.isLight) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        Color.White.copy(alpha = 0.68f)
    }
    val voicePulseColor = chatThemeAccentTint
    val isSelectionMode = selectedMessage != null
    val isAnySelectionActive = isSelectionMode || isMultiSelectMode
    val selectionBarBg = when {
        chatColors.isNothing && !chatTheme.isLight -> Color(0xFF1A1A20)
        chatColors.isNothing -> com.example.ui.theme.NothingLightTokens.surfaceCard
        chatTheme.isLight -> androidx.compose.ui.graphics.lerp(chatColors.opaqueBarBg, chatColors.displayAccent, 0.08f)
        else -> androidx.compose.ui.graphics.lerp(chatColors.opaqueBarBg, chatColors.displayAccent, 0.16f)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isAnySelectionActive) {
                    Modifier.background(selectionBarBg)
                } else {
                    Modifier
                        .background(headerGradientBrush)
                        .background(headerSheenBrush)
                }
            )
            .safeCutoutTopPadding(extraTop = 4.dp)
    ) {
        AnimatedContent(
            targetState = when {
                isMultiSelectMode -> 2
                isSelectionMode -> 1
                else -> 0
            },
            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(110)) },
            label = "chat_topbar_selection_morph"
        ) { barMode ->
            if (barMode == 2) {
                MultiSelectTopBar(
                    selectedCount = multiSelectCount,
                    chatTheme = chatTheme,
                    chatColors = chatColors,
                    onClose = onExitMultiSelect,
                    onCopy = onCopyMultiSelected,
                    onDelete = onRequestMultiDelete
                )
            } else if (barMode == 1 && selectedMessage != null) {
                val seenSummaryText = remember(
                    selectedMessage,
                    selectedReceiptStatus,
                    chat.readCursors,
                    chat.participantIds,
                    chat.isGroup
                ) {
                    if (selectedMessage.isDeletedEffective || selectedMessage.isSystemMessage) {
                        null
                    } else if (chat.isGroup) {
                        val (seen, total) = chat.seenCountFor(selectedMessage)
                        if (total > 0) "Seen $seen/$total" else null
                    } else if (selectedMessage.senderId == currentUserId) {
                        when (selectedReceiptStatus) {
                            MessageDeliveryStatus.SEEN -> "Seen"
                            MessageDeliveryStatus.DELIVERED -> "Delivered"
                            else -> "Sent"
                        }
                    } else {
                        null
                    }
                }
                ConversationSelectionTopBar(
                    message = selectedMessage,
                    chat = chat,
                    chatTheme = chatTheme,
                    chatColors = chatColors,
                    currentUserId = currentUserId,
                    isSuperAdmin = isSuperAdmin,
                    seenSummaryText = seenSummaryText,
                    clipboardManager = clipboardManager,
                    onClearSelection = onClearSelection,
                    onEnterMultiSelect = onEnterMultiSelect,
                    onStartReply = { msg ->
                        onClearSelection()
                        onStartReply(msg)
                    },
                    onStartEditing = { msg ->
                        onClearSelection()
                        onStartEditing(msg)
                    },
                    onCopyMessage = { payload ->
                        onClearSelection()
                        onCopyMessage(payload)
                    },
                    onRequestDelete = { msg ->
                        onRequestDeleteMessage(msg)
                    },
                    onInfo = { msg ->
                        onClearSelection()
                        onInfoMessage(msg)
                    },
                    onForward = { msg ->
                        onClearSelection()
                        onForwardMessageTarget(msg)
                    },
                    onPinToggle = { msg ->
                        onClearSelection()
                        if (chat.pinnedMessageId == msg.id) onUnpinMessage() else onPinMessage(msg)
                    },
                    onSave = { msg ->
                        onClearSelection()
                        onSaveMessage(msg)
                    }
                )
            } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 6.dp),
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

            val isDmBlocked = !chat.isGroup && !chat.isDemoChat &&
                (isOtherUserBlockedByMe || isCurrentUserBlockedByOther)
            val canOpenHeaderProfile = chat.isGroup || (!chat.isDemoChat)

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (canOpenHeaderProfile) {
                            Modifier
                                .clickable {
                                    FeedbackManager.playUiTap()
                                    if (chat.isGroup) onOpenGroupInfo() else onOpenContactProfile()
                                }
                                .testTag(
                                    if (chat.isGroup) "chat_group_header_button" else "chat_contact_header_button"
                                )
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isPeerOnline = !chat.isGroup && !isDmBlocked && (dmPresence.isOnline || chat.isDemoChat)
                val isHeaderVoiceActive = !isDmBlocked && (isInThisChatVoice || otherVoiceParticipants.isNotEmpty())
                val avatarRingColor = when {
                    isPeerOnline -> onlineDotColor
                    chatTheme.isLight -> headerAccentColor.copy(alpha = 0.34f)
                    else -> headerAccentColor.copy(alpha = 0.40f)
                }
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .border(1.5.dp, avatarRingColor, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        MorganSquircleAvatar(
                            name = title,
                            photoUrl = if (isCurrentUserBlockedByOther) "" else photoUrl,
                            size = 37.dp,
                            seed = chat.id,
                            isGroup = chat.isGroup,
                            isOnline = false,
                            isVoiceActive = isHeaderVoiceActive
                        )
                    }
                    if (isPeerOnline) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(topBarSurfaceColor)
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(onlineDotColor)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DisplayFontFamily,
                                fontSize = 16.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.1).sp
                            ),
                            color = MorganTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSuperAdmin && (isLockedByUserForAdmin || isAdminSpectating)) {
                            Surface(
                                shape = CircleShape,
                                color = MorganTheme.colors.accentGold.copy(alpha = 0.16f),
                                modifier = Modifier.testTag("admin_locked_view_pill")
                            ) {
                                Text(
                                    text = if (isLockedByUserForAdmin) "Locked by user • Admin View" else "Admin View",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MorganTheme.colors.accentGold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    ConversationHeaderSubtitle(
                        isOtherUserBlockedByMe = isOtherUserBlockedByMe,
                        isCurrentUserBlockedByOther = isCurrentUserBlockedByOther,
                        typingLabel = typingLabel,
                        inChatLabel = inChatLabel,
                        isGroup = chat.isGroup,
                        isPeerOnline = dmPresence.isOnline || chat.isDemoChat,
                        effectiveDmLastSeenMs = effectiveDmLastSeenMs,
                        isOverlayActive = isOverlayActive,
                        subtitle = subtitle,
                        headerOnlineMint = headerOnlineMint,
                        headerSecondaryTextColor = headerSecondaryTextColor
                    )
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

            Row(
                modifier = Modifier.padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canUseLiveVoice && !isInThisChatVoice) {
                    val isVoiceLiveNow = !isDmBlocked && otherVoiceParticipants.isNotEmpty()
                    val voicePulseTransition = if (isVoiceLiveNow) {
                        rememberInfiniteTransition(label = "top_bar_voice_pulse")
                    } else null
                    val voiceRingAlpha = voicePulseTransition?.animateFloat(
                        initialValue = 0.40f,
                        targetValue = 1.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(820, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "top_bar_voice_alpha"
                    )
                    Surface(
                        onClick = {
                            if (isDmBlocked) {
                                onShowSnackbar("Action unavailable")
                            } else {
                                requestJoinChatVoice()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isVoiceLiveNow) voicePulseColor.copy(alpha = 0.16f) else actionPillBg,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("header_pill_voice_call")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isVoiceLiveNow) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .graphicsLayer { alpha = voiceRingAlpha?.value ?: 1f }
                                        .border(1.4.dp, voicePulseColor, RoundedCornerShape(12.dp))
                                )
                            }
                            Icon(
                                imageVector = if (isVoiceLiveNow) {
                                    Icons.Rounded.GraphicEq
                                } else {
                                    Icons.Rounded.HeadsetMic
                                },
                                contentDescription = "Start or join live voice",
                                tint = when {
                                    isDmBlocked -> MorganTheme.colors.textSecondary.copy(alpha = 0.4f)
                                    isVoiceLiveNow -> voicePulseColor
                                    else -> MorganTheme.colors.textPrimary.copy(alpha = 0.90f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (!chat.isGroup && chat.id != ChatSchemaConstants.buildDemoChatId(currentUserId)) {
                    DmVideoCallHeaderPill(
                        actionPillBg = actionPillBg,
                        isDmBlocked = isDmBlocked,
                        onClick = {
                            launchOutgoingDmCall(
                                scope = scope,
                                context = context,
                                chat = chat,
                                currentUserId = currentUserId,
                                currentUserDisplayName = currentUserDisplayName,
                                isDmBlocked = isDmBlocked,
                                isVideo = true,
                                onShowSnackbar = onShowSnackbar
                            )
                        }
                    )
                }

                Surface(
                    onClick = {
                        if (isDmBlocked) {
                            onShowSnackbar("Action unavailable")
                        } else if (canRunTruthDare) {
                            FeedbackManager.playUiTap()
                            onShowGamesAndPartySheetChanged(true)
                        } else {
                            onInviteToLudo()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (canRunTruthDare && isTruthDareActive) {
                        MorganTheme.colors.primary.copy(alpha = 0.18f)
                    } else {
                        actionPillBg
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .alpha(if (isDmBlocked) 0.42f else 1f)
                        .testTag("header_pill_ludo")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        LudoTopBarEmblem(
                            hasActiveRoom = canRunTruthDare && isTruthDareActive,
                            size = 19.dp
                        )
                    }
                }

                Box(
                    modifier = Modifier.onGloballyPositioned { coords ->
                        onOverflowAnchorBottomChanged(coords.positionInWindow().y + coords.size.height)
                    }
                ) {
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            onOverflowMenuOpenChanged(true)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = actionPillBg,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("chat_overflow_menu_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Chat options",
                                tint = MorganTheme.colors.textPrimary.copy(alpha = 0.88f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(headerDividerBrush)
        )

        AnimatedVisibility(
            visible = canUseLiveVoice && !isInThisChatVoice && otherVoiceParticipants.isNotEmpty(),
            enter = expandVertically(animationSpec = MorganMotion.GentleBannerExpandSpring) + fadeIn(tween(160)),
            exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f)) + fadeOut(tween(120))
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
            enter = expandVertically(animationSpec = MorganMotion.GentleBannerExpandSpring) + fadeIn(tween(160)),
            exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f)) + fadeOut(tween(120))
        ) {
            ActiveChatVoiceBar(
                voiceState = voiceState,
                participants = channelVoiceParticipants,
                chat = chat,
                currentUserId = currentUserId,
                isDjPlaying = isChatDjPlaying,
                isDjActive = isChatDjActive,
                activeDjTitle = activeDjTrackTitle,
                djAccentColor = djPalette.accent,
                onOpenRoomDj = {
                    FeedbackManager.playUiTap()
                    onShowRoomDjSheetChanged(true)
                },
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
                    onShowRoomDjSheetChanged(false)
                    VoiceCallManager.leaveChannel()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        if (canUseLiveVoice && !isInThisChatVoice) {
            NowPlayingPill(
                djState = roomDjState,
                palette = djPalette,
                onClick = {
                    FeedbackManager.playUiTap()
                    onShowRoomDjSheetChanged(true)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 3.dp)
            )
        }

        if (!isInThisChatVoice && roomDjState?.isActive != true && soloMusicState.isActive) {
            SoloMiniPlayerBar(
                soloState = soloMusicState,
                palette = djPalette,
                onOpenSheet = {
                    FeedbackManager.playUiTap()
                    onShowRoomDjSheetChanged(true)
                },
                onTogglePauseResume = {
                    FeedbackManager.playUiTap()
                    SoloMusicPlayer.togglePauseResume()
                },
                onStop = {
                    FeedbackManager.playUiTap()
                    SoloMusicPlayer.stop()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        if (showGamesAndPartySheet && canRunTruthDare) {
            GroupGamesAndPartySheet(
                isTruthDareActive = isTruthDareActive,
                canUseRoomDj = canUseLiveVoice,
                djAccent = djPalette.accent,
                onLaunchTruthDare = {
                    onShowGamesAndPartySheetChanged(false)
                    val active = truthDareSession
                    if (active == null || active.status == com.example.truthdare.TruthDareStatus.IDLE) {
                        if (truthDarePlayers.size < 2) {
                            onShowSnackbar("Add at least 2 members to play Truth & Dare!")
                        } else {
                            onIsTruthDareCollapsedChanged(false)
                            FeedbackManager.warmUpAudioMixer()
                            scope.launch {
                                truthDareRepo.startGroupSession(
                                    chatId = chat.id,
                                    hostUid = currentUserId,
                                    players = truthDarePlayers
                                ).onFailure { err ->
                                    onShowSnackbar(err.localizedMessage ?: "Couldn't start Truth & Dare")
                                }
                            }
                        }
                    } else {
                        toggleStage()
                    }
                },
                onLaunchArcadeGames = {
                    onShowGamesAndPartySheetChanged(false)
                    onInviteToLudo()
                },
                onOpenRoomDj = {
                    onShowGamesAndPartySheetChanged(false)
                    onShowRoomDjSheetChanged(true)
                },
                onDismiss = { onShowGamesAndPartySheetChanged(false) }
            )
        }

        if (showRoomDjSheet) {
            RoomDjSheet(
                djUsername = resolvedDjUsername,
                roomDjState = roomDjState,
                palette = djPalette,
                onDismiss = { onShowRoomDjSheetChanged(false) },
                initialSource = DjSourceType.VAULT,
                onJoinGroupVoice = if (canUseLiveVoice && !isInThisChatVoice) {
                    {
                        onShowRoomDjSheetChanged(false)
                        requestJoinChatVoice()
                    }
                } else {
                    null
                },
                joinVoiceLabel = if (chat.isGroup) {
                    "Join GC Voice to broadcast to everyone"
                } else {
                    "Join Voice to broadcast to this chat"
                }
            )
        }

        AnimatedVisibility(
            visible = isSearchOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { onSearchQueryChanged(it.take(80)) },
                placeholder = {
                    Text("Search in this chat…", style = MaterialTheme.typography.bodySmall)
                },
                singleLine = true,
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotBlank()) {
                            Text(
                                text = "$filteredMessageCount",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = chatColors.displayAccent
                            )
                        }
                        IconButton(onClick = {
                            onSearchQueryChanged("")
                            onIsSearchOpenChanged(false)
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

        if (!chat.pinnedMessageText.isNullOrBlank()) {
            ConversationPinnedMessageBanner(
                pinnedText = chat.pinnedMessageText,
                barHairline = chatColors.barHairline,
                displayAccent = chatColors.displayAccent,
                canUnpin = chat.canPinMessages(currentUserId, isSuperAdmin),
                onClick = {
                    val pinnedId = chat.pinnedMessageId
                    if (pinnedId != null) {
                        val idx = reversedMessages.indexOfFirst { it.id == pinnedId }
                        if (idx >= 0) {
                            scope.launch { listState.animateScrollToItem(idx) }
                        } else if (searchQuery.isNotBlank()) {
                            onShowSnackbar("Clear search to jump to pinned message.")
                        }
                    }
                },
                onUnpin = onUnpinMessage
            )
        }

        TruthDareDockedStageHost(
            chat = chat,
            currentUserId = currentUserId,
            currentUserDisplayName = currentUserDisplayName,
            isTruthDareActive = isTruthDareActive,
            isOverlayActive = isOverlayActive,
            showTypingPill = showTypingPill,
            isTruthDareCollapsed = isTruthDareCollapsed,
            peekDraft = peekDraft,
            truthDareSession = truthDareSession,
            truthDarePlayers = truthDarePlayers,
            truthDareRepo = truthDareRepo,
            audioState = audioState,
            playbackManager = playbackManager,
            scope = scope,
            toggleStage = toggleStage,
            onExpandStage = { onIsTruthDareCollapsedChanged(false) },
            onSendTruthDareChallengeMessage = onSendTruthDareChallengeMessage,
            onSendTruthDareLeaderboardMessage = onSendTruthDareLeaderboardMessage,
            onSetFlexData = onSetFlexData,
            onShowSnackbar = onShowSnackbar
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.2.dp)
                .background(headerDividerBrush)
        )
    }
}

@Composable
private fun ConversationSelectionTopBar(
    message: ChatMessage,
    chat: ChatRoom,
    chatTheme: MorganChatTheme,
    chatColors: com.example.ui.theme.MorganChatColors,
    currentUserId: String,
    isSuperAdmin: Boolean,
    seenSummaryText: String?,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager?,
    onClearSelection: () -> Unit,
    onEnterMultiSelect: (ChatMessage) -> Unit = {},
    onStartReply: (ChatMessage) -> Unit,
    onStartEditing: (ChatMessage) -> Unit,
    onCopyMessage: (String) -> Unit,
    onRequestDelete: (ChatMessage) -> Unit,
    onInfo: (ChatMessage) -> Unit,
    onForward: (ChatMessage) -> Unit,
    onPinToggle: (ChatMessage) -> Unit,
    onSave: (ChatMessage) -> Unit
) {
    val isDeleted = message.isDeletedEffective
    val isSystem = message.isSystemMessage
    val isOwn = message.senderId == currentUserId
    val canEdit = !isDeleted && !isSystem && message.canBeEditedBy(currentUserId)
    val copyPayload = message.text.ifBlank { message.mediaUrl.orEmpty() }
    val canCopy = !isDeleted && !isSystem && copyPayload.isNotBlank()
    val canPin = !isDeleted && !isSystem && chat.canPinMessages(currentUserId, isSuperAdmin)
    val canSave = !isDeleted && !isSystem && message.isSaveableMedia()
    val canShowInfo = !isDeleted && !isSystem && (isOwn || chat.isGroup)
    val canForward = !isDeleted && !isSystem
    val canSelectMultiple = !isSystem
    val canDelete = !isSystem
    val isPinned = message.id == chat.pinnedMessageId
    val hasOverflowItems = canSelectMultiple || canShowInfo || canForward || canPin || canSave

    val iconTint = when {
        chatColors.isNothing && !chatTheme.isLight -> Color(0xFFF6F7FA)
        chatColors.isNothing -> com.example.ui.theme.NothingLightTokens.inkPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val deleteTint = if (chatTheme.isLight) Color(0xFFD71921) else Color(0xFFFF453A)
    val menuBg = when {
        chatColors.isNothing && !chatTheme.isLight -> Color(0xFF141418)
        chatColors.isNothing -> Color(0xFFFFFFFF)
        chatTheme.isLight -> Color(0xFFFFFFFF)
        else -> Color(0xFF141418)
    }
    val menuTextPrimary = when {
        chatColors.isNothing && !chatTheme.isLight -> Color(0xFFFFFFFF)
        chatColors.isNothing -> Color(0xFF111113)
        chatTheme.isLight -> Color(0xFF111113)
        else -> Color(0xFFF6F7FA)
    }
    val menuTextSecondary = when {
        chatColors.isNothing && !chatTheme.isLight -> Color(0xFFB4B4BE)
        chatColors.isNothing -> Color(0xFF4C4C52)
        chatTheme.isLight -> Color(0xFF4C4C52)
        else -> Color(0xFFA6B0C2)
    }

    var overflowExpanded by remember(message.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .padding(horizontal = 4.dp)
            .testTag("chat_selection_topbar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onClearSelection()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("chat_selection_close_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Cancel selection",
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Text(
            text = "1",
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = DisplayFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            ).withTabularDigits(),
            color = iconTint,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .padding(start = 2.dp)
                .testTag("chat_selection_count")
        )

        if (!isDeleted && !isSystem) {
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onStartReply(message)
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("message_action_reply")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Reply,
                    contentDescription = stringResource(R.string.action_reply),
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (canEdit) {
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onStartEditing(message)
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("message_action_edit")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.action_edit),
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        if (canCopy) {
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    clipboardManager?.setText(AnnotatedString(copyPayload))
                    onCopyMessage(copyPayload)
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("message_action_copy")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy",
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (canDelete) {
            IconButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    onRequestDelete(message)
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("message_action_delete_header")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete",
                    tint = deleteTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (hasOverflowItems) {
            Box {
                IconButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        overflowExpanded = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("message_action_more")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More message actions",
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                val isMenuLight = chatTheme.isLight
                val menuRim = if (isMenuLight) Color(0xFFD4D4CC) else Color(0xFF2A2A32)
                val menuDivider = if (isMenuLight) Color(0xFFD4D4CC).copy(alpha = 0.72f) else Color(0xFF2A2A32)
                val wellBg = if (isMenuLight) Color(0xFFF3F3EE) else Color(0xFF1D1D24)
                val wellBorder = if (isMenuLight) Color(0xFFD4D4CC) else Color(0xFF2E2E36)
                val infoTint = if (isMenuLight) Color(0xFF1D4ED8) else Color(0xFF60A5FA)
                val forwardTint = if (isMenuLight) Color(0xFF0E9F6E) else Color(0xFF34D399)
                val pinTint = if (isPinned) deleteTint else if (isMenuLight) Color(0xFF5848C4) else Color(0xFF9FA0FF)
                val saveTint = if (isMenuLight) Color(0xFFC25617) else Color(0xFFFF9E64)
                val hasFirstGroup = canShowInfo || canForward
                val hasSecondGroup = canPin || canSave

                DropdownMenu(
                    expanded = overflowExpanded,
                    onDismissRequest = { overflowExpanded = false },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = menuBg,
                    tonalElevation = 0.dp,
                    shadowElevation = if (isMenuLight) 8.dp else 14.dp,
                    border = BorderStroke(1.dp, menuRim),
                    modifier = Modifier.widthIn(min = 212.dp)
                ) {
                    if (canSelectMultiple) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Select",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = menuTextPrimary
                                )
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(wellBg)
                                        .border(0.75.dp, wellBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = menuTextPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                onEnterMultiSelect(message)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("message_action_select_multiple")
                        )
                    }
                    if (canShowInfo) {
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Info",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = menuTextPrimary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!seenSummaryText.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = wellBg,
                                            border = BorderStroke(0.75.dp, wellBorder)
                                        ) {
                                            Text(
                                                text = seenSummaryText,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ).withTabularDigits(),
                                                color = menuTextSecondary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(infoTint.copy(alpha = if (isMenuLight) 0.11f else 0.16f))
                                        .border(0.75.dp, infoTint.copy(alpha = if (isMenuLight) 0.24f else 0.30f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = infoTint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                onInfo(message)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("message_action_info")
                        )
                    }
                    if (canForward) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Forward",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = menuTextPrimary
                                )
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(forwardTint.copy(alpha = if (isMenuLight) 0.11f else 0.16f))
                                        .border(0.75.dp, forwardTint.copy(alpha = if (isMenuLight) 0.24f else 0.30f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Forward,
                                        contentDescription = null,
                                        tint = forwardTint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                onForward(message)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("message_action_forward")
                        )
                    }
                    if (hasFirstGroup && hasSecondGroup) {
                        HorizontalDivider(
                            color = menuDivider,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    if (canPin) {
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (isPinned) "Unpin" else "Pin",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (isPinned) deleteTint else menuTextPrimary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isPinned) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = deleteTint.copy(alpha = if (isMenuLight) 0.10f else 0.15f),
                                            border = BorderStroke(0.75.dp, deleteTint.copy(alpha = 0.28f))
                                        ) {
                                            Text(
                                                text = "ON",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                ).withTabularDigits(),
                                                color = deleteTint,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(pinTint.copy(alpha = if (isMenuLight) 0.11f else 0.16f))
                                        .border(0.75.dp, pinTint.copy(alpha = if (isMenuLight) 0.24f else 0.30f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PushPin,
                                        contentDescription = null,
                                        tint = pinTint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                onPinToggle(message)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("message_action_pin")
                        )
                    }
                    if (canSave) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Save",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = menuTextPrimary
                                )
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(saveTint.copy(alpha = if (isMenuLight) 0.11f else 0.16f))
                                        .border(0.75.dp, saveTint.copy(alpha = if (isMenuLight) 0.24f else 0.30f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = saveTint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            onClick = {
                                overflowExpanded = false
                                FeedbackManager.playUiTap()
                                onSave(message)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("message_action_save")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageDeleteChoiceDialog(
    message: ChatMessage,
    isOwn: Boolean,
    canDeleteForEveryone: Boolean,
    onDeleteForMe: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val isLight = !colors.isDark
    val cardBg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF141418)
    val rimColor = if (isLight) Color(0xFFD4D4CC) else Color(0xFF2A2A32)
    val dividerColor = if (isLight) Color(0xFFD4D4CC).copy(alpha = 0.72f) else Color(0xFF2A2A32)
    val textPrimary = if (isLight) Color(0xFF111113) else Color(0xFFFFFFFF)
    val textSecondary = if (isLight) Color(0xFF4C4C52) else Color(0xFFB4B4BE)
    val destructiveColor = if (isLight) Color(0xFFD71921) else Color(0xFFFF453A)
    val wellBg = if (isLight) Color(0xFFF3F3EE) else Color(0xFF1D1D24)
    val wellBorder = if (isLight) Color(0xFFD4D4CC) else Color(0xFF2E2E36)

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = cardBg,
            border = BorderStroke(1.dp, rimColor),
            tonalElevation = 0.dp,
            shadowElevation = if (isLight) 10.dp else 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 336.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(destructiveColor.copy(alpha = if (isLight) 0.10f else 0.16f))
                            .border(0.75.dp, destructiveColor.copy(alpha = if (isLight) 0.24f else 0.30f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = destructiveColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Delete message?",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = textPrimary
                        )
                        Text(
                            text = if (canDeleteForEveryone) {
                                "Choose whether to remove this message just for you or for everyone in the chat."
                            } else {
                                "This message will only be removed from your view."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = textSecondary
                        )
                    }
                }

                HorizontalDivider(color = dividerColor, thickness = 0.75.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (canDeleteForEveryone) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(destructiveColor.copy(alpha = if (isLight) 0.06f else 0.12f))
                                .border(0.75.dp, destructiveColor.copy(alpha = if (isLight) 0.20f else 0.26f), RoundedCornerShape(14.dp))
                                .clickable {
                                    FeedbackManager.dispatchUi(
                                        com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                        id = "hdr_del_all_${message.id}"
                                    )
                                    onDeleteForEveryone()
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("message_action_delete"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(destructiveColor.copy(alpha = if (isLight) 0.12f else 0.18f))
                                    .border(0.75.dp, destructiveColor.copy(alpha = 0.28f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = destructiveColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = if (isOwn) "Delete for everyone" else "Delete (Admin)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = destructiveColor,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = destructiveColor.copy(alpha = if (isLight) 0.10f else 0.16f)
                            ) {
                                Text(
                                    text = if (isOwn) "ALL" else "ADMIN",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ).withTabularDigits(),
                                    color = destructiveColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val meTint = if (canDeleteForEveryone) textPrimary else destructiveColor
                    val meWellBg = if (canDeleteForEveryone) wellBg else destructiveColor.copy(alpha = if (isLight) 0.12f else 0.18f)
                    val meWellBorder = if (canDeleteForEveryone) wellBorder else destructiveColor.copy(alpha = 0.28f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .then(
                                if (!canDeleteForEveryone) {
                                    Modifier
                                        .background(destructiveColor.copy(alpha = if (isLight) 0.06f else 0.12f))
                                        .border(0.75.dp, destructiveColor.copy(alpha = if (isLight) 0.20f else 0.26f), RoundedCornerShape(14.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable {
                                FeedbackManager.dispatchUi(
                                    com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                    id = "hdr_del_me_${message.id}"
                                )
                                onDeleteForMe()
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("message_action_delete_for_me"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(meWellBg)
                                .border(0.75.dp, meWellBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = meTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "Delete for me",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = meTint,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = wellBg,
                            border = BorderStroke(0.75.dp, wellBorder)
                        ) {
                            Text(
                                text = "YOU",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = com.example.ui.theme.GeistMonoFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                ).withTabularDigits(),
                                color = textSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = dividerColor, thickness = 0.75.dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiSelectTopBar(
    selectedCount: Int,
    chatTheme: MorganChatTheme,
    chatColors: com.example.ui.theme.MorganChatColors,
    onClose: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val iconTint = when {
        chatColors.isNothing && !chatTheme.isLight -> Color(0xFFF6F7FA)
        chatColors.isNothing -> com.example.ui.theme.NothingLightTokens.inkPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val deleteTint = if (chatTheme.isLight) Color(0xFFD71921) else Color(0xFFFF453A)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .padding(horizontal = 4.dp)
            .testTag("chat_multiselect_topbar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onClose()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("chat_multiselect_close_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Exit multi-select",
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Text(
            text = "$selectedCount selected",
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = DisplayFontFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            ).withTabularDigits(),
            color = iconTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 2.dp)
                .testTag("chat_multiselect_count")
        )

        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onCopy()
            },
            enabled = selectedCount > 0,
            modifier = Modifier
                .size(48.dp)
                .testTag("chat_multiselect_copy_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = "Copy selected messages",
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = {
                FeedbackManager.playUiTap()
                onDelete()
            },
            enabled = selectedCount > 0,
            modifier = Modifier
                .size(48.dp)
                .testTag("chat_multiselect_delete_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Delete selected messages",
                tint = deleteTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun MultiMessageDeleteChoiceDialog(
    count: Int,
    canDeleteForEveryone: Boolean,
    onDeleteForMe: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val isLight = !colors.isDark
    val cardBg = if (isLight) Color(0xFFFFFFFF) else Color(0xFF141418)
    val rimColor = if (isLight) Color(0xFFD4D4CC) else Color(0xFF2A2A32)
    val dividerColor = if (isLight) Color(0xFFD4D4CC).copy(alpha = 0.72f) else Color(0xFF2A2A32)
    val textPrimary = if (isLight) Color(0xFF111113) else Color(0xFFFFFFFF)
    val textSecondary = if (isLight) Color(0xFF4C4C52) else Color(0xFFB4B4BE)
    val destructiveColor = if (isLight) Color(0xFFD71921) else Color(0xFFFF453A)
    val label = if (count == 1) "Delete 1 message?" else "Delete $count messages?"

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = cardBg,
            border = BorderStroke(1.dp, rimColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 336.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = textPrimary
                    )
                    Text(
                        text = if (canDeleteForEveryone) {
                            "Choose whether to delete these messages just for you or for everyone."
                        } else {
                            "Selected messages will be removed only from your view."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = textSecondary
                    )
                }

                HorizontalDivider(color = dividerColor, thickness = 0.75.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (canDeleteForEveryone) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(destructiveColor.copy(alpha = if (isLight) 0.06f else 0.12f))
                                .clickable {
                                    FeedbackManager.dispatchUi(
                                        com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                        id = "multi_del_all_$count"
                                    )
                                    onDeleteForEveryone()
                                }
                                .padding(horizontal = 14.dp)
                                .testTag("multiselect_delete_for_everyone"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Delete for everyone",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = destructiveColor
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                FeedbackManager.dispatchUi(
                                    com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                    id = "multi_del_me_$count"
                                )
                                onDeleteForMe()
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("multiselect_delete_for_me"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Delete for me",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (canDeleteForEveryone) textPrimary else destructiveColor
                        )
                    }
                }

                HorizontalDivider(color = dividerColor, thickness = 0.75.dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationMultiDeleteDialogHost(
    visible: Boolean,
    messages: List<ChatMessage>,
    selectedMessageIds: Set<String>,
    currentUserId: String,
    chat: ChatRoom,
    isSuperAdmin: Boolean,
    onDeleteMessageForMe: (ChatMessage) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onExitMultiSelect: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val chosenMessages = remember(messages, selectedMessageIds) {
        messages.filter { it.id in selectedMessageIds }
    }
    val canDeleteAllForEveryone = remember(chosenMessages, currentUserId, chat, isSuperAdmin) {
        com.example.data.MessageMultiSelectHelper.canDeleteAllForEveryone(
            selectedMessages = chosenMessages,
            currentUserId = currentUserId,
            allowAdminOverride = chat.isGroupAdmin(currentUserId) || isSuperAdmin
        )
    }
    MultiMessageDeleteChoiceDialog(
        count = chosenMessages.size,
        canDeleteForEveryone = canDeleteAllForEveryone,
        onDeleteForMe = {
            chosenMessages.forEach { onDeleteMessageForMe(it) }
            onExitMultiSelect()
        },
        onDeleteForEveryone = {
            chosenMessages.forEach { onDeleteMessage(it) }
            onExitMultiSelect()
        },
        onDismiss = onDismiss
    )
}

@Composable
private fun ConversationSingleDeleteDialogHost(
    pendingDelete: ChatMessage?,
    currentUserId: String,
    chat: ChatRoom,
    isSuperAdmin: Boolean,
    onDeleteMessageForMe: (ChatMessage) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onClearActionTarget: () -> Unit,
    onDismiss: () -> Unit
) {
    pendingDelete?.let { msg ->
        MessageDeleteChoiceDialog(
            message = msg,
            isOwn = msg.senderId == currentUserId,
            canDeleteForEveryone = !msg.isDeletedEffective &&
                !msg.isSystemMessage &&
                (msg.senderId == currentUserId || chat.isGroupAdmin(currentUserId) || isSuperAdmin),
            onDeleteForMe = {
                onDismiss()
                onClearActionTarget()
                onDeleteMessageForMe(msg)
            },
            onDeleteForEveryone = {
                onDismiss()
                onClearActionTarget()
                onDeleteMessage(msg)
            },
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun ConversationOverflowActionHost(
    isOverflowMenuOpen: Boolean,
    isChatThemeDialogOpen: Boolean,
    chat: ChatRoom,
    chatTheme: MorganChatTheme,
    currentUserId: String,
    isSearchOpen: Boolean,
    isChatMuted: Boolean,
    isChatLocked: Boolean,
    isAdminSpectating: Boolean,
    isSuperAdmin: Boolean,
    canUseLiveVoice: Boolean,
    anchorTopPx: Int,
    reversedMessages: List<ChatMessage>,
    listState: LazyListState,
    searchQuery: String,
    scope: kotlinx.coroutines.CoroutineScope,
    onOverflowMenuOpenChanged: (Boolean) -> Unit,
    onIsSearchOpenChanged: (Boolean) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onShowChatLockSettingsChanged: (Boolean) -> Unit,
    onIsChatThemeDialogOpenChanged: (Boolean) -> Unit,
    onShowRoomDjSheetChanged: (Boolean) -> Unit,
    onToggleMuteChat: () -> Unit,
    onOpenGroupInfo: () -> Unit,
    onOpenContactProfile: () -> Unit,
    onOpenChatLockFlow: (ChatRoom, com.example.data.PinFlowMode) -> Unit,
    onDeleteChat: () -> Unit,
    onSelectChatTheme: (MorganChatTheme) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    ConversationOverflowAndThemeHost(
        isOverflowMenuOpen = isOverflowMenuOpen,
        isChatThemeDialogOpen = isChatThemeDialogOpen,
        chat = chat,
        chatTheme = chatTheme,
        currentUserId = currentUserId,
        isSearchOpen = isSearchOpen,
        isChatMuted = isChatMuted,
        isChatLocked = isChatLocked,
        isAdminSpectating = isAdminSpectating,
        isSuperAdmin = isSuperAdmin,
        canUseLiveVoice = canUseLiveVoice,
        anchorTopPx = anchorTopPx,
        onDismissOverflow = { onOverflowMenuOpenChanged(false) },
        onToggleSearch = {
            onOverflowMenuOpenChanged(false)
            val next = !isSearchOpen
            onIsSearchOpenChanged(next)
            if (!next) onSearchQueryChanged("")
        },
        onToggleMute = {
            onOverflowMenuOpenChanged(false)
            FeedbackManager.playUiTap()
            onToggleMuteChat()
        },
        onOpenProfileOrGroupInfo = {
            onOverflowMenuOpenChanged(false)
            FeedbackManager.playUiTap()
            if (chat.isGroup) onOpenGroupInfo() else onOpenContactProfile()
        },
        onPinnedMessages = {
            onOverflowMenuOpenChanged(false)
            val pinnedId = chat.pinnedMessageId
            if (pinnedId != null) {
                val idx = reversedMessages.indexOfFirst { it.id == pinnedId }
                if (idx >= 0) {
                    scope.launch { listState.animateScrollToItem(idx) }
                } else if (searchQuery.isNotBlank()) {
                    onShowSnackbar("Clear search to jump to pinned message.")
                } else {
                    onShowSnackbar("Pinned: ${chat.pinnedMessageText.orEmpty()}")
                }
            } else {
                onShowSnackbar("Long-press any message to pin it to this chat.")
            }
        },
        onToggleLock = {
            onOverflowMenuOpenChanged(false)
            FeedbackManager.playUiTap()
            if (isChatLocked) {
                onShowChatLockSettingsChanged(true)
            } else {
                onOpenChatLockFlow(chat, com.example.data.PinFlowMode.SET_NEW)
            }
        },
        onOpenChatTheme = {
            onOverflowMenuOpenChanged(false)
            FeedbackManager.playUiTap()
            onIsChatThemeDialogOpenChanged(true)
        },
        onOpenRoomDj = if (canUseLiveVoice) {
            {
                onOverflowMenuOpenChanged(false)
                FeedbackManager.playUiTap()
                onShowRoomDjSheetChanged(true)
            }
        } else null,
        onDeleteChat = {
            onOverflowMenuOpenChanged(false)
            FeedbackManager.playUiTap()
            onDeleteChat()
        },
        onSelectChatTheme = { option ->
            onIsChatThemeDialogOpenChanged(false)
            onSelectChatTheme(option)
            onShowSnackbar("Chat theme: ${option.displayLabel}")
        },
        onDismissChatTheme = { onIsChatThemeDialogOpenChanged(false) }
    )
}

@Composable
private fun BoxScope.ConversationFeedPlaceholderOverlay(
    isLoading: Boolean,
    errorMessage: String?,
    isEmptyChat: Boolean,
    searchQuery: String,
    datePillBg: Color
) {
    when {
        isLoading -> {
            MessageFeedSkeleton(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 12.dp)
            )
        }
        errorMessage != null -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        isEmptyChat -> {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = datePillBg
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
        searchQuery.isNotBlank() -> {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = datePillBg
                ) {
                    Text(
                        text = "No messages match \"${searchQuery.trim()}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.ConversationFeedOverlaysSection(
    showTypingBubble: Boolean,
    dockedTypingMembers: List<com.example.ui.components.DockedTypingMember>,
    typingLabel: String?,
    showScrollToBottomButton: Boolean,
    unseenWhileScrolledUpCount: Int,
    latestUnreadPreview: com.example.ui.components.UnreadMessagePreview?,
    chatColors: com.example.ui.theme.MorganChatColors,
    chat: ChatRoom,
    chatTheme: MorganChatTheme,
    messages: List<ChatMessage>,
    contextTarget: ChatMessage?,
    contextTargetBounds: Rect?,
    contextReceiptStatus: MessageDeliveryStatus,
    currentUserId: String,
    isSuperAdmin: Boolean,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager,
    multiDeleteDialogOpen: Boolean,
    selectedMessageIds: Set<String>,
    context: Context,
    scope: kotlinx.coroutines.CoroutineScope,
    onJumpToBottom: () -> Unit,
    onDismissContext: () -> Unit,
    onToggleReaction: (String, String) -> Unit,
    onInfo: (ChatMessage) -> Unit,
    onStartReply: (ChatMessage) -> Unit,
    onForward: (ChatMessage) -> Unit,
    onCopyMessage: (String) -> Unit,
    onStartEditing: (ChatMessage) -> Unit,
    onPinMessage: (ChatMessage) -> Unit,
    onUnpinMessage: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onDeleteMessageForMe: (ChatMessage) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onCustomEmojiInputActiveChanged: (Boolean) -> Unit,
    onExitMultiSelect: () -> Unit,
    onDismissMultiDelete: () -> Unit
) {
    DockedTypingIndicatorPill(
        visible = showTypingBubble,
        members = dockedTypingMembers,
        labelOverride = typingLabel,
        testTag = "typing_indicator_bubble",
        onClick = {
            FeedbackManager.playUiTap()
            onJumpToBottom()
        },
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 12.dp, bottom = 6.dp)
    )

    ScrollToBottomActionCluster(
        visible = showScrollToBottomButton,
        unreadCount = unseenWhileScrolledUpCount,
        unreadPreview = latestUnreadPreview,
        containerColor = chatColors.opaqueBarBg,
        borderColor = chatColors.barHairline,
        iconTint = MorganTheme.colors.textPrimary,
        contentDescription = stringResource(R.string.chats_scroll_bottom_desc),
        onClick = {
            FeedbackManager.playUiTap()
            onJumpToBottom()
        },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 14.dp, bottom = 12.dp)
    )

    ConversationContextOverlayHost(
        contextTarget = contextTarget,
        contextTargetBounds = contextTargetBounds,
        contextReceiptStatus = contextReceiptStatus,
        chat = chat,
        currentUserId = currentUserId,
        isSuperAdmin = isSuperAdmin,
        clipboardManager = clipboardManager,
        chatTheme = chatTheme,
        onDismiss = onDismissContext,
        onToggleReaction = onToggleReaction,
        onInfo = onInfo,
        onStartReply = onStartReply,
        onForward = onForward,
        onCopyMessage = onCopyMessage,
        onStartEditing = onStartEditing,
        onPinMessage = onPinMessage,
        onUnpinMessage = onUnpinMessage,
        onSaveMessage = { msg ->
            scope.launch {
                val result = saveChatMessageMediaToDevice(context, msg)
                result.onSuccess { label ->
                    onShowSnackbar(label)
                }.onFailure { err ->
                    onShowSnackbar(err.message?.takeIf { it.isNotBlank() } ?: "Could not save media.")
                }
            }
        },
        onDeleteMessageForMe = onDeleteMessageForMe,
        onDeleteMessage = onDeleteMessage,
        onCustomEmojiInputActiveChanged = onCustomEmojiInputActiveChanged
    )

    ConversationMultiDeleteDialogHost(
        visible = multiDeleteDialogOpen,
        messages = messages,
        selectedMessageIds = selectedMessageIds,
        currentUserId = currentUserId,
        chat = chat,
        isSuperAdmin = isSuperAdmin,
        onDeleteMessageForMe = onDeleteMessageForMe,
        onDeleteMessage = onDeleteMessage,
        onExitMultiSelect = onExitMultiSelect,
        onDismiss = onDismissMultiDelete
    )

    if (contextTarget != null && (contextTarget.isDeletedEffective || contextTarget.isSystemMessage)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissContext
                )
        )
    }
}

private class ChatVoiceUiBundle(
    val voiceState: VoiceCallUiState,
    val soloMusicState: com.example.data.SoloPlaybackState,
    val canUseLiveVoice: Boolean,
    val channelVoiceParticipants: List<VoiceParticipant>,
    val roomDjState: com.example.data.RoomDjState?,
    val showRoomDjSheetState: androidx.compose.runtime.MutableState<Boolean>,
    val isInThisChatVoice: Boolean,
    val isChatDjPlaying: Boolean,
    val isChatDjActive: Boolean,
    val activeDjTrackTitle: String?,
    val djPalette: RoomDjPalette,
    val resolvedDjUsername: String,
    val otherVoiceParticipants: List<VoiceParticipant>,
    val requestJoinChatVoice: () -> Unit
)

@Composable
private fun rememberChatVoiceUiBundle(
    chat: ChatRoom,
    title: String,
    currentUserId: String,
    currentUserDisplayName: String,
    isAdminSpectating: Boolean,
    chatColors: com.example.ui.theme.MorganChatColors,
    context: Context,
    startVoiceTrigger: Int,
    onShowSnackbar: (String) -> Unit
): ChatVoiceUiBundle {
    val voiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
    val localDjState by VoiceCallManager.djState.collectAsStateWithLifecycle()
    val soloMusicState by SoloMusicPlayer.state.collectAsStateWithLifecycle()
    val chatVoiceChannelId = remember(chat.id) { VoiceCallManager.chatChannelId(chat.id) }
    val canUseLiveVoice = !isAdminSpectating && !chat.isDemoChat
    val voicePresenceFlow = remember(chatVoiceChannelId, canUseLiveVoice) {
        if (canUseLiveVoice) VoiceCallManager.observeChannelPresence(chatVoiceChannelId)
        else flowOf(emptyList())
    }
    val channelVoiceParticipants by voicePresenceFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val roomDjFlow = remember(chatVoiceChannelId, canUseLiveVoice) {
        if (canUseLiveVoice) VoiceCallManager.observeChannelDjState(chatVoiceChannelId)
        else flowOf(null)
    }
    val roomDjState by roomDjFlow.collectAsStateWithLifecycle(initialValue = null)
    val showRoomDjSheetState = remember(chat.id) { mutableStateOf(false) }
    val isInThisChatVoice = canUseLiveVoice && voiceState.isInChannel(chatVoiceChannelId)
    val isChatDjPlaying = isInThisChatVoice && (
        (localDjState.activeChannelId == chatVoiceChannelId && localDjState.status == DjPlaybackStatus.PLAYING) ||
            (roomDjState?.isPlaying == true)
        )
    val isChatDjActive = isInThisChatVoice && (
        (localDjState.activeChannelId == chatVoiceChannelId && localDjState.isBroadcasting) ||
            (roomDjState?.isActive == true)
        )
    val activeDjTrackTitle: String? = remember(isInThisChatVoice, localDjState, roomDjState, chatVoiceChannelId) {
        if (!isInThisChatVoice) null
        else if (localDjState.activeChannelId == chatVoiceChannelId && localDjState.isBroadcasting) {
            localDjState.activeTrack?.title?.takeIf { it.isNotBlank() }
        } else {
            roomDjState?.takeIf { it.isActive }?.title?.takeIf { it.isNotBlank() }
        }
    }
    val djPalette = RoomDjPalette.forCurrentTheme(isChatMidnight = chatColors.isMidnightCarnival)
    val resolvedDjUsername = remember(currentUserDisplayName, chat.participantInfo, currentUserId) {
        chat.participantInfo[currentUserId]?.username?.ifBlank {
            currentUserDisplayName.ifBlank { "DJ" }
        } ?: currentUserDisplayName.ifBlank { "DJ" }
    }
    val otherVoiceParticipants = remember(channelVoiceParticipants, currentUserId) {
        channelVoiceParticipants.filter { it.uid != currentUserId }
    }

    LaunchedEffect(isInThisChatVoice, channelVoiceParticipants, chat.participantIds) {
        if (isInThisChatVoice) {
            val uids = buildSet {
                addAll(chat.participantIds)
                channelVoiceParticipants.forEach { add(it.uid) }
            }
            VoiceCallManager.registerRoomParticipantUids(uids)
        }
    }

    LaunchedEffect(voiceState.errorMessage) {
        val err = voiceState.errorMessage ?: return@LaunchedEffect
        onShowSnackbar(err)
        VoiceCallManager.clearError()
    }

    LaunchedEffect(localDjState.toastMessage, showRoomDjSheetState.value) {
        if (!showRoomDjSheetState.value) {
            val msg = localDjState.toastMessage ?: return@LaunchedEffect
            onShowSnackbar(msg)
            VoiceCallManager.clearDjToast()
        }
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

    LaunchedEffect(startVoiceTrigger) {
        if (startVoiceTrigger > 0 && canUseLiveVoice && !isInThisChatVoice) {
            requestJoinChatVoice()
        }
    }

    return ChatVoiceUiBundle(
        voiceState = voiceState,
        soloMusicState = soloMusicState,
        canUseLiveVoice = canUseLiveVoice,
        channelVoiceParticipants = channelVoiceParticipants,
        roomDjState = roomDjState,
        showRoomDjSheetState = showRoomDjSheetState,
        isInThisChatVoice = isInThisChatVoice,
        isChatDjPlaying = isChatDjPlaying,
        isChatDjActive = isChatDjActive,
        activeDjTrackTitle = activeDjTrackTitle,
        djPalette = djPalette,
        resolvedDjUsername = resolvedDjUsername,
        otherVoiceParticipants = otherVoiceParticipants,
        requestJoinChatVoice = requestJoinChatVoice
    )
}






