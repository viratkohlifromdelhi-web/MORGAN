package com.example.call

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/**
 * Activity-level incoming 1-on-1 DM call overlay.
 *
 * - Never mutates `activeChatId` until the user explicitly taps Accept.
 * - Masks caller name and avatar whenever [DmCallSession.isLockedChat] is true.
 * - Offers Decline, Accept Audio-Only, and Accept Video (for video calls).
 */
@Composable
fun DmIncomingCallOverlay(
    session: DmCallSession?,
    onDecline: (DmCallSession) -> Unit,
    onAcceptAudio: (DmCallSession) -> Unit,
    onAcceptVideo: (DmCallSession) -> Unit,
    modifier: Modifier = Modifier
) {
    val pulse = rememberInfiniteTransition(label = "incoming_call_pulse")
    val ringScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
        label = "ring_scale"
    )
    val ringAlpha by pulse.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
        label = "ring_alpha"
    )

    AnimatedVisibility(
        visible = session != null,
        enter = fadeIn(tween(180)) + slideInVertically { -it / 4 },
        exit = fadeOut(tween(160)) + slideOutVertically { -it / 4 },
        modifier = modifier
    ) {
        val active = session ?: return@AnimatedVisibility
        val isLocked = active.isLockedChat
        val displayTitle = if (isLocked) "Locked chat" else active.callerName.ifBlank { "Morgan Friend" }
        val subtitle = when {
            isLocked -> "Incoming call • Locked chat"
            active.isVideoCall -> "Incoming video call…"
            else -> "Incoming voice call…"
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0D1419), Color(0xFF090C10))
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("dm_incoming_call_overlay")
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(156.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .graphicsLayer {
                                scaleX = ringScale
                                scaleY = ringScale
                                alpha = ringAlpha
                            }
                            .border(3.dp, Color(0xFF10B981), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1E293B))
                            .border(2.5.dp, Color(0xFF10B981), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLocked) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Locked chat",
                                tint = Color(0xFFF5B041),
                                modifier = Modifier.size(44.dp)
                            )
                        } else if (active.callerPhotoUrl.isNotBlank()) {
                            AsyncImage(
                                model = active.callerPhotoUrl,
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = displayTitle.take(1).uppercase(),
                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 48.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallCircleAction(
                    label = "Decline",
                    background = Color(0xFFEF4444),
                    icon = Icons.Filled.CallEnd,
                    testTag = "incoming_call_decline",
                    onClick = { onDecline(active) }
                )
                CallCircleAction(
                    label = "Audio",
                    background = Color(0xFF0EA5E9),
                    icon = Icons.Filled.Call,
                    testTag = "incoming_call_accept_audio",
                    onClick = { onAcceptAudio(active) }
                )
                if (active.isVideoCall) {
                    CallCircleAction(
                        label = "Video",
                        background = Color(0xFF10B981),
                        icon = Icons.Filled.Videocam,
                        testTag = "incoming_call_accept_video",
                        onClick = { onAcceptVideo(active) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CallCircleAction(
    label: String,
    background: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(background)
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.86f)
        )
    }
}
