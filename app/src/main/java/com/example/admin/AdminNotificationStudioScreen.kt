package com.example.admin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notifications.AiPreviewVariation
import com.example.notifications.CronNotificationLog
import com.example.notifications.NotificationSchedule
import com.example.notifications.ScheduleFrequency
import com.example.notifications.SmartAutopilotConfig
import com.example.notifications.SmartBroadcastRequest
import com.example.notifications.SmartNotificationAudience
import com.example.notifications.SmartNotificationBadgeIcon
import com.example.notifications.SmartNotificationCta
import com.example.notifications.SmartNotificationEngine
import com.example.ui.components.NothingMatrixLoader
import com.example.ui.components.NothingToggleSwitch
import com.example.ui.theme.DotoDisplayFontFamily
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganHeaderIconButton
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.NothingPaletteTokens
import com.example.ui.theme.nothingTokensFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class StudioTab(val label: String) {
    BROADCAST("Broadcast"),
    SCHEDULES("Schedules"),
    AUTOPILOT("Auto-Pilot")
}

private enum class FocusedComposerField {
    TITLE,
    BODY
}

private data class AiVibeOption(
    val wireMood: String,
    val label: String,
    val defaultBadge: SmartNotificationBadgeIcon,
    val defaultCta: SmartNotificationCta,
    val isCustom: Boolean = false
)

private val AI_VIBES = listOf(
    AiVibeOption("MORNING", "Good Morning", SmartNotificationBadgeIcon.SUN, SmartNotificationCta.OPEN_APP),
    AiVibeOption("JOKE", "Winter / Fun Joke", SmartNotificationBadgeIcon.JOKE, SmartNotificationCta.OPEN_APP),
    AiVibeOption("NEW_YEAR", "Happy New Year", SmartNotificationBadgeIcon.FIREWORK, SmartNotificationCta.OPEN_APP),
    AiVibeOption("WEEKEND", "Weekend Hype", SmartNotificationBadgeIcon.PARTY, SmartNotificationCta.PLAY_LUDO),
    AiVibeOption("MISS_YOU", "Miss You Nudge", SmartNotificationBadgeIcon.CHAT, SmartNotificationCta.OPEN_CHATS),
    AiVibeOption("STATS", "Stats Flex", SmartNotificationBadgeIcon.TROPHY, SmartNotificationCta.VIEW_HISTORY),
    AiVibeOption("CUSTOM", "Custom Prompt", SmartNotificationBadgeIcon.DICE, SmartNotificationCta.OPEN_APP, isCustom = true)
)

private val COMMAND_TOKENS = listOf(
    "/name",
    "/first_name",
    "/games",
    "/wins",
    "/win_rate",
    "/chat_days",
    "/game_days"
)

private val WEEKDAY_SHORT_LABELS = listOf(
    1 to "M",
    2 to "T",
    3 to "W",
    4 to "T",
    5 to "F",
    6 to "S",
    7 to "S"
)

private val WEEKDAY_NAME_MAP = mapOf(
    1 to "MON",
    2 to "TUE",
    3 to "WED",
    4 to "THU",
    5 to "FRI",
    6 to "SAT",
    7 to "SUN"
)

private val IST_LOG_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM • HH:mm 'IST'", Locale.US)

private val IST_SHORT_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

private val IST_DATE_INPUT_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

private val NOTHING_RED = Color(0xFFD71921)

@Composable
private fun studioColors(): StudioPalette {
    val morgan = MorganTheme.colors
    val tokens = nothingTokensFor(morgan.isDark)
    val isDark = morgan.isDark
    return remember(isDark, morgan.isNothing, tokens) {
        StudioPalette(
            isDark = isDark,
            tokens = tokens,
            canvas = if (isDark) Color(0xFF000000) else Color(0xFFF3F3EE),
            card = if (isDark) Color(0xFF16161B) else Color(0xFFFFFFFF),
            tray = if (isDark) Color(0xFF111115) else Color(0xFFEAEAE3),
            hairline = tokens.hairline,
            hairlineStrong = tokens.hairlineStrong,
            inkPrimary = tokens.inkPrimary,
            inkSecondary = tokens.inkSecondary,
            inkTertiary = tokens.inkTertiary,
            activePillBg = if (isDark) Color(0xFFFFFFFF) else Color(0xFF141416),
            activePillFg = if (isDark) Color(0xFF000000) else Color(0xFFFFFFFF),
            signalRed = NOTHING_RED,
            signalRedText = if (isDark) Color(0xFFFF453A) else Color(0xFFB91C1C),
            signalRedTint = if (isDark) Color(0x2ED71921) else Color(0x1AD71921),
            successText = if (isDark) Color(0xFF4ADE80) else Color(0xFF166534),
            successTint = if (isDark) Color(0x2422C55E) else Color(0x1A16A34A),
            warningText = if (isDark) Color(0xFFFBBF24) else Color(0xFF92400E),
            warningTint = if (isDark) Color(0x24F59E0B) else Color(0x1AD97706)
        )
    }
}

