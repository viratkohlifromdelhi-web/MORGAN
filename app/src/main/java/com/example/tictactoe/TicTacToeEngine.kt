package com.example.tictactoe

import kotlin.math.abs

/**
 * Pure Kotlin Tic Tac Toe engine supporting classic 3×3 and tactical 5×5 boards,
 * continuous multi-round series (5 / 10 / 15 / 20 / 25 rounds), fair alternating starters,
 * exact win-line detection, and deterministic seat/color validation.
 *
 * ZERO Android or Firebase imports so unit tests execute purely on the JVM.
 */

const val TTT_EMPTY_CHAR: Char = ' '
const val TTT_DEFAULT_X_COLOR_HEX: String = "#D71921" // Nothing Signal Red
const val TTT_DEFAULT_O_COLOR_HEX: String = "#141416" // Obsidian (light mode default)

val TTT_COLOR_SWATCHES: List<Pair<String, String>> = listOf(
    "Signal Red" to "#D71921",
    "Obsidian" to "#141416",
    "Cobalt" to "#2563EB",
    "Emerald" to "#059669",
    "Amber" to "#D97706",
    "Violet" to "#7C3AED",
    "Slate" to "#475569",
    "Chalk" to "#FFFFFF"
)

enum class TicTacToeBoardSize(
    val size: Int,
    val defaultWinLength: Int,
    val label: String,
    val shortBadge: String,
    val allowedWinLengths: List<Int>
) {
    THREE(3, 3, "3×3 Classic", "3×3", listOf(3)),
    FIVE(5, 4, "5×5 Tactical", "5×5", listOf(4, 5, 3));

    val cellCount: Int get() = size * size

    companion object {
        fun fromInt(value: Int): TicTacToeBoardSize =
            if (value == 5) FIVE else THREE
    }
}

enum class TicTacToeSeriesLength(val rounds: Int, val label: String) {
    FIVE(5, "5"),
    TEN(10, "10"),
    FIFTEEN(15, "15"),
    TWENTY(20, "20"),
    TWENTY_FIVE(25, "25");

    companion object {
        fun fromInt(value: Int): TicTacToeSeriesLength =
            entries.firstOrNull { it.rounds == value } ?: TEN
    }
}

enum class TicTacToePhase(val wire: String) {
    WAITING("WAITING"),
    PLAYING("PLAYING"),
    ROUND_OVER("ROUND_OVER"),
    FINISHED("FINISHED"),
    DRAW("DRAW"),
    RESIGNED("RESIGNED");

    val isSeriesOver: Boolean
        get() = this == FINISHED || this == DRAW || this == RESIGNED

    /**
     * Strictly lowercase RTDB `meta/status` value complying with `database.rules.json`:
     * `'waiting' | 'playing' | 'finished' | 'closed'`.
     */
    fun toMetaStatusLowercase(): String = when (this) {
        WAITING -> "waiting"
        PLAYING, ROUND_OVER -> "playing"
        FINISHED, DRAW, RESIGNED -> "finished"
    }

    companion object {
        fun fromWire(raw: String?): TicTacToePhase =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: WAITING
    }
}

enum class TicTacToeDifficulty(val wire: String, val label: String) {
    CASUAL("CASUAL", "Casual"),
    CLUB("CLUB", "Club"),
    MASTER("MASTER", "Master");

    companion object {
        fun fromWire(raw: String?): TicTacToeDifficulty =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: CLUB
    }
}

enum class TicTacToeFirstTurnMode(val wire: String, val label: String) {
    RANDOM("RANDOM", "Random"),
    X_FIRST("X_FIRST", "X First");

    fun toggled(): TicTacToeFirstTurnMode = if (this == RANDOM) X_FIRST else RANDOM

    companion object {
        fun fromWire(raw: String?): TicTacToeFirstTurnMode =
            if (raw.equals(X_FIRST.wire, ignoreCase = true)) X_FIRST else RANDOM
    }
}

enum class TicTacToeSymbol(
    val ch: Char,
    val wire: String,
    val label: String
) {
    X('X', "X", "X"),
    O('O', "O", "O");

    val opposite: TicTacToeSymbol
        get() = if (this == X) O else X

    companion object {
        fun fromWire(raw: String?): TicTacToeSymbol =
            if (raw?.trim().equals("O", ignoreCase = true)) O else X

        fun fromChar(ch: Char): TicTacToeSymbol? = when (ch) {
            'X', 'x' -> X
            'O', 'o' -> O
            else -> null
        }
    }
}

