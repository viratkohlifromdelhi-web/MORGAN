package com.example.data

import com.google.firebase.database.*
import kotlinx.coroutines.CompletableDeferred

/** Retry against the latest server snapshot. Do not publish speculative turns to UI listeners. */
internal suspend fun DatabaseReference.commitRoomChange(change: (MutableData) -> Boolean) {
    val result = CompletableDeferred<Unit>()
    runTransaction(object : Transaction.Handler {
        private var applied = false

        override fun doTransaction(data: MutableData): Transaction.Result {
            // A cold cache starts as null. An unchanged proposal makes Firebase fetch the server value.
            if (data.value == null) {
                applied = false
                return Transaction.success(data)
            }
            applied = change(data)
            return if (applied) Transaction.success(data) else Transaction.abort()
        }

        override fun onComplete(error: DatabaseError?, committed: Boolean, snapshot: DataSnapshot?) {
            when {
                error != null -> result.completeExceptionally(error.toException())
                committed && applied -> result.complete(Unit)
                else -> result.completeExceptionally(IllegalStateException("Room changed. Please try again."))
            }
        }
    }, false)
    result.await()
}

internal suspend fun DatabaseReference.commitIfCurrent(
    updates: Map<String, Any?>,
    vararg expected: Pair<String, Any?>
) = commitRoomChange { data ->
    val matches = expected.all { (path, value) ->
        val actual = data.child(path).value
        if (value is Number && actual is Number) value.toLong() == actual.toLong() else value == actual
    }
    if (matches) updates.forEach { (path, value) -> data.child(path).value = value }
    matches
}

internal suspend fun DatabaseReference.commitSeat(snapshot: DataSnapshot, updates: Map<String, Any?>) =
    commitRoomChange { data ->
        val before = snapshot.child("players").children.map { it.key to it.child("seat").value }.toMap()
        val now = data.child("players").children.map { it.key to it.child("seat").value }.toMap()
        val matches = before == now && listOf("meta/status", "meta/maxPlayers", "meta/hostUid", "meta/createdAt").all {
            data.child(it).value == snapshot.child(it).value
        }
        if (matches) updates.forEach { (path, value) -> data.child(path).value = value }
        matches
    }
