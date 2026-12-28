package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GlyphPatternPreset
import com.example.data.ThemePreferences
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingMotion
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.morganMachinedBevel
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Compact Nothing OS settings card for the Home Glyph Matrix Notification Preview strip:
 * - Toggle: Show Glyph Strip on Home
 * - Toggle: Auto-Cycle Multiple Alerts
 * - Style & Intensity controls synced live to Appearance Studio
 * - Interactive "Test Glyph Patterns" chip row with live 7×7 animated preview & haptic tick
 * - Privacy note confirming locked chats always mask message text
 */
@Composable
fun GlyphNotificationSettingsCard(
    showGlyphStrip: Boolean,
    glyphAutoCycle: Boolean,
    onToggleShowGlyphStrip: (Boolean) -> Unit,
    onToggleGlyphAutoCycle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tokens: NothingPaletteTokens = nothingTokensFor(
        isDark = MorganTheme.colors.isDark,
        accentMode = MorganTheme.appearanceStudio.accentMode
    )
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember(context) { ThemePreferences(context.applicationContext) }
    val studioPrefs = MorganTheme.appearanceStudio
    val haptic = LocalHapticFeedback.current
    val testPatterns = remember {
        listOf(
            GlyphPattern.MESSAGE,
            GlyphPattern.LOCKED_MESSAGE,
            GlyphPattern.TYPING,
            GlyphPattern.GAME_INVITE,
            GlyphPattern.CALL_EVENT,
            GlyphPattern.AUDIO_PLAYING,
            GlyphPattern.APP_UPDATE
        )
    }
    var selectedPreview by remember { mutableStateOf(GlyphPattern.MESSAGE) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_glyph_settings_section")
    ) {
        Text(
            text = "GLYPH NOTIFICATION STRIP",
            style = NothingTextStyles.MonoMeta.copy(
                fontSize = 10.5.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = tokens.inkSecondary,
            modifier = Modifier.padding(start = 4.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.surfaceCard, RoundedCornerShape(NothingMotion.CardCorner))
                .morganMachinedBevel(cornerRadius = NothingMotion.CardCorner, isDark = tokens.isDark, rimColor = tokens.hairline)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Toggle 1: Show Glyph Strip on Home
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Show Glyph Strip on Home",
                            style = NothingTextStyles.SansPeerName.copy(
                                fontFamily = GeistSansFontFamily,
                                fontSize = 14.5.sp
                            ),
                            color = tokens.inkPrimary
                        )
                        Text(
                            text = "Fixed 52dp dot-matrix alert preview above filter bar",
                            style = NothingTextStyles.SansBody.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = tokens.inkSecondary
                        )
                    }
                    NothingToggleSwitch(
                        checked = showGlyphStrip,
                        onCheckedChange = onToggleShowGlyphStrip,
                        tokens = tokens,
                        modifier = Modifier.testTag("glyph_strip_show_toggle")
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(tokens.hairline.copy(alpha = 0.7f))
                )

                // Toggle 2: Auto-Cycle Multiple Alerts
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Auto-Cycle Multiple Alerts",
                            style = NothingTextStyles.SansPeerName.copy(
                                fontFamily = GeistSansFontFamily,
                                fontSize = 14.5.sp
                            ),
                            color = if (showGlyphStrip) tokens.inkPrimary else tokens.inkTertiary
                        )
                        Text(
                            text = "Rotate queued alerts every 4.5s when idle",
                            style = NothingTextStyles.SansBody.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = tokens.inkSecondary
                        )
                    }
                    NothingToggleSwitch(
                        checked = glyphAutoCycle,
                        enabled = showGlyphStrip,
                        onCheckedChange = onToggleGlyphAutoCycle,
                        tokens = tokens,
                        modifier = Modifier.testTag("glyph_strip_autocycle_toggle")
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(tokens.hairline.copy(alpha = 0.7f))
                )

                // Appearance Studio Glyph Style & Intensity (synced live; strictly clock-free 52.dp strip)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "STRIP STYLE",
                            style = NothingTextStyles.MonoPill.copy(fontSize = 9.5.sp, letterSpacing = 1.0.sp),
                            color = tokens.inkSecondary
                        )
                        Text(
                            text = "${studioPrefs.glyphPattern.displayLabel} · ${(studioPrefs.glyphIntensity * 100f).roundToInt()}%",
                            style = NothingTextStyles.MonoPill.copy(fontSize = 9.5.sp, letterSpacing = 0.6.sp),
                            color = tokens.signalAccent
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        GlyphPatternPreset.entries.forEach { preset ->
                            val isSelected = studioPrefs.glyphPattern == preset
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSelected) tokens.inkPrimary else tokens.surfaceElevated,
                                border = BorderStroke(1.dp, if (isSelected) tokens.inkPrimary else tokens.hairline),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable(enabled = showGlyphStrip) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        scope.launch {
                                            prefsRepo.updateAppearanceStudio { it.copy(glyphPattern = preset) }
                                        }
                                    }
                                    .testTag("glyph_studio_preset_${preset.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = preset.displayLabel.uppercase(),
                                        style = NothingTextStyles.MonoPill.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                                        color = if (isSelected) tokens.bgBase else tokens.inkPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    NothingSeekSlider(
                        progress = studioPrefs.glyphIntensity,
                        currentLabel = "INTENSITY",
                        totalLabel = "${(studioPrefs.glyphIntensity * 100f).roundToInt()}%",
                        enabled = showGlyphStrip,
                        onSeek = { intensity ->
                            scope.launch {
                                prefsRepo.updateAppearanceStudio {
                                    it.copy(glyphIntensity = intensity.coerceIn(0.1f, 1f))
                                }
                            }
                        },
                        tokens = tokens
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(tokens.hairline.copy(alpha = 0.7f))
                )

                // Interactive Pattern Tester
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GlyphMatrixIcon(
                        pattern = selectedPreview,
                        gameKind = if (selectedPreview == GlyphPattern.GAME_INVITE) GlyphGameKind.LUDO else null,
                        isLiveRed = true,
                        sizeDp = 44.dp,
                        cornerRadius = 12.dp,
                        tokens = tokens
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TEST GLYPH PATTERNS",
                            style = NothingTextStyles.MonoPill.copy(fontSize = 9.5.sp, letterSpacing = 1.0.sp),
                            color = tokens.inkSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Tap a signal below to preview the 7×7 LED animation",
                            style = NothingTextStyles.SansBody.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = tokens.inkTertiary
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    testPatterns.forEach { pattern ->
                        val isSelected = selectedPreview == pattern
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSelected) tokens.nothingRedDim else tokens.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) tokens.nothingRed else tokens.hairline
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedPreview = pattern
                                }
                                .testTag("glyph_test_chip_${pattern.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = pattern.chipLabel,
                                    style = NothingTextStyles.MonoPill.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = if (isSelected) tokens.nothingRedText else tokens.inkPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                }

                Text(
                    text = "Locked chats always mask message text on the Glyph strip.",
                    style = NothingTextStyles.SansBody.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    color = tokens.inkTertiary
                )
            }
        }
    }
}
