package com.nuvio.tv.livetv.sports

import com.nuvio.tv.livetv.data.M3uEntry
import java.util.Locale

/**
 * Conservative name matching against the user's imported channels.
 * A matching network name alone cannot establish that a game is actually airing.
 */
internal object ArcBroadcasterMatcher {
    data class Match(val channel: M3uEntry, val broadcaster: String)
    private val regionPrefix = Regex("^(?:us|usa|ca|can|uk|gb|au|ie)\\s*[:|–-]\\s*", RegexOption.IGNORE_CASE)
    private val qualitySuffix = Regex("(?:\\s*[-|:()]?\\s+(?:hd|fhd|uhd|sd|4k|1080p|720p|hevc|h265|60fps)\\)?)+$", RegexOption.IGNORE_CASE)
    private val punctuation = Regex("[^a-z0-9+]+")
    private val spaces = Regex("\\s+")
    private fun key(raw: String): String {
        var s = raw.trim().lowercase(Locale.ROOT)
        s = s.replace(regionPrefix, "").replace(qualitySuffix, "")
        return s.replace(punctuation, " ").trim().replace(spaces, "")
    }

    fun match(broadcasts: List<String>, channels: List<M3uEntry>): List<Match> {
        val wanted = broadcasts.map { key(it) to it }.filter { it.first.length >= 2 }.toMap()
        if (wanted.isEmpty()) return emptyList()
        return channels.asSequence().filter { it.drm == null &&
            (it.url.startsWith("https://", true) || it.url.startsWith("http://", true)) }
            .mapNotNull { channel ->
                val names = listOfNotNull(channel.name, channel.tvgName).map(::key)
                val broadcast = names.firstNotNullOfOrNull { wanted[it] }
                broadcast?.let { Match(channel, it) }
            }.distinctBy { it.channel.url to it.channel.headers }.take(100).toList()
    }
}
