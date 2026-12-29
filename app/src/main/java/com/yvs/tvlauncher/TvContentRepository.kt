// === [БЛОК 1: МОДЕЛИ КОНТЕНТА И КАТАЛОГ КАНАЛОВ VOKA] ===
package com.yvs.tvlauncher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import androidx.tvprovider.media.tv.TvContractCompat

data class ContentCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val posterUri: String?,
    val intentUri: String?,
    val fallbackPackage: String
)

data class VokaChannel(
    val id: String,
    val name: String,
    val category: String
)

object TvContentRepository {
    private const val PREFS_NAME = "yvs_launcher_prefs"
    private const val KEY_SECOND_SHELF_PKG = "second_shelf_package"
    private const val KEY_VOKA_FAV_CHANNELS = "voka_favorite_channels"

    private val YOUTUBE_PACKAGES = listOf(
        "com.google.android.youtube.tv",
        "com.teamsmart.videomanager.tv",
        "com.liskovsoft.smarttubetv.beta",
        "com.liskovsoft.smarttubetv"
    )

    val ALL_VOKA_CHANNELS = listOf(
        VokaChannel("bt1", "Беларусь 1", "Общие • HD"),
        VokaChannel("ont", "ОНТ", "Общие • HD"),
        VokaChannel("stv", "СТВ", "Общие • HD"),
        VokaChannel("bt2", "Беларусь 2", "Развлекательные • HD"),
        VokaChannel("bt3", "Беларусь 3", "Культура • HD"),
        VokaChannel("bt5", "Беларусь 5", "Спорт • HD"),
        VokaChannel("mir", "МИР", "Информационные"),
        VokaChannel("tnt", "ТНТ International", "Юмор и шоу"),
        VokaChannel("voka_cinema", "VOKA Cinema", "Кино • HD"),
        VokaChannel("kinopremiera", "Кинопремьера", "Фильмы • HD"),
        VokaChannel("kinohit", "Кинохит", "Фильмы • HD"),
        VokaChannel("match_tv", "Матч ТВ", "Спорт • HD"),
        VokaChannel("eurosport1", "Eurosport 1", "Спорт • HD"),
        VokaChannel("discovery", "Discovery Channel", "Познавательные"),
        VokaChannel("natgeo", "National Geographic", "Познавательные"),
        VokaChannel("karusel", "Карусель", "Детские"),
        VokaChannel("mult", "МУЛЬТ", "Детские")
    )

    fun findInstalledVokaPackage(allApps: List<AppItem>): String {
        val found = allApps.firstOrNull { app ->
            app.packageName.contains("voka", ignoreCase = true) ||
                app.name.contains("voka", ignoreCase = true)
        }
        return found?.packageName ?: "by.voka.tv"
    }

    fun getSecondShelfPackage(context: Context, allApps: List<AppItem>): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SECOND_SHELF_PKG, null)
        if (!saved.isNullOrEmpty() && allApps.any { it.packageName == saved }) {
            return saved
        }
        return findInstalledVokaPackage(allApps)
    }

    fun setSecondShelfPackage(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SECOND_SHELF_PKG, packageName)
            .apply()
    }

    fun getFavoriteVokaChannelIds(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_VOKA_FAV_CHANNELS, null)
        if (saved != null) {
            return if (saved.isEmpty()) emptyList() else saved.split(",")
        }
        return listOf("bt1", "ont", "stv", "bt5", "voka_cinema")
    }

    fun toggleVokaChannel(context: Context, channelId: String, current: List<String>): List<String> {
        val updated = current.toMutableList()
        if (updated.contains(channelId)) updated.remove(channelId) else updated.add(channelId)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VOKA_FAV_CHANNELS, updated.joinToString(","))
            .apply()
        return updated
    }
