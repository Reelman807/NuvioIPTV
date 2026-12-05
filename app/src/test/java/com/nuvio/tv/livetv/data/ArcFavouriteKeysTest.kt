package com.nuvio.tv.livetv.data

import org.junit.Assert.*
import org.junit.Test

class ArcFavouriteKeysTest {
    @Test fun sameChannelSurvivesCredentialAndUrlChanges() {
        val entry = M3uEntry("Sports", "sports1", null, null, "Sports", null,
            "https://example.test/user/password/1.ts", mapOf("Authorization" to "secret"), null)
        val changed = entry.copy(url = "https://other.test/1.ts", headers = emptyMap())
        assertEquals(ArcFavouriteKeys.channel(entry), ArcFavouriteKeys.channel(changed))
        assertNotEquals(ArcFavouriteKeys.channel(entry), ArcFavouriteKeys.channel(entry.copy(name = "Sports 2")))
        assertEquals(64, ArcFavouriteKeys.channel(entry).length)
        assertFalse(ArcFavouriteKeys.channel(entry).contains("password"))
    }
}
