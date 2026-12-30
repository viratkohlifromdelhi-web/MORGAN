package com.example.data

import android.os.Build
import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.BuildConfig
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MessageType(val wireValue: String) {
    TEXT("text"),
    IMAGE("image"),
    VIDEO("video"),
    AUDIO("audio"),
    FILE("file"),
    POLL("poll"),
    GIF("gif"),
    SYSTEM("system"),
    TD_LEADERBOARD("td_leaderboard"),
    GAME_INVITE("game_invite"),
    VIDEO_NOTE("video_note"),
    CALL_EVENT("call_event"),
    VAULT_RECORDING("vault_recording");

    companion object {
        fun fromWire(raw: String?): MessageType =
            entries.firstOrNull { it.wireValue == raw } ?: TEXT
    }
}

enum class MessageDeliveryStatus {
    SENDING,
    SENT,
    DELIVERED,
    SEEN,
    FAILED
}

@Keep
@IgnoreExtraProperties
@Immutable
data class LudoProfileStats(
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val totalCuts: Int = 0,
    val currentWinStreak: Int = 0,
    val bestWinStreak: Int = 0,
    val lastRecordedMatchId: String = ""
) {
    @get:Exclude
    val winPercent: Int
        get() = if (gamesPlayed <= 0) 0 else ((gamesWon * 100f) / gamesPlayed.toFloat()).toInt().coerceIn(0, 100)
}

