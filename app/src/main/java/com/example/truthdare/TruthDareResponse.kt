package com.example.truthdare

/** Only content sent by this performer after the server opened this prompt qualifies. */
internal fun TruthDareRound.acceptsResponse(
    sender: String, sentAtMs: Long, type: String, text: String, media: Boolean,
    deleted: Boolean, pending: Boolean, hasPoll: Boolean = false
): Boolean {
    if (performerUid.isBlank() || sender != performerUid || promptAtMs <= 0 ||
        sentAtMs <= promptAtMs || deleted || pending) return false
    val body = text.trim()
    if (TruthDareChallengeCodec.isGameAnnouncement(body)) return false
    return when (type) {
        "text" -> body.isNotEmpty()
        "audio", "image", "video", "file", "gif" -> media
        "poll" -> hasPoll
        else -> false
    }
}
