package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.InAppBannerKind
import com.example.data.InAppNotificationBanner
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Obsidian-Glass floating heads-up notification capsule shown when a live message or Ludo invite
 * arrives while the user is actively viewing another screen inside Morgan.
 *
 * Features spring entrance from the status bar, live accent glow strip, circular avatar or Ludo
 * emblem, quick Open/Join action pill, swipe-up-to-dismiss, and automatic timeout.
 */
@Composable
fun MorganInAppNotificationBanner(
    banner: InAppNotificationBanner?,
    onOpen: (InAppNotificationBanner) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    var dragOffsetY by remember(banner?.id) { mutableFloatStateOf(0f) }
    var isDragging by remember(banner?.id) { mutableStateOf(false) }

    LaunchedEffect(banner?.id) {
        dragOffsetY = 0f
        isDragging = false
        if (banner != null) {
            var visibleMs = 0L
            while (visibleMs < 4_800L) {
                delay(100L)
                if (!isDragging) visibleMs += 100L
            }
            if (!isDragging) onDismiss(banner.id)
        }
    }

    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically(
            initialOffsetY = { -it - 24 },
            animationSpec = tween(175, easing = com.example.ui.theme.MorganMotion.ArriveEasing)
        ) + fadeIn(tween(140)),
        exit = slideOutVertically(
            targetOffsetY = { -it - 24 },
            animationSpec = tween(155, easing = com.example.ui.theme.MorganMotion.ExitEasing)
        ) + fadeOut(tween(130)),
        modifier = modifier
    ) {
        val retained = remember { androidx.compose.runtime.mutableStateOf(banner) }
        if (banner != null) androidx.compose.runtime.SideEffect { retained.value = banner }
        val item = banner ?: retained.value ?: return@AnimatedVisibility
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
            isNothing && isLight -> Color(0xFCFFFFFF)
            isNothing -> Color(0xF50E0E10)
            isLight -> colors.surface.copy(alpha = 0.98f)
            else -> Color(0xF51D1917)
        }
        val cardBgEnd = when {
            isNothing && isLight -> Color(0xFCF4F4F0)
            isNothing -> Color(0xF5070709)
            isLight -> colors.surfaceSubtle.copy(alpha = 0.98f)
            else -> Color(0xF5151210)
        }
        val titleColor = if (isLight) colors.textPrimary else Color(0xFFFFFDF9)
        val bodyColor = if (isLight) colors.textSecondary else Color(0xFFD6CCC2)
        val dismissTint = if (isLight) colors.textSecondary else Color(0xFF9E938A)
        val liveRingCutout = if (isLight) cardBgStart.copy(alpha = 1f) else Color(0xFF171311)
        val borderMidColor = when {
            isNothing && isLight -> colors.hairline
            isLight -> Color.Black.copy(alpha = 0.10f)
            else -> Color.White.copy(alpha = 0.14f)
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

        val borderBrush = remember(accentStart, accentEnd, borderMidColor, isLight) {
            Brush.linearGradient(
                listOf(
                    accentStart.copy(alpha = if (isLight) 0.55f else 0.75f),
                    borderMidColor,
                    accentEnd.copy(alpha = if (isLight) 0.35f else 0.45f)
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
                    accentStart.copy(alpha = 0.70f),
                    accentEnd.copy(alpha = 0.70f),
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

        val pulseTransition = rememberInfiniteTransition(label = "notif_pulse")
        val pulseAlpha = pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "notif_pulse_alpha"
        )

        Surface(
            shape = RoundedCornerShape(if (isNothing) 18.dp else 22.dp),
            color = Color.Transparent,
            shadowElevation = if (isNothing && !isLight) 0.dp else 10.dp,
            border = BorderStroke(width = 1.dp, brush = borderBrush),
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, dragOffsetY.coerceAtMost(0f).roundToInt()) }
                .pointerInput(item.id) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { _, dragAmount ->
                            isDragging = true
                            dragOffsetY = (dragOffsetY + dragAmount).coerceAtMost(0f)
                        },
                        onDragEnd = {
                            isDragging = false
                            if (dragOffsetY < -44.dp.toPx()) {
                                onDismiss(item.id)
                            } else {
                                dragOffsetY = 0f
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            dragOffsetY = 0f
                        }
                    )
                }
                .clip(RoundedCornerShape(if (isNothing) 18.dp else 22.dp))
                .background(cardBgBrush)
                .drawBehind {
                    // Luminous top-edge accent bar (cached brush modulated via alpha)
                    drawRoundRect(
                        brush = topEdgeBrush,
                        topLeft = Offset(size.width * 0.14f, 0f),
                        size = Size(size.width * 0.72f, 2.5.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        alpha = pulseAlpha.value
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
                // Leading Avatar or Custom Ludo Emblem with animated live ring
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = ringSweepBrush,
                            radius = size.minDimension / 2f - 1.dp.toPx(),
                            style = Stroke(width = 1.8.dp.toPx())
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
                            if (isTicTacToe) {
                                Text(
                                    text = "✕○",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (isLight) Color(0xFF141416) else Color.White
                                )
                            } else if (isStrike) {
                                Text(
                                    text = "⚽",
                                    fontSize = 18.sp
                                )
                            } else if (isChess) {
                                Text(
                                    text = "♟️",
                                    fontSize = 18.sp
                                )
                            } else if (isDots) {
                                Text(
                                    text = "✏️",
                                    fontSize = 18.sp
                                )
                            } else if (isSnakes) {
                                Text(
                                    text = "🐍",
                                    fontSize = 18.sp
                                )
                            } else {
                                Icon(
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
                        val initials = item.title.trim()
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercase() }
                            .ifBlank { "M" }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(accentStart, accentEnd))),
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
                    // Pulsing live dot
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(liveRingCutout)
                            .graphicsLayer { alpha = pulseAlpha.value }
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(
                                (if (isLudo) Color(0xFFF5B041) else Color(0xFF22C55E))
                                    .copy(alpha = 1f)
                            )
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
                            border = BorderStroke(0.75.dp, accentStart.copy(alpha = if (isLight) 0.36f else 0.55f))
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
                Surface(
                    onClick = {
                        com.example.data.FeedbackManager.dispatchUi(
                            com.example.data.feedback.FeedbackEventKind.UI_ROW_OPEN,
                            id = "banner_cta_${item.id}"
                        )
                        onOpen(item)
                    },
                    shape = RoundedCornerShape(100.dp),
                    color = accentStart,
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("in_app_notification_cta")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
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
