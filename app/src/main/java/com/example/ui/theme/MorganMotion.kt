package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.KeyframesSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEventKind
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Unified hardware-accelerated motion language across Morgan.
 * All scale/translation/alpha/indicator animations are deferred to
 * `Modifier.graphicsLayer {}`, `Modifier.drawBehind {}`, or `Modifier.offset { IntOffset(...) }`
 * so Compose never re-runs Composition or layout reflow on animation frames.
 */
object MorganMotion {
    val ArriveEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val ExitEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    /** Token P: small control press-down & rebound (damping 0.86, stiffness 780, overshoot <= 1.008). */
    val TactilePressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.86f,
        stiffness = 780f
    )
    val ControlDownTween: TweenSpec<Float> = tween(durationMillis = 55, easing = ArriveEasing)
    val RowOverlayFadeInTween: TweenSpec<Float> = tween(durationMillis = 65, easing = ArriveEasing)
    val RowOverlayFadeOutTween: TweenSpec<Float> = tween(durationMillis = 95, easing = ExitEasing)

    /** Token T: tab and selected chip indicator travel. */
    val TabIndicatorTween: TweenSpec<Float> = tween(durationMillis = 185, easing = ArriveEasing)
    val ChipIndicatorTween: TweenSpec<Float> = tween(durationMillis = 140, easing = ArriveEasing)
    val TabContentShiftTween: TweenSpec<Float> = tween(durationMillis = 160, easing = ArriveEasing)

    /** Token N: navigation transitions (+18dp in / -6dp out). */
    val NavigationArriveTween: TweenSpec<Float> = tween(durationMillis = 195, easing = CubicBezierEasing(0.16f, 0.72f, 0.24f, 1f))
    val NavigationPopTween: TweenSpec<Float> = tween(durationMillis = 155, easing = CubicBezierEasing(0.32f, 0f, 0.72f, 1f))

    /** Token S: sheets (+24dp in, 205ms arrive / 155ms exit). */
    val SheetEnterTween: TweenSpec<Float> = tween(durationMillis = 205, easing = ArriveEasing)
    val SheetExitTween: TweenSpec<Float> = tween(durationMillis = 155, easing = ExitEasing)
    val ScrimFadeTween: TweenSpec<Float> = tween(durationMillis = 160, easing = ArriveEasing)

    /** Token B: new chat bubble entrance (145ms). */
    val BubbleInsertTween: TweenSpec<Float> = tween(durationMillis = 145, easing = ArriveEasing)

    /** Token Q: quiet change (90ms). */
    val QuietChangeTween: TweenSpec<Float> = tween(durationMillis = 90, easing = ArriveEasing)

    /** Token F: match result card reveal (230ms). */
    val ResultRevealTween: TweenSpec<Float> = tween(durationMillis = 230, easing = ArriveEasing)

    /** Token E: reaction pop keyframes (0.82 -> 1.07 @ 90ms -> 1.0 @ 190ms). */
    val ReactionScaleKeyframes: KeyframesSpec<Float> = keyframes {
        durationMillis = 190
        0.82f at 0 using ArriveEasing
        1.07f at 90 using ArriveEasing
        1.0f at 190
    }

    /** Token V: validation icon nudge keyframes (0 -> -2 -> +2 -> 0 dp in 145ms). */
    val ValidationNudgeKeyframes: KeyframesSpec<Float> = keyframes {
        durationMillis = 145
        0f at 0
        -2f at 48
        2f at 96
        0f at 145
    }

    /** Token G: board contact squash scaleX (1.0 -> 1.035 @ 40ms -> 1.0 @ 130ms). */
    val BoardContactSquashXKeyframes: KeyframesSpec<Float> = keyframes {
        durationMillis = 130
        1.0f at 0
        1.035f at 40 using ArriveEasing
        1.0f at 130 using ArriveEasing
    }

    /** Token G: board contact squash scaleY (1.0 -> 0.965 @ 40ms -> 1.0 @ 130ms). */
    val BoardContactSquashYKeyframes: KeyframesSpec<Float> = keyframes {
        durationMillis = 130
        1.0f at 0
        0.965f at 40 using ArriveEasing
        1.0f at 130 using ArriveEasing
    }

    /** Gentle, velvety spring for sliding pill bases across bottom nav, upper filter tabs, and segmented controls. */
    val GentleDeckSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.92f,
        stiffness = 545f
    )

    /** GPU-only directional alpha & translationX spring for Keep-Alive pre-mounted root tab layers. */
    val GentleTabLayerSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.94f,
        stiffness = 565f
    )

    /** Subtle directional glide spring for bottom-tab content transitions (zero layout resize). */
    val GentleContentSlideSpring: SpringSpec<IntOffset> = spring(
        dampingRatio = 0.94f,
        stiffness = 565f
    )

    /** Smooth zero-overshoot spring for full-screen push/pop panels (Chat, Admin, Group Info, Contact Profile). */
    val GentlePanelPushSpring: SpringSpec<IntOffset> = spring(
        dampingRatio = 0.90f,
        stiffness = 520f
    )

    /** Fast, zero-overshoot glide for screen push/pop transitions and overlays. */
    val SnappyPanelSpring: SpringSpec<IntOffset> = GentlePanelPushSpring

    /** Crisp GPU-only directional micro-glide spring for upper filter list switches. */
    val GentleFilterGlideSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = 520f
    )

    /** Smooth vertical spring for in-chat Live Voice banners. */
    val GentleBannerExpandSpring: SpringSpec<IntSize> = spring(
        dampingRatio = 0.86f,
        stiffness = 440f
    )

    /** Smooth horizontal pill spring for Bottom Nav & Rail active indicator glides. */
    val TabIndicatorSpring: SpringSpec<Dp> = spring(
        dampingRatio = 0.92f,
        stiffness = 545f
    )

    /** Elastic pop spring for double-tap hearts, reaction chips, legal chess dots, and captured boxes. */
    val ReactionPopSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.68f,
        stiffness = 680f
    )

    /** Weighty physical spring for 3D dice landings, pawn hops, ladder climbs, and ink line snaps. */
    val GamePhysicsSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = 480f
    )

    /** Crisp micro-interaction spring matching Nothing hardware detent feel (toggles, badges, ticks). */
    val MicroSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = 880f
    )

    /** Taut mechanical spring for hardware cards, sheets, and segmented selectors. */
    val MechanicalSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.82f,
        stiffness = 580f
    )

    fun <T> microSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.85f,
        stiffness = 880f
    )

    fun <T> mechanicalSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 580f
    )
}

