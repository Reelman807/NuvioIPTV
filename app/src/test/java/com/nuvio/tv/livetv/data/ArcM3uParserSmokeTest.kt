package com.nuvio.tv.livetv.data

import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Test

class ArcM3uParserSmokeTest {
    @Test
    fun parsesUserPlaylistAndEpgMetadata() {
        val input = """
            #EXTM3U x-tvg-url="https://example.com/guide.xml"
            #EXTINF:-1 tvg-id="demo" group-title="Sports",Demo channel
            https://example.com/live.m3u8
        """.trimIndent()
        val playlist = M3uParser.parse(StringReader(input).buffered())
        assertEquals(listOf("https://example.com/guide.xml"), playlist.epgUrls)
        val channel = playlist.entries.single()
        assertEquals("demo", channel.tvgId)
        assertEquals("Sports", channel.group)
        assertEquals("Demo channel", channel.name)
        assertEquals("https://example.com/live.m3u8", channel.url)
    }

    @Test
    fun skipFilterDoesNotIncludeUnwantedEntries() {
        val input = """
            #EXTM3U
            #EXTINF:-1,Live
            https://example.com/live.m3u8
            #EXTINF:-1,Movie
            https://example.com/movie.mp4
        """.trimIndent()
        val playlist = M3uParser.parse(StringReader(input).buffered()) { it.endsWith(".mp4") }
        assertEquals(listOf("Live"), playlist.entries.map { it.name })
    }
}
