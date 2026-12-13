package com.example.truthdare

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Authoritative Group-Chat-only Truth & Dare RTDB state machine (`truth_or_dare/{chatId}`).
 */
enum class TruthDareStatus(val wire: String) {
    IDLE("IDLE"),
    SPINNING_PLAYER("SPINNING_PLAYER"),
    CHOOSING_TD("CHOOSING_TD"),
    DISCUSS_PICK_ASKER("DISCUSS_PICK_ASKER"),
    ASKER_PROMPTING("ASKER_PROMPTING"),
    PERFORMING_APPROVAL("PERFORMING_APPROVAL"),
    RATING("RATING"),
    ROUND_RESULT("ROUND_RESULT"),
    LEADERBOARD("LEADERBOARD");

    companion object {
        fun fromWire(value: String?): TruthDareStatus {
            val clean = value?.trim().orEmpty()
            entries.firstOrNull { it.wire.equals(clean, ignoreCase = true) }?.let { return it }
            return when (clean.lowercase()) {
                "setup", "idle" -> IDLE
                "spinning", "spinning_player" -> SPINNING_PLAYER
                "choosing", "choosing_td" -> CHOOSING_TD
                "discuss_pick_asker" -> DISCUSS_PICK_ASKER
                "prompting", "asker_prompting" -> ASKER_PROMPTING
                "performing", "performing_approval" -> PERFORMING_APPROVAL
                "voting", "rating" -> RATING
                "round_result" -> ROUND_RESULT
                "finished", "leaderboard" -> LEADERBOARD
                else -> IDLE
            }
        }
    }
}

enum class TruthDareChoice(val wire: String, val label: String) {
    NONE("", "Undecided"),
    TRUTH("TRUTH", "TRUTH"),
    DARE("DARE", "DARE");

    companion object {
        fun fromWire(value: String?): TruthDareChoice =
            entries.firstOrNull { it.wire.isNotEmpty() && it.wire.equals(value?.trim(), ignoreCase = true) } ?: NONE
    }
}

@Immutable
data class TruthDarePlayer(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String = ""
) {
    val bestName: String
        get() = displayName.ifBlank { username.ifBlank { "Player" } }

    val shortFirstName: String
        get() = bestName.trim().substringBefore(" ").ifBlank { bestName }.take(12)

    val mentionHandle: String
        get() {
            val cleanUser = username.trim().removePrefix("@")
            return if (cleanUser.isNotBlank()) "@$cleanUser" else "@$shortFirstName"
        }
}

@Immutable
data class PlayerTdScore(
    val uid: String = "",
    val totalPoints: Double = 0.0,
    val roundsPlayed: Int = 0,
    val lastRating: Double = 0.0,
    val completed: Boolean = false
) {
    fun formattedPoints(): String {
        val rounded = (totalPoints * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()}.0" else "$rounded"
    }

    fun formattedLastRating(): String {
        val rounded = (lastRating * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()}.0" else "$rounded"
    }
}

@Immutable
data class TruthDareRound(
    val roundNumber: Int = 1,
    val performerUid: String = "",
    val choice: TruthDareChoice = TruthDareChoice.NONE,
    val askerUid: String = "",
    val promptText: String = "",
    val promptAudioUrl: String = "",
    val promptAudioDurationSec: Int = 0,
    val spinStartAtMs: Long = 0L,
    val spinDurationMs: Long = 5600L,
    val spinStartAngle: Float = 0f,
    val spinTargetAngle: Float = 0f,
    val approvals: Map<String, Boolean> = emptyMap(),
    val ratings: Map<String, Int> = emptyMap(),
    val avgRating: Double = 0.0,
    val promptAtMs: Long = 0L
) {
    val hasVoicePrompt: Boolean
        get() = promptAudioUrl.isNotBlank()

    fun formattedAvgRating(): String {
        val rounded = (avgRating * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()}.0" else "$rounded"
    }
}

