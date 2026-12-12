package com.example.data

import android.content.Context
import android.os.Process
import android.util.Log
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.ludo.LudoChampionEntry
import com.example.ludo.LudoRepository
import com.example.ludo.LudoRivalryRecord
import com.example.ui.components.MorganGifImageLoader
import com.example.ui.components.MorganImageRequests
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Millisecond offline-first cold-start hydrator + background live sync preloader.
 *
 * - Runs ZERO synchronous disk I/O on the Main thread: cold-start hydration starts on
 *   [Dispatchers.IO] in [com.example.App.onCreate] so `cachedChats`, `cachedCurrentUserProfile`,
 *   `cachedMessagesByChatId`, `usersById`, and `cachedRivalries` are already populated before
 *   the first interactive frame settles.
 * - Persists all snapshots atomically via [OfflineSnapshotStore] (`.tmp` -> `renameTo`).
 * - Warms Coil's 250 MB permanent disk cache + memory cache for top-10 chat avatars and
 *   coordinates [AssetVaultManager] in parallel.
 */
object AppPreloader {
    private const val TAG = "AppPreloader"
    private const val PREFS_NAME = "morgan_instant_cache_v1"
    private const val KEY_MUTED_CHATS_PREFIX = "muted_chats_"
    private const val RECENT_CHATS_PREFETCH_LIMIT = 20
    private const val RECENT_MESSAGES_PER_CHAT = 60L
    private const val MAX_MEDIA_PREFETCHES = 56

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var activeUid: String? = null
    @Volatile
    private var stage2HydratedUid: String? = null
    private var preloadJob: Job? = null
    private var hydrateJob: Job? = null
    private var stage2HydrateJob: Job? = null
    private var chatsPersistJob: Job? = null
    private var messagesPersistJob: Job? = null
    private var usersPersistJob: Job? = null
    private var profilePersistJob: Job? = null
    private var rivalriesPersistJob: Job? = null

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

