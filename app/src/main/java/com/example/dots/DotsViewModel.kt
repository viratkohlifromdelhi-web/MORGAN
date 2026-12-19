package com.example.dots

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NonRetryableRoomConflict
import com.example.data.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DotsViewModel(
    private val repository: DotsRepository,
    val currentUserId: String
) : ViewModel() {

    companion object {
        private const val COORDINATOR_POLL_MS = 1_000L
        private const val OFFLINE_TAKEOVER_MS = 1_200L
        private const val TURN_STALL_TIMEOUT_MS = 25_000L
    }

    private val _lobbyState = MutableStateFlow(DotsLobbyUiState())
    val lobbyState: StateFlow<DotsLobbyUiState> = _lobbyState.asStateFlow()

    private val _uiState = MutableStateFlow(DotsUiState())
    val uiState: StateFlow<DotsUiState> = _uiState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var openRoomsJob: Job? = null
    private var watchdogJob: Job? = null
    private var lastObservedRound: Int = -1
    private var lastObservedMoveSeq: Int = -1
    private var lastWatchdogRound: Int = -1
    private var lastWatchdogMoveSeq: Int = -1
    private var trackedTurnRound: Int = -1
    private var trackedTurnMoveSeq: Int = -1
    private var trackedTurnLocalStartMs: Long = 0L

    fun ensureRealtimeConnected() {
        if (openRoomsJob?.isActive == true) return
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

    fun selectGridSize(size: DotsGridSize) {
        _lobbyState.update { it.copy(selectedGridSize = size, errorMessage = null) }
    }

    fun selectMaxPlayers(maxPlayers: Int) {
        _lobbyState.update { it.copy(selectedMaxPlayers = maxPlayers.coerceIn(2, 4), errorMessage = null) }
    }

    fun selectTheme(theme: DotsBoardTheme) {
        _lobbyState.update { it.copy(selectedTheme = theme, errorMessage = null) }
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
        val state = _lobbyState.value
        if (state.isBusy) return
        viewModelScope.launch {
            _lobbyState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = repository.createRoom(
                hostUid = currentUserId,
                hostDisplayName = user?.displayName.orEmpty(),
                hostUsername = user?.username.orEmpty(),
                hostAvatarUrl = user?.photoURL.orEmpty(),
                gridSize = state.selectedGridSize,
                boardTheme = state.selectedTheme,
                maxPlayers = state.selectedMaxPlayers
            )
            result.onSuccess { code ->
                _lobbyState.update { it.copy(isBusy = false, errorMessage = null) }
                observeRoom(code)
            }.onFailure { err ->
                _lobbyState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Unable to create Dots & Boxes room."
                    )
                }
            }
        }
    }

    /**
     * Starts a 100% offline local Pass & Play Dots & Boxes match for 2–4 friends
     * sharing one phone. Zero Firebase / RTDB writes.
     */
    fun startLocalPassAndPlay(user: UserProfile?) {
        roomObserverJob?.cancel()
        roomObserverJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        repository.detachPresence()

        val state = _lobbyState.value
        val count = state.selectedMaxPlayers.coerceIn(2, 4)
        val grid = state.selectedGridSize
        val theme = state.selectedTheme
        val nowMs = System.currentTimeMillis()
        val roomCode = "LOC${(100..999).random()}"
        val hostUid = currentUserId.ifBlank { "local_p1" }
        val p1Name = user?.displayName?.ifBlank { user.username.ifBlank { "Player 1" } } ?: "Player 1"

        val players = linkedMapOf<String, DotsPlayer>()
        val connected = linkedMapOf<String, Boolean>()
        val scores = linkedMapOf<String, Int>()
        for (seat in 0 until count) {
            val isFirst = seat == 0
            val uid = if (isFirst) hostUid else "local_p${seat + 1}"
            val name = if (isFirst) p1Name else "Player ${seat + 1}"
            val initial = if (isFirst) name.firstOrNull()?.uppercase() ?: "1" else "${seat + 1}"
            players[uid] = DotsPlayer(
                uid = uid,
                displayName = name,
                username = if (isFirst) user?.username.orEmpty().ifBlank { "player_1" } else "player_${seat + 1}",
                avatarUrl = if (isFirst) user?.photoURL.orEmpty() else "",
                seatIndex = seat,
                colorHex = DOTS_SEAT_HEX_PALETTE.getOrElse(seat) { DOTS_SEAT_HEX_PALETTE[0] },
                initial = initial
            )
            connected[uid] = true
            scores[uid] = 0
        }

        val localRoom = DotsRoom(
            meta = DotsRoomMeta(
                roomCode = roomCode,
                hostUid = hostUid,
                status = DotsRoomStatus.PLAYING.wire,
                gridSize = grid.wire,
                boardTheme = theme.wire,
                maxPlayers = count,
                createdAt = nowMs,
                lastActivityAt = nowMs,
                isLocalPassAndPlay = true
            ),
            players = players,
            connected = connected,
            game = DotsGameState(
                phase = DotsRoomStatus.PLAYING.wire,
                currentTurnUid = hostUid,
                moveSeq = 0,
                scores = scores,
                turnStartedAt = nowMs,
                roundNumber = 1
            )
        )
        _uiState.value = DotsUiState(
            activeRoomCode = roomCode,
            room = localRoom,
            isLoadingRoom = false,
            roomMissingConfirmed = false,
            errorMessage = null
        )
    }

    fun joinRoom(
        rawCode: String,
        user: UserProfile?,
        onResult: (Result<String>) -> Unit = {}
    ) {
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
                        errorMessage = err.message ?: "Unable to join room."
                    )
                }
                onResult(Result.failure(err))
            }
        }
    }

    private fun observeRoom(roomCode: String) {
        roomObserverJob?.cancel()
        watchdogJob?.cancel()
        lastObservedRound = -1
        lastObservedMoveSeq = -1
        lastWatchdogRound = -1
        lastWatchdogMoveSeq = -1
        trackedTurnRound = -1
        trackedTurnMoveSeq = -1
        trackedTurnLocalStartMs = 0L
        _uiState.update {
            DotsUiState(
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
                    val incomingRound = room.game.roundNumber
                    val incomingSeq = room.game.moveSeq
                    val staleSnapshot = incomingRound < lastObservedRound ||
                        (incomingRound == lastObservedRound && incomingSeq < lastObservedMoveSeq)
                    if (staleSnapshot) {
                        return@collect
                    }
                    if (incomingRound != lastObservedRound || incomingSeq != lastObservedMoveSeq) {
                        lastObservedRound = incomingRound
                        lastObservedMoveSeq = incomingSeq
                        trackedTurnRound = incomingRound
                        trackedTurnMoveSeq = incomingSeq
                        trackedTurnLocalStartMs = if (room.game.turnStartedAt > 0L) {
                            room.game.turnStartedAt
                        } else {
                            System.currentTimeMillis()
                        }
                    }
                    _uiState.update {
                        it.copy(
                            room = room,
                            isLoadingRoom = false,
                            roomMissingConfirmed = false
                        )
                    }
                }
            }
        }
        startCoordinatorWatchdog(roomCode)
    }

    private fun pickCoordinatorUid(room: DotsRoom): String? {
        val hostUid = room.meta.hostUid
        if (hostUid.isNotBlank() && room.players.containsKey(hostUid) && room.connected[hostUid] == true) {
            return hostUid
        }
        return room.orderedPlayers.firstOrNull { room.connected[it.uid] == true }?.uid
    }

    private fun startCoordinatorWatchdog(roomCode: String) {
        watchdogJob?.cancel()
        watchdogJob = viewModelScope.launch {
            while (isActive) {
                delay(COORDINATOR_POLL_MS)
                val state = _uiState.value
                val room = state.room ?: continue
                if (!room.meta.roomCode.equals(roomCode, ignoreCase = true)) continue
                if (room.meta.statusEnum != DotsRoomStatus.PLAYING || room.game.phaseEnum != DotsRoomStatus.PLAYING) {
                    continue
                }
                if (state.isSubmittingEdge) continue
                if (pickCoordinatorUid(room) != currentUserId) continue

                val turnUid = room.game.currentTurnUid
                if (turnUid.isBlank() || !room.players.containsKey(turnUid)) continue

                val nowMs = System.currentTimeMillis()
                val round = room.game.roundNumber
                val moveSeq = room.game.moveSeq
                if (trackedTurnRound != round || trackedTurnMoveSeq != moveSeq) {
                    trackedTurnRound = round
                    trackedTurnMoveSeq = moveSeq
                    trackedTurnLocalStartMs = if (room.game.turnStartedAt > 0L) room.game.turnStartedAt else nowMs
                }
                val startedAt = if (room.game.turnStartedAt > 0L) room.game.turnStartedAt else trackedTurnLocalStartMs
                val elapsedMs = nowMs - startedAt

                val turnOnline = room.connected[turnUid] == true
                val shouldOfflineAi = !turnOnline && elapsedMs >= OFFLINE_TAKEOVER_MS
                val shouldDeadManSwitch = turnOnline && elapsedMs >= TURN_STALL_TIMEOUT_MS
                if ((shouldOfflineAi || shouldDeadManSwitch) &&
                    (lastWatchdogRound != round || lastWatchdogMoveSeq != moveSeq)
                ) {
                    val autoEdge = DotsRulesEngine.pickSmartAutoEdge(
                        edges = room.game.edges,
                        boxes = room.game.boxes,
                        grid = room.meta.gridSizeEnum
                    ) ?: continue
                    lastWatchdogRound = round
                    lastWatchdogMoveSeq = moveSeq
                    repository.drawEdge(room, turnUid, autoEdge).onFailure { err ->
                        if (err !is NonRetryableRoomConflict) {
                            lastWatchdogRound = -1
                            lastWatchdogMoveSeq = -1
                        }
                    }
                }
            }
        }
    }

    fun startMatch() {
        val room = _uiState.value.room ?: return
        viewModelScope.launch {
            repository.startMatch(room, currentUserId).onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun drawEdge(edgeKey: String) {
        val state = _uiState.value
        if (state.isSubmittingEdge) return
        val room = state.room ?: return
        val game = room.game
        val grid = room.meta.gridSizeEnum
        val isLocal = room.meta.isLocalPassAndPlay
        val actorUid = if (isLocal) game.currentTurnUid else currentUserId
        if (game.phaseEnum != DotsRoomStatus.PLAYING ||
            (!isLocal && game.currentTurnUid != currentUserId) ||
            !DotsRulesEngine.isValidEdgeKey(edgeKey, grid) ||
            game.edges.containsKey(edgeKey)
        ) {
            return
        }

        val updatedEdges = game.edges.toMutableMap().apply { put(edgeKey, actorUid) }
        val newlyClaimed = DotsRulesEngine.findCompletedBoxesForEdge(
            edgeKey = edgeKey,
            updatedEdges = updatedEdges,
            existingBoxes = game.boxes,
            grid = grid
        )
        val updatedBoxes = game.boxes.toMutableMap().apply {
            newlyClaimed.forEach { put(it, actorUid) }
        }
        val updatedScores = game.scores.toMutableMap()
        room.orderedPlayers.forEach { if (!updatedScores.containsKey(it.uid)) updatedScores[it.uid] = 0 }
        if (newlyClaimed.isNotEmpty()) {
            updatedScores[actorUid] = (updatedScores[actorUid] ?: 0) + newlyClaimed.size
        }
        val ordered = room.orderedPlayers
        val myIdx = ordered.indexOfFirst { it.uid == actorUid }.coerceAtLeast(0)
        val isFinished = updatedBoxes.size >= grid.totalBoxes
        val winnerUids = if (isFinished) {
            val topScore = updatedScores.values.maxOrNull() ?: 0
            updatedScores.filterValues { it == topScore }.keys.toList()
        } else {
            emptyList()
        }
        val nextTurnUid = if (newlyClaimed.isNotEmpty() || ordered.isEmpty()) {
            actorUid
        } else {
            ordered[(myIdx + 1) % ordered.size].uid
        }
        val nextChainCount = if (newlyClaimed.isNotEmpty()) {
            game.currentChainCount + newlyClaimed.size
        } else {
            0
        }
        val nowMs = System.currentTimeMillis()
        val nextPhase = if (isFinished) DotsRoomStatus.FINISHED.wire else DotsRoomStatus.PLAYING.wire
        val nextRoom = room.copy(
            meta = if (isFinished) room.meta.copy(status = nextPhase, lastActivityAt = nowMs) else room.meta,
            game = game.copy(
                phase = nextPhase,
                edges = updatedEdges,
                boxes = updatedBoxes,
                scores = updatedScores,
                currentTurnUid = nextTurnUid,
                moveSeq = game.moveSeq + 1,
                lastEdgeKey = edgeKey,
                lastMoveUid = actorUid,
                lastClaimedBoxes = newlyClaimed,
                currentChainCount = nextChainCount,
                turnStartedAt = nowMs,
                winnerUids = winnerUids
            )
        )
        _uiState.update { it.copy(room = nextRoom, isSubmittingEdge = !isLocal, errorMessage = null) }

        if (!isLocal) {
            viewModelScope.launch {
                try {
                    repository.drawEdge(room, currentUserId, edgeKey).onFailure { err ->
                        _uiState.update { current ->
                            val restoredRoom = if ((current.room?.game?.moveSeq ?: 0) <= game.moveSeq + 1 &&
                                current.room?.game?.roundNumber == game.roundNumber
                            ) {
                                room
                            } else {
                                current.room
                            }
                            current.copy(
                                room = restoredRoom,
                                errorMessage = if (err is NonRetryableRoomConflict) null else err.message
                            )
                        }
                    }
                } finally {
                    _uiState.update { it.copy(isSubmittingEdge = false) }
                }
            }
        }
    }

    fun requestRematch() {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            val nowMs = System.currentTimeMillis()
            val ordered = room.orderedPlayers
            val starterIdx = room.game.roundNumber % ordered.size.coerceAtLeast(1)
            val starterUid = ordered.getOrNull(starterIdx)?.uid ?: currentUserId
            val resetScores = ordered.associate { it.uid to 0 }
            _uiState.update {
                it.copy(
                    room = room.copy(
                        meta = room.meta.copy(status = DotsRoomStatus.PLAYING.wire, lastActivityAt = nowMs),
                        game = DotsGameState(
                            phase = DotsRoomStatus.PLAYING.wire,
                            currentTurnUid = starterUid,
                            moveSeq = 0,
                            scores = resetScores,
                            turnStartedAt = nowMs,
                            roundNumber = room.game.roundNumber + 1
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
            val actorUid = room.game.currentTurnUid.ifBlank { currentUserId }
            val updated = room.reactions.toMutableMap()
            updated[actorUid] = DotsReaction(uid = actorUid, emoji = emoji, timestamp = System.currentTimeMillis())
            _uiState.update { it.copy(room = room.copy(reactions = updated)) }
            return
        }
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch { repository.sendReaction(code, currentUserId, emoji) }
    }

    fun sendChatMessage(text: String, senderName: String, stickerId: String = "") {
        val room = _uiState.value.room ?: return
        if (room.meta.isLocalPassAndPlay) {
            val actor = room.players[room.game.currentTurnUid]
            val msg = DotsChatMessage(
                id = "loc_${System.nanoTime()}",
                senderUid = actor?.uid ?: currentUserId,
                senderName = actor?.bestName ?: senderName,
                text = text,
                stickerId = stickerId,
                timestamp = System.currentTimeMillis()
            )
            _uiState.update { it.copy(room = room.copy(chat = (room.chat + msg).takeLast(60))) }
            return
        }
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch {
            repository.sendChatMessage(code, currentUserId, senderName, text, stickerId)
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
                gridSize = room.meta.gridSizeEnum
            )
        }
    }

    fun leaveRoom(myUsername: String = "Player") {
        val room = _uiState.value.room
        val isLocal = room?.meta?.isLocalPassAndPlay == true
        val code = _uiState.value.activeRoomCode
        roomObserverJob?.cancel()
        roomObserverJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        repository.detachPresence()
        _uiState.value = DotsUiState()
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
        watchdogJob?.cancel()
        watchdogJob = null
        repository.detachPresence()
        _uiState.value = DotsUiState()
        if (!isLocal && !code.isNullOrBlank()) {
            runCatching {
                repository.leaveRoom(code, currentUserId, myUsername)
            }
        }
    }

    override fun onCleared() {
        roomObserverJob?.cancel()
        watchdogJob?.cancel()
        openRoomsJob?.cancel()
        repository.detachPresence()
        super.onCleared()
    }
}
