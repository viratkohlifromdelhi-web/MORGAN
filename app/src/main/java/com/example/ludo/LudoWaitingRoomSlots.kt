package com.example.ludo

import androidx.compose.runtime.Immutable

/**
 * Typed slot model for the fixed-height 2-column Ludo Waiting Room grid.
 *
 * Every slot carries a stable [key] so Compose retains slot identity across
 * rapid multi-player joins, leaves, and host seat swaps.
 */
@Immutable
sealed class LudoWaitingSlot {
    abstract val key: String
    abstract val slotIndex: Int

    @Immutable
    data class Filled(
        override val slotIndex: Int,
        val uid: String,
        val displayName: String,
        val handle: String,
        val photoUrl: String,
        val seatIndex: Int,
        val colorLabel: String,
        val isHost: Boolean,
        val isLocalUser: Boolean,
        val isReady: Boolean,
        val isOnline: Boolean,
        val joinedAtMs: Long,
        val seatPositionLabel: String
    ) : LudoWaitingSlot() {
        override val key: String = "player_$uid"
    }

    @Immutable
    data class Empty(
        override val slotIndex: Int,
        val expectedSeatIndex: Int,
        val expectedColorLabel: String
    ) : LudoWaitingSlot() {
        override val key: String = "empty_$slotIndex"
    }
}

/**
 * Pure helper that deduplicates, filters, deterministically orders, and caps
 * active Ludo lobby players.
 *
 * Ordering rules:
 * 1. Host always first (when [hostUid] is present among active players).
 * 2. Ascending `joinedAt` timestamp when both players carry a positive timestamp.
 * 3. Ascending `seat` index (`0..5`).
 * 4. Lexicographical `uid` tie-breaker for total determinism.
 */
fun normalizeLudoWaitingRoomPlayers(
    rawPlayers: Collection<LudoPlayer>,
    hostUid: String,
    maxPlayers: Int
): List<LudoPlayer> {
    val safeMax = maxPlayers.coerceIn(2, 6)
    val deduped = LinkedHashMap<String, LudoPlayer>()

    for (player in rawPlayers) {
        val cleanUid = player.uid.trim()
        if (cleanUid.isBlank() || player.isLeft) continue
        val candidate = if (player.uid == cleanUid) player else player.copy(uid = cleanUid)
        val existing = deduped[cleanUid]
        if (existing == null || isBetterLudoPlayerRecord(candidate, existing)) {
            deduped[cleanUid] = candidate
        }
    }

    val comparator = Comparator<LudoPlayer> { a, b ->
        val aIsHost = hostUid.isNotBlank() && a.uid == hostUid
        val bIsHost = hostUid.isNotBlank() && b.uid == hostUid
        if (aIsHost != bIsHost) {
            return@Comparator if (aIsHost) -1 else 1
        }
        val aJoined = a.joinedAt
        val bJoined = b.joinedAt
        if (aJoined > 0L && bJoined > 0L && aJoined != bJoined) {
            return@Comparator aJoined.compareTo(bJoined)
        }
        val aSeat = a.seat.coerceIn(0, 5)
        val bSeat = b.seat.coerceIn(0, 5)
        if (aSeat != bSeat) {
            return@Comparator aSeat.compareTo(bSeat)
        }
        a.uid.compareTo(b.uid)
    }

    return deduped.values
        .sortedWith(comparator)
        .take(safeMax)
}

/**
 * Selects the more complete/recent player record when an optimistic local entry
 * overlaps with an incoming RTDB snapshot entry for the same `uid`.
 */
private fun isBetterLudoPlayerRecord(candidate: LudoPlayer, existing: LudoPlayer): Boolean {
    if (candidate.lastSeen != existing.lastSeen) {
        return candidate.lastSeen > existing.lastSeen
    }
    val candidateRichness = ludoRecordCompleteness(candidate)
    val existingRichness = ludoRecordCompleteness(existing)
    if (candidateRichness != existingRichness) {
        return candidateRichness > existingRichness
    }
    return false
}

