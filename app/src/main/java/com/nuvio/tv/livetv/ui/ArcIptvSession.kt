package com.nuvio.tv.livetv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.tv.livetv.data.M3uEntry

/** Owned by the navigation session, never persisted or sent in navigation arguments. */
internal class ArcIptvSession {
    var channels by mutableStateOf(emptyList<M3uEntry>())
}
