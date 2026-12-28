package com.example.video

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import android.util.Rational
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.data.CameraHardwareArbiter
import com.example.data.MorganMicAudit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class VideoNoteCaptureResult(
    val clientTempId: String,
    val videoFile: File,
    val posterFile: File?,
    val durationMs: Long,
    val facing: VideoNoteFacing
)

/**
 * Single-owner CameraX 1.5.0 circular Video Note recorder tailored for 4G and Redmi 10 / MIUI.
 *
 * - Always renders through `PreviewView.ImplementationMode.COMPATIBLE` (`TextureView`) so
 *   circular clipping works cleanly across all devices without SurfaceView z-ordering bugs.
 * - Acquires exclusive hardware ownership via [CameraHardwareArbiter] and guarantees full
 *   `cameraProvider.unbindAll()` + `releaseVideoNote()` teardown inside `finally` / cancel / stop.
 * - Writes MP4 straight to `cacheDir/video_notes/<clientTempId>.mp4` with a lightweight
 *   `320×320` JPEG poster extracted around `200ms` for instant timeline painting.
 */
class VideoNoteRecorderController(
    private val context: Context
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VideoNoteSessionState())
    val state: StateFlow<VideoNoteSessionState> = _state.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var previewUseCase: Preview? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var activePreviewView: PreviewView? = null
    private var activeLifecycleOwner: LifecycleOwner? = null

    private var currentVideoFile: File? = null
    private var currentClientTempId: String = ""
    private var lastElapsedMs: Long = 0L
    private var accumulatedRecordedMs: Long = 0L
    private var segmentStartRealtimeMs: Long = 0L
    private var lastAttachedPreviewView: PreviewView? = null
    private var previewSurfaceAttached = false
    private var isFinalized = false
    private var isStartInFlight = false
    private var pendingReleaseWhileStarting = false
    private var recordingDeferred: CompletableDeferred<VideoNoteCaptureResult?>? = null
    private var timerJob: Job? = null
    private var onAutoSentCallback: ((VideoNoteCaptureResult) -> Unit)? = null

    fun clearError() {
        _errorMessage.value = null
    }

    fun hasSufficientStorage(): Boolean = runCatching {
        val cacheDir = ensureOutputDir()
        val stat = StatFs(cacheDir.absolutePath)
        stat.availableBytes >= VideoNoteConstants.MIN_FREE_STORAGE_BYTES
    }.getOrDefault(true)

    fun attachPreview(previewView: PreviewView) {
        if (lastAttachedPreviewView === previewView && previewSurfaceAttached && previewUseCase != null) {
            return
        }
        activePreviewView = previewView
        lastAttachedPreviewView = previewView
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
        previewUseCase?.let { useCase ->
            useCase.setSurfaceProvider(previewView.surfaceProvider)
            previewSurfaceAttached = true
        }
    }

    suspend fun startSession(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView?,
        initialFacing: VideoNoteFacing = VideoNoteFacing.FRONT,
        onAutoSent: (VideoNoteCaptureResult) -> Unit
    ): Boolean {
        if (_state.value.isActive) return true
        if (!hasSufficientStorage()) {
            _errorMessage.value = "Need at least 100 MB free storage to record a video note."
            return false
        }

        val acquired = CameraHardwareArbiter.acquireForVideoNote()
        if (acquired != com.example.data.CaptureOwner.VIDEO_NOTE) {
            _errorMessage.value = "Camera is busy right now. Please try again."
            return false
        }

        onAutoSentCallback = onAutoSent
        activeLifecycleOwner = lifecycleOwner
        if (previewView != null) {
            activePreviewView = previewView
            previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        val tempId = "vn_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        currentClientTempId = tempId
        currentVideoFile = File(ensureOutputDir(), "$tempId.mp4")
        lastElapsedMs = 0L
        accumulatedRecordedMs = 0L
        segmentStartRealtimeMs = 0L
        previewSurfaceAttached = false
        isFinalized = false
        isStartInFlight = true
        pendingReleaseWhileStarting = false
        recordingDeferred = CompletableDeferred()
        _state.value = VideoNoteStateMachine.startRecording(tempId, initialFacing)

        return try {
            val provider = obtainCameraProvider()
            cameraProvider = provider
            if (pendingReleaseWhileStarting) {
                releaseAll(deleteFile = true)
                return false
            }
            bindUseCases(provider, lifecycleOwner, initialFacing)
            if (pendingReleaseWhileStarting) {
                releaseAll(deleteFile = true)
                return false
            }
            startRecordingInternal()
            isStartInFlight = false
            true
        } catch (ce: CancellationException) {
            isStartInFlight = false
            releaseAll(deleteFile = true)
            throw ce
        } catch (e: Exception) {
            isStartInFlight = false
            Log.e(TAG, "Failed to start video note recorder", e)
            _errorMessage.value = e.message?.takeIf { it.isNotBlank() } ?: "Could not open camera."
            releaseAll(deleteFile = true)
            false
        }
    }

    fun onDrag(deltaXdp: Float, deltaYdp: Float) {
        _state.value = VideoNoteStateMachine.onDrag(_state.value, deltaXdp, deltaYdp)
    }

    suspend fun onRelease(): VideoNoteCaptureResult? {
        if (isStartInFlight && activeRecording == null) {
            pendingReleaseWhileStarting = true
            _state.value = VideoNoteStateMachine.onCancel(_state.value)
            return null
        }
        val next = VideoNoteStateMachine.onRelease(_state.value)
        _state.value = next
        return when (next.phase) {
            VideoNotePhase.LOCKED -> null
            VideoNotePhase.CANCELLED, VideoNotePhase.DISCARDED -> {
                stopAndDiscard()
                null
            }
            VideoNotePhase.SENT -> stopAndFinalize()
            else -> null
        }
    }

    fun pauseRecording() {
        val current = _state.value
        val next = VideoNoteStateMachine.onPause(current)
        if (next.phase == VideoNotePhase.PAUSED) {
            if (segmentStartRealtimeMs > 0L) {
                accumulatedRecordedMs += (SystemClock.elapsedRealtime() - segmentStartRealtimeMs).coerceAtLeast(0L)
                segmentStartRealtimeMs = 0L
            }
            _state.value = next.copy(elapsedMs = maxOf(lastElapsedMs, accumulatedRecordedMs))
            runCatching { activeRecording?.pause() }
        }
    }

    fun resumeRecording() {
        val current = _state.value
        val next = VideoNoteStateMachine.onResume(current)
        if (next.phase == VideoNotePhase.LOCKED) {
            segmentStartRealtimeMs = SystemClock.elapsedRealtime()
            _state.value = next
            runCatching { activeRecording?.resume() }
        }
    }

    fun toggleTorch() {
        val next = VideoNoteStateMachine.onToggleTorch(_state.value)
        _state.value = next
        runCatching {
            camera?.cameraControl?.enableTorch(next.torchEnabled)
        }
    }

    fun flipCamera() {
        val current = _state.value
        if (!current.isActive) return
        val next = VideoNoteStateMachine.onFlipCamera(current)
        _state.value = next
        val provider = cameraProvider ?: return
        val owner = activeLifecycleOwner ?: return
        scope.launch {
            runCatching {
                val isPausedNow = current.phase == VideoNotePhase.PAUSED
                // CameraX Recording cannot re-target a new camera selector mid-stream on all devices;
                // use persistent/safe rebind and keep torch reset cleanly.
                activeRecording?.pause()
                bindUseCases(provider, owner, next.facing)
                if (!isPausedNow) {
                    activeRecording?.resume()
                }
            }.onFailure { err ->
                Log.w(TAG, "flipCamera warning: ${err.message}")
            }
        }
    }

    suspend fun cancelAndCleanup() {
        _state.value = VideoNoteStateMachine.onCancel(_state.value)
        stopAndDiscard()
    }

    suspend fun sendNow(): VideoNoteCaptureResult? {
        val next = VideoNoteStateMachine.onSend(_state.value)
        _state.value = next
        return if (next.phase == VideoNotePhase.SENT) {
            stopAndFinalize()
        } else {
            stopAndDiscard()
            null
        }
    }

    fun forceStopOnLifecycleExit() {
        if (!_state.value.isActive && activeRecording == null && cameraProvider == null) return
        scope.launch {
            cancelAndCleanup()
        }
    }

    private suspend fun obtainCameraProvider(): ProcessCameraProvider =
        withContext(Dispatchers.Main.immediate) {
            val deferred = CompletableDeferred<ProcessCameraProvider>()
            val future = ProcessCameraProvider.getInstance(appContext)
            future.addListener(
                {
                    runCatching { future.get() }
                        .onSuccess { deferred.complete(it) }
                        .onFailure { deferred.completeExceptionally(it) }
                },
                ContextCompat.getMainExecutor(appContext)
            )
            deferred.await()
        }

    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        facing: VideoNoteFacing
    ) {
        val selector = when {
            facing == VideoNoteFacing.FRONT && provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                CameraSelector.DEFAULT_FRONT_CAMERA
            provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                CameraSelector.DEFAULT_BACK_CAMERA
            else -> CameraSelector.DEFAULT_FRONT_CAMERA
        }

        val preview = Preview.Builder().build().also { useCase ->
            activePreviewView?.let { pv ->
                useCase.setSurfaceProvider(pv.surfaceProvider)
                lastAttachedPreviewView = pv
                previewSurfaceAttached = true
            } ?: run {
                previewSurfaceAttached = false
            }
        }
        val capture = videoCapture ?: run {
            val qualitySelector = QualitySelector.from(
                Quality.SD,
                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
            )
            val recorder = Recorder.Builder()
                .setQualitySelector(qualitySelector)
                .build()
            VideoCapture.withOutput(recorder)
        }

        previewUseCase = preview
        videoCapture = capture

        provider.unbindAll()
        val viewPort = activePreviewView?.let { pv ->
            ViewPort.Builder(Rational(1, 1), pv.display?.rotation ?: android.view.Surface.ROTATION_0)
                .setScaleType(ViewPort.FILL_CENTER)
                .build()
        }
        val boundCamera = if (viewPort != null) {
            runCatching {
                val group = UseCaseGroup.Builder()
                    .addUseCase(preview)
                    .addUseCase(capture)
                    .setViewPort(viewPort)
                    .build()
                provider.bindToLifecycle(lifecycleOwner, selector, group)
            }.getOrElse {
                provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
            }
        } else {
            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
        }
        camera = boundCamera
        val hasFlash = boundCamera.cameraInfo.hasFlashUnit()
        _state.value = _state.value.copy(hasTorchAvailable = hasFlash && facing == VideoNoteFacing.BACK)
    }

    @SuppressLint("MissingPermission")
    @androidx.annotation.OptIn(androidx.camera.video.ExperimentalPersistentRecording::class)
    private fun startRecordingInternal() {
        val capture = videoCapture ?: error("VideoCapture not initialized")
        val targetFile = currentVideoFile ?: error("Video file not initialized")
        val outputOptions = FileOutputOptions.Builder(targetFile).build()
        val executor = ContextCompat.getMainExecutor(appContext)
        val pending = capture.output
            .prepareRecording(appContext, outputOptions)
            .let { prepared ->
                runCatching { prepared.asPersistentRecording() }.getOrDefault(prepared)
            }
            .withAudioEnabled()

        activeRecording = pending.start(executor) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    segmentStartRealtimeMs = SystemClock.elapsedRealtime()
                    startTimerLoop()
                }
                is VideoRecordEvent.Status -> {
                    val durMs = (event.recordingStats.recordedDurationNanos / 1_000_000L).coerceAtLeast(0L)
                    if (durMs > lastElapsedMs) lastElapsedMs = durMs
                    val next = VideoNoteStateMachine.onTick(_state.value, maxOf(lastElapsedMs, durMs))
                    _state.value = next
                    if (next.phase == VideoNotePhase.SENT) {
                        scope.launch {
                            val result = stopAndFinalize()
                            if (result != null) {
                                onAutoSentCallback?.invoke(result)
                            }
                        }
                    }
                }
                is VideoRecordEvent.Finalize -> {
                    timerJob?.cancel()
                    val file = currentVideoFile
                    val durationMs = maxOf(
                        lastElapsedMs,
                        (event.recordingStats.recordedDurationNanos / 1_000_000L).coerceAtLeast(0L)
                    )
                    val shouldKeep = !event.hasError() &&
                        _state.value.phase == VideoNotePhase.SENT &&
                        file != null &&
                        file.exists() &&
                        file.length() > 0L &&
                        durationMs >= VideoNoteConstants.MIN_DURATION_MS

                    if (shouldKeep && file != null) {
                        scope.launch {
                            val poster = extractPosterThumbnail(file, currentClientTempId)
                            val result = VideoNoteCaptureResult(
                                clientTempId = currentClientTempId,
                                videoFile = file,
                                posterFile = poster,
                                durationMs = durationMs,
                                facing = _state.value.facing
                            )
                            recordingDeferred?.complete(result)
                            releaseAll(deleteFile = false)
                        }
                    } else {
                        if (event.hasError()) {
                            Log.w(TAG, "VideoNote finalize error=${event.error}: ${event.cause?.message}")
                        }
                        recordingDeferred?.complete(null)
                        scope.launch {
                            releaseAll(deleteFile = true)
                        }
                    }
                }
            }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _state.value.isActive) {
                delay(60L)
                if (_state.value.phase == VideoNotePhase.RECORDING || _state.value.phase == VideoNotePhase.LOCKED) {
                    val wallElapsed = if (segmentStartRealtimeMs > 0L) {
                        accumulatedRecordedMs + (SystemClock.elapsedRealtime() - segmentStartRealtimeMs).coerceAtLeast(0L)
                    } else {
                        accumulatedRecordedMs
                    }
                    val displayElapsed = maxOf(lastElapsedMs, wallElapsed)
                    val next = VideoNoteStateMachine.onTick(_state.value, displayElapsed)
                    _state.value = next
                }
            }
        }
    }

    private suspend fun stopAndFinalize(): VideoNoteCaptureResult? {
        if (isFinalized) return withTimeoutOrNull(4_000L) { recordingDeferred?.await() }
        isFinalized = true
        val deferred = recordingDeferred
        val recording = activeRecording
        if (recording == null) {
            releaseAll(deleteFile = true)
            return null
        }
        runCatching { recording.stop() }
        val result = withTimeoutOrNull(4_000L) { deferred?.await() }
        if (result == null && activeRecording != null) {
            releaseAll(deleteFile = true)
        }
        return result
    }

    private suspend fun stopAndDiscard() {
        if (isFinalized) return
        isFinalized = true
        val recording = activeRecording
        if (recording != null) {
            runCatching { recording.stop() }
            withTimeoutOrNull(3_000L) { recordingDeferred?.await() }
        }
        releaseAll(deleteFile = true)
    }

    private suspend fun releaseAll(deleteFile: Boolean) {
        timerJob?.cancel()
        timerJob = null
        activeRecording = null
        segmentStartRealtimeMs = 0L
        accumulatedRecordedMs = 0L
        isStartInFlight = false
        pendingReleaseWhileStarting = false
        previewSurfaceAttached = false
        lastAttachedPreviewView = null
        camera?.cameraControl?.let { ctrl -> runCatching { ctrl.enableTorch(false) } }
        camera = null
        previewUseCase = null
        videoCapture = null
        runCatching { cameraProvider?.unbindAll() }
        cameraProvider = null
        activeLifecycleOwner = null
        activePreviewView = null
        onAutoSentCallback = null

        if (deleteFile) {
            runCatching { currentVideoFile?.delete() }
        }
        currentVideoFile = null
        _state.value = VideoNoteSessionState()
        CameraHardwareArbiter.releaseVideoNote()
        MorganMicAudit.scheduleCheck(appContext, "video_note_released")
    }

    private suspend fun extractPosterThumbnail(videoFile: File, clientTempId: String): File? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(videoFile.absolutePath)
                val frame = retriever.getFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)
                    ?: return@withContext null
                val size = minOf(frame.width, frame.height).coerceAtLeast(1)
                val left = (frame.width - size) / 2
                val top = (frame.height - size) / 2
                val cropped = Bitmap.createBitmap(frame, left, top, size, size)
                val scaled = Bitmap.createScaledBitmap(
                    cropped,
                    VideoNoteConstants.POSTER_SIZE_PX,
                    VideoNoteConstants.POSTER_SIZE_PX,
                    true
                )
                val posterFile = File(ensureOutputDir(), "${clientTempId}_poster.jpg")
                FileOutputStream(posterFile).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, VideoNoteConstants.POSTER_QUALITY, out)
                }
                if (cropped !== frame) cropped.recycle()
                if (scaled !== cropped && scaled !== frame) scaled.recycle()
                frame.recycle()
                posterFile.takeIf { it.exists() && it.length() > 0L }
            } catch (e: Exception) {
                Log.w(TAG, "Poster thumbnail extraction failed: ${e.message}")
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    private fun ensureOutputDir(): File {
        val dir = File(appContext.cacheDir, "video_notes")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    companion object {
        private const val TAG = "VideoNoteRecorder"
    }
}
