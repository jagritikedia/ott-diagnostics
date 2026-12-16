package com.ott.diagnostics.api.model

/** Query filter for stored diagnostic events. */
public data class EventFilter(
    val deviceId: String? = null,
    val sessionId: String? = null,
    val eventType: PlaybackEventType? = null,
    val limit: Int = 100,
)