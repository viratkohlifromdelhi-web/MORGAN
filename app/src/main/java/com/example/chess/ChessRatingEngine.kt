package com.example.chess

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Public-domain **Glicko-2** chess rating engine (Mark Glickman, 2013).
 *
 * Replaces fixed K=32 Elo with proper uncertainty (`RD`) and volatility (`σ`) tracking:
 * - Provisional players (`RD ≈ 350`) converge quickly toward their true strength.
 * - Established players (`RD ≈ 50–80`) have stable ratings resistant to single-game variance.
 * - Winning/losing against much stronger/weaker opponents scales accurately without artificial clamps.
 */
object ChessRatingEngine {
    const val DEFAULT_RATING = 1000.0
    const val DEFAULT_RD = 350.0
    const val DEFAULT_VOLATILITY = 0.06
    const val MIN_RATING = 100.0
    const val MAX_RATING = 3200.0
    const val MIN_RD = 30.0
    const val MAX_RD = 350.0

    // Glicko-2 scaling factor (173.7178 = 400 / ln(10))
    private const val SCALE = 173.7178
    private const val TAU = 0.5 // System volatility constraint (0.3–1.2; Lichess uses 0.75, classic uses 0.5)
    private const val EPSILON = 0.000001
    private const val PROVISIONAL_RD_THRESHOLD = 110.0

    data class GlickoResult(
        val newRating: Int,
        val ratingDelta: Int,
        val newRd: Double,
        val newVolatility: Double,
        val expectedScore: Double,
        val isProvisional: Boolean
    ) {
        /** Displayable ± confidence margin (1 standard deviation rounded). */
        val confidenceMargin: Int get() = newRd.roundToInt()
    }

    /**
     * Computes updated Glicko-2 rating, RD, and volatility for a single rated game.
     *
     * @param playerRating Current player rating (default 1000).
     * @param playerRd Current Rating Deviation (default 350 for brand-new accounts).
     * @param playerVolatility Current volatility σ (default 0.06).
     * @param opponentRating Opponent's current rating.
     * @param opponentRd Opponent's current RD (default 200 if unknown, 350 if unrated).
     * @param score Actual result: `1.0` = win, `0.5` = draw, `0.0` = loss.
     */
    fun updateRating(
        playerRating: Double,
        playerRd: Double = DEFAULT_RD,
        playerVolatility: Double = DEFAULT_VOLATILITY,
        opponentRating: Double,
        opponentRd: Double = DEFAULT_RD,
        score: Double
    ): GlickoResult {
        val safeR = playerRating.coerceIn(MIN_RATING, MAX_RATING)
        val safeRd = playerRd.coerceIn(MIN_RD, MAX_RD)
        val safeSigma = playerVolatility.coerceIn(0.01, 0.15)
        val safeOppR = opponentRating.coerceIn(MIN_RATING, MAX_RATING)
        val safeOppRd = opponentRd.coerceIn(MIN_RD, MAX_RD)
        val s = score.coerceIn(0.0, 1.0)

        // Step 2: Convert to Glicko-2 scale (centered around 1500 internally for standard math)
        val mu = (safeR - 1500.0) / SCALE
        val phi = safeRd / SCALE
        val muJ = (safeOppR - 1500.0) / SCALE
        val phiJ = safeOppRd / SCALE

        // Step 3: Compute variance v
        val gJ = g(phiJ)
        val eJ = e(mu, muJ, gJ)
        val vDenom = gJ * gJ * eJ * (1.0 - eJ)
        val v = if (vDenom > 1e-12) 1.0 / vDenom else 1e6

        // Step 4: Compute improvement delta
        val delta = v * gJ * (s - eJ)

        // Step 5: Compute new volatility sigma' via Illinois algorithm
        val a = ln(safeSigma * safeSigma)
        val deltaSq = delta * delta
        val phiSq = phi * phi
        val tauSq = TAU * TAU

        fun f(x: Double): Double {
            val ex = exp(x)
            val d = phiSq + v + ex
            val term1 = (ex * (deltaSq - phiSq - v - ex)) / (2.0 * d * d)
            val term2 = (x - a) / tauSq
            return term1 - term2
        }

        var bigA = a
        var bigB: Double
        if (deltaSq > phiSq + v) {
            bigB = ln(deltaSq - phiSq - v)
        } else {
            var k = 1
            while (f(a - k * TAU) < 0.0 && k < 64) {
                k++
            }
            bigB = a - k * TAU
        }

        var fA = f(bigA)
        var fB = f(bigB)
        var iter = 0
        while (abs(bigB - bigA) > EPSILON && iter < 100) {
            iter++
            val bigC = bigA + (bigA - bigB) * fA / (fB - fA)
            val fC = f(bigC)
            if (fC * fB <= 0.0) {
                bigA = bigB
                fA = fB
            } else {
                fA /= 2.0
            }
            bigB = bigC
            fB = fC
        }
        val sigmaPrime = exp(bigA / 2.0).coerceIn(0.01, 0.15)

        // Step 6: Pre-rating period RD
        val phiStar = sqrt(phiSq + sigmaPrime * sigmaPrime)

        // Step 7: New RD & new rating
        val newPhi = (1.0 / sqrt((1.0 / (phiStar * phiStar)) + (1.0 / v)))
        val newMu = mu + newPhi * newPhi * gJ * (s - eJ)

        // Step 8: Convert back to Elo-like scale
        val nextRatingExact = (SCALE * newMu + 1500.0).coerceIn(MIN_RATING, MAX_RATING)
        val nextRating = nextRatingExact.roundToInt()
        val prevRatingInt = safeR.roundToInt()
        val deltaInt = nextRating - prevRatingInt
        val nextRd = (SCALE * newPhi).coerceIn(MIN_RD, MAX_RD)

        return GlickoResult(
            newRating = nextRating,
            ratingDelta = deltaInt,
            newRd = nextRd,
            newVolatility = sigmaPrime,
            expectedScore = eJ,
            isProvisional = nextRd >= PROVISIONAL_RD_THRESHOLD
        )
    }

