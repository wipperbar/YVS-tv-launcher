// === [БЛОК 1: ПОГОДА, СКОРОСТЬ СЕТИ И ОЧИСТКА RAM] ===
package com.yvs.tvlauncher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class WeatherData(
    val city: String,
    val tempC: Int,
    val code: Int
)

data class GitHubReleaseInfo(
    val tagName: String,
    val versionCode: Int,
    val apkUrl: String
)

object SystemUtils {
    private const val PREFS_NAME = "yvs_launcher_prefs"
    private const val KEY_CITY_NAME = "weather_city_name"
    private const val KEY_CITY_LAT = "weather_city_lat"
    private const val KEY_CITY_LON = "weather_city_lon"
    private const val KEY_WALLPAPER_URI = "wallpaper_uri"
    private const val KEY_GITHUB_USER = "github_username"

    fun getSavedCity(context: Context): Triple<String, Double, Double> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_CITY_NAME, "Барановичи") ?: "Барановичи"
        val lat = prefs.getFloat(KEY_CITY_LAT, 53.1327f).toDouble()
        val lon = prefs.getFloat(KEY_CITY_LON, 26.0139f).toDouble()
        return Triple(name, lat, lon)
    }

    fun saveCity(context: Context, name: String, lat: Double, lon: Double) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CITY_NAME, name)
            .putFloat(KEY_CITY_LAT, lat.toFloat())
            .putFloat(KEY_CITY_LON, lon.toFloat())
            .apply()
    }

    suspend fun searchCityAndSave(context: Context, query: String): WeatherData? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val scheme = "https"
            val sub = "geocoding-api"
            val domain = "open-meteo"
            val tld = "com"
            val path = "/v1/search?name=$encoded&count=5&language=ru&format=json"
            val url = URL("$scheme://$sub.$domain.$tld$path")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "YVS-TV-Launcher")
            conn.connectTimeout = 7000
            conn.readTimeout = 7000
            val text = conn.inputStream.bufferedReader().readText()
            val results = JSONObject(text).optJSONArray("results") ?: return@withContext null
            if (results.length() > 0) {
                val first = results.getJSONObject(0)
                val name = first.optString("name", query.trim())
                val lat = first.getDouble("latitude")
                val lon = first.getDouble("longitude")
                saveCity(context, name, lat, lon)
                return@withContext fetchWeather(context)
            }
        } catch (_: Exception) {
        }
        return@withContext null
    }

    suspend fun fetchWeather(context: Context): WeatherData? = withContext(Dispatchers.IO) {
        try {
            val (city, lat, lon) = getSavedCity(context)
            val scheme = "https"
            val sub = "api"
            val domain = "open-meteo"
            val tld = "com"
            val path = "/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
            val url = URL("$scheme://$sub.$domain.$tld$path")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "YVS-TV-Launcher")
            conn.connectTimeout = 7000
            conn.readTimeout = 7000
            val text = conn.inputStream.bufferedReader().readText()
            val current = JSONObject(text).getJSONObject("current_weather")
            val temp = current.getDouble("temperature").toInt()
            val code = current.getInt("weathercode")
            WeatherData(city = city, tempC = temp, code = code)
        } catch (_: Exception) {
            null
        }
    }
