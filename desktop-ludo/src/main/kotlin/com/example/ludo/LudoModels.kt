package com.example.ludo

/**
 * Pure-Kotlin Ludo models for :desktop-ludo matching Android wire schema 1:1.
 * Colors are stored as ARGB Long values so core models have zero UI/Android dependencies.
 */
enum class LudoSeat(
    val index: Int,
    val label: String,
    val colorArgb: Long,
    val darkColorArgb: Long,
    val softTintArgb: Long,
    val startOffset: Int
) {
    RED(
        index = 0,
        label = "Red",
        colorArgb = 0xFFFF3B5CL,
        darkColorArgb = 0xFFB91C3CL,
        softTintArgb = 0xFFFFE4E9L,
        startOffset = 0
    ),
    GREEN(
        index = 1,
        label = "Green",
        colorArgb = 0xFF22C55EL,
        darkColorArgb = 0xFF15803DL,
        softTintArgb = 0xFFDCFCE7L,
        startOffset = 13
    ),
    YELLOW(
        index = 2,
        label = "Yellow",
        colorArgb = 0xFFFACC15L,
        darkColorArgb = 0xFFB45309L,
        softTintArgb = 0xFFFEF9C3L,
        startOffset = 26
    ),
    BLUE(
        index = 3,
        label = "Blue",
        colorArgb = 0xFF3B82F6L,
        darkColorArgb = 0xFF1D4ED8L,
        softTintArgb = 0xFFDBEAFEL,
        startOffset = 39
    ),
    PURPLE(
        index = 4,
        label = "Purple",
        colorArgb = 0xFFA855F7L,
        darkColorArgb = 0xFF6B21A8L,
        softTintArgb = 0xFFF3E8FFL,
        startOffset = 52
    ),
    ORANGE(
        index = 5,
        label = "Orange",
        colorArgb = 0xFFF97316L,
        darkColorArgb = 0xFFC2410CL,
        softTintArgb = 0xFFFFEDD5L,
        startOffset = 65
    );

    companion object {
        fun fromIndex(index: Int): LudoSeat =
            entries.firstOrNull { it.index == index } ?: RED
    }
}

enum class LudoRoomStatus(val wire: String) {
    WAITING("waiting"),
    PLAYING("playing"),
    FINISHED("finished"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): LudoRoomStatus =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: WAITING
    }
}

enum class LudoGamePhase(val wire: String) {
    ROLL("ROLL"),
    MOVE("MOVE"),
    ANIMATING("ANIMATING"),
    FINISHED("FINISHED"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): LudoGamePhase =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: ROLL
    }
}

enum class LudoActionType(val wire: String) {
    NONE("NONE"),
    ROLL("ROLL"),
    MOVE("MOVE"),
    CAPTURE("CAPTURE"),
    SKIP("SKIP"),
    TRIPLE_SIX("TRIPLE_SIX");

    companion object {
        fun fromWire(raw: String?): LudoActionType =
            entries.firstOrNull { it.wire == raw } ?: NONE
    }
}

enum class LudoGameMode(val wire: String, val tokensToWin: Int) {
    CLASSIC("classic", 4),
    QUICK("quick", 2);

    companion object {
        fun fromWire(raw: String?): LudoGameMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: CLASSIC
    }
}

enum class FirstTurnMode(val wire: String) {
    RANDOM("RANDOM"),
    HOST_FIRST("HOST_FIRST"),
    SEAT_ORDER("SEAT_ORDER");

    companion object {
        fun fromWire(raw: String?): FirstTurnMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: RANDOM
    }
}

data class GridCoord(val row: Int, val col: Int)

data class BoardPoint(val rowF: Float, val colF: Float)

data class LudoRoomMeta(
    val roomCode: String = "",
    val hostUid: String = "",
    val maxPlayers: Int = 4,
    val status: LudoRoomStatus = LudoRoomStatus.WAITING,
    val createdAt: Long = 0L,
    val lastActivityAt: Long = 0L,
    val closedAt: Long = 0L,
    val closedReason: String = "",
    val allowCustomDiceForAll: Boolean = false,
    val mode: LudoGameMode = LudoGameMode.CLASSIC,
    val boardTheme: String = "ROYAL_CLASSIC",
    val turnOrder: List<String> = emptyList(),
    val hasCustomSeatOrder: Boolean = false,
    val firstTurnMode: String = FirstTurnMode.RANDOM.wire,
    val rules: LudoRulesConfig = LudoRulesConfig(),
    val roomSeed: Long = 0L
) {
    val isSixPlayerBoard: Boolean get() = maxPlayers >= 5
    val firstTurnModeEnum: FirstTurnMode get() = FirstTurnMode.fromWire(firstTurnMode)
    val effectiveRules: LudoRulesConfig get() = rules.normalized(maxPlayers)
}

