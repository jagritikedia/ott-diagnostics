package com.ott.diagnostics.core

/** Injectable time source. */
public fun interface Clock {
    public fun nowMs(): Long
}

/** Uses [System.currentTimeMillis]. */
public class SystemClock : Clock {
    override fun nowMs(): Long = System.currentTimeMillis()
}