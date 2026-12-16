package com.ott.diagnostics.api.model

/**
 * A single persisted playback diagnostic event with enrichment context.
 */
public data class DiagnosticEvent(
    val eventId: String,
    val sessionId: String,
    val contentId: String,
    val eventType: PlaybackEventType,
    val timestampMs: Long,
    val playbackPositionMs: Long,
    val deviceInfo: DeviceInfo,
    val networkInfo: NetworkInfo,
    val errorDetails: PlaybackErrorInfo? = null,
    val metadata: Map<String, String> = emptyMap(),
)