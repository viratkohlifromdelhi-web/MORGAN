package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Lightweight, process-wide network state monitor backed by [ConnectivityManager.NetworkCallback].
 *
 * - Exposes [isOnline] (`NET_CAPABILITY_INTERNET` + `NET_CAPABILITY_VALIDATED`)
 * - Exposes [isSlowOrMetered] (metered cellular or low downstream bandwidth < 500 kbps)
 * - Exposes [isReconnecting] (brief transition state right after regaining connectivity)
 */
object NetworkMonitor {
    private const val TAG = "NetworkMonitor"
    private const val SLOW_DOWNSTREAM_KBPS = 500

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var initialized = false

    @Volatile
    private var connectivityManager: ConnectivityManager? = null

    private var reconnectClearJob: Job? = null

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isSlowOrMetered = MutableStateFlow(false)
    val isSlowOrMetered: StateFlow<Boolean> = _isSlowOrMetered.asStateFlow()

    private val _isReconnecting = MutableStateFlow(false)
    val isReconnecting: StateFlow<Boolean> = _isReconnecting.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshState(triggerReconnectingOnRecovery = true)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            refreshState(triggerReconnectingOnRecovery = true)
        }

        override fun onLost(network: Network) {
            refreshState(triggerReconnectingOnRecovery = false)
        }

        override fun onUnavailable() {
            _isOnline.value = false
            _isReconnecting.value = false
        }
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            Log.w(TAG, "ConnectivityManager unavailable")
            return
        }
        connectivityManager = cm
        initialized = true

        refreshState(triggerReconnectingOnRecovery = false)

        runCatching {
            cm.registerDefaultNetworkCallback(networkCallback)
        }.onFailure { err ->
            Log.w(TAG, "DefaultNetworkCallback failed, falling back to NetworkRequest: ${err.message}")
            runCatching {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(request, networkCallback)
            }.onFailure { fallbackErr ->
                Log.w(TAG, "NetworkCallback registration failed: ${fallbackErr.message}")
            }
        }
    }

    fun refreshState(triggerReconnectingOnRecovery: Boolean = false) {
        val cm = connectivityManager ?: return
        val wasOnline = _isOnline.value
        val activeNetwork = runCatching { cm.activeNetwork }.getOrNull()
        val caps = activeNetwork?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }

        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val hasCaptivePortal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true
        val hasUsableTransport = caps != null && (
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            )
        val nowOnline = hasInternet && (isValidated || (!hasCaptivePortal && hasUsableTransport))

        val isMetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
        val downKbps = caps?.linkDownstreamBandwidthKbps ?: Int.MAX_VALUE
        val isSlow = downKbps in 1 until SLOW_DOWNSTREAM_KBPS

        _isOnline.value = nowOnline
        _isSlowOrMetered.value = nowOnline && (isMetered || isSlow)

        if (!nowOnline) {
            reconnectClearJob?.cancel()
            _isReconnecting.value = false
        } else if (triggerReconnectingOnRecovery && !wasOnline) {
            _isReconnecting.value = true
            reconnectClearJob?.cancel()
            reconnectClearJob = scope.launch {
                delay(2_200L)
                _isReconnecting.value = false
            }
        }
    }
}
