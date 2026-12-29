// === [БЛОК 1: РЕПОЗИТОРИЙ ПРИЛОЖЕНИЙ, ЛЕНТЫ WEBOS И ВЕРХНЕГО ИЗБРАННОГО] ===
package com.yvs.tvlauncher

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings

data class AppItem(
    val name: String,
    val packageName: String,
    val icon: Drawable
)

object AppRepository {
    private const val PREFS_NAME = "yvs_launcher_prefs"
    private const val KEY_DOCK_ORDER = "favorite_packages_ordered"
    private const val KEY_TOP_FAVORITES = "top_favorites_ordered"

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

    fun getDockPackages(context: Context, allApps: List<AppItem>): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedString = prefs.getString(KEY_DOCK_ORDER, null)
        if (savedString != null) {
            return if (savedString.isEmpty()) emptyList() else savedString.split(",")
        }
        return allApps.take(8).map { it.packageName }
    }

    fun getTopFavoritePackages(context: Context, allApps: List<AppItem>): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedString = prefs.getString(KEY_TOP_FAVORITES, null)
        if (savedString != null) {
            return if (savedString.isEmpty()) emptyList() else savedString.split(",")
        }
        return allApps.take(4).map { it.packageName }
    }

    private fun saveList(context: Context, key: String, list: List<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, list.joinToString(","))
            .apply()
    }

    fun toggleDockApp(context: Context, packageName: String, currentList: List<String>): List<String> {
        val updated = currentList.toMutableList()
        if (updated.contains(packageName)) updated.remove(packageName) else updated.add(packageName)
        saveList(context, KEY_DOCK_ORDER, updated)
        return updated
    }

    fun toggleTopFavorite(context: Context, packageName: String, currentList: List<String>): List<String> {
        val updated = currentList.toMutableList()
        if (updated.contains(packageName)) updated.remove(packageName) else updated.add(packageName)
        saveList(context, KEY_TOP_FAVORITES, updated)
        return updated
    }

    fun moveDockApp(context: Context, packageName: String, direction: Int, currentList: List<String>): List<String> {
        return moveInList(context, KEY_DOCK_ORDER, packageName, direction, currentList)
    }

    fun moveTopFavorite(context: Context, packageName: String, direction: Int, currentList: List<String>): List<String> {
        return moveInList(context, KEY_TOP_FAVORITES, packageName, direction, currentList)
    }

    private fun moveInList(context: Context, key: String, packageName: String, direction: Int, currentList: List<String>): List<String> {
        val updated = currentList.toMutableList()
        val index = updated.indexOf(packageName)
        val newIndex = index + direction
        if (index != -1 && newIndex in updated.indices) {
            val item = updated.removeAt(index)
            updated.add(newIndex, item)
            saveList(context, key, updated)
        }
        return updated
    }

    fun launchApp(context: Context, packageName: String) {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
        intent?.let { context.startActivity(it) }
    }

    fun openAppSettings(context: Context, packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        context.startActivity(intent)
    }
}
// === [КОНЕЦ БЛОКА 1] ===
