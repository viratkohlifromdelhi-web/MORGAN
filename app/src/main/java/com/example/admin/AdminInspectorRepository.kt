package com.example.admin

import android.content.Context
import android.util.Log
import com.example.data.ActivityLogEntry
import com.example.data.ChatMessage
import com.example.data.ChatRoom
import com.example.data.FirebaseProvider
import com.example.data.MessageType
import com.example.data.ParticipantSummary
import com.example.data.PollData
import com.example.data.PollOption
import com.example.data.ReplyPreview
import com.example.data.UserPrivateDetails
import com.example.data.UserProfile
import com.example.data.UserSessionLog
import com.example.data.WorldUsersPage
import com.example.ludo.LudoActionType
import com.example.ludo.LudoAdminOverrides
import com.example.ludo.LudoChatMessage
import com.example.ludo.LudoEngine
import com.example.ludo.LudoGamePhase
import com.example.ludo.LudoGameState
import com.example.ludo.LudoLastAction
import com.example.ludo.LudoPlayer
import com.example.ludo.LudoRoomMeta
import com.example.ludo.LudoRoomSnapshot
import com.example.ludo.LudoRoomStatus
import com.google.firebase.Timestamp
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class AdminLogsPage(
    val logs: List<ActivityLogEntry>,
    val lastVisible: DocumentSnapshot?,
    val hasMore: Boolean
)

data class AdminChatsPage(
    val chats: List<ChatRoom>,
    val lastVisible: DocumentSnapshot?,
    val hasMore: Boolean
)

data class AdminUserInspection(
    val profile: UserProfile,
    val privateDetails: UserPrivateDetails?,
    val sessions: List<UserSessionLog>,
    val recentLogs: List<ActivityLogEntry>
)

data class AdminLudoRoomSummary(
    val roomCode: String,
    val meta: LudoRoomMeta,
    val players: List<LudoPlayer>,
    val turnSeat: Int,
    val phase: LudoGamePhase,
    val lastDice: Int,
    val lastActionType: LudoActionType,
    val messageCount: Int,
    val finishOrder: List<Int>
)

data class AdminLudoRoomLiveState(
    val roomCode: String,
    val snapshot: LudoRoomSnapshot,
    val chatMessages: List<LudoChatMessage>,
    val adminOverrides: LudoAdminOverrides
)

/**
 * Super Admin read-only inspector & live Ludo room controller repository.
 * Strictly guarded by Firestore & Realtime Database Security Rules (`isSuperAdmin()`).
 * Chat inspection methods perform ZERO writes to Firestore (never touch `lastReadAt`, `unreadCount`, or `participantIds`).
 */
