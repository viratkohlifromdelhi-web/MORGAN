package com.example.history

import android.content.Context
import android.util.Log
import com.example.data.FirebaseProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Named-DB Firestore repository for public Match History & Analysis:
 * - `matchHistory/{matchId}` (idempotent deterministic `matchId = "${roomId}_${startedAtMs}"`)
 * - `matchHistory/{matchId}/replay/timeline_{chunkIndex}` (chunked under 1 MiB)
 * - Lazy throttled [backfillLegacyMatches] scanning finished RTDB rooms without fabricating moves.
 */
object MatchHistoryRepository {
    private const val TAG = "MatchHistoryRepo"
    const val COLLECTION_MATCH_HISTORY = "matchHistory"
    const val SUBCOLLECTION_REPLAY = "replay"
    private const val PREFS_NAME = "morgan_match_history_prefs"
    private const val KEY_LAST_BACKFILL_MS = "last_legacy_backfill_ms"
    private const val BACKFILL_COOLDOWN_MS = 10L * 60L * 1000L // 10 min

    private val backfillRunning = AtomicBoolean(false)
    private val recordedNotificationMatchIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private const val FRESH_MATCH_ACTIVITY_WINDOW_MS = 5L * 60L * 1000L

    @Volatile
    private var cachedRecentMatches: List<MatchHistoryRecord> = emptyList()

    fun getCachedRecent(): List<MatchHistoryRecord> = cachedRecentMatches

