package com.nuvio.tv.livetv.sports

import com.nuvio.tv.livetv.data.M3uParser
import com.nuvio.tv.livetv.model.EpgProgram
import java.io.StringReader
import org.junit.Assert.*
import org.junit.Test

class ArcGameMatcherTest {
    private val start = 1800000000000L
    private val hour = 3600000L
    private fun side(id: String, nickname: String, city: String, home: Boolean) =
        Side(TeamInfo("hockey/nhl", id, nickname, "$city $nickname", id, city, null, null, null), null, null, false, home)
    private val game = SportsEvent("game", "hockey/nhl", start, true, GameState.PRE,
        "Flames at Oilers", null, null, side("CGY", "Flames", "Calgary", false),
        side("EDM", "Oilers", "Edmonton", true), broadcasts = listOf("ESPN"))
    private val channels = M3uParser.parse(StringReader("""
        #EXTM3U
        #EXTINF:-1 tvg-id="a",Sportsnet
        https://example.test/a
        #EXTINF:-1 tvg-id="b",ESPN HD
        https://example.test/b
        #EXTINF:-1 tvg-id="c",Replay TV
        https://example.test/c
        #EXTINF:-1 tvg-id="d",Other
        https://example.test/d
    """.trimIndent()).buffered()).entries

    @Test fun prioritizesMatchingGuideOverBroadcasterAndExcludesReplayAndWrongGame() {
        val result = ArcGameMatcher.match(game, channels, mapOf(
            "a" to listOf(EpgProgram(start, start + 3 * hour, "NHL: Calgary Flames vs Edmonton Oilers")),
            "c" to listOf(EpgProgram(start, start + 3 * hour, "Flames at Oilers Replay")),
            "d" to listOf(EpgProgram(start, start + 3 * hour, "Flames at Canucks"))
        ))
        assertEquals(listOf("Sportsnet", "ESPN HD"), result.map { it.channel.name })
        assertNotNull(result[0].program)
        assertNull(result[1].program)
        assertEquals("ESPN", result[1].broadcaster)
    }

    @Test fun rejectsWrongTimeAndSupportsLeagueQualifiedCityNames() {
        val result = ArcGameMatcher.match(game, channels, mapOf(
            "a" to listOf(EpgProgram(start + 4 * hour, start + 7 * hour, "Flames at Oilers")),
            "d" to listOf(EpgProgram(start, start + 3 * hour, "NHL: Calgary at Edmonton"))
        ))
        assertEquals(listOf("Other", "ESPN HD"), result.map { it.channel.name })
    }
}
