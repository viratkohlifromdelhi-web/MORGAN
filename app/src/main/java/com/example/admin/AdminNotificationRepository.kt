package com.example.admin

import android.content.Context
import com.example.data.FirebaseProvider
import com.example.data.MorganHttpClient
import com.example.data.SupabaseConfig
import com.example.data.UserProfile
import com.example.notifications.AiPreviewVariation
import com.example.notifications.CronNotificationLog
import com.example.notifications.NotificationSchedule
import com.example.notifications.ScheduleFrequency
import com.example.notifications.SmartAutopilotConfig
import com.example.notifications.SmartBroadcastRequest
import com.example.notifications.SmartNotificationAudience
import com.example.notifications.SmartNotificationBadgeIcon
import com.example.notifications.SmartNotificationCta
import com.example.notifications.SmartNotificationEngine
import com.example.notifications.UserNotificationProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AdminNotificationTargetUser(
    val profile: UserProfile,
    val notificationProfile: UserNotificationProfile,
    val hasFcmToken: Boolean = false,
    val isSamplePreview: Boolean = false
) {
    val uid: String get() = profile.uid
    val displayName: String
        get() = profile.displayName.ifBlank {
            profile.username.ifBlank {
                notificationProfile.firstName.ifBlank { "Friend" }
            }
        }
    val handleLabel: String get() = if (isSamplePreview) "@sample" else profile.handleLabel
}

data class AiPreviewResult(
    val variations: List<AiPreviewVariation>,
    val modelUsed: String
)

data class BroadcastDispatchResult(
    val sentCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val message: String,
    val aiModelUsed: String = "",
    val logId: String = ""
)

/**
 * Super Admin repository backing the Smart Notification Studio:
 * - Reads/writes `notificationSchedules`, `notificationLogs`, `notificationConfig/autopilot`,
 *   and `users` (with `notificationProfile`) on the named Firestore DB (`FirebaseProvider.getFirestore()`).
 * - Invokes the Supabase Edge Function `/functions/v1/smart-notifications` with Firebase Auth ID token.
 * - Enforces `SuperAdminIdentity.SUPER_ADMIN_UID` strictly before every privileged mutation or dispatch.
 * - Never embeds or reads any Gemini API key on Android.
 */
