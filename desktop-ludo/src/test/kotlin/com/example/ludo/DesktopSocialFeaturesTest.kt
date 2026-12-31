package com.example.ludo

import com.example.ludo.desktop.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class DesktopSocialFeaturesTest {

    @Test
    fun agoraTokenBuilder_validatesHex32AndBuilds007Token() {
        val validId = "0123456789abcdef0123456789abcdef"
        val validCert = "fedcba9876543210fedcba9876543210"

        assertTrue(DesktopAgoraTokenBuilder.isValidHex32(validId))
        assertFalse(DesktopAgoraTokenBuilder.isValidHex32("PLACEHOLDER_APP_ID"))
        assertFalse(DesktopAgoraTokenBuilder.isValidHex32("012345"))
        assertFalse(DesktopAgoraTokenBuilder.isValidHex32("zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"))

        val uid = DesktopAgoraTokenBuilder.toAgoraUid("user_alpha_123")
        assertTrue(uid >= 1)
        assertEquals(("user_alpha_123".hashCode() and 0x7FFFFFFF).coerceAtLeast(1), uid)

        assertEquals("ludo_4821", DesktopAgoraTokenBuilder.ludoChannelId("4821"))
        assertEquals("ludo_AB_CD___", DesktopAgoraTokenBuilder.ludoChannelId("ab cd!@#"))

        val token = DesktopAgoraTokenBuilder.buildRtcTokenWithUid(
            appId = validId,
            appCertificate = validCert,
            channelName = DesktopAgoraTokenBuilder.ludoChannelId("4821"),
            uid = uid,
            expireSeconds = 3600
        )
        assertTrue("Expected AccessToken2 prefix 007, got: $token", DesktopAgoraTokenBuilder.isValidTokenFormat(token))
        val compressed = java.util.Base64.getDecoder().decode(token.removePrefix("007"))
        val inflater = java.util.zip.Inflater()
        inflater.setInput(compressed)
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(512)
        while (!inflater.finished()) {
            val n = inflater.inflate(buf)
            if (n == 0) break
            out.write(buf, 0, n)
        }
        inflater.end()
        val decodedPayload = out.toString("UTF-8")
        assertTrue("Payload missing appId", decodedPayload.contains(validId))
        assertTrue("Payload missing channelName", decodedPayload.contains("ludo_4821"))

        // Invalid credentials must fail closed with empty token
        assertEquals(
            "",
            DesktopAgoraTokenBuilder.buildRtcTokenWithUid("bad", validCert, "ludo_4821", uid)
        )
        assertEquals(
            "",
            DesktopAgoraTokenBuilder.buildRtcTokenWithUid(validId, "", "ludo_4821", uid)
        )
    }

    @Test
    fun firestoreValueCodec_decodesTypedValues() {
        val fields = buildJsonObject {
            put("title", FirestoreValueCodec.stringVal("Midnight Loop"))
            put("count", FirestoreValueCodec.intVal(42L))
            put("active", FirestoreValueCodec.boolVal(true))
            put("ts", buildJsonObject { put("timestampValue", "2026-12-31T00:00:00Z") })
            put("tags", FirestoreValueCodec.arrayVal(listOf(
                FirestoreValueCodec.stringVal("ludo"),
                FirestoreValueCodec.stringVal("chill")
            )))
            put("unreadCount", FirestoreValueCodec.mapVal(mapOf(
                "u1" to FirestoreValueCodec.intVal(3L),
                "u2" to FirestoreValueCodec.intVal(0L)
            )))
            put("reactions", FirestoreValueCodec.mapVal(mapOf(
                "🔥" to FirestoreValueCodec.arrayVal(listOf(FirestoreValueCodec.stringVal("u1")))
            )))
        }

        assertEquals("Midnight Loop", FirestoreValueCodec.readString(fields, "title"))
        assertEquals(42L, FirestoreValueCodec.readLong(fields, "count"))
        assertTrue(FirestoreValueCodec.readBool(fields, "active"))
        assertTrue(FirestoreValueCodec.readTimestampMs(fields, "ts") > 0L)
        assertEquals(listOf("ludo", "chill"), FirestoreValueCodec.readStringList(fields, "tags"))
        assertEquals(mapOf("u1" to 3, "u2" to 0), FirestoreValueCodec.readIntMap(fields, "unreadCount"))
        assertEquals(mapOf("🔥" to listOf("u1")), FirestoreValueCodec.readStringListMap(fields, "reactions"))
    }

    @Test
    fun chatRepository_decodesRoomsLockedMaskAndMessages() {
        assertEquals("a_b", DesktopChatRepository.buildDirectChatId("b", "a"))
        assertEquals("a_b", DesktopChatRepository.buildDirectChatId("a", "b"))

        val roomDoc = buildJsonObject {
            put("name", "projects/p/databases/db/documents/chats/u1_u2")
            put("fields", buildJsonObject {
                put("isGroup", FirestoreValueCodec.boolVal(false))
                put("participantIds", FirestoreValueCodec.arrayVal(listOf(
                    FirestoreValueCodec.stringVal("u1"),
                    FirestoreValueCodec.stringVal("u2")
                )))
                put("participantInfo", FirestoreValueCodec.mapVal(mapOf(
                    "u2" to FirestoreValueCodec.mapVal(mapOf(
                        "displayName" to FirestoreValueCodec.stringVal("Aarav"),
                        "username" to FirestoreValueCodec.stringVal("aarav"),
                        "photoURL" to FirestoreValueCodec.stringVal("")
                    ))
                )))
                put("unreadCount", FirestoreValueCodec.mapVal(mapOf(
                    "u1" to FirestoreValueCodec.intVal(4L)
                )))
                put("lastMessageText", FirestoreValueCodec.stringVal("Ready for Ludo?"))
                put("lastMessageAt", buildJsonObject { put("timestampValue", "2026-12-31T01:02:03Z") })
            })
        }

        val unlocked = DesktopChatRepository.decodeChatRoom(roomDoc, emptySet())!!
        assertEquals("u1_u2", unlocked.id)
        assertEquals("Aarav", unlocked.displayTitle("u1"))
        assertEquals("@aarav", unlocked.displayHandle("u1"))
        assertEquals(4, unlocked.unreadFor("u1"))
        assertFalse(unlocked.isLocked)

        val locked = DesktopChatRepository.decodeChatRoom(roomDoc, setOf("u1_u2"))!!
        assertTrue(locked.isLocked)

        val msgDoc = buildJsonObject {
            put("name", "projects/p/databases/db/documents/chats/u1_u2/messages/m99")
            put("fields", buildJsonObject {
                put("senderId", FirestoreValueCodec.stringVal("u2"))
                put("senderName", FirestoreValueCodec.stringVal("Aarav"))
                put("type", FirestoreValueCodec.stringVal("text"))
                put("text", FirestoreValueCodec.stringVal("Roll a six!"))
                put("replyTo", FirestoreValueCodec.mapVal(mapOf(
                    "messageId" to FirestoreValueCodec.stringVal("m98"),
                    "senderName" to FirestoreValueCodec.stringVal("You"),
                    "textSnippet" to FirestoreValueCodec.stringVal("Watch this")
                )))
            })
        }

        val decoded = DesktopChatRepository.decodeMessage(msgDoc)!!
        assertEquals("m99", decoded.id)
        assertEquals("Roll a six!", decoded.readableBody())
        assertEquals("Watch this", decoded.replyTo?.textSnippet)

        assertEquals(
            "This message was deleted",
            decoded.copy(deletedForEveryone = true).readableBody()
        )
        assertEquals(
            "Voice note (1:05)",
            DesktopChatMessage("m1", "u2", "Aarav", type = "audio", durationSec = 65).readableBody()
        )
        assertEquals(
            "Game invite · LUDO (4821)",
            DesktopChatMessage("m2", "u2", "Aarav", type = "game_invite", gameType = "LUDO", roomCode = "4821").readableBody()
        )
        assertEquals(
            "Missed Voice call",
            DesktopChatMessage("m3", "u2", "Aarav", type = "call_event", callType = "voice", callState = "MISSED").readableBody()
        )
    }

    @Test
    fun musicVault_decodesTracksRecordingsAndAdminRole() {
        assertTrue(DesktopMusicVaultRepository.isVaultAdmin(DesktopMusicVaultRepository.SUPER_ADMIN_UID))
        assertFalse(DesktopMusicVaultRepository.isVaultAdmin("random_user"))
        assertFalse(DesktopMusicVaultRepository.isVaultAdmin(null))

        val trackDoc = buildJsonObject {
            put("name", "projects/p/databases/db/documents/shared_music/trk_1")
            put("fields", buildJsonObject {
                put("title", FirestoreValueCodec.stringVal("Ceramic Beats"))
                put("artist", FirestoreValueCodec.stringVal("Morgan FM"))
                put("audioUrl", FirestoreValueCodec.stringVal("https://cdn.example.com/ceramic.mp3"))
                put("durationSec", FirestoreValueCodec.intVal(187L))
                put("fileSizeBytes", FirestoreValueCodec.intVal(4_500_000L))
                put("fileExtension", FirestoreValueCodec.stringVal("mp3"))
                put("playCount", FirestoreValueCodec.intVal(12L))
            })
        }
        val track = DesktopMusicVaultRepository.decodeSharedTrack(trackDoc)!!
        assertEquals("trk_1", track.id)
        assertEquals("3:07", track.formattedDuration)
        assertEquals(12L, track.playCount)

        val localOnlyRecDoc = buildJsonObject {
            put("name", "projects/p/databases/db/documents/vaultRecordings/r1")
            put("fields", buildJsonObject {
                put("title", FirestoreValueCodec.stringVal("Phone Only"))
                put("audioUrl", FirestoreValueCodec.stringVal("file:///storage/emulated/0/rec.m4a"))
            })
        }
        assertNull(DesktopMusicVaultRepository.decodeRecording(localOnlyRecDoc))

        val cloudRecDoc = buildJsonObject {
            put("name", "projects/p/databases/db/documents/vaultRecordings/r2")
            put("fields", buildJsonObject {
                put("title", FirestoreValueCodec.stringVal("Epic 6P Match"))
                put("roomCode", FirestoreValueCodec.stringVal("4821"))
                put("remoteUrl", FirestoreValueCodec.stringVal("https://cdn.example.com/r2.m4a"))
                put("durationMs", FirestoreValueCodec.intVal(95_000L))
            })
        }
        val rec = DesktopMusicVaultRepository.decodeRecording(cloudRecDoc)!!
        assertEquals("r2", rec.id)
        assertEquals("1:35", rec.formattedDuration)
        assertFalse(rec.isLocalFile)
    }

    @Test
    fun rtdbCodec_decodesLudoRoomChatMessages() {
        val textMsg = LudoRtdbCodec.decodeChatMessage("-Nabc1", buildJsonObject {
            put("senderUid", "u1")
            put("senderName", "Virat")
            put("seat", 2)
            put("text", "Nice capture!")
            put("replyToSender", "Aarav")
            put("replyToPreview", "Watch me roll")
            put("ts", 1700000000000L)
        })!!
        assertEquals("-Nabc1", textMsg.id)
        assertEquals(2, textMsg.seat)
        assertEquals("Nice capture!", textMsg.text)
        assertEquals("Aarav", textMsg.replyToSender)
        assertFalse(textMsg.isStickerOrMedia)

        val emojiMsg = LudoRtdbCodec.decodeChatMessage("-Nabc2", buildJsonObject {
            put("senderUid", "u2")
            put("senderName", "Aarav")
            put("seat", 0)
            put("text", "🔥")
            put("isQuickEmoji", true)
            put("ts", 1700000001000L)
        })!!
        assertTrue(emojiMsg.isQuickEmoji)

        val stickerMsg = LudoRtdbCodec.decodeChatMessage("-Nabc3", buildJsonObject {
            put("senderUid", "u3")
            put("senderName", "Riya")
            put("seat", 1)
            put("stickerUrl", "https://cdn.example.com/gg.webp")
            put("ts", 1700000002000L)
        })!!
        assertTrue(stickerMsg.isStickerOrMedia)
        assertEquals("sticker", stickerMsg.type)
    }
}