private data class StudioPalette(
    val isDark: Boolean,
    val tokens: NothingPaletteTokens,
    val canvas: Color,
    val card: Color,
    val tray: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val activePillBg: Color,
    val activePillFg: Color,
    val signalRed: Color,
    val signalRedText: Color,
    val signalRedTint: Color,
    val successText: Color,
    val successTint: Color,
    val warningText: Color,
    val warningTint: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminNotificationStudioScreen(
    adminUid: String,
    adminHandle: String,
    onClose: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val palette = studioColors()

    val repo = remember(context) {
        runCatching { AdminNotificationRepository(context) }.getOrNull()
    }
    val isAuthorized = adminUid == SuperAdminIdentity.SUPER_ADMIN_UID

    var selectedTab by remember { mutableStateOf(StudioTab.BROADCAST) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var nowTickMs by remember { mutableStateOf(System.currentTimeMillis()) }

    // Shared real-time Firestore state
    var targetUsers by remember { mutableStateOf<List<AdminNotificationTargetUser>>(emptyList()) }
    var usersLoading by remember { mutableStateOf(false) }
    var usersError by remember { mutableStateOf<String?>(null) }

    var schedules by remember { mutableStateOf<List<NotificationSchedule>>(emptyList()) }
    var schedulesLoading by remember { mutableStateOf(false) }
    var schedulesError by remember { mutableStateOf<String?>(null) }

    var autopilotConfig by remember { mutableStateOf(SmartAutopilotConfig()) }
    var autopilotDraft by remember { mutableStateOf(SmartAutopilotConfig()) }
    var autopilotLoaded by remember { mutableStateOf(false) }
    var autopilotError by remember { mutableStateOf<String?>(null) }
    var isSavingAutopilot by remember { mutableStateOf(false) }

    var logs by remember { mutableStateOf<List<CronNotificationLog>>(emptyList()) }
    var logsLoading by remember { mutableStateOf(false) }
    var logsError by remember { mutableStateOf<String?>(null) }

    // Tab 1 — Broadcast composer state
    var titleField by remember { mutableStateOf(TextFieldValue("Good morning, /first_name!")) }
    var bodyField by remember {
        mutableStateOf(
            TextFieldValue("You're sitting at /win_rate across /games matches. Fancy a quick round today?")
        )
    }
    var subtextInput by remember { mutableStateOf("MORGAN • GOOD MORNING") }
    var focusedComposer by remember { mutableStateOf(FocusedComposerField.BODY) }
    var selectedAudience by remember { mutableStateOf(SmartNotificationAudience.ALL) }
    var selectedSpecificUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedBadge by remember { mutableStateOf(SmartNotificationBadgeIcon.SUN) }
    var selectedCta by remember { mutableStateOf(SmartNotificationCta.OPEN_APP) }
    var allowQuietHoursOverride by remember { mutableStateOf(false) }
    var priorityOverride by remember { mutableStateOf(false) }
    var showSpecificUsersSheet by remember { mutableStateOf(false) }
    var showBroadcastConfirm by remember { mutableStateOf(false) }
    var isSendingTest by remember { mutableStateOf(false) }
    var isSendingBroadcast by remember { mutableStateOf(false) }
    var previewUserIndex by remember { mutableIntStateOf(0) }

    // AI Writer state
    var selectedVibe by remember { mutableStateOf(AI_VIBES.first()) }
    var customAiPrompt by remember { mutableStateOf("") }
    var isGeneratingAi by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var aiModelUsed by remember { mutableStateOf(AdminNotificationRepository.DEFAULT_GEMINI_MODEL) }
    var aiVariations by remember { mutableStateOf<List<AiPreviewVariation>>(emptyList()) }
    var appliedVariationIdx by remember { mutableIntStateOf(-1) }

    // Tab 2 — Schedule sheet & action state
    var showScheduleEditor by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<NotificationSchedule?>(null) }
    var deletingSchedule by remember { mutableStateOf<NotificationSchedule?>(null) }
    var runningScheduleId by remember { mutableStateOf<String?>(null) }
    var togglingScheduleId by remember { mutableStateOf<String?>(null) }
    var isSeedingPresets by remember { mutableStateOf(false) }

    // Live countdown ticker (every 30s — zero churn, smooth tnum countdowns)
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowTickMs = System.currentTimeMillis()
        }
    }

    // Firestore streams (strictly scoped to Studio screen lifecycle)
    LaunchedEffect(repo, isAuthorized, refreshNonce) {
        if (repo == null || !isAuthorized) return@LaunchedEffect
        usersLoading = targetUsers.isEmpty()
        repo.observeTargetUsers().collect { res ->
            usersLoading = false
            res.onSuccess {
                targetUsers = it
                usersError = null
            }.onFailure { err ->
                usersError = err.message ?: "Couldn't load users."
            }
        }
    }

    LaunchedEffect(repo, isAuthorized, refreshNonce) {
        if (repo == null || !isAuthorized) return@LaunchedEffect
        schedulesLoading = schedules.isEmpty()
        repo.observeSchedules().collect { res ->
            schedulesLoading = false
            res.onSuccess {
                schedules = it
                schedulesError = null
            }.onFailure { err ->
                schedulesError = err.message ?: "Couldn't load schedules."
            }
        }
    }

    LaunchedEffect(repo, isAuthorized, refreshNonce) {
        if (repo == null || !isAuthorized) return@LaunchedEffect
        repo.observeAutopilotConfig().collect { res ->
            res.onSuccess { cfg ->
                autopilotConfig = cfg
                if (!autopilotLoaded) {
                    autopilotDraft = cfg
                    autopilotLoaded = true
                }
                autopilotError = null
            }.onFailure { err ->
                autopilotError = err.message ?: "Couldn't load Auto-Pilot config."
            }
        }
    }

    LaunchedEffect(repo, isAuthorized, refreshNonce) {
        if (repo == null || !isAuthorized) return@LaunchedEffect
        logsLoading = logs.isEmpty()
        repo.observeLogs(limit = 40L).collect { res ->
            logsLoading = false
            res.onSuccess {
                logs = it
                logsError = null
            }.onFailure { err ->
                logsError = err.message ?: "Couldn't load delivery logs."
            }
        }
    }

    BackHandler(enabled = true) { onClose() }

    val previewPool = remember(targetUsers, nowTickMs) {
        if (targetUsers.isNotEmpty()) targetUsers else AdminNotificationRepository.samplePreviewUsers(nowTickMs)
    }
    val safePreviewIndex = previewUserIndex.coerceIn(0, (previewPool.size - 1).coerceAtLeast(0))
    val previewUser = previewPool.getOrNull(safePreviewIndex)
        ?: AdminNotificationRepository.samplePreviewUsers(nowTickMs).first()

    val broadcastRecipientList = remember(
        targetUsers,
        selectedAudience,
        selectedSpecificUids,
        nowTickMs,
        autopilotConfig.inactivityThresholdDays
    ) {
        AdminNotificationRepository.filterAudienceUsers(
            users = targetUsers,
            audience = selectedAudience,
            targetUids = selectedSpecificUids.toList(),
            nowMs = nowTickMs,
            inactivityThresholdDays = autopilotConfig.inactivityThresholdDays
        )
    }
    val activeScheduleCount = remember(schedules) { schedules.count { it.isActive } }

    Surface(
        color = palette.canvas,
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_notification_studio_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MorganHeaderIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Super Admin",
                    onClick = onClose,
                    modifier = Modifier.testTag("notif_studio_back")
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette.signalRed)
                        )
                        Text(
                            text = "NOTIF STUDIO",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = DotoDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                letterSpacing = 1.2.sp
                            ),
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "$adminHandle • ${targetUsers.size} users • $activeScheduleCount live",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                MorganHeaderIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh Notification Studio",
                    onClick = {
                        nowTickMs = System.currentTimeMillis()
                        refreshNonce++
                        autopilotLoaded = false
                        onShowSnackbar("Refreshing notification studio…")
                    },
                    modifier = Modifier.testTag("notif_studio_refresh")
                )
            }

            if (!isAuthorized) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    StudioCard(palette = palette) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = palette.signalRedText,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "SUPER ADMIN ONLY",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = DotoDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = palette.inkPrimary
                            )
                            Text(
                                text = "Signed-in account does not match the authorized Super Admin UID.",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
                                color = palette.inkSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                return@Column
            }

            // 3 Crisp Segmented Tabs
            StudioSegmentedTabs(
                selected = selectedTab,
                activeScheduleCount = activeScheduleCount,
                palette = palette,
                onSelect = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = it
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            when (selectedTab) {
                StudioTab.BROADCAST -> {
                    BroadcastStudioTab(
                        palette = palette,
                        titleField = titleField,
                        bodyField = bodyField,
                        subtextInput = subtextInput,
                        focusedField = focusedComposer,
                        onTitleChange = { titleField = it },
                        onBodyChange = { bodyField = it },
                        onSubtextChange = { subtextInput = it.take(40) },
                        onFocusChanged = { focusedComposer = it },
                        onInsertToken = { token ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (focusedComposer == FocusedComposerField.TITLE) {
                                titleField = insertTokenAtCursor(titleField, token)
                            } else {
                                bodyField = insertTokenAtCursor(bodyField, token)
                            }
                        },
                        selectedVibe = selectedVibe,
                        customPrompt = customAiPrompt,
                        isGeneratingAi = isGeneratingAi,
                        aiError = aiError,
                        aiModelUsed = aiModelUsed,
                        aiVariations = aiVariations,
                        appliedVariationIdx = appliedVariationIdx,
                        onSelectVibe = { vibe ->
                            selectedVibe = vibe
                            selectedBadge = vibe.defaultBadge
                            selectedCta = vibe.defaultCta
                            subtextInput = defaultSubtextFor(vibe.wireMood, vibe.defaultBadge)
                            aiError = null
                        },
                        onCustomPromptChange = { customAiPrompt = it },
                        onGenerateAi = {
                            val r = repo ?: return@BroadcastStudioTab
                            if (isGeneratingAi) return@BroadcastStudioTab
                            if (selectedVibe.isCustom && customAiPrompt.isBlank()) {
                                aiError = "Enter a short prompt for Gemini first."
                                return@BroadcastStudioTab
                            }
                            scope.launch {
                                isGeneratingAi = true
                                aiError = null
                                appliedVariationIdx = -1
                                r.generateAiVariations(
                                    mood = selectedVibe.wireMood,
                                    customInstruction = customAiPrompt,
                                    baseTitle = titleField.text,
                                    baseBody = bodyField.text,
                                    audience = selectedAudience
                                ).onSuccess { result ->
                                    aiVariations = result.variations
                                    aiModelUsed = result.modelUsed
                                    onShowSnackbar("Generated ${result.variations.size} variations via ${result.modelUsed}")
                                }.onFailure { err ->
                                    aiError = err.message ?: "Gemini generation failed."
                                }
                                isGeneratingAi = false
                            }
                        },
                        onApplyVariation = { index, variation ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            appliedVariationIdx = index
                            titleField = TextFieldValue(variation.title, TextRange(variation.title.length))
                            bodyField = TextFieldValue(variation.body, TextRange(variation.body.length))
                            if (variation.subtext.isNotBlank()) subtextInput = variation.subtext.take(40)
                            selectedBadge = SmartNotificationBadgeIcon.fromWire(variation.badgeIcon)
                            selectedCta = SmartNotificationCta.fromDeepLink(variation.deepLink)
                            onShowSnackbar("Applied variation ${index + 1}")
                        },
                        previewUser = previewUser,
                        previewPool = previewPool,
                        previewIndex = safePreviewIndex,
                        usingSamplePreview = targetUsers.isEmpty(),
                        usersLoading = usersLoading,
                        usersError = usersError,
                        onSelectPreviewIndex = { previewUserIndex = it },
                        selectedAudience = selectedAudience,
                        selectedSpecificCount = selectedSpecificUids.size,
                        recipientCount = broadcastRecipientList.size,
                        onSelectAudience = { aud ->
                            selectedAudience = aud
                            if (aud == SmartNotificationAudience.SPECIFIC_USERS && selectedSpecificUids.isEmpty()) {
                                showSpecificUsersSheet = true
                            }
                        },
                        onOpenSpecificPicker = { showSpecificUsersSheet = true },
                        selectedBadge = selectedBadge,
                        onSelectBadge = { selectedBadge = it },
                        selectedCta = selectedCta,
                        onSelectCta = { selectedCta = it },
                        allowQuietHoursOverride = allowQuietHoursOverride,
                        onToggleQuietOverride = { allowQuietHoursOverride = it },
                        priorityOverride = priorityOverride,
                        onTogglePriorityOverride = { priorityOverride = it },
                        isSendingTest = isSendingTest,
                        isSendingBroadcast = isSendingBroadcast,
                        onSendTestToSelf = {
                            val r = repo ?: return@BroadcastStudioTab
                            if (isSendingTest || isSendingBroadcast) return@BroadcastStudioTab
                            if (titleField.text.isBlank() || bodyField.text.isBlank()) {
                                onShowSnackbar("Add a title and message first.")
                                return@BroadcastStudioTab
                            }
                            scope.launch {
                                isSendingTest = true
                                val req = SmartBroadcastRequest(
                                    mode = "SEND_NOW",
                                    title = titleField.text,
                                    body = bodyField.text,
                                    subtext = subtextInput.ifBlank { defaultSubtextFor(selectedVibe.wireMood, selectedBadge) },
                                    badgeIcon = selectedBadge.wire,
                                    ctaLabel = selectedCta.label,
                                    deepLink = selectedCta.deepLink,
                                    audience = SmartNotificationAudience.SPECIFIC_USERS.wire,
                                    targetUids = listOf(adminUid),
                                    aiMood = selectedVibe.wireMood,
                                    customInstruction = customAiPrompt,
                                    priorityOverride = true,
                                    allowDuringQuietHours = true
                                )
                                r.sendBroadcastNow(req, isTestToSelf = true)
                                    .onSuccess { res ->
                                        onShowSnackbar("Test push sent (${res.sentCount} delivered)")
                                    }
                                    .onFailure { err ->
                                        onShowSnackbar(err.message ?: "Test push failed.")
                                    }
                                isSendingTest = false
                            }
                        },
                        onOpenBroadcastConfirm = {
                            if (titleField.text.isBlank() || bodyField.text.isBlank()) {
                                onShowSnackbar("Add a title and message first.")
                            } else if (selectedAudience == SmartNotificationAudience.SPECIFIC_USERS && selectedSpecificUids.isEmpty()) {
                                showSpecificUsersSheet = true
                                onShowSnackbar("Select at least one recipient user.")
                            } else {
                                showBroadcastConfirm = true
                            }
                        },
                        nowMs = nowTickMs,
                        modifier = Modifier.weight(1f)
                    )
                }

                StudioTab.SCHEDULES -> {
                    SchedulesStudioTab(
                        palette = palette,
                        schedules = schedules,
                        targetUsers = targetUsers,
                        isLoading = schedulesLoading,
                        errorMessage = schedulesError,
                        nowMs = nowTickMs,
                        inactivityThresholdDays = autopilotConfig.inactivityThresholdDays,
                        runningScheduleId = runningScheduleId,
                        togglingScheduleId = togglingScheduleId,
                        isSeedingPresets = isSeedingPresets,
                        onCreateNew = {
                            editingSchedule = null
                            showScheduleEditor = true
                        },
                        onEdit = { sched ->
                            editingSchedule = sched
                            showScheduleEditor = true
                        },
                        onDeleteRequest = { sched -> deletingSchedule = sched },
                        onToggleActive = { sched, active ->
                            val r = repo ?: return@SchedulesStudioTab
                            if (togglingScheduleId != null) return@SchedulesStudioTab
                            scope.launch {
                                togglingScheduleId = sched.id
                                r.toggleScheduleActive(sched, active)
                                    .onSuccess {
                                        onShowSnackbar(if (active) "Schedule resumed." else "Schedule paused.")
                                    }
                                    .onFailure { err ->
                                        onShowSnackbar(err.message ?: "Couldn't update schedule.")
                                    }
                                togglingScheduleId = null
                            }
                        },
                        onRunNow = { sched ->
                            val r = repo ?: return@SchedulesStudioTab
                            if (runningScheduleId != null) return@SchedulesStudioTab
                            scope.launch {
                                runningScheduleId = sched.id
                                r.runScheduleNow(sched)
                                    .onSuccess { res ->
                                        onShowSnackbar("Ran schedule: ${res.sentCount} sent, ${res.skippedCount} skipped")
                                    }
                                    .onFailure { err ->
                                        onShowSnackbar(err.message ?: "Run Now failed.")
                                    }
                                runningScheduleId = null
                            }
                        },
                        onSeedSinglePreset = { preset ->
                            val r = repo ?: return@SchedulesStudioTab
                            if (isSeedingPresets) return@SchedulesStudioTab
                            scope.launch {
                                isSeedingPresets = true
                                r.seedPreset(preset)
                                    .onSuccess { onShowSnackbar("Added preset: ${preset.title.replace("/first_name", "Friend")}") }
                                    .onFailure { err -> onShowSnackbar(err.message ?: "Couldn't add preset.") }
                                isSeedingPresets = false
                            }
                        },
                        onSeedAllPresets = {
                            val r = repo ?: return@SchedulesStudioTab
                            if (isSeedingPresets) return@SchedulesStudioTab
                            scope.launch {
                                isSeedingPresets = true
                                r.seedPresets(schedules)
                                    .onSuccess { count ->
                                        onShowSnackbar(
                                            if (count == 0) "All 4 presets are already scheduled."
                                            else "Seeded $count smart schedule preset(s)."
                                        )
                                    }
                                    .onFailure { err -> onShowSnackbar(err.message ?: "Couldn't seed presets.") }
                                isSeedingPresets = false
                            }
                        },
                        adminUid = adminUid,
                        modifier = Modifier.weight(1f)
                    )
                }

                StudioTab.AUTOPILOT -> {
                    AutopilotAndLogsTab(
                        palette = palette,
                        savedConfig = autopilotConfig,
                        draftConfig = autopilotDraft,
                        isSaving = isSavingAutopilot,
                        configError = autopilotError,
                        logs = logs,
                        logsLoading = logsLoading,
                        logsError = logsError,
                        nowMs = nowTickMs,
                        onUpdateDraft = { autopilotDraft = it },
                        onSaveConfig = {
                            val r = repo ?: return@AutopilotAndLogsTab
                            if (isSavingAutopilot) return@AutopilotAndLogsTab
                            scope.launch {
                                isSavingAutopilot = true
                                r.saveAutopilotConfig(autopilotDraft)
                                    .onSuccess {
                                        autopilotConfig = autopilotDraft.copy(lastHeartbeatAtMs = autopilotConfig.lastHeartbeatAtMs)
                                        onShowSnackbar("Auto-Pilot settings saved.")
                                    }
                                    .onFailure { err ->
                                        onShowSnackbar(err.message ?: "Couldn't save Auto-Pilot config.")
                                    }
                                isSavingAutopilot = false
                            }
                        },
                        onResetDraft = { autopilotDraft = autopilotConfig },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Specific Users Multi-Select Sheet
    if (showSpecificUsersSheet) {
        SpecificUsersPickerSheet(
            palette = palette,
            users = targetUsers,
            selectedUids = selectedSpecificUids,
            onToggleUid = { uid ->
                selectedSpecificUids = if (uid in selectedSpecificUids) {
                    selectedSpecificUids - uid
                } else {
                    selectedSpecificUids + uid
                }
            },
            onClearAll = { selectedSpecificUids = emptySet() },
            onDismiss = { showSpecificUsersSheet = false }
        )
    }

    // Broadcast Confirmation Dialog
    if (showBroadcastConfirm) {
        val count = broadcastRecipientList.size
        AlertDialog(
            onDismissRequest = { if (!isSendingBroadcast) showBroadcastConfirm = false },
            containerColor = palette.card,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Send Broadcast?",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DotoDisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = palette.inkPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Will send personalized push to $count ${if (count == 1) "user" else "users"}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = GeistSansFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.inkPrimary
                    )
                    Surface(
                        color = palette.tray,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.hairline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "AUDIENCE: ${selectedAudience.label.uppercase(Locale.US)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                                color = palette.inkSecondary
                            )
                            Text(
                                text = SmartNotificationEngine.resolveTemplate(
                                    text = titleField.text,
                                    fullName = previewUser.displayName,
                                    profile = previewUser.notificationProfile,
                                    nowMs = nowTickMs
                                ),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = GeistSansFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = SmartNotificationEngine.resolveTemplate(
                                    text = bodyField.text,
                                    fullName = previewUser.displayName,
                                    profile = previewUser.notificationProfile,
                                    nowMs = nowTickMs
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
                                color = palette.inkSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (allowQuietHoursOverride) {
                        Text(
                            text = "Quiet hours override enabled.",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                            color = palette.signalRedText
                        )
                    }
                }
            },
            confirmButton = {
                Surface(
                    onClick = {
                        val r = repo
                        if (r != null && !isSendingBroadcast) {
                        scope.launch {
                            isSendingBroadcast = true
                            val req = SmartBroadcastRequest(
                                mode = "SEND_NOW",
                                title = titleField.text,
                                body = bodyField.text,
                                subtext = subtextInput.ifBlank { defaultSubtextFor(selectedVibe.wireMood, selectedBadge) },
                                badgeIcon = selectedBadge.wire,
                                ctaLabel = selectedCta.label,
                                deepLink = selectedCta.deepLink,
                                audience = selectedAudience.wire,
                                targetUids = selectedSpecificUids.toList(),
                                aiMood = selectedVibe.wireMood,
                                customInstruction = customAiPrompt,
                                priorityOverride = priorityOverride,
                                allowDuringQuietHours = allowQuietHoursOverride
                            )
                            r.sendBroadcastNow(req, isTestToSelf = false)
                                .onSuccess { res ->
                                    showBroadcastConfirm = false
                                    onShowSnackbar("Broadcast sent: ${res.sentCount} delivered, ${res.skippedCount} skipped")
                                }
                                .onFailure { err ->
                                    onShowSnackbar(err.message ?: "Broadcast failed.")
                                }
                            isSendingBroadcast = false
                        }
                        }
                    },
                    enabled = !isSendingBroadcast,
                    shape = CircleShape,
                    color = palette.signalRed,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isSendingBroadcast) {
                            NothingMatrixLoader(
                                sizeDp = 16.dp,
                                tokens = palette.tokens.copy(
                                    dotMatrixActive = Color.White,
                                    dotMatrixInactive = Color.White.copy(alpha = 0.28f),
                                    nothingRed = Color.White
                                )
                            )
                        }
                        Text(
                            text = if (isSendingBroadcast) "Sending…" else "Send Now",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                            color = Color.White
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSendingBroadcast,
                    onClick = { showBroadcastConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                        color = palette.inkSecondary
                    )
                }
            }
        )
    }

    // Delete Schedule Confirmation Dialog
    deletingSchedule?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingSchedule = null },
            containerColor = palette.card,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Delete Schedule?",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DotoDisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = palette.inkPrimary
                )
            },
            text = {
                Text(
                    text = "Remove \"${target.title.ifBlank { formatScheduleBadge(target) }}\" permanently?",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = GeistSansFontFamily),
                    color = palette.inkSecondary
                )
            },
            confirmButton = {
                Surface(
                    onClick = {
                        val r = repo ?: return@Surface
                        deletingSchedule = null
                        scope.launch {
                            r.deleteSchedule(target.id)
                                .onSuccess { onShowSnackbar("Schedule deleted.") }
                                .onFailure { err -> onShowSnackbar(err.message ?: "Delete failed.") }
                        }
                    },
                    shape = CircleShape,
                    color = palette.signalRed,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Delete",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                            color = Color.White
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingSchedule = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                        color = palette.inkSecondary
                    )
                }
            }
        )
    }

    // Create / Edit Schedule Bottom Sheet
    if (showScheduleEditor) {
        ScheduleEditorSheet(
            palette = palette,
            initial = editingSchedule,
            allUsers = targetUsers,
            adminUid = adminUid,
            nowMs = nowTickMs,
            onDismiss = { showScheduleEditor = false },
            onSave = { draft ->
                val r = repo ?: return@ScheduleEditorSheet
                scope.launch {
                    val result = if (editingSchedule == null) {
                        r.createSchedule(draft)
                    } else {
                        r.updateSchedule(draft)
                    }
                    result.onSuccess {
                        showScheduleEditor = false
                        onShowSnackbar(
                            if (editingSchedule == null) "Schedule created." else "Schedule updated."
                        )
                    }.onFailure { err ->
                        onShowSnackbar(err.message ?: "Couldn't save schedule.")
                    }
                }
            }
        )
    }
}

