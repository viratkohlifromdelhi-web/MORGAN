package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.AuthIdentityHelper
import com.example.data.AuthSyncWarningStore
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.ChatRoom
import com.example.data.ChatSchemaConstants
import com.example.data.ChatRequestRecord
import com.example.data.ConnectionRepository
import com.example.data.ConnectionStatus
import com.example.data.DiagnosticErrorFormatter
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.FollowRepository
import com.example.data.GameInviteCodec
import com.example.data.GifItem
import com.example.data.GifRepository
import com.example.data.GmailVerifyOutcome
import com.example.data.MediaFileCache
import com.example.data.MediaItem
import com.example.data.MediaProcessor
import com.example.data.MediaStorageService
import com.example.data.UserIdAuthService
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import com.example.data.MessageDeliveryStatus
import com.example.data.MessageEditValidator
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
import com.example.data.VoiceCallManager
import com.example.data.VoiceParticipant
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.UUID

import kotlinx.coroutines.Job

enum class ProfileGateStatus {
    CHECKING,
    INCOMPLETE,
    COMPLETE
}

@androidx.compose.runtime.Immutable
data class PendingMediaDraft(
    val uri: Uri,
    val isVideo: Boolean,
    val durationMs: Long = 0L
)

@androidx.compose.runtime.Immutable
data class ActiveMessagesState(
    val isLoading: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val errorMessage: String? = null,
    val canLoadOlder: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val isSending: Boolean = false,
    val chatId: String? = null
)

@androidx.compose.runtime.Immutable
data class MediaUploadState(
    val isUploading: Boolean = false,
    val progress: Float = 0f,
    val statusLabel: String = "",
    val previewUri: Uri? = null,
    val failedError: String? = null,
    val canRetry: Boolean = false
)

@androidx.compose.runtime.Immutable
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

@androidx.compose.runtime.Immutable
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