@Immutable
data class TruthDareSession(
    val chatId: String = "",
    val hostUid: String = "",
    val status: TruthDareStatus = TruthDareStatus.IDLE,
    val participants: List<String> = emptyList(),
    val players: List<TruthDarePlayer> = emptyList(),
    val completedPerformers: List<String> = emptyList(),
    val usedAskers: List<String> = emptyList(),
    val currentRound: TruthDareRound = TruthDareRound(),
    val scores: Map<String, PlayerTdScore> = emptyMap(),
    val leaderboardSaved: Boolean = false,
    val updatedAtMs: Long = 0L
) {
    fun playerByUid(uid: String): TruthDarePlayer? = players.firstOrNull { it.uid == uid }

    fun orderedPlayers(): List<TruthDarePlayer> {
        if (participants.isEmpty()) return players
        val byUid = players.associateBy { it.uid }
        val ordered = participants.mapNotNull { byUid[it] }
        return ordered.ifEmpty { players }
    }

    fun remainingPerformerUids(): List<String> {
        val done = completedPerformers.toSet()
        return participants.filter { it !in done }
    }

    fun eligibleAskerUids(): List<String> {
        val performer = currentRound.performerUid
        val used = usedAskers.toSet()
        val unused = participants.filter { it != performer && it !in used }
        return unused.ifEmpty { participants.filter { it != performer } }
    }

    fun otherPlayerUids(): List<String> {
        val performer = currentRound.performerUid
        return participants.filter { it != performer }
    }

    fun approvedPlayerUids(): List<String> {
        val others = otherPlayerUids().toSet()
        return currentRound.approvals
            .filter { (uid, approved) -> approved && uid in others }
            .keys
            .toList()
    }

    fun waitingApprovalUids(): List<String> {
        val approvedSet = approvedPlayerUids().toSet()
        return otherPlayerUids().filter { it !in approvedSet }
    }

    fun allPlayersCompleted(): Boolean =
        participants.isNotEmpty() && remainingPerformerUids().isEmpty()

    fun rankedPlayers(): List<Pair<TruthDarePlayer, PlayerTdScore>> {
        return orderedPlayers().map { player ->
            player to (scores[player.uid] ?: PlayerTdScore(uid = player.uid))
        }.sortedWith(
            compareByDescending<Pair<TruthDarePlayer, PlayerTdScore>> { it.second.totalPoints }
                .thenByDescending { it.second.roundsPlayed }
                .thenBy { it.first.bestName.lowercase() }
        )
    }

    fun formattedAvgScore(): String = currentRound.formattedAvgRating()
}

/**
 * Curated prompt pools for the 1-tap "Shuffle Idea" chip during the Asker Prompting phase.
 */
object TruthDarePrompts {
    val truthIdeas: List<String> = listOf(
        "What's the most chaotic thing you've done on impulse this year?",
        "Who in your contacts do you secretly check up on the most?",
        "What's the weirdest lie you told that people actually believed?",
        "What's one song in your playlist you'd be embarrassed to play on aux?",
        "What's your biggest green flag AND your biggest red flag?",
        "If you could ghost one responsibility forever, what would it be?",
        "What's the pettiest reason you've ever stopped talking to someone?",
        "What was your very first impression of the person asking this?",
        "What's a secret talent nobody in this group knows you have?",
        "What's the last screenshot you took on your phone? Explain it.",
        "Have you ever pretended your phone died to avoid replying?",
        "What's the boldest DM you've ever sent (or almost sent)?",
        "If everyone in this group got stranded on an island, who's the leader?",
        "What's something you're secretly super proud of?",
        "What's the funniest misunderstanding you've ever had over text?",
        "Which habit of yours drives your friends crazy?",
        "What's one thing you'd immediately change if you were invisible for a day?",
        "Who's the last person who made you genuinely nervous?"
    )

