package com.example.games

import com.example.ui.theme.morganEngraving
import android.util.Log
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedbackManager
import com.example.data.FirebaseProvider
import com.example.ui.theme.LocalMorganColors
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.delay

/**
 * Smart Pre-Game & Truth-or-Dare Prep Countdown overlay (max 10s ceiling).
 *
 * - Loads ONLY the selected [gameKind]'s assets via [ScopedGameAssetLoader.prepare] on background threads.
 * - When multiplayer (`rtdbReadyPath != null` & `activePlayerUids.size > 1`), writes
 *   `$rtdbReadyPath/$myUid = true` once local assets finish and observes peer readiness.
 * - Snaps early into a crisp `3 · 2 · 1 · GO` (~2.4s) launch sequence as soon as local assets
 *   are 100% ready AND (solo mode OR all active players are ready), while enforcing a strict 10s
 *   max ceiling so no player is ever stuck waiting on a disconnected peer.
 */
@Composable
fun GamePrepOverlay(
    gameKind: MorganGameKind,
    myUid: String,
    activePlayerUids: List<String> = emptyList(),
    rtdbReadyPath: String? = null,
    participantAvatarUrls: List<String> = emptyList(),
    compact: Boolean = false,
    onPrepComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalMorganColors.current
    val latestOnComplete by rememberUpdatedState(onPrepComplete)

    val cleanMyUid = remember(myUid) { myUid.trim() }
    val normalizedPeers = remember(activePlayerUids, cleanMyUid) {
        activePlayerUids
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("bot_", ignoreCase = true) && !it.startsWith("local_", ignoreCase = true) }
            .distinct()
    }
    val isMultiplayerGate = !rtdbReadyPath.isNullOrBlank() && normalizedPeers.size > 1 && cleanMyUid.isNotBlank()

    var assetProgress by remember(gameKind, rtdbReadyPath) { mutableFloatStateOf(0.08f) }
    var statusText by remember(gameKind, rtdbReadyPath) { mutableStateOf("Preparing ${gameKind.displayTitle}…") }
    var localAssetsReady by remember(gameKind, rtdbReadyPath) { mutableStateOf(false) }
    var readyUids by remember(gameKind, rtdbReadyPath) { mutableStateOf<Set<String>>(emptySet()) }
    var secondsRemaining by remember(gameKind, rtdbReadyPath) { mutableIntStateOf(10) }
    var countdownLabel by remember(gameKind, rtdbReadyPath) { mutableStateOf("10") }
    var isFinalSnap by remember(gameKind, rtdbReadyPath) { mutableStateOf(false) }
    var didFinish by remember(gameKind, rtdbReadyPath) { mutableStateOf(false) }

    val animatedProgress by animateFloatAsState(
        targetValue = assetProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "prep_progress"
    )

    // 1. Run game-scoped asset preparation off-main-thread
    LaunchedEffect(gameKind, rtdbReadyPath) {
        ScopedGameAssetLoader.prepare(
            context = context.applicationContext,
            kind = gameKind,
            participantAvatarUrls = participantAvatarUrls,
            onProgress = { progress, label ->
                assetProgress = progress
                statusText = label
            }
        )
        localAssetsReady = true
        if (cleanMyUid.isNotBlank()) {
            readyUids = readyUids + cleanMyUid
        }
        if (isMultiplayerGate && !rtdbReadyPath.isNullOrBlank()) {
            runCatching {
                val ref = FirebaseProvider.getRealtimeDatabase(context.applicationContext)
                    .getOrNull()
                    ?.getReference(rtdbReadyPath)
                    ?.child(cleanMyUid)
                ref?.onDisconnect()?.removeValue()
                ref?.setValue(true)
            }.onFailure { Log.w("GamePrepOverlay", "Failed to publish ready flag: ${it.message}") }
        }
    }

    // 2. Observe RTDB readyPlayers/$uid when in multiplayer
    DisposableEffect(isMultiplayerGate, rtdbReadyPath) {
        if (!isMultiplayerGate || rtdbReadyPath.isNullOrBlank()) {
            onDispose {}
        } else {
            val dbRef = runCatching {
                FirebaseProvider.getRealtimeDatabase(context.applicationContext)
                    .getOrNull()
                    ?.getReference(rtdbReadyPath)
            }.getOrNull()
            if (dbRef == null) {
                onDispose {}
            } else {
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val set = HashSet<String>()
                        snapshot.children.forEach { child ->
                            val uid = child.key?.trim().orEmpty()
                            val ready = child.getValue(Boolean::class.java) ?: false
                            if (uid.isNotBlank() && ready) set.add(uid)
                        }
                        if (localAssetsReady && cleanMyUid.isNotBlank()) {
                            set.add(cleanMyUid)
                        }
                        readyUids = set
                    }

                    override fun onCancelled(error: DatabaseError) = Unit
                }
                dbRef.addValueEventListener(listener)
                onDispose {
                    runCatching { dbRef.removeEventListener(listener) }
                }
            }
        }
    }

    val allPeersReady = !isMultiplayerGate || normalizedPeers.all { it in readyUids }

    // 3. Smart 10s ceiling timer + instant early snap into crisp 3 · 2 · 1 · GO
    LaunchedEffect(gameKind, rtdbReadyPath) {
        val startedAtMs = System.currentTimeMillis()
        val maxWaitBeforeFinalSnapMs = 7_500L // Leaves ~2.4s for 3-2-1-GO within the 10s total budget

        while (true) {
            val elapsed = System.currentTimeMillis() - startedAtMs
            val remainingSec = ((10_000L - elapsed + 999L) / 1000L).toInt().coerceIn(1, 10)
            secondsRemaining = remainingSec
            countdownLabel = remainingSec.toString()

            val readyNow = localAssetsReady && (!isMultiplayerGate || normalizedPeers.all { it in readyUids })
            if (readyNow || elapsed >= maxWaitBeforeFinalSnapMs) {
                break
            }
            if (localAssetsReady && isMultiplayerGate) {
                val readyCount = normalizedPeers.count { it in readyUids }
                statusText = "Waiting for players ($readyCount/${normalizedPeers.size})…"
            }
            delay(100L)
        }

        // Crisp 3 · 2 · 1 · GO (~2.4s) final launch countdown
        isFinalSnap = true
        assetProgress = 1f
        val steps = listOf(
            "3" to "Locking arena…",
            "2" to "Syncing turn state…",
            "1" to "Get ready…"
        )
        for ((num, msg) in steps) {
            countdownLabel = num
            secondsRemaining = num.toIntOrNull() ?: 1
            statusText = msg
            runCatching { FeedbackManager.playUiTap() }
            delay(650L)
        }
        countdownLabel = "GO"
        statusText = "Match live!"
        delay(420L)
        if (!didFinish) {
            didFinish = true
            latestOnComplete()
        }
    }

    val readyCount = remember(readyUids, normalizedPeers) {
        normalizedPeers.count { it in readyUids }
    }

    val cardContent: @Composable () -> Unit = {
        Surface(
            shape = RoundedCornerShape(if (compact) 24.dp else 28.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.hairline),
            shadowElevation = if (compact) 6.dp else 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .testTag("game_prep_overlay_${gameKind.name.lowercase()}")
        ) {
            Column(
                modifier = Modifier.morganEngraving(colors, compact = true)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = if (compact) 20.dp else 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp)
            ) {
                // Header eyebrow pill
                Surface(
                    shape = CircleShape,
                    color = colors.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.30f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (gameKind == MorganGameKind.TRUTH_DARE) Icons.Rounded.AutoAwesome else Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isFinalSnap) "LAUNCHING" else "PREPARING ARENA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp
                            ),
                            color = colors.primary
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = gameKind.displayTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = gameKind.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Animated circular countdown badge
                Box(
                    modifier = Modifier.size(if (compact) 86.dp else 108.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = colors.hairline.copy(alpha = 0.5f)
                    val ringColor = if (isFinalSnap) colors.accentGold else colors.primary
                    val sweepFraction = if (isFinalSnap) {
                        when (countdownLabel) {
                            "3" -> 0.34f
                            "2" -> 0.67f
                            "1" -> 0.92f
                            else -> 1f
                        }
                    } else {
                        animatedProgress.coerceAtLeast(0.10f)
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 6.dp.toPx()
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * sweepFraction,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }

                    AnimatedContent(
                        targetState = countdownLabel,
                        transitionSpec = {
                            (fadeIn(tween(150)) + scaleIn(initialScale = 0.72f, animationSpec = tween(180)))
                                .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 1.18f, animationSpec = tween(120)))
                        },
                        label = "countdown_digit"
                    ) { label ->
                        Text(
                            text = label,
                            style = (if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall).copy(
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (label == "GO") colors.accentGold else colors.textPrimary
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceSubtle)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = animatedProgress.coerceIn(0f, 1f))
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(if (isFinalSnap) colors.accentGold else colors.primary)
                        )
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isMultiplayerGate) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceSubtle,
                        border = BorderStroke(1.dp, colors.hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (allPeersReady) colors.accentGold else colors.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (allPeersReady) {
                                    "All players ready ($readyCount/${normalizedPeers.size})"
                                } else {
                                    "$readyCount/${normalizedPeers.size} players ready"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }

    if (compact) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            cardContent()
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.canvas.copy(alpha = 0.94f),
                            colors.canvas.copy(alpha = 0.98f)
                        )
                    )
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            cardContent()
        }
    }
}
