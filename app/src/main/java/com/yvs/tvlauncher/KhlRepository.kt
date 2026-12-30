// === [БЛОК 1: МОДЕЛИ КХЛ, 3 СЛОТА И ЗАГРУЗКА МАТЧЕЙ ИЗ SPORTWIRE API] ===
package com.yvs.tvlauncher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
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
    private const val API_KEY = "sw_8bcb2b7711f5eb7a8c81a39ffbe0cf910f22477fdc936178"

    private var cachedData: KhlDashboardData? = null
    private var lastFetchTimestamp: Long = 0L
    private var cachedKhlTournamentId: Int? = null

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

    private fun callSportWire(pathAndQuery: String): JSONObject? {
        return try {
            val scheme = "https"
            val sub = "api"
            val domain = "sportwire"
            val tld = "ru"
            val url = URL("$scheme://$sub.$domain.$tld$pathAndQuery")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("X-API-Key", API_KEY)
            conn.setRequestProperty("Accept", "application/json")
            conn.connectTimeout = 9000
            conn.readTimeout = 9000
            JSONObject(conn.inputStream.bufferedReader().readText())
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveKhlTournamentId(): Int? {
        cachedKhlTournamentId?.let { return it }
        val q = URLEncoder.encode("КХЛ", "UTF-8")
        val json = callSportWire("/v1/tournaments?sport=ice_hockey&q=$q") ?: return null
        val list = json.optJSONArray("tournaments") ?: return null
        if (list.length() > 0) {
            val id = list.getJSONObject(0).optInt("id", -1)
            if (id > 0) {
                cachedKhlTournamentId = id
                return id
            }
        }
        return null
    }

    suspend fun fetchKhlData(): KhlDashboardData = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedData
        if (cached != null && cached.matches.isNotEmpty() && (now - lastFetchTimestamp) < 10 * 60 * 1000L) {
            return@withContext cached
        }

        val khlId = resolveKhlTournamentId()
        val matches = if (khlId != null) loadSportWireEvents(khlId) else emptyList()
        val (west, east) = if (khlId != null) loadSportWireStandings(khlId) else Pair(emptyList(), emptyList())

        val fresh = KhlDashboardData(
            matches = matches,
            westTable = west,
            eastTable = east,
            isError = matches.isEmpty() && west.isEmpty()
        )
        if (fresh.matches.isNotEmpty() || fresh.westTable.isNotEmpty()) {
            cachedData = fresh
            lastFetchTimestamp = now
        }
        fresh
    }

    private fun loadSportWireEvents(tournamentId: Int): List<KhlMatch> {
        val result = mutableListOf<KhlMatch>()
        val minskTz = TimeZone.getTimeZone("Europe/Minsk")
        val utcTz = TimeZone.getTimeZone("UTC")
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = minskTz }
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = minskTz }

        val cal = Calendar.getInstance(minskTz)
        val todayStr = dayFmt.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayStr = dayFmt.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, 3) // date_to не включается, берем +2 дня от сегодня
        val dateToStr = dayFmt.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val tomorrowStr = dayFmt.format(cal.time)

        val json = callSportWire("/v1/events?sport=ice_hockey&tournament_id=$tournamentId&date_from=$yesterdayStr&date_to=$dateToStr&limit=50")
            ?: return emptyList()
        val events = json.optJSONArray("events") ?: return emptyList()

        val isoParsers = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = utcTz }
        )

        for (i in 0 until events.length()) {
            val ev = events.getJSONObject(i)
            val id = ev.optLong("id", i.toLong()).toString()
            val status = ev.optString("status", "")
            val startIso = ev.optString("scheduled_start", "")

            var parsedDate: Date? = null
            for (p in isoParsers) {
                try {
                    parsedDate = p.parse(startIso)
                    if (parsedDate != null) break
                } catch (_: Exception) {
                }
            }

            val eventDay = if (parsedDate != null) dayFmt.format(parsedDate) else startIso.take(10)
            val eventTime = if (parsedDate != null) timeFmt.format(parsedDate) else startIso.drop(11).take(5)

            var homeName = ""
            var awayName = ""
            var homeScore = "-"
            var awayScore = "-"

            val parts = ev.optJSONArray("participants")
            if (parts != null) {
                for (pIdx in 0 until parts.length()) {
                    val p = parts.getJSONObject(pIdx)
                    val side = p.optString("side", "")
                    val ruName = p.optString("name_ru", "").takeIf { it.isNotBlank() && it != "null" }
                    val rawName = ruName ?: p.optString("name", "")
                    val sc = if (!p.isNull("score")) p.optInt("score").toString() else "-"

                    if (side == "home") {
                        homeName = rawName
                        homeScore = sc
                    } else if (side == "away") {
                        awayName = rawName
                        awayScore = sc
                    }
                }
            }

            if (homeName.isBlank() || awayName.isBlank()) continue

            val isLive = status == "live"
            val isFinished = status == "finished"

            val periodsList = mutableListOf<String>()
            val periodScores = ev.optJSONObject("extra")?.optJSONObject("period_scores")
            val hPeriods = periodScores?.optJSONObject("home")
            val aPeriods = periodScores?.optJSONObject("away")
            if (hPeriods != null && aPeriods != null) {
                for (per in 1..4) {
                    val key = "period$per"
                    if (hPeriods.has(key) && aPeriods.has(key) && !hPeriods.isNull(key) && !aPeriods.isNull(key)) {
                        periodsList.add("${hPeriods.optInt(key)}:${aPeriods.optInt(key)}")
                    }
                }
            }

            val livePhase = ev.optJSONObject("live_phase")?.optString("code", "") ?: ""
            val periodsText = if (periodsList.isNotEmpty()) {
                "По периодам: ${periodsList.joinToString(", ")}"
            } else {
                "Начало в $eventTime (Минск)"
            }

            val dayLabel = when (eventDay) {
                todayStr -> "Сегодня"
                yesterdayStr -> "Вчера"
                tomorrowStr -> "Завтра"
                else -> eventDay
            }

            result.add(
                KhlMatch(
                    id = id,
                    dayLabel = dayLabel,
                    timeOrStatus = when {
                        isLive && livePhase.isNotBlank() -> "Идет ($livePhase)"
                        isLive -> "Идет матч"
                        isFinished -> "Завершен"
                        else -> "$eventTime МСК"
                    },
                    isLive = isLive,
                    isFinished = isFinished,
                    homeTeam = homeName,
                    awayTeam = awayName,
                    homeScore = homeScore,
                    awayScore = awayScore,
                    periodsInfo = periodsText
                )
            )
        }
        return result
    }
