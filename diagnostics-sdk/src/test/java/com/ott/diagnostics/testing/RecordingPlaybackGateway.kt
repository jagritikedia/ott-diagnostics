package com.ott.diagnostics.testing

import com.ott.diagnostics.api.PlayerDiagnosticsAdapter
import com.ott.diagnostics.api.model.DiagnosticEvent
import com.ott.diagnostics.api.model.EventFilter
import com.ott.diagnostics.api.model.PlaybackSession
import com.ott.diagnostics.playback.PlaybackDiagnosticsGateway
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class RecordingPlaybackGateway : PlaybackDiagnosticsGateway {
    var attached: PlayerDiagnosticsAdapter? = null
        private set

    override fun attachPlayer(adapter: PlayerDiagnosticsAdapter) {
        attached = adapter
    }

    override fun detachPlayer() {
        attached?.unbind()
        attached = null
    }

    override suspend fun getPlaybackEvents(filter: EventFilter): List<DiagnosticEvent> = emptyList()

    override suspend fun getPlaybackSessions(deviceId: String?): List<PlaybackSession> = emptyList()

    override suspend fun getPlaybackErrors(sessionId: String?): List<DiagnosticEvent> = emptyList()

    override fun observeEvents(): Flow<DiagnosticEvent> = emptyFlow()
}