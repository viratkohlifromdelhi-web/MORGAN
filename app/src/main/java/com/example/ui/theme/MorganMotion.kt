package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Unified hardware-accelerated spring-physics motion language across Morgan.
 * All scale/translation/alpha/indicator animations are strictly deferred to
 * `Modifier.graphicsLayer {}`, `Modifier.drawBehind {}`, or `Modifier.offset { IntOffset(...) }`
 * so Compose never re-runs Composition or layout reflow on animation frames.
 */
object MorganMotion {
    /** Crisp tactile press-down and release rebound for buttons, pills, tiles, and rows. */
    val TactilePressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.62f,
        stiffness = 900f
    )

    /** Gentle, velvety spring for sliding pill bases across bottom nav, upper filter tabs, and segmented controls. */
    val GentleDeckSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.80f,
        stiffness = 380f
    )

    /** GPU-only directional alpha & translationX spring for Keep-Alive pre-mounted root tab layers. */
    val GentleTabLayerSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.84f,
        stiffness = 420f
    )

    /** Subtle directional glide spring for bottom-tab content transitions (zero layout resize). */
    val GentleContentSlideSpring: SpringSpec<IntOffset> = spring(
        dampingRatio = 0.86f,
        stiffness = 460f
    )

    /** Smooth zero-overshoot spring for full-screen push/pop panels (Chat, Admin, Group Info, Contact Profile). */
    val GentlePanelPushSpring: SpringSpec<IntOffset> = spring(
        dampingRatio = 0.88f,
        stiffness = 480f
    )

    /** Fast, zero-overshoot glide for screen push/pop transitions and overlays. */
    val SnappyPanelSpring: SpringSpec<IntOffset> = GentlePanelPushSpring

    /** Crisp GPU-only directional micro-glide spring for upper filter list switches. */
    val GentleFilterGlideSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = 500f
    )

    /** Smooth vertical spring for in-chat Live Voice banners. */
    val GentleBannerExpandSpring: SpringSpec<IntSize> = spring(
        dampingRatio = 0.82f,
        stiffness = 420f
    )

    /** Smooth horizontal pill spring for Bottom Nav & Rail active indicator glides. */
    val TabIndicatorSpring: SpringSpec<Dp> = spring(
        dampingRatio = 0.80f,
        stiffness = 380f
    )

    /** Elastic pop spring for double-tap hearts, reaction chips, legal chess dots, and captured boxes. */
    val ReactionPopSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.52f,
        stiffness = 680f
    )

    /** Weighty physical spring for 3D dice landings, pawn hops, ladder climbs, and ink line snaps. */
    val GamePhysicsSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.68f,
        stiffness = 420f
    )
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
    prewarmDelayMs: Long = 350L,
    perTabStaggerMs: Long = 90L,
    slideDistance: Dp = 16.dp,
    content: @Composable (tabIndex: Int) -> Unit
) {
    val safeSelected = selectedIndex.coerceIn(0, (tabCount - 1).coerceAtLeast(0))
    val mountedTabs = remember(tabCount) {
        mutableStateListOf<Boolean>().apply {
            repeat(tabCount) { idx -> add(idx == safeSelected || idx == 0) }
        }
    }
    var previousSelected by remember { mutableIntStateOf(safeSelected) }
    var transitionDirection by remember { mutableIntStateOf(1) }

    // On-demand override: tapping any tab before idle pre-warm completes mounts it immediately
    if (safeSelected in mountedTabs.indices && !mountedTabs[safeSelected]) {
        mountedTabs[safeSelected] = true
    }
    if (safeSelected != previousSelected) {
        transitionDirection = if (safeSelected > previousSelected) 1 else -1
        previousSelected = safeSelected
    }

    // Gentle post-first-frame-idle staggered pre-mount (350ms after idle, 90ms between tabs)
    LaunchedEffect(tabCount, prewarmDelayMs) {
        com.example.ui.awaitFirstFrameAndIdle()
        delay(prewarmDelayMs)
        for (idx in 0 until tabCount) {
            if (idx in mountedTabs.indices && !mountedTabs[idx]) {
                mountedTabs[idx] = true
                // Yield frame + gentle 90ms breathing room so there is never a single CPU spike
                withFrameNanos { }
                delay(perTabStaggerMs)
            }
        }
    }

    val slideDistancePx = with(LocalDensity.current) { slideDistance.toPx() }

    Box(modifier = modifier.fillMaxSize()) {
        for (idx in 0 until tabCount) {
            if (idx in mountedTabs.indices && mountedTabs[idx]) {
                key(idx) {
                    val isSelected = idx == safeSelected
                    val targetOffsetPx = when {
                        isSelected -> 0f
                        idx < safeSelected -> -slideDistancePx * 0.65f
                        else -> slideDistancePx * 0.65f
                    }
                    val alphaState: State<Float> = animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0f,
                        animationSpec = MorganMotion.GentleTabLayerSpring,
                        label = "keep_alive_tab_alpha_$idx"
                    )
                    val offsetPxState: State<Float> = animateFloatAsState(
                        targetValue = targetOffsetPx,
                        animationSpec = MorganMotion.GentleTabLayerSpring,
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
    val testTag: String = ""
)

/**
 * Horizontally scrollable filter pill bar with a GPU-only `drawBehind` [MorganMotion.GentleDeckSpring]
 * (or 1:1 finger-tracked [pagerProgressProvider]) terracotta capsule sliding cleanly behind
 * constant-weight labels over subtle hairline pill tracks.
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

    val activeFill = colors.primary
    val unselectedFill = if (colors.isDark) Color(0xFF1F1B18) else Color(0xFFEFE7DA)
    val unselectedBorder = if (colors.isDark) Color(0x1AFFFFFF) else Color(0x14000000)

    Row(
        modifier = modifier
            .horizontalScroll(scrollState)
            .padding(contentPadding)
            .drawSlidingPillBase(
                state = deckState,
                selectedIndex = safeSelected,
                indicatorColor = activeFill,
                cornerRadius = 999.dp,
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
                targetValue = when {
                    selected -> Color(0xFFFFF8F2)
                    colors.isDark -> Color(0xFFC9BEB2)
                    else -> Color(0xFF52473E)
                },
                animationSpec = tween(durationMillis = 180),
                label = "sliding_filter_fg_${item.key}"
            )
            Box(
                modifier = Modifier
                    .measureSlidingPillTab(deckState, index)
                    .height(pillHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .morganBounceClick(
                        pressedScale = 0.96f,
                        playSound = true,
                        onClick = { onSelect(index) }
                    )
                    .then(if (item.testTag.isNotBlank()) Modifier.testTag(item.testTag) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.leadingDotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color(0xFFFFF8F2) else item.leadingDotColor)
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
                }
            }
        }
    }
}

/**
 * Tactile spring bounce click modifier.
 * Animates scale strictly in the Draw/GPU `graphicsLayer` phase (zero composition overhead).
 */
fun Modifier.morganBounceClick(
    pressedScale: Float = 0.94f,
    haptic: Boolean = true,
    playSound: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = MorganMotion.TactilePressSpring,
        label = "morgan_bounce_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                if (haptic) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                if (playSound) {
                    FeedbackManager.playUiTap()
                }
                onClick()
            }
        )
}

/**
 * Combined click + long-click tactile spring bounce modifier (for chat rows and cards).
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.morganBounceCombinedClick(
    pressedScale: Float = 0.985f,
    haptic: Boolean = false,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = MorganMotion.TactilePressSpring,
        label = "morgan_combined_bounce_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                if (haptic) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
            onLongClick = onLongClick
        )
}

/**
 * Pure GPU-layer press scale without overriding an existing clickable / Surface onClick.
 */
fun Modifier.morganPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.94f,
    enabled: Boolean = true
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = MorganMotion.TactilePressSpring,
        label = "morgan_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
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
