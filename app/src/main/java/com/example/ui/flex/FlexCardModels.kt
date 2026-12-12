package com.example.ui.flex

import androidx.annotation.ColorInt
import androidx.compose.runtime.Immutable
import com.example.chess.ChessEngineHelper
import com.example.chess.ChessPieceType
import com.example.chess.ChessRoom
import com.example.chess.ChessSide
import com.example.data.UserProfile
import com.example.dots.DotsRoom
import com.example.ludo.LudoBoardUiState
import com.example.ludo.LudoEngine
import com.example.ludo.LudoMatchAwardsCalculator
import com.example.ludo.LudoSeat
import com.example.snakes.SnakesRoom
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 4 switchable high-contrast Neo-Brutalist poster colorways for 1080x1920 Story Flex Cards.
 */
@Immutable
enum class FlexCardPalette(
    val label: String,
    @ColorInt val canvasBg: Int,
    @ColorInt val gridLine: Int,
    @ColorInt val cardSurface: Int,
    @ColorInt val heroFill: Int,
    @ColorInt val heroText: Int,
    @ColorInt val secondaryFill: Int,
    @ColorInt val secondaryText: Int,
    @ColorInt val stickerFill: Int,
    @ColorInt val stickerText: Int,
    @ColorInt val bannerFill: Int,
    @ColorInt val bannerText: Int,
    @ColorInt val ink: Int,
    @ColorInt val border: Int,
    @ColorInt val shadow: Int,
    @ColorInt val footerBg: Int,
    @ColorInt val footerText: Int,
    @ColorInt val evalPositiveFill: Int,
    @ColorInt val evalNegativeFill: Int
) {
    ACID_PAPER(
        label = "Acid Paper",
        canvasBg = 0xFFFAF5E8.toInt(),
        gridLine = 0x1A0E0E0E,
        cardSurface = 0xFFFCF9F1.toInt(),
        heroFill = 0xFFC8FF2E.toInt(),
        heroText = 0xFF0D0D0D.toInt(),
        secondaryFill = 0xFFFF5226.toInt(),
        secondaryText = 0xFFFFFFFF.toInt(),
        stickerFill = 0xFFFFD426.toInt(),
        stickerText = 0xFF0D0D0D.toInt(),
        bannerFill = 0xFFFFD426.toInt(),
        bannerText = 0xFF0D0D0D.toInt(),
        ink = 0xFF0D0D0D.toInt(),
        border = 0xFF0D0D0D.toInt(),
        shadow = 0xFF0D0D0D.toInt(),
        footerBg = 0xFFFFFFFF.toInt(),
        footerText = 0xFF0D0D0D.toInt(),
        evalPositiveFill = 0xFFF3ECDC.toInt(),
        evalNegativeFill = 0xFF2B2B2B.toInt()
    ),
    TERRACOTTA_ZINE(
        label = "Terracotta",
        canvasBg = 0xFFEB562C.toInt(),
        gridLine = 0x200D0D0D,
        cardSurface = 0xFFFDF8EE.toInt(),
        heroFill = 0xFFFDF8EE.toInt(),
        heroText = 0xFF0D0D0D.toInt(),
        secondaryFill = 0xFF0D0D0D.toInt(),
        secondaryText = 0xFFFDF8EE.toInt(),
        stickerFill = 0xFFD4FF38.toInt(),
        stickerText = 0xFF0D0D0D.toInt(),
        bannerFill = 0xFFD4FF38.toInt(),
        bannerText = 0xFF0D0D0D.toInt(),
        ink = 0xFF0D0D0D.toInt(),
        border = 0xFF0D0D0D.toInt(),
        shadow = 0xFF0D0D0D.toInt(),
        footerBg = 0xFFFDF8EE.toInt(),
        footerText = 0xFF0D0D0D.toInt(),
        evalPositiveFill = 0xFFEDE4D2.toInt(),
        evalNegativeFill = 0xFF211C1A.toInt()
    ),
    COBALT_POP(
        label = "Cobalt Pop",
        canvasBg = 0xFF2E5BFF.toInt(),
        gridLine = 0x24FFFFFF,
        cardSurface = 0xFFFFFFFF.toInt(),
        heroFill = 0xFFFFD426.toInt(),
        heroText = 0xFF0D0D0D.toInt(),
        secondaryFill = 0xFFFF5DA2.toInt(),
        secondaryText = 0xFFFFFFFF.toInt(),
        stickerFill = 0xFFFF5DA2.toInt(),
        stickerText = 0xFFFFFFFF.toInt(),
        bannerFill = 0xFFFFD426.toInt(),
        bannerText = 0xFF0D0D0D.toInt(),
        ink = 0xFF0D0D0D.toInt(),
        border = 0xFF0D0D0D.toInt(),
        shadow = 0xFF0D0D0D.toInt(),
        footerBg = 0xFFFFFFFF.toInt(),
        footerText = 0xFF0D0D0D.toInt(),
        evalPositiveFill = 0xFFE9EEFF.toInt(),
        evalNegativeFill = 0xFF1A1D29.toInt()
    ),
    MIDNIGHT_VOLT(
        label = "Midnight Volt",
        canvasBg = 0xFF111111.toInt(),
        gridLine = 0x1EFFFFFF,
        cardSurface = 0xFF1A1A1E.toInt(),
        heroFill = 0xFFCCFF00.toInt(),
        heroText = 0xFF0D0D0D.toInt(),
        secondaryFill = 0xFFFF5C28.toInt(),
        secondaryText = 0xFFFFFFFF.toInt(),
        stickerFill = 0xFFFF5C28.toInt(),
        stickerText = 0xFFFFFFFF.toInt(),
        bannerFill = 0xFFCCFF00.toInt(),
        bannerText = 0xFF0D0D0D.toInt(),
        ink = 0xFFFFFFFF.toInt(),
        border = 0xFFFFFFFF.toInt(),
        shadow = 0xFFFFFFFF.toInt(),
        footerBg = 0xFF17171A.toInt(),
        footerText = 0xFFFFFFFF.toInt(),
        evalPositiveFill = 0xFF333B22.toInt(),
        evalNegativeFill = 0xFF08080A.toInt()
    )
}

