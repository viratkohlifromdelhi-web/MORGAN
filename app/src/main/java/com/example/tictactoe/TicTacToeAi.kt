package com.example.tictactoe

import kotlin.math.abs
import kotlin.random.Random

/**
 * Pure Kotlin Solo AI for Tic Tac Toe (`3×3` exact Minimax + alpha-beta pruning,
 * `5×5` depth-limited Negamax + alpha-beta + open-line heuristic with `<120ms` budget).
 *
 * SECURITY INVARIANT:
 * Online PvP (`isOnlinePvp == true`) is HARD-DISABLED inside both [pickMove] and [pickMoveOrNull].
 * ZERO Android or Firebase imports.
 */
object TicTacToeAi {
    const val DEFAULT_FIVE_BY_FIVE_BUDGET_MS: Long = 95L
    private const val WIN_SCORE_5 = 100_000
    private const val INFINITY = 1_000_000

    /**
     * Safe nullable entry point returning `null` if [isOnlinePvp] is `true` or no legal move exists.
     */
    fun pickMoveOrNull(
        board: String,
        boardSize: Int,
        winLength: Int,
        aiSymbol: TicTacToeSymbol,
        difficulty: TicTacToeDifficulty,
        isOnlinePvp: Boolean,
        timeBudgetMs: Long = DEFAULT_FIVE_BY_FIVE_BUDGET_MS,
        random: Random = Random.Default
    ): Int? {
        if (isOnlinePvp) return null
        val normalized = TicTacToeEngine.normalizeBoard(board, boardSize)
        if (TicTacToeEngine.legalMoves(normalized).isEmpty()) return null
        return pickMove(
            board = normalized,
            boardSize = boardSize,
            winLength = winLength,
            aiSymbol = aiSymbol,
            difficulty = difficulty,
            isOnlinePvp = false,
            timeBudgetMs = timeBudgetMs,
            random = random
        )
    }

    /**
     * Primary AI move picker. Throws [IllegalStateException] unconditionally when [isOnlinePvp] is `true`.
     */
    fun pickMove(
        board: String,
        boardSize: Int,
        winLength: Int,
        aiSymbol: TicTacToeSymbol,
        difficulty: TicTacToeDifficulty,
        isOnlinePvp: Boolean,
        timeBudgetMs: Long = DEFAULT_FIVE_BY_FIVE_BUDGET_MS,
        random: Random = Random.Default
    ): Int {
        if (isOnlinePvp) {
            throw IllegalStateException("TicTacToeAi is disabled in online PvP")
        }
        val safeSize = if (boardSize == 5) 5 else 3
        val safeWinLen = TicTacToeEngine.normalizeWinLength(safeSize, winLength)
        val normalized = TicTacToeEngine.normalizeBoard(board, safeSize)
        val cells = normalized.toCharArray()
        val legal = TicTacToeEngine.legalMoves(normalized)
        require(legal.isNotEmpty()) { "No legal Tic Tac Toe moves available" }
        if (legal.size == 1) return legal[0]

        val lines = TicTacToeEngine.winningLines(safeSize, safeWinLen)

        // Instant tactical checks for non-Casual or always-smart finish
        val immediateWin = findImmediateWinningMove(cells, legal, aiSymbol.ch, lines)
        val immediateBlock = findImmediateWinningMove(cells, legal, aiSymbol.opposite.ch, lines)

        return if (safeSize == 3) {
            pick3x3Move(
                cells = cells,
                legal = legal,
                aiSymbol = aiSymbol,
                difficulty = difficulty,
                lines = lines,
                immediateWin = immediateWin,
                immediateBlock = immediateBlock,
                random = random
            )
        } else {
            pick5x5Move(
                cells = cells,
                legal = legal,
                winLength = safeWinLen,
                aiSymbol = aiSymbol,
                difficulty = difficulty,
                lines = lines,
                immediateWin = immediateWin,
                immediateBlock = immediateBlock,
                timeBudgetMs = timeBudgetMs.coerceIn(15L, 115L),
                random = random
            )
        }
    }