/**
 * Shared haptic trigger constants paired with Morgan's tactile spring curves.
 */
object MorganHaptics {
    val TapTick = FeedbackEventKind.UI_CONTACT
    val DetentConfirm = FeedbackEventKind.UI_SELECT
    val SliderDetent = FeedbackEventKind.UI_SLIDER_DETENT
    val SoftAlert = FeedbackEventKind.UI_VALIDATION_FAIL
    const val TickMinIntervalMs: Long = 35L
    const val PressScaleSubtle: Float = 0.97f
    const val PressScaleCrisp: Float = 0.94f
}

/**
 * Holds measured `(leftPx, widthPx)` bounds for each tab inside a sliding pill container.
 * Updated purely from `onGloballyPositioned` and consumed inside `Modifier.drawBehind` so
 * indicator glides cause zero layout passes and zero recompositions per animation frame.
 */
@Stable
class SlidingPillDeckState {
    internal val boundsMap = mutableStateMapOf<Int, Pair<Float, Float>>()

    fun updateTabBounds(index: Int, leftPx: Float, widthPx: Float) {
        if (widthPx <= 0f) return
        val prev = boundsMap[index]
        if (prev == null || abs(prev.first - leftPx) > 0.5f || abs(prev.second - widthPx) > 0.5f) {
            boundsMap[index] = leftPx to widthPx
        }
    }

    fun boundsFor(index: Int): Pair<Float, Float>? = boundsMap[index]
}

@Composable
fun rememberSlidingPillDeckState(): SlidingPillDeckState = remember { SlidingPillDeckState() }

/**
 * Measures a child tab's horizontal offset and width relative to its immediate parent Row/Box.
 */
