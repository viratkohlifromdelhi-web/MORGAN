package com.example.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEvent
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackOrigin
import com.example.data.feedback.FeedbackPreferencesState
import com.example.data.feedback.ReduceMotionPreference
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@Immutable
class MorganFeedbackController {
    fun dispatch(event: FeedbackEvent) {
        FeedbackManager.dispatch(event)
    }

    fun dispatchUi(
        kind: FeedbackEventKind,
        tag: String = "ui",
        conversationId: String? = null
    ) {
        FeedbackManager.dispatch(
            FeedbackEvent(
                id = "${tag}_${FeedbackManager.nextLocalId()}",
                kind = kind,
                origin = FeedbackOrigin.LOCAL,
                conversationId = conversationId
            )
        )
    }

    fun preview(kind: FeedbackEventKind) {
        FeedbackManager.preview(kind)
    }
}

val LocalMorganFeedback = staticCompositionLocalOf { MorganFeedbackController() }
val LocalReducedMotion = staticCompositionLocalOf { false }

fun isSystemAnimatorDisabled(context: Context): Boolean = runCatching {
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1.0f
    )
    scale <= 0f
}.getOrDefault(false)

fun resolveReducedMotion(
    systemAnimationsOff: Boolean,
    preference: ReduceMotionPreference
): Boolean = systemAnimationsOff || preference == ReduceMotionPreference.REDUCE

/**
 * Linearized sRGB relative luminance per WCAG 2.1 / Morgan Section 6.
 */
fun relativeLuminance(color: Color): Double {
    fun linearize(c: Float): Double {
        val v = c.toDouble().coerceIn(0.0, 1.0)
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    val r = linearize(color.red)
    val g = linearize(color.green)
    val b = linearize(color.blue)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

fun contrastRatio(a: Color, b: Color): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    val lighter = max(la, lb)
    val darker = min(la, lb)
    return (lighter + 0.05) / (darker + 0.05)
}

/**
 * Picks dark ink or light cream for any solid background fill based on higher contrast ratio.
 */
fun resolveContrastForeground(
    background: Color,
    darkInk: Color = Color(0xFF141210),
    lightCream: Color = Color(0xFFFAF8F4)
): Color {
    val darkContrast = contrastRatio(background, darkInk)
    val lightContrast = contrastRatio(background, lightCream)
    return if (darkContrast >= lightContrast) darkInk else lightCream
}

@Composable
fun ProvideMorganFeedback(
    preferencesState: FeedbackPreferencesState? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val prefsFlowState by FeedbackManager.preferencesState.collectAsStateWithLifecycle()
    val effectivePrefs = preferencesState ?: prefsFlowState
    var systemOff by remember(context) { mutableStateOf(isSystemAnimatorDisabled(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemOff = isSystemAnimatorDisabled(context)
            }
        }
        val settingUri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val registered = runCatching {
            context.contentResolver.registerContentObserver(settingUri, false, observer)
            true
        }.getOrDefault(false)
        onDispose {
            if (registered) runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }
    val reducedMotion = resolveReducedMotion(systemOff, effectivePrefs.reduceMotionOverride)
    val controller = remember { MorganFeedbackController() }

    CompositionLocalProvider(
        LocalMorganFeedback provides controller,
        LocalReducedMotion provides reducedMotion,
        content = content
    )
}
