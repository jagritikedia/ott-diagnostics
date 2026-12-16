package com.ott.diagnostics.network

import com.ott.diagnostics.api.model.NetworkInfo
import kotlinx.coroutines.flow.StateFlow

/** Boundary for network connectivity state. */
public interface NetworkRepository {
    public suspend fun getNetworkInfo(): NetworkInfo
    public fun observeNetworkState(): StateFlow<NetworkInfo>
}

internal class DefaultNetworkRepository(
    private val monitor: NetworkMonitor,
) : NetworkRepository {
    override suspend fun getNetworkInfo(): NetworkInfo = monitor.getCurrentNetworkInfo()

    override fun observeNetworkState(): StateFlow<NetworkInfo> = monitor.networkState
}