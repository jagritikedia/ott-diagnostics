package com.ott.diagnostics.testing

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.ott.diagnostics.network.ConnectivityDataSource

internal class FakeConnectivityDataSource : ConnectivityDataSource {
    override var activeNetworkCapabilities: NetworkCapabilities? = null
    var registeredCallback: ConnectivityManager.NetworkCallback? = null
    var unregisterThrows: Boolean = false
    private var registeredCount = 0
    private var unregisteredCount = 0

    override fun registerDefaultNetworkCallback(callback: ConnectivityManager.NetworkCallback) {
        registeredCallback = callback
        registeredCount++
    }

    override fun unregisterNetworkCallback(callback: ConnectivityManager.NetworkCallback) {
        if (unregisterThrows) {
            throw IllegalArgumentException("already unregistered")
        }
        unregisteredCount++
        registeredCallback = null
    }

    fun registrationCount(): Int = registeredCount

    fun unregistrationCount(): Int = unregisteredCount
}