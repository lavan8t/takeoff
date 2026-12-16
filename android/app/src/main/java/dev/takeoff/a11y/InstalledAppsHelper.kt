package dev.takeoff.a11y

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import dev.takeoff.shared.apps.AppMatcher
import dev.takeoff.shared.apps.InstalledApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class AppLaunchOutcome(
    val success: Boolean,
    val matchedApp: InstalledApp?,
    val message: String,
    val suggestions: List<InstalledApp>,
)

object InstalledAppsHelper {
    private const val CACHE_TTL_MS = 60_000L

    @Volatile
    private var cachedApps: List<InstalledApp>? = null

    @Volatile
    private var cachedAtElapsedMs: Long = 0L

    fun warmCacheAsync(context: Context) {
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            queryLaunchableApps(appCtx, forceRefresh = true)
        }
    }

    fun queryLaunchableApps(context: Context, forceRefresh: Boolean = false): List<InstalledApp> {
        val now = SystemClock.elapsedRealtime()
        val current = cachedApps
        if (!forceRefresh && current != null && (now - cachedAtElapsedMs) < CACHE_TTL_MS) {
            return current
        }
        val pm = context.packageManager
        val seen = LinkedHashMap<String, InstalledApp>()

        fun collectFromIntent(intent: Intent) {
            val resolved: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }
            for (info in resolved) {
                val activityInfo = info.activityInfo ?: continue
                val pkg = activityInfo.packageName ?: continue
                val act = activityInfo.name.orEmpty()
                val key = "$pkg/$act"
                if (seen.containsKey(key)) continue
                val label = info.loadLabel(pm).toString().trim().ifEmpty {
                    runCatching {
                        pm.getApplicationLabel(activityInfo.applicationInfo).toString().trim()
                    }.getOrDefault(pkg)
                }
                seen[key] = InstalledApp(
                    packageName = pkg,
                    activityName = act,
                    label = label.ifEmpty { pkg },
                )
            }
        }

        collectFromIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER))
        collectFromIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_INFO))

        // Catch packages that expose a launch intent via non-standard categories or aliases.
        val knownPackages = seen.values.mapTo(HashSet()) { it.packageName }
        val installedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

        for (appInfo in installedApps) {
            val pkg = appInfo.packageName ?: continue
            if (pkg in knownPackages) continue
            val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: continue
            val act = launchIntent.component?.className.orEmpty()
            val label = runCatching {
                pm.getApplicationLabel(appInfo).toString().trim()
            }.getOrDefault(pkg).ifEmpty { pkg }
            seen["$pkg/$act"] = InstalledApp(
                packageName = pkg,
                activityName = act,
                label = label,
            )
            knownPackages += pkg
        }

        val sorted = seen.values.sortedBy { it.label.lowercase() }
        cachedApps = sorted
        cachedAtElapsedMs = SystemClock.elapsedRealtime()
        return sorted
    }

    fun launchByQuery(context: Context, rawQuery: String): AppLaunchOutcome {
        var apps = queryLaunchableApps(context)
        if (apps.isEmpty()) {
            apps = queryLaunchableApps(context, forceRefresh = true)
        }
        if (apps.isEmpty()) {
            return AppLaunchOutcome(
                success = false,
                matchedApp = null,
                message = "No launchable apps visible to Takeoff. Check permissions in Setup.",
                suggestions = emptyList(),
            )
        }

        var match = AppMatcher.match(rawQuery, apps)
        if (match.best == null && (SystemClock.elapsedRealtime() - cachedAtElapsedMs) > 5_000L) {
            apps = queryLaunchableApps(context, forceRefresh = true)
            match = AppMatcher.match(rawQuery, apps)
        }
        val target = match.best ?: return AppLaunchOutcome(
            success = false,
            matchedApp = null,
            message = "No installed app matched '$rawQuery'.",
            suggestions = match.suggestions,
        )

        val launched = launchApp(context, target)
        return if (launched.first) {
            AppLaunchOutcome(
                success = true,
                matchedApp = target,
                message = "Launched ${target.label} (${target.packageName})",
                suggestions = emptyList(),
            )
        } else {
            AppLaunchOutcome(
                success = false,
                matchedApp = target,
                message = "Found ${target.label} (${target.packageName}) but Android blocked launch: ${launched.second}. Enable Display over other apps and Background pop-up in Setup.",
                suggestions = match.suggestions,
            )
        }
    }

    private fun launchApp(context: Context, target: InstalledApp): Pair<Boolean, String> {
        val pm = context.packageManager
        val intents = buildList {
            if (target.activityName.isNotEmpty()) {
                add(
                    Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        component = ComponentName(target.packageName, target.activityName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    },
                )
            }
            pm.getLaunchIntentForPackage(target.packageName)?.let { fallback ->
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                add(fallback)
            }
        }

        var lastError = "No launch intent resolved"
        for (intent in intents) {
            val directAttempt = runCatching {
                context.startActivity(intent)
            }
            if (directAttempt.isSuccess) {
                return true to ""
            }
            lastError = directAttempt.exceptionOrNull()?.message ?: "startActivity failed"

            val pendingAttempt = runCatching {
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                val pi = PendingIntent.getActivity(
                    context,
                    target.packageName.hashCode(),
                    intent,
                    flags,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                    val options = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS,
                        )
                        .toBundle()
                    pi.send(context, 0, null, null, null, null, options)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    @Suppress("DEPRECATION")
                    val options = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                        )
                        .toBundle()
                    pi.send(context, 0, null, null, null, null, options)
                } else {
                    pi.send()
                }
            }
            if (pendingAttempt.isSuccess) {
                return true to ""
            }
            lastError = pendingAttempt.exceptionOrNull()?.message ?: lastError
        }
        return false to lastError
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            openAppDetailsSettings(context)
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val requestIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching { context.startActivity(requestIntent) }.isSuccess
        if (!launched) {
            openAppDetailsSettings(context)
        }
    }

    fun openOemBackgroundLaunchSettings(context: Context) {
        val miuiPermIntent = Intent().apply {
            setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.permissions.AppPermissionsEditorActivity",
            )
            putExtra("extra_pkgname", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val miuiAutostartIntent = Intent().apply {
            setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(miuiPermIntent) }.isSuccess ||
            runCatching { context.startActivity(miuiAutostartIntent) }.isSuccess
        if (!opened) {
            openAppDetailsSettings(context)
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(details)
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            openAppDetailsSettings(context)
        }
    }
}
