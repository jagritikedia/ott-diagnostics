package com.ott.diagnostics.api

/**
 * SDK runtime configuration.
 *
 * Invalid values throw [IllegalArgumentException] at construction time.
 */
public data class DiagnosticsConfig(
    val enableLogging: Boolean = false,
    val batchSize: Int = 20,
    val syncIntervalMinutes: Long = 15L,
    val maxRetentionDays: Int = 7,
) {
    init {
        require(batchSize > 0) { "batchSize must be positive, got $batchSize" }
        require(syncIntervalMinutes > 0) { "syncIntervalMinutes must be positive, got $syncIntervalMinutes" }
        require(maxRetentionDays > 0) { "maxRetentionDays must be positive, got $maxRetentionDays" }
    }
}