fun Modifier.measureSlidingPillTab(
    state: SlidingPillDeckState,
    index: Int
): Modifier = this.onGloballyPositioned { coords ->
    state.updateTabBounds(
        index = index,
        leftPx = coords.positionInParent().x,
        widthPx = coords.size.width.toFloat()
    )
}

/**
 * Keep-Alive Pre-Mounted Root Tab Host (WhatsApp / Telegram / Instagram style).
 *
 * - Mounts Tab 0 immediately on Frame 0 for instant cold start.
 * - Quietly pre-mounts all remaining tabs after Frame 1 + [prewarmDelayMs] (default 180 ms),
 *   or immediately if the user taps a tab early.
 * - NEVER disposes mounted tabs when switching — transitions run strictly inside GPU
 *   `Modifier.graphicsLayer { alpha; translationX }` using [MorganMotion.GentleTabLayerSpring].
 * - Blocks all pointer events (`PointerEventPass.Initial`) and marks `invisibleToUser()` on
 *   inactive layers so hidden tabs never steal touches, scrolls, or accessibility focus.
 */
@Composable
fun KeepAliveTabHost(
    selectedIndex: Int,
    tabCount: Int,
    modifier: Modifier = Modifier,
    prewarmDelayMs: Long? = null,
    perTabStaggerMs: Long = 90L,
    slideDistance: Dp = 8.dp,
    content: @Composable (tabIndex: Int) -> Unit
) {
    val safeSelected = selectedIndex.coerceIn(0, (tabCount - 1).coerceAtLeast(0))
    val reducedMotion = LocalReducedMotion.current
    val mountedTabs = remember(tabCount) {
        mutableStateListOf<Boolean>().apply {
            repeat(tabCount) { idx -> add(idx == safeSelected || idx == 0) }
        }
    }

    // On-demand override: tapping any tab mounts it immediately and keeps it alive in RAM afterwards.
    SideEffect {
        if (safeSelected in mountedTabs.indices && !mountedTabs[safeSelected]) {
            mountedTabs[safeSelected] = true
        }
    }

    // Optional post-first-frame-idle staggered pre-mount (disabled when prewarmDelayMs == null).
    LaunchedEffect(tabCount, prewarmDelayMs) {
        val delayMs = prewarmDelayMs ?: return@LaunchedEffect
        com.example.ui.awaitFirstFrameAndIdle()
        delay(delayMs)
        for (idx in 0 until tabCount) {
            if (idx in mountedTabs.indices && !mountedTabs[idx]) {
                mountedTabs[idx] = true
                withFrameNanos { }
                delay(perTabStaggerMs)
            }
        }
    }

    val slideDistancePx = with(LocalDensity.current) { slideDistance.toPx() }

    Box(modifier = modifier.fillMaxSize()) {
        for (idx in 0 until tabCount) {
            if ((idx in mountedTabs.indices && mountedTabs[idx]) || idx == safeSelected) {
                key(idx) {
                    val isSelected = idx == safeSelected
                    val targetOffsetPx = when {
                        reducedMotion -> 0f
                        isSelected -> 0f
                        idx < safeSelected -> -slideDistancePx
                        else -> slideDistancePx
                    }
                    val alphaState: State<Float> = animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0f,
                        animationSpec = if (reducedMotion) tween(0) else MorganMotion.TabContentShiftTween,
                        label = "keep_alive_tab_alpha_$idx"
                    )
                    val offsetPxState: State<Float> = animateFloatAsState(
                        targetValue = targetOffsetPx,
                        animationSpec = if (reducedMotion) tween(0) else MorganMotion.TabContentShiftTween,
                        label = "keep_alive_tab_offset_$idx"
                    )

                    KeepAliveTabLayer(
                        isSelected = isSelected,
                        alphaState = alphaState,
                        offsetPxState = offsetPxState,
                        content = { content(idx) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun KeepAliveTabLayer(
    isSelected: Boolean,
    alphaState: State<Float>,
    offsetPxState: State<Float>,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (isSelected) 1f else 0f)
            .graphicsLayer {
                alpha = alphaState.value
                translationX = offsetPxState.value
                clip = false
            }
            .then(
                if (!isSelected) {
                    Modifier
                        .focusProperties { canFocus = false }
                        .semantics { invisibleToUser() }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                } else {
                    Modifier
                }
            )
    ) {
        content()
    }
}

/**
 * GPU-only `drawBehind` sliding pill base driven by [MorganMotion.GentleDeckSpring] or
 * 1:1 finger-tracked [pagerProgressProvider] (`currentPage + currentPageOffsetFraction`).
 *
 * Optionally draws subtle static unselected pill tracks + hairline borders underneath every
 * measured slot in layer 0, then glides the solid active indicator capsule smoothly on top
 * in layer 1 — strictly inside the Draw phase with zero layout reflow.
 */
fun Modifier.drawSlidingPillBase(
    state: SlidingPillDeckState,
    selectedIndex: Int,
    indicatorColor: Color,
    cornerRadius: Dp = 999.dp,
    verticalInset: Dp = 0.dp,
    indicatorBorderColor: Color = Color.Transparent,
    unselectedSlotFill: Color = Color.Transparent,
    unselectedSlotBorder: Color = Color.Transparent,
    pagerProgressProvider: (() -> Float)? = null,
    tabCount: Int = 0
): Modifier = composed {
    val xAnim = remember { Animatable(0f) }
    val widthAnim = remember { Animatable(0f) }
    var hasSnappedInitial by remember { mutableStateOf(false) }

    val targetBounds = state.boundsFor(selectedIndex)
    LaunchedEffect(selectedIndex, targetBounds, pagerProgressProvider == null) {
        if (pagerProgressProvider != null) return@LaunchedEffect
        val (targetLeft, targetWidth) = targetBounds ?: return@LaunchedEffect
        if (!hasSnappedInitial || widthAnim.value <= 0.5f) {
            xAnim.snapTo(targetLeft)
            widthAnim.snapTo(targetWidth)
            hasSnappedInitial = true
        } else {
            launch {
                xAnim.animateTo(
                    targetValue = targetLeft,
                    animationSpec = MorganMotion.GentleDeckSpring
                )
            }
            launch {
                widthAnim.animateTo(
                    targetValue = targetWidth,
                    animationSpec = MorganMotion.GentleDeckSpring
                )
            }
        }
    }

    this.drawBehind {
        val insetY = verticalInset.toPx()
        val pillHeight = (size.height - insetY * 2f).coerceAtLeast(1f)
        val radiusPx = minOf(cornerRadius.toPx(), pillHeight / 2f)
        val corner = CornerRadius(radiusPx, radiusPx)
        val strokePx = 1.dp.toPx()

        // Layer 0: Optional static subtle unselected pill tracks behind each tab
        if (unselectedSlotFill != Color.Transparent || unselectedSlotBorder != Color.Transparent) {
            state.boundsMap.values.forEach { (slotX, slotW) ->
                if (slotW > 1f) {
                    if (unselectedSlotFill != Color.Transparent) {
                        drawRoundRect(
                            color = unselectedSlotFill,
                            topLeft = Offset(slotX, insetY),
                            size = Size(slotW, pillHeight),
                            cornerRadius = corner
                        )
                    }
                    if (unselectedSlotBorder != Color.Transparent) {
                        drawRoundRect(
                            color = unselectedSlotBorder,
                            topLeft = Offset(slotX + strokePx / 2f, insetY + strokePx / 2f),
                            size = Size(
                                (slotW - strokePx).coerceAtLeast(1f),
                                (pillHeight - strokePx).coerceAtLeast(1f)
                            ),
                            cornerRadius = corner,
                            style = Stroke(width = strokePx)
                        )
                    }
                }
            }
        }

        // Layer 1: Spring-gliding or 1:1 pager-tracked solid active pill base
        var currentX = xAnim.value
        var currentW = widthAnim.value
        if (pagerProgressProvider != null) {
            val maxIdx = (if (tabCount > 0) tabCount - 1 else (state.boundsMap.keys.maxOrNull() ?: 0))
                .coerceAtLeast(0)
            val rawPos = pagerProgressProvider().coerceIn(0f, maxIdx.toFloat())
            val leftIdx = floor(rawPos).toInt().coerceIn(0, maxIdx)
            val rightIdx = ceil(rawPos).toInt().coerceIn(0, maxIdx)
            val fraction = (rawPos - leftIdx).coerceIn(0f, 1f)
            val leftBounds = state.boundsFor(leftIdx) ?: state.boundsFor(selectedIndex)
            val rightBounds = state.boundsFor(rightIdx) ?: leftBounds
            if (leftBounds != null && rightBounds != null) {
                currentX = leftBounds.first + (rightBounds.first - leftBounds.first) * fraction
                currentW = leftBounds.second + (rightBounds.second - leftBounds.second) * fraction
            }
        }

        if (currentW > 1f) {
            drawRoundRect(
                color = indicatorColor,
                topLeft = Offset(currentX, insetY),
                size = Size(currentW, pillHeight),
                cornerRadius = corner
            )
            if (indicatorBorderColor != Color.Transparent) {
                drawRoundRect(
                    color = indicatorBorderColor,
                    topLeft = Offset(currentX + strokePx / 2f, insetY + strokePx / 2f),
                    size = Size(
                        (currentW - strokePx).coerceAtLeast(1f),
                        (pillHeight - strokePx).coerceAtLeast(1f)
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = strokePx)
                )
            }
        }
    }
}

@Immutable
data class SlidingFilterPillItem(
    val key: String,
    val label: String,
    val leadingDotColor: Color? = null,
    val reserveLeadingDot: Boolean = false,
    val badgeCount: Int = 0,
    val reserveBadgeSlot: Boolean = false,
    val testTag: String = ""
)

/**
 * Horizontally scrollable filter pill bar with a GPU-only `drawBehind` [MorganMotion.GentleDeckSpring]
 * (or 1:1 finger-tracked [pagerProgressProvider]) terracotta capsule sliding cleanly behind
 * constant-weight labels over subtle hairline pill tracks.
 * Supports fixed-size alpha-driven badge/dot slots so count flips (`0 ↔ 1`) NEVER shift sibling pills.
 */
@Composable
fun SlidingFilterPillBar(
    items: List<SlidingFilterPillItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    itemSpacing: Dp = 8.dp,
    pillHeight: Dp = 34.dp,
    pagerProgressProvider: (() -> Float)? = null
) {
    val colors = MorganTheme.colors
    val deckState = rememberSlidingPillDeckState()
    val scrollState = rememberScrollState()
    val safeSelected = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))

    val isNothingLight = colors.isNothing && !colors.isDark
    val activeFill = if (isNothingLight) Color(0xFF141416) else colors.primary
    val activeFg = if (isNothingLight) Color.White else colors.onPrimary
    val unselectedFill = if (isNothingLight) colors.surfaceSubtle else colors.surfaceElevated
    val unselectedFg = if (isNothingLight) Color(0xFF3E3E44) else colors.textSecondary
    val unselectedBorder = when {
        colors.isNothing -> colors.hairline
        colors.isDark -> Color(0x1AFFFFFF)
        else -> Color(0x14000000)
    }
    val containerHeight = maxOf(48.dp, pillHeight)
    val verticalInset = ((containerHeight - pillHeight) / 2f).coerceAtLeast(0.dp)

    Box(
        modifier = modifier.height(containerHeight),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(contentPadding)
                .drawSlidingPillBase(
                    state = deckState,
                    selectedIndex = safeSelected,
                    indicatorColor = activeFill,
                    cornerRadius = 999.dp,
                    verticalInset = verticalInset,
                    unselectedSlotFill = unselectedFill,
                    unselectedSlotBorder = unselectedBorder,
                    pagerProgressProvider = pagerProgressProvider,
                    tabCount = items.size
                ),
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == safeSelected
                val fg by animateColorAsState(
                    targetValue = if (selected) activeFg else unselectedFg,
                    animationSpec = tween(durationMillis = 120),
                    label = "sliding_filter_fg_${item.key}"
                )
                val badgeAlpha by animateFloatAsState(
                    targetValue = if (item.badgeCount > 0) 1f else 0f,
                    animationSpec = tween(durationMillis = 150),
                    label = "sliding_filter_badge_alpha_${item.key}"
                )
                val dotAlpha by animateFloatAsState(
                    targetValue = if (item.leadingDotColor != null) 1f else 0f,
                    animationSpec = tween(durationMillis = 150),
                    label = "sliding_filter_dot_alpha_${item.key}"
                )
                var lastNonZeroBadge by remember(item.key) {
                    mutableIntStateOf(item.badgeCount.coerceAtLeast(1))
                }
                if (item.badgeCount > 0) {
                    lastNonZeroBadge = item.badgeCount
                }
                Box(
                    modifier = Modifier
                        .measureSlidingPillTab(deckState, index)
                        .height(containerHeight)
                        .clip(RoundedCornerShape(999.dp))
                        .morganBounceClick(
                            pressedScale = 0.968f,
                            haptic = false,
                            playSound = false,
                            onClick = {
                                if (!selected) {
                                    FeedbackManager.dispatchUi(
                                        FeedbackEventKind.UI_FILTER_SELECT,
                                        id = "filter_${item.key}_${FeedbackManager.nextLocalId()}"
                                    )
                                }
                                onSelect(index)
                            }
                        )
                        .then(if (item.testTag.isNotBlank()) Modifier.testTag(item.testTag) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (item.reserveLeadingDot || item.leadingDotColor != null) {
                            val dotTint = when {
                                selected -> colors.onPrimary
                                else -> item.leadingDotColor ?: colors.secondary
                            }
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .graphicsLayer { alpha = dotAlpha }
                                    .clip(CircleShape)
                                    .background(dotTint)
                            )
                        }
                        // Constant FontWeight.SemiBold prevents any pixel-width shift on selection
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.sp
                            ),
                            color = fg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.reserveBadgeSlot) {
                            val badgeBg = if (selected) {
                                colors.onPrimary.copy(alpha = 0.22f)
                            } else {
                                colors.primary.copy(alpha = if (colors.isDark) 0.22f else 0.16f)
                            }
                            val badgeFg = if (selected) colors.onPrimary else colors.primary
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(18.dp)
                                    .graphicsLayer { alpha = badgeAlpha }
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(badgeBg)
                            ) {
                                Text(
                                    text = if (lastNonZeroBadge > 9) "9+" else lastNonZeroBadge.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ).withTabularDigits(),
                                    color = badgeFg,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tactile spring bounce click modifier.
 * Shares one [MutableInteractionSource] between visual press/focus states and [clickable],
 * renders scale + neutral Ink press overlay in GPU/Draw phases, and dispatches a single
 * commit feedback event on accepted activation (with zero audio/haptic on scroll cancel).
 */
fun Modifier.morganBounceClick(
    pressedScale: Float = 0.968f,
    haptic: Boolean = true,
    playSound: Boolean = true,
    enabled: Boolean = true,
    feedbackEvent: FeedbackEventKind? = null,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit
): Modifier = composed {
    val sharedSource = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by sharedSource.collectIsPressedAsState()
    val isFocused by sharedSource.collectIsFocusedAsState()
    val reducedMotion = LocalReducedMotion.current
    val colors = MorganTheme.colors

    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) tween(0) else if (isPressed) MorganMotion.ControlDownTween else MorganMotion.TactilePressSpring,
        label = "morgan_bounce_scale"
    )
    val pressAlphaState = animateFloatAsState(
        targetValue = if (isPressed && enabled) (if (colors.isDark) 0.06f else 0.05f) else 0f,
        animationSpec = if (reducedMotion) tween(0) else MorganMotion.ControlDownTween,
        label = "morgan_bounce_overlay"
    )
    val focusColor = colors.focus
    val inkColor = colors.textPrimary

    this
        .graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
        .drawWithContent {
            drawContent()
            val overlayAlpha = pressAlphaState.value
            if (overlayAlpha > 0.001f) {
                drawRect(color = inkColor.copy(alpha = overlayAlpha))
            }
            if (isFocused && enabled) {
                val strokePx = 2.dp.toPx()
                val gapPx = 2.dp.toPx()
                drawRoundRect(
                    color = focusColor,
                    topLeft = Offset(-gapPx, -gapPx),
                    size = Size(size.width + gapPx * 2f, size.height + gapPx * 2f),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    style = Stroke(width = strokePx)
                )
            }
        }
        .clickable(
            interactionSource = sharedSource,
            indication = null,
            enabled = enabled,
            onClick = {
                when {
                    feedbackEvent != null -> FeedbackManager.dispatchUi(feedbackEvent)
                    playSound -> FeedbackManager.playUiTap(haptic = haptic)
                    haptic -> FeedbackManager.playUiHapticOnly()
                }
                onClick()
            }
        )
}

/**
 * Combined click + long-click tactile modifier (for chat rows and cards).
 * Uses neutral Ink press overlay (Token R) + single commit feedback owner,
 * and suppresses short click when long press activates.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.morganBounceCombinedClick(
    pressedScale: Float = 1f,
    haptic: Boolean = false,
    playSound: Boolean = true,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val reducedMotion = LocalReducedMotion.current
    val colors = MorganTheme.colors

    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) tween(0) else MorganMotion.TactilePressSpring,
        label = "morgan_combined_bounce_scale"
    )
    val pressAlphaState = animateFloatAsState(
        targetValue = if (isPressed && enabled) (if (colors.isDark) 0.06f else 0.05f) else 0f,
        animationSpec = if (reducedMotion) tween(0) else if (isPressed) MorganMotion.RowOverlayFadeInTween else MorganMotion.RowOverlayFadeOutTween,
        label = "morgan_combined_overlay"
    )
    val focusColor = colors.focus
    val inkColor = colors.textPrimary

    this
        .graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
        .drawWithContent {
            drawContent()
            val overlayAlpha = pressAlphaState.value
            if (overlayAlpha > 0.001f) {
                drawRect(color = inkColor.copy(alpha = overlayAlpha))
            }
            if (isFocused && enabled) {
                val strokePx = 2.dp.toPx()
                drawRoundRect(
                    color = focusColor,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    style = Stroke(width = strokePx)
                )
            }
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                when {
                    playSound -> FeedbackManager.dispatchUi(FeedbackEventKind.UI_ROW_OPEN)
                    haptic -> FeedbackManager.playUiHapticOnly()
                }
                onClick()
            },
            onLongClick = onLongClick?.let { longHandler ->
                {
                    FeedbackManager.dispatchUi(FeedbackEventKind.UI_LONG_PRESS)
                    longHandler()
                }
            }
        )
}

/**
 * Pure GPU-layer press scale without overriding an existing clickable / Surface onClick.
 */
fun Modifier.morganPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.968f,
    enabled: Boolean = true
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = LocalReducedMotion.current
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) tween(0) else if (isPressed) MorganMotion.ControlDownTween else MorganMotion.TactilePressSpring,
        label = "morgan_press_scale"
    )
    this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Hardware-accelerated floating ❤️ burst for double-tap message reactions:
 * springs `0.3f -> 1.35f -> 1.0f` while drifting upward and fading out strictly inside `graphicsLayer`.
 */
