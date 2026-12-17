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
        val filtered = raw.uppercase().filter { it.isLetterOrDigit() }.take(6)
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

    fun joinRoom(
        rawCode: String,
        user: UserProfile?,
        onResult: (Result<String>) -> Unit = {}
    ) {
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
        if (game.phaseEnum != DotsRoomStatus.PLAYING ||
            game.currentTurnUid != currentUserId ||
            !DotsRulesEngine.isValidEdgeKey(edgeKey, grid) ||
            game.edges.containsKey(edgeKey)
        ) {
            return
        }

        val updatedEdges = game.edges.toMutableMap().apply { put(edgeKey, currentUserId) }
        val newlyClaimed = DotsRulesEngine.findCompletedBoxesForEdge(
            edgeKey = edgeKey,
            updatedEdges = updatedEdges,
            existingBoxes = game.boxes,
            grid = grid
        )
        val updatedBoxes = game.boxes.toMutableMap().apply {
            newlyClaimed.forEach { put(it, currentUserId) }
        }
        val updatedScores = game.scores.toMutableMap()
        room.orderedPlayers.forEach { if (!updatedScores.containsKey(it.uid)) updatedScores[it.uid] = 0 }
        if (newlyClaimed.isNotEmpty()) {
            updatedScores[currentUserId] = (updatedScores[currentUserId] ?: 0) + newlyClaimed.size
        }
        val ordered = room.orderedPlayers
        val myIdx = ordered.indexOfFirst { it.uid == currentUserId }.coerceAtLeast(0)
        val nextTurnUid = if (newlyClaimed.isNotEmpty() || ordered.isEmpty()) {
            currentUserId
        } else {
            ordered[(myIdx + 1) % ordered.size].uid
        }
        val nextChainCount = if (newlyClaimed.isNotEmpty()) {
            game.currentChainCount + newlyClaimed.size
        } else {
            0
        }
        val nowMs = System.currentTimeMillis()
        val nextRoom = room.copy(
            game = game.copy(
                edges = updatedEdges,
                boxes = updatedBoxes,
                scores = updatedScores,
                currentTurnUid = nextTurnUid,
                moveSeq = game.moveSeq + 1,
                lastEdgeKey = edgeKey,
                lastMoveUid = currentUserId,
                lastClaimedBoxes = newlyClaimed,
                currentChainCount = nextChainCount,
                turnStartedAt = nowMs
            )
        )
        _uiState.update { it.copy(room = nextRoom, isSubmittingEdge = true, errorMessage = null) }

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

    fun requestRematch() {
        val room = _uiState.value.room ?: return
        viewModelScope.launch { repository.requestRematch(room, currentUserId) }
    }

    fun sendReaction(emoji: String) {
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch { repository.sendReaction(code, currentUserId, emoji) }
    }

    fun sendChatMessage(text: String, senderName: String, stickerId: String = "") {
        val code = _uiState.value.activeRoomCode ?: return
        viewModelScope.launch {
            repository.sendChatMessage(code, currentUserId, senderName, text, stickerId)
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
                gridSize = room.meta.gridSizeEnum
            )
        }
    }

    fun leaveRoom(myUsername: String = "Player") {
        val code = _uiState.value.activeRoomCode
        roomObserverJob?.cancel()
        roomObserverJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        repository.detachPresence()
        _uiState.value = DotsUiState()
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
        watchdogJob?.cancel()
        watchdogJob = null
        repository.detachPresence()
        _uiState.value = DotsUiState()
        if (!code.isNullOrBlank()) {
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
