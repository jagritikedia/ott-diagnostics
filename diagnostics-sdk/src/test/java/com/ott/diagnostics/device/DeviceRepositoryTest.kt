package com.ott.diagnostics.device

import com.ott.diagnostics.api.model.DeviceInfo
import com.ott.diagnostics.testing.TestDispatcherProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceRepositoryTest {

    private val sample = DeviceInfo(
        deviceId = "d1",
        manufacturer = "A",
        model = "B",
        osVersion = "13",
        sdkInt = 33,
        appVersion = "1",
        appPackageName = "com.x",
    )

    @Test
    fun `given first call when getDeviceInfo then collector runs once`() = runTest {
        val collector = CountingCollector(sample)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = DefaultDeviceRepository(collector, TestDispatcherProvider(dispatcher))

        val result = repo.getDeviceInfo()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(sample, result)
        assertEquals(1, collector.calls)
    }

    @Test
    fun `given cached value when getDeviceInfo twice then collector once`() = runTest {
        val collector = CountingCollector(sample)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = DefaultDeviceRepository(collector, TestDispatcherProvider(dispatcher))

        repo.getDeviceInfo()
        dispatcher.scheduler.advanceUntilIdle()
        repo.getDeviceInfo()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, collector.calls)
    }

    @Test
    fun `given concurrent calls when getDeviceInfo then single collection`() = runTest {
        val collector = CountingCollector(sample)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = DefaultDeviceRepository(collector, TestDispatcherProvider(dispatcher))

        val jobs = List(8) {
            async { repo.getDeviceInfo() }
        }
        jobs.forEach { assertEquals(sample, it.await()) }
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, collector.calls)
    }

    private class CountingCollector(
        private val info: DeviceInfo,
    ) : DeviceInfoCollector(
        object : AppPackageSource {
            override val packageName: String = info.appPackageName
            override fun resolveVersionName(): String = info.appVersion
        },
        object : DeviceIdProvider {
            override fun getOrCreateDeviceId(): String = info.deviceId
        },
    ) {
        var calls = 0

        override fun collect(): DeviceInfo {
            calls++
            return info
        }
    }
}