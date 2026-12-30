package com.example.chess

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChessViewModel(
    private val repository: ChessRepository,
    val currentUserId: String
) : ViewModel() {

    private val _lobbyState = MutableStateFlow(
        ChessLobbyUiState(selectedTheme = ChessBoardThemePrefs.selectedTheme.value)
    )
    val lobbyState: StateFlow<ChessLobbyUiState> = _lobbyState.asStateFlow()

    private val _uiState = MutableStateFlow(
        ChessUiState(localAiDifficulty = ChessAiPrefs.selectedDifficulty.value)
    )
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var openRoomsJob: Job? = null
    private var aiSearchJob: Job? = null
    private var liveEvalJob: Job? = null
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
     * Starts a 100% offline local 2-player Pass & Play Chess match (or consumes a pending
     * Solo vs Morgan AI request from `ChessLobbySection`). Zero Firebase / RTDB / Firestore writes.
     */
    fun startLocalPassAndPlay(user: UserProfile?, autoFlip: Boolean = true) {
        val pendingAi = ChessAiPrefs.consumePendingBotDifficulty()
        if (pendingAi != null) {
            startLocalBotMatch(user = user, difficulty = pendingAi)
            return
        }
        cancelLocalAiJobs()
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
                displayName = p1Name,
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

        val whiteUid = if (p1Side == ChessSide.WHITE) p1Uid else p2Uid
        val blackUid = if (p1Side == ChessSide.BLACK) p1Uid else p2Uid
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
                autoFlipLocal = autoFlip,
                isAiMatch = false,
                aiSide = ""
            ),
            players = players,
            connected = mapOf(p1Uid to true, p2Uid to true),
            game = ChessGameState(
                phase = ChessRoomStatus.PLAYING.wire,
                fen = ChessEngineHelper.INITIAL_FEN,
                turnSide = ChessSide.WHITE.wire,
                whiteUid = whiteUid,
                blackUid = blackUid,
                moveSeq = 0,
                fenHistory = listOf(ChessEngineHelper.INITIAL_FEN),
                whiteTimeMs = tc.initialMs,
                blackTimeMs = tc.initialMs,
                incrementMs = tc.incrementMs,
                isUnlimited = tc.isUnlimited,
                timeControlLabel = tc.label,
                turnStartedAt = nowMs,
                lastTurnStartedAt = nowMs,
                pendingOffer = null,
                lastOfferResponse = null,
                endReason = ""
            )
        )
        _uiState.value = ChessUiState(
            activeRoomCode = roomCode,
            room = localRoom,
            isLoadingRoom = false,
            roomMissingConfirmed = false,
            localAiDifficulty = ChessAiPrefs.selectedDifficulty.value,
            errorMessage = null
        )
        maybeTriggerLiveEval(localRoom)
    }

    /**
     * Starts a 100% offline Solo Chess match vs [ChessAi].
     * Strictly zero Firebase / RTDB writes and never invoked for online PvP.
     */
    fun startLocalBotMatch(
        user: UserProfile?,
        difficulty: ChessAiDifficulty = ChessAiPrefs.selectedDifficulty.value
    ) {
        cancelLocalAiJobs()
        roomObserverJob?.cancel()
        roomObserverJob = null
        val state = _lobbyState.value
        val tc = state.selectedTimeControl
        val nowMs = ChessClockEngine.nowServerMs()
        val roomCode = "BOT${(100..999).random()}"
        val p1Uid = currentUserId.ifBlank { "local_p1" }
        val aiUid = "local_ai"
        val p1Name = user?.displayName?.ifBlank { user.username.ifBlank { "You" } } ?: "You"
        val p1Side = when (state.preferredSide) {
            ChessPreferredSide.BLACK -> ChessSide.BLACK
            ChessPreferredSide.RANDOM -> if (kotlin.random.Random.nextBoolean()) ChessSide.WHITE else ChessSide.BLACK
            ChessPreferredSide.WHITE -> ChessSide.WHITE
        }
        val aiSide = p1Side.opposite

        val players = linkedMapOf(
            p1Uid to ChessPlayer(
                uid = p1Uid,
                displayName = p1Name,
                username = user?.username.orEmpty().ifBlank { "player_1" },
                avatarUrl = user?.photoURL.orEmpty(),
                side = p1Side.wire,
                joinedAt = nowMs
            ),
            aiUid to ChessPlayer(
                uid = aiUid,
                displayName = "Morgan AI · ${difficulty.label}",
                username = "morgan_ai",
                avatarUrl = "",
                side = aiSide.wire,
                joinedAt = nowMs + 1L
            )
        )

        val whiteUid = if (p1Side == ChessSide.WHITE) p1Uid else aiUid
        val blackUid = if (p1Side == ChessSide.BLACK) p1Uid else aiUid
        val botRoom = ChessRoom(
            meta = ChessRoomMeta(
                roomCode = roomCode,
                hostUid = p1Uid,
                status = ChessRoomStatus.PLAYING.wire,
                timeControl = tc.wire,
                boardTheme = state.selectedTheme.wire,
                createdAt = nowMs,
                lastActivityAt = nowMs,
                isLocalPassAndPlay = true,
                autoFlipLocal = false,
                isAiMatch = true,
                aiSide = aiSide.wire,
                aiDifficulty = difficulty.name
            ),
            players = players,
            connected = mapOf(p1Uid to true, aiUid to true),
            game = ChessGameState(
                phase = ChessRoomStatus.PLAYING.wire,
                fen = ChessEngineHelper.INITIAL_FEN,
                turnSide = ChessSide.WHITE.wire,
                whiteUid = whiteUid,
                blackUid = blackUid,
                moveSeq = 0,
                fenHistory = listOf(ChessEngineHelper.INITIAL_FEN),
                whiteTimeMs = tc.initialMs,
                blackTimeMs = tc.initialMs,
                incrementMs = tc.incrementMs,
                isUnlimited = tc.isUnlimited,
                timeControlLabel = tc.label,
                turnStartedAt = nowMs,
                lastTurnStartedAt = nowMs,
                pendingOffer = null,
                lastOfferResponse = null,
                endReason = ""
            )
        )
        _uiState.value = ChessUiState(
            activeRoomCode = roomCode,
            room = botRoom,
            isLoadingRoom = false,
            roomMissingConfirmed = false,
            localAiDifficulty = difficulty,
            errorMessage = null
        )
        if (aiSide == ChessSide.WHITE) {
            maybeTriggerAiTurn(botRoom)
        } else {
            maybeTriggerLiveEval(botRoom)
        }
    }

    fun toggleLocalAutoFlip() {
        _uiState.update { state ->
            val r = state.room ?: return@update state
            if (!r.meta.isLocalPassAndPlay) return@update state
            state.copy(room = r.copy(meta = r.meta.copy(autoFlipLocal = !r.meta.autoFlipLocal)))
        }
    }

    fun toggleLocalEvalBar(enabled: Boolean = !ChessAiPrefs.showLocalEvalBar.value) {
        val room = _uiState.value.room
        // Fair-play guard: never enable live eval bar on online PvP matches.
        if (room != null && !room.meta.isLocalPassAndPlay) return
        ChessAiPrefs.setShowLocalEvalBar(null, enabled)
        if (!enabled) {
            liveEvalJob?.cancel()
            liveEvalJob = null
            _uiState.update { it.copy(liveLocalEval = null, isLiveEvalRunning = false) }
        } else if (room != null) {
            maybeTriggerLiveEval(room)
        }
    }

    private fun cancelLocalAiJobs() {
        aiSearchJob?.cancel()
        aiSearchJob = null
        liveEvalJob?.cancel()
        liveEvalJob = null
        _uiState.update { it.copy(isAiThinking = false, isLiveEvalRunning = false) }
    }

    private fun maybeTriggerAiTurn(room: ChessRoom) {
        // Hard fair-play invariant: zero AI search on online PvP matches.
        val isOnlinePvp = !room.meta.isLocalPassAndPlay
        if (!ChessAi.isSearchAllowed(isOnlinePvp)) return
        if (!room.meta.isAiMatch) return
        if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return
        val aiSide = room.meta.aiSideEnum ?: return
        if (room.game.turnSideEnum != aiSide) return

        val expectedCode = room.meta.roomCode
        val expectedSeq = room.game.moveSeq
        val fen = room.game.fen
        val difficulty = room.meta.aiDifficultyEnum
        val fenHistSnapshot = room.game.fenHistory

        aiSearchJob?.cancel()
        liveEvalJob?.cancel()
        _uiState.update { it.copy(isAiThinking = true, isLiveEvalRunning = false) }
        aiSearchJob = viewModelScope.launch {
            try {
                val hashes = withContext(Dispatchers.Default) {
                    ChessAi.computePositionHashes(fenHistSnapshot)
                }
                val result = ChessAi.findBestMove(
                    fen = fen,
                    difficulty = difficulty,
                    isOnlinePvp = false,
                    recentHashes = hashes
                ) ?: return@launch

                // Crisp pacing floor so instant opening book / forced mates don't visually teleport
                val padMs = (120L - result.elapsedMs).coerceAtLeast(0L)
                if (padMs > 0L) delay(padMs)

                val current = _uiState.value.room ?: return@launch
                if (!current.meta.isLocalPassAndPlay || !current.meta.isAiMatch) return@launch
                if (current.meta.roomCode != expectedCode || current.game.moveSeq != expectedSeq) return@launch
                if (current.game.phaseEnum != ChessRoomStatus.PLAYING) return@launch
                if (current.game.turnSideEnum != aiSide) return@launch

                if (ChessAiPrefs.showLocalEvalBar.value) {
                    _uiState.update { it.copy(liveLocalEval = result.toPositionEval()) }
                }
                applyLocalMoveInternal(
                    room = current,
                    fromSquare = result.fromSquare,
                    toSquare = result.toSquare,
                    promotionPiece = result.promotion
                )
            } finally {
                _uiState.update { state ->
                    if (state.activeRoomCode == expectedCode) state.copy(isAiThinking = false) else state
                }
            }
        }
    }

    private fun maybeTriggerLiveEval(room: ChessRoom) {
        val isOnlinePvp = !room.meta.isLocalPassAndPlay
        if (!ChessAi.isSearchAllowed(isOnlinePvp)) return
        if (!ChessAiPrefs.showLocalEvalBar.value) return
        if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return
        if (room.meta.isAiMatch && room.game.turnSideEnum == room.meta.aiSideEnum) return

        val expectedCode = room.meta.roomCode
        val expectedSeq = room.game.moveSeq
        val fen = room.game.fen
        val fenHistSnapshot = room.game.fenHistory

        liveEvalJob?.cancel()
        _uiState.update { it.copy(isLiveEvalRunning = true) }
        liveEvalJob = viewModelScope.launch {
            try {
                val hashes = withContext(Dispatchers.Default) {
                    ChessAi.computePositionHashes(fenHistSnapshot)
                }
                val res = ChessAi.findBestMove(
                    fen = fen,
                    difficulty = ChessAiDifficulty.CLUB,
                    isOnlinePvp = false,
                    recentHashes = hashes
                )
                val current = _uiState.value.room ?: return@launch
                if (current.meta.isLocalPassAndPlay &&
                    current.meta.roomCode == expectedCode &&
                    current.game.moveSeq == expectedSeq
                ) {
                    _uiState.update { it.copy(liveLocalEval = res?.toPositionEval()) }
                }
            } finally {
                _uiState.update { state ->
                    if (state.activeRoomCode == expectedCode) state.copy(isLiveEvalRunning = false) else state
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

    fun swapSides() {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) return
        if (room.meta.hostUid != currentUserId) {
            _uiState.update { it.copy(errorMessage = com.example.games.RoomSeatPlanner.ERR_HOST_ONLY) }
            return
        }
        viewModelScope.launch {
            repository.swapChessSides(room.meta.roomCode, currentUserId)
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Couldn't swap sides") }
                }
        }
    }

    fun startMatch() {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) return
        if (room.meta.hostUid != currentUserId) {
            _uiState.update { it.copy(errorMessage = "Only the room host can start the match.") }
            return
        }
        viewModelScope.launch {
            repository.startMatch(room.meta.roomCode, currentUserId)
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Couldn't start match") }
                }
        }
    }

    private fun observeRoom(roomCode: String) {
        cancelLocalAiJobs()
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
                    val currentRoom = _uiState.value.room
                    val isStaleRegression = currentRoom != null &&
                        !currentRoom.meta.isLocalPassAndPlay &&
                        currentRoom.meta.roomCode == room.meta.roomCode &&
                        currentRoom.game.phaseEnum == ChessRoomStatus.PLAYING &&
                        room.game.phaseEnum == ChessRoomStatus.PLAYING &&
                        room.game.moveSeq < currentRoom.game.moveSeq
                    if (isStaleRegression) {
                        return@collect
                    }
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
        val state = _uiState.value
        val room = state.room ?: return
        val game = room.game
        val isLocal = room.meta.isLocalPassAndPlay
        if (game.phaseEnum != ChessRoomStatus.PLAYING) return

        if (isLocal) {
            // In solo AI matches, ignore human taps while it's the AI's turn.
            if (room.meta.isAiMatch && game.turnSideEnum == room.meta.aiSideEnum) return
            applyLocalMoveInternal(room, fromSquare, toSquare, promotionPiece)
            return
        }

        if (state.isMoveCommitInFlight) return
        val mySide = room.mySideOrNull(currentUserId) ?: return
        if (mySide != game.turnSideEnum) return

        val validated = ChessEngineHelper.applyMove(
            fen = game.fen,
            moveHistorySan = game.moveHistorySan,
            fromSquare = fromSquare,
            toSquare = toSquare,
            promotionPiece = promotionPiece,
            fenHistory = game.fenHistory
        ) ?: return

        // Online PvP: never invoke ChessAi. Apply optimistic local move immediately after
        // client-side legality validation so pieces move with zero network latency, then
        // confirm or cleanly revert on authoritative RTDB transaction response.
        val previousRoom = room
        val myDisplayName = room.players[currentUserId]?.bestName.orEmpty()
        val expectedSeq = game.moveSeq
        val targetRoomCode = room.meta.roomCode
        val optimisticSeq = expectedSeq + 1
        val nowServerMs = ChessClockEngine.nowServerMs()
        val optimisticGame = game.copy(
            fen = validated.newFen,
            turnSide = mySide.opposite.wire,
            moveSeq = optimisticSeq,
            lastMoveUci = validated.uci,
            lastMoveSan = validated.san,
            lastMoveEvent = validated.eventType,
            lastMove = ChessLastMove(
                from = fromSquare.lowercase(),
                to = toSquare.lowercase(),
                promotion = promotionPiece?.lowercase(),
                byUid = currentUserId,
                moveSeq = optimisticSeq
            ),
            checkedKingSquare = validated.checkedKingSquare.orEmpty(),
            moveHistorySan = game.moveHistorySan + validated.san,
            fenHistory = (game.fenHistory + validated.positionKey).takeLast(120),
            turnStartedAt = nowServerMs,
            lastTurnStartedAt = nowServerMs
        )
        _uiState.update {
            it.copy(
                room = room.copy(game = optimisticGame),
                isMoveCommitInFlight = true,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            try {
                val res = repository.makeMove(
                    room = previousRoom,
                    myUid = currentUserId,
                    myDisplayName = myDisplayName,
                    fromSquare = fromSquare,
                    toSquare = toSquare,
                    promotionPiece = promotionPiece,
                    expectedMoveSeq = expectedSeq
                )
                res.onFailure { err ->
                    _uiState.update { current ->
                        if (current.activeRoomCode == targetRoomCode) {
                            val currentSeq = current.room?.game?.moveSeq ?: -1
                            // Revert only if we are still on the failed optimistic move snapshot
                            val revertedRoom = if (currentSeq == optimisticSeq) previousRoom else current.room
                            current.copy(
                                room = revertedRoom,
                                errorMessage = err.message ?: "Move could not be committed."
                            )
                        } else current
                    }
                }
            } finally {
                _uiState.update { current ->
                    if (current.activeRoomCode == targetRoomCode) {
                        current.copy(isMoveCommitInFlight = false)
                    } else current
                }
            }
        }
    }

    private fun applyLocalMoveInternal(
        room: ChessRoom,
        fromSquare: String,
        toSquare: String,
        promotionPiece: String?
    ) {
        if (!room.meta.isLocalPassAndPlay) return
        val game = room.game
        if (game.phaseEnum != ChessRoomStatus.PLAYING) return
        val actingSide = game.turnSideEnum

        val validated = ChessEngineHelper.applyMove(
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
        if (!isUnlimited && game.effectiveTurnStartedAt > 0L && game.moveSeq > 0) {
            val elapsed = (nowServerMs - game.effectiveTurnStartedAt).coerceAtLeast(0L)
            if (actingSide == ChessSide.WHITE) {
                nextWhiteMs = ((nextWhiteMs - elapsed).coerceAtLeast(0L)) + incrementMs
            } else {
                nextBlackMs = ((nextBlackMs - elapsed).coerceAtLeast(0L)) + incrementMs
            }
        }

        val isTerminal = validated.gameOutcome != ChessEngineHelper.OUTCOME_ONGOING
        val nextPhase = if (isTerminal) ChessRoomStatus.FINISHED.wire else ChessRoomStatus.PLAYING.wire
        var nextWinnerSide = ""
        var nextWinnerUid = ""
        var nextReason = ""
        var nextEndReason = ""
        if (isTerminal) {
            when (validated.gameOutcome) {
                ChessEngineHelper.OUTCOME_CHECKMATE_WHITE -> {
                    nextWinnerSide = ChessSide.WHITE.wire
                    nextWinnerUid = room.resolvedWhiteUid()
                    nextReason = "Checkmate"
                    nextEndReason = "CHECKMATE"
                }
                ChessEngineHelper.OUTCOME_CHECKMATE_BLACK -> {
                    nextWinnerSide = ChessSide.BLACK.wire
                    nextWinnerUid = room.resolvedBlackUid()
                    nextReason = "Checkmate"
                    nextEndReason = "CHECKMATE"
                }
                ChessEngineHelper.OUTCOME_STALEMATE -> {
                    nextReason = "Stalemate"
                    nextEndReason = "STALEMATE"
                }
                ChessEngineHelper.OUTCOME_DRAW_INSUFFICIENT -> {
                    nextReason = "Insufficient Material"
                    nextEndReason = "DRAW_INSUFFICIENT"
                }
                ChessEngineHelper.OUTCOME_DRAW_REPETITION -> {
                    nextReason = "Threefold Repetition"
                    nextEndReason = "DRAW_REPETITION"
                }
                ChessEngineHelper.OUTCOME_DRAW_50_MOVE -> {
                    nextReason = "50-Move Rule"
                    nextEndReason = "DRAW_50_MOVE"
                }
            }
        }

        val actorUid = room.playerForSide(actingSide)?.uid ?: currentUserId
        val actorName = room.players[actorUid]?.bestName ?: actingSide.label
        val existingOffer = game.pendingOffer?.takeIf { it.isValid }
        val declinedOfferResponse = if (existingOffer != null && existingOffer.offeredByUid != actorUid) {
            ChessOfferResponse(
                status = "DECLINED",
                type = existingOffer.type,
                byUid = actorUid,
                byName = actorName,
                seq = existingOffer.offerId,
                createdAt = nowServerMs
            )
        } else game.lastOfferResponse

        val nextMoveSeq = game.moveSeq + 1
        val nextRoom = room.copy(
            meta = if (isTerminal) room.meta.copy(status = ChessRoomStatus.FINISHED.wire, lastActivityAt = nowServerMs) else room.meta,
            game = game.copy(
                phase = nextPhase,
                fen = validated.newFen,
                turnSide = actingSide.opposite.wire,
                moveSeq = nextMoveSeq,
                lastMoveUci = validated.uci,
                lastMoveSan = validated.san,
                lastMoveEvent = validated.eventType,
                lastMove = ChessLastMove(
                    from = fromSquare.lowercase(),
                    to = toSquare.lowercase(),
                    promotion = promotionPiece?.lowercase(),
                    byUid = actorUid,
                    moveSeq = nextMoveSeq
                ),
                checkedKingSquare = validated.checkedKingSquare.orEmpty(),
                moveHistorySan = game.moveHistorySan + validated.san,
                fenHistory = (game.fenHistory + validated.positionKey).takeLast(120),
                whiteTimeMs = nextWhiteMs,
                blackTimeMs = nextBlackMs,
                turnStartedAt = nowServerMs,
                lastTurnStartedAt = nowServerMs,
                drawOfferByUid = "",
                pendingOffer = null,
                lastOfferResponse = declinedOfferResponse,
                winnerUid = nextWinnerUid,
                winnerSide = nextWinnerSide,
                resultReason = nextReason,
                endReason = nextEndReason
            )
        )
        _uiState.update { it.copy(room = nextRoom, errorMessage = null) }
        if (isTerminal) {
            cancelLocalAiJobs()
        } else if (nextRoom.meta.isAiMatch && nextRoom.game.turnSideEnum == nextRoom.meta.aiSideEnum) {
            maybeTriggerAiTurn(nextRoom)
        } else {
            maybeTriggerLiveEval(nextRoom)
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
        val state = _uiState.value
        val room = state.room ?: return
        if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return
        if (room.game.pendingOffer?.isValid == true) return
        if (room.meta.isLocalPassAndPlay) {
            val actorUid = room.playerForSide(room.game.turnSideEnum)?.uid ?: currentUserId
            val actorName = room.players[actorUid]?.bestName ?: room.game.turnSideEnum.label
            val nowMs = System.currentTimeMillis()
            val offer = ChessPendingOffer(
                type = ChessPendingOfferType.DRAW.wire,
                offeredByUid = actorUid,
                offeredByName = actorName,
                offerId = "loc_draw_$nowMs",
                createdAt = nowMs
            )
            _uiState.update {
                it.copy(
                    room = room.copy(
                        game = room.game.copy(
                            drawOfferByUid = actorUid,
                            pendingOffer = offer
                        )
                    )
                )
            }
            return
        }
        sendOnlineOffer(ChessPendingOfferType.DRAW)
    }

    fun resign() {
        val state = _uiState.value
        val room = state.room ?: return
        if (room.game.phaseEnum != ChessRoomStatus.PLAYING) return
        if (room.meta.isLocalPassAndPlay) {
            cancelLocalAiJobs()
            val winnerSide = if (room.meta.isAiMatch) {
                room.meta.aiSideEnum ?: room.game.turnSideEnum.opposite
            } else {
                room.game.turnSideEnum.opposite
            }
            val winnerUid = room.playerForSide(winnerSide)?.uid.orEmpty()
            _uiState.update {
                it.copy(
                    room = room.copy(
                        meta = room.meta.copy(status = ChessRoomStatus.FINISHED.wire),
                        game = room.game.copy(
                            phase = ChessRoomStatus.FINISHED.wire,
                            winnerUid = winnerUid,
                            winnerSide = winnerSide.wire,
                            resultReason = "Resignation",
                            endReason = "RESIGN_LOCAL",
                            pendingOffer = null,
                            drawOfferByUid = ""
                        )
                    )
                )
            }
            return
        }
        if (room.game.pendingOffer?.isValid == true) return
        sendOnlineOffer(ChessPendingOfferType.RESIGN)
    }

    private fun sendOnlineOffer(type: ChessPendingOfferType) {
        val state = _uiState.value
        val room = state.room ?: return
        val code = state.activeRoomCode ?: return
        if (state.isOfferActionInFlight) return
        val myName = room.players[currentUserId]?.bestName.orEmpty().ifBlank { "Player" }
        _uiState.update { it.copy(isOfferActionInFlight = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val res = repository.sendOffer(code, currentUserId, myName, type)
                res.onFailure { err ->
                    _uiState.update { current ->
                        if (current.activeRoomCode == code) {
                            current.copy(errorMessage = err.message ?: "Unable to send offer.")
                        } else current
                    }
                }
            } finally {
                _uiState.update { current ->
                    if (current.activeRoomCode == code) current.copy(isOfferActionInFlight = false) else current
                }
            }
        }
    }

    fun cancelPendingOffer() {
        val state = _uiState.value
        val room = state.room ?: return
        val offer = room.game.pendingOffer?.takeIf { it.isValid } ?: return
        if (room.meta.isLocalPassAndPlay) {
            _uiState.update {
                it.copy(
                    room = room.copy(
                        game = room.game.copy(pendingOffer = null, drawOfferByUid = "")
                    )
                )
            }
            return
        }
        val code = state.activeRoomCode ?: return
        if (state.isOfferActionInFlight || offer.offeredByUid != currentUserId) return
        _uiState.update { it.copy(isOfferActionInFlight = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val res = repository.cancelOffer(code, currentUserId, offer.offerId)
                res.onFailure { err ->
                    _uiState.update { current ->
                        if (current.activeRoomCode == code) {
                            current.copy(errorMessage = err.message ?: "Unable to cancel offer.")
                        } else current
                    }
                }
            } finally {
                _uiState.update { current ->
                    if (current.activeRoomCode == code) current.copy(isOfferActionInFlight = false) else current
                }
            }
        }
    }

    fun respondToPendingOffer(accept: Boolean) {
        val state = _uiState.value
        val room = state.room ?: return
        val offer = room.game.pendingOffer?.takeIf { it.isValid } ?: return
        if (room.meta.isLocalPassAndPlay) {
            val receiverSide = room.game.turnSideEnum
            val receiverUid = room.playerForSide(receiverSide)?.uid ?: currentUserId
            val receiverName = room.players[receiverUid]?.bestName ?: receiverSide.label
            val nowMs = System.currentTimeMillis()
            val response = ChessOfferResponse(
                status = if (accept) "ACCEPTED" else "DECLINED",
                type = offer.type,
                byUid = receiverUid,
                byName = receiverName,
                seq = offer.offerId,
                createdAt = nowMs
            )
            _uiState.update {
                it.copy(
                    room = if (accept) {
                        when (offer.typeEnum) {
                            ChessPendingOfferType.RESIGN -> room.copy(
                                meta = room.meta.copy(status = ChessRoomStatus.FINISHED.wire),
                                game = room.game.copy(
                                    phase = ChessRoomStatus.FINISHED.wire,
                                    drawOfferByUid = "",
                                    pendingOffer = null,
                                    lastOfferResponse = response,
                                    winnerUid = receiverUid,
                                    winnerSide = receiverSide.wire,
                                    resultReason = "Resignation (Accepted)",
                                    endReason = "RESIGN_ACCEPTED"
                                )
                            )
                            else -> room.copy(
                                meta = room.meta.copy(status = ChessRoomStatus.FINISHED.wire),
                                game = room.game.copy(
                                    phase = ChessRoomStatus.FINISHED.wire,
                                    drawOfferByUid = "",
                                    pendingOffer = null,
                                    lastOfferResponse = response,
                                    winnerUid = "",
                                    winnerSide = "",
                                    resultReason = "Draw Agreed",
                                    endReason = "DRAW_ACCEPTED"
                                )
                            )
                        }
                    } else {
                        room.copy(
                            game = room.game.copy(
                                drawOfferByUid = "",
                                pendingOffer = null,
                                lastOfferResponse = response
                            )
                        )
                    }
                )
            }
            return
        }
        val code = state.activeRoomCode ?: return
        if (state.isOfferActionInFlight || offer.offeredByUid == currentUserId) return
        val myName = room.players[currentUserId]?.bestName.orEmpty().ifBlank { "Player" }
        _uiState.update { it.copy(isOfferActionInFlight = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val res = repository.respondToOffer(
                    room = room,
                    myUid = currentUserId,
                    myDisplayName = myName,
                    expectedOfferId = offer.offerId,
                    accept = accept
                )
                res.onFailure { err ->
                    _uiState.update { current ->
                        if (current.activeRoomCode == code) {
                            current.copy(errorMessage = err.message ?: "Unable to respond to offer.")
                        } else current
                    }
                }
            } finally {
                _uiState.update { current ->
                    if (current.activeRoomCode == code) current.copy(isOfferActionInFlight = false) else current
                }
            }
        }
    }

    fun respondToDraw(accept: Boolean) = respondToPendingOffer(accept)

    fun requestRematch() {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            cancelLocalAiJobs()
            val tc = room.meta.timeControlEnum
            val nowMs = ChessClockEngine.nowServerMs()
            val swappedPlayers = room.players.mapValues { (_, p) ->
                val newSide = p.sideEnum.opposite
                val newName = when (p.uid) {
                    "local_p2" -> "Friend (${newSide.label})"
                    "local_ai" -> "Morgan AI · ${room.meta.aiDifficultyEnum.label}"
                    else -> p.displayName
                }
                p.copy(side = newSide.wire, displayName = newName)
            }
            val nextWhiteUid = swappedPlayers.values.firstOrNull { it.sideEnum == ChessSide.WHITE }?.uid.orEmpty()
            val nextBlackUid = swappedPlayers.values.firstOrNull { it.sideEnum == ChessSide.BLACK }?.uid.orEmpty()
            val nextAiSide = if (room.meta.isAiMatch) {
                swappedPlayers["local_ai"]?.side.orEmpty()
            } else ""
            val rematchRoom = room.copy(
                meta = room.meta.copy(
                    status = ChessRoomStatus.PLAYING.wire,
                    lastActivityAt = nowMs,
                    aiSide = nextAiSide
                ),
                players = swappedPlayers,
                game = ChessGameState(
                    phase = ChessRoomStatus.PLAYING.wire,
                    fen = ChessEngineHelper.INITIAL_FEN,
                    turnSide = ChessSide.WHITE.wire,
                    whiteUid = nextWhiteUid,
                    blackUid = nextBlackUid,
                    moveSeq = 0,
                    fenHistory = listOf(ChessEngineHelper.INITIAL_FEN),
                    whiteTimeMs = tc.initialMs,
                    blackTimeMs = tc.initialMs,
                    incrementMs = tc.incrementMs,
                    isUnlimited = tc.isUnlimited,
                    timeControlLabel = tc.label,
                    turnStartedAt = nowMs,
                    lastTurnStartedAt = nowMs,
                    pendingOffer = null,
                    lastOfferResponse = null,
                    endReason = ""
                )
            )
            _uiState.update {
                it.copy(
                    room = rematchRoom,
                    liveLocalEval = null,
                    isAiThinking = false,
                    isLiveEvalRunning = false
                )
            }
            if (rematchRoom.meta.isAiMatch && rematchRoom.meta.aiSideEnum == ChessSide.WHITE) {
                maybeTriggerAiTurn(rematchRoom)
            } else {
                maybeTriggerLiveEval(rematchRoom)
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
        cancelLocalAiJobs()
        val room = _uiState.value.room
        val isLocal = room?.meta?.isLocalPassAndPlay == true
        val code = _uiState.value.activeRoomCode
        roomObserverJob?.cancel()
        roomObserverJob = null
        _uiState.value = ChessUiState(localAiDifficulty = ChessAiPrefs.selectedDifficulty.value)
        if (!isLocal && !code.isNullOrBlank()) {
            viewModelScope.launch {
                repository.leaveRoom(code, currentUserId, myUsername)
            }
        }
    }

    suspend fun leaveRoomAndAwait(myUsername: String = "Player") {
        cancelLocalAiJobs()
        val room = _uiState.value.room
        val isLocal = room?.meta?.isLocalPassAndPlay == true
        val code = _uiState.value.activeRoomCode
        roomObserverJob?.cancel()
        roomObserverJob = null
        _uiState.value = ChessUiState(localAiDifficulty = ChessAiPrefs.selectedDifficulty.value)
        if (!isLocal && !code.isNullOrBlank()) {
            runCatching {
                repository.leaveRoom(code, currentUserId, myUsername)
            }
        }
    }

    override fun onCleared() {
        cancelLocalAiJobs()
        roomObserverJob?.cancel()
        openRoomsJob?.cancel()
        super.onCleared()
    }
}
