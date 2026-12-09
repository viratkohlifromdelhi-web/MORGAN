package com.example.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActivityLogEntry
import com.example.data.ActivityLogger
import com.example.data.ChatSchemaConstants
import com.example.data.UserProfile
import com.example.ui.components.MorganAvatar
import com.example.ui.theme.AdminGoldAccent
import com.example.ui.theme.MorganCard
import com.example.ui.theme.MorganFilterChip
import com.example.ui.theme.MorganRadii
import com.example.ui.theme.MorganSpacing
import com.example.ui.theme.MorganThemeDefaults
import com.example.ui.theme.NoirGradientAmber
import com.example.ui.theme.NoirGradientPurple
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PinGateMode {
    NONE,
    UNLOCK,
    FIRST_SETUP,
    CHANGE_PIN
}

private enum class AdminSectionTab {
    LUDO,
    LOGS,
    USERS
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
    onShowSnackbar: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val inspectorRepo = remember(context) {
        runCatching { AdminInspectorRepository(context) }.getOrNull()
    }

    var gateMode by remember(uid) {
        mutableStateOf(
            if (settings.hasPinConfigured) PinGateMode.UNLOCK else PinGateMode.FIRST_SETUP
        )
    }
    var selectedTab by remember { mutableStateOf(AdminSectionTab.LUDO) }

    // Live Logs state
    var logs by remember { mutableStateOf<List<ActivityLogEntry>>(emptyList()) }
    var logsCursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var logsHasMore by remember { mutableStateOf(true) }
    var isLoadingLogs by remember { mutableStateOf(false) }
    var logsError by remember { mutableStateOf<String?>(null) }
    var logCategoryFilter by remember { mutableStateOf("ALL") }
    var logSearchQuery by remember { mutableStateOf("") }
    var expandedLogId by remember { mutableStateOf<String?>(null) }

    // Users Data state
    var adminUsers by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var usersCursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var usersHasMore by remember { mutableStateOf(true) }
    var isLoadingUsers by remember { mutableStateOf(false) }
    var usersError by remember { mutableStateOf<String?>(null) }
    var userSearchQuery by remember { mutableStateOf("") }
    var inspectingUser by remember { mutableStateOf<UserProfile?>(null) }
    var inspectionBundle by remember { mutableStateOf<AdminUserInspection?>(null) }
    var isLoadingInspection by remember { mutableStateOf(false) }

    fun loadLogs(reset: Boolean) {
        val repo = inspectorRepo ?: return
        if (isLoadingLogs) return
        scope.launch {
            isLoadingLogs = true
            logsError = null
            val cursor = if (reset) null else logsCursor
            repo.fetchAppLogsPage(pageSize = 50L, startAfter = cursor)
                .onSuccess { page ->
                    logsCursor = page.lastVisible
                    logsHasMore = page.hasMore
                    logs = if (reset) page.logs else {
                        val existing = logs.map { it.logId }.toSet()
                        logs + page.logs.filter { it.logId !in existing }
                    }
                }
                .onFailure { err ->
                    logsError = err.localizedMessage ?: "Couldn't load activity logs."
                }
            isLoadingLogs = false
        }
    }

    fun loadUsers(reset: Boolean) {
        val repo = inspectorRepo ?: return
        if (isLoadingUsers) return
        scope.launch {
            isLoadingUsers = true
            usersError = null
            val cursor = if (reset) null else usersCursor
            repo.fetchAllUsersPage(pageSize = 30L, startAfter = cursor)
                .onSuccess { page ->
                    usersCursor = page.lastVisible
                    usersHasMore = page.hasMore
                    adminUsers = if (reset) page.users else {
                        val existing = adminUsers.map { it.uid }.toSet()
                        adminUsers + page.users.filter { it.uid !in existing }
                    }
                }
                .onFailure { err ->
                    usersError = err.localizedMessage ?: "Couldn't load users list."
                }
            isLoadingUsers = false
        }
    }

