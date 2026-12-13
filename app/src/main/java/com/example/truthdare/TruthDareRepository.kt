package com.example.truthdare

import android.util.Log
import com.google.firebase.database.ServerValue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.Timestamp
import com.example.data.commitRoomChange
import com.example.data.commitIfCurrent
import com.example.data.FirebaseProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Authoritative real-time Firebase RTDB state machine for Group Chat Truth & Dare (`truth_or_dare/{chatId}`).
 *
 * Strictly enforces:
 * - No repeat performers (`completedPerformers` crossed out on the wheel)
 * - No repeat askers (`usedAskers`, with graceful fallback only on the final pair edge case)
 * - Deterministic 5.2s–6.0s physics wheel target angle synchronized across all GC phones
 * - Multi-user live Approval gate (`approvals`) unlocking 1–10 Rating (`ratings`)
 * - Automatic Final Leaderboard once every participant has performed once
 */
class TruthDareRepository {

    companion object {
        private const val TAG = "TruthDareRepository"
        private const val PRIMARY_ROOT = "truth_or_dare"
        const val MIN_SPIN_DURATION_MS = 5_200L
        const val MAX_SPIN_DURATION_MS = 6_000L

        private fun sanitizeKey(chatId: String): String =
            chatId.trim().replace(Regex("[.#$\\[\\]/]"), "_")
    }

    private fun rtdb(): FirebaseDatabase = FirebaseProvider.getRealtimeDatabase().getOrThrow()

    private fun primaryRef(chatId: String): DatabaseReference =
        rtdb().getReference(PRIMARY_ROOT).child(sanitizeKey(chatId))

    private suspend fun <T> withSessionRef(chatId: String, block: suspend (DatabaseReference) -> T): Result<T> =
        try {
            Result.success(block(primaryRef(chatId)))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }

    private suspend fun DatabaseReference.advance(session: TruthDareSession, updates: Map<String, Any>) =
        commitIfCurrent(updates, "status" to session.status.wire,
            "currentRound/spinStartAtMs" to session.currentRound.spinStartAtMs,
            "currentRound/roundNumber" to session.currentRound.roundNumber)

    suspend fun finishLeaderboard(session: TruthDareSession): Result<Unit> = withSessionRef(session.chatId) { ref ->
        check(session.status == TruthDareStatus.ROUND_RESULT && session.allPlayersCompleted())
        ref.advance(session, mapOf("status" to TruthDareStatus.LEADERBOARD.wire, "updatedAtMs" to System.currentTimeMillis()))
    }

