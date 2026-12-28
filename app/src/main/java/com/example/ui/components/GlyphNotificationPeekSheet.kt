package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingMotion
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.NothingPillBadge
import com.example.ui.theme.NothingTextStyles
import com.example.ui.theme.morganMachinedBevel
import com.example.ui.theme.morganSurfaceTexture
import com.example.ui.theme.nothingTokensFor
import com.example.ui.theme.resolveContrastForeground

/**
 * Frosted Nothing OS quick-peek sheet opened on long-pressing the `52.dp` Glyph Matrix strip.
 *
 * Strictly enforces privacy: locked chats never expose message text, media snippets, or a
 * `Mark Read` shortcut until unlocked via `ChatLockScreen`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlyphNotificationPeekSheet(
    item: GlyphNotificationItem,
    totalCount: Int,
    onOpen: (GlyphNotificationItem) -> Unit,
    onMarkRead: (GlyphNotificationItem) -> Unit,
    onDismissAlert: (GlyphNotificationItem) -> Unit,
    onNextAlert: () -> Unit,
    onDismissSheet: () -> Unit,
    tokens: NothingPaletteTokens = nothingTokensFor(
        isDark = MorganTheme.colors.isDark,
        accentMode = MorganTheme.appearanceStudio.accentMode
    )
) {
    val studioPrefs = MorganTheme.appearanceStudio
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissSheet,
        sheetState = sheetState,
        containerColor = tokens.surfaceCard,
        contentColor = tokens.inkPrimary,
        shape = RoundedCornerShape(topStart = NothingMotion.SheetCorner, topEnd = NothingMotion.SheetCorner),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(tokens.hairlineStrong, RoundedCornerShape(999.dp))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .morganSurfaceTexture(
                    textureIntensity = studioPrefs.textureIntensity,
                    surfaceStyle = studioPrefs.surfaceStyle,
                    isDark = tokens.isDark,
                    accentColor = tokens.signalAccent
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .testTag("glyph_notification_peek_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                GlyphMatrixIcon(
                    pattern = item.pattern,
                    gameKind = item.gameKind,
                    isLiveRed = item.isLiveRed,
                    sizeDp = 58.dp,
                    cornerRadius = 16.dp,
                    tokens = tokens
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    NothingPillBadge(
                        text = if (item.isLocked) "LOCKED • PRIVATE" else item.eyebrow,
                        isLive = item.isLiveRed,
                        isRed = item.isLiveRed,
                        tokens = tokens
                    )
                    Text(
                        text = if (item.isLocked) {
                            "New message hidden • Unlock with PIN"
                        } else {
                            item.headline
                        },
                        style = NothingTextStyles.SansPeerName.copy(
                            fontFamily = GeistSansFontFamily,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = tokens.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Full preview body panel (strictly masked when locked)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.surfaceElevated.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                    .morganMachinedBevel(cornerRadius = 16.dp, isDark = tokens.isDark, rimColor = tokens.hairline)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (item.isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = tokens.nothingRedText,
                            modifier = Modifier.padding(top = 2.dp).size(16.dp)
                        )
                    }
                    Text(
                        text = if (item.isLocked) {
                            "Content is masked while this chat is locked. Tap Open to verify your PIN."
                        } else {
                            item.fullBody.ifBlank { item.headline }
                        },
                        style = NothingTextStyles.SansBody.copy(
                            fontFamily = GeistSansFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        color = tokens.inkSecondary
                    )
                }
            }

            // Tactile industrial action bar (all >= 48.dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item.actionTarget != GlyphActionTarget.NONE) {
                    PeekActionButton(
                        label = if (item.isLocked) "UNLOCK" else "OPEN",
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        primary = true,
                        onClick = {
                            onDismissSheet()
                            onOpen(item)
                        },
                        tokens = tokens,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("glyph_peek_open_button")
                    )
                }
                if (item.canMarkRead && !item.isLocked) {
                    PeekActionButton(
                        label = "READ",
                        icon = Icons.Rounded.DoneAll,
                        primary = false,
                        onClick = {
                            onDismissSheet()
                            onMarkRead(item)
                        },
                        tokens = tokens,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("glyph_peek_mark_read_button")
                    )
                }
                if (item.pattern != GlyphPattern.IDLE) {
                    PeekActionButton(
                        label = "DISMISS",
                        icon = Icons.Rounded.Close,
                        primary = false,
                        onClick = {
                            onDismissSheet()
                            onDismissAlert(item)
                        },
                        tokens = tokens,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("glyph_peek_dismiss_button")
                    )
                }
                if (totalCount > 1) {
                    PeekActionButton(
                        label = "NEXT",
                        icon = Icons.Rounded.SkipNext,
                        primary = false,
                        onClick = {
                            onNextAlert()
                        },
                        tokens = tokens,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("glyph_peek_next_button")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PeekActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    tokens: NothingPaletteTokens,
    modifier: Modifier = Modifier
) {
    val bg = if (primary) tokens.signalAccent else tokens.surfaceElevated
    val contentTint = if (primary) resolveContrastForeground(tokens.signalAccent) else tokens.inkPrimary
    val rim = if (primary) tokens.signalAccent else tokens.hairlineStrong.copy(alpha = 0.7f)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, rim),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = NothingTextStyles.MonoPill.copy(fontSize = 10.sp),
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