    fun openUserInspection(user: UserProfile) {
        val repo = inspectorRepo ?: return
        inspectingUser = user
        inspectionBundle = null
        isLoadingInspection = true
        scope.launch {
            repo.fetchUserInspectionBundle(user)
                .onSuccess { bundle -> inspectionBundle = bundle }
                .onFailure { err -> onShowSnackbar(err.localizedMessage ?: "Couldn't load user details") }
            isLoadingInspection = false
        }
    }

    LaunchedEffect(gateMode, selectedTab) {
        if (gateMode == PinGateMode.NONE) {
            if (selectedTab == AdminSectionTab.LOGS && logs.isEmpty()) {
                loadLogs(reset = true)
            } else if (selectedTab == AdminSectionTab.USERS && adminUsers.isEmpty()) {
                loadUsers(reset = true)
            }
        }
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
                            tint = AdminGoldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.admin_panel_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = adminHandle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                        if (settings.masterEnabled) NoirGradientAmber else chatColors.hairlineBorder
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
                // 3-Tab Segmented Switcher: Ludo Controls | Live Logs | Users Data
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MorganSpacing.md, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(MorganSpacing.xs)
                ) {
                    MorganFilterChip(
                        label = stringResource(R.string.admin_tab_ludo),
                        selected = selectedTab == AdminSectionTab.LUDO,
                        onClick = { selectedTab = AdminSectionTab.LUDO },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_tab_ludo")
                    )
                    MorganFilterChip(
                        label = stringResource(R.string.admin_tab_logs),
                        selected = selectedTab == AdminSectionTab.LOGS,
                        onClick = { selectedTab = AdminSectionTab.LOGS },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_tab_logs")
                    )
                    MorganFilterChip(
                        label = stringResource(R.string.admin_tab_users),
                        selected = selectedTab == AdminSectionTab.USERS,
                        onClick = { selectedTab = AdminSectionTab.USERS },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_tab_users")
                    )
                }