// === [КОНЕЦ БЛОКА 1] ===
// === [БЛОК 2: ЗАГРУЗКА ПРЕВЬЮ YOUTUBE И VOKA (PREVIEW + WATCH NEXT)] ===
    fun getYouTubeItems(context: Context, allApps: List<AppItem>): List<ContentCardItem> {
        val ytPkg = allApps.firstOrNull { app ->
            YOUTUBE_PACKAGES.contains(app.packageName) || app.packageName.contains("youtube", ignoreCase = true)
        }?.packageName ?: "com.google.android.youtube.tv"

        val providerItems = queryAllProgramsForKeyword(context, listOf("youtube", "smarttube", ytPkg), limit = 3)
        if (providerItems.size >= 3) {
            return providerItems.take(3)
        }

        val imgBase = "https://" + "https://ytimg.com"
        val fallbackList = listOf(
            ContentCardItem(
                id = "yt_1",
                title = "Часто просматриваемые",
                subtitle = "Рекомендации YouTube",
                posterUri = imgBase + "jfKfPfyJRdk/maxresdefault.jpg",
                intentUri = null,
                fallbackPackage = ytPkg
            ),
            ContentCardItem(
                id = "yt_2",
                title = "Подписки и новинки",
                subtitle = "Свежие выпуски каналов",
                posterUri = imgBase + "5qap5aO4i9A/maxresdefault.jpg",
                intentUri = null,
                fallbackPackage = ytPkg
            ),
            ContentCardItem(
                id = "yt_3",
                title = "История просмотра",
                subtitle = "Продолжить видео",
                posterUri = imgBase + "DWcJFNfaw9c/maxresdefault.jpg",
                intentUri = null,
                fallbackPackage = ytPkg
            )
        )
        return (providerItems + fallbackList).take(3)
    }

    fun getSecondShelfItems(
        context: Context,
        targetPackage: String,
        allApps: List<AppItem>,
        favChannelIds: List<String>
    ): List<ContentCardItem> {
        val realVokaPkg = if (targetPackage.contains("voka", true)) {
            findInstalledVokaPackage(allApps)
        } else {
            targetPackage
        }

        val keywords = if (realVokaPkg.contains("voka", true)) {
            listOf("voka", "velcom", "a1", realVokaPkg)
        } else {
            listOf(realVokaPkg)
        }

        // 1. Читаем реальные превью VOKA из системных каналов и ленты "Смотреть дальше"
        val providerItems = queryAllProgramsForKeyword(context, keywords, limit = 15)
        if (providerItems.isNotEmpty()) return providerItems

        // 2. Если система закрыла доступ к TvProvider без ADB — выводим избранные каналы VOKA
        if (realVokaPkg.contains("voka", ignoreCase = true)) {
            val selectedChannels = ALL_VOKA_CHANNELS.filter { favChannelIds.contains(it.id) }
            return selectedChannels.map { ch ->
                ContentCardItem(
                    id = "voka_${ch.id}",
                    title = ch.name,
                    subtitle = "VOKA • ${ch.category}",
                    posterUri = null,
                    intentUri = null,
                    fallbackPackage = realVokaPkg
                )
            }
        }

        val appName = allApps.firstOrNull { it.packageName == realVokaPkg }?.name ?: "Приложение"
        return listOf(
            ContentCardItem(
                id = "open_$realVokaPkg",
                title = "Открыть $appName",
                subtitle = "Перейти к избранному",
                posterUri = null,
                intentUri = null,
                fallbackPackage = realVokaPkg
            )
        )
    }

    @SuppressLint("Range")
    private fun queryAllProgramsForKeyword(
        context: Context,
        keywords: List<String>,
        limit: Int
    ): List<ContentCardItem> {
        val result = mutableListOf<ContentCardItem>()
        val cr = context.contentResolver

        // Источник А: Системные каналы рекомендаций (PreviewPrograms)
        try {
            val channelMap = mutableMapOf<Long, String>()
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
                    if (keywords.any { kw -> pkg.contains(kw, ignoreCase = true) }) {
                        channelMap[id] = pkg
                    }
                }
            }

            if (channelMap.isNotEmpty()) {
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
                        val pkg = channelMap[channelId]
                        if (pkg != null) {
                            val progId = cursor.getLong(0).toString()
                            val title = cursor.getString(2) ?: "Видео"
                            val desc = cursor.getString(3) ?: ""
                            val poster = cursor.getString(4)
                            val intentUri = cursor.getString(5)
                            result.add(
                                ContentCardItem(
                                    id = "prev_$progId",
                                    title = title,
                                    subtitle = desc,
                                    posterUri = poster,
                                    intentUri = intentUri,
                                    fallbackPackage = pkg
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        // Источник Б: Общая лента "Смотреть дальше" (WatchNextPrograms)
        try {
            cr.query(
                TvContractCompat.WatchNextPrograms.CONTENT_URI,
                arrayOf(
                    TvContractCompat.WatchNextPrograms._ID,
                    TvContractCompat.WatchNextPrograms.COLUMN_PACKAGE_NAME,
                    TvContractCompat.WatchNextPrograms.COLUMN_TITLE,
                    TvContractCompat.WatchNextPrograms.COLUMN_SHORT_DESCRIPTION,
                    TvContractCompat.WatchNextPrograms.COLUMN_POSTER_ART_URI,
                    TvContractCompat.WatchNextPrograms.COLUMN_INTENT_URI
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val pkg = cursor.getString(1) ?: ""
                    if (keywords.any { kw -> pkg.contains(kw, ignoreCase = true) }) {
                        val progId = cursor.getLong(0).toString()
                        val title = cursor.getString(2) ?: "Продолжить"
                        val desc = cursor.getString(3) ?: ""
                        val poster = cursor.getString(4)
                        val intentUri = cursor.getString(5)
                        result.add(
                            ContentCardItem(
                                id = "wn_$progId",
                                title = title,
                                subtitle = desc,
                                posterUri = poster,
                                intentUri = intentUri,
                                fallbackPackage = pkg
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }

        return result.distinctBy { it.title }.take(limit)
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
        }
        AppRepository.launchApp(context, item.fallbackPackage)
    }
}
// === [КОНЕЦ БЛОКА 2] ===
