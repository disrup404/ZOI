package com.chronodisrup.zoi

import android.content.Intent
import android.content.pm.PackageManager
import java.util.Locale

internal data class LaunchableApp(
    val label: String,
    val packageName: String
)

internal sealed class AppLaunchLookup {
    data class Found(val app: LaunchableApp) : AppLaunchLookup()
    data class Ambiguous(val apps: List<LaunchableApp>) : AppLaunchLookup()
    data object NotFound : AppLaunchLookup()
}

/**
 * Resolves only apps that expose a normal launcher activity.
 * Android package visibility is limited by the matching LAUNCHER query
 * declared in the manifest; Jane does not request QUERY_ALL_PACKAGES.
 */
internal fun findLaunchableApp(
    packageManager: PackageManager,
    requestedName: String
): AppLaunchLookup {
    val target = normalizeAppName(requestedName)
        .removeSuffix(" app")
        .trim()
    if (target.isBlank()) return AppLaunchLookup.NotFound

    // Some OEM launchers expose a translated or shortened label. Resolve
    // well-known aliases by package first, while still respecting Android
    // package visibility (each package must be declared in <queries>).
    val knownPackages = mapOf(
        "audiomack" to "com.audiomack",
        "audiomack music" to "com.audiomack"
    )
    knownPackages[target]?.let { packageName ->
        try {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                val appInfo = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    packageManager.getApplicationInfo(
                        packageName,
                        PackageManager.ApplicationInfoFlags.of(0L)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getApplicationInfo(packageName, 0)
                }
                return AppLaunchLookup.Found(
                    LaunchableApp(appInfo.loadLabel(packageManager).toString(), packageName)
                )
            }
        } catch (_: PackageManager.NameNotFoundException) {
            // Continue through the normal visible-launcher lookup.
        } catch (_: SecurityException) {
            // Package visibility or OEM policy prevented the direct lookup.
        }
    }

    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (android.os.Build.VERSION.SDK_INT >= 33) {
        packageManager.queryIntentActivities(
            launcherIntent,
            PackageManager.ResolveInfoFlags.of(0L)
        )
    } else {
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(launcherIntent, 0)
    }

    val apps = resolved
        .mapNotNull { info ->
            val activity = info.activityInfo ?: return@mapNotNull null
            if (activity.packageName == "com.chronodisrup.zoi") return@mapNotNull null
            val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
            if (label.isBlank()) return@mapNotNull null
            LaunchableApp(label, activity.packageName)
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale.ROOT) }

    val exact = apps.filter { normalizeAppName(it.label) == target }
    if (exact.size == 1) return AppLaunchLookup.Found(exact.first())
    if (exact.size > 1) return AppLaunchLookup.Ambiguous(exact)

    // Support natural variants such as "Google Maps" when the launcher
    // label is simply "Maps", while refusing to guess between close matches.
    val partial = apps.filter { app ->
        val label = normalizeAppName(app.label)
        label.startsWith(target) ||
            (label.length >= 4 && target.endsWith(" $label"))
    }
    return when (partial.size) {
        0 -> AppLaunchLookup.NotFound
        1 -> AppLaunchLookup.Found(partial.first())
        else -> AppLaunchLookup.Ambiguous(partial.take(5))
    }
}

private fun normalizeAppName(value: String): String =
    value.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
