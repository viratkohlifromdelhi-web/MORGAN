package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.example.data.ChatSchemaConstants
import com.example.data.MediaItem
import com.example.ui.theme.MorganTheme

/**
 * Compact WhatsApp-grade single media & multi-media collage renderer.
 * - Single photo/video: bounded width (~236dp), clamped aspect ratio (0.78f..1.45f), max height 275dp.
 * - 2 items: side-by-side (252dp x 176dp).
 * - 3 items: 1 tall left (224dp) + 2 stacked right.
 * - 4 items: 2x2 square grid (252dp x 252dp).
 * - 5+ items: 2x2 grid with dark scrim "+N" overlay on the 4th tile (N = total - 3).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WhatsAppMediaGrid(
    items: List<MediaItem>,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onItemLongClick: (() -> Unit)? = null,
    onItemDoubleClick: (() -> Unit)? = null,
    overlayFooter: (@Composable BoxScope.() -> Unit)? = null
) {
    if (items.isEmpty()) return
    val colors = MorganTheme.colors
    val outerShape = RoundedCornerShape(16.dp)
    val gap = 3.dp

    val containerWidthDp: Dp
    val containerHeightDp: Dp
    when (items.size) {
        1 -> {
            val single = items.first()
            val rawAspect = if (single.width > 0 && single.height > 0) {
                single.width.toFloat() / single.height.toFloat()
            } else if (single.isVideo) {
                1.33f
            } else {
                1.0f
            }
            val clampedAspect = rawAspect.coerceIn(0.75f, 1.5f)
            val widthF = 236f
            val heightF = (widthF / clampedAspect).coerceIn(160f, 300f)
            containerWidthDp = widthF.dp
            containerHeightDp = heightF.dp
        }
        2 -> {
            containerWidthDp = 252.dp
            containerHeightDp = 176.dp
        }
        3 -> {
            containerWidthDp = 252.dp
            containerHeightDp = 224.dp
        }
        else -> {
            containerWidthDp = 252.dp
            containerHeightDp = 252.dp
        }
    }

    Box(
        modifier = modifier
            .width(containerWidthDp)
            .height(containerHeightDp)
            .clip(outerShape)
            .background(colors.surfaceElevated)
    ) {
        when (items.size) {
            1 -> {
                MediaGridTile(
                    item = items.first(),
                    playCircleSize = 46.dp,
                    onClick = { onItemClick(0) },
                    onLongClick = onItemLongClick,
                    onDoubleClick = onItemDoubleClick,
                    modifier = Modifier.fillMaxSize()
                )
            }

            2 -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    MediaGridTile(
                        item = items[0],
                        playCircleSize = 36.dp,
                        onClick = { onItemClick(0) },
                        onLongClick = onItemLongClick,
                        onDoubleClick = onItemDoubleClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = 4.dp, bottomEnd = 4.dp))
                    )
                    MediaGridTile(
                        item = items[1],
                        playCircleSize = 36.dp,
                        onClick = { onItemClick(1) },
                        onLongClick = onItemLongClick,
                        onDoubleClick = onItemDoubleClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp))
                    )
                }
            }

            3 -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    MediaGridTile(
                        item = items[0],
                        playCircleSize = 38.dp,
                        onClick = { onItemClick(0) },
                        onLongClick = onItemLongClick,
                        onDoubleClick = onItemDoubleClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = 4.dp, bottomEnd = 4.dp))
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        MediaGridTile(
                            item = items[1],
                            playCircleSize = 32.dp,
                            onClick = { onItemClick(1) },
                            onLongClick = onItemLongClick,
                            onDoubleClick = onItemDoubleClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        )
                        MediaGridTile(
                            item = items[2],
                            playCircleSize = 32.dp,
                            onClick = { onItemClick(2) },
                            onLongClick = onItemLongClick,
                            onDoubleClick = onItemDoubleClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 4.dp, bottomEnd = 16.dp))
                        )
                    }
                }
            }

            else -> {
                val extraCount = (items.size - 3).coerceAtLeast(0)
                val showOverflowScrim = items.size >= 5
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        MediaGridTile(
                            item = items[0],
                            playCircleSize = 34.dp,
                            onClick = { onItemClick(0) },
                            onLongClick = onItemLongClick,
                            onDoubleClick = onItemDoubleClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        )
                        MediaGridTile(
                            item = items[1],
                            playCircleSize = 34.dp,
                            onClick = { onItemClick(1) },
                            onLongClick = onItemLongClick,
                            onDoubleClick = onItemDoubleClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        MediaGridTile(
                            item = items[2],
                            playCircleSize = 34.dp,
                            onClick = { onItemClick(2) },
                            onLongClick = onItemLongClick,
                            onDoubleClick = onItemDoubleClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 4.dp))
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 4.dp, bottomEnd = 16.dp))
                        ) {
                            MediaGridTile(
                                item = items[3],
                                playCircleSize = 34.dp,
                                hideVideoBadge = showOverflowScrim,
                                onClick = { onItemClick(3) },
                                onLongClick = onItemLongClick,
                                onDoubleClick = onItemDoubleClick,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (showOverflowScrim) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.58f))
                                        .combinedClickable(
                                            onClick = { onItemClick(3) },
                                            onDoubleClick = onItemDoubleClick,
                                            onLongClick = onItemLongClick
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "+$extraCount",
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 24.sp
                                        ),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom readability scrim + overlaid translucent dark timestamp pill directly on the image
        if (overlayFooter != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(42.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        content = overlayFooter
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridTile(
    item: MediaItem,
    playCircleSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    hideVideoBadge: Boolean = false
) {
    val context = LocalContext.current
    val isLocalVideo = item.isVideo && !item.url.startsWith("http", ignoreCase = true)
    // Low-bandwidth rule: NEVER auto-download full remote .mp4 files in the chat feed.
    // Only load lightweight JPEG thumbnails (or local URIs); remote videos without a thumbnail
    // render a sleek dark poster backdrop until the user taps Play.
    val previewUrl = if (item.isVideo) {
        item.thumbnailUrl.ifBlank { if (isLocalVideo) item.url else "" }
    } else {
        item.url
    }
    val needsLocalVideoFrameDecode = isLocalVideo && item.thumbnailUrl.isBlank()
    val request = remember(previewUrl, needsLocalVideoFrameDecode) {
        if (previewUrl.isBlank()) {
            null
        } else {
            MorganImageRequests.buildChatThumbnailRequest(
                context = context,
                url = previewUrl,
                maxPx = MorganImageRequests.CHAT_THUMB_MAX_PX,
                enableVideoFrameDecoder = needsLocalVideoFrameDecode
            )
        }
    }

    val colors = MorganTheme.colors
    Box(
        modifier = modifier
            .then(
                if (item.isVideo) {
                    Modifier.background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1F1916), Color(0xFF13100E))
                        )
                    )
                } else {
                    Modifier.background(colors.surfaceElevated)
                }
            )
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onDoubleClick,
                onLongClick = onLongClick
            )
    ) {
        if (request != null) {
            AsyncImage(
                model = request,
                imageLoader = rememberMorganGifImageLoader(),
                contentDescription = if (item.isVideo) "Video attachment" else "Photo attachment",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (item.isVideo && !hideVideoBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(playCircleSize)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(1.25.dp, Color.White.copy(alpha = 0.78f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(playCircleSize * 0.56f)
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.60f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = if (item.effectiveDurationSec > 0) {
                            ChatSchemaConstants.formatDuration(item.effectiveDurationSec)
                        } else {
                            "Video"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White
                    )
                }
            }
        }
    }
}