    /**
     * Atomically writes a finished match summary & chunked replay once.
     * Uses merge semantics so linking `recordingIds` before/after never collides.
     */
    suspend fun saveMatchOnce(
        record: MatchHistoryRecord,
        events: List<MatchReplayEvent>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid.orEmpty()
            val matchId = record.matchId.ifBlank { MatchAnalyzer.buildMatchId(record.roomId, record.startedAtMs) }
            val docRef = firestore.collection(COLLECTION_MATCH_HISTORY).document(matchId)

            val existing = runCatching { docRef.get().await() }.getOrNull()
            val isLegacyUpgrade = existing != null && existing.exists() && existing.getBoolean("isLegacyRecord") == true
            if (existing != null && existing.exists()) {
                if (!isLegacyUpgrade) {
                    val isFreshMatch = record.endedAtMs > 0L &&
                        kotlin.math.abs(System.currentTimeMillis() - record.endedAtMs) <= FRESH_MATCH_ACTIVITY_WINDOW_MS
                    if (isFreshMatch) {
                        recordMatchActivityIfEligible(authUid, record.copy(matchId = matchId))
                    }
                    return@runCatching matchId
                }
            }

            val chunks = MatchAnalyzer.chunkReplayEvents(events)
            val savedRecord = record.copy(
                matchId = matchId,
                hasDetailedReplay = events.isNotEmpty(),
                replayChunkCount = chunks.size,
                savedByUid = record.savedByUid.ifBlank { authUid }
            )

            docRef.set(recordToMap(savedRecord), SetOptions.merge()).await()

            chunks.forEachIndexed { index, chunkEvents ->
                val chunkPayload = mapOf(
                    "chunkIndex" to index,
                    "events" to chunkEvents.map { eventToMap(it) }
                )
                docRef.collection(SUBCOLLECTION_REPLAY)
                    .document("timeline_$index")
                    .set(chunkPayload, SetOptions.merge())
                    .await()
            }

            cachedRecentMatches = (listOf(savedRecord) + cachedRecentMatches.filterNot { it.matchId == matchId })
                .sortedByDescending { it.endedAtMs }
                .take(100)

            if (!isLegacyUpgrade) {
                recordMatchActivityIfEligible(authUid, savedRecord)
            }

            matchId
        }.onFailure { err ->
            Log.w(TAG, "saveMatchOnce failed for ${record.matchId}: ${err.message}")
        }
    }

    private fun recordMatchActivityIfEligible(authUid: String, record: MatchHistoryRecord) {
        if (authUid.isBlank() || record.isLegacyRecord || record.matchId.isBlank()) return
        val myEntry = record.players.firstOrNull { !it.isBot && it.uid == authUid } ?: return
        if (!recordedNotificationMatchIds.add(record.matchId)) return
        val didWin = myEntry.isWinner ||
            record.winnerUid == authUid ||
            authUid in record.winnerUids
        com.example.notifications.UserActivityTracker.recordMatchCompleted(
            uid = authUid,
            displayName = myEntry.displayName.takeIf { it.isNotBlank() },
            gameType = record.gameType,
            won = didWin
        )
    }

    /**
     * Associates a Music Vault Game Recording ID with a Match History record.
     */
    suspend fun linkRecordingToMatch(matchId: String, recordingId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanMatch = matchId.trim()
                val cleanRec = recordingId.trim()
                if (cleanMatch.isBlank() || cleanRec.isBlank()) {
                    throw IllegalArgumentException("Missing matchId or recordingId")
                }
                val firestore = FirebaseProvider.getFirestore().getOrThrow()
                firestore.collection(COLLECTION_MATCH_HISTORY)
                    .document(cleanMatch)
                    .set(
                        mapOf("recordingIds" to FieldValue.arrayUnion(cleanRec)),
                        SetOptions.merge()
                    )
                    .await()
                Unit
            }
        }

    fun observeRecentMatches(limit: Long = 60L): Flow<List<MatchHistoryRecord>> = callbackFlow {
        if (cachedRecentMatches.isNotEmpty()) {
            trySend(cachedRecentMatches)
        }
        val firestore = FirebaseProvider.getFirestore().getOrNull()
        val authUser = FirebaseProvider.getAuth().getOrNull()?.currentUser
        if (firestore == null || authUser == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }

        val reg = firestore.collection(COLLECTION_MATCH_HISTORY)
            .orderBy("endedAtMs", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeRecentMatches error: ${error.message}")
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    runCatching { parseMatchDocument(doc.id, doc.data) }.getOrNull()
                }.orEmpty()
                cachedRecentMatches = list
                trySend(list)
            }

        awaitClose { runCatching { reg.remove() } }
    }

    suspend fun fetchMatchesPage(
        playerUid: String? = null,
        gameType: MatchGameType? = null,
        mode: MatchMode? = null,
        limit: Long = 30L,
        endBeforeMs: Long? = null
    ): Result<List<MatchHistoryRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            var query: Query = firestore.collection(COLLECTION_MATCH_HISTORY)
            if (!playerUid.isNullOrBlank()) {
                query = query.whereArrayContains("participantUids", playerUid.trim())
            }
            if (gameType != null) {
                query = query.whereEqualTo("gameType", gameType.wire)
            }
            if (mode != null) {
                query = query.whereEqualTo("mode", mode.wire)
            }
            query = query.orderBy("endedAtMs", Query.Direction.DESCENDING)
            if (endBeforeMs != null && endBeforeMs > 0L) {
                query = query.whereLessThan("endedAtMs", endBeforeMs)
            }
            val snap = query.limit(limit).get().await()
            snap.documents.mapNotNull { doc ->
                runCatching { parseMatchDocument(doc.id, doc.data) }.getOrNull()
            }
        }
    }

    suspend fun loadMatchById(matchId: String): Result<MatchHistoryRecord?> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = matchId.trim()
            if (clean.isBlank()) return@runCatching null
            cachedRecentMatches.firstOrNull { it.matchId == clean }?.let { cached ->
                if (cached.endedAtMs > 0L) return@runCatching cached
            }
            val firestore = FirebaseProvider.getFirestore().getOrThrow()
            val doc = firestore.collection(COLLECTION_MATCH_HISTORY).document(clean).get().await()
            if (!doc.exists()) null else parseMatchDocument(doc.id, doc.data)
        }
    }

    suspend fun loadReplayEvents(matchId: String, chunkCount: Int): Result<List<MatchReplayEvent>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = matchId.trim()
                if (clean.isBlank() || chunkCount <= 0) return@runCatching emptyList()
                val firestore = FirebaseProvider.getFirestore().getOrThrow()
                val out = mutableListOf<MatchReplayEvent>()
                val replayCol = firestore.collection(COLLECTION_MATCH_HISTORY)
                    .document(clean)
                    .collection(SUBCOLLECTION_REPLAY)
                val snap = replayCol.orderBy("chunkIndex", Query.Direction.ASCENDING).get().await()
                snap.documents.forEach { doc ->
                    val rawEvents = doc.get("events") as? List<*> ?: return@forEach
                    rawEvents.forEach { item ->
                        val m = item as? Map<*, *> ?: return@forEach
                        out.add(parseReplayEvent(m))
                    }
                }
                out.sortedBy { it.seq }
            }
        }

    /**
     * Lazily scans finished RTDB room nodes & existing Firestore chess recent match summaries
     * to backfill legacy history entries (`isLegacyRecord = true`, `hasDetailedReplay = false`).
     * Never fabricates dice rolls or move logs.
     */
    suspend fun backfillLegacyMatches(context: Context, force: Boolean = false): Int =
        withContext(Dispatchers.IO) {
            if (!backfillRunning.compareAndSet(false, true)) return@withContext 0
            try {
                val appCtx = context.applicationContext
                val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val lastMs = prefs.getLong(KEY_LAST_BACKFILL_MS, 0L)
                val nowMs = System.currentTimeMillis()
                if (!force && (nowMs - lastMs) < BACKFILL_COOLDOWN_MS) return@withContext 0

                val authUid = FirebaseProvider.getAuth().getOrNull()?.currentUser?.uid
                    ?: return@withContext 0
                val rtdb = FirebaseProvider.getRealtimeDatabase().getOrNull()
                val firestore = FirebaseProvider.getFirestore().getOrNull() ?: return@withContext 0

                var importedCount = 0

                // 1) Scan current user's Chess recentMatches summary in Firestore users/{uid}
                runCatching {
                    val userDoc = firestore.collection("users").document(authUid).get().await()
                    val myName = userDoc.getString("displayName").orEmpty()
                        .ifBlank { userDoc.getString("username").orEmpty() }
                        .ifBlank { "Player" }
                    val myPhoto = userDoc.getString("photoURL").orEmpty()
                    val chessStatsMap = userDoc.get("chessStats") as? Map<*, *>
                    val recent = chessStatsMap?.get("recentMatches") as? List<*>
                    recent?.forEach { entry ->
                        val map = entry as? Map<*, *> ?: return@forEach
                        val rawMatchId = (map["matchId"] as? String).orEmpty().trim()
                        val playedAt = (map["playedAtMs"] as? Number)?.toLong() ?: 0L
                        if (rawMatchId.isBlank() || playedAt <= 0L) return@forEach
                        val oppUid = (map["opponentUid"] as? String).orEmpty()
                        val oppName = (map["opponentName"] as? String).orEmpty().ifBlank { "Opponent" }
                        val result = (map["result"] as? String).orEmpty().uppercase()
                        val reason = (map["reason"] as? String).orEmpty().ifBlank { "Legacy chess summary" }
                        val opening = (map["openingName"] as? String).orEmpty()
                        val tc = (map["timeControl"] as? String).orEmpty()
                        val sanList = (map["movesSan"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                        val winnerUid = when (result) {
                            "WIN" -> authUid
                            "LOSS" -> oppUid
                            else -> ""
                        }
                        val players = listOf(
                            MatchPlayerEntry(
                                uid = authUid,
                                displayName = myName,
                                photoUrl = myPhoto,
                                seat = 0,
                                colorHex = "#6EA8FF",
                                rank = if (winnerUid == authUid || winnerUid.isBlank()) 1 else 2,
                                isWinner = winnerUid == authUid
                            ),
                            MatchPlayerEntry(
                                uid = oppUid.ifBlank { "opp_$rawMatchId" },
                                displayName = oppName,
                                seat = 1,
                                colorHex = "#F472B6",
                                rank = if (winnerUid == oppUid && oppUid.isNotBlank()) 1 else 2,
                                isWinner = winnerUid == oppUid && oppUid.isNotBlank()
                            )
                        )
                        val record = MatchAnalyzer.buildLegacyRecord(
                            roomId = rawMatchId,
                            roomCode = rawMatchId.take(6).uppercase(),
                            gameType = MatchGameType.CHESS,
                            mode = MatchMode.ONLINE,
                            startedAtMs = playedAt,
                            endedAtMs = playedAt,
                            players = players,
                            winnerUid = winnerUid,
                            resultReason = reason,
                            configLabel = tc,
                            openingName = opening,
                            movesSan = sanList
                        )
                        val exists = runCatching {
                            firestore.collection(COLLECTION_MATCH_HISTORY).document(record.matchId).get().await().exists()
                        }.getOrDefault(false)
                        if (!exists) {
                            firestore.collection(COLLECTION_MATCH_HISTORY)
                                .document(record.matchId)
                                .set(recordToMap(record), SetOptions.merge())
                                .await()
                            importedCount++
                        }
                    }
                }

                // 2) Best-effort scan of finished RTDB rooms (only readable rooms allowed by RTDB rules)
                if (rtdb != null) {
                    val roomRoots = listOf(
                        "ludoRooms" to MatchGameType.LUDO,
                        "snakesRooms" to MatchGameType.SNAKES,
                        "chessRooms" to MatchGameType.CHESS,
                        "dotsRooms" to MatchGameType.DOTS
                    )
                    roomRoots.forEach { (rootName, defaultType) ->
                        runCatching {
                            val snap = rtdb.reference.child(rootName).get().await()
                            snap.children.forEach { roomSnap ->
                                val status = roomSnap.child("meta/status").value?.toString()?.lowercase().orEmpty()
                                if (status != "finished") return@forEach
                                val roomKey = roomSnap.key.orEmpty()
                                val gameType = when {
                                    roomKey.startsWith("SP_") -> MatchGameType.STRIKE
                                    roomKey.startsWith("TTT_") -> MatchGameType.TICTACTOE
                                    else -> defaultType
                                }
                                val createdAt = (roomSnap.child("meta/createdAt").value as? Number)?.toLong() ?: 0L
                                val endedAt = (roomSnap.child("meta/updatedAt").value as? Number)?.toLong() ?: createdAt
                                if (createdAt <= 0L) return@forEach
                                val playersSnap = roomSnap.child("players")
                                val winnerSingle = roomSnap.child("game/winnerUid").value?.toString().orEmpty()
                                    .ifBlank { roomSnap.child("game/seriesWinnerUid").value?.toString().orEmpty() }
                                val winnerList = roomSnap.child("game/winnerUids").children
                                    .mapNotNull { it.value?.toString()?.takeIf(String::isNotBlank) }
                                    .ifEmpty { listOfNotNull(winnerSingle.takeIf(String::isNotBlank)) }
                                val entries = playersSnap.children.mapIndexed { idx, pSnap ->
                                    val uid = pSnap.child("uid").value?.toString().orEmpty().ifBlank { pSnap.key.orEmpty() }
                                    val isWin = uid in winnerList
                                    MatchPlayerEntry(
                                        uid = uid,
                                        displayName = pSnap.child("displayName").value?.toString().orEmpty()
                                            .ifBlank { pSnap.child("username").value?.toString().orEmpty() }
                                            .ifBlank { "Player" },
                                        username = pSnap.child("username").value?.toString().orEmpty(),
                                        photoUrl = pSnap.child("photoUrl").value?.toString().orEmpty(),
                                        seat = (pSnap.child("seat").value as? Number)?.toInt() ?: idx,
                                        rank = if (isWin) 1 else idx + 2,
                                        isWinner = isWin
                                    )
                                }
                                if (entries.isEmpty()) return@forEach
                                val record = MatchAnalyzer.buildLegacyRecord(
                                    roomId = roomKey,
                                    roomCode = roomKey.removePrefix("SP_").removePrefix("TTT_"),
                                    gameType = gameType,
                                    startedAtMs = createdAt,
                                    endedAtMs = endedAt.coerceAtLeast(createdAt),
                                    players = entries,
                                    winnerUid = if (winnerList.size == 1) winnerList.first() else "",
                                    winnerUids = winnerList,
                                    resultReason = "Legacy room summary"
                                )
                                val exists = runCatching {
                                    firestore.collection(COLLECTION_MATCH_HISTORY).document(record.matchId).get().await().exists()
                                }.getOrDefault(false)
                                if (!exists) {
                                    firestore.collection(COLLECTION_MATCH_HISTORY)
                                        .document(record.matchId)
                                        .set(recordToMap(record), SetOptions.merge())
                                        .await()
                                    importedCount++
                                }
                            }
                        }
                    }
                }

                prefs.edit().putLong(KEY_LAST_BACKFILL_MS, nowMs).apply()
                importedCount
            } finally {
                backfillRunning.set(false)
            }
        }

    private fun recordToMap(r: MatchHistoryRecord): Map<String, Any> = mapOf(
        "matchId" to r.matchId,
        "roomId" to r.roomId,
        "roomCode" to r.roomCode,
        "gameType" to r.gameType,
        "mode" to r.mode,
        "startedAtMs" to r.startedAtMs,
        "endedAtMs" to r.endedAtMs,
        "durationMs" to r.durationMs,
        "participantUids" to r.participantUids,
        "players" to r.players.map {
            mapOf(
                "uid" to it.uid,
                "displayName" to it.displayName,
                "username" to it.username,
                "photoUrl" to it.photoUrl,
                "seat" to it.seat,
                "colorHex" to it.colorHex,
                "rank" to it.rank,
                "score" to it.score,
                "isBot" to it.isBot,
                "isWinner" to it.isWinner,
                "stats" to it.stats
            )
        },
        "winnerUid" to r.winnerUid,
        "winnerUids" to r.winnerUids,
        "winnerName" to r.winnerName,
        "resultReason" to r.resultReason,
        "isDraw" to r.isDraw,
        "isLegacyRecord" to r.isLegacyRecord,
        "hasDetailedReplay" to r.hasDetailedReplay,
        "replayChunkCount" to r.replayChunkCount,
        "recordingIds" to r.recordingIds,
        "keyInsights" to r.keyInsights,
        "highlights" to r.highlights.map {
            mapOf(
                "id" to it.id,
                "label" to it.label,
                "value" to it.value,
                "summary" to it.summary,
                "tone" to it.tone
            )
        },
        "metrics" to r.metrics,
        "diceHistogram" to mapOf(
            "counts" to r.diceHistogram.counts,
            "totalRolls" to r.diceHistogram.totalRolls,
            "sixes" to r.diceHistogram.sixes,
            "doubleSixes" to r.diceHistogram.doubleSixes,
            "overshoots" to r.diceHistogram.overshoots,
            "luckDeltaPct" to r.diceHistogram.luckDeltaPct
        ),
        "materialCurve" to r.materialCurve,
        "scoreDiffCurve" to r.scoreDiffCurve,
        "openingName" to r.openingName,
        "movesSan" to r.movesSan,
        "configLabel" to r.configLabel,
        "savedByUid" to r.savedByUid
    )

    private fun eventToMap(e: MatchReplayEvent): Map<String, Any> = mapOf(
        "seq" to e.seq,
        "tsOffsetMs" to e.tsOffsetMs,
        "actorUid" to e.actorUid,
        "actorName" to e.actorName,
        "type" to e.type,
        "summary" to e.summary,
        "isKeyMoment" to e.isKeyMoment,
        "diceValue" to e.diceValue,
        "fromPos" to e.fromPos,
        "toPos" to e.toPos,
        "san" to e.san,
        "uci" to e.uci,
        "fenAfter" to e.fenAfter,
        "materialDiffWhite" to e.materialDiffWhite,
        "scoreDelta" to e.scoreDelta
    )

    private fun parseMatchDocument(docId: String, data: Map<String, Any>?): MatchHistoryRecord? {
        if (data == null) return null
        val players = (data["players"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            @Suppress("UNCHECKED_CAST")
            val rawStats = (m["stats"] as? Map<*, *>)?.entries?.associate { (k, v) ->
                k.toString() to ((v as? Number)?.toLong() ?: 0L)
            }.orEmpty()
            MatchPlayerEntry(
                uid = (m["uid"] as? String).orEmpty(),
                displayName = (m["displayName"] as? String).orEmpty(),
                username = (m["username"] as? String).orEmpty(),
                photoUrl = (m["photoUrl"] as? String).orEmpty(),
                seat = (m["seat"] as? Number)?.toInt() ?: 0,
                colorHex = (m["colorHex"] as? String).orEmpty().ifBlank { "#7C5CFF" },
                rank = (m["rank"] as? Number)?.toInt() ?: 1,
                score = (m["score"] as? Number)?.toInt() ?: 0,
                isBot = (m["isBot"] as? Boolean) ?: false,
                isWinner = (m["isWinner"] as? Boolean) ?: false,
                stats = rawStats
            )
        }.orEmpty()

        val highlights = (data["highlights"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            MatchHighlight(
                id = (m["id"] as? String).orEmpty(),
                label = (m["label"] as? String).orEmpty(),
                value = (m["value"] as? String).orEmpty(),
                summary = (m["summary"] as? String).orEmpty(),
                tone = (m["tone"] as? String).orEmpty().ifBlank { "sky" }
            )
        }.orEmpty()

        val histMap = data["diceHistogram"] as? Map<*, *>
        val histCounts = (histMap?.get("counts") as? List<*>)?.map { (it as? Number)?.toInt() ?: 0 }
            ?.takeIf { it.size == 6 } ?: listOf(0, 0, 0, 0, 0, 0)
        val diceHistogram = DiceHistogramStats(
            counts = histCounts,
            totalRolls = (histMap?.get("totalRolls") as? Number)?.toInt() ?: 0,
            sixes = (histMap?.get("sixes") as? Number)?.toInt() ?: 0,
            doubleSixes = (histMap?.get("doubleSixes") as? Number)?.toInt() ?: 0,
            overshoots = (histMap?.get("overshoots") as? Number)?.toInt() ?: 0,
            luckDeltaPct = (histMap?.get("luckDeltaPct") as? Number)?.toDouble() ?: 0.0
        )

        val metrics = (data["metrics"] as? Map<*, *>)?.entries?.associate { (k, v) ->
            k.toString() to ((v as? Number)?.toLong() ?: 0L)
        }.orEmpty()

        return MatchHistoryRecord(
            matchId = (data["matchId"] as? String).orEmpty().ifBlank { docId },
            roomId = (data["roomId"] as? String).orEmpty(),
            roomCode = (data["roomCode"] as? String).orEmpty(),
            gameType = (data["gameType"] as? String).orEmpty().ifBlank { MatchGameType.LUDO.wire },
            mode = (data["mode"] as? String).orEmpty().ifBlank { MatchMode.ONLINE.wire },
            startedAtMs = (data["startedAtMs"] as? Number)?.toLong() ?: 0L,
            endedAtMs = (data["endedAtMs"] as? Number)?.toLong() ?: 0L,
            durationMs = (data["durationMs"] as? Number)?.toLong() ?: 0L,
            participantUids = (data["participantUids"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            players = players,
            winnerUid = (data["winnerUid"] as? String).orEmpty(),
            winnerUids = (data["winnerUids"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            winnerName = (data["winnerName"] as? String).orEmpty(),
            resultReason = (data["resultReason"] as? String).orEmpty(),
            isDraw = (data["isDraw"] as? Boolean) ?: false,
            isLegacyRecord = (data["isLegacyRecord"] as? Boolean) ?: false,
            hasDetailedReplay = (data["hasDetailedReplay"] as? Boolean) ?: false,
            replayChunkCount = (data["replayChunkCount"] as? Number)?.toInt() ?: 0,
            recordingIds = (data["recordingIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            keyInsights = (data["keyInsights"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            highlights = highlights,
            metrics = metrics,
            diceHistogram = diceHistogram,
            materialCurve = (data["materialCurve"] as? List<*>)?.map { (it as? Number)?.toInt() ?: 0 }.orEmpty(),
            scoreDiffCurve = (data["scoreDiffCurve"] as? List<*>)?.map { (it as? Number)?.toInt() ?: 0 }.orEmpty(),
            openingName = (data["openingName"] as? String).orEmpty(),
            movesSan = (data["movesSan"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            configLabel = (data["configLabel"] as? String).orEmpty(),
            savedByUid = (data["savedByUid"] as? String).orEmpty()
        )
    }

    private fun parseReplayEvent(m: Map<*, *>): MatchReplayEvent = MatchReplayEvent(
        seq = (m["seq"] as? Number)?.toInt() ?: 0,
        tsOffsetMs = (m["tsOffsetMs"] as? Number)?.toLong() ?: 0L,
        actorUid = (m["actorUid"] as? String).orEmpty(),
        actorName = (m["actorName"] as? String).orEmpty(),
        type = (m["type"] as? String).orEmpty().ifBlank { "MOVE" },
        summary = (m["summary"] as? String).orEmpty(),
        isKeyMoment = (m["isKeyMoment"] as? Boolean) ?: false,
        diceValue = (m["diceValue"] as? Number)?.toInt() ?: 0,
        fromPos = (m["fromPos"] as? Number)?.toInt() ?: -1,
        toPos = (m["toPos"] as? Number)?.toInt() ?: -1,
        san = (m["san"] as? String).orEmpty(),
        uci = (m["uci"] as? String).orEmpty(),
        fenAfter = (m["fenAfter"] as? String).orEmpty(),
        materialDiffWhite = (m["materialDiffWhite"] as? Number)?.toInt() ?: 0,
        scoreDelta = (m["scoreDelta"] as? Number)?.toInt() ?: 0
    )
}
