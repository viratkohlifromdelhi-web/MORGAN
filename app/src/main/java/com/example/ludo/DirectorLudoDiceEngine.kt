package com.example.ludo

import java.security.SecureRandom

/**
 * Compatibility facade routing ALL Ludo rolls directly to [LudoDiceRng] — a strictly
 * board-blind `SecureRandom` 18-die shoe with symmetric anti-triple blocking
 * (`6 -> 6 -> 6` and `1,1,1`..`5,5,5` strictly impossible).
 *
 * All previous position-aware Director modifiers (Quiet Board Breaker, Safe-Star Restraint,
 * Trapped in Home Stretch, Endgame Climax) have been completely removed.
 */
object DirectorLudoDiceEngine {

    const val BAG_COPIES_PER_FACE = LudoDiceRng.COPIES_PER_FACE
    const val BAG_REFILL_THRESHOLD = LudoDiceRng.REFILL_THRESHOLD

    private val secureRandom = SecureRandom()

    data class DirectorRollResult(
        val dice: Int,
        val nextRngState: LudoRngState,
        val flavorTag: String = ""
    )

    @Suppress("UNUSED_PARAMETER")
    fun rollDice(
        game: LudoGameState,
        seat: Int,
        uid: String,
        activeSeats: List<Int>,
        tokensToWin: Int = LudoEngine.TOKENS_PER_SEAT,
        shieldedSeats: Set<Int> = emptySet(),
        rng: SecureRandom = secureRandom,
        xoshiro: Xoshiro256PlusPlus = Xoshiro256PlusPlus(),
        isSixPlayer: Boolean = false
    ): DirectorRollResult {
        val key = uid.ifBlank { "seat_$seat" }
        val forcedBlockedFace = if (game.consecutiveSixes >= 2) 6 else null
        val (rolled, nextState) = LudoDiceRng.rollForPlayerBag(
            rngState = game.rngState,
            key = key,
            forcedBlockedFace = forcedBlockedFace,
            random = rng
        )
        return DirectorRollResult(
            dice = rolled,
            nextRngState = nextState,
            flavorTag = if (rolled == 6) "SIX" else ""
        )
    }

    /**
     * Kept for callers that record write-only unlock telemetry after a move commits.
     * None of these fields are ever read by [LudoDiceRng].
     */
    @Suppress("UNUSED_PARAMETER")
    fun onMoveResolved(
        rngState: LudoRngState,
        uid: String,
        captured: Boolean,
        landedSafeStar: Boolean,
        reachedHome: Boolean,
        unlockedTokenIdx: Int? = null
    ): LudoRngState {
        val nextUnlocked = if (unlockedTokenIdx != null) {
            rngState.lastUnlockedToken + (uid to unlockedTokenIdx)
        } else {
            rngState.lastUnlockedToken
        }
        return rngState.copy(
            lastUnlockedToken = nextUnlocked
        )
    }
}
