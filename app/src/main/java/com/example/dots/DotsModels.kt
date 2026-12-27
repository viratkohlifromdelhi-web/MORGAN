package com.example.dots

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DotsGridSize(
    val wire: String,
    val label: String,
    val rows: Int,
    val cols: Int
) {
    QUICK_4X4("QUICK_4X4", "Quick 4×4", 4, 4),
    CLASSIC_5X5("CLASSIC_5X5", "Classic 5×5", 5, 5),
    MEGA_6X6("MEGA_6X6", "Mega 6×6", 6, 6);

    val totalBoxes: Int get() = rows * cols
    val totalEdges: Int get() = (rows + 1) * cols + rows * (cols + 1)
    val shortBadge: String get() = "${rows}×${cols}"

    companion object {
        fun fromWire(raw: String?): DotsGridSize =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: CLASSIC_5X5
    }
}

enum class DotsBoardTheme(
    val wire: String,
    val label: String,
    val subtitle: String,
    val paperBg: Color,
    val frameBorder: Color,
    val guideLine: Color,
    val dotFill: Color,
    val dotBorder: Color,
    val boxFillAlpha: Float,
    val monogramTextOnDark: Boolean
) {
    ESPRESSO_NOTEBOOK(
        wire = "ESPRESSO_NOTEBOOK",
        label = "Espresso Notebook",
        subtitle = "Deep espresso paper & ivory pegs",
        paperBg = Color(0xFF1B1714),
        frameBorder = Color(0xFF3A2F27),
        guideLine = Color(0x1EF5F0E6),
        dotFill = Color(0xFFEDE3D2),
        dotBorder = Color(0xFF8C7A68),
        boxFillAlpha = 0.28f,
        monogramTextOnDark = true
    ),
    OAT_PAPER_GRID(
        wire = "OAT_PAPER_GRID",
        label = "Oat Paper Grid",
        subtitle = "Warm cream stationery & charcoal ink",
        paperBg = Color(0xFFF7F3EB),
        frameBorder = Color(0xFFD5C8B5),
        guideLine = Color(0x1F2B241E),
        dotFill = Color(0xFF2B241E),
        dotBorder = Color(0xFF6B5D52),
        boxFillAlpha = 0.24f,
        monogramTextOnDark = false
    ),
    MATCHA_PARLOR(
        wire = "MATCHA_PARLOR",
        label = "Matcha Parlor",
        subtitle = "Velvet forest felt & champagne brass",
        paperBg = Color(0xFF14241E),
        frameBorder = Color(0xFF2D4B3E),
        guideLine = Color(0x22E2B866),
        dotFill = Color(0xFFE2B866),
        dotBorder = Color(0xFF735B2B),
        boxFillAlpha = 0.30f,
        monogramTextOnDark = true
    );

    companion object {
        fun fromWire(raw: String?): DotsBoardTheme =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: ESPRESSO_NOTEBOOK
    }
}

enum class DotsRoomStatus(val wire: String) {
    WAITING("waiting"),
    PLAYING("playing"),
    FINISHED("finished"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): DotsRoomStatus =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: WAITING
    }
}

val DOTS_SEAT_HEX_PALETTE = listOf(
    "#E06D44", // Terracotta
    "#4AA97C", // Sage
    "#EAB308", // Imperial Gold
    "#E05A8D"  // Rose Coral
)

fun parseDotsColor(hex: String, fallbackIndex: Int = 0): Color {
    val clean = hex.trim().removePrefix("#")
    return runCatching {
        Color(android.graphics.Color.parseColor("#$clean"))
    }.getOrElse {
        Color(android.graphics.Color.parseColor(DOTS_SEAT_HEX_PALETTE[fallbackIndex.coerceIn(0, 3)]))
    }
}

@Immutable
data class DotsPlayer(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val seatIndex: Int = 0,
    val colorHex: String = DOTS_SEAT_HEX_PALETTE[0],
    val initial: String = "P"
) {
    val bestName: String
        get() = displayName.trim().ifBlank { username.trim().ifBlank { "Player" } }

    val color: Color
        get() = parseDotsColor(colorHex, seatIndex)
}

