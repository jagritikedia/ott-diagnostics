package com.ott.diagnostics.api

import com.ott.diagnostics.api.model.DeviceInfo
import com.ott.diagnostics.api.model.NetworkInfo
import com.ott.diagnostics.api.model.NetworkType
import com.ott.diagnostics.core.DefaultSdkLogger
import com.ott.diagnostics.core.InternalServiceLocator
import com.ott.diagnostics.testing.CountingNetworkMonitor
import com.ott.diagnostics.testing.FakeClock
import com.ott.diagnostics.testing.FakeConnectivityDataSource
import com.ott.diagnostics.testing.RecordingDeviceRepository
import com.ott.diagnostics.testing.RecordingNetworkRepository
import com.ott.diagnostics.testing.RecordingPlaybackGateway
import com.ott.diagnostics.testing.TestDispatcherProvider
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OttDiagnosticsSdkTest {

    @Before
    fun setUp() {
        OttDiagnosticsSdk.reset()
    }

    @After
    fun tearDown() {
        OttDiagnosticsSdk.reset()
    }

    @Test(expected = IllegalStateException::class)
    fun `given not initialized when startDiagnostics then throws`() {
        OttDiagnosticsSdk.startDiagnostics()
    }

    @Test(expected = IllegalStateException::class)
    fun `given not initialized when getDeviceInfo then throws`() = runTest {
        OttDiagnosticsSdk.getDeviceInfo()
    }

    @Test
    fun `given not initialized when stopDiagnostics then no-op`() {
        OttDiagnosticsSdk.stopDiagnostics()
        assertFalse(OttDiagnosticsSdk.isRunning())
    }

    @Test
    fun `given initialized when start and stop then running flag updates`() {
        val monitor = CountingNetworkMonitor(
            FakeConnectivityDataSource(),
            FakeClock(),
            DefaultSdkLogger { false },
        )
        bootstrapSdk(networkMonitor = monitor)

        assertFalse(OttDiagnosticsSdk.isRunning())
        OttDiagnosticsSdk.startDiagnostics()
        assertTrue(OttDiagnosticsSdk.isRunning())
        OttDiagnosticsSdk.stopDiagnostics()
        assertFalse(OttDiagnosticsSdk.isRunning())
        assertEquals(1, monitor.startCount)
        assertEquals(1, monitor.stopCount)
    }

    @Test
    fun `given initialized when getDeviceInfo then delegates to repository`() = runTest {
        val expected = sampleDeviceInfo()
        val deviceRepository = RecordingDeviceRepository(expected)
        bootstrapSdk(deviceRepository = deviceRepository)

        assertEquals(expected, OttDiagnosticsSdk.getDeviceInfo())
        assertEquals(1, deviceRepository.getCalls)
    }

    @Test
    fun `given initialized when getNetworkInfo then delegates to repository`() = runTest {
        val expected = NetworkInfo(
            isConnected = true,
            networkType = NetworkType.WIFI,
            isMetered = false,
            linkDownstreamBandwidthKbps = 100_000,
            timestampMs = 1L,
        )
        val networkRepository = RecordingNetworkRepository(expected)
        bootstrapSdk(networkRepository = networkRepository)

        assertEquals(expected, OttDiagnosticsSdk.getNetworkInfo())
        assertEquals(1, networkRepository.getCalls)
    }

    @Test
    fun `given attachPlayer when called then gateway stores adapter`() {
        val gateway = RecordingPlaybackGateway()
        val adapter = object : PlayerDiagnosticsAdapter {
            override fun bind(listener: PlaybackEventListener) = Unit
            override fun unbind() = Unit
            override fun getCurrentPositionMs(): Long = 0L
            override fun getBufferedPositionMs(): Long = 0L
        }
        bootstrapSdk(playbackGateway = gateway)

        OttDiagnosticsSdk.attachPlayer(adapter)

        assertEquals(adapter, gateway.attached)
    }

    @Test
    fun `given stub gateway when query playback then empty lists`() = runTest {
        bootstrapSdk()

        assertTrue(OttDiagnosticsSdk.getPlaybackEvents().isEmpty())
        assertTrue(OttDiagnosticsSdk.getPlaybackSessions().isEmpty())
        assertTrue(OttDiagnosticsSdk.getPlaybackErrors().isEmpty())
    }

    private fun bootstrapSdk(
        deviceRepository: com.ott.diagnostics.device.DeviceRepository = RecordingDeviceRepository(
            sampleDeviceInfo(),
        ),
        networkRepository: com.ott.diagnostics.network.NetworkRepository = RecordingNetworkRepository(
            NetworkInfo(
                isConnected = false,
                networkType = NetworkType.NONE,
                isMetered = false,
                linkDownstreamBandwidthKbps = null,
                timestampMs = 0L,
            ),
        ),
        networkMonitor: CountingNetworkMonitor = CountingNetworkMonitor(
            FakeConnectivityDataSource(),
            FakeClock(),
            DefaultSdkLogger { false },
        ),
        playbackGateway: com.ott.diagnostics.playback.PlaybackDiagnosticsGateway =
            RecordingPlaybackGateway(),
    ) {
        InternalServiceLocator.createForTests(
            dispatchers = TestDispatcherProvider(StandardTestDispatcher()),
            clock = FakeClock(),
            deviceRepository = deviceRepository,
            networkRepository = networkRepository,
            networkMonitor = networkMonitor,
            playbackGateway = playbackGateway,
        )
        OttDiagnosticsSdk.markInitializedForTests()
    }

    private fun sampleDeviceInfo() = DeviceInfo(
        deviceId = "id",
        manufacturer = "m",
        model = "mod",
        osVersion = "14",
        sdkInt = 34,
        appVersion = "1.0",
        appPackageName = "com.test",
    )
}