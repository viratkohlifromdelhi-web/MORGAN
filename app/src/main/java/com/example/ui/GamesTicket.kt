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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.example.ui.theme.DotGothicFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganBounceCombinedClick
import com.example.ui.theme.nothingTokensFor

/** A single entry to the arcade. The die settles once, with no idle draw loop. */
@Composable
internal fun GamesTicket(active: Boolean, onOpen: () -> Unit, onAdmin: (() -> Unit)?) {
    val c = MorganTheme.colors
    val dark = c.isDark
    val isNothing = c.isNothing
    val isNothingLight = isNothing && !dark
    val isNothingDark = isNothing && dark
    val nothingTokens = nothingTokensFor(dark)
    val cinematic = c.isCinematicTheme
    val quiet = LocalReducedMotion.current
    val turn = remember { Animatable(0f) }
    LaunchedEffect(quiet) {
        if (quiet) turn.snapTo(1f) else turn.animateTo(1f, tween(440, easing = FastOutSlowInEasing))
    }
    val ink = when {
        isNothingLight && active -> Color.White
        isNothingLight -> Color(0xFF3E3E44)
        isNothingDark && active -> Color(0xFF0D0D0F)
        isNothingDark -> Color(0xFFF5F5F7)
        cinematic -> c.canvas
        dark -> Color(0xFF302015)
        else -> Color(0xFFFFF6DB)
    }
    val pip = when {
        isNothingLight && active -> nothingTokens.dotMatrixActive
        isNothingLight -> nothingTokens.surfaceLow
        isNothingDark && active -> Color.White
        isNothingDark -> Color(0xFF141416)
        cinematic -> c.primary
        dark -> Color(0xFFFFE1A6)
        else -> Color(0xFF442D23)
    }
    val borderColor = when {
        isNothingLight && active -> nothingTokens.dotMatrixActive
        isNothingLight -> nothingTokens.hairline
        isNothingDark && active -> nothingTokens.dotMatrixActive
        isNothingDark -> Color(0xFF2A2A2E)
        dark -> Color.White.copy(alpha = 0.22f)
        else -> ink.copy(alpha = 0.22f)
    }
    val liveDotColor = if (isNothing) nothingTokens.nothingRed else ink
    val finish: Brush = remember(dark, active, isNothingLight, isNothingDark, cinematic, c.primary, c.secondary, nothingTokens) {
        when {
            isNothingLight && active -> SolidColor(nothingTokens.dotMatrixActive)
            isNothingLight -> SolidColor(nothingTokens.surfaceLow)
            isNothingDark && active -> SolidColor(nothingTokens.dotMatrixActive)
            isNothingDark -> SolidColor(Color(0xFF141416))
            active && dark -> Brush.linearGradient(listOf(Color(0xFFDEF6D9), Color(0xFF88D5B2)))
            active -> Brush.linearGradient(listOf(Color(0xFF225D50), Color(0xFF113B35)))
            cinematic -> Brush.linearGradient(listOf(c.secondary, c.primary))
            dark -> Brush.linearGradient(listOf(Color(0xFFFFEBC0), Color(0xFFE6AD73)))
            else -> Brush.linearGradient(listOf(Color(0xFF58382B), Color(0xFF271B1A)))
        }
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
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("header_ludo_button")
                .semantics(mergeDescendants = true) {
                    contentDescription = if (active) "Games, match in progress" else "Games"
                    role = Role.Button
                    selected = active
                }
                .clip(CircleShape)
                .morganBounceCombinedClick(
                    pressedScale = if (quiet) 1f else .95f,
                    playSound = true,
                    onClick = onOpen,
                    onLongClick = onAdmin
                )
        ) {
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .wrapContentWidth()
                    .clip(CircleShape)
                    .background(finish)
                    .border(1.dp, borderColor, CircleShape)
                    .padding(horizontal = if (compact) 12.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Canvas(Modifier.size(16.dp).graphicsLayer {
                    rotationZ = -12f - 96f * (1f - turn.value)
                }) {
                    drawRoundRect(ink, cornerRadius = CornerRadius(size.width * .24f))
                    for (i in 0..4) {
                        val x = if (i == 4) .5f else if (i % 2 == 0) .27f else .73f
                        val y = if (i == 4) .5f else if (i < 2) .27f else .73f
                        drawCircle(pip, size.width * .075f, Offset(x * size.width, y * size.height))
                    }
                }
                if (!compact) Text(
                    text = if (isNothing) "GAMES" else "Games",
                    color = ink,
                    fontFamily = if (isNothing) DotGothicFontFamily else MaterialTheme.typography.labelLarge.fontFamily,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = if (isNothing) 12.sp else 13.sp,
                        letterSpacing = if (isNothing) 0.8.sp else 0.sp,
                        fontWeight = if (isNothing) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                if (active) Box(Modifier.size(6.dp).background(liveDotColor, CircleShape))
            }
        }
    }
}