// =============================================================================
// Segmented Tab Bar
// =============================================================================

@Composable
private fun StudioSegmentedTabs(
    selected: StudioTab,
    activeScheduleCount: Int,
    palette: StudioPalette,
    onSelect: (StudioTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = palette.tray,
        shape = CircleShape,
        border = BorderStroke(1.dp, palette.hairline),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudioTab.entries.forEach { tab ->
                val isSelected = tab == selected
                val bg by animateColorAsState(
                    targetValue = if (isSelected) palette.activePillBg else Color.Transparent,
                    animationSpec = tween(160),
                    label = "studio_tab_bg"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) palette.activePillFg else palette.inkSecondary,
                    animationSpec = tween(160),
                    label = "studio_tab_fg"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .clickable { onSelect(tab) }
                        .testTag("notif_tab_${tab.name.lowercase(Locale.US)}")
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (tab == StudioTab.SCHEDULES && activeScheduleCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.signalRed)
                            )
                        }
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.5.sp
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// Tab 1 — Broadcast
// =============================================================================

@Composable
private fun BroadcastStudioTab(
    palette: StudioPalette,
    titleField: TextFieldValue,
    bodyField: TextFieldValue,
    subtextInput: String,
    focusedField: FocusedComposerField,
    onTitleChange: (TextFieldValue) -> Unit,
    onBodyChange: (TextFieldValue) -> Unit,
    onSubtextChange: (String) -> Unit,
    onFocusChanged: (FocusedComposerField) -> Unit,
    onInsertToken: (String) -> Unit,
    selectedVibe: AiVibeOption,
    customPrompt: String,
    isGeneratingAi: Boolean,
    aiError: String?,
    aiModelUsed: String,
    aiVariations: List<AiPreviewVariation>,
    appliedVariationIdx: Int,
    onSelectVibe: (AiVibeOption) -> Unit,
    onCustomPromptChange: (String) -> Unit,
    onGenerateAi: () -> Unit,
    onApplyVariation: (Int, AiPreviewVariation) -> Unit,
    previewUser: AdminNotificationTargetUser,
    previewPool: List<AdminNotificationTargetUser>,
    previewIndex: Int,
    usingSamplePreview: Boolean,
    usersLoading: Boolean,
    usersError: String?,
    onSelectPreviewIndex: (Int) -> Unit,
    selectedAudience: SmartNotificationAudience,
    selectedSpecificCount: Int,
    recipientCount: Int,
    onSelectAudience: (SmartNotificationAudience) -> Unit,
    onOpenSpecificPicker: () -> Unit,
    selectedBadge: SmartNotificationBadgeIcon,
    onSelectBadge: (SmartNotificationBadgeIcon) -> Unit,
    selectedCta: SmartNotificationCta,
    onSelectCta: (SmartNotificationCta) -> Unit,
    allowQuietHoursOverride: Boolean,
    onToggleQuietOverride: (Boolean) -> Unit,
    priorityOverride: Boolean,
    onTogglePriorityOverride: (Boolean) -> Unit,
    isSendingTest: Boolean,
    isSendingBroadcast: Boolean,
    onSendTestToSelf: () -> Unit,
    onOpenBroadcastConfirm: () -> Unit,
    nowMs: Long,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Multi-User Notification Preview
        item(key = "broadcast_preview", contentType = "preview") {
            LiveNotificationPreviewCard(
                palette = palette,
                titleTemplate = titleField.text,
                bodyTemplate = bodyField.text,
                subtext = subtextInput.ifBlank { defaultSubtextFor(selectedVibe.wireMood, selectedBadge) },
                badgeIcon = selectedBadge,
                cta = selectedCta,
                previewUser = previewUser,
                previewPool = previewPool,
                previewIndex = previewIndex,
                usingSamplePreview = usingSamplePreview,
                usersLoading = usersLoading,
                usersError = usersError,
                onSelectIndex = onSelectPreviewIndex,
                nowMs = nowMs
            )
        }

        // 2. Composer with Command Chips
        item(key = "broadcast_composer", contentType = "composer") {
            StudioCard(palette = palette) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionEyebrow("MESSAGE COMPOSER", palette)
                        Surface(
                            shape = CircleShape,
                            color = palette.tray,
                            border = BorderStroke(1.dp, palette.hairline)
                        ) {
                            Text(
                                text = "INSERT -> ${if (focusedField == FocusedComposerField.TITLE) "TITLE" else "MESSAGE"}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 9.5.sp
                                ),
                                color = palette.inkSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // One-tap Command Chips above inputs
                    CommandChipsRow(palette = palette, onInsertToken = onInsertToken)

                    OutlinedTextField(
                        value = titleField,
                        onValueChange = { if (it.text.length <= 64) onTitleChange(it) },
                        label = {
                            Text(
                                "Title",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = GeistMonoFontFamily)
                            )
                        },
                        supportingText = {
                            Text(
                                "${titleField.text.length}/64",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.inkTertiary
                            )
                        },
                        singleLine = true,
                        colors = studioTextFieldColors(palette),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) onFocusChanged(FocusedComposerField.TITLE) }
                            .testTag("notif_title_input")
                    )

                    OutlinedTextField(
                        value = bodyField,
                        onValueChange = { if (it.text.length <= 180) onBodyChange(it) },
                        label = {
                            Text(
                                "Message",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = GeistMonoFontFamily)
                            )
                        },
                        supportingText = {
                            Text(
                                "${bodyField.text.length}/180",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.inkTertiary
                            )
                        },
                        minLines = 2,
                        maxLines = 4,
                        colors = studioTextFieldColors(palette),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) onFocusChanged(FocusedComposerField.BODY) }
                            .testTag("notif_body_input")
                    )

                    OutlinedTextField(
                        value = subtextInput,
                        onValueChange = onSubtextChange,
                        label = {
                            Text(
                                "Shade Subtext (optional)",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = GeistMonoFontFamily)
                            )
                        },
                        singleLine = true,
                        colors = studioTextFieldColors(palette),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 3. AI Writer Strip ("Write with Gemini")
        item(key = "broadcast_ai_writer", contentType = "ai_writer") {
            StudioCard(palette = palette) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = palette.signalRedText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "WRITE WITH GEMINI",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = palette.inkPrimary
                            )
                        }
                        Surface(
                            color = palette.tray,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, palette.hairline)
                        ) {
                            Text(
                                text = aiModelUsed,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontSize = 9.5.sp
                                ),
                                color = palette.inkSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AI_VIBES.forEach { vibe ->
                            StudioChoicePill(
                                label = vibe.label,
                                selected = selectedVibe == vibe,
                                palette = palette,
                                onClick = { onSelectVibe(vibe) }
                            )
                        }
                    }

                    AnimatedVisibility(visible = selectedVibe.isCustom) {
                        OutlinedTextField(
                            value = customPrompt,
                            onValueChange = { if (it.length <= 240) onCustomPromptChange(it) },
                            label = {
                                Text(
                                    "Custom vibe / instruction",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = GeistMonoFontFamily)
                                )
                            },
                            placeholder = {
                                Text("e.g. Playful winter chai joke inviting friends to Ludo")
                            },
                            minLines = 2,
                            maxLines = 3,
                            colors = studioTextFieldColors(palette),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Surface(
                        onClick = onGenerateAi,
                        enabled = !isGeneratingAi,
                        shape = CircleShape,
                        color = palette.activePillBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("notif_generate_ai_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isGeneratingAi) {
                                NothingMatrixLoader(
                                    sizeDp = 16.dp,
                                    tokens = palette.tokens.copy(
                                        dotMatrixActive = palette.activePillFg,
                                        dotMatrixInactive = palette.activePillFg.copy(alpha = 0.28f),
                                        nothingRed = palette.activePillFg
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Drafting 3 variations…",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                                    color = palette.activePillFg
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.activePillFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Generate 3 Variations",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                                    color = palette.activePillFg
                                )
                            }
                        }
                    }

                    if (!aiError.isNullOrBlank()) {
                        InlineStatusBanner(text = aiError, isError = true, palette = palette)
                    }

                    if (aiVariations.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            aiVariations.forEachIndexed { idx, variation ->
                                val isApplied = appliedVariationIdx == idx
                                Surface(
                                    onClick = { onApplyVariation(idx, variation) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isApplied) palette.signalRedTint else palette.tray,
                                    border = BorderStroke(
                                        width = if (isApplied) 1.5.dp else 1.dp,
                                        color = if (isApplied) palette.signalRed else palette.hairline
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        DotMatrixBadgePreview(
                                            badgeIcon = SmartNotificationBadgeIcon.fromWire(variation.badgeIcon),
                                            sizeDp = 34.dp
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "OPTION ${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = GeistMonoFontFamily,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = if (isApplied) palette.signalRedText else palette.inkTertiary
                                                )
                                                if (isApplied) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = palette.signalRedText,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = "APPLIED",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFamily = GeistMonoFontFamily,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = palette.signalRedText
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = variation.title,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = GeistSansFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = palette.inkPrimary
                                            )
                                            Text(
                                                text = variation.body,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
                                                color = palette.inkSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Target Audience Picker
        item(key = "broadcast_audience", contentType = "audience") {
            StudioCard(palette = palette) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionEyebrow("TARGET AUDIENCE", palette)
                        Surface(
                            color = palette.signalRedTint,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, palette.signalRed.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "$recipientCount ${if (recipientCount == 1) "USER" else "USERS"}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.signalRedText,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmartNotificationAudience.entries.forEach { audience ->
                            StudioChoicePill(
                                label = audience.label,
                                selected = selectedAudience == audience,
                                palette = palette,
                                onClick = { onSelectAudience(audience) }
                            )
                        }
                    }

                    if (selectedAudience == SmartNotificationAudience.SPECIFIC_USERS) {
                        Surface(
                            onClick = onOpenSpecificPicker,
                            shape = RoundedCornerShape(14.dp),
                            color = palette.tray,
                            border = BorderStroke(1.dp, palette.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.People,
                                        contentDescription = null,
                                        tint = palette.inkPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (selectedSpecificCount == 0) {
                                            "Pick specific users…"
                                        } else {
                                            "$selectedSpecificCount user(s) selected"
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = GeistSansFontFamily,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = palette.inkPrimary
                                    )
                                }
                                Text(
                                    text = "EDIT",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = palette.signalRedText
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Visual Style & CTA Picker
        item(key = "broadcast_visual_style", contentType = "visual_style") {
            StudioCard(palette = palette) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionEyebrow("DOT-MATRIX BADGE", palette)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmartNotificationBadgeIcon.entries.forEach { badge ->
                            val isSelected = badge == selectedBadge
                            Surface(
                                onClick = { onSelectBadge(badge) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) palette.activePillBg else palette.tray,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) palette.activePillBg else palette.hairline
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    DotMatrixBadgePreview(badgeIcon = badge, sizeDp = 24.dp)
                                    Text(
                                        text = badge.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) palette.activePillFg else palette.inkPrimary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.hairline)

                    SectionEyebrow("DEEP-LINK ACTION CTA", palette)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmartNotificationCta.entries.forEach { cta ->
                            StudioChoicePill(
                                label = cta.label,
                                selected = selectedCta == cta,
                                palette = palette,
                                onClick = { onSelectCta(cta) }
                            )
                        }
                    }

                    HorizontalDivider(color = palette.hairline)

                    StudioSwitchRow(
                        title = "Allow During Quiet Hours",
                        subtitle = "Deliver even between 10:30 PM – 7:00 AM IST (e.g. New Year).",
                        checked = allowQuietHoursOverride,
                        palette = palette,
                        onCheckedChange = onToggleQuietOverride
                    )

                    StudioSwitchRow(
                        title = "Priority Override",
                        subtitle = "Bypass daily auto-cap for urgent broadcasts.",
                        checked = priorityOverride,
                        palette = palette,
                        onCheckedChange = onTogglePriorityOverride
                    )
                }
            }
        }

        // 6. Send Actions
        item(key = "broadcast_actions", contentType = "actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onSendTestToSelf,
                    enabled = !isSendingTest && !isSendingBroadcast,
                    shape = CircleShape,
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.hairlineStrong.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(0.95f)
                        .heightIn(min = 52.dp)
                        .testTag("notif_send_test_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isSendingTest) {
                            NothingMatrixLoader(sizeDp = 16.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = palette.inkPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSendingTest) "Sending…" else "Send Test",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onOpenBroadcastConfirm,
                    enabled = !isSendingBroadcast && !isSendingTest,
                    shape = CircleShape,
                    color = palette.signalRed,
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 52.dp)
                        .testTag("notif_send_broadcast_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "Broadcast ($recipientCount)",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveNotificationPreviewCard(
    palette: StudioPalette,
    titleTemplate: String,
    bodyTemplate: String,
    subtext: String,
    badgeIcon: SmartNotificationBadgeIcon,
    cta: SmartNotificationCta,
    previewUser: AdminNotificationTargetUser,
    previewPool: List<AdminNotificationTargetUser>,
    previewIndex: Int,
    usingSamplePreview: Boolean,
    usersLoading: Boolean,
    usersError: String?,
    onSelectIndex: (Int) -> Unit,
    nowMs: Long
) {
    val resolvedTitle = remember(titleTemplate, previewUser, nowMs) {
        SmartNotificationEngine.resolveTemplate(
            text = titleTemplate.ifBlank { "Notification title" },
            fullName = previewUser.displayName,
            profile = previewUser.notificationProfile,
            nowMs = nowMs
        )
    }
    val resolvedBody = remember(bodyTemplate, previewUser, nowMs) {
        SmartNotificationEngine.resolveTemplate(
            text = bodyTemplate.ifBlank { "Your personalized message appears here." },
            fullName = previewUser.displayName,
            profile = previewUser.notificationProfile,
            nowMs = nowMs
        )
    }
    val np = previewUser.notificationProfile
    val winRate = if (np.gamesPlayedTotal <= 0) 0 else ((np.gamesWonTotal * 100) / np.gamesPlayedTotal).coerceIn(0, 100)

    StudioCard(palette = palette) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(palette.signalRed)
                    )
                    SectionEyebrow(
                        if (usingSamplePreview) "LIVE PREVIEW • SAMPLE" else "LIVE PREVIEW",
                        palette
                    )
                }

                if (previewPool.size > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val next = (previewIndex - 1 + previewPool.size) % previewPool.size
                                onSelectIndex(next)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = "Previous user preview",
                                tint = palette.inkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "${previewIndex + 1}/${previewPool.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.inkSecondary
                        )
                        IconButton(
                            onClick = {
                                val next = (previewIndex + 1) % previewPool.size
                                onSelectIndex(next)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Next user preview",
                                tint = palette.inkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Authentic mini Android shade preview surface
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (palette.isDark) Color(0xFF0E0E12) else Color(0xFFF7F7F3),
                border = BorderStroke(1.dp, palette.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.signalRed)
                            )
                            Text(
                                text = subtext.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.8.sp
                                ),
                                color = palette.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "now",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 9.5.sp
                            ),
                            color = palette.inkTertiary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        DotMatrixBadgePreview(badgeIcon = badgeIcon, sizeDp = 42.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = resolvedTitle,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = GeistSansFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = palette.inkPrimary
                            )
                            Text(
                                text = resolvedBody,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = GeistSansFontFamily,
                                    lineHeight = 18.sp
                                ),
                                color = palette.inkSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${np.gamesPlayedTotal}G • ${np.gamesWonTotal}W • $winRate%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.inkTertiary
                        )
                        Surface(
                            shape = CircleShape,
                            color = palette.activePillBg
                        ) {
                            Text(
                                text = cta.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = palette.activePillFg,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Quick toggle pills for switching preview users
            if (usersLoading && usingSamplePreview) {
                Text(
                    text = "Loading real users… showing sample preview.",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                    color = palette.inkTertiary
                )
            } else if (!usersError.isNullOrBlank()) {
                InlineStatusBanner(text = usersError, isError = true, palette = palette)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                previewPool.take(8).forEachIndexed { idx, user ->
                    StudioChoicePill(
                        label = SmartNotificationEngine.extractFirstName(user.displayName),
                        selected = idx == previewIndex,
                        palette = palette,
                        compact = true,
                        onClick = { onSelectIndex(idx) }
                    )
                }
            }
        }
    }
}

// =============================================================================
// Tab 2 — Schedules
// =============================================================================

@Composable
private fun SchedulesStudioTab(
    palette: StudioPalette,
    schedules: List<NotificationSchedule>,
    targetUsers: List<AdminNotificationTargetUser>,
    isLoading: Boolean,
    errorMessage: String?,
    nowMs: Long,
    inactivityThresholdDays: Int,
    runningScheduleId: String?,
    togglingScheduleId: String?,
    isSeedingPresets: Boolean,
    onCreateNew: () -> Unit,
    onEdit: (NotificationSchedule) -> Unit,
    onDeleteRequest: (NotificationSchedule) -> Unit,
    onToggleActive: (NotificationSchedule, Boolean) -> Unit,
    onRunNow: (NotificationSchedule) -> Unit,
    onSeedSinglePreset: (NotificationSchedule) -> Unit,
    onSeedAllPresets: () -> Unit,
    adminUid: String,
    modifier: Modifier = Modifier
) {
    val presets = remember(adminUid) { AdminNotificationRepository.buildQuickSeedPresets(adminUid) }
    val existingIds = remember(schedules) { schedules.map { it.id }.toSet() }
    val unseededCount = presets.count { it.id !in existingIds }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + New Schedule CTA
        item(key = "schedules_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SCHEDULER",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DotoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = palette.inkPrimary
                    )
                    Text(
                        text = "${schedules.count { it.isActive }} active • ${schedules.size} total • IST clock",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.inkSecondary
                    )
                }
                Surface(
                    onClick = onCreateNew,
                    shape = CircleShape,
                    color = palette.activePillBg,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("notif_new_schedule_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = palette.activePillFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "New Schedule",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                            color = palette.activePillFg
                        )
                    }
                }
            }
        }

        // 1-Tap Quick-Seed Presets
        item(key = "schedules_presets", contentType = "presets") {
            StudioCard(palette = palette) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionEyebrow("1-TAP QUICK-SEED PRESETS", palette)
                        if (unseededCount > 0) {
                            TextButton(
                                enabled = !isSeedingPresets,
                                onClick = onSeedAllPresets,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (isSeedingPresets) "Adding…" else "Seed All ($unseededCount)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GeistMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = palette.signalRedText
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        presets.forEach { preset ->
                            val alreadyAdded = preset.id in existingIds
                            PresetChipCard(
                                preset = preset,
                                alreadyAdded = alreadyAdded,
                                palette = palette,
                                enabled = !isSeedingPresets && !alreadyAdded,
                                onClick = { onSeedSinglePreset(preset) }
                            )
                        }
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            item(key = "schedules_error", contentType = "error") {
                InlineStatusBanner(text = errorMessage, isError = true, palette = palette)
            }
        }

        if (isLoading && schedules.isEmpty()) {
            item(key = "schedules_loading", contentType = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    NothingMatrixLoader(sizeDp = 28.dp)
                }
            }
        } else if (schedules.isEmpty()) {
            item(key = "schedules_empty", contentType = "empty") {
                StudioCard(palette = palette) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = palette.inkTertiary,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "No schedules yet",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = GeistSansFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.inkPrimary
                        )
                        Text(
                            text = "Tap any quick-seed preset above or create a custom IST schedule.",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
                            color = palette.inkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = schedules,
                key = { it.id },
                contentType = { "schedule_card" }
            ) { schedule ->
                val audienceCount = remember(targetUsers, schedule.audience, schedule.targetUids, nowMs, inactivityThresholdDays) {
                    AdminNotificationRepository.filterAudienceUsers(
                        users = targetUsers,
                        audience = schedule.audienceEnum,
                        targetUids = schedule.targetUids,
                        nowMs = nowMs,
                        inactivityThresholdDays = inactivityThresholdDays
                    ).size
                }
                ScheduleHardwareCard(
                    schedule = schedule,
                    audienceCount = audienceCount,
                    nowMs = nowMs,
                    isRunning = runningScheduleId == schedule.id,
                    isToggling = togglingScheduleId == schedule.id,
                    palette = palette,
                    onToggleActive = { active -> onToggleActive(schedule, active) },
                    onRunNow = { onRunNow(schedule) },
                    onEdit = { onEdit(schedule) },
                    onDelete = { onDeleteRequest(schedule) }
                )
            }
        }

        item(key = "schedules_bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PresetChipCard(
    preset: NotificationSchedule,
    alreadyAdded: Boolean,
    palette: StudioPalette,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val label = when (preset.id) {
        AdminNotificationRepository.PRESET_GOOD_MORNING_ID -> "Daily Good Morning"
        AdminNotificationRepository.PRESET_NYE_2027_ID -> "Happy New Year 2027"
        AdminNotificationRepository.PRESET_WEEKEND_PARTY_ID -> "Weekend Party Push"
        else -> "2-Day Inactivity & Stats"
    }
    val sub = when (preset.id) {
        AdminNotificationRepository.PRESET_GOOD_MORNING_ID -> "8:00 AM IST • AI Fresh"
        AdminNotificationRepository.PRESET_NYE_2027_ID -> "Jan 1 • 12:00 AM IST • Quiet Override"
        AdminNotificationRepository.PRESET_WEEKEND_PARTY_ID -> "Sat & Sun • 6:00 PM IST • AI Fresh"
        else -> "Daily • 5:00 PM IST • AI Fresh"
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (alreadyAdded) palette.successTint else palette.tray,
        border = BorderStroke(1.dp, if (alreadyAdded) palette.successText.copy(alpha = 0.35f) else palette.hairline),
        modifier = Modifier.width(214.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DotMatrixBadgePreview(badgeIcon = preset.badgeIconEnum, sizeDp = 30.dp)
                Surface(
                    shape = CircleShape,
                    color = if (alreadyAdded) palette.successTint else palette.card,
                    border = BorderStroke(
                        1.dp,
                        if (alreadyAdded) palette.successText.copy(alpha = 0.4f) else palette.hairline
                    )
                ) {
                    Text(
                        text = if (alreadyAdded) "ADDED" else "+ ADD",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp
                        ),
                        color = if (alreadyAdded) palette.successText else palette.inkPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = GeistSansFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 10.sp
                ),
                color = palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ScheduleHardwareCard(
    schedule: NotificationSchedule,
    audienceCount: Int,
    nowMs: Long,
    isRunning: Boolean,
    isToggling: Boolean,
    palette: StudioPalette,
    onToggleActive: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isActive = schedule.isActive
    val isCompleted = schedule.status.equals("COMPLETED", ignoreCase = true)
    val computedNextMs = remember(schedule, nowMs) {
        if (schedule.nextRunAtMs > nowMs) schedule.nextRunAtMs
        else if (isActive) SmartNotificationEngine.computeNextRunAtMs(schedule, nowMs)
        else 0L
    }
    val countdownLabel = when {
        isCompleted -> "Completed"
        !isActive -> "Paused"
        computedNextMs <= 0L -> "Scheduled"
        else -> formatCountdown(computedNextMs - nowMs)
    }

    StudioCard(
        palette = palette,
        borderColor = if (isActive) palette.hairlineStrong.copy(alpha = 0.28f) else palette.hairline
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DotMatrixBadgePreview(badgeIcon = schedule.badgeIconEnum, sizeDp = 38.dp)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isActive -> palette.signalRed
                                        isCompleted -> palette.successText
                                        else -> palette.inkTertiary
                                    }
                                )
                        )
                        Text(
                            text = schedule.title.ifBlank { "Untitled Schedule" },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = GeistSansFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = schedule.body,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
                        color = palette.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                NothingToggleSwitch(
                    checked = isActive,
                    enabled = !isToggling && !isCompleted,
                    onCheckedChange = onToggleActive,
                    useRedAccent = true,
                    tokens = palette.tokens
                )
            }

            // Badges Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MicroBadgePill(
                    text = formatScheduleBadge(schedule),
                    bg = palette.tray,
                    fg = palette.inkPrimary,
                    border = palette.hairline
                )
                if (schedule.aiDynamicRewrite) {
                    MicroBadgePill(
                        text = "AI FRESH COPY",
                        bg = palette.signalRedTint,
                        fg = palette.signalRedText,
                        border = palette.signalRed.copy(alpha = 0.35f)
                    )
                }
                if (schedule.allowDuringQuietHours) {
                    MicroBadgePill(
                        text = "QUIET OVERRIDE",
                        bg = palette.warningTint,
                        fg = palette.warningText,
                        border = palette.warningText.copy(alpha = 0.35f)
                    )
                }
                MicroBadgePill(
                    text = "${schedule.audienceEnum.label.uppercase(Locale.US)} • $audienceCount",
                    bg = palette.tray,
                    fg = palette.inkSecondary,
                    border = palette.hairline
                )
            }

            // Next Run Countdown + Runs History
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "NEXT: $countdownLabel",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (isActive) palette.inkPrimary else palette.inkTertiary
                )
                Text(
                    text = if (schedule.totalSentRuns > 0) {
                        "${schedule.totalSentRuns} run(s) • last ${schedule.lastSentCount} sent"
                    } else {
                        "Not run yet"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.inkTertiary
                )
            }

            HorizontalDivider(color = palette.hairline)

            // Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScheduleActionButton(
                    icon = Icons.Rounded.PlayArrow,
                    label = if (isRunning) "Running…" else "Run Now",
                    highlighted = true,
                    enabled = !isRunning,
                    palette = palette,
                    onClick = onRunNow,
                    modifier = Modifier.weight(1.1f)
                )
                ScheduleActionButton(
                    icon = Icons.Rounded.Edit,
                    label = "Edit",
                    highlighted = false,
                    enabled = true,
                    palette = palette,
                    onClick = onEdit,
                    modifier = Modifier.weight(0.9f)
                )
                Surface(
                    onClick = onDelete,
                    shape = RoundedCornerShape(12.dp),
                    color = palette.signalRedTint,
                    border = BorderStroke(1.dp, palette.signalRed.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete schedule",
                            tint = palette.signalRedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    enabled: Boolean,
    palette: StudioPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) palette.activePillBg else palette.tray,
        border = BorderStroke(1.dp, if (highlighted) palette.activePillBg else palette.hairline),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) palette.activePillFg else palette.inkPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (highlighted) palette.activePillFg else palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// =============================================================================
