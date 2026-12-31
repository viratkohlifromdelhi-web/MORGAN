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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import com.example.BuildConfig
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
    val selectedRules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
    val allowCustomDiceForAll: Boolean = false,
    val joinCodeInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null
)

enum class LudoBannerKind {
    EVENT,
    ERROR,
    HOME,
    CAPTURE
}

data class LudoBoardUiState(
    val activeRoomCode: String? = null,
    val meta: LudoRoomMeta? = null,
    val players: Map<String, LudoPlayer> = emptyMap(),
    val game: LudoGameState = LudoGameState(),
    val optimisticPreviewGame: LudoGameState? = null,
    val optimisticMoveKey: String? = null,
    val isSubmitting: Boolean = false,
    val isSubmittingMove: Boolean = false,
    val pendingMoveTokenId: Int? = null,
    val showRetryDicePill: Boolean = false,
    val isDiceRollingOptimistic: Boolean = false,
    val isAnimatingOrSubmitting: Boolean = false,
    val optimisticDiceFace: Int = 1,
    val turnRemainingFraction: Float = 1f,
    val turnRemainingSeconds: Int = LudoEngine.TURN_DURATION_SECONDS,
    val turnRemainingMs: Long = LudoEngine.TURN_DURATION_MS,
    val turnTimerKey: String = "",
    val bannerMessage: String? = null,
    val bannerKind: LudoBannerKind = LudoBannerKind.EVENT,
    val debugBanner: String? = null,
    val isLoadingRoom: Boolean = false,
    val isReconnecting: Boolean = false,
    val roomError: String? = null,
    val roomMissingConfirmed: Boolean = false,
    val isMatchEntered: Boolean = false
) {
    val displayGame: LudoGameState get() = optimisticPreviewGame ?: game
    val orderedPlayers: List<LudoPlayer> get() = players.values.sortedBy { it.seat }
    val activeSeats: List<Int> get() = orderedPlayers.filter { !it.isLeft }.map { it.seat }
    val leftSeats: Set<Int> get() = orderedPlayers.filter { it.isLeft }.map { it.seat }.toSet()
    val isSixPlayerBoard: Boolean
        get() = (meta?.isSixPlayerBoard == true) || players.values.any { it.seat >= 4 }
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

    private val _topChampions = MutableStateFlow(com.example.data.AppPreloader.cachedTopChampions.value)
    val topChampions: StateFlow<List<LudoChampionEntry>> = _topChampions.asStateFlow()

    private val _activeSoundboardEvent = MutableStateFlow<LudoSoundboardEvent?>(null)
    val activeSoundboardEvent: StateFlow<LudoSoundboardEvent?> = _activeSoundboardEvent.asStateFlow()

    private val _activeRivalryText = MutableStateFlow<String?>(null)
    val activeRivalryText: StateFlow<String?> = _activeRivalryText.asStateFlow()

    private var lastCelebratedMatchId: String = ""
    private var lastCelebratedFinishCount: Int = 0
    private var roomThemeSyncedCode: String? = null

    private var serverTimeOffsetMs: Long = 0L
    private var lastTimerTurnKey: String = ""
    private var lastShownTurnSeconds: Int = LudoEngine.TURN_DURATION_SECONDS
    private var lastProcessedSeq: Long = -1L
    private var lastCompletedRollId: Long = 0L
    private var lastProcessedChatId: String? = null
    private var lastProcessedReactionId: String? = null
    private var lastProcessedSoundboardId: String? = null
    private var lastSoundboardSentAtMs: Long = 0L
    private var lastRivalryPairKey: String? = null
    private var initialGameReactionSeeded: Boolean = false
    private var seenChatIds: MutableSet<String> = mutableSetOf()
    private var initialChatLoaded = false

    private var serverOffsetJob: Job? = null
    private var connectedJob: Job? = null
    private var metaJob: Job? = null
    private var gameJob: Job? = null
    private var reactionsJob: Job? = null
    private var soundboardJob: Job? = null
    private var soundboardClearJob: Job? = null
    private var rivalryJob: Job? = null
    private var chatJob: Job? = null
    private var adminOverridesJob: Job? = null
    private var timerJob: Job? = null
    private var turnHealthJob: Job? = null
    private var autoActionJob: Job? = null
    private var rapidAiJob: Job? = null
    private var bannerClearJob: Job? = null
    private var missingVerifyJob: Job? = null
    private var submittingSafetyJob: Job? = null
    private var moveSafetyJob: Job? = null
    private var isStartingMatch: Boolean = false
    private var offlineStartMs: Long? = null
    private var offlineTrackedSeat: Int = -1
    private var lastTimeoutAttemptSeq: Long = -1L
    private var lastRepairAttemptSeq: Long = -1L
    private var lastHandledTurnActionKey: String? = null
    private var lastRollLockKey: String? = null
    private var lastMoveLockKey: String? = null
    private var stallTrackedSeq: Long = -1L
    private var stallTurnLocalStartMs: Long = 0L
    private var lastSyncedShieldKey: String? = null
    private var lastLoggedFinishedKey: String? = null
    private var lastValidRoom: LudoRoomSnapshot? = null
    private var previousOnlineByUid: Map<String, Boolean> = emptyMap()
    private var estimatedAnimEndAtMs: Long = 0L
    private val _isUiTurnAnimating = MutableStateFlow(false)
    private var seenReactionIds: MutableSet<String> = mutableSetOf()
    private var reactionsAttachedAtMs: Long = 0L

    fun setUiTurnAnimating(animating: Boolean) {
        _isUiTurnAnimating.value = animating
    }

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

    private fun setMoveSubmittingLocked(locked: Boolean, tokenId: Int? = null) {
        moveSafetyJob?.cancel()
        moveSafetyJob = null
        _boardState.update { cur ->
            cur.copy(
                isSubmitting = locked,
                isSubmittingMove = locked,
                pendingMoveTokenId = if (locked) tokenId else null,
                isAnimatingOrSubmitting = locked
            )
        }
        if (locked) {
            moveSafetyJob = viewModelScope.launch {
                delay(MOVE_SUBMIT_SAFETY_TIMEOUT_MS)
                val cur = _boardState.value
                if (cur.isSubmittingMove || cur.pendingMoveTokenId != null) {
                    if (BuildConfig.DEBUG) {
                        Log.w("MorganLudoAudit", "Safety timeout (2.5s) cleared stale isSubmittingMove/pendingMoveTokenId=${cur.pendingMoveTokenId}")
                    }
                    lastHandledTurnActionKey = null
                    lastMoveLockKey = null
                    _boardState.update {
                        it.copy(
                            isSubmitting = false,
                            isSubmittingMove = false,
                            pendingMoveTokenId = null,
                            isAnimatingOrSubmitting = false
                        )
                    }
                }
            }
        }
    }

    private fun setSubmittingLocked(locked: Boolean, diceRolling: Boolean? = null) {
        submittingSafetyJob?.cancel()
        submittingSafetyJob = null
        _boardState.update { cur ->
            cur.copy(
                isSubmitting = locked,
                isAnimatingOrSubmitting = locked,
                showRetryDicePill = if (locked) false else cur.showRetryDicePill,
                isDiceRollingOptimistic = diceRolling ?: if (!locked) false else cur.isDiceRollingOptimistic
            )
        }
        if (locked) {
            // Failsafe watchdog just above LUDO_ACTION_TIMEOUT_MS: guarantees input NEVER deadlocks
            submittingSafetyJob = viewModelScope.launch {
                delay(LUDO_ACTION_TIMEOUT_MS + 1_500L)
                val cur = _boardState.value
                if (cur.isSubmitting || cur.isAnimatingOrSubmitting || cur.isDiceRollingOptimistic) {
                    Log.w(TAG, "Failsafe unlocked Ludo submission lock — showing retry pill")
                    lastRollLockKey = null
                    _boardState.update {
                        it.copy(
                            isSubmitting = false,
                            isSubmittingMove = false,
                            pendingMoveTokenId = null,
                            isAnimatingOrSubmitting = false,
                            isDiceRollingOptimistic = false,
                            showRetryDicePill = true
                        )
                    }
                }
            }
        }
    }

    fun clearRetryDicePill() {
        _boardState.update { it.copy(showRetryDicePill = false) }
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
            if (champs.isNotEmpty()) {
                _topChampions.value = champs
                com.example.data.AppPreloader.updateTopChampions(champs)
            }
        }
    }

    fun sendDirectLudoInvites(
        targetUids: List<String>,
        roomCode: String,
        fromName: String
    ) {
        val normalizedCode = roomCode.trim().uppercase()
        if (normalizedCode.isBlank()) return
        val myUid = effectiveUserId()
        val mode = _boardState.value.meta?.mode ?: _lobbyState.value.selectedMode
        val boardTheme = LudoBoardThemePrefs.selectedTheme.value
        val recipients = targetUids.map { it.trim() }.filter { it.isNotBlank() && it != myUid }.distinct()
        if (recipients.isEmpty()) return
        viewModelScope.launch {
            recipients.forEach { targetUid ->
                repository.sendDirectLudoInvite(
                    targetUid = targetUid,
                    roomCode = normalizedCode,
                    fromUid = myUid,
                    fromName = fromName,
                    mode = mode,
                    boardTheme = boardTheme
                )
            }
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
        val clamped = count.coerceIn(2, 6)
        _lobbyState.update {
            it.copy(
                selectedMaxPlayers = clamped,
                selectedRules = it.selectedRules.normalized(clamped),
                errorMessage = null
            )
        }
    }

    fun selectGameMode(mode: LudoGameMode) {
        _lobbyState.update {
            val nextRules = it.selectedRules.copy(tokensPerPlayer = mode.tokensToWin)
            it.copy(selectedMode = mode, selectedRules = nextRules, errorMessage = null)
        }
    }

    fun selectRules(rules: LudoRulesConfig) {
        _lobbyState.update {
            val norm = rules.normalized(it.selectedMaxPlayers)
            it.copy(
                selectedRules = norm,
                selectedMode = norm.legacyGameMode,
                errorMessage = null
            )
        }
    }

    fun applyRulesPreset(preset: LudoRulesPreset) {
        _lobbyState.update {
            val nextMax = if (preset == LudoRulesPreset.TEAM_2V2) 4 else it.selectedMaxPlayers
            val nextRules = preset.toConfig(nextMax).normalized(nextMax)
            it.copy(
                selectedMaxPlayers = nextMax,
                selectedRules = nextRules,
                selectedMode = nextRules.legacyGameMode,
                errorMessage = null
            )
        }
    }

    fun selectLudoMode(mode: LudoMode) {
        _lobbyState.update {
            val nextRules = when (mode) {
                LudoMode.CLASSICAL -> it.selectedRules.pureClassic().normalized(it.selectedMaxPlayers)
                LudoMode.ALPHA -> {
                    val sub = it.selectedRules.alphaSubtype ?: LudoAlphaSubtype.DYNAMIC_ARENA
                    LudoRulesConfig.alphaWithSubtype(sub, it.selectedMaxPlayers)
                        .copy(colorblindShapes = it.selectedRules.colorblindShapes)
                }
            }
            it.copy(
                selectedRules = nextRules,
                selectedMode = nextRules.legacyGameMode,
                errorMessage = null
            )
        }
    }

    fun selectAlphaSubtype(subtype: LudoAlphaSubtype) {
        _lobbyState.update {
            val nextMax = if (subtype == LudoAlphaSubtype.TEAM_2V2) 4 else it.selectedMaxPlayers
            val nextRules = LudoRulesConfig.alphaWithSubtype(subtype, nextMax)
                .copy(colorblindShapes = it.selectedRules.colorblindShapes)
            it.copy(
                selectedMaxPlayers = nextMax,
                selectedRules = nextRules,
                selectedMode = nextRules.legacyGameMode,
                errorMessage = null
            )
        }
    }

    fun updateWaitingRoomRules(rules: LudoRulesConfig) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val meta = state.meta ?: return
        val activeUid = effectiveUserId()
        if (meta.hostUid != activeUid || meta.status != LudoRoomStatus.WAITING) return
        val normalized = rules.normalized(meta.maxPlayers)
        // Optimistic update for snappy chips
        _boardState.update { cur ->
            cur.copy(meta = cur.meta?.copy(rules = normalized, mode = normalized.legacyGameMode))
        }
        viewModelScope.launch {
            repository.updateRoomRules(code, meta.maxPlayers, normalized)
                .onFailure { err ->
                    _toastEvents.tryEmit(err.localizedMessage ?: "Failed to save room rules")
                }
        }
    }

    fun updateRoomRules(rules: LudoRulesConfig) {
        if (_boardState.value.activeRoomCode != null && _boardState.value.meta?.status == LudoRoomStatus.WAITING) {
            updateWaitingRoomRules(rules)
        } else {
            selectRules(rules)
        }
    }

    fun activateReadyCard() {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val myPlayer = state.playerByUid(activeUid) ?: return
        val game = state.game
        val rules = state.meta?.effectiveRules ?: return
        if (state.meta?.status != LudoRoomStatus.PLAYING) return
        if (rules.ruleset != ArenaRuleset.DYNAMIC_ARENA || !rules.momentumCardsEnabled) return
        if (game.turnSeat != myPlayer.seat) return
        val card = LudoTacticalCard.fromWire(game.readyCard[activeUid]) ?: return
        if (LudoEngine.isInEndgame(game.tokens, myPlayer.seat, state.isSixPlayerBoard)) {
            showBanner("Cards locked in endgame", kind = LudoBannerKind.ERROR, durationMs = 1_300L)
            return
        }
        val snap = currentSnapshotForCommit()
        when (card) {
            LudoTacticalCard.TWIN_DICE -> {
                if (!rules.isTwinsEnabled) return
                if (game.phase != LudoGamePhase.ROLL || game.usedCardThisTurn || game.pendingTwinDice.isNotEmpty()) return
                setSubmittingLocked(locked = true)
                viewModelScope.launch {
                    try {
                        repository.activateTwinDice(code, myPlayer.seat, activeUid, snap, serverNowMs())
                            .onSuccess { offered ->
                                if (!offered.isNullOrEmpty()) {
                                    showBanner("TWIN DICE! 🎲", kind = LudoBannerKind.EVENT, durationMs = 1_300L)
                                }
                            }
                            .onFailure { err ->
                                reportDebugError(
                                    "TwinDice",
                                    err.localizedMessage ?: DiagnosticErrorFormatter.format(err),
                                    emitToast = true
                                )
                            }
                    } finally {
                        setSubmittingLocked(locked = false)
                    }
                }
            }
            LudoTacticalCard.REVENGE_DEPLOY -> {
                if (game.phase != LudoGamePhase.ROLL || game.usedCardThisTurn) return
                setSubmittingLocked(locked = true)
                viewModelScope.launch {
                    try {
                        repository.activateRevengeDeploy(code, myPlayer.seat, activeUid, snap)
                            .onSuccess { unlocked ->
                                if (unlocked != null) {
                                    showBanner("REVENGE DEPLOY! 🚀", kind = LudoBannerKind.HOME, durationMs = 1_300L)
                                }
                            }
                            .onFailure { err ->
                                reportDebugError(
                                    "RevengeDeploy",
                                    err.localizedMessage ?: DiagnosticErrorFormatter.format(err),
                                    emitToast = true
                                )
                            }
                    } finally {
                        setSubmittingLocked(locked = false)
                    }
                }
            }
            LudoTacticalCard.TACTICAL_NUDGE -> {
                showBanner("Tap -1 or +1 after rolling", kind = LudoBannerKind.EVENT, durationMs = 1_200L)
            }
        }
    }

    fun chooseTwinDie(die: Int) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val myPlayer = state.playerByUid(activeUid) ?: return
        val rules = state.meta?.effectiveRules ?: return
        if (!rules.isTwinsEnabled) return
        if (state.game.phase != LudoGamePhase.ROLL || state.game.turnSeat != myPlayer.seat) return
        if (die !in state.game.pendingTwinDice) return
        val snap = currentSnapshotForCommit()
        setSubmittingLocked(locked = true, diceRolling = true)
        viewModelScope.launch {
            try {
                repository.chooseTwinDie(code, myPlayer.seat, die, activeUid, snap, serverNowMs())
                    .onSuccess { committed ->
                        if (committed != null) {
                            lastProcessedSeq = maxOf(lastProcessedSeq, canonicalActionSeq(committed.nextState))
                            _boardState.update { cur ->
                                cur.copy(
                                    game = committed.nextState,
                                    optimisticDiceFace = die,
                                    isDiceRollingOptimistic = false
                                )
                            }
                            lastMoveLockKey = null
                            handleGameActionEffects(code, committed.nextState)
                        }
                    }
                    .onFailure { err ->
                        showBanner(err.localizedMessage ?: "Twin Dice blocked", kind = LudoBannerKind.ERROR, durationMs = 1_400L)
                    }
            } finally {
                setSubmittingLocked(locked = false, diceRolling = false)
            }
        }
    }

    fun applyNudge(delta: Int) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val myPlayer = state.playerByUid(activeUid) ?: return
        if (state.game.phase != LudoGamePhase.MOVE || state.game.turnSeat != myPlayer.seat) return
        autoActionJob?.cancel()
        val snap = currentSnapshotForCommit()
        setSubmittingLocked(locked = true)
        viewModelScope.launch {
            try {
                repository.applyTacticalNudge(code, myPlayer.seat, delta, activeUid, snap)
                    .onSuccess { adjusted ->
                        if (adjusted != null) {
                            showBanner(if (delta > 0) "NUDGE +1! ⚡" else "NUDGE -1! ⚡", kind = LudoBannerKind.EVENT, durationMs = 1_300L)
                        }
                    }
                    .onFailure { err ->
                        showBanner(err.localizedMessage ?: "Can't nudge onto Home", kind = LudoBannerKind.ERROR, durationMs = 1_300L)
                    }
            } finally {
                setSubmittingLocked(locked = false)
            }
        }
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
            FeedbackManager.playUiSelect()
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
        val selectedRules = _lobbyState.value.selectedRules.normalized(maxPlayers)
        val selectedMode = selectedRules.legacyGameMode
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
                    boardTheme = chosenTheme,
                    rules = selectedRules
                )
                result.onSuccess { code ->
                    roomThemeSyncedCode = code
                    com.example.data.AppAuditLogger.log(
                        category = com.example.data.AppAuditLogger.CAT_LUDO,
                        action = ActivityLogEvent.LUDO_ROOM_CREATED,
                        actorUid = activeUid,
                        actorUsername = username,
                        summary = "@${username.ifBlank { displayName }} created Ludo room $code (${selectedMode.wire}, ${selectedRules.diceMode.wire}, ${chosenTheme.displayName})",
                        details = mapOf(
                            "roomCode" to code,
                            "hostUsername" to username,
                            "maxPlayers" to maxPlayers,
                            "mode" to selectedMode.wire,
                            "diceMode" to selectedRules.diceMode.wire,
                            "boardTheme" to chosenTheme.wire,
                            "allowCustomDice" to allowCustomDice
                        ),
                        roomCode = code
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

    fun joinRoom(
        rawCode: String,
        username: String,
        displayName: String,
        photoUrl: String,
        onResult: (Result<String>) -> Unit = {}
    ) {
        val code = LudoEngine.normalizeRoomCode(rawCode)
        _lobbyState.update { it.copy(joinCodeInput = code, errorMessage = null) }
        if (!LudoEngine.isValidRoomCode(code)) {
            val msg = "Enter a valid 4-digit room code."
            _lobbyState.update { it.copy(errorMessage = msg) }
            onResult(Result.failure(IllegalArgumentException(msg)))
            return
        }
        val activeUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid
        if (activeUid.isNullOrBlank()) {
            val msg = "FirebaseAuthException: currentUser is null — sign in again before joining a Ludo room."
            _lobbyState.update { it.copy(errorMessage = msg) }
            _toastEvents.tryEmit(msg)
            onResult(Result.failure(IllegalStateException(msg)))
            return
        }
        // Already inside this room and healthy
        if (_boardState.value.activeRoomCode == code &&
            _boardState.value.roomError == null &&
            _boardState.value.meta != null
        ) {
            onResult(Result.success(code))
            return
        }
        if (_lobbyState.value.isBusy) {
            onResult(Result.failure(IllegalStateException("Already joining a room.")))
            return
        }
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
                    com.example.data.AppAuditLogger.log(
                        category = com.example.data.AppAuditLogger.CAT_LUDO,
                        action = ActivityLogEvent.LUDO_ROOM_JOINED,
                        actorUid = activeUid,
                        actorUsername = username,
                        summary = "@${username.ifBlank { displayName }} joined Ludo room $joinedCode",
                        details = mapOf(
                            "roomCode" to joinedCode,
                            "username" to username,
                            "playerCount" to (_boardState.value.players.size + 1)
                        ),
                        roomCode = joinedCode
                    )
                    attachToRoom(joinedCode)
                    onResult(Result.success(joinedCode))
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
                    onResult(Result.failure(err))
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
                    val participantUsernames = result.players.values
                        .sortedBy { it.seat }
                        .map { it.username.ifBlank { it.displayName.ifBlank { it.uid.take(8) } } }
                    val starterHandle = result.players[activeUid]?.username.orEmpty()
                    com.example.data.AppAuditLogger.log(
                        category = com.example.data.AppAuditLogger.CAT_LUDO,
                        action = ActivityLogEvent.LUDO_MATCH_STARTED,
                        actorUid = activeUid,
                        actorUsername = starterHandle,
                        summary = "Ludo match started in ${result.roomCode} (${result.meta.mode.wire}) with ${participantUsernames.joinToString(", ")}",
                        details = mapOf(
                            "roomCode" to result.roomCode,
                            "mode" to result.meta.mode.wire,
                            "playerCount" to result.players.size,
                            "participants" to participantUsernames
                        ),
                        roomCode = result.roomCode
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

    /**
     * Room Creator (Host) ONLY: removes a player from the match (vanishes pieces, no AI takeover,
     * blocks re-entry, and auto-wins if only 1 active player remains).
     */
    fun removePlayerByHost(targetUid: String) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val hostUid = effectiveUserId()
        if (state.meta?.hostUid != hostUid || targetUid.isBlank() || targetUid == hostUid) return
        rapidAiJob?.cancel()
        viewModelScope.launch {
            repository.removePlayerByHost(
                roomCode = code,
                hostUid = hostUid,
                targetUid = targetUid,
                currentSnapshot = currentSnapshotForCommit(),
                serverNowMs = serverNowMs()
            ).onSuccess { removedHandle ->
                _toastEvents.tryEmit("Removed $removedHandle from match")
                showBanner("$removedHandle removed by host", kind = LudoBannerKind.EVENT, durationMs = 2_000L)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Unable to remove player"
                reportDebugError("RemovePlayer", msg, emitToast = true)
            }
        }
    }

    /**
     * Room Creator (Host) ONLY: assign a player to a Ludo color/corner while waiting.
     * Swaps atomically if occupied.
     */
    fun assignPlayerColor(targetUid: String, targetSeat: Int) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val actorUid = effectiveUserId()
        if (state.meta?.hostUid != actorUid) {
            _toastEvents.tryEmit(com.example.games.RoomSeatPlanner.ERR_HOST_ONLY)
            return
        }
        viewModelScope.launch {
            repository.assignPlayerColor(code, actorUid, targetUid, targetSeat)
                .onFailure { err ->
                    _toastEvents.tryEmit(err.localizedMessage ?: "Couldn't change color")
                }
        }
    }

    /**
     * Room Creator (Host) ONLY: atomically swap two players' colors and board corners.
     */
    fun swapPlayersPositionAndColor(uidA: String, uidB: String) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val actorUid = effectiveUserId()
        if (state.meta?.hostUid != actorUid) {
            _toastEvents.tryEmit(com.example.games.RoomSeatPlanner.ERR_HOST_ONLY)
            return
        }
        viewModelScope.launch {
            repository.swapPlayersPositionAndColor(code, actorUid, uidA, uidB)
                .onFailure { err ->
                    _toastEvents.tryEmit(err.localizedMessage ?: "Couldn't swap players")
                }
        }
    }

    fun toggleFirstTurnMode() {
        val state = _boardState.value
        val meta = state.meta ?: return
        val code = state.activeRoomCode ?: return
        val actorUid = effectiveUserId()
        if (meta.hostUid != actorUid) return
        val nextMode = meta.firstTurnModeEnum.toggled()
        viewModelScope.launch {
            repository.updateFirstTurnMode(code, actorUid, nextMode)
                .onFailure { err ->
                    _toastEvents.tryEmit(err.localizedMessage ?: "Couldn't update first turn mode")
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
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val me = state.playerByUid(activeUid)
        val mySeat = me?.seat
        val quittingHandle = me?.username?.ifBlank { me.displayName }.orEmpty()
        com.example.data.VoiceCallManager.leaveChannel()
        resetLocalRoomState()
        viewModelScope.launch {
            if (isAdminUser && mySeat != null && lastSyncedShieldKey?.endsWith(":true") == true) {
                repository.syncSeatShield(code, mySeat, shielded = false)
            }
            repository.leaveRoom(code, activeUid, quittingHandle)
        }
    }

    /**
     * Suspends (bounded at 2s) while cleanly leaving any active RTDB room before sign-out revokes auth.
     */
    suspend fun leaveRoomAndAwait() {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val me = state.playerByUid(activeUid)
        val mySeat = me?.seat
        val quittingHandle = me?.username?.ifBlank { me.displayName }.orEmpty()
        com.example.data.VoiceCallManager.leaveChannel()
        resetLocalRoomState()
        withTimeoutOrNull(2_000L) {
            runCatching {
                if (isAdminUser && mySeat != null && lastSyncedShieldKey?.endsWith(":true") == true) {
                    repository.syncSeatShield(code, mySeat, shielded = false)
                }
                repository.leaveRoom(code, activeUid, quittingHandle)
            }
        }
    }

    private fun resetLocalRoomState() {
        detachRoomListeners()
        lastValidRoom = null
        previousOnlineByUid = emptyMap()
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
        lastRollLockKey = null
        lastMoveLockKey = null
        stallTrackedSeq = -1L
        stallTurnLocalStartMs = 0L
        lastProcessedReactionId = null
        initialGameReactionSeeded = false
        rapidAiJob?.cancel()
        _isUiTurnAnimating.value = false
        estimatedAnimEndAtMs = 0L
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
        if (state.isSubmitting) return

        val rollLockKey = "${code}_${myPlayer.seat}_${canonicalActionSeq(game)}"
        if (lastRollLockKey == rollLockKey) return
        lastRollLockKey = rollLockKey

        val manualChoice = directDiceOverride?.takeIf { it in 1..6 } ?: _queuedDice.value
        if (manualChoice != null) {
            _queuedDice.value = null
        }

        val diceOverride: Int? = manualChoice ?: if (isAdminUser && currentAdminSettings.masterEnabled && currentAdminSettings.autoLuckyEnabled) {
            LudoEngine.pickSmartAdminDice(
                game = game,
                seat = myPlayer.seat,
                shieldedSeats = _adminOverrides.value.shieldedSeats,
                isSixPlayer = state.isSixPlayerBoard
            )
        } else {
            null // Handled uniformly by DirectorLudoDiceEngine inside repository.rollDice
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
     * Commits via atomic RTDB transaction with 3x retry backoff; the synchronized dice tumble
     * animation + sound/haptics on ALL devices (local & remote) is driven from `game.lastRoll.rollId`.
     */
    private fun rollDice(
        roomCode: String,
        seat: Int,
        diceOverride: Int?,
        actorUid: String,
        ignoreTripleSixPenalty: Boolean
    ) {
        val snapshotAtRoll = currentSnapshotForCommit()
        val overridesSnapshot = _adminOverrides.value
        val rollNowMs = serverNowMs()
        // Instant 0ms optimistic roll start: disable duplicate taps & spin 3D decoy dice immediately
        setSubmittingLocked(locked = true, diceRolling = true)
        viewModelScope.launch {
            repository.goOnline()
            try {
                val result = withTimeout(LUDO_ACTION_TIMEOUT_MS) {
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
                    )
                }
                result.onSuccess { committed ->
                    if (committed != null && committed.diceValue in 1..6) {
                        val committedSeq = canonicalActionSeq(committed.nextState)
                        val isNewCommit = committedSeq > lastProcessedSeq
                        if (committedSeq >= lastProcessedSeq) {
                            lastProcessedSeq = committedSeq
                        }
                        if (committed.rollId > lastCompletedRollId) {
                            lastCompletedRollId = committed.rollId
                        }
                        lastValidRoom = lastValidRoom?.copy(game = committed.nextState)
                        _boardState.update { cur ->
                            val curSeq = canonicalActionSeq(cur.game)
                            val appliedGame = if (committedSeq >= curSeq) committed.nextState else cur.game
                            cur.copy(
                                game = appliedGame,
                                optimisticDiceFace = committed.diceValue,
                                isDiceRollingOptimistic = false,
                                showRetryDicePill = false,
                                debugBanner = null
                            )
                        }
                        if (isNewCommit) {
                            lastMoveLockKey = null
                            handleGameActionEffects(roomCode, committed.nextState)
                        }
                    } else {
                        lastRollLockKey = null
                        _boardState.update { it.copy(isDiceRollingOptimistic = false) }
                    }
                }.onFailure { err ->
                    lastRollLockKey = null
                    _boardState.update {
                        it.copy(
                            isDiceRollingOptimistic = false,
                            showRetryDicePill = true
                        )
                    }
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: DiagnosticErrorFormatter.format(err)
                    reportDebugError("RollDice", msg, emitToast = true)
                }
            } catch (t: Throwable) {
                lastRollLockKey = null
                _boardState.update {
                    it.copy(
                        isDiceRollingOptimistic = false,
                        showRetryDicePill = true
                    )
                }
                val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: DiagnosticErrorFormatter.format(t)
                reportDebugError("RollDiceTimeout", msg, emitToast = true)
            } finally {
                setSubmittingLocked(locked = false, diceRolling = false)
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
            FeedbackManager.playInvalidAction()
            showBanner("No active match room", kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }
        val activeUid = effectiveUserId()
        val myPlayer = state.playerByUid(activeUid)
        if (myPlayer == null) {
            FeedbackManager.playInvalidAction()
            showBanner("Player seat syncing…", kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }
        val game = state.game
        val seatTokens = game.tokensForSeat(myPlayer.seat)
        val pos = seatTokens.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
        if (state.meta?.status != LudoRoomStatus.PLAYING) {
            FeedbackManager.playInvalidAction()
            showBanner("Match hasn't started yet", kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }
        if (game.turnSeat != myPlayer.seat) {
            FeedbackManager.playInvalidAction()
            showBanner("Not your turn yet", kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }
        if (game.phase != LudoGamePhase.MOVE) {
            FeedbackManager.playInvalidAction()
            showBanner("Roll the dice first!", kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }
        if (state.isSubmittingMove || state.isSubmitting) {
            if (BuildConfig.DEBUG) {
                Log.d("MorganLudoAudit", "vm.onTokenTapped tokenId=$tokenIdx ignored reason=isSubmittingMove pending=${state.pendingMoveTokenId}")
            }
            FeedbackManager.playInvalidAction()
            showBanner("Syncing previous move…", kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }

        val isSixPlayer = state.isSixPlayerBoard
        val rules = state.meta?.effectiveRules ?: LudoRulesConfig.CLASSIC
        val homeStep = LudoEngine.homeStep(isSixPlayer)
        val controlSeat = LudoEngine.effectiveControllableSeat(game.tokens, myPlayer.seat, game.finishOrder, rules, isSixPlayer)
        val controlTokens = game.tokensForSeat(controlSeat)
        val controlPos = controlTokens.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
        if (controlPos == LudoEngine.BASE_STEP && !LudoEngine.isExitRoll(game.diceValue, rules.exitOnOneOrSix)) {
            FeedbackManager.playInvalidAction()
            val exitMsg = if (rules.exitOnOneOrSix) "Roll 1 or 6 to unlock a piece" else "Roll a 6 to unlock a piece"
            showBanner(exitMsg, kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }

        val valid = LudoEngine.getValidTokenIndices(game, myPlayer.seat, game.diceValue, isSixPlayer, rules, state.leftSeats)
        if (tokenIdx !in valid) {
            FeedbackManager.playInvalidAction()
            val reason = when {
                controlPos == LudoEngine.BASE_STEP && !LudoEngine.isExitRoll(game.diceValue, rules.exitOnOneOrSix) ->
                    if (rules.exitOnOneOrSix) "Roll 1 or 6 to unlock a piece" else "Roll a 6 to unlock a piece"
                controlPos == homeStep -> "This piece is already Home!"
                controlPos + game.diceValue > homeStep -> "Need exact ${homeStep - controlPos} to enter Home"
                rules.safeBlocks == SafeBlockMode.BLOCKADE -> "Blocked by opponent shield wall!"
                else -> "Piece #${tokenIdx + 1} can't move with ${game.diceValue}"
            }
            showBanner(reason, kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }

        val moveLockKey = "${code}_${myPlayer.seat}_${canonicalActionSeq(game)}_${game.lastRoll.rollId}_${game.diceValue}"
        val turnActionKey = buildTurnActionKey(code, game)
        if (lastHandledTurnActionKey == turnActionKey || lastMoveLockKey == moveLockKey) {
            if (BuildConfig.DEBUG) {
                Log.d("MorganLudoAudit", "vm.onTokenTapped tokenId=$tokenIdx ignored reason=duplicate_move_lock")
            }
            return
        }
        lastHandledTurnActionKey = turnActionKey
        lastMoveLockKey = moveLockKey

        autoActionJob?.cancel()
        val optimisticOutcome = LudoEngine.applyMove(
            game = game,
            seat = myPlayer.seat,
            tokenIdx = tokenIdx,
            activeSeats = state.activeSeats,
            nowMs = serverNowMs(),
            shieldedSeats = _adminOverrides.value.shieldedSeats,
            tokensToWin = rules.tokensPerPlayer,
            isSixPlayer = isSixPlayer,
            excludedSeats = state.leftSeats,
            rules = rules
        )
        val optMoveKey = "${game.lastRoll.rollId}_$tokenIdx"
        if (optimisticOutcome != null) {
            // Instant 0ms optimistic piece hop preview while locking taps and committing RTDB transaction in parallel
            _boardState.update {
                it.copy(
                    optimisticPreviewGame = optimisticOutcome.nextState.copy(lastRoll = game.lastRoll),
                    optimisticMoveKey = optMoveKey,
                    isSubmitting = true,
                    isSubmittingMove = true,
                    pendingMoveTokenId = tokenIdx,
                    isAnimatingOrSubmitting = true,
                    debugBanner = null
                )
            }
        }
        if (BuildConfig.DEBUG) {
            Log.d("MorganLudoAudit", "vm.onTokenTapped tokenId=$tokenIdx dispatched=true movableCount=${valid.size} optimistic=${optimisticOutcome != null}")
        }
        moveToken(roomCode = code, seat = myPlayer.seat, tokenIdx = tokenIdx, actorUid = activeUid)
    }

    /**
     * Single unified token move execution shared identically by Admin, Host, and Guest.
     */
    private fun moveToken(roomCode: String, seat: Int, tokenIdx: Int, actorUid: String) {
        val snapshotAtMove = currentSnapshotForCommit()
        val overridesSnapshot = _adminOverrides.value
        val moveNowMs = serverNowMs()
        setMoveSubmittingLocked(locked = true, tokenId = tokenIdx)
        viewModelScope.launch {
            repository.goOnline()
            try {
                val result = withTimeout(LUDO_ACTION_TIMEOUT_MS) {
                    repository.moveToken(
                        roomCode = roomCode,
                        seat = seat,
                        tokenIdx = tokenIdx,
                        actorUid = actorUid,
                        resetMissedTurns = true,
                        currentSnapshot = snapshotAtMove,
                        serverNowMs = moveNowMs,
                        cachedAdminOverrides = overridesSnapshot
                    )
                }
                result.onSuccess { moved ->
                    if (moved) {
                        _boardState.update { it.copy(debugBanner = null) }
                    } else {
                        // Roll back optimistic move cleanly if transaction declined
                        lastHandledTurnActionKey = null
                        lastMoveLockKey = null
                        _boardState.update {
                            it.copy(
                                optimisticPreviewGame = null,
                                optimisticMoveKey = null
                            )
                        }
                    }
                }.onFailure { err ->
                    lastHandledTurnActionKey = null
                    lastMoveLockKey = null
                    _boardState.update {
                        it.copy(
                            optimisticPreviewGame = null,
                            optimisticMoveKey = null
                        )
                    }
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: DiagnosticErrorFormatter.format(err)
                    reportDebugError("MoveToken", msg, emitToast = true)
                }
            } catch (t: Throwable) {
                lastHandledTurnActionKey = null
                lastMoveLockKey = null
                _boardState.update {
                    it.copy(
                        optimisticPreviewGame = null,
                        optimisticMoveKey = null
                    )
                }
                val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: DiagnosticErrorFormatter.format(t)
                reportDebugError("MoveTokenTimeout", msg, emitToast = true)
            } finally {
                setMoveSubmittingLocked(locked = false)
            }
        }
    }

    /**
     * Single unified turn pass execution shared identically by Admin, Host, and Guest.
     * Returns true if the pass committed cleanly, false so the self-healing collector can retry once.
     */
    private suspend fun passTurnSuspend(roomCode: String, expectedSeq: Long): Boolean {
        val snapshotAtPass = currentSnapshotForCommit()
        val passNowMs = serverNowMs()
        setSubmittingLocked(locked = true)
        return try {
            val result = withTimeout(LUDO_ACTION_TIMEOUT_MS) {
                repository.passTurn(
                    roomCode = roomCode,
                    expectedSeq = expectedSeq,
                    currentSnapshot = snapshotAtPass,
                    serverNowMs = passNowMs
                )
            }
            var committed = false
            result.onSuccess { passed ->
                committed = passed
                if (!passed) {
                    lastHandledTurnActionKey = null
                }
            }.onFailure { err ->
                lastHandledTurnActionKey = null
                val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: DiagnosticErrorFormatter.format(err)
                reportDebugError("PassTurn", msg, emitToast = true)
            }
            committed
        } catch (t: Throwable) {
            lastHandledTurnActionKey = null
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: DiagnosticErrorFormatter.format(t)
            reportDebugError("PassTurnTimeout", msg, emitToast = true)
            false
        } finally {
            setSubmittingLocked(locked = false)
        }
    }

    fun sendInGameChat(
        text: String,
        isQuickEmoji: Boolean = false,
        replyToSender: String = "",
        replyToPreview: String = ""
    ) {
        val state = _boardState.value
        val code = state.activeRoomCode ?: return
        val activeUid = effectiveUserId()
        val me = state.playerByUid(activeUid) ?: return
        val trimmed = text.trim()
        val isStickerOrMedia = trimmed.startsWith("https://") ||
            trimmed.startsWith("http://") ||
            trimmed.startsWith("sticker://")
        val maxLen = if (isStickerOrMedia) 600 else 180
        val cleanText = trimmed.take(maxLen)
        if (cleanText.isBlank()) return
        val senderName = me.displayName.ifBlank { me.username }
        val msgType = if (isStickerOrMedia) "sticker" else "text"
        val cleanReplySender = replyToSender.trim().take(36)
        val cleanReplyPreview = replyToPreview.trim().take(80)

        // Instant optimistic local append so typing/sending feels instantaneous with zero RTDB wait
        val optimisticId = "opt_${System.currentTimeMillis()}_${me.seat}"
        val optimisticMsg = LudoChatMessage(
            id = optimisticId,
            senderUid = activeUid,
            senderName = senderName,
            seat = me.seat,
            text = cleanText,
            isQuickEmoji = isQuickEmoji && !isStickerOrMedia,
            type = msgType,
            stickerUrl = if (isStickerOrMedia) cleanText else "",
            mediaUrl = if (isStickerOrMedia) cleanText else "",
            replyToSender = cleanReplySender,
            replyToPreview = cleanReplyPreview,
            ts = System.currentTimeMillis()
        )
        _chatMessages.update { cur -> (cur + optimisticMsg).takeLast(40) }
        FeedbackManager.playMessageSent()
        val durationMs = when {
            isStickerOrMedia -> 5_500L
            isQuickEmoji -> 2_200L
            else -> 6_000L
        }
        showFloatingReactionBubble(
            seat = me.seat,
            text = cleanText,
            messageId = optimisticId,
            senderUid = activeUid,
            senderName = senderName,
            type = msgType,
            stickerUrl = if (isStickerOrMedia) cleanText else "",
            mediaUrl = if (isStickerOrMedia) cleanText else "",
            durationMs = durationMs
        )

        viewModelScope.launch {
            repository.sendChatMessage(
                roomCode = code,
                senderUid = activeUid,
                senderName = senderName,
                seat = me.seat,
                rawText = cleanText,
                isQuickEmoji = isQuickEmoji && !isStickerOrMedia,
                replyToSender = cleanReplySender,
                replyToPreview = cleanReplyPreview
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
        val senderName = me.displayName.ifBlank { me.username }
        FeedbackManager.playEmojiPop()
        showFloatingReactionBubble(
            seat = me.seat,
            text = text,
            messageId = localId,
            senderUid = activeUid,
            senderName = senderName,
            durationMs = 2_200L
        )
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

    fun triggerSoundboardSting(sting: LudoSoundboardSting) {
        val state = _boardState.value
        val roomCode = state.activeRoomCode ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastSoundboardSentAtMs < 1_200L) return
        lastSoundboardSentAtMs = nowElapsed

        val activeUid = effectiveUserId()
        val me = state.playerByUid(activeUid)
        val senderHandle = me?.username?.ifBlank { me.displayName }?.ifBlank { "Player" } ?: "Player"
        val eventId = "sb_${activeUid.take(6)}_${System.currentTimeMillis()}_${sting.key}"
        lastProcessedSoundboardId = eventId

        val localEvent = LudoSoundboardEvent(
            id = eventId,
            uid = activeUid,
            username = senderHandle,
            stingKey = sting.key,
            timestamp = System.currentTimeMillis()
        )
        FeedbackManager.playSoundboardSting(sting.key) {
            showSoundboardPill(localEvent)
        }

        viewModelScope.launch {
            repository.sendSoundboardSting(
                roomCode = roomCode,
                uid = activeUid,
                username = senderHandle,
                stingKey = sting.key,
                eventId = eventId
            ).onFailure { err ->
                reportDebugError("Soundboard", err)
            }
        }
    }

    private fun showSoundboardPill(event: LudoSoundboardEvent) {
        soundboardClearJob?.cancel()
        _activeSoundboardEvent.value = event
        val visibleMs = ((event.sting?.durationMs ?: 2_000L) + 350L).coerceIn(1_650L, 3_400L)
        soundboardClearJob = viewModelScope.launch {
            delay(visibleMs)
            if (_activeSoundboardEvent.value?.id == event.id) {
                _activeSoundboardEvent.value = null
            }
        }
    }

    private fun refreshRivalryForPlayers(players: Map<String, LudoPlayer>, force: Boolean = false) {
        val activeUid = effectiveUserId()
        if (activeUid.isBlank()) return
        val me = players[activeUid] ?: players.values.firstOrNull { it.uid == activeUid }
        val opponent = players.values
            .sortedBy { it.seat }
            .firstOrNull { it.uid.isNotBlank() && it.uid != activeUid }
        if (me == null || opponent == null) {
            if (_activeRivalryText.value != null) _activeRivalryText.value = null
            lastRivalryPairKey = null
            return
        }
        val pairKey = "${me.uid}|${opponent.uid}"
        if (!force && lastRivalryPairKey == pairKey) return
        lastRivalryPairKey = pairKey

        val myHandle = me.username.ifBlank { me.displayName }.ifBlank { "You" }
        val oppHandle = opponent.username.ifBlank { opponent.displayName }.ifBlank { "Rival" }

        rivalryJob?.cancel()
        rivalryJob = viewModelScope.launch {
            val record = LudoStatsRepository.fetchRivalry(me.uid, opponent.uid)
            _activeRivalryText.value = LudoStatsRepository.formatRivalryBadge(
                record = record,
                leftUid = me.uid,
                leftHandle = myHandle,
                rightUid = opponent.uid,
                rightHandle = oppHandle
            )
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
            lastCompletedRollId = 0L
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

        // 0. Observe RTDB .info/connected socket state while in room; auto-dismiss sync warning on recovery
        connectedJob = viewModelScope.launch {
            repository.observeConnected().collect { connected ->
                if (_boardState.value.activeRoomCode != code) return@collect
                if (!connected) {
                    _boardState.update { it.copy(isReconnecting = true) }
                } else {
                    _boardState.update { it.copy(isReconnecting = false, debugBanner = null) }
                }
            }
        }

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
                            if (event.meta.status == LudoRoomStatus.CLOSED) {
                                com.example.data.VoiceCallManager.leaveChannel()
                                _toastEvents.tryEmit("Room $code was closed.")
                                resetLocalRoomState()
                                return@collect
                            }
                            val mergedPlayers = if (event.players.isNotEmpty()) {
                                event.players
                            } else {
                                lastValidRoom?.players ?: _boardState.value.players
                            }
                            val localUid = effectiveUserId()
                            val localPlayer = mergedPlayers[localUid]
                                ?: mergedPlayers.values.firstOrNull { it.uid == localUid }
                            if (localPlayer != null && (localPlayer.isLeft || localPlayer.removedByHost)) {
                                com.example.data.VoiceCallManager.leaveChannel()
                                _toastEvents.tryEmit("You were removed by the room host")
                                resetLocalRoomState()
                                return@collect
                            }
                            if (event.meta.status == LudoRoomStatus.PLAYING && previousOnlineByUid.isNotEmpty()) {
                                mergedPlayers.values.forEach { p ->
                                    if (!p.isLeft && previousOnlineByUid[p.uid] == false && p.isEffectivelyOnline) {
                                        val backMsg = "${p.handle} is back!"
                                        _toastEvents.tryEmit(backMsg)
                                        showBanner(backMsg, kind = LudoBannerKind.EVENT, durationMs = 2_000L)
                                    }
                                }
                            }
                            previousOnlineByUid = mergedPlayers.mapValues { it.value.isEffectivelyOnline }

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
                                    debugBanner = null,
                                    isMatchEntered = cur.isMatchEntered ||
                                        event.meta.status == LudoRoomStatus.PLAYING ||
                                        event.meta.status == LudoRoomStatus.FINISHED
                                )
                            }
                            refreshRivalryForPlayers(mergedPlayers)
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

                    // Ignore stale or out-of-order actionSeq packets (keep server timestamps if same seq echo arrives)
                    val incomingSeq = canonicalActionSeq(incomingGame)
                    if (incomingSeq < lastProcessedSeq) return@collect
                    val isNewSeq = incomingSeq > lastProcessedSeq
                    val isDuplicateCommittedRoll = !isNewSeq &&
                        incomingGame.lastRoll.rollId > 0L &&
                        incomingGame.lastRoll.rollId <= lastCompletedRollId
                    lastProcessedSeq = incomingSeq
                    if (incomingGame.lastRoll.rollId > lastCompletedRollId) {
                        lastCompletedRollId = incomingGame.lastRoll.rollId
                    }
                    if (isDuplicateCommittedRoll && incomingGame.phase == _boardState.value.game.phase &&
                        incomingGame.turnStartedAt == _boardState.value.game.turnStartedAt &&
                        incomingGame.turnExpiresAt == _boardState.value.game.turnExpiresAt
                    ) {
                        return@collect
                    }

                    lastValidRoom = (lastValidRoom ?: LudoRoomSnapshot(
                        meta = _boardState.value.meta ?: LudoRoomMeta(roomCode = code),
                        players = _boardState.value.players
                    )).copy(game = incomingGame)

                    _boardState.update { cur ->
                        cur.copy(
                            game = incomingGame,
                            optimisticPreviewGame = if (cur.optimisticPreviewGame != null && incomingSeq > canonicalActionSeq(cur.game)) {
                                null
                            } else {
                                cur.optimisticPreviewGame
                            },
                            optimisticMoveKey = if (incomingSeq > canonicalActionSeq(cur.game)) {
                                null
                            } else {
                                cur.optimisticMoveKey
                            },
                            isReconnecting = false,
                            debugBanner = null,
                            isDiceRollingOptimistic = if (incomingGame.phase != LudoGamePhase.ROLL) {
                                false
                            } else {
                                cur.isDiceRollingOptimistic
                            }
                        )
                    }

                    if (isNewSeq) {
                        lastRollLockKey = null
                        lastMoveLockKey = null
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
                    if (reaction.senderUid != effectiveUserId()) {
                        FeedbackManager.playEmojiPop()
                    }
                    val senderPlayer = _boardState.value.playerByUid(reaction.senderUid)
                        ?: _boardState.value.playerBySeat(reaction.seat)
                    showFloatingReactionBubble(
                        seat = reaction.seat,
                        text = reaction.text,
                        messageId = reaction.id,
                        senderUid = reaction.senderUid,
                        senderName = senderPlayer?.displayName?.ifBlank { senderPlayer.handle }.orEmpty(),
                        durationMs = 2_200L
                    )
                }
        }

        // 2c. Decoupled Mini Soundboard Stings listener (`ludoRooms/{code}/soundboard`)
        soundboardJob = viewModelScope.launch {
            var initialSnapshotConsumed = false
            repository.observeSoundboard(code)
                .catch { Log.w(TAG, "Soundboard flow error: ${it.message}") }
                .collect { incoming ->
                    val event = incoming
                    if (!initialSnapshotConsumed) {
                        initialSnapshotConsumed = true
                        // Ignore pre-existing soundboard event already sitting in RTDB on room join
                        if (event != null && event.id.isNotBlank()) {
                            lastProcessedSoundboardId = event.id
                        }
                        return@collect
                    }
                    if (event == null || event.id.isBlank() || event.id == lastProcessedSoundboardId) {
                        return@collect
                    }
                    lastProcessedSoundboardId = event.id
                    if (event.uid == effectiveUserId()) return@collect
                    FeedbackManager.playSoundboardSting(event.stingKey) {
                        showSoundboardPill(event)
                    }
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
                        if (msg.senderUid != activeUid) {
                            FeedbackManager.playMessageReceived()
                            val isSticker = msg.isStickerOrGif
                            val durationMs = when {
                                isSticker -> 4_500L
                                msg.isQuickEmoji -> 2_200L
                                else -> 2_800L
                            }
                            showFloatingReactionBubble(
                                seat = msg.seat,
                                text = msg.text.ifBlank { msg.resolvedStickerOrMediaUrl },
                                messageId = msg.id,
                                senderUid = msg.senderUid,
                                senderName = msg.senderName,
                                type = if (isSticker) "sticker" else msg.type,
                                stickerUrl = msg.stickerUrl.ifBlank { if (isSticker) msg.resolvedStickerOrMediaUrl else "" },
                                mediaUrl = msg.mediaUrl.ifBlank { if (isSticker) msg.resolvedStickerOrMediaUrl else "" },
                                durationMs = durationMs
                            )
                        }
                        if (!_isChatExpanded.value && msg.senderUid != activeUid) {
                            _unreadChatCount.update { it + 1 }
                        }
                    }
                    lastProcessedChatId = messages.lastOrNull()?.id
                }
        }

        // 4. Server-synced turn timer + offline >5s watchdog (only updates StateFlow when whole second changes)
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(500L)
                tickTurnTimer(code)
            }
        }

        // 5. Dedicated self-healing turn-state collector (NEVER triggered by 250ms timer ticks!)
        startSelfHealingTurnCollector(code)
    }

    private data class TurnHealthSignature(
        val status: LudoRoomStatus?,
        val actionSeq: Long,
        val phase: LudoGamePhase,
        val turnSeat: Int,
        val currentTurnUid: String,
        val diceValue: Int,
        val finishOrder: List<Int>,
        val winners: List<String>,
        val playersCount: Int,
        val activePlayerOnline: Boolean,
        val activePlayerLeft: Boolean,
        val coordinatorUid: String
    )

    private fun pickCoordinatorUid(state: LudoBoardUiState): String? {
        val hostUid = state.meta?.hostUid.orEmpty()
        val hostPlayer = if (hostUid.isNotBlank()) state.playerByUid(hostUid) else null
        if (hostPlayer != null && !hostPlayer.isLeft && hostPlayer.isEffectivelyOnline) {
            return hostPlayer.uid
        }
        return state.orderedPlayers
            .filter { !it.isLeft && it.isEffectivelyOnline }
            .minByOrNull { it.seat }
            ?.uid
    }

    private fun startSelfHealingTurnCollector(roomCode: String) {
        turnHealthJob?.cancel()
        turnHealthJob = viewModelScope.launch {
            _boardState
                .map { state ->
                    val turnPlayer = state.playerBySeat(state.game.turnSeat)
                    TurnHealthSignature(
                        status = state.meta?.status,
                        actionSeq = canonicalActionSeq(state.game),
                        phase = state.game.phase,
                        turnSeat = state.game.turnSeat,
                        currentTurnUid = state.game.currentTurnUid,
                        diceValue = state.game.diceValue,
                        finishOrder = state.game.finishOrder,
                        winners = state.game.winners,
                        playersCount = state.players.size,
                        activePlayerOnline = turnPlayer?.isEffectivelyOnline ?: true,
                        activePlayerLeft = turnPlayer?.isLeft ?: false,
                        coordinatorUid = pickCoordinatorUid(state).orEmpty()
                    )
                }
                .distinctUntilChanged()
                .collect { sig ->
                    if (sig.status != LudoRoomStatus.PLAYING || sig.playersCount == 0) return@collect
                    val state = _boardState.value
                    val game = state.game
                    val activeUid = effectiveUserId()
                    val myPlayer = state.playerByUid(activeUid)
                    val activePlayer = state.playerBySeat(game.turnSeat)

                    // Guard A: Turn parked on a finished OR removed ("LEFT") player -> skip cleanly, NEVER run AI
                    val turnOnSkippedSeat = game.turnSeat in game.finishOrder ||
                        (activePlayer?.isLeft == true) ||
                        (game.currentTurnUid.isNotBlank() && game.currentTurnUid in game.winners)
                    if (turnOnSkippedSeat && game.phase != LudoGamePhase.FINISHED && lastRepairAttemptSeq != sig.actionSeq) {
                        val coordinatorUid = pickCoordinatorUid(state)
                        if (coordinatorUid == activeUid || myPlayer?.seat == game.turnSeat) {
                            lastRepairAttemptSeq = sig.actionSeq
                            val snap = currentSnapshotForCommit()
                            val nowMs = serverNowMs()
                            viewModelScope.launch {
                                runCatching {
                                    withTimeout(LUDO_ACTION_TIMEOUT_MS) {
                                        repository.advanceFinishedTurnSeat(
                                            roomCode = roomCode,
                                            expectedSeq = sig.actionSeq,
                                            currentSnapshot = snap,
                                            serverNowMs = nowMs
                                        )
                                    }
                                }.onFailure { err ->
                                    lastRepairAttemptSeq = -1L
                                    reportDebugError("AdvanceFinishedSeat", err)
                                }
                            }
                        }
                        return@collect
                    }

                    // Guard A2: Rapid Offline AI Takeover (< ~0.8s total: 350ms roll -> 300ms best move)
                    // Strictly NEVER runs for removed ("LEFT") players; aborts instantly if player reconnects!
                    if (activePlayer != null && !activePlayer.isLeft && !activePlayer.isEffectivelyOnline && game.phase != LudoGamePhase.FINISHED) {
                        val coordinatorUid = pickCoordinatorUid(state)
                        if (coordinatorUid == activeUid) {
                            scheduleRapidOfflineAiStep(
                                roomCode = roomCode,
                                expectedSeq = sig.actionSeq,
                                targetSeat = activePlayer.seat,
                                targetUid = activePlayer.uid,
                                phase = game.phase
                            )
                        }
                        return@collect
                    } else {
                        rapidAiJob?.cancel()
                    }

                    // Guard B: Active local player stuck in MOVE phase with invalid diceValue !in 1..6
                    val isMyTurn = myPlayer != null &&
                        !myPlayer.isLeft &&
                        game.turnSeat == myPlayer.seat &&
                        (game.currentTurnUid.isBlank() || game.currentTurnUid == activeUid)
                    if (isMyTurn && game.phase == LudoGamePhase.MOVE && game.diceValue !in 1..6) {
                        if (lastRepairAttemptSeq != sig.actionSeq) {
                            lastRepairAttemptSeq = sig.actionSeq
                            val snap = currentSnapshotForCommit()
                            val nowMs = serverNowMs()
                            viewModelScope.launch {
                                runCatching {
                                    withTimeout(LUDO_ACTION_TIMEOUT_MS) {
                                        repository.repairInvalidMoveState(
                                            roomCode = roomCode,
                                            expectedSeq = sig.actionSeq,
                                            currentSnapshot = snap,
                                            serverNowMs = nowMs
                                        )
                                    }
                                }.onFailure { err ->
                                    lastRepairAttemptSeq = -1L
                                    reportDebugError("RepairInvalidMove", err)
                                }
                            }
                        }
                        return@collect
                    }

                    // Guard C: Valid MOVE phase for local player -> zero-move auto-pass (with 1 retry)
                    if (isMyTurn && game.phase == LudoGamePhase.MOVE) {
                        scheduleAutoActionIfNeeded(roomCode, game)
                    }
                }
        }
    }

    /**
     * Rapid Offline AI Takeover:
     * - ROLL phase: waits 350ms (plus brief animation remainder capped at 350ms) and commits dice roll.
     * - MOVE phase: waits 300ms and executes best legal move (or passes turn if 0 moves).
     * Total offline turn stays under ~0.8s and immediately yields control if the player reconnects.
     */
    private fun scheduleRapidOfflineAiStep(
        roomCode: String,
        expectedSeq: Long,
        targetSeat: Int,
        targetUid: String,
        phase: LudoGamePhase
    ) {
        rapidAiJob?.cancel()
        rapidAiJob = viewModelScope.launch {
            withTimeoutOrNull(4_500L) {
                val animRemainingMs = (estimatedAnimEndAtMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                if (animRemainingMs > 0L) {
                    delay(animRemainingMs)
                }
                _isUiTurnAnimating.first { !it }
            }
            // Strictly 180ms AI thinking cadence ONLY after dice/piece movement settles
            delay(180L)

            val retryDelaysMs = longArrayOf(0L, 450L, 1_100L, 2_000L)
            for (attempt in retryDelaysMs.indices) {
                if (attempt > 0) {
                    delay(retryDelaysMs[attempt])
                }
                val latest = _boardState.value
                val latestPlayer = latest.playerBySeat(targetSeat) ?: return@launch
                if (latest.meta?.status != LudoRoomStatus.PLAYING) return@launch
                if (canonicalActionSeq(latest.game) != expectedSeq) return@launch
                if (latest.game.turnSeat != targetSeat || latest.game.phase != phase) return@launch
                if (latestPlayer.isLeft || latestPlayer.isEffectivelyOnline) return@launch
                if (pickCoordinatorUid(latest) != effectiveUserId()) return@launch

                val snap = currentSnapshotForCommit()
                if (snap == null) {
                    if (attempt == retryDelaysMs.lastIndex) {
                        reportDebugError("OfflineAiSnapshotMissing", IllegalStateException("Snapshot null for seq=$expectedSeq"))
                    }
                    continue
                }
                val overrides = _adminOverrides.value
                val nowMs = serverNowMs()
                val actionResult: Result<*> = when (phase) {
                    LudoGamePhase.ROLL -> repository.rollDice(
                        roomCode = roomCode,
                        seat = targetSeat,
                        dice = null,
                        actorUid = targetUid,
                        resetMissedTurns = false,
                        ignoreTripleSixPenalty = false,
                        currentSnapshot = snap,
                        serverNowMs = nowMs,
                        cachedAdminOverrides = overrides
                    )
                    LudoGamePhase.MOVE -> {
                        val rules = latest.meta?.effectiveRules ?: LudoRulesConfig.CLASSIC
                        val validIndices = LudoEngine.getValidTokenIndices(
                            game = latest.game,
                            seat = targetSeat,
                            dice = latest.game.diceValue,
                            isSixPlayer = latest.isSixPlayerBoard,
                            rules = rules,
                            excludedSeats = latest.leftSeats
                        )
                        val bestToken = LudoEngine.chooseSmartAutoMove(
                            game = latest.game,
                            seat = targetSeat,
                            dice = latest.game.diceValue,
                            shieldedSeats = overrides.shieldedSeats,
                            isSixPlayer = latest.isSixPlayerBoard,
                            excludedSeats = latest.leftSeats
                        )?.takeIf { it in validIndices } ?: validIndices.firstOrNull()
                        if (bestToken != null) {
                            repository.moveToken(
                                roomCode = roomCode,
                                seat = targetSeat,
                                tokenIdx = bestToken,
                                actorUid = targetUid,
                                resetMissedTurns = false,
                                currentSnapshot = snap,
                                serverNowMs = nowMs,
                                cachedAdminOverrides = overrides
                            )
                        } else {
                            repository.passTurn(
                                roomCode = roomCode,
                                expectedSeq = expectedSeq,
                                currentSnapshot = snap,
                                serverNowMs = nowMs
                            )
                        }
                    }
                    else -> return@launch
                }
                if (actionResult.isSuccess) return@launch
                val err = actionResult.exceptionOrNull()
                if (err != null) {
                    val tag = when (phase) {
                        LudoGamePhase.ROLL -> "OfflineAiRoll"
                        LudoGamePhase.MOVE -> "OfflineAiMove"
                        else -> "OfflineAiPass"
                    }
                    reportDebugError(tag, err)
                }
            }
        }
    }

    private fun handleGameActionEffects(roomCode: String, game: LudoGameState) {
        val action = game.lastAction
        val state = _boardState.value

        if (action.type == LudoActionType.ROLL) {
            val roller = state.playerBySeat(action.seat)
            val isRollerOfflineAi = roller != null && !roller.isLeft && !roller.isEffectivelyOnline
            val rollAnimMs = if (isRollerOfflineAi) 240L else 580L
            estimatedAnimEndAtMs = maxOf(
                estimatedAnimEndAtMs,
                SystemClock.elapsedRealtime() + rollAnimMs
            )
        } else if ((action.type == LudoActionType.MOVE || action.type == LudoActionType.CAPTURE) &&
            action.fromStep != action.toStep
        ) {
            val isUnlock = action.fromStep == LudoEngine.BASE_STEP && action.toStep == LudoEngine.START_STEP
            val hops = if (isUnlock) 1 else (action.toStep - action.fromStep).coerceAtLeast(1)
            val animDurationMs = (if (isUnlock) 240L else hops * 125L) +
                (if (action.type == LudoActionType.CAPTURE) 580L else 0L) + 180L
            estimatedAnimEndAtMs = maxOf(
                estimatedAnimEndAtMs,
                SystemClock.elapsedRealtime() + animDurationMs
            )
        }

        // Audio & haptics for hops, captures, safe stars, home, and win are synchronized inside LudoBoardCanvas & LudoGameScreen
        val moverName = state.playerBySeat(action.seat)?.let {
            it.displayName.ifBlank { it.handle }
        } ?: LudoSeat.fromIndex(action.seat).label
        val drama = game.dramaBanner
        when {
            drama.isNotBlank() && game.dramaBannerSeq > 0L && action.type == LudoActionType.CAPTURE -> {
                showBanner(drama, kind = LudoBannerKind.CAPTURE, durationMs = 1_300L)
            }
            action.type == LudoActionType.TRIPLE_SIX -> {
                showBanner("💀 $moverName burned 3 SIXES!", kind = LudoBannerKind.ERROR, durationMs = 1_800L)
            }
            action.type == LudoActionType.CAPTURE -> {
                val victimName = if (action.capturedSeat in 0..5) {
                    state.playerBySeat(action.capturedSeat)?.let {
                        it.displayName.ifBlank { it.handle }
                    } ?: LudoSeat.fromIndex(action.capturedSeat).label
                } else {
                    null
                }
                val cutMsg = if (victimName != null) {
                    "💥 $moverName cut $victimName! +1 Roll"
                } else {
                    "💥 $moverName KNOCKOUT! +1 Roll"
                }
                showBanner(cutMsg, kind = LudoBannerKind.CAPTURE, durationMs = 1_800L)
            }
            action.type == LudoActionType.MOVE -> {
                val isSixPlayer = state.isSixPlayerBoard
                if (action.toStep == LudoEngine.homeStep(isSixPlayer)) {
                    showBanner("✨ $moverName reached Home! +1 Roll", kind = LudoBannerKind.HOME, durationMs = 1_500L)
                } else if (drama.isNotBlank() && game.dramaBannerSeq > 0L) {
                    showBanner(drama, kind = LudoBannerKind.EVENT, durationMs = 1_300L)
                } else {
                    val landedGlobal = LudoEngine.toGlobalOuterIndex(action.seat, action.toStep, isSixPlayer)
                    if (landedGlobal != null && landedGlobal in LudoEngine.starGlobalIndices(isSixPlayer)) {
                        showBanner("⭐ SAFE STAR", kind = LudoBannerKind.EVENT, durationMs = 1_300L)
                    }
                }
            }
            action.type == LudoActionType.SKIP -> {
                showBanner(if (drama.isNotBlank()) drama else "No move • Turn passed", kind = LudoBannerKind.EVENT, durationMs = 1_300L)
            }
            drama.isNotBlank() && game.dramaBannerSeq > 0L && action.type == LudoActionType.ROLL -> {
                showBanner(drama, kind = LudoBannerKind.EVENT, durationMs = 1_300L)
            }
            else -> Unit
        }

        // Live Winner ticker announcement (Victory Fanfare + 2-wave confetti + encore orchestrated in LudoGameScreen)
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
                    showBanner("🏆 $winnerName TOPPED THE GAME!", kind = LudoBannerKind.HOME, durationMs = 2_400L)
                } else if (newRank == 2 && game.phase != LudoGamePhase.FINISHED) {
                    showBanner("🥈 $winnerName locked #2!", kind = LudoBannerKind.HOME, durationMs = 1_800L)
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
                val winnerPlayer = winnerSeat?.let { state.playerBySeat(it) }
                val winnerUsername = winnerPlayer?.username?.ifBlank { winnerPlayer.displayName }
                    ?: winnerSeat?.let { LudoSeat.fromIndex(it).label }
                    ?: "Winner"
                val rankingNames = game.finishOrder.mapIndexed { idx, seatIdx ->
                    val p = state.playerBySeat(seatIdx)
                    "#${idx + 1} ${p?.username?.ifBlank { p.displayName } ?: LudoSeat.fromIndex(seatIdx).label}"
                }
                val myHandle = state.playerByUid(activeUid)?.username.orEmpty()
                com.example.data.AppAuditLogger.log(
                    category = com.example.data.AppAuditLogger.CAT_LUDO,
                    action = ActivityLogEvent.LUDO_MATCH_FINISHED,
                    actorUid = activeUid,
                    actorUsername = myHandle,
                    summary = "Ludo match finished in $roomCode — Winner: @$winnerUsername (${canonicalActionSeq(game)} turns)",
                    details = mapOf(
                        "roomCode" to roomCode,
                        "matchId" to matchKey,
                        "mode" to (state.meta?.mode?.wire ?: "classic"),
                        "winner" to winnerUsername,
                        "ranking" to rankingNames,
                        "totalTurns" to canonicalActionSeq(game),
                        "didWin" to didWin
                    ),
                    roomCode = roomCode
                )
                viewModelScope.launch {
                    val myCutsMade = game.matchStats.cutsMade[activeUid] ?: 0
                    LudoStatsRepository.recordOwnProfileStatsAfterMatch(
                        myUid = activeUid,
                        won = didWin,
                        cutsMade = myCutsMade,
                        matchSessionId = matchKey
                    )
                    val winnerUid = winnerPlayer?.uid.orEmpty()
                    val mePlayer = state.playerByUid(activeUid)
                    val myHandleLabel = mePlayer?.username?.ifBlank { mePlayer.displayName }?.ifBlank { "You" } ?: "You"
                    val opponents = state.orderedPlayers.filter { it.uid.isNotBlank() && it.uid != activeUid }
                    opponents.forEachIndexed { idx, opp ->
                        val cutsMeOnOpp = game.matchStats.cutsByPair["${activeUid}__${opp.uid}"] ?: 0
                        val cutsOppOnMe = game.matchStats.cutsByPair["${opp.uid}__${activeUid}"] ?: 0
                        val updatedRecord = LudoStatsRepository.recordHeadToHeadRivalry(
                            uidA = activeUid,
                            uidB = opp.uid,
                            winnerUid = winnerUid,
                            cutsAByB = cutsMeOnOpp,
                            cutsBByA = cutsOppOnMe,
                            matchSessionId = matchKey
                        ).getOrNull()
                        if (idx == 0 && updatedRecord != null) {
                            val oppHandleLabel = opp.username.ifBlank { opp.displayName }.ifBlank { "Rival" }
                            _activeRivalryText.value = LudoStatsRepository.formatRivalryBadge(
                                record = updatedRecord,
                                leftUid = activeUid,
                                leftHandle = myHandleLabel,
                                rightUid = opp.uid,
                                rightHandle = oppHandleLabel
                            )
                        }
                    }
                    refreshTopChampions()
                }
            }
            return
        }

        // Auto-pass when 0 moves exist is handled cleanly by startSelfHealingTurnCollector
    }

    /**
     * Single-owner Auto-Pass (`380ms` when valid.isEmpty() and not holding TACTICAL_NUDGE)
     * plus brisk `240ms` Auto-Move for a single legal distinct choice when `rules.autoMoveSingleLegal`
     * is enabled (strictly skipped when holding `TACTICAL_NUDGE`, `pendingTwinDice` non-empty, or nudged).
     */
    private fun scheduleAutoActionIfNeeded(roomCode: String, game: LudoGameState) {
        val state = _boardState.value
        val activeUid = effectiveUserId()
        val myPlayer = state.playerByUid(activeUid)
        if (state.meta?.status != LudoRoomStatus.PLAYING ||
            game.phase != LudoGamePhase.MOVE ||
            game.diceValue !in 1..6 ||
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
        val rules = state.meta?.effectiveRules ?: LudoRulesConfig.DYNAMIC_ARENA
        val isSixPlayer = state.isSixPlayerBoard
        val inEndgame = LudoEngine.isInEndgame(game.tokens, myPlayer.seat, isSixPlayer)
        val holdsNudge = rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
            rules.momentumCardsEnabled &&
            !inEndgame &&
            !game.nudgeAppliedThisTurn &&
            game.readyCard[activeUid] == LudoTacticalCard.TACTICAL_NUDGE.wire
        val valid = LudoEngine.getValidTokenIndices(
            game = game,
            seat = myPlayer.seat,
            dice = game.diceValue,
            isSixPlayer = isSixPlayer,
            rules = rules,
            excludedSeats = state.leftSeats
        )

        if (valid.isEmpty()) {
            if (holdsNudge) return
            autoActionJob = viewModelScope.launch {
                withTimeoutOrNull(700L) {
                    _isUiTurnAnimating.first { !it }
                }
                delay(380L)
                var waited = 0
                while (_boardState.value.isSubmitting && waited < 30) {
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
                if (lastHandledTurnActionKey == turnActionKey) return@launch
                lastHandledTurnActionKey = turnActionKey

                val firstOk = passTurnSuspend(roomCode, expectedSeq = actionSeq)
                if (!firstOk) {
                    delay(1_000L)
                    val retryCur = _boardState.value
                    if (canonicalActionSeq(retryCur.game) == actionSeq &&
                        retryCur.game.phase == LudoGamePhase.MOVE &&
                        retryCur.game.turnSeat == myPlayer.seat
                    ) {
                        lastHandledTurnActionKey = turnActionKey
                        passTurnSuspend(roomCode, expectedSeq = actionSeq)
                    }
                }
            }
            return
        }

        val autoIdx = LudoEngine.findAutoMoveTokenIndex(game, myPlayer.seat, game.diceValue, isSixPlayer, rules)
        if (rules.autoMoveSingleLegal &&
            !holdsNudge &&
            game.pendingTwinDice.isEmpty() &&
            !game.nudgeAppliedThisTurn &&
            autoIdx != null
        ) {
            autoActionJob = viewModelScope.launch {
                withTimeoutOrNull(650L) {
                    _isUiTurnAnimating.first { !it }
                }
                delay(240L)
                var waited = 0
                while (_boardState.value.isSubmitting && waited < 30) {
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
                onTokenTapped(autoIdx)
            }
        }
    }

    private fun tickTurnTimer(roomCode: String) {
        val state = _boardState.value
        val meta = state.meta ?: return
        val game = state.game
        val effectiveDurationMs = if (game.turnDurationMs > 0L) {
            game.turnDurationMs
        } else {
            LudoEngine.computeDynamicTurnMs(state.activeSeats.size.coerceAtLeast(2))
        }
        val effectiveDurationSec = ((effectiveDurationMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        if (meta.status != LudoRoomStatus.PLAYING || game.phase == LudoGamePhase.FINISHED) {
            if (state.turnRemainingFraction != 1f || state.turnTimerKey.isNotEmpty()) {
                _boardState.update {
                    it.copy(
                        turnRemainingFraction = 1f,
                        turnRemainingSeconds = effectiveDurationSec,
                        turnRemainingMs = effectiveDurationMs,
                        turnTimerKey = ""
                    )
                }
            }
            offlineStartMs = null
            offlineTrackedSeat = -1
            return
        }

        val nowServerMs = serverNowMs()
        val actionSeq = canonicalActionSeq(game)
        if (stallTrackedSeq != actionSeq) {
            stallTrackedSeq = actionSeq
            stallTurnLocalStartMs = nowServerMs
        }
        val startedAt = if (game.turnStartedAt > 0L) game.turnStartedAt else stallTurnLocalStartMs
        val effectiveExpiresAt = if (game.turnExpiresAt > 0L) {
            game.turnExpiresAt
        } else {
            startedAt + effectiveDurationMs
        }
        val remainingMs = LudoTurnTimerMath.computeAuthoritativeRemainingMs(
            turnExpiresAt = game.turnExpiresAt,
            turnStartedAt = startedAt,
            turnDurationMs = effectiveDurationMs,
            serverNowMs = nowServerMs
        )
        val turnKey = LudoTurnTimerMath.buildTurnKey(
            matchId = game.matchId,
            turnSeat = game.turnSeat,
            phase = game.phase,
            turnStartedAt = game.turnStartedAt,
            seq = actionSeq
        )
        val rawSeconds = kotlin.math.ceil(remainingMs.toDouble() / 1000.0).toInt().coerceIn(0, effectiveDurationSec)
        val isNewTurnKey = lastTimerTurnKey != turnKey
        val seconds = if (!isNewTurnKey) {
            minOf(rawSeconds, lastShownTurnSeconds)
        } else {
            lastTimerTurnKey = turnKey
            rawSeconds
        }
        val secondsChanged = isNewTurnKey || seconds != lastShownTurnSeconds
        lastShownTurnSeconds = seconds
        val fraction = (remainingMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)

        // Emit state only when displayed whole second or turn key changes (leaf draw-phase timer handles smooth 60fps sweep)
        if (secondsChanged || state.turnRemainingSeconds != seconds || state.turnTimerKey != turnKey) {
            _boardState.update {
                it.copy(
                    turnRemainingFraction = fraction,
                    turnRemainingSeconds = seconds,
                    turnRemainingMs = remainingMs,
                    turnTimerKey = turnKey
                )
            }
        }

        // Removed ("LEFT") players are NEVER driven by timeout AI; offline non-left players are handled rapidly (<0.8s)
        // with a stall failsafe below if all immediate rapid-AI retries exhausted.
        val activePlayer = state.playerBySeat(game.turnSeat)
        if (activePlayer == null || activePlayer.isLeft) return
        if (!activePlayer.isEffectivelyOnline) {
            if (rapidAiJob?.isActive != true &&
                SystemClock.elapsedRealtime() >= estimatedAnimEndAtMs &&
                nowServerMs - startedAt >= 4_500L &&
                (game.phase == LudoGamePhase.ROLL || game.phase == LudoGamePhase.MOVE)
            ) {
                val coordinatorUid = pickCoordinatorUid(state)
                if (coordinatorUid == effectiveUserId()) {
                    scheduleRapidOfflineAiStep(
                        roomCode = roomCode,
                        expectedSeq = actionSeq,
                        targetSeat = game.turnSeat,
                        targetUid = activePlayer.uid,
                        phase = game.phase
                    )
                }
            }
            return
        }

        // Require a 5-second grace buffer past turnExpiresAt (or full effectiveDurationMs stall fallback if turnExpiresAt <= 0)
        val timedOut = if (game.turnExpiresAt > 0L) {
            nowServerMs > effectiveExpiresAt + 5_000L
        } else {
            nowServerMs - startedAt >= effectiveDurationMs
        }
        if (!timedOut) return
        if (state.isAnimatingOrSubmitting || state.isDiceRollingOptimistic) return
        if (SystemClock.elapsedRealtime() < estimatedAnimEndAtMs) return
        if (lastTimeoutAttemptSeq == actionSeq) return

        val coordinatorUid = pickCoordinatorUid(state) ?: return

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

    private fun showBanner(
        message: String,
        kind: LudoBannerKind = LudoBannerKind.EVENT,
        durationMs: Long = if (kind == LudoBannerKind.ERROR) 2_200L else 1_800L
    ) {
        bannerClearJob?.cancel()
        _boardState.update { it.copy(bannerMessage = message, bannerKind = kind) }
        bannerClearJob = viewModelScope.launch {
            delay(durationMs)
            _boardState.update { it.copy(bannerMessage = null, bannerKind = LudoBannerKind.EVENT) }
        }
    }

    private val reactionDismissJobs = mutableMapOf<Int, Job>()

    private fun showFloatingReactionBubble(
        seat: Int,
        text: String,
        messageId: String,
        senderUid: String = "",
        senderName: String = "",
        type: String = "text",
        stickerUrl: String = "",
        mediaUrl: String = "",
        durationMs: Long = 6_000L
    ) {
        val bubble = LudoReactionBubble(
            seat = seat,
            text = text,
            messageId = messageId,
            senderUid = senderUid,
            senderName = senderName,
            type = type,
            stickerUrl = stickerUrl,
            mediaUrl = mediaUrl
        )
        _reactionBubbles.update { it + (seat to bubble) }
        reactionDismissJobs[seat]?.cancel()
        reactionDismissJobs[seat] = viewModelScope.launch {
            delay(durationMs)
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
        connectedJob?.cancel()
        connectedJob = null
        metaJob?.cancel()
        gameJob?.cancel()
        reactionsJob?.cancel()
        soundboardJob?.cancel()
        soundboardClearJob?.cancel()
        rivalryJob?.cancel()
        chatJob?.cancel()
        adminOverridesJob?.cancel()
        timerJob?.cancel()
        turnHealthJob?.cancel()
        autoActionJob?.cancel()
        rapidAiJob?.cancel()
        bannerClearJob?.cancel()
        missingVerifyJob?.cancel()
        submittingSafetyJob?.cancel()
        moveSafetyJob?.cancel()
        metaJob = null
        gameJob = null
        reactionsJob = null
        soundboardJob = null
        soundboardClearJob = null
        rivalryJob = null
        chatJob = null
        adminOverridesJob = null
        timerJob = null
        turnHealthJob = null
        autoActionJob = null
        rapidAiJob = null
        bannerClearJob = null
        missingVerifyJob = null
        submittingSafetyJob = null
        moveSafetyJob = null
        lastRepairAttemptSeq = -1L
        lastSyncedShieldKey = null
        lastRivalryPairKey = null
        _activeSoundboardEvent.value = null
        _activeRivalryText.value = null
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
        private const val LUDO_ACTION_TIMEOUT_MS = 20_000L
        private const val MOVE_SUBMIT_SAFETY_TIMEOUT_MS = 2_500L
    }
}
