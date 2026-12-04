package com.nuvio.tv.livetv.data

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.nuvio.tv.livetv.model.PlaylistSource
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.Reader
import java.io.Writer

/**
 * Live stream JSON to M3U. Adapted from NuvioPlusIPTV's writeXtreamPlaylist.
 * Keep network requests and storage outside this parser so it can be tested separately.
 */
internal object XtreamPlaylistReader {
    fun extension(source: PlaylistSource, allowed: Set<String>): String =
        when (source.streamFormat) {
            "ts" -> "ts"
            "m3u8" -> "m3u8"
            else -> if ("ts" !in allowed && "m3u8" in allowed) "m3u8" else "ts"
        }

    fun write(source: PlaylistSource, input: Reader, output: Writer,
              categories: Map<String, String>, allowed: Set<String> = emptySet()): Int {
        require(source.isXtream)
        val base = source.xtreamBase().toHttpUrl()
        val ext = extension(source, allowed)
        output.write("#EXTM3U\n")
        var count = 0
        JsonReader(input).use { reader ->
            val keyed = reader.peek() == JsonToken.BEGIN_OBJECT
            if (keyed) reader.beginObject() else reader.beginArray()
            while (reader.hasNext()) {
                if (keyed) reader.nextName()
                if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                    reader.skipValue()
                    continue
                }
                val fields = HashMap<String, String>()
                reader.beginObject()
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    when (reader.peek()) {
                        JsonToken.STRING, JsonToken.NUMBER -> fields[key] = reader.nextString()
                        JsonToken.BOOLEAN -> fields[key] = reader.nextBoolean().toString()
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                val id = fields["stream_id"]?.takeIf { it.isNotBlank() && it.all(Char::isDigit) } ?: continue
                val title = clean(fields["name"].orEmpty()).ifBlank { "Channel $id" }
                val attrs = buildString {
                    fun attr(key: String, value: String?) {
                        if (!value.isNullOrBlank()) append(" $key=\"${clean(value).replace('"', '\'')}\"")
                    }
                    attr("tvg-id", fields["epg_channel_id"])
                    attr("tvg-name", title)
                    attr("tvg-logo", fields["stream_icon"])
                    attr("group-title", categories[fields["category_id"]] ?: "Uncategorized")
                    attr("tvg-chno", fields["num"])
                    attr("tvg-language", sequenceOf("audio_language", "tvg_language", "language")
                        .mapNotNull(fields::get).firstOrNull { it.isNotBlank() }?.take(256))
                    if (fields["tv_archive"] in setOf("1", "true")) {
                        attr("catchup", "xc")
                        attr("catchup-days", fields["tv_archive_duration"]?.takeIf { it != "0" } ?: "1")
                    }
                }
                val url = base.newBuilder().addPathSegment("live")
                    .addPathSegment(source.xtreamUsername.trim())
                    .addPathSegment(source.xtreamPassword.trim())
                    .addPathSegment("$id.$ext").build()
                output.write("#EXTINF:-1$attrs,$title\n$url\n")
                count++
            }
            if (keyed) reader.endObject() else reader.endArray()
        }
        require(count > 0) { "The provider returned no live channels" }
        return count
    }

    private fun clean(value: String): String = value.replace('\n', ' ').replace('\r', ' ').trim()
}
