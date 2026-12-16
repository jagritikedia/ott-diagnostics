package com.ott.diagnostics.api.model

/**
 * Stable device and app context attached to diagnostic events.
 *
 * @param deviceId Anonymous persisted UUID (not a hardware identifier).
 */
public data class DeviceInfo(
    val deviceId: String,
    val manufacturer: String,
    val model: String,
    val osVersion: String,
    val sdkInt: Int,
    val appVersion: String,
    val appPackageName: String,
)