// Tab 3 — Auto-Pilot & Logs
// =============================================================================

@Composable
private fun AutopilotAndLogsTab(
    palette: StudioPalette,
    savedConfig: SmartAutopilotConfig,
    draftConfig: SmartAutopilotConfig,
    isSaving: Boolean,
    configError: String?,
    logs: List<CronNotificationLog>,
    logsLoading: Boolean,
    logsError: String?,
    nowMs: Long,
    onUpdateDraft: (SmartAutopilotConfig) -> Unit,
    onSaveConfig: () -> Unit,
    onResetDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDirty = remember(savedConfig, draftConfig) {
        savedConfig.dailyAutoCap != draftConfig.dailyAutoCap ||
            savedConfig.morningEnabled != draftConfig.morningEnabled ||
            savedConfig.morningHourIst != draftConfig.morningHourIst ||
            savedConfig.morningMinuteIst != draftConfig.morningMinuteIst ||
            savedConfig.nudgeEnabled != draftConfig.nudgeEnabled ||
            savedConfig.nudgeHourIst != draftConfig.nudgeHourIst ||
            savedConfig.nudgeMinuteIst != draftConfig.nudgeMinuteIst ||
            savedConfig.inactivityThresholdDays != draftConfig.inactivityThresholdDays ||
            savedConfig.eveningEnabled != draftConfig.eveningEnabled ||
            savedConfig.eveningHourIst != draftConfig.eveningHourIst ||
            savedConfig.eveningMinuteIst != draftConfig.eveningMinuteIst
    }
    val heartbeatText = if (savedConfig.lastHeartbeatAtMs > 0L) {
        val elapsedMin = ((nowMs - savedConfig.lastHeartbeatAtMs).coerceAtLeast(0L)) / 60_000L
        if (elapsedMin < 1L) "Active • just now"
        else if (elapsedMin < 60L) "Active • ${elapsedMin}m ago"
        else "Last seen • ${formatIstTimestamp(savedConfig.lastHeartbeatAtMs)}"
    } else {
        "Waiting for first cron heartbeat"
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Heartbeat & Model Status Strip
        item(key = "autopilot_heartbeat", contentType = "heartbeat") {
            StudioCard(palette = palette) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                if (savedConfig.lastHeartbeatAtMs > 0L) palette.successText else palette.signalRed
                            )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CRON ENGINE HEARTBEAT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.inkPrimary
                        )
                        Text(
                            text = heartbeatText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.inkSecondary
                        )
                    }
                    MicroBadgePill(
                        text = savedConfig.geminiModel.ifBlank { AdminNotificationRepository.DEFAULT_GEMINI_MODEL },
                        bg = palette.tray,
                        fg = palette.inkPrimary,
                        border = palette.hairline
                    )
                }
            }
        }

        // Auto-Pilot Controls Card
        item(key = "autopilot_controls", contentType = "controls") {
            StudioCard(palette = palette) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = palette.signalRedText,
                            modifier = Modifier.size(16.dp)
                        )
                        SectionEyebrow("AUTO-PILOT CONFIGURATION", palette)
                    }

                    if (!configError.isNullOrBlank()) {
                        InlineStatusBanner(text = configError, isError = true, palette = palette)
                    }

                    // Daily Auto Cap
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Daily Auto Cap",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = GeistSansFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.inkPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 3).forEach { cap ->
                                StudioChoicePill(
                                    label = "$cap / day max",
                                    selected = draftConfig.dailyAutoCap == cap,
                                    palette = palette,
                                    onClick = { onUpdateDraft(draftConfig.copy(dailyAutoCap = cap)) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = palette.hairline)

                    // Slot 1: Good Morning
                    AutopilotSlotBlock(
                        title = "Good Morning Slot",
                        subtitle = "Warm daily opener or New Year / festival edition.",
                        enabled = draftConfig.morningEnabled,
                        hourIst = draftConfig.morningHourIst,
                        minuteIst = draftConfig.morningMinuteIst,
                        palette = palette,
                        onToggle = { onUpdateDraft(draftConfig.copy(morningEnabled = it)) },
                        onTimeChange = { h, m ->
                            onUpdateDraft(draftConfig.copy(morningHourIst = h, morningMinuteIst = m))
                        }
                    )

                    HorizontalDivider(color = palette.hairline)

                    // Slot 2: Behavioral Nudge
                    AutopilotSlotBlock(
                        title = "Behavioral Nudge Slot",
                        subtitle = "Auto-picks chat nudge, game comeback, stats flex, or joke.",
                        enabled = draftConfig.nudgeEnabled,
                        hourIst = draftConfig.nudgeHourIst,
                        minuteIst = draftConfig.nudgeMinuteIst,
                        palette = palette,
                        onToggle = { onUpdateDraft(draftConfig.copy(nudgeEnabled = it)) },
                        onTimeChange = { h, m ->
                            onUpdateDraft(draftConfig.copy(nudgeHourIst = h, nudgeMinuteIst = m))
                        }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Inactivity Nudge Threshold",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = GeistMonoFontFamily),
                            color = palette.inkSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 3, 5).forEach { days ->
                                StudioChoicePill(
                                    label = "$days days",
                                    selected = draftConfig.inactivityThresholdDays == days,
                                    palette = palette,
                                    onClick = {
                                        onUpdateDraft(draftConfig.copy(inactivityThresholdDays = days))
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = palette.hairline)

                    // Slot 3: Evening / Joke / Seasonal
                    AutopilotSlotBlock(
                        title = "Evening / Joke / Seasonal Slot",
                        subtitle = "Fri–Sun hype, witty winter jokes, holidays & trivia.",
                        enabled = draftConfig.eveningEnabled,
                        hourIst = draftConfig.eveningHourIst,
                        minuteIst = draftConfig.eveningMinuteIst,
                        palette = palette,
                        onToggle = { onUpdateDraft(draftConfig.copy(eveningEnabled = it)) },
                        onTimeChange = { h, m ->
                            onUpdateDraft(draftConfig.copy(eveningHourIst = h, eveningMinuteIst = m))
                        }
                    )

                    HorizontalDivider(color = palette.hairline)

                    // Gemini Model Readout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gemini Model",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = GeistSansFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = palette.inkPrimary
                            )
                            Text(
                                text = "Server-side only • fallback bank always active",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                                color = palette.inkTertiary
                            )
                        }
                        Surface(
                            color = palette.tray,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, palette.hairline)
                        ) {
                            Text(
                                text = savedConfig.geminiModel.ifBlank { AdminNotificationRepository.DEFAULT_GEMINI_MODEL },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = palette.inkPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isDirty) {
                            Surface(
                                onClick = onResetDraft,
                                enabled = !isSaving,
                                shape = CircleShape,
                                color = palette.tray,
                                border = BorderStroke(1.dp, palette.hairline),
                                modifier = Modifier
                                    .weight(0.7f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                                        color = palette.inkPrimary
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = onSaveConfig,
                            enabled = isDirty && !isSaving,
                            shape = CircleShape,
                            color = if (isDirty) palette.signalRed else palette.tray,
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("notif_save_autopilot_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (isSaving) {
                                    NothingMatrixLoader(
                                        sizeDp = 16.dp,
                                        tokens = palette.tokens.copy(
                                            dotMatrixActive = Color.White,
                                            dotMatrixInactive = Color.White.copy(alpha = 0.28f),
                                            nothingRed = Color.White
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = when {
                                        isSaving -> "Saving…"
                                        isDirty -> "Save Auto-Pilot"
                                        else -> "Saved"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                                    color = if (isDirty) Color.White else palette.inkTertiary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Delivery Logs Header
        item(key = "logs_header", contentType = "logs_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = palette.inkSecondary,
                    modifier = Modifier.size(16.dp)
                )
                SectionEyebrow("LIVE DELIVERY LOGS (${logs.size})", palette)
            }
        }

        if (!logsError.isNullOrBlank()) {
            item(key = "logs_error", contentType = "error") {
                InlineStatusBanner(text = logsError, isError = true, palette = palette)
            }
        }

        if (logsLoading && logs.isEmpty()) {
            item(key = "logs_loading", contentType = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    NothingMatrixLoader(sizeDp = 24.dp)
                }
            }
        } else if (logs.isEmpty()) {
            item(key = "logs_empty", contentType = "empty") {
                StudioCard(palette = palette) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No delivery logs yet",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = GeistSansFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.inkPrimary
                        )
                        Text(
                            text = "Broadcasts, cron auto-dispatches, and scheduled runs will stream here live.",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
                            color = palette.inkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = logs,
                key = { it.id.ifBlank { "${it.ranAtMs}_${it.mode}" } },
                contentType = { "delivery_log_card" }
            ) { log ->
                DeliveryLogCard(log = log, palette = palette)
            }
        }

        item(key = "logs_bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun AutopilotSlotBlock(
    title: String,
    subtitle: String,
    enabled: Boolean,
    hourIst: Int,
    minuteIst: Int,
    palette: StudioPalette,
    onToggle: (Boolean) -> Unit,
    onTimeChange: (Int, Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSwitchRow(
            title = title,
            subtitle = subtitle,
            checked = enabled,
            palette = palette,
            onCheckedChange = onToggle
        )
        if (enabled) {
            IstTimeStepperRow(
                hourIst = hourIst,
                minuteIst = minuteIst,
                palette = palette,
                onTimeChange = onTimeChange
            )
        }
    }
}

@Composable
private fun DeliveryLogCard(
    log: CronNotificationLog,
    palette: StudioPalette
) {
    val statusUpper = log.status.uppercase(Locale.US).ifBlank { if (log.failedCount > 0) "PARTIAL" else "OK" }
    val statusBg = when {
        statusUpper.contains("FAIL") || statusUpper.contains("ERR") -> palette.signalRedTint
        statusUpper.contains("PARTIAL") || statusUpper.contains("SKIP") -> palette.warningTint
        else -> palette.successTint
    }
    val statusFg = when {
        statusUpper.contains("FAIL") || statusUpper.contains("ERR") -> palette.signalRedText
        statusUpper.contains("PARTIAL") || statusUpper.contains("SKIP") -> palette.warningText
        else -> palette.successText
    }

    StudioCard(palette = palette) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MicroBadgePill(
                        text = log.mode.ifBlank { "RUN" },
                        bg = palette.tray,
                        fg = palette.inkPrimary,
                        border = palette.hairline
                    )
                    MicroBadgePill(
                        text = statusUpper,
                        bg = statusBg,
                        fg = statusFg,
                        border = statusFg.copy(alpha = 0.3f)
                    )
                }
                Text(
                    text = if (log.ranAtMs > 0L) formatIstTimestamp(log.ranAtMs) else "—",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.inkTertiary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LogStatCounter("SENT", log.sentCount, palette.successText, palette)
                LogStatCounter("SKIPPED", log.skippedCount, palette.inkSecondary, palette)
                LogStatCounter("FAILED", log.failedCount, if (log.failedCount > 0) palette.signalRedText else palette.inkTertiary, palette)
                if (log.aiModelUsed.isNotBlank()) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(
                            text = "MODEL",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontSize = 9.sp
                            ),
                            color = palette.inkTertiary
                        )
                        Text(
                            text = log.aiModelUsed,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = GeistMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (log.sampleTitle.isNotBlank() || log.sampleBody.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.tray,
                    border = BorderStroke(1.dp, palette.hairline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (log.sampleTitle.isNotBlank()) {
                            Text(
                                text = log.sampleTitle,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = GeistSansFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (log.sampleBody.isNotBlank()) {
                            Text(
                                text = log.sampleBody,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
                                color = palette.inkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (log.error.isNotBlank()) {
                InlineStatusBanner(text = log.error, isError = true, palette = palette)
            }
        }
    }
}

@Composable
private fun LogStatCounter(label: String, value: Int, valueColor: Color, palette: StudioPalette) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontSize = 9.sp
            ),
            color = palette.inkTertiary
        )
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = DotoDisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor
        )
    }
}

// =============================================================================
// Modals & Bottom Sheets
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpecificUsersPickerSheet(
    palette: StudioPalette,
    users: List<AdminNotificationTargetUser>,
    selectedUids: Set<String>,
    onToggleUid: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(users, query) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) users
        else users.filter {
            it.displayName.lowercase(Locale.US).contains(q) ||
                it.handleLabel.lowercase(Locale.US).contains(q) ||
                it.uid.lowercase(Locale.US).contains(q)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.card,
        contentColor = palette.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "TARGET USERS (${selectedUids.size})",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = DotoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    color = palette.inkPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selectedUids.isNotEmpty()) {
                        TextButton(onClick = onClearAll, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(
                                "Clear",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = GeistMonoFontFamily),
                                color = palette.signalRedText
                            )
                        }
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(
                            "Done",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = GeistMonoFontFamily),
                            color = palette.inkPrimary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search name, @username, or UID") },
                singleLine = true,
                colors = studioTextFieldColors(palette),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(
                    items = filtered,
                    key = { it.uid },
                    contentType = { "user_pick" }
                ) { user ->
                    val selected = user.uid in selectedUids
                    Surface(
                        onClick = { onToggleUid(user.uid) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) palette.signalRedTint else palette.tray,
                        border = BorderStroke(
                            1.dp,
                            if (selected) palette.signalRed else palette.hairline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = GeistSansFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = palette.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${user.handleLabel} • ${if (user.hasFcmToken) "FCM READY" else "NO TOKEN"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                                    color = if (user.hasFcmToken) palette.inkSecondary else palette.warningText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = palette.signalRedText,
                                    modifier = Modifier.size(20.dp)
                                )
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
private fun ScheduleEditorSheet(
    palette: StudioPalette,
    initial: NotificationSchedule?,
    allUsers: List<AdminNotificationTargetUser>,
    adminUid: String,
    nowMs: Long,
    onDismiss: () -> Unit,
    onSave: (NotificationSchedule) -> Unit
) {
    val defaultTomorrow = remember(nowMs) {
        Instant.ofEpochMilli(nowMs).atZone(SmartNotificationEngine.IST_ZONE).toLocalDate().plusDays(1L)
            .format(IST_DATE_INPUT_FORMATTER)
    }
    var frequency by remember(initial) { mutableStateOf(initial?.frequencyEnum ?: ScheduleFrequency.DAILY) }
    var intervalValue by remember(initial) { mutableIntStateOf(initial?.intervalValue?.coerceAtLeast(1) ?: 2) }
    var daysOfWeek by remember(initial) {
        mutableStateOf(
            initial?.daysOfWeek?.filter { it in 1..7 }?.toSet()?.ifEmpty { setOf(6, 7) } ?: setOf(6, 7)
        )
    }
    var istHour by remember(initial) { mutableIntStateOf(initial?.istHour ?: 8) }
    var istMinute by remember(initial) { mutableIntStateOf(initial?.istMinute ?: 0) }
    var oneTimeDate by remember(initial) {
        mutableStateOf(initial?.oneTimeDateIst?.ifBlank { defaultTomorrow } ?: defaultTomorrow)
    }
    var titleField by remember(initial) {
        mutableStateOf(TextFieldValue(initial?.title ?: "Good morning, /first_name!"))
    }
    var bodyField by remember(initial) {
        mutableStateOf(TextFieldValue(initial?.body ?: "A fresh match is calling. Ready to boost your /win_rate?"))
    }
    var focused by remember { mutableStateOf(FocusedComposerField.BODY) }
    var aiDynamicRewrite by remember(initial) { mutableStateOf(initial?.aiDynamicRewrite ?: true) }
    var aiMood by remember(initial) { mutableStateOf(initial?.aiMood?.ifBlank { "MORNING" } ?: "MORNING") }
    var customInstruction by remember(initial) { mutableStateOf(initial?.customInstruction.orEmpty()) }
    var allowDuringQuietHours by remember(initial) { mutableStateOf(initial?.allowDuringQuietHours ?: false) }
    var audience by remember(initial) { mutableStateOf(initial?.audienceEnum ?: SmartNotificationAudience.ALL) }
    var targetUids by remember(initial) { mutableStateOf(initial?.targetUids?.toSet().orEmpty()) }
    var badgeIcon by remember(initial) { mutableStateOf(initial?.badgeIconEnum ?: SmartNotificationBadgeIcon.SUN) }
    var cta by remember(initial) { mutableStateOf(initial?.ctaEnum ?: SmartNotificationCta.OPEN_APP) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val draftSchedule = remember(
        initial, frequency, intervalValue, daysOfWeek, istHour, istMinute, oneTimeDate,
        titleField.text, bodyField.text, aiDynamicRewrite, aiMood, customInstruction,
        allowDuringQuietHours, audience, targetUids, badgeIcon, cta
    ) {
        NotificationSchedule(
            id = initial?.id.orEmpty(),
            title = titleField.text.trim(),
            body = bodyField.text.trim(),
            subtext = initial?.subtext?.ifBlank { defaultSubtextFor(aiMood, badgeIcon) }
                ?: defaultSubtextFor(aiMood, badgeIcon),
            frequency = frequency.wire,
            intervalValue = intervalValue.coerceAtLeast(1),
            daysOfWeek = daysOfWeek.sorted(),
            istHour = istHour,
            istMinute = istMinute,
            oneTimeDateIst = oneTimeDate.trim(),
            audience = audience.wire,
            targetUids = targetUids.toList(),
            badgeIcon = badgeIcon.wire,
            cta = cta.deepLink,
            aiDynamicRewrite = aiDynamicRewrite,
            aiMood = aiMood,
            customInstruction = customInstruction.trim(),
            allowDuringQuietHours = allowDuringQuietHours,
            priorityOverride = initial?.priorityOverride ?: false,
            status = initial?.status ?: "ACTIVE",
            lastSentAtMs = initial?.lastSentAtMs ?: 0L,
            lastSentCount = initial?.lastSentCount ?: 0,
            totalSentRuns = initial?.totalSentRuns ?: 0,
            createdAtMs = initial?.createdAtMs ?: 0L,
            createdByUid = initial?.createdByUid?.ifBlank { adminUid } ?: adminUid
        )
    }

    val nextRunPreviewMs = remember(draftSchedule, nowMs) {
        SmartNotificationEngine.computeNextRunAtMs(draftSchedule, nowMs)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.card,
        contentColor = palette.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (initial == null) "NEW SCHEDULE" else "EDIT SCHEDULE",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DotoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = palette.inkPrimary
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.inkSecondary)
                }
            }

            // Frequency selector
            SectionEyebrow("FREQUENCY", palette)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScheduleFrequency.entries.forEach { freq ->
                    StudioChoicePill(
                        label = freq.label,
                        selected = frequency == freq,
                        palette = palette,
                        onClick = { frequency = freq }
                    )
                }
            }

            // Conditional schedule config
            when (frequency) {
                ScheduleFrequency.ONE_TIME -> {
                    val todayStr = Instant.ofEpochMilli(nowMs).atZone(SmartNotificationEngine.IST_ZONE)
                        .toLocalDate().format(IST_DATE_INPUT_FORMATTER)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = oneTimeDate,
                            onValueChange = { oneTimeDate = it.take(10) },
                            label = { Text("IST Date (yyyy-MM-dd)") },
                            singleLine = true,
                            colors = studioTextFieldColors(palette),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioChoicePill("Today", oneTimeDate == todayStr, palette, compact = true) {
                                oneTimeDate = todayStr
                            }
                            StudioChoicePill("Tomorrow", oneTimeDate == defaultTomorrow, palette, compact = true) {
                                oneTimeDate = defaultTomorrow
                            }
                            StudioChoicePill("Jan 1, 2027", oneTimeDate == "2027-01-01", palette, compact = true) {
                                oneTimeDate = "2027-01-01"
                            }
                        }
                    }
                }

                ScheduleFrequency.REPETITIVE_HOURS, ScheduleFrequency.REPETITIVE_DAYS -> {
                    val unit = if (frequency == ScheduleFrequency.REPETITIVE_HOURS) "hour(s)" else "day(s)"
                    val maxVal = if (frequency == ScheduleFrequency.REPETITIVE_HOURS) 72 else 30
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Repeat every",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = GeistSansFontFamily),
                            color = palette.inkPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StepperIconButton(Icons.Rounded.Remove, palette) {
                                intervalValue = (intervalValue - 1).coerceAtLeast(1)
                            }
                            Text(
                                text = "$intervalValue $unit",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = GeistMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.inkPrimary
                            )
                            StepperIconButton(Icons.Rounded.Add, palette) {
                                intervalValue = (intervalValue + 1).coerceAtMost(maxVal)
                            }
                        }
                    }
                }

                ScheduleFrequency.WEEKLY -> {
                    SectionEyebrow("DAYS OF WEEK (MON–SUN)", palette)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        WEEKDAY_SHORT_LABELS.forEach { (isoDay, letter) ->
                            val selected = isoDay in daysOfWeek
                            Surface(
                                onClick = {
                                    daysOfWeek = if (selected && daysOfWeek.size > 1) {
                                        daysOfWeek - isoDay
                                    } else {
                                        daysOfWeek + isoDay
                                    }
                                },
                                shape = CircleShape,
                                color = if (selected) palette.activePillBg else palette.tray,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) palette.activePillBg else palette.hairline
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = letter,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = GeistMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (selected) palette.activePillFg else palette.inkPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                ScheduleFrequency.DAILY -> Unit
            }

            // IST Time Picker
            if (frequency != ScheduleFrequency.REPETITIVE_HOURS) {
                SectionEyebrow("TRIGGER TIME (IST)", palette)
                IstTimeStepperRow(
                    hourIst = istHour,
                    minuteIst = istMinute,
                    palette = palette,
                    onTimeChange = { h, m ->
                        istHour = h
                        istMinute = m
                    }
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to 0, 8 to 0, 12 to 0, 17 to 0, 18 to 0, 20 to 30).forEach { (h, m) ->
                        StudioChoicePill(
                            label = formatIstTime(h, m),
                            selected = istHour == h && istMinute == m,
                            palette = palette,
                            compact = true,
                            onClick = {
                                istHour = h
                                istMinute = m
                            }
                        )
                    }
                }
            }

            // Next run preview
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.tray,
                border = BorderStroke(1.dp, palette.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (nextRunPreviewMs > 0L) {
                        "NEXT RUN: ${formatIstTimestamp(nextRunPreviewMs)} (${formatCountdown(nextRunPreviewMs - nowMs)})"
                    } else {
                        "NEXT RUN: Check date"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.inkSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }

            // Title & Body with command chips
            SectionEyebrow("MESSAGE TEMPLATE", palette)
            CommandChipsRow(palette = palette) { token ->
                if (focused == FocusedComposerField.TITLE) {
                    titleField = insertTokenAtCursor(titleField, token)
                } else {
                    bodyField = insertTokenAtCursor(bodyField, token)
                }
            }

            OutlinedTextField(
                value = titleField,
                onValueChange = { if (it.text.length <= 64) titleField = it },
                label = { Text("Title") },
                singleLine = true,
                colors = studioTextFieldColors(palette),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) focused = FocusedComposerField.TITLE }
            )

            OutlinedTextField(
                value = bodyField,
                onValueChange = { if (it.text.length <= 180) bodyField = it },
                label = { Text("Message") },
                minLines = 2,
                maxLines = 4,
                colors = studioTextFieldColors(palette),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) focused = FocusedComposerField.BODY }
            )

            StudioSwitchRow(
                title = "Dynamic Gemini AI Rewrite Each Run",
                subtitle = "Generates fresh non-repeating copy before every scheduled send.",
                checked = aiDynamicRewrite,
                palette = palette,
                onCheckedChange = { aiDynamicRewrite = it }
            )

            AnimatedVisibility(visible = aiDynamicRewrite) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AI_VIBES.filterNot { it.isCustom }.forEach { vibe ->
                            StudioChoicePill(
                                label = vibe.label,
                                selected = aiMood.equals(vibe.wireMood, ignoreCase = true),
                                palette = palette,
                                compact = true,
                                onClick = {
                                    aiMood = vibe.wireMood
                                    badgeIcon = vibe.defaultBadge
                                }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customInstruction,
                        onValueChange = { if (it.length <= 240) customInstruction = it },
                        label = { Text("Extra AI instruction (optional)") },
                        singleLine = true,
                        colors = studioTextFieldColors(palette),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            StudioSwitchRow(
                title = "Allow During Quiet Hours",
                subtitle = "Enable for midnight events like Happy New Year 2027.",
                checked = allowDuringQuietHours,
                palette = palette,
                onCheckedChange = { allowDuringQuietHours = it }
            )

            // Audience, Badge, CTA
            SectionEyebrow("AUDIENCE", palette)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmartNotificationAudience.entries.forEach { aud ->
                    StudioChoicePill(aud.label, audience == aud, palette, compact = true) {
                        audience = aud
                        if (aud == SmartNotificationAudience.SPECIFIC_USERS && targetUids.isEmpty()) {
                            showTargetPicker = true
                        }
                    }
                }
            }
            if (audience == SmartNotificationAudience.SPECIFIC_USERS) {
                TextButton(
                    onClick = { showTargetPicker = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        "Pick specific users (${targetUids.size} selected)",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = GeistMonoFontFamily),
                        color = palette.signalRedText
                    )
                }
            }

            SectionEyebrow("BADGE & CTA", palette)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmartNotificationBadgeIcon.entries.forEach { badge ->
                    val selected = badge == badgeIcon
                    Surface(
                        onClick = { badgeIcon = badge },
                        shape = CircleShape,
                        color = if (selected) palette.activePillBg else palette.tray,
                        border = BorderStroke(1.dp, if (selected) palette.activePillBg else palette.hairline),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DotMatrixBadgePreview(badge, sizeDp = 20.dp)
                            Text(
                                badge.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                                color = if (selected) palette.activePillFg else palette.inkPrimary
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmartNotificationCta.entries.forEach { item ->
                    StudioChoicePill(item.label, cta == item, palette, compact = true) { cta = item }
                }
            }

            if (!validationError.isNullOrBlank()) {
                InlineStatusBanner(text = validationError.orEmpty(), isError = true, palette = palette)
            }

            Surface(
                onClick = {
                    val dateValid = frequency != ScheduleFrequency.ONE_TIME ||
                        runCatching { LocalDate.parse(oneTimeDate.trim(), IST_DATE_INPUT_FORMATTER) }.isSuccess
                    when {
                        !dateValid -> validationError = "Enter a valid date in yyyy-MM-dd format."
                        titleField.text.isBlank() -> validationError = "Enter a notification title."
                        bodyField.text.isBlank() -> validationError = "Enter a notification message."
                        audience == SmartNotificationAudience.SPECIFIC_USERS && targetUids.isEmpty() ->
                            validationError = "Select at least one target user."
                        else -> {
                            validationError = null
                            onSave(draftSchedule)
                        }
                    }
                },
                shape = CircleShape,
                color = palette.signalRed,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (initial == null) "Save Schedule" else "Update Schedule",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                }
            }
        }
    }

    if (showTargetPicker) {
        SpecificUsersPickerSheet(
            palette = palette,
            users = allUsers,
            selectedUids = targetUids,
            onToggleUid = { uid ->
                targetUids = if (uid in targetUids) targetUids - uid else targetUids + uid
            },
            onClearAll = { targetUids = emptySet() },
            onDismiss = { showTargetPicker = false }
        )
    }
}

