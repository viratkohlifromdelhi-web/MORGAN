package com.example.strikepitch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.Keep
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.FeedbackManager
import com.example.data.feedback.FeedbackEventKind
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val STRIKE_PITCH_HOST = "strikepitch.morgan.local"
private const val STRIKE_PITCH_BASE_URL = "https://$STRIKE_PITCH_HOST/index.html"

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun mimeTypeForAssetPath(path: String): String = when {
    path.endsWith(".html", ignoreCase = true) -> "text/html"
    path.endsWith(".js", ignoreCase = true) || path.endsWith(".mjs", ignoreCase = true) -> "application/javascript"
    path.endsWith(".css", ignoreCase = true) -> "text/css"
    path.endsWith(".svg", ignoreCase = true) -> "image/svg+xml"
    path.endsWith(".json", ignoreCase = true) || path.endsWith(".webmanifest", ignoreCase = true) -> "application/manifest+json"
    path.endsWith(".png", ignoreCase = true) -> "image/png"
    path.endsWith(".woff2", ignoreCase = true) -> "font/woff2"
    else -> "application/octet-stream"
}

@Keep
private class StrikePitchAndroidBridge(
    private val mainHandler: Handler,
    private val ioScope: CoroutineScope,
    private val roomCodeProvider: () -> String,
    private val roleProvider: () -> StrikePitchOnlineRole,
    private val repositoryProvider: () -> StrikePitchRepository?,
    private val onExit: () -> Unit
) {
    @JavascriptInterface
    fun onGameEvent(name: String?, power: Double) {
        val kind = when (name) {
            "hit" -> FeedbackEventKind.GAME_BOARD_LAND
            "post" -> FeedbackEventKind.GAME_CAPTURE
            "powerup", "goal" -> FeedbackEventKind.GAME_SPECIAL_LAND
            "fulltime" -> FeedbackEventKind.GAME_MATCH_WIN
            "whistle" -> FeedbackEventKind.GAME_TURN_LOCAL
            "ui" -> FeedbackEventKind.UI_CONTACT
            "wall" -> if (power >= 0.45) FeedbackEventKind.UI_CONTACT else null
            else -> null
        } ?: return
        mainHandler.post {
            FeedbackManager.dispatchHapticOnly(kind)
        }
    }

    @JavascriptInterface
    fun exitGame() {
        mainHandler.post(onExit)
    }

    @JavascriptInterface
    fun onScreenChanged(@Suppress("UNUSED_PARAMETER") screen: String?) {
        // Hook available for future telemetry without allocating per frame.
    }

    @JavascriptInterface
    fun sendHostState(json: String?) {
        val repo = repositoryProvider() ?: return
        val code = roomCodeProvider()
        if (roleProvider() != StrikePitchOnlineRole.HOST || code.isBlank() || json.isNullOrBlank()) return
        repo.pushHostState(code, json)
    }

    @JavascriptInterface
    fun sendGuestInput(x: Double, y: Double, active: Boolean, seq: Int) {
        val repo = repositoryProvider() ?: return
        val code = roomCodeProvider()
        if (roleProvider() != StrikePitchOnlineRole.GUEST || code.isBlank()) return
        repo.pushGuestInput(code, x, y, active, seq)
    }

    @JavascriptInterface
    fun requestRematch() {
        val repo = repositoryProvider() ?: return
        val code = roomCodeProvider()
        if (roleProvider() != StrikePitchOnlineRole.GUEST || code.isBlank()) return
        ioScope.launch {
            repo.requestRematch(code)
        }
    }
}

