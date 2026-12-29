package com.example.ludo

import androidx.compose.runtime.Immutable

/**
 * Dice RNG mode for Ludo matches. All modes are strictly board-blind:
 * zero inspection of seat index, host status, bot status, token progress, or leader state.
 */
@Immutable
enum class DiceMode(
    val wire: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    /** Per-player 18-die shoe ({1..6} x 3), Fisher-Yates shuffled, refill at <= 4, symmetric anti-triple. */
    BALANCED_SHOE(
        wire = "BALANCED_SHOE",
        label = "Balanced Shoe",
        shortLabel = "18-Die Shoe",
        description = "Per-player 18-die shoe ({1..6} × 3) with refill ≤ 4 & no triples"
    ),

    /** Pure independent cryptographically secure rolls (`SecureRandom().nextInt(6) + 1`). */
    CLASSIC_PURE(
        wire = "CLASSIC_PURE",
        label = "Classic Pure",
        shortLabel = "Pure RNG",
        description = "Independent SecureRandom 1–6 rolls (true tabletop variance)"
    ),

    /** Shared 36-die table shoe ({1..6} x 6), refill at <= 8 — ideal for 4–6 player rooms. */
    SHARED_POOL(
        wire = "SHARED_POOL",
        label = "Shared Pool",
        shortLabel = "36-Die Pool",
        description = "36-die shared table shoe ({1..6} × 6), refill ≤ 8 (great for 4–6P)"
    );

    companion object {
        fun fromWire(raw: String?): DiceMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: BALANCED_SHOE
    }
}

/**
 * Policy when a player rolls a 3rd consecutive 6 (`6 -> 6 -> ?`).
 */
@Immutable
enum class TripleSixRule(
    val wire: String,
    val label: String,
    val shortLabel: String
) {
    /** 3rd consecutive roll is restricted symmetrically to 1..5 (default, playable 3rd move). */
    BANNED(
        wire = "BANNED",
        label = "No Triple 6 (1–5)",
        shortLabel = "6→6→1–5"
    ),

    /** Classic table penalty: rolling a 3rd 6 forfeits the turn cleanly (only possible in Classic Pure or unrestricted draws). */
    FORFEIT_TURN(
        wire = "FORFEIT_TURN",
        label = "Forfeit Turn",
        shortLabel = "3×6 Skip"
    );

    companion object {
        fun fromWire(raw: String?): TripleSixRule =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: BANNED
    }
}

/**
 * Rule governing two or more stacked same-color tokens on an outer-track tile.
 */
@Immutable
enum class SafeBlockMode(
    val wire: String,
    val label: String,
    val shortLabel: String
) {
    /** Stacked same-color tokens cannot be captured, but opponents may pass over them. */
    PASSABLE(
        wire = "PASSABLE",
        label = "Passable Stack",
        shortLabel = "Passable"
    ),

    /** Two or more stacked same-color tokens form a shield wall opponents cannot pass or land on. */
    BLOCKADE(
        wire = "BLOCKADE",
        label = "Blockade Wall",
        shortLabel = "Blockades"
    );

    companion object {
        fun fromWire(raw: String?): SafeBlockMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: PASSABLE
    }
}

/**
 * Match completion criteria for Ludo rooms.
 */
@Immutable
enum class FinishMode(
    val wire: String,
    val label: String,
    val shortLabel: String
) {
    /** Match continues until all ranks are decided (n-1 finishers). */
    ALL_RANKS(
        wire = "ALL_RANKS",
        label = "All Ranks",
        shortLabel = "All Ranks"
    ),

    /** Match ends immediately when the first player (or first team in 2v2) finishes. */
    FIRST_ONLY(
        wire = "FIRST_ONLY",
        label = "First to Finish",
        shortLabel = "1st Wins"
    );

    companion object {
        fun fromWire(raw: String?): FinishMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: ALL_RANKS
    }
}

