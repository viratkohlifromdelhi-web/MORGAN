package com.example.ui

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.ChatLockManager
import com.example.data.FeedbackManager
import com.example.data.PinFlowMode
import com.example.data.VerifyPinResult
import com.example.ui.components.MorganSquircleAvatar
import com.example.ui.components.PinKeypad
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MorganTheme
import com.example.ui.theme.nothingHardwareDotGrid
import com.example.ui.theme.withTabularDigits
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val VaultCrimson = Color.hsl(0f, 0.84f, 0.60f)
private val VaultEmerald = Color.hsl(142f, 0.71f, 0.45f)

/**
 * Full-screen Vault Overlay for per-chat 4-digit PIN lock flows.
 * Zero TextField / BasicTextField — strictly uses the custom Compose [PinKeypad]
 * and aggressively dismisses any active Android soft keyboard on entry.
 */
@Composable
fun ChatLockScreen(
    chatId: String,
    chatName: String,
    chatPhotoUrl: String,
    isGroup: Boolean,
    initialMode: PinFlowMode,
    isAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit = onDismiss,
    onAdminBypass: (() -> Unit)? = null,
    onCompletedWithMessage: (String) -> Unit = { onDismiss() },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val colors = MorganTheme.colors
    val studioPrefs = MorganTheme.appearanceStudio
    val nothingTokens = com.example.ui.theme.nothingTokensFor(
        isDark = colors.isDark,
        accentMode = studioPrefs.accentMode
    )
    val vaultBg = if (colors.isNothing) nothingTokens.bgBase else colors.canvas
    val accentPrimary = MaterialTheme.colorScheme.primary

    var currentMode by remember(chatId, initialMode) { mutableStateOf(initialMode) }
    var draftNewPin by remember(chatId, initialMode) { mutableStateOf("") }
    var enteredPin by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var isErrorState by remember { mutableStateOf(false) }
    var isSuccessState by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var cooldownUntilMs by remember(chatId) { mutableLongStateOf(0L) }
    var cooldownSecondsLeft by remember(chatId) { mutableIntStateOf(0) }
    var showDeleteConfirmCard by remember(chatId, initialMode) { mutableStateOf(false) }
    var shackleOpenTarget by remember { mutableStateOf(false) }

    val shakeOffsetDp = remember { Animatable(0f) }
    val shockwaveProgress = remember { Animatable(0f) }
    val cascadeTrigger = remember { mutableIntStateOf(0) }

    // Aggressively clear focus and dismiss the Android system keyboard immediately on entry
    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
        if (initialMode == PinFlowMode.UNLOCK ||
            initialMode == PinFlowMode.VERIFY_FOR_CHANGE ||
            initialMode == PinFlowMode.VERIFY_FOR_DELETE
        ) {
            val activeCooldown = ChatLockManager.getCurrentCooldownUntilMs(context, chatId)
            if (activeCooldown > System.currentTimeMillis()) {
                cooldownUntilMs = activeCooldown
            }
        }
    }

    // Live countdown ticker for 5-attempt 30s cooldown
    LaunchedEffect(cooldownUntilMs) {
        if (cooldownUntilMs <= 0L) {
            cooldownSecondsLeft = 0
            return@LaunchedEffect
        }
        while (true) {
            val now = System.currentTimeMillis()
            if (now >= cooldownUntilMs) {
                cooldownUntilMs = 0L
                cooldownSecondsLeft = 0
                errorMessage = null
                isErrorState = false
                break
            }
            cooldownSecondsLeft = (((cooldownUntilMs - now) + 999L) / 1000L).toInt().coerceAtLeast(1)
            delay(250L)
        }
    }

    val isInCooldown = cooldownSecondsLeft > 0
    val keypadEnabled = !isProcessing && !isSuccessState && !isInCooldown && !showDeleteConfirmCard

    BackHandler(enabled = true) {
        if (!isProcessing) onDismiss()
    }

    fun performConfirmHaptic() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }

    fun performRejectHaptic() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }

    suspend fun triggerWrongPinFeedback(message: String) {
        isErrorState = true
        errorMessage = message
        FeedbackManager.playInvalidAction()
        performRejectHaptic()
        launchShake(shakeOffsetDp)
        delay(420L)
        enteredPin = ""
        isErrorState = false
    }

    suspend fun triggerSuccessWave(openShackle: Boolean, afterDelayMs: Long = 520L) {
        isSuccessState = true
        errorMessage = null
        isErrorState = false
        shackleOpenTarget = openShackle
        cascadeTrigger.intValue += 1
        performConfirmHaptic()
        FeedbackManager.playHomeReached()
        shockwaveProgress.snapTo(0f)
        shockwaveProgress.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
        delay(afterDelayMs.coerceAtLeast(120L))
    }

    fun handleSubmitPin(submitted: String) {
        if (isProcessing || isSuccessState || isInCooldown) return
        scope.launch {
            isProcessing = true
            delay(110L) // Crisp visual beat so the 4th orb finishes its pop animation
            when (currentMode) {
                PinFlowMode.SET_NEW -> {
                    draftNewPin = submitted
                    enteredPin = ""
                    errorMessage = null
                    currentMode = PinFlowMode.CONFIRM_NEW
                    isProcessing = false
                }

                PinFlowMode.CONFIRM_NEW -> {
                    if (submitted != draftNewPin) {
                        isProcessing = false
                        triggerWrongPinFeedback("PINs didn't match • Try again")
                        draftNewPin = ""
                        currentMode = PinFlowMode.SET_NEW
                    } else {
                        val result = ChatLockManager.lockChat(context, chatId, submitted)
                        if (result.isSuccess) {
                            triggerSuccessWave(openShackle = false, afterDelayMs = 260L)
                            onCompletedWithMessage("Chat locked with 4-digit PIN")
                        } else {
                            isProcessing = false
                            triggerWrongPinFeedback(result.exceptionOrNull()?.localizedMessage ?: "Couldn't save PIN")
                        }
                    }
                }

                PinFlowMode.UNLOCK -> {
                    when (val result = ChatLockManager.verifyPin(context, chatId, submitted, unlockSessionOnSuccess = true)) {
                        VerifyPinResult.Success -> {
                            triggerSuccessWave(openShackle = true, afterDelayMs = 180L)
                            onUnlocked()
                        }
                        is VerifyPinResult.NotLocked -> {
                            onUnlocked()
                        }
                        is VerifyPinResult.WrongPin -> {
                            isProcessing = false
                            val left = result.attemptsRemaining
                            triggerWrongPinFeedback("Wrong PIN • $left ${if (left == 1) "attempt" else "attempts"} left")
                        }
                        is VerifyPinResult.Cooldown -> {
                            cooldownUntilMs = result.lockedUntilMs
                            isProcessing = false
                            triggerWrongPinFeedback("Too many attempts • Try again in ${result.remainingSeconds}s")
                        }
                        is VerifyPinResult.Error -> {
                            isProcessing = false
                            triggerWrongPinFeedback(result.message)
                        }
                    }
                }

                PinFlowMode.VERIFY_FOR_CHANGE -> {
                    when (val result = ChatLockManager.verifyPin(context, chatId, submitted, unlockSessionOnSuccess = false)) {
                        VerifyPinResult.Success -> {
                            enteredPin = ""
                            draftNewPin = ""
                            errorMessage = null
                            shackleOpenTarget = true
                            performConfirmHaptic()
                            currentMode = PinFlowMode.CHANGE_NEW
                            isProcessing = false
                        }
                        is VerifyPinResult.NotLocked -> {
                            currentMode = PinFlowMode.SET_NEW
                            enteredPin = ""
                            isProcessing = false
                        }
                        is VerifyPinResult.WrongPin -> {
                            isProcessing = false
                            val left = result.attemptsRemaining
                            triggerWrongPinFeedback("Wrong PIN • $left ${if (left == 1) "attempt" else "attempts"} left")
                        }
                        is VerifyPinResult.Cooldown -> {
                            cooldownUntilMs = result.lockedUntilMs
                            isProcessing = false
                            triggerWrongPinFeedback("Too many attempts • Try again in ${result.remainingSeconds}s")
                        }
                        is VerifyPinResult.Error -> {
                            isProcessing = false
                            triggerWrongPinFeedback(result.message)
                        }
                    }
                }

                PinFlowMode.CHANGE_NEW -> {
                    draftNewPin = submitted
                    enteredPin = ""
                    errorMessage = null
                    shackleOpenTarget = false
                    currentMode = PinFlowMode.CHANGE_CONFIRM
                    isProcessing = false
                }

                PinFlowMode.CHANGE_CONFIRM -> {
                    if (submitted != draftNewPin) {
                        isProcessing = false
                        triggerWrongPinFeedback("PINs didn't match • Try again")
                        draftNewPin = ""
                        currentMode = PinFlowMode.CHANGE_NEW
                    } else {
                        val result = ChatLockManager.changePin(context, chatId, submitted)
                        if (result.isSuccess) {
                            triggerSuccessWave(openShackle = false, afterDelayMs = 240L)
                            onCompletedWithMessage("PIN updated")
                        } else {
                            isProcessing = false
                            triggerWrongPinFeedback(result.exceptionOrNull()?.localizedMessage ?: "Couldn't update PIN")
                        }
                    }
                }

                PinFlowMode.VERIFY_FOR_DELETE -> {
                    when (val result = ChatLockManager.verifyPin(context, chatId, submitted, unlockSessionOnSuccess = false)) {
                        VerifyPinResult.Success -> {
                            enteredPin = ""
                            errorMessage = null
                            shackleOpenTarget = true
                            performConfirmHaptic()
                            showDeleteConfirmCard = true
                            isProcessing = false
                        }
                        is VerifyPinResult.NotLocked -> {
                            onCompletedWithMessage("Chat lock already removed")
                        }
                        is VerifyPinResult.WrongPin -> {
                            isProcessing = false
                            val left = result.attemptsRemaining
                            triggerWrongPinFeedback("Wrong PIN • $left ${if (left == 1) "attempt" else "attempts"} left")
                        }
                        is VerifyPinResult.Cooldown -> {
                            cooldownUntilMs = result.lockedUntilMs
                            isProcessing = false
                            triggerWrongPinFeedback("Too many attempts • Try again in ${result.remainingSeconds}s")
                        }
                        is VerifyPinResult.Error -> {
                            isProcessing = false
                            triggerWrongPinFeedback(result.message)
                        }
                    }
                }
            }
        }
    }

    val (headline, subtitle) = when {
        showDeleteConfirmCard -> "Confirm Unlock" to "Ready to remove PIN protection"
        currentMode == PinFlowMode.SET_NEW -> "Set 4-Digit PIN" to "Lock this chat on your account"
        currentMode == PinFlowMode.CONFIRM_NEW -> "Confirm PIN" to "Re-enter your 4-digit PIN"
        currentMode == PinFlowMode.UNLOCK -> "Enter PIN" to "Unlock conversation to read messages"
        currentMode == PinFlowMode.VERIFY_FOR_CHANGE -> "Verify Current PIN" to "Confirm ownership before changing PIN"
        currentMode == PinFlowMode.CHANGE_NEW -> "New 4-Digit PIN" to "Choose a fresh PIN for this chat"
        currentMode == PinFlowMode.CHANGE_CONFIRM -> "Confirm New PIN" to "Re-enter your new 4-digit PIN"
        else -> "Verify PIN" to "Enter current PIN to remove lock"
    }

    val stateAccent by animateColorAsState(
        targetValue = when {
            isErrorState || isInCooldown -> VaultCrimson
            isSuccessState -> VaultEmerald
            else -> accentPrimary
        },
        animationSpec = tween(220),
        label = "vault_state_accent"
    )

    val subtleBackdropBrush = remember(stateAccent, vaultBg, colors.isDark) {
        Brush.radialGradient(
            colors = listOf(
                stateAccent.copy(alpha = if (colors.isDark) 0.16f else 0.12f),
                vaultBg.copy(alpha = 0.0f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(120f)
            .background(vaultBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("chat_lock_screen")
    ) {
        // Ambient radial wash (+ crisp dot-grid backdrop in Nothing OS mode) behind Vault Orb
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (colors.isNothing) {
                        Modifier
                            .background(nothingTokens.bgBase)
                            .nothingHardwareDotGrid(
                                dotSpacing = 18.dp,
                                dotRadius = 0.85.dp,
                                color = nothingTokens.dotGridColor
                            )
                    } else {
                        Modifier.background(subtleBackdropBrush)
                    }
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Peer Context Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                    border = BorderStroke(
                        0.8.dp,
                        if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.09f)
                    ),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isProcessing) { onDismiss() }
                        .testTag("chat_lock_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .border(
                                width = 1.6.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        stateAccent.copy(alpha = 0.9f),
                                        if (colors.isDark) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.2f)
                                    )
                                ),
                                shape = RoundedCornerShape(15.dp)
                            )
                            .padding(2.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MorganSquircleAvatar(
                            name = chatName,
                            photoUrl = chatPhotoUrl,
                            size = 39.dp,
                            seed = chatId,
                            isGroup = isGroup,
                            isOnline = false,
                            isVoiceActive = false
                        )
                    }
                    Text(
                        text = chatName.ifBlank { if (isGroup) "Group Chat" else "Locked Chat" },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // Centerpiece Morphing Vault Padlock Orb
            VaultPadlockOrb(
                accentColor = stateAccent,
                isDark = colors.isDark,
                isOpen = shackleOpenTarget,
                isError = isErrorState || isInCooldown,
                isSuccess = isSuccessState,
                shockwave = shockwaveProgress.value,
                shakeOffsetDp = shakeOffsetDp.value,
                modifier = Modifier.size(124.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Mode Headline & Subtitle
            AnimatedContent(
                targetState = headline to subtitle,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.96f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.98f))
                },
                label = "vault_headline"
            ) { (titleText, subText) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp
                        ),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subText,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 4 Connected Morphing PIN Orb Nodes
            PinOrbTrackIndicator(
                pinLength = enteredPin.length,
                accentColor = stateAccent,
                isDark = colors.isDark,
                isError = isErrorState || isInCooldown,
                isSuccess = isSuccessState,
                cascadeTrigger = cascadeTrigger.intValue,
                shakeOffsetDp = shakeOffsetDp.value
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Inline Error / Cooldown Status Label
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                contentAlignment = Alignment.Center
            ) {
                val statusText = when {
                    isInCooldown -> "Try again in ${cooldownSecondsLeft}s"
                    !errorMessage.isNullOrBlank() -> errorMessage.orEmpty()
                    else -> ""
                }
                if (statusText.isNotBlank()) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ).withTabularDigits(),
                        color = VaultCrimson,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("chat_lock_status_label")
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // Either Delete Confirmation Card OR Custom 3×4 Numeric Keypad
            AnimatedContent(
                targetState = showDeleteConfirmCard,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(150)) + scaleOut(targetScale = 0.96f))
                },
                label = "vault_bottom_panel"
            ) { confirmDelete ->
                if (confirmDelete) {
                    Surface(
                        shape = RoundedCornerShape(if (colors.isNothing) 18.dp else 24.dp),
                        color = if (colors.isNothing) nothingTokens.surfaceCard else colors.surface,
                        border = BorderStroke(
                            1.dp,
                            when {
                                colors.isNothing -> nothingTokens.hairline
                                colors.isDark -> Color.White.copy(alpha = 0.12f)
                                else -> Color.Black.copy(alpha = 0.08f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 12.dp)
                            .testTag("chat_lock_delete_confirm_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = VaultCrimson.copy(alpha = 0.14f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.LockOpen,
                                        contentDescription = null,
                                        tint = VaultCrimson,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Remove lock from $chatName?",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Anyone using this device will be able to open messages and see previews for this chat again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    enabled = !isProcessing,
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("chat_lock_keep_locked_button")
                                ) {
                                    Text("Keep Locked", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Button(
                                    onClick = {
                                        if (isProcessing) return@Button
                                        scope.launch {
                                            isProcessing = true
                                            val result = ChatLockManager.removePin(context, chatId)
                                            if (result.isSuccess) {
                                                showDeleteConfirmCard = false
                                                triggerSuccessWave(openShackle = true, afterDelayMs = 280L)
                                                onCompletedWithMessage("PIN lock removed")
                                            } else {
                                                isProcessing = false
                                                errorMessage = result.exceptionOrNull()?.localizedMessage
                                                    ?: "Couldn't remove PIN"
                                            }
                                        }
                                    },
                                    enabled = !isProcessing,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = VaultCrimson,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("chat_lock_confirm_remove_button")
                                ) {
                                    Text("Remove PIN", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                } else {
                    PinKeypad(
                        pinLength = enteredPin.length,
                        enabled = keypadEnabled,
                        isErrorTint = isErrorState || isInCooldown,
                        onDigitPress = { digit ->
                            if (enteredPin.length < ChatLockManager.PIN_LENGTH && keypadEnabled) {
                                errorMessage = null
                                isErrorState = false
                                val next = enteredPin + digit
                                enteredPin = next
                                if (next.length == ChatLockManager.PIN_LENGTH) {
                                    handleSubmitPin(next)
                                }
                            }
                        },
                        onBackspacePress = {
                            if (enteredPin.isNotEmpty() && keypadEnabled) {
                                enteredPin = enteredPin.dropLast(1)
                            }
                        },
                        onClearPress = {
                            if (keypadEnabled) {
                                enteredPin = ""
                                errorMessage = null
                                isErrorState = false
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Contextual footer actions: Cancel + optional Admin bypass pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                if (isAdmin && currentMode == PinFlowMode.UNLOCK && onAdminBypass != null) {
                    Surface(
                        shape = CircleShape,
                        color = colors.accentGold.copy(alpha = if (colors.isDark) 0.16f else 0.14f),
                        border = BorderStroke(1.dp, colors.accentGold.copy(alpha = 0.40f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(enabled = !isProcessing) {
                                ChatLockManager.markSessionUnlocked(chatId)
                                onAdminBypass()
                            }
                            .testTag("chat_lock_admin_bypass_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = colors.accentGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Admin Access • Open Without PIN",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.accentGold
                            )
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_lock_cancel_button")
                ) {
                    Text(
                        text = if (currentMode == PinFlowMode.UNLOCK) "Cancel" else "Close",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

private suspend fun launchShake(animatable: Animatable<Float, *>) {
    animatable.snapTo(0f)
    val pattern = listOf(-16f, 15f, -12f, 10f, -6f, 3f, 0f)
    for (target in pattern) {
        animatable.animateTo(
            targetValue = target,
            animationSpec = tween(durationMillis = 48, easing = FastOutSlowInEasing)
        )
    }
}

@Composable
private fun VaultPadlockOrb(
    accentColor: Color,
    isDark: Boolean,
    isOpen: Boolean,
    isError: Boolean,
    isSuccess: Boolean,
    shockwave: Float,
    shakeOffsetDp: Float,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "vault_orb_ambient")
    val breath by infinite.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vault_breath"
    )
    val tickAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vault_tick_rotation"
    )
    val shackleLift by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "vault_shackle_lift"
    )

    val coreBg = if (isDark) MorganTheme.colors.surfaceElevated else MorganTheme.colors.surface
    val iconColor = when {
        isError -> VaultCrimson
        isSuccess -> VaultEmerald
        else -> accentColor
    }

    val gyroTilt = com.example.ui.components.rememberGyroParallaxTiltState(isActive = true)
    Box(
        modifier = modifier
            .graphicsLayer {
                val tilt = gyroTilt.value
                translationX = shakeOffsetDp * density + (tilt.x * 8f)
                translationY = tilt.y * 6f
                rotationY = tilt.x * 5f
                rotationX = -tilt.y * 4f
            }
            .semantics {
                contentDescription = when {
                    isError -> "Wrong PIN padlock"
                    isOpen -> "Unlocked padlock"
                    else -> "Locked padlock"
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.40f

            // Breathing radial aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isDark) 0.28f else 0.20f),
                        accentColor.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.48f * breath
                ),
                radius = baseRadius * 1.48f * breath,
                center = center
            )

            // Precision radial combination-dial ring (12 major ticks + 24 minor ticks)
            val dialR = baseRadius * 1.18f
            drawCircle(
                color = iconColor.copy(alpha = if (isDark) 0.16f else 0.18f),
                radius = dialR,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            for (tick in 0 until 36) {
                val isMajor = tick % 3 == 0
                val deg = tick * 10f + tickAngle * 0.2f
                val rad = (deg * PI / 180.0).toFloat()
                val inner = dialR - (if (isMajor) 7.dp.toPx() else 3.5.dp.toPx())
                drawLine(
                    color = iconColor.copy(alpha = if (isMajor) 0.42f else 0.18f),
                    start = Offset(center.x + cos(rad) * inner, center.y + sin(rad) * inner),
                    end = Offset(center.x + cos(rad) * dialR, center.y + sin(rad) * dialR),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.9.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Shockwave ring on success / lock snap
            if (shockwave in 0.01f..0.99f) {
                val waveRadius = baseRadius * (1.0f + 0.72f * shockwave)
                drawCircle(
                    color = accentColor.copy(alpha = (1f - shockwave) * 0.72f),
                    radius = waveRadius,
                    center = center,
                    style = Stroke(width = 3.dp.toPx() * (1f - shockwave * 0.6f))
                )
            }

            // Faint rotating outer dial tick ring
            val tickRadius = baseRadius * 1.18f
            val tickCount = 36
            val tickColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f)
            rotate(degrees = tickAngle, pivot = center) {
                for (i in 0 until tickCount) {
                    val angleRad = (i * (360f / tickCount)) * (PI / 180.0)
                    val isMajor = i % 3 == 0
                    val innerR = tickRadius - (if (isMajor) 5.5.dp.toPx() else 3.dp.toPx())
                    val outerR = tickRadius
                    val start = Offset(
                        x = center.x + (cos(angleRad) * innerR).toFloat(),
                        y = center.y + (sin(angleRad) * innerR).toFloat()
                    )
                    val end = Offset(
                        x = center.x + (cos(angleRad) * outerR).toFloat(),
                        y = center.y + (sin(angleRad) * outerR).toFloat()
                    )
                    drawLine(
                        color = if (isMajor) accentColor.copy(alpha = 0.36f) else tickColor,
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 1.6.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Metallic core disc
            drawCircle(
                color = coreBg,
                radius = baseRadius * 0.90f,
                center = center
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.68f),
                        if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
                    )
                ),
                radius = baseRadius * 0.90f,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )

            // Padlock Geometry
            val lockBodyW = baseRadius * 0.72f
            val lockBodyH = baseRadius * 0.56f
            val lockBodyLeft = center.x - (lockBodyW / 2f)
            val lockBodyTop = center.y - (lockBodyH * 0.18f)

            val shackleRadius = lockBodyW * 0.31f
            val shackleStroke = 4.2.dp.toPx()
            val shackleBottomY = lockBodyTop + 3.dp.toPx()
            val shackleLiftPx = shackleLift * (lockBodyH * 0.36f)
            val shacklePivot = Offset(center.x + shackleRadius, shackleBottomY - shackleLiftPx)

            rotate(degrees = shackleLift * 24f, pivot = shacklePivot) {
                val shacklePath = Path().apply {
                    moveTo(center.x - shackleRadius, shackleBottomY - shackleLiftPx)
                    lineTo(center.x - shackleRadius, shackleBottomY - shackleRadius * 1.15f - shackleLiftPx)
                    cubicTo(
                        center.x - shackleRadius,
                        shackleBottomY - shackleRadius * 2.1f - shackleLiftPx,
                        center.x + shackleRadius,
                        shackleBottomY - shackleRadius * 2.1f - shackleLiftPx,
                        center.x + shackleRadius,
                        shackleBottomY - shackleRadius * 1.15f - shackleLiftPx
                    )
                    lineTo(center.x + shackleRadius, shackleBottomY - shackleLiftPx * 0.3f)
                }
                drawPath(
                    path = shacklePath,
                    color = iconColor,
                    style = Stroke(width = shackleStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Lock body rounded rect
            drawRoundRect(
                color = iconColor,
                topLeft = Offset(lockBodyLeft, lockBodyTop),
                size = Size(lockBodyW, lockBodyH),
                cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
            )

            // Keyhole dot + stem
            val keyholeColor = if (isDark) Color.Black else Color.White
            val keyholeCenter = Offset(center.x, lockBodyTop + lockBodyH * 0.44f)
            drawCircle(
                color = keyholeColor,
                radius = 3.2.dp.toPx(),
                center = keyholeCenter
            )
            drawLine(
                color = keyholeColor,
                start = keyholeCenter,
                end = Offset(center.x, lockBodyTop + lockBodyH * 0.74f),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun PinOrbTrackIndicator(
    pinLength: Int,
    accentColor: Color,
    isDark: Boolean,
    isError: Boolean,
    isSuccess: Boolean,
    cascadeTrigger: Int,
    shakeOffsetDp: Float
) {
    val trackProgress by animateFloatAsState(
        targetValue = (pinLength.coerceIn(0, ChatLockManager.PIN_LENGTH) - 1).coerceAtLeast(0) /
            (ChatLockManager.PIN_LENGTH - 1).toFloat(),
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "pin_track_fill"
    )
    val trackIdleColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f)

    Box(
        modifier = Modifier
            .width(196.dp)
            .height(34.dp)
            .graphicsLayer {
                translationX = shakeOffsetDp * density
            },
        contentAlignment = Alignment.Center
    ) {
        // Connecting progress track behind the 4 orb nodes
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(4.dp)
        ) {
            val midY = size.height / 2f
            drawLine(
                color = trackIdleColor,
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )
            if (pinLength >= 2) {
                drawLine(
                    color = accentColor.copy(alpha = 0.75f),
                    start = Offset(0f, midY),
                    end = Offset(size.width * trackProgress, midY),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (index in 0 until ChatLockManager.PIN_LENGTH) {
                val isFilled = index < pinLength
                val isNextActive = index == pinLength && !isError && !isSuccess
                PinOrbNode(
                    index = index,
                    isFilled = isFilled,
                    isNextActive = isNextActive,
                    isError = isError,
                    isSuccess = isSuccess,
                    cascadeTrigger = cascadeTrigger,
                    accentColor = accentColor,
                    isDark = isDark
                )
            }
        }
    }
}

@Composable
private fun PinOrbNode(
    index: Int,
    isFilled: Boolean,
    isNextActive: Boolean,
    isError: Boolean,
    isSuccess: Boolean,
    cascadeTrigger: Int,
    accentColor: Color,
    isDark: Boolean
) {
    val popScale = remember { Animatable(1f) }
    val pulseTransition = rememberInfiniteTransition(label = "orb_pulse_$index")
    val nextPulse by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_next_pulse"
    )

    LaunchedEffect(isFilled) {
        if (isFilled) {
            popScale.snapTo(0.4f)
            popScale.animateTo(1.28f, animationSpec = tween(durationMillis = 95, easing = FastOutSlowInEasing))
            popScale.animateTo(
                1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else {
            popScale.animateTo(1f, animationSpec = tween(110))
        }
    }

    LaunchedEffect(cascadeTrigger) {
        if (cascadeTrigger > 0) {
            delay(index * 45L)
            popScale.animateTo(1.32f, animationSpec = tween(90))
            popScale.animateTo(1.0f, animationSpec = spring(dampingRatio = 0.55f))
        }
    }

    val colors = MorganTheme.colors
    val fillColor by animateColorAsState(
        targetValue = when {
            isError && isFilled -> VaultCrimson
            isSuccess -> VaultEmerald
            isFilled -> accentColor
            colors.isNothing -> colors.surfaceElevated
            else -> if (isDark) colors.surfaceElevated else colors.surface
        },
        animationSpec = tween(140),
        label = "orb_fill"
    )
    val rimColor by animateColorAsState(
        targetValue = when {
            isError -> VaultCrimson
            isSuccess -> VaultEmerald
            isFilled -> accentColor
            isNextActive -> accentColor.copy(alpha = 0.85f)
            else -> if (isDark) Color.White.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.20f)
        },
        animationSpec = tween(140),
        label = "orb_rim"
    )

    val effectiveScale = popScale.value * if (isNextActive) nextPulse else 1f
    Box(
        modifier = Modifier
            .size(22.dp)
            .graphicsLayer {
                scaleX = effectiveScale
                scaleY = effectiveScale
            }
            .clip(CircleShape)
            .background(fillColor)
            .border(
                width = if (isFilled || isNextActive || isError) 2.dp else 1.4.dp,
                color = rimColor,
                shape = CircleShape
            )
    )
}
