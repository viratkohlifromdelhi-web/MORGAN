package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.InAppBannerKind
import com.example.data.InAppNotificationBanner
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val BANNER_AUTO_DISMISS_MS = 4_800L

/**
 * Nothing OS Lucent-Glass floating heads-up notification capsule shown when a live message or
 * game invite arrives while the user is viewing another screen inside Morgan.
 *
 * Uses a strictly transparent outer container with zero boxy elevation shadow and GPU-only
 * `graphicsLayer` slide + fade + swipe-to-dismiss to stay jitter-free on mid-range devices.
 */
@Composable
fun MorganInAppNotificationBanner(
    banner: InAppNotificationBanner?,
    onOpen: (InAppNotificationBanner) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var retainedItem by remember { mutableStateOf(banner) }
    val visibilityProgress = remember { Animatable(if (banner != null) 1f else 0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var remainingDismissMs by remember { mutableLongStateOf(BANNER_AUTO_DISMISS_MS) }
    var timerStartedAtMs by remember { mutableLongStateOf(0L) }

    val slideTravelPx = with(density) { 88.dp.toPx() }
    val dismissThresholdPx = with(density) { 38.dp.toPx() }

    LaunchedEffect(banner?.id) {
        if (banner != null) {
            retainedItem = banner
            dragOffsetY = 0f
            isDragging = false
            remainingDismissMs = BANNER_AUTO_DISMISS_MS
            timerStartedAtMs = System.currentTimeMillis()
            visibilityProgress.snapTo(0f)
            visibilityProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 190, easing = MorganMotion.ArriveEasing)
            )
        } else if (retainedItem != null) {
            visibilityProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 155, easing = MorganMotion.ExitEasing)
            )
            dragOffsetY = 0f
            isDragging = false
            retainedItem = null
        }
    }

    val activeId = banner?.id
    LaunchedEffect(activeId, isDragging) {
        if (activeId == null) return@LaunchedEffect
        if (isDragging) {
            val elapsed = (System.currentTimeMillis() - timerStartedAtMs).coerceAtLeast(0L)
            remainingDismissMs = (remainingDismissMs - elapsed).coerceAtLeast(900L)
            return@LaunchedEffect
        }
        timerStartedAtMs = System.currentTimeMillis()
        delay(remainingDismissMs)
        onDismiss(activeId)
    }

    val item = retainedItem ?: return
    val progress = visibilityProgress.value
    if (banner == null && progress <= 0.002f) return

    val isLight = !colors.isDark
    val isNothing = colors.isNothing
    val isLudo = item.kind == InAppBannerKind.LUDO_INVITE
    val isSnakes = item.kind == InAppBannerKind.SNAKES_INVITE
    val isChess = item.kind == InAppBannerKind.CHESS_INVITE
    val isDots = item.kind == InAppBannerKind.DOTS_INVITE
    val isStrike = item.kind == InAppBannerKind.STRIKE_INVITE
    val isTicTacToe = item.kind == InAppBannerKind.TICTACTOE_INVITE
    val isGameInvite = isLudo || isSnakes || isChess || isDots || isStrike || isTicTacToe

    val accentStart = when {
        isTicTacToe -> Color(0xFFD71921)
        isStrike -> if (isLight) Color(0xFF15803D) else Color(0xFF4ADE80)
        isChess -> if (isLight) Color(0xFF9A6B16) else Color(0xFFE6B555)
        isDots -> if (isLight) Color(0xFFC5411A) else Color(0xFFE06B58)
        isSnakes -> if (isLight) Color(0xFF047857) else Color(0xFF34D399)
        isLudo -> if (isLight) Color(0xFFC2410C) else Color(0xFFF5B041)
        else -> colors.primary
    }
    val accentEnd = when {
        isTicTacToe -> if (isLight) Color(0xFF141416) else Color(0xFFF5F5F7)
        isStrike -> Color(0xFFF5B041)
        isChess -> Color(0xFFB57C2A)
        isDots -> Color(0xFFF29E6E)
        isSnakes -> Color(0xFFF5B041)
        isLudo -> Color(0xFFE86A33)
        isNothing -> colors.secondary
        else -> Color(0xFFF59E0B)
    }
    val cardBgStart = when {
        isNothing && isLight -> Color(0xE8F9F9F6) // frosted ceramic lucent glass
        isNothing -> Color(0xE8141418)
        isLight -> colors.surface.copy(alpha = 0.90f)
        else -> Color(0xE81D1917)
    }
    val cardBgEnd = when {
        isNothing && isLight -> Color(0xE0F0F0EA)
        isNothing -> Color(0xE20C0C0F)
        isLight -> colors.surfaceSubtle.copy(alpha = 0.88f)
        else -> Color(0xE2141110)
    }
    val titleColor = if (isLight) colors.textPrimary else Color(0xFFFFFDF9)
    val bodyColor = if (isLight) colors.textSecondary else Color(0xFFD6CCC2)
    val dismissTint = if (isLight) colors.textSecondary else Color(0xFF9E938A)
    val liveRingCutout = if (isLight) Color(0xFFF4F4EE) else Color(0xFF141418)
    val borderMidColor = when {
        isNothing && isLight -> colors.hairline.copy(alpha = 0.85f)
        isLight -> Color.Black.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.16f)
    }
    val gameEmblemBg = when {
        isLight && isTicTacToe -> listOf(Color(0xFFFCE9EA), Color(0xFFF3F3EE))
        isLight && (isSnakes || isStrike) -> listOf(Color(0xFFE3F5EC), Color(0xFFD1EDE0))
        isLight -> listOf(Color(0xFFF5EFE6), Color(0xFFEBE2D5))
        isTicTacToe -> listOf(Color(0xFF281214), Color(0xFF141416))
        isSnakes || isStrike -> listOf(Color(0xFF132A23), Color(0xFF0C1A16))
        else -> listOf(Color(0xFF2E2218), Color(0xFF1A1410))
    }
    val badgeTextColor = when {
        isLight && isTicTacToe -> Color(0xFFB31217)
        isLight && isChess -> Color(0xFF7C520C)
        isLight && isDots -> Color(0xFF9A2F11)
        isLight && (isSnakes || isStrike) -> Color(0xFF065F46)
        isLight && isLudo -> Color(0xFF9A3412)
        isLight && isNothing -> colors.secondary
        isLight -> colors.primary
        isTicTacToe -> Color(0xFFFF8A8F)
        isChess -> Color(0xFFF5D07A)
        isDots -> Color(0xFFFFA58A)
        isSnakes -> Color(0xFF6EE7B7)
        isLudo -> Color(0xFFF8C864)
        isNothing -> Color(0xFFF5F5F7)
        else -> Color(0xFFFFA57A)
    }

    val capsuleShape = remember(isNothing) {
        RoundedCornerShape(if (isNothing) 22.dp else 24.dp)
    }
    val borderBrush = remember(accentStart, accentEnd, borderMidColor, isLight) {
        Brush.linearGradient(
            listOf(
                accentStart.copy(alpha = if (isLight) 0.45f else 0.65f),
                borderMidColor,
                accentEnd.copy(alpha = if (isLight) 0.28f else 0.38f)
            )
        )
    }
    val cardBgBrush = remember(cardBgStart, cardBgEnd) {
        Brush.linearGradient(
            colors = listOf(cardBgStart, cardBgEnd),
            start = Offset(0f, 0f),
            end = Offset(600f, 200f)
        )
    }
    val topEdgeBrush = remember(accentStart, accentEnd) {
        Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                accentStart.copy(alpha = 0.62f),
                accentEnd.copy(alpha = 0.62f),
                Color.Transparent
            )
        )
    }
    val ringSweepBrush = remember(accentStart, accentEnd) {
        Brush.sweepGradient(listOf(accentStart, accentEnd, accentStart))
    }
    val gameEmblemBrush = remember(gameEmblemBg) {
        Brush.linearGradient(gameEmblemBg)
    }

    // Transparent outer wrapper: prevents any boxy surface or elevation halo behind rounded corners.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .graphicsLayer {
                val dragFade = (1f + (dragOffsetY / slideTravelPx) * 0.65f).coerceIn(0.25f, 1f)
                translationY = -(1f - progress) * slideTravelPx + dragOffsetY.coerceAtMost(0f)
                alpha = (progress * dragFade).coerceIn(0f, 1f)
            }
            .pointerInput(item.id) {
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetY = (dragOffsetY + dragAmount).coerceIn(-slideTravelPx, 0f)
                    },
                    onDragEnd = {
                        isDragging = false
                        if (dragOffsetY < -dismissThresholdPx) {
                            onDismiss(item.id)
                        } else {
                            scope.launch {
                                val start = dragOffsetY
                                androidx.compose.animation.core.animate(
                                    initialValue = start,
                                    targetValue = 0f,
                                    animationSpec = tween(140, easing = MorganMotion.ArriveEasing)
                                ) { value, _ -> dragOffsetY = value }
                            }
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        dragOffsetY = 0f
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .clip(capsuleShape)
                .background(cardBgBrush, capsuleShape)
                .border(width = 1.dp, brush = borderBrush, shape = capsuleShape)
                .drawBehind {
                    // Static luminous top-edge hairline accent (zero per-frame invalidation)
                    drawRoundRect(
                        brush = topEdgeBrush,
                        topLeft = Offset(size.width * 0.16f, 0f),
                        size = Size(size.width * 0.68f, 2.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        alpha = 0.85f
                    )
                }
                .clickable {
                    com.example.data.FeedbackManager.dispatchUi(
                        com.example.data.feedback.FeedbackEventKind.UI_ROW_OPEN,
                        id = "banner_open_${item.id}"
                    )
                    onOpen(item)
                }
                .testTag("in_app_notification_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 11.dp, end = 4.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Leading Avatar or Custom Game Emblem with crisp ring
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = ringSweepBrush,
                            radius = size.minDimension / 2f - 1.dp.toPx(),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }
                    if (isGameInvite) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(gameEmblemBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isTicTacToe -> Text(
                                    text = "✕○",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (isLight) Color(0xFF141416) else Color.White
                                )
                                isStrike -> Text(text = "⚽", fontSize = 18.sp)
                                isChess -> Text(text = "♟️", fontSize = 18.sp)
                                isDots -> Text(text = "✏️", fontSize = 18.sp)
                                isSnakes -> Text(text = "🐍", fontSize = 18.sp)
                                else -> Icon(
                                    imageVector = Icons.Rounded.Casino,
                                    contentDescription = stringResource(R.string.ludo_invite_badge_desc),
                                    tint = if (isLight) Color(0xFFB45309) else Color(0xFFF8C864),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    } else if (item.avatarUrl.startsWith("http", ignoreCase = true)) {
                        AsyncImage(
                            model = item.avatarUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        val initials = remember(item.title) {
                            item.title.trim()
                                .split(" ")
                                .filter { it.isNotBlank() }
                                .take(2)
                                .joinToString("") { it.first().uppercase() }
                                .ifBlank { "M" }
                        }
                        val avatarBrush = remember(accentStart, accentEnd) {
                            Brush.linearGradient(listOf(accentStart, accentEnd))
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(avatarBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                ),
                                color = if (isNothing && !isLight) Color(0xFF0B0B0D) else Color.White
                            )
                        }
                    }
                    // Static live dot (no continuous shimmer/pulse)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(liveRingCutout)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(if (isLudo) Color(0xFFF5B041) else Color(0xFF22C55E))
                    )
                }

                Spacer(modifier = Modifier.width(11.dp))

                // Title + Badge + 2-Line Preview
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            ),
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = accentStart.copy(alpha = if (isLight) 0.12f else 0.22f),
                            border = BorderStroke(
                                0.75.dp,
                                accentStart.copy(alpha = if (isLight) 0.34f else 0.52f)
                            )
                        ) {
                            Text(
                                text = item.badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = if (isGameInvite) GeistMonoFontFamily else GeistSansFontFamily,
                                    fontFeatureSettings = "tnum",
                                    letterSpacing = 0.4.sp
                                ),
                                color = badgeTextColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                    Text(
                        text = item.body,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp
                        ),
                        color = bodyColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Quick Open / Join Pill CTA
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(accentStart)
                        .clickable {
                            com.example.data.FeedbackManager.dispatchUi(
                                com.example.data.feedback.FeedbackEventKind.UI_ROW_OPEN,
                                id = "banner_cta_${item.id}"
                            )
                            onOpen(item)
                        }
                        .padding(horizontal = 12.dp)
                        .testTag("in_app_notification_cta")
                ) {
                    Text(
                        text = stringResource(
                            if (isGameInvite) R.string.notif_banner_join_cta else R.string.notif_banner_open_cta
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.5.sp
                        ),
                        color = when {
                            isGameInvite && !isLight -> Color(0xFF1A120B)
                            isGameInvite -> Color.White
                            else -> colors.onPrimary
                        }
                    )
                }

                IconButton(
                    onClick = {
                        com.example.data.FeedbackManager.dispatchUi(
                            com.example.data.feedback.FeedbackEventKind.UI_BACK_CLOSE,
                            id = "banner_dismiss_${item.id}"
                        )
                        onDismiss(item.id)
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("in_app_notification_dismiss")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.notif_banner_dismiss_desc),
                        tint = dismissTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
