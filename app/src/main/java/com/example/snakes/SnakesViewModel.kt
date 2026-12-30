package com.example.snakes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NonRetryableRoomConflict
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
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
        private const val COORDINATOR_POLL_MS = 1_000L
        private const val OFFLINE_TAKEOVER_MS = 1_200L
        private const val TURN_STALL_TIMEOUT_MS = 25_000L
    }

    private val _lobbyState = MutableStateFlow(
        SnakesLobbyUiState(selectedTheme = SnakesBoardThemePrefs.selectedTheme.value)
    )
    val lobbyState: StateFlow<SnakesLobbyUiState> = _lobbyState.asStateFlow()

    private val _uiState = MutableStateFlow(SnakesUiState())
    val uiState: StateFlow<SnakesUiState> = _uiState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var serverOffsetJob: Job? = null
    private var botTurnJob: Job? = null
    private var botWatchdogJob: Job? = null
    private var offlineAiJob: Job? = null
    private var watchdogJob: Job? = null
    private var serverTimeOffsetMs: Long = 0L
    private var lastCompletedRollId: String? = null
    private var pendingAnimationRollId: String? = null
    private var lastObservedTurnNumber: Int = -1
    private var lastRollLockTurnNumber: Int? = null
    private var lastWatchdogAttemptTurn: Int = -1
    private var trackedTurnNumberForStall: Int = -1
    private var trackedTurnLocalStartMs: Long = 0L
    private var lastSeenChatMessageId: String? = null
    private var previousOnlineByUid: Map<String, Boolean> = emptyMap()

    private fun serverNowMs(): Long = System.currentTimeMillis() + serverTimeOffsetMs

    fun ensureDiceEngineListening() {
        SnakesLaddersDiceEngine.ensureListening()
    }

    fun selectMaxPlayers(count: Int) {
        _lobbyState.update { it.copy(selectedMaxPlayers = count.coerceIn(2, 6), errorMessage = null) }
    }

    fun clearToastMessage() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun selectMode(mode: SnakesMode) {
        _lobbyState.update { it.copy(selectedMode = mode, errorMessage = null) }
    }

    fun selectGameMode(gameMode: com.example.ludo.SnakesGameMode) {
        _lobbyState.update { it.copy(selectedGameMode = gameMode, errorMessage = null) }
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
        val cleaned = raw.filter { it.isDigit() }.take(4)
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
                theme = snap.selectedTheme,
                gameMode = snap.selectedGameMode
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
                gameMode = snap.selectedGameMode,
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

    /**
     * Starts a 100% offline local Pass & Play Snakes & Ladders match for 2–6 friends
     * sharing one phone. Zero Firebase / RTDB writes.
     */
    fun startLocalPassAndPlay(
        username: String,
        displayName: String,
        photoUrl: String,
        maxPlayers: Int? = null
    ) {
        stopObservers()
        val snap = _lobbyState.value
        val count = (maxPlayers ?: snap.selectedMaxPlayers).coerceIn(2, 6)
        val roomCode = "LOC${(100..999).random()}"
        val nowMs = System.currentTimeMillis()
        val hostUid = currentUserId.ifBlank { "local_p1" }
        val p1Name = displayName.ifBlank { username.ifBlank { "Player 1" } }
        val players = linkedMapOf<String, SnakesPlayer>()
        val positions = linkedMapOf<String, Int>()
        val connected = linkedSetOf<String>()

        for (seat in 0 until count) {
            val isFirst = seat == 0
            val uid = if (isFirst) hostUid else "local_p${seat + 1}"
            val name = if (isFirst) p1Name else "Player ${seat + 1}"
            players[uid] = SnakesPlayer(
                uid = uid,
                username = if (isFirst) username.ifBlank { "player_1" } else "player_${seat + 1}",
                displayName = name,
                photoUrl = if (isFirst) photoUrl else "",
                seat = seat,
                isBot = false,
                joinedAt = nowMs + seat,
                isOnline = true,
                lastSeen = nowMs
            )
            positions[uid] = 0
            connected += uid
        }

        val localRoom = SnakesRoom(
            meta = SnakesRoomMeta(
                roomCode = roomCode,
                hostUid = hostUid,
                maxPlayers = count,
                mode = snap.selectedMode,
                gameMode = snap.selectedGameMode,
                boardTheme = snap.selectedTheme,
                status = SnakesRoomStatus.PLAYING,
                createdAt = nowMs,
                lastActivityAt = nowMs,
                isSoloBot = false,
                isLocalPassAndPlay = true
            ),
            players = players,
            positions = positions,
            connectedUids = connected,
            game = SnakesGameState(
                turnUid = hostUid,
                phase = SnakesGamePhase.ROLLING,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartPos = 0,
                statusText = "$p1Name's turn — roll 1 to unlock!",
                turnStartedAt = nowMs,
                turnNumber = 0
            )
        )
        SnakesLaddersDiceEngine.clearRoomState(roomCode)
        lastCompletedRollId = null
        lastSeenChatMessageId = null
        _uiState.value = SnakesUiState(
            activeRoomCode = roomCode,
            room = localRoom,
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

    /**
     * Room Creator (Host) ONLY: removes a player cleanly from Snakes & Ladders.
     */
    fun removePlayerByHost(targetUid: String) {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSoloMode) return
        if (room.meta.hostUid != currentUserId || targetUid.isBlank() || targetUid == currentUserId) return
        offlineAiJob?.cancel()
        viewModelScope.launch {
            repository.removePlayerByHost(room, currentUserId, targetUid)
                .onSuccess { removedHandle ->
                    _uiState.update { it.copy(toastMessage = "Removed $removedHandle from match") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(toastMessage = err.localizedMessage ?: "Unable to remove player") }
                }
        }
    }

    fun assignPlayerColor(targetUid: String, targetColorIndex: Int) {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSoloMode) return
        if (room.meta.hostUid != currentUserId) {
            _uiState.update { it.copy(toastMessage = com.example.games.RoomSeatPlanner.ERR_HOST_ONLY) }
            return
        }
        viewModelScope.launch {
            repository.assignPlayerColor(room.meta.roomCode, currentUserId, targetUid, targetColorIndex)
                .onFailure { err ->
                    _uiState.update { it.copy(toastMessage = err.localizedMessage ?: "Couldn't change color") }
                }
        }
    }

    fun movePlayerToSeat(targetUid: String, targetSeatIndex: Int) {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSoloMode) return
        if (room.meta.hostUid != currentUserId) {
            _uiState.update { it.copy(toastMessage = com.example.games.RoomSeatPlanner.ERR_HOST_ONLY) }
            return
        }
        viewModelScope.launch {
            repository.movePlayerToSeat(room.meta.roomCode, currentUserId, targetUid, targetSeatIndex)
                .onFailure { err ->
                    _uiState.update { it.copy(toastMessage = err.localizedMessage ?: "Couldn't move seat") }
                }
        }
    }

    fun swapPlayersPositionAndColor(uidA: String, uidB: String, swapColors: Boolean = true) {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSoloMode) return
        if (room.meta.hostUid != currentUserId) {
            _uiState.update { it.copy(toastMessage = com.example.games.RoomSeatPlanner.ERR_HOST_ONLY) }
            return
        }
        viewModelScope.launch {
            repository.swapPlayersPositionAndColor(room.meta.roomCode, currentUserId, uidA, uidB, swapColors)
                .onFailure { err ->
                    _uiState.update { it.copy(toastMessage = err.localizedMessage ?: "Couldn't swap players") }
                }
        }
    }

    fun toggleFirstTurnMode() {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSoloMode) return
        if (room.meta.hostUid != currentUserId) return
        val nextMode = room.meta.firstTurnModeEnum.toggled()
        viewModelScope.launch {
            repository.updateFirstTurnMode(room.meta.roomCode, currentUserId, nextMode)
                .onFailure { err ->
                    _uiState.update { it.copy(toastMessage = err.localizedMessage ?: "Couldn't update first turn mode") }
                }
        }
    }

    fun rollDice(actorUsername: String) {
        val state = _uiState.value
        val room = state.room ?: return
        if (state.isSubmittingRoll || state.isLocalRollPending) return
        if (room.meta.status != SnakesRoomStatus.PLAYING || room.game.phase != SnakesGamePhase.ROLLING) return
        val isLocalPass = room.meta.isLocalPassAndPlay
        if (!isLocalPass && room.game.turnUid != currentUserId) return
        val rollerUid = if (isLocalPass) room.game.turnUid else currentUserId
        val lockTurn = room.game.turnNumber
        if (!state.isSoloMode && lastRollLockTurnNumber == lockTurn) return

        val preset = SnakesBoardPresets.forGameMode(room.meta.boardTheme, room.meta.gameMode)
        val rolledValue = SnakesLaddersDiceEngine.roll(
            roomKey = room.meta.roomCode,
            rollerUid = rollerUid,
            room = room,
            preset = preset
        )

        if (state.isSoloMode) {
            applySoloRoll(room, rollerUid, rolledValue, preset)
        } else {
            lastRollLockTurnNumber = lockTurn
            _uiState.update { it.copy(isSubmittingRoll = true, isLocalRollPending = true, roomError = null) }
            viewModelScope.launch {
                try {
                    repository.commitRoll(
                        room = room,
                        rollerUid = currentUserId,
                        rollerUsername = actorUsername,
                        diceValue = rolledValue,
                        preset = preset
                    ).onSuccess { res ->
                        // Apply committed roll directly on transaction onComplete — zero post-write echo wait!
                        val nextTurnNum = room.game.turnNumber + 1
                        val immediateRoom = room.copy(
                            meta = room.meta.copy(status = res.nextStatus, lastActivityAt = res.lastRoll.timestamp),
                            positions = res.updatedPositions,
            shields = res.updatedShields,
                            game = SnakesGameState(
                                turnUid = res.nextTurnUid,
                                phase = res.nextPhase,
                                diceValue = rolledValue,
                                consecutiveSixes = res.nextConsecutiveSixes,
                                turnStartPos = res.nextTurnStartPos,
                                winnerUid = res.winnerUid,
                                finishOrder = res.finishOrder,
                                statusText = res.statusText,
                                turnStartedAt = res.lastRoll.timestamp,
                                turnNumber = nextTurnNum,
                                lastRoll = res.lastRoll
                            )
                        )
                        _uiState.update { cur ->
                            val curRoom = cur.room
                            if (curRoom != null && curRoom.game.turnNumber < nextTurnNum) {
                                cur.copy(
                                    room = immediateRoom,
                                    isSubmittingRoll = false,
                                    isLocalRollPending = false
                                )
                            } else {
                                cur.copy(isSubmittingRoll = false, isLocalRollPending = false)
                            }
                        }
                    }.onFailure { err ->
                        lastRollLockTurnNumber = null
                        if (err !is NonRetryableRoomConflict) {
                            _uiState.update { it.copy(roomError = err.localizedMessage ?: "Roll failed to sync.") }
                        }
                    }
                } finally {
                    _uiState.update { it.copy(isSubmittingRoll = false, isLocalRollPending = false) }
                }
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
            shields = res.updatedShields,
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
        if (!updatedRoom.meta.isLocalPassAndPlay &&
            updatedRoom.meta.status == SnakesRoomStatus.PLAYING &&
            updatedRoom.game.turnUid == BOT_VIPER_UID
        ) {
            val expectedRollId = res.lastRoll.rollId
            botWatchdogJob = viewModelScope.launch {
                delay(BOT_WATCHDOG_MS)
                val latest = _uiState.value.room ?: return@launch
                if (_uiState.value.isSoloMode &&
                    !latest.meta.isLocalPassAndPlay &&
                    latest.meta.status == SnakesRoomStatus.PLAYING &&
                    latest.game.turnUid == BOT_VIPER_UID &&
                    latest.game.phase == SnakesGamePhase.ROLLING &&
                    latest.game.lastRoll?.rollId == expectedRollId &&
                    botTurnJob?.isActive != true
                ) {
                    if (lastCompletedRollId != expectedRollId) {
                        onTurnAnimationFinished(expectedRollId)
                    } else {
                        scheduleBotTurnAfterBreathingGap(expectedTurnNumber = latest.game.turnNumber)
                    }
                }
            }
        }
    }

    fun onTurnAnimationStarted(rollId: String) {
        if (rollId.isNotBlank()) {
            pendingAnimationRollId = rollId
        }
    }

    /**
     * Called by [SnakesGameScreen] strictly AFTER Stage 4 of the current roll's animation
     * (dice tumble -> tile hops -> ladder/snake glide -> handoff hold) has finished.
     */
    fun onTurnAnimationFinished(animatedRollId: String) {
        if (pendingAnimationRollId == animatedRollId) {
            pendingAnimationRollId = null
        }
        if (animatedRollId.isNotBlank() && lastCompletedRollId == animatedRollId) return
        lastCompletedRollId = animatedRollId
        botWatchdogJob?.cancel()

        val state = _uiState.value
        val room = state.room ?: return
        if (room.meta.status != SnakesRoomStatus.PLAYING) return

        if (state.isSoloMode) {
            if (!room.meta.isLocalPassAndPlay && room.game.turnUid == BOT_VIPER_UID) {
                scheduleBotTurnAfterBreathingGap(expectedTurnNumber = room.game.turnNumber)
            }
        } else {
            maybeScheduleRapidOfflineAi(room)
        }
    }

    private fun pickCoordinatorUid(room: SnakesRoom): String? {
        val host = room.players[room.meta.hostUid]
        if (host != null && !host.isLeft && host.isOnline) return host.uid
        return room.activePlayers
            .filter { it.isOnline && !it.isBot }
            .minByOrNull { it.seat }
            ?.uid
    }

    /**
     * Rapid Offline AI Takeover for online Snakes & Ladders:
     * - Waits until the previous roll's animation settles (up to a 4,500ms fallback if UI is unmounted),
     *   then triggers 180ms after turn becomes active for an offline, non-left player.
     * - Strictly NEVER rolls for removed ("LEFT") or active online players.
     * - Aborts instantly if the offline player reconnects or is removed before the roll commits.
     */
    private fun maybeScheduleRapidOfflineAi(room: SnakesRoom) {
        if (_uiState.value.isSoloMode) return
        if (room.meta.status != SnakesRoomStatus.PLAYING || room.game.phase != SnakesGamePhase.ROLLING) {
            offlineAiJob?.cancel()
            return
        }
        val activePlayer = room.players[room.game.turnUid]
        if (activePlayer == null || activePlayer.isLeft || activePlayer.removedByHost || activePlayer.isOnline || activePlayer.isBot) {
            offlineAiJob?.cancel()
            return
        }
        if (pickCoordinatorUid(room) != currentUserId) {
            offlineAiJob?.cancel()
            return
        }

        val expectedTurnNumber = room.game.turnNumber
        val targetUid = activePlayer.uid
        val latestRollId = room.game.lastRoll?.rollId.orEmpty()
        val waitingForRollAnimation = latestRollId.isNotBlank() &&
            (lastCompletedRollId != latestRollId || pendingAnimationRollId == latestRollId)
        val initialDelayMs = if (waitingForRollAnimation) 4_800L else OFFLINE_TAKEOVER_MS

        offlineAiJob?.cancel()
        offlineAiJob = viewModelScope.launch {
            delay(initialDelayMs)
            executeCoordinatorTurnTakeover(
                expectedTurnNumber = expectedTurnNumber,
                targetUid = targetUid,
                requireOffline = true
            )
        }
    }

    private fun startCoordinatorWatchdog(roomCode: String) {
        watchdogJob?.cancel()
        watchdogJob = viewModelScope.launch {
            while (isActive) {
                delay(COORDINATOR_POLL_MS)
                val state = _uiState.value
                val room = state.room ?: continue
                if (state.isSoloMode || !room.meta.roomCode.equals(roomCode, ignoreCase = true)) continue
                if (room.meta.status != SnakesRoomStatus.PLAYING || room.game.phase != SnakesGamePhase.ROLLING) continue
                if (pickCoordinatorUid(room) != currentUserId) continue
                if (state.isSubmittingRoll) continue

                val turnNumber = room.game.turnNumber
                val nowMs = serverNowMs()
                if (trackedTurnNumberForStall != turnNumber) {
                    trackedTurnNumberForStall = turnNumber
                    trackedTurnLocalStartMs = if (room.game.turnStartedAt > 0L) room.game.turnStartedAt else nowMs
                }
                val turnStartedAt = if (room.game.turnStartedAt > 0L) room.game.turnStartedAt else trackedTurnLocalStartMs
                val elapsedMs = (nowMs - turnStartedAt).coerceAtLeast(0L)

                val activePlayer = room.players[room.game.turnUid] ?: continue
                if (activePlayer.isLeft || activePlayer.removedByHost || activePlayer.isBot) continue

                val latestRollId = room.game.lastRoll?.rollId.orEmpty()
                val waitingAnim = latestRollId.isNotBlank() &&
                    (lastCompletedRollId != latestRollId || pendingAnimationRollId == latestRollId) &&
                    elapsedMs < 5_200L
                if (waitingAnim) continue

                val shouldOfflineTakeover = !activePlayer.isOnline && elapsedMs >= OFFLINE_TAKEOVER_MS
                val shouldDeadManSwitch = activePlayer.isOnline && elapsedMs >= TURN_STALL_TIMEOUT_MS
                if ((shouldOfflineTakeover || shouldDeadManSwitch) && lastWatchdogAttemptTurn != turnNumber) {
                    lastWatchdogAttemptTurn = turnNumber
                    executeCoordinatorTurnTakeover(turnNumber, activePlayer.uid)
                }
            }
        }
    }

    private suspend fun executeCoordinatorTurnTakeover(
        expectedTurnNumber: Int,
        targetUid: String,
        requireOffline: Boolean = false
    ) {
        val latest = _uiState.value.room ?: return
        if (_uiState.value.isSoloMode) return
        if (latest.meta.status != SnakesRoomStatus.PLAYING || latest.game.phase != SnakesGamePhase.ROLLING) return
        if (latest.game.turnNumber != expectedTurnNumber || latest.game.turnUid != targetUid) return
        val latestTarget = latest.players[targetUid] ?: return
        if (latestTarget.isLeft || latestTarget.removedByHost || latestTarget.isBot) return
        if (requireOffline && latestTarget.isOnline) return
        if (pickCoordinatorUid(latest) != currentUserId) return

        val preset = SnakesBoardPresets.forGameMode(latest.meta.boardTheme, latest.meta.gameMode)
        val diceValue = SnakesLaddersDiceEngine.roll(
            roomKey = latest.meta.roomCode,
            rollerUid = targetUid,
            room = latest,
            preset = preset
        )
        repository.commitRoll(
            room = latest,
            rollerUid = targetUid,
            rollerUsername = latestTarget.username.ifBlank { latestTarget.bestName },
            diceValue = diceValue,
            preset = preset
        ).onFailure { err ->
            if (err !is NonRetryableRoomConflict) {
                lastWatchdogAttemptTurn = -1
            }
        }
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
            val preset = SnakesBoardPresets.forGameMode(latest.meta.boardTheme, latest.meta.gameMode)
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
            val human = room.players[currentUserId] ?: room.orderedPlayers.firstOrNull()
            if (room.meta.isLocalPassAndPlay) {
                startLocalPassAndPlay(
                    username = human?.username.orEmpty(),
                    displayName = human?.displayName.orEmpty(),
                    photoUrl = human?.photoUrl.orEmpty(),
                    maxPlayers = room.meta.maxPlayers
                )
            } else {
                startSoloVsBot(
                    username = human?.username.orEmpty(),
                    displayName = human?.displayName.orEmpty(),
                    photoUrl = human?.photoUrl.orEmpty()
                )
            }
        } else {
            startOnlineMatch(actorUsername)
        }
    }

    fun sendReaction(emoji: String) {
        val state = _uiState.value
        val room = state.room ?: return
        val nowMs = System.currentTimeMillis()
        if (state.isSoloMode) {
            val actorUid = if (room.meta.isLocalPassAndPlay) room.game.turnUid else currentUserId
            val updated = room.reactions.toMutableMap()
            updated[actorUid] = SnakesReaction(uid = actorUid, emoji = emoji, timestamp = nowMs)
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
            val actor = if (room.meta.isLocalPassAndPlay) room.players[room.game.turnUid] ?: me else me
            val msg = SnakesChatMessage(
                id = UUID.randomUUID().toString(),
                senderUid = actor?.uid ?: currentUserId,
                senderName = actor?.bestName ?: myName,
                seat = actor?.seat ?: mySeat,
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
        previousOnlineByUid = emptyMap()
        _uiState.value = SnakesUiState(
            activeRoomCode = normalized,
            isLoadingRoom = true,
            isSoloMode = false
        )
        serverOffsetJob = viewModelScope.launch {
            repository.observeServerTimeOffset().collect { offset ->
                serverTimeOffsetMs = offset
                _uiState.update { it.copy(serverTimeOffsetMs = offset) }
            }
        }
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
                        val me = room.players[currentUserId]
                        if (me != null && (me.isLeft || me.removedByHost)) {
                            com.example.data.VoiceCallManager.leaveChannel()
                            stopObservers()
                            _uiState.value = SnakesUiState(toastMessage = "You were removed by the room host")
                            return@collect
                        }

                        val currentRoom = _uiState.value.room
                        val isRematchReset = room.game.turnNumber == 0 &&
                            room.game.lastRoll == null &&
                            currentRoom?.meta?.status == SnakesRoomStatus.FINISHED &&
                            room.meta.status == SnakesRoomStatus.PLAYING
                        if (!isRematchReset && room.game.turnNumber < lastObservedTurnNumber) {
                            return@collect
                        }
                        if (room.game.turnNumber != lastObservedTurnNumber || isRematchReset) {
                            lastObservedTurnNumber = room.game.turnNumber
                            lastRollLockTurnNumber = null
                            if (isRematchReset) {
                                lastWatchdogAttemptTurn = -1
                                lastCompletedRollId = null
                                pendingAnimationRollId = null
                            }
                            trackedTurnNumberForStall = room.game.turnNumber
                            trackedTurnLocalStartMs = if (room.game.turnStartedAt > 0L) {
                                room.game.turnStartedAt
                            } else {
                                serverNowMs()
                            }
                        }

                        var rejoinToast: String? = null
                        if (room.meta.status == SnakesRoomStatus.PLAYING && previousOnlineByUid.isNotEmpty()) {
                            room.players.values.forEach { p ->
                                if (!p.isLeft && !p.isBot && previousOnlineByUid[p.uid] == false && p.isOnline) {
                                    rejoinToast = "${p.handle} is back!"
                                }
                            }
                        }
                        previousOnlineByUid = room.players.mapValues { it.value.isOnline }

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
                                toastMessage = rejoinToast ?: current.toastMessage,
                                unreadChatCount = if (current.isChatOpen) 0 else current.unreadChatCount + deltaUnread
                            )
                        }
                        maybeScheduleRapidOfflineAi(room)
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
        startCoordinatorWatchdog(normalized)
    }

    private fun stopObservers() {
        roomObserverJob?.cancel()
        roomObserverJob = null
        serverOffsetJob?.cancel()
        serverOffsetJob = null
        botTurnJob?.cancel()
        botTurnJob = null
        botWatchdogJob?.cancel()
        botWatchdogJob = null
        offlineAiJob?.cancel()
        offlineAiJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        lastCompletedRollId = null
        pendingAnimationRollId = null
        lastObservedTurnNumber = -1
        lastRollLockTurnNumber = null
        lastWatchdogAttemptTurn = -1
        trackedTurnNumberForStall = -1
        trackedTurnLocalStartMs = 0L
        previousOnlineByUid = emptyMap()
    }

    override fun onCleared() {
        stopObservers()
        super.onCleared()
    }
}
