package com.example.snakes

import com.example.data.MAX_ROOM_CHAT_MESSAGES
import com.example.data.NonRetryableRoomConflict
import com.example.data.RoomTxOutcome
import com.example.data.applyPathUpdates
import com.example.data.childPath
import com.example.data.commitRoomTransactionWithRetry
import com.example.data.commitSeat
import com.example.data.pruneRoomChat
import com.example.games.FirstTurnMode
import com.example.games.RoomSeatChangeEvent
import com.example.games.RoomSeatPlanner
import com.example.games.SeatPlanResult

import android.util.Log
import com.example.data.AppAuditLogger
import com.example.data.FirebaseProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

/**
 * Result of resolving a single dice roll deterministically for both RTDB multiplayer and Solo vs Bot.
 */
data class SnakesRollResolution(
    val lastRoll: SnakesLastRoll,
    val updatedPositions: Map<String, Int>,
    val nextTurnUid: String,
    val nextConsecutiveSixes: Int,
    val nextTurnStartPos: Int,
    val nextPhase: SnakesGamePhase,
    val nextStatus: SnakesRoomStatus,
    val winnerUid: String,
    val finishOrder: List<String>,
    val statusText: String,
    val grantedExtraTurn: Boolean,
    val updatedShields: Map<String, Int> = emptyMap(),
    val updatedMomentum: Map<String, Int> = emptyMap(),
    val updatedReadyCard: Map<String, String> = emptyMap(),
    val updatedSnakesBlocked: Map<String, Int> = emptyMap(),
    val updatedBumpsMade: Map<String, Int> = emptyMap(),
    val updatedBiggestComeback: Map<String, Int> = emptyMap(),
    val nextLadderBonusUsedThisTurn: Boolean = false,
    val triggeredWildcard: String = "",
    val dramaBanner: String = "",
    val turnDurationMs: Long = 13_000L
)

/**
 * Pure, deterministic Snakes & Ladders turn-resolution engine supporting
 * [com.example.ludo.ArenaRuleset.DYNAMIC_ARENA] (default), [com.example.ludo.ArenaRuleset.PURE_CLASSIC],
 * [SnakesMode.CLASSIC], [SnakesMode.RIVAL_CHAOS], and [com.example.ludo.SnakesGameMode] presets.
 */
object SnakesRulesEngine {
    val SNAKES: Map<Int, Int> get() = SnakesBoardPresets.SNAKES
    val LADDERS: Map<Int, Int> get() = SnakesBoardPresets.LADDERS

    private fun safeBumpLanding(rawPos: Int, preset: SnakesBoardPreset, targetSquare: Int): Int {
        var sq = rawPos.coerceIn(1, (targetSquare - 1).coerceAtLeast(1))
        var guard = 0
        while (sq > 1 && preset.snakes.containsKey(sq) && guard < 12) {
            sq--
            guard++
        }
        return sq
    }

    private fun selectSnakesCard(roomSeed: Long, turnNum: Int, seat: Int): com.example.ludo.SnakesTacticalCard {
        val pool = com.example.ludo.SnakesTacticalCard.entries
        var z = roomSeed xor ((turnNum.toLong() + seat * 37L) * -0x61c8864680b583ebL)
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z = z xor (z ushr 31)
        return pool[Math.floorMod(z, pool.size.toLong()).toInt()]
    }

    private fun applySnakesMomentumAndCard(
        momentum: MutableMap<String, Int>,
        readyCard: MutableMap<String, String>,
        uid: String,
        gain: Int,
        currentPos: Int,
        targetSquare: Int,
        roomSeed: Long,
        turnNum: Int,
        seat: Int
    ): com.example.ludo.SnakesTacticalCard? {
        if (gain <= 0 || uid.isBlank() || !SnakesDiceRng.canApplyCardAt(currentPos, targetSquare)) return null
        val updated = com.example.ludo.applyMomentumGain(momentum[uid] ?: 0, gain)
        val hasCard = !readyCard[uid].isNullOrBlank()
        return if (updated >= com.example.ludo.ArenaBalanceConstants.MOMENTUM_CARD_THRESHOLD && !hasCard) {
            val card = selectSnakesCard(roomSeed, turnNum, seat)
            momentum[uid] = 0
            readyCard[uid] = card.wire
            card
        } else {
            momentum[uid] = updated
            null
        }
    }

