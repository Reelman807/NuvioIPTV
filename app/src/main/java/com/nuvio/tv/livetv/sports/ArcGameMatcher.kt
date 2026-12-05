package com.nuvio.tv.livetv.sports

import com.nuvio.tv.livetv.data.M3uEntry
import com.nuvio.tv.livetv.model.EpgProgram
import kotlin.math.abs

/**
 * Preview matcher using NuvioPlusIPTV's team-name and whole-word normalization.
 * Require both teams in a guide title and an airing near the scheduled start.
 * Broadcaster-only suggestions stay explicitly separate and rank lower.
 */
internal object ArcGameMatcher {
    data class Match(val channel: M3uEntry, val program: EpgProgram?, val broadcaster: String?)
    private const val MINUTE = 60_000L
    private val excluded = listOf("replay", "encore", "highlights", "recap", "classic", "classics",
        "pre game", "pregame", "post game", "postgame", "preview", "condensed", "re air")
    private val matchup = listOf("vs", "versus", "v", "at")

    fun match(event: SportsEvent, channels: List<M3uEntry>,
              guide: Map<String, List<EpgProgram>>): List<Match> {
        val network = ArcBroadcasterMatcher.match(event.broadcasts, channels)
        val league = SportsCatalog.league(event.leagueId)
        val away = event.away?.team
        val home = event.home?.team
        val result = ArrayList<Match>()
        if (league != null && away != null && home != null) {
            val (aStrong, aWeak) = SportsCatalog.teamNames(away, league)
            val (hStrong, hWeak) = SportsCatalog.teamNames(home, league)
            // Shared aliases cannot count as evidence for both teams.
            val shared = (aStrong + aWeak).toSet().intersect((hStrong + hWeak).toSet())
            val a = aStrong.filterNot { it in shared }
            val h = hStrong.filterNot { it in shared }
            val aCity = aWeak.filterNot { it in shared }
            val hCity = hWeak.filterNot { it in shared }
            fun has(title: String, names: List<String>) = names.any { SportsCatalog.hasWord(title, it) }
            for (channel in channels) {
                if (channel.drm != null || !(channel.url.startsWith("https://", true) || channel.url.startsWith("http://", true))) continue
                val id = channel.tvgId ?: continue
                val shift = channel.tvgShiftMinutes.toLong() * MINUTE
                val best = guide[id].orEmpty().asSequence()
                    .map { if (shift == 0L) it else it.copy(startMs = it.startMs + shift, stopMs = it.stopMs + shift) }
                    .filter { p ->
                        abs(p.startMs - event.startMs) <= 90 * MINUTE &&
                            p.stopMs > event.startMs && p.stopMs > p.startMs
                    }
                    .filter { p ->
                        val title = SportsCatalog.norm(p.title)
                        val english = p.englishTitle?.let(SportsCatalog::norm) ?: title
                        if (excluded.any { SportsCatalog.hasWord(title, it) || SportsCatalog.hasWord(english, it) }) false
                        else listOf(title, english).any { t ->
                            val strongA = has(t, a)
                            val strongH = has(t, h)
                            val explicit = matchup.any { SportsCatalog.hasWord(t, it) }
                            val leagueWord = (league.guideWords + league.short).any {
                                SportsCatalog.hasWord(t, SportsCatalog.norm(it).trim())
                            }
                            (strongA && strongH) ||
                                (explicit && leagueWord && (strongA || has(t, aCity)) && (strongH || has(t, hCity)))
                        }
                    }.minByOrNull { abs(it.startMs - event.startMs) }
                if (best != null) result += Match(channel, best, null)
            }
        }
        val sorted = result.sortedBy { abs(requireNotNull(it.program).startMs - event.startMs) }
        return (sorted + network.map { Match(it.channel, null, it.broadcaster) })
            .distinctBy { it.channel.url to it.channel.headers }.take(100)
    }
}