    private fun pick3x3Move(
        cells: CharArray,
        legal: List<Int>,
        aiSymbol: TicTacToeSymbol,
        difficulty: TicTacToeDifficulty,
        lines: List<List<Int>>,
        immediateWin: Int?,
        immediateBlock: Int?,
        random: Random
    ): Int {
        if (difficulty == TicTacToeDifficulty.CASUAL) {
            // Casual occasionally misses threats and plays randomly
            if (random.nextFloat() < 0.45f) {
                return legal[random.nextInt(legal.size)]
            }
            if (immediateWin != null) return immediateWin
            if (immediateBlock != null && random.nextFloat() < 0.65f) return immediateBlock
            return best3x3MinimaxMove(cells, legal, aiSymbol, lines, random)
        }

        if (immediateWin != null) return immediateWin
        if (immediateBlock != null) return immediateBlock

        if (difficulty == TicTacToeDifficulty.CLUB && random.nextFloat() < 0.28f) {
            val strategic = legal.filter { it == 4 || it == 0 || it == 2 || it == 6 || it == 8 }
            val pool = strategic.ifEmpty { legal }
            return pool[random.nextInt(pool.size)]
        }

        return best3x3MinimaxMove(cells, legal, aiSymbol, lines, random)
    }

    private fun best3x3MinimaxMove(
        cells: CharArray,
        legal: List<Int>,
        aiSymbol: TicTacToeSymbol,
        lines: List<List<Int>>,
        random: Random
    ): Int {
        // Empty board fast-path: center or corner keeps play lively yet optimal
        if (legal.size == 9) {
            return if (random.nextBoolean()) 4 else intArrayOf(0, 2, 6, 8)[random.nextInt(4)]
        }
        val aiChar = aiSymbol.ch
        val oppChar = aiSymbol.opposite.ch
        val orderedMoves = legal.sortedByDescending { movePriority3x3(it) }
        var bestScore = -INFINITY
        var bestMove = orderedMoves[0]
        var alpha = -INFINITY
        val beta = INFINITY

        for (move in orderedMoves) {
            cells[move] = aiChar
            val score = minimax3x3(
                cells = cells,
                depth = 1,
                isMaximizing = false,
                alphaIn = alpha,
                betaIn = beta,
                aiChar = aiChar,
                oppChar = oppChar,
                lines = lines
            )
            cells[move] = TTT_EMPTY_CHAR
            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
            if (score > alpha) alpha = score
        }
        return bestMove
    }

    private fun minimax3x3(
        cells: CharArray,
        depth: Int,
        isMaximizing: Boolean,
        alphaIn: Int,
        betaIn: Int,
        aiChar: Char,
        oppChar: Char,
        lines: List<List<Int>>
    ): Int {
        val winner = checkWinnerChar(cells, lines)
        if (winner == aiChar) return 100 - depth
        if (winner == oppChar) return -100 + depth

        var hasEmpty = false
        for (i in cells.indices) {
            if (cells[i] == TTT_EMPTY_CHAR) {
                hasEmpty = true
                break
            }
        }
        if (!hasEmpty) return 0

        var alpha = alphaIn
        var beta = betaIn
        if (isMaximizing) {
            var maxEval = -INFINITY
            for (i in cells.indices) {
                if (cells[i] != TTT_EMPTY_CHAR) continue
                cells[i] = aiChar
                val eval = minimax3x3(cells, depth + 1, false, alpha, beta, aiChar, oppChar, lines)
                cells[i] = TTT_EMPTY_CHAR
                if (eval > maxEval) maxEval = eval
                if (eval > alpha) alpha = eval
                if (beta <= alpha) break
            }
            return maxEval
        } else {
            var minEval = INFINITY
            for (i in cells.indices) {
                if (cells[i] != TTT_EMPTY_CHAR) continue
                cells[i] = oppChar
                val eval = minimax3x3(cells, depth + 1, true, alpha, beta, aiChar, oppChar, lines)
                cells[i] = TTT_EMPTY_CHAR
                if (eval < minEval) minEval = eval
                if (eval < beta) beta = eval
                if (beta <= alpha) break
            }
            return minEval
        }
    }

    private fun movePriority3x3(idx: Int): Int = when (idx) {
        4 -> 3
        0, 2, 6, 8 -> 2
        else -> 1
    }

