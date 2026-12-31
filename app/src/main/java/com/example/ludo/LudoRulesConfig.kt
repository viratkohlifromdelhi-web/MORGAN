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
 * High-level gameplay ruleset for both Ludo and Snakes & Ladders.
 * - [DYNAMIC_ARENA] is the default Morgan v2.38 fast-action, comeback-ready ruleset.
 * - [PURE_CLASSIC] preserves traditional board-blind play with zero power cards or special tiles.
 */
@Immutable
enum class ArenaRuleset(
    val wire: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String
) {
    /** Fast opening (starter piece + 12-die warmup + drought guard), balanced endgame, Momentum cards & Bounty cuts. */
    DYNAMIC_ARENA(
        wire = "DYNAMIC_ARENA",
        label = "Dynamic Arena",
        shortLabel = "Arena",
        subtitle = "Starter piece • 12-die warmup • Momentum cards"
    ),

    /** Pure board-blind 18-die shoe, triple-six ban, zero starter piece, zero cards, zero Hot Tiles, zero Snakes special tiles. */
    PURE_CLASSIC(
        wire = "PURE_CLASSIC",
        label = "Pure Classic",
        shortLabel = "Classic",
        subtitle = "Board-blind 18-die shoe • No cards • No special tiles"
    );

    companion object {
        fun fromWire(raw: String?): ArenaRuleset =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: DYNAMIC_ARENA
    }
}

/**
 * Top-level Ludo mode selector splitting pure traditional gameplay from Alpha Ludo variants.
 * Default is strictly [CLASSICAL] (no Twins, no starter piece, no bounty cuts, no cards, no twists).
 */
@Immutable
enum class LudoMode(
    val wire: String,
    val label: String,
    val shortLabel: String,
    val tagline: String,
    val description: String
) {
    CLASSICAL(
        wire = "CLASSICAL",
        label = "Classical Ludo",
        shortLabel = "Classical",
        tagline = "Pure traditional rules",
        description = "Traditional Ludo with no Twins, no starter piece, no Bounty Cuts, no Momentum cards, and no twists. Uses the 18-die balanced shoe, triple-six ban, exact finish roll, and a 60-second turn clock."
    ),
    ALPHA(
        wire = "ALPHA",
        label = "Alpha Ludo",
        shortLabel = "Alpha",
        tagline = "Special variants & twists",
        description = "Houses every special Ludo variant. Pick a subtype to enable its specific rules. Twin Dice is strictly restricted to the Twins subtype and never appears in Classical or any other subtype."
    );

    companion object {
        fun fromWireOrDefaultClassical(raw: String?): LudoMode =
            if (raw.equals(ALPHA.wire, ignoreCase = true)) ALPHA else CLASSICAL
    }
}

/**
 * Every real Alpha Ludo subtype backed by Morgan's Ludo engine.
 * Only [TWINS] enables Twin Dice (`TWIN_DICE`).
 */
