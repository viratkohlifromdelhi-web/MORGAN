package com.example.ludo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure JVM-testable representation of a token candidate for single-tap hit resolution.
 */
data class LudoTapCandidate(
    val tokenId: Int,
    val screenX: Float,
    val screenY: Float,
    val pos: Int,
    val isMovable: Boolean,
    val destinationPos: Int = pos
)

/**
 * Pure JVM-testable outcome of resolving a player tap on the Ludo board.
 */
sealed class LudoTapResolution {
    data class Move(val tokenId: Int, val distancePx: Float) : LudoTapResolution()
    data class Ambiguous(val matchingTokens: List<LudoTapCandidate>) : LudoTapResolution()
    data class Ignored(val reason: String) : LudoTapResolution()
}

/**
 * Pure Kotlin, unit-testable Ludo rules engine and exact 15x15 coordinate geometry.
 */
object LudoEngine {

    const val BASE_STEP = -1
    const val START_STEP = 0
    const val OUTER_LAST_STEP = 50
    const val HOME_LANE_START_STEP = 51
    const val HOME_LANE_END_STEP = 55
    const val HOME_STEP = 56
    const val SIX_OUTER_LOOP_SIZE = 78
    const val SIX_OUTER_LAST_STEP = 76
    const val SIX_HOME_LANE_START_STEP = 77
    const val SIX_HOME_LANE_END_STEP = 81
    const val SIX_HOME_STEP = 82
    const val TOKENS_PER_SEAT = 4
    const val TURN_DURATION_MS = 25_000L
    const val TURN_DURATION_SECONDS = (TURN_DURATION_MS / 1000L).toInt()
    const val OFFLINE_GRACE_MS = 5_000L

    private const val ROOM_CODE_ALPHABET = "0123456789"

    /**
     * Exact 52-tile clockwise outer loop (row, col) on the 0-indexed 15x15 Ludo grid.
     */
    val OUTER_LOOP: List<GridCoord> = listOf(
        // 0..4
        GridCoord(6, 1), GridCoord(6, 2), GridCoord(6, 3), GridCoord(6, 4), GridCoord(6, 5),
        // 5..10
        GridCoord(5, 6), GridCoord(4, 6), GridCoord(3, 6), GridCoord(2, 6), GridCoord(1, 6), GridCoord(0, 6),
        // 11..12
        GridCoord(0, 7), GridCoord(0, 8),
        // 13..17
        GridCoord(1, 8), GridCoord(2, 8), GridCoord(3, 8), GridCoord(4, 8), GridCoord(5, 8),
        // 18..23
        GridCoord(6, 9), GridCoord(6, 10), GridCoord(6, 11), GridCoord(6, 12), GridCoord(6, 13), GridCoord(6, 14),
        // 24..25
        GridCoord(7, 14), GridCoord(8, 14),
        // 26..30
        GridCoord(8, 13), GridCoord(8, 12), GridCoord(8, 11), GridCoord(8, 10), GridCoord(8, 9),
        // 31..36
        GridCoord(9, 8), GridCoord(10, 8), GridCoord(11, 8), GridCoord(12, 8), GridCoord(13, 8), GridCoord(14, 8),
        // 37..38
        GridCoord(14, 7), GridCoord(14, 6),
        // 39..43
        GridCoord(13, 6), GridCoord(12, 6), GridCoord(11, 6), GridCoord(10, 6), GridCoord(9, 6),
        // 44..49
        GridCoord(8, 5), GridCoord(8, 4), GridCoord(8, 3), GridCoord(8, 2), GridCoord(8, 1), GridCoord(8, 0),
        // 50..51
        GridCoord(7, 0), GridCoord(6, 0)
    )

    val SEAT_START_OFFSETS: IntArray = intArrayOf(0, 13, 26, 39)

    /**
     * Defensive sanity check verifying the 4P outer track has exactly 52 unique tiles,
     * including all 4 home-entry approach squares: (0,7), (7,14), (14,7), and (7,0).
     */
    fun isOuterLoopGeometryValid(): Boolean =
        OUTER_LOOP.size == 52 &&
            OUTER_LOOP.toSet().size == 52 &&
            GridCoord(0, 7) in OUTER_LOOP &&
            GridCoord(7, 14) in OUTER_LOOP &&
            GridCoord(14, 7) in OUTER_LOOP &&
            GridCoord(7, 0) in OUTER_LOOP

    /**
     * 5-tile colored home lanes (steps 51..55) per seat.
     */
    val HOME_LANES: Map<Int, List<GridCoord>> = mapOf(
        0 to listOf(GridCoord(7, 1), GridCoord(7, 2), GridCoord(7, 3), GridCoord(7, 4), GridCoord(7, 5)),
        1 to listOf(GridCoord(1, 7), GridCoord(2, 7), GridCoord(3, 7), GridCoord(4, 7), GridCoord(5, 7)),
        2 to listOf(GridCoord(7, 13), GridCoord(7, 12), GridCoord(7, 11), GridCoord(7, 10), GridCoord(7, 9)),
        3 to listOf(GridCoord(13, 7), GridCoord(12, 7), GridCoord(11, 7), GridCoord(10, 7), GridCoord(9, 7))
    )

    /**
     * Exact center home arrival cells (step 56) per seat.
     */
    val HOME_CELLS: Map<Int, GridCoord> = mapOf(
        0 to GridCoord(7, 6),
        1 to GridCoord(6, 7),
        2 to GridCoord(7, 8),
        3 to GridCoord(8, 7)
    )

    /**
     * Fractional center coordinates (in cell units 0..15) for the 4 base yard token slots per seat.
     */
    val BASE_SLOT_CENTERS: Map<Int, List<BoardPoint>> = mapOf(
        0 to listOf(
            BoardPoint(2.0f, 2.0f), BoardPoint(2.0f, 4.0f),
            BoardPoint(4.0f, 2.0f), BoardPoint(4.0f, 4.0f)
        ),
        1 to listOf(
            BoardPoint(2.0f, 11.0f), BoardPoint(2.0f, 13.0f),
            BoardPoint(4.0f, 11.0f), BoardPoint(4.0f, 13.0f)
        ),
        2 to listOf(
            BoardPoint(11.0f, 11.0f), BoardPoint(11.0f, 13.0f),
            BoardPoint(13.0f, 11.0f), BoardPoint(13.0f, 13.0f)
        ),
        3 to listOf(
            BoardPoint(11.0f, 2.0f), BoardPoint(11.0f, 4.0f),
            BoardPoint(13.0f, 2.0f), BoardPoint(13.0f, 4.0f)
        )
    )

    val STAR_GLOBAL_INDICES: Set<Int> = setOf(8, 21, 34, 47)
    val START_GLOBAL_INDICES: Set<Int> = setOf(0, 13, 26, 39)
    val SAFE_GLOBAL_INDICES: Set<Int> = STAR_GLOBAL_INDICES + START_GLOBAL_INDICES

    val SIX_SEAT_START_OFFSETS: IntArray = intArrayOf(0, 13, 26, 39, 52, 65)
    val SIX_STAR_GLOBAL_INDICES: Set<Int> = setOf(8, 21, 34, 47, 60, 73)
    val SIX_START_GLOBAL_INDICES: Set<Int> = setOf(0, 13, 26, 39, 52, 65)
    val SIX_SAFE_GLOBAL_INDICES: Set<Int> = SIX_STAR_GLOBAL_INDICES + SIX_START_GLOBAL_INDICES

