package com.ott.diagnostics.device

import android.os.Build
import com.ott.diagnostics.api.model.DeviceInfo

/**
 * Collects device and app metadata from framework APIs with safe fallbacks.
 */
internal open class DeviceInfoCollector(
    private val packageSource: AppPackageSource,
    private val deviceIdProvider: DeviceIdProvider,
) {
    open fun collect(): DeviceInfo {
        val packageName = packageSource.packageName.ifBlank { UNKNOWN }
        return DeviceInfo(
            deviceId = deviceIdProvider.getOrCreateDeviceId(),
            manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { UNKNOWN },
            model = Build.MODEL.orEmpty().ifBlank { UNKNOWN },
            osVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { UNKNOWN },
            sdkInt = Build.VERSION.SDK_INT,
            appVersion = packageSource.resolveVersionName(),
            appPackageName = packageName,
        )
    }

    private companion object {
        const val UNKNOWN = "unknown"
    }
}