// =============================================================================
// Reusable Nothing OS Studio Primitives & 7x7 Dot-Matrix Badge Renderer
// =============================================================================

@Composable
private fun StudioCard(
    palette: StudioPalette,
    borderColor: Color = palette.hairline,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.card,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        content()
    }
}

@Composable
private fun SectionEyebrow(text: String, palette: StudioPalette) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = GeistMonoFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp
        ),
        color = palette.inkSecondary
    )
}

@Composable
private fun MicroBadgePill(text: String, bg: Color, fg: Color, border: Color) {
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = GeistMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                fontFeatureSettings = "tnum"
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun StudioChoicePill(
    label: String,
    selected: Boolean,
    palette: StudioPalette,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) palette.activePillBg else palette.tray,
        border = BorderStroke(1.dp, if (selected) palette.activePillBg else palette.hairline),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = if (compact) 12.dp else 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = if (compact) 10.5.sp else 11.5.sp
                ),
                color = if (selected) palette.activePillFg else palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CommandChipsRow(
    palette: StudioPalette,
    onInsertToken: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        COMMAND_TOKENS.forEach { token ->
            Surface(
                onClick = { onInsertToken(token) },
                shape = RoundedCornerShape(10.dp),
                color = palette.tray,
                border = BorderStroke(1.dp, palette.hairlineStrong.copy(alpha = 0.25f)),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = token,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GeistMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.signalRedText
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: StudioPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = GeistSansFontFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = palette.inkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
                color = palette.inkSecondary
            )
        }
        NothingToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            useRedAccent = true,
            tokens = palette.tokens
        )
    }
}