    private fun pick5x5Move(
        cells: CharArray,
        legal: List<Int>,
        winLength: Int,
        aiSymbol: TicTacToeSymbol,
        difficulty: TicTacToeDifficulty,
        lines: List<List<Int>>,
        immediateWin: Int?,
        immediateBlock: Int?,
        timeBudgetMs: Long,
        random: Random
    ): Int {
        if (difficulty == TicTacToeDifficulty.CASUAL) {
            if (random.nextFloat() < 0.42f) {
                return legal[random.nextInt(legal.size)]
            }
            if (immediateWin != null) return immediateWin
            if (immediateBlock != null && random.nextFloat() < 0.70f) return immediateBlock
        } else {
            if (immediateWin != null) return immediateWin
            if (immediateBlock != null) return immediateBlock
        }

        // Empty board opening: center (12) is dominant on 5×5
        if (legal.size == 25) return 12

        val aiChar = aiSymbol.ch
        val oppChar = aiSymbol.opposite.ch
        val candidates = candidateMoves5x5(cells, legal, aiChar, oppChar, winLength, lines)

        if (difficulty == TicTacToeDifficulty.CLUB && random.nextFloat() < 0.22f && candidates.size >= 2) {
            return candidates[random.nextInt(minOf(3, candidates.size))]
        }

        val maxDepth = when (difficulty) {
            TicTacToeDifficulty.CASUAL -> 1
            TicTacToeDifficulty.CLUB -> 3
            TicTacToeDifficulty.MASTER -> 4
        }
        val deadlineNanos = System.nanoTime() + timeBudgetMs * 1_000_000L
        var bestMove = candidates[0]

        for (depth in 1..maxDepth) {
            var depthAborted = false
            var depthBestScore = -INFINITY
            var depthBestMove = bestMove
            var alpha = -INFINITY
            val beta = INFINITY

            val rootOrder = if (bestMove in candidates) {
                listOf(bestMove) + candidates.filter { it != bestMove }
            } else {
                candidates
            }

            for (move in rootOrder) {
                if (System.nanoTime() >= deadlineNanos) {
                    depthAborted = true
                    break
                }
                cells[move] = aiChar
                val score = -negamax5x5(
                    cells = cells,
                    depth = depth - 1,
                    ply = 1,
                    alphaIn = -beta,
                    betaIn = -alpha,
                    currentChar = oppChar,
                    otherChar = aiChar,
                    winLength = winLength,
                    lines = lines,
                    deadlineNanos = deadlineNanos
                )
                cells[move] = TTT_EMPTY_CHAR
                if (System.nanoTime() >= deadlineNanos) {
                    depthAborted = true
                    break
                }
                if (score > depthBestScore) {
                    depthBestScore = score
                    depthBestMove = move
                }
                if (score > alpha) alpha = score
            }
            if (!depthAborted) {
                bestMove = depthBestMove
                if (depthBestScore >= WIN_SCORE_5 - 10) break
            } else {
                break
            }
        }
        return bestMove
    }

    private fun negamax5x5(
        cells: CharArray,
        depth: Int,
        ply: Int,
        alphaIn: Int,
        betaIn: Int,
        currentChar: Char,
        otherChar: Char,
        winLength: Int,
        lines: List<List<Int>>,
        deadlineNanos: Long
    ): Int {
        val winner = checkWinnerChar(cells, lines)
        if (winner == currentChar) return WIN_SCORE_5 - ply
        if (winner == otherChar) return -WIN_SCORE_5 + ply
        if (depth <= 0 || System.nanoTime() >= deadlineNanos) {
            return evaluate5x5(cells, currentChar, otherChar, winLength, lines)
        }

        val candidates = candidateMoves5x5(cells, null, currentChar, otherChar, winLength, lines)
        if (candidates.isEmpty()) return 0

        var alpha = alphaIn
        var best = -INFINITY
        val limit = if (depth >= 2) minOf(candidates.size, 10) else minOf(candidates.size, 12)
        for (i in 0 until limit) {
            if (System.nanoTime() >= deadlineNanos) break
            val move = candidates[i]
            cells[move] = currentChar
            val score = -negamax5x5(
                cells = cells,
                depth = depth - 1,
                ply = ply + 1,
                alphaIn = -betaIn,
                betaIn = -alpha,
                currentChar = otherChar,
                otherChar = currentChar,
                winLength = winLength,
                lines = lines,
                deadlineNanos = deadlineNanos
            )
            cells[move] = TTT_EMPTY_CHAR
            if (score > best) best = score
            if (score > alpha) alpha = score
            if (alpha >= betaIn) break
        }
        return if (best == -INFINITY) evaluate5x5(cells, currentChar, otherChar, winLength, lines) else best
    }

