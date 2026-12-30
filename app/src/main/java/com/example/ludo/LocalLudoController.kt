package com.example.ludo

import android.os.SystemClock
import android.util.Log
import com.example.BuildConfig
import com.example.admin.AdminSettings
import com.example.data.FeedbackManager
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
    PASS_AND_PLAY,
    FULL_SANDBOX
}

data class LocalLudoConfig(
    val maxPlayers: Int = 4,
    val humanSeat: Int = 2, // Default Yellow (bottom-right)
    val mode: LocalLudoMode = LocalLudoMode.SOLO_VS_BOTS,
    val gameMode: LudoGameMode = LudoGameMode.CLASSIC,
    val rules: LudoRulesConfig = LudoRulesConfig.CLASSIC
) {
    fun normalized(): LocalLudoConfig {
        val clampedCount = maxPlayers.coerceIn(2, 6)
        val seats = LudoEngine.seatOrderForMaxPlayers(clampedCount)
        val validHumanSeat = if (humanSeat in seats) humanSeat else seats.last()
        val normRules = rules.normalized(clampedCount)
        return copy(
            maxPlayers = clampedCount,
            humanSeat = validHumanSeat,
            gameMode = normRules.legacyGameMode,
            rules = normRules
        )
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

    private val _isMuted = MutableStateFlow(!enableSound || !FeedbackManager.soundEnabled.value)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _queuedDice = MutableStateFlow<Int?>(null)
    val queuedDice: StateFlow<Int?> = _queuedDice.asStateFlow()

    private val _isAdminDockExpanded = MutableStateFlow(false)
    val isAdminDockExpanded: StateFlow<Boolean> = _isAdminDockExpanded.asStateFlow()

    private val _adminOverrides = MutableStateFlow(LudoAdminOverrides())
    val adminOverrides: StateFlow<LudoAdminOverrides> = _adminOverrides.asStateFlow()

    private val _activeSoundboardEvent = MutableStateFlow<LudoSoundboardEvent?>(null)
    val activeSoundboardEvent: StateFlow<LudoSoundboardEvent?> = _activeSoundboardEvent.asStateFlow()

    private var humanUid: String = "local_human"
    private var humanUsername: String = "you"
    private var humanDisplayName: String = "You"
    private var humanPhotoUrl: String = ""
    private var isAdminUser: Boolean = false
    private var adminSettings: AdminSettings = AdminSettings()

    private var botTurnJob: Job? = null
    private var rollJob: Job? = null
    private var autoActionJob: Job? = null
    private var bannerJob: Job? = null
    private var moveSafetyJob: Job? = null
    private var soundboardPillJob: Job? = null
    private var lastSoundboardSentAtMs: Long = 0L
    private var lastHandledTurnActionKey: String? = null
    private var estimatedAnimEndAtMs: Long = 0L
    private var msgCounter: Int = 0

    fun triggerSoundboardSting(sting: LudoSoundboardSting) {
        val now = (System.nanoTime() / 1_000_000L)
        if (now - lastSoundboardSentAtMs < 1_200L) return
        lastSoundboardSentAtMs = now
        val handle = humanUsername.ifBlank { humanDisplayName.ifBlank { "You" } }
        val event = LudoSoundboardEvent(
            id = "local_${now}_${sting.key}",
            uid = humanUid,
            username = handle,
            stingKey = sting.key,
            timestamp = System.currentTimeMillis()
        )
        val visibleMs = (sting.durationMs + 350L).coerceIn(1_650L, 3_400L)
        FeedbackManager.playSoundboardSting(sting.key) {
            _activeSoundboardEvent.value = event
            soundboardPillJob?.cancel()
            soundboardPillJob = scope.launch {
                delay(visibleMs)
                if (_activeSoundboardEvent.value?.id == event.id) {
                    _activeSoundboardEvent.value = null
                }
            }
        }
    }

    private fun buildTurnActionKey(game: LudoGameState, seat: Int): String =
        "${game.seq}_${game.diceValue}_$seat"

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
        rollJob?.cancel()
        autoActionJob?.cancel()
        bannerJob?.cancel()
        moveSafetyJob?.cancel()
        moveSafetyJob = null
        estimatedAnimEndAtMs = 0L
        lastHandledTurnActionKey = null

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
                val label = when (normalized.mode) {
                    LocalLudoMode.FULL_SANDBOX -> "Sandbox ${seatEnum.label}"
                    LocalLudoMode.PASS_AND_PLAY -> "Player ${seats.indexOf(seat) + 1}"
                    LocalLudoMode.SOLO_VS_BOTS -> "Bot ${seatEnum.label}"
                }
                players[botUid] = LudoPlayer(
                    uid = if (normalized.mode == LocalLudoMode.PASS_AND_PLAY) "local_p${seats.indexOf(seat) + 1}" else botUid,
                    username = when (normalized.mode) {
                        LocalLudoMode.FULL_SANDBOX -> "seat_${seatEnum.label.lowercase()}"
                        LocalLudoMode.PASS_AND_PLAY -> "player_${seats.indexOf(seat) + 1}"
                        LocalLudoMode.SOLO_VS_BOTS -> "bot_${seatEnum.label.lowercase()}"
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
        val roomLabel = when (normalized.mode) {
            LocalLudoMode.FULL_SANDBOX -> "SANDBOX"
            LocalLudoMode.PASS_AND_PLAY -> "LOCAL"
            LocalLudoMode.SOLO_VS_BOTS -> "SOLO"
        }
        val roomSeed = java.security.SecureRandom().nextLong().let { if (it == 0L) 1L else it }
        val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(seats.size)
        val initialGame = LudoGameState(
            seq = 1L,
            matchId = "${roomLabel}_$now",
            turnSeat = normalized.humanSeat, // Start on the player's own seat for instant action!
            phase = LudoGamePhase.ROLL,
            diceValue = 0,
            consecutiveSixes = 0,
            turnStartedAt = now,
            turnExpiresAt = now + dynamicTurnMs,
            tokens = LudoGameState.initialTokenMap(seats, normalized.gameMode, rules = normalized.rules),
            lastAction = LudoLastAction(),
            finishOrder = emptyList(),
            winners = emptyList(),
            captures = emptyMap(),
            sixes = emptyMap(),
            pity = emptyMap(),
            roomSeed = roomSeed,
            roundNumber = 1,
            hotTileGlobalIdx = -1,
            hotTileExpiresRound = ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS,
            turnDurationMs = dynamicTurnMs
        )

        _queuedDice.value = null
        _adminOverrides.value = LudoAdminOverrides(
            shieldedSeats = if (isAdminUser && adminSettings.masterEnabled && adminSettings.tokenShieldEnabled && normalized.mode != LocalLudoMode.PASS_AND_PLAY) {
                setOf(normalized.humanSeat)
            } else {
                emptySet()
            }
        )
        _chatMessages.value = listOf(
            LudoChatMessage(
                id = "local_welcome_${++msgCounter}",
                senderUid = "system",
                senderName = when (normalized.mode) {
                    LocalLudoMode.FULL_SANDBOX -> "Sandbox"
                    LocalLudoMode.PASS_AND_PLAY -> "Local Table"
                    LocalLudoMode.SOLO_VS_BOTS -> "Solo Arena"
                },
                seat = normalized.humanSeat,
                text = when (normalized.mode) {
                    LocalLudoMode.FULL_SANDBOX -> "Full Sandbox ready — control all ${normalized.maxPlayers} seats & pick any dice 1–6!"
                    LocalLudoMode.PASS_AND_PLAY -> "Pass & Play (${normalized.maxPlayers}P • ${normalized.rules.summaryBadges().take(3).joinToString(" · ")}) ready!"
                    LocalLudoMode.SOLO_VS_BOTS -> "Solo vs Bots (${normalized.rules.summaryBadges().take(3).joinToString(" · ")}) ready! Roll to start."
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
                allowCustomDiceForAll = normalized.mode == LocalLudoMode.FULL_SANDBOX,
                mode = normalized.gameMode,
                rules = normalized.rules,
                roomSeed = roomSeed
            ),
            players = players,
            game = initialGame,
            turnRemainingFraction = 1f,
            turnRemainingSeconds = (dynamicTurnMs / 1000L).toInt()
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
        rollJob?.cancel()
        autoActionJob?.cancel()
        bannerJob?.cancel()
        moveSafetyJob?.cancel()
        moveSafetyJob = null
        lastHandledTurnActionKey = null
        estimatedAnimEndAtMs = 0L
        _isActive.value = false
        _isChatExpanded.value = false
        _isAdminDockExpanded.value = false
    }

    fun toggleMute() {
        val enabled = FeedbackManager.toggleSound()
        _isMuted.value = !enabled
        if (enabled) {
            FeedbackManager.playUiSelect()
        }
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

    fun sendInGameChat(
        text: String,
        isQuickEmoji: Boolean,
        replyToSender: String = "",
        replyToPreview: String = ""
    ) {
        val trimmed = text.trim()
        val isStickerOrMedia = trimmed.startsWith("https://") ||
            trimmed.startsWith("http://") ||
            trimmed.startsWith("sticker://")
        val maxLen = if (isStickerOrMedia) 600 else 180
        val clean = trimmed.take(maxLen)
        if (clean.isEmpty()) return
        val cfg = _config.value
        val activeSeat = if (cfg.mode != LocalLudoMode.SOLO_VS_BOTS) {
            _boardState.value.game.turnSeat
        } else {
            cfg.humanSeat
        }
        val sender = _boardState.value.playerBySeat(activeSeat)
        val senderUid = sender?.uid ?: humanUid
        val senderName = sender?.displayName?.ifBlank { sender.handle } ?: humanDisplayName
        val msgType = if (isStickerOrMedia) "sticker" else "text"
        val msg = LudoChatMessage(
            id = "local_msg_${++msgCounter}",
            senderUid = senderUid,
            senderName = senderName,
            seat = activeSeat,
            text = clean,
            isQuickEmoji = isQuickEmoji && !isStickerOrMedia,
            type = msgType,
            stickerUrl = if (isStickerOrMedia) clean else "",
            mediaUrl = if (isStickerOrMedia) clean else "",
            replyToSender = replyToSender.trim().take(36),
            replyToPreview = replyToPreview.trim().take(80),
            ts = System.currentTimeMillis()
        )
        _chatMessages.update { (it + msg).takeLast(60) }
        if (!_isChatExpanded.value) {
            _unreadChatCount.update { it + 1 }
        }
        val durationMs = when {
            isStickerOrMedia -> 5_500L
            isQuickEmoji -> 2_200L
            else -> 6_000L
        }
        showReactionBubble(
            seat = activeSeat,
            text = clean,
            msgId = msg.id,
            senderUid = senderUid,
            senderName = senderName,
            type = msgType,
            stickerUrl = if (isStickerOrMedia) clean else "",
            mediaUrl = if (isStickerOrMedia) clean else "",
            durationMs = durationMs
        )
    }

    fun sendBoardReaction(text: String) {
        val clean = text.trim().take(40)
        if (clean.isEmpty()) return
        val cfg = _config.value
        val activeSeat = if (cfg.mode != LocalLudoMode.SOLO_VS_BOTS) {
            _boardState.value.game.turnSeat
        } else {
            cfg.humanSeat
        }
        val sender = _boardState.value.playerBySeat(activeSeat)
        val reactionId = "local_react_${++msgCounter}"
        if (enableSound) FeedbackManager.playEmojiPop()
        showReactionBubble(
            seat = activeSeat,
            text = clean,
            msgId = reactionId,
            senderUid = sender?.uid ?: humanUid,
            senderName = sender?.displayName?.ifBlank { sender.handle } ?: humanDisplayName,
            durationMs = 2_200L
        )
    }

    fun onRollDiceTapped(directDiceOverride: Int? = null) {
        val state = _boardState.value
        val cfg = _config.value
        val game = state.game
        if (game.phase != LudoGamePhase.ROLL) return
        if (state.isDiceRollingOptimistic || state.isAnimatingOrSubmitting) return

        val seat = game.turnSeat
        if (cfg.mode == LocalLudoMode.SOLO_VS_BOTS && seat != cfg.humanSeat) return

        val (dice, nextRngState, flavorTag) = resolveDiceForSeat(seat = seat, game = game, directOverride = directDiceOverride)
        val ignoreTripleSix = isAdminUser &&
            adminSettings.masterEnabled &&
            adminSettings.noTripleSixPenalty &&
            seat == cfg.humanSeat

        commitRollImmediate(
            seat = seat,
            dice = dice,
            ignoreTripleSix = ignoreTripleSix,
            nextRngState = nextRngState,
            flavorTag = flavorTag
        )
    }

    private fun setMoveSubmittingLocked(locked: Boolean, tokenId: Int? = null) {
        moveSafetyJob?.cancel()
        moveSafetyJob = null
        _boardState.update {
            it.copy(
                isSubmitting = locked,
                isSubmittingMove = locked,
                pendingMoveTokenId = if (locked) tokenId else null,
                isAnimatingOrSubmitting = locked
            )
        }
        if (locked) {
            moveSafetyJob = scope.launch {
                delay(MOVE_SUBMIT_SAFETY_TIMEOUT_MS)
                val cur = _boardState.value
                if (cur.isSubmittingMove || cur.pendingMoveTokenId != null) {
                    lastHandledTurnActionKey = null
                    _boardState.update {
                        it.copy(
                            isSubmitting = false,
                            isSubmittingMove = false,
                            pendingMoveTokenId = null,
                            isAnimatingOrSubmitting = false
                        )
                    }
                }
            }
        }
    }

    fun onTokenTapped(tokenIdx: Int) {
        val state = _boardState.value
        val cfg = _config.value
        val game = state.game
        if (state.isSubmittingMove) {
            if (BuildConfig.DEBUG) {
                runCatching {
                    Log.d("MorganLudoAudit", "local.onTokenTapped tokenId=$tokenIdx ignored reason=isSubmittingMove")
                }
            }
            return
        }

        val seat = game.turnSeat
        if (cfg.mode == LocalLudoMode.SOLO_VS_BOTS && seat != cfg.humanSeat) {
            if (enableSound) FeedbackManager.playInvalidAction()
            showBanner("Not your turn yet", kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }
        if (game.phase != LudoGamePhase.MOVE) {
            if (enableSound) FeedbackManager.playInvalidAction()
            showBanner("Roll the dice first!", kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }

        val isSix = state.isSixPlayerBoard
        val rules = state.meta?.effectiveRules ?: cfg.rules
        val homeStep = LudoEngine.homeStep(isSix)
        val controlSeat = LudoEngine.effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSix)
        val seatTokens = game.tokensForSeat(controlSeat)
        val pos = seatTokens.getOrElse(tokenIdx) { LudoEngine.BASE_STEP }
        val valid = LudoEngine.getValidTokenIndices(game, seat, game.diceValue, isSix, rules)
        if (tokenIdx !in valid) {
            if (enableSound) FeedbackManager.playInvalidAction()
            val exitHint = if (rules.exitOnOneOrSix) "Need 1 or 6 to unlock this piece" else "Need a 6 to unlock this piece"
            val reason = when {
                pos == LudoEngine.BASE_STEP && !LudoEngine.isExitRoll(game.diceValue, rules.exitOnOneOrSix) -> exitHint
                pos == homeStep -> "This piece is already Home!"
                pos + game.diceValue > homeStep -> "Need exact ${homeStep - pos} to enter Home"
                rules.safeBlocks == SafeBlockMode.BLOCKADE -> "Blocked by opponent shield wall!"
                else -> "Piece #${tokenIdx + 1} can't move with ${game.diceValue}"
            }
            showBanner(reason, kind = LudoBannerKind.ERROR, durationMs = 2_200L)
            return
        }

        val key = buildTurnActionKey(game, seat)
        if (lastHandledTurnActionKey == key) return
        lastHandledTurnActionKey = key
        autoActionJob?.cancel()

        setMoveSubmittingLocked(locked = true, tokenId = tokenIdx)
        val moved = try {
            performMove(seat = seat, tokenIdx = tokenIdx)
        } finally {
            setMoveSubmittingLocked(locked = false)
        }
        if (!moved) {
            lastHandledTurnActionKey = null
        }
        if (BuildConfig.DEBUG) {
            runCatching {
                Log.d("MorganLudoAudit", "local.onTokenTapped tokenId=$tokenIdx movableCount=${valid.size} dispatched=$moved")
            }
        }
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
            nowMs = System.currentTimeMillis(),
            tokensToWin = cfg.rules.tokensPerPlayer,
            isSixPlayer = state.isSixPlayerBoard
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

    fun activateReadyCard() {
        val state = _boardState.value
        val cfg = _config.value
        val game = state.game
        val rules = state.meta?.effectiveRules ?: cfg.rules
        if (rules.ruleset != ArenaRuleset.DYNAMIC_ARENA || !rules.momentumCardsEnabled) return
        val seat = game.turnSeat
        if (cfg.mode == LocalLudoMode.SOLO_VS_BOTS && seat != cfg.humanSeat) return
        val uid = state.playerBySeat(seat)?.uid ?: return
        val card = LudoTacticalCard.fromWire(game.readyCard[uid]) ?: return
        val isSix = state.isSixPlayerBoard
        if (LudoEngine.isInEndgame(game.tokens, seat, isSix)) {
            showBanner("Cards locked in endgame", kind = LudoBannerKind.ERROR, durationMs = 1_400L)
            return
        }
        when (card) {
            LudoTacticalCard.TWIN_DICE -> {
                if (game.phase != LudoGamePhase.ROLL || game.usedCardThisTurn || game.pendingTwinDice.isNotEmpty()) return
                val bag = PlayerDiceBag(
                    remaining = game.rngState.bags[uid].orEmpty(),
                    recentRolls = game.rngState.recentRolls[uid].orEmpty().takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
                )
                val forcedSix = if (rules.tripleSixRule == TripleSixRule.BANNED && game.consecutiveSixes >= 2) 6 else null
                val (pair, nextBag) = LudoDiceRng.drawTwinDicePair(bag, inEndgame = false, forcedBlockedFace = forcedSix)
                val offered = listOf(pair.first, pair.second)
                val nextPowers = (game.powersUsed[uid] ?: 0) + 1
                val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
                _boardState.update { cur ->
                    cur.copy(
                        game = cur.game.copy(
                            seq = nextSeq,
                            actionSeq = nextSeq,
                            pendingTwinDice = offered,
                            twinDiceActive = true,
                            usedCardThisTurn = true,
                            readyCard = cur.game.readyCard - uid,
                            powersUsed = cur.game.powersUsed + (uid to nextPowers),
                            matchStats = cur.game.matchStats.copy(powersUsed = cur.game.matchStats.powersUsed + (uid to nextPowers)),
                            rngState = cur.game.rngState.copy(bags = cur.game.rngState.bags + (uid to nextBag.remaining)),
                            dramaBanner = "TWIN DICE! 🎲",
                            dramaBannerSeq = cur.game.dramaBannerSeq + 1L
                        )
                    )
                }
                showBanner("TWIN DICE! 🎲", kind = LudoBannerKind.EVENT, durationMs = 1_300L)
            }
            LudoTacticalCard.REVENGE_DEPLOY -> {
                if (game.phase != LudoGamePhase.ROLL || game.usedCardThisTurn) return
                val seatTokens = game.tokensForSeat(seat)
                val yardIdx = seatTokens.indexOfFirst { it == LudoEngine.BASE_STEP }
                if (yardIdx < 0) return
                val updatedList = seatTokens.toMutableList().apply { set(yardIdx, LudoEngine.START_STEP) }
                val nextPowers = (game.powersUsed[uid] ?: 0) + 1
                val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
                _boardState.update { cur ->
                    cur.copy(
                        game = cur.game.copy(
                            seq = nextSeq,
                            actionSeq = nextSeq,
                            tokens = cur.game.tokens + (seat to updatedList),
                            usedCardThisTurn = true,
                            readyCard = cur.game.readyCard - uid,
                            powersUsed = cur.game.powersUsed + (uid to nextPowers),
                            matchStats = cur.game.matchStats.copy(powersUsed = cur.game.matchStats.powersUsed + (uid to nextPowers)),
                            dramaBanner = "REVENGE DEPLOY! 🚀",
                            dramaBannerSeq = cur.game.dramaBannerSeq + 1L
                        )
                    )
                }
                soundEffects?.playTokenHop()
                showBanner("REVENGE DEPLOY! 🚀", kind = LudoBannerKind.HOME, durationMs = 1_300L)
            }
            LudoTacticalCard.TACTICAL_NUDGE -> {
                showBanner("Tap -1 or +1 after rolling", kind = LudoBannerKind.EVENT, durationMs = 1_200L)
            }
        }
    }

    fun chooseTwinDie(die: Int) {
        val state = _boardState.value
        val cfg = _config.value
        val game = state.game
        val rules = state.meta?.effectiveRules ?: cfg.rules
        val seat = game.turnSeat
        if (game.phase != LudoGamePhase.ROLL || die !in game.pendingTwinDice) return
        if (cfg.mode == LocalLudoMode.SOLO_VS_BOTS && seat != cfg.humanSeat) return
        val isSix = state.isSixPlayerBoard
        val goal = LudoEngine.homeStep(isSix)
        val seatTokens = game.tokensForSeat(seat)
        val valid = LudoEngine.getValidTokenIndices(game, seat, die, isSix, rules)
        if (valid.isNotEmpty() && valid.all { !LudoDiceRng.canUseTwinDiceForFinish(seatTokens[it], die, goal) }) {
            showBanner("Twin Dice cannot finish", kind = LudoBannerKind.ERROR, durationMs = 1_300L)
            return
        }
        val uid = state.playerBySeat(seat)?.uid ?: "seat_$seat"
        val nextBag = PlayerDiceBag(
            remaining = game.rngState.bags[uid].orEmpty(),
            recentRolls = (game.rngState.recentRolls[uid].orEmpty() + die).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
        )
        val nextRng = LudoDiceRng.updateRngStateAfterDraw(game.rngState, uid, die, nextBag)
        commitRollImmediate(seat = seat, dice = die, ignoreTripleSix = false, nextRngState = nextRng, flavorTag = "TWIN")
    }

    fun applyNudge(delta: Int) {
        val state = _boardState.value
        val cfg = _config.value
        val game = state.game
        val rules = state.meta?.effectiveRules ?: cfg.rules
        val seat = game.turnSeat
        if (cfg.mode == LocalLudoMode.SOLO_VS_BOTS && seat != cfg.humanSeat) return
        if (rules.ruleset != ArenaRuleset.DYNAMIC_ARENA || !rules.momentumCardsEnabled) return
        if (game.phase != LudoGamePhase.MOVE || game.nudgeAppliedThisTurn) return
        val uid = state.playerBySeat(seat)?.uid ?: return
        if (game.readyCard[uid] != LudoTacticalCard.TACTICAL_NUDGE.wire) return
        val isSix = state.isSixPlayerBoard
        val goal = LudoEngine.homeStep(isSix)
        if (LudoEngine.isInEndgame(game.tokens, seat, isSix)) return
        val adjusted = game.diceValue + delta
        val seatTokens = game.tokensForSeat(seat)
        val validNonFinish = seatTokens.indices.filter { idx ->
            val from = seatTokens[idx]
            LudoDiceRng.validateTacticalNudgeTarget(from, game.diceValue, delta, goal) != null &&
                LudoEngine.canTokenMove(from, adjusted, isSix, rules.exitOnOneOrSix)
        }
        if (validNonFinish.isEmpty() || seatTokens.any { it != LudoEngine.BASE_STEP && it + adjusted == goal }) {
            showBanner("Can't nudge onto Home", kind = LudoBannerKind.ERROR, durationMs = 1_300L)
            return
        }
        autoActionJob?.cancel()
        val nextPowers = (game.powersUsed[uid] ?: 0) + 1
        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        val banner = if (delta > 0) "NUDGE +1! ⚡" else "NUDGE -1! ⚡"
        _boardState.update { cur ->
            cur.copy(
                game = cur.game.copy(
                    seq = nextSeq,
                    actionSeq = nextSeq,
                    diceValue = adjusted,
                    nudgeAppliedThisTurn = true,
                    usedCardThisTurn = true,
                    readyCard = cur.game.readyCard - uid,
                    powersUsed = cur.game.powersUsed + (uid to nextPowers),
                    matchStats = cur.game.matchStats.copy(powersUsed = cur.game.matchStats.powersUsed + (uid to nextPowers)),
                    dramaBanner = banner,
                    dramaBannerSeq = cur.game.dramaBannerSeq + 1L
                )
            )
        }
        showBanner(banner, kind = LudoBannerKind.EVENT, durationMs = 1_300L)
    }

    private fun resolveDiceForSeat(
        seat: Int,
        game: LudoGameState,
        directOverride: Int?
    ): Triple<Int, LudoRngState?, String> {
        if (directOverride != null && directOverride in 1..6) return Triple(directOverride, null, "")

        val overrides = _adminOverrides.value
        val seatQueuedOverride = overrides.nextDice[seat]
        if (seatQueuedOverride != null && seatQueuedOverride in 1..6) {
            setOpponentNextDice(seat, null)
            return Triple(seatQueuedOverride, null, "")
        }

        val cfg = _config.value
        if (seat == cfg.humanSeat) {
            val manualQueued = _queuedDice.value
            if (manualQueued != null && manualQueued in 1..6) {
                _queuedDice.value = null
                return Triple(manualQueued, null, "")
            }
            if (isAdminUser && adminSettings.masterEnabled && adminSettings.autoLuckyEnabled) {
                val smart = LudoEngine.pickSmartAdminDice(
                    game = game,
                    seat = seat,
                    shieldedSeats = overrides.shieldedSeats,
                    isSixPlayer = _boardState.value.isSixPlayerBoard
                )
                return Triple(smart, null, "")
            }
        }
        val state = _boardState.value
        val isSix = state.isSixPlayerBoard
        val goal = LudoEngine.homeStep(isSix)
        val pityKey = state.playerBySeat(seat)?.uid ?: "seat_$seat"
        val rules = state.meta?.effectiveRules ?: cfg.rules
        val forcedBlockedSix = if (rules.tripleSixRule == TripleSixRule.BANNED && game.consecutiveSixes >= 2) 6 else null
        return if (rules.ruleset == ArenaRuleset.DYNAMIC_ARENA) {
            val bag = PlayerDiceBag(
                remaining = game.rngState.bags[pityKey].orEmpty(),
                recentRolls = game.rngState.recentRolls[pityKey].orEmpty().takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)
            )
            val seatTokens = game.tokensForSeat(seat)
            val (rolled, nextBag, _) = LudoDiceRng.drawDynamicArenaRoll(
                bag = bag,
                activeOrFinishedCount = seatTokens.count { it >= LudoEngine.START_STEP },
                unlockedNotFinishedCount = seatTokens.count { it in LudoEngine.START_STEP until goal },
                playerRollsSoFar = game.rngState.playerRollCount[pityKey] ?: 0,
                consecutiveNonSixTurns = game.consecutiveNonSixTurns[pityKey] ?: 0,
                inEndgame = LudoEngine.isInEndgame(game.tokens, seat, isSix),
                ruleset = rules.ruleset,
                forcedBlockedFace = forcedBlockedSix
            )
            val updated = LudoDiceRng.updateRngStateAfterDraw(game.rngState, pityKey, rolled, nextBag)
            Triple(rolled, updated, if (rolled == 6) "SIX" else "")
        } else {
            val (rolled, nextRng) = LudoDiceRng.rollForRules(
                rngState = game.rngState,
                key = pityKey,
                rules = rules,
                forcedBlockedFace = forcedBlockedSix
            )
            Triple(rolled, nextRng, if (rolled == 6) "SIX" else "")
        }
    }

    private fun commitRollImmediate(
        seat: Int,
        dice: Int,
        ignoreTripleSix: Boolean,
        nextRngState: LudoRngState? = null,
        flavorTag: String = ""
    ) {
        val state = _boardState.value
        val isSix = state.isSixPlayerBoard
        val goal = LudoEngine.homeStep(isSix)
        val rules = state.meta?.effectiveRules ?: _config.value.rules
        val now = System.currentTimeMillis()
        val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(state.activeSeats.size)
        val outcome = LudoEngine.applyRoll(
            game = state.game,
            seat = seat,
            dice = dice,
            activeSeats = state.activeSeats,
            nowMs = now,
            ignoreTripleSixPenalty = ignoreTripleSix,
            isSixPlayer = isSix,
            rules = rules,
            turnDurationMs = dynamicTurnMs
        ) ?: return

        val seatToUid = state.activeSeats.associateWith { s -> state.playerBySeat(s)?.uid ?: "seat_$s" }
        val pityKey = state.playerBySeat(seat)?.uid ?: "seat_$seat"
        val prevPity = state.game.pity[pityKey] ?: 0
        val prevRecent = state.game.recentRolls[pityKey].orEmpty()
        val baseRng = nextRngState ?: state.game.rngState.copy(
            recentRolls = state.game.rngState.recentRolls + (pityKey to (state.game.rngState.recentRolls[pityKey].orEmpty() + dice).takeLast(LudoDiceRng.RECENT_HISTORY_LIMIT)),
            rollsSinceSix = state.game.rngState.rollsSinceSix + (pityKey to if (dice == 6) 0 else ((state.game.rngState.rollsSinceSix[pityKey] ?: prevPity) + 1))
        )
        val (updatedRng, updatedStats) = LudoUniversalFairnessGuard.updateAfterRoll(
            preRollGame = state.game,
            postRollState = outcome.nextState,
            rngState = baseRng,
            seat = seat,
            uid = pityKey,
            dice = dice,
            wasTripleSixBurn = outcome.wasTripleSix,
            validTokenIndices = outcome.validTokenIndices,
            seatToUid = seatToUid,
            isSixPlayer = isSix
        )
        val nextRollId = state.game.lastRoll.rollId + 1L
        val nextLastRoll = LudoLastRoll(
            rollId = nextRollId,
            rollerUid = pityKey,
            value = dice,
            timestamp = now,
            isTripleSixBurn = outcome.wasTripleSix,
            flavorTag = if (outcome.wasTripleSix) "TRIPLE_SIX" else flavorTag.ifBlank { if (dice == 6) "SIX" else "" }
        )
        val nextRollHistory = (state.game.rollHistory + LudoRollLogEntry(
            rollId = nextRollId,
            seat = seat,
            uid = pityKey,
            value = dice,
            ts = now
        )).takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE)
        val nextNonSix = if (dice == 6) 0 else ((state.game.consecutiveNonSixTurns[pityKey] ?: 0) + 1)
        val seatInEndgame = LudoEngine.isInEndgame(state.game.tokens, seat, isSix)
        val preLeader = LudoEngine.leaderSeatByProgress(state.game.tokens, state.activeSeats, isSix)
        val isTrailing = preLeader != null && preLeader != seat
        var rollDrama = when {
            dice == 6 && state.game.consecutiveSixes == 1 -> "DOUBLE 6! 🔥"
            state.game.tokensForSeat(seat).any { it == goal - 1 } -> "NEED EXACT 1!"
            else -> ""
        }
        var nextGame = outcome.nextState.copy(
            lastRoll = nextLastRoll,
            rngState = updatedRng,
            matchStats = updatedStats,
            pity = state.game.pity + (pityKey to LudoMathEngine.nextPityCount(prevPity, dice)),
            recentRolls = state.game.recentRolls + (pityKey to LudoMathEngine.nextRecentRolls(prevRecent, dice)),
            rollHistory = nextRollHistory,
            consecutiveNonSixTurns = state.game.consecutiveNonSixTurns + (pityKey to nextNonSix),
            pendingTwinDice = emptyList()
        )
        if (rules.ruleset == ArenaRuleset.DYNAMIC_ARENA && rules.momentumCardsEnabled && !seatInEndgame && (dice in 1..2 || isTrailing)) {
            val gain = momentumGainLudo(rolledLow = dice in 1..2, isTrailing = isTrailing, inEndgame = false)
            val (afterMom, dealt) = LudoEngine.applyMomentumAndCard(nextGame, pityKey, seat, gain, isSix, rules)
            nextGame = afterMom
            if (dealt != null && isTrailing && rollDrama.isBlank()) rollDrama = "COMEBACK SURGE ⚡"
        }
        if (rollDrama.isNotBlank()) {
            nextGame = nextGame.copy(dramaBanner = rollDrama, dramaBannerSeq = state.game.dramaBannerSeq + 1L)
            showBanner(rollDrama, kind = LudoBannerKind.EVENT, durationMs = 1_300L)
        }

        _boardState.update {
            it.copy(
                game = nextGame,
                isSubmitting = false,
                isDiceRollingOptimistic = false,
                isAnimatingOrSubmitting = false
            )
        }

        if (outcome.wasTripleSix) {
            val rollerName = state.playerBySeat(seat)?.let { it.displayName.ifBlank { it.handle } }
                ?: LudoSeat.fromIndex(seat).label
            showBanner("3 SIXES! $rollerName forfeited turn", kind = LudoBannerKind.ERROR, durationMs = 1_400L)
            scheduleBotIfNeeded()
            return
        }

        val holdsNudge = rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
            rules.momentumCardsEnabled &&
            !nextGame.nudgeAppliedThisTurn &&
            !seatInEndgame &&
            nextGame.readyCard[pityKey] == LudoTacticalCard.TACTICAL_NUDGE.wire
        if (outcome.validTokenIndices.isEmpty()) {
            if (holdsNudge && (_config.value.mode != LocalLudoMode.SOLO_VS_BOTS || seat == _config.value.humanSeat)) {
                return
            }
            val turnKey = buildTurnActionKey(nextGame, seat)
            autoActionJob?.cancel()
            autoActionJob = scope.launch {
                if (botDelayMs > 0L) delay(380L)
                val latest = _boardState.value
                if (latest.game.seq != nextGame.seq || lastHandledTurnActionKey == turnKey) return@launch
                lastHandledTurnActionKey = turnKey
                var skipped = LudoEngine.applySkipNoMoves(
                    game = latest.game,
                    activeSeats = latest.activeSeats,
                    nowMs = System.currentTimeMillis(),
                    isSixPlayer = latest.isSixPlayerBoard,
                    rules = latest.meta?.effectiveRules ?: _config.value.rules,
                    turnDurationMs = dynamicTurnMs
                )
                if (skipped != null) {
                    if (rules.ruleset == ArenaRuleset.DYNAMIC_ARENA && rules.momentumCardsEnabled) {
                        val (afterMom, dealt) = LudoEngine.applyMomentumAndCard(
                            game = skipped,
                            uid = pityKey,
                            seat = seat,
                            gain = LudoEngine.computeMomentumForNoMove(seatInEndgame),
                            isSixPlayer = latest.isSixPlayerBoard,
                            rules = rules
                        )
                        skipped = afterMom
                        if (dealt != null) {
                            skipped = skipped.copy(dramaBanner = "COMEBACK SURGE ⚡", dramaBannerSeq = skipped.dramaBannerSeq + 1L)
                        }
                    }
                    _boardState.update { it.copy(game = skipped!!) }
                    scheduleBotIfNeeded()
                }
            }
            return
        }

        // Brisk 240ms auto-move for single legal choice (skipped when holding TACTICAL_NUDGE or Twin Dice active)
        val isHumanTurn = _config.value.mode != LocalLudoMode.SOLO_VS_BOTS || seat == _config.value.humanSeat
        val isManualSandbox = _config.value.mode == LocalLudoMode.FULL_SANDBOX
        val autoIdx = LudoEngine.findAutoMoveTokenIndex(nextGame, seat, dice, isSix, rules)
        if (isHumanTurn &&
            !isManualSandbox &&
            rules.autoMoveSingleLegal &&
            !holdsNudge &&
            nextGame.pendingTwinDice.isEmpty() &&
            !nextGame.nudgeAppliedThisTurn &&
            autoIdx != null
        ) {
            val turnKey = buildTurnActionKey(nextGame, seat)
            autoActionJob?.cancel()
            autoActionJob = scope.launch {
                if (botDelayMs > 0L) delay(240L)
                val latest = _boardState.value
                if (latest.game.seq != nextGame.seq || lastHandledTurnActionKey == turnKey) return@launch
                lastHandledTurnActionKey = turnKey
                performMove(seat = seat, tokenIdx = autoIdx)
            }
        }
    }

    private fun performMove(seat: Int, tokenIdx: Int): Boolean {
        val state = _boardState.value
        val isSix = state.isSixPlayerBoard
        val rules = state.meta?.effectiveRules ?: _config.value.rules
        val dynamicTurnMs = LudoEngine.computeDynamicTurnMs(state.activeSeats.size)
        val outcome = LudoEngine.applyMove(
            game = state.game,
            seat = seat,
            tokenIdx = tokenIdx,
            activeSeats = state.activeSeats,
            nowMs = System.currentTimeMillis(),
            shieldedSeats = _adminOverrides.value.shieldedSeats,
            tokensToWin = rules.tokensPerPlayer,
            isSixPlayer = isSix,
            rules = rules,
            turnDurationMs = dynamicTurnMs
        ) ?: return false

        val moveAct = outcome.nextState.lastAction
        val moverUid = state.playerBySeat(seat)?.uid ?: "seat_$seat"
        val fromGlobal = LudoEngine.toGlobalOuterIndex(seat, moveAct.fromStep, isSix)
        val landedGlobal = LudoEngine.toGlobalOuterIndex(seat, moveAct.toStep, isSix)
        val safeIndices = LudoEngine.safeGlobalIndices(isSix)
        val landedSafe = landedGlobal != null && landedGlobal in safeIndices
        val victimUid = if (moveAct.capturedSeat in 0..5) {
            state.playerBySeat(moveAct.capturedSeat)?.uid ?: "seat_${moveAct.capturedSeat}"
        } else null
        val victimOldStep = if (moveAct.capturedSeat in 0..5 && moveAct.capturedTokenIdx in 0..3) {
            state.game.tokensForSeat(moveAct.capturedSeat).getOrElse(moveAct.capturedTokenIdx) { -1 }
        } else -1
        val updatedRng = LudoDiceEngineRouter.onMoveResolved(
            rngState = state.game.rngState,
            uid = moverUid,
            captured = outcome.captured,
            landedSafeStar = landedSafe,
            reachedHome = outcome.reachedHome,
            unlockedTokenIdx = if (moveAct.fromStep == LudoEngine.BASE_STEP && moveAct.toStep == LudoEngine.START_STEP) tokenIdx else null,
            victimUid = victimUid,
            victimOldStep = victimOldStep,
            movedOffSafeStar = fromGlobal != null && fromGlobal in safeIndices && !landedSafe
        )
        val seatToUid = state.activeSeats.associateWith { s -> state.playerBySeat(s)?.uid ?: "seat_$s" }
        val updatedStats = LudoUniversalFairnessGuard.updateAfterMove(
            prevStats = state.game.matchStats,
            postMoveState = outcome.nextState,
            moverUid = moverUid,
            victimUid = victimUid,
            captured = outcome.captured,
            landedSafeStar = landedSafe,
            totalMatchRolls = updatedRng.totalMatchRolls,
            seatToUid = seatToUid,
            isSixPlayer = isSix
        )
        val twisted = LudoEngine.enrichMoveOutcomeWithArenaTwists(
            preGame = state.game,
            outcome = outcome.copy(nextState = outcome.nextState.copy(matchStats = updatedStats)),
            moverSeat = seat,
            moverUid = moverUid,
            victimUid = victimUid,
            activeSeats = state.activeSeats,
            isSixPlayer = isSix,
            rules = rules
        )
        applyMoveOutcome(
            outcome.copy(
                nextState = twisted.copy(
                    lastRoll = state.game.lastRoll,
                    rngState = updatedRng
                )
            )
        )
        return true
    }

    private fun applyMoveOutcome(outcome: LudoEngine.MoveOutcome) {
        val landedAction = outcome.nextState.lastAction
        val isSix = _boardState.value.isSixPlayerBoard
        val isUnlock = landedAction.fromStep == LudoEngine.BASE_STEP && landedAction.toStep == LudoEngine.START_STEP
        val hops = if (isUnlock) 1 else (landedAction.toStep - landedAction.fromStep).coerceAtLeast(1)
        val moveAnimMs = (if (isUnlock) 340L else hops * 320L) +
            (if (outcome.captured) 640L else 0L) + 250L
        estimatedAnimEndAtMs = (System.nanoTime() / 1_000_000L) + moveAnimMs

        val playersSnapshot = _boardState.value.players
        val resolvedWinners = outcome.nextState.finishOrder.mapNotNull { s ->
            playersSnapshot.values.firstOrNull { it.seat == s }?.uid
        }
        val nextGameWithWinners = outcome.nextState.copy(winners = resolvedWinners)

        _boardState.update { current ->
            current.copy(
                meta = current.meta?.copy(
                    status = if (outcome.matchFinished) LudoRoomStatus.FINISHED else LudoRoomStatus.PLAYING
                ),
                game = nextGameWithWinners
            )
        }

        val landedGlobal = LudoEngine.toGlobalOuterIndex(landedAction.seat, landedAction.toStep, isSix)
        val moverName = _boardState.value.playerBySeat(landedAction.seat)?.let {
            it.displayName.ifBlank { it.handle }
        } ?: LudoSeat.fromIndex(landedAction.seat).label
        val drama = outcome.nextState.dramaBanner
        when {
            outcome.seatFinishedNow && nextGameWithWinners.finishOrder.firstOrNull() == landedAction.seat -> {
                showBanner("🏆 $moverName TOPPED THE GAME!", kind = LudoBannerKind.HOME, durationMs = 2_400L)
            }
            outcome.matchFinished -> showBanner("Match Finished! 🏆", kind = LudoBannerKind.HOME, durationMs = 2_400L)
            drama.isNotBlank() && outcome.nextState.dramaBannerSeq > 0L && outcome.captured -> {
                showBanner(drama, kind = LudoBannerKind.CAPTURE, durationMs = 1_300L)
            }
            outcome.captured -> {
                val victimName = if (landedAction.capturedSeat in 0..5) {
                    _boardState.value.playerBySeat(landedAction.capturedSeat)?.let {
                        it.displayName.ifBlank { it.handle }
                    } ?: LudoSeat.fromIndex(landedAction.capturedSeat).label
                } else {
                    null
                }
                val cutMsg = if (victimName != null) {
                    "💥 $moverName cut $victimName! +1 Roll"
                } else {
                    "💥 $moverName KNOCKOUT! +1 Roll"
                }
                showBanner(cutMsg, kind = LudoBannerKind.CAPTURE, durationMs = 1_800L)
            }
            outcome.reachedHome -> showBanner("✨ $moverName reached Home! +1 Roll", kind = LudoBannerKind.HOME, durationMs = 1_500L)
            drama.isNotBlank() && outcome.nextState.dramaBannerSeq > 0L -> {
                showBanner(drama, kind = LudoBannerKind.EVENT, durationMs = 1_300L)
            }
            landedGlobal != null && landedGlobal in LudoEngine.starGlobalIndices(isSix) -> {
                showBanner("⭐ SAFE STAR", kind = LudoBannerKind.EVENT, durationMs = 1_300L)
            }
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
            if (botDelayMs > 0L) {
                val animRemaining = (estimatedAnimEndAtMs - (System.nanoTime() / 1_000_000L)).coerceAtLeast(0L)
                delay(maxOf(botDelayMs, animRemaining))
            }
            val current = _boardState.value
            if (!_isActive.value || current.game.phase != LudoGamePhase.ROLL || current.game.turnSeat != seat) return@launch
            val rules = current.meta?.effectiveRules ?: cfg.rules
            val botUid = current.playerBySeat(seat)?.uid ?: "seat_$seat"
            // Smart Solo Bot tactical card activation outside endgame
            if (rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
                rules.momentumCardsEnabled &&
                !LudoEngine.isInEndgame(current.game.tokens, seat, current.isSixPlayerBoard)
            ) {
                val ready = LudoTacticalCard.fromWire(current.game.readyCard[botUid])
                if (ready == LudoTacticalCard.REVENGE_DEPLOY && current.game.tokensForSeat(seat).any { it == LudoEngine.BASE_STEP }) {
                    val idx = current.game.tokensForSeat(seat).indexOfFirst { it == LudoEngine.BASE_STEP }
                    val updated = current.game.tokensForSeat(seat).toMutableList().apply { set(idx, LudoEngine.START_STEP) }
                    _boardState.update { c ->
                        c.copy(game = c.game.copy(tokens = c.game.tokens + (seat to updated), readyCard = c.game.readyCard - botUid, usedCardThisTurn = true, dramaBanner = "REVENGE DEPLOY! 🚀", dramaBannerSeq = c.game.dramaBannerSeq + 1L))
                    }
                }
            }

            val latestPreRoll = _boardState.value
            val (dice, nextRngState, flavorTag) = resolveDiceForSeat(seat = seat, game = latestPreRoll.game, directOverride = null)
            commitRollImmediate(
                seat = seat,
                dice = dice,
                ignoreTripleSix = false,
                nextRngState = nextRngState,
                flavorTag = flavorTag
            )

            // Wait 950ms so 460ms bot dice tumble + ~490ms result pause completes before bot hops
            if (botDelayMs > 0L) delay(950L)
            val afterRoll = _boardState.value
            if (!_isActive.value || afterRoll.game.phase != LudoGamePhase.MOVE || afterRoll.game.turnSeat != seat) return@launch
            val validIndices = LudoEngine.getValidTokenIndices(
                game = afterRoll.game,
                seat = seat,
                dice = afterRoll.game.diceValue,
                isSixPlayer = afterRoll.isSixPlayerBoard,
                rules = rules
            )
            if (validIndices.isEmpty()) {
                return@launch
            }

            val chosenIdx = chooseSmartBotToken(
                game = afterRoll.game,
                seat = seat,
                dice = afterRoll.game.diceValue,
                shieldedSeats = _adminOverrides.value.shieldedSeats,
                isSixPlayer = afterRoll.isSixPlayerBoard
            )?.takeIf { it in validIndices } ?: validIndices.first()
            performMove(seat = seat, tokenIdx = chosenIdx)
        }
    }

    private fun showBanner(
        message: String,
        kind: LudoBannerKind = LudoBannerKind.EVENT,
        durationMs: Long = if (kind == LudoBannerKind.ERROR) 2_200L else 1_800L
    ) {
        bannerJob?.cancel()
        _boardState.update { it.copy(bannerMessage = message, bannerKind = kind) }
        bannerJob = scope.launch {
            delay(durationMs)
            _boardState.update { it.copy(bannerMessage = null, bannerKind = LudoBannerKind.EVENT) }
        }
    }

    private val reactionDismissJobs = mutableMapOf<Int, Job>()

    private fun showReactionBubble(
        seat: Int,
        text: String,
        msgId: String,
        senderUid: String = "",
        senderName: String = "",
        type: String = "text",
        stickerUrl: String = "",
        mediaUrl: String = "",
        durationMs: Long = 6_000L
    ) {
        val bubble = LudoReactionBubble(
            seat = seat,
            text = text,
            messageId = msgId,
            senderUid = senderUid,
            senderName = senderName,
            type = type,
            stickerUrl = stickerUrl,
            mediaUrl = mediaUrl
        )
        _reactionBubbles.update { it + (seat to bubble) }
        reactionDismissJobs[seat]?.cancel()
        reactionDismissJobs[seat] = scope.launch {
            delay(durationMs)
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
        private const val MOVE_SUBMIT_SAFETY_TIMEOUT_MS = 2_500L

        /**
         * Smart local bot move selector powered by PBRS + exact binomial threat probability.
         */
        fun chooseSmartBotToken(
            game: LudoGameState,
            seat: Int,
            dice: Int,
            shieldedSeats: Set<Int> = emptySet(),
            isSixPlayer: Boolean = false
        ): Int? = LudoMathEngine.chooseBestMove(
            game = game,
            seat = seat,
            dice = dice,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer
        )
    }
}