@Immutable
sealed interface FlexCardData {
    val topPillTag: String
    val headline: String
    val stickerText: String
    val playerName: String
    val playerHandle: String
    val avatarUrl: String

    @Immutable
    data class ChessMatchFlex(
        override val topPillTag: String = "CHESS REVIEW",
        override val headline: String,
        override val stickerText: String,
        override val playerName: String,
        override val playerHandle: String,
        override val avatarUrl: String,
        val accuracyPercent: Float,
        val estimatedElo: Int,
        val openingEcoLabel: String,
        val evalHistory: List<Float>,
        val brilliantCount: Int,
        val greatCount: Int,
        val bestCount: Int,
        val blunderCount: Int,
        val ratingDeltaLabel: String,
        val opponentName: String,
        val moveCount: Int,
        val resultReason: String
    ) : FlexCardData {
        companion object {
            fun fromChessRoom(
                room: ChessRoom,
                currentUserId: String,
                currentUserHandle: String = ""
            ): ChessMatchFlex {
                val game = room.game
                val me = room.players[currentUserId] ?: room.whitePlayer ?: room.blackPlayer
                val opponent = room.players.values.firstOrNull { it.uid != me?.uid }
                val mySide = me?.sideEnum ?: ChessSide.WHITE
                val iWon = game.winnerUid.isNotBlank() && game.winnerUid == currentUserId
                val isDraw = game.winnerUid.isBlank()
                val reasonUpper = game.resultReason.uppercase()

                val headline = when {
                    isDraw -> "CLUTCH DRAW."
                    reasonUpper.contains("CHECKMATE") || reasonUpper.contains("MATE") ->
                        if (iWon) "CHECKMATE." else "OUTPLAYED."
                    reasonUpper.contains("TIME") || reasonUpper.contains("FLAG") ->
                        if (iWon) "TIME'S UP." else "FLAGGED."
                    reasonUpper.contains("RESIGN") ->
                        if (iWon) "NO MERCY." else "RESIGNED."
                    iWon -> "ICE COLD."
                    else -> "REMATCH?"
                }

                // Real FEN-by-FEN material + center + check/mate evaluation across the game
                val evals = computeEvalSeries(
                    fenHistory = game.fenHistory.ifEmpty { listOf(ChessEngineHelper.INITIAL_FEN, game.fen) },
                    finalWinnerSide = game.winnerSide,
                    perspectiveSide = mySide
                )

                // Derive move quality distribution and accuracy from real eval deltas
                var brilliant = 0
                var great = 0
                var best = 0
                var blunder = 0
                var totalPenalty = 0f
                var myMovesAnalyzed = 0

                val sanList = game.moveHistorySan
                for (ply in sanList.indices) {
                    val moverIsWhite = (ply % 2 == 0)
                    val isMyMove = (moverIsWhite && mySide == ChessSide.WHITE) ||
                        (!moverIsWhite && mySide == ChessSide.BLACK)
                    if (!isMyMove) continue
                    myMovesAnalyzed++

                    val beforeEval = evals.getOrElse(ply) { 0f }
                    val afterEval = evals.getOrElse(ply + 1) { beforeEval }
                    val delta = afterEval - beforeEval
                    val san = sanList[ply]

                    when {
                        san.endsWith("#") || delta >= 2.6f -> {
                            brilliant++
                        }
                        delta >= 1.2f || (san.contains("+") && delta >= 0.4f) -> {
                            great++
                        }
                        delta <= -2.2f -> {
                            blunder++
                            totalPenalty += abs(delta).coerceAtMost(5f) * 3.8f
                        }
                        delta <= -0.8f -> {
                            totalPenalty += abs(delta) * 2.2f
                        }
                        else -> {
                            best++
                            totalPenalty += abs(delta).coerceAtMost(0.4f) * 0.8f
                        }
                    }
                }

                val moveCount = ((sanList.size + 1) / 2).coerceAtLeast(1)
                val avgLoss = if (myMovesAnalyzed > 0) totalPenalty / myMovesAnalyzed else 1.2f
                val rawAccuracy = (96.8f - avgLoss * 4.4f + (if (iWon) 2.2f else -1.6f))
                    .coerceIn(54.0f, 99.4f)
                val accuracy = (rawAccuracy * 10f).roundToInt() / 10f

                val estimatedElo = (950 + (accuracy - 50f) * 16.5f + if (iWon) 110f else if (isDraw) 35f else -40f)
                    .roundToInt()
                    .coerceIn(800, 2450)
                    .let { (it / 25) * 25 }

                val ratingDelta = when {
                    iWon -> "+${(10 + (accuracy / 12f).roundToInt()).coerceIn(11, 22)}"
                    isDraw -> "+2"
                    else -> "-${(8 + ((100f - accuracy) / 10f).roundToInt()).coerceIn(8, 16)}"
                }

                val sticker = when {
                    brilliant >= 2 -> "BRILLIANT !!"
                    iWon && accuracy >= 88f -> "NO MERCY"
                    iWon -> "OUTPLAYED"
                    isDraw -> "DEADLOCK"
                    else -> "REMATCH?"
                }

                val opening = detectOpeningEco(sanList)
                val meLabel = me?.bestName?.ifBlank { "YOU" } ?: "YOU"
                val resolvedHandle = currentUserHandle.ifBlank {
                    me?.username?.takeIf { it.isNotBlank() }?.let { "@${it.removePrefix("@")}" } ?: ""
                }

                return ChessMatchFlex(
                    topPillTag = "CHESS REVIEW",
                    headline = headline,
                    stickerText = sticker,
                    playerName = meLabel,
                    playerHandle = resolvedHandle,
                    avatarUrl = me?.avatarUrl.orEmpty(),
                    accuracyPercent = accuracy,
                    estimatedElo = estimatedElo,
                    openingEcoLabel = opening,
                    evalHistory = evals,
                    brilliantCount = brilliant,
                    greatCount = great,
                    bestCount = best.coerceAtLeast(if (myMovesAnalyzed > 0) 1 else 0),
                    blunderCount = blunder,
                    ratingDeltaLabel = ratingDelta,
                    opponentName = opponent?.bestName?.ifBlank { "RIVAL" } ?: "RIVAL",
                    moveCount = moveCount,
                    resultReason = game.resultReason.ifBlank { if (isDraw) "DRAW" else "CHECKMATE" }
                )
            }

            private fun computeEvalSeries(
                fenHistory: List<String>,
                finalWinnerSide: String,
                perspectiveSide: ChessSide
            ): List<Float> {
                val points = fenHistory.map { fen ->
                    evaluateFenForPerspective(fen, perspectiveSide)
                }.toMutableList()
                if (points.isEmpty()) points.add(0f)
                if (points.size == 1) points.add(0.4f)

                if (finalWinnerSide.isNotBlank()) {
                    val winnerIsPerspective = ChessSide.fromWire(finalWinnerSide) == perspectiveSide
                    val tailTarget = if (winnerIsPerspective) 6.5f else -6.5f
                    if (abs(points.last()) < 4.5f) {
                        points[points.lastIndex] = tailTarget
                    }
                }
                return points
            }

            private fun evaluateFenForPerspective(fen: String, perspective: ChessSide): Float {
                val placement = fen.substringBefore(" ")
                var whiteScore = 0f
                var blackScore = 0f
                var rank = 8
                var file = 0

                for (ch in placement) {
                    when {
                        ch == '/' -> {
                            rank--
                            file = 0
                        }
                        ch.isDigit() -> {
                            file += (ch - '0')
                        }
                        else -> {
                            val isWhite = ch.isUpperCase()
                            val pieceVal = when (ch.lowercaseChar()) {
                                'p' -> ChessPieceType.PAWN.materialValue.toFloat()
                                'n' -> ChessPieceType.KNIGHT.materialValue.toFloat() + 0.1f
                                'b' -> ChessPieceType.BISHOP.materialValue.toFloat() + 0.25f
                                'r' -> ChessPieceType.ROOK.materialValue.toFloat()
                                'q' -> ChessPieceType.QUEEN.materialValue.toFloat()
                                else -> 0f
                            }
                            val centerBonus = if (file in 2..5 && rank in 3..6) 0.18f else 0f
                            if (isWhite) whiteScore += pieceVal + centerBonus
                            else blackScore += pieceVal + centerBonus
                            file++
                        }
                    }
                }
                val whiteAdv = (whiteScore - blackScore).coerceIn(-7.5f, 7.5f)
                return if (perspective == ChessSide.WHITE) whiteAdv else -whiteAdv
            }

            private fun detectOpeningEco(san: List<String>): String {
                val m1 = san.getOrNull(0).orEmpty()
                val m2 = san.getOrNull(1).orEmpty()
                val m3 = san.getOrNull(2).orEmpty()
                val m4 = san.getOrNull(3).orEmpty()
                val m5 = san.getOrNull(4).orEmpty()
                return when {
                    m1 == "e4" && m2 == "e5" && m3 == "Nf3" && m4 == "Nc6" && m5 == "Bc4" -> "C50 · ITALIAN GAME"
                    m1 == "e4" && m2 == "e5" && m3 == "Nf3" && m4 == "Nc6" && m5 == "Bb5" -> "C60 · RUY LOPEZ"
                    m1 == "e4" && m2 == "e5" && m3 == "Nf3" && m4 == "Nf6" -> "C42 · PETROV DEFENSE"
                    m1 == "e4" && m2 == "e5" && m3 == "Bc4" -> "C23 · BISHOP'S OPENING"
                    m1 == "e4" && m2 == "e5" && m3 == "f4" -> "C30 · KING'S GAMBIT"
                    m1 == "e4" && m2 == "c5" -> "B20 · SICILIAN DEFENSE"
                    m1 == "e4" && m2 == "e6" -> "C00 · FRENCH DEFENSE"
                    m1 == "e4" && m2 == "c6" -> "B10 · CARO-KANN"
                    m1 == "e4" && m2 == "d5" -> "B01 · SCANDINAVIAN"
                    m1 == "d4" && m2 == "d5" && m3 == "c4" -> "D06 · QUEEN'S GAMBIT"
                    m1 == "d4" && m2 == "d5" && m3 == "Bf4" -> "D02 · LONDON SYSTEM"
                    m1 == "d4" && m2 == "Nf6" && m3 == "c4" -> "E60 · INDIAN DEFENSE"
                    m1 == "c4" -> "A10 · ENGLISH OPENING"
                    m1 == "Nf3" -> "A04 · RETI OPENING"
                    m1 == "e4" && m2 == "e5" -> "C20 · KING'S PAWN"
                    m1 == "d4" -> "D00 · QUEEN'S PAWN"
                    else -> "A00 · MORGAN CHESS"
                }
            }
        }
    }