                when (selectedTab) {
                    AdminSectionTab.LUDO -> {
                        AdminLudoControlsTab(
                            settings = settings,
                            onToggleMaster = onToggleMaster,
                            onToggleManualDice = onToggleManualDice,
                            onToggleAutoLucky = onToggleAutoLucky,
                            onToggleNoTripleSix = onToggleNoTripleSix,
                            onToggleTokenShield = onToggleTokenShield,
                            onToggleOpponentControl = onToggleOpponentControl,
                            onOpenPinSetup = { gateMode = PinGateMode.CHANGE_PIN },
                            onClearPin = onClearPin,
                            onPlayNormalReset = onPlayNormalReset,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    AdminSectionTab.LOGS -> {
                        AdminLiveLogsTab(
                            logs = logs,
                            isLoading = isLoadingLogs,
                            hasMore = logsHasMore,
                            errorMessage = logsError,
                            categoryFilter = logCategoryFilter,
                            searchQuery = logSearchQuery,
                            expandedLogId = expandedLogId,
                            onSelectCategory = { logCategoryFilter = it },
                            onSearchChange = { logSearchQuery = it },
                            onToggleExpand = { id -> expandedLogId = if (expandedLogId == id) null else id },
                            onRefresh = { loadLogs(reset = true) },
                            onLoadMore = { loadLogs(reset = false) },
                            onExportJson = { filteredLogs ->
                                val json = ActivityLogger.exportLogsToJson(filteredLogs)
                                exportAdminJson(context, json, onShowSnackbar)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    AdminSectionTab.USERS -> {
                        AdminUsersDataTab(
                            users = adminUsers,
                            isLoading = isLoadingUsers,
                            hasMore = usersHasMore,
                            errorMessage = usersError,
                            searchQuery = userSearchQuery,
                            onSearchChange = { userSearchQuery = it },
                            onRefresh = { loadUsers(reset = true) },
                            onLoadMore = { loadUsers(reset = false) },
                            onInspectUser = { openUserInspection(it) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    inspectingUser?.let { target ->
        AdminUserInspectionSheet(
            user = target,
            bundle = inspectionBundle,
            isLoading = isLoadingInspection,
            onDismiss = {
                inspectingUser = null
                inspectionBundle = null
            }
        )
    }
}

private fun exportAdminJson(
    context: Context,
    json: String,
    onFeedback: (String) -> Unit
) {
    runCatching {
        val file = File(context.cacheDir, "morgan_logs_${System.currentTimeMillis()}.json")
        file.writeText(json)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Morgan Activity Logs JSON", json))

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Morgan Activity Logs (.json)")
            putExtra(Intent.EXTRA_TEXT, json)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export Morgan Logs (.json)"))
        onFeedback("Logs exported & copied to clipboard (${file.name})")
    }.onFailure { err ->
        onFeedback(err.localizedMessage ?: "Couldn't export JSON logs")
    }
}

@Composable
private fun AdminLudoControlsTab(
    settings: AdminSettings,
    onToggleMaster: (Boolean) -> Unit,
    onToggleManualDice: (Boolean) -> Unit,
    onToggleAutoLucky: (Boolean) -> Unit,
    onToggleNoTripleSix: (Boolean) -> Unit,
    onToggleTokenShield: (Boolean) -> Unit,
    onToggleOpponentControl: (Boolean) -> Unit,
    onOpenPinSetup: () -> Unit,
    onClearPin: () -> Unit,
    onPlayNormalReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MorganSpacing.md, vertical = 10.dp)
            .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Master Toggle Card
        Surface(
            shape = RoundedCornerShape(MorganRadii.card),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                width = if (settings.masterEnabled) 1.5.dp else 1.dp,
                color = if (settings.masterEnabled) NoirGradientAmber else chatColors.hairlineBorder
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
                            Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .padding(MorganSpacing.md)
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

        // 2. Presets Card
        Text(
            text = stringResource(R.string.admin_presets_section_title).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        MorganCard(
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
                HorizontalDivider(color = chatColors.hairlineBorder, modifier = Modifier.padding(horizontal = 16.dp))
                AdminPresetSwitchRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(R.string.admin_preset_auto_lucky_title),
                    subtitle = stringResource(R.string.admin_preset_auto_lucky_sub),
                    checked = settings.autoLuckyEnabled,
                    enabled = settings.masterEnabled,
                    onCheckedChange = onToggleAutoLucky,
                    testTag = "admin_preset_auto_lucky"
                )
                HorizontalDivider(color = chatColors.hairlineBorder, modifier = Modifier.padding(horizontal = 16.dp))
                AdminPresetSwitchRow(
                    icon = Icons.Rounded.Repeat,
                    title = stringResource(R.string.admin_preset_no_triple_six_title),
                    subtitle = stringResource(R.string.admin_preset_no_triple_six_sub),
                    checked = settings.noTripleSixPenalty,
                    enabled = settings.masterEnabled,
                    onCheckedChange = onToggleNoTripleSix,
                    testTag = "admin_preset_no_triple_six"
                )
                HorizontalDivider(color = chatColors.hairlineBorder, modifier = Modifier.padding(horizontal = 16.dp))
                AdminPresetSwitchRow(
                    icon = Icons.Rounded.Shield,
                    title = stringResource(R.string.admin_preset_token_shield_title),
                    subtitle = stringResource(R.string.admin_preset_token_shield_sub),
                    checked = settings.tokenShieldEnabled,
                    enabled = settings.masterEnabled,
                    onCheckedChange = onToggleTokenShield,
                    testTag = "admin_preset_token_shield"
                )
                HorizontalDivider(color = chatColors.hairlineBorder, modifier = Modifier.padding(horizontal = 16.dp))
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

        MorganCard(modifier = Modifier.fillMaxWidth()) {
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
                        onClick = onOpenPinSetup,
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
        MorganCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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

@Composable
private fun AdminLiveLogsTab(
    logs: List<ActivityLogEntry>,
    isLoading: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    categoryFilter: String,
    searchQuery: String,
    expandedLogId: String?,
    onSelectCategory: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleExpand: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onExportJson: (List<ActivityLogEntry>) -> Unit,
    modifier: Modifier = Modifier
) {
    val chatColors = MorganThemeDefaults.chatColors
    val timeFormatter = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }

    val filtered = remember(logs, categoryFilter, searchQuery) {
        val q = searchQuery.trim().lowercase().removePrefix("@")
        logs.filter { entry ->
            val matchesCat = when (categoryFilter) {
                "AUTH" -> entry.eventType in setOf("APP_OPEN", "SIGN_UP", "LOGIN_SUCCESS", "LOGIN_FAILED", "LOGOUT", "GMAIL_VERIFY_SENT", "GMAIL_VERIFIED")
                "CHAT" -> entry.eventType.startsWith("MESSAGE_") || entry.eventType in setOf("MEDIA_UPLOADED", "POLL_CREATED", "POLL_VOTED", "DM_CREATED", "GROUP_CREATED", "GROUP_JOINED", "CHAT_EXPORTED")
                "WORLD" -> entry.eventType.startsWith("WORLD_") || entry.eventType == "PROFILE_VIEWED"
                "LUDO" -> entry.eventType.startsWith("LUDO_")
                "ADMIN" -> entry.eventType.startsWith("ADMIN_")
                "ERRORS" -> entry.eventType.endsWith("_ERROR") || entry.eventType == "CRASH_RECOVERED" || entry.eventType == "LOGIN_FAILED"
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                entry.username.lowercase().contains(q) ||
                entry.eventType.lowercase().contains(q) ||
                entry.screen.lowercase().contains(q) ||
                entry.uid.lowercase().contains(q)
            matchesCat && matchesQuery
        }
    }

    Column(modifier = modifier.padding(horizontal = MorganSpacing.md)) {
        // Search + Actions Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Filter @userId or event…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_logs_search")
            )

            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh logs")
            }

            OutlinedButton(
                onClick = { onExportJson(filtered) },
                enabled = filtered.isNotEmpty(),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(44.dp)
                    .testTag("admin_export_logs_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(".json", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
        }

        // Category Filter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ALL" to "All", "AUTH" to "Auth", "CHAT" to "Chat", "WORLD" to "World", "LUDO" to "Ludo", "ADMIN" to "Admin", "ERRORS" to "Errors")
                .forEach { (key, label) ->
                    MorganFilterChip(
                        label = label,
                        selected = categoryFilter == key,
                        onClick = { onSelectCategory(key) }
                    )
                }
        }

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(MorganRadii.card),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (isLoading && logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.logId }) { entry ->
                    val expanded = expandedLogId == entry.logId
                    val tsDate = entry.timestamp?.toDate() ?: if (entry.clientTimeMs > 0L) Date(entry.clientTimeMs) else null
                    val tsText = tsDate?.let { timeFormatter.format(it) } ?: "Now"
                    val isErrorEvent = entry.eventType.endsWith("_ERROR") || entry.eventType == "LOGIN_FAILED" || entry.eventType == "CRASH_RECOVERED"

                    MorganCard(
                        onClick = { onToggleExpand(entry.logId) },
                        borderColor = if (isErrorEvent) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else chatColors.hairlineBorder
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isErrorEvent) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Text(
                                        text = entry.eventType,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = if (isErrorEvent) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            chatColors.displayAccent
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = tsText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (entry.username.isNotBlank()) "@${entry.username}" else entry.uid.take(14),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.screen,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (expanded) {
                                HorizontalDivider(
                                    color = chatColors.hairlineBorder,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                                Text(
                                    text = "UID: ${entry.uid}\nSession: ${entry.sessionId.take(18)}\n" +
                                        "Device: ${entry.deviceInfo["manufacturer"] ?: ""} ${entry.deviceInfo["model"] ?: ""} (Android ${entry.deviceInfo["androidVersion"] ?: "?"})\n" +
                                        "Payload: ${entry.payload}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (hasMore) {
                    item(key = "admin_logs_load_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = onLoadMore,
                                enabled = !isLoading,
                                shape = CircleShape
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Load More Logs")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUsersDataTab(
    users: List<UserProfile>,
    isLoading: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onInspectUser: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val filtered = remember(users, searchQuery) {
        val q = searchQuery.trim().lowercase().removePrefix("@")
        if (q.isEmpty()) users else users.filter {
            it.username.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q) ||
                it.uid.lowercase().contains(q)
        }
    }

    Column(modifier = modifier.padding(horizontal = MorganSpacing.md)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search users by @userId or name…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_users_search")
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh users")
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(MorganRadii.card),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (isLoading && users.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.uid }) { user ->
                    val name = user.displayName.ifBlank { user.username.ifBlank { "Morgan User" } }
                    MorganCard(
                        onClick = { onInspectUser(user) },
                        modifier = Modifier.testTag("admin_user_row_${user.uid}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MorganAvatar(
                                name = name,
                                photoUrl = user.photoURL,
                                seed = user.uid,
                                size = 44.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${user.handleLabel} • ${ChatSchemaConstants.formatJoinedRelative(user.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Msgs ${user.totalMessagesSent} • Chats ${user.totalChats} • Logins ${user.totalLogins} • Ludo ${user.ludoWins}/${user.ludoMatchesPlayed}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (hasMore) {
                    item(key = "admin_users_load_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = onLoadMore,
                                enabled = !isLoading,
                                shape = CircleShape
                            ) {
                                Text("Load More Users")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminUserInspectionSheet(
    user: UserProfile,
    bundle: AdminUserInspection?,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = MorganRadii.sheet, topEnd = MorganRadii.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = MorganSpacing.lg)
                .padding(bottom = MorganSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val profile = bundle?.profile ?: user
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MorganAvatar(
                    name = profile.displayName.ifBlank { profile.username },
                    photoUrl = profile.photoURL,
                    seed = profile.uid,
                    size = 56.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.displayName.ifBlank { profile.username },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${profile.handleLabel} • UID ${profile.uid.take(12)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val priv = bundle?.privateDetails
                MorganCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "PRIVATE DETAILS & DEVICE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminGoldAccent
                        )
                        Text(
                            text = "Phone: ${priv?.phoneNumber?.ifBlank { "—" } ?: "—"}\n" +
                                "Gmail: ${priv?.gmail?.ifBlank { "—" } ?: "—"} (Verified: ${priv?.emailVerified == true})\n" +
                                "DOB: ${priv?.dateOfBirth?.ifBlank { "—" } ?: "—"} • Gender: ${priv?.gender?.ifBlank { "—" } ?: "—"}\n" +
                                "City: ${priv?.city?.ifBlank { profile.city.ifBlank { "—" } } ?: "—"}\n" +
                                "Device: ${priv?.deviceManufacturer.orEmpty()} ${priv?.deviceModel.orEmpty()} • Android ${priv?.androidVersion.orEmpty()} (SDK ${priv?.sdkInt ?: 0})\n" +
                                "Locale/TZ: ${priv?.locale.orEmpty()} • ${priv?.timeZone.orEmpty()} • App v${priv?.appVersion.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                MorganCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ACTIVITY FOOTPRINTS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminGoldAccent
                        )
                        Text(
                            text = "Logins: ${profile.totalLogins} • Messages: ${profile.totalMessagesSent} • Media: ${profile.totalMediaUploaded}\n" +
                                "Chats Started: ${profile.totalChatsStarted} • Ludo: ${profile.ludoWins}W / ${profile.ludoMatchesPlayed}P • Last Screen: ${profile.lastScreen.ifBlank { "—" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                val sessions = bundle?.sessions.orEmpty()
                if (sessions.isNotEmpty()) {
                    Text(
                        text = "RECENT SESSIONS (${sessions.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    sessions.take(5).forEach { s ->
                        val whenStr = s.loggedInAt?.toDate()?.let { timeFormatter.format(it) } ?: "—"
                        Text(
                            text = "• $whenStr — ${s.loginMethod} on ${s.deviceModel} (Android ${s.androidVersion})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val recentLogs = bundle?.recentLogs.orEmpty()
                if (recentLogs.isNotEmpty()) {
                    Text(
                        text = "RECENT ACTIVITY LOGS (${recentLogs.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    recentLogs.take(10).forEach { log ->
                        val whenStr = (log.timestamp?.toDate() ?: Date(log.clientTimeMs)).let { timeFormatter.format(it) }
                        Text(
                            text = "• [$whenStr] ${log.eventType} (${log.screen}) ${if (log.payload.isNotEmpty()) log.payload.toString() else ""}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
        modifier = modifier.padding(horizontal = 28.dp, vertical = 16.dp),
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
