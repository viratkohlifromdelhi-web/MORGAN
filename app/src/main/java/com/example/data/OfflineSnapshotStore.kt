package com.example.data

import android.content.Context
import android.os.Process
import android.util.Log
import com.example.ludo.LudoRivalryRecord
import com.google.firebase.Timestamp
import java.io.File
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Atomic, versioned local disk snapshot store in `context.filesDir/offline_snapshots_v1/`.
 *
 * Persists compact JSON snapshots of:
 * - Current [UserProfile] + [LudoProfileStats]
 * - Sorted recent [ChatRoom] list (up to 40)
 * - Last 50 [ChatMessage]s of the top 15 most recent chats
 * - Cached `usersById` directory (World tab, avatars, group names)
 * - Cached head-to-head [LudoRivalryRecord]s
 *
 * Every write writes to a `.tmp` file first and atomically renames (`renameTo`) so a crash or
 * sudden power-off can never leave a half-written corrupted JSON file on disk.
 * All file I/O runs strictly on [Dispatchers.IO].
 */
object OfflineSnapshotStore {
    private const val TAG = "OfflineSnapshotStore"
    const val ROOT_DIR_NAME = "morgan_cache"
    private const val LEGACY_ROOT_DIR_NAME = "offline_snapshots_v1"
    private const val MAX_CHATS = 60
    private const val MAX_MESSAGE_CHATS = 30
    const val MAX_MESSAGES_PER_CHAT = 150
    const val TOP_RECENT_CHATS_HYDRATE_COUNT = 5
    const val TOP_RECENT_MESSAGES_PER_CHAT = 15
    private const val MAX_DIRECTORY_USERS = 200
    private const val MAX_RIVALRIES = 60
    private const val STALE_CACHE_MAX_AGE_MS = 30L * 24L * 60L * 60L * 1000L // 30 days

    private val ioLock = Any()

    private fun isCacheStale(updatedAtMs: Long, file: File): Boolean {
        val effectiveTs = when {
            updatedAtMs > 0L -> updatedAtMs
            file.exists() -> file.lastModified()
            else -> 0L
        }
        if (effectiveTs <= 0L) return false
        return (System.currentTimeMillis() - effectiveTs) > STALE_CACHE_MAX_AGE_MS
    }

    private fun safeDeleteFile(file: File) {
        synchronized(ioLock) {
            runCatching { if (file.exists()) file.delete() }
        }
    }

    data class FastStage1Snapshot(
        val profile: UserProfile?,
        val chats: List<ChatRoom>
    )

    data class CachedChatMessages(
        val messages: List<ChatMessage>,
        val lastSyncedMessageTimestamp: Long
    )

    data class DeferredStage2Snapshot(
        val messagesByChatId: Map<String, List<ChatMessage>>,
        val lastSyncedByChatId: Map<String, Long>,
        val usersById: Map<String, UserProfile>,
        val rivalries: Map<String, LudoRivalryRecord>
    )

    data class HydratedUserBundle(
        val profile: UserProfile?,
        val chats: List<ChatRoom>,
        val messagesByChatId: Map<String, List<ChatMessage>>,
        val usersById: Map<String, UserProfile>,
        val rivalries: Map<String, LudoRivalryRecord>
    )

    fun cacheDirectory(context: Context): File {
        val dir = File(context.applicationContext.filesDir, ROOT_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun rootDir(context: Context): File = cacheDirectory(context)

    private fun legacyRootDir(context: Context): File =
        File(context.applicationContext.filesDir, LEGACY_ROOT_DIR_NAME)

    private fun safeKey(uid: String): String =
        uid.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)

    private fun profileFile(context: Context, uid: String): File =
        File(rootDir(context), "profile_${safeKey(uid)}.json")

    private fun legacyProfileFile(context: Context, uid: String): File =
        File(legacyRootDir(context), "profile_${safeKey(uid)}.json")

    /**
     * Stage-1 ultra-fast index file (`filesDir/morgan_cache/chats_index.json`, ~15 KB)
     * storing lightweight chat list summaries so Messages paints immediately on Frame 1.
     */
    private fun chatsIndexFile(context: Context): File =
        File(rootDir(context), "chats_index.json")

    private fun legacyChatsIndexFile(context: Context, uid: String): File =
        File(legacyRootDir(context), "chats_index_${safeKey(uid)}.json")

    private fun legacyChatsFile(context: Context, uid: String): File =
        File(legacyRootDir(context), "chats_${safeKey(uid)}.json")

    /**
     * Per-chat message file (`filesDir/morgan_cache/chat_{chatId}.json`) storing up to 150
     * latest messages plus `lastSyncedMessageTimestamp` for delta-only Firestore sync.
     */
    private fun perChatFile(context: Context, chatId: String): File =
        File(rootDir(context), "chat_${safeKey(chatId)}.json")

    private fun legacyMessagesFile(context: Context, uid: String): File =
        File(legacyRootDir(context), "messages_${safeKey(uid)}.json")

    private fun rivalriesFile(context: Context, uid: String): File =
        File(rootDir(context), "rivalries_${safeKey(uid)}.json")

    private fun legacyRivalriesFile(context: Context, uid: String): File =
        File(legacyRootDir(context), "rivalries_${safeKey(uid)}.json")

    private fun usersDirectoryFile(context: Context): File =
        File(rootDir(context), "users_directory.json")

    private fun legacyUsersDirectoryFile(context: Context): File =
        File(legacyRootDir(context), "users_directory.json")

    private fun atomicWriteText(target: File, content: String) {
        synchronized(ioLock) {
            val parent = target.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            val bytes = content.toByteArray(Charsets.UTF_8)
            val tmp = File(parent, "${target.name}.tmp")
            try {
                java.io.FileOutputStream(tmp).use { out ->
                    out.write(bytes)
                    out.flush()
                    runCatching { out.fd.sync() }
                }
                if (target.exists() && !tmp.renameTo(target)) {
                    target.delete()
                    if (!tmp.renameTo(target)) {
                        java.io.FileOutputStream(target).use { out ->
                            out.write(bytes)
                            out.flush()
                            runCatching { out.fd.sync() }
                        }
                        tmp.delete()
                    }
                } else if (!target.exists()) {
                    if (!tmp.renameTo(target)) {
                        java.io.FileOutputStream(target).use { out ->
                            out.write(bytes)
                            out.flush()
                            runCatching { out.fd.sync() }
                        }
                        tmp.delete()
                    }
                }
            } catch (t: Throwable) {
                runCatching { if (tmp.exists()) tmp.delete() }
                throw t
            }
        }
    }

    private fun safeReadText(file: File): String? = synchronized(ioLock) {
        if (!file.exists() || !file.isFile) return null
        runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    /**
     * Stage 1 (Instant Frame-1 Cold Start): reads ONLY the tiny `chats_index.json` + `profile`
     * on [Dispatchers.IO] without touching message histories, full user directory, or rivalries.
     */
    suspend fun loadStage1FastIndex(context: Context, uid: String): FastStage1Snapshot = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext FastStage1Snapshot(null, emptyList())
        }
        val appCtx = context.applicationContext
        val profile = readProfile(appCtx, cleanUid)
        val chats = readChats(appCtx, cleanUid)
        FastStage1Snapshot(profile = profile, chats = chats)
    }