@androidx.compose.runtime.Immutable
data class GifPickerState(
    val isOpen: Boolean = false,
    val query: String = "",
    val selectedCategory: String = GifRepository.CATEGORY_TRENDING,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isGiphyConfigured: Boolean = false,
    val items: List<GifItem> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatWorkspaceViewModel(
    private val repository: ChatRepository,
    val currentUserId: String,
    private val storageService: MediaStorageService = MediaStorageService(),
    private val gifRepository: GifRepository = GifRepository()
) : ViewModel() {

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    private val _selectedChatFilter = MutableStateFlow(ChatHubFilter.ALL)
    val selectedChatFilter: StateFlow<ChatHubFilter> = _selectedChatFilter.asStateFlow()

    fun selectChatFilter(filter: ChatHubFilter) {
        if (_selectedChatFilter.value != filter) {
            _selectedChatFilter.value = filter
        }
    }

    // Publish only the badge IDs when leaving a room, never draft text or keystrokes.
    private val drafts = LinkedHashMap<String, String>()
    private val draftIds = MutableStateFlow<Set<String>>(emptySet())
    private var beforeEdit = ""

    private fun forgetDraft(chatId: String) {
        drafts.remove(chatId)
        draftIds.value = drafts.keys.toSet()
        if (_selectedChatId.value == chatId) {
            _composerText.value = ""
            beforeEdit = ""
        }
    }

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _replyTarget = MutableStateFlow<ChatMessage?>(null)
    val replyTarget: StateFlow<ChatMessage?> = _replyTarget.asStateFlow()

    private val _editingTarget = MutableStateFlow<ChatMessage?>(null)
    val editingTarget: StateFlow<ChatMessage?> = _editingTarget.asStateFlow()

    private val _uploadState = MutableStateFlow(MediaUploadState())
    val uploadState: StateFlow<MediaUploadState> = _uploadState.asStateFlow()
    private var activeUploadJob: Job? = null
    private var retryMediaSave: (suspend () -> Unit)? = null
    private var lastFailedMediaBatch: Pair<List<PendingMediaDraft>, String>? = null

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
    private var lastTypingWriteAtMs: Long = 0L
    private var lastTypingWriteChatId: String? = null
    private val visibleLatest = MutableStateFlow<Pair<String, String>?>(null)
    fun setVisibleLatest(chatId: String, messageId: String?) {
        if (chatId == _selectedChatId.value) visibleLatest.value = messageId?.let { chatId to it }
    }
    private val _isChatForegroundResumed = MutableStateFlow(false)
    private val _postReadSuppressedChatIds = MutableStateFlow<Set<String>>(emptySet())
    private val postReadSuppressionJobs = mutableMapOf<String, Job>()
    private val syncedDeliveryCursors = mutableMapOf<String, Long>()
    private val syncedReadCursors = mutableMapOf<String, Long>()
    private val markedDeliveredMsgIds = mutableSetOf<String>()
    private val markedReadMsgIds = mutableSetOf<String>()
    private var lastPinnedActiveChat: ChatRoom? = null

    private fun suppressUnreadBriefly(chatId: String, durationMs: Long = 1_500L) {
        val clean = chatId.trim()
        if (clean.isEmpty()) return
        postReadSuppressionJobs[clean]?.cancel()
        _postReadSuppressedChatIds.update { it + clean }
        postReadSuppressionJobs[clean] = viewModelScope.launch {
            delay(durationMs)
            _postReadSuppressedChatIds.update { it - clean }
            postReadSuppressionJobs.remove(clean)
        }
    }

    private val _isUploadingGroupIcon = MutableStateFlow(false)
    val isUploadingGroupIcon: StateFlow<Boolean> = _isUploadingGroupIcon.asStateFlow()

    private val _isGroupActionBusy = MutableStateFlow(false)
    val isGroupActionBusy: StateFlow<Boolean> = _isGroupActionBusy.asStateFlow()

    private val _isDeletingChat = MutableStateFlow(false)
    val isDeletingChat: StateFlow<Boolean> = _isDeletingChat.asStateFlow()

    private val _locallyDeletedChatIds = MutableStateFlow<Set<String>>(emptySet())

    private val _isPollModalOpen = MutableStateFlow(false)
    val isPollModalOpen: StateFlow<Boolean> = _isPollModalOpen.asStateFlow()

    private val _isDoodleModalOpen = MutableStateFlow(false)
    val isDoodleModalOpen: StateFlow<Boolean> = _isDoodleModalOpen.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _recentlySentMessageIds = MutableStateFlow<Set<String>>(emptySet())
    val recentlySentMessageIds: StateFlow<Set<String>> = _recentlySentMessageIds.asStateFlow()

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
    private val _hasLoadedRemoteProfile = MutableStateFlow(false)
    private val _hasLoadedPrivateDetails = MutableStateFlow(false)
    private val _profileGateTimeoutElapsed = MutableStateFlow(false)
    private var profileGateFallbackJob: Job? = null

    private fun markRemoteProfileLoaded() {
        _hasLoadedRemoteProfile.value = true
        if (profileGateFallbackJob == null && !_profileGateTimeoutElapsed.value) {
            profileGateFallbackJob = viewModelScope.launch {
                delay(2_000L)
                _profileGateTimeoutElapsed.value = true
            }
        }
    }
    private val _optimisticBlockedAdded = MutableStateFlow<Set<String>>(emptySet())
    private val _optimisticBlockedRemoved = MutableStateFlow<Set<String>>(emptySet())
    private val _optimisticShowInWorld = MutableStateFlow<Boolean?>(null)

    private val _worldState = MutableStateFlow(
        WorldDirectoryState(
            users = com.example.data.AppPreloader.usersById.value.values.toList()
        )
    )
    val worldState: StateFlow<WorldDirectoryState> = _worldState.asStateFlow()
    private var worldLastVisible: DocumentSnapshot? = null
    private var worldLoadedOnce: Boolean = false
    private var worldSearchJob: Job? = null

    private val connectionRepository = ConnectionRepository(repository.firestoreDb)
    private val followRepository = FollowRepository(repository.firestoreDb)

    private val _realtimeSyncEnabled = MutableStateFlow(false)

    fun startRealtimeSync() {
        if (!_realtimeSyncEnabled.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            syncUserProfileOnce()
            repository.startUserPresence(currentUserId)
        }
    }

    val deletedUserIds: StateFlow<Set<String>> = _realtimeSyncEnabled
        .flatMapLatest { enabled ->
            if (!enabled) flowOf(emptySet()) else repository.observeDeletedUserIds()
        }
        .catch { emit(emptySet()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptySet()
        )

    val onlineUserIds: StateFlow<Set<String>> = _realtimeSyncEnabled
        .flatMapLatest { enabled ->
            if (!enabled) flowOf(emptySet()) else repository.observeOnlineUserIds()
        }
        .catch { emit(emptySet()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptySet()
        )

    // --- Phase 2: World Chat Requests State ---
    private val _busyRequestPeerUids = MutableStateFlow<Set<String>>(emptySet())
    val busyRequestPeerUids: StateFlow<Set<String>> = _busyRequestPeerUids.asStateFlow()

    val chatRequestsByPeerUid: StateFlow<Map<String, ChatRequestRecord>> = _realtimeSyncEnabled
        .flatMapLatest { enabled ->
            if (!enabled) flowOf(emptyMap()) else connectionRepository.observeMyChatRequests(currentUserId)
        }
        .catch { emit(emptyMap()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyMap()
        )

    val incomingChatRequests: StateFlow<List<ChatRequestRecord>> = chatRequestsByPeerUid
        .map { map ->
            map.values
                .filter { it.isPending && it.toUid == currentUserId }
                .sortedByDescending { it.updatedAtMs.coerceAtLeast(it.createdAtMs) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    // --- Phase 3: Instagram-Style Follow Graph State ---
    private val _optimisticFollowedAdded = MutableStateFlow<Set<String>>(emptySet())
    private val _optimisticFollowedRemoved = MutableStateFlow<Set<String>>(emptySet())
    private val _busyFollowTargetUids = MutableStateFlow<Set<String>>(emptySet())
    val busyFollowTargetUids: StateFlow<Set<String>> = _busyFollowTargetUids.asStateFlow()

    private val rawMyFollowingUids: StateFlow<Set<String>> = _realtimeSyncEnabled
        .flatMapLatest { enabled ->
            if (!enabled) flowOf(emptySet()) else followRepository.observeFollowingUids(currentUserId)
        }
        .catch { emit(emptySet()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptySet()
        )

    val myFollowingUids: StateFlow<Set<String>> = combine(
        rawMyFollowingUids,
        _optimisticFollowedAdded,
        _optimisticFollowedRemoved
    ) { remote, added, removed ->
        (remote + added) - removed
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptySet()
    )

    val myFollowerUids: StateFlow<Set<String>> = _realtimeSyncEnabled
        .flatMapLatest { enabled ->
            if (!enabled) flowOf(emptySet()) else followRepository.observeFollowerUids(currentUserId)
        }
        .catch { emit(emptySet()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptySet()
        )

    /**
     * Off-main-thread pre-filtered, pre-sorted, deduplicated World directory users so World tab
     * performs zero main-thread sorting/filtering on tap or scroll.
     */
    val worldDisplayedUsers: StateFlow<List<UserProfile>> = combine(
        _worldState,
        onlineUserIds
    ) { state, onlineIds ->
        val cleanedQuery = state.searchQuery.trim().lowercase()
        val merged = LinkedHashMap<String, UserProfile>()
        state.users.forEach { u ->
            val key = u.uid.ifBlank { u.id }
            if (key.isNotBlank()) merged[key] = u
        }
        if (cleanedQuery.isNotEmpty()) {
            state.remoteSearchUsers.forEach { u ->
                val key = u.uid.ifBlank { u.id }
                if (key.isNotBlank()) merged[key] = u
            }
        }
        val filtered = merged.values.filter { user ->
            if (user.hiddenFromWorld || (!user.showInWorld && user.uid != currentUserId)) return@filter false
            val matchesQuery = if (cleanedQuery.isEmpty()) {
                true
            } else {
                val bareQuery = cleanedQuery.removePrefix("@")
                user.username.lowercase().contains(bareQuery) ||
                    user.displayName.lowercase().contains(bareQuery) ||
                    user.city.lowercase().contains(bareQuery) ||
                    user.bio.lowercase().contains(bareQuery) ||
                    user.interests.any { it.lowercase().contains(bareQuery) }
            }
            val matchesFilter = when (state.activeFilter) {
                WorldFilter.ALL -> true
                WorldFilter.ONLINE -> user.uid in onlineIds
                WorldFilter.NEWEST -> true
            }
            matchesQuery && matchesFilter
        }
        when (state.activeFilter) {
            WorldFilter.NEWEST, WorldFilter.ALL -> filtered.sortedWith(
                compareByDescending<UserProfile> { it.uid == currentUserId }
                    .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
            )
            WorldFilter.ONLINE -> filtered.sortedWith(
                compareByDescending<UserProfile> { it.uid == currentUserId }
                    .thenByDescending { it.lastActiveAt?.toDate()?.time ?: it.lastSeen?.toDate()?.time ?: 0L }
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val worldOnlineCount: StateFlow<Int> = combine(
        _worldState,
        onlineUserIds
    ) { state, onlineIds ->
        state.users.count { !it.hiddenFromWorld && (it.showInWorld || it.uid == currentUserId) && it.uid in onlineIds }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = 0
        )

    private val _offlineCacheBytes = MutableStateFlow(-1L)
    val offlineCacheBytes: StateFlow<Long> = _offlineCacheBytes.asStateFlow()

    private val _isClearingOfflineCache = MutableStateFlow(false)
    val isClearingOfflineCache: StateFlow<Boolean> = _isClearingOfflineCache.asStateFlow()

    fun refreshOfflineCacheSize(context: Context) {
        val appCtx = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = runCatching {
                com.example.data.AssetVaultManager.computeOfflineStorageBytes(appCtx)
            }.getOrDefault(0L)
            _offlineCacheBytes.value = bytes
        }
    }

    fun clearOfflineTempCaches(context: Context) {
        if (_isClearingOfflineCache.value) return
        val appCtx = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            _isClearingOfflineCache.value = true
            val remaining = runCatching {
                com.example.data.AssetVaultManager.clearTempCaches(appCtx)
            }.getOrDefault(0L)
            _offlineCacheBytes.value = remaining
            _isClearingOfflineCache.value = false
        }
    }

    val currentUserProfile: StateFlow<UserProfile?> = combine(
        combine(_realtimeSyncEnabled, _profileRefreshTrigger) { enabled, trigger -> enabled to trigger }
            .flatMapLatest { (enabled, _) ->
                if (!enabled) {
                    flowOf(null)
                } else {
                    repository.observeUserProfile(currentUserId)
                        .onEach {
                            markRemoteProfileLoaded()
                        }
                        .catch { error ->
                            val firestoreError = unwrapFirestoreException(error)
                            if (firestoreError == null && error is CancellationException) throw error
                            Log.w(TAG, "Error observing profile — staying signed in without flashing setup screen", firestoreError ?: error)
                            emit(null)
                        }
                }
            },
        _localProfilePatch,
        com.example.data.AppPreloader.cachedCurrentUserProfile,
        _optimisticBlockedAdded,
        _optimisticBlockedRemoved
    ) { remote, localPatch, cachedProfile, blockedAdded, blockedRemoved ->
        if (remote != null) {
            com.example.data.AppPreloader.updateCachedProfile(remote)
        }
        val base = remote ?: cachedProfile?.takeIf { it.uid == currentUserId || it.id == currentUserId }
        val merged = when {
            base != null && localPatch != null -> base.copy(
                username = localPatch.username.ifBlank { base.username },
                displayName = localPatch.displayName.ifBlank { base.displayName },
                email = localPatch.email.ifBlank { base.email },
                contactEmail = localPatch.contactEmail.ifBlank { base.contactEmail },
                phone = localPatch.phone.ifBlank { base.phone },
                phoneNumber = localPatch.phoneNumber.ifBlank { base.phoneNumber },
                dateOfBirth = localPatch.dateOfBirth.ifBlank { base.dateOfBirth },
                gender = localPatch.gender.ifBlank { base.gender },
                city = localPatch.city.ifBlank { base.city },
                bio = localPatch.bio.ifBlank { base.bio },
                profileCompleted = localPatch.profileCompleted || base.profileCompleted,
                accountSetupCompleted = localPatch.accountSetupCompleted || base.accountSetupCompleted
            )
            base != null -> base
            localPatch != null -> localPatch
            else -> fallbackCurrentUserProfile()
        }
        if (blockedAdded.isEmpty() && blockedRemoved.isEmpty()) {
            merged
        } else {
            val effectiveBlocked = (merged.blockedUids.toSet() + blockedAdded - blockedRemoved).toList()
            merged.copy(blockedUids = effectiveBlocked)
        }
    }.combine(_optimisticShowInWorld) { profile, optShowInWorld ->
        if (optShowInWorld != null && profile != null) {
            profile.copy(showInWorld = optShowInWorld)
        } else {
            profile
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = com.example.data.AppPreloader.cachedCurrentUserProfile.value
            ?.takeIf { it.uid == currentUserId || it.id == currentUserId }
            ?: fallbackCurrentUserProfile()
    )

    val privateDetails: StateFlow<UserPrivateDetails?> = _realtimeSyncEnabled
        .flatMapLatest { enabled ->
            if (!enabled) flowOf(null) else repository.observePrivateDetails(currentUserId)
                .onEach { _hasLoadedPrivateDetails.value = true }
        }
        .catch { error ->
            val firestoreError = unwrapFirestoreException(error)
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing private details", firestoreError ?: error)
            _hasLoadedPrivateDetails.value = true
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    /**
     * Authoritative Complete Profile Gate state:
     * - `COMPLETE` immediately on Frame 0 if cached or live profile already has valid displayName,
     *   username, email, and `+91` 10-digit phone.
     * - `CHECKING` briefly while Firestore loads the user's profile doc if not yet complete in cache.
     * - `INCOMPLETE` once Firestore loads (or timeout settles) and ANY required field is missing/invalid.
     */
    val profileGateStatus: StateFlow<ProfileGateStatus> = combine(
        currentUserProfile,
        privateDetails,
        _hasLoadedRemoteProfile,
        _hasLoadedPrivateDetails,
        _profileGateTimeoutElapsed
    ) { profile, priv, loadedRemote, loadedPrivate, timedOut ->
        if (com.example.data.ProfileCompletionValidator.isProfileComplete(profile, priv)) {
            ProfileGateStatus.COMPLETE
        } else if (loadedRemote && (loadedPrivate || timedOut)) {
            ProfileGateStatus.INCOMPLETE
        } else {
            ProfileGateStatus.CHECKING
        }
    }.distinctUntilChanged().stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = run {
            val cached = com.example.data.AppPreloader.cachedCurrentUserProfile.value
                ?.takeIf { it.uid == currentUserId || it.id == currentUserId }
            if (com.example.data.ProfileCompletionValidator.isProfileComplete(cached, null)) {
                ProfileGateStatus.COMPLETE
            } else {
                ProfileGateStatus.CHECKING
            }
        }
    )

    val recentSessions: StateFlow<List<UserSessionLog>> = _realtimeSyncEnabled
        .flatMapLatest { enabled ->
            if (!enabled) flowOf(emptyList()) else repository.observeRecentSessions(currentUserId)
        }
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

    private data class OptimisticChatBump(
        val lastMessageText: String,
        val lastMessageSenderId: String,
        val timestampMs: Long,
        val baselineRoomTs: Long = 0L
    )

    private val _optimisticChatBumps = MutableStateFlow<Map<String, OptimisticChatBump>>(emptyMap())

    private fun bumpChatOptimistically(
        chatId: String,
        previewText: String,
        senderId: String = currentUserId,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return
        val cleanPreview = previewText.trim().take(ChatSchemaConstants.MAX_MESSAGE_LENGTH)
        val currentRoomTs = com.example.data.AppPreloader.cachedChats.value
            .firstOrNull { it.id == cleanChatId }
            ?.effectiveSortTimestampMs
            ?: 0L
        _optimisticChatBumps.update { current ->
            val existing = current[cleanChatId]
            val effectiveTs = maxOf(timestampMs, (existing?.timestampMs ?: 0L) + 1L)
            current + (cleanChatId to OptimisticChatBump(
                lastMessageText = cleanPreview.ifBlank { existing?.lastMessageText.orEmpty() },
                lastMessageSenderId = senderId.ifBlank { existing?.lastMessageSenderId.orEmpty() },
                timestampMs = effectiveTs,
                baselineRoomTs = existing?.baselineRoomTs ?: currentRoomTs
            ))
        }
    }

    val chatsState: StateFlow<UiState<List<ChatRoom>>> = combine(
        _realtimeSyncEnabled.flatMapLatest { enabled ->
            if (!enabled) {
                com.example.data.AppPreloader.cachedChats
            } else {
                // Emit async disk cache until the first live Firestore snapshot arrives, then cancel
                // cache observation so updateCachedChats/local patches can NEVER loop back into chatsState.
                val remote = repository.observeUserChats(currentUserId)
                    .flowOn(Dispatchers.Default)
                kotlinx.coroutines.flow.channelFlow<List<ChatRoom>> {
                    var receivedLive = false
                    val cacheJob = launch {
                        com.example.data.AppPreloader.cachedChats.collect { cached ->
                            if (!receivedLive) send(cached)
                        }
                    }
                    try {
                        remote.collect { liveList ->
                            if (!receivedLive) {
                                receivedLive = true
                                cacheJob.cancel()
                            }
                            send(liveList)
                        }
                    } finally {
                        cacheJob.cancel()
                    }
                }.distinctUntilChanged()
            }
        },
        deletedUserIds,
        _locallyDeletedChatIds,
        _optimisticChatBumps
    ) { rawRooms, deletedIds, locallyDeletedChats, optimisticBumps ->
        val rooms = if (locallyDeletedChats.isEmpty()) {
            rawRooms
        } else {
            rawRooms.filterNot { it.id in locallyDeletedChats }
        }
        val withDeletedPatched = if (deletedIds.isEmpty()) {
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
        val bumped = if (optimisticBumps.isEmpty()) {
            withDeletedPatched
        } else {
            withDeletedPatched.map { room ->
                val bump = optimisticBumps[room.id]
                val roomSortTs = room.effectiveSortTimestampMs
                val serverConfirmedBump = bump != null && (
                    (room.lastMessageSenderId == bump.lastMessageSenderId &&
                        room.lastMessageText.trim() == bump.lastMessageText.trim() &&
                        roomSortTs > bump.baselineRoomTs &&
                        room.lastMessageTimestampMs > 0L) ||
                        room.lastMessageStatus.equals("delivered", ignoreCase = true) ||
                        room.lastMessageStatus.equals("read", ignoreCase = true)
                    )
                if (bump != null && bump.timestampMs > roomSortTs && !serverConfirmedBump) {
                    room.copy(
                        lastMessageText = bump.lastMessageText.ifBlank { room.lastMessageText },
                        lastMessageSenderId = bump.lastMessageSenderId.ifBlank { room.lastMessageSenderId },
                        lastMessageStatus = if (bump.lastMessageSenderId == currentUserId &&
                            room.lastMessageStatus.isBlank()
                        ) {
                            "sent"
                        } else if (bump.lastMessageSenderId == currentUserId &&
                            !room.lastMessageStatus.equals("delivered", ignoreCase = true) &&
                            !room.lastMessageStatus.equals("read", ignoreCase = true)
                        ) {
                            "sent"
                        } else {
                            room.lastMessageStatus
                        },
                        lastMessageAt = Timestamp(java.util.Date(bump.timestampMs)),
                        lastMessageTimestampMs = bump.timestampMs,
                        updatedAtMs = maxOf(room.updatedAtMs, bump.timestampMs)
                    )
                } else {
                    room
                }
            }
        }
        val resolved = bumped.sortedWith(
            compareByDescending<ChatRoom> { it.effectiveSortTimestampMs }
                .thenBy { it.id }
        )
        com.example.data.AppPreloader.updateCachedChats(resolved)
        com.example.data.AppPreloader.markLiveChatsSynced()
        UiState.Success(resolved) as UiState<List<ChatRoom>>
    }
        .catch { error ->
            val firestoreError = unwrapFirestoreException(error)
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing chats", root)
            val fallback = com.example.data.AppPreloader.cachedChats.value
            if (fallback.isNotEmpty() || !com.example.data.NetworkMonitor.isOnline.value) {
                emit(UiState.Success(fallback))
            } else {
                emit(UiState.Error(root.localizedMessage ?: "Unable to load conversations"))
            }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Success(com.example.data.AppPreloader.cachedChats.value)
        )

    /**
     * Grandfathered DM peer UIDs: every user who already has an existing 1-on-1 DM document
     * in `chats` is automatically treated as unlocked for messaging.
     */
    val existingDmPeerUids: StateFlow<Set<String>> = chatsState
        .map { state ->
            val rooms = (state as? UiState.Success)?.data.orEmpty()
            rooms.asSequence()
                .filter { !it.isGroup && !it.isDemoChat }
                .mapNotNull { room -> room.participantIds.firstOrNull { it != currentUserId } }
                .filter { it.isNotBlank() }
                .toSet()
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptySet()
        )

    fun resolveConnectionStatus(targetUid: String): ConnectionStatus {
        return ConnectionRepository.resolveStatus(
            myUid = currentUserId,
            targetUid = targetUid,
            existingDmPeerUids = existingDmPeerUids.value,
            requestsByPeerUid = chatRequestsByPeerUid.value,
            myFollowingUids = myFollowingUids.value,
            myFollowerUids = myFollowerUids.value,
            isCurrentUserAdmin = ConnectionRepository.isCurrentUserAdmin(currentUserProfile.value)
        )
    }

    fun sendChatRequest(target: UserProfile) {
        val targetUid = target.uid.ifBlank { target.id }.trim()
        if (targetUid.isBlank() || targetUid == currentUserId) return
        if (targetUid in _busyRequestPeerUids.value) return
        _busyRequestPeerUids.update { it + targetUid }
        val myName = currentUserProfile.value?.displayName?.ifBlank {
            currentUserProfile.value?.username.orEmpty()
        }.orEmpty().ifBlank { "Someone" }
        val targetLabel = target.displayName.ifBlank { target.handleLabel }
        viewModelScope.launch {
            connectionRepository.sendChatRequest(
                myUid = currentUserId,
                myDisplayName = myName,
                targetUid = targetUid
            ).onSuccess { resultStatus ->
                if (resultStatus == ChatRequestRecord.STATUS_ACCEPTED) {
                    _snackbarEvents.tryEmit("Connected with $targetLabel! You can message now.")
                } else {
                    _snackbarEvents.tryEmit("Chat request sent to $targetLabel")
                }
            }.onFailure { err ->
                reportExactError("send chat request", err)
            }
            _busyRequestPeerUids.update { it - targetUid }
        }
    }

    fun cancelChatRequest(targetUid: String) {
        val clean = targetUid.trim()
        if (clean.isBlank() || clean in _busyRequestPeerUids.value) return
        _busyRequestPeerUids.update { it + clean }
        viewModelScope.launch {
            connectionRepository.cancelChatRequest(
                myUid = currentUserId,
                targetUid = clean
            ).onSuccess {
                _snackbarEvents.tryEmit("Chat request canceled")
            }.onFailure { err ->
                reportExactError("cancel chat request", err)
            }
            _busyRequestPeerUids.update { it - clean }
        }
    }

    fun acceptChatRequest(requesterUid: String, openChatAfter: Boolean = false) {
        val clean = requesterUid.trim()
        if (clean.isBlank() || clean in _busyRequestPeerUids.value) return
        _busyRequestPeerUids.update { it + clean }
        val myName = currentUserProfile.value?.displayName?.ifBlank {
            currentUserProfile.value?.username.orEmpty()
        }.orEmpty().ifBlank { "Someone" }
        viewModelScope.launch {
            connectionRepository.acceptChatRequest(
                myUid = currentUserId,
                myDisplayName = myName,
                requesterUid = clean
            ).onSuccess {
                val target = resolveCachedOrWorldProfile(clean)
                val label = target?.displayName?.ifBlank { target.handleLabel } ?: "User"
                _snackbarEvents.tryEmit("Accepted $label's request! You can chat now.")
                if (openChatAfter && target != null) {
                    startDirectMessageWithUser(target)
                }
            }.onFailure { err ->
                reportExactError("accept chat request", err)
            }
            _busyRequestPeerUids.update { it - clean }
        }
    }

    fun declineChatRequest(requesterUid: String) {
        val clean = requesterUid.trim()
        if (clean.isBlank() || clean in _busyRequestPeerUids.value) return
        _busyRequestPeerUids.update { it + clean }
        viewModelScope.launch {
            connectionRepository.declineChatRequest(
                myUid = currentUserId,
                requesterUid = clean
            ).onSuccess {
                _snackbarEvents.tryEmit("Chat request declined")
            }.onFailure { err ->
                reportExactError("decline chat request", err)
            }
            _busyRequestPeerUids.update { it - clean }
        }
    }

    fun toggleFollowUser(target: UserProfile) {
        val targetUid = target.uid.ifBlank { target.id }.trim()
        if (targetUid.isBlank() || targetUid == currentUserId) return
        if (targetUid in _busyFollowTargetUids.value) return

        val currentlyFollowing = targetUid in myFollowingUids.value
        _busyFollowTargetUids.update { it + targetUid }

        if (currentlyFollowing) {
            _optimisticFollowedAdded.update { it - targetUid }
            _optimisticFollowedRemoved.update { it + targetUid }
        } else {
            _optimisticFollowedRemoved.update { it - targetUid }
            _optimisticFollowedAdded.update { it + targetUid }
        }

        val myHandle = currentUserProfile.value?.handleLabel?.ifBlank {
            currentUserProfile.value?.displayName.orEmpty()
        }.orEmpty().ifBlank { "Someone" }

        viewModelScope.launch {
            val result = if (currentlyFollowing) {
                followRepository.unfollowUser(
                    myUid = currentUserId,
                    targetUid = targetUid
                )
            } else {
                followRepository.followUser(
                    myUid = currentUserId,
                    myHandleOrName = myHandle,
                    targetUid = targetUid
                )
            }
            result.onSuccess {
                if (!currentlyFollowing && targetUid in myFollowerUids.value) {
                    _snackbarEvents.tryEmit("Mutual follow! Messaging unlocked with ${target.displayName.ifBlank { target.handleLabel }}.")
                }
            }.onFailure { err ->
                // Roll back optimistic state cleanly
                if (currentlyFollowing) {
                    _optimisticFollowedRemoved.update { it - targetUid }
                } else {
                    _optimisticFollowedAdded.update { it - targetUid }
                }
                reportExactError(if (currentlyFollowing) "unfollow user" else "follow user", err)
            }
            _busyFollowTargetUids.update { it - targetUid }
        }
    }

    suspend fun loadFollowersProfiles(targetUid: String): List<UserProfile> {
        val edges = followRepository.fetchFollowers(targetUid)
        return followRepository.resolveProfilesForUids(edges.map { it.uid }, repository)
    }

    suspend fun loadFollowingProfiles(targetUid: String): List<UserProfile> {
        val edges = followRepository.fetchFollowing(targetUid)
        return followRepository.resolveProfilesForUids(edges.map { it.uid }, repository)
    }

    fun updateQuickBio(newBio: String, onDone: () -> Unit = {}) {
        val cleanBio = newBio.trim().take(160)
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    repository.firestoreDb
                        .collection("users")
                        .document(currentUserId)
                        .update(
                            mapOf(
                                "bio" to cleanBio,
                                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                            )
                        )
                        .await()
                }
            }.onSuccess {
                _snackbarEvents.tryEmit("Bio updated")
                onDone()
            }.onFailure { err ->
                reportExactError("update bio", err)
                onDone()
            }
        }
    }

    fun updateWorldVisibility(context: Context, visible: Boolean) {
        val appCtx = context.applicationContext
        val previous = currentUserProfile.value?.showInWorld ?: true
        _optimisticShowInWorld.value = visible
        currentUserProfile.value?.let { current ->
            com.example.data.AppPreloader.updateCachedProfile(current.copy(showInWorld = visible))
        }
        _worldState.update { state ->
            state.copy(
                users = state.users.map { u ->
                    if (u.uid == currentUserId || u.id == currentUserId) u.copy(showInWorld = visible) else u
                },
                remoteSearchUsers = state.remoteSearchUsers.map { u ->
                    if (u.uid == currentUserId || u.id == currentUserId) u.copy(showInWorld = visible) else u
                }
            )
        }
        viewModelScope.launch {
            val result = repository.updateWorldVisibility(currentUserId, visible)
            result.onSuccess {
                com.example.data.OfflineSnapshotStore.updateUserWorldVisibility(appCtx, currentUserId, visible)
                _snackbarEvents.tryEmit(
                    if (visible) "Your profile is now visible in World"
                    else "Your profile is now hidden from World"
                )
            }.onFailure { err ->
                _optimisticShowInWorld.value = previous
                currentUserProfile.value?.let { current ->
                    com.example.data.AppPreloader.updateCachedProfile(current.copy(showInWorld = previous))
                }
                _worldState.update { state ->
                    state.copy(
                        users = state.users.map { u ->
                            if (u.uid == currentUserId || u.id == currentUserId) u.copy(showInWorld = previous) else u
                        },
                        remoteSearchUsers = state.remoteSearchUsers.map { u ->
                            if (u.uid == currentUserId || u.id == currentUserId) u.copy(showInWorld = previous) else u
                        }
                    )
                }
                reportExactError("update World visibility", err)
            }
        }
    }

    fun resolveCachedOrWorldProfile(uid: String): UserProfile? {
        val clean = uid.trim()
        if (clean.isBlank()) return null
        return _worldState.value.users.firstOrNull { it.uid == clean || it.id == clean }
            ?: _worldState.value.remoteSearchUsers.firstOrNull { it.uid == clean || it.id == clean }
            ?: com.example.data.AppPreloader.usersById.value[clean]
    }

    suspend fun fetchUserProfileByUid(uid: String): UserProfile? {
        val cached = resolveCachedOrWorldProfile(uid)
        if (cached != null) return cached
        return runCatching { repository.fetchUserProfileByUid(uid) }.getOrNull()
    }

    val activeChat: StateFlow<ChatRoom?> = combine(chatsState, selectedChatId) { state, chatId ->
        if (chatId == null) {
            lastPinnedActiveChat = null
            return@combine null
        }
        val matched = (state as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
        if (matched != null) {
            lastPinnedActiveChat = matched
            matched
        } else {
            lastPinnedActiveChat?.takeIf { it.id == chatId }
        }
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
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val activeChatInChatMembers: StateFlow<List<TypingMemberInfo>> = _selectedChatId
        .flatMapLatest { chatId ->
            if (chatId == null) flowOf(emptyList())
            else repository.observeInChatMembers(chatId, currentUserId).catch { emit(emptyList()) }
        }
        .distinctUntilChanged()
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
            else repository.observeTypingForChats(chatIds, currentUserId)
                .conflate()
                .distinctUntilChanged()
                .catch { emit(emptyMap()) }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyMap()
        )

    val activeDmPresence: StateFlow<UserPresenceInfo> = activeChat
        .map { chat ->
            if (chat == null || chat.isGroup) ""
            else chat.participantIds.firstOrNull { it != currentUserId }.orEmpty()
        }
        .distinctUntilChanged()
        .flatMapLatest { otherUid ->
            if (otherUid.isBlank()) flowOf(UserPresenceInfo())
            else repository.observeUserPresence(otherUid).catch { emit(UserPresenceInfo()) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UserPresenceInfo()
        )

    val activeDmOtherProfile: StateFlow<UserProfile?> = activeChat
        .map { chat ->
            if (chat == null || chat.isGroup || chat.isDemoChat) ""
            else chat.participantIds.firstOrNull { it != currentUserId }.orEmpty()
        }
        .distinctUntilChanged()
        .flatMapLatest { otherUid ->
            if (otherUid.isBlank()) {
                flowOf(null)
            } else {
                val cached = com.example.data.AppPreloader.usersById.value[otherUid]
                repository.observeUserProfile(otherUid)
                    .catch { emit(cached) }
                    .map { it ?: cached }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val blockedUsers: StateFlow<List<UserProfile>> = currentUserProfile
        .map { it?.blockedUids.orEmpty().filter { uid -> uid.isNotBlank() }.distinct() }
        .distinctUntilChanged()
        .flatMapLatest { blockedIds ->
            if (blockedIds.isEmpty()) {
                flowOf(emptyList())
            } else {
                kotlinx.coroutines.flow.flow {
                    val cached = blockedIds.mapNotNull { com.example.data.AppPreloader.usersById.value[it] }
                    if (cached.isNotEmpty()) emit(cached)
                    val fetched = runCatching { repository.fetchUsersByIds(blockedIds) }.getOrNull().orEmpty()
                    val byId = (cached + fetched).associateBy { it.uid }
                    val resolved = blockedIds.map { uid ->
                        byId[uid] ?: UserProfile(
                            id = uid,
                            uid = uid,
                            displayName = "Morgan User",
                            username = uid.take(8)
                        )
                    }
                    emit(resolved)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private sealed interface LiveMessagesStream {
        data object Idle : LiveMessagesStream
        data object Loading : LiveMessagesStream
        data class Ready(
            val chatId: String,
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
                kotlinx.coroutines.flow.flow<LiveMessagesStream> {
                    val ramCached = com.example.data.AppPreloader.cachedMessagesByChatId.value[chatId].orEmpty()
                    if (ramCached.isEmpty()) emit(LiveMessagesStream.Loading)
                    if (ramCached.isNotEmpty()) {
                        emit(
                            LiveMessagesStream.Ready(
                                chatId = chatId,
                                messages = ramCached,
                                oldestSnapshot = null,
                                mightHaveMore = false
                            )
                        )
                    }
                    val appCtx = com.example.data.AppPreloader.boundContext()
                    val diskSnapshot = if (appCtx != null && ramCached.isEmpty()) {
                        com.example.data.AppPreloader.loadChatMessagesFromDiskIfNeeded(
                            context = appCtx,
                            uid = currentUserId,
                            chatId = chatId
                        )
                    } else {
                        com.example.data.OfflineSnapshotStore.CachedChatMessages(
                            messages = ramCached,
                            lastSyncedMessageTimestamp = com.example.data.AppPreloader.lastSyncedTimestampFor(chatId)
                        )
                    }
                    var localMessages = diskSnapshot.messages
                    if (localMessages.isNotEmpty() && localMessages.size != ramCached.size) {
                        emit(
                            LiveMessagesStream.Ready(
                                chatId = chatId,
                                messages = localMessages,
                                oldestSnapshot = null,
                                mightHaveMore = false
                            )
                        )
                    }

                    var seededIncomingIds = localMessages.isNotEmpty()
                    var lastSeenIncomingId: String? = localMessages.lastOrNull()?.id

                    // A bounded live window also refreshes edits and restores a real pagination cursor.
                    val streamFlow =
                        repository.observeLatestMessages(chatId, currentUserId)
                            .flowOn(Dispatchers.Default)
                            .filter { !it.fromCache || it.messages.isNotEmpty() || localMessages.isEmpty() }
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
                                        FeedbackManager.playMessageReceived(
                                            serverMessageId = latest.id,
                                            conversationId = chatId
                                        )
                                    }
                                } else if (latest != null) {
                                    lastSeenIncomingId = latest.id
                                }
                                localMessages = window.messages
                                com.example.data.AppPreloader.updateCachedMessages(chatId, window.messages)
                                LiveMessagesStream.Ready(
                                    chatId = chatId,
                                    messages = window.messages,
                                    oldestSnapshot = window.oldestSnapshot,
                                    mightHaveMore = window.mightHaveMore
                                )
                            }

                    streamFlow
                        .catch { error ->
                            val firestoreError = unwrapFirestoreException(error)
                            if (firestoreError == null && error is CancellationException) throw error
                            val root = firestoreError ?: error
                            Log.w(TAG, "Error observing messages for $chatId", root)
                            if (localMessages.isEmpty()) {
                                emit(LiveMessagesStream.Failed(root.localizedMessage ?: "Unable to load messages"))
                            }
                        }
                        .collect { emit(it) }
                }
            }
        }
        .onEach { live ->
            if (live is LiveMessagesStream.Ready && live.chatId == _selectedChatId.value && _pendingMessages.value.isNotEmpty()) {
                val liveIds = live.messages.mapTo(hashSetOf()) { it.id }
                _pendingMessages.update { list -> list.filterNot { it.id in liveIds } }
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
                ).filterNot { currentUserId in it.deletedForUids }
                val canLoadMore = !exhaustedOlder &&
                    (oldestLoadedCursor != null) &&
                    (live.mightHaveMore || older.isNotEmpty())

                ActiveMessagesState(
                    isLoading = false,
                    chatId = live.chatId,
                    messages = mergedMessages,
                    errorMessage = null,
                    canLoadOlder = canLoadMore,
                    isLoadingOlder = loadingOlder,
                    isSending = sending
                )
            }
        }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ActiveMessagesState()
        )

    val activeVoiceByChannel: StateFlow<Map<String, List<VoiceParticipant>>> =
        VoiceCallManager.observeAllVoicePresence()
            .catch { emit(emptyMap()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = emptyMap()
            )

    /**
     * Suppressed unread chat IDs = actively foreground-resumed open chat + 1500ms post-read window.
     * Prevents stale in-flight snapshots from flashing `Unread (1) ↔ Unread` while reading a chat.
     */
    private val suppressedUnreadChatIds: Flow<Set<String>> = combine(
        _selectedChatId,
        _isChatForegroundResumed,
        _postReadSuppressedChatIds
    ) { activeId, resumed, postRead ->
        if (resumed && !activeId.isNullOrBlank()) postRead + activeId else postRead
    }.distinctUntilChanged()

    /**
     * Off-main-thread pre-computed slices for all Home filter pills (`All`, `Unread`, `Groups`,
     * `Voice Live`, `Locked`) plus the Live Voice / Online Now rail.
     * Strictly decoupled from `homeTypingByChatId` so typing heartbeats NEVER rebuild or re-sort lists.
     */
    val homeFilteredLists: StateFlow<HomeFilteredLists> = combine(
        combine(
            chatsState,
            onlineUserIds,
            suppressedUnreadChatIds
        ) { state, onlineIds, suppressedIds ->
            Triple(state, onlineIds, suppressedIds)
        },
        combine(
            activeVoiceByChannel,
            draftIds,
            com.example.data.ChatLockManager.lockedChatIds
        ) { voiceMap, draftsInHome, lockedIds ->
            Triple(voiceMap, draftsInHome, lockedIds)
        }
    ) { (state, onlineIds, suppressedIds), (voiceMap, draftsInHome, lockedIds) ->
        val rooms = (state as? UiState.Success)?.data ?: return@combine HomeFilteredLists()
        UiDisplayModelMapper.buildHomeFilteredLists(
            chats = rooms,
            currentUserId = currentUserId,
            onlineUserIds = onlineIds,
            typingByChatId = emptyMap(),
            activeVoiceByChannel = voiceMap,
            draftIds = draftsInHome,
            lockedChatIds = lockedIds,
            suppressedUnreadChatIds = suppressedIds
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiDisplayModelMapper.buildHomeFilteredLists(
                chats = com.example.data.AppPreloader.cachedChats.value,
                currentUserId = currentUserId,
                onlineUserIds = emptySet(),
                typingByChatId = emptyMap(),
                activeVoiceByChannel = emptyMap(),
                lockedChatIds = com.example.data.ChatLockManager.lockedChatIds.value
            )
        )

    /**
     * Debounced unread filter pill count (180ms settle window) so transient snapshots never oscillate `0 ↔ 1`.
     */
    @OptIn(FlowPreview::class)
    val stableUnreadFilterCount: StateFlow<Int> = homeFilteredLists
        .map { it.unreadCount }
        .distinctUntilChanged()
        .debounce(180L)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = homeFilteredLists.value.unreadCount
        )

    /**
     * Off-main-thread pre-computed chat list rows (formatted timestamps, previews, online/unread/tick state).
     */
    val uiChatRows: StateFlow<List<UiChatRow>> = homeFilteredLists
        .map { it.all }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = homeFilteredLists.value.all
        )

    /**
     * Off-main-thread pre-computed reversed UiMessageItems for the active conversation,
     * with incremental item-reference reuse (`previousItemsByKey`) and room-metadata scoping
     * so sending 1 message does NOT re-format or re-allocate any of the previous messages.
     */
    private val messageMappingChatRoom: Flow<ChatRoom?> = activeChat
        .distinctUntilChanged { old, new ->
            old?.id == new?.id &&
                old?.isGroup == new?.isGroup &&
                old?.participantIds == new?.participantIds &&
                old?.participantInfo == new?.participantInfo &&
                old?.readCursors == new?.readCursors &&
                old?.deliveryCursors == new?.deliveryCursors &&
                old?.lastMessageStatus == new?.lastMessageStatus
        }

    val uiMessageList: StateFlow<UiMessageList> = run {
        var lastChatId: String? = null
        var previousByKey: Map<String, UiMessageItem> = emptyMap()
        combine(
            messageMappingChatRoom,
            activeMessagesState.map { it.chatId to it.messages }.distinctUntilChanged()
        ) { chat, (sourceChatId, messages) ->
            if (chat == null) {
                lastChatId = null
                previousByKey = emptyMap()
                return@combine UiMessageList()
            }
            val rawMessages = if (sourceChatId == chat.id) messages else {
                com.example.data.AppPreloader.cachedMessagesByChatId.value[chat.id].orEmpty()
                    .takeLast(40).filterNot { currentUserId in it.deletedForUids }
            }
            val cache = if (lastChatId == chat.id) previousByKey else emptyMap()
            val mapped = UiDisplayModelMapper.buildReversedUiMessageItems(
                messages = rawMessages,
                chat = chat,
                currentUserId = currentUserId,
                previousItemsByKey = cache
            )
            lastChatId = chat.id
            previousByKey = mapped.associateBy { it.key }
            UiMessageList(mapped, chat.id)
        }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = UiMessageList()
            )
    }

    init {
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
        // Mirror async offline directory snapshot into WorldScreen immediately so World opens with zero spinner,
        // then quietly refresh live World directory in background right after Frame 1 settles.
        viewModelScope.launch {
            com.example.data.AppPreloader.usersById.collect { cachedMap ->
                if (cachedMap.isNotEmpty() && _worldState.value.users.isEmpty()) {
                    _worldState.update { state ->
                        if (state.users.isEmpty()) state.copy(users = cachedMap.values.toList()) else state
                    }
                }
            }
        }
        viewModelScope.launch {
            delay(1_150L)
            if (!worldLoadedOnce) {
                refreshWorldUsers()
            }
        }
        // Step 2 (Delivered): Whenever this device receives an incoming chat update while online,
        // advance deliveryCursors.{currentUserId} + lastDeliveredAt.{currentUserId} (and lastMessageStatus) even if the chat is not open.
        viewModelScope.launch {
            chatsState.collect { state ->
                val chats = (state as? UiState.Success)?.data ?: return@collect
                chats.forEach { chat ->
                    val incomingTs = maxOf(chat.lastMessageTimestampMs, chat.lastMessageAt?.toDate()?.time ?: 0L)
                    val isIncoming = chat.lastMessageSenderId.isNotBlank() &&
                        chat.lastMessageSenderId != currentUserId &&
                        chat.lastMessageSenderId != ChatSchemaConstants.SYSTEM_SENDER_ID
                    val remoteDeliveryCursor = chat.deliveredTimestampMsFor(currentUserId)
                    val localDeliveryCursor = syncedDeliveryCursors[chat.id] ?: 0L
                    val isViewingResumedChat = _selectedChatId.value == chat.id && _isChatForegroundResumed.value
                    if (isIncoming && !isViewingResumedChat && incomingTs > 0L && incomingTs > remoteDeliveryCursor && incomingTs > localDeliveryCursor) {
                        syncedDeliveryCursors[chat.id] = incomingTs
                        val otherRecipients = chat.participantIds.filter {
                            it.isNotBlank() && it != chat.lastMessageSenderId
                        }
                        val allOthersDelivered = otherRecipients.isNotEmpty() && otherRecipients.all { uid ->
                            uid == currentUserId || chat.deliveredTimestampMsFor(uid) >= incomingTs
                        }
                        val shouldMarkLastDelivered = (chat.lastMessageStatus.isBlank() ||
                            chat.lastMessageStatus.equals("sent", ignoreCase = true)) &&
                            (!chat.isGroup || allOthersDelivered)
                        com.example.data.AppPreloader.patchChatDeliveredLocally(
                            chatId = chat.id,
                            uid = currentUserId,
                            deliveredAtMs = incomingTs,
                            markLastMessageDelivered = shouldMarkLastDelivered
                        )
                        launch {
                            repository.markChatDelivered(
                                chatId = chat.id,
                                uid = currentUserId,
                                timestampMs = incomingTs,
                                markLastMessageDelivered = shouldMarkLastDelivered
                            ).onFailure {
                                if (syncedDeliveryCursors[chat.id] == incomingTs) {
                                    syncedDeliveryCursors.remove(chat.id)
                                }
                            }
                        }
                    }
                }
            }
        }
        // Step 3 (Seen) + per-message deliveredTo / readBy receipts:
        // Whenever ConversationPane is open and foreground-resumed, immediately mark all unread
        // incoming messages as read so the sender sees ✓✓ update in real time without getting stuck on ✓.
        viewModelScope.launch {
            combine(activeChat, activeMessagesState, _isChatForegroundResumed) { chat, msgState, resumed ->
                val current = chat?.takeIf { it.id == msgState.chatId && it.id == _selectedChatId.value }
                Triple(current, msgState.messages, resumed && current != null)
            }
                .distinctUntilChanged { old, new ->
                    val oldChat = old.first
                    val newChat = new.first
                    old.third == new.third &&
                        old.second == new.second &&
                        oldChat?.id == newChat?.id &&
                        oldChat?.lastMessageTimestampMs == newChat?.lastMessageTimestampMs &&
                        oldChat?.lastMessageSenderId == newChat?.lastMessageSenderId &&
                        oldChat?.lastMessageStatus == newChat?.lastMessageStatus &&
                        oldChat?.unreadCount == newChat?.unreadCount &&
                        oldChat?.readCursors == newChat?.readCursors &&
                        oldChat?.deliveryCursors == newChat?.deliveryCursors
                }
                .collect { (chat, messages, isResumed) ->
                if (chat == null) return@collect

                // Immediately bump the active chat to top when a genuinely newer received message arrives
                val latestNonPending = messages.lastOrNull { !it.isPendingLocal && !it.isSystemMessage }
                if (latestNonPending != null) {
                    val msgTs = maxOf(
                        latestNonPending.serverTimestampMs,
                        latestNonPending.createdAt?.toDate()?.time ?: 0L
                    )
                    if (msgTs > chat.effectiveSortTimestampMs + 1_000L) {
                        val preview = latestNonPending.text.ifBlank {
                            when (latestNonPending.messageType) {
                                MessageType.IMAGE -> "Photo"
                                MessageType.VIDEO -> "Video"
                                MessageType.AUDIO -> "Voice note"
                                MessageType.FILE -> latestNonPending.fileName.orEmpty().ifBlank { "File" }
                                MessageType.POLL -> latestNonPending.poll?.question?.let { "Poll: $it" } ?: "Poll"
                                MessageType.GIF -> "GIF"
                                MessageType.GAME_INVITE -> "Game invite"
                                MessageType.VIDEO_NOTE -> "Video note"
                                MessageType.CALL_EVENT -> latestNonPending.previewSnippet()
                                MessageType.VAULT_RECORDING -> latestNonPending.previewSnippet()
                                else -> "New message"
                            }
                        }
                        bumpChatOptimistically(
                            chatId = chat.id,
                            previewText = preview,
                            senderId = latestNonPending.senderId,
                            timestampMs = msgTs
                        )
                    }
                }

                // Mark incoming messages delivered whenever loaded while not yet RESUMED
                val undeliveredMsgs = messages.filter { msg ->
                    !msg.isSystemMessage &&
                        !msg.isPendingLocal &&
                        msg.senderId.isNotBlank() &&
                        msg.senderId != currentUserId &&
                        (msg.deliveredTo[currentUserId] ?: 0L) <= 0L &&
                        (msg.readBy[currentUserId] ?: 0L) <= 0L &&
                        "${chat.id}:${msg.id}" !in markedDeliveredMsgIds
                }
                if (undeliveredMsgs.isNotEmpty() && !isResumed) {
                    undeliveredMsgs.forEach { markedDeliveredMsgIds.add("${chat.id}:${it.id}") }
                    launch {
                        repository.markMessagesDelivered(
                            chatId = chat.id,
                            uid = currentUserId,
                            messages = undeliveredMsgs,
                            isGroup = chat.isGroup,
                            participantIds = chat.participantIds
                        ).onFailure {
                            undeliveredMsgs.forEach { markedDeliveredMsgIds.remove("${chat.id}:${it.id}") }
                        }
                    }
                }

                if (!isResumed) return@collect

                markIncomingMessagesReadForChat(chat = chat, messages = messages)
            }
        }
    }

    private fun markIncomingMessagesReadForChat(chat: ChatRoom, messages: List<ChatMessage>) {
        // 1. Mark ALL unread incoming messages read (and delivered if missing) in one Firestore batch
        val unreadMsgList = messages.filter { msg ->
            !msg.isSystemMessage &&
                !msg.isPendingLocal &&
                msg.senderId.isNotBlank() &&
                msg.senderId != currentUserId &&
                (msg.readBy[currentUserId] ?: 0L) <= 0L &&
                "${chat.id}:${msg.id}" !in markedReadMsgIds
        }
        if (unreadMsgList.isNotEmpty()) {
            unreadMsgList.forEach {
                markedReadMsgIds.add("${chat.id}:${it.id}")
                markedDeliveredMsgIds.add("${chat.id}:${it.id}")
            }
            com.example.data.ActiveChatTracker.markMessagesSeen(
                context = null,
                chatId = chat.id,
                messages = unreadMsgList.map { it.id to it.serverTimestampMs }
            )
            viewModelScope.launch {
                repository.markMessagesRead(
                    chatId = chat.id,
                    uid = currentUserId,
                    messages = unreadMsgList,
                    isGroup = chat.isGroup,
                    participantIds = chat.participantIds
                ).onFailure {
                    unreadMsgList.forEach { markedReadMsgIds.remove("${chat.id}:${it.id}") }
                }
            }
        }

        // 2. Advance room-level readCursors / lastReadAt / deliveryCursors / unreadCount in real time
        val latestIncomingMsgTs = messages
            .asSequence()
            .filter { !it.isSystemMessage && it.senderId.isNotBlank() && it.senderId != currentUserId }
            .maxOfOrNull { it.serverTimestampMs.takeIf { ts -> ts > 0L } ?: it.createdAt?.toDate()?.time ?: 0L }
            ?: 0L
        val isLastIncoming = chat.lastMessageSenderId.isNotBlank() &&
            chat.lastMessageSenderId != currentUserId &&
            chat.lastMessageSenderId != ChatSchemaConstants.SYSTEM_SENDER_ID
        val latestIncomingChatTs = if (isLastIncoming) {
            maxOf(chat.lastMessageTimestampMs, chat.lastMessageAt?.toDate()?.time ?: 0L)
        } else {
            0L
        }
        val targetTs = maxOf(latestIncomingMsgTs, latestIncomingChatTs)
        val remoteReadCursor = chat.readTimestampMsFor(currentUserId)
        val localReadCursor = syncedReadCursors[chat.id] ?: 0L
        val otherRecipientsForLast = chat.participantIds.filter {
            it.isNotBlank() && it != chat.lastMessageSenderId
        }
        val allOthersReadLast = isLastIncoming && (
            !chat.isGroup || (
                otherRecipientsForLast.isNotEmpty() && otherRecipientsForLast.all { uid ->
                    uid == currentUserId || (targetTs > 0L && chat.readTimestampMsFor(uid) >= targetTs)
                }
            )
        )
        if (targetTs > 0L && (targetTs > remoteReadCursor || (allOthersReadLast && !chat.lastMessageStatus.equals("read", ignoreCase = true))) && targetTs >= localReadCursor) {
            val alreadySyncedSame = targetTs == localReadCursor &&
                (!allOthersReadLast || chat.lastMessageStatus.equals("read", ignoreCase = true))
            if (!alreadySyncedSame) {
                syncedReadCursors[chat.id] = targetTs
                if (targetTs > (syncedDeliveryCursors[chat.id] ?: 0L)) {
                    syncedDeliveryCursors[chat.id] = targetTs
                }
                suppressUnreadBriefly(chat.id)
                com.example.data.ActiveChatTracker.markChatRead(
                    context = null,
                    chatId = chat.id,
                    readAtMs = targetTs
                )
                com.example.data.AppPreloader.patchChatReadLocally(
                    chatId = chat.id,
                    uid = currentUserId,
                    readAtMs = targetTs,
                    markLastMessageRead = allOthersReadLast
                )
                viewModelScope.launch {
                    repository.markChatRead(
                        chatId = chat.id,
                        uid = currentUserId,
                        timestampMs = targetTs,
                        markLastMessageRead = allOthersReadLast
                    ).onFailure {
                        if (syncedReadCursors[chat.id] == targetTs) {
                            syncedReadCursors.remove(chat.id)
                        }
                    }
                }
            }
        } else if (chat.unreadCountFor(currentUserId) > 0 && targetTs == 0L) {
            val fallbackTs = System.currentTimeMillis()
            suppressUnreadBriefly(chat.id)
            com.example.data.ActiveChatTracker.markChatRead(
                context = null,
                chatId = chat.id,
                readAtMs = fallbackTs
            )
            com.example.data.AppPreloader.patchChatReadLocally(
                chatId = chat.id,
                uid = currentUserId,
                readAtMs = fallbackTs,
                markLastMessageRead = isLastIncoming && !chat.isGroup
            )
            viewModelScope.launch {
                repository.markChatRead(
                    chatId = chat.id,
                    uid = currentUserId,
                    timestampMs = fallbackTs,
                    markLastMessageRead = isLastIncoming && !chat.isGroup
                )
            }
        }
    }

    /**
     * Marks an unlocked chat read directly from quick actions (e.g. Glyph Notification Peek Sheet).
     * Dismissing a notification from the Glyph strip NEVER invokes this method.
     */
    fun markChatRoomRead(chatId: String) {
        val cleanId = chatId.trim()
        if (cleanId.isBlank() || currentUserId.isBlank()) return
        val room = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == cleanId } ?: return
        val latestTs = maxOf(room.effectiveSortTimestampMs, System.currentTimeMillis())
        val isLastIncoming = room.lastMessageSenderId.isNotBlank() &&
            room.lastMessageSenderId != currentUserId &&
            room.lastMessageSenderId != ChatSchemaConstants.SYSTEM_SENDER_ID
        val markLastRead = isLastIncoming && !room.isGroup
        suppressUnreadBriefly(cleanId)
        com.example.data.ActiveChatTracker.markChatRead(
            context = null,
            chatId = cleanId,
            readAtMs = latestTs
        )
        com.example.data.AppPreloader.patchChatReadLocally(
            chatId = cleanId,
            uid = currentUserId,
            readAtMs = latestTs,
            markLastMessageRead = markLastRead
        )
        viewModelScope.launch {
            repository.markChatRead(
                chatId = cleanId,
                uid = currentUserId,
                timestampMs = latestTs,
                markLastMessageRead = markLastRead
            )
        }
    }

    private fun syncUserProfileOnce() {
        val firebaseUser = Firebase.auth.currentUser ?: return
        if (firebaseUser.uid != currentUserId) return
        viewModelScope.launch {
            repository.upsertUserOnLogin(firebaseUser)
                .onSuccess { syncedProfile ->
                    com.example.data.AppPreloader.updateCachedProfile(syncedProfile)
                    markRemoteProfileLoaded()
                }
                .onFailure { err ->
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
        val hasCachedUsers = _worldState.value.users.isNotEmpty()
        if (!com.example.data.NetworkMonitor.isOnline.value && hasCachedUsers) {
            _worldState.update { it.copy(isLoadingInitial = false, errorMessage = null) }
            return
        }
        worldLastVisible = null
        viewModelScope.launch {
            _worldState.update {
                it.copy(
                    isLoadingInitial = it.users.isEmpty(),
                    errorMessage = null
                )
            }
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
                _worldState.update { state ->
                    state.copy(
                        isLoadingInitial = false,
                        errorMessage = if (state.users.isEmpty()) msg else null
                    )
                }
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
                if (ConnectionRepository.isCurrentUserAdmin(me) &&
                    chatRequestsByPeerUid.value[target.uid]?.isAccepted != true
                ) {
                    launch {
                        connectionRepository.ensureAcceptedByAdmin(
                            adminUid = currentUserId,
                            targetUid = target.uid
                        )
                    }
                }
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

    fun onAppForegroundChanged(inForeground: Boolean) {
        if (inForeground) {
            repository.touchUserPresence(currentUserId)
        } else {
            clearTypingStatus()
            repository.markUserBackgroundOffline(currentUserId)
        }
    }

    fun setChatScreenResumed(resumed: Boolean) {
        _isChatForegroundResumed.value = resumed
        val activeId = _selectedChatId.value?.takeIf { it.isNotBlank() }
        if (resumed) {
            repository.touchUserPresence(currentUserId)
            if (activeId != null) {
                val myDisplayName = currentUserProfile.value?.displayName
                    ?.ifBlank { currentUserProfile.value?.username.orEmpty() }
                    .orEmpty()
                repository.setInChatStatus(activeId, currentUserId, myDisplayName, inChat = true)
            }
        } else {
            clearTypingStatus()
        }
    }

    fun clearTypingStatus(
        chatId: String? = _selectedChatId.value,
        keepInChat: Boolean = false
    ) {
        typingClearJob?.cancel()
        typingClearJob = null
        lastTypingWriteAtMs = 0L
        lastTypingWriteChatId = null
        val targetChatId = chatId?.takeIf { it.isNotBlank() } ?: return
        val myDisplayName = if (keepInChat) {
            currentUserProfile.value?.displayName
                ?.ifBlank { currentUserProfile.value?.username.orEmpty() }
                .orEmpty()
        } else {
            ""
        }
        repository.setTypingStatus(
            chatId = targetChatId,
            uid = currentUserId,
            displayName = myDisplayName,
            isTyping = false,
            keepInChat = keepInChat
        )
    }

    fun selectChat(chatId: String?) {
        val previousChatId = _selectedChatId.value
        if (previousChatId == chatId) return
        if (previousChatId != null) {
            clearTypingStatus(previousChatId)
            com.example.data.ChatLockManager.relockSession(previousChatId)
            val text = if (_editingTarget.value != null) beforeEdit else _composerText.value
            if (text.isNotEmpty() && previousChatId !in _locallyDeletedChatIds.value) {
                drafts[previousChatId] = text
            }
        }
        beforeEdit = ""
        val restored = chatId?.let { drafts.remove(it) }.orEmpty()
        draftIds.value = drafts.keys.toSet()
        activeUploadJob?.cancel()
        activeUploadJob = null
        lastFailedMediaBatch = null
        retryMediaSave = null
        _uploadState.value = MediaUploadState()
        olderPageJob?.cancel()
        oldestLoadedCursor = null
        visibleLatest.value = null
        _selectedChatId.value = chatId
        if (!chatId.isNullOrBlank()) {
            FeedbackManager.warmUpChatAudio()
            repository.touchUserPresence(currentUserId)
            val myDisplayName = currentUserProfile.value?.displayName
                ?.ifBlank { currentUserProfile.value?.username.orEmpty() }
                .orEmpty()
            repository.setInChatStatus(chatId, currentUserId, myDisplayName, inChat = true)
        }
        _olderMessages.value = emptyList()
        _pendingMessages.value = emptyList()
        _isLoadingOlder.value = false
        _exhaustedOlder.value = false
        _replyTarget.value = null
        _editingTarget.value = null
        _composerText.value = restored
    }

    suspend fun prepareForSignOut() {
        drafts.clear()
        draftIds.value = emptySet()
        beforeEdit = ""
        _composerText.value = ""
        _isChatForegroundResumed.value = false
        clearTypingStatus()
        activeUploadJob?.cancel()
        retryMediaSave = null
        lastFailedMediaBatch = null
        _uploadState.value = MediaUploadState()
        _selectedChatId.value = null
        com.example.data.ChatLockManager.stopObserving()
        _olderMessages.value = emptyList()
        _pendingMessages.value = emptyList()
        _replyTarget.value = null
        _editingTarget.value = null
        repository.stopUserPresence(currentUserId)
    }

    fun updateComposerText(newText: String, targetChatId: String? = _selectedChatId.value) {
        if (newText.length <= ChatSchemaConstants.MAX_MESSAGE_LENGTH) {
            val chatId = targetChatId?.takeIf { it.isNotBlank() } ?: _selectedChatId.value
            if (chatId != null && _selectedChatId.value != null && chatId != _selectedChatId.value) {
                return
            }
            _composerText.value = newText
            if (chatId.isNullOrBlank()) return
            val room = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
                ?: activeChat.value?.takeIf { it.id == chatId }
            if (room != null && !room.isGroup && !room.isDemoChat) {
                val otherUid = room.participantIds.firstOrNull { it != currentUserId }.orEmpty()
                if (otherUid.isNotBlank() && isBlockedWith(otherUid)) {
                    clearTypingStatus(chatId)
                    return
                }
            }
            typingClearJob?.cancel()
            val myDisplayName = currentUserProfile.value?.displayName
                ?.ifBlank { currentUserProfile.value?.username.orEmpty() }
                .orEmpty()
            if (newText.isBlank()) {
                lastTypingWriteAtMs = 0L
                lastTypingWriteChatId = null
                repository.setTypingStatus(
                    chatId = chatId,
                    uid = currentUserId,
                    displayName = myDisplayName,
                    isTyping = false,
                    keepInChat = _isChatForegroundResumed.value && _selectedChatId.value == chatId
                )
            } else {
                val now = System.currentTimeMillis()
                val shouldPublish = lastTypingWriteChatId != chatId || (now - lastTypingWriteAtMs) >= 2_500L
                if (shouldPublish) {
                    lastTypingWriteAtMs = now
                    lastTypingWriteChatId = chatId
                    repository.setTypingStatus(
                        chatId = chatId,
                        uid = currentUserId,
                        displayName = myDisplayName,
                        isTyping = true
                    )
                }
                typingClearJob = viewModelScope.launch {
                    delay(2_800L)
                    lastTypingWriteAtMs = 0L
                    lastTypingWriteChatId = null
                    repository.setTypingStatus(
                        chatId = chatId,
                        uid = currentUserId,
                        displayName = myDisplayName,
                        isTyping = false,
                        keepInChat = _isChatForegroundResumed.value && _selectedChatId.value == chatId
                    )
                }
            }
        }
    }

    fun startReply(message: ChatMessage) {
        if (message.deleted) return
        if (_editingTarget.value != null) cancelEditing()
        _replyTarget.value = message
    }

    fun cancelReply() {
        _replyTarget.value = null
    }

    fun startEditing(message: ChatMessage) {
        if (!message.canBeEditedBy(currentUserId)) return
        _replyTarget.value = null
        if (_editingTarget.value == null) beforeEdit = _composerText.value
        _editingTarget.value = message
        _composerText.value = message.text
    }

    fun cancelEditing() {
        if (_editingTarget.value == null) return
        _editingTarget.value = null
        _composerText.value = beforeEdit
        beforeEdit = ""
    }

    fun cancelUpload() {
        val wasUploading = _uploadState.value.isUploading
        activeUploadJob?.cancel()
        activeUploadJob = null
        lastFailedMediaBatch = null
        retryMediaSave = null
        _uploadState.value = MediaUploadState()
        if (wasUploading) {
            _snackbarEvents.tryEmit("Upload cancelled")
        }
    }

    fun retryLastFailedMediaUpload(context: Context) {
        if (_uploadState.value.isUploading || !_uploadState.value.canRetry) return
        retryMediaSave?.let { save ->
            retryMediaSave = null
            activeUploadJob = viewModelScope.launch { save() }
            return
        }
        val failed = lastFailedMediaBatch ?: return
        lastFailedMediaBatch = null
        retryMediaSave = null
        _uploadState.value = MediaUploadState()
        sendMediaBatch(context = context, items = failed.first, caption = failed.second)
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
        val chat = activeChat.value ?: return
        if (message.isDeletedEffective || message.isSystemMessage) return
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(currentUserProfile.value)
        if (!chat.canPinMessages(currentUserId, isSuperAdmin)) {
            _snackbarEvents.tryEmit("Only group admins can pin messages.")
            return
        }
        val actorName = currentUserProfile.value?.displayName?.ifBlank { currentUserProfile.value?.username.orEmpty() }
            ?: "Someone"
        viewModelScope.launch {
            repository.pinMessage(
                chatId = chat.id,
                messageId = message.id,
                snippet = message.previewSnippet(),
                senderName = message.senderName,
                actorName = actorName,
                isGroup = chat.isGroup
            ).onSuccess {
                _snackbarEvents.tryEmit("Message pinned")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't pin message")
            }
        }
    }

    fun unpinMessage() {
        val chat = activeChat.value ?: return
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(currentUserProfile.value)
        if (!chat.canPinMessages(currentUserId, isSuperAdmin)) {
            _snackbarEvents.tryEmit("Only group admins can unpin messages.")
            return
        }
        viewModelScope.launch {
            repository.pinMessage(chatId = chat.id, messageId = null, snippet = null, senderName = null)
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

    private var gifSearchJob: Job? = null

    fun openGifPicker() {
        val currentState = _gifPickerState.value
        val configured = gifRepository.isConfigured
        _gifPickerState.update {
            it.copy(
                isOpen = true,
                isGiphyConfigured = configured,
                errorMessage = null
            )
        }
        loadGifs(
            query = currentState.query,
            category = currentState.selectedCategory,
            debounceMs = 0L,
            forceRefresh = false
        )
    }

    fun closeGifPicker() {
        gifSearchJob?.cancel()
        _gifPickerState.update { it.copy(isOpen = false, isLoading = false) }
    }

    fun updateGifQuery(query: String) {
        val currentCategory = _gifPickerState.value.selectedCategory
        _gifPickerState.update {
            it.copy(
                query = query,
                errorMessage = null
            )
        }
        loadGifs(
            query = query,
            category = currentCategory,
            debounceMs = if (query.isBlank()) 0L else 350L,
            forceRefresh = false
        )
    }

    fun selectGifCategory(category: String) {
        _gifPickerState.update {
            it.copy(
                selectedCategory = category,
                query = "",
                errorMessage = null
            )
        }
        loadGifs(
            query = "",
            category = category,
            debounceMs = 0L,
            forceRefresh = false
        )
    }

    fun retryGifFetch() {
        val current = _gifPickerState.value
        loadGifs(
            query = current.query,
            category = current.selectedCategory,
            debounceMs = 0L,
            forceRefresh = true
        )
    }

    private fun loadGifs(
        query: String,
        category: String,
        debounceMs: Long,
        forceRefresh: Boolean
    ) {
        gifSearchJob?.cancel()
        val configured = gifRepository.isConfigured
        if (!configured) {
            _gifPickerState.update {
                it.copy(
                    isGiphyConfigured = false,
                    isLoading = false,
                    items = emptyList(),
                    errorMessage = "GIF API key not configured. Add GIPHY_API_KEY in Secrets or use the Stickers tab."
                )
            }
            return
        }

        val trimmedQuery = query.trim()
        val cacheKey = when {
            trimmedQuery.isNotBlank() -> "q:$trimmedQuery"
            category.equals(GifRepository.CATEGORY_TRENDING, ignoreCase = true) -> "__trending__"
            else -> when (category.lowercase()) {
                "reactions" -> "q:reaction"
                "funny" -> "q:funny"
                "gaming" -> "q:gaming gg"
                "love" -> "q:love heart"
                else -> "q:$category"
            }
        }
        if (!forceRefresh) {
            gifRepository.getCached(cacheKey)?.let { cached ->
                _gifPickerState.update {
                    it.copy(
                        isGiphyConfigured = true,
                        isLoading = false,
                        errorMessage = null,
                        items = cached
                    )
                }
                return
            }
        }

        gifSearchJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            _gifPickerState.update {
                it.copy(
                    isGiphyConfigured = true,
                    isLoading = true,
                    errorMessage = null
                )
            }
            val result = if (trimmedQuery.isNotBlank()) {
                gifRepository.searchGifs(trimmedQuery, forceRefresh = forceRefresh)
            } else {
                gifRepository.fetchByCategory(category, forceRefresh = forceRefresh)
            }
            result.onSuccess { gifs ->
                _gifPickerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        items = gifs
                    )
                }
            }.onFailure { err ->
                _gifPickerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Couldn't load GIFs right now."
                    )
                }
            }
        }
    }

    private var olderPageJob: Job? = null

    fun loadOlderMessages() {
        val chatId = _selectedChatId.value ?: return
        val cursor = oldestLoadedCursor ?: return
        if (_isLoadingOlder.value || _exhaustedOlder.value) return

        olderPageJob = viewModelScope.launch {
            _isLoadingOlder.value = true
            val result = repository.loadOlderMessages(chatId, cursor)
            if (chatId != _selectedChatId.value) return@launch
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

    fun sendMessage(targetChatId: String? = _selectedChatId.value) {
        val chatId = targetChatId?.takeIf { it.isNotBlank() } ?: _selectedChatId.value ?: return
        if (_selectedChatId.value != null && chatId != _selectedChatId.value) return
        val currentRoom = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
            ?: activeChat.value?.takeIf { it.id == chatId }
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(currentUserProfile.value)
        if (currentRoom != null && !currentRoom.canSendMessages(currentUserId, isSuperAdmin)) {
            FeedbackManager.dispatchUi(com.example.data.feedback.FeedbackEventKind.UI_VALIDATION_FAIL, id = "send_perm_denied")
            _snackbarEvents.tryEmit("Only group admins can send messages.")
            return
        }
        if (currentRoom != null && !currentRoom.isGroup && !currentRoom.isDemoChat) {
            val otherUid = currentRoom.participantIds.firstOrNull { it != currentUserId }.orEmpty()
            if (otherUid.isNotBlank() && isBlockedWith(otherUid)) {
                FeedbackManager.dispatchUi(com.example.data.feedback.FeedbackEventKind.UI_VALIDATION_FAIL, id = "send_blocked")
                _snackbarEvents.tryEmit("You can't send messages to this user.")
                return
            }
        }
        val text = _composerText.value.trim()
        if (text.isEmpty()) return

        clearTypingStatus(
            chatId = chatId,
            keepInChat = _isChatForegroundResumed.value && _selectedChatId.value == chatId
        )

        val editing = _editingTarget.value
        if (editing != null) {
            if (!MessageEditValidator.isValidEdit(editing.text, text)) {
                cancelEditing()
                return
            }
            val isLatest = activeMessagesState.value.messages.lastOrNull { !it.isSendingLocal && !it.isFailedLocal }?.id == editing.id
            cancelEditing()
            FeedbackManager.dispatchUi(com.example.data.feedback.FeedbackEventKind.MSG_EDIT_COMMIT, id = "edit_${editing.id}")
            val isOnlineNow = com.example.data.NetworkMonitor.isOnline.value
            if (isOnlineNow) {
                _isSending.value = true
            }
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
        val otherParticipantIds = currentRoom?.participantIds.orEmpty()
        val mentionedUids = if (currentRoom?.isGroup == true) {
            extractMentionedUids(text, currentRoom)
        } else {
            emptyList()
        }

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
            mentions = mentionedUids,
            isPendingLocal = true,
            deliveryStatus = MessageDeliveryStatus.SENDING
        )

        // Clear input & reply immediately on Frame 0 so UI never lags on send
        _composerText.value = ""
        _replyTarget.value = null
        _pendingMessages.update { it + optimisticMessage }
        bumpChatOptimistically(
            chatId = chatId,
            previewText = text,
            senderId = sender.uid
        )
        FeedbackManager.playMessageSent(clientMessageId = messageId, conversationId = chatId)
        _recentlySentMessageIds.update { it + messageId }
        viewModelScope.launch {
            delay(750L)
            _recentlySentMessageIds.update { it - messageId }
        }

        // Refresh live presence & immediately mark all unread incoming messages in this chat as read
        repository.touchUserPresence(currentUserId)
        val currentRoomForRead = activeChat.value?.takeIf { it.id == chatId }
        if (currentRoomForRead != null) {
            markIncomingMessagesReadForChat(
                chat = currentRoomForRead,
                messages = activeMessagesState.value.messages
            )
        }

        commitOptimisticMessage(
            chatId = chatId,
            message = optimisticMessage,
            otherParticipantIds = otherParticipantIds
        )
    }

    private fun extractMentionedUids(text: String, room: ChatRoom): List<String> {
        val matches = Regex("@([A-Za-z0-9_]{2,24})").findAll(text)
            .map { it.groupValues[1].lowercase(Locale.US) }
            .toSet()
        if (matches.isEmpty()) return emptyList()
        return room.participantInfo.entries.mapNotNull { (uid, summary) ->
            val handle = summary.username.trim().lowercase(Locale.US)
            val firstWord = summary.displayName.trim().substringBefore(" ").lowercase(Locale.US)
            if ((handle.isNotBlank() && handle in matches) || (firstWord.isNotBlank() && firstWord in matches)) {
                uid
            } else {
                null
            }
        }.distinct()
    }

    private fun commitOptimisticMessage(
        chatId: String,
        message: ChatMessage,
        otherParticipantIds: List<String>
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.sendRichMessage(
                chatId = chatId,
                senderId = message.senderId,
                senderName = message.senderName,
                type = message.messageType,
                text = message.text,
                mediaUrl = message.mediaUrl,
                mediaItems = message.mediaItems.takeIf { it.isNotEmpty() },
                thumbnailUrl = message.thumbnailUrl,
                replyTo = message.replyTo,
                otherParticipantIds = otherParticipantIds,
                messageId = message.id,
                forwarded = message.forwarded,
                mentions = message.mentions
            )
            result.onSuccess { sentId ->
                // Transition optimistic bubble smoothly from SENDING -> SENT in place; live snapshot deduplicates by stable ID with zero jump
                _pendingMessages.update { list ->
                    list.map { item ->
                        if (item.id == message.id) {
                            item.copy(
                                isPendingLocal = false,
                                deliveryStatus = MessageDeliveryStatus.SENT
                            )
                        } else {
                            item
                        }
                    }
                }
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

    fun retryFailedMessage(messageId: String, targetChatId: String? = _selectedChatId.value) {
        val chatId = targetChatId?.takeIf { it.isNotBlank() } ?: _selectedChatId.value ?: return
        if (_selectedChatId.value != null && chatId != _selectedChatId.value) return
        val failed = _pendingMessages.value.firstOrNull { it.id == messageId && it.isFailedLocal } ?: return
        val room = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
            ?: activeChat.value?.takeIf { it.id == chatId }
        _pendingMessages.update { list -> OptimisticMessageMerger.markSending(list, messageId) }
        commitOptimisticMessage(
            chatId = chatId,
            message = failed.copy(
                isPendingLocal = true,
                deliveryStatus = MessageDeliveryStatus.SENDING
            ),
            otherParticipantIds = room?.participantIds.orEmpty()
        )
    }

    fun sendGameInviteToChat(
        chatId: String,
        gameType: String,
        roomCode: String,
        roomId: String = roomCode,
        metaLabel: String = ""
    ) {
        val cleanCode = roomCode.trim().uppercase()
        val cleanRoomId = roomId.trim().uppercase().ifBlank { cleanCode }
        if (chatId.isBlank() || cleanCode.isBlank()) return
        val normalizedGameType = GameInviteCodec.normalizeGameType(gameType)
        val cleanMeta = metaLabel.trim()
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val targetChat = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
        val fallbackPreview = GameInviteCodec.buildFallbackPreview(
            gameType = normalizedGameType,
            roomCode = cleanCode,
            metaLabel = cleanMeta
        )
        val gameName = GameInviteCodec.displayNameFor(normalizedGameType)
        bumpChatOptimistically(
            chatId = chatId,
            previewText = fallbackPreview,
            senderId = sender.uid
        )
        viewModelScope.launch {
            repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.GAME_INVITE,
                text = fallbackPreview,
                replyTo = null,
                otherParticipantIds = targetChat?.participantIds.orEmpty(),
                gameType = normalizedGameType,
                roomCode = cleanCode,
                roomId = cleanRoomId,
                hostUid = sender.uid,
                metaLabel = cleanMeta.ifBlank { null }
            ).onSuccess {
                _snackbarEvents.tryEmit("$gameName invite sent to ${targetChat?.displayTitle(currentUserId) ?: "chat"}!")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't send $gameName invite")
            }
        }
    }

    fun sendLudoInviteToChat(chatId: String, roomCode: String, metaLabel: String = "") {
        sendGameInviteToChat(
            chatId = chatId,
            gameType = GameInviteCodec.TYPE_LUDO,
            roomCode = roomCode,
            roomId = roomCode,
            metaLabel = metaLabel
        )
    }

    fun sendTruthDareChallengeMessage(chatId: String, encodedText: String) {
        val cleanText = encodedText.trim()
        if (chatId.isBlank() || cleanText.isBlank()) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val targetChat = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
        viewModelScope.launch {
            repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.TEXT,
                text = cleanText,
                replyTo = null,
                otherParticipantIds = targetChat?.participantIds.orEmpty()
            ).onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't post challenge card")
            }
        }
    }

    fun sendTruthDareLeaderboardMessage(chatId: String, encodedLeaderboardText: String) {
        val cleanText = encodedLeaderboardText.trim()
        if (chatId.isBlank() || cleanText.isBlank()) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val targetChat = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
        viewModelScope.launch {
            repository.sendRichMessage(
                chatId = chatId,
                senderId = sender.uid,
                senderName = sender.displayName,
                type = MessageType.TD_LEADERBOARD,
                text = cleanText,
                replyTo = null,
                otherParticipantIds = targetChat?.participantIds.orEmpty()
            ).onSuccess {
                _snackbarEvents.tryEmit("Leaderboard saved to Group Chat!")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't save leaderboard card")
            }
        }
    }

    fun sendSnakesInviteToChat(chatId: String, roomCode: String, metaLabel: String = "") {
        sendGameInviteToChat(
            chatId = chatId,
            gameType = GameInviteCodec.TYPE_SNAKES,
            roomCode = roomCode,
            roomId = roomCode,
            metaLabel = metaLabel
        )
    }

    fun sendChessInviteToChat(chatId: String, roomCode: String, metaLabel: String = "") {
        sendGameInviteToChat(
            chatId = chatId,
            gameType = GameInviteCodec.TYPE_CHESS,
            roomCode = roomCode,
            roomId = roomCode,
            metaLabel = metaLabel
        )
    }

    fun sendDotsInviteToChat(chatId: String, roomCode: String, metaLabel: String = "") {
        sendGameInviteToChat(
            chatId = chatId,
            gameType = GameInviteCodec.TYPE_DOTS,
            roomCode = roomCode,
            roomId = roomCode,
            metaLabel = metaLabel
        )
    }

    fun sendStrikePitchInviteToChat(chatId: String, roomCode: String, metaLabel: String = "") {
        val cleanCode = com.example.strikepitch.StrikePitchRepository.normalizeCode(roomCode)
        sendGameInviteToChat(
            chatId = chatId,
            gameType = GameInviteCodec.TYPE_STRIKE,
            roomCode = cleanCode,
            roomId = com.example.strikepitch.StrikePitchRepository.roomKey(cleanCode),
            metaLabel = metaLabel
        )
    }

    fun sendTicTacToeInviteToChat(chatId: String, roomCode: String, metaLabel: String = "") {
        val cleanCode = com.example.tictactoe.TicTacToeRepository.normalizeCode(roomCode)
        sendGameInviteToChat(
            chatId = chatId,
            gameType = GameInviteCodec.TYPE_TICTACTOE,
            roomCode = cleanCode,
            roomId = com.example.tictactoe.TicTacToeRepository.roomKey(cleanCode),
            metaLabel = metaLabel
        )
    }

    fun sendPhotoUri(context: Context, uri: Uri) {
        sendPhotoUris(context, listOf(uri))
    }

    fun sendPhotoUris(context: Context, uris: List<Uri>) {
        val drafts = uris.take(10).map { PendingMediaDraft(uri = it, isVideo = false) }
        sendMediaBatch(context = context, items = drafts, caption = _composerText.value.trim())
    }

    fun sendVideoUri(context: Context, uri: Uri) {
        sendMediaBatch(
            context = context,
            items = listOf(PendingMediaDraft(uri = uri, isVideo = true)),
            caption = _composerText.value.trim()
        )
    }

    fun sendMediaBatch(
        context: Context,
        items: List<PendingMediaDraft>,
        caption: String
    ) {
        val chatId = _selectedChatId.value ?: return
        val capped = items.take(10)
        if (capped.isEmpty() || _uploadState.value.isUploading) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()
        val cleanCaption = caption.trim()
        val originalDraft = _composerText.value
        val originalReply = _replyTarget.value
        retryMediaSave = null
        lastFailedMediaBatch = null
        val otherUids = activeChat.value?.participantIds
            ?.filter { it.isNotBlank() && it != sender.uid }
            .orEmpty()

        activeUploadJob = viewModelScope.launch {
            FeedbackManager.playMessageSent(
                clientMessageId = "media_${capped.first().uri.toString().hashCode()}_${FeedbackManager.nextLocalId()}",
                conversationId = chatId
            )
            val total = capped.size
            val completedCount = AtomicInteger(0)
            val totalBytesCounter = java.util.concurrent.atomic.AtomicLong(0L)
            val firstFileNameRef = java.util.concurrent.atomic.AtomicReference("media.jpg")
            val firstErrorRef = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
            val semaphore = Semaphore(3)

            _uploadState.value = MediaUploadState(
                isUploading = true,
                progress = 0.06f,
                statusLabel = if (total > 1) "Preparing $total items…" else if (capped.first().isVideo) "Preparing video & poster…" else "Compressing photo…",
                previewUri = capped.first().uri
            )

            val uploadedItems: List<MediaItem?> = try {
                coroutineScope {
                    capped.mapIndexed { index, draft ->
                        async {
                            semaphore.withPermit {
                                if (firstErrorRef.get() != null) return@withPermit null
                                if (draft.isVideo) {
                                    val prepared = MediaProcessor.prepareVideoAndThumbnail(
                                        context = context,
                                        uri = draft.uri,
                                        maxBytes = minOf(storageService.maxVideoBytes, MediaProcessor.MAX_VIDEO_BYTES)
                                    ).getOrElse { err ->
                                        firstErrorRef.compareAndSet(null, err)
                                        return@withPermit null
                                    }
                                    if (index == 0) firstFileNameRef.set(prepared.fileName)
                                    totalBytesCounter.addAndGet(prepared.videoBytes.size.toLong())

                                    var thumbUrl = ""
                                    if (prepared.thumbnailBytes != null) {
                                        thumbUrl = storageService.uploadMedia(
                                            chatId = chatId,
                                            fileName = "thumb_${UUID.randomUUID().toString().take(8)}.jpg",
                                            contentType = "image/jpeg",
                                            bytes = prepared.thumbnailBytes,
                                            preferHeavyStorage = false
                                        ).getOrNull()?.publicUrl.orEmpty()
                                    }

                                    val uploadedVideo = storageService.uploadMedia(
                                        chatId = chatId,
                                        fileName = prepared.fileName,
                                        contentType = prepared.contentType,
                                        bytes = prepared.videoBytes,
                                        preferHeavyStorage = true,
                                        onProgress = { p ->
                                            if (total == 1 && chatId == _selectedChatId.value) {
                                                _uploadState.value = MediaUploadState(
                                                    isUploading = true,
                                                    progress = (0.18f + p * 0.78f).coerceIn(0.18f, 0.96f),
                                                    statusLabel = "Uploading video…",
                                                    previewUri = draft.uri
                                                )
                                            }
                                        }
                                    ).getOrElse { err ->
                                        firstErrorRef.compareAndSet(null, err)
                                        return@withPermit null
                                    }

                                    runCatching {
                                        MediaFileCache.preseedUrlBytes(
                                            context = context,
                                            rawUrl = uploadedVideo.publicUrl,
                                            defaultExt = "mp4",
                                            bytes = prepared.videoBytes
                                        )
                                    }

                                    val doneNow = completedCount.incrementAndGet()
                                    _uploadState.value = MediaUploadState(
                                        isUploading = true,
                                        progress = (doneNow.toFloat() / total.toFloat()).coerceIn(0.12f, 0.96f),
                                        statusLabel = if (total > 1) "Uploading $doneNow of $total…" else "Saving video…",
                                        previewUri = draft.uri
                                    )
                                    MediaItem(
                                        url = uploadedVideo.publicUrl,
                                        thumbnailUrl = thumbUrl,
                                        type = "video",
                                        width = prepared.width,
                                        height = prepared.height,
                                        durationMs = prepared.durationMs.takeIf { it > 0L } ?: draft.durationMs
                                    )
                                } else {
                                    val binary = MediaProcessor.compressImageUri(
                                        context = context,
                                        uri = draft.uri,
                                        maxDimension = 1440,
                                        jpegQuality = 82
                                    ).getOrElse { err ->
                                        firstErrorRef.compareAndSet(null, err)
                                        return@withPermit null
                                    }
                                    if (index == 0) firstFileNameRef.set(binary.fileName)
                                    totalBytesCounter.addAndGet(binary.bytes.size.toLong())

                                    val uploadedPhoto = storageService.uploadMedia(
                                        chatId = chatId,
                                        fileName = binary.fileName,
                                        contentType = binary.contentType,
                                        bytes = binary.bytes,
                                        preferHeavyStorage = false,
                                        onProgress = { p ->
                                            if (total == 1 && chatId == _selectedChatId.value) {
                                                _uploadState.value = MediaUploadState(
                                                    isUploading = true,
                                                    progress = (0.12f + p * 0.84f).coerceIn(0.12f, 0.96f),
                                                    statusLabel = "Uploading photo…",
                                                    previewUri = draft.uri
                                                )
                                            }
                                        }
                                    ).getOrElse { err ->
                                        firstErrorRef.compareAndSet(null, err)
                                        return@withPermit null
                                    }

                                    runCatching {
                                        MediaFileCache.preseedUrlBytes(
                                            context = context,
                                            rawUrl = uploadedPhoto.publicUrl,
                                            defaultExt = "jpg",
                                            bytes = binary.bytes
                                        )
                                    }

                                    val doneNow = completedCount.incrementAndGet()
                                    _uploadState.value = MediaUploadState(
                                        isUploading = true,
                                        progress = (doneNow.toFloat() / total.toFloat()).coerceIn(0.12f, 0.96f),
                                        statusLabel = if (total > 1) "Uploading $doneNow of $total…" else "Saving photo…",
                                        previewUri = draft.uri
                                    )
                                    MediaItem(
                                        url = uploadedPhoto.publicUrl,
                                        thumbnailUrl = "",
                                        type = "image",
                                        width = binary.width,
                                        height = binary.height,
                                        durationMs = 0L
                                    )
                                }
                            }
                        }
                    }.awaitAll()
                }
            } catch (ce: CancellationException) {
                throw ce
            }

            val uploadError = firstErrorRef.get()
            val cleanUploaded = uploadedItems.filterNotNull()
            if (uploadError != null || cleanUploaded.isEmpty()) {
                activeUploadJob = null
                lastFailedMediaBatch = capped to cleanCaption
                val friendlyError = if (!com.example.data.NetworkMonitor.isOnline.value) {
                    "No internet — tap Retry upload once back online"
                } else {
                    uploadError?.localizedMessage?.take(96) ?: "Upload paused — tap Retry upload"
                }
                _uploadState.value = MediaUploadState(
                    isUploading = false,
                    progress = 0f,
                    statusLabel = "Upload failed",
                    previewUri = capped.firstOrNull()?.uri,
                    failedError = friendlyError,
                    canRetry = true
                )
                val msg = if (uploadError != null) {
                    DiagnosticErrorFormatter.format(uploadError, "Media upload failed")
                } else {
                    "Couldn't upload selected media."
                }
                ActivityLogger.log(
                    eventType = ActivityLogEvent.UPLOAD_ERROR,
                    screen = "Conversation",
                    payload = mapOf("kind" to "media_batch", "chatId" to chatId, "error" to msg),
                    uidOverride = currentUserId
                )
                return@launch
            }
            lastFailedMediaBatch = null

            val allVideos = cleanUploaded.all { it.isVideo }
            val msgType = if (allVideos) MessageType.VIDEO else MessageType.IMAGE
            val primaryItem = cleanUploaded.first()
            val albumId = if (cleanUploaded.size > 1) "alb_${UUID.randomUUID().toString().take(10)}" else null

            val messageId = UUID.randomUUID().toString()
            val preview = capped.first().uri
            suspend fun saveUploaded() {
                if (chatId != _selectedChatId.value) return
                _uploadState.value = MediaUploadState(
                    isUploading = true, progress = .97f, statusLabel = "Sending...", previewUri = preview
                )
                val sendRes = repository.sendRichMessage(
                    messageId = messageId,
                    chatId = chatId,
                    senderId = sender.uid,
                    senderName = sender.displayName,
                    type = msgType,
                    text = cleanCaption,
                    mediaUrl = primaryItem.url,
                    mediaUrls = if (cleanUploaded.size > 1) cleanUploaded.map { it.url } else null,
                    mediaItems = cleanUploaded,
                    thumbnailUrl = cleanUploaded.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl,
                    mediaDurationMs = cleanUploaded.firstOrNull { it.isVideo && it.durationMs > 0L }?.durationMs,
                    albumId = albumId,
                    fileName = firstFileNameRef.get(),
                    fileSize = totalBytesCounter.get(),
                    durationSec = primaryItem.durationMs.takeIf { it > 0L }?.let { (it + 500L) / 1000L },
                    replyTo = reply,
                    otherParticipantIds = otherUids
                )
                if (chatId != _selectedChatId.value) return
                activeUploadJob = null
                sendRes.onSuccess { id ->
                    _uploadState.value = MediaUploadState()
                    bumpChatOptimistically(
                        chatId = chatId,
                        previewText = cleanCaption.ifBlank {
                            when {
                                cleanUploaded.size > 1 -> "${cleanUploaded.size} media items"
                                msgType == MessageType.VIDEO -> "Video"
                                else -> "Photo"
                            }
                        },
                        senderId = sender.uid
                    )
                    if (_composerText.value == originalDraft) _composerText.value = ""
                    if (_replyTarget.value == originalReply) _replyTarget.value = null
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.MEDIA_UPLOADED,
                        screen = "Conversation",
                        payload = mapOf(
                            "chatId" to chatId,
                            "messageId" to id,
                            "type" to msgType.wireValue,
                            "count" to cleanUploaded.size,
                            "bytes" to totalBytesCounter.get()
                        ),
                        uidOverride = currentUserId
                    )
                    maybeTriggerAriaReply(
                        chatId,
                        msgType,
                        cleanCaption.ifBlank {
                            when {
                                cleanUploaded.size > 1 -> "${cleanUploaded.size} media items"
                                msgType == MessageType.VIDEO -> "Video"
                                else -> "Photo"
                            }
                        },
                        id,
                        null
                    )
                }.onFailure { err ->
                    retryMediaSave = { saveUploaded() }
                    _uploadState.value = MediaUploadState(
                        previewUri = preview, statusLabel = "Message not sent",
                        failedError = "Files uploaded. Retry to send your message.", canRetry = true
                    )
                    reportExactError("Save media message failed", err)
                }
            }
            saveUploaded()
        }
    }

    fun sendDocumentUri(context: Context, uri: Uri) {
        val chatId = _selectedChatId.value ?: return
        if (_uploadState.value.isUploading) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val reply = buildCurrentReplyPreview()

        activeUploadJob = viewModelScope.launch {
            FeedbackManager.playMessageSent(
                clientMessageId = "doc_${uri.toString().hashCode()}_${FeedbackManager.nextLocalId()}",
                conversationId = chatId
            )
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
                    if (chatId != _selectedChatId.value) return@uploadMedia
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
                bumpChatOptimistically(chatId = chatId, previewText = prepared.fileName, senderId = sender.uid)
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

        activeUploadJob = viewModelScope.launch {
            FeedbackManager.playMessageSent(
                clientMessageId = "doodle_${FeedbackManager.nextLocalId()}",
                conversationId = chatId
            )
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
                    if (chatId != _selectedChatId.value) return@uploadMedia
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
                bumpChatOptimistically(chatId = chatId, previewText = "Doodle", senderId = sender.uid)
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

        activeUploadJob = viewModelScope.launch {
            FeedbackManager.playMessageSent(
                clientMessageId = "voice_${audioFile.name}",
                conversationId = chatId
            )
            try {
                _uploadState.value = MediaUploadState(true, 0.1f, "Uploading voice note…")
                val fileSizeBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    if (!audioFile.exists() || audioFile.length() <= 0L) {
                        throw IllegalStateException("Recorded voice note file is missing or empty (${audioFile.name}).")
                    }
                    audioFile.length()
                }
                if (fileSizeBytes <= 0L) {
                    _uploadState.value = MediaUploadState()
                    reportExactError("Read voice note failed", IllegalStateException("Voice note file had 0 bytes."))
                    return@launch
                }
                val uploaded = storageService.uploadFileStream(
                    chatId = chatId,
                    objectPath = "chats/$chatId/voice/${System.currentTimeMillis()}_${audioFile.name}",
                    file = audioFile,
                    contentType = "audio/mp4",
                    onProgress = { p ->
                        if (chatId != _selectedChatId.value) return@uploadFileStream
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
                    fileSize = fileSizeBytes,
                    durationSec = durationSec.toLong(),
                    replyTo = reply
                )
                _uploadState.value = MediaUploadState()
                sendRes.onSuccess { id ->
                    bumpChatOptimistically(chatId = chatId, previewText = "Voice note", senderId = sender.uid)
                    maybeTriggerAriaReply(chatId, MessageType.AUDIO, "Voice note", id, null)
                }.onFailure { err ->
                    reportExactError("Save voice note failed", err)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                _uploadState.value = MediaUploadState()
                reportExactError("Voice note failed", err)
            } finally {
                runCatching { audioFile.delete() }
            }
        }
    }

    // Isolated upload state for Video Notes so HomeScreen never re-renders on progress ticks.
    private val _videoNoteUploadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val videoNoteUploadProgress: StateFlow<Map<String, Float>> = _videoNoteUploadProgress.asStateFlow()

    private val _videoNoteUploadFailed = MutableStateFlow<Set<String>>(emptySet())
    val videoNoteUploadFailed: StateFlow<Set<String>> = _videoNoteUploadFailed.asStateFlow()

    private val _pendingVideoNoteMessages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val pendingVideoNoteMessages: StateFlow<Map<String, List<ChatMessage>>> = _pendingVideoNoteMessages.asStateFlow()

    private data class LocalVideoNotePayload(
        val chatId: String,
        val result: com.example.video.VideoNoteCaptureResult,
        val reply: ReplyPreview?
    )
    private val localVideoNoteCache = java.util.concurrent.ConcurrentHashMap<String, LocalVideoNotePayload>()

    fun sendVideoNote(result: com.example.video.VideoNoteCaptureResult) {
        val chatId = _selectedChatId.value ?: return
        val reply = buildCurrentReplyPreview()
        _replyTarget.value = null
        val payload = LocalVideoNotePayload(chatId = chatId, result = result, reply = reply)
        localVideoNoteCache[result.clientTempId] = payload

        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val optimisticMsg = ChatMessage(
            id = result.clientTempId,
            senderId = sender.uid,
            senderName = sender.displayName,
            type = MessageType.VIDEO_NOTE.wireValue,
            mediaUrl = result.videoFile.toURI().toString(),
            thumbnailUrl = result.posterFile?.toURI()?.toString(),
            mediaThumbnailUrl = result.posterFile?.toURI()?.toString().orEmpty(),
            mediaDurationMs = result.durationMs,
            durationSec = (result.durationMs + 500L) / 1000L,
            facing = result.facing.wireValue,
            clientTempId = result.clientTempId,
            createdAt = com.google.firebase.Timestamp.now(),
            replyTo = reply,
            isPendingLocal = true,
            deliveryStatus = MessageDeliveryStatus.SENDING
        )
        val currentForChat = _pendingVideoNoteMessages.value[chatId].orEmpty()
        _pendingVideoNoteMessages.value = _pendingVideoNoteMessages.value + (chatId to (currentForChat + optimisticMsg))
        launchVideoNoteUpload(payload)
    }

    fun retryVideoNoteUpload(clientTempId: String) {
        val payload = localVideoNoteCache[clientTempId] ?: return
        _videoNoteUploadFailed.value = _videoNoteUploadFailed.value - clientTempId
        launchVideoNoteUpload(payload)
    }

    private fun launchVideoNoteUpload(payload: LocalVideoNotePayload) {
        val result = payload.result
        val chatId = payload.chatId
        val tempId = result.clientTempId
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()

        viewModelScope.launch {
            _videoNoteUploadProgress.value = _videoNoteUploadProgress.value + (tempId to 0.05f)
            _videoNoteUploadFailed.value = _videoNoteUploadFailed.value - tempId
            try {
                val basePath = "chats/$chatId/video_notes/$tempId"
                var posterUrl: String? = null
                var posterKey: String? = null
                val poster = result.posterFile
                if (poster != null && poster.exists() && poster.length() > 0L) {
                    val pPath = "${basePath}_poster.jpg"
                    storageService.uploadFileStream(
                        chatId = chatId,
                        objectPath = pPath,
                        file = poster,
                        contentType = "image/jpeg",
                        onProgress = { p ->
                            _videoNoteUploadProgress.value = _videoNoteUploadProgress.value + (tempId to (0.05f + p * 0.12f))
                        }
                    ).onSuccess {
                        posterUrl = it.publicUrl
                        posterKey = it.storagePath
                    }
                }

                val videoPath = "$basePath.mp4"
                val videoUpload = storageService.uploadFileStream(
                    chatId = chatId,
                    objectPath = videoPath,
                    file = result.videoFile,
                    contentType = "video/mp4",
                    onProgress = { p ->
                        _videoNoteUploadProgress.value = _videoNoteUploadProgress.value + (tempId to (0.17f + p * 0.78f))
                    }
                ).getOrElse { err ->
                    _videoNoteUploadFailed.value = _videoNoteUploadFailed.value + tempId
                    _videoNoteUploadProgress.value = _videoNoteUploadProgress.value - tempId
                    reportExactError("Video note upload failed", err)
                    return@launch
                }

                val sendRes = repository.sendRichMessage(
                    chatId = chatId,
                    senderId = sender.uid,
                    senderName = sender.displayName,
                    type = MessageType.VIDEO_NOTE,
                    text = "",
                    mediaUrl = videoUpload.publicUrl,
                    thumbnailUrl = posterUrl,
                    mediaDurationMs = result.durationMs,
                    durationSec = (result.durationMs + 500L) / 1000L,
                    fileName = result.videoFile.name,
                    fileSize = result.videoFile.length(),
                    replyTo = payload.reply,
                    storageKey = videoUpload.storagePath,
                    thumbStorageKey = posterKey,
                    facing = result.facing.wireValue,
                    clientTempId = tempId
                )
                sendRes.onSuccess {
                    _videoNoteUploadProgress.value = _videoNoteUploadProgress.value - tempId
                    _videoNoteUploadFailed.value = _videoNoteUploadFailed.value - tempId
                    val updatedList = _pendingVideoNoteMessages.value[chatId].orEmpty().filterNot { it.id == tempId }
                    _pendingVideoNoteMessages.value = if (updatedList.isEmpty()) {
                        _pendingVideoNoteMessages.value - chatId
                    } else {
                        _pendingVideoNoteMessages.value + (chatId to updatedList)
                    }
                    localVideoNoteCache.remove(tempId)
                    runCatching { result.videoFile.delete() }
                    runCatching { result.posterFile?.delete() }
                    val sec = ((result.durationMs + 500L) / 1000L).toInt()
                    bumpChatOptimistically(
                        chatId = chatId,
                        previewText = "🎥 Video note • ${ChatSchemaConstants.formatDuration(sec)}",
                        senderId = sender.uid
                    )
                }.onFailure { err ->
                    _videoNoteUploadFailed.value = _videoNoteUploadFailed.value + tempId
                    _videoNoteUploadProgress.value = _videoNoteUploadProgress.value - tempId
                    reportExactError("Save video note failed", err)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                _videoNoteUploadFailed.value = _videoNoteUploadFailed.value + tempId
                _videoNoteUploadProgress.value = _videoNoteUploadProgress.value - tempId
                reportExactError("Video note failed", err)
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
        FeedbackManager.playMessageSent(
            clientMessageId = "poll_${FeedbackManager.nextLocalId()}",
            conversationId = chatId
        )

        bumpChatOptimistically(chatId = chatId, previewText = "Poll: $trimmedQuestion", senderId = sender.uid)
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

        val isRemoteGif = gif.url.startsWith("http://") || gif.url.startsWith("https://")
        val label = if (isRemoteGif) {
            ""
        } else if (gif.emojiBadge.isNotBlank()) {
            "${gif.emojiBadge} ${gif.title}"
        } else {
            gif.title
        }
        val gifMediaItems = if (isRemoteGif) {
            listOf(
                MediaItem(
                    url = gif.url,
                    thumbnailUrl = gif.previewUrl.ifBlank { gif.url },
                    type = "gif",
                    width = gif.width.coerceAtLeast(0),
                    height = gif.height.coerceAtLeast(0)
                )
            )
        } else {
            emptyList()
        }
        val messageId = runCatching { repository.newMessageId(chatId) }
            .getOrElse { "pending_gif_${UUID.randomUUID()}" }
        val optimisticGif = ChatMessage(
            id = messageId,
            senderId = sender.uid,
            senderName = sender.displayName,
            type = MessageType.GIF.wireValue,
            text = label,
            mediaUrl = gif.url,
            thumbnailUrl = gif.previewUrl.takeIf { isRemoteGif && it.isNotBlank() },
            mediaItems = gifMediaItems,
            createdAt = Timestamp.now(),
            replyTo = reply,
            deleted = false,
            isPendingLocal = true,
            deliveryStatus = MessageDeliveryStatus.SENDING
        )
        _pendingMessages.update { it + optimisticGif }
        bumpChatOptimistically(
            chatId = chatId,
            previewText = if (isRemoteGif) "Sent a GIF" else label.ifBlank { "Sent a GIF" },
            senderId = sender.uid
        )
        FeedbackManager.playMessageSent(clientMessageId = messageId, conversationId = chatId)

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
            val tempGifFile = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val fileName = "custom_${System.currentTimeMillis()}.gif"
                    val tempFile = java.io.File(context.cacheDir, "upload_$fileName")
                    try {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Unable to open selected GIF.")
                        var total = 0L
                        val buf = ByteArray(16 * 1024)
                        input.use { stream ->
                            tempFile.outputStream().use { out ->
                                while (true) {
                                    val read = stream.read(buf)
                                    if (read <= 0) break
                                    total += read
                                    if (total > 8L * 1024L * 1024L) {
                                        throw IllegalArgumentException("GIF is larger than 8 MB. Pick a smaller GIF.")
                                    }
                                    out.write(buf, 0, read)
                                }
                            }
                        }
                        if (total <= 0L) throw IllegalStateException("Selected GIF file is empty.")
                        tempFile
                    } catch (e: Throwable) {
                        tempFile.delete()
                        throw e
                    }
                }
            }.getOrElse { err ->
                if (err is CancellationException) throw err
                _uploadState.value = MediaUploadState()
                reportExactError("Read GIF failed", err)
                return@launch
            }

            val uploaded = try {
                storageService.uploadFileStream(
                    chatId = chatId,
                    objectPath = "chats/$chatId/gifs/${tempGifFile.name}",
                    file = tempGifFile,
                    contentType = "image/gif",
                    onProgress = { p ->
                        if (chatId != _selectedChatId.value) return@uploadFileStream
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
            } finally {
                runCatching { tempGifFile.delete() }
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
            bumpChatOptimistically(chatId = chatId, previewText = "Custom GIF", senderId = sender.uid)
            commitOptimisticMessage(
                chatId = chatId,
                message = optimisticGif,
                otherParticipantIds = otherParticipantIds
            )
        }
    }

    fun deleteMessageForMe(message: ChatMessage) {
        val chatId = _selectedChatId.value ?: return
        if (message.isPendingLocal || message.isSystemMessage) return
        viewModelScope.launch {
            repository.deleteMessageForMe(chatId, message.id, currentUserId)
                .onSuccess {
                    _olderMessages.update { list -> list.filterNot { it.id == message.id } }
                    _snackbarEvents.tryEmit("Deleted for you")
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't hide message")
                }
        }
    }

    fun deleteMessage(message: ChatMessage) {
        val chat = activeChat.value ?: return
        val chatId = chat.id
        if (message.isDeletedEffective || message.isPendingLocal || message.isSystemMessage) return

        val isOwn = message.senderId == currentUserId
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(currentUserProfile.value)
        val canAdminDelete = chat.isGroup && (chat.isGroupAdmin(currentUserId) || isSuperAdmin)
        if (!isOwn && !canAdminDelete) return

        val deletedByAdminName = if (!isOwn) {
            currentUserProfile.value?.displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: currentUserProfile.value?.username?.trim()?.takeIf { it.isNotBlank() }
                ?: "Admin"
        } else {
            null
        }

        val messages = activeMessagesState.value.messages
        val isLatest = messages.lastOrNull { !it.isPendingLocal }?.id == message.id

        viewModelScope.launch {
            val result = repository.softDeleteMessage(
                chatId = chatId,
                messageId = message.id,
                isLatestMessage = isLatest,
                deletedByAdminName = deletedByAdminName
            )
            result.onSuccess {
                ActivityLogger.log(
                    eventType = ActivityLogEvent.MESSAGE_DELETED,
                    screen = "Conversation",
                    payload = mapOf(
                        "chatId" to chatId,
                        "messageId" to message.id,
                        "adminModerated" to (!isOwn)
                    ),
                    uidOverride = currentUserId
                )
                val displayText = if (deletedByAdminName != null) {
                    "This message was deleted by admin $deletedByAdminName"
                } else {
                    ChatSchemaConstants.DELETED_MESSAGE_TEXT
                }
                _olderMessages.update { list ->
                    list.map { item ->
                        if (item.id == message.id) {
                            item.copy(
                                text = displayText,
                                deleted = true,
                                deletedForEveryone = true,
                                deletedByAdminName = deletedByAdminName
                            )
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

    fun forwardMessage(sourceMessage: ChatMessage, targetChat: ChatRoom) {
        if (sourceMessage.isDeletedEffective || sourceMessage.isSystemMessage) return
        val sender = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(sender)
        if (!targetChat.canSendMessages(currentUserId, isSuperAdmin)) {
            _snackbarEvents.tryEmit("Only admins can send messages in ${targetChat.displayTitle(currentUserId)}.")
            return
        }
        viewModelScope.launch {
            repository.forwardMessageToChat(
                targetChatId = targetChat.id,
                sourceMessage = sourceMessage,
                senderProfile = sender,
                targetParticipantIds = targetChat.participantIds
            ).onSuccess {
                bumpChatOptimistically(
                    chatId = targetChat.id,
                    previewText = sourceMessage.text.ifBlank { "Forwarded message" },
                    senderId = sender.uid
                )
                _snackbarEvents.tryEmit("Forwarded to ${targetChat.displayTitle(currentUserId)}")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't forward message")
            }
        }
    }

    // --- WhatsApp-Grade Group Create & Group Info / Admin Management ---

    fun ensureDirectoryUsersLoaded() {
        if (com.example.data.AppPreloader.usersById.value.size <= 1 && !worldLoadedOnce) {
            refreshWorldUsers()
        }
    }

    fun createGroupWithIdentity(
        context: Context,
        groupName: String,
        groupDescription: String,
        selectedMembers: List<UserProfile>,
        iconUri: Uri?,
        onCreated: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (_isGroupActionBusy.value) return
        val cleanName = groupName.trim()
        if (cleanName.isEmpty()) {
            onError("Enter a group name.")
            return
        }
        if (selectedMembers.isEmpty()) {
            onError("Select at least one member.")
            return
        }
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        viewModelScope.launch {
            _isGroupActionBusy.value = true
            val preChatId = repository.newChatId()
            var uploadedIconUrl = ""
            if (iconUri != null) {
                val compressed = MediaProcessor.compressImageUri(context, iconUri).getOrNull()
                if (compressed != null) {
                    val uploaded = storageService.uploadGroupIcon(
                        chatId = preChatId,
                        bytes = compressed.bytes,
                        contentType = compressed.contentType
                    )
                    uploaded.onSuccess { uploadedIconUrl = it.publicUrl }
                        .onFailure { err ->
                            _snackbarEvents.tryEmit("Group icon upload skipped: ${err.localizedMessage ?: "error"}")
                        }
                }
            }
            val result = repository.createGroupChat(
                currentUser = me,
                groupName = cleanName,
                otherMembers = selectedMembers,
                groupDescription = groupDescription,
                groupIconUrl = uploadedIconUrl,
                preallocatedChatId = preChatId
            )
            _isGroupActionBusy.value = false
            result.onSuccess { chatId ->
                ActivityLogger.log(
                    eventType = ActivityLogEvent.GROUP_CREATED,
                    screen = "CreateGroup",
                    payload = mapOf(
                        "chatId" to chatId,
                        "groupName" to cleanName,
                        "memberCount" to (selectedMembers.size + 1)
                    ),
                    uidOverride = currentUserId
                )
                selectChat(chatId)
                onCreated(chatId)
            }.onFailure { err ->
                val exact = DiagnosticErrorFormatter.format(err, "Create group failed")
                onError(exact)
                reportExactError("Create group failed", err)
            }
        }
    }

    fun updateActiveGroupInfo(newName: String, newDescription: String, onDone: () -> Unit = {}) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val actorName = me.displayName.ifBlank { me.username.ifBlank { "Someone" } }
        viewModelScope.launch {
            _isGroupActionBusy.value = true
            repository.updateGroupInfo(
                chatId = chat.id,
                actorName = actorName,
                newName = newName,
                newDescription = newDescription,
                previousName = chat.groupName.orEmpty(),
                previousDescription = chat.groupDescription
            ).onSuccess {
                _snackbarEvents.tryEmit("Group info updated")
                onDone()
            }.onFailure { err ->
                reportExactError("Update group info failed", err)
            }
            _isGroupActionBusy.value = false
        }
    }

    fun uploadActiveGroupIcon(context: Context, uri: Uri) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup || _isUploadingGroupIcon.value) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val actorName = me.displayName.ifBlank { me.username.ifBlank { "Someone" } }
        viewModelScope.launch {
            _isUploadingGroupIcon.value = true
            val compressed = MediaProcessor.compressImageUri(context, uri).getOrElse { err ->
                _isUploadingGroupIcon.value = false
                reportExactError("Read group icon failed", err)
                return@launch
            }
            val uploaded = storageService.uploadGroupIcon(
                chatId = chat.id,
                bytes = compressed.bytes,
                contentType = compressed.contentType
            ).getOrElse { err ->
                _isUploadingGroupIcon.value = false
                reportExactError("Group icon upload failed", err)
                return@launch
            }
            repository.updateGroupIcon(chat.id, actorName, uploaded.publicUrl)
                .onSuccess { _snackbarEvents.tryEmit("Group icon updated") }
                .onFailure { err -> reportExactError("Save group icon failed", err) }
            _isUploadingGroupIcon.value = false
        }
    }

    fun removeActiveGroupIcon() {
        val chat = activeChat.value ?: return
        if (!chat.isGroup || _isUploadingGroupIcon.value) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val actorName = me.displayName.ifBlank { me.username.ifBlank { "Someone" } }
        viewModelScope.launch {
            _isUploadingGroupIcon.value = true
            repository.updateGroupIcon(chat.id, actorName, "")
                .onSuccess { _snackbarEvents.tryEmit("Group icon removed") }
                .onFailure { err -> reportExactError("Remove group icon failed", err) }
            _isUploadingGroupIcon.value = false
        }
    }

    fun updateActiveGroupPermission(
        onlyAdminsCanSend: Boolean? = null,
        onlyAdminsCanEditInfo: Boolean? = null,
        onlyAdminsCanAddMembers: Boolean? = null
    ) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val actorName = me.displayName.ifBlank { me.username.ifBlank { "An admin" } }
        viewModelScope.launch {
            repository.updateGroupPermissions(
                chatId = chat.id,
                actorName = actorName,
                onlyAdminsCanSend = onlyAdminsCanSend,
                onlyAdminsCanEditInfo = onlyAdminsCanEditInfo,
                onlyAdminsCanAddMembers = onlyAdminsCanAddMembers
            ).onFailure { err ->
                reportExactError("Update group permission failed", err)
            }
        }
    }

    fun addMembersToActiveGroup(members: List<UserProfile>, onDone: () -> Unit = {}) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup || members.isEmpty()) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val actorName = me.displayName.ifBlank { me.username.ifBlank { "Someone" } }
        viewModelScope.launch {
            _isGroupActionBusy.value = true
            repository.addGroupMembers(
                chatId = chat.id,
                actorUid = currentUserId,
                actorUsername = me.username,
                actorName = actorName,
                newMembers = members
            ).onSuccess {
                _snackbarEvents.tryEmit("Added ${members.size} member${if (members.size == 1) "" else "s"}")
                onDone()
            }.onFailure { err ->
                reportExactError("Add members failed", err)
            }
            _isGroupActionBusy.value = false
        }
    }

    fun removeMemberFromActiveGroup(targetUid: String, targetName: String) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(me)
        if (chat.isCreator(targetUid) && !isSuperAdmin) {
            _snackbarEvents.tryEmit("The group creator cannot be removed.")
            return
        }
        val actorName = me.displayName.ifBlank { me.username.ifBlank { "An admin" } }
        viewModelScope.launch {
            repository.removeGroupMember(
                chatId = chat.id,
                actorUid = currentUserId,
                actorUsername = me.username,
                actorName = actorName,
                targetUid = targetUid,
                targetName = targetName
            ).onSuccess {
                _snackbarEvents.tryEmit("Removed $targetName")
            }.onFailure { err ->
                reportExactError("Remove member failed", err)
            }
        }
    }

    fun makeMemberGroupAdmin(targetUid: String, targetName: String) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val actorName = me.displayName.ifBlank { me.username.ifBlank { "An admin" } }
        viewModelScope.launch {
            repository.makeGroupAdmin(
                chatId = chat.id,
                actorUid = currentUserId,
                actorUsername = me.username,
                actorName = actorName,
                targetUid = targetUid,
                targetName = targetName
            ).onSuccess {
                _snackbarEvents.tryEmit("$targetName is now a group admin")
            }.onFailure { err ->
                reportExactError("Promote admin failed", err)
            }
        }
    }

    fun dismissMemberGroupAdmin(targetUid: String, targetName: String) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(me)
        if (chat.isCreator(targetUid) && !isSuperAdmin) {
            _snackbarEvents.tryEmit("The group creator cannot be dismissed as admin.")
            return
        }
        val actorName = me.displayName.ifBlank { me.username.ifBlank { "An admin" } }
        viewModelScope.launch {
            repository.dismissGroupAdmin(
                chatId = chat.id,
                actorUid = currentUserId,
                actorUsername = me.username,
                actorName = actorName,
                targetUid = targetUid,
                targetName = targetName
            ).onSuccess {
                _snackbarEvents.tryEmit("Dismissed $targetName as admin")
            }.onFailure { err ->
                reportExactError("Dismiss admin failed", err)
            }
        }
    }

    fun toggleMuteActiveChat() {
        val chat = activeChat.value ?: return
        toggleMuteChat(chat)
    }

    fun toggleMuteChat(chat: ChatRoom) {
        val nextMute = !chat.isMutedBy(currentUserId)
        viewModelScope.launch {
            repository.toggleMuteChat(chat.id, currentUserId, nextMute)
                .onSuccess {
                    _snackbarEvents.tryEmit(if (nextMute) "Notifications muted" else "Notifications unmuted")
                }
                .onFailure { err ->
                    reportExactError("Mute setting failed", err)
                }
        }
    }

    fun deleteChatCompletely(
        context: Context,
        chat: ChatRoom,
        onDeleted: () -> Unit = {}
    ) {
        if (_isDeletingChat.value || _isGroupActionBusy.value) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(me)
        val canHardDelete = !chat.isGroup || chat.isGroupAdmin(currentUserId) || isSuperAdmin

        viewModelScope.launch {
            _isDeletingChat.value = true
            _isGroupActionBusy.value = true
            try {
                if (canHardDelete) {
                    val summary = repository.deleteChatCompletely(
                        chatId = chat.id,
                        currentUid = currentUserId,
                        actorUsername = me.username,
                        context = context.applicationContext
                    )
                    if (summary.success) {
                        forgetDraft(chat.id)
                        _locallyDeletedChatIds.update { it + chat.id }
                        if (_selectedChatId.value == chat.id) {
                            selectChat(null)
                        }
                        val msgWord = if (summary.deletedMessagesCount == 1) "message" else "messages"
                        val mediaSuffix = if (summary.deletedMediaCount > 0) {
                            val fileWord = if (summary.deletedMediaCount == 1) "media file" else "media files"
                            " & ${summary.deletedMediaCount} $fileWord"
                        } else {
                            ""
                        }
                        _snackbarEvents.tryEmit(
                            "Deleted chat, ${summary.deletedMessagesCount} $msgWord$mediaSuffix"
                        )
                        onDeleted()
                    } else {
                        _snackbarEvents.tryEmit(summary.errorMessage ?: "Delete chat failed")
                    }
                } else {
                    val myName = me.displayName.ifBlank { me.username.ifBlank { "Someone" } }
                    repository.exitGroup(
                        chatId = chat.id,
                        uid = currentUserId,
                        actorUsername = me.username,
                        myName = myName,
                        currentParticipants = chat.participantIds,
                        currentAdmins = chat.adminIds,
                        participantInfo = chat.participantInfo
                    ).onSuccess {
                        forgetDraft(chat.id)
                        _locallyDeletedChatIds.update { it + chat.id }
                        com.example.data.AppPreloader.removeDeletedChat(chat.id)
                        com.example.data.OfflineSnapshotStore.removeChatSnapshot(
                            context = context.applicationContext,
                            uid = currentUserId,
                            chatId = chat.id
                        )
                        com.example.data.AppNotificationManager.cancelChatNotification(chat.id)
                        if (_selectedChatId.value == chat.id) {
                            selectChat(null)
                        }
                        _snackbarEvents.tryEmit("Exited & removed ${chat.displayTitle(currentUserId)}")
                        onDeleted()
                    }.onFailure { err ->
                        reportExactError("Exit group failed", err)
                    }
                }
            } finally {
                _isDeletingChat.value = false
                _isGroupActionBusy.value = false
            }
        }
    }

    fun exitActiveGroup(onExited: () -> Unit = {}) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup || _isGroupActionBusy.value) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val myName = me.displayName.ifBlank { me.username.ifBlank { "Someone" } }
        viewModelScope.launch {
            _isGroupActionBusy.value = true
            repository.exitGroup(
                chatId = chat.id,
                uid = currentUserId,
                actorUsername = me.username,
                myName = myName,
                currentParticipants = chat.participantIds,
                currentAdmins = chat.adminIds,
                participantInfo = chat.participantInfo
            ).onSuccess {
                _snackbarEvents.tryEmit("You left ${chat.displayTitle(currentUserId)}")
                forgetDraft(chat.id)
                if (_selectedChatId.value == chat.id) selectChat(null)
                onExited()
            }.onFailure { err ->
                reportExactError("Exit group failed", err)
            }
            _isGroupActionBusy.value = false
        }
    }

    fun deleteActiveGroup(onDeleted: () -> Unit = {}) {
        val chat = activeChat.value ?: return
        if (!chat.isGroup || _isGroupActionBusy.value) return
        val me = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val isSuperAdmin = com.example.admin.SuperAdminIdentity.isSuperAdminUser(me)
        if (!chat.isGroupAdmin(currentUserId) && !isSuperAdmin) {
            _snackbarEvents.tryEmit("Only group admins can delete this group.")
            return
        }
        viewModelScope.launch {
            _isGroupActionBusy.value = true
            repository.deleteGroupForEveryone(
                chatId = chat.id,
                actorUid = currentUserId,
                actorUsername = me.username,
                groupName = chat.displayTitle(currentUserId)
            ).onSuccess {
                forgetDraft(chat.id)
                _locallyDeletedChatIds.update { it + chat.id }
                com.example.data.AppPreloader.removeDeletedChat(chat.id)
                _snackbarEvents.tryEmit("Group deleted")
                selectChat(null)
                onDeleted()
            }.onFailure { err ->
                reportExactError("Delete group failed", err)
            }
            _isGroupActionBusy.value = false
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
                MessageType.SYSTEM,
                MessageType.TD_LEADERBOARD,
                MessageType.GAME_INVITE,
                MessageType.VIDEO_NOTE,
                MessageType.CALL_EVENT,
                MessageType.VAULT_RECORDING -> return@launch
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

    suspend fun saveMandatoryProfile(
        displayName: String,
        username: String,
        email: String = "",
        tenDigitPhone: String = "",
        bio: String = "",
        city: String = "",
        latitude: Double? = null,
        longitude: Double? = null,
        locationUpdatedAt: Long? = null
    ): Result<Unit> {
        val current = currentUserProfile.value ?: fallbackCurrentUserProfile()
        val resolvedPreviousUsername = current.username.trim()
            .ifBlank { privateDetails.value?.username?.trim().orEmpty() }
        val res = repository.saveMandatoryProfileGate(
            uid = currentUserId,
            displayName = displayName,
            username = username,
            previousUsername = resolvedPreviousUsername,
            email = email,
            tenDigitPhone = tenDigitPhone,
            bio = bio,
            city = city,
            photoUrl = current.photoURL,
            latitude = latitude,
            longitude = longitude,
            locationUpdatedAt = locationUpdatedAt
        )
        return res.map { updated ->
            val merged = current.copy(
                username = updated.username,
                displayName = updated.displayName,
                email = updated.email,
                contactEmail = updated.contactEmail,
                phone = updated.phone,
                phoneNumber = updated.phoneNumber,
                bio = updated.bio,
                city = updated.city,
                latitude = updated.latitude ?: current.latitude,
                longitude = updated.longitude ?: current.longitude,
                locationUpdatedAt = updated.locationUpdatedAt ?: current.locationUpdatedAt,
                profileCompleted = true,
                accountSetupCompleted = true
            )
            _localProfilePatch.value = merged
            com.example.data.AppPreloader.updateCachedProfile(merged)
            Unit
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

    // --- Block / Unblock, Report & Contact Profile helpers ---

    fun isUserBlockedByMe(otherUid: String): Boolean {
        val target = otherUid.trim()
        if (target.isBlank() || target == currentUserId) return false
        return target in currentUserProfile.value?.blockedUids.orEmpty()
    }

    fun isCurrentUserBlockedBy(otherUid: String): Boolean {
        val target = otherUid.trim()
        if (target.isBlank() || target == currentUserId) return false
        val activeOther = activeDmOtherProfile.value?.takeIf { it.uid == target }
        val cachedOther = activeOther ?: com.example.data.AppPreloader.usersById.value[target]
        return currentUserId in cachedOther?.blockedUids.orEmpty() ||
            target in currentUserProfile.value?.blockedBy.orEmpty()
    }

    fun isBlockedWith(otherUid: String): Boolean =
        isUserBlockedByMe(otherUid) || isCurrentUserBlockedBy(otherUid)

    fun observeContactProfile(uid: String): kotlinx.coroutines.flow.Flow<UserProfile?> {
        val clean = uid.trim()
        if (clean.isBlank()) return flowOf(null)
        val cached = com.example.data.AppPreloader.usersById.value[clean]
        return repository.observeUserProfile(clean)
            .catch { emit(cached) }
            .map { remote ->
                if (remote != null) {
                    com.example.data.AppPreloader.updateCachedUsers(listOf(remote))
                }
                remote ?: cached
            }
    }

    fun observeContactPresence(uid: String): kotlinx.coroutines.flow.Flow<UserPresenceInfo> {
        val clean = uid.trim()
        if (clean.isBlank()) return flowOf(UserPresenceInfo())
        return repository.observeUserPresence(clean).catch { emit(UserPresenceInfo()) }
    }

    suspend fun loadChatMediaMessages(chatId: String): List<ChatMessage> {
        val clean = chatId.trim()
        if (clean.isBlank()) return emptyList()
        return repository.fetchChatMediaMessages(clean, limit = 300L)
    }

    fun blockUser(
        targetUid: String,
        targetUsername: String = "",
        onDone: () -> Unit = {}
    ) {
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isBlank() || cleanTarget == currentUserId) return
        val actorName = currentUserProfile.value?.username.orEmpty()
        _optimisticBlockedRemoved.update { it - cleanTarget }
        _optimisticBlockedAdded.update { it + cleanTarget }
        clearTypingStatus()
        viewModelScope.launch {
            repository.blockUser(
                myUid = currentUserId,
                targetUid = cleanTarget,
                actorUsername = actorName,
                targetUsername = targetUsername
            ).onSuccess {
                _snackbarEvents.tryEmit("User blocked")
                onDone()
            }.onFailure { err ->
                _optimisticBlockedAdded.update { it - cleanTarget }
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't block user")
            }
        }
    }

    fun unblockUser(
        targetUid: String,
        targetUsername: String = "",
        onDone: () -> Unit = {}
    ) {
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isBlank() || cleanTarget == currentUserId) return
        val actorName = currentUserProfile.value?.username.orEmpty()
        _optimisticBlockedAdded.update { it - cleanTarget }
        _optimisticBlockedRemoved.update { it + cleanTarget }
        viewModelScope.launch {
            repository.unblockUser(
                myUid = currentUserId,
                targetUid = cleanTarget,
                actorUsername = actorName,
                targetUsername = targetUsername
            ).onSuccess {
                _snackbarEvents.tryEmit("User unblocked")
                onDone()
            }.onFailure { err ->
                _optimisticBlockedRemoved.update { it - cleanTarget }
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't unblock user")
            }
        }
    }

    fun reportUser(
        targetUid: String,
        targetUsername: String,
        reason: String,
        note: String = "",
        chatId: String = "",
        onDone: () -> Unit = {}
    ) {
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isBlank() || cleanTarget == currentUserId) return
        val actorName = currentUserProfile.value?.username.orEmpty()
        viewModelScope.launch {
            repository.reportUser(
                reporterUid = currentUserId,
                reporterUsername = actorName,
                targetUid = cleanTarget,
                targetUsername = targetUsername,
                reason = reason,
                note = note,
                chatId = chatId
            ).onSuccess {
                _snackbarEvents.tryEmit("Report submitted. Thank you for keeping Morgan safe.")
                onDone()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't submit report")
            }
        }
    }

    private fun buildCurrentReplyPreview(): ReplyPreview? = _replyTarget.value?.let { target ->
        ReplyPreview(
            messageId = target.id,
            senderName = target.senderName.ifBlank { "Member" },
            textSnippet = target.previewSnippet().take(ChatSchemaConstants.MAX_REPLY_SNIPPET_LENGTH),
            senderId = target.senderId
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