@Composable
private fun IstTimeStepperRow(
    hourIst: Int,
    minuteIst: Int,
    palette: StudioPalette,
    onTimeChange: (Int, Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.tray,
        border = BorderStroke(1.dp, palette.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StepperIconButton(Icons.Rounded.Remove, palette) {
                    onTimeChange((hourIst + 23) % 24, minuteIst)
                }
                Text(
                    text = String.format(Locale.US, "%02d", hourIst),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DotoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.inkPrimary
                )
                StepperIconButton(Icons.Rounded.Add, palette) {
                    onTimeChange((hourIst + 1) % 24, minuteIst)
                }
            }

            Text(
                text = ":",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = DotoDisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = palette.signalRedText
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StepperIconButton(Icons.Rounded.Remove, palette) {
                    onTimeChange(hourIst, (minuteIst + 45) % 60)
                }
                Text(
                    text = String.format(Locale.US, "%02d", minuteIst),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DotoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.inkPrimary
                )
                StepperIconButton(Icons.Rounded.Add, palette) {
                    onTimeChange(hourIst, (minuteIst + 15) % 60)
                }
            }

            Text(
                text = "IST",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = palette.inkSecondary,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
    }
}

@Composable
private fun StepperIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: StudioPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = palette.card,
        border = BorderStroke(1.dp, palette.hairline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.inkPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun InlineStatusBanner(text: String, isError: Boolean, palette: StudioPalette) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isError) palette.signalRedTint else palette.successTint,
        border = BorderStroke(1.dp, (if (isError) palette.signalRedText else palette.successText).copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistSansFontFamily),
            color = if (isError) palette.signalRedText else palette.successText,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun studioTextFieldColors(palette: StudioPalette) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = palette.inkPrimary,
    unfocusedTextColor = palette.inkPrimary,
    focusedContainerColor = palette.tray,
    unfocusedContainerColor = palette.tray,
    focusedBorderColor = palette.inkPrimary,
    unfocusedBorderColor = palette.hairline,
    focusedLabelColor = palette.inkPrimary,
    unfocusedLabelColor = palette.inkSecondary,
    cursorColor = palette.signalRed,
    focusedLeadingIconColor = palette.inkPrimary,
    unfocusedLeadingIconColor = palette.inkSecondary
)

