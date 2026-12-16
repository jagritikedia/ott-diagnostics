package com.ott.diagnostics.core

import com.ott.diagnostics.testing.CountingNetworkMonitor
import com.ott.diagnostics.testing.FakeClock
import com.ott.diagnostics.testing.FakeConnectivityDataSource
import com.ott.diagnostics.testing.RecordingDeviceRepository
import com.ott.diagnostics.testing.RecordingNetworkRepository
import com.ott.diagnostics.api.model.DeviceInfo
import com.ott.diagnostics.api.model.NetworkInfo
import com.ott.diagnostics.api.model.NetworkType
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test

class InternalServiceLocatorTest {

    @After
    fun tearDown() {
        InternalServiceLocator.resetForTesting()
    }

    @Test
    fun `given createForTests when called twice after reset then new instance`() {
        val device = RecordingDeviceRepository(sampleDevice())
        val network = RecordingNetworkRepository(sampleNetwork())
        val monitor = CountingNetworkMonitor(
            FakeConnectivityDataSource(),
            FakeClock(),
            DefaultSdkLogger { false },
        )

        val first = InternalServiceLocator.createForTests(
            deviceRepository = device,
            networkRepository = network,
            networkMonitor = monitor,
        )
        InternalServiceLocator.resetForTesting()
        val second = InternalServiceLocator.createForTests(
            deviceRepository = device,
            networkRepository = network,
            networkMonitor = monitor,
        )

        assertSame(device, first.deviceRepository)
        assertSame(network, second.networkRepository)
    }

    private fun sampleDevice() = DeviceInfo(
        deviceId = "d",
        manufacturer = "m",
        model = "m",
        osVersion = "1",
        sdkInt = 24,
        appVersion = "1",
        appPackageName = "com.x",
    )

    private fun sampleNetwork() = NetworkInfo(
        isConnected = false,
        networkType = NetworkType.NONE,
        isMetered = false,
        linkDownstreamBandwidthKbps = null,
        timestampMs = 0L,
    )
}