/**
 * One-tap Ludo House Rules presets exposed in Lobby & Solo setup.
 */
@Immutable
enum class LudoRulesPreset(
    val wire: String,
    val label: String,
    val subtitle: String
) {
    CLASSIC("CLASSIC", "Classic", "4 tokens • 6 exit • Balanced shoe"),
    FAST_BLITZ("FAST_BLITZ", "Fast Blitz", "2 tokens • 1 or 6 exit • 1st Wins"),
    CHAOS_PARTY("CHAOS_PARTY", "Chaos Party", "Pure RNG • Blockades • 3×6 Skip"),
    TEAM_2V2("TEAM_2V2", "Team 2v2", "Opposite partners • Shared win");

    fun toConfig(maxPlayers: Int = 4): LudoRulesConfig = when (this) {
        CLASSIC -> LudoRulesConfig.CLASSIC
        FAST_BLITZ -> LudoRulesConfig.FAST_BLITZ
        CHAOS_PARTY -> LudoRulesConfig.CHAOS_PARTY
        TEAM_2V2 -> LudoRulesConfig.TEAM_2V2.copy(teamMode2v2 = maxPlayers == 4)
    }

    companion object {
        fun fromWire(raw: String?): LudoRulesPreset? =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * Full House Rules configuration for a Ludo room or Solo session.
 * Persisted cleanly to/from Firebase RTDB under `rooms/{roomId}/rules`.
 */
@Immutable
data class LudoRulesConfig(
    val diceMode: DiceMode = DiceMode.BALANCED_SHOE,
    val tokensPerPlayer: Int = 4,
    val exitOnOneOrSix: Boolean = false,
    val bonusOnCapture: Boolean = true,
    val bonusOnHome: Boolean = true,
    val tripleSixRule: TripleSixRule = TripleSixRule.BANNED,
    val safeBlocks: SafeBlockMode = SafeBlockMode.PASSABLE,
    val finishMode: FinishMode = FinishMode.ALL_RANKS,
    val teamMode2v2: Boolean = false,
    val colorblindShapes: Boolean = false
) {
    /** Returns a clamped/sanitized copy safe for a room with [maxPlayers] seats. */
    fun normalized(maxPlayers: Int = 4): LudoRulesConfig {
        val safeTokens = if (tokensPerPlayer <= 2) 2 else 4
        val allowTeam = teamMode2v2 && maxPlayers == 4
        return copy(
            tokensPerPlayer = safeTokens,
            teamMode2v2 = allowTeam
        )
    }

    /** Exact [LudoGameMode] mapping for legacy fields (`CLASSIC` = 4 tokens, `QUICK` = 2 tokens). */
    val legacyGameMode: LudoGameMode
        get() = if (tokensPerPlayer <= 2) LudoGameMode.QUICK else LudoGameMode.CLASSIC

    /** Partner seat for 2v2 mode (0↔2, 1↔3), or null when not active. */
    fun partnerSeatOf(seat: Int): Int? =
        if (!teamMode2v2 || seat !in 0..3) null else (seat + 2) % 4

    /** True when two seats are teammates in 2v2 mode. */
    fun areTeammates(seatA: Int, seatB: Int): Boolean =
        teamMode2v2 && seatA != seatB && seatA in 0..3 && seatB in 0..3 && ((seatA + 2) % 4 == seatB)

    /** Matching named preset, or null if customized. */
    fun matchingPreset(): LudoRulesPreset? = when (normalized(if (teamMode2v2) 4 else 4)) {
        CLASSIC -> LudoRulesPreset.CLASSIC
        FAST_BLITZ -> LudoRulesPreset.FAST_BLITZ
        CHAOS_PARTY -> LudoRulesPreset.CHAOS_PARTY
        TEAM_2V2 -> LudoRulesPreset.TEAM_2V2
        else -> null
    }

    /**
     * Compact human-readable pills describing the active Ludo ruleset for waiting rooms,
     * lobby cards, and in-game top bars.
     */
    fun summaryBadges(): List<String> = buildList {
        add(diceMode.shortLabel)
        add(if (tokensPerPlayer <= 2) "2 Tokens" else "4 Tokens")
        if (exitOnOneOrSix) add("1 or 6 Exit") else add("6 Exit")
        if (safeBlocks == SafeBlockMode.BLOCKADE) add("Blockades")
        if (tripleSixRule == TripleSixRule.FORFEIT_TURN) add("3×6 Skip")
        if (teamMode2v2) add("2v2 Team")
        if (finishMode == FinishMode.FIRST_ONLY) add("1st Wins")
        if (!bonusOnCapture) add("No Cut Bonus")
        if (!bonusOnHome) add("No Home Bonus")
        if (colorblindShapes) add("Shapes")
    }

    /** Serializable RTDB map representation for `rooms/{roomId}/rules`. */
    fun toRtdbMap(): Map<String, Any?> = linkedMapOf(
        "diceMode" to diceMode.wire,
        "tokensPerPlayer" to (if (tokensPerPlayer <= 2) 2 else 4),
        "exitOnOneOrSix" to exitOnOneOrSix,
        "bonusOnCapture" to bonusOnCapture,
        "bonusOnHome" to bonusOnHome,
        "tripleSixRule" to tripleSixRule.wire,
        "safeBlocks" to safeBlocks.wire,
        "finishMode" to finishMode.wire,
        "teamMode2v2" to teamMode2v2,
        "colorblindShapes" to colorblindShapes
    )

    companion object {
        val CLASSIC = LudoRulesConfig(
            diceMode = DiceMode.BALANCED_SHOE,
            tokensPerPlayer = 4,
            exitOnOneOrSix = false,
            bonusOnCapture = true,
            bonusOnHome = true,
            tripleSixRule = TripleSixRule.BANNED,
            safeBlocks = SafeBlockMode.PASSABLE,
            finishMode = FinishMode.ALL_RANKS,
            teamMode2v2 = false
        )

        val FAST_BLITZ = LudoRulesConfig(
            diceMode = DiceMode.BALANCED_SHOE,
            tokensPerPlayer = 2,
            exitOnOneOrSix = true,
            bonusOnCapture = true,
            bonusOnHome = true,
            tripleSixRule = TripleSixRule.BANNED,
            safeBlocks = SafeBlockMode.PASSABLE,
            finishMode = FinishMode.FIRST_ONLY,
            teamMode2v2 = false
        )

        val CHAOS_PARTY = LudoRulesConfig(
            diceMode = DiceMode.CLASSIC_PURE,
            tokensPerPlayer = 4,
            exitOnOneOrSix = true,
            bonusOnCapture = true,
            bonusOnHome = true,
            tripleSixRule = TripleSixRule.FORFEIT_TURN,
            safeBlocks = SafeBlockMode.BLOCKADE,
            finishMode = FinishMode.ALL_RANKS,
            teamMode2v2 = false
        )

        val TEAM_2V2 = LudoRulesConfig(
            diceMode = DiceMode.SHARED_POOL,
            tokensPerPlayer = 4,
            exitOnOneOrSix = false,
            bonusOnCapture = true,
            bonusOnHome = true,
            tripleSixRule = TripleSixRule.BANNED,
            safeBlocks = SafeBlockMode.BLOCKADE,
            finishMode = FinishMode.FIRST_ONLY,
            teamMode2v2 = true
        )

        fun fromRtdbMap(raw: Map<*, *>?, fallbackTokens: Int = 4): LudoRulesConfig {
            if (raw == null || raw.isEmpty()) {
                return LudoRulesConfig(tokensPerPlayer = if (fallbackTokens <= 2) 2 else 4)
            }
            fun boolOf(key: String, default: Boolean): Boolean = when (val v = raw[key]) {
                is Boolean -> v
                is String -> v.equals("true", ignoreCase = true)
                is Number -> v.toInt() != 0
                else -> default
            }
            val rawTokens = (raw["tokensPerPlayer"] as? Number)?.toInt()
                ?: raw["tokensPerPlayer"]?.toString()?.toIntOrNull()
                ?: fallbackTokens
            return LudoRulesConfig(
                diceMode = DiceMode.fromWire(raw["diceMode"]?.toString()),
                tokensPerPlayer = if (rawTokens <= 2) 2 else 4,
                exitOnOneOrSix = boolOf("exitOnOneOrSix", false),
                bonusOnCapture = boolOf("bonusOnCapture", true),
                bonusOnHome = boolOf("bonusOnHome", true),
                tripleSixRule = TripleSixRule.fromWire(raw["tripleSixRule"]?.toString()),
                safeBlocks = SafeBlockMode.fromWire(raw["safeBlocks"]?.toString()),
                finishMode = FinishMode.fromWire(raw["finishMode"]?.toString()),
                teamMode2v2 = boolOf("teamMode2v2", false),
                colorblindShapes = boolOf("colorblindShapes", false)
            )
        }
    }
}

/**
 * Rolling dice-log entry stored in RTDB & memory (last 50 rolls).
 * Strictly informational — never read back by the dice RNG.
 */
@Immutable
data class LudoRollLogEntry(
    val rollId: Long = 0L,
    val seat: Int = 0,
    val uid: String = "",
    val value: Int = 0,
    val ts: Long = 0L
) {
    fun toRtdbMap(): Map<String, Any?> = linkedMapOf(
        "rollId" to rollId,
        "seat" to seat,
        "uid" to uid,
        "value" to value,
        "ts" to ts
    )

    companion object {
        const val MAX_HISTORY_SIZE = 50

        fun fromRtdbMap(raw: Map<*, *>?): LudoRollLogEntry? {
            if (raw == null) return null
            val value = (raw["value"] as? Number)?.toInt()
                ?: raw["value"]?.toString()?.toIntOrNull()
                ?: return null
            if (value !in 1..6) return null
            return LudoRollLogEntry(
                rollId = (raw["rollId"] as? Number)?.toLong() ?: 0L,
                seat = (raw["seat"] as? Number)?.toInt() ?: 0,
                uid = raw["uid"]?.toString().orEmpty(),
                value = value,
                ts = (raw["ts"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

/**
 * Snakes & Ladders board-size & modifier mode selector.
 * Keeps `SnakesMode.CLASSIC` / `RIVAL_CHAOS` orthogonal and preserves `LOCKED_NEED_ONE` default.
 */
@Immutable
enum class SnakesGameMode(
    val wire: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val targetSquare: Int,
    val gridSize: Int
) {
    CLASSIC_100(
        wire = "CLASSIC_100",
        label = "Classic 100",
        shortLabel = "100 Sq",
        subtitle = "10×10 board • Classic 8L / 8S",
        targetSquare = 100,
        gridSize = 10
    ),
    FAST_64(
        wire = "FAST_64",
        label = "Fast 64",
        shortLabel = "64 Sq",
        subtitle = "8×8 sprint • Quick 5L / 5S",
        targetSquare = 64,
        gridSize = 8
    ),
    SHIELDS_BOOSTS(
        wire = "SHIELDS_BOOSTS",
        label = "Shields & Boosts",
        shortLabel = "Shields+Boost",
        subtitle = "10×10 • Symmetric +2 Boost & 1-use Snake Shield tiles",
        targetSquare = 100,
        gridSize = 10
    );

    fun summaryBadges(): List<String> = buildList {
        add(shortLabel)
        if (this@SnakesGameMode == SHIELDS_BOOSTS) {
            add("+2 Boost")
            add("1× Shield")
        }
    }

    companion object {
        fun fromWire(raw: String?): SnakesGameMode =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: CLASSIC_100
    }
}
