package com.example.ludo.desktop

import kotlinx.serialization.json.*
import java.util.Locale
import java.util.UUID

data class DesktopChatParticipant(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String = ""
)

data class DesktopChatRoom(
    val id: String,
    val isGroup: Boolean = false,
    val groupName: String = "",
    val groupIconUrl: String = "",
    val participantIds: List<String> = emptyList(),
    val participantInfo: Map<String, DesktopChatParticipant> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageAtMs: Long = 0L,
    val unreadCount: Map<String, Int> = emptyMap(),
    val adminIds: List<String> = emptyList(),
    val onlyAdminsCanSend: Boolean = false,
    val deletedForEveryone: Boolean = false,
    val isLocked: Boolean = false
) {
    fun displayTitle(currentUid: String): String {
        if (isGroup) return groupName.ifBlank { "Group Chat" }
        val otherUid = participantIds.firstOrNull { it != currentUid } ?: return "Chat"
        val info = participantInfo[otherUid]
        return info?.displayName?.ifBlank { info.username.ifBlank { "Morgan User" } } ?: "Morgan User"
    }

    fun displayHandle(currentUid: String): String {
        if (isGroup) return "${participantIds.size} members"
        val otherUid = participantIds.firstOrNull { it != currentUid } ?: return ""
        val handle = participantInfo[otherUid]?.username.orEmpty()
        return if (handle.isNotBlank()) "@$handle" else ""
    }

    fun unreadFor(currentUid: String): Int = (unreadCount[currentUid] ?: 0).coerceAtLeast(0)

    fun canSend(currentUid: String): Boolean {
        if (!isGroup || !onlyAdminsCanSend) return true
        return currentUid in adminIds
    }
}

data class DesktopReplyPreview(
    val messageId: String = "",
    val senderName: String = "",
    val textSnippet: String = "",
    val senderId: String = ""
)

data class DesktopChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val type: String = "text",
    val text: String = "",
    val mediaUrl: String = "",
    val fileName: String = "",
    val durationSec: Long = 0L,
    val createdAtMs: Long = 0L,
    val replyTo: DesktopReplyPreview? = null,
    val deleted: Boolean = false,
    val deletedForEveryone: Boolean = false,
    val reactions: Map<String, List<String>> = emptyMap(),
    val roomCode: String = "",
    val gameType: String = "",
    val callType: String = "",
    val callState: String = ""
) {
    val isDeletedEffective: Boolean get() = deleted || deletedForEveryone

    fun readableBody(): String {
        if (isDeletedEffective) return "This message was deleted"
        return when (type.lowercase(Locale.US)) {
            "text", "system" -> text
            "image" -> text.ifBlank { "Photo" }
            "video" -> text.ifBlank { "Video" }
            "video_note" -> text.ifBlank { "Video note" }
            "audio" -> if (durationSec > 0L) "Voice note (${formatDuration(durationSec)})" else "Voice note"
            "file" -> "File: ${fileName.ifBlank { "Attachment" }}"
            "gif" -> text.ifBlank { "GIF" }
            "poll" -> text.ifBlank { "Poll" }
            "game_invite" -> "Game invite${if (gameType.isNotBlank()) " · $gameType" else ""}${if (roomCode.isNotBlank()) " ($roomCode)" else ""}"
            "call_event" -> {
                val label = if (callType.equals("video", true)) "Video call" else "Voice call"
                when (callState.uppercase(Locale.US)) {
                    "MISSED" -> "Missed $label"
                    "DECLINED" -> "Declined $label"
                    "ENDED" -> if (durationSec > 0L) "$label (${formatDuration(durationSec)})" else label
                    else -> label
                }
            }
            "vault_recording" -> "Game recording${if (durationSec > 0L) " (${formatDuration(durationSec)})" else ""}"
            else -> text.ifBlank { type }
        }
    }

    companion object {
        fun formatDuration(sec: Long): String {
            val s = sec.coerceAtLeast(0L)
            return "%d:%02d".format(s / 60L, s % 60L)
        }
    }
}

/**
 * Pure JVM Firestore REST repository for Morgan DMs and Groups (`chats/{chatId}` + `messages`).
 * Respects `users/{uid}/chatLocks` masking and writes atomic batches matching Android `ChatRepository`.
 */
