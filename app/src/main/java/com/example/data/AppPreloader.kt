package com.example.data

import android.content.Context
import android.util.Log
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.ludo.LudoChampionEntry
import com.example.ludo.LudoRepository
import com.example.ui.components.MorganGifImageLoader
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

/**
 * Instant-startup disk snapshot + background live sync preloader.
 *
 * 1. `hydrateFromDiskSync(context, uid)` loads the last saved chat list from a compact local JSON
 *    snapshot in < 8ms on frame 1 so the Messages screen renders real conversations immediately
 *    with ZERO 3–4s splash screen wait.
 * 2. `startPreload(context, uid)` reconciles live Firestore data, recent messages, and Coil media
 *    cache silently in the background while exposing `isLiveSyncing` for a subtle header sync pill.
 */
object AppPreloader {
    private const val TAG = "AppPreloader"
    private const val PREFS_NAME = "morgan_instant_cache_v1"
    private const val KEY_CHATS_PREFIX = "chats_snapshot_"
    private const val KEY_MUTED_CHATS_PREFIX = "muted_chats_"
    private const val MAX_DISK_CHATS = 35
    private const val RECENT_CHATS_PREFETCH_LIMIT = 10
    private const val RECENT_MESSAGES_PER_CHAT = 30L
    private const val MAX_MEDIA_PREFETCHES = 48

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var activeUid: String? = null
    private var preloadJob: Job? = null
    private var persistJob: Job? = null

    private val _usersById = MutableStateFlow<Map<String, UserProfile>>(emptyMap())
    val usersById: StateFlow<Map<String, UserProfile>> = _usersById.asStateFlow()

    private val _cachedChats = MutableStateFlow<List<ChatRoom>>(emptyList())
    val cachedChats: StateFlow<List<ChatRoom>> = _cachedChats.asStateFlow()

    private val _cachedMessagesByChatId = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val cachedMessagesByChatId: StateFlow<Map<String, List<ChatMessage>>> = _cachedMessagesByChatId.asStateFlow()

    private val _cachedTopChampions = MutableStateFlow<List<LudoChampionEntry>>(emptyList())
    val cachedTopChampions: StateFlow<List<LudoChampionEntry>> = _cachedTopChampions.asStateFlow()

    private val _preloadProgress = MutableStateFlow(0f)
    val preloadProgress: StateFlow<Float> = _preloadProgress.asStateFlow()

    private val _isInitialCacheReady = MutableStateFlow(false)
    val isInitialCacheReady: StateFlow<Boolean> = _isInitialCacheReady.asStateFlow()

    private val _isLiveSyncing = MutableStateFlow(false)
    val isLiveSyncing: StateFlow<Boolean> = _isLiveSyncing.asStateFlow()

    /**
     * Synchronously hydrates `_cachedChats` from compact local disk JSON before the first Compose
     * frame draws so returning users see their exact conversations immediately on app open.
     */
    @Synchronized
    fun hydrateFromDiskSync(context: Context, uid: String): List<ChatRoom> {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return emptyList()
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (activeUid == cleanUid && _cachedChats.value.isNotEmpty()) {
            return _cachedChats.value
        }
        val restored = readChatsSnapshotFromDisk(appCtx, cleanUid)
        if (restored.isNotEmpty()) {
            _cachedChats.value = restored
            _isInitialCacheReady.value = true
        }
        return restored
    }

    fun markLiveChatsSynced() {
        _isLiveSyncing.value = false
        _isInitialCacheReady.value = true
    }

    fun isChatMutedLocally(context: Context, chatId: String): Boolean {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return false
        val uid = activeUid ?: MorganLiveSyncService.getSavedUid(context) ?: return false
        return runCatching {
            val muted = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getStringSet(KEY_MUTED_CHATS_PREFIX + uid, emptySet())
                .orEmpty()
            cleanChatId in muted
        }.getOrDefault(false)
    }

    fun updateCachedChats(rooms: List<ChatRoom>) {
        if (rooms.isNotEmpty() || _cachedChats.value.isNotEmpty()) {
            _cachedChats.value = rooms
            val uid = activeUid
            val ctx = appContextRef
            if (!uid.isNullOrBlank() && ctx != null) {
                scheduleDiskPersist(ctx, uid, rooms)
                persistMutedChatIds(ctx, uid, rooms)
            }
        }
    }

