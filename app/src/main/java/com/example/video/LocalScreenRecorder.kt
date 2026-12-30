package com.example.video

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.data.VoiceCallManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class SavedVideoRecording(
    val filePath: String,
    val fileName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val savedAtMs: Long,
    val contextLabel: String,
    val exportedToGallery: Boolean
)

@Immutable
data class ScreenRecordingState(
    val isRecording: Boolean = false,
    val isFinalizing: Boolean = false,
    val elapsedMs: Long = 0L,
    val contextLabel: String = "",
    val errorMessage: String? = null,
    val lastSavedVideo: SavedVideoRecording? = null
)

/**
 * Full-dimension local MP4 screen + call audio recorder for DM video calls and gameplay.
 *
 * - Captures the entire display at full native aspect/dimensions (even-aligned for H.264).
 * - Uses `MediaProjection` + `VirtualDisplay` + `MediaRecorder(VideoSource.SURFACE)`.
 * - When an Agora call is active, captures mixed call audio (your mic + all remote voices) via
 *   Agora's internal recorder so the mic is NEVER double-opened, then muxes audio+video into a
 *   single MP4 using `MediaMuxer`. Falls back to `AudioSource.MIC` when no Agora call is active.
 * - Exports every recording directly to `Movies/Morgan/` via `MediaStore.Video.Media` (zero
 *   storage permission on API 29+) and retains a local copy in `filesDir/video_recordings/` for
 *   one-tap sharing.
 */
object LocalScreenRecorder {
    private const val TAG = "LocalScreenRecorder"
    private const val DEFAULT_FPS = 30

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(ScreenRecordingState())
    val state: StateFlow<ScreenRecordingState> = _state.asStateFlow()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var projectionCallback: MediaProjection.Callback? = null

    private var tempVideoFile: File? = null
    private var tempAudioFile: File? = null
    private var finalOutputFile: File? = null
    private var usedAgoraAudio = false
    private var startedElapsedRealtimeMs = 0L
    private var recordWidth = 0
    private var recordHeight = 0
    private var timerJob: Job? = null
    private var activeAppContext: Context? = null

