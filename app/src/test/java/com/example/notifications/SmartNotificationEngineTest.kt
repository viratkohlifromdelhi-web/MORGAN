package com.example.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class SmartNotificationEngineTest {

    private fun istMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, SmartNotificationEngine.IST_ZONE)
            .toInstant()
            .toEpochMilli()

    // -------------------------------------------------------------------------
    // Template Resolution Tests
    // -------------------------------------------------------------------------

    @Test
    fun resolveTemplate_replacesAllSlashAndBraceTokensCaseInsensitively() {
        val nowMs = istMs(2026, 12, 30, 12, 0)
        val profile = UserNotificationProfile(
            firstName = "Aarav",
            lastChatSentAtMs = nowMs - 3L * SmartNotificationEngine.DAY_MS,
            lastGamePlayedAtMs = nowMs - 5L * SmartNotificationEngine.DAY_MS,
            gamesPlayedTotal = 25,
            gamesWonTotal = 16,
            gamesPlayed7d = 7,
            gamesWon7d = 5,
            favoriteGame = "CHESS"
        )

        val slashTemplate =
            "Hi /NAME (/first_name)! Games: /games (/GAMES_7D wk), Wins: /wins, Rate: /win_rate, Fav: /fav_game, Chat: /chat_days days, Game: /game_days days."
        val slashResult = SmartNotificationEngine.resolveTemplate(
            text = slashTemplate,
            fullName = "Aarav Mehta",
            profile = profile,
            nowMs = nowMs
        )
        assertEquals(
            "Hi Aarav Mehta (Aarav)! Games: 25 (7 wk), Wins: 16, Rate: 64%, Fav: Chess, Chat: 3 days, Game: 5 days.",
            slashResult
        )

        val braceTemplate =
            "Hey {{ NAME }} ({{first_name}})! {{games_played}} total, {{GAMES_7D}} wk, {{wins}} wins, {{win_rate}} in {{favorite_game}}, {{days_since_chat}} days, {{days_since_game}} days."
        val braceResult = SmartNotificationEngine.resolveTemplate(
            text = braceTemplate,
            fullName = "Aarav Mehta",
            profile = profile,
            nowMs = nowMs
        )
        assertEquals(
            "Hey Aarav Mehta (Aarav)! 25 total, 7 wk, 16 wins, 64% in Chess, 3 days, 5 days.",
            braceResult
        )
    }

    @Test
    fun resolveTemplate_weeklyStatsModeUses7DayCountersForGamesWinsAndRate() {
        val nowMs = istMs(2026, 12, 30, 12, 0)
        val profile = UserNotificationProfile(
            firstName = "Priya",
            gamesPlayedTotal = 40,
            gamesWonTotal = 10,
            gamesPlayed7d = 4,
            gamesWon7d = 3,
            favoriteGame = "SNAKES_AND_LADDERS"
        )

        val out = SmartNotificationEngine.resolveTemplate(
            text = "/first_name: {{games_played}} played, /wins won (/win_rate) in /fav_game",
            fullName = "Priya Nair",
            profile = profile,
            nowMs = nowMs,
            useWeeklyStats = true
        )
        assertEquals("Priya: 4 played, 3 won (75%) in Snakes & Ladders", out)
    }

    @Test
    fun resolveTemplate_handlesMissingBlankNullZeroAndPreservesUrls() {
        val nowMs = istMs(2026, 12, 30, 12, 0)
        val emptyProfile = UserNotificationProfile(
            firstName = "",
            lastChatSentAtMs = 0L,
            lastGamePlayedAtMs = 0L,
            gamesPlayedTotal = 0,
            gamesWonTotal = 0,
            gamesPlayed7d = 0,
            gamesWon7d = 0,
            favoriteGame = "null"
        )

        val out = SmartNotificationEngine.resolveTemplate(
            text = "Yo /name (/first_name)! /games games, /wins wins, /win_rate, /fav_game. Quiet for /chat_days days and in /game_days days. See https://morgan.app/name",
            fullName = "   ",
            profile = emptyProfile,
            nowMs = nowMs
        )
        assertFalse("Should not contain 'null': $out", out.contains("null", ignoreCase = true))
        assertFalse("Should not contain 'undefined': $out", out.contains("undefined", ignoreCase = true))
        assertFalse("Should not contain '0 days': $out", out.contains("0 days", ignoreCase = true))
        assertTrue("Expected Friend fallback: $out", out.contains("Yo Friend (Friend)!"))
        assertTrue("Expected safe 0% win rate: $out", out.contains("0 games, 0 wins, 0%, Ludo."))
        assertTrue("Expected natural fallback phrasing: $out", out.contains("Quiet for a while and in a while."))
        assertTrue("Expected URL path left intact: $out", out.endsWith("https://morgan.app/name"))

        val literalNull = SmartNotificationEngine.resolveTemplate(
            text = "Hi /name {{first_name}} {{favorite_game}}",
            fullName = "undefined",
            profile = null,
            nowMs = nowMs
        )
        assertEquals("Hi Friend Friend Ludo", literalNull)
    }

    @Test
    fun resolveTemplate_sameDayAndSingleDayNeverProduceZeroDays() {
        val nowMs = istMs(2026, 12, 30, 18, 0)
        val sameDayProfile = UserNotificationProfile(
            firstName = "Kabir",
            lastChatSentAtMs = nowMs - 3L * SmartNotificationEngine.HOUR_MS,
            lastGamePlayedAtMs = nowMs - 1L * SmartNotificationEngine.DAY_MS - SmartNotificationEngine.HOUR_MS
        )

        val out = SmartNotificationEngine.resolveTemplate(
            text = "Chat: /chat_days days | In: in /chat_days days | Solo: /chat_days | Game: /game_days days",
            fullName = "Kabir Sharma",
            profile = sameDayProfile,
            nowMs = nowMs
        )
        assertFalse("Should never output '0 days': $out", out.contains("0 days", ignoreCase = true))
        assertEquals("Chat: less than a day | In: today | Solo: today | Game: 1 day", out)
    }

    @Test
    fun formatFavoriteGame_mapsAllSupportedMorganGames() {
        assertEquals("Ludo", SmartNotificationEngine.formatFavoriteGame("LUDO"))
        assertEquals("Chess", SmartNotificationEngine.formatFavoriteGame("chess"))
        assertEquals("Tic Tac Toe", SmartNotificationEngine.formatFavoriteGame("TTT"))
        assertEquals("Tic Tac Toe", SmartNotificationEngine.formatFavoriteGame("tic_tac_toe"))
        assertEquals("Snakes & Ladders", SmartNotificationEngine.formatFavoriteGame("SNAKES"))
        assertEquals("Dots & Boxes", SmartNotificationEngine.formatFavoriteGame("DOTS_AND_BOXES"))
        assertEquals("Strike Pitch", SmartNotificationEngine.formatFavoriteGame("STRIKEPITCH"))
    }

    // -------------------------------------------------------------------------
    // IST Scheduling & Year Rollover Tests
    // -------------------------------------------------------------------------

    @Test
    fun istDateString_rollsOverAtUtc1830ToNextIstDate() {
        // 2026-12-31 18:29 UTC == 2026-12-31 23:59 IST
        val beforeMidnightIst = istMs(2026, 12, 31, 23, 59)
        // 2026-12-31 18:30 UTC == 2027-01-01 00:00 IST
        val atMidnightIst = istMs(2027, 1, 1, 0, 0)

        assertEquals("2026-12-31", SmartNotificationEngine.istDateString(beforeMidnightIst))
        assertEquals("2027-01-01", SmartNotificationEngine.istDateString(atMidnightIst))
    }

    @Test
    fun computeNextRunAtMs_oneTimeHandlesFutureNewYearAndCompletedPast() {
        val nyeSchedule = NotificationSchedule(
            frequency = ScheduleFrequency.ONE_TIME.wire,
            oneTimeDateIst = "2027-01-01",
            istHour = 0,
            istMinute = 0
        )
        val beforeNye = istMs(2026, 12, 31, 22, 15)
        assertEquals(istMs(2027, 1, 1, 0, 0), SmartNotificationEngine.computeNextRunAtMs(nyeSchedule, beforeNye))

        val alreadySentAfter = nyeSchedule.copy(lastSentAtMs = istMs(2027, 1, 1, 0, 1))
        assertEquals(0L, SmartNotificationEngine.computeNextRunAtMs(alreadySentAfter, istMs(2027, 1, 1, 0, 5)))
    }

    @Test
    fun computeNextRunAtMs_dailyRollsOverDec31ToJan1() {
        val morning = NotificationSchedule(
            frequency = ScheduleFrequency.DAILY.wire,
            istHour = 8,
            istMinute = 0
        )

        val dec31Early = istMs(2026, 12, 31, 7, 30)
        assertEquals(istMs(2026, 12, 31, 8, 0), SmartNotificationEngine.computeNextRunAtMs(morning, dec31Early))

        val dec31Late = istMs(2026, 12, 31, 8, 0)
        assertEquals(istMs(2027, 1, 1, 8, 0), SmartNotificationEngine.computeNextRunAtMs(morning, dec31Late))
    }

    @Test
    fun computeNextRunAtMs_repetitiveHoursAndDaysRespectIntervalAndYearRollover() {
        val every6Hours = NotificationSchedule(
            frequency = ScheduleFrequency.REPETITIVE_HOURS.wire,
            intervalValue = 6,
            istMinute = 30,
            lastSentAtMs = istMs(2026, 12, 31, 20, 30)
        )
        val afterLast = istMs(2026, 12, 31, 21, 0)
        assertEquals(
            istMs(2027, 1, 1, 2, 30),
            SmartNotificationEngine.computeNextRunAtMs(every6Hours, afterLast)
        )

        val every2Days = NotificationSchedule(
            frequency = ScheduleFrequency.REPETITIVE_DAYS.wire,
            intervalValue = 2,
            istHour = 17,
            istMinute = 0,
            lastSentAtMs = istMs(2026, 12, 30, 17, 0)
        )
        assertEquals(
            istMs(2027, 1, 1, 17, 0),
            SmartNotificationEngine.computeNextRunAtMs(every2Days, istMs(2026, 12, 31, 12, 0))
        )
    }

    @Test
    fun computeNextRunAtMs_weeklyWrapsAroundMonToSunAndAcrossNewYear() {
        // 2026-12-30 is Wednesday (3), 2026-12-31 is Thursday (4), 2027-01-01 is Friday (5),
        // 2027-01-02 is Saturday (6), 2027-01-03 is Sunday (7), 2027-01-04 is Monday (1).
        val weekend = NotificationSchedule(
            frequency = ScheduleFrequency.WEEKLY.wire,
            daysOfWeek = listOf(6, 7),
            istHour = 18,
            istMinute = 0
        )
        assertEquals(
            istMs(2027, 1, 2, 18, 0),
            SmartNotificationEngine.computeNextRunAtMs(weekend, istMs(2026, 12, 31, 20, 0))
        )
        // After Sunday 18:00 IST -> wraps to next Saturday 2027-01-09 18:00 IST
        assertEquals(
            istMs(2027, 1, 9, 18, 0),
            SmartNotificationEngine.computeNextRunAtMs(weekend, istMs(2027, 1, 3, 18, 0))
        )

        val mondayOnly = NotificationSchedule(
            frequency = ScheduleFrequency.WEEKLY.wire,
            daysOfWeek = listOf(1),
            istHour = 9,
            istMinute = 15
        )
        // Sunday 2027-01-03 10:00 IST -> wraps cleanly to Monday 2027-01-04 09:15 IST
        assertEquals(
            istMs(2027, 1, 4, 9, 15),
            SmartNotificationEngine.computeNextRunAtMs(mondayOnly, istMs(2027, 1, 3, 10, 0))
        )
    }

    // -------------------------------------------------------------------------
    // Anti-Spam, Quiet Hours, Toggle, and Deduplication Tests
    // -------------------------------------------------------------------------

    @Test
    fun quietHours_handlesOvernightWindowToggleAndNewYearOverride() {
        val profile = UserNotificationProfile(
            quietHoursEnabled = true,
            quietHoursStartHour = 22,
            quietHoursStartMinute = 30,
            quietHoursEndHour = 7
        )

        assertFalse(SmartNotificationEngine.isInQuietHours(profile, istMs(2026, 12, 31, 22, 29)))
        assertTrue(SmartNotificationEngine.isInQuietHours(profile, istMs(2026, 12, 31, 22, 30)))
        assertTrue(SmartNotificationEngine.isInQuietHours(profile, istMs(2027, 1, 1, 0, 0)))
        assertTrue(SmartNotificationEngine.isInQuietHours(profile, istMs(2027, 1, 1, 6, 59)))
        assertFalse(SmartNotificationEngine.isInQuietHours(profile, istMs(2027, 1, 1, 7, 0)))

        // New Year / explicit override bypasses quiet hours
        assertFalse(
            SmartNotificationEngine.isInQuietHours(
                profile = profile,
                epochMs = istMs(2027, 1, 1, 0, 0),
                allowDuringQuietHours = true
            )
        )
        assertTrue(SmartNotificationEngine.isNewYearOverrideWindow(istMs(2026, 12, 31, 23, 50)))
        assertTrue(SmartNotificationEngine.isNewYearOverrideWindow(istMs(2027, 1, 1, 0, 20)))
        assertFalse(SmartNotificationEngine.isNewYearOverrideWindow(istMs(2027, 1, 1, 1, 0)))

        // Disabled toggle disables quiet hours suppression
        val noQuiet = profile.copy(quietHoursEnabled = false)
        assertFalse(SmartNotificationEngine.isInQuietHours(noQuiet, istMs(2027, 1, 1, 2, 0)))
    }

    @Test
    fun canSendAutoNotification_enforcesDailyCapIstRolloverQuietHoursAndToggles() {
        val dec31Day = istMs(2026, 12, 31, 16, 30)
        val dec31Night = istMs(2026, 12, 31, 23, 55)
        val jan1Morning = istMs(2027, 1, 1, 8, 0)

        val cappedToday = UserNotificationProfile(
            dailyAutoCount = 3,
            dailyAutoDateIst = "2026-12-31"
        )
        // Cap of 3 blocks a 4th auto-notification on the same IST date
        assertFalse(
            SmartNotificationEngine.canSendAutoNotification(
                profile = cappedToday,
                epochMs = dec31Day,
                dailyCap = 3,
                category = SmartNotificationCategory.FUN_EVENTS
            )
        )
        // Rolling over to 2027-01-01 resets the cap cleanly
        assertTrue(
            SmartNotificationEngine.canSendAutoNotification(
                profile = cappedToday,
                epochMs = jan1Morning,
                dailyCap = 3,
                category = SmartNotificationCategory.MORNING
            )
        )

        // Quiet hours suppress unless allowDuringQuietHours=true
        val freshProfile = UserNotificationProfile(dailyAutoCount = 1, dailyAutoDateIst = "2026-12-31")
        assertFalse(
            SmartNotificationEngine.canSendAutoNotification(
                profile = freshProfile,
                epochMs = dec31Night,
                dailyCap = 3,
                allowDuringQuietHours = false,
                category = SmartNotificationCategory.FUN_EVENTS
            )
        )
        assertTrue(
            SmartNotificationEngine.canSendAutoNotification(
                profile = freshProfile,
                epochMs = dec31Night,
                dailyCap = 3,
                allowDuringQuietHours = true,
                category = SmartNotificationCategory.FUN_EVENTS
            )
        )

        // Individual category toggles
        val mutedAllAuto = UserNotificationProfile(
            enableMorningGreeting = false,
            enableFunAndSeasonal = false,
            enableActivityNudges = false
        )
        assertFalse(SmartNotificationEngine.canSendAutoNotification(mutedAllAuto, jan1Morning, 3, false, SmartNotificationCategory.MORNING))
        assertFalse(SmartNotificationEngine.canSendAutoNotification(mutedAllAuto, jan1Morning, 3, false, SmartNotificationCategory.FUN_EVENTS))
        assertFalse(SmartNotificationEngine.canSendAutoNotification(mutedAllAuto, jan1Morning, 3, false, SmartNotificationCategory.ACTIVITY_STATS))
        assertTrue(SmartNotificationEngine.canSendAutoNotification(mutedAllAuto, jan1Morning, 3, false, SmartNotificationCategory.ADMIN_BROADCAST))
    }

    @Test
    fun recentHashes_deduplicatesNormalizedCopyAndPrunesToMax20() {
        val h1 = SmartNotificationEngine.computeNotificationHash("  Good Morning! ", "Fresh   day")
        val h2 = SmartNotificationEngine.computeNotificationHash("good morning!", "fresh day")
        val h3 = SmartNotificationEngine.computeNotificationHash("Different", "Body")
        assertEquals(h1, h2)
        assertEquals(16, h1.length)
        assertNotEquals(h1, h3)

        var history = emptyList<String>()
        for (i in 1..25) {
            val h = SmartNotificationEngine.computeNotificationHash("Title $i", "Body $i")
            history = SmartNotificationEngine.appendRecentHash(history, h)
        }
        assertEquals(20, history.size)
        val firstHash = SmartNotificationEngine.computeNotificationHash("Title 1", "Body 1")
        val fifthHash = SmartNotificationEngine.computeNotificationHash("Title 5", "Body 5")
        val sixthHash = SmartNotificationEngine.computeNotificationHash("Title 6", "Body 6")
        val lastHash = SmartNotificationEngine.computeNotificationHash("Title 25", "Body 25")

        assertFalse(SmartNotificationEngine.isDuplicateHash(firstHash, history))
        assertFalse(SmartNotificationEngine.isDuplicateHash(fifthHash, history))
        assertTrue(SmartNotificationEngine.isDuplicateHash(sixthHash, history))
        assertTrue(SmartNotificationEngine.isDuplicateHash(lastHash.uppercase(), history))

        // Re-appending an existing hash moves it to tail without duplicating or growing past 20
        val reappended = SmartNotificationEngine.appendRecentHash(history, sixthHash)
        assertEquals(20, reappended.size)
        assertEquals(sixthHash, reappended.last())
    }

    // -------------------------------------------------------------------------
    // Smart Nudge Angle Selection Tests
    // -------------------------------------------------------------------------

    @Test
    fun pickSmartNudgeAngle_coversAllFourBehavioralOutcomes() {
        val nowMs = istMs(2026, 12, 30, 16, 30)

        val inactiveChat = UserNotificationProfile(
            lastChatSentAtMs = nowMs - 3L * SmartNotificationEngine.DAY_MS,
            lastGamePlayedAtMs = nowMs - 4L * SmartNotificationEngine.DAY_MS,
            gamesPlayed7d = 5
        )
        assertEquals(SmartNudgeAngle.INACTIVE_CHAT, SmartNotificationEngine.pickSmartNudgeAngle(inactiveChat, nowMs, 2))

        val inactiveGame = UserNotificationProfile(
            lastChatSentAtMs = nowMs - 2L * SmartNotificationEngine.HOUR_MS,
            lastGamePlayedAtMs = nowMs - 3L * SmartNotificationEngine.DAY_MS,
            gamesPlayed7d = 4
        )
        assertEquals(SmartNudgeAngle.INACTIVE_GAME, SmartNotificationEngine.pickSmartNudgeAngle(inactiveGame, nowMs, 2))

        val weeklyStats = UserNotificationProfile(
            lastChatSentAtMs = nowMs - 2L * SmartNotificationEngine.HOUR_MS,
            lastGamePlayedAtMs = nowMs - 5L * SmartNotificationEngine.HOUR_MS,
            gamesPlayed7d = 2
        )
        assertEquals(SmartNudgeAngle.WEEKLY_STATS, SmartNotificationEngine.pickSmartNudgeAngle(weeklyStats, nowMs, 2))

        val funJoke = UserNotificationProfile(
            lastChatSentAtMs = nowMs - 2L * SmartNotificationEngine.HOUR_MS,
            lastGamePlayedAtMs = nowMs - 5L * SmartNotificationEngine.HOUR_MS,
            gamesPlayed7d = 1
        )
        assertEquals(SmartNudgeAngle.FUN_JOKE, SmartNotificationEngine.pickSmartNudgeAngle(funJoke, nowMs, 2))

        // App opened > 2 days ago with zero chat history also nudges chat
        val neverChattedStale = UserNotificationProfile(
            lastChatSentAtMs = 0L,
            lastAppOpenAtMs = nowMs - 3L * SmartNotificationEngine.DAY_MS
        )
        assertEquals(SmartNudgeAngle.INACTIVE_CHAT, SmartNotificationEngine.pickSmartNudgeAngle(neverChattedStale, nowMs, 2))
    }

    // -------------------------------------------------------------------------
    // Wire Enum Contract Tests
    // -------------------------------------------------------------------------

    @Test
    fun wireEnums_roundTripKnownValuesAndFallbackSafely() {
        SmartNotificationBadgeIcon.entries.forEach { icon ->
            assertEquals(icon, SmartNotificationBadgeIcon.fromWire(icon.wire.lowercase()))
        }
        assertEquals(SmartNotificationBadgeIcon.SUN, SmartNotificationBadgeIcon.fromWire("unknown"))

        SmartNotificationCategory.entries.forEach { cat ->
            assertEquals(cat, SmartNotificationCategory.fromWire(cat.wire))
            assertEquals(cat, SmartNotificationCategory.fromChannelId(cat.channelId))
        }
        assertEquals(SmartNotificationCta.PLAY_LUDO, SmartNotificationCta.fromDeepLink("play_ludo"))
        assertEquals(SmartNotificationCta.VIEW_HISTORY, SmartNotificationCta.fromDeepLink("view_history"))
        assertEquals(SmartNotificationCta.OPEN_APP, SmartNotificationCta.fromDeepLink("invalid_route"))
    }
}
