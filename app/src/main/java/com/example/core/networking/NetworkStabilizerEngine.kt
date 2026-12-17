package com.example.core.networking

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import com.example.core.model.NetworkClassification
import com.example.core.model.NetworkSnapshot
import com.example.core.model.NetworkTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs
import kotlin.math.roundToInt

class NetworkStabilizerEngine(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val wifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _snapshot = MutableStateFlow(NetworkSnapshot())
    val snapshot: StateFlow<NetworkSnapshot> = _snapshot.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch { refreshNetworkProperties() }
        }

        override fun onLost(network: Network) {
            scope.launch { refreshNetworkProperties() }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            // Post asynchronously outside callback to avoid synchronous query race conditions
            scope.launch { updateFromCapabilities(networkCapabilities) }
        }
    }

    fun startObserving() {
        scope.launch { refreshNetworkProperties() }
        try {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        } catch (_: Exception) {
            // Safely handle devices or test environments restricting callbacks
        }
    }

    fun stopObserving() {
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
    }

    fun refreshNetworkProperties() {
        val active = connectivityManager?.activeNetwork
        val caps = active?.let { connectivityManager.getNetworkCapabilities(it) }
        if (caps == null) {
            _snapshot.update {
                it.copy(
                    isConnected = false,
                    isValidated = false,
                    transport = NetworkTransport.OFFLINE,
                    recommendation = "No active internet transport detected."
                )
            }
            return
        }
        updateFromCapabilities(caps)
    }

    @Suppress("DEPRECATION")
    private fun updateFromCapabilities(caps: NetworkCapabilities) {
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            else -> NetworkTransport.OTHER
        }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

        var rssi: Int? = null
        var linkSpeed: Int? = null
        if (transport == NetworkTransport.WIFI) {
            try {
                val info = wifiManager?.connectionInfo
                if (info != null && info.rssi in -120..-1) {
                    rssi = info.rssi
                    linkSpeed = info.linkSpeed.takeIf { it > 0 }
                }
            } catch (_: Exception) {
            }
        }

        _snapshot.update {
            it.copy(
                isConnected = true,
                isValidated = validated,
                transport = transport,
                isMetered = metered,
                linkDownstreamKbps = caps.linkDownstreamBandwidthKbps,
                linkUpstreamKbps = caps.linkUpstreamBandwidthKbps,
                wifiRssiDbm = rssi,
                wifiLinkSpeedMbps = linkSpeed
            )
        }
    }

    suspend fun runDiagnosticProbe(
        host: String = "1.1.1.1",
        port: Int = 443,
        samples: Int = 6
    ): NetworkSnapshot = withContext(Dispatchers.IO) {
        refreshNetworkProperties()
        _snapshot.update { it.copy(isProbing = true, endpointHost = "$host:$port") }

        val rtts = mutableListOf<Float>()
        var failures = 0

        repeat(samples) { index ->
            val startNs = System.nanoTime()
            val ok = try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 1500)
                    true
                }
            } catch (_: Exception) {
                false
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f
            if (ok) {
                rtts.add(elapsedMs)
            } else {
                failures++
            }
            if (index < samples - 1) delay(120L)
        }

        val lossPct = (failures.toFloat() / samples.toFloat()) * 100f
        val avgRtt = if (rtts.isNotEmpty()) rtts.average().toFloat() else null
        val jitter = if (rtts.size >= 2) {
            rtts.zipWithNext { a, b -> abs(b - a) }.average().toFloat()
        } else if (rtts.size == 1) 0f else null

        val score = if (avgRtt != null && jitter != null) {
            computeQualityScore(avgRtt, jitter, lossPct)
        } else 0

        val classification = classifyScore(score, avgRtt != null)
        val rec = buildRecommendation(classification, _snapshot.value.transport, avgRtt, jitter, lossPct)

        val updated = _snapshot.value.copy(
            endpointHost = "$host:$port",
            rttMs = avgRtt,
            jitterMs = jitter,
            packetLossPct = lossPct,
            qualityScore = score,
            classification = classification,
            isProbing = false,
            recommendation = rec
        )
        _snapshot.value = updated
        updated
    }

    companion object {
        /**
         * Q = 100 - (0.4*L + 0.3*J + 0.3*P), where each penalty is normalized & capped at 100.
         * Reflects connectivity to SnapShift's diagnostic endpoint, not necessarily game servers.
         */
        fun computeQualityScore(rttMs: Float, jitterMs: Float, packetLossPct: Float): Int {
            val latencyPenalty = ((rttMs - 20f).coerceAtLeast(0f) / 1.8f).coerceIn(0f, 100f)
            val jitterPenalty = (jitterMs * 2.5f).coerceIn(0f, 100f)
            val lossPenalty = (packetLossPct * 4f).coerceIn(0f, 100f)
            val q = 100f - (0.4f * latencyPenalty + 0.3f * jitterPenalty + 0.3f * lossPenalty)
            return q.roundToInt().coerceIn(0, 100)
        }

        fun classifyScore(score: Int, hasSamples: Boolean): NetworkClassification {
            if (!hasSamples) return NetworkClassification.POOR
            return when {
                score >= 90 -> NetworkClassification.EXCELLENT
                score >= 75 -> NetworkClassification.GOOD
                score >= 50 -> NetworkClassification.UNSTABLE
                else -> NetworkClassification.POOR
            }
        }

        private fun buildRecommendation(
            classification: NetworkClassification,
            transport: NetworkTransport,
            rttMs: Float?,
            jitterMs: Float?,
            lossPct: Float
        ): String {
            return when (classification) {
                NetworkClassification.EXCELLENT ->
                    "Diagnostic endpoint link is steady (${rttMs?.roundToInt()}ms RTT, ${jitterMs?.roundToInt()}ms jitter). Ready for competitive matches."
                NetworkClassification.GOOD ->
                    "Stable link quality (${rttMs?.roundToInt()}ms RTT). Avoid heavy background downloads during ranked play."
                NetworkClassification.UNSTABLE ->
                    if (transport == NetworkTransport.WIFI) {
                        "Detected ${jitterMs?.roundToInt() ?: 0}ms jitter / ${lossPct.roundToInt()}% loss to test endpoint. Prefer 5 GHz Wi-Fi closer to router."
                    } else {
                        "Cellular jitter detected (${jitterMs?.roundToInt() ?: 0}ms). Stay stationary to reduce tower handoffs."
                    }
                NetworkClassification.POOR ->
                    "Diagnostic probe failed or experienced high packet loss (${lossPct.roundToInt()}%). Check connectivity before launching online matches."
                NetworkClassification.UNMEASURED ->
                    "Run diagnostic probe to inspect RTT, jitter, and packet loss."
            }
        }
    }
}
