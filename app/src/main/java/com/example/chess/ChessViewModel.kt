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
        val filtered = raw.filter { it.isDigit() }.take(4)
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

    /**
     * Starts a 100% offline local 2-player Pass & Play Chess match on one phone.
     * Zero Firebase / RTDB / Firestore writes.
     */
    fun startLocalPassAndPlay(user: UserProfile?, autoFlip: Boolean = true) {
        roomObserverJob?.cancel()
        roomObserverJob = null
        val state = _lobbyState.value
        val tc = state.selectedTimeControl
        val nowMs = ChessClockEngine.nowServerMs()
        val roomCode = "LOC${(100..999).random()}"
        val p1Uid = currentUserId.ifBlank { "local_p1" }
        val p2Uid = "local_p2"
        val p1Name = user?.displayName?.ifBlank { user.username.ifBlank { "White" } } ?: "Player 1"
        val p1IsBlack = state.preferredSide == ChessPreferredSide.BLACK
        val p1Side = if (p1IsBlack) ChessSide.BLACK else ChessSide.WHITE
        val p2Side = p1Side.opposite

        val players = linkedMapOf(
            p1Uid to ChessPlayer(
                uid = p1Uid,
                displayName = if (p1IsBlack) p1Name else p1Name,
                username = user?.username.orEmpty().ifBlank { "player_1" },
                avatarUrl = user?.photoURL.orEmpty(),
                side = p1Side.wire,
                joinedAt = nowMs
            ),
            p2Uid to ChessPlayer(
                uid = p2Uid,
                displayName = "Friend (${p2Side.label})",
                username = "player_2",
                avatarUrl = "",
                side = p2Side.wire,
                joinedAt = nowMs + 1L
            )
        )

        val localRoom = ChessRoom(
            meta = ChessRoomMeta(
                roomCode = roomCode,
                hostUid = p1Uid,
                status = ChessRoomStatus.PLAYING.wire,
                timeControl = tc.wire,
                boardTheme = state.selectedTheme.wire,
                createdAt = nowMs,
                lastActivityAt = nowMs,
                isLocalPassAndPlay = true,
                autoFlipLocal = autoFlip
            ),
            players = players,
            connected = mapOf(p1Uid to true, p2Uid to true),
            game = ChessGameState(
                phase = ChessRoomStatus.PLAYING.wire,
                fen = ChessEngineHelper.INITIAL_FEN,
                turnSide = ChessSide.WHITE.wire,
                moveSeq = 0,
                fenHistory = listOf(ChessEngineHelper.INITIAL_FEN),
                whiteTimeMs = tc.initialMs,
                blackTimeMs = tc.initialMs,
                incrementMs = tc.incrementMs,
                isUnlimited = tc.isUnlimited,
                timeControlLabel = tc.label,
                turnStartedAt = nowMs,
                lastTurnStartedAt = nowMs
            )
        )
        _uiState.value = ChessUiState(
            activeRoomCode = roomCode,
            room = localRoom,
            isLoadingRoom = false,
            roomMissingConfirmed = false,
            errorMessage = null
        )
    }

    fun toggleLocalAutoFlip() {
        _uiState.update { state ->
            val r = state.room ?: return@update state
            if (!r.meta.isLocalPassAndPlay) return@update state
            state.copy(room = r.copy(meta = r.meta.copy(autoFlipLocal = !r.meta.autoFlipLocal)))
        }
    }

    fun joinRoom(
        rawCode: String,
        user: UserProfile?,
        onResult: (Result<String>) -> Unit = {}
    ) {
        ensureRealtimeConnected()
        val code = rawCode.filter { it.isDigit() }.take(4)
        if (code.length != 4) {
            val msg = "Enter a valid 4-digit room code."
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
                    if (!room.meta.isLocalPassAndPlay && room.game.phaseEnum == ChessRoomStatus.FINISHED && room.players.containsKey(currentUserId)) {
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
        val isLocal = room.meta.isLocalPassAndPlay
        val actingSide = if (isLocal) {
            game.turnSideEnum
        } else {
            val me = room.players[currentUserId] ?: return
            if (me.sideEnum != game.turnSideEnum) return
            me.sideEnum
        }
        if (game.phaseEnum != ChessRoomStatus.PLAYING) return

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
        if (!isUnlimited && game.effectiveTurnStartedAt > 0L && (!isLocal || game.moveSeq > 0)) {
            val elapsed = (nowServerMs - game.effectiveTurnStartedAt).coerceAtLeast(0L)
            if (actingSide == ChessSide.WHITE) {
                nextWhiteMs = ((nextWhiteMs - elapsed).coerceAtLeast(0L)) + incrementMs
            } else {
                nextBlackMs = ((nextBlackMs - elapsed).coerceAtLeast(0L)) + incrementMs
            }
        }

        val isTerminal = optimistic.eventType in setOf("CHECKMATE", "STALEMATE", "DRAW", "THREEFOLD", "FIFTY_MOVE", "INSUFFICIENT")
        val nextPhase = if (isTerminal) ChessRoomStatus.FINISHED.wire else ChessRoomStatus.PLAYING.wire
        val nextWinnerSide = if (optimistic.eventType == "CHECKMATE") actingSide.wire else ""
        val nextWinnerUid = if (optimistic.eventType == "CHECKMATE") {
            room.playerForSide(actingSide)?.uid.orEmpty()
        } else ""
        val nextReason = when (optimistic.eventType) {
            "CHECKMATE" -> "Checkmate"
            "STALEMATE" -> "Stalemate"
            "THREEFOLD" -> "Threefold repetition"
            "FIFTY_MOVE" -> "50-move rule"
            "INSUFFICIENT" -> "Insufficient material"
            "DRAW" -> "Draw"
            else -> ""
        }

        val nextRoom = room.copy(
            meta = if (isTerminal) room.meta.copy(status = ChessRoomStatus.FINISHED.wire, lastActivityAt = nowServerMs) else room.meta,
            game = game.copy(
                phase = nextPhase,
                fen = optimistic.newFen,
                turnSide = actingSide.opposite.wire,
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
                drawOfferByUid = "",
                winnerUid = nextWinnerUid,
                winnerSide = nextWinnerSide,
                resultReason = nextReason
            )
        )
        _uiState.update { it.copy(room = nextRoom, errorMessage = null) }

        if (!isLocal) {
            viewModelScope.launch {
                val res = repository.makeMove(room, currentUserId, fromSquare, toSquare, promotionPiece)
                res.onFailure { err ->
                    _uiState.update { it.copy(room = room, errorMessage = err.message) }
                }
            }
        }
    }

    fun claimTimeout(timedOutSide: ChessSide) {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return
            val winnerSide = timedOutSide.opposite
            val winnerUid = room.playerForSide(winnerSide)?.uid.orEmpty()
            _uiState.update {
                it.copy(
                    room = room.copy(
                        meta = room.meta.copy(status = ChessRoomStatus.FINISHED.wire),
                        game = room.game.copy(
                            phase = ChessRoomStatus.FINISHED.wire,
                            winnerUid = winnerUid,
                            winnerSide = winnerSide.wire,
                            resultReason = "Time out",
                            whiteTimeMs = if (timedOutSide == ChessSide.WHITE) 0L else room.game.whiteTimeMs,
                            blackTimeMs = if (timedOutSide == ChessSide.BLACK) 0L else room.game.blackTimeMs
                        )
                    )
                )
            }
            return
        }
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
        if (!room.meta.isLocalPassAndPlay) {
            viewModelScope.launch {
                repository.resetTurnClockAfterPrep(room.meta.roomCode)
            }
        }
    }

    fun offerDraw() {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return
            val nextOffer = room.playerForSide(room.game.turnSideEnum)?.uid ?: currentUserId
            _uiState.update {
                it.copy(room = room.copy(game = room.game.copy(drawOfferByUid = nextOffer)))
            }
            return
        }
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch { repository.offerDraw(code, currentUserId) }
    }

    fun respondToDraw(accept: Boolean) {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            _uiState.update {
                it.copy(
                    room = if (accept) {
                        room.copy(
                            meta = room.meta.copy(status = ChessRoomStatus.FINISHED.wire),
                            game = room.game.copy(
                                phase = ChessRoomStatus.FINISHED.wire,
                                drawOfferByUid = "",
                                winnerUid = "",
                                winnerSide = "",
                                resultReason = "Draw by agreement"
                            )
                        )
                    } else {
                        room.copy(game = room.game.copy(drawOfferByUid = ""))
                    }
                )
            }
            return
        }
        viewModelScope.launch { repository.respondToDraw(room, currentUserId, accept) }
    }

    fun resign() {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return
            val winnerSide = room.game.turnSideEnum.opposite
            val winnerUid = room.playerForSide(winnerSide)?.uid.orEmpty()
            _uiState.update {
                it.copy(
                    room = room.copy(
                        meta = room.meta.copy(status = ChessRoomStatus.FINISHED.wire),
                        game = room.game.copy(
                            phase = ChessRoomStatus.FINISHED.wire,
                            winnerUid = winnerUid,
                            winnerSide = winnerSide.wire,
                            resultReason = "Resignation"
                        )
                    )
                )
            }
            return
        }
        viewModelScope.launch { repository.resign(room, currentUserId) }
    }

    fun requestRematch() {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            val tc = room.meta.timeControlEnum
            val nowMs = ChessClockEngine.nowServerMs()
            val swappedPlayers = room.players.mapValues { (_, p) ->
                val newSide = p.sideEnum.opposite
                val newName = if (p.uid == "local_p2") "Friend (${newSide.label})" else p.displayName
                p.copy(side = newSide.wire, displayName = newName)
            }
            _uiState.update {
                it.copy(
                    room = room.copy(
                        meta = room.meta.copy(status = ChessRoomStatus.PLAYING.wire, lastActivityAt = nowMs),
                        players = swappedPlayers,
                        game = ChessGameState(
                            phase = ChessRoomStatus.PLAYING.wire,
                            fen = ChessEngineHelper.INITIAL_FEN,
                            turnSide = ChessSide.WHITE.wire,
                            moveSeq = 0,
                            fenHistory = listOf(ChessEngineHelper.INITIAL_FEN),
                            whiteTimeMs = tc.initialMs,
                            blackTimeMs = tc.initialMs,
                            incrementMs = tc.incrementMs,
                            isUnlimited = tc.isUnlimited,
                            timeControlLabel = tc.label,
                            turnStartedAt = nowMs,
                            lastTurnStartedAt = nowMs
                        )
                    )
                )
            }
            return
        }
        viewModelScope.launch { repository.requestRematch(room, currentUserId) }
    }

    fun sendReaction(emoji: String) {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            val actorUid = room.playerForSide(room.game.turnSideEnum)?.uid ?: currentUserId
            val updated = room.reactions.toMutableMap()
            updated[actorUid] = ChessReaction(uid = actorUid, emoji = emoji, timestamp = System.currentTimeMillis())
            _uiState.update { it.copy(room = room.copy(reactions = updated)) }
            return
        }
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch { repository.sendReaction(code, currentUserId, emoji) }
    }

    fun sendChatMessage(
        text: String,
        senderName: String,
        stickerId: String = "",
        replyTo: ChessChatMessage? = null
    ) {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            val actor = room.playerForSide(room.game.turnSideEnum)
            val msg = ChessChatMessage(
                id = "loc_${System.nanoTime()}",
                senderUid = actor?.uid ?: currentUserId,
                senderName = actor?.bestName ?: senderName,
                text = text,
                stickerId = stickerId,
                replyToMessageId = replyTo?.id.orEmpty(),
                replyToSenderName = replyTo?.senderName.orEmpty(),
                replyToText = replyTo?.let { if (it.text.isNotBlank()) it.text else "Sticker" }.orEmpty(),
                timestamp = System.currentTimeMillis()
            )
            _uiState.update { it.copy(room = room.copy(chat = (room.chat + msg).takeLast(60))) }
            return
        }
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
        if (room.meta.isLocalPassAndPlay) return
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
        val room = _uiState.value.room
        val isLocal = room?.meta?.isLocalPassAndPlay == true
        val code = _uiState.value.activeRoomCode
        roomObserverJob?.cancel()
        roomObserverJob = null
        _uiState.value = ChessUiState()
        if (!isLocal && !code.isNullOrBlank()) {
            viewModelScope.launch {
                repository.leaveRoom(code, currentUserId, myUsername)
            }
        }
    }

    suspend fun leaveRoomAndAwait(myUsername: String = "Player") {
        val room = _uiState.value.room
        val isLocal = room?.meta?.isLocalPassAndPlay == true
        val code = _uiState.value.activeRoomCode
        roomObserverJob?.cancel()
        roomObserverJob = null
        _uiState.value = ChessUiState()
        if (!isLocal && !code.isNullOrBlank()) {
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
