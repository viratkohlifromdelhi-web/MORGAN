package com.example.data

import android.content.Context
import android.os.Process
import android.util.Log
import com.example.ludo.LudoChampionEntry
import com.example.ludo.LudoRepository
import com.example.ludo.LudoRivalryRecord
import com.example.ui.components.MorganGifImageLoader
import com.example.ui.components.MorganImageRequests
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Millisecond offline-first cold-start hydrator + background delta-sync preloader.
 *
 * - Runs ZERO synchronous disk I/O on the Main thread:
 *   - Stage 1 (`hydrateFastChatIndexAsync`): reads ONLY `morgan_cache/chats_index.json` + profile
 *     on [Dispatchers.IO] so Frame 1 paints the Messages list immediately.
 *   - Stage 2 (`hydrateDeferredDataAsync`): deferred post-Frame-1 (`Idle + 250ms`), loads
 *     `users_directory.json`, rivalries, and ONLY the latest 15 messages of the top 5 recent chats.
 * - Persists every chat atomically to its own `morgan_cache/chat_{chatId}.json` (up to 150 messages
 *   + `lastSyncedMessageTimestamp`) with a 600ms per-chat debounce so a burst of messages never
 *   rewrites unrelated chats.
 * - Diffs incoming `UserProfile` updates via [OfflineSnapshotStore.hasProfileMeaningfullyChanged]
 *   so unchanged users never trigger redundant disk writes or Compose recompositions.
 */
object AppPreloader {
    private const val TAG = "AppPreloader"
    private const val PREFS_NAME = "morgan_instant_cache_v1"
    private const val KEY_MUTED_CHATS_PREFIX = "muted_chats_"
    private const val RECENT_CHATS_PREFETCH_LIMIT = 5
    private const val RECENT_MESSAGES_PER_CHAT = 15L
    private const val MAX_MEDIA_PREFETCHES = 8
    private const val PER_CHAT_PERSIST_DEBOUNCE_MS = 600L

