package com.ott.diagnostics.api

/**
 * Player-agnostic bridge implemented by the host or by `Media3PlayerAdapter` (Week 2).
 */
public interface PlayerDiagnosticsAdapter {
    /** Registers [listener] to receive playback signals. */
    public fun bind(listener: PlaybackEventListener)

    /** Stops delivering signals; must be safe to call when not bound. */
    public fun unbind()

    /** Current playback position in milliseconds, or 0 when unknown. */
    public fun getCurrentPositionMs(): Long

    /** Current buffered position in milliseconds, or 0 when unknown. */
    public fun getBufferedPositionMs(): Long
}