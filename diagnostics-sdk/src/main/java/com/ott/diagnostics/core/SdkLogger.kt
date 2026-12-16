package com.ott.diagnostics.core

import android.util.Log

/** SDK-internal logger; never logs PII. */
public interface SdkLogger {
    public fun d(tag: String, message: String)
    public fun w(tag: String, message: String, throwable: Throwable? = null)
    public fun e(tag: String, message: String, throwable: Throwable? = null)
}

/**
 * Writes to Logcat when logging is enabled via config.
 * Messages must not contain user-identifying or secret content.
 */
public class DefaultSdkLogger(
    private val loggingEnabled: () -> Boolean,
) : SdkLogger {
    private companion object {
        const val PREFIX = "OttDiagnostics"
    }

    override fun d(tag: String, message: String) {
        if (loggingEnabled()) {
            Log.d(PREFIX, "[$tag] $message")
        }
    }

    override fun w(tag: String, message: String, throwable: Throwable?) {
        if (loggingEnabled()) {
            if (throwable != null) {
                Log.w(PREFIX, "[$tag] $message", throwable)
            } else {
                Log.w(PREFIX, "[$tag] $message")
            }
        }
    }

    override fun e(tag: String, message: String, throwable: Throwable?) {
        if (loggingEnabled()) {
            if (throwable != null) {
                Log.e(PREFIX, "[$tag] $message", throwable)
            } else {
                Log.e(PREFIX, "[$tag] $message")
            }
        }
    }
}