    /** Expected win probability (`0.0..1.0`) accounting for opponent rating uncertainty. */
    fun expectedScore(playerRating: Double, opponentRating: Double, opponentRd: Double = 75.0): Double {
        val mu = (playerRating - 1500.0) / SCALE
        val muJ = (opponentRating - 1500.0) / SCALE
        val phiJ = opponentRd.coerceIn(MIN_RD, MAX_RD) / SCALE
        return e(mu, muJ, g(phiJ))
    }

    /** Increases RD gently after long inactivity periods (`daysIdle >= 7`). */
    fun applyInactivityDecay(rd: Double, volatility: Double, daysIdle: Double): Double {
        if (daysIdle < 7.0) return rd.coerceIn(MIN_RD, MAX_RD)
        val periods = (daysIdle / 14.0).coerceAtMost(24.0)
        val phi = rd.coerceIn(MIN_RD, MAX_RD) / SCALE
        val sigma = volatility.coerceIn(0.01, 0.15)
        val decayedPhi = sqrt(phi * phi + periods * sigma * sigma)
        return (SCALE * decayedPhi).coerceIn(MIN_RD, MAX_RD)
    }

    /** Player rank badge label from rating + RD. */
    fun rankTier(rating: Int, rd: Double = 75.0): String {
        if (rd >= PROVISIONAL_RD_THRESHOLD) return "Provisional"
        return when {
            rating >= 2200 -> "Master"
            rating >= 2000 -> "Candidate"
            rating >= 1800 -> "Expert"
            rating >= 1600 -> "Class A"
            rating >= 1400 -> "Club"
            rating >= 1200 -> "Intermediate"
            rating >= 1000 -> "Contender"
            else -> "Challenger"
        }
    }

    private fun g(phi: Double): Double =
        1.0 / sqrt(1.0 + (3.0 * phi * phi) / (PI * PI))

    private fun e(mu: Double, muJ: Double, gJ: Double): Double =
        1.0 / (1.0 + exp(-gJ * (mu - muJ)))
}