@Keep
@IgnoreExtraProperties
@Immutable
data class ChessMatchSummary(
    val matchId: String = "",
    val opponentUid: String = "",
    val opponentName: String = "",
    val result: String = "DRAW", // "WIN", "LOSS", "DRAW"
    val reason: String = "",
    val mySide: String = "WHITE",
    val timeControl: String = "5 min",
    val accuracyPercent: Int = 0,
    val opponentAccuracyPercent: Int = 0,
    val brilliantMoves: Int = 0,
    val greatMoves: Int = 0,
    val bestMoves: Int = 0,
    val goodMoves: Int = 0,
    val inaccuracies: Int = 0,
    val mistakes: Int = 0,
    val misses: Int = 0,
    val blunders: Int = 0,
    val avgCentipawnLoss: Int = 0,
    val openingEco: String = "",
    val openingName: String = "",
    val analysisSource: String = "",
    val ratingDeviationAfter: Double = 350.0,
    val eloDelta: Int = 0,
    val eloAfter: Int = 1000,
    val moveCount: Int = 0,
    val movesSan: List<String> = emptyList(),
    val evalCurveWhiteWinPct: List<Int> = emptyList(),
    val playedAtMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
@Immutable
data class ChessProfileStats(
    val eloRating: Int = 1000,
    val ratingDeviation: Double = 350.0,
    val ratingVolatility: Double = 0.06,
    val peakElo: Int = 1000,
    val gamesPlayed: Int = 0,
    val wins: Int = 0,
    val draws: Int = 0,
    val losses: Int = 0,
    val avgAccuracyPercent: Int = 0,
    val totalAccuracySum: Int = 0,
    val avgCentipawnLoss: Int = 0,
    val brilliantMoves: Int = 0,
    val greatMoves: Int = 0,
    val bestMoves: Int = 0,
    val inaccuracies: Int = 0,
    val mistakes: Int = 0,
    val misses: Int = 0,
    val blunders: Int = 0,
    val lastRecordedMatchId: String = "",
    val recentMatches: List<ChessMatchSummary> = emptyList()
) {
    @get:Exclude
    val winPercent: Int
        get() = if (gamesPlayed <= 0) 0 else ((wins * 100f) / gamesPlayed.toFloat()).toInt().coerceIn(0, 100)

    @get:Exclude
    val isProvisional: Boolean
        get() = gamesPlayed < 5 || ratingDeviation >= 110.0
}

@Keep
@IgnoreExtraProperties
@Immutable
data class StrikePitchMatchSummary(
    val matchId: String = "",
    val opponentName: String = "",
    val result: String = "WIN", // "WIN", "LOSS"
    val myScore: Int = 0,
    val opponentScore: Int = 0,
    val shots: Int = 0,
    val saves: Int = 0,
    val stadium: String = "",
    val formatBadge: String = "FT5",
    val isOnline: Boolean = false,
    val playedAtMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
@Immutable
data class StrikePitchProfileStats(
    val gamesPlayed: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val goalsScored: Int = 0,
    val goalsConceded: Int = 0,
    val totalShots: Int = 0,
    val totalSaves: Int = 0,
    val currentWinStreak: Int = 0,
    val bestWinStreak: Int = 0,
    val lastRecordedMatchId: String = "",
    val recentMatches: List<StrikePitchMatchSummary> = emptyList()
) {
    @get:Exclude
    val winPercent: Int
        get() = if (gamesPlayed <= 0) 0 else ((wins * 100f) / gamesPlayed.toFloat()).toInt().coerceIn(0, 100)
}

@Immutable
@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val authEmail: String = "",
    val contactEmail: String = "",
    val phoneNumber: String = "",
    val phone: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val accountSetupCompleted: Boolean = false,
    val profileCompleted: Boolean = false,
    val photoURL: String = "",
    val bio: String = "",
    val statusMessage: String = "",
    val city: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationUpdatedAt: Long? = null,
    val shareLocationConsent: Boolean = false,
    val interests: List<String> = emptyList(),
    val searchKeywords: List<String> = emptyList(),
    val theme: String = "DOOMSDAY",
    @ServerTimestamp val lastSeen: Timestamp? = null,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    val lastScreen: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val totalChats: Int = 0,
    val totalChatsStarted: Int = 0,
    val totalLogins: Int = 0,
    val totalMessagesSent: Int = 0,
    val totalMediaUploaded: Int = 0,
    val ludoMatchesPlayed: Int = 0,
    val ludoWins: Int = 0,
    val ludoStats: LudoProfileStats = LudoProfileStats(),
    val chessStats: ChessProfileStats = ChessProfileStats(),
    val strikePitchStats: StrikePitchProfileStats = StrikePitchProfileStats(),
    val role: String = "",
    @get:PropertyName("isAdmin")
    @PropertyName("isAdmin")
    val isAdmin: Boolean = false,
    @get:PropertyName("isSuperAdmin")
    @PropertyName("isSuperAdmin")
    val isSuperAdmin: Boolean = false,
    val hiddenFromWorld: Boolean = false,
    val showInWorld: Boolean = true,
    val hasPasswordLinked: Boolean = false,
    val fcmToken: String = "",
    val fcmTokens: List<String> = emptyList(),
    val blockedUids: List<String> = emptyList(),
    val blockedBy: List<String> = emptyList(),
    val followersCount: Int = 0,
    val followingCount: Int = 0
) {
    @get:Exclude
    val isVisibleInWorld: Boolean
        get() = showInWorld && !hiddenFromWorld

    @get:Exclude
    val handleLabel: String
        get() = when {
            username.isNotBlank() -> "@$username"
            email.isNotBlank() -> "@${email.substringBefore("@")}"
            else -> "@morgan"
        }

    @get:Exclude
    val effectiveLudoStats: LudoProfileStats
        get() = ludoStats.copy(
            gamesPlayed = maxOf(ludoStats.gamesPlayed, ludoMatchesPlayed),
            gamesWon = maxOf(ludoStats.gamesWon, ludoWins)
        )

    @get:Exclude
    val effectiveChessStats: ChessProfileStats
        get() = if (chessStats.eloRating <= 0) chessStats.copy(eloRating = 1000) else chessStats

    @get:Exclude
    val effectiveStrikePitchStats: StrikePitchProfileStats
        get() = strikePitchStats

    @get:Exclude
    val totalMatchesPlayed: Int
        get() = effectiveLudoStats.gamesPlayed + effectiveChessStats.gamesPlayed + effectiveStrikePitchStats.gamesPlayed

    @get:Exclude
    val effectiveContactEmail: String
        get() = contactEmail.trim().ifBlank {
            email.trim().takeUnless { it.endsWith("@chatapp.local", ignoreCase = true) }.orEmpty()
        }

    @get:Exclude
    val effectivePhone: String
        get() = phone.trim().ifBlank { phoneNumber.trim() }
}

/**
 * Client-side profile completion & format validator (format-only: zero OTP, zero verification emails).
 * A user profile is complete when displayName (min 2 chars) and username (min 3 lowercase handle)
 * are valid. Email and phone are strictly optional and validated ONLY if non-blank.
 */
object ProfileCompletionValidator {
    private val INDIAN_PHONE_FULL_REGEX = Regex("^\\+91\\d{10}$")
    private val TEN_DIGITS_REGEX = Regex("^\\d{10}$")

    fun isValidDisplayName(raw: String): Boolean = raw.trim().length >= 2

    fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase(Locale.US)

    fun isValidUsername(raw: String): Boolean {
        val clean = normalizeUsername(raw)
        return clean.length >= 3 && ChatSchemaConstants.USERNAME_REGEX.matches(clean)
    }

    fun isSyntheticLocalEmail(raw: String): Boolean =
        raw.trim().endsWith("@chatapp.local", ignoreCase = true)

    fun isValidEmail(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || isSyntheticLocalEmail(trimmed)) return false
        return android.util.Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()
    }

    fun isOptionalEmailValid(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isEmpty() || isValidEmail(trimmed)
    }

    /**
     * Extracts up to 10 Indian mobile digits from any stored phone format (`+919876543210`, `919876543210`, `9876543210`).
     */
    fun extractTenDigits(raw: String): String {
        val trimmed = raw.trim()
        val strippedPrefix = when {
            trimmed.startsWith("+91") -> trimmed.removePrefix("+91")
            else -> trimmed
        }
        val digitsOnly = strippedPrefix.filter { it.isDigit() }
        return when {
            digitsOnly.length == 12 && digitsOnly.startsWith("91") -> digitsOnly.drop(2)
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> digitsOnly.drop(1)
            else -> digitsOnly.take(10)
        }
    }

    fun isValidTenDigitNumber(digits: String): Boolean = TEN_DIGITS_REGEX.matches(digits)

    fun isOptionalTenDigitNumberValid(digits: String): Boolean {
        val trimmed = digits.trim()
        return trimmed.isEmpty() || isValidTenDigitNumber(trimmed)
    }

    fun formatIndianPhone(tenDigits: String): String {
        val cleaned = tenDigits.filter { it.isDigit() }.take(10)
        return if (cleaned.isEmpty()) "" else "+91$cleaned"
    }

    fun isValidIndianPhone(raw: String): Boolean = INDIAN_PHONE_FULL_REGEX.matches(raw.trim())

    fun isOptionalIndianPhoneValid(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isEmpty() || isValidIndianPhone(trimmed)
    }

    fun resolveEmail(
        profile: UserProfile?,
        privateDetails: UserPrivateDetails?,
        firebaseAuthEmail: String? = null
    ): String {
        val candidates = listOf(
            profile?.contactEmail.orEmpty(),
            privateDetails?.gmail.orEmpty(),
            profile?.email.orEmpty(),
            firebaseAuthEmail.orEmpty()
        )
        return candidates
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !isSyntheticLocalEmail(it) }
            .orEmpty()
    }

    fun resolvePhone(
        profile: UserProfile?,
        privateDetails: UserPrivateDetails?
    ): String {
        val candidates = listOf(
            profile?.phone.orEmpty(),
            profile?.phoneNumber.orEmpty(),
            privateDetails?.phoneNumber.orEmpty()
        )
        return candidates.map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    fun isProfileComplete(
        profile: UserProfile?,
        privateDetails: UserPrivateDetails? = null
    ): Boolean {
        if (profile == null) return false
        val name = profile.displayName.trim()
        val username = profile.username.trim().ifBlank { privateDetails?.username.orEmpty().trim() }
        val hasValidIdentity = isValidDisplayName(name) && isValidUsername(username)
        return hasValidIdentity || (
            (profile.profileCompleted || profile.accountSetupCompleted) &&
                name.isNotBlank() &&
                username.isNotBlank()
        )
    }
}