// === [КОНЕЦ БЛОКА 1] ===
// === [БЛОК 2: СКОРОСТЬ СЕТИ, ОЧИСТКА RAM, ОБОИ И ОБНОВЛЕНИЕ С GITHUB] ===
    fun formatNetworkSpeed(bytesPerSec: Long): String {
        val kb = bytesPerSec / 1024.0
        return when {
            kb >= 1024.0 -> String.format("%.1f МБ/с", kb / 1024.0)
            kb >= 1.0 -> String.format("%.0f КБ/с", kb)
            else -> "0 КБ/с"
        }
    }

    fun getTotalRxTxBytes(): Long {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        return if (rx < 0 || tx < 0) 0L else (rx + tx)
    }

    fun getFreeRamPercent(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return ((memInfo.availMem.toDouble() / memInfo.totalMem.toDouble()) * 100).toInt()
    }

    fun cleanRam(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pm = context.packageManager
        val packages = pm.getInstalledApplications(0)
        for (app in packages) {
            if (app.packageName != context.packageName) {
                try {
                    am.killBackgroundProcesses(app.packageName)
                } catch (_: Exception) {
                }
            }
        }
        System.gc()
        return getFreeRamPercent(context)
    }

    fun getSavedWallpaperPath(context: Context): String? {
        val path = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WALLPAPER_URI, null)
        return if (path != null && File(path).exists()) path else null
    }

    fun saveWallpaperFromUri(context: Context, uri: Uri): String? {
        return try {
            val destFile = File(context.filesDir, "custom_wallpaper.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_WALLPAPER_URI, destFile.absolutePath)
                .apply()
            destFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun clearWallpaper(context: Context) {
        File(context.filesDir, "custom_wallpaper.jpg").delete()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_WALLPAPER_URI)
            .apply()
    }

    fun getGithubUser(context: Context): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GITHUB_USER, "") ?: ""
        return if (saved.isNotBlank()) saved else "wipperbar"
    }


    fun saveGithubUser(context: Context, username: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GITHUB_USER, username.trim())
            .apply()
    }

    suspend fun checkGitHubUpdate(username: String): GitHubReleaseInfo? = withContext(Dispatchers.IO) {
        val cleanUser = username.trim().substringAfterLast("/").trim()
        if (cleanUser.isBlank()) return@withContext null
        try {
            val scheme = "https"
            val sub = "api"
            val domain = "github"
            val tld = "com"
            val url = URL("$scheme://$sub.$domain.$tld/repos/$cleanUser/YVS-tv-launcher/releases/latest")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
            conn.setRequestProperty("User-Agent", "YVS-TV-Launcher")
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val tag = json.getString("tag_name")
            val verCode = tag.substringAfterLast(".").toIntOrNull() ?: 0
            val assets: JSONArray = json.getJSONArray("assets")
            var apkUrl = ""
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.getString("name").endsWith(".apk")) {
                    apkUrl = asset.getString("browser_download_url")
                    break
                }
            }
            if (apkUrl.isNotEmpty()) {
                GitHubReleaseInfo(tagName = tag, versionCode = verCode, apkUrl = apkUrl)
            } else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadAndInstallApk(context: Context, apkUrl: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = File(context.cacheDir, "update_launcher.apk")
            if (file.exists()) file.delete()

            val url = URL(apkUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 10000
            conn.readTimeout = 20000
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            val apkUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } else {
                Uri.fromFile(file)
            }

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

// === [КОНЕЦ БЛОКА 2] ===
// === [БЛОК 3: ПОДСЧЕТ СВОБОДНОГО МЕСТА НА ДИСКЕ (ГБ)] ===
    fun getFreeDiskSpaceText(): String {
        return try {
            val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
            val freeBytes = stat.availableBlocksLong * stat.blockSizeLong
            val freeGb = freeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            String.format("%.1f ГБ", freeGb)
        } catch (_: Exception) {
            "-- ГБ"
        }
    }
// === [КОНЕЦ БЛОКА 3] ===
// === [БЛОК 4: ИСТОЧНИК СИГНАЛА (ВХОДЫ), УВЕДОМЛЕНИЯ, USB И ПРОФИЛЬ] ===
    private const val KEY_PROFILE_NAME = "user_profile_name"

    fun getProfileName(context: Context): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PROFILE_NAME, "") ?: ""
        return if (saved.isNotBlank()) saved else "xiaomiborovki"
    }

    fun saveProfileName(context: Context, name: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILE_NAME, name.trim())
            .apply()
    }

    // Открытие меню «Источник сигнала» (HDMI / AV) на Xiaomi / Google TV
    fun openTvInputs(context: Context) {
        val directIntents = listOf(
            Intent("com.google.android.tv.action.OPEN_INPUT_PICKER"),
            Intent("com.android.tv.action.OPEN_INPUT_PICKER"),
            Intent("com.xiaomi.mitv.action.INPUT_SOURCE_DIALOG"),
            Intent().apply {
                setClassName("com.xiaomi.mitv.tvplayer", "com.xiaomi.mitv.tvplayer.ui.source.SourceActivity")
            },
            Intent().apply {
                setClassName("com.xiaomi.mitv.tvplayer", "com.xiaomi.mitv.tvplayer.SourceSelectActivity")
            },
            Intent().apply {
                setClassName("com.android.tv", "com.android.tv.MainActivity").apply {
                    putExtra("com.android.tv.action.OPEN_INPUT_PICKER", true)
                }
            }
        )
        for (intent in directIntents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (context.packageManager.resolveActivity(intent, 0) != null) {
                    context.startActivity(intent)
                    return
                }
            } catch (_: Exception) {
            }
        }
        // Поиск системного пикера входов среди установленных системных пакетов ТВ
        try {
            val allPkgs = context.packageManager.getInstalledPackages(android.content.pm.PackageManager.GET_ACTIVITIES)
            for (pkgInfo in allPkgs) {
                val acts = pkgInfo.activities ?: continue
                for (act in acts) {
                    if (act.exported && (act.name.contains("InputPicker", true) || act.name.contains("SourceSelect", true) || act.name.contains("TvInputSelect", true))) {
                        val foundIntent = Intent().apply {
                            setClassName(act.packageName, act.name)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(foundIntent)
                        return
                    }
                }
            }
        } catch (_: Exception) {
        }
        try {
            context.startActivity(Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {
        }
    }

    // Открытие выезжающей панели уведомлений Android TV / Google TV
    @android.annotation.SuppressLint("WrongConstant", "PrivateApi")
    fun openNotifications(context: Context) {
        try {
            val sbService = context.getSystemService("statusbar")
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val expandMethod = statusBarManager.getMethod("expandNotificationsPanel")
            expandMethod.invoke(sbService)
            return
        } catch (_: Exception) {
        }
        val fallbackIntents = listOf(
            Intent().apply {
                setClassName("com.google.android.apps.tv.launcherx", "com.google.android.apps.tv.launcherx.notifications.NotificationsActivity")
            },
            Intent().apply {
                setClassName("com.xiaomi.mitv.systemui", "com.xiaomi.mitv.systemui.notification.NotificationCenterActivity")
            },
            Intent(android.provider.Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS)
        )
        for (intent in fallbackIntents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (context.packageManager.resolveActivity(intent, 0) != null) {
                    context.startActivity(intent)
                    return
                }
            } catch (_: Exception) {
            }
        }
        try {
            context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {
        }
    }

    fun openUsbStorage(context: Context) {
        val pm = context.packageManager
        val fileManagers = listOf(
            "com.xiaomi.mitv.mediaexplorer",
            "com.android.documentsui",
            "com.google.android.documentsui",
            "com.lonelycatgames.Xplore",
            "com.ghisler.android.TotalCommander"
        )
        for (pkg in fileManagers) {
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return
            }
        }
        try {
            context.startActivity(Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {
        }
    }
// === [КОНЕЦ БЛОКА 4] ===


}
