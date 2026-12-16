package com.example.strikepitch

import androidx.compose.runtime.Immutable

enum class StrikePitchMode(
    val wire: String,
    val label: String,
    val subtitle: String
) {
    SOLO_AI("1p", "1P vs AI", "Climb the table"),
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

enum class StrikePitchStadium(
    val wire: String,
    val label: String,
    val tagline: String,
    val accentHex: Long,
    val turfHex: Long
) {
    CHAMPIONS("champions", "Champions Night", "Emerald turf · Floodlit", 0xFF4ADE80, 0xFF0A2E1A),
    NEON("neon", "Neon Arena", "Cyber futsal · LED glow", 0xFF38BDF8, 0xFF0A1628),
    STREET("street", "Street Futsal", "Warm floodlights · Concrete", 0xFFFB923C, 0xFF231710);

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
    BAYERN("bay", "Bayern Munich", "BAY", 0xFFDC2626, 0xFF1D4ED8);

    companion object {
        fun fromCode(raw: String?, fallback: StrikePitchClub = REAL_MADRID): StrikePitchClub =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: fallback
    }
}

@Immutable
data class StrikePitchLaunchConfig(
    val mode: StrikePitchMode = StrikePitchMode.SOLO_AI,
    val difficulty: StrikePitchDifficulty = StrikePitchDifficulty.PRO,
    val stadium: StrikePitchStadium = StrikePitchStadium.CHAMPIONS,
    val p1Club: StrikePitchClub = StrikePitchClub.REAL_MADRID,
    val p2Club: StrikePitchClub = StrikePitchClub.BARCELONA,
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
    val initial: String = "P"
) {
    val bestName: String
        get() = displayName.ifBlank { username.ifBlank { "Player" } }

    val club: StrikePitchClub
        get() = StrikePitchClub.fromCode(
            clubCode,
            if (seatIndex == 0) StrikePitchClub.REAL_MADRID else StrikePitchClub.BARCELONA
        )
}

@Immutable
data class StrikePitchRoomMeta(
    val roomCode: String = "",
    val hostUid: String = "",
    val status: String = StrikePitchRoomStatus.WAITING.wire,
    val stadium: String = StrikePitchStadium.CHAMPIONS.wire,
    val p1Club: String = StrikePitchClub.REAL_MADRID.code,
    val p2Club: String = StrikePitchClub.BARCELONA.code,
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
data class StrikePitchGuestInput(
    val x: Double = 360.0,
    val y: Double = 260.0,
    val active: Boolean = false,
    val seq: Int = 0
)

@Immutable
data class StrikePitchRoom(
    val meta: StrikePitchRoomMeta = StrikePitchRoomMeta(),
    val players: Map<String, StrikePitchPlayer> = emptyMap(),
    val connected: Map<String, Boolean> = emptyMap(),
    val chat: List<StrikePitchChatMessage> = emptyList(),
    val matchSeq: Int = 1,
    val rematchNonce: Long = 0L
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
    val errorMessage: String? = null
)