data class TicTacToeRoundRecord(
    val round: Int,
    val winner: String, // "X" | "O" | "DRAW"
    val moves: Int,
    val winCells: List<Int> = emptyList(),
    val starter: String = "X"
)

data class TicTacToeSeriesState(
    val phase: TicTacToePhase = TicTacToePhase.WAITING,
    val boardSize: Int = 3,
    val winLength: Int = 3,
    val totalRounds: Int = 10,
    val currentRound: Int = 1,
    val board: String = TicTacToeEngine.emptyBoard(3),
    val xUid: String = "",
    val oUid: String = "",
    val xColorHex: String = TTT_DEFAULT_X_COLOR_HEX,
    val oColorHex: String = TTT_DEFAULT_O_COLOR_HEX,
    val round1Starter: TicTacToeSymbol = TicTacToeSymbol.X,
    val turn: TicTacToeSymbol = TicTacToeSymbol.X,
    val moveSeq: Int = 0,
    val xWins: Int = 0,
    val oWins: Int = 0,
    val draws: Int = 0,
    val roundHistory: List<TicTacToeRoundRecord> = emptyList(),
    val winningLine: List<Int> = emptyList(),
    val lastMoveIndex: Int = -1,
    val roundEndedAtMs: Long = 0L,
    val seriesWinnerUid: String = ""
) {
    val boardSizeEnum: TicTacToeBoardSize
        get() = TicTacToeBoardSize.fromInt(boardSize)

    val ruleBadge: String
        get() = "${boardSizeEnum.shortBadge} • $winLength-IN-ROW"

    fun uidFor(symbol: TicTacToeSymbol): String = if (symbol == TicTacToeSymbol.X) xUid else oUid

    fun symbolFor(uid: String): TicTacToeSymbol? = when {
        uid.isBlank() -> null
        uid == xUid -> TicTacToeSymbol.X
        uid == oUid -> TicTacToeSymbol.O
        else -> null
    }
}

sealed class TicTacToeMoveResult {
    data class Applied(
        val state: TicTacToeSeriesState,
        val placedSymbol: TicTacToeSymbol,
        val cellIndex: Int,
        val roundEnded: Boolean,
        val seriesEnded: Boolean,
        val roundWinner: String?, // "X" | "O" | "DRAW" | null
        val winLine: List<Int>
    ) : TicTacToeMoveResult()

    data class Rejected(val reason: String) : TicTacToeMoveResult()
}

data class TicTacToeWinInfo(
    val winner: TicTacToeSymbol,
    val line: List<Int>
)

data class TicTacToeSeriesSummary(
    val winnerSymbol: String, // "X" | "O" | "DRAW"
    val winnerUid: String,
    val isTied: Boolean,
    val xWins: Int,
    val oWins: Int,
    val draws: Int,
    val totalRounds: Int,
    val completedRounds: Int,
    val longestXStreak: Int,
    val longestOStreak: Int,
    val quickestWinMoves: Int,
    val quickestWinSymbol: String,
    val xOpenerWins: Int,
    val xOpenerGames: Int,
    val oOpenerWins: Int,
    val oOpenerGames: Int,
    val xOpenerWinRatePct: Int,
    val oOpenerWinRatePct: Int,
    val leadChanges: Int,
    val clutchDeciderRound: Int?
) {
    val longestStreakOverall: Int
        get() = maxOf(longestXStreak, longestOStreak)
}

object TicTacToeEngine {
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val lineCache = HashMap<Int, List<List<Int>>>()

    fun emptyBoard(boardSize: Int): String {
        val safe = if (boardSize == 5) 5 else 3
        return " ".repeat(safe * safe)
    }

    fun normalizeBoard(raw: String?, boardSize: Int): String {
        val cellCount = (if (boardSize == 5) 5 else 3).let { it * it }
        if (raw.isNullOrEmpty()) return " ".repeat(cellCount)
        return buildString(cellCount) {
            for (i in 0 until cellCount) {
                val ch = raw.getOrNull(i)?.uppercaseChar() ?: TTT_EMPTY_CHAR
                append(if (ch == 'X' || ch == 'O') ch else TTT_EMPTY_CHAR)
            }
        }
    }

    fun normalizeWinLength(boardSize: Int, requested: Int): Int {
        val sizeEnum = TicTacToeBoardSize.fromInt(boardSize)
        return if (requested in sizeEnum.allowedWinLengths) requested else sizeEnum.defaultWinLength
    }

    /**
     * Fair alternating starter formula across any series length (5/10/15/20/25):
     * Odd rounds start with [round1Starter]; even rounds start with [round1Starter.opposite].
     */
    fun starterForRound(round1Based: Int, round1Starter: TicTacToeSymbol): TicTacToeSymbol {
        val safeRound = round1Based.coerceAtLeast(1)
        return if (safeRound % 2 == 1) round1Starter else round1Starter.opposite
    }