private fun ludoRecordCompleteness(player: LudoPlayer): Int {
    var score = 0
    if (player.displayName.isNotBlank()) score += 4
    if (player.username.isNotBlank()) score += 2
    if (player.photoUrl.isNotBlank()) score += 2
    if (player.isEffectivelyOnline) score += 1
    if (player.joinedAt > 0L) score += 1
    return score
}

/**
 * Builds an exact fixed-size slot list (`2..6`) for the 2-column Waiting Room grid.
 *
 * Filled players occupy the leading deterministic slots, and remaining seats up to
 * `maxPlayers.coerceIn(2, 6)` are padded with [LudoWaitingSlot.Empty] placeholders so
 * grid geometry never changes as players join, swap, or leave.
 */
fun buildLudoWaitingRoomSlots(
    rawPlayers: Collection<LudoPlayer>,
    hostUid: String,
    currentUserId: String,
    maxPlayers: Int,
    seatOrder: List<Int> = LudoEngine.seatOrderForMaxPlayers(maxPlayers)
): List<LudoWaitingSlot> {
    val safeMax = maxPlayers.coerceIn(2, 6)
    val normalized = normalizeLudoWaitingRoomPlayers(
        rawPlayers = rawPlayers,
        hostUid = hostUid,
        maxPlayers = safeMax
    )

    val safeSeatOrder = seatOrder
        .map { it.coerceIn(0, 5) }
        .distinct()
        .ifEmpty { LudoEngine.seatOrderForMaxPlayers(safeMax) }

    val filledSlots = normalized.mapIndexed { idx, player ->
        val safeSeatIndex = player.seat.coerceIn(0, 5)
        val seatMeta = LudoSeat.fromIndex(safeSeatIndex)
        val resolvedName = player.displayName
            .ifBlank { player.username.removePrefix("@") }
            .ifBlank { seatMeta.label }
        LudoWaitingSlot.Filled(
            slotIndex = idx,
            uid = player.uid,
            displayName = resolvedName,
            handle = player.handle,
            photoUrl = player.photoUrl,
            seatIndex = safeSeatIndex,
            colorLabel = seatMeta.label,
            isHost = hostUid.isNotBlank() && player.uid == hostUid,
            isLocalUser = currentUserId.isNotBlank() && player.uid == currentUserId,
            isReady = player.ready,
            isOnline = player.isEffectivelyOnline,
            joinedAtMs = player.joinedAt,
            seatPositionLabel = "#${idx + 1}"
        )
    }

    val occupiedSeats = filledSlots.mapTo(mutableSetOf()) { it.seatIndex }
    val remainingSeats = safeSeatOrder.filter { it !in occupiedSeats }

    val out = ArrayList<LudoWaitingSlot>(safeMax)
    out.addAll(filledSlots)
    var openCursor = 0
    while (out.size < safeMax) {
        val slotIdx = out.size
        val expectedSeat = remainingSeats.getOrNull(openCursor)
            ?: safeSeatOrder.getOrNull(slotIdx)
            ?: (slotIdx % 6)
        openCursor++
        out.add(
            LudoWaitingSlot.Empty(
                slotIndex = slotIdx,
                expectedSeatIndex = expectedSeat,
                expectedColorLabel = LudoSeat.fromIndex(expectedSeat).label
            )
        )
    }
    return out
}

/**
 * Returns fixed single-line status helper text rendered in the reserved slot above
 * the pinned Waiting Room action button so changing status never shifts layout.
 */
fun ludoWaitingRoomHelperText(
    playerCount: Int,
    maxPlayers: Int,
    isHost: Boolean,
    hostName: String
): String {
    val safeMax = maxPlayers.coerceIn(2, 6)
    val count = playerCount.coerceIn(0, safeMax)
    return if (isHost) {
        when {
            count < 2 -> {
                val needed = 2 - count
                "Waiting for $needed more player${if (needed == 1) "" else "s"} to start"
            }
            count < safeMax -> "Ready to start ($count/$safeMax joined)"
            else -> "Lobby full — ready to start!"
        }
    } else {
        val cleanHost = hostName.trim().removePrefix("@").ifBlank { "host" }
        if (count < 2) {
            "Waiting for more players to join…"
        } else {
            "Waiting for @$cleanHost to start…"
        }
    }
}
