package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.data.FirebaseProvider
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, debounced activity tracker writing user engagement metadata and
 * notification preferences into `users/{uid}.notificationProfile` on the named
 * Firestore database via [FirebaseProvider.getFirestore].
 *
 * Strictly off-main-thread with zero listener attached on HomeScreen.
 */
object UserActivityTracker {
    private const val TAG = "UserActivityTracker"
    private const val FIELD_PROFILE = "notificationProfile"
    private const val PREFS_NAME = "morgan_activity_tracker_throttle"
    private const val APP_OPEN_DEBOUNCE_MS = 30L * 60L * 1000L
    private const val CHAT_SENT_DEBOUNCE_MS = 15L * 60L * 1000L
    private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastAppOpenWriteMs = ConcurrentHashMap<String, Long>()
    private val lastChatSentWriteMs = ConcurrentHashMap<String, Long>()

    fun extractFirstName(displayName: String?): String =
        SmartNotificationEngine.extractFirstName(displayName, fallback = "Friend")

    private fun localOffsetMinutes(): Int {
        val rawMin = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        return if (rawMin in -720..840) rawMin else SmartNotificationEngine.IST_OFFSET_MIN
    }

    /**
     * Records an app open for [uid], debounced to avoid redundant Firestore writes.
     */
    fun recordAppOpen(context: Context, uid: String, displayName: String? = null) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return
        val appContext = context.applicationContext
        FirebaseProvider.bindContext(appContext)

        val nowMs = System.currentTimeMillis()
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevMs = maxOf(lastAppOpenWriteMs[cleanUid] ?: 0L, prefs.getLong("app_open_$cleanUid", 0L))
        if (nowMs - prevMs < APP_OPEN_DEBOUNCE_MS) return
        lastAppOpenWriteMs[cleanUid] = nowMs
        prefs.edit().putLong("app_open_$cleanUid", nowMs).apply()

