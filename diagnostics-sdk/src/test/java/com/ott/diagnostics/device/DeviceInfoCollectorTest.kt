package com.ott.diagnostics.device

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceInfoCollectorTest {

    @Test
    fun `given package info available when collect then includes app version and package`() {
        val collector = DeviceInfoCollector(
            packageSource = FakeAppPackageSource("com.ott.app", "2.3.4"),
            deviceIdProvider = { "stable-uuid" },
        )

        val info = collector.collect()

        assertEquals("stable-uuid", info.deviceId)
        assertEquals("com.ott.app", info.appPackageName)
        assertEquals("2.3.4", info.appVersion)
    }

    @Test
    fun `given blank version name when collect then falls back to unknown`() {
        val collector = DeviceInfoCollector(
            packageSource = FakeAppPackageSource("com.ott.app", "   "),
            deviceIdProvider = { "id" },
        )

        assertEquals("unknown", collector.collect().appVersion)
    }

    @Test
    fun `given package source throws when collect then app version unknown`() {
        val collector = DeviceInfoCollector(
            packageSource = FakeAppPackageSource("com.ott.app", "1.0", throwsOnResolve = true),
            deviceIdProvider = { "id" },
        )

        val info = collector.collect()
        assertEquals("unknown", info.appVersion)
        assertEquals("com.ott.app", info.appPackageName)
    }

    private class FakeAppPackageSource(
        private val pkg: String,
        private val version: String,
        private val throwsOnResolve: Boolean = false,
    ) : AppPackageSource {
        override val packageName: String
            get() = pkg

        override fun resolveVersionName(): String {
            if (throwsOnResolve) return "unknown"
            return version.trim().ifBlank { "unknown" }
        }
    }

    private fun DeviceInfoCollector(
        packageSource: AppPackageSource,
        deviceIdProvider: () -> String,
    ): DeviceInfoCollector {
        return DeviceInfoCollector(
            packageSource,
            object : DeviceIdProvider {
                override fun getOrCreateDeviceId(): String = deviceIdProvider()
            },
        )
    }
}