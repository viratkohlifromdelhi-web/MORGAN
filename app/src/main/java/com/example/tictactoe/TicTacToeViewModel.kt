package com.example.tictactoe

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.ChessClockEngine
import com.example.data.UserProfile
import com.example.history.MatchHistoryRecorder
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class TicTacToeLobbyUiState(
    val selectedBoardSize: TicTacToeBoardSize = TicTacToeBoardSize.THREE,
    val selectedWinLength: Int = 3,
    val selectedSeriesLength: TicTacToeSeriesLength = TicTacToeSeriesLength.TEN,
    val selectedFirstTurnMode: TicTacToeFirstTurnMode = TicTacToeFirstTurnMode.RANDOM,
    val selectedDifficulty: TicTacToeDifficulty = TicTacToeDifficulty.CLUB,
    val joinCodeInput: String = "",
    val openRooms: List<TicTacToeOpenRoomSummary> = emptyList(),
    val isBusy: Boolean = false,
    val errorMessage: String? = null
)

@Immutable
data class TicTacToeUiState(
    val activeRoomCode: String? = null,
    val room: TicTacToeRoom? = null,
    val isSoloMode: Boolean = false,
    val isOnlinePvp: Boolean = false,
    val aiDifficulty: TicTacToeDifficulty = TicTacToeDifficulty.CLUB,
    val isAiThinking: Boolean = false,
    val isSubmittingMove: Boolean = false,
    val isLoadingRoom: Boolean = false,
    val roomMissingConfirmed: Boolean = false,
    val lastSavedMatchId: String? = null,
    val currentlyOpenRoomCode: String? = null,
    val errorMessage: String? = null
) {
    val seriesState: TicTacToeSeriesState?
        get() = room?.toSeriesState()
}

/**
 * ViewModel driving both Online PvP (`dotsRooms/TTT_{roomCode}`) and offline Solo vs Bot
 * Tic Tac Toe series (`3×3` & `5×5`, `5/10/15/20/25` rounds).
 *
 * SECURITY INVARIANT:
 * - When `isOnlinePvp == true`, [TicTacToeAi] is 100% disabled (ZERO watchdog / auto-moves).
 * - Uses [ChessClockEngine] for shared `.info/serverTimeOffset` turn timer sync.
 */
