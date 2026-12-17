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
import androidx.compose.material3.SnackbarHost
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
    onTeams: () -> Unit,
    onTournaments: () -> Unit,
    onStatistics: () -> Unit,
    publicContentViewModel: PublicContentViewModel?,
    onOpenMatch: (String) -> Unit,
    onOpenScorecard: (String) -> Unit
) {
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val emptyPublicContentState = remember { MutableStateFlow(PublicContentUiState()) }
    val publicContentState = publicContentViewModel?.state ?: emptyPublicContentState
    val publicContent by publicContentState.collectAsStateWithLifecycle()
    val snackbarHostState = rememberAppSnackbarHostState()
    ShowAppErrorSnackbar(error, snackbarHostState, viewModel::clearError)
    ShowAppErrorSnackbar(
        publicContent.error,
        snackbarHostState
    ) { publicContentViewModel?.clearError() }
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var showFilters by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("All") }
    var selectedTeam by remember { mutableStateOf<String?>(null) }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var throughDate by remember { mutableStateOf<Long?>(null) }
    val activeFromDate = fromDate
    val activeThroughDate = throughDate
    val teams = matches.flatMap { listOf(it.homeTeam, it.awayTeam) }.distinct().sorted()
    val activeMatches = matches.filter { it.status != MatchStatus.COMPLETED }
        .sortedByDescending { it.createdAt }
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Gully Cricket Pro") },
                navigationIcon = { MenuIconButton(onMenu) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (publicContent.accountId == null) GuestBackupNote()
                    CricketHero(
                        "MATCH DAY",
                        if (activeMatches.isEmpty()) "Ready to play?" else "Pick up the action",
                        "Your matches, teams and tournaments in one place."
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DashboardMetric("Active", activeMatches.size.toString(), Modifier.weight(1f))
                            DashboardMetric("Completed", matches.count { it.status == MatchStatus.COMPLETED }.toString(), Modifier.weight(1f))
                        }
                        Button(onClick = onNewMatch, modifier = Modifier.fillMaxWidth()) { Text("Create match") }
                    }
                    activeMatches.firstOrNull()?.let { match ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    MatchStatusPill(match.status)
                                    Text("${match.oversLimit} overs", style = MaterialTheme.typography.labelMedium)
                                }
                                CricketScoreRows(match.scoreLines())
                                Button(onClick = { onOpenMatch(match.id) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (match.status == MatchStatus.AWAITING_SECOND_INNINGS) "Start chase" else "Resume scoring")
                                }
                            }
                        }
                    }
                    Text("Explore", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashboardShortcut("Live scores", "Public match centre", onPublicContent, Modifier.weight(1f))
                        DashboardShortcut("Teams", "Manage squads", onTeams, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashboardShortcut("Tournaments", "Fixtures & tables", onTournaments, Modifier.weight(1f))
                        DashboardShortcut("Statistics", "Player performance", onStatistics, Modifier.weight(1f))
                    }
                    HomeStatistics(matches)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Recent matches", style = MaterialTheme.typography.titleLarge)
                Text("${matches.size} total", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
            TextButton(onClick = { showFilters = !showFilters }) {
                Text(if (showFilters) "Hide advanced filters" else "Team and date filters")
            }
            if (showFilters) {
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
                }
            }
            if (visibleMatches.isEmpty()) {
                item { Text(if (matches.isEmpty()) "Your saved matches will appear here." else "No matches found.") }
            } else {
                    items(visibleMatches.sortedByDescending { it.createdAt }, key = MatchSession::id) { match ->
                        MatchCard(
                            match = match,
                            currentAccountId = publicContent.accountId,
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
                            onClaimMatch = { viewModel.claimMatch(match.id) },
                            onShareWithUser = { userId ->
                                publicContentViewModel?.shareMatchWithUser(match.id, userId)
                            },
                            onRevokeAccess = { userId ->
                                publicContentViewModel?.revokeMatchAccess(match.id, userId)
                            },
                            onOpenMatch = onOpenMatch,
                            onOpenScorecard = onOpenScorecard
                        )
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
        .filterValues { it > 0 }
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
            Text(value.substringAfterLast(" · "), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            if (" · " in value) Text(value.substringBeforeLast(" · "), style = MaterialTheme.typography.bodySmall)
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
    currentAccountId: String?,
    isPublic: Boolean,
    isPublishedByAnotherAccount: Boolean,
    sharingEnabled: Boolean,
    sharedRecipients: List<String>,
    onTogglePublic: () -> Unit,
    onClaimMatch: () -> Unit,
    onShareWithUser: (String) -> Unit,
    onRevokeAccess: (String) -> Unit,
    onOpenMatch: (String) -> Unit,
    onOpenScorecard: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showAccessDialog by remember { mutableStateOf(false) }
    var recipientId by remember(match.id) { mutableStateOf("") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                MatchStatusPill(match.status)
                Text("${match.oversLimit} overs · ${match.createdAt.formatDate()}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            CricketScoreRows(match.scoreLines())
            if (match.status != MatchStatus.COMPLETED) {
                CricketMetricRow(buildList {
                    add("CRR" to "%.2f".format(Locale.US, match.innings.runRate))
                    add("Overs" to "${match.innings.overs}/${match.oversLimit}")
                    match.target?.let { add("Target" to it.toString()) }
                })
            }
            val chase = match.target?.takeIf { match.status == MatchStatus.IN_PROGRESS }?.let { target ->
                "Need ${(target - match.innings.runs).coerceAtLeast(0)} from ${(match.oversLimit * 6 - match.innings.legalBalls).coerceAtLeast(0)} balls"
            }
            Text(match.result?.statement ?: chase ?: when (match.status) {
                MatchStatus.IN_PROGRESS -> "${match.battingTeam} batting"
                MatchStatus.AWAITING_SECOND_INNINGS -> "First innings complete"
                MatchStatus.COMPLETED -> "Match complete"
            }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            if (match.status == MatchStatus.IN_PROGRESS) {
                match.innings.ballOutcomes.takeLast(6).takeIf { it.isNotEmpty() }?.let { recent ->
                    CricketFactRow("Recent balls", recent.joinToString("  ") { it.label })
                }
            }
            match.venue.takeIf { it.isNotBlank() }?.let { CricketFactRow("Venue", it) }
            CricketFactRow("Toss", "${match.tossWinner} chose ${match.tossDecision.name.lowercase()}")
            when {
                match.ownerUid == null && currentAccountId == null ->
                    Text("Local only · sign in to back up this match")
                match.ownerUid == null -> Text("Local match · awaiting automatic account association",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                match.ownerUid != currentAccountId ->
                    Text(
                        "Linked to another account · excluded from this account's sync",
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodySmall
                    )
            }
            if (isPublic || sharedRecipients.isNotEmpty()) {
                Text(
                    "Live score updates enabled",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium
                )
            }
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
                    MoreOptionsIconButton { menuExpanded = true }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Manage access") },
                            enabled = sharingEnabled && currentAccountId != null,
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
