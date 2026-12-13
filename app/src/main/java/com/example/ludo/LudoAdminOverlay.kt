package com.example.ludo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.admin.AdminSettings
import com.example.data.FeedbackManager
import com.example.data.feedback.HapticKind
import com.example.ui.theme.EspressoAccentGold
import com.example.ui.theme.EspressoDanger
import com.example.ui.theme.EspressoOnPrimary
import com.example.ui.theme.EspressoPrimary
import com.example.ui.theme.EspressoSecondary
import com.example.ui.theme.EspressoSurface
import com.example.ui.theme.EspressoTextPrimary
import kotlinx.coroutines.flow.StateFlow

/**
 * Decoupled floating Ludo Admin Dock + optional Party Mode Custom Dice Bar.
 * Collects admin/queued StateFlows internally so toggling or queuing NEVER recomposes LudoBoardCanvas.
 */
@Composable
fun LudoAdminOverlay(
    isAdmin: Boolean,
    adminSettings: AdminSettings,
    allowCustomDiceForAll: Boolean,
    isMatchFinished: Boolean,
    mySeat: Int?,
    isMyRollPhase: Boolean,
    orderedPlayers: List<LudoPlayer>,
    queuedDiceFlow: StateFlow<Int?>,
    isAdminDockExpandedFlow: StateFlow<Boolean>,
    adminOverridesFlow: StateFlow<LudoAdminOverrides>,
    onQueueDice: (Int?) -> Unit,
    onDirectRollDice: (Int) -> Unit,
    onCloseAdminDock: () -> Unit,
    onToggleAutoLucky: (Boolean) -> Unit,
    onToggleTokenShield: (Boolean) -> Unit,
    onToggleNoTripleSix: (Boolean) -> Unit,
    onSetOpponentNextDice: (seat: Int, diceOrNull: Int?) -> Unit,
    onForceUnlockToken: () -> Unit,
    onGrantExtraTurn: () -> Unit,
    onJumpTokenHome: () -> Unit,
    onPanicPlayNormal: () -> Unit,
    embeddedInSidePane: Boolean = false,
    modifier: Modifier = Modifier
) {
    val queuedDice by queuedDiceFlow.collectAsStateWithLifecycle()
    val isAdminDockExpanded by isAdminDockExpandedFlow.collectAsStateWithLifecycle()
    val adminOverrides by adminOverridesFlow.collectAsStateWithLifecycle()

    val isAdminActive = isAdmin && adminSettings.masterEnabled && !isMatchFinished
    val showPartyCustomStrip = !isAdminActive && allowCustomDiceForAll && !isMatchFinished && mySeat != null

    if (!isAdminActive && !showPartyCustomStrip) return

    var showMoreDrawer by remember(isAdminDockExpanded) { mutableStateOf(false) }
    val hasVisibleBar = (isAdminActive && isAdminDockExpanded) || showPartyCustomStrip

    val containerModifier = if (embeddedInSidePane) {
        modifier
            .fillMaxWidth()
            .padding(
                top = if (hasVisibleBar) 6.dp else 0.dp,
                bottom = if (hasVisibleBar) 4.dp else 0.dp
            )
    } else {
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 114.dp, start = 10.dp, end = 10.dp)
    }

    Column(
        modifier = containerModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isAdminActive) {
            // Collapsible Admin Power Drawer (More Controls)
            AnimatedVisibility(
                visible = isAdminDockExpanded && showMoreDrawer,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                AdminPowerDrawer(
                    adminSettings = adminSettings,
                    mySeat = mySeat,
                    orderedPlayers = orderedPlayers,
                    adminOverrides = adminOverrides,
                    onToggleAutoLucky = onToggleAutoLucky,
                    onToggleTokenShield = onToggleTokenShield,
                    onToggleNoTripleSix = onToggleNoTripleSix,
                    onSetOpponentNextDice = onSetOpponentNextDice,
                    onForceUnlockToken = onForceUnlockToken,
                    onGrantExtraTurn = onGrantExtraTurn,
                    onJumpTokenHome = onJumpTokenHome,
                    onPanicPlayNormal = {
                        showMoreDrawer = false
                        onPanicPlayNormal()
                    },
                    onCloseDrawer = { showMoreDrawer = false }
                )
            }

            // Slim Floating Discreet Admin Dock
            AnimatedVisibility(
                visible = isAdminDockExpanded,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                AdminCompactDiceDock(
                    showManualNumbers = adminSettings.manualDicePicker,
                    autoLuckyActive = adminSettings.autoLuckyEnabled,
                    shieldActive = adminSettings.tokenShieldEnabled,
                    queuedDice = queuedDice,
                    isMyRollPhase = isMyRollPhase,
                    isMoreOpen = showMoreDrawer,
                    onQueueDice = onQueueDice,
                    onDirectRollDice = onDirectRollDice,
                    onToggleMore = { showMoreDrawer = !showMoreDrawer },
                    onCollapseDock = {
                        showMoreDrawer = false
                        onCloseAdminDock()
                    }
                )
            }
        } else if (showPartyCustomStrip) {
            // Optional Party Custom Dice Mode for All Players (ONLY 1..6 + Rnd; zero Admin powers)
            PartyCustomDiceStrip(
                queuedDice = queuedDice,
                isMyRollPhase = isMyRollPhase,
                onQueueDice = onQueueDice,
                onDirectRollDice = onDirectRollDice
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AdminCompactDiceDock(
    showManualNumbers: Boolean,
    autoLuckyActive: Boolean,
    shieldActive: Boolean,
    queuedDice: Int?,
    isMyRollPhase: Boolean,
    isMoreOpen: Boolean,
    onQueueDice: (Int?) -> Unit,
    onDirectRollDice: (Int) -> Unit,
    onToggleMore: () -> Unit,
    onCollapseDock: () -> Unit
) {
    // Routed exclusively through FeedbackManager so app haptics setting governs all tactile feedback.

    Surface(
        shape = CircleShape,
        color = EspressoSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, EspressoTextPrimary.copy(alpha = 0.14f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(max = 460.dp)
            .testTag("ludo_admin_dock")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (showManualNumbers) {
                for (num in 1..6) {
                    val selected = queuedDice == num
                    Surface(
                        shape = CircleShape,
                        color = if (selected) EspressoAccentGold else EspressoTextPrimary.copy(alpha = 0.10f),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) EspressoTextPrimary else EspressoTextPrimary.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    FeedbackManager.playUiHapticOnly(HapticKind.H1)
                                    onQueueDice(if (selected) null else num)
                                },
                                onDoubleClick = {
                                    FeedbackManager.playUiHapticOnly(HapticKind.H2)
                                    if (isMyRollPhase) {
                                        onDirectRollDice(num)
                                    } else {
                                        onQueueDice(num)
                                    }
                                }
                            )
                            .testTag("admin_dice_chip_$num")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = num.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (selected) Color(0xFF141210) else EspressoTextPrimary
                            )
                        }
                    }
                }

                // Rnd reset chip
                val isRnd = queuedDice == null
                Surface(
                    onClick = { onQueueDice(null) },
                    shape = CircleShape,
                    color = if (isRnd) EspressoTextPrimary.copy(alpha = 0.20f) else Color.Transparent,
                    border = BorderStroke(1.dp, EspressoTextPrimary.copy(alpha = if (isRnd) 0.42f else 0.16f)),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("admin_dice_chip_rnd")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 9.dp)
                    ) {
                        Text(
                            text = if (autoLuckyActive && isRnd) "Auto" else "Rnd",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (autoLuckyActive && isRnd) EspressoAccentGold else EspressoTextPrimary
                        )
                    }
                }
            } else {
                Text(
                    text = if (autoLuckyActive) "Auto-Lucky" else "Controls",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (autoLuckyActive) EspressoAccentGold else EspressoTextPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            if (shieldActive) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Token shield active",
                    tint = EspressoSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }

            // More Drawer Toggle Chip
            Surface(
                onClick = onToggleMore,
                shape = CircleShape,
                color = if (isMoreOpen) EspressoPrimary else EspressoTextPrimary.copy(alpha = 0.12f),
                modifier = Modifier
                    .size(34.dp)
                    .testTag("admin_dock_more_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.admin_dock_more_desc),
                        tint = if (isMoreOpen) EspressoOnPrimary else EspressoTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Collapse Dock Chip
            Surface(
                onClick = onCollapseDock,
                shape = CircleShape,
                color = EspressoTextPrimary.copy(alpha = 0.08f),
                modifier = Modifier
                    .size(30.dp)
                    .testTag("admin_dock_close_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.close_desc),
                        tint = EspressoTextPrimary.copy(alpha = 0.78f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminPowerDrawer(
    adminSettings: AdminSettings,
    mySeat: Int?,
    orderedPlayers: List<LudoPlayer>,
    adminOverrides: LudoAdminOverrides,
    onToggleAutoLucky: (Boolean) -> Unit,
    onToggleTokenShield: (Boolean) -> Unit,
    onToggleNoTripleSix: (Boolean) -> Unit,
    onSetOpponentNextDice: (seat: Int, diceOrNull: Int?) -> Unit,
    onForceUnlockToken: () -> Unit,
    onGrantExtraTurn: () -> Unit,
    onJumpTokenHome: () -> Unit,
    onPanicPlayNormal: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val opponents = remember(orderedPlayers, mySeat) {
        orderedPlayers.filter { it.seat != mySeat }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = EspressoSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, EspressoTextPrimary.copy(alpha = 0.14f)),
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .testTag("ludo_admin_drawer")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.admin_drawer_title),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = EspressoAccentGold
                )
                Surface(
                    onClick = onPanicPlayNormal,
                    shape = CircleShape,
                    color = EspressoDanger.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, EspressoDanger.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("admin_drawer_panic_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = EspressoDanger,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.admin_play_normal_cta),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = EspressoDanger
                        )
                    }
                }
            }

            // Live Quick Toggles Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DrawerTogglePill(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "Auto-Lucky",
                    active = adminSettings.autoLuckyEnabled,
                    onClick = { onToggleAutoLucky(!adminSettings.autoLuckyEnabled) },
                    testTag = "admin_drawer_toggle_autolucky"
                )
                DrawerTogglePill(
                    icon = Icons.Rounded.Shield,
                    label = "Shield",
                    active = adminSettings.tokenShieldEnabled,
                    onClick = { onToggleTokenShield(!adminSettings.tokenShieldEnabled) },
                    testTag = "admin_drawer_toggle_shield"
                )
                DrawerTogglePill(
                    icon = Icons.Rounded.Repeat,
                    label = "No 3×6",
                    active = adminSettings.noTripleSixPenalty,
                    onClick = { onToggleNoTripleSix(!adminSettings.noTripleSixPenalty) },
                    testTag = "admin_drawer_toggle_no36"
                )
            }

            // Instant Token Tools
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Text(
                text = stringResource(R.string.admin_instant_tools_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White.copy(alpha = 0.65f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InstantToolButton(
                    icon = Icons.Rounded.LockOpen,
                    label = "Unlock",
                    onClick = onForceUnlockToken,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_tool_unlock")
                )
                InstantToolButton(
                    icon = Icons.Rounded.Bolt,
                    label = "Extra Turn",
                    onClick = onGrantExtraTurn,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_tool_extra_turn")
                )
                InstantToolButton(
                    icon = Icons.Rounded.EmojiEvents,
                    label = "Jump Home",
                    onClick = onJumpTokenHome,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_tool_jump_home")
                )
            }

            // Opponent Next-Roll Overrides (when opponentControlEnabled and opponents present)
            if (adminSettings.opponentControlEnabled && opponents.isNotEmpty()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Text(
                    text = stringResource(R.string.admin_opponent_override_label),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White.copy(alpha = 0.65f)
                )
                opponents.forEach { opponent ->
                    val seat = LudoSeat.fromIndex(opponent.seat)
                    val preset = adminOverrides.nextDice[opponent.seat]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(seat.color)
                        )
                        Text(
                            text = opponent.displayName.ifBlank { seat.label },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(64.dp)
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OpponentDiceChip(
                                label = "Auto",
                                selected = preset == null,
                                accentColor = seat.color,
                                onClick = { onSetOpponentNextDice(opponent.seat, null) },
                                testTag = "admin_opp_${opponent.seat}_auto"
                            )
                            for (n in 1..6) {
                                OpponentDiceChip(
                                    label = n.toString(),
                                    selected = preset == n,
                                    accentColor = seat.color,
                                    onClick = { onSetOpponentNextDice(opponent.seat, if (preset == n) null else n) },
                                    testTag = "admin_opp_${opponent.seat}_$n"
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
private fun DrawerTogglePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) EspressoPrimary.copy(alpha = 0.28f) else EspressoTextPrimary.copy(alpha = 0.08f),
        border = BorderStroke(
            1.dp,
            if (active) EspressoAccentGold else EspressoTextPrimary.copy(alpha = 0.16f)
        ),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) EspressoAccentGold else EspressoTextPrimary.copy(alpha = 0.72f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (active) EspressoTextPrimary else EspressoTextPrimary.copy(alpha = 0.76f)
            )
        }
    }
}

@Composable
private fun InstantToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = EspressoTextPrimary.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, EspressoTextPrimary.copy(alpha = 0.16f)),
        modifier = modifier.height(38.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = EspressoAccentGold,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = EspressoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OpponentDiceChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) accentColor else Color.White.copy(alpha = 0.09f),
        border = BorderStroke(
            1.dp,
            if (selected) Color.White else Color.White.copy(alpha = 0.16f)
        ),
        modifier = Modifier
            .height(28.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = if (label.length > 1) 8.dp else 9.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = if (selected && accentColor == LudoSeat.YELLOW.color) Color(0xFF141418) else Color.White
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PartyCustomDiceStrip(
    queuedDice: Int?,
    isMyRollPhase: Boolean,
    onQueueDice: (Int?) -> Unit,
    onDirectRollDice: (Int) -> Unit
) {
    // Routed exclusively through FeedbackManager so app haptics setting governs all tactile feedback.
    Surface(
        shape = CircleShape,
        color = EspressoSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, EspressoTextPrimary.copy(alpha = 0.16f)),
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 420.dp)
            .testTag("ludo_party_custom_dice_strip")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = stringResource(R.string.ludo_party_dice_tag),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = EspressoAccentGold,
                modifier = Modifier.padding(end = 2.dp)
            )
            for (num in 1..6) {
                val selected = queuedDice == num
                Surface(
                    shape = CircleShape,
                    color = if (selected) EspressoAccentGold else EspressoTextPrimary.copy(alpha = 0.10f),
                    border = BorderStroke(
                        1.dp,
                        if (selected) EspressoTextPrimary else EspressoTextPrimary.copy(alpha = 0.16f)
                    ),
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {
                                FeedbackManager.playUiHapticOnly(HapticKind.H1)
                                onQueueDice(if (selected) null else num)
                            },
                            onDoubleClick = {
                                FeedbackManager.playUiHapticOnly(HapticKind.H2)
                                if (isMyRollPhase) {
                                    onDirectRollDice(num)
                                } else {
                                    onQueueDice(num)
                                }
                            }
                        )
                        .testTag("party_dice_chip_$num")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = num.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (selected) Color(0xFF141210) else EspressoTextPrimary
                        )
                    }
                }
            }
            Surface(
                onClick = { onQueueDice(null) },
                shape = CircleShape,
                color = if (queuedDice == null) EspressoTextPrimary.copy(alpha = 0.22f) else Color.Transparent,
                border = BorderStroke(1.dp, EspressoTextPrimary.copy(alpha = 0.18f)),
                modifier = Modifier
                    .height(32.dp)
                    .testTag("party_dice_chip_rnd")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = "Rnd",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = EspressoTextPrimary
                    )
                }
            }
        }
    }
}
