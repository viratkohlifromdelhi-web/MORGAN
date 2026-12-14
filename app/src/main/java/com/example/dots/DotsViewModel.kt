package com.example.dots

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DotsViewModel(
    private val repository: DotsRepository,
    val currentUserId: String
) : ViewModel() {

    private val _lobbyState = MutableStateFlow(DotsLobbyUiState())
    val lobbyState: StateFlow<DotsLobbyUiState> = _lobbyState.asStateFlow()

    private val _uiState = MutableStateFlow(DotsUiState())
    val uiState: StateFlow<DotsUiState> = _uiState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var openRoomsJob: Job? = null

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
        val room = _uiState.value.room ?: return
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
                currentChainCount = nextChainCount
            )
        )
        _uiState.update { it.copy(room = nextRoom, errorMessage = null) }

        viewModelScope.launch {
            repository.drawEdge(room, currentUserId, edgeKey).onFailure { err ->
                _uiState.update { it.copy(room = room, errorMessage = err.message) }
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
        _uiState.value = DotsUiState()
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
