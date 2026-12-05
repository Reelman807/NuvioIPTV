package com.nuvio.tv.livetv.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.tv.livetv.data.M3uEntry
import com.nuvio.tv.livetv.data.ArcFavouriteKeys

/** Credentials and stream URLs stay in the navigation session. Only favourite identifiers are saved. */
internal class ArcIptvSession(context: Context) {
    private val prefs = context.getSharedPreferences("arc_iptv_favourites", Context.MODE_PRIVATE)
    var favouriteChannels by mutableStateOf(prefs.getStringSet("channels", emptySet()).orEmpty().toSet())
        private set
    var favouriteTeams by mutableStateOf(prefs.getStringSet("teams", emptySet()).orEmpty().toSet())
        private set
    var channels by mutableStateOf(emptyList<M3uEntry>())
    var source: com.nuvio.tv.livetv.model.PlaylistSource? by mutableStateOf(null)
    var guideUrls by mutableStateOf(emptyList<String>())
    var guide by mutableStateOf(emptyMap<String, List<com.nuvio.tv.livetv.model.EpgProgram>>())
    var guideTime by mutableStateOf(0L)
    var multiview by mutableStateOf(emptyList<M3uEntry>())

    fun isFavourite(channel: M3uEntry) = ArcFavouriteKeys.channel(channel) in favouriteChannels
    fun toggleFavourite(channel: M3uEntry) {
        val id = ArcFavouriteKeys.channel(channel)
        favouriteChannels = if (id in favouriteChannels) favouriteChannels - id else favouriteChannels + id
        prefs.edit().putStringSet("channels", favouriteChannels).apply()
    }
    fun toggleTeam(key: String) {
        favouriteTeams = if (key in favouriteTeams) favouriteTeams - key else favouriteTeams + key
        prefs.edit().putStringSet("teams", favouriteTeams).apply()
    }
    fun canPlay(channel: M3uEntry) = channel.drm == null &&
        (channel.url.startsWith("http://", true) || channel.url.startsWith("https://", true))
    fun inMultiview(channel: M3uEntry) = multiview.any { it.url == channel.url && it.headers == channel.headers }
    fun toggleMultiview(channel: M3uEntry) {
        if (inMultiview(channel)) multiview = multiview.filterNot { it.url == channel.url && it.headers == channel.headers }
        else if (multiview.size < 2 && canPlay(channel)) multiview = multiview + channel
    }
}
