package com.example.ui.components

import com.example.data.ChatRoom
import com.example.data.DjPlaybackStatus
import com.example.data.DjSourceType
import com.example.data.DjTrack
import com.example.data.InAppBannerKind
import com.example.data.InAppNotificationBanner
import com.example.data.ParticipantSummary
import com.example.data.SoloPlaybackState
import com.example.data.TypingMemberInfo
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphPreviewStateTest {

    private val me = "uid_me"

    private fun chat(
        id: String,
        name: String,
        lastText: String,
        unread: Int,
        tsMs: Long,
        muted: Boolean = false
    ): ChatRoom = ChatRoom(
        id = id,
        isGroup = false,
        participantIds = listOf(me, "uid_$id"),
        participantInfo = mapOf(
            "uid_$id" to ParticipantSummary(displayName = name, username = name.lowercase())
        ),
        lastMessageText = lastText,
        lastMessageSenderId = "uid_$id",
        lastMessageAt = Timestamp(tsMs / 1000L, 0),
        unreadCount = mapOf(me to unread),
        mutedBy = if (muted) listOf(me) else emptyList(),
        lastMessageTimestampMs = tsMs
    )

    @Test
    fun emptyInputs_returnsIdleFallback() {
        val feed = buildGlyphFeed(
            currentUserId = me,
            chats = emptyList(),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap()
        )
        assertEquals(1, feed.size)
        assertEquals(GlyphPattern.IDLE, feed.first().pattern)
        assertEquals("ALL CLEAR • NO NEW ALERTS", feed.first().headline)
        assertFalse(feed.first().isLiveRed)
    }

    @Test
    fun priorityOrder_matchesSpec() {
        val mutedChat = chat("muted", "MutedFriend", "Muted ping", unread = 2, tsMs = 900_000L, muted = true)
        val normalChat = chat("norm", "Aarav", "Hey!", unread = 1, tsMs = 500_000L, muted = false)
        val call = GlyphCallAlert(id = "c1", chatId = "call_chat", callerName = "Riya", isVideo = false, isMissed = true, timestampMs = 100L)
        val invite = InAppNotificationBanner(
            id = "inv1",
            kind = InAppBannerKind.CHESS_INVITE,
            title = "Kabir",
            body = "Join chess match",
            badgeLabel = "CHESS",
            roomCode = "CH42",
            timestampMs = 200L
        )
        val track = DjTrack(
            id = "t1",
            title = "Midnight Signal",
            subtitle = "Nothing",
            streamUrl = "https://example.com/a.mp3",
            sourceType = DjSourceType.VAULT
        )
        val feed = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(mutedChat, normalChat),
            lockedChatIds = emptySet(),
            typingByChatId = mapOf("typing_1" to listOf(TypingMemberInfo("u2", "Neha", 400L))),
            callAlerts = listOf(call),
            gameInviteBanners = listOf(invite),
            updateAlert = GlyphUpdateAlert(versionCode = 162, versionName = "2.35", notes = "Fixes"),
            soloMusicState = SoloPlaybackState(activeTrack = track, status = DjPlaybackStatus.PLAYING)
        )

        assertEquals(
            listOf(
                GlyphPattern.CALL_EVENT,
                GlyphPattern.GAME_INVITE,
                GlyphPattern.MESSAGE, // unmuted before muted
                GlyphPattern.MESSAGE, // muted
                GlyphPattern.TYPING,
                GlyphPattern.APP_UPDATE,
                GlyphPattern.AUDIO_PLAYING
            ),
            feed.map { it.pattern }
        )
        assertEquals(GlyphGameKind.CHESS, feed[1].gameKind)
        assertTrue(feed[2].eyebrow.contains("AARAV"))
        assertTrue(feed[3].isMuted)
    }

    @Test
    fun lockedChat_strictlyMasksMessageCallAndTyping() {
        val secretText = "My bank OTP is 984210"
        val lockedChat = chat("secret", "SecretContact", secretText, unread = 3, tsMs = 700_000L)
        val lockedCall = GlyphCallAlert(id = "lc1", chatId = "secret", callerName = "SecretContact", isMissed = true, timestampMs = 800_000L)
        val feed = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(lockedChat),
            lockedChatIds = setOf("secret"),
            typingByChatId = mapOf("secret" to listOf(TypingMemberInfo("u_s", "SecretContact", 900_000L))),
            callAlerts = listOf(lockedCall)
        )

        assertEquals(3, feed.size)
        feed.forEach { item ->
            assertTrue("Expected locked flag on ${item.pattern}", item.isLocked)
            assertFalse("Expected canMarkRead=false on locked ${item.pattern}", item.canMarkRead)
            assertEquals("LOCKED", item.eyebrow)
            assertFalse("Leaked secret text in headline", item.headline.contains(secretText))
            assertFalse("Leaked secret text in body", item.fullBody.contains(secretText))
            assertFalse("Leaked caller name in headline", item.headline.contains("SecretContact"))
            assertFalse("Leaked caller name in body", item.fullBody.contains("SecretContact"))
        }
        assertEquals(GlyphPattern.LOCKED_CALL, feed[0].pattern)
        assertEquals("MISSED CALL • TAP TO UNLOCK", feed[0].headline)
        assertEquals(GlyphPattern.LOCKED_MESSAGE, feed[1].pattern)
        assertEquals("NEW MESSAGE • TAP TO UNLOCK", feed[1].headline)
        assertEquals(GlyphPattern.TYPING, feed[2].pattern)
        assertEquals("TYPING • TAP TO UNLOCK", feed[2].headline)
    }

    @Test
    fun sessionDismissal_hidesAlertWithoutMutatingUnreadCount() {
        val unreadChat = chat("u1", "Maya", "See you at 8", unread = 4, tsMs = 600_000L)
        val initialFeed = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(unreadChat),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap()
        )
        assertEquals(1, initialFeed.size)
        val key = initialFeed.first().key

        val afterDismiss = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(unreadChat),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap(),
            dismissedKeys = setOf(key)
        )
        assertEquals(1, afterDismiss.size)
        assertEquals(GlyphPattern.IDLE, afterDismiss.first().pattern)
        // Original chat unread count must remain untouched
        assertEquals(4, unreadChat.unreadCountFor(me))
    }

    @Test
    fun unreadCap_limitsToEightNewest() {
        val many = (1..12).map { i ->
            chat("c$i", "User$i", "Msg $i", unread = 1, tsMs = i * 1000L)
        }
        val feed = buildGlyphFeed(
            currentUserId = me,
            chats = many,
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap()
        )
        assertEquals(8, feed.size)
        assertTrue(feed.first().eyebrow.contains("USER12"))
        assertTrue(feed.last().eyebrow.contains("USER5"))
    }

    @Test
    fun indexCycling_wrapsAroundCleanly() {
        assertEquals(1, nextGlyphIndex(0, 3))
        assertEquals(2, nextGlyphIndex(1, 3))
        assertEquals(0, nextGlyphIndex(2, 3))
        assertEquals(2, prevGlyphIndex(0, 3))
        assertEquals(1, prevGlyphIndex(2, 3))
        assertEquals(0, nextGlyphIndex(0, 1))
        assertEquals(0, prevGlyphIndex(0, 1))
    }

    @Test
    fun extractGreetingFirstName_normalHandleBlankAndLongCap() {
        assertEquals("ADITYA", extractGreetingFirstName("Aditya Sharma"))
        assertEquals("ROHAN", extractGreetingFirstName("@rohan "))
        assertEquals("ADITYA", extractGreetingFirstName("  Aditya,   Verma"))
        assertEquals("PLAYER", extractGreetingFirstName(""))
        assertEquals("PLAYER", extractGreetingFirstName("   "))
        assertEquals("PLAYER", extractGreetingFirstName(null))
        assertEquals("PLAYER", extractGreetingFirstName("@!!!"))
        assertEquals("VERYLONGFIRSTN", extractGreetingFirstName("VeryLongFirstNameHere"))
    }

    @Test
    fun greetingPhrasesFor_neverContainClockTimeOrDate() {
        val forbidden = listOf("am", "pm", "morning", "afternoon", "evening", "night", ":", "today", "clock", "date", "time", "2026")
        val names = listOf("Aditya", "@maya", "", "PLAYER")
        for (name in names) {
            val phrases = greetingPhrasesFor(name)
            assertTrue("Expected at least 4 greeting phrases", phrases.size >= 4)
            assertTrue(phrases.first().startsWith("HEY @"))
            phrases.forEach { phrase ->
                val tokens = phrase.lowercase().split(" ", "•", "?", "!")
                forbidden.forEach { banned ->
                    if (banned == ":") {
                        assertFalse("Found ':' in greeting phrase: $phrase", phrase.contains(':'))
                    } else {
                        assertFalse("Found forbidden term '$banned' in greeting phrase: $phrase", banned in tokens)
                    }
                }
            }
        }
        val item = buildGreetingGlyphItem("Aditya Sharma", phraseIndex = 0)
        assertEquals(GlyphPattern.GREETING, item.pattern)
        assertEquals("MORGAN • ONLINE", item.eyebrow)
        assertEquals("HEY @ADITYA • READY TO PLAY?", item.headline)
        assertFalse(item.canMarkRead)
    }

    @Test
    fun greetingTiming_showsDuringWindowAndInterruptsOnUrgentAlert() {
        val calmMsg = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(chat("c1", "Aarav", "Hey", unread = 1, tsMs = 1000L)),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap()
        )
        val urgentCall = buildGlyphFeed(
            currentUserId = me,
            chats = emptyList(),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap(),
            callAlerts = listOf(GlyphCallAlert(id = "c1", callerName = "Riya", isMissed = true, timestampMs = 2000L))
        )
        val urgentInvite = buildGlyphFeed(
            currentUserId = me,
            chats = emptyList(),
            lockedChatIds = emptySet(),
            typingByChatId = emptyMap(),
            gameInviteBanners = listOf(
                InAppNotificationBanner(
                    id = "i1",
                    kind = InAppBannerKind.LUDO_INVITE,
                    title = "Kabir",
                    body = "Join Ludo",
                    badgeLabel = "LUDO",
                    roomCode = "AB12"
                )
            )
        )

        val start = 10_000L
        assertTrue(shouldShowGlyphGreeting(true, false, start, start, calmMsg))
        assertTrue(shouldShowGlyphGreeting(true, false, start, start + GLYPH_GREETING_DURATION_MS - 1L, calmMsg))
        assertFalse(shouldShowGlyphGreeting(true, false, start, start + GLYPH_GREETING_DURATION_MS, calmMsg))
        assertFalse(shouldShowGlyphGreeting(false, false, start, start + 500L, calmMsg))
        assertFalse(shouldShowGlyphGreeting(true, true, start, start + 500L, calmMsg))
        // Urgent call or game invite interrupts greeting immediately
        assertFalse(shouldShowGlyphGreeting(true, false, start, start + 500L, urgentCall))
        assertFalse(shouldShowGlyphGreeting(true, false, start, start + 500L, urgentInvite))
    }

    @Test
    fun greetingReplayOnResume_triggersStrictlyAfterThirtySeconds() {
        assertFalse(shouldReplayGreetingOnResume(pausedAtMs = 0L, resumedAtMs = 60_000L))
        assertFalse(shouldReplayGreetingOnResume(pausedAtMs = 1_000L, resumedAtMs = 30_999L))
        assertFalse(shouldReplayGreetingOnResume(pausedAtMs = 1_000L, resumedAtMs = 31_000L))
        assertTrue(shouldReplayGreetingOnResume(pausedAtMs = 1_000L, resumedAtMs = 31_001L))
    }

    @Test
    fun glyphModeCycling_wrapsForwardAndBackwardAcrossAllSixModes() {
        assertEquals(
            listOf(
                GlyphMode.ALERTS,
                GlyphMode.MEDIA,
                GlyphMode.GAMES,
                GlyphMode.VOICE_REC,
                GlyphMode.UPLOADS,
                GlyphMode.QUICK_ACTIONS
            ),
            GlyphMode.entries
        )
        assertEquals(GlyphMode.MEDIA, nextGlyphMode(GlyphMode.ALERTS))
        assertEquals(GlyphMode.ALERTS, nextGlyphMode(GlyphMode.QUICK_ACTIONS))
        assertEquals(GlyphMode.QUICK_ACTIONS, prevGlyphMode(GlyphMode.ALERTS))
        assertEquals(GlyphMode.UPLOADS, prevGlyphMode(GlyphMode.QUICK_ACTIONS))
    }

    @Test
    fun resolveSmartGlyphMode_priorityAndManualPinAndAutoSwitchDisabled() {
        val callAlert = listOf(
            GlyphNotificationItem("call:1", GlyphPattern.CALL_EVENT, "MISSED", "Riya", isLiveRed = true)
        )
        val unreadAlert = listOf(
            GlyphNotificationItem("msg:1", GlyphPattern.MESSAGE, "AARAV", "Yo", isLiveRed = true)
        )
        val updateAlert = listOf(
            GlyphNotificationItem("update:163", GlyphPattern.APP_UPDATE, "UPDATE", "v2.35", isLiveRed = true)
        )
        val upload = GlyphUploadSnapshot(isUploading = true, progress = 0.42f, statusLabel = "Video note")
        val rec = GlyphVoiceRecSnapshot(isRecording = true, statusLabel = "REC")
        val inVoice = GlyphVoiceRecSnapshot(isInVoice = true, participantCount = 3)
        val myTurnGame = GlyphGameSnapshot(hasOngoingMatch = true, isMyTurn = true, gameKind = GlyphGameKind.TICTACTOE, roomCode = "TT99")
        val waitingGame = GlyphGameSnapshot(hasOngoingMatch = true, isMyTurn = false, gameKind = GlyphGameKind.LUDO, roomCode = "LD11")
        val playingMedia = GlyphMediaSnapshot(isActive = true, isPlaying = true, title = "Signal")

        // 1. Auto-switch disabled preserves current mode
        assertEquals(
            GlyphMode.QUICK_ACTIONS,
            resolveSmartGlyphMode(
                autoSwitchEnabled = false,
                currentMode = GlyphMode.QUICK_ACTIONS,
                manualPinUntilMs = 0L,
                nowMs = 50_000L,
                alertItems = callAlert,
                uploadSnapshot = upload
            )
        )

        // 2. 20s manual swipe pin respected before expiry, ignored at/after expiry
        val swipeTime = 100_000L
        val pinUntil = swipeTime + GLYPH_MANUAL_MODE_PIN_MS
        assertEquals(
            GlyphMode.MEDIA,
            resolveSmartGlyphMode(
                autoSwitchEnabled = true,
                currentMode = GlyphMode.MEDIA,
                manualPinUntilMs = pinUntil,
                nowMs = pinUntil - 1L,
                uploadSnapshot = upload
            )
        )
        assertEquals(
            GlyphMode.UPLOADS,
            resolveSmartGlyphMode(
                autoSwitchEnabled = true,
                currentMode = GlyphMode.MEDIA,
                manualPinUntilMs = pinUntil,
                nowMs = pinUntil,
                uploadSnapshot = upload
            )
        )

        // 3. Priority ladder checks
        assertEquals(GlyphMode.UPLOADS, resolveSmartGlyphMode(true, GlyphMode.ALERTS, 0L, 1L, callAlert, playingMedia, myTurnGame, rec, upload))
        assertEquals(GlyphMode.VOICE_REC, resolveSmartGlyphMode(true, GlyphMode.ALERTS, 0L, 1L, callAlert, playingMedia, myTurnGame, rec))
        assertEquals(GlyphMode.ALERTS, resolveSmartGlyphMode(true, GlyphMode.MEDIA, 0L, 1L, callAlert, playingMedia, myTurnGame))
        assertEquals(GlyphMode.GAMES, resolveSmartGlyphMode(true, GlyphMode.MEDIA, 0L, 1L, unreadAlert, playingMedia, myTurnGame))
        assertEquals(GlyphMode.ALERTS, resolveSmartGlyphMode(true, GlyphMode.MEDIA, 0L, 1L, unreadAlert, playingMedia, waitingGame, inVoice))
        assertEquals(GlyphMode.VOICE_REC, resolveSmartGlyphMode(true, GlyphMode.ALERTS, 0L, 1L, emptyList(), playingMedia, waitingGame, inVoice))
        assertEquals(GlyphMode.MEDIA, resolveSmartGlyphMode(true, GlyphMode.ALERTS, 0L, 1L, updateAlert, playingMedia, waitingGame))
        assertEquals(GlyphMode.UPLOADS, resolveSmartGlyphMode(true, GlyphMode.ALERTS, 0L, 1L, updateAlert, GlyphMediaSnapshot(), waitingGame))
        assertEquals(GlyphMode.GAMES, resolveSmartGlyphMode(true, GlyphMode.ALERTS, 0L, 1L, emptyList(), GlyphMediaSnapshot(), waitingGame))
        assertEquals(GlyphMode.ALERTS, resolveSmartGlyphMode(true, GlyphMode.GAMES, 0L, 1L))
    }

    @Test
    fun modePresenters_renderMediaGamesVoiceIdleUploadsAndQuickActions() {
        val media = buildMediaGlyphItem(GlyphMediaSnapshot(isActive = true, isPlaying = true, title = "Dot Matrix", subtitle = "DJ", source = "DJ"))
        assertEquals(GlyphPattern.MEDIA, media.pattern)
        assertTrue(media.eyebrow.contains("DJ"))
        assertTrue(media.headline.contains("Dot Matrix"))
        assertTrue(media.isLiveRed)

        val voiceIdle = buildVoiceRecGlyphItem(GlyphVoiceRecSnapshot())
        assertEquals("VOICE READY", voiceIdle.headline)
        assertFalse(voiceIdle.isLiveRed)

        val voiceLive = buildVoiceRecGlyphItem(GlyphVoiceRecSnapshot(isInVoice = true, participantCount = 3))
        assertTrue(voiceLive.headline.contains("3 LIVE"))
        assertTrue(voiceLive.isLiveRed)

        val uploadActive = buildUploadsGlyphItem(GlyphUploadSnapshot(isUploading = true, progress = 0.65f, statusLabel = "Uploading note"))
        assertEquals(GlyphPattern.UPLOAD, uploadActive.pattern)
        assertTrue(uploadActive.eyebrow.contains("65%"))
        assertTrue(uploadActive.isLiveRed)

        val uploadUpdate = buildUploadsGlyphItem(GlyphUploadSnapshot(updateAvailable = true, updateLabel = "v2.35 ready"))
        assertEquals(GlyphPattern.APP_UPDATE, uploadUpdate.pattern)
        assertEquals(GlyphActionTarget.OPEN_UPDATE, uploadUpdate.actionTarget)

        val quick = buildQuickActionsGlyphItem()
        assertEquals(GlyphPattern.QUICK_ACTIONS, quick.pattern)
        assertFalse(quick.canMarkRead)
    }

    @Test
    fun ticTacToe_gameKindAndBannerMappingAndGamesPresenter() {
        assertEquals("TTT", GlyphGameKind.TICTACTOE.label)
        assertEquals(GlyphGameKind.TICTACTOE, resolveGlyphGameKindForBannerName("TICTACTOE_INVITE"))
        assertEquals("TIC TAC TOE", glyphGameDisplayName(GlyphGameKind.TICTACTOE))

        val activeTtt = buildGamesGlyphItem(
            GlyphGameSnapshot(
                hasOngoingMatch = true,
                isMyTurn = true,
                gameKind = GlyphGameKind.TICTACTOE,
                roomCode = "TT55",
                roundBadge = "RD 4/10"
            )
        )
        assertEquals(GlyphPattern.TICTACTOE, activeTtt.pattern)
        assertEquals(GlyphGameKind.TICTACTOE, activeTtt.gameKind)
        assertTrue(activeTtt.eyebrow.contains("YOUR TURN"))
        assertTrue(activeTtt.headline.contains("RD 4/10"))
        assertEquals(GlyphActionTarget.JOIN_ROOM, activeTtt.actionTarget)

        val quickTtt = buildGamesGlyphItem(GlyphGameSnapshot(lastPlayedKind = GlyphGameKind.TICTACTOE))
        assertEquals("QUICK PLAY • TIC TAC TOE", quickTtt.headline)
    }

    @Test
    fun lockedChat_remainsMaskedInAlertsModeForQuickHub() {
        val secret = "PIN is 4321"
        val lockedFeed = buildGlyphFeed(
            currentUserId = me,
            chats = listOf(chat("l1", "HiddenPeer", secret, unread = 2, tsMs = 999L)),
            lockedChatIds = setOf("l1"),
            typingByChatId = emptyMap()
        )
        val resolved = buildGlyphItemForMode(GlyphMode.ALERTS, lockedFeed.first())
        assertTrue(resolved.isLocked)
        assertFalse(resolved.canMarkRead)
        assertEquals("LOCKED", resolved.eyebrow)
        assertEquals("NEW MESSAGE • TAP TO UNLOCK", resolved.headline)
        assertFalse(resolved.headline.contains(secret))
        assertFalse(resolved.fullBody.contains(secret))
    }

    @Test
    fun glyphModels_haveNoClockOrDateDisplayFields() {
        val forbiddenSubstrings = listOf(
            "clock", "localdate", "localtime", "datetime", "calendar",
            "hour", "minute", "dayof", "month", "year", "formattedtime",
            "timelabel", "datelabel", "timetext", "datetext"
        )
        val classes = listOf(
            GlyphNotificationItem::class.java,
            GlyphCallAlert::class.java,
            GlyphUpdateAlert::class.java,
            GlyphMediaSnapshot::class.java,
            GlyphGameSnapshot::class.java,
            GlyphVoiceRecSnapshot::class.java,
            GlyphUploadSnapshot::class.java,
            GlyphMode::class.java,
            GlyphPattern::class.java,
            GlyphGameKind::class.java
        )
        classes.forEach { clazz ->
            clazz.declaredFields.forEach { field ->
                val lower = field.name.lowercase()
                forbiddenSubstrings.forEach { banned ->
                    // Avoid false-positive match: "updateLabel" contains "datelabel"
                    if (banned == "datelabel" && lower == "updatelabel") return@forEach
                    assertFalse(
                        "Forbidden clock/date field '${clazz.simpleName}.${field.name}' matched '$banned'",
                        lower.contains(banned)
                    )
                }
            }
        }
    }

    @Test
    fun glyphDismissStore_ignoresModeAndGreetingKeys() {
        GlyphDismissStore.clear()
        GlyphDismissStore.dismiss("mode:media:idle")
        GlyphDismissStore.dismiss("greeting:ADITYA")
        GlyphDismissStore.dismiss("idle")
        assertTrue(GlyphDismissStore.dismissedKeys.value.isEmpty())
        GlyphDismissStore.dismiss("msg:c1:123:1")
        assertEquals(setOf("msg:c1:123:1"), GlyphDismissStore.dismissedKeys.value)
        GlyphDismissStore.clear()
    }

    @Test
    fun glyphStabilityKeys_keepSameChatSlotDuringTypingAndNewMessageBurst() {
        val msg1 = GlyphNotificationItem(
            key = "msg:c1:100:1",
            pattern = GlyphPattern.MESSAGE,
            eyebrow = "ALEX",
            headline = "hi",
            chatId = "c1"
        )
        val msg2 = GlyphNotificationItem(
            key = "msg:c1:250:2",
            pattern = GlyphPattern.MESSAGE,
            eyebrow = "ALEX • 2",
            headline = "are you there?",
            chatId = "c1"
        )
        val typingSameChat = GlyphNotificationItem(
            key = "typing:c1",
            pattern = GlyphPattern.TYPING,
            eyebrow = "ALEX",
            headline = "Typing...",
            chatId = "c1"
        )
        val msgOtherChat = GlyphNotificationItem(
            key = "msg:c2:300:1",
            pattern = GlyphPattern.MESSAGE,
            eyebrow = "SAM",
            headline = "yo",
            chatId = "c2"
        )
        assertEquals(glyphAlertIdentity(msg1), glyphAlertIdentity(msg2))
        assertEquals(glyphAlertIdentity(msg1), glyphAlertIdentity(typingSameChat))
        assertFalse(glyphAlertIdentity(msg1) == glyphAlertIdentity(msgOtherChat))

        assertEquals(glyphVisualSlotKey(msg1), glyphVisualSlotKey(msg2))
        assertFalse(glyphVisualSlotKey(msg1) == glyphVisualSlotKey(msgOtherChat))
    }
}