data class LudoPlayer(
    val uid: String = "",
    val username: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val seat: Int = 0,
    val ready: Boolean = true,
    val online: Boolean = true,
    val isOnline: Boolean = online,
    val lastSeen: Long = 0L,
    val status: String = "ACTIVE",
    val removedByHost: Boolean = false,
    val missedTurns: Int = 0,
    val joinedAt: Long = 0L
) {
    val seatEnum: LudoSeat get() = LudoSeat.fromIndex(seat)
    val isLeft: Boolean
        get() = removedByHost || status.equals("LEFT", ignoreCase = true)
    val isEffectivelyOnline: Boolean
        get() = !isLeft && (online || isOnline)
    val handle: String
        get() = when {
            username.isNotBlank() -> "@${username.removePrefix("@")}"
            displayName.isNotBlank() -> displayName
            else -> seatEnum.label
        }
}

data class LudoLastAction(
    val seq: Long = 0L,
    val type: LudoActionType = LudoActionType.NONE,
    val seat: Int = 0,
    val tokenIdx: Int = -1,
    val fromStep: Int = -1,
    val toStep: Int = -1,
    val capturedSeat: Int = -1,
    val capturedTokenIdx: Int = -1,
    val dice: Int = 0
)

data class LudoLastReaction(
    val id: String = "",
    val seat: Int = 0,
    val senderUid: String = "",
    val text: String = "",
    val ts: Long = 0L
)

data class LudoLastRoll(
    val rollId: Long = 0L,
    val rollerUid: String = "",
    val value: Int = 0,
    val timestamp: Long = 0L,
    val isTripleSixBurn: Boolean = false,
    val flavorTag: String = ""
)

data class LudoRngState(
    val bags: Map<String, List<Int>> = emptyMap(),
    val recentRolls: Map<String, List<Int>> = emptyMap(),
    val rollsSinceSix: Map<String, Int> = emptyMap(),
    val stuckNeedExactTurns: Map<String, Int> = emptyMap(),
    val directorCooldown: Map<String, Int> = emptyMap(),
    val quietBoardTurns: Int = 0,
    val lastUnlockedToken: Map<String, Int> = emptyMap(),
    val totalMatchRolls: Int = 0,
    val playerRollCount: Map<String, Int> = emptyMap(),
    val sixCount: Map<String, Int> = emptyMap(),
    val assistedCount: Map<String, Int> = emptyMap(),
    val campedStarTurns: Map<String, Int> = emptyMap(),
    val lastMajorCutRoll: Map<String, Int> = emptyMap(),
    val consecutiveInvalidTurns: Map<String, Int> = emptyMap(),
    val reshuffleAt: Map<String, Int> = emptyMap(),
    val homeStretchStallTurns: Map<String, Int> = emptyMap(),
    val heat: Float = 0.15f,
    val sharedPool: List<Int> = emptyList()
)

data class LudoMatchStats(
    val cutsMade: Map<String, Int> = emptyMap(),
    val timesCut: Map<String, Int> = emptyMap(),
    val cutsByPair: Map<String, Int> = emptyMap(),
    val sixesRolled: Map<String, Int> = emptyMap(),
    val tripleSixBurns: Map<String, Int> = emptyMap(),
    val safeStarLandings: Map<String, Int> = emptyMap(),
    val maxInvalidStreak: Map<String, Int> = emptyMap(),
    val wasTrailingBig: Map<String, Boolean> = emptyMap(),
    val bountyCuts: Map<String, Int> = emptyMap(),
    val powersUsed: Map<String, Int> = emptyMap(),
    val biggestComebackTiles: Map<String, Int> = emptyMap()
)

