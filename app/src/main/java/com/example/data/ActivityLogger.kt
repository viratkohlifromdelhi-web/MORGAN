package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Canonical append-only activity log event constants stored in Cloud Firestore `appLogs/{logId}`.
 * Keystrokes and scroll ticks are intentionally excluded to keep logs high-signal and quota-safe.
 */
object ActivityLogEvent {
    // Lifecycle & Auth
    const val APP_OPEN = "APP_OPEN"
    const val SIGN_UP = "SIGN_UP"
    const val LOGIN_SUCCESS = "LOGIN_SUCCESS"
    const val LOGIN_FAILED = "LOGIN_FAILED"
    const val LOGOUT = "LOGOUT"
    const val GMAIL_VERIFY_SENT = "GMAIL_VERIFY_SENT"
    const val GMAIL_VERIFIED = "GMAIL_VERIFIED"

    // Profile & Preferences
    const val PROFILE_UPDATED = "PROFILE_UPDATED"
    const val CONTACT_SAVED = "CONTACT_SAVED"
    const val AVATAR_UPDATED = "AVATAR_UPDATED"
    const val THEME_CHANGED = "THEME_CHANGED"

    // World & Social
    const val WORLD_OPENED = "WORLD_OPENED"
    const val WORLD_SEARCH = "WORLD_SEARCH"
    const val PROFILE_VIEWED = "PROFILE_VIEWED"
    const val DM_CREATED = "DM_CREATED"
    const val GROUP_CREATED = "GROUP_CREATED"
    const val GROUP_JOINED = "GROUP_JOINED"
    const val USER_BLOCKED = "USER_BLOCKED"
    const val USER_UNBLOCKED = "USER_UNBLOCKED"

    // Messaging & Media
    const val MESSAGE_SENT = "MESSAGE_SENT"
    const val MESSAGE_EDITED = "MESSAGE_EDITED"
    const val MESSAGE_DELETED = "MESSAGE_DELETED"
    const val MEDIA_UPLOADED = "MEDIA_UPLOADED"
    const val POLL_CREATED = "POLL_CREATED"
    const val POLL_VOTED = "POLL_VOTED"
    const val CHAT_EXPORTED = "CHAT_EXPORTED"

    // Password & Account
    const val PASSWORD_SET = "PASSWORD_SET"
    const val PASSWORD_UPDATED = "PASSWORD_UPDATED"
    const val ACCOUNT_DETAILS_UPDATED = "ACCOUNT_DETAILS_UPDATED"

    // Ludo Multiplayer
    const val LUDO_ROOM_CREATED = "LUDO_ROOM_CREATED"
    const val LUDO_ROOM_JOINED = "LUDO_ROOM_JOINED"
    const val LUDO_MATCH_STARTED = "LUDO_MATCH_STARTED"
    const val LUDO_CAPTURE = "LUDO_CAPTURE"
    const val LUDO_HOME_ENTRY = "LUDO_HOME_ENTRY"
    const val LUDO_MATCH_FINISHED = "LUDO_MATCH_FINISHED"
    const val LUDO_PLAYER_QUIT = "LUDO_PLAYER_QUIT"
    const val LUDO_ROOM_CLOSED = "LUDO_ROOM_CLOSED"

    // Admin & Diagnostics
    const val ADMIN_PANEL_OPENED = "ADMIN_PANEL_OPENED"
    const val ADMIN_SETTING_CHANGED = "ADMIN_SETTING_CHANGED"
    const val ADMIN_DICE_OVERRIDE = "ADMIN_DICE_OVERRIDE"
    const val ADMIN_PASSWORD_CHANGED = "ADMIN_PASSWORD_CHANGED"
    const val ADMIN_CHAT_INSPECTED = "ADMIN_CHAT_INSPECTED"
    const val ADMIN_GAME_INSPECTED = "ADMIN_GAME_INSPECTED"
    const val ADMIN_ROOM_CLOSED = "ADMIN_ROOM_CLOSED"
    const val ADMIN_FORCE_CLOSE_ROOM = "ADMIN_FORCE_CLOSE_ROOM"
    const val ADMIN_TOGGLE_WORLD_VISIBILITY = "ADMIN_TOGGLE_WORLD_VISIBILITY"
    const val ADMIN_DELETE_USER = "ADMIN_DELETE_USER"
    const val LUDO_LOCAL_TEST_STARTED = "LUDO_LOCAL_TEST_STARTED"
    const val DB_ERROR = "DB_ERROR"
    const val UPLOAD_ERROR = "UPLOAD_ERROR"
    const val CRASH_RECOVERED = "CRASH_RECOVERED"
}