@Immutable
@Keep
@IgnoreExtraProperties
data class UserPrivateDetails(
    val username: String = "",
    val phoneNumber: String = "",
    val gmail: String = "",
    val emailVerified: Boolean = false,
    val dateOfBirth: String = "",
    val gender: String = "",
    val city: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationUpdatedAt: Long? = null,
    val deviceManufacturer: String = "",
    val deviceModel: String = "",
    val deviceBrand: String = "",
    val androidVersion: String = "",
    val sdkInt: Int = 0,
    val locale: String = "",
    val timeZone: String = "",
    val appVersion: String = "",
    val loginCount: Int = 0,
    val lastLoginAt: Timestamp? = null,
    val accountCreatedAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Immutable
@Keep
@IgnoreExtraProperties
data class UserLocationEntry(
    @DocumentId val id: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val city: String = "",
    val source: String = "foreground",
    val recordedAtMs: Long = 0L,
    val recordedAt: Timestamp? = null
)

@Immutable
@Keep
@IgnoreExtraProperties
data class UserSessionLog(
    @DocumentId val id: String = "",
    val loggedInAt: Timestamp? = null,
    val deviceModel: String = "",
    val androidVersion: String = "",
    val timeZone: String = "",
    val locale: String = "",
    val loginMethod: String = "userid"
)

data class DeviceMetadata(
    val deviceManufacturer: String,
    val deviceModel: String,
    val deviceBrand: String,
    val androidVersion: String,
    val sdkInt: Int,
    val locale: String,
    val timeZone: String,
    val appVersion: String
)

object DeviceMetadataCollector {
    fun collect(): DeviceMetadata {
        return DeviceMetadata(
            deviceManufacturer = Build.MANUFACTURER.orEmpty().take(80),
            deviceModel = Build.MODEL.orEmpty().take(80),
            deviceBrand = Build.BRAND.orEmpty().take(80),
            androidVersion = Build.VERSION.RELEASE.orEmpty().take(40),
            sdkInt = Build.VERSION.SDK_INT.coerceIn(0, 100),
            locale = Locale.getDefault().toLanguageTag().take(40),
            timeZone = TimeZone.getDefault().id.take(80),
            appVersion = BuildConfig.VERSION_NAME.take(40)
        )
    }
}

@Immutable
@Keep
@IgnoreExtraProperties
data class ParticipantSummary(
    val displayName: String = "",
    val photoURL: String = "",
    val username: String = ""
)

@Immutable
@Keep
@IgnoreExtraProperties
data class ChatRoom(
    @DocumentId val id: String = "",
    @get:PropertyName("isGroup")
    @PropertyName("isGroup")
    val isGroup: Boolean = false,
    val groupName: String? = null,
    val groupDescription: String = "",
    val groupIconUrl: String = "",
    val createdBy: String = "",
    val adminIds: List<String> = emptyList(),
    val onlyAdminsCanSend: Boolean = false,
    val onlyAdminsCanEditInfo: Boolean = false,
    val onlyAdminsCanAddMembers: Boolean = false,
    val participantIds: List<String> = emptyList(),
    val participantInfo: Map<String, ParticipantSummary> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageStatus: String = "sent",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val pinnedMessageId: String? = null,
    val pinnedMessageText: String? = null,
    val pinnedMessageSender: String? = null,
    val lastReadAt: Map<String, Timestamp> = emptyMap(),
    val lastDeliveredAt: Map<String, Timestamp> = emptyMap(),
    val unreadCount: Map<String, Int> = emptyMap(),
    val deliveryCursors: Map<String, Long> = emptyMap(),
    val readCursors: Map<String, Long> = emptyMap(),
    val mutedBy: List<String> = emptyList(),
    val clearedAtBy: Map<String, Long> = emptyMap(),
    val deletedForEveryone: Boolean = false,
    @get:Exclude val lastMessageTimestampMs: Long = 0L,
    @get:Exclude val updatedAtMs: Long = 0L
) {
    val effectiveSortTimestampMs: Long
        get() = maxOf(
            lastMessageTimestampMs,
            lastMessageAt?.toDate()?.time ?: 0L,
            updatedAtMs,
            createdAt?.toDate()?.time ?: 0L
        )

    val isDemoChat: Boolean
        get() = participantIds.contains(ChatSchemaConstants.DEMO_ARIA_UID)

    fun readTimestampMsFor(uid: String): Long =
        maxOf(readCursors[uid] ?: 0L, lastReadAt[uid]?.toDate()?.time ?: 0L)

    fun deliveredTimestampMsFor(uid: String): Long = maxOf(
        deliveryCursors[uid] ?: 0L,
        lastDeliveredAt[uid]?.toDate()?.time ?: 0L,
        readTimestampMsFor(uid)
    )

    fun unreadCountFor(uid: String): Int {
        if (uid.isBlank() || lastMessageSenderId == uid) return 0
        val latestIncomingTs = maxOf(lastMessageTimestampMs, lastMessageAt?.toDate()?.time ?: 0L)
        if (latestIncomingTs > 0L && readTimestampMsFor(uid) >= latestIncomingTs) return 0
        return (unreadCount[uid] ?: 0).coerceAtLeast(0)
    }

    fun isGroupAdmin(uid: String): Boolean =
        isGroup && uid.isNotBlank() && (uid in adminIds || (createdBy.isNotBlank() && uid == createdBy))

    fun isCreator(uid: String): Boolean =
        isGroup && uid.isNotBlank() && createdBy.isNotBlank() && uid == createdBy

    fun isMutedBy(uid: String): Boolean = uid.isNotBlank() && uid in mutedBy

    fun canSendMessages(uid: String, isSuperAdmin: Boolean = false): Boolean {
        if (!isGroup) return true
        if (!onlyAdminsCanSend) return true
        return isGroupAdmin(uid) || isSuperAdmin
    }

    fun canEditGroupInfo(uid: String, isSuperAdmin: Boolean = false): Boolean {
        if (!isGroup) return false
        if (!onlyAdminsCanEditInfo) return true
        return isGroupAdmin(uid) || isSuperAdmin
    }

    fun canAddMembers(uid: String, isSuperAdmin: Boolean = false): Boolean {
        if (!isGroup) return false
        if (!onlyAdminsCanAddMembers) return true
        return isGroupAdmin(uid) || isSuperAdmin
    }

    fun canPinMessages(uid: String, isSuperAdmin: Boolean = false): Boolean {
        if (!isGroup) return true
        if (!onlyAdminsCanEditInfo) return true
        return isGroupAdmin(uid) || isSuperAdmin
    }

    /**
     * Strict 3-step receipt resolution for outgoing messages:
     * - NEVER counts currentUserId (sender) as delivered or seen.
     * - Supports both per-message `readBy` / `deliveredTo` maps and room-level cursors/timestamps.
     * - SEEN: all other participants have read the message.
     * - DELIVERED: all other participants have received the message.
     * - SENT: otherwise (including while server timestamp is still pending).
     */
    fun receiptStatusFor(
        currentUserId: String,
        messageTimestampMs: Long,
        isSendingLocal: Boolean = false,
        isFailedLocal: Boolean = false,
        messageDeliveredTo: Map<String, Long> = emptyMap(),
        messageReadBy: Map<String, Long> = emptyMap(),
        messageStatus: String = "",
        messageDeliveredAt: Long? = null,
        messageReadAt: Long? = null,
        useRoomLastStatusFallback: Boolean = false
    ): MessageDeliveryStatus {
        if (isFailedLocal) return MessageDeliveryStatus.FAILED
        if (isSendingLocal) return MessageDeliveryStatus.SENDING
        val otherUids = participantIds.filter { it.isNotBlank() && it != currentUserId }
        if (otherUids.isEmpty()) return MessageDeliveryStatus.SENT

        val effectiveMsgTs = if (messageTimestampMs > 0L) {
            messageTimestampMs
        } else if (useRoomLastStatusFallback) {
            maxOf(lastMessageTimestampMs, lastMessageAt?.toDate()?.time ?: 0L)
        } else {
            0L
        }

        val effectiveStatus = messageStatus.ifBlank {
            if (useRoomLastStatusFallback) lastMessageStatus else ""
        }

        if (!isGroup) {
            val otherUid = otherUids.firstOrNull()
            val directRead = otherUid != null && (messageReadBy[otherUid] ?: 0L) > 0L
            val cursorRead = otherUid != null && effectiveMsgTs > 0L &&
                readTimestampMsFor(otherUid) >= effectiveMsgTs
            if (directRead || cursorRead || effectiveStatus.equals("read", ignoreCase = true) || (messageReadAt ?: 0L) > 0L) {
                return MessageDeliveryStatus.SEEN
            }
            val directDel = otherUid != null && (messageDeliveredTo[otherUid] ?: 0L) > 0L
            val cursorDel = otherUid != null && effectiveMsgTs > 0L &&
                deliveredTimestampMsFor(otherUid) >= effectiveMsgTs
            if (directDel || cursorDel || effectiveStatus.equals("delivered", ignoreCase = true) || (messageDeliveredAt ?: 0L) > 0L) {
                return MessageDeliveryStatus.DELIVERED
            }
            return MessageDeliveryStatus.SENT
        }

        val allSeen = otherUids.all { uid ->
            val directRead = (messageReadBy[uid] ?: 0L) > 0L
            val cursorRead = effectiveMsgTs > 0L && readTimestampMsFor(uid) >= effectiveMsgTs
            directRead || cursorRead
        }
        if (allSeen || (useRoomLastStatusFallback && effectiveStatus.equals("read", ignoreCase = true))) {
            return MessageDeliveryStatus.SEEN
        }
        val allDelivered = otherUids.all { uid ->
            val directDel = (messageDeliveredTo[uid] ?: 0L) > 0L || (messageReadBy[uid] ?: 0L) > 0L
            val cursorDel = effectiveMsgTs > 0L && deliveredTimestampMsFor(uid) >= effectiveMsgTs
            directDel || cursorDel
        }
        return if (allDelivered || (useRoomLastStatusFallback && effectiveStatus.equals("delivered", ignoreCase = true))) {
            MessageDeliveryStatus.DELIVERED
        } else {
            MessageDeliveryStatus.SENT
        }
    }

    fun resolveOutgoingTickState(msg: ChatMessage, myUid: String): MessageDeliveryStatus =
        receiptStatusFor(
            currentUserId = myUid,
            messageTimestampMs = msg.serverTimestampMs,
            isSendingLocal = msg.isSendingLocal,
            isFailedLocal = msg.isFailedLocal,
            messageDeliveredTo = msg.deliveredTo,
            messageReadBy = msg.readBy,
            messageStatus = msg.status,
            messageDeliveredAt = msg.deliveredAt,
            messageReadAt = msg.readAt,
            useRoomLastStatusFallback = false
        )

    fun seenCountFor(message: ChatMessage): Pair<Int, Int> {
        val otherUids = participantIds.filter { it.isNotBlank() && it != message.senderId }
        if (otherUids.isEmpty()) return 0 to 0
        val ts = message.serverTimestampMs
        val seenCount = otherUids.count { uid ->
            (message.readBy[uid] ?: 0L) > 0L || (ts > 0L && (readCursors[uid] ?: 0L) >= ts)
        }
        return seenCount to otherUids.size
    }

    fun displayTitle(currentUserId: String, deletedUserIds: Set<String> = emptySet()): String {
        if (isGroup) {
            return groupName?.takeIf { it.isNotBlank() } ?: "Group Chat"
        }
        val otherUid = participantIds.firstOrNull { it != currentUserId }
        if (otherUid != null && otherUid in deletedUserIds) {
            return "Deleted User"
        }
        val other = otherUid?.let { participantInfo[it] }
        return other?.displayName?.takeIf { it.isNotBlank() } ?: "Deleted User"
    }

    fun displayHandle(currentUserId: String, deletedUserIds: Set<String> = emptySet()): String {
        if (isGroup) return ""
        val otherUid = participantIds.firstOrNull { it != currentUserId } ?: return ""
        if (otherUid in deletedUserIds) return ""
        val username = participantInfo[otherUid]?.username.orEmpty()
        return if (username.isNotBlank()) "@$username" else ""
    }

    fun displayPhotoUrl(currentUserId: String, deletedUserIds: Set<String> = emptySet()): String {
        if (isGroup) return groupIconUrl
        val otherUid = participantIds.firstOrNull { it != currentUserId }
        if (otherUid != null && otherUid in deletedUserIds) return ""
        return otherUid?.let { participantInfo[it]?.photoURL }.orEmpty()
    }

    fun memberNamesPreview(currentUserId: String, maxNames: Int = 4): String {
        if (!isGroup) return ""
        val ordered = buildList {
            if (currentUserId in participantIds) add("You")
            participantIds
                .filter { it.isNotBlank() && it != currentUserId }
                .map { uid ->
                    val info = participantInfo[uid]
                    info?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() }
                        ?: info?.username?.takeIf { it.isNotBlank() }
                        ?: "Member"
                }
                .sorted()
                .forEach { add(it) }
        }
        if (ordered.isEmpty()) return "${participantIds.size} members"
        return if (ordered.size <= maxNames) {
            ordered.joinToString(", ")
        } else {
            "${ordered.take(maxNames).joinToString(", ")} +${ordered.size - maxNames}"
        }
    }
}

