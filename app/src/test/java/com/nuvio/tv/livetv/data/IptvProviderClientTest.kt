package com.nuvio.tv.livetv.data

import com.nuvio.tv.livetv.model.PlaylistSource
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IptvProviderClientTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun importsOnlyLiveChannelsAndGuideUrls() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""
                #EXTM3U x-tvg-url="https://example.test/guide.xml"
                #EXTINF:-1,Live
                https://example.test/live/1.ts
                #EXTINF:-1,Movie
                https://example.test/movie/2.mp4
            """.trimIndent()))
            val result = IptvProviderClient().load(PlaylistSource("1", "Demo",
                server.url("/list.m3u").toString()), temp.root)
            assertEquals(listOf("Live"), result.channelList.entries.map { it.name })
            assertEquals(listOf("https://example.test/guide.xml"), result.guideUrls)
        }
    }

    @Test fun importsXtreamChannelsUsingAccountFormats() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"user_info":{"auth":1,"status":"Active","allowed_output_formats":["m3u8"]},"server_info":{"timezone":"UTC"}}"""))
            server.enqueue(MockResponse().setBody("""[{"category_id":"1","category_name":"Sports"}]"""))
            server.enqueue(MockResponse().setBody("""[{"stream_id":7,"name":"Demo","category_id":"1"}]"""))
            val source = PlaylistSource("1", "Demo", "", xtreamServer = server.url("/").toString(),
                xtreamUsername = "viewer", xtreamPassword = "secret")
            val result = IptvProviderClient().load(source, temp.root)
            assertEquals("Sports", result.channelList.entries.single().group)
            assertTrue(result.channelList.entries.single().url.endsWith("/7.m3u8"))
            assertEquals("UTC", result.serverTimezone)
            assertEquals("get_live_streams", server.takeRequest().let { server.takeRequest(); server.takeRequest() }.requestUrl?.queryParameter("action"))
        }
    }
}
