package com.ott.diagnostics.testing

import com.ott.diagnostics.core.Clock

class FakeClock(private var millis: Long = 0L) : Clock {
    fun setTime(ms: Long) {
        millis = ms
    }

    fun advanceBy(ms: Long) {
        millis += ms
    }

    override fun nowMs(): Long = millis
}