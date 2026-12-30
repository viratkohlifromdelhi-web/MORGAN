package com.example.notifications

import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure JVM-testable engine for smart notification templates, IST scheduling,
 * quiet hours, daily caps, deduplication hashes, and behavioral nudge selection.
 *
 * Contains zero Android framework dependencies.
 */
object SmartNotificationEngine {
    const val IST_OFFSET_MIN: Int = 330
    const val DAY_MS: Long = 86_400_000L
    const val HOUR_MS: Long = 3_600_000L
    const val DEFAULT_MAX_RECENT_HASHES: Int = 20

    val IST_ZONE: ZoneOffset = ZoneOffset.ofHoursMinutes(5, 30)
    private val IST_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val WHITESPACE_REGEX = Regex("\\s+")

    // Matches /token or {{token}} case-insensitively without mangling URLs.
    private fun slashPattern(vararg tokens: String): Regex {
        val alt = tokens.joinToString("|") { Regex.escape(it) }
        return Regex("(?<![A-Za-z0-9_/:])/(?:$alt)(?![A-Za-z0-9_])", RegexOption.IGNORE_CASE)
    }

    private fun bracePattern(vararg tokens: String): Regex {
        val alt = tokens.joinToString("|") { Regex.escape(it) }
        return Regex("\\{\\{\\s*(?:$alt)\\s*\\}\\}", RegexOption.IGNORE_CASE)
    }

    private fun daysPhrasePattern(slashTokens: Array<String>, braceTokens: Array<String>): Regex {
        val sAlt = slashTokens.joinToString("|") { Regex.escape(it) }
        val bAlt = braceTokens.joinToString("|") { Regex.escape(it) }
        return Regex(
            "(?:(?<![A-Za-z0-9_/:])/(?:$sAlt)|\\{\\{\\s*(?:$bAlt)\\s*\\}\\})\\s+days?\\b",
            RegexOption.IGNORE_CASE
        )
    }

    private val CHAT_DAYS_SLASH = arrayOf("chat_days", "days_since_chat")
    private val CHAT_DAYS_BRACE = arrayOf("days_since_chat", "chat_days")
    private val GAME_DAYS_SLASH = arrayOf("game_days", "days_since_game")
    private val GAME_DAYS_BRACE = arrayOf("days_since_game", "game_days")

    private val CHAT_DAYS_PHRASE_REGEX = daysPhrasePattern(CHAT_DAYS_SLASH, CHAT_DAYS_BRACE)
    private val GAME_DAYS_PHRASE_REGEX = daysPhrasePattern(GAME_DAYS_SLASH, GAME_DAYS_BRACE)
    private val CHAT_DAYS_IN_PHRASE_REGEX = Regex(
        "\\bin\\s+(?:(?<![A-Za-z0-9_/:])/(?:chat_days|days_since_chat)|\\{\\{\\s*(?:days_since_chat|chat_days)\\s*\\}\\})\\s+days?\\b",
        RegexOption.IGNORE_CASE
    )
    private val GAME_DAYS_IN_PHRASE_REGEX = Regex(
        "\\bin\\s+(?:(?<![A-Za-z0-9_/:])/(?:game_days|days_since_game)|\\{\\{\\s*(?:days_since_game|game_days)\\s*\\}\\})\\s+days?\\b",
        RegexOption.IGNORE_CASE
    )

    private val NAME_SLASH_REGEX = slashPattern("name")
    private val NAME_BRACE_REGEX = bracePattern("name")
    private val FIRST_NAME_SLASH_REGEX = slashPattern("first_name")
    private val FIRST_NAME_BRACE_REGEX = bracePattern("first_name")
    private val GAMES_SLASH_REGEX = slashPattern("games", "games_played")
    private val GAMES_BRACE_REGEX = bracePattern("games_played", "games")
    private val GAMES_7D_SLASH_REGEX = slashPattern("games_7d")
    private val GAMES_7D_BRACE_REGEX = bracePattern("games_7d")
    private val WINS_SLASH_REGEX = slashPattern("wins")
    private val WINS_BRACE_REGEX = bracePattern("wins")
    private val WINS_7D_SLASH_REGEX = slashPattern("wins_7d")
    private val WINS_7D_BRACE_REGEX = bracePattern("wins_7d")
    private val WIN_RATE_SLASH_REGEX = slashPattern("win_rate")
    private val WIN_RATE_BRACE_REGEX = bracePattern("win_rate")
    private val FAV_GAME_SLASH_REGEX = slashPattern("fav_game", "favorite_game")
    private val FAV_GAME_BRACE_REGEX = bracePattern("favorite_game", "fav_game")
    private val CHAT_DAYS_SLASH_REGEX = slashPattern(*CHAT_DAYS_SLASH)
    private val CHAT_DAYS_BRACE_REGEX = bracePattern(*CHAT_DAYS_BRACE)
    private val GAME_DAYS_SLASH_REGEX = slashPattern(*GAME_DAYS_SLASH)
    private val GAME_DAYS_BRACE_REGEX = bracePattern(*GAME_DAYS_BRACE)

