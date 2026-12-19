package com.example.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

private val RTDB_RETRY_BACKOFFS_MS = longArrayOf(150L, 350L, 700L)
private const val RTDB_SINGLE_TX_TIMEOUT_MS = 12_000L

internal sealed class RoomTxOutcome {
    data object Applied : RoomTxOutcome()
    data class Abort(val message: String, val retryable: Boolean = false) : RoomTxOutcome()
}

internal class NonRetryableRoomConflict(message: String) : IllegalStateException(message)

/**
 * Runs an atomic RTDB `runTransaction` directly against the live server snapshot with up to 3
 * transient retries (`150ms`, `350ms`, `700ms` backoff), automatically nudging `database.goOnline()`
 * on weak 4G connections. Deterministic rule rejections (e.g. "Line already claimed.") abort once
 * cleanly without unnecessary retries.
 */
internal suspend fun DatabaseReference.commitRoomTransactionWithRetry(
    retryBackoffsMs: LongArray = RTDB_RETRY_BACKOFFS_MS,
    singleAttemptTimeoutMs: Long = RTDB_SINGLE_TX_TIMEOUT_MS,
    change: (MutableData) -> RoomTxOutcome
) {
    var lastError: Throwable? = null
    val totalAttempts = retryBackoffsMs.size + 1
    for (attempt in 0 until totalAttempts) {
        if (attempt > 0) {
            runCatching { database.goOnline() }
            delay(retryBackoffsMs[attempt - 1])
        } else {
            runCatching { database.goOnline() }
        }
        try {
            val deferred = CompletableDeferred<Unit>()
            withTimeout(singleAttemptTimeoutMs) {
                runTransaction(object : Transaction.Handler {
                    private var outcome: RoomTxOutcome = RoomTxOutcome.Abort("Sync conflict", retryable = true)
                    private var sawData = false

                    override fun doTransaction(data: MutableData): Transaction.Result {
                        // Cold RTDB cache starts as null; unchanged success prompts Firebase SDK to fetch server snapshot.
                        if (data.value == null) {
                            sawData = false
                            return Transaction.success(data)
                        }
                        sawData = true
                        outcome = change(data)
                        return when (outcome) {
                            RoomTxOutcome.Applied -> Transaction.success(data)
                            is RoomTxOutcome.Abort -> Transaction.abort()
                        }
                    }

                    override fun onComplete(error: DatabaseError?, committed: Boolean, snapshot: DataSnapshot?) {
                        when {
                            error != null -> deferred.completeExceptionally(
                                IllegalStateException(friendlyRoomDatabaseMessage(error.message))
                            )
                            committed && outcome === RoomTxOutcome.Applied -> deferred.complete(Unit)
                            !sawData -> deferred.completeExceptionally(
                                IllegalStateException("Syncing latest room state. Please retry.")
                            )
                            outcome is RoomTxOutcome.Abort -> {
                                val abort = outcome as RoomTxOutcome.Abort
                                val ex = if (abort.retryable) {
                                    IllegalStateException(abort.message)
                                } else {
                                    NonRetryableRoomConflict(abort.message)
                                }
                                deferred.completeExceptionally(ex)
                            }
                            else -> deferred.completeExceptionally(
                                IllegalStateException("Room updated concurrently. Please retry.")
                            )
                        }
                    }
                }, false)
                deferred.await()
            }
            return
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                lastError = IllegalStateException("Connection timed out while syncing move. Retrying…")
            } else {
                throw e
            }
        } catch (e: NonRetryableRoomConflict) {
            throw e
        } catch (e: Exception) {
            lastError = e
        }
    }
    throw (lastError ?: IllegalStateException("Unable to sync room state right now. Please try again."))
}

private fun friendlyRoomDatabaseMessage(raw: String?): String {
    val msg = raw.orEmpty()
    return when {
        msg.contains("Permission denied", ignoreCase = true) ->
            "Room access denied by Realtime Database rules."
        msg.contains("network", ignoreCase = true) || msg.contains("disconnected", ignoreCase = true) ->
            "Weak connection detected. Syncing room state…"
        else -> msg.ifBlank { "Unable to sync room move right now." }
    }
}

internal fun MutableData.childPath(path: String): MutableData {
    var cursor = this
    for (segment in path.split('/')) {
        if (segment.isNotEmpty()) {
            cursor = cursor.child(segment)
        }
    }
    return cursor
}

internal fun MutableData.applyPathUpdates(updates: Map<String, Any?>) {
    updates.forEach { (path, value) ->
        childPath(path).value = value
    }
}

/** Retry against the latest server snapshot. Do not publish speculative turns to UI listeners. */
internal suspend fun DatabaseReference.commitRoomChange(change: (MutableData) -> Boolean) {
    commitRoomTransactionWithRetry { data ->
        if (change(data)) {
            RoomTxOutcome.Applied
        } else {
            RoomTxOutcome.Abort("Room changed. Please try again.", retryable = false)
        }
    }
}

internal suspend fun DatabaseReference.commitIfCurrent(
    updates: Map<String, Any?>,
    vararg expected: Pair<String, Any?>
) = commitRoomChange { data ->
    val matches = expected.all { (path, value) ->
        val actual = data.childPath(path).value
        if (value is Number && actual is Number) value.toLong() == actual.toLong() else value == actual
    }
    if (matches) data.applyPathUpdates(updates)
    matches
}

internal suspend fun DatabaseReference.commitSeat(snapshot: DataSnapshot, updates: Map<String, Any?>) =
    commitRoomChange { data ->
        val before = snapshot.child("players").children.map { it.key to it.child("seat").value }.toMap()
        val now = data.child("players").children.map { it.key to it.child("seat").value }.toMap()
        val matches = before == now && listOf("meta/status", "meta/maxPlayers", "meta/hostUid", "meta/createdAt").all {
            data.childPath(it).value == snapshot.child(it).value
        }
        if (matches) data.applyPathUpdates(updates)
        matches
    }

internal const val MAX_ROOM_CHAT_MESSAGES = 40

/**
 * Best-effort cap for RTDB game room chat nodes (`chat/`) indexed by `timestamp`.
 * Keeps the newest [maxKeep] messages and deletes older entries in a single batch update
 * so room snapshots stay small and fast to parse.
 */
internal suspend fun pruneRoomChat(
    chatRef: DatabaseReference,
    maxKeep: Int = MAX_ROOM_CHAT_MESSAGES
) {
    runCatching {
        val snap = chatRef.orderByChild("timestamp").get().await()
        val count = snap.childrenCount.toInt()
        if (count <= maxKeep) return@runCatching
        val dropCount = count - maxKeep
        val removals = hashMapOf<String, Any?>()
        var dropped = 0
        for (child in snap.children) {
            if (dropped >= dropCount) break
            val key = child.key ?: continue
            removals[key] = null
            dropped++
        }
        if (removals.isNotEmpty()) {
            chatRef.updateChildren(removals).await()
        }
    }
}
