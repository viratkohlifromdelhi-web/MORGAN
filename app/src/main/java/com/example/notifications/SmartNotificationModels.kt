package com.example.notifications

import androidx.annotation.Keep
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Locale

/**
 * Icon badge presets rendered programmatically as 128×128 dot-matrix bitmaps
 * in Android notifications and mirrored inside the Glyph Matrix Strip.
 */
enum class SmartNotificationBadgeIcon(val wire: String, val label: String) {
    SUN("SUN", "Sun"),
    JOKE("JOKE", "Joke"),
    PARTY("PARTY", "Party"),
    TROPHY("TROPHY", "Trophy"),
    CHAT("CHAT", "Chat"),
    DICE("DICE", "Dice"),
    SNOW("SNOW", "Snow"),
    FIREWORK("FIREWORK", "Fireworks"),
    ICE_CREAM("ICE_CREAM", "Ice Cream");

    companion object {
        fun fromWire(raw: String?): SmartNotificationBadgeIcon {
            val normalized = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.wire == normalized || it.name == normalized } ?: SUN
        }
    }
}

/**
 * Smart notification categories mapped 1:1 to dedicated Android notification channels.
 */
enum class SmartNotificationCategory(
    val channelId: String,
    val wire: String,
    val label: String
) {
    MORNING("morgan_morning_greetings", "MORGAN_MORNING", "Good Morning"),
    FUN_EVENTS("morgan_fun_and_events", "MORGAN_FUN", "Fun & Events"),
    ACTIVITY_STATS("morgan_activity_stats", "MORGAN_STATS", "Activity & Stats"),
    ADMIN_BROADCAST("morgan_admin_broadcasts", "MORGAN_ADMIN", "Announcements");

    companion object {
        fun fromWire(raw: String?): SmartNotificationCategory {
            val normalized = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull {
                it.wire == normalized || it.name == normalized || it.channelId.equals(raw?.trim(), ignoreCase = true)
            } ?: ADMIN_BROADCAST
        }

        fun fromChannelId(channelId: String?): SmartNotificationCategory? {
            val normalized = channelId?.trim().orEmpty()
            if (normalized.isEmpty()) return null
            return entries.firstOrNull { it.channelId.equals(normalized, ignoreCase = true) }
        }
    }
}

enum class ScheduleFrequency(val wire: String, val label: String) {
    ONE_TIME("ONE_TIME", "One-Time"),
    DAILY("DAILY", "Daily"),
    REPETITIVE_HOURS("REPETITIVE_HOURS", "Every X Hours"),
    REPETITIVE_DAYS("REPETITIVE_DAYS", "Every X Days"),
    WEEKLY("WEEKLY", "Weekly");

    companion object {
        fun fromWire(raw: String?): ScheduleFrequency {
            val normalized = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.wire == normalized || it.name == normalized } ?: DAILY
        }
    }
}

enum class SmartNotificationAudience(val wire: String, val label: String) {
    ALL("ALL", "All Users"),
    SPECIFIC_USERS("SPECIFIC_USERS", "Specific Users"),
    INACTIVE_CHAT("INACTIVE_CHAT", "Inactive Chat (2+ days)"),
    INACTIVE_GAME("INACTIVE_GAME", "Inactive Games (2+ days)"),
    ACTIVE_PLAYERS("ACTIVE_PLAYERS", "Active Players");

    companion object {
        fun fromWire(raw: String?): SmartNotificationAudience {
            val normalized = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.wire == normalized || it.name == normalized } ?: ALL
        }
    }
}

enum class SmartNotificationCta(val deepLink: String, val label: String) {
    OPEN_APP("open_app", "Open App"),
    PLAY_LUDO("play_ludo", "Play Ludo"),
    PLAY_TTT("play_ttt", "Play Tic Tac Toe"),
    PLAY_CHESS("play_chess", "Play Chess"),
    OPEN_CHATS("open_chats", "Open Chats"),
    VIEW_HISTORY("view_history", "View History");

    companion object {
        fun fromDeepLink(raw: String?): SmartNotificationCta {
            val normalized = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return entries.firstOrNull {
                it.deepLink == normalized || it.name.equals(normalized, ignoreCase = true)
            } ?: OPEN_APP
        }
    }
}

enum class SmartNudgeAngle {
    INACTIVE_CHAT,
    INACTIVE_GAME,
    WEEKLY_STATS,
    FUN_JOKE
}

/**
 * Stored under `users/{uid}.notificationProfile` in the named Firestore database.
 */
