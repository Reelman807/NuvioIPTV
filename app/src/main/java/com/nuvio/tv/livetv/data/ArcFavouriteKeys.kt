package com.nuvio.tv.livetv.data

import java.security.MessageDigest

/** No playback URL or request headers are stored in the favourites preference. */
internal object ArcFavouriteKeys {
    fun channel(entry: M3uEntry): String {
        val fields = listOf(entry.tvgId.orEmpty(), entry.name, entry.group.orEmpty())
        val key = fields.joinToString("") { "${it.length}:$it" }
        return MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
