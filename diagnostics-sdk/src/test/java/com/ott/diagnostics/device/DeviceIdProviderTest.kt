package com.ott.diagnostics.device

import com.ott.diagnostics.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceIdProviderTest {

    @Test
    fun `given stored id when getOrCreate then returns same value`() {
        val prefs = InMemorySharedPreferences()
        prefs.edit().putString("device_id", "existing-id").apply()

        val id = SharedPrefsDeviceIdProvider(prefs).getOrCreateDeviceId()

        assertEquals("existing-id", id)
    }

    @Test
    fun `given no stored id when getOrCreate twice then stable uuid`() {
        val prefs = InMemorySharedPreferences()
        val provider = SharedPrefsDeviceIdProvider(prefs)

        val first = provider.getOrCreateDeviceId()
        val second = provider.getOrCreateDeviceId()

        assertEquals(first, second)
    }
}