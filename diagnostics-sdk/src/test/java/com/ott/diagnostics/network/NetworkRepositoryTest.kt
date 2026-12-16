package com.ott.diagnostics.network

import com.ott.diagnostics.api.model.NetworkType
import com.ott.diagnostics.core.DefaultSdkLogger
import com.ott.diagnostics.testing.FakeClock
import com.ott.diagnostics.testing.FakeConnectivityDataSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkRepositoryTest {

    @Test
    fun `given monitor when getNetworkInfo then returns current snapshot`() = runTest {
        val connectivity = FakeConnectivityDataSource()
        connectivity.activeNetworkCapabilities = null
        val monitor = NetworkMonitor(connectivity, FakeClock(5L), DefaultSdkLogger { false })
        val repo = DefaultNetworkRepository(monitor)

        val info = repo.getNetworkInfo()

        assertEquals(NetworkType.NONE, info.networkType)
        assertEquals(5L, info.timestampMs)
    }

    @Test
    fun `given monitor when observeNetworkState then exposes state flow`() {
        val monitor = NetworkMonitor(
            FakeConnectivityDataSource(),
            FakeClock(),
            DefaultSdkLogger { false },
        )
        val repo = DefaultNetworkRepository(monitor)

        assertEquals(monitor.networkState, repo.observeNetworkState())
    }
}