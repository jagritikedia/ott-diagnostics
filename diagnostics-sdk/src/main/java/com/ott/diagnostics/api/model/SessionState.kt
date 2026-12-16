package com.ott.diagnostics.api.model

/** Lifecycle state of a playback session aggregate. */
public enum class SessionState {
    ACTIVE,
    COMPLETED,
    ERRORED,
}