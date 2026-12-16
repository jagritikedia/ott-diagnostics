package com.ott.diagnostics.api.model

/** Session-level aggregates derived from playback events. */
public data class PlaybackSession(
    val sessionId: String,
    val deviceId: String,
    val contentId: String,
    val startTimeMs: Long,
    val endTimeMs: Long? = null,
    val totalBufferingMs: Long = 0L,
    val bufferingCount: Int = 0,
    val errorCount: Int = 0,
    val state: SessionState = SessionState.ACTIVE,
)