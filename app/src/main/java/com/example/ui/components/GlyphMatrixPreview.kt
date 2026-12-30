package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

// Pre-allocated static shapes & ceramic colors (zero allocation per recomposition/frame)
private val GLYPH_STRIP_SHAPE = RoundedCornerShape(18.dp)
private val GLYPH_BADGE_SHAPE = RoundedCornerShape(6.dp)
private val GLYPH_ACTION_PILL_SHAPE = RoundedCornerShape(999.dp)
private val CERAMIC_TRAY_LIGHT = Color(0xFFEAEAE3)
private val CERAMIC_OBSIDIAN = Color(0xFF141416)

// -----------------------------------------------------------------------------
// Pre-allocated immutable 7×7 LED bitmasks (0 = unlit, 1 = ink, 2 = #D71921)
// ZERO Array<IntArray> allocation inside Canvas {}!
// -----------------------------------------------------------------------------

private val MASK_EMPTY: Array<IntArray> = Array(7) { IntArray(7) }

private val MASK_MESSAGE: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 1, 1, 1, 2, 0),
    intArrayOf(1, 0, 0, 0, 0, 2, 1),
    intArrayOf(1, 0, 1, 1, 1, 0, 1),
    intArrayOf(1, 0, 1, 1, 0, 0, 1),
    intArrayOf(1, 1, 0, 1, 1, 1, 0),
    intArrayOf(0, 1, 1, 0, 0, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 0, 0)
)

private val MASK_LOCKED_MESSAGE: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(1, 1, 1, 1, 1, 1, 1),
    intArrayOf(1, 1, 1, 2, 1, 1, 1),
    intArrayOf(1, 1, 1, 2, 1, 1, 1),
    intArrayOf(0, 1, 1, 1, 1, 1, 0)
)

private val MASK_LOCKED_CALL: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 2, 2, 2, 0, 0),
    intArrayOf(0, 2, 0, 0, 0, 2, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(1, 1, 1, 1, 1, 1, 1),
    intArrayOf(1, 1, 1, 2, 1, 1, 1),
    intArrayOf(1, 1, 0, 2, 0, 1, 1),
    intArrayOf(0, 1, 1, 1, 1, 1, 0)
)

private val MASK_CALL_EVENT: Array<IntArray> = arrayOf(
    intArrayOf(0, 2, 2, 0, 0, 0, 0),
    intArrayOf(0, 1, 1, 0, 0, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 0, 0),
    intArrayOf(0, 1, 1, 0, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 0, 0, 0),
    intArrayOf(0, 0, 0, 1, 1, 1, 2),
    intArrayOf(0, 0, 0, 0, 1, 2, 2)
)

private val MASK_APP_UPDATE: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 2, 0, 0, 0),
    intArrayOf(0, 0, 1, 2, 1, 0, 0),
    intArrayOf(0, 1, 0, 1, 0, 1, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 1, 1, 2, 1, 1, 1)
)

private val MASK_LUDO: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 0, 0, 0, 0, 0, 1),
    intArrayOf(1, 0, 1, 0, 1, 0, 1),
    intArrayOf(1, 0, 0, 2, 0, 0, 1),
    intArrayOf(1, 0, 1, 0, 1, 0, 1),
    intArrayOf(1, 0, 0, 0, 0, 0, 1),
    intArrayOf(0, 1, 1, 1, 1, 1, 0)
)

private val MASK_CHESS: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 1, 2, 1, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 1, 1, 2, 1, 1, 1)
)

private val MASK_DOTS: Array<IntArray> = arrayOf(
    intArrayOf(1, 0, 1, 0, 1, 0, 1),
    intArrayOf(0, 0, 0, 0, 0, 0, 0),
    intArrayOf(1, 0, 2, 2, 2, 0, 1),
    intArrayOf(0, 0, 2, 0, 2, 0, 0),
    intArrayOf(1, 0, 2, 2, 2, 0, 1),
    intArrayOf(0, 0, 0, 0, 0, 0, 0),
    intArrayOf(1, 0, 1, 0, 1, 0, 1)
)

private val MASK_SNAKES: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 1, 1, 1, 2, 0),
    intArrayOf(0, 0, 0, 0, 0, 1, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 1, 0, 0, 0, 0, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 0, 0, 0, 0, 1, 0),
    intArrayOf(0, 2, 1, 1, 1, 1, 0)
)

private val MASK_STRIKE: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 0, 2, 0, 1, 0),
    intArrayOf(1, 1, 2, 2, 2, 1, 1),
    intArrayOf(0, 1, 0, 2, 0, 1, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0)
)

private val MASK_TICTACTOE: Array<IntArray> = arrayOf(
    intArrayOf(2, 0, 2, 1, 0, 1, 0),
    intArrayOf(0, 2, 0, 1, 1, 0, 1),
    intArrayOf(2, 0, 2, 1, 0, 1, 0),
    intArrayOf(1, 1, 1, 1, 1, 1, 1),
    intArrayOf(0, 1, 0, 1, 2, 0, 2),
    intArrayOf(1, 0, 1, 1, 0, 2, 0),
    intArrayOf(0, 1, 0, 1, 2, 0, 2)
)

private val MASK_GREET_WAVE_A: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 1, 0, 1, 0, 2),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 1, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 1, 1, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 0, 0, 0)
)

private val MASK_GREET_WAVE_B: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 0, 1, 0, 0, 2),
    intArrayOf(1, 1, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 0, 1, 1, 0, 0)
)

private val MASK_GREET_EYES_OPEN: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 0, 0, 0, 2),
    intArrayOf(0, 1, 1, 0, 1, 1, 0),
    intArrayOf(0, 1, 1, 0, 1, 1, 0),
    intArrayOf(0, 0, 0, 0, 0, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 0, 0, 0, 0, 0)
)

private val MASK_GREET_EYES_BLINK: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 0, 0, 0, 2),
    intArrayOf(0, 0, 0, 0, 0, 0, 0),
    intArrayOf(0, 1, 1, 0, 1, 1, 0),
    intArrayOf(0, 0, 0, 0, 0, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 0, 0, 0, 0, 0, 0)
)

private val MASK_GREET_LOGO_M: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 0, 0, 0, 2),
    intArrayOf(1, 0, 0, 0, 0, 0, 1),
    intArrayOf(1, 1, 0, 0, 0, 1, 1),
    intArrayOf(1, 0, 1, 2, 1, 0, 1),
    intArrayOf(1, 0, 0, 1, 0, 0, 1),
    intArrayOf(1, 0, 0, 0, 0, 0, 1),
    intArrayOf(0, 0, 0, 0, 0, 0, 0)
)

