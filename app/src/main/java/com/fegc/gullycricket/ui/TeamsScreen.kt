package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.NewTeam
import com.fegc.gullycricket.domain.model.PlayerProfile
import com.fegc.gullycricket.domain.model.PlayerRole
import com.fegc.gullycricket.domain.model.TeamProfile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamsScreen(viewModel: TeamViewModel, onBack: () -> Unit) {
    val teams by viewModel.teams.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var showCreateTeam by remember { mutableStateOf(false) }
    var addingPlayerTo by remember { mutableStateOf<TeamProfile?>(null) }
    var playerToRemove by remember { mutableStateOf<PlayerProfile?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Teams & players") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    TextButton(onClick = { showCreateTeam = true }) { Text("New team") }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            error?.let {
                TextButton(onClick = viewModel::clearError) {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
            if (teams.isEmpty()) {
                Text("Create a team, then add its players.", modifier = Modifier.padding(16.dp))
            } else {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(teams, key = TeamProfile::id) { team ->
                        TeamCard(
                            team = team,
                            onAddPlayer = { addingPlayerTo = team },
                            onRemovePlayer = { playerToRemove = it },
                            onSetCaptain = viewModel::setCaptain,
                            onSetViceCaptain = viewModel::setViceCaptain
                        )
                    }
                }
            }
        }
    }

    if (showCreateTeam) {
        CreateTeamDialog(
            onDismiss = { showCreateTeam = false },
            onCreate = { team ->
                viewModel.create(team)
                showCreateTeam = false
            }
        )
    }
    addingPlayerTo?.let { team ->
        AddPlayerDialog(
            team = team,
            onDismiss = { addingPlayerTo = null },
            onAdd = { player ->
                viewModel.add(player)
                addingPlayerTo = null
            }
        )
    }
    playerToRemove?.let { player ->
        AlertDialog(
            onDismissRequest = { playerToRemove = null },
            title = { Text("Remove player?") },
            text = { Text("Remove ${player.name} from this team roster? Saved match records will remain.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.remove(player.id)
                        playerToRemove = null
                    }
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { playerToRemove = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TeamCard(
    team: TeamProfile,
    onAddPlayer: () -> Unit,
    onRemovePlayer: (PlayerProfile) -> Unit,
    onSetCaptain: (String, String) -> Unit,
    onSetViceCaptain: (String, String) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(team.name, style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(team.location.takeIf { it.isNotBlank() }, team.colorHex)
                    .joinToString(" • ")
            )
            Text("Players: ${team.players.size}")
            Text(
                "Captain: ${team.players.firstOrNull { it.id == team.captainId }?.name ?: "Not set"}"
            )
            Text(
                "Vice-captain: ${team.players.firstOrNull { it.id == team.viceCaptainId }?.name ?: "Not set"}"
            )
            team.players.forEach { player ->
                Column(Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            player.nickname.takeIf { it.isNotBlank() }?.let {
                                "${player.name} ($it)"
                            } ?: player.name
                        )
                        Text(
                            listOfNotNull(
                                player.jerseyNumber?.let { "#$it" },
                                player.role.name.lowercase().replace('_', ' '),
                                player.battingStyle.takeIf { it.isNotBlank() },
                                player.bowlingStyle.takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { onSetCaptain(team.id, player.id) }) {
                            Text("Captain")
                        }
                        TextButton(onClick = { onSetViceCaptain(team.id, player.id) }) {
                            Text("Vice")
                        }
                        TextButton(onClick = { onRemovePlayer(player) }) { Text("Remove") }
                    }
                }
            }
            OutlinedButton(onClick = onAddPlayer, modifier = Modifier.fillMaxWidth()) {
                Text("Add player")
            }
        }
    }
}

@Composable
private fun CreateTeamDialog(
    onDismiss: () -> Unit,
    onCreate: (NewTeam) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#2E7D32") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create team") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(name, { name = it }, label = { Text("Team name") }, singleLine = true)
                OutlinedTextField(location, { location = it }, label = { Text("Location") }, singleLine = true)
                OutlinedTextField(color, { color = it }, label = { Text("Team color (#RRGGBB)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(NewTeam(name, location, color)) },
                enabled = name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddPlayerDialog(
    team: TeamProfile,
    onDismiss: () -> Unit,
    onAdd: (NewPlayer) -> Unit
) {
    var name by remember(team.id) { mutableStateOf("") }
    var nickname by remember(team.id) { mutableStateOf("") }
    var jersey by remember(team.id) { mutableStateOf("") }
    var batting by remember(team.id) { mutableStateOf("") }
    var bowling by remember(team.id) { mutableStateOf("") }
    var role by remember(team.id) { mutableStateOf(PlayerRole.ALL_ROUNDER) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add player to ${team.name}") },
        text = {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(name, { name = it }, label = { Text("Player name") }, singleLine = true)
                OutlinedTextField(nickname, { nickname = it }, label = { Text("Nickname") }, singleLine = true)
                OutlinedTextField(
                    jersey,
                    { jersey = it.filter { char -> char.isDigit() }.take(3) },
                    label = { Text("Jersey number (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(batting, { batting = it }, label = { Text("Batting style") }, singleLine = true)
                OutlinedTextField(bowling, { bowling = it }, label = { Text("Bowling style") }, singleLine = true)
                PlayerRole.entries.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { option ->
                            FilterChip(
                                selected = role == option,
                                onClick = { role = option },
                                label = {
                                    Text(option.name.lowercase().replace('_', ' '))
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val jerseyNumber = if (jersey.isBlank()) null else jersey.toIntOrNull()
                    if (jersey.isBlank() || jerseyNumber != null) {
                        onAdd(
                            NewPlayer(
                                teamId = team.id,
                                name = name,
                                nickname = nickname,
                                jerseyNumber = jerseyNumber,
                                battingStyle = batting,
                                bowlingStyle = bowling,
                                role = role
                            )
                        )
                    }
                },
                enabled = name.isNotBlank()
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