@Immutable
enum class LudoAlphaSubtype(
    val wire: String,
    val label: String,
    val shortLabel: String,
    val shortBadge: String,
    val tagline: String,
    val description: String
) {
    DYNAMIC_ARENA(
        wire = "DYNAMIC_ARENA",
        label = "Dynamic Arena",
        shortLabel = "Arena",
        shortBadge = "CARDS",
        tagline = "Starter piece, bounties & Momentum",
        description = "Starts with one piece unlocked on the board, leader Bounty Cuts (bonus roll and Momentum boost), and tactical Momentum cards (±1 Nudge and Revenge Deploy). Twins are disabled in this subtype."
    ),
    TWINS(
        wire = "TWINS",
        label = "Twins",
        shortLabel = "Twins",
        shortBadge = "TWINS",
        tagline = "Two-die choice card at 100% Momentum",
        description = "The only Ludo subtype where Twin Dice are enabled. Reaching 100% Momentum can deal a Twins card that draws 2 fair dice before your roll so you pick 1 (cannot finish directly onto Home). Includes Alpha starter pace, Bounty Cuts, ±1 Nudge, and Revenge Deploy."
    ),
    FAST_BLITZ(
        wire = "FAST_BLITZ",
        label = "Fast Blitz",
        shortLabel = "Blitz",
        shortBadge = "2 TOKENS",
        tagline = "2 pieces, 1 or 6 exit, 1st wins",
        description = "High-speed match with 2 tokens per player. Exit base on a 1 or 6, begin with a starter piece on the board, and auto-move single legal moves. First player home wins immediately. Twins are disabled."
    ),
    CHAOS_PARTY(
        wire = "CHAOS_PARTY",
        label = "Chaos Party",
        shortLabel = "Chaos",
        shortBadge = "PURE RNG",
        tagline = "Pure RNG, Blockades & 3×6 skip",
        description = "Independent SecureRandom 1–6 rolls for true tabletop variance. Exit base on a 1 or 6, stacked same-color pieces form impassable Blockade walls, and a third consecutive 6 forfeits your turn. Twins are disabled."
    ),
    TEAM_2V2(
        wire = "TEAM_2V2",
        label = "Team 2v2",
        shortLabel = "2v2 Team",
        shortBadge = "TEAM",
        tagline = "Opposite partners, shared 36-die pool",
        description = "4-player team match pairing opposite corners (Red + Yellow vs Green + Blue). Uses a shared 36-die table pool with Blockade walls; once you finish, you control your partner's pieces. First team home wins. Twins are disabled."
    );

    companion object {
        fun fromWire(raw: String?): LudoAlphaSubtype? =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) }

        fun fromWireOrDefault(raw: String?): LudoAlphaSubtype =
            fromWire(raw) ?: DYNAMIC_ARENA
    }
}

/**
 * Tactical Momentum cards earned at 100% Momentum in Ludo `DYNAMIC_ARENA`.
 * Never usable to force an instant finish onto `HOME_STEP` / `SIX_HOME_STEP`.
 */
