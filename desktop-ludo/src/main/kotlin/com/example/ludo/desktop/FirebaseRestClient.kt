package com.example.ludo.desktop

import com.example.ludo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

class FirebaseApiException(
    val statusCode: Int,
    override val message: String
) : RuntimeException(message)

/**
 * Pure JVM Firebase Auth + Firestore Username Lookup + RTDB REST/SSE client.
 * Mirrors Morgan Android's exact authentication identity rules and RTDB wire schema.
 */
class FirebaseRestClient(
    private val config: FirebaseRuntimeConfig,
    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private data class CachedProfile(val profile: UserProfileLite, val expiresAtMs: Long)
    private val profileCache = ConcurrentHashMap<String, CachedProfile>()

    @Volatile
    private var serverClockOffsetMs: Long = 0L

    fun serverNowMs(): Long = System.currentTimeMillis() + serverClockOffsetMs

    private fun updateServerClockOffset(response: HttpResponse<*>) {
        val dateHeader = response.headers().firstValue("date").orElse(null) ?: return
        runCatching {
            val serverEpoch = ZonedDateTime.parse(dateHeader, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant()
                .toEpochMilli()
            val offset = serverEpoch - System.currentTimeMillis()
            // Ignore wild clock skew headers > 24h to protect countdown stability
            if (kotlin.math.abs(offset) <= 86_400_000L) {
                serverClockOffsetMs = offset
            }
        }
    }

    private suspend fun sendWithRetry(
        req: HttpRequest,
        maxAttempts: Int = 3
    ): HttpResponse<String> {
        var attempt = 0
        var lastError: Exception? = null
        while (attempt < maxAttempts) {
            attempt++
            try {
                val resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString())
                updateServerClockOffset(resp)
                val code = resp.statusCode()
                if (code !in 500..599 && code != 429 || attempt >= maxAttempts) {
                    return resp
                }
            } catch (e: Exception) {
                lastError = e
                if (attempt >= maxAttempts) throw e
            }
            val baseDelay = (250L shl (attempt - 1)).coerceAtMost(2_000L)
            val jitter = Random.nextLong(0L, 180L)
            delay(baseDelay + jitter)
        }
        throw lastError ?: FirebaseApiException(0, "Network request failed.")
    }

    private fun requireConfigured() {
        if (!config.isConfigured) {
            throw FirebaseApiException(
                0,
                "Firebase API key is not configured for this build. Use Offline (Local / Bots) or rebuild with FIREBASE_API_KEY."
            )
        }
    }

    suspend fun signInWithEmailOrUsername(
        rawIdentifier: String,
        password: String
    ): SavedDesktopSession = withContext(Dispatchers.IO) {
        requireConfigured()
        val cleaned = rawIdentifier.trim().lowercase(Locale.US)
        if (cleaned.isBlank() || password.isBlank()) {
            throw FirebaseApiException(400, "Enter your email or @username and password.")
        }
        val isEmail = isEmailInput(cleaned)
        val normalizedUser = cleaned.removePrefix("@").replace(" ", "")
        val candidates = linkedSetOf<String>()
        if (isEmail) {
            candidates.add(cleaned)
        } else {
            val lookup = lookupUsernameRecord(normalizedUser)
            listOfNotNull(lookup?.email, lookup?.authEmail, lookup?.pendingEmail)
                .map { it.trim().lowercase(Locale.US) }
                .filter { isEmailInput(it) }
                .forEach { candidates.add(it) }
            if (normalizedUser.isNotBlank()) {
                candidates.add("$normalizedUser@chatapp.local")
            }
        }
        var lastError: FirebaseApiException? = null
        for (email in candidates) {
            try {
                val session = signInWithPassword(email, password)
                val profile = fetchUserProfileSafe(session.uid, session.idToken)
                return@withContext session.copy(
                    username = profile?.username?.ifBlank { if (!isEmail) normalizedUser else "" } ?: if (!isEmail) normalizedUser else "",
                    displayName = profile?.displayName?.ifBlank { session.displayName.ifBlank { normalizedUser.ifBlank { email.substringBefore('@') } } }
                        ?: session.displayName.ifBlank { normalizedUser.ifBlank { email.substringBefore('@') } },
                    photoUrl = profile?.photoUrl.orEmpty()
                )
            } catch (e: FirebaseApiException) {
                lastError = e
                if (e.statusCode != 400 && e.statusCode != 401 && e.statusCode != 403) {
                    throw e
                }
            }
        }
        throw lastError ?: FirebaseApiException(401, "Invalid credentials.")
    }

    suspend fun signUp(
        emailOrUsername: String,
        password: String,
        displayName: String
    ): SavedDesktopSession = withContext(Dispatchers.IO) {
        requireConfigured()
        val cleaned = emailOrUsername.trim().lowercase(Locale.US)
        val email = if (isEmailInput(cleaned)) cleaned else "${cleaned.removePrefix("@").replace(" ", "")}@chatapp.local"
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
            put("returnSecureToken", true)
        }.toString()
        val url = "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${enc(config.apiKey)}"
        val resp = postJson(url, body)
        val obj = parseObject(resp.body())
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), friendlyAuthError(extractErrorMessage(obj)))
        }
        val uid = obj.str("localId")
        val idToken = obj.str("idToken")
        val refreshToken = obj.str("refreshToken")
        val expiresIn = obj.str("expiresIn").toLongOrNull() ?: 3600L
        val cleanName = displayName.trim().ifBlank { cleaned.removePrefix("@").substringBefore('@') }
        val handle = cleaned.removePrefix("@").substringBefore('@').replace(Regex("[^a-z0-9_]"), "").take(24)
        val newSession = SavedDesktopSession(
            uid = uid,
            email = email,
            username = handle,
            displayName = cleanName,
            idToken = idToken,
            refreshToken = refreshToken,
            expiresAtMs = System.currentTimeMillis() + (expiresIn - 60L).coerceAtLeast(60L) * 1000L
        )
        // Best-effort initial Firestore profile doc strictly satisfying firestore.rules create checks
        runCatching {
            val fields = buildJsonObject {
                put("uid", FirestoreValueCodec.stringVal(uid))
                put("email", FirestoreValueCodec.stringVal(email))
                put("username", FirestoreValueCodec.stringVal(handle))
                put("displayName", FirestoreValueCodec.stringVal(cleanName))
                put("name", FirestoreValueCodec.stringVal(cleanName))
                put("photoURL", FirestoreValueCodec.stringVal(""))
                put("theme", FirestoreValueCodec.stringVal("noir"))
                put("ludoWins", FirestoreValueCodec.intVal(0L))
                put("totalChats", FirestoreValueCodec.intVal(0L))
                put("totalMessagesSent", FirestoreValueCodec.intVal(0L))
            }
            val mask = listOf("uid", "email", "username", "displayName", "name", "photoURL", "theme", "ludoWins", "totalChats", "totalMessagesSent")
            firestorePatch("users/$uid", fields, mask, idToken)
            if (handle.length >= 3) {
                val existing = lookupUsernameRecord(handle)
                if (existing == null) {
                    val uFields = buildJsonObject {
                        put("uid", FirestoreValueCodec.stringVal(uid))
                        put("username", FirestoreValueCodec.stringVal(handle))
                        put("email", FirestoreValueCodec.stringVal(email))
                        put("authEmail", FirestoreValueCodec.stringVal(email))
                    }
                    firestorePatch("usernames/$handle", uFields, listOf("uid", "username", "email", "authEmail"), idToken)
                }
            }
        }
        newSession
    }

    suspend fun sendPasswordResetEmail(rawIdentifier: String): String = withContext(Dispatchers.IO) {
        requireConfigured()
        val cleaned = rawIdentifier.trim().lowercase(Locale.US)
        if (cleaned.isBlank()) {
            throw FirebaseApiException(400, "Enter your email or @username first.")
        }
        val targetEmail = if (isEmailInput(cleaned)) {
            cleaned
        } else {
            val normalizedUser = cleaned.removePrefix("@").replace(" ", "")
            val lookup = lookupUsernameRecord(normalizedUser)
            val resolved = listOfNotNull(lookup?.email, lookup?.authEmail)
                .map { it.trim().lowercase(Locale.US) }
                .firstOrNull { isEmailInput(it) && !it.endsWith("@chatapp.local") }
            resolved ?: throw FirebaseApiException(
                404,
                "No resettable email found for @$normalizedUser. Enter your account email address."
            )
        }
        val body = buildJsonObject {
            put("requestType", "PASSWORD_RESET")
            put("email", targetEmail)
        }.toString()
        val url = "https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=${enc(config.apiKey)}"
        val resp = postJson(url, body)
        val obj = parseObject(resp.body())
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), friendlyAuthError(extractErrorMessage(obj)))
        }
        targetEmail
    }

    private fun signInWithPassword(email: String, password: String): SavedDesktopSession {
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
            put("returnSecureToken", true)
        }.toString()
        val url = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${enc(config.apiKey)}"
        val resp = postJson(url, body)
        val obj = parseObject(resp.body())
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), friendlyAuthError(extractErrorMessage(obj)))
        }
        val expiresIn = obj.str("expiresIn").toLongOrNull() ?: 3600L
        return SavedDesktopSession(
            uid = obj.str("localId"),
            email = obj.str("email").ifBlank { email },
            displayName = obj.str("displayName"),
            idToken = obj.str("idToken"),
            refreshToken = obj.str("refreshToken"),
            expiresAtMs = System.currentTimeMillis() + (expiresIn - 60L).coerceAtLeast(60L) * 1000L
        )
    }

    suspend fun refreshSession(session: SavedDesktopSession): SavedDesktopSession = withContext(Dispatchers.IO) {
        requireConfigured()
        val form = "grant_type=refresh_token&refresh_token=${enc(session.refreshToken)}"
        val req = HttpRequest.newBuilder()
            .uri(URI.create("https://securetoken.googleapis.com/v1/token?key=${enc(config.apiKey)}"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .timeout(REQUEST_TIMEOUT)
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        val resp = sendWithRetry(req, maxAttempts = 2)
        val obj = parseObject(resp.body())
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "Session expired. Please sign in again.")
        }
        val expiresIn = obj.str("expires_in").toLongOrNull() ?: 3600L
        session.copy(
            uid = obj.str("user_id").ifBlank { session.uid },
            idToken = obj.str("id_token").ifBlank { session.idToken },
            refreshToken = obj.str("refresh_token").ifBlank { session.refreshToken },
            expiresAtMs = System.currentTimeMillis() + (expiresIn - 60L).coerceAtLeast(60L) * 1000L
        )
    }

    data class UsernameLookup(val uid: String, val email: String?, val authEmail: String?, val pendingEmail: String?)
    data class UserProfileLite(val uid: String, val username: String, val displayName: String, val photoUrl: String)

    fun lookupUsernameRecord(username: String): UsernameLookup? = runCatching {
        val clean = username.trim().removePrefix("@").lowercase(Locale.US)
        if (clean.isBlank() || config.projectId.isBlank()) return null
        val url = "${firestoreDocumentsBaseUrl()}/usernames/${enc(clean)}"
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(REQUEST_TIMEOUT)
            .GET()
            .build()
        val resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString())
        if (resp.statusCode() !in 200..299) return null
        val fields = parseObject(resp.body())["fields"]?.jsonObject ?: return null
        UsernameLookup(
            uid = fields.firestoreString("uid").orEmpty(),
            email = fields.firestoreString("email"),
            authEmail = fields.firestoreString("authEmail"),
            pendingEmail = fields.firestoreString("pendingEmail")
        )
    }.getOrNull()

    fun fetchUserProfileSafe(uid: String, idToken: String, forceRefresh: Boolean = false): UserProfileLite? = runCatching {
        if (uid.isBlank() || config.projectId.isBlank()) return null
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            profileCache[uid]?.takeIf { it.expiresAtMs > now }?.let { return it.profile }
        }
        val url = "${firestoreDocumentsBaseUrl()}/users/${enc(uid)}"
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Authorization", "Bearer $idToken")
            .timeout(REQUEST_TIMEOUT)
            .GET()
            .build()
        val resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString())
        if (resp.statusCode() !in 200..299) return null
        val fields = parseObject(resp.body())["fields"]?.jsonObject ?: return null
        val profile = UserProfileLite(
            uid = fields.firestoreString("uid").orEmpty().ifBlank { uid },
            username = fields.firestoreString("username").orEmpty(),
            displayName = fields.firestoreString("displayName") ?: fields.firestoreString("name").orEmpty(),
            photoUrl = fields.firestoreString("photoURL") ?: fields.firestoreString("photoUrl").orEmpty()
        )
        profileCache[uid] = CachedProfile(profile, now + PROFILE_CACHE_TTL_MS)
        profile
    }.getOrNull()

    suspend fun firestoreGet(docPath: String, idToken: String): JsonObject? = withContext(Dispatchers.IO) {
        requireConfigured()
        val url = "${firestoreDocumentsBaseUrl()}/${docPath.trim('/')}"
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Authorization", "Bearer $idToken")
            .timeout(REQUEST_TIMEOUT)
            .GET()
            .build()
        val resp = sendWithRetry(req, maxAttempts = 2)
        if (resp.statusCode() == 404) return@withContext null
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "Firestore GET failed (${resp.statusCode()}): ${resp.body().take(180)}")
        }
        parseObject(resp.body())
    }

    suspend fun firestoreRunQuery(
        parentPath: String,
        structuredQuery: JsonObject,
        idToken: String
    ): List<JsonObject> = withContext(Dispatchers.IO) {
        requireConfigured()
        val base = firestoreDocumentsBaseUrl()
        val cleanParent = parentPath.trim('/')
        val url = if (cleanParent.isEmpty()) "$base:runQuery" else "$base/$cleanParent:runQuery"
        val body = buildJsonObject { put("structuredQuery", structuredQuery) }.toString()
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Authorization", "Bearer $idToken")
            .header("Content-Type", "application/json")
            .timeout(Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString())
        updateServerClockOffset(resp)
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "Firestore query failed (${resp.statusCode()}): ${resp.body().take(200)}")
        }
        val arr = runCatching { json.parseToJsonElement(resp.body()).jsonArray }.getOrNull() ?: return@withContext emptyList()
        arr.mapNotNull { (it as? JsonObject)?.get("document") as? JsonObject }
    }

    suspend fun firestorePatch(
        docPath: String,
        fields: JsonObject,
        updateMask: List<String>,
        idToken: String
    ): JsonObject = withContext(Dispatchers.IO) {
        requireConfigured()
        val maskQuery = updateMask.joinToString("&") { "updateMask.fieldPaths=${enc(it)}" }
        val base = "${firestoreDocumentsBaseUrl()}/${docPath.trim('/')}"
        val url = if (maskQuery.isNotEmpty()) "$base?$maskQuery" else base
        val body = buildJsonObject { put("fields", fields) }.toString()
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Authorization", "Bearer $idToken")
            .header("Content-Type", "application/json")
            .timeout(REQUEST_TIMEOUT)
            .method("PATCH", HttpRequest.BodyPublishers.ofString(body))
            .build()
        val resp = sendWithRetry(req, maxAttempts = 2)
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "Firestore PATCH failed (${resp.statusCode()}): ${resp.body().take(200)}")
        }
        parseObject(resp.body())
    }

    suspend fun firestoreCommit(writes: JsonArray, idToken: String): JsonObject = withContext(Dispatchers.IO) {
        requireConfigured()
        val url = "${firestoreDocumentsBaseUrl()}:commit"
        val body = buildJsonObject { put("writes", writes) }.toString()
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Authorization", "Bearer $idToken")
            .header("Content-Type", "application/json")
            .timeout(Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString())
        updateServerClockOffset(resp)
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "Firestore commit failed (${resp.statusCode()}): ${resp.body().take(220)}")
        }
        parseObject(resp.body())
    }

    suspend fun firestoreDelete(docPath: String, idToken: String): Unit = withContext(Dispatchers.IO) {
        requireConfigured()
        val url = "${firestoreDocumentsBaseUrl()}/${docPath.trim('/')}"
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Authorization", "Bearer $idToken")
            .timeout(REQUEST_TIMEOUT)
            .DELETE()
            .build()
        val resp = sendWithRetry(req, maxAttempts = 2)
        if (resp.statusCode() !in 200..299 && resp.statusCode() != 404) {
            throw FirebaseApiException(resp.statusCode(), "Firestore DELETE failed (${resp.statusCode()}): ${resp.body().take(160)}")
        }
    }

    fun firestoreDocumentName(docPath: String): String =
        "projects/${config.projectId}/databases/${config.firestoreDatabaseId}/documents/${docPath.trim('/')}"

    private fun firestoreDocumentsBaseUrl(): String =
        "https://firestore.googleapis.com/v1/projects/${enc(config.projectId)}/databases/${enc(config.firestoreDatabaseId)}/documents"

    suspend fun rtdbGet(path: String, idToken: String): JsonElement = withContext(Dispatchers.IO) {
        val url = rtdbUrl(path, idToken)
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(REQUEST_TIMEOUT)
            .GET()
            .build()
        val resp = sendWithRetry(req, maxAttempts = 3)
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "RTDB GET failed (${resp.statusCode()})")
        }
        if (resp.body().isBlank() || resp.body().trim() == "null") JsonNull
        else json.parseToJsonElement(resp.body())
    }

    suspend fun rtdbPut(path: String, idToken: String, payload: JsonElement): Unit = withContext(Dispatchers.IO) {
        val url = rtdbUrl(path, idToken)
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Content-Type", "application/json")
            .timeout(REQUEST_TIMEOUT)
            .PUT(HttpRequest.BodyPublishers.ofString(payload.toString()))
            .build()
        val resp = sendWithRetry(req, maxAttempts = 3)
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "RTDB PUT failed (${resp.statusCode()}): ${resp.body().take(160)}")
        }
    }

    suspend fun rtdbPatch(path: String, idToken: String, payload: JsonObject): Unit = withContext(Dispatchers.IO) {
        val url = rtdbUrl(path, idToken)
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Content-Type", "application/json")
            .timeout(REQUEST_TIMEOUT)
            .method("PATCH", HttpRequest.BodyPublishers.ofString(payload.toString()))
            .build()
        val resp = sendWithRetry(req, maxAttempts = 3)
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "RTDB PATCH failed (${resp.statusCode()}): ${resp.body().take(160)}")
        }
    }

    suspend fun rtdbPost(path: String, idToken: String, payload: JsonElement): String = withContext(Dispatchers.IO) {
        val url = rtdbUrl(path, idToken)
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Content-Type", "application/json")
            .timeout(REQUEST_TIMEOUT)
            .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
            .build()
        val resp = sendWithRetry(req, maxAttempts = 2)
        if (resp.statusCode() !in 200..299) {
            throw FirebaseApiException(resp.statusCode(), "RTDB POST failed (${resp.statusCode()}): ${resp.body().take(160)}")
        }
        parseObject(resp.body()).str("name")
    }

    suspend fun rtdbDelete(path: String, idToken: String): Unit = withContext(Dispatchers.IO) {
        val url = rtdbUrl(path, idToken)
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(REQUEST_TIMEOUT)
            .DELETE()
            .build()
        val resp = sendWithRetry(req, maxAttempts = 2)
        if (resp.statusCode() !in 200..299 && resp.statusCode() != 404) {
            throw FirebaseApiException(resp.statusCode(), "RTDB DELETE failed (${resp.statusCode()})")
        }
    }

    /**
     * Real Firebase RTDB SSE (`text/event-stream`) listener with deep-merge patch handling,
     * exponential backoff reconnect, and automatic polling fallback if SSE drops.
     */
    fun observeRtdbPath(path: String, tokenProvider: suspend () -> String): Flow<JsonElement> = flow {
        var rootState: JsonElement = JsonNull
        var backoffMs = 1_000L
        val ctx = currentCoroutineContext()

        while (ctx.isActive) {
            val token = tokenProvider()
            var sseOpened = false
            try {
                // Persistent SSE stream: no short HttpRequest timeout (that terminates the response body prematurely).
                // Keep-alive frames, EOF, and auth_revoked handle lifecycle cleanly.
                val req = HttpRequest.newBuilder()
                    .uri(URI.create(rtdbUrl(path, token)))
                    .header("Accept", "text/event-stream")
                    .header("Cache-Control", "no-cache")
                    .GET()
                    .build()
                val resp = httpClient.send(req, HttpResponse.BodyHandlers.ofInputStream())
                updateServerClockOffset(resp)
                if (resp.statusCode() == 401 || resp.statusCode() == 403) {
                    throw FirebaseApiException(resp.statusCode(), "Auth token rejected for SSE stream.")
                }
                if (resp.statusCode() !in 200..299) {
                    throw FirebaseApiException(resp.statusCode(), "SSE HTTP ${resp.statusCode()}")
                }
                sseOpened = true
                backoffMs = 1_000L
                resp.body().use { stream ->
                    BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
                        var eventName = ""
                        val dataBuilder = StringBuilder()
                        while (ctx.isActive) {
                            val line = reader.readLine() ?: break
                            when {
                                line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
                                line.startsWith("data:") -> {
                                    if (dataBuilder.isNotEmpty()) dataBuilder.append('\n')
                                    dataBuilder.append(line.removePrefix("data:").trim())
                                }
                                line.isEmpty() -> {
                                    val payload = dataBuilder.toString()
                                    dataBuilder.setLength(0)
                                    when (eventName) {
                                        "put", "patch" -> {
                                            val eventObj = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
                                            if (eventObj != null) {
                                                val subPath = eventObj.str("path", "/")
                                                val data = eventObj["data"] ?: JsonNull
                                                rootState = applySseEvent(rootState, eventName, subPath, data)
                                                emit(rootState)
                                            }
                                        }
                                        "auth_revoked" -> throw FirebaseApiException(401, "auth_revoked")
                                    }
                                    eventName = ""
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (!ctx.isActive) break
                // Fallback single poll so players stay synced even if SSE disconnects briefly
                runCatching {
                    val freshToken = tokenProvider()
                    val polled = rtdbGet(path, freshToken)
                    if (polled != rootState) {
                        rootState = polled
                        emit(rootState)
                    }
                }
                if (!sseOpened) {
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2L).coerceAtMost(15_000L)
                } else {
                    delay(1_200L)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun postJson(url: String, jsonBody: String): HttpResponse<String> {
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Content-Type", "application/json")
            .timeout(REQUEST_TIMEOUT)
            .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
            .build()
        val resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString())
        updateServerClockOffset(resp)
        return resp
    }

    private fun rtdbUrl(path: String, idToken: String): String {
        val cleanPath = path.trim('/')
        return "${config.rtdbUrl}/$cleanPath.json?auth=${enc(idToken)}"
    }

    private fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private fun parseObject(raw: String): JsonObject =
        runCatching { json.parseToJsonElement(raw).jsonObject }.getOrDefault(JsonObject(emptyMap()))

    private fun extractErrorMessage(obj: JsonObject): String =
        obj["error"]?.jsonObject?.str("message") ?: obj.str("message", "Authentication failed.")

    private fun friendlyAuthError(code: String): String = when {
        code.contains("INVALID_LOGIN_CREDENTIALS") || code.contains("INVALID_PASSWORD") || code.contains("EMAIL_NOT_FOUND") ->
            "Incorrect email/username or password."
        code.contains("EMAIL_EXISTS") -> "An account with that email or username already exists."
        code.contains("WEAK_PASSWORD") -> "Password must be at least 6 characters."
        code.contains("TOO_MANY_ATTEMPTS") -> "Too many attempts. Please wait a moment and try again."
        else -> code.replace('_', ' ').lowercase(Locale.US).replaceFirstChar { it.uppercase() }
    }

    companion object {
        val REQUEST_TIMEOUT: Duration = Duration.ofSeconds(15)
        private const val PROFILE_CACHE_TTL_MS = 10 * 60 * 1000L

        fun isEmailInput(input: String): Boolean {
            val clean = input.trim().lowercase(Locale.US)
            val at = clean.indexOf('@')
            return at > 0 && at < clean.lastIndex
        }

        /**
         * Pure SSE event merger exposed for unit tests.
         */
        fun applySseEvent(current: JsonElement, event: String, path: String, data: JsonElement): JsonElement {
            val segments = path.split('/').filter { it.isNotBlank() }
            if (segments.isEmpty()) {
                return if (event == "patch" && current is JsonObject && data is JsonObject) {
                    mergeObjects(current, data)
                } else {
                    data
                }
            }
            return setAtPath(current, segments, 0, data, isPatch = event == "patch")
        }

        private fun setAtPath(
            node: JsonElement,
            segments: List<String>,
            idx: Int,
            data: JsonElement,
            isPatch: Boolean
        ): JsonElement {
            val key = segments[idx]
            val map = (node as? JsonObject)?.toMutableMap() ?: LinkedHashMap()
            if (idx == segments.lastIndex) {
                if (data is JsonNull) {
                    map.remove(key)
                } else if (isPatch && map[key] is JsonObject && data is JsonObject) {
                    map[key] = mergeObjects(map[key]!!.jsonObject, data)
                } else {
                    map[key] = data
                }
            } else {
                val child = map[key] ?: JsonObject(emptyMap())
                map[key] = setAtPath(child, segments, idx + 1, data, isPatch)
            }
            return JsonObject(map)
        }

        private fun mergeObjects(base: JsonObject, patch: JsonObject): JsonObject {
            val merged = base.toMutableMap()
            for ((k, v) in patch) {
                if (v is JsonNull) merged.remove(k)
                else if (v is JsonObject && merged[k] is JsonObject) merged[k] = mergeObjects(merged[k]!!.jsonObject, v)
                else merged[k] = v
            }
            return JsonObject(merged)
        }
    }
}

internal fun JsonObject.str(key: String, default: String = ""): String {
    val el = this[key] ?: return default
    if (el is JsonNull) return default
    return (el as? JsonPrimitive)?.contentOrNull ?: default
}

internal fun JsonObject.long(key: String, default: Long = 0L): Long {
    val el = this[key] as? JsonPrimitive ?: return default
    return el.longOrNull ?: el.contentOrNull?.toLongOrNull() ?: default
}

internal fun JsonObject.int(key: String, default: Int = 0): Int {
    val el = this[key] as? JsonPrimitive ?: return default
    return el.intOrNull ?: el.contentOrNull?.toIntOrNull() ?: default
}

internal fun JsonObject.bool(key: String, default: Boolean = false): Boolean {
    val el = this[key] as? JsonPrimitive ?: return default
    return el.booleanOrNull ?: el.contentOrNull?.equals("true", ignoreCase = true) ?: default
}

private fun JsonObject.firestoreString(key: String): String? =
    this[key]?.jsonObject?.get("stringValue")?.jsonPrimitive?.contentOrNull
