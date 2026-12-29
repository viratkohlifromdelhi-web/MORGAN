package com.example.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.net.Uri
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.ChatSchemaConstants
import com.example.data.GifItem
import com.example.ui.theme.MorganTheme

private val ShareSheetBackground: Color @Composable get() = com.example.ui.theme.MorganTheme.colors.surface
private val ShareSheetCardSurface: Color @Composable get() = com.example.ui.theme.MorganTheme.colors.surfaceElevated
private val ShareSheetBorder: Color @Composable get() = com.example.ui.theme.MorganTheme.colors.hairline
private val ShareSheetGalleryAccent = Color.hsl(199f, 0.92f, 0.60f)
private val ShareSheetGalleryIcon = Color.hsl(199f, 0.95f, 0.74f)
private val ShareSheetCameraAccent = Color.hsl(158f, 0.64f, 0.52f)
private val ShareSheetCameraIcon = Color.hsl(156f, 0.72f, 0.67f)
private val ShareSheetRecordAccent = Color.hsl(27f, 0.96f, 0.61f)
private val ShareSheetVideoAccent = Color.hsl(255f, 0.92f, 0.76f)
private val ShareSheetFileAccent = Color.hsl(43f, 0.96f, 0.56f)
private val ShareSheetPollAccent = Color.hsl(158f, 0.64f, 0.52f)
private val ShareSheetDoodleAccent = Color.hsl(329f, 0.86f, 0.70f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentPickerSheet(
    onDismiss: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit,
    onPickFile: () -> Unit,
    onCreatePoll: () -> Unit,
    onOpenDoodle: () -> Unit,
    onTakePhoto: () -> Unit = {},
    onRecordVideo: () -> Unit = {}
) {
    val colors = MorganTheme.colors
    val isLight = !colors.isDark
    val sheetBg = if (isLight || colors.isNothing) colors.surface else ShareSheetBackground
    val cardBg = if (isLight || colors.isNothing) colors.surfaceElevated else ShareSheetCardSurface
    val borderColor = if (isLight || colors.isNothing) colors.hairline else ShareSheetBorder
    val primaryInk = if (isLight || colors.isNothing) colors.textPrimary else Color.White
    val handleColor = if (isLight || colors.isNothing) colors.textSecondary.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.22f)
    val closeBtnBg = if (isLight || colors.isNothing) colors.surfaceSubtle else Color.White.copy(alpha = 0.08f)
    val closeBtnTint = if (isLight || colors.isNothing) colors.textPrimary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.85f)
    val secondaryInk = if (isLight || colors.isNothing) colors.textSecondary else Color.White.copy(alpha = 0.65f)
    val galleryIcon = if (isLight) Color(0xFF0284C7) else ShareSheetGalleryIcon
    val cameraIcon = if (isLight) Color(0xFF059669) else ShareSheetCameraIcon
    val recordAccent = if (isLight) Color(0xFFEA580C) else ShareSheetRecordAccent
    val videoAccent = if (isLight) Color(0xFF7C3AED) else ShareSheetVideoAccent
    val fileAccent = if (isLight) Color(0xFFB45309) else ShareSheetFileAccent
    val pollAccent = if (isLight) Color(0xFF059669) else ShareSheetPollAccent
    val doodleAccent = if (isLight) Color(0xFFDB2777) else ShareSheetDoodleAccent

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = primaryInk,
        tonalElevation = 0.dp,
        shape = sheetShape,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .clip(sheetShape)
                .background(sheetBg)
                .border(BorderStroke(1.dp, borderColor), sheetShape)
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
                .testTag("share_in_chat_sheet")
        ) {
            // Centered drag handle pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(handleColor)
                )
            }

            // Crisp header row: "Share in Chat" + subtle 32.dp circular close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.attach_sheet_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    ),
                    color = primaryInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, radius = 20.dp, color = primaryInk)
                        ) {
                            com.example.data.FeedbackManager.playUiTap()
                            onDismiss()
                        }
                        .testTag("attach_sheet_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(closeBtnBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_desc),
                            tint = closeBtnTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tier 1: Primary Media Hero Row (Gallery + Camera)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShareHeroActionCard(
                    title = "Gallery",
                    subtitle = "Photos & clips",
                    icon = Icons.Rounded.Image,
                    badgeTint = (if (isLight) galleryIcon else ShareSheetGalleryAccent).copy(alpha = 0.16f),
                    iconTint = galleryIcon,
                    cardBg = cardBg,
                    borderColor = borderColor,
                    primaryInk = primaryInk,
                    secondaryInk = secondaryInk,
                    testTag = "attach_option_photo",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        com.example.data.FeedbackManager.playUiTap()
                        onDismiss()
                        onPickPhoto()
                    }
                )
                ShareHeroActionCard(
                    title = "Camera",
                    subtitle = "Take photo",
                    icon = Icons.Rounded.PhotoCamera,
                    badgeTint = (if (isLight) cameraIcon else ShareSheetCameraAccent).copy(alpha = 0.16f),
                    iconTint = cameraIcon,
                    cardBg = cardBg,
                    borderColor = borderColor,
                    primaryInk = primaryInk,
                    secondaryInk = secondaryInk,
                    testTag = "attach_option_take_photo",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        com.example.data.FeedbackManager.playUiTap()
                        onDismiss()
                        onTakePhoto()
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Tier 2: Balanced 5-Action Quick Row (Record, Video, File, Poll, Doodle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareQuickActionTile(
                    label = "Record",
                    icon = Icons.Rounded.Videocam,
                    accent = recordAccent,
                    cardBg = cardBg,
                    labelColor = primaryInk.copy(alpha = 0.88f),
                    testTag = "attach_option_record_video",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        com.example.data.FeedbackManager.playUiTap()
                        onDismiss()
                        onRecordVideo()
                    }
                )
                ShareQuickActionTile(
                    label = "Video",
                    icon = Icons.Rounded.VideoLibrary,
                    accent = videoAccent,
                    cardBg = cardBg,
                    labelColor = primaryInk.copy(alpha = 0.88f),
                    testTag = "attach_option_video",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        com.example.data.FeedbackManager.playUiTap()
                        onDismiss()
                        onPickVideo()
                    }
                )
                ShareQuickActionTile(
                    label = "File",
                    icon = Icons.Rounded.AttachFile,
                    accent = fileAccent,
                    cardBg = cardBg,
                    labelColor = primaryInk.copy(alpha = 0.88f),
                    testTag = "attach_option_file",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        com.example.data.FeedbackManager.playUiTap()
                        onDismiss()
                        onPickFile()
                    }
                )
                ShareQuickActionTile(
                    label = "Poll",
                    icon = Icons.Rounded.Poll,
                    accent = pollAccent,
                    cardBg = cardBg,
                    labelColor = primaryInk.copy(alpha = 0.88f),
                    testTag = "attach_option_poll",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        com.example.data.FeedbackManager.playUiTap()
                        onDismiss()
                        onCreatePoll()
                    }
                )
                ShareQuickActionTile(
                    label = "Doodle",
                    icon = Icons.Rounded.Brush,
                    accent = doodleAccent,
                    cardBg = cardBg,
                    labelColor = primaryInk.copy(alpha = 0.88f),
                    testTag = "attach_option_doodle",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        com.example.data.FeedbackManager.playUiTap()
                        onDismiss()
                        onOpenDoodle()
                    }
                )
            }
        }
    }
}

