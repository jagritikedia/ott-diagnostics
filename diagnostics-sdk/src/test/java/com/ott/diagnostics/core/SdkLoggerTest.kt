package com.ott.diagnostics.core

import org.junit.Test

class SdkLoggerTest {

    @Test
    fun `given logging disabled when d called then does not throw`() {
        val logger = DefaultSdkLogger { false }
        logger.d("Test", "message")
    }

    @Test
    fun `given logging enabled when w and e called then does not throw`() {
        val logger = DefaultSdkLogger { true }
        logger.w("Test", "warn")
        logger.e("Test", "error", IllegalStateException("x"))
    }
}