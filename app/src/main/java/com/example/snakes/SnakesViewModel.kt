package com.example.snakes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * ViewModel powering both Online Multiplayer Snakes & Ladders (`snakesRooms/{roomCode}`)
 * and instant 1-tap Solo vs Bot (`@bot_viper`, 1,200ms auto-turn cadence) with zero
 * interference with LudoViewModel.
 */
class SnakesViewModel(
    private val repository: SnakesRepository,
    val currentUserId: String
) : ViewModel() {

    companion object {
        const val BOT_VIPER_UID = "bot_viper"
        const val BOT_VIPER_USERNAME = "bot_viper"
        const val BOT_VIPER_DISPLAY = "Viper Bot"
        private const val BOT_BREATHING_GAP_MS = 1_300L
        private const val BOT_WATCHDOG_MS = 7_500L
    }

    private val _lobbyState = MutableStateFlow(
        SnakesLobbyUiState(selectedTheme = SnakesBoardThemePrefs.selectedTheme.value)
    )
    val lobbyState: StateFlow<SnakesLobbyUiState> = _lobbyState.asStateFlow()

    private val _uiState = MutableStateFlow(SnakesUiState())
    val uiState: StateFlow<SnakesUiState> = _uiState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var botTurnJob: Job? = null
    private var botWatchdogJob: Job? = null
    private var lastCompletedRollId: String? = null
    private var lastSeenChatMessageId: String? = null

    fun ensureDiceEngineListening() {
        SnakesLaddersDiceEngine.ensureListening()
    }

    fun selectMaxPlayers(count: Int) {
        _lobbyState.update { it.copy(selectedMaxPlayers = count.coerceIn(2, 4), errorMessage = null) }
    }

    fun selectMode(mode: SnakesMode) {
        _lobbyState.update { it.copy(selectedMode = mode, errorMessage = null) }
    }

    fun selectTheme(theme: SnakesBoardTheme) {
        _lobbyState.update { it.copy(selectedTheme = theme, errorMessage = null) }
        val activeRoom = _uiState.value.room
        if (activeRoom != null) {
            if (_uiState.value.isSoloMode) {
                _uiState.update { state ->
                    state.copy(
                        localThemeOverride = theme,
                        room = state.room?.copy(meta = state.room.meta.copy(boardTheme = theme))
                    )
                }
            } else {
                _uiState.update { it.copy(localThemeOverride = theme) }
                // Host updates shared room preset during waiting phase; during play keep preset synced so snakes/ladders stay identical
                if (activeRoom.meta.hostUid == currentUserId && activeRoom.meta.status == SnakesRoomStatus.WAITING) {
                    viewModelScope.launch {
                        repository.updateRoomTheme(activeRoom.meta.roomCode, theme)
                    }
                }
            }
        }
    }

    fun updateJoinCode(raw: String) {
        val cleaned = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
        _lobbyState.update { it.copy(joinCodeInput = cleaned, errorMessage = null) }
    }

    fun clearLobbyError() {
        _lobbyState.update { it.copy(errorMessage = null) }
    }

    fun createOnlineRoom(
        username: String,
        displayName: String,
        photoUrl: String
    ) {
        if (_lobbyState.value.isBusy) return
        ensureDiceEngineListening()
        val snap = _lobbyState.value
        viewModelScope.launch {
            _lobbyState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.createRoom(
                hostUid = currentUserId,
                username = username,
                displayName = displayName,
                photoUrl = photoUrl,
                maxPlayers = snap.selectedMaxPlayers,
                mode = snap.selectedMode,
                theme = snap.selectedTheme
            ).onSuccess { code ->
                _lobbyState.update { it.copy(isBusy = false) }
                attachOnlineRoom(code)
            }.onFailure { err ->
                _lobbyState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Couldn't create Snakes room."
                    )
                }
            }
        }
    }

    fun joinOnlineRoom(
        rawCode: String,
        username: String,
        displayName: String,
        photoUrl: String,
        onResult: (Result<String>) -> Unit = {}
    ) {
        val normalized = rawCode.trim().uppercase()
        if (_uiState.value.activeRoomCode == normalized && _uiState.value.room != null) {
            onResult(Result.success(normalized))
            return
        }
        if (_lobbyState.value.isBusy) {
            onResult(Result.failure(IllegalStateException("Already joining a room.")))
            return
        }
        ensureDiceEngineListening()
        viewModelScope.launch {
            _lobbyState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.joinRoom(
                rawCode = normalized,
                uid = currentUserId,
                username = username,
                displayName = displayName,
                photoUrl = photoUrl
            ).onSuccess { code ->
                _lobbyState.update { it.copy(isBusy = false, joinCodeInput = "") }
                attachOnlineRoom(code)
                onResult(Result.success(code))
            }.onFailure { err ->
                _lobbyState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Couldn't join room $normalized."
                    )
                }
                onResult(Result.failure(err))
            }
        }
    }

    /**
     * Instant 1-tap Solo vs Bot (`@bot_viper`, 1,200ms auto-rolls) so a single user can
     * play and test every Classic / Rival Chaos mechanic, ladder climb, and snake slide immediately.
     */
    fun startSoloVsBot(
        username: String,
        displayName: String,
        photoUrl: String
    ) {
        ensureDiceEngineListening()
        stopObservers()
        val snap = _lobbyState.value
        val nowMs = System.currentTimeMillis()
        val roomCode = "BOT${(100..999).random()}"
        val safeName = displayName.trim().ifBlank { username.trim().removePrefix("@").ifBlank { "You" } }

        val human = SnakesPlayer(
            uid = currentUserId,
            username = username.trim(),
            displayName = safeName,
            photoUrl = photoUrl.trim(),
            seat = 0,
            isBot = false,
            joinedAt = nowMs
        )
        val bot = SnakesPlayer(
            uid = BOT_VIPER_UID,
            username = BOT_VIPER_USERNAME,
            displayName = BOT_VIPER_DISPLAY,
            photoUrl = "",
            seat = 1,
            isBot = true,
            joinedAt = nowMs + 1
        )
        val soloRoom = SnakesRoom(
            meta = SnakesRoomMeta(
                roomCode = roomCode,
                hostUid = currentUserId,
                maxPlayers = 2,
                mode = snap.selectedMode,
                boardTheme = snap.selectedTheme,
                status = SnakesRoomStatus.PLAYING,
                createdAt = nowMs,
                lastActivityAt = nowMs,
                isSoloBot = true
            ),
            players = linkedMapOf(human.uid to human, bot.uid to bot),
            positions = linkedMapOf(human.uid to 0, bot.uid to 0),
            connectedUids = setOf(human.uid, bot.uid),
            game = SnakesGameState(
                turnUid = human.uid,
                phase = SnakesGamePhase.ROLLING,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartPos = 0,
                statusText = "Your turn vs Viper Bot — roll 1 to unlock!",
                turnStartedAt = nowMs,
                turnNumber = 0
            )
        )
        SnakesLaddersDiceEngine.clearRoomState(roomCode)
        lastCompletedRollId = null
        lastSeenChatMessageId = null
        _uiState.value = SnakesUiState(
            activeRoomCode = roomCode,
            room = soloRoom,
            isLoadingRoom = false,
            isSoloMode = true,
            localThemeOverride = snap.selectedTheme
        )
    }

    fun startOnlineMatch(actorUsername: String) {
        val room = _uiState.value.room ?: return
        if (_uiState.value.isSoloMode) return
        viewModelScope.launch {
            repository.startMatch(room, currentUserId, actorUsername).onFailure { err ->
                _uiState.update { it.copy(roomError = err.localizedMessage ?: "Couldn't start match.") }
            }
        }
    }

    fun rollDice(actorUsername: String) {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSubmittingRoll) return
        if (room.meta.status != SnakesRoomStatus.PLAYING || room.game.phase != SnakesGamePhase.ROLLING) return
        if (room.game.turnUid != currentUserId) return

        val preset = SnakesBoardPresets.forTheme(room.meta.boardTheme)
        val rolledValue = SnakesLaddersDiceEngine.roll(
            roomKey = room.meta.roomCode,
            rollerUid = currentUserId,
            room = room,
            preset = preset
        )

        if (state.isSoloMode) {
            applySoloRoll(room, currentUserId, rolledValue, preset)
        } else {
            viewModelScope.launch {
                _uiState.update { it.copy(isSubmittingRoll = true, roomError = null) }
                repository.commitRoll(
                    room = room,
                    rollerUid = currentUserId,
                    rollerUsername = actorUsername,
                    diceValue = rolledValue,
                    preset = preset
                ).onFailure { err ->
                    _uiState.update { it.copy(roomError = err.localizedMessage ?: "Roll failed to sync.") }
                }
                _uiState.update { it.copy(isSubmittingRoll = false) }
            }
        }
    }

    private fun applySoloRoll(
        room: SnakesRoom,
        rollerUid: String,
        diceValue: Int,
        preset: SnakesBoardPreset
    ) {
        val nowMs = System.currentTimeMillis()
        val res = SnakesRulesEngine.resolveRoll(
            room = room,
            rollerUid = rollerUid,
            diceValue = diceValue,
            preset = preset,
            nowMs = nowMs
        )
        val nextTurnNum = room.game.turnNumber + 1
        SnakesLaddersDiceEngine.recordOutcome(room.meta.roomCode, rollerUid, nextTurnNum, res.lastRoll)

        val updatedRoom = room.copy(
            meta = room.meta.copy(
                status = res.nextStatus,
                lastActivityAt = nowMs
            ),
            positions = res.updatedPositions,
            game = SnakesGameState(
                turnUid = res.nextTurnUid,
                phase = res.nextPhase,
                diceValue = diceValue,
                consecutiveSixes = res.nextConsecutiveSixes,
                turnStartPos = res.nextTurnStartPos,
                winnerUid = res.winnerUid,
                finishOrder = res.finishOrder,
                statusText = res.statusText,
                turnStartedAt = nowMs,
                turnNumber = nextTurnNum,
                lastRoll = res.lastRoll
            )
        )
        _uiState.update { it.copy(room = updatedRoom) }

        // Do NOT roll for Viper Bot yet — wait for UI's 4-stage turn animation to finish
        // and call `onTurnAnimationFinished(rollId)`. Keep a gentle safety watchdog so the
        // bot can never stall if the composable leaves/re-enters composition mid-turn.
        botTurnJob?.cancel()
        botWatchdogJob?.cancel()
        if (updatedRoom.meta.status == SnakesRoomStatus.PLAYING && updatedRoom.game.turnUid == BOT_VIPER_UID) {
            val expectedRollId = res.lastRoll.rollId
            botWatchdogJob = viewModelScope.launch {
                delay(BOT_WATCHDOG_MS)
                val latest = _uiState.value.room ?: return@launch
                if (_uiState.value.isSoloMode &&
                    latest.meta.status == SnakesRoomStatus.PLAYING &&
                    latest.game.turnUid == BOT_VIPER_UID &&
                    latest.game.lastRoll?.rollId == expectedRollId &&
                    lastCompletedRollId != expectedRollId
                ) {
                    onTurnAnimationFinished(expectedRollId)
                }
            }
        }
    }

    /**
     * Called by [SnakesGameScreen] strictly AFTER Stage 4 of the current roll's animation
     * (dice tumble -> tile hops -> ladder/snake glide -> handoff hold) has finished.
     */
    fun onTurnAnimationFinished(animatedRollId: String) {
        if (animatedRollId.isNotBlank() && lastCompletedRollId == animatedRollId) return
        lastCompletedRollId = animatedRollId
        botWatchdogJob?.cancel()

        val state = _uiState.value
        val room = state.room ?: return
        if (!state.isSoloMode ||
            room.meta.status != SnakesRoomStatus.PLAYING ||
            room.game.turnUid != BOT_VIPER_UID
        ) {
            return
        }

        scheduleBotTurnAfterBreathingGap(expectedTurnNumber = room.game.turnNumber)
    }

    private fun scheduleBotTurnAfterBreathingGap(expectedTurnNumber: Int) {
        botTurnJob?.cancel()
        botTurnJob = viewModelScope.launch {
            delay(BOT_BREATHING_GAP_MS)
            val latest = _uiState.value.room ?: return@launch
            if (!_uiState.value.isSoloMode ||
                latest.meta.status != SnakesRoomStatus.PLAYING ||
                latest.game.turnUid != BOT_VIPER_UID ||
                latest.game.turnNumber != expectedTurnNumber
            ) {
                return@launch
            }
            val preset = SnakesBoardPresets.forTheme(latest.meta.boardTheme)
            val botRoll = SnakesLaddersDiceEngine.roll(
                roomKey = latest.meta.roomCode,
                rollerUid = BOT_VIPER_UID,
                room = latest,
                preset = preset
            )
            applySoloRoll(latest, BOT_VIPER_UID, botRoll, preset)
            val afterBot = _uiState.value.room ?: return@launch
            val ev = afterBot.game.lastRoll?.eventType
            if (ev == SnakesEventType.LADDER || ev == SnakesEventType.SNAKE || ev == SnakesEventType.BUMP) {
                val reactionEmoji = when (ev) {
                    SnakesEventType.LADDER -> "🔥"
                    SnakesEventType.SNAKE -> "💀"
                    else -> "😂"
                }
                val updatedReactions = afterBot.reactions.toMutableMap()
                updatedReactions[BOT_VIPER_UID] = SnakesReaction(
                    uid = BOT_VIPER_UID,
                    emoji = reactionEmoji,
                    timestamp = System.currentTimeMillis()
                )
                _uiState.update { it.copy(room = it.room?.copy(reactions = updatedReactions)) }
            }
        }
    }

    fun rematch(actorUsername: String) {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSoloMode) {
            val human = room.players[currentUserId]
            startSoloVsBot(
                username = human?.username.orEmpty(),
                displayName = human?.displayName.orEmpty(),
                photoUrl = human?.photoUrl.orEmpty()
            )
        } else {
            startOnlineMatch(actorUsername)
        }
    }

    fun sendReaction(emoji: String) {
        val state = _uiState.value
        val room = state.room ?: return
        val nowMs = System.currentTimeMillis()
        if (state.isSoloMode) {
            val updated = room.reactions.toMutableMap()
            updated[currentUserId] = SnakesReaction(uid = currentUserId, emoji = emoji, timestamp = nowMs)
            _uiState.update { it.copy(room = it.room?.copy(reactions = updated)) }
        } else {
            viewModelScope.launch {
                repository.sendReaction(room.meta.roomCode, currentUserId, emoji)
            }
        }
    }

    fun sendChatMessage(text: String, isSticker: Boolean = false) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val state = _uiState.value
        val room = state.room ?: return
        val me = room.players[currentUserId]
        val myName = me?.bestName ?: "You"
        val mySeat = me?.seat ?: 0
        val nowMs = System.currentTimeMillis()

        if (state.isSoloMode) {
            val msg = SnakesChatMessage(
                id = UUID.randomUUID().toString(),
                senderUid = currentUserId,
                senderName = myName,
                seat = mySeat,
                text = clean,
                isSticker = isSticker,
                timestamp = nowMs
            )
            _uiState.update { s ->
                val cur = s.room ?: return@update s
                s.copy(room = cur.copy(chatMessages = (cur.chatMessages + msg).takeLast(60)))
            }
        } else {
            viewModelScope.launch {
                repository.sendChatMessage(
                    roomCode = room.meta.roomCode,
                    senderUid = currentUserId,
                    senderName = myName,
                    seat = mySeat,
                    text = clean,
                    isSticker = isSticker
                )
            }
        }
    }

    fun sendInvites(targetUids: List<String>, fromName: String) {
        val room = _uiState.value.room ?: return
        if (_uiState.value.isSoloMode) return
        viewModelScope.launch {
            repository.sendInvites(
                targetUids = targetUids,
                roomCode = room.meta.roomCode,
                fromUid = currentUserId,
                fromName = fromName,
                mode = room.meta.mode,
                theme = room.meta.boardTheme
            )
        }
    }

    fun toggleChatDrawer(open: Boolean) {
        _uiState.update {
            it.copy(
                isChatOpen = open,
                unreadChatCount = if (open) 0 else it.unreadChatCount
            )
        }
    }

    fun leaveRoom(actorUsername: String) {
        val state = _uiState.value
        val room = state.room
        val isSolo = state.isSoloMode
        stopObservers()
        _uiState.value = SnakesUiState()
        if (!isSolo && room != null) {
            viewModelScope.launch {
                repository.leaveRoomCleanly(room, currentUserId, actorUsername)
            }
        }
    }

    suspend fun leaveRoomAndAwait(actorUsername: String) {
        val state = _uiState.value
        val room = state.room
        val isSolo = state.isSoloMode
        stopObservers()
        _uiState.value = SnakesUiState()
        if (!isSolo && room != null) {
            runCatching {
                repository.leaveRoomCleanly(room, currentUserId, actorUsername)
            }
        }
    }

    private fun attachOnlineRoom(roomCode: String) {
        stopObservers()
        val normalized = roomCode.trim().uppercase()
        lastSeenChatMessageId = null
        _uiState.value = SnakesUiState(
            activeRoomCode = normalized,
            isLoadingRoom = true,
            isSoloMode = false
        )
        roomObserverJob = viewModelScope.launch {
            repository.observeRoom(normalized).collect { result ->
                result.onSuccess { room ->
                    if (room == null) {
                        _uiState.update {
                            it.copy(
                                isLoadingRoom = false,
                                roomMissingConfirmed = true,
                                roomError = "Room #$normalized was closed or removed."
                            )
                        }
                    } else {
                        val msgs = room.chatMessages
                        val prevId = lastSeenChatMessageId
                        val deltaUnread = if (!_uiState.value.isChatOpen && prevId != null && msgs.isNotEmpty()) {
                            val prevIdx = msgs.indexOfLast { it.id == prevId }
                            val newOnes = if (prevIdx >= 0) msgs.drop(prevIdx + 1) else msgs.takeLast(1)
                            newOnes.count { it.senderUid != currentUserId }
                        } else {
                            0
                        }
                        if (msgs.isNotEmpty()) {
                            lastSeenChatMessageId = msgs.last().id
                        }
                        _uiState.update { current ->
                            current.copy(
                                activeRoomCode = normalized,
                                room = room,
                                isLoadingRoom = false,
                                roomMissingConfirmed = false,
                                roomError = null,
                                unreadChatCount = if (current.isChatOpen) 0 else current.unreadChatCount + deltaUnread
                            )
                        }
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingRoom = false,
                            roomError = err.localizedMessage ?: "Snakes RTDB sync error."
                        )
                    }
                }
            }
        }
    }

    private fun stopObservers() {
        roomObserverJob?.cancel()
        roomObserverJob = null
        botTurnJob?.cancel()
        botTurnJob = null
        botWatchdogJob?.cancel()
        botWatchdogJob = null
    }

    override fun onCleared() {
        stopObservers()
        super.onCleared()
    }
}
