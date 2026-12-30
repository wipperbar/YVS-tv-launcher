// === [БЛОК 1: МОДЕЛИ КХЛ, 3 СЛОТА И ПАРСИНГ РЕАЛЬНЫХ МАТЧЕЙ] ===
package com.yvs.tvlauncher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class KhlMatch(
    val id: String,
    val dayLabel: String,
    val timeOrStatus: String,
    val isLive: Boolean,
    val isFinished: Boolean,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: String,
    val awayScore: String,
    val periodsInfo: String
)

data class KhlStandingRow(
    val rank: Int,
    val team: String,
    val games: Int,
    val wins: Int,
    val losses: Int,
    val goalsDiff: String,
    val points: Int,
    val isPlayoffZone: Boolean
)

data class KhlDashboardData(
    val matches: List<KhlMatch>,
    val westTable: List<KhlStandingRow>,
    val eastTable: List<KhlStandingRow>,
    val isError: Boolean = false
)

object KhlRepository {
    private const val PREFS_NAME = "yvs_launcher_prefs"
    private const val KEY_CUSTOM_SLOTS = "custom_grid_slots_3"

    fun getCustomSlots(context: Context): List<String?> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_SLOTS, "||") ?: "||"
        val parts = raw.split("|")
        return listOf(
            parts.getOrNull(0)?.takeIf { it.isNotBlank() },
            parts.getOrNull(1)?.takeIf { it.isNotBlank() },
            parts.getOrNull(2)?.takeIf { it.isNotBlank() }
        )
    }

    fun setCustomSlot(context: Context, index: Int, packageName: String?) {
        val current = getCustomSlots(context).toMutableList()
        if (index in 0..2) {
            current[index] = packageName
            val serialized = current.joinToString("|") { it ?: "" }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CUSTOM_SLOTS, serialized)
                .apply()
        }
    }

    private fun downloadPageHtml(path: String): String {
        val scheme = "https"
        val sub = "www"
        val domain = "sports"
        val tld = "ru"
        val url = URL("$scheme://$sub.$domain.$tld$path")
        val conn = url.openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
        conn.setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9")
        conn.connectTimeout = 9000
        conn.readTimeout = 9000
        return conn.inputStream.bufferedReader().readText()
    }

    suspend fun fetchKhlData(): KhlDashboardData = withContext(Dispatchers.IO) {
        val matches = parseMatchesFromHtml()
        val (west, east) = parseStandingsFromHtml()
        KhlDashboardData(
            matches = matches,
            westTable = west,
            eastTable = east,
            isError = matches.isEmpty() && west.isEmpty()
        )
    }

    private fun parseMatchesFromHtml(): List<KhlMatch> {
        val result = mutableListOf<KhlMatch>()
        try {
            val html = downloadPageHtml("/hockey/tournament/khl/calendar/")
            // Разбираем строки таблицы матчей на странице календаря sports.ru
            val trRegex = Regex("""<tr[^>]*>([\s\S]*?)</tr>""", RegexOption.IGNORE_CASE)
            val linkRegex = Regex("""<a[^>]*title="([^"]+)"[^>]*>""", RegexOption.IGNORE_CASE)
            val scoreRegex = Regex("""<b>\s*(\d+)\s*:\s*(\d+)\s*</b>""", RegexOption.IGNORE_CASE)
            val timeRegex = Regex("""(\d{2}:\d{2})""")

            var idx = 0
            for (tr in trRegex.findAll(html)) {
                val rowHtml = tr.groupValues[1]
                if (!rowHtml.contains("/hockey/match/") && !rowHtml.contains("score")) continue

                val teams = linkRegex.findAll(rowHtml)
                    .map { it.groupValues[1].trim() }
                    .filter { it.length in 2..30 && !it.contains("КХЛ", true) && !it.contains("Матч", true) }
                    .distinct()
                    .toList()

                if (teams.size >= 2) {
                    val home = teams[0]
                    val away = teams[1]
                    val scoreMatch = scoreRegex.find(rowHtml)
                    val timeMatch = timeRegex.find(rowHtml)

                    val finished = scoreMatch != null
                    val hScore = scoreMatch?.groupValues?.get(1) ?: "-"
                    val aScore = scoreMatch?.groupValues?.get(2) ?: "-"
                    val timeStr = timeMatch?.groupValues?.get(1) ?: ""

                    result.add(
                        KhlMatch(
                            id = "sp_${idx++}",
                            dayLabel = "КХЛ",
                            timeOrStatus = when {
                                finished -> "Завершен"
                                timeStr.isNotEmpty() -> "$timeStr МСК"
                                else -> "По расписанию"
                            },
                            isLive = false,
                            isFinished = finished,
                            homeTeam = home,
                            awayTeam = away,
                            homeScore = hScore,
                            awayScore = aScore,
                            periodsInfo = if (finished) "Официальный счет" else "Начало в $timeStr"
                        )
                    )
                }
                if (result.size >= 18) break
            }
        } catch (_: Exception) {
        }
        return result
    }
