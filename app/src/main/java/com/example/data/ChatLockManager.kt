package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.annotation.Keep
import com.example.admin.SuperAdminIdentity
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom

const val MORGAN_ADMIN_UID = SuperAdminIdentity.SUPER_ADMIN_UID

enum class PinFlowMode {
    SET_NEW,
    CONFIRM_NEW,
    UNLOCK,
    VERIFY_FOR_CHANGE,
    CHANGE_NEW,
    CHANGE_CONFIRM,
    VERIFY_FOR_DELETE
}

@Keep
@IgnoreExtraProperties
data class ChatLockDoc(
    val chatId: String = "",
    val ownerUid: String = "",
    @get:PropertyName("isLocked")
    @set:PropertyName("isLocked")
    var isLocked: Boolean = false,
    val salt: String = "",
    val pinHash: String = "",
    val failedAttempts: Int = 0,
    val lockedUntilMs: Long = 0L
)

sealed class VerifyPinResult {
    data object Success : VerifyPinResult()
    data class WrongPin(val attemptsRemaining: Int) : VerifyPinResult()
    data class Cooldown(val lockedUntilMs: Long, val remainingSeconds: Int) : VerifyPinResult()
    data class NotLocked(val chatId: String) : VerifyPinResult()
    data class Error(val message: String) : VerifyPinResult()
}

/**
 * Per-user, salted SHA-256 4-digit PIN Chat Lock manager backed by the named Firestore database
 * (`users/{ownerUid}/chatLocks/{chatId}`).
 *
 * Security invariants:
 * - Zero plaintext PINs are ever stored in Firestore or SharedPreferences.
 * - Zero `pinHash` / `salt` values are ever stored locally or on shared `chats/{chatId}` docs.
 * - Local SharedPreferences mirrors ONLY `Set<String>` of locked `chatId`s for frame-0 masking
 *   and background push notification masking.
 * - Unlocked chat IDs live strictly in memory (`sessionUnlockedChatIds`) and clear when leaving
 *   the conversation OR when the app enters the background (`onStop`).
 * - Admin (`MORGAN_ADMIN_UID`) can bypass any user's lock view and remove a lock for recovery.
 */
object ChatLockManager {
    private const val TAG = "ChatLockManager"
    private const val COLLECTION_LOCKS = "chatLocks"
    private const val PREFS_NAME = "morgan_chat_lock_mirror"
    private const val KEY_PREFIX = "locked_ids_"
    private const val SALT_BYTES = 16

    const val PIN_LENGTH = 4
    const val MAX_FAILED_ATTEMPTS = 5
    const val COOLDOWN_MS = 30_000L

    private val secureRandom = SecureRandom()

    private var listenerRegistration: ListenerRegistration? = null
    private var observedUid: String? = null

    private val _lockedChatIds = MutableStateFlow<Set<String>>(emptySet())
    val lockedChatIds: StateFlow<Set<String>> = _lockedChatIds.asStateFlow()

    private val _sessionUnlockedChatIds = MutableStateFlow<Set<String>>(emptySet())
    val sessionUnlockedChatIds: StateFlow<Set<String>> = _sessionUnlockedChatIds.asStateFlow()

    fun isCurrentUserAdmin(): Boolean =
        FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid == MORGAN_ADMIN_UID

    fun startObserving(context: Context, uid: String?) {
        val cleanUid = uid?.trim().orEmpty()
        if (cleanUid.isBlank()) {
            stopObserving()
            return
        }
        val appCtx = context.applicationContext
        if (observedUid == cleanUid && listenerRegistration != null) return

        stopObserving()
        observedUid = cleanUid

        // Hydrate lightweight boolean mirror synchronously for flicker-free first frame
        val cached = readLocalMirror(appCtx, cleanUid)
        _lockedChatIds.value = cached

        val db = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return
        listenerRegistration = db.collection("users")
            .document(cleanUid)
            .collection(COLLECTION_LOCKS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "chatLocks listener error: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                val activeIds = HashSet<String>(snapshot.size())
                for (doc in snapshot.documents) {
                    val locked = doc.getBoolean("isLocked") == true
                    val hasHash = !doc.getString("pinHash").isNullOrBlank()
                    val chatId = doc.getString("chatId")?.trim().orEmpty().ifBlank { doc.id }
                    if (locked && hasHash && chatId.isNotBlank()) {
                        activeIds.add(chatId)
                    }
                }
                _lockedChatIds.value = activeIds
                writeLocalMirror(appCtx, cleanUid, activeIds)
            }
    }