    fun observeSession(chatId: String): Flow<TruthDareSession?> = callbackFlow {
        val cleanId = chatId.trim()
        if (cleanId.isBlank() || cleanId.startsWith("__warm_")) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val db = FirebaseProvider.getRealtimeDatabase().getOrNull()
        if (db == null) {
            trySend(null)
            close()
            return@callbackFlow
        }

        val currentRef = primaryRef(cleanId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val session = if (snapshot.exists()) parseSession(cleanId, snapshot) else null
                trySend(session?.takeUnless { it.status == TruthDareStatus.IDLE && it.participants.isEmpty() })
            }
            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "observeSession cancelled: ${error.message}")
                trySend(null)
            }
        }
        currentRef.addValueEventListener(listener)
        awaitClose { currentRef.removeEventListener(listener) }
    }

    /**
     * 1-tap Group Chat launch: initializes all GC participants, clears history, and immediately
     * launches the first 5.2s–6.0s physics wheel spin (`SPINNING_PLAYER`).
     */
    suspend fun startGroupSession(
        chatId: String,
        hostUid: String,
        players: List<TruthDarePlayer>
    ): Result<Unit> = withSessionRef(chatId) { ref ->
        val deduped = players.distinctBy { it.uid }.filter { it.uid.isNotBlank() }
        if (deduped.size < 2) {
            throw IllegalStateException("Need at least 2 group members to start Truth & Dare.")
        }
        val participantIds = deduped.map { it.uid }
        val initialScores = deduped.associate { p ->
            p.uid to scoreToMap(PlayerTdScore(uid = p.uid))
        }
        val firstRound = buildNextSpinRound(
            roundNumber = 1,
            orderedParticipants = participantIds,
            completedPerformers = emptyList(),
            startAngle = 0f
        )
        val nowMs = System.currentTimeMillis()
        val payload = mapOf(
            "chatId" to chatId,
            "hostUid" to hostUid,
            "status" to TruthDareStatus.SPINNING_PLAYER.wire,
            "participants" to participantIds,
            "members" to participantIds.associateWith { true },
            "players" to playersToMap(deduped),
            "completedPerformers" to emptyList<String>(),
            "usedAskers" to emptyList<String>(),
            "currentRound" to roundToMap(firstRound),
            "scores" to initialScores,
            "leaderboardSaved" to false,
            "updatedAtMs" to nowMs
        )
        check(hostUid in participantIds)
        val previous = ref.get().await()
        check(!previous.exists() || previous.child("status").value in listOf(TruthDareStatus.LEADERBOARD.wire, TruthDareStatus.IDLE.wire)) {
            "A game is already in progress."
        }
        val expected = previous.child("currentRound/spinStartAtMs").value
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        ref.runTransaction(object : com.google.firebase.database.Transaction.Handler {
            override fun doTransaction(data: com.google.firebase.database.MutableData): com.google.firebase.database.Transaction.Result {
                if (data.child("currentRound/spinStartAtMs").value != expected ||
                    data.child("status").value != previous.child("status").value) return com.google.firebase.database.Transaction.abort()
                data.value = payload
                return com.google.firebase.database.Transaction.success(data)
            }
            override fun onComplete(error: DatabaseError?, committed: Boolean, snapshot: DataSnapshot?) {
                if (committed) done.complete(Unit)
                else done.completeExceptionally(error?.toException() ?: IllegalStateException("Game already started."))
            }
        }, false)
        done.await()
    }

    /**
     * Called once the synchronized 5–6s physics spin wheel finishes settling on the performer.
     */
    suspend fun finishSpin(session: TruthDareSession): Result<Unit> = withSessionRef(session.chatId) { ref ->
        if (session.status != TruthDareStatus.SPINNING_PLAYER) return@withSessionRef
        ref.advance(session,
            mapOf(
                "status" to TruthDareStatus.CHOOSING_TD.wire,
                "updatedAtMs" to System.currentTimeMillis()
            )
        )
    }

    /**
     * Step 2: Performer chooses TRUTH or DARE -> immediately broadcasts choice to everyone
     * and transitions into `DISCUSS_PICK_ASKER` so the group can chat & tap "Pick Random Asker".
     */
    suspend fun selectChoice(
        session: TruthDareSession,
        choice: TruthDareChoice
    ): Result<Unit> = withSessionRef(session.chatId) { ref ->
        if (choice == TruthDareChoice.NONE) return@withSessionRef
        ref.advance(session,
            mapOf(
                "status" to TruthDareStatus.DISCUSS_PICK_ASKER.wire,
                "currentRound/choice" to choice.wire,
                "updatedAtMs" to System.currentTimeMillis()
            )
        )
    }

    /**
     * Step 3: Randomly picks an unused Asker (`eligibleAskers = participants - performer - usedAskers`,
     * falling back cleanly to `participants - performer` only if empty on the final-pair edge case).
     * Adds chosen Asker to `usedAskers` so nobody gets two chances to ask.
     */
    suspend fun pickRandomAsker(session: TruthDareSession): Result<String> = withSessionRef(session.chatId) { ref ->
        val eligible = session.eligibleAskerUids()
        if (eligible.isEmpty()) {
            throw IllegalStateException("No eligible asker available.")
        }
        val chosenAskerUid = eligible.random()
        val nextUsedAskers = (session.usedAskers + chosenAskerUid).distinct()
        ref.advance(session,
            mapOf(
                "status" to TruthDareStatus.ASKER_PROMPTING.wire,
                "usedAskers" to nextUsedAskers,
                "currentRound/askerUid" to chosenAskerUid,
                "currentRound/promptText" to "",
                "currentRound/promptAudioUrl" to "",
                "currentRound/promptAudioDurationSec" to 0,
                "updatedAtMs" to System.currentTimeMillis()
            )
        )
        chosenAskerUid
    }

    /**
     * Step 4: Asker sends their typed Truth/Dare prompt and/or uploaded Voice Note (Supabase `chat` bucket)
     * -> transitions to `PERFORMING_APPROVAL` while keeping chat 100% live underneath.
     */
    suspend fun submitAskerPrompt(
        session: TruthDareSession,
        promptText: String,
        promptAudioUrl: String = "",
        promptAudioDurationSec: Int = 0
    ): Result<Unit> = withSessionRef(session.chatId) { ref ->
        val cleanText = promptText.trim()
        val cleanAudio = promptAudioUrl.trim()
        if (cleanText.isBlank() && cleanAudio.isBlank()) {
            throw IllegalArgumentException("Type a prompt or record a voice note first.")
        }
        ref.advance(session,
            mapOf(
                "status" to TruthDareStatus.PERFORMING_APPROVAL.wire,
                "currentRound/promptText" to cleanText,
                "currentRound/promptAtMs" to ServerValue.TIMESTAMP,
                "currentRound/promptAudioUrl" to cleanAudio,
                "currentRound/promptAudioDurationSec" to promptAudioDurationSec.coerceAtLeast(0),
                "currentRound/approvals" to emptyMap<String, Boolean>(),
                "currentRound/ratings" to emptyMap<String, Int>(),
                "currentRound/avgRating" to 0.0,
                "updatedAtMs" to System.currentTimeMillis()
            )
        )
    }

    private fun messages(chatId: String) = FirebaseProvider.getFirestore().getOrThrow()
        .collection("chats").document(chatId).collection("messages")

    private fun DocumentSnapshot.qualifies(round: TruthDareRound) = round.acceptsResponse(
        sender = getString("senderId").orEmpty(),
        sentAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        type = getString("type").orEmpty(),
        text = getString("text").orEmpty(),
        media = !getString("mediaUrl").isNullOrBlank() ||
            (get("mediaUrls") as? List<*>)?.any { it is String && it.isNotBlank() } == true,
        deleted = getBoolean("deleted") == true || getBoolean("deletedForEveryone") == true,
        pending = metadata.hasPendingWrites() || metadata.isFromCache,
        hasPoll = get("poll") is Map<*, *>
    )

    // A legacy in-progress round has no reliable server cutoff. Require a fresh reply.
    suspend fun initializePromptTime(session: TruthDareSession) = withSessionRef(session.chatId) { ref ->
        require(session.status == TruthDareStatus.PERFORMING_APPROVAL)
        ref.commitIfCurrent(mapOf("currentRound/promptAtMs" to ServerValue.TIMESTAMP),
            "status" to session.status.wire, "currentRound/promptAtMs" to null,
            "currentRound/spinStartAtMs" to session.currentRound.spinStartAtMs)
    }

    fun observeResponse(chatId: String, round: TruthDareRound): Flow<String?> = callbackFlow {
        val listener = messages(chatId)
            .whereGreaterThan("createdAt", Timestamp(java.util.Date(round.promptAtMs)))
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) close(error)
                else trySend(snapshot?.documents?.firstOrNull { it.qualifies(round) }?.id)
            }
        awaitClose { listener.remove() }
    }

    /**
     * Step 5: Check a committed group response before allowing a participant to approve.
     * The instant ALL other players (`participants - performerUid`) approve, automatically unlocks `RATING`.
     */
    suspend fun approveCompletion(
        session: TruthDareSession,
        approverUid: String,
        responseId: String
    ): Result<Unit> = withSessionRef(session.chatId) { ref ->
        if (session.status != TruthDareStatus.PERFORMING_APPROVAL) return@withSessionRef
        if (approverUid.isBlank() || approverUid == session.currentRound.performerUid) return@withSessionRef

        val required = session.otherPlayerUids().toSet()
        require(approverUid in required && responseId.isNotBlank() && '/' !in responseId)
        val round = session.currentRound
        val response = messages(session.chatId).document(responseId).get(Source.SERVER).await()
        check(response.exists() && response.qualifies(round)) { "Wait for a new message from the performer." }
        ref.commitRoomChange { data ->
            if (data.child("status").value != session.status.wire ||
                data.child("currentRound/spinStartAtMs").value != session.currentRound.spinStartAtMs) return@commitRoomChange false
            if (data.child("currentRound/promptAtMs").value != round.promptAtMs ||
                data.child("currentRound/performerUid").value != round.performerUid ||
                data.child("currentRound/roundNumber").value != round.roundNumber.toLong()) return@commitRoomChange false
            val approvals = data.child("currentRound/approvals")
            approvals.child(approverUid).value = true
            if (required.all { approvals.child(it).value == true }) data.child("status").value = TruthDareStatus.RATING.wire
            data.child("updatedAtMs").value = System.currentTimeMillis()
            true
        }
    }

    /**
     * Step 6: Every non-performer submits a 1–10 rating. Once ALL other players have submitted,
     * computes average score, adds it to `scores[performerUid]`, crosses `performerUid` out in
     * `completedPerformers`, and advances to `ROUND_RESULT`.
     */
    suspend fun submitRating(
        session: TruthDareSession,
        voterUid: String,
        rating: Int
    ): Result<Unit> = withSessionRef(session.chatId) { ref ->
        if (session.status != TruthDareStatus.RATING) return@withSessionRef
        if (voterUid.isBlank() || voterUid == session.currentRound.performerUid) return@withSessionRef

        val required = session.otherPlayerUids().toSet()
        require(voterUid in required)
        ref.commitRoomChange { data ->
            if (data.child("status").value != session.status.wire ||
                data.child("currentRound/spinStartAtMs").value != session.currentRound.spinStartAtMs) return@commitRoomChange false
            val ratings = data.child("currentRound/ratings")
            ratings.child(voterUid).value = rating.coerceIn(1, 10)
            val votes = required.mapNotNull { (ratings.child(it).value as? Number)?.toInt()?.takeIf { v -> v in 1..10 } }
            if (votes.size == required.size) {
                val uid = session.currentRound.performerUid
                val avg = (votes.average() * 10.0).roundToInt() / 10.0
                val score = data.child("scores/$uid")
                val total = (score.child("totalPoints").value as? Number)?.toDouble() ?: 0.0
                val played = (score.child("roundsPlayed").value as? Number)?.toInt() ?: 0
                score.value = scoreToMap(PlayerTdScore(uid = uid, totalPoints = ((total + avg) * 10).roundToInt() / 10.0,
                    roundsPlayed = played + 1, lastRating = avg, completed = true))
                data.child("completedPerformers").value = (session.completedPerformers + uid).distinct()
                data.child("currentRound/avgRating").value = avg
                data.child("status").value = TruthDareStatus.ROUND_RESULT.wire
            }
            data.child("updatedAtMs").value = System.currentTimeMillis()
            true
        }
    }

    /**
     * Spins the wheel for the next remaining player (excluding all `completedPerformers` who are crossed out).
     * Automatically transitions to `LEADERBOARD` once every participant has had 1 turn.
     */
    suspend fun spinNextPlayer(session: TruthDareSession): Result<Unit> = withSessionRef(session.chatId) { ref ->
        val remaining = session.remainingPerformerUids()
        if (remaining.isEmpty()) {
            ref.advance(session,
                mapOf(
                    "status" to TruthDareStatus.LEADERBOARD.wire,
                    "updatedAtMs" to System.currentTimeMillis()
                )
            )
            return@withSessionRef
        }

        val prevAngle = ((session.currentRound.spinTargetAngle % 360f) + 360f) % 360f
        val nextRound = buildNextSpinRound(
            roundNumber = session.currentRound.roundNumber + 1,
            orderedParticipants = session.participants,
            completedPerformers = session.completedPerformers,
            startAngle = prevAngle
        )
        ref.advance(session,
            mapOf(
                "status" to TruthDareStatus.SPINNING_PLAYER.wire,
                "currentRound" to roundToMap(nextRound),
                "updatedAtMs" to System.currentTimeMillis()
            )
        )
    }

    suspend fun openLeaderboard(chatId: String): Result<Unit> = withSessionRef(chatId) { ref ->
        ref.updateChildren(
            mapOf(
                "status" to TruthDareStatus.LEADERBOARD.wire,
                "updatedAtMs" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun markLeaderboardSaved(chatId: String): Result<Unit> = withSessionRef(chatId) { ref ->
        ref.updateChildren(
            mapOf(
                "leaderboardSaved" to true,
                "updatedAtMs" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun closeSession(chatId: String): Result<Unit> = withSessionRef(chatId) { ref ->
        ref.removeValue().await()
    }

    private fun buildNextSpinRound(
        roundNumber: Int,
        orderedParticipants: List<String>,
        completedPerformers: List<String>,
        startAngle: Float
    ): TruthDareRound {
        val completedSet = completedPerformers.toSet()
        val remaining = orderedParticipants.filter { it !in completedSet }.ifEmpty { orderedParticipants }
        val winnerUid = remaining.random()
        val winnerGlobalIdx = orderedParticipants.indexOf(winnerUid).coerceAtLeast(0)
        val spinDurationMs = Random.nextLong(MIN_SPIN_DURATION_MS, MAX_SPIN_DURATION_MS + 1L)
        val extraTurns = Random.nextInt(8, 12) // 8..11 dramatic full rotations over 5.2s–6.0s
        val targetAngle = computeWheelTargetAngle(
            startAngle = startAngle,
            winnerIndex = winnerGlobalIdx,
            totalSegments = orderedParticipants.size,
            extraTurns = extraTurns
        )

        return TruthDareRound(
            roundNumber = roundNumber,
            performerUid = winnerUid,
            choice = TruthDareChoice.NONE,
            askerUid = "",
            promptText = "",
            promptAudioUrl = "",
            promptAudioDurationSec = 0,
            spinStartAtMs = System.currentTimeMillis(),
            spinDurationMs = spinDurationMs,
            spinStartAngle = startAngle,
            spinTargetAngle = targetAngle,
            approvals = emptyMap(),
            ratings = emptyMap(),
            avgRating = 0.0
        )
    }

    /**
     * Computes an exact clockwise rotation target so the slice at [winnerIndex] lands directly
     * underneath the 12-o'clock top pointer (`270°` in Compose Canvas coordinates) after [extraTurns] rotations.
     */
    private fun computeWheelTargetAngle(
        startAngle: Float,
        winnerIndex: Int,
        totalSegments: Int,
        extraTurns: Int
    ): Float {
        val count = totalSegments.coerceAtLeast(1)
        val sweep = 360f / count
        val centerAngle = winnerIndex * sweep + sweep / 2f
        val safeJitter = (Random.nextFloat() - 0.5f) * (sweep * 0.44f)
        val desiredMod = ((270f - (centerAngle + safeJitter)) % 360f + 360f) % 360f
        val currentMod = ((startAngle % 360f) + 360f) % 360f
        val deltaToDesired = ((desiredMod - currentMod) % 360f + 360f) % 360f
        return startAngle + extraTurns * 360f + deltaToDesired
    }

    private fun playersToMap(players: List<TruthDarePlayer>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        players.forEachIndexed { idx, p ->
            out["p_$idx"] = mapOf(
                "order" to idx,
                "uid" to p.uid,
                "displayName" to p.displayName,
                "username" to p.username,
                "photoUrl" to p.photoUrl
            )
        }
        return out
    }

    private fun scoreToMap(s: PlayerTdScore): Map<String, Any> = mapOf(
        "uid" to s.uid,
        "totalPoints" to s.totalPoints,
        "roundsPlayed" to s.roundsPlayed,
        "lastRating" to s.lastRating,
        "completed" to s.completed
    )

    private fun roundToMap(r: TruthDareRound): Map<String, Any> = mapOf(
        "roundNumber" to r.roundNumber,
        "performerUid" to r.performerUid,
        "choice" to r.choice.wire,
        "askerUid" to r.askerUid,
        "promptText" to r.promptText,
        "promptAudioUrl" to r.promptAudioUrl,
        "promptAudioDurationSec" to r.promptAudioDurationSec,
        "spinStartAtMs" to r.spinStartAtMs,
        "spinDurationMs" to r.spinDurationMs,
        "spinStartAngle" to r.spinStartAngle.toDouble(),
        "spinTargetAngle" to r.spinTargetAngle.toDouble(),
        "approvals" to r.approvals,
        "ratings" to r.ratings,
        "avgRating" to r.avgRating
    )

    private fun parseStringList(snap: DataSnapshot): List<String> =
        snap.children.mapNotNull { it.getValue(String::class.java)?.trim()?.takeIf { s -> s.isNotBlank() } }

    private fun parseSession(chatId: String, snap: DataSnapshot): TruthDareSession {
        val hostUid = snap.child("hostUid").getValue(String::class.java).orEmpty()
        val status = TruthDareStatus.fromWire(snap.child("status").getValue(String::class.java))

        val players = snap.child("players").children.mapNotNull { child ->
            val uid = child.child("uid").getValue(String::class.java).orEmpty()
            if (uid.isBlank()) return@mapNotNull null
            val order = child.child("order").getValue(Long::class.java)?.toInt() ?: 999
            order to TruthDarePlayer(
                uid = uid,
                displayName = child.child("displayName").getValue(String::class.java).orEmpty(),
                username = child.child("username").getValue(String::class.java).orEmpty(),
                photoUrl = child.child("photoUrl").getValue(String::class.java).orEmpty()
            )
        }.sortedBy { it.first }.map { it.second }

        val participants = parseStringList(snap.child("participants"))
            .ifEmpty { players.map { it.uid } }
        val completedPerformers = parseStringList(snap.child("completedPerformers"))
        val usedAskers = parseStringList(snap.child("usedAskers"))

        val scores = LinkedHashMap<String, PlayerTdScore>()
        snap.child("scores").children.forEach { child ->
            val uid = child.child("uid").getValue(String::class.java).orEmpty().ifBlank { child.key.orEmpty() }
            if (uid.isNotBlank()) {
                val totalPoints = child.child("totalPoints").getValue(Double::class.java)
                    ?: child.child("points").getValue(Long::class.java)?.toDouble()
                    ?: 0.0
                scores[uid] = PlayerTdScore(
                    uid = uid,
                    totalPoints = totalPoints,
                    roundsPlayed = child.child("roundsPlayed").getValue(Long::class.java)?.toInt()
                        ?: child.child("completedCount").getValue(Long::class.java)?.toInt()
                        ?: 0,
                    lastRating = child.child("lastRating").getValue(Double::class.java) ?: 0.0,
                    completed = child.child("completed").getValue(Boolean::class.java)
                        ?: (uid in completedPerformers)
                )
            }
        }

        val rSnap = snap.child("currentRound")
        val approvals = LinkedHashMap<String, Boolean>()
        rSnap.child("approvals").children.forEach { aChild ->
            val uid = aChild.key.orEmpty()
            val ok = aChild.getValue(Boolean::class.java) ?: false
            if (uid.isNotBlank() && ok) {
                approvals[uid] = true
            }
        }
        val ratings = LinkedHashMap<String, Int>()
        val ratingsNode = if (rSnap.hasChild("ratings")) rSnap.child("ratings") else rSnap.child("votes")
        ratingsNode.children.forEach { rChild ->
            val uid = rChild.key.orEmpty()
            val rating = rChild.getValue(Long::class.java)?.toInt()
            if (uid.isNotBlank() && rating != null) {
                ratings[uid] = rating.coerceIn(1, 10)
            }
        }

        val round = TruthDareRound(
            roundNumber = rSnap.child("roundNumber").getValue(Long::class.java)?.toInt() ?: 1,
            performerUid = rSnap.child("performerUid").getValue(String::class.java).orEmpty(),
            choice = TruthDareChoice.fromWire(rSnap.child("choice").getValue(String::class.java)),
            askerUid = rSnap.child("askerUid").getValue(String::class.java).orEmpty(),
            promptAtMs = rSnap.child("promptAtMs").getValue(Long::class.java) ?: 0L,
            promptText = rSnap.child("promptText").getValue(String::class.java).orEmpty(),
            promptAudioUrl = rSnap.child("promptAudioUrl").getValue(String::class.java).orEmpty(),
            promptAudioDurationSec = rSnap.child("promptAudioDurationSec").getValue(Long::class.java)?.toInt() ?: 0,
            spinStartAtMs = rSnap.child("spinStartAtMs").getValue(Long::class.java)
                ?: rSnap.child("spinSeed").getValue(Long::class.java)
                ?: 0L,
            spinDurationMs = (rSnap.child("spinDurationMs").getValue(Long::class.java) ?: 5600L)
                .coerceIn(MIN_SPIN_DURATION_MS, MAX_SPIN_DURATION_MS),
            spinStartAngle = rSnap.child("spinStartAngle").getValue(Double::class.java)?.toFloat() ?: 0f,
            spinTargetAngle = rSnap.child("spinTargetAngle").getValue(Double::class.java)?.toFloat()
                ?: rSnap.child("targetAngle").getValue(Double::class.java)?.toFloat()
                ?: 0f,
            approvals = approvals,
            ratings = ratings,
            avgRating = rSnap.child("avgRating").getValue(Double::class.java)
                ?: rSnap.child("avgScore").getValue(Double::class.java)
                ?: 0.0
        )

        return TruthDareSession(
            chatId = chatId,
            hostUid = hostUid,
            status = status,
            participants = participants,
            players = players,
            completedPerformers = completedPerformers,
            usedAskers = usedAskers,
            currentRound = round,
            scores = scores,
            leaderboardSaved = snap.child("leaderboardSaved").getValue(Boolean::class.java) ?: false,
            updatedAtMs = snap.child("updatedAtMs").getValue(Long::class.java) ?: 0L
        )
    }
}
