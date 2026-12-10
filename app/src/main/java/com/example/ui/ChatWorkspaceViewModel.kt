package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.AuthIdentityHelper
import com.example.data.AuthSyncWarningStore
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.DiagnosticErrorFormatter
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.GifItem
import com.example.data.GmailVerifyOutcome
import com.example.data.MediaProcessor
import com.example.data.MediaStorageService
import com.example.data.UserIdAuthService
import java.util.Locale
import com.example.data.MessageDeliveryStatus
import com.example.data.MessageType
import com.example.data.OptimisticMessageMerger
import com.example.data.ParticipantSummary
import com.example.data.PollData
import com.example.data.PollOption
import com.example.data.ReplyPreview
import com.example.data.TypingMemberInfo
import com.example.data.UiState
import com.example.data.UserPresenceInfo
import com.example.data.UserPrivateDetails
import com.example.data.UserProfile
import com.example.data.UserSessionLog
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

import kotlinx.coroutines.Job

data class ActiveMessagesState(
    val isLoading: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val errorMessage: String? = null,
    val canLoadOlder: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val isSending: Boolean = false
)

data class MediaUploadState(
    val isUploading: Boolean = false,
    val progress: Float = 0f,
    val statusLabel: String = "",
    val previewUri: Uri? = null
)

data class NewChatModalState(
    val isOpen: Boolean = false,
    val selectedTab: Int = 0, // 0 = Direct Message, 1 = New Group
    val userIdInput: String = "",
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val foundUser: UserProfile? = null,
    val groupName: String = "",
    val selectedGroupMembers: List<UserProfile> = emptyList(),
    val isSubmitting: Boolean = false
)