class TicTacToeViewModel(
    private val repository: TicTacToeRepository = TicTacToeRepository(),
    val currentUserId: String = ""
) : ViewModel() {

    companion object {
        const val BOT_UID = "bot_tictactoe"
        private const val AI_FEEL_DELAY_MS = 260L
        private val secureRandom = SecureRandom()
    }

    private val _lobbyState = MutableStateFlow(TicTacToeLobbyUiState())
    val lobbyState: StateFlow<TicTacToeLobbyUiState> = _lobbyState.asStateFlow()

    private val _uiState = MutableStateFlow(TicTacToeUiState())
    val uiState: StateFlow<TicTacToeUiState> = _uiState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var openRoomsJob: Job? = null
    private var aiTurnJob: Job? = null
    private var autoAdvanceJob: Job? = null

    private var lastObservedRematchNonce: Long = -1L
    private var lastObservedMoveSeq: Int = -1
    private var lastObservedRound: Int = -1
    private var savedMatchKey: String? = null

    fun ensureRealtimeConnected() {
        ChessClockEngine.ensureSyncStarted()
        if (openRoomsJob?.isActive == true) return
        repository.ensureRealtimeConnected()
        openRoomsJob = viewModelScope.launch {
            repository.observeOpenRooms().collect { rooms ->
                _lobbyState.update { it.copy(openRooms = rooms) }
            }
        }
    }

    fun setCurrentlyOpenRoom(code: String?) {
        _uiState.update { it.copy(currentlyOpenRoomCode = code?.let { c -> TicTacToeRepository.normalizeCode(c) }) }
    }

    fun selectBoardSize(size: TicTacToeBoardSize) {
        _lobbyState.update {
            it.copy(
                selectedBoardSize = size,
                selectedWinLength = size.defaultWinLength,
                errorMessage = null
            )
        }
    }

    fun selectWinLength(winLength: Int) {
        _lobbyState.update {
            val normalized = TicTacToeEngine.normalizeWinLength(it.selectedBoardSize.size, winLength)
            it.copy(selectedWinLength = normalized, errorMessage = null)
        }
    }

    fun selectSeriesLength(length: TicTacToeSeriesLength) {
        _lobbyState.update { it.copy(selectedSeriesLength = length, errorMessage = null) }
    }

    fun selectFirstTurnMode(mode: TicTacToeFirstTurnMode) {
        _lobbyState.update { it.copy(selectedFirstTurnMode = mode, errorMessage = null) }
    }

    fun selectDifficulty(difficulty: TicTacToeDifficulty) {
        _lobbyState.update { it.copy(selectedDifficulty = difficulty, errorMessage = null) }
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
        val cfg = _lobbyState.value
        if (cfg.isBusy) return
        ChessClockEngine.ensureSyncStarted()
        viewModelScope.launch {
            _lobbyState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = repository.createRoom(
                hostUid = currentUserId,
                hostDisplayName = user?.displayName.orEmpty(),
                hostUsername = user?.username.orEmpty(),
                hostAvatarUrl = user?.photoURL.orEmpty(),
                boardSize = cfg.selectedBoardSize,
                winLength = cfg.selectedWinLength,
                totalRounds = cfg.selectedSeriesLength,
                firstTurnMode = cfg.selectedFirstTurnMode
            )
            result.onSuccess { code ->
                _lobbyState.update { it.copy(isBusy = false, errorMessage = null) }
                observeRoom(code)
            }.onFailure { err ->
                _lobbyState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Unable to create Tic Tac Toe room."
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
        val code = TicTacToeRepository.normalizeCode(rawCode)
        if (code.length != 4) {
            val msg = "Enter a valid 4-digit room code."
            _lobbyState.update { it.copy(errorMessage = msg) }
            onResult(Result.failure(IllegalArgumentException(msg)))
            return
        }
        val current = _uiState.value
        if (current.activeRoomCode == code && current.room != null && current.isOnlinePvp && !current.roomMissingConfirmed) {
            onResult(Result.success(code))
            return
        }
        ChessClockEngine.ensureSyncStarted()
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
                        errorMessage = err.message ?: "Unable to join room."
                    )
                }
                onResult(Result.failure(err))
            }
        }
    }

    fun startSolo(
        user: UserProfile?,
        difficulty: TicTacToeDifficulty = _lobbyState.value.selectedDifficulty
    ) {
        cancelOnlineAndTimers()
        repository.detachPresence()
        savedMatchKey = null

        val cfg = _lobbyState.value
        val nowMs = System.currentTimeMillis()
        val roomCode = "SOLO"
        val myUid = currentUserId.ifBlank { "solo_player" }
        val myName = user?.displayName?.ifBlank { user.username.ifBlank { "You" } } ?: "You"
        val myUsername = user?.username.orEmpty().ifBlank { "player" }
        val myAvatar = user?.photoURL.orEmpty()
        val winLen = TicTacToeEngine.normalizeWinLength(cfg.selectedBoardSize.size, cfg.selectedWinLength)
        val starter = if (cfg.selectedFirstTurnMode == TicTacToeFirstTurnMode.RANDOM) {
            if (secureRandom.nextBoolean()) TicTacToeSymbol.X else TicTacToeSymbol.O
        } else {
            TicTacToeSymbol.X
        }

        val players = linkedMapOf(
            myUid to TicTacToePlayer(
                uid = myUid,
                displayName = myName,
                username = myUsername,
                avatarUrl = myAvatar,
                seatIndex = 0,
                symbol = TicTacToeSymbol.X.wire,
                colorHex = TTT_DEFAULT_X_COLOR_HEX,
                initial = myName.take(1).uppercase().ifBlank { "X" }
            ),
            BOT_UID to TicTacToePlayer(
                uid = BOT_UID,
                displayName = "Morgan Bot (${difficulty.label})",
                username = "morgan_bot",
                avatarUrl = "",
                seatIndex = 1,
                symbol = TicTacToeSymbol.O.wire,
                colorHex = TTT_DEFAULT_O_COLOR_HEX,
                initial = "AI"
            )
        )

        val soloRoom = TicTacToeRoom(
            meta = TicTacToeRoomMeta(
                roomCode = roomCode,
                hostUid = myUid,
                status = "playing",
                gameType = TicTacToeRepository.GAME_TYPE,
                createdAt = nowMs,
                updatedAt = nowMs,
                firstTurnMode = cfg.selectedFirstTurnMode.wire,
                isSoloMode = true
            ),
            players = players,
            connected = mapOf(myUid to true, BOT_UID to true),
            game = TicTacToeGameData(
                phase = TicTacToePhase.PLAYING.wire,
                boardSize = cfg.selectedBoardSize.size,
                winLength = winLen,
                totalRounds = cfg.selectedSeriesLength.rounds,
                currentRound = 1,
                board = TicTacToeEngine.emptyBoard(cfg.selectedBoardSize.size),
                xUid = myUid,
                oUid = BOT_UID,
                xColorHex = TTT_DEFAULT_X_COLOR_HEX,
                oColorHex = TTT_DEFAULT_O_COLOR_HEX,
                round1Starter = starter.wire,
                turn = starter.wire,
                moveSeq = 0,
                turnStartedAtMs = nowMs,
                startedAtMs = nowMs,
                rematchNonce = 0L
            )
        )

        _uiState.value = TicTacToeUiState(
            activeRoomCode = roomCode,
            room = soloRoom,
            isSoloMode = true,
            isOnlinePvp = false,
            aiDifficulty = difficulty,
            isAiThinking = false,
            isSubmittingMove = false,
            isLoadingRoom = false,
            roomMissingConfirmed = false,
            lastSavedMatchId = null,
            errorMessage = null
        )
        maybeTriggerSoloAiTurn()
    }

    private fun observeRoom(roomCode: String) {
        cancelOnlineAndTimers()
        savedMatchKey = null
        lastObservedRematchNonce = -1L
        lastObservedMoveSeq = -1
        lastObservedRound = -1

        _uiState.value = TicTacToeUiState(
            activeRoomCode = roomCode,
            room = null,
            isSoloMode = false,
            isOnlinePvp = true,
            isAiThinking = false,
            isSubmittingMove = false,
            isLoadingRoom = true,
            roomMissingConfirmed = false,
            currentlyOpenRoomCode = roomCode
        )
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
                    return@collect
                }
                val nonce = room.game.rematchNonce
                val round = room.game.currentRound
                val seq = room.game.moveSeq
                val isFreshRematch = nonce > lastObservedRematchNonce
                val isStale = !isFreshRematch &&
                    nonce == lastObservedRematchNonce &&
                    (round < lastObservedRound || (round == lastObservedRound && seq < lastObservedMoveSeq))
                if (isStale) return@collect

                lastObservedRematchNonce = nonce
                lastObservedRound = round
                lastObservedMoveSeq = seq

                _uiState.update {
                    it.copy(
                        room = room,
                        isSoloMode = false,
                        isOnlinePvp = true,
                        isLoadingRoom = false,
                        roomMissingConfirmed = false
                    )
                }

                when (room.game.phaseEnum) {
                    TicTacToePhase.ROUND_OVER -> scheduleAutoAdvanceIfNeeded(room)
                    TicTacToePhase.FINISHED, TicTacToePhase.DRAW, TicTacToePhase.RESIGNED -> {
                        autoAdvanceJob?.cancel()
                        persistSeriesFinishOnce(room, isSolo = false)
                    }
                    else -> {
                        autoAdvanceJob?.cancel()
                        if (isFreshRematch) {
                            _uiState.update { it.copy(lastSavedMatchId = null) }
                            savedMatchKey = null
                        }
                    }
                }
            }
        }
    }

    fun updateHostConfig(
        boardSize: TicTacToeBoardSize,
        winLength: Int,
        totalRounds: TicTacToeSeriesLength,
        firstTurnMode: TicTacToeFirstTurnMode
    ) {
        val state = _uiState.value
        val code = state.activeRoomCode ?: return
        if (!state.isOnlinePvp) return
        viewModelScope.launch {
            repository.updateHostConfig(code, currentUserId, boardSize, winLength, totalRounds, firstTurnMode)
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun swapSides() {
        val state = _uiState.value
        val room = state.room ?: return
        val code = state.activeRoomCode ?: return
        if (state.isOnlinePvp) {
            viewModelScope.launch {
                repository.swapSides(code, currentUserId)
                    .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
            }
        }
    }

    fun updatePlayerColor(targetUid: String, colorHex: String) {
        val state = _uiState.value
        val code = state.activeRoomCode ?: return
        if (!state.isOnlinePvp) return
        viewModelScope.launch {
            repository.updatePlayerColor(code, currentUserId, targetUid, colorHex)
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun startMatch() {
        val state = _uiState.value
        val code = state.activeRoomCode ?: return
        if (!state.isOnlinePvp) return
        viewModelScope.launch {
            repository.startMatch(code, currentUserId)
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun tapCell(cellIndex: Int) {
        val state = _uiState.value
        val room = state.room ?: return
        if (room.game.phaseEnum != TicTacToePhase.PLAYING) return

        if (state.isSoloMode && !state.isOnlinePvp) {
            if (state.isAiThinking) return
            val humanUid = room.game.xUid.takeIf { it != BOT_UID } ?: currentUserId.ifBlank { "solo_player" }
            val result = TicTacToeEngine.applyMove(
                state = room.toSeriesState(),
                cellIndex = cellIndex,
                actorUid = humanUid,
                expectedMoveSeq = room.game.moveSeq,
                nowMs = System.currentTimeMillis()
            )
            when (result) {
                is TicTacToeMoveResult.Rejected -> {
                    _uiState.update { it.copy(errorMessage = result.reason) }
                }
                is TicTacToeMoveResult.Applied -> {
                    applyLocalStateUpdate(result.state)
                }
            }
            return
        }

        // STRICT Online PvP path — ZERO AI calls ever!
        val code = state.activeRoomCode ?: return
        if (state.isSubmittingMove) return
        if (room.currentTurnUid() != currentUserId) return
        val expectedSeq = room.game.moveSeq
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingMove = true, errorMessage = null) }
            val res = repository.submitMove(
                roomCode = code,
                actorUid = currentUserId,
                cellIndex = cellIndex,
                expectedMoveSeq = expectedSeq
            )
            _uiState.update {
                it.copy(
                    isSubmittingMove = false,
                    errorMessage = res.exceptionOrNull()?.message
                )
            }
        }
    }

    private fun applyLocalStateUpdate(next: TicTacToeSeriesState) {
        val currentRoom = _uiState.value.room ?: return
        val nowMs = System.currentTimeMillis()
        val updatedGame = currentRoom.game.copy(
            phase = next.phase.wire,
            boardSize = next.boardSize,
            winLength = next.winLength,
            totalRounds = next.totalRounds,
            currentRound = next.currentRound,
            board = next.board,
            turn = next.turn.wire,
            moveSeq = next.moveSeq,
            xWins = next.xWins,
            oWins = next.oWins,
            draws = next.draws,
            roundHistory = next.roundHistory,
            winningLine = next.winningLine,
            lastMoveIndex = next.lastMoveIndex,
            roundEndedAtMs = next.roundEndedAtMs,
            turnStartedAtMs = if (next.phase == TicTacToePhase.PLAYING) nowMs else 0L,
            seriesWinnerUid = next.seriesWinnerUid,
            resultReason = if (next.phase == TicTacToePhase.FINISHED) {
                when {
                    next.xWins > next.oWins -> "Series Complete (${next.xWins}–${next.oWins})"
                    next.oWins > next.xWins -> "Series Complete (${next.oWins}–${next.xWins})"
                    else -> "Tied Series (${next.xWins}–${next.oWins})"
                }
            } else {
                currentRoom.game.resultReason
            }
        )
        val updatedRoom = currentRoom.copy(
            meta = currentRoom.meta.copy(
                status = next.phase.toMetaStatusLowercase(),
                updatedAt = nowMs
            ),
            game = updatedGame
        )
        _uiState.update { it.copy(room = updatedRoom, errorMessage = null) }

        when (next.phase) {
            TicTacToePhase.PLAYING -> maybeTriggerSoloAiTurn()
            TicTacToePhase.ROUND_OVER -> scheduleAutoAdvanceIfNeeded(updatedRoom)
            TicTacToePhase.FINISHED, TicTacToePhase.DRAW, TicTacToePhase.RESIGNED -> {
                autoAdvanceJob?.cancel()
                aiTurnJob?.cancel()
                persistSeriesFinishOnce(updatedRoom, isSolo = true)
            }
            else -> Unit
        }
    }

    private fun maybeTriggerSoloAiTurn() {
        val state = _uiState.value
        // Hard guard: AI is 100% disabled in online PvP
        if (!state.isSoloMode || state.isOnlinePvp) return
        val room = state.room ?: return
        if (room.game.phaseEnum != TicTacToePhase.PLAYING) return
        if (room.currentTurnUid() != BOT_UID) return

        aiTurnJob?.cancel()
        val seriesSnapshot = room.toSeriesState()
        val aiSymbol = room.game.turnEnum
        val diff = state.aiDifficulty
        aiTurnJob = viewModelScope.launch {
            _uiState.update { it.copy(isAiThinking = true) }
            delay(AI_FEEL_DELAY_MS)
            val chosen = withContext(Dispatchers.Default) {
                TicTacToeAi.pickMoveOrNull(
                    board = seriesSnapshot.board,
                    boardSize = seriesSnapshot.boardSize,
                    winLength = seriesSnapshot.winLength,
                    aiSymbol = aiSymbol,
                    difficulty = diff,
                    isOnlinePvp = _uiState.value.isOnlinePvp // explicit runtime lock
                )
            }
            _uiState.update { it.copy(isAiThinking = false) }
            val latest = _uiState.value
            val latestRoom = latest.room ?: return@launch
            if (!latest.isSoloMode || latest.isOnlinePvp) return@launch
            if (latestRoom.game.phaseEnum != TicTacToePhase.PLAYING) return@launch
            if (latestRoom.game.moveSeq != seriesSnapshot.moveSeq) return@launch
            if (chosen == null) return@launch

            val res = TicTacToeEngine.applyMove(
                state = latestRoom.toSeriesState(),
                cellIndex = chosen,
                actorUid = BOT_UID,
                expectedMoveSeq = seriesSnapshot.moveSeq,
                nowMs = System.currentTimeMillis()
            )
            if (res is TicTacToeMoveResult.Applied) {
                applyLocalStateUpdate(res.state)
            }
        }
    }

    private fun scheduleAutoAdvanceIfNeeded(room: TicTacToeRoom) {
        if (room.game.phaseEnum != TicTacToePhase.ROUND_OVER) return
        val roundNum = room.game.currentRound
        autoAdvanceJob?.cancel()
        autoAdvanceJob = viewModelScope.launch {
            delay(TicTacToeRepository.ROUND_OVER_AUTO_ADVANCE_MS)
            val current = _uiState.value
            val latestRoom = current.room ?: return@launch
            if (latestRoom.game.phaseEnum == TicTacToePhase.ROUND_OVER &&
                latestRoom.game.currentRound == roundNum
            ) {
                advanceRound()
            }
        }
    }

    fun advanceRound() {
        autoAdvanceJob?.cancel()
        val state = _uiState.value
        val room = state.room ?: return
        if (room.game.phaseEnum != TicTacToePhase.ROUND_OVER) return

        if (state.isSoloMode && !state.isOnlinePvp) {
            val next = TicTacToeEngine.advanceToNextRound(room.toSeriesState())
            applyLocalStateUpdate(next)
            return
        }
        val code = state.activeRoomCode ?: return
        viewModelScope.launch {
            repository.advanceRound(code, room.game.currentRound)
        }
    }

    fun rematchSeries(
        newSeriesLength: TicTacToeSeriesLength? = null,
        newBoardSize: TicTacToeBoardSize? = null,
        newWinLength: Int? = null
    ) {
        autoAdvanceJob?.cancel()
        aiTurnJob?.cancel()
        savedMatchKey = null
        val state = _uiState.value
        val room = state.room ?: return

        if (state.isSoloMode && !state.isOnlinePvp) {
            val nextSize = newBoardSize?.size ?: room.game.boardSize
            val nextWinLen = TicTacToeEngine.normalizeWinLength(nextSize, newWinLength ?: room.game.winLength)
            val nextTotal = newSeriesLength?.rounds ?: room.game.totalRounds
            val nextStarter = room.game.round1StarterEnum.opposite
            val nowMs = System.currentTimeMillis()
            val refreshed = room.copy(
                meta = room.meta.copy(status = "playing", updatedAt = nowMs),
                game = room.game.copy(
                    phase = TicTacToePhase.PLAYING.wire,
                    boardSize = nextSize,
                    winLength = nextWinLen,
                    totalRounds = nextTotal,
                    currentRound = 1,
                    board = TicTacToeEngine.emptyBoard(nextSize),
                    round1Starter = nextStarter.wire,
                    turn = nextStarter.wire,
                    moveSeq = 0,
                    xWins = 0,
                    oWins = 0,
                    draws = 0,
                    roundHistory = emptyList(),
                    winningLine = emptyList(),
                    lastMoveIndex = -1,
                    roundEndedAtMs = 0L,
                    turnStartedAtMs = nowMs,
                    startedAtMs = nowMs,
                    seriesWinnerUid = "",
                    resultReason = "",
                    rematchNonce = room.game.rematchNonce + 1L
                )
            )
            _uiState.update { it.copy(room = refreshed, lastSavedMatchId = null, errorMessage = null) }
            maybeTriggerSoloAiTurn()
            return
        }
        val code = state.activeRoomCode ?: return
        viewModelScope.launch {
            repository.rematchSeries(code, currentUserId, newSeriesLength, newBoardSize, newWinLength)
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun sendOfferDraw(myDisplayName: String) {
        val state = _uiState.value
        val code = state.activeRoomCode ?: return
        if (!state.isOnlinePvp) return
        viewModelScope.launch {
            repository.sendOffer(code, currentUserId, myDisplayName, "DRAW")
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun sendOfferResign(myDisplayName: String) {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSoloMode && !state.isOnlinePvp) {
            autoAdvanceJob?.cancel()
            aiTurnJob?.cancel()
            val updated = room.copy(
                meta = room.meta.copy(status = "finished", updatedAt = System.currentTimeMillis()),
                game = room.game.copy(
                    phase = TicTacToePhase.RESIGNED.wire,
                    seriesWinnerUid = BOT_UID,
                    resultReason = "Resigned Series"
                )
            )
            _uiState.update { it.copy(room = updated) }
            persistSeriesFinishOnce(updated, isSolo = true)
            return
        }
        val code = state.activeRoomCode ?: return
        viewModelScope.launch {
            repository.sendOffer(code, currentUserId, myDisplayName, "RESIGN")
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun cancelOffer() {
        val state = _uiState.value
        val code = state.activeRoomCode ?: return
        val offerId = state.room?.game?.pendingOffer?.offerId
        if (!state.isOnlinePvp) return
        viewModelScope.launch {
            repository.cancelOffer(code, currentUserId, offerId)
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun respondToOffer(myDisplayName: String, accept: Boolean) {
        val state = _uiState.value
        val code = state.activeRoomCode ?: return
        val offerId = state.room?.game?.pendingOffer?.offerId.orEmpty()
        if (!state.isOnlinePvp || offerId.isBlank()) return
        viewModelScope.launch {
            repository.respondToOffer(code, currentUserId, myDisplayName, offerId, accept)
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun sendChatMessage(senderName: String, text: String, stickerId: String = "") {
        val state = _uiState.value
        val code = state.activeRoomCode ?: return
        if (!state.isOnlinePvp) return
        viewModelScope.launch {
            repository.sendChatMessage(code, currentUserId, senderName, text, stickerId)
        }
    }

    fun sendReaction(emoji: String) {
        val state = _uiState.value
        val code = state.activeRoomCode ?: return
        if (!state.isOnlinePvp) return
        viewModelScope.launch {
            repository.sendReaction(code, currentUserId, emoji)
        }
    }

    fun sendDirectInvite(targetUid: String, fromName: String) {
        val state = _uiState.value
        val room = state.room ?: return
        val code = state.activeRoomCode ?: return
        if (!state.isOnlinePvp) return
        viewModelScope.launch {
            repository.sendInvite(
                targetUid = targetUid,
                roomCode = code,
                fromUid = currentUserId,
                fromName = fromName,
                boardSize = room.game.boardSize,
                winLength = room.game.winLength,
                totalRounds = room.game.totalRounds
            )
        }
    }

    fun leaveOrCloseRoom() {
        val state = _uiState.value
        val code = state.activeRoomCode
        cancelOnlineAndTimers()
        if (state.isOnlinePvp && !code.isNullOrBlank()) {
            viewModelScope.launch {
                repository.leaveOrCloseRoom(code, currentUserId)
            }
        } else {
            repository.detachPresence()
        }
        _uiState.value = TicTacToeUiState()
    }

    private fun persistSeriesFinishOnce(room: TicTacToeRoom, isSolo: Boolean) {
        val dedupeKey = "${room.meta.roomCode}_${room.game.startedAtMs}_${room.game.rematchNonce}"
        if (savedMatchKey == dedupeKey) return
        savedMatchKey = dedupeKey
        val xPlayer = room.playerForSymbol(TicTacToeSymbol.X)
        val oPlayer = room.playerForSymbol(TicTacToeSymbol.O)
        val matchId = MatchHistoryRecorder.saveTicTacToeFinish(
            roomCode = room.meta.roomCode,
            isSolo = isSolo,
            state = room.toSeriesState(),
            xDisplayName = xPlayer?.bestName ?: "Player X",
            xUsername = xPlayer?.username.orEmpty(),
            xPhotoUrl = xPlayer?.avatarUrl.orEmpty(),
            oDisplayName = oPlayer?.bestName ?: "Player O",
            oUsername = oPlayer?.username.orEmpty(),
            oPhotoUrl = oPlayer?.avatarUrl.orEmpty(),
            resultReason = room.game.resultReason,
            startedAtMs = room.game.startedAtMs.takeIf { it > 0L } ?: room.meta.createdAt,
            rematchNonce = room.game.rematchNonce,
            savedByUid = currentUserId.ifBlank { room.meta.hostUid }
        )
        _uiState.update { it.copy(lastSavedMatchId = matchId) }
    }

    private fun cancelOnlineAndTimers() {
        roomObserverJob?.cancel()
        roomObserverJob = null
        aiTurnJob?.cancel()
        aiTurnJob = null
        autoAdvanceJob?.cancel()
        autoAdvanceJob = null
    }

    override fun onCleared() {
        cancelOnlineAndTimers()
        openRoomsJob?.cancel()
        repository.detachPresence()
        super.onCleared()
    }
}