    /**
     * Stage 2 (Deferred post-Frame-1 at Idle + 250ms):
     * Reads `users_directory.json`, rivalries, and ONLY the latest [maxMessagesPerChat] (15)
     * messages of the top [topChatIds] (5) most recent chats so tapping any recent chat opens
     * on Frame 0 while keeping cold-start RAM & disk I/O tiny.
     */
    suspend fun loadStage2DeferredBundle(
        context: Context,
        uid: String,
        topChatIds: List<String> = emptyList(),
        maxMessagesPerChat: Int = TOP_RECENT_MESSAGES_PER_CHAT
    ): DeferredStage2Snapshot = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext DeferredStage2Snapshot(emptyMap(), emptyMap(), emptyMap(), emptyMap())
        }
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
        val appCtx = context.applicationContext
        val effectiveChatIds = if (topChatIds.isNotEmpty()) {
            topChatIds.take(TOP_RECENT_CHATS_HYDRATE_COUNT)
        } else {
            readChats(appCtx, cleanUid).take(TOP_RECENT_CHATS_HYDRATE_COUNT).map { it.id }
        }
        val messagesOut = LinkedHashMap<String, List<ChatMessage>>()
        val syncedTsOut = LinkedHashMap<String, Long>()
        for (chatId in effectiveChatIds) {
            val cached = readPerChatMessages(appCtx, cleanUid, chatId)
            if (cached.messages.isNotEmpty()) {
                messagesOut[chatId] = cached.messages.takeLast(maxMessagesPerChat.coerceAtLeast(1))
                if (cached.lastSyncedMessageTimestamp > 0L) {
                    syncedTsOut[chatId] = cached.lastSyncedMessageTimestamp
                }
            }
        }
        val users = readUsersDirectory(appCtx)
        val rivalries = readRivalries(appCtx, cleanUid)
        DeferredStage2Snapshot(
            messagesByChatId = messagesOut,
            lastSyncedByChatId = syncedTsOut,
            usersById = users,
            rivalries = rivalries
        )
    }

    /**
     * Loads up to 150 cached messages + `lastSyncedMessageTimestamp` from `morgan_cache/chat_{chatId}.json`
     * on [Dispatchers.IO] when the user opens a conversation.
     */
    suspend fun loadChatMessages(
        context: Context,
        uid: String,
        chatId: String
    ): CachedChatMessages = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        val cleanChatId = chatId.trim()
        if (cleanUid.isBlank() || cleanChatId.isBlank()) {
            return@withContext CachedChatMessages(emptyList(), 0L)
        }
        readPerChatMessages(context.applicationContext, cleanUid, cleanChatId)
    }

    /**
     * Atomically persists up to 150 latest messages + `lastSyncedMessageTimestamp` to
     * `filesDir/morgan_cache/chat_{chatId}.json`.
     */
    suspend fun saveChatMessages(
        context: Context,
        uid: String,
        chatId: String,
        messages: List<ChatMessage>,
        lastSyncedMessageTimestamp: Long? = null
    ) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        val cleanChatId = chatId.trim()
        if (cleanUid.isBlank() || cleanChatId.isBlank()) return@withContext
        runCatching {
            val capped = messages
                .filterNot { it.isPendingLocal }
                .sortedBy { it.createdAt?.toDate()?.time ?: it.serverTimestampMs }
                .takeLast(MAX_MESSAGES_PER_CHAT)
            val inferredLastTs = capped.maxOfOrNull { it.createdAt?.toDate()?.time ?: it.serverTimestampMs } ?: 0L
            val effectiveLastTs = maxOf(lastSyncedMessageTimestamp ?: 0L, inferredLastTs)
            val arr = JSONArray()
            capped.forEach { arr.put(encodeChatMessage(it)) }
            val wrapper = JSONObject().apply {
                put("uid", cleanUid)
                put("chatId", cleanChatId)
                put("lastSyncedMessageTimestamp", effectiveLastTs)
                put("updatedAt", System.currentTimeMillis())
                put("messages", arr)
            }
            atomicWriteText(perChatFile(context, cleanChatId), wrapper.toString())
        }.onFailure { Log.w(TAG, "saveChatMessages($cleanChatId) failed: ${it.message}") }
    }

    suspend fun loadUserBundle(context: Context, uid: String): HydratedUserBundle = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext HydratedUserBundle(null, emptyList(), emptyMap(), emptyMap(), emptyMap())
        }
        val stage1 = loadStage1FastIndex(context, cleanUid)
        val stage2 = loadStage2DeferredBundle(
            context = context,
            uid = cleanUid,
            topChatIds = stage1.chats.take(TOP_RECENT_CHATS_HYDRATE_COUNT).map { it.id }
        )
        HydratedUserBundle(
            profile = stage1.profile,
            chats = stage1.chats,
            messagesByChatId = stage2.messagesByChatId,
            usersById = stage2.usersById,
            rivalries = stage2.rivalries
        )
    }

    suspend fun saveProfile(context: Context, uid: String, profile: UserProfile) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext
        runCatching {
            atomicWriteText(profileFile(context, cleanUid), encodeUserProfile(profile).toString())
        }.onFailure { Log.w(TAG, "saveProfile failed: ${it.message}") }
    }

    suspend fun saveChats(context: Context, uid: String, rooms: List<ChatRoom>) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext
        runCatching {
            val arr = JSONArray()
            rooms.sortedWith(
                compareByDescending<ChatRoom> { it.effectiveSortTimestampMs }
                    .thenBy { it.id }
            )
                .take(MAX_CHATS)
                .forEach { arr.put(encodeChatRoom(it)) }
            val wrapper = JSONObject().apply {
                put("uid", cleanUid)
                put("updatedAt", System.currentTimeMillis())
                put("chats", arr)
            }
            atomicWriteText(chatsIndexFile(context), wrapper.toString())
        }.onFailure { Log.w(TAG, "saveChats failed: ${it.message}") }
    }

    suspend fun saveMessagesMap(
        context: Context,
        uid: String,
        messagesByChatId: Map<String, List<ChatMessage>>,
        priorityChatIds: List<String> = emptyList()
    ) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext
        runCatching {
            val orderedIds = LinkedHashSet<String>()
            priorityChatIds.forEach { id -> if (id in messagesByChatId) orderedIds.add(id) }
            messagesByChatId.keys.forEach { id -> orderedIds.add(id) }

            orderedIds.take(MAX_MESSAGE_CHATS).forEach { chatId ->
                val list = messagesByChatId[chatId].orEmpty().takeLast(MAX_MESSAGES_PER_CHAT)
                if (list.isNotEmpty()) {
                    saveChatMessages(
                        context = context,
                        uid = cleanUid,
                        chatId = chatId,
                        messages = list
                    )
                }
            }
        }.onFailure { Log.w(TAG, "saveMessagesMap failed: ${it.message}") }
    }

    /**
     * Compares incoming user profile fields (`updatedAt`, `photoURL`, `displayName`, `username`,
     * `bio`, follower counts, Ludo/Chess stats) so unchanged users never trigger redundant disk rewrites.
     */
    fun hasProfileMeaningfullyChanged(old: UserProfile?, fresh: UserProfile): Boolean {
        if (old == null) return true
        val oldTs = maxOf(old.lastActiveAt?.toDate()?.time ?: 0L, old.lastSeen?.toDate()?.time ?: 0L)
        val newTs = maxOf(fresh.lastActiveAt?.toDate()?.time ?: 0L, fresh.lastSeen?.toDate()?.time ?: 0L)
        if (newTs != oldTs && newTs > 0L) return true
        return old.displayName != fresh.displayName ||
            old.username != fresh.username ||
            old.photoURL != fresh.photoURL ||
            old.bio != fresh.bio ||
            old.city != fresh.city ||
            old.latitude != fresh.latitude ||
            old.longitude != fresh.longitude ||
            old.locationUpdatedAt != fresh.locationUpdatedAt ||
            old.statusMessage != fresh.statusMessage ||
            old.followersCount != fresh.followersCount ||
            old.followingCount != fresh.followingCount ||
            old.effectiveLudoStats != fresh.effectiveLudoStats ||
            old.effectiveChessStats != fresh.effectiveChessStats ||
            old.isAdmin != fresh.isAdmin ||
            old.isSuperAdmin != fresh.isSuperAdmin ||
            old.hiddenFromWorld != fresh.hiddenFromWorld ||
            old.showInWorld != fresh.showInWorld ||
            old.fcmToken != fresh.fcmToken ||
            old.fcmTokens != fresh.fcmTokens
    }

    suspend fun saveUsersDirectory(context: Context, usersById: Map<String, UserProfile>) = withContext(Dispatchers.IO) {
        if (usersById.isEmpty()) return@withContext
        runCatching {
            val arr = JSONArray()
            usersById.values.take(MAX_DIRECTORY_USERS).forEach { arr.put(encodeUserProfile(it)) }
            val wrapper = JSONObject().apply {
                put("updatedAt", System.currentTimeMillis())
                put("users", arr)
            }
            atomicWriteText(usersDirectoryFile(context), wrapper.toString())
        }.onFailure { Log.w(TAG, "saveUsersDirectory failed: ${it.message}") }
    }

    suspend fun updateUserWorldVisibility(
        context: Context,
        uid: String,
        visible: Boolean
    ) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext
        runCatching {
            val file = usersDirectoryFile(context)
            if (!file.exists()) return@withContext
            val raw = file.readText().trim()
            if (raw.isBlank()) return@withContext
            val arr = if (raw.startsWith("{")) {
                JSONObject(raw).optJSONArray("users") ?: return@withContext
            } else {
                JSONArray(raw)
            }
            var changed = false
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("uid").ifBlank { obj.optString("id") }.trim()
                if (id == cleanUid) {
                    obj.put("showInWorld", visible)
                    changed = true
                }
            }
            if (changed) {
                val wrapper = JSONObject().apply {
                    put("updatedAt", System.currentTimeMillis())
                    put("users", arr)
                }
                atomicWriteText(file, wrapper.toString())
            }
        }.onFailure { Log.w(TAG, "updateUserWorldVisibility failed: ${it.message}") }
    }

    suspend fun saveRivalries(context: Context, uid: String, rivalries: Map<String, LudoRivalryRecord>) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext
        runCatching {
            val arr = JSONArray()
            rivalries.values.take(MAX_RIVALRIES).forEach { rec ->
                val obj = JSONObject()
                obj.put("pairId", rec.pairId)
                obj.put("uids", JSONArray(rec.uids))
                obj.put("winsByUid", JSONObject().apply { rec.winsByUid.forEach { (k, v) -> put(k, v) } })
                obj.put("cutsByUid", JSONObject().apply { rec.cutsByUid.forEach { (k, v) -> put(k, v) } })
                obj.put("totalMatches", rec.totalMatches)
                obj.put("lastMatchId", rec.lastMatchId)
                obj.put("lastPlayedAt", rec.lastPlayedAt)
                obj.put("chessWinsByUid", JSONObject().apply { rec.chessWinsByUid.forEach { (k, v) -> put(k, v) } })
                obj.put("chessDraws", rec.chessDraws)
                obj.put("chessTotalMatches", rec.chessTotalMatches)
                obj.put("lastChessMatchId", rec.lastChessMatchId)
                arr.put(obj)
            }
            atomicWriteText(rivalriesFile(context, cleanUid), arr.toString())
        }.onFailure { Log.w(TAG, "saveRivalries failed: ${it.message}") }
    }

    /**
     * Silently updates local `chats_index` and per-chat cached messages when an incoming FCM
     * chat push arrives in the background, so cold-opening Morgan shows the message immediately
     * without waiting for a Firestore round-trip.
     */
    suspend fun upsertIncomingMessageSnapshot(
        context: Context,
        uid: String,
        chatId: String,
        messageId: String,
        senderId: String,
        senderName: String,
        senderPhotoUrl: String,
        isGroup: Boolean,
        groupName: String,
        previewText: String,
        mediaType: String,
        timestampMs: Long
    ) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        val cleanChatId = chatId.trim()
        if (cleanUid.isBlank() || cleanChatId.isBlank()) return@withContext
        val safeTs = timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        runCatching {
            val appCtx = context.applicationContext
            val existingChats = readChats(appCtx, cleanUid).toMutableList()
            val existingIdx = existingChats.indexOfFirst { it.id == cleanChatId }
            val updatedChat = if (existingIdx >= 0) {
                val cur = existingChats[existingIdx]
                if (cur.lastMessageTimestampMs > safeTs) {
                    cur
                } else {
                    val nextUnread = cur.unreadCount.toMutableMap().apply {
                        if (senderId.isNotBlank() && senderId != cleanUid) {
                            put(cleanUid, ((get(cleanUid) ?: 0) + 1).coerceAtLeast(1))
                        }
                    }
                    val nextParticipants = cur.participantInfo.toMutableMap()
                    if (senderId.isNotBlank()) {
                        val prev = nextParticipants[senderId]
                        nextParticipants[senderId] = ParticipantSummary(
                            displayName = prev?.displayName?.ifBlank { senderName } ?: senderName,
                            photoURL = prev?.photoURL?.ifBlank { senderPhotoUrl } ?: senderPhotoUrl,
                            username = prev?.username.orEmpty()
                        )
                    }
                    cur.copy(
                        lastMessageText = previewText.take(240),
                        lastMessageSenderId = senderId.ifBlank { cur.lastMessageSenderId },
                        lastMessageStatus = "delivered",
                        lastMessageAt = Timestamp(Date(safeTs)),
                        lastMessageTimestampMs = safeTs,
                        unreadCount = nextUnread,
                        participantInfo = nextParticipants
                    )
                }
            } else {
                val participants = listOf(cleanUid, senderId).filter { it.isNotBlank() }.distinct()
                val pInfo = if (senderId.isNotBlank()) {
                    mapOf(
                        senderId to ParticipantSummary(
                            displayName = senderName,
                            photoURL = senderPhotoUrl,
                            username = ""
                        )
                    )
                } else {
                    emptyMap()
                }
                ChatRoom(
                    id = cleanChatId,
                    isGroup = isGroup,
                    groupName = if (isGroup) groupName.ifBlank { senderName } else null,
                    participantIds = participants,
                    participantInfo = pInfo,
                    lastMessageText = previewText.take(240),
                    lastMessageSenderId = senderId,
                    lastMessageStatus = "delivered",
                    lastMessageAt = Timestamp(Date(safeTs)),
                    unreadCount = if (senderId.isNotBlank() && senderId != cleanUid) mapOf(cleanUid to 1) else emptyMap(),
                    lastMessageTimestampMs = safeTs
                )
            }
            if (existingIdx >= 0) {
                existingChats[existingIdx] = updatedChat
            } else {
                existingChats.add(0, updatedChat)
            }
            val chatsArr = JSONArray()
            existingChats.sortedByDescending { it.lastMessageTimestampMs }
                .take(MAX_CHATS)
                .forEach { chatsArr.put(encodeChatRoom(it)) }
            val indexWrapper = JSONObject().apply {
                put("uid", cleanUid)
                put("updatedAt", System.currentTimeMillis())
                put("chats", chatsArr)
            }
            atomicWriteText(chatsIndexFile(appCtx), indexWrapper.toString())

            if (messageId.isNotBlank()) {
                val cachedChat = readPerChatMessages(appCtx, cleanUid, cleanChatId)
                val list = cachedChat.messages.toMutableList()
                if (list.none { it.id == messageId }) {
                    val wireType = when (mediaType.lowercase()) {
                        "image", "album" -> MessageType.IMAGE.wireValue
                        "video" -> MessageType.VIDEO.wireValue
                        "audio" -> MessageType.AUDIO.wireValue
                        "poll" -> MessageType.POLL.wireValue
                        "gif" -> MessageType.GIF.wireValue
                        "td_leaderboard" -> MessageType.TD_LEADERBOARD.wireValue
                        "game_invite" -> MessageType.GAME_INVITE.wireValue
                        "video_note" -> MessageType.VIDEO_NOTE.wireValue
                        "call_event" -> MessageType.CALL_EVENT.wireValue
                        "vault_recording" -> MessageType.VAULT_RECORDING.wireValue
                        else -> MessageType.TEXT.wireValue
                    }
                    list.add(
                        ChatMessage(
                            id = messageId,
                            senderId = senderId,
                            senderName = senderName,
                            type = wireType,
                            text = previewText.take(500),
                            createdAt = Timestamp(Date(safeTs)),
                            status = "delivered",
                            deliveryStatus = MessageDeliveryStatus.DELIVERED,
                            serverTimestampMs = safeTs
                        )
                    )
                    saveChatMessages(
                        context = appCtx,
                        uid = cleanUid,
                        chatId = cleanChatId,
                        messages = list.takeLast(MAX_MESSAGES_PER_CHAT),
                        lastSyncedMessageTimestamp = maxOf(cachedChat.lastSyncedMessageTimestamp, safeTs)
                    )
                }
            }
        }.onFailure { Log.w(TAG, "upsertIncomingMessageSnapshot failed: ${it.message}") }
    }

    /**
     * Permanently removes a deleted chat and its per-chat `chat_{chatId}.json` file from disk.
     */
    suspend fun removeChatSnapshot(context: Context, uid: String, chatId: String) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        val cleanChatId = chatId.trim()
        if (cleanUid.isBlank() || cleanChatId.isBlank()) return@withContext
        runCatching {
            val remainingChats = readChats(context, cleanUid).filterNot { it.id == cleanChatId }
            val chatsArr = JSONArray()
            remainingChats.forEach { chatsArr.put(encodeChatRoom(it)) }
            val wrapper = JSONObject().apply {
                put("uid", cleanUid)
                put("updatedAt", System.currentTimeMillis())
                put("chats", chatsArr)
            }
            atomicWriteText(chatsIndexFile(context), wrapper.toString())

            synchronized(ioLock) {
                val f = perChatFile(context, cleanChatId)
                if (f.exists()) f.delete()
                val tmp = File(f.parentFile, "${f.name}.tmp")
                if (tmp.exists()) tmp.delete()
            }
        }.onFailure { Log.w(TAG, "removeChatSnapshot failed for $cleanChatId: ${it.message}") }
    }

    /**
     * Wipes all user-scoped snapshots cleanly on explicit sign-out so the next account on this
     * device never sees stale personal chats, profile, or messages.
     */
    fun clearForUser(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        synchronized(ioLock) {
            val dir = rootDir(context)
            dir.listFiles()?.forEach { child ->
                if (child.name == "chats_index.json" ||
                    child.name.startsWith("chat_") ||
                    child.name.startsWith("profile_${safeKey(cleanUid)}") ||
                    child.name.startsWith("rivalries_${safeKey(cleanUid)}")
                ) {
                    runCatching { child.delete() }
                }
            }
            listOf(
                legacyProfileFile(context, cleanUid),
                legacyChatsIndexFile(context, cleanUid),
                legacyChatsFile(context, cleanUid),
                legacyMessagesFile(context, cleanUid),
                legacyRivalriesFile(context, cleanUid)
            ).forEach { f ->
                runCatching {
                    if (f.exists()) f.delete()
                    val tmp = File(f.parentFile, "${f.name}.tmp")
                    if (tmp.exists()) tmp.delete()
                }
            }
        }
    }

    fun snapshotDirectoryBytes(context: Context): Long {
        return runCatching {
            val modern = File(context.applicationContext.filesDir, ROOT_DIR_NAME)
            val legacy = File(context.applicationContext.filesDir, LEGACY_ROOT_DIR_NAME)
            val modernBytes = if (!modern.exists()) 0L else modern.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val legacyBytes = if (!legacy.exists()) 0L else legacy.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            modernBytes + legacyBytes
        }.getOrDefault(0L)
    }

    // -------------------------------------------------------------------------
    // Internal Readers
    // -------------------------------------------------------------------------

    private fun readProfile(context: Context, uid: String): UserProfile? = runCatching {
        val raw = (safeReadText(profileFile(context, uid)) ?: safeReadText(legacyProfileFile(context, uid)))
            ?.takeIf { it.isNotBlank() } ?: return null
        decodeUserProfile(JSONObject(raw))
    }.getOrNull()

    private fun readChats(context: Context, uid: String): List<ChatRoom> {
        val modernFile = chatsIndexFile(context)
        return runCatching {
            val modernRaw = safeReadText(modernFile)?.takeIf { it.isNotBlank() }
            val arr: JSONArray? = if (modernRaw != null) {
                val trimmed = modernRaw.trim()
                if (trimmed.startsWith("{")) {
                    val obj = JSONObject(trimmed)
                    val ownerUid = obj.optString("uid").trim()
                    val updatedAt = obj.optLong("updatedAt", 0L)
                    if (isCacheStale(updatedAt, modernFile)) {
                        Log.i(TAG, "chats_index.json is older than 30 days — resetting stale index for clean full sync")
                        safeDeleteFile(modernFile)
                        null
                    } else if (ownerUid.isNotBlank() && ownerUid != uid) {
                        null
                    } else {
                        obj.optJSONArray("chats")
                    }
                } else {
                    if (isCacheStale(0L, modernFile)) {
                        safeDeleteFile(modernFile)
                        null
                    } else {
                        JSONArray(trimmed)
                    }
                }
            } else {
                val legacyFile = legacyChatsIndexFile(context, uid).takeIf { it.exists() }
                    ?: legacyChatsFile(context, uid)
                val legacyRaw = safeReadText(legacyFile)?.takeIf { it.isNotBlank() }
                if (legacyRaw != null && !isCacheStale(0L, legacyFile)) JSONArray(legacyRaw) else null
            }
            if (arr == null) return emptyList()
            val out = ArrayList<ChatRoom>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                decodeChatRoom(obj)?.let { out.add(it) }
            }
            out.sortedByDescending { it.lastMessageTimestampMs }
        }.onFailure { err ->
            Log.w(TAG, "chats_index.json deserialization failed — clearing corrupt cache for full sync: ${err.message}")
            safeDeleteFile(modernFile)
        }.getOrDefault(emptyList())
    }

    private fun readPerChatMessages(context: Context, uid: String, chatId: String): CachedChatMessages {
        val chatFile = perChatFile(context, chatId)
        return runCatching {
            val raw = safeReadText(chatFile)?.takeIf { it.isNotBlank() }
            if (raw != null) {
                val obj = JSONObject(raw)
                val ownerUid = obj.optString("uid").trim()
                if (ownerUid.isNotBlank() && ownerUid != uid) {
                    return CachedChatMessages(emptyList(), 0L)
                }
                val updatedAt = obj.optLong("updatedAt", 0L)
                val arr = obj.optJSONArray("messages")
                val list = ArrayList<ChatMessage>(arr?.length() ?: 0)
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val mObj = arr.optJSONObject(i) ?: continue
                        decodeChatMessage(mObj)?.let { list.add(it) }
                    }
                }
                if (isCacheStale(updatedAt, chatFile)) {
                    // Cache is older than 30 days: reset ONLY the delta cursor (lastSyncedMessageTimestamp = 0L)
                    // so Firestore runs a clean background full-sync without crashing or blanking cached UI.
                    Log.i(TAG, "chat_$chatId.json is older than 30 days — resetting delta cursor to 0 for full sync")
                    runCatching {
                        obj.put("lastSyncedMessageTimestamp", 0L)
                        obj.put("updatedAt", System.currentTimeMillis())
                        atomicWriteText(chatFile, obj.toString())
                    }
                    return CachedChatMessages(
                        messages = list.takeLast(MAX_MESSAGES_PER_CHAT),
                        lastSyncedMessageTimestamp = 0L
                    )
                }
                val syncedTs = maxOf(
                    obj.optLong("lastSyncedMessageTimestamp", 0L),
                    list.maxOfOrNull { it.createdAt?.toDate()?.time ?: it.serverTimestampMs } ?: 0L
                )
                return CachedChatMessages(messages = list.takeLast(MAX_MESSAGES_PER_CHAT), lastSyncedMessageTimestamp = syncedTs)
            }
            // One-time graceful fallback to legacy bundled messages_{uid}.json if present
            val legacyFile = legacyMessagesFile(context, uid)
            if (isCacheStale(0L, legacyFile)) {
                return CachedChatMessages(emptyList(), 0L)
            }
            val legacyMap = readLegacyMessagesMap(context, uid)
            val fallbackMsgs = legacyMap[chatId].orEmpty().takeLast(MAX_MESSAGES_PER_CHAT)
            val fallbackTs = fallbackMsgs.maxOfOrNull { it.createdAt?.toDate()?.time ?: it.serverTimestampMs } ?: 0L
            CachedChatMessages(messages = fallbackMsgs, lastSyncedMessageTimestamp = fallbackTs)
        }.onFailure { err ->
            Log.w(TAG, "chat_$chatId.json deserialization failed — resetting stale cursor & corrupt cache: ${err.message}")
            safeDeleteFile(chatFile)
        }.getOrDefault(CachedChatMessages(emptyList(), 0L))
    }

    private fun readLegacyMessagesMap(context: Context, uid: String): Map<String, List<ChatMessage>> = runCatching {
        val raw = safeReadText(legacyMessagesFile(context, uid))?.takeIf { it.isNotBlank() } ?: return emptyMap()
        val root = JSONObject(raw)
        val out = LinkedHashMap<String, List<ChatMessage>>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val chatId = keys.next()
            val arr = root.optJSONArray(chatId) ?: continue
            val list = ArrayList<ChatMessage>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                decodeChatMessage(obj)?.let { list.add(it) }
            }
            if (list.isNotEmpty()) {
                out[chatId] = list
            }
        }
        out
    }.getOrDefault(emptyMap())

    private fun readUsersDirectory(context: Context): Map<String, UserProfile> {
        val modernFile = usersDirectoryFile(context)
        return runCatching {
            val modernRaw = safeReadText(modernFile)?.takeIf { it.isNotBlank() }
            val arr: JSONArray? = if (modernRaw != null) {
                val trimmed = modernRaw.trim()
                if (trimmed.startsWith("{")) {
                    val obj = JSONObject(trimmed)
                    val updatedAt = obj.optLong("updatedAt", 0L)
                    if (isCacheStale(updatedAt, modernFile)) {
                        Log.i(TAG, "users_directory.json is older than 30 days — resetting stale cache")
                        safeDeleteFile(modernFile)
                        null
                    } else {
                        obj.optJSONArray("users")
                    }
                } else {
                    if (isCacheStale(0L, modernFile)) {
                        safeDeleteFile(modernFile)
                        null
                    } else {
                        JSONArray(trimmed)
                    }
                }
            } else {
                val legacyFile = legacyUsersDirectoryFile(context)
                val legacyRaw = safeReadText(legacyFile)?.takeIf { it.isNotBlank() }
                if (legacyRaw != null && !isCacheStale(0L, legacyFile)) JSONArray(legacyRaw) else null
            }
            if (arr == null) return emptyMap()
            val out = LinkedHashMap<String, UserProfile>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val u = decodeUserProfile(obj) ?: continue
                val key = u.uid.ifBlank { u.id }
                if (key.isNotBlank()) out[key] = u
            }
            out
        }.onFailure { err ->
            Log.w(TAG, "users_directory.json deserialization failed — clearing corrupt cache: ${err.message}")
            safeDeleteFile(modernFile)
        }.getOrDefault(emptyMap())
    }

    private fun readRivalries(context: Context, uid: String): Map<String, LudoRivalryRecord> = runCatching {
        val raw = (safeReadText(rivalriesFile(context, uid)) ?: safeReadText(legacyRivalriesFile(context, uid)))
            ?.takeIf { it.isNotBlank() } ?: return emptyMap()
        val arr = JSONArray(raw)
        val out = LinkedHashMap<String, LudoRivalryRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val pairId = obj.optString("pairId").trim()
            if (pairId.isBlank()) continue
            val uidsArr = obj.optJSONArray("uids")
            val uids = buildList {
                if (uidsArr != null) {
                    for (j in 0 until uidsArr.length()) {
                        uidsArr.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
            out[pairId] = LudoRivalryRecord(
                pairId = pairId,
                uids = uids,
                winsByUid = decodeIntMap(obj.optJSONObject("winsByUid")),
                cutsByUid = decodeIntMap(obj.optJSONObject("cutsByUid")),
                totalMatches = obj.optInt("totalMatches", 0),
                lastMatchId = obj.optString("lastMatchId"),
                lastPlayedAt = obj.optLong("lastPlayedAt", 0L),
                chessWinsByUid = decodeIntMap(obj.optJSONObject("chessWinsByUid")),
                chessDraws = obj.optInt("chessDraws", 0),
                chessTotalMatches = obj.optInt("chessTotalMatches", 0),
                lastChessMatchId = obj.optString("lastChessMatchId")
            )
        }
        out
    }.getOrDefault(emptyMap())

    // -------------------------------------------------------------------------
    // Compact JSON Codecs
    // -------------------------------------------------------------------------

    private fun encodeUserProfile(u: UserProfile): JSONObject {
        val ls = u.effectiveLudoStats
        val cs = u.effectiveChessStats
        return JSONObject().apply {
            put("id", u.id.ifBlank { u.uid })
            put("uid", u.uid.ifBlank { u.id })
            put("username", u.username)
            put("displayName", u.displayName)
            put("email", u.email)
            put("contactEmail", u.contactEmail)
            put("phoneNumber", u.phoneNumber)
            put("phone", u.phone)
            put("dateOfBirth", u.dateOfBirth)
            put("gender", u.gender)
            put("accountSetupCompleted", u.accountSetupCompleted)
            put("profileCompleted", u.profileCompleted)
            put("photoURL", u.photoURL)
            put("bio", u.bio)
            put("statusMessage", u.statusMessage)
            put("city", u.city)
            u.latitude?.let { put("latitude", it) }
            u.longitude?.let { put("longitude", it) }
            u.locationUpdatedAt?.let { put("locationUpdatedAt", it) }
            put("interests", JSONArray(u.interests))
            put("theme", u.theme)
            put("lastSeenMs", u.lastSeen?.toDate()?.time ?: 0L)
            put("lastActiveAtMs", u.lastActiveAt?.toDate()?.time ?: 0L)
            put("createdAtMs", u.createdAt?.toDate()?.time ?: 0L)
            put("totalChats", u.totalChats)
            put("totalMessagesSent", u.totalMessagesSent)
            put("totalMediaUploaded", u.totalMediaUploaded)
            put("ludoMatchesPlayed", ls.gamesPlayed)
            put("ludoWins", ls.gamesWon)
            put(
                "ludoStats",
                JSONObject().apply {
                    put("gp", ls.gamesPlayed)
                    put("gw", ls.gamesWon)
                    put("tc", ls.totalCuts)
                    put("cs", ls.currentWinStreak)
                    put("bs", ls.bestWinStreak)
                    put("lm", ls.lastRecordedMatchId)
                }
            )
            put(
                "chessStats",
                JSONObject().apply {
                    put("elo", cs.eloRating)
                    put("rd", cs.ratingDeviation)
                    put("vol", cs.ratingVolatility)
                    put("pk", cs.peakElo)
                    put("gp", cs.gamesPlayed)
                    put("w", cs.wins)
                    put("d", cs.draws)
                    put("l", cs.losses)
                    put("aa", cs.avgAccuracyPercent)
                    put("tas", cs.totalAccuracySum)
                    put("acl", cs.avgCentipawnLoss)
                    put("br", cs.brilliantMoves)
                    put("gr", cs.greatMoves)
                    put("be", cs.bestMoves)
                    put("in", cs.inaccuracies)
                    put("ms", cs.mistakes)
                    put("mi", cs.misses)
                    put("bl", cs.blunders)
                    put("lm", cs.lastRecordedMatchId)
                    put(
                        "rm",
                        JSONArray().apply {
                            cs.recentMatches.take(10).forEach { m ->
                                put(
                                    JSONObject().apply {
                                        put("id", m.matchId)
                                        put("ou", m.opponentUid)
                                        put("on", m.opponentName)
                                        put("r", m.result)
                                        put("rs", m.reason)
                                        put("sd", m.mySide)
                                        put("tc", m.timeControl)
                                        put("ac", m.accuracyPercent)
                                        put("oac", m.opponentAccuracyPercent)
                                        put("br", m.brilliantMoves)
                                        put("gr", m.greatMoves)
                                        put("be", m.bestMoves)
                                        put("gd", m.goodMoves)
                                        put("in", m.inaccuracies)
                                        put("ms", m.mistakes)
                                        put("mi", m.misses)
                                        put("bl", m.blunders)
                                        put("acl", m.avgCentipawnLoss)
                                        put("eco", m.openingEco)
                                        put("op", m.openingName)
                                        put("src", m.analysisSource)
                                        put("rd", m.ratingDeviationAfter)
                                        put("ed", m.eloDelta)
                                        put("ea", m.eloAfter)
                                        put("mc", m.moveCount)
                                        put("mv", JSONArray(m.movesSan.take(160)))
                                        put("ec", JSONArray(m.evalCurveWhiteWinPct.take(161)))
                                        put("at", m.playedAtMs)
                                    }
                                )
                            }
                        }
                    )
                }
            )
            val sps = u.effectiveStrikePitchStats
            put(
                "strikePitchStats",
                JSONObject().apply {
                    put("gp", sps.gamesPlayed)
                    put("w", sps.wins)
                    put("l", sps.losses)
                    put("gs", sps.goalsScored)
                    put("gc", sps.goalsConceded)
                    put("sh", sps.totalShots)
                    put("sv", sps.totalSaves)
                    put("cs", sps.currentWinStreak)
                    put("bs", sps.bestWinStreak)
                    put("lm", sps.lastRecordedMatchId)
                    put(
                        "rm",
                        JSONArray().apply {
                            sps.recentMatches.take(10).forEach { m ->
                                put(
                                    JSONObject().apply {
                                        put("id", m.matchId)
                                        put("on", m.opponentName)
                                        put("r", m.result)
                                        put("ms", m.myScore)
                                        put("os", m.opponentScore)
                                        put("sh", m.shots)
                                        put("sv", m.saves)
                                        put("st", m.stadium)
                                        put("fm", m.formatBadge)
                                        put("ol", m.isOnline)
                                        put("at", m.playedAtMs)
                                    }
                                )
                            }
                        }
                    )
                }
            )
            put("role", u.role)
            put("isAdmin", u.isAdmin)
            put("isSuperAdmin", u.isSuperAdmin)
            put("hiddenFromWorld", u.hiddenFromWorld)
            put("showInWorld", u.showInWorld)
            put("hasPasswordLinked", u.hasPasswordLinked)
            put("blockedUids", JSONArray(u.blockedUids))
            put("blockedBy", JSONArray(u.blockedBy))
            put("followersCount", u.followersCount.coerceAtLeast(0))
            put("followingCount", u.followingCount.coerceAtLeast(0))
        }
    }

    private fun decodeUserProfile(obj: JSONObject): UserProfile? {
        val uid = obj.optString("uid").ifBlank { obj.optString("id") }.trim()
        if (uid.isBlank()) return null
        val lsObj = obj.optJSONObject("ludoStats")
        val stats = LudoProfileStats(
            gamesPlayed = lsObj?.optInt("gp", obj.optInt("ludoMatchesPlayed", 0)) ?: obj.optInt("ludoMatchesPlayed", 0),
            gamesWon = lsObj?.optInt("gw", obj.optInt("ludoWins", 0)) ?: obj.optInt("ludoWins", 0),
            totalCuts = lsObj?.optInt("tc", 0) ?: 0,
            currentWinStreak = lsObj?.optInt("cs", 0) ?: 0,
            bestWinStreak = lsObj?.optInt("bs", 0) ?: 0,
            lastRecordedMatchId = lsObj?.optString("lm").orEmpty()
        )
        val csObj = obj.optJSONObject("chessStats")
        val chessStats = if (csObj == null) {
            ChessProfileStats()
        } else {
            val rmArr = csObj.optJSONArray("rm")
            val recentMatches = buildList {
                if (rmArr != null) {
                    for (i in 0 until rmArr.length()) {
                        val m = rmArr.optJSONObject(i) ?: continue
                        val mvArr = m.optJSONArray("mv")
                        val mvList = buildList {
                            if (mvArr != null) {
                                for (j in 0 until mvArr.length().coerceAtMost(160)) {
                                    mvArr.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                        }
                        val ecArr = m.optJSONArray("ec")
                        val ecList = buildList {
                            if (ecArr != null) {
                                for (j in 0 until ecArr.length().coerceAtMost(161)) {
                                    add(ecArr.optInt(j, 50))
                                }
                            }
                        }
                        add(
                            ChessMatchSummary(
                                matchId = m.optString("id"),
                                opponentUid = m.optString("ou"),
                                opponentName = m.optString("on"),
                                result = m.optString("r", "DRAW"),
                                reason = m.optString("rs"),
                                mySide = m.optString("sd", "WHITE"),
                                timeControl = m.optString("tc", "5 min"),
                                accuracyPercent = m.optInt("ac", 0),
                                opponentAccuracyPercent = m.optInt("oac", 0),
                                brilliantMoves = m.optInt("br", 0),
                                greatMoves = m.optInt("gr", 0),
                                bestMoves = m.optInt("be", 0),
                                goodMoves = m.optInt("gd", 0),
                                inaccuracies = m.optInt("in", 0),
                                mistakes = m.optInt("ms", 0),
                                misses = m.optInt("mi", 0),
                                blunders = m.optInt("bl", 0),
                                avgCentipawnLoss = m.optInt("acl", 0),
                                openingEco = m.optString("eco"),
                                openingName = m.optString("op"),
                                analysisSource = m.optString("src"),
                                ratingDeviationAfter = m.optDouble("rd", 350.0),
                                eloDelta = m.optInt("ed", 0),
                                eloAfter = m.optInt("ea", 1000),
                                moveCount = m.optInt("mc", 0),
                                movesSan = mvList,
                                evalCurveWhiteWinPct = ecList,
                                playedAtMs = m.optLong("at", 0L)
                            )
                        )
                    }
                }
            }.take(10)
            val eloVal = csObj.optInt("elo", 1000).coerceAtLeast(100)
            ChessProfileStats(
                eloRating = eloVal,
                ratingDeviation = csObj.optDouble("rd", 350.0).coerceIn(30.0, 350.0),
                ratingVolatility = csObj.optDouble("vol", 0.06).coerceIn(0.01, 0.15),
                peakElo = csObj.optInt("pk", eloVal).coerceAtLeast(eloVal),
                gamesPlayed = csObj.optInt("gp", 0),
                wins = csObj.optInt("w", 0),
                draws = csObj.optInt("d", 0),
                losses = csObj.optInt("l", 0),
                avgAccuracyPercent = csObj.optInt("aa", 0),
                totalAccuracySum = csObj.optInt("tas", 0),
                avgCentipawnLoss = csObj.optInt("acl", 0),
                brilliantMoves = csObj.optInt("br", 0),
                greatMoves = csObj.optInt("gr", 0),
                bestMoves = csObj.optInt("be", 0),
                inaccuracies = csObj.optInt("in", 0),
                mistakes = csObj.optInt("ms", 0),
                misses = csObj.optInt("mi", 0),
                blunders = csObj.optInt("bl", 0),
                lastRecordedMatchId = csObj.optString("lm"),
                recentMatches = recentMatches
            )
        }
        val spObj = obj.optJSONObject("strikePitchStats")
        val strikePitchStats = if (spObj == null) {
            StrikePitchProfileStats()
        } else {
            val spArr = spObj.optJSONArray("rm")
            val spRecent = buildList {
                if (spArr != null) {
                    for (i in 0 until spArr.length()) {
                        val m = spArr.optJSONObject(i) ?: continue
                        add(
                            StrikePitchMatchSummary(
                                matchId = m.optString("id"),
                                opponentName = m.optString("on"),
                                result = m.optString("r", "WIN"),
                                myScore = m.optInt("ms", 0),
                                opponentScore = m.optInt("os", 0),
                                shots = m.optInt("sh", 0),
                                saves = m.optInt("sv", 0),
                                stadium = m.optString("st"),
                                formatBadge = m.optString("fm", "FT5"),
                                isOnline = m.optBoolean("ol", false),
                                playedAtMs = m.optLong("at", 0L)
                            )
                        )
                    }
                }
            }.take(10)
            StrikePitchProfileStats(
                gamesPlayed = spObj.optInt("gp", 0),
                wins = spObj.optInt("w", 0),
                losses = spObj.optInt("l", 0),
                goalsScored = spObj.optInt("gs", 0),
                goalsConceded = spObj.optInt("gc", 0),
                totalShots = spObj.optInt("sh", 0),
                totalSaves = spObj.optInt("sv", 0),
                currentWinStreak = spObj.optInt("cs", 0),
                bestWinStreak = spObj.optInt("bs", 0),
                lastRecordedMatchId = spObj.optString("lm"),
                recentMatches = spRecent
            )
        }
        return UserProfile(
            id = uid,
            uid = uid,
            username = obj.optString("username"),
            displayName = obj.optString("displayName"),
            email = obj.optString("email"),
            contactEmail = obj.optString("contactEmail"),
            phoneNumber = obj.optString("phoneNumber").ifBlank { obj.optString("phone") },
            phone = obj.optString("phone").ifBlank { obj.optString("phoneNumber") },
            dateOfBirth = obj.optString("dateOfBirth"),
            gender = obj.optString("gender"),
            accountSetupCompleted = obj.optBoolean("accountSetupCompleted", false),
            profileCompleted = obj.optBoolean("profileCompleted", false),
            photoURL = obj.optString("photoURL"),
            bio = obj.optString("bio"),
            statusMessage = obj.optString("statusMessage"),
            city = obj.optString("city"),
            latitude = if (obj.has("latitude") && !obj.isNull("latitude")) obj.optDouble("latitude").takeIf { !it.isNaN() } else null,
            longitude = if (obj.has("longitude") && !obj.isNull("longitude")) obj.optDouble("longitude").takeIf { !it.isNaN() } else null,
            locationUpdatedAt = if (obj.has("locationUpdatedAt") && !obj.isNull("locationUpdatedAt")) obj.optLong("locationUpdatedAt", 0L).takeIf { it > 0L } else null,
            interests = decodeStringList(obj.optJSONArray("interests")),
            theme = obj.optString("theme", "noir"),
            lastSeen = obj.optLong("lastSeenMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) },
            lastActiveAt = obj.optLong("lastActiveAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) },
            createdAt = obj.optLong("createdAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) },
            totalChats = obj.optInt("totalChats", 0),
            totalMessagesSent = obj.optInt("totalMessagesSent", 0),
            totalMediaUploaded = obj.optInt("totalMediaUploaded", 0),
            ludoMatchesPlayed = stats.gamesPlayed,
            ludoWins = stats.gamesWon,
            ludoStats = stats,
            chessStats = chessStats,
            strikePitchStats = strikePitchStats,
            role = obj.optString("role"),
            isAdmin = obj.optBoolean("isAdmin", false),
            isSuperAdmin = obj.optBoolean("isSuperAdmin", false),
            hiddenFromWorld = obj.optBoolean("hiddenFromWorld", false),
            showInWorld = obj.optBoolean("showInWorld", true),
            hasPasswordLinked = obj.optBoolean("hasPasswordLinked", false),
            blockedUids = decodeStringList(obj.optJSONArray("blockedUids")),
            blockedBy = decodeStringList(obj.optJSONArray("blockedBy")),
            followersCount = obj.optInt("followersCount", 0).coerceAtLeast(0),
            followingCount = obj.optInt("followingCount", 0).coerceAtLeast(0)
        )
    }

    private fun encodeChatRoom(room: ChatRoom): JSONObject = JSONObject().apply {
        put("id", room.id)
        put("isGroup", room.isGroup)
        put("groupName", room.groupName ?: "")
        put("groupDescription", room.groupDescription)
        put("groupIconUrl", room.groupIconUrl)
        put("createdBy", room.createdBy)
        put("adminIds", JSONArray(room.adminIds))
        put("onlyAdminsCanSend", room.onlyAdminsCanSend)
        put("onlyAdminsCanEditInfo", room.onlyAdminsCanEditInfo)
        put("onlyAdminsCanAddMembers", room.onlyAdminsCanAddMembers)
        put("lastMessageText", room.lastMessageText)
        put("lastMessageSenderId", room.lastMessageSenderId)
        put("lastMessageStatus", room.lastMessageStatus)
        put("lastMessageTimestampMs", room.effectiveSortTimestampMs)
        put("updatedAtMs", maxOf(room.updatedAtMs, room.effectiveSortTimestampMs))
        put("participantIds", JSONArray(room.participantIds))
        put(
            "participantInfo",
            JSONObject().apply {
                room.participantInfo.forEach { (pUid, info) ->
                    put(
                        pUid,
                        JSONObject().apply {
                            put("d", info.displayName)
                            put("p", info.photoURL)
                            put("u", info.username)
                        }
                    )
                }
            }
        )
        put("unreadCount", JSONObject().apply { room.unreadCount.forEach { (k, v) -> put(k, v) } })
        put("deliveryCursors", JSONObject().apply { room.deliveryCursors.forEach { (k, v) -> put(k, v) } })
        put("readCursors", JSONObject().apply { room.readCursors.forEach { (k, v) -> put(k, v) } })
        put("lastReadAtMs", JSONObject().apply {
            room.lastReadAt.forEach { (k, v) -> put(k, v.toDate().time) }
        })
        put("lastDeliveredAtMs", JSONObject().apply {
            room.lastDeliveredAt.forEach { (k, v) -> put(k, v.toDate().time) }
        })
        put("mutedBy", JSONArray(room.mutedBy))
    }

    private fun decodeChatRoom(obj: JSONObject): ChatRoom? {
        val id = obj.optString("id").trim()
        if (id.isBlank()) return null
        val pInfoObj = obj.optJSONObject("participantInfo")
        val participantInfo = LinkedHashMap<String, ParticipantSummary>()
        if (pInfoObj != null) {
            val keys = pInfoObj.keys()
            while (keys.hasNext()) {
                val pUid = keys.next()
                val pObj = pInfoObj.optJSONObject(pUid) ?: continue
                participantInfo[pUid] = ParticipantSummary(
                    displayName = pObj.optString("d"),
                    photoURL = pObj.optString("p"),
                    username = pObj.optString("u")
                )
            }
        }
        val tsMs = obj.optLong("lastMessageTimestampMs", 0L)
        val updatedMs = obj.optLong("updatedAtMs", tsMs)
        val lastReadAtMap = decodeLongMap(obj.optJSONObject("lastReadAtMs"))
            .filterValues { it > 0L }
            .mapValues { (_, ms) -> Timestamp(Date(ms)) }
        val lastDeliveredAtMap = decodeLongMap(obj.optJSONObject("lastDeliveredAtMs"))
            .filterValues { it > 0L }
            .mapValues { (_, ms) -> Timestamp(Date(ms)) }
        return ChatRoom(
            id = id,
            isGroup = obj.optBoolean("isGroup", false),
            groupName = obj.optString("groupName").takeIf { it.isNotBlank() },
            groupDescription = obj.optString("groupDescription"),
            groupIconUrl = obj.optString("groupIconUrl"),
            createdBy = obj.optString("createdBy"),
            adminIds = decodeStringList(obj.optJSONArray("adminIds")),
            onlyAdminsCanSend = obj.optBoolean("onlyAdminsCanSend", false),
            onlyAdminsCanEditInfo = obj.optBoolean("onlyAdminsCanEditInfo", false),
            onlyAdminsCanAddMembers = obj.optBoolean("onlyAdminsCanAddMembers", false),
            participantIds = decodeStringList(obj.optJSONArray("participantIds")),
            participantInfo = participantInfo,
            lastMessageText = obj.optString("lastMessageText"),
            lastMessageSenderId = obj.optString("lastMessageSenderId"),
            lastMessageStatus = obj.optString("lastMessageStatus", "sent"),
            lastMessageAt = tsMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) },
            lastReadAt = lastReadAtMap,
            lastDeliveredAt = lastDeliveredAtMap,
            unreadCount = decodeIntMap(obj.optJSONObject("unreadCount")),
            deliveryCursors = decodeLongMap(obj.optJSONObject("deliveryCursors")),
            readCursors = decodeLongMap(obj.optJSONObject("readCursors")),
            mutedBy = decodeStringList(obj.optJSONArray("mutedBy")),
            lastMessageTimestampMs = tsMs,
            updatedAtMs = updatedMs
        )
    }

    private fun encodeChatMessage(m: ChatMessage): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("sid", m.senderId)
        put("sn", m.senderName)
        put("ty", m.type)
        put("tx", m.text)
        m.mediaUrl?.let { put("mu", it) }
        if (m.mediaUrls.isNotEmpty()) put("mus", JSONArray(m.mediaUrls))
        if (m.mediaItems.isNotEmpty()) {
            put(
                "mi",
                JSONArray().apply {
                    m.mediaItems.forEach { item ->
                        put(
                            JSONObject().apply {
                                put("u", item.url)
                                put("t", item.thumbnailUrl)
                                put("k", item.type)
                                put("w", item.width)
                                put("h", item.height)
                                put("d", item.durationMs)
                            }
                        )
                    }
                }
            )
        }
        m.thumbnailUrl?.let { put("tu", it) }
        if (m.mediaThumbnailUrl.isNotBlank()) put("mtu", m.mediaThumbnailUrl)
        if (m.mediaDurationMs > 0L) put("md", m.mediaDurationMs)
        if (m.albumId.isNotBlank()) put("aid", m.albumId)
        m.fileName?.let { put("fn", it) }
        m.fileSize?.let { put("fs", it) }
        m.durationSec?.let { put("ds", it) }
        if (m.gameType.isNotBlank()) put("gt", m.gameType)
        if (m.roomCode.isNotBlank()) put("rc", m.roomCode)
        if (m.roomId.isNotBlank()) put("ri", m.roomId)
        if (m.hostUid.isNotBlank()) put("hu", m.hostUid)
        if (m.metaLabel.isNotBlank()) put("ml", m.metaLabel)
        if (m.reactions.isNotEmpty()) {
            put(
                "rx",
                JSONObject().apply {
                    m.reactions.forEach { (emoji, uids) -> put(emoji, JSONArray(uids)) }
                }
            )
        }
        if (m.edited) put("ed", true)
        m.editedAt?.let { put("ea", it) }
        val tsMs = m.createdAt?.toDate()?.time ?: m.serverTimestampMs
        put("ts", tsMs)
        m.replyTo?.let { r ->
            put(
                "rp",
                JSONObject().apply {
                    put("id", r.messageId)
                    put("sn", r.senderName)
                    put("tx", r.textSnippet)
                    put("sid", r.senderId)
                }
            )
        }
        if (m.deleted) put("del", true)
        if (m.deletedForEveryone) put("dfe", true)
        m.deletedByAdminName?.let { put("dba", it) }
        if (m.deletedForUids.isNotEmpty()) put("dfu", JSONArray(m.deletedForUids))
        if (m.forwarded) put("fw", true)
        if (m.mentions.isNotEmpty()) put("mn", JSONArray(m.mentions))
        put("st", m.status)
        if (m.deliveredTo.isNotEmpty()) {
            put("dt", JSONObject().apply { m.deliveredTo.forEach { (k, v) -> put(k, v) } })
        }
        if (m.readBy.isNotEmpty()) {
            put("rb", JSONObject().apply { m.readBy.forEach { (k, v) -> put(k, v) } })
        }
    }

    private fun decodeChatMessage(obj: JSONObject): ChatMessage? {
        val id = obj.optString("id").trim()
        if (id.isBlank()) return null
        val tsMs = obj.optLong("ts", 0L)
        val mediaItemsArr = obj.optJSONArray("mi")
        val mediaItems = buildList {
            if (mediaItemsArr != null) {
                for (i in 0 until mediaItemsArr.length()) {
                    val o = mediaItemsArr.optJSONObject(i) ?: continue
                    val url = o.optString("u")
                    if (url.isNotBlank()) {
                        add(
                            MediaItem(
                                url = url,
                                thumbnailUrl = o.optString("t"),
                                type = o.optString("k", "image"),
                                width = o.optInt("w", 0),
                                height = o.optInt("h", 0),
                                durationMs = o.optLong("d", 0L)
                            )
                        )
                    }
                }
            }
        }
        val reactionsObj = obj.optJSONObject("rx")
        val reactions = LinkedHashMap<String, List<String>>()
        if (reactionsObj != null) {
            val keys = reactionsObj.keys()
            while (keys.hasNext()) {
                val emoji = keys.next()
                reactions[emoji] = decodeStringList(reactionsObj.optJSONArray(emoji))
            }
        }
        val replyObj = obj.optJSONObject("rp")
        val replyTo = replyObj?.let {
            ReplyPreview(
                messageId = it.optString("id"),
                senderName = it.optString("sn"),
                textSnippet = it.optString("tx"),
                senderId = it.optString("sid")
            )
        }
        val status = obj.optString("st", "sent")
        val deliveryStatus = when (status.lowercase()) {
            "read", "seen" -> MessageDeliveryStatus.SEEN
            "delivered" -> MessageDeliveryStatus.DELIVERED
            "sending" -> MessageDeliveryStatus.SENDING
            else -> MessageDeliveryStatus.SENT
        }
        return ChatMessage(
            id = id,
            senderId = obj.optString("sid"),
            senderName = obj.optString("sn"),
            type = obj.optString("ty", MessageType.TEXT.wireValue),
            text = obj.optString("tx"),
            mediaUrl = obj.optString("mu").takeIf { it.isNotBlank() },
            mediaUrls = decodeStringList(obj.optJSONArray("mus")),
            mediaItems = mediaItems,
            thumbnailUrl = obj.optString("tu").takeIf { it.isNotBlank() },
            mediaThumbnailUrl = obj.optString("mtu"),
            mediaDurationMs = obj.optLong("md", 0L),
            albumId = obj.optString("aid"),
            fileName = obj.optString("fn").takeIf { it.isNotBlank() },
            fileSize = if (obj.has("fs")) obj.optLong("fs") else null,
            durationSec = if (obj.has("ds")) obj.optLong("ds") else null,
            gameType = obj.optString("gt"),
            roomCode = obj.optString("rc"),
            roomId = obj.optString("ri"),
            hostUid = obj.optString("hu"),
            metaLabel = obj.optString("ml"),
            reactions = reactions,
            edited = obj.optBoolean("ed", false),
            editedAt = if (obj.has("ea") && !obj.isNull("ea")) obj.optLong("ea").takeIf { it > 0L } else null,
            createdAt = tsMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) },
            replyTo = replyTo,
            deleted = obj.optBoolean("del", false),
            deletedForEveryone = obj.optBoolean("dfe", false),
            deletedByAdminName = obj.optString("dba").takeIf { it.isNotBlank() },
            deletedForUids = decodeStringList(obj.optJSONArray("dfu")),
            forwarded = obj.optBoolean("fw", false),
            mentions = decodeStringList(obj.optJSONArray("mn")),
            status = status,
            deliveredTo = decodeLongMap(obj.optJSONObject("dt")),
            readBy = decodeLongMap(obj.optJSONObject("rb")),
            isPendingLocal = false,
            deliveryStatus = deliveryStatus,
            serverTimestampMs = tsMs
        )
    }

    private fun decodeStringList(arr: JSONArray?): List<String> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optString(i).takeIf { it.isNotBlank() }?.let { out.add(it) }
        }
        return out
    }

    private fun decodeIntMap(obj: JSONObject?): Map<String, Int> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optInt(k, 0)
        }
        return out
    }

    private fun decodeLongMap(obj: JSONObject?): Map<String, Long> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optLong(k, 0L)
        }
        return out
    }
}