@Composable
private fun ShareHeroActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeTint: Color,
    iconTint: Color,
    cardBg: Color,
    borderColor: Color,
    primaryInk: Color,
    secondaryInk: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "share_hero_scale"
    )
    val cardShape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .height(66.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(cardBg)
            .border(BorderStroke(1.dp, borderColor), cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = iconTint),
                onClick = onClick
            )
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(badgeTint),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(21.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 18.sp
                ),
                color = primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                ),
                color = secondaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ShareQuickActionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    cardBg: Color,
    labelColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "share_quick_scale"
    )
    val tileShape = RoundedCornerShape(16.dp)
    val hitShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(hitShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accent),
                onClick = onClick
            )
            .padding(vertical = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(tileShape)
                .background(cardBg)
                .background(accent.copy(alpha = 0.14f))
                .border(BorderStroke(1.dp, accent.copy(alpha = 0.22f)), tileShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 14.sp
            ),
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePollModalSheet(
    onDismiss: () -> Unit,
    onCreatePoll: (question: String, options: List<String>, allowMultiple: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var allowMultiple by remember { mutableStateOf(false) }

    val validOptionsCount = options.count { it.isNotBlank() }
    val canSubmit = question.isNotBlank() && validOptionsCount >= 2

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.poll_modal_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close_desc))
                }
            }

            OutlinedTextField(
                value = question,
                onValueChange = { if (it.length <= ChatSchemaConstants.MAX_POLL_QUESTION_LENGTH) question = it },
                label = { Text(stringResource(R.string.poll_question_label)) },
                placeholder = { Text(stringResource(R.string.poll_question_placeholder)) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poll_question_input")
            )

            options.forEachIndexed { idx, value ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { if (it.length <= 100) options[idx] = it },
                        label = { Text("Option ${idx + 1}") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("poll_option_input_$idx")
                    )
                    if (options.size > 2) {
                        IconButton(
                            onClick = { options.removeAt(idx) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove option",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (options.size < 6) {
                TextButton(
                    onClick = { options.add("") },
                    modifier = Modifier.testTag("poll_add_option_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.poll_add_option))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.poll_allow_multiple),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                com.example.ui.components.NothingToggleSwitch(
                    checked = allowMultiple,
                    onCheckedChange = { allowMultiple = it },
                    useRedAccent = com.example.ui.theme.MorganTheme.colors.isNothing,
                    modifier = Modifier.testTag("poll_allow_multiple_switch")
                )
            }

            Button(
                onClick = { onCreatePoll(question, options.toList(), allowMultiple) },
                enabled = canSubmit,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("create_poll_submit")
            ) {
                Text(stringResource(R.string.poll_create_button))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifPickerModalSheet(
    state: GifPickerState,
    onDismiss: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onSelectGif: (GifItem) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .heightIn(max = 560.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.gif_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close_desc))
                }
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChanged,
                placeholder = { Text(stringResource(R.string.gif_search_placeholder)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gif_search_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (state.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    com.example.ui.components.NothingMatrixLoader(sizeDp = 28.dp)
                }
            } else if (state.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.gif_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.items, key = { it.id }, contentType = { "gif_tile" }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectGif(item) }
                                .testTag("gif_item_${item.id}")
                        ) {
                            if (item.url.startsWith("http")) {
                                SubcomposeAsyncImage(
                                    model = item.url,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(text = item.emojiBadge.ifBlank { "✨" }, fontSize = 30.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class DoodleStroke(
    val points: List<Offset>,
    val color: Color,
    val widthPx: Float
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoodlePadModalSheet(
    onDismiss: () -> Unit,
    onSendDoodle: (Bitmap) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canvasBg = Color.hsl(38f, 0.44f, 0.96f)
    val palette = remember {
        listOf(
            Color.hsl(165f, 0.73f, 0.20f), // Deep Emerald
            Color.hsl(144f, 0.08f, 0.13f), // Ink Charcoal
            Color.hsl(16f, 0.60f, 0.49f), // Warm Terracotta
            Color.hsl(217f, 0.62f, 0.41f), // Cobalt
            Color.hsl(39f, 0.71f, 0.50f), // Ochre Gold
            canvasBg           // Eraser
        )
    }

    var selectedColorIndex by remember { mutableIntStateOf(0) }
    var brushWidth by remember { mutableFloatStateOf(10f) }
    val strokes = remember { mutableStateListOf<DoodleStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize(800, 600)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.doodle_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo stroke")
                }
                IconButton(
                    onClick = { strokes.clear() },
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = "Clear canvas")
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close_desc))
                }
            }

            // Drawing Canvas
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = canvasBg,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(selectedColorIndex, brushWidth) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    activePoints = listOf(offset)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activePoints = activePoints + change.position
                                },
                                onDragEnd = {
                                    if (activePoints.isNotEmpty()) {
                                        strokes.add(
                                            DoodleStroke(
                                                points = activePoints,
                                                color = palette[selectedColorIndex],
                                                widthPx = if (selectedColorIndex == palette.lastIndex) brushWidth * 2.2f else brushWidth
                                            )
                                        )
                                    }
                                    activePoints = emptyList()
                                },
                                onDragCancel = { activePoints = emptyList() }
                            )
                        }
                        .testTag("doodle_canvas")
                ) {
                    val drawSingleStroke = { pts: List<Offset>, color: Color, width: Float ->
                        if (pts.size == 1) {
                            drawCircle(color = color, radius = width / 2f, center = pts.first())
                        } else if (pts.size > 1) {
                            val path = Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                for (i in 1 until pts.size) {
                                    lineTo(pts[i].x, pts[i].y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    strokes.forEach { stroke ->
                        drawSingleStroke(stroke.points, stroke.color, stroke.widthPx)
                    }
                    if (activePoints.isNotEmpty()) {
                        val width = if (selectedColorIndex == palette.lastIndex) brushWidth * 2.2f else brushWidth
                        drawSingleStroke(activePoints, palette[selectedColorIndex], width)
                    }
                }
            }

            // Color swatches & eraser
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    palette.forEachIndexed { idx, color ->
                        val isEraser = idx == palette.lastIndex
                        val selected = idx == selectedColorIndex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { selectedColorIndex = idx }
                                .testTag("doodle_color_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isEraser) {
                                Text(
                                    text = "E",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.hsl(0f, 0f, 0.26f)
                                )
                            }
                        }
                    }
                }
            }

            // Brush sizes
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Fine" to 6f, "Medium" to 12f, "Bold" to 22f).forEach { (label, width) ->
                    FilterChip(
                        selected = brushWidth == width,
                        onClick = { brushWidth = width },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = {
                    val bmp = renderDoodleToBitmap(
                        width = canvasSize.width.coerceAtLeast(600),
                        height = canvasSize.height.coerceAtLeast(450),
                        bgColor = canvasBg,
                        strokes = strokes.toList()
                    )
                    onSendDoodle(bmp)
                },
                enabled = strokes.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("doodle_send_button")
            ) {
                Text(stringResource(R.string.doodle_send))
            }
        }
    }
}

