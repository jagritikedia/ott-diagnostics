package com.ott.diagnostics.device

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

/** Supplies a stable anonymous device identifier. */
internal interface DeviceIdProvider {
    fun getOrCreateDeviceId(): String
}

/**
 * Persists a random UUID in private app preferences so [deviceId] survives process restarts.
 */
internal class SharedPrefsDeviceIdProvider : DeviceIdProvider {
    private val prefs: SharedPreferences

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    internal constructor(prefs: SharedPreferences) {
        this.prefs = prefs
    }

    override fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) {
            return existing
        }
        val newId = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, newId).apply()
        return newId
    }

    private companion object {
        const val PREFS_NAME = "ott_diagnostics_device"
        const val KEY_DEVICE_ID = "device_id"
    }
}