    private val bgExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w(TAG, "Background sync coroutine caught: ${throwable.message}")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + bgExceptionHandler)

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var activeUid: String? = null
    @Volatile
    private var stage2HydratedUid: String? = null
    @Volatile
    private var lastPreloadCompletedUid: String? = null
    @Volatile
    private var lastPreloadCompletedMs: Long = 0L
    @Volatile
    private var lastUsersServerSyncMs: Long = 0L
    private var preloadJob: Job? = null
    private var hydrateJob: Job? = null
    private var stage2HydrateJob: Job? = null
    private var chatsPersistJob: Job? = null
    private var usersPersistJob: Job? = null
    private var profilePersistJob: Job? = null
    private var rivalriesPersistJob: Job? = null

    private val lastSyncedByChatId = ConcurrentHashMap<String, Long>()
    private val perChatPersistJobs = ConcurrentHashMap<String, Job>()

    private val _cachedCurrentUserProfile = MutableStateFlow<UserProfile?>(null)
    val cachedCurrentUserProfile: StateFlow<UserProfile?> = _cachedCurrentUserProfile.asStateFlow()

    private val _usersById = MutableStateFlow<Map<String, UserProfile>>(emptyMap())
    val usersById: StateFlow<Map<String, UserProfile>> = _usersById.asStateFlow()

    private val _cachedChats = MutableStateFlow<List<ChatRoom>>(emptyList())
    val cachedChats: StateFlow<List<ChatRoom>> = _cachedChats.asStateFlow()

    private val _cachedMessagesByChatId = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val cachedMessagesByChatId: StateFlow<Map<String, List<ChatMessage>>> = _cachedMessagesByChatId.asStateFlow()

    private val _cachedRivalries = MutableStateFlow<Map<String, LudoRivalryRecord>>(emptyMap())
    val cachedRivalries: StateFlow<Map<String, LudoRivalryRecord>> = _cachedRivalries.asStateFlow()

    private val _cachedTopChampions = MutableStateFlow<List<LudoChampionEntry>>(emptyList())
    val cachedTopChampions: StateFlow<List<LudoChampionEntry>> = _cachedTopChampions.asStateFlow()

    private val _preloadProgress = MutableStateFlow(0f)
    val preloadProgress: StateFlow<Float> = _preloadProgress.asStateFlow()

    private val _isInitialCacheReady = MutableStateFlow(false)
    val isInitialCacheReady: StateFlow<Boolean> = _isInitialCacheReady.asStateFlow()

    private val _isLiveSyncing = MutableStateFlow(false)
    val isLiveSyncing: StateFlow<Boolean> = _isLiveSyncing.asStateFlow()

    fun boundContext(): Context? = appContextRef

    fun lastSyncedTimestampFor(chatId: String): Long =
        lastSyncedByChatId[chatId.trim()] ?: 0L

    fun updateLastSyncedTimestamp(chatId: String, timestampMs: Long) {
        val cleanId = chatId.trim()
        if (cleanId.isBlank() || timestampMs <= 0L) return
        lastSyncedByChatId.compute(cleanId) { _, prev ->
            maxOf(prev ?: 0L, timestampMs)
        }
    }

    /**
     * Loads a chat's full local message cache (up to 150 messages + `lastSyncedMessageTimestamp`)
     * from `morgan_cache/chat_{chatId}.json` on [Dispatchers.IO] if not already fully loaded in RAM.
     */
    suspend fun loadChatMessagesFromDiskIfNeeded(
        context: Context,
        uid: String,
        chatId: String
    ): OfflineSnapshotStore.CachedChatMessages {
        val cleanChatId = chatId.trim()
        val cleanUid = uid.trim()
        if (cleanChatId.isBlank() || cleanUid.isBlank()) {
            return OfflineSnapshotStore.CachedChatMessages(emptyList(), 0L)
        }
        appContextRef = context.applicationContext
        val disk = OfflineSnapshotStore.loadChatMessages(context.applicationContext, cleanUid, cleanChatId)
        val ram = _cachedMessagesByChatId.value[cleanChatId].orEmpty()
        val merged = mergeMessagesById(disk.messages, ram)
        val syncedTs = maxOf(
            disk.lastSyncedMessageTimestamp,
            lastSyncedByChatId[cleanChatId] ?: 0L,
            merged.maxOfOrNull { messageTimestampMs(it) } ?: 0L
        )
        if (merged.isNotEmpty()) {
            _cachedMessagesByChatId.update { current -> current + (cleanChatId to merged) }
        }
        if (syncedTs > 0L) {
            updateLastSyncedTimestamp(cleanChatId, syncedTs)
        }
        return OfflineSnapshotStore.CachedChatMessages(messages = merged, lastSyncedMessageTimestamp = syncedTs)
    }

    /**
     * Stage 1 (Instant cold start): reads ONLY the tiny `chats_index.json` + `profile`
     * on [Dispatchers.IO] so Home Messages populates immediately on Frame 1 without parsing message
     * histories, World directory, rivalries, or touching Coil's 250 MB disk cache.
     */
    @Synchronized
    fun hydrateFastChatIndexAsync(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx
        RoomStateCache.init(appCtx)
        if (activeUid == cleanUid && (_isInitialCacheReady.value || hydrateJob?.isActive == true)) return
        activeUid = cleanUid

        hydrateJob?.cancel()
        hydrateJob = scope.launch {
            val stage1 = OfflineSnapshotStore.loadStage1FastIndex(appCtx, cleanUid)
            if (activeUid != cleanUid) return@launch

            stage1.profile?.let { prof ->
                if (_cachedCurrentUserProfile.value == null) {
                    _cachedCurrentUserProfile.value = prof
                }
            }
            if (stage1.chats.isNotEmpty() && _cachedChats.value.isEmpty()) {
                _cachedChats.value = stage1.chats
            }
            _isInitialCacheReady.value = true
        }
    }

    /**
     * Stage 2 (Deferred strictly AFTER Frame 1 + main-thread idle + 250ms):
     * Hydrates ONLY the latest 15 messages of the top 5 recent chats (`cachedMessagesByChatId`),
     * `users_directory.json` (`usersById`), and `cachedRivalries` at low background priority, then
     * gently warms top chat avatars & 540px media thumbnails.
     */
    fun hydrateDeferredDataAsync(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (stage2HydratedUid == cleanUid && stage2HydrateJob?.isActive == true) return
        if (stage2HydratedUid == cleanUid && _cachedMessagesByChatId.value.isNotEmpty()) return
        activeUid = cleanUid
        stage2HydratedUid = cleanUid

        stage2HydrateJob?.cancel()
        stage2HydrateJob = scope.launch {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            val topIds = _cachedChats.value
                .take(OfflineSnapshotStore.TOP_RECENT_CHATS_HYDRATE_COUNT)
                .map { it.id }
            val stage2 = OfflineSnapshotStore.loadStage2DeferredBundle(
                context = appCtx,
                uid = cleanUid,
                topChatIds = topIds,
                maxMessagesPerChat = OfflineSnapshotStore.TOP_RECENT_MESSAGES_PER_CHAT
            )
            if (activeUid != cleanUid) return@launch

            stage2.lastSyncedByChatId.forEach { (chatId, ts) ->
                updateLastSyncedTimestamp(chatId, ts)
            }
            if (stage2.messagesByChatId.isNotEmpty()) {
                _cachedMessagesByChatId.update { existing ->
                    val merged = LinkedHashMap(stage2.messagesByChatId)
                    existing.forEach { (k, v) -> if (v.isNotEmpty()) merged[k] = v }
                    merged
                }
            }
            if (stage2.usersById.isNotEmpty()) {
                _usersById.update { existing ->
                    val merged = LinkedHashMap(stage2.usersById)
                    merged.putAll(existing)
                    merged
                }
            }
            if (stage2.rivalries.isNotEmpty()) {
                _cachedRivalries.update { existing ->
                    val merged = LinkedHashMap(stage2.rivalries)
                    merged.putAll(existing)
                    merged
                }
            }

            // Gently warm top-10 chat avatars & top-5 540px media thumbnails post-idle
            warmTopChatAvatars(
                appCtx = appCtx,
                topChats = _cachedChats.value.take(10),
                worldUsers = emptyList()
            )
            warmTopChatMediaThumbnails(
                appCtx = appCtx,
                topChats = _cachedChats.value.take(5),
                messagesByChat = _cachedMessagesByChatId.value
            )
        }
    }

    /**
     * Backward-compatible alias that runs Stage-1 fast index hydration only so cold start stays fast.
     */
    fun hydrateFromDiskAsync(context: Context, uid: String) {
        hydrateFastChatIndexAsync(context, uid)
    }

    private fun warmTopChatMediaThumbnails(
        appCtx: Context,
        topChats: List<ChatRoom>,
        messagesByChat: Map<String, List<ChatMessage>>
    ) {
        if (topChats.isEmpty() || messagesByChat.isEmpty()) return
        val imageLoader = MorganGifImageLoader.get(appCtx)
        val urls = LinkedHashSet<String>()
        topChats.forEach { room ->
            val msgs = messagesByChat[room.id] ?: return@forEach
            val latestMedia = msgs.asReversed().firstOrNull { msg ->
                !msg.deleted && (msg.messageType == MessageType.IMAGE || msg.messageType == MessageType.VIDEO)
            } ?: return@forEach
            val thumb = when (latestMedia.messageType) {
                MessageType.IMAGE -> latestMedia.mediaUrl?.takeIf { it.startsWith("http") }
                MessageType.VIDEO -> latestMedia.mediaThumbnailUrl.takeIf { it.startsWith("http") }
                    ?: latestMedia.thumbnailUrl?.takeIf { it.startsWith("http") }
                else -> null
            }
            if (!thumb.isNullOrBlank()) urls.add(thumb)
        }
        urls.take(5).forEach { url ->
            runCatching {
                val req = MorganImageRequests.buildChatThumbnailRequest(
                    context = appCtx,
                    url = url,
                    maxPx = 540
                )
                imageLoader.enqueue(req)
            }
        }
    }

    /**
     * Kept for backward compatibility with existing callers; NEVER blocks the Main thread.
     */
    fun hydrateFromDiskSync(context: Context, uid: String): List<ChatRoom> {
        hydrateFromDiskAsync(context, uid)
        return _cachedChats.value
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

    fun updateCachedProfile(profile: UserProfile) {
        val keyUid = profile.uid.ifBlank { profile.id }.trim()
        if (keyUid.isBlank()) return
        val prev = _cachedCurrentUserProfile.value
        if (prev != null && !OfflineSnapshotStore.hasProfileMeaningfullyChanged(prev, profile) &&
            prev.accountSetupCompleted == profile.accountSetupCompleted &&
            prev.profileCompleted == profile.profileCompleted &&
            prev.theme == profile.theme &&
            prev.blockedUids == profile.blockedUids &&
            prev.blockedBy == profile.blockedBy
        ) {
            return
        }
        _cachedCurrentUserProfile.value = profile
        val ctx = appContextRef ?: return
        profilePersistJob?.cancel()
        profilePersistJob = scope.launch {
            delay(250L)
            OfflineSnapshotStore.saveProfile(ctx, keyUid, profile)
        }
    }

    fun updateCachedChats(rooms: List<ChatRoom>) {
        if (rooms != _cachedChats.value) {
            _cachedChats.value = rooms
            val uid = activeUid
            val ctx = appContextRef
            if (!uid.isNullOrBlank() && ctx != null) {
                scheduleChatsPersist(ctx, uid, rooms)
                persistMutedChatIds(ctx, uid, rooms)
            }
        }
    }

    fun patchChatDeliveredLocally(
        chatId: String,
        uid: String,
        deliveredAtMs: Long,
        markLastMessageDelivered: Boolean
    ) {
        val cleanId = chatId.trim()
        if (cleanId.isBlank() || uid.isBlank() || deliveredAtMs <= 0L) return
        var changed = false
        val updatedList = _cachedChats.value.map { room ->
            if (room.id != cleanId) {
                room
            } else {
                val prevDel = room.deliveryCursors[uid] ?: 0L
                val nextDel = maxOf(prevDel, deliveredAtMs)
                val nextStatus = if (markLastMessageDelivered &&
                    (room.lastMessageStatus.isBlank() || room.lastMessageStatus.equals("sent", ignoreCase = true))
                ) {
                    "delivered"
                } else {
                    room.lastMessageStatus
                }
                val tsObj = Timestamp(Date(nextDel))
                val prevLastDel = room.lastDeliveredAt[uid]?.toDate()?.time ?: 0L
                val nextLastDel = if (nextDel > prevLastDel) room.lastDeliveredAt + (uid to tsObj) else room.lastDeliveredAt
                if (nextDel != prevDel || nextStatus != room.lastMessageStatus || nextLastDel !== room.lastDeliveredAt) {
                    changed = true
                    room.copy(
                        deliveryCursors = room.deliveryCursors + (uid to nextDel),
                        lastDeliveredAt = nextLastDel,
                        lastMessageStatus = nextStatus
                    )
                } else {
                    room
                }
            }
        }
        if (changed) {
            updateCachedChats(updatedList)
        }
    }

    fun patchChatReadLocally(
        chatId: String,
        uid: String,
        readAtMs: Long,
        markLastMessageRead: Boolean
    ) {
        val cleanId = chatId.trim()
        if (cleanId.isBlank() || uid.isBlank()) return
        val effectiveTs = if (readAtMs > 0L) readAtMs else System.currentTimeMillis()
        var changed = false
        val updatedList = _cachedChats.value.map { room ->
            if (room.id != cleanId) {
                room
            } else {
                val prevRead = room.readCursors[uid] ?: 0L
                val prevDel = room.deliveryCursors[uid] ?: 0L
                val nextRead = maxOf(prevRead, effectiveTs)
                val nextDel = maxOf(prevDel, effectiveTs)
                val prevUnread = room.unreadCount[uid] ?: 0
                val nextStatus = if (markLastMessageRead) "read" else room.lastMessageStatus
                val tsObj = Timestamp(Date(nextRead))
                val nextLastRead = room.lastReadAt + (uid to tsObj)
                val nextLastDel = room.lastDeliveredAt + (uid to tsObj)
                if (prevUnread != 0 || nextRead != prevRead || nextDel != prevDel || nextStatus != room.lastMessageStatus) {
                    changed = true
                    room.copy(
                        unreadCount = room.unreadCount + (uid to 0),
                        readCursors = room.readCursors + (uid to nextRead),
                        deliveryCursors = room.deliveryCursors + (uid to nextDel),
                        lastReadAt = nextLastRead,
                        lastDeliveredAt = nextLastDel,
                        lastMessageStatus = nextStatus
                    )
                } else {
                    room
                }
            }
        }
        if (changed) {
            updateCachedChats(updatedList)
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

    /**
     * Merges up to 150 latest messages for [chatId] into RAM and schedules a debounced (600ms)
     * atomic write to `filesDir/morgan_cache/chat_{chatId}.json`.
     */
    fun updateCachedMessages(chatId: String, messages: List<ChatMessage>) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return
        val trimmed = messages
            .filterNot { it.isPendingLocal }
            .sortedBy { messageTimestampMs(it) }
            .takeLast(OfflineSnapshotStore.MAX_MESSAGES_PER_CHAT)
        if (_cachedMessagesByChatId.value[cleanChatId] == trimmed) {
            return
        }
        _cachedMessagesByChatId.update { current ->
            if (current[cleanChatId] == trimmed) current else current + (cleanChatId to trimmed)
        }
        val latestTs = trimmed.maxOfOrNull { messageTimestampMs(it) } ?: 0L
        if (latestTs > 0L) {
            updateLastSyncedTimestamp(cleanChatId, latestTs)
        }
        val uid = activeUid
        val ctx = appContextRef
        if (!uid.isNullOrBlank() && ctx != null) {
            schedulePerChatMessagesPersist(ctx, uid, cleanChatId, trimmed, lastSyncedTimestampFor(cleanChatId))
        }
    }

    fun removeDeletedChat(chatId: String) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return
        perChatPersistJobs.remove(cleanChatId)?.cancel()
        lastSyncedByChatId.remove(cleanChatId)
        _cachedChats.update { list -> list.filterNot { it.id == cleanChatId } }
        _cachedMessagesByChatId.update { map ->
            if (cleanChatId in map) map - cleanChatId else map
        }
        val uid = activeUid
        val ctx = appContextRef
        if (!uid.isNullOrBlank() && ctx != null) {
            scope.launch {
                OfflineSnapshotStore.removeChatSnapshot(ctx, uid, cleanChatId)
            }
        }
    }

    /**
     * Updates cached World/contact user profiles ONLY when a user's `updatedAt`, avatar, bio,
     * follower counts, or game stats have actually changed — eliminating redundant disk writes.
     */
    fun updateCachedUsers(users: List<UserProfile>) {
        if (users.isEmpty()) return
        var anyChanged = false
        _usersById.update { current ->
            val next = LinkedHashMap(current)
            users.forEach { u ->
                val key = u.uid.ifBlank { u.id }
                if (key.isNotBlank()) {
                    val prev = current[key]
                    if (OfflineSnapshotStore.hasProfileMeaningfullyChanged(prev, u)) {
                        next[key] = u
                        anyChanged = true
                    }
                }
            }
            if (anyChanged) next else current
        }
        if (!anyChanged) return
        val ctx = appContextRef ?: return
        usersPersistJob?.cancel()
        usersPersistJob = scope.launch {
            delay(500L)
            OfflineSnapshotStore.saveUsersDirectory(ctx, _usersById.value)
        }
    }

    fun updateCachedRivalry(record: LudoRivalryRecord) {
        if (record.pairId.isBlank()) return
        _cachedRivalries.update { current -> current + (record.pairId to record) }
        val uid = activeUid
        val ctx = appContextRef
        if (!uid.isNullOrBlank() && ctx != null) {
            rivalriesPersistJob?.cancel()
            rivalriesPersistJob = scope.launch {
                delay(250L)
                OfflineSnapshotStore.saveRivalries(ctx, uid, _cachedRivalries.value)
            }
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
        if (activeUid == cleanUid && preloadJob?.isActive == true) {
            return
        }
        val nowMs = System.currentTimeMillis()
        if (lastPreloadCompletedUid == cleanUid && (nowMs - lastPreloadCompletedMs) < 5L * 60L * 1_000L) {
            return
        }
        preloadJob?.cancel()
        activeUid = cleanUid
        _preloadProgress.value = 0.12f
        _isLiveSyncing.value = NetworkMonitor.isOnline.value

        hydrateFastChatIndexAsync(appCtx, cleanUid)

        preloadJob = scope.launch {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            runCatching { FirebaseProvider.keepSyncedUserInvites(cleanUid, true) }
            val firestore = FirebaseProvider.getFirestore(appCtx).getOrNull()
            val auth = FirebaseProvider.getAuth(appCtx).getOrNull()
            if (firestore == null || auth == null) {
                _preloadProgress.value = 1f
                _isInitialCacheReady.value = true
                _isLiveSyncing.value = false
                return@launch
            }
            val parserRepo = ChatRepository(firestore, auth)

            // Phase 1: Firestore local persistent cache read (instant fallback even in Airplane Mode)
            val cacheChatsDeferred = async { fetchChatsWithSource(firestore, parserRepo, cleanUid, Source.CACHE) }
            val cacheUsersDeferred = async { fetchUsersWithSource(firestore, parserRepo, Source.CACHE) }
            val cacheProfileDeferred = async { fetchProfileWithSource(firestore, parserRepo, cleanUid, Source.CACHE) }
            val cacheChats = cacheChatsDeferred.await()
            val cacheUsers = cacheUsersDeferred.await()
            val cacheProfile = cacheProfileDeferred.await()

            cacheProfile?.let { updateCachedProfile(it) }
            if (cacheChats.isNotEmpty()) {
                _cachedChats.value = cacheChats
                scheduleChatsPersist(appCtx, cleanUid, cacheChats)
            }
            if (cacheUsers.isNotEmpty()) {
                updateCachedUsers(cacheUsers)
            }
            _preloadProgress.value = 0.42f
            _isInitialCacheReady.value = true

            // If strictly offline, skip network reconciliation & never hang on spinners
            if (!NetworkMonitor.isOnline.value) {
                _preloadProgress.value = 1f
                _isLiveSyncing.value = false
                return@launch
            }

            // Phase 2: Background live server reconciliation (never blocks UI!)
            val shouldFetchUsersLive = _usersById.value.isEmpty() ||
                (System.currentTimeMillis() - lastUsersServerSyncMs) >= 30L * 60L * 1_000L
            val liveChatsDeferred = async { fetchChatsWithSource(firestore, parserRepo, cleanUid, Source.DEFAULT) }
            val liveUsersDeferred = async {
                if (shouldFetchUsersLive) fetchUsersWithSource(firestore, parserRepo, Source.DEFAULT) else emptyList()
            }
            val liveProfileDeferred = async { fetchProfileWithSource(firestore, parserRepo, cleanUid, Source.DEFAULT) }
            val champsDeferred = async {
                runCatching { LudoRepository().fetchTopChampions(limit = 3) }.getOrDefault(emptyList())
            }

            val liveChats = liveChatsDeferred.await()
            val liveUsers = liveUsersDeferred.await()
            val liveProfile = liveProfileDeferred.await()
            val champs = champsDeferred.await()

            liveProfile?.let { updateCachedProfile(it) }
            if (liveChats.isNotEmpty()) {
                _cachedChats.value = liveChats
                scheduleChatsPersist(appCtx, cleanUid, liveChats)
            }
            if (liveUsers.isNotEmpty()) {
                lastUsersServerSyncMs = System.currentTimeMillis()
                updateCachedUsers(liveUsers)
            }
            if (champs.isNotEmpty()) _cachedTopChampions.value = champs
            lastPreloadCompletedUid = cleanUid
            lastPreloadCompletedMs = System.currentTimeMillis()

            _preloadProgress.value = 0.72f
            _isInitialCacheReady.value = true
            _isLiveSyncing.value = false

            // Phase 3: Delta-only prefetch for top recent chats + capped Coil avatars/thumbnails
            val isLowData = NetworkMonitor.isSlowOrMetered.value
            val roomsToWarm = _cachedChats.value.take(if (isLowData) 3 else RECENT_CHATS_PREFETCH_LIMIT)
            val mediaUrls = LinkedHashSet<String>()

            for (room in roomsToWarm) {
                val localDisk = OfflineSnapshotStore.loadChatMessages(appCtx, cleanUid, room.id)
                val localSyncedTs = maxOf(lastSyncedTimestampFor(room.id), localDisk.lastSyncedMessageTimestamp)
                val needsNetworkDelta = localDisk.messages.isEmpty() ||
                    room.lastMessageTimestampMs > localSyncedTs

                val effectiveMessages = if (needsNetworkDelta) {
                    val deltaMsgs = if (localSyncedTs > 0L && localDisk.messages.isNotEmpty()) {
                        fetchDeltaMessages(firestore, parserRepo, room.id, localSyncedTs)
                    } else {
                        fetchRecentMessages(firestore, parserRepo, room.id)
                    }
                    if (deltaMsgs.isNotEmpty()) {
                        val merged = mergeMessagesById(localDisk.messages, deltaMsgs)
                        updateCachedMessages(room.id, merged)
                        merged
                    } else {
                        localDisk.messages
                    }
                } else {
                    if (localDisk.messages.isNotEmpty() && _cachedMessagesByChatId.value[room.id].isNullOrEmpty()) {
                        _cachedMessagesByChatId.update { current ->
                            current + (room.id to localDisk.messages.takeLast(OfflineSnapshotStore.TOP_RECENT_MESSAGES_PER_CHAT))
                        }
                    }
                    localDisk.messages
                }

                if (!isLowData && effectiveMessages.isNotEmpty()) {
                    effectiveMessages.takeLast(2).forEach { msg ->
                        if (msg.messageType == MessageType.IMAGE) {
                            msg.mediaUrl?.takeIf { it.startsWith("http") }?.let { mediaUrls.add(it) }
                        } else if (msg.messageType == MessageType.VIDEO) {
                            msg.mediaThumbnailUrl.takeIf { it.startsWith("http") }?.let { mediaUrls.add(it) }
                            msg.thumbnailUrl?.takeIf { it.startsWith("http") }?.let { mediaUrls.add(it) }
                        }
                    }
                }
                delay(150L)
            }

            val imageLoader = MorganGifImageLoader.get(appCtx)
            warmTopChatAvatars(
                appCtx = appCtx,
                topChats = _cachedChats.value.take(10),
                worldUsers = emptyList()
            )
            val maxPrefetch = if (isLowData) 4 else MAX_MEDIA_PREFETCHES
            mediaUrls.take(maxPrefetch).forEach { url ->
                runCatching {
                    val req = MorganImageRequests.buildChatThumbnailRequest(
                        context = appCtx,
                        url = url,
                        maxPx = MorganImageRequests.CHAT_THUMB_MAX_PX
                    )
                    imageLoader.enqueue(req)
                }
            }

            _preloadProgress.value = 1f
            _isInitialCacheReady.value = true
            _isLiveSyncing.value = false
        }
    }

    private fun warmTopChatAvatars(
        appCtx: Context,
        topChats: List<ChatRoom>,
        worldUsers: List<UserProfile> = emptyList()
    ) {
        val imageLoader = MorganGifImageLoader.get(appCtx)
        val urls = LinkedHashSet<String>()
        _cachedCurrentUserProfile.value?.photoURL?.takeIf { it.startsWith("http") }?.let { urls.add(it) }
        topChats.take(10).forEach { room ->
            if (room.groupIconUrl.startsWith("http")) urls.add(room.groupIconUrl)
            room.participantInfo.values.forEach { info ->
                if (info.photoURL.startsWith("http")) urls.add(info.photoURL)
            }
        }
        worldUsers.take(6).forEach { user ->
            if (user.photoURL.startsWith("http")) urls.add(user.photoURL)
        }
        if (urls.isEmpty()) return
        urls.take(12).forEach { url ->
            runCatching {
                imageLoader.enqueue(
                    MorganImageRequests.buildAvatarRequest(
                        context = appCtx,
                        url = url,
                        bucketPx = MorganImageRequests.AVATAR_MEDIUM_PX
                    )
                )
            }
        }
    }

    @Synchronized
    fun clearOnSignOut(context: Context? = appContextRef) {
        val prevUid = activeUid
        preloadJob?.cancel()
        preloadJob = null
        hydrateJob?.cancel()
        hydrateJob = null
        stage2HydrateJob?.cancel()
        stage2HydrateJob = null
        stage2HydratedUid = null
        chatsPersistJob?.cancel()
        chatsPersistJob = null
        perChatPersistJobs.values.forEach { it.cancel() }
        perChatPersistJobs.clear()
        lastSyncedByChatId.clear()
        usersPersistJob?.cancel()
        usersPersistJob = null
        profilePersistJob?.cancel()
        profilePersistJob = null
        rivalriesPersistJob?.cancel()
        rivalriesPersistJob = null

        if (!prevUid.isNullOrBlank()) {
            runCatching { FirebaseProvider.keepSyncedUserInvites(prevUid, false) }
        }
        activeUid = null
        _cachedCurrentUserProfile.value = null
        _usersById.value = emptyMap()
        _cachedChats.value = emptyList()
        _cachedMessagesByChatId.value = emptyMap()
        _cachedRivalries.value = emptyMap()
        _cachedTopChampions.value = emptyList()
        _preloadProgress.value = 0f
        _isInitialCacheReady.value = false
        _isLiveSyncing.value = false
        if (context != null && !prevUid.isNullOrBlank()) {
            OfflineSnapshotStore.clearForUser(context, prevUid)
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_MUTED_CHATS_PREFIX + prevUid)
                    .apply()
            }
        }
    }

    private fun scheduleChatsPersist(context: Context, uid: String, rooms: List<ChatRoom>) {
        chatsPersistJob?.cancel()
        val snapshot = rooms.take(60)
        chatsPersistJob = scope.launch {
            delay(250L)
            OfflineSnapshotStore.saveChats(context, uid, snapshot)
        }
    }

    private fun schedulePerChatMessagesPersist(
        context: Context,
        uid: String,
        chatId: String,
        messages: List<ChatMessage>,
        lastSyncedTs: Long
    ) {
        perChatPersistJobs[chatId]?.cancel()
        val job = scope.launch {
            delay(PER_CHAT_PERSIST_DEBOUNCE_MS)
            OfflineSnapshotStore.saveChatMessages(
                context = context,
                uid = uid,
                chatId = chatId,
                messages = messages,
                lastSyncedMessageTimestamp = lastSyncedTs
            )
        }
        perChatPersistJobs[chatId] = job
    }

    fun mergeMessagesById(
        base: List<ChatMessage>,
        incoming: List<ChatMessage>
    ): List<ChatMessage> {
        if (base.isEmpty()) {
            return incoming.sortedBy { messageTimestampMs(it) }.takeLast(OfflineSnapshotStore.MAX_MESSAGES_PER_CHAT)
        }
        if (incoming.isEmpty()) {
            return base.sortedBy { messageTimestampMs(it) }.takeLast(OfflineSnapshotStore.MAX_MESSAGES_PER_CHAT)
        }
        val byId = LinkedHashMap<String, ChatMessage>(base.size + incoming.size)
        base.forEach { msg -> if (msg.id.isNotBlank()) byId[msg.id] = msg }
        incoming.forEach { msg -> if (msg.id.isNotBlank()) byId[msg.id] = msg }
        return byId.values
            .sortedBy { messageTimestampMs(it) }
            .takeLast(OfflineSnapshotStore.MAX_MESSAGES_PER_CHAT)
    }

    private fun messageTimestampMs(message: ChatMessage): Long =
        message.createdAt?.toDate()?.time ?: message.serverTimestampMs

    private suspend fun fetchProfileWithSource(
        firestore: FirebaseFirestore,
        parserRepo: ChatRepository,
        uid: String,
        source: Source
    ): UserProfile? = runCatching {
        val snap = firestore.collection("users").document(uid).get(source).await()
        if (snap.exists()) parserRepo.parseUserProfileSnapshot(snap) else null
    }.getOrNull()

    private suspend fun fetchChatsWithSource(
        firestore: FirebaseFirestore,
        parserRepo: ChatRepository,
        uid: String,
        source: Source
    ): List<ChatRoom> = runCatching {
        val snap = firestore.collection("chats")
            .whereArrayContains("participantIds", uid)
            .limit(80L)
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
            .limit(25L)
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

    private suspend fun fetchDeltaMessages(
        firestore: FirebaseFirestore,
        parserRepo: ChatRepository,
        chatId: String,
        afterTimestampMs: Long
    ): List<ChatMessage> = runCatching {
        val floorMs = (afterTimestampMs - 5_000L).coerceAtLeast(0L)
        val snap = firestore.collection("chats")
            .document(chatId)
            .collection("messages")
            .whereGreaterThanOrEqualTo("createdAt", Timestamp(Date(floorMs)))
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(60L)
            .get(Source.DEFAULT)
            .await()
        snap.documents.mapNotNull { doc ->
            runCatching { parserRepo.parseChatMessageSnapshot(doc) }.getOrNull()
        }
    }.getOrDefault(emptyList())
}
