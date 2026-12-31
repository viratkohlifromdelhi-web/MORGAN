package com.example.ludo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

/**
 * Pure JVM offline / vs-Bots Ludo controller for instant desktop play without needing Firebase.
 * Uses the exact same LudoEngine, LudoDiceRng, LudoMathEngine, and LudoRulesConfig as online rooms.
 */
class LocalLudoGameController(
    private val random: SecureRandom = SecureRandom()
) {
    private val _snapshot = MutableStateFlow<LudoRoomSnapshot?>(null)
    val snapshot: StateFlow<LudoRoomSnapshot?> = _snapshot.asStateFlow()

    val localUid: String = "local_player"

    @Volatile
    var isPassAndPlay: Boolean = false
        private set

    fun activeHumanUid(): String {
        val snap = _snapshot.value ?: return localUid
        if (!isPassAndPlay) return localUid
        return snap.playerBySeat(snap.game.turnSeat)?.uid ?: localUid
    }

    fun startOfflineMatch(
        playerCount: Int,
        rules: LudoRulesConfig,
        playerName: String = "You",
        passAndPlay: Boolean = false
    ): LudoRoomSnapshot {
        isPassAndPlay = passAndPlay
        val safeCount = playerCount.coerceIn(2, 6)
        val normalizedRules = rules.normalized(safeCount)
        val seats = LudoEngine.seatOrderForMaxPlayers(safeCount)
        val now = System.currentTimeMillis()
        val roomSeed = random.nextLong()
        val players = LinkedHashMap<String, LudoPlayer>()
        seats.forEachIndexed { idx, seat ->
            val seatLabel = LudoSeat.fromIndex(seat).label
            val uid = when {
                passAndPlay -> if (idx == 0) localUid else "local_seat_$seat"
                idx == 0 -> localUid
                else -> "bot_$seat"
            }
            val label = when {
                passAndPlay && idx == 0 -> playerName.ifBlank { seatLabel }
                passAndPlay -> "$seatLabel (P${idx + 1})"
                idx == 0 -> playerName.ifBlank { "You" }
                else -> "Bot $seatLabel"
            }
            players[uid] = LudoPlayer(
                uid = uid,
                username = if (idx == 0) "you" else if (passAndPlay) "p${idx + 1}" else "bot_${seatLabel.lowercase()}",
                displayName = label,
                seat = seat,
                ready = true,
                online = true,
                isOnline = true,
                lastSeen = now,
                status = "ACTIVE",
                joinedAt = now + idx
            )
        }
        val startingSeat = seats.first()
        val startUid = players.values.first { it.seat == startingSeat }.uid
        val snap = LudoRoomSnapshot(
            meta = LudoRoomMeta(
                roomCode = "SOLO",
                hostUid = localUid,
                maxPlayers = safeCount,
                status = LudoRoomStatus.PLAYING,
                createdAt = now,
                lastActivityAt = now,
                mode = normalizedRules.legacyGameMode,
                turnOrder = players.values.map { it.uid },
                rules = normalizedRules,
                roomSeed = roomSeed
            ),
            players = players,
            game = LudoGameState(
                seq = 1L,
                actionSeq = 1L,
                matchId = "offline_$now",
                turnSeat = startingSeat,
                currentTurnUid = startUid,
                phase = LudoGamePhase.ROLL,
                turnStartedAt = now,
                turnExpiresAt = now + LudoEngine.TURN_DURATION_MS,
                turnDurationMs = LudoEngine.TURN_DURATION_MS,
                tokens = LudoGameState.initialTokenMap(seats, normalizedRules.legacyGameMode, normalizedRules),
                roomSeed = roomSeed,
                hotTileGlobalIdx = -1,
                hotTileExpiresRound = 0
            )
        )
        _snapshot.value = snap
        return snap
    }

    fun isBotTurn(): Boolean {
        if (isPassAndPlay) return false
        val snap = _snapshot.value ?: return false
        if (snap.meta.status != LudoRoomStatus.PLAYING || snap.game.phase == LudoGamePhase.FINISHED) return false
        val player = snap.playerBySeat(snap.game.turnSeat) ?: return false
        return player.uid.startsWith("bot_")
    }

    fun rollDice(): LudoEngine.RollOutcome? {
        val snap = _snapshot.value ?: return null
        if (snap.game.phase != LudoGamePhase.ROLL) return null
        val seat = snap.game.turnSeat
        val activeSeats = snap.activeSeats
        val rules = snap.meta.effectiveRules
        val isSix = snap.isSixPlayerBoard
        val roller = snap.playerBySeat(seat) ?: return null
        val now = System.currentTimeMillis()
        val forcedBlock = if (snap.game.consecutiveSixes >= 2 && rules.tripleSixRule == TripleSixRule.BANNED) 6 else null
        val (rolled, nextRng) = LudoDiceRng.rollForRules(
            rngState = snap.game.rngState,
            key = roller.uid,
            rules = rules,
            forcedBlockedFace = forcedBlock,
            random = random
        )
        val outcome = LudoEngine.applyRoll(
            game = snap.game.copy(rngState = nextRng),
            seat = seat,
            dice = rolled,
            activeSeats = activeSeats,
            nowMs = now,
            isSixPlayer = isSix,
            rules = rules,
            excludedSeats = snap.leftSeats,
            turnDurationMs = LudoEngine.TURN_DURATION_MS
        ) ?: return null

        val nextTurnUid = snap.playerBySeat(outcome.nextState.turnSeat)?.uid.orEmpty()
        val historyEntry = LudoRollLogEntry(
            rollId = outcome.nextState.seq,
            seat = seat,
            uid = roller.uid,
            value = rolled,
            ts = now
        )
        val updatedGame = outcome.nextState.copy(
            currentTurnUid = nextTurnUid,
            lastRoll = LudoLastRoll(
                rollId = outcome.nextState.seq,
                rollerUid = roller.uid,
                value = rolled,
                timestamp = now,
                isTripleSixBurn = outcome.wasTripleSix
            ),
            rollHistory = (snap.game.rollHistory + historyEntry).takeLast(LudoRollLogEntry.MAX_HISTORY_SIZE)
        )
        _snapshot.value = snap.copy(
            meta = snap.meta.copy(lastActivityAt = now),
            game = updatedGame
        )
        return outcome.copy(nextState = updatedGame)
    }

    fun skipNoMoves(): Boolean {
        val snap = _snapshot.value ?: return false
        val now = System.currentTimeMillis()
        val next = LudoEngine.applySkipNoMoves(
            game = snap.game,
            activeSeats = snap.activeSeats,
            nowMs = now,
            isSixPlayer = snap.isSixPlayerBoard,
            rules = snap.meta.effectiveRules,
            excludedSeats = snap.leftSeats
        ) ?: return false
        val nextTurnUid = snap.playerBySeat(next.turnSeat)?.uid.orEmpty()
        _snapshot.value = snap.copy(
            meta = snap.meta.copy(lastActivityAt = now),
            game = next.copy(currentTurnUid = nextTurnUid)
        )
        return true
    }

    fun moveToken(tokenIdx: Int): LudoEngine.MoveOutcome? {
        val snap = _snapshot.value ?: return null
        if (snap.game.phase != LudoGamePhase.MOVE) return null
        val seat = snap.game.turnSeat
        val activeSeats = snap.activeSeats
        val rules = snap.meta.effectiveRules
        val isSix = snap.isSixPlayerBoard
        val now = System.currentTimeMillis()
        val outcome = LudoEngine.applyMove(
            game = snap.game,
            seat = seat,
            tokenIdx = tokenIdx,
            activeSeats = activeSeats,
            nowMs = now,
            tokensToWin = rules.tokensPerPlayer,
            isSixPlayer = isSix,
            excludedSeats = snap.leftSeats,
            rules = rules
        ) ?: return null

        val moverUid = snap.playerBySeat(seat)?.uid.orEmpty()
        val victimUid = if (outcome.captured) snap.playerBySeat(outcome.nextState.lastAction.capturedSeat)?.uid else null
        val enriched = LudoEngine.enrichMoveOutcomeWithArenaTwists(
            preGame = snap.game,
            outcome = outcome,
            moverSeat = seat,
            moverUid = moverUid,
            victimUid = victimUid,
            activeSeats = activeSeats,
            isSixPlayer = isSix,
            rules = rules
        )
        val winners = if (outcome.matchFinished) {
            enriched.finishOrder.mapNotNull { s -> snap.playerBySeat(s)?.uid }
        } else {
            emptyList()
        }
        val finalGame = enriched.copy(
            currentTurnUid = snap.playerBySeat(enriched.turnSeat)?.uid.orEmpty(),
            winners = winners
        )
        _snapshot.value = snap.copy(
            meta = snap.meta.copy(
                status = if (outcome.matchFinished) LudoRoomStatus.FINISHED else LudoRoomStatus.PLAYING,
                lastActivityAt = now
            ),
            game = finalGame
        )
        return outcome.copy(nextState = finalGame)
    }

    fun chooseBestBotMove(): Int? {
        val snap = _snapshot.value ?: return null
        if (snap.game.phase != LudoGamePhase.MOVE) return null
        return LudoMathEngine.chooseBestMove(
            game = snap.game,
            seat = snap.game.turnSeat,
            dice = snap.game.diceValue,
            isSixPlayer = snap.isSixPlayerBoard,
            excludedSeats = snap.leftSeats,
            rules = snap.meta.effectiveRules
        )
    }

    fun sendReaction(text: String) {
        val snap = _snapshot.value ?: return
        val me = snap.playerByUid(localUid) ?: return
        val now = System.currentTimeMillis()
        _snapshot.value = snap.copy(
            game = snap.game.copy(
                lastReaction = LudoLastReaction(
                    id = "rx_$now",
                    seat = me.seat,
                    senderUid = localUid,
                    text = text,
                    ts = now
                )
            )
        )
    }

    fun clear() {
        _snapshot.value = null
    }
}