@Immutable
data class DotsGameState(
    val phase: String = DotsRoomStatus.WAITING.wire,
    val currentTurnUid: String = "",
    val moveSeq: Int = 0,
    val edges: Map<String, String> = emptyMap(),
    val boxes: Map<String, String> = emptyMap(),
    val scores: Map<String, Int> = emptyMap(),
    val lastEdgeKey: String = "",
    val lastMoveUid: String = "",
    val lastClaimedBoxes: List<String> = emptyList(),
    val currentChainCount: Int = 0,
    val turnStartedAt: Long = 0L,
    val turnExpiresAt: Long = 0L,
    val winnerUids: List<String> = emptyList(),
    val rematchReady: Map<String, Boolean> = emptyMap(),
    val roundNumber: Int = 1
) {
    val phaseEnum: DotsRoomStatus get() = DotsRoomStatus.fromWire(phase)
}

@Immutable
data class DotsRoomMeta(
    val roomCode: String = "",
    val hostUid: String = "",
    val status: String = DotsRoomStatus.WAITING.wire,
    val gridSize: String = DotsGridSize.CLASSIC_5X5.wire,
    val boardTheme: String = DotsBoardTheme.ESPRESSO_NOTEBOOK.wire,
    val maxPlayers: Int = 2,
    val createdAt: Long = 0L,
    val lastActivityAt: Long = 0L,
    val closedReason: String = "",
    val isLocalPassAndPlay: Boolean = false
) {
    val statusEnum: DotsRoomStatus get() = DotsRoomStatus.fromWire(status)
    val gridSizeEnum: DotsGridSize get() = DotsGridSize.fromWire(gridSize)
    val boardThemeEnum: DotsBoardTheme get() = DotsBoardTheme.fromWire(boardTheme)
}

@Immutable
data class DotsChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val stickerId: String = "",
    val isSystem: Boolean = false,
    val timestamp: Long = 0L
)

@Immutable
data class DotsReaction(
    val uid: String = "",
    val emoji: String = "",
    val timestamp: Long = 0L
)

@Immutable
data class DotsRoom(
    val meta: DotsRoomMeta = DotsRoomMeta(),
    val players: Map<String, DotsPlayer> = emptyMap(),
    val connected: Map<String, Boolean> = emptyMap(),
    val game: DotsGameState = DotsGameState(),
    val reactions: Map<String, DotsReaction> = emptyMap(),
    val chat: List<DotsChatMessage> = emptyList()
) {
    val orderedPlayers: List<DotsPlayer>
        get() = players.values.sortedBy { it.seatIndex }
    val connectedUids: Set<String>
        get() = connected.filterValues { it }.keys
}

@Immutable
data class DotsOpenRoomSummary(
    val roomCode: String,
    val hostName: String,
    val gridSize: DotsGridSize,
    val playerCount: Int,
    val maxPlayers: Int,
    val createdAt: Long
)

@Immutable
data class DotsLobbyUiState(
    val selectedGridSize: DotsGridSize = DotsGridSize.CLASSIC_5X5,
    val selectedMaxPlayers: Int = 2,
    val selectedTheme: DotsBoardTheme = DotsBoardTheme.ESPRESSO_NOTEBOOK,
    val joinCodeInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val openRooms: List<DotsOpenRoomSummary> = emptyList()
)

@Immutable
data class DotsUiState(
    val activeRoomCode: String? = null,
    val room: DotsRoom? = null,
    val isLoadingRoom: Boolean = false,
    val isSubmittingEdge: Boolean = false,
    val roomMissingConfirmed: Boolean = false,
    val errorMessage: String? = null
)

object DotsBoardThemePrefs {
    private const val PREFS = "morgan_dots_prefs"
    private const val KEY_THEME = "dots_board_theme"

    private val _selectedTheme = MutableStateFlow(DotsBoardTheme.ESPRESSO_NOTEBOOK)
    val selectedTheme: StateFlow<DotsBoardTheme> = _selectedTheme.asStateFlow()

    fun init(context: Context) {
        val raw = runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_THEME, null)
        }.getOrNull()
        _selectedTheme.value = DotsBoardTheme.fromWire(raw)
    }

    fun selectTheme(context: Context, theme: DotsBoardTheme) {
        _selectedTheme.value = theme
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_THEME, theme.wire)
                .apply()
        }
    }
}

/**
 * Pure Dots & Boxes edge validation and box-completion engine.
 */