    /**
     * Stage 1 (Instant cold start): reads ONLY the tiny `chats_index.json` + `profile.json`
     * on [Dispatchers.IO] so Home Messages populates within ~50-100ms without parsing message
     * histories, World directory, rivalries, or opening Coil's 250 MB disk cache.
     */
    fun hydrateFastChatIndexAsync(context: Context, uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (activeUid == cleanUid && _isInitialCacheReady.value) return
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
     * Stage 2 (Deferred strictly AFTER Frame 1 + main-thread idle):
     * Hydrates top-20 chat messages (`cachedMessagesByChatId`), `usersById` full profiles,
     * and `cachedRivalries` at low background priority, then gently warms Coil avatars &
     * 540px chat media thumbnails.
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
            val stage2 = OfflineSnapshotStore.loadStage2DeferredBundle(appCtx, cleanUid)
            if (activeUid != cleanUid) return@launch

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

            // Gently warm top-20 chat/group + top-15 World avatars & top-10 540px media thumbnails post-idle
            warmTopChatAvatars(
                appCtx = appCtx,
                topChats = _cachedChats.value.take(20),
                worldUsers = _usersById.value.values.take(15)
            )
            warmTopChatMediaThumbnails(
                appCtx = appCtx,
                topChats = _cachedChats.value.take(10),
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
        urls.take(10).forEach { url ->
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
        _cachedCurrentUserProfile.value = profile
        val ctx = appContextRef ?: return
        profilePersistJob?.cancel()
        profilePersistJob = scope.launch {
            delay(250L)
            OfflineSnapshotStore.saveProfile(ctx, keyUid, profile)
        }
    }

    fun updateCachedChats(rooms: List<ChatRoom>) {
        if (rooms.isNotEmpty() || _cachedChats.value.isNotEmpty()) {
            _cachedChats.value = rooms
            val uid = activeUid
            val ctx = appContextRef
            if (!uid.isNullOrBlank() && ctx != null) {
                scheduleChatsPersist(ctx, uid, rooms)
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
        val trimmed = messages.takeLast(60)
        _cachedMessagesByChatId.update { current ->
            current + (chatId to trimmed)
        }
        val uid = activeUid
        val ctx = appContextRef
        if (!uid.isNullOrBlank() && ctx != null) {
            scheduleMessagesPersist(ctx, uid)
        }
    }

    fun removeDeletedChat(chatId: String) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return
        _cachedChats.update { list -> list.filterNot { it.id == cleanChatId } }
        _cachedMessagesByChatId.update { map ->
            if (cleanChatId in map) map - cleanChatId else map
        }
        val uid = activeUid
        val ctx = appContextRef
        if (!uid.isNullOrBlank() && ctx != null) {
            scheduleChatsPersist(ctx, uid, _cachedChats.value)
            scheduleMessagesPersist(ctx, uid)
        }
    }

    fun updateCachedUsers(users: List<UserProfile>) {
        if (users.isEmpty()) return
        _usersById.update { current ->
            val next = LinkedHashMap(current)
            users.forEach { u ->
                val key = u.uid.ifBlank { u.id }
                if (key.isNotBlank()) next[key] = u
            }
            next
        }
        val ctx = appContextRef ?: return
        usersPersistJob?.cancel()
        usersPersistJob = scope.launch {
            delay(350L)
            OfflineSnapshotStore.saveUsersDirectory(ctx, _usersById.value)
            warmTopChatAvatars(
                appCtx = ctx,
                topChats = _cachedChats.value.take(20),
                worldUsers = users.take(15)
            )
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
                warmTopChatAvatars(appCtx, cacheChats.take(20))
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
            val liveChatsDeferred = async { fetchChatsWithSource(firestore, parserRepo, cleanUid, Source.DEFAULT) }
            val liveUsersDeferred = async { fetchUsersWithSource(firestore, parserRepo, Source.DEFAULT) }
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
            if (liveUsers.isNotEmpty()) updateCachedUsers(liveUsers)
            if (champs.isNotEmpty()) _cachedTopChampions.value = champs

            _preloadProgress.value = 0.72f
            _isInitialCacheReady.value = true
            _isLiveSyncing.value = false

            // Phase 3: Background prefetch recent messages of top chats + Coil avatars/thumbnails
            // (On metered/2G connections, restrict to top 6 chats & avatars only to preserve data.)
            val isLowData = NetworkMonitor.isSlowOrMetered.value
            val roomsToWarm = _cachedChats.value.take(if (isLowData) 6 else RECENT_CHATS_PREFETCH_LIMIT)
            val imageUrls = LinkedHashSet<String>()

            roomsToWarm.take(10).forEach { room ->
                if (room.groupIconUrl.startsWith("http")) imageUrls.add(room.groupIconUrl)
                room.participantInfo.values.forEach { info ->
                    if (info.photoURL.startsWith("http")) imageUrls.add(info.photoURL)
                }
            }
            if (!isLowData) {
                liveUsers.take(24).forEach { u ->
                    if (u.photoURL.startsWith("http")) imageUrls.add(u.photoURL)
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
                    if (!isLowData) {
                        msgs.takeLast(4).forEach { msg ->
                            // Only prefetch images & lightweight video thumbnails — NEVER remote .mp4 videos!
                            if (msg.messageType == MessageType.IMAGE) {
                                msg.mediaUrl?.takeIf { it.startsWith("http") }?.let { imageUrls.add(it) }
                            } else if (msg.messageType == MessageType.VIDEO) {
                                msg.mediaThumbnailUrl.takeIf { it.startsWith("http") }?.let { imageUrls.add(it) }
                                msg.thumbnailUrl?.takeIf { it.startsWith("http") }?.let { imageUrls.add(it) }
                            }
                        }
                    }
                }
            }

            val imageLoader = MorganGifImageLoader.get(appCtx)
            // Warm avatars at exact downsampled bucket sizes (120px header & 192px chat/world row)
            warmTopChatAvatars(
                appCtx = appCtx,
                topChats = _cachedChats.value.take(20),
                worldUsers = _usersById.value.values.take(15)
            )
            val maxPrefetch = if (isLowData) 16 else MAX_MEDIA_PREFETCHES
            imageUrls.take(maxPrefetch).forEach { url ->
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
        worldUsers: List<UserProfile> = _usersById.value.values.take(15)
    ) {
        val imageLoader = MorganGifImageLoader.get(appCtx)
        val urls = LinkedHashSet<String>()
        // 1. Current user Profile avatar
        _cachedCurrentUserProfile.value?.photoURL?.takeIf { it.startsWith("http") }?.let { urls.add(it) }
        // 2. Top 20 Chat & Group avatars
        topChats.take(20).forEach { room ->
            if (room.groupIconUrl.startsWith("http")) urls.add(room.groupIconUrl)
            room.participantInfo.values.forEach { info ->
                if (info.photoURL.startsWith("http")) urls.add(info.photoURL)
            }
        }
        // 3. Top 15 World directory avatars
        worldUsers.take(15).forEach { user ->
            if (user.photoURL.startsWith("http")) urls.add(user.photoURL)
        }
        if (urls.isEmpty()) return
        urls.take(40).forEach { url ->
            runCatching {
                // Match ChatList/World row (52.dp -> 192px) and Conversation header (38.dp -> 120px) buckets
                imageLoader.enqueue(
                    MorganImageRequests.buildAvatarRequest(
                        context = appCtx,
                        url = url,
                        bucketPx = MorganImageRequests.AVATAR_MEDIUM_PX
                    )
                )
                imageLoader.enqueue(
                    MorganImageRequests.buildAvatarRequest(
                        context = appCtx,
                        url = url,
                        bucketPx = MorganImageRequests.AVATAR_SMALL_PX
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
        messagesPersistJob?.cancel()
        messagesPersistJob = null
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
        val snapshot = rooms.take(40)
        chatsPersistJob = scope.launch {
            delay(200L)
            OfflineSnapshotStore.saveChats(context, uid, snapshot)
        }
    }

    private fun scheduleMessagesPersist(context: Context, uid: String) {
        messagesPersistJob?.cancel()
        messagesPersistJob = scope.launch {
            delay(350L)
            val priorityIds = _cachedChats.value.take(20).map { it.id }
            OfflineSnapshotStore.saveMessagesMap(
                context = context,
                uid = uid,
                messagesByChatId = _cachedMessagesByChatId.value,
                priorityChatIds = priorityIds
            )
        }
    }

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
