package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ChatMessage
import com.example.data.ChatSchemaConstants
import com.example.data.FeedbackManager
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganBounceCombinedClick
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun FloatingPillComposer(
    composerText: String,
    replyTarget: ChatMessage?,
    editingTarget: ChatMessage?,
    isUploading: Boolean,
    isRecordingVoice: Boolean,
    isVoiceLocked: Boolean,
    recordingElapsedSec: Int,
    voiceAmplitude: Float,
    recentMediaUrls: List<String>,
    showQuickMediaStrip: Boolean,
    onToggleQuickMediaStrip: () -> Unit,
    onQuickPickPhoto: () -> Unit,
    onQuickPickVideo: () -> Unit,
    onTakePhoto: () -> Unit = {},
    onRecordVideo: () -> Unit = {},
    onQuickOpenDoodle: () -> Unit,
    onQuickOpenPoll: () -> Unit = {},
    onOpenPhotoPreview: (String) -> Unit,
    onComposerTextChanged: (String) -> Unit,
    onSendMessage: () -> Unit,
    onCancelReply: () -> Unit,
    onCancelEditing: () -> Unit,
    onOpenAttachments: () -> Unit,
    onOpenGifPicker: () -> Unit,
    onStartVoiceTap: () -> Unit,
    onStartVoiceHold: () -> Unit,
    onLockVoiceRecording: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onSendVoiceRecording: () -> Unit,
    isVideoNoteMode: Boolean = false,
    onToggleVideoNoteMode: () -> Unit = {},
    onStartVideoNoteHold: () -> Unit = {},
    onVideoNoteDrag: (Float, Float) -> Unit = { _, _ -> },
    onVideoNoteRelease: () -> Unit = {},
    applyBottomInsets: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val chatColors = MorganThemeDefaults.chatColors
    val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val planeLiftAnim = remember { Animatable(0f) }
    val sendRecoilAnim = remember { Animatable(1f) }
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val inputFocusRequester = remember { FocusRequester() }
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = composerText, selection = TextRange(composerText.length)))
    }
    if (textFieldValue.text != composerText) {
        val clampedCursor = if (editingTarget != null) {
            composerText.length
        } else {
            textFieldValue.selection.end.coerceIn(0, composerText.length)
        }
        textFieldValue = TextFieldValue(text = composerText, selection = TextRange(clampedCursor))
    }
    LaunchedEffect(editingTarget?.id) {
        if (editingTarget != null) {
            textFieldValue = TextFieldValue(
                text = editingTarget.text,
                selection = TextRange(editingTarget.text.length)
            )
            runCatching { inputFocusRequester.requestFocus() }
        }
    }
    val canConfirmEdit = editingTarget == null || (
        composerText.trim().isNotEmpty() &&
            composerText.trim() != editingTarget.text.trim()
        )
    val dispatchSend = {
        if (editingTarget != null) {
            if (canConfirmEdit) {
                onSendMessage()
            }
        } else if (composerText.isNotBlank()) {
            if (!reducedMotion) {
                scope.launch {
                    sendRecoilAnim.snapTo(1f)
                    sendRecoilAnim.animateTo(
                        targetValue = 0.88f,
                        animationSpec = tween(
                            durationMillis = 50,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    )
                    sendRecoilAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.56f, stiffness = 560f)
                    )
                }
                scope.launch {
                    planeLiftAnim.snapTo(0f)
                    planeLiftAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 95,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    )
                    planeLiftAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = 145,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    )
                }
            }
            onSendMessage()
        }
    }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var gestureCancelled by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(chatColors.composerBarBg)
            .then(
                if (applyBottomInsets) {
                    Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                } else {
                    Modifier
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            chatColors.headerAccent.copy(alpha = 0.42f),
                            Color.Transparent
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Warm Organic Voice Note Orb (visible while recording)
            AnimatedVisibility(
                visible = isRecordingVoice,
                enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surface,
                    shadowElevation = 10.dp,
                    modifier = Modifier.testTag("glowing_voice_orb_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GlowingVoiceOrb(
                            amplitudeFraction = voiceAmplitude,
                            isActive = isRecordingVoice,
                            size = 92.dp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${stringResource(R.string.chats_voice_listening)} ${ChatSchemaConstants.formatDuration(recordingElapsedSec)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // Collapsible Quick-Media Strip
            AnimatedVisibility(
                visible = showQuickMediaStrip && !isRecordingVoice && !isUploading,
                enter = expandVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_media_strip")
                ) {
                    item(key = "quick_camera_photo") {
                        QuickMediaActionTile(
                            icon = Icons.Outlined.PhotoCamera,
                            label = "Camera",
                            tint = colors.primary,
                            onClick = {
                                onToggleQuickMediaStrip()
                                onTakePhoto()
                            },
                            modifier = Modifier.testTag("quick_media_camera_tile")
                        )
                    }
                    item(key = "quick_record_video") {
                        QuickMediaActionTile(
                            icon = Icons.Outlined.Videocam,
                            label = "Rec Video",
                            tint = colors.danger,
                            onClick = {
                                onToggleQuickMediaStrip()
                                onRecordVideo()
                            },
                            modifier = Modifier.testTag("quick_media_record_video_tile")
                        )
                    }
                    item(key = "quick_photo") {
                        QuickMediaActionTile(
                            icon = Icons.Outlined.PhotoLibrary,
                            label = "Gallery",
                            tint = colors.primary,
                            onClick = onQuickPickPhoto,
                            modifier = Modifier.testTag("quick_media_photo_tile")
                        )
                    }
                    item(key = "quick_gif_sticker") {
                        QuickMediaActionTile(
                            icon = Icons.Outlined.GifBox,
                            label = "GIF/Sticker",
                            tint = colors.accentGold,
                            onClick = {
                                onToggleQuickMediaStrip()
                                onOpenGifPicker()
                            },
                            modifier = Modifier.testTag("quick_media_gif_tile")
                        )
                    }
                    item(key = "quick_voice_orb") {
                        QuickMediaActionTile(
                            icon = Icons.Rounded.Mic,
                            label = "Voice Orb",
                            tint = colors.secondary,
                            onClick = {
                                onToggleQuickMediaStrip()
                                onStartVoiceTap()
                            },
                            modifier = Modifier.testTag("quick_media_voice_tile")
                        )
                    }
                    item(key = "quick_poll") {
                        QuickMediaActionTile(
                            icon = Icons.Rounded.Poll,
                            label = "Poll",
                            tint = colors.accentGold,
                            onClick = {
                                onToggleQuickMediaStrip()
                                onQuickOpenPoll()
                            },
                            modifier = Modifier.testTag("quick_media_poll_tile")
                        )
                    }
                    item(key = "quick_doodle") {
                        QuickMediaActionTile(
                            icon = Icons.Outlined.Brush,
                            label = "Doodle",
                            tint = colors.primary,
                            onClick = onQuickOpenDoodle,
                            modifier = Modifier.testTag("quick_media_doodle_tile")
                        )
                    }
                    item(key = "quick_video") {
                        QuickMediaActionTile(
                            icon = Icons.Outlined.Videocam,
                            label = "Video",
                            tint = colors.secondary,
                            onClick = onQuickPickVideo,
                            modifier = Modifier.testTag("quick_media_video_tile")
                        )
                    }
                    items(
                        items = recentMediaUrls.take(8),
                        key = { "recent_media_$it" },
                        contentType = { "recent_media_thumb" }
                    ) { url ->
                        Surface(
                            onClick = { onOpenPhotoPreview(url) },
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surfaceElevated,
                            modifier = Modifier.size(60.dp)
                        ) {
                            MorganCachedImage(
                                url = url,
                                targetSizeDp = 60.dp,
                                contentDescription = "Recent chat media",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            // Quoted Reply or Edit Mode Pill Banner
            AnimatedVisibility(
                visible = (replyTarget != null || editingTarget != null) && !isRecordingVoice,
                enter = expandVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (editingTarget != null) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.chats_editing_label),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                                Text(
                                    text = editingTarget.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onCancelEditing,
                                modifier = Modifier.testTag("cancel_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cancel editing",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else if (replyTarget != null) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.primary)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.chats_replying_to,
                                        replyTarget.senderName.ifBlank { "Member" }
                                    ),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = replyTarget.previewSnippet(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onCancelReply,
                                modifier = Modifier.testTag("cancel_reply_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.chats_cancel_reply_desc),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Slide-up Lock Hint Pill when hold-recording
            AnimatedVisibility(
                visible = isRecordingVoice && !isVoiceLocked,
                enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier.align(Alignment.End)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceElevated,
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Slide up to lock",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            // Main Floating 28.dp Capsule Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Elevated 52.dp Input Capsule (`28.dp`) with subtle rim border
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = chatColors.composerPillBg,
                    border = BorderStroke(
                        width = 1.dp,
                        color = when {
                            isRecordingVoice -> colors.danger.copy(alpha = 0.75f)
                            colors.isMidnightCarnival -> colors.primary.copy(alpha = 0.32f)
                            colors.isDark -> colors.primary.copy(alpha = 0.24f)
                            else -> colors.primary.copy(alpha = 0.20f)
                        }
                    ),
                    shadowElevation = if (colors.isNothing) 0.dp else if (colors.isDark) 3.dp else 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                ) {
                    if (isRecordingVoice) {
                        VoiceRecordingPillBody(
                            elapsedSec = recordingElapsedSec,
                            isLocked = isVoiceLocked,
                            slideCancelProgress = (-dragX / 160f).coerceIn(0f, 1f),
                            onCancel = onCancelVoiceRecording
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            if (colors.isMidnightCarnival) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 3.dp, end = 4.dp, bottom = 4.dp)
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(colors.primary)
                                        .morganBounceClick(pressedScale = 0.90f, enabled = !isUploading, onClick = onOpenAttachments)
                                        .testTag("attach_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.chats_attach_desc),
                                        tint = colors.onPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onOpenAttachments,
                                    enabled = !isUploading,
                                    modifier = Modifier
                                        .padding(bottom = 2.dp)
                                        .testTag("attach_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.chats_attach_desc),
                                        tint = colors.primary,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .animateContentSize()
                                    .heightIn(min = 46.dp)
                                    .padding(
                                        start = 4.dp,
                                        end = if (composerText.isEmpty()) 4.dp else 12.dp,
                                        top = 10.dp,
                                        bottom = 10.dp
                                    ),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                val inputStyle = ChatMessageBodyStyle.copy(
                                    fontFamily = chatColors.bubbleFontFamily,
                                    fontSize = 15.5.sp,
                                    lineHeight = 21.sp
                                )
                                if (composerText.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.chats_message_placeholder),
                                        style = inputStyle,
                                        color = colors.textSecondary.copy(alpha = 0.82f),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = textFieldValue,
                                    onValueChange = { updated ->
                                        textFieldValue = updated
                                        if (updated.text != composerText) {
                                            onComposerTextChanged(updated.text)
                                        }
                                    },
                                    textStyle = inputStyle.copy(color = colors.textPrimary),
                                    cursorBrush = SolidColor(colors.primary),
                                    maxLines = 5,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = if (editingTarget != null) ImeAction.Done else ImeAction.Send
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            if (composerText.isNotBlank()) dispatchSend()
                                        },
                                        onDone = {
                                            if (canConfirmEdit && composerText.isNotBlank()) dispatchSend()
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(inputFocusRequester)
                                        .onPreviewKeyEvent { event ->
                                            if (
                                                event.type == KeyEventType.KeyDown &&
                                                event.key == Key.Enter &&
                                                !event.isShiftPressed
                                            ) {
                                                if (composerText.isNotBlank()) dispatchSend()
                                                true
                                            } else {
                                                false
                                            }
                                        }
                                        .testTag("message_input")
                                )
                            }

                            val trailingIconTint = if (colors.isMidnightCarnival) {
                                colors.textPrimary
                            } else {
                                colors.textSecondary
                            }
                            AnimatedVisibility(
                                visible = composerText.isEmpty(),
                                enter = fadeIn(tween(150)) + expandHorizontally(expandFrom = Alignment.End),
                                exit = fadeOut(tween(120)) + shrinkHorizontally(shrinkTowards = Alignment.End)
                            ) {
                                Row(
                                    modifier = Modifier.height(46.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .morganBounceClick(pressedScale = 0.90f, enabled = !isUploading, onClick = onQuickPickPhoto)
                                            .testTag("composer_gallery_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoLibrary,
                                            contentDescription = "Choose photos or videos",
                                            tint = trailingIconTint,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .morganBounceCombinedClick(pressedScale = .94f, enabled = !isUploading, onLongClick = onToggleQuickMediaStrip, onClick = onTakePhoto)
                                            .testTag("camera_capture_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoCamera,
                                            contentDescription = "Take photo. Hold for more attachments",
                                            tint = if (showQuickMediaStrip) colors.primary else trailingIconTint,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .morganBounceClick(pressedScale = 0.90f, enabled = !isUploading, onClick = onOpenGifPicker)
                                            .testTag("gif_picker_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.GifBox,
                                            contentDescription = stringResource(R.string.chats_gif_desc),
                                            tint = trailingIconTint,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Signature Terracotta 52.dp Circular Action FAB (morphs cleanly between Mic & Send)
                val showSendAction = composerText.isNotBlank() || isRecordingVoice
                val fabBg = colors.primary
                val fabTint = colors.onPrimary
                val interactionSource = remember { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()
                val fabScaleState = animateFloatAsState(
                    targetValue = if (isPressed && !isUploading) 0.90f else 1f,
                    animationSpec = MorganMotion.TactilePressSpring,
                    label = "composer_fab_scale"
                )

                Box(
                    modifier = Modifier
                        .offset { IntOffset(dragX.coerceIn(-120f, 0f).roundToInt(), dragY.coerceIn(-80f, 0f).roundToInt()) }
                        .pointerInput(composerText.isBlank(), isUploading, isVideoNoteMode) {
                            var lockedDuringDrag = false
                            if (composerText.isBlank() && !isUploading) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragX = 0f
                                        dragY = 0f
                                        gestureCancelled = false
                                        lockedDuringDrag = false
                                        if (isVideoNoteMode) onStartVideoNoteHold()
                                        else onStartVoiceHold()
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (isVideoNoteMode) {
                                            onVideoNoteDrag(dragAmount.x / density, dragAmount.y / density)
                                        } else {
                                            dragX = (dragX + dragAmount.x).coerceAtMost(0f)
                                            dragY = (dragY + dragAmount.y).coerceAtMost(0f)
                                            if (dragX < -60.dp.toPx() && !gestureCancelled && !lockedDuringDrag) {
                                                gestureCancelled = true
                                                onCancelVoiceRecording()
                                            } else if (dragY < -44.dp.toPx() && !lockedDuringDrag && !gestureCancelled) {
                                                lockedDuringDrag = true
                                                onLockVoiceRecording()
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        val wasLocked = lockedDuringDrag
                                        val wasCancelled = gestureCancelled
                                        dragX = 0f
                                        dragY = 0f
                                        if (isVideoNoteMode) {
                                            onVideoNoteRelease()
                                        } else if (!wasLocked && !wasCancelled) {
                                            onSendVoiceRecording()
                                        }
                                    },
                                    onDragCancel = {
                                        dragX = 0f
                                        dragY = 0f
                                        if (isVideoNoteMode) {
                                            onVideoNoteRelease()
                                        } else if (!lockedDuringDrag && !gestureCancelled) {
                                            onCancelVoiceRecording()
                                        }
                                    }
                                )
                            }
                        }
                ) {
                val fabEnabled = !isUploading && (editingTarget == null || canConfirmEdit)
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .graphicsLayer {
                            val s = fabScaleState.value * sendRecoilAnim.value
                            scaleX = s
                            scaleY = s
                            alpha = if (editingTarget != null && !canConfirmEdit) 0.42f else 1f
                        }
                        .clip(CircleShape)
                        .background(fabBg)
                        .clickable(
                            enabled = fabEnabled,
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            when {
                                isRecordingVoice -> onSendVoiceRecording()
                                editingTarget != null -> dispatchSend()
                                composerText.isNotBlank() -> dispatchSend()
                                else -> onToggleVideoNoteMode()
                            }
                        }
                        .testTag(
                            when {
                                isRecordingVoice -> "voice_send_button"
                                editingTarget != null -> "confirm_edit_button"
                                composerText.isNotBlank() -> "send_message_button"
                                isVideoNoteMode -> "video_note_record_button"
                                else -> "voice_record_button"
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = when {
                            editingTarget != null -> 2
                            showSendAction -> 1
                            else -> 0
                        },
                        transitionSpec = {
                            (scaleIn(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            ) + fadeIn()).togetherWith(scaleOut() + fadeOut())
                        },
                        label = "mic_send_morph"
                    ) { mode ->
                        when (mode) {
                            2 -> Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Save edit",
                                tint = fabTint,
                                modifier = Modifier.size(21.dp)
                            )
                                1 -> Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = if (isRecordingVoice) {
                                        stringResource(R.string.chats_voice_send_desc)
                                    } else {
                                        stringResource(R.string.chats_send_desc)
                                    },
                                    tint = fabTint,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer {
                                            val lift = planeLiftAnim.value
                                            val dir = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
                                            translationX = 4.5.dp.toPx() * lift * dir
                                            translationY = -4.5.dp.toPx() * lift
                                            val iconScale = 1f + 0.12f * lift
                                            scaleX = iconScale
                                            scaleY = iconScale
                                            rotationZ = -8f * lift * dir
                                        }
                                )
                                else -> Icon(
                                    imageVector = if (isVideoNoteMode) Icons.Rounded.Videocam else Icons.Rounded.Mic,
                                    contentDescription = if (isVideoNoteMode) "Hold to record video note, tap to switch to voice" else "Hold to record voice note, tap to switch to video",
                                    tint = fabTint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMediaActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        modifier = modifier.size(width = 70.dp, height = 60.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VoiceRecordingPillBody(
    elapsedSec: Int,
    isLocked: Boolean,
    slideCancelProgress: Float,
    onCancel: () -> Unit
) {
    val colors = MorganTheme.colors
    val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
    val dotAlpha = pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_dot"
    )
    val wavePhase by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rec_wave"
    )
    val primaryColor = colors.danger

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onCancel,
            modifier = Modifier.testTag("voice_cancel_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.chats_voice_cancel_desc),
                tint = colors.danger,
                modifier = Modifier.size((20 + slideCancelProgress * 8).dp)
            )
        }

        Icon(
            imageVector = Icons.Rounded.FiberManualRecord,
            contentDescription = null,
            tint = colors.danger,
            modifier = Modifier
                .size(12.dp)
                .graphicsLayer { alpha = dotAlpha.value }
        )

        Text(
            text = ChatSchemaConstants.formatDuration(elapsedSec),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).withTabularDigits(),
            color = colors.textPrimary
        )

        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
        ) {
            val count = 14
            val slot = size.width / count
            val barW = (slot * 0.5f).coerceIn(3f, 6f)
            for (i in 0 until count) {
                val amp = (0.3f + 0.65f * abs(sin(wavePhase + i * 0.6f)).toFloat())
                val h = size.height * amp
                drawRoundRect(
                    color = primaryColor.copy(alpha = 0.72f),
                    topLeft = Offset(i * slot + (slot - barW) / 2f, (size.height - h) / 2f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }

        Text(
            text = if (isLocked) {
                stringResource(R.string.chats_voice_locked_label)
            } else {
                stringResource(R.string.chats_voice_slide_hint)
            },
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
