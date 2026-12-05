package com.nuvio.tv.livetv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.livetv.sports.ArcSportsFeed
import com.nuvio.tv.livetv.sports.ArcGameMatcher
import com.nuvio.tv.livetv.data.IptvProviderClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import com.nuvio.tv.livetv.data.M3uEntry
import com.nuvio.tv.livetv.sports.GameState
import com.nuvio.tv.livetv.sports.SportsEvent
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.CancellationException
import java.text.DateFormat
import java.util.Date

/** Initial Sports route. Broadcaster names are listings, not verified playable channels. */
@Composable
internal fun ArcSportsScreen(session: ArcIptvSession, showBuiltInHeader: Boolean = true, onOpenLiveTv: () -> Unit) {
    val leagues = remember { ArcSportsFeed.leagues }
    val scope = rememberCoroutineScope()
    val guideClient = remember { IptvProviderClient() }
    var guideLoading by remember { mutableStateOf(false) }
    var guideMessage by remember { mutableStateOf<String?>(null) }
    val feed = remember { ArcSportsFeed() }
    val focus = LocalContentFocusRequester.current
    var league by remember { mutableStateOf(leagues.firstOrNull()) }
    var refresh by remember { mutableIntStateOf(0) }
    var events by remember { mutableStateOf(emptyList<SportsEvent>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var hideScores by remember { mutableStateOf(false) }
    var favouritesOnly by remember { mutableStateOf(false) }
    var showMultiview by remember { mutableStateOf(false) }
    var selectedEvent by remember { mutableStateOf<SportsEvent?>(null) }
    var playing by remember { mutableStateOf<M3uEntry?>(null) }
    LaunchedEffect(league, refresh) {
        val selected = league ?: return@LaunchedEffect
        loading = true
        error = false
        events = emptyList()
        try { events = feed.load(selected) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = true }
        finally { loading = false }
    }
    if (showMultiview) {
        BackHandler { showMultiview = false }
        ArcMultiviewScreen(session, onBack = { showMultiview = false })
        return
    }
    playing?.let { channel ->
        BackHandler { playing = null }
        ArcLivePlayer(channel, onBack = { playing = null })
        return
    }
    val game = selectedEvent
    if (game != null) {
        BackHandler { selectedEvent = null }
        var matches by remember(game) { mutableStateOf(emptyList<ArcGameMatcher.Match>()) }
        var matching by remember(game) { mutableStateOf(true) }
        val channels = session.channels
        val guide = session.guide
        LaunchedEffect(game, channels, guide) {
            matching = true
            matches = withContext(Dispatchers.Default) { ArcGameMatcher.match(game, channels, guide) }
            matching = false
        }
        Column(Modifier.fillMaxSize().background(NuvioTheme.colors.Background).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SportsButton("Back to games", Modifier.focusRequester(focus)) { selectedEvent = null }
            Text(game.title, style = MaterialTheme.typography.headlineMedium, color = NuvioTheme.colors.TextPrimary)
            Text("Guide matches first · playback availability is not verified", color = NuvioTheme.colors.TextSecondary)
            if (session.channels.isEmpty()) Text("Import your authorized IPTV playlist first.", color = NuvioTheme.colors.TextPrimary)
            else if (matching) Text("Finding matching channels…", color = NuvioTheme.colors.TextSecondary)
            else if (matches.isEmpty()) Text("No guide or broadcaster matches found. Browse your channels manually.", color = NuvioTheme.colors.TextPrimary)
            if (session.guide.isEmpty() && session.guideUrls.isNotEmpty()) {
                Text("Refresh the guide to look for the game itself.", color = NuvioTheme.colors.TextSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SportsButton("Open Live TV") { onOpenLiveTv() }
                SportsButton("Multiview (${session.multiview.size}/2)") { showMultiview = true }
                if (session.guideUrls.isNotEmpty() && !guideLoading) SportsButton("Refresh guide") {
                    val source = session.source ?: return@SportsButton
                    guideLoading = true
                    guideMessage = null
                    scope.launch {
                        try {
                            val at = System.currentTimeMillis()
                            val result = guideClient.loadGuide(source, session.guideUrls,
                                session.channels.mapNotNull { it.tvgId }.toSet(), at)
                            if (session.source == source) {
                                session.guide = result
                                session.guideTime = at
                                guideMessage = if (result.isEmpty()) "No matching guide listings" else "Guide refreshed"
                            }
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { guideMessage = "Unable to refresh the guide" }
                        finally { guideLoading = false }
                    }
                }
            }
            if (guideLoading) Text("Loading programme guide…", color = NuvioTheme.colors.TextSecondary)
            guideMessage?.let { Text(it, color = NuvioTheme.colors.TextSecondary) }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matches) { match ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SportsButton(match.channel.name, Modifier.weight(1f)) { playing = match.channel }
                            if (session.inMultiview(match.channel) || session.multiview.size < 2) {
                                SportsButton(if (session.inMultiview(match.channel)) "Remove" else "+ Multiview") {
                                    session.toggleMultiview(match.channel)
                                }
                            }
                        }
                        Text(match.program?.let {
                            "Guide: ${it.title} · " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it.startMs))
                        } ?: "Broadcaster suggestion: ${match.broadcaster.orEmpty()}", color = NuvioTheme.colors.TextSecondary)
                    }
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(NuvioTheme.colors.Background)
        .padding(start = 28.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showBuiltInHeader) Text("Sports", style = MaterialTheme.typography.headlineMedium,
            color = NuvioTheme.colors.TextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SportsButton("Refresh", Modifier.focusRequester(focus)) { refresh++ }
            SportsButton(if (hideScores) "Show scores" else "Hide scores") { hideScores = !hideScores }
            SportsButton("Open Live TV") { onOpenLiveTv() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SportsButton(if (favouritesOnly) "My teams •" else "My teams") { favouritesOnly = !favouritesOnly }
            SportsButton("Multiview (${session.multiview.size}/2)") { showMultiview = true }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(leagues) { item ->
                SportsButton(if (item == league) "${item.short} •" else item.short) { league = item }
            }
        }
        Text("Game schedules and listed broadcasters · ESPN", color = NuvioTheme.colors.TextSecondary)
        val visibleEvents = if (favouritesOnly) events.filter { event ->
            event.sides.any { it.team.key in session.favouriteTeams }
        } else events
        when {
            loading -> Text("Loading events…", color = NuvioTheme.colors.TextPrimary)
            error -> Text("Unable to load sports events. Try Refresh.", color = NuvioTheme.colors.TextPrimary)
            visibleEvents.isEmpty() -> Text(if (favouritesOnly) "No games for your favourite teams in this league. Turn off My teams to follow a team." else "No events listed for these dates.", color = NuvioTheme.colors.TextSecondary)
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(visibleEvents, key = { it.id }) { event ->
                    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(event.startMs))
                    val state = when (event.state) {
                        GameState.LIVE -> "LIVE"
                        GameState.POST -> "Final"
                        GameState.OFF -> event.status ?: "Not playing"
                        GameState.PRE -> "Upcoming"
                    }
                    Column(Modifier.fillMaxWidth().background(NuvioTheme.colors.BackgroundCard,
                        androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("$state  ·  $date", color = if (event.state == GameState.LIVE) NuvioTheme.colors.Secondary else NuvioTheme.colors.TextSecondary)
                        Text(event.title, style = MaterialTheme.typography.titleLarge, color = NuvioTheme.colors.TextPrimary)
                        if (!hideScores && event.hasScore) Text(
                            "${event.away?.team?.abbr} ${event.away?.score}  —  ${event.home?.score} ${event.home?.team?.abbr}",
                            color = NuvioTheme.colors.TextPrimary)
                        if (event.state == GameState.LIVE && !hideScores) event.status?.let {
                            Text(it, color = NuvioTheme.colors.TextSecondary)
                        }
                        Text(if (event.broadcasts.isEmpty()) "No broadcasters listed" else "Listed: ${event.broadcasts.joinToString(" · ")}",
                            color = NuvioTheme.colors.TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            event.sides.forEach { side ->
                                val team = side.team
                                SportsButton((if (team.key in session.favouriteTeams) "★ " else "☆ ") + team.abbr) {
                                    session.toggleTeam(team.key)
                                }
                            }
                        }
                        if (event.state == GameState.LIVE || event.state == GameState.PRE) {
                            SportsButton("Find my channels") { selectedEvent = event }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SportsButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier, colors = ButtonDefaults.colors(
        containerColor = NuvioTheme.colors.BackgroundCard, contentColor = NuvioTheme.colors.TextPrimary,
        focusedContainerColor = NuvioTheme.colors.Secondary, focusedContentColor = NuvioTheme.colors.OnSecondary)) {
        Text(label)
    }
}
