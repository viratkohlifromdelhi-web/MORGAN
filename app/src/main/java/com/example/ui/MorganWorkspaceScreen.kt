package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.admin.AdminPanelScreen
import com.example.admin.AdminPreferences
import com.example.admin.AdminSettings
import com.example.admin.SuperAdminIdentity
import com.example.data.AccentPalette
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.ChatLockManager
import com.example.data.MorganChatTheme
import com.example.data.PinFlowMode
import com.example.data.ThemeMode
import com.example.data.ThemeSettings
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.signOutUser
import com.example.ludo.LocalLudoConfig
import com.example.ludo.LocalLudoController
import com.example.data.VoiceCallManager
import com.example.ludo.LocalLudoMode
import com.example.ludo.LudoGameScreen
import com.example.ludo.LudoLobbyScreen
import com.example.ludo.LudoRepository
import com.example.ludo.LudoRoomStatus
import com.example.ludo.LudoViewModel
import com.example.ludo.SoloLudoSetupSheet
import com.example.ui.components.CopyableErrorBanner
import com.example.ui.components.FloatingPillNavDock
import com.example.ui.components.LocalGyroTabHostActive
import com.example.ui.components.MediaPreviewOverlay
import com.example.ui.components.MediaPreviewOverlayRequest
import com.example.ui.components.MorganInAppNotificationBanner
import com.example.ui.components.rememberGyroParallaxTiltState
import com.example.ui.components.MorganNavigationRail
import com.example.ui.components.WorkspaceNavTab
import com.example.data.ChatRoom
import com.example.data.DjSourceType
import com.example.data.FeedbackManager
import com.example.data.SoloMusicPlayer
import com.example.ui.components.LocalBottomMiniPlayerPadding
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.RoomDjPalette
import com.example.ui.components.RoomDjSheet
import com.example.ui.components.SoloMiniPlayerBar
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.KeepAliveTabHost
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganChatWindowTheme
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class WorkspacePaneKey {
    MESSAGES,
    WORLD,
    GROUPS,
    PROFILE
}

