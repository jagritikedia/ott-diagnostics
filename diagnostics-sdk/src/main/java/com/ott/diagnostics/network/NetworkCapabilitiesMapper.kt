package com.ott.diagnostics.network

import android.net.NetworkCapabilities
import com.ott.diagnostics.api.model.NetworkInfo
import com.ott.diagnostics.api.model.NetworkType

internal data class NetworkCapabilitySnapshot(
    val hasWifi: Boolean,
    val hasCellular: Boolean,
    val hasEthernet: Boolean,
    val hasInternet: Boolean,
    val notMetered: Boolean,
    val linkDownstreamBandwidthKbps: Int,
)

/** Maps Android connectivity capabilities to [NetworkInfo]. */
internal object NetworkCapabilitiesMapper {
    fun fromAndroid(capabilities: NetworkCapabilities?, timestampMs: Long): NetworkInfo {
        if (capabilities == null) {
            return offline(timestampMs)
        }
        return map(
            NetworkCapabilitySnapshot(
                hasWifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
                hasCellular = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
                hasEthernet = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
                hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                notMetered = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                linkDownstreamBandwidthKbps = capabilities.linkDownstreamBandwidthKbps,
            ),
            timestampMs,
        )
    }

    fun map(snapshot: NetworkCapabilitySnapshot?, timestampMs: Long): NetworkInfo {
        if (snapshot == null) {
            return offline(timestampMs)
        }
        val type = when {
            snapshot.hasWifi -> NetworkType.WIFI
            snapshot.hasCellular -> NetworkType.CELLULAR
            snapshot.hasEthernet -> NetworkType.ETHERNET
            else -> NetworkType.UNKNOWN
        }
        val isConnected = type != NetworkType.UNKNOWN || snapshot.hasInternet
        val isMetered = !snapshot.notMetered
        val bandwidth = snapshot.linkDownstreamBandwidthKbps.takeIf { it > 0 }
        return NetworkInfo(
            isConnected = isConnected,
            networkType = type,
            isMetered = isMetered,
            linkDownstreamBandwidthKbps = bandwidth,
            timestampMs = timestampMs,
        )
    }

    fun offline(timestampMs: Long): NetworkInfo = NetworkInfo(
        isConnected = false,
        networkType = NetworkType.NONE,
        isMetered = false,
        linkDownstreamBandwidthKbps = null,
        timestampMs = timestampMs,
    )
}