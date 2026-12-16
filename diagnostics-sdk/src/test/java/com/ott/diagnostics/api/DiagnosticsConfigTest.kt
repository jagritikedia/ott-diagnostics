package com.ott.diagnostics.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsConfigTest {

    @Test
    fun `given defaults when created then values match`() {
        val config = DiagnosticsConfig()

        assertEquals(false, config.enableLogging)
        assertEquals(20, config.batchSize)
        assertEquals(15L, config.syncIntervalMinutes)
        assertEquals(7, config.maxRetentionDays)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `given non-positive batchSize when created then throws`() {
        DiagnosticsConfig(batchSize = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `given non-positive syncInterval when created then throws`() {
        DiagnosticsConfig(syncIntervalMinutes = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `given non-positive maxRetentionDays when created then throws`() {
        DiagnosticsConfig(maxRetentionDays = -1)
    }
}