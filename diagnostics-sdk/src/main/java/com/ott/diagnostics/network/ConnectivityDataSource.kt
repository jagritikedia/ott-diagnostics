package com.ott.diagnostics.network

import android.net.Network
import android.net.NetworkCapabilities
import android.net.ConnectivityManager

/** Testable wrapper over [ConnectivityManager] callbacks. */
internal interface ConnectivityDataSource {
    val activeNetworkCapabilities: NetworkCapabilities?

    fun registerDefaultNetworkCallback(callback: ConnectivityManager.NetworkCallback)

    fun unregisterNetworkCallback(callback: ConnectivityManager.NetworkCallback)
}

internal class AndroidConnectivityDataSource(
    private val connectivityManager: ConnectivityManager,
) : ConnectivityDataSource {
    override val activeNetworkCapabilities: NetworkCapabilities?
        get() {
            val network: Network? = connectivityManager.activeNetwork
            return network?.let { connectivityManager.getNetworkCapabilities(it) }
        }

    override fun registerDefaultNetworkCallback(callback: ConnectivityManager.NetworkCallback) {
        connectivityManager.registerDefaultNetworkCallback(callback)
    }

    override fun unregisterNetworkCallback(callback: ConnectivityManager.NetworkCallback) {
        connectivityManager.unregisterNetworkCallback(callback)
    }
}