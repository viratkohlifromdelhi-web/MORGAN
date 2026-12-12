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
        subtitle = "Unlock on 1 • Extra roll on 1 • Exact 100 finish"
    ),
    RIVAL_CHAOS(
        wire = "RIVAL_CHAOS",
        label = "Rival Chaos",
        subtitle = "Unlock & extra roll on 1 • Bounce 100 • Bump (-2)"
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
    BUMP("BUMP");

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
    EMERALD(3, "Green", Color(0xFF22C55E), Color(0xFF0E6B33));

    companion object {
        fun fromIndex(index: Int): SnakesSeat =
            entries.firstOrNull { it.index == index.coerceIn(0, 3) } ?: RUBY
    }
}

@Immutable
data class SnakesBoardPreset(
    val theme: SnakesBoardTheme,
    val ladders: Map<Int, Int>,
    val snakes: Map<Int, Int>
)

/**
 * Curated 10×10 board presets:
 * - [classicMint]: Classic Mint & Teal iconic 8-ladder / 8-snake layout including instant-win 79 → 100.
 * - [espressoRoyal], [classicHeritage], [vipersDen]: Disjoint, zero-crossing corridors with unique endpoints.
 */
object SnakesBoardPresets {
    val classicMint = SnakesBoardPreset(
        theme = SnakesBoardTheme.CLASSIC_MINT,
        ladders = linkedMapOf(
            8 to 27,
            18 to 24,
            25 to 54,
            28 to 51,
            56 to 64,
            68 to 88,
            76 to 97,
            79 to 100
        ),
        snakes = linkedMapOf(
            98 to 77,
            95 to 75,
            92 to 69,
            87 to 37,
            67 to 30,
            63 to 19,
            60 to 17,
            16 to 7
        )
    )

    val espressoRoyal = SnakesBoardPreset(
        theme = SnakesBoardTheme.ESPRESSO_ROYAL,
        ladders = linkedMapOf(
            4 to 25,
            9 to 31,
            21 to 42,
            33 to 52,
            45 to 66,
            61 to 82,
            71 to 92
        ),
        snakes = linkedMapOf(
            38 to 3,
            35 to 7,
            72 to 51,
            87 to 54,
            95 to 76,
            97 to 58
        )
    )

    val classicHeritage = SnakesBoardPreset(
        theme = SnakesBoardTheme.CLASSIC_HERITAGE,
        ladders = linkedMapOf(
            3 to 22,
            8 to 26,
            20 to 41,
            28 to 53,
            46 to 67,
            62 to 81,
            70 to 91
        ),
        snakes = linkedMapOf(
            37 to 5,
            48 to 12,
            64 to 44,
            74 to 55,
            89 to 50,
            98 to 78
        )
    )

    val vipersDen = SnakesBoardPreset(
        theme = SnakesBoardTheme.VIPERS_DEN,
        ladders = linkedMapOf(
            2 to 23,
            10 to 32,
            26 to 47,
            42 to 63,
            52 to 71,
            65 to 86
        ),
        snakes = linkedMapOf(
            39 to 4,
            34 to 7,
            58 to 21,
            75 to 45,
            82 to 61,
            93 to 73,
            99 to 78
        )
    )

    fun forTheme(theme: SnakesBoardTheme): SnakesBoardPreset = when (theme) {
        SnakesBoardTheme.CLASSIC_MINT -> classicMint
        SnakesBoardTheme.ESPRESSO_ROYAL -> espressoRoyal
        SnakesBoardTheme.CLASSIC_HERITAGE -> classicHeritage
        SnakesBoardTheme.VIPERS_DEN -> vipersDen
    }
}

/**
 * Deterministic boustrophedon (zigzag) 10×10 board coordinate helper.
 *
 * - Square 1 -> bottom-left `(row = 9, col = 0)`
 * - Square 10 -> bottom-right `(row = 9, col = 9)`
 * - Square 11 -> `(row = 8, col = 9)` flowing leftward to Square 20 `(row = 8, col = 0)`
 * - Square 100 -> top-left `(row = 0, col = 0)`
 */
fun squareToGridCell(square: Int): Pair<Int, Int> {
    val clamped = square.coerceIn(1, 100)
    val zeroBased = clamped - 1
    val rowFromBottom = zeroBased / 10
    val row = 9 - rowFromBottom
    val colInRow = zeroBased % 10
    val col = if (rowFromBottom % 2 == 0) colInRow else 9 - colInRow
    return row to col
}

/**
 * Inverse lookup: visual `(row, col)` (0..9 from top-left) to board square `1..100`.
 */
fun gridCellToSquare(row: Int, col: Int): Int {
    val r = row.coerceIn(0, 9)
    val c = col.coerceIn(0, 9)
    val rowFromBottom = 9 - r
    val colInRow = if (rowFromBottom % 2 == 0) c else 9 - c
    return rowFromBottom * 10 + colInRow + 1
}

@Immutable
data class SnakesPlayer(
    val uid: String = "",
    val username: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val seat: Int = 0,
    val isBot: Boolean = false,
    val joinedAt: Long = 0L
) {
    val seatEnum: SnakesSeat get() = SnakesSeat.fromIndex(seat)
    val bestName: String
        get() = displayName.trim().ifBlank {
            username.trim().removePrefix("@").ifBlank { seatEnum.label }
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
    val lastRoll: SnakesLastRoll? = null
)

@Immutable
data class SnakesRoomMeta(
    val roomCode: String = "",
    val hostUid: String = "",
    val maxPlayers: Int = 4,
    val mode: SnakesMode = SnakesMode.CLASSIC,
    val boardTheme: SnakesBoardTheme = SnakesBoardTheme.CLASSIC_MINT,
    val status: SnakesRoomStatus = SnakesRoomStatus.WAITING,
    val createdAt: Long = 0L,
    val lastActivityAt: Long = 0L,
    val closedAt: Long = 0L,
    val closedReason: String = "",
    val isSoloBot: Boolean = false
)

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
    val connectedUids: Set<String> = emptySet(),
    val game: SnakesGameState = SnakesGameState(),
    val reactions: Map<String, SnakesReaction> = emptyMap(),
    val chatMessages: List<SnakesChatMessage> = emptyList()
) {
    val orderedPlayers: List<SnakesPlayer>
        get() = players.values.sortedBy { it.seat }

    fun positionOf(uid: String): Int = (positions[uid] ?: 0).coerceIn(0, 100)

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
    val selectedTheme: SnakesBoardTheme = SnakesBoardTheme.CLASSIC_MINT,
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
    val isChatOpen: Boolean = false,
    val unreadChatCount: Int = 0,
    val localThemeOverride: SnakesBoardTheme? = null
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
