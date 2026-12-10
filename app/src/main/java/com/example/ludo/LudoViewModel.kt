package com.example.ludo

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.example.admin.AdminSettings
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.DiagnosticErrorFormatter
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import kotlin.random.Random

data class LudoLobbyUiState(
    val selectedMaxPlayers: Int = 4,
    val selectedMode: LudoGameMode = LudoGameMode.CLASSIC,
    val allowCustomDiceForAll: Boolean = false,
    val joinCodeInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null
)

data class LudoBoardUiState(
    val activeRoomCode: String? = null,
    val meta: LudoRoomMeta? = null,
    val players: Map<String, LudoPlayer> = emptyMap(),
    val game: LudoGameState = LudoGameState(),
    val isDiceRollingOptimistic: Boolean = false,
    val isAnimatingOrSubmitting: Boolean = false,
    val optimisticDiceFace: Int = 1,
    val turnRemainingFraction: Float = 1f,
    val turnRemainingSeconds: Int = LudoEngine.TURN_DURATION_SECONDS,
    val bannerMessage: String? = null,
    val debugBanner: String? = null,
    val isLoadingRoom: Boolean = false,
    val isReconnecting: Boolean = false,
    val roomError: String? = null,
    val roomMissingConfirmed: Boolean = false,
    val isMatchEntered: Boolean = false
) {
    val orderedPlayers: List<LudoPlayer> get() = players.values.sortedBy { it.seat }
    val activeSeats: List<Int> get() = orderedPlayers.map { it.seat }
    fun playerBySeat(seat: Int): LudoPlayer? = players.values.firstOrNull { it.seat == seat }
    fun playerByUid(uid: String): LudoPlayer? =
        players[uid] ?: players.values.firstOrNull { it.uid == uid }
}

