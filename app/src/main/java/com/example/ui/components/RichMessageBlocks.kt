package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.AudioPlaybackUiState
import com.example.data.ChatMessage
import com.example.data.ChatSchemaConstants
import com.example.data.MediaStorageService
import com.example.data.PollData
import com.example.ui.theme.MorganTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ImageMessageBlock(
    message: ChatMessage,
    isOwnMessage: Boolean,
    textColor: Color,
    onOpenLightbox: (String) -> Unit,
    onCopyCode: (String) -> Unit
) {
    val urls = message.resolvedImageUrls
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (urls.size) {
            0 -> Unit
            1 -> {
                SinglePhotoTile(
                    url = urls.first(),
                    contentDescription = message.text.ifBlank { "Shared image" },
                    isOwnMessage = isOwnMessage,
                    textColor = textColor,
                    onClick = { onOpenLightbox(urls.first()) },
                    modifier = Modifier
                        .width(236.dp)
                        .heightIn(min = 160.dp, max = 300.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .testTag("image_message_${message.id}")
                )
            }
            2 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("image_mosaic_${message.id}"),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    urls.forEach { url ->
                        SinglePhotoTile(
                            url = url,
                            contentDescription = "Shared photo",
                            isOwnMessage = isOwnMessage,
                            textColor = textColor,
                            onClick = { onOpenLightbox(url) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
            }
            3 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("image_mosaic_${message.id}"),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    SinglePhotoTile(
                        url = urls[0],
                        contentDescription = "Shared photo 1",
                        isOwnMessage = isOwnMessage,
                        textColor = textColor,
                        onClick = { onOpenLightbox(urls[0]) },
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SinglePhotoTile(
                            url = urls[1],
                            contentDescription = "Shared photo 2",
                            isOwnMessage = isOwnMessage,
                            textColor = textColor,
                            onClick = { onOpenLightbox(urls[1]) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                        )
                        SinglePhotoTile(
                            url = urls[2],
                            contentDescription = "Shared photo 3",
                            isOwnMessage = isOwnMessage,
                            textColor = textColor,
                            onClick = { onOpenLightbox(urls[2]) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
            }
            else -> {
                // 2x2 rounded collage grid with +N overflow badge if > 4
                val extraCount = (urls.size - 4).coerceAtLeast(0)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("image_mosaic_${message.id}"),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SinglePhotoTile(
                            url = urls[0],
                            contentDescription = "Shared photo 1",
                            isOwnMessage = isOwnMessage,
                            textColor = textColor,
                            onClick = { onOpenLightbox(urls[0]) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                        )
                        SinglePhotoTile(
                            url = urls[1],
                            contentDescription = "Shared photo 2",
                            isOwnMessage = isOwnMessage,
                            textColor = textColor,
                            onClick = { onOpenLightbox(urls[1]) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SinglePhotoTile(
                            url = urls[2],
                            contentDescription = "Shared photo 3",
                            isOwnMessage = isOwnMessage,
                            textColor = textColor,
                            onClick = { onOpenLightbox(urls[2]) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                        ) {
                            SinglePhotoTile(
                                url = urls[3],
                                contentDescription = "Shared photo 4",
                                isOwnMessage = isOwnMessage,
                                textColor = textColor,
                                onClick = { onOpenLightbox(urls[3]) },
                                modifier = Modifier.fillMaxSize()
                            )
                            if (extraCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.52f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "+$extraCount",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (message.text.isNotBlank() && message.text != "Doodle") {
            MarkdownMessageContent(
                text = message.text,
                isOwnMessage = isOwnMessage,
                textColor = textColor,
                onCopyCode = onCopyCode
            )
        }
    }
}

@Composable
private fun SinglePhotoTile(
    url: String,
    contentDescription: String,
    isOwnMessage: Boolean,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val placeholderColor = MorganTheme.colors.surfaceElevated
    Surface(
        color = placeholderColor,
        modifier = modifier.clickable(enabled = url.isNotBlank(), onClick = onClick)
    ) {
        MorganCachedImage(
            url = url,
            targetSizeDp = 240.dp,
            maxPxCap = MorganImageRequests.CHAT_THUMB_MAX_PX,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            fallback = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .heightIn(min = 140.dp)
                        .background(placeholderColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = "Loading image",
                        tint = textColor.copy(alpha = 0.45f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        )
    }
}

@Composable
fun VideoMessageBlock(
    message: ChatMessage,
    isOwnMessage: Boolean,
    textColor: Color,
    onPlayVideo: (String) -> Unit,
    onCopyCode: (String) -> Unit
) {
    val videoUrl = message.mediaUrl.orEmpty()
    val posterUrl = message.thumbnailUrl.orEmpty()
    val sizeLabel = ChatSchemaConstants.formatFileSize(message.fileSize)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0E1B18))
                .clickable(enabled = videoUrl.isNotBlank()) { onPlayVideo(videoUrl) }
                .testTag("video_message_${message.id}"),
            contentAlignment = Alignment.Center
        ) {
            if (posterUrl.isNotBlank()) {
                MorganCachedImage(
                    url = posterUrl,
                    targetSizeDp = 240.dp,
                    maxPxCap = MorganImageRequests.CHAT_THUMB_MAX_PX,
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(64.dp)
                )
            }

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.68f),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play video",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.64f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = "Video • $sizeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        if (message.text.isNotBlank()) {
            MarkdownMessageContent(
                text = message.text,
                isOwnMessage = isOwnMessage,
                textColor = textColor,
                onCopyCode = onCopyCode
            )
        }
    }
}

@Composable
fun AudioMessageBlock(
    message: ChatMessage,
    isOwnMessage: Boolean,
    textColor: Color,
    audioState: AudioPlaybackUiState,
    onTogglePlay: (String, String) -> Unit,
    onSeek: (String, Float) -> Unit,
    onCycleSpeed: (String) -> Unit
) {
    val isActive = audioState.activeMessageId == message.id
    val isPlaying = isActive && audioState.isPlaying
    val isBuffering = isActive && audioState.isBuffering
    val totalSec = ((message.durationSec ?: 0L).toInt()).coerceAtLeast(1)
    val durationMs = if (isActive && audioState.durationMs > 0) audioState.durationMs else totalSec * 1000
    val positionMs = if (isActive) audioState.positionMs else 0
    val progress = (positionMs.toFloat() / durationMs.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val displayTimeSec = if (isActive && positionMs > 0) positionMs / 1000 else totalSec
    val speedLabel = when (audioState.speed) {
        1.5f -> "1.5x"
        2.0f -> "2x"
        else -> "1x"
    }

    // Detect light outgoing bubbles (e.g. Noir Dark white sent bubble with dark ink text)
    // vs dark/saturated outgoing bubbles (e.g. Candy Light orange sent bubble with white text)
    val isLightBubble = textColor.luminance() < 0.5f
    val accentContainer = when {
        isOwnMessage && isLightBubble -> textColor
        isOwnMessage -> Color.White.copy(alpha = 0.24f)
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val accentContent = when {
        isOwnMessage && isLightBubble -> Color.White
        isOwnMessage -> Color.White
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val speedPillContainer = when {
        isOwnMessage && isLightBubble -> textColor.copy(alpha = 0.10f)
        isOwnMessage -> Color.White.copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val speedPillBorder = when {
        isOwnMessage && isLightBubble -> textColor.copy(alpha = 0.18f)
        isOwnMessage -> Color.White.copy(alpha = 0.26f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val speedPillContent = when {
        isOwnMessage && isLightBubble -> textColor
        isOwnMessage -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val activeBarColor = when {
        isOwnMessage && isLightBubble -> textColor
        isOwnMessage -> Color.White
        else -> MaterialTheme.colorScheme.primary
    }
    val inactiveBarColor = textColor.copy(alpha = 0.28f)

    // Deterministic natural-looking equalizer bars seeded by message.id
    val barHeights = remember(message.id) {
        val seed = abs(message.id.hashCode())
        List(26) { i ->
            val wave = sin((i * 0.72 + (seed % 11)).toDouble()).toFloat()
            val detail = ((seed / (i + 1) + i * 17) % 10) / 10f
            (0.28f + abs(wave) * 0.45f + detail * 0.25f).coerceIn(0.22f, 1.0f)
        }
    }

    val livePulse = if (isPlaying) {
        val pulseTransition = rememberInfiniteTransition(label = "voice_pulse")
        pulseTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(380, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_scale"
        )
    } else {
        null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag("audio_message_${message.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconButton(
            onClick = {
                val url = message.mediaUrl.orEmpty()
                if (url.isNotBlank()) onTogglePlay(message.id, url)
            },
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = accentContainer,
                contentColor = accentContent
            ),
            modifier = Modifier
                .size(44.dp)
                .testTag("audio_play_button_${message.id}")
        ) {
            if (isBuffering) {
                NothingMatrixLoader(
                    sizeDp = 18.dp,
                    tokens = com.example.ui.theme.nothingTokensFor(
                        com.example.ui.theme.MorganTheme.colors.isDark,
                        com.example.ui.theme.MorganTheme.appearanceStudio.accentMode
                    ).copy(
                        nothingRed = accentContent,
                        dotMatrixActive = accentContent,
                        dotMatrixInactive = accentContent.copy(alpha = 0.25f)
                    )
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Animated Equalizer Waveform with Tap & Drag Scrubbing
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .pointerInput(message.id, isActive) {
                        detectTapGestures { offset ->
                            val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            if (isActive) {
                                onSeek(message.id, fraction)
                            } else {
                                val url = message.mediaUrl.orEmpty()
                                if (url.isNotBlank()) onTogglePlay(message.id, url)
                            }
                        }
                    }
                    .pointerInput(message.id, isActive) {
                        if (!isActive) return@pointerInput
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val pointerId = down.id
                            var totalDx = 0f
                            var totalDy = 0f
                            var scrubbing = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) break
                                if (!scrubbing && change.isConsumed) return@awaitEachGesture
                                if (!scrubbing) {
                                    totalDx += change.position.x - change.previousPosition.x
                                    totalDy += change.position.y - change.previousPosition.y
                                    val absDx = kotlin.math.abs(totalDx)
                                    val absDy = kotlin.math.abs(totalDy)
                                    if (absDy >= touchSlop * 0.5f && absDy >= absDx * 0.8f) return@awaitEachGesture
                                    if (absDx > touchSlop * 1.35f && absDy < touchSlop * 0.75f && absDx > absDy * 2.2f) {
                                        scrubbing = true
                                        change.consume()
                                        val fraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        onSeek(message.id, fraction)
                                    }
                                } else {
                                    change.consume()
                                    val fraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    onSeek(message.id, fraction)
                                }
                            }
                        }
                    }
                    .testTag("audio_waveform_${message.id}")
            ) {
                val barCount = barHeights.size
                val slotWidth = size.width / barCount
                val barWidth = (slotWidth * 0.56f).coerceIn(3f, 8f)
                val activeCutoff = (progress * barCount).toInt()

                barHeights.forEachIndexed { idx, normalizedHeight ->
                    val isPlayed = idx <= activeCutoff && (isActive && positionMs > 0)
                    val isCurrentHead = isPlaying && idx == activeCutoff
                    val dynamicScale = if (isCurrentHead) livePulse?.value ?: 1f else 1f
                    val h = (size.height * normalizedHeight * dynamicScale).coerceIn(6f, size.height)
                    val top = (size.height - h) / 2f
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f

                    drawRoundRect(
                        color = if (isPlayed) activeBarColor else inactiveBarColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ChatSchemaConstants.formatDuration(displayTimeSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.85f)
                )
                Surface(
                    shape = CircleShape,
                    color = speedPillContainer,
                    border = BorderStroke(1.dp, speedPillBorder),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onCycleSpeed(message.id) }
                        .testTag("audio_speed_${message.id}")
                ) {
                    Text(
                        text = speedLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = speedPillContent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FileMessageBlock(
    message: ChatMessage,
    isOwnMessage: Boolean,
    textColor: Color
) {
    val context = LocalContext.current
    val fileUrl = message.mediaUrl.orEmpty()
    val name = message.fileName?.ifBlank { message.text } ?: message.text.ifBlank { "Document" }
    val sizeText = ChatSchemaConstants.formatFileSize(message.fileSize)

    val isLightBubble = textColor.luminance() < 0.5f
    val cardBg = when {
        isOwnMessage && isLightBubble -> Color.Black.copy(alpha = 0.06f)
        isOwnMessage -> Color.Black.copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val iconBg = when {
        isOwnMessage && isLightBubble -> textColor
        isOwnMessage -> Color.White.copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val iconTint = when {
        isOwnMessage -> Color.White
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val cardBorder = when {
        isOwnMessage && isLightBubble -> Color.Black.copy(alpha = 0.14f)
        isOwnMessage -> Color.White.copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = fileUrl.isNotBlank()) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(fileUrl))
                    context.startActivity(intent)
                }
            }
            .testTag("file_message_${message.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = "File attachment",
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = textColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$sizeText • Tap to download",
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.78f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "Download file",
                tint = textColor.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun PollMessageBlock(
    message: ChatMessage,
    poll: PollData,
    currentUserId: String,
    isOwnMessage: Boolean,
    textColor: Color,
    onToggleVote: (String, String) -> Unit,
    onViewVotes: () -> Unit = {}
) {
    val isLightBubble = textColor.luminance() < 0.5f
    val totalVotes = poll.totalVotes
    val subtitleColor = textColor.copy(alpha = 0.78f)
    val barFillColor = when {
        isOwnMessage && isLightBubble -> textColor.copy(alpha = 0.14f)
        isOwnMessage -> Color.White.copy(alpha = 0.24f)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
    }
    val optionBgColor = when {
        isOwnMessage && isLightBubble -> Color.Black.copy(alpha = 0.05f)
        isOwnMessage -> Color.Black.copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val optionBorderColor = when {
        isOwnMessage && isLightBubble -> Color.Black.copy(alpha = 0.16f)
        isOwnMessage -> Color.White.copy(alpha = 0.24f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("poll_message_${message.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Poll,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = poll.question,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = textColor
            )
        }

        Text(
            text = buildString {
                append(if (poll.allowMultiple) "Multiple choices allowed" else "Select one")
                append(" • ")
                append(if (totalVotes == 1) "1 vote" else "$totalVotes votes")
            },
            style = MaterialTheme.typography.labelSmall,
            color = subtitleColor
        )

        poll.options.forEach { option ->
            val hasVoted = currentUserId in option.votes
            val fraction = if (totalVotes > 0) option.votes.size.toFloat() / totalVotes.toFloat() else 0f
            val animatedFraction by animateFloatAsState(targetValue = fraction, label = "poll_bar")
            val percent = (fraction * 100f).roundToInt()

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = optionBgColor,
                border = BorderStroke(
                    width = if (hasVoted) 1.5.dp else 1.dp,
                    color = if (hasVoted) textColor else optionBorderColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleVote(message.id, option.id) }
                    .testTag("poll_option_${message.id}_${option.id}")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (animatedFraction > 0.005f) {
                                drawRect(
                                    color = barFillColor,
                                    size = Size(size.width * animatedFraction, size.height)
                                )
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (hasVoted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (hasVoted) "Voted" else "Not voted",
                            tint = if (hasVoted) textColor else subtitleColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = option.text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (hasVoted) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = subtitleColor
                        )
                    }
                }
            }
        }

        if (totalVotes > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onViewVotes)
                    .padding(vertical = 5.dp)
                    .testTag("poll_view_votes_${message.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "View votes ($totalVotes)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = textColor.copy(alpha = 0.92f)
                )
            }
        }
    }
}

@Composable
fun GifMessageBlock(
    message: ChatMessage,
    isOwnMessage: Boolean,
    textColor: Color,
    overlayFooter: (@Composable () -> Unit)? = null
) {
    val url = message.mediaUrl.orEmpty()
    if (url.startsWith("http://") || url.startsWith("https://")) {
        val gifLoader = rememberMorganGifImageLoader()
        val gifMeta = message.mediaItems.firstOrNull()
        val rawAspect = if (gifMeta != null && gifMeta.width > 0 && gifMeta.height > 0) {
            gifMeta.width.toFloat() / gifMeta.height.toFloat()
        } else {
            1.2f
        }
        val clampedAspect = rawAspect.coerceIn(0.7f, 1.55f)
        val tileWidth = 228.dp
        val tileHeight = (228f / clampedAspect).coerceIn(144f, 310f).dp
        val shape = RoundedCornerShape(18.dp)

        val context = LocalContext.current
        val density = LocalDensity.current
        val widthPx = remember(density, tileWidth) { with(density) { tileWidth.roundToPx() } }
        val heightPx = remember(density, tileHeight) { with(density) { tileHeight.roundToPx() } }
        val gifRequest = remember(context, url, widthPx, heightPx) {
            ImageRequest.Builder(context)
                .data(url)
                .size(widthPx, heightPx)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
        var isGifLoading by remember(url) { mutableStateOf(true) }

        Box(
            modifier = Modifier
                .width(tileWidth)
                .height(tileHeight)
                .clip(shape)
                .background(Color.Black.copy(alpha = 0.16f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                .testTag("gif_message_${message.id}")
        ) {
            if (isGifLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                )
            }
            AsyncImage(
                model = gifRequest,
                imageLoader = gifLoader,
                contentDescription = message.text.ifBlank { "Animated GIF" },
                contentScale = ContentScale.Crop,
                onSuccess = { isGifLoading = false },
                onError = { isGifLoading = false },
                modifier = Modifier.fillMaxSize()
            )

            // Crisp translucent GIF badge pill at TopStart
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "GIF",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = Color.White
                )
            }

            // Overlaid high-contrast timestamp (+ ✓✓ for outgoing) in dark scrim pill at BottomEnd
            if (overlayFooter != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 7.dp, vertical = 2.5.dp)
                ) {
                    overlayFooter()
                }
            }
        }
    } else {
        val kinetic = KineticStickerPack.resolveByUrl(url)
        if (kinetic != null) {
            KineticStickerCard(
                sticker = kinetic,
                compact = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gif_sticker_${message.id}")
            )
        } else {
            val builtIn = MediaStorageService.BUILT_IN_REACTIONS.firstOrNull { it.url == url }
            val emoji = builtIn?.emojiBadge ?: "✨"
            val title = builtIn?.title ?: message.text.ifBlank { "Reaction" }
            val gradient = if (isOwnMessage) {
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primaryContainer
                    )
                )
            } else {
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.primaryContainer
                    )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(gradient)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("gif_sticker_${message.id}"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = emoji,
                        fontSize = 44.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isOwnMessage) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}
