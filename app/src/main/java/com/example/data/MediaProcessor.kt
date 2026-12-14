package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class PreparedBinary(
    val bytes: ByteArray,
    val fileName: String,
    val contentType: String,
    val width: Int = 0,
    val height: Int = 0
)

data class PreparedVideo(
    val videoBytes: ByteArray,
    val fileName: String,
    val contentType: String,
    val thumbnailBytes: ByteArray?,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
)

object MediaProcessor {

    const val MAX_VIDEO_BYTES: Long = 25L * 1024L * 1024L

    suspend fun compressImageUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1440,
        jpegQuality: Int = 82
    ): Result<PreparedBinary> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val originalName = queryDisplayName(context, uri)
                ?.substringBeforeLast('.')
                ?.ifBlank { "photo" } ?: "photo"

            val exifOrientation = readExifOrientation(context, uri)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Unable to decode selected image."))
            }

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to open selected image."))

            val oriented = applyExifOrientation(decoded, exifOrientation)
            if (oriented !== decoded) decoded.recycle()

            val scaled = scaleBitmapToMax(oriented, maxDimension)
            if (scaled !== oriented) oriented.recycle()

            // Flatten any alpha channel onto an exact-size opaque white canvas before JPEG encoding
            // so transparent pixels in PNG/WebP/screenshots never serialize as solid black areas.
            val finalBitmap = if (scaled.hasAlpha()) {
                Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888).also { opaque ->
                    val canvas = Canvas(opaque)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(scaled, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                    scaled.recycle()
                }
            } else {
                scaled
            }

            val finalW = finalBitmap.width
            val finalH = finalBitmap.height
            val output = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)
            finalBitmap.recycle()

            Result.success(
                PreparedBinary(
                    bytes = output.toByteArray(),
                    fileName = "${originalName}.jpg",
                    contentType = "image/jpeg",
                    width = finalW,
                    height = finalH
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        val resolver = context.contentResolver
        val fromFd = runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                ExifInterface(pfd.fileDescriptor).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED
                )
            }
        }.getOrNull()
        if (fromFd != null && fromFd != ExifInterface.ORIENTATION_UNDEFINED) {
            return fromFd
        }
        return runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    }

    suspend fun compressDoodleBitmap(
        bitmap: Bitmap,
        quality: Int = 85
    ): Result<PreparedBinary> = withContext(Dispatchers.IO) {
        try {
            val scaled = scaleBitmapToMax(bitmap, 1280)
            val finalW = scaled.width
            val finalH = scaled.height
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, quality, out)
            if (scaled !== bitmap) scaled.recycle()
            Result.success(
                PreparedBinary(
                    bytes = out.toByteArray(),
                    fileName = "doodle_${System.currentTimeMillis()}.png",
                    contentType = "image/png",
                    width = finalW,
                    height = finalH
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun prepareVideoAndThumbnail(
        context: Context,
        uri: Uri,
        maxBytes: Long = MAX_VIDEO_BYTES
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

            var durationMs = 0L
            var videoWidth = 0
            var videoHeight = 0

            // Extract crisp JPEG poster thumbnail (max 720px) + exact duration & dimensions
            val thumbnailBytes = try {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                    val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                        ?.toIntOrNull() ?: 0
                    if (rot == 90 || rot == 270) {
                        videoWidth = rawH
                        videoHeight = rawW
                    } else {
                        videoWidth = rawW
                        videoHeight = rawH
                    }
                    val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                    frame?.let { bmp ->
                        val scaled = scaleBitmapToMax(bmp, 720)
                        if (videoWidth <= 0 || videoHeight <= 0) {
                            videoWidth = scaled.width
                            videoHeight = scaled.height
                        }
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
                        if (scaled !== bmp) scaled.recycle()
                        bmp.recycle()
                        out.toByteArray()
                    }
                } finally {
                    runCatching { retriever.release() }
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
                    thumbnailBytes = thumbnailBytes,
                    durationMs = durationMs.coerceAtLeast(0L),
                    width = videoWidth,
                    height = videoHeight
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun extractVideoDurationMs(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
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

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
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
