package com.example.admin

import android.content.Context
import com.example.data.ActivityLogEntry
import com.example.data.FirebaseProvider
import com.example.data.UserPrivateDetails
import com.example.data.UserProfile
import com.example.data.UserSessionLog
import com.example.data.WorldUsersPage
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class AdminLogsPage(
    val logs: List<ActivityLogEntry>,
    val lastVisible: DocumentSnapshot?,
    val hasMore: Boolean
)

data class AdminUserInspection(
    val profile: UserProfile,
    val privateDetails: UserPrivateDetails?,
    val sessions: List<UserSessionLog>,
    val recentLogs: List<ActivityLogEntry>
)

/**
 * Admin-only Firestore reader powering the Live Logs and Users Data tabs in [AdminPanelScreen].
 * Strictly guarded by Firestore Security Rules (`isAdmin()`).
 */
class AdminInspectorRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseProvider.getFirestore(context.applicationContext).getOrThrow()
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
            val baseQuery = db.collection("users")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(pageSize)
            val snapshot = if (startAfter != null) {
                baseQuery.startAfter(startAfter).get().await()
            } else {
                baseQuery.get().await()
            }
            val docs = snapshot.documents
            Result.success(
                WorldUsersPage(
                    users = docs.map { it.toAdminUserProfile() },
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
                    .limit(20)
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
            isAdmin = getBoolean("isAdmin") ?: false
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
}
