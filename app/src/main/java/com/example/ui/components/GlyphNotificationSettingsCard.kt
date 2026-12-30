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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingMotion
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.nothingTokensFor

private val SETTINGS_OBSIDIAN_ACTIVE = Color(0xFF141416)
private val SETTINGS_CERAMIC_INACTIVE = Color(0xFFEAEAE3)

/**
 * Compact Nothing OS settings card for the Home Glyph Matrix Strip:
 * - Toggle: Show Glyph Strip on Home (fixed 58dp)
 * - Toggle: Auto-Cycle Multiple Alerts
 * - Toggle: Show Greeting on Open (personalized launch wave/eyes/M sequence, no clock/date)
 * - Toggle: Multi-Purpose Auto-Switch (auto-spotlight live uploads, voice, turns & media)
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
    tokens: NothingPaletteTokens = nothingTokensFor(MorganTheme.colors.isDark),
    greetingOnOpen: Boolean = true,
    onToggleGreetingOnOpen: (Boolean) -> Unit = {},
    autoSwitchMode: Boolean = true,
    onToggleAutoSwitchMode: (Boolean) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val testPatterns = remember {
        listOf(
            GlyphPattern.GREETING,
            GlyphPattern.MESSAGE,
            GlyphPattern.LOCKED_MESSAGE,
            GlyphPattern.TYPING,
            GlyphPattern.GAME_INVITE,
            GlyphPattern.TICTACTOE,
            GlyphPattern.CALL_EVENT,
            GlyphPattern.MEDIA,
            GlyphPattern.UPLOAD,
            GlyphPattern.QUICK_ACTIONS,
            GlyphPattern.APP_UPDATE
        )
    }
    var selectedPreview by remember { mutableStateOf(GlyphPattern.GREETING) }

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
                .border(BorderStroke(1.dp, tokens.hairline), RoundedCornerShape(NothingMotion.CardCorner))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Toggle 1: Show Glyph Strip on Home
                GlyphSettingToggleRow(
                    title = "Show Glyph Strip on Home",
                    subtitle = "Fixed 58dp multi-purpose dot-matrix strip above filter bar",
                    checked = showGlyphStrip,
                    enabled = true,
                    onCheckedChange = onToggleShowGlyphStrip,
                    tokens = tokens,
                    switchTag = "glyph_strip_show_toggle"
                )

                GlyphSettingDivider(tokens)

                // Toggle 2: Auto-Cycle Multiple Alerts
                GlyphSettingToggleRow(
                    title = "Auto-Cycle Multiple Alerts",
                    subtitle = "Rotate queued alerts every 4.5s when idle",
                    checked = glyphAutoCycle,
                    enabled = showGlyphStrip,
                    onCheckedChange = onToggleGlyphAutoCycle,
                    tokens = tokens,
                    switchTag = "glyph_strip_autocycle_toggle"
                )

                GlyphSettingDivider(tokens)

                // Toggle 3: Show Greeting on Open
                GlyphSettingToggleRow(
                    title = "Show Greeting on Open",
                    subtitle = "Play friendly wave, eyes & name sequence on launch",
                    checked = greetingOnOpen,
                    enabled = showGlyphStrip,
                    onCheckedChange = onToggleGreetingOnOpen,
                    tokens = tokens,
                    switchTag = "glyph_strip_greeting_toggle"
                )

                GlyphSettingDivider(tokens)

                // Toggle 4: Multi-Purpose Auto-Switch
                GlyphSettingToggleRow(
                    title = "Multi-Purpose Auto-Switch",
                    subtitle = "Spotlight live uploads, voice, turns & media automatically",
                    checked = autoSwitchMode,
                    enabled = showGlyphStrip,
                    onCheckedChange = onToggleAutoSwitchMode,
                    tokens = tokens,
                    switchTag = "glyph_strip_autoswitch_toggle"
                )

                GlyphSettingDivider(tokens)

                // Interactive Pattern Tester
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GlyphMatrixIcon(
                        pattern = selectedPreview,
                        gameKind = when (selectedPreview) {
                            GlyphPattern.GAME_INVITE -> GlyphGameKind.LUDO
                            GlyphPattern.TICTACTOE -> GlyphGameKind.TICTACTOE
                            else -> null
                        },
                        isLiveRed = true,
                        sizeDp = 46.dp,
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
                        val chipBg = when {
                            isSelected && tokens.isDark -> Color.White
                            isSelected -> SETTINGS_OBSIDIAN_ACTIVE
                            tokens.isDark -> tokens.surfaceElevated
                            else -> SETTINGS_CERAMIC_INACTIVE
                        }
                        val chipFg = when {
                            isSelected && tokens.isDark -> SETTINGS_OBSIDIAN_ACTIVE
                            isSelected -> Color.White
                            else -> tokens.inkPrimary
                        }
                        val chipBorder = when {
                            isSelected -> tokens.nothingRed
                            else -> tokens.hairline
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = chipBg,
                            border = BorderStroke(1.dp, chipBorder),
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
                                        letterSpacing = 0.8.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = chipFg,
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

@Composable
private fun GlyphSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tokens: NothingPaletteTokens,
    switchTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = NothingTextStyles.SansPeerName.copy(
                    fontFamily = GeistSansFontFamily,
                    fontSize = 14.5.sp
                ),
                color = if (enabled) tokens.inkPrimary else tokens.inkTertiary
            )
            Text(
                text = subtitle,
                style = NothingTextStyles.SansBody.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = tokens.inkSecondary
            )
        }
        NothingToggleSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            tokens = tokens,
            modifier = Modifier.testTag(switchTag)
        )
    }
}

@Composable
private fun GlyphSettingDivider(tokens: NothingPaletteTokens) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(tokens.hairline.copy(alpha = 0.7f))
    )
}