/**
 * Circular obsidian dot-matrix icon matching RichNotificationRenderer's 7×7 LED badge style.
 * Zero APK bitmap bloat; crisp at every density.
 */
@Composable
fun DotMatrixBadgePreview(
    badgeIcon: SmartNotificationBadgeIcon,
    sizeDp: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val pattern = remember(badgeIcon) { badgePixelPattern(badgeIcon) }
    val sparkCoord = remember(badgeIcon) { badgeRedSpark(badgeIcon) }
    Canvas(modifier = modifier.size(sizeDp)) {
        val r = size.minDimension / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawCircle(color = Color(0xFF141416), radius = r, center = Offset(cx, cy))
        drawCircle(
            color = Color(0x38FFFFFF),
            radius = r - 1.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )
        val gridSize = size.minDimension * 0.56f
        val cell = gridSize / 7f
        val startX = cx - gridSize / 2f
        val startY = cy - gridSize / 2f
        val dotR = cell * 0.34f
        for (row in 0 until 7) {
            val line = pattern.getOrNull(row).orEmpty()
            for (col in 0 until 7) {
                val active = line.getOrNull(col) == '#'
                val isSpark = sparkCoord.first == row && sparkCoord.second == col
                val color = when {
                    isSpark -> NOTHING_RED
                    active -> Color.White
                    else -> Color(0x26FFFFFF)
                }
                drawCircle(
                    color = color,
                    radius = dotR,
                    center = Offset(startX + col * cell + cell / 2f, startY + row * cell + cell / 2f)
                )
            }
        }
    }
}

