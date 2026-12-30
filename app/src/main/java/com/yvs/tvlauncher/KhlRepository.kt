// === [БЛОК 1: МОДЕЛИ КХЛ, 3 СЛОТА И ЗАГРУЗКА РЕАЛЬНЫХ МАТЧЕЙ С KHL.RU] ===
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

    private fun downloadHtml(path: String): String {
        val scheme = "https"
        val sub = "www"
        val domain = "khl"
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
        val matches = parseKhlMatches()
        val (west, east) = parseKhlStandings()
        KhlDashboardData(
            matches = matches,
            westTable = west,
            eastTable = east,
            isError = matches.isEmpty() && west.isEmpty()
        )
    }

    private fun parseKhlMatches(): List<KhlMatch> {
        val result = mutableListOf<KhlMatch>()
        try {
            val html = downloadHtml("/calendar/")
            // Разбор карточек матчей с официального календаря khl.ru
            val cardRegex = Regex(
                """class="[^"]*card-game[^"]*"[\s\S]*?class="[^"]*team-left[^"]*"[\s\S]*?>([^<]+)<[\s\S]*?class="[^"]*score[^"]*"[\s\S]*?>([^<]+)<[\s\S]*?class="[^"]*team-right[^"]*"[\s\S]*?>([^<]+)<""",
                RegexOption.IGNORE_CASE
            )
            var idx = 0
            for (m in cardRegex.findAll(html)) {
                val home = m.groupValues[1].trim()
                val rawCenter = m.groupValues[2].trim().replace("&nbsp;", " ")
                val away = m.groupValues[3].trim()
                if (home.isBlank() || away.isBlank()) continue

                val hasScore = rawCenter.contains(":") && !rawCenter.contains("МСК") && rawCenter.length <= 7
                val parts = if (hasScore) rawCenter.split(":") else listOf("-", "-")
                val hScore = parts.getOrNull(0)?.trim() ?: "-"
                val aScore = parts.getOrNull(1)?.trim() ?: "-"

                result.add(
                    KhlMatch(
                        id = "khl_${idx++}",
                        dayLabel = "КХЛ",
                        timeOrStatus = if (hasScore) "Счет" else rawCenter,
                        isLive = false,
                        isFinished = hasScore,
                        homeTeam = home,
                        awayTeam = away,
                        homeScore = hScore,
                        awayScore = aScore,
                        periodsInfo = if (hasScore) "Официальные данные khl.ru" else "Начало: $rawCenter"
                    )
                )
                if (result.size >= 16) break
            }
        } catch (_: Exception) {
        }
        return result
    }
// === [КОНЕЦ БЛОКА 1] ===

// === [БЛОК 2: ПАРСИНГ РЕАЛЬНОЙ ТУРНИРНОЙ ТАБЛИЦЫ С KHL.RU] ===
    private fun parseKhlStandings(): Pair<List<KhlStandingRow>, List<KhlStandingRow>> {
        val west = mutableListOf<KhlStandingRow>()
        val east = mutableListOf<KhlStandingRow>()
        try {
            val html = downloadHtml("/standings/")
            val westTeams = setOf(
                "Динамо Мн", "Динамо-Минск", "Локомотив", "СКА", "ЦСКА", "Динамо М",
                "Динамо Москва", "Спартак", "Северсталь", "Торпедо", "Витязь", "ХК Сочи", "Куньлунь"
            )

            // Извлечение строк таблицы команд с официальной страницы standings khl.ru
            val rowRegex = Regex(
                """<tr[^>]*>[\s\S]*?<td[^>]*>\s*(\d+)\s*</td>[\s\S]*?<a[^>]*>([^<]+)</a>[\s\S]*?<td[^>]*>\s*(\d+)\s*</td>[\s\S]*?<td[^>]*>\s*(\d+)\s*</td>[\s\S]*?<td[^>]*>\s*(\d+)\s*</td>[\s\S]*?<td[^>]*>\s*(\d+)\s*</td>[\s\S]*?<td[^>]*>\s*(\d+)\s*</td>[\s\S]*?<td[^>]*>\s*(\d+)\s*</td>[\s\S]*?<td[^>]*>([\d\s\-–—]+)</td>[\s\S]*?<td[^>]*>\s*<b>?(\d+)</b>?\s*</td>""",
                RegexOption.IGNORE_CASE
            )

            for (m in rowRegex.findAll(html)) {
                val team = m.groupValues[2].trim()
                val games = m.groupValues[3].trim().toIntOrNull() ?: 0
                val w = m.groupValues[4].trim().toIntOrNull() ?: 0
                val wOt = m.groupValues[5].trim().toIntOrNull() ?: 0
                val wB = m.groupValues[6].trim().toIntOrNull() ?: 0
                val lB = m.groupValues[7].trim().toIntOrNull() ?: 0
                val lOt = m.groupValues[8].trim().toIntOrNull() ?: 0
                val goals = m.groupValues[9].trim().replace(Regex("\\s+"), "")
                val pts = m.groupValues[10].trim().toIntOrNull() ?: 0

                if (team.isBlank() || games == 0) continue

                val totalWins = w + wOt + wB
                val totalLosses = (games - totalWins).coerceAtLeast(lOt + lB)

                val item = KhlStandingRow(
                    rank = 0,
                    team = team,
                    games = games,
                    wins = totalWins,
                    losses = totalLosses,
                    goalsDiff = goals,
                    points = pts,
                    isPlayoffZone = true
                )

                if (westTeams.any { team.contains(it, ignoreCase = true) }) {
                    west.add(item)
                } else {
                    east.add(item)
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

