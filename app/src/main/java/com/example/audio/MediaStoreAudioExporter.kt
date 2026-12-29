package com.example.audio

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Scoped-storage safe exporter copying an app-owned game recording into the user's shared
 * device Recordings/Music library using an 8 KB streaming buffer (zero `readBytes()`).
 *
 * Destination folders:
 * - API 31+ (`S+`): `Recordings/Morgan/`
 * - API 29–30 (`Q–R`): `Music/MorganRecordings/`
 * - API <= 28: `Music/MorganRecordings/` (guarded by `WRITE_EXTERNAL_STORAGE` `maxSdkVersion="28"`)
 */
object MediaStoreAudioExporter {
    private const val TAG = "MediaStoreAudioExporter"
    private const val STREAM_BUFFER_BYTES = 8 * 1024
    private const val ALBUM_NAME = "Morgan Game Recordings"

    fun exportDirectoryLabel(): String = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "Recordings/Morgan"
        else -> "Music/MorganRecordings"
    }

    fun hasLegacyStoragePermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun exportToDevice(
        context: Context,
        sourceFile: File,
        title: String,
        extension: String,
        mimeType: String,
        durationMs: Long,
        recorderUsername: String
    ): Result<String> = runCatching {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            throw IllegalArgumentException("Source recording file is missing or empty.")
        }
        val cleanName = sanitizeAudioFileName(title, extension)
        val cleanMime = resolveMimeType(mimeType, cleanName)
        val cleanTitle = title.trim().ifBlank { cleanName.substringBeforeLast('.') }.take(120)
        val artist = "Morgan • @${recorderUsername.trim().removePrefix("@").ifBlank { "me" }}"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStore(
                context = context.applicationContext,
                sourceFile = sourceFile,
                displayName = cleanName,
                title = cleanTitle,
                artist = artist,
                mimeType = cleanMime,
                durationMs = durationMs
            )
        } else {
            exportViaLegacyPublicDir(
                context = context.applicationContext,
                sourceFile = sourceFile,
                displayName = cleanName,
                mimeType = cleanMime
            )
        }
    }.onFailure { err ->
        Log.w(TAG, "exportToDevice failed: ${err.message}", err)
    }

    fun deleteExportedCopy(context: Context, mediaStoreUriString: String): Boolean {
        val raw = mediaStoreUriString.trim()
        if (raw.isBlank()) return false
        return runCatching {
            val uri = Uri.parse(raw)
            when (uri.scheme?.lowercase()) {
                "content" -> context.contentResolver.delete(uri, null, null) > 0
                "file" -> uri.path?.let { path -> File(path).delete() } ?: false
                else -> {
                    val f = File(raw)
                    if (f.exists()) f.delete() else false
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "deleteExportedCopy warning for $raw: ${err.message}")
        }.getOrDefault(false)
    }

    private fun exportViaMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        title: String,
        artist: String,
        mimeType: String,
        durationMs: Long
    ): String {
        val resolver = context.contentResolver
        val relativePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Environment.DIRECTORY_RECORDINGS + "/Morgan/"
        } else {
            Environment.DIRECTORY_MUSIC + "/MorganRecordings/"
        }
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.ARTIST, artist)
            put(MediaStore.Audio.Media.ALBUM, ALBUM_NAME)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            if (durationMs > 0L) {
                put(MediaStore.Audio.Media.DURATION, durationMs)
            }
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val insertedUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create MediaStore entry in $relativePath.")

        try {
            val outStream = resolver.openOutputStream(insertedUri)
                ?: throw IllegalStateException("Could not open MediaStore output stream.")
            outStream.use { out ->
                FileInputStream(sourceFile).use { input ->
                    copyWith8KbBuffer(input, out)
                    out.flush()
                }
            }
            val commitValues = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            resolver.update(insertedUri, commitValues, null, null)
            return insertedUri.toString()
        } catch (err: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw err
        }
    }

    @Suppress("DEPRECATION")
    private fun exportViaLegacyPublicDir(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): String {
        if (!hasLegacyStoragePermission(context)) {
            throw SecurityException("Storage permission is required to save a copy on Android 9 or lower.")
        }
        val musicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        val destDir = File(musicRoot, "MorganRecordings").apply { mkdirs() }
        val destFile = uniqueTargetFile(destDir, displayName)
        try {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { out ->
                    copyWith8KbBuffer(input, out)
                    out.flush()
                    runCatching { out.fd.sync() }
                }
            }
        } catch (err: Throwable) {
            runCatching { if (destFile.exists()) destFile.delete() }
            throw err
        }
        runCatching {
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf(mimeType),
                null
            )
        }
        return Uri.fromFile(destFile).toString()
    }

    private fun uniqueTargetFile(dir: File, fileName: String): File {
        val candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "m4a")
        var idx = 1
        while (idx < 500) {
            val numbered = File(dir, "${base}_$idx.$ext")
            if (!numbered.exists()) return numbered
            idx++
        }
        return File(dir, "${base}_${System.currentTimeMillis()}.$ext")
    }

    private fun copyWith8KbBuffer(input: InputStream, output: OutputStream): Long {
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            total += read
        }
        return total
    }

    private fun resolveMimeType(rawMime: String, fileName: String): String {
        val clean = rawMime.trim()
        if (clean.startsWith("audio/")) return clean
        return when (fileName.substringAfterLast('.', "m4a").lowercase()) {
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            else -> "audio/mp4"
        }
    }
}
