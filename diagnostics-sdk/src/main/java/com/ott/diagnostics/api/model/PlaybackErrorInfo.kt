package com.ott.diagnostics.api.model

/** Sanitized playback error details for [DiagnosticEvent]. */
public data class PlaybackErrorInfo(
    val errorCode: String,
    val message: String,
    val cause: String? = null,
)