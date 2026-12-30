// === [БЛОК 1: МОДЕЛИ КХЛ, 3 СЛОТА И ЗАГРУЗКА МАТЧЕЙ ПО ДАТЕ И СЕЗОНУ] ===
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
    private const val API_KEY = "93ff63ef62754a07cf1454fc9269aefb"

    private var cachedData: KhlDashboardData? = null
    private var lastFetchTimestamp: Long = 0L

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

    private fun callApiSports(endpoint: String): JSONObject? {
        return try {
            val scheme = "https"
            val sub = "v1.hockey"
            val domain = "api-sports"
            val tld = "io"
            val url = URL("$scheme://$sub.$domain.$tld/$endpoint")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("x-apisports-key", API_KEY)
            conn.setRequestProperty("Accept", "application/json")
            conn.connectTimeout = 9000
            conn.readTimeout = 9000
            JSONObject(conn.inputStream.bufferedReader().readText())
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchKhlData(): KhlDashboardData = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedData
        if (cached != null && cached.matches.isNotEmpty() && (now - lastFetchTimestamp) < 15 * 60 * 1000L) {
            return@withContext cached
        }

        val matches = loadGamesByDateFromApi()
        val (west, east) = loadStandingsFromApi()
        val fresh = KhlDashboardData(
            matches = matches,
            westTable = west,
            eastTable = east,
            isError = matches.isEmpty() && west.isEmpty()
        )
        if (fresh.matches.isNotEmpty()) {
            cachedData = fresh
            lastFetchTimestamp = now
        }
        fresh
    }

    private fun loadGamesByDateFromApi(): List<KhlMatch> {
        val result = mutableListOf<KhlMatch>()
        val minskTz = TimeZone.getTimeZone("Europe/Minsk")
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = minskTz }

        val cal = Calendar.getInstance(minskTz)
        val todayStr = fmt.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayStr = fmt.format(cal.time)

        val datesToQuery = listOf(todayStr to "Сегодня", yesterdayStr to "Вчера")

        for ((dateParam, dayLabel) in datesToQuery) {
            val json = callApiSports("games?league=35&season=2026&date=$dateParam") ?: continue
            val response = json.optJSONArray("response") ?: continue

            for (i in 0 until response.length()) {
                val g = response.getJSONObject(i)
                val id = g.optInt("id", result.size).toString()
                val timestampSec = g.optLong("timestamp", 0L)
                val timeStr = if (timestampSec > 0L) {
                    SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = minskTz }.format(Date(timestampSec * 1000L))
                } else {
                    g.optString("time", "").take(5)
                }

                val statusObj = g.optJSONObject("status")
                val shortStatus = statusObj?.optString("short", "") ?: ""

                val teamsObj = g.optJSONObject("teams")
                val home = translateKhlTeam(teamsObj?.optJSONObject("home")?.optString("name") ?: "")
                val away = translateKhlTeam(teamsObj?.optJSONObject("away")?.optString("name") ?: "")

                val scoresObj = g.optJSONObject("scores")
                val hScore = if (scoresObj != null && !scoresObj.isNull("home")) scoresObj.optInt("home").toString() else "-"
                val aScore = if (scoresObj != null && !scoresObj.isNull("away")) scoresObj.optInt("away").toString() else "-"

                val periodsObj = g.optJSONObject("periods")
                val p1 = periodsObj?.optString("first", "")?.takeIf { it != "null" && it.isNotBlank() }
                val p2 = periodsObj?.optString("second", "")?.takeIf { it != "null" && it.isNotBlank() }
                val p3 = periodsObj?.optString("third", "")?.takeIf { it != "null" && it.isNotBlank() }
                val ot = periodsObj?.optString("overtime", "")?.takeIf { it != "null" && it.isNotBlank() }

                val periodsList = listOfNotNull(p1, p2, p3, ot)
                val periodsText = if (periodsList.isNotEmpty()) {
                    "По периодам: ${periodsList.joinToString(", ")}"
                } else {
                    "Начало в $timeStr (Минск)"
                }

                val isLive = shortStatus in setOf("P1", "P2", "P3", "OT", "PT", "BT")
                val isFinished = shortStatus in setOf("FT", "AOT", "AP")

                result.add(
                    KhlMatch(
                        id = id,
                        dayLabel = dayLabel,
                        timeOrStatus = when {
                            isLive -> "Идет ($shortStatus)"
                            shortStatus == "AOT" -> "Завершен (ОТ)"
                            shortStatus == "AP" -> "Завершен (Б)"
                            isFinished -> "Завершен"
                            else -> "$timeStr МСК"
                        },
                        isLive = isLive,
                        isFinished = isFinished,
                        homeTeam = home,
                        awayTeam = away,
                        homeScore = hScore,
                        awayScore = aScore,
                        periodsInfo = periodsText
                    )
                )
            }
        }
        return result
    }
