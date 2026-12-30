// === [БЛОК 1: МОДЕЛИ КХЛ, 3 СЛОТА И ЗАГРУЗКА МАТЧЕЙ ИЗ ОТКРЫТОГО JSON API] ===
package com.yvs.tvlauncher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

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

    private fun fetchJsonText(fullUrl: String): String {
        val conn = URL(fullUrl).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 11; TV)")
        conn.setRequestProperty("Accept", "application/json")
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        return conn.inputStream.bufferedReader().readText()
    }

    suspend fun fetchKhlData(): KhlDashboardData = withContext(Dispatchers.IO) {
        val matches = loadKhlMatchesFromJson()
        val (west, east) = loadKhlStandingsFromJson()
        KhlDashboardData(
            matches = matches,
            westTable = west,
            eastTable = east,
            isError = matches.isEmpty() && west.isEmpty()
        )
    }

    private fun loadKhlMatchesFromJson(): List<KhlMatch> {
        val result = mutableListOf<KhlMatch>()
        try {
            val scheme = "https"
            val host = "www.sports.ru"
            val path = "/hockey/tournament/khl/calendar/json/"
            val json = JSONObject(fetchJsonText("$scheme://$host$path"))
            val items = json.optJSONArray("matches") ?: json.optJSONArray("events") ?: return emptyList()

            for (i in 0 until items.length().coerceAtMost(20)) {
                val m = items.getJSONObject(i)
                val id = m.optString("id", "m_$i")
                val home = m.optJSONObject("home")?.optString("name")
                    ?: m.optString("home_team", "")
                val away = m.optJSONObject("away")?.optString("name")
                    ?: m.optString("away_team", "")
                if (home.isBlank() || away.isBlank()) continue

                val status = m.optString("status", "")
                val timeStr = m.optString("time", "").take(5)
                val dateStr = m.optString("date", "Сегодня")
                val hScore = m.optString("home_score", "-")
                val aScore = m.optString("away_score", "-")
                val finished = status.contains("finish", true) || status.contains("end", true) || (hScore != "-" && hScore != "null" && hScore.isNotEmpty())
                val live = status.contains("live", true) || status.contains("play", true)

                result.add(
                    KhlMatch(
                        id = id,
                        dayLabel = dateStr,
                        timeOrStatus = when {
                            live -> "Идет матч"
                            finished -> "Завершен"
                            timeStr.isNotEmpty() -> "$timeStr МСК"
                            else -> "Анонс"
                        },
                        isLive = live,
                        isFinished = finished,
                        homeTeam = home,
                        awayTeam = away,
                        homeScore = if (finished || live) hScore else "-",
                        awayScore = if (finished || live) aScore else "-",
                        periodsInfo = m.optString("periods", if (finished) "Официальный результат" else "Начало в $timeStr")
                    )
                )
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


