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

class NavigationCompanionManager(private val context: Context) {
    private val tag = "RydeCamNavCompanion"

    private val supportedNavigationApps = listOf(
        Pair("com.google.android.apps.maps", "Google Maps"),
        Pair("com.waze", "Waze Navigation & Live Traffic"),
        Pair("com.here.app.maps", "HERE WeGo"),
        Pair("net.osmand", "OsmAnd Navigation"),
        Pair("com.mapfactor.navigator", "MapFactor Navigator")
    )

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

    fun launchCompanionApp(targetPackage: String, destinationQuery: String? = null): Boolean {
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(targetPackage)

        if (!destinationQuery.isNullOrBlank() && targetPackage == "com.google.android.apps.maps") {
            val gmmIntentUri = Uri.parse("google.navigation:q=" + Uri.encode(destinationQuery))
            val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                setPackage(targetPackage)
            }
            if (mapIntent.resolveActivity(pm) != null && startActivitySafely(mapIntent)) {
                Log.d(tag, "Google Maps navigation launched for query: $destinationQuery")
                return true
            }
        }

        if (launchIntent != null && startActivitySafely(launchIntent)) {
            Log.d(tag, "Companion navigation app launched: $targetPackage")
            return true
        }

        // Fallback via geo: intent targeted at the package (handles devices restricting getLaunchIntentForPackage)
        if (isPackageInstalled(pm, targetPackage)) {
            val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")).apply {
                setPackage(targetPackage)
            }
            if (geoIntent.resolveActivity(pm) != null && startActivitySafely(geoIntent)) {
                Log.d(tag, "Companion navigation app launched via geo intent: $targetPackage")
                return true
            }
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

    private fun startActivitySafely(baseIntent: Intent): Boolean {
        val adjacentIntent = Intent(baseIntent).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
            }
        }
        return try {
            context.startActivity(adjacentIntent)
            true
        } catch (e: Exception) {
            Log.w(tag, "Adjacent launch failed, retrying standard launch", e)
            try {
                val standardIntent = Intent(baseIntent).apply {
                    if (context !is Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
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
