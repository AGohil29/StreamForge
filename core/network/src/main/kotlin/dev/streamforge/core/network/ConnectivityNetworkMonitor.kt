package dev.streamforge.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import dev.streamforge.core.domain.repository.NetworkMonitor
import dev.streamforge.core.model.NetworkStatus
import dev.streamforge.core.model.NetworkTransport
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Process-wide connectivity state from the default network callback (no polling). */
@Singleton
class ConnectivityNetworkMonitor @Inject constructor(context: Context) : NetworkMonitor {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val _status = MutableStateFlow(currentStatus())
    override val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    init {
        cm.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    _status.value = caps.toStatus()
                }

                override fun onLost(network: Network) {
                    _status.value = NetworkStatus(false, NetworkTransport.NONE, isMetered = false)
                }
            },
        )
        // Keep a request alive so we also learn about validated capability changes.
        cm.requestNetwork(NetworkRequest.Builder().build(), object : ConnectivityManager.NetworkCallback() {})
    }

    private fun currentStatus(): NetworkStatus {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return NetworkStatus(false, NetworkTransport.NONE, false)
        return caps.toStatus()
    }

    private fun NetworkCapabilities.toStatus(): NetworkStatus = NetworkStatus(
        isOnline = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        transport = when {
            hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            else -> NetworkTransport.OTHER
        },
        isMetered = !hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
    )
}
