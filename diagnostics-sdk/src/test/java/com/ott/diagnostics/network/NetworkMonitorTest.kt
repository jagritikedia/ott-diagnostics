package com.ott.diagnostics.network

import app.cash.turbine.test
import com.ott.diagnostics.api.model.NetworkType
import com.ott.diagnostics.core.DefaultSdkLogger
import com.ott.diagnostics.testing.FakeClock
import com.ott.diagnostics.testing.FakeConnectivityDataSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NetworkMonitorTest {

    private val clock = FakeClock(10L)
    private val logger = DefaultSdkLogger { false }

    @Test
    fun `given active network null when getCurrent then offline`() {
        val connectivity = FakeConnectivityDataSource()
        connectivity.activeNetworkCapabilities = null
        val monitor = NetworkMonitor(connectivity, clock, logger)

        val info = monitor.getCurrentNetworkInfo()

        assertEquals(NetworkType.NONE, info.networkType)
        assertFalse(info.isConnected)
    }

    @Test
    fun `given wifi snapshot when published then state updates`() {
        val monitor = NetworkMonitor(FakeConnectivityDataSource(), clock, logger)
        monitor.start()
        monitor.publishSnapshot(
            NetworkCapabilitySnapshot(
                hasWifi = true,
                hasCellular = false,
                hasEthernet = false,
                hasInternet = true,
                notMetered = true,
                linkDownstreamBandwidthKbps = 1,
            ),
        )

        assertEquals(NetworkType.WIFI, monitor.networkState.value.networkType)
    }

    @Test
    fun `given duplicate emissions when same capabilities then suppresses consecutive duplicate`() {
        val monitor = NetworkMonitor(FakeConnectivityDataSource(), clock, logger)
        monitor.start()
        val snapshot = NetworkCapabilitySnapshot(
            hasWifi = true,
            hasCellular = false,
            hasEthernet = false,
            hasInternet = true,
            notMetered = true,
            linkDownstreamBandwidthKbps = 100,
        )

        monitor.publishSnapshot(null)
        monitor.publishSnapshot(null)
        assertEquals(NetworkType.NONE, monitor.networkState.value.networkType)

        monitor.publishSnapshot(snapshot)
        monitor.publishSnapshot(snapshot)
        assertEquals(NetworkType.WIFI, monitor.networkState.value.networkType)
    }

    @Test
    fun `given started when stop twice then unregisters once safely`() {
        val connectivity = FakeConnectivityDataSource()
        connectivity.unregisterThrows = true
        val monitor = NetworkMonitor(connectivity, clock, logger)
        monitor.start()
        monitor.stop()
        monitor.stop()

        assertEquals(1, connectivity.registrationCount())
    }

    @Test
    fun `given loss of network when published offline snapshot then state emitted`() = runTest {
        val monitor = NetworkMonitor(FakeConnectivityDataSource(), clock, logger)
        monitor.start()
        monitor.publishSnapshot(
            NetworkCapabilitySnapshot(
                hasWifi = true,
                hasCellular = false,
                hasEthernet = false,
                hasInternet = true,
                notMetered = true,
                linkDownstreamBandwidthKbps = 50,
            ),
        )

        monitor.networkState.test {
            assertEquals(NetworkType.WIFI, awaitItem().networkType)
            monitor.publishSnapshot(null)
            assertEquals(NetworkType.NONE, awaitItem().networkType)
            cancelAndIgnoreRemainingEvents()
        }
    }
}