class AdminInspectorRepository(
    private val db: FirebaseFirestore,
    private val rtdbProvider: () -> FirebaseDatabase? = {
        FirebaseProvider.getRealtimeDatabase().getOrNull()
    }
) {
    constructor(context: Context) : this(
        db = FirebaseProvider.getFirestore(context.applicationContext).getOrThrow()
    )

    suspend fun fetchAppLogsPage(
        pageSize: Long = 50L,
        startAfter: DocumentSnapshot? = null
    ): Result<AdminLogsPage> {
        return try {
            val baseQuery = db.collection("appLogs")
                .orderBy("clientTimeMs", Query.Direction.DESCENDING)
                .limit(pageSize)
            val snapshot = if (startAfter != null) {
                baseQuery.startAfter(startAfter).get().await()
            } else {
                baseQuery.get().await()
            }
            val docs = snapshot.documents
            Result.success(
                AdminLogsPage(
                    logs = docs.map { it.toActivityLogEntry() },
                    lastVisible = docs.lastOrNull(),
                    hasMore = docs.size >= pageSize.toInt()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAllUsersPage(
        pageSize: Long = 30L,
        startAfter: DocumentSnapshot? = null
    ): Result<WorldUsersPage> {
        return try {
            val primarySnap = runCatching {
                val baseQuery = db.collection("users")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(pageSize)
                if (startAfter != null) {
                    baseQuery.startAfter(startAfter).get().await()
                } else {
                    baseQuery.get().await()
                }
            }
            val primaryDocs = primarySnap.getOrNull()?.documents
            if (primaryDocs != null && (primaryDocs.isNotEmpty() || startAfter != null)) {
                return Result.success(
                    WorldUsersPage(
                        users = primaryDocs.map { it.toAdminUserProfile() },
                        lastVisible = primaryDocs.lastOrNull(),
                        hasMore = primaryDocs.size >= pageSize.toInt()
                    )
                )
            }

            // Fallback when legacy user documents lack `createdAt`
            val fallbackSnap = runCatching {
                db.collection("users")
                    .orderBy("lastSeen", Query.Direction.DESCENDING)
                    .limit(pageSize)
                    .get()
                    .await()
            }.getOrNull()?.takeIf { it.documents.isNotEmpty() }
                ?: db.collection("users").limit(pageSize).get().await()

            val fallbackDocs = fallbackSnap.documents
            Result.success(
                WorldUsersPage(
                    users = fallbackDocs.map { it.toAdminUserProfile() },
                    lastVisible = null,
                    hasMore = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchUserInspectionBundle(user: UserProfile): Result<AdminUserInspection> {
        return try {
            val uid = user.uid
            val userRef = db.collection("users").document(uid)

            val freshProfile = runCatching {
                val snap = userRef.get().await()
                if (snap.exists()) snap.toAdminUserProfile() else user
            }.getOrDefault(user)

            val privateDetails = runCatching {
                val snap = userRef.collection("private").document("details").get().await()
                if (snap.exists()) snap.toPrivateDetails() else null
            }.getOrNull()

            val sessions = runCatching {
                userRef.collection("sessions")
                    .orderBy("loggedInAt", Query.Direction.DESCENDING)
                    .limit(30)
                    .get()
                    .await()
                    .documents
                    .map { it.toSessionLog() }
            }.getOrDefault(emptyList())

            val recentLogs = runCatching {
                db.collection("appLogs")
                    .whereEqualTo("uid", uid)
                    .limit(40)
                    .get()
                    .await()
                    .documents
                    .map { it.toActivityLogEntry() }
                    .sortedByDescending { it.clientTimeMs }
            }.getOrDefault(emptyList())

            Result.success(
                AdminUserInspection(
                    profile = freshProfile,
                    privateDetails = privateDetails,
                    sessions = sessions,
                    recentLogs = recentLogs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Global read-only query of ALL chats across the platform, ordered by `lastMessageAt DESC`.
     */
    suspend fun fetchAllChatsPage(
        pageSize: Long = 30L,
        startAfter: DocumentSnapshot? = null
    ): Result<AdminChatsPage> {
        return try {
            val baseQuery = db.collection("chats")
                .orderBy("lastMessageAt", Query.Direction.DESCENDING)
                .limit(pageSize)
            val snapshot = if (startAfter != null) {
                baseQuery.startAfter(startAfter).get().await()
            } else {
                baseQuery.get().await()
            }
            val docs = snapshot.documents
            Result.success(
                AdminChatsPage(
                    chats = docs.map { it.toAdminChatRoom() },
                    lastVisible = docs.lastOrNull(),
                    hasMore = docs.size >= pageSize.toInt()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Fallback in case some chats lack lastMessageAt index ordering
            try {
                val fallbackSnap = db.collection("chats").limit(pageSize).get().await()
                val sorted = fallbackSnap.documents
                    .map { it.toAdminChatRoom() }
                    .sortedByDescending { it.lastMessageAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                Result.success(AdminChatsPage(chats = sorted, lastVisible = null, hasMore = false))
            } catch (fallbackErr: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * Read-only lookup of all chats involving a specific user UID.
     */
    suspend fun fetchUserChats(uid: String): Result<List<ChatRoom>> {
        return try {
            val snapshot = db.collection("chats")
                .whereArrayContains("participantIds", uid)
                .limit(50)
                .get()
                .await()
            val rooms = snapshot.documents
                .map { it.toAdminChatRoom() }
                .sortedByDescending { it.lastMessageAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
            Result.success(rooms)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Strictly READ-ONLY live observer of messages inside any chat.
     * Never writes to `lastReadAt`, `unreadCount`, `typing`, or `participantIds`.
     */
    fun observeChatMessagesReadOnly(chatId: String, limit: Long = 150L): Flow<Result<List<ChatMessage>>> = callbackFlow {
        val registration = db.collection("chats")
            .document(chatId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                val messages = snapshot?.documents?.map { it.toAdminChatMessage() }.orEmpty()
                trySend(Result.success(messages))
            }
        awaitClose { registration.remove() }
    }

    /**
     * Live stream of all Ludo rooms in Realtime Database (`ludoRooms`).
     */
    fun observeAllLudoRooms(): Flow<Result<List<AdminLudoRoomSummary>>> = callbackFlow {
        val rtdb = rtdbProvider()
        if (rtdb == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not configured.")))
            close()
            return@callbackFlow
        }
        val ref = rtdb.getReference("ludoRooms")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val rooms = mutableListOf<AdminLudoRoomSummary>()
                for (roomSnap in snapshot.children) {
                    val code = roomSnap.key ?: continue
                    val meta = parseRoomMeta(roomSnap.child("meta"), code)
                    val players = parsePlayers(roomSnap.child("players")).values.sortedBy { it.seat }
                    val game = parseGame(roomSnap.child("game"))
                    val msgCount = roomSnap.child("chat").childrenCount.toInt()
                    rooms.add(
                        AdminLudoRoomSummary(
                            roomCode = code,
                            meta = meta,
                            players = players,
                            turnSeat = game.turnSeat,
                            phase = game.phase,
                            lastDice = if (game.diceValue > 0) game.diceValue else game.lastAction.dice,
                            lastActionType = game.lastAction.type,
                            messageCount = msgCount,
                            finishOrder = game.finishOrder
                        )
                    )
                }
                val sorted = rooms.sortedWith(
                    compareBy<AdminLudoRoomSummary> {
                        when (it.meta.status) {
                            LudoRoomStatus.PLAYING -> 0
                            LudoRoomStatus.WAITING -> 1
                            LudoRoomStatus.FINISHED -> 2
                        }
                    }.thenByDescending { it.meta.createdAt }
                )
                trySend(Result.success(sorted))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeAllLudoRooms cancelled: ${error.message}")
                trySend(Result.failure(error.toException()))
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Live read-only spectator observer for a single RTDB Ludo room (board + chat + admin overrides).
     */
    fun observeLudoRoomLive(roomCode: String): Flow<Result<AdminLudoRoomLiveState?>> = callbackFlow {
        val rtdb = rtdbProvider()
        if (rtdb == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not configured.")))
            close()
            return@callbackFlow
        }
        val normalizedCode = roomCode.trim().uppercase()
        val ref = rtdb.getReference("ludoRooms").child(normalizedCode)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(Result.success(null))
                    return
                }
                val meta = parseRoomMeta(snapshot.child("meta"), normalizedCode)
                val players = parsePlayers(snapshot.child("players"))
                val game = parseGame(snapshot.child("game"))
                val chats = snapshot.child("chat").children
                    .mapNotNull { parseChatMessage(it) }
                    .sortedBy { it.ts }
                val overrides = parseAdminOverrides(snapshot.child("adminOverrides"))
                trySend(
                    Result.success(
                        AdminLudoRoomLiveState(
                            roomCode = normalizedCode,
                            snapshot = LudoRoomSnapshot(meta = meta, players = players, game = game),
                            chatMessages = chats,
                            adminOverrides = overrides
                        )
                    )
                )
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(Result.failure(error.toException()))
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun setRoomNextDiceOverride(roomCode: String, seat: Int, diceOrNull: Int?): Result<Unit> {
        val rtdb = rtdbProvider()
            ?: return Result.failure(IllegalStateException("Realtime Database is not configured."))
        return try {
            val target = rtdb.getReference("ludoRooms")
                .child(roomCode.trim().uppercase())
                .child("adminOverrides")
                .child("nextDice")
                .child(seat.toString())
            if (diceOrNull == null || diceOrNull !in 1..6) {
                target.removeValue().await()
            } else {
                target.setValue(diceOrNull).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setRoomTokenShield(roomCode: String, seat: Int, shielded: Boolean): Result<Unit> {
        val rtdb = rtdbProvider()
            ?: return Result.failure(IllegalStateException("Realtime Database is not configured."))
        return try {
            val target = rtdb.getReference("ludoRooms")
                .child(roomCode.trim().uppercase())
                .child("adminOverrides")
                .child("shieldedSeats")
                .child(seat.toString())
            if (shielded) {
                target.setValue(true).await()
            } else {
                target.removeValue().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun forceCloseLudoRoom(roomCode: String): Result<Unit> {
        val rtdb = rtdbProvider()
            ?: return Result.failure(IllegalStateException("Realtime Database is not configured."))
        return try {
            rtdb.getReference("ludoRooms").child(roomCode.trim().uppercase()).removeValue().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseRoomMeta(snap: DataSnapshot, fallbackCode: String): LudoRoomMeta =
        LudoRoomMeta(
            roomCode = snap.child("roomCode").getValue(String::class.java) ?: fallbackCode,
            hostUid = snap.child("hostUid").getValue(String::class.java).orEmpty(),
            maxPlayers = snap.child("maxPlayers").getValue(Long::class.java)?.toInt() ?: 4,
            status = LudoRoomStatus.fromWire(snap.child("status").getValue(String::class.java)),
            createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L,
            allowCustomDiceForAll = snap.child("allowCustomDiceForAll").getValue(Boolean::class.java) ?: false
        )

    private fun parsePlayers(snap: DataSnapshot): Map<String, LudoPlayer> {
        val out = LinkedHashMap<String, LudoPlayer>()
        for (child in snap.children) {
            val uid = child.child("uid").getValue(String::class.java) ?: child.key ?: continue
            out[uid] = LudoPlayer(
                uid = uid,
                username = child.child("username").getValue(String::class.java).orEmpty(),
                displayName = child.child("displayName").getValue(String::class.java).orEmpty(),
                photoUrl = child.child("photoUrl").getValue(String::class.java).orEmpty(),
                seat = child.child("seat").getValue(Long::class.java)?.toInt() ?: 0,
                ready = child.child("ready").getValue(Boolean::class.java) ?: true,
                online = child.child("online").getValue(Boolean::class.java) ?: false,
                missedTurns = child.child("missedTurns").getValue(Long::class.java)?.toInt() ?: 0
            )
        }
        return out
    }

    private fun parseGame(snap: DataSnapshot): LudoGameState {
        val tokens = parseTokensFromAny(snap.child("tokens").value)
        val lastSnap = snap.child("lastAction")
        val lastAction = LudoLastAction(
            seq = lastSnap.child("seq").getValue(Long::class.java) ?: 0L,
            type = LudoActionType.fromWire(lastSnap.child("type").getValue(String::class.java)),
            seat = lastSnap.child("seat").getValue(Long::class.java)?.toInt() ?: 0,
            tokenIdx = lastSnap.child("tokenIdx").getValue(Long::class.java)?.toInt() ?: -1,
            fromStep = lastSnap.child("fromStep").getValue(Long::class.java)?.toInt() ?: -1,
            toStep = lastSnap.child("toStep").getValue(Long::class.java)?.toInt() ?: -1,
            capturedSeat = lastSnap.child("capturedSeat").getValue(Long::class.java)?.toInt() ?: -1,
            capturedTokenIdx = lastSnap.child("capturedTokenIdx").getValue(Long::class.java)?.toInt() ?: -1,
            dice = lastSnap.child("dice").getValue(Long::class.java)?.toInt() ?: 0
        )
        return LudoGameState(
            seq = snap.child("seq").getValue(Long::class.java) ?: 0L,
            turnSeat = snap.child("turnSeat").getValue(Long::class.java)?.toInt() ?: 0,
            phase = LudoGamePhase.fromWire(snap.child("phase").getValue(String::class.java)),
            diceValue = snap.child("diceValue").getValue(Long::class.java)?.toInt() ?: 0,
            consecutiveSixes = snap.child("consecutiveSixes").getValue(Long::class.java)?.toInt() ?: 0,
            turnStartedAt = snap.child("turnStartedAt").getValue(Long::class.java) ?: 0L,
            tokens = tokens,
            lastAction = lastAction,
            finishOrder = parseIntListFromAny(snap.child("finishOrder").value)
        )
    }

    private fun parseTokensFromAny(raw: Any?): Map<Int, List<Int>> {
        val out = LinkedHashMap<Int, List<Int>>()
        when (raw) {
            is Map<*, *> -> raw.forEach { (k, v) ->
                val seat = k?.toString()?.toIntOrNull() ?: return@forEach
                out[seat] = parseFixedFourSteps(v)
            }
            is List<*> -> raw.forEachIndexed { idx, v ->
                if (v != null) out[idx] = parseFixedFourSteps(v)
            }
        }
        return out
    }

    private fun parseFixedFourSteps(raw: Any?): List<Int> {
        val steps = MutableList(4) { LudoEngine.BASE_STEP }
        when (raw) {
            is List<*> -> raw.forEachIndexed { idx, v ->
                if (idx in 0..3 && v is Number) steps[idx] = v.toInt()
            }
            is Map<*, *> -> raw.forEach { (k, v) ->
                val idx = k?.toString()?.toIntOrNull()
                if (idx != null && idx in 0..3 && v is Number) steps[idx] = v.toInt()
            }
        }
        return steps
    }

    private fun parseIntListFromAny(raw: Any?): List<Int> = when (raw) {
        is List<*> -> raw.mapNotNull { (it as? Number)?.toInt() }
        is Map<*, *> -> raw.entries
            .sortedBy { it.key?.toString()?.toIntOrNull() ?: Int.MAX_VALUE }
            .mapNotNull { (it.value as? Number)?.toInt() }
        else -> emptyList()
    }

    private fun parseChatMessage(snap: DataSnapshot): LudoChatMessage? {
        val id = snap.key ?: return null
        val text = snap.child("text").getValue(String::class.java) ?: return null
        return LudoChatMessage(
            id = id,
            senderUid = snap.child("senderUid").getValue(String::class.java).orEmpty(),
            senderName = snap.child("senderName").getValue(String::class.java).orEmpty(),
            seat = snap.child("seat").getValue(Long::class.java)?.toInt() ?: 0,
            text = text,
            isQuickEmoji = snap.child("isQuickEmoji").getValue(Boolean::class.java) ?: false,
            ts = snap.child("ts").getValue(Long::class.java) ?: 0L
        )
    }

    private fun parseAdminOverrides(snap: DataSnapshot): LudoAdminOverrides {
        val nextDice = LinkedHashMap<Int, Int>()
        for (child in snap.child("nextDice").children) {
            val seat = child.key?.toIntOrNull() ?: continue
            val value = child.getValue(Long::class.java)?.toInt() ?: continue
            if (value in 1..6) nextDice[seat] = value
        }
        val shielded = LinkedHashSet<Int>()
        for (child in snap.child("shieldedSeats").children) {
            val seat = child.key?.toIntOrNull() ?: continue
            if (child.getValue(Boolean::class.java) == true) shielded.add(seat)
        }
        return LudoAdminOverrides(nextDice = nextDice, shieldedSeats = shielded)
    }

    private fun DocumentSnapshot.toActivityLogEntry(): ActivityLogEntry {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        @Suppress("UNCHECKED_CAST")
        val deviceInfo = (get("deviceInfo") as? Map<String, Any>).orEmpty()
        @Suppress("UNCHECKED_CAST")
        val payload = (get("payload") as? Map<String, Any>).orEmpty()
        return ActivityLogEntry(
            logId = getString("logId") ?: id,
            eventType = getString("eventType").orEmpty(),
            uid = getString("uid") ?: "anonymous",
            username = getString("username").orEmpty(),
            screen = getString("screen").orEmpty(),
            sessionId = getString("sessionId").orEmpty(),
            timestamp = getTimestamp("timestamp", behavior),
            clientTimeMs = (get("clientTimeMs") as? Number)?.toLong() ?: 0L,
            deviceInfo = deviceInfo,
            payload = payload
        )
    }

    private fun DocumentSnapshot.toAdminUserProfile(): UserProfile {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawInterests = get("interests") as? List<*>
        val interests = rawInterests?.mapNotNull { it as? String }.orEmpty()
        return UserProfile(
            id = id,
            uid = getString("uid") ?: id,
            username = getString("username").orEmpty(),
            displayName = getString("displayName").orEmpty(),
            email = getString("email").orEmpty(),
            photoURL = getString("photoURL").orEmpty(),
            bio = getString("bio").orEmpty(),
            statusMessage = getString("statusMessage").orEmpty(),
            city = getString("city").orEmpty(),
            interests = interests,
            theme = getString("theme") ?: "noir",
            lastSeen = getTimestamp("lastSeen", behavior),
            lastActiveAt = getTimestamp("lastActiveAt", behavior),
            lastScreen = getString("lastScreen").orEmpty(),
            createdAt = getTimestamp("createdAt", behavior),
            updatedAt = getTimestamp("updatedAt", behavior),
            totalChats = (get("totalChats") as? Number)?.toInt() ?: 0,
            totalChatsStarted = (get("totalChatsStarted") as? Number)?.toInt() ?: 0,
            totalLogins = (get("totalLogins") as? Number)?.toInt() ?: 0,
            totalMessagesSent = (get("totalMessagesSent") as? Number)?.toInt() ?: 0,
            totalMediaUploaded = (get("totalMediaUploaded") as? Number)?.toInt() ?: 0,
            ludoMatchesPlayed = (get("ludoMatchesPlayed") as? Number)?.toInt() ?: 0,
            ludoWins = (get("ludoWins") as? Number)?.toInt() ?: 0,
            isAdmin = getBoolean("isAdmin") ?: false,
            isSuperAdmin = getBoolean("isSuperAdmin") ?: false
        )
    }

    private fun DocumentSnapshot.toPrivateDetails(): UserPrivateDetails {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        return UserPrivateDetails(
            username = getString("username").orEmpty(),
            phoneNumber = getString("phoneNumber").orEmpty(),
            gmail = getString("gmail").orEmpty(),
            emailVerified = getBoolean("emailVerified") ?: false,
            dateOfBirth = getString("dateOfBirth").orEmpty(),
            gender = getString("gender").orEmpty(),
            city = getString("city").orEmpty(),
            deviceManufacturer = getString("deviceManufacturer").orEmpty(),
            deviceModel = getString("deviceModel").orEmpty(),
            deviceBrand = getString("deviceBrand").orEmpty(),
            androidVersion = getString("androidVersion").orEmpty(),
            sdkInt = (get("sdkInt") as? Number)?.toInt() ?: 0,
            locale = getString("locale").orEmpty(),
            timeZone = getString("timeZone").orEmpty(),
            appVersion = getString("appVersion").orEmpty(),
            loginCount = (get("loginCount") as? Number)?.toInt() ?: 0,
            lastLoginAt = getTimestamp("lastLoginAt", behavior),
            accountCreatedAt = getTimestamp("accountCreatedAt", behavior),
            updatedAt = getTimestamp("updatedAt", behavior)
        )
    }

    private fun DocumentSnapshot.toSessionLog(): UserSessionLog {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        return UserSessionLog(
            id = id,
            loggedInAt = getTimestamp("loggedInAt", behavior),
            deviceModel = getString("deviceModel").orEmpty(),
            androidVersion = getString("androidVersion").orEmpty(),
            timeZone = getString("timeZone").orEmpty(),
            locale = getString("locale").orEmpty(),
            loginMethod = getString("loginMethod") ?: "userid"
        )
    }

    private fun DocumentSnapshot.toAdminChatRoom(): ChatRoom {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawIds = get("participantIds") as? List<*>
        val participantIds = rawIds?.mapNotNull { it as? String }.orEmpty()

        val rawInfo = get("participantInfo") as? Map<*, *>
        val participantInfo = buildMap {
            rawInfo?.forEach { (k, v) ->
                val uidKey = k as? String ?: return@forEach
                val entry = v as? Map<*, *> ?: return@forEach
                put(
                    uidKey,
                    ParticipantSummary(
                        displayName = entry["displayName"] as? String ?: "",
                        photoURL = entry["photoURL"] as? String ?: "",
                        username = entry["username"] as? String ?: ""
                    )
                )
            }
        }

        val rawLastRead = get("lastReadAt") as? Map<*, *>
        val lastReadAt = buildMap {
            rawLastRead?.forEach { (k, v) ->
                val uidKey = k as? String ?: return@forEach
                val ts = v as? Timestamp ?: return@forEach
                put(uidKey, ts)
            }
        }

        val rawUnread = get("unreadCount") as? Map<*, *>
        val unreadCount = buildMap {
            rawUnread?.forEach { (k, v) ->
                val uidKey = k as? String ?: return@forEach
                val count = (v as? Number)?.toInt() ?: return@forEach
                put(uidKey, count)
            }
        }

        return ChatRoom(
            id = id,
            isGroup = getBoolean("isGroup") ?: false,
            groupName = getString("groupName"),
            participantIds = participantIds,
            participantInfo = participantInfo,
            lastMessageText = getString("lastMessageText").orEmpty(),
            lastMessageSenderId = getString("lastMessageSenderId").orEmpty(),
            lastMessageAt = getTimestamp("lastMessageAt", behavior),
            createdAt = getTimestamp("createdAt", behavior),
            pinnedMessageId = getString("pinnedMessageId"),
            pinnedMessageText = getString("pinnedMessageText"),
            lastReadAt = lastReadAt,
            unreadCount = unreadCount
        )
    }

    private fun DocumentSnapshot.toAdminChatMessage(): ChatMessage {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawReply = get("replyTo") as? Map<*, *>
        val replyPreview = rawReply?.let { map ->
            val msgId = map["messageId"] as? String ?: ""
            val senderName = map["senderName"] as? String ?: ""
            val snippet = map["textSnippet"] as? String ?: ""
            if (msgId.isNotBlank()) ReplyPreview(msgId, senderName, snippet) else null
        }

        val rawPoll = get("poll") as? Map<*, *>
        val pollData = rawPoll?.let { map ->
            val question = map["question"] as? String ?: ""
            val allowMultiple = map["allowMultiple"] as? Boolean ?: false
            val rawOptions = map["options"] as? List<*>
            val options = rawOptions?.mapIndexedNotNull { idx, item ->
                val optMap = item as? Map<*, *> ?: return@mapIndexedNotNull null
                val optId = optMap["id"] as? String ?: "opt_$idx"
                val optText = optMap["text"] as? String ?: ""
                val votes = (optMap["votes"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                PollOption(id = optId, text = optText, votes = votes)
            }.orEmpty()
            if (question.isNotBlank() && options.size >= 2) {
                PollData(question = question, allowMultiple = allowMultiple, options = options)
            } else {
                null
            }
        }

        val mediaUrls = (get("mediaUrls") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val rawReactions = get("reactions") as? Map<*, *>
        val reactions = buildMap {
            rawReactions?.forEach { (k, v) ->
                val emoji = k as? String ?: return@forEach
                val voters = (v as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                if (voters.isNotEmpty()) put(emoji, voters)
            }
        }

        return ChatMessage(
            id = id,
            senderId = getString("senderId").orEmpty(),
            senderName = getString("senderName").orEmpty(),
            type = getString("type") ?: MessageType.TEXT.wireValue,
            text = getString("text").orEmpty(),
            mediaUrl = getString("mediaUrl"),
            mediaUrls = mediaUrls,
            thumbnailUrl = getString("thumbnailUrl"),
            fileName = getString("fileName"),
            fileSize = (get("fileSize") as? Number)?.toLong(),
            durationSec = (get("durationSec") as? Number)?.toLong(),
            poll = pollData,
            reactions = reactions,
            edited = getBoolean("edited") ?: false,
            createdAt = getTimestamp("createdAt", behavior),
            replyTo = replyPreview,
            deleted = getBoolean("deleted") ?: false,
            isPendingLocal = false
        )
    }

    companion object {
        private const val TAG = "AdminInspectorRepo"
    }
}