    /**
     * Precomputes and caches every contiguous horizontal, vertical, main-diagonal,
     * and anti-diagonal window of length [winLength] on a [boardSize]×[boardSize] board.
     */
    fun winningLines(boardSize: Int, winLength: Int): List<List<Int>> {
        val safeSize = if (boardSize == 5) 5 else 3
        val safeWin = normalizeWinLength(safeSize, winLength)
        val cacheKey = safeSize * 10 + safeWin
        synchronized(lineCache) {
            lineCache[cacheKey]?.let { return it }
            val result = ArrayList<List<Int>>()
            val dirs = arrayOf(
                intArrayOf(0, 1),   // Horizontal
                intArrayOf(1, 0),   // Vertical
                intArrayOf(1, 1),   // Main diagonal
                intArrayOf(1, -1)   // Anti-diagonal
            )
            for (r in 0 until safeSize) {
                for (c in 0 until safeSize) {
                    for (dir in dirs) {
                        val dr = dir[0]
                        val dc = dir[1]
                        val endR = r + dr * (safeWin - 1)
                        val endC = c + dc * (safeWin - 1)
                        if (endR in 0 until safeSize && endC in 0 until safeSize) {
                            val line = ArrayList<Int>(safeWin)
                            for (k in 0 until safeWin) {
                                line.add((r + dr * k) * safeSize + (c + dc * k))
                            }
                            result.add(line)
                        }
                    }
                }
            }
            lineCache[cacheKey] = result
            return result
        }
    }

    fun detectWinner(board: String, boardSize: Int, winLength: Int): TicTacToeWinInfo? {
        val normalized = normalizeBoard(board, boardSize)
        val lines = winningLines(boardSize, winLength)
        for (line in lines) {
            val first = normalized[line[0]]
            if (first != 'X' && first != 'O') continue
            var allMatch = true
            for (i in 1 until line.size) {
                if (normalized[line[i]] != first) {
                    allMatch = false
                    break
                }
            }
            if (allMatch) {
                val symbol = TicTacToeSymbol.fromChar(first) ?: continue
                return TicTacToeWinInfo(winner = symbol, line = line)
            }
        }
        return null
    }

    fun isBoardFull(board: String): Boolean {
        for (i in board.indices) {
            val ch = board[i]
            if (ch != 'X' && ch != 'O') return false
        }
        return board.isNotEmpty()
    }

    fun legalMoves(board: String): List<Int> {
        val moves = ArrayList<Int>(board.length)
        for (i in board.indices) {
            val ch = board[i]
            if (ch != 'X' && ch != 'O') moves.add(i)
        }
        return moves
    }

    fun countMoves(board: String): Int {
        var count = 0
        for (i in board.indices) {
            val ch = board[i]
            if (ch == 'X' || ch == 'O') count++
        }
        return count
    }

    fun computeSeriesWinnerUid(
        xWins: Int,
        oWins: Int,
        xUid: String,
        oUid: String
    ): String = when {
        xWins > oWins -> xUid
        oWins > xWins -> oUid
        else -> ""
    }