data class ActivityLogEntry(
    val logId: String = "",
    val eventType: String = "",
    val category: String = "",
    val action: String = "",
    val uid: String = "anonymous",
    val username: String = "",
    val targetUid: String = "",
    val roomCode: String = "",
    val summary: String = "",
    val screen: String = "",
    val sessionId: String = "",
    val timestamp: Timestamp? = null,
    val clientTimeMs: Long = 0L,
    val deviceInfo: Map<String, Any> = emptyMap(),
    val payload: Map<String, Any> = emptyMap()
) {
    val effectiveAction: String
        get() = action.ifBlank { eventType }

    val effectiveTimeMs: Long
        get() = when {
            clientTimeMs > 0L -> clientTimeMs
            timestamp != null -> timestamp.toDate().time
            else -> 0L
        }

    val effectiveCategory: String
        get() {
            val raw = category.trim().uppercase()
            if (raw.isNotBlank()) return raw
            val act = effectiveAction.uppercase()
            return when {
                act.contains("PASSWORD") -> AppAuditLogger.CAT_PASSWORD
                act.startsWith("LUDO_") -> AppAuditLogger.CAT_LUDO
                act.startsWith("ADMIN_") -> AppAuditLogger.CAT_ADMIN
                act.startsWith("MESSAGE_") || act in setOf(
                    "MEDIA_UPLOADED", "POLL_CREATED", "POLL_VOTED",
                    "DM_CREATED", "GROUP_CREATED", "GROUP_JOINED", "CHAT_EXPORTED"
                ) -> AppAuditLogger.CAT_CHAT
                else -> AppAuditLogger.CAT_AUTH
            }
        }
}

/**
 * Append-only Cloud Firestore logger that records meaningful user, Ludo, Admin, and error events
 * asynchronously on [Dispatchers.IO] without ever blocking UI or throwing unhandled exceptions.
 */
object ActivityLogger {
    private const val TAG = "MorganActivityLogger"
    private const val COLLECTION_APP_LOGS = "appLogs"
    private const val APP_OPEN_LOG_DEBOUNCE_MS = 30L * 60L * 1_000L
    private const val SCREEN_FOOTPRINT_DEBOUNCE_MS = 15L * 60L * 1_000L

    private val SUPPRESSED_FIRESTORE_EVENTS = setOf(
        ActivityLogEvent.WORLD_OPENED,
        ActivityLogEvent.PROFILE_VIEWED,
        ActivityLogEvent.MESSAGE_SENT,
        ActivityLogEvent.LUDO_CAPTURE,
        ActivityLogEvent.LUDO_HOME_ENTRY
    )

    private val lastAppOpenLogMsByUid = ConcurrentHashMap<String, Long>()
    private val lastScreenFootprintMsByUid = ConcurrentHashMap<String, Long>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cachedUsername: String = ""

    @Volatile
    private var screenWidthDp: Int = 0

    @Volatile
    private var screenHeightDp: Int = 0

    /** Unique per app launch; persisted across every log written during this process lifetime. */
    val sessionId: String = UUID.randomUUID().toString()

    fun bind(context: Context) {
        val app = context.applicationContext
        appContext = app
        runCatching {
            val config = app.resources.configuration
            screenWidthDp = config.screenWidthDp
            screenHeightDp = config.screenHeightDp
        }
    }

