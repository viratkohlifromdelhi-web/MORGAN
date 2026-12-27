package com.example.chess

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ChessSide(val wire: String, val label: String) {
    WHITE("WHITE", "White"),
    BLACK("BLACK", "Black");

    val opposite: ChessSide
        get() = if (this == WHITE) BLACK else WHITE

    companion object {
        fun fromWire(raw: String?): ChessSide =
            if (raw.equals("BLACK", ignoreCase = true)) BLACK else WHITE
    }
}

enum class ChessPreferredSide(val wire: String, val label: String) {
    WHITE("WHITE", "White"),
    RANDOM("RANDOM", "Random"),
    BLACK("BLACK", "Black")
}

enum class ChessPieceType(val wire: String, val sanLetter: String, val materialValue: Int, val uciPromo: String) {
    KING("KING", "K", 0, "k"),
    QUEEN("QUEEN", "Q", 9, "q"),
    ROOK("ROOK", "R", 5, "r"),
    BISHOP("BISHOP", "B", 3, "b"),
    KNIGHT("KNIGHT", "N", 3, "n"),
    PAWN("PAWN", "", 1, "p");

    companion object {
        fun fromUciPromo(raw: String?): ChessPieceType = when (raw?.lowercase()) {
            "r" -> ROOK
            "b" -> BISHOP
            "n" -> KNIGHT
            else -> QUEEN
        }
    }
}

@Immutable
data class ChessPieceInfo(
    val type: ChessPieceType,
    val side: ChessSide
)

@Immutable
data class LegalTarget(
    val toSquare: String,
    val isCapture: Boolean,
    val isPromotion: Boolean,
    val isCastle: Boolean,
    val isEnPassant: Boolean,
    val uciMove: String
)

@Immutable
data class ChessMoveResult(
    val newFen: String,
    val positionKey: String,
    val uci: String,
    val san: String,
    val isCapture: Boolean,
    val isCastle: Boolean,
    val isEnPassant: Boolean,
    val isPromotion: Boolean,
    val isCheck: Boolean,
    val checkedKingSquare: String?,
    val eventType: String,
    val gameOutcome: String
)

@Immutable
data class CapturedMaterialSummary(
    val capturedByWhite: List<ChessPieceType> = emptyList(),
    val capturedByBlack: List<ChessPieceType> = emptyList(),
    val whiteAdvantage: Int = 0,
    val blackAdvantage: Int = 0
)

enum class ChessTimeControl(
    val wire: String,
    val label: String,
    val initialMs: Long,
    val incrementMs: Long
) {
    UNLIMITED("UNLIMITED", "Unlimited", 0L, 0L),
    BLITZ_3_0("BLITZ_3_0", "3+0", 180_000L, 0L),
    BLITZ_5_0("BLITZ_5_0", "5+0", 300_000L, 0L),
    RAPID_10_0("RAPID_10_0", "10+0", 600_000L, 0L),
    RAPID_10_5("RAPID_10_5", "10+5", 600_000L, 5_000L),
    RAPID_20_5("RAPID_20_5", "20+5", 1_200_000L, 5_000L);

    val isTimed: Boolean get() = initialMs > 0L
    val isUnlimited: Boolean get() = initialMs <= 0L
    val pillLabel: String get() = if (isUnlimited) "∞ Unlimited" else label

    companion object {
        fun fromWire(raw: String?): ChessTimeControl {
            val clean = raw?.trim().orEmpty()
            if (clean.equals("BLITZ_3_2", ignoreCase = true)) return BLITZ_3_0
            return entries.firstOrNull {
                it.wire.equals(clean, ignoreCase = true) || it.label.equals(clean, ignoreCase = true)
            } ?: RAPID_10_5
        }
    }
}