    @Immutable
    data class LudoMatchFlex(
        override val topPillTag: String = "LUDO ARENA",
        override val headline: String,
        override val stickerText: String,
        override val playerName: String,
        override val playerHandle: String,
        override val avatarUrl: String,
        val mvpAwardTitle: String,
        val mvpAwardSubtitle: String,
        val captures: Int,
        val sixesRolled: Int,
        val pawnsHome: Int,
        val tokensToWin: Int,
        val rivalryLine: String?,
        val opponentSummary: String,
        val modeLabel: String
    ) : FlexCardData {
        companion object {
            fun fromLudoBoard(
                boardState: LudoBoardUiState,
                rivalryBadgeText: String?,
                currentUserId: String = "",
                currentUserHandle: String = ""
            ): LudoMatchFlex {
                val rankings = buildList {
                    addAll(boardState.game.finishOrder)
                    boardState.activeSeats.forEach { seat ->
                        if (seat !in this) add(seat)
                    }
                }
                val winnerSeat = rankings.firstOrNull()
                val winnerPlayer = winnerSeat?.let { boardState.playerBySeat(it) }
                val myPlayer = if (currentUserId.isNotBlank()) boardState.playerByUid(currentUserId) else null
                val mySeat = myPlayer?.seat
                val mePlayer = myPlayer ?: winnerPlayer
                val iWon = mySeat == null || mySeat == winnerSeat

                val tokensToWin = boardState.meta?.mode?.tokensToWin ?: LudoEngine.TOKENS_PER_SEAT
                val displaySeat = if (iWon) (mySeat ?: winnerSeat) else winnerSeat
                val seatCaptures = displaySeat?.let { boardState.game.captures[it] }
                    ?: boardState.game.captures.values.sum()
                val seatSixes = displaySeat?.let { boardState.game.sixes[it] }
                    ?: boardState.game.sixes.values.sum()
                val pawnsHome = displaySeat?.let { s ->
                    boardState.game.tokensForSeat(s).count { it == LudoEngine.HOME_STEP }
                } ?: tokensToWin

                val awards = LudoMatchAwardsCalculator.computeAwards(
                    players = boardState.orderedPlayers,
                    stats = boardState.game.matchStats,
                    winnerOrder = rankings
                )
                val topAward = awards.firstOrNull()
                val opponentNames = boardState.orderedPlayers
                    .filter { it.seat != displaySeat }
                    .map { it.displayName.ifBlank { it.handle }.ifBlank { LudoSeat.fromIndex(it.seat).label } }
                val opponentSummary = opponentNames.firstOrNull() ?: "ARENA TABLE"

                val headline = when {
                    iWon && seatCaptures >= 3 -> "BOARD OWNED."
                    iWon -> "LUDO ROYALTY."
                    seatCaptures >= 4 -> "PURE CHAOS."
                    else -> "GG TABLE."
                }

                val sticker = topAward?.title?.uppercase()?.take(16) ?: if (iWon) "LUDO MVP" else "REMATCH?"
                val winnerName = winnerPlayer?.displayName?.ifBlank { winnerPlayer.handle }
                    ?: winnerSeat?.let { LudoSeat.fromIndex(it).label }
                    ?: "CHAMPION"

                val resolvedHandle = currentUserHandle.ifBlank {
                    mePlayer?.handle?.takeIf { it.isNotBlank() }?.let { "@${it.removePrefix("@")}" } ?: ""
                }
                val modeLabel = when (boardState.meta?.mode) {
                    com.example.ludo.LudoGameMode.QUICK -> "Quick Ludo"
                    else -> "Classic Ludo"
                }

                return LudoMatchFlex(
                    topPillTag = "LUDO ARENA",
                    headline = headline,
                    stickerText = sticker,
                    playerName = winnerName,
                    playerHandle = resolvedHandle,
                    avatarUrl = winnerPlayer?.photoUrl.orEmpty(),
                    mvpAwardTitle = topAward?.title ?: "Board Boss",
                    mvpAwardSubtitle = topAward?.subtitle ?: "$seatCaptures cuts · $seatSixes sixes",
                    captures = seatCaptures,
                    sixesRolled = seatSixes,
                    pawnsHome = pawnsHome,
                    tokensToWin = tokensToWin,
                    rivalryLine = rivalryBadgeText?.takeIf { it.isNotBlank() },
                    opponentSummary = opponentSummary,
                    modeLabel = modeLabel
                )
            }
        }
    }

