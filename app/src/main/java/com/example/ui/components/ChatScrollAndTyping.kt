package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.withTabularDigits

/**
 * Exposes the un-overridden system `touchSlop` (in px) inside [ProvideGentleVerticalScrollSlop]
 * so horizontal child gestures (swipe-to-reply, seekbars, parallax headers) preserve full
 * system slop and never steal gentle vertical drags.
 */
val LocalSystemTouchSlopPx = staticCompositionLocalOf<Float?> { null }

/**
 * Lowers `touchSlop` strictly for wrapped vertical scrollable feeds (`LazyColumn`, `verticalScroll`,
 * `LazyVerticalGrid`) to ~42% of system slop (clamped to `3.dp..4.5.dp`) while keeping a slightly
 * safer long-press timeout (`>= 480ms`). Outer `HorizontalPager` and horizontal child gestures
 * that read [LocalSystemTouchSlopPx] keep full system slop.
 */
@Composable
fun ProvideGentleVerticalScrollSlop(content: @Composable () -> Unit) {
    val system = LocalViewConfiguration.current
    val baseSystemSlop = LocalSystemTouchSlopPx.current ?: system.touchSlop
    val density = LocalDensity.current
    val gentleConfig = remember(system, baseSystemSlop, density) {
        val minSlopPx = with(density) { 3.dp.toPx() }
        val maxSlopPx = with(density) { 4.5.dp.toPx() }
        val tunedSlop = minOf(system.touchSlop, (baseSystemSlop * 0.42f).coerceIn(minSlopPx, maxSlopPx))
        val tunedLongPressMs = maxOf(system.longPressTimeoutMillis, 480L)
        object : ViewConfiguration by system {
            override val touchSlop: Float = tunedSlop
            override val longPressTimeoutMillis: Long = tunedLongPressMs
        }
    }
    CompositionLocalProvider(
        LocalSystemTouchSlopPx provides baseSystemSlop,
        LocalViewConfiguration provides gentleConfig,
        content = content
    )
}

/**
 * Pixel-accurate distance from the true bottom (index 0, offset 0) for a
 * `reverseLayout = true` [LazyListState].
 *
 * Avoids naive `firstVisibleItemIndex == 0` / `lastVisibleIndex == lastIndex`
 * checks that misreport tall messages, media bubbles, or typing/upload headers.
 */
fun LazyListState.distanceFromBottomPxReversed(): Int {
    val info = layoutInfo
    if (info.totalItemsCount <= 0) return 0
    val firstIndex = firstVisibleItemIndex
    if (firstIndex == 0) return firstVisibleItemScrollOffset.coerceAtLeast(0)
    val item0 = info.visibleItemsInfo.firstOrNull { it.index == 0 }
    if (item0 != null) {
        return (info.viewportStartOffset - item0.offset).coerceAtLeast(0)
    }
    return Int.MAX_VALUE
}

/**
 * Returns true if the item with [itemKey] is visible inside the viewport with at least
 * half of its measured height currently on screen.
 */
fun LazyListState.isItemHalfVisible(itemKey: Any): Boolean {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.key == itemKey } ?: return false
    if (item.size <= 0) return false
    val visibleStart = maxOf(item.offset, info.viewportStartOffset)
    val visibleEnd = minOf(item.offset + item.size, info.viewportEndOffset)
    val visiblePx = (visibleEnd - visibleStart).coerceAtLeast(0)
    return visiblePx >= (item.size / 2)
}

/**
 * Single shared true-bottom scroll helper for `reverseLayout = true` chat feeds.
 *
 * Waits a frame so newly inserted/resized bubbles (tall text, images, game invites)
 * are laid out, scrolls to `(0, 0)`, then waits one more frame to settle any residual
 * dynamic-height offset.
 */
suspend fun LazyListState.scrollToTrueBottomReversed(
    animated: Boolean,
    quietMotion: Boolean = false,
    cancelOngoing: Boolean = false,
    shouldAbort: () -> Boolean = { false }
) {
    if (layoutInfo.totalItemsCount <= 0 || shouldAbort() || (!cancelOngoing && isScrollInProgress)) return
    if (animated && !quietMotion) {
        if (firstVisibleItemIndex > 18) {
            scrollToItem(index = 18, scrollOffset = 0)
        }
        if (shouldAbort()) return
        animateScrollToItem(index = 0, scrollOffset = 0)
    } else {
        scrollToItem(index = 0, scrollOffset = 0)
    }
    if (!animated &&
        !shouldAbort() &&
        layoutInfo.totalItemsCount > 0 &&
        (firstVisibleItemIndex != 0 || firstVisibleItemScrollOffset != 0) &&
        !isScrollInProgress
    ) {
        withFrameNanos { }
        if (!shouldAbort() && !isScrollInProgress &&
            (firstVisibleItemIndex != 0 || firstVisibleItemScrollOffset != 0)
        ) {
            scrollToItem(index = 0, scrollOffset = 0)
        }
    }
}

@Immutable
data class UnreadMessagePreview(
    val senderName: String = "",
    val snippet: String = ""
)

fun formatUnreadPreviewLabel(preview: UnreadMessagePreview?, unreadCount: Int): String {
    if (preview == null) {
        return if (unreadCount <= 1) "New message" else "$unreadCount new messages"
    }
    val handle = preview.senderName.trim().removePrefix("@").take(14)
    val cleanSnippet = preview.snippet.replace('\n', ' ').trim().take(28)
    return when {
        handle.isNotBlank() && cleanSnippet.isNotBlank() -> "@$handle: $cleanSnippet"
        cleanSnippet.isNotBlank() -> cleanSnippet
        handle.isNotBlank() -> "@$handle sent a message"
        else -> if (unreadCount <= 1) "New message" else "$unreadCount new messages"
    }
}