enum class ChessBoardTheme(
    val wire: String,
    val label: String,
    val subtitle: String,
    val lightSquare: Color,
    val darkSquare: Color,
    val frameOuter: Color,
    val frameHairline: Color,
    val coordOnLight: Color,
    val coordOnDark: Color
) {
    TOURNAMENT_GREEN(
        wire = "TOURNAMENT_GREEN",
        label = "Classic Green",
        subtitle = "Tournament cream & sage green (Neo)",
        lightSquare = Color(0xFFEEEED2),
        darkSquare = Color(0xFF769656),
        frameOuter = Color(0xFF283320),
        frameHairline = Color(0xFF769656),
        coordOnLight = Color(0xFF769656),
        coordOnDark = Color(0xFFEEEED2)
    ),
    ESPRESSO_WALNUT(
        wire = "ESPRESSO_WALNUT",
        label = "Espresso Walnut",
        subtitle = "Warm parchment & walnut grain",
        lightSquare = Color(0xFFE8D8C3),
        darkSquare = Color(0xFF8C5E42),
        frameOuter = Color(0xFF2A211C),
        frameHairline = Color(0xFFE2B866),
        coordOnLight = Color(0xFF6B4229),
        coordOnDark = Color(0xFFF3E7D5)
    ),
    MATCHA_TOURNAMENT(
        wire = "MATCHA_TOURNAMENT",
        label = "Matcha Tournament",
        subtitle = "Editorial green & ivory cream",
        lightSquare = Color(0xFFEEEBD8),
        darkSquare = Color(0xFF4E7A5B),
        frameOuter = Color(0xFF1C3024),
        frameHairline = Color(0xFFD9C79E),
        coordOnLight = Color(0xFF395E44),
        coordOnDark = Color(0xFFF3F1E2)
    ),
    ROYAL_SLATE(
        wire = "ROYAL_SLATE",
        label = "Royal Slate",
        subtitle = "Crisp mist & architectural slate",
        lightSquare = Color(0xFFE3E8EE),
        darkSquare = Color(0xFF586E85),
        frameOuter = Color(0xFF1E2732),
        frameHairline = Color(0xFFAABBD0),
        coordOnLight = Color(0xFF3E5266),
        coordOnDark = Color(0xFFEEF3F8)
    );

    val displayName: String
        get() = label

    companion object {
        fun fromWire(raw: String?): ChessBoardTheme =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: TOURNAMENT_GREEN
    }
}

enum class ChessRoomStatus(val wire: String) {
    WAITING("waiting"),
    PLAYING("playing"),
    FINISHED("finished"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): ChessRoomStatus =
            entries.firstOrNull { it.wire.equals(raw, ignoreCase = true) } ?: WAITING
    }
}

@Immutable
data class ChessPlayer(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val side: String = ChessSide.WHITE.wire,
    val joinedAt: Long = 0L
) {
    val sideEnum: ChessSide get() = ChessSide.fromWire(side)
    val bestName: String
        get() = displayName.trim().ifBlank { username.trim().ifBlank { "Player" } }
}

enum class ChessPendingOfferType(val wire: String) {
    DRAW("DRAW"),
    RESIGN("RESIGN");

    companion object {
        fun fromWire(raw: String?): ChessPendingOfferType? = when {
            raw.equals("DRAW", ignoreCase = true) -> DRAW
            raw.equals("RESIGN", ignoreCase = true) -> RESIGN
            else -> null
        }
    }
}

@Immutable
data class ChessPendingOffer(
    val type: String = ChessPendingOfferType.DRAW.wire,
    val offeredByUid: String = "",
    val offeredByName: String = "",
    val offerId: String = "",
    val createdAt: Long = 0L
) {
    val typeEnum: ChessPendingOfferType? get() = ChessPendingOfferType.fromWire(type)
    val isDraw: Boolean get() = typeEnum == ChessPendingOfferType.DRAW
    val isResign: Boolean get() = typeEnum == ChessPendingOfferType.RESIGN
    val isValid: Boolean get() = typeEnum != null && offeredByUid.isNotBlank() && offerId.isNotBlank()
}

