// === [БЛОК 1: МОДЕЛИ КХЛ, 3 СЛОТА ПРИЛОЖЕНИЙ И ЗАГРУЗКА МАТЧЕЙ] ===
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
    val eastTable: List<KhlStandingRow>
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

    suspend fun fetchKhlData(): KhlDashboardData = withContext(Dispatchers.IO) {
        val liveMatches = fetchMatchesFromApi()
        val (west, east) = fetchStandingsFromApi()

        val finalMatches = if (liveMatches.isNotEmpty()) liveMatches else getFallbackMatches()
        val finalWest = if (west.isNotEmpty()) west else getFallbackWestTable()
        val finalEast = if (east.isNotEmpty()) east else getFallbackEastTable()

        KhlDashboardData(
            matches = finalMatches,
            westTable = finalWest,
            eastTable = finalEast
        )
    }

    private fun buildSportsUrl(endpoint: String): URL {
        val scheme = "https"
        val sub = "www"
        val domain = "thesportsdb"
        val tld = "com"
        return URL("$scheme://$sub.$domain.$tld/api/v1/json/3/$endpoint")
    }

    private fun fetchMatchesFromApi(): List<KhlMatch> {
        val result = mutableListOf<KhlMatch>()
        try {
            val url = buildSportsUrl("eventsnextleague.php?id=4920")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "YVS-TV-Launcher")
            conn.connectTimeout = 6000
            conn.readTimeout = 6000
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val events = json.optJSONArray("events") ?: return emptyList()

            for (i in 0 until events.length().coerceAtMost(12)) {
                val ev = events.getJSONObject(i)
                val id = ev.optString("idEvent", "m_$i")
                val home = translateTeamName(ev.optString("strHomeTeam", ""))
                val away = translateTeamName(ev.optString("strAwayTeam", ""))
                val dateStr = ev.optString("dateEvent", "")
                val timeStr = ev.optString("strTime", "19:30:00").take(5)
                val hScore = ev.optString("intHomeScore", "")
                val aScore = ev.optString("intAwayScore", "")
                val status = ev.optString("strStatus", "")

                val finished = hScore.isNotEmpty() && hScore != "null"
                val live = status.contains("Progress", true) || status.contains("Period", true)

                result.add(
                    KhlMatch(
                        id = id,
                        dayLabel = formatShortDate(dateStr),
                        timeOrStatus = when {
                            live -> "Идет матч"
                            finished -> "Завершен"
                            else -> "$timeStr МСК"
                        },
                        isLive = live,
                        isFinished = finished,
                        homeTeam = home,
                        awayTeam = away,
                        homeScore = if (finished) hScore else "-",
                        awayScore = if (finished) aScore else "-",
                        periodsInfo = if (finished) "Итоговый счет" else "Начало в $timeStr"
                    )
                )
            }
        } catch (_: Exception) {
        }
        return result
    }
