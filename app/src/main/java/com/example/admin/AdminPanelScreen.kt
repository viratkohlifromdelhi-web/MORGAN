package com.example.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.NoirGradientPurple

private enum class PinGateMode {
    NONE,
    UNLOCK,
    FIRST_SETUP,
    CHANGE_PIN
}

@Composable
fun AdminPanelScreen(
    uid: String,
    adminHandle: String,
    settings: AdminSettings,
    onClose: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleManualDice: (Boolean) -> Unit,
    onToggleAutoLucky: (Boolean) -> Unit,
    onToggleNoTripleSix: (Boolean) -> Unit,
    onToggleTokenShield: (Boolean) -> Unit,
    onToggleOpponentControl: (Boolean) -> Unit,
    onSavePin: (String) -> Unit,
    onClearPin: () -> Unit,
    onPlayNormalReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    var gateMode by remember(uid) {
        mutableStateOf(
            if (settings.hasPinConfigured) PinGateMode.UNLOCK else PinGateMode.FIRST_SETUP
        )
    }

    BackHandler(enabled = true) {
        if (gateMode == PinGateMode.CHANGE_PIN) {
            gateMode = PinGateMode.NONE
        } else {
            onClose()
        }
    }

    val chatColors = MorganThemeDefaults.chatColors

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_panel_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (gateMode == PinGateMode.CHANGE_PIN) {
                            gateMode = PinGateMode.NONE
                        } else {
                            onClose()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("admin_panel_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.close_desc),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = NoirGradientAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.admin_panel_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = adminHandle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (settings.masterEnabled) {
                        NoirGradientAmber.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (settings.masterEnabled) NoirGradientAmber else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Text(
                        text = if (settings.masterEnabled) "ACTIVE" else "NORMAL",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (settings.masterEnabled) NoirGradientAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (gateMode != PinGateMode.NONE) {
                AdminPinGateContent(
                    uid = uid,
                    mode = gateMode,
                    expectedHash = settings.pinHash,
                    onUnlocked = { gateMode = PinGateMode.NONE },
                    onSkipFirstSetup = { gateMode = PinGateMode.NONE },
                    onPinSaved = { rawPin ->
                        onSavePin(rawPin)
                        gateMode = PinGateMode.NONE
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                        .widthIn(max = 640.dp)
                        .align(Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Hero Master Toggle Card
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            width = if (settings.masterEnabled) 1.8.dp else 1.dp,
                            color = if (settings.masterEnabled) NoirGradientAmber else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_master_card")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (settings.masterEnabled) {
                                        Brush.linearGradient(
                                            listOf(
                                                NoirGradientPurple.copy(alpha = 0.22f),
                                                NoirGradientAmber.copy(alpha = 0.16f)
                                            )
                                        )
                                    } else {
                                        Brush.linearGradient(
                                            listOf(Color.Transparent, Color.Transparent)
                                        )
                                    }
                                )
                                .padding(20.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.admin_master_toggle_title),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = if (settings.masterEnabled) {
                                                stringResource(R.string.admin_master_status_on)
                                            } else {
                                                stringResource(R.string.admin_master_status_off)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (settings.masterEnabled) {
                                                chatColors.displayAccent
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Switch(
                                        checked = settings.masterEnabled,
                                        onCheckedChange = onToggleMaster,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = NoirGradientPurple
                                        ),
                                        modifier = Modifier.testTag("admin_master_switch")
                                    )
                                }

                                if (settings.masterEnabled) {
                                    OutlinedButton(
                                        onClick = onPlayNormalReset,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .testTag("admin_panel_panic_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.admin_play_normal_cta),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Presets Card (Enabled only when Master Toggle is ON)
                    Text(
                        text = stringResource(R.string.admin_presets_section_title).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (settings.masterEnabled) 1f else 0.55f)
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            AdminPresetSwitchRow(
                                icon = Icons.Rounded.Casino,
                                title = stringResource(R.string.admin_preset_manual_dice_title),
                                subtitle = stringResource(R.string.admin_preset_manual_dice_sub),
                                checked = settings.manualDicePicker,
                                enabled = settings.masterEnabled,
                                onCheckedChange = onToggleManualDice,
                                testTag = "admin_preset_manual_dice"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                            AdminPresetSwitchRow(
                                icon = Icons.Rounded.AutoAwesome,
                                title = stringResource(R.string.admin_preset_auto_lucky_title),
                                subtitle = stringResource(R.string.admin_preset_auto_lucky_sub),
                                checked = settings.autoLuckyEnabled,
                                enabled = settings.masterEnabled,
                                onCheckedChange = onToggleAutoLucky,
                                testTag = "admin_preset_auto_lucky"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                            AdminPresetSwitchRow(
                                icon = Icons.Rounded.Repeat,
                                title = stringResource(R.string.admin_preset_no_triple_six_title),
                                subtitle = stringResource(R.string.admin_preset_no_triple_six_sub),
                                checked = settings.noTripleSixPenalty,
                                enabled = settings.masterEnabled,
                                onCheckedChange = onToggleNoTripleSix,
                                testTag = "admin_preset_no_triple_six"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                            AdminPresetSwitchRow(
                                icon = Icons.Rounded.Shield,
                                title = stringResource(R.string.admin_preset_token_shield_title),
                                subtitle = stringResource(R.string.admin_preset_token_shield_sub),
                                checked = settings.tokenShieldEnabled,
                                enabled = settings.masterEnabled,
                                onCheckedChange = onToggleTokenShield,
                                testTag = "admin_preset_token_shield"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                            AdminPresetSwitchRow(
                                icon = Icons.Rounded.Tune,
                                title = stringResource(R.string.admin_preset_opponent_ctrl_title),
                                subtitle = stringResource(R.string.admin_preset_opponent_ctrl_sub),
                                checked = settings.opponentControlEnabled,
                                enabled = settings.masterEnabled,
                                onCheckedChange = onToggleOpponentControl,
                                testTag = "admin_preset_opponent_ctrl"
                            )
                        }
                    }

                    // 3. Optional 4-Digit Admin PIN Security Card
                    Text(
                        text = stringResource(R.string.admin_security_section_title).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (settings.hasPinConfigured) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    tint = if (settings.hasPinConfigured) NoirGradientAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.admin_pin_card_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (settings.hasPinConfigured) {
                                            stringResource(R.string.admin_pin_enabled_sub)
                                        } else {
                                            stringResource(R.string.admin_pin_disabled_sub)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { gateMode = PinGateMode.CHANGE_PIN },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("admin_set_pin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (settings.hasPinConfigured) {
                                            stringResource(R.string.admin_pin_change_cta)
                                        } else {
                                            stringResource(R.string.admin_pin_set_cta)
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }

                                if (settings.hasPinConfigured) {
                                    OutlinedButton(
                                        onClick = onClearPin,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .height(46.dp)
                                            .testTag("admin_remove_pin_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.admin_pin_remove_cta),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Discreet Usage Hint
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.admin_stealth_tip),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AdminPresetSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (checked && enabled) {
                NoirGradientPurple.copy(alpha = 0.18f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked && enabled) NoirGradientPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun AdminPinGateContent(
    uid: String,
    mode: PinGateMode,
    expectedHash: String,
    onUnlocked: () -> Unit,
    onSkipFirstSetup: () -> Unit,
    onPinSaved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var pinInput by remember(mode) { mutableStateOf("") }
    var firstEntry by remember(mode) { mutableStateOf<String?>(null) }
    var errorText by remember(mode) { mutableStateOf<String?>(null) }

    val isSetupFlow = mode == PinGateMode.FIRST_SETUP || mode == PinGateMode.CHANGE_PIN
    val title = when {
        mode == PinGateMode.UNLOCK -> stringResource(R.string.admin_pin_unlock_title)
        firstEntry == null -> stringResource(R.string.admin_pin_create_title)
        else -> stringResource(R.string.admin_pin_confirm_title)
    }
    val subtitle = when {
        mode == PinGateMode.UNLOCK -> stringResource(R.string.admin_pin_unlock_sub)
        firstEntry == null -> stringResource(R.string.admin_pin_create_sub)
        else -> stringResource(R.string.admin_pin_confirm_sub)
    }

    fun handleDigit(digit: String) {
        if (pinInput.length >= 4) return
        errorText = null
        val next = pinInput + digit
        pinInput = next
        if (next.length == 4) {
            if (mode == PinGateMode.UNLOCK) {
                if (AdminPinHasher.verifyPin(uid, next, expectedHash)) {
                    onUnlocked()
                } else {
                    errorText = "Incorrect PIN. Try again."
                    pinInput = ""
                }
            } else {
                val prior = firstEntry
                if (prior == null) {
                    firstEntry = next
                    pinInput = ""
                } else if (prior == next) {
                    onPinSaved(next)
                } else {
                    errorText = "PINs didn't match. Enter again."
                    firstEntry = null
                    pinInput = ""
                }
            }
        }
    }

    Column(
        modifier = modifier
            .padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = NoirGradientPurple.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, NoirGradientPurple.copy(alpha = 0.45f)),
            modifier = Modifier.size(58.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = NoirGradientAmber,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        // 4-dot indicator
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { idx ->
                val filled = idx < pinInput.length
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) NoirGradientAmber else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = errorText.orEmpty(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.height(18.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 3x4 Tactile Keypad
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "DEL")
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            rows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEach { key ->
                        when (key) {
                            "" -> Spacer(modifier = Modifier.size(66.dp))
                            "DEL" -> {
                                Surface(
                                    onClick = {
                                        if (pinInput.isNotEmpty()) {
                                            pinInput = pinInput.dropLast(1)
                                            errorText = null
                                        }
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .size(66.dp)
                                        .testTag("admin_pin_key_del")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                            contentDescription = "Backspace",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                            else -> {
                                Surface(
                                    onClick = { handleDigit(key) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .size(66.dp)
                                        .testTag("admin_pin_key_$key")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = key,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isSetupFlow && mode == PinGateMode.FIRST_SETUP) {
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(
                onClick = onSkipFirstSetup,
                modifier = Modifier.testTag("admin_pin_skip_button")
            ) {
                Text(
                    text = stringResource(R.string.admin_pin_skip_cta),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}
