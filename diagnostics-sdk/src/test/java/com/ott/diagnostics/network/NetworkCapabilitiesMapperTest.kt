package com.ott.diagnostics.network

import com.ott.diagnostics.api.model.NetworkType
import com.ott.diagnostics.testing.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkCapabilitiesMapperTest {

    private val clock = FakeClock(1000L)

    @Test
    fun `given null snapshot when map then offline`() {
        val info = NetworkCapabilitiesMapper.map(null, clock.nowMs())

        assertFalse(info.isConnected)
        assertEquals(NetworkType.NONE, info.networkType)
        assertEquals(1000L, info.timestampMs)
    }

    @Test
    fun `given wifi unmetered when map then wifi and not metered`() {
        val info = NetworkCapabilitiesMapper.map(
            NetworkCapabilitySnapshot(
                hasWifi = true,
                hasCellular = false,
                hasEthernet = false,
                hasInternet = true,
                notMetered = true,
                linkDownstreamBandwidthKbps = 50_000,
            ),
            clock.nowMs(),
        )

        assertEquals(NetworkType.WIFI, info.networkType)
        assertFalse(info.isMetered)
        assertEquals(50_000, info.linkDownstreamBandwidthKbps)
    }

    @Test
    fun `given cellular when map then metered by default`() {
        val info = NetworkCapabilitiesMapper.map(
            NetworkCapabilitySnapshot(
                hasWifi = false,
                hasCellular = true,
                hasEthernet = false,
                hasInternet = true,
                notMetered = false,
                linkDownstreamBandwidthKbps = 10_000,
            ),
            clock.nowMs(),
        )

        assertEquals(NetworkType.CELLULAR, info.networkType)
        assertTrue(info.isMetered)
    }

    @Test
    fun `given ethernet when map then ethernet type`() {
        val info = NetworkCapabilitiesMapper.map(
            NetworkCapabilitySnapshot(
                hasWifi = false,
                hasCellular = false,
                hasEthernet = true,
                hasInternet = true,
                notMetered = true,
                linkDownstreamBandwidthKbps = 0,
            ),
            clock.nowMs(),
        )

        assertEquals(NetworkType.ETHERNET, info.networkType)
        assertFalse(info.isMetered)
        assertNull(info.linkDownstreamBandwidthKbps)
    }
}