package com.ott.diagnostics.core

import androidx.annotation.VisibleForTesting
import android.content.Context
import com.ott.diagnostics.api.DiagnosticsConfig
import com.ott.diagnostics.device.AndroidAppPackageSource
import com.ott.diagnostics.device.DefaultDeviceRepository
import com.ott.diagnostics.device.DeviceIdProvider
import com.ott.diagnostics.device.DeviceInfoCollector
import com.ott.diagnostics.device.DeviceRepository
import com.ott.diagnostics.device.SharedPrefsDeviceIdProvider
import com.ott.diagnostics.network.AndroidConnectivityDataSource
import com.ott.diagnostics.network.DefaultNetworkRepository
import com.ott.diagnostics.network.NetworkMonitor
import com.ott.diagnostics.network.NetworkRepository
import com.ott.diagnostics.playback.PlaybackDiagnosticsGateway
import com.ott.diagnostics.playback.StubPlaybackDiagnosticsGateway

/**
 * Manual composition root for Week 1 (no Hilt/Dagger).
 */
internal class InternalServiceLocator private constructor(
    val config: DiagnosticsConfig,
    val dispatchers: DispatcherProvider,
    val clock: Clock,
    val logger: SdkLogger,
    val deviceRepository: DeviceRepository,
    val networkRepository: NetworkRepository,
    val playbackGateway: PlaybackDiagnosticsGateway,
    private val networkMonitor: NetworkMonitor,
) {
    private val running = java.util.concurrent.atomic.AtomicBoolean(false)

    fun startDiagnostics() {
        if (running.compareAndSet(false, true)) {
            networkMonitor.start()
            logger.d(TAG, "Diagnostics started")
        }
    }

    fun stopDiagnostics() {
        if (running.compareAndSet(true, false)) {
            networkMonitor.stop()
            logger.d(TAG, "Diagnostics stopped")
        }
    }

    fun isRunning(): Boolean = running.get()

    companion object {
        private const val TAG = "InternalServiceLocator"

        @Volatile
        private var instance: InternalServiceLocator? = null

        fun initialize(
            context: Context,
            config: DiagnosticsConfig,
            dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
            clock: Clock = SystemClock(),
            deviceIdProvider: DeviceIdProvider? = null,
            playbackGateway: PlaybackDiagnosticsGateway? = null,
            deviceRepositoryOverride: DeviceRepository? = null,
            networkMonitorOverride: NetworkMonitor? = null,
            networkRepositoryOverride: NetworkRepository? = null,
        ): InternalServiceLocator {
            val appContext = context.applicationContext
            synchronized(this) {
                instance?.let { return it }
                val loggerHolder = object {
                    var enabled = config.enableLogging
                }
                val logger = DefaultSdkLogger { loggerHolder.enabled }
                val idProvider = deviceIdProvider ?: SharedPrefsDeviceIdProvider(appContext)
                val collector = DeviceInfoCollector(AndroidAppPackageSource(appContext), idProvider)
                val deviceRepository = deviceRepositoryOverride
                    ?: DefaultDeviceRepository(collector, dispatchers)
                val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                    as android.net.ConnectivityManager
                val networkMonitor = networkMonitorOverride
                    ?: NetworkMonitor(
                        AndroidConnectivityDataSource(connectivityManager),
                        clock,
                        logger,
                    )
                val networkRepository = networkRepositoryOverride
                    ?: DefaultNetworkRepository(networkMonitor)
                val gateway = playbackGateway ?: StubPlaybackDiagnosticsGateway()
                return InternalServiceLocator(
                    config = config,
                    dispatchers = dispatchers,
                    clock = clock,
                    logger = logger,
                    deviceRepository = deviceRepository,
                    networkRepository = networkRepository,
                    playbackGateway = gateway,
                    networkMonitor = networkMonitor,
                ).also { instance = it }
            }
        }

        fun requireInstance(): InternalServiceLocator =
            instance ?: error("OttDiagnosticsSdk is not initialized")

        fun resetForTesting() {
            synchronized(this) {
                instance?.stopDiagnostics()
                instance = null
            }
        }

        @VisibleForTesting
        fun createForTests(
            config: DiagnosticsConfig = DiagnosticsConfig(),
            dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
            clock: Clock = SystemClock(),
            logger: SdkLogger = DefaultSdkLogger { false },
            deviceRepository: DeviceRepository,
            networkRepository: NetworkRepository,
            networkMonitor: NetworkMonitor,
            playbackGateway: PlaybackDiagnosticsGateway = StubPlaybackDiagnosticsGateway(),
        ): InternalServiceLocator {
            resetForTesting()
            return InternalServiceLocator(
                config = config,
                dispatchers = dispatchers,
                clock = clock,
                logger = logger,
                deviceRepository = deviceRepository,
                networkRepository = networkRepository,
                playbackGateway = playbackGateway,
                networkMonitor = networkMonitor,
            ).also { instance = it }
        }
    }
}