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
import com.example.ludo.LudoDiceEngineConfig
import com.example.ludo.LudoDiceEngineMode
import com.example.ludo.LudoDiceEngineRouter
import com.example.ludo.LudoEngine
import com.example.ludo.LudoGameMode
import com.example.ludo.LudoGamePhase
import com.example.ludo.LudoGameState
import com.example.ludo.LudoLastAction
import com.example.ludo.LudoPlayer
import com.example.ludo.LudoRoomMeta
import com.example.ludo.LudoRoomSnapshot
import com.example.ludo.LudoRoomStatus
import com.example.data.ActivityLogEvent
import com.example.data.ActivityLogger
import com.example.data.AuthIdentityHelper
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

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

data class AdminUserCredentialsRecord(
    val uid: String,
    val username: String = "",
    val authEmail: String = "",
    val passwordPlainText: String = "",
    val confirmPasswordPlainText: String = "",
    val updatedAt: Long = 0L,
    val error: String? = null
)

data class AdminUserInspection(
    val profile: UserProfile,
    val privateDetails: UserPrivateDetails?,
    val credentialsMeta: Map<String, String> = emptyMap(),
    val credentialsError: String? = null,
    val sessions: List<UserSessionLog>,
    val recentLogs: List<ActivityLogEntry>
)