class LudoViewModel(
    private val repository: LudoRepository,
    val currentUserId: String
) : ViewModel() {

    private val soundEffects = LudoSoundEffects()

    private val _lobbyState = MutableStateFlow(LudoLobbyUiState())
    val lobbyState: StateFlow<LudoLobbyUiState> = _lobbyState.asStateFlow()

    // Decoupled board/room StateFlow — NEVER emits when chat messages arrive!
    private val _boardState = MutableStateFlow(LudoBoardUiState())
    val boardState: StateFlow<LudoBoardUiState> = _boardState.asStateFlow()

    // Decoupled in-game chat StateFlow — updates independently of the Ludo board Canvas
    private val _chatMessages = MutableStateFlow<List<LudoChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<LudoChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatExpanded = MutableStateFlow(false)
    val isChatExpanded: StateFlow<Boolean> = _isChatExpanded.asStateFlow()

    private val _unreadChatCount = MutableStateFlow(0)
    val unreadChatCount: StateFlow<Int> = _unreadChatCount.asStateFlow()

    private val _reactionBubbles = MutableStateFlow<Map<Int, LudoReactionBubble>>(emptyMap())
    val reactionBubbles: StateFlow<Map<Int, LudoReactionBubble>> = _reactionBubbles.asStateFlow()

    private val _isMuted = MutableStateFlow(!FeedbackManager.soundEnabled.value)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    // Decoupled Admin / Party Custom Dice state — never causes board recomposition when toggled
    private val _adminOverrides = MutableStateFlow(LudoAdminOverrides())
    val adminOverrides: StateFlow<LudoAdminOverrides> = _adminOverrides.asStateFlow()

    private val _queuedDice = MutableStateFlow<Int?>(null)
    val queuedDice: StateFlow<Int?> = _queuedDice.asStateFlow()

    private val _isAdminDockExpanded = MutableStateFlow(false)
    val isAdminDockExpanded: StateFlow<Boolean> = _isAdminDockExpanded.asStateFlow()

    private var isAdminUser: Boolean = false
    private var currentAdminSettings: AdminSettings = AdminSettings()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _topChampions = MutableStateFlow<List<LudoChampionEntry>>(emptyList())
    val topChampions: StateFlow<List<LudoChampionEntry>> = _topChampions.asStateFlow()

    private var lastCelebratedMatchId: String = ""
    private var lastCelebratedFinishCount: Int = 0
    private var roomThemeSyncedCode: String? = null

    private var serverTimeOffsetMs: Long = 0L
    private var lastProcessedSeq: Long = -1L
    private var lastProcessedChatId: String? = null
    private var lastProcessedReactionId: String? = null
    private var initialGameReactionSeeded: Boolean = false
    private var seenChatIds: MutableSet<String> = mutableSetOf()
    private var initialChatLoaded = false

    private var serverOffsetJob: Job? = null
    private var metaJob: Job? = null
    private var gameJob: Job? = null
    private var reactionsJob: Job? = null
    private var chatJob: Job? = null
    private var adminOverridesJob: Job? = null
    private var timerJob: Job? = null
    private var autoActionJob: Job? = null
    private var bannerClearJob: Job? = null
    private var missingVerifyJob: Job? = null
    private var submittingSafetyJob: Job? = null
    private var isStartingMatch: Boolean = false
    private var offlineStartMs: Long? = null
    private var offlineTrackedSeat: Int = -1
    private var lastTimeoutAttemptSeq: Long = -1L
    private var lastHandledTurnActionKey: String? = null
    private var lastSyncedShieldKey: String? = null
    private var lastLoggedFinishedKey: String? = null
    private var lastValidRoom: LudoRoomSnapshot? = null
    private var estimatedAnimEndAtMs: Long = 0L
    private var seenReactionIds: MutableSet<String> = mutableSetOf()
    private var reactionsAttachedAtMs: Long = 0L

    private fun serverNowMs(): Long = System.currentTimeMillis() + serverTimeOffsetMs

    private fun canonicalActionSeq(game: LudoGameState): Long = maxOf(game.seq, game.actionSeq)

    private fun buildTurnActionKey(roomCode: String, game: LudoGameState): String =
        "${roomCode.trim().uppercase()}_${canonicalActionSeq(game)}"

    private fun currentSnapshotForCommit(): LudoRoomSnapshot? {
        val state = _boardState.value
        val meta = state.meta ?: lastValidRoom?.meta ?: return null
        val players = state.players.ifEmpty { lastValidRoom?.players.orEmpty() }
        if (players.isEmpty()) return null
        return LudoRoomSnapshot(meta = meta, players = players, game = state.game)
    }

    private fun setSubmittingLocked(locked: Boolean, diceRolling: Boolean? = null) {
        submittingSafetyJob?.cancel()
        submittingSafetyJob = null
        _boardState.update { cur ->
            cur.copy(
                isAnimatingOrSubmitting = locked,
                isDiceRollingOptimistic = diceRolling ?: if (!locked) false else cur.isDiceRollingOptimistic
            )
        }
        if (locked) {
            submittingSafetyJob = viewModelScope.launch {
                delay(5_000L)
                val cur = _boardState.value
                if (cur.isAnimatingOrSubmitting || cur.isDiceRollingOptimistic) {
                    Log.w(TAG, "Safety auto-reset unlocked stale Ludo input lock after 5s")
                    _boardState.update {
                        it.copy(
                            isAnimatingOrSubmitting = false,
                            isDiceRollingOptimistic = false
                        )
                    }
                }
            }
        }
    }

    private fun effectiveUserId(): String =
        FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: currentUserId

    private fun roleLabel(): String {
        val activeUid = effectiveUserId()
        val hostUid = lastValidRoom?.meta?.hostUid ?: _boardState.value.meta?.hostUid
        return when {
            isAdminUser -> "Admin"
            !hostUid.isNullOrBlank() && hostUid == activeUid -> "Host"
            else -> "Client"
        }
    }

    private fun reportDebugError(action: String, error: Throwable) {
        val raw = error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: DiagnosticErrorFormatter.format(error)
        reportDebugError(action, raw)
    }

    private fun reportDebugError(action: String, message: String, emitToast: Boolean = false) {
        val formatted = "[${roleLabel()}] [$action]: $message"
        Log.w(TAG, formatted)
        _boardState.update { it.copy(debugBanner = formatted) }
        if (emitToast) {
            _toastEvents.tryEmit(formatted)
        }
    }

    fun dismissDebugBanner() {
        _boardState.update { it.copy(debugBanner = null) }
    }

    /**
     * Attaches the lightweight RTDB server time offset listener ONLY when the user opens Ludo
     * or joins a room — NEVER eagerly on app launch.
     */
    fun refreshTopChampions() {
        viewModelScope.launch {
            val champs = repository.fetchTopChampions(limit = 3)
            _topChampions.value = champs
        }
    }

    fun ensureRealtimeConnected() {
        refreshTopChampions()
        if (serverOffsetJob?.isActive == true) return
        serverOffsetJob = viewModelScope.launch {
            repository.observeServerTimeOffset()
                .catch { Log.w(TAG, "Server time offset error: ${it.message}") }
                .collect { offset -> serverTimeOffsetMs = offset }
        }
    }

    fun updateAdminContext(isAdmin: Boolean, settings: AdminSettings) {
        val wasAdmin = isAdminUser
        isAdminUser = isAdmin
        currentAdminSettings = if (isAdmin) settings else AdminSettings()
        if (!isAdmin || !settings.masterEnabled) {
            _isAdminDockExpanded.value = false
            if (_boardState.value.meta?.allowCustomDiceForAll != true) {
                _queuedDice.value = null
            }
        }
        val activeCode = _boardState.value.activeRoomCode
        if (activeCode != null && adminOverridesJob == null) {
            startAdminOverridesObserver(activeCode)
        }
    }

    /**
     * Explicitly called ONLY when the Admin taps Token Shield inside the Admin panel.
     * Never triggered automatically during room load, reconnect, or turn updates.
     */
    fun setAdminTokenShield(enabled: Boolean) {
        if (!isAdminUser) return
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val mySeat = state.playerByUid(effectiveUserId())?.seat ?: return
        val shouldShield = enabled && currentAdminSettings.masterEnabled
        lastSyncedShieldKey = "$code:$mySeat:$shouldShield"
        viewModelScope.launch {
            repository.syncSeatShield(code, mySeat, shouldShield).onFailure { err ->
                reportDebugError("AdminShield", err)
            }
        }
    }

    fun selectMaxPlayers(count: Int) {
        _lobbyState.update { it.copy(selectedMaxPlayers = count.coerceIn(2, 4), errorMessage = null) }
    }

    fun selectGameMode(mode: LudoGameMode) {
        _lobbyState.update { it.copy(selectedMode = mode, errorMessage = null) }
    }

    fun setAllowCustomDiceForAll(enabled: Boolean) {
        _lobbyState.update { it.copy(allowCustomDiceForAll = enabled) }
    }

    fun updateJoinCode(raw: String) {
        _lobbyState.update {
            it.copy(joinCodeInput = LudoEngine.normalizeRoomCode(raw), errorMessage = null)
        }
    }

    fun clearLobbyError() {
        _lobbyState.update { it.copy(errorMessage = null) }
    }

    fun toggleMute() {
        val enabled = FeedbackManager.toggleSound()
        _isMuted.value = !enabled
        if (enabled) {
            FeedbackManager.playUiTap()
        }
    }

    fun setChatExpanded(expanded: Boolean) {
        _isChatExpanded.value = expanded
        if (expanded) {
            _unreadChatCount.value = 0
        }
    }

    fun toggleChatExpanded() {
        setChatExpanded(!_isChatExpanded.value)
    }

    fun createRoom(username: String, displayName: String, photoUrl: String) {
        if (_lobbyState.value.isBusy) return
        val activeUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid
        if (activeUid.isNullOrBlank()) {
            val msg = "FirebaseAuthException: currentUser is null — sign in again before creating a Ludo room."
            _lobbyState.update { it.copy(errorMessage = msg) }
            _toastEvents.tryEmit(msg)
            return
        }
        ensureRealtimeConnected()
        val maxPlayers = _lobbyState.value.selectedMaxPlayers
        val selectedMode = _lobbyState.value.selectedMode
        val allowCustomDice = _lobbyState.value.allowCustomDiceForAll
        viewModelScope.launch {
            _lobbyState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val chosenTheme = LudoBoardThemePrefs.selectedTheme.value
                val result = repository.createRoom(
                    hostUid = activeUid,
                    username = username,
                    displayName = displayName,
                    photoUrl = photoUrl,
                    maxPlayers = maxPlayers,
                    allowCustomDiceForAll = allowCustomDice,
                    mode = selectedMode,
                    boardTheme = chosenTheme
                )
                result.onSuccess { code ->
                    roomThemeSyncedCode = code
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.LUDO_ROOM_CREATED,
                        screen = "LudoLobby",
                        payload = mapOf(
                            "roomCode" to code,
                            "maxPlayers" to maxPlayers,
                            "mode" to selectedMode.wire,
                            "boardTheme" to chosenTheme.wire,
                            "allowCustomDice" to allowCustomDice
                        ),
                        uidOverride = activeUid
                    )
                    attachToRoom(code)
                }.onFailure { err ->
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: DiagnosticErrorFormatter.format(err, "Failed to create Ludo room")
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.DB_ERROR,
                        screen = "LudoLobby",
                        payload = mapOf("action" to "createLudoRoom", "error" to msg),
                        uidOverride = activeUid
                    )
                    _lobbyState.update { it.copy(errorMessage = msg) }
                    _toastEvents.tryEmit(msg)
                }
            } finally {
                _lobbyState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun joinRoom(rawCode: String, username: String, displayName: String, photoUrl: String) {
        val code = LudoEngine.normalizeRoomCode(rawCode)
        _lobbyState.update { it.copy(joinCodeInput = code, errorMessage = null) }
        if (!LudoEngine.isValidRoomCode(code)) {
            _lobbyState.update { it.copy(errorMessage = "Enter a valid 6-character room code.") }
            return
        }
        val activeUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid
        if (activeUid.isNullOrBlank()) {
            val msg = "FirebaseAuthException: currentUser is null — sign in again before joining a Ludo room."
            _lobbyState.update { it.copy(errorMessage = msg) }
            _toastEvents.tryEmit(msg)
            return
        }
        // Already inside this room and healthy
        if (_boardState.value.activeRoomCode == code &&
            _boardState.value.roomError == null &&
            _boardState.value.meta != null
        ) return
        if (_lobbyState.value.isBusy) return
        ensureRealtimeConnected()

        viewModelScope.launch {
            _lobbyState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                // Leave any prior room cleanly before joining the new one
                val previousCode = _boardState.value.activeRoomCode
                if (previousCode != null && previousCode != code) {
                    detachRoomListeners()
                    repository.leaveRoom(previousCode, activeUid)
                }
                val result = repository.joinRoom(
                    rawCode = code,
                    uid = activeUid,
                    username = username,
                    displayName = displayName,
                    photoUrl = photoUrl
                )
                result.onSuccess { joinedCode ->
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.LUDO_ROOM_JOINED,
                        screen = "LudoLobby",
                        payload = mapOf("roomCode" to joinedCode),
                        uidOverride = activeUid
                    )
                    attachToRoom(joinedCode)
                }.onFailure { err ->
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: DiagnosticErrorFormatter.format(err, "Could not join room $code")
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.DB_ERROR,
                        screen = "LudoLobby",
                        payload = mapOf("action" to "joinLudoRoom", "roomCode" to code, "error" to msg),
                        uidOverride = activeUid
                    )
                    _lobbyState.update { it.copy(errorMessage = msg) }
                    _toastEvents.tryEmit(msg)
                }
            } finally {
                _lobbyState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun startMatch() {
        val code = _boardState.value.activeRoomCode?.trim()?.uppercase() ?: return
        if (isStartingMatch) return
        val activeUid = effectiveUserId()
        isStartingMatch = true
        viewModelScope.launch {
            try {
                repository.startMatch(code, activeUid).onSuccess { result ->
                    lastProcessedSeq = maxOf(lastProcessedSeq, result.game.seq)
                    lastValidRoom = LudoRoomSnapshot(
                        meta = result.meta,
                        players = result.players,
                        game = result.game
                    )
                    // Transition host directly into LudoGameScreen while keeping live RTDB listeners attached
                    _boardState.update { cur ->
                        cur.copy(
                            activeRoomCode = result.roomCode,
                            meta = result.meta,
                            players = result.players,
                            game = result.game,
                            isLoadingRoom = false,
                            roomError = null,
                            roomMissingConfirmed = false,
                            isMatchEntered = true
                        )
                    }
                    ActivityLogger.log(
                        eventType = ActivityLogEvent.LUDO_MATCH_STARTED,
                        screen = "LudoGame",
                        payload = mapOf(
                            "roomCode" to result.roomCode,
                            "playerCount" to result.players.size
                        ),
                        uidOverride = activeUid
                    )
                }.onFailure { err ->
                    reportDebugError("StartMatch", err)
                    _toastEvents.tryEmit(err.localizedMessage ?: "Unable to start match")
                }
            } finally {
                isStartingMatch = false
            }
        }
    }

    fun requestRematch() {
        val code = _boardState.value.activeRoomCode ?: return
        viewModelScope.launch {
            repository.requestRematch(
                roomCode = code,
                currentSnapshot = currentSnapshotForCommit(),
                serverNowMs = serverNowMs()
            ).onFailure { err ->
                reportDebugError("Rematch", err)
                _toastEvents.tryEmit(err.localizedMessage ?: "Unable to start rematch")
            }
        }
    }

    fun retryActiveRoom() {
        val code = _boardState.value.activeRoomCode?.trim()?.uppercase() ?: return
        ensureRealtimeConnected()
        attachToRoom(code, preserveExistingMatch = _boardState.value.isMatchEntered)
    }

    fun dismissRoomErrorToLobby() {
        val code = _boardState.value.activeRoomCode
        resetLocalRoomState()
        if (code != null) {
            repository.setRoomKeepSynced(code, false)
        }
    }

    fun leaveRoom() {
        val code = _boardState.value.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val mySeat = _boardState.value.playerByUid(activeUid)?.seat
        resetLocalRoomState()
        viewModelScope.launch {
            if (isAdminUser && mySeat != null && lastSyncedShieldKey?.endsWith(":true") == true) {
                repository.syncSeatShield(code, mySeat, shielded = false)
            }
            repository.leaveRoom(code, activeUid)
        }
    }

    /**
     * Suspends (bounded at 2s) while cleanly leaving any active RTDB room before sign-out revokes auth.
     */
    suspend fun leaveRoomAndAwait() {
        val code = _boardState.value.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val mySeat = _boardState.value.playerByUid(activeUid)?.seat
        resetLocalRoomState()
        withTimeoutOrNull(2_000L) {
            runCatching {
                if (isAdminUser && mySeat != null && lastSyncedShieldKey?.endsWith(":true") == true) {
                    repository.syncSeatShield(code, mySeat, shielded = false)
                }
                repository.leaveRoom(code, activeUid)
            }
        }
    }

    private fun resetLocalRoomState() {
        detachRoomListeners()
        lastValidRoom = null
        _boardState.value = LudoBoardUiState()
        _chatMessages.value = emptyList()
        _reactionBubbles.value = emptyMap()
        _unreadChatCount.value = 0
        _isChatExpanded.value = false
        _queuedDice.value = null
        _isAdminDockExpanded.value = false
        _adminOverrides.value = LudoAdminOverrides()
        lastSyncedShieldKey = null
        lastHandledTurnActionKey = null
        lastProcessedReactionId = null
        initialGameReactionSeeded = false
    }

    fun toggleAdminDockExpanded() {
        if (!isAdminUser || !currentAdminSettings.masterEnabled) return
        _isAdminDockExpanded.update { !it }
    }

    fun setAdminDockExpanded(expanded: Boolean) {
        _isAdminDockExpanded.value = expanded && isAdminUser && currentAdminSettings.masterEnabled
    }

    fun queueDice(value: Int?) {
        val isCustomAllowed = (isAdminUser && currentAdminSettings.masterEnabled) ||
            _boardState.value.meta?.allowCustomDiceForAll == true
        if (!isCustomAllowed) {
            _queuedDice.value = null
            return
        }
        val valid = value?.takeIf { it in 1..6 }
        _queuedDice.value = valid
        if (isAdminUser && currentAdminSettings.masterEnabled && valid != null) {
            ActivityLogger.log(
                eventType = ActivityLogEvent.ADMIN_DICE_OVERRIDE,
                screen = "LudoGame",
                payload = mapOf("roomCode" to (_boardState.value.activeRoomCode ?: ""), "queuedDice" to valid),
                uidOverride = currentUserId
            )
        }
    }

    fun setOpponentNextDice(targetSeat: Int, diceOrNull: Int?) {
        if (!isAdminUser || !currentAdminSettings.masterEnabled) return
        val code = _boardState.value.activeRoomCode ?: return
        ActivityLogger.log(
            eventType = ActivityLogEvent.ADMIN_DICE_OVERRIDE,
            screen = "LudoGame",
            payload = mapOf("roomCode" to code, "targetSeat" to targetSeat, "dice" to (diceOrNull ?: 0)),
            uidOverride = currentUserId
        )
        viewModelScope.launch {
            repository.setOpponentNextDice(code, targetSeat, diceOrNull).onFailure { err ->
                reportDebugError("AdminNextDice", err)
            }
        }
    }

    fun forceUnlockAdminToken() {
        if (!isAdminUser || !currentAdminSettings.masterEnabled) return
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val mySeat = state.playerByUid(effectiveUserId())?.seat ?: return
        viewModelScope.launch {
            repository.commitForceUnlockToken(
                roomCode = code,
                seat = mySeat,
                currentSnapshot = currentSnapshotForCommit(),
                serverNowMs = serverNowMs()
            ).onFailure { err ->
                reportDebugError("ForceUnlock", err)
            }
        }
    }

    fun jumpAdminTokenHome() {
        if (!isAdminUser || !currentAdminSettings.masterEnabled) return
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val mySeat = state.playerByUid(effectiveUserId())?.seat ?: return
        viewModelScope.launch {
            repository.commitJumpTokenHome(
                roomCode = code,
                seat = mySeat,
                currentSnapshot = currentSnapshotForCommit(),
                serverNowMs = serverNowMs()
            ).onFailure { err ->
                reportDebugError("JumpHome", err)
            }
        }
    }

    fun grantAdminExtraTurn() {
        if (!isAdminUser || !currentAdminSettings.masterEnabled) return
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val mySeat = state.playerByUid(effectiveUserId())?.seat ?: return
        viewModelScope.launch {
            repository.commitGrantExtraTurn(
                roomCode = code,
                seat = mySeat,
                currentSnapshot = currentSnapshotForCommit(),
                serverNowMs = serverNowMs()
            ).onFailure { err ->
                reportDebugError("GrantTurn", err)
            }
        }
    }

    fun triggerPanicPlayNormal(onDisableMaster: () -> Unit) {
        val state = _boardState.value
        val code = state.activeRoomCode
        val mySeat = state.playerByUid(effectiveUserId())?.seat
        _queuedDice.value = null
        _isAdminDockExpanded.value = false
        currentAdminSettings = currentAdminSettings.copy(masterEnabled = false)
        onDisableMaster()
        if (code != null && isAdminUser) {
            viewModelScope.launch {
                repository.clearAdminOverridesForRoom(code, mySeat).onFailure { err ->
                    reportDebugError("ResetAdmin", err)
                }
            }
        }
    }

    /**
     * Unified dice roll entry point — Admin, Host, and Guest all run the EXACT same `rollDice` path
     * writing targeted updates to `game` only, with zero writes to `adminOverrides`.
     */
    fun onRollDiceTapped(directDiceOverride: Int? = null) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val myPlayer = state.playerByUid(activeUid) ?: return
        val game = state.game
        if (state.meta?.status != LudoRoomStatus.PLAYING) return
        if (game.phase != LudoGamePhase.ROLL || game.turnSeat != myPlayer.seat) return
        if (state.isDiceRollingOptimistic || state.isAnimatingOrSubmitting) return

        val manualChoice = directDiceOverride?.takeIf { it in 1..6 } ?: _queuedDice.value
        if (manualChoice != null) {
            _queuedDice.value = null
        }

        val diceOverride: Int? = manualChoice ?: if (isAdminUser && currentAdminSettings.masterEnabled && currentAdminSettings.autoLuckyEnabled) {
            LudoEngine.pickSmartAdminDice(
                game = game,
                seat = myPlayer.seat,
                shieldedSeats = _adminOverrides.value.shieldedSeats
            )
        } else {
            null // Handled uniformly by LudoMathEngine inside repository.rollDice
        }
        val ignoreTripleSix = isAdminUser && currentAdminSettings.masterEnabled && currentAdminSettings.noTripleSixPenalty
        rollDice(
            roomCode = code,
            seat = myPlayer.seat,
            diceOverride = diceOverride,
            actorUid = activeUid,
            ignoreTripleSixPenalty = ignoreTripleSix
        )
    }

    /**
     * Single unified dice roll execution shared identically by Admin, Host, and Guest.
     */
    private fun rollDice(
        roomCode: String,
        seat: Int,
        diceOverride: Int?,
        actorUid: String,
        ignoreTripleSixPenalty: Boolean
    ) {
        FeedbackManager.playDiceRoll()
        val snapshotAtRoll = currentSnapshotForCommit()
        val overridesSnapshot = _adminOverrides.value
        val rollNowMs = serverNowMs()
        viewModelScope.launch {
            setSubmittingLocked(locked = true, diceRolling = true)
            _boardState.update { it.copy(optimisticDiceFace = Random.nextInt(1, 7)) }
            try {
                var committedFace: Int = diceOverride ?: Random.nextInt(1, 7)
                val commitJob = launch {
                    repository.rollDice(
                        roomCode = roomCode,
                        seat = seat,
                        dice = diceOverride,
                        actorUid = actorUid,
                        resetMissedTurns = true,
                        ignoreTripleSixPenalty = ignoreTripleSixPenalty,
                        currentSnapshot = snapshotAtRoll,
                        serverNowMs = rollNowMs,
                        cachedAdminOverrides = overridesSnapshot
                    ).onSuccess { resolved ->
                        if (resolved != null && resolved in 1..6) {
                            committedFace = resolved
                        }
                    }.onFailure { err ->
                        val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: DiagnosticErrorFormatter.format(err)
                        reportDebugError("RollDice", msg, emitToast = true)
                    }
                }

                // 480ms tumbling dice animation (8 x 60ms) synced with wooden rattle audio & haptics
                repeat(8) {
                    delay(60L)
                    _boardState.update { it.copy(optimisticDiceFace = Random.nextInt(1, 7)) }
                }
                commitJob.join()
                _boardState.update { it.copy(optimisticDiceFace = committedFace) }
                if (committedFace == 6) {
                    FeedbackManager.playRollSix()
                }
            } finally {
                setSubmittingLocked(locked = false, diceRolling = false)
                // Re-evaluate single-move auto-move / no-move auto-pass once the roll animation clears
                scheduleAutoActionIfNeeded(roomCode, _boardState.value.game)
            }
        }
    }

    /**
     * Unified token move entry point — Admin, Host, and Guest all run the EXACT same `moveToken` path.
     * Never silently drops a tap: if blocked by any guard, emits a brief diagnostic toast explaining why.
     */
    fun onTokenTapped(tokenIdx: Int) {
        val state = _boardState.value
        val code = state.activeRoomCode
        if (code == null) {
            _toastEvents.tryEmit("Wait: no active Ludo room")
            return
        }
        val activeUid = effectiveUserId()
        val myPlayer = state.playerByUid(activeUid)
        if (myPlayer == null) {
            _toastEvents.tryEmit("Wait: player seat not synced yet")
            return
        }
        val game = state.game
        val seatTokens = game.tokensForSeat(myPlayer.seat)
        val pos = seatTokens.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
        if (state.meta?.status != LudoRoomStatus.PLAYING) {
            _toastEvents.tryEmit("Wait: match status=${state.meta?.status?.wire ?: "loading"}")
            return
        }
        if (game.turnSeat != myPlayer.seat) {
            _toastEvents.tryEmit("Wait: not your turn (active seat=${game.turnSeat}, yours=${myPlayer.seat})")
            return
        }
        if (game.phase != LudoGamePhase.MOVE) {
            _toastEvents.tryEmit("Wait: phase=${game.phase.wire}, roll the dice first")
            return
        }
        if (state.isAnimatingOrSubmitting || state.isDiceRollingOptimistic) {
            _toastEvents.tryEmit("Wait: syncing previous move…")
            return
        }

        val valid = LudoEngine.computeMovableTokens(seatTokens, game.diceValue)
        if (tokenIdx !in valid) {
            _toastEvents.tryEmit(
                "Wait: piece #${tokenIdx + 1} cannot move (phase=${game.phase.wire}, dice=${game.diceValue}, pos=$pos)"
            )
            return
        }

        val turnActionKey = buildTurnActionKey(code, game)
        if (lastHandledTurnActionKey == turnActionKey) {
            _toastEvents.tryEmit("Wait: move seq=${canonicalActionSeq(game)} already syncing…")
            return
        }
        lastHandledTurnActionKey = turnActionKey

        autoActionJob?.cancel()
        moveToken(roomCode = code, seat = myPlayer.seat, tokenIdx = tokenIdx, actorUid = activeUid)
    }

    /**
     * Single unified token move execution shared identically by Admin, Host, and Guest.
     */
    private fun moveToken(roomCode: String, seat: Int, tokenIdx: Int, actorUid: String) {
        val snapshotAtMove = currentSnapshotForCommit()
        val overridesSnapshot = _adminOverrides.value
        val moveNowMs = serverNowMs()
        viewModelScope.launch {
            setSubmittingLocked(locked = true)
            try {
                repository.moveToken(
                    roomCode = roomCode,
                    seat = seat,
                    tokenIdx = tokenIdx,
                    actorUid = actorUid,
                    resetMissedTurns = true,
                    currentSnapshot = snapshotAtMove,
                    serverNowMs = moveNowMs,
                    cachedAdminOverrides = overridesSnapshot
                ).onSuccess { moved ->
                    if (!moved) {
                        // Allow retry if server snapshot was briefly stale
                        lastHandledTurnActionKey = null
                        _toastEvents.tryEmit("Move could not be applied — tap again")
                    }
                }.onFailure { err ->
                    lastHandledTurnActionKey = null
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: DiagnosticErrorFormatter.format(err)
                    reportDebugError("MoveToken", msg, emitToast = true)
                }
            } finally {
                setSubmittingLocked(locked = false)
            }
        }
    }

    /**
     * Single unified turn pass execution shared identically by Admin, Host, and Guest.
     */
    private fun passTurn(roomCode: String, expectedSeq: Long) {
        val snapshotAtPass = currentSnapshotForCommit()
        val passNowMs = serverNowMs()
        viewModelScope.launch {
            setSubmittingLocked(locked = true)
            try {
                repository.passTurn(
                    roomCode = roomCode,
                    expectedSeq = expectedSeq,
                    currentSnapshot = snapshotAtPass,
                    serverNowMs = passNowMs
                )
                    .onSuccess { passed ->
                        if (!passed) {
                            lastHandledTurnActionKey = null
                        }
                    }
                    .onFailure { err ->
                        lastHandledTurnActionKey = null
                        val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: DiagnosticErrorFormatter.format(err)
                        reportDebugError("PassTurn", msg, emitToast = true)
                    }
            } finally {
                setSubmittingLocked(locked = false)
            }
        }
    }

    fun sendInGameChat(text: String, isQuickEmoji: Boolean = false) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val me = state.playerByUid(activeUid) ?: return
        viewModelScope.launch {
            repository.sendChatMessage(
                roomCode = code,
                senderUid = activeUid,
                senderName = me.displayName.ifBlank { me.username },
                seat = me.seat,
                rawText = text,
                isQuickEmoji = isQuickEmoji
            ).onFailure { err ->
                reportDebugError("InGameChat", err)
            }
        }
    }

    fun sendBoardReaction(text: String) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val me = state.playerByUid(activeUid) ?: return
        val localId = "local_${System.currentTimeMillis()}_${me.seat}"
        showFloatingReactionBubble(me.seat, text, localId)
        viewModelScope.launch {
            repository.sendBoardReaction(
                roomCode = code,
                seat = me.seat,
                senderUid = activeUid,
                text = text
            ).onFailure { err ->
                reportDebugError("BoardReaction", err)
            }
        }
    }

    private fun attachToRoom(roomCode: String, preserveExistingMatch: Boolean = false) {
        val code = roomCode.trim().uppercase()
        detachRoomListeners()
        repository.setRoomKeepSynced(code, true)
        repository.attachPresence(code, effectiveUserId())
        val cached = lastValidRoom?.takeIf { it.meta.roomCode.equals(code, ignoreCase = true) }
        if (cached == null) {
            lastProcessedSeq = -1L
            lastTimeoutAttemptSeq = -1L
            lastProcessedChatId = null
            lastProcessedReactionId = null
            initialGameReactionSeeded = false
            seenChatIds.clear()
            seenReactionIds.clear()
            initialChatLoaded = false
            _chatMessages.value = emptyList()
            _reactionBubbles.value = emptyMap()
            _unreadChatCount.value = 0
        }
        reactionsAttachedAtMs = System.currentTimeMillis()
        _boardState.value = LudoBoardUiState(
            activeRoomCode = code,
            meta = cached?.meta,
            players = cached?.players.orEmpty(),
            game = cached?.game ?: LudoGameState(),
            isLoadingRoom = cached == null,
            isReconnecting = false,
            roomError = null,
            roomMissingConfirmed = false,
            debugBanner = null,
            isMatchEntered = preserveExistingMatch ||
                cached?.meta?.status == LudoRoomStatus.PLAYING ||
                cached?.meta?.status == LudoRoomStatus.FINISHED
        )

        // 1. Meta + Players listener — ZERO FALLBACKS: preserves lastValidRoom on ANY transient null/error,
        // NEVER kicks back to Lobby or replaces the board with a "Room not found" screen!
        metaJob = viewModelScope.launch {
            repository.observeMetaAndPlayers(code)
                .catch { err ->
                    _boardState.update { it.copy(isReconnecting = true) }
                    reportDebugError("ObserveMeta", err)
                }
                .collect { event ->
                    when (event) {
                        is LudoRoomMetaEvent.Loaded -> {
                            missingVerifyJob?.cancel()
                            missingVerifyJob = null
                            val mergedPlayers = if (event.players.isNotEmpty()) {
                                event.players
                            } else {
                                lastValidRoom?.players ?: _boardState.value.players
                            }
                            val currentGame = lastValidRoom?.game ?: _boardState.value.game
                            lastValidRoom = LudoRoomSnapshot(
                                meta = event.meta,
                                players = mergedPlayers,
                                game = currentGame
                            )
                            _boardState.update { cur ->
                                cur.copy(
                                    meta = event.meta,
                                    players = mergedPlayers,
                                    isLoadingRoom = false,
                                    isReconnecting = false,
                                    roomError = null,
                                    roomMissingConfirmed = false,
                                    isMatchEntered = cur.isMatchEntered ||
                                        event.meta.status == LudoRoomStatus.PLAYING ||
                                        event.meta.status == LudoRoomStatus.FINISHED
                                )
                            }
                        }

                        is LudoRoomMetaEvent.ParseError -> {
                            _boardState.update { it.copy(isReconnecting = true) }
                            reportDebugError("ParseMeta", event.message)
                        }

                        is LudoRoomMetaEvent.ReadError -> {
                            _boardState.update { it.copy(isReconnecting = true) }
                            reportDebugError("ObserveMeta", event.message)
                        }

                        LudoRoomMetaEvent.Missing -> {
                            // Keep lastValidRoom alive on screen; quietly show Reconnecting banner and re-verify
                            _boardState.update { it.copy(isReconnecting = true) }
                            if (missingVerifyJob?.isActive != true) {
                                missingVerifyJob = viewModelScope.launch {
                                    delay(2_000L)
                                    val verified = repository.verifyRoomExists(code)
                                    if (_boardState.value.activeRoomCode != code) return@launch
                                    verified.onSuccess { snapshot ->
                                        if (snapshot != null) {
                                            val mergedGame = if (canonicalActionSeq(snapshot.game) >= canonicalActionSeq(_boardState.value.game)) {
                                                snapshot.game
                                            } else {
                                                _boardState.value.game
                                            }
                                            val mergedPlayers = snapshot.players.ifEmpty {
                                                lastValidRoom?.players ?: _boardState.value.players
                                            }
                                            lastValidRoom = LudoRoomSnapshot(
                                                meta = snapshot.meta,
                                                players = mergedPlayers,
                                                game = mergedGame
                                            )
                                            _boardState.update { cur ->
                                                cur.copy(
                                                    meta = snapshot.meta,
                                                    players = mergedPlayers,
                                                    game = mergedGame,
                                                    isLoadingRoom = false,
                                                    isReconnecting = false,
                                                    roomError = null,
                                                    roomMissingConfirmed = false,
                                                    isMatchEntered = cur.isMatchEntered ||
                                                        snapshot.meta.status == LudoRoomStatus.PLAYING ||
                                                        snapshot.meta.status == LudoRoomStatus.FINISHED
                                                )
                                            }
                                        }
                                        // Even if verify returns null, NEVER kick or blank the live board — keep isReconnecting = true
                                    }.onFailure { err ->
                                        reportDebugError("VerifyRoom", err)
                                    }
                                }
                            }
                        }
                    }
                }
        }

        // Background read-only admin overrides cache so rollDice/moveToken need zero extra .get() calls
        startAdminOverridesObserver(code)

        // 2. Game state listener (isolated from chat & reactions; ignores transient nulls and never wipes board)
        gameJob = viewModelScope.launch {
            repository.observeGameState(code)
                .catch { err ->
                    _boardState.update { it.copy(isReconnecting = true) }
                    reportDebugError("ObserveGame", err)
                }
                .collect { gameResult ->
                    gameResult.onFailure { err ->
                        _boardState.update { it.copy(isReconnecting = true) }
                        reportDebugError("ObserveGame", err)
                        return@collect
                    }
                    // Ignore transient null game snapshots while preserving lastValidRoom.game
                    val incomingGame = gameResult.getOrNull()
                    if (incomingGame == null) {
                        _boardState.update { it.copy(isReconnecting = true) }
                        return@collect
                    }

                    // Ignore stale or out-of-order actionSeq packets
                    val incomingSeq = canonicalActionSeq(incomingGame)
                    if (incomingSeq < lastProcessedSeq) return@collect
                    val isNewSeq = incomingSeq > lastProcessedSeq
                    lastProcessedSeq = incomingSeq

                    lastValidRoom = (lastValidRoom ?: LudoRoomSnapshot(
                        meta = _boardState.value.meta ?: LudoRoomMeta(roomCode = code),
                        players = _boardState.value.players
                    )).copy(game = incomingGame)

                    _boardState.update { cur ->
                        cur.copy(
                            game = incomingGame,
                            isReconnecting = false,
                            isDiceRollingOptimistic = if (incomingGame.phase != LudoGamePhase.ROLL) {
                                false
                            } else {
                                cur.isDiceRollingOptimistic
                            }
                        )
                    }

                    if (isNewSeq) {
                        handleGameActionEffects(code, incomingGame)
                    }
                }
        }

        // 2b. Decoupled sibling reactions listener (`ludoRooms/{code}/reactions`) — NEVER touches `game` or `tokens`
        reactionsJob = viewModelScope.launch {
            repository.observeBoardReactions(code)
                .catch { Log.w(TAG, "Board reactions flow error: ${it.message}") }
                .collect { reaction ->
                    if (reaction.id.isBlank() || reaction.id in seenReactionIds) return@collect
                    seenReactionIds.add(reaction.id)
                    // Skip stale reactions that existed before joining
                    if (reaction.ts > 0L && reaction.ts < reactionsAttachedAtMs - 5_000L) return@collect
                    showFloatingReactionBubble(
                        seat = reaction.seat,
                        text = reaction.text,
                        messageId = reaction.id
                    )
                }
        }

        // 3. In-game chat listener (limitToLast(30), decoupled from board)
        chatJob = viewModelScope.launch {
            repository.observeInGameChat(code)
                .catch { Log.w(TAG, "Chat flow error: ${it.message}") }
                .collect { messages ->
                    _chatMessages.value = messages
                    if (!initialChatLoaded) {
                        initialChatLoaded = true
                        messages.forEach { seenChatIds.add(it.id) }
                        lastProcessedChatId = messages.lastOrNull()?.id
                        return@collect
                    }

                    val activeUid = effectiveUserId()
                    val newMessages = messages.filter { it.id !in seenChatIds }
                    newMessages.forEach { msg ->
                        seenChatIds.add(msg.id)
                        showFloatingReactionBubble(msg.seat, msg.text, msg.id)
                        if (!_isChatExpanded.value && msg.senderUid != activeUid) {
                            _unreadChatCount.update { it + 1 }
                        }
                    }
                    lastProcessedChatId = messages.lastOrNull()?.id
                }
        }

        // 4. Server-synced turn timer + offline >5s watchdog
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(250L)
                tickTurnTimer(code)
            }
        }
    }

    private fun handleGameActionEffects(roomCode: String, game: LudoGameState) {
        val action = game.lastAction
        val state = _boardState.value

        if ((action.type == LudoActionType.MOVE || action.type == LudoActionType.CAPTURE) &&
            action.fromStep != action.toStep
        ) {
            val isUnlock = action.fromStep == LudoEngine.BASE_STEP && action.toStep == LudoEngine.START_STEP
            val hops = if (isUnlock) 1 else (action.toStep - action.fromStep).coerceAtLeast(1)
            val animDurationMs = (if (isUnlock) 260L else hops * 210L) +
                (if (action.type == LudoActionType.CAPTURE) 420L else 0L) + 250L
            estimatedAnimEndAtMs = maxOf(
                estimatedAnimEndAtMs,
                SystemClock.elapsedRealtime() + animDurationMs
            )
        }

        // Audio & haptics for hops, captures, safe stars, home, and win are synchronized inside LudoBoardCanvas
        when (action.type) {
            LudoActionType.TRIPLE_SIX -> {
                showBanner("3 SIXES BURNED 💀")
            }
            LudoActionType.CAPTURE -> {
                showBanner("KNOCKOUT! +1 Roll 💥")
            }
            LudoActionType.MOVE -> {
                if (action.toStep == LudoEngine.HOME_STEP) {
                    showBanner("HOME! +1 Roll 🏆")
                } else {
                    val landedGlobal = LudoEngine.toGlobalOuterIndex(action.seat, action.toStep)
                    if (landedGlobal != null && landedGlobal in LudoEngine.STAR_GLOBAL_INDICES) {
                        showBanner("SAFE! ⭐")
                    }
                }
            }
            LudoActionType.SKIP -> {
                showBanner("No moves")
            }
            else -> Unit
        }

        // Live On-Board Winner Sign celebration: fires the instant a player claims #1 (even in 3-4P!)
        val effectiveMatchId = game.matchId.ifBlank { "${roomCode}_m${game.seq.coerceAtLeast(1L)}" }
        if (lastCelebratedMatchId != effectiveMatchId && game.finishOrder.isEmpty()) {
            lastCelebratedMatchId = effectiveMatchId
            lastCelebratedFinishCount = 0
        }
        val currentFinishCount = game.finishOrder.size
        if (currentFinishCount > lastCelebratedFinishCount) {
            val newlyAddedSeat = game.finishOrder.getOrNull(lastCelebratedFinishCount)
            val newRank = lastCelebratedFinishCount + 1
            lastCelebratedMatchId = effectiveMatchId
            lastCelebratedFinishCount = currentFinishCount
            if (newlyAddedSeat != null) {
                val winnerName = state.playerBySeat(newlyAddedSeat)?.let {
                    it.displayName.ifBlank { it.handle }
                } ?: LudoSeat.fromIndex(newlyAddedSeat).label
                if (newRank == 1) {
                    FeedbackManager.playVictory()
                    showBanner("🏆 $winnerName TOPPED THE GAME!")
                } else if (newRank == 2 && game.phase != LudoGamePhase.FINISHED) {
                    FeedbackManager.playHomeReached()
                    showBanner("🥈 $winnerName locked #2!")
                }
            }
        }

        if (game.phase == LudoGamePhase.FINISHED) {
            autoActionJob?.cancel()
            val matchKey = game.matchId.ifBlank { "$roomCode:${game.seq}" }
            val activeUid = effectiveUserId()
            if (lastLoggedFinishedKey != matchKey) {
                lastLoggedFinishedKey = matchKey
                val mySeat = state.playerByUid(activeUid)?.seat
                val winnerSeat = game.finishOrder.firstOrNull()
                val didWin = (mySeat != null && winnerSeat == mySeat) ||
                    (game.winners.firstOrNull() == activeUid)
                ActivityLogger.log(
                    eventType = ActivityLogEvent.LUDO_MATCH_FINISHED,
                    screen = "LudoGame",
                    payload = mapOf(
                        "roomCode" to roomCode,
                        "matchId" to matchKey,
                        "didWin" to didWin,
                        "finishOrder" to game.finishOrder
                    ),
                    uidOverride = activeUid
                )
                viewModelScope.launch {
                    repository.recordOwnMatchStats(
                        uid = activeUid,
                        matchId = matchKey,
                        didWin = didWin
                    )
                    refreshTopChampions()
                }
            }
            return
        }

        scheduleAutoActionIfNeeded(roomCode, game)
    }

    /**
     * Single-owner Auto-Pass (700ms when 0 moves) and Auto-Move (450ms ONLY when valid.size == 1).
     * Runs strictly on the active player's device and keys strictly on `${roomCode}_${actionSeq}`
     * so repeated bonus rolls with the same dice face NEVER collide or deadlock.
     */
    private fun scheduleAutoActionIfNeeded(roomCode: String, game: LudoGameState) {
        val state = _boardState.value
        val activeUid = effectiveUserId()
        val myPlayer = state.playerByUid(activeUid)
        if (state.meta?.status != LudoRoomStatus.PLAYING ||
            game.phase != LudoGamePhase.MOVE ||
            myPlayer == null ||
            game.turnSeat != myPlayer.seat
        ) {
            return
        }
        if (game.currentTurnUid.isNotBlank() && game.currentTurnUid != activeUid) {
            return
        }

        val actionSeq = canonicalActionSeq(game)
        val turnActionKey = buildTurnActionKey(roomCode, game)
        if (lastHandledTurnActionKey == turnActionKey) return

        autoActionJob?.cancel()
        val animWaitMs = (estimatedAnimEndAtMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        val valid = LudoEngine.getValidTokenIndices(game, myPlayer.seat, game.diceValue)

        if (valid.isEmpty()) {
            showBanner("No valid moves")
            autoActionJob = viewModelScope.launch {
                delay(maxOf(700L, animWaitMs + 180L))
                var waited = 0
                while ((_boardState.value.isAnimatingOrSubmitting || _boardState.value.isDiceRollingOptimistic) && waited < 25) {
                    delay(40L)
                    waited++
                }
                val cur = _boardState.value
                if (canonicalActionSeq(cur.game) != actionSeq ||
                    cur.game.phase != LudoGamePhase.MOVE ||
                    cur.game.turnSeat != myPlayer.seat
                ) {
                    return@launch
                }
                if (cur.isAnimatingOrSubmitting || cur.isDiceRollingOptimistic || lastHandledTurnActionKey == turnActionKey) {
                    return@launch
                }
                lastHandledTurnActionKey = turnActionKey
                passTurn(roomCode, expectedSeq = actionSeq)
            }
        } else {
            val autoToken = LudoEngine.findAutoMoveTokenIndex(game, myPlayer.seat, game.diceValue)
            if (autoToken != null) {
                autoActionJob = viewModelScope.launch {
                    delay(maxOf(450L, animWaitMs + 160L))
                    var waited = 0
                    while ((_boardState.value.isAnimatingOrSubmitting || _boardState.value.isDiceRollingOptimistic) && waited < 25) {
                        delay(40L)
                        waited++
                    }
                    val cur = _boardState.value
                    if (canonicalActionSeq(cur.game) != actionSeq ||
                        cur.game.phase != LudoGamePhase.MOVE ||
                        cur.game.turnSeat != myPlayer.seat
                    ) {
                        return@launch
                    }
                    if (cur.isAnimatingOrSubmitting || cur.isDiceRollingOptimistic || lastHandledTurnActionKey == turnActionKey) {
                        return@launch
                    }
                    lastHandledTurnActionKey = turnActionKey
                    moveToken(
                        roomCode = roomCode,
                        seat = myPlayer.seat,
                        tokenIdx = autoToken,
                        actorUid = activeUid
                    )
                }
            }
        }
    }

    private fun tickTurnTimer(roomCode: String) {
        val state = _boardState.value
        val meta = state.meta ?: return
        val game = state.game
        if (meta.status != LudoRoomStatus.PLAYING || game.phase == LudoGamePhase.FINISHED) {
            if (state.turnRemainingFraction != 1f) {
                _boardState.update {
                    it.copy(
                        turnRemainingFraction = 1f,
                        turnRemainingSeconds = LudoEngine.TURN_DURATION_SECONDS
                    )
                }
            }
            offlineStartMs = null
            offlineTrackedSeat = -1
            return
        }

        val nowServerMs = serverNowMs()
        val startedAt = if (game.turnStartedAt > 0L) game.turnStartedAt else nowServerMs
        val effectiveExpiresAt = if (game.turnExpiresAt > 0L) {
            game.turnExpiresAt
        } else {
            startedAt + LudoEngine.TURN_DURATION_MS
        }
        val remainingMs = (effectiveExpiresAt - nowServerMs).coerceAtLeast(0L)
        val fraction = (remainingMs.toFloat() / LudoEngine.TURN_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        val seconds = ((remainingMs + 999L) / 1000L).toInt().coerceIn(0, LudoEngine.TURN_DURATION_SECONDS)

        _boardState.update {
            it.copy(turnRemainingFraction = fraction, turnRemainingSeconds = seconds)
        }

        // Track if active player is offline for >=5 seconds
        val activePlayer = state.playerBySeat(game.turnSeat)
        val activeOfflineLongEnough = if (activePlayer != null && !activePlayer.online) {
            if (offlineTrackedSeat != game.turnSeat || offlineStartMs == null) {
                offlineTrackedSeat = game.turnSeat
                offlineStartMs = nowServerMs
                false
            } else {
                (nowServerMs - (offlineStartMs ?: nowServerMs)) >= LudoEngine.OFFLINE_GRACE_MS
            }
        } else {
            offlineTrackedSeat = -1
            offlineStartMs = null
            false
        }

        // Require a full 5-second server-clock grace buffer past turnExpiresAt before any peer triggers timeout skip
        val timedOut = nowServerMs > effectiveExpiresAt + 5_000L
        if (!timedOut && !activeOfflineLongEnough) return
        if (state.isAnimatingOrSubmitting || state.isDiceRollingOptimistic) return
        if (SystemClock.elapsedRealtime() < estimatedAnimEndAtMs) return
        val actionSeq = canonicalActionSeq(game)
        if (lastTimeoutAttemptSeq == actionSeq) return

        // Deterministic seat-based coordinator (identical for Host, Admin, and Client — zero isHost branching)
        val onlinePlayers = state.orderedPlayers.filter { it.online }
        val coordinatorUid = onlinePlayers.minByOrNull { it.seat }?.uid ?: return

        if (coordinatorUid == effectiveUserId()) {
            lastTimeoutAttemptSeq = actionSeq
            val snapshotAtTimeout = currentSnapshotForCommit()
            val overridesSnapshot = _adminOverrides.value
            viewModelScope.launch {
                repository.commitTimeoutAutoPlay(
                    roomCode = roomCode,
                    expectedSeq = actionSeq,
                    activeSeat = game.turnSeat,
                    currentSnapshot = snapshotAtTimeout,
                    serverNowMs = nowServerMs,
                    cachedAdminOverrides = overridesSnapshot
                ).onFailure { err ->
                    lastTimeoutAttemptSeq = -1L
                    reportDebugError("AutoPlay", err)
                }
            }
        }
    }

    private fun showBanner(message: String) {
        bannerClearJob?.cancel()
        _boardState.update { it.copy(bannerMessage = message) }
        bannerClearJob = viewModelScope.launch {
            delay(2000L)
            _boardState.update { it.copy(bannerMessage = null) }
        }
    }

    private fun showFloatingReactionBubble(seat: Int, text: String, messageId: String) {
        val bubble = LudoReactionBubble(seat = seat, text = text, messageId = messageId)
        _reactionBubbles.update { it + (seat to bubble) }
        viewModelScope.launch {
            delay(3500L)
            _reactionBubbles.update { map ->
                if (map[seat]?.messageId == messageId) map - seat else map
            }
        }
    }

    private fun startAdminOverridesObserver(roomCode: String) {
        adminOverridesJob?.cancel()
        adminOverridesJob = viewModelScope.launch {
            repository.observeAdminOverrides(roomCode)
                .catch { Log.w(TAG, "Admin overrides error: ${it.message}") }
                .collect { overrides ->
                    _adminOverrides.value = overrides
                }
        }
    }

    private fun detachRoomListeners() {
        metaJob?.cancel()
        gameJob?.cancel()
        reactionsJob?.cancel()
        chatJob?.cancel()
        adminOverridesJob?.cancel()
        timerJob?.cancel()
        autoActionJob?.cancel()
        bannerClearJob?.cancel()
        missingVerifyJob?.cancel()
        submittingSafetyJob?.cancel()
        metaJob = null
        gameJob = null
        reactionsJob = null
        chatJob = null
        adminOverridesJob = null
        timerJob = null
        autoActionJob = null
        bannerClearJob = null
        missingVerifyJob = null
        submittingSafetyJob = null
        lastSyncedShieldKey = null
        repository.detachPresence()
    }

    override fun onCleared() {
        // NEVER delete or leave the room automatically on lifecycle destruction/recomposition.
        // Rooms are only left or deleted when the user explicitly taps "Leave Room" or signs out.
        serverOffsetJob?.cancel()
        serverOffsetJob = null
        detachRoomListeners()
        soundEffects.release()
        super.onCleared()
    }

    companion object {
        private const val TAG = "LudoViewModel"
    }
}
