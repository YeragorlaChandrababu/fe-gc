package com.fegc.gullycricket.ui

import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.key
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.animation.animateContentSize
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import com.fegc.gullycricket.domain.model.PublicMatch
import com.fegc.gullycricket.domain.model.PublicTournament
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicContentScreen(
    viewModel: PublicContentViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.setSharedScoresVisible(true)
        onStopOrDispose { viewModel.setSharedScoresVisible(false) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableStateOf("Matches") }
    var matchFilter by rememberSaveable { mutableStateOf("All") }
    var selectedMatchId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailTab by rememberSaveable { mutableStateOf("Live") }
    fun matchesSearch(match: PublicMatch) = query.isBlank() ||
        listOf(match.homeTeam, match.awayTeam, match.venue).any { it.contains(query, ignoreCase = true) }
    fun statusMatches(match: PublicMatch) = when (matchFilter) {
        "Live" -> match.statusLabel() != "FINAL"
        "Final" -> match.statusLabel() == "FINAL"
        else -> true
    }
    val publicMatches = state.matches.filter { matchesSearch(it) && statusMatches(it) }.sortedByDescending { it.updatedAt }
    val sharedMatches = state.sharedMatches.filter { matchesSearch(it) && statusMatches(it) }.sortedByDescending { it.updatedAt }
    val visibleMatches = (publicMatches + sharedMatches).distinctBy { it.id }
        .sortedWith(compareBy<PublicMatch> { it.statusLabel() == "FINAL" }.thenByDescending { it.updatedAt })
    val selected = visibleMatches.firstOrNull { it.id == selectedMatchId } ?: visibleMatches.firstOrNull()
    val tournaments = state.tournaments.filter { it.name.contains(query, ignoreCase = true) ||
        it.standings.any { standing -> standing.teamName.contains(query, ignoreCase = true) } }
    val snackbarHostState = rememberAppSnackbarHostState()
    ShowAppErrorSnackbar(state.error, snackbarHostState, viewModel::clearError)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Match centre") },
                navigationIcon = { BackIconButton(onBack) },
                actions = {
                    Text(
                        "PUBLIC",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(end = 16.dp)
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Match centre", style = MaterialTheme.typography.headlineSmall)
                        Text("${visibleMatches.size} matches", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = viewModel::retryFeeds, enabled = !state.isBusy) { Text("Refresh") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Matches", "Tables").forEach { option ->
                        FilterChip(selected = section == option, onClick = { section = option }, label = { Text(option) })
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text(if (section == "Tables") "Search tournaments" else "Search matches") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)
                )
            }
            if (state.isBusy) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            if (section == "Matches") {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "Live", "Final").forEach { option ->
                            FilterChip(selected = matchFilter == option, onClick = { matchFilter = option }, label = { Text(option) })
                        }
                    }
                    if (visibleMatches.isNotEmpty()) {
                        Text("Swipe to select a match", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                state.publicFeedError?.let { message -> item { ScoreFeedNotice(message, viewModel::retryFeeds) } }
                state.sharedFeedError?.let { message -> item { ScoreFeedNotice(message, viewModel::retryFeeds) } }
                if (selected == null) {
                    item {
                        Text(if (state.isBusy) "Loading matches…" else "No matches available in this view.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (state.accountId == null) Text("Sign in to see matches shared with you.")
                    }
                } else {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)) {
                            items(visibleMatches, key = { it.id }) { match ->
                                MatchSelectorCard(match, match.id == selected.id,
                                    shared = sharedMatches.any { it.id == match.id },
                                    onSelect = { selectedMatchId = match.id })
                            }
                        }
                    }
                    item(key = "selected-${selected.id}") { PublicMatchCard(selected) }
                    item {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Live", "Scorecard", "Overs", "Progress", "Info").forEach { tab ->
                                FilterChip(selected = detailTab == tab, onClick = { detailTab = tab }, label = { Text(tab) })
                            }
                        }
                    }
                    item(key = "detail-${selected.id}") {
                        key(selected.id) {
                            SelectedMatchDetails(selected, detailTab)
                        }
                    }
                }
            }
            if (section != "Matches") {
                item { Text("Tournament tables", style = MaterialTheme.typography.titleLarge) }
                state.tableFeedError?.let { message ->
                    item { ScoreFeedNotice(message, viewModel::retryFeeds) }
                }
                if (tournaments.isEmpty() && state.tableFeedError == null && !state.isBusy) {
                    item { Text("No published tournaments match this view.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    items(tournaments, key = { "tournament-${it.id}" }) { tournament -> PublicTournamentCard(tournament) }
                }
            }
        }
    }
}

