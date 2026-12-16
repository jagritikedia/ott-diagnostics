package com.ott.diagnostics.testing

import com.ott.diagnostics.api.model.DeviceInfo
import com.ott.diagnostics.device.DeviceRepository

class RecordingDeviceRepository(
    private val info: DeviceInfo,
) : DeviceRepository {
    var getCalls: Int = 0
        private set

    override suspend fun getDeviceInfo(): DeviceInfo {
        getCalls++
        return info
    }
}