    fun extractFirstName(fullName: String?, fallback: String = "Friend"): String {
        val clean = sanitizeName(fullName, "")
        if (clean.isEmpty()) return fallback
        val token = clean.split(WHITESPACE_REGEX).firstOrNull { it.isNotBlank() }.orEmpty()
        return sanitizeName(token, fallback)
    }

    private fun sanitizeName(raw: String?, fallback: String): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return fallback
        if (trimmed.equals("null", ignoreCase = true) || trimmed.equals("undefined", ignoreCase = true)) {
            return fallback
        }
        return trimmed
    }

    fun formatFavoriteGame(rawGame: String?): String {
        val cleaned = rawGame?.trim().orEmpty()
        if (cleaned.isEmpty() || cleaned.equals("null", ignoreCase = true) || cleaned.equals("undefined", ignoreCase = true)) {
            return "Ludo"
        }
        return when (cleaned.uppercase(Locale.US).replace("-", "_").replace(" ", "_")) {
            "LUDO", "CLASSIC_LUDO", "HEX_LUDO" -> "Ludo"
            "CHESS" -> "Chess"
            "TTT", "TICTACTOE", "TIC_TAC_TOE" -> "Tic Tac Toe"
            "SNAKES", "SNAKES_LADDERS", "SNAKES_AND_LADDERS" -> "Snakes & Ladders"
            "DOTS", "DOTS_BOXES", "DOTS_AND_BOXES" -> "Dots & Boxes"
            "STRIKE", "STRIKEPITCH", "STRIKE_PITCH" -> "Strike Pitch"
            else -> cleaned
                .lowercase(Locale.US)
                .replace("_", " ")
                .split(WHITESPACE_REGEX)
                .joinToString(" ") { part -> part.replaceFirstChar { ch -> ch.titlecase(Locale.US) } }
        }
    }

    /**
     * Resolves slash (`/first_name`) and double-brace (`{{first_name}}`) tokens case-insensitively
     * with safe zero/null/missing fallbacks (never emits "null", "undefined", or "0 days").
     */
    fun resolveTemplate(
        text: String,
        fullName: String?,
        profile: UserNotificationProfile?,
        nowMs: Long = System.currentTimeMillis(),
        useWeeklyStats: Boolean = false
    ): String {
        if (text.isEmpty()) return ""
        val safeProfile = profile ?: UserNotificationProfile()
        val resolvedFullName = sanitizeName(fullName, sanitizeName(safeProfile.firstName, "Friend"))
        val resolvedFirstName = extractFirstName(
            fullName = fullName,
            fallback = extractFirstName(safeProfile.firstName, "Friend")
        )

        val gamesTotal = safeProfile.gamesPlayedTotal.coerceAtLeast(0)
        val winsTotal = safeProfile.gamesWonTotal.coerceAtLeast(0).coerceAtMost(gamesTotal.takeIf { it > 0 } ?: safeProfile.gamesWonTotal.coerceAtLeast(0))
        val games7d = safeProfile.gamesPlayed7d.coerceAtLeast(0)
        val wins7d = safeProfile.gamesWon7d.coerceAtLeast(0).coerceAtMost(games7d.takeIf { it > 0 } ?: safeProfile.gamesWon7d.coerceAtLeast(0))

        val effectiveGames = if (useWeeklyStats) games7d else gamesTotal
        val effectiveWins = if (useWeeklyStats) wins7d else winsTotal
        val winRate = if (effectiveGames <= 0) 0 else ((effectiveWins * 100.0) / effectiveGames.toDouble()).toInt().coerceIn(0, 100)
        val favGameLabel = formatFavoriteGame(safeProfile.favoriteGame)

        val chatDays = elapsedWholeDays(safeProfile.lastChatSentAtMs, nowMs)
        val gameDays = elapsedWholeDays(safeProfile.lastGamePlayedAtMs, nowMs)

        var out = text
        out = applyDaysToken(
            input = out,
            lastTsMs = safeProfile.lastChatSentAtMs,
            days = chatDays,
            inPhraseRegex = CHAT_DAYS_IN_PHRASE_REGEX,
            phraseRegex = CHAT_DAYS_PHRASE_REGEX,
            slashRegex = CHAT_DAYS_SLASH_REGEX,
            braceRegex = CHAT_DAYS_BRACE_REGEX
        )
        out = applyDaysToken(
            input = out,
            lastTsMs = safeProfile.lastGamePlayedAtMs,
            days = gameDays,
            inPhraseRegex = GAME_DAYS_IN_PHRASE_REGEX,
            phraseRegex = GAME_DAYS_PHRASE_REGEX,
            slashRegex = GAME_DAYS_SLASH_REGEX,
            braceRegex = GAME_DAYS_BRACE_REGEX
        )

        out = NAME_SLASH_REGEX.replace(out, Regex.escapeReplacement(resolvedFullName))
        out = NAME_BRACE_REGEX.replace(out, Regex.escapeReplacement(resolvedFullName))
        out = FIRST_NAME_SLASH_REGEX.replace(out, Regex.escapeReplacement(resolvedFirstName))
        out = FIRST_NAME_BRACE_REGEX.replace(out, Regex.escapeReplacement(resolvedFirstName))

        out = GAMES_7D_SLASH_REGEX.replace(out, games7d.toString())
        out = GAMES_7D_BRACE_REGEX.replace(out, games7d.toString())
        out = GAMES_SLASH_REGEX.replace(out, effectiveGames.toString())
        out = GAMES_BRACE_REGEX.replace(out, effectiveGames.toString())

        out = WINS_7D_SLASH_REGEX.replace(out, wins7d.toString())
        out = WINS_7D_BRACE_REGEX.replace(out, wins7d.toString())
        out = WINS_SLASH_REGEX.replace(out, effectiveWins.toString())
        out = WINS_BRACE_REGEX.replace(out, effectiveWins.toString())

        out = WIN_RATE_SLASH_REGEX.replace(out, "$winRate%")
        out = WIN_RATE_BRACE_REGEX.replace(out, "$winRate%")

        out = FAV_GAME_SLASH_REGEX.replace(out, Regex.escapeReplacement(favGameLabel))
        out = FAV_GAME_BRACE_REGEX.replace(out, Regex.escapeReplacement(favGameLabel))

        return out
    }

    private fun elapsedWholeDays(lastTsMs: Long, nowMs: Long): Long {
        if (lastTsMs <= 0L || nowMs <= lastTsMs) return 0L
        return (nowMs - lastTsMs) / DAY_MS
    }

    private fun applyDaysToken(
        input: String,
        lastTsMs: Long,
        days: Long,
        inPhraseRegex: Regex,
        phraseRegex: Regex,
        slashRegex: Regex,
        braceRegex: Regex
    ): String {
        val result = if (lastTsMs <= 0L) {
            var tmp = inPhraseRegex.replace(input, "in a while")
            tmp = phraseRegex.replace(tmp, "a while")
            tmp = slashRegex.replace(tmp, "a while")
            braceRegex.replace(tmp, "a while")
        } else if (days <= 0L) {
            var tmp = inPhraseRegex.replace(input, "today")
            tmp = phraseRegex.replace(tmp, "less than a day")
            tmp = slashRegex.replace(tmp, "today")
            braceRegex.replace(tmp, "today")
        } else if (days == 1L) {
            var tmp = phraseRegex.replace(input, "1 day")
            tmp = slashRegex.replace(tmp, "1")
            braceRegex.replace(tmp, "1")
        } else {
            val d = days.toString()
            var tmp = phraseRegex.replace(input, "$d days")
            tmp = slashRegex.replace(tmp, d)
            braceRegex.replace(tmp, d)
        }
        return result
    }

    /**
     * Computes `yyyy-MM-dd` in IST (or the supplied timezone offset in minutes).
     */
    fun istDateString(epochMs: Long, timezoneOffsetMin: Int = IST_OFFSET_MIN): String {
        val offset = zoneOffsetFromMinutes(timezoneOffsetMin)
        return Instant.ofEpochMilli(epochMs).atOffset(offset).toLocalDate().format(IST_DATE_FMT)
    }

    /**
     * Computes the next run epoch ms using strict IST (UTC+5:30) calendar arithmetic,
     * including week wrap-around (Mon=1..Sun=7) and Dec 31 -> Jan 1 year rollover.
     */
    fun computeNextRunAtMs(schedule: NotificationSchedule, fromMs: Long): Long {
        val hour = schedule.istHour.coerceIn(0, 23)
        val minute = schedule.istMinute.coerceIn(0, 59)
        val interval = schedule.intervalValue.coerceAtLeast(1).toLong()
        val time = LocalTime.of(hour, minute)
        val fromZdt = Instant.ofEpochMilli(fromMs).atZone(IST_ZONE)

        return when (schedule.frequencyEnum) {
            ScheduleFrequency.ONE_TIME -> {
                val parsedDate = runCatching {
                    val trimmed = schedule.oneTimeDateIst.trim()
                    if (trimmed.isNotEmpty()) LocalDate.parse(trimmed, IST_DATE_FMT) else null
                }.getOrNull()
                if (parsedDate != null) {
                    val targetMs = parsedDate.atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
                    if (targetMs <= fromMs && schedule.lastSentAtMs > 0L) 0L else targetMs
                } else {
                    val todayCandidate = fromZdt.toLocalDate().atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
                    if (todayCandidate > fromMs) {
                        todayCandidate
                    } else {
                        fromZdt.toLocalDate().plusDays(1L).atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
                    }
                }
            }

            ScheduleFrequency.DAILY -> {
                val todayCandidate = fromZdt.toLocalDate().atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
                if (todayCandidate > fromMs) {
                    todayCandidate
                } else {
                    fromZdt.toLocalDate().plusDays(1L).atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
                }
            }

            ScheduleFrequency.REPETITIVE_HOURS -> {
                var candidate = if (schedule.lastSentAtMs > 0L) {
                    Instant.ofEpochMilli(schedule.lastSentAtMs)
                        .atZone(IST_ZONE)
                        .withSecond(0)
                        .withNano(0)
                        .plusHours(interval)
                } else {
                    fromZdt.withMinute(minute).withSecond(0).withNano(0)
                }
                while (candidate.toInstant().toEpochMilli() <= fromMs) {
                    candidate = candidate.plusHours(interval)
                }
                candidate.toInstant().toEpochMilli()
            }

            ScheduleFrequency.REPETITIVE_DAYS -> {
                var candidateDate = if (schedule.lastSentAtMs > 0L) {
                    Instant.ofEpochMilli(schedule.lastSentAtMs).atZone(IST_ZONE).toLocalDate().plusDays(interval)
                } else {
                    fromZdt.toLocalDate()
                }
                var candidateMs = candidateDate.atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
                while (candidateMs <= fromMs) {
                    candidateDate = candidateDate.plusDays(interval)
                    candidateMs = candidateDate.atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
                }
                candidateMs
            }

            ScheduleFrequency.WEEKLY -> {
                val validDays = schedule.daysOfWeek
                    .filter { it in 1..7 }
                    .distinct()
                    .sorted()
                    .ifEmpty { listOf(fromZdt.dayOfWeek.value) }
                    .toSet()

                for (offset in 0L..7L) {
                    val date = fromZdt.toLocalDate().plusDays(offset)
                    if (date.dayOfWeek.value in validDays) {
                        val candidateMs = date.atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
                        if (candidateMs > fromMs) return candidateMs
                    }
                }
                fromZdt.toLocalDate().plusDays(7L).atTime(time).atZone(IST_ZONE).toInstant().toEpochMilli()
            }
        }
    }

    /**
     * Checks whether `epochMs` falls inside the user's quiet hours window in their local offset.
     * Correctly handles overnight wrap-around windows (e.g. 22:30 -> 07:00 IST), the user toggle,
     * and the explicit override flag used by New Year / urgent broadcasts.
     */
    fun isInQuietHours(
        profile: UserNotificationProfile,
        epochMs: Long,
        allowDuringQuietHours: Boolean = false
    ): Boolean {
        if (allowDuringQuietHours || !profile.quietHoursEnabled) return false
        val localTime = Instant.ofEpochMilli(epochMs)
            .atOffset(zoneOffsetFromMinutes(profile.timezoneOffsetMin))
            .toLocalTime()
        val currentMin = localTime.hour * 60 + localTime.minute
        val startMin = profile.quietHoursStartHour.coerceIn(0, 23) * 60 +
            profile.quietHoursStartMinute.coerceIn(0, 59)
        val endMin = profile.quietHoursEndHour.coerceIn(0, 23) * 60

        if (startMin == endMin) return false
        return if (startMin < endMin) {
            currentMin in startMin until endMin
        } else {
            currentMin >= startMin || currentMin < endMin
        }
    }

    /**
     * Returns true during the New Year celebration window (Dec 31 23:45 through Jan 1 00:30 local time).
     */
    fun isNewYearOverrideWindow(epochMs: Long, timezoneOffsetMin: Int = IST_OFFSET_MIN): Boolean {
        val local = Instant.ofEpochMilli(epochMs).atOffset(zoneOffsetFromMinutes(timezoneOffsetMin))
        val month = local.monthValue
        val day = local.dayOfMonth
        val mins = local.hour * 60 + local.minute
        return (month == 12 && day == 31 && mins >= 23 * 60 + 45) ||
            (month == 1 && day == 1 && mins <= 30)
    }

    /**
     * Checks daily auto-notification cap (resetting on a new IST date), quiet hours,
     * and per-category user preferences.
     */
    fun canSendAutoNotification(
        profile: UserNotificationProfile,
        epochMs: Long,
        dailyCap: Int,
        allowDuringQuietHours: Boolean = false,
        category: SmartNotificationCategory = SmartNotificationCategory.FUN_EVENTS
    ): Boolean {
        val categoryAllowed = when (category) {
            SmartNotificationCategory.MORNING -> profile.enableMorningGreeting
            SmartNotificationCategory.FUN_EVENTS -> profile.enableFunAndSeasonal
            SmartNotificationCategory.ACTIVITY_STATS -> profile.enableActivityNudges
            SmartNotificationCategory.ADMIN_BROADCAST -> true
        }
        if (!categoryAllowed) return false

        val todayIst = istDateString(epochMs, profile.timezoneOffsetMin)
        val countToday = if (profile.dailyAutoDateIst == todayIst) profile.dailyAutoCount.coerceAtLeast(0) else 0
        if (countToday >= dailyCap.coerceAtLeast(0)) return false

        if (isInQuietHours(profile, epochMs, allowDuringQuietHours)) return false
        return true
    }

    /**
     * Computes a stable 16-hex-character SHA-256 hash of normalized title + body for deduplication.
     */
    fun computeNotificationHash(title: String, body: String): String {
        val normalized = "${title.trim().lowercase(Locale.US)}|${body.trim().lowercase(Locale.US)}"
            .replace(WHITESPACE_REGEX, " ")
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(16)
        for (i in 0 until 8) {
            sb.append(String.format(Locale.US, "%02x", digest[i].toInt() and 0xFF))
        }
        return sb.toString()
    }

    fun isDuplicateHash(hash: String, recentHashes: List<String>): Boolean {
        if (hash.isBlank()) return false
        return recentHashes.any { it.equals(hash.trim(), ignoreCase = true) }
    }

    fun appendRecentHash(
        recentHashes: List<String>,
        hash: String,
        maxSize: Int = DEFAULT_MAX_RECENT_HASHES
    ): List<String> {
        val clean = hash.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return recentHashes.takeLast(maxSize.coerceAtLeast(1))
        val limit = maxSize.coerceAtLeast(1)
        val deduped = recentHashes
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() && it != clean }
        return (deduped + clean).takeLast(limit)
    }

    /**
     * Selects the smartest afternoon nudge angle based on recent chat, game, and weekly activity.
     */
    fun pickSmartNudgeAngle(
        profile: UserNotificationProfile,
        nowMs: Long,
        inactivityThresholdDays: Int = 2
    ): SmartNudgeAngle {
        val thresholdMs = inactivityThresholdDays.coerceAtLeast(1).toLong() * DAY_MS
        val chatInactive = (profile.lastChatSentAtMs > 0L && (nowMs - profile.lastChatSentAtMs) >= thresholdMs) ||
            (profile.lastChatSentAtMs == 0L && profile.lastAppOpenAtMs > 0L && (nowMs - profile.lastAppOpenAtMs) >= thresholdMs)
        if (chatInactive) return SmartNudgeAngle.INACTIVE_CHAT

        val gameInactive = profile.lastGamePlayedAtMs > 0L && (nowMs - profile.lastGamePlayedAtMs) >= thresholdMs
        if (gameInactive) return SmartNudgeAngle.INACTIVE_GAME

        if (profile.gamesPlayed7d >= 2) return SmartNudgeAngle.WEEKLY_STATS
        return SmartNudgeAngle.FUN_JOKE
    }

    private fun zoneOffsetFromMinutes(offsetMinutes: Int): ZoneOffset {
        val clamped = offsetMinutes.coerceIn(-18 * 60, 18 * 60)
        return ZoneOffset.ofTotalSeconds(clamped * 60)
    }
}