private val WARM_PLACEHOLDER_CHAT_ROOM = ChatRoom(id = "__warm_chat_shell__")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorganWorkspaceScreen(
    viewModel: ChatWorkspaceViewModel,
    themeSettings: ThemeSettings,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onCycleTheme: () -> Unit,
    onSelectChatTheme: (MorganChatTheme) -> Unit = {},
    onCycleChatTheme: () -> Unit = {},
    onSelectAccentPalette: (AccentPalette) -> Unit,
    onToggleOledPureBlack: (Boolean) -> Unit,
    onSelectHeaderArtwork: (String) -> Unit = {},
    onToggleShowGlyphStrip: (Boolean) -> Unit = {},
    onToggleGlyphAutoCycle: (Boolean) -> Unit = {},
    onToggleGlyphGreetingOnOpen: (Boolean) -> Unit = {},
    onToggleGlyphAutoSwitchMode: (Boolean) -> Unit = {},
    pendingDeepLink: com.example.DeepLinkTarget? = null,
    onDeepLinkConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val copiedFeedback = stringResource(R.string.chats_copy_success)
    val codeCopiedFeedback = stringResource(R.string.chats_code_copied)

    val currentUser by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val privateDetails by viewModel.privateDetails.collectAsStateWithLifecycle()
    val recentSessions by viewModel.recentSessions.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val uiChatRows by viewModel.uiChatRows.collectAsStateWithLifecycle()
    val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
    val activeChat by viewModel.activeChat.collectAsStateWithLifecycle()
    val messagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val uiMessageList by viewModel.uiMessageList.collectAsStateWithLifecycle()
    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle()
    val newChatModalState by viewModel.newChatModalState.collectAsStateWithLifecycle()
    val profileModalState by viewModel.profileModalState.collectAsStateWithLifecycle()
    val gifPickerState by viewModel.gifPickerState.collectAsStateWithLifecycle()
    val isPollModalOpen by viewModel.isPollModalOpen.collectAsStateWithLifecycle()
    val isDoodleModalOpen by viewModel.isDoodleModalOpen.collectAsStateWithLifecycle()
    val isUploadingAvatar by viewModel.isUploadingAvatar.collectAsStateWithLifecycle()
    val isVerifyingGmail by viewModel.isVerifyingGmail.collectAsStateWithLifecycle()
    val showGmailReauthDialog by viewModel.showGmailReauthDialog.collectAsStateWithLifecycle()
    val gmailReauthError by viewModel.gmailReauthError.collectAsStateWithLifecycle()
    val isSavingAccountSetup by viewModel.isSavingAccountSetup.collectAsStateWithLifecycle()
    val accountSetupError by viewModel.accountSetupError.collectAsStateWithLifecycle()
    val isUpdatingPassword by viewModel.isUpdatingPassword.collectAsStateWithLifecycle()
    val passwordUpdateError by viewModel.passwordUpdateError.collectAsStateWithLifecycle()
    val worldState by viewModel.worldState.collectAsStateWithLifecycle()
    val worldDisplayedUsers by viewModel.worldDisplayedUsers.collectAsStateWithLifecycle()
    val worldOnlineCount by viewModel.worldOnlineCount.collectAsStateWithLifecycle()
    val offlineCacheBytes by viewModel.offlineCacheBytes.collectAsStateWithLifecycle()
    val isClearingOfflineCache by viewModel.isClearingOfflineCache.collectAsStateWithLifecycle()
    val onlineUserIds by viewModel.onlineUserIds.collectAsStateWithLifecycle()
    val deletedUserIds by viewModel.deletedUserIds.collectAsStateWithLifecycle()
    val isGroupActionBusy by viewModel.isGroupActionBusy.collectAsStateWithLifecycle()
    val isDeletingChat by viewModel.isDeletingChat.collectAsStateWithLifecycle()
    val isUploadingGroupIcon by viewModel.isUploadingGroupIcon.collectAsStateWithLifecycle()
    val preloadedUsersMap by com.example.data.AppPreloader.usersById.collectAsStateWithLifecycle()
    val directoryUsers = remember(worldState.users, preloadedUsersMap) {
        (worldState.users + preloadedUsersMap.values)
            .distinctBy { it.uid.ifBlank { it.id } }
    }
    val activeErrorBanner by viewModel.activeErrorBanner.collectAsStateWithLifecycle()
    val inAppNotificationBanner by com.example.data.AppNotificationManager.inAppBannerFlow.collectAsStateWithLifecycle()
    val activeChatTypingMembers by viewModel.activeChatTypingMembers.collectAsStateWithLifecycle()
    val activeChatInChatMembers by viewModel.activeChatInChatMembers.collectAsStateWithLifecycle()
    val activeDmPresence by viewModel.activeDmPresence.collectAsStateWithLifecycle()
    val activeDmOtherProfile by viewModel.activeDmOtherProfile.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsers.collectAsStateWithLifecycle()
    val activeVoiceByChannel by viewModel.activeVoiceByChannel.collectAsStateWithLifecycle()
    val chatRequestsByPeerUid by viewModel.chatRequestsByPeerUid.collectAsStateWithLifecycle()
    val incomingChatRequests by viewModel.incomingChatRequests.collectAsStateWithLifecycle()
    val existingDmPeerUids by viewModel.existingDmPeerUids.collectAsStateWithLifecycle()
    val myFollowingUids by viewModel.myFollowingUids.collectAsStateWithLifecycle()
    val myFollowerUids by viewModel.myFollowerUids.collectAsStateWithLifecycle()
    val busyRequestPeerUids by viewModel.busyRequestPeerUids.collectAsStateWithLifecycle()
    val busyFollowTargetUids by viewModel.busyFollowTargetUids.collectAsStateWithLifecycle()
    val currentUserDisplayName = currentUser?.displayName?.ifBlank { currentUser?.username.orEmpty() }.orEmpty()

    var activeTab by remember { mutableStateOf(WorkspaceNavTab.CHATS) }
    var lightboxPhotoUrl by remember { mutableStateOf<String?>(null) }
    var activeVideoUrl by remember { mutableStateOf<String?>(null) }
    var activeMediaPreviewRequest by remember { mutableStateOf<MediaPreviewOverlayRequest?>(null) }
    var isLudoOverlayOpen by remember { mutableStateOf(false) }
    var selectedGameHub by remember { mutableIntStateOf(0) }
    var strikePitchLaunchConfig by remember { mutableStateOf<com.example.strikepitch.StrikePitchLaunchConfig?>(null) }
    var isAdminPanelOpen by remember { mutableStateOf(false) }
    var isCreateGroupOpen by remember { mutableStateOf(false) }
    var isGroupInfoOpen by remember { mutableStateOf(false) }
    var contactProfileUid by remember { mutableStateOf<String?>(null) }
    var isRequestsSheetOpen by remember { mutableStateOf(false) }
    var followersSheetTarget by remember { mutableStateOf<Pair<UserProfile, Int>?>(null) }
    var groupMemberProfileTarget by remember { mutableStateOf<UserProfile?>(null) }
    var chatSearchTrigger by remember { mutableIntStateOf(0) }
    var chatVoiceTrigger by remember { mutableIntStateOf(0) }
    var showSoloLudoSetupSheet by remember { mutableStateOf(false) }
    var contextMenuChat by remember { mutableStateOf<ChatRoom?>(null) }
    var pendingDeleteChat by remember { mutableStateOf<ChatRoom?>(null) }
    val lockedChatIds by ChatLockManager.lockedChatIds.collectAsStateWithLifecycle()
    val sessionUnlockedChatIds by ChatLockManager.sessionUnlockedChatIds.collectAsStateWithLifecycle()
    var activePinFlow by remember { mutableStateOf<Triple<ChatRoom, PinFlowMode, Boolean>?>(null) }
    val latestChatsState by androidx.compose.runtime.rememberUpdatedState(chatsState)
    val latestCurrentUser by androidx.compose.runtime.rememberUpdatedState(currentUser)

    LaunchedEffect(viewModel.currentUserId) {
        ChatLockManager.startObserving(context, viewModel.currentUserId)
    }

    val openChatWithLockGate: (String?) -> Unit = { targetChatId ->
        if (targetChatId == null) {
            viewModel.selectChat(null)
        } else {
            val isLocked = targetChatId in lockedChatIds
            val isUnlockedNow = targetChatId in sessionUnlockedChatIds
            val latestAdmin = SuperAdminIdentity.isSuperAdminUser(latestCurrentUser)
            val targetRoom = (latestChatsState as? UiState.Success)?.data?.firstOrNull { it.id == targetChatId }
            if (isLocked && !isUnlockedNow && !latestAdmin && targetRoom != null) {
                activePinFlow = Triple(targetRoom, PinFlowMode.UNLOCK, true)
            } else {
                viewModel.selectChat(targetChatId)
            }
        }
    }

    val handleOpenUserProfileFull: (UserProfile) -> Unit = { target ->
        val targetUid = target.uid.ifBlank { target.id }
        if (targetUid == viewModel.currentUserId) {
            contactProfileUid = null
            activeTab = WorkspaceNavTab.PROFILE
        } else if (targetUid.isNotBlank()) {
            contactProfileUid = targetUid
        }
    }

    LaunchedEffect(selectedChatId) {
        isGroupInfoOpen = false
        contactProfileUid = null
        activeMediaPreviewRequest = null
    }

    val updates = remember(viewModel.currentUserId) { com.example.data.UpdateManager(context, viewModel.currentUserId, scope) }
    val lockedChatIdsForGlyph by com.example.data.ChatLockManager.lockedChatIds.collectAsStateWithLifecycle()
    val typingByChatForGlyph by viewModel.homeTypingByChatId.collectAsStateWithLifecycle()
    val glyphDismissedKeys by com.example.ui.components.GlyphDismissStore.dismissedKeys.collectAsStateWithLifecycle()
    val glyphSoloMusicState by com.example.data.SoloMusicPlayer.state.collectAsStateWithLifecycle()
    val glyphVoiceState by com.example.data.VoiceCallManager.state.collectAsStateWithLifecycle()
    val glyphRecSession by com.example.audio.GameAudioRecorder.sessionState.collectAsStateWithLifecycle()
    var glyphPeekItemKey by remember { mutableStateOf<String?>(null) }
    var glyphQuickHubMode by remember { mutableStateOf<com.example.ui.components.GlyphMode?>(null) }
    val glyphGameInviteBanners = remember(inAppNotificationBanner) {
        val banner = inAppNotificationBanner
        if (banner != null && banner.kind != com.example.data.InAppBannerKind.CHAT_MESSAGE) {
            listOf(banner)
        } else {
            emptyList()
        }
    }
    val glyphUpdateAlert = remember(updates.approved, updates.until) {
        val rel = updates.approved
        if (rel != null && rel.needsPrompt(com.example.BuildConfig.VERSION_CODE, System.currentTimeMillis(), updates.until)) {
            com.example.ui.components.GlyphUpdateAlert(
                versionCode = rel.code,
                versionName = rel.name,
                notes = rel.notes
            )
        } else {
            null
        }
    }
    val glyphChatsForFeed = (chatsState as? UiState.Success)?.data.orEmpty()
    val glyphItems = remember(
        viewModel.currentUserId,
        glyphChatsForFeed,
        lockedChatIdsForGlyph,
        typingByChatForGlyph,
        glyphGameInviteBanners,
        glyphUpdateAlert,
        glyphSoloMusicState.activeTrack?.id,
        glyphSoloMusicState.isPlaying,
        glyphDismissedKeys,
        deletedUserIds
    ) {
        com.example.ui.components.buildGlyphFeed(
            currentUserId = viewModel.currentUserId,
            chats = glyphChatsForFeed,
            lockedChatIds = lockedChatIdsForGlyph,
            typingByChatId = typingByChatForGlyph,
            gameInviteBanners = glyphGameInviteBanners,
            updateAlert = glyphUpdateAlert,
            soloMusicState = glyphSoloMusicState,
            dismissedKeys = glyphDismissedKeys,
            deletedUserIds = deletedUserIds
        )
    }
    val isCurrentUserAdmin = SuperAdminIdentity.isSuperAdminUser(currentUser)
    val adminPreferences = remember(context, viewModel.currentUserId) {
        AdminPreferences(context, viewModel.currentUserId)
    }
    val adminSettings by adminPreferences.settingsFlow.collectAsStateWithLifecycle(initialValue = AdminSettings())

    val localLudoController = remember(scope) { LocalLudoController(scope) }
    val isLocalLudoActive by localLudoController.isActive.collectAsStateWithLifecycle()
    val localLudoConfig by localLudoController.config.collectAsStateWithLifecycle()
    val localLudoBoardState by localLudoController.boardState.collectAsStateWithLifecycle()
    val localLudoMuted by localLudoController.isMuted.collectAsStateWithLifecycle()

    DisposableEffect(localLudoController) {
        onDispose { localLudoController.release() }
    }

    val ludoViewModel: LudoViewModel = viewModel(
        key = "ludo_${viewModel.currentUserId}",
        factory = viewModelFactory {
            initializer {
                LudoViewModel(
                    repository = LudoRepository(),
                    currentUserId = viewModel.currentUserId
                )
            }
        }
    )
    val ludoLobbyState by ludoViewModel.lobbyState.collectAsStateWithLifecycle()
    val ludoBoardState by ludoViewModel.boardState.collectAsStateWithLifecycle()
    val ludoMuted by ludoViewModel.isMuted.collectAsStateWithLifecycle()
    val ludoCodeCopiedMsg = stringResource(R.string.ludo_code_copied)
    val hasOngoingLudoRoom = ludoBoardState.activeRoomCode != null || isLocalLudoActive

    val snakesViewModel: com.example.snakes.SnakesViewModel = viewModel(
        key = "snakes_${viewModel.currentUserId}",
        factory = viewModelFactory {
            initializer {
                com.example.snakes.SnakesViewModel(
                    repository = com.example.snakes.SnakesRepository(),
                    currentUserId = viewModel.currentUserId
                )
            }
        }
    )
    val snakesLobbyState by snakesViewModel.lobbyState.collectAsStateWithLifecycle()
    val snakesUiState by snakesViewModel.uiState.collectAsStateWithLifecycle()
    val isSnakesBoardActive = snakesUiState.room != null && (
        snakesUiState.isSoloMode ||
            snakesUiState.room?.meta?.status == com.example.snakes.SnakesRoomStatus.PLAYING ||
            snakesUiState.room?.meta?.status == com.example.snakes.SnakesRoomStatus.FINISHED
        )

    // Lightweight post-first-frame initializer:
    // Hydrates users_directory.json + latest 15 messages of top 5 recent chats at Idle + 250ms.
    // Zero game board/sprite baking or SoundPool loading at startup — game assets load strictly
    // on-demand inside ScopedGameAssetLoader during the Smart Prep Countdown.
    LaunchedEffect(context, viewModel.currentUserId) {
        val appCtx = context.applicationContext
        awaitFirstFrameAndIdle()

        delay(250L)
        com.example.data.AppPreloader.hydrateDeferredDataAsync(appCtx, viewModel.currentUserId)

        delay(600L)
        launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.example.data.AssetVaultManager.ensureVaultReady(appCtx, immediate = true) }
            runCatching { com.example.snakes.SnakesBoardThemePrefs.init(appCtx) }
            runCatching { com.example.chess.ChessBoardThemePrefs.init(appCtx) }
            runCatching { com.example.dots.DotsBoardThemePrefs.init(appCtx) }
        }
    }

    // Keep RTDB presence live whenever the app returns to foreground or moves to background.
    val workspaceLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(workspaceLifecycleOwner, viewModel.currentUserId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> viewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        workspaceLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { workspaceLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // On-demand override: if user taps a chat BEFORE the Idle + 250ms schedule finishes,
    // immediately hydrate Stage-2 data & wallpaper with zero wait.
    LaunchedEffect(selectedChatId) {
        if (selectedChatId != null) {
            val appCtx = context.applicationContext
            com.example.data.AppPreloader.hydrateDeferredDataAsync(appCtx, viewModel.currentUserId)
            launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { com.example.ui.components.ChatWallpaperCache.warmUp(appCtx) }
            }
        }
    }

    LaunchedEffect(activeTab) {
        when (activeTab) {
            WorkspaceNavTab.WORLD -> viewModel.onWorldTabOpened()
            WorkspaceNavTab.PROFILE -> viewModel.refreshOfflineCacheSize(context.applicationContext)
            else -> Unit
        }
    }

    val chessViewModel: com.example.chess.ChessViewModel = viewModel(
        key = "chess_${viewModel.currentUserId}",
        factory = viewModelFactory {
            initializer {
                com.example.chess.ChessViewModel(
                    repository = com.example.chess.ChessRepository(),
                    currentUserId = viewModel.currentUserId
                )
            }
        }
    )
    val chessLobbyState by chessViewModel.lobbyState.collectAsStateWithLifecycle()
    val chessUiState by chessViewModel.uiState.collectAsStateWithLifecycle()

    val dotsViewModel: com.example.dots.DotsViewModel = viewModel(
        key = "dots_${viewModel.currentUserId}",
        factory = viewModelFactory {
            initializer {
                com.example.dots.DotsViewModel(
                    repository = com.example.dots.DotsRepository(),
                    currentUserId = viewModel.currentUserId
                )
            }
        }
    )
    val dotsLobbyState by dotsViewModel.lobbyState.collectAsStateWithLifecycle()
    val dotsUiState by dotsViewModel.uiState.collectAsStateWithLifecycle()

    val strikePitchViewModel: com.example.strikepitch.StrikePitchViewModel = viewModel()
    val strikePitchLobbyState by strikePitchViewModel.lobbyState.collectAsStateWithLifecycle()
    val strikePitchUiState by strikePitchViewModel.uiState.collectAsStateWithLifecycle()

    val ticTacToeViewModel: com.example.tictactoe.TicTacToeViewModel = viewModel(
        key = "ttt_${viewModel.currentUserId}",
        factory = viewModelFactory {
            initializer {
                com.example.tictactoe.TicTacToeViewModel(
                    repository = com.example.tictactoe.TicTacToeRepository(),
                    currentUserId = viewModel.currentUserId
                )
            }
        }
    )
    val tttLobbyState by ticTacToeViewModel.lobbyState.collectAsStateWithLifecycle()
    val tttUiState by ticTacToeViewModel.uiState.collectAsStateWithLifecycle()

    val glyphMediaSnapshot = remember(glyphSoloMusicState) {
        val t = glyphSoloMusicState.activeTrack
        com.example.ui.components.GlyphMediaSnapshot(
            isActive = glyphSoloMusicState.isActive && t != null,
            isPlaying = glyphSoloMusicState.isPlaying,
            isBuffering = glyphSoloMusicState.isBuffering,
            title = t?.title.orEmpty(),
            subtitle = t?.subtitle.orEmpty(),
            source = if (glyphSoloMusicState.isRoomSynced) "DJ" else "SOLO",
            canSkip = false
        )
    }
    val glyphGameSnapshot = remember(
        ludoBoardState.activeRoomCode,
        ludoBoardState.game.turnSeat,
        ludoBoardState.players,
        snakesUiState.activeRoomCode,
        chessUiState.activeRoomCode,
        dotsUiState.activeRoomCode,
        strikePitchUiState.activeRoomCode,
        tttUiState.activeRoomCode,
        tttUiState.room?.game?.currentRound,
        tttUiState.room?.game?.totalRounds,
        tttUiState.room?.game?.turn,
        tttUiState.room?.game?.xUid,
        tttUiState.room?.game?.oUid,
        viewModel.currentUserId
    ) {
        val tttCode = tttUiState.activeRoomCode
        val tttRoom = tttUiState.room
        val myUid = viewModel.currentUserId
        when {
            !tttCode.isNullOrBlank() -> {
                val isMyTurn = (tttRoom?.game?.turn == "X" && tttRoom.game.xUid == myUid) ||
                    (tttRoom?.game?.turn == "O" && tttRoom.game.oUid == myUid)
                com.example.ui.components.GlyphGameSnapshot(
                    hasOngoingMatch = true,
                    isMyTurn = isMyTurn,
                    gameKind = com.example.ui.components.GlyphGameKind.TICTACTOE,
                    roomCode = tttCode,
                    label = if (isMyTurn) "YOUR TURN • TIC TAC TOE" else "TIC TAC TOE LIVE",
                    roundBadge = tttRoom?.let { "RD ${it.game.currentRound}/${it.game.totalRounds}" }.orEmpty()
                )
            }
            !ludoBoardState.activeRoomCode.isNullOrBlank() -> com.example.ui.components.GlyphGameSnapshot(
                hasOngoingMatch = true,
                gameKind = com.example.ui.components.GlyphGameKind.LUDO,
                roomCode = ludoBoardState.activeRoomCode.orEmpty(),
                label = "LUDO MATCH LIVE"
            )
            !chessUiState.activeRoomCode.isNullOrBlank() -> com.example.ui.components.GlyphGameSnapshot(
                hasOngoingMatch = true,
                gameKind = com.example.ui.components.GlyphGameKind.CHESS,
                roomCode = chessUiState.activeRoomCode.orEmpty(),
                label = "CHESS MATCH LIVE"
            )
            !dotsUiState.activeRoomCode.isNullOrBlank() -> com.example.ui.components.GlyphGameSnapshot(
                hasOngoingMatch = true,
                gameKind = com.example.ui.components.GlyphGameKind.DOTS,
                roomCode = dotsUiState.activeRoomCode.orEmpty(),
                label = "DOTS MATCH LIVE"
            )
            !snakesUiState.activeRoomCode.isNullOrBlank() -> com.example.ui.components.GlyphGameSnapshot(
                hasOngoingMatch = true,
                gameKind = com.example.ui.components.GlyphGameKind.SNAKES,
                roomCode = snakesUiState.activeRoomCode.orEmpty(),
                label = "SNAKES MATCH LIVE"
            )
            !strikePitchUiState.activeRoomCode.isNullOrBlank() -> com.example.ui.components.GlyphGameSnapshot(
                hasOngoingMatch = true,
                gameKind = com.example.ui.components.GlyphGameKind.STRIKE,
                roomCode = strikePitchUiState.activeRoomCode.orEmpty(),
                label = "STRIKE PITCH LIVE"
            )
            else -> com.example.ui.components.GlyphGameSnapshot(
                hasOngoingMatch = false,
                lastPlayedKind = com.example.ui.components.GlyphGameKind.TICTACTOE
            )
        }
    }
    val glyphVoiceRecSnapshot = remember(glyphVoiceState, glyphRecSession) {
        com.example.ui.components.GlyphVoiceRecSnapshot(
            isInVoice = glyphVoiceState.isInVoice,
            isMuted = glyphVoiceState.isMuted,
            participantCount = if (glyphVoiceState.isInVoice) glyphVoiceState.remoteAgoraUids.size + 1 else 0,
            isRecording = glyphRecSession.isRecording,
            isRecordingPaused = glyphRecSession.isPaused,
            statusLabel = when {
                glyphRecSession.isRecording && glyphRecSession.isPaused -> "REC PAUSED"
                glyphRecSession.isRecording -> "RECORDING LIVE"
                glyphVoiceState.isInVoice -> "IN VOICE • ${glyphVoiceState.remoteAgoraUids.size + 1} LIVE"
                else -> "VOICE READY"
            }
        )
    }
    val glyphUploadSnapshot = remember(uploadState, glyphUpdateAlert) {
        com.example.ui.components.GlyphUploadSnapshot(
            isUploading = uploadState.isUploading,
            progress = uploadState.progress,
            statusLabel = uploadState.statusLabel,
            failedError = uploadState.failedError,
            updateAvailable = glyphUpdateAlert != null,
            updateLabel = glyphUpdateAlert?.let { "UPDATE v${it.versionName} • TAP" }.orEmpty()
        )
    }

    LaunchedEffect(isLudoOverlayOpen, snakesUiState.activeRoomCode) {
        com.example.data.AppNotificationManager.setCurrentlyOpenSnakesRoom(
            if (isLudoOverlayOpen) snakesUiState.activeRoomCode else null
        )
    }

    LaunchedEffect(isLudoOverlayOpen, chessUiState.activeRoomCode) {
        com.example.data.AppNotificationManager.setCurrentlyOpenChessRoom(
            if (isLudoOverlayOpen) chessUiState.activeRoomCode else null
        )
    }

    LaunchedEffect(isLudoOverlayOpen, dotsUiState.activeRoomCode) {
        com.example.data.AppNotificationManager.setCurrentlyOpenDotsRoom(
            if (isLudoOverlayOpen) dotsUiState.activeRoomCode else null
        )
    }

    LaunchedEffect(isLudoOverlayOpen, strikePitchUiState.activeRoomCode) {
        com.example.data.AppNotificationManager.setCurrentlyOpenStrikeRoom(
            if (isLudoOverlayOpen) strikePitchUiState.activeRoomCode else null
        )
    }

    LaunchedEffect(isLudoOverlayOpen, tttUiState.activeRoomCode) {
        com.example.data.AppNotificationManager.setCurrentlyOpenTicTacToeRoom(
            if (isLudoOverlayOpen) tttUiState.activeRoomCode else null
        )
        ticTacToeViewModel.setCurrentlyOpenRoom(
            if (isLudoOverlayOpen) tttUiState.activeRoomCode else null
        )
    }

    // Sync active chat / active Ludo room into AppNotificationManager so open screens suppress redundant alerts
    LaunchedEffect(selectedChatId, isLudoOverlayOpen, isCreateGroupOpen, isGroupInfoOpen, activeTab) {
        val visibleChatId = if (!isLudoOverlayOpen && !isCreateGroupOpen && !isGroupInfoOpen && (activeTab == WorkspaceNavTab.CHATS || activeTab == WorkspaceNavTab.GROUPS)) {
            selectedChatId
        } else {
            null
        }
        com.example.data.AppNotificationManager.setCurrentlyOpenChat(visibleChatId)
        com.example.data.ActiveChatTracker.setActiveChat(context, visibleChatId)
    }

    LaunchedEffect(isLudoOverlayOpen, ludoBoardState.activeRoomCode) {
        com.example.data.AppNotificationManager.setCurrentlyOpenLudoRoom(
            if (isLudoOverlayOpen) ludoBoardState.activeRoomCode else null
        )
    }

    LaunchedEffect(ludoBoardState.activeRoomCode, ludoBoardState.meta?.hostUid, ludoBoardState.meta?.status) {
        val isMyHostedWaitingRoom = ludoBoardState.meta?.hostUid == viewModel.currentUserId &&
            ludoBoardState.meta?.status == LudoRoomStatus.WAITING
        com.example.data.NotificationWatcher.watchHostedLudoRoom(
            if (isMyHostedWaitingRoom) ludoBoardState.activeRoomCode else null
        )
    }

    // Consume deep-link intents from tapped Android notifications
    LaunchedEffect(pendingDeepLink) {
        when (val target = pendingDeepLink) {
            is com.example.DeepLinkTarget.OpenChat -> {
                isLudoOverlayOpen = false
                isAdminPanelOpen = false
                isCreateGroupOpen = false
                isGroupInfoOpen = false
                activeTab = WorkspaceNavTab.CHATS
                viewModel.selectChatFilter(ChatHubFilter.ALL)
                openChatWithLockGate(target.chatId)
                onDeepLinkConsumed()
            }
            is com.example.DeepLinkTarget.OpenLudoRoom -> {
                isAdminPanelOpen = false
                isCreateGroupOpen = false
                isGroupInfoOpen = false
                selectedGameHub = 0
                isLudoOverlayOpen = true
                val normalized = target.roomCode.trim().uppercase()
                if (normalized.isNotBlank() && ludoBoardState.activeRoomCode != normalized) {
                    val profile = currentUser
                    ludoViewModel.joinRoom(
                        rawCode = normalized,
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty()
                    )
                }
                onDeepLinkConsumed()
            }
            is com.example.DeepLinkTarget.OpenSnakesRoom -> {
                isAdminPanelOpen = false
                isCreateGroupOpen = false
                isGroupInfoOpen = false
                selectedGameHub = 1
                isLudoOverlayOpen = true
                val normalized = target.roomCode.trim().uppercase()
                if (normalized.isNotBlank() && snakesUiState.activeRoomCode != normalized) {
                    val profile = currentUser
                    snakesViewModel.joinOnlineRoom(
                        rawCode = normalized,
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty()
                    )
                }
                onDeepLinkConsumed()
            }
            is com.example.DeepLinkTarget.OpenChessRoom -> {
                isAdminPanelOpen = false
                isCreateGroupOpen = false
                isGroupInfoOpen = false
                selectedGameHub = 2
                isLudoOverlayOpen = true
                val normalized = target.roomCode.trim().uppercase()
                if (normalized.isNotBlank() && chessUiState.activeRoomCode != normalized) {
                    chessViewModel.joinRoom(normalized, currentUser)
                }
                onDeepLinkConsumed()
            }
            is com.example.DeepLinkTarget.OpenDotsRoom -> {
                isAdminPanelOpen = false
                isCreateGroupOpen = false
                isGroupInfoOpen = false
                selectedGameHub = 3
                isLudoOverlayOpen = true
                val normalized = target.roomCode.trim().uppercase()
                if (normalized.isNotBlank() && dotsUiState.activeRoomCode != normalized) {
                    dotsViewModel.joinRoom(normalized, currentUser)
                }
                onDeepLinkConsumed()
            }
            is com.example.DeepLinkTarget.OpenStrikePitchRoom -> {
                isAdminPanelOpen = false
                isCreateGroupOpen = false
                isGroupInfoOpen = false
                selectedGameHub = 4
                isLudoOverlayOpen = true
                val normalized = target.roomCode.trim().uppercase()
                if (normalized.isNotBlank() && strikePitchUiState.activeRoomCode != normalized) {
                    strikePitchViewModel.joinRoom(normalized, currentUser)
                }
                onDeepLinkConsumed()
            }
            is com.example.DeepLinkTarget.OpenTicTacToeRoom -> {
                isAdminPanelOpen = false
                isCreateGroupOpen = false
                isGroupInfoOpen = false
                selectedGameHub = 5
                isLudoOverlayOpen = true
                val normalized = target.roomCode.trim().uppercase()
                if (normalized.isNotBlank() && tttUiState.activeRoomCode != normalized) {
                    ticTacToeViewModel.joinRoom(normalized, currentUser)
                }
                onDeepLinkConsumed()
            }
            null -> Unit
        }
    }

    LaunchedEffect(isCurrentUserAdmin, adminSettings) {
        if (!isCurrentUserAdmin) {
            isAdminPanelOpen = false
        }
        ludoViewModel.updateAdminContext(
            isAdmin = isCurrentUserAdmin,
            settings = adminSettings
        )
        localLudoController.updateAdminConfig(
            isAdmin = isCurrentUserAdmin,
            settings = adminSettings
        )
    }

    // Never attach Game RTDB listeners at app launch — only connect once the user opens Games Hub
    LaunchedEffect(isLudoOverlayOpen) {
        if (isLudoOverlayOpen) {
            ludoViewModel.ensureRealtimeConnected()
            chessViewModel.ensureRealtimeConnected()
            dotsViewModel.ensureRealtimeConnected()
            strikePitchViewModel.ensureRealtimeConnected()
            ticTacToeViewModel.ensureRealtimeConnected()
        }
    }

    val handleOpenAdminPanel: () -> Unit = {
        if (isCurrentUserAdmin) {
            isAdminPanelOpen = true
            ActivityLogger.log(
                eventType = ActivityLogEvent.ADMIN_PANEL_OPENED,
                screen = "AdminPanel",
                uidOverride = viewModel.currentUserId
            )
        }
    }

    val handleInviteWorldUserToLudo: (UserProfile) -> Unit = { target ->
        val targetUid = target.uid.ifBlank { target.id }
        if (viewModel.isBlockedWith(targetUid) || viewModel.currentUserId in target.blockedUids) {
            viewModel.emitSnackbar("Action unavailable")
        } else {
            val profile = currentUser
            val existingCode = ludoBoardState.activeRoomCode
            isLudoOverlayOpen = true
            if (existingCode == null) {
                ludoViewModel.createRoom(
                    username = profile?.username.orEmpty(),
                    displayName = profile?.displayName.orEmpty(),
                    photoUrl = profile?.photoURL.orEmpty()
                )
                viewModel.emitSnackbar("Ludo lobby opened — tap Invite to notify @${target.username.ifBlank { target.displayName }}!")
            } else {
                ludoViewModel.sendDirectLudoInvites(
                    targetUids = listOf(targetUid),
                    roomCode = existingCode,
                    fromName = currentUserDisplayName.ifBlank { "Friend" }
                )
                viewModel.emitSnackbar("Sent live Ludo invite ($existingCode) to @${target.username.ifBlank { target.displayName }}!")
            }
        }
    }

    val handlePanicPlayNormal: () -> Unit = {
        ludoViewModel.triggerPanicPlayNormal {
            scope.launch { adminPreferences.resetToNormalMode() }
        }
    }

    val handleJoinLudoInvite: (String) -> Unit = { roomCode ->
        val normalizedCode = roomCode.trim().uppercase()
        val profile = currentUser
        selectedGameHub = 0
        isLudoOverlayOpen = true
        ludoViewModel.joinRoom(
            rawCode = normalizedCode,
            username = profile?.username.orEmpty(),
            displayName = profile?.displayName.orEmpty(),
            photoUrl = profile?.photoURL.orEmpty()
        )
    }

    val handleJoinGameInvite: (com.example.data.ResolvedGameInvite, () -> Unit) -> Unit = { invite, onComplete ->
        val roomId = invite.roomId.trim().uppercase()
        val gameType = invite.normalizedType
        val profile = currentUser

        fun handleJoinResult(hubIndex: Int, result: Result<String>) {
            result.onSuccess {
                selectedGameHub = hubIndex
                isLudoOverlayOpen = true
                onComplete()
            }.onFailure { err ->
                val raw = err.localizedMessage.orEmpty()
                val friendlyMsg = if (
                    raw.contains("sign in", ignoreCase = true) ||
                    raw.contains("auth", ignoreCase = true)
                ) {
                    raw
                } else {
                    "Room is full or has already ended"
                }
                viewModel.emitSnackbar(friendlyMsg)
                onComplete()
            }
        }

        if (roomId.isBlank()) {
            viewModel.emitSnackbar("Room is full or has already ended")
            onComplete()
        } else {
            when (gameType) {
                com.example.data.GameInviteCodec.TYPE_SNAKES -> {
                    snakesViewModel.joinOnlineRoom(
                        rawCode = roomId,
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty(),
                        onResult = { res -> handleJoinResult(1, res) }
                    )
                }
                com.example.data.GameInviteCodec.TYPE_CHESS -> {
                    chessViewModel.joinRoom(
                        rawCode = roomId,
                        user = profile,
                        onResult = { res -> handleJoinResult(2, res) }
                    )
                }
                com.example.data.GameInviteCodec.TYPE_DOTS -> {
                    dotsViewModel.joinRoom(
                        rawCode = roomId,
                        user = profile,
                        onResult = { res -> handleJoinResult(3, res) }
                    )
                }
                com.example.data.GameInviteCodec.TYPE_STRIKE -> {
                    strikePitchViewModel.joinRoom(
                        rawCode = roomId,
                        user = profile,
                        onResult = { res -> handleJoinResult(4, res) }
                    )
                }
                else -> {
                    ludoViewModel.joinRoom(
                        rawCode = roomId,
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty(),
                        onResult = { res -> handleJoinResult(0, res) }
                    )
                }
            }
        }
    }

    val handleInviteActiveChatToLudo: () -> Unit = {
        val activeChessCode = chessUiState.activeRoomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val activeDotsCode = dotsUiState.activeRoomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val activeSnakesCode = snakesUiState.room?.meta?.roomCode?.trim()?.uppercase()
            ?.takeIf { it.isNotBlank() && snakesUiState.room?.meta?.isSoloBot != true }
        val activeStrikeCode = strikePitchUiState.activeRoomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val activeTttCode = tttUiState.activeRoomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() && !tttUiState.isSoloMode }
        val activeLudoCode = ludoBoardState.activeRoomCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val chat = activeChat
        val dmOtherUid = if (chat != null && !chat.isGroup && !chat.isDemoChat) {
            chat.participantIds.firstOrNull { it != viewModel.currentUserId }.orEmpty()
        } else {
            ""
        }
        if (dmOtherUid.isNotBlank() && viewModel.isBlockedWith(dmOtherUid)) {
            viewModel.emitSnackbar("Action unavailable")
        } else if (chat != null && activeChessCode != null) {
            val chessMeta = chessUiState.room?.meta?.timeControlEnum?.label.orEmpty()
            viewModel.sendChessInviteToChat(chat.id, activeChessCode, metaLabel = chessMeta)
            chat.participantIds
                .filter { it.isNotBlank() && it != viewModel.currentUserId }
                .forEach { uid ->
                    chessViewModel.sendDirectInvite(
                        targetUid = uid,
                        fromName = currentUserDisplayName.ifBlank { "Friend" }
                    )
                }
        } else if (chat != null && activeDotsCode != null) {
            val dotsMeta = dotsUiState.room?.meta?.let { "${it.gridSizeEnum.shortBadge} · ${it.maxPlayers}P" }.orEmpty()
            viewModel.sendDotsInviteToChat(chat.id, activeDotsCode, metaLabel = dotsMeta)
            chat.participantIds
                .filter { it.isNotBlank() && it != viewModel.currentUserId }
                .forEach { uid ->
                    dotsViewModel.sendDirectInvite(
                        targetUid = uid,
                        fromName = currentUserDisplayName.ifBlank { "Friend" }
                    )
                }
        } else if (chat != null && activeSnakesCode != null) {
            val snakesMeta = snakesUiState.room?.meta?.let { "${it.mode.label} · ${it.maxPlayers}P" }.orEmpty()
            viewModel.sendSnakesInviteToChat(chat.id, activeSnakesCode, metaLabel = snakesMeta)
            snakesViewModel.sendInvites(
                targetUids = chat.participantIds,
                fromName = currentUserDisplayName.ifBlank { "Friend" }
            )
        } else if (chat != null && activeStrikeCode != null) {
            val strikeMeta = strikePitchUiState.room?.meta?.stadiumEnum?.label ?: "2P Online"
            viewModel.sendStrikePitchInviteToChat(chat.id, activeStrikeCode, metaLabel = strikeMeta)
            chat.participantIds
                .filter { it.isNotBlank() && it != viewModel.currentUserId }
                .forEach { uid ->
                    strikePitchViewModel.sendDirectInvite(
                        targetUid = uid,
                        fromName = currentUserDisplayName.ifBlank { "Friend" }
                    )
                }
        } else if (chat != null && activeTttCode != null) {
            val tttMeta = tttUiState.room?.game?.let { "${it.boardSize}×${it.boardSize} · Set of ${it.totalRounds}" }.orEmpty()
            viewModel.sendTicTacToeInviteToChat(chat.id, activeTttCode, metaLabel = tttMeta)
            chat.participantIds
                .filter { it.isNotBlank() && it != viewModel.currentUserId }
                .forEach { uid ->
                    ticTacToeViewModel.sendDirectInvite(
                        targetUid = uid,
                        fromName = currentUserDisplayName.ifBlank { "Friend" }
                    )
                }
        } else if (chat != null && activeLudoCode != null) {
            val ludoMeta = ludoBoardState.meta?.let { "${it.maxPlayers}P" }.orEmpty()
            viewModel.sendLudoInviteToChat(chat.id, activeLudoCode, metaLabel = ludoMeta)
            ludoViewModel.sendDirectLudoInvites(
                targetUids = chat.participantIds,
                roomCode = activeLudoCode,
                fromName = currentUserDisplayName.ifBlank { "Friend" }
            )
        } else {
            isLudoOverlayOpen = true
        }
    }

    val handleSelectThemeMode: (ThemeMode) -> Unit = { mode ->
        onSelectThemeMode(mode)
        viewModel.syncThemePreference(mode.name)
    }
    val handleCycleTheme: () -> Unit = {
        val next = themeSettings.themeMode.next()
        handleSelectThemeMode(next)
    }
    val handleSelectChatTheme: (MorganChatTheme) -> Unit = { chatTheme ->
        onSelectChatTheme(chatTheme)
    }

    var lastNavActionMs by remember { mutableLongStateOf(0L) }
    val handleSelectChatDebounced: (String?) -> Unit = { targetChatId ->
        val now = android.os.SystemClock.elapsedRealtime()
        if (targetChatId == null || now - lastNavActionMs >= 180L || selectedChatId != targetChatId) {
            lastNavActionMs = now
            openChatWithLockGate(targetChatId)
        }
    }

    val handleSelectTab: (WorkspaceNavTab) -> Unit = { tab ->
        if (tab != activeTab) {
            activeTab = tab
        }
        when (tab) {
            WorkspaceNavTab.CHATS -> {
                if (viewModel.selectedChatFilter.value == ChatHubFilter.GROUPS) {
                    viewModel.selectChatFilter(ChatHubFilter.ALL)
                }
            }
            WorkspaceNavTab.WORLD -> Unit
            WorkspaceNavTab.GROUPS -> Unit
            WorkspaceNavTab.PROFILE -> Unit
        }
    }

    val handleSignOut: () -> Unit = {
        VoiceCallManager.leaveChannel()
        com.example.data.NotificationWatcher.stop(clearPersistedWatermarks = true, context = context)
        com.example.data.MorganLiveSyncService.stop(context, clearSavedUser = true)
        com.example.data.MorganBackgroundSyncWorker.cancelPeriodicSync(context)
        com.example.data.AppNotificationManager.cancelAll()
        com.example.data.AppPreloader.clearOnSignOut(context)
        localLudoController.stopMatch()
        isLudoOverlayOpen = false
        isAdminPanelOpen = false
        isCreateGroupOpen = false
        isGroupInfoOpen = false
        groupMemberProfileTarget = null
        showSoloLudoSetupSheet = false
        activeMediaPreviewRequest = null
        viewModel.closeProfileModal()
        signOutUser(
            scope = scope,
            beforeSignOut = {
                val safeActor = currentUserDisplayName.ifBlank { "Player" }
                ludoViewModel.leaveRoomAndAwait()
                snakesViewModel.leaveRoomAndAwait(currentUser?.username.orEmpty().ifBlank { safeActor })
                chessViewModel.leaveRoomAndAwait(safeActor)
                dotsViewModel.leaveRoomAndAwait(safeActor)
                strikePitchViewModel.leaveRoomAndAwait(safeActor)
                viewModel.prepareForSignOut()
            }
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(ludoViewModel) {
        ludoViewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(snakesUiState.toastMessage) {
        val msg = snakesUiState.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        snakesViewModel.clearToastMessage()
    }

    val allChats = (chatsState as? UiState.Success)?.data.orEmpty()

    // Unified GPU-only parallax & dimming progress across all keep-alive slide-over overlays.
    var chatOverlayProgress by remember { mutableStateOf<androidx.compose.runtime.State<Float>>(mutableFloatStateOf(0f)) }
    var gamesHubOverlayProgress by remember { mutableStateOf<androidx.compose.runtime.State<Float>>(mutableFloatStateOf(0f)) }
    var activeGameOverlayProgress by remember { mutableStateOf<androidx.compose.runtime.State<Float>>(mutableFloatStateOf(0f)) }
    var localLudoOverlayProgress by remember { mutableStateOf<androidx.compose.runtime.State<Float>>(mutableFloatStateOf(0f)) }
    var adminOverlayProgress by remember { mutableStateOf<androidx.compose.runtime.State<Float>>(mutableFloatStateOf(0f)) }
    var groupInfoOverlayProgress by remember { mutableStateOf<androidx.compose.runtime.State<Float>>(mutableFloatStateOf(0f)) }
    var contactProfileOverlayProgress by remember { mutableStateOf<androidx.compose.runtime.State<Float>>(mutableFloatStateOf(0f)) }
    val maxNonChatOverlayProgress = { maxOf(
        gamesHubOverlayProgress.value,
        activeGameOverlayProgress.value,
        localLudoOverlayProgress.value,
        adminOverlayProgress.value,
        groupInfoOverlayProgress.value,
        contactProfileOverlayProgress.value
    ) }
    val maxRootOverlayProgress = { maxOf(chatOverlayProgress.value, maxNonChatOverlayProgress()) }

    val isMainTabVisibleForGyro = activeChat == null &&
        activeMediaPreviewRequest == null &&
        lightboxPhotoUrl == null &&
        activeVideoUrl == null &&
        !isLudoOverlayOpen &&
        ludoBoardState.activeRoomCode == null &&
        strikePitchLaunchConfig == null &&
        strikePitchUiState.activeRoomCode == null &&
        !isLocalLudoActive &&
        !isSnakesBoardActive &&
        snakesUiState.activeRoomCode == null &&
        chessUiState.activeRoomCode == null &&
        dotsUiState.activeRoomCode == null &&
        !isAdminPanelOpen &&
        !isCreateGroupOpen &&
        !isGroupInfoOpen &&
        contactProfileUid == null &&
        !showSoloLudoSetupSheet &&
        !newChatModalState.isOpen &&
        !profileModalState.isOpen &&
        !isRequestsSheetOpen &&
        followersSheetTarget == null &&
        groupMemberProfileTarget == null

    rememberGyroParallaxTiltState(isActive = isMainTabVisibleForGyro)

    CompositionLocalProvider(LocalGyroTabHostActive provides isMainTabVisibleForGyro) {
    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isMediumOrExpanded = maxWidth >= 600.dp
            val isExpanded = maxWidth >= 840.dp
            val listPaneWidth = if (isExpanded) 372.dp else 332.dp

            if (isMediumOrExpanded) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left Navigation Rail on Medium & Expanded Tablets (Redmi Pad 2 Pro portrait & landscape)
                    MorganNavigationRail(
                        activeTab = activeTab,
                        hasOngoingLudoRoom = hasOngoingLudoRoom,
                        onSelectTab = handleSelectTab,
                        onNewChat = viewModel::openNewChatModal,
                        onOpenLudo = { isLudoOverlayOpen = true }
                    )

                    VerticalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        thickness = 1.dp,
                        modifier = Modifier.fillMaxHeight()
                    )

                    if (activeTab == WorkspaceNavTab.WORLD) {
                        WorldScreen(
                            currentUserId = viewModel.currentUserId,
                            state = worldState,
                            onlineUserIds = onlineUserIds,
                            onScreenVisible = viewModel::onWorldTabOpened,
                            onRefresh = viewModel::refreshWorldUsers,
                            onLoadMore = viewModel::loadMoreWorldUsers,
                            onSearchQueryChange = viewModel::updateWorldSearchQuery,
                            onNewChat = viewModel::openNewChatModal,
                            onSelectFilter = viewModel::selectWorldFilter,
                            onStartChatWithUser = { target ->
                                viewModel.startDirectMessageWithUser(target) {
                                    activeTab = WorkspaceNavTab.CHATS
                                    viewModel.selectChatFilter(ChatHubFilter.ALL)
                                }
                            },
                            onOpenUserProfile = handleOpenUserProfileFull,
                            onDismissUserProfile = viewModel::dismissWorldUserProfile,
                            onInviteUserToLudo = handleInviteWorldUserToLudo,
                            existingDmPeerUids = existingDmPeerUids,
                            chatRequestsByPeerUid = chatRequestsByPeerUid,
                            incomingRequests = incomingChatRequests,
                            myFollowingUids = myFollowingUids,
                            myFollowerUids = myFollowerUids,
                            busyRequestPeerUids = busyRequestPeerUids,
                            onSendChatRequest = viewModel::sendChatRequest,
                            onCancelChatRequest = viewModel::cancelChatRequest,
                            onAcceptChatRequest = { uid -> viewModel.acceptChatRequest(uid, openChatAfter = false) },
                            onDeclineChatRequest = viewModel::declineChatRequest,
                            onOpenRequestsSheet = { isRequestsSheetOpen = true },
                            precomputedDisplayedUsers = worldDisplayedUsers,
                            precomputedOnlineCount = worldOnlineCount,
                            isCurrentUserAdmin = isCurrentUserAdmin,
                            selectedTabIndex = activeTab.ordinal,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .width(listPaneWidth)
                                .fillMaxHeight()
                        ) {
                            if (activeTab == WorkspaceNavTab.PROFILE) {
                                MagazineProfileScreen(
                                    userProfile = currentUser,
                                    privateDetails = privateDetails,
                                    recentSessions = recentSessions,
                                    chats = allChats,
                                    themeSettings = themeSettings,
                                    isUploadingAvatar = isUploadingAvatar,
                                    isVerifyingGmail = isVerifyingGmail,
                                    onUploadAvatar = { uri -> viewModel.uploadAvatarUri(context, uri) },
                                    onVerifyGmail = { viewModel.requestGmailVerification() },
                                    onCheckGmailStatus = viewModel::checkGmailVerificationStatus,
                                    onEditProfile = viewModel::openProfileModal,
                                    onSelectThemeMode = handleSelectThemeMode,
                                    onSelectChatTheme = handleSelectChatTheme,
                                    onSelectHeaderArtwork = onSelectHeaderArtwork,
                                    onSignOut = handleSignOut,
                                    isAdminModeActive = isCurrentUserAdmin && adminSettings.masterEnabled,
                                    onOpenAdminPanel = handleOpenAdminPanel,
                                    isSavingAccountSetup = isSavingAccountSetup,
                                    accountSetupError = accountSetupError,
                                    onClearAccountSetupError = viewModel::clearAccountSetupError,
                                    onSaveAccountSetupDetails = viewModel::saveAccountSetupDetails,
                                    isUpdatingPassword = isUpdatingPassword,
                                    passwordUpdateError = passwordUpdateError,
                                    onClearPasswordUpdateError = viewModel::clearPasswordUpdateError,
                                    onUpdatePassword = viewModel::updateAccountPassword,
                                    blockedUsers = blockedUsers,
                                    onUnblockUser = { target -> viewModel.unblockUser(target.uid, target.username) },
                                    hoistedOfflineCacheBytes = offlineCacheBytes,
                                    isClearingOfflineCache = isClearingOfflineCache,
                                    onClearOfflineTempCaches = { viewModel.clearOfflineTempCaches(context) },
                                    onOpenChessHub = {
                                        selectedGameHub = 2
                                        isLudoOverlayOpen = true
                                    },
                                    onOpenStrikePitchHub = {
                                        selectedGameHub = 4
                                        isLudoOverlayOpen = true
                                    },
                                    followersCount = currentUser?.followersCount ?: 0,
                                    followingCount = currentUser?.followingCount ?: 0,
                                    onOpenFollowersSheet = { tab ->
                                        currentUser?.let { followersSheetTarget = it to tab }
                                    },
                                    onUpdateQuickBio = viewModel::updateQuickBio,
                                    onToggleShowInWorld = { visible -> viewModel.updateWorldVisibility(context, visible) },
                                    onOpenChatLockFlow = { chat, mode -> activePinFlow = Triple(chat, mode, false) },
                                    onToggleShowGlyphStrip = onToggleShowGlyphStrip,
                                    onToggleGlyphAutoCycle = onToggleGlyphAutoCycle,
                                    onToggleGlyphGreetingOnOpen = onToggleGlyphGreetingOnOpen,
                                    onToggleGlyphAutoSwitchMode = onToggleGlyphAutoSwitchMode,
                                    selectedTabIndex = activeTab.ordinal,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (activeTab == WorkspaceNavTab.GROUPS) {
                                GroupsScreen(
                                    currentUserId = viewModel.currentUserId,
                                    chatsState = chatsState,
                                    selectedChatId = selectedChatId,
                                    homeFilteredListsFlow = viewModel.homeFilteredLists,
                                    typingByChatIdFlow = viewModel.homeTypingByChatId,
                                    onSelectChat = openChatWithLockGate,
                                    onLongPressChat = { chat -> contextMenuChat = chat },
                                    onOpenCreateGroup = {
                                        viewModel.ensureDirectoryUsersLoaded()
                                        isCreateGroupOpen = true
                                    },
                                    selectedTabIndex = activeTab.ordinal,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                ChatListPane(
                                    currentUserId = viewModel.currentUserId,
                                    currentUser = currentUser,
                                    chatsState = chatsState,
                                    selectedChatId = selectedChatId,
                                    themeMode = themeSettings.themeMode,
                                    selectedFilterFlow = viewModel.selectedChatFilter,
                                    homeFilteredListsFlow = viewModel.homeFilteredLists,
                                    onSelectFilter = viewModel::selectChatFilter,
                                    onSelectChat = openChatWithLockGate,
                                    onLongPressChat = { chat -> contextMenuChat = chat },
                                    onOpenNewChat = viewModel::openNewChatModal,
                                    onOpenCreateGroup = {
                                        viewModel.ensureDirectoryUsersLoaded()
                                        isCreateGroupOpen = true
                                    },
                                    onStartDemoChat = viewModel::openDemoAriaChat,
                                    onOpenProfile = { activeTab = WorkspaceNavTab.PROFILE },
                                    onCycleTheme = handleCycleTheme,
                                    hasOngoingLudoRoom = hasOngoingLudoRoom,
                                    onOpenLudo = { isLudoOverlayOpen = true },
                                    onOpenAdminPanel = handleOpenAdminPanel,
                                    onOpenWorld = { handleSelectTab(WorkspaceNavTab.WORLD) },
                                    onlineUserIds = onlineUserIds,
                                    typingByChatIdFlow = viewModel.homeTypingByChatId,
                                    stableUnreadCountFlow = viewModel.stableUnreadFilterCount,
                                    activeVoiceByChannel = activeVoiceByChannel,
                                    incomingRequestsCount = incomingChatRequests.size,
                                    onOpenRequestsSheet = { isRequestsSheetOpen = true },
                                    uiChatRows = uiChatRows,
                                    selectedTabIndex = activeTab.ordinal,
                                    showGlyphStrip = themeSettings.showGlyphStrip,
                                    glyphAutoCycle = themeSettings.glyphAutoCycle,
                                    glyphItems = glyphItems,
                                    onTapGlyphItem = { item ->
                                        when (item.actionTarget) {
                                            com.example.ui.components.GlyphActionTarget.OPEN_CHAT -> {
                                                val cid = item.chatId.orEmpty()
                                                if (cid.isNotBlank()) openChatWithLockGate(cid)
                                            }
                                            com.example.ui.components.GlyphActionTarget.JOIN_ROOM -> {
                                                val code = item.roomCode.orEmpty().trim().uppercase()
                                                if (code.isNotBlank()) {
                                                    selectedGameHub = when (item.gameKind) {
                                                        com.example.ui.components.GlyphGameKind.SNAKES -> 1
                                                        com.example.ui.components.GlyphGameKind.CHESS -> 2
                                                        com.example.ui.components.GlyphGameKind.DOTS -> 3
                                                        com.example.ui.components.GlyphGameKind.STRIKE -> 4
                                                        com.example.ui.components.GlyphGameKind.TICTACTOE -> 5
                                                        else -> 0
                                                    }
                                                    isLudoOverlayOpen = true
                                                    val profile = currentUser
                                                    when (item.gameKind) {
                                                        com.example.ui.components.GlyphGameKind.SNAKES -> snakesViewModel.joinOnlineRoom(code, profile?.username.orEmpty(), profile?.displayName.orEmpty(), profile?.photoURL.orEmpty())
                                                        com.example.ui.components.GlyphGameKind.CHESS -> chessViewModel.joinRoom(code, profile)
                                                        com.example.ui.components.GlyphGameKind.DOTS -> dotsViewModel.joinRoom(code, profile)
                                                        com.example.ui.components.GlyphGameKind.STRIKE -> strikePitchViewModel.joinRoom(code, profile)
                                                        com.example.ui.components.GlyphGameKind.TICTACTOE -> ticTacToeViewModel.joinRoom(code, profile)
                                                        else -> ludoViewModel.joinRoom(code, profile?.username.orEmpty(), profile?.displayName.orEmpty(), profile?.photoURL.orEmpty())
                                                    }
                                                }
                                            }
                                            com.example.ui.components.GlyphActionTarget.OPEN_UPDATE -> {
                                                com.example.data.UpdateManager.openFromNotification()
                                            }
                                            com.example.ui.components.GlyphActionTarget.OPEN_VAULT,
                                            com.example.ui.components.GlyphActionTarget.NONE -> Unit
                                        }
                                    },
                                    onLongPressGlyphItem = { item -> glyphPeekItemKey = item.key },
                                    onDismissGlyphItem = { item -> com.example.ui.components.GlyphDismissStore.dismiss(item.key) },
                                    glyphGreetingOnOpen = themeSettings.glyphGreetingOnOpen,
                                    glyphAutoSwitchMode = themeSettings.glyphAutoSwitchMode,
                                    glyphMediaSnapshot = glyphMediaSnapshot,
                                    glyphGameSnapshot = glyphGameSnapshot,
                                    glyphVoiceRecSnapshot = glyphVoiceRecSnapshot,
                                    glyphUploadSnapshot = glyphUploadSnapshot,
                                    onGlyphMediaPlayPause = { com.example.data.SoloMusicPlayer.togglePauseResume() },
                                    onGlyphResumeGame = { snap ->
                                        selectedGameHub = when (snap.gameKind) {
                                            com.example.ui.components.GlyphGameKind.SNAKES -> 1
                                            com.example.ui.components.GlyphGameKind.CHESS -> 2
                                            com.example.ui.components.GlyphGameKind.DOTS -> 3
                                            com.example.ui.components.GlyphGameKind.STRIKE -> 4
                                            com.example.ui.components.GlyphGameKind.TICTACTOE -> 5
                                            else -> 0
                                        }
                                        isLudoOverlayOpen = true
                                    },
                                    onGlyphToggleVoiceMute = { com.example.data.VoiceCallManager.toggleMute() },
                                    onGlyphToggleRecordingPause = { com.example.audio.GameAudioRecorder.togglePause(context) },
                                    onGlyphStopRecording = { com.example.audio.GameAudioRecorder.stopAndStage(context) },
                                    onGlyphOpenUpdate = { com.example.data.UpdateManager.openFromNotification() },
                                    onGlyphOpenQuickHub = { mode, _ -> glyphQuickHubMode = mode },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        VerticalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            thickness = 1.dp,
                            modifier = Modifier.fillMaxHeight()
                        )

                        val selectedRoom = activeChat
                        if (selectedRoom != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                MorganChatWindowTheme(
                                    chatTheme = themeSettings.effectiveChatTheme,
                                    updateSystemBars = false
                                ) {
                                    val dmOtherUidExp = if (!selectedRoom.isGroup && !selectedRoom.isDemoChat) {
                                        selectedRoom.participantIds.firstOrNull { it != viewModel.currentUserId }.orEmpty()
                                    } else {
                                        ""
                                    }
                                    val isBlockedByMeExp = dmOtherUidExp.isNotBlank() &&
                                        dmOtherUidExp in currentUser?.blockedUids.orEmpty()
                                    val isBlockedByOtherExp = dmOtherUidExp.isNotBlank() && (
                                        viewModel.currentUserId in activeDmOtherProfile?.blockedUids.orEmpty() ||
                                            dmOtherUidExp in currentUser?.blockedBy.orEmpty()
                                        )
                                    key(selectedRoom.id) {
                                    ConversationPane(
                                        chat = selectedRoom,
                                        currentUserId = viewModel.currentUserId,
                                        messagesState = if (messagesState.chatId == null || messagesState.chatId == selectedRoom.id) messagesState else ActiveMessagesState(isLoading = true),
                                        uploadState = uploadState,
                                        composerTextFlow = viewModel.composerText,
                                        replyTargetFlow = viewModel.replyTarget,
                                        editingTargetFlow = viewModel.editingTarget,
                                        chatTheme = themeSettings.effectiveChatTheme,
                                        onSelectChatTheme = handleSelectChatTheme,
                                        showBackButton = false,
                                        onBack = { viewModel.selectChat(null) },
                                        onComposerTextChanged = { viewModel.updateComposerText(it, targetChatId = selectedRoom.id) },
                                        onSendMessage = { viewModel.sendMessage(targetChatId = selectedRoom.id) },
                                        onLoadOlderMessages = viewModel::loadOlderMessages,
                                        onStartReply = viewModel::startReply,
                                        onCancelReply = viewModel::cancelReply,
                                        onStartEditing = viewModel::startEditing,
                                        onCancelEditing = viewModel::cancelEditing,
                                        onDeleteMessage = viewModel::deleteMessage,
                                        onToggleReaction = viewModel::toggleReaction,
                                        onPinMessage = viewModel::pinMessage,
                                        onUnpinMessage = viewModel::unpinMessage,
                                        onCopyMessage = { viewModel.emitSnackbar(copiedFeedback) },
                                        onCopyCode = { viewModel.emitSnackbar(codeCopiedFeedback) },
                                        onTogglePollVote = viewModel::togglePollVote,
                                        onPickPhotoUris = { uris -> viewModel.sendPhotoUris(context, uris) },
                                        onPickVideoUri = { uri -> viewModel.sendVideoUri(context, uri) },
                                        onPickDocumentUri = { uri -> viewModel.sendDocumentUri(context, uri) },
                                        onCancelUpload = viewModel::cancelUpload,
                                        onRetryUpload = { viewModel.retryLastFailedMediaUpload(context) },
                                        onSendVoiceNote = viewModel::sendVoiceNoteFile,
                                        onSendVideoNote = viewModel::sendVideoNote,
                                        onRetryVideoNote = viewModel::retryVideoNoteUpload,
                                        pendingVideoNotes = viewModel.pendingVideoNoteMessages.collectAsStateWithLifecycle().value[selectedRoom.id].orEmpty(),
                                        videoNoteUploadProgress = viewModel.videoNoteUploadProgress.collectAsStateWithLifecycle().value,
                                        videoNoteUploadFailed = viewModel.videoNoteUploadFailed.collectAsStateWithLifecycle().value,
                                        onOpenPollModal = viewModel::openPollModal,
                                        onOpenDoodleModal = viewModel::openDoodleModal,
                                        onOpenGifPicker = viewModel::openGifPicker,
                                        onOpenPhotoLightbox = { url -> lightboxPhotoUrl = url },
                                        onOpenVideoPlayer = { url -> activeVideoUrl = url },
                                        onShowSnackbar = viewModel::emitSnackbar,
                                        onJoinLudoInvite = handleJoinLudoInvite,
                                        onJoinGameInvite = handleJoinGameInvite,
                                        dmPresence = activeDmPresence,
                                        typingMembers = activeChatTypingMembers,
                                        inChatMembers = activeChatInChatMembers,
                                        onLifecycleResumedChanged = viewModel::setChatScreenResumed,
                                        onVisibleLatest = viewModel::setVisibleLatest,
                                        onClearTypingOnLeave = { viewModel.clearTypingStatus(selectedRoom.id) },
                                        onRetryFailedMessage = { viewModel.retryFailedMessage(it, targetChatId = selectedRoom.id) },
                                        onInviteToLudo = handleInviteActiveChatToLudo,
                                        currentUserDisplayName = currentUserDisplayName,
                                        isSuperAdmin = isCurrentUserAdmin,
                                        allChats = allChats,
                                        onOpenGroupInfo = {
                                            viewModel.ensureDirectoryUsersLoaded()
                                            isGroupInfoOpen = true
                                        },
                                        onDeleteMessageForMe = viewModel::deleteMessageForMe,
                                        onForwardMessage = viewModel::forwardMessage,
                                        onSendMediaBatch = { drafts, caption -> viewModel.sendMediaBatch(context, drafts, caption) },
                                        onDeleteChat = { pendingDeleteChat = selectedRoom },
                                        onOpenChatLockFlow = { chat, mode -> activePinFlow = Triple(chat, mode, false) },
                                        openSearchTrigger = chatSearchTrigger,
                                        startVoiceTrigger = chatVoiceTrigger,
                                        isOtherUserBlockedByMe = isBlockedByMeExp,
                                        isCurrentUserBlockedByOther = isBlockedByOtherExp,
                                        onUnblockOtherUser = {
                                            if (dmOtherUidExp.isNotBlank()) {
                                                viewModel.unblockUser(
                                                    targetUid = dmOtherUidExp,
                                                    targetUsername = activeDmOtherProfile?.username.orEmpty()
                                                )
                                            }
                                        },
                                        onOpenContactProfile = {
                                            if (dmOtherUidExp.isNotBlank()) {
                                                contactProfileUid = dmOtherUidExp
                                            }
                                        },
                                        isChatMuted = selectedRoom.isMutedBy(viewModel.currentUserId),
                                        onToggleMuteChat = { viewModel.toggleMuteChat(selectedRoom) },
                                        connectionStatus = com.example.data.ConnectionRepository.resolveStatus(
                                            myUid = viewModel.currentUserId,
                                            targetUid = dmOtherUidExp,
                                            existingDmPeerUids = existingDmPeerUids,
                                            requestsByPeerUid = chatRequestsByPeerUid,
                                            myFollowingUids = myFollowingUids,
                                            myFollowerUids = myFollowerUids,
                                            isCurrentUserAdmin = isCurrentUserAdmin
                                        ),
                                        isConnectionActionBusy = dmOtherUidExp in busyRequestPeerUids,
                                        peerHandleLabel = activeDmOtherProfile?.handleLabel.orEmpty(),
                                        onSendChatRequest = {
                                            val peer = activeDmOtherProfile ?: viewModel.resolveCachedOrWorldProfile(dmOtherUidExp)
                                                ?: UserProfile(uid = dmOtherUidExp, id = dmOtherUidExp, displayName = selectedRoom.displayTitle(viewModel.currentUserId))
                                            viewModel.sendChatRequest(peer)
                                        },
                                        onCancelChatRequest = { viewModel.cancelChatRequest(dmOtherUidExp) },
                                        onAcceptChatRequest = { viewModel.acceptChatRequest(dmOtherUidExp) },
                                        onDeclineChatRequest = { viewModel.declineChatRequest(dmOtherUidExp) },
                                        onSendTruthDareChallengeMessage = { encoded ->
                                            viewModel.sendTruthDareChallengeMessage(selectedRoom.id, encoded)
                                        },
                                        onSendTruthDareLeaderboardMessage = { encoded ->
                                            viewModel.sendTruthDareLeaderboardMessage(selectedRoom.id, encoded)
                                        },
                                        precomputedMessageList = uiMessageList.takeIf { it.chatId == selectedRoom.id } ?: UiMessageList(),
                                        onMediaPreviewStateChanged = { activeMediaPreviewRequest = it },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    }
                                }
                            }
                        } else {
                            EmptyConversationPane(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
            } else {
                // Single-pane mobile layout with keep-alive pre-mounted root tabs,
                // reusable warm ConversationPane shell, and GPU-only parallax slide transitions.
                val selectedRoom = activeChat
                var lastRenderedRoom by remember { mutableStateOf(selectedRoom) }
                if (selectedRoom != null) {
                    lastRenderedRoom = selectedRoom
                }

                BackHandler(enabled = activeMediaPreviewRequest == null && (selectedRoom != null || activeTab != WorkspaceNavTab.CHATS)) {
                    if (selectedRoom != null) {
                        handleSelectChatDebounced(null)
                    } else {
                        activeTab = WorkspaceNavTab.CHATS
                        viewModel.selectChatFilter(ChatHubFilter.ALL)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Underlying Home Tabs Shell — kept mounted so scroll positions stay intact
                    // and shifts -12% purely on the GPU as any slide-over overlay glides in.
                    val workspacePaneKey = when (activeTab) {
                        WorkspaceNavTab.CHATS -> WorkspacePaneKey.MESSAGES
                        WorkspaceNavTab.WORLD -> WorkspacePaneKey.WORLD
                        WorkspaceNavTab.GROUPS -> WorkspacePaneKey.GROUPS
                        WorkspaceNavTab.PROFILE -> WorkspacePaneKey.PROFILE
                    }
                    val reducedMotion = LocalReducedMotion.current
                    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    val rootSoloState by SoloMusicPlayer.state.collectAsStateWithLifecycle()
                    val rootVoiceState by VoiceCallManager.state.collectAsStateWithLifecycle()
                    var showRootVaultSheet by remember { mutableStateOf(false) }
                    val isRootMiniPlayerVisible = !rootVoiceState.isInVoice &&
                        rootSoloState.isActive &&
                        rootSoloState.activeTrack != null
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = maxRootOverlayProgress()
                                val outOffset = if (isRtl) 6.dp.toPx() else -6.dp.toPx()
                                translationX = if (reducedMotion) 0f else outOffset * p
                                alpha = if (reducedMotion) 1f else (1f - 0.14f * p).coerceIn(0.86f, 1f)
                            }
                    ) {
                        // Keep-Alive Root Tab Engine:
                        // Mount tabs on first visit and retain scroll positions thereafter.
                        CompositionLocalProvider(
                            LocalBottomMiniPlayerPadding provides if (isRootMiniPlayerVisible) 70.dp else 0.dp
                        ) {
                        KeepAliveTabHost(
                            selectedIndex = workspacePaneKey.ordinal,
                            tabCount = WorkspacePaneKey.entries.size,
                            prewarmDelayMs = null,
                            perTabStaggerMs = 150L,
                            modifier = Modifier.fillMaxSize()
                        ) { paneIndex ->
                            when (WorkspacePaneKey.entries[paneIndex]) {
                                WorkspacePaneKey.MESSAGES -> {
                                    ChatListPane(
                                        currentUserId = viewModel.currentUserId,
                                        currentUser = currentUser,
                                        chatsState = chatsState,
                                        selectedChatId = selectedChatId,
                                        themeMode = themeSettings.themeMode,
                                        selectedFilterFlow = viewModel.selectedChatFilter,
                                        homeFilteredListsFlow = viewModel.homeFilteredLists,
                                        onSelectFilter = viewModel::selectChatFilter,
                                        onSelectChat = { id -> handleSelectChatDebounced(id) },
                                        onLongPressChat = { chat -> contextMenuChat = chat },
                                        onOpenNewChat = viewModel::openNewChatModal,
                                        onOpenCreateGroup = {
                                            viewModel.ensureDirectoryUsersLoaded()
                                            isCreateGroupOpen = true
                                        },
                                        onStartDemoChat = viewModel::openDemoAriaChat,
                                        onOpenProfile = { activeTab = WorkspaceNavTab.PROFILE },
                                        onCycleTheme = handleCycleTheme,
                                        hasOngoingLudoRoom = hasOngoingLudoRoom,
                                        onOpenLudo = { isLudoOverlayOpen = true },
                                        onOpenAdminPanel = handleOpenAdminPanel,
                                        onOpenWorld = { handleSelectTab(WorkspaceNavTab.WORLD) },
                                        onlineUserIds = onlineUserIds,
                                        typingByChatIdFlow = viewModel.homeTypingByChatId,
                                        stableUnreadCountFlow = viewModel.stableUnreadFilterCount,
                                        isInteractionEnabled = selectedRoom == null,
                                        activeVoiceByChannel = activeVoiceByChannel,
                                        incomingRequestsCount = incomingChatRequests.size,
                                        onOpenRequestsSheet = { isRequestsSheetOpen = true },
                                        uiChatRows = uiChatRows,
                                        selectedTabIndex = activeTab.ordinal,
                                        showGlyphStrip = themeSettings.showGlyphStrip,
                                        glyphAutoCycle = themeSettings.glyphAutoCycle,
                                        glyphItems = glyphItems,
                                        onTapGlyphItem = { item ->
                                            when (item.actionTarget) {
                                                com.example.ui.components.GlyphActionTarget.OPEN_CHAT -> {
                                                    val cid = item.chatId.orEmpty()
                                                    if (cid.isNotBlank()) handleSelectChatDebounced(cid)
                                                }
                                                com.example.ui.components.GlyphActionTarget.JOIN_ROOM -> {
                                                    val code = item.roomCode.orEmpty().trim().uppercase()
                                                    if (code.isNotBlank()) {
                                                        selectedGameHub = when (item.gameKind) {
                                                            com.example.ui.components.GlyphGameKind.SNAKES -> 1
                                                            com.example.ui.components.GlyphGameKind.CHESS -> 2
                                                            com.example.ui.components.GlyphGameKind.DOTS -> 3
                                                            com.example.ui.components.GlyphGameKind.STRIKE -> 4
                                                            com.example.ui.components.GlyphGameKind.TICTACTOE -> 5
                                                            else -> 0
                                                        }
                                                        isLudoOverlayOpen = true
                                                        val profile = currentUser
                                                        when (item.gameKind) {
                                                            com.example.ui.components.GlyphGameKind.SNAKES -> snakesViewModel.joinOnlineRoom(code, profile?.username.orEmpty(), profile?.displayName.orEmpty(), profile?.photoURL.orEmpty())
                                                            com.example.ui.components.GlyphGameKind.CHESS -> chessViewModel.joinRoom(code, profile)
                                                            com.example.ui.components.GlyphGameKind.DOTS -> dotsViewModel.joinRoom(code, profile)
                                                            com.example.ui.components.GlyphGameKind.STRIKE -> strikePitchViewModel.joinRoom(code, profile)
                                                            com.example.ui.components.GlyphGameKind.TICTACTOE -> ticTacToeViewModel.joinRoom(code, profile)
                                                            else -> ludoViewModel.joinRoom(code, profile?.username.orEmpty(), profile?.displayName.orEmpty(), profile?.photoURL.orEmpty())
                                                        }
                                                    }
                                                }
                                                com.example.ui.components.GlyphActionTarget.OPEN_UPDATE -> {
                                                    com.example.data.UpdateManager.openFromNotification()
                                                }
                                                com.example.ui.components.GlyphActionTarget.OPEN_VAULT -> {
                                                    showRootVaultSheet = true
                                                }
                                                com.example.ui.components.GlyphActionTarget.NONE -> Unit
                                            }
                                        },
                                        onLongPressGlyphItem = { item -> glyphPeekItemKey = item.key },
                                        onDismissGlyphItem = { item -> com.example.ui.components.GlyphDismissStore.dismiss(item.key) },
                                        glyphGreetingOnOpen = themeSettings.glyphGreetingOnOpen,
                                        glyphAutoSwitchMode = themeSettings.glyphAutoSwitchMode,
                                        glyphMediaSnapshot = glyphMediaSnapshot,
                                        glyphGameSnapshot = glyphGameSnapshot,
                                        glyphVoiceRecSnapshot = glyphVoiceRecSnapshot,
                                        glyphUploadSnapshot = glyphUploadSnapshot,
                                        onGlyphMediaPlayPause = { com.example.data.SoloMusicPlayer.togglePauseResume() },
                                        onGlyphResumeGame = { snap ->
                                            selectedGameHub = when (snap.gameKind) {
                                                com.example.ui.components.GlyphGameKind.SNAKES -> 1
                                                com.example.ui.components.GlyphGameKind.CHESS -> 2
                                                com.example.ui.components.GlyphGameKind.DOTS -> 3
                                                com.example.ui.components.GlyphGameKind.STRIKE -> 4
                                                com.example.ui.components.GlyphGameKind.TICTACTOE -> 5
                                                else -> 0
                                            }
                                            isLudoOverlayOpen = true
                                        },
                                        onGlyphToggleVoiceMute = { com.example.data.VoiceCallManager.toggleMute() },
                                        onGlyphToggleRecordingPause = { com.example.audio.GameAudioRecorder.togglePause(context) },
                                        onGlyphStopRecording = { com.example.audio.GameAudioRecorder.stopAndStage(context) },
                                        onGlyphOpenUpdate = { com.example.data.UpdateManager.openFromNotification() },
                                        onGlyphOpenQuickHub = { mode, _ -> glyphQuickHubMode = mode },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                WorkspacePaneKey.WORLD -> {
                                    WorldScreen(
                                        currentUserId = viewModel.currentUserId,
                                        state = worldState,
                                        onlineUserIds = onlineUserIds,
                                        onScreenVisible = viewModel::onWorldTabOpened,
                                        onRefresh = viewModel::refreshWorldUsers,
                                        onLoadMore = viewModel::loadMoreWorldUsers,
                                        onSearchQueryChange = viewModel::updateWorldSearchQuery,
                                        onNewChat = viewModel::openNewChatModal,
                                        onSelectFilter = viewModel::selectWorldFilter,
                                        onStartChatWithUser = { target ->
                                            viewModel.startDirectMessageWithUser(target) {
                                                activeTab = WorkspaceNavTab.CHATS
                                                viewModel.selectChatFilter(ChatHubFilter.ALL)
                                            }
                                        },
                                        onOpenUserProfile = handleOpenUserProfileFull,
                                        onDismissUserProfile = viewModel::dismissWorldUserProfile,
                                        onInviteUserToLudo = handleInviteWorldUserToLudo,
                                        existingDmPeerUids = existingDmPeerUids,
                                        chatRequestsByPeerUid = chatRequestsByPeerUid,
                                        incomingRequests = incomingChatRequests,
                                        myFollowingUids = myFollowingUids,
                                        myFollowerUids = myFollowerUids,
                                        busyRequestPeerUids = busyRequestPeerUids,
                                        onSendChatRequest = viewModel::sendChatRequest,
                                        onCancelChatRequest = viewModel::cancelChatRequest,
                                        onAcceptChatRequest = { uid -> viewModel.acceptChatRequest(uid, openChatAfter = false) },
                                        onDeclineChatRequest = viewModel::declineChatRequest,
                                        onOpenRequestsSheet = { isRequestsSheetOpen = true },
                                        precomputedDisplayedUsers = worldDisplayedUsers,
                                        precomputedOnlineCount = worldOnlineCount,
                                        isCurrentUserAdmin = isCurrentUserAdmin,
                                        selectedTabIndex = activeTab.ordinal,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                WorkspacePaneKey.GROUPS -> {
                                    GroupsScreen(
                                        currentUserId = viewModel.currentUserId,
                                        chatsState = chatsState,
                                        selectedChatId = selectedChatId,
                                        homeFilteredListsFlow = viewModel.homeFilteredLists,
                                        typingByChatIdFlow = viewModel.homeTypingByChatId,
                                        isInteractionEnabled = selectedRoom == null,
                                        onSelectChat = { id -> handleSelectChatDebounced(id) },
                                        onLongPressChat = { chat -> contextMenuChat = chat },
                                        onOpenCreateGroup = {
                                            viewModel.ensureDirectoryUsersLoaded()
                                            isCreateGroupOpen = true
                                        },
                                        selectedTabIndex = activeTab.ordinal,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                WorkspacePaneKey.PROFILE -> {
                                    MagazineProfileScreen(
                                        userProfile = currentUser,
                                        privateDetails = privateDetails,
                                        recentSessions = recentSessions,
                                        chats = allChats,
                                        themeSettings = themeSettings,
                                        isUploadingAvatar = isUploadingAvatar,
                                        isVerifyingGmail = isVerifyingGmail,
                                        onUploadAvatar = { uri -> viewModel.uploadAvatarUri(context, uri) },
                                        onVerifyGmail = { viewModel.requestGmailVerification() },
                                        onCheckGmailStatus = viewModel::checkGmailVerificationStatus,
                                        onEditProfile = viewModel::openProfileModal,
                                        onSelectThemeMode = handleSelectThemeMode,
                                        onSelectChatTheme = handleSelectChatTheme,
                                        onSelectHeaderArtwork = onSelectHeaderArtwork,
                                        onSignOut = handleSignOut,
                                        isAdminModeActive = isCurrentUserAdmin && adminSettings.masterEnabled,
                                        onOpenAdminPanel = handleOpenAdminPanel,
                                        isSavingAccountSetup = isSavingAccountSetup,
                                        accountSetupError = accountSetupError,
                                        onClearAccountSetupError = viewModel::clearAccountSetupError,
                                        onSaveAccountSetupDetails = viewModel::saveAccountSetupDetails,
                                        isUpdatingPassword = isUpdatingPassword,
                                        passwordUpdateError = passwordUpdateError,
                                        onClearPasswordUpdateError = viewModel::clearPasswordUpdateError,
                                        onUpdatePassword = viewModel::updateAccountPassword,
                                        blockedUsers = blockedUsers,
                                        onUnblockUser = { target -> viewModel.unblockUser(target.uid, target.username) },
                                        hoistedOfflineCacheBytes = offlineCacheBytes,
                                        isClearingOfflineCache = isClearingOfflineCache,
                                        onClearOfflineTempCaches = { viewModel.clearOfflineTempCaches(context) },
                                        onOpenChessHub = {
                                            selectedGameHub = 2
                                            isLudoOverlayOpen = true
                                        },
                                        onOpenStrikePitchHub = {
                                            selectedGameHub = 4
                                            isLudoOverlayOpen = true
                                        },
                                        followersCount = currentUser?.followersCount ?: 0,
                                        followingCount = currentUser?.followingCount ?: 0,
                                        onOpenFollowersSheet = { tab ->
                                            currentUser?.let { followersSheetTarget = it to tab }
                                        },
                                        onUpdateQuickBio = viewModel::updateQuickBio,
                                        onToggleShowInWorld = { visible -> viewModel.updateWorldVisibility(context, visible) },
                                        onOpenChatLockFlow = { chat, mode -> activePinFlow = Triple(chat, mode, false) },
                                        onToggleShowGlyphStrip = onToggleShowGlyphStrip,
                                        onToggleGlyphAutoCycle = onToggleGlyphAutoCycle,
                                        onToggleGlyphGreetingOnOpen = onToggleGlyphGreetingOnOpen,
                                        onToggleGlyphAutoSwitchMode = onToggleGlyphAutoSwitchMode,
                                        selectedTabIndex = activeTab.ordinal,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        }

                        // Soft vertical fade scrim behind the floating bottom dock (+ mini-player when active)
                        val dockScrimBg = MorganTheme.colors.canvas
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .zIndex(2f)
                                .fillMaxWidth()
                                .height(if (isRootMiniPlayerVisible) 156.dp else 96.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            dockScrimBg.copy(alpha = 0.92f),
                                            dockScrimBg
                                        )
                                    )
                                )
                        )

                        // Single bottom-anchored stack: Solo Mini-Player sits cleanly ABOVE the bottom nav dock
                        // with zero overlap across all 4 main tabs (Chats, World, Groups, Profile).
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .zIndex(3f)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            if (!rootVoiceState.isInVoice) {
                                SoloMiniPlayerBar(
                                    soloState = rootSoloState,
                                    palette = RoomDjPalette.forCurrentTheme(isChatMidnight = false),
                                    onOpenSheet = {
                                        FeedbackManager.playUiTap()
                                        showRootVaultSheet = true
                                    },
                                    onTogglePauseResume = {
                                        FeedbackManager.playUiTap()
                                        SoloMusicPlayer.togglePauseResume()
                                    },
                                    onStop = {
                                        FeedbackManager.playUiTap()
                                        SoloMusicPlayer.stop()
                                    },
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }

                            FloatingPillNavDock(
                                activeTab = activeTab,
                                onSelectTab = handleSelectTab,
                                onNewChat = viewModel::openNewChatModal,
                                applyNavBarPadding = false
                            )
                        }

                        if (showRootVaultSheet) {
                            RoomDjSheet(
                                djUsername = currentUser?.username?.takeIf { it.isNotBlank() } ?: "member",
                                roomDjState = null,
                                palette = RoomDjPalette.forCurrentTheme(isChatMidnight = false),
                                onDismiss = { showRootVaultSheet = false },
                                initialSource = DjSourceType.VAULT
                            )
                        }
                    }

                    // Subtle 32% dark GPU parallax scrim over Home list while Chat slides in
                    ParallaxOverlayScrim(
                        progress = { chatOverlayProgress.value },
                        maxAlpha = 0.32f,
                        modifier = Modifier.zIndex(1.5f)
                    )

                    // Single Reusable Keep-Alive ConversationPane Shell:
                    // Mounts strictly on first chat tap (zero cold-start cost) and stays warm in RAM
                    // afterwards so switching chats updates activeChatId with zero screen inflation.
                    WarmOverlaySlot(
                        isOpen = selectedRoom != null,
                        prewarmDelayMs = null,
                        disposeWhenClosed = false,
                        slideDistance = 32.dp,
                        scaleFrom = 0.988f,
                        zIndex = 2f,
                        onProgressChanged = { chatOverlayProgress = it },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Strictly pinned by active selectedRoom / matching selectedChatId — NEVER falls back to another chat
                        val roomToShow = selectedRoom
                            ?: if (selectedChatId == null) {
                                lastRenderedRoom ?: WARM_PLACEHOLDER_CHAT_ROOM
                            } else {
                                lastRenderedRoom?.takeIf { it.id == selectedChatId } ?: WARM_PLACEHOLDER_CHAT_ROOM
                            }
                        val pinnedChatId = roomToShow.id
                        MorganChatWindowTheme(
                            chatTheme = themeSettings.effectiveChatTheme,
                            updateSystemBars = selectedRoom != null
                        ) {
                                key(pinnedChatId) {
                                val dmOtherUidCompact = if (!roomToShow.isGroup && !roomToShow.isDemoChat) {
                                    roomToShow.participantIds.firstOrNull { it != viewModel.currentUserId }.orEmpty()
                                } else {
                                    ""
                                }
                                val isBlockedByMeCompact = dmOtherUidCompact.isNotBlank() &&
                                    dmOtherUidCompact in currentUser?.blockedUids.orEmpty()
                                val isBlockedByOtherCompact = dmOtherUidCompact.isNotBlank() && (
                                    viewModel.currentUserId in activeDmOtherProfile?.blockedUids.orEmpty() ||
                                        dmOtherUidCompact in currentUser?.blockedBy.orEmpty()
                                    )
                                ConversationPane(
                                    chat = roomToShow,
                                    currentUserId = viewModel.currentUserId,
                                    messagesState = if (messagesState.chatId == null || messagesState.chatId == roomToShow.id) messagesState else ActiveMessagesState(isLoading = true),
                                    uploadState = uploadState,
                                    composerTextFlow = viewModel.composerText,
                                    replyTargetFlow = viewModel.replyTarget,
                                    editingTargetFlow = viewModel.editingTarget,
                                    chatTheme = themeSettings.effectiveChatTheme,
                                    onSelectChatTheme = handleSelectChatTheme,
                                    showBackButton = true,
                                    onBack = { handleSelectChatDebounced(null) },
                                    onComposerTextChanged = { text ->
                                        if (pinnedChatId != WARM_PLACEHOLDER_CHAT_ROOM.id) {
                                            viewModel.updateComposerText(text, targetChatId = pinnedChatId)
                                        }
                                    },
                                    onSendMessage = {
                                        if (pinnedChatId != WARM_PLACEHOLDER_CHAT_ROOM.id) {
                                            viewModel.sendMessage(targetChatId = pinnedChatId)
                                        }
                                    },
                                    onLoadOlderMessages = viewModel::loadOlderMessages,
                                    onStartReply = viewModel::startReply,
                                    onCancelReply = viewModel::cancelReply,
                                    onStartEditing = viewModel::startEditing,
                                    onCancelEditing = viewModel::cancelEditing,
                                    onDeleteMessage = viewModel::deleteMessage,
                                    onToggleReaction = viewModel::toggleReaction,
                                    onPinMessage = viewModel::pinMessage,
                                    onUnpinMessage = viewModel::unpinMessage,
                                    onCopyMessage = { viewModel.emitSnackbar(copiedFeedback) },
                                    onCopyCode = { viewModel.emitSnackbar(codeCopiedFeedback) },
                                    onTogglePollVote = viewModel::togglePollVote,
                                    onPickPhotoUris = { uris -> viewModel.sendPhotoUris(context, uris) },
                                    onPickVideoUri = { uri -> viewModel.sendVideoUri(context, uri) },
                                    onPickDocumentUri = { uri -> viewModel.sendDocumentUri(context, uri) },
                                    onCancelUpload = viewModel::cancelUpload,
                                    onRetryUpload = { viewModel.retryLastFailedMediaUpload(context) },
                                    onSendVoiceNote = viewModel::sendVoiceNoteFile,
                                    onSendVideoNote = viewModel::sendVideoNote,
                                    onRetryVideoNote = viewModel::retryVideoNoteUpload,
                                    pendingVideoNotes = viewModel.pendingVideoNoteMessages.collectAsStateWithLifecycle().value[pinnedChatId].orEmpty(),
                                    videoNoteUploadProgress = viewModel.videoNoteUploadProgress.collectAsStateWithLifecycle().value,
                                    videoNoteUploadFailed = viewModel.videoNoteUploadFailed.collectAsStateWithLifecycle().value,
                                    onOpenPollModal = viewModel::openPollModal,
                                    onOpenDoodleModal = viewModel::openDoodleModal,
                                    onOpenGifPicker = viewModel::openGifPicker,
                                    onOpenPhotoLightbox = { url -> lightboxPhotoUrl = url },
                                    onOpenVideoPlayer = { url -> activeVideoUrl = url },
                                    onShowSnackbar = viewModel::emitSnackbar,
                                    onJoinLudoInvite = handleJoinLudoInvite,
                                    onJoinGameInvite = handleJoinGameInvite,
                                    dmPresence = activeDmPresence,
                                    typingMembers = activeChatTypingMembers,
                                    inChatMembers = activeChatInChatMembers,
                                    onLifecycleResumedChanged = viewModel::setChatScreenResumed,
                                    onVisibleLatest = viewModel::setVisibleLatest,
                                    onClearTypingOnLeave = { viewModel.clearTypingStatus(pinnedChatId) },
                                    onRetryFailedMessage = { msgId ->
                                        if (pinnedChatId != WARM_PLACEHOLDER_CHAT_ROOM.id) {
                                            viewModel.retryFailedMessage(msgId, targetChatId = pinnedChatId)
                                        }
                                    },
                                    onInviteToLudo = handleInviteActiveChatToLudo,
                                    currentUserDisplayName = currentUserDisplayName,
                                    isSuperAdmin = isCurrentUserAdmin,
                                    allChats = allChats,
                                    onOpenGroupInfo = {
                                        viewModel.ensureDirectoryUsersLoaded()
                                        isGroupInfoOpen = true
                                    },
                                    onDeleteMessageForMe = viewModel::deleteMessageForMe,
                                    onForwardMessage = viewModel::forwardMessage,
                                    onSendMediaBatch = { drafts, caption -> viewModel.sendMediaBatch(context, drafts, caption) },
                                    onDeleteChat = { pendingDeleteChat = roomToShow },
                                    onOpenChatLockFlow = { chat, mode -> activePinFlow = Triple(chat, mode, false) },
                                    openSearchTrigger = chatSearchTrigger,
                                    startVoiceTrigger = chatVoiceTrigger,
                                    isOtherUserBlockedByMe = isBlockedByMeCompact,
                                    isCurrentUserBlockedByOther = isBlockedByOtherCompact,
                                    onUnblockOtherUser = {
                                        if (dmOtherUidCompact.isNotBlank()) {
                                            viewModel.unblockUser(
                                                targetUid = dmOtherUidCompact,
                                                targetUsername = activeDmOtherProfile?.username.orEmpty()
                                            )
                                        }
                                    },
                                    onOpenContactProfile = {
                                        if (dmOtherUidCompact.isNotBlank()) {
                                            contactProfileUid = dmOtherUidCompact
                                        }
                                    },
                                    isChatMuted = roomToShow.isMutedBy(viewModel.currentUserId),
                                    onToggleMuteChat = { viewModel.toggleMuteChat(roomToShow) },
                                    connectionStatus = com.example.data.ConnectionRepository.resolveStatus(
                                        myUid = viewModel.currentUserId,
                                        targetUid = dmOtherUidCompact,
                                        existingDmPeerUids = existingDmPeerUids,
                                        requestsByPeerUid = chatRequestsByPeerUid,
                                        myFollowingUids = myFollowingUids,
                                        myFollowerUids = myFollowerUids,
                                        isCurrentUserAdmin = isCurrentUserAdmin
                                    ),
                                    isConnectionActionBusy = dmOtherUidCompact in busyRequestPeerUids,
                                    peerHandleLabel = activeDmOtherProfile?.handleLabel.orEmpty(),
                                    onSendChatRequest = {
                                        val peer = activeDmOtherProfile ?: viewModel.resolveCachedOrWorldProfile(dmOtherUidCompact)
                                            ?: UserProfile(uid = dmOtherUidCompact, id = dmOtherUidCompact, displayName = roomToShow.displayTitle(viewModel.currentUserId))
                                        viewModel.sendChatRequest(peer)
                                    },
                                    onCancelChatRequest = { viewModel.cancelChatRequest(dmOtherUidCompact) },
                                    onAcceptChatRequest = { viewModel.acceptChatRequest(dmOtherUidCompact) },
                                    onDeclineChatRequest = { viewModel.declineChatRequest(dmOtherUidCompact) },
                                    onSendTruthDareChallengeMessage = { encoded ->
                                        viewModel.sendTruthDareChallengeMessage(roomToShow.id, encoded)
                                    },
                                    onSendTruthDareLeaderboardMessage = { encoded ->
                                        viewModel.sendTruthDareLeaderboardMessage(roomToShow.id, encoded)
                                    },
                                    precomputedMessageList = uiMessageList.takeIf { it.chatId == roomToShow.id } ?: UiMessageList(),
                                    onMediaPreviewStateChanged = { activeMediaPreviewRequest = it },
                                    modifier = Modifier.fillMaxSize()
                                )
                                }
                        }
                    }
                }
            }
        }

        // GPU-only dimming scrim beneath secondary full-screen overlays (Games Hub, Games, Admin, Profiles)
        ParallaxOverlayScrim(
            progress = maxNonChatOverlayProgress,
            maxAlpha = 0.28f,
            modifier = Modifier.zIndex(2.5f)
        )

        // Connectivity/sync banners intentionally omitted so background sync stays completely silent.

        val activeLudoStatus = ludoBoardState.meta?.status
        val inActiveLudoMatch = ludoBoardState.activeRoomCode != null &&
            (ludoBoardState.isMatchEntered || activeLudoStatus == LudoRoomStatus.PLAYING || activeLudoStatus == LudoRoomStatus.FINISHED)
        val hasActiveOnlineGame = chessUiState.activeRoomCode != null ||
            dotsUiState.activeRoomCode != null ||
            strikePitchUiState.activeRoomCode != null ||
            strikePitchLaunchConfig != null ||
            tttUiState.activeRoomCode != null ||
            inActiveLudoMatch ||
            isSnakesBoardActive

        // On-Demand Games Hub (LudoLobbyScreen — mounts only when open, disposes cleanly when closed)
        WarmOverlaySlot(
            isOpen = isLudoOverlayOpen && !hasActiveOnlineGame,
            prewarmDelayMs = null,
            disposeWhenClosed = true,
            slideFraction = 0.14f,
            scaleFrom = 0.982f,
            zIndex = 3f,
            onProgressChanged = { gamesHubOverlayProgress = it },
            modifier = Modifier.fillMaxSize()
        ) {
            BackHandler(enabled = LocalWarmOverlayActive.current) {
                isLudoOverlayOpen = false
            }
            val ludoTopChampions by ludoViewModel.topChampions.collectAsStateWithLifecycle()
            val ludoWaitingChat by ludoViewModel.chatMessages.collectAsStateWithLifecycle()
            val ludoRivalryText by ludoViewModel.activeRivalryText.collectAsStateWithLifecycle()
            LudoLobbyScreen(
                currentUser = currentUser,
                currentUserId = viewModel.currentUserId,
                lobbyState = ludoLobbyState,
                boardState = ludoBoardState,
                availableChats = allChats,
                topChampions = ludoTopChampions,
                rivalryBadgeText = ludoRivalryText,
                selectedGameHub = selectedGameHub,
                onSelectGameHub = { hub ->
                    selectedGameHub = hub
                    if (hub == 1) snakesViewModel.ensureDiceEngineListening()
                },
                snakesLobbyState = snakesLobbyState,
                snakesUiState = snakesUiState,
                onSnakesSelectMaxPlayers = snakesViewModel::selectMaxPlayers,
                onSnakesSelectMode = snakesViewModel::selectMode,
                onSnakesSelectGameMode = snakesViewModel::selectGameMode,
                onSnakesSelectRuleset = snakesViewModel::selectRuleset,
                onSnakesSelectTheme = snakesViewModel::selectTheme,
                onSnakesJoinCodeChanged = snakesViewModel::updateJoinCode,
                onSnakesCreateRoom = {
                    val profile = currentUser
                    snakesViewModel.createOnlineRoom(
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty()
                    )
                },
                onSnakesJoinRoom = {
                    val profile = currentUser
                    snakesViewModel.joinOnlineRoom(
                        rawCode = snakesLobbyState.joinCodeInput,
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty()
                    )
                },
                onSnakesStartSoloVsBot = {
                    val profile = currentUser
                    snakesViewModel.startSoloVsBot(
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty()
                    )
                },
                onSnakesStartLocalPassAndPlay = {
                    val profile = currentUser
                    snakesViewModel.startLocalPassAndPlay(
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty()
                    )
                },
                onSnakesStartMatch = {
                    snakesViewModel.startOnlineMatch(currentUser?.username.orEmpty())
                },
                onSnakesLeaveRoom = {
                    snakesViewModel.leaveRoom(currentUser?.username.orEmpty())
                },
                onSnakesSendInviteToChat = { chatId, roomCode ->
                    val normalized = roomCode.trim().uppercase()
                    val snakesMeta = snakesUiState.room?.meta?.let { "${it.mode.label} · ${it.maxPlayers}P" }.orEmpty()
                    viewModel.sendSnakesInviteToChat(chatId, normalized, metaLabel = snakesMeta)
                    val targetChat = allChats.firstOrNull { it.id == chatId }
                    if (targetChat != null) {
                        snakesViewModel.sendInvites(
                            targetUids = targetChat.participantIds,
                            fromName = currentUserDisplayName.ifBlank { "Friend" }
                        )
                    }
                },
                onSnakesSendChatMessage = snakesViewModel::sendChatMessage,
                ludoWaitingChatMessages = ludoWaitingChat,
                onLudoSendWaitingChat = { text, stickerId ->
                    val payload = if (stickerId.isNotBlank()) stickerId else text
                    if (payload.isNotBlank()) {
                        ludoViewModel.sendInGameChat(payload, isQuickEmoji = false)
                    }
                },
                chessLobbyState = chessLobbyState,
                onChessSelectTimeControl = chessViewModel::selectTimeControl,
                onChessSelectTheme = chessViewModel::selectTheme,
                onChessSelectPreferredSide = chessViewModel::selectPreferredSide,
                onChessJoinCodeChanged = chessViewModel::onJoinCodeChanged,
                onChessCreateRoom = { chessViewModel.createRoom(currentUser) },
                onChessStartLocalPassAndPlay = { chessViewModel.startLocalPassAndPlay(currentUser) },
                onChessJoinRoom = { code -> chessViewModel.joinRoom(code, currentUser) },
                onChessDismissError = chessViewModel::clearError,
                dotsLobbyState = dotsLobbyState,
                onDotsSelectGridSize = dotsViewModel::selectGridSize,
                onDotsSelectMaxPlayers = dotsViewModel::selectMaxPlayers,
                onDotsSelectTheme = dotsViewModel::selectTheme,
                onDotsJoinCodeChanged = dotsViewModel::onJoinCodeChanged,
                onDotsCreateRoom = { dotsViewModel.createRoom(currentUser) },
                onDotsStartLocalPassAndPlay = { dotsViewModel.startLocalPassAndPlay(currentUser) },
                onDotsJoinRoom = { code -> dotsViewModel.joinRoom(code, currentUser) },
                onDotsDismissError = dotsViewModel::clearError,
                strikePitchLobbyState = strikePitchLobbyState,
                onStrikePitchJoinCodeChanged = strikePitchViewModel::onJoinCodeChanged,
                onStrikePitchCreateRoom = { stadium, matchFormat, p1Club, p2Club, p1Kit, p2Kit, powerUps ->
                    strikePitchViewModel.createRoom(
                        user = currentUser,
                        stadium = stadium,
                        matchFormat = matchFormat,
                        p1Club = p1Club,
                        p2Club = p2Club,
                        p1Kit = p1Kit,
                        p2Kit = p2Kit,
                        powerUpsEnabled = powerUps
                    )
                },
                onStrikePitchJoinRoom = { code, preferredClub, preferredKit ->
                    strikePitchViewModel.joinRoom(
                        rawCode = code,
                        user = currentUser,
                        preferredClub = preferredClub,
                        preferredKit = preferredKit
                    )
                },
                onStrikePitchDismissError = strikePitchViewModel::clearError,
                onLaunchStrikePitch = { cfg -> strikePitchLaunchConfig = cfg },
                tttLobbyState = tttLobbyState,
                onTttSelectBoardSize = ticTacToeViewModel::selectBoardSize,
                onTttSelectWinLength = ticTacToeViewModel::selectWinLength,
                onTttSelectSeriesLength = ticTacToeViewModel::selectSeriesLength,
                onTttSelectFirstTurnMode = ticTacToeViewModel::selectFirstTurnMode,
                onTttSelectDifficulty = ticTacToeViewModel::selectDifficulty,
                onTttJoinCodeChanged = ticTacToeViewModel::onJoinCodeChanged,
                onTttCreateRoom = { ticTacToeViewModel.createRoom(currentUser) },
                onTttStartSolo = { diff -> ticTacToeViewModel.startSolo(currentUser, diff) },
                onTttJoinRoom = { code -> ticTacToeViewModel.joinRoom(code, currentUser) },
                onTttDismissError = ticTacToeViewModel::clearError,
                onBack = { isLudoOverlayOpen = false },
                onSelectMaxPlayers = ludoViewModel::selectMaxPlayers,
                onSelectGameMode = ludoViewModel::selectGameMode,
                onSelectRules = ludoViewModel::selectRules,
                onApplyRulesPreset = ludoViewModel::applyRulesPreset,
                onUpdateWaitingRoomRules = ludoViewModel::updateWaitingRoomRules,
                onToggleCustomDiceForAll = ludoViewModel::setAllowCustomDiceForAll,
                onJoinCodeChanged = ludoViewModel::updateJoinCode,
                onCreateRoom = {
                    val profile = currentUser
                    ludoViewModel.createRoom(
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty()
                    )
                },
                onJoinRoom = {
                    val profile = currentUser
                    ludoViewModel.joinRoom(
                        rawCode = ludoLobbyState.joinCodeInput,
                        username = profile?.username.orEmpty(),
                        displayName = profile?.displayName.orEmpty(),
                        photoUrl = profile?.photoURL.orEmpty()
                    )
                },
                onStartMatch = ludoViewModel::startMatch,
                onLeaveRoom = ludoViewModel::leaveRoom,
                onLudoAssignColor = ludoViewModel::assignPlayerColor,
                onLudoSwapPlayers = ludoViewModel::swapPlayersPositionAndColor,
                onLudoToggleFirstTurnMode = ludoViewModel::toggleFirstTurnMode,
                onLudoRemovePlayer = ludoViewModel::removePlayerByHost,
                onSnakesAssignColor = snakesViewModel::assignPlayerColor,
                onSnakesMoveSeat = snakesViewModel::movePlayerToSeat,
                onSnakesSwapPlayers = { a, b -> snakesViewModel.swapPlayersPositionAndColor(a, b, swapColors = true) },
                onSnakesToggleFirstTurnMode = snakesViewModel::toggleFirstTurnMode,
                onSnakesRemovePlayer = snakesViewModel::removePlayerByHost,
                onSendInviteToChat = { chatId, roomCode ->
                    val normalized = roomCode.trim().uppercase()
                    val ludoMeta = ludoBoardState.meta?.let { "${it.maxPlayers}P" }.orEmpty()
                    viewModel.sendLudoInviteToChat(chatId, normalized, metaLabel = ludoMeta)
                    val targetChat = allChats.firstOrNull { it.id == chatId }
                    if (targetChat != null) {
                        ludoViewModel.sendDirectLudoInvites(
                            targetUids = targetChat.participantIds,
                            roomCode = normalized,
                            fromName = currentUserDisplayName.ifBlank { "Friend" }
                        )
                    }
                },
                onCopyCodeFeedback = {
                    viewModel.emitSnackbar(ludoCodeCopiedMsg)
                },
                onOpenSoloTestSetup = { showSoloLudoSetupSheet = true },
                onRetryRoom = ludoViewModel::retryActiveRoom,
                onBackToLobby = ludoViewModel::dismissRoomErrorToLobby,
                onDismissDebugBanner = ludoViewModel::dismissDebugBanner,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Dedicated GPU-only Active Live Game Container (Chess / Dots / Ludo / Snakes)
        // Assets are pre-baked in AssetVaultManager; game engine cleanly disposes when match exits.
        WarmGameOverlaySlot(
            isOpen = isLudoOverlayOpen && hasActiveOnlineGame,
            zIndex = 4f,
            onProgressChanged = { activeGameOverlayProgress = it },
            modifier = Modifier.fillMaxSize()
        ) {
            BackHandler(enabled = LocalWarmOverlayActive.current) {
                if (strikePitchLaunchConfig != null) {
                    strikePitchLaunchConfig = null
                } else {
                    isLudoOverlayOpen = false
                }
            }
            val shownStrikePitchConfig = retainDuringExit(strikePitchLaunchConfig)
            val shownStrikePitchUiState = retainDuringExit(strikePitchUiState)
            val shownTttUiState = retainDuringExit(tttUiState)
            val shownChessUiState = retainDuringExit(chessUiState)
            val shownDotsUiState = retainDuringExit(dotsUiState)
            val shownLudoBoardState = retainDuringExit(ludoBoardState)
            val shownSnakesUiState = retainDuringExit(snakesUiState)
            val shownInActiveLudoMatch = retainDuringExit(inActiveLudoMatch)
            val shownIsSnakesBoardActive = retainDuringExit(isSnakesBoardActive)
            if (shownTttUiState.activeRoomCode != null) {
                val safeActorName = currentUserDisplayName.ifBlank { "Player" }
                com.example.tictactoe.TicTacToeGameScreen(
                    uiState = shownTttUiState,
                    currentUserId = viewModel.currentUserId,
                    currentUserName = safeActorName,
                    availableChats = allChats,
                    directoryUsers = directoryUsers,
                    onCellTap = ticTacToeViewModel::tapCell,
                    onAdvanceRound = ticTacToeViewModel::advanceRound,
                    onRematchSeries = ticTacToeViewModel::rematchSeries,
                    onUpdateHostConfig = ticTacToeViewModel::updateHostConfig,
                    onSwapSides = ticTacToeViewModel::swapSides,
                    onUpdatePlayerColor = ticTacToeViewModel::updatePlayerColor,
                    onStartMatch = ticTacToeViewModel::startMatch,
                    onOfferDraw = { ticTacToeViewModel.sendOfferDraw(safeActorName) },
                    onOfferResign = { ticTacToeViewModel.sendOfferResign(safeActorName) },
                    onCancelOffer = ticTacToeViewModel::cancelOffer,
                    onRespondOffer = { accept -> ticTacToeViewModel.respondToOffer(safeActorName, accept) },
                    onSendChatMessage = { text, stickerId ->
                        ticTacToeViewModel.sendChatMessage(safeActorName, text, stickerId)
                    },
                    onSendReaction = ticTacToeViewModel::sendReaction,
                    onSendDirectInvite = { targetUid ->
                        ticTacToeViewModel.sendDirectInvite(targetUid, safeActorName)
                    },
                    onSendInviteToChat = { chatId, roomCode, metaLabel ->
                        viewModel.sendTicTacToeInviteToChat(chatId, roomCode, metaLabel = metaLabel)
                        val targetChat = allChats.firstOrNull { it.id == chatId }
                        targetChat?.participantIds
                            ?.filter { it.isNotBlank() && it != viewModel.currentUserId }
                            ?.forEach { uid ->
                                ticTacToeViewModel.sendDirectInvite(uid, safeActorName)
                            }
                    },
                    onLeaveRoom = { ticTacToeViewModel.leaveOrCloseRoom() },
                    onMinimizeToChat = { isLudoOverlayOpen = false },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (shownStrikePitchConfig != null) {
                com.example.strikepitch.StrikePitchGameScreen(
                    launchConfig = shownStrikePitchConfig,
                    onExit = { strikePitchLaunchConfig = null },
                    currentUserId = viewModel.currentUserId,
                    currentUserName = currentUserDisplayName.ifBlank { "Player" },
                    onRecordStats = strikePitchViewModel::recordMatchResult,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (shownStrikePitchUiState.activeRoomCode != null) {
                val safeActorName = currentUserDisplayName.ifBlank { "Player" }
                com.example.strikepitch.StrikePitchOnlineOverlay(
                    uiState = shownStrikePitchUiState,
                    repository = strikePitchViewModel.repository,
                    currentUserId = viewModel.currentUserId,
                    currentUserName = safeActorName,
                    availableChats = allChats,
                    directoryUsers = directoryUsers,
                    onStartMatch = strikePitchViewModel::startMatch,
                    onSwitchClubKit = strikePitchViewModel::switchMyClubKit,
                    onSendChatMessage = { text, stickerId ->
                        strikePitchViewModel.sendChatMessage(
                            text = text,
                            senderName = safeActorName,
                            stickerId = stickerId
                        )
                    },
                    onSendReaction = strikePitchViewModel::sendReaction,
                    onSendInviteToChat = { chatId, roomCode ->
                        val cleanCode = com.example.strikepitch.StrikePitchRepository.normalizeCode(roomCode)
                        val strikeMeta = strikePitchUiState.room?.meta?.stadiumEnum?.label ?: "2P Online"
                        viewModel.sendStrikePitchInviteToChat(chatId, cleanCode, metaLabel = strikeMeta)
                        val targetChat = allChats.firstOrNull { it.id == chatId }
                        targetChat?.participantIds
                            ?.filter { it.isNotBlank() && it != viewModel.currentUserId }
                            ?.forEach { uid ->
                                strikePitchViewModel.sendDirectInvite(
                                    targetUid = uid,
                                    fromName = safeActorName
                                )
                            }
                    },
                    onSendDirectInvite = { targetUid ->
                        strikePitchViewModel.sendDirectInvite(
                            targetUid = targetUid,
                            fromName = safeActorName
                        )
                    },
                    onFinishOnlineMatch = strikePitchViewModel::finishMatch,
                    onRequestRematch = strikePitchViewModel::requestRematch,
                    onRecordStats = strikePitchViewModel::recordMatchResult,
                    onPingMeasured = strikePitchViewModel::updatePingMs,
                    onMinimizeToChat = { isLudoOverlayOpen = false },
                    onLeaveRoom = { strikePitchViewModel.leaveRoom(safeActorName) },
                    onCopyCodeFeedback = { viewModel.emitSnackbar("Room code copied!") },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (shownChessUiState.activeRoomCode != null) {
                com.example.chess.ChessGameScreen(
                    uiState = shownChessUiState,
                    currentUserId = viewModel.currentUserId,
                    currentUserName = currentUserDisplayName.ifBlank { "Player" },
                    availableChats = allChats,
                    directoryUsers = directoryUsers,
                    onMakeMove = chessViewModel::makeMove,
                    onClaimTimeout = chessViewModel::claimTimeout,
                    onOfferDraw = chessViewModel::offerDraw,
                    onRespondToDraw = chessViewModel::respondToDraw,
                    onCancelPendingOffer = chessViewModel::cancelPendingOffer,
                    onRespondToOffer = chessViewModel::respondToPendingOffer,
                    onResign = chessViewModel::resign,
                    onClearError = chessViewModel::clearError,
                    onRequestRematch = chessViewModel::requestRematch,
                    onSendReaction = chessViewModel::sendReaction,
                    onUpdateWaitingTimeControl = chessViewModel::updateWaitingTimeControl,
                    onSwapWaitingSides = chessViewModel::swapSides,
                    onStartWaitingMatch = chessViewModel::startMatch,
                    onSendChatMessage = { text, stickerId, replyTo ->
                        chessViewModel.sendChatMessage(
                            text = text,
                            senderName = currentUserDisplayName.ifBlank { "Player" },
                            stickerId = stickerId,
                            replyTo = replyTo
                        )
                    },
                    onSendDirectInvite = { targetUid ->
                        chessViewModel.sendDirectInvite(
                            targetUid = targetUid,
                            fromName = currentUserDisplayName.ifBlank { "Friend" }
                        )
                        viewModel.emitSnackbar("Chess invite sent!")
                    },
                    onSendInviteToChat = { chatId, roomCode ->
                        val normalized = roomCode.trim().uppercase()
                        val chessMeta = chessUiState.room?.meta?.timeControlEnum?.label.orEmpty()
                        viewModel.sendChessInviteToChat(chatId, normalized, metaLabel = chessMeta)
                        val targetChat = allChats.firstOrNull { it.id == chatId }
                        targetChat?.participantIds
                            ?.filter { it.isNotBlank() && it != viewModel.currentUserId }
                            ?.forEach { uid ->
                                chessViewModel.sendDirectInvite(
                                    targetUid = uid,
                                    fromName = currentUserDisplayName.ifBlank { "Friend" }
                                )
                            }
                    },
                    onMinimizeToChat = { isLudoOverlayOpen = false },
                    onLeaveRoom = {
                        chessViewModel.leaveRoom(currentUserDisplayName.ifBlank { "Player" })
                    },
                    onPrepFinished = chessViewModel::resetTurnClockAfterPrep,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (shownDotsUiState.activeRoomCode != null) {
                val dotsCode = shownDotsUiState.activeRoomCode.orEmpty()
                val dotsRoom = shownDotsUiState.room
                val dotsIsPlaying = dotsRoom?.meta?.statusEnum == com.example.dots.DotsRoomStatus.PLAYING
                var dotsPrepDone by remember(dotsCode, dotsRoom?.meta?.createdAt) { mutableStateOf(false) }
                DisposableEffect(dotsCode) {
                    onDispose {
                        com.example.games.ScopedGameAssetLoader.release(com.example.games.MorganGameKind.DOTS)
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    com.example.dots.DotsGameScreen(
                        uiState = shownDotsUiState,
                        currentUserId = viewModel.currentUserId,
                        currentUserName = currentUserDisplayName.ifBlank { "Player" },
                        availableChats = allChats,
                        directoryUsers = directoryUsers,
                        onStartMatch = dotsViewModel::startMatch,
                        onDrawEdge = dotsViewModel::drawEdge,
                        onRequestRematch = dotsViewModel::requestRematch,
                        onSendReaction = dotsViewModel::sendReaction,
                        onSendChatMessage = { text, stickerId ->
                            dotsViewModel.sendChatMessage(
                                text = text,
                                senderName = currentUserDisplayName.ifBlank { "Player" },
                                stickerId = stickerId
                            )
                        },
                        onSendDirectInvite = { targetUid ->
                            dotsViewModel.sendDirectInvite(
                                targetUid = targetUid,
                                fromName = currentUserDisplayName.ifBlank { "Friend" }
                            )
                            viewModel.emitSnackbar("Dots & Boxes invite sent!")
                        },
                        onSendInviteToChat = { chatId, roomCode ->
                            val normalized = roomCode.trim().uppercase()
                            val dotsMeta = dotsUiState.room?.meta?.let { "${it.gridSizeEnum.shortBadge} · ${it.maxPlayers}P" }.orEmpty()
                            viewModel.sendDotsInviteToChat(chatId, normalized, metaLabel = dotsMeta)
                            val targetChat = allChats.firstOrNull { it.id == chatId }
                            targetChat?.participantIds
                                ?.filter { it.isNotBlank() && it != viewModel.currentUserId }
                                ?.forEach { uid ->
                                    dotsViewModel.sendDirectInvite(
                                        targetUid = uid,
                                        fromName = currentUserDisplayName.ifBlank { "Friend" }
                                    )
                                }
                        },
                        onMinimizeToChat = { isLudoOverlayOpen = false },
                        onLeaveRoom = {
                            dotsViewModel.leaveRoom(currentUserDisplayName.ifBlank { "Player" })
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (dotsIsPlaying && !dotsPrepDone && dotsCode.isNotBlank()) {
                        com.example.games.GamePrepOverlay(
                            gameKind = com.example.games.MorganGameKind.DOTS,
                            myUid = viewModel.currentUserId,
                            activePlayerUids = dotsRoom?.players?.keys?.toList().orEmpty(),
                            rtdbReadyPath = "dotsRooms/$dotsCode/readyPlayers",
                            onPrepComplete = { dotsPrepDone = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else if (shownInActiveLudoMatch) {
                val ludoRivalryText by ludoViewModel.activeRivalryText.collectAsStateWithLifecycle()
                val ludoCode = shownLudoBoardState.activeRoomCode.orEmpty()
                var ludoPrepDone by remember(ludoCode) { mutableStateOf(false) }
                DisposableEffect(ludoCode) {
                    onDispose {
                        com.example.games.ScopedGameAssetLoader.release(com.example.games.MorganGameKind.LUDO)
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    LudoGameScreen(
                        currentUserId = viewModel.currentUserId,
                        boardState = shownLudoBoardState,
                        chatMessagesFlow = ludoViewModel.chatMessages,
                        isChatExpandedFlow = ludoViewModel.isChatExpanded,
                        unreadCountFlow = ludoViewModel.unreadChatCount,
                        reactionBubblesFlow = ludoViewModel.reactionBubbles,
                        queuedDiceFlow = ludoViewModel.queuedDice,
                        isAdminDockExpandedFlow = ludoViewModel.isAdminDockExpanded,
                        adminOverridesFlow = ludoViewModel.adminOverrides,
                        activeSoundboardEventFlow = ludoViewModel.activeSoundboardEvent,
                        rivalryBadgeText = ludoRivalryText,
                        isAdmin = isCurrentUserAdmin,
                        adminSettings = adminSettings,
                        isMuted = ludoMuted,
                        onMinimizeToChats = { isLudoOverlayOpen = false },
                        onToggleMute = ludoViewModel::toggleMute,
                        onRollDice = ludoViewModel::onRollDiceTapped,
                        onTokenTapped = ludoViewModel::onTokenTapped,
                        onActivateReadyCard = ludoViewModel::activateReadyCard,
                        onChooseTwinDie = ludoViewModel::chooseTwinDie,
                        onApplyNudge = ludoViewModel::applyNudge,
                        onToggleChatExpanded = ludoViewModel::toggleChatExpanded,
                        onSendQuickReaction = { reaction ->
                            ludoViewModel.sendInGameChat(reaction, isQuickEmoji = true)
                        },
                        onSendBoardReaction = ludoViewModel::sendBoardReaction,
                        onSendSoundboardSting = ludoViewModel::triggerSoundboardSting,
                        onSendChatMessage = { text ->
                            ludoViewModel.sendInGameChat(text, isQuickEmoji = false)
                        },
                        onSendChatMessageWithReply = { text, replySender, replyPreview ->
                            ludoViewModel.sendInGameChat(
                                text = text,
                                isQuickEmoji = false,
                                replyToSender = replySender,
                                replyToPreview = replyPreview
                            )
                        },
                        onToggleAdminDock = ludoViewModel::toggleAdminDockExpanded,
                        onCloseAdminDock = { ludoViewModel.setAdminDockExpanded(false) },
                        onQueueDice = ludoViewModel::queueDice,
                        onToggleAdminAutoLucky = { enabled ->
                            scope.launch { adminPreferences.setAutoLuckyEnabled(enabled) }
                        },
                        onToggleAdminTokenShield = { enabled ->
                            ludoViewModel.setAdminTokenShield(enabled)
                            scope.launch { adminPreferences.setTokenShieldEnabled(enabled) }
                        },
                        onToggleAdminNoTripleSix = { enabled ->
                            scope.launch { adminPreferences.setNoTripleSixPenalty(enabled) }
                        },
                        onSetOpponentNextDice = ludoViewModel::setOpponentNextDice,
                        onForceUnlockAdminToken = ludoViewModel::forceUnlockAdminToken,
                        onGrantAdminExtraTurn = ludoViewModel::grantAdminExtraTurn,
                        onJumpAdminTokenHome = ludoViewModel::jumpAdminTokenHome,
                        onPanicPlayNormal = handlePanicPlayNormal,
                        onRemovePlayer = ludoViewModel::removePlayerByHost,
                        onUiTurnAnimatingChanged = ludoViewModel::setUiTurnAnimating,
                        onRematch = ludoViewModel::requestRematch,
                        onLeaveRoom = ludoViewModel::leaveRoom,
                        onRetryRoom = ludoViewModel::retryActiveRoom,
                        onBackToLobby = ludoViewModel::dismissRoomErrorToLobby,
                        onDismissDebugBanner = ludoViewModel::dismissDebugBanner,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (!ludoPrepDone && ludoCode.isNotBlank()) {
                        com.example.games.GamePrepOverlay(
                            gameKind = com.example.games.MorganGameKind.LUDO,
                            myUid = viewModel.currentUserId,
                            activePlayerUids = shownLudoBoardState.players.keys.toList(),
                            rtdbReadyPath = "ludoRooms/$ludoCode/readyPlayers",
                            onPrepComplete = { ludoPrepDone = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else if (shownIsSnakesBoardActive) {
                val snakesRoom = shownSnakesUiState.room
                val snakesCode = snakesRoom?.meta?.roomCode.orEmpty()
                val snakesKey = if (shownSnakesUiState.isSoloMode) "solo_${snakesRoom?.meta?.createdAt ?: 0L}" else snakesCode
                var snakesPrepDone by remember(snakesKey) { mutableStateOf(false) }
                DisposableEffect(snakesKey) {
                    onDispose {
                        com.example.games.ScopedGameAssetLoader.release(com.example.games.MorganGameKind.SNAKES)
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    com.example.snakes.SnakesGameScreen(
                        currentUserId = viewModel.currentUserId,
                        uiState = shownSnakesUiState,
                        onRollDice = {
                            snakesViewModel.rollDice(currentUser?.username.orEmpty())
                        },
                        onActivateReadyCard = snakesViewModel::activateReadyCard,
                        onChooseTwinDie = { die ->
                            snakesViewModel.chooseTwinDie(die, currentUser?.username.orEmpty())
                        },
                        onApplyStepNudge = snakesViewModel::applyStepNudge,
                        onSelectTheme = snakesViewModel::selectTheme,
                        onSendReaction = snakesViewModel::sendReaction,
                        onSendChatMessage = snakesViewModel::sendChatMessage,
                        onToggleChatDrawer = snakesViewModel::toggleChatDrawer,
                        onTurnAnimationStarted = snakesViewModel::onTurnAnimationStarted,
                        onTurnAnimationFinished = snakesViewModel::onTurnAnimationFinished,
                        onRemovePlayer = snakesViewModel::removePlayerByHost,
                        onRematch = {
                            snakesViewModel.rematch(currentUser?.username.orEmpty())
                        },
                        onLeaveRoom = {
                            snakesViewModel.leaveRoom(currentUser?.username.orEmpty())
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (!snakesPrepDone) {
                        com.example.games.GamePrepOverlay(
                            gameKind = com.example.games.MorganGameKind.SNAKES,
                            myUid = viewModel.currentUserId,
                            activePlayerUids = if (shownSnakesUiState.isSoloMode) emptyList() else snakesRoom?.players?.keys?.toList().orEmpty(),
                            rtdbReadyPath = if (shownSnakesUiState.isSoloMode || snakesCode.isBlank()) null else "snakesRooms/$snakesCode/readyPlayers",
                            onPrepComplete = { snakesPrepDone = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Instant Solo / Sandbox Local Ludo Arena (100% in-memory, ZERO Firebase writes)
        WarmGameOverlaySlot(
            isOpen = isLocalLudoActive,
            zIndex = 5f,
            onProgressChanged = { localLudoOverlayProgress = it },
            modifier = Modifier.fillMaxSize()
        ) {
            BackHandler(enabled = LocalWarmOverlayActive.current) {
                localLudoController.stopMatch()
            }
            var localLudoPrepDone by remember(localLudoConfig) { mutableStateOf(false) }
            DisposableEffect(Unit) {
                onDispose { com.example.games.ScopedGameAssetLoader.release(com.example.games.MorganGameKind.LUDO) }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                LudoGameScreen(
                    currentUserId = viewModel.currentUserId,
                    boardState = retainDuringExit(localLudoBoardState),
                    chatMessagesFlow = localLudoController.chatMessages,
                    isChatExpandedFlow = localLudoController.isChatExpanded,
                    unreadCountFlow = localLudoController.unreadChatCount,
                    reactionBubblesFlow = localLudoController.reactionBubbles,
                    queuedDiceFlow = localLudoController.queuedDice,
                    isAdminDockExpandedFlow = localLudoController.isAdminDockExpanded,
                    adminOverridesFlow = localLudoController.adminOverrides,
                    activeSoundboardEventFlow = localLudoController.activeSoundboardEvent,
                    isAdmin = isCurrentUserAdmin,
                    adminSettings = adminSettings,
                    isMuted = localLudoMuted,
                    isLocalTestMode = true,
                    isFullSandbox = localLudoConfig.mode == LocalLudoMode.FULL_SANDBOX,
                    onRestartLocalMatch = { localLudoController.restartMatch() },
                    onMinimizeToChats = { localLudoController.stopMatch() },
                    onToggleMute = localLudoController::toggleMute,
                    onRollDice = localLudoController::onRollDiceTapped,
                    onTokenTapped = localLudoController::onTokenTapped,
                    onActivateReadyCard = localLudoController::activateReadyCard,
                    onChooseTwinDie = localLudoController::chooseTwinDie,
                    onApplyNudge = localLudoController::applyNudge,
                    onToggleChatExpanded = localLudoController::toggleChatExpanded,
                    onSendQuickReaction = { reaction ->
                        localLudoController.sendInGameChat(reaction, isQuickEmoji = true)
                    },
                    onSendBoardReaction = localLudoController::sendBoardReaction,
                    onSendSoundboardSting = localLudoController::triggerSoundboardSting,
                    onSendChatMessage = { text ->
                        localLudoController.sendInGameChat(text, isQuickEmoji = false)
                    },
                    onSendChatMessageWithReply = { text, replySender, replyPreview ->
                        localLudoController.sendInGameChat(
                            text = text,
                            isQuickEmoji = false,
                            replyToSender = replySender,
                            replyToPreview = replyPreview
                        )
                    },
                    onToggleAdminDock = localLudoController::toggleAdminDock,
                    onCloseAdminDock = localLudoController::closeAdminDock,
                    onQueueDice = localLudoController::queueDice,
                    onToggleAdminAutoLucky = { enabled ->
                        scope.launch { adminPreferences.setAutoLuckyEnabled(enabled) }
                    },
                    onToggleAdminTokenShield = { enabled ->
                        scope.launch { adminPreferences.setTokenShieldEnabled(enabled) }
                    },
                    onToggleAdminNoTripleSix = { enabled ->
                        scope.launch { adminPreferences.setNoTripleSixPenalty(enabled) }
                    },
                    onSetOpponentNextDice = localLudoController::setOpponentNextDice,
                    onForceUnlockAdminToken = localLudoController::forceUnlockAdminToken,
                    onGrantAdminExtraTurn = localLudoController::grantAdminExtraTurn,
                    onJumpAdminTokenHome = localLudoController::jumpAdminTokenHome,
                    onPanicPlayNormal = {
                        localLudoController.triggerPanicPlayNormal()
                        scope.launch { adminPreferences.resetToNormalMode() }
                    },
                    onRematch = localLudoController::restartMatch,
                    onLeaveRoom = localLudoController::stopMatch,
                    modifier = Modifier.fillMaxSize()
                )
                if (isLocalLudoActive && !localLudoPrepDone) {
                    com.example.games.GamePrepOverlay(
                        gameKind = com.example.games.MorganGameKind.LUDO,
                        myUid = viewModel.currentUserId,
                        activePlayerUids = emptyList(),
                        rtdbReadyPath = null,
                        onPrepComplete = { localLudoPrepDone = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Strict Super Admin Command Center Overlay (strictly on-demand; disposes all RTDB/Firestore listeners on close)
        WarmOverlaySlot(
            isOpen = isAdminPanelOpen && isCurrentUserAdmin,
            prewarmDelayMs = null,
            shouldPrewarm = false,
            disposeWhenClosed = true,
            slideFraction = 0.14f,
            scaleFrom = 0.982f,
            zIndex = 6f,
            onProgressChanged = { adminOverlayProgress = it },
            modifier = Modifier.fillMaxSize()
        ) {
            AdminPanelScreen(
                updates = updates,
                uid = viewModel.currentUserId,
                adminHandle = currentUser?.handleLabel ?: "@aditya",
                settings = adminSettings,
                onlineUserIds = onlineUserIds,
                onClose = { isAdminPanelOpen = false },
                onToggleMaster = { enabled ->
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.ADMIN_SETTING_CHANGED,
                        screen = "AdminPanel",
                        payload = mapOf("setting" to "masterEnabled", "value" to enabled),
                        uidOverride = viewModel.currentUserId
                    )
                    scope.launch { adminPreferences.setMasterEnabled(enabled) }
                },
                onToggleManualDice = { enabled ->
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.ADMIN_SETTING_CHANGED,
                        screen = "AdminPanel",
                        payload = mapOf("setting" to "manualDicePicker", "value" to enabled),
                        uidOverride = viewModel.currentUserId
                    )
                    scope.launch { adminPreferences.setManualDicePicker(enabled) }
                },
                onToggleAutoLucky = { enabled ->
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.ADMIN_SETTING_CHANGED,
                        screen = "AdminPanel",
                        payload = mapOf("setting" to "autoLuckyEnabled", "value" to enabled),
                        uidOverride = viewModel.currentUserId
                    )
                    scope.launch { adminPreferences.setAutoLuckyEnabled(enabled) }
                },
                onToggleNoTripleSix = { enabled ->
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.ADMIN_SETTING_CHANGED,
                        screen = "AdminPanel",
                        payload = mapOf("setting" to "noTripleSixPenalty", "value" to enabled),
                        uidOverride = viewModel.currentUserId
                    )
                    scope.launch { adminPreferences.setNoTripleSixPenalty(enabled) }
                },
                onToggleTokenShield = { enabled ->
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.ADMIN_SETTING_CHANGED,
                        screen = "AdminPanel",
                        payload = mapOf("setting" to "tokenShieldEnabled", "value" to enabled),
                        uidOverride = viewModel.currentUserId
                    )
                    scope.launch { adminPreferences.setTokenShieldEnabled(enabled) }
                },
                onToggleOpponentControl = { enabled ->
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.ADMIN_SETTING_CHANGED,
                        screen = "AdminPanel",
                        payload = mapOf("setting" to "opponentControlEnabled", "value" to enabled),
                        uidOverride = viewModel.currentUserId
                    )
                    scope.launch { adminPreferences.setOpponentControlEnabled(enabled) }
                },
                onSavePin = { rawPin ->
                    scope.launch { adminPreferences.savePin(rawPin) }
                },
                onClearPin = {
                    scope.launch { adminPreferences.clearPin() }
                },
                onPlayNormalReset = handlePanicPlayNormal,
                onMessageUser = { targetUser ->
                    isAdminPanelOpen = false
                    viewModel.startDirectMessageWithUser(targetUser) {
                        activeTab = WorkspaceNavTab.CHATS
                        viewModel.selectChatFilter(ChatHubFilter.ALL)
                    }
                },
                onUserWorldVisibilityChanged = viewModel::applyUserWorldVisibility,
                onLaunchLocalLudoTester = {
                    isAdminPanelOpen = false
                    showSoloLudoSetupSheet = true
                },
                onShowSnackbar = viewModel::emitSnackbar,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Create Group Full-Screen Overlay (spring push/pop)
        AnimatedVisibility(
            visible = isCreateGroupOpen,
            enter = slideInHorizontally(
                animationSpec = MorganMotion.GentlePanelPushSpring,
                initialOffsetX = { fullWidth -> fullWidth / 3 }
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = MorganMotion.GentlePanelPushSpring,
                targetOffsetX = { fullWidth -> fullWidth / 3 }
            ) + fadeOut(tween(140)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(6.5f)
        ) {
            CreateGroupScreen(
                currentUserId = viewModel.currentUserId,
                allUsers = directoryUsers,
                deletedUserIds = deletedUserIds,
                onlineUserIds = onlineUserIds,
                isCreating = isGroupActionBusy,
                onClose = { isCreateGroupOpen = false },
                onSubmitCreateGroup = { name, desc, members, iconUri, onError ->
                    viewModel.createGroupWithIdentity(
                        context = context,
                        groupName = name,
                        groupDescription = desc,
                        selectedMembers = members,
                        iconUri = iconUri,
                        onCreated = {
                            isCreateGroupOpen = false
                            activeTab = WorkspaceNavTab.GROUPS
                        },
                        onError = onError
                    )
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Group Info & Admin Controls Full-Screen Keep-Alive Push Overlay
        val activeGroupForInfo = activeChat
        var lastGroupForInfo by remember { mutableStateOf(activeGroupForInfo?.takeIf { it.isGroup }) }
        if (activeGroupForInfo != null && activeGroupForInfo.isGroup) {
            lastGroupForInfo = activeGroupForInfo
        }
        WarmOverlaySlot(
            isOpen = isGroupInfoOpen && activeGroupForInfo != null && activeGroupForInfo.isGroup,
            prewarmDelayMs = null,
            disposeWhenClosed = true,
            slideFraction = 0.14f,
            scaleFrom = 0.982f,
            zIndex = 7f,
            onProgressChanged = { groupInfoOverlayProgress = it },
            modifier = Modifier.fillMaxSize()
        ) {
            val groupChat = activeGroupForInfo?.takeIf { it.isGroup } ?: lastGroupForInfo ?: return@WarmOverlaySlot
            GroupInfoScreen(
                chat = groupChat,
                currentUserId = viewModel.currentUserId,
                isSuperAdmin = isCurrentUserAdmin,
                allUsers = directoryUsers,
                deletedUserIds = deletedUserIds,
                onlineUserIds = onlineUserIds,
                isUploadingIcon = isUploadingGroupIcon,
                isBusy = isGroupActionBusy,
                onBack = { isGroupInfoOpen = false },
                onOpenPhotoLightbox = { url -> lightboxPhotoUrl = url },
                onUploadGroupIcon = { uri -> viewModel.uploadActiveGroupIcon(context, uri) },
                onRemoveGroupIcon = viewModel::removeActiveGroupIcon,
                onUpdateGroupInfo = { name, desc -> viewModel.updateActiveGroupInfo(name, desc) },
                onUpdatePermission = { send, edit, add ->
                    viewModel.updateActiveGroupPermission(
                        onlyAdminsCanSend = send,
                        onlyAdminsCanEditInfo = edit,
                        onlyAdminsCanAddMembers = add
                    )
                },
                onAddMembers = { members -> viewModel.addMembersToActiveGroup(members) },
                onRemoveMember = viewModel::removeMemberFromActiveGroup,
                onMakeAdmin = viewModel::makeMemberGroupAdmin,
                onDismissAdmin = viewModel::dismissMemberGroupAdmin,
                onMessageMember = { target ->
                    isGroupInfoOpen = false
                    viewModel.startDirectMessageWithUser(target) {
                        activeTab = WorkspaceNavTab.CHATS
                        viewModel.selectChatFilter(ChatHubFilter.ALL)
                    }
                },
                onViewMemberProfile = { target -> groupMemberProfileTarget = target },
                onStartGroupVoiceCall = {
                    isGroupInfoOpen = false
                    chatVoiceTrigger += 1
                },
                onToggleMute = viewModel::toggleMuteActiveChat,
                onSearchInChat = {
                    isGroupInfoOpen = false
                    chatSearchTrigger += 1
                },
                onExitGroup = {
                    viewModel.exitActiveGroup {
                        isGroupInfoOpen = false
                    }
                },
                onDeleteGroup = {
                    viewModel.deleteChatCompletely(context, groupChat) {
                        isGroupInfoOpen = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Single Reusable Keep-Alive Contact Profile Shell (pre-mounted at +500ms, RAM-seeded Frame 0)
        val targetProfileUid = contactProfileUid
        var lastContactProfileUid by remember { mutableStateOf(targetProfileUid) }
        if (targetProfileUid != null) {
            lastContactProfileUid = targetProfileUid
        }
        WarmOverlaySlot(
            isOpen = targetProfileUid != null,
            prewarmDelayMs = null,
            disposeWhenClosed = true,
            slideFraction = 0.14f,
            scaleFrom = 0.982f,
            zIndex = 8f,
            onProgressChanged = { contactProfileOverlayProgress = it },
            modifier = Modifier.fillMaxSize()
        ) {
            val uidToShow = targetProfileUid ?: lastContactProfileUid.orEmpty()
            val chatForContact = remember(activeChat, allChats, uidToShow) {
                if (uidToShow.isBlank()) {
                    null
                } else {
                    activeChat?.takeIf { !it.isGroup && uidToShow in it.participantIds }
                        ?: allChats.firstOrNull { !it.isGroup && uidToShow in it.participantIds }
                }
            }
            val fallbackSummary = chatForContact?.participantInfo?.get(uidToShow)
            val preloadedUsersById by com.example.data.AppPreloader.usersById.collectAsStateWithLifecycle()
            val cachedProfile = if (uidToShow.isBlank()) null else preloadedUsersById[uidToShow]
            val contactProfileFlow = remember(uidToShow) {
                if (uidToShow.isBlank()) flowOf(null) else viewModel.observeContactProfile(uidToShow)
            }
            val contactPresenceFlow = remember(uidToShow) {
                if (uidToShow.isBlank()) {
                    flowOf(com.example.data.UserPresenceInfo())
                } else {
                    viewModel.observeContactPresence(uidToShow)
                }
            }
            val observedProfile by contactProfileFlow.collectAsStateWithLifecycle(initialValue = cachedProfile)
            val observedPresence by contactPresenceFlow.collectAsStateWithLifecycle(
                initialValue = com.example.data.UserPresenceInfo()
            )

            val baseContact = observedProfile ?: cachedProfile
            val resolvedContact = if (baseContact != null) {
                baseContact.copy(
                    photoURL = baseContact.photoURL.trim().ifBlank { fallbackSummary?.photoURL?.trim().orEmpty() },
                    displayName = baseContact.displayName.ifBlank { fallbackSummary?.displayName.orEmpty() },
                    username = baseContact.username.ifBlank { fallbackSummary?.username.orEmpty() }
                )
            } else {
                UserProfile(
                    id = uidToShow,
                    uid = uidToShow,
                    username = fallbackSummary?.username.orEmpty(),
                    displayName = fallbackSummary?.displayName?.ifBlank { fallbackSummary.username.ifBlank { "Morgan User" } }
                        ?: "Morgan User",
                    photoURL = fallbackSummary?.photoURL.orEmpty()
                )
            }
            val isBlockedByMe = uidToShow.isNotBlank() && uidToShow in currentUser?.blockedUids.orEmpty()
            val isBlockedByThem = uidToShow.isNotBlank() && (
                viewModel.currentUserId in resolvedContact.blockedUids ||
                    uidToShow in currentUser?.blockedBy.orEmpty()
                )

            ContactProfileScreen(
                contact = resolvedContact,
                currentUserId = viewModel.currentUserId,
                presence = observedPresence,
                chat = chatForContact,
                chatTheme = themeSettings.effectiveChatTheme,
                isChatMuted = chatForContact?.isMutedBy(viewModel.currentUserId) == true,
                isBlockedByMe = isBlockedByMe,
                isBlockedByThem = isBlockedByThem,
                onBack = { contactProfileUid = null },
                onStartVoiceCall = {
                    contactProfileUid = null
                    chatVoiceTrigger += 1
                },
                onChallengeGame = { hubIdx ->
                    contactProfileUid = null
                    selectedGameHub = hubIdx
                    if (hubIdx == 0) {
                        handleInviteWorldUserToLudo(resolvedContact)
                    } else {
                        isLudoOverlayOpen = true
                    }
                },
                onSearchInChat = {
                    contactProfileUid = null
                    chatSearchTrigger += 1
                },
                onToggleMute = {
                    chatForContact?.let { viewModel.toggleMuteChat(it) }
                },
                onSelectChatTheme = handleSelectChatTheme,
                onJumpToPinned = {
                    contactProfileUid = null
                    val snippet = chatForContact?.pinnedMessageText.orEmpty()
                    if (snippet.isNotBlank()) {
                        viewModel.emitSnackbar("Pinned: $snippet")
                    }
                },
                onDeleteChat = {
                    contactProfileUid = null
                    chatForContact?.let { pendingDeleteChat = it }
                },
                onBlockUser = {
                    viewModel.blockUser(
                        targetUid = uidToShow,
                        targetUsername = resolvedContact.username
                    )
                },
                onUnblockUser = {
                    viewModel.unblockUser(
                        targetUid = uidToShow,
                        targetUsername = resolvedContact.username
                    )
                },
                onReportUser = { reason, note ->
                    viewModel.reportUser(
                        targetUid = uidToShow,
                        targetUsername = resolvedContact.username,
                        reason = reason,
                        note = note,
                        chatId = chatForContact?.id.orEmpty()
                    )
                },
                onLoadSharedMedia = {
                    val cid = chatForContact?.id.orEmpty()
                    if (cid.isNotBlank()) viewModel.loadChatMediaMessages(cid) else emptyList()
                },
                onShowSnackbar = viewModel::emitSnackbar,
                isFollowing = uidToShow.isNotBlank() && uidToShow in myFollowingUids,
                isFollowedByThem = uidToShow.isNotBlank() && uidToShow in myFollowerUids,
                isFollowBusy = uidToShow.isNotBlank() && uidToShow in busyFollowTargetUids,
                connectionStatus = com.example.data.ConnectionRepository.resolveStatus(
                    myUid = viewModel.currentUserId,
                    targetUid = uidToShow,
                    existingDmPeerUids = existingDmPeerUids,
                    requestsByPeerUid = chatRequestsByPeerUid,
                    myFollowingUids = myFollowingUids,
                    myFollowerUids = myFollowerUids,
                    isCurrentUserAdmin = isCurrentUserAdmin
                ),
                isConnectionBusy = uidToShow.isNotBlank() && uidToShow in busyRequestPeerUids,
                onToggleFollow = { viewModel.toggleFollowUser(resolvedContact) },
                onSendChatRequest = { viewModel.sendChatRequest(resolvedContact) },
                onCancelChatRequest = { viewModel.cancelChatRequest(uidToShow) },
                onAcceptChatRequest = { viewModel.acceptChatRequest(uidToShow, openChatAfter = false) },
                onDeclineChatRequest = { viewModel.declineChatRequest(uidToShow) },
                onOpenMessage = {
                    contactProfileUid = null
                    viewModel.startDirectMessageWithUser(resolvedContact) {
                        activeTab = WorkspaceNavTab.CHATS
                        viewModel.selectChatFilter(ChatHubFilter.ALL)
                    }
                },
                onOpenFollowersSheet = { tab ->
                    followersSheetTarget = resolvedContact to tab
                },
                isCurrentUserAdmin = isCurrentUserAdmin,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isRequestsSheetOpen) {
            ChatRequestsSheet(
                incomingRequests = incomingChatRequests,
                busyPeerUids = busyRequestPeerUids,
                onlineUserIds = onlineUserIds,
                resolveCachedProfile = viewModel::resolveCachedOrWorldProfile,
                onFetchProfileByUid = viewModel::fetchUserProfileByUid,
                onAcceptRequest = { requesterUid ->
                    viewModel.acceptChatRequest(requesterUid, openChatAfter = true)
                    isRequestsSheetOpen = false
                },
                onDeclineRequest = viewModel::declineChatRequest,
                onOpenUserProfile = { uid ->
                    contactProfileUid = uid
                },
                onDismiss = { isRequestsSheetOpen = false }
            )
        }

        followersSheetTarget?.let { (sheetProfile, sheetInitialTab) ->
            FollowersListSheet(
                targetProfile = sheetProfile,
                initialTab = sheetInitialTab,
                currentUserId = viewModel.currentUserId,
                myFollowingUids = myFollowingUids,
                myFollowerUids = myFollowerUids,
                busyFollowTargetUids = busyFollowTargetUids,
                onlineUserIds = onlineUserIds,
                onLoadFollowers = viewModel::loadFollowersProfiles,
                onLoadFollowing = viewModel::loadFollowingProfiles,
                onToggleFollow = viewModel::toggleFollowUser,
                onOpenUserProfile = { tappedUser ->
                    followersSheetTarget = null
                    handleOpenUserProfileFull(tappedUser)
                },
                onDismiss = { followersSheetTarget = null }
            )
        }

        activeErrorBanner?.let { exactError ->
            CopyableErrorBanner(
                message = exactError,
                onDismiss = viewModel::dismissErrorBanner,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(11f)
                    .statusBarsPadding()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        MorganInAppNotificationBanner(
            banner = inAppNotificationBanner,
            onOpen = { item ->
                com.example.data.AppNotificationManager.dismissInAppBanner(item.id)
                when (item.kind) {
                    com.example.data.InAppBannerKind.CHAT_MESSAGE -> {
                        val targetChatId = item.chatId.orEmpty()
                        if (targetChatId.isNotBlank()) {
                            isLudoOverlayOpen = false
                            isAdminPanelOpen = false
                            isCreateGroupOpen = false
                            isGroupInfoOpen = false
                            activeTab = WorkspaceNavTab.CHATS
                            viewModel.selectChatFilter(ChatHubFilter.ALL)
                            viewModel.selectChat(targetChatId)
                        }
                    }
                    com.example.data.InAppBannerKind.LUDO_INVITE -> {
                        val code = item.roomCode.orEmpty().trim().uppercase()
                        if (code.isNotBlank()) {
                            isAdminPanelOpen = false
                            isCreateGroupOpen = false
                            isGroupInfoOpen = false
                            selectedGameHub = 0
                            isLudoOverlayOpen = true
                            if (ludoBoardState.activeRoomCode != code) {
                                val profile = currentUser
                                ludoViewModel.joinRoom(
                                    rawCode = code,
                                    username = profile?.username.orEmpty(),
                                    displayName = profile?.displayName.orEmpty(),
                                    photoUrl = profile?.photoURL.orEmpty()
                                )
                            }
                        }
                    }
                    com.example.data.InAppBannerKind.SNAKES_INVITE -> {
                        val code = item.roomCode.orEmpty().trim().uppercase()
                        if (code.isNotBlank()) {
                            isAdminPanelOpen = false
                            isCreateGroupOpen = false
                            isGroupInfoOpen = false
                            selectedGameHub = 1
                            isLudoOverlayOpen = true
                            if (snakesUiState.activeRoomCode != code) {
                                val profile = currentUser
                                snakesViewModel.joinOnlineRoom(
                                    rawCode = code,
                                    username = profile?.username.orEmpty(),
                                    displayName = profile?.displayName.orEmpty(),
                                    photoUrl = profile?.photoURL.orEmpty()
                                )
                            }
                        }
                    }
                    com.example.data.InAppBannerKind.CHESS_INVITE -> {
                        val code = item.roomCode.orEmpty().trim().uppercase()
                        if (code.isNotBlank()) {
                            isAdminPanelOpen = false
                            isCreateGroupOpen = false
                            isGroupInfoOpen = false
                            selectedGameHub = 2
                            isLudoOverlayOpen = true
                            if (chessUiState.activeRoomCode != code) {
                                chessViewModel.joinRoom(code, currentUser)
                            }
                        }
                    }
                    com.example.data.InAppBannerKind.DOTS_INVITE -> {
                        val code = item.roomCode.orEmpty().trim().uppercase()
                        if (code.isNotBlank()) {
                            isAdminPanelOpen = false
                            isCreateGroupOpen = false
                            isGroupInfoOpen = false
                            selectedGameHub = 3
                            isLudoOverlayOpen = true
                            if (dotsUiState.activeRoomCode != code) {
                                dotsViewModel.joinRoom(code, currentUser)
                            }
                        }
                    }
                    com.example.data.InAppBannerKind.STRIKE_INVITE -> {
                        val code = item.roomCode.orEmpty().trim().uppercase()
                        if (code.isNotBlank()) {
                            isAdminPanelOpen = false
                            isCreateGroupOpen = false
                            isGroupInfoOpen = false
                            selectedGameHub = 4
                            isLudoOverlayOpen = true
                            if (strikePitchUiState.activeRoomCode != code) {
                                strikePitchViewModel.joinRoom(code, currentUser)
                            }
                        }
                    }
                    com.example.data.InAppBannerKind.TICTACTOE_INVITE -> {
                        val code = item.roomCode.orEmpty().trim().uppercase()
                        if (code.isNotBlank()) {
                            isAdminPanelOpen = false
                            isCreateGroupOpen = false
                            isGroupInfoOpen = false
                            selectedGameHub = 5
                            isLudoOverlayOpen = true
                            if (tttUiState.activeRoomCode != code) {
                                ticTacToeViewModel.joinRoom(code, currentUser)
                            }
                        }
                    }
                }
            },
            onDismiss = { bannerId ->
                com.example.data.AppNotificationManager.dismissInAppBanner(bannerId)
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(12f)
                .statusBarsPadding()
                .widthIn(max = 560.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        )

        val peekKey = glyphPeekItemKey
        if (peekKey != null) {
            val peekIndex = glyphItems.indexOfFirst { it.key == peekKey }.takeIf { it >= 0 } ?: 0
            val peekItem = glyphItems.getOrNull(peekIndex)
            if (peekItem != null) {
                com.example.ui.components.GlyphNotificationPeekSheet(
                    item = peekItem,
                    totalCount = glyphItems.size,
                    onOpen = { target ->
                        when (target.actionTarget) {
                            com.example.ui.components.GlyphActionTarget.OPEN_CHAT -> {
                                val cid = target.chatId.orEmpty()
                                if (cid.isNotBlank()) handleSelectChatDebounced(cid)
                            }
                            com.example.ui.components.GlyphActionTarget.JOIN_ROOM -> {
                                val code = target.roomCode.orEmpty().trim().uppercase()
                                if (code.isNotBlank()) {
                                    selectedGameHub = when (target.gameKind) {
                                        com.example.ui.components.GlyphGameKind.SNAKES -> 1
                                        com.example.ui.components.GlyphGameKind.CHESS -> 2
                                        com.example.ui.components.GlyphGameKind.DOTS -> 3
                                        com.example.ui.components.GlyphGameKind.STRIKE -> 4
                                        com.example.ui.components.GlyphGameKind.TICTACTOE -> 5
                                        else -> 0
                                    }
                                    isLudoOverlayOpen = true
                                    val profile = currentUser
                                    when (target.gameKind) {
                                        com.example.ui.components.GlyphGameKind.SNAKES -> snakesViewModel.joinOnlineRoom(code, profile?.username.orEmpty(), profile?.displayName.orEmpty(), profile?.photoURL.orEmpty())
                                        com.example.ui.components.GlyphGameKind.CHESS -> chessViewModel.joinRoom(code, profile)
                                        com.example.ui.components.GlyphGameKind.DOTS -> dotsViewModel.joinRoom(code, profile)
                                        com.example.ui.components.GlyphGameKind.STRIKE -> strikePitchViewModel.joinRoom(code, profile)
                                        com.example.ui.components.GlyphGameKind.TICTACTOE -> ticTacToeViewModel.joinRoom(code, profile)
                                        else -> ludoViewModel.joinRoom(code, profile?.username.orEmpty(), profile?.displayName.orEmpty(), profile?.photoURL.orEmpty())
                                    }
                                }
                            }
                            com.example.ui.components.GlyphActionTarget.OPEN_UPDATE -> {
                                com.example.data.UpdateManager.openFromNotification()
                            }
                            com.example.ui.components.GlyphActionTarget.OPEN_VAULT,
                            com.example.ui.components.GlyphActionTarget.NONE -> Unit
                        }
                    },
                    onMarkRead = { target ->
                        if (!target.isLocked && target.canMarkRead) {
                            val cid = target.chatId.orEmpty()
                            if (cid.isNotBlank()) viewModel.markChatRoomRead(cid)
                        }
                    },
                    onDismissAlert = { target ->
                        com.example.ui.components.GlyphDismissStore.dismiss(target.key)
                    },
                    onNextAlert = {
                        val nextIdx = com.example.ui.components.nextGlyphIndex(peekIndex, glyphItems.size)
                        glyphPeekItemKey = glyphItems.getOrNull(nextIdx)?.key
                    },
                    onDismissSheet = { glyphPeekItemKey = null }
                )
            } else {
                glyphPeekItemKey = null
            }
        }

        val hubMode = glyphQuickHubMode
        if (hubMode != null) {
            val activeAlert = glyphItems.firstOrNull() ?: com.example.ui.components.GlyphNotificationItem(
                key = "idle",
                eyebrow = "MORGAN • ONLINE",
                headline = "ALL CLEAR",
                pattern = com.example.ui.components.GlyphPattern.IDLE,
                actionTarget = com.example.ui.components.GlyphActionTarget.NONE,
                canMarkRead = false
            )
            com.example.ui.components.GlyphQuickHubSheet(
                alertItem = activeAlert,
                initialMode = hubMode,
                totalAlertCount = glyphItems.size,
                mediaSnapshot = glyphMediaSnapshot,
                gameSnapshot = glyphGameSnapshot,
                voiceRecSnapshot = glyphVoiceRecSnapshot,
                uploadSnapshot = glyphUploadSnapshot,
                onSelectMode = { glyphQuickHubMode = it },
                onOpen = { target ->
                    glyphQuickHubMode = null
                    when (target.actionTarget) {
                        com.example.ui.components.GlyphActionTarget.OPEN_CHAT -> {
                            val cid = target.chatId.orEmpty()
                            if (cid.isNotBlank()) handleSelectChatDebounced(cid)
                        }
                        com.example.ui.components.GlyphActionTarget.JOIN_ROOM -> {
                            val code = target.roomCode.orEmpty().trim().uppercase()
                            if (code.isNotBlank()) {
                                selectedGameHub = when (target.gameKind) {
                                    com.example.ui.components.GlyphGameKind.SNAKES -> 1
                                    com.example.ui.components.GlyphGameKind.CHESS -> 2
                                    com.example.ui.components.GlyphGameKind.DOTS -> 3
                                    com.example.ui.components.GlyphGameKind.STRIKE -> 4
                                    com.example.ui.components.GlyphGameKind.TICTACTOE -> 5
                                    else -> 0
                                }
                                isLudoOverlayOpen = true
                            }
                        }
                        com.example.ui.components.GlyphActionTarget.OPEN_UPDATE -> {
                            com.example.data.UpdateManager.openFromNotification()
                        }
                        else -> Unit
                    }
                },
                onMarkRead = { target ->
                    if (!target.isLocked && target.canMarkRead) {
                        val cid = target.chatId.orEmpty()
                        if (cid.isNotBlank()) viewModel.markChatRoomRead(cid)
                    }
                },
                onDismissAlert = { target ->
                    com.example.ui.components.GlyphDismissStore.dismiss(target.key)
                },
                onMediaPlayPause = { com.example.data.SoloMusicPlayer.togglePauseResume() },
                onToggleVoiceMute = { com.example.data.VoiceCallManager.toggleMute() },
                onToggleRecordingPause = { com.example.audio.GameAudioRecorder.togglePause(context) },
                onStopRecording = { com.example.audio.GameAudioRecorder.stopAndStage(context) },
                onOpenGames = {
                    glyphQuickHubMode = null
                    isLudoOverlayOpen = true
                },
                onResumeGame = { snap ->
                    glyphQuickHubMode = null
                    selectedGameHub = when (snap.gameKind) {
                        com.example.ui.components.GlyphGameKind.SNAKES -> 1
                        com.example.ui.components.GlyphGameKind.CHESS -> 2
                        com.example.ui.components.GlyphGameKind.DOTS -> 3
                        com.example.ui.components.GlyphGameKind.STRIKE -> 4
                        com.example.ui.components.GlyphGameKind.TICTACTOE -> 5
                        else -> 0
                    }
                    isLudoOverlayOpen = true
                },
                onOpenUpdate = {
                    glyphQuickHubMode = null
                    com.example.data.UpdateManager.openFromNotification()
                },
                onNewChat = {
                    glyphQuickHubMode = null
                    viewModel.openNewChatModal()
                },
                onJoinCode = {
                    glyphQuickHubMode = null
                    isLudoOverlayOpen = true
                },
                onToggleTheme = {
                    val flipped = if (themeSettings.themeMode == ThemeMode.NOTHING_LIGHT) {
                        ThemeMode.NOTHING
                    } else {
                        ThemeMode.NOTHING_LIGHT
                    }
                    handleSelectThemeMode(flipped)
                },
                onDismissSheet = { glyphQuickHubMode = null }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(13f)
                .navigationBarsPadding()
                .padding(bottom = if (isLudoOverlayOpen) 118.dp else if (activeChat == null) 88.dp else 14.dp)
        )

        activeMediaPreviewRequest?.let { req ->
            key(req.sessionKey) {
                MediaPreviewOverlay(
                    items = req.items,
                    recipientTitle = req.recipientTitle,
                    initialCaption = req.initialCaption,
                    isSending = req.isSending,
                    mode = req.mode,
                    onRemoveAt = req.onRemoveAt,
                    onAddMore = req.onAddMore,
                    onDismiss = req.onDismiss,
                    onSend = req.onSend
                )
            }
        }
    }
    }

    val isAnyGameActive = isLudoOverlayOpen ||
        strikePitchLaunchConfig != null ||
        strikePitchUiState.activeRoomCode != null ||
        isLocalLudoActive ||
        isSnakesBoardActive ||
        chessUiState.activeRoomCode != null ||
        dotsUiState.activeRoomCode != null

    LaunchedEffect(isAnyGameActive) {
        if (isAnyGameActive && newChatModalState.isOpen) {
            viewModel.closeNewChatModal()
        }
    }

    if (newChatModalState.isOpen && !isAnyGameActive) {
        NewChatModalSheet(
            state = newChatModalState,
            onDismiss = viewModel::closeNewChatModal,
            onSelectTab = { tab ->
                if (tab == 1) {
                    viewModel.closeNewChatModal()
                    viewModel.ensureDirectoryUsersLoaded()
                    isCreateGroupOpen = true
                } else {
                    viewModel.selectNewChatTab(tab)
                }
            },
            onUserIdChanged = viewModel::updateSearchUserIdInput,
            onGroupNameChanged = viewModel::updateGroupNameInput,
            onSearchUser = viewModel::searchUserByUserId,
            onStartDirectMessage = viewModel::startDirectMessageWithFoundUser,
            onStartDemoChat = viewModel::openDemoAriaChat,
            onRemoveGroupMember = viewModel::removeGroupMember,
            onCreateGroup = viewModel::createGroupConversation
        )
    }

    groupMemberProfileTarget?.let { member ->
        val memberUid = member.uid.ifBlank { member.id }
        WorldUserProfileSheet(
            user = member,
            isSelf = memberUid == viewModel.currentUserId,
            isOnline = memberUid in onlineUserIds,
            isStartingChat = false,
            onDismiss = { groupMemberProfileTarget = null },
            onStartChat = {
                groupMemberProfileTarget = null
                isGroupInfoOpen = false
                viewModel.startDirectMessageWithUser(member) {
                    activeTab = WorkspaceNavTab.CHATS
                    viewModel.selectChatFilter(ChatHubFilter.ALL)
                }
            },
            onInviteLudo = {
                groupMemberProfileTarget = null
                isGroupInfoOpen = false
                handleInviteWorldUserToLudo(member)
            }
        )
    }

    if (profileModalState.isOpen) {
        ProfileModalSheet(
            userProfile = currentUser,
            modalState = profileModalState,
            themeSettings = themeSettings,
            onDismiss = viewModel::closeProfileModal,
            onDisplayNameChanged = viewModel::updateProfileDisplayName,
            onStatusMessageChanged = viewModel::updateProfileStatusMessage,
            onBioChanged = viewModel::updateProfileBio,
            onPhoneChanged = viewModel::updateProfilePhoneNumber,
            onGmailChanged = viewModel::updateProfileGmail,
            onDateOfBirthChanged = viewModel::updateProfileDateOfBirth,
            onGenderChanged = viewModel::updateProfileGender,
            onCityChanged = viewModel::updateProfileCity,
            onToggleInterest = viewModel::toggleProfileInterest,
            onSaveProfile = viewModel::saveProfileChanges,
            onSelectThemeMode = handleSelectThemeMode,
            onSelectChatTheme = handleSelectChatTheme,
            onSelectAccentPalette = onSelectAccentPalette,
            onToggleOledPureBlack = onToggleOledPureBlack,
            onSignOut = handleSignOut
        )
    }

    if (showGmailReauthDialog) {
        GmailReauthDialog(
            isLoading = isVerifyingGmail,
            errorMessage = gmailReauthError,
            onDismiss = viewModel::dismissGmailReauthDialog,
            onConfirmPassword = { password ->
                viewModel.requestGmailVerification(reauthPassword = password)
            }
        )
    }

    if (isPollModalOpen) {
        CreatePollModalSheet(
            onDismiss = viewModel::closePollModal,
            onCreatePoll = viewModel::sendPoll
        )
    }

    if (gifPickerState.isOpen) {
        GifStickerSheet(
            state = gifPickerState,
            onDismiss = viewModel::closeGifPicker,
            onQueryChanged = viewModel::updateGifQuery,
            onSelectGif = viewModel::sendGif,
            onUploadCustomGifUri = { uri -> viewModel.sendCustomGifUri(context, uri) },
            onSelectCategory = viewModel::selectGifCategory,
            onRetry = viewModel::retryGifFetch,
            chatTheme = themeSettings.effectiveChatTheme
        )
    }

    if (isDoodleModalOpen) {
        DoodlePadModalSheet(
            onDismiss = viewModel::closeDoodleModal,
            onSendDoodle = viewModel::sendDoodleBitmap
        )
    }

    lightboxPhotoUrl?.let { url ->
        PhotoLightboxDialog(
            imageUrl = url,
            onDismiss = { lightboxPhotoUrl = null }
        )
    }

    activeVideoUrl?.let { url ->
        VideoPlayerDialog(
            videoUrl = url,
            onDismiss = { activeVideoUrl = null }
        )
    }

    if (showSoloLudoSetupSheet) {
        SoloLudoSetupSheet(
            initialConfig = localLudoConfig,
            onLaunch = { chosenConfig ->
                showSoloLudoSetupSheet = false
                isLudoOverlayOpen = false
                val profile = currentUser
                localLudoController.startMatch(
                    config = chosenConfig,
                    humanUid = viewModel.currentUserId,
                    username = profile?.username.orEmpty(),
                    displayName = profile?.displayName.orEmpty(),
                    photoUrl = profile?.photoURL.orEmpty()
                )
                ActivityLogger.log(
                    eventType = ActivityLogEvent.LUDO_LOCAL_TEST_STARTED,
                    screen = "LocalLudo",
                    payload = mapOf(
                        "maxPlayers" to chosenConfig.maxPlayers,
                        "humanSeat" to chosenConfig.humanSeat,
                        "mode" to chosenConfig.mode.name
                    ),
                    uidOverride = viewModel.currentUserId
                )
            },
            onDismiss = { showSoloLudoSetupSheet = false }
        )
    }

    // Long-press Chat Context Bottom Sheet (Mute / Unmute + Delete Chat)
    contextMenuChat?.let { targetChat ->
        val sheetColors = MorganTheme.colors
        val isMuted = targetChat.isMutedBy(viewModel.currentUserId)
        val canHardDelete = !targetChat.isGroup ||
            targetChat.isGroupAdmin(viewModel.currentUserId) ||
            isCurrentUserAdmin
        val deleteLabel = when {
            !targetChat.isGroup -> "Delete Chat"
            canHardDelete -> "Delete Group & All Media"
            else -> "Exit & Delete Chat"
        }
        ModalBottomSheet(
            onDismissRequest = { contextMenuChat = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = sheetColors.surfaceElevated,
            contentColor = sheetColors.textPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    MorganSquircleAvatar(
                        name = targetChat.displayTitle(viewModel.currentUserId),
                        photoUrl = targetChat.displayPhotoUrl(viewModel.currentUserId),
                        seed = targetChat.id,
                        size = 46.dp,
                        isGroup = targetChat.isGroup
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = targetChat.displayTitle(viewModel.currentUserId),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = sheetColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (targetChat.isGroup) {
                                "${targetChat.participantIds.size} members"
                            } else {
                                "Direct conversation"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = sheetColors.textSecondary
                        )
                    }
                }

                HorizontalDivider(color = sheetColors.hairline.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(6.dp))

                val isTargetLocked = targetChat.id in lockedChatIds
                if (!isTargetLocked) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                FeedbackManager.playUiTap()
                                contextMenuChat = null
                                activePinFlow = Triple(targetChat, PinFlowMode.SET_NEW, false)
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("chat_context_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = sheetColors.primary,
                            modifier = Modifier.size(21.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lock Chat",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = sheetColors.textPrimary
                            )
                            Text(
                                text = "Protect with a 4-digit PIN on your account",
                                style = MaterialTheme.typography.labelSmall,
                                color = sheetColors.textSecondary
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                FeedbackManager.playUiTap()
                                contextMenuChat = null
                                if (isCurrentUserAdmin) {
                                    viewModel.selectChat(targetChat.id)
                                } else {
                                    activePinFlow = Triple(targetChat, PinFlowMode.UNLOCK, true)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("chat_context_open_locked_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = sheetColors.primary,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = if (isCurrentUserAdmin) "Open Chat (Admin Bypass)" else "Open Chat",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = sheetColors.textPrimary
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
                                contextMenuChat = null
                                activePinFlow = Triple(targetChat, PinFlowMode.VERIFY_FOR_CHANGE, false)
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("chat_context_change_pin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = sheetColors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = "Change PIN",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = sheetColors.textPrimary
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
                                contextMenuChat = null
                                activePinFlow = Triple(targetChat, PinFlowMode.VERIFY_FOR_DELETE, false)
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("chat_context_remove_pin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = "Remove PIN",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = Color(0xFFEF4444)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            FeedbackManager.playUiTap()
                            contextMenuChat = null
                            viewModel.toggleMuteChat(targetChat)
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                        .testTag("chat_context_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                        contentDescription = null,
                        tint = sheetColors.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = if (isMuted) "Unmute Notifications" else "Mute Notifications",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = sheetColors.textPrimary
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
                            contextMenuChat = null
                            pendingDeleteChat = targetChat
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                        .testTag("chat_context_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = Color(0xFFFF646E),
                        modifier = Modifier.size(21.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = deleteLabel,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFFF646E)
                        )
                        Text(
                            text = if (canHardDelete) {
                                "Removes chat, all messages, and shared media"
                            } else {
                                "Leaves this group and clears local messages"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = sheetColors.textSecondary
                        )
                    }
                }
            }
        }
    }

    // Editorial Confirmation Dialog for Permanent Full Cascade Chat Deletion
    pendingDeleteChat?.let { targetChat ->
        val dialogColors = MorganTheme.colors
        val canHardDelete = !targetChat.isGroup ||
            targetChat.isGroupAdmin(viewModel.currentUserId) ||
            isCurrentUserAdmin
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            onDismissRequest = {
                if (!isDeletingChat) pendingDeleteChat = null
            },
            containerColor = dialogColors.surfaceElevated,
            titleContentColor = dialogColors.textPrimary,
            textContentColor = dialogColors.textSecondary,
            title = {
                Text(
                    text = if (canHardDelete) "Delete chat permanently?" else "Exit & delete chat?",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (canHardDelete) {
                            "This will permanently delete this conversation, all messages, and all shared images and videos from the database. This action cannot be undone."
                        } else {
                            "You will leave \"${targetChat.displayTitle(viewModel.currentUserId)}\" and remove its saved messages from your device."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = dialogColors.textSecondary
                    )
                    if (isDeletingChat) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            com.example.ui.components.NothingMatrixLoader(sizeDp = 18.dp)
                            Text(
                                text = "Deleting messages & media...",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = dialogColors.textPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteChatCompletely(context, targetChat) {
                            pendingDeleteChat = null
                        }
                    },
                    enabled = !isDeletingChat,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF646E),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("confirm_delete_chat_button")
                ) {
                    Text(
                        text = if (canHardDelete) "Delete Everything" else "Exit & Delete",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteChat = null },
                    enabled = !isDeletingChat,
                    modifier = Modifier.testTag("cancel_delete_chat_button")
                ) {
                    Text("Cancel", color = dialogColors.textPrimary)
                }
            }
        )
    }
    activePinFlow?.let { (targetChat, flowMode, openAfterUnlock) ->
        ChatLockScreen(
            chatId = targetChat.id,
            chatName = targetChat.displayTitle(viewModel.currentUserId).ifBlank {
                if (targetChat.isGroup) "Group Chat" else "Conversation"
            },
            chatPhotoUrl = targetChat.displayPhotoUrl(viewModel.currentUserId),
            isGroup = targetChat.isGroup,
            initialMode = flowMode,
            isAdmin = isCurrentUserAdmin,
            onDismiss = { activePinFlow = null },
            onUnlocked = {
                activePinFlow = null
                if (openAfterUnlock) {
                    viewModel.selectChat(targetChat.id)
                }
            },
            onAdminBypass = {
                activePinFlow = null
                if (openAfterUnlock) {
                    viewModel.selectChat(targetChat.id)
                }
            },
            onCompletedWithMessage = { message ->
                activePinFlow = null
                viewModel.emitSnackbar(message)
            }
        )
    }
    com.example.admin.ReleaseNotices(updates, isCurrentUserAdmin, isAdminPanelOpen, handleOpenAdminPanel)
}
