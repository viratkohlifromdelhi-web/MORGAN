package com.example.data

import kotlinx.coroutines.ensureActive

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Persistent local disk cache for Voice Notes (`.m4a`) and short chat Videos (`.mp4`)
 * stored inside `context.filesDir/morgan_av_cache/` with a 150 MB LRU eviction cap.
 *
 * - Downloads each remote voice note / video ONCE on first play/view via atomic `.tmp` -> `renameTo`.
 * - Subsequent replays check [getLocalFile] and play directly from local disk with 0 KB bandwidth.
 * - Normalizes cache keys by stripping rotating Supabase/CDN signing tokens (`token=`, `sig=`, etc.)
 *   while preserving path & version parameters.
 */
object MediaFileCache {
    private const val TAG = "MediaFileCache"
    const val DIR_NAME = "morgan_av_cache"
    private const val MAX_BYTES = 150L * 1024L * 1024L
    private const val DEFAULT_MAX_SINGLE_FILE_BYTES = 35L * 1024L * 1024L

    private val inFlightDownloads = ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<File?>>()
    private val ioLock = Any()

    private val bgScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t ->
            Log.w(TAG, "Background AV cache error: ${t.message}")
        }
    )

    private val httpClient: OkHttpClient by lazy {
        MorganHttpClient.base.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun cacheDirectory(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Returns the already-downloaded local [File] if present and non-empty, touching its
     * `lastModified` timestamp for LRU accounting. Never hits the network.
     */
    fun getLocalFile(context: Context, rawUrl: String, defaultExt: String = "bin"): File? {
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isBlank()) return null
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            val direct = File(cleanUrl.removePrefix("file://"))
            return if (direct.exists() && direct.length() > 0L) direct else null
        }
        val target = fileForUrl(context, cleanUrl, defaultExt)
        if (target.exists() && target.isFile && target.length() > 0L) {
            runCatching { target.setLastModified(System.currentTimeMillis()) }
            return target
        }
        val legacyDir = File(context.applicationContext.cacheDir, DIR_NAME)
        val legacyTarget = File(legacyDir, target.name)
        if (legacyTarget.exists() && legacyTarget.isFile && legacyTarget.length() > 0L) {
            runCatching { legacyTarget.setLastModified(System.currentTimeMillis()) }
            return legacyTarget
        }
        return null
    }

    /**
     * Immediately seeds the normalized URL cache entry with already-compressed local bytes so
     * newly sent photos/videos render cleanly from disk with zero duplicate network fetches.
     */
    fun preseedUrlBytes(
        context: Context,
        rawUrl: String,
        defaultExt: String,
        bytes: ByteArray
    ) {
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isBlank() || bytes.isEmpty()) return
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) return
        val appCtx = context.applicationContext
        val target = fileForUrl(appCtx, cleanUrl, defaultExt)
        synchronized(ioLock) {
            runCatching {
                val parent = target.parentFile
                if (parent != null && !parent.exists()) parent.mkdirs()
                val tmp = File(parent, "${target.name}.${System.nanoTime()}.tmp")
                FileOutputStream(tmp).use { output ->
                    output.write(bytes)
                    output.flush()
                }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    runCatching { tmp.delete() }
                } else {
                    runCatching { target.setLastModified(System.currentTimeMillis()) }
                    pruneLruLocked(appCtx)
                }
            }
        }
    }

    /**
     * Returns the local cached file immediately if present; otherwise downloads it atomically
     * on [Dispatchers.IO], enforces the 150 MB LRU cap, and returns the local file (or `null`
     * if offline/download fails so callers can gracefully fall back).
     */
    suspend fun getOrDownloadFile(
        context: Context,
        rawUrl: String,
        defaultExt: String = "m4a",
        maxSingleFileBytes: Long = DEFAULT_MAX_SINGLE_FILE_BYTES
    ): File? = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isBlank()) return@withContext null
        val appCtx = context.applicationContext
        getLocalFile(appCtx, cleanUrl, defaultExt)?.let { return@withContext it }
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext null
        }
        val target = fileForUrl(appCtx, cleanUrl, defaultExt)
        val key = target.name
        val completion = kotlinx.coroutines.CompletableDeferred<File?>()
        val pending = inFlightDownloads.putIfAbsent(key, completion)
        if (pending != null) return@withContext pending.await()?.takeIf { it.length() <= maxSingleFileBytes }

        try {
            val req = Request.Builder().url(cleanUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body ?: return@withContext null
                val contentLen = body.contentLength()
                if (contentLen > maxSingleFileBytes) return@withContext null

                val parent = target.parentFile
                if (parent != null && !parent.exists()) parent.mkdirs()
                val tmp = File(parent, "${target.name}.${System.nanoTime()}.tmp")
                var totalRead = 0L
                val ok = runCatching {
                    body.byteStream().use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                val read = input.read(buf)
                                if (read <= 0) break
                                totalRead += read
                                if (totalRead > maxSingleFileBytes) {
                                    throw IllegalStateException("File exceeds cache single-file cap")
                                }
                                output.write(buf, 0, read)
                            }
                            output.flush()
                        }
                    }
                    totalRead > 0L
                }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) {
                        tmp.delete()
                        throw it
                    }
                }.getOrDefault(false)

                if (!ok) {
                    runCatching { tmp.delete() }
                    return@withContext null
                }

                synchronized(ioLock) {
                    if (target.exists() && !tmp.renameTo(target)) {
                        target.delete()
                        if (!tmp.renameTo(target)) {
                            runCatching { tmp.delete() }
                            return@withContext null
                        }
                    } else if (!target.exists() && !tmp.renameTo(target)) {
                        runCatching { tmp.delete() }
                        return@withContext null
                    }
                    runCatching { target.setLastModified(System.currentTimeMillis()) }
                    pruneLruLocked(appCtx)
                }
                target
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Log.d(TAG, "AV cache download skipped (${t.message})")
            null
        } finally {
            completion.complete(target.takeIf { it.isFile && it.length() > 0L })
            inFlightDownloads.remove(key, completion)
        }
    }

    /**
     * Fires a silent background download for a voice note or short video so the next replay is
     * instant and 100% local.
     */
    fun prefetchInBackground(
        context: Context,
        rawUrl: String,
        defaultExt: String = "mp4",
        maxSingleFileBytes: Long = 25L * 1024L * 1024L
    ) {
        val cleanUrl = rawUrl.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            return
        }
        val appCtx = context.applicationContext
        if (getLocalFile(appCtx, cleanUrl, defaultExt) != null) return
        bgScope.launch {
            getOrDownloadFile(appCtx, cleanUrl, defaultExt, maxSingleFileBytes)
        }
    }

    fun getNamedFile(context: Context, fileName: String): File? {
        val safe = fileName.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (safe.isBlank()) return null
        val target = File(cacheDirectory(context.applicationContext), safe)
        if (target.exists() && target.isFile && target.length() > 0L) {
            runCatching { target.setLastModified(System.currentTimeMillis()) }
            return target
        }
        return null
    }

    fun writeNamedFileBytes(context: Context, fileName: String, bytes: ByteArray): File? {
        if (bytes.isEmpty()) return null
        val safe = fileName.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (safe.isBlank()) return null
        val appCtx = context.applicationContext
        val target = File(cacheDirectory(appCtx), safe)
        return runCatching {
            val tmp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
            }
            synchronized(ioLock) {
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    runCatching { tmp.delete() }
                    return@runCatching null
                }
                runCatching { target.setLastModified(System.currentTimeMillis()) }
                pruneLruLocked(appCtx)
            }
            target
        }.getOrNull()
    }

    suspend fun getOrDownloadNamedFile(
        context: Context,
        fileName: String,
        rawUrl: String,
        maxSingleFileBytes: Long = 20L * 1024L * 1024L
    ): File? = withContext(Dispatchers.IO) {
        val safe = fileName.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        val cleanUrl = rawUrl.trim()
        if (safe.isBlank() || cleanUrl.isBlank()) return@withContext null
        val appCtx = context.applicationContext
        getNamedFile(appCtx, safe)?.let { return@withContext it }
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext null
        }
        val target = File(cacheDirectory(appCtx), safe)
        val completion = kotlinx.coroutines.CompletableDeferred<File?>()
        val pending = inFlightDownloads.putIfAbsent(safe, completion)
        if (pending != null) return@withContext pending.await()?.takeIf { it.length() <= maxSingleFileBytes }

        try {
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "MorganAndroid/1.0")
                .header("Accept", "*/*")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body ?: return@withContext null
                if (body.contentLength() > maxSingleFileBytes) return@withContext null

                val parent = target.parentFile
                if (parent != null && !parent.exists()) parent.mkdirs()
                val tmp = File(parent, "${target.name}.${System.nanoTime()}.tmp")
                var totalRead = 0L
                val ok = runCatching {
                    body.byteStream().use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                val read = input.read(buf)
                                if (read <= 0) break
                                totalRead += read
                                if (totalRead > maxSingleFileBytes) {
                                    throw IllegalStateException("Vault file exceeds cache cap")
                                }
                                output.write(buf, 0, read)
                            }
                            output.flush()
                        }
                    }
                    totalRead > 0L
                }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) {
                        tmp.delete()
                        throw it
                    }
                }.getOrDefault(false)

                if (!ok) {
                    runCatching { tmp.delete() }
                    return@withContext null
                }

                synchronized(ioLock) {
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        runCatching { tmp.delete() }
                        return@withContext null
                    }
                    runCatching { target.setLastModified(System.currentTimeMillis()) }
                    pruneLruLocked(appCtx)
                }
                target
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Log.d(TAG, "Named cache download skipped ($safe): ${t.message}")
            null
        } finally {
            completion.complete(target.takeIf { it.isFile && it.length() > 0L })
            inFlightDownloads.remove(safe, completion)
        }
    }

    fun prefetchNamedFileInBackground(
        context: Context,
        fileName: String,
        rawUrl: String,
        maxSingleFileBytes: Long = 20L * 1024L * 1024L
    ) {
        val appCtx = context.applicationContext
        if (getNamedFile(appCtx, fileName) != null) return
        bgScope.launch {
            getOrDownloadNamedFile(appCtx, fileName, rawUrl, maxSingleFileBytes)
        }
    }

    fun evictNamedFile(context: Context, fileName: String) {
        val safe = fileName.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (safe.isBlank()) return
        synchronized(ioLock) {
            runCatching {
                val target = File(cacheDirectory(context.applicationContext), safe)
                if (target.exists()) target.delete()
            }
        }
    }

    fun diskSizeBytes(context: Context): Long = runCatching {
        val dir = cacheDirectory(context)
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    fun clearCache(context: Context) {
        synchronized(ioLock) {
            runCatching {
                val dir = cacheDirectory(context)
                dir.listFiles()?.forEach { child ->
                    runCatching { child.deleteRecursively() }
                }
            }
        }
    }

    private fun pruneLruLocked(context: Context) {
        runCatching {
            val dir = cacheDirectory(context)
            val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }.orEmpty()
            var total = files.sumOf { it.length() }
            if (total <= MAX_BYTES) return
            val sortedOldestFirst = files.sortedBy { it.lastModified() }
            for (f in sortedOldestFirst) {
                if (total <= (MAX_BYTES * 85L / 100L)) break
                val len = f.length()
                if (f.delete()) {
                    total -= len
                }
            }
        }
    }

    private val EXPIRING_QUERY_PARAMS = setOf(
        "token",
        "access_token",
        "sig",
        "signature",
        "exp",
        "expires",
        "x-amz-signature",
        "x-amz-date",
        "x-amz-credential",
        "x-amz-expires",
        "x-amz-signedheaders",
        "x-amz-security-token"
    )

    /**
     * Pure JVM URL cache-key normalizer that strips volatile signed query tokens (`token`, `exp`,
     * `Expires`, `signature`, `sig`, `X-Amz-*`, `X-Goog-*`, etc.) while preserving scheme, host,
     * path, and explicit version/non-expiring query parameters.
     */
    fun stableCacheKey(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            val uri = java.net.URI(trimmed)
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            if (scheme != "http" && scheme != "https") {
                return@runCatching trimmed.substringBefore('#')
            }
            val portSuffix = if (uri.port != -1 &&
                !((scheme == "http" && uri.port == 80) || (scheme == "https" && uri.port == 443))
            ) {
                ":${uri.port}"
            } else {
                ""
            }
            val path = uri.rawPath.orEmpty()
            val retainedQuery = uri.rawQuery.orEmpty()
                .split('&')
                .filter { pair ->
                    if (pair.isBlank()) return@filter false
                    val rawName = pair.substringBefore('=')
                    val name = runCatching {
                        java.net.URLDecoder.decode(rawName, "UTF-8").lowercase()
                    }.getOrDefault(rawName.lowercase())
                    name !in EXPIRING_QUERY_PARAMS &&
                        !name.startsWith("x-amz-") &&
                        !name.startsWith("x-goog-")
                }
                .sorted()
                .joinToString("&")
            val base = if (host.isNotBlank()) "$scheme://$host$portSuffix$path" else trimmed.substringBefore('?').substringBefore('#')
            if (retainedQuery.isNotEmpty()) "$base?$retainedQuery" else base
        }.getOrDefault(trimmed.substringBefore('?').substringBefore('#'))
    }

    private fun fileForUrl(context: Context, rawUrl: String, defaultExt: String): File {
        val normalized = stableCacheKey(rawUrl)
        val ext = inferExtension(normalized, defaultExt)
        val hash = sha256Hex(normalized)
        return File(cacheDirectory(context), "${hash}.$ext")
    }

    private fun inferExtension(normalizedUrl: String, defaultExt: String): String {
        val cleanPath = normalizedUrl.substringBefore('?').lowercase()
        val candidate = cleanPath.substringAfterLast('.', "").take(5)
        return when (candidate) {
            "m4a", "aac", "mp3", "ogg", "wav", "opus", "mp4", "webm", "mov", "mkv" -> candidate
            else -> defaultExt.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "bin" }
        }
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        bytes.forEach { b -> sb.append("%02x".format(b)) }
        return sb.toString()
    }
}