@Immutable
data class ChessOfferResponse(
    val status: String = "",
    val type: String = "",
    val byUid: String = "",
    val byName: String = "",
    val seq: String = "",
    val createdAt: Long = 0L
)

@Immutable
data class ChessLastMove(
    val from: String = "",
    val to: String = "",
    val promotion: String? = null,
    val byUid: String = "",
    val moveSeq: Int = 0
)

@Immutable
data class ChessGameState(
    val phase: String = ChessRoomStatus.WAITING.wire,
    val fen: String = ChessEngineHelper.INITIAL_FEN,
    val turnSide: String = ChessSide.WHITE.wire,
    val whiteUid: String = "",
    val blackUid: String = "",
    val moveSeq: Int = 0,
    val lastMoveUci: String = "",
    val lastMoveSan: String = "",
    val lastMoveEvent: String = "MOVE",
    val lastMove: ChessLastMove? = null,
    val checkedKingSquare: String = "",
    val moveHistorySan: List<String> = emptyList(),
    val fenHistory: List<String> = emptyList(),
    val whiteTimeMs: Long = 0L,
    val blackTimeMs: Long = 0L,
    val incrementMs: Long = 0L,
    val isUnlimited: Boolean = false,
    val timeControlLabel: String = "",
    val turnStartedAt: Long = 0L,
    val lastTurnStartedAt: Long = 0L,
    val drawOfferByUid: String = "",
    val pendingOffer: ChessPendingOffer? = null,
    val lastOfferResponse: ChessOfferResponse? = null,
    val winnerUid: String = "",
    val winnerSide: String = "",
    val resultReason: String = "",
    val endReason: String = "",
    val rematchReady: Map<String, Boolean> = emptyMap()
) {
    val phaseEnum: ChessRoomStatus get() = ChessRoomStatus.fromWire(phase)
    val turnSideEnum: ChessSide get() = ChessSide.fromWire(turnSide)
    val effectiveTurnStartedAt: Long get() = if (lastTurnStartedAt > 0L) lastTurnStartedAt else turnStartedAt
    val lastMoveFrom: String? get() = lastMove?.from?.takeIf { it.length == 2 } ?: lastMoveUci.takeIf { it.length >= 4 }?.substring(0, 2)
    val lastMoveTo: String? get() = lastMove?.to?.takeIf { it.length == 2 } ?: lastMoveUci.takeIf { it.length >= 4 }?.substring(2, 4)
}

@Immutable
data class ChessRoomMeta(
    val roomCode: String = "",
    val hostUid: String = "",
    val status: String = ChessRoomStatus.WAITING.wire,
    val timeControl: String = ChessTimeControl.RAPID_10_5.wire,
    val boardTheme: String = ChessBoardTheme.TOURNAMENT_GREEN.wire,
    val createdAt: Long = 0L,
    val lastActivityAt: Long = 0L,
    val closedReason: String = "",
    val isLocalPassAndPlay: Boolean = false,
    val autoFlipLocal: Boolean = true,
    val hasCustomSeatOrder: Boolean = false,
    val firstTurnMode: String = "SEAT_ORDER",
    val lastSeatChange: com.example.games.RoomSeatChangeEvent? = null
) {
    val statusEnum: ChessRoomStatus get() = ChessRoomStatus.fromWire(status)
    val timeControlEnum: ChessTimeControl get() = ChessTimeControl.fromWire(timeControl)
    val boardThemeEnum: ChessBoardTheme get() = ChessBoardTheme.fromWire(boardTheme)
}

@Immutable
data class ChessChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val stickerId: String = "",
    val replyToMessageId: String = "",
    val replyToSenderName: String = "",
    val replyToText: String = "",
    val isSystem: Boolean = false,
    val timestamp: Long = 0L
)

@Immutable
data class ChessReaction(
    val uid: String = "",
    val emoji: String = "",
    val timestamp: Long = 0L
)