    fun updateActiveUsername(username: String) {
        cachedUsername = ChatSchemaConstants.normalizeUsername(username)
    }

    fun log(
        eventType: String,
        screen: String,
        payload: Map<String, Any?> = emptyMap(),
        uidOverride: String? = null,
        usernameOverride: String? = null,
        dbOverride: FirebaseFirestore? = null
    ) {
        scope.launch {
            writeLogInternal(
                eventType = eventType,
                screen = screen,
                payload = payload,
                uidOverride = uidOverride,
                usernameOverride = usernameOverride,
                dbOverride = dbOverride
            )
        }
    }

    /**
     * Suspends until the log entry commits (bounded by [timeoutMs]) — used for LOGOUT right before
     * `FirebaseAuth.signOut()` revokes Firestore auth rules access.
     */
    suspend fun logAndAwait(
        eventType: String,
        screen: String,
        payload: Map<String, Any?> = emptyMap(),
        uidOverride: String? = null,
        usernameOverride: String? = null,
        dbOverride: FirebaseFirestore? = null,
        timeoutMs: Long = 1_500L
    ) {
        withTimeoutOrNull(timeoutMs) {
            writeLogInternal(
                eventType = eventType,
                screen = screen,
                payload = payload,
                uidOverride = uidOverride,
                usernameOverride = usernameOverride,
                dbOverride = dbOverride
            )
        }
    }

    private suspend fun writeLogInternal(
        eventType: String,
        screen: String,
        payload: Map<String, Any?>,
        uidOverride: String?,
        usernameOverride: String?,
        dbOverride: FirebaseFirestore?
    ) {
        val ctx = appContext
        val liveUid = runCatching {
            val auth = if (ctx != null) FirebaseProvider.getAuth(ctx).getOrNull() else FirebaseProvider.getAuth().getOrNull()
            (auth ?: FirebaseAuth.getInstance()).currentUser?.uid
        }.getOrNull()

        val authUid = uidOverride?.takeIf { it.isNotBlank() } ?: liveUid ?: "anonymous"
        val resolvedUsername = usernameOverride?.takeIf { it.isNotBlank() }
            ?.let { ChatSchemaConstants.normalizeUsername(it) }
            ?: cachedUsername

        // Firestore rules require authenticated uid match on appLogs create.
        // Skip Firestore write if no matching signed-in session exists to avoid permission errors during sign-out.
        if (authUid == "anonymous" || (dbOverride == null && liveUid != authUid)) {
            Log.d(TAG, "Local-only log [$eventType] on $screen (no matching signed-in session)")
            return
        }

        if (dbOverride == null && eventType in SUPPRESSED_FIRESTORE_EVENTS) {
            Log.d(TAG, "Quota-guarded local-only log [$eventType] on $screen")
            return
        }

        val nowMs = System.currentTimeMillis()
        if (dbOverride == null && eventType == ActivityLogEvent.APP_OPEN) {
            val lastMs = lastAppOpenLogMsByUid[authUid] ?: 0L
            if (lastMs > 0L && (nowMs - lastMs) < APP_OPEN_LOG_DEBOUNCE_MS) {
                Log.d(TAG, "Debounced APP_OPEN log for $authUid")
                return
            }
            lastAppOpenLogMsByUid[authUid] = nowMs
        }
        val deviceMap = buildDeviceInfoMap(
            metadata = DeviceMetadataCollector.collect(),
            widthDp = screenWidthDp,
            heightDp = screenHeightDp
        )
        val sanitizedPayload = sanitizePayload(payload)

        runCatching {
            val db = dbOverride ?: run {
                if (ctx == null) return@runCatching
                FirebaseProvider.getFirestore(ctx).getOrNull() ?: return@runCatching
            }
            val docRef = db.collection(COLLECTION_APP_LOGS).document()
            val logMap = buildLogDocumentMap(
                logId = docRef.id,
                eventType = eventType,
                uid = authUid,
                username = resolvedUsername,
                screen = screen,
                sessionId = sessionId,
                clientTimeMs = nowMs,
                deviceInfo = deviceMap,
                payload = sanitizedPayload,
                timestampValue = FieldValue.serverTimestamp()
            )
            docRef.set(logMap).await()
        }.onFailure { err ->
            Log.w(TAG, "Append-only log skipped for $eventType: ${err.message}")
        }
    }

