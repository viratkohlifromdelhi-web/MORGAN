package com.example.strikepitch

import androidx.compose.runtime.Immutable

enum class StrikePitchMode(
    val wire: String,
    val label: String,
    val subtitle: String
) {
    SOLO_AI("1p", "1P vs AI", "Climb the table"),
    LOCAL_2P("local2p", "2P Local", "Same phone · split screen"),
    TWO_PLAYER("2p", "2P Online", "Two phones · live room")
}

enum class StrikePitchOnlineRole(val wire: String) {
    NONE("none"),
    HOST("host"),
    GUEST("guest")
}

enum class StrikePitchRoomStatus(val wire: String) {
    WAITING("waiting"),
    PLAYING("playing"),
    FINISHED("finished"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): StrikePitchRoomStatus = when (raw?.trim()?.lowercase()) {
            "playing" -> PLAYING
            "finished" -> FINISHED
            "closed" -> CLOSED
            else -> WAITING
        }
    }
}

enum class StrikePitchDifficulty(
    val wire: String,
    val label: String
) {
    ROOKIE("rookie", "Rookie"),
    SEMI_PRO("semi", "Semi-Pro"),
    PRO("pro", "Pro"),
    WORLD_CLASS("world", "World Class")
}

enum class StrikePitchMatchFormat(
    val wire: String,
    val label: String,
    val shortBadge: String,
    val targetGoals: Int,
    val durationSec: Int
) {
    FIRST_TO_3("ft3", "First to 3", "FT3", targetGoals = 3, durationSec = 0),
    FIRST_TO_5("ft5", "First to 5", "FT5", targetGoals = 5, durationSec = 0),
    FIRST_TO_7("ft7", "First to 7", "FT7", targetGoals = 7, durationSec = 0),
    TIMED_90S("90s", "90s + Golden Goal", "90s", targetGoals = 0, durationSec = 90);

    companion object {
        fun fromWire(raw: String?): StrikePitchMatchFormat =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: FIRST_TO_5
    }
}

enum class StrikePitchStadium(
    val wire: String,
    val label: String,
    val tagline: String,
    val accentHex: Long,
    val turfHex: Long,
    val turfAltHex: Long,
    val gimmickHint: String
) {
    CHAMPIONS(
        wire = "champions",
        label = "Champions Night",
        tagline = "Emerald turf · Floodlit",
        accentHex = 0xFF4ADE80,
        turfHex = 0xFF0A2E1A,
        turfAltHex = 0xFF0E3921,
        gimmickHint = "Classic curved corners"
    ),
    NEON(
        wire = "neon",
        label = "Neon Arena",
        tagline = "Cyber futsal · LED glow",
        accentHex = 0xFF38BDF8,
        turfHex = 0xFF081427,
        turfAltHex = 0xFF0C1D36,
        gimmickHint = "Turbo wall caroms + angled bumpers"
    ),
    STREET(
        wire = "street",
        label = "Street Futsal",
        tagline = "Concrete cage · Rebounders",
        accentHex = 0xFFFB923C,
        turfHex = 0xFF231710,
        turfAltHex = 0xFF2B1C14,
        gimmickHint = "Midfield wing posts"
    );

    companion object {
        fun fromWire(raw: String?): StrikePitchStadium =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: CHAMPIONS
    }
}

enum class StrikePitchClub(
    val code: String,
    val displayName: String,
    val tag: String,
    val primaryHex: Long,
    val secondaryHex: Long
) {
    REAL_MADRID("rma", "Real Madrid", "RMA", 0xFFF8FAFC, 0xFFF5C451),
    BARCELONA("fcb", "FC Barcelona", "FCB", 0xFF1D4ED8, 0xFFDC2626),
    MAN_CITY("mci", "Man City", "MCI", 0xFF60C8FF, 0xFF1E3A8A),
    ARSENAL("ars", "Arsenal", "ARS", 0xFFEF4444, 0xFFF8FAFC),
    BAYERN("bay", "Bayern Munich", "BAY", 0xFFDC2626, 0xFF1D4ED8),
    CUSTOM("cus", "Custom Kit", "FC", 0xFF10B981, 0xFFF59E0B);

    companion object {
        val standardClubs: List<StrikePitchClub>
            get() = listOf(REAL_MADRID, BARCELONA, MAN_CITY, ARSENAL, BAYERN)

        fun fromCode(raw: String?, fallback: StrikePitchClub = REAL_MADRID): StrikePitchClub =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: fallback
    }
}