@Immutable
data class ChessRoom(
    val meta: ChessRoomMeta = ChessRoomMeta(),
    val players: Map<String, ChessPlayer> = emptyMap(),
    val connected: Map<String, Boolean> = emptyMap(),
    val game: ChessGameState = ChessGameState(),
    val reactions: Map<String, ChessReaction> = emptyMap(),
    val chat: List<ChessChatMessage> = emptyList()
) {
    val whitePlayer: ChessPlayer?
        get() = players.values.firstOrNull { it.sideEnum == ChessSide.WHITE }

    val blackPlayer: ChessPlayer?
        get() = players.values.firstOrNull { it.sideEnum == ChessSide.BLACK }

    fun playerForSide(side: ChessSide): ChessPlayer? =
        players.values.firstOrNull { it.sideEnum == side }

    fun resolvedWhiteUid(): String = game.whiteUid.ifBlank { whitePlayer?.uid.orEmpty() }

    fun resolvedBlackUid(): String = game.blackUid.ifBlank { blackPlayer?.uid.orEmpty() }

    fun mySideOrNull(uid: String): ChessSide? {
        if (uid.isBlank()) return null
        val wUid = resolvedWhiteUid()
        val bUid = resolvedBlackUid()
        return when {
            wUid.isNotBlank() && uid == wUid -> ChessSide.WHITE
            bUid.isNotBlank() && uid == bUid -> ChessSide.BLACK
            else -> players[uid]?.sideEnum
        }
    }

    fun mySide(uid: String): ChessSide =
        mySideOrNull(uid) ?: ChessSide.WHITE
}

@Immutable
data class ChessOpenRoomSummary(
    val roomCode: String,
    val hostName: String,
    val hostSide: ChessSide,
    val timeControl: ChessTimeControl,
    val boardTheme: ChessBoardTheme,
    val createdAt: Long
)

@Immutable
data class ChessLobbyUiState(
    val selectedTimeControl: ChessTimeControl = ChessTimeControl.RAPID_10_5,
    val selectedTheme: ChessBoardTheme = ChessBoardTheme.TOURNAMENT_GREEN,
    val preferredSide: ChessPreferredSide = ChessPreferredSide.WHITE,
    val joinCodeInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val openRooms: List<ChessOpenRoomSummary> = emptyList()
)

@Immutable
data class ChessUiState(
    val activeRoomCode: String? = null,
    val room: ChessRoom? = null,
    val isLoadingRoom: Boolean = false,
    val roomMissingConfirmed: Boolean = false,
    val isMoveCommitInFlight: Boolean = false,
    val isOfferActionInFlight: Boolean = false,
    val errorMessage: String? = null
)

object ChessBoardThemePrefs {
    private const val PREFS = "morgan_chess_prefs"
    private const val KEY_THEME = "chess_board_theme"
    private const val KEY_MIGRATED_NEO_DEFAULT = "chess_theme_neo_v1_default"

    private val _selectedTheme = MutableStateFlow(ChessBoardTheme.TOURNAMENT_GREEN)
    val selectedTheme: StateFlow<ChessBoardTheme> = _selectedTheme.asStateFlow()

    fun init(context: Context) {
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }.getOrNull()
        if (prefs != null && !prefs.getBoolean(KEY_MIGRATED_NEO_DEFAULT, false)) {
            prefs.edit()
                .putString(KEY_THEME, ChessBoardTheme.TOURNAMENT_GREEN.wire)
                .putBoolean(KEY_MIGRATED_NEO_DEFAULT, true)
                .apply()
            _selectedTheme.value = ChessBoardTheme.TOURNAMENT_GREEN
            return
        }
        val raw = runCatching { prefs?.getString(KEY_THEME, null) }.getOrNull()
        _selectedTheme.value = ChessBoardTheme.fromWire(raw)
    }

    fun selectTheme(context: Context, theme: ChessBoardTheme) {
        _selectedTheme.value = theme
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_THEME, theme.wire)
                .putBoolean(KEY_MIGRATED_NEO_DEFAULT, true)
                .apply()
        }
    }
}