        scope.launch {
            runCatching {
                val db = FirebaseProvider.getFirestore(appContext).getOrThrow()
                val profileUpdate = buildMap<String, Any> {
                    put("lastAppOpenAtMs", nowMs)
                    put("timezoneOffsetMin", localOffsetMinutes())
                    val first = displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { extractFirstName(it) }
                    if (!first.isNullOrBlank()) {
                        put("firstName", first)
                    }
                }
                db.collection("users").document(cleanUid)
                    .set(mapOf(FIELD_PROFILE to profileUpdate), SetOptions.merge())
                    .await()
            }.onFailure { err ->
                lastAppOpenWriteMs.remove(cleanUid, nowMs)
                Log.w(TAG, "recordAppOpen skipped: ${err.message}")
            }
        }
    }

    /**
     * Fire-and-forget update after a chat message succeeds. Never blocks message delivery.
     */
    fun recordChatSent(uid: String, displayName: String? = null) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val prevMs = lastChatSentWriteMs[cleanUid] ?: 0L
        if (nowMs - prevMs < CHAT_SENT_DEBOUNCE_MS) return
        lastChatSentWriteMs[cleanUid] = nowMs

        scope.launch {
            runCatching {
                val db = FirebaseProvider.getFirestore().getOrThrow()
                val profileUpdate = buildMap<String, Any> {
                    put("lastChatSentAtMs", nowMs)
                    put("timezoneOffsetMin", localOffsetMinutes())
                    val first = displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { extractFirstName(it) }
                    if (!first.isNullOrBlank()) {
                        put("firstName", first)
                    }
                }
                db.collection("users").document(cleanUid)
                    .set(mapOf(FIELD_PROFILE to profileUpdate), SetOptions.merge())
                    .await()
            }.onFailure { err ->
                lastChatSentWriteMs.remove(cleanUid, nowMs)
                Log.w(TAG, "recordChatSent skipped: ${err.message}")
            }
        }
    }

    /**
     * Records a completed game match off the main thread, updating total & 7-day counters,
     * favorite game, and `lastGamePlayedAtMs`.
     */
    fun recordMatchCompleted(
        uid: String,
        displayName: String? = null,
        gameType: String,
        won: Boolean,
        totalGamesHint: Int? = null,
        totalWinsHint: Int? = null
    ) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return
        val normalizedGame = gameType.trim().uppercase(Locale.US).ifBlank { "LUDO" }
        val nowMs = System.currentTimeMillis()

        scope.launch {
            runCatching {
                val db = FirebaseProvider.getFirestore().getOrThrow()
                val docRef = db.collection("users").document(cleanUid)
                val snap = runCatching { docRef.get().await() }.getOrNull()
                val rawMap = snap?.get(FIELD_PROFILE) as? Map<*, *>
                val existing = UserNotificationProfile.fromMap(rawMap)
                val existingWindowStart = (rawMap?.get("stats7dWindowStartMs") as? Number)?.toLong() ?: 0L
                val existingGameCounts = (rawMap?.get("gameCounts") as? Map<*, *>)
                    ?.entries
                    ?.mapNotNull { (k, v) ->
                        val key = k?.toString()?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        val count = (v as? Number)?.toInt() ?: return@mapNotNull null
                        key to count.coerceAtLeast(0)
                    }
                    ?.toMap()
                    ?.toMutableMap()
                    ?: mutableMapOf()

                val windowExpired = existingWindowStart <= 0L || (nowMs - existingWindowStart) >= SEVEN_DAYS_MS
                val nextWindowStart = if (windowExpired) nowMs else existingWindowStart
                val nextGames7d = (if (windowExpired) 0 else existing.gamesPlayed7d.coerceAtLeast(0)) + 1
                val nextWins7d = (if (windowExpired) 0 else existing.gamesWon7d.coerceAtLeast(0)) + if (won) 1 else 0

                val nextGamesTotal = maxOf(existing.gamesPlayedTotal.coerceAtLeast(0) + 1, totalGamesHint?.coerceAtLeast(0) ?: 0)
                val nextWinsTotal = maxOf(existing.gamesWonTotal.coerceAtLeast(0) + if (won) 1 else 0, totalWinsHint?.coerceAtLeast(0) ?: 0)
                    .coerceAtMost(nextGamesTotal)

                existingGameCounts[normalizedGame] = (existingGameCounts[normalizedGame] ?: 0) + 1
                val nextFavorite = existingGameCounts.maxByOrNull { it.value }?.key ?: normalizedGame

                val resolvedFirst = displayName?.trim()?.takeIf { it.isNotEmpty() }
                    ?.let { extractFirstName(it) }
                    ?: existing.firstName.ifBlank {
                        snap?.getString("displayName")?.let { extractFirstName(it) }.orEmpty()
                    }

                val profileUpdate = buildMap<String, Any> {
                    if (resolvedFirst.isNotBlank()) put("firstName", resolvedFirst)
                    put("timezoneOffsetMin", localOffsetMinutes())
                    put("lastGamePlayedAtMs", nowMs)
                    put("gamesPlayedTotal", nextGamesTotal)
                    put("gamesWonTotal", nextWinsTotal)
                    put("gamesPlayed7d", nextGames7d)
                    put("gamesWon7d", nextWins7d)
                    put("stats7dWindowStartMs", nextWindowStart)
                    put("favoriteGame", nextFavorite)
                    put("gameCounts", existingGameCounts)
                }
                docRef.set(mapOf(FIELD_PROFILE to profileUpdate), SetOptions.merge()).await()
            }.onFailure { err ->
                Log.w(TAG, "recordMatchCompleted skipped: ${err.message}")
            }
        }
    }

    /**
     * Persists user smart notification toggles and quiet-hours schedule via merge write.
     */
    fun updatePreferences(
        uid: String,
        enableMorning: Boolean,
        enableFunAndSeasonal: Boolean,
        enableActivityNudges: Boolean,
        quietHoursEnabled: Boolean,
        quietHoursStartHour: Int = 22,
        quietHoursStartMinute: Int = 30,
        quietHoursEndHour: Int = 7
    ) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return

        scope.launch {
            runCatching {
                val db = FirebaseProvider.getFirestore().getOrThrow()
                val prefUpdate = mapOf<String, Any>(
                    "enableMorningGreeting" to enableMorning,
                    "enableFunAndSeasonal" to enableFunAndSeasonal,
                    "enableActivityNudges" to enableActivityNudges,
                    "quietHoursEnabled" to quietHoursEnabled,
                    "quietHoursStartHour" to quietHoursStartHour.coerceIn(0, 23),
                    "quietHoursStartMinute" to quietHoursStartMinute.coerceIn(0, 59),
                    "quietHoursEndHour" to quietHoursEndHour.coerceIn(0, 23),
                    "timezoneOffsetMin" to localOffsetMinutes()
                )
                db.collection("users").document(cleanUid)
                    .set(mapOf(FIELD_PROFILE to prefUpdate), SetOptions.merge())
                    .await()
            }.onFailure { err ->
                Log.w(TAG, "updatePreferences failed: ${err.message}")
            }
        }
    }

    /**
     * Observes `users/{uid}.notificationProfile`. Attach only on the Profile settings screen
     * (never on HomeScreen) to avoid extra listeners or list jitter.
     */
    fun observeProfile(uid: String): Flow<UserNotificationProfile> = callbackFlow {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) {
            trySend(UserNotificationProfile())
            awaitClose {}
            return@callbackFlow
        }
        val db = FirebaseProvider.getFirestore().getOrNull()
        if (db == null) {
            trySend(UserNotificationProfile())
            awaitClose {}
            return@callbackFlow
        }

        val registration = db.collection("users").document(cleanUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeProfile error: ${error.message}")
                    return@addSnapshotListener
                }
                val rawMap = snapshot?.get(FIELD_PROFILE) as? Map<*, *>
                trySend(UserNotificationProfile.fromMap(rawMap))
            }

        awaitClose { runCatching { registration.remove() } }
    }.distinctUntilChanged()
}
