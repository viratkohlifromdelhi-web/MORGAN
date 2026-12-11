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

    init {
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

    fun joinRoom(rawCode: String, user: UserProfile?) {
        val code = rawCode.trim().uppercase()
        if (code.length < 4) {
            _lobbyState.update { it.copy(errorMessage = "Enter a valid 6-character room code.") }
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
            }.onFailure { err ->
                _lobbyState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Unable to join room."
                    )
                }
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
        viewModelScope.launch {
            repository.drawEdge(room, currentUserId, edgeKey).onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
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

    override fun onCleared() {
        roomObserverJob?.cancel()
        openRoomsJob?.cancel()
        super.onCleared()
    }
}
