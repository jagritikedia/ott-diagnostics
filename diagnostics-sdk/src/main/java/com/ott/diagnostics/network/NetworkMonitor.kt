package com.ott.diagnostics.network

import androidx.annotation.VisibleForTesting
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.ott.diagnostics.api.model.NetworkInfo
import com.ott.diagnostics.core.Clock
import com.ott.diagnostics.core.SdkLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Observes default network capabilities via [ConnectivityManager].
 */
internal open class NetworkMonitor(
    private val connectivity: ConnectivityDataSource,
    private val clock: Clock,
    private val logger: SdkLogger,
) {
    private val _networkState = MutableStateFlow(readCurrentNetwork())
    private val started = AtomicBoolean(false)
    private var callback: ConnectivityManager.NetworkCallback? = null

    val networkState: StateFlow<NetworkInfo> = _networkState.asStateFlow()

    open fun start() {
        if (!started.compareAndSet(false, true)) {
            return
        }
        emitIfChanged(readCurrentNetwork())
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                emitIfChanged(NetworkCapabilitiesMapper.fromAndroid(capabilities, clock.nowMs()))
            }

            override fun onLost(network: Network) {
                emitIfChanged(NetworkCapabilitiesMapper.offline(clock.nowMs()))
            }
        }
        callback = cb
        try {
            connectivity.registerDefaultNetworkCallback(cb)
        } catch (e: RuntimeException) {
            logger.w(TAG, "Failed to register network callback", e)
        }
    }

    open fun stop() {
        if (!started.compareAndSet(true, false)) {
            return
        }
        val cb = callback
        callback = null
        if (cb != null) {
            try {
                connectivity.unregisterNetworkCallback(cb)
            } catch (_: IllegalArgumentException) {
                // Already unregistered
            } catch (e: RuntimeException) {
                logger.w(TAG, "Failed to unregister network callback", e)
            }
        }
    }

    fun getCurrentNetworkInfo(): NetworkInfo = readCurrentNetwork()

    @VisibleForTesting
    internal fun publishSnapshot(snapshot: NetworkCapabilitySnapshot?) {
        emitIfChanged(NetworkCapabilitiesMapper.map(snapshot, clock.nowMs()))
    }

    private fun readCurrentNetwork(): NetworkInfo {
        val caps = connectivity.activeNetworkCapabilities
        return NetworkCapabilitiesMapper.fromAndroid(caps, clock.nowMs())
    }

    private fun emitIfChanged(info: NetworkInfo) {
        if (_networkState.value != info) {
            _networkState.value = info
        }
    }

    private companion object {
        const val TAG = "NetworkMonitor"
    }
}