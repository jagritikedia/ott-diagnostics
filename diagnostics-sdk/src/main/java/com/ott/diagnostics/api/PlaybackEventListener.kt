package com.ott.diagnostics.api

import com.ott.diagnostics.api.model.PlaybackErrorInfo
import com.ott.diagnostics.api.model.PlaybackEventType

/**
 * Receives normalized playback signals from a [PlayerDiagnosticsAdapter].
 */
public interface PlaybackEventListener {
    /**
     * Called when the bound player reports a diagnostics-relevant transition.
     *
     * Implementations must return quickly and must not perform blocking I/O.
     */
    public fun onPlaybackEvent(
        eventType: PlaybackEventType,
        contentId: String,
        positionMs: Long,
        error: PlaybackErrorInfo? = null,
        metadata: Map<String, String> = emptyMap(),
    )
}