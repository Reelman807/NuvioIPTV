package com.nuvio.tv.livetv.sports

import org.junit.Assert.*
import org.junit.Test

class ArcSportsFeedTest {
    private val league = requireNotNull(SportsCatalog.league("hockey/nhl"))
    private val raw = """{"events":[{"id":"1","date":"2026-12-04T23:00Z","name":"Away at Home","competitions":[{"status":{"type":{"state":"in","name":"STATUS_IN_PROGRESS","shortDetail":"2nd"}},"competitors":[{"homeAway":"home","team":{"id":"h","name":"Home","abbreviation":"H"},"score":"3"},{"homeAway":"away","team":{"id":"a","name":"Away","abbreviation":"A"},"score":2}],"broadcasts":[{"names":["Demo TV"]}],"geoBroadcasts":[{"media":{"shortName":"Demo TV"}}]}]}]}"""

    @Test fun scoresAndBroadcasters() {
        val e = ArcSportsFeed.parse(league, raw).single()
        assertEquals(GameState.LIVE, e.state)
        assertEquals("3", e.home?.score)
        assertEquals("2", e.away?.score)
        assertTrue(e.hasScore)
        assertEquals(listOf("Demo TV"), e.broadcasts)
        assertEquals(1796425200000L, e.startMs)
    }
    @Test fun upcomingSuppressesScoresAndPostponedIsNotFinal() {
        val upcoming = ArcSportsFeed.parse(league, raw.replace("\"in\"", "\"pre\"")).single()
        assertEquals(GameState.PRE, upcoming.state)
        assertNull(upcoming.home?.score)
        val postponed = ArcSportsFeed.parse(league, raw.replace("STATUS_IN_PROGRESS", "STATUS_POSTPONED")).single()
        assertEquals(GameState.OFF, postponed.state)
    }
}
