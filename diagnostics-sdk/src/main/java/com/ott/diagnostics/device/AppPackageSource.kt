package com.ott.diagnostics.device

import android.content.Context
import android.content.pm.PackageManager

internal interface AppPackageSource {
    val packageName: String
    fun resolveVersionName(): String
}

internal class AndroidAppPackageSource(
    private val appContext: Context,
) : AppPackageSource {
    override val packageName: String
        get() = appContext.packageName.orEmpty()

    override fun resolveVersionName(): String {
        return try {
            val pm = appContext.packageManager
            val info = pm.getPackageInfo(appContext.packageName, 0)
            info.versionName?.takeIf { it.isNotBlank() } ?: UNKNOWN
        } catch (_: PackageManager.NameNotFoundException) {
            UNKNOWN
        } catch (_: RuntimeException) {
            UNKNOWN
        }
    }

    private companion object {
        const val UNKNOWN = "unknown"
    }
}