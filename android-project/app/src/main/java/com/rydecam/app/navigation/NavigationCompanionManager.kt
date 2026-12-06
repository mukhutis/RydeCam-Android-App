package com.rydecam.app.navigation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log

data class NavigationAppInfo(
    val packageName: String,
    val appName: String,
    val isInstalled: Boolean,
    val iconRes: Int? = null
)

enum class SplitNavLaunchStatus {
    OPENED_OR_BROUGHT_TO_SPLIT,
    APP_NOT_INSTALLED,
    FAILED
}

class NavigationCompanionManager(private val context: Context) {
    private val tag = "RydeCamNavCompanion"

    private val supportedNavigationApps = listOf(
        Pair("com.google.android.apps.maps", "Google Maps"),
        Pair("com.waze", "Waze Navigation & Live Traffic"),
        Pair("com.here.app.maps", "HERE WeGo"),
        Pair("net.osmand", "OsmAnd Navigation"),
        Pair("com.mapfactor.navigator", "MapFactor Navigator")
    )

    fun getAppDisplayName(packageName: String): String {
        return supportedNavigationApps.firstOrNull { it.first == packageName }?.second ?: "Navigation"
    }

    fun isAppInstalled(packageName: String): Boolean {
        return isPackageInstalled(context.packageManager, packageName)
    }

    fun getInstalledNavigationApps(): List<NavigationAppInfo> {
        val pm = context.packageManager
        val list = mutableListOf<NavigationAppInfo>()

        for ((pkg, name) in supportedNavigationApps) {
            val isInstalled = isPackageInstalled(pm, pkg)
            list.add(
                NavigationAppInfo(
                    packageName = pkg,
                    appName = name,
                    isInstalled = isInstalled
                )
            )
        }
        return list
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            pm.getLaunchIntentForPackage(packageName) != null
        } catch (_: Exception) {
            pm.getLaunchIntentForPackage(packageName) != null
        }
    }

    /**
     * Opens the selected navigation app if it is not already running, or brings its
     * existing session (preserving active route/destination) into split-screen view.
     */
    fun openOrBringToSplitScreen(
        targetPackage: String,
        destinationQuery: String? = null
    ): SplitNavLaunchStatus {
        val pm = context.packageManager
        if (!isPackageInstalled(pm, targetPackage)) {
            Log.w(tag, "Selected navigation app not installed: $targetPackage")
            return SplitNavLaunchStatus.APP_NOT_INSTALLED
        }

        if (!destinationQuery.isNullOrBlank() && targetPackage == "com.google.android.apps.maps") {
            val gmmIntentUri = Uri.parse("google.navigation:q=" + Uri.encode(destinationQuery))
            val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                setPackage(targetPackage)
            }
            if (mapIntent.resolveActivity(pm) != null && startSplitScreenSafely(mapIntent)) {
                Log.d(tag, "Google Maps navigation brought to split-screen for query: $destinationQuery")
                return SplitNavLaunchStatus.OPENED_OR_BROUGHT_TO_SPLIT
            }
        }

        val launchIntent = pm.getLaunchIntentForPackage(targetPackage)
        if (launchIntent != null) {
            // Preserve existing navigation route/task state if already running in background
            launchIntent.flags = launchIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK.inv()
            if (startSplitScreenSafely(launchIntent)) {
                Log.d(tag, "Companion navigation app opened/brought to split-screen: $targetPackage")
                return SplitNavLaunchStatus.OPENED_OR_BROUGHT_TO_SPLIT
            }
        }

        // Fallback via geo: intent targeted strictly at the installed package
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")).apply {
            setPackage(targetPackage)
        }
        if (geoIntent.resolveActivity(pm) != null && startSplitScreenSafely(geoIntent)) {
            Log.d(tag, "Companion navigation app brought via geo intent: $targetPackage")
            return SplitNavLaunchStatus.OPENED_OR_BROUGHT_TO_SPLIT
        }

        return SplitNavLaunchStatus.FAILED
    }

    fun launchCompanionApp(targetPackage: String, destinationQuery: String? = null): Boolean {
        val status = openOrBringToSplitScreen(targetPackage, destinationQuery)
        if (status == SplitNavLaunchStatus.OPENED_OR_BROUGHT_TO_SPLIT) {
            return true
        }

        return try {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/maps")
            ).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(webIntent)
            true
        } catch (e: Exception) {
            Log.e(tag, "Failed to launch navigation", e)
            false
        }
    }

    /**
     * Brings RydeCam back to active foreground focus. When in Android OS split-screen,
     * Android prevents non-system apps from programmatically closing another app's OS pane,
     * so returns whether the host remains in OS multi-window mode.
     */
    fun hideNavToBackground(activity: Activity): Boolean {
        return try {
            val bringHomeIntent = Intent(activity, activity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            activity.startActivity(bringHomeIntent)
            !activity.isInMultiWindowMode
        } catch (e: Exception) {
            Log.w(tag, "Could not reorder host activity to front", e)
            false
        }
    }

    private fun startSplitScreenSafely(baseIntent: Intent): Boolean {
        val adjacentIntent = Intent(baseIntent).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
            }
        }
        return try {
            context.startActivity(adjacentIntent)
            true
        } catch (e: Exception) {
            Log.w(tag, "Adjacent split launch failed, retrying standard resume launch", e)
            try {
                val standardIntent = Intent(baseIntent).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                }
                context.startActivity(standardIntent)
                true
            } catch (inner: Exception) {
                Log.e(tag, "Standard launch also failed", inner)
                false
            }
        }
    }
}
