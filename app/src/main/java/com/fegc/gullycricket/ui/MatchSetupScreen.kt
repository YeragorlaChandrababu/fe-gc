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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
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
    var homeTeam by rememberSaveable(initialHomeTeamId, initialHomeTeamName) { mutableStateOf(initialHomeTeamName.orEmpty()) }
    var awayTeam by rememberSaveable(initialAwayTeamId, initialAwayTeamName) { mutableStateOf(initialAwayTeamName.orEmpty()) }
    var homeTeamId by rememberSaveable(initialHomeTeamId) { mutableStateOf(initialHomeTeamId) }
    var awayTeamId by rememberSaveable(initialAwayTeamId) { mutableStateOf(initialAwayTeamId) }
    var overs by rememberSaveable(initialOvers) { mutableStateOf(initialOvers.toString()) }
    var wickets by rememberSaveable { mutableStateOf("10") }
    var striker by rememberSaveable { mutableStateOf("") }
    var nonStriker by rememberSaveable { mutableStateOf("") }
    var bowler by rememberSaveable { mutableStateOf("") }
    var venue by rememberSaveable(initialVenue) { mutableStateOf(initialVenue) }
    var ballType by rememberSaveable { mutableStateOf(BallType.TENNIS) }
    var tossWonByHome by rememberSaveable { mutableStateOf(true) }
    var tossDecision by rememberSaveable { mutableStateOf(TossDecision.BAT) }
    var tournamentId by rememberSaveable(initialTournamentId) { mutableStateOf(initialTournamentId) }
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
    val homeBatsFirst = tossWonByHome == (tossDecision == TossDecision.BAT)
    val battingTeamId = if (homeBatsFirst) homeTeamId else awayTeamId
    val bowlingTeamId = if (homeBatsFirst) awayTeamId else homeTeamId
    val battingTeamName = if (homeBatsFirst) homeTeam else awayTeam
    val bowlingTeamName = if (homeBatsFirst) awayTeam else homeTeam
    val validTeams = homeTeam.isNotBlank() && awayTeam.isNotBlank() &&
        !homeTeam.trim().equals(awayTeam.trim(), ignoreCase = true) &&
        (homeTeamId == null || homeTeamId != awayTeamId)
    val validPlayers = striker.isNotBlank() && nonStriker.isNotBlank() && bowler.isNotBlank() &&
        !striker.trim().equals(nonStriker.trim(), ignoreCase = true)
    val validLimits = (overs.toIntOrNull() ?: 0) in 1..50 && (wickets.toIntOrNull() ?: 0) in 1..10
    val validTournament = tournamentId == null || isSharedFixture ||
        (homeTeamId != null && awayTeamId != null &&
            selectedTournament?.teams?.any { it.id == homeTeamId } == true &&
            selectedTournament?.teams?.any { it.id == awayTeamId } == true)
    fun resetOpeningPlayers() {
        striker = ""
        nonStriker = ""
        bowler = ""
    }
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("MATCH SETUP", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("${homeTeam.ifBlank { "Team A" }} vs ${awayTeam.ifBlank { "Team B" }}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DashboardMetric("Overs", overs.ifBlank { "—" }, Modifier.weight(1f))
                        DashboardMetric("Wickets", wickets.ifBlank { "—" }, Modifier.weight(1f))
                        DashboardMetric("Ball", ballType.name.lowercase().replaceFirstChar { it.uppercase() }, Modifier.weight(1f))
                    }
                }
            }
            Text("1 · Teams", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = homeTeam,
                readOnly = isSharedFixture,
                onValueChange = { value ->
                    if (homeTeam != value) resetOpeningPlayers()
                    homeTeam = value
                    homeTeamId = if (isSharedFixture) null else teams.firstOrNull { it.name.equals(value.trim(), true) }?.id
                },
                label = { Text("Team A") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (!isSharedFixture) SavedTeamChips(
                title = "Choose saved Team A",
                teams = selectableTeams.filter { it.id != awayTeamId },
                selectedTeamId = homeTeamId,
                onSelect = { team ->
                    if (homeTeamId != team.id) resetOpeningPlayers()
                    homeTeam = team.name; homeTeamId = team.id
                }
            )
            OutlinedTextField(
                value = awayTeam,
                readOnly = isSharedFixture,
                onValueChange = { value ->
                    if (awayTeam != value) resetOpeningPlayers()
                    awayTeam = value
                    awayTeamId = if (isSharedFixture) null else teams.firstOrNull { it.name.equals(value.trim(), true) }?.id
                },
                label = { Text("Team B") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (!isSharedFixture) SavedTeamChips(
                title = "Choose saved Team B",
                teams = selectableTeams.filter { it.id != homeTeamId },
                selectedTeamId = awayTeamId,
                onSelect = { team ->
                    if (awayTeamId != team.id) resetOpeningPlayers()
                    awayTeam = team.name; awayTeamId = team.id
                }
            )
            Text("2 · Match format", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 20, 50).forEach { preset ->
                    FilterChip(selected = overs.toIntOrNull() == preset, onClick = { overs = preset.toString() },
                        label = { Text("$preset overs") })
                }
            }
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
            Text("3 · Toss", style = MaterialTheme.typography.titleLarge)
            Text("Toss winner", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tossWonByHome,
                    onClick = { if (!tossWonByHome) resetOpeningPlayers(); tossWonByHome = true },
                    label = { Text(homeTeam.ifBlank { "Team A" }) }
                )
                FilterChip(
                    selected = !tossWonByHome,
                    onClick = { if (tossWonByHome) resetOpeningPlayers(); tossWonByHome = false },
                    label = { Text(awayTeam.ifBlank { "Team B" }) }
                )
            }
            Text("Toss decision", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TossDecision.entries.forEach { decision ->
                    FilterChip(
                        selected = tossDecision == decision,
                        onClick = { if (tossDecision != decision) resetOpeningPlayers(); tossDecision = decision },
                        label = {
                            Text(if (decision == TossDecision.BAT) "Bat first" else "Bowl first")
                        }
                    )
                }
            }
            Text("4 · Opening players", style = MaterialTheme.typography.titleLarge)
            Text("${battingTeamName.ifBlank { "Batting team" }} batting · ${bowlingTeamName.ifBlank { "Fielding team" }} bowling",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = striker,
                onValueChange = { striker = it },
                label = { Text("Opening striker") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            SavedPlayerChips(
                title = "Choose opening striker",
                players = battingRoster.filterNot { it.name.equals(nonStriker.trim(), ignoreCase = true) },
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
                players = battingRoster.filterNot { it.name.equals(striker.trim(), ignoreCase = true) },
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
                        if (tournamentId != selected?.id) resetOpeningPlayers()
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
            val validationHint = when {
                !validTeams -> "Choose two different teams."
                !validLimits -> "Enter 1–50 overs and a wicket limit of 1–10."
                !validTournament -> "Select two saved teams from this tournament."
                !validPlayers -> "Enter two different opening batters and an opening bowler."
                else -> null
            }
            validationHint?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
                enabled = !isBusy && validTeams && validPlayers && validLimits && validTournament
            ) {
                Text(if (isBusy) "Creating match…" else "Start match")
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