private val MASK_QUICK_ACTIONS: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 0, 0, 0, 2, 0),
    intArrayOf(1, 1, 1, 0, 2, 0, 2),
    intArrayOf(0, 1, 0, 0, 0, 2, 0),
    intArrayOf(0, 0, 0, 0, 0, 0, 0),
    intArrayOf(0, 1, 0, 1, 0, 1, 0),
    intArrayOf(1, 0, 1, 0, 1, 0, 1),
    intArrayOf(0, 1, 0, 1, 0, 1, 0)
)

private val MASK_EMBLEM_SUN: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 2, 0, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(2, 0, 1, 2, 1, 0, 2),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(0, 0, 0, 2, 0, 0, 0)
)

private val MASK_EMBLEM_JOKE: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 1, 1, 1, 0, 2),
    intArrayOf(0, 1, 0, 0, 0, 1, 0),
    intArrayOf(1, 0, 1, 0, 1, 0, 1),
    intArrayOf(1, 0, 0, 0, 0, 0, 1),
    intArrayOf(1, 0, 2, 2, 2, 0, 1),
    intArrayOf(0, 1, 0, 1, 0, 1, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0)
)

private val MASK_EMBLEM_PARTY: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 2, 0, 1, 0),
    intArrayOf(0, 0, 1, 0, 2, 0, 2),
    intArrayOf(0, 2, 0, 1, 0, 1, 0),
    intArrayOf(0, 0, 1, 0, 2, 0, 0),
    intArrayOf(0, 1, 1, 1, 0, 0, 0),
    intArrayOf(1, 1, 1, 0, 0, 0, 0),
    intArrayOf(1, 1, 0, 0, 0, 0, 0)
)

private val MASK_EMBLEM_FIREWORK: Array<IntArray> = arrayOf(
    intArrayOf(2, 0, 0, 1, 0, 0, 2),
    intArrayOf(0, 1, 0, 2, 0, 1, 0),
    intArrayOf(0, 0, 2, 0, 2, 0, 0),
    intArrayOf(1, 2, 0, 2, 0, 2, 1),
    intArrayOf(0, 0, 2, 0, 2, 0, 0),
    intArrayOf(0, 1, 0, 2, 0, 1, 0),
    intArrayOf(2, 0, 0, 1, 0, 0, 2)
)

private val MASK_EMBLEM_TROPHY: Array<IntArray> = arrayOf(
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(1, 0, 1, 2, 1, 0, 1),
    intArrayOf(1, 0, 1, 1, 1, 0, 1),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 1, 2, 1, 1, 0)
)

private val MASK_EMBLEM_SNOW: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 1, 0, 1, 0, 1, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(1, 1, 1, 2, 1, 1, 1),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 0, 1, 0, 1, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0)
)

private val MASK_EMBLEM_ICE_CREAM: Array<IntArray> = arrayOf(
    intArrayOf(0, 0, 0, 2, 0, 0, 0),
    intArrayOf(0, 0, 1, 1, 1, 0, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 1, 1, 1, 1, 1, 0),
    intArrayOf(0, 0, 1, 0, 1, 0, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0),
    intArrayOf(0, 0, 0, 1, 0, 0, 0)
)

private fun highlightEmblemBitmask(emblem: GlyphHighlightEmblem): Array<IntArray> = when (emblem) {
    GlyphHighlightEmblem.SUN -> MASK_EMBLEM_SUN
    GlyphHighlightEmblem.JOKE -> MASK_EMBLEM_JOKE
    GlyphHighlightEmblem.PARTY -> MASK_EMBLEM_PARTY
    GlyphHighlightEmblem.FIREWORK -> MASK_EMBLEM_FIREWORK
    GlyphHighlightEmblem.TROPHY -> MASK_EMBLEM_TROPHY
    GlyphHighlightEmblem.DICE -> MASK_LUDO
    GlyphHighlightEmblem.CHAT -> MASK_MESSAGE
    GlyphHighlightEmblem.SNOW -> MASK_EMBLEM_SNOW
    GlyphHighlightEmblem.ICE_CREAM -> MASK_EMBLEM_ICE_CREAM
}

private fun glyphBitmaskFor(
    pattern: GlyphPattern,
    gameKind: GlyphGameKind?,
    phase: Float,
    highlightEmblem: GlyphHighlightEmblem? = null
): Array<IntArray> = when (pattern) {
    GlyphPattern.MESSAGE -> MASK_MESSAGE
    GlyphPattern.LOCKED_MESSAGE -> MASK_LOCKED_MESSAGE
    GlyphPattern.LOCKED_CALL -> MASK_LOCKED_CALL
    GlyphPattern.CALL_EVENT -> MASK_CALL_EVENT
    GlyphPattern.APP_UPDATE -> MASK_APP_UPDATE
    GlyphPattern.TICTACTOE -> MASK_TICTACTOE
    GlyphPattern.QUICK_ACTIONS -> MASK_QUICK_ACTIONS
    GlyphPattern.GREETING -> when {
        highlightEmblem != null && phase < 0.68f -> highlightEmblemBitmask(highlightEmblem)
        highlightEmblem != null -> MASK_GREET_LOGO_M
        phase < 0.17f -> MASK_GREET_WAVE_A
        phase < 0.34f -> MASK_GREET_WAVE_B
        phase < 0.56f -> MASK_GREET_EYES_OPEN
        phase < 0.67f -> MASK_GREET_EYES_BLINK
        else -> MASK_GREET_LOGO_M
    }
    GlyphPattern.GAME_INVITE -> when (gameKind) {
        GlyphGameKind.CHESS -> MASK_CHESS
        GlyphGameKind.DOTS -> MASK_DOTS
        GlyphGameKind.SNAKES -> MASK_SNAKES
        GlyphGameKind.STRIKE -> MASK_STRIKE
        GlyphGameKind.TICTACTOE -> MASK_TICTACTOE
        else -> MASK_LUDO
    }
    else -> MASK_EMPTY
}

/**
 * Pure draw-phase 7×7 LED Dot-Matrix icon housed inside a matte recessed hardware bezel.
 * Zero blur loops, zero per-frame allocations — 60fps strictly inside `Canvas`.
 */