class DesktopChatRepository(
    private val firebase: FirebaseRestClient,
    private val sessionProvider: suspend () -> SavedDesktopSession,
    private val onSessionRefreshed: (SavedDesktopSession) -> Unit
) {
    private suspend fun validToken(): String {
        val current = sessionProvider()
        if (System.currentTimeMillis() >= current.expiresAtMs - 30_000L && current.refreshToken.isNotBlank()) {
            val refreshed = firebase.refreshSession(current)
            onSessionRefreshed(refreshed)
            return refreshed.idToken
        }
        return current.idToken
    }

    private suspend fun <T> withFreshAuth(block: suspend (String) -> T): T {
        val token = validToken()
        return try {
            block(token)
        } catch (e: FirebaseApiException) {
            if (e.statusCode == 401) {
                val refreshed = firebase.refreshSession(sessionProvider())
                onSessionRefreshed(refreshed)
                block(refreshed.idToken)
            } else throw e
        }
    }

    suspend fun fetchLockedChatIds(): Set<String> {
        val uid = sessionProvider().uid
        if (uid.isBlank()) return emptySet()
        return runCatching {
            val query = buildJsonObject {
                put("from", buildJsonArray {
                    add(buildJsonObject { put("collectionId", "chatLocks") })
                })
                put("limit", 200)
            }
            val docs = withFreshAuth { token ->
                firebase.firestoreRunQuery("users/$uid", query, token)
            }
            docs.mapNotNull { doc ->
                val f = FirestoreValueCodec.fieldsOf(doc)
                if (FirestoreValueCodec.readBool(f, "isLocked", false)) {
                    FirestoreValueCodec.readString(f, "chatId").ifBlank {
                        FirestoreValueCodec.docNameToId(doc.str("name"))
                    }
                } else null
            }.toSet()
        }.getOrDefault(emptySet())
    }

    suspend fun listUserChats(lockedIds: Set<String> = emptySet()): List<DesktopChatRoom> {
        val uid = sessionProvider().uid
        val query = buildJsonObject {
            put("from", buildJsonArray {
                add(buildJsonObject { put("collectionId", "chats") })
            })
            put("where", buildJsonObject {
                put("fieldFilter", buildJsonObject {
                    put("field", buildJsonObject { put("fieldPath", "participantIds") })
                    put("op", "ARRAY_CONTAINS")
                    put("value", FirestoreValueCodec.stringVal(uid))
                })
            })
            put("limit", 100)
        }
        val docs = withFreshAuth { token ->
            firebase.firestoreRunQuery("", query, token)
        }
        return docs.mapNotNull { decodeChatRoom(it, lockedIds) }
            .filter { !it.deletedForEveryone }
            .sortedWith(compareByDescending<DesktopChatRoom> { it.lastMessageAtMs }.thenBy { it.id })
    }

    suspend fun listMessages(chatId: String, limit: Int = 60): List<DesktopChatMessage> {
        val query = buildJsonObject {
            put("from", buildJsonArray {
                add(buildJsonObject { put("collectionId", "messages") })
            })
            put("orderBy", buildJsonArray {
                add(buildJsonObject {
                    put("field", buildJsonObject { put("fieldPath", "createdAt") })
                    put("direction", "DESCENDING")
                })
            })
            put("limit", limit.coerceIn(10, 120))
        }
        val docs = withFreshAuth { token ->
            firebase.firestoreRunQuery("chats/$chatId", query, token)
        }
        return docs.mapNotNull { decodeMessage(it) }
            .sortedWith(compareBy<DesktopChatMessage> { it.createdAtMs }.thenBy { it.id })
    }

    suspend fun sendTextMessage(
        room: DesktopChatRoom,
        rawText: String,
        replyTo: DesktopChatMessage? = null
    ): DesktopChatMessage {
        val session = sessionProvider()
        val text = rawText.trim().take(4_000)
        require(text.isNotEmpty()) { "Message cannot be empty." }
        val senderName = session.displayName.ifBlank { session.username.ifBlank { "Morgan User" } }.take(60)
        val msgId = UUID.randomUUID().toString().replace("-", "").take(20)
        val msgDocName = firebase.firestoreDocumentName("chats/${room.id}/messages/$msgId")
        val chatDocName = firebase.firestoreDocumentName("chats/${room.id}")
        val otherUids = room.participantIds.filter { it.isNotBlank() && it != session.uid && it != "morgan_demo_aria" }.distinct()

        val msgFields = buildJsonObject {
            put("senderId", FirestoreValueCodec.stringVal(session.uid))
            put("senderName", FirestoreValueCodec.stringVal(senderName))
            put("type", FirestoreValueCodec.stringVal("text"))
            put("text", FirestoreValueCodec.stringVal(text))
            put("deleted", FirestoreValueCodec.boolVal(false))
            put("deletedForEveryone", FirestoreValueCodec.boolVal(false))
            put("forwarded", FirestoreValueCodec.boolVal(false))
            put("status", FirestoreValueCodec.stringVal("sent"))
            put("deliveredTo", FirestoreValueCodec.emptyMapVal())
            put("readBy", FirestoreValueCodec.emptyMapVal())
            if (replyTo != null) {
                put("replyTo", FirestoreValueCodec.mapVal(buildMap {
                    put("messageId", FirestoreValueCodec.stringVal(replyTo.id))
                    put("senderName", FirestoreValueCodec.stringVal(replyTo.senderName.ifBlank { "Member" }.take(60)))
                    put("textSnippet", FirestoreValueCodec.stringVal(replyTo.readableBody().take(120)))
                    if (replyTo.senderId.isNotBlank()) put("senderId", FirestoreValueCodec.stringVal(replyTo.senderId))
                }))
            }
        }

        val writes = buildJsonArray {
            add(buildJsonObject {
                put("update", buildJsonObject {
                    put("name", msgDocName)
                    put("fields", msgFields)
                })
                put("updateTransforms", buildJsonArray {
                    add(buildJsonObject {
                        put("fieldPath", "createdAt")
                        put("setToServerValue", "REQUEST_TIME")
                    })
                })
            })
            val chatMask = mutableListOf(
                "lastMessageText",
                "lastMessageSenderId",
                "lastMessageStatus",
                "unreadCount.${session.uid}"
            )
            add(buildJsonObject {
                put("update", buildJsonObject {
                    put("name", chatDocName)
                    put("fields", buildJsonObject {
                        put("lastMessageText", FirestoreValueCodec.stringVal(text.take(240)))
                        put("lastMessageSenderId", FirestoreValueCodec.stringVal(session.uid))
                        put("lastMessageStatus", FirestoreValueCodec.stringVal("sent"))
                        put("unreadCount", FirestoreValueCodec.mapVal(mapOf(
                            session.uid to FirestoreValueCodec.intVal(0L)
                        )))
                    })
                })
                put("updateMask", buildJsonObject {
                    put("fieldPaths", buildJsonArray {
                        chatMask.forEach { add(JsonPrimitive(it)) }
                    })
                })
                put("updateTransforms", buildJsonArray {
                    add(buildJsonObject {
                        put("fieldPath", "lastMessageAt")
                        put("setToServerValue", "REQUEST_TIME")
                    })
                    otherUids.forEach { otherUid ->
                        add(buildJsonObject {
                            put("fieldPath", "unreadCount.$otherUid")
                            put("increment", FirestoreValueCodec.intVal(1L))
                        })
                    }
                })
            })
        }

        withFreshAuth { token ->
            firebase.firestoreCommit(writes, token)
        }

        return DesktopChatMessage(
            id = msgId,
            senderId = session.uid,
            senderName = senderName,
            type = "text",
            text = text,
            createdAtMs = firebase.serverNowMs(),
            replyTo = replyTo?.let {
                DesktopReplyPreview(it.id, it.senderName, it.readableBody().take(120), it.senderId)
            }
        )
    }

    suspend fun markChatRead(chatId: String) {
        val session = sessionProvider()
        val nowMs = firebase.serverNowMs()
        runCatching {
            withFreshAuth { token ->
                firebase.firestorePatch(
                    docPath = "chats/$chatId",
                    fields = buildJsonObject {
                        put("unreadCount", FirestoreValueCodec.mapVal(mapOf(
                            session.uid to FirestoreValueCodec.intVal(0L)
                        )))
                        put("readCursors", FirestoreValueCodec.mapVal(mapOf(
                            session.uid to FirestoreValueCodec.intVal(nowMs)
                        )))
                    },
                    updateMask = listOf("unreadCount.${session.uid}", "readCursors.${session.uid}"),
                    idToken = token
                )
            }
        }
    }

    suspend fun startDirectChatByUsername(rawHandle: String): DesktopChatRoom {
        val session = sessionProvider()
        val handle = rawHandle.trim().removePrefix("@").lowercase(Locale.US)
        require(handle.length >= 3) { "Enter a valid @username (at least 3 characters)." }

        val lookup = firebase.lookupUsernameRecord(handle)
            ?: throw FirebaseApiException(404, "No Morgan account found for @$handle.")
        val targetUid = lookup.uid.trim()
        require(targetUid.isNotBlank() && targetUid != session.uid) {
            if (targetUid == session.uid) "You cannot start a direct message with yourself." else "User @$handle could not be resolved."
        }

        val targetProfile = withFreshAuth { token ->
            firebase.fetchUserProfileSafe(targetUid, token)
        }
        val chatId = buildDirectChatId(session.uid, targetUid)
        val existing = withFreshAuth { token ->
            runCatching { firebase.firestoreGet("chats/$chatId", token) }.getOrNull()
        }
        if (existing != null) {
            return decodeChatRoom(existing, emptySet())
                ?: throw FirebaseApiException(500, "Could not parse existing conversation.")
        }

        val sortedIds = listOf(session.uid, targetUid).sorted()
        val myInfo = mapOf(
            "displayName" to session.displayName.ifBlank { session.username.ifBlank { "Morgan User" } },
            "username" to session.username,
            "photoURL" to session.photoUrl
        )
        val otherInfo = mapOf(
            "displayName" to (targetProfile?.displayName?.ifBlank { handle } ?: handle),
            "username" to (targetProfile?.username?.ifBlank { handle } ?: handle),
            "photoURL" to targetProfile?.photoUrl.orEmpty()
        )
        val writes = buildJsonArray {
            add(buildJsonObject {
                put("update", buildJsonObject {
                    put("name", firebase.firestoreDocumentName("chats/$chatId"))
                    put("fields", buildJsonObject {
                        put("isGroup", FirestoreValueCodec.boolVal(false))
                        put("participantIds", FirestoreValueCodec.arrayVal(sortedIds.map { FirestoreValueCodec.stringVal(it) }))
                        put("participantInfo", FirestoreValueCodec.mapVal(mapOf(
                            session.uid to FirestoreValueCodec.mapVal(myInfo.mapValues { FirestoreValueCodec.stringVal(it.value) }),
                            targetUid to FirestoreValueCodec.mapVal(otherInfo.mapValues { FirestoreValueCodec.stringVal(it.value) })
                        )))
                        put("lastMessageText", FirestoreValueCodec.stringVal(""))
                        put("lastMessageSenderId", FirestoreValueCodec.stringVal(""))
                    })
                })
                put("updateTransforms", buildJsonArray {
                    add(buildJsonObject {
                        put("fieldPath", "lastMessageAt")
                        put("setToServerValue", "REQUEST_TIME")
                    })
                    add(buildJsonObject {
                        put("fieldPath", "createdAt")
                        put("setToServerValue", "REQUEST_TIME")
                    })
                })
            })
        }
        withFreshAuth { token ->
            firebase.firestoreCommit(writes, token)
        }
        return DesktopChatRoom(
            id = chatId,
            isGroup = false,
            participantIds = sortedIds,
            participantInfo = mapOf(
                session.uid to DesktopChatParticipant(session.uid, myInfo["displayName"]!!, myInfo["username"]!!, myInfo["photoURL"]!!),
                targetUid to DesktopChatParticipant(targetUid, otherInfo["displayName"]!!, otherInfo["username"]!!, otherInfo["photoURL"]!!)
            ),
            lastMessageAtMs = firebase.serverNowMs()
        )
    }

    companion object {
        fun buildDirectChatId(uidA: String, uidB: String): String =
            listOf(uidA, uidB).sorted().joinToString("_")

        fun decodeChatRoom(doc: JsonObject, lockedIds: Set<String>): DesktopChatRoom? {
            val id = FirestoreValueCodec.docNameToId(doc.str("name"))
            if (id.isBlank()) return null
            val f = FirestoreValueCodec.fieldsOf(doc)
            val infoFields = FirestoreValueCodec.readMap(f, "participantInfo")
            val info = LinkedHashMap<String, DesktopChatParticipant>(infoFields.size)
            for ((uid, value) in infoFields) {
                val pFields = (value as? JsonObject)?.get("mapValue")?.jsonObject?.get("fields") as? JsonObject ?: continue
                info[uid] = DesktopChatParticipant(
                    uid = uid,
                    displayName = FirestoreValueCodec.readString(pFields, "displayName"),
                    username = FirestoreValueCodec.readString(pFields, "username"),
                    photoUrl = FirestoreValueCodec.readString(pFields, "photoURL")
                )
            }
            return DesktopChatRoom(
                id = id,
                isGroup = FirestoreValueCodec.readBool(f, "isGroup", false),
                groupName = FirestoreValueCodec.readString(f, "groupName"),
                groupIconUrl = FirestoreValueCodec.readString(f, "groupIconUrl"),
                participantIds = FirestoreValueCodec.readStringList(f, "participantIds"),
                participantInfo = info,
                lastMessageText = FirestoreValueCodec.readString(f, "lastMessageText"),
                lastMessageSenderId = FirestoreValueCodec.readString(f, "lastMessageSenderId"),
                lastMessageAtMs = FirestoreValueCodec.readTimestampMs(f, "lastMessageAt"),
                unreadCount = FirestoreValueCodec.readIntMap(f, "unreadCount"),
                adminIds = FirestoreValueCodec.readStringList(f, "adminIds"),
                onlyAdminsCanSend = FirestoreValueCodec.readBool(f, "onlyAdminsCanSend", false),
                deletedForEveryone = FirestoreValueCodec.readBool(f, "deletedForEveryone", false),
                isLocked = id in lockedIds
            )
        }

        fun decodeMessage(doc: JsonObject): DesktopChatMessage? {
            val id = FirestoreValueCodec.docNameToId(doc.str("name"))
            if (id.isBlank()) return null
            val f = FirestoreValueCodec.fieldsOf(doc)
            val replyFields = FirestoreValueCodec.readMap(f, "replyTo")
            val reply = if (replyFields.isNotEmpty()) {
                DesktopReplyPreview(
                    messageId = FirestoreValueCodec.readString(replyFields, "messageId"),
                    senderName = FirestoreValueCodec.readString(replyFields, "senderName"),
                    textSnippet = FirestoreValueCodec.readString(replyFields, "textSnippet"),
                    senderId = FirestoreValueCodec.readString(replyFields, "senderId")
                )
            } else null
            val durMs = FirestoreValueCodec.readLong(f, "mediaDurationMs", 0L)
            val durSec = FirestoreValueCodec.readLong(f, "durationSec", if (durMs > 0L) durMs / 1000L else 0L)
            return DesktopChatMessage(
                id = id,
                senderId = FirestoreValueCodec.readString(f, "senderId"),
                senderName = FirestoreValueCodec.readString(f, "senderName"),
                type = FirestoreValueCodec.readString(f, "type", "text"),
                text = FirestoreValueCodec.readString(f, "text"),
                mediaUrl = FirestoreValueCodec.readString(f, "mediaUrl"),
                fileName = FirestoreValueCodec.readString(f, "fileName"),
                durationSec = durSec,
                createdAtMs = FirestoreValueCodec.readTimestampMs(f, "createdAt"),
                replyTo = reply,
                deleted = FirestoreValueCodec.readBool(f, "deleted", false),
                deletedForEveryone = FirestoreValueCodec.readBool(f, "deletedForEveryone", false),
                reactions = FirestoreValueCodec.readStringListMap(f, "reactions"),
                roomCode = FirestoreValueCodec.readString(f, "roomCode"),
                gameType = FirestoreValueCodec.readString(f, "gameType"),
                callType = FirestoreValueCodec.readString(f, "callType"),
                callState = FirestoreValueCodec.readString(f, "callState")
            )
        }
    }
}
