package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class UserPresenceInfo(
    val isOnline: Boolean = false,
    val lastChangedMs: Long = 0L
)

@Immutable
data class TypingMemberInfo(
    val uid: String,
    val name: String,
    val updatedAtMs: Long = 0L
)

data class MessageWindowSnapshot(
    val messages: List<ChatMessage>,
    val oldestSnapshot: DocumentSnapshot?,
    val mightHaveMore: Boolean,
    val fromCache: Boolean = false
)

data class OlderMessagesPage(
    val messages: List<ChatMessage>,
    val oldestSnapshot: DocumentSnapshot?,
    val hasMore: Boolean
)

data class WorldUsersPage(
    val users: List<UserProfile>,
    val lastVisible: DocumentSnapshot?,
    val hasMore: Boolean
)

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseProvider.getAuth().getOrThrow()
) {
    constructor(context: Context) : this(
        createConfiguredFirestore(context),
        FirebaseProvider.getAuth(context.applicationContext).getOrThrow()
    )

    companion object {
        private const val TAG = "ChatRepository"
        private val backgroundIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var cachedDeletedUserIds: Set<String>? = null

        @Volatile
        private var cachedDeletedUserIdsAtMs: Long = 0L

        fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            return FirebaseProvider.getFirestore(context.applicationContext).getOrThrow()
        }
    }

    val firestoreDb: FirebaseFirestore
        get() = db

    suspend fun fetchUserProfileByUid(uid: String): UserProfile? {
        val clean = uid.trim()
        if (clean.isBlank()) return null
        return runCatching {
            val snap = db.collection("users").document(clean).get().await()
            if (snap.exists()) snap.toUserProfile() else null
        }.getOrNull()
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
    }

    suspend fun upsertUserOnLogin(firebaseUser: FirebaseUser): Result<UserProfile> {
        val uid = firebaseUser.uid
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Signed-in user mismatch during profile upsert." }

            val rawEmail = firebaseUser.email?.trim()?.lowercase(Locale.US).orEmpty()
            val derivedUsername = rawEmail.substringBefore("@")
                .let { AuthIdentityHelper.normalizeUserId(it) }
                .takeIf { ChatSchemaConstants.USERNAME_REGEX.matches(it) }
                .orEmpty()
            val fallbackName = firebaseUser.displayName
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: derivedUsername.ifBlank { "Morgan User" }
            val safeName = fallbackName.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
            val safePhoto = firebaseUser.photoUrl?.toString()?.take(1000).orEmpty()

            val docRef = db.collection("users").document(uid)
            val existing = runCatching { docRef.get().await() }.getOrNull()

            if (existing == null || !existing.exists()) {
                val createPayload = mapOf(
                    "uid" to uid,
                    "username" to derivedUsername,
                    "displayName" to safeName,
                    "photoURL" to safePhoto,
                    "bio" to "",
                    "statusMessage" to "",
                    "city" to "",
                    "interests" to emptyList<String>(),
                    "searchKeywords" to ChatSchemaConstants.buildSearchKeywords(
                        username = derivedUsername,
                        displayName = safeName
                    ),
                    "theme" to "noir",
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "totalChats" to 0,
                    "totalMessagesSent" to 0,
                    "totalMediaUploaded" to 0
                )
                docRef.set(createPayload, SetOptions.merge()).await()
                Result.success(
                    UserProfile(
                        id = uid,
                        uid = uid,
                        username = derivedUsername,
                        displayName = safeName,
                        email = rawEmail,
                        photoURL = safePhoto,
                        bio = "",
                        lastSeen = Timestamp.now()
                    )
                )
            } else {
                val existingProfile = existing.toUserProfile()
                val updatePayload = mutableMapOf<String, Any>(
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp()
                )
                if (existingProfile.displayName.isBlank()) {
                    updatePayload["displayName"] = safeName
                }
                if (existingProfile.username.isBlank() && derivedUsername.isNotBlank()) {
                    updatePayload["username"] = derivedUsername
                }
                docRef.set(updatePayload, SetOptions.merge()).await()
                Result.success(existingProfile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots(MetadataChanges.INCLUDE)
                .filter { snapshot -> snapshot.exists() || !snapshot.metadata.isFromCache }
                .map { snapshot ->
                    if (snapshot.exists()) snapshot.toUserProfile() else null
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observePrivateDetails(uid: String): Flow<UserPrivateDetails?> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid/private/details"
        emitAll(
            db.collection("users").document(uid)
                .collection("private").document("details")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) snapshot.toPrivateDetails() else null
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeRecentSessions(uid: String, limit: Long = 5L): Flow<List<UserSessionLog>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid/sessions"
        emitAll(
            db.collection("users").document(uid)
                .collection("sessions")
                .orderBy("loggedInAt", Query.Direction.DESCENDING)
                .limit(limit)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.map { it.toUserSessionLog() }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveFullProfileAndDetails(
        uid: String,
        username: String,
        displayName: String,
        bio: String,
        statusMessage: String,
        photoUrl: String,
        interests: List<String>,
        phoneNumber: String,
        gmail: String,
        dateOfBirth: String,
        gender: String,
        city: String,
        currentEmailVerified: Boolean,
        previousGmail: String,
        activeChatIds: List<String>
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Refusing cross-user profile update." }
            val trimmedName = displayName.trim()
            val trimmedBio = bio.trim()
            val trimmedStatus = statusMessage.trim().take(ChatSchemaConstants.MAX_STATUS_MESSAGE_LENGTH)
            val trimmedPhone = phoneNumber.trim().take(30)
            val normalizedGmail = gmail.trim().lowercase(Locale.US).take(254)
            val trimmedDob = dateOfBirth.trim().take(20)
            val trimmedGender = gender.trim().take(40)
            val trimmedCity = city.trim().take(80)
            val trimmedPhoto = photoUrl.trim().take(1000)

            require(trimmedName.isNotEmpty() && trimmedName.length <= ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH) {
                "Display name must be between 1 and ${ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH} characters."
            }
            require(trimmedBio.length <= ChatSchemaConstants.MAX_BIO_LENGTH) {
                "Bio must be ${ChatSchemaConstants.MAX_BIO_LENGTH} characters or fewer."
            }
            if (normalizedGmail.isNotEmpty()) {
                require(normalizedGmail.contains("@") && normalizedGmail.length >= 3) {
                    "Enter a valid Gmail address or leave it blank."
                }
            }

            val cleanedInterests = interests
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { if (it.startsWith("#")) it.take(24) else "#${it.take(23)}" }
                .distinct()
                .take(12)

            val gmailChanged = normalizedGmail != previousGmail.trim().lowercase(Locale.US)
            val verifiedAfterSave = if (gmailChanged) false else currentEmailVerified
            val device = DeviceMetadataCollector.collect()

            val cleanUsernameForKeywords = ChatSchemaConstants.normalizeUsername(username)
            val searchKeywords = ChatSchemaConstants.buildSearchKeywords(
                username = cleanUsernameForKeywords,
                displayName = trimmedName,
                city = trimmedCity,
                interests = cleanedInterests
            )

            val userUpdates = mutableMapOf<String, Any>(
                "displayName" to trimmedName,
                "bio" to trimmedBio,
                "statusMessage" to trimmedStatus,
                "city" to trimmedCity,
                "photoURL" to trimmedPhoto,
                "interests" to cleanedInterests,
                "searchKeywords" to searchKeywords,
                "phoneNumber" to trimmedPhone,
                "phone" to trimmedPhone,
                "contactEmail" to normalizedGmail,
                "lastSeen" to FieldValue.serverTimestamp(),
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (ProfileCompletionValidator.isValidDisplayName(trimmedName) &&
                ProfileCompletionValidator.isValidUsername(cleanUsernameForKeywords)
            ) {
                userUpdates["profileCompleted"] = true
                userUpdates["accountSetupCompleted"] = true
            }

            val privatePayload = mutableMapOf<String, Any>(
                "phoneNumber" to trimmedPhone,
                "gmail" to normalizedGmail,
                "emailVerified" to verifiedAfterSave,
                "dateOfBirth" to trimmedDob,
                "gender" to trimmedGender,
                "city" to trimmedCity,
                "deviceManufacturer" to device.deviceManufacturer,
                "deviceModel" to device.deviceModel,
                "deviceBrand" to device.deviceBrand,
                "androidVersion" to device.androidVersion,
                "sdkInt" to device.sdkInt,
                "locale" to device.locale,
                "timeZone" to device.timeZone,
                "appVersion" to device.appVersion,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanUsername = ChatSchemaConstants.normalizeUsername(username)
            if (ChatSchemaConstants.USERNAME_REGEX.matches(cleanUsername)) {
                privatePayload["username"] = cleanUsername
            }

            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            val privateRef = userRef.collection("private").document("details")
            batch.update(userRef, userUpdates)
            batch.set(privateRef, privatePayload, SetOptions.merge())
            batch.commit().await()

            // Propagate display name / avatar to active chats as best-effort secondary writes
            // so a single stale or deleted chat doc can never roll back the user's profile save.
            val participantSummaryUpdate = mapOf(
                "participantInfo.$uid" to mapOf(
                    "displayName" to trimmedName,
                    "photoURL" to trimmedPhoto,
                    "username" to cleanUsername
                )
            )
            activeChatIds.distinct().take(25).forEach { chatId ->
                if (chatId.isNotBlank()) {
                    runCatching {
                        db.collection("chats").document(chatId)
                            .update(participantSummaryUpdate)
                            .await()
                    }.onFailure { err ->
                        Log.w(TAG, "Non-fatal participantInfo sync skipped for chat $chatId: ${err.message}")
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserAvatar(
        uid: String,
        displayName: String,
        username: String,
        photoUrl: String,
        activeChatIds: List<String>
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Refusing cross-user avatar update." }
            val safePhoto = photoUrl.trim().take(1000)
            val safeName = displayName.trim().ifBlank { "Morgan User" }.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
            val cleanUsername = ChatSchemaConstants.normalizeUsername(username)

            val userRef = db.collection("users").document(uid)
            userRef.update(
                mapOf(
                    "photoURL" to safePhoto,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastSeen" to FieldValue.serverTimestamp()
                )
            ).await()

            val participantSummaryUpdate = mapOf(
                "participantInfo.$uid" to mapOf(
                    "displayName" to safeName,
                    "photoURL" to safePhoto,
                    "username" to cleanUsername
                )
            )
            activeChatIds.distinct().take(25).forEach { chatId ->
                if (chatId.isNotBlank()) {
                    runCatching {
                        db.collection("chats").document(chatId)
                            .update(participantSummaryUpdate)
                            .await()
                    }.onFailure { err ->
                        Log.w(TAG, "Non-fatal avatar sync skipped for chat $chatId: ${err.message}")
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserTheme(uid: String, themeName: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Refusing cross-user theme update." }
            val normalized = ThemeMode.fromStored(themeName).name
            db.collection("users").document(uid)
                .update(mapOf("theme" to normalized))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markChatDelivered(
        chatId: String,
        uid: String,
        timestampMs: Long,
        markLastMessageDelivered: Boolean = false
    ): Result<Unit> {
        if (chatId.isBlank() || uid.isBlank() || timestampMs <= 0L) return Result.success(Unit)
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val updates = mutableMapOf<String, Any>(
                "deliveryCursors.$uid" to timestampMs,
                "lastDeliveredAt.$uid" to FieldValue.serverTimestamp()
            )
            if (markLastMessageDelivered) {
                updates["lastMessageStatus"] = "delivered"
            }
            db.collection("chats").document(chatId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "markChatDelivered skipped for $chatId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun markChatRead(
        chatId: String,
        uid: String,
        timestampMs: Long = 0L,
        markLastMessageRead: Boolean = false
    ): Result<Unit> {
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val updates = mutableMapOf<String, Any>(
                "unreadCount.$uid" to 0,
                "lastReadAt.$uid" to FieldValue.serverTimestamp(),
                "lastDeliveredAt.$uid" to FieldValue.serverTimestamp()
            )
            if (timestampMs > 0L) {
                updates["deliveryCursors.$uid"] = timestampMs
                updates["readCursors.$uid"] = timestampMs
            }
            if (markLastMessageRead) {
                updates["lastMessageStatus"] = "read"
            }
            db.collection("chats").document(chatId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "markChatRead failed for $chatId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun findUserByExactUsername(rawUserId: String): Result<UserProfile?> {
        val normalized = ChatSchemaConstants.normalizeUsername(rawUserId)
        val path = "usernames/$normalized"
        return try {
            requireUserId()
            require(ChatSchemaConstants.USERNAME_REGEX.matches(normalized)) {
                "Enter a valid User ID (3–20 lowercase letters, numbers, or underscores)."
            }
            val usernameDoc = db.collection("usernames").document(normalized).get().await()
            if (!usernameDoc.exists()) {
                return Result.success(null)
            }
            val targetUid = usernameDoc.getString("uid")?.takeIf { it.isNotBlank() }
                ?: return Result.success(null)
            val userSnap = db.collection("users").document(targetUid).get().await()
            if (!userSnap.exists()) {
                return Result.success(null)
            }
            Result.success(userSnap.toUserProfile())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun updateWorldVisibility(uid: String, visible: Boolean): Result<Unit> {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return Result.failure(IllegalArgumentException("User ID is required."))
        val path = "users/$cleanUid"
        return try {
            requireUserId()
            db.collection("users")
                .document(cleanUid)
                .set(
                    mapOf(
                        "showInWorld" to visible,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Paginated global user directory query for the "Connect with the World" tab.
     * Ordered newest-first by `createdAt` DESC with graceful fallback if legacy docs lack `createdAt`.
     */
    suspend fun fetchWorldUsersPage(
        pageSize: Long = 30L,
        startAfter: DocumentSnapshot? = null
    ): Result<WorldUsersPage> {
        val path = "users"
        return try {
            val meUid = requireUserId()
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

            val deletedUids = fetchDeletedUserIds()
            val primaryDocs = primarySnap.getOrNull()?.documents
            if (primaryDocs != null && (primaryDocs.isNotEmpty() || startAfter != null)) {
                val users = primaryDocs.mapNotNull { doc -> runCatching { doc.toUserProfile() }.getOrNull() }
                    .filter {
                        it.uid.isNotBlank() &&
                            it.uid != ChatSchemaConstants.DEMO_ARIA_UID &&
                            !it.hiddenFromWorld &&
                            (it.showInWorld || it.uid == meUid) &&
                            it.uid !in deletedUids
                    }
                return Result.success(
                    WorldUsersPage(
                        users = users,
                        lastVisible = primaryDocs.lastOrNull(),
                        hasMore = primaryDocs.size >= pageSize.toInt()
                    )
                )
            }

            // First-page fallback for legacy user documents lacking `createdAt`
            val fallbackSnap = runCatching {
                db.collection("users")
                    .orderBy("lastSeen", Query.Direction.DESCENDING)
                    .limit(pageSize)
                    .get()
                    .await()
            }.getOrNull()?.takeIf { it.documents.isNotEmpty() }
                ?: db.collection("users").limit(pageSize).get().await()

            val fallbackDocs = fallbackSnap.documents
            val users = fallbackDocs.mapNotNull { doc -> runCatching { doc.toUserProfile() }.getOrNull() }
                .filter {
                    it.uid.isNotBlank() &&
                        it.uid != ChatSchemaConstants.DEMO_ARIA_UID &&
                        !it.hiddenFromWorld &&
                        (it.showInWorld || it.uid == meUid) &&
                        it.uid !in deletedUids
                }
            Result.success(
                WorldUsersPage(
                    users = users,
                    lastVisible = null,
                    hasMore = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchTotalUsersCount(): Result<Long> {
        val path = "users"
        return try {
            requireUserId()
            val aggregate = db.collection("users")
                .count()
                .get(AggregateSource.SERVER)
                .await()
            Result.success(aggregate.count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Total user count fallback: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Firestore prefix search on lowercase `username` for instant global directory lookup.
     */
    suspend fun searchUsersByPrefix(rawQuery: String, limit: Long = 30L): Result<List<UserProfile>> {
        val cleaned = ChatSchemaConstants.normalizeUsername(rawQuery)
        if (cleaned.isEmpty()) return Result.success(emptyList())
        val path = "users"
        return try {
            val meUid = requireUserId()
            val endBound = "$cleaned\uf8ff"
            val snapshot = db.collection("users")
                .orderBy("username")
                .startAt(cleaned)
                .endAt(endBound)
                .limit(limit)
                .get()
                .await()
            val deletedUids = fetchDeletedUserIds()
            val results = snapshot.documents
                .mapNotNull { doc -> runCatching { doc.toUserProfile() }.getOrNull() }
                .filter {
                    it.uid.isNotBlank() &&
                        it.uid != ChatSchemaConstants.DEMO_ARIA_UID &&
                        !it.hiddenFromWorld &&
                        (it.showInWorld || it.uid == meUid) &&
                        it.uid !in deletedUids
                }
            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    private var presenceConnectedRef: DatabaseReference? = null
    private var presenceConnectedListener: ValueEventListener? = null
    private var presenceActiveUid: String? = null

    private fun buildOnlinePresencePayload(): Map<String, Any> = mapOf(
        "online" to true,
        "state" to "online",
        "lastChanged" to ServerValue.TIMESTAMP,
        "lastSeen" to ServerValue.TIMESTAMP
    )

    private fun buildOfflinePresencePayload(): Map<String, Any> = mapOf(
        "online" to false,
        "state" to "offline",
        "lastChanged" to ServerValue.TIMESTAMP,
        "lastSeen" to ServerValue.TIMESTAMP
    )

    /**
     * Marks the active user online in Realtime Database `status/{uid}` with `onDisconnect` offline cleanup
     * and attaches a `.info/connected` observer so network reconnects immediately restore online status.
     */
    fun startUserPresence(uid: String) {
        if (uid.isBlank()) return
        runCatching {
            FirebaseProvider.wakeRealtimeDatabase()
            val rtdb = FirebaseProvider.getRealtimeDatabase().getOrNull() ?: return
            val statusRef = rtdb.getReference("status").child(uid)
            val onlinePayload = buildOnlinePresencePayload()
            val offlinePayload = buildOfflinePresencePayload()

            if (presenceActiveUid != uid || presenceConnectedListener == null) {
                presenceConnectedListener?.let { prev ->
                    runCatching { presenceConnectedRef?.removeEventListener(prev) }
                }
                val connectedRef = rtdb.getReference(".info/connected")
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val isConnected = snapshot.getValue(Boolean::class.java) == true
                        if (isConnected) {
                            statusRef.onDisconnect().setValue(buildOfflinePresencePayload())
                            statusRef.setValue(buildOnlinePresencePayload())
                        }
                    }

                    override fun onCancelled(error: DatabaseError) = Unit
                }
                presenceActiveUid = uid
                presenceConnectedRef = connectedRef
                presenceConnectedListener = listener
                connectedRef.addValueEventListener(listener)
            }

            statusRef.onDisconnect().setValue(offlinePayload)
            statusRef.setValue(onlinePayload)
        }.onFailure { err ->
            Log.w(TAG, "RTDB presence setup skipped: ${err.message}")
        }
    }

    /**
     * Immediately refreshes `status/{uid}` with `state = "online"` and `lastSeen = ServerValue.TIMESTAMP`
     * whenever the user resumes the app, opens a chat, or sends a message.
     */
    fun touchUserPresence(uid: String) {
        if (uid.isBlank()) return
        runCatching {
            FirebaseProvider.wakeRealtimeDatabase()
            val rtdb = FirebaseProvider.getRealtimeDatabase().getOrNull() ?: return
            val statusRef = rtdb.getReference("status").child(uid)
            statusRef.onDisconnect().setValue(buildOfflinePresencePayload())
            statusRef.setValue(buildOnlinePresencePayload())
        }.onFailure { err ->
            Log.w(TAG, "RTDB presence touch skipped: ${err.message}")
        }
    }

    /**
     * Non-blocking offline presence update when the app moves to background (`ON_STOP`).
     */
    fun markUserBackgroundOffline(uid: String) {
        if (uid.isBlank()) return
        runCatching {
            val rtdb = FirebaseProvider.getRealtimeDatabase().getOrNull() ?: return
            val statusRef = rtdb.getReference("status").child(uid)
            statusRef.setValue(buildOfflinePresencePayload())
        }.onFailure { err ->
            Log.w(TAG, "RTDB background offline update skipped: ${err.message}")
        }
    }

    /**
     * Marks the active user offline in RTDB `status/{uid}` before Firebase Auth sign-out revokes write access.
     */
    suspend fun stopUserPresence(uid: String) {
        if (uid.isBlank()) return
        presenceConnectedListener?.let { prev ->
            runCatching { presenceConnectedRef?.removeEventListener(prev) }
        }
        presenceConnectedListener = null
        presenceConnectedRef = null
        presenceActiveUid = null
        withTimeoutOrNull(1_500L) {
            runCatching {
                val rtdb = FirebaseProvider.getRealtimeDatabase().getOrNull() ?: return@runCatching
                val statusRef = rtdb.getReference("status").child(uid)
                val offlinePayload = buildOfflinePresencePayload()
                runCatching { statusRef.onDisconnect().cancel().await() }
                statusRef.setValue(offlinePayload).await()
            }.onFailure { err ->
                Log.w(TAG, "RTDB offline presence update skipped: ${err.message}")
            }
        }
    }

    /**
     * Observes Realtime Database `status` node and emits the live set of currently online UIDs.
     */
    fun observeOnlineUserIds(): Flow<Set<String>> = callbackFlow {
        val rtdb = FirebaseProvider.getRealtimeDatabase().getOrNull()
        if (rtdb == null) {
            trySend(emptySet())
            close()
            return@callbackFlow
        }
        val statusRef = rtdb.getReference("status")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val online = HashSet<String>()
                for (child in snapshot.children) {
                    val uid = child.key ?: continue
                    val isOnline = child.child("online").getValue(Boolean::class.java) == true ||
                        child.child("state").getValue(String::class.java).equals("online", ignoreCase = true)
                    if (isOnline) online.add(uid)
                }
                trySend(online)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "RTDB presence listener cancelled: ${error.message}")
                trySend(emptySet())
            }
        }
        runCatching { statusRef.addValueEventListener(listener) }
            .onFailure { trySend(emptySet()) }
        awaitClose {
            runCatching { statusRef.removeEventListener(listener) }
        }
    }

    /**
     * Observes a single user's live presence (`online`/`state` + `lastChanged`/`lastSeen`) in RTDB `status/{uid}`.
     */
    fun observeUserPresence(uid: String): Flow<UserPresenceInfo> = callbackFlow {
        if (uid.isBlank() || uid == ChatSchemaConstants.DEMO_ARIA_UID) {
            trySend(UserPresenceInfo(isOnline = uid == ChatSchemaConstants.DEMO_ARIA_UID, lastChangedMs = 0L))
            close()
            return@callbackFlow
        }
        val rtdb = FirebaseProvider.getRealtimeDatabase().getOrNull()
        if (rtdb == null) {
            trySend(UserPresenceInfo())
            close()
            return@callbackFlow
        }
        val ref = rtdb.getReference("status").child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val online = snapshot.child("online").getValue(Boolean::class.java) == true ||
                    snapshot.child("state").getValue(String::class.java).equals("online", ignoreCase = true)
                val lastChanged = (snapshot.child("lastChanged").value as? Number)?.toLong() ?: 0L
                val lastSeen = (snapshot.child("lastSeen").value as? Number)?.toLong() ?: 0L
                trySend(UserPresenceInfo(isOnline = online, lastChangedMs = maxOf(lastChanged, lastSeen)))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(UserPresenceInfo())
            }
        }
        runCatching { ref.addValueEventListener(listener) }
            .onFailure { trySend(UserPresenceInfo()) }
        awaitClose {
            runCatching { ref.removeEventListener(listener) }
        }
    }

    /**
     * Publishes lightweight typing presence under RTDB `typing/{chatId}/{uid}` via `FirebaseProvider.rtdb()`
     * with automatic `onDisconnect().removeValue()` cleanup.
     */
    fun setTypingStatus(
        chatId: String,
        uid: String,
        displayName: String = "",
        isTyping: Boolean,
        keepInChat: Boolean = false
    ) {
        if (chatId.isBlank() || uid.isBlank()) return
        runCatching {
            val rtdb = FirebaseProvider.rtdb()
            val ref = rtdb.getReference("typing").child(chatId).child(uid)
            if (isTyping) {
                ref.onDisconnect().removeValue()
                ref.setValue(
                    mapOf(
                        "isTyping" to true,
                        "typing" to true,
                        "inChat" to true,
                        "name" to displayName.trim().ifBlank { "Someone" }.take(40),
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                ).addOnFailureListener { err ->
                    Log.w(TAG, "RTDB setTypingStatus failed for typing/$chatId/$uid: ${err.message}")
                }
            } else if (keepInChat) {
                ref.onDisconnect().removeValue()
                ref.setValue(
                    mapOf(
                        "isTyping" to false,
                        "typing" to false,
                        "inChat" to true,
                        "name" to displayName.trim().ifBlank { "Someone" }.take(40),
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                ).addOnFailureListener { err ->
                    Log.w(TAG, "RTDB keepInChat update failed for typing/$chatId/$uid: ${err.message}")
                }
            } else {
                ref.removeValue().addOnFailureListener { err ->
                    Log.w(TAG, "RTDB clearTypingStatus failed for typing/$chatId/$uid: ${err.message}")
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "RTDB unavailable in setTypingStatus: ${err.message}")
        }
    }

    /**
     * Publishes lightweight active "In chat" presence on the existing RTDB `typing/{chatId}/{uid}`
     * node so other members immediately see when someone has the conversation open.
     * Automatic `onDisconnect().removeValue()` ensures instant cleanup on drop or app kill.
     */
    fun setInChatStatus(
        chatId: String,
        uid: String,
        displayName: String = "",
        inChat: Boolean
    ) {
        if (chatId.isBlank() || uid.isBlank()) return
        runCatching {
            val rtdb = FirebaseProvider.rtdb()
            val ref = rtdb.getReference("typing").child(chatId).child(uid)
            if (inChat) {
                ref.onDisconnect().removeValue()
                ref.updateChildren(
                    mapOf(
                        "inChat" to true,
                        "name" to displayName.trim().ifBlank { "Someone" }.take(40),
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                ).addOnFailureListener { err ->
                    Log.w(TAG, "RTDB setInChatStatus failed for typing/$chatId/$uid: ${err.message}")
                }
            } else {
                ref.onDisconnect().cancel()
                ref.removeValue().addOnFailureListener { err ->
                    Log.w(TAG, "RTDB clearInChatStatus failed for typing/$chatId/$uid: ${err.message}")
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "RTDB unavailable in setInChatStatus: ${err.message}")
        }
    }

    private fun parseActiveInChatSnapshot(
        snapshot: DataSnapshot,
        currentUid: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<TypingMemberInfo> {
        val active = mutableListOf<TypingMemberInfo>()
        for (child in snapshot.children) {
            val uid = child.key ?: continue
            if (uid == currentUid) continue
            val value = child.value as? Map<*, *> ?: continue
            val isInChat = (value["inChat"] == true) ||
                (value["isTyping"] == true) ||
                (value["typing"] == true)
            if (!isInChat) continue
            val name = (value["name"] as? String)?.trim().orEmpty()
            val updatedAt = (value["updatedAt"] as? Number)?.toLong() ?: 0L
            // Generous 2-minute TTL for stale orphan entries; onDisconnect clears instantly otherwise
            if (updatedAt > 0L && nowMs - updatedAt > IN_CHAT_STALE_WINDOW_MS) continue
            active.add(TypingMemberInfo(uid = uid, name = name, updatedAtMs = updatedAt))
        }
        return active
    }

    private fun parseActiveTypingSnapshot(
        snapshot: DataSnapshot,
        currentUid: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<TypingMemberInfo> {
        val active = mutableListOf<TypingMemberInfo>()
        for (child in snapshot.children) {
            val uid = child.key ?: continue
            if (uid == currentUid) continue
            val value = child.value ?: continue
            val isTypingFlag: Boolean
            val name: String
            val updatedAt: Long
            when (value) {
                is Map<*, *> -> {
                    isTypingFlag = (value["isTyping"] == true) || (value["typing"] == true)
                    name = (value["name"] as? String)?.trim().orEmpty()
                    updatedAt = (value["updatedAt"] as? Number)?.toLong() ?: 0L
                }
                is Boolean -> {
                    isTypingFlag = value
                    name = ""
                    updatedAt = 0L
                }
                is Number -> {
                    // Backward compatibility with legacy timestamp-only entries
                    isTypingFlag = true
                    name = ""
                    updatedAt = value.toLong()
                }
                else -> continue
            }
            if (!isTypingFlag) continue
            // Clock-skew safe: only ignore obviously orphaned entries older than 45s
            if (updatedAt > 0L && nowMs - updatedAt > TYPING_STALE_WINDOW_MS) continue
            active.add(TypingMemberInfo(uid = uid, name = name, updatedAtMs = updatedAt))
        }
        return active
    }

    /**
     * Observes typing members in RTDB `typing/{chatId}` (excluding `currentUid`) via `FirebaseProvider.rtdb()`,
     * using a clock-skew-safe 45-second orphan cutoff.
     */
    fun observeTypingMembers(chatId: String, currentUid: String): Flow<List<TypingMemberInfo>> = callbackFlow {
        if (chatId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val rtdb = runCatching { FirebaseProvider.rtdb() }.getOrNull()
        if (rtdb == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val ref = rtdb.getReference("typing").child(chatId)
        var expiryJob: Job? = null
        var latestRawEntries: List<TypingMemberInfo> = emptyList()

        fun emitFreshAndScheduleExpiry() {
            val now = System.currentTimeMillis()
            val fresh = latestRawEntries.filter { entry ->
                entry.updatedAtMs <= 0L || now - entry.updatedAtMs <= TYPING_STALE_WINDOW_MS
            }
            trySend(fresh)
            expiryJob?.cancel()
            val nextExpiryDelay = fresh
                .mapNotNull { entry ->
                    if (entry.updatedAtMs > 0L) {
                        (entry.updatedAtMs + TYPING_STALE_WINDOW_MS - now + 250L).coerceAtLeast(500L)
                    } else {
                        null
                    }
                }
                .minOrNull()
            if (nextExpiryDelay != null) {
                expiryJob = launch {
                    delay(nextExpiryDelay)
                    emitFreshAndScheduleExpiry()
                }
            }
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                latestRawEntries = parseActiveTypingSnapshot(snapshot, currentUid)
                emitFreshAndScheduleExpiry()
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "RTDB observeTypingMembers cancelled for $chatId: ${error.message}")
                latestRawEntries = emptyList()
                expiryJob?.cancel()
                trySend(emptyList())
            }
        }
        runCatching { ref.addValueEventListener(listener) }
            .onFailure { trySend(emptyList()) }
        awaitClose {
            expiryJob?.cancel()
            runCatching { ref.removeEventListener(listener) }
        }
    }

    /**
     * Observes members actively viewing [chatId] (excluding [currentUid]) via `typing/{chatId}`.
     */
    fun observeInChatMembers(chatId: String, currentUid: String): Flow<List<TypingMemberInfo>> = callbackFlow {
        if (chatId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val rtdb = runCatching { FirebaseProvider.rtdb() }.getOrNull()
        if (rtdb == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val ref = rtdb.getReference("typing").child(chatId)
        var expiryJob: Job? = null
        var latestRawEntries: List<TypingMemberInfo> = emptyList()

        fun emitFreshAndScheduleExpiry() {
            val now = System.currentTimeMillis()
            val fresh = latestRawEntries.filter { entry ->
                entry.updatedAtMs <= 0L || now - entry.updatedAtMs <= IN_CHAT_STALE_WINDOW_MS
            }
            trySend(fresh)
            expiryJob?.cancel()
            val nextExpiryDelay = fresh
                .mapNotNull { entry ->
                    if (entry.updatedAtMs > 0L) {
                        (entry.updatedAtMs + IN_CHAT_STALE_WINDOW_MS - now + 250L).coerceAtLeast(1_000L)
                    } else {
                        null
                    }
                }
                .minOrNull()
            if (nextExpiryDelay != null) {
                expiryJob = launch {
                    delay(nextExpiryDelay)
                    emitFreshAndScheduleExpiry()
                }
            }
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                latestRawEntries = parseActiveInChatSnapshot(snapshot, currentUid)
                emitFreshAndScheduleExpiry()
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "RTDB observeInChatMembers cancelled for $chatId: ${error.message}")
                latestRawEntries = emptyList()
                expiryJob?.cancel()
                trySend(emptyList())
            }
        }
        runCatching { ref.addValueEventListener(listener) }
            .onFailure { trySend(emptyList()) }
        awaitClose {
            expiryJob?.cancel()
            runCatching { ref.removeEventListener(listener) }
        }
    }

    /**
     * Observes RTDB `typing/{chatId}` across visible chats for the Home chats list preview.
     */
    fun observeTypingForChats(
        chatIds: List<String>,
        currentUid: String
    ): Flow<Map<String, List<TypingMemberInfo>>> = callbackFlow {
        val targetIds = chatIds.filter { it.isNotBlank() }.distinct().take(30)
        if (targetIds.isEmpty()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }
        val rtdb = runCatching { FirebaseProvider.rtdb() }.getOrNull()
        if (rtdb == null) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }

        val stateMap = LinkedHashMap<String, List<TypingMemberInfo>>()
        val listeners = mutableListOf<Pair<com.google.firebase.database.DatabaseReference, ValueEventListener>>()
        var expiryJob: Job? = null

        fun emitSnapshotAndScheduleExpiry() {
            val now = System.currentTimeMillis()
            val cleaned = LinkedHashMap<String, List<TypingMemberInfo>>()
            var earliestExpiryMs: Long? = null
            synchronized(stateMap) {
                stateMap.forEach { (cid, members) ->
                    val fresh = members.filter { m ->
                        m.updatedAtMs <= 0L || now - m.updatedAtMs <= TYPING_STALE_WINDOW_MS
                    }
                    if (fresh.isNotEmpty()) {
                        cleaned[cid] = fresh
                        fresh.forEach { m ->
                            if (m.updatedAtMs > 0L) {
                                val exp = m.updatedAtMs + TYPING_STALE_WINDOW_MS
                                if (earliestExpiryMs == null || exp < earliestExpiryMs!!) {
                                    earliestExpiryMs = exp
                                }
                            }
                        }
                    }
                }
            }
            trySend(cleaned)
            expiryJob?.cancel()
            val nextExp = earliestExpiryMs
            if (nextExp != null) {
                val waitMs = (nextExp - now + 250L).coerceAtLeast(500L)
                expiryJob = launch {
                    delay(waitMs)
                    emitSnapshotAndScheduleExpiry()
                }
            }
        }

        targetIds.forEach { chatId ->
            val ref = rtdb.getReference("typing").child(chatId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val active = parseActiveTypingSnapshot(snapshot, currentUid)
                    synchronized(stateMap) {
                        if (active.isEmpty()) stateMap.remove(chatId) else stateMap[chatId] = active
                    }
                    emitSnapshotAndScheduleExpiry()
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "RTDB observeTypingForChats cancelled for $chatId: ${error.message}")
                    synchronized(stateMap) { stateMap.remove(chatId) }
                    emitSnapshotAndScheduleExpiry()
                }
            }
            runCatching {
                ref.addValueEventListener(listener)
                listeners.add(ref to listener)
            }
        }

        awaitClose {
            expiryJob?.cancel()
            listeners.forEach { (ref, listener) ->
                runCatching { ref.removeEventListener(listener) }
            }
        }
    }

    private val TYPING_STALE_WINDOW_MS: Long
        get() = 45_000L

    private val IN_CHAT_STALE_WINDOW_MS: Long
        get() = 120_000L

    fun newMessageId(chatId: String): String {
        return db.collection("chats")
            .document(chatId)
            .collection("messages")
            .document()
            .id
    }

    suspend fun requestGmailVerification(
        username: String,
        gmail: String,
        reauthPassword: String? = null
    ): GmailVerifyOutcome = UserIdAuthService.requestGmailVerification(
        db = db,
        username = username,
        rawGmail = gmail,
        reauthPassword = reauthPassword
    )

    suspend fun checkGmailVerificationStatus(
        username: String,
        savedGmail: String
    ): GmailVerifyOutcome = UserIdAuthService.checkGmailVerificationStatus(
        db = db,
        username = username,
        savedGmail = savedGmail
    )

    suspend fun fetchDeletedUserIds(): Set<String> {
        val nowMs = System.currentTimeMillis()
        val cached = cachedDeletedUserIds
        if (cached != null && (nowMs - cachedDeletedUserIdsAtMs) < 10L * 60L * 1_000L) {
            return cached
        }
        return runCatching {
            db.collection("deletedAccounts")
                .limit(200L)
                .get()
                .await()
                .documents
                .map { it.id }
                .toSet()
                .also { ids ->
                    cachedDeletedUserIds = ids
                    cachedDeletedUserIdsAtMs = nowMs
                }
        }.getOrDefault(cached ?: emptySet())
    }

    fun observeDeletedUserIds(): Flow<Set<String>> = callbackFlow {
        val registration = db.collection("deletedAccounts")
            .limit(200L)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(cachedDeletedUserIds ?: emptySet())
                    return@addSnapshotListener
                }
                val ids = snapshot?.documents?.map { it.id }?.toSet().orEmpty()
                cachedDeletedUserIds = ids
                cachedDeletedUserIdsAtMs = System.currentTimeMillis()
                trySend(ids)
            }
        awaitClose { registration.remove() }
    }

    suspend fun saveAccountSetupDetails(
        uid: String,
        username: String,
        displayName: String,
        contactEmail: String,
        phoneNumber: String,
        dateOfBirth: String,
        gender: String,
        city: String,
        bio: String,
        photoURL: String = "",
        interests: List<String> = emptyList()
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            requireUserId()
            val activeFirebaseUser = auth.currentUser
            val activeAuthEmail = activeFirebaseUser?.email?.trim()?.lowercase(Locale.US).orEmpty()
            val cleanUsername = username.trim().lowercase(Locale.US).ifBlank {
                activeAuthEmail.substringBefore("@")
                    .let { AuthIdentityHelper.normalizeUserId(it) }
                    .takeIf { ChatSchemaConstants.USERNAME_REGEX.matches(it) }
                    .orEmpty()
            }
            val cleanDisplayName = displayName.trim().ifBlank { cleanUsername.ifBlank { "Morgan User" } }
                .take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
            val cleanEmail = contactEmail.trim().lowercase(Locale.US).take(120)
            val cleanPhone = phoneNumber.trim().take(30)
            val cleanDob = dateOfBirth.trim().take(24)
            val cleanGender = gender.trim().take(32)
            val cleanCity = city.trim().take(80)
            val cleanBio = bio.trim().take(ChatSchemaConstants.MAX_BIO_LENGTH)
            val completed = ProfileCompletionValidator.isValidDisplayName(cleanDisplayName) &&
                ProfileCompletionValidator.isValidUsername(cleanUsername)

            val keywords = ChatSchemaConstants.buildSearchKeywords(
                username = cleanUsername,
                displayName = cleanDisplayName,
                city = cleanCity,
                interests = interests
            )

            val userUpdates = mutableMapOf<String, Any>(
                "uid" to uid,
                "displayName" to cleanDisplayName,
                "contactEmail" to cleanEmail,
                "phoneNumber" to cleanPhone,
                "phone" to cleanPhone,
                "dateOfBirth" to cleanDob,
                "gender" to cleanGender,
                "city" to cleanCity,
                "bio" to cleanBio,
                "accountSetupCompleted" to completed,
                "profileCompleted" to completed,
                "searchKeywords" to keywords,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanUsername.isNotBlank()) {
                userUpdates["username"] = cleanUsername
            }
            if (activeAuthEmail.isNotBlank()) {
                userUpdates["authEmail"] = activeAuthEmail
                userUpdates["email"] = if (ProfileCompletionValidator.isValidEmail(cleanEmail)) cleanEmail else activeAuthEmail
            } else if (ProfileCompletionValidator.isValidEmail(cleanEmail)) {
                userUpdates["email"] = cleanEmail
            }
            db.collection("users").document(uid).set(userUpdates, SetOptions.merge()).await()

            runCatching {
                db.collection("users").document(uid)
                    .collection("private").document("details")
                    .set(
                        mapOf(
                            "username" to cleanUsername,
                            "gmail" to cleanEmail,
                            "phoneNumber" to cleanPhone,
                            "dateOfBirth" to cleanDob,
                            "gender" to cleanGender,
                            "city" to cleanCity,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
            }

            // Keep participantInfo displayName fresh in existing chats
            runCatching {
                val userChats = db.collection("chats")
                    .whereArrayContains("participantIds", uid)
                    .get()
                    .await()
                if (!userChats.isEmpty) {
                    val batch = db.batch()
                    val summary = mapOf(
                        "displayName" to cleanDisplayName,
                        "photoURL" to photoURL,
                        "username" to cleanUsername.ifBlank { username.trim() }
                    )
                    userChats.documents.forEach { chatDoc ->
                        batch.update(chatDoc.reference, "participantInfo.$uid", summary)
                    }
                    batch.commit().await()
                }
            }

            ActivityLogger.log(
                eventType = ActivityLogEvent.PROFILE_UPDATED,
                screen = "Profile",
                payload = mapOf(
                    "accountSetupCompleted" to completed,
                    "hasEmail" to cleanEmail.isNotBlank(),
                    "hasPhone" to cleanPhone.isNotBlank(),
                    "hasDob" to cleanDob.isNotBlank()
                ),
                uidOverride = uid,
                usernameOverride = username,
                dbOverride = db
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Mandatory Complete Profile Gate write (format validation ONLY — zero OTP, zero verification emails).
     * Saves displayName, username (reserving `usernames/{handle}` if changed/new), contactEmail/email,
     * `+91XXXXXXXXXX` phone/phoneNumber, and `profileCompleted = true` directly to `users/{uid}` and
     * `users/{uid}/private/details`.
     */
    suspend fun saveMandatoryProfileGate(
        uid: String,
        displayName: String,
        username: String,
        previousUsername: String,
        email: String = "",
        tenDigitPhone: String = "",
        bio: String = "",
        city: String = "",
        photoUrl: String = "",
        latitude: Double? = null,
        longitude: Double? = null,
        locationUpdatedAt: Long? = null
    ): Result<UserProfile> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Refusing cross-user profile update." }

            val cleanName = displayName.trim().take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH)
            val cleanUsername = ProfileCompletionValidator.normalizeUsername(username)
            val cleanPrevUsername = ProfileCompletionValidator.normalizeUsername(previousUsername)
            val cleanEmail = email.trim().lowercase(Locale.US).take(254)
            val cleanDigits = ProfileCompletionValidator.extractTenDigits(tenDigitPhone)
            val formattedPhone = if (cleanDigits.isBlank()) "" else ProfileCompletionValidator.formatIndianPhone(cleanDigits)
            val cleanBio = bio.trim().take(ChatSchemaConstants.MAX_BIO_LENGTH)
            val cleanCity = city.trim().take(80)

            require(ProfileCompletionValidator.isValidDisplayName(cleanName)) {
                "Display name must be at least 2 characters."
            }
            require(ProfileCompletionValidator.isValidUsername(cleanUsername)) {
                "Username must be 3–24 characters using lowercase letters, numbers, or underscores."
            }
            if (cleanEmail.isNotBlank()) {
                require(ProfileCompletionValidator.isValidEmail(cleanEmail)) {
                    "Enter a valid email address or leave it blank."
                }
            }
            if (tenDigitPhone.trim().isNotEmpty()) {
                require(ProfileCompletionValidator.isValidTenDigitNumber(cleanDigits)) {
                    "Enter a valid 10-digit mobile number or leave it blank."
                }
            }

            // Read current Firestore user doc so we know the user's true existing username & admin status
            // even if local ViewModel state wasn't hydrated yet.
            val userRef = db.collection("users").document(uid)
            val existingUserSnap = runCatching { userRef.get().await() }.getOrNull()
            val firestoreOwnUsername = ProfileCompletionValidator.normalizeUsername(
                existingUserSnap?.getString("username").orEmpty()
            )
            val existingOwnUsername = cleanPrevUsername.ifBlank { firestoreOwnUsername }
            val isKeepingOwnUsername = existingOwnUsername.isNotBlank() && cleanUsername == existingOwnUsername
            val isCallerSuperAdmin = uid == com.example.admin.SuperAdminIdentity.SUPER_ADMIN_UID

            val usernameRef = db.collection("usernames").document(cleanUsername)
            val existingHandle = runCatching { usernameRef.get().await() }.getOrNull()

            // 1. Self-Match Exclusion:
            // Skip uniqueness check completely when the user is keeping their own existing username.
            if (!isKeepingOwnUsername) {
                // 1a. Check `usernames/{cleanUsername}` — taken ONLY if owned by a DIFFERENT active uid
                if (existingHandle != null && existingHandle.exists()) {
                    val ownerUid = existingHandle.getString("uid")?.trim().orEmpty()
                    if (ownerUid.isNotBlank() && ownerUid != uid) {
                        val deletedOwner = runCatching {
                            db.collection("deletedAccounts").document(ownerUid).get().await().exists()
                        }.getOrDefault(false)
                        if (!deletedOwner) {
                            return Result.failure(
                                IllegalArgumentException("Username @$cleanUsername is already taken. Try another one.")
                            )
                        }
                    }
                }

                // 1b. Check `users.whereEqualTo("username", cleanUsername)` — taken ONLY if any doc has id != currentUid
                val matchingUsers = runCatching {
                    db.collection("users")
                        .whereEqualTo("username", cleanUsername)
                        .limit(5)
                        .get()
                        .await()
                }.getOrNull()
                val otherOwnerDoc = matchingUsers?.documents?.firstOrNull { it.id != uid }
                if (otherOwnerDoc != null) {
                    val deletedOwner = runCatching {
                        db.collection("deletedAccounts").document(otherOwnerDoc.id).get().await().exists()
                    }.getOrDefault(false)
                    if (!deletedOwner) {
                        return Result.failure(
                            IllegalArgumentException("Username @$cleanUsername is already taken. Try another one.")
                        )
                    }
                }
            }

            val keywords = ChatSchemaConstants.buildSearchKeywords(
                username = cleanUsername,
                displayName = cleanName,
                city = cleanCity,
                interests = emptyList()
            )
            val device = DeviceMetadataCollector.collect()
            val activeAuthEmail = auth.currentUser?.email?.trim()?.lowercase(Locale.US).orEmpty()

            // 2. Safe Merge Update: preserves isAdmin, isSuperAdmin, role, photoURL, followersCount,
            //    followingCount, ludoStats, chessStats, etc. via SetOptions.merge()
            val userUpdates = mutableMapOf<String, Any>(
                "uid" to uid,
                "username" to cleanUsername,
                "displayName" to cleanName,
                "contactEmail" to cleanEmail,
                "email" to cleanEmail,
                "phone" to formattedPhone,
                "phoneNumber" to formattedPhone,
                "profileCompleted" to true,
                "accountSetupCompleted" to true,
                "searchKeywords" to keywords,
                "lastSeen" to FieldValue.serverTimestamp(),
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanBio.isNotBlank() || existingUserSnap?.getString("bio").isNullOrBlank()) {
                userUpdates["bio"] = cleanBio
            }
            if (cleanCity.isNotBlank() || existingUserSnap?.getString("city").isNullOrBlank()) {
                userUpdates["city"] = cleanCity
            }
            val hasValidCoords = LocationHelper.isValidCoordinate(latitude, longitude)
            if (hasValidCoords) {
                val locTs = locationUpdatedAt ?: System.currentTimeMillis()
                userUpdates["latitude"] = latitude!!
                userUpdates["longitude"] = longitude!!
                userUpdates["locationUpdatedAt"] = locTs
                userUpdates["location"] = mapOf(
                    "lat" to latitude,
                    "lng" to longitude,
                    "source" to "onboarding",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            if (activeAuthEmail.isNotBlank()) {
                userUpdates["authEmail"] = activeAuthEmail
            }
            if (photoUrl.isNotBlank()) {
                userUpdates["photoURL"] = photoUrl.trim().take(1000)
            }

            val privatePayload = mutableMapOf<String, Any>(
                "username" to cleanUsername,
                "gmail" to cleanEmail,
                "phoneNumber" to formattedPhone,
                "city" to cleanCity,
                "deviceManufacturer" to device.deviceManufacturer,
                "deviceModel" to device.deviceModel,
                "deviceBrand" to device.deviceBrand,
                "androidVersion" to device.androidVersion,
                "sdkInt" to device.sdkInt,
                "locale" to device.locale,
                "timeZone" to device.timeZone,
                "appVersion" to device.appVersion,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (hasValidCoords) {
                val locTs = locationUpdatedAt ?: System.currentTimeMillis()
                privatePayload["latitude"] = latitude!!
                privatePayload["longitude"] = longitude!!
                privatePayload["locationUpdatedAt"] = locTs
            }

            val batch = db.batch()
            val privateRef = userRef.collection("private").document("details")
            batch.set(userRef, userUpdates, SetOptions.merge())
            batch.set(privateRef, privatePayload, SetOptions.merge())
            if (hasValidCoords) {
                val locTs = locationUpdatedAt ?: System.currentTimeMillis()
                val locRef = userRef.collection("locations").document("setup_$locTs")
                batch.set(
                    locRef,
                    hashMapOf<String, Any>(
                        "latitude" to latitude!!,
                        "longitude" to longitude!!,
                        "city" to cleanCity.take(120),
                        "source" to "onboarding",
                        "recordedAtMs" to locTs,
                        "recordedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val existingHandleOwnerUid = existingHandle?.getString("uid")?.trim().orEmpty()
            val canSafelyClaimHandle = existingHandle == null ||
                !existingHandle.exists() ||
                existingHandleOwnerUid == uid ||
                isCallerSuperAdmin ||
                !isKeepingOwnUsername

            if (canSafelyClaimHandle) {
                batch.set(
                    usernameRef,
                    mapOf(
                        "uid" to uid,
                        "username" to cleanUsername,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
            }
            if (existingOwnUsername.isNotBlank() && existingOwnUsername != cleanUsername) {
                runCatching {
                    val prevSnap = db.collection("usernames").document(existingOwnUsername).get().await()
                    if (prevSnap.exists() && prevSnap.getString("uid")?.trim() == uid) {
                        batch.delete(prevSnap.reference)
                    }
                }
            }
            batch.commit().await()

            // Refresh participantInfo in existing chats in the background
            runCatching {
                val userChats = db.collection("chats")
                    .whereArrayContains("participantIds", uid)
                    .get()
                    .await()
                if (!userChats.isEmpty) {
                    val chatBatch = db.batch()
                    val summary = mapOf(
                        "displayName" to cleanName,
                        "photoURL" to photoUrl,
                        "username" to cleanUsername
                    )
                    userChats.documents.forEach { chatDoc ->
                        chatBatch.update(chatDoc.reference, "participantInfo.$uid", summary)
                    }
                    chatBatch.commit().await()
                }
            }

            ActivityLogger.log(
                eventType = ActivityLogEvent.PROFILE_UPDATED,
                screen = "CompleteProfileGate",
                payload = mapOf(
                    "profileCompleted" to true,
                    "hasEmail" to cleanEmail.isNotBlank(),
                    "hasPhone" to formattedPhone.isNotBlank(),
                    "hasGpsLocation" to hasValidCoords
                ),
                uidOverride = uid,
                usernameOverride = cleanUsername,
                dbOverride = db
            )

            Result.success(
                UserProfile(
                    id = uid,
                    uid = uid,
                    username = cleanUsername,
                    displayName = cleanName,
                    email = cleanEmail,
                    authEmail = activeAuthEmail,
                    contactEmail = cleanEmail,
                    phone = formattedPhone,
                    phoneNumber = formattedPhone,
                    bio = cleanBio,
                    city = cleanCity,
                    latitude = if (hasValidCoords) latitude else null,
                    longitude = if (hasValidCoords) longitude else null,
                    locationUpdatedAt = if (hasValidCoords) {
                        locationUpdatedAt ?: System.currentTimeMillis()
                    } else null,
                    photoURL = photoUrl,
                    profileCompleted = true,
                    accountSetupCompleted = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    fun observeUserChats(uid: String): Flow<List<ChatRoom>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "chats"
        val lastServerUnreadByChatId = mutableMapOf<String, Map<String, Int>>()
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .filter { !it.metadata.isFromCache || !it.isEmpty || AppPreloader.cachedChats.value.isEmpty() }
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { doc ->
                            runCatching {
                                val room = doc.toChatRoom()
                                if (doc.metadata.hasPendingWrites()) {
                                    val stableUnread = lastServerUnreadByChatId[room.id]
                                    if (stableUnread != null && stableUnread != room.unreadCount) {
                                        room.copy(unreadCount = stableUnread)
                                    } else {
                                        room
                                    }
                                } else {
                                    lastServerUnreadByChatId[room.id] = room.unreadCount
                                    room
                                }
                            }.getOrNull()
                        }
                        .filter { !it.deletedForEveryone }
                        .sortedWith(
                            compareByDescending<ChatRoom> { it.effectiveSortTimestampMs }
                                .thenBy { it.id }
                        )
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectChat(
        currentUser: UserProfile,
        otherUser: UserProfile
    ): Result<String> {
        val chatId = ChatSchemaConstants.buildDirectChatId(currentUser.uid, otherUser.uid)
        var activePath = "chats/$chatId"
        return try {
            val uid = requireUserId()
            check(uid == currentUser.uid) { "Authenticated user mismatch." }
            require(currentUser.uid != otherUser.uid) { "You cannot start a direct message with yourself." }

            val chatRef = db.collection("chats").document(chatId)
            val existing = try {
                chatRef.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (unwrapFirestoreException(e)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    // Older rules without `resource == null` reject .get() on a non-existent deterministic chatId.
                    // Fall through to .set() which hits `allow create` if absent (or is still blocked by `allow update` if unauthorized).
                    null
                } else {
                    throw e
                }
            }
            if (existing != null && existing.exists()) {
                return Result.success(chatId)
            }

            val participants = listOf(currentUser.uid, otherUser.uid).sorted()
            val participantInfo = mapOf(
                currentUser.uid to mapOf(
                    "displayName" to currentUser.displayName.ifBlank { "Morgan User" },
                    "photoURL" to currentUser.photoURL,
                    "username" to currentUser.username
                ),
                otherUser.uid to mapOf(
                    "displayName" to otherUser.displayName.ifBlank { "Morgan User" },
                    "photoURL" to otherUser.photoURL,
                    "username" to otherUser.username
                )
            )
            val payload = mapOf(
                "isGroup" to false,
                "participantIds" to participants,
                "participantInfo" to participantInfo,
                "lastMessageText" to "",
                "lastMessageSenderId" to "",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            activePath = chatRef.path
            chatRef.set(payload).await()
            runCatching {
                db.collection("users").document(uid)
                    .update(
                        mapOf(
                            "totalChats" to FieldValue.increment(1L),
                            "totalChatsStarted" to FieldValue.increment(1L),
                            "lastActiveAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, activePath)
            Result.failure(withPathContext(e, activePath))
        }
    }

    suspend fun getOrCreateDemoAriaChat(currentUser: UserProfile): Result<String> {
        val chatId = ChatSchemaConstants.buildDemoChatId(currentUser.uid)
        var activePath = "chats/$chatId"
        return try {
            val uid = requireUserId()
            check(uid == currentUser.uid) { "Authenticated user mismatch." }

            val chatRef = db.collection("chats").document(chatId)
            val existing = try {
                chatRef.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (unwrapFirestoreException(e)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    // Older rules without `resource == null` reject .get() on a non-existent demo chat doc.
                    null
                } else {
                    throw e
                }
            }
            if (existing != null && existing.exists()) {
                return Result.success(chatId)
            }

            val welcomeText = "Hi ${currentUser.displayName.substringBefore(" ").ifBlank { "there" }}! 👋 " +
                "I'm **Aria**, your demo contact in Morgan.\n\n" +
                "Try sending a *photo*, short video, voice note, doodle, GIF, `inline code`, or a live poll — I'll respond right away!\n\n" +
                "```kotlin\nval status = \"Morgan Phase 2 Ready\"\n```"

            val chatPayload = mapOf(
                "isGroup" to false,
                "participantIds" to listOf(currentUser.uid, ChatSchemaConstants.DEMO_ARIA_UID),
                "participantInfo" to mapOf(
                    currentUser.uid to mapOf(
                        "displayName" to currentUser.displayName.ifBlank { "Morgan User" },
                        "photoURL" to currentUser.photoURL,
                        "username" to currentUser.username
                    ),
                    ChatSchemaConstants.DEMO_ARIA_UID to mapOf(
                        "displayName" to ChatSchemaConstants.DEMO_ARIA_NAME,
                        "photoURL" to "",
                        "username" to ChatSchemaConstants.DEMO_ARIA_USERNAME
                    )
                ),
                "lastMessageText" to "Hi! I'm Aria, your demo contact in Morgan.",
                "lastMessageSenderId" to ChatSchemaConstants.DEMO_ARIA_UID,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            activePath = chatRef.path
            chatRef.set(chatPayload).await()

            val welcomeMsgRef = chatRef.collection("messages").document()
            activePath = welcomeMsgRef.path
            val msgPayload = mapOf(
                "senderId" to ChatSchemaConstants.DEMO_ARIA_UID,
                "senderName" to ChatSchemaConstants.DEMO_ARIA_NAME,
                "type" to MessageType.TEXT.wireValue,
                "text" to welcomeText,
                "createdAt" to FieldValue.serverTimestamp(),
                "deleted" to false
            )
            welcomeMsgRef.set(msgPayload).await()

            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, activePath)
            Result.failure(withPathContext(e, activePath))
        }
    }

    fun newChatId(): String = db.collection("chats").document().id

    suspend fun createGroupChat(
        currentUser: UserProfile,
        groupName: String,
        otherMembers: List<UserProfile>,
        groupDescription: String = "",
        groupIconUrl: String = "",
        preallocatedChatId: String? = null
    ): Result<String> {
        var path = "chats"
        return try {
            val uid = requireUserId()
            check(uid == currentUser.uid) { "Authenticated user mismatch." }
            val trimmedGroup = groupName.trim()
            require(trimmedGroup.isNotEmpty() && trimmedGroup.length <= ChatSchemaConstants.MAX_GROUP_NAME_LENGTH) {
                "Group name must be 1 to ${ChatSchemaConstants.MAX_GROUP_NAME_LENGTH} characters."
            }
            val trimmedDesc = groupDescription.trim().take(ChatSchemaConstants.MAX_GROUP_DESCRIPTION_LENGTH)
            val trimmedIcon = groupIconUrl.trim().take(2048)
            val uniqueMembers = (listOf(currentUser) + otherMembers)
                .distinctBy { it.uid }
                .filter { it.uid.isNotBlank() }
            require(uniqueMembers.size in 2..50) {
                "A group needs between 2 and 50 participants."
            }

            val chatRef = if (!preallocatedChatId.isNullOrBlank()) {
                db.collection("chats").document(preallocatedChatId)
            } else {
                db.collection("chats").document()
            }
            path = chatRef.path

            val participantIds = uniqueMembers.map { it.uid }
            val participantInfo = uniqueMembers.associate { member ->
                member.uid to mapOf(
                    "displayName" to member.displayName.ifBlank { member.username.ifBlank { "Morgan User" } },
                    "photoURL" to member.photoURL,
                    "username" to member.username
                )
            }
            val creatorLabel = currentUser.displayName.trim().ifBlank {
                currentUser.username.ifBlank { "Someone" }
            }
            val createdNotice = "$creatorLabel created group \"$trimmedGroup\""

            val payload = mapOf(
                "type" to "group",
                "isGroup" to true,
                "groupName" to trimmedGroup,
                "groupDescription" to trimmedDesc,
                "groupIconUrl" to trimmedIcon,
                "createdBy" to uid,
                "adminIds" to listOf(uid),
                "onlyAdminsCanSend" to false,
                "onlyAdminsCanEditInfo" to false,
                "onlyAdminsCanAddMembers" to false,
                "mutedBy" to emptyList<String>(),
                "deletedForEveryone" to false,
                "participantIds" to participantIds,
                "participantInfo" to participantInfo,
                "lastMessageText" to createdNotice,
                "lastMessageSenderId" to ChatSchemaConstants.SYSTEM_SENDER_ID,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            val sysMsgRef = chatRef.collection("messages").document()
            val sysPayload = mapOf(
                "senderId" to ChatSchemaConstants.SYSTEM_SENDER_ID,
                "senderName" to "System",
                "type" to MessageType.SYSTEM.wireValue,
                "text" to createdNotice,
                "createdAt" to FieldValue.serverTimestamp(),
                "deleted" to false,
                "deletedForEveryone" to false
            )
            val batch = db.batch()
            batch.set(chatRef, payload)
            batch.set(sysMsgRef, sysPayload)
            batch.commit().await()

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "group_created",
                actorUid = uid,
                actorUsername = currentUser.username,
                summary = "$creatorLabel created group \"$trimmedGroup\" (${participantIds.size} members)",
                details = mapOf(
                    "chatId" to chatRef.id,
                    "groupName" to trimmedGroup,
                    "memberCount" to participantIds.size
                )
            )
            runCatching {
                db.collection("users").document(uid)
                    .update(
                        mapOf(
                            "totalChats" to FieldValue.increment(1L),
                            "totalChatsStarted" to FieldValue.increment(1L),
                            "lastActiveAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
            Result.success(chatRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun sendSystemMessage(
        chatId: String,
        text: String,
        updateLastMessage: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId/messages"
        try {
            requireUserId()
            val trimmed = text.trim().take(300)
            if (trimmed.isEmpty()) return@withContext Result.success("")
            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document()
            val payload = mapOf(
                "senderId" to ChatSchemaConstants.SYSTEM_SENDER_ID,
                "senderName" to "System",
                "type" to MessageType.SYSTEM.wireValue,
                "text" to trimmed,
                "createdAt" to FieldValue.serverTimestamp(),
                "deleted" to false,
                "deletedForEveryone" to false
            )
            val batch = db.batch()
            batch.set(msgRef, payload)
            if (updateLastMessage) {
                batch.update(
                    chatRef,
                    mapOf(
                        "lastMessageText" to trimmed,
                        "lastMessageSenderId" to ChatSchemaConstants.SYSTEM_SENDER_ID,
                        "lastMessageAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "sendSystemMessage skipped for $chatId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updateGroupInfo(
        chatId: String,
        actorName: String,
        newName: String,
        newDescription: String,
        previousName: String,
        previousDescription: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            requireUserId()
            val cleanName = newName.trim().take(ChatSchemaConstants.MAX_GROUP_NAME_LENGTH)
            require(cleanName.isNotEmpty()) { "Group name cannot be empty." }
            val cleanDesc = newDescription.trim().take(ChatSchemaConstants.MAX_GROUP_DESCRIPTION_LENGTH)
            val safeActor = actorName.trim().ifBlank { "Someone" }

            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "groupName" to cleanName,
                        "groupDescription" to cleanDesc
                    )
                ).await()

            if (cleanName != previousName.trim()) {
                sendSystemMessage(chatId, "$safeActor changed the group name to \"$cleanName\"")
            }
            if (cleanDesc != previousDescription.trim()) {
                sendSystemMessage(chatId, "$safeActor updated the group description")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun updateGroupIcon(
        chatId: String,
        actorName: String,
        newIconUrl: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            requireUserId()
            val cleanUrl = newIconUrl.trim().take(2048)
            val safeActor = actorName.trim().ifBlank { "Someone" }
            db.collection("chats").document(chatId)
                .update("groupIconUrl", cleanUrl)
                .await()
            val notice = if (cleanUrl.isBlank()) {
                "$safeActor removed the group icon"
            } else {
                "$safeActor changed this group's icon"
            }
            sendSystemMessage(chatId, notice)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun updateGroupPermissions(
        chatId: String,
        actorName: String,
        onlyAdminsCanSend: Boolean? = null,
        onlyAdminsCanEditInfo: Boolean? = null,
        onlyAdminsCanAddMembers: Boolean? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            requireUserId()
            val updates = mutableMapOf<String, Any>()
            val notices = mutableListOf<String>()
            val safeActor = actorName.trim().ifBlank { "An admin" }
            if (onlyAdminsCanSend != null) {
                updates["onlyAdminsCanSend"] = onlyAdminsCanSend
                notices += if (onlyAdminsCanSend) {
                    "$safeActor changed settings so only admins can send messages"
                } else {
                    "$safeActor allowed all members to send messages"
                }
            }
            if (onlyAdminsCanEditInfo != null) {
                updates["onlyAdminsCanEditInfo"] = onlyAdminsCanEditInfo
                notices += if (onlyAdminsCanEditInfo) {
                    "$safeActor restricted editing group info to admins"
                } else {
                    "$safeActor allowed all members to edit group info"
                }
            }
            if (onlyAdminsCanAddMembers != null) {
                updates["onlyAdminsCanAddMembers"] = onlyAdminsCanAddMembers
                notices += if (onlyAdminsCanAddMembers) {
                    "$safeActor restricted adding members to admins"
                } else {
                    "$safeActor allowed all members to add participants"
                }
            }
            if (updates.isEmpty()) return@withContext Result.success(Unit)
            db.collection("chats").document(chatId).update(updates).await()
            notices.forEach { sendSystemMessage(chatId, it) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun addGroupMembers(
        chatId: String,
        actorUid: String,
        actorUsername: String,
        actorName: String,
        newMembers: List<UserProfile>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            requireUserId()
            val cleaned = newMembers.distinctBy { it.uid }.filter { it.uid.isNotBlank() }
            if (cleaned.isEmpty()) return@withContext Result.success(Unit)
            val updates = mutableMapOf<String, Any>(
                "participantIds" to FieldValue.arrayUnion(*cleaned.map { it.uid }.toTypedArray())
            )
            cleaned.forEach { member ->
                updates["participantInfo.${member.uid}"] = mapOf(
                    "displayName" to member.displayName.ifBlank { member.username.ifBlank { "Morgan User" } },
                    "photoURL" to member.photoURL,
                    "username" to member.username
                )
            }
            db.collection("chats").document(chatId).update(updates).await()

            val safeActor = actorName.trim().ifBlank { "Someone" }
            val namesSummary = when (cleaned.size) {
                1 -> cleaned.first().displayName.ifBlank { cleaned.first().username.ifBlank { "a member" } }
                2 -> "${cleaned[0].displayName.ifBlank { "a member" }} and ${cleaned[1].displayName.ifBlank { "a member" }}"
                else -> "${cleaned.first().displayName.ifBlank { "a member" }} and ${cleaned.size - 1} others"
            }
            sendSystemMessage(chatId, "$safeActor added $namesSummary")

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "group_members_added",
                actorUid = actorUid,
                actorUsername = actorUsername,
                summary = "$safeActor added $namesSummary to group $chatId",
                details = mapOf("chatId" to chatId, "addedUids" to cleaned.map { it.uid })
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun removeGroupMember(
        chatId: String,
        actorUid: String,
        actorUsername: String,
        actorName: String,
        targetUid: String,
        targetName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            requireUserId()
            require(targetUid.isNotBlank()) { "Invalid target member" }
            val safeActor = actorName.trim().ifBlank { "An admin" }
            val safeTarget = targetName.trim().ifBlank { "a member" }
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "participantIds" to FieldValue.arrayRemove(targetUid),
                        "adminIds" to FieldValue.arrayRemove(targetUid)
                    )
                ).await()
            sendSystemMessage(chatId, "$safeActor removed $safeTarget")
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "group_member_removed",
                actorUid = actorUid,
                actorUsername = actorUsername,
                targetUid = targetUid,
                summary = "$safeActor removed $safeTarget from group $chatId",
                details = mapOf("chatId" to chatId, "targetUid" to targetUid)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun makeGroupAdmin(
        chatId: String,
        actorUid: String,
        actorUsername: String,
        actorName: String,
        targetUid: String,
        targetName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            requireUserId()
            require(targetUid.isNotBlank()) { "Invalid member" }
            val safeActor = actorName.trim().ifBlank { "An admin" }
            val safeTarget = targetName.trim().ifBlank { "Member" }
            db.collection("chats").document(chatId)
                .update("adminIds", FieldValue.arrayUnion(targetUid))
                .await()
            sendSystemMessage(chatId, "$safeActor made $safeTarget an admin")
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "group_admin_promoted",
                actorUid = actorUid,
                actorUsername = actorUsername,
                targetUid = targetUid,
                summary = "$safeActor promoted $safeTarget to group admin",
                details = mapOf("chatId" to chatId, "targetUid" to targetUid)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun dismissGroupAdmin(
        chatId: String,
        actorUid: String,
        actorUsername: String,
        actorName: String,
        targetUid: String,
        targetName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            requireUserId()
            require(targetUid.isNotBlank()) { "Invalid member" }
            val safeActor = actorName.trim().ifBlank { "An admin" }
            val safeTarget = targetName.trim().ifBlank { "Member" }
            db.collection("chats").document(chatId)
                .update("adminIds", FieldValue.arrayRemove(targetUid))
                .await()
            sendSystemMessage(chatId, "$safeActor dismissed $safeTarget as admin")
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "group_admin_dismissed",
                actorUid = actorUid,
                actorUsername = actorUsername,
                targetUid = targetUid,
                summary = "$safeActor dismissed $safeTarget as group admin",
                details = mapOf("chatId" to chatId, "targetUid" to targetUid)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun toggleMuteChat(
        chatId: String,
        uid: String,
        mute: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val op = if (mute) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
            db.collection("chats").document(chatId)
                .update("mutedBy", op)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun exitGroup(
        chatId: String,
        uid: String,
        actorUsername: String,
        myName: String,
        currentParticipants: List<String>,
        currentAdmins: List<String>,
        participantInfo: Map<String, ParticipantSummary>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val safeName = myName.trim().ifBlank { "Someone" }
            val remainingParticipants = currentParticipants.filter { it.isNotBlank() && it != uid }
            val remainingAdmins = currentAdmins.filter { it.isNotBlank() && it != uid && it in remainingParticipants }

            // Post exit notice BEFORE removing self so Firestore rules still authorize the message write
            sendSystemMessage(chatId, "$safeName left the group")

            val promotedUid = if (remainingParticipants.isNotEmpty() && remainingAdmins.isEmpty()) {
                remainingParticipants.first()
            } else {
                null
            }
            if (promotedUid != null) {
                val promotedName = participantInfo[promotedUid]?.displayName
                    ?.takeIf { it.isNotBlank() }
                    ?: participantInfo[promotedUid]?.username?.takeIf { it.isNotBlank() }
                    ?: "A member"
                sendSystemMessage(chatId, "$promotedName is now an admin")
            }

            val updates = mutableMapOf<String, Any>()
            if (remainingParticipants.isEmpty()) {
                updates["participantIds"] = emptyList<String>()
                updates["adminIds"] = emptyList<String>()
                updates["deletedForEveryone"] = true
            } else {
                updates["participantIds"] = remainingParticipants
                updates["adminIds"] = if (promotedUid != null) {
                    (remainingAdmins + promotedUid).distinct()
                } else {
                    remainingAdmins
                }
            }
            db.collection("chats").document(chatId).update(updates).await()

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "group_member_exited",
                actorUid = uid,
                actorUsername = actorUsername,
                summary = "$safeName left group $chatId",
                details = mapOf(
                    "chatId" to chatId,
                    "remainingCount" to remainingParticipants.size,
                    "promotedAdminUid" to (promotedUid ?: "")
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun deleteGroupForEveryone(
        chatId: String,
        actorUid: String,
        actorUsername: String,
        groupName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId"
        try {
            requireUserId()
            val safeName = groupName.trim().ifBlank { "Group" }
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "deletedForEveryone" to true,
                        "participantIds" to emptyList<String>(),
                        "adminIds" to emptyList<String>(),
                        "lastMessageText" to "This group was deleted",
                        "lastMessageSenderId" to ChatSchemaConstants.SYSTEM_SENDER_ID,
                        "lastMessageAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "group_deleted",
                actorUid = actorUid,
                actorUsername = actorUsername,
                summary = "@${actorUsername.ifBlank { actorUid.take(8) }} deleted group \"$safeName\"",
                details = mapOf("chatId" to chatId, "groupName" to safeName)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    data class DeleteChatResult(
        val deletedMessagesCount: Int = 0,
        val deletedMediaCount: Int = 0,
        val success: Boolean = false,
        val errorMessage: String? = null
    )

    /**
     * Permanently deletes a chat, ALL of its message documents, ALL shared media files
     * (images, videos, collages, thumbnails, voice notes, group icons) from Supabase Storage,
     * RTDB typing/voice state, local offline snapshots, notifications, and Coil cache entries.
     */
    suspend fun deleteChatCompletely(
        chatId: String,
        currentUid: String,
        actorUsername: String = "",
        context: Context? = null
    ): DeleteChatResult = withContext(Dispatchers.IO) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) {
            return@withContext DeleteChatResult(success = false, errorMessage = "Invalid chat ID")
        }
        val path = "chats/$cleanChatId"
        try {
            val uid = requireUserId()
            val storageService = MediaStorageService()
            val chatRef = db.collection("chats").document(cleanChatId)

            // Step 1: Read chat metadata + ALL messages in 400-doc batches & gather all media URLs
            val chatSnap = runCatching { chatRef.get().await() }.getOrNull()
            val mediaUrlsToEvict = LinkedHashSet<String>()
            val storagePathsToDelete = LinkedHashSet<String>()

            fun collectUrl(raw: String?) {
                val u = raw?.trim().orEmpty()
                if (u.isBlank()) return
                mediaUrlsToEvict.add(u)
                storageService.extractStoragePathFromUrl(u)?.let { storagePathsToDelete.add(it) }
            }

            collectUrl(chatSnap?.getString("groupIconUrl"))

            val allMessageRefs = mutableListOf<com.google.firebase.firestore.DocumentReference>()
            var lastMsgDoc: com.google.firebase.firestore.DocumentSnapshot? = null
            while (true) {
                var query = chatRef.collection("messages").limit(400)
                if (lastMsgDoc != null) {
                    query = query.startAfter(lastMsgDoc)
                }
                val pageSnap = query.get().await()
                if (pageSnap.isEmpty) break

                for (doc in pageSnap.documents) {
                    allMessageRefs.add(doc.reference)
                    collectUrl(doc.getString("mediaUrl"))
                    collectUrl(doc.getString("imageUrl"))
                    collectUrl(doc.getString("videoUrl"))
                    collectUrl(doc.getString("thumbnailUrl"))
                    collectUrl(doc.getString("mediaThumbnailUrl"))
                    collectUrl(doc.getString("audioUrl"))
                    collectUrl(doc.getString("voiceUrl"))
                    collectUrl(doc.getString("fileUrl"))

                    val urlsList = doc.get("mediaUrls") as? List<*>
                    urlsList?.forEach { collectUrl(it as? String) }

                    val mediaItems = doc.get("mediaItems") as? List<*>
                    mediaItems?.forEach { entry ->
                        val map = entry as? Map<*, *> ?: return@forEach
                        collectUrl(map["url"] as? String)
                        collectUrl(map["thumbnailUrl"] as? String)
                    }
                }
                lastMsgDoc = pageSnap.documents.last()
                if (pageSnap.size() < 400) break
            }

            // Step 2: Delete ALL collected photos/videos/thumbnails/voice notes from Supabase Storage
            val deletedMediaCount = if (storagePathsToDelete.isNotEmpty()) {
                runCatching {
                    storageService.deleteMediaFiles(storagePathsToDelete.toList())
                }.getOrDefault(0)
            } else {
                0
            }

            // Step 3: Batch-delete ALL Firestore messages + subcollections + parent chat document
            var deletedMessagesCount = 0
            for (chunk in allMessageRefs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
                deletedMessagesCount += chunk.size
            }

            // Clean optional subcollections (`typing`, `polls`) if present
            listOf("typing", "polls").forEach { subCol ->
                runCatching {
                    val subSnap = chatRef.collection(subCol).limit(200).get().await()
                    if (!subSnap.isEmpty) {
                        val subBatch = db.batch()
                        subSnap.documents.forEach { subBatch.delete(it.reference) }
                        subBatch.commit().await()
                    }
                }
            }

            // Delete parent chat document (with clean fallback if older Firestore rule blocks 1-on-1 delete)
            val parentDeleteResult = runCatching { chatRef.delete().await() }
            if (parentDeleteResult.isFailure) {
                Log.w(TAG, "Direct chat doc delete failed (${parentDeleteResult.exceptionOrNull()?.message}); applying tombstone fallback")
                chatRef.update(
                    mapOf(
                        "deletedForEveryone" to true,
                        "participantIds" to emptyList<String>(),
                        "adminIds" to emptyList<String>(),
                        "lastMessageText" to "",
                        "lastMessageSenderId" to ChatSchemaConstants.SYSTEM_SENDER_ID,
                        "groupIconUrl" to "",
                        "lastMessageAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Step 4: Clean up Firebase Realtime Database (RTDB typing + voice presence for this chat)
            runCatching {
                val rtdb = FirebaseProvider.rtdb(context)
                rtdb.getReference("typing").child(cleanChatId).removeValue()
                rtdb.getReference("voiceChannels").child(VoiceCallManager.chatChannelId(cleanChatId)).removeValue()
            }

            // Step 5: Purge local offline snapshots, active notifications & Coil media cache
            if (context != null) {
                val appCtx = context.applicationContext
                runCatching { OfflineSnapshotStore.removeChatSnapshot(appCtx, uid, cleanChatId) }
                runCatching { AppPreloader.removeDeletedChat(cleanChatId) }
                runCatching { AppNotificationManager.cancelChatNotification(cleanChatId) }
                if (mediaUrlsToEvict.isNotEmpty()) {
                    runCatching {
                        val loader = com.example.ui.components.MorganGifImageLoader.get(appCtx)
                        mediaUrlsToEvict.forEach { url ->
                            loader.memoryCache?.remove(coil.memory.MemoryCache.Key(url))
                            loader.diskCache?.remove(url)
                        }
                    }
                }
            } else {
                runCatching { AppPreloader.removeDeletedChat(cleanChatId) }
                runCatching { AppNotificationManager.cancelChatNotification(cleanChatId) }
            }

            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "CHAT_DELETED",
                actorUid = currentUid.ifBlank { uid },
                actorUsername = actorUsername,
                summary = "@${actorUsername.ifBlank { uid.take(8) }} permanently deleted chat ($deletedMessagesCount msgs, $deletedMediaCount media)",
                details = mapOf(
                    "chatId" to cleanChatId,
                    "deletedMessagesCount" to deletedMessagesCount,
                    "deletedMediaCount" to deletedMediaCount
                )
            )

            DeleteChatResult(
                deletedMessagesCount = deletedMessagesCount,
                deletedMediaCount = deletedMediaCount,
                success = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            DeleteChatResult(
                success = false,
                errorMessage = e.localizedMessage ?: "Couldn't delete chat"
            )
        }
    }

    suspend fun markMessagesDelivered(
        chatId: String,
        uid: String,
        messages: List<ChatMessage>,
        isGroup: Boolean,
        participantIds: List<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val targets = messages.filter { it.id.isNotBlank() }.distinctBy { it.id }.take(40)
        if (chatId.isBlank() || uid.isBlank() || targets.isEmpty()) return@withContext Result.success(Unit)
        try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val nowMs = System.currentTimeMillis()
            val col = db.collection("chats").document(chatId).collection("messages")
            val batch = db.batch()
            targets.forEach { msg ->
                // Strictly update only `deliveredTo.$uid` so firestore.rules sharedEdit() always permits the batch.
                val updates = mapOf<String, Any>(
                    "deliveredTo.$uid" to nowMs
                )
                batch.update(col.document(msg.id), updates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "markMessagesDelivered skipped for $chatId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun markMessagesRead(
        chatId: String,
        uid: String,
        messages: List<ChatMessage>,
        isGroup: Boolean,
        participantIds: List<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val targets = messages.filter { it.id.isNotBlank() }.distinctBy { it.id }.take(40)
        if (chatId.isBlank() || uid.isBlank() || targets.isEmpty()) return@withContext Result.success(Unit)
        try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val nowMs = System.currentTimeMillis()
            val col = db.collection("chats").document(chatId).collection("messages")
            val batch = db.batch()
            targets.forEach { msg ->
                val existingDeliveredForMe = msg.deliveredTo[uid] ?: 0L
                // Strictly update only `readBy.$uid` and `deliveredTo.$uid` so firestore.rules sharedEdit()
                // succeeds immediately and updates the sender's ✓✓ state in real time without PERMISSION_DENIED.
                val updates = mapOf<String, Any>(
                    "readBy.$uid" to nowMs,
                    "deliveredTo.$uid" to (if (existingDeliveredForMe > 0L) existingDeliveredForMe else nowMs)
                )
                batch.update(col.document(msg.id), updates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "markMessagesRead skipped for $chatId: ${e.message}")
            Result.failure(e)
        }
    }

    fun observeLatestMessages(chatId: String, currentUid: String): Flow<MessageWindowSnapshot> = flow {
        require(chatId.isNotBlank()) { "chatId must not be blank" }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats")
                .document(chatId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(ChatSchemaConstants.INITIAL_MESSAGE_PAGE_SIZE)
                .snapshots()
                .map { snapshot ->
                    val docs = snapshot.documents
                    val chronological = docs
                        .mapNotNull { doc -> runCatching { doc.toChatMessage(currentUid) }.getOrNull() }
                        .sortedWith(
                            compareBy<ChatMessage>(
                                { it.serverTimestampMs.takeIf { ts -> ts > 0L } ?: it.createdAt?.toDate()?.time ?: Long.MAX_VALUE },
                                { it.id }
                            )
                        )
                        .toList()
                    MessageWindowSnapshot(
                        messages = chronological,
                        fromCache = snapshot.metadata.isFromCache,
                        oldestSnapshot = docs.lastOrNull(),
                        mightHaveMore = docs.size >= ChatSchemaConstants.INITIAL_MESSAGE_PAGE_SIZE.toInt()
                    )
                }
                .distinctUntilChanged { old, new ->
                    old.messages == new.messages &&
                        old.mightHaveMore == new.mightHaveMore &&
                        (new.messages.isNotEmpty() || old.fromCache == new.fromCache)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw if (error is Exception) withPathContext(error, path) else error
                }
        )
    }

    /**
     * Delta-only Firestore listener: queries ONLY messages newer than (or within a short overlap
     * window of) [afterTimestampMs] so cached per-chat history in `chat_{chatId}.json` is never
     * re-downloaded in full on every open. Captures new messages plus live tick/reaction edits
     * on recent messages.
     */
    fun observeDeltaMessages(
        chatId: String,
        currentUid: String,
        afterTimestampMs: Long
    ): Flow<MessageWindowSnapshot> = flow {
        require(chatId.isNotBlank()) { "chatId must not be blank" }
        val path = "chats/$chatId/messages"
        // Include a small overlap window (last 10 min or at least afterTimestampMs - 1s) so recent
        // read/delivered tick updates & reactions still propagate without fetching all 150 messages.
        val floorMs = (afterTimestampMs - 5_000L).coerceAtLeast(0L)
        val query = if (floorMs > 0L) {
            db.collection("chats")
                .document(chatId)
                .collection("messages")
                .whereGreaterThanOrEqualTo("createdAt", Timestamp(java.util.Date(floorMs)))
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(ChatSchemaConstants.INITIAL_MESSAGE_PAGE_SIZE)
        } else {
            db.collection("chats")
                .document(chatId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(ChatSchemaConstants.INITIAL_MESSAGE_PAGE_SIZE)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val docs = snapshot.documents
                    val parsed = docs.mapNotNull { doc -> runCatching { doc.toChatMessage() }.getOrNull() }
                    val chronological = parsed.sortedWith(
                        compareBy<ChatMessage>(
                            { it.serverTimestampMs.takeIf { ts -> ts > 0L } ?: it.createdAt?.toDate()?.time ?: Long.MAX_VALUE },
                            { it.id }
                        )
                    ).toList()
                    MessageWindowSnapshot(
                        messages = chronological,
                        oldestSnapshot = if (floorMs > 0L) null else docs.lastOrNull(),
                        mightHaveMore = true
                    )
                }
                .distinctUntilChanged { old, new ->
                    old.messages == new.messages &&
                        old.mightHaveMore == new.mightHaveMore
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw if (error is Exception) withPathContext(error, path) else error
                }
        )
    }

    suspend fun loadOlderMessages(
        chatId: String,
        cursor: DocumentSnapshot
    ): Result<OlderMessagesPage> {
        val path = "chats/$chatId/messages"
        return try {
            requireUserId()
            val snapshot = db.collection("chats")
                .document(chatId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(ChatSchemaConstants.MESSAGE_PAGE_SIZE)
                .get()
                .await()
            val docs = snapshot.documents
            val chronological = docs.mapNotNull { doc -> runCatching { doc.toChatMessage() }.getOrNull() }.reversed()
            Result.success(
                OlderMessagesPage(
                    messages = chronological,
                    oldestSnapshot = docs.lastOrNull(),
                    hasMore = docs.size >= ChatSchemaConstants.MESSAGE_PAGE_SIZE.toInt()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun sendRichMessage(
        chatId: String,
        senderId: String,
        senderName: String,
        type: MessageType,
        text: String,
        mediaUrl: String? = null,
        mediaUrls: List<String>? = null,
        mediaItems: List<MediaItem>? = null,
        thumbnailUrl: String? = null,
        mediaDurationMs: Long? = null,
        albumId: String? = null,
        fileName: String? = null,
        fileSize: Long? = null,
        durationSec: Long? = null,
        poll: PollData? = null,
        replyTo: ReplyPreview? = null,
        otherParticipantIds: List<String> = emptyList(),
        messageId: String? = null,
        forwarded: Boolean = false,
        mentions: List<String> = emptyList(),
        gameType: String? = null,
        roomCode: String? = null,
        roomId: String? = null,
        hostUid: String? = null,
        metaLabel: String? = null,
        storageKey: String? = null,
        thumbStorageKey: String? = null,
        facing: String? = null,
        clientTempId: String? = null,
        callId: String? = null,
        callType: String? = null,
        callState: String? = null,
        callDurationMs: Long? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        var path = "chats/$chatId/messages"
        try {
            val uid = requireUserId()
            val isDemoBot = chatId == ChatSchemaConstants.buildDemoChatId(uid) &&
                senderId == ChatSchemaConstants.DEMO_ARIA_UID
            check(uid == senderId || isDemoBot) { "Unauthorized sender ID for message write." }

            val trimmed = text.trim()
            if (type == MessageType.TEXT) {
                require(trimmed.isNotEmpty() && trimmed.length <= ChatSchemaConstants.MAX_MESSAGE_LENGTH) {
                    "Message must be between 1 and ${ChatSchemaConstants.MAX_MESSAGE_LENGTH} characters."
                }
            } else {
                require(trimmed.length <= ChatSchemaConstants.MAX_MESSAGE_LENGTH) {
                    "Caption must be ${ChatSchemaConstants.MAX_MESSAGE_LENGTH} characters or fewer."
                }
            }

            // Block enforcement for 1-on-1 direct conversations
            val dmOtherUid = otherParticipantIds
                .map { it.trim() }
                .filter { it.isNotBlank() && it != senderId }
                .takeIf { it.size == 1 && !chatId.startsWith("group_") && !isDemoBot }
                ?.firstOrNull()
            if (dmOtherUid != null && isBlockedBetween(senderId, dmOtherUid)) {
                return@withContext Result.failure(
                    IllegalStateException("Messaging is unavailable because this conversation is blocked.")
                )
            }

            val messagesCollection = db.collection("chats")
                .document(chatId)
                .collection("messages")
            val messageRef = if (!messageId.isNullOrBlank()) {
                messagesCollection.document(messageId)
            } else {
                messagesCollection.document()
            }
            path = messageRef.path

            val replyMap = replyTo?.let { reply ->
                buildMap<String, Any> {
                    put("messageId", reply.messageId)
                    put("senderName", reply.senderName.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH).ifBlank { "Member" })
                    put("textSnippet", reply.textSnippet.take(ChatSchemaConstants.MAX_REPLY_SNIPPET_LENGTH).ifBlank { "Message" })
                    if (reply.senderId.isNotBlank()) {
                        put("senderId", reply.senderId)
                    }
                }
            }

            val pollMap = poll?.let { p ->
                mapOf(
                    "question" to p.question.trim().take(ChatSchemaConstants.MAX_POLL_QUESTION_LENGTH),
                    "allowMultiple" to p.allowMultiple,
                    "options" to p.options.map { opt ->
                        mapOf(
                            "id" to opt.id,
                            "text" to opt.text.trim().take(120),
                            "votes" to opt.votes
                        )
                    }
                )
            }

            val cleanMentions = mentions.filter { it.isNotBlank() }.distinct().take(25)
            val cleanMediaItems = mediaItems?.filter { it.url.isNotBlank() }?.take(10)
            val mediaItemsPayload = cleanMediaItems?.takeIf { it.isNotEmpty() }?.map { item ->
                mapOf(
                    "url" to item.url.take(2048),
                    "thumbnailUrl" to item.thumbnailUrl.take(2048),
                    "type" to item.type.take(16),
                    "width" to item.width.coerceIn(0, 10_000),
                    "height" to item.height.coerceIn(0, 10_000),
                    "durationMs" to item.durationMs.coerceIn(0L, 3_600_000L)
                )
            }
            val effectiveUrls = mediaUrls?.take(10)?.takeIf { it.isNotEmpty() }
                ?: cleanMediaItems?.map { it.url }?.takeIf { it.isNotEmpty() }
            val effectiveThumb = thumbnailUrl?.take(2048)
                ?: cleanMediaItems?.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl?.take(2048)
            val effectiveDurationMs = mediaDurationMs?.coerceIn(0L, 3_600_000L)
                ?: cleanMediaItems?.firstOrNull { it.isVideo && it.durationMs > 0L }?.durationMs
                ?: durationSec?.let { it * 1000L }

            val messagePayload = mapOf<String, Any?>(
                "senderId" to senderId,
                "senderName" to senderName.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH).ifBlank { "Morgan User" },
                "type" to type.wireValue,
                "text" to trimmed,
                "mediaUrl" to (mediaUrl ?: cleanMediaItems?.firstOrNull()?.url)?.take(2048),
                "mediaUrls" to effectiveUrls,
                "mediaItems" to mediaItemsPayload,
                "thumbnailUrl" to effectiveThumb,
                "mediaThumbnailUrl" to effectiveThumb,
                "mediaDurationMs" to effectiveDurationMs?.takeIf { it > 0L },
                "albumId" to albumId?.trim()?.take(64)?.takeIf { it.isNotBlank() },
                "fileName" to fileName?.take(255),
                "fileSize" to fileSize?.coerceIn(0L, 52_428_800L),
                "durationSec" to (durationSec ?: effectiveDurationMs?.let { (it + 500L) / 1000L })?.coerceIn(0L, 3600L),
                "poll" to pollMap,
                "gameType" to gameType?.trim()?.uppercase()?.take(24)?.takeIf { it.isNotBlank() },
                "roomCode" to roomCode?.trim()?.uppercase()?.take(16)?.takeIf { it.isNotBlank() },
                "roomId" to roomId?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotBlank() },
                "hostUid" to hostUid?.trim()?.take(128)?.takeIf { it.isNotBlank() },
                "metaLabel" to metaLabel?.trim()?.take(40)?.takeIf { it.isNotBlank() },
                "storageKey" to storageKey?.trim()?.take(512)?.takeIf { it.isNotBlank() },
                "thumbStorageKey" to thumbStorageKey?.trim()?.take(512)?.takeIf { it.isNotBlank() },
                "facing" to facing?.trim()?.lowercase()?.take(16)?.takeIf { it.isNotBlank() },
                "clientTempId" to clientTempId?.trim()?.take(96)?.takeIf { it.isNotBlank() },
                "callId" to callId?.trim()?.take(96)?.takeIf { it.isNotBlank() },
                "callType" to callType?.trim()?.lowercase()?.take(16)?.takeIf { it.isNotBlank() },
                "callState" to callState?.trim()?.uppercase()?.take(24)?.takeIf { it.isNotBlank() },
                "callDurationMs" to callDurationMs?.coerceIn(0L, 86_400_000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "replyTo" to replyMap,
                "deleted" to false,
                "deletedForEveryone" to false,
                "forwarded" to forwarded,
                "mentions" to cleanMentions.takeIf { it.isNotEmpty() },
                "status" to "sent",
                "deliveredTo" to emptyMap<String, Long>(),
                "readBy" to emptyMap<String, Long>()
            ).filterValues { it != null }

            val mediaItemCount = cleanMediaItems?.size ?: effectiveUrls?.size ?: 1
            val preview = when (type) {
                MessageType.TEXT -> trimmed
                MessageType.IMAGE -> trimmed.ifBlank {
                    when {
                        mediaItemCount > 1 && cleanMediaItems?.any { it.isVideo } == true -> "🖼️ $mediaItemCount Media"
                        mediaItemCount > 1 -> "🖼️ $mediaItemCount Photos"
                        else -> "📷 Photo"
                    }
                }
                MessageType.VIDEO -> trimmed.ifBlank {
                    if (mediaItemCount > 1) "🎥 $mediaItemCount Videos" else "🎥 Video"
                }
                MessageType.AUDIO -> "Voice note (${ChatSchemaConstants.formatDuration((durationSec ?: 0L).toInt())})"
                MessageType.FILE -> "File: ${fileName ?: "Attachment"}"
                MessageType.POLL -> "Poll: ${poll?.question ?: trimmed}"
                MessageType.GIF -> trimmed.ifBlank { "Sent a GIF" }
                MessageType.SYSTEM -> trimmed.ifBlank { "System update" }
                MessageType.TD_LEADERBOARD -> "🏆 Truth & Dare Leaderboard"
                MessageType.GAME_INVITE -> trimmed.ifBlank {
                    GameInviteCodec.buildFallbackPreview(
                        gameType = gameType.orEmpty(),
                        roomCode = roomCode.orEmpty().ifBlank { roomId.orEmpty() },
                        metaLabel = metaLabel.orEmpty()
                    )
                }
                MessageType.VIDEO_NOTE -> {
                    val secs = ((effectiveDurationMs ?: 0L) + 500L) / 1000L
                    if (secs > 0L) "🎥 Video note • ${ChatSchemaConstants.formatDuration(secs.toInt())}" else "🎥 Video note"
                }
                MessageType.CALL_EVENT -> trimmed.ifBlank {
                    val isVideo = callType.equals("video", ignoreCase = true)
                    val label = if (isVideo) "Video call" else "Voice call"
                    val durSec = ((callDurationMs ?: 0L) + 500L) / 1000L
                    when (callState?.uppercase()) {
                        "MISSED" -> "Missed ${label.lowercase()}"
                        "DECLINED" -> "Declined ${label.lowercase()}"
                        "BUSY" -> "Busy • ${label.lowercase()}"
                        "ENDED" -> if (durSec > 0L) "$label • ${ChatSchemaConstants.formatDuration(durSec.toInt())}" else label
                        else -> label
                    }
                }
                MessageType.VAULT_RECORDING -> {
                    val secs = (((effectiveDurationMs ?: 0L)) + 500L) / 1000L
                    if (secs > 0L) "🎙️ Game recording • ${ChatSchemaConstants.formatDuration(secs.toInt())}"
                    else "🎙️ Game recording"
                }
            }.take(ChatSchemaConstants.MAX_MESSAGE_LENGTH)

            val cachedRoom = AppPreloader.cachedChats.value.firstOrNull { it.id == chatId }
                ?: if (otherParticipantIds.isEmpty()) db.collection("chats").document(chatId).get().await().toChatRoom() else null
            val resolvedRecipients = (
                otherParticipantIds.ifEmpty { cachedRoom?.participantIds.orEmpty() }
                ).filter { it.isNotBlank() && it != senderId && it != ChatSchemaConstants.DEMO_ARIA_UID }
                .distinct()

            val chatRef = db.collection("chats").document(chatId)
            // NEVER mark sender as delivered/read when sending a new message!
            val chatUpdates = mutableMapOf<String, Any>(
                "lastMessageText" to preview,
                "lastMessageSenderId" to senderId,
                "lastMessageStatus" to "sent",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCount.$senderId" to 0
            )
            resolvedRecipients
                .forEach { otherUid ->
                    chatUpdates["unreadCount.$otherUid"] = FieldValue.increment(1L)
                }

            val batch = db.batch()
            batch.set(messageRef, messagePayload)
            batch.update(chatRef, chatUpdates)

            // Failed or pending writes must never generate a notification.
            batch.commit().await()
            if (uid == senderId) {
                ActiveChatTracker.markMessageSeen(
                    chatId = chatId,
                    messageId = messageRef.id,
                    messageTimestampMs = System.currentTimeMillis()
                )
                val isGroupRoom = cachedRoom?.isGroup == true
                val roomGroupName = cachedRoom?.groupName.orEmpty()
                val senderDisplay = senderName.ifBlank { "Morgan User" }
                backgroundIoScope.launch {
                    if (resolvedRecipients.isNotEmpty()) {
                        runCatching {
                            PushDispatcher.notifyNewMessage(
                                chatId = chatId,
                                messageId = messageRef.id,
                                senderId = senderId,
                                senderName = senderDisplay,
                                recipientUids = resolvedRecipients,
                                preview = preview,
                                isGroup = isGroupRoom,
                                groupName = roomGroupName,
                                mediaType = type.wireValue
                            )
                        }
                    }
                    // When Admin sends a direct message to any user, ensure chat_requests/{pairId}
                    // is auto-upserted as "accepted" so the recipient can reply back seamlessly.
                    val isAdminSender = ConnectionRepository.isCurrentUserAdmin(
                        AppPreloader.cachedCurrentUserProfile.value
                    ) || uid == com.example.admin.SuperAdminIdentity.SUPER_ADMIN_UID
                    if (isAdminSender && !isGroupRoom && resolvedRecipients.size == 1) {
                        runCatching {
                            ConnectionRepository(db).ensureAcceptedByAdmin(
                                adminUid = uid,
                                targetUid = resolvedRecipients.first()
                            )
                        }
                    }
                    if (type != MessageType.SYSTEM && type != MessageType.CALL_EVENT) {
                        com.example.notifications.UserActivityTracker.recordChatSent(
                            uid = senderId,
                            displayName = senderName.takeIf { it.isNotBlank() }
                        )
                    }
                    runCatching {
                        val statUpdates = mutableMapOf<String, Any>(
                            "totalMessagesSent" to FieldValue.increment(1L),
                            "lastSeen" to FieldValue.serverTimestamp()
                        )
                        if (type in setOf(MessageType.IMAGE, MessageType.VIDEO, MessageType.AUDIO, MessageType.FILE)) {
                            statUpdates["totalMediaUploaded"] = FieldValue.increment(mediaItemCount.toLong().coerceAtLeast(1L))
                        }
                        db.collection("users").document(uid).update(statUpdates).await()
                    }
                }
            }
            Result.success(messageRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(withPathContext(e, path))
        }
    }

    suspend fun togglePollVote(
        chatId: String,
        messageId: String,
        optionId: String,
        voterUid: String
    ): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val isDemoVoter = chatId == ChatSchemaConstants.buildDemoChatId(uid) &&
                voterUid == ChatSchemaConstants.DEMO_ARIA_UID
            check(uid == voterUid || isDemoVoter) { "Voter mismatch." }

            val messageRef = db.collection("chats")
                .document(chatId)
                .collection("messages")
                .document(messageId)

            db.runTransaction { transaction ->
                val snapshot = transaction.get(messageRef)
                val message = snapshot.toChatMessage()
                val poll = message.poll ?: throw IllegalStateException("Message is not a poll")
                if (message.deleted) return@runTransaction

                val alreadyVotedTarget = poll.options
                    .firstOrNull { it.id == optionId }
                    ?.votes
                    ?.contains(voterUid) == true

                val updatedOptions = poll.options.map { opt ->
                    val nextVotes = when {
                        opt.id == optionId && alreadyVotedTarget -> opt.votes.filterNot { it == voterUid }
                        opt.id == optionId -> (opt.votes + voterUid).distinct()
                        !poll.allowMultiple -> opt.votes.filterNot { it == voterUid }
                        else -> opt.votes
                    }
                    mapOf(
                        "id" to opt.id,
                        "text" to opt.text,
                        "votes" to nextVotes
                    )
                }

                val updatedPollMap = mapOf(
                    "question" to poll.question,
                    "allowMultiple" to poll.allowMultiple,
                    "options" to updatedOptions
                )
                transaction.update(messageRef, mapOf("poll" to updatedPollMap))
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForMe(
        chatId: String,
        messageId: String,
        uid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val path = "chats/$chatId/messages/$messageId"
        try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .update("deletedForUids", FieldValue.arrayUnion(uid))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteMessage(
        chatId: String,
        messageId: String,
        isLatestMessage: Boolean,
        deletedByAdminName: String? = null
    ): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            require(chatId.isNotBlank() && messageId.isNotBlank()) { "Invalid chat or message ID" }

            val messageRef = db.collection("chats")
                .document(chatId)
                .collection("messages")
                .document(messageId)

            val adminLabel = deletedByAdminName?.trim()?.takeIf { it.isNotBlank() }
            val displayText = if (adminLabel != null) {
                "This message was deleted by admin $adminLabel"
            } else {
                ChatSchemaConstants.DELETED_MESSAGE_TEXT
            }

            val msgUpdates = mutableMapOf<String, Any?>(
                "text" to displayText,
                "deleted" to true,
                "deletedForEveryone" to true,
                "mediaUrl" to null,
                "mediaUrls" to emptyList<String>(),
                "mediaItems" to emptyList<Any>(),
                "mediaThumbnailUrl" to "",
                "thumbnailUrl" to null,
                "poll" to null
            )
            if (adminLabel != null) {
                msgUpdates["deletedByAdminName"] = adminLabel
            }

            val batch = db.batch()
            batch.update(messageRef, msgUpdates)
            if (isLatestMessage) {
                val chatRef = db.collection("chats").document(chatId)
                batch.update(
                    chatRef,
                    mapOf("lastMessageText" to displayText)
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun forwardMessageToChat(
        targetChatId: String,
        sourceMessage: ChatMessage,
        senderProfile: UserProfile,
        targetParticipantIds: List<String>
    ): Result<String> {
        val resetPoll = sourceMessage.poll?.let { p ->
            p.copy(options = p.options.map { it.copy(votes = emptyList()) })
        }
        val resolvedItems = sourceMessage.resolvedMediaItems().takeIf { it.isNotEmpty() }
        val resolvedThumbnail = sourceMessage.mediaThumbnailUrl
            .ifBlank { sourceMessage.thumbnailUrl.orEmpty() }
            .takeIf { it.isNotBlank() }
        return sendRichMessage(
            chatId = targetChatId,
            senderId = senderProfile.uid,
            senderName = senderProfile.displayName.ifBlank { senderProfile.username.ifBlank { "Morgan User" } },
            type = sourceMessage.messageType,
            text = sourceMessage.text,
            mediaUrl = sourceMessage.mediaUrl,
            mediaUrls = sourceMessage.mediaUrls.takeIf { it.isNotEmpty() },
            mediaItems = resolvedItems,
            thumbnailUrl = resolvedThumbnail,
            mediaDurationMs = sourceMessage.mediaDurationMs.takeIf { it > 0L },
            fileName = sourceMessage.fileName,
            fileSize = sourceMessage.fileSize,
            durationSec = sourceMessage.durationSec,
            poll = resetPoll,
            replyTo = null,
            otherParticipantIds = targetParticipantIds,
            forwarded = true
        )
    }

    suspend fun toggleReaction(
        chatId: String,
        messageId: String,
        emoji: String,
        reactorUid: String
    ): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val isDemoReactor = chatId == ChatSchemaConstants.buildDemoChatId(uid) &&
                reactorUid == ChatSchemaConstants.DEMO_ARIA_UID
            check(uid == reactorUid || isDemoReactor) { "Reactor mismatch." }

            val messageRef = db.collection("chats")
                .document(chatId)
                .collection("messages")
                .document(messageId)

            db.runTransaction { transaction ->
                val snapshot = transaction.get(messageRef)
                val msg = snapshot.toChatMessage()
                if (msg.deleted) return@runTransaction

                val nextReactions = msg.reactions.mapValues { it.value.toMutableList() }.toMutableMap()
                if (emoji !in nextReactions && nextReactions.size >= 20) {
                    return@runTransaction
                }
                val voters = nextReactions.getOrPut(emoji) { mutableListOf() }
                if (reactorUid in voters) {
                    voters.remove(reactorUid)
                } else {
                    voters.add(reactorUid)
                }
                if (voters.isEmpty()) {
                    nextReactions.remove(emoji)
                }
                transaction.update(messageRef, mapOf("reactions" to nextReactions))
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun editMessage(
        chatId: String,
        messageId: String,
        newText: String,
        isLatestMessage: Boolean
    ): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            val trimmed = newText.trim()
            require(trimmed.isNotEmpty() && trimmed.length <= ChatSchemaConstants.MAX_MESSAGE_LENGTH) {
                "Edited message must be 1-${ChatSchemaConstants.MAX_MESSAGE_LENGTH} characters."
            }
            val messageRef = db.collection("chats")
                .document(chatId)
                .collection("messages")
                .document(messageId)

            val batch = db.batch()
            val nowMs = System.currentTimeMillis()
            batch.update(
                messageRef,
                mapOf(
                    "text" to trimmed,
                    "edited" to true,
                    "isEdited" to true,
                    "editedAt" to nowMs
                )
            )
            if (isLatestMessage) {
                val chatRef = db.collection("chats").document(chatId)
                batch.update(
                    chatRef,
                    mapOf(
                        "lastMessageText" to trimmed,
                        "lastMessage" to trimmed
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun pinMessage(
        chatId: String,
        messageId: String?,
        snippet: String?,
        senderName: String? = null,
        actorName: String? = null,
        isGroup: Boolean = false
    ): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            val chatRef = db.collection("chats").document(chatId)
            val safeMessageId = messageId?.trim()?.takeIf { it.isNotBlank() }
            val safeSnippet = if (safeMessageId != null) snippet?.take(180) else null
            val safeSender = if (safeMessageId != null) senderName?.take(60) else null
            chatRef.update(
                mapOf(
                    "pinnedMessageId" to safeMessageId,
                    "pinnedMessageText" to safeSnippet,
                    "pinnedMessageSender" to safeSender
                )
            ).await()
            if (isGroup && safeMessageId != null && !actorName.isNullOrBlank()) {
                sendSystemMessage(chatId, "${actorName.trim()} pinned a message", updateLastMessage = false)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun withPathContext(error: Exception, path: String): Exception {
        val msg = error.message.orEmpty()
        if (msg.contains(path)) return error
        val fsErr = unwrapFirestoreException(error)
        val detail = if (fsErr != null) {
            "${fsErr.code.name}: ${fsErr.message ?: msg}"
        } else {
            msg.ifBlank { error::class.java.simpleName }
        }
        return IllegalStateException("Firestore [$path] $detail", error)
    }

    private fun DocumentSnapshot.toUserProfile(): UserProfile {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawInterests = get("interests") as? List<*>
        val interests = rawInterests?.mapNotNull { it as? String }.orEmpty()
        val rawKeywords = get("searchKeywords") as? List<*>
        val searchKeywords = rawKeywords?.mapNotNull { it as? String }.orEmpty()
        return UserProfile(
            id = id,
            uid = safeString("uid", id).ifBlank { id },
            username = safeString("username"),
            displayName = safeString("displayName"),
            email = safeString("email"),
            authEmail = safeString("authEmail"),
            contactEmail = safeString("contactEmail"),
            phoneNumber = safeString("phoneNumber").ifBlank { safeString("phone") },
            phone = safeString("phone").ifBlank { safeString("phoneNumber") },
            dateOfBirth = safeString("dateOfBirth"),
            gender = safeString("gender"),
            accountSetupCompleted = safeBoolean("accountSetupCompleted") || safeBoolean("profileCompleted"),
            profileCompleted = safeBoolean("profileCompleted"),
            photoURL = safeString("photoURL"),
            bio = safeString("bio"),
            statusMessage = safeString("statusMessage"),
            city = safeString("city"),
            latitude = run {
                val locMap = runCatching { get("location") as? Map<*, *> }.getOrNull()
                val rawLat = (locMap?.get("lat") as? Number)?.toDouble()
                    ?: (runCatching { get("latitude") }.getOrNull() as? Number)?.toDouble()
                val rawLng = (locMap?.get("lng") as? Number)?.toDouble()
                    ?: (runCatching { get("longitude") }.getOrNull() as? Number)?.toDouble()
                if (LocationHelper.isValidCoordinate(rawLat, rawLng)) rawLat else null
            },
            longitude = run {
                val locMap = runCatching { get("location") as? Map<*, *> }.getOrNull()
                val rawLat = (locMap?.get("lat") as? Number)?.toDouble()
                    ?: (runCatching { get("latitude") }.getOrNull() as? Number)?.toDouble()
                val rawLng = (locMap?.get("lng") as? Number)?.toDouble()
                    ?: (runCatching { get("longitude") }.getOrNull() as? Number)?.toDouble()
                if (LocationHelper.isValidCoordinate(rawLat, rawLng)) rawLng else null
            },
            locationUpdatedAt = (runCatching { get("locationUpdatedAt") }.getOrNull() as? Number)?.toLong()?.takeIf { it > 0L },
            shareLocationConsent = runCatching { getBoolean("shareLocationConsent") }.getOrNull() == true,
            interests = interests,
            searchKeywords = searchKeywords,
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
            ludoStats = run {
                val rawStats = get("ludoStats") as? Map<*, *>
                val legacyPlayed = safeInt("ludoMatchesPlayed")
                val legacyWins = safeInt("ludoWins")
                LudoProfileStats(
                    gamesPlayed = maxOf((rawStats?.get("gamesPlayed") as? Number)?.toInt() ?: 0, legacyPlayed),
                    gamesWon = maxOf((rawStats?.get("gamesWon") as? Number)?.toInt() ?: 0, legacyWins),
                    totalCuts = (rawStats?.get("totalCuts") as? Number)?.toInt() ?: 0,
                    currentWinStreak = (rawStats?.get("currentWinStreak") as? Number)?.toInt() ?: 0,
                    bestWinStreak = (rawStats?.get("bestWinStreak") as? Number)?.toInt() ?: 0,
                    lastRecordedMatchId = rawStats?.get("lastRecordedMatchId")?.toString().orEmpty()
                )
            },
            chessStats = run {
                val rawChess = get("chessStats") as? Map<*, *>
                if (rawChess == null) {
                    ChessProfileStats()
                } else {
                    val rawRecent = rawChess["recentMatches"] as? List<*>
                    val recent = rawRecent?.mapNotNull { item ->
                        val m = item as? Map<*, *> ?: return@mapNotNull null
                        ChessMatchSummary(
                            matchId = m["matchId"]?.toString().orEmpty(),
                            opponentUid = m["opponentUid"]?.toString().orEmpty(),
                            opponentName = m["opponentName"]?.toString().orEmpty(),
                            result = m["result"]?.toString().orEmpty().ifBlank { "DRAW" },
                            reason = m["reason"]?.toString().orEmpty(),
                            mySide = m["mySide"]?.toString().orEmpty().ifBlank { "WHITE" },
                            timeControl = m["timeControl"]?.toString().orEmpty().ifBlank { "5 min" },
                            accuracyPercent = (m["accuracyPercent"] as? Number)?.toInt() ?: 0,
                            opponentAccuracyPercent = (m["opponentAccuracyPercent"] as? Number)?.toInt() ?: 0,
                            brilliantMoves = (m["brilliantMoves"] as? Number)?.toInt() ?: 0,
                            greatMoves = (m["greatMoves"] as? Number)?.toInt() ?: 0,
                            bestMoves = (m["bestMoves"] as? Number)?.toInt() ?: 0,
                            goodMoves = (m["goodMoves"] as? Number)?.toInt() ?: 0,
                            inaccuracies = (m["inaccuracies"] as? Number)?.toInt() ?: 0,
                            mistakes = (m["mistakes"] as? Number)?.toInt() ?: 0,
                            misses = (m["misses"] as? Number)?.toInt() ?: 0,
                            blunders = (m["blunders"] as? Number)?.toInt() ?: 0,
                            avgCentipawnLoss = (m["avgCentipawnLoss"] as? Number)?.toInt() ?: 0,
                            openingEco = m["openingEco"]?.toString().orEmpty(),
                            openingName = m["openingName"]?.toString().orEmpty(),
                            analysisSource = m["analysisSource"]?.toString().orEmpty(),
                            ratingDeviationAfter = (m["ratingDeviationAfter"] as? Number)?.toDouble() ?: 350.0,
                            eloDelta = (m["eloDelta"] as? Number)?.toInt() ?: 0,
                            eloAfter = (m["eloAfter"] as? Number)?.toInt() ?: 1000,
                            moveCount = (m["moveCount"] as? Number)?.toInt() ?: 0,
                            movesSan = (m["movesSan"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty().take(160),
                            evalCurveWhiteWinPct = (m["evalCurveWhiteWinPct"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty().take(161),
                            playedAtMs = (m["playedAtMs"] as? Number)?.toLong() ?: 0L
                        )
                    }.orEmpty().take(10)
                    val gamesPlayed = (rawChess["gamesPlayed"] as? Number)?.toInt() ?: 0
                    val eloVal = ((rawChess["eloRating"] as? Number)?.toInt() ?: 1000).coerceAtLeast(100)
                    val totalAcc = (rawChess["totalAccuracySum"] as? Number)?.toInt() ?: 0
                    val avgAcc = (rawChess["avgAccuracyPercent"] as? Number)?.toInt()
                        ?: if (gamesPlayed > 0) (totalAcc / gamesPlayed).coerceIn(0, 100) else 0
                    ChessProfileStats(
                        eloRating = eloVal,
                        ratingDeviation = ((rawChess["ratingDeviation"] as? Number)?.toDouble() ?: 350.0).coerceIn(30.0, 350.0),
                        ratingVolatility = ((rawChess["ratingVolatility"] as? Number)?.toDouble() ?: 0.06).coerceIn(0.01, 0.15),
                        peakElo = ((rawChess["peakElo"] as? Number)?.toInt() ?: eloVal).coerceAtLeast(eloVal),
                        gamesPlayed = gamesPlayed,
                        wins = (rawChess["wins"] as? Number)?.toInt() ?: 0,
                        draws = (rawChess["draws"] as? Number)?.toInt() ?: 0,
                        losses = (rawChess["losses"] as? Number)?.toInt() ?: 0,
                        avgAccuracyPercent = avgAcc.coerceIn(0, 100),
                        totalAccuracySum = totalAcc.coerceAtLeast(0),
                        avgCentipawnLoss = (rawChess["avgCentipawnLoss"] as? Number)?.toInt() ?: 0,
                        brilliantMoves = (rawChess["brilliantMoves"] as? Number)?.toInt() ?: 0,
                        greatMoves = (rawChess["greatMoves"] as? Number)?.toInt() ?: 0,
                        bestMoves = (rawChess["bestMoves"] as? Number)?.toInt() ?: 0,
                        inaccuracies = (rawChess["inaccuracies"] as? Number)?.toInt() ?: 0,
                        mistakes = (rawChess["mistakes"] as? Number)?.toInt() ?: 0,
                        misses = (rawChess["misses"] as? Number)?.toInt() ?: 0,
                        blunders = (rawChess["blunders"] as? Number)?.toInt() ?: 0,
                        lastRecordedMatchId = rawChess["lastRecordedMatchId"]?.toString().orEmpty(),
                        recentMatches = recent
                    )
                }
            },
            strikePitchStats = run {
                val rawSp = get("strikePitchStats") as? Map<*, *>
                if (rawSp == null) {
                    StrikePitchProfileStats()
                } else {
                    val rawRecent = rawSp["recentMatches"] as? List<*>
                    val recent = rawRecent?.mapNotNull { item ->
                        val m = item as? Map<*, *> ?: return@mapNotNull null
                        StrikePitchMatchSummary(
                            matchId = m["matchId"]?.toString().orEmpty(),
                            opponentName = m["opponentName"]?.toString().orEmpty(),
                            result = m["result"]?.toString().orEmpty().ifBlank { "WIN" },
                            myScore = (m["myScore"] as? Number)?.toInt() ?: 0,
                            opponentScore = (m["opponentScore"] as? Number)?.toInt() ?: 0,
                            shots = (m["shots"] as? Number)?.toInt() ?: 0,
                            saves = (m["saves"] as? Number)?.toInt() ?: 0,
                            stadium = m["stadium"]?.toString().orEmpty(),
                            formatBadge = (m["formatBadge"] ?: m["format"])?.toString().orEmpty().ifBlank { "FT5" },
                            isOnline = (m["isOnline"] as? Boolean) ?: false,
                            playedAtMs = (m["playedAtMs"] as? Number)?.toLong() ?: 0L
                        )
                    }.orEmpty().take(10)
                    StrikePitchProfileStats(
                        gamesPlayed = (rawSp["gamesPlayed"] as? Number)?.toInt() ?: 0,
                        wins = (rawSp["wins"] as? Number)?.toInt() ?: 0,
                        losses = (rawSp["losses"] as? Number)?.toInt() ?: 0,
                        goalsScored = (rawSp["goalsScored"] as? Number)?.toInt() ?: 0,
                        goalsConceded = (rawSp["goalsConceded"] as? Number)?.toInt() ?: 0,
                        totalShots = (rawSp["totalShots"] as? Number)?.toInt() ?: 0,
                        totalSaves = (rawSp["totalSaves"] as? Number)?.toInt() ?: 0,
                        currentWinStreak = (rawSp["currentWinStreak"] as? Number)?.toInt() ?: 0,
                        bestWinStreak = (rawSp["bestWinStreak"] as? Number)?.toInt() ?: 0,
                        lastRecordedMatchId = rawSp["lastRecordedMatchId"]?.toString().orEmpty(),
                        recentMatches = recent
                    )
                }
            },
            role = safeString("role"),
            isAdmin = safeBoolean("isAdmin"),
            isSuperAdmin = safeBoolean("isSuperAdmin"),
            hiddenFromWorld = safeBoolean("hiddenFromWorld"),
            showInWorld = if (contains("showInWorld")) safeBoolean("showInWorld") else true,
            hasPasswordLinked = safeBoolean("hasPasswordLinked"),
            fcmToken = safeString("fcmToken"),
            fcmTokens = (get("fcmTokens") as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() }.orEmpty(),
            blockedUids = (get("blockedUids") as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() }.orEmpty(),
            blockedBy = (get("blockedBy") as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() }.orEmpty(),
            followersCount = safeInt("followersCount").coerceAtLeast(0),
            followingCount = safeInt("followingCount").coerceAtLeast(0)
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

    private fun DocumentSnapshot.toUserSessionLog(): UserSessionLog {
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

    private fun DocumentSnapshot.toChatRoom(): ChatRoom {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawIds = get("participantIds") as? List<*>
        val participantIds = rawIds?.mapNotNull { it as? String }.orEmpty()

        val rawInfo = get("participantInfo") as? Map<*, *>
        val participantInfo = buildMap {
            rawInfo?.forEach { (k, v) ->
                val uidKey = k as? String ?: return@forEach
                val entry = v as? Map<*, *> ?: return@forEach
                val name = entry["displayName"] as? String ?: ""
                val photo = entry["photoURL"] as? String ?: ""
                val uname = entry["username"] as? String ?: ""
                put(uidKey, ParticipantSummary(displayName = name, photoURL = photo, username = uname))
            }
        }

        val rawLastRead = get("lastReadAt") as? Map<*, *>
        val lastReadAt = buildMap {
            rawLastRead?.forEach { (k, v) ->
                val uidKey = k as? String ?: return@forEach
                val ts = (v as? Timestamp) ?: (v as? Number)?.toLong()?.takeIf { it > 0L }?.let { Timestamp(java.util.Date(it)) } ?: return@forEach
                put(uidKey, ts)
            }
        }

        val rawLastDelivered = get("lastDeliveredAt") as? Map<*, *>
        val lastDeliveredAt = buildMap {
            rawLastDelivered?.forEach { (k, v) ->
                val uidKey = k as? String ?: return@forEach
                val ts = (v as? Timestamp) ?: (v as? Number)?.toLong()?.takeIf { it > 0L }?.let { Timestamp(java.util.Date(it)) } ?: return@forEach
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

        val rawAdmins = get("adminIds") as? List<*>
        val adminIds = rawAdmins?.mapNotNull { it as? String }.orEmpty()
        val rawMuted = get("mutedBy") as? List<*>
        val mutedBy = rawMuted?.mapNotNull { it as? String }.orEmpty()
        val clearedAtBy = safeLongMap("clearedAtBy")
        val deliveryCursors = safeLongMap("deliveryCursors")
        val readCursors = safeLongMap("readCursors")

        val serverLastMessageTsMs = safeTimestamp(
            "lastMessageAt",
            DocumentSnapshot.ServerTimestampBehavior.NONE
        )?.toDate()?.time ?: 0L
        val resolvedUpdatedAtMs = safeTimestamp("updatedAt", behavior)?.toDate()?.time ?: 0L

        return ChatRoom(
            id = id,
            isGroup = safeBoolean("isGroup"),
            groupName = safeNullableString("groupName"),
            groupDescription = safeString("groupDescription"),
            groupIconUrl = safeString("groupIconUrl"),
            createdBy = safeString("createdBy"),
            adminIds = adminIds,
            onlyAdminsCanSend = safeBoolean("onlyAdminsCanSend"),
            onlyAdminsCanEditInfo = safeBoolean("onlyAdminsCanEditInfo"),
            onlyAdminsCanAddMembers = safeBoolean("onlyAdminsCanAddMembers"),
            participantIds = participantIds,
            participantInfo = participantInfo,
            lastMessageText = safeString("lastMessageText"),
            lastMessageSenderId = safeString("lastMessageSenderId"),
            lastMessageStatus = safeString("lastMessageStatus", "sent").ifBlank { "sent" },
            lastMessageAt = safeTimestamp("lastMessageAt", behavior),
            createdAt = safeTimestamp("createdAt", behavior),
            pinnedMessageId = safeNullableString("pinnedMessageId"),
            pinnedMessageText = safeNullableString("pinnedMessageText"),
            pinnedMessageSender = safeNullableString("pinnedMessageSender"),
            lastReadAt = lastReadAt,
            lastDeliveredAt = lastDeliveredAt,
            unreadCount = unreadCount,
            deliveryCursors = deliveryCursors,
            readCursors = readCursors,
            mutedBy = mutedBy,
            clearedAtBy = clearedAtBy,
            deletedForEveryone = safeBoolean("deletedForEveryone"),
            lastMessageTimestampMs = serverLastMessageTsMs,
            updatedAtMs = resolvedUpdatedAtMs
        )
    }

    private fun DocumentSnapshot.toChatMessage(currentUid: String = ""): ChatMessage {
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val rawReply = get("replyTo") as? Map<*, *>
        val replyPreview = rawReply?.let { map ->
            val msgId = map["messageId"] as? String ?: ""
            val senderName = map["senderName"] as? String ?: ""
            val snippet = map["textSnippet"] as? String ?: ""
            val replySenderId = map["senderId"] as? String ?: ""
            if (msgId.isNotBlank()) {
                ReplyPreview(
                    messageId = msgId,
                    senderName = senderName,
                    textSnippet = snippet,
                    senderId = replySenderId
                )
            } else {
                null
            }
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

        val rawMediaUrls = get("mediaUrls") as? List<*>
        val mediaUrls = rawMediaUrls?.mapNotNull { it as? String }.orEmpty()
        val rawMediaItems = get("mediaItems") as? List<*>
        val mediaItems = rawMediaItems?.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val url = (map["url"] as? String).orEmpty()
            if (url.isBlank()) return@mapNotNull null
            MediaItem(
                url = url,
                thumbnailUrl = (map["thumbnailUrl"] as? String).orEmpty(),
                type = (map["type"] as? String)?.ifBlank { "image" } ?: "image",
                width = (map["width"] as? Number)?.toInt() ?: 0,
                height = (map["height"] as? Number)?.toInt() ?: 0,
                durationMs = (map["durationMs"] as? Number)?.toLong() ?: 0L
            )
        }.orEmpty()

        val rawReactions = get("reactions") as? Map<*, *>
        val reactions = buildMap {
            rawReactions?.forEach { (k, v) ->
                val emoji = k as? String ?: return@forEach
                val voters = (v as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                if (voters.isNotEmpty()) put(emoji, voters)
            }
        }

        val rawDeletedForUids = get("deletedForUids") as? List<*>
        val deletedForUids = rawDeletedForUids?.mapNotNull { it as? String }.orEmpty()
        val rawMentions = get("mentions") as? List<*>
        val mentions = rawMentions?.mapNotNull { it as? String }.orEmpty()
        val deliveredTo = safeLongMap("deliveredTo")
        val readBy = safeLongMap("readBy")
        val status = safeString("status", "sent").ifBlank { "sent" }
        val deliveredAt = safeNullableLong("deliveredAt")
            ?: safeTimestamp("deliveredAt", DocumentSnapshot.ServerTimestampBehavior.NONE)?.toDate()?.time
        val readAt = safeNullableLong("readAt")
            ?: safeTimestamp("readAt", DocumentSnapshot.ServerTimestampBehavior.NONE)?.toDate()?.time

        val exactServerTsMs = safeTimestamp(
            "createdAt",
            DocumentSnapshot.ServerTimestampBehavior.NONE
        )?.toDate()?.time ?: 0L

        val senderId = safeString("senderId")
        val hasPendingLocalWrite = runCatching { metadata.hasPendingWrites() }.getOrDefault(false)
        val isIncomingFromOther = currentUid.isNotBlank() && senderId.isNotBlank() && senderId != currentUid
        // Only treat an outgoing document as a pending local send before the server assigns `createdAt`.
        // Incoming messages and already-committed messages with local receipt/reaction writes
        // must NEVER flag SENDING or render a pending clock icon.
        val isPendingInitialSend = !isIncomingFromOther && hasPendingLocalWrite && exactServerTsMs == 0L
        val resolvedDeliveryStatus = when {
            isPendingInitialSend -> MessageDeliveryStatus.SENDING
            status.equals("read", ignoreCase = true) || status.equals("seen", ignoreCase = true) -> MessageDeliveryStatus.SEEN
            status.equals("delivered", ignoreCase = true) -> MessageDeliveryStatus.DELIVERED
            else -> MessageDeliveryStatus.SENT
        }

        return ChatMessage(
            id = id,
            senderId = senderId,
            senderName = safeString("senderName"),
            type = safeString("type", MessageType.TEXT.wireValue).ifBlank { MessageType.TEXT.wireValue },
            text = safeString("text"),
            mediaUrl = safeNullableString("mediaUrl"),
            mediaUrls = mediaUrls,
            mediaItems = mediaItems,
            thumbnailUrl = safeNullableString("thumbnailUrl"),
            mediaThumbnailUrl = safeString("mediaThumbnailUrl"),
            mediaDurationMs = safeNullableLong("mediaDurationMs") ?: 0L,
            albumId = safeString("albumId"),
            fileName = safeNullableString("fileName"),
            fileSize = safeNullableLong("fileSize"),
            durationSec = safeNullableLong("durationSec"),
            poll = pollData,
            gameType = safeString("gameType"),
            roomCode = safeString("roomCode"),
            roomId = safeString("roomId"),
            hostUid = safeString("hostUid"),
            metaLabel = safeString("metaLabel"),
            reactions = reactions,
            edited = safeBoolean("edited") || safeBoolean("isEdited"),
            editedAt = safeNullableLong("editedAt")
                ?: safeTimestamp("editedAt", DocumentSnapshot.ServerTimestampBehavior.NONE)?.toDate()?.time,
            createdAt = safeTimestamp("createdAt", behavior),
            replyTo = replyPreview,
            deleted = safeBoolean("deleted"),
            deletedForEveryone = safeBoolean("deletedForEveryone"),
            deletedByAdminName = safeNullableString("deletedByAdminName"),
            deletedForUids = deletedForUids,
            forwarded = safeBoolean("forwarded"),
            mentions = mentions,
            status = status,
            deliveredAt = deliveredAt,
            readAt = readAt,
            deliveredTo = deliveredTo,
            readBy = readBy,
            storageKey = safeNullableString("storageKey"),
            thumbStorageKey = safeNullableString("thumbStorageKey"),
            facing = safeNullableString("facing"),
            clientTempId = safeNullableString("clientTempId"),
            callId = safeNullableString("callId"),
            callType = safeNullableString("callType"),
            callState = safeNullableString("callState"),
            callDurationMs = safeNullableLong("callDurationMs"),
            isPendingLocal = isPendingInitialSend,
            deliveryStatus = resolvedDeliveryStatus,
            serverTimestampMs = exactServerTsMs
        )
    }

    /**
     * Writes an idempotent call-log bubble (`chats/{chatId}/messages/call_event_{callId}`) so
     * caller and callee finishing a call never produce duplicate timeline entries.
     */
    suspend fun sendCallEventMessage(
        chatId: String,
        callId: String,
        callerUid: String,
        callerName: String,
        calleeUid: String,
        callType: String,
        callState: String,
        durationMs: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanChatId = chatId.trim()
            val cleanCallId = callId.trim().replace(Regex("[^A-Za-z0-9_-]"), "")
            if (cleanChatId.isBlank() || cleanCallId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Missing chatId or callId"))
            }
            val uid = requireUserId()
            val docId = "call_event_$cleanCallId"
            val msgRef = db.collection("chats").document(cleanChatId).collection("messages").document(docId)
            val existing = runCatching { msgRef.get().await() }.getOrNull()
            if (existing != null && existing.exists()) {
                return@withContext Result.success(docId)
            }
            val isVideo = callType.equals("video", ignoreCase = true)
            val label = if (isVideo) "Video call" else "Voice call"
            val normState = callState.trim().uppercase()
            val durSec = ((durationMs.coerceAtLeast(0L) + 500L) / 1000L).toInt()
            val summary = when (normState) {
                "MISSED" -> "Missed ${label.lowercase()}"
                "DECLINED" -> "Declined ${label.lowercase()}"
                "BUSY" -> "Busy • ${label.lowercase()}"
                "ENDED" -> if (durSec > 0) "$label • ${ChatSchemaConstants.formatDuration(durSec)}" else label
                else -> label
            }
            val payload = mapOf<String, Any?>(
                "senderId" to uid,
                "senderName" to callerName.take(ChatSchemaConstants.MAX_DISPLAY_NAME_LENGTH).ifBlank { "Morgan User" },
                "type" to MessageType.CALL_EVENT.wireValue,
                "text" to summary,
                "callId" to cleanCallId,
                "callType" to if (isVideo) "video" else "voice",
                "callState" to normState,
                "callDurationMs" to durationMs.coerceIn(0L, 86_400_000L),
                "hostUid" to callerUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "deleted" to false,
                "deletedForEveryone" to false,
                "status" to "sent",
                "deliveredTo" to emptyMap<String, Long>(),
                "readBy" to emptyMap<String, Long>()
            )
            val chatUpdates = mutableMapOf<String, Any>(
                "lastMessageText" to summary,
                "lastMessageSenderId" to uid,
                "lastMessageStatus" to "sent",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCount.$uid" to 0
            )
            val peerUid = if (uid == callerUid) calleeUid else callerUid
            if (peerUid.isNotBlank() && peerUid != uid && normState == "MISSED") {
                chatUpdates["unreadCount.$peerUid"] = FieldValue.increment(1L)
            }
            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(db.collection("chats").document(cleanChatId), chatUpdates)
            batch.commit().await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "sendCallEventMessage failed for $callId: ${e.message}")
            Result.failure(e)
        }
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

    // --- Block / Unblock / Report User & Shared Media ---

    suspend fun isBlockedBetween(myUid: String, otherUid: String): Boolean {
        val cleanMe = myUid.trim()
        val cleanOther = otherUid.trim()
        if (cleanMe.isBlank() || cleanOther.isBlank() || cleanMe == cleanOther) return false

        val cachedMe = AppPreloader.cachedCurrentUserProfile.value
        if (cachedMe != null && (cachedMe.uid == cleanMe || cachedMe.id == cleanMe)) {
            if (cleanOther in cachedMe.blockedUids || cleanOther in cachedMe.blockedBy) return true
        }
        val cachedOther = AppPreloader.usersById.value[cleanOther]
        if (cachedOther != null && cleanMe in cachedOther.blockedUids) return true

        val meSnap = runCatching { db.collection("users").document(cleanMe).get().await() }.getOrNull()
        val myBlocked = (meSnap?.get("blockedUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        if (cleanOther in myBlocked) return true

        val otherSnap = runCatching { db.collection("users").document(cleanOther).get().await() }.getOrNull()
        val theirBlocked = (otherSnap?.get("blockedUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        return cleanMe in theirBlocked
    }

    suspend fun blockUser(
        myUid: String,
        targetUid: String,
        actorUsername: String = "",
        targetUsername: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanMe = myUid.trim()
        val cleanTarget = targetUid.trim()
        if (cleanMe.isBlank() || cleanTarget.isBlank() || cleanMe == cleanTarget) {
            return@withContext Result.failure(IllegalArgumentException("Invalid user to block"))
        }
        try {
            val uid = requireUserId()
            check(uid == cleanMe) { "Unauthorized block write" }
            db.collection("users").document(cleanMe)
                .set(
                    mapOf(
                        "blockedUids" to FieldValue.arrayUnion(cleanTarget),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "USER_BLOCKED",
                actorUid = cleanMe,
                actorUsername = actorUsername,
                summary = "@${actorUsername.ifBlank { cleanMe.take(8) }} blocked @${targetUsername.ifBlank { cleanTarget.take(8) }}",
                details = mapOf("targetUid" to cleanTarget, "targetUsername" to targetUsername)
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unblockUser(
        myUid: String,
        targetUid: String,
        actorUsername: String = "",
        targetUsername: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanMe = myUid.trim()
        val cleanTarget = targetUid.trim()
        if (cleanMe.isBlank() || cleanTarget.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid user to unblock"))
        }
        try {
            val uid = requireUserId()
            check(uid == cleanMe) { "Unauthorized unblock write" }
            db.collection("users").document(cleanMe)
                .set(
                    mapOf(
                        "blockedUids" to FieldValue.arrayRemove(cleanTarget),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_CHAT,
                action = "USER_UNBLOCKED",
                actorUid = cleanMe,
                actorUsername = actorUsername,
                summary = "@${actorUsername.ifBlank { cleanMe.take(8) }} unblocked @${targetUsername.ifBlank { cleanTarget.take(8) }}",
                details = mapOf("targetUid" to cleanTarget, "targetUsername" to targetUsername)
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reportUser(
        reporterUid: String,
        reporterUsername: String,
        targetUid: String,
        targetUsername: String,
        reason: String,
        note: String = "",
        chatId: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanReporter = reporterUid.trim()
        val cleanTarget = targetUid.trim()
        if (cleanReporter.isBlank() || cleanTarget.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid report target"))
        }
        try {
            val uid = requireUserId()
            check(uid == cleanReporter) { "Unauthorized report write" }
            val reportRef = db.collection("reports").document()
            val cleanReason = reason.trim().ifBlank { "Other" }.take(60)
            val cleanNote = note.trim().take(500)
            val payload = mapOf(
                "reportId" to reportRef.id,
                "reporterUid" to cleanReporter,
                "reporterUsername" to reporterUsername.trim(),
                "targetUid" to cleanTarget,
                "targetUsername" to targetUsername.trim(),
                "reason" to cleanReason,
                "note" to cleanNote,
                "chatId" to chatId.trim(),
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
                "createdAtMs" to System.currentTimeMillis()
            )
            reportRef.set(payload).await()
            AppAuditLogger.log(
                category = AppAuditLogger.CAT_ADMIN,
                action = "USER_REPORTED",
                actorUid = cleanReporter,
                actorUsername = reporterUsername,
                summary = "@${reporterUsername.ifBlank { cleanReporter.take(8) }} reported @${targetUsername.ifBlank { cleanTarget.take(8) }} ($cleanReason)",
                details = mapOf(
                    "reportId" to reportRef.id,
                    "targetUid" to cleanTarget,
                    "reason" to cleanReason,
                    "note" to cleanNote
                )
            )
            Result.success(reportRef.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun isVisualSharedMediaMessage(msg: ChatMessage): Boolean {
        if (msg.isDeletedEffective) return false
        return when (msg.messageType) {
            MessageType.IMAGE, MessageType.VIDEO, MessageType.VIDEO_NOTE -> msg.resolvedMediaItems().isNotEmpty()
            MessageType.TEXT -> msg.mediaItems.any { it.url.isNotBlank() }
            else -> false
        }
    }

    suspend fun fetchChatMediaMessages(chatId: String, limit: Long = 300L): List<ChatMessage> = withContext(Dispatchers.IO) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return@withContext emptyList()
        val targetMediaCount = limit.toInt().coerceIn(30, 500)
        val cached = AppPreloader.cachedMessagesByChatId.value[cleanChatId]
            .orEmpty()
            .filter(::isVisualSharedMediaMessage)
        val remoteCollected = ArrayList<ChatMessage>(minOf(targetMediaCount, 128))
        runCatching {
            val pageSize = 100L
            val maxPages = 15 // Scans up to 1,500 newest messages using automatic single-field createdAt index
            var lastDoc: DocumentSnapshot? = null
            var pagesScanned = 0
            while (pagesScanned < maxPages && remoteCollected.size < targetMediaCount) {
                var query: Query = db.collection("chats")
                    .document(cleanChatId)
                    .collection("messages")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(pageSize)
                if (lastDoc != null) {
                    query = query.startAfter(lastDoc)
                }
                val snap = query.get().await()
                if (snap.isEmpty) break
                for (doc in snap.documents) {
                    val msg = runCatching { doc.toChatMessage() }.getOrNull() ?: continue
                    if (isVisualSharedMediaMessage(msg)) {
                        remoteCollected.add(msg)
                        if (remoteCollected.size >= targetMediaCount) break
                    }
                }
                if (snap.size() < pageSize) break
                lastDoc = snap.documents.lastOrNull()
                pagesScanned++
            }
        }
        val mergedById = LinkedHashMap<String, ChatMessage>()
        remoteCollected.forEach { if (it.id.isNotBlank()) mergedById[it.id] = it }
        cached.forEach { msg ->
            if (msg.id.isNotBlank() && !mergedById.containsKey(msg.id)) {
                mergedById[msg.id] = msg
            }
        }
        mergedById.values
            .sortedByDescending { it.serverTimestampMs }
            .take(targetMediaCount)
    }

    suspend fun fetchUsersByIds(uids: List<String>): List<UserProfile> = withContext(Dispatchers.IO) {
        val cleanIds = uids.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(50)
        if (cleanIds.isEmpty()) return@withContext emptyList()
        val preloaded = AppPreloader.usersById.value
        cleanIds.mapNotNull { targetUid ->
            val remote = runCatching {
                val snap = db.collection("users").document(targetUid).get().await()
                if (snap.exists()) snap.toUserProfile() else null
            }.getOrNull()
            remote ?: preloaded[targetUid] ?: UserProfile(
                id = targetUid,
                uid = targetUid,
                displayName = "Morgan User",
                username = targetUid.take(8)
            )
        }
    }

    /**
     * Shares a completed Music Vault Game Recording inside any DM or Group chat by Vault reference
     * (zero re-upload, zero re-compression, zero file-size or duration cap).
     */
    suspend fun sendVaultRecordingMessage(
        chatId: String,
        senderId: String,
        senderName: String,
        recording: com.example.audio.VaultRecordingItem,
        otherParticipantIds: List<String> = emptyList()
    ): Result<String> {
        val storageKey = if (recording.storageProvider.equals("supabase", ignoreCase = true)) {
            "supabase:${recording.storagePath}"
        } else {
            recording.storagePath
        }
        val recorderLabel = recording.recordedByUsername.ifBlank { "member" }
        val metaLabel = "${recording.id}|${recording.qualityLabel}|$recorderLabel".take(40)
        val ext = recording.fileExtension.ifBlank { "m4a" }
        return sendRichMessage(
            chatId = chatId,
            senderId = senderId,
            senderName = senderName,
            type = MessageType.VAULT_RECORDING,
            text = recording.title.ifBlank { "Game Recording" },
            mediaUrl = recording.audioUrl,
            mediaDurationMs = recording.durationMs,
            fileName = "${recording.title.ifBlank { "recording" }}.$ext",
            fileSize = recording.fileSizeBytes,
            durationSec = (recording.durationMs / 1000L).coerceAtLeast(1L),
            otherParticipantIds = otherParticipantIds,
            gameType = recording.gameType,
            roomCode = recording.roomCode,
            roomId = recording.matchId,
            metaLabel = metaLabel,
            storageKey = storageKey
        )
    }

    internal fun parseUserProfileSnapshot(doc: DocumentSnapshot): UserProfile = doc.toUserProfile()
    internal fun parseChatRoomSnapshot(doc: DocumentSnapshot): ChatRoom = doc.toChatRoom()
    internal fun parseChatMessageSnapshot(doc: DocumentSnapshot): ChatMessage = doc.toChatMessage()
}
