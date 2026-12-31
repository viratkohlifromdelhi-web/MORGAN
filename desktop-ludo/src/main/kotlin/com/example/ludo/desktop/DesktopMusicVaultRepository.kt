package com.example.ludo.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.Duration
import java.util.Locale

data class DesktopSharedTrack(
    val id: String,
    val title: String,
    val artist: String = "Unknown Artist",
    val durationSec: Int = 0,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val audioUrl: String = "",
    val storageProvider: String = "b2",
    val storagePath: String = "",
    val mimeType: String = "audio/mpeg",
    val fileExtension: String = "mp3",
    val bitrateKbps: Int = 0,
    val uploadedByUid: String = "",
    val uploadedByUsername: String = "member",
    val createdAt: Long = 0L,
    val playCount: Long = 0L
) {
    val formattedDuration: String
        get() {
            val sec = if (durationSec > 0) durationSec else (durationMs / 1000L).toInt()
            if (sec <= 0) return "--:--"
            return "%d:%02d".format(sec / 60, sec % 60)
        }

    val formattedSize: String
        get() {
            if (fileSizeBytes <= 0L) return ""
            val mb = fileSizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) "%.1f MB".format(Locale.US, mb) else "${(fileSizeBytes / 1024L).coerceAtLeast(1L)} KB"
        }
}

data class DesktopVaultRecording(
    val id: String,
    val title: String,
    val gameType: String = "GAME",
    val roomCode: String = "",
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val fileExtension: String = "m4a",
    val audioUrl: String = "",
    val recordedByUid: String = "",
    val recordedByUsername: String = "member",
    val createdAtMs: Long = 0L,
    val isLocalFile: Boolean = false
) {
    val formattedDuration: String
        get() {
            val sec = (durationMs / 1000L).toInt()
            if (sec <= 0) return "--:--"
            return "%d:%02d".format(sec / 60, sec % 60)
        }
}

/**
 * Pure JVM Firestore REST repository for Morgan's Music Vault (`shared_music` & `vaultRecordings`)
 * plus local recordings folder scanning under `%APPDATA%\MorganLudo\recordings\`.
 */