@Immutable
@Keep
@IgnoreExtraProperties
data class ReplyPreview(
    val messageId: String = "",
    val senderName: String = "",
    val textSnippet: String = "",
    val senderId: String = ""
)

@Immutable
@Keep
@IgnoreExtraProperties
data class PollOption(
    val id: String = "",
    val text: String = "",
    val votes: List<String> = emptyList()
)

@Immutable
@Keep
@IgnoreExtraProperties
data class PollData(
    val question: String = "",
    val allowMultiple: Boolean = false,
    val options: List<PollOption> = emptyList()
) {
    val totalVotes: Int
        get() = options.sumOf { it.votes.size }
}

@Immutable
@Keep
@IgnoreExtraProperties
data class MediaItem(
    val url: String = "",
    val thumbnailUrl: String = "",
    val type: String = "image",
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L
) {
    @get:Exclude
    val isVideo: Boolean
        get() = type.equals("video", ignoreCase = true)

    @get:Exclude
    val effectiveDurationSec: Int
        get() = ((durationMs + 500L) / 1000L).toInt().coerceAtLeast(0)
}

@Immutable
@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val type: String = MessageType.TEXT.wireValue,
    val text: String = "",
    val mediaUrl: String? = null,
    val mediaUrls: List<String> = emptyList(),
    val mediaItems: List<MediaItem> = emptyList(),
    val thumbnailUrl: String? = null,
    val mediaThumbnailUrl: String = "",
    val mediaDurationMs: Long = 0L,
    val albumId: String = "",
    val fileName: String? = null,
    val fileSize: Long? = null,
    val durationSec: Long? = null,
    val poll: PollData? = null,
    val gameType: String = "",
    val roomCode: String = "",
    val roomId: String = "",
    val hostUid: String = "",
    val metaLabel: String = "",
    val reactions: Map<String, List<String>> = emptyMap(),
    val edited: Boolean = false,
    val editedAt: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val replyTo: ReplyPreview? = null,
    val deleted: Boolean = false,
    val deletedForEveryone: Boolean = false,
    val deletedByAdminName: String? = null,
    val deletedForUids: List<String> = emptyList(),
    val forwarded: Boolean = false,
    val mentions: List<String> = emptyList(),
    val status: String = "sent",
    val deliveredAt: Long? = null,
    val readAt: Long? = null,
    val deliveredTo: Map<String, Long> = emptyMap(),
    val readBy: Map<String, Long> = emptyMap(),
    val storageKey: String? = null,
    val thumbStorageKey: String? = null,
    val facing: String? = null,
    val clientTempId: String? = null,
    val callId: String? = null,
    val callType: String? = null,
    val callState: String? = null,
    val callDurationMs: Long? = null,
    @get:Exclude val isPendingLocal: Boolean = false,
    @get:Exclude val deliveryStatus: MessageDeliveryStatus = MessageDeliveryStatus.SENT,
    @get:Exclude val serverTimestampMs: Long = 0L
) {
    @get:Exclude
    val stableId: String
        get() = id

    @get:Exclude
    val isDeletedEffective: Boolean
        get() = deleted || deletedForEveryone

    @get:Exclude
    val isEditedEffective: Boolean
        get() = edited || (editedAt != null && editedAt > 0L)

    @get:Exclude
    val isSystemMessage: Boolean
        get() = messageType == MessageType.SYSTEM || senderId == ChatSchemaConstants.SYSTEM_SENDER_ID

    @get:Exclude
    val isSendingLocal: Boolean
        get() = isPendingLocal || deliveryStatus == MessageDeliveryStatus.SENDING

    @get:Exclude
    val isFailedLocal: Boolean
        get() = deliveryStatus == MessageDeliveryStatus.FAILED

    @get:Exclude
    val messageType: MessageType
        get() = MessageType.fromWire(type)

    @get:Exclude
    val resolvedImageUrls: List<String>
        get() = when {
            mediaItems.isNotEmpty() -> mediaItems.mapNotNull { it.url.takeIf(String::isNotBlank) }
            mediaUrls.isNotEmpty() -> mediaUrls
            !mediaUrl.isNullOrBlank() -> listOf(mediaUrl)
            else -> emptyList()
        }

    fun resolvedMediaItems(): List<MediaItem> {
        if (mediaItems.isNotEmpty()) return mediaItems.filter { it.url.isNotBlank() }
        val effectiveThumb = mediaThumbnailUrl.ifBlank { thumbnailUrl.orEmpty() }
        val effectiveDuration = when {
            mediaDurationMs > 0L -> mediaDurationMs
            (durationSec ?: 0L) > 0L -> (durationSec ?: 0L) * 1000L
            else -> 0L
        }
        if (messageType == MessageType.VIDEO || messageType == MessageType.VIDEO_NOTE) {
            val url = mediaUrl.orEmpty().ifBlank { mediaUrls.firstOrNull().orEmpty() }
            return if (url.isNotBlank()) {
                listOf(
                    MediaItem(
                        url = url,
                        thumbnailUrl = effectiveThumb,
                        type = "video",
                        durationMs = effectiveDuration
                    )
                )
            } else {
                emptyList()
            }
        }
        val urls = when {
            mediaUrls.isNotEmpty() -> mediaUrls
            !mediaUrl.isNullOrBlank() -> listOf(mediaUrl)
            else -> emptyList()
        }
        return urls.filter { it.isNotBlank() }.map { url ->
            MediaItem(
                url = url,
                thumbnailUrl = effectiveThumb,
                type = "image"
            )
        }
    }

    fun canBeEditedBy(uid: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (uid.isBlank() || isDeletedEffective || isSystemMessage || isSendingLocal || isFailedLocal) return false
        if (senderId != uid) return false
        return messageType == MessageType.TEXT || (messageType in setOf(MessageType.IMAGE, MessageType.VIDEO) && text.isNotBlank())
    }

    fun deletedDisplayText(): String {
        val admin = deletedByAdminName?.trim().orEmpty()
        return if (admin.isNotBlank()) {
            "This message was deleted by admin $admin"
        } else {
            ChatSchemaConstants.DELETED_MESSAGE_TEXT
        }
    }

    fun resolvedGameInvite(): ResolvedGameInvite? {
        if (isDeletedEffective) return null
        if (messageType == MessageType.GAME_INVITE) {
            val code = roomCode.trim().uppercase().ifBlank { roomId.trim().uppercase() }
            val rId = roomId.trim().uppercase().ifBlank { code }
            if (code.isNotBlank()) {
                return ResolvedGameInvite(
                    gameType = GameInviteCodec.normalizeGameType(gameType),
                    roomCode = code,
                    roomId = rId,
                    hostUid = hostUid.trim().ifBlank { senderId },
                    metaLabel = metaLabel.trim()
                )
            }
        }
        // Backwards-compatible fallback for historical plain-text invites already in Firestore
        if (messageType == MessageType.TEXT && text.isNotBlank()) {
            return GameInviteCodec.parseLegacyTextInvite(text, senderId)
        }
        return null
    }

    fun previewSnippet(): String {
        if (isDeletedEffective) return deletedDisplayText()
        return when (messageType) {
            MessageType.TEXT -> text
            MessageType.SYSTEM -> text
            MessageType.IMAGE -> text.ifBlank { "Photo" }
            MessageType.VIDEO -> text.ifBlank { "Video" }
            MessageType.AUDIO -> "Voice note (${ChatSchemaConstants.formatDuration((durationSec ?: 0L).toInt())})"
            MessageType.FILE -> fileName?.ifBlank { "File attachment" } ?: "File attachment"
            MessageType.POLL -> "Poll: ${poll?.question ?: text}"
            MessageType.GIF -> text.ifBlank { "GIF" }
            MessageType.TD_LEADERBOARD -> "🏆 Truth & Dare Leaderboard"
            MessageType.GAME_INVITE -> text.ifBlank {
                GameInviteCodec.buildFallbackPreview(gameType, roomCode.ifBlank { roomId }, metaLabel)
            }
            MessageType.VIDEO_NOTE -> {
                val secs = when {
                    mediaDurationMs > 0L -> ((mediaDurationMs + 500L) / 1000L).toInt()
                    else -> (durationSec ?: 0L).toInt()
                }
                if (secs > 0) "🎥 Video note • ${ChatSchemaConstants.formatDuration(secs)}" else "🎥 Video note"
            }
            MessageType.CALL_EVENT -> text.ifBlank {
                val isVideo = callType.equals("video", ignoreCase = true)
                val label = if (isVideo) "Video call" else "Voice call"
                val durSec = ((callDurationMs ?: 0L) + 500L) / 1000L
                when (callState?.uppercase()) {
                    "MISSED" -> "Missed ${label.lowercase()}"
                    "DECLINED" -> "Declined ${label.lowercase()}"
                    "BUSY" -> "Busy • ${label.lowercase()}"
                    "ENDED" -> if (durSec > 0L) "$label • ${ChatSchemaConstants.formatDuration(durSec.toInt())}" else label
                    else -> label
                }
            }
            MessageType.VAULT_RECORDING -> {
                val secs = ((mediaDurationMs.takeIf { it > 0L } ?: ((durationSec ?: 0L) * 1000L)) + 500L) / 1000L
                if (secs > 0L) "🎙️ Game recording • ${ChatSchemaConstants.formatDuration(secs.toInt())}"
                else "🎙️ Game recording"
            }
        }
    }
}

