package com.example.data

import android.content.Context
import android.util.Log
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.ludo.LudoChampionEntry
import com.example.ludo.LudoRepository
import com.example.ui.components.MorganGifImageLoader
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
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

/**
 * Aggressive local preloader that hydrates Firestore caches (users, chats, recent messages,
 * Ludo champions) and prefetches avatars/media into Coil's 200 MB disk cache on Dispatchers.IO
 * right after sign-in so tab switches and chats open instantaneously with zero blank flicker.
 */
object AppPreloader {
    private const val TAG = "AppPreloader"
    private const val RECENT_CHATS_PREFETCH_LIMIT = 10
    private const val RECENT_MESSAGES_PER_CHAT = 30L
    private const val MAX_MEDIA_PREFETCHES = 48

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeUid: String? = null
    private var preloadJob: Job? = null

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

    fun updateCachedChats(rooms: List<ChatRoom>) {
        if (rooms.isNotEmpty() || _cachedChats.value.isNotEmpty()) {
            _cachedChats.value = rooms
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
        if (activeUid == cleanUid && (_isInitialCacheReady.value || preloadJob?.isActive == true)) {
            return
        }
        val appCtx = context.applicationContext
        preloadJob?.cancel()
        activeUid = cleanUid
        _preloadProgress.value = 0.08f
        _isInitialCacheReady.value = false

        preloadJob = scope.launch {
            runCatching { FeedbackManager.init(appCtx) }
            val firestore = FirebaseProvider.getFirestore(appCtx).getOrNull()
            val auth = FirebaseProvider.getAuth(appCtx).getOrNull()
            if (firestore == null || auth == null) {
                _preloadProgress.value = 1f
                _isInitialCacheReady.value = true
                return@launch
            }
            val parserRepo = ChatRepository(firestore, auth)

            // Phase 1: Cache-first hydration for instant UI paint (sub-150ms when warm)
            val cacheChatsDeferred = async { fetchChatsWithSource(firestore, parserRepo, cleanUid, Source.CACHE) }
            val cacheUsersDeferred = async { fetchUsersWithSource(firestore, parserRepo, Source.CACHE) }
            val cacheChats = cacheChatsDeferred.await()
            val cacheUsers = cacheUsersDeferred.await()

            if (cacheChats.isNotEmpty()) {
                _cachedChats.value = cacheChats
            }
            if (cacheUsers.isNotEmpty()) {
                updateCachedUsers(cacheUsers)
            }
            _preloadProgress.value = 0.35f

            if (cacheChats.isNotEmpty() || cacheUsers.isNotEmpty()) {
                // Disk cache is already warm — dismiss startup veil immediately while server refresh continues
                _isInitialCacheReady.value = true
            }

            // Phase 2: Server/default sync for users, chats, and top Ludo champions in parallel
            val liveChatsDeferred = async { fetchChatsWithSource(firestore, parserRepo, cleanUid, Source.DEFAULT) }
            val liveUsersDeferred = async { fetchUsersWithSource(firestore, parserRepo, Source.DEFAULT) }
            val champsDeferred = async {
                runCatching { LudoRepository().fetchTopChampions(limit = 3) }.getOrDefault(emptyList())
            }

            val liveChats = liveChatsDeferred.await()
            val liveUsers = liveUsersDeferred.await()
            val champs = champsDeferred.await()

            if (liveChats.isNotEmpty()) _cachedChats.value = liveChats
            if (liveUsers.isNotEmpty()) updateCachedUsers(liveUsers)
            if (champs.isNotEmpty()) _cachedTopChampions.value = champs

            _preloadProgress.value = 0.65f
            _isInitialCacheReady.value = true

            // Phase 3: Prefetch latest 30 messages for the 10 most recent chats + enqueue Coil images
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

            // Enqueue Coil disk/memory prefetches (capped to keep memory & bandwidth lean)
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
        }
    }

    @Synchronized
    fun clearOnSignOut() {
        preloadJob?.cancel()
        preloadJob = null
        activeUid = null
        _usersById.value = emptyMap()
        _cachedChats.value = emptyList()
        _cachedMessagesByChatId.value = emptyMap()
        _cachedTopChampions.value = emptyList()
        _preloadProgress.value = 0f
        _isInitialCacheReady.value = false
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
