package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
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
    var query by remember { mutableStateOf("") }
    var section by remember { mutableStateOf("All") }
    var matchFilter by remember { mutableStateOf("All") }
    fun matchesSearch(match: PublicMatch) = query.isBlank() ||
        listOf(match.homeTeam, match.awayTeam, match.venue).any { it.contains(query, ignoreCase = true) }
    fun statusMatches(match: PublicMatch) = when (matchFilter) {
        "Live" -> match.status.equals("IN_PROGRESS", true) || match.status.equals("AWAITING_SECOND_INNINGS", true)
        "Final" -> match.status.equals("COMPLETED", true)
        else -> true
    }
    val publicMatches = state.matches.filter { matchesSearch(it) && statusMatches(it) }.sortedByDescending { it.updatedAt }
    val sharedMatches = state.sharedMatches.filter { matchesSearch(it) && statusMatches(it) }.sortedByDescending { it.updatedAt }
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
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("CRICKET MATCH CENTRE", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Follow the action", style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${state.matches.size} published matches · ${state.tournaments.size} tournaments",
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        TextButton(onClick = viewModel::refresh, enabled = !state.isBusy) {
                            Text(if (state.isBusy) "Refreshing…" else "Refresh scores & tables")
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text("Search teams, venues or tournaments") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Matches", "Tables").forEach { option ->
                        FilterChip(selected = section == option, onClick = { section = option },
                            label = { Text(option) })
                    }
                }
            }
            if (section != "Tables") {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "Live", "Final").forEach { option ->
                            FilterChip(selected = matchFilter == option, onClick = { matchFilter = option }, label = { Text(option) })
                        }
                    }
                    Text("Published match scores", style = MaterialTheme.typography.titleLarge)
                }
                if (publicMatches.isEmpty()) {
                    item { Text("No published matches match this view.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    items(publicMatches, key = { "match-${it.id}" }) { match -> PublicMatchCard(match) }
                }
                item { Text("Shared with you", style = MaterialTheme.typography.titleLarge) }
                if (sharedMatches.isEmpty()) {
                    item { Text("No shared matches match this view.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    items(sharedMatches, key = { "shared-${it.id}" }) { match -> PublicMatchCard(match) }
                }
            }
            if (section != "Matches") {
                item { Text("Tournament tables", style = MaterialTheme.typography.titleLarge) }
                if (tournaments.isEmpty()) {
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
                    Text(match.status, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            match.inningsScores.forEach { score ->
                Text(score, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            match.result?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
            if (match.venue.isNotBlank()) Text(match.venue, style = MaterialTheme.typography.bodySmall)
            Text("Updated ${match.updatedAt.formatPublicDate()}", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            tournament.standings.forEachIndexed { index, standing ->
                Text(
                    "${index + 1}. ${standing.teamName}  " +
                        "P ${standing.played} · W ${standing.won} · L ${standing.lost} · " +
                        "T ${standing.tied} · Pts ${standing.points} · " +
                        "NRR ${"%.2f".format(Locale.US, standing.netRunRate)}"
                )
            }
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
