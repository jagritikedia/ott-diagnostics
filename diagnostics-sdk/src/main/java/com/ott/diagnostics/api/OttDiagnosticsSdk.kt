package com.ott.diagnostics.api

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.ott.diagnostics.api.model.DiagnosticEvent
import com.ott.diagnostics.api.model.DeviceInfo
import com.ott.diagnostics.api.model.EventFilter
import com.ott.diagnostics.api.model.NetworkInfo
import com.ott.diagnostics.api.model.PlaybackSession
import com.ott.diagnostics.core.InternalServiceLocator
import kotlinx.coroutines.flow.Flow

/**
 * Public entry point for the OTT Diagnostics SDK (Week 1 foundation).
 *
 * Thread-safe; call [initialize] once per process before other APIs.
 */
public object OttDiagnosticsSdk {
    @Volatile
    private var initialized: Boolean = false

    /**
     * Initializes the SDK. Idempotent: subsequent calls are ignored.
     *
     * Uses [Context.getApplicationContext] to avoid retaining short-lived contexts.
     */
    @JvmStatic
    public fun initialize(context: Context, config: DiagnosticsConfig = DiagnosticsConfig()) {
        synchronized(this) {
            if (initialized) {
                return
            }
            InternalServiceLocator.initialize(context.applicationContext, config)
            initialized = true
        }
    }

    /** Starts collectors (e.g. network monitor). Idempotent. */
    @JvmStatic
    public fun startDiagnostics() {
        requireInitialized().startDiagnostics()
    }

    /** Stops collectors. Idempotent. */
    @JvmStatic
    public fun stopDiagnostics() {
        if (!initialized) return
        InternalServiceLocator.requireInstance().stopDiagnostics()
    }

    @JvmStatic
    public fun isInitialized(): Boolean = initialized

    @JvmStatic
    public fun isRunning(): Boolean {
        if (!initialized) return false
        return InternalServiceLocator.requireInstance().isRunning()
    }

    @JvmStatic
    public fun attachPlayer(adapter: PlayerDiagnosticsAdapter) {
        requireInitialized().playbackGateway.attachPlayer(adapter)
    }

    @JvmStatic
    public fun detachPlayer() {
        if (!initialized) return
        InternalServiceLocator.requireInstance().playbackGateway.detachPlayer()
    }

    @JvmStatic
    public suspend fun getDeviceInfo(): DeviceInfo =
        requireInitialized().deviceRepository.getDeviceInfo()

    @JvmStatic
    public suspend fun getNetworkInfo(): NetworkInfo =
        requireInitialized().networkRepository.getNetworkInfo()

    @JvmStatic
    public suspend fun getPlaybackEvents(filter: EventFilter = EventFilter()): List<DiagnosticEvent> =
        requireInitialized().playbackGateway.getPlaybackEvents(filter)

    @JvmStatic
    public suspend fun getPlaybackSessions(deviceId: String? = null): List<PlaybackSession> =
        requireInitialized().playbackGateway.getPlaybackSessions(deviceId)

    @JvmStatic
    public suspend fun getPlaybackErrors(sessionId: String? = null): List<DiagnosticEvent> =
        requireInitialized().playbackGateway.getPlaybackErrors(sessionId)

    @JvmStatic
    public fun observeEvents(): Flow<DiagnosticEvent> =
        requireInitialized().playbackGateway.observeEvents()

    @JvmStatic
    public fun observeNetworkState(): Flow<NetworkInfo> =
        requireInitialized().networkRepository.observeNetworkState()

    @VisibleForTesting
    @JvmStatic
    internal fun reset() {
        synchronized(this) {
            InternalServiceLocator.resetForTesting()
            initialized = false
        }
    }

    @VisibleForTesting
    @JvmStatic
    internal fun markInitializedForTests() {
        synchronized(this) {
            initialized = true
        }
    }

    private fun requireInitialized(): InternalServiceLocator {
        if (!initialized) {
            throw IllegalStateException("OttDiagnosticsSdk.initialize() must be called first")
        }
        return InternalServiceLocator.requireInstance()
    }
}