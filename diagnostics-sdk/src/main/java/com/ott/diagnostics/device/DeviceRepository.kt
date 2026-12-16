package com.ott.diagnostics.device

import com.ott.diagnostics.api.model.DeviceInfo
import com.ott.diagnostics.core.DispatcherProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Read-only access to cached [DeviceInfo]. */
public interface DeviceRepository {
    public suspend fun getDeviceInfo(): DeviceInfo
}

internal class DefaultDeviceRepository(
    private val collector: DeviceInfoCollector,
    private val dispatchers: DispatcherProvider,
) : DeviceRepository {
    private val mutex = Mutex()
    private var cached: DeviceInfo? = null

    override suspend fun getDeviceInfo(): DeviceInfo {
        cached?.let { return it }
        return mutex.withLock {
            cached ?: withContext(dispatchers.io) {
                collector.collect().also { cached = it }
            }
        }
    }
}