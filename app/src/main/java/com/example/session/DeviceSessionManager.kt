package com.example.session

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.App
import com.example.BuildConfig
import com.example.audio.GameAudioRecorder
import com.example.audio.RecordingForegroundService
import com.example.call.CallSignalingRepository
import com.example.data.ActiveChatTracker
import com.example.data.AppNotificationManager
import com.example.data.AppPreloader
import com.example.data.BackgroundDeliveryWorker
import com.example.data.CallForegroundService
import com.example.data.CameraHardwareArbiter
import com.example.data.CaptureOwner
import com.example.data.ChatLockManager
import com.example.data.FirebaseProvider
import com.example.data.MorganBackgroundSyncWorker
import com.example.data.MorganLiveSyncService
import com.example.data.NotificationWatcher
import com.example.data.PushDiagnosticsStore
import com.example.data.SoloMusicPlayer
import com.example.data.VoiceCallManager
import com.example.video.LocalScreenRecorder
import com.example.video.ScreenRecordingForegroundService
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ServerValue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object DeviceSessionManager {
    private const val TAG = "DeviceSessionManager"
    private const val PREFS_NAME = "morgan_device_session"
    private const val KEY_SESSION_ID = "install_session_id"
    private const val KEY_LAST_HEARTBEAT_MS = "last_heartbeat_at_ms"
    private const val KEY_LAST_HEARTBEAT_UID = "last_heartbeat_uid"
    private const val KEY_LAST_HEARTBEAT_TOKEN = "last_heartbeat_token"
    private const val KEY_LAST_HEARTBEAT_APP_CODE = "last_heartbeat_app_code"
    private const val KEY_PENDING_LOGOUT_NOTICE = "pending_logout_notice"
    private const val KEY_PENDING_LOGOUT_TIME_MS = "pending_logout_time_ms"

    const val HEARTBEAT_INTERVAL_MS = 30L * 60L * 1_000L

    private const val RULES_UPDATE_HINT =
        "Remote logout requires updating Firestore security rules to allow update/delete on users/{uid}/sessions/{sessionId}."

    private val _pendingLogoutNotice = MutableStateFlow<String?>(null)
    val pendingLogoutNotice: StateFlow<String?> = _pendingLogoutNotice.asStateFlow()

    private val _sessionsError = MutableStateFlow<String?>(null)
    val sessionsError: StateFlow<String?> = _sessionsError.asStateFlow()

    @Volatile
    private var cachedSessionId: String? = null

    @Volatile
    private var noticeHydrated = false

    @Volatile
    private var lastLaunchHeartbeatUid: String? = null

    private val revocationHandlingInFlight = AtomicBoolean(false)
    private val revocationHandledSessionKey = AtomicReference<String?>(null)
    private val sessionWriteMutex = Mutex()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Generates and persists a random per-install UUID in app-private SharedPreferences.
     * Strictly avoids IMEI, MAC address, Build.getSerial(), and Settings.Secure.ANDROID_ID.
     */
    fun getOrCreateSessionId(context: Context): String {
        cachedSessionId?.takeIf { it.isNotBlank() }?.let { return it }
        synchronized(this) {
            cachedSessionId?.takeIf { it.isNotBlank() }?.let { return it }
            val store = prefs(context)
            val existing = store.getString(KEY_SESSION_ID, null)?.trim().orEmpty()
            val resolved = if (existing.isNotBlank()) {
                existing
            } else {
                UUID.randomUUID().toString().also { created ->
                    store.edit().putString(KEY_SESSION_ID, created).commit()
                }
            }
            cachedSessionId = resolved
            return resolved
        }
    }

    /**
     * Rotates the per-install session UUID after explicit sign-out or remote logout cleanup
     * so the next explicit sign-in creates a clean new ACTIVE session document.
     */
    fun rotateSessionId(context: Context): String {
        synchronized(this) {
            val fresh = UUID.randomUUID().toString()
            prefs(context).edit()
                .putString(KEY_SESSION_ID, fresh)
                .putLong(KEY_LAST_HEARTBEAT_MS, 0L)
                .putString(KEY_LAST_HEARTBEAT_UID, "")
                .putString(KEY_LAST_HEARTBEAT_TOKEN, "")
                .putInt(KEY_LAST_HEARTBEAT_APP_CODE, 0)
                .commit()
            cachedSessionId = fresh
            lastLaunchHeartbeatUid = null
            revocationHandledSessionKey.set(null)
            revocationHandlingInFlight.set(false)
            return fresh
        }
    }

    fun hydratePendingLogoutNotice(context: Context): String? {
        if (noticeHydrated) return _pendingLogoutNotice.value
        val saved = runCatching {
            prefs(context).getString(KEY_PENDING_LOGOUT_NOTICE, null)?.trim()?.takeIf { it.isNotBlank() }
        }.getOrNull()
        noticeHydrated = true
        _pendingLogoutNotice.value = saved
        return saved
    }

    private fun savePendingLogoutNotice(context: Context, notice: String) {
        val clean = notice.trim().ifBlank { "This session was ended from another device." }
        noticeHydrated = true
        _pendingLogoutNotice.value = clean
        runCatching {
            prefs(context).edit()
                .putString(KEY_PENDING_LOGOUT_NOTICE, clean)
                .putLong(KEY_PENDING_LOGOUT_TIME_MS, System.currentTimeMillis())
                .commit()
        }
    }

    fun clearPendingLogoutNotice(context: Context) {
        noticeHydrated = true
        _pendingLogoutNotice.value = null
        runCatching {
            prefs(context).edit()
                .remove(KEY_PENDING_LOGOUT_NOTICE)
                .remove(KEY_PENDING_LOGOUT_TIME_MS)
                .apply()
        }
    }

    fun buildLocalCurrentSession(context: Context, uid: String): DeviceSession {
        val appCtx = context.applicationContext
        val now = System.currentTimeMillis()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val model = Build.MODEL.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val hardware = Build.HARDWARE.orEmpty()
        val product = Build.PRODUCT.orEmpty()
        val fingerprint = Build.FINGERPRINT.orEmpty()
        val smallestWidthDp = runCatching {
            appCtx.resources.configuration.smallestScreenWidthDp
        }.getOrDefault(0)
        val release = Build.VERSION.RELEASE.orEmpty().trim()
        val androidLabel = if (release.isNotBlank()) "Android $release" else "Android"
        val fcmToken = PushDiagnosticsStore.getSavedToken(appCtx).orEmpty().trim()

        return DeviceSession(
            sessionId = getOrCreateSessionId(appCtx),
            uid = uid.trim(),
            deviceName = buildDeviceDisplayName(manufacturer, model),
            manufacturer = manufacturer.trim(),
            model = model.trim(),
            deviceType = resolveDeviceType(
                manufacturer = manufacturer,
                model = model,
                brand = brand,
                hardware = hardware,
                product = product,
                fingerprint = fingerprint,
                smallestScreenWidthDp = smallestWidthDp
            ).wire,
            androidVersion = androidLabel,
            apiLevel = Build.VERSION.SDK_INT,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            fcmToken = fcmToken,
            status = DeviceSessionStatus.ACTIVE.wire,
            createdAtMs = now,
            lastActiveAtMs = now
        )
    }

    /**
     * Checks local Firestore cache only for an already-known REVOKED status on this device session
     * so cold launches do not start chats or listeners for a revoked session.
     */
    suspend fun checkCachedRevocation(context: Context, uid: String): DeviceSession? =
        withContext(Dispatchers.IO) {
            val cleanUid = uid.trim()
            if (cleanUid.isBlank()) return@withContext null
            val appCtx = context.applicationContext
            val db = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return@withContext null
            val sessionId = getOrCreateSessionId(appCtx)
            val snap = runCatching {
                db.collection("users")
                    .document(cleanUid)
                    .collection("sessions")
                    .document(sessionId)
                    .get(Source.CACHE)
                    .await()
            }.getOrNull() ?: return@withContext null
            if (!snap.exists()) return@withContext null
            val parsed = snapshotToDeviceSession(snap, sessionId)
            parsed.takeIf { it.statusEnum == DeviceSessionStatus.REVOKED }
        }

    /**
     * Prepares a fresh session after explicit user sign-in via AuthScreen and clears any prior
     * remote-logout notice banner.
     */
    suspend fun prepareForFreshSignIn(context: Context, uid: String) {
        val appCtx = context.applicationContext
        val cleanUid = uid.trim()
        clearPendingLogoutNotice(appCtx)
        revocationHandledSessionKey.set(null)
        revocationHandlingInFlight.set(false)
        if (cleanUid.isBlank()) return
        withContext(Dispatchers.IO) {
            sessionWriteMutex.withLock {
                val db = FirebaseProvider.getFirestore(appCtx).getOrNull()
                val currentId = getOrCreateSessionId(appCtx)
                val existingStatus = if (db != null) {
                    runCatching {
                        val snap = db.collection("users")
                            .document(cleanUid)
                            .collection("sessions")
                            .document(currentId)
                            .get()
                            .await()
                        if (snap.exists()) snapshotToDeviceSession(snap, currentId).statusEnum else null
                    }.getOrNull()
                } else null

                if (existingStatus == DeviceSessionStatus.REVOKED ||
                    existingStatus == DeviceSessionStatus.SIGNED_OUT
                ) {
                    rotateSessionId(appCtx)
                }
                registerOrHeartbeatSessionUnlocked(
                    appCtx = appCtx,
                    cleanUid = cleanUid,
                    forceHeartbeat = true,
                    onRevoked = {}
                )
            }
        }
    }

    /**
     * Checks existing session doc FIRST; if already REVOKED, immediately invokes [onRevoked]
     * WITHOUT overwriting REVOKED back to ACTIVE. Otherwise creates or updates the session doc,
     * throttling heartbeats to once per launch + at most once every 5 minutes.
     */
    suspend fun registerOrHeartbeatSession(
        context: Context,
        uid: String,
        forceHeartbeat: Boolean = false,
        onRevoked: (DeviceSession) -> Unit = {}
    ): Result<DeviceSession?> = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Missing user ID."))
        }
        val appCtx = context.applicationContext
        sessionWriteMutex.withLock {
            registerOrHeartbeatSessionUnlocked(
                appCtx = appCtx,
                cleanUid = cleanUid,
                forceHeartbeat = forceHeartbeat,
                onRevoked = onRevoked
            )
        }
    }

    private suspend fun registerOrHeartbeatSessionUnlocked(
        appCtx: Context,
        cleanUid: String,
        forceHeartbeat: Boolean,
        onRevoked: (DeviceSession) -> Unit
    ): Result<DeviceSession?> {
        val db = FirebaseProvider.getFirestore(appCtx).getOrElse { err ->
            return Result.failure(err)
        }
        val sessionId = getOrCreateSessionId(appCtx)
        val docRef = db.collection("users")
            .document(cleanUid)
            .collection("sessions")
            .document(sessionId)

        val storePreCheck = prefs(appCtx)
        val nowPreCheck = System.currentTimeMillis()
        val lastHbMsPre = storePreCheck.getLong(KEY_LAST_HEARTBEAT_MS, 0L)
        val lastHbUidPre = storePreCheck.getString(KEY_LAST_HEARTBEAT_UID, "").orEmpty()
        val lastHbAppCodePre = storePreCheck.getInt(KEY_LAST_HEARTBEAT_APP_CODE, 0)
        if (!forceHeartbeat &&
            lastHbUidPre == cleanUid &&
            lastHbAppCodePre == BuildConfig.VERSION_CODE &&
            lastHbMsPre > 0L &&
            (nowPreCheck - lastHbMsPre) in 0L until HEARTBEAT_INTERVAL_MS
        ) {
            return Result.success(null)
        }

        val existingSnap = try {
            docRef.get().await()
        } catch (err: Exception) {
            Log.w(TAG, "Session fetch fell back to cache: ${err.message}")
            runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
        }

        if (existingSnap != null && existingSnap.exists()) {
            val existing = snapshotToDeviceSession(existingSnap, sessionId)
            if (existing.statusEnum == DeviceSessionStatus.REVOKED) {
                triggerRevocationCallbackOnce(existing, onRevoked)
                return Result.success(existing)
            }
            if (existing.statusEnum == DeviceSessionStatus.SIGNED_OUT) {
                return Result.success(existing)
            }

            val store = prefs(appCtx)
            val now = System.currentTimeMillis()
            val lastHbMs = store.getLong(KEY_LAST_HEARTBEAT_MS, 0L)
            val lastHbUid = store.getString(KEY_LAST_HEARTBEAT_UID, "").orEmpty()
            val lastHbToken = store.getString(KEY_LAST_HEARTBEAT_TOKEN, "").orEmpty()
            val lastHbAppCode = store.getInt(KEY_LAST_HEARTBEAT_APP_CODE, 0)
            val currentLocal = buildLocalCurrentSession(appCtx, cleanUid)
            val isLaunchHeartbeat = lastLaunchHeartbeatUid != cleanUid
            val elapsedSinceLastHb = (now - lastHbMs).coerceAtLeast(0L)
            val needsUpdate = forceHeartbeat ||
                isLaunchHeartbeat ||
                lastHbUid != cleanUid ||
                elapsedSinceLastHb >= HEARTBEAT_INTERVAL_MS ||
                (currentLocal.fcmToken.isNotBlank() && currentLocal.fcmToken != lastHbToken) ||
                currentLocal.appVersionCode != lastHbAppCode

            if (!needsUpdate) {
                return Result.success(existing)
            }

            val updates = mutableMapOf<String, Any>(
                "lastActiveAtMs" to now,
                "deviceName" to currentLocal.deviceName,
                "manufacturer" to currentLocal.manufacturer,
                "model" to currentLocal.model,
                "deviceType" to currentLocal.deviceType,
                "androidVersion" to currentLocal.androidVersion,
                "apiLevel" to currentLocal.apiLevel,
                "appVersionName" to currentLocal.appVersionName,
                "appVersionCode" to currentLocal.appVersionCode
            )
            if (currentLocal.fcmToken.isNotBlank()) {
                updates["fcmToken"] = currentLocal.fcmToken
            }

            return try {
                docRef.set(updates, SetOptions.merge()).await()
                persistHeartbeatPrefs(appCtx, now, cleanUid, currentLocal.fcmToken, currentLocal.appVersionCode)
                lastLaunchHeartbeatUid = cleanUid
                Result.success(
                    existing.copy(
                        deviceName = currentLocal.deviceName,
                        androidVersion = currentLocal.androidVersion,
                        apiLevel = currentLocal.apiLevel,
                        appVersionName = currentLocal.appVersionName,
                        appVersionCode = currentLocal.appVersionCode,
                        fcmToken = currentLocal.fcmToken.ifBlank { existing.fcmToken },
                        lastActiveAtMs = now
                    )
                )
            } catch (err: Exception) {
                if (isPermissionDenied(err)) {
                    Log.w(TAG, "Session heartbeat skipped (PERMISSION_DENIED): $RULES_UPDATE_HINT")
                    lastLaunchHeartbeatUid = cleanUid
                    return Result.success(existing)
                }
                Log.w(TAG, "Session heartbeat failed: ${err.message}")
                Result.failure(err)
            }
        }

        // Document does not exist yet — create a fresh ACTIVE session record
        val now = System.currentTimeMillis()
        val created = buildLocalCurrentSession(appCtx, cleanUid).copy(
            createdAtMs = now,
            lastActiveAtMs = now,
            status = DeviceSessionStatus.ACTIVE.wire
        )
        val createPayload = created.toMap().toMutableMap().apply {
            // Keep legacy UserSessionLog ordering fields compatible with ChatRepository.observeRecentSessions
            put("loggedInAt", FieldValue.serverTimestamp())
            put("timeZone", TimeZone.getDefault().id)
            put("locale", Locale.getDefault().toLanguageTag())
            put("loginMethod", "session")
        }
        return try {
            docRef.set(createPayload, SetOptions.merge()).await()
            persistHeartbeatPrefs(appCtx, now, cleanUid, created.fcmToken, created.appVersionCode)
            lastLaunchHeartbeatUid = cleanUid
            Result.success(created)
        } catch (err: Exception) {
            if (isPermissionDenied(err)) {
                Log.w(TAG, "Session create denied (PERMISSION_DENIED): $RULES_UPDATE_HINT")
                return Result.failure(IllegalStateException(RULES_UPDATE_HINT, err))
            }
            Log.w(TAG, "Session create failed: ${err.message}")
            Result.failure(err)
        }
    }

    /**
     * Syncs a refreshed FCM token to the current session document ONLY if it is ACTIVE.
     */
    suspend fun updateFcmToken(context: Context, uid: String, token: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val cleanUid = uid.trim()
            val cleanToken = token.trim()
            if (cleanUid.isBlank() || cleanToken.isBlank()) {
                return@withContext Result.success(Unit)
            }
            val appCtx = context.applicationContext
            val db = FirebaseProvider.getFirestore(appCtx).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val sessionId = getOrCreateSessionId(appCtx)
            val docRef = db.collection("users")
                .document(cleanUid)
                .collection("sessions")
                .document(sessionId)

            return@withContext try {
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    registerOrHeartbeatSession(appCtx, cleanUid, forceHeartbeat = true)
                    return@withContext Result.success(Unit)
                }
                val existing = snapshotToDeviceSession(snap, sessionId)
                if (existing.statusEnum != DeviceSessionStatus.ACTIVE) {
                    return@withContext Result.success(Unit)
                }
                val now = System.currentTimeMillis()
                docRef.set(
                    mapOf(
                        "fcmToken" to cleanToken,
                        "lastActiveAtMs" to now
                    ),
                    SetOptions.merge()
                ).await()
                persistHeartbeatPrefs(appCtx, now, cleanUid, cleanToken, BuildConfig.VERSION_CODE)
                Result.success(Unit)
            } catch (err: Exception) {
                if (isPermissionDenied(err)) {
                    Log.w(TAG, "Session FCM token update skipped (PERMISSION_DENIED): $RULES_UPDATE_HINT")
                } else {
                    Log.w(TAG, "Session FCM token update failed: ${err.message}")
                }
                Result.failure(err)
            }
        }

    /**
     * Marks this device's session as SIGNED_OUT and removes its fcmToken on explicit sign-out,
     * then rotates the install session UUID so the next login creates a fresh session record.
     */
    suspend fun markCurrentSignedOut(context: Context, uid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val cleanUid = uid.trim()
            if (cleanUid.isBlank()) {
                rotateSessionId(appCtx)
                return@withContext Result.success(Unit)
            }
            val result: Result<Unit> = withTimeoutOrNull(2_000L) {
                runCatching {
                    val db = FirebaseProvider.getFirestore(appCtx).getOrThrow()
                    val sessionId = getOrCreateSessionId(appCtx)
                    val docRef = db.collection("users")
                        .document(cleanUid)
                        .collection("sessions")
                        .document(sessionId)
                    val now = System.currentTimeMillis()
                    docRef.set(
                        mapOf(
                            "status" to DeviceSessionStatus.SIGNED_OUT.wire,
                            "fcmToken" to "",
                            "lastActiveAtMs" to now
                        ),
                        SetOptions.merge()
                    ).await()
                    Unit
                }.onFailure { err ->
                    if (isPermissionDenied(err)) {
                        Log.w(TAG, "markCurrentSignedOut skipped (PERMISSION_DENIED): $RULES_UPDATE_HINT")
                    } else {
                        Log.w(TAG, "markCurrentSignedOut warning: ${err.message}")
                    }
                }
            } ?: Result.success(Unit)
            rotateSessionId(appCtx)
            result
        }

    /**
     * Real-time observer on `users/{uid}/sessions` filtered to `status == "ACTIVE"`,
     * sorted client-side with THIS DEVICE pinned first. Handles PERMISSION_DENIED gracefully.
     */
    fun observeActiveSessions(
        uid: String,
        currentSessionId: String = cachedSessionId.orEmpty()
    ): Flow<List<DeviceSession>> = callbackFlow {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            _sessionsError.value = null
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val db = FirebaseProvider.getFirestore().getOrNull()
        if (db == null) {
            _sessionsError.value = "Cloud Firestore is unavailable right now."
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        var registration: ListenerRegistration? = null
        try {
            registration = db.collection("users")
                .document(cleanUid)
                .collection("sessions")
                .whereEqualTo("status", DeviceSessionStatus.ACTIVE.wire)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        val message = if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            "Unable to read active sessions (permission denied)."
                        } else {
                            error.localizedMessage ?: "Unable to sync active sessions."
                        }
                        Log.w(TAG, "observeActiveSessions listener error: $message")
                        _sessionsError.value = message
                        return@addSnapshotListener
                    }
                    _sessionsError.value = null
                    val parsed = snapshot?.documents
                        .orEmpty()
                        .map { doc -> snapshotToDeviceSession(doc, doc.id) }
                        .filter { it.statusEnum == DeviceSessionStatus.ACTIVE }
                    val sorted = sortSessionsForDisplay(parsed, currentSessionId)
                    trySend(sorted)
                }
        } catch (err: Exception) {
            val message = if (isPermissionDenied(err)) {
                "Unable to read active sessions (permission denied)."
            } else {
                err.localizedMessage ?: "Unable to sync active sessions."
            }
            _sessionsError.value = message
            trySend(emptyList())
        }
        awaitClose {
            runCatching { registration?.remove() }
        }
    }

    /**
     * Lightweight snapshot listener strictly on `users/{uid}/sessions/{currentSessionId}`
     * so remote logout takes effect immediately without touching HomeScreen's conversationListFlow.
     */
    fun observeCurrentSessionRevocation(
        context: Context,
        uid: String,
        onRevoked: (DeviceSession) -> Unit
    ): ListenerRegistration? {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return null
        val appCtx = context.applicationContext
        val db = FirebaseProvider.getFirestore(appCtx).getOrNull() ?: return null
        val sessionId = getOrCreateSessionId(appCtx)
        return runCatching {
            db.collection("users")
                .document(cleanUid)
                .collection("sessions")
                .document(sessionId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.w(TAG, "observeCurrentSessionRevocation permission denied")
                        } else {
                            Log.w(TAG, "observeCurrentSessionRevocation warning: ${error.message}")
                        }
                        return@addSnapshotListener
                    }
                    if (snapshot == null || !snapshot.exists()) return@addSnapshotListener
                    val session = snapshotToDeviceSession(snapshot, sessionId)
                    if (session.statusEnum == DeviceSessionStatus.REVOKED) {
                        triggerRevocationCallbackOnce(session, onRevoked)
                    }
                }
        }.onFailure { err ->
            Log.w(TAG, "Failed attaching session revocation listener: ${err.message}")
        }.getOrNull()
    }

    /**
     * Remotely revokes a single target session and removes its FCM token from `users/{uid}`.
     */
    suspend fun revokeSession(
        context: Context,
        uid: String,
        targetSessionId: String,
        targetFcmToken: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        val cleanTargetId = targetSessionId.trim()
        if (cleanUid.isBlank() || cleanTargetId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid session identifier."))
        }
        val appCtx = context.applicationContext
        val db = FirebaseProvider.getFirestore(appCtx).getOrElse { err ->
            return@withContext Result.failure(err)
        }
        val currentSessionId = getOrCreateSessionId(appCtx)
        val currentDeviceName = buildDeviceDisplayName(
            Build.MANUFACTURER.orEmpty(),
            Build.MODEL.orEmpty()
        )
        val now = System.currentTimeMillis()
        val targetRef = db.collection("users")
            .document(cleanUid)
            .collection("sessions")
            .document(cleanTargetId)

        val resolvedToken = targetFcmToken.trim().ifBlank {
            runCatching { targetRef.get().await().getString("fcmToken")?.trim().orEmpty() }
                .getOrDefault("")
        }

        val revokePayload = mapOf(
            "status" to DeviceSessionStatus.REVOKED.wire,
            "fcmToken" to "",
            "revokedAtMs" to now,
            "revokedBySessionId" to currentSessionId,
            "revokedByDeviceName" to currentDeviceName
        )

        try {
            targetRef.set(revokePayload, SetOptions.merge()).await()
            if (resolvedToken.isNotBlank()) {
                removeRevokedFcmTokens(db.collection("users").document(cleanUid), setOf(resolvedToken))
            }
            Result.success(Unit)
        } catch (err: Exception) {
            if (isPermissionDenied(err)) {
                Log.w(TAG, "revokeSession denied (PERMISSION_DENIED): $RULES_UPDATE_HINT")
                Result.failure(IllegalStateException(RULES_UPDATE_HINT, err))
            } else {
                Log.w(TAG, "revokeSession failed for $cleanTargetId: ${err.message}")
                Result.failure(err)
            }
        }
    }

    /**
     * Revokes every active session except this device in a single Firestore WriteBatch
     * and cleans up their FCM tokens from `users/{uid}`.
     */
    suspend fun revokeAllOtherSessions(
        context: Context,
        uid: String,
        currentActiveSessions: List<DeviceSession>
    ): Result<Int> = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Missing user ID."))
        }
        val appCtx = context.applicationContext
        val db = FirebaseProvider.getFirestore(appCtx).getOrElse { err ->
            return@withContext Result.failure(err)
        }
        val currentSessionId = getOrCreateSessionId(appCtx)
        val currentDeviceName = buildDeviceDisplayName(
            Build.MANUFACTURER.orEmpty(),
            Build.MODEL.orEmpty()
        )
        val targets = currentActiveSessions.filter {
            it.sessionId.isNotBlank() && it.sessionId != currentSessionId
        }
        if (targets.isEmpty()) return@withContext Result.success(0)

        val now = System.currentTimeMillis()
        val batch = db.batch()
        val sessionsCol = db.collection("users").document(cleanUid).collection("sessions")
        val tokensToRemove = mutableSetOf<String>()

        for (target in targets) {
            val targetRef = sessionsCol.document(target.sessionId)
            batch.set(
                targetRef,
                mapOf(
                    "status" to DeviceSessionStatus.REVOKED.wire,
                    "fcmToken" to "",
                    "revokedAtMs" to now,
                    "revokedBySessionId" to currentSessionId,
                    "revokedByDeviceName" to currentDeviceName
                ),
                SetOptions.merge()
            )
            target.fcmToken.trim().takeIf { it.isNotBlank() }?.let { tokensToRemove.add(it) }
        }

        try {
            val userRef = db.collection("users").document(cleanUid)
            if (tokensToRemove.isNotEmpty()) {
                val userSnap = runCatching { userRef.get().await() }.getOrNull()
                if (userSnap != null && userSnap.exists()) {
                    val userUpdates = mutableMapOf<String, Any>(
                        "fcmTokens" to FieldValue.arrayRemove(*tokensToRemove.toTypedArray())
                    )
                    val topToken = userSnap.getString("fcmToken")?.trim().orEmpty()
                    if (topToken in tokensToRemove) {
                        userUpdates["fcmToken"] = ""
                    }
                    batch.update(userRef, userUpdates)
                }
            }
            batch.commit().await()
            Result.success(targets.size)
        } catch (err: Exception) {
            if (isPermissionDenied(err)) {
                Log.w(TAG, "revokeAllOtherSessions denied (PERMISSION_DENIED): $RULES_UPDATE_HINT")
                Result.failure(IllegalStateException(RULES_UPDATE_HINT, err))
            } else {
                Log.w(TAG, "revokeAllOtherSessions failed: ${err.message}")
                Result.failure(err)
            }
        }
    }

    /**
     * Full local teardown invoked when this session has been remotely revoked (via live listener,
     * launch/resume check, or silent FCM `SESSION_REVOKED` push). Safe to call from any thread.
     */
    suspend fun performLocalRemoteLogoutCleanup(
        context: Context,
        reasonDeviceName: String = ""
    ) = withContext(Dispatchers.IO) {
        if (!revocationHandlingInFlight.compareAndSet(false, true)) return@withContext
        val appCtx = context.applicationContext
        val cleanDevice = reasonDeviceName.trim()
        val notice = if (cleanDevice.isNotBlank()) {
            "Logged out from $cleanDevice"
        } else {
            "This session was ended from another device"
        }
        try {
            val auth = FirebaseProvider.getAuth(appCtx).getOrNull()
                ?: runCatching { FirebaseAuth.getInstance() }.getOrNull()
            val activeUid = auth?.currentUser?.uid
                ?: PushDiagnosticsStore.resolveCurrentUid(appCtx)

            // 1. Mark RTDB presence offline BEFORE Firebase Auth signOut revokes write access
            if (!activeUid.isNullOrBlank()) {
                withTimeoutOrNull(1_500L) {
                    runCatching {
                        val rtdb = FirebaseProvider.getRealtimeDatabase(appCtx).getOrNull()
                            ?: return@runCatching
                        val statusRef = rtdb.getReference("status").child(activeUid)
                        runCatching { statusRef.onDisconnect().cancel().await() }
                        statusRef.setValue(
                            mapOf(
                                "online" to false,
                                "state" to "offline",
                                "lastChanged" to ServerValue.TIMESTAMP,
                                "lastSeen" to ServerValue.TIMESTAMP
                            )
                        ).await()
                    }
                }
            }

            // 2. End active voice/video calls & release camera/microphone hardware cleanly
            runCatching { CallSignalingRepository.endActiveCall(appCtx) }
            runCatching { CallSignalingRepository.stopObserving() }
            runCatching { VoiceCallManager.leaveChannel() }
            runCatching { CallForegroundService.stop(appCtx) }
            runCatching { CameraHardwareArbiter.releaseAgoraIfOwned() }
            if (CameraHardwareArbiter.activeOwner.value == CaptureOwner.VIDEO_NOTE) {
                runCatching {
                    CameraHardwareArbiter.releaseVideoNote(
                        agoraManager = null,
                        halReleaseDelayMs = 0L
                    )
                }
            }

            // 3. Stop audio & screen recording services cleanly
            if (GameAudioRecorder.sessionState.value.isRecording) {
                runCatching { GameAudioRecorder.stopAndSaveLocallyBlocking(appCtx) }
            }
            runCatching { RecordingForegroundService.stop(appCtx) }
            runCatching { LocalScreenRecorder.stopRecording(appCtx) }
            runCatching { ScreenRecordingForegroundService.stop(appCtx) }

            // 4. Stop/release Solo Music Player decoder resources
            runCatching { SoloMusicPlayer.release() }

            // 5. Clear chat lock session unlocks & observers
            runCatching { ChatLockManager.clearSessionUnlocks() }
            runCatching { ChatLockManager.stopObserving() }

            // 6. Stop background sync services, watchers, notifications, and local session caches
            runCatching { App.clearCachedSessionUid(appCtx) }
            runCatching { MorganLiveSyncService.stop(appCtx, clearSavedUser = true) }
            runCatching { BackgroundDeliveryWorker.cancelPeriodicFallback(appCtx) }
            runCatching { MorganBackgroundSyncWorker.cancelPeriodicSync(appCtx) }
            runCatching { NotificationWatcher.stop(clearPersistedWatermarks = true, context = appCtx) }
            runCatching { AppPreloader.clearOnSignOut(appCtx) }
            runCatching { ActiveChatTracker.clearOnSignOut(appCtx) }
            runCatching { PushDiagnosticsStore.clearCurrentUser(appCtx) }
            runCatching { AppNotificationManager.cancelAll() }

            // 7. Persist remote-logout notice for AuthScreen (survives cold restarts)
            savePendingLogoutNotice(appCtx, notice)

            // 8. Sign out Firebase Auth and rotate install session UUID for the next fresh login
            runCatching { auth?.signOut() }
                .onFailure { err -> Log.w(TAG, "Remote logout signOut warning: ${err.message}") }
            rotateSessionId(appCtx)
        } finally {
            revocationHandlingInFlight.set(false)
        }
    }

    private suspend fun removeRevokedFcmTokens(
        userRef: com.google.firebase.firestore.DocumentReference,
        tokens: Set<String>
    ) {
        if (tokens.isEmpty()) return
        runCatching {
            val snap = runCatching { userRef.get().await() }.getOrNull() ?: return@runCatching
            if (!snap.exists()) return@runCatching
            val updates = mutableMapOf<String, Any>(
                "fcmTokens" to FieldValue.arrayRemove(*tokens.toTypedArray())
            )
            val topToken = snap.getString("fcmToken")?.trim().orEmpty()
            if (topToken in tokens) {
                updates["fcmToken"] = ""
            }
            userRef.update(updates).await()
        }.onFailure { err ->
            Log.w(TAG, "Failed removing revoked FCM token(s) from users doc: ${err.message}")
        }
    }

    private fun persistHeartbeatPrefs(
        context: Context,
        nowMs: Long,
        uid: String,
        token: String,
        appVersionCode: Int
    ) {
        runCatching {
            prefs(context).edit()
                .putLong(KEY_LAST_HEARTBEAT_MS, nowMs)
                .putString(KEY_LAST_HEARTBEAT_UID, uid)
                .putString(KEY_LAST_HEARTBEAT_TOKEN, token)
                .putInt(KEY_LAST_HEARTBEAT_APP_CODE, appVersionCode)
                .apply()
        }
    }

    private fun triggerRevocationCallbackOnce(
        session: DeviceSession,
        onRevoked: (DeviceSession) -> Unit
    ) {
        val key = "${session.uid}:${session.sessionId}:${session.revokedAtMs}"
        val prev = revocationHandledSessionKey.getAndSet(key)
        if (prev == key) return
        onRevoked(session)
    }

    private fun snapshotToDeviceSession(
        snapshot: DocumentSnapshot,
        fallbackId: String
    ): DeviceSession {
        val rawMap = snapshot.data.orEmpty().toMutableMap()
        if (!rawMap.containsKey("createdAtMs")) {
            (rawMap["loggedInAt"] as? Timestamp)?.toDate()?.time?.let { ms ->
                rawMap["createdAtMs"] = ms
            }
        }
        if (!rawMap.containsKey("lastActiveAtMs")) {
            (rawMap["loggedInAt"] as? Timestamp)?.toDate()?.time?.let { ms ->
                rawMap["lastActiveAtMs"] = ms
            }
        }
        return DeviceSession.fromMap(rawMap, documentId = snapshot.id.ifBlank { fallbackId })
    }

    private fun isPermissionDenied(err: Throwable): Boolean =
        err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            err.cause is FirebaseFirestoreException &&
            (err.cause as FirebaseFirestoreException).code == FirebaseFirestoreException.Code.PERMISSION_DENIED
}
