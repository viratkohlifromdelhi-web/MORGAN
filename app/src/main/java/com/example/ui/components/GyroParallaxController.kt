package com.example.ui.components

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Ambient signal indicating whether one of Morgan's 4 main root tabs (Home, World, Groups, Profile)
 * is currently visible without a covering conversation, preview, game, or full-screen overlay.
 */
val LocalGyroTabHostActive = staticCompositionLocalOf { true }

/**
 * Lifecycle-safe, battery-aware 2.5D gyroscopic parallax engine for the shared 4-tab headers.
 *
 * Sensor priority fallback:
 * 1. [Sensor.TYPE_GAME_ROTATION_VECTOR] (drift-free, immune to magnetic interference)
 * 2. [Sensor.TYPE_ROTATION_VECTOR]
 * 3. [Sensor.TYPE_GRAVITY]
 * 4. [Sensor.TYPE_ACCELEROMETER]
 *
 * Output [tiltState] (`-1f..1f` normalized X/Y) is exposed as a Compose [State] intended to be
 * read ONLY inside `Modifier.graphicsLayer { ... }` so 50-60Hz updates never trigger recomposition.
 */
object GyroParallaxController : SensorEventListener {

    private const val PREFS_NAME = "morgan_header_prefs"
    private const val KEY_MOTION_ENABLED = "gyro_motion_wallpaper_enabled"

    // ±22 degrees mapped cleanly to -1f..1f
    private val MAX_TILT_RAD = Math.toRadians(22.0).toFloat()
    // Drift baseline gently toward user's natural holding posture over ~4-5 seconds
    private const val BASELINE_DRIFT_ALPHA = 0.008f
    // Exponential low-pass smoothing to remove micro-jitter
    private const val LOW_PASS_ALPHA = 0.14f

    private enum class SensorKind {
        GAME_ROTATION_VECTOR,
        ROTATION_VECTOR,
        GRAVITY,
        ACCELEROMETER
    }

    private val prefsLock = Any()

    @Volatile
    private var initializedPrefs = false

    private val _isEnabled = MutableStateFlow(true)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _tiltState = mutableStateOf(Offset.Zero)
    val tiltState: State<Offset> = _tiltState

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var appContext: Context? = null
    private var sensorManager: SensorManager? = null
    private var powerManager: PowerManager? = null
    private var registeredSensor: Sensor? = null
    private var registeredKind: SensorKind? = null

    private val activeConsumerTokens = mutableSetOf<Any>()
    private val mountedHostTokens = mutableSetOf<Any>()

    private var isResumed = false
    private var isBatterySaverActive = false
    private var isReducedMotion = false
    private var powerSaveReceiverRegistered = false

    private val rotationMatrix = FloatArray(9)
    private val quatValues = FloatArray(4)

