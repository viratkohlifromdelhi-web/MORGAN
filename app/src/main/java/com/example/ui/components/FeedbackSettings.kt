package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEventKind
import com.example.data.feedback.FeedbackLevel
import com.example.data.feedback.FeedbackPreferencesState
import com.example.data.feedback.HapticKind
import com.example.data.feedback.HapticStrength
import com.example.data.feedback.ReduceMotionPreference
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MorganMotion
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganDisplayFont
import com.example.ui.theme.withTabularDigits
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Shared Sound & Touch settings sheet reusable across Magazine Profile and in-game toolbars.
 * All toggles and sliders bind directly to [FeedbackManager.preferencesState] and run previews
 * through the live production policy engine.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSettingsModalSheet(
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sound & touch",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = morganDisplayFont(),
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Soft contacts, gentle haptics & motion comfort",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                IconButton(
                    onClick = {
                        FeedbackManager.playUiClose()
                        onDismiss()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Sound & touch settings",
                        tint = colors.textSecondary
                    )
                }
            }

            FeedbackSettingsSection(showMasterToggles = true)
        }
    }
}

/**
 * Complete Sound & Touch controls with live animated preview cards (`Tap`, `Send`, `Game piece`).
 * Works comfortably at 200% font scale and landscape orientation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackSettingsSection(
    modifier: Modifier = Modifier,
    showMasterToggles: Boolean = false
) {
    val colors = MorganTheme.colors
    val prefs by FeedbackManager.preferencesState.collectAsStateWithLifecycle()
    var showFineTuning by remember { mutableStateOf(false) }

    MorganTonalCard(
        containerColor = colors.surface,
        cornerRadius = 20.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("feedback_settings_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (showMasterToggles) {
                MasterToggleRow(
                    icon = if (prefs.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    title = "Sounds",
                    subtitle = "App contacts, chat cues & game sounds",
                    checked = prefs.soundEnabled,
                    onCheckedChange = { enabled ->
                        FeedbackManager.setSoundEnabled(enabled)
                        if (enabled) FeedbackManager.playUiSelect()
                    },
                    tag = "settings_sheet_sounds_switch"
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                MasterToggleRow(
                    icon = Icons.Rounded.Vibration,
                    title = "Haptics",
                    subtitle = "Gentle touch confirmation across UI & boards",
                    checked = prefs.hapticsEnabled,
                    onCheckedChange = { enabled ->
                        FeedbackManager.setHapticsEnabled(enabled)
                        if (enabled) FeedbackManager.playUiHapticOnly(HapticKind.H2)
                    },
                    tag = "settings_sheet_haptics_switch"
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            }

            // Category level pickers
            FeedbackLevelSelector(
                label = "Everyday taps",
                selected = prefs.uiLevel,
                enabled = prefs.soundEnabled,
                tagPrefix = "ui_level",
                onSelect = { level ->
                    FeedbackManager.setUiLevel(level)
                    if (level != FeedbackLevel.OFF) {
                        FeedbackManager.preview(FeedbackEventKind.UI_SELECT)
                    }
                }
            )

            FeedbackLevelSelector(
                label = "Messages",
                selected = prefs.messageLevel,
                enabled = prefs.soundEnabled,
                tagPrefix = "msg_level",
                onSelect = { level ->
                    FeedbackManager.setMessageLevel(level)
                    if (level != FeedbackLevel.OFF) {
                        FeedbackManager.preview(FeedbackEventKind.MSG_LOCAL_SEND)
                    }
                }
            )

            FeedbackLevelSelector(
                label = "Game effects",
                selected = prefs.gameLevel,
                enabled = prefs.soundEnabled,
                tagPrefix = "game_level",
                onSelect = { level ->
                    FeedbackManager.setGameLevel(level)
                    if (level != FeedbackLevel.OFF) {
                        FeedbackManager.preview(FeedbackEventKind.GAME_BOARD_LAND)
                    }
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showFineTuning = !showFineTuning }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Fine-tune feedback", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary)
                    Text("Volume, haptic strength, motion & previews", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
                Text(if (showFineTuning) "Hide" else "Show", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.primary)
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            SoundboardPreviewStrip(enabled = prefs.soundEnabled && prefs.soundboardEnabled)

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            ReactionPanelCustomizerSection()

            if (showFineTuning) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            // Soundboard toggle + volume cap
            SoundboardCapControls(prefs = prefs)

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            // Haptic strength
            HapticStrengthSelector(
                selected = prefs.hapticStrength,
                enabled = prefs.hapticsEnabled,
                onSelect = { strength ->
                    FeedbackManager.setHapticStrength(strength)
                    if (prefs.hapticsEnabled) {
                        FeedbackManager.playUiHapticOnly(HapticKind.H2)
                    }
                }
            )

            // Reduce motion override
            ReduceMotionSelector(
                selected = prefs.reduceMotionOverride,
                onSelect = { pref ->
                    FeedbackManager.setReduceMotionOverride(pref)
                    FeedbackManager.playUiSelect()
                }
            )

            // Quiet while typing
            MasterToggleRow(
                icon = Icons.Rounded.TouchApp,
                title = "Quiet while typing",
                subtitle = "Mute incoming cues while drafting a message",
                checked = prefs.quietWhileTyping,
                onCheckedChange = { enabled ->
                    FeedbackManager.setQuietWhileTyping(enabled)
                    if (enabled) FeedbackManager.playUiSelect() else FeedbackManager.playUiClose()
                },
                tag = "settings_quiet_while_typing_switch"
            )

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            // Live animated preview cards: Tap, Send, Game piece
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Preview",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = morganDisplayFont(),
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TapPreviewCard(modifier = Modifier.weight(1f, fill = true).defaultMinSize(minWidth = 88.dp))
                    SendPreviewCard(modifier = Modifier.weight(1f, fill = true).defaultMinSize(minWidth = 88.dp))
                    GamePiecePreviewCard(modifier = Modifier.weight(1f, fill = true).defaultMinSize(minWidth = 88.dp))
                }
            }

            OutlinedButton(
                onClick = {
                    FeedbackManager.restoreGentleDefaults()
                    FeedbackManager.playUiSelect()
                },
                border = BorderStroke(1.dp, colors.hairline),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("restore_gentle_defaults_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Restore gentle defaults",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            }
        }
    }
}

@Composable
private fun MasterToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    val colors = MorganTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        NothingToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            useRedAccent = colors.isNothing,
            tokens = com.example.ui.theme.nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode),
            modifier = Modifier
                .semantics {
                    contentDescription = title
                    stateDescription = if (checked) "On" else "Off"
                }
                .testTag(tag)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackLevelSelector(
    label: String,
    selected: FeedbackLevel,
    enabled: Boolean,
    tagPrefix: String,
    onSelect: (FeedbackLevel) -> Unit
) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Text(
                text = selected.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) colors.primary else colors.textSecondary
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FeedbackLevel.entries.forEach { level ->
                val isSelected = selected == level
                ChoiceChipButton(
                    label = level.label,
                    selected = isSelected,
                    enabled = enabled,
                    reducedMotion = reducedMotion,
                    tag = "${tagPrefix}_${level.name.lowercase()}",
                    onClick = { if (!isSelected) onSelect(level) },
                    modifier = Modifier.weight(1f, fill = true).defaultMinSize(minWidth = 64.dp)
                )
            }
        }
    }
}

@Composable
private fun SoundboardCapControls(prefs: FeedbackPreferencesState) {
    val colors = MorganTheme.colors
    val sliderTokens = com.example.ui.theme.nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode).let {
        it.copy(
            nothingRed = colors.primary,
            dotMatrixActive = colors.primary,
            hairlineStrong = colors.hairline.copy(alpha = 0.72f)
        )
    }
    var lastDetentNs by remember { mutableLongStateOf(0L) }
    var lastBucket by remember { mutableIntStateOf((prefs.soundboardVolumeCap * 4f).roundToInt()) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MasterToggleRow(
            icon = Icons.AutoMirrored.Rounded.VolumeUp,
            title = "Soundboard clips",
            subtitle = "Explicit game clips stay opt-in (cap ${(prefs.soundboardVolumeCap * 100).roundToInt()}%)",
            checked = prefs.soundboardEnabled,
            onCheckedChange = { enabled ->
                FeedbackManager.setSoundboardEnabled(enabled)
                if (enabled) FeedbackManager.playUiSelect()
            },
            tag = "settings_soundboard_switch"
        )
        NothingSeekSlider(
            progress = ((prefs.soundboardVolumeCap - 0.1f) / 0.9f).coerceIn(0f, 1f),
            onSeek = { frac ->
                val clamped = (0.1f + frac * 0.9f).coerceIn(0.1f, 1.0f)
                FeedbackManager.setSoundboardVolumeCap(clamped)
                val bucket = (clamped * 4f).roundToInt()
                val now = System.nanoTime()
                if (bucket != lastBucket && (now - lastDetentNs) >= 120_000_000L) {
                    lastBucket = bucket
                    lastDetentNs = now
                    FeedbackManager.playUiHapticOnly(HapticKind.H1)
                }
            },
            enabled = prefs.soundEnabled && prefs.soundboardEnabled,
            currentLabel = "10%",
            totalLabel = "${(prefs.soundboardVolumeCap * 100).roundToInt()}%",
            tokens = sliderTokens,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Soundboard volume cap"
                    stateDescription = "${(prefs.soundboardVolumeCap * 100).roundToInt()} percent"
                }
                .testTag("settings_soundboard_cap_slider")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HapticStrengthSelector(
    selected: HapticStrength,
    enabled: Boolean,
    onSelect: (HapticStrength) -> Unit
) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Strength",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Text(
                text = selected.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) colors.primary else colors.textSecondary
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HapticStrength.entries.forEach { strength ->
                val isSelected = selected == strength
                ChoiceChipButton(
                    label = strength.label,
                    selected = isSelected,
                    enabled = enabled,
                    reducedMotion = reducedMotion,
                    tag = "haptic_strength_${strength.name.lowercase()}",
                    onClick = { if (!isSelected) onSelect(strength) },
                    modifier = Modifier.weight(1f, fill = true).defaultMinSize(minWidth = 72.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReduceMotionSelector(
    selected: ReduceMotionPreference,
    onSelect: (ReduceMotionPreference) -> Unit
) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Reduce motion",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                ReduceMotionPreference.FOLLOW_SYSTEM to "Follow system",
                ReduceMotionPreference.REDUCE to "Always reduce"
            ).forEach { (pref, title) ->
                val isSelected = selected == pref
                ChoiceChipButton(
                    label = title,
                    selected = isSelected,
                    enabled = true,
                    reducedMotion = reducedMotion,
                    tag = "reduce_motion_${pref.name.lowercase()}",
                    onClick = { if (!isSelected) onSelect(pref) },
                    modifier = Modifier.weight(1f, fill = true).defaultMinSize(minWidth = 110.dp)
                )
            }
        }
    }
}

@Composable
private fun ChoiceChipButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    reducedMotion: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MorganTheme.colors
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primary.copy(alpha = if (enabled) 0.14f else 0.08f) else colors.surfaceElevated,
        animationSpec = if (reducedMotion) snap() else tween(120),
        label = "chip_bg"
    )
    val borderColor = if (selected && enabled) colors.primary.copy(alpha = 0.55f) else colors.hairline
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .morganBounceClick(
                pressedScale = 0.968f,
                enabled = enabled,
                playSound = false,
                haptic = false,
                onClick = onClick
            )
            .semantics {
                role = Role.RadioButton
                stateDescription = if (selected) "Selected" else "Not selected"
            }
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (enabled) colors.primary else colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = when {
                    !enabled -> colors.textSecondary.copy(alpha = 0.6f)
                    selected -> colors.primary
                    else -> colors.textPrimary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TapPreviewCard(modifier: Modifier = Modifier) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    var pulseTrigger by remember { mutableIntStateOf(0) }
    val scale = remember { Animatable(1f) }
    val tintAlpha = remember { Animatable(0f) }

    LaunchedEffect(pulseTrigger, reducedMotion) {
        if (pulseTrigger <= 0) return@LaunchedEffect
        if (reducedMotion) {
            scale.snapTo(1f)
            tintAlpha.snapTo(0.14f)
            kotlinx.coroutines.delay(90L)
            tintAlpha.snapTo(0f)
        } else {
            launch {
                scale.snapTo(0.968f)
                scale.animateTo(1f, MorganMotion.TactilePressSpring)
            }
            tintAlpha.snapTo(0.12f)
            tintAlpha.animateTo(0f, tween(140))
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(RoundedCornerShape(14.dp))
            .morganBounceClick(playSound = false, haptic = false) {
                pulseTrigger++
                FeedbackManager.preview(FeedbackEventKind.UI_CONTACT)
            }
            .testTag("preview_tap_btn")
    ) {
        Box(
            modifier = Modifier
                .background(colors.textPrimary.copy(alpha = tintAlpha.value))
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Tap",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SendPreviewCard(modifier: Modifier = Modifier) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var trigger by remember { mutableIntStateOf(0) }
    val liftProgress = remember { Animatable(0f) }

    LaunchedEffect(trigger, reducedMotion) {
        if (trigger <= 0) return@LaunchedEffect
        if (reducedMotion) {
            liftProgress.snapTo(0f)
        } else {
            liftProgress.snapTo(0f)
            liftProgress.animateTo(1f, tween(durationMillis = 85, easing = MorganMotion.ArriveEasing))
            liftProgress.animateTo(0f, tween(durationMillis = 155, easing = MorganMotion.ExitEasing))
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .clip(RoundedCornerShape(14.dp))
            .morganBounceClick(playSound = false, haptic = false) {
                trigger++
                FeedbackManager.preview(FeedbackEventKind.MSG_LOCAL_SEND)
            }
            .testTag("preview_send_btn")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = null,
                tint = colors.success,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        val p = liftProgress.value
                        val endSign = if (isRtl) -1f else 1f
                        translationX = 3.dp.toPx() * p * endSign
                        translationY = -3.dp.toPx() * p
                    }
            )
            Text(
                text = "Send",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GamePiecePreviewCard(modifier: Modifier = Modifier) {
    val colors = MorganTheme.colors
    val reducedMotion = LocalReducedMotion.current
    var trigger by remember { mutableIntStateOf(0) }
    val squashX = remember { Animatable(1f) }
    val squashY = remember { Animatable(1f) }
    val shadowMult = remember { Animatable(1f) }

    LaunchedEffect(trigger, reducedMotion) {
        if (trigger <= 0) return@LaunchedEffect
        if (reducedMotion) {
            squashX.snapTo(1f)
            squashY.snapTo(1f)
            shadowMult.snapTo(1f)
        } else {
            launch { squashX.animateTo(1.035f, tween(40)); squashX.animateTo(1f, tween(90)) }
            launch { squashY.animateTo(0.965f, tween(40)); squashY.animateTo(1f, tween(90)) }
            shadowMult.animateTo(0.80f, tween(40))
            shadowMult.animateTo(1f, tween(90))
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .clip(RoundedCornerShape(14.dp))
            .morganBounceClick(playSound = false, haptic = false) {
                trigger++
                FeedbackManager.preview(FeedbackEventKind.GAME_BOARD_LAND)
            }
            .testTag("preview_game_piece_btn")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .shadow(elevation = (4f * shadowMult.value).dp, shape = CircleShape)
                    .graphicsLayer {
                        scaleX = squashX.value
                        scaleY = squashY.value
                    }
                    .clip(CircleShape)
                    .background(colors.gold)
                    .border(1.5.dp, colors.onPrimary, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Casino,
                    contentDescription = null,
                    tint = Color(0xFF141210),
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = "Game piece",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    }
}
