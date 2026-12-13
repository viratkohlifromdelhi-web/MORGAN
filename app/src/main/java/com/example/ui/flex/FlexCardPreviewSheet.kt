package com.example.ui.flex

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.FeedbackManager
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganBounceClick
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Interactive Story Flex Card Preview Sheet (9:16 WYSIWYG 1080x1920 preview).
 *
 * Lets users switch between 4 Neo-Brutalist palettes, toggle their @handle in the footer,
 * download directly to Pictures/Morgan via MediaStore, post straight to Instagram Stories,
 * or share to WhatsApp Status / any installed app via the system share sheet.
 */
@Composable
fun FlexCardPreviewSheet(
    data: FlexCardData,
    onDismiss: () -> Unit,
    initialPalette: FlexCardPalette = FlexCardPalette.ACID_PAPER
) {
    val context = LocalContext.current
    val colors = MorganTheme.colors
    val scope = rememberCoroutineScope()

    var selectedPalette by remember(data) { mutableStateOf(initialPalette) }
    var showUsername by remember(data) { mutableStateOf(data.playerHandle.isNotBlank()) }
    var renderedBitmap by remember(data, selectedPalette, showUsername) { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember(data, selectedPalette, showUsername) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var savedSuccess by remember { mutableStateOf(false) }
    var isSharingStory by remember { mutableStateOf(false) }

    LaunchedEffect(data, selectedPalette, showUsername) {
        isRendering = true
        val bmp = runCatching {
            FlexCardRenderer.renderToBitmap(
                context = context,
                data = data,
                palette = selectedPalette,
                showUsername = showUsername
            )
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
        if (bmp != null) {
            renderedBitmap = bmp
        }
        isRendering = false
    }

    LaunchedEffect(savedSuccess) {
        if (savedSuccess) {
            delay(2_200L)
            savedSuccess = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("flex_card_preview_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Drag Pill
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.hairline)
                    )

                    // Header Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Story Flex Card",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 19.sp
                                ),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "1080×1920 HD · Instagram Story & WhatsApp Status",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.hairline, CircleShape)
                                .morganBounceClick(pressedScale = 0.90f, onClick = onDismiss)
                                .testTag("flex_card_close_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close Flex Card Preview",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Live 9:16 WYSIWYG Story Card Preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 420.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(selectedPalette.canvasBg),
                            border = BorderStroke(1.5.dp, colors.hairline.copy(alpha = 0.9f)),
                            shadowElevation = 14.dp,
                            modifier = Modifier
                                .aspectRatio(9f / 16f)
                                .testTag("flex_card_preview_canvas")
                        ) {
                            Crossfade(
                                targetState = renderedBitmap,
                                animationSpec = tween(durationMillis = 190),
                                label = "flex_card_bitmap_crossfade"
                            ) { bmp ->
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Neo-Brutalist Flex Card Preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = colors.primary,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (isRendering && renderedBitmap != null) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(14.dp)
                                )
                            }
                        }
                    }

                    // Palette Swatches + Show @handle Toggle Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlexCardPalette.entries.forEach { palette ->
                            val selected = palette == selectedPalette
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceElevated,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) colors.primary else colors.hairline
                                ),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .morganBounceClick(pressedScale = 0.93f) {
                                        FeedbackManager.playUiTap()
                                        selectedPalette = palette
                                    }
                                    .testTag("flex_palette_${palette.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // Dual-tone Neo-Brutalist color swatch dot
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(palette.canvasBg))
                                            .border(1.5.dp, Color(palette.border), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(palette.heroFill))
                                        )
                                    }
                                    Text(
                                        text = palette.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp
                                        ),
                                        color = if (selected) colors.primary else colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (data.playerHandle.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (showUsername) colors.secondary.copy(alpha = 0.16f) else colors.surfaceElevated,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (showUsername) colors.secondary else colors.hairline
                                ),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .morganBounceClick(pressedScale = 0.93f) {
                                        FeedbackManager.playUiTap()
                                        showUsername = !showUsername
                                    }
                                    .testTag("flex_toggle_handle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (showUsername) "@handle ✓" else "Show @handle",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        ),
                                        color = if (showUsername) colors.secondary else colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // 3 Crisp Bottom Action Buttons: Save PNG, IG Story, Share
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Save PNG (Gallery MediaStore)
                        val emerald = Color(0xFF22C55E)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (savedSuccess) emerald.copy(alpha = 0.16f) else colors.surfaceElevated,
                            border = BorderStroke(
                                width = 1.25.dp,
                                color = if (savedSuccess) emerald else colors.hairline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .morganBounceClick(pressedScale = 0.94f) {
                                    if (isRendering) return@morganBounceClick
                                    val bmp = renderedBitmap ?: return@morganBounceClick
                                    if (isSaving) return@morganBounceClick
                                    FeedbackManager.playUiTap()
                                    isSaving = true
                                    scope.launch {
                                        val res = FlexCardShareHelper.saveToGallery(context, bmp)
                                        isSaving = false
                                        if (res.isSuccess) {
                                            savedSuccess = true
                                            Toast.makeText(
                                                context,
                                                "Saved to Pictures/Morgan ✓",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Could not save PNG",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                                .testTag("flex_save_png_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AnimatedContent(
                                    targetState = savedSuccess,
                                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                                    label = "flex_save_state"
                                ) { isSaved ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSaved) Icons.Rounded.Check else Icons.Rounded.Download,
                                            contentDescription = "Save PNG to Gallery",
                                            tint = if (isSaved) emerald else colors.textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isSaved) "Saved ✓" else "Save PNG",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp
                                            ),
                                            color = if (isSaved) emerald else colors.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // 2. IG Story (Primary CTA -> Direct ADD_TO_STORY intent)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.primary,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .morganBounceClick(pressedScale = 0.94f) {
                                    if (isRendering) return@morganBounceClick
                                    val bmp = renderedBitmap ?: return@morganBounceClick
                                    if (isSharingStory) return@morganBounceClick
                                    FeedbackManager.playUiTap()
                                    isSharingStory = true
                                    scope.launch {
                                        val outcome = FlexCardShareHelper.shareToInstagramStory(context, bmp)
                                        isSharingStory = false
                                        when (outcome) {
                                            StoryShareOutcome.LAUNCHED_INSTAGRAM_STORY -> Unit
                                            StoryShareOutcome.FALLBACK_SYSTEM_SHEET -> {
                                                Toast.makeText(
                                                    context,
                                                    "Instagram not installed — opening Share Sheet",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            StoryShareOutcome.FAILED -> {
                                                Toast.makeText(
                                                    context,
                                                    "Unable to share right now",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                }
                                .testTag("flex_ig_story_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoCamera,
                                    contentDescription = "Share to Instagram Story",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = "IG Story",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }

                        // 3. Universal Share Button (WhatsApp Status, Telegram, X, Snapchat)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.25.dp, colors.hairline),
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .morganBounceClick(pressedScale = 0.92f) {
                                    if (isRendering) return@morganBounceClick
                                    val bmp = renderedBitmap ?: return@morganBounceClick
                                    FeedbackManager.playUiTap()
                                    scope.launch {
                                        val ok = FlexCardShareHelper.shareViaSystemSheet(context, bmp)
                                        if (!ok) {
                                            Toast.makeText(
                                                context,
                                                "No share app available",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                                .testTag("flex_system_share_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share Flex Card via System Sheet",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reusable editorial Neo-Brutalist-inspired trigger pill button for launching [FlexCardPreviewSheet]
 * from Post-Match summaries (Chess, Ludo, Snakes & Ladders, Dots & Boxes) and Profile.
 */
@Composable
fun FlexCardActionButton(
    text: String = "Share Flex Card",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = MorganTheme.colors
    val accentBg = Color(0xFFC8FF2E)
    val accentInk = Color(0xFF0D0D0D)

    Surface(
        shape = RoundedCornerShape(if (compact) 999.dp else 16.dp),
        color = if (compact) {
            if (colors.isDark) Color(0xFF282E18) else Color(0xFFEFFCC2)
        } else {
            accentBg
        },
        border = BorderStroke(
            width = if (compact) 1.dp else 1.8.dp,
            color = if (compact) Color(0xFF9AC718).copy(alpha = 0.7f) else accentInk
        ),
        shadowElevation = if (compact) 0.dp else 4.dp,
        modifier = modifier
            .height(if (compact) 36.dp else 48.dp)
            .clip(RoundedCornerShape(if (compact) 999.dp else 16.dp))
            .morganBounceClick(pressedScale = 0.94f) {
                FeedbackManager.playUiTap()
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 11.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = text,
                tint = if (compact) {
                    if (colors.isDark) Color(0xFFD4FF4D) else Color(0xFF425900)
                } else {
                    accentInk
                },
                modifier = Modifier.size(if (compact) 15.dp else 18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (compact) 12.sp else 14.sp,
                    letterSpacing = 0.2.sp
                ),
                color = if (compact) {
                    if (colors.isDark) Color(0xFFE6FF8A) else Color(0xFF283600)
                } else {
                    accentInk
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