/**
 * Full-screen hardware-accelerated WebView host for **Strike Pitch**, served strictly from
 * bundled local Android assets (`assets/strike_pitch/`) with optional 2-phone RTDB sync.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StrikePitchGameScreen(
    launchConfig: StrikePitchLaunchConfig,
    onExit: () -> Unit,
    repository: StrikePitchRepository? = null,
    isRealtimeConnected: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnExit by rememberUpdatedState(onExit)
    val latestRoomCode by rememberUpdatedState(launchConfig.roomCode)
    val latestRole by rememberUpdatedState(launchConfig.onlineRole)
    val latestRepo by rememberUpdatedState(repository)
    val colors = MorganTheme.colors

    var pageLoaded by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val bridgeScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

    val statusTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp().value }.toInt()
    val navBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp().value }.toInt()

    val launchUrl = remember(launchConfig) {
        val mutedFlag = if (FeedbackManager.soundEnabled.value) "0" else "1"
        val powerFlag = if (launchConfig.powerUpsEnabled) "1" else "0"
        val autoFlag = if (launchConfig.autoStart) "1" else "0"
        buildString {
            append(STRIKE_PITCH_BASE_URL)
            append("?mode=").append(launchConfig.mode.wire)
            append("&difficulty=").append(launchConfig.difficulty.wire)
            append("&theme=").append(launchConfig.stadium.wire)
            append("&p1Club=").append(launchConfig.p1Club.code)
            append("&p2Club=").append(launchConfig.p2Club.code)
            append("&powerups=").append(powerFlag)
            append("&autostart=").append(autoFlag)
            append("&muted=").append(mutedFlag)
            if (launchConfig.onlineRole != StrikePitchOnlineRole.NONE) {
                append("&online=").append(launchConfig.onlineRole.wire)
            }
        }
    }

    // Keep system status/navigation icons light while Strike Pitch's dark floodlit pitch is open.
    val outerIsDark = colors.isDark
    if (!view.isInEditMode) {
        DisposableEffect(outerIsDark, view) {
            val window = view.context.findActivity()?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = false
            onDispose {
                val restoreLight = !outerIsDark
                controller?.isAppearanceLightStatusBars = restoreLight
                controller?.isAppearanceLightNavigationBars = restoreLight
            }
        }
    }

    BackHandler(enabled = true) {
        val wv = webViewRef
        if (wv == null) {
            latestOnExit()
        } else {
            wv.evaluateJavascript("window.__STRIKE_PITCH_BACK__ ? window.__STRIKE_PITCH_BACK__() : false") { result ->
                if (result == "false" || result == "null" || result.isNullOrBlank()) {
                    latestOnExit()
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    wv.evaluateJavascript("window.__STRIKE_PITCH_PAUSE__ && window.__STRIKE_PITCH_PAUSE__()", null)
                    wv.onPause()
                }
                Lifecycle.Event.ON_RESUME -> wv.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            bridgeScope.cancel()
            webViewRef?.let { wv ->
                wv.removeJavascriptInterface("MorganBridge")
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
            webViewRef = null
        }
    }

    LaunchedEffect(webViewRef, pageLoaded, launchConfig.roomCode, launchConfig.onlineRole, repository) {
        val wv = webViewRef ?: return@LaunchedEffect
        val repo = repository ?: return@LaunchedEffect
        val code = launchConfig.roomCode
        if (!pageLoaded || code.isBlank()) return@LaunchedEffect
        when (launchConfig.onlineRole) {
            StrikePitchOnlineRole.GUEST -> {
                repo.observeHostState(code).collect { json ->
                    wv.evaluateJavascript(
                        "window.__STRIKE_PITCH_NET__&&window.__STRIKE_PITCH_NET__.onHostState(${JSONObject.quote(json)})",
                        null
                    )
                }
            }
            StrikePitchOnlineRole.HOST -> {
                launch {
                    repo.observeGuestInput(code).collect { input ->
                        wv.evaluateJavascript(
                            "window.__STRIKE_PITCH_NET__&&window.__STRIKE_PITCH_NET__.onGuestInput(${input.x},${input.y},${input.active},${input.seq})",
                            null
                        )
                    }
                }
                launch {
                    repo.observeRematchNonce(code)
                        .distinctUntilChanged()
                        .drop(1)
                        .collect { nonce ->
                            if (nonce > 0L) {
                                wv.evaluateJavascript(
                                    "window.__STRIKE_PITCH_NET__&&window.__STRIKE_PITCH_NET__.onRematch()",
                                    null
                                )
                            }
                        }
                }
            }
            StrikePitchOnlineRole.NONE -> Unit
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF04130C))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val mainHandler = Handler(Looper.getMainLooper())
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(AndroidColor.parseColor("#04130C"))
                    overScrollMode = View.OVER_SCROLL_NEVER
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    isHapticFeedbackEnabled = false

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        setSupportZoom(false)
                        builtInZoomControls = false
                        displayZoomControls = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                        allowFileAccess = false
                        allowContentAccess = false
                    }

                    addJavascriptInterface(
                        StrikePitchAndroidBridge(
                            mainHandler = mainHandler,
                            ioScope = bridgeScope,
                            roomCodeProvider = { latestRoomCode },
                            roleProvider = { latestRole },
                            repositoryProvider = { latestRepo },
                            onExit = { latestOnExit() }
                        ),
                        "MorganBridge"
                    )

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val uri = request?.url ?: return null
                            if (!uri.host.equals(STRIKE_PITCH_HOST, ignoreCase = true)) {
                                return null
                            }
                            val rawPath = uri.path.orEmpty().trimStart('/').ifBlank { "index.html" }
                            if (rawPath.contains("..")) return null
                            val assetPath = "strike_pitch/$rawPath"
                            return try {
                                val stream = ctx.assets.open(assetPath)
                                val mime = mimeTypeForAssetPath(assetPath)
                                val charset = if (mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json") || mime.contains("svg")) {
                                    "UTF-8"
                                } else {
                                    null
                                }
                                WebResourceResponse(
                                    mime,
                                    charset,
                                    200,
                                    "OK",
                                    mapOf("Access-Control-Allow-Origin" to "*"),
                                    stream
                                )
                            } catch (_: Throwable) {
                                null
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            view?.evaluateJavascript(
                                "document.documentElement.style.setProperty('--morgan-sat','${statusTopDp}px');" +
                                    "document.documentElement.style.setProperty('--morgan-sab','${navBottomDp}px');",
                                null
                            )
                            pageLoaded = true
                        }
                    }

                    webViewRef = this
                    loadUrl(launchUrl)
                }
            }
        )

        if (launchConfig.onlineRole != StrikePitchOnlineRole.NONE && !isRealtimeConnected) {
            Surface(
                shape = CircleShape,
                color = Color(0xCC0D1B14),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF57ED9E),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Reconnecting…",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFF1FFF8)
                    )
                }
            }
        }

        if (!pageLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF04130C))
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF57ED9E),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Loading Strike Pitch…",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFF1FFF8)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color(0x33FFFFFF),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(14.dp)
                ) {
                    IconButton(onClick = { latestOnExit() }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Back to Morgan",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
