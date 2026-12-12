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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.data.MorganChatTheme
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
import com.example.ui.components.MorganInAppNotificationBanner
import com.example.ui.components.MorganNavigationRail
import com.example.ui.components.WorkspaceNavTab
import com.example.ui.theme.MorganChatWindowTheme
import kotlinx.coroutines.launch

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
    val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
    val activeChat by viewModel.activeChat.collectAsStateWithLifecycle()
    val messagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val recentlySentMessageIds by viewModel.recentlySentMessageIds.collectAsStateWithLifecycle()
    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val replyTarget by viewModel.replyTarget.collectAsStateWithLifecycle()
    val editingTarget by viewModel.editingTarget.collectAsStateWithLifecycle()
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
    val onlineUserIds by viewModel.onlineUserIds.collectAsStateWithLifecycle()
    val deletedUserIds by viewModel.deletedUserIds.collectAsStateWithLifecycle()
    val isGroupActionBusy by viewModel.isGroupActionBusy.collectAsStateWithLifecycle()
    val isUploadingGroupIcon by viewModel.isUploadingGroupIcon.collectAsStateWithLifecycle()
    val preloadedUsersMap by com.example.data.AppPreloader.usersById.collectAsStateWithLifecycle()
    val directoryUsers = remember(worldState.users, preloadedUsersMap) {
        (worldState.users + preloadedUsersMap.values)
            .distinctBy { it.uid.ifBlank { it.id } }
    }
    val activeErrorBanner by viewModel.activeErrorBanner.collectAsStateWithLifecycle()
    val inAppNotificationBanner by com.example.data.AppNotificationManager.inAppBannerFlow.collectAsStateWithLifecycle()
    val activeChatTypingMembers by viewModel.activeChatTypingMembers.collectAsStateWithLifecycle()
    val homeTypingByChatId by viewModel.homeTypingByChatId.collectAsStateWithLifecycle()
    val activeDmPresence by viewModel.activeDmPresence.collectAsStateWithLifecycle()
    val allVoicePresenceFlow = remember(viewModel.currentUserId) {
        VoiceCallManager.observeAllVoicePresence()
    }
    val activeVoiceByChannel by allVoicePresenceFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val currentUserDisplayName = currentUser?.displayName?.ifBlank { currentUser?.username.orEmpty() }.orEmpty()

    var activeTab by remember { mutableStateOf(WorkspaceNavTab.CHATS) }
    var chatHubFilter by remember { mutableStateOf(ChatHubFilter.ALL) }
    var lightboxPhotoUrl by remember { mutableStateOf<String?>(null) }
    var activeVideoUrl by remember { mutableStateOf<String?>(null) }
    var isLudoOverlayOpen by remember { mutableStateOf(false) }
    var selectedGameHub by remember { mutableIntStateOf(0) }
    var isAdminPanelOpen by remember { mutableStateOf(false) }
    var isCreateGroupOpen by remember { mutableStateOf(false) }
    var isGroupInfoOpen by remember { mutableStateOf(false) }
    var groupMemberProfileTarget by remember { mutableStateOf<UserProfile?>(null) }
    var chatSearchTrigger by remember { mutableIntStateOf(0) }
    var chatVoiceTrigger by remember { mutableIntStateOf(0) }
    var showSoloLudoSetupSheet by remember { mutableStateOf(false) }

    LaunchedEffect(selectedChatId) {
        isGroupInfoOpen = false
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

    LaunchedEffect(context) {
        com.example.snakes.SnakesBoardThemePrefs.init(context.applicationContext)
        com.example.chess.ChessBoardThemePrefs.init(context.applicationContext)
        com.example.dots.DotsBoardThemePrefs.init(context.applicationContext)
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

    // Sync active chat / active Ludo room into AppNotificationManager so open screens suppress redundant alerts
    LaunchedEffect(selectedChatId, isLudoOverlayOpen, isCreateGroupOpen, isGroupInfoOpen, activeTab) {
        val visibleChatId = if (!isLudoOverlayOpen && !isCreateGroupOpen && !isGroupInfoOpen && (activeTab == WorkspaceNavTab.CHATS || activeTab == WorkspaceNavTab.GROUPS)) {
            selectedChatId
        } else {
            null
        }
        com.example.data.AppNotificationManager.setCurrentlyOpenChat(visibleChatId)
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
                chatHubFilter = ChatHubFilter.ALL
                viewModel.selectChat(target.chatId)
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

    // Never attach Ludo RTDB listeners at app launch — only connect once the user opens Ludo
    LaunchedEffect(isLudoOverlayOpen) {
        if (isLudoOverlayOpen) {
            ludoViewModel.ensureRealtimeConnected()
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
                targetUids = listOf(target.uid.ifBlank { target.id }),
                roomCode = existingCode,
                fromName = currentUserDisplayName.ifBlank { "Friend" }
            )
            viewModel.emitSnackbar("Sent live Ludo invite ($existingCode) to @${target.username.ifBlank { target.displayName }}!")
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
        isLudoOverlayOpen = true
        ludoViewModel.joinRoom(
            rawCode = normalizedCode,
            username = profile?.username.orEmpty(),
            displayName = profile?.displayName.orEmpty(),
            photoUrl = profile?.photoURL.orEmpty()
        )
    }

    val handleInviteActiveChatToLudo: () -> Unit = {
        val currentRoomCode = ludoBoardState.activeRoomCode?.trim()?.uppercase()
        val chat = activeChat
        if (currentRoomCode != null && chat != null) {
            viewModel.sendLudoInviteToChat(chat.id, currentRoomCode)
            ludoViewModel.sendDirectLudoInvites(
                targetUids = chat.participantIds,
                roomCode = currentRoomCode,
                fromName = currentUserDisplayName.ifBlank { "Friend" }
            )
        } else {
            isLudoOverlayOpen = true
        }
    }

    val handleSelectThemeMode: (ThemeMode) -> Unit = { mode ->
        onSelectThemeMode(mode)
        val wireTheme = when (mode) {
            ThemeMode.ESPRESSO_DARK -> "noir"
            ThemeMode.OAT_LIGHT -> "light"
        }
        viewModel.syncThemePreference(wireTheme)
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
            viewModel.selectChat(targetChatId)
        }
    }

    val handleSelectTab: (WorkspaceNavTab) -> Unit = { tab ->
        if (tab != activeTab) {
            activeTab = tab
            when (tab) {
                WorkspaceNavTab.CHATS -> chatHubFilter = ChatHubFilter.ALL
                WorkspaceNavTab.WORLD -> Unit
                WorkspaceNavTab.GROUPS -> chatHubFilter = ChatHubFilter.GROUPS
                WorkspaceNavTab.PROFILE -> Unit
            }
        }
    }

    val handleSignOut: () -> Unit = {
        VoiceCallManager.leaveChannel()
        com.example.data.NotificationWatcher.stop(clearPersistedWatermarks = true, context = context)
        com.example.data.MorganLiveSyncService.stop(context, clearSavedUser = true)
        com.example.data.AppNotificationManager.cancelAll()
        com.example.data.AppPreloader.clearOnSignOut(context)
        localLudoController.stopMatch()
        isLudoOverlayOpen = false
        isAdminPanelOpen = false
        isCreateGroupOpen = false
        isGroupInfoOpen = false
        groupMemberProfileTarget = null
        showSoloLudoSetupSheet = false
        viewModel.closeProfileModal()
        signOutUser(
            scope = scope,
            beforeSignOut = {
                val safeActor = currentUserDisplayName.ifBlank { "Player" }
                ludoViewModel.leaveRoomAndAwait()
                snakesViewModel.leaveRoomAndAwait(currentUser?.username.orEmpty().ifBlank { safeActor })
                chessViewModel.leaveRoomAndAwait(safeActor)
                dotsViewModel.leaveRoomAndAwait(safeActor)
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

    val allChats = (chatsState as? UiState.Success)?.data.orEmpty()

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
                            onSelectFilter = viewModel::selectWorldFilter,
                            onStartChatWithUser = { target ->
                                viewModel.startDirectMessageWithUser(target) {
                                    activeTab = WorkspaceNavTab.CHATS
                                    chatHubFilter = ChatHubFilter.ALL
                                }
                            },
                            onOpenUserProfile = viewModel::openWorldUserProfile,
                            onDismissUserProfile = viewModel::dismissWorldUserProfile,
                            onInviteUserToLudo = handleInviteWorldUserToLudo,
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
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                ChatListPane(
                                    currentUserId = viewModel.currentUserId,
                                    currentUser = currentUser,
                                    chatsState = chatsState,
                                    selectedChatId = selectedChatId,
                                    themeMode = themeSettings.themeMode,
                                    activeFilter = chatHubFilter,
                                    onSelectFilter = { filter ->
                                        chatHubFilter = filter
                                        activeTab = if (filter == ChatHubFilter.GROUPS) {
                                            WorkspaceNavTab.GROUPS
                                        } else {
                                            WorkspaceNavTab.CHATS
                                        }
                                    },
                                    onSelectChat = viewModel::selectChat,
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
                                    typingByChatId = homeTypingByChatId,
                                    activeVoiceByChannel = activeVoiceByChannel,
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
                                    chatTheme = themeSettings.chatTheme,
                                    updateSystemBars = false
                                ) {
                                    ConversationPane(
                                        chat = selectedRoom,
                                        currentUserId = viewModel.currentUserId,
                                        messagesState = messagesState,
                                        uploadState = uploadState,
                                        composerText = composerText,
                                        replyTarget = replyTarget,
                                        editingTarget = editingTarget,
                                        chatTheme = themeSettings.chatTheme,
                                        onSelectChatTheme = handleSelectChatTheme,
                                        recentlySentMessageIds = recentlySentMessageIds,
                                        showBackButton = false,
                                        onBack = { viewModel.selectChat(null) },
                                        onComposerTextChanged = viewModel::updateComposerText,
                                        onSendMessage = viewModel::sendMessage,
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
                                        onOpenPollModal = viewModel::openPollModal,
                                        onOpenDoodleModal = viewModel::openDoodleModal,
                                        onOpenGifPicker = viewModel::openGifPicker,
                                        onOpenPhotoLightbox = { url -> lightboxPhotoUrl = url },
                                        onOpenVideoPlayer = { url -> activeVideoUrl = url },
                                        onShowSnackbar = viewModel::emitSnackbar,
                                        onJoinLudoInvite = handleJoinLudoInvite,
                                        dmPresence = activeDmPresence,
                                        typingMembers = activeChatTypingMembers,
                                        onLifecycleResumedChanged = viewModel::setChatScreenResumed,
                                        onClearTypingOnLeave = { viewModel.clearTypingStatus(selectedRoom.id) },
                                        onRetryFailedMessage = viewModel::retryFailedMessage,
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
                                        openSearchTrigger = chatSearchTrigger,
                                        startVoiceTrigger = chatVoiceTrigger,
                                        modifier = Modifier.fillMaxSize()
                                    )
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
                // Single-pane mobile layout with state-preserving directional tab transitions
                // and iOS/Telegram-style GPU-accelerated parallax push-pop chat navigation.
                val selectedRoom = activeChat
                var lastRenderedRoom by remember { mutableStateOf(selectedRoom) }
                if (selectedRoom != null) {
                    lastRenderedRoom = selectedRoom
                }
                val tabStateHolder = rememberSaveableStateHolder()
                val chatPushProgress by animateFloatAsState(
                    targetValue = if (selectedRoom != null) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 480f),
                    label = "chat_parallax_progress"
                )

                BackHandler(enabled = selectedRoom != null || activeTab != WorkspaceNavTab.CHATS) {
                    if (selectedRoom != null) {
                        handleSelectChatDebounced(null)
                    } else {
                        activeTab = WorkspaceNavTab.CHATS
                        chatHubFilter = ChatHubFilter.ALL
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Underlying Home Tabs Shell — kept mounted so scroll positions stay intact
                    // and shifts -22% with a subtle 24% dark scrim as ConversationPane slides over.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = -size.width * 0.22f * chatPushProgress
                            }
                    ) {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                val fromIdx = initialState.ordinal
                                val toIdx = targetState.ordinal
                                val dir = if (toIdx >= fromIdx) 1 else -1
                                (slideInHorizontally(
                                    animationSpec = tween(180, easing = FastOutSlowInEasing)
                                ) { width -> (dir * width) / 14 } + fadeIn(
                                    animationSpec = tween(180, easing = FastOutSlowInEasing)
                                )).togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(140, easing = FastOutSlowInEasing)
                                    ) { width -> (-dir * width) / 14 } + fadeOut(
                                        animationSpec = tween(140, easing = FastOutSlowInEasing)
                                    )
                                )
                            },
                            label = "workspace_bottom_tabs",
                            modifier = Modifier.fillMaxSize()
                        ) { tab ->
                            tabStateHolder.SaveableStateProvider(key = tab.name) {
                                when (tab) {
                                    WorkspaceNavTab.WORLD -> {
                                        WorldScreen(
                                            currentUserId = viewModel.currentUserId,
                                            state = worldState,
                                            onlineUserIds = onlineUserIds,
                                            onScreenVisible = viewModel::onWorldTabOpened,
                                            onRefresh = viewModel::refreshWorldUsers,
                                            onLoadMore = viewModel::loadMoreWorldUsers,
                                            onSearchQueryChange = viewModel::updateWorldSearchQuery,
                                            onSelectFilter = viewModel::selectWorldFilter,
                                            onStartChatWithUser = { target ->
                                                viewModel.startDirectMessageWithUser(target) {
                                                    activeTab = WorkspaceNavTab.CHATS
                                                    chatHubFilter = ChatHubFilter.ALL
                                                }
                                            },
                                            onOpenUserProfile = viewModel::openWorldUserProfile,
                                            onDismissUserProfile = viewModel::dismissWorldUserProfile,
                                            onInviteUserToLudo = handleInviteWorldUserToLudo,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    WorkspaceNavTab.PROFILE -> {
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
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    WorkspaceNavTab.CHATS, WorkspaceNavTab.GROUPS -> {
                                        ChatListPane(
                                            currentUserId = viewModel.currentUserId,
                                            currentUser = currentUser,
                                            chatsState = chatsState,
                                            selectedChatId = selectedChatId,
                                            themeMode = themeSettings.themeMode,
                                            activeFilter = if (tab == WorkspaceNavTab.GROUPS) ChatHubFilter.GROUPS else chatHubFilter,
                                            onSelectFilter = { filter ->
                                                chatHubFilter = filter
                                                activeTab = if (filter == ChatHubFilter.GROUPS) {
                                                    WorkspaceNavTab.GROUPS
                                                } else {
                                                    WorkspaceNavTab.CHATS
                                                }
                                            },
                                            onSelectChat = { id -> handleSelectChatDebounced(id) },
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
                                            typingByChatId = homeTypingByChatId,
                                            activeVoiceByChannel = activeVoiceByChannel,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }

                        FloatingPillNavDock(
                            activeTab = activeTab,
                            onSelectTab = handleSelectTab,
                            onNewChat = viewModel::openNewChatModal,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    // Subtle 24% dark parallax scrim over Home list while Chat slides in
                    if (chatPushProgress > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 0.24f * chatPushProgress }
                                .background(Color.Black)
                        )
                    }

                    // Smooth hardware-accelerated ConversationPane push/pop overlay
                    AnimatedVisibility(
                        visible = selectedRoom != null,
                        enter = slideInHorizontally(
                            animationSpec = spring(dampingRatio = 0.90f, stiffness = 480f),
                            initialOffsetX = { fullWidth -> fullWidth }
                        ),
                        exit = slideOutHorizontally(
                            animationSpec = tween(210, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> fullWidth }
                        ),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val roomToShow = selectedRoom ?: lastRenderedRoom
                        if (roomToShow != null) {
                            MorganChatWindowTheme(
                                chatTheme = themeSettings.chatTheme,
                                updateSystemBars = selectedRoom != null
                            ) {
                                ConversationPane(
                                    chat = roomToShow,
                                    currentUserId = viewModel.currentUserId,
                                    messagesState = messagesState,
                                    uploadState = uploadState,
                                    composerText = composerText,
                                    replyTarget = replyTarget,
                                    editingTarget = editingTarget,
                                    chatTheme = themeSettings.chatTheme,
                                    onSelectChatTheme = handleSelectChatTheme,
                                    recentlySentMessageIds = recentlySentMessageIds,
                                    showBackButton = true,
                                    onBack = { handleSelectChatDebounced(null) },
                                    onComposerTextChanged = viewModel::updateComposerText,
                                    onSendMessage = viewModel::sendMessage,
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
                                    onOpenPollModal = viewModel::openPollModal,
                                    onOpenDoodleModal = viewModel::openDoodleModal,
                                    onOpenGifPicker = viewModel::openGifPicker,
                                    onOpenPhotoLightbox = { url -> lightboxPhotoUrl = url },
                                    onOpenVideoPlayer = { url -> activeVideoUrl = url },
                                    onShowSnackbar = viewModel::emitSnackbar,
                                    onJoinLudoInvite = handleJoinLudoInvite,
                                    dmPresence = activeDmPresence,
                                    typingMembers = activeChatTypingMembers,
                                    onLifecycleResumedChanged = viewModel::setChatScreenResumed,
                                    onClearTypingOnLeave = { viewModel.clearTypingStatus(roomToShow.id) },
                                    onRetryFailedMessage = viewModel::retryFailedMessage,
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
                                    openSearchTrigger = chatSearchTrigger,
                                    startVoiceTrigger = chatVoiceTrigger,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Slim (26.dp) non-blocking connectivity status pill — shown ONLY when offline or reconnecting
        val isDeviceOnline by com.example.data.NetworkMonitor.isOnline.collectAsStateWithLifecycle()
        val isDeviceReconnecting by com.example.data.NetworkMonitor.isReconnecting.collectAsStateWithLifecycle()
        AnimatedVisibility(
            visible = !isDeviceOnline || isDeviceReconnecting,
            enter = fadeIn(tween(180)) + expandVertically(tween(180)),
            exit = fadeOut(tween(220)) + shrinkVertically(tween(220)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 6.dp)
        ) {
            val pillBg = if (!isDeviceOnline) Color(0xE6281F1B) else Color(0xE61A2A22)
            val pillContent = if (!isDeviceOnline) Color(0xFFFFD8A8) else Color(0xFF9CE8C0)
            Surface(
                shape = CircleShape,
                color = pillBg,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .height(26.dp)
                    .testTag("network_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (!isDeviceOnline) Icons.Rounded.CloudOff else Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = pillContent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (!isDeviceOnline) "Offline • Using saved data" else "Connecting...",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        color = pillContent,
                        maxLines = 1
                    )
                }
            }
        }

        // Multiplayer Game Hub & Arena Overlay — smooth scaleIn(0.96f) + fadeIn(190ms)
        AnimatedVisibility(
            visible = isLudoOverlayOpen,
            enter = scaleIn(initialScale = 0.96f, animationSpec = tween(190, easing = FastOutSlowInEasing)) +
                fadeIn(animationSpec = tween(190, easing = FastOutSlowInEasing)),
            exit = scaleOut(targetScale = 0.96f, animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize()
        ) {
            BackHandler(enabled = true) {
                isLudoOverlayOpen = false
            }
            val activeStatus = ludoBoardState.meta?.status
            val inActiveMatch = ludoBoardState.activeRoomCode != null &&
                (ludoBoardState.isMatchEntered || activeStatus == LudoRoomStatus.PLAYING || activeStatus == LudoRoomStatus.FINISHED)

            if (chessUiState.activeRoomCode != null) {
                com.example.chess.ChessGameScreen(
                    uiState = chessUiState,
                    currentUserId = viewModel.currentUserId,
                    currentUserName = currentUserDisplayName.ifBlank { "Player" },
                    availableChats = allChats,
                    directoryUsers = directoryUsers,
                    onMakeMove = chessViewModel::makeMove,
                    onClaimTimeout = chessViewModel::claimTimeout,
                    onOfferDraw = chessViewModel::offerDraw,
                    onRespondToDraw = chessViewModel::respondToDraw,
                    onResign = chessViewModel::resign,
                    onRequestRematch = chessViewModel::requestRematch,
                    onSendReaction = chessViewModel::sendReaction,
                    onSendChatMessage = { text, stickerId ->
                        chessViewModel.sendChatMessage(
                            text = text,
                            senderName = currentUserDisplayName.ifBlank { "Player" },
                            stickerId = stickerId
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
                        viewModel.sendChessInviteToChat(chatId, normalized)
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
                    onLeaveRoom = {
                        chessViewModel.leaveRoom(currentUserDisplayName.ifBlank { "Player" })
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (dotsUiState.activeRoomCode != null) {
                com.example.dots.DotsGameScreen(
                    uiState = dotsUiState,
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
                        viewModel.sendDotsInviteToChat(chatId, normalized)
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
                    onLeaveRoom = {
                        dotsViewModel.leaveRoom(currentUserDisplayName.ifBlank { "Player" })
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (inActiveMatch) {
                val ludoRivalryText by ludoViewModel.activeRivalryText.collectAsStateWithLifecycle()
                LudoGameScreen(
                    currentUserId = viewModel.currentUserId,
                    boardState = ludoBoardState,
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
                    onRematch = ludoViewModel::requestRematch,
                    onLeaveRoom = ludoViewModel::leaveRoom,
                    onRetryRoom = ludoViewModel::retryActiveRoom,
                    onBackToLobby = ludoViewModel::dismissRoomErrorToLobby,
                    onDismissDebugBanner = ludoViewModel::dismissDebugBanner,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (isSnakesBoardActive) {
                com.example.snakes.SnakesGameScreen(
                    currentUserId = viewModel.currentUserId,
                    uiState = snakesUiState,
                    onRollDice = {
                        snakesViewModel.rollDice(currentUser?.username.orEmpty())
                    },
                    onSelectTheme = snakesViewModel::selectTheme,
                    onSendReaction = snakesViewModel::sendReaction,
                    onSendChatMessage = snakesViewModel::sendChatMessage,
                    onToggleChatDrawer = snakesViewModel::toggleChatDrawer,
                    onTurnAnimationFinished = snakesViewModel::onTurnAnimationFinished,
                    onRematch = {
                        snakesViewModel.rematch(currentUser?.username.orEmpty())
                    },
                    onLeaveRoom = {
                        snakesViewModel.leaveRoom(currentUser?.username.orEmpty())
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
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
                    onSnakesStartMatch = {
                        snakesViewModel.startOnlineMatch(currentUser?.username.orEmpty())
                    },
                    onSnakesLeaveRoom = {
                        snakesViewModel.leaveRoom(currentUser?.username.orEmpty())
                    },
                    onSnakesSendInviteToChat = { chatId, roomCode ->
                        val normalized = roomCode.trim().uppercase()
                        viewModel.sendSnakesInviteToChat(chatId, normalized)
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
                    onChessJoinRoom = { code -> chessViewModel.joinRoom(code, currentUser) },
                    onChessDismissError = chessViewModel::clearError,
                    dotsLobbyState = dotsLobbyState,
                    onDotsSelectGridSize = dotsViewModel::selectGridSize,
                    onDotsSelectMaxPlayers = dotsViewModel::selectMaxPlayers,
                    onDotsSelectTheme = dotsViewModel::selectTheme,
                    onDotsJoinCodeChanged = dotsViewModel::onJoinCodeChanged,
                    onDotsCreateRoom = { dotsViewModel.createRoom(currentUser) },
                    onDotsJoinRoom = { code -> dotsViewModel.joinRoom(code, currentUser) },
                    onDotsDismissError = dotsViewModel::clearError,
                    onBack = { isLudoOverlayOpen = false },
                    onSelectMaxPlayers = ludoViewModel::selectMaxPlayers,
                    onSelectGameMode = ludoViewModel::selectGameMode,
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
                    onSendInviteToChat = { chatId, roomCode ->
                        val normalized = roomCode.trim().uppercase()
                        viewModel.sendLudoInviteToChat(chatId, normalized)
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
        }

        // Instant Solo / Sandbox Local Ludo Arena (100% in-memory, ZERO Firebase writes)
        AnimatedVisibility(
            visible = isLocalLudoActive,
            enter = scaleIn(initialScale = 0.96f, animationSpec = tween(190, easing = FastOutSlowInEasing)) +
                fadeIn(animationSpec = tween(190, easing = FastOutSlowInEasing)),
            exit = scaleOut(targetScale = 0.96f, animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize()
        ) {
            BackHandler(enabled = true) {
                localLudoController.stopMatch()
            }
            LudoGameScreen(
                currentUserId = viewModel.currentUserId,
                boardState = localLudoBoardState,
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
        }

        // Strict Super Admin Command Center Overlay
        if (isAdminPanelOpen && isCurrentUserAdmin) {
            AdminPanelScreen(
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
                        chatHubFilter = ChatHubFilter.ALL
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

        // Create Group Full-Screen Overlay
        if (isCreateGroupOpen) {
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
                            chatHubFilter = ChatHubFilter.GROUPS
                        },
                        onError = onError
                    )
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Group Info & Admin Controls Full-Screen Overlay
        val activeGroupForInfo = activeChat
        if (isGroupInfoOpen && activeGroupForInfo != null && activeGroupForInfo.isGroup) {
            GroupInfoScreen(
                chat = activeGroupForInfo,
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
                        chatHubFilter = ChatHubFilter.ALL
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
                    viewModel.deleteActiveGroup {
                        isGroupInfoOpen = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        activeErrorBanner?.let { exactError ->
            CopyableErrorBanner(
                message = exactError,
                onDismiss = viewModel::dismissErrorBanner,
                modifier = Modifier
                    .align(Alignment.TopCenter)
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
                            chatHubFilter = ChatHubFilter.ALL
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
                }
            },
            onDismiss = { bannerId ->
                com.example.data.AppNotificationManager.dismissInAppBanner(bannerId)
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .widthIn(max = 560.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isLudoOverlayOpen) 118.dp else if (activeChat == null) 88.dp else 14.dp)
        )
    }

    val isAnyGameActive = isLudoOverlayOpen ||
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
                    chatHubFilter = ChatHubFilter.ALL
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
            onUploadCustomGifUri = { uri -> viewModel.sendCustomGifUri(context, uri) }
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
}