object DotsRulesEngine {
    fun allEdgeKeys(grid: DotsGridSize): List<String> {
        val keys = ArrayList<String>(grid.totalEdges)
        for (r in 0..grid.rows) {
            for (c in 0 until grid.cols) {
                keys.add("h_${r}_${c}")
            }
        }
        for (r in 0 until grid.rows) {
            for (c in 0..grid.cols) {
                keys.add("v_${r}_${c}")
            }
        }
        return keys
    }

    fun isValidEdgeKey(edgeKey: String, grid: DotsGridSize): Boolean {
        val parts = edgeKey.split("_")
        if (parts.size != 3) return false
        val r = parts[1].toIntOrNull() ?: return false
        val c = parts[2].toIntOrNull() ?: return false
        return when (parts[0]) {
            "h" -> r in 0..grid.rows && c in 0 until grid.cols
            "v" -> r in 0 until grid.rows && c in 0..grid.cols
            else -> false
        }
    }

    fun findCompletedBoxesForEdge(
        edgeKey: String,
        updatedEdges: Map<String, String>,
        existingBoxes: Map<String, String>,
        grid: DotsGridSize
    ): List<String> {
        val parts = edgeKey.split("_")
        if (parts.size != 3) return emptyList()
        val kind = parts[0]
        val r = parts[1].toIntOrNull() ?: return emptyList()
        val c = parts[2].toIntOrNull() ?: return emptyList()

        val candidates = mutableListOf<Pair<Int, Int>>()
        if (kind == "h") {
            if (r > 0) candidates.add((r - 1) to c)
            if (r < grid.rows) candidates.add(r to c)
        } else if (kind == "v") {
            if (c > 0) candidates.add(r to (c - 1))
            if (c < grid.cols) candidates.add(r to c)
        }

        val completed = mutableListOf<String>()
        for ((br, bc) in candidates) {
            val boxKey = "b_${br}_${bc}"
            if (existingBoxes.containsKey(boxKey)) continue
            val top = updatedEdges.containsKey("h_${br}_${bc}")
            val bottom = updatedEdges.containsKey("h_${br + 1}_${bc}")
            val left = updatedEdges.containsKey("v_${br}_${bc}")
            val right = updatedEdges.containsKey("v_${br}_${bc + 1}")
            if (top && bottom && left && right) {
                completed.add(boxKey)
            }
        }
        return completed
    }

    fun pickSmartAutoEdge(
        edges: Map<String, String>,
        boxes: Map<String, String>,
        grid: DotsGridSize
    ): String? {
        val openEdges = allEdgeKeys(grid).filter { !edges.containsKey(it) }
        if (openEdges.isEmpty()) return null

        // Priority 1: complete a 4th side immediately
        for (edge in openEdges) {
            val testEdges = HashMap<String, String>(edges.size + 1).apply {
                putAll(edges)
                put(edge, "_")
            }
            if (findCompletedBoxesForEdge(edge, testEdges, boxes, grid).isNotEmpty()) {
                return edge
            }
        }

        // Priority 2: pick an edge that doesn't create a 3-sided giveaway box
        val safeEdges = openEdges.filter { edge ->
            val parts = edge.split("_")
            if (parts.size != 3) return@filter true
            val kind = parts[0]
            val r = parts[1].toIntOrNull() ?: return@filter true
            val c = parts[2].toIntOrNull() ?: return@filter true
            val adj = mutableListOf<Pair<Int, Int>>()
            if (kind == "h") {
                if (r > 0) adj.add((r - 1) to c)
                if (r < grid.rows) adj.add(r to c)
            } else {
                if (c > 0) adj.add(r to (c - 1))
                if (c < grid.cols) adj.add(r to c)
            }
            adj.none { (br, bc) ->
                var sidesAfter = 1
                if (edges.containsKey("h_${br}_${bc}") && edge != "h_${br}_${bc}") sidesAfter++
                if (edges.containsKey("h_${br + 1}_${bc}") && edge != "h_${br + 1}_${bc}") sidesAfter++
                if (edges.containsKey("v_${br}_${bc}") && edge != "v_${br}_${bc}") sidesAfter++
                if (edges.containsKey("v_${br}_${bc + 1}") && edge != "v_${br}_${bc + 1}") sidesAfter++
                sidesAfter == 3
            }
        }
        return (safeEdges.firstOrNull() ?: openEdges.firstOrNull())
    }
}