class DesktopMusicVaultRepository(
    private val firebase: FirebaseRestClient,
    private val sessionProvider: suspend () -> SavedDesktopSession,
    private val onSessionRefreshed: (SavedDesktopSession) -> Unit,
    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()
) {
    companion object {
        const val SUPER_ADMIN_UID = "jbycNE0K3rT07ZJvW8fksmkRyUz2"
        private val SUPPORTED_EXTS = setOf("mp3", "m4a", "mp4", "aac", "wav", "flac", "ogg")

        fun isVaultAdmin(uid: String?): Boolean = uid?.trim() == SUPER_ADMIN_UID

        fun localRecordingsDir(): Path = DesktopConfig.appDataDir().resolve("recordings")

        fun downloadsDir(): Path {
            val home = System.getProperty("user.home", ".")
            val dl = Paths.get(home, "Downloads")
            return if (Files.isDirectory(dl)) dl else Paths.get(home)
        }

        fun decodeSharedTrack(doc: JsonObject): DesktopSharedTrack? {
            val f = FirestoreValueCodec.fieldsOf(doc)
            val audioUrl = FirestoreValueCodec.readString(f, "audioUrl").trim()
            val title = FirestoreValueCodec.readString(f, "title").trim()
            if (audioUrl.isBlank() || title.isBlank()) return null
            val id = FirestoreValueCodec.readString(f, "id").ifBlank { FirestoreValueCodec.docNameToId(doc.str("name")) }
            val durationSec = FirestoreValueCodec.readLong(f, "durationSec", 0L).toInt().coerceAtLeast(0)
            val durationMs = FirestoreValueCodec.readLong(f, "durationMs", 0L).coerceAtLeast(0L)
                .let { if (it > 0L) it else durationSec * 1000L }
            val ext = FirestoreValueCodec.readString(f, "fileExtension").lowercase(Locale.US)
                .takeIf { it in SUPPORTED_EXTS } ?: "mp3"
            return DesktopSharedTrack(
                id = id,
                title = title,
                artist = FirestoreValueCodec.readString(f, "artist").ifBlank { "Unknown Artist" },
                durationSec = if (durationSec > 0) durationSec else (durationMs / 1000L).toInt(),
                durationMs = durationMs,
                fileSizeBytes = FirestoreValueCodec.readLong(f, "fileSizeBytes", 0L).coerceAtLeast(0L),
                audioUrl = audioUrl,
                storageProvider = FirestoreValueCodec.readString(f, "storageProvider").ifBlank { "b2" },
                storagePath = FirestoreValueCodec.readString(f, "storagePath"),
                mimeType = FirestoreValueCodec.readString(f, "mimeType").ifBlank { "audio/mpeg" },
                fileExtension = ext,
                bitrateKbps = FirestoreValueCodec.readLong(f, "bitrateKbps", 0L).toInt().coerceAtLeast(0),
                uploadedByUid = FirestoreValueCodec.readString(f, "uploadedByUid"),
                uploadedByUsername = FirestoreValueCodec.readString(f, "uploadedByUsername").ifBlank { "member" },
                createdAt = FirestoreValueCodec.readLong(f, "createdAt", 0L),
                playCount = FirestoreValueCodec.readLong(f, "playCount", 0L).coerceAtLeast(0L)
            )
        }

        fun decodeRecording(doc: JsonObject): DesktopVaultRecording? {
            val f = FirestoreValueCodec.fieldsOf(doc)
            val audioUrl = FirestoreValueCodec.readString(f, "audioUrl").ifBlank {
                FirestoreValueCodec.readString(f, "remoteUrl")
            }.trim()
            if (audioUrl.isBlank() || audioUrl.startsWith("file:", ignoreCase = true)) return null
            val id = FirestoreValueCodec.readString(f, "id").ifBlank { FirestoreValueCodec.docNameToId(doc.str("name")) }
            return DesktopVaultRecording(
                id = id,
                title = FirestoreValueCodec.readString(f, "title").ifBlank { "Game Recording" },
                gameType = FirestoreValueCodec.readString(f, "gameType").ifBlank { "GAME" },
                roomCode = FirestoreValueCodec.readString(f, "roomCode"),
                durationMs = FirestoreValueCodec.readLong(f, "durationMs", 0L),
                fileSizeBytes = FirestoreValueCodec.readLong(f, "fileSizeBytes", 0L),
                fileExtension = FirestoreValueCodec.readString(f, "fileExtension").ifBlank { "m4a" },
                audioUrl = audioUrl,
                recordedByUid = FirestoreValueCodec.readString(f, "recordedByUid"),
                recordedByUsername = FirestoreValueCodec.readString(f, "recordedByUsername").ifBlank { "member" },
                createdAtMs = FirestoreValueCodec.readLong(f, "createdAtMs", 0L),
                isLocalFile = false
            )
        }
    }

    private suspend fun validToken(): String {
        val current = sessionProvider()
        if (System.currentTimeMillis() >= current.expiresAtMs - 30_000L && current.refreshToken.isNotBlank()) {
            val refreshed = firebase.refreshSession(current)
            onSessionRefreshed(refreshed)
            return refreshed.idToken
        }
        return current.idToken
    }

    private suspend fun <T> withFreshAuth(block: suspend (String) -> T): T {
        val token = validToken()
        return try {
            block(token)
        } catch (e: FirebaseApiException) {
            if (e.statusCode == 401) {
                val refreshed = firebase.refreshSession(sessionProvider())
                onSessionRefreshed(refreshed)
                block(refreshed.idToken)
            } else throw e
        }
    }

    suspend fun listSharedTracks(): List<DesktopSharedTrack> {
        val query = buildJsonObject {
            put("from", buildJsonArray {
                add(buildJsonObject { put("collectionId", "shared_music") })
            })
            put("orderBy", buildJsonArray {
                add(buildJsonObject {
                    put("field", buildJsonObject { put("fieldPath", "createdAt") })
                    put("direction", "DESCENDING")
                })
            })
            put("limit", 150)
        }
        val docs = withFreshAuth { token ->
            firebase.firestoreRunQuery("", query, token)
        }
        return docs.mapNotNull(::decodeSharedTrack)
    }

    suspend fun listCloudRecordings(): List<DesktopVaultRecording> {
        val query = buildJsonObject {
            put("from", buildJsonArray {
                add(buildJsonObject { put("collectionId", "vaultRecordings") })
            })
            put("orderBy", buildJsonArray {
                add(buildJsonObject {
                    put("field", buildJsonObject { put("fieldPath", "createdAtMs") })
                    put("direction", "DESCENDING")
                })
            })
            put("limit", 100)
        }
        val docs = withFreshAuth { token ->
            firebase.firestoreRunQuery("", query, token)
        }
        return docs.mapNotNull(::decodeRecording)
    }

    fun listLocalRecordings(): List<DesktopVaultRecording> {
        val dir = localRecordingsDir().toFile()
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles().orEmpty()
            .filter { it.isFile && it.extension.lowercase(Locale.US) in SUPPORTED_EXTS && it.length() > 0L }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                DesktopVaultRecording(
                    id = "local_${file.name}",
                    title = file.nameWithoutExtension.replace('_', ' '),
                    gameType = "LOCAL",
                    fileSizeBytes = file.length(),
                    fileExtension = file.extension.lowercase(Locale.US),
                    audioUrl = file.toURI().toString(),
                    recordedByUsername = "this PC",
                    createdAtMs = file.lastModified(),
                    isLocalFile = true
                )
            }
    }

    suspend fun incrementPlayCount(trackId: String) {
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return
        runCatching {
            val writes = buildJsonArray {
                add(buildJsonObject {
                    put("transform", buildJsonObject {
                        put("document", firebase.firestoreDocumentName("shared_music/$cleanId"))
                        put("fieldTransforms", buildJsonArray {
                            add(buildJsonObject {
                                put("fieldPath", "playCount")
                                put("increment", FirestoreValueCodec.intVal(1L))
                            })
                        })
                    })
                })
            }
            withFreshAuth { token ->
                firebase.firestoreCommit(writes, token)
            }
        }
    }

    suspend fun deleteTrackAsAdmin(trackId: String) {
        val uid = sessionProvider().uid
        if (!isVaultAdmin(uid)) {
            throw SecurityException("Only Admin can delete tracks from the Music Vault.")
        }
        withFreshAuth { token ->
            firebase.firestoreDelete("shared_music/$trackId", token)
        }
    }

    suspend fun downloadTrackToDownloads(track: DesktopSharedTrack): File = withContext(Dispatchers.IO) {
        require(track.audioUrl.startsWith("https://", ignoreCase = true)) {
            "Only HTTPS audio URLs can be downloaded."
        }
        val safeName = track.title.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().take(64).ifBlank { track.id }
        val ext = track.fileExtension.takeIf { it in SUPPORTED_EXTS } ?: "mp3"
        val target = downloadsDir().resolve("$safeName.$ext").toFile()
        val req = HttpRequest.newBuilder()
            .uri(URI.create(track.audioUrl))
            .timeout(Duration.ofSeconds(60))
            .GET()
            .build()
        val resp = httpClient.send(req, HttpResponse.BodyHandlers.ofFile(target.toPath()))
        if (resp.statusCode() !in 200..299) {
            runCatching { target.delete() }
            throw FirebaseApiException(resp.statusCode(), "Download failed (HTTP ${resp.statusCode()}).")
        }
        target
    }
}
