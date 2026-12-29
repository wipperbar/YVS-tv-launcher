// === [БЛОК 1: ПОГОДА, СКОРОСТЬ СЕТИ, ОЧИСТКА RAM, ОБОИ И ОБНОВЛЕНИЕ С GITHUB] ===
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

    // По умолчанию установлены Барановичи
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

    // Поиск координат города по названию (Open-Meteo Geocoding)
    suspend fun searchCityAndSave(context: Context, query: String): WeatherData? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = URL("https://open-meteo.com")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            val text = conn.inputStream.bufferedReader().readText()
            val results = JSONObject(text).optJSONArray("results") ?: return@withContext null
            if (results.length() > 0) {
                val first = results.getJSONObject(0)
                val name = first.getString("name")
                val lat = first.getDouble("latitude")
                val lon = first.getDouble("longitude")
                saveCity(context, name, lat, lon)
                return@withContext fetchWeather(context)
            }
        } catch (_: Exception) {
        }
        return@withContext null
    }

    // Получение текущей температуры (Open-Meteo без ключа API)
    suspend fun fetchWeather(context: Context): WeatherData? = withContext(Dispatchers.IO) {
        try {
            val (city, lat, lon) = getSavedCity(context)
            val url = URL("https://open-meteo.com")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            val text = conn.inputStream.bufferedReader().readText()
            val current = JSONObject(text).getJSONObject("current_weather")
            val temp = current.getDouble("temperature").toInt()
            val code = current.getInt("weathercode")
            WeatherData(city = city, tempC = temp, code = code)
        } catch (_: Exception) {
            null
        }
    }

    // Живая скорость скачивания/отдачи сети (КБ/с или МБ/с)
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

    // Свободная оперативная память (RAM) в %
    fun getFreeRamPercent(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return ((memInfo.availMem.toDouble() / memInfo.totalMem.toDouble()) * 100).toInt()
    }

    // Очистка фоновых процессов (RAM)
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

    // Обои (сохранение локальной копии выбранного изображения)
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

    // Настройка логина GitHub для автообновления
    fun getGithubUser(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GITHUB_USER, "") ?: ""
    }

    fun saveGithubUser(context: Context, username: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GITHUB_USER, username.trim())
            .apply()
    }

    // Проверка последнего релиза в репозитории YVS-tv-launcher
    suspend fun checkGitHubUpdate(username: String): GitHubReleaseInfo? = withContext(Dispatchers.IO) {
        if (username.isBlank()) return@withContext null
        try {
            val url = URL("https://github.com{username.trim()}/YVS-tv-launcher/releases/latest")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
            conn.connectTimeout = 6000
            conn.readTimeout = 6000
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val tag = json.getString("tag_name") // например v1.0.12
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

    // Скачивание и запуск установки нового APK
    suspend fun downloadAndInstallApk(context: Context, apkUrl: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = File(context.cacheDir, "update_launcher.apk")
            if (file.exists()) file.delete()

            val url = URL(apkUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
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
}
// === [КОНЕЦ БЛОКА 1] ===
