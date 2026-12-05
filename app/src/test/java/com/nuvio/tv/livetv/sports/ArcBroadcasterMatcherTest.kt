package com.nuvio.tv.livetv.sports

import com.nuvio.tv.livetv.data.M3uParser
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Test

class ArcBroadcasterMatcherTest {
    @Test fun matchesOnlySameNetworkAndKeepsNumberedAndPlusNetworksSeparate() {
        val entries = M3uParser.parse(StringReader("""
            #EXTM3U
            #EXTINF:-1,US: ESPN HD
            https://example.test/1
            #EXTINF:-1,ESPN2
            https://example.test/2
            #EXTINF:-1,ESPN+
            https://example.test/3
            #EXTINF:-1,CA: TSN 1 FHD
            https://example.test/4
            #EXTINF:-1,TSN 2
            https://example.test/5
        """.trimIndent()).buffered()).entries
        assertEquals(listOf("US: ESPN HD", "CA: TSN 1 FHD"),
            ArcBroadcasterMatcher.match(listOf("ESPN", "TSN1"), entries).map { it.channel.name })
        assertEquals(listOf("ESPN+"), ArcBroadcasterMatcher.match(listOf("ESPN+"), entries).map { it.channel.name })
        assertEquals(emptyList<String>(), ArcBroadcasterMatcher.match(listOf("Other"), entries).map { it.channel.name })
    }
}