    fun outerLoopSize(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_OUTER_LOOP_SIZE else OUTER_LOOP.size

    fun outerLastStep(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_OUTER_LAST_STEP else OUTER_LAST_STEP

    fun homeLaneStartStep(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_HOME_LANE_START_STEP else HOME_LANE_START_STEP

    fun homeLaneEndStep(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_HOME_LANE_END_STEP else HOME_LANE_END_STEP

    fun homeStep(isSixPlayer: Boolean = false): Int =
        if (isSixPlayer) SIX_HOME_STEP else HOME_STEP

    fun starGlobalIndices(isSixPlayer: Boolean = false): Set<Int> =
        if (isSixPlayer) SIX_STAR_GLOBAL_INDICES else STAR_GLOBAL_INDICES

    fun safeGlobalIndices(isSixPlayer: Boolean = false): Set<Int> =
        if (isSixPlayer) SIX_SAFE_GLOBAL_INDICES else SAFE_GLOBAL_INDICES

    fun generateRoomCode(random: Random = Random.Default): String =
        buildString(4) {
            repeat(4) {
                append(ROOM_CODE_ALPHABET[random.nextInt(ROOM_CODE_ALPHABET.length)])
            }
        }

    fun normalizeRoomCode(raw: String): String =
        raw.trim().filter { it.isDigit() }.take(4)

    fun isValidRoomCode(code: String): Boolean =
        code.length == 4 && code.all { it.isDigit() }

    /**
     * Standard Ludo seat layout:
     * 2P -> diagonally opposite [0, 2] (Red vs Yellow)
     * 3P -> [0, 1, 2] (Red, Green, Yellow)
     * 4P -> [0, 1, 2, 3] (Red, Green, Yellow, Blue)
     * 5P -> [0, 1, 2, 3, 4] (Red, Green, Yellow, Blue, Purple)
     * 6P -> [0, 1, 2, 3, 4, 5] (Red, Green, Yellow, Blue, Purple, Orange)
     */
    fun seatOrderForMaxPlayers(maxPlayers: Int): List<Int> = when (maxPlayers.coerceIn(2, 6)) {
        2 -> listOf(0, 2)
        3 -> listOf(0, 1, 2)
        4 -> listOf(0, 1, 2, 3)
        5 -> listOf(0, 1, 2, 3, 4)
        else -> listOf(0, 1, 2, 3, 4, 5)
    }

    fun nextAvailableSeat(maxPlayers: Int, occupiedSeats: Set<Int>): Int? =
        seatOrderForMaxPlayers(maxPlayers).firstOrNull { it !in occupiedSeats }

    fun toGlobalOuterIndex(seat: Int, relativeStep: Int, isSixPlayer: Boolean = false): Int? {
        val lastOuter = outerLastStep(isSixPlayer)
        if (relativeStep !in START_STEP..lastOuter) return null
        return if (isSixPlayer) {
            val offset = SIX_SEAT_START_OFFSETS[seat.coerceIn(0, 5)]
            (offset + relativeStep) % SIX_OUTER_LOOP_SIZE
        } else {
            val offset = SEAT_START_OFFSETS[seat.coerceIn(0, 3)]
            (offset + relativeStep) % OUTER_LOOP.size
        }
    }

    fun stepToGridCoord(seat: Int, relativeStep: Int): GridCoord? = when {
        relativeStep in START_STEP..OUTER_LAST_STEP -> {
            val global = toGlobalOuterIndex(seat, relativeStep) ?: return null
            OUTER_LOOP[global]
        }
        relativeStep in HOME_LANE_START_STEP..HOME_LANE_END_STEP -> {
            HOME_LANES[seat]?.getOrNull(relativeStep - HOME_LANE_START_STEP)
        }
        relativeStep == HOME_STEP -> HOME_CELLS[seat]
        else -> null
    }

    /**
     * Center point in 15x15 cell coordinates (e.g., tile (6,1) center is (6.5f, 1.5f)).
     */
    fun tokenBoardCenter(seat: Int, tokenIdx: Int, relativeStep: Int): BoardPoint {
        if (relativeStep == BASE_STEP) {
            return BASE_SLOT_CENTERS[seat]?.getOrNull(tokenIdx.coerceIn(0, 3))
                ?: BoardPoint(7.5f, 7.5f)
        }
        val coord = stepToGridCoord(seat, relativeStep) ?: return BoardPoint(7.5f, 7.5f)
        return BoardPoint(coord.row + 0.5f, coord.col + 0.5f)
    }

    /**
     * Maps canonical seat index (`0=Red, 1=Green, 2=Yellow, 3=Blue`) to its canonical board corner:
     * `0 = Bottom-Left (Blue)`, `1 = Top-Left (Red)`, `2 = Top-Right (Green)`, `3 = Bottom-Right (Yellow)`.
     */
    fun seatToCanonicalCorner(seat: Int): Int = (seat + 1).mod(4)

    /**
     * Maps a canonical seat onto its visual corner (`0=Bottom-Left, 1=Top-Left, 2=Top-Right, 3=Bottom-Right`)
     * for a viewer whose own canonical corner is [mySeatCorner].
     */
    fun canonicalSeatToVisualCorner(seat: Int, mySeatCorner: Int): Int =
        (seatToCanonicalCorner(seat) - mySeatCorner).mod(4)

    /**
     * Returns which canonical seat should be displayed in [visualCorner]
     * (`0=Bottom-Left, 1=Top-Left, 2=Top-Right, 3=Bottom-Right`) for a viewer at [mySeatCorner].
     */
    fun visualCornerToCanonicalSeat(visualCorner: Int, mySeatCorner: Int): Int =
        (visualCorner + mySeatCorner + 3).mod(4)

    /**
     * Local-only 15x15 grid coordinate transform (u = col 0..15, v = row 0..15) so every player
     * sees their own yard, home column, and controls upright at Bottom-Left while RTDB stays canonical.
     */
    fun transformBoardPoint(u: Float, v: Float, steps: Int): Pair<Float, Float> = when (steps.mod(4)) {
        1 -> v to (15f - u)
        2 -> (15f - u) to (15f - v)
        3 -> (15f - v) to u
        else -> u to v
    }

    /**
     * Single unified helper used by BOTH pawn drawing and board tap hit-testing.
     * Returns transformed (u, v) coordinates in 0..15 board grid space for any token,
     * including the 4 base yard circles when [progress] == -1.
     */
    fun getTokenBoardGridPosition(
        seat: Int,
        tokenIndex: Int,
        progress: Int,
        mySeatCorner: Int
    ): Pair<Float, Float> {
        val canonical = tokenBoardCenter(seat, tokenIndex, progress)
        return transformBoardPoint(canonical.colF, canonical.rowF, mySeatCorner.mod(4))
    }

    /**
     * Inverse of [transformBoardPoint], mapping rotated 15x15 grid coordinates back to canonical (u, v).
     */
    fun inverseTransformBoardPoint(u: Float, v: Float, steps: Int): Pair<Float, Float> =
        transformBoardPoint(u, v, (-steps).mod(4))

    /**
     * Single-source-of-truth transform from fractional canonical 15x15 grid coordinates
     * (`colF` = u in 0..15, `rowF` = v in 0..15) to screen pixel coordinates.
     * Used identically by both rendering and hit-testing across all 4 rotations (0°/90°/180°/270°).
     */
    fun boardPointToScreenCenter(
        colF: Float,
        rowF: Float,
        boardSizePx: Float,
        seatRotationDeg: Int,
        stackOffsetX: Float = 0f,
        stackOffsetY: Float = 0f
    ): Pair<Float, Float> {
        val cell = boardSizePx / 15f
        val rotationSteps = (seatRotationDeg / 90).mod(4)
        val (tu, tv) = transformBoardPoint(colF, rowF, rotationSteps)
        return (tu * cell + stackOffsetX) to (tv * cell + stackOffsetY)
    }

    /**
     * Single-source-of-truth transform from integer 15x15 tile coordinates `(col, row)` in `0..14`
     * (including `(14, 7)`) to exact tile screen pixel center across all 4 rotations (0°/90°/180°/270°).
     */
    fun boardTileToScreenCenter(
        col: Int,
        row: Int,
        boardSizePx: Float,
        seatRotationDeg: Int,
        stackOffsetX: Float = 0f,
        stackOffsetY: Float = 0f
    ): Pair<Float, Float> = boardPointToScreenCenter(
        colF = col + 0.5f,
        rowF = row + 0.5f,
        boardSizePx = boardSizePx,
        seatRotationDeg = seatRotationDeg,
        stackOffsetX = stackOffsetX,
        stackOffsetY = stackOffsetY
    )

    /**
     * Inverse of [boardTileToScreenCenter]: converts screen pixel `(x, y)` back to canonical
     * `(col, row)` tile coordinates in `0..14`.
     */
    fun screenCenterToBoardTile(
        x: Float,
        y: Float,
        boardSizePx: Float,
        seatRotationDeg: Int
    ): Pair<Int, Int> {
        if (boardSizePx <= 0f) return 0 to 0
        val cell = boardSizePx / 15f
        val rotationSteps = (seatRotationDeg / 90).mod(4)
        val (cu, cv) = inverseTransformBoardPoint(x / cell, y / cell, rotationSteps)
        return floor(cu).toInt().coerceIn(0, 14) to floor(cv).toInt().coerceIn(0, 14)
    }

    /**
     * Single-source-of-truth fan-out pixel offset for stacked tokens sharing one 15x15 tile.
     */
    fun tokenStackOffset(index: Int, count: Int, cellSizePx: Float): Pair<Float, Float> = when {
        count <= 1 -> 0f to 0f
        count == 2 -> if (index == 0) (-cellSizePx * 0.20f) to (-cellSizePx * 0.09f)
        else (cellSizePx * 0.20f) to (cellSizePx * 0.09f)
        count == 3 -> when (index) {
            0 -> 0f to (-cellSizePx * 0.20f)
            1 -> (-cellSizePx * 0.21f) to (cellSizePx * 0.16f)
            else -> (cellSizePx * 0.21f) to (cellSizePx * 0.16f)
        }
        count == 4 -> {
            val dx = if (index % 2 == 0) -cellSizePx * 0.20f else cellSizePx * 0.20f
            val dy = if (index < 2) -cellSizePx * 0.20f else cellSizePx * 0.20f
            dx to dy
        }
        else -> {
            val clusterRadius = cellSizePx * 0.25f
            val angle = (2.0 * PI * index / count) - PI / 4.0
            (cos(angle) * clusterRadius).toFloat() to (sin(angle) * clusterRadius).toFloat()
        }
    }

    /**
     * Pure rotation angle (degrees, screen coordinates where +90° is 6 o'clock bottom) for arm [arm]
     * on the 6-player hexagonal board relative to viewer [anchorSeat].
     */
    fun hexArmAngleDeg(arm: Int, anchorSeat: Int): Double =
        90.0 + ((arm - anchorSeat.mod(6)).mod(6)) * 60.0

    /**
     * Pure JVM-testable token tap resolver enforcing generous hitboxes, instant 1-tap play
     * for identical-outcome twins, and ambiguity resolution strictly for distinct overlapping moves.
     */
    fun resolveLudoTokenTap(
        tapX: Float,
        tapY: Float,
        candidates: List<LudoTapCandidate>,
        cellSizePx: Float,
        minTapRadiusPx: Float,
        isSubmittingMove: Boolean = false
    ): LudoTapResolution {
        if (isSubmittingMove) {
            return LudoTapResolution.Ignored("isSubmittingMove")
        }
        val hitRadiusPx = maxOf(cellSizePx * 0.68f, minTapRadiusPx)
        val movable = candidates.filter { it.isMovable }
        if (movable.isEmpty()) {
            return LudoTapResolution.Ignored("no_movable_tokens")
        }

        val inRange = movable
            .map { candidate ->
                candidate to hypot(tapX - candidate.screenX, tapY - candidate.screenY)
            }
            .filter { (_, dist) -> dist <= hitRadiusPx }
            .sortedWith(compareBy<Pair<LudoTapCandidate, Float>> { it.second }.thenBy { it.first.tokenId })

        if (inRange.isEmpty()) {
            return LudoTapResolution.Ignored("out_of_radius")
        }

        val closest = inRange.first()
        val ambiguousBandPx = maxOf(cellSizePx * 0.28f, 1f)
        val closeCompetitors = inRange.filter { (_, dist) ->
            dist <= closest.second + ambiguousBandPx
        }
        val distinctOutcomes = closeCompetitors.map { (c, _) -> c.pos to c.destinationPos }.toSet()
        if (distinctOutcomes.size > 1) {
            val representatives = closeCompetitors
                .distinctBy { (c, _) -> c.pos to c.destinationPos }
                .map { it.first }
            return LudoTapResolution.Ambiguous(representatives)
        }
        return LudoTapResolution.Move(tokenId = closest.first.tokenId, distancePx = closest.second)
    }

    /**
     * Exact step sequence for tile-by-tile animation.
     */
    fun computeStepPath(fromStep: Int, toStep: Int): List<Int> {
        if (fromStep == toStep) return listOf(toStep)
        if (fromStep == BASE_STEP && toStep == START_STEP) return listOf(BASE_STEP, START_STEP)
        if (toStep == BASE_STEP && fromStep >= START_STEP) {
            // Capture return trail: sample up to 8 reverse hops back to base for snappy visual return
            val reverse = mutableListOf<Int>()
            val stride = ((fromStep / 7).coerceAtLeast(1))
            var cur = fromStep
            while (cur > 0) {
                reverse.add(cur)
                cur -= stride
            }
            reverse.add(START_STEP)
            reverse.add(BASE_STEP)
            return reverse
        }
        return if (toStep > fromStep) {
            (fromStep..toStep).toList()
        } else {
            (fromStep downTo toStep).toList()
        }
    }

    fun isSafeGlobalTile(globalIndex: Int, isSixPlayer: Boolean = false): Boolean =
        globalIndex in safeGlobalIndices(isSixPlayer)

    fun isSeatFinished(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        tokensToWin: Int = TOKENS_PER_SEAT,
        isSixPlayer: Boolean = false
    ): Boolean {
        val seatTokens = tokens[seat] ?: return false
        val maxPossible = seatTokens.size.coerceAtLeast(1)
        val required = tokensToWin.coerceIn(1, maxPossible)
        val goal = homeStep(isSixPlayer)
        return seatTokens.count { it == goal } >= required
    }

    fun nextActiveSeat(
        currentSeat: Int,
        activeSeats: List<Int>,
        finishOrder: List<Int>,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC
    ): Int {
        val sorted = activeSeats.distinct().sorted()
        if (sorted.isEmpty()) return currentSeat
        val unfinished = sorted.filter { it !in finishOrder }
        if (unfinished.isEmpty()) return currentSeat
        if (rules.teamMode2v2 && sorted.containsAll(listOf(0, 1, 2, 3))) {
            // In 2v2 mode, a finished partner keeps rolling on their turn to help their teammate!
            val eligible = sorted.filter { s ->
                s !in finishOrder || (rules.partnerSeatOf(s)?.let { it !in finishOrder } == true)
            }
            if (eligible.isNotEmpty()) {
                return eligible.firstOrNull { it > currentSeat } ?: eligible.first()
            }
        }
        return unfinished.firstOrNull { it > currentSeat } ?: unfinished.first()
    }

    /**
     * In 2v2 mode, returns the teammate's seat if [seat] has already finished all their tokens;
     * otherwise returns [seat] itself.
     */
    fun effectiveControllableSeat(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        finishOrder: List<Int>,
        rules: LudoRulesConfig,
        isSixPlayer: Boolean = false
    ): Int {
        if (!rules.teamMode2v2 || isSixPlayer) return seat
        val partner = rules.partnerSeatOf(seat) ?: return seat
        val seatFinished = seat in finishOrder ||
            isSeatFinished(tokens, seat, rules.tokensPerPlayer, isSixPlayer)
        val partnerFinished = partner in finishOrder ||
            isSeatFinished(tokens, partner, rules.tokensPerPlayer, isSixPlayer)
        return if (seatFinished && !partnerFinished) partner else seat
    }

    /**
     * Strictly skips any player where `isLeft` (`status == "LEFT"` or `removedByHost == true`)
     * or already in [finishOrder]. Returns the next active seat, or -1 if none remain.
     */
    fun getNextActivePlayerIndex(
        players: List<LudoPlayer>,
        currentSeat: Int,
        finishOrder: List<Int> = emptyList()
    ): Int {
        val eligibleSeats = players
            .filter { !it.isLeft && !it.removedByHost && it.seat !in finishOrder }
            .map { it.seat }
            .distinct()
            .sorted()
        if (eligibleSeats.isEmpty()) return -1
        return eligibleSeats.firstOrNull { it > currentSeat } ?: eligibleSeats.first()
    }

    fun isExitRoll(dice: Int, exitOnOneOrSix: Boolean = false): Boolean =
        dice == 6 || (exitOnOneOrSix && dice == 1)

    fun canTokenMove(
        step: Int,
        dice: Int,
        isSixPlayer: Boolean = false,
        exitOnOneOrSix: Boolean = false
    ): Boolean {
        if (dice !in 1..6) return false
        val laneEnd = homeLaneEndStep(isSixPlayer)
        val goal = homeStep(isSixPlayer)
        return when {
            step == BASE_STEP -> isExitRoll(dice, exitOnOneOrSix)
            step in START_STEP..laneEnd -> step + dice <= goal
            else -> false
        }
    }

    /**
     * Returns true if an opponent blockade (2+ same-color tokens on one outer-track square)
     * sits on or between `(fromStep, toStep]` and blocks [movingSeat] from passing/landing.
     */
    fun isBlockedByOpponentWall(
        tokens: Map<Int, List<Int>>,
        movingSeat: Int,
        fromStep: Int,
        toStep: Int,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        excludedSeats: Set<Int> = emptySet()
    ): Boolean {
        if (rules.safeBlocks != SafeBlockMode.BLOCKADE) return false
        val lastOuter = outerLastStep(isSixPlayer)
        val checkStart = if (fromStep == BASE_STEP) START_STEP else fromStep + 1
        val checkEnd = minOf(toStep, lastOuter)
        if (checkStart > checkEnd) return false

        for (step in checkStart..checkEnd) {
            val gIdx = toGlobalOuterIndex(movingSeat, step, isSixPlayer) ?: continue
            for ((oppSeat, oppTokens) in tokens) {
                if (oppSeat == movingSeat || oppSeat in excludedSeats) continue
                if (rules.areTeammates(movingSeat, oppSeat)) continue
                val stackCount = oppTokens.count { s ->
                    toGlobalOuterIndex(oppSeat, s, isSixPlayer) == gIdx
                }
                if (stackCount >= 2) return true
            }
        }
        return false
    }

    fun computeMovableTokens(
        tokens: List<Int>,
        dice: Int,
        isSixPlayer: Boolean = false,
        exitOnOneOrSix: Boolean = false
    ): List<Int> {
        if (dice !in 1..6) return emptyList()
        val laneEnd = homeLaneEndStep(isSixPlayer)
        val goal = homeStep(isSixPlayer)
        return tokens.indices.filter { idx ->
            val pos = tokens[idx]
            when {
                pos == BASE_STEP -> isExitRoll(dice, exitOnOneOrSix)
                pos in START_STEP..laneEnd -> pos + dice <= goal
                else -> false
            }
        }
    }

    fun getValidTokenIndices(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        excludedSeats: Set<Int> = emptySet()
    ): List<Int> {
        val controlSeat = effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSixPlayer)
        val seatTokens = game.tokensForSeat(controlSeat)
        val raw = computeMovableTokens(seatTokens, dice, isSixPlayer, rules.exitOnOneOrSix)
        if (rules.safeBlocks != SafeBlockMode.BLOCKADE) return raw
        return raw.filter { idx ->
            val fromStep = seatTokens[idx]
            val toStep = if (fromStep == BASE_STEP) START_STEP else fromStep + dice
            !isBlockedByOpponentWall(
                tokens = game.tokens,
                movingSeat = controlSeat,
                fromStep = fromStep,
                toStep = toStep,
                isSixPlayer = isSixPlayer,
                rules = rules,
                excludedSeats = excludedSeats
            )
        }
    }

    /** Equivalent tokens have the same destination. Manual selection remains available in the UI. */
    fun findAutoMoveTokenIndex(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC
    ): Int? {
        val controlSeat = effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSixPlayer)
        val valid = getValidTokenIndices(game, seat, dice, isSixPlayer, rules)
        val steps = game.tokensForSeat(controlSeat)
        return valid.firstOrNull()?.takeIf { first -> valid.all { steps[it] == steps[first] } }
    }

    /**
     * Checks whether moving `seat`'s token onto `targetStep` captures an unprotected opponent token.
     * Skips any opponent seat currently protected by `shieldedSeats`, `excludedSeats`, or teammate in 2v2 mode.
     * Returns Pair(capturedSeat, capturedTokenIdx) or null.
     */
    fun findCapturableOpponent(
        tokens: Map<Int, List<Int>>,
        movingSeat: Int,
        targetStep: Int,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet(),
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC
    ): Pair<Int, Int>? {
        val targetGlobal = toGlobalOuterIndex(movingSeat, targetStep, isSixPlayer) ?: return null
        if (isSafeGlobalTile(targetGlobal, isSixPlayer)) return null

        // Group opponent tokens on targetGlobal by opponent seat
        for ((oppSeat, oppTokens) in tokens) {
            if (oppSeat == movingSeat) continue
            if (rules.areTeammates(movingSeat, oppSeat)) continue
            if (oppSeat in shieldedSeats || oppSeat in excludedSeats) continue
            val matchingIndices = oppTokens.indices.filter { idx ->
                toGlobalOuterIndex(oppSeat, oppTokens[idx], isSixPlayer) == targetGlobal
            }
            // Protected safe block rule: 2+ tokens of same color stacked cannot be captured
            if (matchingIndices.size == 1) {
                return oppSeat to matchingIndices.first()
            }
        }
        return null
    }

    /**
     * Returns true if a token at `step` on the outer track is NOT on a safe square and has at
     * least one opponent token sitting 1..6 tiles behind it on the outer loop.
     */
    fun isTokenInDanger(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        step: Int,
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): Boolean {
        val myGlobal = toGlobalOuterIndex(seat, step, isSixPlayer) ?: return false
        if (isSafeGlobalTile(myGlobal, isSixPlayer)) return false
        // Protected same-color stack (2+ tokens on the same outer square cannot be captured)
        val sameTileCount = tokens[seat].orEmpty().count { s ->
            toGlobalOuterIndex(seat, s, isSixPlayer) == myGlobal
        }
        if (sameTileCount >= 2) return false
        val loopSize = outerLoopSize(isSixPlayer)
        val lastOuter = outerLastStep(isSixPlayer)
        for ((oppSeat, oppTokens) in tokens) {
            if (oppSeat == seat || oppSeat in excludedSeats) continue
            for (oppStep in oppTokens) {
                val oppGlobal = toGlobalOuterIndex(oppSeat, oppStep, isSixPlayer) ?: continue
                val distanceBehind = (myGlobal - oppGlobal + loopSize) % loopSize
                if (distanceBehind in 1..6 && oppStep + distanceBehind <= lastOuter) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Auto-Lucky smart dice engine for Admin:
     * Evaluates all legal dice values 1..6 for `seat` and picks the highest-advantage roll.
     */
    fun pickSmartAdminDice(
        game: LudoGameState,
        seat: Int,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): Int {
        val seatTokens = game.tokensForSeat(seat)
        val goal = homeStep(isSixPlayer)
        val lastOuter = outerLastStep(isSixPlayer)
        val laneStart = homeLaneStartStep(isSixPlayer)
        var bestDice = 6
        var bestScore = Int.MIN_VALUE

        val avoidSix = game.consecutiveSixes >= 2
        val maxDice = if (avoidSix && (1..5).any { getValidTokenIndices(game, seat, it, isSixPlayer).isNotEmpty() }) 5 else 6
        if (avoidSix && maxDice == 5) {
            bestDice = 1
        }
        for (dice in 1..maxDice) {
            val validIndices = getValidTokenIndices(game, seat, dice, isSixPlayer)
            if (validIndices.isEmpty()) continue

            var diceBestScore = Int.MIN_VALUE
            for (idx in validIndices) {
                val currentStep = seatTokens[idx]
                val targetStep = if (currentStep == BASE_STEP) START_STEP else currentStep + dice
                val targetGlobal = toGlobalOuterIndex(seat, targetStep, isSixPlayer)
                val landsHome = targetStep == goal
                val captures = findCapturableOpponent(
                    tokens = game.tokens,
                    movingSeat = seat,
                    targetStep = targetStep,
                    shieldedSeats = shieldedSeats,
                    isSixPlayer = isSixPlayer,
                    excludedSeats = excludedSeats
                ) != null
                val unlocks = currentStep == BASE_STEP && dice == 6
                val currentlyInDanger = currentStep in START_STEP..lastOuter &&
                    isTokenInDanger(game.tokens, seat, currentStep, isSixPlayer, excludedSeats)
                val targetIsSafe = targetStep >= laneStart ||
                    (targetGlobal != null && isSafeGlobalTile(targetGlobal, isSixPlayer))
                val targetInDanger = targetStep in START_STEP..lastOuter &&
                    !targetIsSafe &&
                    isTokenInDanger(game.tokens, seat, targetStep, isSixPlayer, excludedSeats)

                val score = when {
                    landsHome -> 100_000 + currentStep
                    captures -> 50_000 + targetStep * 10
                    unlocks -> 30_000 + (if (seatTokens.count { it == BASE_STEP } == TOKENS_PER_SEAT) 5_000 else 0)
                    currentlyInDanger && targetIsSafe -> 22_000 + targetStep
                    currentlyInDanger && !targetInDanger -> 18_000 + targetStep
                    targetIsSafe -> 12_000 + targetStep
                    !targetInDanger -> 6_000 + targetStep * 10 + dice
                    else -> 2_000 + targetStep * 5 + dice
                }
                if (score > diceBestScore) {
                    diceBestScore = score
                }
            }

            if (diceBestScore > bestScore) {
                bestScore = diceBestScore
                bestDice = dice
            }
        }
        return bestDice
    }

    /**
     * PBRS + binomial threat-probability smart move selection for timeout / offline autopilot.
     */
    fun chooseSmartAutoMove(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        shieldedSeats: Set<Int> = emptySet(),
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet()
    ): Int? = LudoMathEngine.chooseBestMove(
        game = game,
        seat = seat,
        dice = dice,
        shieldedSeats = shieldedSeats,
        isSixPlayer = isSixPlayer,
        excludedSeats = excludedSeats
    )

    data class LudoMoveHint(
        val tokenIdx: Int,
        val fromStep: Int,
        val toStep: Int,
        val globalIdx: Int?,
        val isCapture: Boolean,
        val isBounty: Boolean,
        val isSafe: Boolean,
        val isHome: Boolean,
        val isHotTile: Boolean,
        val isHunted: Boolean
    )

    fun computeDynamicTurnMs(activeCount: Int): Long =
        turnDurationMsForPlayers(activeCount, isSnakes = false)

    fun progressScore(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        isSixPlayer: Boolean = false
    ): Int {
        val goal = homeStep(isSixPlayer)
        return tokens[seat].orEmpty().sumOf { step ->
            when {
                step == BASE_STEP -> 0
                step >= goal -> goal + 1
                step >= START_STEP -> step + 1
                else -> 0
            }
        }
    }

    fun isInEndgame(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        isSixPlayer: Boolean = false
    ): Boolean {
        val seatTokens = tokens[seat] ?: return false
        if (seatTokens.isEmpty()) return false
        val goal = homeStep(isSixPlayer)
        val laneStart = homeLaneStartStep(isSixPlayer)
        val finishedCount = seatTokens.count { it >= goal }
        val inHomeLane = seatTokens.any { it in laneStart until goal }
        val nearFinish = seatTokens.any { it in (goal - 5) until goal }
        return finishedCount >= (seatTokens.size - 1).coerceAtLeast(1) || inHomeLane || nearFinish
    }

    /**
     * Returns the UNIQUE highest-progress active seat strictly ahead of runner-up,
     * or `null` when tied, empty, `< 2` seats, or no token has left Yard yet.
     */
    fun leaderSeatByProgress(
        tokens: Map<Int, List<Int>>,
        activeSeats: List<Int>,
        isSixPlayer: Boolean = false
    ): Int? {
        val distinct = activeSeats.distinct()
        if (distinct.size < 2) return null
        val ranked = distinct
            .map { seat -> seat to progressScore(tokens, seat, isSixPlayer) }
            .sortedByDescending { it.second }
        val top = ranked.first()
        val second = ranked[1]
        return if (top.second > 0 && top.second > second.second) top.first else null
    }

    fun computeCutAndDangerHints(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.DYNAMIC_ARENA,
        excludedSeats: Set<Int> = emptySet(),
        shieldedSeats: Set<Int> = emptySet()
    ): List<LudoMoveHint> {
        val validIndices = getValidTokenIndices(game, seat, dice, isSixPlayer, rules, excludedSeats)
        if (validIndices.isEmpty()) return emptyList()
        val controlSeat = effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSixPlayer)
        val seatTokens = game.tokensForSeat(controlSeat)
        val goal = homeStep(isSixPlayer)
        val laneStart = homeLaneStartStep(isSixPlayer)
        val lastOuter = outerLastStep(isSixPlayer)
        val activeSeats = (game.tokens.keys - excludedSeats).toList()
        val leaderSeat = leaderSeatByProgress(game.tokens, activeSeats, isSixPlayer)
        val seatInEndgame = isInEndgame(game.tokens, controlSeat, isSixPlayer)

        return validIndices.map { idx ->
            val fromStep = seatTokens.getOrElse(idx) { BASE_STEP }
            val toStep = if (fromStep == BASE_STEP) START_STEP else fromStep + dice
            val gIdx = toGlobalOuterIndex(controlSeat, toStep, isSixPlayer)
            val capturable = findCapturableOpponent(
                tokens = game.tokens,
                movingSeat = controlSeat,
                targetStep = toStep,
                shieldedSeats = shieldedSeats,
                isSixPlayer = isSixPlayer,
                excludedSeats = excludedSeats,
                rules = rules
            )
            val isCapture = capturable != null
            val isBounty = isCapture &&
                rules.bountyCutEnabled &&
                rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
                !seatInEndgame &&
                leaderSeat != null &&
                capturable?.first == leaderSeat
            val isSafe = toStep >= laneStart || (gIdx != null && isSafeGlobalTile(gIdx, isSixPlayer))
            val isHome = toStep == goal
            val isHotTile = rules.hotTilesEnabled &&
                rules.ruleset == ArenaRuleset.DYNAMIC_ARENA &&
                game.hotTileGlobalIdx >= 0 &&
                gIdx == game.hotTileGlobalIdx
            val isHunted = toStep in START_STEP..lastOuter &&
                !isSafe &&
                isTokenInDanger(
                    tokens = game.tokens.mapValues { (s, list) ->
                        if (s == controlSeat) list.toMutableList().apply { set(idx, toStep) } else list
                    },
                    seat = controlSeat,
                    step = toStep,
                    isSixPlayer = isSixPlayer,
                    excludedSeats = excludedSeats
                )
            LudoMoveHint(
                tokenIdx = idx,
                fromStep = fromStep,
                toStep = toStep,
                globalIdx = gIdx,
                isCapture = isCapture,
                isBounty = isBounty,
                isSafe = isSafe,
                isHome = isHome,
                isHotTile = isHotTile,
                isHunted = isHunted
            )
        }
    }

    fun computeMomentumForCut(
        isBounty: Boolean = false,
        cutStreak: Int = 1,
        inEndgame: Boolean = false
    ): Int = momentumGainLudo(
        bountyCutMade = isBounty,
        cutMade = !isBounty,
        cutStreakBonus = cutStreak >= 2,
        inEndgame = inEndgame
    )

    fun computeMomentumForNoMove(inEndgame: Boolean = false): Int =
        momentumGainLudo(noLegalMove = true, inEndgame = inEndgame)

    fun computeMomentumForTrailing(inEndgame: Boolean = false): Int =
        momentumGainLudo(isTrailing = true, inEndgame = inEndgame)

    fun computeMomentumForLowRoll(inEndgame: Boolean = false): Int =
        momentumGainLudo(rolledLow = true, inEndgame = inEndgame)

    fun computeMomentumForBountyCut(cutStreak: Int = 1, inEndgame: Boolean = false): Int =
        momentumGainLudo(
            bountyCutMade = true,
            cutStreakBonus = cutStreak >= 2,
            inEndgame = inEndgame
        )

    data class RollOutcome(
        val nextState: LudoGameState,
        val validTokenIndices: List<Int>,
        val wasTripleSix: Boolean
    )

    fun applyRoll(
        game: LudoGameState,
        seat: Int,
        dice: Int,
        activeSeats: List<Int>,
        nowMs: Long,
        ignoreTripleSixPenalty: Boolean = false,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        excludedSeats: Set<Int> = emptySet(),
        turnDurationMs: Long = if (game.turnDurationMs > 0L) game.turnDurationMs else TURN_DURATION_MS
    ): RollOutcome? {
        if (game.phase != LudoGamePhase.ROLL || game.turnSeat != seat || dice !in 1..6) {
            return null
        }

        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        val updatedSixesMap = if (dice == 6) {
            game.sixes + (seat to ((game.sixes[seat] ?: 0) + 1))
        } else {
            game.sixes
        }

        // Optional House Rule: FORFEIT_TURN on 3rd consecutive 6.
        // Default (BANNED) keeps triple sixes impossible at RNG level so 6->6->1..5 stays playable!
        if (rules.tripleSixRule == TripleSixRule.FORFEIT_TURN &&
            !ignoreTripleSixPenalty &&
            game.consecutiveSixes >= 2 &&
            dice == 6
        ) {
            val nextTurn = nextActiveSeat(seat, activeSeats, game.finishOrder, rules)
            val forfeited = game.copy(
                seq = nextSeq,
                actionSeq = nextSeq,
                turnSeat = nextTurn,
                phase = LudoGamePhase.ROLL,
                diceValue = 0,
                consecutiveSixes = 0,
                turnStartedAt = nowMs,
                turnExpiresAt = nowMs + turnDurationMs,
                turnDurationMs = turnDurationMs,
                sixes = updatedSixesMap,
                usedCardThisTurn = false,
                nudgeAppliedThisTurn = false,
                twinDiceActive = false,
                pendingTwinDice = emptyList(),
                lastAction = LudoLastAction(
                    seq = nextSeq,
                    type = LudoActionType.TRIPLE_SIX,
                    seat = seat,
                    dice = dice
                )
            )
            return RollOutcome(forfeited, emptyList(), wasTripleSix = true)
        }

        val nextSixes = if (dice == 6) (game.consecutiveSixes + 1).coerceAtMost(2) else 0
        val valid = getValidTokenIndices(game, seat, dice, isSixPlayer, rules, excludedSeats)
        val updated = game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnSeat = seat,
            phase = LudoGamePhase.MOVE,
            diceValue = dice,
            consecutiveSixes = nextSixes,
            turnStartedAt = if (game.turnStartedAt > 0L) game.turnStartedAt else nowMs,
            turnExpiresAt = if (game.turnExpiresAt > 0L) game.turnExpiresAt else if (game.turnStartedAt > 0L) game.turnStartedAt + turnDurationMs else nowMs + turnDurationMs,
            turnDurationMs = turnDurationMs,
            sixes = updatedSixesMap,
            pendingTwinDice = emptyList(),
            lastAction = LudoLastAction(
                seq = nextSeq,
                type = LudoActionType.ROLL,
                seat = seat,
                dice = dice
            )
        )
        return RollOutcome(updated, valid, wasTripleSix = false)
    }

    fun applySkipNoMoves(
        game: LudoGameState,
        activeSeats: List<Int>,
        nowMs: Long,
        isSixPlayer: Boolean = false,
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        excludedSeats: Set<Int> = emptySet(),
        turnDurationMs: Long = if (game.turnDurationMs > 0L) game.turnDurationMs else TURN_DURATION_MS
    ): LudoGameState? {
        if (game.phase != LudoGamePhase.MOVE) return null
        val seat = game.turnSeat
        if (getValidTokenIndices(game, seat, game.diceValue, isSixPlayer, rules, excludedSeats).isNotEmpty()) return null

        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        val nextTurn = nextActiveSeat(seat, activeSeats, game.finishOrder, rules)
        return game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnSeat = nextTurn,
            phase = LudoGamePhase.ROLL,
            diceValue = 0,
            consecutiveSixes = 0,
            turnStartedAt = nowMs,
            turnExpiresAt = nowMs + turnDurationMs,
            turnDurationMs = turnDurationMs,
            usedCardThisTurn = false,
            nudgeAppliedThisTurn = false,
            twinDiceActive = false,
            pendingTwinDice = emptyList(),
            lastAction = LudoLastAction(
                seq = nextSeq,
                type = LudoActionType.SKIP,
                seat = seat,
                dice = game.diceValue
            )
        )
    }

    data class MoveOutcome(
        val nextState: LudoGameState,
        val captured: Boolean,
        val reachedHome: Boolean,
        val seatFinishedNow: Boolean,
        val matchFinished: Boolean
    )

    fun applyMove(
        game: LudoGameState,
        seat: Int,
        tokenIdx: Int,
        activeSeats: List<Int>,
        nowMs: Long,
        shieldedSeats: Set<Int> = emptySet(),
        grantExtraTurnOverride: Boolean = false,
        tokensToWin: Int = TOKENS_PER_SEAT,
        isSixPlayer: Boolean = false,
        excludedSeats: Set<Int> = emptySet(),
        rules: LudoRulesConfig = LudoRulesConfig.CLASSIC,
        turnDurationMs: Long = if (game.turnDurationMs > 0L) game.turnDurationMs else TURN_DURATION_MS
    ): MoveOutcome? {
        if (game.phase != LudoGamePhase.MOVE || game.turnSeat != seat) return null
        val dice = game.diceValue
        val controlSeat = effectiveControllableSeat(game.tokens, seat, game.finishOrder, rules, isSixPlayer)
        val seatTokens = game.tokensForSeat(controlSeat)
        if (tokenIdx !in seatTokens.indices) return null

        val fromStep = seatTokens[tokenIdx]
        if (fromStep == BASE_STEP && !isExitRoll(dice, rules.exitOnOneOrSix)) return null
        if (!canTokenMove(fromStep, dice, isSixPlayer, rules.exitOnOneOrSix)) return null

        val goal = homeStep(isSixPlayer)
        val toStep = if (fromStep == BASE_STEP) START_STEP else fromStep + dice
        if (isBlockedByOpponentWall(game.tokens, controlSeat, fromStep, toStep, isSixPlayer, rules, excludedSeats)) {
            return null
        }

        val mutableTokens = game.tokens.mapValues { it.value.toMutableList() }.toMutableMap()
        val updatedSeatTokens = mutableTokens.getOrPut(controlSeat) {
            MutableList(seatTokens.size.coerceAtLeast(2)) { BASE_STEP }
        }
        updatedSeatTokens[tokenIdx] = toStep

        // Capture check on unprotected outer tile (respecting shielded Admin seats, teammates, and removed players)
        val captureTarget = findCapturableOpponent(
            tokens = mutableTokens.mapValues { it.value.toList() },
            movingSeat = controlSeat,
            targetStep = toStep,
            shieldedSeats = shieldedSeats,
            isSixPlayer = isSixPlayer,
            excludedSeats = excludedSeats,
            rules = rules
        )
        var capturedSeat = -1
        var capturedTokenIdx = -1
        if (captureTarget != null) {
            capturedSeat = captureTarget.first
            capturedTokenIdx = captureTarget.second
            mutableTokens[capturedSeat]?.set(capturedTokenIdx, BASE_STEP)
        }

        val captured = captureTarget != null
        val reachedHome = toStep == goal

        val finalTokens = mutableTokens.mapValues { it.value.toList() }
        val updatedFinishOrder = game.finishOrder.toMutableList()
        val effectiveTokensToWin = if (rules.tokensPerPlayer <= 2) minOf(tokensToWin, 2) else tokensToWin
        val seatFinishedNow = isSeatFinished(finalTokens, controlSeat, effectiveTokensToWin, isSixPlayer) &&
            controlSeat !in updatedFinishOrder
        if (seatFinishedNow) {
            updatedFinishOrder.add(controlSeat)
        }

        val sortedActive = activeSeats.sorted()
        val remainingUnfinished = sortedActive.filter { it !in updatedFinishOrder }
        val partnerOfControlled = rules.partnerSeatOf(controlSeat)
        val teamWon = rules.teamMode2v2 &&
            partnerOfControlled != null &&
            controlSeat in updatedFinishOrder &&
            partnerOfControlled in updatedFinishOrder

        val matchFinished = when {
            sortedActive.size <= 1 -> true
            teamWon -> true
            rules.finishMode == FinishMode.FIRST_ONLY && !rules.teamMode2v2 && seatFinishedNow -> true
            else -> remainingUnfinished.size <= 1
        }
        if (matchFinished) {
            remainingUnfinished.forEach { lastSeat ->
                if (lastSeat !in updatedFinishOrder) updatedFinishOrder.add(lastSeat)
            }
        }

        // Extra turn rules: rolled 6, optional capture bonus, optional home bonus, or Admin override / bounty / hot tile
        val canContinueTurn = !matchFinished &&
            (!seatFinishedNow || (rules.teamMode2v2 && controlSeat != seat))
        val grantExtraTurn = canContinueTurn &&
            (dice == 6 ||
                (captured && rules.bonusOnCapture) ||
                (reachedHome && rules.bonusOnHome) ||
                grantExtraTurnOverride)
        val nextTurnSeat = if (matchFinished) {
            seat
        } else if (grantExtraTurn) {
            seat
        } else {
            nextActiveSeat(seat, sortedActive, updatedFinishOrder, rules)
        }

        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        val nextConsecutiveSixes = if (grantExtraTurn && dice == 6) game.consecutiveSixes else 0
        val actionType = if (captured) LudoActionType.CAPTURE else LudoActionType.MOVE
        val updatedCaptures = if (captured) {
            game.captures + (controlSeat to ((game.captures[controlSeat] ?: 0) + 1))
        } else {
            game.captures
        }

        val nextState = game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnSeat = nextTurnSeat,
            phase = if (matchFinished) LudoGamePhase.FINISHED else LudoGamePhase.ROLL,
            diceValue = 0,
            consecutiveSixes = nextConsecutiveSixes,
            turnStartedAt = nowMs,
            turnExpiresAt = nowMs + turnDurationMs,
            turnDurationMs = turnDurationMs,
            tokens = finalTokens,
            captures = updatedCaptures,
            usedCardThisTurn = false,
            nudgeAppliedThisTurn = false,
            twinDiceActive = false,
            pendingTwinDice = emptyList(),
            lastAction = LudoLastAction(
                seq = nextSeq,
                type = actionType,
                seat = controlSeat,
                tokenIdx = tokenIdx,
                fromStep = fromStep,
                toStep = toStep,
                capturedSeat = capturedSeat,
                capturedTokenIdx = capturedTokenIdx,
                dice = dice
            ),
            finishOrder = updatedFinishOrder
        )

        return MoveOutcome(
            nextState = nextState,
            captured = captured,
            reachedHome = reachedHome,
            seatFinishedNow = seatFinishedNow,
            matchFinished = matchFinished
        )
    }

    /**
     * Deterministically chooses a tactical card for a player hitting 100% Momentum.
     * Eligible for [LudoTacticalCard.REVENGE_DEPLOY] only when the player still has >= 1 token in Yard.
     */
    fun selectLudoCardForPlayer(
        tokens: Map<Int, List<Int>>,
        seat: Int,
        roomSeed: Long,
        seq: Long,
        wasJustCut: Boolean = false
    ): LudoTacticalCard {
        val hasYardToken = tokens[seat].orEmpty().any { it == BASE_STEP }
        val pool = if (hasYardToken) {
            if (wasJustCut) {
                listOf(LudoTacticalCard.REVENGE_DEPLOY, LudoTacticalCard.REVENGE_DEPLOY, LudoTacticalCard.TWIN_DICE, LudoTacticalCard.TACTICAL_NUDGE)
            } else {
                listOf(LudoTacticalCard.TWIN_DICE, LudoTacticalCard.TACTICAL_NUDGE, LudoTacticalCard.REVENGE_DEPLOY)
            }
        } else {
            listOf(LudoTacticalCard.TWIN_DICE, LudoTacticalCard.TACTICAL_NUDGE)
        }
        val mixed = mixSeed(roomSeed, seq + seat * 31L)
        val idx = Math.floorMod(mixed, pool.size.toLong()).toInt()
        return pool[idx]
    }

    private fun mixSeed(seed: Long, salt: Long): Long {
        var z = seed xor (salt * -0x61c8864680b583ebL)
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /**
     * Adds [gain] to [uid]'s Momentum meter (clamped `0..100`) and automatically deals a ready
     * tactical card when reaching `100` outside endgame.
     */
    fun applyMomentumAndCard(
        game: LudoGameState,
        uid: String,
        seat: Int,
        gain: Int,
        isSixPlayer: Boolean,
        rules: LudoRulesConfig,
        wasJustCut: Boolean = false
    ): Pair<LudoGameState, LudoTacticalCard?> {
        if (gain <= 0 || uid.isBlank() ||
            rules.ruleset != ArenaRuleset.DYNAMIC_ARENA ||
            !rules.momentumCardsEnabled ||
            isInEndgame(game.tokens, seat, isSixPlayer)
        ) {
            return game to null
        }
        val cur = game.momentum[uid] ?: 0
        val updatedVal = applyMomentumGain(cur, gain)
        val hasCard = !game.readyCard[uid].isNullOrBlank()
        return if (updatedVal >= ArenaBalanceConstants.MOMENTUM_CARD_THRESHOLD && !hasCard) {
            val dealt = selectLudoCardForPlayer(
                tokens = game.tokens,
                seat = seat,
                roomSeed = game.roomSeed,
                seq = maxOf(game.seq, game.actionSeq),
                wasJustCut = wasJustCut
            )
            game.copy(
                momentum = game.momentum + (uid to 0),
                readyCard = game.readyCard + (uid to dealt.wire)
            ) to dealt
        } else {
            game.copy(
                momentum = game.momentum + (uid to updatedVal)
            ) to null
        }
    }

    /**
     * Applies all Dynamic Arena post-move twists atomically onto [outcome.nextState]:
     * Leader Bounty Cut, Cut Streak Overdrive, Sudden Heat Hot Tile claim & rotation,
     * victim comeback fuel, Safe-Star overstay release bonus, comeback deficit tracking,
     * round counter wrap, and drama banner sequencing.
     */
    fun enrichMoveOutcomeWithArenaTwists(
        preGame: LudoGameState,
        outcome: MoveOutcome,
        moverSeat: Int,
        moverUid: String,
        victimUid: String?,
        activeSeats: List<Int>,
        isSixPlayer: Boolean,
        rules: LudoRulesConfig
    ): LudoGameState {
        val action = outcome.nextState.lastAction
        val dynamicEnabled = rules.ruleset == ArenaRuleset.DYNAMIC_ARENA
        val moverInEndgame = isInEndgame(preGame.tokens, moverSeat, isSixPlayer)
        val preLeader = leaderSeatByProgress(preGame.tokens, activeSeats, isSixPlayer)
        val preLeaderScore = preLeader?.let { progressScore(preGame.tokens, it, isSixPlayer) } ?: 0
        val preMoverScore = progressScore(preGame.tokens, moverSeat, isSixPlayer)

        val isBountyCut = dynamicEnabled &&
            rules.bountyCutEnabled &&
            outcome.captured &&
            !moverInEndgame &&
            preLeader != null &&
            action.capturedSeat == preLeader

        val landedGlobal = toGlobalOuterIndex(action.seat, action.toStep, isSixPlayer)
        val fromGlobal = toGlobalOuterIndex(action.seat, action.fromStep, isSixPlayer)
        val hitHotTile = dynamicEnabled &&
            rules.hotTilesEnabled &&
            preGame.hotTileGlobalIdx >= 0 &&
            landedGlobal == preGame.hotTileGlobalIdx

        // Re-check turn continuation if Bounty Cut or Hot Tile grants a bonus roll!
        val grantsArenaBonus = !outcome.matchFinished &&
            (isBountyCut || (hitHotTile && !moverInEndgame))
        var state = outcome.nextState.copy(
            roomSeed = preGame.roomSeed,
            roundNumber = preGame.roundNumber,
            hotTileGlobalIdx = if (hitHotTile) -1 else preGame.hotTileGlobalIdx,
            hotTileExpiresRound = if (hitHotTile) preGame.hotTileExpiresRound else preGame.hotTileExpiresRound,
            turnSeat = if (grantsArenaBonus) moverSeat else outcome.nextState.turnSeat,
            consecutiveSixes = if (grantsArenaBonus && action.dice == 6) preGame.consecutiveSixes else outcome.nextState.consecutiveSixes
        )

        // Update cut streak & bounty counts
        var newCutStreak = 0
        if (outcome.captured && moverUid.isNotBlank()) {
            newCutStreak = (preGame.cutStreak[moverUid] ?: 0) + 1
            state = state.copy(cutStreak = state.cutStreak + (moverUid to newCutStreak))
            if (isBountyCut) {
                val nextBounty = (state.bountyCuts[moverUid] ?: 0) + 1
                state = state.copy(
                    bountyCuts = state.bountyCuts + (moverUid to nextBounty),
                    matchStats = state.matchStats.copy(
                        bountyCuts = state.matchStats.bountyCuts + (moverUid to nextBounty)
                    )
                )
            }
        } else if (moverUid.isNotBlank()) {
            state = state.copy(cutStreak = state.cutStreak + (moverUid to 0))
        }

        // Safe-Star overstay tracking
        val stars = starGlobalIndices(isSixPlayer)
        var leftOverstayedStar = false
        val moverStarKey = "$moverUid:${action.tokenIdx}"
        if (moverUid.isNotBlank()) {
            val prevStay = state.safeStarStayTurns[moverStarKey] ?: 0
            val fromWasStar = fromGlobal != null && fromGlobal in stars
            val toIsStar = landedGlobal != null && landedGlobal in stars
            val updatedStay = state.safeStarStayTurns.toMutableMap()
            if (fromWasStar && !toIsStar) {
                if (prevStay >= ArenaBalanceConstants.LUDO_SAFE_STAR_OVERSTAY_TURNS) {
                    leftOverstayedStar = true
                }
                updatedStay.remove(moverStarKey)
            }
            // Increment stay count on any other token of mover parked on a safe star
            val moverTokens = state.tokensForSeat(moverSeat)
            moverTokens.forEachIndexed { idx, step ->
                val g = toGlobalOuterIndex(moverSeat, step, isSixPlayer)
                val k = "$moverUid:$idx"
                if (g != null && g in stars && !(idx == action.tokenIdx && fromWasStar && !toIsStar)) {
                    updatedStay[k] = (updatedStay[k] ?: 0) + 1
                } else if (g == null || g !in stars) {
                    updatedStay.remove(k)
                }
            }
            state = state.copy(safeStarStayTurns = updatedStay)
        }

        // Track comeback peak (largest deficit overcome when overtaking leader or finishing)
        val postLeader = leaderSeatByProgress(state.tokens, activeSeats, isSixPlayer)
        if (moverUid.isNotBlank() && preLeader != null && preLeader != moverSeat) {
            val preDeficit = (preLeaderScore - preMoverScore).coerceAtLeast(0)
            val overtookOrFinished = postLeader == moverSeat || outcome.seatFinishedNow
            if (preDeficit >= 10 && overtookOrFinished) {
                val bestComeback = maxOf(state.biggestComebackTiles[moverUid] ?: 0, preDeficit)
                state = state.copy(
                    biggestComebackTiles = state.biggestComebackTiles + (moverUid to bestComeback),
                    matchStats = state.matchStats.copy(
                        biggestComebackTiles = state.matchStats.biggestComebackTiles + (moverUid to bestComeback)
                    )
                )
            }
        }

        // Momentum gains
        var drama = ""
        val isTrailing = preLeader != null && preLeader != moverSeat && preMoverScore < preLeaderScore
        if (dynamicEnabled && rules.momentumCardsEnabled) {
            val moverGain = momentumGainLudo(
                bountyCutMade = isBountyCut,
                cutMade = outcome.captured && !isBountyCut,
                landedHotTile = hitHotTile,
                isTrailing = isTrailing,
                rolledLow = action.dice in 1..2,
                leftOverstayedSafeStar = leftOverstayedStar,
                cutStreakBonus = outcome.captured && newCutStreak >= 2,
                inEndgame = moverInEndgame
            )
            val (afterMover, moverCard) = applyMomentumAndCard(
                game = state,
                uid = moverUid,
                seat = moverSeat,
                gain = moverGain,
                isSixPlayer = isSixPlayer,
                rules = rules
            )
            state = afterMover

            var victimCard: LudoTacticalCard? = null
            if (outcome.captured && !victimUid.isNullOrBlank()) {
                val victimInEndgame = isInEndgame(preGame.tokens, action.capturedSeat, isSixPlayer)
                val victimGain = momentumGainLudo(wasCutByEnemy = true, inEndgame = victimInEndgame)
                val (afterVictim, vCard) = applyMomentumAndCard(
                    game = state,
                    uid = victimUid,
                    seat = action.capturedSeat,
                    gain = victimGain,
                    isSixPlayer = isSixPlayer,
                    rules = rules,
                    wasJustCut = true
                )
                state = afterVictim
                victimCard = vCard
            }

            drama = when {
                isBountyCut -> "BOUNTY CUT! 🎯"
                outcome.captured && newCutStreak >= 3 -> "UNSTOPPABLE! 🔥"
                outcome.captured && newCutStreak == 2 -> "DOUBLE CUT! 🔥"
                hitHotTile -> "HOT TILE! +1"
                moverCard != null && isTrailing -> "COMEBACK SURGE ⚡"
                victimCard != null -> "COMEBACK SURGE ⚡"
                else -> ""
            }
        }

        // Round rotation & Sudden Heat Hot Tile spawn every 6 full rounds
        val turnAdvanced = !outcome.matchFinished && state.turnSeat != moverSeat
        if (turnAdvanced) {
            val wrappedRound = state.turnSeat <= moverSeat
            if (wrappedRound) {
                val nextRound = preGame.roundNumber + 1
                state = state.copy(roundNumber = nextRound)
                if (dynamicEnabled &&
                    rules.hotTilesEnabled &&
                    nextRound >= ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS &&
                    nextRound % ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS == 0
                ) {
                    val spawned = LudoDiceRng.pickHotTileGlobalIdx(
                        roomSeed = preGame.roomSeed,
                        roundNumber = nextRound,
                        isSixPlayer = isSixPlayer,
                        safeGlobalIndices = safeGlobalIndices(isSixPlayer)
                    )
                    state = state.copy(
                        hotTileGlobalIdx = spawned,
                        hotTileExpiresRound = nextRound + ArenaBalanceConstants.LUDO_HOT_TILE_INTERVAL_ROUNDS
                    )
                    if (drama.isBlank()) drama = "HOT TILE! +1"
                } else if (state.hotTileGlobalIdx >= 0 && nextRound >= state.hotTileExpiresRound) {
                    state = state.copy(hotTileGlobalIdx = -1)
                }
            }
        }

        if (drama.isNotBlank()) {
            state = state.copy(
                dramaBanner = drama,
                dramaBannerSeq = preGame.dramaBannerSeq + 1L
            )
        }
        return state
    }

    /**
     * Admin Instant Tool: Moves one base token (-1) for `seat` directly to Start (0).
     */
    fun applyForceUnlockToken(
        game: LudoGameState,
        seat: Int,
        nowMs: Long
    ): LudoGameState? {
        if (game.phase == LudoGamePhase.FINISHED) return null
        val seatTokens = game.tokensForSeat(seat)
        val baseIdx = seatTokens.indexOfFirst { it == BASE_STEP }
        if (baseIdx < 0) return null

        val mutableTokens = game.tokens.mapValues { it.value.toMutableList() }.toMutableMap()
        val updated = mutableTokens.getOrPut(seat) { MutableList(4) { BASE_STEP } }
        updated[baseIdx] = START_STEP
        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        return game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnStartedAt = nowMs,
            turnExpiresAt = nowMs + TURN_DURATION_MS,
            tokens = mutableTokens.mapValues { it.value.toList() },
            lastAction = LudoLastAction(
                seq = nextSeq,
                type = LudoActionType.MOVE,
                seat = seat,
                tokenIdx = baseIdx,
                fromStep = BASE_STEP,
                toStep = START_STEP,
                dice = 6
            )
        )
    }

    /**
     * Admin Instant Tool: Jumps the furthest unfinished token of `seat` directly into Home (56).
     */
    fun applyJumpTokenHome(
        game: LudoGameState,
        seat: Int,
        activeSeats: List<Int>,
        nowMs: Long,
        tokensToWin: Int = TOKENS_PER_SEAT,
        isSixPlayer: Boolean = false
    ): MoveOutcome? {
        if (game.phase == LudoGamePhase.FINISHED) return null
        val goal = homeStep(isSixPlayer)
        val seatTokens = game.tokensForSeat(seat)
        val targetIdx = seatTokens.indices
            .filter { seatTokens[it] < goal }
            .maxByOrNull { seatTokens[it] } ?: return null
        val fromStep = seatTokens[targetIdx]

        val mutableTokens = game.tokens.mapValues { it.value.toMutableList() }.toMutableMap()
        val updated = mutableTokens.getOrPut(seat) { MutableList(4) { BASE_STEP } }
        updated[targetIdx] = goal

        val finalTokens = mutableTokens.mapValues { it.value.toList() }
        val updatedFinishOrder = game.finishOrder.toMutableList()
        val seatFinishedNow = isSeatFinished(finalTokens, seat, tokensToWin, isSixPlayer) && seat !in updatedFinishOrder
        if (seatFinishedNow) updatedFinishOrder.add(seat)

        val sortedActive = activeSeats.sorted()
        val remainingUnfinished = sortedActive.filter { it !in updatedFinishOrder }
        val matchFinished = sortedActive.size <= 1 || remainingUnfinished.size <= 1
        if (matchFinished) {
            remainingUnfinished.forEach { if (it !in updatedFinishOrder) updatedFinishOrder.add(it) }
        }

        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        val nextTurn = when {
            matchFinished -> seat
            seatFinishedNow -> nextActiveSeat(seat, sortedActive, updatedFinishOrder)
            else -> game.turnSeat
        }
        val nextState = game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnSeat = nextTurn,
            phase = if (matchFinished) LudoGamePhase.FINISHED else game.phase,
            turnStartedAt = nowMs,
            turnExpiresAt = nowMs + TURN_DURATION_MS,
            tokens = finalTokens,
            lastAction = LudoLastAction(
                seq = nextSeq,
                type = LudoActionType.MOVE,
                seat = seat,
                tokenIdx = targetIdx,
                fromStep = fromStep,
                toStep = goal,
                dice = 6
            ),
            finishOrder = updatedFinishOrder
        )
        return MoveOutcome(
            nextState = nextState,
            captured = false,
            reachedHome = true,
            seatFinishedNow = seatFinishedNow,
            matchFinished = matchFinished
        )
    }

    /**
     * Admin Instant Tool: Grants `seat` an immediate roll turn cleanly.
     */
    fun applyGrantExtraTurn(
        game: LudoGameState,
        seat: Int,
        nowMs: Long
    ): LudoGameState? {
        if (game.phase == LudoGamePhase.FINISHED || seat in game.finishOrder) return null
        val nextSeq = maxOf(game.seq, game.actionSeq) + 1L
        return game.copy(
            seq = nextSeq,
            actionSeq = nextSeq,
            turnSeat = seat,
            phase = LudoGamePhase.ROLL,
            diceValue = 0,
            consecutiveSixes = 0,
            turnStartedAt = nowMs,
            turnExpiresAt = nowMs + TURN_DURATION_MS,
            lastAction = LudoLastAction(
                seq = nextSeq,
                type = LudoActionType.NONE,
                seat = seat
            )
        )
    }
}