    private var hasBaseline = false
    private var baselineRollRad = 0f
    private var baselinePitchRad = 0f
    private var smoothedX = 0f
    private var smoothedY = 0f
    private var settleAnimator: ValueAnimator? = null

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                refreshBatterySaverState()
                evaluateRegistration()
            }
        }
    }

    fun ensureInitialized(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        if (!initializedPrefs) {
            synchronized(prefsLock) {
                if (!initializedPrefs) {
                    val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _isEnabled.value = sp.getBoolean(KEY_MOTION_ENABLED, true)
                    initializedPrefs = true
                }
            }
        }
        if (sensorManager == null) {
            sensorManager = appCtx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }
        if (powerManager == null) {
            powerManager = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        }
        refreshBatterySaverState()
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit().putBoolean(KEY_MOTION_ENABLED, enabled).apply()
        _isEnabled.value = enabled
        mainScope.launch {
            evaluateRegistration()
        }
    }

    internal fun onHostMount(context: Context, hostToken: Any) {
        ensureInitialized(context)
        val wasEmpty = mountedHostTokens.isEmpty()
        mountedHostTokens.add(hostToken)
        if (wasEmpty) {
            registerPowerSaveReceiverIfNeeded()
        }
    }

    internal fun onHostUnmount(hostToken: Any) {
        mountedHostTokens.remove(hostToken)
        activeConsumerTokens.remove(hostToken)
        if (mountedHostTokens.isEmpty()) {
            unregisterPowerSaveReceiverIfNeeded()
        }
        evaluateRegistration()
    }

    internal fun setHostResumed(resumed: Boolean) {
        if (isResumed == resumed) return
        isResumed = resumed
        if (resumed) {
            refreshBatterySaverState()
        }
        evaluateRegistration()
    }

    internal fun setReducedMotion(reduced: Boolean) {
        if (isReducedMotion == reduced) return
        isReducedMotion = reduced
        evaluateRegistration()
    }

    internal fun setConsumerActive(context: Context, token: Any, active: Boolean) {
        ensureInitialized(context)
        if (active) {
            activeConsumerTokens.add(token)
        } else {
            activeConsumerTokens.remove(token)
        }
        evaluateRegistration()
    }

    private fun refreshBatterySaverState() {
        isBatterySaverActive = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
    }

    private fun shouldRunSensor(): Boolean {
        return isResumed &&
            _isEnabled.value &&
            !isBatterySaverActive &&
            !isReducedMotion &&
            activeConsumerTokens.isNotEmpty()
    }

    private fun evaluateRegistration() {
        if (shouldRunSensor()) {
            registerBestSensorIfNeeded()
        } else {
            val wasRegistered = registeredSensor != null
            unregisterSensor()
            if (wasRegistered || smoothedX != 0f || smoothedY != 0f || _tiltState.value != Offset.Zero) {
                smoothSettleToZero(immediate = !isResumed)
            }
        }
    }

    private fun selectBestSensor(manager: SensorManager): Pair<Sensor, SensorKind>? {
        manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)?.let {
            return it to SensorKind.GAME_ROTATION_VECTOR
        }
        manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let {
            return it to SensorKind.ROTATION_VECTOR
        }
        manager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
            return it to SensorKind.GRAVITY
        }
        manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            return it to SensorKind.ACCELEROMETER
        }
        return null
    }

    private fun registerBestSensorIfNeeded() {
        if (registeredSensor != null) return
        val manager = sensorManager ?: return
        val chosen = selectBestSensor(manager) ?: return
        cancelSettleAnimator()
        hasBaseline = false

        val ok = runCatching {
            manager.registerListener(this, chosen.first, SensorManager.SENSOR_DELAY_GAME)
        }.getOrDefault(false)

        if (ok) {
            registeredSensor = chosen.first
            registeredKind = chosen.second
        } else {
            registeredSensor = null
            registeredKind = null
        }
    }

    private fun unregisterSensor() {
        if (registeredSensor != null) {
            runCatching { sensorManager?.unregisterListener(this) }
            registeredSensor = null
            registeredKind = null
        }
        hasBaseline = false
    }

    private fun cancelSettleAnimator() {
        val current = settleAnimator ?: return
        settleAnimator = null
        runCatching { current.cancel() }
    }

    private fun smoothSettleToZero(immediate: Boolean) {
        cancelSettleAnimator()
        val animatorsEnabled = runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(false)
        if (immediate || !animatorsEnabled) {
            smoothedX = 0f
            smoothedY = 0f
            _tiltState.value = Offset.Zero
            return
        }
        val startX = smoothedX
        val startY = smoothedY
        if (startX == 0f && startY == 0f) {
            _tiltState.value = Offset.Zero
            return
        }
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320L
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener { va ->
                val f = (va.animatedValue as? Float) ?: 1f
                val nx = startX * (1f - f)
                val ny = startY * (1f - f)
                smoothedX = nx
                smoothedY = ny
                _tiltState.value = Offset(nx, ny)
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (settleAnimator === animation) {
                        settleAnimator = null
                    }
                    if (!cancelled) {
                        smoothedX = 0f
                        smoothedY = 0f
                        _tiltState.value = Offset.Zero
                    }
                }
            })
        }
        settleAnimator = animator
        mainScope.launch {
            if (settleAnimator === animator) {
                runCatching { animator.start() }.onFailure {
                    if (settleAnimator === animator) {
                        settleAnimator = null
                    }
                    smoothedX = 0f
                    smoothedY = 0f
                    _tiltState.value = Offset.Zero
                }
            }
        }
    }

    private fun registerPowerSaveReceiverIfNeeded() {
        if (powerSaveReceiverRegistered) return
        val ctx = appContext ?: return
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.registerReceiver(
                    ctx,
                    powerSaveReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
            } else {
                @Suppress("DEPRECATION")
                ctx.registerReceiver(powerSaveReceiver, filter)
            }
            powerSaveReceiverRegistered = true
        }
    }

    private fun unregisterPowerSaveReceiverIfNeeded() {
        if (!powerSaveReceiverRegistered) return
        val ctx = appContext ?: return
        runCatching { ctx.unregisterReceiver(powerSaveReceiver) }
        powerSaveReceiverRegistered = false
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || registeredSensor == null || !shouldRunSensor()) return
        val kind = registeredKind ?: return

        var gx = 0f
        var gy = 0f
        var gz = 1f

        when (kind) {
            SensorKind.GAME_ROTATION_VECTOR,
            SensorKind.ROTATION_VECTOR -> {
                val values = event.values
                if (values.size < 3) return
                val inputVector = if (values.size <= 4) {
                    values
                } else {
                    values.copyInto(quatValues, destinationOffset = 0, startIndex = 0, endIndex = 4)
                    quatValues
                }
                val parsed = runCatching {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, inputVector)
                }.isSuccess
                if (!parsed) return
                // 3rd row of rotationMatrix is World-Z (up) expressed in Device coordinates
                gx = rotationMatrix[6]
                gy = rotationMatrix[7]
                gz = rotationMatrix[8]
            }

            SensorKind.GRAVITY,
            SensorKind.ACCELEROMETER -> {
                if (event.values.size < 3) return
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val mag = sqrt(ax * ax + ay * ay + az * az)
                if (mag < 1.0f) return
                gx = ax / mag
                gy = ay / mag
                gz = az / mag
            }
        }

        val (sx, sy) = remapToScreenRotation(gx, gy)
        val rollRad = atan2(sx.toDouble(), hypot(sy.toDouble(), gz.toDouble())).toFloat()
        val pitchRad = atan2(sy.toDouble(), gz.toDouble()).toFloat()

        if (!hasBaseline) {
            baselineRollRad = rollRad
            baselinePitchRad = pitchRad
            hasBaseline = true
            return
        }

        val deltaRoll = normalizeAngleDelta(rollRad - baselineRollRad)
        val deltaPitch = normalizeAngleDelta(pitchRad - baselinePitchRad)

        // Gently adapt neutral holding posture over ~4-5 seconds
        baselineRollRad = normalizeAngle(baselineRollRad + deltaRoll * BASELINE_DRIFT_ALPHA)
        baselinePitchRad = normalizeAngle(baselinePitchRad + deltaPitch * BASELINE_DRIFT_ALPHA)

        val rawTargetX = (-deltaRoll / MAX_TILT_RAD).coerceIn(-1f, 1f)
        val rawTargetY = (deltaPitch / MAX_TILT_RAD).coerceIn(-1f, 1f)

        smoothedX += (rawTargetX - smoothedX) * LOW_PASS_ALPHA
        smoothedY += (rawTargetY - smoothedY) * LOW_PASS_ALPHA

        _tiltState.value = Offset(
            x = smoothedX.coerceIn(-1f, 1f),
            y = smoothedY.coerceIn(-1f, 1f)
        )
    }

    private fun remapToScreenRotation(gx: Float, gy: Float): Pair<Float, Float> {
        val rot = currentDisplayRotation()
        return when (rot) {
            Surface.ROTATION_90 -> (-gy) to gx
            Surface.ROTATION_180 -> (-gx) to (-gy)
            Surface.ROTATION_270 -> gy to (-gx)
            else -> gx to gy
        }
    }

    private fun currentDisplayRotation(): Int {
        val ctx = appContext ?: return Surface.ROTATION_0
        return runCatching {
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                ?: @Suppress("DEPRECATION") (ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.rotation
        }.getOrNull() ?: Surface.ROTATION_0
    }

    private fun normalizeAngleDelta(delta: Float): Float {
        var d = delta
        val twoPi = (2.0 * PI).toFloat()
        val pi = PI.toFloat()
        while (d > pi) d -= twoPi
        while (d < -pi) d += twoPi
        return d
    }

    private fun normalizeAngle(angle: Float): Float = normalizeAngleDelta(angle)
}