@Immutable
data class ResolvedGameInvite(
    val gameType: String, // "LUDO" | "CHESS" | "SNAKES" | "DOTS" | "STRIKE" | "TICTACTOE"
    val roomCode: String,
    val roomId: String,
    val hostUid: String,
    val metaLabel: String = ""
) {
    val normalizedType: String
        get() = GameInviteCodec.normalizeGameType(gameType)

    val rtdbRootNode: String
        get() = when (normalizedType) {
            GameInviteCodec.TYPE_CHESS -> "chessRooms"
            GameInviteCodec.TYPE_SNAKES -> "snakesRooms"
            GameInviteCodec.TYPE_DOTS -> "dotsRooms"
            GameInviteCodec.TYPE_STRIKE -> "dotsRooms"
            GameInviteCodec.TYPE_TICTACTOE -> "dotsRooms"
            else -> "ludoRooms"
        }

    val cardHeaderTitle: String
        get() {
            val cleanMeta = metaLabel.trim()
            return when (normalizedType) {
                GameInviteCodec.TYPE_CHESS -> if (cleanMeta.isNotBlank()) "CHESS · $cleanMeta" else "CHESS ROOM"
                GameInviteCodec.TYPE_SNAKES -> if (cleanMeta.isNotBlank()) "SNAKES & LADDERS · $cleanMeta" else "SNAKES & LADDERS"
                GameInviteCodec.TYPE_DOTS -> if (cleanMeta.isNotBlank()) "DOTS & BOXES · $cleanMeta" else "DOTS & BOXES"
                GameInviteCodec.TYPE_STRIKE -> if (cleanMeta.isNotBlank()) "STRIKE PITCH · $cleanMeta" else "STRIKE PITCH · 2P"
                GameInviteCodec.TYPE_TICTACTOE -> if (cleanMeta.isNotBlank()) "TIC TAC TOE · $cleanMeta" else "TIC TAC TOE · 2P"
                else -> if (cleanMeta.isNotBlank()) "LUDO · $cleanMeta" else "LUDO ROOM"
            }
        }
}

