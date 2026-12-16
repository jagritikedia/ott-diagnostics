package com.ott.diagnostics.api.model

/**
 * Canonical playback lifecycle events captured by the diagnostics SDK.
 */
public enum class PlaybackEventType {
    PLAYER_INITIALIZED,
    PLAYBACK_REQUESTED,
    PLAYBACK_STARTED,
    BUFFERING_STARTED,
    BUFFERING_ENDED,
    PLAYBACK_PAUSED,
    PLAYBACK_RESUMED,
    PLAYBACK_ERROR,
    PLAYBACK_COMPLETED,
    PLAYBACK_STOPPED,
}