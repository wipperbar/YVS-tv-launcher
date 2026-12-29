// === [БЛОК 1: РЕПОЗИТОРИЙ КОНТЕНТА YOUTUBE И VOKA (КАНАЛЫ РЕКОМЕНДАЦИЙ)] ===
package com.yvs.tvlauncher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.tvprovider.media.tv.TvContractCompat

data class ContentCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val posterUri: String?,
    val intentUri: String?,
    val fallbackPackage: String
)

object TvContentRepository {
    private const val PREFS_NAME = "yvs_launcher_prefs"
    private const val KEY_SECOND_SHELF_PKG = "second_shelf_package"

    // Пакеты YouTube и популярных клиентов для Android TV
    private val YOUTUBE_PACKAGES = listOf(
        "com.google.android.youtube.tv",
        "com.teamsmart.videomanager.tv",
        "com.liskovsoft.smarttubetv.beta",
        "com.liskovsoft.smarttubetv"
    )

    // Пакеты VOKA для Android TV / Android
    private val VOKA_PACKAGES = listOf(
        "by.voka.tv",
        "com.velcom.voka",
        "by.a1.voka"
    )

    fun getSecondShelfPackage(context: Context, allApps: List<AppItem>): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SECOND_SHELF_PKG, null)
        if (!saved.isNullOrEmpty()) return saved

        // По умолчанию ищем установленный VOKA
        val installedVoka = allApps.firstOrNull { app ->
            VOKA_PACKAGES.any { app.packageName.contains("voka", ignoreCase = true) || app.packageName == it }
        }
        return installedVoka?.packageName ?: "by.voka.tv"
    }

    fun setSecondShelfPackage(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SECOND_SHELF_PKG, packageName)
            .apply()
    }

    fun getYouTubeItems(context: Context, allApps: List<AppItem>): List<ContentCardItem> {
        val ytPkg = allApps.firstOrNull { app ->
            YOUTUBE_PACKAGES.contains(app.packageName) || app.packageName.contains("youtube", ignoreCase = true)
        }?.packageName ?: "com.google.android.youtube.tv"

        val items = mutableListOf<ContentCardItem>()

        // 1. Читаем каналы рекомендаций и "Смотреть дальше" из YouTube через TvProvider
        items.addAll(queryProviderPrograms(context, listOf(ytPkg)))

        // 2. Если система не отдала карточки (или YouTube еще не создал канал), добавляем быстрые разделы YouTube
        if (items.isEmpty()) {
            items.addAll(
                listOf(
                    ContentCardItem("yt_home", "Главная YouTube", "Часто просматриваемые", null, "https://youtube.com", ytPkg),
                    ContentCardItem("yt_subs", "Подписки", "Новые видео каналов", null, "https://youtube.com", ytPkg),
                    ContentCardItem("yt_history", "История просмотра", "Продолжить просмотр", null, "https://youtube.com", ytPkg),
                    ContentCardItem("yt_music", "YouTube Музыка", "Клипы и эфиры", null, "https://youtube.com", ytPkg),
                    ContentCardItem("yt_trends", "В тренде", "Популярное сейчас", null, "https://youtube.com", ytPkg)
                )
            )
        }
        return items
    }

    fun getSecondShelfItems(context: Context, targetPackage: String): List<ContentCardItem> {
        val items = mutableListOf<ContentCardItem>()

        // 1. Читаем каналы рекомендаций / избранного из VOKA (или выбранного приложения)
        items.addAll(queryProviderPrograms(context, listOf(targetPackage)))

        // 2. Если VOKA еще не опубликовала карточки в системный канал, добавляем быстрые разделы VOKA
        if (items.isEmpty()) {
            if (targetPackage.contains("voka", ignoreCase = true)) {
                items.addAll(
                    listOf(
                        ContentCardItem("voka_tv", "ТВ-каналы VOKA", "Прямой эфир и архив", null, null, targetPackage),
                        ContentCardItem("voka_fav", "Моё избранное", "Сохраненные фильмы и каналы", null, null, targetPackage),
                        ContentCardItem("voka_movies", "Фильмы и сериалы", "Подборки VOKA", null, null, targetPackage),
                        ContentCardItem("voka_sport", "Спорт", "Трансляции в эфире", null, null, targetPackage)
                    )
                )
            } else {
                items.add(
                    ContentCardItem("app_open", "Открыть приложение", "Перейти к избранному", null, null, targetPackage)
                )
            }
        }
        return items
    }

    @SuppressLint("Range")
    private fun queryProviderPrograms(context: Context, targetPackages: List<String>): List<ContentCardItem> {
        val result = mutableListOf<ContentCardItem>()
        try {
            val cr = context.contentResolver
            // Находим ID каналов, принадлежащих целевым пакетам
            val channelIds = mutableSetOf<Long>()
            cr.query(
                TvContractCompat.Channels.CONTENT_URI,
                arrayOf(TvContractCompat.Channels._ID, TvContractCompat.Channels.COLUMN_PACKAGE_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val pkg = cursor.getString(1) ?: ""
                    if (targetPackages.any { pkg.equals(it, ignoreCase = true) }) {
                        channelIds.add(id)
                    }
                }
            }

            // Читаем программы (видео / фильмы) из найденных каналов
            if (channelIds.isNotEmpty()) {
                cr.query(
                    TvContractCompat.PreviewPrograms.CONTENT_URI,
                    arrayOf(
                        TvContractCompat.PreviewPrograms._ID,
                        TvContractCompat.PreviewPrograms.COLUMN_CHANNEL_ID,
                        TvContractCompat.PreviewPrograms.COLUMN_TITLE,
                        TvContractCompat.PreviewPrograms.COLUMN_SHORT_DESCRIPTION,
                        TvContractCompat.PreviewPrograms.COLUMN_POSTER_ART_URI,
                        TvContractCompat.PreviewPrograms.COLUMN_INTENT_URI
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val channelId = cursor.getLong(1)
                        if (channelIds.contains(channelId)) {
                            val progId = cursor.getLong(0).toString()
                            val title = cursor.getString(2) ?: "Без названия"
                            val desc = cursor.getString(3) ?: ""
                            val poster = cursor.getString(4)
                            val intentUri = cursor.getString(5)
                            result.add(
                                ContentCardItem(
                                    id = "prog_$progId",
                                    title = title,
                                    subtitle = desc,
                                    posterUri = poster,
                                    intentUri = intentUri,
                                    fallbackPackage = targetPackages.first()
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Если система ограничила доступ к TvProvider без ADB, сработает запасной список
        }
        return result.take(15)
    }

    fun openContentItem(context: Context, item: ContentCardItem) {
        try {
            if (!item.intentUri.isNullOrEmpty()) {
                val intent = Intent.parseUri(item.intentUri, Intent.URI_INTENT_SCHEME).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            }
        } catch (_: Exception) {
            // Если прямая URI-ссылка не сработала — открываем само приложение
        }
        AppRepository.launchApp(context, item.fallbackPackage)
    }
}
// === [КОНЕЦ БЛОКА 1] ===