data class LudoGameState(
    val seq: Long = 0L,
    val actionSeq: Long = seq,
    val matchId: String = "",
    val turnSeat: Int = 0,
    val currentTurnUid: String = "",
    val phase: LudoGamePhase = LudoGamePhase.ROLL,
    val diceValue: Int = 0,
    val consecutiveSixes: Int = 0,
    val turnStartedAt: Long = 0L,
    val turnExpiresAt: Long = 0L,
    val tokens: Map<Int, List<Int>> = defaultTokenMap(),
    val lastAction: LudoLastAction = LudoLastAction(),
    val lastRoll: LudoLastRoll = LudoLastRoll(),
    val rngState: LudoRngState = LudoRngState(),
    val matchStats: LudoMatchStats = LudoMatchStats(),
    val finishOrder: List<Int> = emptyList(),
    val winners: List<String> = emptyList(),
    val captures: Map<Int, Int> = emptyMap(),
    val sixes: Map<Int, Int> = emptyMap(),
    val lastConsumedOverrideId: String = "",
    val pity: Map<String, Int> = emptyMap(),
    val recentRolls: Map<String, List<Int>> = emptyMap(),
    val lastReaction: LudoLastReaction? = null,
    val rollHistory: List<LudoRollLogEntry> = emptyList(),
    val roomSeed: Long = 0L,
    val roundNumber: Int = 1,
    val momentum: Map<String, Int> = emptyMap(),
    val readyCard: Map<String, String> = emptyMap(),
    val pendingTwinDice: List<Int> = emptyList(),
    val cutStreak: Map<String, Int> = emptyMap(),
    val bountyCuts: Map<String, Int> = emptyMap(),
    val powersUsed: Map<String, Int> = emptyMap(),
    val biggestComebackTiles: Map<String, Int> = emptyMap(),
    val hotTileGlobalIdx: Int = -1,
    val hotTileExpiresRound: Int = 0,
    val dramaBanner: String = "",
    val dramaBannerSeq: Long = 0L,
    val consecutiveNonSixTurns: Map<String, Int> = emptyMap(),
    val usedCardThisTurn: Boolean = false,
    val nudgeAppliedThisTurn: Boolean = false,
    val twinDiceActive: Boolean = false,
    val turnDurationMs: Long = LudoEngine.TURN_DURATION_MS,
    val safeStarStayTurns: Map<String, Int> = emptyMap()
) {
    fun tokensForSeat(seat: Int): List<Int> =
        tokens[seat] ?: List(4) { LudoEngine.BASE_STEP }

    companion object {
        fun defaultTokenMap(
            activeSeats: List<Int> = listOf(0, 1, 2, 3),
            tokensPerPlayer: Int = 4
        ): Map<Int, List<Int>> {
            val count = if (tokensPerPlayer <= 2) 2 else 4
            return activeSeats.associateWith { List(count) { LudoEngine.BASE_STEP } }
        }

        fun initialTokenMap(
            activeSeats: List<Int> = listOf(0, 1, 2, 3),
            mode: LudoGameMode = LudoGameMode.CLASSIC,
            rules: LudoRulesConfig? = null
        ): Map<Int, List<Int>> {
            val count = rules?.tokensPerPlayer ?: mode.tokensToWin
            val safeCount = if (count <= 2) 2 else 4
            val giveStarterPiece = rules != null &&
                rules.mode == LudoMode.ALPHA &&
                rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
                rules.instantStarterPiece
            return activeSeats.associateWith {
                List(safeCount) { tokenIdx ->
                    if (giveStarterPiece && tokenIdx == 0) LudoEngine.START_STEP else LudoEngine.BASE_STEP
                }
            }
        }
    }
}

data class LudoRoomSnapshot(
    val meta: LudoRoomMeta = LudoRoomMeta(),
    val players: Map<String, LudoPlayer> = emptyMap(),
    val game: LudoGameState = LudoGameState()
) {
    val orderedPlayers: List<LudoPlayer>
        get() = players.values.sortedBy { it.seat }

    val isSixPlayerBoard: Boolean
        get() = meta.isSixPlayerBoard || players.values.any { it.seat >= 4 } || players.size >= 5

    val leftSeats: Set<Int>
        get() = players.values.filter { it.isLeft }.map { it.seat }.toSet()

    val activeSeats: List<Int>
        get() = orderedPlayers.filter { !it.isLeft }.map { it.seat }

    fun playerBySeat(seat: Int): LudoPlayer? =
        players.values.firstOrNull { it.seat == seat }

    fun playerByUid(uid: String): LudoPlayer? = players[uid]

    val onlineCount: Int
        get() = players.values.count { it.isEffectivelyOnline }
}

object LudoInviteCodec {
    private const val PREFIX = "🎲 Join my Ludo Room: "
    private val CODE_REGEX = Regex("""Join my Ludo Room:\s*\[?#?(\d{4}|[A-HJ-NP-Z2-9]{6})\]?""", RegexOption.IGNORE_CASE)

    fun formatInviteMessage(roomCode: String): String =
        "$PREFIX${roomCode.trim().uppercase()}"

    fun extractRoomCode(messageText: String): String? {
        if (messageText.isBlank()) return null
        val match = CODE_REGEX.find(messageText) ?: return null
        return match.groupValues.getOrNull(1)?.uppercase()
    }
}
