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



// === [БЛОК 2: ЗАГРУЗКА ТУРНИРНОЙ ТАБЛИЦЫ КХЛ ИЗ ОТКРЫТОГО JSON API] ===
    private fun loadKhlStandingsFromJson(): Pair<List<KhlStandingRow>, List<KhlStandingRow>> {
        val west = mutableListOf<KhlStandingRow>()
        val east = mutableListOf<KhlStandingRow>()
        try {
            val scheme = "https"
            val host = "www.sports.ru"
            val path = "/hockey/tournament/khl/table/json/"
            val json = JSONObject(fetchJsonText("$scheme://$host$path"))

            val westTeams = setOf(
                "Динамо Мн", "Динамо-Минск", "Локомотив", "СКА", "ЦСКА", "Динамо М",
                "Динамо Москва", "Спартак", "Северсталь", "Торпедо", "Витязь", "ХК Сочи", "Куньлунь"
            )

            val rows = json.optJSONArray("table") ?: json.optJSONArray("teams") ?: return Pair(emptyList(), emptyList())
            for (i in 0 until rows.length()) {
                val r = rows.getJSONObject(i)
                val team = r.optJSONObject("team")?.optString("name")
                    ?: r.optString("name", "")
                if (team.isBlank()) continue

                val games = r.optInt("matches", r.optInt("games", 0))
                val wins = r.optInt("win", 0) + r.optInt("win_ot", 0) + r.optInt("win_bul", 0)
                val losses = r.optInt("lose", 0) + r.optInt("lose_ot", 0) + r.optInt("lose_bul", 0)
                val gf = r.optInt("goals_for", 0)
                val ga = r.optInt("goals_against", 0)
                val pts = r.optInt("points", 0)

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


