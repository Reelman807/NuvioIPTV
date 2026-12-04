package com.nuvio.tv.livetv.data

import com.nuvio.tv.livetv.model.PlaylistSource
import java.io.StringReader
import java.io.StringWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamPlaylistReaderTest {
    private val source = PlaylistSource("test", "Test", "",
        xtreamServer = "https://example.test", xtreamUsername = "viewer", xtreamPassword = "p+3")

    @Test fun readsArrayAndKeyedObject() {
        val channel = """{"stream_id":42,"name":"Demo","category_id":"1","epg_channel_id":"demo","tv_archive":1,"tv_archive_duration":3}"""
        for (json in listOf("[$channel]", """{"0":$channel}""")) {
            val output = StringWriter()
            assertEquals(1, XtreamPlaylistReader.write(source, StringReader(json), output,
                mapOf("1" to "Sports"), setOf("m3u8")))
            val parsed = M3uParser.parse(StringReader(output.toString()).buffered())
            val entry = parsed.entries.single()
            assertEquals("demo", entry.tvgId)
            assertEquals("Sports", entry.group)
            assertTrue(entry.url.endsWith("/42.m3u8"))
            assertEquals(3, entry.catchup?.days)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesEmptyResponse() {
        XtreamPlaylistReader.write(source, StringReader("[]"), StringWriter(), emptyMap())
    }
}
