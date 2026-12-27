package com.example.data

/**
 * Pure deterministic merger for the Zero-Lag Optimistic Chat Engine.
 * Combines older paginated messages, live Firestore snapshot messages, and local
 * optimistic/failed messages with stable ID deduplication and chronological ordering.
 */
object OptimisticMessageMerger {

    fun merge(
        older: List<ChatMessage>,
        live: List<ChatMessage>,
        optimistic: List<ChatMessage>
    ): List<ChatMessage> {
        val liveIds = live.asSequence().map { it.id }.toHashSet()
        val dedupedOlder = older.filter { it.id !in liveIds }
        val orderComparator = compareBy<ChatMessage>(
            { it.serverTimestampMs.takeIf { ts -> ts > 0L } ?: it.createdAt?.toDate()?.time ?: Long.MAX_VALUE },
            { it.id }
        )
        val combinedServer = (dedupedOlder + live).sortedWith(orderComparator)

        val remainingOptimistic = optimistic.filter { local ->
            if (local.id in liveIds) return@filter false
            // Pre-generated Firestore document IDs deduplicate strictly by exact messageId so
            // repeated short texts (e.g. "ok", "hi") never vanish before server confirmation.
            if (!local.id.startsWith("pending_")) return@filter true
            // Fallback match only when a legacy local pending_ ID was replaced by a server ID
            val localMs = local.serverTimestampMs.takeIf { ts -> ts > 0L } ?: local.createdAt?.toDate()?.time ?: 0L
            val alreadyConfirmedByPayload = !local.isFailedLocal && live.any { serverMsg ->
                val serverMs = serverMsg.serverTimestampMs.takeIf { ts -> ts > 0L } ?: serverMsg.createdAt?.toDate()?.time ?: 0L
                val closeInTime = localMs == 0L || serverMs == 0L || kotlin.math.abs(serverMs - localMs) <= 15_000L
                closeInTime &&
                    serverMsg.senderId == local.senderId &&
                    serverMsg.type == local.type &&
                    serverMsg.text == local.text &&
                    serverMsg.mediaUrl == local.mediaUrl &&
                    !serverMsg.deleted
            }
            !alreadyConfirmedByPayload
        }.sortedWith(orderComparator)

        return ArrayList<ChatMessage>(combinedServer.size + remainingOptimistic.size).apply {
            addAll(combinedServer)
            addAll(remainingOptimistic)
        }.toList()
    }

    fun markFailed(
        optimistic: List<ChatMessage>,
        messageId: String
    ): List<ChatMessage> = optimistic.map { msg ->
        if (msg.id == messageId) {
            msg.copy(
                isPendingLocal = false,
                deliveryStatus = MessageDeliveryStatus.FAILED
            )
        } else {
            msg
        }
    }

    fun markSending(
        optimistic: List<ChatMessage>,
        messageId: String
    ): List<ChatMessage> = optimistic.map { msg ->
        if (msg.id == messageId) {
            msg.copy(
                isPendingLocal = true,
                deliveryStatus = MessageDeliveryStatus.SENDING
            )
        } else {
            msg
        }
    }
}
