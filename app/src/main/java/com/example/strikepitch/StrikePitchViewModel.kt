package com.example.strikepitch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.data.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates Strike Pitch 2-phone online room creation, code joining, waiting-room state,
 * live chat, and match lifecycle while delegating high-frequency 25-30 Hz pitch sync directly
 * through [repository].
 */
class StrikePitchViewModel(
    val repository: StrikePitchRepository = StrikePitchRepository()
) : ViewModel() {

    private val _lobbyState = MutableStateFlow(StrikePitchLobbyUiState())
    val lobbyState: StateFlow<StrikePitchLobbyUiState> = _lobbyState.asStateFlow()

    private val _uiState = MutableStateFlow(StrikePitchOnlineUiState())
    val uiState: StateFlow<StrikePitchOnlineUiState> = _uiState.asStateFlow()

    private var roomJob: Job? = null
    private var connectionJob: Job? = null

    private fun currentUid(): String =
        FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()

    private fun observeConnectionIfNeeded() {
        if (connectionJob?.isActive == true) return
        connectionJob = viewModelScope.launch {
            repository.observeConnected().collect { connected ->
                _uiState.update { it.copy(isConnected = connected) }
            }
        }
    }

    fun ensureRealtimeConnected() {
        repository.ensureRealtimeConnected()
    }

    fun onJoinCodeChanged(raw: String) {
        val filtered = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
        _lobbyState.update { it.copy(joinCodeInput = filtered, errorMessage = null) }
    }

    fun clearError() {
        _lobbyState.update { it.copy(errorMessage = null) }
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun createRoom(
        user: UserProfile?,
        stadium: StrikePitchStadium = StrikePitchStadium.CHAMPIONS,
        p1Club: StrikePitchClub = StrikePitchClub.REAL_MADRID,
        p2Club: StrikePitchClub = StrikePitchClub.BARCELONA,
        powerUpsEnabled: Boolean = true
    ) {
        val uid = user?.uid?.ifBlank { null } ?: currentUid()
        if (uid.isBlank()) {
            _lobbyState.update { it.copy(errorMessage = "Please sign in first.") }
            return
        }
        if (_lobbyState.value.isLoading) return
        viewModelScope.launch {
            _lobbyState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = repository.createRoom(
                hostUid = uid,
                hostDisplayName = user?.displayName.orEmpty(),
                hostUsername = user?.username.orEmpty(),
                hostAvatarUrl = user?.photoURL.orEmpty(),
                stadium = stadium,
                p1Club = p1Club,
                p2Club = p2Club,
                powerUpsEnabled = powerUpsEnabled
            )
            _lobbyState.update { it.copy(isLoading = false) }
            result.onSuccess { code ->
                FeedbackManager.playUiSelect()
                attachToRoom(code)
            }.onFailure { err ->
                FeedbackManager.playInvalidAction()
                _lobbyState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Couldn't create Strike Pitch room.")
                }
            }
        }
    }

    fun joinRoom(
        rawCode: String,
        user: UserProfile?,
        preferredClub: StrikePitchClub = StrikePitchClub.BARCELONA,
        onResult: ((Result<String>) -> Unit)? = null
    ) {
        val uid = user?.uid?.ifBlank { null } ?: currentUid()
        if (uid.isBlank()) {
            val err = IllegalStateException("Please sign in first.")
            _lobbyState.update { it.copy(errorMessage = err.message) }
            onResult?.invoke(Result.failure(err))
            return
        }
        val cleanCode = StrikePitchRepository.normalizeCode(rawCode)
        if (cleanCode.length < 4) {
            val err = IllegalArgumentException("Enter the 6-character Strike Pitch room code.")
            _lobbyState.update { it.copy(errorMessage = err.message) }
            onResult?.invoke(Result.failure(err))
            return
        }
        if (_lobbyState.value.isLoading) {
            onResult?.invoke(Result.failure(IllegalStateException("Another room request is still in progress.")))
            return
        }
        viewModelScope.launch {
            _lobbyState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = repository.joinRoom(
                rawRoomCode = cleanCode,
                uid = uid,
                displayName = user?.displayName.orEmpty(),
                username = user?.username.orEmpty(),
                avatarUrl = user?.photoURL.orEmpty(),
                preferredClub = preferredClub
            )
            _lobbyState.update { it.copy(isLoading = false) }
            result.onSuccess { joinedCode ->
                FeedbackManager.playUiSelect()
                _lobbyState.update { it.copy(joinCodeInput = "") }
                attachToRoom(joinedCode)
                onResult?.invoke(Result.success(joinedCode))
            }.onFailure { err ->
                FeedbackManager.playInvalidAction()
                _lobbyState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Couldn't join room #$cleanCode.")
                }
                onResult?.invoke(Result.failure(err))
            }
        }
    }

    private fun attachToRoom(roomCode: String) {
        observeConnectionIfNeeded()
        roomJob?.cancel()
        _uiState.update {
            it.copy(
                activeRoomCode = roomCode,
                room = null,
                errorMessage = null
            )
        }
        roomJob = viewModelScope.launch {
            repository.observeRoom(roomCode).collect { room ->
                _uiState.update { state ->
                    if (room == null && state.activeRoomCode == roomCode) {
                        state.copy(room = null)
                    } else {
                        state.copy(room = room)
                    }
                }
            }
        }
    }

    fun startMatch() {
        val room = _uiState.value.room ?: return
        val uid = currentUid()
        if (uid.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = repository.startMatch(room, uid)
            _uiState.update { it.copy(isBusy = false) }
            res.onFailure { err ->
                FeedbackManager.playInvalidAction()
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Couldn't start match.") }
            }
        }
    }

    fun sendChatMessage(text: String, senderName: String, stickerId: String = "") {
        val roomCode = _uiState.value.activeRoomCode ?: return
        val uid = currentUid()
        if (uid.isBlank()) return
        viewModelScope.launch {
            repository.sendChat(
                roomCode = roomCode,
                uid = uid,
                senderName = senderName,
                text = text,
                stickerId = stickerId
            )
        }
    }

    fun leaveRoom(actorName: String) {
        val roomCode = _uiState.value.activeRoomCode ?: return
        val uid = currentUid()
        roomJob?.cancel()
        roomJob = null
        _uiState.value = StrikePitchOnlineUiState(isConnected = _uiState.value.isConnected)
        if (uid.isNotBlank()) {
            viewModelScope.launch {
                repository.leaveRoom(roomCode, uid, actorName)
            }
        }
    }

    suspend fun leaveRoomAndAwait(actorName: String) {
        val roomCode = _uiState.value.activeRoomCode ?: return
        val uid = currentUid()
        roomJob?.cancel()
        roomJob = null
        _uiState.value = StrikePitchOnlineUiState(isConnected = _uiState.value.isConnected)
        if (uid.isNotBlank()) {
            repository.leaveRoom(roomCode, uid, actorName)
        }
    }
}
