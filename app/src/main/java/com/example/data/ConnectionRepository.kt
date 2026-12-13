package com.example.data

import android.util.Log
import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

@Keep
@IgnoreExtraProperties
@Immutable
data class ChatRequestRecord(
    val pairId: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val participants: List<String> = emptyList(),
    val status: String = STATUS_PENDING, // "pending" | "accepted" | "declined"
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    val isPending: Boolean get() = status == STATUS_PENDING
    val isAccepted: Boolean get() = status == STATUS_ACCEPTED
    val isDeclined: Boolean get() = status == STATUS_DECLINED

    fun otherUid(myUid: String): String =
        if (fromUid == myUid) toUid else fromUid

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACCEPTED = "accepted"
        const val STATUS_DECLINED = "declined"
    }
}

enum class ConnectionStatus {
    UNLOCKED,
    OUTGOING_PENDING,
    INCOMING_PENDING,
    NONE
}

/**
 * Firestore-backed World Chat Request repository (`chat_requests/{minUid_maxUid}`)
 * operating on Morgan's named Firestore DB.
 *
 * Unlock rules (synthesized):
 * 1. Existing DM conversations are automatically grandfathered as [ConnectionStatus.UNLOCKED].
 * 2. Mutual followers (`targetUid in myFollowing && targetUid in myFollowers`) auto-unlock.
 * 3. Accepted `chat_requests` unlock messaging.
 * 4. Declined requests cleanly revert to [ConnectionStatus.NONE] so either party can re-request.
 */
