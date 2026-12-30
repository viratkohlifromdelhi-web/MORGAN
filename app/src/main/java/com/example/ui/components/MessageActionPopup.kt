package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.icu.text.BreakIterator
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatMessage
import com.example.data.FeedbackManager
import com.example.data.MessageType
import com.example.data.MorganHttpClient
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.NothingDarkTokens
import com.example.ui.theme.NothingLightTokens
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.withTabularDigits
import com.example.video.LocalScreenRecorder
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

val DEFAULT_POPUP_REACTIONS: List<String> = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")

private val PopupDestructiveRed = Color(0xFFD71921)
private val PopupDestructiveRedDark = Color(0xFFFF453A)

private val ReactionPillHeight = 46.dp
private val ReactionPillMaxWidth = 304.dp
private val ReactionInputMinWidth = 236.dp
private val ActionCardWidth = 212.dp
private val ActionRowHeight = 46.dp
private val PopupHorizontalMargin = 12.dp
private val PopupGap = 8.dp

@Immutable
data class MessagePopupAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String? = null,
    val trailingBadge: String? = null,
    val trailingIcon: ImageVector? = null,
    val isDestructive: Boolean = false,
    val isHighlighted: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Compact, anchored contextual reaction pill + slim action popover (`196.dp` wide).
 *
 * - Whisper-light scrim only (`0.14f` light / `0.28f` dark) — zero blur, zero radial spotlight glow.
 * - Auto-places cleanly around [targetBoundsInRoot] strictly inside safe display-cutout / IME /
 *   navigation-bar insets so nothing clips behind top bars, keyboard, or bottom nav.
 * - Dismisses smoothly (`tween(120)`) on outside tap, back press, action click, or scroll start.
 */