    /**
     * Atomically updates cumulative activity footprints on `users/{uid}` using FieldValue.increment(1)
     * plus `lastActiveAt` and `lastScreen`. Never overwrites or resets counters.
     */
    fun recordUserFootprint(
        uid: String,
        lastScreen: String,
        incrementLogins: Boolean = false,
        incrementMessagesSent: Boolean = false,
        incrementMediaUploaded: Boolean = false,
        incrementChatsStarted: Boolean = false,
        incrementLudoMatchesPlayed: Boolean = false,
        incrementLudoWins: Boolean = false,
        dbOverride: FirebaseFirestore? = null
    ) {
        if (uid.isBlank() || uid == "anonymous") return
        val hasCounterIncrement = incrementLogins ||
            incrementMessagesSent ||
            incrementMediaUploaded ||
            incrementChatsStarted ||
            incrementLudoMatchesPlayed ||
            incrementLudoWins
        if (dbOverride == null && !hasCounterIncrement) {
            val nowMs = System.currentTimeMillis()
            val lastMs = lastScreenFootprintMsByUid[uid] ?: 0L
            if (lastMs > 0L && (nowMs - lastMs) < SCREEN_FOOTPRINT_DEBOUNCE_MS) {
                return
            }
            lastScreenFootprintMsByUid[uid] = nowMs
        }
        val ctx = appContext
        scope.launch {
            runCatching {
                if (dbOverride == null) {
                    val auth = if (ctx != null) FirebaseProvider.getAuth(ctx).getOrNull() else FirebaseProvider.getAuth().getOrNull()
                    val liveUid = (auth ?: FirebaseAuth.getInstance()).currentUser?.uid
                    if (liveUid != uid) return@runCatching
                }
                val db = dbOverride ?: run {
                    if (ctx == null) return@runCatching
                    FirebaseProvider.getFirestore(ctx).getOrNull() ?: return@runCatching
                }
                val updates = mutableMapOf<String, Any>(
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "lastScreen" to lastScreen.take(64)
                )
                if (incrementLogins) updates["totalLogins"] = FieldValue.increment(1L)
                if (incrementMessagesSent) updates["totalMessagesSent"] = FieldValue.increment(1L)
                if (incrementMediaUploaded) updates["totalMediaUploaded"] = FieldValue.increment(1L)
                if (incrementChatsStarted) updates["totalChatsStarted"] = FieldValue.increment(1L)
                if (incrementLudoMatchesPlayed) updates["ludoMatchesPlayed"] = FieldValue.increment(1L)
                if (incrementLudoWins) updates["ludoWins"] = FieldValue.increment(1L)

                db.collection("users")
                    .document(uid)
                    .update(updates)
                    .await()
            }.onFailure { err ->
                Log.w(TAG, "Footprint update skipped for $uid: ${err.message}")
            }
        }
    }

    internal fun buildDeviceInfoMap(
        metadata: DeviceMetadata,
        widthDp: Int,
        heightDp: Int
    ): Map<String, Any> = mapOf(
        "manufacturer" to metadata.deviceManufacturer,
        "model" to metadata.deviceModel,
        "brand" to metadata.deviceBrand,
        "androidVersion" to metadata.androidVersion,
        "sdkInt" to metadata.sdkInt,
        "locale" to metadata.locale,
        "timeZone" to metadata.timeZone,
        "screenWidthDp" to widthDp.coerceAtLeast(0),
        "screenHeightDp" to heightDp.coerceAtLeast(0),
        "appVersion" to metadata.appVersion
    )

