package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Centralized fire-and-forget Firestore audit logger for the Super Admin panel (`appLogs`).
 *
 * Strictly writes to the named Cloud Firestore database
 * (`ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81`) via [FirebaseProvider].
 * Writes both structured fields (`category`, `action`, `actorUid`, `actorUsername`, `targetUid`,
 * `roomCode`, `summary`, `details`, `timestamp`) and backward-compatible fields (`eventType`, `uid`,
 * `username`, `clientTimeMs`, `payload`) so all legacy and new logs sort and render cleanly with
 * zero composite Firestore indexes.
 */
object AppAuditLogger {
    private const val TAG = "AppAuditLogger"
    const val COLLECTION_APP_LOGS = "appLogs"

    const val CAT_AUTH = "AUTH"
    const val CAT_PASSWORD = "PASSWORD"
    const val CAT_LUDO = "LUDO"
    const val CAT_SNAKES = "SNAKES"
    const val CAT_CHESS = "CHESS"
    const val CAT_DOTS = "DOTS"
    const val CAT_TICTACTOE = "TICTACTOE"
    const val CAT_CHAT = "CHAT"
    const val CAT_ADMIN = "ADMIN"

    private val SUPPRESSED_ACTIONS = setOf(
        ActivityLogEvent.LUDO_CAPTURE,
        ActivityLogEvent.LUDO_HOME_ENTRY
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    fun bind(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Fire-and-forget audit log writer. Runs asynchronously on [Dispatchers.IO] so it never slows
     * down UI flows or throws unhandled exceptions.
     */
    fun log(
        category: String,
        action: String,
        actorUid: String,
        actorUsername: String,
        summary: String,
        details: Map<String, Any> = emptyMap(),
        targetUid: String = "",
        roomCode: String = "",
        dbOverride: FirebaseFirestore? = null
    ) {
        scope.launch {
            writeInternal(
                category = category,
                action = action,
                actorUid = actorUid,
                actorUsername = actorUsername,
                summary = summary,
                details = details,
                targetUid = targetUid,
                roomCode = roomCode,
                dbOverride = dbOverride
            )
        }
    }

    /**
     * Suspending audit log writer (bounded by [timeoutMs]) — used right before `signOut()` so
     * `request.auth` is still valid when writing `LOGOUT` to Firestore `appLogs`.
     */
    suspend fun logAndAwait(
        category: String,
        action: String,
        actorUid: String,
        actorUsername: String,
        summary: String,
        details: Map<String, Any> = emptyMap(),
        targetUid: String = "",
        roomCode: String = "",
        dbOverride: FirebaseFirestore? = null,
        timeoutMs: Long = 1_500L
    ) {
        withTimeoutOrNull(timeoutMs) {
            writeInternal(
                category = category,
                action = action,
                actorUid = actorUid,
                actorUsername = actorUsername,
                summary = summary,
                details = details,
                targetUid = targetUid,
                roomCode = roomCode,
                dbOverride = dbOverride
            )
        }
    }

    private suspend fun writeInternal(
        category: String,
        action: String,
        actorUid: String,
        actorUsername: String,
        summary: String,
        details: Map<String, Any>,
        targetUid: String,
        roomCode: String,
        dbOverride: FirebaseFirestore?
    ) {
        val ctx = appContext
        val liveUser = runCatching {
            val auth = if (ctx != null) {
                FirebaseProvider.getAuth(ctx).getOrNull()
            } else {
                FirebaseProvider.getAuth().getOrNull()
            }
            (auth ?: FirebaseAuth.getInstance()).currentUser
        }.getOrNull()

        // Firestore rules require isSignedIn() on appLogs create.
        // Safely skip if completely unauthenticated (e.g. failed login before auth) without throwing.
        if (liveUser == null) {
            Log.d(TAG, "Skipped unauthenticated audit log [$category/$action]: $summary")
            return
        }

        val resolvedUid = actorUid.trim().ifBlank { liveUser.uid }
        val resolvedUsername = actorUsername.trim()
            .removePrefix("@")
            .ifBlank {
                liveUser.email?.substringBefore("@")?.trim().orEmpty()
            }
            .take(48)

        val nowMs = System.currentTimeMillis()
        val cleanCategory = category.trim().uppercase().ifBlank { CAT_AUTH }.take(24)
        val cleanAction = action.trim().uppercase().ifBlank { "EVENT" }.take(64)
        if (dbOverride == null && cleanAction in SUPPRESSED_ACTIONS) {
            Log.d(TAG, "Quota-guarded local-only audit log [$cleanCategory/$cleanAction]: $summary")
            return
        }
        val cleanSummary = summary.trim().take(280)
        val cleanTargetUid = targetUid.trim().take(128)
        val cleanRoomCode = roomCode.trim().uppercase().take(24)
        val cleanDetails = sanitizeDetails(details)

        runCatching {
            val db = dbOverride ?: resolveFirestore(ctx) ?: return@runCatching
            val docRef = db.collection(COLLECTION_APP_LOGS).document()
            val docData = linkedMapOf<String, Any>(
                "logId" to docRef.id,
                "category" to cleanCategory,
                "action" to cleanAction,
                "eventType" to cleanAction,
                "actorUid" to resolvedUid,
                "uid" to resolvedUid,
                "actorUsername" to resolvedUsername,
                "username" to resolvedUsername,
                "targetUid" to cleanTargetUid,
                "roomCode" to cleanRoomCode,
                "summary" to cleanSummary,
                "details" to cleanDetails,
                "payload" to cleanDetails,
                "screen" to cleanCategory,
                "sessionId" to ActivityLogger.sessionId,
                "timestamp" to nowMs,
                "clientTimeMs" to nowMs
            )
            docRef.set(docData).await()
        }.onFailure { err ->
            Log.w(TAG, "Audit log write skipped [$cleanCategory/$cleanAction]: ${err.message}")
        }
    }

    private fun resolveFirestore(ctx: Context?): FirebaseFirestore? {
        return if (ctx != null) {
            FirebaseProvider.getFirestore(ctx).getOrNull()
        } else {
            FirebaseProvider.getFirestore().getOrNull()
        }
    }

    private fun sanitizeDetails(raw: Map<String, Any>): Map<String, Any> {
        if (raw.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, Any>(raw.size)
        for ((key, value) in raw) {
            if (key.isBlank() || key.contains("password", ignoreCase = true)) continue
            val cleanKey = key.take(64)
            val cleanVal: Any = when (value) {
                is String -> value.take(400)
                is Number, is Boolean -> value
                is List<*> -> value.mapNotNull { it?.toString()?.take(120) }.take(20)
                else -> value.toString().take(400)
            }
            out[cleanKey] = cleanVal
        }
        return out
    }
}