class ConnectionRepository(
    private val db: FirebaseFirestore
) {
    private val requestsCollection = db.collection(COLLECTION_CHAT_REQUESTS)

    fun observeMyChatRequests(myUid: String): Flow<Map<String, ChatRequestRecord>> = callbackFlow {
        val cleanUid = myUid.trim()
        if (cleanUid.isBlank()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }
        val reg = requestsCollection
            .whereArrayContains("participants", cleanUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeMyChatRequests error: ${error.message}")
                    return@addSnapshotListener
                }
                val result = LinkedHashMap<String, ChatRequestRecord>()
                snapshot?.documents?.forEach { doc ->
                    val record = doc.toChatRequestRecord()
                    if (record != null) {
                        val other = record.otherUid(cleanUid)
                        if (other.isNotBlank()) {
                            result[other] = record
                        }
                    }
                }
                trySend(result)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendChatRequest(
        myUid: String,
        myDisplayName: String,
        targetUid: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val from = myUid.trim()
        val to = targetUid.trim()
        if (from.isBlank() || to.isBlank() || from == to) {
            return@withContext Result.failure(IllegalArgumentException("Invalid chat request users."))
        }
        val pairId = buildPairId(from, to)
        val docRef = requestsCollection.document(pairId)
        try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                val curStatus = existing.getString("status").orEmpty()
                val curFrom = existing.getString("fromUid").orEmpty()
                val curTo = existing.getString("toUid").orEmpty()
                when {
                    curStatus == ChatRequestRecord.STATUS_ACCEPTED -> {
                        return@withContext Result.success(ChatRequestRecord.STATUS_ACCEPTED)
                    }
                    curStatus == ChatRequestRecord.STATUS_PENDING && curFrom == from -> {
                        return@withContext Result.success(ChatRequestRecord.STATUS_PENDING)
                    }
                    curStatus == ChatRequestRecord.STATUS_PENDING && curTo == from -> {
                        // The other user already sent us a pending request -> auto-accept!
                        docRef.update(
                            mapOf(
                                "status" to ChatRequestRecord.STATUS_ACCEPTED,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        PushDispatcher.notifyChatRequestAccepted(
                            acceptorId = from,
                            acceptorName = myDisplayName,
                            requesterUid = to
                        )
                        return@withContext Result.success(ChatRequestRecord.STATUS_ACCEPTED)
                    }
                    curStatus == ChatRequestRecord.STATUS_DECLINED -> {
                        // Re-sending after decline (preserves immutable participants & createdAt)
                        docRef.update(
                            mapOf(
                                "fromUid" to from,
                                "toUid" to to,
                                "status" to ChatRequestRecord.STATUS_PENDING,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        PushDispatcher.notifyChatRequest(
                            senderId = from,
                            senderName = myDisplayName,
                            recipientUid = to
                        )
                        return@withContext Result.success(ChatRequestRecord.STATUS_PENDING)
                    }
                }
            }

            val participants = sortedParticipants(from, to)
            val payload = mapOf(
                "fromUid" to from,
                "toUid" to to,
                "participants" to participants,
                "status" to ChatRequestRecord.STATUS_PENDING,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            PushDispatcher.notifyChatRequest(
                senderId = from,
                senderName = myDisplayName,
                recipientUid = to
            )
            Result.success(ChatRequestRecord.STATUS_PENDING)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "sendChatRequest($pairId) failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun cancelChatRequest(
        myUid: String,
        targetUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val from = myUid.trim()
        val to = targetUid.trim()
        if (from.isBlank() || to.isBlank() || from == to) {
            return@withContext Result.failure(IllegalArgumentException("Invalid cancel request users."))
        }
        val pairId = buildPairId(from, to)
        try {
            requestsCollection.document(pairId).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "cancelChatRequest($pairId) failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun acceptChatRequest(
        myUid: String,
        myDisplayName: String,
        requesterUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val me = myUid.trim()
        val other = requesterUid.trim()
        if (me.isBlank() || other.isBlank() || me == other) {
            return@withContext Result.failure(IllegalArgumentException("Invalid accept request users."))
        }
        val pairId = buildPairId(me, other)
        try {
            requestsCollection.document(pairId).update(
                mapOf(
                    "status" to ChatRequestRecord.STATUS_ACCEPTED,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            PushDispatcher.notifyChatRequestAccepted(
                acceptorId = me,
                acceptorName = myDisplayName,
                requesterUid = other
            )
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "acceptChatRequest($pairId) failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun declineChatRequest(
        myUid: String,
        requesterUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val me = myUid.trim()
        val other = requesterUid.trim()
        if (me.isBlank() || other.isBlank() || me == other) {
            return@withContext Result.failure(IllegalArgumentException("Invalid decline request users."))
        }
        val pairId = buildPairId(me, other)
        try {
            requestsCollection.document(pairId).update(
                mapOf(
                    "status" to ChatRequestRecord.STATUS_DECLINED,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "declineChatRequest($pairId) failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun ensureAcceptedByAdmin(
        adminUid: String,
        targetUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val from = adminUid.trim()
        val to = targetUid.trim()
        if (from.isBlank() || to.isBlank() || from == to) {
            return@withContext Result.success(Unit)
        }
        val pairId = buildPairId(from, to)
        val docRef = requestsCollection.document(pairId)
        try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                val curStatus = existing.getString("status").orEmpty()
                if (curStatus != ChatRequestRecord.STATUS_ACCEPTED) {
                    docRef.update(
                        mapOf(
                            "status" to ChatRequestRecord.STATUS_ACCEPTED,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } else {
                val payload = mapOf(
                    "fromUid" to from,
                    "toUid" to to,
                    "participants" to sortedParticipants(from, to),
                    "status" to ChatRequestRecord.STATUS_ACCEPTED,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "ensureAcceptedByAdmin($pairId) skipped: ${e.message}")
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toChatRequestRecord(): ChatRequestRecord? {
        if (!exists()) return null
        val behavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val fromUid = getString("fromUid")?.trim().orEmpty()
        val toUid = getString("toUid")?.trim().orEmpty()
        if (fromUid.isBlank() || toUid.isBlank()) return null
        val participants = (get("participants") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.filter { it.isNotBlank() }
            ?: sortedParticipants(fromUid, toUid)
        val status = getString("status")?.trim().orEmpty().ifBlank { ChatRequestRecord.STATUS_PENDING }
        val createdAtMs = getTimestamp("createdAt", behavior)?.toDate()?.time ?: 0L
        val updatedAtMs = getTimestamp("updatedAt", behavior)?.toDate()?.time ?: createdAtMs
        return ChatRequestRecord(
            pairId = id,
            fromUid = fromUid,
            toUid = toUid,
            participants = participants,
            status = status,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs
        )
    }

    companion object {
        private const val TAG = "ConnectionRepository"
        const val COLLECTION_CHAT_REQUESTS = "chat_requests"

        fun sortedParticipants(uidA: String, uidB: String): List<String> =
            if (uidA <= uidB) listOf(uidA, uidB) else listOf(uidB, uidA)

        fun buildPairId(uidA: String, uidB: String): String {
            val a = uidA.trim()
            val b = uidB.trim()
            return if (a <= b) "${a}_${b}" else "${b}_${a}"
        }

        fun isCurrentUserAdmin(user: UserProfile?): Boolean {
            if (com.example.admin.SuperAdminIdentity.isSuperAdminUser(user)) return true
            if (user == null) return false
            return user.isAdmin || user.username.trim().equals("aditya", ignoreCase = true)
        }

        fun canInteractWith(
            myUid: String,
            targetUid: String,
            existingDmPeerUids: Set<String>,
            requestsByPeerUid: Map<String, ChatRequestRecord>,
            myFollowingUids: Set<String>,
            myFollowerUids: Set<String>,
            isCurrentUserAdmin: Boolean = false
        ): Boolean = resolveStatus(
            myUid = myUid,
            targetUid = targetUid,
            existingDmPeerUids = existingDmPeerUids,
            requestsByPeerUid = requestsByPeerUid,
            myFollowingUids = myFollowingUids,
            myFollowerUids = myFollowerUids,
            isCurrentUserAdmin = isCurrentUserAdmin
        ) == ConnectionStatus.UNLOCKED

        fun connectionStatus(
            myUid: String,
            targetUid: String,
            existingDmPeerUids: Set<String>,
            requestsByPeerUid: Map<String, ChatRequestRecord>,
            myFollowingUids: Set<String>,
            myFollowerUids: Set<String>,
            isCurrentUserAdmin: Boolean = false
        ): ConnectionStatus = resolveStatus(
            myUid = myUid,
            targetUid = targetUid,
            existingDmPeerUids = existingDmPeerUids,
            requestsByPeerUid = requestsByPeerUid,
            myFollowingUids = myFollowingUids,
            myFollowerUids = myFollowerUids,
            isCurrentUserAdmin = isCurrentUserAdmin
        )

        fun resolveStatus(
            myUid: String,
            targetUid: String,
            existingDmPeerUids: Set<String>,
            requestsByPeerUid: Map<String, ChatRequestRecord>,
            myFollowingUids: Set<String>,
            myFollowerUids: Set<String>,
            isCurrentUserAdmin: Boolean = false
        ): ConnectionStatus {
            // 0. Admin bypass: Admin (@aditya / isAdmin == true) can message anyone directly
            if (isCurrentUserAdmin) return ConnectionStatus.UNLOCKED
            val target = targetUid.trim()
            if (target.isBlank() || target == myUid) return ConnectionStatus.UNLOCKED
            // 1. Grandfather all existing DM conversations
            if (target in existingDmPeerUids) return ConnectionStatus.UNLOCKED
            // 2. Mutual follows automatically unlock messaging
            if (target in myFollowingUids && target in myFollowerUids) return ConnectionStatus.UNLOCKED
            // 3. Evaluate chat_requests record
            val record = requestsByPeerUid[target] ?: return ConnectionStatus.NONE
            return when (record.status) {
                ChatRequestRecord.STATUS_ACCEPTED -> ConnectionStatus.UNLOCKED
                ChatRequestRecord.STATUS_PENDING -> {
                    if (record.fromUid == myUid) ConnectionStatus.OUTGOING_PENDING
                    else ConnectionStatus.INCOMING_PENDING
                }
                else -> ConnectionStatus.NONE // Declined cleanly allows re-sending later
            }
        }
    }
}