// === [КОНЕЦ БЛОКА 1] ===



// === [БЛОК 2: ПАРСИНГ РЕАЛЬНОЙ ТУРНИРНОЙ ТАБЛИЦЫ КХЛ] ===
    private fun parseStandingsFromHtml(): Pair<List<KhlStandingRow>, List<KhlStandingRow>> {
        val west = mutableListOf<KhlStandingRow>()
        val east = mutableListOf<KhlStandingRow>()
        try {
            val html = downloadPageHtml("/hockey/tournament/khl/table/")
            val westTeams = setOf(
                "Динамо Мн", "Динамо-Минск", "Локомотив", "СКА", "ЦСКА", "Динамо М",
                "Динамо Москва", "Спартак", "Северсталь", "Торпедо", "Витязь", "ХК Сочи", "Куньлунь"
            )

            val trRegex = Regex("""<tr[^>]*>([\s\S]*?)</tr>""", RegexOption.IGNORE_CASE)
            val teamRegex = Regex("""<a[^>]*title="([^"]+)"[^>]*>""", RegexOption.IGNORE_CASE)
            val tdNumRegex = Regex("""<td[^>]*>\s*(\d+)\s*</td>""", RegexOption.IGNORE_CASE)

            for (tr in trRegex.findAll(html)) {
                val rowHtml = tr.groupValues[1]
                val teamMatch = teamRegex.find(rowHtml) ?: continue
                val team = teamMatch.groupValues[1].trim()
                if (team.length !in 2..30) continue

                val nums = tdNumRegex.findAll(rowHtml)
                    .mapNotNull { it.groupValues[1].trim().toIntOrNull() }
                    .toList()

                // В таблице: [Место, Игры, В, ВО, ВБ, ПБ, ПО, П, Шайбы_Заб, Шайбы_Проп, Очки]
                if (nums.size >= 10) {
                    val games = nums[1]
                    val wins = nums[2] + nums[3] + nums[4]
                    val losses = nums[5] + nums[6] + nums[7]
                    val gf = nums[8]
                    val ga = nums[9]
                    val pts = nums.last()

                    val item = KhlStandingRow(
                        rank = 0,
                        team = team,
                        games = games,
                        wins = wins,
                        losses = losses,
                        goalsDiff = "$gf-$ga",
                        points = pts,
                        isPlayoffZone = true
                    )

                    if (westTeams.any { team.contains(it, ignoreCase = true) }) {
                        west.add(item)
                    } else {
                        east.add(item)
                    }
                }
            }
        } catch (_: Exception) {
        }

        val sortedWest = west.distinctBy { it.team }.sortedByDescending { it.points }.mapIndexed { idx, r ->
            r.copy(rank = idx + 1, isPlayoffZone = idx < 8)
        }
        val sortedEast = east.distinctBy { it.team }.sortedByDescending { it.points }.mapIndexed { idx, r ->
            r.copy(rank = idx + 1, isPlayoffZone = idx < 8)
        }
        return Pair(sortedWest, sortedEast)
    }
}
// === [КОНЕЦ БЛОКА 2] ===




