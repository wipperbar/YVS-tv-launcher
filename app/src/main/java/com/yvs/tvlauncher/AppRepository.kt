// === [БЛОК 1: РЕПОЗИТОРИЙ ПРИЛОЖЕНИЙ И ИЗБРАННОГО] ===
package com.yvs.tvlauncher

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class AppItem(
    val name: String,
    val packageName: String,
    val icon: Drawable
)

object AppRepository {
    private const val PREFS_NAME = "yvs_launcher_prefs"
    private const val KEY_FAVORITES = "favorite_packages"

    fun getInstalledApps(context: Context): List<AppItem> {
        val pm = context.packageManager
        val appsMap = mutableMapOf<String, AppItem>()

        val tvIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        pm.queryIntentActivities(tvIntent, 0).forEach { info ->
            val pkg = info.activityInfo.packageName
            if (pkg != context.packageName) {
                appsMap[pkg] = AppItem(
                    name = info.loadLabel(pm).toString(),
                    packageName = pkg,
                    icon = info.loadIcon(pm)
                )
            }
        }

        val mobileIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(mobileIntent, 0).forEach { info ->
            val pkg = info.activityInfo.packageName
            if (pkg != context.packageName && !appsMap.containsKey(pkg)) {
                appsMap[pkg] = AppItem(
                    name = info.loadLabel(pm).toString(),
                    packageName = pkg,
                    icon = info.loadIcon(pm)
                )
            }
        }

        return appsMap.values.sortedBy { it.name.lowercase() }
    }

    fun getFavoritePackages(context: Context, allApps: List<AppItem>): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_FAVORITES, null)
        return saved?.toList() ?: allApps.take(6).map { it.packageName }
    }

    fun toggleFavorite(context: Context, packageName: String, currentFavorites: List<String>): List<String> {
        val updated = currentFavorites.toMutableList()
        if (updated.contains(packageName)) {
            updated.remove(packageName)
        } else {
            updated.add(packageName)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_FAVORITES, updated.toSet())
            .apply()
        return updated
    }

    fun launchApp(context: Context, packageName: String) {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
        intent?.let { context.startActivity(it) }
    }
}
// === [КОНЕЦ БЛОКА 1] ===