    fun stopObserving() {
        runCatching { listenerRegistration?.remove() }
        listenerRegistration = null
        observedUid = null
        _lockedChatIds.value = emptySet()
        _sessionUnlockedChatIds.value = emptySet()
    }

    fun isChatLockedLocally(context: Context, uid: String?, chatId: String?): Boolean {
        val cleanChatId = chatId?.trim().orEmpty()
        if (cleanChatId.isBlank()) return false
        if (observedUid != null && observedUid == uid && cleanChatId in _lockedChatIds.value) {
            return true
        }
        val targetUid = uid?.trim().orEmpty().ifBlank { return false }
        return cleanChatId in readLocalMirror(context.applicationContext, targetUid)
    }

    fun isSessionUnlocked(chatId: String?): Boolean {
        val clean = chatId?.trim().orEmpty()
        return clean.isNotBlank() && clean in _sessionUnlockedChatIds.value
    }

    fun markSessionUnlocked(chatId: String) {
        val clean = chatId.trim()
        if (clean.isBlank()) return
        _sessionUnlockedChatIds.value = _sessionUnlockedChatIds.value + clean
    }

    fun relockSession(chatId: String?) {
        val clean = chatId?.trim().orEmpty()
        if (clean.isBlank()) return
        if (clean in _sessionUnlockedChatIds.value) {
            _sessionUnlockedChatIds.value = _sessionUnlockedChatIds.value - clean
        }
    }

    fun clearSessionUnlocks() {
        if (_sessionUnlockedChatIds.value.isNotEmpty()) {
            _sessionUnlockedChatIds.value = emptySet()
        }
    }

