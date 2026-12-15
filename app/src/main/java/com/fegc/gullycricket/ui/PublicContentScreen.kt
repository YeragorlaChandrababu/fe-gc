package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Public scores & tournaments") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    TextButton(
                        onClick = viewModel::refresh,
                        enabled = !state.isBusy
                    ) {
                        Text(if (state.isBusy) "Loading…" else "Refresh")
                    }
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
            state.error?.let { message ->
                item {
                    TextButton(onClick = viewModel::clearError) {
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            item {
                Text(
                    "Matches shared with you",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            if (state.sharedMatches.isEmpty()) {
                item { Text("No matches have been shared with this account.") }
            } else {
                items(state.sharedMatches, key = { "shared-${it.id}" }) { match ->
                    PublicMatchCard(match)
                }
            }
            item {
                Text(
                    "Published match scores",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            if (state.matches.isEmpty()) {
                item { Text("No matches have been published yet.") }
            } else {
                items(state.matches, key = { "match-${it.id}" }) { match ->
                    PublicMatchCard(match)
                }
            }
            item {
                Text(
                    "Published tournament tables",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (state.tournaments.isEmpty()) {
                item { Text("No tournaments have been published yet.") }
            } else {
                items(state.tournaments, key = { "tournament-${it.id}" }) { tournament ->
                    PublicTournamentCard(tournament)
                }
            }
        }
    }
}

@Composable
private fun PublicMatchCard(match: PublicMatch) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "${match.homeTeam} vs ${match.awayTeam}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(match.status)
            match.inningsScores.forEach { score -> Text(score) }
            match.result?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
            if (match.venue.isNotBlank()) Text("Venue: ${match.venue}")
            Text("Updated ${match.updatedAt.formatPublicDate()}")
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
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } }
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
                "Offline scoring still works. Ask the build owner to add the " +
                    "FIREBASE_GOOGLE_SERVICES_JSON GitHub Actions secret and create a new APK " +
                    "to enable accounts, sharing, and public scores."
            )
        }
    }
}