/**
 * Binds [GyroParallaxController] to [LocalLifecycleOwner] (`ON_RESUME` -> register, `ON_PAUSE` ->
 * immediate `unregisterListener`), [LocalReducedMotion], and an active consumer token, returning the
 * shared [State]<[Offset]> without reading its value during composition.
 */
@Composable
fun rememberGyroParallaxTiltState(
    isActive: Boolean
): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = LocalReducedMotion.current
    val token = remember { Any() }

    // Subscribe to enabled flag purely to ensure initialization; evaluation runs via controller.
    val enabled by GyroParallaxController.isEnabled.collectAsStateWithLifecycle()

    DisposableEffect(context, lifecycleOwner, token) {
        GyroParallaxController.onHostMount(context, token)
        GyroParallaxController.setHostResumed(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        )
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> GyroParallaxController.setHostResumed(true)
                Lifecycle.Event.ON_PAUSE -> GyroParallaxController.setHostResumed(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            GyroParallaxController.onHostUnmount(token)
        }
    }

    DisposableEffect(reducedMotion) {
        GyroParallaxController.setReducedMotion(reducedMotion)
        onDispose { }
    }

    DisposableEffect(context, token, isActive, enabled, reducedMotion) {
        GyroParallaxController.setConsumerActive(context, token, isActive && enabled && !reducedMotion)
        onDispose {
            GyroParallaxController.setConsumerActive(context, token, false)
        }
    }

    return GyroParallaxController.tiltState
}
