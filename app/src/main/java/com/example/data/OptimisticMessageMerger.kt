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
        val combinedServer = (dedupedOlder + live).sortedBy {
            it.createdAt?.toDate()?.time ?: Long.MAX_VALUE
        }

        val remainingOptimistic = optimistic.filter { local ->
            if (local.id in liveIds) return@filter false
            // Fallback match when server assigned an ID instead of client-pregenerated ID
            val alreadyConfirmedByPayload = !local.isFailedLocal && live.any { serverMsg ->
                serverMsg.senderId == local.senderId &&
                    serverMsg.type == local.type &&
                    serverMsg.text == local.text &&
                    serverMsg.mediaUrl == local.mediaUrl &&
                    !serverMsg.deleted
            }
            !alreadyConfirmedByPayload
        }

        return combinedServer + remainingOptimistic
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
