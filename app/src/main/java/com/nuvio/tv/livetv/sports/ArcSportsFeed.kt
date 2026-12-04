package com.nuvio.tv.livetv.sports

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Initial team-league scoreboard adapter, using the same public ESPN scoreboard
 * endpoint as NuvioPlusIPTV SportsFeeds. Not a replacement for its full feed engine.
 */
internal class ArcSportsFeed(private val http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
    .callTimeout(35, TimeUnit.SECONDS).build()) {

    suspend fun load(league: League): List<SportsEvent> = withContext(Dispatchers.IO) {
        val path = requireNotNull(league.espnPath)
        require(league.kind == LeagueKind.TEAMS)
        val calendar = Calendar.getInstance()
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        calendar.add(Calendar.DAY_OF_YEAR, -1)
        val from = fmt.format(calendar.time)
        calendar.add(Calendar.DAY_OF_YEAR, 3)
        val to = fmt.format(calendar.time)
        val url = "https://site.api.espn.com/apis/site/v2/sports/".toHttpUrl().newBuilder()
            .addPathSegments(path).addPathSegment("scoreboard")
            .addQueryParameter("dates", "$from-$to").addQueryParameter("limit", "500").build()
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            check(response.isSuccessful) { "Sports feed HTTP ${response.code}" }
            parse(league, response.body?.string() ?: error("Empty sports response"))
        }
    }

    companion object {
        val leagues: List<League> get() = listOf("hockey/nhl", "football/nfl",
            "basketball/nba", "baseball/mlb", "football/college-football")
            .mapNotNull(SportsCatalog::league)

        internal fun parse(league: League, raw: String): List<SportsEvent> {
            val events = JSONObject(raw).optJSONArray("events") ?: error("Invalid scoreboard response")
            return (0 until events.length()).mapNotNull { index ->
                events.optJSONObject(index)?.let { event -> runCatching { eventOf(league, event) }.getOrNull() }
            }.distinctBy { it.id }.sortedBy { it.startMs }
        }

        private fun text(o: JSONObject?, key: String): String? =
            o?.takeUnless { it.isNull(key) }?.optString(key)?.trim()?.takeIf { it.isNotBlank() }

        private fun eventOf(league: League, event: JSONObject): SportsEvent? {
            val id = text(event, "id") ?: return null
            val start = parseTime(text(event, "date")) ?: return null
            val comp = event.optJSONArray("competitions")?.optJSONObject(0) ?: return null
            val type = (comp.optJSONObject("status") ?: event.optJSONObject("status"))?.optJSONObject("type")
            val statusName = text(type, "name").orEmpty()
            val state = when {
                listOf("CANCELED", "CANCELLED", "POSTPONED", "SUSPENDED", "ABANDONED").any { statusName.contains(it, true) } -> GameState.OFF
                text(type, "state") == "in" -> GameState.LIVE
                text(type, "state") == "post" -> GameState.POST
                else -> GameState.PRE
            }
            val competitors = comp.optJSONArray("competitors") ?: return null
            var home: Side? = null
            var away: Side? = null
            for (i in 0 until competitors.length()) {
                val side = competitors.optJSONObject(i) ?: continue
                val team = side.optJSONObject("team") ?: continue
                val teamId = text(team, "id") ?: continue
                val name = text(team, "shortDisplayName") ?: text(team, "name") ?: continue
                val isHome = text(side, "homeAway") == "home"
                val teamInfo = TeamInfo(league.id, teamId, name, text(team, "displayName") ?: name,
                    text(team, "abbreviation") ?: name.take(3), text(team, "location"),
                    null, null, text(team, "logo"))
                val score = if (state == GameState.LIVE || state == GameState.POST) {
                    when (val value = side.opt("score")) {
                        is JSONObject -> text(value, "displayValue")
                        is Number, is String -> value.toString()
                        else -> null
                    }
                } else null
                val result = Side(teamInfo, score, null, side.optBoolean("winner", false), isHome)
                when (text(side, "homeAway")) {
                    "home" -> home = result
                    "away" -> away = result
                }
            }
            val h = home ?: return null
            val a = away ?: return null
            val broadcasters = linkedSetOf<String>()
            comp.optJSONArray("broadcasts")?.let { array ->
                for (i in 0 until array.length()) {
                    val names = array.optJSONObject(i)?.optJSONArray("names") ?: continue
                    for (j in 0 until names.length()) names.optString(j).takeIf { it.isNotBlank() }?.let(broadcasters::add)
                }
            }
            comp.optJSONArray("geoBroadcasts")?.let { array ->
                for (i in 0 until array.length()) text(array.optJSONObject(i)?.optJSONObject("media"), "shortName")?.let(broadcasters::add)
            }
            return SportsEvent(id = "espn:${league.id}:$id", leagueId = league.id, startMs = start,
                hasTime = true, state = state, title = text(event, "name") ?: "${a.team.fullName} at ${h.team.fullName}",
                subtitle = text(comp.optJSONObject("venue"), "fullName"),
                status = text(type, "shortDetail") ?: text(type, "description"),
                away = a, home = h, broadcasts = broadcasters.toList(), espnId = id)
        }

        private fun parseTime(raw: String?): Long? {
            if (raw == null) return null
            for (pattern in listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mmXXX")) {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val pos = java.text.ParsePosition(0)
                val date = fmt.parse(raw, pos)
                if (date != null && pos.index == raw.length) return date.time
            }
            return null
        }
    }
}