    fun applyMove(
        state: TicTacToeSeriesState,
        cellIndex: Int,
        actorUid: String,
        expectedMoveSeq: Int? = null,
        nowMs: Long = 0L
    ): TicTacToeMoveResult {
        if (state.phase != TicTacToePhase.PLAYING) {
            return TicTacToeMoveResult.Rejected("Round is not currently active.")
        }
        if (expectedMoveSeq != null && state.moveSeq != expectedMoveSeq) {
            return TicTacToeMoveResult.Rejected("Board updated concurrently. Please retry.")
        }
        val expectedUid = state.uidFor(state.turn)
        if (expectedUid.isBlank() || actorUid != expectedUid) {
            return TicTacToeMoveResult.Rejected("It is not your turn.")
        }
        val safeSize = if (state.boardSize == 5) 5 else 3
        val safeWinLen = normalizeWinLength(safeSize, state.winLength)
        val board = normalizeBoard(state.board, safeSize)
        if (cellIndex !in board.indices) {
            return TicTacToeMoveResult.Rejected("Invalid cell position.")
        }
        if (board[cellIndex] != TTT_EMPTY_CHAR) {
            return TicTacToeMoveResult.Rejected("That square is already occupied.")
        }

        val placedSymbol = state.turn
        val chars = board.toCharArray()
        chars[cellIndex] = placedSymbol.ch
        val nextBoard = String(chars)
        val nextMoveSeq = (state.moveSeq + 1).coerceAtLeast(1)

        val winInfo = detectWinner(nextBoard, safeSize, safeWinLen)
        val full = winInfo == null && isBoardFull(nextBoard)
        val roundEnded = winInfo != null || full

        if (!roundEnded) {
            return TicTacToeMoveResult.Applied(
                state = state.copy(
                    boardSize = safeSize,
                    winLength = safeWinLen,
                    board = nextBoard,
                    turn = placedSymbol.opposite,
                    moveSeq = nextMoveSeq,
                    winningLine = emptyList(),
                    lastMoveIndex = cellIndex
                ),
                placedSymbol = placedSymbol,
                cellIndex = cellIndex,
                roundEnded = false,
                seriesEnded = false,
                roundWinner = null,
                winLine = emptyList()
            )
        }

        val winnerStr = winInfo?.winner?.wire ?: "DRAW"
        val winLine = winInfo?.line.orEmpty()
        val nextXWins = state.xWins + if (winInfo?.winner == TicTacToeSymbol.X) 1 else 0
        val nextOWins = state.oWins + if (winInfo?.winner == TicTacToeSymbol.O) 1 else 0
        val nextDraws = state.draws + if (full) 1 else 0
        val roundStarter = starterForRound(state.currentRound, state.round1Starter)
        val roundRecord = TicTacToeRoundRecord(
            round = state.currentRound,
            winner = winnerStr,
            moves = countMoves(nextBoard),
            winCells = winLine,
            starter = roundStarter.wire
        )
        val nextHistory = state.roundHistory.filterNot { it.round == state.currentRound } + roundRecord
        val seriesEnded = state.currentRound >= state.totalRounds
        val nextPhase = if (seriesEnded) TicTacToePhase.FINISHED else TicTacToePhase.ROUND_OVER
        val winnerUid = if (seriesEnded) {
            computeSeriesWinnerUid(nextXWins, nextOWins, state.xUid, state.oUid)
        } else {
            ""
        }

        val updated = state.copy(
            phase = nextPhase,
            boardSize = safeSize,
            winLength = safeWinLen,
            board = nextBoard,
            moveSeq = nextMoveSeq,
            xWins = nextXWins,
            oWins = nextOWins,
            draws = nextDraws,
            roundHistory = nextHistory.sortedBy { it.round },
            winningLine = winLine,
            lastMoveIndex = cellIndex,
            roundEndedAtMs = nowMs,
            seriesWinnerUid = winnerUid
        )

        return TicTacToeMoveResult.Applied(
            state = updated,
            placedSymbol = placedSymbol,
            cellIndex = cellIndex,
            roundEnded = true,
            seriesEnded = seriesEnded,
            roundWinner = winnerStr,
            winLine = winLine
        )
    }

    fun advanceToNextRound(state: TicTacToeSeriesState): TicTacToeSeriesState {
        if (state.phase != TicTacToePhase.ROUND_OVER) return state
        if (state.currentRound >= state.totalRounds) {
            return state.copy(
                phase = TicTacToePhase.FINISHED,
                seriesWinnerUid = computeSeriesWinnerUid(state.xWins, state.oWins, state.xUid, state.oUid)
            )
        }
        val nextRound = state.currentRound + 1
        val nextStarter = starterForRound(nextRound, state.round1Starter)
        return state.copy(
            phase = TicTacToePhase.PLAYING,
            currentRound = nextRound,
            board = emptyBoard(state.boardSize),
            turn = nextStarter,
            winningLine = emptyList(),
            lastMoveIndex = -1,
            roundEndedAtMs = 0L
        )
    }

    fun computeSeriesSummary(state: TicTacToeSeriesState): TicTacToeSeriesSummary =
        computeSeriesSummary(
            roundHistory = state.roundHistory,
            xWins = state.xWins,
            oWins = state.oWins,
            draws = state.draws,
            totalRounds = state.totalRounds,
            xUid = state.xUid,
            oUid = state.oUid,
            phase = state.phase,
            seriesWinnerUidOverride = state.seriesWinnerUid
        )

