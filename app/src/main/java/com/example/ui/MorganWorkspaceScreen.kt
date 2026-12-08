package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AccentPalette
import com.example.data.ThemeMode
import com.example.data.ThemeSettings
import com.example.data.UiState
import com.example.data.signOutUser
import com.example.ludo.LudoGameScreen
import com.example.ludo.LudoLobbyScreen
import com.example.ludo.LudoRepository
import com.example.ludo.LudoRoomStatus
import com.example.ludo.LudoViewModel
import com.example.ui.components.FloatingPillNavDock
import com.example.ui.components.WorkspaceNavTab

@Composable
fun MorganWorkspaceScreen(
    viewModel: ChatWorkspaceViewModel,
    themeSettings: ThemeSettings,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onCycleTheme: () -> Unit,
    onSelectAccentPalette: (AccentPalette) -> Unit,
    onToggleOledPureBlack: (Boolean) -> Unit,
    onCycleChatWallpaper: () -> Unit,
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

    var activeTab by remember { mutableStateOf(WorkspaceNavTab.CHATS) }
    var chatHubFilter by remember { mutableStateOf(ChatHubFilter.ALL) }
    var lightboxPhotoUrl by remember { mutableStateOf<String?>(null) }
    var activeVideoUrl by remember { mutableStateOf<String?>(null) }
    var isLudoOverlayOpen by remember { mutableStateOf(false) }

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
    val hasOngoingLudoRoom = ludoBoardState.activeRoomCode != null

    val handleJoinLudoInvite: (String) -> Unit = { roomCode ->
        val profile = currentUser
        isLudoOverlayOpen = true
        ludoViewModel.joinRoom(
            rawCode = roomCode,
            username = profile?.username.orEmpty(),
            displayName = profile?.displayName.orEmpty(),
            photoUrl = profile?.photoURL.orEmpty()
        )
    }

    val handleSelectThemeMode: (ThemeMode) -> Unit = { mode ->
        onSelectThemeMode(mode)
        viewModel.syncThemePreference(if (mode == ThemeMode.LIGHT) "candy" else "noir")
    }
    val handleCycleTheme: () -> Unit = {
        val next = themeSettings.themeMode.next()
        handleSelectThemeMode(next)
    }

    val handleSelectTab: (WorkspaceNavTab) -> Unit = { tab ->
        activeTab = tab
        when (tab) {
            WorkspaceNavTab.CHATS -> chatHubFilter = ChatHubFilter.ALL
            WorkspaceNavTab.GROUPS -> chatHubFilter = ChatHubFilter.GROUPS
            WorkspaceNavTab.PROFILE -> Unit
        }
    }

    val handleSignOut: () -> Unit = {
        if (ludoBoardState.activeRoomCode != null) {
            ludoViewModel.leaveRoom()
        }
        isLudoOverlayOpen = false
        viewModel.closeProfileModal()
        signOutUser(
            scope = scope,
            beforeSignOut = { viewModel.prepareForSignOut() }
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
            val isTwoPane = maxWidth >= 700.dp

            if (isTwoPane) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .width(360.dp)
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
                                onSignOut = handleSignOut,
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
                                onStartDemoChat = viewModel::openDemoAriaChat,
                                onOpenProfile = { activeTab = WorkspaceNavTab.PROFILE },
                                onCycleTheme = handleCycleTheme,
                                hasOngoingLudoRoom = hasOngoingLudoRoom,
                                onOpenLudo = { isLudoOverlayOpen = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        FloatingPillNavDock(
                            activeTab = activeTab,
                            onSelectTab = handleSelectTab,
                            onNewChat = viewModel::openNewChatModal,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    VerticalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        thickness = 1.dp,
                        modifier = Modifier.fillMaxHeight()
                    )

                    val selectedRoom = activeChat
                    if (selectedRoom != null) {
                        ConversationPane(
                            chat = selectedRoom,
                            currentUserId = viewModel.currentUserId,
                            messagesState = messagesState,
                            uploadState = uploadState,
                            composerText = composerText,
                            replyTarget = replyTarget,
                            editingTarget = editingTarget,
                            chatWallpaper = themeSettings.chatWallpaper,
                            showBackButton = false,
                            onBack = { viewModel.selectChat(null) },
                            onCycleWallpaper = onCycleChatWallpaper,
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
                            onSendVoiceNote = viewModel::sendVoiceNoteFile,
                            onOpenPollModal = viewModel::openPollModal,
                            onOpenDoodleModal = viewModel::openDoodleModal,
                            onOpenGifPicker = viewModel::openGifPicker,
                            onOpenPhotoLightbox = { url -> lightboxPhotoUrl = url },
                            onOpenVideoPlayer = { url -> activeVideoUrl = url },
                            onShowSnackbar = viewModel::emitSnackbar,
                            onJoinLudoInvite = handleJoinLudoInvite,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    } else {
                        EmptyConversationPane(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
                // Single-pane mobile layout with system BackHandler
                val selectedRoom = activeChat
                BackHandler(enabled = selectedRoom != null || activeTab != WorkspaceNavTab.CHATS) {
                    if (selectedRoom != null) {
                        viewModel.selectChat(null)
                    } else {
                        activeTab = WorkspaceNavTab.CHATS
                        chatHubFilter = ChatHubFilter.ALL
                    }
                }

                if (selectedRoom != null) {
                    ConversationPane(
                        chat = selectedRoom,
                        currentUserId = viewModel.currentUserId,
                        messagesState = messagesState,
                        uploadState = uploadState,
                        composerText = composerText,
                        replyTarget = replyTarget,
                        editingTarget = editingTarget,
                        chatWallpaper = themeSettings.chatWallpaper,
                        showBackButton = true,
                        onBack = { viewModel.selectChat(null) },
                        onCycleWallpaper = onCycleChatWallpaper,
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
                        onSendVoiceNote = viewModel::sendVoiceNoteFile,
                        onOpenPollModal = viewModel::openPollModal,
                        onOpenDoodleModal = viewModel::openDoodleModal,
                        onOpenGifPicker = viewModel::openGifPicker,
                        onOpenPhotoLightbox = { url -> lightboxPhotoUrl = url },
                        onOpenVideoPlayer = { url -> activeVideoUrl = url },
                        onShowSnackbar = viewModel::emitSnackbar,
                        onJoinLudoInvite = handleJoinLudoInvite,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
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
                                onSignOut = handleSignOut,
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
                                onStartDemoChat = viewModel::openDemoAriaChat,
                                onOpenProfile = { activeTab = WorkspaceNavTab.PROFILE },
                                onCycleTheme = handleCycleTheme,
                                hasOngoingLudoRoom = hasOngoingLudoRoom,
                                onOpenLudo = { isLudoOverlayOpen = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        FloatingPillNavDock(
                            activeTab = activeTab,
                            onSelectTab = handleSelectTab,
                            onNewChat = viewModel::openNewChatModal,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }

        // Multiplayer Ludo Overlay (Lobby & Game Arena) — preserves Chats Hub state underneath
        if (isLudoOverlayOpen) {
            BackHandler(enabled = true) {
                isLudoOverlayOpen = false
            }
            val activeStatus = ludoBoardState.meta?.status
            val inActiveMatch = ludoBoardState.activeRoomCode != null &&
                (activeStatus == LudoRoomStatus.PLAYING || activeStatus == LudoRoomStatus.FINISHED)

            if (inActiveMatch) {
                LudoGameScreen(
                    currentUserId = viewModel.currentUserId,
                    boardState = ludoBoardState,
                    chatMessagesFlow = ludoViewModel.chatMessages,
                    isChatExpandedFlow = ludoViewModel.isChatExpanded,
                    unreadCountFlow = ludoViewModel.unreadChatCount,
                    reactionBubblesFlow = ludoViewModel.reactionBubbles,
                    isMuted = ludoMuted,
                    onMinimizeToChats = { isLudoOverlayOpen = false },
                    onToggleMute = ludoViewModel::toggleMute,
                    onRollDice = ludoViewModel::onRollDiceTapped,
                    onTokenTapped = ludoViewModel::onTokenTapped,
                    onToggleChatExpanded = ludoViewModel::toggleChatExpanded,
                    onSendQuickReaction = { reaction ->
                        ludoViewModel.sendInGameChat(reaction, isQuickEmoji = true)
                    },
                    onSendChatMessage = { text ->
                        ludoViewModel.sendInGameChat(text, isQuickEmoji = false)
                    },
                    onRematch = ludoViewModel::requestRematch,
                    onLeaveRoom = ludoViewModel::leaveRoom,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LudoLobbyScreen(
                    currentUser = currentUser,
                    currentUserId = viewModel.currentUserId,
                    lobbyState = ludoLobbyState,
                    boardState = ludoBoardState,
                    availableChats = allChats,
                    onBack = { isLudoOverlayOpen = false },
                    onSelectMaxPlayers = ludoViewModel::selectMaxPlayers,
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
                        viewModel.sendLudoInviteToChat(chatId, roomCode)
                    },
                    onCopyCodeFeedback = {
                        viewModel.emitSnackbar(ludoCodeCopiedMsg)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isLudoOverlayOpen) 118.dp else if (activeChat == null) 88.dp else 14.dp)
        )
    }

    if (newChatModalState.isOpen) {
        NewChatModalSheet(
            state = newChatModalState,
            onDismiss = viewModel::closeNewChatModal,
            onSelectTab = viewModel::selectNewChatTab,
            onUserIdChanged = viewModel::updateSearchUserIdInput,
            onGroupNameChanged = viewModel::updateGroupNameInput,
            onSearchUser = viewModel::searchUserByUserId,
            onStartDirectMessage = viewModel::startDirectMessageWithFoundUser,
            onStartDemoChat = viewModel::openDemoAriaChat,
            onRemoveGroupMember = viewModel::removeGroupMember,
            onCreateGroup = viewModel::createGroupConversation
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
        GifPickerModalSheet(
            state = gifPickerState,
            onDismiss = viewModel::closeGifPicker,
            onQueryChanged = viewModel::updateGifQuery,
            onSelectGif = viewModel::sendGif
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
}
