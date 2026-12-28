package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.theme.MorganTheme
import kotlin.math.roundToInt

@Composable
fun rememberShimmerModifier(): Modifier {
    val colors = MorganTheme.colors
    val transition = rememberInfiniteTransition(label = "morgan_shimmer")
    val translate = transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val base = if (colors.isDark) colors.surface else colors.surfaceElevated
    val highlight = if (colors.isDark) colors.surfaceElevated else colors.surface
    val colorsList = remember(base, highlight) { listOf(base, highlight, base) }
    return remember(translate, colorsList) {
        val gradient = Brush.linearGradient(colorsList, Offset.Zero, Offset(280f, 180f))
        Modifier.drawBehind {
            val x = translate.value
            translate(left = x) { drawRect(gradient, topLeft = Offset(-x, 0f), size = size) }
        }
    }
}

@Composable
fun ChatListSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerModifier()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active friends rail shimmer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            repeat(5) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(MorganSquircleShape)
                            .then(brush)
                    )
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(10.dp)
                            .clip(CircleShape)
                            .then(brush)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // De-boxed chat rows shimmer
        repeat(6) { idx ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(MorganSquircleShape)
                        .then(brush)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (idx % 2 == 0) 0.46f else 0.36f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .then(brush)
                        )
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(11.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .then(brush)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 3 == 0) 0.78f else 0.62f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(brush)
                    )
                }
            }
        }
    }
}

@Composable
fun WorldDirectorySkeleton(modifier: Modifier = Modifier) {
    val colors = MorganTheme.colors
    val brush = rememberShimmerModifier()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(5) { idx ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(MorganSquircleShape)
                                .then(brush)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (idx % 2 == 0) 0.52f else 0.42f)
                                    .height(15.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .then(brush)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.32f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(brush)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(brush)
                    )
                }
            }
        }
    }
}

@Composable
fun MessageFeedSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerModifier()
    val items = listOf(
        Triple(false, 0.62f, 54.dp),
        Triple(false, 0.44f, 40.dp),
        Triple(true, 0.58f, 48.dp),
        Triple(false, 0.72f, 64.dp),
        Triple(true, 0.48f, 44.dp),
        Triple(true, 0.66f, 56.dp)
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { (isOwn, widthFraction, heightDp) ->
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = if (isOwn) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(widthFraction)
                        .height(heightDp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 20.dp,
                                topEnd = 20.dp,
                                bottomStart = if (isOwn) 20.dp else 6.dp,
                                bottomEnd = if (isOwn) 6.dp else 20.dp
                            )
                        )
                        .then(brush)
                )
            }
        }
    }
}

@Composable
fun UploadingMediaBubble(
    previewUri: Uri?,
    progress: Float,
    statusLabel: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    failedError: String? = null,
    onRetry: (() -> Unit)? = null
) {
    val colors = MorganTheme.colors
    val isFailed = !failedError.isNullOrBlank()
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
            color = if (isFailed) colors.dangerContainer else colors.primary,
            modifier = Modifier
                .width(232.dp)
                .testTag("uploading_media_bubble")
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewUri != null) {
                        AsyncImage(
                            model = previewUri,
                            contentDescription = "Uploading media preview",
                            contentScale = ContentScale.Crop,
                            alpha = 0.72f,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            tint = colors.onPrimary.copy(alpha = 0.45f),
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    // Lightweight zero-blur frosted scrim overlay (budget-GPU friendly)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = if (isFailed) {
                                        listOf(
                                            Color.Black.copy(alpha = 0.62f),
                                            Color.Black.copy(alpha = 0.48f),
                                            Color.Black.copy(alpha = 0.68f)
                                        )
                                    } else {
                                        listOf(
                                            Color.White.copy(alpha = 0.14f),
                                            Color.Black.copy(alpha = 0.34f),
                                            Color.Black.copy(alpha = 0.56f)
                                        )
                                    }
                                )
                            )
                    )

                    if (isFailed) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            if (onRetry != null) {
                                Surface(
                                    onClick = onRetry,
                                    shape = CircleShape,
                                    color = colors.primary,
                                    modifier = Modifier.testTag("retry_media_upload_pill")
                                ) {
                                    Text(
                                        text = "Retry upload",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.onPrimary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                            Surface(
                                onClick = onCancel,
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier.testTag("dismiss_failed_upload_button")
                            ) {
                                Text(
                                    text = "Dismiss",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.56f),
                                modifier = Modifier.fillMaxSize()
                            ) {}
                            val clampedProg = progress.coerceIn(0.05f, 1f)
                            androidx.compose.foundation.Canvas(modifier = Modifier.size(56.dp)) {
                                val strokePx = 3.5.dp.toPx()
                                val inset = strokePx / 2f
                                val arcSize = androidx.compose.ui.geometry.Size(size.width - strokePx, size.height - strokePx)
                                drawArc(
                                    color = colors.onPrimary.copy(alpha = 0.28f),
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokePx)
                                )
                                drawArc(
                                    color = colors.onPrimary,
                                    startAngle = -90f,
                                    sweepAngle = 360f * clampedProg,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                                        width = strokePx,
                                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                                    )
                                )
                            }
                            IconButton(
                                onClick = onCancel,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("cancel_upload_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cancel upload",
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = "${(progress * 100f).roundToInt()}% • $statusLabel",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = colors.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (isFailed) {
                    Text(
                        text = failedError ?: "Upload paused — check signal and tap Retry",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textPrimary,
                        maxLines = 2,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp)
                    )
                }
            }
        }
    }
}
