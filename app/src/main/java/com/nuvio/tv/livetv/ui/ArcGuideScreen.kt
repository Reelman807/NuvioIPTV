package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.livetv.data.ArcGuideTimeline
import com.nuvio.tv.livetv.data.M3uEntry
import com.nuvio.tv.livetv.model.EpgProgram
import com.nuvio.tv.ui.theme.NuvioTheme
import java.text.DateFormat
import java.util.Date

/** Paged time grid, designed for TV directional focus and small playback devices. */
@Composable
internal fun ArcGuideScreen(channels: List<M3uEntry>, guide: Map<String, List<EpgProgram>>,
                            loadedAt: Long, onBack: () -> Unit, onPlay: (M3uEntry) -> Unit) {
    val focus = LocalContentFocusRequester.current
    val base = remember(loadedAt) { loadedAt.takeIf { it > 0L } ?: System.currentTimeMillis() }
    var page by remember(base) { mutableIntStateOf(((System.currentTimeMillis() - base) / ArcGuideTimeline.PAGE).toInt().coerceIn(0, 5)) }
    val from = base + page * ArcGuideTimeline.PAGE
    val to = from + ArcGuideTimeline.PAGE
    val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    var selected by remember { mutableStateOf<EpgProgram?>(null) }
    var selectedChannel by remember { mutableStateOf<M3uEntry?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(30_000)
        }
    }
    Column(Modifier.fillMaxSize().background(NuvioTheme.colors.Background).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveButton("Back", Modifier.focusRequester(focus), onClick = onBack)
            Text("TV guide", color = NuvioTheme.colors.TextPrimary, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.weight(1f))
            LiveButton("Earlier", enabled = page > 0) { page-- }
            LiveButton("Now") {
                page = ((now - base) / ArcGuideTimeline.PAGE).toInt().coerceIn(0, 5)
            }
            LiveButton("Later", enabled = page < 5) { page++ }
        }
        Text(DateFormat.getDateInstance().format(Date(from)) + "  ·  " + fmt.format(Date(from)) + " – " + fmt.format(Date(to)),
            color = NuvioTheme.colors.TextSecondary)
        val labelWidth = 180.dp
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Channel", Modifier.width(labelWidth).padding(6.dp), color = NuvioTheme.colors.TextSecondary)
            for (slot in 0..3) {
                Text(fmt.format(Date(from + slot * ArcGuideTimeline.PAGE / 4)),
                    Modifier.weight(1f).padding(6.dp), color = NuvioTheme.colors.TextSecondary)
            }
        }
        if (channels.isEmpty()) Text("No channels in this category or search.", color = NuvioTheme.colors.TextSecondary)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(channels) { channel ->
                val cells = remember(channel, guide, from, to) {
                    ArcGuideTimeline.cells(guide[channel.tvgId].orEmpty(), from, to, channel.tvgShiftMinutes)
                }
                Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                    GuideCell(channel.name, Modifier.width(labelWidth).fillMaxHeight(), false) {
                        selectedChannel = channel
                        selected = null
                        onPlay(channel)
                    }
                    for (cell in cells) {
                        val fraction = ((cell.to - cell.from).toDouble() / (to - from)).toFloat()
                        val programme = cell.programme
                        Box(Modifier.weight(fraction).fillMaxHeight().padding(start = 2.dp)) {
                            if (programme == null) {
                                Box(Modifier.fillMaxSize().background(NuvioTheme.colors.BackgroundCard, RoundedCornerShape(6.dp)).padding(5.dp),
                                    contentAlignment = Alignment.CenterStart) {
                                    Text("No listing", color = NuvioTheme.colors.TextSecondary, maxLines = 1, overflow = TextOverflow.Clip)
                                }
                            } else GuideCell(programme.title, Modifier.fillMaxSize(), programme.isLive(now)) {
                                selected = programme
                                selectedChannel = channel
                            }
                        }
                    }
                }
            }
        }
        val programme = selected
        val channel = selectedChannel
        if (programme != null && channel != null) {
            Text(programme.title, color = NuvioTheme.colors.TextPrimary, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${channel.name} · ${fmt.format(Date(programme.startMs))} – ${fmt.format(Date(programme.stopMs))}",
                    color = NuvioTheme.colors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (programme.isLive(now)) LiveButton("Watch live") { onPlay(channel) }
                LiveButton("Close details") { selected = null; selectedChannel = null }
            }
            programme.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = NuvioTheme.colors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        } else Text("Select a programme for details, or select a channel to watch live.",
            color = NuvioTheme.colors.TextSecondary)
    }
}

@Composable
private fun GuideCell(label: String, modifier: Modifier, live: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
        shape = ButtonDefaults.shape(RoundedCornerShape(6.dp)),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        colors = ButtonDefaults.colors(
            containerColor = if (live) NuvioTheme.colors.Secondary.copy(alpha = 0.25f) else NuvioTheme.colors.BackgroundCard,
            contentColor = NuvioTheme.colors.TextPrimary,
            focusedContainerColor = NuvioTheme.colors.Secondary, focusedContentColor = NuvioTheme.colors.OnSecondary)) {
        Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}