@Immutable
enum class LudoTacticalCard(
    val wire: String,
    val label: String,
    val shortPill: String
) {
    TWIN_DICE(
        wire = "TWIN_DICE",
        label = "Twin Dice",
        shortPill = "TWIN"
    ),
    TACTICAL_NUDGE(
        wire = "TACTICAL_NUDGE",
        label = "Tactical Nudge",
        shortPill = "±1 NUDGE"
    ),
    REVENGE_DEPLOY(
        wire = "REVENGE_DEPLOY",
        label = "Revenge Deploy",
        shortPill = "DEPLOY"
    );

    companion object {
        fun fromWire(raw: String?): LudoTacticalCard? =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * Tactical Momentum cards earned at 100% Momentum in Snakes & Ladders `DYNAMIC_ARENA`.
 * Restricted strictly outside the endgame lock zone (`pos < targetSquare - 10`).
 */
@Immutable
enum class SnakesTacticalCard(
    val wire: String,
    val label: String,
    val shortPill: String
) {
    TWIN_DICE(
        wire = "TWIN_DICE",
        label = "Twin Dice",
        shortPill = "TWIN"
    ),
    SNAKE_SHIELD(
        wire = "SNAKE_SHIELD",
        label = "Snake Shield",
        shortPill = "SHIELD"
    ),
    STEP_NUDGE(
        wire = "STEP_NUDGE",
        label = "Step Nudge",
        shortPill = "±1 NUDGE"
    );

    companion object {
        fun fromWire(raw: String?): SnakesTacticalCard? =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * Deterministic special event tiles placed symmetrically in Snakes & Ladders `DYNAMIC_ARENA`.
 */
@Immutable
enum class SnakesSpecialTileType(
    val wire: String,
    val symbol: String,
    val label: String
) {
    SPRINT_3(
        wire = "SPRINT_3",
        symbol = "⚡+3",
        label = "Sprint +3"
    ),
    FREE_SHIELD(
        wire = "FREE_SHIELD",
        symbol = "🛡️",
        label = "Free Shield"
    ),
    EXTRA_ROLL(
        wire = "EXTRA_ROLL",
        symbol = "🎲+1",
        label = "Extra Roll"
    ),
    WILDCARD(
        wire = "WILDCARD",
        symbol = "❓",
        label = "Wildcard"
    );

    companion object {
        fun fromWire(raw: String?): SnakesSpecialTileType? =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * Deterministic outcomes of landing on a Snakes & Ladders `WILDCARD` tile.
 */
@Immutable
enum class SnakesWildcardOutcome(
    val wire: String,
    val label: String,
    val shortBanner: String
) {
    SWAP_NEAREST_AHEAD(
        wire = "SWAP_NEAREST_AHEAD",
        label = "Swap Ahead",
        shortBanner = "SWAP AHEAD! 🔄"
    ),
    ROCKET_5(
        wire = "ROCKET_5",
        label = "Rocket +5",
        shortBanner = "ROCKET +5! 🚀"
    ),
    SHIELD_UP(
        wire = "SHIELD_UP",
        label = "Shield Up",
        shortBanner = "SHIELD UP! 🛡️"
    ),
    ALL_BACK_2(
        wire = "ALL_BACK_2",
        label = "All Rivals -2",
        shortBanner = "RIVALS -2! ⚡"
    );

    companion object {
        fun fromWire(raw: String?): SnakesWildcardOutcome? =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) }
    }
}

/** Shared Dynamic Arena balance constants referenced by Engine, RNG, and UI layers. */
object ArenaBalanceConstants {
    const val MOMENTUM_MAX = 100
    const val MOMENTUM_CARD_THRESHOLD = 100
    const val LUDO_HOT_TILE_INTERVAL_ROUNDS = 6
    const val LUDO_SAFE_STAR_OVERSTAY_TURNS = 4
    const val SNAKES_BUMP_PENALTY = 4
    const val SNAKES_BIG_DROP_THRESHOLD = 15
    const val SNAKES_ENDGAME_LOCK_OFFSET = 10
}

/**
 * Returns the turn timer duration in milliseconds.
 * - Ludo: fixed 60_000L ms (1 minute) across 2P–6P
 * - Snakes: 2P=16s, 3..4P=13s, 5..6P=10s (unchanged)
 */
fun turnDurationMsForPlayers(playerCount: Int, isSnakes: Boolean = false): Long =
    if (isSnakes) {
        when {
            playerCount <= 2 -> 16_000L
            playerCount <= 4 -> 13_000L
            else -> 10_000L
        }
    } else {
        LudoEngine.TURN_DURATION_MS
    }

/**
 * Single source of truth for Ludo Momentum delta (`0..MOMENTUM_MAX`).
 * Always returns `0` in pure endgame (`inEndgame == true`).
 */
fun momentumGainLudo(
    wasCutByEnemy: Boolean = false,
    noLegalMove: Boolean = false,
    bountyCutMade: Boolean = false,
    cutMade: Boolean = false,
    landedHotTile: Boolean = false,
    isTrailing: Boolean = false,
    rolledLow: Boolean = false,
    leftOverstayedSafeStar: Boolean = false,
    cutStreakBonus: Boolean = false,
    inEndgame: Boolean = false
): Int {
    if (inEndgame) return 0
    var gain = 0
    if (wasCutByEnemy) gain += 40
    if (noLegalMove) gain += 20
    if (bountyCutMade) gain += 30 else if (cutMade) gain += 12
    if (cutStreakBonus) gain += 10
    if (leftOverstayedSafeStar) gain += 8
    if (isTrailing) gain += 10
    if (rolledLow) gain += 6
    return gain.coerceIn(0, ArenaBalanceConstants.MOMENTUM_MAX)
}

/**
 * Single source of truth for Snakes & Ladders Momentum delta (`0..MOMENTUM_MAX`).
 * Always returns `0` in pure endgame (`inEndgame == true`).
 */
fun momentumGainSnakes(
    snakeDropTiles: Int = 0,
    wasBumpedByEnemy: Boolean = false,
    rolledLow: Boolean = false,
    isTrailing: Boolean = false,
    inEndgame: Boolean = false
): Int {
    if (inEndgame) return 0
    var gain = 0
    if (snakeDropTiles >= ArenaBalanceConstants.SNAKES_BIG_DROP_THRESHOLD) {
        gain += 60
    } else if (snakeDropTiles > 0) {
        gain += 35
    }
    if (wasBumpedByEnemy) gain += 25
    if (isTrailing) gain += 10
    if (rolledLow) gain += 6
    return gain.coerceIn(0, ArenaBalanceConstants.MOMENTUM_MAX)
}

/**
 * Clamps a cumulative Momentum total safely into `0..MOMENTUM_MAX`.
 */
fun applyMomentumGain(current: Int, gain: Int): Int =
    (current + gain.coerceAtLeast(0)).coerceIn(0, ArenaBalanceConstants.MOMENTUM_MAX)

/**
 * One-tap Ludo House Rules presets exposed in Lobby & Solo setup.
 */
@Immutable
enum class LudoRulesPreset(
    val wire: String,
    val label: String,
    val subtitle: String
) {
    DYNAMIC_ARENA("DYNAMIC_ARENA", "Dynamic Arena", "Starter piece • Warmup • Cards"),
    CLASSIC("CLASSIC", "Classic", "Pure Classic • 4 tokens • 6 exit • 18-die shoe"),
    FAST_BLITZ("FAST_BLITZ", "Fast Blitz", "2 tokens • 1 or 6 exit • 1st Wins"),
    CHAOS_PARTY("CHAOS_PARTY", "Chaos Party", "Pure RNG • Blockades • 3×6 Skip"),
    TEAM_2V2("TEAM_2V2", "Team 2v2", "Opposite partners • Shared win");

    fun toConfig(maxPlayers: Int = 4): LudoRulesConfig = when (this) {
        DYNAMIC_ARENA -> LudoRulesConfig.DYNAMIC_ARENA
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
    val colorblindShapes: Boolean = false,
    val mode: LudoMode = LudoMode.CLASSICAL,
    val alphaSubtype: LudoAlphaSubtype? = null,
    val ruleset: ArenaRuleset = ArenaRuleset.PURE_CLASSIC,
    val instantStarterPiece: Boolean = false,
    val hotTilesEnabled: Boolean = false,
    val bountyCutEnabled: Boolean = false,
    val momentumCardsEnabled: Boolean = false,
    val autoMoveSingleLegal: Boolean = false
) {
    /** True strictly when playing Alpha Ludo → Twins subtype with Momentum cards enabled. */
    val isTwinsEnabled: Boolean
        get() = mode == LudoMode.ALPHA && alphaSubtype == LudoAlphaSubtype.TWINS && momentumCardsEnabled

    /** Compact read-only mode label for Waiting Room & top-bar badges. */
    val modeBadgeText: String
        get() = when (mode) {
            LudoMode.CLASSICAL -> LudoMode.CLASSICAL.shortLabel
            LudoMode.ALPHA -> "Alpha · ${(alphaSubtype ?: LudoAlphaSubtype.DYNAMIC_ARENA).shortLabel}"
        }

    /** Returns a clamped/sanitized copy safe for a room with [maxPlayers] seats. */
    fun normalized(maxPlayers: Int = 4): LudoRulesConfig {
        val safeTokens = if (tokensPerPlayer <= 2) 2 else 4
        if (mode == LudoMode.CLASSICAL) {
            return copy(
                mode = LudoMode.CLASSICAL,
                alphaSubtype = null,
                ruleset = ArenaRuleset.PURE_CLASSIC,
                tokensPerPlayer = safeTokens,
                teamMode2v2 = false,
                instantStarterPiece = false,
                hotTilesEnabled = false,
                bountyCutEnabled = false,
                momentumCardsEnabled = false
            )
        }
        val resolvedSub = alphaSubtype ?: LudoAlphaSubtype.DYNAMIC_ARENA
        val allowTeam = (resolvedSub == LudoAlphaSubtype.TEAM_2V2 || teamMode2v2) && maxPlayers == 4
        return copy(
            mode = LudoMode.ALPHA,
            alphaSubtype = resolvedSub,
            ruleset = ArenaRuleset.DYNAMIC_ARENA,
            tokensPerPlayer = safeTokens,
            teamMode2v2 = allowTeam,
            hotTilesEnabled = false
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
    fun matchingPreset(): LudoRulesPreset? = when {
        mode == LudoMode.CLASSICAL -> LudoRulesPreset.CLASSIC
        alphaSubtype == LudoAlphaSubtype.DYNAMIC_ARENA -> LudoRulesPreset.DYNAMIC_ARENA
        alphaSubtype == LudoAlphaSubtype.FAST_BLITZ -> LudoRulesPreset.FAST_BLITZ
        alphaSubtype == LudoAlphaSubtype.CHAOS_PARTY -> LudoRulesPreset.CHAOS_PARTY
        alphaSubtype == LudoAlphaSubtype.TEAM_2V2 -> LudoRulesPreset.TEAM_2V2
        else -> null
    }

    /**
     * Compact human-readable pills describing the active Ludo ruleset for waiting rooms,
     * lobby cards, and in-game top bars. Never surfaces "Twin" outside Alpha -> Twins.
     */
    fun summaryBadges(): List<String> = buildList {
        add(modeBadgeText)
        add(diceMode.shortLabel)
        add(if (tokensPerPlayer <= 2) "2 Tokens" else "4 Tokens")
        if (exitOnOneOrSix) add("1 or 6 Exit") else add("6 Exit")
        if (mode == LudoMode.ALPHA) {
            if (instantStarterPiece) add("Starter")
            if (bountyCutEnabled) add("Bounty")
            if (momentumCardsEnabled) add("Cards")
        }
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
        "mode" to mode.wire,
        "alphaSubtype" to (if (mode == LudoMode.ALPHA) (alphaSubtype ?: LudoAlphaSubtype.DYNAMIC_ARENA).wire else null),
        "diceMode" to diceMode.wire,
        "tokensPerPlayer" to (if (tokensPerPlayer <= 2) 2 else 4),
        "exitOnOneOrSix" to exitOnOneOrSix,
        "bonusOnCapture" to bonusOnCapture,
        "bonusOnHome" to bonusOnHome,
        "tripleSixRule" to tripleSixRule.wire,
        "safeBlocks" to safeBlocks.wire,
        "finishMode" to finishMode.wire,
        "teamMode2v2" to teamMode2v2,
        "colorblindShapes" to colorblindShapes,
        "ruleset" to ruleset.wire,
        "instantStarterPiece" to instantStarterPiece,
        "bountyCutEnabled" to bountyCutEnabled,
        "momentumCardsEnabled" to momentumCardsEnabled,
        "autoMoveSingleLegal" to autoMoveSingleLegal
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
            teamMode2v2 = false,
            mode = LudoMode.CLASSICAL,
            alphaSubtype = null,
            ruleset = ArenaRuleset.PURE_CLASSIC,
            instantStarterPiece = false,
            hotTilesEnabled = false,
            bountyCutEnabled = false,
            momentumCardsEnabled = false,
            autoMoveSingleLegal = false
        )

        val DYNAMIC_ARENA = LudoRulesConfig(
            diceMode = DiceMode.BALANCED_SHOE,
            tokensPerPlayer = 4,
            exitOnOneOrSix = false,
            bonusOnCapture = true,
            bonusOnHome = true,
            tripleSixRule = TripleSixRule.BANNED,
            safeBlocks = SafeBlockMode.PASSABLE,
            finishMode = FinishMode.ALL_RANKS,
            teamMode2v2 = false,
            mode = LudoMode.ALPHA,
            alphaSubtype = LudoAlphaSubtype.DYNAMIC_ARENA,
            ruleset = ArenaRuleset.DYNAMIC_ARENA,
            instantStarterPiece = true,
            hotTilesEnabled = false,
            bountyCutEnabled = true,
            momentumCardsEnabled = true,
            autoMoveSingleLegal = true
        )

        val TWINS = LudoRulesConfig(
            diceMode = DiceMode.BALANCED_SHOE,
            tokensPerPlayer = 4,
            exitOnOneOrSix = false,
            bonusOnCapture = true,
            bonusOnHome = true,
            tripleSixRule = TripleSixRule.BANNED,
            safeBlocks = SafeBlockMode.PASSABLE,
            finishMode = FinishMode.ALL_RANKS,
            teamMode2v2 = false,
            mode = LudoMode.ALPHA,
            alphaSubtype = LudoAlphaSubtype.TWINS,
            ruleset = ArenaRuleset.DYNAMIC_ARENA,
            instantStarterPiece = true,
            hotTilesEnabled = false,
            bountyCutEnabled = true,
            momentumCardsEnabled = true,
            autoMoveSingleLegal = true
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
            teamMode2v2 = false,
            mode = LudoMode.ALPHA,
            alphaSubtype = LudoAlphaSubtype.FAST_BLITZ,
            ruleset = ArenaRuleset.DYNAMIC_ARENA,
            instantStarterPiece = true,
            hotTilesEnabled = false,
            bountyCutEnabled = true,
            momentumCardsEnabled = true,
            autoMoveSingleLegal = true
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
            teamMode2v2 = false,
            mode = LudoMode.ALPHA,
            alphaSubtype = LudoAlphaSubtype.CHAOS_PARTY,
            ruleset = ArenaRuleset.DYNAMIC_ARENA,
            instantStarterPiece = true,
            hotTilesEnabled = false,
            bountyCutEnabled = true,
            momentumCardsEnabled = true,
            autoMoveSingleLegal = true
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
            teamMode2v2 = true,
            mode = LudoMode.ALPHA,
            alphaSubtype = LudoAlphaSubtype.TEAM_2V2,
            ruleset = ArenaRuleset.DYNAMIC_ARENA,
            instantStarterPiece = true,
            hotTilesEnabled = false,
            bountyCutEnabled = true,
            momentumCardsEnabled = true,
            autoMoveSingleLegal = true
        )

        fun classicalDefault(tokensPerPlayer: Int = 4): LudoRulesConfig =
            CLASSIC.copy(tokensPerPlayer = if (tokensPerPlayer <= 2) 2 else 4)

        fun pureClassic(tokensPerPlayer: Int = 4): LudoRulesConfig =
            classicalDefault(tokensPerPlayer)

        fun dynamicArenaDefault(tokensPerPlayer: Int = 4): LudoRulesConfig =
            DYNAMIC_ARENA.copy(tokensPerPlayer = if (tokensPerPlayer <= 2) 2 else 4)

        fun alphaWithSubtype(subtype: LudoAlphaSubtype, maxPlayers: Int = 4): LudoRulesConfig = when (subtype) {
            LudoAlphaSubtype.DYNAMIC_ARENA -> DYNAMIC_ARENA
            LudoAlphaSubtype.TWINS -> TWINS
            LudoAlphaSubtype.FAST_BLITZ -> FAST_BLITZ
            LudoAlphaSubtype.CHAOS_PARTY -> CHAOS_PARTY
            LudoAlphaSubtype.TEAM_2V2 -> TEAM_2V2.copy(teamMode2v2 = maxPlayers == 4)
        }.normalized(maxPlayers)

        /**
         * Backward-compatible RTDB deserialization.
         * Legacy room payloads that omit `"mode"` strictly default to [LudoMode.CLASSICAL]
         * (`alphaSubtype = null`), ignoring legacy `twinsEnabled`, `hotTilesEnabled`, and
         * `diceFairness` flags.
         */
        fun fromRtdbMap(raw: Map<*, *>?, fallbackTokens: Int = 4): LudoRulesConfig {
            if (raw == null || raw.isEmpty()) {
                return CLASSIC.copy(tokensPerPlayer = if (fallbackTokens <= 2) 2 else 4)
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
            val parsedMode = LudoMode.fromWireOrDefaultClassical(raw["mode"]?.toString())
            val isAlpha = parsedMode == LudoMode.ALPHA
            val parsedSubtype = if (isAlpha) LudoAlphaSubtype.fromWireOrDefault(raw["alphaSubtype"]?.toString()) else null
            return LudoRulesConfig(
                diceMode = DiceMode.fromWire(raw["diceMode"]?.toString()),
                tokensPerPlayer = if (rawTokens <= 2) 2 else 4,
                exitOnOneOrSix = boolOf("exitOnOneOrSix", false),
                bonusOnCapture = boolOf("bonusOnCapture", true),
                bonusOnHome = boolOf("bonusOnHome", true),
                tripleSixRule = TripleSixRule.fromWire(raw["tripleSixRule"]?.toString()),
                safeBlocks = SafeBlockMode.fromWire(raw["safeBlocks"]?.toString()),
                finishMode = FinishMode.fromWire(raw["finishMode"]?.toString()),
                teamMode2v2 = if (isAlpha) boolOf("teamMode2v2", false) else false,
                colorblindShapes = boolOf("colorblindShapes", false),
                mode = parsedMode,
                alphaSubtype = parsedSubtype,
                ruleset = if (isAlpha) ArenaRuleset.DYNAMIC_ARENA else ArenaRuleset.PURE_CLASSIC,
                instantStarterPiece = if (isAlpha) boolOf("instantStarterPiece", true) else false,
                // Legacy keys (`hotTilesEnabled`, `hotTiles`, `hotTileIndices`, `fairness`, `diceFairness`, `twinsEnabled`) ignored safely
                hotTilesEnabled = false,
                bountyCutEnabled = if (isAlpha) boolOf("bountyCutEnabled", true) else false,
                momentumCardsEnabled = if (isAlpha) boolOf("momentumCardsEnabled", true) else false,
                autoMoveSingleLegal = boolOf("autoMoveSingleLegal", false)
            )
        }
    }
}

/** Switches this config cleanly to Alpha Ludo -> Dynamic Arena defaults while keeping room/accessibility options. */
fun LudoRulesConfig.dynamicArenaDefault(): LudoRulesConfig = copy(
    mode = LudoMode.ALPHA,
    alphaSubtype = LudoAlphaSubtype.DYNAMIC_ARENA,
    ruleset = ArenaRuleset.DYNAMIC_ARENA,
    instantStarterPiece = true,
    hotTilesEnabled = false,
    bountyCutEnabled = true,
    momentumCardsEnabled = true,
    autoMoveSingleLegal = true
)

/** Switches this config cleanly to Classical Ludo while clearing all Alpha twists & subtype. */
fun LudoRulesConfig.pureClassic(): LudoRulesConfig = copy(
    mode = LudoMode.CLASSICAL,
    alphaSubtype = null,
    ruleset = ArenaRuleset.PURE_CLASSIC,
    teamMode2v2 = false,
    instantStarterPiece = false,
    hotTilesEnabled = false,
    bountyCutEnabled = false,
    momentumCardsEnabled = false
)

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