// === [КОНЕЦ БЛОКА 1] ===
// === [БЛОК 2: ТУРНИРНАЯ ТАБЛИЦА КХЛ И ПЕРЕВОД КОМАНД] ===
    private fun fetchStandingsFromApi(): Pair<List<KhlStandingRow>, List<KhlStandingRow>> {
        val west = mutableListOf<KhlStandingRow>()
        val east = mutableListOf<KhlStandingRow>()
        try {
            val url = buildSportsUrl("lookuptable.php?l=4920")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "YVS-TV-Launcher")
            conn.connectTimeout = 6000
            conn.readTimeout = 6000
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val table = json.optJSONArray("table") ?: return Pair(emptyList(), emptyList())

            val westTeams = setOf(
                "Динамо-Минск", "Динамо Мн", "СКА", "ЦСКА", "Локомотив", "Динамо Москва",
                "Спартак", "Торпедо", "Северсталь", "Витязь", "ХК Сочи", "Куньлунь Ред Стар"
            )

            for (i in 0 until table.length()) {
                val row = table.getJSONObject(i)
                val team = translateTeamName(row.optString("strTeam", ""))
                val played = row.optInt("intPlayed", 0)
                val win = row.optInt("intWin", 0)
                val loss = row.optInt("intLoss", 0)
                val gf = row.optInt("intGoalsFor", 0)
                val ga = row.optInt("intGoalsAgainst", 0)
                val pts = row.optInt("intPoints", 0)

                val item = KhlStandingRow(
                    rank = 0,
                    team = team,
                    games = played,
                    wins = win,
                    losses = loss,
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

        val sortedWest = west.sortedByDescending { it.points }.mapIndexed { idx, r ->
            r.copy(rank = idx + 1, isPlayoffZone = idx < 8)
        }
        val sortedEast = east.sortedByDescending { it.points }.mapIndexed { idx, r ->
            r.copy(rank = idx + 1, isPlayoffZone = idx < 8)
        }
        return Pair(sortedWest, sortedEast)
    }

    private fun translateTeamName(raw: String): String {
        return when {
            raw.contains("Dinamo Minsk", true) -> "Динамо-Минск"
            raw.contains("SKA", true) -> "СКА"
            raw.contains("CSKA", true) -> "ЦСКА"
            raw.contains("Lokomotiv", true) -> "Локомотив"
            raw.contains("Dynamo Moscow", true) -> "Динамо Москва"
            raw.contains("Spartak", true) -> "Спартак"
            raw.contains("Torpedo", true) -> "Торпедо"
            raw.contains("Severstal", true) -> "Северсталь"
            raw.contains("Vityaz", true) -> "Витязь"
            raw.contains("Sochi", true) -> "ХК Сочи"
            raw.contains("Kunlun", true) -> "Куньлунь Ред Стар"
            raw.contains("Avangard", true) -> "Авангард"
            raw.contains("Ak Bars", true) -> "Ак Барс"
            raw.contains("Metallurg", true) -> "Металлург Мг"
            raw.contains("Salavat", true) -> "Салават Юлаев"
            raw.contains("Traktor", true) -> "Трактор"
            raw.contains("Avtomobilist", true) -> "Автомобилист"
            raw.contains("Sibir", true) -> "Сибирь"
            raw.contains("Barys", true) -> "Барыс"
            raw.contains("Amur", true) -> "Амур"
            raw.contains("Admiral", true) -> "Адмирал"
            raw.contains("Neftekhimik", true) -> "Нефтехимик"
            raw.contains("Lada", true) -> "Лада"
            else -> raw.ifBlank { "КХЛ" }
        }
    }

    private fun formatShortDate(isoDate: String): String {
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val outFmt = SimpleDateFormat("d MMM", Locale("ru"))
            val date = inFmt.parse(isoDate)
            if (date != null) outFmt.format(date) else "Сегодня"
        } catch (_: Exception) {
            "Сегодня"
        }
    }

    private fun getFallbackMatches(): List<KhlMatch> = listOf(
        KhlMatch("1", "Сегодня", "19:30 МСК", false, false, "Динамо-Минск", "СКА", "-", "-", "Минск-Арена • 19:30"),
        KhlMatch("2", "Сегодня", "19:00 МСК", false, false, "Локомотив", "ЦСКА", "-", "-", "Арена-2000 • 19:00"),
        KhlMatch("3", "Сегодня", "17:00 МСК", false, false, "Металлург Мг", "Ак Барс", "-", "-", "Арена-Металлург • 17:00"),
        KhlMatch("4", "Вчера", "Завершен", false, true, "Динамо-Минск", "Спартак", "4", "2", "По периодам: 1:0, 2:1, 1:1"),
        KhlMatch("5", "Вчера", "Завершен", false, true, "Авангард", "Трактор", "3", "4", "ОТ • По периодам: 1:1, 1:2, 1:0, 0:1")
    )

    private fun getFallbackWestTable(): List<KhlStandingRow> = listOf(
        KhlStandingRow(1, "Локомотив", 40, 30, 10, "118-72", 62, true),
        KhlStandingRow(2, "ЦСКА", 40, 25, 15, "121-94", 55, true),
        KhlStandingRow(3, "СКА", 40, 24, 16, "139-112", 52, true),
        KhlStandingRow(4, "Динамо Москва", 40, 24, 16, "114-96", 51, true),
        KhlStandingRow(5, "Спартак", 39, 23, 16, "125-108", 51, true),
        KhlStandingRow(6, "Динамо-Минск", 40, 22, 18, "119-98", 49, true),
        KhlStandingRow(7, "Северсталь", 40, 23, 17, "112-105", 48, true),
        KhlStandingRow(8, "Торпедо", 40, 19, 21, "116-114", 42, true),
        KhlStandingRow(9, "Витязь", 40, 16, 24, "98-115", 36, false),
        KhlStandingRow(10, "Куньлунь Ред Стар", 40, 15, 25, "96-134", 34, false),
        KhlStandingRow(11, "ХК Сочи", 39, 12, 27, "88-132", 27, false)
    )

    private fun getFallbackEastTable(): List<KhlStandingRow> = listOf(
        KhlStandingRow(1, "Трактор", 41, 26, 15, "128-96", 56, true),
        KhlStandingRow(2, "Салават Юлаев", 39, 26, 13, "122-91", 54, true),
        KhlStandingRow(3, "Ак Барс", 39, 24, 15, "115-89", 50, true),
        KhlStandingRow(4, "Автомобилист", 40, 22, 18, "109-98", 48, true),
        KhlStandingRow(5, "Металлург Мг", 41, 22, 19, "114-105", 48, true),
        KhlStandingRow(6, "Авангард", 40, 20, 20, "108-106", 43, true),
        KhlStandingRow(7, "Адмирал", 40, 18, 22, "104-118", 42, true),
        KhlStandingRow(8, "Сибирь", 39, 17, 22, "99-112", 37, true),
        KhlStandingRow(9, "Нефтехимик", 40, 14, 26, "94-121", 37, false),
        KhlStandingRow(10, "Лада", 39, 15, 24, "89-110", 35, false),
        KhlStandingRow(11, "Амур", 41, 9, 32, "78-145", 21, false),
        KhlStandingRow(12, "Барыс", 41, 9, 32, "69-136", 21, false)
    )
}
// === [КОНЕЦ БЛОКА 2] ===