@Keep
@IgnoreExtraProperties
data class UserNotificationProfile(
    val firstName: String = "",
    val timezoneOffsetMin: Int = 330,
    val lastChatSentAtMs: Long = 0L,
    val lastGamePlayedAtMs: Long = 0L,
    val lastAppOpenAtMs: Long = 0L,
    val gamesPlayedTotal: Int = 0,
    val gamesWonTotal: Int = 0,
    val gamesPlayed7d: Int = 0,
    val gamesWon7d: Int = 0,
    val favoriteGame: String = "LUDO",
    val enableMorningGreeting: Boolean = true,
    val enableFunAndSeasonal: Boolean = true,
    val enableActivityNudges: Boolean = true,
    val quietHoursStartHour: Int = 22,
    val quietHoursEndHour: Int = 7,
    val dailyAutoCount: Int = 0,
    val dailyAutoDateIst: String = "",
    val recentNotificationHashes: List<String> = emptyList(),
    val quietHoursEnabled: Boolean = true,
    val quietHoursStartMinute: Int = 30
) {
    @Exclude
    fun toMap(): Map<String, Any> = mapOf(
        "firstName" to firstName,
        "timezoneOffsetMin" to timezoneOffsetMin,
        "lastChatSentAtMs" to lastChatSentAtMs,
        "lastGamePlayedAtMs" to lastGamePlayedAtMs,
        "lastAppOpenAtMs" to lastAppOpenAtMs,
        "gamesPlayedTotal" to gamesPlayedTotal,
        "gamesWonTotal" to gamesWonTotal,
        "gamesPlayed7d" to gamesPlayed7d,
        "gamesWon7d" to gamesWon7d,
        "favoriteGame" to favoriteGame,
        "enableMorningGreeting" to enableMorningGreeting,
        "enableFunAndSeasonal" to enableFunAndSeasonal,
        "enableActivityNudges" to enableActivityNudges,
        "quietHoursStartHour" to quietHoursStartHour,
        "quietHoursEndHour" to quietHoursEndHour,
        "dailyAutoCount" to dailyAutoCount,
        "dailyAutoDateIst" to dailyAutoDateIst,
        "recentNotificationHashes" to recentNotificationHashes,
        "quietHoursEnabled" to quietHoursEnabled,
        "quietHoursStartMinute" to quietHoursStartMinute
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): UserNotificationProfile {
            if (raw == null) return UserNotificationProfile()
            val hashes = (raw["recentNotificationHashes"] as? List<*>)
                ?.mapNotNull { it as? String }
                ?.filter { it.isNotBlank() }
                .orEmpty()
            return UserNotificationProfile(
                firstName = (raw["firstName"] as? String).orEmpty(),
                timezoneOffsetMin = (raw["timezoneOffsetMin"] as? Number)?.toInt() ?: 330,
                lastChatSentAtMs = (raw["lastChatSentAtMs"] as? Number)?.toLong() ?: 0L,
                lastGamePlayedAtMs = (raw["lastGamePlayedAtMs"] as? Number)?.toLong() ?: 0L,
                lastAppOpenAtMs = (raw["lastAppOpenAtMs"] as? Number)?.toLong() ?: 0L,
                gamesPlayedTotal = (raw["gamesPlayedTotal"] as? Number)?.toInt() ?: 0,
                gamesWonTotal = (raw["gamesWonTotal"] as? Number)?.toInt() ?: 0,
                gamesPlayed7d = (raw["gamesPlayed7d"] as? Number)?.toInt() ?: 0,
                gamesWon7d = (raw["gamesWon7d"] as? Number)?.toInt() ?: 0,
                favoriteGame = (raw["favoriteGame"] as? String).orEmpty().ifBlank { "LUDO" },
                enableMorningGreeting = (raw["enableMorningGreeting"] as? Boolean) ?: true,
                enableFunAndSeasonal = (raw["enableFunAndSeasonal"] as? Boolean) ?: true,
                enableActivityNudges = (raw["enableActivityNudges"] as? Boolean) ?: true,
                quietHoursStartHour = ((raw["quietHoursStartHour"] as? Number)?.toInt() ?: 22).coerceIn(0, 23),
                quietHoursEndHour = ((raw["quietHoursEndHour"] as? Number)?.toInt() ?: 7).coerceIn(0, 23),
                dailyAutoCount = ((raw["dailyAutoCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                dailyAutoDateIst = (raw["dailyAutoDateIst"] as? String).orEmpty(),
                recentNotificationHashes = hashes,
                quietHoursEnabled = (raw["quietHoursEnabled"] as? Boolean) ?: true,
                quietHoursStartMinute = ((raw["quietHoursStartMinute"] as? Number)?.toInt() ?: 30).coerceIn(0, 59)
            )
        }
    }
}

/**
 * Stored under `notificationSchedules/{scheduleId}` in Firestore.
 */
@Keep
@IgnoreExtraProperties
data class NotificationSchedule(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val subtext: String = "",
    val frequency: String = ScheduleFrequency.DAILY.wire,
    val intervalValue: Int = 1,
    val daysOfWeek: List<Int> = emptyList(),
    val istHour: Int = 8,
    val istMinute: Int = 0,
    val oneTimeDateIst: String = "",
    val audience: String = SmartNotificationAudience.ALL.wire,
    val targetUids: List<String> = emptyList(),
    val badgeIcon: String = SmartNotificationBadgeIcon.SUN.wire,
    val cta: String = SmartNotificationCta.OPEN_APP.deepLink,
    val aiDynamicRewrite: Boolean = true,
    val aiMood: String = "MORNING",
    val customInstruction: String = "",
    val allowDuringQuietHours: Boolean = false,
    val priorityOverride: Boolean = false,
    val status: String = "ACTIVE",
    val nextRunAtMs: Long = 0L,
    val lastSentAtMs: Long = 0L,
    val lastSentCount: Int = 0,
    val totalSentRuns: Int = 0,
    val createdAtMs: Long = 0L,
    val createdByUid: String = ""
) {
    @get:Exclude
    val frequencyEnum: ScheduleFrequency
        get() = ScheduleFrequency.fromWire(frequency)

    @get:Exclude
    val audienceEnum: SmartNotificationAudience
        get() = SmartNotificationAudience.fromWire(audience)

    @get:Exclude
    val badgeIconEnum: SmartNotificationBadgeIcon
        get() = SmartNotificationBadgeIcon.fromWire(badgeIcon)

    @get:Exclude
    val ctaEnum: SmartNotificationCta
        get() = SmartNotificationCta.fromDeepLink(cta)

    @get:Exclude
    val isActive: Boolean
        get() = status.equals("ACTIVE", ignoreCase = true)
}

/**
 * Request body sent to Supabase Edge Function `smart-notifications`.
 */
@Keep
@IgnoreExtraProperties
data class SmartBroadcastRequest(
    val mode: String = "SEND_NOW",
    val title: String = "",
    val body: String = "",
    val subtext: String = "",
    val badgeIcon: String = SmartNotificationBadgeIcon.SUN.wire,
    val ctaLabel: String = SmartNotificationCta.OPEN_APP.label,
    val deepLink: String = SmartNotificationCta.OPEN_APP.deepLink,
    val audience: String = SmartNotificationAudience.ALL.wire,
    val targetUids: List<String> = emptyList(),
    val aiMood: String = "MORNING",
    val customInstruction: String = "",
    val priorityOverride: Boolean = false,
    val allowDuringQuietHours: Boolean = false,
    val scheduleId: String = ""
)

/**
 * Single selectable Gemini preview variation returned by mode="AI_PREVIEW".
 */
@Keep
@IgnoreExtraProperties
data class AiPreviewVariation(
    val title: String = "",
    val body: String = "",
    val subtext: String = "",
    val badgeIcon: String = SmartNotificationBadgeIcon.SUN.wire,
    val ctaLabel: String = SmartNotificationCta.OPEN_APP.label,
    val deepLink: String = SmartNotificationCta.OPEN_APP.deepLink
)

/**
 * Stored under `notificationLogs/{logId}` in Firestore and `public.cron_notification_logs` in Supabase.
 */
@Keep
@IgnoreExtraProperties
data class CronNotificationLog(
    val id: String = "",
    val ranAtMs: Long = 0L,
    val mode: String = "",
    val sentCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val aiModelUsed: String = "",
    val sampleTitle: String = "",
    val sampleBody: String = "",
    val status: String = "",
    val error: String = ""
)

/**
 * Stored under `notificationConfig/autopilot` in Firestore.
 */
@Keep
@IgnoreExtraProperties
data class SmartAutopilotConfig(
    val dailyAutoCap: Int = 3,
    val morningEnabled: Boolean = true,
    val morningHourIst: Int = 8,
    val morningMinuteIst: Int = 0,
    val nudgeEnabled: Boolean = true,
    val nudgeHourIst: Int = 16,
    val nudgeMinuteIst: Int = 30,
    val inactivityThresholdDays: Int = 2,
    val eveningEnabled: Boolean = true,
    val eveningHourIst: Int = 20,
    val eveningMinuteIst: Int = 30,
    val geminiModel: String = "gemini-3.5-flash-lite",
    val lastHeartbeatAtMs: Long = 0L
)

/**
 * Locally cached highlight of the latest non-locked smart notification for Glyph Strip sync.
 */
@Keep
@IgnoreExtraProperties
data class SmartHighlightCache(
    val title: String = "",
    val body: String = "",
    val subtext: String = "",
    val badgeIcon: String = SmartNotificationBadgeIcon.SUN.wire,
    val deepLink: String = SmartNotificationCta.OPEN_APP.deepLink,
    val receivedAtMs: Long = 0L
)