private fun renderDoodleToBitmap(
    width: Int,
    height: Int,
    bgColor: Color,
    strokes: List<DoodleStroke>
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(bgColor.toArgb())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    strokes.forEach { stroke ->
        paint.color = stroke.color.toArgb()
        paint.strokeWidth = stroke.widthPx
        if (stroke.points.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(stroke.points[0].x, stroke.points[0].y, stroke.widthPx / 2f, paint)
            paint.style = Paint.Style.STROKE
        } else if (stroke.points.size > 1) {
            val path = android.graphics.Path().apply {
                moveTo(stroke.points.first().x, stroke.points.first().y)
                for (i in 1 until stroke.points.size) {
                    lineTo(stroke.points[i].x, stroke.points[i].y)
                }
            }
            canvas.drawPath(path, paint)
        }
    }
    return bmp
}

@Composable
fun PhotoLightboxDialog(
    imageUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }

    val backdropAlpha = (1f - (kotlin.math.abs(dismissDragY) / 700f)).coerceIn(0.25f, 1f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = backdropAlpha))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        if (nextScale > 1.05f) {
                            dismissDragY = 0f
                            offset = offset + pan
                        } else {
                            offset = Offset.Zero
                            dismissDragY += pan.y
                            if (dismissDragY > 210f || dismissDragY < -210f) {
                                onDismiss()
                            }
                        }
                    }
                }
        ) {
            val gifLoader = com.example.ui.components.rememberMorganGifImageLoader()
            SubcomposeAsyncImage(
                model = imageUrl,
                imageLoader = gifLoader,
                contentDescription = "Full-screen photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale * (1f - (kotlin.math.abs(dismissDragY) / 1800f)).coerceIn(0.82f, 1f),
                        scaleY = scale * (1f - (kotlin.math.abs(dismissDragY) / 1800f)).coerceIn(0.82f, 1f),
                        translationX = offset.x,
                        translationY = offset.y + dismissDragY
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(12.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("lightbox_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close_desc))
                }

                IconButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(imageUrl)))
                        }
                    },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("lightbox_download_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Open or download photo")
                }
            }
        }
    }
}

@Composable
fun VideoPlayerDialog(
    videoUrl: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val context = LocalContext.current
        val exoPlayer = remember(videoUrl) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.parse(videoUrl)))
                repeatMode = ExoPlayer.REPEAT_MODE_OFF
                playWhenReady = true
                prepare()
            }
        }
        DisposableEffect(exoPlayer) {
            onDispose {
                runCatching { exoPlayer.release() }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = true
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )

            IconButton(
                onClick = onDismiss,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.6f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .size(48.dp)
                    .testTag("video_dialog_close")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close_desc))
            }
        }
    }
}