    @Immutable
    data class TabletopMatchFlex(
        override val topPillTag: String,
        override val headline: String,
        override val stickerText: String,
        override val playerName: String,
        override val playerHandle: String,
        override val avatarUrl: String,
        val winnerName: String,
        val opponentName: String,
        val stat1Label: String,
        val stat1Value: String,
        val stat2Label: String,
        val stat2Value: String,
        val stat3Label: String,
        val stat3Value: String,
        val matchupBanner: String
    ) : FlexCardData {
        companion object {
            fun fromSnakesRoom(
                room: SnakesRoom,
                currentUserId: String,
                currentUserHandle: String = ""
            ): TabletopMatchFlex {
                val winner = room.players[room.game.winnerUid] ?: room.orderedPlayers.firstOrNull()
                val iWon = room.game.winnerUid == currentUserId
                val rival = room.orderedPlayers.firstOrNull { it.uid != winner?.uid }
                val winnerPos = winner?.let { room.positionOf(it.uid) } ?: 100
                val rivalPos = rival?.let { room.positionOf(it.uid) } ?: 0
                val leadMargin = (winnerPos - rivalPos).coerceAtLeast(0)
                val turns = room.game.turnNumber.coerceAtLeast(1)

                val winnerName = winner?.bestName ?: "CHAMPION"
                val rivalName = rival?.bestName ?: "TABLE"
                val resolvedHandle = currentUserHandle.ifBlank {
                    room.players[currentUserId]?.username?.takeIf { it.isNotBlank() }
                        ?.let { "@${it.removePrefix("@")}" } ?: ""
                }

                return TabletopMatchFlex(
                    topPillTag = "SNAKES & LADDERS",
                    headline = if (iWon) "TO THE TOP." else "CROWN 100.",
                    stickerText = if (iWon) "UNDEFEATED" else "REMATCH?",
                    playerName = winnerName,
                    playerHandle = resolvedHandle,
                    avatarUrl = winner?.photoUrl.orEmpty(),
                    winnerName = winnerName,
                    opponentName = rivalName,
                    stat1Label = "FINISH SQ",
                    stat1Value = "$winnerPos",
                    stat2Label = "LEAD MARGIN",
                    stat2Value = "+$leadMargin",
                    stat3Label = "TOTAL TURNS",
                    stat3Value = "$turns",
                    matchupBanner = "${winnerName.uppercase()}  VS  ${rivalName.uppercase()}"
                )
            }

            fun fromDotsRoom(
                room: DotsRoom,
                currentUserId: String,
                currentUserHandle: String = ""
            ): TabletopMatchFlex {
                val ranked = room.orderedPlayers.sortedByDescending { room.game.scores[it.uid] ?: 0 }
                val winner = room.players[room.game.winnerUids.firstOrNull().orEmpty()] ?: ranked.firstOrNull()
                val runnerUp = ranked.firstOrNull { it.uid != winner?.uid }
                val iWon = currentUserId in room.game.winnerUids
                val isTie = room.game.winnerUids.size > 1

                val winnerScore = winner?.let { room.game.scores[it.uid] ?: 0 } ?: 0
                val runnerScore = runnerUp?.let { room.game.scores[it.uid] ?: 0 } ?: 0
                val margin = (winnerScore - runnerScore).coerceAtLeast(0)
                val bestChain = room.game.currentChainCount.coerceAtLeast(
                    room.game.lastClaimedBoxes.size.coerceAtLeast(1)
                )
                val totalBoxes = room.meta.gridSizeEnum.totalBoxes
                val winnerName = winner?.bestName ?: "CHAMPION"
                val rivalName = runnerUp?.bestName ?: "RIVAL"
                val resolvedHandle = currentUserHandle.ifBlank {
                    room.players[currentUserId]?.username?.takeIf { it.isNotBlank() }
                        ?.let { "@${it.removePrefix("@")}" } ?: ""
                }

                return TabletopMatchFlex(
                    topPillTag = "DOTS & BOXES",
                    headline = when {
                        isTie -> "DEAD EVEN."
                        iWon -> "BOXED IN."
                        else -> "GG GRID."
                    },
                    stickerText = if (bestChain >= 3) "CHAIN x$bestChain" else if (iWon) "GRID KING" else "REMATCH?",
                    playerName = winnerName,
                    playerHandle = resolvedHandle,
                    avatarUrl = winner?.avatarUrl.orEmpty(),
                    winnerName = winnerName,
                    opponentName = rivalName,
                    stat1Label = "BOXES",
                    stat1Value = "$winnerScore/$totalBoxes",
                    stat2Label = "WIN MARGIN",
                    stat2Value = "+$margin",
                    stat3Label = "GRID SIZE",
                    stat3Value = room.meta.gridSizeEnum.shortBadge,
                    matchupBanner = "${winnerName.uppercase()} $winnerScore — $runnerScore ${rivalName.uppercase()}"
                )
            }

            fun fromTruthDareSession(
                session: com.example.truthdare.TruthDareSession,
                currentUserId: String,
                currentUserHandle: String = ""
            ): TabletopMatchFlex {
                val ranked = session.rankedPlayers()
                val winnerPair = ranked.firstOrNull()
                val runnerPair = ranked.getOrNull(1)
                val winner = winnerPair?.first
                val winnerScore = winnerPair?.second
                val runner = runnerPair?.first
                val runnerScore = runnerPair?.second
                val iWon = winner?.uid == currentUserId

                val winnerName = winner?.bestName ?: "CHAMPION"
                val rivalName = runner?.bestName ?: "GROUP SQUAD"
                val resolvedHandle = currentUserHandle.ifBlank {
                    session.playerByUid(currentUserId)?.username?.takeIf { it.isNotBlank() }
                        ?.let { "@${it.removePrefix("@")}" } ?: ""
                }
                val winnerPts = winnerScore?.formattedPoints() ?: "0.0"
                val runnerPts = runnerScore?.formattedPoints() ?: "0.0"
                val rounds = session.completedPerformers.size.coerceAtLeast(session.currentRound.roundNumber).coerceAtLeast(1)
                val playerCount = session.participants.size.coerceAtLeast(session.players.size)

                return TabletopMatchFlex(
                    topPillTag = "TRUTH & DARE",
                    headline = if (iWon) "NO FEAR." else "BOLD MOVES.",
                    stickerText = "#1 · $winnerPts / 10",
                    playerName = winnerName,
                    playerHandle = resolvedHandle,
                    avatarUrl = winner?.photoUrl.orEmpty(),
                    winnerName = winnerName,
                    opponentName = rivalName,
                    stat1Label = "TOP SCORE",
                    stat1Value = "$winnerPts/10",
                    stat2Label = "PLAYERS",
                    stat2Value = "$playerCount",
                    stat3Label = "ROUNDS",
                    stat3Value = "$rounds",
                    matchupBanner = "${winnerName.uppercase()} $winnerPts — $runnerPts ${rivalName.uppercase()}"
                )
            }

            fun fromTruthDareLeaderboard(
                parsed: com.example.truthdare.ParsedTruthDareLeaderboard,
                currentUserHandle: String = ""
            ): TabletopMatchFlex {
                val winner = parsed.entries.firstOrNull()
                val runner = parsed.entries.getOrNull(1)
                val winnerName = winner?.name ?: "CHAMPION"
                val runnerName = runner?.name ?: parsed.groupName
                val winnerPts = winner?.scoreLabel ?: "0.0"
                val runnerPts = runner?.scoreLabel ?: "0.0"
                return TabletopMatchFlex(
                    topPillTag = "TRUTH & DARE · ${parsed.groupName.uppercase()}",
                    headline = "CROWNED.",
                    stickerText = "#1 · $winnerPts / 10",
                    playerName = winnerName,
                    playerHandle = currentUserHandle,
                    avatarUrl = winner?.photoUrl.orEmpty(),
                    winnerName = winnerName,
                    opponentName = runnerName,
                    stat1Label = "TOP SCORE",
                    stat1Value = "$winnerPts/10",
                    stat2Label = "PLAYERS",
                    stat2Value = "${parsed.entries.size}",
                    stat3Label = "ROUNDS",
                    stat3Value = "${parsed.totalRounds.coerceAtLeast(1)}",
                    matchupBanner = "${winnerName.uppercase()} $winnerPts — $runnerPts ${runnerName.uppercase()}"
                )
            }
        }
    }