object GameInviteCodec {
    const val TYPE_LUDO = "LUDO"
    const val TYPE_CHESS = "CHESS"
    const val TYPE_SNAKES = "SNAKES"
    const val TYPE_DOTS = "DOTS"
    const val TYPE_STRIKE = "STRIKE"
    const val TYPE_TICTACTOE = "TICTACTOE"

    private val LEGACY_LUDO_REGEX = Regex("""Join my Ludo Room:\s*\[?#?([A-Z0-9]{4,10})\]?""", RegexOption.IGNORE_CASE)
    private val LEGACY_SNAKES_REGEX = Regex("""Join my Snakes\s*&\s*Ladders room:\s*#?([A-Z0-9]{4,10})""", RegexOption.IGNORE_CASE)
    private val LEGACY_CHESS_REGEX = Regex("""Join my Chess match:\s*#?([A-Z0-9]{4,10})""", RegexOption.IGNORE_CASE)
    private val LEGACY_DOTS_REGEX = Regex("""Join my Dots\s*&\s*Boxes room:\s*#?([A-Z0-9]{4,10})""", RegexOption.IGNORE_CASE)
    private val LEGACY_STRIKE_REGEX = Regex("""Join my Strike Pitch match:\s*#?([A-Z0-9]{4,10})""", RegexOption.IGNORE_CASE)
    private val LEGACY_TICTACTOE_REGEX = Regex("""Join my Tic\s*Tac\s*Toe (?:match|room|series):\s*#?([A-Z0-9]{4,10})""", RegexOption.IGNORE_CASE)