@Composable
private fun PublicMatchCard(match: PublicMatch) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${match.homeTeam} vs ${match.awayTeam}", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(match.statusLabel(), modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            CricketScoreRows(match.scoreLines())
            match.scorecard.lastOrNull()?.state?.let { state ->
                CricketMetricRow(buildList {
                    add("CRR" to "%.2f".format(Locale.US, state.runRate))
                    add("Overs" to state.overs)
                    match.scorecard.firstOrNull()?.takeIf { match.scorecard.size == 2 }?.let { add("Target" to (it.state.runs + 1).toString()) }
                })
            }
            match.result?.let {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(it, modifier = Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            if (match.venue.isNotBlank()) CricketFactRow("Venue", match.venue)
            if (match.updatedAt > 0) CricketFactRow("Updated", match.updatedAt.formatPublicDate())
        }
    }
}

@Composable
private fun PublicTournamentCard(tournament: PublicTournament) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(tournament.name, style = MaterialTheme.typography.titleMedium)
            CricketStandingsTable(tournament.standings.map { standing ->
                CricketStandingRow(standing.teamName, standing.played, standing.won, standing.lost,
                    standing.tied, standing.points, standing.netRunRate)
            })
            Text("Updated ${tournament.updatedAt.formatPublicDate()}")
        }
    }
}

private fun Long.formatPublicDate(): String =
    SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault()).format(Date(this))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudUnavailableScreen(title: String, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { BackIconButton(onBack) }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Firebase is not configured in this build.",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "Ask the build owner to add the FIREBASE_GOOGLE_SERVICES_JSON GitHub Actions " +
                    "secret and create a new APK " +
                    "to enable accounts, sharing, and public scores."
            )
        }
    }
}


@Composable
private fun ScoreFeedNotice(message: String, onRetry: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRetry) { Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer) }
        }
    }
}


private fun PublicMatch.statusLabel(): String = when (status.trim().uppercase(Locale.US).replace(' ', '_')) {
    "COMPLETED", "FINAL" -> "FINAL"
    "AWAITING_SECOND_INNINGS", "FIRST_INNINGS_COMPLETE", "INNINGS_BREAK" -> "INNINGS BREAK"
    "IN_PROGRESS", "LIVE" -> "LIVE"
    else -> status.replace('_', ' ')
}

@Composable
private fun MatchSelectorCard(match: PublicMatch, selected: Boolean, shared: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(onClick = onSelect, modifier = Modifier.width(224.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = if (selected) colors.primaryContainer else colors.surfaceContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(match.statusLabel() + if (shared) " · Shared" else " · Public",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) colors.onPrimaryContainer else colors.primary)
            CricketScoreRows(match.scoreLines(), compact = true)
        }
    }
}