private fun badgePixelPattern(icon: SmartNotificationBadgeIcon): List<String> = when (icon) {
    SmartNotificationBadgeIcon.SUN -> listOf(
        "...#...",
        ".#.#.#.",
        "..###..",
        "###.###",
        "..###..",
        ".#.#.#.",
        "...#..."
    )
    SmartNotificationBadgeIcon.JOKE -> listOf(
        "..###..",
        ".#...#.",
        "#.#.#.#",
        "#.....#",
        "#.#.#.#",
        ".#.###.",
        "..###.."
    )
    SmartNotificationBadgeIcon.PARTY -> listOf(
        ".....#.",
        "..#.#..",
        ".###...",
        ".####..",
        ".#####.",
        "#..##..",
        "##..#.."
    )
    SmartNotificationBadgeIcon.FIREWORK -> listOf(
        "...#...",
        ".#.#.#.",
        "..#.#..",
        "##...##",
        "..#.#..",
        ".#.#.#.",
        "...#..."
    )
    SmartNotificationBadgeIcon.TROPHY -> listOf(
        ".#####.",
        "#######",
        "#.#.#.#",
        ".#####.",
        "..###..",
        "...#...",
        ".#####."
    )
    SmartNotificationBadgeIcon.CHAT -> listOf(
        ".#####.",
        "#.....#",
        "#.#.#.#",
        "#.....#",
        ".##.###",
        ".#.....",
        "......."
    )
    SmartNotificationBadgeIcon.DICE -> listOf(
        ".#####.",
        "#.#...#",
        "#.....#",
        "#..#..#",
        "#.....#",
        "#...#.#",
        ".#####."
    )
    SmartNotificationBadgeIcon.SNOW -> listOf(
        "...#...",
        ".#.#.#.",
        "..###..",
        "#######",
        "..###..",
        ".#.#.#.",
        "...#..."
    )
    SmartNotificationBadgeIcon.ICE_CREAM -> listOf(
        "..###..",
        ".#####.",
        ".#####.",
        "..###..",
        "..###..",
        "...#...",
        "...#..."
    )
}

private fun badgeRedSpark(icon: SmartNotificationBadgeIcon): Pair<Int, Int> = when (icon) {
    SmartNotificationBadgeIcon.SUN -> 3 to 3
    SmartNotificationBadgeIcon.JOKE -> 2 to 4
    SmartNotificationBadgeIcon.PARTY -> 0 to 5
    SmartNotificationBadgeIcon.FIREWORK -> 3 to 3
    SmartNotificationBadgeIcon.TROPHY -> 2 to 3
    SmartNotificationBadgeIcon.CHAT -> 2 to 3
    SmartNotificationBadgeIcon.DICE -> 3 to 3
    SmartNotificationBadgeIcon.SNOW -> 3 to 3
    SmartNotificationBadgeIcon.ICE_CREAM -> 0 to 3
}

// =============================================================================
// Formatting & Cursor Helpers
// =============================================================================

internal fun insertTokenAtCursor(current: TextFieldValue, token: String): TextFieldValue {
    val start = current.selection.min.coerceIn(0, current.text.length)
    val end = current.selection.max.coerceIn(start, current.text.length)
    val prefix = current.text.substring(0, start)
    val suffix = current.text.substring(end)
    val leadingSpace = if (prefix.isNotEmpty() && !prefix.last().isWhitespace() && prefix.last() != '(') " " else ""
    val trailingSpace = if (suffix.isNotEmpty() && !suffix.first().isWhitespace() && suffix.first() !in listOf(',', '.', '!', '?', ':', ';', ')')) " " else ""
    val inserted = "$leadingSpace$token$trailingSpace"
    val nextText = prefix + inserted + suffix
    val cursorPos = prefix.length + inserted.length
    return TextFieldValue(text = nextText, selection = TextRange(cursorPos))
}

private fun defaultSubtextFor(mood: String, badge: SmartNotificationBadgeIcon): String = when {
    mood.equals("NEW_YEAR", ignoreCase = true) || badge == SmartNotificationBadgeIcon.FIREWORK -> "MORGAN • NEW YEAR 2027"
    mood.equals("MORNING", ignoreCase = true) -> "MORGAN • GOOD MORNING"
    mood.equals("JOKE", ignoreCase = true) || badge == SmartNotificationBadgeIcon.JOKE -> "MORGAN • WINTER JOKE"
    mood.equals("WEEKEND", ignoreCase = true) || badge == SmartNotificationBadgeIcon.PARTY -> "MORGAN • WEEKEND"
    mood.equals("STATS", ignoreCase = true) || badge == SmartNotificationBadgeIcon.TROPHY -> "MORGAN • YOUR STATS"
    mood.equals("MISS_YOU", ignoreCase = true) -> "MORGAN • CHECK IN"
    else -> "MORGAN • UPDATE"
}

private fun formatIstTime(hour: Int, minute: Int): String =
    String.format(Locale.US, "%02d:%02d IST", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

private fun formatIstTimestamp(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(SmartNotificationEngine.IST_ZONE).format(IST_LOG_FORMATTER)

private fun formatScheduleBadge(schedule: NotificationSchedule): String {
    val time = formatIstTime(schedule.istHour, schedule.istMinute)
    return when (schedule.frequencyEnum) {
        ScheduleFrequency.ONE_TIME -> {
            val formattedDate = runCatching {
                LocalDate.parse(schedule.oneTimeDateIst.trim(), IST_DATE_INPUT_FORMATTER)
                    .format(IST_SHORT_DATE_FORMATTER)
                    .uppercase(Locale.US)
            }.getOrDefault(schedule.oneTimeDateIst.ifBlank { "ONCE" })
            "$formattedDate • $time"
        }
        ScheduleFrequency.DAILY -> "DAILY • $time"
        ScheduleFrequency.REPETITIVE_HOURS -> "EVERY ${schedule.intervalValue.coerceAtLeast(1)}H"
        ScheduleFrequency.REPETITIVE_DAYS -> "EVERY ${schedule.intervalValue.coerceAtLeast(1)} DAYS • $time"
        ScheduleFrequency.WEEKLY -> {
            val days = schedule.daysOfWeek.filter { it in 1..7 }.distinct().sorted()
                .mapNotNull { WEEKDAY_NAME_MAP[it] }
                .joinToString(", ")
                .ifBlank { "WEEKLY" }
            "WEEKLY • $days • $time"
        }
    }
}

private fun formatCountdown(deltaMs: Long): String {
    if (deltaMs <= 0L) return "due now"
    val totalMin = deltaMs / 60_000L
    val days = totalMin / (24L * 60L)
    val hours = (totalMin % (24L * 60L)) / 60L
    val mins = totalMin % 60L
    return when {
        days > 0L -> "in ${days}d ${hours}h"
        hours > 0L -> "in ${hours}h ${mins}m"
        totalMin > 0L -> "in ${totalMin}m"
        else -> "in <1m"
    }
}