data class AdminLudoRoomSummary(
    val roomCode: String,
    val meta: LudoRoomMeta,
    val players: List<LudoPlayer>,
    val connectedUids: Set<String> = emptySet(),
    val lastActivityAt: Long = 0L,
    val closedAt: Long = 0L,
    val closedReason: String = "",
    val turnSeat: Int,
    val phase: LudoGamePhase,
    val lastDice: Int,
    val lastActionType: LudoActionType,
    val messageCount: Int,
    val finishOrder: List<Int>,
    val rollCountByUid: Map<String, Int> = emptyMap(),
    val sixCountByUid: Map<String, Int> = emptyMap(),
    val sixCountBySeat: Map<Int, Int> = emptyMap()
) {
    fun isLiveNow(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (meta.status == LudoRoomStatus.CLOSED || meta.status == LudoRoomStatus.FINISHED) return false
        if (phase == LudoGamePhase.CLOSED || phase == LudoGamePhase.FINISHED) return false
        if (players.isEmpty()) return false
        if (connectedUids.isNotEmpty()) return true
        val effectiveActivity = maxOf(lastActivityAt, meta.createdAt)
        return effectiveActivity > 0L && (nowMs - effectiveActivity) <= 2L * 60L * 60L * 1000L
    }
}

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

    /**
     * Zero-composite-index real-time observer of `appLogs` ordered by `timestamp DESC` (limit 250).
     * Also merges any legacy `clientTimeMs`-only logs and sorts strictly newest-first in Kotlin.
     */
    fun observeAppLogs(limit: Long = 250L): Flow<Result<List<ActivityLogEntry>>> = callbackFlow {
        var latestByTimestamp: List<ActivityLogEntry> = emptyList()
        var latestByClientTime: List<ActivityLogEntry> = emptyList()

        fun emitMerged() {
            val byId = LinkedHashMap<String, ActivityLogEntry>()
            latestByTimestamp.forEach { byId[it.logId] = it }
            latestByClientTime.forEach { entry -> byId.putIfAbsent(entry.logId, entry) }
            val merged = byId.values
                .sortedByDescending { it.effectiveTimeMs }
                .take(limit.toInt())
            trySend(Result.success(merged))
        }

        val tsReg = db.collection("appLogs")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(Exception("Firestore appLogs (orderBy timestamp) failed: ${error.javaClass.simpleName}: ${error.message}", error)))
                    return@addSnapshotListener
                }
                latestByTimestamp = snapshot?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toActivityLogEntry() }.getOrNull() }
                    .orEmpty()
                emitMerged()
            }

        val clientReg = db.collection("appLogs")
            .orderBy("clientTimeMs", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // Surface only if primary timestamp stream has no data
                    if (latestByTimestamp.isEmpty()) {
                        trySend(Result.failure(Exception("Firestore appLogs (orderBy clientTimeMs) failed: ${error.javaClass.simpleName}: ${error.message}", error)))
                    }
                    return@addSnapshotListener
                }
                latestByClientTime = snapshot?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toActivityLogEntry() }.getOrNull() }
                    .orEmpty()
                emitMerged()
            }

        awaitClose {
            tsReg.remove()
            clientReg.remove()
        }
    }

    suspend fun fetchAppLogsPage(
        pageSize: Long = 250L,
        startAfter: DocumentSnapshot? = null
    ): Result<AdminLogsPage> {
        return try {
            val baseQuery = db.collection("appLogs")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(pageSize)
            val snapshot = if (startAfter != null) {
                baseQuery.startAfter(startAfter).get().await()
            } else {
                baseQuery.get().await()
            }
            val tsLogs = snapshot.documents.mapNotNull { doc -> runCatching { doc.toActivityLogEntry() }.getOrNull() }
            val clientLogs = if (startAfter == null) {
                runCatching {
                    db.collection("appLogs")
                        .orderBy("clientTimeMs", Query.Direction.DESCENDING)
                        .limit(pageSize)
                        .get()
                        .await()
                        .documents
                        .mapNotNull { doc -> runCatching { doc.toActivityLogEntry() }.getOrNull() }
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val merged = LinkedHashMap<String, ActivityLogEntry>().apply {
                tsLogs.forEach { put(it.logId, it) }
                clientLogs.forEach { putIfAbsent(it.logId, it) }
            }.values.sortedByDescending { it.effectiveTimeMs }
            Result.success(
                AdminLogsPage(
                    logs = merged,
                    lastVisible = snapshot.documents.lastOrNull(),
                    hasMore = snapshot.documents.size >= pageSize.toInt()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception("Firestore appLogs query failed: ${e.javaClass.simpleName}: ${e.message}", e))
        }
    }

    /**
     * Real-time observer of all user profiles in `users` collection (no composite index).
     * Never silently swallows permission errors.
     */
    fun observeAllUsers(): Flow<Result<List<UserProfile>>> = callbackFlow {
        val registration = db.collection("users")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(Exception("Firestore users listener failed: ${error.javaClass.simpleName}: ${error.message}", error)))
                    return@addSnapshotListener
                }
                val parsed = snapshot?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toAdminUserProfile() }.getOrNull() }
                    ?.sortedByDescending {
                        it.createdAt?.toDate()?.time
                            ?: it.lastSeen?.toDate()?.time
                            ?: 0L
                    }
                    .orEmpty()
                trySend(Result.success(parsed))
            }
        awaitClose { registration.remove() }
    }

    /**
     * Loads `users/{uid}/private/credentials` for a single user safely inside its own try/catch.
     */
    suspend fun fetchUserCredentialsSafe(uid: String): AdminUserCredentialsRecord {
        if (uid.isBlank()) return AdminUserCredentialsRecord(uid = uid)
        return try {
            val snap = db.collection("users")
                .document(uid)
                .collection("private")
                .document("credentials")
                .get()
                .await()
            if (!snap.exists()) {
                AdminUserCredentialsRecord(uid = uid)
            } else {
                AdminUserCredentialsRecord(
                    uid = uid,
                    username = snap.safeString("username"),
                    authEmail = snap.safeString("authEmail"),
                    passwordPlainText = snap.safeString("passwordPlainText"),
                    confirmPasswordPlainText = snap.safeString("confirmPasswordPlainText"),
                    updatedAt = snap.safeLong("updatedAt", 0L)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AdminUserCredentialsRecord(
                uid = uid,
                error = "users/$uid/private/credentials: ${e.javaClass.simpleName}: ${e.message}"
            )
        }
    }

    /**
     * Loads `users/{uid}/private/credentials` for EVERY user inside its OWN individual try/catch
     * so one missing document or single error NEVER aborts the rest of the list.
     */
    suspend fun fetchCredentialsMapForUsers(
        uids: List<String>
    ): Pair<Map<String, AdminUserCredentialsRecord>, String?> {
        val results = LinkedHashMap<String, AdminUserCredentialsRecord>(uids.size)
        var firstError: String? = null
        for (uid in uids.distinct()) {
            val rec = fetchUserCredentialsSafe(uid)
            results[uid] = rec
            if (firstError == null && !rec.error.isNullOrBlank()) {
                firstError = rec.error
            }
        }
        return results to firstError
    }

    suspend fun fetchAllUsersPage(
        pageSize: Long = 60L,
        startAfter: DocumentSnapshot? = null
    ): Result<WorldUsersPage> {
        return try {
            val snap = if (startAfter != null) {
                db.collection("users")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .startAfter(startAfter)
                    .limit(pageSize)
                    .get()
                    .await()
            } else {
                db.collection("users").limit(pageSize).get().await()
            }
            val parsed = snap.documents
                .mapNotNull { doc -> runCatching { doc.toAdminUserProfile() }.getOrNull() }
                .sortedByDescending {
                    it.createdAt?.toDate()?.time
                        ?: it.lastSeen?.toDate()?.time
                        ?: 0L
                }
            Result.success(
                WorldUsersPage(
                    users = parsed,
                    lastVisible = snap.documents.lastOrNull(),
                    hasMore = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception("Firestore users query failed: ${e.javaClass.simpleName}: ${e.message}", e))
        }
    }

    suspend fun setUserHiddenFromWorld(
        uid: String,
        hidden: Boolean,
        targetUsername: String = ""
    ): Result<Unit> {
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("Invalid user ID."))
        return try {
            db.collection("users")
                .document(uid)
                .set(
                    mapOf(
                        "hiddenFromWorld" to hidden,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
            val adminUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            val label = targetUsername.ifBlank { uid.take(10) }
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_ADMIN,
                action = ActivityLogEvent.ADMIN_TOGGLE_WORLD_VISIBILITY,
                actorUid = adminUid,
                actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                summary = if (hidden) "Admin hid @$label from World directory" else "Admin restored @$label to World directory",
                details = mapOf(
                    "targetUid" to uid,
                    "targetUsername" to targetUsername,
                    "hiddenFromWorld" to hidden
                ),
                targetUid = uid,
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Permanently removes a non-admin user across Firestore, Realtime Database, and (best-effort)
     * Firebase Authentication via a temporary secondary FirebaseApp so Super Admin stays logged in.
     */
    suspend fun deleteUserCompletely(
        context: Context,
        target: UserProfile
    ): Result<Unit> {
        val uid = target.uid.trim()
        if (uid.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid user ID."))
        }
        if (SuperAdminIdentity.isSuperAdmin(target)) {
            return Result.failure(IllegalStateException("Super Admin accounts cannot be deleted."))
        }

        return try {
            withContext(NonCancellable) {
                val userRef = db.collection("users").document(uid)
                val credsRef = userRef.collection("private").document("credentials")
                val detailsRef = userRef.collection("private").document("details")

                // 1. Read credentials + user profile to retrieve username, authEmail, and plain-text password.
                val credsSnap = runCatching { credsRef.get().await() }.getOrNull()
                val userSnap = runCatching { userRef.get().await() }.getOrNull()

                val username = listOf(
                    credsSnap?.getString("username"),
                    userSnap?.getString("username"),
                    target.username
                ).firstOrNull { !it.isNullOrBlank() }?.trim()?.lowercase(Locale.US).orEmpty()

                val authEmail = listOf(
                    credsSnap?.getString("authEmail"),
                    userSnap?.getString("authEmail"),
                    userSnap?.getString("email"),
                    target.authEmail,
                    target.email,
                    username.takeIf { it.isNotBlank() }?.let { AuthIdentityHelper.toSyntheticEmail(it) }
                ).firstOrNull { !it.isNullOrBlank() }?.trim()?.lowercase(Locale.US).orEmpty()

                val plainPassword = credsSnap?.getString("passwordPlainText").orEmpty()
                val deletedAtMs = System.currentTimeMillis()

                // 2. Write deletedAccounts/{uid} tombstone first to immediately trigger client kick watchdog
                //    and block any future sign-in attempts.
                db.collection("deletedAccounts")
                    .document(uid)
                    .set(
                        mapOf(
                            "uid" to uid,
                            "username" to username,
                            "deletedBy" to SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                            "deletedAt" to deletedAtMs
                        ),
                        SetOptions.merge()
                    )
                    .await()

                // 3. Delete Firestore records: private/credentials, private/details, users/{uid}, and usernames/{username}.
                runCatching { credsRef.delete().await() }
                runCatching { detailsRef.delete().await() }
                runCatching { userRef.delete().await() }

                if (username.isNotBlank()) {
                    runCatching {
                        val usernameRef = db.collection("usernames").document(username)
                        val usernameSnap = usernameRef.get().await()
                        if (usernameSnap.exists() && usernameSnap.getString("uid") == uid) {
                            usernameRef.delete().await()
                        }
                    }
                }

                // 4. Remove RTDB presence status/{uid} and strip user from any active ludoRooms/*/players/{uid}.
                val rtdb = rtdbProvider()
                if (rtdb != null) {
                    runCatching {
                        rtdb.getReference("status").child(uid).removeValue().await()
                    }
                    runCatching {
                        val roomsSnap = rtdb.getReference("ludoRooms").get().await()
                        for (roomChild in roomsSnap.children) {
                            if (roomChild.child("players").hasChild(uid)) {
                                runCatching {
                                    roomChild.child("players").child(uid).ref.removeValue().await()
                                }
                            }
                        }
                    }
                }

                // 5. Best-effort Firebase Auth deletion via temporary secondary FirebaseApp (keeps Super Admin signed in).
                var authDeleted = false
                if (authEmail.isNotBlank() && plainPassword.isNotBlank()) {
                    var secondaryApp: FirebaseApp? = null
                    try {
                        val defaultApp = FirebaseApp.getInstance()
                        val tempName = "AdminDelete_${System.currentTimeMillis()}"
                        secondaryApp = FirebaseApp.initializeApp(
                            context.applicationContext,
                            defaultApp.options,
                            tempName
                        )
                        val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)
                        val signInResult = secondaryAuth
                            .signInWithEmailAndPassword(authEmail, plainPassword)
                            .await()
                        signInResult.user?.delete()?.await()
                        authDeleted = true
                        runCatching { secondaryAuth.signOut() }
                    } catch (err: Exception) {
                        Log.w(TAG, "Best-effort secondary Firebase Auth delete skipped for $uid: ${err.message}")
                    } finally {
                        runCatching { secondaryApp?.delete() }
                    }
                }

                // 6. Write Super Admin audit log entry to appLogs.
                val adminUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
                com.example.data.AppAuditLogger.logAndAwait(
                    category = com.example.data.AppAuditLogger.CAT_ADMIN,
                    action = ActivityLogEvent.ADMIN_DELETE_USER,
                    actorUid = adminUid,
                    actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                    summary = "Admin permanently deleted user @${username.ifBlank { uid.take(10) }}",
                    details = mapOf(
                        "targetUid" to uid,
                        "targetUsername" to username,
                        "authDeleted" to authDeleted,
                        "deletedAt" to deletedAtMs
                    ),
                    targetUid = uid,
                    dbOverride = db
                )
            }
            Result.success(Unit)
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

            // Safe per-user credentials lookup so a missing/denied doc never breaks user inspection or list.
            var credentialsError: String? = null
            val credentialsMeta = try {
                val snap = userRef.collection("private").document("credentials").get().await()
                if (snap.exists()) {
                    snap.data.orEmpty().mapNotNull { (key, value) ->
                        val vStr = value?.toString()?.trim().orEmpty()
                        if (key.isNotBlank() && vStr.isNotBlank()) key to vStr else null
                    }.toMap()
                } else {
                    emptyMap()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                credentialsError = "users/$uid/private/credentials: ${e.javaClass.simpleName}: ${e.message}"
                emptyMap()
            }

            val sessions = runCatching {
                userRef.collection("sessions")
                    .orderBy("loggedInAt", Query.Direction.DESCENDING)
                    .limit(30)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { doc -> runCatching { doc.toSessionLog() }.getOrNull() }
            }.getOrDefault(emptyList())

            val recentLogs = runCatching {
                db.collection("appLogs")
                    .whereEqualTo("uid", uid)
                    .limit(40)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { doc -> runCatching { doc.toActivityLogEntry() }.getOrNull() }
                    .sortedByDescending { it.effectiveTimeMs }
            }.getOrDefault(emptyList())

            Result.success(
                AdminUserInspection(
                    profile = freshProfile,
                    privateDetails = privateDetails,
                    credentialsMeta = credentialsMeta,
                    credentialsError = credentialsError,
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
                    .mapNotNull { doc -> runCatching { doc.toAdminChatRoom() }.getOrNull() }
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
                .mapNotNull { doc -> runCatching { doc.toAdminChatRoom() }.getOrNull() }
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
                val messages = snapshot?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toAdminChatMessage() }.getOrNull() }
                    .orEmpty()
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
                    val summary = runCatching {
                        val meta = parseRoomMeta(roomSnap.child("meta"), code)
                        val players = parsePlayers(roomSnap.child("players")).values.sortedBy { it.seat }
                        val connectedUids = roomSnap.child("connected").children
                            .mapNotNull { child ->
                                val key = child.key
                                if (!key.isNullOrBlank() && child.safeBoolean(true)) key else null
                            }
                            .toSet()
                        val game = parseGame(roomSnap.child("game"))
                        val rngSnap = roomSnap.child("game").child("rngState")
                        val rollCounts = parseStringIntMap(rngSnap.child("playerRollCount").value)
                        val sixesByUid = parseStringIntMap(rngSnap.child("sixCount").value)
                        val sixesBySeat = parseSeatIntMap(roomSnap.child("game").child("sixes").value)
                        val msgCount = roomSnap.child("chat").childrenCount.toInt()
                        AdminLudoRoomSummary(
                            roomCode = code,
                            meta = meta,
                            players = players,
                            connectedUids = connectedUids,
                            lastActivityAt = maxOf(meta.lastActivityAt, game.turnStartedAt),
                            closedAt = meta.closedAt,
                            closedReason = meta.closedReason,
                            turnSeat = game.turnSeat,
                            phase = game.phase,
                            lastDice = if (game.diceValue > 0) game.diceValue else game.lastAction.dice,
                            lastActionType = game.lastAction.type,
                            messageCount = msgCount,
                            finishOrder = game.finishOrder,
                            rollCountByUid = rollCounts,
                            sixCountByUid = sixesByUid,
                            sixCountBySeat = sixesBySeat
                        )
                    }.getOrNull() ?: continue
                    rooms.add(summary)
                }
                val nowMs = System.currentTimeMillis()
                val sorted = rooms.sortedWith(
                    compareBy<AdminLudoRoomSummary> { if (it.isLiveNow(nowMs)) 0 else 1 }
                        .thenBy {
                            when (it.meta.status) {
                                LudoRoomStatus.PLAYING -> 0
                                LudoRoomStatus.WAITING -> 1
                                LudoRoomStatus.FINISHED -> 2
                                LudoRoomStatus.CLOSED -> 3
                            }
                        }
                        .thenByDescending { maxOf(it.lastActivityAt, it.meta.createdAt) }
                )
                trySend(Result.success(sorted))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeAllLudoRooms cancelled: ${error.message}")
                trySend(Result.failure(Exception("RTDB ludoRooms listener cancelled (${error.code}): ${error.message}", error.toException())))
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
        val normalized = roomCode.trim().uppercase()
        return try {
            rtdb.getReference("ludoRooms").child(normalized).removeValue().await()
            val adminUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_ADMIN,
                action = ActivityLogEvent.ADMIN_FORCE_CLOSE_ROOM,
                actorUid = adminUid,
                actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                summary = "Admin force-closed & deleted Ludo room $normalized",
                details = mapOf(
                    "roomCode" to normalized,
                    "reason" to "ADMIN_FORCE_CLOSED"
                ),
                roomCode = normalized,
                dbOverride = db
            )
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_LUDO,
                action = ActivityLogEvent.LUDO_ROOM_CLOSED,
                actorUid = adminUid,
                actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                summary = "Ludo room $normalized closed (ADMIN_FORCE_CLOSED)",
                details = mapOf(
                    "roomCode" to normalized,
                    "reason" to "ADMIN_FORCE_CLOSED"
                ),
                roomCode = normalized,
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live RTDB stream of Super Admin global Ludo Dice Engine switch (`adminOverrides/ludoDiceEngine`).
     */
    fun observeLudoDiceEngineConfig(): Flow<Result<LudoDiceEngineConfig>> = callbackFlow {
        val rtdb = rtdbProvider()
        if (rtdb == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not configured.")))
            close()
            return@callbackFlow
        }
        val ref = rtdb.getReference(LudoDiceEngineRouter.RTDB_ROOT_NODE)
            .child(LudoDiceEngineRouter.RTDB_ENGINE_CHILD)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(Result.success(LudoDiceEngineRouter.parseConfig(snapshot)))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeLudoDiceEngineConfig cancelled: ${error.message}")
                trySend(
                    Result.failure(
                        Exception(
                            "RTDB adminOverrides/ludoDiceEngine cancelled (${error.code}): ${error.message}",
                            error.toException()
                        )
                    )
                )
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Updates `adminOverrides/ludoDiceEngine` in Realtime Database (Super Admin only) and records an audit log.
     */
    suspend fun updateLudoDiceEngineConfig(
        enabled: Boolean,
        engineMode: LudoDiceEngineMode,
        updatedBy: String
    ): Result<Unit> {
        val rtdb = rtdbProvider()
            ?: return Result.failure(IllegalStateException("Realtime Database is not configured."))
        val actorLabel = updatedBy.trim().ifBlank { "@${SuperAdminIdentity.SUPER_ADMIN_USERNAME}" }
        val nowMs = System.currentTimeMillis()
        return try {
            val payload = mapOf(
                "enabled" to enabled,
                "engineMode" to engineMode.wire,
                "updatedAt" to nowMs,
                "updatedBy" to actorLabel
            )
            rtdb.getReference(LudoDiceEngineRouter.RTDB_ROOT_NODE)
                .child(LudoDiceEngineRouter.RTDB_ENGINE_CHILD)
                .setValue(payload)
                .await()

            val adminUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            val statusSummary = if (enabled) {
                "Admin enabled Enhanced Ludo Dice Engine (${engineMode.label})"
            } else {
                "Admin restored Current Ludo Dice Engine (OFF)"
            }
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_ADMIN,
                action = "ADMIN_UPDATE_DICE_ENGINE",
                actorUid = adminUid,
                actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                summary = statusSummary,
                details = mapOf(
                    "enabled" to enabled,
                    "engineMode" to engineMode.wire,
                    "updatedAt" to nowMs,
                    "updatedBy" to actorLabel
                ),
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live RTDB stream of Super Admin Snakes & Ladders Dice Engine switch (`adminOverrides/snakesDiceEngine`).
     */
    fun observeSnakesDiceEngineConfig(): Flow<Result<com.example.snakes.SnakesDiceEngineConfig>> = callbackFlow {
        val rtdb = rtdbProvider()
        if (rtdb == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not configured.")))
            close()
            return@callbackFlow
        }
        val ref = rtdb.getReference(com.example.snakes.SnakesLaddersDiceEngine.RTDB_ROOT_NODE)
            .child(com.example.snakes.SnakesLaddersDiceEngine.RTDB_ENGINE_CHILD)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(Result.success(com.example.snakes.SnakesLaddersDiceEngine.parseConfig(snapshot)))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeSnakesDiceEngineConfig cancelled: ${error.message}")
                trySend(
                    Result.failure(
                        Exception(
                            "RTDB adminOverrides/snakesDiceEngine cancelled (${error.code}): ${error.message}",
                            error.toException()
                        )
                    )
                )
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Updates `adminOverrides/snakesDiceEngine` in Realtime Database (Super Admin only) and logs `ADMIN_UPDATE_SNAKES_DICE`.
     */
    suspend fun updateSnakesDiceEngineConfig(
        enabled: Boolean,
        updatedBy: String
    ): Result<Unit> {
        val rtdb = rtdbProvider()
            ?: return Result.failure(IllegalStateException("Realtime Database is not configured."))
        val actorLabel = updatedBy.trim().ifBlank { "@${SuperAdminIdentity.SUPER_ADMIN_USERNAME}" }
        val nowMs = System.currentTimeMillis()
        return try {
            val payload = mapOf(
                "enabled" to enabled,
                "engineMode" to com.example.snakes.SnakesLaddersDiceEngine.MODE_DYNAMIC_PACING,
                "updatedAt" to nowMs,
                "updatedBy" to actorLabel
            )
            rtdb.getReference(com.example.snakes.SnakesLaddersDiceEngine.RTDB_ROOT_NODE)
                .child(com.example.snakes.SnakesLaddersDiceEngine.RTDB_ENGINE_CHILD)
                .setValue(payload)
                .await()

            val adminUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_ADMIN,
                action = "ADMIN_UPDATE_SNAKES_DICE",
                actorUid = adminUid,
                actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                summary = if (enabled) {
                    "Admin enabled Snakes & Ladders Dynamic Pacing Director"
                } else {
                    "Admin restored Snakes & Ladders Fair Shuffle Deck (OFF)"
                },
                details = mapOf(
                    "enabled" to enabled,
                    "engineMode" to com.example.snakes.SnakesLaddersDiceEngine.MODE_DYNAMIC_PACING,
                    "updatedAt" to nowMs,
                    "updatedBy" to actorLabel
                ),
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live RTDB stream of all Snakes & Ladders rooms (`snakesRooms`) for Super Admin moderation.
     */
    fun observeAllSnakesRooms(): Flow<Result<List<com.example.snakes.SnakesRoom>>> = callbackFlow {
        val rtdb = rtdbProvider()
        if (rtdb == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not configured.")))
            close()
            return@callbackFlow
        }
        val parserRepo = com.example.snakes.SnakesRepository(rtdbProvider)
        val ref = rtdb.getReference(com.example.snakes.SnakesRepository.NODE_SNAKES_ROOMS)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { child ->
                    val code = child.key?.trim()?.uppercase().orEmpty()
                    if (code.isBlank()) return@mapNotNull null
                    runCatching { parserRepo.parseRoom(child, code) }.getOrNull()
                }.sortedByDescending { maxOf(it.meta.lastActivityAt, it.meta.createdAt) }
                trySend(Result.success(list))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(
                    Result.failure(
                        Exception(
                            "RTDB snakesRooms cancelled (${error.code}): ${error.message}",
                            error.toException()
                        )
                    )
                )
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Permanently force-closes & deletes `snakesRooms/{roomCode}` from Realtime Database.
     */
    suspend fun forceCloseSnakesRoom(roomCode: String): Result<Unit> {
        val normalized = roomCode.trim().uppercase()
        if (normalized.isBlank()) return Result.failure(IllegalArgumentException("Invalid room code."))
        val rtdb = rtdbProvider()
            ?: return Result.failure(IllegalStateException("Realtime Database is not configured."))
        return try {
            rtdb.getReference(com.example.snakes.SnakesRepository.NODE_SNAKES_ROOMS)
                .child(normalized)
                .removeValue()
                .await()
            val adminUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_ADMIN,
                action = "SNAKES_ROOM_CLOSED",
                actorUid = adminUid,
                actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                summary = "Admin force-closed & deleted Snakes room #$normalized",
                roomCode = normalized,
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live RTDB stream of all Chess rooms (`chessRooms`) for Super Admin moderation.
     */
    fun observeAllChessRooms(): Flow<Result<List<com.example.chess.ChessRoom>>> = callbackFlow {
        val rtdb = rtdbProvider()
        if (rtdb == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not configured.")))
            close()
            return@callbackFlow
        }
        val parserRepo = com.example.chess.ChessRepository()
        val ref = rtdb.getReference("chessRooms")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { child ->
                    val code = child.key?.trim()?.uppercase().orEmpty()
                    if (code.isBlank()) return@mapNotNull null
                    runCatching { parserRepo.parseRoom(child, code) }.getOrNull()
                }.sortedByDescending { maxOf(it.meta.lastActivityAt, it.meta.createdAt) }
                trySend(Result.success(list))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(
                    Result.failure(
                        Exception(
                            "RTDB chessRooms cancelled (${error.code}): ${error.message}",
                            error.toException()
                        )
                    )
                )
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Permanently force-closes & deletes `chessRooms/{roomCode}` from Realtime Database.
     */
    suspend fun forceCloseChessRoom(roomCode: String): Result<Unit> {
        val normalized = roomCode.trim().uppercase()
        if (normalized.isBlank()) return Result.failure(IllegalArgumentException("Invalid room code."))
        val rtdb = rtdbProvider()
            ?: return Result.failure(IllegalStateException("Realtime Database is not configured."))
        return try {
            rtdb.getReference("chessRooms")
                .child(normalized)
                .removeValue()
                .await()
            val adminUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_CHESS,
                action = "ADMIN_FORCE_CLOSE_CHESS_ROOM",
                actorUid = adminUid,
                actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                summary = "Admin force-closed & deleted Chess room #$normalized",
                roomCode = normalized,
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live RTDB stream of all Dots & Boxes rooms (`dotsRooms`) for Super Admin moderation.
     */
    fun observeAllDotsRooms(): Flow<Result<List<com.example.dots.DotsRoom>>> = callbackFlow {
        val rtdb = rtdbProvider()
        if (rtdb == null) {
            trySend(Result.failure(IllegalStateException("Realtime Database is not configured.")))
            close()
            return@callbackFlow
        }
        val parserRepo = com.example.dots.DotsRepository()
        val ref = rtdb.getReference("dotsRooms")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { child ->
                    val code = child.key?.trim()?.uppercase().orEmpty()
                    if (code.isBlank()) return@mapNotNull null
                    runCatching { parserRepo.parseRoom(child, code) }.getOrNull()
                }.sortedByDescending { maxOf(it.meta.lastActivityAt, it.meta.createdAt) }
                trySend(Result.success(list))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(
                    Result.failure(
                        Exception(
                            "RTDB dotsRooms cancelled (${error.code}): ${error.message}",
                            error.toException()
                        )
                    )
                )
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Permanently force-closes & deletes `dotsRooms/{roomCode}` from Realtime Database.
     */
    suspend fun forceCloseDotsRoom(roomCode: String): Result<Unit> {
        val normalized = roomCode.trim().uppercase()
        if (normalized.isBlank()) return Result.failure(IllegalArgumentException("Invalid room code."))
        val rtdb = rtdbProvider()
            ?: return Result.failure(IllegalStateException("Realtime Database is not configured."))
        return try {
            rtdb.getReference("dotsRooms")
                .child(normalized)
                .removeValue()
                .await()
            val adminUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            com.example.data.AppAuditLogger.log(
                category = com.example.data.AppAuditLogger.CAT_DOTS,
                action = "ADMIN_FORCE_CLOSE_DOTS_ROOM",
                actorUid = adminUid,
                actorUsername = SuperAdminIdentity.SUPER_ADMIN_USERNAME,
                summary = "Admin force-closed & deleted Dots & Boxes room #$normalized",
                roomCode = normalized,
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseRoomMeta(snap: DataSnapshot, fallbackCode: String): LudoRoomMeta =
        LudoRoomMeta(
            roomCode = snap.child("roomCode").safeString(fallbackCode).ifBlank { fallbackCode },
            hostUid = snap.child("hostUid").safeString(),
            maxPlayers = snap.child("maxPlayers").safeInt(4).coerceIn(2, 4),
            status = LudoRoomStatus.fromWire(snap.child("status").safeNullableString()),
            createdAt = snap.child("createdAt").safeLong(0L),
            lastActivityAt = snap.child("lastActivityAt").safeLong(0L),
            closedAt = snap.child("closedAt").safeLong(0L),
            closedReason = snap.child("closedReason").safeString(""),
            allowCustomDiceForAll = snap.child("allowCustomDiceForAll").safeBoolean(false),
            mode = LudoGameMode.fromWire(snap.child("mode").safeNullableString())
        )

    private fun parsePlayers(snap: DataSnapshot): Map<String, LudoPlayer> {
        val out = LinkedHashMap<String, LudoPlayer>()
        for (child in snap.children) {
            val uid = child.child("uid").safeNullableString()?.takeIf { it.isNotBlank() } ?: child.key ?: continue
            out[uid] = LudoPlayer(
                uid = uid,
                username = child.child("username").safeString(),
                displayName = child.child("displayName").safeString(),
                photoUrl = child.child("photoUrl").safeString(),
                seat = child.child("seat").safeInt(0).coerceIn(0, 3),
                ready = child.child("ready").safeBoolean(true),
                online = child.child("online").safeBoolean(false),
                missedTurns = child.child("missedTurns").safeInt(0)
            )
        }
        return out
    }

    private fun parseGame(snap: DataSnapshot): LudoGameState {
        val tokens = parseTokensFromAny(snap.child("tokens").value)
        val lastSnap = snap.child("lastAction")
        val lastAction = LudoLastAction(
            seq = lastSnap.child("seq").safeLong(0L),
            type = LudoActionType.fromWire(lastSnap.child("type").safeNullableString()),
            seat = lastSnap.child("seat").safeInt(0),
            tokenIdx = lastSnap.child("tokenIdx").safeInt(-1),
            fromStep = lastSnap.child("fromStep").safeInt(-1),
            toStep = lastSnap.child("toStep").safeInt(-1),
            capturedSeat = lastSnap.child("capturedSeat").safeInt(-1),
            capturedTokenIdx = lastSnap.child("capturedTokenIdx").safeInt(-1),
            dice = lastSnap.child("dice").safeInt(0)
        )
        return LudoGameState(
            seq = snap.child("seq").safeLong(0L),
            turnSeat = snap.child("turnSeat").safeInt(0).coerceIn(0, 3),
            phase = LudoGamePhase.fromWire(snap.child("phase").safeNullableString()),
            diceValue = snap.child("diceValue").safeInt(0),
            consecutiveSixes = snap.child("consecutiveSixes").safeInt(0),
            turnStartedAt = snap.child("turnStartedAt").safeLong(0L),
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

    private fun parseStringIntMap(raw: Any?): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        if (raw is Map<*, *>) {
            raw.forEach { (k, v) ->
                val key = k?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val value = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: return@forEach
                out[key] = value.coerceAtLeast(0)
            }
        }
        return out
    }

    private fun parseSeatIntMap(raw: Any?): Map<Int, Int> {
        val out = LinkedHashMap<Int, Int>()
        when (raw) {
            is Map<*, *> -> raw.forEach { (k, v) ->
                val seat = k?.toString()?.toIntOrNull() ?: return@forEach
                val value = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: return@forEach
                out[seat] = value.coerceAtLeast(0)
            }
            is List<*> -> raw.forEachIndexed { idx, v ->
                val value = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: return@forEachIndexed
                if (value > 0) out[idx] = value
            }
        }
        return out
    }

    private fun parseChatMessage(snap: DataSnapshot): LudoChatMessage? {
        val id = snap.key ?: return null
        val text = snap.child("text").safeNullableString() ?: return null
        return LudoChatMessage(
            id = id,
            senderUid = snap.child("senderUid").safeString(),
            senderName = snap.child("senderName").safeString(),
            seat = snap.child("seat").safeInt(0),
            text = text,
            isQuickEmoji = snap.child("isQuickEmoji").safeBoolean(false),
            ts = snap.child("ts").safeLong(0L)
        )
    }

    private fun parseAdminOverrides(snap: DataSnapshot): LudoAdminOverrides {
        val nextDice = LinkedHashMap<Int, Int>()
        for (child in snap.child("nextDice").children) {
            val seat = child.key?.toIntOrNull() ?: continue
            val value = child.safeInt(0)
            if (value in 1..6) nextDice[seat] = value
        }
        val shielded = LinkedHashSet<Int>()
        for (child in snap.child("shieldedSeats").children) {
            val seat = child.key?.toIntOrNull() ?: continue
            if (child.safeBoolean(false)) shielded.add(seat)
        }
        return LudoAdminOverrides(nextDice = nextDice, shieldedSeats = shielded)
    }

    private fun DocumentSnapshot.toActivityLogEntry(): ActivityLogEntry {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        @Suppress("UNCHECKED_CAST")
        val deviceInfo = (runCatching { get("deviceInfo") }.getOrNull() as? Map<String, Any>).orEmpty()
        @Suppress("UNCHECKED_CAST")
        val detailsMap = (runCatching { get("details") }.getOrNull() as? Map<String, Any>)
            ?: (runCatching { get("payload") }.getOrNull() as? Map<String, Any>)
            ?: emptyMap()
        val rawTimestamp = runCatching { get("timestamp", behavior) }.getOrNull()
        val parsedTs = rawTimestamp as? Timestamp
        val numericTsMs = when (rawTimestamp) {
            is Number -> rawTimestamp.toLong()
            is Timestamp -> rawTimestamp.toDate().time
            else -> 0L
        }
        val clientMs = safeLong("clientTimeMs", 0L).takeIf { it > 0L } ?: numericTsMs
        val actionStr = safeString("action").ifBlank { safeString("eventType") }
        val uidStr = safeString("actorUid").ifBlank { safeString("uid", "anonymous") }.ifBlank { "anonymous" }
        val usernameStr = safeString("actorUsername").ifBlank { safeString("username") }
        return ActivityLogEntry(
            logId = safeString("logId", id).ifBlank { id },
            eventType = safeString("eventType").ifBlank { actionStr },
            category = safeString("category"),
            action = actionStr,
            uid = uidStr,
            username = usernameStr,
            targetUid = safeString("targetUid"),
            roomCode = safeString("roomCode"),
            summary = safeString("summary"),
            screen = safeString("screen"),
            sessionId = safeString("sessionId"),
            timestamp = parsedTs,
            clientTimeMs = clientMs,
            deviceInfo = deviceInfo,
            payload = detailsMap
        )
    }

    private fun DocumentSnapshot.toAdminUserProfile(): UserProfile {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawInterests = runCatching { get("interests") }.getOrNull() as? List<*>
        val interests = rawInterests?.mapNotNull { it as? String }.orEmpty()
        return UserProfile(
            id = id,
            uid = safeString("uid", id).ifBlank { id },
            username = safeString("username"),
            displayName = safeString("displayName"),
            email = safeString("email"),
            authEmail = safeString("authEmail"),
            contactEmail = safeString("contactEmail"),
            phoneNumber = safeString("phoneNumber"),
            dateOfBirth = safeString("dateOfBirth"),
            gender = safeString("gender"),
            accountSetupCompleted = safeBoolean("accountSetupCompleted"),
            photoURL = safeString("photoURL"),
            bio = safeString("bio"),
            statusMessage = safeString("statusMessage"),
            city = safeString("city"),
            interests = interests,
            theme = safeString("theme", "noir").ifBlank { "noir" },
            lastSeen = safeTimestamp("lastSeen", behavior),
            lastActiveAt = safeTimestamp("lastActiveAt", behavior),
            lastScreen = safeString("lastScreen"),
            createdAt = safeTimestamp("createdAt", behavior),
            updatedAt = safeTimestamp("updatedAt", behavior),
            totalChats = safeInt("totalChats"),
            totalChatsStarted = safeInt("totalChatsStarted"),
            totalLogins = safeInt("totalLogins"),
            totalMessagesSent = safeInt("totalMessagesSent"),
            totalMediaUploaded = safeInt("totalMediaUploaded"),
            ludoMatchesPlayed = safeInt("ludoMatchesPlayed"),
            ludoWins = safeInt("ludoWins"),
            role = safeString("role"),
            isAdmin = safeBoolean("isAdmin"),
            isSuperAdmin = safeBoolean("isSuperAdmin"),
            hiddenFromWorld = safeBoolean("hiddenFromWorld"),
            hasPasswordLinked = safeBoolean("hasPasswordLinked")
        )
    }

    private fun DocumentSnapshot.toPrivateDetails(): UserPrivateDetails {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        return UserPrivateDetails(
            username = safeString("username"),
            phoneNumber = safeString("phoneNumber"),
            gmail = safeString("gmail"),
            emailVerified = safeBoolean("emailVerified"),
            dateOfBirth = safeString("dateOfBirth"),
            gender = safeString("gender"),
            city = safeString("city"),
            deviceManufacturer = safeString("deviceManufacturer"),
            deviceModel = safeString("deviceModel"),
            deviceBrand = safeString("deviceBrand"),
            androidVersion = safeString("androidVersion"),
            sdkInt = safeInt("sdkInt"),
            locale = safeString("locale"),
            timeZone = safeString("timeZone"),
            appVersion = safeString("appVersion"),
            loginCount = safeInt("loginCount"),
            lastLoginAt = safeTimestamp("lastLoginAt", behavior),
            accountCreatedAt = safeTimestamp("accountCreatedAt", behavior),
            updatedAt = safeTimestamp("updatedAt", behavior)
        )
    }

    private fun DocumentSnapshot.toSessionLog(): UserSessionLog {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        return UserSessionLog(
            id = id,
            loggedInAt = safeTimestamp("loggedInAt", behavior),
            deviceModel = safeString("deviceModel"),
            androidVersion = safeString("androidVersion"),
            timeZone = safeString("timeZone"),
            locale = safeString("locale"),
            loginMethod = safeString("loginMethod", "userid").ifBlank { "userid" }
        )
    }

    private fun DocumentSnapshot.toAdminChatRoom(): ChatRoom {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawIds = runCatching { get("participantIds") }.getOrNull() as? List<*>
        val participantIds = rawIds?.mapNotNull { it as? String }.orEmpty()

        val rawInfo = runCatching { get("participantInfo") }.getOrNull() as? Map<*, *>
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

        val rawLastRead = runCatching { get("lastReadAt") }.getOrNull() as? Map<*, *>
        val lastReadAt = buildMap {
            rawLastRead?.forEach { (k, v) ->
                val uidKey = k as? String ?: return@forEach
                val ts = v as? Timestamp ?: return@forEach
                put(uidKey, ts)
            }
        }

        val rawUnread = runCatching { get("unreadCount") }.getOrNull() as? Map<*, *>
        val unreadCount = buildMap {
            rawUnread?.forEach { (k, v) ->
                val uidKey = k as? String ?: return@forEach
                val count = (v as? Number)?.toInt() ?: return@forEach
                put(uidKey, count)
            }
        }

        val deliveryCursors = safeLongMap("deliveryCursors")
        val readCursors = safeLongMap("readCursors")
        val serverLastMessageTsMs = safeTimestamp(
            "lastMessageAt",
            DocumentSnapshot.ServerTimestampBehavior.NONE
        )?.toDate()?.time ?: 0L

        return ChatRoom(
            id = id,
            isGroup = safeBoolean("isGroup"),
            groupName = safeNullableString("groupName"),
            participantIds = participantIds,
            participantInfo = participantInfo,
            lastMessageText = safeString("lastMessageText"),
            lastMessageSenderId = safeString("lastMessageSenderId"),
            lastMessageAt = safeTimestamp("lastMessageAt", behavior),
            createdAt = safeTimestamp("createdAt", behavior),
            pinnedMessageId = safeNullableString("pinnedMessageId"),
            pinnedMessageText = safeNullableString("pinnedMessageText"),
            lastReadAt = lastReadAt,
            unreadCount = unreadCount,
            deliveryCursors = deliveryCursors,
            readCursors = readCursors,
            lastMessageTimestampMs = serverLastMessageTsMs
        )
    }

    private fun DocumentSnapshot.toAdminChatMessage(): ChatMessage {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawReply = runCatching { get("replyTo") }.getOrNull() as? Map<*, *>
        val replyPreview = rawReply?.let { map ->
            val msgId = map["messageId"] as? String ?: ""
            val senderName = map["senderName"] as? String ?: ""
            val snippet = map["textSnippet"] as? String ?: ""
            if (msgId.isNotBlank()) ReplyPreview(msgId, senderName, snippet) else null
        }

        val rawPoll = runCatching { get("poll") }.getOrNull() as? Map<*, *>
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

        val mediaUrls = (runCatching { get("mediaUrls") }.getOrNull() as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()
        val rawReactions = runCatching { get("reactions") }.getOrNull() as? Map<*, *>
        val reactions = buildMap {
            rawReactions?.forEach { (k, v) ->
                val emoji = k as? String ?: return@forEach
                val voters = (v as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                if (voters.isNotEmpty()) put(emoji, voters)
            }
        }

        val exactServerTsMs = safeTimestamp(
            "createdAt",
            DocumentSnapshot.ServerTimestampBehavior.NONE
        )?.toDate()?.time ?: 0L

        return ChatMessage(
            id = id,
            senderId = safeString("senderId"),
            senderName = safeString("senderName"),
            type = safeString("type", MessageType.TEXT.wireValue).ifBlank { MessageType.TEXT.wireValue },
            text = safeString("text"),
            mediaUrl = safeNullableString("mediaUrl"),
            mediaUrls = mediaUrls,
            thumbnailUrl = safeNullableString("thumbnailUrl"),
            fileName = safeNullableString("fileName"),
            fileSize = safeNullableLong("fileSize"),
            durationSec = safeNullableLong("durationSec"),
            poll = pollData,
            reactions = reactions,
            edited = safeBoolean("edited"),
            createdAt = safeTimestamp("createdAt", behavior),
            replyTo = replyPreview,
            deleted = safeBoolean("deleted"),
            isPendingLocal = false,
            serverTimestampMs = exactServerTsMs
        )
    }

    private fun DataSnapshot.safeString(default: String = ""): String =
        when (val raw = value) {
            is String -> raw
            is Number -> raw.toString()
            else -> default
        }

    private fun DataSnapshot.safeNullableString(): String? =
        when (val raw = value) {
            is String -> raw
            else -> null
        }

    private fun DataSnapshot.safeInt(default: Int = 0): Int =
        when (val raw = value) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull() ?: default
            else -> default
        }

    private fun DataSnapshot.safeLong(default: Long = 0L): Long =
        when (val raw = value) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull() ?: default
            else -> default
        }

    private fun DataSnapshot.safeBoolean(default: Boolean = false): Boolean =
        when (val raw = value) {
            is Boolean -> raw
            is String -> raw.equals("true", ignoreCase = true)
            is Number -> raw.toInt() != 0
            else -> default
        }

    private fun DocumentSnapshot.safeString(field: String, default: String = ""): String =
        when (val raw = runCatching { get(field) }.getOrNull()) {
            is String -> raw
            else -> default
        }

    private fun DocumentSnapshot.safeNullableString(field: String): String? =
        runCatching { get(field) as? String }.getOrNull()

    private fun DocumentSnapshot.safeBoolean(field: String, default: Boolean = false): Boolean =
        when (val raw = runCatching { get(field) }.getOrNull()) {
            is Boolean -> raw
            is String -> raw.equals("true", ignoreCase = true)
            is Number -> raw.toInt() != 0
            else -> default
        }

    private fun DocumentSnapshot.safeInt(field: String, default: Int = 0): Int =
        when (val raw = runCatching { get(field) }.getOrNull()) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull() ?: default
            else -> default
        }

    private fun DocumentSnapshot.safeLong(field: String, default: Long = 0L): Long =
        when (val raw = runCatching { get(field) }.getOrNull()) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull() ?: default
            else -> default
        }

    private fun DocumentSnapshot.safeNullableLong(field: String): Long? =
        when (val raw = runCatching { get(field) }.getOrNull()) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull()
            else -> null
        }

    private fun DocumentSnapshot.safeTimestamp(
        field: String,
        behavior: DocumentSnapshot.ServerTimestampBehavior
    ): Timestamp? = runCatching { getTimestamp(field, behavior) }.getOrNull()

    private fun DocumentSnapshot.safeLongMap(field: String): Map<String, Long> {
        val raw = runCatching { get(field) as? Map<*, *> }.getOrNull() ?: return emptyMap()
        return buildMap {
            raw.forEach { (k, v) ->
                val key = k as? String ?: return@forEach
                val value = when (v) {
                    is Number -> v.toLong()
                    is Timestamp -> v.toDate().time
                    is String -> v.toLongOrNull()
                    else -> null
                } ?: return@forEach
                put(key, value)
            }
        }
    }

    companion object {
        private const val TAG = "AdminInspectorRepo"
    }
}
