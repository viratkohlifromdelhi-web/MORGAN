package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AccentMode
import com.example.data.AppearanceStudioPrefs
import com.example.data.BubbleStyle
import com.example.data.ChatBackdropIds
import com.example.data.DisplayFontPreset
import com.example.data.FeedbackManager
import com.example.data.GlyphPatternPreset
import com.example.data.MorganChatTheme
import com.example.data.SurfaceStyle
import com.example.data.TextureIntensity
import com.example.data.ThemePreferences
import com.example.ui.components.ChatThemeWallpaper
import com.example.ui.components.NothingReceiptTicks
import com.example.ui.components.NothingSeekSlider
import com.example.ui.theme.DotoDisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingDotDivider
import com.example.ui.theme.accentOverrideFor
import com.example.ui.theme.displayFontFamilyFor
import com.example.ui.theme.morganBounceClick
import com.example.ui.theme.morganMachinedBevel
import com.example.ui.theme.morganSurfaceTexture
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Short display label for a chat wallpaper backdrop ID.
 */
fun backdropShortLabel(backdropId: String): String = when (backdropId) {
    ChatBackdropIds.BLUEPRINT -> "Blueprint"
    ChatBackdropIds.LINEN -> "Linen"
    ChatBackdropIds.TOPO -> "Topo"
    ChatBackdropIds.ARCADE_GRID -> "Arcade"
    ChatBackdropIds.AURORA -> "Aurora"
    ChatBackdropIds.CUSTOM_PHOTO -> "Photo"
    else -> "Theme"
}

