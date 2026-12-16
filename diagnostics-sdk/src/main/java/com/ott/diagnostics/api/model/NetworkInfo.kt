package com.ott.diagnostics.api.model

/**
 * Snapshot of connectivity at [timestampMs].
 */
public data class NetworkInfo(
    val isConnected: Boolean,
    val networkType: NetworkType,
    val isMetered: Boolean,
    val linkDownstreamBandwidthKbps: Int?,
    val timestampMs: Long,
)