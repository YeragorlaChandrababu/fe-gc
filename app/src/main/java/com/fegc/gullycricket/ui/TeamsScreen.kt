package com.fegc.gullycricket.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.NewTeam
import com.fegc.gullycricket.domain.model.PlayerProfile
import com.fegc.gullycricket.domain.model.PlayerRole
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.TeamMemberRole

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamsScreen(viewModel: TeamViewModel, onBack: () -> Unit) {
    val teams by viewModel.teams.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val invitations by viewModel.invitations.collectAsStateWithLifecycle()
    val joinedOrganizations by viewModel.joinedOrganizations.collectAsStateWithLifecycle()
    val publishedTeamIds by viewModel.publishedTeamIds.collectAsStateWithLifecycle()
    val syncConflicts by viewModel.syncConflicts.collectAsStateWithLifecycle()
    val publishingTeamIds by viewModel.publishingTeamIds.collectAsStateWithLifecycle()
    val snackbarHostState = rememberAppSnackbarHostState()
    ShowAppErrorSnackbar(error, snackbarHostState, viewModel::clearError)
    var showCreateTeam by remember { mutableStateOf(false) }
    var addingPlayerTo by remember { mutableStateOf<TeamProfile?>(null) }
    var invitingTeam by remember { mutableStateOf<TeamProfile?>(null) }
    var acceptingTeamInvite by remember { mutableStateOf(false) }
    var showInvitations by remember { mutableStateOf(false) }
    var managingMembership by remember { mutableStateOf<com.fegc.gullycricket.domain.model.JoinedOrganization?>(null) }
    var playerToRemove by remember { mutableStateOf<PlayerProfile?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val visibleTeams = teams.filter { team ->
        searchQuery.isBlank() ||
            team.name.contains(searchQuery, ignoreCase = true) ||
            team.location.contains(searchQuery, ignoreCase = true) ||
            team.players.any { player ->
                player.name.contains(searchQuery, ignoreCase = true) ||
                    player.nickname.contains(searchQuery, ignoreCase = true)
            }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Teams & players") },
                navigationIcon = { BackIconButton(onBack) },
                actions = {
                    TextButton(onClick = { showCreateTeam = true }) { Text("New team") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CricketHero(
                        "SQUAD MANAGEMENT",
                        "Your teams",
                        "Manage squads, leadership and shared teams."
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DashboardMetric("Teams", teams.size.toString(), Modifier.weight(1f))
                            DashboardMetric("Players", teams.sumOf { it.players.size }.toString(), Modifier.weight(1f))
                        }
                        Button(onClick = { showCreateTeam = true }, modifier = Modifier.fillMaxWidth()) { Text("Create team") }
                    }
            OrganizationSyncConflictBanner(syncConflicts, viewModel::resolveConflictKeepLocal, viewModel::resolveConflictUseCloud)
            OutlinedButton(onClick = { showInvitations = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("My invitations (${invitations.size})") }
            val joinedTeams = joinedOrganizations.filter { it.organizationType == com.fegc.gullycricket.domain.model.OrganizationType.TEAM }
            if (joinedTeams.isNotEmpty()) {
                Text("Teams shared with me", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                joinedTeams.forEach { joined ->
                    Card(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(parseTeamColor(joined.colorHex) ?: MaterialTheme.colorScheme.primary))
                                Text(joined.organizationName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp))
                            }
                            if (joined.location.isNotBlank()) Text(joined.location, style = MaterialTheme.typography.bodySmall)
                            Text("${joined.players.size} players · Role: " + joined.role.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall)
                            if (joined.players.isNotEmpty()) {
                                Text(joined.players.take(4).joinToString(" · ") { it.name } + if (joined.players.size > 4) " + ${joined.players.size - 4} more" else "", style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Shared cloud roster · read-only on this device", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (joined.role in setOf("OWNER", "MANAGER")) {
                                OutlinedButton(onClick = { managingMembership = joined }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Manage members")
                                }
                            }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { acceptingTeamInvite = true },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) { Text("Accept team invitation") }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search teams or players") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
                }
            }
            if (teams.isEmpty()) {
                item { ManagementEmptyCard("Build your squad", "Create a team, add players and manage your roster in one place.", "Create team") { showCreateTeam = true } }
            } else if (visibleTeams.isEmpty()) {
                item { Text("No teams or players match that search.", modifier = Modifier.padding(16.dp)) }
            } else {
                    items(visibleTeams, key = TeamProfile::id) { team ->
                        TeamCard(
                            team = team,
                            onAddPlayer = { addingPlayerTo = team },
                            onRemovePlayer = { playerToRemove = it },
                            onSetCaptain = viewModel::setCaptain,
                            onSetViceCaptain = viewModel::setViceCaptain,
                            onPublish = viewModel::publish,
                            onInvite = { invitingTeam = team },
                            isPublished = team.id in publishedTeamIds,
                            isPublishing = team.id in publishingTeamIds
                        )
                    }
            }
        }
    }

    managingMembership?.let { organization ->
        OrganizationMemberActionsDialog(
            organizationName = organization.organizationName,
            members = organization.memberships,
            auditEvents = organization.auditEvents,
            onDismiss = { managingMembership = null },
            onSuspend = { userId -> viewModel.suspendMember(organization.organizationId, userId); managingMembership = null },
            onRemove = { userId -> viewModel.removeMember(organization.organizationId, userId); managingMembership = null },
            onReinvite = { userId -> viewModel.reinstateMember(organization.organizationId, userId) },
            onInvite = { userId -> viewModel.invite(organization.organizationId, userId, TeamMemberRole.PLAYER) },
            onChangeRole = { userId, role -> viewModel.updateMemberRole(organization.organizationId, userId, role) },
            availableRoles = if (organization.role == "OWNER") listOf("MANAGER", "CAPTAIN", "PLAYER") else listOf("CAPTAIN", "PLAYER")
        )
    }
    if (showInvitations) OrganizationInvitationsDialog(invitations, viewModel::acceptInboxInvitation) { showInvitations = false }
    if (acceptingTeamInvite) {
        AcceptInvitationDialog(
            title = "Accept team invitation",
            organizationLabel = "Team ID",
            onDismiss = { acceptingTeamInvite = false },
            onAccept = { teamId ->
                viewModel.acceptInvitation(teamId)
                acceptingTeamInvite = false
            }
        )
    }
    invitingTeam?.let { team ->
        InviteMemberDialog(
            title = "Invite to ${team.name}",
            roles = TeamMemberRole.entries.filter { it != TeamMemberRole.OWNER }.map { it.name },
            onDismiss = { invitingTeam = null },
            onInvite = { userId, role ->
                viewModel.invite(team.id, userId, TeamMemberRole.valueOf(role))
                invitingTeam = null
            }
        )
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

private fun parseTeamColor(hex: String): Color? {
    if (!Regex("^#[0-9A-Fa-f]{6}$").matches(hex)) return null
    val rgb = hex.substring(1).toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}

@Composable
private fun TeamCard(
    team: TeamProfile,
    onAddPlayer: () -> Unit,
    onRemovePlayer: (PlayerProfile) -> Unit,
    onSetCaptain: (String, String) -> Unit,
    onSetViceCaptain: (String, String) -> Unit,
    onPublish: (TeamProfile) -> Unit,
    onInvite: () -> Unit,
    isPublished: Boolean,
    isPublishing: Boolean
) {
    val teamColor = parseTeamColor(team.colorHex) ?: MaterialTheme.colorScheme.primary
    var expanded by rememberSaveable(team.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CricketMonogram(team.name, teamColor, Modifier.size(54.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                ) {
                    Text(team.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        listOfNotNull(
                            team.location.takeIf { it.isNotBlank() },
                            if (isPublished) "Account-linked team" else "Local team"
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text("${team.players.size} players", style = MaterialTheme.typography.labelLarge)
            }
            HorizontalDivider()
            Text(
                "Captain: ${team.players.firstOrNull { it.id == team.captainId }?.name ?: "Not set"}"
            )
            Text(
                "Vice-captain: ${team.players.firstOrNull { it.id == team.viceCaptainId }?.name ?: "Not set"}"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("SQUAD", style = MaterialTheme.typography.labelLarge)
                if (team.players.isNotEmpty()) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Hide squad" else "View squad")
                    }
                }
            }
            if (team.players.isNotEmpty() && !expanded) {
                Text(team.players.groupingBy { it.role }.eachCount().entries.joinToString(" · ") {
                    "${it.value} ${it.key.name.lowercase().replace('_', ' ')}"
                }, style = MaterialTheme.typography.bodySmall)
            }
            if (team.players.isEmpty()) {
                Text(
                    "No players yet. Add the squad to use saved-player selection in match setup.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else if (expanded) {
                team.players.forEachIndexed { index, player ->
                    if (index > 0) HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CricketMonogram(player.name, teamColor, Modifier.size(42.dp), player.jerseyNumber?.toString())
                        Column(Modifier.weight(1f)) {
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
                        val leadership = when (player.id) {
                            team.captainId -> "Captain"
                            team.viceCaptainId -> "Vice-captain"
                            else -> null
                        }
                        leadership?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = { onSetCaptain(team.id, player.id) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (team.captainId == player.id) "Captain ✓" else "Set captain")
                        }
                        TextButton(
                            onClick = { onSetViceCaptain(team.id, player.id) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (team.viceCaptainId == player.id) "Vice ✓" else "Set vice")
                        }
                        TextButton(
                            onClick = { onRemovePlayer(player) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onAddPlayer,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Add player")
            }
            OutlinedButton(
                onClick = { onPublish(team) },
                enabled = !isPublished && !isPublishing,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(
                    when {
                        isPublished -> "Automatic backup enabled"
                        isPublishing -> "Enabling backup…"
                        else -> "Back up team and squad"
                    }
                )
            }
            OutlinedButton(onClick = onInvite, modifier = Modifier.fillMaxWidth()) {
                Text("Invite team member")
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
    val validColor = Regex("^#[0-9A-Fa-f]{6}$").matches(color.trim())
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
                Text("TEAM COLOUR", style = MaterialTheme.typography.labelMedium)
                listOf("#2E7D32", "#1565C0", "#C62828", "#6A1B9A", "#EF6C00", "#263238").chunked(3).forEach { palette ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        palette.forEach { hex ->
                            FilterChip(
                                selected = color.equals(hex, ignoreCase = true),
                                onClick = { color = hex },
                                label = { Box(Modifier.size(24.dp).clip(CircleShape).background(parseTeamColor(hex) ?: MaterialTheme.colorScheme.primary)) }
                            )
                        }
                    }
                }
                OutlinedTextField(color, { color = it }, label = { Text("Custom colour (#RRGGBB)") }, singleLine = true)
                if (name.trim().length > 40) {
                    Text(
                        "Team names can be at most 40 characters.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (!validColor) {
                    Text(
                        "Enter a six-digit hex color, such as #2E7D32.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(NewTeam(name.trim(), location.trim(), color.trim())) },
                enabled = name.isNotBlank() && name.trim().length <= 40 && validColor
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
                if (name.trim().length > 40) {
                    Text(
                        "Player names can be at most 40 characters.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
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
                                name = name.trim(),
                                nickname = nickname.trim(),
                                jerseyNumber = jerseyNumber,
                                battingStyle = batting.trim(),
                                bowlingStyle = bowling.trim(),
                                role = role
                            )
                        )
                    }
                },
                enabled = name.isNotBlank() && name.trim().length <= 40
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


@Composable
private fun CricketMonogram(name: String, color: Color, modifier: Modifier = Modifier, jersey: String? = null) {
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        .take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = color,
        contentColor = if (color.luminance() > 0.42f) Color.Black else Color.White
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(jersey ?: initials, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
