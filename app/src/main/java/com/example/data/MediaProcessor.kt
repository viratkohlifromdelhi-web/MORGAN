package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class PreparedBinary(
    val bytes: ByteArray,
    val fileName: String,
    val contentType: String
)

data class PreparedVideo(
    val videoBytes: ByteArray,
    val fileName: String,
    val contentType: String,
    val thumbnailBytes: ByteArray?
)

object MediaProcessor {

    suspend fun compressImageUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1280,
        jpegQuality: Int = 75
    ): Result<PreparedBinary> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val originalName = queryDisplayName(context, uri)
                ?.substringBeforeLast('.')
                ?.ifBlank { "photo" } ?: "photo"

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Unable to decode selected image."))
            }

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to open selected image."))

            val scaled = scaleBitmapToMax(decoded, maxDimension)
            val output = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()

            Result.success(
                PreparedBinary(
                    bytes = output.toByteArray(),
                    fileName = "${originalName}.jpg",
                    contentType = "image/jpeg"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun compressDoodleBitmap(
        bitmap: Bitmap,
        quality: Int = 85
    ): Result<PreparedBinary> = withContext(Dispatchers.IO) {
        try {
            val scaled = scaleBitmapToMax(bitmap, 1280)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, quality, out)
            if (scaled !== bitmap) scaled.recycle()
            Result.success(
                PreparedBinary(
                    bytes = out.toByteArray(),
                    fileName = "doodle_${System.currentTimeMillis()}.png",
                    contentType = "image/png"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun prepareVideoAndThumbnail(
        context: Context,
        uri: Uri,
        maxBytes: Long
    ): Result<PreparedVideo> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val fileName = queryDisplayName(context, uri) ?: "video_${System.currentTimeMillis()}.mp4"
            val mimeType = resolver.getType(uri)?.takeIf { it.startsWith("video/") } ?: "video/mp4"
            val declaredSize = queryFileSize(context, uri)
            if (declaredSize != null && declaredSize > maxBytes) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "Video is ${ChatSchemaConstants.formatFileSize(declaredSize)} — limit is ${ChatSchemaConstants.formatFileSize(maxBytes)}."
                    )
                )
            }

            // Extract lightweight JPEG poster thumbnail from the first video frame
            val thumbnailBytes = try {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    frame?.let { bmp ->
                        val scaled = scaleBitmapToMax(bmp, 640)
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
                        if (scaled !== bmp) scaled.recycle()
                        bmp.recycle()
                        out.toByteArray()
                    }
                } finally {
                    retriever.release()
                }
            } catch (_: Exception) {
                null
            }

            val videoBytes = resolver.openInputStream(uri)?.use { input ->
                readWithLimit(input, maxBytes)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected video."))

            Result.success(
                PreparedVideo(
                    videoBytes = videoBytes,
                    fileName = fileName,
                    contentType = mimeType,
                    thumbnailBytes = thumbnailBytes
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun prepareDocumentFile(
        context: Context,
        uri: Uri,
        maxBytes: Long
    ): Result<PreparedBinary> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val fileName = queryDisplayName(context, uri) ?: "document_${System.currentTimeMillis()}"
            val mimeType = resolver.getType(uri) ?: inferMimeType(fileName)
            val declaredSize = queryFileSize(context, uri)
            if (declaredSize != null && declaredSize > maxBytes) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "File exceeds the ${ChatSchemaConstants.formatFileSize(maxBytes)} upload limit."
                    )
                )
            }

            val bytes = resolver.openInputStream(uri)?.use { input ->
                readWithLimit(input, maxBytes)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected file."))

            Result.success(
                PreparedBinary(
                    bytes = bytes,
                    fileName = fileName,
                    contentType = mimeType
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readWithLimit(stream: java.io.InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "Selected file exceeds the ${ChatSchemaConstants.formatFileSize(maxBytes)} upload limit."
                )
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private fun queryFileSize(context: Context, uri: Uri): Long? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var longest = max(width, height)
        while (longest / 2 >= maxDim) {
            sample *= 2
            longest /= 2
        }
        return sample
    }

    private fun scaleBitmapToMax(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun inferMimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "txt" -> "text/plain"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "zip" -> "application/zip"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "mp4" -> "video/mp4"
        "m4a" -> "audio/mp4"
        else -> "application/octet-stream"
    }
}
