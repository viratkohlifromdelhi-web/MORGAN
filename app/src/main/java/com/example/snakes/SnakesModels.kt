package com.example.snakes

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ruleset modes for Snakes and Ladders.
 */
enum class SnakesMode(val wire: String, val label: String, val subtitle: String) {
    CLASSIC(
        wire = "CLASSIC",
        label = "Classic",
        subtitle = "Extra roll on 1 • Exact 100 finish"
    ),
    RIVAL_CHAOS(
        wire = "RIVAL_CHAOS",
        label = "Rival Chaos",
        subtitle = "Extra roll on 1 • Bounce 100 • Bump (-2)"
    );

    companion object {
        fun fromWire(raw: String?): SnakesMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: CLASSIC
    }
}

/**
 * Curated visual board themes with collision-free, non-tangling ladder & snake layouts.
 */
enum class SnakesBoardTheme(
    val wire: String,
    val label: String,
    val subtitle: String,
    val swatchPrimary: Color,
    val swatchSecondary: Color,
    val swatchAccent: Color
) {
    CLASSIC_MINT(
        wire = "CLASSIC_MINT",
        label = "Classic Mint",
        subtitle = "Mint & Teal • Iconic 8L / 8S",
        swatchPrimary = Color(0xFFDAF2DF),
        swatchSecondary = Color(0xFF469BA4),
        swatchAccent = Color(0xFFF2B73B)
    ),
    ESPRESSO_ROYAL(
        wire = "ESPRESSO_ROYAL",
        label = "Espresso Royal",
        subtitle = "Walnut & Brass • Disjoint 7L / 6S",
        swatchPrimary = Color(0xFF211711),
        swatchSecondary = Color(0xFF34261D),
        swatchAccent = Color(0xFFDFB45F)
    ),
    CLASSIC_HERITAGE(
        wire = "CLASSIC_HERITAGE",
        label = "Classic Heritage",
        subtitle = "Warm Parchment • Disjoint 7L / 6S",
        swatchPrimary = Color(0xFFF4EBDC),
        swatchSecondary = Color(0xFFE3D0B4),
        swatchAccent = Color(0xFFC98A2E)
    ),
    VIPERS_DEN(
        wire = "VIPERS_DEN",
        label = "Viper's Den",
        subtitle = "Velvet Emerald • High-Stakes 6L / 7S",
        swatchPrimary = Color(0xFF0E1F19),
        swatchSecondary = Color(0xFF173027),
        swatchAccent = Color(0xFF34D399)
    );

    companion object {
        fun fromWire(raw: String?): SnakesBoardTheme =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: CLASSIC_MINT
    }
}

/**
 * Room lifecycle status mirrored in RTDB `snakesRooms/{roomCode}/meta/status`.
 */
enum class SnakesRoomStatus(val wire: String) {
    WAITING("waiting"),
    PLAYING("playing"),
    FINISHED("finished"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): SnakesRoomStatus =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: WAITING
    }
}

/**
 * Turn phase mirrored in RTDB `snakesRooms/{roomCode}/game/phase`.
 */
enum class SnakesGamePhase(val wire: String) {
    WAITING("waiting"),
    ROLLING("rolling"),
    FINISHED("finished"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): SnakesGamePhase =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: WAITING
    }
}

/**
 * Outcome type of a single atomic roll commit, driving synced animations & SFX.
 */
enum class SnakesEventType(val wire: String) {
    NORMAL("NORMAL"),
    LOCKED_NEED_ONE("LOCKED_NEED_ONE"),
    LADDER("LADDER"),
    SNAKE("SNAKE"),
    BOUNCE("BOUNCE"),
    OVERSHOOT("OVERSHOOT"),
    TRIPLE_ONE("TRIPLE_ONE"),
    TRIPLE_SIX("TRIPLE_SIX"),
    BUMP("BUMP"),
    BOOST("BOOST"),
    SHIELD_PICKUP("SHIELD_PICKUP"),
    SHIELD_BLOCK("SHIELD_BLOCK"),
    SPRINT_3("SPRINT_3"),
    EXTRA_ROLL("EXTRA_ROLL"),
    WILDCARD("WILDCARD");

