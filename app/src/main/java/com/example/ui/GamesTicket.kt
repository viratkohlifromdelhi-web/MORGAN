package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganBounceCombinedClick

/** A single entry to the arcade. The die settles once, with no idle draw loop. */
@Composable
internal fun GamesTicket(active: Boolean, onOpen: () -> Unit, onAdmin: (() -> Unit)?) {
    val c = MorganTheme.colors
    val dark = c.isDark
    val cinematic = c.isCinematicTheme
    val quiet = LocalReducedMotion.current
    val turn = remember { Animatable(0f) }
    LaunchedEffect(quiet) {
        if (quiet) turn.snapTo(1f) else turn.animateTo(1f, tween(440, easing = FastOutSlowInEasing))
    }
    val ink = if (cinematic) c.canvas else if (dark) Color(0xFF302015) else Color(0xFFFFF6DB)
    val finish = remember(dark, active, cinematic, c.primary, c.secondary) {
        Brush.linearGradient(when {
            active && dark -> listOf(Color(0xFFDEF6D9), Color(0xFF88D5B2))
            active -> listOf(Color(0xFF225D50), Color(0xFF113B35))
            cinematic -> listOf(c.secondary, c.primary)
            dark -> listOf(Color(0xFFFFEBC0), Color(0xFFE6AD73))
            else -> listOf(Color(0xFF58382B), Color(0xFF271B1A))
        })
    }
    val compact = LocalDensity.current.fontScale > 1.5f
    val system = LocalViewConfiguration.current
    val hold = remember(system) {
        object : ViewConfiguration by system {
            override val longPressTimeoutMillis: Long = 1500L
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides if (onAdmin == null) system else hold) {
        Box(
            modifier = Modifier
                .testTag("header_ludo_button")
                .semantics(mergeDescendants = true) {
                    contentDescription = if (active) "Games, match in progress" else "Games"
                    role = Role.Button
                    selected = active
                }
                .heightIn(min = 48.dp)
                .wrapContentWidth()
                .clip(CircleShape)
                .morganBounceCombinedClick(
                    pressedScale = if (quiet) 1f else .95f,
                    playSound = true,
                    onClick = onOpen,
                    onLongClick = onAdmin
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .wrapContentWidth()
                    .clip(CircleShape)
                    .background(finish)
                    .border(1.dp, if (cinematic) c.textPrimary.copy(alpha = 0.20f) else if (dark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f), CircleShape)
                    .padding(horizontal = if (compact) 12.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Canvas(Modifier.size(16.dp).graphicsLayer {
                    rotationZ = -12f - 96f * (1f - turn.value)
                }) {
                    drawRoundRect(ink, cornerRadius = CornerRadius(size.width * .24f))
                    val pip = if (cinematic) c.primary else if (dark) c.secondary else c.surfaceElevated
                    for (i in 0..4) {
                        val x = if (i == 4) .5f else if (i % 2 == 0) .27f else .73f
                        val y = if (i == 4) .5f else if (i < 2) .27f else .73f
                        drawCircle(pip, size.width * .075f, Offset(x * size.width, y * size.height))
                    }
                }
                if (!compact) Text(
                    text = "Games",
                    color = ink,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                if (active) Box(Modifier.size(6.dp).background(ink, CircleShape))
            }
        }
    }
}