    private fun persistMutedChatIds(context: Context, uid: String, rooms: List<ChatRoom>) {
        runCatching {
            val mutedIds = rooms
                .filter { uid in it.mutedBy }
                .map { it.id }
                .toSet()
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putStringSet(KEY_MUTED_CHATS_PREFIX + uid, mutedIds)
                .apply()
        }
    }

    fun updateCachedMessages(chatId: String, messages: List<ChatMessage>) {
        if (chatId.isBlank()) return
        _cachedMessagesByChatId.update { current ->
            current + (chatId to messages.takeLast(40))
        }
    }

    fun updateCachedUsers(users: List<UserProfile>) {
        if (users.isEmpty()) return
        _usersById.update { current ->
            val next = current.toMutableMap()
            users.forEach { u ->
                val key = u.uid.ifBlank { u.id }
                if (key.isNotBlank()) next[key] = u
            }
            next
        }
    }

    fun updateTopChampions(champions: List<LudoChampionEntry>) {
        if (champions.isNotEmpty()) {
            _cachedTopChampions.value = champions
        }
    }

    @Synchronized
    fun startPreload(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (activeUid == cleanUid && (_isInitialCacheReady.value || preloadJob?.isActive == true)) {
            return
        }
        preloadJob?.cancel()
        activeUid = cleanUid
        _preloadProgress.value = 0.12f
        _isLiveSyncing.value = true

        // Ensure disk cache is already populated if caller didn't call hydrateFromDiskSync first
        if (_cachedChats.value.isEmpty()) {
            val restored = readChatsSnapshotFromDisk(appCtx, cleanUid)
            if (restored.isNotEmpty()) {
                _cachedChats.value = restored
                _isInitialCacheReady.value = true
            }
        }

        preloadJob = scope.launch {
            runCatching { FeedbackManager.init(appCtx) }
            val firestore = FirebaseProvider.getFirestore(appCtx).getOrNull()
            val auth = FirebaseProvider.getAuth(appCtx).getOrNull()
            if (firestore == null || auth == null) {
                _preloadProgress.value = 1f
                _isInitialCacheReady.value = true
                _isLiveSyncing.value = false
                return@launch
            }
            val parserRepo = ChatRepository(firestore, auth)

            // Phase 1: Firestore local SQLite cache read (instant fallback if SharedPreferences was empty)
            val cacheChatsDeferred = async { fetchChatsWithSource(firestore, parserRepo, cleanUid, Source.CACHE) }
            val cacheUsersDeferred = async { fetchUsersWithSource(firestore, parserRepo, Source.CACHE) }
            val cacheChats = cacheChatsDeferred.await()
            val cacheUsers = cacheUsersDeferred.await()

            if (cacheChats.isNotEmpty()) {
                _cachedChats.value = cacheChats
                scheduleDiskPersist(appCtx, cleanUid, cacheChats)
            }
            if (cacheUsers.isNotEmpty()) {
                updateCachedUsers(cacheUsers)
            }
            _preloadProgress.value = 0.40f
            _isInitialCacheReady.value = true

            // Phase 2: Live server reconciliation in background (never blocks UI!)
            val liveChatsDeferred = async { fetchChatsWithSource(firestore, parserRepo, cleanUid, Source.DEFAULT) }
            val liveUsersDeferred = async { fetchUsersWithSource(firestore, parserRepo, Source.DEFAULT) }
            val champsDeferred = async {
                runCatching { LudoRepository().fetchTopChampions(limit = 3) }.getOrDefault(emptyList())
            }

            val liveChats = liveChatsDeferred.await()
            val liveUsers = liveUsersDeferred.await()
            val champs = champsDeferred.await()

            if (liveChats.isNotEmpty()) {
                _cachedChats.value = liveChats
                scheduleDiskPersist(appCtx, cleanUid, liveChats)
            }
            if (liveUsers.isNotEmpty()) updateCachedUsers(liveUsers)
            if (champs.isNotEmpty()) _cachedTopChampions.value = champs

            _preloadProgress.value = 0.72f
            _isInitialCacheReady.value = true
            _isLiveSyncing.value = false

            // Phase 3: Background prefetch latest messages + Coil avatars/media
            val roomsToWarm = _cachedChats.value.take(RECENT_CHATS_PREFETCH_LIMIT)
            val imageUrls = LinkedHashSet<String>()

            liveUsers.forEach { u ->
                if (u.photoURL.startsWith("http")) imageUrls.add(u.photoURL)
            }
            roomsToWarm.forEach { room ->
                if (room.groupIconUrl.startsWith("http")) imageUrls.add(room.groupIconUrl)
                room.participantInfo.values.forEach { info ->
                    if (info.photoURL.startsWith("http")) imageUrls.add(info.photoURL)
                }
            }

            val fetchedMessages = roomsToWarm.map { room ->
                async {
                    val msgs = fetchRecentMessages(firestore, parserRepo, room.id)
                    room.id to msgs
                }
            }.awaitAll()

            fetchedMessages.forEach { (chatId, msgs) ->
                if (msgs.isNotEmpty()) {
                    updateCachedMessages(chatId, msgs)
                    msgs.takeLast(6).forEach { msg ->
                        msg.mediaUrl?.takeIf { it.startsWith("http") }?.let { imageUrls.add(it) }
                        msg.mediaUrls.forEach { u ->
                            if (u.startsWith("http")) imageUrls.add(u)
                        }
                    }
                }
            }

            val imageLoader = MorganGifImageLoader.get(appCtx)
            imageUrls.take(MAX_MEDIA_PREFETCHES).forEach { url ->
                runCatching {
                    val req = ImageRequest.Builder(appCtx)
                        .data(url)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build()
                    imageLoader.enqueue(req)
                }
            }

            _preloadProgress.value = 1f
            _isInitialCacheReady.value = true
            _isLiveSyncing.value = false
        }
    }

