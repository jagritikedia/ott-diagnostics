package com.ott.diagnostics.testing

import com.ott.diagnostics.core.Clock
import com.ott.diagnostics.core.SdkLogger
import com.ott.diagnostics.network.ConnectivityDataSource
import com.ott.diagnostics.network.NetworkMonitor

internal class CountingNetworkMonitor(
    connectivity: ConnectivityDataSource,
    clock: Clock,
    logger: SdkLogger,
) : NetworkMonitor(connectivity, clock, logger) {
    var startCount: Int = 0
        private set
    var stopCount: Int = 0
        private set

    override fun start() {
        startCount++
        super.start()
    }

    override fun stop() {
        stopCount++
        super.stop()
    }
}