@Immutable
data class DockedTypingMember(
    val id: String,
    val name: String,
    val photoUrl: String = ""
)

fun formatDockedTypingLabel(members: List<DockedTypingMember>): String {
    if (members.isEmpty()) return ""
    val names = members.map { m ->
        m.name.trim().ifBlank { "Someone" }.substringBefore(" ").removePrefix("@").take(14)
    }
    return when (names.size) {
        1 -> "@${names[0]} is typing..."
        2 -> "@${names[0]}, @${names[1]} are typing..."
        else -> "${names.size} people typing..."
    }
}

/**
 * Ultra-compact, bare typing indicator (dots + tiny subtle optional label) floating transparently
 * over the chat feed canvas with zero rectangular slab, card, border, shadow, or layout jump.
 *
 * Uses `graphicsLayer` alpha/translation animation so appearing/disappearing never shifts the
 * `LazyColumn` viewport or flashes behind newly sent messages.
 */
@Composable
fun DockedTypingIndicatorPill(
    visible: Boolean,
    members: List<DockedTypingMember>,
    labelOverride: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "docked_typing_indicator_pill"
) {
    val colors = MorganTheme.colors
    if (colors.isNothing) {
        NothingGlyphTypingPill(
            visible = visible,
            members = members,
            labelOverride = labelOverride,
            onClick = onClick,
            modifier = modifier,
            testTag = testTag
        )
        return
    }
    val rawLabel = labelOverride?.takeIf { it.isNotBlank() } ?: formatDockedTypingLabel(members)
    val retainedLabel = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(rawLabel) }
    if (rawLabel.isNotBlank()) {
        retainedLabel.value = rawLabel
    }
    val displayLabel = if (rawLabel.isNotBlank()) rawLabel else retainedLabel.value
    val isShown = visible && displayLabel.isNotBlank()
    val alphaAnim by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isShown) 1f else 0f,
        animationSpec = tween(durationMillis = if (isShown) 150 else 120),
        label = "bare_typing_alpha"
    )
    if (!isShown && alphaAnim <= 0.01f) return

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .graphicsLayer {
                alpha = alphaAnim
                translationY = (1f - alphaAnim) * 4.dp.toPx()
            }
            .clip(CircleShape)
            .then(
                if (isShown) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        AnimatedDockedTypingDots(dotColor = colors.textSecondary.copy(alpha = 0.9f))
        Text(
            text = displayLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = com.example.ui.theme.GeistSansFontFamily,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = colors.textSecondary.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 190.dp)
        )
    }
}

@Composable
private fun AnimatedDockedTypingDots(dotColor: Color) {
    val transition = rememberInfiniteTransition(label = "docked_typing_wave")
    val d0 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, delayMillis = 0, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "docked_dot_0"
    )
    val d1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, delayMillis = 150, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "docked_dot_1"
    )
    val d2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, delayMillis = 300, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "docked_dot_2"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp)
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer { translationY = (-2.6f * d0).dp.toPx() }
                .size(5.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = 0.48f + 0.52f * d0))
        )
        Box(
            modifier = Modifier
                .graphicsLayer { translationY = (-2.6f * d1).dp.toPx() }
                .size(5.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = 0.48f + 0.52f * d1))
        )
        Box(
            modifier = Modifier
                .graphicsLayer { translationY = (-2.6f * d2).dp.toPx() }
                .size(5.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = 0.48f + 0.52f * d2))
        )
    }
}

/**
 * Floating scroll-to-bottom (`↓`) button with top-right unread count badge and optional
 * compact clickable new-message preview pill (`"@name: hi..."`).
 */
@Composable
fun ScrollToBottomActionCluster(
    visible: Boolean,
    unreadCount: Int,
    unreadPreview: UnreadMessagePreview?,
    containerColor: Color,
    borderColor: Color,
    iconTint: Color,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fabTestTag: String = "scroll_to_bottom_fab",
    badgeTestTag: String = "unread_count_badge",
    previewPillTestTag: String = "new_message_preview_pill"
) {
    val colors = MorganTheme.colors
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.86f, animationSpec = tween(160)),
        exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.86f, animationSpec = tween(120)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = unreadCount > 0,
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.9f),
                exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.9f)
            ) {
                Surface(
                    onClick = onClick,
                    shape = RoundedCornerShape(999.dp),
                    color = containerColor,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(previewPillTestTag)
                ) {
                    Text(
                        text = formatUnreadPreviewLabel(unreadPreview, unreadCount),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 180.dp)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            Box(contentAlignment = Alignment.Center) {
                Surface(
                    onClick = onClick,
                    shape = CircleShape,
                    color = containerColor,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = 6.dp,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(42.dp)
                        .testTag(fabTestTag)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = contentDescription,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (unreadCount > 0) {
                    val badgeText = when {
                        unreadCount > 99 -> "99+"
                        unreadCount > 9 -> "$unreadCount"
                        else -> unreadCount.toString()
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.primary,
                        border = BorderStroke(1.5.dp, containerColor),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 3.dp, y = (-3).dp)
                            .testTag(badgeTestTag)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ).withTabularDigits(),
                            color = colors.onPrimary,
                            modifier = Modifier.padding(horizontal = 5.5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}
