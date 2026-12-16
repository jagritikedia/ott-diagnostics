package com.ott.diagnostics.playback

import com.ott.diagnostics.api.PlayerDiagnosticsAdapter
import com.ott.diagnostics.api.model.DiagnosticEvent
import com.ott.diagnostics.api.model.EventFilter
import com.ott.diagnostics.api.model.PlaybackSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Week 2 will replace this with storage-backed implementations. */
internal interface PlaybackDiagnosticsGateway {
    fun attachPlayer(adapter: PlayerDiagnosticsAdapter)
    fun detachPlayer()
    suspend fun getPlaybackEvents(filter: EventFilter): List<DiagnosticEvent>
    suspend fun getPlaybackSessions(deviceId: String?): List<PlaybackSession>
    suspend fun getPlaybackErrors(sessionId: String?): List<DiagnosticEvent>
    fun observeEvents(): Flow<DiagnosticEvent>
}

internal class StubPlaybackDiagnosticsGateway : PlaybackDiagnosticsGateway {
    private var attachedAdapter: PlayerDiagnosticsAdapter? = null

    override fun attachPlayer(adapter: PlayerDiagnosticsAdapter) {
        attachedAdapter?.unbind()
        attachedAdapter = adapter
    }

    override fun detachPlayer() {
        attachedAdapter?.unbind()
        attachedAdapter = null
    }

    override suspend fun getPlaybackEvents(filter: EventFilter): List<DiagnosticEvent> = emptyList()

    override suspend fun getPlaybackSessions(deviceId: String?): List<PlaybackSession> = emptyList()

    override suspend fun getPlaybackErrors(sessionId: String?): List<DiagnosticEvent> = emptyList()

    override fun observeEvents(): Flow<DiagnosticEvent> = emptyFlow()
}