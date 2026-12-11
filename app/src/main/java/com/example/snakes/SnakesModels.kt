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
        subtitle = "Exact 100 finish • Extra roll on 6 • Peaceful tiles"
    ),
    RIVAL_CHAOS(
        wire = "RIVAL_CHAOS",
        label = "Rival Chaos",
        subtitle = "Bounce off 100 • Tile Bump (-2) • Ladder bonus roll"
    );

    companion object {
        fun fromWire(raw: String?): SnakesMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: CLASSIC
    }
}

/**
 * Curated visual board themes with collision-free ladder & snake layouts.
 */
enum class SnakesBoardTheme(
    val wire: String,
    val label: String,
    val subtitle: String,
    val swatchPrimary: Color,
    val swatchSecondary: Color,
    val swatchAccent: Color
) {
    CLASSIC_HERITAGE(
        wire = "CLASSIC_HERITAGE",
        label = "Classic Heritage",
        subtitle = "Warm Parchment • Balanced 8L / 8S",
        swatchPrimary = Color(0xFFF6ECD9),
        swatchSecondary = Color(0xFFE7D3B0),
        swatchAccent = Color(0xFF1F9D6B)
    ),
    ESPRESSO_ROYAL(
        wire = "ESPRESSO_ROYAL",
        label = "Espresso Royal",
        subtitle = "Walnut & Brass • Climb-Heavy 9L / 8S",
        swatchPrimary = Color(0xFF281F1B),
        swatchSecondary = Color(0xFF3A2D26),
        swatchAccent = Color(0xFFE6B655)
    ),
    VIPERS_DEN(
        wire = "VIPERS_DEN",
        label = "Viper's Den",
        subtitle = "Obsidian & Jade • High-Stakes 7L / 9S",
        swatchPrimary = Color(0xFF141C1B),
        swatchSecondary = Color(0xFF1F2D2B),
        swatchAccent = Color(0xFF34D399)
    );

    companion object {
        fun fromWire(raw: String?): SnakesBoardTheme =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: ESPRESSO_ROYAL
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
    LADDER("LADDER"),
    SNAKE("SNAKE"),
    BOUNCE("BOUNCE"),
    OVERSHOOT("OVERSHOOT"),
    TRIPLE_SIX("TRIPLE_SIX"),
    BUMP("BUMP");

    companion object {
        fun fromWire(raw: String?): SnakesEventType =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

/**
 * Seat color mapping matching the 4 sculpted 2.5D royal pawns (`ClassicArenaPawnSpriteCache`).
 */
enum class SnakesSeat(
    val index: Int,
    val label: String,
    val accentColor: Color,
    val darkTint: Color
) {
    RUBY(0, "Red", Color(0xFFE53935), Color(0xFF8C1414)),
    SAPPHIRE(1, "Blue", Color(0xFF1E88E5), Color(0xFF0D47A1)),
    AMBER(2, "Gold", Color(0xFFEAB308), Color(0xFF8C5E00)),
    EMERALD(3, "Green", Color(0xFF16A34A), Color(0xFF065F46));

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
 * Verified collision-free 10×10 board presets.
 * Zero overlapping endpoints, zero chain loops, zero links on square 1 or 100.
 */
object SnakesBoardPresets {
    val classicHeritage = SnakesBoardPreset(
        theme = SnakesBoardTheme.CLASSIC_HERITAGE,
        ladders = linkedMapOf(
            4 to 25,
            13 to 46,
            21 to 39,
            33 to 49,
            42 to 63,
            50 to 69,
            62 to 81,
            74 to 92
        ),
        snakes = linkedMapOf(
            27 to 5,
            40 to 3,
            43 to 18,
            54 to 31,
            66 to 45,
            76 to 58,
            89 to 53,
            98 to 79
        )
    )

    val espressoRoyal = SnakesBoardPreset(
        theme = SnakesBoardTheme.ESPRESSO_ROYAL,
        ladders = linkedMapOf(
            2 to 23,
            8 to 34,
            20 to 41,
            28 to 76,
            36 to 57,
            51 to 72,
            64 to 83,
            71 to 91,
            78 to 96
        ),
        snakes = linkedMapOf(
            17 to 7,
            47 to 26,
            56 to 37,
            62 to 19,
            73 to 52,
            87 to 32,
            94 to 75,
            97 to 79
        )
    )

    val vipersDen = SnakesBoardPreset(
        theme = SnakesBoardTheme.VIPERS_DEN,
        ladders = linkedMapOf(
            3 to 38,
            11 to 49,
            22 to 58,
            35 to 74,
            44 to 82,
            59 to 88,
            68 to 93
        ),
        snakes = linkedMapOf(
            29 to 9,
            46 to 15,
            55 to 25,
            63 to 18,
            77 to 42,
            84 to 51,
            91 to 61,
            95 to 72,
            99 to 41
        )
    )

    fun forTheme(theme: SnakesBoardTheme): SnakesBoardPreset = when (theme) {
        SnakesBoardTheme.CLASSIC_HERITAGE -> classicHeritage
        SnakesBoardTheme.ESPRESSO_ROYAL -> espressoRoyal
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
    val boardTheme: SnakesBoardTheme = SnakesBoardTheme.ESPRESSO_ROYAL,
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
    val selectedTheme: SnakesBoardTheme = SnakesBoardTheme.ESPRESSO_ROYAL,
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
        get() = localThemeOverride ?: room?.meta?.boardTheme ?: SnakesBoardTheme.ESPRESSO_ROYAL
}

/**
 * Shared preference holder for default Snakes & Ladders board theme.
 */
object SnakesBoardThemePrefs {
    private const val PREFS_NAME = "morgan_snakes_prefs"
    private const val KEY_THEME = "snakes_board_theme"

    private val _selectedTheme = MutableStateFlow(SnakesBoardTheme.ESPRESSO_ROYAL)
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