@Composable
fun GlyphMatrixIcon(
    pattern: GlyphPattern,
    modifier: Modifier = Modifier,
    gameKind: GlyphGameKind? = null,
    isLiveRed: Boolean = false,
    sizeDp: Dp = 36.dp,
    cornerRadius: Dp = 10.dp,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark),
    uploadProgress: Float = -1f,
    highlightEmblem: GlyphHighlightEmblem? = null
) {
    val transition = rememberInfiniteTransition(label = "glyph_matrix_icon")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "glyph_phase"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.48f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glyph_pulse"
    )

    val housingShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val housingBg = if (tokens.isDark) Color(0xFF060607) else Color(0xFFE7E7E1)
    val rimColor = if (isLiveRed) tokens.nothingRed.copy(alpha = 0.40f) else tokens.hairline

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(sizeDp)
            .clip(housingShape)
            .background(housingBg)
            .border(BorderStroke(1.dp, rimColor), housingShape)
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val grid = 7
            val cellW = size.width / grid
            val cellH = size.height / grid
            val baseR = (minOf(cellW, cellH) * 0.34f).coerceAtLeast(1.1.dp.toPx())
            val frame = glyphBitmaskFor(pattern, gameKind, phase, highlightEmblem)
            val pocketColor = tokens.dotMatrixInactive.copy(alpha = if (tokens.isDark) 0.55f else 0.78f)
            val pocketR = baseR * 0.86f

            for (r in 0 until grid) {
                for (c in 0 until grid) {
                    val cx = cellW * c + cellW / 2f
                    val cy = cellH * r + cellH / 2f
                    val code = frame[r][c]
                    drawCircle(
                        color = pocketColor,
                        radius = pocketR,
                        center = Offset(cx, cy)
                    )

                    var litAlpha = 0f
                    var litColor = Color.Transparent
                    var radiusScale = 1f

                    when (pattern) {
                        GlyphPattern.TYPING -> {
                            if (r == 3 && c in 1..5) {
                                val wave = ((phase * 8f) - (c - 1)).let { d ->
                                    val wrapped = ((d % 6f) + 6f) % 6f
                                    (1f - abs(wrapped - 1f)).coerceIn(0f, 1f)
                                }
                                litAlpha = 0.25f + wave * 0.75f
                                litColor = if (wave > 0.65f) tokens.nothingRed else tokens.dotMatrixActive
                                radiusScale = 0.95f + wave * 0.25f
                            }
                        }
                        GlyphPattern.AUDIO_PLAYING, GlyphPattern.MEDIA -> {
                            val rowFromBottom = (grid - 1) - r
                            if (isLiveRed) {
                                val colAmp = 0.30f + 0.70f * (
                                    sin((phase * 4f * Math.PI + c * 0.95)).toFloat() * 0.5f + 0.5f
                                    )
                                val litRows = (colAmp * 6f).toInt().coerceIn(1, 6)
                                if (rowFromBottom < litRows) {
                                    litAlpha = 1f
                                    litColor = if (rowFromBottom == litRows - 1 && litRows >= 5) {
                                        tokens.nothingRed
                                    } else {
                                        tokens.dotMatrixActive
                                    }
                                    radiusScale = 1.05f
                                }
                            } else {
                                val restRows = 1 + (c % 2)
                                if (rowFromBottom < restRows) {
                                    litAlpha = 0.58f
                                    litColor = tokens.dotMatrixActive
                                    radiusScale = 0.96f
                                }
                            }
                        }
                        GlyphPattern.UPLOAD -> {
                            val rowFromBottom = (grid - 1) - r
                            val effectiveProgress = if (uploadProgress in 0f..1f) {
                                uploadProgress
                            } else {
                                // Smooth looped preview sweep when testing chips or idle
                                if (isLiveRed) phase else 1f
                            }
                            val filledRows = (effectiveProgress * 7f).toInt().coerceIn(0, 7)
                            val isEdgeBar = c in 1..5
                            if (isEdgeBar && rowFromBottom < filledRows) {
                                val isLeading = isLiveRed && rowFromBottom == (filledRows - 1).coerceAtLeast(0)
                                litAlpha = if (isLeading) pulse.coerceAtLeast(0.75f) else 0.95f
                                litColor = if (isLeading) tokens.nothingRed else tokens.dotMatrixActive
                                radiusScale = if (isLeading) 1.12f else 1.0f
                            } else if (c == 3 && r == (6 - ((phase * 7f).toInt() % 7)) && isLiveRed) {
                                litAlpha = 0.55f * pulse
                                litColor = tokens.nothingRed
                                radiusScale = 0.95f
                            }
                        }
                        GlyphPattern.IDLE -> {
                            val isCenterDot = r == 3 && c == 3
                            val isCrossNeighbor = (r == 3 && (c == 2 || c == 4)) || (c == 3 && (r == 2 || r == 4))
                            when {
                                isCenterDot -> {
                                    litAlpha = 0.35f + 0.45f * pulse
                                    litColor = tokens.dotMatrixActive
                                    radiusScale = 1.05f
                                }
                                isCrossNeighbor -> {
                                    litAlpha = 0.18f + 0.18f * pulse
                                    litColor = tokens.dotMatrixActive
                                    radiusScale = 0.9f
                                }
                            }
                        }
                        GlyphPattern.CALL_EVENT -> {
                            val ringSweep = (r == 0 || r == 6 || c == 0 || c == 6)
                            when {
                                code == 2 -> {
                                    litAlpha = pulse
                                    litColor = tokens.nothingRed
                                    radiusScale = 1.12f
                                }
                                code == 1 -> {
                                    litAlpha = 0.95f
                                    litColor = tokens.dotMatrixActive
                                    radiusScale = 1.04f
                                }
                                ringSweep && (c + r) % 2 == 0 -> {
                                    litAlpha = 0.25f * pulse
                                    litColor = tokens.nothingRed
                                    radiusScale = 0.85f
                                }
                            }
                        }
                        GlyphPattern.APP_UPDATE -> {
                            val arrowShift = ((phase * 4f).toInt()) % 3
                            val isMovingTip = r == (4 - arrowShift).coerceIn(1, 4) && c == 3
                            when {
                                code == 2 || isMovingTip -> {
                                    litAlpha = pulse.coerceAtLeast(0.75f)
                                    litColor = tokens.nothingRed
                                    radiusScale = 1.12f
                                }
                                code == 1 -> {
                                    litAlpha = 0.92f
                                    litColor = tokens.dotMatrixActive
                                    radiusScale = 1.04f
                                }
                            }
                        }
                        GlyphPattern.GREETING -> {
                            when (code) {
                                2 -> {
                                    litAlpha = pulse.coerceAtLeast(0.68f)
                                    litColor = tokens.nothingRed
                                    radiusScale = 1.16f
                                }
                                1 -> {
                                    val breathe = if (phase >= 0.67f) 0.78f + 0.22f * pulse else 0.96f
                                    litAlpha = breathe
                                    litColor = tokens.dotMatrixActive
                                    radiusScale = 1.04f
                                }
                            }
                        }
                        else -> {
                            when (code) {
                                2 -> {
                                    litAlpha = if (isLiveRed) pulse.coerceAtLeast(0.7f) else 0.95f
                                    litColor = tokens.nothingRed
                                    radiusScale = 1.14f
                                }
                                1 -> {
                                    litAlpha = 0.96f
                                    litColor = tokens.dotMatrixActive
                                    radiusScale = 1.04f
                                }
                            }
                        }
                    }

                    if (litAlpha > 0f) {
                        drawCircle(
                            color = litColor.copy(alpha = litAlpha),
                            radius = baseR * radiusScale,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive fixed-`58.dp` height Nothing OS Multi-Purpose Glyph Matrix Strip.
 *
 * Strictly NO clock widget, NO time readout, and NO date widget anywhere in this component.
 * Features:
 * - Personalized app-open Greeting (`~3.8s`) cycling wave / blinking eyes / `M` dot logo
 * - 6 switchable modes (`ALERTS`, `MEDIA`, `GAMES`, `VOICE_REC`, `UPLOADS`, `QUICK_ACTIONS`)
 * - 6 bottom-right micro-LED mode indicator pips + inline hardware controls
 * - Auto-Smart Priority with 20s manual swipe pin
 * - Strict scroll-lock fix: vertical drags yield cleanly to parent `LazyColumn` with zero consume
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlyphMatrixPreviewStrip(
    items: List<GlyphNotificationItem>,
    autoCycleEnabled: Boolean,
    isInteractionEnabled: Boolean,
    onTapItem: (GlyphNotificationItem) -> Unit,
    onLongPressItem: (GlyphNotificationItem) -> Unit,
    onDismissItem: (GlyphNotificationItem) -> Unit,
    modifier: Modifier = Modifier,
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark),
    userDisplayName: String? = null,
    greetingOnOpen: Boolean = true,
    autoSwitchMode: Boolean = true,
    greetingSessionKey: Int = 0,
    mediaSnapshot: GlyphMediaSnapshot = GlyphMediaSnapshot(),
    gameSnapshot: GlyphGameSnapshot = GlyphGameSnapshot(),
    voiceRecSnapshot: GlyphVoiceRecSnapshot = GlyphVoiceRecSnapshot(),
    uploadSnapshot: GlyphUploadSnapshot = GlyphUploadSnapshot(),
    isDarkTheme: Boolean = tokens.isDark,
    onMediaPlayPause: () -> Unit = {},
    onMediaSkipNext: () -> Unit = {},
    onOpenGames: () -> Unit = {},
    onResumeGame: (GlyphGameSnapshot) -> Unit = {},
    onToggleVoiceMute: () -> Unit = {},
    onToggleRecordingPause: () -> Unit = {},
    onStopRecording: () -> Unit = {},
    onOpenUpdate: () -> Unit = {},
    onNewChat: () -> Unit = {},
    onJoinCode: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onOpenQuickHub: ((GlyphMode, GlyphNotificationItem) -> Unit)? = null,
    latestHighlight: GlyphSmartHighlight? = null
) {
    val bridgedHighlight by GlyphSmartHighlightBridge.latestHighlight.collectAsStateWithLifecycle()
    val effectiveHighlight = latestHighlight ?: bridgedHighlight
    val safeItems = if (items.isEmpty()) listOf(idleGlyphItem()) else items
    var currentIndex by remember { mutableIntStateOf(0) }
    var lastUserAlertSwipeMs by remember { mutableLongStateOf(0L) }
    var isDragging by remember { mutableIntStateOf(0) }
    var slideDirection by remember { mutableIntStateOf(1) }

    // 6-mode deck state + 20s manual swipe pin
    var activeMode by remember { mutableStateOf(GlyphMode.ALERTS) }
    var manualPinUntilMs by remember { mutableLongStateOf(0L) }

    // Transient app-open greeting state (strictly duration-based, zero displayed clock/date)
    var greetingStartedAtMs by remember(greetingOnOpen, greetingSessionKey) {
        mutableLongStateOf(if (greetingOnOpen) System.currentTimeMillis() else 0L)
    }
    var greetingDismissed by remember(greetingOnOpen, greetingSessionKey) {
        mutableStateOf(false)
    }
    var greetingPhraseIndex by remember(greetingOnOpen, greetingSessionKey) {
        mutableIntStateOf(0)
    }
    var pausedAtMs by remember { mutableLongStateOf(0L) }
    var nowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Replay greeting smoothly when returning to the app after >30s paused
    DisposableEffect(lifecycleOwner, greetingOnOpen) {
        val observer = LifecycleEventObserver { _, event ->
            val currentMs = System.currentTimeMillis()
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    pausedAtMs = currentMs
                }
                Lifecycle.Event.ON_RESUME -> {
                    nowTickMs = currentMs
                    if (greetingOnOpen && shouldReplayGreetingOnResume(pausedAtMs, currentMs)) {
                        greetingStartedAtMs = currentMs
                        greetingDismissed = false
                        greetingPhraseIndex = 0
                    }
                    pausedAtMs = 0L
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Pin alert selection to a stable identity (chatId / roomCode / key) so typing churn
    // or newly arriving messages in other chats never jump/flicker the displayed alert slot.
    var pinnedAlertIdentity by remember { mutableStateOf<String?>(null) }
    val resolvedAlertIndex = remember(safeItems, pinnedAlertIdentity, currentIndex) {
        val pin = pinnedAlertIdentity
        if (pin != null) {
            val matched = safeItems.indexOfFirst { glyphAlertIdentity(it) == pin }
            if (matched >= 0) matched else currentIndex.coerceIn(0, (safeItems.size - 1).coerceAtLeast(0))
        } else {
            currentIndex.coerceIn(0, (safeItems.size - 1).coerceAtLeast(0))
        }
    }
    LaunchedEffect(safeItems, resolvedAlertIndex) {
        if (currentIndex != resolvedAlertIndex) {
            currentIndex = resolvedAlertIndex
        }
        val current = safeItems.getOrNull(resolvedAlertIndex)
        if (current != null && current.pattern != GlyphPattern.IDLE) {
            pinnedAlertIdentity = glyphAlertIdentity(current)
        } else if (safeItems.size == 1 && safeItems.first().pattern == GlyphPattern.IDLE) {
            pinnedAlertIdentity = null
        }
    }

    val hasUrgentAlert = remember(safeItems) { safeItems.any(::isUrgentAlertItem) }
    val greetingActive = shouldShowGlyphGreeting(
        greetingEnabled = greetingOnOpen,
        greetingDismissed = greetingDismissed,
        greetingStartedAtMs = greetingStartedAtMs,
        nowMs = nowTickMs,
        alertItems = safeItems
    )

    // Advance greeting phrases & automatically crossfade to active mode after ~3.8s
    LaunchedEffect(greetingOnOpen, greetingDismissed, greetingStartedAtMs, hasUrgentAlert) {
        if (!greetingOnOpen || greetingDismissed || greetingStartedAtMs <= 0L || hasUrgentAlert) return@LaunchedEffect
        val startMs = greetingStartedAtMs
        val elapsedInitial = System.currentTimeMillis() - startMs
        if (elapsedInitial >= GLYPH_GREETING_DURATION_MS) {
            nowTickMs = System.currentTimeMillis()
            return@LaunchedEffect
        }
        val remaining = GLYPH_GREETING_DURATION_MS - elapsedInitial.coerceAtLeast(0L)
        var step = 0
        var waited = 0L
        while (waited < remaining) {
            val chunk = minOf(1_250L, remaining - waited)
            delay(chunk)
            waited += chunk
            step++
            if (waited < remaining) {
                greetingPhraseIndex = step
            }
        }
        nowTickMs = System.currentTimeMillis()
    }

    // Track whether the most recent transition came from an explicit horizontal mode/alert swipe
    var lastTransitionWasUserSwipe by remember { mutableStateOf(false) }

    // Auto-Smart Priority selector (respects 20s manual swipe pin!)
    LaunchedEffect(
        autoSwitchMode,
        manualPinUntilMs,
        hasUrgentAlert,
        safeItems.firstOrNull()?.pattern,
        mediaSnapshot.isActive,
        mediaSnapshot.isPlaying,
        mediaSnapshot.isBuffering,
        gameSnapshot.hasOngoingMatch,
        gameSnapshot.isMyTurn,
        voiceRecSnapshot.isRecording,
        voiceRecSnapshot.isInVoice,
        uploadSnapshot.isUploading,
        uploadSnapshot.failedError,
        uploadSnapshot.updateAvailable
    ) {
        if (!autoSwitchMode) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (manualPinUntilMs > now) {
            delay((manualPinUntilMs - now) + 25L)
        }
        val next = resolveSmartGlyphMode(
            autoSwitchEnabled = autoSwitchMode,
            currentMode = activeMode,
            manualPinUntilMs = manualPinUntilMs,
            nowMs = System.currentTimeMillis(),
            alertItems = safeItems,
            mediaSnapshot = mediaSnapshot,
            gameSnapshot = gameSnapshot,
            voiceRecSnapshot = voiceRecSnapshot,
            uploadSnapshot = uploadSnapshot
        )
        if (next != activeMode) {
            lastTransitionWasUserSwipe = false
            slideDirection = if (next.ordinal >= activeMode.ordinal) 1 else -1
            activeMode = next
        }
    }

    // Auto-cycle alerts every 4.5s when >1 alert and viewing ALERTS mode
    LaunchedEffect(
        autoCycleEnabled,
        activeMode,
        greetingActive,
        safeItems.size,
        isInteractionEnabled,
        isDragging,
        lastUserAlertSwipeMs
    ) {
        if (!autoCycleEnabled || activeMode != GlyphMode.ALERTS || greetingActive || safeItems.size <= 1 || !isInteractionEnabled || isDragging > 0) {
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val elapsedSinceSwipe = System.currentTimeMillis() - lastUserAlertSwipeMs
            if (lastUserAlertSwipeMs > 0L && elapsedSinceSwipe < 8_000L) {
                delay(8_000L - elapsedSinceSwipe)
            }
            while (true) {
                delay(4_500L)
                lastTransitionWasUserSwipe = false
                slideDirection = 1
                val nextIdx = nextGlyphIndex(currentIndex, safeItems.size)
                currentIndex = nextIdx
                pinnedAlertIdentity = safeItems.getOrNull(nextIdx)?.let(::glyphAlertIdentity)
            }
        }
    }

    val activeAlertItem = safeItems[resolvedAlertIndex]
    val rawDisplayItem = remember(
        greetingActive,
        userDisplayName,
        greetingPhraseIndex,
        effectiveHighlight,
        activeMode,
        activeAlertItem,
        mediaSnapshot,
        gameSnapshot,
        voiceRecSnapshot,
        uploadSnapshot
    ) {
        if (greetingActive) {
            buildGreetingGlyphItem(userDisplayName, greetingPhraseIndex, effectiveHighlight)
        } else {
            buildGlyphItemForMode(
                mode = activeMode,
                alertItem = activeAlertItem,
                mediaSnapshot = mediaSnapshot,
                gameSnapshot = gameSnapshot,
                voiceRecSnapshot = voiceRecSnapshot,
                uploadSnapshot = uploadSnapshot
            )
        }
    }

    // Coalesce rapid typing <-> new-message bursts in ALERTS mode so the strip settles once cleanly
    var displayItem by remember { mutableStateOf(rawDisplayItem) }
    LaunchedEffect(rawDisplayItem, activeMode, greetingActive) {
        val prev = displayItem
        val sameVisualSlot = glyphVisualSlotKey(prev) == glyphVisualSlotKey(rawDisplayItem)
        val isImmediate = greetingActive ||
            isUrgentAlertItem(rawDisplayItem) ||
            activeMode != GlyphMode.ALERTS ||
            lastTransitionWasUserSwipe ||
            prev.pattern == GlyphPattern.IDLE ||
            sameVisualSlot
        if (isImmediate) {
            displayItem = rawDisplayItem
        } else {
            delay(220L)
            displayItem = rawDisplayItem
        }
    }

    val openQuickHubAction = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (onOpenQuickHub != null) {
            onOpenQuickHub(activeMode, displayItem)
        } else {
            onLongPressItem(displayItem)
        }
    }

    val handleStripTap = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (greetingActive) {
            greetingDismissed = true
            nowTickMs = System.currentTimeMillis()
            slideDirection = 1
            activeMode = GlyphMode.ALERTS
        } else {
            when (activeMode) {
                GlyphMode.ALERTS -> onTapItem(displayItem)
                GlyphMode.MEDIA -> {
                    if (mediaSnapshot.isActive) onTapItem(displayItem) else onMediaPlayPause()
                }
                GlyphMode.GAMES -> {
                    if (gameSnapshot.hasOngoingMatch) onResumeGame(gameSnapshot) else onOpenGames()
                }
                GlyphMode.VOICE_REC -> openQuickHubAction()
                GlyphMode.UPLOADS -> {
                    if (uploadSnapshot.updateAvailable) onOpenUpdate() else openQuickHubAction()
                }
                GlyphMode.QUICK_ACTIONS -> openQuickHubAction()
            }
        }
    }

    val isLiveBorder = (displayItem.isLiveRed && displayItem.pattern != GlyphPattern.IDLE) || greetingActive
    val borderColor = if (isLiveBorder) {
        tokens.nothingRed.copy(alpha = if (tokens.isDark) 0.36f else 0.30f)
    } else {
        tokens.hairline
    }
    val dotTextureColor = if (tokens.isDark) {
        Color.White.copy(alpha = 0.055f)
    } else {
        tokens.inkPrimary.copy(alpha = 0.085f)
    }
    val cornerTickColor = if (isLiveBorder) tokens.nothingRed else tokens.hairlineStrong.copy(alpha = 0.35f)
    val badgeBgColor = if (tokens.isDark) Color(0xFF1A1A1E) else CERAMIC_TRAY_LIGHT
    val badgeTextColor = if (tokens.isDark) tokens.inkSecondary else Color(0xFF3E3E44)
    val trayColor = if (tokens.isDark) Color(0xFF18181B) else CERAMIC_TRAY_LIGHT

    val liveDotTransition = rememberInfiniteTransition(label = "glyph_strip_dot")
    val liveDotAlpha by liveDotTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glyph_strip_dot_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(GLYPH_STRIP_HEIGHT_DP.dp) // Strictly fixed 58.dp — zero layout jitter
            .clip(GLYPH_STRIP_SHAPE)
            .background(tokens.surfaceCard)
            .border(BorderStroke(1.dp, borderColor), GLYPH_STRIP_SHAPE)
            .drawBehind {
                // Crisp ceramic blueprint micro-dot texture + corner registration ticks (no allocs)
                val step = 12.dp.toPx()
                val r = 0.75.dp.toPx()
                var y = step / 2f
                while (y < size.height) {
                    var x = step / 2f
                    while (x < size.width) {
                        drawCircle(color = dotTextureColor, radius = r, center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
                val tick = 4.dp.toPx()
                val inset = 5.dp.toPx()
                val stroke = 1.dp.toPx()
                // Top-left & bottom-left subtle registration ticks
                drawLine(cornerTickColor, Offset(inset, inset), Offset(inset + tick, inset), stroke)
                drawLine(cornerTickColor, Offset(inset, inset), Offset(inset, inset + tick), stroke)
                drawLine(
                    cornerTickColor,
                    Offset(inset, size.height - inset),
                    Offset(inset + tick, size.height - inset),
                    stroke
                )
                // Top-right live spark dot
                if (isLiveBorder) {
                    drawCircle(
                        color = tokens.nothingRed.copy(alpha = liveDotAlpha),
                        radius = 2.dp.toPx(),
                        center = Offset(size.width - 7.dp.toPx(), 7.dp.toPx())
                    )
                }
            }
            .semantics {
                contentDescription = "${displayItem.eyebrow}: ${displayItem.headline}"
            }
            .combinedClickable(
                enabled = isInteractionEnabled,
                role = Role.Button,
                onClick = handleStripTap,
                onLongClick = openQuickHubAction
            )
            // Scroll-lock fix: strictly yield vertical drags to parent LazyColumn with zero consume()
            .pointerInput(isInteractionEnabled, activeMode, greetingActive) {
                if (!isInteractionEnabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalDx = 0f
                    var totalDy = 0f
                    var dragIntent = 0 // 0 = undecided, 1 = horizontal mode swipe, -1 = vertical scroll
                    val slop = viewConfiguration.touchSlop
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (change.isConsumed && dragIntent == 0) break
                            val delta = change.positionChange()
                            totalDx += delta.x
                            totalDy += delta.y
                            val absDx = abs(totalDx)
                            val absDy = abs(totalDy)
                            if (dragIntent == 0) {
                                if (absDy >= slop * 0.5f && absDy >= absDx * 0.8f) {
                                    // Yield immediately — NEVER consume vertical scroll events!
                                    dragIntent = -1
                                    return@awaitEachGesture
                                }
                                if (absDx > slop * 1.35f && absDy < slop * 0.75f && absDx > absDy * 2.2f) {
                                    dragIntent = 1
                                    isDragging = 1
                                    change.consume()
                                }
                            } else if (dragIntent == 1) {
                                change.consume()
                            }
                        }
                        if (dragIntent == 1) {
                            val swipeThreshold = maxOf(slop * 2.5f, 36f)
                            if (abs(totalDx) >= swipeThreshold) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (greetingActive) {
                                    greetingDismissed = true
                                    nowTickMs = System.currentTimeMillis()
                                }
                                lastTransitionWasUserSwipe = true
                                val targetMode = if (totalDx < 0f) {
                                    slideDirection = 1
                                    nextGlyphMode(activeMode)
                                } else {
                                    slideDirection = -1
                                    prevGlyphMode(activeMode)
                                }
                                activeMode = targetMode
                                manualPinUntilMs = System.currentTimeMillis() + GLYPH_MANUAL_MODE_PIN_MS
                            }
                        }
                    } finally {
                        if (dragIntent == 1) {
                            isDragging = 0
                        }
                    }
                }
            }
            .testTag("glyph_matrix_preview_strip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 5.dp)
        ) {
            // Persistently mounted LED matrix icon outside AnimatedContent so typing/message
            // updates NEVER dispose it or restart its infinite pulse/wave transition.
            GlyphMatrixIcon(
                pattern = displayItem.pattern,
                gameKind = displayItem.gameKind,
                isLiveRed = displayItem.isLiveRed,
                sizeDp = 38.dp,
                cornerRadius = 11.dp,
                tokens = tokens,
                uploadProgress = if (!greetingActive && activeMode == GlyphMode.UPLOADS && uploadSnapshot.isUploading) {
                    uploadSnapshot.progress
                } else {
                    -1f
                },
                highlightEmblem = displayItem.highlightEmblem
            )
            Spacer(modifier = Modifier.width(8.dp))
            AnimatedContent(
                targetState = displayItem,
                contentKey = { glyphVisualSlotKey(it) },
                transitionSpec = {
                    if (lastTransitionWasUserSwipe) {
                        val dir = if (slideDirection >= 0) 1 else -1
                        ContentTransform(
                            targetContentEnter = slideInHorizontally(tween(180)) { w -> (w / 5) * dir } + fadeIn(tween(180)),
                            initialContentExit = slideOutHorizontally(tween(180)) { w -> -(w / 5) * dir } + fadeOut(tween(140))
                        )
                    } else {
                        fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                    }
                },
                label = "glyph_strip_content",
                modifier = Modifier.weight(1f)
            ) { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (item.isLiveRed) {
                                Canvas(modifier = Modifier.size(5.dp)) {
                                    drawCircle(
                                        color = tokens.nothingRed.copy(alpha = liveDotAlpha),
                                        radius = size.minDimension / 2f
                                    )
                                }
                            }
                            if (!greetingActive) {
                                Box(
                                    modifier = Modifier
                                        .clip(GLYPH_BADGE_SHAPE)
                                        .background(badgeBgColor)
                                        .border(0.5.dp, tokens.hairline, GLYPH_BADGE_SHAPE)
                                        .clickable(
                                            enabled = isInteractionEnabled,
                                            role = Role.Button,
                                            onClick = openQuickHubAction
                                        )
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                        .testTag("glyph_mode_badge")
                                ) {
                                    Text(
                                        text = activeMode.badge,
                                        style = NothingTextStyles.MonoMeta.copy(
                                            fontSize = 8.sp,
                                            lineHeight = 9.5.sp,
                                            letterSpacing = 0.7.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = badgeTextColor,
                                        maxLines = 1
                                    )
                                }
                            }
                            Text(
                                text = item.eyebrow.uppercase(),
                                style = NothingTextStyles.MonoMeta.copy(
                                    fontSize = 9.sp,
                                    lineHeight = 10.5.sp,
                                    letterSpacing = 0.8.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (item.isLiveRed) tokens.inkSecondary else tokens.inkTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(1.dp))
                        if (!greetingActive && activeMode == GlyphMode.UPLOADS && uploadSnapshot.isUploading) {
                            GlyphLedProgressDots(
                                progress = uploadSnapshot.progress,
                                tokens = tokens,
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                            )
                        } else {
                            Text(
                                text = item.headline,
                                style = NothingTextStyles.SansBody.copy(
                                    fontFamily = GeistSansFontFamily,
                                    fontSize = 12.5.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = if (item.pattern == GlyphPattern.IDLE && !greetingActive) {
                                        FontWeight.Normal
                                    } else {
                                        FontWeight.Medium
                                    }
                                ),
                                color = if (item.pattern == GlyphPattern.IDLE && !greetingActive) {
                                    tokens.inkTertiary
                                } else {
                                    tokens.inkPrimary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Mode-specific compact hardware controls inside fixed 58.dp strip
            when {
                greetingActive -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(40.dp)
                            .clickable(
                                enabled = isInteractionEnabled,
                                role = Role.Button
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                greetingDismissed = true
                                nowTickMs = System.currentTimeMillis()
                            }
                            .padding(horizontal = 4.dp)
                            .testTag("glyph_greeting_skip")
                    ) {
                        Text(
                            text = "SKIP",
                            style = NothingTextStyles.MonoMeta.copy(
                                fontSize = 9.sp,
                                letterSpacing = 0.7.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = tokens.inkTertiary,
                            maxLines = 1
                        )
                    }
                }
                activeMode == GlyphMode.ALERTS -> {
                    val counterAlpha = if (safeItems.size > 1) 1f else 0f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(42.dp)
                            .height(40.dp)
                            .graphicsLayer { alpha = counterAlpha }
                            .clickable(
                                enabled = isInteractionEnabled && safeItems.size > 1,
                                role = Role.Button
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastTransitionWasUserSwipe = true
                                slideDirection = 1
                                val nextIdx = nextGlyphIndex(resolvedAlertIndex, safeItems.size)
                                currentIndex = nextIdx
                                pinnedAlertIdentity = safeItems.getOrNull(nextIdx)?.let(::glyphAlertIdentity)
                                lastUserAlertSwipeMs = System.currentTimeMillis()
                            }
                    ) {
                        Text(
                            text = "${resolvedAlertIndex + 1}/${safeItems.size}",
                            style = NothingTextStyles.MonoMeta.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.4.sp
                            ),
                            color = tokens.inkTertiary,
                            maxLines = 1
                        )
                    }
                }
                activeMode == GlyphMode.MEDIA -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlyphMiniHardwareButton(
                            icon = if (mediaSnapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (mediaSnapshot.isPlaying) "Pause media" else "Play media",
                            highlighted = mediaSnapshot.isPlaying,
                            tokens = tokens,
                            trayColor = trayColor,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onMediaPlayPause()
                            },
                            modifier = Modifier.testTag("glyph_media_play_pause")
                        )
                        if (mediaSnapshot.canSkip) {
                            GlyphMiniHardwareButton(
                                icon = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                highlighted = false,
                                tokens = tokens,
                                trayColor = trayColor,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMediaSkipNext()
                                },
                                modifier = Modifier.testTag("glyph_media_skip")
                            )
                        }
                    }
                }
                activeMode == GlyphMode.GAMES -> {
                    val isResume = gameSnapshot.hasOngoingMatch
                    val pillBg = when {
                        isResume -> tokens.nothingRed
                        tokens.isDark -> Color.White
                        else -> CERAMIC_OBSIDIAN
                    }
                    val pillFg = when {
                        isResume -> Color.White
                        tokens.isDark -> CERAMIC_OBSIDIAN
                        else -> Color.White
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(40.dp)
                            .clickable(
                                enabled = isInteractionEnabled,
                                role = Role.Button
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isResume) onResumeGame(gameSnapshot) else onOpenGames()
                            }
                            .testTag("glyph_games_action_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(28.dp)
                                .clip(GLYPH_ACTION_PILL_SHAPE)
                                .background(pillBg)
                                .padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = if (isResume) "RESUME" else "PLAY",
                                style = NothingTextStyles.MonoPill.copy(
                                    fontSize = 9.sp,
                                    letterSpacing = 0.7.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = pillFg,
                                maxLines = 1
                            )
                        }
                    }
                }
                activeMode == GlyphMode.VOICE_REC -> {
                    when {
                        voiceRecSnapshot.isRecording -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlyphMiniHardwareButton(
                                    icon = if (voiceRecSnapshot.isRecordingPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (voiceRecSnapshot.isRecordingPaused) "Resume recording" else "Pause recording",
                                    highlighted = !voiceRecSnapshot.isRecordingPaused,
                                    tokens = tokens,
                                    trayColor = trayColor,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleRecordingPause()
                                    },
                                    modifier = Modifier.testTag("glyph_rec_pause_button")
                                )
                                GlyphMiniHardwareButton(
                                    icon = Icons.Rounded.Stop,
                                    contentDescription = "Stop recording",
                                    highlighted = true,
                                    tokens = tokens,
                                    trayColor = trayColor,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onStopRecording()
                                    },
                                    modifier = Modifier.testTag("glyph_rec_stop_button")
                                )
                            }
                        }
                        voiceRecSnapshot.isInVoice -> {
                            GlyphMiniHardwareButton(
                                icon = if (voiceRecSnapshot.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = if (voiceRecSnapshot.isMuted) "Unmute mic" else "Mute mic",
                                highlighted = !voiceRecSnapshot.isMuted,
                                tokens = tokens,
                                trayColor = trayColor,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleVoiceMute()
                                },
                                modifier = Modifier.testTag("glyph_voice_mute_button")
                            )
                        }
                        else -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.width(34.dp).height(34.dp)
                            ) {
                                Canvas(modifier = Modifier.size(6.dp)) {
                                    drawCircle(color = tokens.dotMatrixInactive)
                                }
                            }
                        }
                    }
                }
                activeMode == GlyphMode.UPLOADS -> {
                    when {
                        uploadSnapshot.isUploading -> {
                            val pct = (uploadSnapshot.progress.coerceIn(0f, 1f) * 100f).toInt()
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.width(42.dp).height(34.dp)
                            ) {
                                Text(
                                    text = "$pct%",
                                    style = NothingTextStyles.MonoMeta.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = tokens.nothingRed,
                                    maxLines = 1
                                )
                            }
                        }
                        uploadSnapshot.updateAvailable -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(40.dp)
                                    .clickable(
                                        enabled = isInteractionEnabled,
                                        role = Role.Button
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenUpdate()
                                    }
                                    .testTag("glyph_update_action_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(GLYPH_ACTION_PILL_SHAPE)
                                        .background(tokens.nothingRed)
                                        .padding(horizontal = 9.dp)
                                ) {
                                    Text(
                                        text = "UPDATE",
                                        style = NothingTextStyles.MonoPill.copy(
                                            fontSize = 8.5.sp,
                                            letterSpacing = 0.6.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        else -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.width(34.dp).height(34.dp)
                            ) {
                                Canvas(modifier = Modifier.size(6.dp)) {
                                    drawCircle(color = tokens.dotMatrixActive.copy(alpha = 0.55f))
                                }
                            }
                        }
                    }
                }
                activeMode == GlyphMode.QUICK_ACTIONS -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlyphMiniHardwareButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "New Chat",
                            highlighted = false,
                            tokens = tokens,
                            trayColor = trayColor,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNewChat()
                            },
                            modifier = Modifier.testTag("glyph_quick_new_chat")
                        )
                        GlyphMiniHardwareButton(
                            icon = Icons.Rounded.Tag,
                            contentDescription = "Join Code",
                            highlighted = false,
                            tokens = tokens,
                            trayColor = trayColor,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onJoinCode()
                            },
                            modifier = Modifier.testTag("glyph_quick_join_code")
                        )
                        GlyphMiniHardwareButton(
                            icon = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (isDarkTheme) "Switch to White Nothing OS" else "Switch to Dark Nothing OS",
                            highlighted = true,
                            tokens = tokens,
                            trayColor = trayColor,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleTheme()
                            },
                            modifier = Modifier.testTag("glyph_quick_theme_flip")
                        )
                    }
                }
            }
        }

        // 6 tiny micro-LED mode indicator pips along bottom-right edge (active dot #D71921)
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 3.dp)
                .testTag("glyph_mode_pips")
        ) {
            GlyphMode.entries.forEach { mode ->
                val isSelected = !greetingActive && mode == activeMode
                Box(
                    modifier = Modifier
                        .size(width = if (isSelected) 10.dp else 3.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) tokens.nothingRed else tokens.dotMatrixInactive.copy(alpha = 0.9f)
                        )
                )
            }
        }
    }
}

@Composable
private fun GlyphMiniHardwareButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    tokens: NothingPaletteTokens,
    trayColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        highlighted -> tokens.nothingRed
        else -> trayColor
    }
    val fg = when {
        highlighted -> Color.White
        else -> tokens.inkPrimary
    }
    val rim = if (highlighted) tokens.nothingRed else tokens.hairline
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 34.dp, height = 40.dp)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(bg)
                .border(1.dp, rim, CircleShape)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun GlyphLedProgressDots(
    progress: Float,
    tokens: NothingPaletteTokens,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    Canvas(modifier = modifier.height(6.dp)) {
        val count = 12
        val gap = size.width / count
        val r = 2.dp.toPx()
        val litCount = (clamped * count).toInt().coerceIn(0, count)
        val cy = size.height / 2f
        for (i in 0 until count) {
            val cx = gap * i + r + 1.dp.toPx()
            val color = when {
                i < litCount - 1 -> tokens.dotMatrixActive
                i == litCount - 1 -> tokens.nothingRed
                else -> tokens.dotMatrixInactive
            }
            drawCircle(color = color, radius = r, center = Offset(cx, cy))
        }
    }
}