class AdminNotificationRepository(
    private val db: FirebaseFirestore,
    private val authUidProvider: () -> String? = {
        FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid
    },
    private val idTokenProvider: suspend () -> String? = {
        withTimeoutOrNull(8_000L) {
            FirebaseProvider.getAuth().getOrNull()?.currentUser
                ?.getIdToken(false)
                ?.await()
                ?.token
        }
    }
) {
    constructor(context: Context) : this(
        db = FirebaseProvider.getFirestore(context.applicationContext).getOrThrow()
    )

    private val httpClient: OkHttpClient by lazy {
        MorganHttpClient.base.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun requireSuperAdminUid(): String {
        val uid = authUidProvider()?.trim().orEmpty()
        if (uid != SuperAdminIdentity.SUPER_ADMIN_UID) {
            throw SecurityException("Super Admin authorization required.")
        }
        return uid
    }

    private suspend fun requireFirebaseIdToken(): String {
        requireSuperAdminUid()
        val token = idTokenProvider()?.trim().orEmpty()
        if (token.isBlank()) {
            throw IllegalStateException("Unable to fetch Firebase Auth ID token.")
        }
        return token
    }

    private fun smartNotificationsUrl(): String =
        "${SupabaseConfig.url().trimEnd('/')}/functions/v1/smart-notifications"

    // -------------------------------------------------------------------------
    // Real-time observers
    // -------------------------------------------------------------------------

    fun observeTargetUsers(): Flow<Result<List<AdminNotificationTargetUser>>> = callbackFlow {
        val reg = db.collection(COLLECTION_USERS)
            .limit(150L)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(Exception("Failed to load users: ${error.message}", error)))
                    return@addSnapshotListener
                }
                val users = snapshot?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toTargetUser() }.getOrNull() }
                    ?.sortedWith(
                        compareByDescending<AdminNotificationTargetUser> { it.hasFcmToken }
                            .thenByDescending { it.notificationProfile.lastAppOpenAtMs }
                            .thenBy { it.displayName.lowercase() }
                    )
                    .orEmpty()
                trySend(Result.success(users))
            }
        awaitClose { reg.remove() }
    }

    suspend fun loadTargetUsers(): Result<List<AdminNotificationTargetUser>> = try {
        val snap = db.collection(COLLECTION_USERS).limit(150L).get().await()
        val list = snap.documents
            .mapNotNull { doc -> runCatching { doc.toTargetUser() }.getOrNull() }
            .sortedWith(
                compareByDescending<AdminNotificationTargetUser> { it.hasFcmToken }
                    .thenByDescending { it.notificationProfile.lastAppOpenAtMs }
                    .thenBy { it.displayName.lowercase() }
            )
        Result.success(list)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun observeSchedules(): Flow<Result<List<NotificationSchedule>>> = callbackFlow {
        val reg = db.collection(COLLECTION_SCHEDULES)
            .limit(50L)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(Exception("Failed to load schedules: ${error.message}", error)))
                    return@addSnapshotListener
                }
                val schedules = snapshot?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toNotificationSchedule() }.getOrNull() }
                    ?.sortedWith(
                        compareBy<NotificationSchedule> {
                            when (it.status.uppercase()) {
                                "ACTIVE" -> 0
                                "PAUSED" -> 1
                                else -> 2
                            }
                        }
                            .thenBy { if (it.nextRunAtMs > 0L) it.nextRunAtMs else Long.MAX_VALUE }
                            .thenByDescending { it.createdAtMs }
                    )
                    .orEmpty()
                trySend(Result.success(schedules))
            }
        awaitClose { reg.remove() }
    }

    fun observeAutopilotConfig(): Flow<Result<SmartAutopilotConfig>> = callbackFlow {
        val reg = db.collection(COLLECTION_CONFIG)
            .document(DOC_AUTOPILOT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(Exception("Failed to load Auto-Pilot config: ${error.message}", error)))
                    return@addSnapshotListener
                }
                val config = if (snapshot != null && snapshot.exists()) {
                    snapshot.toAutopilotConfig()
                } else {
                    SmartAutopilotConfig()
                }
                trySend(Result.success(config))
            }
        awaitClose { reg.remove() }
    }

    suspend fun loadAutopilotConfig(): Result<SmartAutopilotConfig> = try {
        val snap = db.collection(COLLECTION_CONFIG).document(DOC_AUTOPILOT).get().await()
        Result.success(if (snap.exists()) snap.toAutopilotConfig() else SmartAutopilotConfig())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun observeLogs(limit: Long = 40L): Flow<Result<List<CronNotificationLog>>> = callbackFlow {
        val reg = db.collection(COLLECTION_LOGS)
            .orderBy("ranAtMs", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(1L, 100L))
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(Exception("Failed to load notification logs: ${error.message}", error)))
                    return@addSnapshotListener
                }
                val logs = snapshot?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toCronNotificationLog() }.getOrNull() }
                    ?.sortedByDescending { it.ranAtMs }
                    .orEmpty()
                trySend(Result.success(logs))
            }
        awaitClose { reg.remove() }
    }

    // -------------------------------------------------------------------------
    // Schedule CRUD & 1-Tap Preset Seeding
    // -------------------------------------------------------------------------

    suspend fun createSchedule(schedule: NotificationSchedule): Result<NotificationSchedule> = try {
        val adminUid = requireSuperAdminUid()
        val nowMs = System.currentTimeMillis()
        val docRef = if (schedule.id.isNotBlank()) {
            db.collection(COLLECTION_SCHEDULES).document(schedule.id.trim())
        } else {
            db.collection(COLLECTION_SCHEDULES).document()
        }
        val normalized = schedule.copy(
            id = docRef.id,
            istHour = schedule.istHour.coerceIn(0, 23),
            istMinute = schedule.istMinute.coerceIn(0, 59),
            intervalValue = schedule.intervalValue.coerceAtLeast(1),
            status = schedule.status.ifBlank { "ACTIVE" }.uppercase(),
            createdAtMs = if (schedule.createdAtMs > 0L) schedule.createdAtMs else nowMs,
            createdByUid = adminUid
        )
        val computedNext = if (normalized.isActive) {
            SmartNotificationEngine.computeNextRunAtMs(normalized, nowMs)
        } else {
            0L
        }
        val finalSchedule = normalized.copy(nextRunAtMs = computedNext)
        docRef.set(finalSchedule.toFirestoreMap()).await()
        Result.success(finalSchedule)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateSchedule(schedule: NotificationSchedule): Result<NotificationSchedule> = try {
        requireSuperAdminUid()
        val id = schedule.id.trim()
        if (id.isBlank()) throw IllegalArgumentException("Schedule ID is missing.")
        val nowMs = System.currentTimeMillis()
        val normalized = schedule.copy(
            id = id,
            istHour = schedule.istHour.coerceIn(0, 23),
            istMinute = schedule.istMinute.coerceIn(0, 59),
            intervalValue = schedule.intervalValue.coerceAtLeast(1),
            status = schedule.status.ifBlank { "ACTIVE" }.uppercase()
        )
        val computedNext = if (normalized.isActive) {
            SmartNotificationEngine.computeNextRunAtMs(normalized, nowMs)
        } else {
            normalized.nextRunAtMs
        }
        val finalSchedule = normalized.copy(nextRunAtMs = computedNext)
        db.collection(COLLECTION_SCHEDULES)
            .document(id)
            .set(finalSchedule.toFirestoreMap(), SetOptions.merge())
            .await()
        Result.success(finalSchedule)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleScheduleActive(
        schedule: NotificationSchedule,
        active: Boolean
    ): Result<NotificationSchedule> = try {
        requireSuperAdminUid()
        val id = schedule.id.trim()
        if (id.isBlank()) throw IllegalArgumentException("Schedule ID is missing.")
        val nowMs = System.currentTimeMillis()
        val nextStatus = if (active) "ACTIVE" else "PAUSED"
        val draft = schedule.copy(status = nextStatus, lastSentAtMs = if (active) 0L else schedule.lastSentAtMs)
        val nextRunAtMs = if (active) {
            val candidate = SmartNotificationEngine.computeNextRunAtMs(draft, nowMs)
            if (candidate > 0L) candidate else SmartNotificationEngine.computeNextRunAtMs(
                draft.copy(oneTimeDateIst = ""),
                nowMs
            )
        } else {
            schedule.nextRunAtMs
        }
        val updated = schedule.copy(status = nextStatus, nextRunAtMs = nextRunAtMs)
        db.collection(COLLECTION_SCHEDULES)
            .document(id)
            .set(
                mapOf(
                    "status" to nextStatus,
                    "nextRunAtMs" to nextRunAtMs
                ),
                SetOptions.merge()
            )
            .await()
        Result.success(updated)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteSchedule(scheduleId: String): Result<Unit> = try {
        requireSuperAdminUid()
        val id = scheduleId.trim()
        if (id.isBlank()) throw IllegalArgumentException("Schedule ID is missing.")
        db.collection(COLLECTION_SCHEDULES).document(id).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun seedPreset(preset: NotificationSchedule): Result<NotificationSchedule> =
        createSchedule(preset)

    suspend fun seedPresets(existingSchedules: List<NotificationSchedule>): Result<Int> = try {
        val adminUid = requireSuperAdminUid()
        val existingIds = existingSchedules.map { it.id }.toSet()
        val presets = buildQuickSeedPresets(adminUid)
        val toInsert = presets.filter { it.id !in existingIds }
        val nowMs = System.currentTimeMillis()
        var seededCount = 0
        for (preset in toInsert) {
            val docRef = db.collection(COLLECTION_SCHEDULES).document(preset.id)
            val finalSchedule = preset.copy(
                createdAtMs = nowMs,
                createdByUid = adminUid,
                nextRunAtMs = SmartNotificationEngine.computeNextRunAtMs(preset, nowMs)
            )
            docRef.set(finalSchedule.toFirestoreMap()).await()
            seededCount++
        }
        Result.success(seededCount)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // -------------------------------------------------------------------------
    // Auto-Pilot Config
    // -------------------------------------------------------------------------

    suspend fun saveAutopilotConfig(config: SmartAutopilotConfig): Result<Unit> = try {
        requireSuperAdminUid()
        val safeCap = config.dailyAutoCap.coerceIn(1, 3)
        val payload = mapOf(
            "dailyAutoCap" to safeCap,
            "morningEnabled" to config.morningEnabled,
            "morningHourIst" to config.morningHourIst.coerceIn(0, 23),
            "morningMinuteIst" to config.morningMinuteIst.coerceIn(0, 59),
            "nudgeEnabled" to config.nudgeEnabled,
            "nudgeHourIst" to config.nudgeHourIst.coerceIn(0, 23),
            "nudgeMinuteIst" to config.nudgeMinuteIst.coerceIn(0, 59),
            "inactivityThresholdDays" to config.inactivityThresholdDays.coerceIn(1, 14),
            "eveningEnabled" to config.eveningEnabled,
            "eveningHourIst" to config.eveningHourIst.coerceIn(0, 23),
            "eveningMinuteIst" to config.eveningMinuteIst.coerceIn(0, 59),
            "geminiModel" to config.geminiModel.ifBlank { DEFAULT_GEMINI_MODEL }
        )
        db.collection(COLLECTION_CONFIG)
            .document(DOC_AUTOPILOT)
            .set(payload, SetOptions.merge())
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // -------------------------------------------------------------------------
    // Supabase Edge Function Calls (`smart-notifications`)
    // -------------------------------------------------------------------------

    suspend fun generateAiVariations(
        mood: String,
        customInstruction: String,
        baseTitle: String,
        baseBody: String,
        audience: SmartNotificationAudience
    ): Result<AiPreviewResult> = withContext(Dispatchers.IO) {
        try {
            val idToken = requireFirebaseIdToken()
            val bodyJson = JSONObject().apply {
                put("mode", "AI_PREVIEW")
                put("aiMood", mood.trim().ifBlank { "MORNING" })
                put("customInstruction", customInstruction.trim())
                put("title", baseTitle.trim())
                put("body", baseBody.trim())
                put("audience", audience.wire)
            }
            val responseJson = postEdgeFunction(idToken, bodyJson)
            val modelUsed = responseJson.optString("modelUsed").ifBlank { DEFAULT_GEMINI_MODEL }
            val variationsArr = responseJson.optJSONArray("variations") ?: JSONArray()
            val variations = buildList {
                for (i in 0 until variationsArr.length()) {
                    val obj = variationsArr.optJSONObject(i) ?: continue
                    val vTitle = obj.optString("title").trim()
                    val vBody = obj.optString("body").trim()
                    if (vTitle.isBlank() && vBody.isBlank()) continue
                    add(
                        AiPreviewVariation(
                            title = vTitle,
                            body = vBody,
                            subtext = obj.optString("subtext").trim(),
                            badgeIcon = SmartNotificationBadgeIcon.fromWire(obj.optString("badgeIcon")).wire,
                            ctaLabel = obj.optString("ctaLabel").trim().ifBlank {
                                SmartNotificationCta.fromDeepLink(obj.optString("deepLink")).label
                            },
                            deepLink = SmartNotificationCta.fromDeepLink(obj.optString("deepLink")).deepLink
                        )
                    )
                }
            }
            if (variations.isEmpty()) {
                Result.failure(IllegalStateException("Gemini returned no variations. Try another mood."))
            } else {
                Result.success(AiPreviewResult(variations = variations, modelUsed = modelUsed))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendBroadcastNow(
        request: SmartBroadcastRequest,
        isTestToSelf: Boolean = false
    ): Result<BroadcastDispatchResult> = withContext(Dispatchers.IO) {
        try {
            val adminUid = requireSuperAdminUid()
            val idToken = requireFirebaseIdToken()
            val effectiveAudience = if (isTestToSelf) {
                SmartNotificationAudience.SPECIFIC_USERS.wire
            } else {
                request.audience.ifBlank { SmartNotificationAudience.ALL.wire }
            }
            val effectiveTargets = if (isTestToSelf) {
                listOf(adminUid)
            } else {
                request.targetUids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            }
            val bodyJson = JSONObject().apply {
                put("mode", "SEND_NOW")
                put("title", request.title.trim())
                put("body", request.body.trim())
                put("subtext", request.subtext.trim())
                put("badgeIcon", SmartNotificationBadgeIcon.fromWire(request.badgeIcon).wire)
                put("ctaLabel", request.ctaLabel.trim().ifBlank {
                    SmartNotificationCta.fromDeepLink(request.deepLink).label
                })
                put("deepLink", SmartNotificationCta.fromDeepLink(request.deepLink).deepLink)
                put("audience", effectiveAudience)
                put("targetUids", JSONArray(effectiveTargets))
                put("aiMood", request.aiMood.trim())
                put("customInstruction", request.customInstruction.trim())
                put("priorityOverride", isTestToSelf || request.priorityOverride)
                put("allowDuringQuietHours", isTestToSelf || request.allowDuringQuietHours)
                if (request.scheduleId.isNotBlank()) {
                    put("scheduleId", request.scheduleId.trim())
                }
            }
            val responseJson = postEdgeFunction(idToken, bodyJson)
            Result.success(responseJson.toBroadcastDispatchResult(fallbackMessage = if (isTestToSelf) "Test sent to your device." else "Broadcast dispatched."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun runScheduleNow(
        schedule: NotificationSchedule
    ): Result<BroadcastDispatchResult> = withContext(Dispatchers.IO) {
        try {
            val idToken = requireFirebaseIdToken()
            val cta = schedule.ctaEnum
            val bodyJson = JSONObject().apply {
                put("mode", "PROCESS_SCHEDULES")
                put("scheduleId", schedule.id.trim())
                put("forceRun", true)
                put("title", schedule.title.trim())
                put("body", schedule.body.trim())
                put("subtext", schedule.subtext.trim())
                put("badgeIcon", schedule.badgeIconEnum.wire)
                put("ctaLabel", cta.label)
                put("deepLink", cta.deepLink)
                put("audience", schedule.audienceEnum.wire)
                put("targetUids", JSONArray(schedule.targetUids))
                put("aiMood", schedule.aiMood.trim())
                put("customInstruction", schedule.customInstruction.trim())
                put("allowDuringQuietHours", schedule.allowDuringQuietHours)
                put("priorityOverride", schedule.priorityOverride)
            }
            val responseJson = postEdgeFunction(idToken, bodyJson)
            Result.success(responseJson.toBroadcastDispatchResult(fallbackMessage = "Schedule executed."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun postEdgeFunction(idToken: String, payload: JSONObject): JSONObject {
        val url = smartNotificationsUrl()
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("apikey", SupabaseConfig.publishableKey())
            .header("Authorization", "Bearer $idToken")
            .header("x-firebase-token", idToken)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            val parsed = runCatching {
                if (rawBody.isNotBlank()) JSONObject(rawBody) else JSONObject()
            }.getOrDefault(JSONObject())
            if (!response.isSuccessful) {
                val errMsg = parsed.optString("error")
                    .ifBlank { parsed.optString("message") }
                    .ifBlank { "HTTP ${response.code}: ${rawBody.take(180)}" }
                throw IllegalStateException(errMsg)
            }
            return parsed
        }
    }

    // -------------------------------------------------------------------------
    // Parsing & Mapping Helpers
    // -------------------------------------------------------------------------

    private fun JSONObject.toBroadcastDispatchResult(fallbackMessage: String): BroadcastDispatchResult {
        val sent = optInt("sentCount", optInt("sent", 0))
        val skipped = optInt("skippedCount", optInt("skipped", 0))
        val failed = optInt("failedCount", optInt("failed", 0))
        val model = optString("aiModelUsed", optString("modelUsed", ""))
        val logId = optString("logId", "")
        val message = optString("message").ifBlank { fallbackMessage }
        return BroadcastDispatchResult(
            sentCount = sent,
            skippedCount = skipped,
            failedCount = failed,
            message = message,
            aiModelUsed = model,
            logId = logId
        )
    }

    private fun DocumentSnapshot.toTargetUser(): AdminNotificationTargetUser {
        val rawUid = safeString("uid").ifBlank { id }
        val rawNotifMap = runCatching { get("notificationProfile") as? Map<*, *> }.getOrNull()
        val notifProfile = UserNotificationProfile.fromMap(rawNotifMap)
        val fcmToken = safeString("fcmToken").trim()
        val fcmTokens = (runCatching { get("fcmTokens") as? List<*> }.getOrNull())
            ?.mapNotNull { (it as? String)?.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val displayName = safeString("displayName").ifBlank { safeString("name") }
        val user = UserProfile(
            id = id,
            uid = rawUid,
            username = safeString("username"),
            displayName = displayName,
            photoURL = safeString("photoURL"),
            lastSeen = safeTimestamp("lastSeen"),
            lastActiveAt = safeTimestamp("lastActiveAt"),
            ludoMatchesPlayed = safeInt("ludoMatchesPlayed"),
            ludoWins = safeInt("ludoWins"),
            fcmToken = fcmToken,
            fcmTokens = fcmTokens
        )
        return AdminNotificationTargetUser(
            profile = user,
            notificationProfile = notifProfile,
            hasFcmToken = fcmToken.isNotBlank() || fcmTokens.isNotEmpty()
        )
    }

    private fun DocumentSnapshot.toNotificationSchedule(): NotificationSchedule {
        val rawDays = (runCatching { get("daysOfWeek") as? List<*> }.getOrNull())
            ?.mapNotNull { (it as? Number)?.toInt() }
            ?.filter { it in 1..7 }
            ?.distinct()
            ?.sorted()
            .orEmpty()
        val rawTargets = (runCatching { get("targetUids") as? List<*> }.getOrNull())
            ?.mapNotNull { (it as? String)?.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        return NotificationSchedule(
            id = safeString("id").ifBlank { id },
            title = safeString("title"),
            body = safeString("body"),
            subtext = safeString("subtext"),
            frequency = safeString("frequency", ScheduleFrequency.DAILY.wire),
            intervalValue = safeInt("intervalValue", 1).coerceAtLeast(1),
            daysOfWeek = rawDays,
            istHour = safeInt("istHour", 8).coerceIn(0, 23),
            istMinute = safeInt("istMinute", 0).coerceIn(0, 59),
            oneTimeDateIst = safeString("oneTimeDateIst"),
            audience = safeString("audience", SmartNotificationAudience.ALL.wire),
            targetUids = rawTargets,
            badgeIcon = safeString("badgeIcon", SmartNotificationBadgeIcon.SUN.wire),
            cta = safeString("cta", SmartNotificationCta.OPEN_APP.deepLink),
            aiDynamicRewrite = safeBoolean("aiDynamicRewrite", true),
            aiMood = safeString("aiMood", "MORNING"),
            customInstruction = safeString("customInstruction"),
            allowDuringQuietHours = safeBoolean("allowDuringQuietHours", false),
            priorityOverride = safeBoolean("priorityOverride", false),
            status = safeString("status", "ACTIVE").uppercase(),
            nextRunAtMs = safeLong("nextRunAtMs", 0L),
            lastSentAtMs = safeLong("lastSentAtMs", 0L),
            lastSentCount = safeInt("lastSentCount", 0),
            totalSentRuns = safeInt("totalSentRuns", 0),
            createdAtMs = safeLong("createdAtMs", 0L),
            createdByUid = safeString("createdByUid")
        )
    }

    private fun DocumentSnapshot.toAutopilotConfig(): SmartAutopilotConfig = SmartAutopilotConfig(
        dailyAutoCap = safeInt("dailyAutoCap", 3).coerceIn(1, 3),
        morningEnabled = safeBoolean("morningEnabled", true),
        morningHourIst = safeInt("morningHourIst", 8).coerceIn(0, 23),
        morningMinuteIst = safeInt("morningMinuteIst", 0).coerceIn(0, 59),
        nudgeEnabled = safeBoolean("nudgeEnabled", true),
        nudgeHourIst = safeInt("nudgeHourIst", 16).coerceIn(0, 23),
        nudgeMinuteIst = safeInt("nudgeMinuteIst", 30).coerceIn(0, 59),
        inactivityThresholdDays = safeInt("inactivityThresholdDays", 2).coerceIn(1, 14),
        eveningEnabled = safeBoolean("eveningEnabled", true),
        eveningHourIst = safeInt("eveningHourIst", 20).coerceIn(0, 23),
        eveningMinuteIst = safeInt("eveningMinuteIst", 30).coerceIn(0, 59),
        geminiModel = safeString("geminiModel", DEFAULT_GEMINI_MODEL).ifBlank { DEFAULT_GEMINI_MODEL },
        lastHeartbeatAtMs = safeLong("lastHeartbeatAtMs", 0L)
    )

    private fun DocumentSnapshot.toCronNotificationLog(): CronNotificationLog = CronNotificationLog(
        id = safeString("id").ifBlank { id },
        ranAtMs = safeLong("ranAtMs", safeTimestamp("createdAt")?.toDate()?.time ?: 0L),
        mode = safeString("mode"),
        sentCount = safeInt("sentCount", 0),
        skippedCount = safeInt("skippedCount", 0),
        failedCount = safeInt("failedCount", 0),
        aiModelUsed = safeString("aiModelUsed"),
        sampleTitle = safeString("sampleTitle"),
        sampleBody = safeString("sampleBody"),
        status = safeString("status"),
        error = safeString("error")
    )

    private fun NotificationSchedule.toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "title" to title,
        "body" to body,
        "subtext" to subtext,
        "frequency" to frequencyEnum.wire,
        "intervalValue" to intervalValue.coerceAtLeast(1),
        "daysOfWeek" to daysOfWeek.filter { it in 1..7 }.distinct().sorted(),
        "istHour" to istHour.coerceIn(0, 23),
        "istMinute" to istMinute.coerceIn(0, 59),
        "oneTimeDateIst" to oneTimeDateIst,
        "audience" to audienceEnum.wire,
        "targetUids" to targetUids.filter { it.isNotBlank() }.distinct(),
        "badgeIcon" to badgeIconEnum.wire,
        "cta" to ctaEnum.deepLink,
        "aiDynamicRewrite" to aiDynamicRewrite,
        "aiMood" to aiMood,
        "customInstruction" to customInstruction,
        "allowDuringQuietHours" to allowDuringQuietHours,
        "priorityOverride" to priorityOverride,
        "status" to status.ifBlank { "ACTIVE" }.uppercase(),
        "nextRunAtMs" to nextRunAtMs,
        "lastSentAtMs" to lastSentAtMs,
        "lastSentCount" to lastSentCount,
        "totalSentRuns" to totalSentRuns,
        "createdAtMs" to createdAtMs,
        "createdByUid" to createdByUid
    )

    private fun DocumentSnapshot.safeString(field: String, default: String = ""): String =
        (runCatching { get(field) }.getOrNull() as? String) ?: default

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
            is Timestamp -> raw.toDate().time
            else -> default
        }

    private fun DocumentSnapshot.safeTimestamp(field: String): Timestamp? =
        runCatching { getTimestamp(field) }.getOrNull()

    companion object {
        const val COLLECTION_USERS = "users"
        const val COLLECTION_SCHEDULES = "notificationSchedules"
        const val COLLECTION_LOGS = "notificationLogs"
        const val COLLECTION_CONFIG = "notificationConfig"
        const val DOC_AUTOPILOT = "autopilot"
        const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        const val PRESET_GOOD_MORNING_ID = "preset_daily_good_morning"
        const val PRESET_NYE_2027_ID = "preset_happy_new_year_2027"
        const val PRESET_WEEKEND_PARTY_ID = "preset_weekend_party_push"
        const val PRESET_INACTIVITY_STATS_ID = "preset_inactivity_stats_check"

        fun buildQuickSeedPresets(adminUid: String): List<NotificationSchedule> = listOf(
            NotificationSchedule(
                id = PRESET_GOOD_MORNING_ID,
                title = "Good morning, /first_name!",
                body = "Fresh coffee, fresh banter, and your /fav_game board is waiting. Ready for a quick warm-up?",
                subtext = "MORGAN • GOOD MORNING",
                frequency = ScheduleFrequency.DAILY.wire,
                istHour = 8,
                istMinute = 0,
                audience = SmartNotificationAudience.ALL.wire,
                badgeIcon = SmartNotificationBadgeIcon.SUN.wire,
                cta = SmartNotificationCta.OPEN_APP.deepLink,
                aiDynamicRewrite = true,
                aiMood = "MORNING",
                allowDuringQuietHours = false,
                status = "ACTIVE",
                createdByUid = adminUid
            ),
            NotificationSchedule(
                id = PRESET_NYE_2027_ID,
                title = "Happy New Year 2027, /first_name!",
                body = "New year, new winning streaks! Here is to /wins wins becoming double in 2027. Celebrate with the squad!",
                subtext = "MORGAN • NEW YEAR 2027",
                frequency = ScheduleFrequency.ONE_TIME.wire,
                oneTimeDateIst = "2027-01-01",
                istHour = 0,
                istMinute = 0,
                audience = SmartNotificationAudience.ALL.wire,
                badgeIcon = SmartNotificationBadgeIcon.FIREWORK.wire,
                cta = SmartNotificationCta.OPEN_APP.deepLink,
                aiDynamicRewrite = true,
                aiMood = "NEW_YEAR",
                customInstruction = "Celebrate Happy New Year 2027 with warm excitement and playful energy.",
                allowDuringQuietHours = true,
                priorityOverride = true,
                status = "ACTIVE",
                createdByUid = adminUid
            ),
            NotificationSchedule(
                id = PRESET_WEEKEND_PARTY_ID,
                title = "Weekend squad time, /first_name!",
                body = "You are sitting at a /win_rate win rate across /games matches. Drop into Ludo or Chess tonight!",
                subtext = "MORGAN • WEEKEND",
                frequency = ScheduleFrequency.WEEKLY.wire,
                daysOfWeek = listOf(6, 7),
                istHour = 18,
                istMinute = 0,
                audience = SmartNotificationAudience.ALL.wire,
                badgeIcon = SmartNotificationBadgeIcon.PARTY.wire,
                cta = SmartNotificationCta.PLAY_LUDO.deepLink,
                aiDynamicRewrite = true,
                aiMood = "WEEKEND",
                allowDuringQuietHours = false,
                status = "ACTIVE",
                createdByUid = adminUid
            ),
            NotificationSchedule(
                id = PRESET_INACTIVITY_STATS_ID,
                title = "Rematch waiting, /first_name?",
                body = "It has been /game_days days since your last match. Defend your /win_rate win rate in /fav_game!",
                subtext = "MORGAN • YOUR STATS",
                frequency = ScheduleFrequency.DAILY.wire,
                istHour = 17,
                istMinute = 0,
                audience = SmartNotificationAudience.INACTIVE_GAME.wire,
                badgeIcon = SmartNotificationBadgeIcon.TROPHY.wire,
                cta = SmartNotificationCta.VIEW_HISTORY.deepLink,
                aiDynamicRewrite = true,
                aiMood = "STATS",
                allowDuringQuietHours = false,
                status = "ACTIVE",
                createdByUid = adminUid
            )
        )

        /**
         * Matches server-side audience filters for live confirmation counts and schedule badges.
         */
        fun filterAudienceUsers(
            users: List<AdminNotificationTargetUser>,
            audience: SmartNotificationAudience,
            targetUids: List<String>,
            nowMs: Long = System.currentTimeMillis(),
            inactivityThresholdDays: Int = 2
        ): List<AdminNotificationTargetUser> {
            val realUsers = users.filterNot { it.isSamplePreview }
            val thresholdMs = inactivityThresholdDays.coerceAtLeast(1).toLong() * SmartNotificationEngine.DAY_MS
            val targetSet = targetUids.map { it.trim() }.filter { it.isNotBlank() }.toSet()
            return when (audience) {
                SmartNotificationAudience.ALL -> realUsers
                SmartNotificationAudience.SPECIFIC_USERS -> realUsers.filter { it.uid in targetSet }
                SmartNotificationAudience.INACTIVE_CHAT -> realUsers.filter { user ->
                    val np = user.notificationProfile
                    (np.lastChatSentAtMs > 0L && (nowMs - np.lastChatSentAtMs) >= thresholdMs) ||
                        (np.lastChatSentAtMs == 0L && np.lastAppOpenAtMs > 0L && (nowMs - np.lastAppOpenAtMs) >= thresholdMs)
                }
                SmartNotificationAudience.INACTIVE_GAME -> realUsers.filter { user ->
                    val np = user.notificationProfile
                    (np.lastGamePlayedAtMs > 0L && (nowMs - np.lastGamePlayedAtMs) >= thresholdMs) ||
                        (np.lastGamePlayedAtMs == 0L && np.lastAppOpenAtMs > 0L && (nowMs - np.lastAppOpenAtMs) >= thresholdMs)
                }
                SmartNotificationAudience.ACTIVE_PLAYERS -> realUsers.filter { user ->
                    val np = user.notificationProfile
                    np.gamesPlayed7d >= 1 || (np.lastGamePlayedAtMs > 0L && (nowMs - np.lastGamePlayedAtMs) < 7L * SmartNotificationEngine.DAY_MS)
                }
            }
        }

        /**
         * Realistic fallback preview profiles shown ONLY in the live preview card when Firestore
         * users haven't loaded yet. Never counted as real broadcast targets.
         */
        fun samplePreviewUsers(nowMs: Long = System.currentTimeMillis()): List<AdminNotificationTargetUser> = listOf(
            AdminNotificationTargetUser(
                profile = UserProfile(uid = "sample_aarav", username = "aarav", displayName = "Aarav Mehta"),
                notificationProfile = UserNotificationProfile(
                    firstName = "Aarav",
                    lastChatSentAtMs = nowMs - 3L * SmartNotificationEngine.DAY_MS,
                    lastGamePlayedAtMs = nowMs - 2L * SmartNotificationEngine.DAY_MS,
                    lastAppOpenAtMs = nowMs - 6L * SmartNotificationEngine.HOUR_MS,
                    gamesPlayedTotal = 28,
                    gamesWonTotal = 18,
                    gamesPlayed7d = 6,
                    gamesWon7d = 4,
                    favoriteGame = "LUDO"
                ),
                hasFcmToken = true,
                isSamplePreview = true
            ),
            AdminNotificationTargetUser(
                profile = UserProfile(uid = "sample_priya", username = "priya", displayName = "Priya Nair"),
                notificationProfile = UserNotificationProfile(
                    firstName = "Priya",
                    lastChatSentAtMs = nowMs - 5L * SmartNotificationEngine.HOUR_MS,
                    lastGamePlayedAtMs = nowMs - 4L * SmartNotificationEngine.DAY_MS,
                    lastAppOpenAtMs = nowMs - 3L * SmartNotificationEngine.HOUR_MS,
                    gamesPlayedTotal = 15,
                    gamesWonTotal = 11,
                    gamesPlayed7d = 3,
                    gamesWon7d = 2,
                    favoriteGame = "CHESS"
                ),
                hasFcmToken = true,
                isSamplePreview = true
            ),
            AdminNotificationTargetUser(
                profile = UserProfile(uid = "sample_kabir", username = "kabir", displayName = "Kabir Sharma"),
                notificationProfile = UserNotificationProfile(
                    firstName = "Kabir",
                    lastChatSentAtMs = nowMs - 1L * SmartNotificationEngine.DAY_MS,
                    lastGamePlayedAtMs = nowMs - 9L * SmartNotificationEngine.HOUR_MS,
                    lastAppOpenAtMs = nowMs - 1L * SmartNotificationEngine.HOUR_MS,
                    gamesPlayedTotal = 42,
                    gamesWonTotal = 21,
                    gamesPlayed7d = 9,
                    gamesWon7d = 5,
                    favoriteGame = "TTT"
                ),
                hasFcmToken = true,
                isSamplePreview = true
            )
        )
    }
}
