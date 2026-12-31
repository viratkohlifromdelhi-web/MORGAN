package com.example.ludo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingTokensFor

/**
 * Scrollable Material 3 Mode Rules / Info sheet explaining **Classical Ludo**, **Alpha Ludo**,
 * and every Alpha Ludo subtype in clear plain English.
 *
 * Styled for White Nothing OS (Ceramic Matte + Lucent Glass) by default with crisp Dark OLED
 * readability and >= 48.dp touch targets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LudoModeRulesSheet(
    activeRules: LudoRulesConfig,
    onDismiss: () -> Unit
) {
    val colors = MorganTheme.colors
    val tokens = nothingTokensFor(colors.isDark, MorganTheme.appearanceStudio.accentMode)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isClassicalActive = activeRules.mode == LudoMode.CLASSICAL

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceCard,
        contentColor = tokens.inkPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("ludo_mode_rules_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LUDO MODES & RULES",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        ),
                        color = tokens.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Active: ${activeRules.modeBadgeText} · 60s turn clock",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = tokens.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_mode_rules_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close rules",
                        tint = tokens.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Classical Ludo overview card
                ModeRuleInfoCard(
                    title = LudoMode.CLASSICAL.label,
                    badge = if (isClassicalActive) "ACTIVE" else "DEFAULT",
                    description = LudoMode.CLASSICAL.description,
                    icon = Icons.Rounded.GridView,
                    isHighlighted = isClassicalActive,
                    highlightAccent = tokens.inkPrimary,
                    surfaceColor = tokens.surfaceElevated,
                    borderColor = if (isClassicalActive) tokens.inkPrimary else tokens.hairline,
                    inkPrimary = tokens.inkPrimary,
                    inkSecondary = tokens.inkSecondary,
                    badgeTextColor = if (isClassicalActive) tokens.surfaceCard else tokens.inkSecondary,
                    badgeBgColor = if (isClassicalActive) tokens.inkPrimary else tokens.surfaceCard,
                    testTag = "ludo_rules_card_classical"
                )

                // Alpha Ludo umbrella card
                ModeRuleInfoCard(
                    title = LudoMode.ALPHA.label,
                    badge = if (!isClassicalActive) "ACTIVE" else "5 SUBTYPES",
                    description = LudoMode.ALPHA.description,
                    icon = Icons.Rounded.AutoAwesome,
                    isHighlighted = !isClassicalActive,
                    highlightAccent = tokens.nothingRed,
                    surfaceColor = tokens.surfaceElevated,
                    borderColor = if (!isClassicalActive) tokens.nothingRed else tokens.hairline,
                    inkPrimary = tokens.inkPrimary,
                    inkSecondary = tokens.inkSecondary,
                    badgeTextColor = if (!isClassicalActive) Color.White else tokens.nothingRed,
                    badgeBgColor = if (!isClassicalActive) tokens.nothingRed else tokens.nothingRed.copy(alpha = 0.12f),
                    testTag = "ludo_rules_card_alpha"
                )

                Text(
                    text = "ALPHA LUDO SUBTYPES",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = tokens.inkSecondary,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                )

                LudoAlphaSubtype.entries.forEach { subtype ->
                    val isSubActive = activeRules.mode == LudoMode.ALPHA && activeRules.alphaSubtype == subtype
                    val icon = when (subtype) {
                        LudoAlphaSubtype.DYNAMIC_ARENA -> Icons.Rounded.AutoAwesome
                        LudoAlphaSubtype.TWINS -> Icons.Rounded.Style
                        LudoAlphaSubtype.FAST_BLITZ -> Icons.Rounded.Speed
                        LudoAlphaSubtype.CHAOS_PARTY -> Icons.Rounded.Whatshot
                        LudoAlphaSubtype.TEAM_2V2 -> Icons.Rounded.Groups
                    }
                    ModeRuleInfoCard(
                        title = subtype.label,
                        badge = if (isSubActive) "ACTIVE" else subtype.shortBadge,
                        description = subtype.description,
                        icon = icon,
                        isHighlighted = isSubActive,
                        highlightAccent = tokens.nothingRed,
                        surfaceColor = tokens.surfaceElevated,
                        borderColor = if (isSubActive) tokens.nothingRed else tokens.hairline,
                        inkPrimary = tokens.inkPrimary,
                        inkSecondary = tokens.inkSecondary,
                        badgeTextColor = if (isSubActive) Color.White else tokens.inkSecondary,
                        badgeBgColor = if (isSubActive) tokens.nothingRed else tokens.surfaceCard,
                        testTag = "ludo_rules_card_${subtype.wire.lowercase()}"
                    )
                }
            }

            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                color = tokens.inkPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("ludo_mode_rules_done")
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GOT IT",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        ),
                        color = tokens.surfaceCard
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeRuleInfoCard(
    title: String,
    badge: String,
    description: String,
    icon: ImageVector,
    isHighlighted: Boolean,
    highlightAccent: Color,
    surfaceColor: Color,
    borderColor: Color,
    inkPrimary: Color,
    inkSecondary: Color,
    badgeTextColor: Color,
    badgeBgColor: Color,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surfaceColor,
        border = BorderStroke(if (isHighlighted) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isHighlighted) highlightAccent else inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBgColor
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp
                        ),
                        color = badgeTextColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(
                    lineHeight = 17.sp
                ),
                color = inkSecondary
            )
        }
    }
}