@Composable
fun MessageActionPopup(
    visible: Boolean,
    itemKey: Any,
    targetBoundsInRoot: Rect?,
    isOwn: Boolean,
    isLight: Boolean,
    isNothing: Boolean = false,
    accentColor: Color,
    showReactions: Boolean = true,
    quickEmojis: List<String> = DEFAULT_POPUP_REACTIONS,
    selectedReactions: Set<String> = emptySet(),
    onReact: ((String) -> Unit)? = null,
    actions: List<MessagePopupAction>,
    showDeleteSection: Boolean = false,
    canDeleteForEveryone: Boolean = false,
    deleteForEveryoneLabel: String = "Delete for Everyone",
    onDeleteForMe: (() -> Unit)? = null,
    onDeleteForEveryone: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    useRootInsets: Boolean = true,
    onCustomEmojiInputActiveChanged: (Boolean) -> Unit = {}
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val hasAnyActionsOrDelete = actions.isNotEmpty() ||
        (showDeleteSection && (onDeleteForMe != null || onDeleteForEveryone != null))
    val isReactionsOnly = !hasAnyActionsOrDelete
    val scrimAlpha = when {
        isReactionsOnly && isLight -> 0.06f
        isReactionsOnly -> 0.16f
        isLight -> 0.14f
        else -> 0.28f
    }
    val scrimColor = Color.Black.copy(alpha = scrimAlpha)
    val surfaceColor = when {
        isNothing && isLight -> NothingLightTokens.surfaceCard
        isNothing && !isLight -> Color(0xFF141418)
        isLight -> Color(0xFFFFFFFF)
        else -> Color(0xFF17191E)
    }
    val hairlineColor = when {
        isNothing && isLight -> NothingLightTokens.hairline
        isNothing && !isLight -> Color(0xFF2A2A32)
        isLight -> Color(0xFF111113).copy(alpha = 0.10f)
        else -> Color.White.copy(alpha = 0.12f)
    }
    val dividerColor = when {
        isNothing && isLight -> NothingLightTokens.hairline.copy(alpha = 0.85f)
        isNothing && !isLight -> Color(0xFF2A2A32).copy(alpha = 0.90f)
        isLight -> Color(0xFF111113).copy(alpha = 0.09f)
        else -> Color.White.copy(alpha = 0.09f)
    }
    val textPrimary = when {
        isNothing && isLight -> NothingLightTokens.inkPrimary
        isNothing && !isLight -> NothingDarkTokens.inkPrimary
        isLight -> Color(0xFF111113)
        else -> Color(0xFFF6F7FA)
    }
    val textSecondary = when {
        isNothing && isLight -> NothingLightTokens.inkSecondary
        isNothing && !isLight -> Color(0xFFB4B4BE)
        isLight -> Color(0xFF4C4C52)
        else -> Color(0xFFA6AEBE)
    }
    val iconWellBg = when {
        isNothing && isLight -> NothingLightTokens.bgBase
        isNothing && !isLight -> Color(0xFF1E1E24)
        isLight -> Color(0xFFF3F3EE)
        else -> Color.White.copy(alpha = 0.07f)
    }
    val iconWellBorder = when {
        isNothing && isLight -> NothingLightTokens.hairline.copy(alpha = 0.85f)
        isNothing && !isLight -> Color(0xFF2E2E36)
        isLight -> Color(0xFF111113).copy(alpha = 0.08f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val destructiveColor = if (isLight) PopupDestructiveRed else PopupDestructiveRedDark
    val plusBg = when {
        isNothing && isLight -> NothingLightTokens.surfaceLow
        isNothing && !isLight -> Color(0xFF202028)
        isLight -> Color(0xFFEAEAE3)
        else -> Color.White.copy(alpha = 0.10f)
    }

    var lastBounds by remember { mutableStateOf<Rect?>(targetBoundsInRoot) }
    var lastIsOwn by remember { mutableStateOf(isOwn) }
    var lastKey by remember { mutableStateOf(itemKey) }
    if (visible) {
        SideEffect {
            if (targetBoundsInRoot != null) lastBounds = targetBoundsInRoot
            lastIsOwn = isOwn
            lastKey = itemKey
        }
    }
    val effectiveKey = if (visible) itemKey else lastKey
    val hasReactionPillOuter = showReactions && onReact != null && quickEmojis.isNotEmpty()
    val hasPopupContent = hasReactionPillOuter || hasAnyActionsOrDelete

    AnimatedVisibility(
        visible = visible && hasPopupContent,
        enter = fadeIn(tween(130)),
        exit = fadeOut(tween(120)),
        modifier = modifier
    ) {
        val density = LocalDensity.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val rootView = LocalView.current
        var containerOriginInRoot by remember { mutableStateOf(Offset.Zero) }
        var showCustomEmojiInput by remember(effectiveKey) { mutableStateOf(false) }
        var customEmojiDraft by remember(effectiveKey) { mutableStateOf("") }
        var didSubmitCustomEmoji by remember(effectiveKey) { mutableStateOf(false) }
        var deleteExpanded by remember(effectiveKey) { mutableStateOf(false) }
        val emojiFocusRequester = remember(effectiveKey) { FocusRequester() }

        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose {
                onCustomEmojiInputActiveChanged(false)
            }
        }

        LaunchedEffect(showCustomEmojiInput) {
            onCustomEmojiInputActiveChanged(showCustomEmojiInput)
            if (showCustomEmojiInput) {
                didSubmitCustomEmoji = false
                // Wait for the AnimatedContent transition (130ms) to settle so MIUI/Gboard
                // does not drop focus or collapse the emoji keyboard on attach.
                delay(150L)
                runCatching { emojiFocusRequester.requestFocus() }
                keyboardController?.show()
            }
        }

        if (showCustomEmojiInput) {
            BackHandler {
                customEmojiDraft = ""
                keyboardController?.hide()
                showCustomEmojiInput = false
            }
        }

        val submitCustomEmoji: (String) -> Unit = { emoji ->
            if (!didSubmitCustomEmoji) {
                didSubmitCustomEmoji = true
                val isSelected = emoji in selectedReactions
                FeedbackManager.dispatchUi(
                    if (isSelected) com.example.data.feedback.FeedbackEventKind.MSG_REACTION_REMOVE
                    else com.example.data.feedback.FeedbackEventKind.MSG_REACTION_ADD,
                    id = "popup_custom_react_${lastKey}_$emoji"
                )
                keyboardController?.hide()
                customEmojiDraft = ""
                onCustomEmojiInputActiveChanged(false)
                showCustomEmojiInput = false
                onReact?.invoke(emoji)
                onDismiss()
            }
        }

        val hasReactionPill = showReactions && onReact != null && quickEmojis.isNotEmpty()
        val hasDeleteRow = showDeleteSection && (onDeleteForMe != null || onDeleteForEveryone != null)
        val hasActionCard = actions.isNotEmpty() || hasDeleteRow
        val estimatedRowCount = actions.size + (if (hasDeleteRow) 1 else 0)

        var measuredPillWidthPx by remember { mutableIntStateOf(with(density) { 276.dp.roundToPx() }) }
        var measuredPillHeightPx by remember { mutableIntStateOf(with(density) { ReactionPillHeight.roundToPx() }) }
        var measuredCardHeightPx by remember(estimatedRowCount, hasDeleteRow) {
            mutableIntStateOf(
                with(density) {
                    ((estimatedRowCount * ActionRowHeight.value) + 12f).dp.roundToPx()
                }
            )
        }

        val cardEntrance = remember(effectiveKey) { Animatable(0f) }
        LaunchedEffect(effectiveKey) {
            cardEntrance.snapTo(0f)
            cardEntrance.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f)
            )
        }

        val topInsetPx = if (useRootInsets) {
            WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(density)
        } else {
            0
        }
        val baseBottomInsetPx = if (useRootInsets) {
            WindowInsets.navigationBars.union(WindowInsets.ime).getBottom(density)
        } else {
            0
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .onGloballyPositioned { coords ->
                    containerOriginInRoot = coords.positionInRoot()
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        keyboardController?.hide()
                        onDismiss()
                    }
                )
        ) {
            val maxW = with(density) { maxWidth.toPx() }
            val maxH = with(density) { maxHeight.toPx() }
            val extraImeBottomPx = if (!useRootInsets && showCustomEmojiInput) {
                val rawImePx = WindowInsets.ime.getBottom(density)
                val windowHeightPx = rootView.rootView.height
                if (rawImePx > 0 && windowHeightPx > 0 && containerOriginInRoot.y >= 0f) {
                    val containerBottomInRootPx = (containerOriginInRoot.y + maxH).roundToInt()
                    (containerBottomInRootPx - (windowHeightPx - rawImePx)).coerceAtLeast(0)
                } else {
                    0
                }
            } else {
                0
            }
            val bottomInsetPx = baseBottomInsetPx + extraImeBottomPx

            val hMarginPx = with(density) { PopupHorizontalMargin.toPx() }
            val gapPx = with(density) { PopupGap.toPx() }
            val cardWidthPx = with(density) { ActionCardWidth.toPx() }
                .coerceAtMost((maxW - hMarginPx * 2f).coerceAtLeast(168f))
            val topLimit = topInsetPx + with(density) { 8.dp.toPx() }
            val bottomLimit = (maxH - bottomInsetPx - with(density) { 8.dp.toPx() })
                .coerceAtLeast(topLimit + with(density) { 64.dp.toPx() })
            val availableSafeH = (bottomLimit - topLimit).coerceAtLeast(with(density) { 120.dp.toPx() })

            val bubbleLocal = (targetBoundsInRoot ?: lastBounds)?.translate(
                -containerOriginInRoot.x,
                -containerOriginInRoot.y
            )
            val effectiveIsOwn = if (visible) isOwn else lastIsOwn
            val isUpperHalf = bubbleLocal == null || bubbleLocal.center.y < (topLimit + bottomLimit) * 0.5f

            val pillH = if (hasReactionPill) measuredPillHeightPx.toFloat() else 0f
            val cardH = if (hasActionCard) measuredCardHeightPx.toFloat().coerceAtMost(availableSafeH) else 0f

            val pillX = computeHorizontalAnchor(
                bubbleLocal = bubbleLocal,
                itemWidth = measuredPillWidthPx.toFloat(),
                isOwn = effectiveIsOwn,
                maxWidth = maxW,
                margin = hMarginPx
            )
            val cardX = computeHorizontalAnchor(
                bubbleLocal = bubbleLocal,
                itemWidth = cardWidthPx,
                isOwn = effectiveIsOwn,
                maxWidth = maxW,
                margin = hMarginPx
            )

            val (pillY, cardY) = remember(
                bubbleLocal,
                isUpperHalf,
                hasReactionPill,
                hasActionCard,
                pillH,
                cardH,
                topLimit,
                bottomLimit,
                gapPx
            ) {
                if (bubbleLocal == null) {
                    val stackH = (if (hasReactionPill) pillH else 0f) +
                        (if (hasReactionPill && hasActionCard) gapPx else 0f) +
                        (if (hasActionCard) cardH else 0f)
                    val startY = ((topLimit + bottomLimit - stackH) * 0.5f)
                        .coerceIn(topLimit, (bottomLimit - stackH).coerceAtLeast(topLimit))
                    val pY = startY
                    val cY = if (hasReactionPill) pY + pillH + gapPx else startY
                    pY to cY
                } else if (isUpperHalf) {
                    val preferredPillY = bubbleLocal.top - gapPx - pillH
                    if (!hasReactionPill || preferredPillY >= topLimit) {
                        val pY = preferredPillY.coerceIn(topLimit, (bottomLimit - pillH).coerceAtLeast(topLimit))
                        val cY = (bubbleLocal.bottom + gapPx)
                            .coerceIn(topLimit, (bottomLimit - cardH).coerceAtLeast(topLimit))
                        pY to cY
                    } else {
                        var pY = bubbleLocal.bottom + gapPx
                        var cY = pY + pillH + gapPx
                        if (hasActionCard && cY + cardH > bottomLimit) {
                            cY = (bottomLimit - cardH).coerceAtLeast(topLimit)
                            pY = (cY - gapPx - pillH).coerceAtLeast(topLimit)
                        }
                        pY to cY
                    }
                } else {
                    var cY = bubbleLocal.top - gapPx - cardH
                    var pY = if (hasActionCard) cY - gapPx - pillH else bubbleLocal.top - gapPx - pillH
                    if (hasReactionPill && pY < topLimit) {
                        pY = topLimit
                        cY = (pY + pillH + gapPx)
                            .coerceAtMost((bottomLimit - cardH).coerceAtLeast(topLimit))
                    } else if (!hasReactionPill && cY < topLimit) {
                        cY = topLimit
                    }
                    pY to cY
                }
            }

            val maxCardHeightDp = with(density) { availableSafeH.toDp() }
            val originX = if (effectiveIsOwn) 0.92f else 0.08f
            val cardOriginY = if (isUpperHalf) 0.05f else 0.95f

            if (hasReactionPill) {
                val visibleQuick = remember(quickEmojis) { quickEmojis.take(6) }
                Surface(
                    shape = RoundedCornerShape(ReactionPillHeight / 2),
                    color = surfaceColor,
                    border = BorderStroke(1.dp, hairlineColor),
                    shadowElevation = if (isLight) 6.dp else 4.dp,
                    modifier = Modifier
                        .offset { IntOffset(pillX.roundToInt(), pillY.roundToInt()) }
                        .widthIn(
                            min = if (showCustomEmojiInput) ReactionInputMinWidth else 0.dp,
                            max = ReactionPillMaxWidth
                        )
                        .height(ReactionPillHeight)
                        .onSizeChanged { size ->
                            measuredPillWidthPx = size.width
                            measuredPillHeightPx = size.height
                        }
                        .graphicsLayer {
                            val p = cardEntrance.value
                            val s = 0.88f + 0.12f * p
                            scaleX = s
                            scaleY = s
                            alpha = p.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(originX, 0.5f)
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("reaction_pill_bar")
                ) {
                    AnimatedContent(
                        targetState = showCustomEmojiInput,
                        transitionSpec = {
                            (fadeIn(tween(130)) + scaleIn(tween(130), initialScale = 0.94f)) togetherWith
                                (fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.94f))
                        },
                        label = "reaction_pill_mode"
                    ) { isCustomInput ->
                        if (isCustomInput) {
                            // Sleek inline native Android emoji keyboard capsule — zero custom second grid
                            Row(
                                modifier = Modifier
                                    .width(260.dp)
                                    .height(ReactionPillHeight)
                                    .padding(start = 7.dp, end = 5.dp)
                                    .testTag("reaction_custom_emoji_capsule"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = if (isLight) 0.10f else 0.18f))
                                        .border(0.75.dp, accentColor.copy(alpha = 0.34f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddReaction,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (customEmojiDraft.isEmpty()) {
                                        Text(
                                            text = "Pick any emoji…",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = GeistSansFontFamily,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = customEmojiDraft,
                                        onValueChange = { incoming ->
                                            val pickedEmoji = extractFirstEmojiGrapheme(incoming)
                                            if (pickedEmoji != null) {
                                                submitCustomEmoji(pickedEmoji)
                                            } else {
                                                customEmojiDraft = incoming.take(8)
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = GeistSansFontFamily,
                                            fontSize = 16.sp,
                                            color = textPrimary
                                        ),
                                        cursorBrush = SolidColor(accentColor),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Text,
                                            imeAction = ImeAction.Done,
                                            autoCorrectEnabled = false
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                val pickedEmoji = extractFirstEmojiGrapheme(customEmojiDraft)
                                                if (pickedEmoji != null) {
                                                    submitCustomEmoji(pickedEmoji)
                                                } else {
                                                    customEmojiDraft = ""
                                                    showCustomEmojiInput = false
                                                }
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(emojiFocusRequester)
                                            .testTag("reaction_custom_emoji_input")
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            FeedbackManager.playUiTap()
                                            if (customEmojiDraft.isNotEmpty()) {
                                                customEmojiDraft = ""
                                            } else {
                                                keyboardController?.hide()
                                                showCustomEmojiInput = false
                                            }
                                        }
                                        .testTag("reaction_custom_emoji_close"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(plusBg)
                                            .border(0.75.dp, hairlineColor, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = if (customEmojiDraft.isNotEmpty()) "Clear emoji input" else "Close emoji input",
                                            tint = textPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .height(ReactionPillHeight)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                visibleQuick.forEachIndexed { idx, emoji ->
                                    val isSelected = emoji in selectedReactions
                                    val emojiScale = remember(effectiveKey, emoji) { Animatable(0.45f) }
                                    LaunchedEffect(effectiveKey, emoji) {
                                        delay(idx * 45L)
                                        emojiScale.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(
                                                dampingRatio = 0.56f,
                                                stiffness = 460f
                                            )
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .graphicsLayer {
                                                val s = emojiScale.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                            .clip(CircleShape)
                                            .then(
                                                if (isSelected) {
                                                    Modifier
                                                        .background(accentColor.copy(alpha = if (isLight) 0.14f else 0.22f))
                                                        .border(1.dp, accentColor.copy(alpha = 0.65f), CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .morganBounceClick(pressedScale = 0.84f, haptic = true, playSound = false) {
                                                FeedbackManager.dispatchUi(
                                                    if (isSelected) com.example.data.feedback.FeedbackEventKind.MSG_REACTION_REMOVE
                                                    else com.example.data.feedback.FeedbackEventKind.MSG_REACTION_ADD,
                                                    id = "popup_react_${lastKey}_$emoji"
                                                )
                                                onReact?.invoke(emoji)
                                                onDismiss()
                                            }
                                            .testTag("react_emoji_$emoji"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 19.sp)
                                    }
                                }

                                Spacer(modifier = Modifier.width(3.dp))

                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(plusBg)
                                        .border(0.75.dp, hairlineColor, CircleShape)
                                        .morganBounceClick(pressedScale = 0.88f, haptic = true, playSound = false) {
                                            FeedbackManager.playUiTap()
                                            customEmojiDraft = ""
                                            showCustomEmojiInput = true
                                        }
                                        .testTag("react_more_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Choose any emoji",
                                        tint = textPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasActionCard) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = surfaceColor,
                    border = BorderStroke(1.dp, hairlineColor),
                    shadowElevation = if (isLight) 6.dp else 4.dp,
                    modifier = Modifier
                        .offset { IntOffset(cardX.roundToInt(), cardY.roundToInt()) }
                        .width(ActionCardWidth)
                        .heightIn(max = maxCardHeightDp)
                        .onSizeChanged { size ->
                            measuredCardHeightPx = size.height
                        }
                        .graphicsLayer {
                            val p = cardEntrance.value
                            val s = 0.90f + 0.10f * p
                            scaleX = s
                            scaleY = s
                            alpha = p.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(originX, cardOriginY)
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("message_context_actions")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 5.dp)
                    ) {
                        actions.forEachIndexed { idx, action ->
                            val rowColor = when {
                                action.isDestructive -> destructiveColor
                                action.isHighlighted -> accentColor
                                else -> textPrimary
                            }
                            val iconTint = when {
                                action.isDestructive -> destructiveColor
                                action.isHighlighted -> accentColor
                                else -> textPrimary.copy(alpha = 0.88f)
                            }
                            val rowWellBg = when {
                                action.isDestructive -> destructiveColor.copy(alpha = if (isLight) 0.10f else 0.16f)
                                action.isHighlighted -> accentColor.copy(alpha = if (isLight) 0.12f else 0.18f)
                                else -> iconWellBg
                            }
                            val rowWellBorder = when {
                                action.isDestructive -> destructiveColor.copy(alpha = 0.28f)
                                action.isHighlighted -> accentColor.copy(alpha = 0.34f)
                                else -> iconWellBorder
                            }
                            PopupActionRow(
                                label = action.label,
                                icon = action.icon,
                                iconTint = iconTint,
                                iconWellBg = rowWellBg,
                                iconWellBorder = rowWellBorder,
                                textColor = rowColor,
                                trailingBadge = action.trailingBadge,
                                trailingIcon = action.trailingIcon,
                                trailingTint = if (action.isHighlighted) accentColor else textSecondary,
                                badgeBg = if (action.isHighlighted) accentColor.copy(alpha = 0.12f) else iconWellBg,
                                badgeBorder = if (action.isHighlighted) accentColor.copy(alpha = 0.32f) else iconWellBorder,
                                onClick = {
                                    FeedbackManager.playUiTap()
                                    onDismiss()
                                    action.onClick()
                                },
                                modifier = action.testTag?.let { Modifier.testTag(it) } ?: Modifier
                            )
                            if (idx < actions.lastIndex) {
                                val nextAction = actions[idx + 1]
                                val switchesGroup = actionGroupBucket(action) != actionGroupBucket(nextAction)
                                if (switchesGroup) {
                                    HorizontalDivider(
                                        color = dividerColor,
                                        thickness = 0.85.dp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                    )
                                } else {
                                    HorizontalDivider(
                                        color = dividerColor.copy(alpha = 0.45f),
                                        thickness = 0.5.dp,
                                        modifier = Modifier.padding(start = 50.dp, end = 12.dp)
                                    )
                                }
                            }
                        }

                        if (hasDeleteRow) {
                            if (actions.isNotEmpty()) {
                                HorizontalDivider(
                                    color = dividerColor,
                                    thickness = 0.85.dp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                                )
                            }

                            val deleteWellBg = destructiveColor.copy(alpha = if (isLight) 0.10f else 0.16f)
                            val deleteWellBorder = destructiveColor.copy(alpha = 0.28f)

                            if (canDeleteForEveryone && onDeleteForEveryone != null && onDeleteForMe != null) {
                                val chevronRot by animateFloatAsState(
                                    targetValue = if (deleteExpanded) 180f else 0f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                    label = "popup_delete_chevron"
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clickable {
                                            FeedbackManager.playUiTap()
                                            deleteExpanded = !deleteExpanded
                                        }
                                        .padding(horizontal = 12.dp)
                                        .testTag("message_action_delete_toggle"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(deleteWellBg)
                                            .border(0.75.dp, deleteWellBorder, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = destructiveColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Delete",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = GeistSansFontFamily,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = destructiveColor,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = destructiveColor.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .size(18.dp)
                                            .rotate(chevronRot)
                                    )
                                }

                                AnimatedVisibility(
                                    visible = deleteExpanded,
                                    enter = expandVertically(tween(130)) + fadeIn(tween(110)),
                                    exit = shrinkVertically(tween(110)) + fadeOut(tween(90))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(destructiveColor.copy(alpha = if (isLight) 0.06f else 0.11f))
                                            .border(
                                                0.75.dp,
                                                destructiveColor.copy(alpha = 0.20f),
                                                RoundedCornerShape(11.dp)
                                            )
                                    ) {
                                        PopupActionRow(
                                            label = "Delete for Me",
                                            icon = Icons.Outlined.VisibilityOff,
                                            iconTint = textPrimary,
                                            iconWellBg = iconWellBg,
                                            iconWellBorder = iconWellBorder,
                                            textColor = textPrimary,
                                            onClick = {
                                                FeedbackManager.dispatchUi(
                                                    com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                                    id = "popup_del_me_$lastKey"
                                                )
                                                onDismiss()
                                                onDeleteForMe()
                                            },
                                            modifier = Modifier.testTag("message_action_delete_for_me")
                                        )
                                        HorizontalDivider(
                                            color = destructiveColor.copy(alpha = 0.18f),
                                            thickness = 0.5.dp,
                                            modifier = Modifier.padding(start = 50.dp, end = 10.dp)
                                        )
                                        PopupActionRow(
                                            label = deleteForEveryoneLabel,
                                            icon = Icons.Outlined.DeleteOutline,
                                            iconTint = destructiveColor,
                                            iconWellBg = deleteWellBg,
                                            iconWellBorder = deleteWellBorder,
                                            textColor = destructiveColor,
                                            onClick = {
                                                FeedbackManager.dispatchUi(
                                                    com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                                    id = "popup_del_all_$lastKey"
                                                )
                                                onDismiss()
                                                onDeleteForEveryone()
                                            },
                                            modifier = Modifier.testTag("message_action_delete")
                                        )
                                    }
                                }
                            } else {
                                val singleDelete = onDeleteForMe ?: onDeleteForEveryone
                                val singleTag = if (onDeleteForMe != null) "message_action_delete_for_me" else "message_action_delete"
                                val singleLabel = if (onDeleteForMe != null && canDeleteForEveryone) "Delete for Me" else "Delete"
                                PopupActionRow(
                                    label = singleLabel,
                                    icon = Icons.Outlined.DeleteOutline,
                                    iconTint = destructiveColor,
                                    iconWellBg = deleteWellBg,
                                    iconWellBorder = deleteWellBorder,
                                    textColor = destructiveColor,
                                    rowHeight = 48.dp,
                                    onClick = {
                                        FeedbackManager.dispatchUi(
                                            com.example.data.feedback.FeedbackEventKind.UI_DESTRUCTIVE_CONFIRM,
                                            id = "popup_del_single_$lastKey"
                                        )
                                        onDismiss()
                                        singleDelete?.invoke()
                                    },
                                    modifier = Modifier.testTag(singleTag)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun actionGroupBucket(action: MessagePopupAction): Int {
    if (action.isDestructive) return 2
    val key = "${action.id} ${action.label}".lowercase()
    return when {
        "reply" in key || "copy" in key || "forward" in key -> 0
        else -> 1
    }
}

@Composable
private fun PopupActionRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    iconWellBg: Color,
    iconWellBorder: Color,
    textColor: Color,
    trailingBadge: String? = null,
    trailingIcon: ImageVector? = null,
    trailingTint: Color = iconTint,
    badgeBg: Color = iconWellBg,
    badgeBorder: Color = iconWellBorder,
    rowHeight: androidx.compose.ui.unit.Dp = ActionRowHeight,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(iconWellBg)
                .border(0.75.dp, iconWellBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = GeistSansFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!trailingBadge.isNullOrBlank() || trailingIcon != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeBg,
                border = BorderStroke(0.6.dp, badgeBorder)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    if (trailingIcon != null) {
                        Icon(
                            imageVector = trailingIcon,
                            contentDescription = null,
                            tint = trailingTint,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (!trailingBadge.isNullOrBlank()) {
                        Text(
                            text = trailingBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ).withTabularDigits(),
                            color = trailingTint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Extracts the first full Unicode emoji / symbol grapheme cluster (preserving ZWJ family/couple
 * sequences, skin-tone modifiers, flags, keycaps, and variation selectors) via Android ICU
 * UAX #29 [BreakIterator.getCharacterInstance]. Ignores plain letters/digits/whitespace so accidental
 * keyboard taps never fire a non-emoji reaction.
 */
internal fun extractFirstEmojiGrapheme(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val iter = BreakIterator.getCharacterInstance()
    iter.setText(trimmed)
    var start = iter.first()
    var end = iter.next()
    while (end != BreakIterator.DONE) {
        val cluster = trimmed.substring(start, end)
        if (cluster.isNotBlank() && isEmojiGrapheme(cluster)) {
            return cluster
        }
        start = end
        end = iter.next()
    }
    return null
}

private fun isEmojiGrapheme(cluster: String): Boolean {
    var i = 0
    while (i < cluster.length) {
        val cp = cluster.codePointAt(i)
        i += Character.charCount(cp)
        if (cp == 0x200D || cp == 0xFE0F || cp == 0x20E3) return true
        if (cp in 0x1F000..0x1FAFF || cp in 0x1F1E6..0x1F1FF) return true
        val type = Character.getType(cp)
        if (type == Character.OTHER_SYMBOL.toInt() || type == Character.MODIFIER_SYMBOL.toInt()) {
            return true
        }
        if (cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139 ||
            cp in 0x2194..0x21AA || cp in 0x231A..0x23FA ||
            cp in 0x25AA..0x27BF || cp in 0x2934..0x2B55 ||
            cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299
        ) {
            return true
        }
    }
    return false
}

private fun computeHorizontalAnchor(
    bubbleLocal: Rect?,
    itemWidth: Float,
    isOwn: Boolean,
    maxWidth: Float,
    margin: Float
): Float {
    val minX = margin
    val maxX = (maxWidth - itemWidth - margin).coerceAtLeast(minX)
    val raw = when {
        bubbleLocal != null && isOwn -> bubbleLocal.right - itemWidth
        bubbleLocal != null -> bubbleLocal.left
        isOwn -> maxX
        else -> minX
    }
    return raw.coerceIn(minX, maxX)
}

private val popupSaveHttpClient: OkHttpClient by lazy {
    MorganHttpClient.base.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
}

fun ChatMessage.isSaveableMedia(): Boolean {
    if (isDeletedEffective || isSendingLocal || isFailedLocal) return false
    val hasUrl = !mediaUrl.isNullOrBlank() || mediaUrls.any { it.isNotBlank() } || mediaItems.any { it.url.isNotBlank() }
    if (!hasUrl) return false
    return messageType == MessageType.IMAGE ||
        messageType == MessageType.GIF ||
        messageType == MessageType.VIDEO ||
        messageType == MessageType.VIDEO_NOTE ||
        messageType == MessageType.VAULT_RECORDING
}

/**
 * Streams a chat media attachment (`IMAGE` / `GIF` / `VIDEO` / `VIDEO_NOTE` / `VAULT_RECORDING`)
 * directly into device `MediaStore` (`IS_PENDING = 1 -> 0` with cleanup on failure, zero `readBytes()`).
 */
suspend fun saveChatMessageMediaToDevice(
    context: Context,
    message: ChatMessage
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val rawUrl = message.mediaUrl?.takeIf { it.isNotBlank() }
            ?: message.mediaItems.firstOrNull { it.url.isNotBlank() }?.url
            ?: message.mediaUrls.firstOrNull { it.isNotBlank() }
            ?: error("Media URL unavailable")

        if (message.messageType == MessageType.VIDEO_NOTE) {
            return@runCatching LocalScreenRecorder.saveVideoNoteToGallery(
                context = context,
                sourceUrl = rawUrl,
                titleHint = "video_note"
            ).map { "Saved to Movies/Morgan" }.getOrThrow()
        }

        val ext: String
        val mime: String
        val dirName: String
        val collection: Uri
        when (message.messageType) {
            MessageType.GIF -> {
                ext = "gif"
                mime = "image/gif"
                dirName = "${Environment.DIRECTORY_PICTURES}/Morgan"
                collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
            }
            MessageType.VIDEO -> {
                ext = "mp4"
                mime = "video/mp4"
                dirName = "${Environment.DIRECTORY_MOVIES}/Morgan"
                collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
            }
            MessageType.VAULT_RECORDING -> {
                val urlExt = rawUrl.substringBefore('?').substringAfterLast('.', "").lowercase()
                ext = when (urlExt) {
                    "aac", "m4a", "mp3", "wav", "ogg" -> urlExt
                    else -> "m4a"
                }
                mime = when (ext) {
                    "aac" -> "audio/aac"
                    "mp3" -> "audio/mpeg"
                    "wav" -> "audio/wav"
                    "ogg" -> "audio/ogg"
                    else -> "audio/mp4"
                }
                dirName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Recordings/Morgan" else "Music/Morgan"
                collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
            }
            else -> {
                val urlExt = rawUrl.substringBefore('?').substringAfterLast('.', "").lowercase()
                ext = when (urlExt) {
                    "png", "webp", "jpg", "jpeg" -> if (urlExt == "jpeg") "jpg" else urlExt
                    else -> "jpg"
                }
                mime = when (ext) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }
                dirName = "${Environment.DIRECTORY_PICTURES}/Morgan"
                collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
            }
        }

        val fileName = "Morgan_${System.currentTimeMillis()}.$ext"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, dirName)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val targetUri = resolver.insert(collection, values) ?: error("Could not create gallery entry")
        try {
            val out = resolver.openOutputStream(targetUri) ?: error("Could not open output stream")
            out.use { sink ->
                when {
                    rawUrl.startsWith("http://", ignoreCase = true) || rawUrl.startsWith("https://", ignoreCase = true) -> {
                        val req = Request.Builder().url(rawUrl).build()
                        popupSaveHttpClient.newCall(req).execute().use { res ->
                            if (!res.isSuccessful) error("Download failed (HTTP ${res.code})")
                            val body = res.body?.byteStream() ?: error("Empty response")
                            body.copyTo(sink, bufferSize = 16 * 1024)
                        }
                    }
                    rawUrl.startsWith("file://", ignoreCase = true) -> {
                        val localPath = Uri.parse(rawUrl).path ?: error("Invalid file path")
                        FileInputStream(File(localPath)).use { input ->
                            input.copyTo(sink, bufferSize = 16 * 1024)
                        }
                    }
                    rawUrl.startsWith("content://", ignoreCase = true) -> {
                        resolver.openInputStream(Uri.parse(rawUrl))?.use { input ->
                            input.copyTo(sink, bufferSize = 16 * 1024)
                        } ?: error("Cannot read media URI")
                    }
                    else -> {
                        val localFile = File(rawUrl)
                        if (!localFile.exists()) error("Local file missing")
                        FileInputStream(localFile).use { input ->
                            input.copyTo(sink, bufferSize = 16 * 1024)
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(targetUri, values, null, null)
            }
            "Saved to $dirName"
        } catch (e: Exception) {
            runCatching { resolver.delete(targetUri, null, null) }
            throw e
        }
    }
}
