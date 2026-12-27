package com.example.ludo

import java.security.SecureRandom

/**
 * Compatibility facade routing directly to [LudoDiceRng] — strictly board-blind `SecureRandom`
 * 18-die shoe with symmetric anti-triple blocking.
 *
 * All previous position-aware standings, face telemetry, Boltzmann softmax utility nudges,
 * comeback boosts, and camper nudges have been completely removed.
 */
object PlotTwistLudoDiceEngine {

    private val secureRandom = SecureRandom()

    @Suppress("UNUSED_PARAMETER")
    fun rollDice(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        activeUids: List<String> = emptyList(),
        tokensToWin: Int = 4,
        shieldedSeats: Set<Int> = emptySet(),
        rng: Xoshiro256PlusPlus = Xoshiro256PlusPlus(),
        isSixPlayer: Boolean = false
    ): DirectorLudoDiceEngine.DirectorRollResult {
        val key = uid.ifBlank { "seat_$seat" }
        val forcedBlockedFace = if (game.consecutiveSixes >= 2) 6 else null
        val (rolled, nextState) = LudoDiceRng.rollForPlayerBag(
            rngState = game.rngState,
            key = key,
            forcedBlockedFace = forcedBlockedFace,
            random = secureRandom
        )
        return DirectorLudoDiceEngine.DirectorRollResult(
            dice = rolled,
            nextRngState = nextState,
            flavorTag = if (rolled == 6) "SIX" else ""
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun onMoveResolved(
        rngState: LudoRngState,
        uid: String,
        captured: Boolean,
        landedSafeStar: Boolean,
        reachedHome: Boolean,
        unlockedTokenIdx: Int? = null,
        victimUid: String? = null,
        victimOldStep: Int = -1,
        movedOffSafeStar: Boolean = false
    ): LudoRngState {
        val nextUnlocked = if (unlockedTokenIdx != null) {
            rngState.lastUnlockedToken + (uid to unlockedTokenIdx)
        } else {
            rngState.lastUnlockedToken
        }
        return rngState.copy(lastUnlockedToken = nextUnlocked)
    }
}