    @Synchronized
    fun clearOnSignOut(context: Context? = appContextRef) {
        val prevUid = activeUid
        preloadJob?.cancel()
        preloadJob = null
        persistJob?.cancel()
        persistJob = null
        activeUid = null
        _usersById.value = emptyMap()
        _cachedChats.value = emptyList()
        _cachedMessagesByChatId.value = emptyMap()
        _cachedTopChampions.value = emptyList()
        _preloadProgress.value = 0f
        _isInitialCacheReady.value = false
        _isLiveSyncing.value = false
        if (context != null && !prevUid.isNullOrBlank()) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_CHATS_PREFIX + prevUid)
                    .remove(KEY_MUTED_CHATS_PREFIX + prevUid)
                    .apply()
            }
        }
    }

    private fun scheduleDiskPersist(context: Context, uid: String, rooms: List<ChatRoom>) {
        persistJob?.cancel()
        val snapshot = rooms.take(MAX_DISK_CHATS)
        persistJob = scope.launch {
            runCatching {
                val arr = JSONArray()
                snapshot.forEach { room ->
                    val obj = JSONObject()
                    obj.put("id", room.id)
                    obj.put("isGroup", room.isGroup)
                    obj.put("groupName", room.groupName ?: "")
                    obj.put("groupDescription", room.groupDescription)
                    obj.put("groupIconUrl", room.groupIconUrl)
                    obj.put("createdBy", room.createdBy)
                    obj.put("lastMessageText", room.lastMessageText)
                    obj.put("lastMessageSenderId", room.lastMessageSenderId)
                    obj.put("lastMessageStatus", room.lastMessageStatus)
                    obj.put("lastMessageTimestampMs", room.lastMessageTimestampMs)

                    val pids = JSONArray()
                    room.participantIds.forEach { pids.put(it) }
                    obj.put("participantIds", pids)

                    val pInfo = JSONObject()
                    room.participantInfo.forEach { (pUid, info) ->
                        val pObj = JSONObject()
                        pObj.put("d", info.displayName)
                        pObj.put("p", info.photoURL)
                        pObj.put("u", info.username)
                        pInfo.put(pUid, pObj)
                    }
                    obj.put("participantInfo", pInfo)

                    val unreadObj = JSONObject()
                    room.unreadCount.forEach { (k, v) -> unreadObj.put(k, v) }
                    obj.put("unreadCount", unreadObj)

                    val delObj = JSONObject()
                    room.deliveryCursors.forEach { (k, v) -> delObj.put(k, v) }
                    obj.put("deliveryCursors", delObj)

                    val readObj = JSONObject()
                    room.readCursors.forEach { (k, v) -> readObj.put(k, v) }
                    obj.put("readCursors", readObj)

                    val mutedArr = JSONArray()
                    room.mutedBy.forEach { mutedArr.put(it) }
                    obj.put("mutedBy", mutedArr)

                    arr.put(obj)
                }
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_CHATS_PREFIX + uid, arr.toString())
                    .apply()
            }.onFailure { err ->
                Log.w(TAG, "Failed persisting instant chats snapshot: ${err.message}")
            }
        }
    }

    private fun readChatsSnapshotFromDisk(context: Context, uid: String): List<ChatRoom> {
        return runCatching {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CHATS_PREFIX + uid, null)
                ?.takeIf { it.isNotBlank() }
                ?: return emptyList()
            val arr = JSONArray(raw)
            val result = ArrayList<ChatRoom>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isBlank()) continue
                val pidsArr = obj.optJSONArray("participantIds")
                val participantIds = buildList {
                    if (pidsArr != null) {
                        for (j in 0 until pidsArr.length()) {
                            pidsArr.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                val pInfoObj = obj.optJSONObject("participantInfo")
                val participantInfo = mutableMapOf<String, ParticipantSummary>()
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
                val unreadMap = mutableMapOf<String, Int>()
                obj.optJSONObject("unreadCount")?.let { uObj ->
                    val keys = uObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        unreadMap[k] = uObj.optInt(k, 0)
                    }
                }
                val delMap = mutableMapOf<String, Long>()
                obj.optJSONObject("deliveryCursors")?.let { dObj ->
                    val keys = dObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        delMap[k] = dObj.optLong(k, 0L)
                    }
                }
                val readMap = mutableMapOf<String, Long>()
                obj.optJSONObject("readCursors")?.let { rObj ->
                    val keys = rObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        readMap[k] = rObj.optLong(k, 0L)
                    }
                }
                val mutedArr = obj.optJSONArray("mutedBy")
                val mutedBy = buildList {
                    if (mutedArr != null) {
                        for (j in 0 until mutedArr.length()) {
                            mutedArr.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                val tsMs = obj.optLong("lastMessageTimestampMs", 0L)
                val ts = if (tsMs > 0L) Timestamp(Date(tsMs)) else null
                result.add(
                    ChatRoom(
                        id = id,
                        isGroup = obj.optBoolean("isGroup", false),
                        groupName = obj.optString("groupName").takeIf { it.isNotBlank() },
                        groupDescription = obj.optString("groupDescription"),
                        groupIconUrl = obj.optString("groupIconUrl"),
                        createdBy = obj.optString("createdBy"),
                        participantIds = participantIds,
                        participantInfo = participantInfo,
                        lastMessageText = obj.optString("lastMessageText"),
                        lastMessageSenderId = obj.optString("lastMessageSenderId"),
                        lastMessageStatus = obj.optString("lastMessageStatus", "sent"),
                        lastMessageAt = ts,
                        unreadCount = unreadMap,
                        deliveryCursors = delMap,
                        readCursors = readMap,
                        mutedBy = mutedBy,
                        lastMessageTimestampMs = tsMs
                    )
                )
            }
            result.sortedByDescending { it.lastMessageTimestampMs }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchChatsWithSource(
        firestore: FirebaseFirestore,
        parserRepo: ChatRepository,
        uid: String,
        source: Source
    ): List<ChatRoom> = runCatching {
        val snap = firestore.collection("chats")
            .whereArrayContains("participantIds", uid)
            .get(source)
            .await()
        snap.documents
            .mapNotNull { doc -> runCatching { parserRepo.parseChatRoomSnapshot(doc) }.getOrNull() }
            .filterNot { it.deletedForEveryone }
            .sortedByDescending { it.lastMessageTimestampMs }
    }.getOrElse { err ->
        if (source != Source.CACHE) {
            Log.w(TAG, "Preload chats failed ($source): ${err.message}")
        }
        emptyList()
    }

    private suspend fun fetchUsersWithSource(
        firestore: FirebaseFirestore,
        parserRepo: ChatRepository,
        source: Source
    ): List<UserProfile> = runCatching {
        val snap = firestore.collection("users")
            .limit(40L)
            .get(source)
            .await()
        snap.documents.mapNotNull { doc ->
            runCatching { parserRepo.parseUserProfileSnapshot(doc) }.getOrNull()
        }
    }.getOrElse { err ->
        if (source != Source.CACHE) {
            Log.w(TAG, "Preload users failed ($source): ${err.message}")
        }
        emptyList()
    }

    private suspend fun fetchRecentMessages(
        firestore: FirebaseFirestore,
        parserRepo: ChatRepository,
        chatId: String
    ): List<ChatMessage> = runCatching {
        val snap = firestore.collection("chats")
            .document(chatId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(RECENT_MESSAGES_PER_CHAT)
            .get(Source.DEFAULT)
            .await()
        snap.documents
            .mapNotNull { doc -> runCatching { parserRepo.parseChatMessageSnapshot(doc) }.getOrNull() }
            .asReversed()
    }.getOrDefault(emptyList())
}