    fun resolveRoll(
        room: SnakesRoom,
        rollerUid: String,
        diceValue: Int,
        preset: SnakesBoardPreset,
        nowMs: Long = System.currentTimeMillis()
    ): SnakesRollResolution {
        val roller = room.players[rollerUid]
        val rollerName = roller?.bestName ?: "Player"
        val rollerSeat = roller?.seat ?: 0
        val ordered = room.activePlayers.ifEmpty { room.orderedPlayers.filter { !it.isLeft && !it.removedByHost } }
        val targetSquare = preset.targetSquare.coerceAtLeast(1)
        val isDynamic = room.meta.ruleset == com.example.ludo.ArenaRuleset.DYNAMIC_ARENA
        val dynamicTurnMs = SnakesLaddersDiceEngine.computeDynamicTurnMs(ordered.size)
        val roomSeed = room.game.roomSeed.takeIf { it != 0L } ?: room.meta.roomSeed
        val specialTilesRaw = room.game.specialTiles.ifEmpty { room.meta.specialTiles }
        val specialTiles = if (isDynamic) specialTilesRaw else emptyMap()
        val endgameLockPos = (targetSquare - com.example.ludo.ArenaBalanceConstants.SNAKES_ENDGAME_LOCK_OFFSET).coerceAtLeast(1)

        val currentPositions = room.positions.toMutableMap()
        val currentShields = room.shields.toMutableMap()
        val currentMomentum = room.game.momentum.toMutableMap()
        val currentReadyCard = room.game.readyCard.toMutableMap()
        val currentSnakesBlocked = room.game.snakesBlocked.toMutableMap()
        val currentBumpsMade = room.game.bumpsMade.toMutableMap()
        val currentComebacks = room.game.biggestComebackTiles.toMutableMap()

        val fromPos = (currentPositions[rollerUid] ?: 0).coerceIn(0, targetSquare)
        val consecutiveSixes = room.game.consecutiveSixes.coerceAtLeast(0)
        val turnStartPos = if (consecutiveSixes == 0) fromPos else room.game.turnStartPos.coerceIn(0, targetSquare)
        val rollId = "${nowMs}_${UUID.randomUUID().toString().take(6)}"
        val preLeaderPos = ordered.filter { it.uid != rollerUid }.maxOfOrNull { currentPositions[it.uid] ?: 0 } ?: 0
        val wasTrailing = fromPos < preLeaderPos
        val preDeficit = (preLeaderPos - fromPos).coerceAtLeast(0)

        // 1. Home Unlock Rule: PURE_CLASSIC preserves LOCKED_NEED_ONE; DYNAMIC_ARENA starts moving immediately from Roll 1!
        if (fromPos == 0 && !isDynamic) {
            if (diceValue != 1) {
                val nextUid = nextPlayerUid(ordered, rollerUid)
                val nextStart = currentPositions[nextUid] ?: 0
                val lastRoll = SnakesLastRoll(
                    rollId = rollId,
                    rollerUid = rollerUid,
                    value = diceValue,
                    fromPos = 0,
                    walkEndPos = 0,
                    finalPos = 0,
                    eventType = SnakesEventType.LOCKED_NEED_ONE,
                    timestamp = nowMs
                )
                return SnakesRollResolution(
                    lastRoll = lastRoll,
                    updatedPositions = currentPositions,
                    nextTurnUid = nextUid,
                    nextConsecutiveSixes = 0,
                    nextTurnStartPos = nextStart,
                    nextPhase = SnakesGamePhase.ROLLING,
                    nextStatus = SnakesRoomStatus.PLAYING,
                    winnerUid = room.game.winnerUid,
                    finishOrder = room.game.finishOrder,
                    statusText = "$rollerName rolled $diceValue • Need 1 to unlock!",
                    grantedExtraTurn = false,
                    updatedShields = currentShields,
                    updatedMomentum = currentMomentum,
                    updatedReadyCard = currentReadyCard,
                    updatedSnakesBlocked = currentSnakesBlocked,
                    updatedBumpsMade = currentBumpsMade,
                    updatedBiggestComeback = currentComebacks,
                    turnDurationMs = dynamicTurnMs
                )
            } else {
                currentPositions[rollerUid] = 1
                val lastRoll = SnakesLastRoll(
                    rollId = rollId,
                    rollerUid = rollerUid,
                    value = 1,
                    fromPos = 0,
                    walkEndPos = 1,
                    finalPos = 1,
                    eventType = SnakesEventType.NORMAL,
                    timestamp = nowMs
                )
                return SnakesRollResolution(
                    lastRoll = lastRoll,
                    updatedPositions = currentPositions,
                    nextTurnUid = rollerUid,
                    nextConsecutiveSixes = 1,
                    nextTurnStartPos = 0,
                    nextPhase = SnakesGamePhase.ROLLING,
                    nextStatus = SnakesRoomStatus.PLAYING,
                    winnerUid = room.game.winnerUid,
                    finishOrder = room.game.finishOrder,
                    statusText = "$rollerName rolled 1! Unlocked onto Sq 1 • Roll again!",
                    grantedExtraTurn = true,
                    updatedShields = currentShields,
                    updatedMomentum = currentMomentum,
                    updatedReadyCard = currentReadyCard,
                    updatedSnakesBlocked = currentSnakesBlocked,
                    updatedBumpsMade = currentBumpsMade,
                    updatedBiggestComeback = currentComebacks,
                    turnDurationMs = dynamicTurnMs
                )
            }
        }

        // 2. PURE_CLASSIC Triple-1 burn rule
        if (!isDynamic && diceValue == 1 && consecutiveSixes + 1 >= 3) {
            currentPositions[rollerUid] = turnStartPos
            val nextUid = nextPlayerUid(ordered, rollerUid)
            val nextStart = currentPositions[nextUid] ?: 0
            val lastRoll = SnakesLastRoll(
                rollId = rollId,
                rollerUid = rollerUid,
                value = diceValue,
                fromPos = fromPos,
                walkEndPos = fromPos,
                finalPos = turnStartPos,
                eventType = SnakesEventType.TRIPLE_ONE,
                timestamp = nowMs
            )
            val destLabel = if (turnStartPos <= 0) "Start" else "Sq $turnStartPos"
            return SnakesRollResolution(
                lastRoll = lastRoll,
                updatedPositions = currentPositions,
                nextTurnUid = nextUid,
                nextConsecutiveSixes = 0,
                nextTurnStartPos = nextStart,
                nextPhase = SnakesGamePhase.ROLLING,
                nextStatus = SnakesRoomStatus.PLAYING,
                winnerUid = room.game.winnerUid,
                finishOrder = room.game.finishOrder,
                statusText = "$rollerName rolled 3 ONES! Turn burned • Back to $destLabel",
                grantedExtraTurn = false,
                updatedShields = currentShields,
                updatedMomentum = currentMomentum,
                updatedReadyCard = currentReadyCard,
                updatedSnakesBlocked = currentSnakesBlocked,
                updatedBumpsMade = currentBumpsMade,
                updatedBiggestComeback = currentComebacks,
                turnDurationMs = dynamicTurnMs
            )
        }

        val tentative = fromPos + diceValue
        var walkEndPos: Int
        var finalPos: Int
        var eventType: SnakesEventType
        var bouncedOffFinish = false
        var shieldBlockedSnake = false
        var shieldPickedUp = false
        var boostedForward = false
        var specialExtraRoll = false
        var triggeredWildcardWire = ""
        var drama = ""
        var snakeDropAmount = 0

        if (tentative > targetSquare) {
            if (!isDynamic && room.meta.mode == SnakesMode.CLASSIC) {
                // PURE_CLASSIC exact-target rule: overshoot stays put
                val nextUid = nextPlayerUid(ordered, rollerUid)
                val nextStart = currentPositions[nextUid] ?: 0
                val lastRoll = SnakesLastRoll(
                    rollId = rollId,
                    rollerUid = rollerUid,
                    value = diceValue,
                    fromPos = fromPos,
                    walkEndPos = fromPos,
                    finalPos = fromPos,
                    eventType = SnakesEventType.OVERSHOOT,
                    timestamp = nowMs
                )
                return SnakesRollResolution(
                    lastRoll = lastRoll,
                    updatedPositions = currentPositions,
                    nextTurnUid = nextUid,
                    nextConsecutiveSixes = 0,
                    nextTurnStartPos = nextStart,
                    nextPhase = SnakesGamePhase.ROLLING,
                    nextStatus = SnakesRoomStatus.PLAYING,
                    winnerUid = room.game.winnerUid,
                    finishOrder = room.game.finishOrder,
                    statusText = "$rollerName needs exact ${targetSquare - fromPos} to crown $targetSquare",
                    grantedExtraTurn = false,
                    updatedShields = currentShields,
                    updatedMomentum = currentMomentum,
                    updatedReadyCard = currentReadyCard,
                    updatedSnakesBlocked = currentSnakesBlocked,
                    updatedBumpsMade = currentBumpsMade,
                    updatedBiggestComeback = currentComebacks,
                    dramaBanner = if (targetSquare - fromPos == 1) "NEED EXACT 1!" else "",
                    turnDurationMs = dynamicTurnMs
                )
            } else {
                // DYNAMIC_ARENA / Rival Chaos bounce-back off target finish square
                bouncedOffFinish = true
                walkEndPos = (targetSquare - (tentative - targetSquare)).coerceIn(1, targetSquare - 1)
                val snakeTail = preset.snakes[walkEndPos]
                val ladderTop = preset.ladders[walkEndPos]
                when {
                    snakeTail != null -> {
                        val heldShield = (currentShields[rollerUid] ?: 0) > 0
                        val cardShield = isDynamic && currentReadyCard[rollerUid] == com.example.ludo.SnakesTacticalCard.SNAKE_SHIELD.wire
                        if (heldShield || cardShield) {
                            if (heldShield) {
                                currentShields[rollerUid] = (currentShields[rollerUid] ?: 1) - 1
                            } else {
                                currentReadyCard.remove(rollerUid)
                            }
                            currentSnakesBlocked[rollerUid] = (currentSnakesBlocked[rollerUid] ?: 0) + 1
                            finalPos = walkEndPos
                            eventType = SnakesEventType.SHIELD_BLOCK
                            shieldBlockedSnake = true
                            drama = "SNAKE BLOCKED! 🛡️"
                        } else {
                            finalPos = snakeTail
                            snakeDropAmount = (walkEndPos - snakeTail).coerceAtLeast(0)
                            eventType = SnakesEventType.SNAKE
                        }
                    }
                    ladderTop != null -> {
                        finalPos = ladderTop
                        eventType = SnakesEventType.LADDER
                    }
                    else -> {
                        finalPos = walkEndPos
                        eventType = SnakesEventType.BOUNCE
                        drama = "BOUNCE BACK! ↩️"
                    }
                }
            }
        } else {
            walkEndPos = tentative
            val ladderTop = preset.ladders[walkEndPos]
            val snakeTail = preset.snakes[walkEndPos]
            val specialTile = specialTiles[walkEndPos]?.let { com.example.ludo.SnakesSpecialTileType.fromWire(it) }
            when {
                ladderTop != null -> {
                    finalPos = ladderTop
                    eventType = SnakesEventType.LADDER
                }
                snakeTail != null -> {
                    val heldShield = (currentShields[rollerUid] ?: 0) > 0
                    val cardShield = isDynamic && currentReadyCard[rollerUid] == com.example.ludo.SnakesTacticalCard.SNAKE_SHIELD.wire
                    if (heldShield || cardShield) {
                        if (heldShield) {
                            currentShields[rollerUid] = (currentShields[rollerUid] ?: 1) - 1
                        } else {
                            currentReadyCard.remove(rollerUid)
                        }
                        currentSnakesBlocked[rollerUid] = (currentSnakesBlocked[rollerUid] ?: 0) + 1
                        finalPos = walkEndPos
                        eventType = SnakesEventType.SHIELD_BLOCK
                        shieldBlockedSnake = true
                        drama = "SNAKE BLOCKED! 🛡️"
                    } else {
                        finalPos = snakeTail
                        snakeDropAmount = (walkEndPos - snakeTail).coerceAtLeast(0)
                        eventType = SnakesEventType.SNAKE
                    }
                }
                specialTile == com.example.ludo.SnakesSpecialTileType.SPRINT_3 -> {
                    val jumped = (walkEndPos + 3).coerceAtMost(endgameLockPos - 1).coerceAtLeast(walkEndPos)
                    finalPos = preset.ladders[jumped] ?: preset.snakes[jumped] ?: jumped
                    eventType = SnakesEventType.SPRINT_3
                    boostedForward = true
                    drama = "SPRINT +3! ⚡"
                }
                specialTile == com.example.ludo.SnakesSpecialTileType.FREE_SHIELD -> {
                    finalPos = walkEndPos
                    currentShields[rollerUid] = ((currentShields[rollerUid] ?: 0) + 1).coerceAtMost(2)
                    eventType = SnakesEventType.SHIELD_PICKUP
                    shieldPickedUp = true
                    drama = "SHIELD UP! 🛡️"
                }
                specialTile == com.example.ludo.SnakesSpecialTileType.EXTRA_ROLL -> {
                    finalPos = walkEndPos
                    eventType = SnakesEventType.EXTRA_ROLL
                    specialExtraRoll = true
                    drama = "EXTRA ROLL! 🎲"
                }
                specialTile == com.example.ludo.SnakesSpecialTileType.WILDCARD -> {
                    eventType = SnakesEventType.WILDCARD
                    val aheadRival = ordered
                        .filter { it.uid != rollerUid && (currentPositions[it.uid] ?: 0) in (walkEndPos + 1) until endgameLockPos }
                        .minByOrNull { currentPositions[it.uid] ?: Int.MAX_VALUE }
                    val outcome = SnakesDiceRng.rollWildcardOutcome(
                        roomSeed = roomSeed,
                        moveSeq = room.game.turnNumber + 1,
                        actorBehindLeader = aheadRival != null,
                        leaderPos = aheadRival?.let { currentPositions[it.uid] ?: 0 } ?: 0,
                        targetSquare = targetSquare
                    )
                    triggeredWildcardWire = outcome.wire
                    drama = outcome.shortBanner
                    finalPos = when (outcome) {
                        com.example.ludo.SnakesWildcardOutcome.SWAP_NEAREST_AHEAD -> {
                            if (aheadRival != null) {
                                val rivalPos = currentPositions[aheadRival.uid] ?: walkEndPos
                                currentPositions[aheadRival.uid] = walkEndPos
                                rivalPos
                            } else {
                                (walkEndPos + 5).coerceAtMost(endgameLockPos - 1)
                            }
                        }
                        com.example.ludo.SnakesWildcardOutcome.ROCKET_5 -> {
                            (walkEndPos + 5).coerceAtMost(endgameLockPos - 1).coerceAtLeast(walkEndPos)
                        }
                        com.example.ludo.SnakesWildcardOutcome.SHIELD_UP -> {
                            currentShields[rollerUid] = ((currentShields[rollerUid] ?: 0) + 1).coerceAtMost(2)
                            walkEndPos
                        }
                        com.example.ludo.SnakesWildcardOutcome.ALL_BACK_2 -> {
                            ordered.forEach { rival ->
                                if (rival.uid != rollerUid) {
                                    val rPos = currentPositions[rival.uid] ?: 0
                                    if (rPos > 1 && rPos < targetSquare) {
                                        currentPositions[rival.uid] = safeBumpLanding(rPos - 2, preset, targetSquare)
                                    }
                                }
                            }
                            walkEndPos
                        }
                    }
                }
                walkEndPos in preset.boostTiles -> {
                    finalPos = (walkEndPos + 2).coerceAtMost(targetSquare)
                    eventType = SnakesEventType.BOOST
                    boostedForward = true
                }
                walkEndPos in preset.shieldTiles -> {
                    finalPos = walkEndPos
                    currentShields[rollerUid] = 1
                    eventType = SnakesEventType.SHIELD_PICKUP
                    shieldPickedUp = true
                }
                else -> {
                    finalPos = walkEndPos
                    eventType = SnakesEventType.NORMAL
                }
            }
        }

        currentPositions[rollerUid] = finalPos

        // Rival Bump: DYNAMIC_ARENA bumps -4 (safely off snake heads) + bonus roll; Rival Chaos bumps -2
        var bumpedVictimUid = ""
        var bumpedToPos = 0
        var bumpedVictimName = ""
        if ((isDynamic || room.meta.mode == SnakesMode.RIVAL_CHAOS) && finalPos in 2 until targetSquare) {
            val victim = ordered.firstOrNull { p ->
                p.uid != rollerUid && (currentPositions[p.uid] ?: 0) == finalPos
            }
            if (victim != null) {
                val bumpPenalty = if (isDynamic) com.example.ludo.ArenaBalanceConstants.SNAKES_BUMP_PENALTY else 2
                val rawNudge = (finalPos - bumpPenalty).coerceAtLeast(1)
                val resolvedNudge = if (isDynamic) {
                    safeBumpLanding(rawNudge, preset, targetSquare)
                } else {
                    preset.ladders[rawNudge]?.takeIf { it < targetSquare }
                        ?: preset.snakes[rawNudge]
                        ?: rawNudge
                }
                currentPositions[victim.uid] = resolvedNudge
                bumpedVictimUid = victim.uid
                bumpedToPos = resolvedNudge
                bumpedVictimName = victim.bestName
                currentBumpsMade[rollerUid] = (currentBumpsMade[rollerUid] ?: 0) + 1
                if (eventType == SnakesEventType.NORMAL) {
                    eventType = SnakesEventType.BUMP
                }
                if (isDynamic) {
                    drama = "BUMPED! 💥"
                    applySnakesMomentumAndCard(
                        momentum = currentMomentum,
                        readyCard = currentReadyCard,
                        uid = victim.uid,
                        gain = com.example.ludo.momentumGainSnakes(
                            wasBumpedByEnemy = true,
                            inEndgame = !SnakesDiceRng.canApplyCardAt(resolvedNudge, targetSquare)
                        ),
                        currentPos = resolvedNudge,
                        targetSquare = targetSquare,
                        roomSeed = roomSeed,
                        turnNum = room.game.turnNumber + 1,
                        seat = victim.seat
                    )
                }
            }
        }

        // Comeback peak tracking
        if (wasTrailing && preDeficit >= 15 && (finalPos >= targetSquare || finalPos > preLeaderPos)) {
            currentComebacks[rollerUid] = maxOf(currentComebacks[rollerUid] ?: 0, preDeficit)
        }

        // Momentum fuel for roller (snake drop, trailing, low roll)
        if (isDynamic && finalPos < targetSquare) {
            val rollerGain = com.example.ludo.momentumGainSnakes(
                snakeDropTiles = snakeDropAmount,
                rolledLow = diceValue in 1..2,
                isTrailing = wasTrailing,
                inEndgame = !SnakesDiceRng.canApplyCardAt(finalPos, targetSquare)
            )
            val dealt = applySnakesMomentumAndCard(
                momentum = currentMomentum,
                readyCard = currentReadyCard,
                uid = rollerUid,
                gain = rollerGain,
                currentPos = finalPos,
                targetSquare = targetSquare,
                roomSeed = roomSeed,
                turnNum = room.game.turnNumber + 1,
                seat = rollerSeat
            )
            if (dealt != null && drama.isBlank()) {
                drama = "COMEBACK SURGE ⚡"
            }
        }

        val lastRoll = SnakesLastRoll(
            rollId = rollId,
            rollerUid = rollerUid,
            value = diceValue,
            fromPos = fromPos,
            walkEndPos = walkEndPos,
            finalPos = finalPos,
            eventType = eventType,
            bumpedVictimUid = bumpedVictimUid,
            bumpedToPos = bumpedToPos,
            timestamp = nowMs
        )

        // Victory check
        if (finalPos >= targetSquare) {
            val updatedFinish = (room.game.finishOrder + rollerUid).distinct()
            val remainingByPos = ordered
                .filter { it.uid !in updatedFinish }
                .sortedByDescending { currentPositions[it.uid] ?: 0 }
                .map { it.uid }
            val finalRankings = updatedFinish + remainingByPos
            return SnakesRollResolution(
                lastRoll = lastRoll,
                updatedPositions = currentPositions,
                nextTurnUid = rollerUid,
                nextConsecutiveSixes = 0,
                nextTurnStartPos = targetSquare,
                nextPhase = SnakesGamePhase.FINISHED,
                nextStatus = SnakesRoomStatus.FINISHED,
                winnerUid = rollerUid,
                finishOrder = finalRankings,
                statusText = "$rollerName reached Crown $targetSquare and won!",
                grantedExtraTurn = false,
                updatedShields = currentShields,
                updatedMomentum = currentMomentum,
                updatedReadyCard = currentReadyCard,
                updatedSnakesBlocked = currentSnakesBlocked,
                updatedBumpsMade = currentBumpsMade,
                updatedBiggestComeback = currentComebacks,
                triggeredWildcard = triggeredWildcardWire,
                dramaBanner = "WINNER! 🏆",
                turnDurationMs = dynamicTurnMs
            )
        }

        // Extra-turn rules:
        // - DYNAMIC_ARENA: rolling 6 (max 2 consecutive sixes), Bump, Special EXTRA_ROLL, or Golden Ladder (1x/turn outside endgame lock)!
        // - PURE_CLASSIC: rolling 1 (or Rival Chaos ladder).
        val canGoldenLadder = isDynamic &&
            eventType == SnakesEventType.LADDER &&
            !room.game.ladderBonusUsedThisTurn &&
            SnakesDiceRng.canApplyCardAt(finalPos, targetSquare)
        val extraRollForSix = isDynamic && diceValue == 6 && consecutiveSixes < 2
        val extraRollForBump = isDynamic && bumpedVictimUid.isNotBlank()
        val extraRollForOne = !isDynamic && diceValue == 1
        val extraRollForLadderClassic = !isDynamic && room.meta.mode == SnakesMode.RIVAL_CHAOS && eventType == SnakesEventType.LADDER
        val grantedExtraTurn = extraRollForSix || extraRollForBump || specialExtraRoll || canGoldenLadder || extraRollForOne || extraRollForLadderClassic

        if (canGoldenLadder && drama.isBlank()) {
            drama = "GOLDEN CLIMB! ✨"
        } else if (extraRollForSix && consecutiveSixes == 1 && drama.isBlank()) {
            drama = "DOUBLE 6! 🔥"
        } else if (targetSquare - finalPos == 1 && drama.isBlank()) {
            drama = "NEED EXACT 1!"
        }

        val nextUid = if (grantedExtraTurn) rollerUid else nextPlayerUid(ordered, rollerUid)
        val nextStreak = when {
            isDynamic && extraRollForSix -> (consecutiveSixes + 1).coerceAtMost(2)
            isDynamic && grantedExtraTurn -> consecutiveSixes
            !isDynamic && extraRollForOne -> consecutiveSixes + 1
            else -> 0
        }
        val nextStart = if (grantedExtraTurn) turnStartPos else (currentPositions[nextUid] ?: 0)
        val nextLadderBonusUsed = if (grantedExtraTurn) {
            room.game.ladderBonusUsedThisTurn || canGoldenLadder
        } else {
            false
        }

        val statusText = when {
            shieldBlockedSnake ->
                "🛡 Shield saved $rollerName from snake at Sq $walkEndPos!"
            shieldPickedUp ->
                "🛡 $rollerName gained a Snake Shield at Sq $finalPos!"
            eventType == SnakesEventType.WILDCARD ->
                "❓ Wildcard: ${drama.ifBlank { "Twist!" }}"
            eventType == SnakesEventType.SPRINT_3 ->
                "⚡ Sprint +3! $rollerName zoomed $walkEndPos → $finalPos!"
            boostedForward ->
                "⚡ +2 Boost! $rollerName zoomed $walkEndPos → $finalPos!"
            eventType == SnakesEventType.EXTRA_ROLL ->
                "🎲 Extra Roll tile! $rollerName rolls again!"
            eventType == SnakesEventType.LADDER && grantedExtraTurn ->
                "$rollerName climbed $walkEndPos → $finalPos! Bonus roll!"
            eventType == SnakesEventType.LADDER ->
                "$rollerName climbed ladder $walkEndPos → $finalPos!"
            eventType == SnakesEventType.SNAKE && bouncedOffFinish ->
                "$rollerName bounced to $walkEndPos & slid down to $finalPos!"
            eventType == SnakesEventType.SNAKE ->
                "Ouch! $rollerName slid $walkEndPos → $finalPos"
            eventType == SnakesEventType.BUMP && grantedExtraTurn ->
                "$rollerName bumped $bumpedVictimName to Sq $bumpedToPos • Roll again!"
            eventType == SnakesEventType.BUMP ->
                "$rollerName bumped $bumpedVictimName back to Sq $bumpedToPos!"
            eventType == SnakesEventType.BOUNCE ->
                "$rollerName bounced off $targetSquare back to Sq $finalPos"
            bumpedVictimUid.isNotBlank() ->
                "$rollerName hit Sq $finalPos & bumped $bumpedVictimName to $bumpedToPos!"
            extraRollForSix ->
                "$rollerName rolled 6 → Sq $finalPos • Bonus roll!"
            extraRollForOne ->
                "$rollerName rolled 1 → Sq $finalPos • Roll again!"
            else ->
                "$rollerName rolled $diceValue → Sq $finalPos"
        }

        return SnakesRollResolution(
            lastRoll = lastRoll,
            updatedPositions = currentPositions,
            nextTurnUid = nextUid,
            nextConsecutiveSixes = nextStreak,
            nextTurnStartPos = nextStart,
            nextPhase = SnakesGamePhase.ROLLING,
            nextStatus = SnakesRoomStatus.PLAYING,
            winnerUid = room.game.winnerUid,
            finishOrder = room.game.finishOrder,
            statusText = statusText,
            grantedExtraTurn = grantedExtraTurn,
            updatedShields = currentShields,
            updatedMomentum = currentMomentum,
            updatedReadyCard = currentReadyCard,
            updatedSnakesBlocked = currentSnakesBlocked,
            updatedBumpsMade = currentBumpsMade,
            updatedBiggestComeback = currentComebacks,
            nextLadderBonusUsedThisTurn = nextLadderBonusUsed,
            triggeredWildcard = triggeredWildcardWire,
            dramaBanner = drama,
            turnDurationMs = dynamicTurnMs
        )
    }

