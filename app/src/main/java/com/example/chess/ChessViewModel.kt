package com.example.chess

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChessViewModel(
    private val repository: ChessRepository,
    val currentUserId: String
) : ViewModel() {

    private val _lobbyState = MutableStateFlow(
        ChessLobbyUiState(selectedTheme = ChessBoardThemePrefs.selectedTheme.value)
    )
    val lobbyState: StateFlow<ChessLobbyUiState> = _lobbyState.asStateFlow()

    private val _uiState = MutableStateFlow(ChessUiState())
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var openRoomsJob: Job? = null
    private var realtimeConnected = false
    private val recordedMatchKeys = HashSet<String>()

    /**
     * Lazily connects RTDB open-rooms listener strictly when Games Hub opens or a room is joined,
     * avoiding unnecessary Firebase RTDB startup during cold launch.
     */
    fun ensureRealtimeConnected() {
        ChessClockEngine.ensureSyncStarted()
        if (realtimeConnected && openRoomsJob?.isActive == true) return
        realtimeConnected = true
        startObservingOpenRooms()
    }

    private fun startObservingOpenRooms() {
        openRoomsJob?.cancel()
        openRoomsJob = viewModelScope.launch {
            repository.observeOpenRooms().collect { rooms ->
                _lobbyState.update { it.copy(openRooms = rooms) }
            }
        }
    }

    fun selectTimeControl(tc: ChessTimeControl) {
        _lobbyState.update { it.copy(selectedTimeControl = tc, errorMessage = null) }
    }

    fun selectTheme(theme: ChessBoardTheme) {
        _lobbyState.update { it.copy(selectedTheme = theme, errorMessage = null) }
    }

    fun selectPreferredSide(side: ChessPreferredSide) {
        _lobbyState.update { it.copy(preferredSide = side, errorMessage = null) }
    }

    fun onJoinCodeChanged(raw: String) {
        val filtered = raw.uppercase().filter { it.isLetterOrDigit() }.take(6)
        _lobbyState.update { it.copy(joinCodeInput = filtered, errorMessage = null) }
    }

    fun clearError() {
        _lobbyState.update { it.copy(errorMessage = null) }
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun createRoom(user: UserProfile?) {
        ensureRealtimeConnected()
        val state = _lobbyState.value
        if (state.isBusy) return
        viewModelScope.launch {
            _lobbyState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = repository.createRoom(
                hostUid = currentUserId,
                hostDisplayName = user?.displayName.orEmpty(),
                hostUsername = user?.username.orEmpty(),
                hostAvatarUrl = user?.photoURL.orEmpty(),
                timeControl = state.selectedTimeControl,
                boardTheme = state.selectedTheme,
                preferredSide = state.preferredSide
            )
            result.onSuccess { code ->
                _lobbyState.update { it.copy(isBusy = false, errorMessage = null) }
                observeRoom(code)
            }.onFailure { err ->
                _lobbyState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Unable to create Chess room."
                    )
                }
            }
        }
    }

    fun joinRoom(
        rawCode: String,
        user: UserProfile?,
        onResult: (Result<String>) -> Unit = {}
    ) {
        ensureRealtimeConnected()
        val code = rawCode.trim().uppercase()
        if (code.length < 4) {
            val msg = "Enter a valid 6-character room code."
            _lobbyState.update { it.copy(errorMessage = msg) }
            onResult(Result.failure(IllegalArgumentException(msg)))
            return
        }
        if (_uiState.value.activeRoomCode == code && _uiState.value.room != null && !_uiState.value.roomMissingConfirmed) {
            onResult(Result.success(code))
            return
        }
        viewModelScope.launch {
            _lobbyState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = repository.joinRoom(
                rawRoomCode = code,
                uid = currentUserId,
                displayName = user?.displayName.orEmpty(),
                username = user?.username.orEmpty(),
                avatarUrl = user?.photoURL.orEmpty()
            )
            result.onSuccess { joinedCode ->
                _lobbyState.update { it.copy(isBusy = false, joinCodeInput = "", errorMessage = null) }
                observeRoom(joinedCode)
                onResult(Result.success(joinedCode))
            }.onFailure { err ->
                _lobbyState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Unable to join Chess room."
                    )
                }
                onResult(Result.failure(err))
            }
        }
    }

    private fun observeRoom(roomCode: String) {
        roomObserverJob?.cancel()
        _uiState.update {
            ChessUiState(
                activeRoomCode = roomCode,
                room = null,
                isLoadingRoom = true,
                roomMissingConfirmed = false,
                errorMessage = null
            )
        }
        repository.attachPresence(roomCode, currentUserId)
        roomObserverJob = viewModelScope.launch {
            repository.observeRoom(roomCode).collect { room ->
                if (room == null) {
                    _uiState.update {
                        it.copy(
                            room = null,
                            isLoadingRoom = false,
                            roomMissingConfirmed = true
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            room = room,
                            isLoadingRoom = false,
                            roomMissingConfirmed = false
                        )
                    }
                    if (room.game.phaseEnum == ChessRoomStatus.FINISHED && room.players.containsKey(currentUserId)) {
                        val matchKey = "${room.meta.roomCode}_${room.meta.createdAt}_${room.game.moveSeq}"
                        if (recordedMatchKeys.add(matchKey)) {
                            viewModelScope.launch {
                                ChessStatsRepository.recordCompletedMatch(room, currentUserId)
                            }
                        }
                    }
                }
            }
        }
    }

    fun updateWaitingTimeControl(tc: ChessTimeControl) {
        val room = _uiState.value.room ?: return
        if (room.meta.hostUid != currentUserId || room.game.phaseEnum != ChessRoomStatus.WAITING) return
        _lobbyState.update { it.copy(selectedTimeControl = tc) }
        viewModelScope.launch {
            repository.updateWaitingTimeControl(room.meta.roomCode, tc)
        }
    }

    fun makeMove(fromSquare: String, toSquare: String, promotionPiece: String? = null) {
        val room = _uiState.value.room ?: return
        val game = room.game
        val me = room.players[currentUserId] ?: return
        if (game.phaseEnum != ChessRoomStatus.PLAYING || me.sideEnum != game.turnSideEnum) return

        val optimistic = ChessEngineHelper.applyMove(
            fen = game.fen,
            moveHistorySan = game.moveHistorySan,
            fromSquare = fromSquare,
            toSquare = toSquare,
            promotionPiece = promotionPiece,
            fenHistory = game.fenHistory
        ) ?: return

        val nowServerMs = ChessClockEngine.nowServerMs()
        val tc = room.meta.timeControlEnum
        val isUnlimited = game.isUnlimited || tc.isUnlimited
        val incrementMs = if (game.incrementMs > 0L) game.incrementMs else tc.incrementMs
        var nextWhiteMs = game.whiteTimeMs
        var nextBlackMs = game.blackTimeMs
        if (!isUnlimited && game.effectiveTurnStartedAt > 0L) {
            val elapsed = (nowServerMs - game.effectiveTurnStartedAt).coerceAtLeast(0L)
            if (me.sideEnum == ChessSide.WHITE) {
                nextWhiteMs = ((nextWhiteMs - elapsed).coerceAtLeast(0L)) + incrementMs
            } else {
                nextBlackMs = ((nextBlackMs - elapsed).coerceAtLeast(0L)) + incrementMs
            }
        }

        val nextRoom = room.copy(
            game = game.copy(
                fen = optimistic.newFen,
                turnSide = me.sideEnum.opposite.wire,
                moveSeq = game.moveSeq + 1,
                lastMoveUci = optimistic.uci,
                lastMoveSan = optimistic.san,
                lastMoveEvent = optimistic.eventType,
                checkedKingSquare = optimistic.checkedKingSquare.orEmpty(),
                moveHistorySan = game.moveHistorySan + optimistic.san,
                fenHistory = (game.fenHistory + optimistic.positionKey).takeLast(120),
                whiteTimeMs = nextWhiteMs,
                blackTimeMs = nextBlackMs,
                turnStartedAt = nowServerMs,
                lastTurnStartedAt = nowServerMs,
                drawOfferByUid = ""
            )
        )
        _uiState.update { it.copy(room = nextRoom, errorMessage = null) }

        viewModelScope.launch {
            val res = repository.makeMove(room, currentUserId, fromSquare, toSquare, promotionPiece)
            res.onFailure { err ->
                _uiState.update { it.copy(room = room, errorMessage = err.message) }
            }
        }
    }

    fun claimTimeout(timedOutSide: ChessSide) {
        val room = _uiState.value.room ?: return
        viewModelScope.launch {
            repository.claimTimeout(room, timedOutSide)
        }
    }

    fun resetTurnClockAfterPrep() {
        val room = _uiState.value.room ?: return
        if (room.game.phaseEnum != ChessRoomStatus.PLAYING || room.game.moveSeq > 0) return
        val nowMs = ChessClockEngine.nowServerMs()
        _uiState.update { state ->
            val r = state.room ?: return@update state
            if (r.game.moveSeq > 0) state else state.copy(
                room = r.copy(
                    game = r.game.copy(
                        turnStartedAt = nowMs,
                        lastTurnStartedAt = nowMs
                    )
                )
            )
        }
        viewModelScope.launch {
            repository.resetTurnClockAfterPrep(room.meta.roomCode)
        }
    }

    fun offerDraw() {
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch { repository.offerDraw(code, currentUserId) }
    }

    fun respondToDraw(accept: Boolean) {
        val room = _uiState.value.room ?: return
        viewModelScope.launch { repository.respondToDraw(room, currentUserId, accept) }
    }

    fun resign() {
        val room = _uiState.value.room ?: return
        viewModelScope.launch { repository.resign(room, currentUserId) }
    }

    fun requestRematch() {
        val room = _uiState.value.room ?: return
        viewModelScope.launch { repository.requestRematch(room, currentUserId) }
    }

    fun sendReaction(emoji: String) {
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch { repository.sendReaction(code, currentUserId, emoji) }
    }

    fun sendChatMessage(
        text: String,
        senderName: String,
        stickerId: String = "",
        replyTo: ChessChatMessage? = null
    ) {
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch {
            repository.sendChatMessage(
                roomCode = code,
                myUid = currentUserId,
                senderName = senderName,
                text = text,
                stickerId = stickerId,
                replyToMessageId = replyTo?.id.orEmpty(),
                replyToSenderName = replyTo?.senderName.orEmpty(),
                replyToText = replyTo?.let {
                    if (it.text.isNotBlank()) it.text else "Sticker"
                }.orEmpty()
            )
        }
    }

    fun sendDirectInvite(targetUid: String, fromName: String) {
        val room = _uiState.value.room ?: return
        viewModelScope.launch {
            repository.sendInvite(
                targetUid = targetUid,
                roomCode = room.meta.roomCode,
                fromUid = currentUserId,
                fromName = fromName,
                timeControl = room.meta.timeControlEnum
            )
        }
    }

    fun leaveRoom(myUsername: String = "Player") {
        val code = _uiState.value.activeRoomCode
        roomObserverJob?.cancel()
        roomObserverJob = null
        _uiState.value = ChessUiState()
        if (!code.isNullOrBlank()) {
            viewModelScope.launch {
                repository.leaveRoom(code, currentUserId, myUsername)
            }
        }
    }

    suspend fun leaveRoomAndAwait(myUsername: String = "Player") {
        val code = _uiState.value.activeRoomCode
        roomObserverJob?.cancel()
        roomObserverJob = null
        _uiState.value = ChessUiState()
        if (!code.isNullOrBlank()) {
            runCatching {
                repository.leaveRoom(code, currentUserId, myUsername)
            }
        }
    }

    override fun onCleared() {
        roomObserverJob?.cancel()
        openRoomsJob?.cancel()
        super.onCleared()
    }
}