    companion object {
        fun fromWire(raw: String?): SnakesEventType =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

/**
 * Single source of truth for Snakes & Ladders player seat colors across avatar rings,
 * start badges, active turn borders, and sculpted 3D pawns.
 */
enum class SnakesSeat(
    val index: Int,
    val label: String,
    val accentColor: Color,
    val darkTint: Color
) {
    RUBY(0, "Red", Color(0xFFE06D44), Color(0xFF8C3216)),
    SAPPHIRE(1, "Blue", Color(0xFF2E9BF0), Color(0xFF134B8A)),
    AMBER(2, "Gold", Color(0xFFEAB308), Color(0xFF8C5E00)),
    EMERALD(3, "Green", Color(0xFF22C55E), Color(0xFF0E6B33)),
    AMETHYST(4, "Purple", Color(0xFF9333EA), Color(0xFF581C87)),
    TANGERINE(5, "Orange", Color(0xFFF97316), Color(0xFF9A3412));

    companion object {
        fun fromIndex(index: Int): SnakesSeat =
            entries.firstOrNull { it.index == index.coerceIn(0, 5) } ?: RUBY
    }
}

@Immutable
data class SnakesBoardPreset(
    val theme: SnakesBoardTheme,
    val ladders: Map<Int, Int>,
    val snakes: Map<Int, Int>,
    val targetSquare: Int = 100,
    val gridSize: Int = 10,
    val boostTiles: Set<Int> = emptySet(),
    val shieldTiles: Set<Int> = emptySet()
)

/**
 * Single shared source of truth for Snakes & Ladders endpoints used across all 4 visual board
 * themes AND [SnakesRulesEngine], so switching palettes can NEVER desync visual snake/ladder
 * positions from game logic or between players.
 *
 * Every endpoint is strictly unique, every ladder strictly ascends, and every snake strictly descends.
 */
object SnakesBoardPresets {
    val LADDERS: Map<Int, Int> = linkedMapOf(
        8 to 27,
        18 to 24,
        25 to 54,
        28 to 51,
        56 to 64,
        68 to 88,
        76 to 97,
        79 to 100
    )

    val SNAKES: Map<Int, Int> = linkedMapOf(
        98 to 77,
        95 to 75,
        92 to 69,
        87 to 37,
        67 to 30,
        63 to 19,
        60 to 17,
        16 to 7
    )

    val FAST_64_LADDERS: Map<Int, Int> = linkedMapOf(
        4 to 14,
        11 to 30,
        22 to 41,
        35 to 51,
        47 to 61
    )

    val FAST_64_SNAKES: Map<Int, Int> = linkedMapOf(
        62 to 42,
        56 to 36,
        48 to 26,
        39 to 18,
        25 to 7
    )

    /** Disjoint symmetric +2 boost tiles for [com.example.ludo.SnakesGameMode.SHIELDS_BOOSTS] (12->14, 33->35, 44->46, 71->73). */
    val BOOST_TILES: Set<Int> = setOf(12, 33, 44, 71)

    /** Disjoint symmetric 1-use Snake Shield pickup tiles for [com.example.ludo.SnakesGameMode.SHIELDS_BOOSTS]. */
    val SHIELD_TILES: Set<Int> = setOf(11, 31, 49, 82)

    val classicMint = SnakesBoardPreset(
        theme = SnakesBoardTheme.CLASSIC_MINT,
        ladders = LADDERS,
        snakes = SNAKES
    )

    val espressoRoyal = SnakesBoardPreset(
        theme = SnakesBoardTheme.ESPRESSO_ROYAL,
        ladders = LADDERS,
        snakes = SNAKES
    )

    val classicHeritage = SnakesBoardPreset(
        theme = SnakesBoardTheme.CLASSIC_HERITAGE,
        ladders = LADDERS,
        snakes = SNAKES
    )

    val vipersDen = SnakesBoardPreset(
        theme = SnakesBoardTheme.VIPERS_DEN,
        ladders = LADDERS,
        snakes = SNAKES
    )

    fun forTheme(theme: SnakesBoardTheme): SnakesBoardPreset = when (theme) {
        SnakesBoardTheme.CLASSIC_MINT -> classicMint
        SnakesBoardTheme.ESPRESSO_ROYAL -> espressoRoyal
        SnakesBoardTheme.CLASSIC_HERITAGE -> classicHeritage
        SnakesBoardTheme.VIPERS_DEN -> vipersDen
    }

    fun forGameMode(
        theme: SnakesBoardTheme,
        gameMode: com.example.ludo.SnakesGameMode
    ): SnakesBoardPreset = when (gameMode) {
        com.example.ludo.SnakesGameMode.CLASSIC_100 -> forTheme(theme)
        com.example.ludo.SnakesGameMode.FAST_64 -> SnakesBoardPreset(
            theme = theme,
            ladders = FAST_64_LADDERS,
            snakes = FAST_64_SNAKES,
            targetSquare = 64,
            gridSize = 8
        )
        com.example.ludo.SnakesGameMode.SHIELDS_BOOSTS -> forTheme(theme).copy(
            boostTiles = BOOST_TILES,
            shieldTiles = SHIELD_TILES
        )
    }
}

/**
 * Single source of truth for deterministic boustrophedon (zig-zag) board coordinates
 * for both 10×10 (`1..100`) and Fast 64 8×8 (`1..64`) boards.
 */
fun squareToRowCol(square: Int, gridSize: Int = 10): Pair<Int, Int> {
    val g = if (gridSize == 8) 8 else 10
    val maxSq = g * g
    val clamped = square.coerceIn(1, maxSq)
    val zeroBased = clamped - 1
    val rowFromBottom = zeroBased / g
    val rowFromTop = (g - 1) - rowFromBottom
    val colInRow = zeroBased % g
    val col = if (rowFromBottom % 2 == 0) colInRow else (g - 1 - colInRow)
    return rowFromTop to col
}

/** Alias delegating directly to [squareToRowCol] for backwards compatibility. */
fun squareToGridCell(square: Int, gridSize: Int = 10): Pair<Int, Int> = squareToRowCol(square, gridSize)

/**
 * Inverse lookup: visual `(row, col)` (0..gridSize-1 from top-left) to board square `1..gridSize^2`.
 */
fun gridCellToSquare(row: Int, col: Int, gridSize: Int = 10): Int {
    val g = if (gridSize == 8) 8 else 10
    val r = row.coerceIn(0, g - 1)
    val c = col.coerceIn(0, g - 1)
    val rowFromBottom = (g - 1) - r
    val colInRow = if (rowFromBottom % 2 == 0) c else (g - 1 - c)
    return rowFromBottom * g + colInRow + 1
}

@Immutable
data class SnakesPlayer(
    val uid: String = "",
    val username: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val seat: Int = 0,
    val isBot: Boolean = false,
    val joinedAt: Long = 0L,
    val isOnline: Boolean = true,
    val lastSeen: Long = 0L,
    val status: String = "ACTIVE",
    val removedByHost: Boolean = false,
    val colorIndex: Int = seat
) {
    val seatEnum: SnakesSeat get() = SnakesSeat.fromIndex(colorIndex)
    val colorEnum: SnakesSeat get() = SnakesSeat.fromIndex(colorIndex)
    val isLeft: Boolean
        get() = removedByHost || status.equals("LEFT", ignoreCase = true)
    val bestName: String
        get() = displayName.trim().ifBlank {
            username.trim().removePrefix("@").ifBlank { colorEnum.label }
        }
    val handle: String
        get() {
            val u = username.trim()
            return when {
                u.isBlank() -> bestName
                u.startsWith("@") -> u
                else -> "@$u"
            }
        }
}

@Immutable
data class SnakesLastRoll(
    val rollId: String = "",
    val rollerUid: String = "",
    val value: Int = 0,
    val fromPos: Int = 0,
    val walkEndPos: Int = 0,
    val finalPos: Int = 0,
    val eventType: SnakesEventType = SnakesEventType.NORMAL,
    val bumpedVictimUid: String = "",
    val bumpedToPos: Int = 0,
    val timestamp: Long = 0L
)

@Immutable
data class SnakesGameState(
    val turnUid: String = "",
    val phase: SnakesGamePhase = SnakesGamePhase.WAITING,
    val diceValue: Int = 0,
    val consecutiveSixes: Int = 0,
    val turnStartPos: Int = 0,
    val winnerUid: String = "",
    val finishOrder: List<String> = emptyList(),
    val statusText: String = "",
    val turnStartedAt: Long = 0L,
    val turnNumber: Int = 0,
    val moveSeq: Int = 0,
    val lastRoll: SnakesLastRoll? = null,
    val roomSeed: Long = 0L,
    val specialTiles: Map<Int, String> = emptyMap(),
    val momentum: Map<String, Int> = emptyMap(),
    val readyCard: Map<String, String> = emptyMap(),
    val pendingTwinDice: List<Int> = emptyList(),
    val pendingWildcard: String = "",
    val ladderBonusUsedThisTurn: Boolean = false,
    val diceBags: Map<String, SnakesDiceBag> = emptyMap(),
    val recentRollsByUid: Map<String, List<Int>> = emptyMap(),
    val rollHistory: List<com.example.ludo.LudoRollLogEntry> = emptyList(),
    val snakesBlocked: Map<String, Int> = emptyMap(),
    val powersUsed: Map<String, Int> = emptyMap(),
    val bumpsMade: Map<String, Int> = emptyMap(),
    val biggestComebackTiles: Map<String, Int> = emptyMap(),
    val dramaBanner: String = "",
    val dramaBannerSeq: Long = 0L,
    val turnDurationMs: Long = 13_000L,
    val nudgeAppliedThisTurn: Boolean = false,
    val nudgeBaseDice: Int = 0
)

@Immutable
data class SnakesRoomMeta(
    val roomCode: String = "",
    val hostUid: String = "",
    val maxPlayers: Int = 4,
    val mode: SnakesMode = SnakesMode.CLASSIC,
    val gameMode: com.example.ludo.SnakesGameMode = com.example.ludo.SnakesGameMode.CLASSIC_100,
    val boardTheme: SnakesBoardTheme = SnakesBoardTheme.CLASSIC_MINT,
    val status: SnakesRoomStatus = SnakesRoomStatus.WAITING,
    val createdAt: Long = 0L,
    val lastActivityAt: Long = 0L,
    val closedAt: Long = 0L,
    val closedReason: String = "",
    val isSoloBot: Boolean = false,
    val isLocalPassAndPlay: Boolean = false,
    val hasCustomSeatOrder: Boolean = false,
    val firstTurnMode: String = "RANDOM",
    val lastSeatChange: com.example.games.RoomSeatChangeEvent? = null,
    val ruleset: com.example.ludo.ArenaRuleset = com.example.ludo.ArenaRuleset.DYNAMIC_ARENA,
    val roomSeed: Long = 0L,
    val specialTiles: Map<Int, String> = emptyMap()
) {
    val firstTurnModeEnum: com.example.games.FirstTurnMode
        get() = com.example.games.FirstTurnMode.fromWire(firstTurnMode)
    val effectivePreset: SnakesBoardPreset
        get() = SnakesBoardPresets.forGameMode(boardTheme, gameMode)
}

@Immutable
data class SnakesChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val seat: Int = 0,
    val text: String = "",
    val isSticker: Boolean = false,
    val timestamp: Long = 0L
)

@Immutable
data class SnakesReaction(
    val uid: String = "",
    val emoji: String = "",
    val timestamp: Long = 0L
)

@Immutable
data class SnakesRoom(
    val meta: SnakesRoomMeta = SnakesRoomMeta(),
    val players: Map<String, SnakesPlayer> = emptyMap(),
    val positions: Map<String, Int> = emptyMap(),
    val shields: Map<String, Int> = emptyMap(),
    val connectedUids: Set<String> = emptySet(),
    val game: SnakesGameState = SnakesGameState(),
    val reactions: Map<String, SnakesReaction> = emptyMap(),
    val chatMessages: List<SnakesChatMessage> = emptyList()
) {
    val orderedPlayers: List<SnakesPlayer>
        get() = players.values.sortedBy { it.seat }

    val activePlayers: List<SnakesPlayer>
        get() = orderedPlayers.filter { !it.isLeft }

    val leftPlayers: List<SnakesPlayer>
        get() = orderedPlayers.filter { it.isLeft }

    fun positionOf(uid: String): Int = (positions[uid] ?: 0).coerceIn(0, meta.gameMode.targetSquare)

    fun shieldsOf(uid: String): Int = (shields[uid] ?: 0).coerceAtLeast(0)

    fun isLiveNow(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (meta.status == SnakesRoomStatus.CLOSED || meta.status == SnakesRoomStatus.FINISHED) return false
        if (game.phase == SnakesGamePhase.CLOSED || game.phase == SnakesGamePhase.FINISHED) return false
        if (players.isEmpty()) return false
        if (connectedUids.isNotEmpty()) return true
        val effective = maxOf(meta.lastActivityAt, meta.createdAt)
        return effective > 0L && (nowMs - effective) <= 2L * 60L * 60L * 1000L
    }
}

@Immutable
data class SnakesDiceEngineConfig(
    val enabled: Boolean = false,
    val engineMode: String = SnakesLaddersDiceEngine.MODE_DYNAMIC_PACING,
    val updatedAt: Long = 0L,
    val updatedBy: String = ""
)

@Immutable
data class SnakesLobbyUiState(
    val selectedMaxPlayers: Int = 4,
    val selectedMode: SnakesMode = SnakesMode.CLASSIC,
    val selectedGameMode: com.example.ludo.SnakesGameMode = com.example.ludo.SnakesGameMode.CLASSIC_100,
    val selectedTheme: SnakesBoardTheme = SnakesBoardTheme.CLASSIC_MINT,
    val ruleset: com.example.ludo.ArenaRuleset = com.example.ludo.ArenaRuleset.DYNAMIC_ARENA,
    val joinCodeInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val openRooms: List<SnakesRoom> = emptyList()
)

@Immutable
data class SnakesUiState(
    val activeRoomCode: String? = null,
    val room: SnakesRoom? = null,
    val isLoadingRoom: Boolean = false,
    val roomError: String? = null,
    val roomMissingConfirmed: Boolean = false,
    val isSoloMode: Boolean = false,
    val isSubmittingRoll: Boolean = false,
    val isLocalRollPending: Boolean = false,
    val isChatOpen: Boolean = false,
    val unreadChatCount: Int = 0,
    val localThemeOverride: SnakesBoardTheme? = null,
    val toastMessage: String? = null,
    val serverTimeOffsetMs: Long = 0L,
    val turnRemainingFraction: Float = 1f,
    val turnRemainingSeconds: Int = 13,
    val isWildcardSpinning: Boolean = false,
    val activeWildcardOutcome: com.example.ludo.SnakesWildcardOutcome? = null
) {
    val effectiveTheme: SnakesBoardTheme
        get() = localThemeOverride ?: room?.meta?.boardTheme ?: SnakesBoardTheme.CLASSIC_MINT
}

/**
 * Shared preference holder for default Snakes & Ladders board theme.
 */
object SnakesBoardThemePrefs {
    private const val PREFS_NAME = "morgan_snakes_prefs"
    private const val KEY_THEME = "snakes_board_theme_v2"

    private val _selectedTheme = MutableStateFlow(SnakesBoardTheme.CLASSIC_MINT)
    val selectedTheme: StateFlow<SnakesBoardTheme> = _selectedTheme.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_THEME, null)
        if (!saved.isNullOrBlank()) {
            _selectedTheme.value = SnakesBoardTheme.fromWire(saved)
        }
    }

    fun selectTheme(context: Context?, theme: SnakesBoardTheme) {
        _selectedTheme.value = theme
        if (context != null) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_THEME, theme.wire)
                    .apply()
            }
        }
    }
}