    /**
     * Returns the index inside [players] of the next non-left, non-removed player after [currentUid],
     * or `-1` if no active players remain.
     */
    fun getNextActivePlayerIndex(players: List<SnakesPlayer>, currentUid: String): Int {
        if (players.isEmpty()) return -1
        val currentIdx = players.indexOfFirst { it.uid == currentUid }
        if (currentIdx < 0) {
            return players.indexOfFirst { !it.isLeft && !it.removedByHost }
        }
        for (offset in 1..players.size) {
            val candidateIdx = (currentIdx + offset) % players.size
            val candidate = players[candidateIdx]
            if (!candidate.isLeft && !candidate.removedByHost) {
                return candidateIdx
            }
        }
        return -1
    }

    private fun nextPlayerUid(ordered: List<SnakesPlayer>, currentUid: String): String {
        val nextIdx = getNextActivePlayerIndex(ordered, currentUid)
        return if (nextIdx >= 0) ordered[nextIdx].uid else currentUid
    }
}

/**
 * Isolated Firebase Realtime Database repository for Snakes & Ladders (`snakesRooms/{roomCode}`
 * and `snakesInvites/{targetUid}`). Never reads or writes `ludoRooms`.
 */
class SnakesRepository(
    private val rtdbProvider: () -> FirebaseDatabase? = {
        FirebaseProvider.getRealtimeDatabase().getOrNull()
    }
) {
    companion object {
        private const val TAG = "SnakesRepository"
        const val NODE_SNAKES_ROOMS = "snakesRooms"
        const val NODE_SNAKES_INVITES = "snakesInvites"
        private const val CODE_ALPHABET = "0123456789"
        private val codeRng = SecureRandom()
    }

    private fun requireRtdb(): FirebaseDatabase =
        rtdbProvider() ?: throw IllegalStateException("Realtime Database is not available.")

    fun observeServerTimeOffset(): Flow<Long> = callbackFlow {
        val db = rtdbProvider()
        if (db == null) {
            trySend(0L)
            close()
            return@callbackFlow
        }
        val offsetRef = db.getReference(".info/serverTimeOffset")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend((snapshot.value as? Number)?.toLong() ?: 0L)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Snakes server time offset cancelled: ${error.message}")
            }
        }
        offsetRef.addValueEventListener(listener)
        awaitClose { offsetRef.removeEventListener(listener) }
    }

    private fun generateRoomCode(): String = buildString(4) {
        repeat(4) {
            append(CODE_ALPHABET[codeRng.nextInt(CODE_ALPHABET.length)])
        }
    }

    suspend fun createRoom(
        hostUid: String,
        username: String,
        displayName: String,
        photoUrl: String,
        maxPlayers: Int,
        mode: SnakesMode,
        theme: SnakesBoardTheme,
        gameMode: com.example.ludo.SnakesGameMode = com.example.ludo.SnakesGameMode.CLASSIC_100,
        ruleset: com.example.ludo.ArenaRuleset = com.example.ludo.ArenaRuleset.DYNAMIC_ARENA
    ): Result<String> {
        return try {
            val db = requireRtdb()
            val roomCode = generateRoomCode()
            val nowMs = System.currentTimeMillis()
            val safeName = displayName.trim().ifBlank { username.trim().removePrefix("@").ifBlank { "Player" } }
            val clampedMax = maxPlayers.coerceIn(2, 6)
            val roomSeed = codeRng.nextLong().let { if (it == 0L) 1L else it }
            val preset = SnakesBoardPresets.forGameMode(theme, gameMode)
            val specialTilesWire = if (ruleset == com.example.ludo.ArenaRuleset.DYNAMIC_ARENA) {
                SnakesDiceRng.generateSpecialTiles(roomSeed, preset.targetSquare, preset.ladders, preset.snakes)
                    .entries.associate { (sq, type) -> sq.toString() to type.wire }
            } else {
                emptyMap()
            }
            val dynamicTurnMs = SnakesLaddersDiceEngine.computeDynamicTurnMs(clampedMax)

            val payload = mapOf(
                "meta" to mapOf(
                    "roomCode" to roomCode,
                    "hostUid" to hostUid,
                    "maxPlayers" to clampedMax,
                    "mode" to mode.wire,
                    "gameMode" to gameMode.wire,
                    "boardTheme" to theme.wire,
                    "ruleset" to ruleset.wire,
                    "roomSeed" to roomSeed,
                    "specialTiles" to specialTilesWire,
                    "status" to SnakesRoomStatus.WAITING.wire,
                    "createdAt" to nowMs,
                    "lastActivityAt" to nowMs,
                    "isSoloBot" to false,
                    "hasCustomSeatOrder" to false,
                    "firstTurnMode" to FirstTurnMode.RANDOM.wire
                ),
                "players" to mapOf(
                    hostUid to mapOf(
                        "uid" to hostUid,
                        "username" to username.trim(),
                        "displayName" to safeName,
                        "photoUrl" to photoUrl.trim(),
                        "seat" to 0,
                        "colorIndex" to 0,
                        "isBot" to false,
                        "joinedAt" to nowMs,
                        "isOnline" to true,
                        "lastSeen" to ServerValue.TIMESTAMP,
                        "status" to "ACTIVE",
                        "removedByHost" to false
                    )
                ),
                "positions" to mapOf(hostUid to 0),
                "connected" to mapOf(hostUid to true),
                "game" to mapOf(
                    "turnUid" to hostUid,
                    "phase" to SnakesGamePhase.WAITING.wire,
                    "diceValue" to 0,
                    "consecutiveSixes" to 0,
                    "turnStartPos" to 0,
                    "winnerUid" to "",
                    "finishOrder" to emptyList<String>(),
                    "statusText" to "Waiting for players in #$roomCode…",
                    "turnStartedAt" to nowMs,
                    "turnNumber" to 0,
                    "roomSeed" to roomSeed,
                    "specialTiles" to specialTilesWire,
                    "turnDurationMs" to dynamicTurnMs
                )
            )

            val roomRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            roomRef.setValue(payload).await()
            attachDisconnectPresence(roomCode, hostUid)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_SNAKES,
                action = "SNAKES_ROOM_CREATED",
                actorUid = hostUid,
                actorUsername = username,
                summary = "Created Snakes & Ladders room #$roomCode (${ruleset.label}, ${theme.label})",
                details = mapOf(
                    "mode" to mode.wire,
                    "ruleset" to ruleset.wire,
                    "boardTheme" to theme.wire,
                    "maxPlayers" to clampedMax
                ),
                roomCode = roomCode
            )
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRoomRuleset(
        roomCode: String,
        ruleset: com.example.ludo.ArenaRuleset
    ): Result<Unit> = runCatching {
        val db = requireRtdb()
        db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            .updateChildren(
                mapOf(
                    "meta/ruleset" to ruleset.wire,
                    "meta/lastActivityAt" to System.currentTimeMillis()
                )
            ).await()
    }

    suspend fun joinRoom(
        rawCode: String,
        uid: String,
        username: String,
        displayName: String,
        photoUrl: String
    ): Result<String> {
        val roomCode = rawCode.trim().filter { it.isDigit() }.take(4)
        if (roomCode.length != 4) {
            return Result.failure(IllegalArgumentException("Enter a valid 4-digit room code."))
        }
        return try {
            val db = requireRtdb()
            val roomRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            val snap = roomRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Snakes room #$roomCode was not found."))
            }
            val parsed = parseRoom(snap, roomCode)
            if (parsed.meta.status == SnakesRoomStatus.CLOSED) {
                return Result.failure(IllegalStateException("Room #$roomCode is already closed."))
            }
            val nowMs = System.currentTimeMillis()
            val existing = parsed.players[uid]
            if (existing == null) {
                if (parsed.meta.status != SnakesRoomStatus.WAITING) {
                    return Result.failure(IllegalStateException("Match #$roomCode has already started."))
                }
                val activePlayers = parsed.activePlayers
                if (activePlayers.size >= parsed.meta.maxPlayers) {
                    return Result.failure(IllegalStateException("Room #$roomCode is full."))
                }
                val takenSeats = activePlayers.map { it.seat }.toSet()
                val takenColors = activePlayers.map { it.colorIndex }.toSet()
                val freeSeat = (0 until parsed.meta.maxPlayers).firstOrNull { it !in takenSeats }
                    ?: return Result.failure(IllegalStateException("No seats remaining in #$roomCode."))
                val freeColor = if (freeSeat !in takenColors) {
                    freeSeat
                } else {
                    (0..5).firstOrNull { it !in takenColors } ?: freeSeat
                }
                val safeName = displayName.trim().ifBlank { username.trim().removePrefix("@").ifBlank { "Player" } }
                val updates = mapOf<String, Any>(
                    "players/$uid" to mapOf(
                        "uid" to uid,
                        "username" to username.trim(),
                        "displayName" to safeName,
                        "photoUrl" to photoUrl.trim(),
                        "seat" to freeSeat,
                        "colorIndex" to freeColor,
                        "isBot" to false,
                        "joinedAt" to nowMs,
                        "isOnline" to true,
                        "lastSeen" to ServerValue.TIMESTAMP,
                        "status" to "ACTIVE",
                        "removedByHost" to false
                    ),
                    "positions/$uid" to 0,
                    "connected/$uid" to true,
                    "meta/lastActivityAt" to nowMs
                )
                roomRef.commitSeat(snap, updates)
            } else {
                if (existing.isLeft || existing.removedByHost) {
                    return Result.failure(IllegalStateException("You were removed by the room host"))
                }
                roomRef.updateChildren(
                    mapOf(
                        "players/$uid/isOnline" to true,
                        "players/$uid/lastSeen" to ServerValue.TIMESTAMP,
                        "connected/$uid" to true,
                        "meta/lastActivityAt" to nowMs
                    )
                ).await()
            }
            attachDisconnectPresence(roomCode, uid)
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startMatch(room: SnakesRoom, actorUid: String, actorUsername: String): Result<Unit> {
        return try {
            val ordered = room.activePlayers
            if (ordered.size < 2) {
                return Result.failure(IllegalStateException("Need at least 2 players to start."))
            }
            val db = requireRtdb()
            val roomCode = room.meta.roomCode
            val nowMs = System.currentTimeMillis()
            val firstPlayer = RoomSeatPlanner.resolveSnakesStartingPlayer(
                activePlayers = ordered,
                firstTurnMode = room.meta.firstTurnModeEnum,
                randomIndexPicker = { size -> codeRng.nextInt(size) }
            ) ?: ordered.first()
            val resetPositions = ordered.associate { it.uid to 0 }
            val roomSeed = codeRng.nextLong().let { if (it == 0L) 1L else it }
            val preset = SnakesBoardPresets.forGameMode(room.meta.boardTheme, room.meta.gameMode)
            val isDynamic = room.meta.ruleset == com.example.ludo.ArenaRuleset.DYNAMIC_ARENA
            val specialTilesWire = if (isDynamic) {
                SnakesDiceRng.generateSpecialTiles(roomSeed, preset.targetSquare, preset.ladders, preset.snakes)
                    .entries.associate { (sq, type) -> sq.toString() to type.wire }
            } else {
                emptyMap()
            }
            val dynamicTurnMs = SnakesLaddersDiceEngine.computeDynamicTurnMs(ordered.size)
            val updates = mapOf<String, Any?>(
                "meta/status" to SnakesRoomStatus.PLAYING.wire,
                "meta/lastActivityAt" to nowMs,
                "meta/roomSeed" to roomSeed,
                "meta/specialTiles" to specialTilesWire,
                "positions" to resetPositions,
                "shields" to emptyMap<String, Int>(),
                "game" to mapOf(
                    "turnUid" to firstPlayer.uid,
                    "phase" to SnakesGamePhase.ROLLING.wire,
                    "diceValue" to 0,
                    "consecutiveSixes" to 0,
                    "turnStartPos" to 0,
                    "winnerUid" to "",
                    "finishOrder" to emptyList<String>(),
                    "statusText" to if (isDynamic) "${firstPlayer.bestName} opens!" else "${firstPlayer.bestName}'s turn — roll 1 to unlock!",
                    "turnStartedAt" to nowMs,
                    "turnNumber" to 0,
                    "roomSeed" to roomSeed,
                    "specialTiles" to specialTilesWire,
                    "turnDurationMs" to dynamicTurnMs,
                    "lastRoll" to null
                )
            )
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).updateChildren(updates).await()
            SnakesLaddersDiceEngine.clearRoomState(roomCode)

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_SNAKES,
                action = "SNAKES_MATCH_STARTED",
                actorUid = actorUid,
                actorUsername = actorUsername,
                summary = "Started Snakes & Ladders #$roomCode with ${ordered.size} players (${room.meta.ruleset.label})",
                details = mapOf(
                    "playerCount" to ordered.size,
                    "mode" to room.meta.mode.wire,
                    "ruleset" to room.meta.ruleset.wire,
                    "boardTheme" to room.meta.boardTheme.wire
                ),
                roomCode = roomCode
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only atomic RTDB transaction to assign a Snakes & Ladders token color independently of turn order.
     */
    suspend fun assignPlayerColor(
        roomCode: String,
        actorUid: String,
        targetUid: String,
        targetColorIndex: Int
    ): Result<RoomSeatChangeEvent?> {
        return try {
            val db = requireRtdb()
            var committedEvent: RoomSeatChangeEvent? = null
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = SnakesRoomStatus.fromWire(metaData.child("status").value as? String)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = parseSnakesPlayersFromMutable(data.child("players"))
                val plan = RoomSeatPlanner.planSnakesColorAssign(
                    hostUid = hostUid,
                    status = status,
                    players = playersMap,
                    actorUid = actorUid,
                    targetUid = targetUid,
                    targetColorIndex = targetColorIndex,
                    prevEventSeq = prevSeq,
                    nowMs = System.currentTimeMillis()
                )
                when (plan) {
                    is SeatPlanResult.Rejected -> RoomTxOutcome.Abort(plan.reason, retryable = false)
                    is SeatPlanResult.NoChange -> {
                        committedEvent = null
                        RoomTxOutcome.Applied
                    }
                    is SeatPlanResult.Applied -> {
                        val mutation = plan.value
                        val updates = LinkedHashMap<String, Any?>()
                        mutation.updatedColors.forEach { (uidKey, colorIdx) ->
                            updates["players/$uidKey/colorIndex"] = colorIdx
                        }
                        updates["meta/hasCustomSeatOrder"] = mutation.hasCustomSeatOrder
                        updates["meta/lastSeatChange"] = mutation.event.toWireMap()
                        updates["meta/lastActivityAt"] = System.currentTimeMillis()
                        data.applyPathUpdates(updates)
                        committedEvent = mutation.event
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(committedEvent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only atomic RTDB transaction to reorder a player's turn-order seat independently of token color.
     */
    suspend fun movePlayerToSeat(
        roomCode: String,
        actorUid: String,
        targetUid: String,
        targetSeatIndex: Int
    ): Result<RoomSeatChangeEvent?> {
        return try {
            val db = requireRtdb()
            var committedEvent: RoomSeatChangeEvent? = null
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = SnakesRoomStatus.fromWire(metaData.child("status").value as? String)
                val maxPlayers = ((metaData.child("maxPlayers").value as? Number)?.toInt() ?: 4).coerceIn(2, 6)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = parseSnakesPlayersFromMutable(data.child("players"))
                val plan = RoomSeatPlanner.planSnakesSeatMove(
                    hostUid = hostUid,
                    status = status,
                    maxPlayers = maxPlayers,
                    players = playersMap,
                    actorUid = actorUid,
                    targetUid = targetUid,
                    targetSeatIndex = targetSeatIndex,
                    prevEventSeq = prevSeq,
                    nowMs = System.currentTimeMillis()
                )
                when (plan) {
                    is SeatPlanResult.Rejected -> RoomTxOutcome.Abort(plan.reason, retryable = false)
                    is SeatPlanResult.NoChange -> {
                        committedEvent = null
                        RoomTxOutcome.Applied
                    }
                    is SeatPlanResult.Applied -> {
                        val mutation = plan.value
                        val updates = LinkedHashMap<String, Any?>()
                        mutation.updatedSeats.forEach { (uidKey, newSeat) ->
                            updates["players/$uidKey/seat"] = newSeat
                        }
                        updates["meta/hasCustomSeatOrder"] = mutation.hasCustomSeatOrder
                        updates["meta/lastSeatChange"] = mutation.event.toWireMap()
                        updates["meta/lastActivityAt"] = System.currentTimeMillis()
                        data.applyPathUpdates(updates)
                        committedEvent = mutation.event
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(committedEvent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only atomic RTDB transaction to swap two players' turn-order positions and (by default) token colors.
     */
    suspend fun swapPlayersPositionAndColor(
        roomCode: String,
        actorUid: String,
        uidA: String,
        uidB: String,
        swapColors: Boolean = true
    ): Result<RoomSeatChangeEvent?> {
        return try {
            val db = requireRtdb()
            var committedEvent: RoomSeatChangeEvent? = null
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = SnakesRoomStatus.fromWire(metaData.child("status").value as? String)
                val prevSeq = (metaData.child("lastSeatChange").child("seq").value as? Number)?.toLong() ?: 0L
                val playersMap = parseSnakesPlayersFromMutable(data.child("players"))
                val plan = RoomSeatPlanner.planSnakesPlayerSwap(
                    hostUid = hostUid,
                    status = status,
                    players = playersMap,
                    actorUid = actorUid,
                    uidA = uidA,
                    uidB = uidB,
                    swapColors = swapColors,
                    prevEventSeq = prevSeq,
                    nowMs = System.currentTimeMillis()
                )
                when (plan) {
                    is SeatPlanResult.Rejected -> RoomTxOutcome.Abort(plan.reason, retryable = false)
                    is SeatPlanResult.NoChange -> {
                        committedEvent = null
                        RoomTxOutcome.Applied
                    }
                    is SeatPlanResult.Applied -> {
                        val mutation = plan.value
                        val updates = LinkedHashMap<String, Any?>()
                        mutation.updatedSeats.forEach { (uidKey, newSeat) ->
                            updates["players/$uidKey/seat"] = newSeat
                        }
                        mutation.updatedColors.forEach { (uidKey, newColor) ->
                            updates["players/$uidKey/colorIndex"] = newColor
                        }
                        updates["meta/hasCustomSeatOrder"] = mutation.hasCustomSeatOrder
                        updates["meta/lastSeatChange"] = mutation.event.toWireMap()
                        updates["meta/lastActivityAt"] = System.currentTimeMillis()
                        data.applyPathUpdates(updates)
                        committedEvent = mutation.event
                        RoomTxOutcome.Applied
                    }
                }
            }
            Result.success(committedEvent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateFirstTurnMode(
        roomCode: String,
        actorUid: String,
        mode: FirstTurnMode
    ): Result<Unit> {
        return try {
            val db = requireRtdb()
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val metaData = data.child("meta")
                val hostUid = (metaData.child("hostUid").value as? String).orEmpty()
                val status = SnakesRoomStatus.fromWire(metaData.child("status").value as? String)
                if (actorUid.isBlank() || actorUid != hostUid) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort(
                        RoomSeatPlanner.ERR_HOST_ONLY,
                        retryable = false
                    )
                }
                if (status != SnakesRoomStatus.WAITING) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort(
                        RoomSeatPlanner.ERR_LOCKED_STARTED,
                        retryable = false
                    )
                }
                data.applyPathUpdates(
                    mapOf(
                        "meta/firstTurnMode" to mode.wire,
                        "meta/lastActivityAt" to System.currentTimeMillis()
                    )
                )
                RoomTxOutcome.Applied
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseSnakesPlayersFromMutable(playersData: MutableData): Map<String, SnakesPlayer> {
        val out = LinkedHashMap<String, SnakesPlayer>()
        for (child in playersData.children) {
            val uid = child.key?.trim().orEmpty()
            if (uid.isBlank()) continue
            val seat = ((child.child("seat").value as? Number)?.toInt() ?: out.size).coerceIn(0, 5)
            val colorIndex = ((child.child("colorIndex").value as? Number)?.toInt() ?: seat).coerceIn(0, 5)
            val statusVal = (child.child("status").value as? String)?.trim().orEmpty().ifBlank { "ACTIVE" }
            val removed = child.child("removedByHost").value as? Boolean ?: false
            out[uid] = SnakesPlayer(
                uid = uid,
                username = (child.child("username").value as? String)?.trim().orEmpty(),
                displayName = (child.child("displayName").value as? String)?.trim().orEmpty(),
                photoUrl = (child.child("photoUrl").value as? String)?.trim().orEmpty(),
                seat = seat,
                status = statusVal,
                removedByHost = removed,
                colorIndex = colorIndex
            )
        }
        return out
    }

    /**
     * Single-commit atomic dice roll + movement + ladder/snake/bump resolution evaluated directly
     * inside RTDB `runTransaction` against the live server snapshot (3x backoff on transient drops).
     */
    suspend fun commitRoll(
        room: SnakesRoom,
        rollerUid: String,
        rollerUsername: String,
        diceValue: Int,
        preset: SnakesBoardPreset,
        updatedBag: SnakesDiceBag? = null
    ): Result<SnakesRollResolution> {
        return try {
            val db = requireRtdb()
            val roomCode = room.meta.roomCode
            val expectedTurnNumber = room.game.turnNumber
            var committedResolution: SnakesRollResolution? = null
            var committedTurnNumber = expectedTurnNumber + 1
            var committedRoomMode = room.meta.mode
            var committedRollerName = room.players[rollerUid]?.bestName ?: "Winner"

            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry(
                retryBackoffsMs = longArrayOf(100L, 220L),
                singleAttemptTimeoutMs = 4_500L
            ) { data ->
                val liveRoom = parseRoomFromMutableData(data, roomCode)
                if (liveRoom.meta.status != SnakesRoomStatus.PLAYING ||
                    liveRoom.game.phase != SnakesGamePhase.ROLLING
                ) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Match is not active.", retryable = false)
                }
                if (liveRoom.game.turnUid != rollerUid || liveRoom.game.turnNumber != expectedTurnNumber) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Turn already rolled or advanced.", retryable = false)
                }
                val liveRoller = liveRoom.players[rollerUid]
                if (liveRoller == null || liveRoller.isLeft || liveRoller.removedByHost) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Player is no longer active.", retryable = false)
                }

                val nowMs = System.currentTimeMillis()
                val livePreset = SnakesBoardPresets.forGameMode(liveRoom.meta.boardTheme, liveRoom.meta.gameMode)
                val res = SnakesRulesEngine.resolveRoll(
                    room = liveRoom,
                    rollerUid = rollerUid,
                    diceValue = diceValue,
                    preset = livePreset,
                    nowMs = nowMs
                )
                val nextTurnNumber = liveRoom.game.turnNumber + 1
                val lastRollMap = mapOf(
                    "rollId" to res.lastRoll.rollId,
                    "rollerUid" to res.lastRoll.rollerUid,
                    "value" to res.lastRoll.value,
                    "fromPos" to res.lastRoll.fromPos,
                    "walkEndPos" to res.lastRoll.walkEndPos,
                    "finalPos" to res.lastRoll.finalPos,
                    "eventType" to res.lastRoll.eventType.wire,
                    "bumpedVictimUid" to res.lastRoll.bumpedVictimUid,
                    "bumpedToPos" to res.lastRoll.bumpedToPos,
                    "timestamp" to res.lastRoll.timestamp
                )
                val nextRollHistory = (liveRoom.game.rollHistory + com.example.ludo.LudoRollLogEntry(
                    rollId = nextTurnNumber.toLong(),
                    seat = liveRoller.seat,
                    uid = rollerUid,
                    value = diceValue,
                    ts = nowMs
                )).takeLast(com.example.ludo.LudoRollLogEntry.MAX_HISTORY_SIZE)
                val updates = linkedMapOf<String, Any?>(
                    "meta/lastActivityAt" to nowMs,
                    "meta/status" to res.nextStatus.wire,
                    "positions" to res.updatedPositions,
                    "shields" to res.updatedShields,
                    "game/turnUid" to res.nextTurnUid,
                    "game/phase" to res.nextPhase.wire,
                    "game/diceValue" to diceValue,
                    "game/consecutiveSixes" to res.nextConsecutiveSixes,
                    "game/turnStartPos" to res.nextTurnStartPos,
                    "game/winnerUid" to res.winnerUid,
                    "game/finishOrder" to res.finishOrder,
                    "game/statusText" to res.statusText,
                    "game/turnStartedAt" to nowMs,
                    "game/turnNumber" to nextTurnNumber,
                    "game/lastRoll" to lastRollMap,
                    "game/momentum" to res.updatedMomentum,
                    "game/readyCard" to res.updatedReadyCard,
                    "game/pendingTwinDice" to emptyList<Int>(),
                    "game/pendingWildcard" to res.triggeredWildcard,
                    "game/ladderBonusUsedThisTurn" to res.nextLadderBonusUsedThisTurn,
                    "game/snakesBlocked" to res.updatedSnakesBlocked,
                    "game/bumpsMade" to res.updatedBumpsMade,
                    "game/biggestComebackTiles" to res.updatedBiggestComeback,
                    "game/turnDurationMs" to res.turnDurationMs,
                    "game/nudgeAppliedThisTurn" to false,
                    "game/nudgeBaseDice" to diceValue,
                    "game/rollHistory" to nextRollHistory.map { it.toRtdbMap() }
                )
                if (res.dramaBanner.isNotBlank()) {
                    updates["game/dramaBanner"] = res.dramaBanner
                    updates["game/dramaBannerSeq"] = liveRoom.game.dramaBannerSeq + 1L
                }
                if (updatedBag != null) {
                    updates["game/diceBags/$rollerUid"] = mapOf(
                        "remaining" to updatedBag.remaining,
                        "recentRolls" to updatedBag.recentRolls
                    )
                    updates["game/recentRollsByUid/$rollerUid"] = updatedBag.recentRolls
                }
                data.applyPathUpdates(updates)
                committedResolution = res
                committedTurnNumber = nextTurnNumber
                committedRoomMode = liveRoom.meta.mode
                committedRollerName = liveRoller.bestName
                RoomTxOutcome.Applied
            }

            val res = committedResolution
                ?: return Result.failure(IllegalStateException("Roll transaction did not produce a result."))
            SnakesLaddersDiceEngine.recordOutcome(roomCode, rollerUid, committedTurnNumber, res.lastRoll)

            // Log notable audit milestones (ladder climbs, snake bites, match finish)
            when (res.lastRoll.eventType) {
                SnakesEventType.LADDER -> AppAuditLogger.log(
                    category = AppAuditLogger.CAT_SNAKES,
                    action = "SNAKES_LADDER_CLIMB",
                    actorUid = rollerUid,
                    actorUsername = rollerUsername,
                    summary = "Climbed ladder ${res.lastRoll.walkEndPos} → ${res.lastRoll.finalPos} in #$roomCode",
                    details = mapOf("from" to res.lastRoll.walkEndPos, "to" to res.lastRoll.finalPos),
                    roomCode = roomCode
                )
                SnakesEventType.SNAKE -> AppAuditLogger.log(
                    category = AppAuditLogger.CAT_SNAKES,
                    action = "SNAKES_SNAKE_BITE",
                    actorUid = rollerUid,
                    actorUsername = rollerUsername,
                    summary = "Slid down snake ${res.lastRoll.walkEndPos} → ${res.lastRoll.finalPos} in #$roomCode",
                    details = mapOf("from" to res.lastRoll.walkEndPos, "to" to res.lastRoll.finalPos),
                    roomCode = roomCode
                )
                else -> Unit
            }
            if (res.nextPhase == SnakesGamePhase.FINISHED) {
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_SNAKES,
                    action = "SNAKES_MATCH_FINISHED",
                    actorUid = rollerUid,
                    actorUsername = rollerUsername,
                    summary = "$committedRollerName won Snakes & Ladders #$roomCode!",
                    details = mapOf("turns" to committedTurnNumber, "mode" to committedRoomMode.wire),
                    roomCode = roomCode
                )
            }
            Result.success(res)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun activateTwinDice(roomCode: String, actorUid: String): Result<List<Int>?> {
        return try {
            val db = requireRtdb()
            var offered: List<Int>? = null
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val live = parseRoomFromMutableData(data, roomCode)
                if (live.meta.status != SnakesRoomStatus.PLAYING ||
                    live.game.phase != SnakesGamePhase.ROLLING ||
                    live.game.turnUid != actorUid ||
                    live.meta.ruleset != com.example.ludo.ArenaRuleset.DYNAMIC_ARENA
                ) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Not eligible for Twin Dice.", retryable = false)
                }
                val targetSq = live.meta.gameMode.targetSquare
                val pos = live.positionOf(actorUid)
                if (!SnakesDiceRng.canApplyCardAt(pos, targetSq) ||
                    live.game.readyCard[actorUid] != com.example.ludo.SnakesTacticalCard.TWIN_DICE.wire ||
                    live.game.pendingTwinDice.isNotEmpty()
                ) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Twin Dice unavailable.", retryable = false)
                }
                val currentBag = live.game.diceBags[actorUid] ?: SnakesDiceBag()
                val forcedBlockedSix = if (live.game.consecutiveSixes >= 2) 6 else null
                val (pair, nextBag) = SnakesDiceRng.drawTwinDicePair(currentBag, forcedBlockedFace = forcedBlockedSix)
                val pairList = listOf(pair.first, pair.second)
                val nextPowers = (live.game.powersUsed[actorUid] ?: 0) + 1
                data.applyPathUpdates(
                    mapOf(
                        "game/pendingTwinDice" to pairList,
                        "game/readyCard/$actorUid" to null,
                        "game/powersUsed/$actorUid" to nextPowers,
                        "game/diceBags/$actorUid/remaining" to nextBag.remaining,
                        "game/dramaBanner" to "TWIN DICE! 🎲",
                        "game/dramaBannerSeq" to (live.game.dramaBannerSeq + 1L)
                    )
                )
                offered = pairList
                RoomTxOutcome.Applied
            }
            Result.success(offered)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun chooseTwinDie(
        room: SnakesRoom,
        actorUid: String,
        actorUsername: String,
        chosenDie: Int
    ): Result<SnakesRollResolution> {
        val currentBag = room.game.diceBags[actorUid] ?: SnakesDiceBag()
        val updatedRecent = (currentBag.recentRolls + chosenDie).takeLast(SnakesDiceRng.RECENT_HISTORY_LIMIT)
        val nextBag = currentBag.copy(recentRolls = updatedRecent)
        if (chosenDie !in room.game.pendingTwinDice) {
            return Result.failure(IllegalArgumentException("Chosen die not in pending Twin Dice."))
        }
        val targetSq = room.meta.gameMode.targetSquare
        if (!SnakesDiceRng.canApplyCardAt(room.positionOf(actorUid), targetSq)) {
            return Result.failure(IllegalStateException("Twin Dice locked inside endgame zone."))
        }
        val preset = SnakesBoardPresets.forGameMode(room.meta.boardTheme, room.meta.gameMode)
        return commitRoll(room, actorUid, actorUsername, chosenDie, preset, updatedBag = nextBag)
    }

    suspend fun applyStepNudge(
        roomCode: String,
        actorUid: String,
        delta: Int
    ): Result<Int?> {
        return try {
            val db = requireRtdb()
            var adjustedPos: Int? = null
            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).commitRoomTransactionWithRetry { data ->
                val live = parseRoomFromMutableData(data, roomCode)
                if (live.meta.status != SnakesRoomStatus.PLAYING ||
                    live.meta.ruleset != com.example.ludo.ArenaRuleset.DYNAMIC_ARENA ||
                    live.game.lastRoll?.rollerUid != actorUid ||
                    live.game.nudgeAppliedThisTurn ||
                    live.game.readyCard[actorUid] != com.example.ludo.SnakesTacticalCard.STEP_NUDGE.wire
                ) {
                    return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Step Nudge unavailable.", retryable = false)
                }
                val last = live.game.lastRoll ?: return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("No roll to nudge.", retryable = false)
                val targetSq = live.meta.gameMode.targetSquare
                val adjustedDie = SnakesDiceRng.validateStepNudge(last.fromPos, last.value, delta, targetSq)
                    ?: return@commitRoomTransactionWithRetry RoomTxOutcome.Abort("Step Nudge blocked in endgame.", retryable = false)
                val preset = SnakesBoardPresets.forGameMode(live.meta.boardTheme, live.meta.gameMode)
                val rawPos = (last.fromPos + adjustedDie).coerceIn(1, targetSq - 1)
                val finalPos = preset.ladders[rawPos] ?: preset.snakes[rawPos] ?: rawPos
                val nextPowers = (live.game.powersUsed[actorUid] ?: 0) + 1
                data.applyPathUpdates(
                    mapOf(
                        "positions/$actorUid" to finalPos,
                        "game/diceValue" to adjustedDie,
                        "game/lastRoll/value" to adjustedDie,
                        "game/lastRoll/walkEndPos" to rawPos,
                        "game/lastRoll/finalPos" to finalPos,
                        "game/nudgeAppliedThisTurn" to true,
                        "game/readyCard/$actorUid" to null,
                        "game/powersUsed/$actorUid" to nextPowers,
                        "game/dramaBanner" to (if (delta > 0) "NUDGE +1! ⚡" else "NUDGE -1! ⚡"),
                        "game/dramaBannerSeq" to (live.game.dramaBannerSeq + 1L)
                    )
                )
                adjustedPos = finalPos
                RoomTxOutcome.Applied
            }
            Result.success(adjustedPos)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseSpecialTilesFromAny(raw: Any?): Map<Int, String> {
        val out = LinkedHashMap<Int, String>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val sq = k?.toString()?.toIntOrNull() ?: return@forEach
                val wire = v?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                out[sq] = wire
            }
        }
        return out
    }

    private fun parseUidIntMapFromAny(raw: Any?): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val uid = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val n = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: return@forEach
                out[uid] = n.coerceAtLeast(0)
            }
        }
        return out
    }

    private fun parseUidStringMapFromAny(raw: Any?): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val uid = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val s = v?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                out[uid] = s
            }
        }
        return out
    }

    private fun parseIntListFromAny(raw: Any?): List<Int> = when (raw) {
        is List<*> -> raw.mapNotNull { (it as? Number)?.toInt() }
        is Map<*, *> -> raw.entries
            .sortedBy { it.key?.toString()?.toIntOrNull() ?: Int.MAX_VALUE }
            .mapNotNull { (it.value as? Number)?.toInt() }
        else -> emptyList()
    }

    private fun parseDiceBagsFromAny(raw: Any?): Map<String, SnakesDiceBag> {
        val out = LinkedHashMap<String, SnakesDiceBag>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val uid = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val map = v as? Map<*, *> ?: return@forEach
                val rem = parseIntListFromAny(map["remaining"]).filter { it in 1..6 }
                val rec = parseIntListFromAny(map["recentRolls"]).filter { it in 1..6 }.takeLast(SnakesDiceRng.RECENT_HISTORY_LIMIT)
                out[uid] = SnakesDiceBag(remaining = rem, recentRolls = rec)
            }
        }
        return out
    }

    private fun parseRecentRollsMapFromAny(raw: Any?): Map<String, List<Int>> {
        val out = LinkedHashMap<String, List<Int>>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val uid = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                out[uid] = parseIntListFromAny(v).filter { it in 1..6 }.takeLast(SnakesDiceRng.RECENT_HISTORY_LIMIT)
            }
        }
        return out
    }

    private fun parseRollHistoryFromAny(raw: Any?): List<com.example.ludo.LudoRollLogEntry> = when (raw) {
        is List<*> -> raw.mapNotNull { com.example.ludo.LudoRollLogEntry.fromRtdbMap(it as? Map<*, *>) }
        is Map<*, *> -> raw.entries
            .sortedBy { it.key?.toString()?.toIntOrNull() ?: Int.MAX_VALUE }
            .mapNotNull { com.example.ludo.LudoRollLogEntry.fromRtdbMap(it.value as? Map<*, *>) }
        else -> emptyList()
    }.takeLast(com.example.ludo.LudoRollLogEntry.MAX_HISTORY_SIZE)

    private fun parseRoomFromMutableData(snap: MutableData, fallbackCode: String): SnakesRoom {
        val metaSnap = snap.child("meta")
        val roomSeedMeta = (metaSnap.child("roomSeed").value as? Number)?.toLong() ?: 0L
        val specialTilesMeta = parseSpecialTilesFromAny(metaSnap.child("specialTiles").value)
        val meta = SnakesRoomMeta(
            roomCode = (metaSnap.child("roomCode").value as? String)?.trim()?.ifBlank { fallbackCode } ?: fallbackCode,
            hostUid = (metaSnap.child("hostUid").value as? String)?.trim().orEmpty(),
            maxPlayers = ((metaSnap.child("maxPlayers").value as? Number)?.toInt() ?: 4).coerceIn(2, 6),
            mode = SnakesMode.fromWire(metaSnap.child("mode").value as? String),
            gameMode = com.example.ludo.SnakesGameMode.fromWire(metaSnap.child("gameMode").value as? String),
            boardTheme = SnakesBoardTheme.fromWire(metaSnap.child("boardTheme").value as? String),
            status = SnakesRoomStatus.fromWire(metaSnap.child("status").value as? String),
            createdAt = (metaSnap.child("createdAt").value as? Number)?.toLong() ?: 0L,
            lastActivityAt = (metaSnap.child("lastActivityAt").value as? Number)?.toLong() ?: 0L,
            closedAt = (metaSnap.child("closedAt").value as? Number)?.toLong() ?: 0L,
            closedReason = (metaSnap.child("closedReason").value as? String)?.trim().orEmpty(),
            isSoloBot = metaSnap.child("isSoloBot").value as? Boolean ?: false,
            ruleset = com.example.ludo.ArenaRuleset.fromWire(metaSnap.child("ruleset").value as? String),
            roomSeed = roomSeedMeta,
            specialTiles = specialTilesMeta
        )

        val connected = LinkedHashSet<String>()
        snap.child("connected").children.forEach { child ->
            val cUid = child.key?.trim().orEmpty()
            if (cUid.isNotBlank() && child.value == true) {
                connected.add(cUid)
            }
        }

        val players = LinkedHashMap<String, SnakesPlayer>()
        snap.child("players").children.forEach { child ->
            val pUid = child.key?.trim().orEmpty()
            if (pUid.isBlank()) return@forEach
            val isBot = child.child("isBot").value as? Boolean ?: false
            val onlineRaw = child.child("isOnline").value as? Boolean
            val isOnlineVal = onlineRaw ?: (isBot || (pUid in connected))
            val statusVal = (child.child("status").value as? String)?.trim().orEmpty().ifBlank { "ACTIVE" }
            val removedFlag = child.child("removedByHost").value as? Boolean ?: false
            players[pUid] = SnakesPlayer(
                uid = pUid,
                username = (child.child("username").value as? String)?.trim().orEmpty(),
                displayName = (child.child("displayName").value as? String)?.trim().orEmpty(),
                photoUrl = (child.child("photoUrl").value as? String)?.trim().orEmpty(),
                seat = ((child.child("seat").value as? Number)?.toInt() ?: players.size).coerceIn(0, 5),
                isBot = isBot,
                joinedAt = (child.child("joinedAt").value as? Number)?.toLong() ?: 0L,
                isOnline = isOnlineVal && !removedFlag && !statusVal.equals("LEFT", ignoreCase = true),
                lastSeen = (child.child("lastSeen").value as? Number)?.toLong() ?: 0L,
                status = statusVal,
                removedByHost = removedFlag
            )
        }

        val positions = LinkedHashMap<String, Int>()
        snap.child("positions").children.forEach { child ->
            val pUid = child.key?.trim().orEmpty()
            if (pUid.isNotBlank()) {
                positions[pUid] = ((child.value as? Number)?.toInt() ?: 0).coerceIn(0, meta.gameMode.targetSquare)
            }
        }
        players.values.filter { !it.isLeft }.forEach { p -> positions.putIfAbsent(p.uid, 0) }

        val shields = LinkedHashMap<String, Int>()
        snap.child("shields").children.forEach { child ->
            val sUid = child.key?.trim().orEmpty()
            if (sUid.isNotBlank()) {
                shields[sUid] = ((child.value as? Number)?.toInt() ?: 0).coerceIn(0, 3)
            }
        }

        val gameSnap = snap.child("game")
        val finishOrder = gameSnap.child("finishOrder").children
            .mapNotNull { it.value as? String }
            .filter { it.isNotBlank() }

        val gameLastRollSnap = gameSnap.child("lastRoll")
        val gameLastRoll = if (gameLastRollSnap.value != null) {
            SnakesLastRoll(
                rollId = (gameLastRollSnap.child("rollId").value as? String)?.trim().orEmpty(),
                rollerUid = (gameLastRollSnap.child("rollerUid").value as? String)?.trim().orEmpty(),
                value = (gameLastRollSnap.child("value").value as? Number)?.toInt() ?: 0,
                fromPos = (gameLastRollSnap.child("fromPos").value as? Number)?.toInt() ?: 0,
                walkEndPos = (gameLastRollSnap.child("walkEndPos").value as? Number)?.toInt() ?: 0,
                finalPos = (gameLastRollSnap.child("finalPos").value as? Number)?.toInt() ?: 0,
                eventType = SnakesEventType.fromWire(gameLastRollSnap.child("eventType").value as? String),
                bumpedVictimUid = (gameLastRollSnap.child("bumpedVictimUid").value as? String)?.trim().orEmpty(),
                bumpedToPos = (gameLastRollSnap.child("bumpedToPos").value as? Number)?.toInt() ?: 0,
                timestamp = (gameLastRollSnap.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        } else null

        val game = SnakesGameState(
            turnUid = (gameSnap.child("turnUid").value as? String)?.trim().orEmpty(),
            phase = SnakesGamePhase.fromWire(gameSnap.child("phase").value as? String),
            diceValue = (gameSnap.child("diceValue").value as? Number)?.toInt() ?: 0,
            consecutiveSixes = (gameSnap.child("consecutiveSixes").value as? Number)?.toInt() ?: 0,
            turnStartPos = (gameSnap.child("turnStartPos").value as? Number)?.toInt() ?: 0,
            winnerUid = (gameSnap.child("winnerUid").value as? String)?.trim().orEmpty(),
            finishOrder = finishOrder,
            statusText = (gameSnap.child("statusText").value as? String)?.trim().orEmpty(),
            turnStartedAt = (gameSnap.child("turnStartedAt").value as? Number)?.toLong() ?: 0L,
            turnNumber = (gameSnap.child("turnNumber").value as? Number)?.toInt() ?: 0,
            lastRoll = gameLastRoll,
            roomSeed = (gameSnap.child("roomSeed").value as? Number)?.toLong() ?: roomSeedMeta,
            specialTiles = parseSpecialTilesFromAny(gameSnap.child("specialTiles").value).ifEmpty { specialTilesMeta },
            momentum = parseUidIntMapFromAny(gameSnap.child("momentum").value),
            readyCard = parseUidStringMapFromAny(gameSnap.child("readyCard").value),
            pendingTwinDice = parseIntListFromAny(gameSnap.child("pendingTwinDice").value).filter { it in 1..6 }.take(2),
            pendingWildcard = (gameSnap.child("pendingWildcard").value as? String).orEmpty(),
            ladderBonusUsedThisTurn = gameSnap.child("ladderBonusUsedThisTurn").value as? Boolean ?: false,
            diceBags = parseDiceBagsFromAny(gameSnap.child("diceBags").value),
            recentRollsByUid = parseRecentRollsMapFromAny(gameSnap.child("recentRollsByUid").value),
            rollHistory = parseRollHistoryFromAny(gameSnap.child("rollHistory").value),
            snakesBlocked = parseUidIntMapFromAny(gameSnap.child("snakesBlocked").value),
            powersUsed = parseUidIntMapFromAny(gameSnap.child("powersUsed").value),
            bumpsMade = parseUidIntMapFromAny(gameSnap.child("bumpsMade").value),
            biggestComebackTiles = parseUidIntMapFromAny(gameSnap.child("biggestComebackTiles").value),
            dramaBanner = (gameSnap.child("dramaBanner").value as? String).orEmpty(),
            dramaBannerSeq = (gameSnap.child("dramaBannerSeq").value as? Number)?.toLong() ?: 0L,
            turnDurationMs = (gameSnap.child("turnDurationMs").value as? Number)?.toLong()
                ?: SnakesLaddersDiceEngine.computeDynamicTurnMs(players.count { !it.value.isLeft }.coerceAtLeast(2)),
            nudgeAppliedThisTurn = gameSnap.child("nudgeAppliedThisTurn").value as? Boolean ?: false,
            nudgeBaseDice = (gameSnap.child("nudgeBaseDice").value as? Number)?.toInt() ?: 0
        )

        return SnakesRoom(
            meta = meta,
            players = players,
            positions = positions,
            shields = shields,
            connectedUids = connected,
            game = game
        )
    }

    suspend fun updateRoomTheme(roomCode: String, theme: SnakesBoardTheme): Result<Unit> = runCatching {
        val db = requireRtdb()
        db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            .updateChildren(
                mapOf(
                    "meta/boardTheme" to theme.wire,
                    "meta/lastActivityAt" to System.currentTimeMillis()
                )
            ).await()
    }

    suspend fun sendReaction(roomCode: String, uid: String, emoji: String): Result<Unit> = runCatching {
        val db = requireRtdb()
        val nowMs = System.currentTimeMillis()
        db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            .child("reactions").child(uid)
            .setValue(mapOf("emoji" to emoji, "timestamp" to nowMs))
            .await()
    }

    suspend fun sendChatMessage(
        roomCode: String,
        senderUid: String,
        senderName: String,
        seat: Int,
        text: String,
        isSticker: Boolean = false
    ): Result<Unit> = runCatching {
        val clean = text.trim()
        if (clean.isBlank()) return@runCatching
        val db = requireRtdb()
        val nowMs = System.currentTimeMillis()
        val roomChatRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode).child("chat")
        val chatRef = roomChatRef.push()
        val maxLen = if (isSticker || clean.startsWith("http://") || clean.startsWith("https://")) 600 else 240
        chatRef.setValue(
            mapOf(
                "senderUid" to senderUid,
                "senderName" to senderName.ifBlank { "Player" },
                "seat" to seat,
                "text" to clean.take(maxLen),
                "isSticker" to isSticker,
                "timestamp" to nowMs
            )
        ).await()
        pruneRoomChat(roomChatRef)
    }

    suspend fun sendInvites(
        targetUids: List<String>,
        roomCode: String,
        fromUid: String,
        fromName: String,
        mode: SnakesMode,
        theme: SnakesBoardTheme
    ) {
        val db = rtdbProvider() ?: return
        val nowMs = System.currentTimeMillis()
        val normalizedCode = roomCode.trim().uppercase()
        val cleanTargets = targetUids.distinct().filter { it.isNotBlank() && it != fromUid }
        cleanTargets.forEach { targetUid ->
            runCatching {
                db.getReference(NODE_SNAKES_INVITES).child(targetUid).push()
                    .setValue(
                        mapOf(
                            "roomCode" to normalizedCode,
                            "fromUid" to fromUid,
                            "fromName" to fromName.ifBlank { "A friend" },
                            "mode" to mode.wire,
                            "theme" to theme.wire,
                            "timestamp" to nowMs
                        )
                    ).await()
            }
        }
        if (cleanTargets.isNotEmpty()) {
            com.example.data.PushDispatcher.notifyGameInvite(
                gameType = "snakes",
                roomCode = normalizedCode,
                senderId = fromUid,
                senderName = fromName.ifBlank { "A friend" },
                recipientUids = cleanTargets,
                preview = "Jump straight into Snakes & Ladders room #$normalizedCode"
            )
        }
    }

    suspend fun leaveRoomCleanly(
        room: SnakesRoom?,
        uid: String,
        username: String
    ) {
        val roomCode = room?.meta?.roomCode?.trim()?.uppercase().orEmpty()
        if (roomCode.isBlank()) return
        val db = rtdbProvider() ?: return
        val roomRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
        val nowMs = System.currentTimeMillis()
        runCatching {
            roomRef.child("connected").child(uid).onDisconnect().cancel().await()
            roomRef.child("connected").child(uid).removeValue().await()

            val remainingConnected = room?.connectedUids.orEmpty() - uid
            val remainingPlayers = room?.players.orEmpty().keys - uid
            val shouldClose = remainingConnected.isEmpty() ||
                (room?.meta?.status == SnakesRoomStatus.WAITING && room.meta.hostUid == uid && remainingPlayers.isEmpty())

            if (shouldClose) {
                roomRef.updateChildren(
                    mapOf(
                        "meta/status" to SnakesRoomStatus.CLOSED.wire,
                        "meta/closedAt" to nowMs,
                        "meta/closedReason" to "All players left",
                        "meta/lastActivityAt" to nowMs,
                        "game/phase" to SnakesGamePhase.CLOSED.wire
                    )
                ).await()
                AppAuditLogger.log(
                    category = AppAuditLogger.CAT_SNAKES,
                    action = "SNAKES_ROOM_CLOSED",
                    actorUid = uid,
                    actorUsername = username,
                    summary = "Closed Snakes & Ladders room #$roomCode",
                    roomCode = roomCode
                )
            } else if (room?.meta?.status == SnakesRoomStatus.WAITING) {
                val updates = mutableMapOf<String, Any?>(
                    "players/$uid" to null,
                    "positions/$uid" to null,
                    "meta/lastActivityAt" to nowMs
                )
                if (room.meta.hostUid == uid) {
                    val nextHost = room.orderedPlayers.firstOrNull { it.uid != uid }?.uid
                    if (!nextHost.isNullOrBlank()) {
                        updates["meta/hostUid"] = nextHost
                    }
                }
                roomRef.updateChildren(updates).await()
            } else if (room?.meta?.status == SnakesRoomStatus.PLAYING && room.game.turnUid == uid) {
                val nextActive = room.activePlayers.firstOrNull { it.uid != uid && it.uid in remainingConnected }
                    ?: room.activePlayers.firstOrNull { it.uid != uid }
                if (nextActive != null) {
                    roomRef.updateChildren(
                        mapOf(
                            "game/turnUid" to nextActive.uid,
                            "game/consecutiveSixes" to 0,
                            "game/turnStartedAt" to nowMs,
                            "meta/lastActivityAt" to nowMs
                        )
                    ).await()
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "leaveRoomCleanly failed for #$roomCode: ${err.message}")
        }
    }

    fun attachDisconnectPresence(roomCode: String, uid: String) {
        val db = rtdbProvider() ?: return
        runCatching {
            val roomRef = db.getReference(NODE_SNAKES_ROOMS).child(roomCode)
            val connRef = roomRef.child("connected").child(uid)
            connRef.onDisconnect().removeValue()
            connRef.setValue(true)

            val playerRef = roomRef.child("players").child(uid)
            playerRef.onDisconnect().updateChildren(
                mapOf(
                    "isOnline" to false,
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            )
            playerRef.updateChildren(
                mapOf(
                    "isOnline" to true,
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    /**
     * Room Creator (Host) ONLY: removes a player cleanly from Snakes & Ladders.
     * - Sets `status = "LEFT"`, `removedByHost = true`, `isOnline = false`, clears position.
     * - Strictly NO AI ever takes turns for them.
     * - Auto-wins if only 1 active player remains during PLAYING, or advances turn if kicked player held it.
     */
    suspend fun removePlayerByHost(
        room: SnakesRoom,
        hostUid: String,
        targetUid: String
    ): Result<String> {
        return try {
            if (room.meta.hostUid != hostUid) {
                return Result.failure(IllegalStateException("Only the room host can remove players."))
            }
            if (targetUid.isBlank() || targetUid == hostUid) {
                return Result.failure(IllegalStateException("Cannot remove the room host."))
            }
            val target = room.players[targetUid]
                ?: return Result.failure(IllegalStateException("Player not found in room."))
            if (target.isLeft) return Result.success(target.handle)

            val db = requireRtdb()
            val roomCode = room.meta.roomCode
            val nowMs = System.currentTimeMillis()
            val remainingActive = room.activePlayers.filter { it.uid != targetUid }

            val updates = linkedMapOf<String, Any?>(
                "players/$targetUid/status" to "LEFT",
                "players/$targetUid/removedByHost" to true,
                "players/$targetUid/isOnline" to false,
                "players/$targetUid/lastSeen" to ServerValue.TIMESTAMP,
                "connected/$targetUid" to null,
                "positions/$targetUid" to null,
                "meta/lastActivityAt" to nowMs
            )

            if (room.meta.status == SnakesRoomStatus.PLAYING && room.game.phase != SnakesGamePhase.FINISHED) {
                if (remainingActive.size <= 1) {
                    val winner = remainingActive.firstOrNull()
                    val winnerUid = winner?.uid.orEmpty()
                    val winnerName = winner?.bestName ?: "Winner"
                    updates["meta/status"] = SnakesRoomStatus.FINISHED.wire
                    updates["game/phase"] = SnakesGamePhase.FINISHED.wire
                    updates["game/winnerUid"] = winnerUid
                    updates["game/finishOrder"] = if (winnerUid.isNotBlank()) listOf(winnerUid) else emptyList<String>()
                    updates["game/statusText"] = "$winnerName wins as the last active player!"
                    updates["game/turnStartedAt"] = nowMs
                    updates["game/turnNumber"] = room.game.turnNumber + 1
                } else if (room.game.turnUid == targetUid) {
                    val orderedAll = room.orderedPlayers
                    val nextIdx = SnakesRulesEngine.getNextActivePlayerIndex(orderedAll, targetUid)
                    val nextPlayer = if (nextIdx >= 0 && orderedAll[nextIdx].uid != targetUid) {
                        orderedAll[nextIdx]
                    } else {
                        remainingActive.first()
                    }
                    updates["game/turnUid"] = nextPlayer.uid
                    updates["game/consecutiveSixes"] = 0
                    updates["game/turnStartPos"] = room.positions[nextPlayer.uid] ?: 0
                    updates["game/turnStartedAt"] = nowMs
                    updates["game/turnNumber"] = room.game.turnNumber + 1
                    updates["game/statusText"] = "${target.bestName} left • ${nextPlayer.bestName}'s turn"
                }
            }

            db.getReference(NODE_SNAKES_ROOMS).child(roomCode).updateChildren(updates).await()
            Result.success(target.handle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeRoom(roomCode: String): Flow<Result<SnakesRoom?>> = callbackFlow {
        val db = rtdbProvider()
        if (db == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not available.")))
            close()
            return@callbackFlow
        }
        val normalized = roomCode.trim().uppercase()
        val ref = db.getReference(NODE_SNAKES_ROOMS).child(normalized)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(Result.success(null))
                } else {
                    trySend(Result.success(parseRoom(snapshot, normalized)))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(Result.failure(Exception("RTDB snakesRooms/$normalized cancelled: ${error.message}", error.toException())))
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun parseRoom(snap: DataSnapshot, fallbackCode: String): SnakesRoom {
        val metaSnap = snap.child("meta")
        val roomSeedMeta = (metaSnap.child("roomSeed").value as? Number)?.toLong() ?: 0L
        val specialTilesMeta = parseSpecialTilesFromAny(metaSnap.child("specialTiles").value)
        val meta = SnakesRoomMeta(
            roomCode = (metaSnap.child("roomCode").value as? String)?.trim()?.ifBlank { fallbackCode } ?: fallbackCode,
            hostUid = (metaSnap.child("hostUid").value as? String)?.trim().orEmpty(),
            maxPlayers = ((metaSnap.child("maxPlayers").value as? Number)?.toInt() ?: 4).coerceIn(2, 6),
            mode = SnakesMode.fromWire(metaSnap.child("mode").value as? String),
            gameMode = com.example.ludo.SnakesGameMode.fromWire(metaSnap.child("gameMode").value as? String),
            boardTheme = SnakesBoardTheme.fromWire(metaSnap.child("boardTheme").value as? String),
            status = SnakesRoomStatus.fromWire(metaSnap.child("status").value as? String),
            createdAt = (metaSnap.child("createdAt").value as? Number)?.toLong() ?: 0L,
            lastActivityAt = (metaSnap.child("lastActivityAt").value as? Number)?.toLong() ?: 0L,
            closedAt = (metaSnap.child("closedAt").value as? Number)?.toLong() ?: 0L,
            closedReason = (metaSnap.child("closedReason").value as? String)?.trim().orEmpty(),
            isSoloBot = metaSnap.child("isSoloBot").value as? Boolean ?: false,
            hasCustomSeatOrder = metaSnap.child("hasCustomSeatOrder").value as? Boolean ?: false,
            firstTurnMode = (metaSnap.child("firstTurnMode").value as? String)?.trim().orEmpty().ifBlank { FirstTurnMode.RANDOM.wire },
            lastSeatChange = RoomSeatChangeEvent.fromSnapshot(metaSnap.child("lastSeatChange")),
            ruleset = com.example.ludo.ArenaRuleset.fromWire(metaSnap.child("ruleset").value as? String),
            roomSeed = roomSeedMeta,
            specialTiles = specialTilesMeta
        )

        val connected = LinkedHashSet<String>()
        snap.child("connected").children.forEach { child ->
            val cUid = child.key?.trim().orEmpty()
            if (cUid.isNotBlank() && child.value == true) {
                connected.add(cUid)
            }
        }

        val players = LinkedHashMap<String, SnakesPlayer>()
        snap.child("players").children.forEach { child ->
            val pUid = child.key?.trim().orEmpty()
            if (pUid.isBlank()) return@forEach
            val isBot = child.child("isBot").value as? Boolean ?: false
            val isOnlineVal = if (child.hasChild("isOnline")) {
                child.child("isOnline").value as? Boolean ?: (pUid in connected)
            } else {
                isBot || (pUid in connected)
            }
            val statusVal = (child.child("status").value as? String)?.trim().orEmpty().ifBlank { "ACTIVE" }
            val removedFlag = child.child("removedByHost").value as? Boolean ?: false
            val parsedSeat = ((child.child("seat").value as? Number)?.toInt() ?: players.size).coerceIn(0, 5)
            val parsedColor = ((child.child("colorIndex").value as? Number)?.toInt() ?: parsedSeat).coerceIn(0, 5)
            players[pUid] = SnakesPlayer(
                uid = pUid,
                username = (child.child("username").value as? String)?.trim().orEmpty(),
                displayName = (child.child("displayName").value as? String)?.trim().orEmpty(),
                photoUrl = (child.child("photoUrl").value as? String)?.trim().orEmpty(),
                seat = parsedSeat,
                isBot = isBot,
                joinedAt = (child.child("joinedAt").value as? Number)?.toLong() ?: 0L,
                isOnline = isOnlineVal && !removedFlag && !statusVal.equals("LEFT", ignoreCase = true),
                lastSeen = (child.child("lastSeen").value as? Number)?.toLong() ?: 0L,
                status = statusVal,
                removedByHost = removedFlag,
                colorIndex = parsedColor
            )
        }

        val positions = LinkedHashMap<String, Int>()
        snap.child("positions").children.forEach { child ->
            val pUid = child.key?.trim().orEmpty()
            if (pUid.isNotBlank()) {
                positions[pUid] = ((child.value as? Number)?.toInt() ?: 0).coerceIn(0, meta.gameMode.targetSquare)
            }
        }
        players.values.filter { !it.isLeft }.forEach { p -> positions.putIfAbsent(p.uid, 0) }

        val shields = LinkedHashMap<String, Int>()
        snap.child("shields").children.forEach { child ->
            val sUid = child.key?.trim().orEmpty()
            if (sUid.isNotBlank()) {
                shields[sUid] = ((child.value as? Number)?.toInt() ?: 0).coerceIn(0, 3)
            }
        }

        val gameSnap = snap.child("game")
        val lastRollSnap = gameSnap.child("lastRoll")
        val lastRoll = if (lastRollSnap.exists()) {
            SnakesLastRoll(
                rollId = (lastRollSnap.child("rollId").value as? String)?.trim().orEmpty(),
                rollerUid = (lastRollSnap.child("rollerUid").value as? String)?.trim().orEmpty(),
                value = (lastRollSnap.child("value").value as? Number)?.toInt() ?: 0,
                fromPos = (lastRollSnap.child("fromPos").value as? Number)?.toInt() ?: 0,
                walkEndPos = (lastRollSnap.child("walkEndPos").value as? Number)?.toInt() ?: 0,
                finalPos = (lastRollSnap.child("finalPos").value as? Number)?.toInt() ?: 0,
                eventType = SnakesEventType.fromWire(lastRollSnap.child("eventType").value as? String),
                bumpedVictimUid = (lastRollSnap.child("bumpedVictimUid").value as? String)?.trim().orEmpty(),
                bumpedToPos = (lastRollSnap.child("bumpedToPos").value as? Number)?.toInt() ?: 0,
                timestamp = (lastRollSnap.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        } else {
            null
        }

        val finishOrder = gameSnap.child("finishOrder").children
            .mapNotNull { it.value as? String }
            .filter { it.isNotBlank() }

        val game = SnakesGameState(
            turnUid = (gameSnap.child("turnUid").value as? String)?.trim().orEmpty(),
            phase = SnakesGamePhase.fromWire(gameSnap.child("phase").value as? String),
            diceValue = (gameSnap.child("diceValue").value as? Number)?.toInt() ?: 0,
            consecutiveSixes = (gameSnap.child("consecutiveSixes").value as? Number)?.toInt() ?: 0,
            turnStartPos = (gameSnap.child("turnStartPos").value as? Number)?.toInt() ?: 0,
            winnerUid = (gameSnap.child("winnerUid").value as? String)?.trim().orEmpty(),
            finishOrder = finishOrder,
            statusText = (gameSnap.child("statusText").value as? String)?.trim().orEmpty(),
            turnStartedAt = (gameSnap.child("turnStartedAt").value as? Number)?.toLong() ?: 0L,
            turnNumber = (gameSnap.child("turnNumber").value as? Number)?.toInt() ?: 0,
            lastRoll = lastRoll,
            roomSeed = (gameSnap.child("roomSeed").value as? Number)?.toLong() ?: roomSeedMeta,
            specialTiles = parseSpecialTilesFromAny(gameSnap.child("specialTiles").value).ifEmpty { specialTilesMeta },
            momentum = parseUidIntMapFromAny(gameSnap.child("momentum").value),
            readyCard = parseUidStringMapFromAny(gameSnap.child("readyCard").value),
            pendingTwinDice = parseIntListFromAny(gameSnap.child("pendingTwinDice").value).filter { it in 1..6 }.take(2),
            pendingWildcard = (gameSnap.child("pendingWildcard").value as? String).orEmpty(),
            ladderBonusUsedThisTurn = gameSnap.child("ladderBonusUsedThisTurn").value as? Boolean ?: false,
            diceBags = parseDiceBagsFromAny(gameSnap.child("diceBags").value),
            recentRollsByUid = parseRecentRollsMapFromAny(gameSnap.child("recentRollsByUid").value),
            rollHistory = parseRollHistoryFromAny(gameSnap.child("rollHistory").value),
            snakesBlocked = parseUidIntMapFromAny(gameSnap.child("snakesBlocked").value),
            powersUsed = parseUidIntMapFromAny(gameSnap.child("powersUsed").value),
            bumpsMade = parseUidIntMapFromAny(gameSnap.child("bumpsMade").value),
            biggestComebackTiles = parseUidIntMapFromAny(gameSnap.child("biggestComebackTiles").value),
            dramaBanner = (gameSnap.child("dramaBanner").value as? String).orEmpty(),
            dramaBannerSeq = (gameSnap.child("dramaBannerSeq").value as? Number)?.toLong() ?: 0L,
            turnDurationMs = (gameSnap.child("turnDurationMs").value as? Number)?.toLong()
                ?: SnakesLaddersDiceEngine.computeDynamicTurnMs(players.count { !it.value.isLeft }.coerceAtLeast(2)),
            nudgeAppliedThisTurn = gameSnap.child("nudgeAppliedThisTurn").value as? Boolean ?: false,
            nudgeBaseDice = (gameSnap.child("nudgeBaseDice").value as? Number)?.toInt() ?: 0
        )

        val reactions = LinkedHashMap<String, SnakesReaction>()
        snap.child("reactions").children.forEach { child ->
            val rUid = child.key?.trim().orEmpty()
            val emoji = (child.child("emoji").value as? String)?.trim().orEmpty()
            val ts = (child.child("timestamp").value as? Number)?.toLong() ?: 0L
            if (rUid.isNotBlank() && emoji.isNotBlank()) {
                reactions[rUid] = SnakesReaction(uid = rUid, emoji = emoji, timestamp = ts)
            }
        }

        val chatMessages = snap.child("chat").children.mapNotNull { child ->
            val id = child.key?.trim().orEmpty()
            val text = (child.child("text").value as? String)?.trim().orEmpty()
            if (id.isBlank() || text.isBlank()) return@mapNotNull null
            SnakesChatMessage(
                id = id,
                senderUid = (child.child("senderUid").value as? String)?.trim().orEmpty(),
                senderName = (child.child("senderName").value as? String)?.trim().orEmpty(),
                seat = ((child.child("seat").value as? Number)?.toInt() ?: 0).coerceIn(0, 5),
                text = text,
                isSticker = child.child("isSticker").value as? Boolean ?: false,
                timestamp = (child.child("timestamp").value as? Number)?.toLong() ?: 0L
            )
        }.sortedBy { it.timestamp }.takeLast(MAX_ROOM_CHAT_MESSAGES)

        return SnakesRoom(
            meta = meta,
            players = players,
            positions = positions,
            shields = shields,
            connectedUids = connected,
            game = game,
            reactions = reactions,
            chatMessages = chatMessages
        )
    }
}