/**
 * Lightweight per-chat backdrop override sheet launched directly from the `⋮` overflow menu in
 * [ConversationPane]. Writes to [ThemePreferences.setPerChatBackdrop] so every chat can keep its
 * own bespoke procedural or gallery backdrop without changing the global default.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerChatBackdropPickerSheet(
    chatId: String,
    chatTheme: MorganChatTheme,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePreferences = remember(context) { ThemePreferences(context.applicationContext) }
    val studioPrefs = MorganTheme.appearanceStudio
    val isDark = MorganTheme.colors.isDark
    val tokens = remember(isDark, studioPrefs.accentMode) {
        nothingTokensFor(isDark = isDark, accentMode = studioPrefs.accentMode)
    }
    val currentId = studioPrefs.resolveBackdropForChat(chatId)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                themePreferences.updateAppearanceStudio { prefs ->
                    prefs.copy(
                        customPhotoUri = uri.toString(),
                        perChatBackdrops = prefs.perChatBackdrops + (chatId to ChatBackdropIds.CUSTOM_PHOTO)
                    )
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceCard,
        contentColor = tokens.inkPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("per_chat_backdrop_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "( 01 )  CHAT BACKDROP",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            letterSpacing = 1.2.sp
                        ).withTabularDigits(),
                        color = tokens.inkSecondary
                    )
                    Text(
                        text = "Override for this conversation",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = displayFontFamilyFor(studioPrefs.displayFontPreset),
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.inkPrimary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = tokens.inkSecondary
                    )
                }
            }

            BackdropStripSelector(
                chatTheme = chatTheme,
                selectedBackdropId = currentId,
                customPhotoUri = studioPrefs.customPhotoUri,
                customPhotoDim = studioPrefs.customPhotoDim,
                accentColor = tokens.signalAccent,
                cardBorder = tokens.hairline,
                labelColor = tokens.inkPrimary,
                onSelect = { id ->
                    FeedbackManager.playUiTap()
                    if (id == ChatBackdropIds.CUSTOM_PHOTO && studioPrefs.customPhotoUri.isBlank()) {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    } else {
                        scope.launch {
                            val override = if (id == studioPrefs.chatBackdropId) null else id
                            themePreferences.setPerChatBackdrop(chatId, override)
                        }
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, tokens.hairlineStrong),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = tokens.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (studioPrefs.customPhotoUri.isBlank()) "Pick Photo" else "Change Photo",
                        color = tokens.inkPrimary,
                        maxLines = 1
                    )
                }
                if (studioPrefs.perChatBackdrops.containsKey(chatId)) {
                    OutlinedButton(
                        onClick = {
                            FeedbackManager.playUiTap()
                            scope.launch { themePreferences.setPerChatBackdrop(chatId, null) }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, tokens.hairline),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(text = "Use Global", color = tokens.inkSecondary, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Full Appearance Studio sheet aligned with Nothing OS 5.0 design cues:
 * technical `( 01 )`..`( 07 )` indices, live hardware mini-preview card (with clock-free
 * `52.dp` Glyph strip preview), bundled offline fonts, GPU-cheap procedural backdrops,
 * custom gallery photo picker + dim scrim slider, and one-tap Reset to Nothing OS Default.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceStudioSheet(
    onDismiss: () -> Unit,
    themePreferences: ThemePreferences? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember(context, themePreferences) {
        themePreferences ?: ThemePreferences(context.applicationContext)
    }
    val prefs = MorganTheme.appearanceStudio
    val colors = MorganTheme.colors
    val isDark = colors.isDark
    val tokens = remember(isDark, prefs.accentMode) {
        nothingTokensFor(isDark = isDark, accentMode = prefs.accentMode)
    }
    val previewChatTheme = if (isDark) MorganChatTheme.NOTHING else MorganChatTheme.NOTHING_LIGHT
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                prefsRepo.updateAppearanceStudio { current ->
                    current.copy(
                        chatBackdropId = ChatBackdropIds.CUSTOM_PHOTO,
                        customPhotoUri = uri.toString()
                    )
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.bgBase,
        contentColor = tokens.inkPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("appearance_studio_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .morganSurfaceTexture(
                    textureIntensity = prefs.textureIntensity,
                    surfaceStyle = prefs.surfaceStyle,
                    isDark = isDark,
                    accentColor = tokens.signalAccent
                )
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "APPEARANCE STUDIO",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = displayFontFamilyFor(prefs.displayFontPreset),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = if (prefs.displayFontPreset == DisplayFontPreset.DOT_MATRIX) 1.4.sp else (-0.2).sp
                        ),
                        color = tokens.inkPrimary
                    )
                    Text(
                        text = "Live hardware customization · Instant apply",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily)
                            .withTabularDigits(),
                        color = tokens.inkSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Appearance Studio",
                        tint = tokens.inkSecondary
                    )
                }
            }

            // Live Mini-Preview Card (includes strictly clock-free 52.dp Glyph strip preview)
            AppearanceLivePreviewCard(
                prefs = prefs,
                chatTheme = previewChatTheme,
                isDark = isDark,
                tokens = tokens
            )

            NothingDotDivider(dotColor = tokens.hairline)

            // ( 01 ) Surface Style
            StudioSectionHeader(index = "01", title = "Surface Style", subtitle = prefs.surfaceStyle.displayLabel, tokens = tokens)
            StudioChoiceRow(
                items = SurfaceStyle.entries,
                selected = prefs.surfaceStyle,
                label = { it.displayLabel },
                tokens = tokens,
                onSelect = { style ->
                    FeedbackManager.playUiTap()
                    scope.launch { prefsRepo.updateAppearanceStudio { it.copy(surfaceStyle = style) } }
                }
            )

            // ( 02 ) Accent Mode
            StudioSectionHeader(index = "02", title = "Accent Mode", subtitle = prefs.accentMode.displayLabel, tokens = tokens)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentMode.entries.forEach { mode ->
                    val swatch = accentOverrideFor(mode = mode, isDark = isDark)
                    val isSelected = prefs.accentMode == mode
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            scope.launch { prefsRepo.updateAppearanceStudio { it.copy(accentMode = mode) } }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSelected) tokens.surfaceElevated else tokens.surfaceCard,
                        border = BorderStroke(
                            width = if (isSelected) 1.4.dp else 1.dp,
                            color = if (isSelected) swatch else tokens.hairline
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(1.dp, tokens.inkPrimary.copy(alpha = 0.25f), CircleShape)
                            )
                            Text(
                                text = mode.displayLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = tokens.inkPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // ( 03 ) Display Font Preset
            StudioSectionHeader(index = "03", title = "Display Font", subtitle = prefs.displayFontPreset.displayLabel, tokens = tokens)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DisplayFontPreset.entries.forEach { preset ->
                    val isSelected = prefs.displayFontPreset == preset
                    val fontFam = displayFontFamilyFor(preset)
                    Surface(
                        onClick = {
                            FeedbackManager.playUiTap()
                            scope.launch { prefsRepo.updateAppearanceStudio { it.copy(displayFontPreset = preset) } }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) tokens.surfaceElevated else tokens.surfaceCard,
                        border = BorderStroke(
                            width = if (isSelected) 1.4.dp else 1.dp,
                            color = if (isSelected) tokens.signalAccent else tokens.hairline
                        ),
                        modifier = Modifier.height(64.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Text(
                                text = "Aa 09",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = fontFam,
                                    fontWeight = if (preset == DisplayFontPreset.GOOEY_PLAYFUL) FontWeight.ExtraBold else FontWeight.Bold
                                ).withTabularDigits(),
                                color = if (isSelected) tokens.signalAccent else tokens.inkPrimary
                            )
                            Text(
                                text = preset.displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.inkSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // ( 04 ) Texture Intensity
            StudioSectionHeader(index = "04", title = "Texture Grain", subtitle = prefs.textureIntensity.displayLabel, tokens = tokens)
            StudioChoiceRow(
                items = TextureIntensity.entries,
                selected = prefs.textureIntensity,
                label = { it.displayLabel },
                tokens = tokens,
                onSelect = { intensity ->
                    FeedbackManager.playUiTap()
                    scope.launch { prefsRepo.updateAppearanceStudio { it.copy(textureIntensity = intensity) } }
                }
            )

            // ( 05 ) Chat Wallpaper Studio
            StudioSectionHeader(
                index = "05",
                title = "Chat Wallpaper",
                subtitle = backdropShortLabel(prefs.chatBackdropId),
                tokens = tokens
            )
            BackdropStripSelector(
                chatTheme = previewChatTheme,
                selectedBackdropId = prefs.chatBackdropId,
                customPhotoUri = prefs.customPhotoUri,
                customPhotoDim = prefs.customPhotoDim,
                accentColor = tokens.signalAccent,
                cardBorder = tokens.hairline,
                labelColor = tokens.inkPrimary,
                onSelect = { id ->
                    FeedbackManager.playUiTap()
                    if (id == ChatBackdropIds.CUSTOM_PHOTO && prefs.customPhotoUri.isBlank()) {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    } else {
                        scope.launch { prefsRepo.updateAppearanceStudio { it.copy(chatBackdropId = id) } }
                    }
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        FeedbackManager.playUiTap()
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, tokens.hairlineStrong),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = tokens.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (prefs.customPhotoUri.isBlank()) "Pick Gallery Photo" else "Change Photo",
                        color = tokens.inkPrimary,
                        maxLines = 1
                    )
                }
                if (prefs.customPhotoUri.isNotBlank()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Photo Scrim ${(prefs.customPhotoDim * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily)
                                .withTabularDigits(),
                            color = tokens.inkSecondary
                        )
                        NothingSeekSlider(
                            progress = prefs.customPhotoDim,
                            onSeek = { dim ->
                                scope.launch {
                                    prefsRepo.updateAppearanceStudio { it.copy(customPhotoDim = dim.coerceIn(0f, 0.9f)) }
                                }
                            },
                            tokens = tokens
                        )
                    }
                }
            }

            // ( 06 ) Bubble Shape & Density
            StudioSectionHeader(index = "06", title = "Bubble Geometry", subtitle = prefs.bubbleStyle.displayLabel, tokens = tokens)
            StudioChoiceRow(
                items = BubbleStyle.entries,
                selected = prefs.bubbleStyle,
                label = { it.displayLabel },
                tokens = tokens,
                onSelect = { style ->
                    FeedbackManager.playUiTap()
                    scope.launch { prefsRepo.updateAppearanceStudio { it.copy(bubbleStyle = style) } }
                }
            )

            // ( 07 ) Glyph Strip Style & Intensity (strictly clock-free)
            StudioSectionHeader(
                index = "07",
                title = "Glyph Strip",
                subtitle = "${prefs.glyphPattern.displayLabel} · ${(prefs.glyphIntensity * 100f).roundToInt()}%",
                tokens = tokens
            )
            StudioChoiceRow(
                items = GlyphPatternPreset.entries,
                selected = prefs.glyphPattern,
                label = { it.displayLabel },
                tokens = tokens,
                onSelect = { pattern ->
                    FeedbackManager.playUiTap()
                    scope.launch { prefsRepo.updateAppearanceStudio { it.copy(glyphPattern = pattern) } }
                }
            )
            NothingSeekSlider(
                progress = prefs.glyphIntensity,
                currentLabel = "DIM",
                totalLabel = "${(prefs.glyphIntensity * 100f).roundToInt()}%",
                onSeek = { intensity ->
                    scope.launch {
                        prefsRepo.updateAppearanceStudio { it.copy(glyphIntensity = intensity.coerceIn(0.1f, 1f)) }
                    }
                },
                tokens = tokens
            )

            NothingDotDivider(dotColor = tokens.hairline)

            // One-tap Reset to Nothing OS Default
            OutlinedButton(
                onClick = {
                    FeedbackManager.playUiTap()
                    scope.launch { prefsRepo.resetAppearanceStudioToNothingDefault() }
                },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, tokens.hairlineStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("appearance_reset_nothing_default")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = tokens.signalAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Reset to Nothing OS Default",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
            }
        }
    }
}

@Composable
private fun AppearanceLivePreviewCard(
    prefs: AppearanceStudioPrefs,
    chatTheme: MorganChatTheme,
    isDark: Boolean,
    tokens: com.example.ui.theme.NothingPaletteTokens
) {
    val cardRadius = 20.dp
    val bubbleCorner = when (prefs.bubbleStyle) {
        BubbleStyle.COMPACT_HARDWARE -> 10.dp
        BubbleStyle.EDITORIAL_MINIMAL -> 14.dp
        BubbleStyle.ROUNDED_PILL -> 20.dp
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(cardRadius))
            .morganMachinedBevel(cornerRadius = cardRadius, isDark = isDark, rimColor = tokens.hairlineStrong)
    ) {
        ChatThemeWallpaper(
            chatTheme = chatTheme,
            compactPreview = true,
            backdropId = prefs.chatBackdropId,
            customPhotoUri = prefs.customPhotoUri,
            customPhotoDim = prefs.customPhotoDim,
            isPaused = { true },
            modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Fixed 52.dp Glyph preview strip bar (strictly NO clock/time/date widget)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.surfaceGlass)
                    .border(1.dp, tokens.hairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(tokens.signalAccent.copy(alpha = prefs.glyphIntensity.coerceIn(0.25f, 1f)))
                    )
                    Text(
                        text = "MORGAN",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = DotoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        ),
                        color = tokens.inkPrimary
                    )
                }
                Text(
                    text = prefs.glyphPattern.displayLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        letterSpacing = 0.8.sp
                    ).withTabularDigits(),
                    color = tokens.inkSecondary
                )
            }

            // Mini chat bubble pair preview
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(bubbleCorner))
                        .background(tokens.surfaceCard.copy(alpha = 0.94f))
                        .border(1.dp, tokens.hairline, RoundedCornerShape(bubbleCorner))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "Hardware feel locked in.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = displayFontFamilyFor(prefs.displayFontPreset)
                        ),
                        color = tokens.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(bubbleCorner))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        tokens.signalAccent,
                                        tokens.signalAccent.copy(alpha = 0.86f)
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(bubbleCorner))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "04 / LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ).withTabularDigits(),
                            color = if (prefs.accentMode == AccentMode.MONO_PURE && isDark) Color.Black else Color.White
                        )
                        NothingReceiptTicks(
                            status = "seen",
                            sizeDp = 13.dp,
                            tokens = tokens.copy(
                                nothingRed = if (prefs.accentMode == AccentMode.MONO_PURE && isDark) Color.Black else Color.White
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioSectionHeader(
    index: String,
    title: String,
    subtitle: String,
    tokens: com.example.ui.theme.NothingPaletteTokens
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "( $index )",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ).withTabularDigits(),
                color = tokens.signalAccent
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily)
                .withTabularDigits(),
            color = tokens.inkSecondary
        )
    }
}

@Composable
private fun <T> StudioChoiceRow(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    tokens: com.example.ui.theme.NothingPaletteTokens,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            Surface(
                onClick = { onSelect(item) },
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) tokens.inkPrimary else tokens.surfaceCard,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) tokens.inkPrimary else tokens.hairline
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = label(item),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) tokens.bgBase else tokens.inkPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BackdropStripSelector(
    chatTheme: MorganChatTheme,
    selectedBackdropId: String,
    customPhotoUri: String,
    customPhotoDim: Float,
    accentColor: Color,
    cardBorder: Color,
    labelColor: Color,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ChatBackdropIds.all.forEach { id ->
            val isSelected = id == selectedBackdropId
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .width(74.dp)
                    .morganBounceClick(pressedScale = 0.95f, haptic = true, playSound = false) {
                        onSelect(id)
                    }
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 74.dp, height = 96.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) accentColor else cardBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    ChatThemeWallpaper(
                        chatTheme = chatTheme,
                        compactPreview = true,
                        backdropId = id,
                        customPhotoUri = customPhotoUri,
                        customPhotoDim = customPhotoDim,
                        isPaused = { true },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = com.example.ui.theme.resolveContrastForeground(accentColor),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                Text(
                    text = backdropShortLabel(id),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) accentColor else labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