    fun createCaptureIntent(context: Context): Intent? {
        val mpm = context.applicationContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return null
        return mpm.createScreenCaptureIntent()
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun clearLastSavedVideo() {
        _state.update { it.copy(lastSavedVideo = null) }
    }

    fun startRecording(
        context: Context,
        resultCode: Int,
        data: Intent,
        contextLabel: String
    ) {
        if (resultCode != Activity.RESULT_OK) {
            return
        }
        if (_state.value.isRecording || _state.value.isFinalizing) {
            return
        }
        val appCtx = context.applicationContext
        activeAppContext = appCtx

        scope.launch {
            val fgsReady = ScreenRecordingForegroundService.startAndAwaitReady(appCtx, contextLabel)
            if (!fgsReady) {
                _state.update { it.copy(errorMessage = "Could not start screen recording service.") }
                return@launch
            }

            try {
                val mpm = appCtx.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                    ?: error("MediaProjection service unavailable.")
                val projection = mpm.getMediaProjection(resultCode, data)
                    ?: error("Screen capture permission was not granted.")
                mediaProjection = projection

                // Android 14+: register callback strictly BEFORE createVirtualDisplay()
                val callback = object : MediaProjection.Callback() {
                    override fun onStop() {
                        if (_state.value.isRecording) {
                            stopRecording(appCtx)
                        }
                    }
                }
                projectionCallback = callback
                projection.registerCallback(callback, mainHandler)

                val (rawW, rawH, densityDpi) = resolveFullDisplayMetrics(appCtx)
                // Cap longest edge to 1920 to stay within hardware H.264 encoder limits while
                // keeping full screen aspect ratio and razor-sharp readability.
                val scale = if (maxOf(rawW, rawH) > 1920) 1920f / maxOf(rawW, rawH).toFloat() else 1f
                val w = ((rawW * scale).toInt() and 1.inv()).coerceAtLeast(360)
                val h = ((rawH * scale).toInt() and 1.inv()).coerceAtLeast(360)
                recordWidth = w
                recordHeight = h

                val outDir = ensureOutputDir(appCtx)
                val safeLabel = contextLabel
                    .replace(Regex("[^a-zA-Z0-9]+"), "_")
                    .trim('_')
                    .take(24)
                    .ifBlank { "morgan" }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val rawVideoFile = File(outDir, ".tmp_${safeLabel}_${stamp}.mp4")
                val finalFile = File(outDir, "morgan_${safeLabel}_${stamp}.mp4")
                val audioFile = File(outDir, ".tmp_${safeLabel}_${stamp}.aac")
                tempVideoFile = rawVideoFile
                finalOutputFile = finalFile

                val inAgoraCall = VoiceCallManager.state.value.isInVoice
                val hasMicPerm = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                // Never double-open MIC when Agora owns AudioRecord; capture Agora's mixed audio instead!
                val recordMicDirectly = !inAgoraCall && hasMicPerm

                val recorder = createConfiguredRecorder(
                    context = appCtx,
                    outputFile = rawVideoFile,
                    width = w,
                    height = h,
                    recordMicDirectly = recordMicDirectly
                )
                mediaRecorder = recorder
                recorder.prepare()

                val vDisplay = projection.createVirtualDisplay(
                    "MorganFullScreenRec",
                    w,
                    h,
                    densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    recorder.surface,
                    null,
                    mainHandler
                )
                virtualDisplay = vDisplay

                usedAgoraAudio = if (inAgoraCall) {
                    tempAudioFile = audioFile
                    VoiceCallManager.startInternalMixedAudioFile(audioFile)
                } else {
                    tempAudioFile = null
                    false
                }

                recorder.start()
                startedElapsedRealtimeMs = SystemClock.elapsedRealtime()
                _state.update {
                    it.copy(
                        isRecording = true,
                        isFinalizing = false,
                        elapsedMs = 0L,
                        contextLabel = contextLabel,
                        errorMessage = null
                    )
                }
                startTimerLoop()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start screen video recording", e)
                cleanupActiveHardwareLocked()
                runCatching { tempVideoFile?.delete() }
                runCatching { tempAudioFile?.delete() }
                tempVideoFile = null
                tempAudioFile = null
                finalOutputFile = null
                usedAgoraAudio = false
                ScreenRecordingForegroundService.stop(appCtx)
                _state.update {
                    it.copy(
                        isRecording = false,
                        isFinalizing = false,
                        errorMessage = e.message?.takeIf { m -> m.isNotBlank() } ?: "Could not start video recording."
                    )
                }
            }
        }
    }

    fun stopRecording(context: Context? = activeAppContext) {
        if (!_state.value.isRecording || _state.value.isFinalizing) return
        val appCtx = (context ?: activeAppContext)?.applicationContext
        val elapsed = (SystemClock.elapsedRealtime() - startedElapsedRealtimeMs).coerceAtLeast(0L)
        val rawVideo = tempVideoFile
        val rawAudio = tempAudioFile
        val finalFile = finalOutputFile
        val hadAgoraAudio = usedAgoraAudio
        val label = _state.value.contextLabel
        val w = recordWidth
        val h = recordHeight

        timerJob?.cancel()
        timerJob = null

        _state.update { it.copy(isRecording = false, isFinalizing = true) }

        if (hadAgoraAudio) {
            VoiceCallManager.stopInternalMixedAudioFile()
        }

        val recorder = mediaRecorder
        mediaRecorder = null
        val stoppedOk = runCatching {
            recorder?.stop()
            true
        }.getOrElse { err ->
            Log.w(TAG, "MediaRecorder stop warning: ${err.message}")
            false
        }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }

        cleanupProjectionOnly()
        appCtx?.let { ScreenRecordingForegroundService.stop(it) }

        tempVideoFile = null
        tempAudioFile = null
        finalOutputFile = null
        usedAgoraAudio = false

        scope.launch(Dispatchers.IO) {
            try {
                // Allow Agora audio buffer to flush cleanly before muxing.
                if (hadAgoraAudio) delay(280L)

                if (rawVideo == null || !rawVideo.exists() || rawVideo.length() <= 0L || finalFile == null) {
                    runCatching { rawVideo?.delete() }
                    runCatching { rawAudio?.delete() }
                    _state.update {
                        it.copy(
                            isFinalizing = false,
                            errorMessage = if (!stoppedOk) "Recording was too short." else "Recorded file was empty."
                        )
                    }
                    return@launch
                }

                val muxSucceeded = if (hadAgoraAudio && rawAudio != null && rawAudio.exists() && rawAudio.length() > 128L) {
                    muxVideoAndAudio(rawVideo, rawAudio, finalFile)
                } else {
                    false
                }

                val outputToSave = if (muxSucceeded && finalFile.exists() && finalFile.length() > 0L) {
                    runCatching { rawVideo.delete() }
                    finalFile
                } else {
                    if (finalFile.exists()) runCatching { finalFile.delete() }
                    if (rawVideo.renameTo(finalFile)) finalFile else rawVideo
                }
                runCatching { rawAudio?.delete() }

                val exported = if (appCtx != null) {
                    exportMp4ToGallery(appCtx, outputToSave, outputToSave.name)
                } else {
                    false
                }

                val saved = SavedVideoRecording(
                    filePath = outputToSave.absolutePath,
                    fileName = outputToSave.name,
                    durationMs = elapsed,
                    width = w,
                    height = h,
                    savedAtMs = System.currentTimeMillis(),
                    contextLabel = label,
                    exportedToGallery = exported
                )
                _state.update {
                    it.copy(
                        isRecording = false,
                        isFinalizing = false,
                        elapsedMs = 0L,
                        lastSavedVideo = saved,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed finalizing screen recording", e)
                runCatching { rawVideo?.delete() }
                runCatching { rawAudio?.delete() }
                _state.update {
                    it.copy(
                        isRecording = false,
                        isFinalizing = false,
                        errorMessage = "Could not save video recording."
                    )
                }
            }
        }
    }

    /**
     * Saves any Video Note (local `file://`, `content://`, or remote `https://`) directly
     * into the device Gallery (`Movies/Morgan/`) at full original resolution.
     */
    suspend fun saveVideoNoteToGallery(
        context: Context,
        sourceUrl: String,
        titleHint: String = "video_note"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (sourceUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Video URL is empty."))
        }
        val appCtx = context.applicationContext
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeHint = titleHint.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').take(20).ifBlank { "video_note" }
        val fileName = "morgan_${safeHint}_${stamp}.mp4"
        val tempFile = File(appCtx.cacheDir, "tmp_save_${System.currentTimeMillis()}.mp4")
        try {
            when {
                sourceUrl.startsWith("http://") || sourceUrl.startsWith("https://") -> {
                    val conn = (URL(sourceUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        instanceFollowRedirects = true
                    }
                    try {
                        if (conn.responseCode !in 200..299) {
                            error("Download failed (HTTP ${conn.responseCode})")
                        }
                        conn.inputStream.use { input ->
                            tempFile.outputStream().use { out -> input.copyTo(out) }
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
                sourceUrl.startsWith("file://") || sourceUrl.startsWith("content://") -> {
                    val uri = Uri.parse(sourceUrl)
                    val input = appCtx.contentResolver.openInputStream(uri)
                        ?: error("Could not read video file.")
                    input.use { src ->
                        tempFile.outputStream().use { dst -> src.copyTo(dst) }
                    }
                }
                else -> {
                    val localFile = File(sourceUrl)
                    if (!localFile.exists()) error("Video file not found.")
                    localFile.inputStream().use { src ->
                        tempFile.outputStream().use { dst -> src.copyTo(dst) }
                    }
                }
            }
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                error("Video file was empty.")
            }
            val ok = exportMp4ToGallery(appCtx, tempFile, fileName)
            if (ok) {
                Result.success(fileName)
            } else {
                // Keep in app filesDir on pre-Q devices
                val fallback = File(ensureOutputDir(appCtx), fileName)
                tempFile.copyTo(fallback, overwrite = true)
                Result.success(fallback.name)
            }
        } catch (e: Exception) {
            Log.w(TAG, "saveVideoNoteToGallery failed: ${e.message}")
            Result.failure(e)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _state.value.isRecording) {
                val elapsed = (SystemClock.elapsedRealtime() - startedElapsedRealtimeMs).coerceAtLeast(0L)
                _state.update { it.copy(elapsedMs = elapsed) }
                delay(250L)
            }
        }
    }

    private fun createConfiguredRecorder(
        context: Context,
        outputFile: File,
        width: Int,
        height: Int,
        recordMicDirectly: Boolean
    ): MediaRecorder {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return recorder.apply {
            if (recordMicDirectly) {
                setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setOutputFile(outputFile.absolutePath)
            setVideoSize(width, height)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            val bitrate = (width.toLong() * height.toLong() * 5L).coerceIn(2_500_000L, 10_000_000L).toInt()
            setVideoEncodingBitRate(bitrate)
            setVideoFrameRate(DEFAULT_FPS)
            if (recordMicDirectly) {
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
            }
        }
    }

    private fun cleanupActiveHardwareLocked() {
        timerJob?.cancel()
        timerJob = null
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        cleanupProjectionOnly()
        if (usedAgoraAudio) {
            VoiceCallManager.stopInternalMixedAudioFile()
        }
    }

    private fun cleanupProjectionOnly() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        val cb = projectionCallback
        if (cb != null) {
            runCatching { mediaProjection?.unregisterCallback(cb) }
        }
        projectionCallback = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    private fun resolveFullDisplayMetrics(context: Context): Triple<Int, Int, Int> {
        val dm = context.resources.displayMetrics
        var width = dm.widthPixels
        var height = dm.heightPixels
        var dpi = dm.densityDpi.coerceAtLeast(160)
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = wm.currentWindowMetrics.bounds
                if (bounds.width() > 0 && bounds.height() > 0) {
                    width = bounds.width()
                    height = bounds.height()
                }
            } else {
                val metrics = DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(metrics)
                if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
                    width = metrics.widthPixels
                    height = metrics.heightPixels
                    dpi = metrics.densityDpi.coerceAtLeast(160)
                }
            }
        }
        return Triple(width.coerceAtLeast(360), height.coerceAtLeast(360), dpi)
    }

    /**
     * Combines the recorded H.264 MP4 video track with Agora's mixed AAC audio track.
     * Returns `true` only if both tracks muxed cleanly.
     */
    private fun muxVideoAndAudio(videoFile: File, audioFile: File, outFile: File): Boolean {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            val vTrackIdx = findTrackByMimePrefix(videoExtractor, "video/")
            if (vTrackIdx < 0) return false
            videoExtractor.selectTrack(vTrackIdx)
            val vFormat = videoExtractor.getTrackFormat(vTrackIdx)

            audioExtractor.setDataSource(audioFile.absolutePath)
            val aTrackIdx = findTrackByMimePrefix(audioExtractor, "audio/")
            if (aTrackIdx < 0) return false
            audioExtractor.selectTrack(aTrackIdx)
            val aFormat = audioExtractor.getTrackFormat(aTrackIdx)

            if (outFile.exists()) outFile.delete()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoTrack = muxer.addTrack(vFormat)
            val outAudioTrack = muxer.addTrack(aFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = android.media.MediaCodec.BufferInfo()

            // Copy video frames
            while (true) {
                buffer.clear()
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = videoExtractor.sampleTime.coerceAtLeast(0L)
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(outVideoTrack, buffer, info)
                videoExtractor.advance()
            }

            // Copy mixed call audio samples
            var lastAudioPts = -1L
            while (true) {
                buffer.clear()
                val sampleSize = audioExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val pts = audioExtractor.sampleTime.coerceAtLeast(0L)
                if (pts <= lastAudioPts) {
                    audioExtractor.advance()
                    continue
                }
                lastAudioPts = pts
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = pts
                info.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(outAudioTrack, buffer, info)
                audioExtractor.advance()
            }

            muxer.stop()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Audio+video mux failed, keeping video track: ${e.message}")
            runCatching { if (outFile.exists()) outFile.delete() }
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun findTrackByMimePrefix(extractor: MediaExtractor, prefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(prefix)) return i
        }
        return -1
    }

    private fun exportMp4ToGallery(context: Context, sourceFile: File, displayName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return exportMp4ToMediaStoreQ(context, sourceFile, displayName)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun exportMp4ToMediaStoreQ(context: Context, sourceFile: File, displayName: String): Boolean {
        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Morgan")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Could not open MediaStore video stream")
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }.onFailure { err ->
            Log.w(TAG, "MediaStore video export failed", err)
        }.getOrDefault(false)
    }

    private fun ensureOutputDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "video_recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }
}