    val dareIdeas: List<String> = listOf(
        "Send a 10-second voice note singing the chorus of your favorite song.",
        "Take a dramatic 0.5x selfie right now and drop it in the group chat.",
        "Send a voice note doing your best movie-trailer narrator impression.",
        "Type your next 3 messages using ONLY emojis and let us guess what you mean.",
        "Record a 5-second beatbox voice note with full confidence.",
        "Send a voice note hyping up the Asker like a boxing ring announcer.",
        "Draw a quick doodle of the Asker using the Doodle tool and send it!",
        "Send a voice note speaking in an overly dramatic posh accent for 10 seconds.",
        "Reply to this dare with a 4-line freestyle rap about this group chat.",
        "Take a photo of the weirdest object within arm's reach right now.",
        "Send a voice note trying to say 'red lorry, yellow lorry' 5 times fast.",
        "Compliment every single person in this group in one voice note.",
        "Record a voice note pitching a terrible invention like you're on Shark Tank.",
        "Tell a 1-sentence horror story in a whispered voice note.",
        "Take a photo of your current view right this second — no tidying up!",
        "Send a voice note giving an Oscar acceptance speech thanking your phone."
    )

    fun randomIdea(choice: TruthDareChoice, exclude: String = ""): String {
        val pool = if (choice == TruthDareChoice.DARE) dareIdeas else truthIdeas
        val candidates = pool.filter { !it.equals(exclude.trim(), ignoreCase = true) }
        return (if (candidates.isNotEmpty()) candidates else pool).random()
    }
}

@Immutable
data class ParsedTruthDareChoicePill(
    val roundNumber: Int,
    val performerName: String,
    val choice: TruthDareChoice
)

@Immutable
data class ParsedTruthDareChallenge(
    val roundNumber: Int,
    val choice: TruthDareChoice,
    val performerName: String,
    val askerName: String,
    val promptText: String,
    val audioUrl: String = "",
    val audioDurationSec: Int = 0
)

@Immutable
data class ParsedTruthDareResult(
    val roundNumber: Int,
    val choice: TruthDareChoice,
    val performerName: String,
    val scoreLabel: String,
    val passed: Boolean,
    val skipped: Boolean,
    val pointsAwarded: Int
)

@Immutable
data class LeaderboardRowEntry(
    val rank: Int,
    val uid: String,
    val name: String,
    val photoUrl: String,
    val scoreLabel: String,
    val totalPoints: Double,
    val roundsPlayed: Int
)

@Immutable
data class ParsedTruthDareLeaderboard(
    val groupName: String,
    val dateLabel: String,
    val totalRounds: Int,
    val entries: List<LeaderboardRowEntry>
)

object TruthDareChallengeCodec {
    private const val CHOICE_PREFIX = "🎯TD_CHOICE::"
    private const val PREFIX = "🔥TD_CARD::"
    private const val PREFIX_V2 = "🔥TD_CARD2::"
    private const val RESULT_PREFIX = "🏆TD_RESULT::"
    private const val LEADERBOARD_PREFIX = "🏅TD_LEADERBOARD::"

    fun isGameAnnouncement(text: String): Boolean =
        text.startsWith(CHOICE_PREFIX) || text.startsWith(PREFIX) || text.startsWith(PREFIX_V2) ||
            text.startsWith(RESULT_PREFIX) || text.startsWith(LEADERBOARD_PREFIX)

    fun isVoiceChallengePayload(raw: String?): Boolean = raw?.startsWith(PREFIX_V2) == true

    fun encodeChoiceAnnouncement(
        roundNumber: Int,
        performerName: String,
        choice: TruthDareChoice
    ): String {
        val safePerformer = performerName.replace("|", " ").trim().ifBlank { "Player" }
        return "$CHOICE_PREFIX$roundNumber|$safePerformer|${choice.wire}"
    }

    fun parseChoiceAnnouncement(raw: String?): ParsedTruthDareChoicePill? {
        val trimmed = raw?.trim().orEmpty()
        if (!trimmed.startsWith(CHOICE_PREFIX)) return null
        val parts = trimmed.removePrefix(CHOICE_PREFIX).split("|", limit = 3)
        if (parts.size < 3) return null
        val choice = TruthDareChoice.fromWire(parts[2])
        if (choice == TruthDareChoice.NONE) return null
        return ParsedTruthDareChoicePill(
            roundNumber = parts[0].toIntOrNull() ?: 1,
            performerName = parts[1].trim().ifBlank { "Player" },
            choice = choice
        )
    }