    fun computeSeriesSummary(
        roundHistory: List<TicTacToeRoundRecord>,
        xWins: Int,
        oWins: Int,
        draws: Int,
        totalRounds: Int,
        xUid: String,
        oUid: String,
        phase: TicTacToePhase = TicTacToePhase.FINISHED,
        seriesWinnerUidOverride: String = ""
    ): TicTacToeSeriesSummary {
        val sorted = roundHistory.sortedBy { it.round }
        var curXStreak = 0
        var curOStreak = 0
        var bestXStreak = 0
        var bestOStreak = 0
        var quickestMoves = Int.MAX_VALUE
        var quickestSymbol = ""
        var xOpenerGames = 0
        var xOpenerWins = 0
        var oOpenerGames = 0
        var oOpenerWins = 0
        var runningX = 0
        var runningO = 0
        var prevLeader = 0 // 1 = X, -1 = O, 0 = tied
        var leadChanges = 0
        var clutchRound: Int? = null

        for (r in sorted) {
            val w = r.winner.uppercase()
            val s = r.starter.uppercase()
            if (s == "X") {
                xOpenerGames++
                if (w == "X") xOpenerWins++
            } else if (s == "O") {
                oOpenerGames++
                if (w == "O") oOpenerWins++
            }

            when (w) {
                "X" -> {
                    curXStreak++
                    curOStreak = 0
                    if (curXStreak > bestXStreak) bestXStreak = curXStreak
                    runningX++
                    if (r.moves > 0 && r.moves < quickestMoves) {
                        quickestMoves = r.moves
                        quickestSymbol = "X"
                    }
                }
                "O" -> {
                    curOStreak++
                    curXStreak = 0
                    if (curOStreak > bestOStreak) bestOStreak = curOStreak
                    runningO++
                    if (r.moves > 0 && r.moves < quickestMoves) {
                        quickestMoves = r.moves
                        quickestSymbol = "O"
                    }
                }
                else -> {
                    curXStreak = 0
                    curOStreak = 0
                }
            }

            val leader = when {
                runningX > runningO -> 1
                runningO > runningX -> -1
                else -> 0
            }
            if (prevLeader != 0 && leader != 0 && leader != prevLeader) {
                leadChanges++
            }
            if (leader != 0) prevLeader = leader

            if (r.round >= totalRounds - 1 && abs(runningX - runningO) == 1 && (w == "X" || w == "O")) {
                clutchRound = r.round
            }
        }

        val resolvedWinnerUid = when {
            phase == TicTacToePhase.RESIGNED && seriesWinnerUidOverride.isNotBlank() -> seriesWinnerUidOverride
            phase == TicTacToePhase.DRAW -> ""
            seriesWinnerUidOverride.isNotBlank() -> seriesWinnerUidOverride
            else -> computeSeriesWinnerUid(xWins, oWins, xUid, oUid)
        }
        val winnerSymbol = when {
            phase == TicTacToePhase.DRAW -> "DRAW"
            resolvedWinnerUid.isNotBlank() && resolvedWinnerUid == xUid -> "X"
            resolvedWinnerUid.isNotBlank() && resolvedWinnerUid == oUid -> "O"
            xWins > oWins -> "X"
            oWins > xWins -> "O"
            else -> "DRAW"
        }
        val isTied = winnerSymbol == "DRAW"
        val xOpenerPct = if (xOpenerGames > 0) ((xOpenerWins * 100) / xOpenerGames) else 0
        val oOpenerPct = if (oOpenerGames > 0) ((oOpenerWins * 100) / oOpenerGames) else 0

        return TicTacToeSeriesSummary(
            winnerSymbol = winnerSymbol,
            winnerUid = resolvedWinnerUid,
            isTied = isTied,
            xWins = xWins,
            oWins = oWins,
            draws = draws,
            totalRounds = totalRounds,
            completedRounds = sorted.size,
            longestXStreak = bestXStreak,
            longestOStreak = bestOStreak,
            quickestWinMoves = if (quickestMoves == Int.MAX_VALUE) 0 else quickestMoves,
            quickestWinSymbol = quickestSymbol,
            xOpenerWins = xOpenerWins,
            xOpenerGames = xOpenerGames,
            oOpenerWins = oOpenerWins,
            oOpenerGames = oOpenerGames,
            xOpenerWinRatePct = xOpenerPct,
            oOpenerWinRatePct = oOpenerPct,
            leadChanges = leadChanges,
            clutchDeciderRound = if (!isTied && abs(xWins - oWins) <= 1) clutchRound else null
        )
    }

    fun validateColorHex(hex: String): Boolean = HEX_COLOR_REGEX.matches(hex.trim())

    fun validateHostSideSwap(
        hostUid: String,
        actorUid: String,
        phase: TicTacToePhase
    ): String? {
        if (actorUid.isBlank() || actorUid != hostUid) return "Only the room creator can swap sides"
        if (phase != TicTacToePhase.WAITING) return "Sides are locked once the series starts"
        return null
    }
}