    internal fun sanitizePayload(raw: Map<String, Any?>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>(raw.size)
        for ((key, value) in raw) {
            if (key.isBlank() || value == null) continue
            val cleanKey = key.take(64)
            val cleanValue: Any = when (value) {
                is String -> value.take(400)
                is Number, is Boolean -> value
                is List<*> -> value.mapNotNull { it?.toString()?.take(120) }.take(20)
                else -> value.toString().take(400)
            }
            out[cleanKey] = cleanValue
        }
        return out
    }

    /**
     * Pure schema builder for `appLogs/{logId}` documents; unit-tested directly on JVM.
     */
    fun buildLogDocumentMap(
        logId: String,
        eventType: String,
        uid: String,
        username: String,
        screen: String,
        sessionId: String,
        clientTimeMs: Long,
        deviceInfo: Map<String, Any>,
        payload: Map<String, Any>,
        timestampValue: Any
    ): Map<String, Any> = mapOf(
        "logId" to logId,
        "eventType" to eventType.take(64),
        "uid" to uid.ifBlank { "anonymous" },
        "username" to username.take(40),
        "screen" to screen.take(64),
        "sessionId" to sessionId.take(64),
        "timestamp" to timestampValue,
        "clientTimeMs" to clientTimeMs,
        "deviceInfo" to deviceInfo,
        "payload" to payload
    )

    /**
     * Serializes a list of [ActivityLogEntry] items to formatted RFC 8259 JSON for Admin Panel export.
     */
    fun exportLogsToJson(logs: List<ActivityLogEntry>): String {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val items = logs.map { entry ->
            val obj = LinkedHashMap<String, Any?>()
            obj["logId"] = entry.logId
            obj["eventType"] = entry.eventType
            obj["uid"] = entry.uid
            obj["username"] = entry.username
            obj["screen"] = entry.screen
            obj["sessionId"] = entry.sessionId
            obj["clientTimeMs"] = entry.clientTimeMs
            val tsDate = entry.timestamp?.toDate()
                ?: if (entry.clientTimeMs > 0L) Date(entry.clientTimeMs) else null
            if (tsDate != null) {
                obj["timestampIso"] = isoFormat.format(tsDate)
            }
            obj["deviceInfo"] = entry.deviceInfo
            obj["payload"] = entry.payload
            obj
        }
        val root = linkedMapOf<String, Any?>(
            "exportedAt" to isoFormat.format(Date()),
            "count" to logs.size,
            "logs" to items
        )
        return StringBuilder().apply { appendJsonValue(root, indent = 0) }.toString()
    }

    private fun StringBuilder.appendJsonValue(value: Any?, indent: Int) {
        when (value) {
            null -> append("null")
            is Boolean -> append(value)
            is Number -> append(value)
            is String -> appendJsonString(value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    append("{}")
                } else {
                    append("{\n")
                    val entries = value.entries.toList()
                    entries.forEachIndexed { idx, (k, v) ->
                        appendIndent(indent + 2)
                        appendJsonString(k?.toString().orEmpty())
                        append(": ")
                        appendJsonValue(v, indent + 2)
                        if (idx < entries.lastIndex) append(",")
                        append("\n")
                    }
                    appendIndent(indent)
                    append("}")
                }
            }
            is Iterable<*> -> {
                val list = value.toList()
                if (list.isEmpty()) {
                    append("[]")
                } else {
                    append("[\n")
                    list.forEachIndexed { idx, item ->
                        appendIndent(indent + 2)
                        appendJsonValue(item, indent + 2)
                        if (idx < list.lastIndex) append(",")
                        append("\n")
                    }
                    appendIndent(indent)
                    append("]")
                }
            }
            else -> appendJsonString(value.toString())
        }
    }

    private fun StringBuilder.appendIndent(spaces: Int) {
        repeat(spaces) { append(' ') }
    }

    private fun StringBuilder.appendJsonString(raw: String) {
        append('"')
        for (ch in raw) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }
}