    fun generateSaltBase64(): String {
        val bytes = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun computePinHashBase64(salt: String, pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(digest.digest(input), Base64.NO_WRAP)
    }

    private fun constantTimeEqualsBase64(expected: String, actual: String): Boolean {
        if (expected.isBlank() || actual.isBlank()) return false
        val expectedBytes = runCatching { Base64.decode(expected, Base64.NO_WRAP) }.getOrNull() ?: return false
        val actualBytes = runCatching { Base64.decode(actual, Base64.NO_WRAP) }.getOrNull() ?: return false
        return MessageDigest.isEqual(expectedBytes, actualBytes)
    }

    suspend fun lockChat(
        context: Context,
        chatId: String,
        pin: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return@withContext Result.failure(IllegalArgumentException("Invalid chat ID"))
        if (pin.length != PIN_LENGTH || !pin.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException("PIN must be 4 digits"))
        }
        val uid = FirebaseProvider.getAuth(context).getOrNull()?.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        val db = FirebaseProvider.getFirestore(context).getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Database unavailable"))

        try {
            val salt = generateSaltBase64()
            val pinHash = computePinHashBase64(salt, pin)
            val payload = mapOf(
                "chatId" to cleanChatId,
                "ownerUid" to uid,
                "isLocked" to true,
                "salt" to salt,
                "pinHash" to pinHash,
                "failedAttempts" to 0,
                "lockedUntilMs" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users")
                .document(uid)
                .collection(COLLECTION_LOCKS)
                .document(cleanChatId)
                .set(payload)
                .await()

            val updated = _lockedChatIds.value + cleanChatId
            _lockedChatIds.value = updated
            writeLocalMirror(context.applicationContext, uid, updated)
            // Keep the current active session open if user locked from inside ConversationPane;
            // it automatically re-locks when navigating back or backgrounding the app.
            markSessionUnlocked(cleanChatId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "lockChat failed for $cleanChatId: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun verifyPin(
        context: Context,
        chatId: String,
        pin: String,
        unlockSessionOnSuccess: Boolean = true
    ): VerifyPinResult = withContext(Dispatchers.IO) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return@withContext VerifyPinResult.Error("Invalid chat ID")
        if (pin.length != PIN_LENGTH || !pin.all { it.isDigit() }) {
            return@withContext VerifyPinResult.Error("Enter a 4-digit PIN")
        }
        val uid = FirebaseProvider.getAuth(context).getOrNull()?.currentUser?.uid
            ?: return@withContext VerifyPinResult.Error("Sign in required")
        val db = FirebaseProvider.getFirestore(context).getOrNull()
            ?: return@withContext VerifyPinResult.Error("Database unavailable")

        val docRef = db.collection("users")
            .document(uid)
            .collection(COLLECTION_LOCKS)
            .document(cleanChatId)

        try {
            val snap = try {
                docRef.get(Source.SERVER).await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                docRef.get(Source.DEFAULT).await()
            }

            if (!snap.exists()) {
                val updated = _lockedChatIds.value - cleanChatId
                _lockedChatIds.value = updated
                writeLocalMirror(context.applicationContext, uid, updated)
                return@withContext VerifyPinResult.NotLocked(cleanChatId)
            }

            val data = snap.toObject(ChatLockDoc::class.java)
            if (data == null || !data.isLocked || data.pinHash.isBlank() || data.salt.isBlank()) {
                return@withContext VerifyPinResult.NotLocked(cleanChatId)
            }

            val now = System.currentTimeMillis()
            if (data.lockedUntilMs > now) {
                val secs = (((data.lockedUntilMs - now) + 999L) / 1000L).toInt().coerceAtLeast(1)
                return@withContext VerifyPinResult.Cooldown(data.lockedUntilMs, secs)
            }

            val candidateHash = computePinHashBase64(data.salt, pin)
            if (constantTimeEqualsBase64(data.pinHash, candidateHash)) {
                if (data.failedAttempts != 0 || data.lockedUntilMs != 0L) {
                    runCatching {
                        docRef.set(
                            mapOf(
                                "failedAttempts" to 0,
                                "lockedUntilMs" to 0L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).await()
                    }
                }
                if (unlockSessionOnSuccess) {
                    markSessionUnlocked(cleanChatId)
                }
                VerifyPinResult.Success
            } else {
                val previousAttempts = if (data.lockedUntilMs in 1..now) 0 else data.failedAttempts
                val newAttempts = previousAttempts + 1
                if (newAttempts >= MAX_FAILED_ATTEMPTS) {
                    val lockedUntil = now + COOLDOWN_MS
                    runCatching {
                        docRef.set(
                            mapOf(
                                "failedAttempts" to newAttempts,
                                "lockedUntilMs" to lockedUntil,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).await()
                    }
                    VerifyPinResult.Cooldown(lockedUntil, (COOLDOWN_MS / 1000L).toInt())
                } else {
                    runCatching {
                        docRef.set(
                            mapOf(
                                "failedAttempts" to newAttempts,
                                "lockedUntilMs" to 0L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).await()
                    }
                    VerifyPinResult.WrongPin(attemptsRemaining = (MAX_FAILED_ATTEMPTS - newAttempts).coerceAtLeast(1))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "verifyPin failed for $cleanChatId: ${e.message}", e)
            VerifyPinResult.Error(e.localizedMessage ?: "Couldn't verify PIN right now")
        }
    }

    suspend fun getCurrentCooldownUntilMs(context: Context, chatId: String): Long = withContext(Dispatchers.IO) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return@withContext 0L
        val uid = FirebaseProvider.getAuth(context).getOrNull()?.currentUser?.uid ?: return@withContext 0L
        val db = FirebaseProvider.getFirestore(context).getOrNull() ?: return@withContext 0L
        try {
            val snap = db.collection("users")
                .document(uid)
                .collection(COLLECTION_LOCKS)
                .document(cleanChatId)
                .get(Source.DEFAULT)
                .await()
            val until = snap.getLong("lockedUntilMs") ?: 0L
            if (until > System.currentTimeMillis()) until else 0L
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun changePin(
        context: Context,
        chatId: String,
        newPin: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return@withContext Result.failure(IllegalArgumentException("Invalid chat ID"))
        if (newPin.length != PIN_LENGTH || !newPin.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException("PIN must be 4 digits"))
        }
        val uid = FirebaseProvider.getAuth(context).getOrNull()?.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        val db = FirebaseProvider.getFirestore(context).getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Database unavailable"))

        try {
            val salt = generateSaltBase64()
            val pinHash = computePinHashBase64(salt, newPin)
            db.collection("users")
                .document(uid)
                .collection(COLLECTION_LOCKS)
                .document(cleanChatId)
                .set(
                    mapOf(
                        "chatId" to cleanChatId,
                        "ownerUid" to uid,
                        "isLocked" to true,
                        "salt" to salt,
                        "pinHash" to pinHash,
                        "failedAttempts" to 0,
                        "lockedUntilMs" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()

            val updated = _lockedChatIds.value + cleanChatId
            _lockedChatIds.value = updated
            writeLocalMirror(context.applicationContext, uid, updated)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "changePin failed for $cleanChatId: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun removePin(
        context: Context,
        chatId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return@withContext Result.failure(IllegalArgumentException("Invalid chat ID"))
        val uid = FirebaseProvider.getAuth(context).getOrNull()?.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        val db = FirebaseProvider.getFirestore(context).getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Database unavailable"))

        try {
            db.collection("users")
                .document(uid)
                .collection(COLLECTION_LOCKS)
                .document(cleanChatId)
                .delete()
                .await()

            val updated = _lockedChatIds.value - cleanChatId
            _lockedChatIds.value = updated
            writeLocalMirror(context.applicationContext, uid, updated)
            relockSession(cleanChatId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "removePin failed for $cleanChatId: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Admin-only check: returns the list of participant UIDs who currently have a lock
     * on [chatId] so the Admin viewer can display `"Locked by user • Admin View"`.
     */
    suspend fun adminFindLockingUsers(
        context: Context,
        chatId: String,
        participantIds: List<String>
    ): List<String> = withContext(Dispatchers.IO) {
        if (!isCurrentUserAdmin()) return@withContext emptyList()
        val cleanChatId = chatId.trim()
        if (cleanChatId.isBlank()) return@withContext emptyList()
        val db = FirebaseProvider.getFirestore(context).getOrNull() ?: return@withContext emptyList()
        val lockingUids = mutableListOf<String>()
        for (pUid in participantIds.distinct()) {
            val cleanUid = pUid.trim()
            if (cleanUid.isBlank()) continue
            try {
                val snap = db.collection("users")
                    .document(cleanUid)
                    .collection(COLLECTION_LOCKS)
                    .document(cleanChatId)
                    .get(Source.DEFAULT)
                    .await()
                if (snap.exists() && snap.getBoolean("isLocked") == true) {
                    lockingUids.add(cleanUid)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "adminFindLockingUsers failed for $cleanUid/$cleanChatId: ${e.message}")
            }
        }
        lockingUids
    }

    /**
     * Admin-only moderation/recovery helper to remove a user's forgotten Chat Lock.
     */
    suspend fun adminRemoveUserLock(
        context: Context,
        targetUid: String,
        chatId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isCurrentUserAdmin()) {
            return@withContext Result.failure(SecurityException("Admin access required"))
        }
        val cleanTarget = targetUid.trim()
        val cleanChatId = chatId.trim()
        if (cleanTarget.isBlank() || cleanChatId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid target UID or chat ID"))
        }
        val db = FirebaseProvider.getFirestore(context).getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Database unavailable"))

        try {
            db.collection("users")
                .document(cleanTarget)
                .collection(COLLECTION_LOCKS)
                .document(cleanChatId)
                .delete()
                .await()

            val myUid = FirebaseProvider.getAuth(context).getOrNull()?.currentUser?.uid
            if (myUid == cleanTarget) {
                val updated = _lockedChatIds.value - cleanChatId
                _lockedChatIds.value = updated
                writeLocalMirror(context.applicationContext, cleanTarget, updated)
                relockSession(cleanChatId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "adminRemoveUserLock failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun readLocalMirror(context: Context, uid: String): Set<String> {
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getStringSet("$KEY_PREFIX$uid", emptySet())?.toSet().orEmpty()
        }.getOrDefault(emptySet())
    }

    private fun writeLocalMirror(context: Context, uid: String, lockedIds: Set<String>) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putStringSet("$KEY_PREFIX$uid", lockedIds.toSet())
                .apply()
        }
    }
}
