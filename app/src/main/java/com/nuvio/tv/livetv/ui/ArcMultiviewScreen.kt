package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.livetv.data.M3uEntry
import com.nuvio.tv.ui.theme.NuvioTheme

/** Explicitly opt in to two simultaneous streams. Release both on leaving this screen. */
@Composable
internal fun ArcMultiviewScreen(session: ArcIptvSession, onBack: () -> Unit) {
    val focus = LocalContentFocusRequester.current
    val channels = session.multiview
    var started by remember(channels) { mutableStateOf(false) }
    var audio by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(NuvioTheme.colors.Background).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiveButton("Back", Modifier.focusRequester(focus), onClick = onBack)
            Text("Multiview", style = MaterialTheme.typography.headlineMedium, color = NuvioTheme.colors.TextPrimary)
            if (started) {
                LiveButton("Stop") { started = false }
                LiveButton(if (audio == 0) "Audio: left" else "Audio: right") { audio = 1 - audio }
            }
        }
        if (!started) {
            Text("Choose two channels using + in Live TV or Sports. Both streams count toward your provider's connection limit.",
                color = NuvioTheme.colors.TextSecondary)
            for (channel in channels) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(channel.name, Modifier.weight(1f), color = NuvioTheme.colors.TextPrimary)
                    LiveButton("Remove") { session.toggleMultiview(channel) }
                }
            }
            LiveButton("Start two streams", enabled = channels.size == 2) { audio = 0; started = true }
        } else {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                channels.forEachIndexed { index, channel ->
                    key(channel.url, channel.headers) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(channel.name, color = NuvioTheme.colors.TextPrimary, maxLines = 1)
                            ArcMultiviewTile(channel, audio == index, Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun ArcMultiviewTile(channel: M3uEntry, audible: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var error by remember(channel) { mutableStateOf(false) }
    val player = remember(channel) {
        val factory = DefaultHttpDataSource.Factory().setDefaultRequestProperties(channel.headers)
        ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(factory)).build().apply {
            volume = if (audible) 1f else 0f
            addListener(object : Player.Listener {
                override fun onPlayerError(exception: PlaybackException) { error = true }
            })
            setMediaItem(MediaItem.fromUri(channel.url))
            prepare()
            playWhenReady = true
        }
    }
    SideEffect { player.volume = if (audible) 1f else 0f }
    DisposableEffect(player, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.stop()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); player.release() }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(factory = { PlayerView(it).apply { useController = false; this.player = player; isFocusable = false } },
            update = { it.player = player }, modifier = Modifier.fillMaxSize())
        if (error) Text("Stream unavailable", color = NuvioTheme.colors.TextPrimary)
    }
}