data class ProfileModalState(
    val isOpen: Boolean = false,
    val displayNameInput: String = "",
    val bioInput: String = "",
    val statusMessageInput: String = "",
    val phoneNumberInput: String = "",
    val gmailInput: String = "",
    val dateOfBirthInput: String = "",
    val genderInput: String = "",
    val cityInput: String = "",
    val interestsInput: List<String> = emptyList(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

data class GifPickerState(
    val isOpen: Boolean = false,
    val query: String = "",
    val isLoading: Boolean = false,
    val isGiphyConfigured: Boolean = false,
    val items: List<GifItem> = MediaStorageService.BUILT_IN_REACTIONS
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatWorkspaceViewModel(
    private val repository: ChatRepository,
    val currentUserId: String,
    private val storageService: MediaStorageService = MediaStorageService()
) : ViewModel() {

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _replyTarget = MutableStateFlow<ChatMessage?>(null)
    val replyTarget: StateFlow<ChatMessage?> = _replyTarget.asStateFlow()

    private val _editingTarget = MutableStateFlow<ChatMessage?>(null)
    val editingTarget: StateFlow<ChatMessage?> = _editingTarget.asStateFlow()

    private val _uploadState = MutableStateFlow(MediaUploadState())
    val uploadState: StateFlow<MediaUploadState> = _uploadState.asStateFlow()
    private var activeUploadJob: Job? = null

    private val _olderMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _pendingMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _isLoadingOlder = MutableStateFlow(false)
    private val _isSending = MutableStateFlow(false)
    private val _exhaustedOlder = MutableStateFlow(false)
    private var oldestLoadedCursor: DocumentSnapshot? = null

    private val _newChatModalState = MutableStateFlow(NewChatModalState())
    val newChatModalState: StateFlow<NewChatModalState> = _newChatModalState.asStateFlow()

    private val _profileModalState = MutableStateFlow(ProfileModalState())
    val profileModalState: StateFlow<ProfileModalState> = _profileModalState.asStateFlow()

    private val _activeErrorBanner = MutableStateFlow<String?>(null)
    val activeErrorBanner: StateFlow<String?> = _activeErrorBanner.asStateFlow()

    fun dismissErrorBanner() {
        _activeErrorBanner.value = null
        AuthSyncWarningStore.clear()
    }

    private fun reportExactError(action: String, error: Throwable): String {
        val exact = DiagnosticErrorFormatter.format(error, action)
        _activeErrorBanner.value = exact
        _snackbarEvents.tryEmit(exact)
        return exact
    }

    private val _gifPickerState = MutableStateFlow(
        GifPickerState(isGiphyConfigured = storageService.isGiphyConfigured)
    )
    val gifPickerState: StateFlow<GifPickerState> = _gifPickerState.asStateFlow()
    private var typingClearJob: Job? = null
    private val _isChatForegroundResumed = MutableStateFlow(false)
    private val syncedDeliveryCursors = mutableMapOf<String, Long>()
    private val syncedReadCursors = mutableMapOf<String, Long>()

    private val _isPollModalOpen = MutableStateFlow(false)
    val isPollModalOpen: StateFlow<Boolean> = _isPollModalOpen.asStateFlow()

    private val _isDoodleModalOpen = MutableStateFlow(false)
    val isDoodleModalOpen: StateFlow<Boolean> = _isDoodleModalOpen.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _isUploadingAvatar = MutableStateFlow(false)
    val isUploadingAvatar: StateFlow<Boolean> = _isUploadingAvatar.asStateFlow()

    private val _isVerifyingGmail = MutableStateFlow(false)
    val isVerifyingGmail: StateFlow<Boolean> = _isVerifyingGmail.asStateFlow()

    private val _showGmailReauthDialog = MutableStateFlow(false)
    val showGmailReauthDialog: StateFlow<Boolean> = _showGmailReauthDialog.asStateFlow()

    private val _gmailReauthError = MutableStateFlow<String?>(null)
    val gmailReauthError: StateFlow<String?> = _gmailReauthError.asStateFlow()

    private val _isSavingAccountSetup = MutableStateFlow(false)
    val isSavingAccountSetup: StateFlow<Boolean> = _isSavingAccountSetup.asStateFlow()

    private val _accountSetupError = MutableStateFlow<String?>(null)
    val accountSetupError: StateFlow<String?> = _accountSetupError.asStateFlow()

    private val _isUpdatingPassword = MutableStateFlow(false)
    val isUpdatingPassword: StateFlow<Boolean> = _isUpdatingPassword.asStateFlow()

    private val _passwordUpdateError = MutableStateFlow<String?>(null)
    val passwordUpdateError: StateFlow<String?> = _passwordUpdateError.asStateFlow()

    private val _profileRefreshTrigger = MutableStateFlow(0)
    private val _localProfilePatch = MutableStateFlow<UserProfile?>(null)

    private val _worldState = MutableStateFlow(
        WorldDirectoryState(
            users = com.example.data.AppPreloader.usersById.value.values.toList()
        )
    )
    val worldState: StateFlow<WorldDirectoryState> = _worldState.asStateFlow()
    private var worldLastVisible: DocumentSnapshot? = null
    private var worldLoadedOnce: Boolean = false
    private var worldSearchJob: Job? = null

    val deletedUserIds: StateFlow<Set<String>> = repository.observeDeletedUserIds()
        .catch { emit(emptySet()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    val onlineUserIds: StateFlow<Set<String>> = repository.observeOnlineUserIds()
        .catch { emit(emptySet()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    val currentUserProfile: StateFlow<UserProfile?> = combine(
        _profileRefreshTrigger.flatMapLatest {
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing profile — staying signed in with fallback profile", firestoreError ?: error)
                    emit(null)
                }
        },
        _localProfilePatch
    ) { remote, localPatch ->
        when {
            remote != null && localPatch != null -> remote.copy(
                displayName = localPatch.displayName.ifBlank { remote.displayName },
                contactEmail = localPatch.contactEmail,
                phoneNumber = localPatch.phoneNumber,
                dateOfBirth = localPatch.dateOfBirth,
                gender = localPatch.gender,
                city = localPatch.city,
                bio = localPatch.bio,
                accountSetupCompleted = localPatch.accountSetupCompleted
            )
            remote != null -> remote
            localPatch != null -> localPatch
            else -> fallbackCurrentUserProfile()
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = fallbackCurrentUserProfile()
    )

    val privateDetails: StateFlow<UserPrivateDetails?> = repository.observePrivateDetails(currentUserId)
        .catch { error ->
            val firestoreError = unwrapFirestoreException(error)
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing private details", firestoreError ?: error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val recentSessions: StateFlow<List<UserSessionLog>> = repository.observeRecentSessions(currentUserId)
        .catch { error ->
            val firestoreError = unwrapFirestoreException(error)
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing sessions", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val chatsState: StateFlow<UiState<List<ChatRoom>>> = combine(
        repository.observeUserChats(currentUserId),
        deletedUserIds
    ) { rooms, deletedIds ->
        val resolved = if (deletedIds.isEmpty()) {
            rooms
        } else {
            rooms.map { room ->
                val hasDeletedParticipant = room.participantIds.any { it in deletedIds }
                if (!hasDeletedParticipant) {
                    room
                } else {
                    val patchedInfo = room.participantInfo.toMutableMap()
                    room.participantIds.filter { it in deletedIds }.forEach { delUid ->
                        patchedInfo[delUid] = ParticipantSummary(
                            displayName = "Deleted User",
                            photoURL = "",
                            username = ""
                        )
                    }
                    room.copy(participantInfo = patchedInfo)
                }
            }
        }
        com.example.data.AppPreloader.updateCachedChats(resolved)
        UiState.Success(resolved) as UiState<List<ChatRoom>>
    }
        .catch { error ->
            val firestoreError = unwrapFirestoreException(error)
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing chats", root)
            val fallback = com.example.data.AppPreloader.cachedChats.value
            if (fallback.isNotEmpty()) {
                emit(UiState.Success(fallback))
            } else {
                emit(UiState.Error(root.localizedMessage ?: "Unable to load conversations"))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = com.example.data.AppPreloader.cachedChats.value
                .takeIf { it.isNotEmpty() }
                ?.let { UiState.Success(it) }
                ?: UiState.Loading
        )

    val activeChat: StateFlow<ChatRoom?> = combine(chatsState, selectedChatId) { state, chatId ->
        if (chatId == null) return@combine null
        (state as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    val activeChatTypingMembers: StateFlow<List<TypingMemberInfo>> = _selectedChatId
        .flatMapLatest { chatId ->
            if (chatId == null) flowOf(emptyList())
            else repository.observeTypingMembers(chatId, currentUserId).catch { emit(emptyList()) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val homeTypingByChatId: StateFlow<Map<String, List<TypingMemberInfo>>> = chatsState
        .map { state ->
            (state as? UiState.Success)?.data?.map { it.id }?.sorted().orEmpty()
        }
        .distinctUntilChanged()
        .flatMapLatest { chatIds ->
            if (chatIds.isEmpty()) flowOf(emptyMap())
            else repository.observeTypingForChats(chatIds, currentUserId).catch { emit(emptyMap()) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap()
        )

    val activeDmPresence: StateFlow<UserPresenceInfo> = activeChat
        .map { chat ->
            if (chat == null || chat.isGroup) ""
            else chat.participantIds.firstOrNull { it != currentUserId }.orEmpty()
        }
        .flatMapLatest { otherUid ->
            if (otherUid.isBlank()) flowOf(UserPresenceInfo())
            else repository.observeUserPresence(otherUid).catch { emit(UserPresenceInfo()) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UserPresenceInfo()
        )

    private sealed interface LiveMessagesStream {
        data object Idle : LiveMessagesStream
        data object Loading : LiveMessagesStream
        data class Ready(
            val messages: List<ChatMessage>,
            val oldestSnapshot: DocumentSnapshot?,
            val mightHaveMore: Boolean
        ) : LiveMessagesStream
        data class Failed(val message: String) : LiveMessagesStream
    }

    private val liveMessagesFlow: StateFlow<LiveMessagesStream> = _selectedChatId
        .flatMapLatest { chatId ->
            if (chatId == null) {
                flowOf(LiveMessagesStream.Idle)
            } else {
                val cachedForChat = com.example.data.AppPreloader.cachedMessagesByChatId.value[chatId]
                var seededIncomingIds = false
                var lastSeenIncomingId: String? = cachedForChat?.lastOrNull()?.id
                val baseFlow = repository.observeLatestMessages(chatId, currentUserId)
                    .map<_, LiveMessagesStream> { window ->
                        if (oldestLoadedCursor == null) {
                            oldestLoadedCursor = window.oldestSnapshot
                        }
                        val latest = window.messages.lastOrNull()
                        if (!seededIncomingIds) {
                            seededIncomingIds = true
                            lastSeenIncomingId = latest?.id
                        } else if (
                            latest != null &&
                            latest.id != lastSeenIncomingId &&
                            latest.senderId.isNotBlank() &&
                            latest.senderId != currentUserId &&
                            !latest.deleted
                        ) {
                            lastSeenIncomingId = latest.id
                            if (_isChatForegroundResumed.value) {
                                FeedbackManager.playMessageReceived()
                            }
                        } else if (latest != null) {
                            lastSeenIncomingId = latest.id
                        }
                        com.example.data.AppPreloader.updateCachedMessages(chatId, window.messages)
                        LiveMessagesStream.Ready(
                            messages = window.messages,
                            oldestSnapshot = window.oldestSnapshot,
                            mightHaveMore = window.mightHaveMore
                        )
                    }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreException(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing messages for $chatId", root)
                        emit(LiveMessagesStream.Failed(root.localizedMessage ?: "Unable to load messages"))
                    }
                if (!cachedForChat.isNullOrEmpty()) {
                    kotlinx.coroutines.flow.flow {
                        emit(
                            LiveMessagesStream.Ready(
                                messages = cachedForChat,
                                oldestSnapshot = null,
                                mightHaveMore = false
                            )
                        )
                        baseFlow.collect { emit(it) }
                    }
                } else {
                    baseFlow
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LiveMessagesStream.Idle
        )

    val activeMessagesState: StateFlow<ActiveMessagesState> = combine(
        liveMessagesFlow,
        _olderMessages,
        _pendingMessages,
        _isLoadingOlder,
        _isSending,
        _exhaustedOlder
    ) { values ->
        val live = values[0] as LiveMessagesStream
        @Suppress("UNCHECKED_CAST")
        val older = values[1] as List<ChatMessage>
        @Suppress("UNCHECKED_CAST")
        val pending = values[2] as List<ChatMessage>
        val loadingOlder = values[3] as Boolean
        val sending = values[4] as Boolean
        val exhaustedOlder = values[5] as Boolean

        when (live) {
            LiveMessagesStream.Idle -> ActiveMessagesState()
            LiveMessagesStream.Loading -> ActiveMessagesState(isLoading = true)
            is LiveMessagesStream.Failed -> ActiveMessagesState(errorMessage = live.message)
            is LiveMessagesStream.Ready -> {
                val mergedMessages = OptimisticMessageMerger.merge(
                    older = older,
                    live = live.messages,
                    optimistic = pending
                )
                val canLoadMore = !exhaustedOlder &&
                    (oldestLoadedCursor != null) &&
                    (live.mightHaveMore || older.isNotEmpty())

                ActiveMessagesState(
                    isLoading = false,
                    messages = mergedMessages,
                    errorMessage = null,
                    canLoadOlder = canLoadMore,
                    isLoadingOlder = loadingOlder,
                    isSending = sending
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ActiveMessagesState()
    )

    init {
        syncUserProfileOnce()
        repository.startUserPresence(currentUserId)
        viewModelScope.launch {
            AuthSyncWarningStore.warning.collect { warning ->
                if (!warning.isNullOrBlank()) {
                    _activeErrorBanner.value = warning
                }
            }
        }
        viewModelScope.launch {
            currentUserProfile.collect { profile ->
                if (profile != null && profile.username.isNotBlank()) {
                    ActivityLogger.updateActiveUsername(profile.username)
                }
            }
        }
        // Step 2 (Delivered): Whenever this device receives an incoming chat update while online,
        // advance deliveryCursors.{currentUserId} even if the chat is not currently open.
        viewModelScope.launch {
            chatsState.collect { state ->
                val chats = (state as? UiState.Success)?.data ?: return@collect
                chats.forEach { chat ->
                    val incomingTs = chat.lastMessageTimestampMs
                    val isIncoming = chat.lastMessageSenderId.isNotBlank() &&
                        chat.lastMessageSenderId != currentUserId
                    val remoteDeliveryCursor = chat.deliveryCursors[currentUserId] ?: 0L
                    val localDeliveryCursor = syncedDeliveryCursors[chat.id] ?: 0L
                    if (isIncoming && incomingTs > 0L && incomingTs > remoteDeliveryCursor && incomingTs > localDeliveryCursor) {
                        syncedDeliveryCursors[chat.id] = incomingTs
                        launch {
                            repository.markChatDelivered(chat.id, currentUserId, incomingTs)
                                .onFailure {
                                    if (syncedDeliveryCursors[chat.id] == incomingTs) {
                                        syncedDeliveryCursors.remove(chat.id)
                                    }
                                }
                        }
                    }
                }
            }
        }
        // Step 3 (Seen): ONLY when ConversationPane is open AND lifecycle is RESUMED,
        // advance both deliveryCursors and readCursors to the newest incoming server timestamp.
        viewModelScope.launch {
            combine(activeChat, activeMessagesState, _isChatForegroundResumed) { chat, msgState, isResumed ->
                Triple(chat, msgState.messages, isResumed)
            }.collect { (chat, messages, isResumed) ->
                if (!isResumed || chat == null) return@collect
                val latestIncomingMsgTs = messages
                    .asSequence()
                    .filter { it.senderId.isNotBlank() && it.senderId != currentUserId && it.serverTimestampMs > 0L }
                    .maxOfOrNull { it.serverTimestampMs } ?: 0L
                val latestIncomingChatTs = if (
                    chat.lastMessageSenderId.isNotBlank() && chat.lastMessageSenderId != currentUserId
                ) {
                    chat.lastMessageTimestampMs
                } else {
                    0L
                }
                val targetTs = maxOf(latestIncomingMsgTs, latestIncomingChatTs)
                val remoteReadCursor = chat.readCursors[currentUserId] ?: 0L
                val localReadCursor = syncedReadCursors[chat.id] ?: 0L
                if (targetTs > 0L && targetTs > remoteReadCursor && targetTs > localReadCursor) {
                    syncedReadCursors[chat.id] = targetTs
                    if (targetTs > (syncedDeliveryCursors[chat.id] ?: 0L)) {
                        syncedDeliveryCursors[chat.id] = targetTs
                    }
                    launch {
                        repository.markChatRead(chat.id, currentUserId, targetTs)
                            .onFailure {
                                if (syncedReadCursors[chat.id] == targetTs) {
                                    syncedReadCursors.remove(chat.id)
                                }
                            }
                    }
                } else if (chat.unreadCountFor(currentUserId) > 0 && targetTs == 0L) {
                    launch {
                        repository.markChatRead(chat.id, currentUserId, 0L)
                    }
                }
            }
        }
    }

    private fun syncUserProfileOnce() {
        val firebaseUser = Firebase.auth.currentUser ?: return
        if (firebaseUser.uid != currentUserId) return
        viewModelScope.launch {
            repository.upsertUserOnLogin(firebaseUser).onFailure { err ->
                reportExactError("Profile sync warning", err)
            }
        }
    }

    // --- Connect with the World Directory ---

    fun onWorldTabOpened() {
        ActivityLogger.log(
            eventType = ActivityLogEvent.WORLD_OPENED,
            screen = "World",
            uidOverride = currentUserId
        )
        ActivityLogger.recordUserFootprint(uid = currentUserId, lastScreen = "World")
        if (!worldLoadedOnce) {
            refreshWorldUsers()
        }
    }

    fun refreshWorldUsers() {
        if (_worldState.value.isLoadingInitial) return
        worldLastVisible = null
        viewModelScope.launch {
            _worldState.update { it.copy(isLoadingInitial = true, errorMessage = null) }
            launch {
                repository.fetchTotalUsersCount().onSuccess { count ->
                    _worldState.update { it.copy(totalRegisteredCount = count) }
                }
            }
            val result = repository.fetchWorldUsersPage(pageSize = 30L, startAfter = null)
            result.onSuccess { page ->
                worldLoadedOnce = true
                worldLastVisible = page.lastVisible
                com.example.data.AppPreloader.updateCachedUsers(page.users)
                _worldState.update {
                    it.copy(
                        users = page.users,
                        hasMore = page.hasMore,
                        isLoadingInitial = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Couldn't load the World directory"
                ActivityLogger.log(
                    eventType = ActivityLogEvent.DB_ERROR,
                    screen = "World",
                    payload = mapOf("action" to "fetchWorldUsers", "error" to msg),
                    uidOverride = currentUserId
                )
                _worldState.update { it.copy(isLoadingInitial = false, errorMessage = msg) }
            }
        }
    }

    fun loadMoreWorldUsers() {
        val cur = _worldState.value
        val cursor = worldLastVisible ?: return
        if (cur.isLoadingInitial || cur.isLoadingMore || !cur.hasMore) return
        viewModelScope.launch {
            _worldState.update { it.copy(isLoadingMore = true) }
            val result = repository.fetchWorldUsersPage(pageSize = 30L, startAfter = cursor)
            result.onSuccess { page ->
                worldLastVisible = page.lastVisible
                _worldState.update { state ->
                    val existingUids = state.users.map { it.uid }.toSet()
                    val fresh = page.users.filter { it.uid !in existingUids }
                    state.copy(
                        users = state.users + fresh,
                        hasMore = page.hasMore,
                        isLoadingMore = false
                    )
                }
            }.onFailure { err ->
                _worldState.update { it.copy(isLoadingMore = false) }
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't load more users")
            }
        }
    }

    fun updateWorldSearchQuery(query: String) {
        val capped = query.take(40)
        _worldState.update { it.copy(searchQuery = capped) }
        worldSearchJob?.cancel()
        val cleaned = ChatSchemaConstants.normalizeUsername(capped)
        if (cleaned.length < 2) {
            _worldState.update { it.copy(remoteSearchUsers = emptyList(), isSearchingRemote = false) }
            return
        }
        worldSearchJob = viewModelScope.launch {
            delay(360L)
            _worldState.update { it.copy(isSearchingRemote = true) }
            ActivityLogger.log(
                eventType = ActivityLogEvent.WORLD_SEARCH,
                screen = "World",
                payload = mapOf("query" to cleaned),
                uidOverride = currentUserId
            )
            repository.searchUsersByPrefix(cleaned, limit = 30L)
                .onSuccess { found ->
                    _worldState.update { it.copy(remoteSearchUsers = found, isSearchingRemote = false) }
                }
                .onFailure {
                    _worldState.update { it.copy(isSearchingRemote = false) }
                }
        }
    }

    fun selectWorldFilter(filter: WorldFilter) {
        _worldState.update { it.copy(activeFilter = filter) }
    }

    fun openWorldUserProfile(user: UserProfile) {
        _worldState.update { it.copy(selectedPreviewUser = user) }
        ActivityLogger.log(
            eventType = ActivityLogEvent.PROFILE_VIEWED,
            screen = "World",
            payload = mapOf(
                "targetUid" to user.uid,
                "targetUsername" to user.username
            ),
            uidOverride = currentUserId
        )
    }

    fun dismissWorldUserProfile() {
        _worldState.update { it.copy(selectedPreviewUser = null) }
    }

    fun applyUserWorldVisibility(uid: String, hidden: Boolean) {
        if (uid.isBlank()) return
        if (hidden) {
            _worldState.update { state ->
                state.copy(
                    users = state.users.filterNot { it.uid == uid },
                    remoteSearchUsers = state.remoteSearchUsers.filterNot { it.uid == uid },
                    selectedPreviewUser = state.selectedPreviewUser?.takeUnless { it.uid == uid }
                )
            }
        } else {
            refreshWorldUsers()
        }
    }

    fun startDirectMessageWithUser(target: UserProfile, onOpened: () -> Unit = {}) {
        if (target.uid == currentUserId) return
        if (_worldState.value.startingDmUid != null) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        viewModelScope.launch {
            _worldState.update { it.copy(startingDmUid = target.uid) }
            val result = repository.getOrCreateDirectChat(me, target)
            _worldState.update { it.copy(startingDmUid = null) }
            result.onSuccess { chatId ->
                ActivityLogger.log(
                    eventType = ActivityLogEvent.DM_CREATED,
                    screen = "World",
                    payload = mapOf(
                        "chatId" to chatId,
                        "targetUid" to target.uid,
                        "targetUsername" to target.username
                    ),
                    uidOverride = currentUserId
                )
                selectChat(chatId)
                onOpened()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Couldn't open direct message"
                ActivityLogger.log(
                    eventType = ActivityLogEvent.DB_ERROR,
                    screen = "World",
                    payload = mapOf("action" to "startDM", "error" to msg),
                    uidOverride = currentUserId
                )
                _snackbarEvents.tryEmit(msg)
            }
        }
    }

    fun setChatScreenResumed(resumed: Boolean) {
        _isChatForegroundResumed.value = resumed
        if (!resumed) {
            clearTypingStatus()
        }
    }

    fun clearTypingStatus(chatId: String? = _selectedChatId.value) {
        typingClearJob?.cancel()
        typingClearJob = null
        val targetChatId = chatId?.takeIf { it.isNotBlank() } ?: return
        repository.setTypingStatus(
            chatId = targetChatId,
            uid = currentUserId,
            isTyping = false
        )
    }

    fun selectChat(chatId: String?) {
        val previousChatId = _selectedChatId.value
        if (previousChatId == chatId) return
        if (previousChatId != null) {
            clearTypingStatus(previousChatId)
        }
        _selectedChatId.value = chatId
        if (!chatId.isNullOrBlank()) {
            FeedbackManager.warmUpChatAudio()
        }
        _olderMessages.value = emptyList()
        _pendingMessages.value = emptyList()
        _isLoadingOlder.value = false
        _exhaustedOlder.value = false
        _replyTarget.value = null
        _editingTarget.value = null
        _composerText.value = ""
        oldestLoadedCursor = null
    }

    suspend fun prepareForSignOut() {
        _isChatForegroundResumed.value = false
        clearTypingStatus()
        activeUploadJob?.cancel()
        _uploadState.value = MediaUploadState()
        _selectedChatId.value = null
        _olderMessages.value = emptyList()
        _pendingMessages.value = emptyList()
        _replyTarget.value = null
        _editingTarget.value = null
        repository.stopUserPresence(currentUserId)
    }

    fun updateComposerText(newText: String) {
        if (newText.length <= ChatSchemaConstants.MAX_MESSAGE_LENGTH) {
            _composerText.value = newText
            val chatId = _selectedChatId.value ?: return
            typingClearJob?.cancel()
            if (newText.isBlank()) {
                repository.setTypingStatus(
                    chatId = chatId,
                    uid = currentUserId,
                    isTyping = false
                )
            } else {
                val myDisplayName = currentUserProfile.value?.displayName.orEmpty()
                repository.setTypingStatus(
                    chatId = chatId,
                    uid = currentUserId,
                    displayName = myDisplayName,
                    isTyping = true
                )
                typingClearJob = viewModelScope.launch {
                    delay(3000L)
                    repository.setTypingStatus(
                        chatId = chatId,
                        uid = currentUserId,
                        isTyping = false
                    )
                }
            }
        }
    }

    fun startReply(message: ChatMessage) {
        if (message.deleted) return
        _editingTarget.value = null
        _replyTarget.value = message
    }

    fun cancelReply() {
        _replyTarget.value = null
    }

    fun startEditing(message: ChatMessage) {
        if (message.deleted || message.senderId != currentUserId || message.messageType != MessageType.TEXT) return
        _replyTarget.value = null
        _editingTarget.value = message
        _composerText.value = message.text
    }

    fun cancelEditing() {
        _editingTarget.value = null
        _composerText.value = ""
    }

    fun cancelUpload() {
        activeUploadJob?.cancel()
        activeUploadJob = null
        _uploadState.value = MediaUploadState()
        _snackbarEvents.tryEmit("Upload cancelled")
    }

    fun toggleReaction(messageId: String, emoji: String) {
        val chatId = _selectedChatId.value ?: return
        viewModelScope.launch {
            repository.toggleReaction(
                chatId = chatId,
                messageId = messageId,
                emoji = emoji,
                reactorUid = currentUserId
            ).onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't update reaction")
            }
        }
    }

    fun pinMessage(message: ChatMessage) {
        val chatId = _selectedChatId.value ?: return
        if (message.deleted) return
        viewModelScope.launch {
            repository.pinMessage(
                chatId = chatId,
                messageId = message.id,
                snippet = message.previewSnippet()
            ).onSuccess {
                _snackbarEvents.tryEmit("Message pinned")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't pin message")
            }
        }
    }

    fun unpinMessage() {
        val chatId = _selectedChatId.value ?: return
        viewModelScope.launch {
            repository.pinMessage(chatId = chatId, messageId = null, snippet = null)
        }
    }

    fun openPollModal() {
        _isPollModalOpen.value = true
    }

    fun closePollModal() {
        _isPollModalOpen.value = false
    }

    fun openDoodleModal() {
        _isDoodleModalOpen.value = true
    }

    fun closeDoodleModal() {
        _isDoodleModalOpen.value = false
    }

    fun openGifPicker() {
        _gifPickerState.update {
            it.copy(
                isOpen = true,
                isLoading = false,
                isGiphyConfigured = false,
                items = storageService.searchGifs(it.query)
            )
        }
    }

    fun closeGifPicker() {
        _gifPickerState.update { it.copy(isOpen = false, isLoading = false) }
    }

    fun updateGifQuery(query: String) {
        _gifPickerState.update {
            it.copy(
                query = query,
                isLoading = false,
                items = storageService.searchGifs(query)
            )
        }
    }

    fun loadOlderMessages() {
        val chatId = _selectedChatId.value ?: return
        val cursor = oldestLoadedCursor ?: return
        if (_isLoadingOlder.value || _exhaustedOlder.value) return

        viewModelScope.launch {
            _isLoadingOlder.value = true
            val result = repository.loadOlderMessages(chatId, cursor)
            result.onSuccess { page ->
                if (page.messages.isEmpty()) {
                    _exhaustedOlder.value = true
                } else {
                    val existingIds = _olderMessages.value.map { it.id }.toSet()
                    val newOnes = page.messages.filter { it.id !in existingIds }
                    _olderMessages.value = newOnes + _olderMessages.value
                    oldestLoadedCursor = page.oldestSnapshot
                    if (!page.hasMore) _exhaustedOlder.value = true
                }
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't load older messages")
            }
            _isLoadingOlder.value = false
        }
    }

    fun sendMessage() {
        val chatId = _selectedChatId.value ?: return
        val text = _composerText.value.trim()
        if (text.isEmpty()) return

        clearTypingStatus(chatId)

        val editing = _editingTarget.value
        if (editing != null) {
            val isLatest = activeMessagesState.value.messages.lastOrNull { !it.isSendingLocal && !it.isFailedLocal }?.id == editing.id
            _editingTarget.value = null
            _composerText.value = ""
            _isSending.value = true
            viewModelScope.launch {
                repository.editMessage(
                    chatId = chatId,
                    messageId = editing.id,
                    newText = text,
                    isLatestMessage = isLatest
                ).onSuccess {
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.MESSAGE_EDITED,
                        screen = "Conversation",
                        payload = mapOf("chatId" to chatId, "messageId" to editing.id),
                        uidOverride = currentUserId
                    )
                }.onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't edit message")
                }
                _isSending.value = false
            }
            return
        }

        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()
        val otherParticipantIds = activeChat.value?.participantIds.orEmpty()

        // 0ms optimistic send: pre-generate exact Firestore message ID so there is zero flicker on commit
        val messageId = runCatching { repository.newMessageId(chatId) }
            .getOrElse { "pending_${UUID.randomUUID()}" }
        val optimisticMessage = ChatMessage(
            id = messageId,
            senderId = sender.uid,
            senderName = sender.displayName,
            type = MessageType.TEXT.wireValue,
            text = text,
            createdAt = Timestamp.now(),
            replyTo = reply,
            deleted = false,
            isPendingLocal = true,
            deliveryStatus = MessageDeliveryStatus.SENDING
        )

        _pendingMessages.update { it + optimisticMessage }
        _composerText.value = ""
        _replyTarget.value = null
        FeedbackManager.playMessageSent()

        commitOptimisticMessage(
            chatId = chatId,
            message = optimisticMessage,
            otherParticipantIds = otherParticipantIds
        )
    }

    private fun commitOptimisticMessage(
        chatId: String,
        message: ChatMessage,
        otherParticipantIds: List<String>
    ) {
        viewModelScope.launch {
            val result = repository.sendRichMessage(
                chatId = chatId,
                senderId = message.senderId,
                senderName = message.senderName,
                type = message.messageType,
                text = message.text,
                mediaUrl = message.mediaUrl,
                replyTo = message.replyTo,
                otherParticipantIds = otherParticipantIds,
                messageId = message.id
            )
            result.onSuccess { sentId ->
                _pendingMessages.update { list -> list.filterNot { it.id == message.id } }
                ActivityLogger.log(
                    eventType = ActivityLogEvent.MESSAGE_SENT,
                    screen = "Conversation",
                    payload = mapOf(
                        "chatId" to chatId,
                        "messageId" to sentId,
                        "type" to message.type,
                        "length" to message.text.length
                    ),
                    uidOverride = currentUserId
                )
                maybeTriggerAriaReply(chatId, message.messageType, message.text, sentId, null)
            }.onFailure { err ->
                // Keep bubble visible with red Retry tap target instead of losing user text
                _pendingMessages.update { list -> OptimisticMessageMerger.markFailed(list, message.id) }
                val msg = reportExactError("Send message failed", err)
                ActivityLogger.log(
                    eventType = ActivityLogEvent.DB_ERROR,
                    screen = "Conversation",
                    payload = mapOf("action" to "sendMessage", "chatId" to chatId, "error" to msg),
                    uidOverride = currentUserId
                )
            }
        }
    }

    fun retryFailedMessage(messageId: String) {
        val chatId = _selectedChatId.value ?: return
        val failed = _pendingMessages.value.firstOrNull { it.id == messageId && it.isFailedLocal } ?: return
        _pendingMessages.update { list -> OptimisticMessageMerger.markSending(list, messageId) }
        commitOptimisticMessage(
            chatId = chatId,
            message = failed.copy(
                isPendingLocal = true,
                deliveryStatus = MessageDeliveryStatus.SENDING
            ),
            otherParticipantIds = activeChat.value?.participantIds.orEmpty()
        )
    }

    fun sendLudoInviteToChat(chatId: String, roomCode: String) {
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val targetChat = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
        val inviteText = com.example.ludo.LudoInviteCodec.formatInviteMessage(roomCode)
        viewModelScope.launch {
            repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.TEXT,
                text = inviteText,
                replyTo = null,
                otherParticipantIds = targetChat?.participantIds.orEmpty()
            ).onSuccess {
                _snackbarEvents.tryEmit("Ludo invite sent to ${targetChat?.displayTitle(currentUserId) ?: "chat"}!")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't send Ludo invite")
            }
        }
    }

    fun sendPhotoUri(context: Context, uri: Uri) {
        sendPhotoUris(context, listOf(uri))
    }

    fun sendPhotoUris(context: Context, uris: List<Uri>) {
        val chatId = _selectedChatId.value ?: return
        val cappedUris = uris.take(4)
        if (cappedUris.isEmpty() || _uploadState.value.isUploading) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()
        val caption = _composerText.value.trim()

        activeUploadJob = viewModelScope.launch {
            val uploadedUrls = mutableListOf<String>()
            var totalBytes = 0L
            var firstFileName = "photo.jpg"

            cappedUris.forEachIndexed { index, uri ->
                val countLabel = if (cappedUris.size > 1) " (${index + 1}/${cappedUris.size})" else ""
                _uploadState.value = MediaUploadState(
                    isUploading = true,
                    progress = (index.toFloat() / cappedUris.size.toFloat()) + 0.05f / cappedUris.size,
                    statusLabel = "Compressing photo$countLabel…",
                    previewUri = uri
                )
                val binary = MediaProcessor.compressImageUri(context, uri).getOrElse { err ->
                    _uploadState.value = MediaUploadState()
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't read selected photo")
                    return@launch
                }
                if (index == 0) firstFileName = binary.fileName
                totalBytes += binary.bytes.size.toLong()

                val uploaded = storageService.uploadMedia(
                    chatId = chatId,
                    fileName = binary.fileName,
                    contentType = binary.contentType,
                    bytes = binary.bytes,
                    preferHeavyStorage = false,
                    onProgress = { p ->
                        val overall = (index + p) / cappedUris.size.toFloat()
                        _uploadState.value = MediaUploadState(
                            isUploading = true,
                            progress = overall.coerceIn(0.05f, 0.98f),
                            statusLabel = "Uploading photo$countLabel…",
                            previewUri = uri
                        )
                    }
                ).getOrElse { err ->
                    _uploadState.value = MediaUploadState()
                    val msg = reportExactError("Photo upload failed", err)
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.UPLOAD_ERROR,
                        screen = "Conversation",
                        payload = mapOf("kind" to "image", "chatId" to chatId, "error" to msg),
                        uidOverride = currentUserId
                    )
                    return@launch
                }
                uploadedUrls.add(uploaded.publicUrl)
            }

            _composerText.value = ""
            _replyTarget.value = null
            val sendRes = repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.IMAGE,
                text = caption,
                mediaUrl = uploadedUrls.firstOrNull(),
                mediaUrls = if (uploadedUrls.size > 1) uploadedUrls else null,
                fileName = firstFileName,
                fileSize = totalBytes,
                replyTo = reply
            )
            _uploadState.value = MediaUploadState()
            activeUploadJob = null
            sendRes.onSuccess { id ->
                ActivityLogger.log(
                    eventType = ActivityLogEvent.MEDIA_UPLOADED,
                    screen = "Conversation",
                    payload = mapOf(
                        "chatId" to chatId,
                        "messageId" to id,
                        "type" to "image",
                        "count" to uploadedUrls.size,
                        "bytes" to totalBytes
                    ),
                    uidOverride = currentUserId
                )
                maybeTriggerAriaReply(
                    chatId,
                    MessageType.IMAGE,
                    caption.ifBlank { if (uploadedUrls.size > 1) "${uploadedUrls.size} photos" else "Photo" },
                    id,
                    null
                )
            }.onFailure { err ->
                reportExactError("Save photo message failed", err)
            }
        }
    }

    fun sendVideoUri(context: Context, uri: Uri) {
        val chatId = _selectedChatId.value ?: return
        if (_uploadState.value.isUploading) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()
        val caption = _composerText.value.trim()

        activeUploadJob = viewModelScope.launch {
            _uploadState.value = MediaUploadState(true, 0.05f, "Preparing video & poster…", uri)
            val prepared = MediaProcessor.prepareVideoAndThumbnail(
                context = context,
                uri = uri,
                maxBytes = storageService.maxVideoBytes
            ).getOrElse { err ->
                _uploadState.value = MediaUploadState()
                reportExactError("Video preparation failed", err)
                return@launch
            }

            var thumbUrl: String? = null
            if (prepared.thumbnailBytes != null) {
                _uploadState.value = MediaUploadState(true, 0.12f, "Uploading video poster…")
                thumbUrl = storageService.uploadMedia(
                    chatId = chatId,
                    fileName = "thumb_${prepared.fileName.substringBeforeLast('.')}.jpg",
                    contentType = "image/jpeg",
                    bytes = prepared.thumbnailBytes,
                    preferHeavyStorage = false
                ).getOrNull()?.publicUrl
            }

            val destLabel = if (storageService.isBackblazeConfigured) "Backblaze B2" else "Supabase"
            _uploadState.value = MediaUploadState(true, 0.2f, "Uploading video to $destLabel…")
            val uploaded = storageService.uploadMedia(
                chatId = chatId,
                fileName = prepared.fileName,
                contentType = prepared.contentType,
                bytes = prepared.videoBytes,
                preferHeavyStorage = true,
                onProgress = { p ->
                    _uploadState.value = MediaUploadState(true, 0.2f + p * 0.78f, "Uploading video…", uri)
                }
            ).getOrElse { err ->
                _uploadState.value = MediaUploadState()
                reportExactError("Video upload failed", err)
                return@launch
            }

            _composerText.value = ""
            _replyTarget.value = null
            val sendRes = repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.VIDEO,
                text = caption,
                mediaUrl = uploaded.publicUrl,
                thumbnailUrl = thumbUrl,
                fileName = prepared.fileName,
                fileSize = prepared.videoBytes.size.toLong(),
                replyTo = reply
            )
            _uploadState.value = MediaUploadState()
            sendRes.onSuccess { id ->
                maybeTriggerAriaReply(chatId, MessageType.VIDEO, prepared.fileName, id, null)
            }.onFailure { err ->
                reportExactError("Save video message failed", err)
            }
        }
    }

    fun sendDocumentUri(context: Context, uri: Uri) {
        val chatId = _selectedChatId.value ?: return
        if (_uploadState.value.isUploading) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()

        viewModelScope.launch {
            _uploadState.value = MediaUploadState(true, 0.05f, "Reading file…")
            val prepared = MediaProcessor.prepareDocumentFile(
                context = context,
                uri = uri,
                maxBytes = storageService.maxFileBytes
            ).getOrElse { err ->
                _uploadState.value = MediaUploadState()
                reportExactError("Read file failed", err)
                return@launch
            }

            _uploadState.value = MediaUploadState(true, 0.15f, "Uploading ${prepared.fileName}…")
            val uploaded = storageService.uploadMedia(
                chatId = chatId,
                fileName = prepared.fileName,
                contentType = prepared.contentType,
                bytes = prepared.bytes,
                preferHeavyStorage = prepared.bytes.size > MediaStorageService.HEAVY_FILE_THRESHOLD_BYTES,
                onProgress = { p ->
                    _uploadState.value = MediaUploadState(true, 0.15f + p * 0.82f, "Uploading file…")
                }
            ).getOrElse { err ->
                _uploadState.value = MediaUploadState()
                reportExactError("File upload failed", err)
                return@launch
            }

            _replyTarget.value = null
            val sendRes = repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.FILE,
                text = prepared.fileName,
                mediaUrl = uploaded.publicUrl,
                fileName = prepared.fileName,
                fileSize = prepared.bytes.size.toLong(),
                replyTo = reply
            )
            _uploadState.value = MediaUploadState()
            sendRes.onSuccess { id ->
                maybeTriggerAriaReply(chatId, MessageType.FILE, prepared.fileName, id, null)
            }.onFailure { err ->
                reportExactError("Save file message failed", err)
            }
        }
    }

    fun sendDoodleBitmap(bitmap: Bitmap) {
        val chatId = _selectedChatId.value ?: return
        if (_uploadState.value.isUploading) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()
        closeDoodleModal()

        viewModelScope.launch {
            _uploadState.value = MediaUploadState(true, 0.1f, "Exporting doodle…")
            val prepared = MediaProcessor.compressDoodleBitmap(bitmap).getOrElse { err ->
                _uploadState.value = MediaUploadState()
                reportExactError("Doodle export failed", err)
                return@launch
            }

            _uploadState.value = MediaUploadState(true, 0.2f, "Uploading doodle…")
            val uploaded = storageService.uploadMedia(
                chatId = chatId,
                fileName = prepared.fileName,
                contentType = prepared.contentType,
                bytes = prepared.bytes,
                preferHeavyStorage = false,
                onProgress = { p ->
                    _uploadState.value = MediaUploadState(true, 0.2f + p * 0.78f, "Uploading doodle…")
                }
            ).getOrElse { err ->
                _uploadState.value = MediaUploadState()
                reportExactError("Doodle upload failed", err)
                return@launch
            }

            _replyTarget.value = null
            val sendRes = repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.IMAGE,
                text = "Doodle",
                mediaUrl = uploaded.publicUrl,
                fileName = prepared.fileName,
                fileSize = prepared.bytes.size.toLong(),
                replyTo = reply
            )
            _uploadState.value = MediaUploadState()
            sendRes.onSuccess { id ->
                maybeTriggerAriaReply(chatId, MessageType.IMAGE, "Doodle", id, null)
            }.onFailure { err ->
                reportExactError("Save doodle message failed", err)
            }
        }
    }

    fun sendVoiceNoteFile(audioFile: File, durationSec: Int) {
        val chatId = _selectedChatId.value ?: return
        if (_uploadState.value.isUploading) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()

        viewModelScope.launch {
            try {
                _uploadState.value = MediaUploadState(true, 0.1f, "Uploading voice note…")
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    if (!audioFile.exists() || audioFile.length() <= 0L) {
                        throw IllegalStateException("Recorded voice note file is missing or empty (${audioFile.name}).")
                    }
                    audioFile.readBytes()
                }
                if (bytes.isEmpty()) {
                    _uploadState.value = MediaUploadState()
                    reportExactError("Read voice note failed", IllegalStateException("Voice note file had 0 bytes."))
                    return@launch
                }
                val uploaded = storageService.uploadMedia(
                    chatId = chatId,
                    fileName = audioFile.name,
                    contentType = "audio/mp4",
                    bytes = bytes,
                    preferHeavyStorage = false,
                    onProgress = { p ->
                        _uploadState.value = MediaUploadState(true, 0.1f + p * 0.85f, "Uploading voice note…")
                    }
                ).getOrElse { err ->
                    _uploadState.value = MediaUploadState()
                    reportExactError("Voice note upload failed", err)
                    return@launch
                }

                _replyTarget.value = null
                val sendRes = repository.sendRichMessage(
                    chatId = chatId,
                    senderId = sender.uid,
                    senderName = sender.displayName,
                    type = MessageType.AUDIO,
                    text = "",
                    mediaUrl = uploaded.publicUrl,
                    fileName = audioFile.name,
                    fileSize = bytes.size.toLong(),
                    durationSec = durationSec.toLong(),
                    replyTo = reply
                )
                _uploadState.value = MediaUploadState()
                sendRes.onSuccess { id ->
                    maybeTriggerAriaReply(chatId, MessageType.AUDIO, "Voice note", id, null)
                }.onFailure { err ->
                    reportExactError("Save voice note failed", err)
                }
            } catch (err: Exception) {
                _uploadState.value = MediaUploadState()
                reportExactError("Voice note failed", err)
            } finally {
                runCatching { audioFile.delete() }
            }
        }
    }

    fun sendPoll(question: String, optionTexts: List<String>, allowMultiple: Boolean) {
        val chatId = _selectedChatId.value ?: return
        val trimmedQuestion = question.trim()
        val cleanOptions = optionTexts.map { it.trim() }.filter { it.isNotEmpty() }.take(6)
        if (trimmedQuestion.isEmpty() || cleanOptions.size < 2) {
            _snackbarEvents.tryEmit("Enter a question and at least 2 options.")
            return
        }

        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()
        val poll = PollData(
            question = trimmedQuestion,
            allowMultiple = allowMultiple,
            options = cleanOptions.mapIndexed { idx, text ->
                PollOption(id = "opt_${idx + 1}", text = text, votes = emptyList())
            }
        )
        closePollModal()
        _replyTarget.value = null
        FeedbackManager.playMessageSent()

        viewModelScope.launch {
            val sendRes = repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.POLL,
                text = trimmedQuestion,
                poll = poll,
                replyTo = reply
            )
            sendRes.onSuccess { id ->
                ActivityLogger.log(
                    eventType = ActivityLogEvent.POLL_CREATED,
                    screen = "Conversation",
                    payload = mapOf("chatId" to chatId, "messageId" to id, "options" to cleanOptions.size),
                    uidOverride = currentUserId
                )
                maybeTriggerAriaReply(chatId, MessageType.POLL, trimmedQuestion, id, poll)
            }.onFailure { err ->
                reportExactError("Create poll failed", err)
            }
        }
    }

    fun togglePollVote(messageId: String, optionId: String) {
        val chatId = _selectedChatId.value ?: return
        viewModelScope.launch {
            repository.togglePollVote(
                chatId = chatId,
                messageId = messageId,
                optionId = optionId,
                voterUid = currentUserId
            ).onSuccess {
                ActivityLogger.log(
                    eventType = ActivityLogEvent.POLL_VOTED,
                    screen = "Conversation",
                    payload = mapOf("chatId" to chatId, "messageId" to messageId, "optionId" to optionId),
                    uidOverride = currentUserId
                )
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't record vote")
            }
        }
    }

    fun sendGif(gif: GifItem) {
        val chatId = _selectedChatId.value ?: return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()
        val otherParticipantIds = activeChat.value?.participantIds.orEmpty()
        closeGifPicker()
        _replyTarget.value = null

        val label = if (gif.emojiBadge.isNotBlank()) "${gif.emojiBadge} ${gif.title}" else gif.title
        val messageId = runCatching { repository.newMessageId(chatId) }
            .getOrElse { "pending_gif_${UUID.randomUUID()}" }
        val optimisticGif = ChatMessage(
            id = messageId,
            senderId = sender.uid,
            senderName = sender.displayName,
            type = MessageType.GIF.wireValue,
            text = label,
            mediaUrl = gif.url,
            createdAt = Timestamp.now(),
            replyTo = reply,
            deleted = false,
            isPendingLocal = true,
            deliveryStatus = MessageDeliveryStatus.SENDING
        )
        _pendingMessages.update { it + optimisticGif }
        FeedbackManager.playMessageSent()

        commitOptimisticMessage(
            chatId = chatId,
            message = optimisticGif,
            otherParticipantIds = otherParticipantIds
        )
    }

    /**
     * Zero-permission custom `.gif` upload directly to Supabase Storage bucket `chat` (`image/gif`).
     */
    fun sendCustomGifUri(context: Context, uri: Uri) {
        val chatId = _selectedChatId.value ?: return
        if (_uploadState.value.isUploading) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()
        val otherParticipantIds = activeChat.value?.participantIds.orEmpty()
        closeGifPicker()

        activeUploadJob = viewModelScope.launch {
            _uploadState.value = MediaUploadState(true, 0.1f, "Reading GIF…", uri)
            val bytes = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val raw = stream.readBytes()
                        if (raw.isEmpty()) throw IllegalStateException("Selected GIF file is empty.")
                        if (raw.size > 8 * 1024 * 1024) {
                            throw IllegalArgumentException("GIF is larger than 8 MB. Pick a smaller GIF.")
                        }
                        raw
                    } ?: throw IllegalStateException("Unable to open selected GIF.")
                }
            }.getOrElse { err ->
                _uploadState.value = MediaUploadState()
                reportExactError("Read GIF failed", err)
                return@launch
            }

            val uploaded = storageService.uploadMedia(
                chatId = chatId,
                fileName = "custom_${System.currentTimeMillis()}.gif",
                contentType = "image/gif",
                bytes = bytes,
                preferHeavyStorage = false,
                onProgress = { p ->
                    _uploadState.value = MediaUploadState(
                        isUploading = true,
                        progress = (0.15f + p * 0.8f).coerceIn(0.15f, 0.98f),
                        statusLabel = "Uploading GIF…",
                        previewUri = uri
                    )
                }
            ).getOrElse { err ->
                _uploadState.value = MediaUploadState()
                reportExactError("GIF upload failed", err)
                return@launch
            }

            _uploadState.value = MediaUploadState()
            activeUploadJob = null
            _replyTarget.value = null

            val messageId = runCatching { repository.newMessageId(chatId) }
                .getOrElse { "pending_gif_${UUID.randomUUID()}" }
            val optimisticGif = ChatMessage(
                id = messageId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.GIF.wireValue,
                text = "Custom GIF",
                mediaUrl = uploaded.publicUrl,
                createdAt = Timestamp.now(),
                replyTo = reply,
                deleted = false,
                isPendingLocal = true,
                deliveryStatus = MessageDeliveryStatus.SENDING
            )
            _pendingMessages.update { it + optimisticGif }
            commitOptimisticMessage(
                chatId = chatId,
                message = optimisticGif,
                otherParticipantIds = otherParticipantIds
            )
        }
    }

    fun deleteMessage(message: ChatMessage) {
        val chatId = _selectedChatId.value ?: return
        if (message.senderId != currentUserId || message.deleted || message.isPendingLocal) return

        val messages = activeMessagesState.value.messages
        val isLatest = messages.lastOrNull { !it.isPendingLocal }?.id == message.id

        viewModelScope.launch {
            val result = repository.softDeleteMessage(
                chatId = chatId,
                messageId = message.id,
                isLatestMessage = isLatest
            )
            result.onSuccess {
                ActivityLogger.log(
                    eventType = ActivityLogEvent.MESSAGE_DELETED,
                    screen = "Conversation",
                    payload = mapOf("chatId" to chatId, "messageId" to message.id),
                    uidOverride = currentUserId
                )
                _olderMessages.update { list ->
                    list.map { item ->
                        if (item.id == message.id) {
                            item.copy(text = ChatSchemaConstants.DELETED_MESSAGE_TEXT, deleted = true)
                        } else {
                            item
                        }
                    }
                }
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't delete message")
            }
        }
    }

    // --- Interactive Demo Contact (Aria Chen) ---

    fun openDemoAriaChat() {
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        viewModelScope.launch {
            val result = repository.getOrCreateDemoAriaChat(me)
            result.onSuccess { chatId ->
                closeNewChatModal()
                selectChat(chatId)
            }.onFailure { err ->
                reportExactError("Open demo chat failed", err)
            }
        }
    }

    private fun maybeTriggerAriaReply(
        chatId: String,
        sentType: MessageType,
        sentText: String,
        sentMessageId: String,
        pollData: PollData?
    ) {
        if (chatId != ChatSchemaConstants.buildDemoChatId(currentUserId)) return
        viewModelScope.launch {
            delay(850L)
            if (sentType == MessageType.POLL && pollData != null && pollData.options.isNotEmpty()) {
                val chosenOption = pollData.options.first()
                repository.togglePollVote(
                    chatId = chatId,
                    messageId = sentMessageId,
                    optionId = chosenOption.id,
                    voterUid = ChatSchemaConstants.DEMO_ARIA_UID
                )
            }

            val lower = sentText.lowercase()
            val replyText = when (sentType) {
                MessageType.IMAGE ->
                    if (sentText == "Doodle") "Love that doodle! 🎨 Uploaded cleanly to storage — tap the image to zoom in the lightbox."
                    else "Crisp photo! 📸 Tap it anytime to open the full-screen zoomable lightbox."
                MessageType.VIDEO ->
                    "Got your video clip! 🎬 Only the lightweight poster thumbnail loads until you tap Play to save bandwidth."
                MessageType.AUDIO ->
                    "Heard your voice note loud and clear! 🎙️ Try tapping the `1x` speed pill to test `1.5x` and `2x` playback."
                MessageType.FILE ->
                    "Received `$sentText`! 📎 Clean file card with size metadata and zero raw blobs stored in Firestore."
                MessageType.POLL -> {
                    val pick = pollData?.options?.firstOrNull()?.text ?: "the first option"
                    "Just voted for **$pick**! 🗳️ Tap any option to toggle your own vote in real time."
                }
                MessageType.GIF ->
                    "Haha, great reaction! $sentText ✨"
                MessageType.TEXT -> when {
                    lower.contains("http://") || lower.contains("https://") ->
                        "Nice link! Notice the domain preview card rendered right below your bubble."
                    lower.contains("code") || lower.contains("```") ->
                        "Clean formatting! Here's a quick snippet back:\n```kotlin\nprintln(\"Hello from Morgan!\")\n```\nTap **Copy** on the code block to try it."
                    lower.contains("hi") || lower.contains("hello") || lower.contains("hey") ->
                        "Hey there! 👋 Everything is synced in real time via Cloud Firestore. Want to test a **poll**, a *voice note*, or a ~~quick~~ doodle?"
                    else ->
                        "Got your message: *\"${sentText.take(80)}\"* ✅ You can long-press any bubble to **Reply**, **Copy**, or **Delete** your own messages."
                }
            }

            repository.sendRichMessage(
                chatId = chatId,
                senderId = ChatSchemaConstants.DEMO_ARIA_UID,
                senderName = ChatSchemaConstants.DEMO_ARIA_NAME,
                type = MessageType.TEXT,
                text = replyText
            )
        }
    }

    // --- New Chat / Group Modal Controls ---

    fun openNewChatModal() {
        _newChatModalState.value = NewChatModalState(isOpen = true)
    }

    fun closeNewChatModal() {
        _newChatModalState.value = NewChatModalState(isOpen = false)
    }

    fun selectNewChatTab(tab: Int) {
        _newChatModalState.update {
            it.copy(selectedTab = tab, searchError = null, foundUser = null)
        }
    }

    fun updateSearchUserIdInput(value: String) {
        _newChatModalState.update {
            it.copy(userIdInput = value.replace(" ", "").take(21), searchError = null, foundUser = null)
        }
    }

    fun updateGroupNameInput(value: String) {
        if (value.length <= ChatSchemaConstants.MAX_GROUP_NAME_LENGTH) {
            _newChatModalState.update { it.copy(groupName = value, searchError = null) }
        }
    }

    fun searchUserByUserId(addDirectlyToGroup: Boolean) {
        val normalizedId = ChatSchemaConstants.normalizeUsername(_newChatModalState.value.userIdInput)
        if (!ChatSchemaConstants.USERNAME_REGEX.matches(normalizedId)) {
            _newChatModalState.update {
                it.copy(searchError = "Enter a valid exact User ID (3–20 lowercase letters, numbers, or _).")
            }
            return
        }
        val myUsername = currentUserProfile.value?.username?.lowercase()
        if (normalizedId == myUsername) {
            _newChatModalState.update { it.copy(searchError = "That's your own User ID.") }
            return
        }

        viewModelScope.launch {
            _newChatModalState.update { it.copy(isSearching = true, searchError = null, foundUser = null) }
            val result = repository.findUserByExactUsername(normalizedId)
            result.onSuccess { user ->
                when {
                    user == null -> {
                        _newChatModalState.update {
                            it.copy(
                                isSearching = false,
                                searchError = "No Morgan account found with User ID @$normalizedId."
                            )
                        }
                    }
                    user.uid == currentUserId -> {
                        _newChatModalState.update {
                            it.copy(isSearching = false, searchError = "You can't start a chat with yourself.")
                        }
                    }
                    addDirectlyToGroup -> {
                        _newChatModalState.update { state ->
                            val alreadyAdded = state.selectedGroupMembers.any { it.uid == user.uid }
                            if (alreadyAdded) {
                                state.copy(isSearching = false, searchError = "${user.displayName} is already added.")
                            } else if (state.selectedGroupMembers.size >= 24) {
                                state.copy(isSearching = false, searchError = "Groups support up to 25 members total.")
                            } else {
                                state.copy(
                                    isSearching = false,
                                    userIdInput = "",
                                    searchError = null,
                                    selectedGroupMembers = state.selectedGroupMembers + user
                                )
                            }
                        }
                    }
                    else -> {
                        _newChatModalState.update {
                            it.copy(isSearching = false, foundUser = user, searchError = null)
                        }
                    }
                }
            }.onFailure { err ->
                val exact = DiagnosticErrorFormatter.format(err, "Search user failed")
                _newChatModalState.update {
                    it.copy(isSearching = false, searchError = exact)
                }
                reportExactError("Search user failed", err)
            }
        }
    }

    fun removeGroupMember(uid: String) {
        _newChatModalState.update { state ->
            state.copy(selectedGroupMembers = state.selectedGroupMembers.filterNot { it.uid == uid })
        }
    }

    fun startDirectMessageWithFoundUser() {
        val target = _newChatModalState.value.foundUser ?: return
        if (_newChatModalState.value.isSubmitting) return

        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        viewModelScope.launch {
            _newChatModalState.update { it.copy(isSubmitting = true, searchError = null) }
            val result = repository.getOrCreateDirectChat(me, target)
            result.onSuccess { chatId ->
                ActivityLogger.log(
                    eventType = ActivityLogEvent.DM_CREATED,
                    screen = "NewChat",
                    payload = mapOf("chatId" to chatId, "targetUid" to target.uid, "targetUsername" to target.username),
                    uidOverride = currentUserId
                )
                closeNewChatModal()
                selectChat(chatId)
            }.onFailure { err ->
                val exact = DiagnosticErrorFormatter.format(err, "Start DM failed")
                _newChatModalState.update {
                    it.copy(isSubmitting = false, searchError = exact)
                }
                reportExactError("Start DM failed", err)
            }
        }
    }

    fun createGroupConversation() {
        val state = _newChatModalState.value
        if (state.isSubmitting) return
        val name = state.groupName.trim()
        if (name.isEmpty()) {
            _newChatModalState.update { it.copy(searchError = "Please enter a group name.") }
            return
        }
        if (state.selectedGroupMembers.isEmpty()) {
            _newChatModalState.update { it.copy(searchError = "Add at least one person by User ID.") }
            return
        }

        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        viewModelScope.launch {
            _newChatModalState.update { it.copy(isSubmitting = true, searchError = null) }
            val result = repository.createGroupChat(me, name, state.selectedGroupMembers)
            result.onSuccess { chatId ->
                ActivityLogger.log(
                    eventType = ActivityLogEvent.GROUP_CREATED,
                    screen = "NewChat",
                    payload = mapOf(
                        "chatId" to chatId,
                        "groupName" to name,
                        "memberCount" to (state.selectedGroupMembers.size + 1)
                    ),
                    uidOverride = currentUserId
                )
                closeNewChatModal()
                selectChat(chatId)
            }.onFailure { err ->
                val exact = DiagnosticErrorFormatter.format(err, "Create group failed")
                _newChatModalState.update {
                    it.copy(isSubmitting = false, searchError = exact)
                }
                reportExactError("Create group failed", err)
            }
        }
    }

    // --- Profile, Private Details, Avatar Upload & Optional Gmail Verification ---

    fun openProfileModal() {
        val profile = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val priv = privateDetails.value
        _profileModalState.value = ProfileModalState(
            isOpen = true,
            displayNameInput = profile.displayName,
            bioInput = profile.bio,
            statusMessageInput = profile.statusMessage,
            phoneNumberInput = priv?.phoneNumber.orEmpty(),
            gmailInput = priv?.gmail.orEmpty(),
            dateOfBirthInput = priv?.dateOfBirth.orEmpty(),
            genderInput = priv?.gender.orEmpty(),
            cityInput = priv?.city.orEmpty(),
            interestsInput = profile.interests.ifEmpty { DEFAULT_PROFILE_INTERESTS }
        )
    }

    fun closeProfileModal() {
        _profileModalState.update { it.copy(isOpen = false, errorMessage = null) }
    }

    fun updateProfileDisplayName(value: String) {
        if (value.length <= ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH) {
            _profileModalState.update { it.copy(displayNameInput = value, errorMessage = null) }
        }
    }

    fun updateProfileBio(value: String) {
        if (value.length <= ChatSchemaConstants.MAX_BIO_LENGTH) {
            _profileModalState.update { it.copy(bioInput = value, errorMessage = null) }
        }
    }

    fun updateProfileStatusMessage(value: String) {
        if (value.length <= ChatSchemaConstants.MAX_STATUS_MESSAGE_LENGTH) {
            _profileModalState.update { it.copy(statusMessageInput = value, errorMessage = null) }
        }
    }

    fun updateProfilePhoneNumber(value: String) {
        _profileModalState.update { it.copy(phoneNumberInput = value.take(30), errorMessage = null) }
    }

    fun updateProfileGmail(value: String) {
        _profileModalState.update { it.copy(gmailInput = value.take(254), errorMessage = null) }
    }

    fun updateProfileDateOfBirth(value: String) {
        _profileModalState.update { it.copy(dateOfBirthInput = value.take(20), errorMessage = null) }
    }

    fun updateProfileGender(value: String) {
        _profileModalState.update { it.copy(genderInput = value.take(40), errorMessage = null) }
    }

    fun updateProfileCity(value: String) {
        _profileModalState.update { it.copy(cityInput = value.take(80), errorMessage = null) }
    }

    fun toggleProfileInterest(tag: String) {
        val normalized = if (tag.startsWith("#")) tag else "#$tag"
        _profileModalState.update { state ->
            val current = state.interestsInput
            val next = if (normalized in current) {
                current.filterNot { it == normalized }
            } else if (current.size < 10) {
                current + normalized
            } else {
                current
            }
            state.copy(interestsInput = next, errorMessage = null)
        }
    }

    suspend fun saveOnboardingProfile(
        displayName: String,
        bio: String,
        statusMessage: String,
        interests: List<String>,
        phoneNumber: String,
        gmail: String,
        dateOfBirth: String,
        gender: String,
        city: String,
        previousGmail: String
    ): Result<Unit> {
        val profile = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val priv = privateDetails.value
        val chatIds = (chatsState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()
        return repository.saveFullProfileAndDetails(
            uid = currentUserId,
            username = profile.username.ifBlank { priv?.username.orEmpty() },
            displayName = displayName.trim().ifBlank { profile.displayName.ifBlank { "Morgan User" } },
            bio = bio,
            statusMessage = statusMessage,
            photoUrl = profile.photoURL,
            interests = interests,
            phoneNumber = phoneNumber,
            gmail = gmail,
            dateOfBirth = dateOfBirth,
            gender = gender,
            city = city,
            currentEmailVerified = priv?.emailVerified ?: false,
            previousGmail = previousGmail,
            activeChatIds = chatIds
        )
    }

    fun saveProfileChanges() {
        val state = _profileModalState.value
        if (state.isSaving) return
        val name = state.displayNameInput.trim()
        if (name.isEmpty()) {
            _profileModalState.update { it.copy(errorMessage = "Display name cannot be empty.") }
            return
        }

        val profile = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val priv = privateDetails.value
        val currentPhoto = profile.photoURL
        val chatIds = (chatsState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()

        viewModelScope.launch {
            _profileModalState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.saveFullProfileAndDetails(
                uid = currentUserId,
                username = profile.username.ifBlank { priv?.username.orEmpty() },
                displayName = name,
                bio = state.bioInput.trim(),
                statusMessage = state.statusMessageInput.trim(),
                photoUrl = currentPhoto,
                interests = state.interestsInput,
                phoneNumber = state.phoneNumberInput.trim(),
                gmail = state.gmailInput.trim(),
                dateOfBirth = state.dateOfBirthInput.trim(),
                gender = state.genderInput.trim(),
                city = state.cityInput.trim(),
                currentEmailVerified = priv?.emailVerified ?: false,
                previousGmail = priv?.gmail.orEmpty(),
                activeChatIds = chatIds
            )
            result.onSuccess {
                ActivityLogger.log(
                    eventType = ActivityLogEvent.PROFILE_UPDATED,
                    screen = "Profile",
                    payload = mapOf(
                        "displayName" to name,
                        "hasBio" to state.bioInput.isNotBlank(),
                        "city" to state.cityInput.trim(),
                        "interestsCount" to state.interestsInput.size
                    ),
                    uidOverride = currentUserId
                )
                val contactChanged = state.phoneNumberInput.trim() != priv?.phoneNumber.orEmpty() ||
                    state.gmailInput.trim().lowercase() != priv?.gmail.orEmpty().lowercase()
                if (contactChanged) {
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.CONTACT_SAVED,
                        screen = "Profile",
                        payload = mapOf(
                            "hasPhone" to state.phoneNumberInput.isNotBlank(),
                            "hasGmail" to state.gmailInput.isNotBlank()
                        ),
                        uidOverride = currentUserId
                    )
                }
                _profileModalState.update { it.copy(isOpen = false, isSaving = false) }
                _snackbarEvents.tryEmit("Profile updated")
            }.onFailure { err ->
                _profileModalState.update {
                    it.copy(isSaving = false, errorMessage = err.localizedMessage ?: "Couldn't update profile.")
                }
            }
        }
    }

    fun uploadAvatarUri(context: Context, uri: Uri) {
        if (_isUploadingAvatar.value) return
        val profile = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val chatIds = (chatsState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()

        viewModelScope.launch {
            _isUploadingAvatar.value = true
            val compressed = MediaProcessor.compressImageUri(context, uri).getOrElse { err ->
                _isUploadingAvatar.value = false
                reportExactError("Read avatar image failed", err)
                return@launch
            }
            val uploaded = storageService.uploadMedia(
                chatId = "avatars_$currentUserId",
                fileName = "avatar_${System.currentTimeMillis()}.jpg",
                contentType = compressed.contentType,
                bytes = compressed.bytes,
                preferHeavyStorage = false
            ).getOrElse { err ->
                _isUploadingAvatar.value = false
                val msg = DiagnosticErrorFormatter.format(err, "Avatar upload failed")
                ActivityLogger.log(
                    eventType = ActivityLogEvent.UPLOAD_ERROR,
                    screen = "Profile",
                    payload = mapOf("kind" to "avatar", "error" to msg),
                    uidOverride = currentUserId
                )
                reportExactError("Avatar upload failed", err)
                return@launch
            }
            repository.updateUserAvatar(
                uid = currentUserId,
                displayName = profile.displayName.ifBlank { "Morgan User" },
                username = profile.username,
                photoUrl = uploaded.publicUrl,
                activeChatIds = chatIds
            ).onSuccess {
                ActivityLogger.log(
                    eventType = ActivityLogEvent.AVATAR_UPDATED,
                    screen = "Profile",
                    payload = mapOf("bytes" to compressed.bytes.size),
                    uidOverride = currentUserId
                )
                _snackbarEvents.tryEmit("Profile photo updated")
            }.onFailure { err ->
                reportExactError("Save avatar URL failed", err)
            }
            _isUploadingAvatar.value = false
        }
    }

    fun requestGmailVerification(reauthPassword: String? = null) {
        val gmail = privateDetails.value?.gmail?.trim().orEmpty()
        if (gmail.isBlank()) {
            _snackbarEvents.tryEmit("Add a Gmail address in Edit Profile first.")
            return
        }
        val username = currentUserProfile.value?.username
            ?.ifBlank { privateDetails.value?.username.orEmpty() }
            .orEmpty()

        viewModelScope.launch {
            _isVerifyingGmail.value = true
            _gmailReauthError.value = null
            when (val outcome = repository.requestGmailVerification(username, gmail, reauthPassword)) {
                is GmailVerifyOutcome.VerificationSent -> {
                    _showGmailReauthDialog.value = false
                    _snackbarEvents.tryEmit("Verification link sent to ${outcome.gmail}. Tap Check Status after clicking it.")
                }
                GmailVerifyOutcome.RequiresReauth -> {
                    _showGmailReauthDialog.value = true
                }
                is GmailVerifyOutcome.StatusUpdated -> {
                    _showGmailReauthDialog.value = false
                    _snackbarEvents.tryEmit("Gmail verified!")
                }
                is GmailVerifyOutcome.Failure -> {
                    if (_showGmailReauthDialog.value) {
                        _gmailReauthError.value = outcome.message
                    } else {
                        _snackbarEvents.tryEmit(outcome.message)
                    }
                }
            }
            _isVerifyingGmail.value = false
        }
    }

    fun dismissGmailReauthDialog() {
        _showGmailReauthDialog.value = false
        _gmailReauthError.value = null
    }

    fun checkGmailVerificationStatus() {
        val gmail = privateDetails.value?.gmail?.trim().orEmpty()
        val username = currentUserProfile.value?.username
            ?.ifBlank { privateDetails.value?.username.orEmpty() }
            .orEmpty()

        viewModelScope.launch {
            _isVerifyingGmail.value = true
            when (val outcome = repository.checkGmailVerificationStatus(username, gmail)) {
                is GmailVerifyOutcome.StatusUpdated -> {
                    if (outcome.isVerified) {
                        _snackbarEvents.tryEmit("Gmail verified! You can now log in with your User ID or Gmail.")
                    } else {
                        _snackbarEvents.tryEmit("Not verified yet. Open the link sent to your inbox, then tap Check Status.")
                    }
                }
                is GmailVerifyOutcome.Failure -> {
                    _snackbarEvents.tryEmit(outcome.message)
                }
                else -> Unit
            }
            _isVerifyingGmail.value = false
        }
    }

    fun clearAccountSetupError() {
        _accountSetupError.value = null
    }

    fun clearPasswordUpdateError() {
        _passwordUpdateError.value = null
    }

    fun updateAccountPassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String,
        onSuccess: () -> Unit
    ) {
        if (_isUpdatingPassword.value) return
        when {
            currentPassword.isEmpty() -> {
                _passwordUpdateError.value = "Enter your current password."
                return
            }
            newPassword.length < ChatSchemaConstants.MIN_PASSWORD_LENGTH -> {
                _passwordUpdateError.value =
                    "New password must be at least ${ChatSchemaConstants.MIN_PASSWORD_LENGTH} characters."
                return
            }
            newPassword != confirmNewPassword -> {
                _passwordUpdateError.value = "New password and confirmation do not match."
                return
            }
            newPassword == currentPassword -> {
                _passwordUpdateError.value = "Choose a new password different from your current password."
                return
            }
        }

        val profile = currentUserProfile.value ?: fallbackCurrentUserProfile()
        viewModelScope.launch {
            _isUpdatingPassword.value = true
            _passwordUpdateError.value = null
            val db = FirebaseProvider.getFirestore().getOrNull()
            val result = UserIdAuthService.changeCurrentUserPassword(
                db = db,
                currentPassword = currentPassword,
                newPassword = newPassword,
                username = profile.username.ifBlank { privateDetails.value?.username.orEmpty() }
            )
            _isUpdatingPassword.value = false
            result.onSuccess {
                _passwordUpdateError.value = null
                _snackbarEvents.tryEmit("Password updated and synced.")
                onSuccess()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Couldn't update password. Please try again."
                _passwordUpdateError.value = msg
            }
        }
    }

    fun saveAccountSetupDetails(
        displayName: String,
        contactEmail: String,
        phoneNumber: String,
        dateOfBirth: String,
        gender: String,
        city: String,
        bio: String,
        onSuccess: () -> Unit
    ) {
        if (_isSavingAccountSetup.value) return
        val profile = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val resolvedUsername = profile.username.ifBlank { privateDetails.value?.username.orEmpty() }

        viewModelScope.launch {
            _isSavingAccountSetup.value = true
            _accountSetupError.value = null
            val result = repository.saveAccountSetupDetails(
                uid = currentUserId,
                username = resolvedUsername,
                displayName = displayName,
                contactEmail = contactEmail,
                phoneNumber = phoneNumber,
                dateOfBirth = dateOfBirth,
                gender = gender,
                city = city,
                bio = bio,
                photoURL = profile.photoURL,
                interests = profile.interests
            )
            result.onSuccess {
                val cleanDisplayName = displayName.trim().ifBlank {
                    resolvedUsername.ifBlank { profile.displayName.ifBlank { "Morgan User" } }
                }.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
                val cleanEmail = contactEmail.trim().lowercase(Locale.US).take(120)
                val cleanPhone = phoneNumber.trim().take(30)
                val cleanDob = dateOfBirth.trim().take(24)
                val cleanGender = gender.trim().take(32)
                val cleanCity = city.trim().take(80)
                val cleanBio = bio.trim().take(ChatSchemaConstants.MAX_BIO_LENGTH)
                val completed = cleanEmail.isNotBlank() && cleanPhone.isNotBlank() && cleanDob.isNotBlank()

                _localProfilePatch.value = profile.copy(
                    username = resolvedUsername.ifBlank { profile.username },
                    displayName = cleanDisplayName,
                    contactEmail = cleanEmail,
                    phoneNumber = cleanPhone,
                    dateOfBirth = cleanDob,
                    gender = cleanGender,
                    city = cleanCity,
                    bio = cleanBio,
                    accountSetupCompleted = completed
                )
                _profileRefreshTrigger.value += 1
                _isSavingAccountSetup.value = false
                _accountSetupError.value = null
                com.example.data.AppAuditLogger.log(
                    category = com.example.data.AppAuditLogger.CAT_AUTH,
                    action = ActivityLogEvent.ACCOUNT_DETAILS_UPDATED,
                    actorUid = currentUserId,
                    actorUsername = resolvedUsername.ifBlank { profile.username },
                    summary = "@${resolvedUsername.ifBlank { profile.username }.ifBlank { currentUserId.take(8) }} updated account setup details",
                    details = mapOf(
                        "displayName" to cleanDisplayName,
                        "contactEmail" to cleanEmail,
                        "phoneNumber" to cleanPhone,
                        "dateOfBirth" to cleanDob,
                        "gender" to cleanGender,
                        "city" to cleanCity,
                        "bio" to cleanBio,
                        "accountSetupCompleted" to completed
                    )
                )
                _snackbarEvents.tryEmit("Account details saved.")
                onSuccess()
            }.onFailure { err ->
                _isSavingAccountSetup.value = false
                _accountSetupError.value = DiagnosticErrorFormatter.format(
                    err,
                    "Couldn't save account details"
                )
            }
        }
    }

    fun syncThemePreference(themeName: String) {
        ActivityLogger.log(
            eventType = ActivityLogEvent.THEME_CHANGED,
            screen = "Workspace",
            payload = mapOf("theme" to themeName),
            uidOverride = currentUserId
        )
        viewModelScope.launch {
            repository.updateUserTheme(currentUserId, themeName)
        }
    }

    fun emitSnackbar(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    private fun buildCurrentReplyPreview(): ReplyPreview? = _replyTarget.value?.let { target ->
        ReplyPreview(
            messageId = target.id,
            senderName = target.senderName.ifBlank { "Member" },
            textSnippet = target.previewSnippet().take(ChatSchemaConstants.MAX_REPLY_SNIPPET_LENGTH)
        )
    }

    private fun fallbackCurrentUserProfile(): UserProfile {
        val fb = Firebase.auth.currentUser
        val email = fb?.email?.trim()?.lowercase().orEmpty()
        val derivedUsername = email.substringBefore("@")
            .let { AuthIdentityHelper.normalizeUserId(it) }
            .takeIf { ChatSchemaConstants.USERNAME_REGEX.matches(it) }
            .orEmpty()
        val name = fb?.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: derivedUsername.ifBlank { "Morgan User" }
        return UserProfile(
            id = currentUserId,
            uid = currentUserId,
            username = derivedUsername,
            displayName = name,
            email = email,
            photoURL = fb?.photoUrl?.toString().orEmpty(),
            bio = ""
        )
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    override fun onCleared() {
        clearTypingStatus()
        super.onCleared()
    }

    companion object {
        private const val TAG = "ChatWorkspaceVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
        val DEFAULT_PROFILE_INTERESTS = listOf("#Minimalism", "#Design", "#Music", "#Photography", "#Coffee")
        val SUGGESTED_INTERESTS = listOf(
            "#Minimalism", "#Design", "#Music", "#Photography", "#Coffee",
            "#Cinema", "#Art", "#Tech", "#Travel", "#Fitness", "#Gaming", "#Cooking"
        )
    }
}
