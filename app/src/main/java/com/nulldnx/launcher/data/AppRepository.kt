package com.nulldnx.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.nulldnx.launcher.model.AppInfo
import java.util.Locale

class AppRepository(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "null_launcher_prefs"
        private const val KEY_HIDDEN_PACKAGES = "hidden_packages"

        @Volatile
        private var cachedVisibleApps: List<AppInfo>? = null

        fun invalidateCache() {
            cachedVisibleApps = null
        }
    }

    fun getHiddenPackages(): Set<String> {
        return prefs.getStringSet(KEY_HIDDEN_PACKAGES, emptySet())?.toSet() ?: emptySet()
    }

    fun setHiddenPackages(packages: Set<String>) {
        prefs.edit().putStringSet(KEY_HIDDEN_PACKAGES, HashSet(packages)).commit()
        invalidateCache()
    }

    fun isAppHidden(packageName: String): Boolean {
        return getHiddenPackages().contains(packageName)
    }

    fun setAppHidden(packageName: String, hidden: Boolean) {
        val current = getHiddenPackages().toMutableSet()
        if (hidden) {
            current.add(packageName)
        } else {
            current.remove(packageName)
        }
        setHiddenPackages(current)
    }

    fun loadAllApps(): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = pm.queryIntentActivities(intent, 0)
        val hiddenSet = getHiddenPackages()
        val ownPackage = context.packageName

        val apps = mutableListOf<AppInfo>()
        for (ri in resolveInfos) {
            val pkg = ri.activityInfo.packageName
            if (pkg == ownPackage) continue // Skip launcher itself

            // Skip frozen / disabled activities or applications
            if (!ri.activityInfo.isEnabled || !ri.activityInfo.applicationInfo.enabled) continue

            val appEnabled = try {
                val setting = pm.getApplicationEnabledSetting(pkg)
                setting != PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
                setting != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER &&
                setting != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
            } catch (_: Exception) {
                true
            }
            if (!appEnabled) continue

            val name = ri.loadLabel(pm)?.toString() ?: pkg
            val icon = try {
                ri.loadIcon(pm)
            } catch (_: Exception) {
                null
            }

            apps.add(
                AppInfo(
                    packageName = pkg,
                    activityName = ri.activityInfo.name,
                    label = name,
                    icon = icon,
                    isHidden = hiddenSet.contains(pkg)
                )
            )
        }

        // Sort alphabetically case-insensitive
        apps.sortBy { it.label.lowercase(Locale.ROOT) }
        return apps
    }

    fun getVisibleApps(forceRefresh: Boolean = false): List<AppInfo> {
        val hiddenSet = getHiddenPackages()
        if (forceRefresh || cachedVisibleApps == null) {
            cachedVisibleApps = loadAllApps().filter { !it.isHidden && !hiddenSet.contains(it.packageName) }
        }
        return cachedVisibleApps?.filter { !it.isHidden && !hiddenSet.contains(it.packageName) } ?: emptyList()
    }

    fun invalidateCache() {
        Companion.invalidateCache()
    }

    fun getHiddenApps(): List<AppInfo> {
        return loadAllApps().filter { it.isHidden }
    }

    fun launchApp(context: Context, app: AppInfo): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(app.packageName, app.activityName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
