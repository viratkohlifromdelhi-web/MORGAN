package com.example.ludo

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
enum class LudoSeat(
    val index: Int,
    val label: String,
    val color: Color,
    val darkColor: Color,
    val softTint: Color,
    val startOffset: Int
) {
    RED(
        index = 0,
        label = "Red",
        color = Color(0xFFFF3B5C),
        darkColor = Color(0xFFB91C3C),
        softTint = Color(0xFFFFE4E9),
        startOffset = 0
    ),
    GREEN(
        index = 1,
        label = "Green",
        color = Color(0xFF22C55E),
        darkColor = Color(0xFF15803D),
        softTint = Color(0xFFDCFCE7),
        startOffset = 13
    ),
    YELLOW(
        index = 2,
        label = "Yellow",
        color = Color(0xFFFACC15),
        darkColor = Color(0xFFB45309),
        softTint = Color(0xFFFEF9C3),
        startOffset = 26
    ),
    BLUE(
        index = 3,
        label = "Blue",
        color = Color(0xFF3B82F6),
        darkColor = Color(0xFF1D4ED8),
        softTint = Color(0xFFDBEAFE),
        startOffset = 39
    ),
    PURPLE(
        index = 4,
        label = "Purple",
        color = Color(0xFFA855F7),
        darkColor = Color(0xFF6B21A8),
        softTint = Color(0xFFF3E8FF),
        startOffset = 52
    ),
    ORANGE(
        index = 5,
        label = "Orange",
        color = Color(0xFFF97316),
        darkColor = Color(0xFFC2410C),
        softTint = Color(0xFFFFEDD5),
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
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: WAITING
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
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: ROLL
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
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: CLASSIC
    }
}

@Immutable
data class GridCoord(val row: Int, val col: Int)

@Immutable
data class BoardPoint(val rowF: Float, val colF: Float)

@Immutable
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
    val boardTheme: LudoBoardTheme = LudoBoardTheme.ROYAL_CLASSIC,
    val turnOrder: List<String> = emptyList(),
    val hasCustomSeatOrder: Boolean = false,
    val firstTurnMode: String = "RANDOM",
    val lastSeatChange: com.example.games.RoomSeatChangeEvent? = null,
    val rules: LudoRulesConfig = LudoRulesConfig(),
    val roomSeed: Long = 0L
) {
    val isSixPlayerBoard: Boolean
        get() = maxPlayers >= 5
    val firstTurnModeEnum: com.example.games.FirstTurnMode
        get() = com.example.games.FirstTurnMode.fromWire(firstTurnMode)
    val effectiveRules: LudoRulesConfig
        get() = rules.normalized(maxPlayers)
}

@Immutable
data class LudoAdminOverrides(
    val nextDice: Map<Int, Int> = emptyMap(),
    val shieldedSeats: Set<Int> = emptySet()
)

@Immutable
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
            username.isNotBlank() -> "@$username"
            displayName.isNotBlank() -> displayName
            else -> seatEnum.label
        }
}

@Immutable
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

@Immutable
data class LudoLastReaction(
    val id: String = "",
    val seat: Int = 0,
    val senderUid: String = "",
    val text: String = "",
    val ts: Long = 0L
)

@Immutable
data class LudoLastRoll(
    val rollId: Long = 0L,
    val rollerUid: String = "",
    val value: Int = 0,
    val timestamp: Long = 0L,
    val isTripleSixBurn: Boolean = false,
    val flavorTag: String = ""
)

@Immutable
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

@Immutable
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

enum class LudoSoundboardSting(
    val key: String,
    val emoji: String,
    val label: String,
    val durationMs: Long
) {
    LAUGH("laugh", "🤣", "Haha!", 2_600L),
    CHEER("cheer", "🎉", "Cheer!", 2_500L),
    CLOWN_HORN("clown_horn", "🤡", "Honk!", 1_800L),
    BOING("boing", "🦘", "Boing!", 1_800L),
    BONK("bonk", "💥", "Bonk!", 2_000L),
    SLIDE_WHISTLE("slide_whistle", "😗", "Oops!", 2_200L),
    DRUMROLL("drumroll", "🥁", "Drumroll", 2_400L),
    SAD_TROMBONE("sad_trombone", "🎺", "Fail", 2_100L),
    SLOW_CLAP("slow_clap", "👏", "Applause", 2_400L),
    DRAMATIC("dramatic", "😱", "Drama!", 1_900L),
    CHARGE("charge", "📣", "Charge!", 2_800L),
    SIREN("siren", "🚨", "Alert!", 1_900L),
    COWBELL("cowbell", "🔔", "Cowbell", 1_600L),
    POP("pop", "🫧", "Pop!", 1_200L),
    CLANG("clang", "🍳", "Clang!", 2_000L),
    MAGIC("magic", "✨", "Sparkle", 2_200L),
    CRASH("crash", "💣", "Crash!", 1_650L),
    THUNDER("thunder", "⚡", "Boom!", 2_400L),
    SIREN_WHISTLE("siren_whistle", "🌀", "Whistle!", 2_200L),
    DINNER_BELL("dinner_bell", "🛎️", "Ding!", 2_000L),
    CAR_HORN("car_horn", "🚗", "Beep!", 1_800L),
    CRICKETS("crickets", "🦗", "Awkward", 2_600L);

    companion object {
        fun fromKey(raw: String?): LudoSoundboardSting? =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
    }
}

@Immutable
data class LudoSoundboardEvent(
    val id: String = "",
    val uid: String = "",
    val username: String = "",
    val stingKey: String = "",
    val timestamp: Long = 0L
) {
    val sting: LudoSoundboardSting?
        get() = LudoSoundboardSting.fromKey(stingKey)
}

@Immutable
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
            // Preserve 4-token default map for legacy callers when rules == null to keep PR #2 tests exact
            val safeCount = if (rules != null && count <= 2) 2 else 4
            val giveStarterPiece = rules != null &&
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

@Immutable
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

@Immutable
data class LudoChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val seat: Int = 0,
    val text: String = "",
    val isQuickEmoji: Boolean = false,
    val type: String = "text",
    val stickerUrl: String = "",
    val mediaUrl: String = "",
    val replyToSender: String = "",
    val replyToPreview: String = "",
    val ts: Long = 0L
) {
    val resolvedStickerOrMediaUrl: String
        get() = when {
            stickerUrl.isNotBlank() -> stickerUrl
            mediaUrl.isNotBlank() -> mediaUrl
            text.startsWith("sticker://") || text.startsWith("http://") || text.startsWith("https://") -> text
            else -> ""
        }

    val isStickerOrGif: Boolean
        get() = type.equals("sticker", ignoreCase = true) ||
            type.equals("gif", ignoreCase = true) ||
            resolvedStickerOrMediaUrl.isNotBlank()
}

@Immutable
data class LudoReactionBubble(
    val seat: Int,
    val text: String,
    val messageId: String,
    val senderUid: String = "",
    val senderName: String = "",
    val type: String = "text",
    val stickerUrl: String = "",
    val mediaUrl: String = ""
) {
    val resolvedStickerOrMediaUrl: String
        get() = when {
            stickerUrl.isNotBlank() -> stickerUrl
            mediaUrl.isNotBlank() -> mediaUrl
            text.startsWith("sticker://") || text.startsWith("http://") || text.startsWith("https://") -> text
            else -> ""
        }
}

@Immutable
data class LudoChampionEntry(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String = "",
    val ludoWins: Int = 0,
    val ludoMatchesPlayed: Int = 0
) {
    val label: String
        get() = displayName.ifBlank { username.ifBlank { "Player" } }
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