@Immutable
data class StrikePitchKitStyle(
    val code: String = StrikePitchClub.REAL_MADRID.code,
    val displayName: String = StrikePitchClub.REAL_MADRID.displayName,
    val tag: String = StrikePitchClub.REAL_MADRID.tag,
    val primaryHex: Long = StrikePitchClub.REAL_MADRID.primaryHex,
    val secondaryHex: Long = StrikePitchClub.REAL_MADRID.secondaryHex
) {
    companion object {
        fun fromClub(
            club: StrikePitchClub,
            customTag: String = "MRG",
            customPrimaryHex: Long = 0xFF10B981,
            customSecondaryHex: Long = 0xFFF59E0B
        ): StrikePitchKitStyle = if (club == StrikePitchClub.CUSTOM) {
            val cleanTag = customTag.trim().uppercase().filter { it.isLetterOrDigit() }.take(3).ifBlank { "FC" }
            StrikePitchKitStyle(
                code = StrikePitchClub.CUSTOM.code,
                displayName = "Custom ($cleanTag)",
                tag = cleanTag,
                primaryHex = customPrimaryHex,
                secondaryHex = customSecondaryHex
            )
        } else {
            StrikePitchKitStyle(
                code = club.code,
                displayName = club.displayName,
                tag = club.tag,
                primaryHex = club.primaryHex,
                secondaryHex = club.secondaryHex
            )
        }
    }
}

val STRIKE_CUSTOM_KIT_PALETTES: List<Pair<Long, Long>> = listOf(
    0xFF10B981L to 0xFFFEF08AL, // Morgan Emerald & Gold
    0xFFE86A33L to 0xFFFDF8F2L, // Terracotta & Cream
    0xFF8B5CF6L to 0xFF38BDF8L, // Royal Violet & Cyan
    0xFFF43F5EL to 0xFF18181BL, // Crimson & Obsidian
    0xFFF59E0BL to 0xFF1E293BL, // Amber Gold & Slate
    0xFF14B8A6L to 0xFFF472B6L  // Electric Teal & Pink
)

val STRIKE_QUICK_EMOJIS = listOf("⚽", "🔥", "🧤", "⚡", "😂", "👏")
val STRIKE_QUICK_BANTER = listOf(
    "What a save! 🧤",
    "Top bins! 🎯",
    "Too fast! ⚡",
    "Rematch! 🔁",
    "GG! 🤝"
)

enum class StrikePitchPowerUpType(
    val wire: String,
    val label: String,
    val shortCode: String,
    val accentHex: Long
) {
    GIANT_STRIKER("giant", "Giant Striker", "BIG", 0xFFF59E0B),
    ICE_FREEZE("ice", "Freeze Rival", "ICE", 0xFF38BDF8),
    GOAL_BARRIER("wall", "Goal Wall", "WALL", 0xFF4ADE80),
    POWER_SHOT("bolt", "Turbo Shot", "2X", 0xFFF43F5E);

    companion object {
        fun fromWire(raw: String?): StrikePitchPowerUpType =
            entries.firstOrNull { it.wire.equals(raw?.trim(), ignoreCase = true) } ?: GIANT_STRIKER
    }
}

@Immutable
data class StrikePitchLaunchConfig(
    val mode: StrikePitchMode = StrikePitchMode.SOLO_AI,
    val difficulty: StrikePitchDifficulty = StrikePitchDifficulty.PRO,
    val matchFormat: StrikePitchMatchFormat = StrikePitchMatchFormat.FIRST_TO_5,
    val stadium: StrikePitchStadium = StrikePitchStadium.CHAMPIONS,
    val p1Club: StrikePitchClub = StrikePitchClub.REAL_MADRID,
    val p2Club: StrikePitchClub = StrikePitchClub.BARCELONA,
    val p1Kit: StrikePitchKitStyle = StrikePitchKitStyle.fromClub(StrikePitchClub.REAL_MADRID),
    val p2Kit: StrikePitchKitStyle = StrikePitchKitStyle.fromClub(StrikePitchClub.BARCELONA),
    val powerUpsEnabled: Boolean = true,
    val autoStart: Boolean = true,
    val onlineRole: StrikePitchOnlineRole = StrikePitchOnlineRole.NONE,
    val roomCode: String = ""
)

@Immutable
data class StrikePitchPlayer(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val seatIndex: Int = 0,
    val clubCode: String = StrikePitchClub.REAL_MADRID.code,
    val customTag: String = "",
    val primaryHex: Long = 0L,
    val secondaryHex: Long = 0L,
    val initial: String = "P"
) {
    val bestName: String
        get() = displayName.ifBlank { username.ifBlank { "Player" } }

    val club: StrikePitchClub
        get() = StrikePitchClub.fromCode(
            clubCode,
            if (seatIndex == 0) StrikePitchClub.REAL_MADRID else StrikePitchClub.BARCELONA
        )

    val kitStyle: StrikePitchKitStyle
        get() = if (club == StrikePitchClub.CUSTOM && primaryHex != 0L && secondaryHex != 0L) {
            StrikePitchKitStyle.fromClub(
                club = StrikePitchClub.CUSTOM,
                customTag = customTag.ifBlank { initial },
                customPrimaryHex = primaryHex,
                customSecondaryHex = secondaryHex
            )
        } else {
            StrikePitchKitStyle.fromClub(club)
        }
}