    fun normalizeGameType(raw: String?): String = when (raw?.trim()?.uppercase()) {
        "CHESS" -> TYPE_CHESS
        "SNAKES", "SNAKES_AND_LADDERS" -> TYPE_SNAKES
        "DOTS", "DOTS_AND_BOXES" -> TYPE_DOTS
        "STRIKE", "STRIKE_PITCH" -> TYPE_STRIKE
        "TICTACTOE", "TTT", "TIC_TAC_TOE" -> TYPE_TICTACTOE
        else -> TYPE_LUDO
    }

    fun displayNameFor(gameType: String): String = when (normalizeGameType(gameType)) {
        TYPE_CHESS -> "Chess"
        TYPE_SNAKES -> "Snakes & Ladders"
        TYPE_DOTS -> "Dots & Boxes"
        TYPE_STRIKE -> "Strike Pitch"
        TYPE_TICTACTOE -> "Tic Tac Toe"
        else -> "Ludo"
    }

    fun buildFallbackPreview(gameType: String, roomCode: String, metaLabel: String = ""): String {
        val cleanCode = roomCode.trim().uppercase()
        val label = displayNameFor(gameType)
        val cleanMeta = metaLabel.trim()
        return if (cleanMeta.isNotBlank()) {
            "Invited you to $label ($cleanMeta) · Room $cleanCode"
        } else {
            "Invited you to $label · Room $cleanCode"
        }
    }

    fun parseLegacyTextInvite(text: String, senderId: String): ResolvedGameInvite? {
        val trimmed = text.trim()
        LEGACY_LUDO_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
            return ResolvedGameInvite(TYPE_LUDO, code, code, senderId)
        }
        LEGACY_SNAKES_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
            return ResolvedGameInvite(TYPE_SNAKES, code, code, senderId)
        }
        LEGACY_CHESS_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
            return ResolvedGameInvite(TYPE_CHESS, code, code, senderId)
        }
        LEGACY_DOTS_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
            return ResolvedGameInvite(TYPE_DOTS, code, code, senderId)
        }
        LEGACY_STRIKE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
            return ResolvedGameInvite(TYPE_STRIKE, code, "SP_$code", senderId)
        }
        LEGACY_TICTACTOE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
            return ResolvedGameInvite(TYPE_TICTACTOE, code, "TTT_$code", senderId)
        }
        return null
    }
}

/**
 * Pure validation helpers for message editing (#1).
 */
object MessageEditValidator {
    fun isValidEdit(originalText: String, candidateText: String): Boolean {
        val trimmed = candidateText.trim()
        if (trimmed.isEmpty() || trimmed.length > ChatSchemaConstants.MAX_MESSAGE_LENGTH) return false
        return trimmed != originalText.trim()
    }
}

/**
 * Pure state and eligibility helpers for multi-select message mode (#2).
 */
object MessageMultiSelectHelper {
    fun toggleId(current: Set<String>, messageId: String): Set<String> {
        if (messageId.isBlank()) return current
        return if (messageId in current) current - messageId else current + messageId
    }

    fun canDeleteAllForEveryone(
        selectedMessages: List<ChatMessage>,
        currentUserId: String,
        allowAdminOverride: Boolean = false
    ): Boolean {
        if (selectedMessages.isEmpty() || currentUserId.isBlank()) return false
        return selectedMessages.all { msg ->
            !msg.isDeletedEffective &&
                !msg.isSystemMessage &&
                (msg.senderId == currentUserId || allowAdminOverride)
        }
    }

    fun formatCopyText(messages: List<ChatMessage>): String {
        if (messages.isEmpty()) return ""
        return messages
            .filter { !it.isDeletedEffective && !it.isSystemMessage }
            .sortedBy { it.serverTimestampMs }
            .mapNotNull { msg ->
                val cleanText = msg.text.trim()
                if (cleanText.isNotEmpty()) {
                    cleanText
                } else {
                    when (msg.messageType) {
                        MessageType.IMAGE -> "[Photo]"
                        MessageType.VIDEO -> "[Video]"
                        MessageType.AUDIO -> "[Voice note]"
                        MessageType.VIDEO_NOTE -> "[Video note]"
                        MessageType.GIF -> "[GIF]"
                        MessageType.FILE -> msg.fileName?.trim()?.takeIf { it.isNotEmpty() }?.let { "[File: $it]" } ?: "[File]"
                        else -> null
                    }
                }
            }
            .joinToString("\n")
    }
}

object ChatSchemaConstants {
    const val DELETED_MESSAGE_TEXT = "This message was deleted"
    const val SYSTEM_SENDER_ID = "system"
    const val EDIT_WINDOW_MS = 15L * 60L * 1000L
    const val DEMO_ARIA_UID = "morgan_demo_aria"
    const val DEMO_ARIA_NAME = "Aria Chen (Demo)"
    const val DEMO_ARIA_USERNAME = "aria_demo"
    const val INTERNAL_AUTH_DOMAIN = AuthIdentityHelper.SYNTHETIC_DOMAIN
    val USERNAME_REGEX = Regex("^[a-z0-9_]{3,24}$")
    const val MIN_PASSWORD_LENGTH = 6
    const val MAX_MESSAGE_LENGTH = 2000
    const val MAX_DISPLAY_NAME_LENGTH = 60
    const val MAX_BIO_LENGTH = 200
    const val MAX_STATUS_MESSAGE_LENGTH = 140
    const val MAX_GROUP_NAME_LENGTH = 40
    const val MAX_GROUP_DESCRIPTION_LENGTH = 200
    const val MAX_POLL_QUESTION_LENGTH = 240
    const val MAX_REPLY_SNIPPET_LENGTH = 160
    const val INITIAL_MESSAGE_PAGE_SIZE = 45L
    const val MESSAGE_PAGE_SIZE = 40L

