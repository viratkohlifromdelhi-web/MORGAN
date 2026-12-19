package com.example.chess

import com.example.data.MorganHttpClient
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Free open-source Stockfish cloud evaluation client backed by the shared [MorganHttpClient] pool:
 * 1) **Lichess Cloud Eval API** (`https://lichess.org/api/cloud-eval`) — instant deep Stockfish
 *    evaluations (depth 30–70+) from Lichess's open crowdsourced evaluation database.
 * 2) **Chess-API.com** (`https://chess-api.com/v1`) — live Stockfish NNUE evaluation for positions
 *    not cached in Lichess's cloud DB.
 *
 * Always fails fast and gracefully falls back to the offline [ChessEvaluator] PeSTO engine so
 * post-match review and career analysis work reliably even offline or when rate-limited.
 */
object ChessCloudAnalyzer {
    const val SOURCE_LICHESS = "Lichess Stockfish"
    const val SOURCE_CHESS_API = "Stockfish NNUE"

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val cache = ConcurrentHashMap<String, PositionEval>()
    private const val MAX_CACHE_SIZE = 512

    private val httpClient by lazy {
        MorganHttpClient.base.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    /** Clears the in-memory evaluation cache (useful for tests or memory pressure). */
    fun clearCache() {
        cache.clear()
    }

    /**
     * Evaluates [fen] using open-source cloud Stockfish APIs with automatic fallback to local
     * PeSTO alpha-beta search.
     */
    suspend fun evaluateWithCloudFallback(
        fen: String,
        allowChessApi: Boolean = true,
        localDepth: Int = 3,
        localTimeMs: Long = 180L
    ): PositionEval = withContext(Dispatchers.IO) {
        val cleanFen = fen.trim().ifBlank { ChessEngineHelper.INITIAL_FEN }
        val key = ChessEngineHelper.positionKey(cleanFen)
        cache[key]?.let { cached ->
            return@withContext cached
        }

        // 1) Try Lichess open crowdsourced Stockfish cloud eval (instant & deep)
        fetchLichessCloudEval(cleanFen)?.let { eval ->
            putCache(key, eval)
            return@withContext eval
        }

        // 2) Try Chess-API.com live Stockfish NNUE (for uncached middlegame/endgame positions)
        if (allowChessApi) {
            fetchChessApiEval(cleanFen, depth = 12)?.let { eval ->
                putCache(key, eval)
                return@withContext eval
            }
        }

        // 3) Guaranteed offline fallback: local PeSTO alpha-beta + quiescence search
        val local = ChessEvaluator.evaluatePosition(
            fen = cleanFen,
            maxDepth = localDepth,
            maxTimeMs = localTimeMs
        )
        putCache(key, local)
        local
    }

    /**
     * Fast Lichess-only lookup (returns null if uncached or offline). Ideal for enriching opening
     * and early-middlegame plies in parallel without hitting rate limits.
     */
    suspend fun fetchLichessOnly(fen: String): PositionEval? = withContext(Dispatchers.IO) {
        val cleanFen = fen.trim().ifBlank { return@withContext null }
        val key = ChessEngineHelper.positionKey(cleanFen)
        cache[key]?.takeIf { it.source == SOURCE_LICHESS || it.source == SOURCE_CHESS_API }?.let {
            return@withContext it
        }
        fetchLichessCloudEval(cleanFen)?.also { putCache(key, it) }
    }

    private fun fetchLichessCloudEval(fen: String): PositionEval? {
        return runCatching {
            val encoded = URLEncoder.encode(fen, Charsets.UTF_8.name())
            val req = Request.Builder()
                .url("https://lichess.org/api/cloud-eval?fen=$encoded&multiPv=1")
                .header("Accept", "application/json")
                .header("User-Agent", "MorganChessAnalyzer/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                val pvs = json.optJSONArray("pvs") ?: return null
                if (pvs.length() == 0) return null
                val top = pvs.getJSONObject(0)
                val depth = json.optInt("depth", 0)
                val mate = if (top.has("mate") && !top.isNull("mate")) top.optInt("mate") else null
                val cp = if (mate != null) {
                    if (mate > 0) ChessEvaluator.MATE_SCORE - mate else -ChessEvaluator.MATE_SCORE - mate
                } else {
                    top.optInt("cp", 0)
                }
                val movesStr = top.optString("moves").trim()
                val uciMoves = if (movesStr.isNotBlank()) movesStr.split(Regex("\\s+")) else emptyList()
                val bestUci = uciMoves.firstOrNull().orEmpty()
                val pvSan = convertUciLineToSan(fen, uciMoves.take(6))
                PositionEval(
                    cpWhite = cp,
                    mateIn = mate,
                    bestMoveUci = bestUci,
                    bestMoveSan = pvSan.firstOrNull().orEmpty(),
                    pvSan = pvSan,
                    depth = depth,
                    source = SOURCE_LICHESS
                )
            }
        }.getOrNull()
    }

    private fun fetchChessApiEval(fen: String, depth: Int): PositionEval? {
        return runCatching {
            val payload = JSONObject().apply {
                put("fen", fen)
                put("depth", depth.coerceIn(6, 16))
                put("variants", 1)
            }.toString()
            val req = Request.Builder()
                .url("https://chess-api.com/v1")
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                if (json.optString("type") == "error") return null
                val mate = if (json.has("mate") && !json.isNull("mate")) json.optInt("mate") else null
                val centipawns = if (json.has("centipawns") && !json.isNull("centipawns")) {
                    json.optString("centipawns").toIntOrNull()
                        ?: (json.optDouble("eval", 0.0) * 100.0).toInt()
                } else {
                    (json.optDouble("eval", 0.0) * 100.0).toInt()
                }
                val cpWhite = if (mate != null && mate != 0) {
                    if (mate > 0) ChessEvaluator.MATE_SCORE - mate else -ChessEvaluator.MATE_SCORE - mate
                } else {
                    centipawns
                }
                val bestUci = json.optString("move").trim()
                val bestSan = json.optString("san").trim()
                val pvRaw = json.optJSONArray("continuationArr")
                val pvUci = buildList {
                    if (bestUci.isNotBlank()) add(bestUci)
                    if (pvRaw != null) {
                        for (i in 0 until pvRaw.length().coerceAtMost(5)) {
                            val m = pvRaw.optString(i).trim()
                            if (m.isNotBlank() && m != bestUci) add(m)
                        }
                    }
                }
                val pvSan = convertUciLineToSan(fen, pvUci)
                PositionEval(
                    cpWhite = cpWhite,
                    mateIn = mate?.takeIf { it != 0 },
                    bestMoveUci = bestUci,
                    bestMoveSan = bestSan.ifBlank { pvSan.firstOrNull().orEmpty() },
                    pvSan = if (pvSan.isNotEmpty()) pvSan else listOfNotNull(bestSan.takeIf { it.isNotBlank() }),
                    depth = json.optInt("depth", depth),
                    source = SOURCE_CHESS_API
                )
            }
        }.getOrNull()
    }

    private fun convertUciLineToSan(startFen: String, uciMoves: List<String>): List<String> {
        val out = ArrayList<String>(uciMoves.size)
        var curFen = startFen
        for (raw in uciMoves) {
            val uci = raw.trim().lowercase()
            if (uci.length < 4) break
            val from = uci.substring(0, 2)
            val to = uci.substring(2, 4)
            val promo = if (uci.length >= 5) uci.substring(4, 5) else null
            val res = ChessEngineHelper.applyMove(curFen, emptyList(), from, to, promo) ?: break
            out.add(res.san)
            curFen = res.newFen
            if (res.gameOutcome != ChessEngineHelper.OUTCOME_ONGOING) break
        }
        return out
    }

    private fun putCache(key: String, eval: PositionEval) {
        if (cache.size >= MAX_CACHE_SIZE) {
            cache.clear()
        }
        // Never overwrite a deep cloud eval with a shallow local eval
        val prev = cache[key]
        if (prev != null &&
            (prev.source == SOURCE_LICHESS || prev.source == SOURCE_CHESS_API) &&
            eval.source == ChessEvaluator.SOURCE_LOCAL
        ) {
            return
        }
        cache[key] = eval
    }
}