    /**
     * Generates nearby candidate moves within Chebyshev distance 2 of occupied cells,
     * scored by local tactical threat + center preference to tighten alpha-beta pruning.
     */
    private fun candidateMoves5x5(
        cells: CharArray,
        legalOverride: List<Int>?,
        me: Char,
        opp: Char,
        winLength: Int,
        lines: List<List<Int>>
    ): List<Int> {
        val occupied = ArrayList<Int>(16)
        for (i in cells.indices) {
            if (cells[i] != TTT_EMPTY_CHAR) occupied.add(i)
        }
        val baseList = legalOverride ?: ArrayList<Int>(25).apply {
            for (i in cells.indices) {
                if (cells[i] == TTT_EMPTY_CHAR) add(i)
            }
        }
        val filtered = if (occupied.isEmpty()) {
            baseList
        } else {
            val near = baseList.filter { idx ->
                val r = idx / 5
                val c = idx % 5
                occupied.any { occ ->
                    abs(r - occ / 5) <= 2 && abs(c - occ % 5) <= 2
                }
            }
            near.ifEmpty { baseList }
        }

        return filtered.sortedByDescending { move ->
            val r = move / 5
            val c = move % 5
            val centerBonus = 8 - (abs(r - 2) + abs(c - 2)) * 2
            var tactical = centerBonus
            cells[move] = me
            if (checkWinnerChar(cells, lines) == me) tactical += 10_000
            cells[move] = opp
            if (checkWinnerChar(cells, lines) == opp) tactical += 8_000
            cells[move] = TTT_EMPTY_CHAR
            tactical + localLineScore(cells, move, me, opp, winLength, lines)
        }
    }

    private fun localLineScore(
        cells: CharArray,
        move: Int,
        me: Char,
        opp: Char,
        winLength: Int,
        lines: List<List<Int>>
    ): Int {
        var score = 0
        for (line in lines) {
            if (move !in line) continue
            var meCount = 0
            var oppCount = 0
            for (idx in line) {
                val ch = cells[idx]
                if (ch == me) meCount++ else if (ch == opp) oppCount++
            }
            if (meCount > 0 && oppCount == 0) {
                score += if (meCount + 1 >= winLength) 1_200 else (meCount + 1) * 45
            } else if (oppCount > 0 && meCount == 0) {
                score += if (oppCount + 1 >= winLength) 950 else (oppCount + 1) * 40
            }
        }
        return score
    }

    private fun evaluate5x5(
        cells: CharArray,
        me: Char,
        opp: Char,
        winLength: Int,
        lines: List<List<Int>>
    ): Int {
        var score = 0
        for (line in lines) {
            var meCount = 0
            var oppCount = 0
            for (idx in line) {
                val ch = cells[idx]
                if (ch == me) meCount++
                else if (ch == opp) oppCount++
            }
            if (meCount > 0 && oppCount > 0) continue
            if (meCount > 0) {
                val rem = winLength - meCount
                score += when {
                    rem <= 0 -> WIN_SCORE_5
                    rem == 1 -> 4_500
                    rem == 2 -> 350
                    rem == 3 -> 35
                    else -> 8
                }
            } else if (oppCount > 0) {
                val rem = winLength - oppCount
                score -= when {
                    rem <= 0 -> WIN_SCORE_5
                    rem == 1 -> 5_200
                    rem == 2 -> 420
                    rem == 3 -> 40
                    else -> 8
                }
            }
        }
        // Subtle center control tiebreaker
        for (idx in cells.indices) {
            val ch = cells[idx]
            if (ch == TTT_EMPTY_CHAR) continue
            val weight = 4 - (abs(idx / 5 - 2) + abs(idx % 5 - 2))
            if (weight > 0) {
                if (ch == me) score += weight * 3 else score -= weight * 3
            }
        }
        return score
    }

    private fun findImmediateWinningMove(
        cells: CharArray,
        legal: List<Int>,
        playerChar: Char,
        lines: List<List<Int>>
    ): Int? {
        for (move in legal) {
            cells[move] = playerChar
            val won = checkWinnerChar(cells, lines) == playerChar
            cells[move] = TTT_EMPTY_CHAR
            if (won) return move
        }
        return null
    }

    private fun checkWinnerChar(cells: CharArray, lines: List<List<Int>>): Char {
        for (line in lines) {
            val first = cells[line[0]]
            if (first != 'X' && first != 'O') continue
            var ok = true
            for (i in 1 until line.size) {
                if (cells[line[i]] != first) {
                    ok = false
                    break
                }
            }
            if (ok) return first
        }
        return TTT_EMPTY_CHAR
    }
}