    fun normalizeUsername(raw: String): String =
        AuthIdentityHelper.normalizeUserId(raw)

    fun isValidUsername(raw: String): Boolean =
        USERNAME_REGEX.matches(normalizeUsername(raw))

    fun syntheticAuthEmail(normalizedUsername: String): String =
        AuthIdentityHelper.toSyntheticEmail(normalizedUsername)

    fun buildDirectChatId(uidA: String, uidB: String): String =
        listOf(uidA, uidB).sorted().joinToString("_")

    fun buildDemoChatId(uid: String): String = "${uid}_${DEMO_ARIA_UID}"

    fun buildSearchKeywords(
        username: String,
        displayName: String,
        city: String = "",
        interests: List<String> = emptyList()
    ): List<String> {
        val tokens = linkedSetOf<String>()
        val cleanUser = normalizeUsername(username)
        if (cleanUser.isNotBlank()) {
            tokens += cleanUser
            if (cleanUser.length >= 3) {
                for (len in 3..minOf(cleanUser.length, 10)) {
                    tokens += cleanUser.substring(0, len)
                }
            }
        }
        displayName.lowercase(Locale.US)
            .split(Regex("[^a-z0-9_]+"))
            .filter { it.length >= 2 }
            .forEach { tokens += it.take(24) }
        city.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .forEach { tokens += it.take(24) }
        interests.forEach { tag ->
            val cleanTag = tag.trim().lowercase(Locale.US)
            if (cleanTag.length >= 2) tokens += cleanTag.take(24)
        }
        return tokens.take(24)
    }

    private val FMT_TIME_12H: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val FMT_MONTH_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val FMT_DAY_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.US)
    private val FMT_MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
    private val FMT_FULL_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    private val FMT_WEEKDAY_MONTH_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val FMT_ISO_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    private fun Timestamp.toMillisFast(): Long = seconds * 1000L + nanoseconds / 1_000_000L

    fun formatJoinedRelative(timestamp: Timestamp?, nowMillis: Long = System.currentTimeMillis()): String {
        val tsMs = timestamp?.toMillisFast() ?: return "Joined recently"
        val diffDays = ((nowMillis - tsMs).coerceAtLeast(0L) / 86_400_000L).toInt()
        return when {
            diffDays == 0 -> "Joined today"
            diffDays == 1 -> "Joined yesterday"
            diffDays < 7 -> "Joined ${diffDays}d ago"
            diffDays < 30 -> "Joined ${diffDays / 7}w ago"
            else -> {
                val zdt = Instant.ofEpochMilli(tsMs).atZone(ZoneId.systemDefault())
                "Joined ${FMT_MONTH_YEAR.format(zdt)}"
            }
        }
    }

    fun initialsFor(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.getDefault())
        }
    }

    fun formatFileSize(bytes: Long?): String {
        val safe = (bytes ?: 0L).coerceAtLeast(0L)
        return when {
            safe < 1024 -> "$safe B"
            safe < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
        }
    }

    fun formatDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatRelativeTimestamp(timestamp: Timestamp?, nowMillis: Long = System.currentTimeMillis()): String {
        val tsMs = timestamp?.toMillisFast() ?: return ""
        val zone = ZoneId.systemDefault()
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val targetZdt = Instant.ofEpochMilli(tsMs).atZone(zone)
        val diffMillis = (nowMillis - tsMs).coerceAtLeast(0L)
        val diffMinutes = diffMillis / 60_000L

        val nowDate: LocalDate = nowZdt.toLocalDate()
        val targetDate: LocalDate = targetZdt.toLocalDate()

        return when {
            diffMinutes < 1 -> "Now"
            diffMinutes < 60 -> "${diffMinutes}m"
            targetDate == nowDate -> FMT_TIME_12H.format(targetZdt)
            targetDate == nowDate.minusDays(1) -> "Yesterday"
            targetDate.year == nowDate.year -> FMT_MONTH_DAY.format(targetZdt)
            else -> FMT_FULL_DATE.format(targetZdt)
        }
    }

    fun formatReceiptTimestamp(timestampMs: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (timestampMs <= 0L) return ""
        val zone = ZoneId.systemDefault()
        val nowDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val targetZdt = Instant.ofEpochMilli(timestampMs).atZone(zone)
        val targetDate = targetZdt.toLocalDate()
        val timePart = FMT_TIME_12H.format(targetZdt)
        return when {
            targetDate == nowDate -> "Today, $timePart"
            targetDate == nowDate.minusDays(1) -> "Yesterday, $timePart"
            else -> "${FMT_DAY_MONTH.format(targetZdt)}, $timePart"
        }
    }

    fun formatMessageTime(timestamp: Timestamp?): String {
        val tsMs = timestamp?.toMillisFast() ?: System.currentTimeMillis()
        val zdt = Instant.ofEpochMilli(tsMs).atZone(ZoneId.systemDefault())
        return FMT_TIME_12H.format(zdt)
    }

    fun formatDayHeader(timestamp: Timestamp?, nowMillis: Long = System.currentTimeMillis()): String {
        val tsMs = timestamp?.toMillisFast() ?: nowMillis
        val zone = ZoneId.systemDefault()
        val nowDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val targetZdt = Instant.ofEpochMilli(tsMs).atZone(zone)
        val targetDate = targetZdt.toLocalDate()
        return when {
            targetDate == nowDate -> "Today"
            targetDate == nowDate.minusDays(1) -> "Yesterday"
            targetDate.year == nowDate.year -> FMT_WEEKDAY_MONTH_DAY.format(targetZdt)
            else -> FMT_FULL_DATE.format(targetZdt)
        }
    }

    fun dayBucketKey(timestamp: Timestamp?): String {
        val tsMs = timestamp?.toMillisFast() ?: System.currentTimeMillis()
        val zdt = Instant.ofEpochMilli(tsMs).atZone(ZoneId.systemDefault())
        return FMT_ISO_DAY.format(zdt)
    }

    fun isWithinGroupingWindow(earlier: Timestamp?, later: Timestamp?, maxGapMillis: Long = 120_000L): Boolean {
        if (earlier == null || later == null) return true
        val diff = kotlin.math.abs(later.toMillisFast() - earlier.toMillisFast())
        return diff <= maxGapMillis
    }
}