// === [КОНЕЦ БЛОКА 1] ===




// === [БЛОК 2: ТУРНИРНАЯ ТАБЛИЦА КХЛ (ЗАПАД / ВОСТОК) ИЗ SPORTWIRE API] ===
    private fun loadSportWireStandings(tournamentId: Int): Pair<List<KhlStandingRow>, List<KhlStandingRow>> {
        val west = mutableListOf<KhlStandingRow>()
        val east = mutableListOf<KhlStandingRow>()

        val json = callSportWire("/v1/tournament/$tournamentId/standings") ?: return Pair(emptyList(), emptyList())

        val westTeams = setOf(
            "Динамо-Минск", "Динамо Мн", "Локомотив", "СКА", "ЦСКА", "Динамо Москва",
            "Динамо М", "Спартак", "Северсталь", "Торпедо", "Витязь", "ХК Сочи", "Куньлунь"
        )

        fun parseRowsArray(arr: org.json.JSONArray?, groupLabel: String) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                val pos = r.optInt("position", i + 1)
                val ruName = r.optString("name_ru", "").takeIf { it.isNotBlank() && it != "null" }
                val team = ruName ?: r.optString("name", "")
                if (team.isBlank()) continue

                val played = r.optInt("played", 0)
                val wins = r.optInt("wins", 0)
                val losses = r.optInt("losses", 0)
                val gf = r.optInt("scores_for", 0)
                val ga = r.optInt("scores_against", 0)
                val pts = r.optInt("points", 0)

                val item = KhlStandingRow(
                    rank = pos,
                    team = team,
                    games = played,
                    wins = wins,
                    losses = losses,
                    goalsDiff = "$gf-$ga",
                    points = pts,
                    isPlayoffZone = pos <= 8
                )

                val isWest = groupLabel.contains("Запад", true) ||
                    groupLabel.contains("West", true) ||
                    (!groupLabel.contains("Восток", true) && !groupLabel.contains("East", true) &&
                        westTeams.any { team.contains(it, ignoreCase = true) })

                if (isWest) {
                    west.add(item)
                } else {
                    east.add(item)
                }
            }
        }

        val groups = json.optJSONArray("groups")
        if (groups != null && groups.length() > 0) {
            for (gIdx in 0 until groups.length()) {
                val g = groups.getJSONObject(gIdx)
                val gName = g.optString("name_ru", g.optString("name", ""))
                val rows = g.optJSONArray("table") ?: g.optJSONArray("rows") ?: g.optJSONArray("standings")
                parseRowsArray(rows, gName)
            }
        } else {
            val table = json.optJSONArray("table") ?: json.optJSONArray("standings")
            parseRowsArray(table, "")
        }

        val sortedWest = west.distinctBy { it.team }.sortedBy { it.rank }
        val sortedEast = east.distinctBy { it.team }.sortedBy { it.rank }
        return Pair(sortedWest, sortedEast)
    }
}
// === [КОНЕЦ БЛОКА 2] ===




