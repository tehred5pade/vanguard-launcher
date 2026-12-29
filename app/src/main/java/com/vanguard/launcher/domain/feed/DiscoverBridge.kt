package com.vanguard.launcher.domain.feed

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.Immutable

@Immutable
data class DiscoverBridgeStatus(
    val companionPackage: String?,
    val companionName: String?,
    val googleAppInstalled: Boolean
) {
    val isAvailable: Boolean get() = companionPackage != null || googleAppInstalled
}

/**
 * Integrates with Google Discover companion bridges (such as Lawnfeed / HomeFeeder) or opens
 * the Google Discover surface directly when available on the device.
 */
object DiscoverBridge {

    private val companionPackages = listOf(
        "app.lawnchair.lawnfeed" to "Lawnfeed Bridge",
        "ua.itaysonlab.homefeeder" to "HomeFeeder Bridge"
    )

    private const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"

    fun inspectStatus(context: Context): DiscoverBridgeStatus {
        val pm = context.packageManager
        var foundPkg: String? = null
        var foundName: String? = null
        for ((pkg, name) in companionPackages) {
            if (isPackageInstalled(pm, pkg)) {
                foundPkg = pkg
                foundName = name
                break
            }
        }
        val googleInstalled = isPackageInstalled(pm, GOOGLE_APP_PACKAGE)
        return DiscoverBridgeStatus(
            companionPackage = foundPkg,
            companionName = foundName,
            googleAppInstalled = googleInstalled
        )
    }

    fun openDiscover(context: Context): Boolean {
        val pm = context.packageManager
        // Prefer launching Google Discover directly if Google app is present
        val googleLaunch = pm.getLaunchIntentForPackage(GOOGLE_APP_PACKAGE)
        if (googleLaunch != null) {
            googleLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(googleLaunch); true }.getOrDefault(false)) {
                return true
            }
        }
        // Fallback to companion bridge if installed
        for ((pkg, _) in companionPackages) {
            val intent = pm.getLaunchIntentForPackage(pkg) ?: continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                return true
            }
        }
        return false
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return runCatching {
            pm.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }
}