@Composable
fun FloatingHeartBurst(
    burstTrigger: Int,
    modifier: Modifier = Modifier,
    emoji: String = "❤️",
    fontSizeSp: Float = 32f
) {
    val scaleAnim = remember { Animatable(0f) }
    val alphaAnim = remember { Animatable(0f) }
    val driftYAnim = remember { Animatable(0f) }

    LaunchedEffect(burstTrigger) {
        if (burstTrigger <= 0) return@LaunchedEffect
        scaleAnim.snapTo(0.3f)
        alphaAnim.snapTo(1f)
        driftYAnim.snapTo(0f)

        val driftJob = launch {
            driftYAnim.animateTo(
                targetValue = -54f,
                animationSpec = tween(durationMillis = 480)
            )
        }
        scaleAnim.animateTo(
            targetValue = 1.35f,
            animationSpec = MorganMotion.ReactionPopSpring
        )
        scaleAnim.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 100)
        )
        delay(120L)
        alphaAnim.animateTo(0f, tween(durationMillis = 190))
        driftJob.cancel()
        scaleAnim.snapTo(0f)
    }

    Text(
        text = emoji,
        fontSize = fontSizeSp.sp,
        modifier = modifier.graphicsLayer {
            val s = scaleAnim.value
            val a = alphaAnim.value
            scaleX = s
            scaleY = s
            alpha = a
            translationY = driftYAnim.value
        }
    )
}
