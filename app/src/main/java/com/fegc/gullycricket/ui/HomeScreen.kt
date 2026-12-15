package com.fegc.gullycricket.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.MatchStatus
import com.fegc.gullycricket.domain.scoring.BowlerStats
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: ScoringViewModel,
    onNewMatch: () -> Unit,
    onMenu: () -> Unit,
    onPublicContent: () -> Unit,
    publicContentViewModel: PublicContentViewModel?,
    onOpenMatch: (String) -> Unit,
    onOpenScorecard: (String) -> Unit
) {
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val emptyPublicContentState = remember { MutableStateFlow(PublicContentUiState()) }
    val publicContentState = publicContentViewModel?.state ?: emptyPublicContentState
    val publicContent by publicContentState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var selectedTeam by remember { mutableStateOf<String?>(null) }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var throughDate by remember { mutableStateOf<Long?>(null) }
    val activeFromDate = fromDate
    val activeThroughDate = throughDate
    val teams = matches.flatMap { listOf(it.homeTeam, it.awayTeam) }.distinct().sorted()
    val visibleMatches = matches.filter { match ->
        val queryMatches = query.isBlank() ||
            match.homeTeam.contains(query, ignoreCase = true) ||
            match.awayTeam.contains(query, ignoreCase = true) ||
            match.battingTeam.contains(query, ignoreCase = true)
        val statusMatches = when (filter) {
            "Active" -> match.status != MatchStatus.COMPLETED
            "Completed" -> match.status == MatchStatus.COMPLETED
            else -> true
        }
        val teamMatches = selectedTeam == null ||
            match.homeTeam == selectedTeam ||
            match.awayTeam == selectedTeam
        val fromDateMatches =
            activeFromDate == null || match.createdAt >= activeFromDate
        val throughDateMatches =
            activeThroughDate == null || match.createdAt <= activeThroughDate
        queryMatches && statusMatches && teamMatches && fromDateMatches && throughDateMatches
    }

    fun showDatePicker(onDateSelected: (Long) -> Unit) {
        val initial = Calendar.getInstance()
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val selected = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onDateSelected(selected.timeInMillis)
            },
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Gully Cricket Pro") },
                navigationIcon = {
                    TextButton(onClick = onMenu) { Text("Menu") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Offline scoring, ready for the next innings.",
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onNewMatch, modifier = Modifier.fillMaxWidth()) {
                Text("Create match")
            }
            TextButton(onClick = onPublicContent, modifier = Modifier.fillMaxWidth()) {
                Text("Public scores & tournament tables")
            }
            error?.let { message ->
                TextButton(onClick = viewModel::clearError) {
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
            publicContent.error?.let { message ->
                TextButton(onClick = { publicContentViewModel?.clearError() }) {
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
            HomeStatistics(matches)
            Spacer(Modifier.height(12.dp))
            Text("Recent matches", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search teams") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Active", "Completed").forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option) }
                    )
                }
            }
            if (teams.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(
                        androidx.compose.foundation.rememberScrollState()
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTeam == null,
                        onClick = { selectedTeam = null },
                        label = { Text("All teams") }
                    )
                    teams.forEach { team ->
                        FilterChip(
                            selected = selectedTeam == team,
                            onClick = { selectedTeam = team },
                            label = { Text(team) }
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { showDatePicker { fromDate = it } }) {
                    Text("From: ${fromDate?.formatDate() ?: "Any"}")
                }
                TextButton(onClick = { showDatePicker { throughDate = it.endOfDay() } }) {
                    Text("To: ${throughDate?.formatDate() ?: "Any"}")
                }
                if (fromDate != null || throughDate != null) {
                    TextButton(
                        onClick = {
                            fromDate = null
                            throughDate = null
                        }
                    ) { Text("Clear") }
                }
            }
            if (activeFromDate != null &&
                activeThroughDate != null &&
                activeFromDate > activeThroughDate
            ) {
                Text(
                    "Start date must be on or before end date.",
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(8.dp))
            if (visibleMatches.isEmpty()) {
                Text(if (matches.isEmpty()) "Your saved matches will appear here." else "No matches found.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(visibleMatches, key = MatchSession::id) { match ->
                        MatchCard(
                            match = match,
                            isSignedIn = publicContent.accountId != null,
                            isPublic = publicContent.matches.any {
                                it.id == match.id && it.ownerId == publicContent.accountId
                            },
                            isPublishedByAnotherAccount = publicContent.matches.any {
                                it.id == match.id && it.ownerId != publicContent.accountId
                            },
                            sharingEnabled =
                                publicContentViewModel != null && !publicContent.isBusy,
                            sharedRecipients = publicContent.matchRecipients[match.id].orEmpty(),
                            onTogglePublic = {
                                publicContentViewModel?.toggleMatchVisibility(match.id)
                            },
                            onUpdatePublic = {
                                publicContentViewModel?.updatePublishedMatch(match.id)
                            },
                            onShareWithUser = { userId ->
                                publicContentViewModel?.shareMatchWithUser(match.id, userId)
                            },
                            onRevokeAccess = { userId ->
                                publicContentViewModel?.revokeMatchAccess(match.id, userId)
                            },
                            onUpdateShared = {
                                publicContentViewModel?.updateSharedMatch(match.id)
                            },
                            onOpenMatch = onOpenMatch,
                            onOpenScorecard = onOpenScorecard
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStatistics(matches: List<MatchSession>) {
    val innings = matches.flatMap { listOfNotNull(it.firstInnings, it.secondInnings) }
    val batters = innings.flatMap { it.batters.entries }
    val bowlers = innings.flatMap { it.bowlers.entries }
    val leadingRunScorer = batters
        .groupBy { it.key }
        .mapValues { (_, entries) -> entries.sumOf { it.value.runs } }
        .maxByOrNull { it.value }
        ?.let { "${it.key} · ${it.value}" }
        ?: "—"
    val highestScore = batters.maxByOrNull { it.value.runs }
        ?.let { "${it.key} · ${it.value.runs}" }
        ?: "—"
    val leadingWicketTaker = bowlers
        .groupBy { it.key }
        .mapValues { (_, entries) -> entries.sumOf { it.value.wickets } }
        .maxByOrNull { it.value }
        ?.let { "${it.key} · ${it.value}" }
        ?: "—"
    val bestBowling = bowlers
        .filter { it.value.wickets > 0 }
        .sortedWith(
            compareByDescending<Map.Entry<String, BowlerStats>> {
                it.value.wickets
            }.thenBy { it.value.runsConceded }
        )
        .firstOrNull()
        ?.let { "${it.key} · ${it.value.wickets}/${it.value.runsConceded}" }
        ?: "—"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Statistics snapshot", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatisticCard("Most runs", leadingRunScorer, Modifier.weight(1f))
            StatisticCard("Most wickets", leadingWicketTaker, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatisticCard("Highest score", highestScore, Modifier.weight(1f))
            StatisticCard("Best bowling", bestBowling, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatisticCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleSmall)
        }
    }
}

private fun Long.formatDate(): String =
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(this))

private fun Long.endOfDay(): Long = Calendar.getInstance().apply {
    timeInMillis = this@endOfDay
    add(Calendar.DAY_OF_MONTH, 1)
    add(Calendar.MILLISECOND, -1)
}.timeInMillis

@Composable
private fun MatchCard(
    match: MatchSession,
    isSignedIn: Boolean,
    isPublic: Boolean,
    isPublishedByAnotherAccount: Boolean,
    sharingEnabled: Boolean,
    sharedRecipients: List<String>,
    onTogglePublic: () -> Unit,
    onUpdatePublic: () -> Unit,
    onShareWithUser: (String) -> Unit,
    onRevokeAccess: (String) -> Unit,
    onUpdateShared: () -> Unit,
    onOpenMatch: (String) -> Unit,
    onOpenScorecard: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showAccessDialog by remember { mutableStateOf(false) }
    var recipientId by remember(match.id) { mutableStateOf("") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "${match.homeTeam} vs ${match.awayTeam}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "${match.innings.runs}/${match.innings.wickets}  •  " +
                    "${match.innings.overs} overs of ${match.oversLimit}",
                style = MaterialTheme.typography.headlineSmall
            )
            Text("${match.battingTeam} batting")
            if (match.status == MatchStatus.IN_PROGRESS) {
                Text("CRR ${"%.2f".format(Locale.US, match.innings.runRate)}")
                match.target?.let { target ->
                    val ballsRemaining =
                        (match.oversLimit * 6 - match.innings.legalBalls).coerceAtLeast(0)
                    val runsNeeded = (target - match.innings.runs).coerceAtLeast(0)
                    Text("Need $runsNeeded from $ballsRemaining balls")
                }
                match.innings.ballOutcomes.takeLast(6).takeIf { it.isNotEmpty() }?.let { recent ->
                    Text(
                        "Recent: ${recent.joinToString("  ") { it.label }}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            match.target?.let { Text("Target $it") }
            Text(
                "Toss: ${match.tossWinner} chose ${match.tossDecision.name.lowercase()}"
            )
            Text(match.result?.statement ?: when (match.status) {
                MatchStatus.IN_PROGRESS -> "In progress"
                MatchStatus.AWAITING_SECOND_INNINGS -> "First innings complete"
                MatchStatus.COMPLETED -> "Match complete"
            })
            Row {
                TextButton(
                    onClick = {
                        if (match.status == MatchStatus.COMPLETED) {
                            onOpenScorecard(match.id)
                        } else {
                            onOpenMatch(match.id)
                        }
                    }
                ) {
                    Text(
                        when (match.status) {
                            MatchStatus.IN_PROGRESS -> "Resume scoring"
                            MatchStatus.AWAITING_SECOND_INNINGS -> "Start chase"
                            MatchStatus.COMPLETED -> "Scorecard"
                        }
                    )
                }
                if (match.status != MatchStatus.COMPLETED) {
                    TextButton(onClick = { onOpenScorecard(match.id) }) {
                        Text("Scorecard")
                    }
                }
                Box {
                    TextButton(onClick = { menuExpanded = true }) {
                        Text("More")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (isPublic) {
                            DropdownMenuItem(
                                text = { Text("Update public score") },
                                enabled = sharingEnabled,
                                onClick = {
                                    menuExpanded = false
                                    onUpdatePublic()
                                }
                            )
                        }
                        if (sharedRecipients.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Update shared score") },
                                enabled = sharingEnabled,
                                onClick = {
                                    menuExpanded = false
                                    onUpdateShared()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Manage access") },
                            enabled = sharingEnabled && isSignedIn,
                            onClick = {
                                menuExpanded = false
                                showAccessDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    when {
                                        isPublishedByAnotherAccount -> "Published by another account"
                                        isPublic -> "Make score private"
                                        else -> "Publish current score"
                                    }
                                )
                            },
                            enabled = sharingEnabled && !isPublishedByAnotherAccount,
                            onClick = {
                                menuExpanded = false
                                onTogglePublic()
                            }
                        )
                    }
                }
            }
            if (showAccessDialog) {
                AlertDialog(
                    onDismissRequest = { showAccessDialog = false },
                    title = { Text("Share match") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Enter the recipient's user ID. They can find it on their Account screen.")
                            OutlinedTextField(
                                value = recipientId,
                                onValueChange = { recipientId = it },
                                label = { Text("Recipient user ID") },
                                singleLine = true,
                                enabled = sharingEnabled,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (sharedRecipients.isNotEmpty()) {
                                Text("Users with access", style = MaterialTheme.typography.titleSmall)
                                sharedRecipients.forEach { userId ->
                                    Row(Modifier.fillMaxWidth()) {
                                        Text(userId, modifier = Modifier.weight(1f))
                                        TextButton(
                                            onClick = { onRevokeAccess(userId) },
                                            enabled = sharingEnabled
                                        ) {
                                            Text("Remove")
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                onShareWithUser(recipientId.trim())
                                recipientId = ""
                                showAccessDialog = false
                            },
                            enabled = sharingEnabled &&
                                recipientId.isNotBlank() &&
                                recipientId.trim() !in sharedRecipients
                        ) { Text("Grant access") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAccessDialog = false }) { Text("Done") }
                    }
                )
            }
        }
    }
}
