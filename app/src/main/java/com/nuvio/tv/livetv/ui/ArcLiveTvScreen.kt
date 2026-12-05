package com.nuvio.tv.livetv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.livetv.data.IptvProviderClient
import com.nuvio.tv.livetv.data.M3uEntry
import com.nuvio.tv.livetv.model.PlaylistSource
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Initial on-device preview: manual M3U/Xtream import, category browsing and live playback.
 * The donor's full guide, sports hub, persistence and multiview will be integrated separately.
 * Credentials stay in this screen's memory and are not put into navigation arguments.
 */
@Composable
internal fun ArcLiveTvScreen(session: ArcIptvSession, showBuiltInHeader: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { IptvProviderClient() }
    val contentFocus = LocalContentFocusRequester.current
    var xtream by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val channels = session.channels
    var group by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf<M3uEntry?>(null) }
    var editing by remember { mutableStateOf(channels.isEmpty()) }

    playing?.let { channel ->
        BackHandler { playing = null }
        ArcLivePlayer(channel, onBack = { playing = null })
        return
    }
    Column(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)
        .padding(start = 28.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showBuiltInHeader) Text("Live TV", style = MaterialTheme.typography.headlineMedium,
            color = NuvioTheme.colors.TextPrimary)
        if (editing) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add your IPTV provider", color = NuvioTheme.colors.TextPrimary,
                    style = MaterialTheme.typography.titleLarge)
                Text("Use a playlist or account you are authorized to access. Preview: channels are kept while the app session is open; login details are not saved.",
                    color = NuvioTheme.colors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiveButton(if (!xtream) "M3U (selected)" else "M3U",
                        modifier = Modifier.focusRequester(contentFocus), enabled = !loading) { xtream = false }
                    LiveButton(if (xtream) "Xtream Codes (selected)" else "Xtream Codes",
                        enabled = !loading) { xtream = true }
                }
                LiveField(address, { address = it }, if (xtream) "Server URL" else "M3U playlist URL", secret = !xtream)
                if (xtream) {
                    LiveField(username, { username = it }, "Username")
                    LiveField(password, { password = it }, "Password", secret = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiveButton(if (loading) "Importing channels..." else "Import channels",
                        enabled = !loading && address.isNotBlank()) {
                        loading = true
                        message = null
                        val source = if (xtream) PlaylistSource("preview", "IPTV", "",
                            xtreamServer = address, xtreamUsername = username, xtreamPassword = password)
                        else PlaylistSource("preview", "IPTV", address)
                        scope.launch {
                            try {
                                val result = client.load(source, context.cacheDir)
                                session.channels = result.channelList.entries
                                group = null
                                query = ""
                                editing = false
                                message = "${channels.size} channels imported"
                            } catch (e: CancellationException) { throw e }
                            catch (e: IptvProviderClient.ProviderError) { message = e.message }
                            catch (_: Exception) { message = "Unable to import channels" }
                            finally { loading = false }
                        }
                    }
                    if (channels.isNotEmpty()) LiveButton("Back to channels", enabled = !loading) { editing = false }
                }
            }
        } else {
            val groups = remember(channels) { channels.mapNotNull { it.group }.distinct().sorted() }
            val visible = remember(channels, group, query) {
                channels.filter { (group == null || it.group == group) && it.name.contains(query, true) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LiveButton("Change provider", Modifier.focusRequester(contentFocus)) { editing = true }
                Text("${visible.size} channels", color = NuvioTheme.colors.TextSecondary)
            }
            LiveField(query, { query = it }, "Search channels")
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                LazyColumn(Modifier.width(180.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { LiveButton(if (group == null) "All channels •" else "All channels", Modifier.fillMaxWidth()) { group = null } }
                    items(groups) { name ->
                        LiveButton(if (group == name) "$name •" else name, Modifier.fillMaxWidth()) { group = name }
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(visible) { channel ->
                        LiveButton(channel.name, Modifier.fillMaxWidth()) {
                            if (channel.drm != null) message = "Protected channels are not supported in this preview"
                            else if (!channel.url.startsWith("http://", true) && !channel.url.startsWith("https://", true))
                                message = "This channel format is not supported in the preview"
                            else { message = null; playing = channel }
                        }
                    }
                }
            }
        }
        message?.let { Text(it, color = NuvioTheme.colors.TextSecondary) }
    }
}

@Composable
private fun LiveField(value: String, onChange: (String) -> Unit, label: String, secret: Boolean = false) {
    OutlinedTextField(value = value, onValueChange = onChange, singleLine = true,
        label = { androidx.compose.material3.Text(label) },
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = NuvioTheme.colors.TextPrimary,
            unfocusedTextColor = NuvioTheme.colors.TextPrimary,
            focusedBorderColor = NuvioTheme.colors.Secondary,
            unfocusedBorderColor = NuvioTheme.colors.TextSecondary,
            focusedLabelColor = NuvioTheme.colors.Secondary,
            unfocusedLabelColor = NuvioTheme.colors.TextSecondary))
}

@Composable
private fun LiveButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier, enabled = enabled,
        colors = ButtonDefaults.colors(containerColor = NuvioTheme.colors.BackgroundCard,
            contentColor = NuvioTheme.colors.TextPrimary,
            focusedContainerColor = NuvioTheme.colors.Secondary,
            focusedContentColor = NuvioTheme.colors.OnSecondary)) {
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun ArcLivePlayer(channel: M3uEntry, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var error by remember(channel) { mutableStateOf(false) }
    val player = remember(channel) {
        val factory = DefaultHttpDataSource.Factory().setDefaultRequestProperties(channel.headers)
        ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(factory)).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(exception: PlaybackException) { error = true }
            })
            setMediaItem(MediaItem.fromUri(channel.url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); player.release() }
    }
    Column(Modifier.fillMaxSize().background(NuvioTheme.colors.Background).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LiveButton("Back to channels", onClick = onBack)
            Text(channel.name, color = NuvioTheme.colors.TextPrimary)
        }
        AndroidView(factory = { PlayerView(it).apply { useController = true; this.player = player } },
            update = { it.player = player }, modifier = Modifier.weight(1f).fillMaxWidth())
        if (error) Text("Unable to play this channel", color = NuvioTheme.colors.TextPrimary)
    }
}
