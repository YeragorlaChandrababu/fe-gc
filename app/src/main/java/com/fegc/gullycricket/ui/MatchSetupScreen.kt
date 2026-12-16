package com.fegc.gullycricket.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.BallType
import com.fegc.gullycricket.domain.model.NewMatch
import com.fegc.gullycricket.domain.model.PlayerProfile
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.TossDecision
import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.model.TournamentTable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchSetupScreen(
    viewModel: ScoringViewModel,
    teamViewModel: TeamViewModel,
    tournamentViewModel: TournamentViewModel,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    initialTournamentId: String? = null,
    initialHomeTeamId: String? = null,
    initialAwayTeamId: String? = null,
    initialOvers: Int = 5,
    initialVenue: String = "",
    initialHomeTeamName: String? = null,
    initialAwayTeamName: String? = null
) {
    val isSharedFixture = initialHomeTeamName != null && initialAwayTeamName != null
    var homeTeam by remember(initialHomeTeamId, initialHomeTeamName) { mutableStateOf(initialHomeTeamName.orEmpty()) }
    var awayTeam by remember(initialAwayTeamId, initialAwayTeamName) { mutableStateOf(initialAwayTeamName.orEmpty()) }
    var homeTeamId by remember(initialHomeTeamId) { mutableStateOf(initialHomeTeamId) }
    var awayTeamId by remember(initialAwayTeamId) { mutableStateOf(initialAwayTeamId) }
    var overs by remember(initialOvers) { mutableStateOf(initialOvers.toString()) }
    var wickets by remember { mutableStateOf("10") }
    var striker by remember { mutableStateOf("") }
    var nonStriker by remember { mutableStateOf("") }
    var bowler by remember { mutableStateOf("") }
    var venue by remember(initialVenue) { mutableStateOf(initialVenue) }
    var ballType by remember { mutableStateOf(BallType.TENNIS) }
    var tossWonByHome by remember { mutableStateOf(true) }
    var tossDecision by remember { mutableStateOf(TossDecision.BAT) }
    var tournamentId by remember(initialTournamentId) { mutableStateOf(initialTournamentId) }
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbarHostState = rememberAppSnackbarHostState()
    ShowAppErrorSnackbar(error, snackbarHostState, viewModel::clearError)
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val teams by teamViewModel.teams.collectAsStateWithLifecycle()
    val tournaments by tournamentViewModel.tables.collectAsStateWithLifecycle()
    val selectedTournament = tournaments.firstOrNull { it.tournament.id == tournamentId }?.tournament
    LaunchedEffect(teams, initialHomeTeamId, initialAwayTeamId, initialHomeTeamName, initialAwayTeamName) {
        if (homeTeam.isBlank()) homeTeam = initialHomeTeamName ?: teams.firstOrNull { it.id == initialHomeTeamId }?.name.orEmpty()
        if (awayTeam.isBlank()) awayTeam = initialAwayTeamName ?: teams.firstOrNull { it.id == initialAwayTeamId }?.name.orEmpty()
    }
    val selectableTeams = if (isSharedFixture) emptyList() else selectedTournament?.let { tournament ->
        teams.filter { team -> tournament.teams.any { it.id == team.id } }
    } ?: teams
    val battingTeamId = if (tossWonByHome == (tossDecision == TossDecision.BAT)) {
        homeTeamId
    } else {
        awayTeamId
    }
    val bowlingTeamId = if (battingTeamId == homeTeamId) awayTeamId else homeTeamId
    val battingRoster = selectableTeams.firstOrNull { it.id == battingTeamId }?.players.orEmpty()
    val bowlingRoster = selectableTeams.firstOrNull { it.id == bowlingTeamId }?.players.orEmpty()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("New match") },
                navigationIcon = { BackIconButton(onBack) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = homeTeam,
                onValueChange = { value ->
                    homeTeam = value
                    homeTeamId = if (isSharedFixture) null else teams.firstOrNull { it.name.equals(value.trim(), true) }?.id
                },
                label = { Text("Team A") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (!isSharedFixture) SavedTeamChips(
                title = "Choose saved Team A",
                teams = selectableTeams,
                selectedTeamId = homeTeamId,
                onSelect = { team -> homeTeam = team.name; homeTeamId = team.id }
            )
            OutlinedTextField(
                value = awayTeam,
                onValueChange = { value ->
                    awayTeam = value
                    awayTeamId = if (isSharedFixture) null else teams.firstOrNull { it.name.equals(value.trim(), true) }?.id
                },
                label = { Text("Team B") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (!isSharedFixture) SavedTeamChips(
                title = "Choose saved Team B",
                teams = selectableTeams,
                selectedTeamId = awayTeamId,
                onSelect = { team -> awayTeam = team.name; awayTeamId = team.id }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = overs,
                    onValueChange = { overs = it.filter(Char::isDigit).take(2) },
                    label = { Text("Overs") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = wickets,
                    onValueChange = { wickets = it.filter(Char::isDigit).take(2) },
                    label = { Text("Wicket limit") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = striker,
                onValueChange = { striker = it },
                label = { Text("Opening striker") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            SavedPlayerChips(
                title = "Choose opening striker",
                players = battingRoster,
                selectedPlayer = striker,
                onSelect = { striker = it }
            )
            OutlinedTextField(
                value = nonStriker,
                onValueChange = { nonStriker = it },
                label = { Text("Opening non-striker") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            SavedPlayerChips(
                title = "Choose opening non-striker",
                players = battingRoster,
                selectedPlayer = nonStriker,
                onSelect = { nonStriker = it }
            )
            OutlinedTextField(
                value = bowler,
                onValueChange = { bowler = it },
                label = { Text("Opening bowler") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            SavedPlayerChips(
                title = "Choose opening bowler",
                players = bowlingRoster,
                selectedPlayer = bowler,
                onSelect = { bowler = it }
            )
            OutlinedTextField(
                value = venue,
                onValueChange = { venue = it },
                label = { Text("Venue (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Toss winner", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tossWonByHome,
                    onClick = { tossWonByHome = true },
                    label = { Text(homeTeam.ifBlank { "Team A" }) }
                )
                FilterChip(
                    selected = !tossWonByHome,
                    onClick = { tossWonByHome = false },
                    label = { Text(awayTeam.ifBlank { "Team B" }) }
                )
            }
            Text("Toss decision", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TossDecision.entries.forEach { decision ->
                    FilterChip(
                        selected = tossDecision == decision,
                        onClick = { tossDecision = decision },
                        label = {
                            Text(if (decision == TossDecision.BAT) "Bat first" else "Bowl first")
                        }
                    )
                }
            }
            Text("Ball type", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BallType.entries.forEach { option ->
                    FilterChip(
                        selected = ballType == option,
                        onClick = { ballType = option },
                        label = {
                            Text(option.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    )
                }
            }
            if (!isSharedFixture) {
                Text("Tournament (optional)", style = MaterialTheme.typography.titleMedium)
                SavedTournamentChips(
                    tournaments = tournaments,
                    selectedTournamentId = tournamentId,
                    onSelect = { selected ->
                        tournamentId = selected?.id
                        if (selected != null) {
                            val allowed = selected.teams.map { it.id }.toSet()
                            if (homeTeamId?.let { it in allowed } != true) {
                                homeTeamId = null; homeTeam = ""; striker = ""; nonStriker = ""
                            }
                            if (awayTeamId?.let { it in allowed } != true) {
                                awayTeamId = null; awayTeam = ""; bowler = ""
                            }
                        }
                    }
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    viewModel.createNewMatch(
                        NewMatch(
                            homeTeam = homeTeam,
                            awayTeam = awayTeam,
                            overs = overs.toIntOrNull() ?: 0,
                            wicketLimit = wickets.toIntOrNull() ?: 0,
                            striker = striker,
                            nonStriker = nonStriker,
                            openingBowler = bowler,
                            venue = venue,
                            ballType = ballType,
                            tossWinner = if (tossWonByHome) homeTeam else awayTeam,
                            tossDecision = tossDecision,
                            homeTeamId = if (isSharedFixture) null else homeTeamId,
                            awayTeamId = if (isSharedFixture) null else awayTeamId,
                            tournamentId = if (isSharedFixture) null else tournamentId
                        ),
                        onCreated
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isBusy
            ) {
                Text("Start match")
            }
        }
    }
}

@Composable
private fun SavedTournamentChips(
    tournaments: List<TournamentTable>,
    selectedTournamentId: String?,
    onSelect: (TournamentProfile?) -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selectedTournamentId == null,
            onClick = { onSelect(null) },
            label = { Text("None") }
        )
        tournaments.forEach { table ->
            FilterChip(
                selected = selectedTournamentId == table.tournament.id,
                onClick = { onSelect(table.tournament) },
                label = { Text(table.tournament.name) }
            )
        }
    }
}

@Composable
private fun SavedPlayerChips(
    title: String,
    players: List<PlayerProfile>,
    selectedPlayer: String,
    onSelect: (String) -> Unit
) {
    if (players.isEmpty()) return
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            players.forEach { player ->
                FilterChip(
                    selected = selectedPlayer.equals(player.name, ignoreCase = true),
                    onClick = { onSelect(player.name) },
                    label = { Text(player.name) }
                )
            }
        }
    }
}

@Composable
private fun SavedTeamChips(
    title: String,
    teams: List<TeamProfile>,
    selectedTeamId: String?,
    onSelect: (TeamProfile) -> Unit
) {
    if (teams.isEmpty()) return
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            teams.forEach { team ->
                FilterChip(
                    selected = selectedTeamId == team.id,
                    onClick = { onSelect(team) },
                    label = { Text(team.name) }
                )
            }
        }
    }
}