@Immutable
data class StrikePitchRoomMeta(
    val roomCode: String = "",
    val hostUid: String = "",
    val status: String = StrikePitchRoomStatus.WAITING.wire,
    val stadium: String = StrikePitchStadium.CHAMPIONS.wire,
    val matchFormat: String = StrikePitchMatchFormat.FIRST_TO_5.wire,
    val p1Club: String = StrikePitchClub.REAL_MADRID.code,
    val p2Club: String = StrikePitchClub.BARCELONA.code,
    val p1CustomTag: String = "",
    val p1PrimaryHex: Long = 0L,
    val p1SecondaryHex: Long = 0L,
    val p2CustomTag: String = "",
    val p2PrimaryHex: Long = 0L,
    val p2SecondaryHex: Long = 0L,
    val powerUps: Boolean = true,
    val maxPlayers: Int = 2,
    val createdAt: Long = 0L,
    val lastActivityAt: Long = 0L,
    val closedReason: String = ""
) {
    val statusEnum: StrikePitchRoomStatus
        get() = StrikePitchRoomStatus.fromWire(status)

    val stadiumEnum: StrikePitchStadium
        get() = StrikePitchStadium.fromWire(stadium)

    val matchFormatEnum: StrikePitchMatchFormat
        get() = StrikePitchMatchFormat.fromWire(matchFormat)

    val p1KitStyle: StrikePitchKitStyle
        get() {
            val club = StrikePitchClub.fromCode(p1Club, StrikePitchClub.REAL_MADRID)
            return if (club == StrikePitchClub.CUSTOM && p1PrimaryHex != 0L && p1SecondaryHex != 0L) {
                StrikePitchKitStyle.fromClub(club, p1CustomTag, p1PrimaryHex, p1SecondaryHex)
            } else {
                StrikePitchKitStyle.fromClub(club)
            }
        }

    val p2KitStyle: StrikePitchKitStyle
        get() {
            val club = StrikePitchClub.fromCode(p2Club, StrikePitchClub.BARCELONA)
            return if (club == StrikePitchClub.CUSTOM && p2PrimaryHex != 0L && p2SecondaryHex != 0L) {
                StrikePitchKitStyle.fromClub(club, p2CustomTag, p2PrimaryHex, p2SecondaryHex)
            } else {
                StrikePitchKitStyle.fromClub(club)
            }
        }
}

@Immutable
data class StrikePitchChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val stickerId: String = "",
    val isSystem: Boolean = false,
    val timestamp: Long = 0L
)

@Immutable
data class StrikePitchReaction(
    val uid: String = "",
    val emoji: String = "",
    val timestamp: Long = 0L
)

@Immutable
data class StrikePitchGuestInput(
    val x: Float = 180f,
    val y: Float = 100f,
    val active: Boolean = false,
    val dashNonce: Int = 0,
    val seq: Int = 0,
    val sentAtMs: Long = 0L
)

@Immutable
data class StrikePitchMatchResult(
    val winnerUid: String = "",
    val p1Score: Int = 0,
    val p2Score: Int = 0,
    val p1Shots: Int = 0,
    val p2Shots: Int = 0,
    val p1Saves: Int = 0,
    val p2Saves: Int = 0,
    val finishReason: String = "",
    val rematchReady: Map<String, Boolean> = emptyMap()
)

@Immutable
data class StrikePitchRoom(
    val meta: StrikePitchRoomMeta = StrikePitchRoomMeta(),
    val players: Map<String, StrikePitchPlayer> = emptyMap(),
    val connected: Map<String, Boolean> = emptyMap(),
    val chat: List<StrikePitchChatMessage> = emptyList(),
    val reactions: Map<String, StrikePitchReaction> = emptyMap(),
    val matchSeq: Int = 1,
    val rematchNonce: Long = 0L,
    val result: StrikePitchMatchResult = StrikePitchMatchResult()
) {
    val orderedPlayers: List<StrikePitchPlayer>
        get() = players.values.sortedWith(compareBy({ it.seatIndex }, { it.uid }))
}

@Immutable
data class StrikePitchLobbyUiState(
    val joinCodeInput: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@Immutable
data class StrikePitchOnlineUiState(
    val activeRoomCode: String? = null,
    val room: StrikePitchRoom? = null,
    val isConnected: Boolean = true,
    val isBusy: Boolean = false,
    val pingMs: Int? = null,
    val errorMessage: String? = null
)
