package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.TournamentTable
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TournamentsScreen(
    viewModel: TournamentViewModel,
    teamViewModel: TeamViewModel,
    publicContentViewModel: PublicContentViewModel?,
    onBack: () -> Unit
) {
    val tables by viewModel.tables.collectAsStateWithLifecycle()
    val teams by teamViewModel.teams.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val emptyPublicContentState = remember {
        MutableStateFlow(PublicContentUiState())
    }
    val publicContentState = publicContentViewModel?.state ?: emptyPublicContentState
    val publicContent by publicContentState.collectAsStateWithLifecycle()
    var showCreate by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tournaments") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    TextButton(onClick = { showCreate = true }) { Text("New") }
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
            publicContent.error?.let {
                TextButton(onClick = { publicContentViewModel?.clearError() }) {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
            if (tables.isEmpty()) {
                Text("Create a tournament with at least two saved teams.")
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    items(tables, key = { it.tournament.id }) { table ->
                        TournamentCard(
                            table = table,
                            isPublic = publicContent.tournaments.any {
                                it.id == table.tournament.id &&
                                    it.ownerId == publicContent.accountId
                            },
                            isPublishedByAnotherAccount = publicContent.tournaments.any {
                                it.id == table.tournament.id &&
                                    it.ownerId != publicContent.accountId
                            },
                            sharingEnabled =
                                publicContentViewModel != null && !publicContent.isBusy,
                            onTogglePublic = {
                                publicContentViewModel?.toggleTournamentVisibility(table)
                            },
                            onUpdatePublic = {
                                publicContentViewModel?.updatePublishedTournament(table)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateTournamentDialog(
            teams = teams,
            onDismiss = { showCreate = false },
            onCreate = { name, teamIds ->
                viewModel.create(name, teamIds)
                showCreate = false
            }
        )
    }
}

@Composable
private fun TournamentCard(
    table: TournamentTable,
    isPublic: Boolean,
    isPublishedByAnotherAccount: Boolean,
    sharingEnabled: Boolean,
    onTogglePublic: () -> Unit,
    onUpdatePublic: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(table.tournament.name, style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth()) {
                Text("Team", modifier = Modifier.weight(2f))
                Text("P", modifier = Modifier.weight(0.35f))
                Text("W", modifier = Modifier.weight(0.35f))
                Text("L", modifier = Modifier.weight(0.35f))
                Text("T", modifier = Modifier.weight(0.35f))
                Text("Pts", modifier = Modifier.weight(0.55f))
                Text("NRR", modifier = Modifier.weight(0.75f))
            }
            table.standings.forEachIndexed { index, standing ->
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        "${index + 1}. ${standing.team.name}",
                        modifier = Modifier.weight(2f)
                    )
                    Text("${standing.played}", modifier = Modifier.weight(0.35f))
                    Text("${standing.won}", modifier = Modifier.weight(0.35f))
                    Text("${standing.lost}", modifier = Modifier.weight(0.35f))
                    Text("${standing.tied}", modifier = Modifier.weight(0.35f))
                    Text("${standing.points}", modifier = Modifier.weight(0.55f))
                    Text(
                        "%.2f".format(Locale.US, standing.netRunRate),
                        modifier = Modifier.weight(0.75f)
                    )
                }
            }
            Text(
                "Points: win 2, tie 1. Link a saved-team match to this tournament " +
                    "to update the table.",
                style = MaterialTheme.typography.bodySmall
            )
            Box {
                TextButton(onClick = { menuExpanded = true }) { Text("More") }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (isPublic) {
                        DropdownMenuItem(
                            text = { Text("Update public table") },
                            enabled = sharingEnabled,
                            onClick = {
                                menuExpanded = false
                                onUpdatePublic()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                when {
                                    isPublishedByAnotherAccount -> "Published by another account"
                                    isPublic -> "Make tournament private"
                                    else -> "Publish tournament table"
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
    }
}

@Composable
private fun CreateTournamentDialog(
    teams: List<TeamProfile>,
    onDismiss: () -> Unit,
    onCreate: (String, List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create tournament") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tournament name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Select participating teams", modifier = Modifier.padding(top = 12.dp))
                if (teams.isEmpty()) {
                    Text("Create teams before setting up a tournament.")
                }
                teams.forEach { team ->
                    Row {
                        Checkbox(
                            checked = team.id in selectedIds,
                            onCheckedChange = { checked ->
                                if (checked) selectedIds.add(team.id)
                                else selectedIds.remove(team.id)
                            }
                        )
                        Text(team.name, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name, selectedIds.toList()) },
                enabled = name.isNotBlank() && selectedIds.size >= 2
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