    @Immutable
    data class CareerProfileFlex(
        override val topPillTag: String = "MORGAN CAREER",
        override val headline: String,
        override val stickerText: String = "CHALLENGE ME",
        override val playerName: String,
        override val playerHandle: String,
        override val avatarUrl: String,
        val rankTitle: String,
        val ludoWins: Int,
        val ludoMatches: Int,
        val ludoWinRate: Int,
        val bestStreak: Int,
        val totalCuts: Int,
        val friendsCount: Int,
        val messagesSent: Int,
        val statusLine: String
    ) : FlexCardData {
        companion object {
            fun fromUserProfile(
                userProfile: UserProfile?,
                friendsCount: Int,
                rankTitle: String
            ): CareerProfileFlex {
                val stats = userProfile?.effectiveLudoStats ?: com.example.data.LudoProfileStats()
                val name = userProfile?.displayName?.ifBlank { "Morgan Player" } ?: "Morgan Player"
                val handle = userProfile?.handleLabel ?: "@morgan"
                val headline = when {
                    stats.gamesWon >= 25 -> "GRANDMASTER."
                    stats.gamesWon >= 10 -> "ARENA BOSS."
                    stats.gamesWon >= 3 -> "ON A RUN."
                    else -> "PLAY ME."
                }
                val status = userProfile?.statusMessage?.ifBlank {
                    userProfile.bio.ifBlank { "Chess · Ludo · Live Voice on Morgan" }
                } ?: "Chess · Ludo · Live Voice on Morgan"

                return CareerProfileFlex(
                    topPillTag = "MORGAN CAREER",
                    headline = headline,
                    stickerText = "CHALLENGE ME",
                    playerName = name,
                    playerHandle = handle,
                    avatarUrl = userProfile?.photoURL.orEmpty(),
                    rankTitle = rankTitle,
                    ludoWins = stats.gamesWon,
                    ludoMatches = stats.gamesPlayed,
                    ludoWinRate = stats.winPercent,
                    bestStreak = stats.bestWinStreak,
                    totalCuts = stats.totalCuts,
                    friendsCount = friendsCount,
                    messagesSent = userProfile?.totalMessagesSent ?: 0,
                    statusLine = status
                )
            }
        }
    }
}