@Composable
private fun SelectedMatchDetails(match: PublicMatch, tab: String) {
    val context = LocalContext.current
    val latest = match.scorecard.lastOrNull()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (tab == "Info") {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CricketFactRow("Match", "${match.homeTeam} vs ${match.awayTeam}")
                    CricketFactRow("Venue", match.venue.ifBlank { "Not recorded" })
                    match.oversLimit?.let { CricketFactRow("Format", "$it overs") }
                    CricketFactRow("Status", match.statusLabel())
                    match.result?.let { CricketFactRow("Result", it) }
                    CricketFactRow("Updated", SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(match.updatedAt)))
                    TextButton(onClick = {
                        val summary = buildString {
                            appendLine("${match.homeTeam} vs ${match.awayTeam}")
                            match.inningsScores.forEach { appendLine(it) }
                            appendLine(match.result ?: match.statusLabel())
                            if (match.venue.isNotBlank()) appendLine("Venue: ${match.venue}")
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, summary)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share match summary"))
                    }) { Text("Share match summary") }
                }
            }
            return@Column
        }
        if (latest == null) {
            Text("Detailed match data will appear when the scorer publishes an updated score.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        when (tab) {
            "Scorecard" -> {
                var selectedInnings by rememberSaveable(match.id) { mutableStateOf(match.scorecard.lastIndex) }
                val index = selectedInnings.coerceIn(0, match.scorecard.lastIndex)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    match.scorecard.forEachIndexed { i, _ ->
                        FilterChip(selected = index == i, onClick = { selectedInnings = i },
                            label = { Text(if (i == 0) "1st innings" else "2nd innings") })
                    }
                }
                val innings = match.scorecard[index]
                InningsScorecard(
                    title = if (index == 0) "1st innings" else "2nd innings",
                    battingTeam = innings.battingTeam,
                    bowlingTeam = if (innings.battingTeam == match.homeTeam) match.awayTeam else match.homeTeam,
                    state = innings.state
                )
            }
            "Overs" -> {
                match.scorecard.forEach { innings ->
                    Text(innings.battingTeam, style = MaterialTheme.typography.titleMedium)
                    InningsOversPanel(innings.overTotals)
                }
            }
            "Progress" -> {
                match.scorecard.forEach { innings ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(innings.battingTeam, style = MaterialTheme.typography.titleMedium)
                            Text("${innings.state.runs}/${innings.state.wickets} · ${innings.state.overs} overs",
                                style = MaterialTheme.typography.headlineSmall)
                            match.oversLimit?.let { limit ->
                                val progress by animateFloatAsState(
                                    targetValue = (innings.state.legalBalls / (limit * 6f)).coerceIn(0f, 1f),
                                    label = "innings progress"
                                )
                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                Text("${innings.state.legalBalls} of ${limit * 6} legal balls",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Runs by over", style = MaterialTheme.typography.titleSmall)
                            if (innings.overTotals.isEmpty()) Text("No deliveries yet.")
                            else {
                                val max = (innings.overTotals.maxOrNull() ?: 1).coerceAtLeast(1)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Bottom) {
                                    items(innings.overTotals.size) { i ->
                                        val runs = innings.overTotals[i]
                                        Column(Modifier.width(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(runs.toString(), style = MaterialTheme.typography.labelSmall)
                                            Surface(Modifier.width(18.dp).height((4 + 70f * runs / max).dp),
                                                color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(4.dp)) {}
                                            Text((i + 1).toString(), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val state = latest.state
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Latest update", style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ScoreMetric("Run rate", "%.2f".format(Locale.US, state.runRate), Modifier.weight(1f))
                            ScoreMetric("Overs", state.overs, Modifier.weight(1f))
                            ScoreMetric("Extras", state.extras.values.sum().toString(), Modifier.weight(1f))
                        }
                        if (match.scorecard.size == 2 && !state.completed) {
                            val target = match.scorecard.first().state.runs + 1
                            val needed = (target - state.runs).coerceAtLeast(0)
                            val balls = match.oversLimit?.let { (it * 6 - state.legalBalls).coerceAtLeast(0) }
                            Text(if (balls != null) "Need $needed from $balls balls" else "Need $needed runs",
                                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                        }
                        if (!state.completed) {
                            listOfNotNull(state.striker, state.nonStriker).forEach { name ->
                                val b = state.batters[name]
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (name == state.striker) "$name *" else name, modifier = Modifier.weight(1f))
                                    Text("${b?.runs ?: 0} (${b?.balls ?: 0})", fontWeight = FontWeight.Bold)
                                }
                            }
                            state.bowler?.let { name ->
                                val b = state.bowlers[name]
                                Text("Bowler · $name  ${b?.wickets ?: 0}/${b?.runsConceded ?: 0}")
                            }
                        }
                        Text("Recent deliveries", style = MaterialTheme.typography.titleMedium)
                        if (state.ballOutcomes.isEmpty()) Text("No deliveries yet.") else LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.ballOutcomes) { ball ->
                                Surface(color = if (ball.isWicket) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(10.dp)) {
                                    Text(ball.label, Modifier.padding(10.dp),
                                        color = if (ball.isWicket) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