    fun encodeChallengeMessage(
        roundNumber: Int,
        choice: TruthDareChoice,
        performerName: String,
        askerName: String,
        promptText: String,
        audioUrl: String = "",
        audioDurationSec: Int = 0
    ): String {
        val safePerformer = performerName.replace("|", " ").trim().ifBlank { "Player" }
        val safeAsker = askerName.replace("|", " ").trim().ifBlank { "Asker" }
        val safePrompt = promptText.trim()
        val safeAudio = audioUrl.trim()
        return if (safeAudio.isNotBlank()) {
            val json = JSONObject().apply {
                put("r", roundNumber)
                put("c", choice.wire)
                put("p", safePerformer)
                put("a", safeAsker)
                put("t", safePrompt)
                put("u", safeAudio)
                put("d", audioDurationSec.coerceAtLeast(1))
            }
            "$PREFIX_V2${json}"
        } else {
            "$PREFIX$roundNumber|${choice.wire}|$safePerformer|$safeAsker|$safePrompt"
        }
    }

    fun parseChallengeMessage(raw: String?): ParsedTruthDareChallenge? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.startsWith(PREFIX_V2)) {
            return runCatching {
                val obj = JSONObject(trimmed.removePrefix(PREFIX_V2))
                val text = obj.optString("t", "").trim()
                val audio = obj.optString("u", "").trim()
                if (text.isBlank() && audio.isBlank()) return null
                ParsedTruthDareChallenge(
                    roundNumber = obj.optInt("r", 1),
                    choice = TruthDareChoice.fromWire(obj.optString("c", "DARE")),
                    performerName = obj.optString("p", "Player").ifBlank { "Player" },
                    askerName = obj.optString("a", "Asker").ifBlank { "Asker" },
                    promptText = text,
                    audioUrl = audio,
                    audioDurationSec = obj.optInt("d", 1)
                )
            }.getOrNull()
        }
        if (!trimmed.startsWith(PREFIX)) return null
        val body = trimmed.removePrefix(PREFIX)
        val parts = body.split("|", limit = 5)
        if (parts.size < 5) return null
        val prompt = parts[4].trim()
        if (prompt.isBlank()) return null
        return ParsedTruthDareChallenge(
            roundNumber = parts[0].toIntOrNull() ?: 1,
            choice = TruthDareChoice.fromWire(parts[1]),
            performerName = parts[2].trim().ifBlank { "Player" },
            askerName = parts[3].trim().ifBlank { "Asker" },
            promptText = prompt
        )
    }

    fun encodeResultMessage(
        roundNumber: Int,
        choice: TruthDareChoice,
        performerName: String,
        scoreLabel: String,
        passed: Boolean = true,
        skipped: Boolean = false,
        pointsAwarded: Int = 0
    ): String {
        val safePerformer = performerName.replace("|", " ").trim().ifBlank { "Player" }
        val safeScore = scoreLabel.replace("|", "").trim().ifBlank { "0.0" }
        return "$RESULT_PREFIX$roundNumber|${choice.wire}|$safePerformer|$safeScore|${if (passed) 1 else 0}|${if (skipped) 1 else 0}|$pointsAwarded"
    }

    fun parseResultMessage(raw: String?): ParsedTruthDareResult? {
        val trimmed = raw?.trim().orEmpty()
        if (!trimmed.startsWith(RESULT_PREFIX)) return null
        val parts = trimmed.removePrefix(RESULT_PREFIX).split("|", limit = 7)
        if (parts.size < 7) return null
        return ParsedTruthDareResult(
            roundNumber = parts[0].toIntOrNull() ?: 1,
            choice = TruthDareChoice.fromWire(parts[1]),
            performerName = parts[2].trim().ifBlank { "Player" },
            scoreLabel = parts[3].trim().ifBlank { "0.0" },
            passed = parts[4] == "1",
            skipped = parts[5] == "1",
            pointsAwarded = parts[6].toIntOrNull() ?: 0
        )
    }

    fun encodeLeaderboardMessage(
        session: TruthDareSession,
        groupName: String
    ): String {
        val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
        val ranked = session.rankedPlayers()
        val arr = JSONArray()
        ranked.forEachIndexed { idx, (player, score) ->
            arr.put(
                JSONObject().apply {
                    put("rk", idx + 1)
                    put("u", player.uid)
                    put("n", player.bestName.take(28))
                    put("ph", player.photoUrl.take(360))
                    put("s", score.formattedPoints())
                    put("pts", score.totalPoints)
                    put("rd", score.roundsPlayed)
                }
            )
        }
        val root = JSONObject().apply {
            put("g", groupName.trim().ifBlank { "Group Chat" }.take(40))
            put("dt", dateLabel)
            put("tr", session.completedPerformers.size.coerceAtLeast(session.currentRound.roundNumber))
            put("rows", arr)
        }
        return "$LEADERBOARD_PREFIX$root"
    }

    fun parseLeaderboardMessage(raw: String?): ParsedTruthDareLeaderboard? {
        val trimmed = raw?.trim().orEmpty()
        if (!trimmed.startsWith(LEADERBOARD_PREFIX)) return null
        return runCatching {
            val root = JSONObject(trimmed.removePrefix(LEADERBOARD_PREFIX))
            val rowsArr = root.optJSONArray("rows") ?: JSONArray()
            val rows = buildList {
                for (i in 0 until rowsArr.length()) {
                    val o = rowsArr.optJSONObject(i) ?: continue
                    add(
                        LeaderboardRowEntry(
                            rank = o.optInt("rk", i + 1),
                            uid = o.optString("u", ""),
                            name = o.optString("n", "Player").ifBlank { "Player" },
                            photoUrl = o.optString("ph", ""),
                            scoreLabel = o.optString("s", "0.0"),
                            totalPoints = o.optDouble("pts", 0.0),
                            roundsPlayed = o.optInt("rd", 1)
                        )
                    )
                }
            }
            if (rows.isEmpty()) return null
            ParsedTruthDareLeaderboard(
                groupName = root.optString("g", "Group Chat").ifBlank { "Group Chat" },
                dateLabel = root.optString("dt", ""),
                totalRounds = root.optInt("tr", rows.size),
                entries = rows
            )
        }.getOrNull()
    }

    fun previewSummary(raw: String?): String? {
        parseChoiceAnnouncement(raw)?.let { c ->
            val emoji = if (c.choice == TruthDareChoice.DARE) "🔥" else "✨"
            return "$emoji ${c.performerName} chose ${c.choice.label}!"
        }
        parseChallengeMessage(raw)?.let { parsed ->
            val emoji = if (parsed.choice == TruthDareChoice.DARE) "🔥" else "✨"
            val body = when {
                parsed.promptText.isNotBlank() && parsed.audioUrl.isNotBlank() ->
                    "🎙️ Voice ${parsed.choice.label} · ${parsed.promptText}"
                parsed.audioUrl.isNotBlank() ->
                    "🎙️ Voice ${parsed.choice.label} (${parsed.audioDurationSec}s)"
                else -> parsed.promptText
            }
            return "$emoji ${parsed.choice.label} for ${parsed.performerName}: $body"
        }
        parseResultMessage(raw)?.let { res ->
            return "✓ R${res.roundNumber} · ${res.performerName} rated ${res.scoreLabel}/10"
        }
        parseLeaderboardMessage(raw)?.let { lb ->
            val winner = lb.entries.firstOrNull()
            return if (winner != null) {
                "🏆 Truth & Dare Leaderboard · #1 ${winner.name} (${winner.scoreLabel}/10)"
            } else {
                "🏆 Truth & Dare Final Leaderboard"
            }
        }
        return null
    }
}