// === [КОНЕЦ БЛОКА 1] ===



// === [БЛОК 2: ТУРНИРНАЯ ТАБЛИЦА КХЛ (ЗАПАД / ВОСТОК) И ПЕРЕВОД КОМАНД] ===
    private fun loadStandingsFromApi(): Pair<List<KhlStandingRow>, List<KhlStandingRow>> {
        val west = mutableListOf<KhlStandingRow>()
        val east = mutableListOf<KhlStandingRow>()

        val json = callApiSports("standings?league=35&season=2026") ?: return Pair(emptyList(), emptyList())
        val response = json.optJSONArray("response") ?: return Pair(emptyList(), emptyList())

        val westTeams = setOf(
            "Динамо-Минск", "Локомотив", "СКА", "ЦСКА", "Динамо Москва",
            "Спартак", "Северсталь", "Торпедо", "Витязь", "ХК Сочи", "Куньлунь Ред Стар"
        )

        for (i in 0 until response.length()) {
            val groupArr = response.optJSONArray(i) ?: continue
            for (j in 0 until groupArr.length()) {
                val r = groupArr.getJSONObject(j)
                val pos = r.optInt("position", j + 1)
                val groupName = r.optJSONObject("group")?.optString("name", "") ?: ""
                val rawTeam = r.optJSONObject("team")?.optString("name", "") ?: ""
                val team = translateKhlTeam(rawTeam)
                if (team.isBlank()) continue

                val gamesObj = r.optJSONObject("games")
                val played = gamesObj?.optInt("played", 0) ?: 0
                val winObj = gamesObj?.optJSONObject("win")
                val totalWins = (winObj?.optInt("total", 0) ?: 0)
                val loseObj = gamesObj?.optJSONObject("lose")
                val totalLosses = (loseObj?.optInt("total", 0) ?: 0)

                val goalsObj = r.optJSONObject("goals")
                val gf = goalsObj?.optInt("for", 0) ?: 0
                val ga = goalsObj?.optInt("against", 0) ?: 0
                val pts = r.optInt("points", 0)

                val item = KhlStandingRow(
                    rank = pos,
                    team = team,
                    games = played,
                    wins = totalWins,
                    losses = totalLosses,
                    goalsDiff = "$gf-$ga",
                    points = pts,
                    isPlayoffZone = pos <= 8
                )

                val isWest = groupName.contains("West", true) ||
                    (!groupName.contains("East", true) && westTeams.any { team.contains(it, true) })

                if (isWest) {
                    west.add(item)
                } else {
                    east.add(item)
                }
            }
        }

        val sortedWest = west.distinctBy { it.team }.sortedBy { it.rank }
        val sortedEast = east.distinctBy { it.team }.sortedBy { it.rank }
        return Pair(sortedWest, sortedEast)
    }

    private fun translateKhlTeam(raw: String): String {
        return when {
            raw.contains("Dinamo Minsk", true) || raw.contains("Dynamo Minsk", true) -> "Динамо-Минск"
            raw.contains("SKA", true) -> "СКА"
            raw.contains("CSKA", true) -> "ЦСКА"
            raw.contains("Lokomotiv", true) -> "Локомотив"
            raw.contains("Dynamo Moscow", true) || raw.contains("Dinamo Moscow", true) -> "Динамо Москва"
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
            else -> raw
        }
    }
}
// === [КОНЕЦ БЛОКА 2] ===




