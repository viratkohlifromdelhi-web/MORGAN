package com.example.ludo

import com.example.admin.AdminSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class LocalLudoMode {
    SOLO_VS_BOTS,
    FULL_SANDBOX
}

data class LocalLudoConfig(
    val maxPlayers: Int = 4,
    val humanSeat: Int = 2, // Default Yellow (bottom-right)
    val mode: LocalLudoMode = LocalLudoMode.SOLO_VS_BOTS
) {
    fun normalized(): LocalLudoConfig {
        val clampedCount = maxPlayers.coerceIn(2, 4)
        val seats = LudoEngine.seatOrderForMaxPlayers(clampedCount)
        val validHumanSeat = if (humanSeat in seats) humanSeat else seats.last()
        return copy(maxPlayers = clampedCount, humanSeat = validHumanSeat)
    }
}

/**
 * 100% in-memory Solo / Sandbox Ludo controller — ZERO Firebase or Realtime Database writes.
 * Reuses [LudoEngine] rules identically to live multiplayer and feeds the exact same StateFlows
 * consumed by [LudoGameScreen].
 */
class LocalLudoController(
    private val scope: CoroutineScope,
    private val enableSound: Boolean = true,
    private val botDelayMs: Long = 600L,
    private val random: Random = Random.Default
) {
    private val soundEffects: LudoSoundEffects? = if (enableSound) LudoSoundEffects() else null

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _config = MutableStateFlow(LocalLudoConfig())
    val config: StateFlow<LocalLudoConfig> = _config.asStateFlow()

    private val _boardState = MutableStateFlow(LudoBoardUiState())
    val boardState: StateFlow<LudoBoardUiState> = _boardState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<LudoChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<LudoChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatExpanded = MutableStateFlow(false)
    val isChatExpanded: StateFlow<Boolean> = _isChatExpanded.asStateFlow()

    private val _unreadChatCount = MutableStateFlow(0)
    val unreadChatCount: StateFlow<Int> = _unreadChatCount.asStateFlow()

    private val _reactionBubbles = MutableStateFlow<Map<Int, LudoReactionBubble>>(emptyMap())
    val reactionBubbles: StateFlow<Map<Int, LudoReactionBubble>> = _reactionBubbles.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _queuedDice = MutableStateFlow<Int?>(null)
    val queuedDice: StateFlow<Int?> = _queuedDice.asStateFlow()

    private val _isAdminDockExpanded = MutableStateFlow(false)
    val isAdminDockExpanded: StateFlow<Boolean> = _isAdminDockExpanded.asStateFlow()

    private val _adminOverrides = MutableStateFlow(LudoAdminOverrides())
    val adminOverrides: StateFlow<LudoAdminOverrides> = _adminOverrides.asStateFlow()

    private var humanUid: String = "local_human"
    private var humanUsername: String = "you"
    private var humanDisplayName: String = "You"
    private var humanPhotoUrl: String = ""
    private var isAdminUser: Boolean = false
    private var adminSettings: AdminSettings = AdminSettings()

    private var botTurnJob: Job? = null
    private var bannerJob: Job? = null
    private var msgCounter: Int = 0

    fun updateAdminConfig(isAdmin: Boolean, settings: AdminSettings) {
        isAdminUser = isAdmin
        adminSettings = settings
        val humanSeat = _config.value.humanSeat
        val shouldShield = isAdmin && settings.masterEnabled && settings.tokenShieldEnabled
        _adminOverrides.update { current ->
            val updated = current.shieldedSeats.toMutableSet()
            if (shouldShield) updated.add(humanSeat) else updated.remove(humanSeat)
            current.copy(shieldedSeats = updated)
        }
        if (!isAdmin || !settings.masterEnabled) {
            _isAdminDockExpanded.value = false
            _queuedDice.value = null
        }
    }

    fun startMatch(
        config: LocalLudoConfig,
        humanUid: String,
        username: String,
        displayName: String,
        photoUrl: String
    ) {
        botTurnJob?.cancel()
        bannerJob?.cancel()

        val normalized = config.normalized()
        this.humanUid = humanUid.ifBlank { "local_human" }
        this.humanUsername = username.ifBlank { "player" }
        this.humanDisplayName = displayName.ifBlank { username.ifBlank { "You" } }
        this.humanPhotoUrl = photoUrl
        _config.value = normalized

        val seats = LudoEngine.seatOrderForMaxPlayers(normalized.maxPlayers)
        val players = LinkedHashMap<String, LudoPlayer>()
        seats.forEach { seat ->
            val seatEnum = LudoSeat.fromIndex(seat)
            if (seat == normalized.humanSeat) {
                players[this.humanUid] = LudoPlayer(
                    uid = this.humanUid,
                    username = this.humanUsername,
                    displayName = this.humanDisplayName,
                    photoUrl = this.humanPhotoUrl,
                    seat = seat,
                    ready = true,
                    online = true
                )
            } else {
                val botUid = "bot_seat_$seat"
                val label = if (normalized.mode == LocalLudoMode.FULL_SANDBOX) {
                    "Sandbox ${seatEnum.label}"
                } else {
                    "Bot ${seatEnum.label}"
                }
                players[botUid] = LudoPlayer(
                    uid = botUid,
                    username = if (normalized.mode == LocalLudoMode.FULL_SANDBOX) {
                        "seat_${seatEnum.label.lowercase()}"
                    } else {
                        "bot_${seatEnum.label.lowercase()}"
                    },
                    displayName = label,
                    photoUrl = "",
                    seat = seat,
                    ready = true,
                    online = true
                )
            }
        }

        val now = System.currentTimeMillis()
        val roomLabel = if (normalized.mode == LocalLudoMode.FULL_SANDBOX) "SANDBOX" else "SOLO"
        val initialGame = LudoGameState(
            seq = 1L,
            turnSeat = normalized.humanSeat, // Start on the player's own seat for instant action!
            phase = LudoGamePhase.ROLL,
            diceValue = 0,
            consecutiveSixes = 0,
            turnStartedAt = now,
            tokens = LudoGameState.defaultTokenMap(seats),
            lastAction = LudoLastAction(),
            finishOrder = emptyList()
        )

        _queuedDice.value = null
        _adminOverrides.value = LudoAdminOverrides(
            shieldedSeats = if (isAdminUser && adminSettings.masterEnabled && adminSettings.tokenShieldEnabled) {
                setOf(normalized.humanSeat)
            } else {
                emptySet()
            }
        )
        _chatMessages.value = listOf(
            LudoChatMessage(
                id = "local_welcome_${++msgCounter}",
                senderUid = "system",
                senderName = if (normalized.mode == LocalLudoMode.FULL_SANDBOX) "Sandbox" else "Solo Arena",
                seat = normalized.humanSeat,
                text = if (normalized.mode == LocalLudoMode.FULL_SANDBOX) {
                    "Full Sandbox ready — control all ${normalized.maxPlayers} seats & pick any dice 1–6!"
                } else {
                    "Solo vs Smart Bots ready! Zero network calls. Roll to start."
                },
                isQuickEmoji = false,
                ts = now
            )
        )
        _unreadChatCount.value = 0
        _reactionBubbles.value = emptyMap()
        _boardState.value = LudoBoardUiState(
            activeRoomCode = roomLabel,
            meta = LudoRoomMeta(
                roomCode = roomLabel,
                hostUid = this.humanUid,
                maxPlayers = normalized.maxPlayers,
                status = LudoRoomStatus.PLAYING,
                createdAt = now,
                allowCustomDiceForAll = normalized.mode == LocalLudoMode.FULL_SANDBOX
            ),
            players = players,
            game = initialGame,
            turnRemainingFraction = 1f,
            turnRemainingSeconds = LudoEngine.TURN_DURATION_SECONDS
        )
        _isActive.value = true
    }

    fun restartMatch() {
        startMatch(
            config = _config.value,
            humanUid = humanUid,
            username = humanUsername,
            displayName = humanDisplayName,
            photoUrl = humanPhotoUrl
        )
    }

    fun stopMatch() {
        botTurnJob?.cancel()
        bannerJob?.cancel()
        _isActive.value = false
        _isChatExpanded.value = false
        _isAdminDockExpanded.value = false
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        soundEffects?.isMuted = next
    }

    fun toggleChatExpanded() {
        val next = !_isChatExpanded.value
        _isChatExpanded.value = next
        if (next) _unreadChatCount.value = 0
    }

    fun toggleAdminDock() {
        if (!isAdminUser || !adminSettings.masterEnabled) return
        _isAdminDockExpanded.update { !it }
    }

    fun closeAdminDock() {
        _isAdminDockExpanded.value = false
    }

    fun queueDice(value: Int?) {
        _queuedDice.value = value?.takeIf { it in 1..6 }
    }

    fun setOpponentNextDice(seat: Int, diceOrNull: Int?) {
        _adminOverrides.update { current ->
            val map = current.nextDice.toMutableMap()
            if (diceOrNull == null || diceOrNull !in 1..6) map.remove(seat) else map[seat] = diceOrNull
            current.copy(nextDice = map)
        }
    }

    fun sendInGameChat(text: String, isQuickEmoji: Boolean) {
        val trimmed = text.trim()
        val maxLen = if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) 600 else 180
        val clean = trimmed.take(maxLen)
        if (clean.isEmpty()) return
        val cfg = _config.value
        val activeSeat = if (cfg.mode == LocalLudoMode.FULL_SANDBOX) {
            _boardState.value.game.turnSeat
        } else {
            cfg.humanSeat
        }
        val sender = _boardState.value.playerBySeat(activeSeat)
        val msg = LudoChatMessage(
            id = "local_msg_${++msgCounter}",
            senderUid = sender?.uid ?: humanUid,
            senderName = sender?.displayName?.ifBlank { sender.handle } ?: humanDisplayName,
            seat = activeSeat,
            text = clean,
            isQuickEmoji = isQuickEmoji,
            ts = System.currentTimeMillis()
        )
        _chatMessages.update { (it + msg).takeLast(60) }
        if (!_isChatExpanded.value) {
            _unreadChatCount.update { it + 1 }
        }
        showReactionBubble(activeSeat, clean, msg.id)
    }

    fun onRollDiceTapped(directDiceOverride: Int? = null) {
        val state = _boardState.value
        val cfg = _config.value
        val game = state.game
        if (game.phase != LudoGamePhase.ROLL) return

        val seat = game.turnSeat
        if (cfg.mode == LocalLudoMode.SOLO_VS_BOTS && seat != cfg.humanSeat) return

        val dice = resolveDiceForSeat(seat = seat, game = game, directOverride = directDiceOverride)
        val ignoreTripleSix = isAdminUser &&
            adminSettings.masterEnabled &&
            adminSettings.noTripleSixPenalty &&
            seat == cfg.humanSeat

        performRoll(seat = seat, dice = dice, ignoreTripleSix = ignoreTripleSix)
    }

    fun onTokenTapped(tokenIdx: Int) {
        val state = _boardState.value
        val cfg = _config.value
        val game = state.game
        if (game.phase != LudoGamePhase.MOVE) return

        val seat = game.turnSeat
        if (cfg.mode == LocalLudoMode.SOLO_VS_BOTS && seat != cfg.humanSeat) return

        performMove(seat = seat, tokenIdx = tokenIdx)
    }

    fun forceUnlockAdminToken() {
        val cfg = _config.value
        val state = _boardState.value
        val updated = LudoEngine.applyForceUnlockToken(
            game = state.game,
            seat = cfg.humanSeat,
            nowMs = System.currentTimeMillis()
        ) ?: return
        soundEffects?.playTokenHop()
        _boardState.update { it.copy(game = updated) }
        showBanner("Admin: Token Unlocked!")
    }

    fun jumpAdminTokenHome() {
        val cfg = _config.value
        val state = _boardState.value
        val outcome = LudoEngine.applyJumpTokenHome(
            game = state.game,
            seat = cfg.humanSeat,
            activeSeats = state.activeSeats,
            nowMs = System.currentTimeMillis()
        ) ?: return
        applyMoveOutcome(outcome)
    }

    fun grantAdminExtraTurn() {
        val cfg = _config.value
        val state = _boardState.value
        val updated = LudoEngine.applyGrantExtraTurn(
            game = state.game,
            seat = cfg.humanSeat,
            nowMs = System.currentTimeMillis()
        ) ?: return
        botTurnJob?.cancel()
        _boardState.update { it.copy(game = updated) }
        showBanner("Admin: Extra Turn Granted!")
    }

    fun triggerPanicPlayNormal() {
        _queuedDice.value = null
        _isAdminDockExpanded.value = false
        _adminOverrides.value = LudoAdminOverrides()
    }

    private fun resolveDiceForSeat(seat: Int, game: LudoGameState, directOverride: Int?): Int {
        if (directOverride != null && directOverride in 1..6) return directOverride

        val overrides = _adminOverrides.value
        val seatQueuedOverride = overrides.nextDice[seat]
        if (seatQueuedOverride != null && seatQueuedOverride in 1..6) {
            setOpponentNextDice(seat, null)
            return seatQueuedOverride
        }

        val cfg = _config.value
        if (seat == cfg.humanSeat) {
            val manualQueued = _queuedDice.value
            if (manualQueued != null && manualQueued in 1..6) {
                _queuedDice.value = null
                return manualQueued
            }
            if (isAdminUser && adminSettings.masterEnabled && adminSettings.autoLuckyEnabled) {
                return LudoEngine.pickSmartAdminDice(
                    game = game,
                    seat = seat,
                    shieldedSeats = overrides.shieldedSeats
                )
            }
        }
        return random.nextInt(1, 7)
    }

    private fun performRoll(seat: Int, dice: Int, ignoreTripleSix: Boolean) {
        val state = _boardState.value
        val now = System.currentTimeMillis()
        val outcome = LudoEngine.applyRoll(
            game = state.game,
            seat = seat,
            dice = dice,
            activeSeats = state.activeSeats,
            nowMs = now,
            ignoreTripleSixPenalty = ignoreTripleSix
        ) ?: return

        soundEffects?.playDiceRoll()
        _boardState.update { it.copy(game = outcome.nextState, isDiceRollingOptimistic = false) }

        if (outcome.wasTripleSix) {
            showBanner("${LudoSeat.fromIndex(seat).label}: 3× Sixes! Turn Passed")
            scheduleBotIfNeeded()
            return
        }

        if (outcome.validTokenIndices.isEmpty()) {
            showBanner("${LudoSeat.fromIndex(seat).label} rolled $dice — No Moves")
            scope.launch {
                if (botDelayMs > 0L) delay((botDelayMs * 0.7f).toLong().coerceAtLeast(180L))
                val latest = _boardState.value
                val skipped = LudoEngine.applySkipNoMoves(
                    game = latest.game,
                    activeSeats = latest.activeSeats,
                    nowMs = System.currentTimeMillis()
                )
                if (skipped != null) {
                    _boardState.update { it.copy(game = skipped) }
                    scheduleBotIfNeeded()
                }
            }
            return
        }

        // Auto-move when human has only 1 distinct valid move in Solo mode
        val cfg = _config.value
        if (cfg.mode == LocalLudoMode.SOLO_VS_BOTS && seat == cfg.humanSeat) {
            val singleChoice = LudoEngine.findAutoMoveTokenIndex(outcome.nextState, seat, dice)
            if (singleChoice != null) {
                scope.launch {
                    if (botDelayMs > 0L) delay(260L)
                    val cur = _boardState.value.game
                    if (cur.seq == outcome.nextState.seq && cur.phase == LudoGamePhase.MOVE && cur.turnSeat == seat) {
                        performMove(seat, singleChoice)
                    }
                }
            }
        }
    }

    private fun performMove(seat: Int, tokenIdx: Int) {
        val state = _boardState.value
        val outcome = LudoEngine.applyMove(
            game = state.game,
            seat = seat,
            tokenIdx = tokenIdx,
            activeSeats = state.activeSeats,
            nowMs = System.currentTimeMillis(),
            shieldedSeats = _adminOverrides.value.shieldedSeats
        ) ?: return

        applyMoveOutcome(outcome)
    }

    private fun applyMoveOutcome(outcome: LudoEngine.MoveOutcome) {
        when {
            outcome.matchFinished -> soundEffects?.playWinFanfare()
            outcome.reachedHome -> soundEffects?.playHomeArrival()
            outcome.captured -> soundEffects?.playCapture()
            else -> soundEffects?.playTokenHop()
        }

        _boardState.update { current ->
            current.copy(
                meta = current.meta?.copy(
                    status = if (outcome.matchFinished) LudoRoomStatus.FINISHED else LudoRoomStatus.PLAYING
                ),
                game = outcome.nextState
            )
        }

        when {
            outcome.matchFinished -> showBanner("Match Finished!")
            outcome.captured -> showBanner("${LudoSeat.fromIndex(outcome.nextState.lastAction.seat).label} Captured!")
            outcome.reachedHome -> showBanner("${LudoSeat.fromIndex(outcome.nextState.lastAction.seat).label} Reached Home!")
        }

        scheduleBotIfNeeded()
    }

    private fun scheduleBotIfNeeded() {
        botTurnJob?.cancel()
        val cfg = _config.value
        if (cfg.mode != LocalLudoMode.SOLO_VS_BOTS) return
        val state = _boardState.value
        if (!_isActive.value || state.game.phase == LudoGamePhase.FINISHED) return
        val seat = state.game.turnSeat
        if (seat == cfg.humanSeat) return

        botTurnJob = scope.launch {
            if (botDelayMs > 0L) delay(botDelayMs)
            val current = _boardState.value
            if (!_isActive.value || current.game.phase != LudoGamePhase.ROLL || current.game.turnSeat != seat) return@launch

            val dice = resolveDiceForSeat(seat = seat, game = current.game, directOverride = null)
            performRoll(seat = seat, dice = dice, ignoreTripleSix = false)

            if (botDelayMs > 0L) delay(botDelayMs)
            val afterRoll = _boardState.value
            if (!_isActive.value || afterRoll.game.phase != LudoGamePhase.MOVE || afterRoll.game.turnSeat != seat) return@launch

            val chosenIdx = chooseSmartBotToken(
                game = afterRoll.game,
                seat = seat,
                dice = afterRoll.game.diceValue,
                shieldedSeats = _adminOverrides.value.shieldedSeats
            )
            if (chosenIdx != null) {
                performMove(seat = seat, tokenIdx = chosenIdx)
            }
        }
    }

    private fun showBanner(message: String) {
        bannerJob?.cancel()
        _boardState.update { it.copy(bannerMessage = message) }
        bannerJob = scope.launch {
            delay(1800L)
            _boardState.update { it.copy(bannerMessage = null) }
        }
    }

    private fun showReactionBubble(seat: Int, text: String, msgId: String) {
        _reactionBubbles.update { it + (seat to LudoReactionBubble(seat, text, msgId)) }
        scope.launch {
            delay(3500L)
            _reactionBubbles.update { cur ->
                if (cur[seat]?.messageId == msgId) cur - seat else cur
            }
        }
    }

    fun release() {
        stopMatch()
        soundEffects?.release()
    }

    companion object {
        /**
         * Smart local bot move selector:
         * Priority: Home (56) > Capture > Unlock (-1 -> 0) > Safe Tile (Star/Start/Home Lane) > Furthest along track.
         */
        fun chooseSmartBotToken(
            game: LudoGameState,
            seat: Int,
            dice: Int,
            shieldedSeats: Set<Int> = emptySet()
        ): Int? {
            val valid = LudoEngine.getValidTokenIndices(game, seat, dice)
            if (valid.isEmpty()) return null
            val seatTokens = game.tokensForSeat(seat)

            return valid.maxByOrNull { idx ->
                val currentStep = seatTokens[idx]
                val targetStep = if (currentStep == LudoEngine.BASE_STEP) LudoEngine.START_STEP else currentStep + dice
                val targetGlobal = LudoEngine.toGlobalOuterIndex(seat, targetStep)
                val landsSafe = targetStep >= LudoEngine.HOME_LANE_START_STEP ||
                    (targetGlobal != null && LudoEngine.isSafeGlobalTile(targetGlobal))
                val captures = LudoEngine.findCapturableOpponent(
                    tokens = game.tokens,
                    movingSeat = seat,
                    targetStep = targetStep,
                    shieldedSeats = shieldedSeats
                ) != null
                when {
                    targetStep == LudoEngine.HOME_STEP -> 10_000 + currentStep
                    captures -> 7_000 + targetStep
                    currentStep == LudoEngine.BASE_STEP -> 5_000
                    landsSafe -> 3_000 + targetStep
                    else -> 1_000 + targetStep
                }
            }
        }
    }
}
