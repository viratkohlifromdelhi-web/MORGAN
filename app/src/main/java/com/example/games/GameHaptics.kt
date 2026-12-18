package com.example.games

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import com.example.data.FeedbackManager

/**
 * Instant, crisp hardware haptic triggers for Morgan's board games.
 *
 * Uses [View.performHapticFeedback] (`CLOCK_TICK`, `KEYBOARD_TAP`, `VIRTUAL_KEY`, `CONFIRM`)
 * and API 29+ predefined hardware primitives ([VibrationEffect.createPredefined]) via cached
 * [Vibrator] / [VibratorManager] — avoiding slow 50ms+ legacy buzzes and per-click allocations.
 */
object GameHaptics {
    @Volatile
    private var cachedVibrator: Vibrator? = null

    @Volatile
    private var vibratorResolved = false

    @Volatile
    private var cachedHasVibrator = false

    private val effectTick by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        } else {
            null
        }
    }

    private val effectClick by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        } else {
            null
        }
    }

    private val effectHeavyClick by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        } else {
            null
        }
    }

    private val effectDoubleClick by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
        } else {
            null
        }
    }

    fun warmUp(context: Context) {
        if (vibratorResolved) return
        val app = context.applicationContext
        FeedbackManager.initHapticsOnly(app)
        val vib = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
        cachedVibrator = vib
        cachedHasVibrator = runCatching { vib?.hasVibrator() == true }.getOrDefault(false)
        vibratorResolved = true
    }

    fun onDiceTap(view: View? = null) {
        trigger(
            view = view,
            viewConstant = HapticFeedbackConstants.KEYBOARD_TAP,
            predefined = effectClick
        )
    }

    fun onDiceLand(view: View? = null, isSpecial: Boolean = false) {
        val confirmConstant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        trigger(
            view = view,
            viewConstant = if (isSpecial) confirmConstant else HapticFeedbackConstants.VIRTUAL_KEY,
            predefined = if (isSpecial) effectDoubleClick else effectHeavyClick
        )
    }

    fun onTileHop(view: View? = null) {
        trigger(
            view = view,
            viewConstant = HapticFeedbackConstants.CLOCK_TICK,
            predefined = effectTick
        )
    }

    fun onMajorEvent(view: View? = null) {
        val confirmConstant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        trigger(
            view = view,
            viewConstant = confirmConstant,
            predefined = effectDoubleClick
        )
    }

    fun onLineOrMove(view: View? = null) {
        trigger(
            view = view,
            viewConstant = HapticFeedbackConstants.KEYBOARD_TAP,
            predefined = effectClick
        )
    }

    private fun trigger(
        view: View?,
        viewConstant: Int,
        predefined: VibrationEffect?
    ) {
        if (!FeedbackManager.hapticsEnabled.value) return
        if (!vibratorResolved && view != null) {
            warmUp(view.context)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cachedHasVibrator && predefined != null) {
            val vib = cachedVibrator
            if (vib != null) {
                val ok = runCatching {
                    vib.vibrate(predefined)
                    true
                }.getOrDefault(false)
                if (ok) return
            }
        }
        view?.let { v ->
            runCatching { v.performHapticFeedback(viewConstant) }
        }
    }
}
