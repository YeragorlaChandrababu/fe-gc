package com.fegc.gullycricket.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.TournamentMemberRole
import com.fegc.gullycricket.domain.model.TournamentTable
import com.fegc.gullycricket.domain.model.TournamentTeamRegistration
import com.fegc.gullycricket.domain.model.TeamRegistrationStatus
import com.fegc.gullycricket.domain.model.generateDoubleRoundRobinFixtures
import com.fegc.gullycricket.domain.model.generateKnockoutTournamentFixtures
import com.fegc.gullycricket.domain.model.generateRoundRobinFixtures
import com.fegc.gullycricket.domain.model.isKnockoutPlaceholder
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TournamentsScreen(
    viewModel: TournamentViewModel,
    teamViewModel: TeamViewModel,
    publicContentViewModel: PublicContentViewModel?,
    onBack: () -> Unit,
    onCreateFixture: (String, String, String) -> Unit = { _, _, _ -> },
    onCreateScheduledFixture: (com.fegc.gullycricket.domain.model.PersistedTournamentFixture) -> Unit = {},
    onCreateSharedFixture: (com.fegc.gullycricket.domain.model.PersistedTournamentFixture) -> Unit = {}
) {
    val tables by viewModel.tables.collectAsStateWithLifecycle()
    val savedFixtures by viewModel.fixtures.collectAsStateWithLifecycle()
    val linkedFixtureMatches by viewModel.linkedFixtureMatches.collectAsStateWithLifecycle()
    val teams by teamViewModel.teams.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val invitations by viewModel.invitations.collectAsStateWithLifecycle()
    val joinedOrganizations by viewModel.joinedOrganizations.collectAsStateWithLifecycle()
    val publishedTournamentIds by viewModel.publishedTournamentIds.collectAsStateWithLifecycle()
    val syncConflicts by viewModel.syncConflicts.collectAsStateWithLifecycle()
    val publishingTournamentIds by viewModel.publishingTournamentIds.collectAsStateWithLifecycle()
    val registrations by viewModel.registrations.collectAsStateWithLifecycle()
    val emptyPublicContentState = remember {
        MutableStateFlow(PublicContentUiState())
    }
    val publicContentState = publicContentViewModel?.state ?: emptyPublicContentState
    val publicContent by publicContentState.collectAsStateWithLifecycle()
    val snackbarHostState = rememberAppSnackbarHostState()
    ShowAppErrorSnackbar(error, snackbarHostState, viewModel::clearError)
    ShowAppErrorSnackbar(
        publicContent.error,
        snackbarHostState
    ) { publicContentViewModel?.clearError() }
    var showCreate by remember { mutableStateOf(false) }
    var invitingTournament by remember { mutableStateOf<TournamentTable?>(null) }
    var acceptingTournamentInvite by remember { mutableStateOf(false) }
    var showInvitations by remember { mutableStateOf(false) }
    var managingMembership by remember { mutableStateOf<com.fegc.gullycricket.domain.model.JoinedOrganization?>(null) }
    var registrationFilter by remember { mutableStateOf("ALL") }
    var reviewingTournament by remember { mutableStateOf<TournamentTable?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Tournaments") },
                navigationIcon = { BackIconButton(onBack) },
                actions = {
                    TextButton(onClick = { showCreate = true }) { Text("New") }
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
                        "COMPETITION CENTRE",
                        "Your tournaments",
                        "Organize fixtures, registrations and standings."
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DashboardMetric("Tournaments", tables.size.toString(), Modifier.weight(1f))
                            DashboardMetric("Fixtures", savedFixtures.size.toString(), Modifier.weight(1f))
                        }
                        Button(onClick = { showCreate = true }, modifier = Modifier.fillMaxWidth(), enabled = teams.size >= 2) { Text("Create tournament") }
                    }
            OrganizationSyncConflictBanner(syncConflicts, viewModel::resolveConflictKeepLocal, viewModel::resolveConflictUseCloud)
            OutlinedButton(onClick = { showInvitations = true }, modifier = Modifier.fillMaxWidth()) { Text("My invitations (${invitations.size})") }
            val joinedTournaments = joinedOrganizations.filter { it.organizationType == com.fegc.gullycricket.domain.model.OrganizationType.TOURNAMENT }
            if (joinedTournaments.isNotEmpty()) {
                Text("Tournaments shared with me", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                joinedTournaments.forEach { joined ->
                    SharedTournamentCard(
                        joined = joined,
                        viewModel = viewModel,
                        onManageMembers = { managingMembership = joined },
                        onCreateFixture = onCreateSharedFixture
                    )
                }
            }
            OutlinedButton(
                onClick = { acceptingTournamentInvite = true },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) { Text("Accept tournament invitation") }
                }
            }
            if (tables.isEmpty()) {
                item { ManagementEmptyCard(
                    "Your next tournament",
                    if (teams.size < 2) "Add at least two teams in Teams & players to organize a tournament." else "Set up fixtures, standings and a competition format.",
                    if (teams.size < 2) null else "Create tournament"
                ) { showCreate = true } }
            } else {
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
                            },
                            onPublishCloud = { viewModel.publish(table.tournament) },
                            onInvite = { invitingTournament = table },
                            onCreateFixture = { fixture -> onCreateFixture(table.tournament.id, fixture.homeTeam.id, fixture.awayTeam.id) },
                            savedFixtures = savedFixtures.filter { it.tournamentId == table.tournament.id },
                            linkedFixtureMatches = linkedFixtureMatches,
                            onSaveFixtures = { viewModel.saveGeneratedFixtures(table.tournament, it) },
                            onCreateScheduledFixture = onCreateScheduledFixture,
                            onUpdateFixture = viewModel::updateFixture,
                            onReviewRegistrations = {
                                reviewingTournament = table
                                viewModel.openRegistrationReview(table.tournament.id)
                            },
                            isCloudPublished = table.tournament.id in publishedTournamentIds,
                            isCloudPublishing = table.tournament.id in publishingTournamentIds
                        )
                    }
            }
        }
    }

    reviewingTournament?.let { table ->
        RegistrationReviewDialog(
            tournamentName = table.tournament.name,
            registrations = registrations,
            selectedFilter = registrationFilter,
            onFilterChange = { registrationFilter = it },
            onReview = { teamId, approved, reason ->
                viewModel.reviewRegistration(table.tournament.id, teamId, approved, reason)
            },
            onDismiss = {
                reviewingTournament = null
                viewModel.closeRegistrationReview()
            }
        )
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
            onInvite = { userId -> viewModel.invite(organization.organizationId, userId, TournamentMemberRole.PLAYER) },
            onChangeRole = { userId, role -> viewModel.updateMemberRole(organization.organizationId, userId, role) },
            availableRoles = if (organization.role == "OWNER") listOf("ORGANIZER", "SCORER", "PLAYER", "SPECTATOR") else listOf("SCORER", "PLAYER", "SPECTATOR")
        )
    }
    if (showInvitations) OrganizationInvitationsDialog(invitations, viewModel::acceptInboxInvitation) { showInvitations = false }
    if (acceptingTournamentInvite) {
        AcceptInvitationDialog(
            title = "Accept tournament invitation",
            organizationLabel = "Tournament ID",
            onDismiss = { acceptingTournamentInvite = false },
            onAccept = { tournamentId ->
                viewModel.acceptInvitation(tournamentId)
                acceptingTournamentInvite = false
            }
        )
    }
    invitingTournament?.let { table ->
        InviteMemberDialog(
            title = "Invite to ${table.tournament.name}",
            roles = TournamentMemberRole.entries
                .filter { it != TournamentMemberRole.OWNER }
                .map { it.name },
            onDismiss = { invitingTournament = null },
            onInvite = { userId, role ->
                viewModel.invite(table.tournament.id, userId, TournamentMemberRole.valueOf(role))
                invitingTournament = null
            }
        )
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
private fun SharedTournamentCard(
    joined: com.fegc.gullycricket.domain.model.JoinedOrganization,
    viewModel: TournamentViewModel,
    onManageMembers: () -> Unit,
    onCreateFixture: (com.fegc.gullycricket.domain.model.PersistedTournamentFixture) -> Unit
) {
    val fixtureFlow = remember(joined.organizationId) {
        viewModel.observeSharedTournamentFixtures(joined.organizationId)
    }
    val fixtures by fixtureFlow.collectAsStateWithLifecycle(emptyList())
    val matchSummaries by remember(joined.organizationId) {
        viewModel.observeSharedTournamentMatchSummaries(joined.organizationId)
    }.collectAsStateWithLifecycle(emptyList())
    var editingFixture by remember(joined.organizationId) {
        mutableStateOf<com.fegc.gullycricket.domain.model.PersistedTournamentFixture?>(null)
    }
    var sharedFixtureFormat by remember(joined.organizationId) { mutableStateOf("LEAGUE") }
    val canManageFixtures = joined.role in setOf("OWNER", "ORGANIZER")
    val approvedTeams = joined.registrations
        .filter { it.status == TeamRegistrationStatus.APPROVED }
        .map { com.fegc.gullycricket.domain.model.TournamentTeam(it.teamId, it.teamName) }
    val resolvedSharedFixtures = remember(fixtures, matchSummaries) {
        com.fegc.gullycricket.domain.model.resolveSharedKnockoutFixtureParticipants(
            fixtures,
            matchSummaries
        ).associateBy { it.round to it.matchNumber }
    }

    Card(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(joined.organizationName, style = MaterialTheme.typography.titleSmall)
            Text("Role: " + joined.role.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall)
            joined.tournamentStatus?.let {
                Text("Status: " + it.lowercase().replace('_', ' ').replaceFirstChar { value -> value.uppercase() }, style = MaterialTheme.typography.bodySmall)
            }
            Text("${joined.registrations.size} registered teams", style = MaterialTheme.typography.bodySmall)
            if (joined.registrations.isNotEmpty()) {
                Text(joined.registrations.take(5).joinToString(" · ") { it.teamName }, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
            Text("FIXTURES · ${fixtures.size}", style = MaterialTheme.typography.labelLarge)
            if (fixtures.isEmpty()) {
                Text("No fixture schedule published yet.", style = MaterialTheme.typography.bodySmall)
            } else {
                fixtures.sortedWith(compareBy({ it.round }, { it.matchNumber })).forEach { savedFixture ->
                    val resolved = resolvedSharedFixtures[savedFixture.round to savedFixture.matchNumber]
                    val fixture = if (resolved == null) savedFixture else savedFixture.copy(
                        homeTeam = resolved.homeTeam,
                        awayTeam = resolved.awayTeam
                    )
                    val awaitingWinner = fixture.homeTeam.isKnockoutPlaceholder() ||
                        fixture.awayTeam.isKnockoutPlaceholder()
                    val linkedSummary = fixture.matchId?.let { id -> matchSummaries.firstOrNull { it.id == id } }
                    val displayStatus = when {
                        linkedSummary?.status?.equals("COMPLETED", ignoreCase = true) == true -> "COMPLETED"
                        linkedSummary != null && !linkedSummary.status.equals("COMPLETED", ignoreCase = true) -> "LIVE"
                        else -> fixture.status.name
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("R${fixture.round} · ${fixture.homeTeam.name} vs ${fixture.awayTeam.name}", style = MaterialTheme.typography.bodyMedium)
                            if (awaitingWinner) {
                                Text("Awaiting confirmed winner", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                            Text(
                                "${displayStatus} · " +
                                    (fixture.scheduledAtMillis?.let { java.text.SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(java.util.Date(it)) } ?: "Date TBD") +
                                    (fixture.venue.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            linkedSummary?.let { summary ->
                                Text(
                                    summary.inningsScores.joinToString("  •  ").ifBlank { summary.result ?: "Live scoring started" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                summary.result?.takeIf { summary.status == "COMPLETED" }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (canManageFixtures) {
                            Column(horizontalAlignment = Alignment.End) {
                                if (fixture.matchId == null) {
                                    TextButton(onClick = { editingFixture = fixture }) { Text("Edit") }
                                    TextButton(
                                        onClick = {
                                            val nextStatus = if (fixture.status == com.fegc.gullycricket.domain.model.TournamentFixtureStatus.CANCELLED) {
                                                com.fegc.gullycricket.domain.model.TournamentFixtureStatus.SCHEDULED
                                            } else {
                                                com.fegc.gullycricket.domain.model.TournamentFixtureStatus.CANCELLED
                                            }
                                            viewModel.updateSharedTournamentFixture(fixture.copy(status = nextStatus))
                                        }
                                    ) {
                                        Text(if (fixture.status == com.fegc.gullycricket.domain.model.TournamentFixtureStatus.CANCELLED) "Reschedule" else "Cancel")
                                    }
                                }
                                if (fixture.matchId == null && fixture.status == com.fegc.gullycricket.domain.model.TournamentFixtureStatus.SCHEDULED && !awaitingWinner) {
                                    TextButton(
                                        onClick = {
                                            viewModel.prepareSharedFixtureForStart(
                                                savedFixture = savedFixture,
                                                resolvedFixture = fixture,
                                                onReady = onCreateFixture
                                            )
                                        }
                                    ) { Text("Start match") }
                                } else if (fixture.matchId != null) {
                                    Text("Match linked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
            if (canManageFixtures) {
                Text("FIXTURE FORMAT", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sharedFixtureFormat == "LEAGUE",
                        onClick = { sharedFixtureFormat = "LEAGUE" },
                        label = { Text("League") }
                    )
                    FilterChip(
                        selected = sharedFixtureFormat == "KNOCKOUT",
                        onClick = { sharedFixtureFormat = "KNOCKOUT" },
                        label = { Text("Knockout") }
                    )
                }
                OutlinedButton(
                    onClick = {
                        val generated = if (sharedFixtureFormat == "KNOCKOUT") {
                            com.fegc.gullycricket.domain.model.generateKnockoutTournamentFixtures(approvedTeams)
                        } else {
                            com.fegc.gullycricket.domain.model.generateRoundRobinFixtures(approvedTeams)
                        }
                        viewModel.saveSharedTournamentFixtures(joined.organizationId, generated)
                    },
                    enabled = approvedTeams.size >= 2,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (fixtures.isEmpty()) "Generate fixture schedule" else "Refresh fixture schedule") }
                OutlinedButton(onClick = onManageMembers, modifier = Modifier.fillMaxWidth()) {
                    Text("Manage members")
                }
                Text("Organizer controls · changes sync to the cloud", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            } else {
                Text("Shared cloud tournament · view only", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    editingFixture?.let { fixture ->
        FixtureScheduleDialog(
            fixture = fixture,
            onDismiss = { editingFixture = null },
            onSave = { updated ->
                viewModel.updateSharedTournamentFixture(updated)
                editingFixture = null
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
    onUpdatePublic: () -> Unit,
    onPublishCloud: () -> Unit,
    onInvite: () -> Unit,
    onReviewRegistrations: () -> Unit,
    onCreateFixture: (com.fegc.gullycricket.domain.model.TournamentFixture) -> Unit,
    savedFixtures: List<com.fegc.gullycricket.domain.model.PersistedTournamentFixture>,
    linkedFixtureMatches: Map<String, com.fegc.gullycricket.domain.model.MatchSession>,
    onSaveFixtures: (List<com.fegc.gullycricket.domain.model.TournamentFixture>) -> Unit,
    onCreateScheduledFixture: (com.fegc.gullycricket.domain.model.PersistedTournamentFixture) -> Unit,
    onUpdateFixture: (com.fegc.gullycricket.domain.model.PersistedTournamentFixture) -> Unit,
    isCloudPublished: Boolean,
    isCloudPublishing: Boolean
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var fixtureFilter by remember { mutableStateOf("ALL") }
    var editingFixture by remember { mutableStateOf<com.fegc.gullycricket.domain.model.PersistedTournamentFixture?>(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("TOURNAMENT CENTRE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(table.tournament.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("${table.tournament.teams.size} teams · ${savedFixtures.size} saved fixtures · ${savedFixtures.count { it.status.name == "COMPLETED" }} completed",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            TextButton(onClick = onInvite) { Text("Invite organizer or member") }
            OutlinedButton(onClick = onReviewRegistrations, modifier = Modifier.fillMaxWidth()) {
                Text("Review team registrations")
            }
            OutlinedButton(
                onClick = onPublishCloud,
                enabled = !isCloudPublished && !isCloudPublishing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when {
                        isCloudPublished -> "Published to account ✓"
                        isCloudPublishing -> "Publishing tournament…"
                        else -> "Publish tournament and registrations"
                    }
                )
            }
            var showAllFixtures by remember(table.tournament.id) { mutableStateOf(false) }
            var fixtureFormat by remember(table.tournament.id) { mutableStateOf("SINGLE") }
            val fixtures = remember(table.tournament.teams, fixtureFormat) {
                when (fixtureFormat) {
                    "DOUBLE" -> generateDoubleRoundRobinFixtures(table.tournament.teams)
                    "KNOCKOUT" -> generateKnockoutTournamentFixtures(table.tournament.teams)
                    else -> generateRoundRobinFixtures(table.tournament.teams)
                }
            }
            Text("FIXTURE FORMAT", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = fixtureFormat == "SINGLE", onClick = { fixtureFormat = "SINGLE"; showAllFixtures = false }, label = { Text("Single league") })
                FilterChip(selected = fixtureFormat == "DOUBLE", onClick = { fixtureFormat = "DOUBLE"; showAllFixtures = false }, label = { Text("Home & away") })
                FilterChip(selected = fixtureFormat == "KNOCKOUT", onClick = { fixtureFormat = "KNOCKOUT"; showAllFixtures = false }, label = { Text("Knockout") })
            }
            Text(
                "FIXTURES · " + when (fixtureFormat) {
                    "DOUBLE" -> "DOUBLE ROUND ROBIN"
                    "KNOCKOUT" -> "SINGLE ELIMINATION"
                    else -> "SINGLE ROUND ROBIN"
                },
                style = MaterialTheme.typography.labelLarge
            )
            if (fixtureFormat == "KNOCKOUT") {
                Text(
                    "Seeded bracket with automatic byes. Later-round matches unlock only after the previous match has a confirmed winner.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (fixtureFormat == "KNOCKOUT") {
                KnockoutRoundPreview(fixtures)
            }
            OutlinedButton(
                onClick = { onSaveFixtures(fixtures) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (savedFixtures.isEmpty()) "Save fixture schedule" else "Refresh generated schedule") }
            if (savedFixtures.isNotEmpty()) {
                Text("MATCH CENTRE", style = MaterialTheme.typography.labelLarge)
                val fixtureFilters = listOf("ALL", "SCHEDULED", "LIVE", "COMPLETED", "CANCELLED")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    fixtureFilters.forEach { filter ->
                        FilterChip(selected = fixtureFilter == filter, onClick = { fixtureFilter = filter }, label = { Text(filter.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
                Text("SAVED FIXTURES · ${savedFixtures.size}", style = MaterialTheme.typography.labelLarge)
                savedFixtures.filter { fixtureFilter == "ALL" || it.status.name == fixtureFilter }.forEach { saved ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Round ${saved.round} · Match #${saved.matchNumber}", style = MaterialTheme.typography.labelMedium)
                            Text("${saved.homeTeam.name} vs ${saved.awayTeam.name}", style = MaterialTheme.typography.titleSmall)
                            val linkedMatch = saved.matchId?.let(linkedFixtureMatches::get)
                            linkedMatch?.let { match ->
                                val first = match.firstInnings
                                val second = match.secondInnings
                                Text(
                                    buildString {
                                        append("${match.firstBattingTeam}: ${first.runs}/${first.wickets} (${first.legalBalls / 6}.${first.legalBalls % 6})")
                                        if (second != null) {
                                            append("  ·  ${match.secondBattingTeam}: ${second.runs}/${second.wickets} (${second.legalBalls / 6}.${second.legalBalls % 6})")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                match.result?.statement?.let { result ->
                                    Text(result, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(
                                "${saved.status.name} · ${saved.overs} overs" +
                                    (saved.venue.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "") +
                                    (saved.scheduledAtMillis?.let { " · " + java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(java.util.Date(it)) } ?: " · Date not set"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(com.fegc.gullycricket.domain.model.TournamentFixtureStatus.SCHEDULED, com.fegc.gullycricket.domain.model.TournamentFixtureStatus.LIVE, com.fegc.gullycricket.domain.model.TournamentFixtureStatus.CANCELLED).forEach { status ->
                                    FilterChip(
                                        selected = saved.status == status,
                                        onClick = { onUpdateFixture(saved.copy(status = status)) },
                                        label = { Text(status.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { editingFixture = saved }) { Text("Schedule details") }
                                TextButton(
                                    onClick = { onCreateScheduledFixture(saved) },
                                    enabled = saved.matchId == null &&
                                        saved.status.name == "SCHEDULED" &&
                                        !saved.homeTeam.isKnockoutPlaceholder() &&
                                        !saved.awayTeam.isKnockoutPlaceholder()
                                ) {
                                    Text(
                                        when {
                                            saved.matchId != null -> "Match linked"
                                            saved.status.name != "SCHEDULED" -> "Not scheduled"
                                            saved.homeTeam.isKnockoutPlaceholder() || saved.awayTeam.isKnockoutPlaceholder() -> "Await winner"
                                            else -> "Create match"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Text("${fixtures.size} matches · ${fixtures.maxOfOrNull { it.round } ?: 0} rounds", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            fixtures.take(if (showAllFixtures) fixtures.size else 4).groupBy { it.round }.forEach { (round, roundFixtures) ->
                Text("Round $round", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                roundFixtures.forEach { fixture ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("#${fixture.matchNumber}", modifier = Modifier.width(36.dp), style = MaterialTheme.typography.labelSmall)
                        Text(fixture.homeTeam.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("vs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(fixture.awayTeam.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(
                            onClick = { onCreateFixture(fixture) },
                            enabled = !fixture.homeTeam.isKnockoutPlaceholder() && !fixture.awayTeam.isKnockoutPlaceholder()
                        ) {
                            Text(if (fixture.homeTeam.isKnockoutPlaceholder() || fixture.awayTeam.isKnockoutPlaceholder()) "Await winner" else "Set up")
                        }
                    }
                }
            }
            if (fixtures.size > 4) {
                TextButton(onClick = { showAllFixtures = !showAllFixtures }) {
                    Text(if (showAllFixtures) "Show fewer fixtures" else "Show all ${fixtures.size} fixtures")
                }
            }
            HorizontalDivider()
            Text("LEAGUE STANDINGS", style = MaterialTheme.typography.labelLarge)
            HorizontalDivider()
            table.standings.forEachIndexed { index, standing ->
                if (index > 0) HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${index + 1}",
                        modifier = Modifier.width(32.dp),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Column(Modifier.weight(1f)) {
                        Text(standing.team.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${standing.played} P  ·  ${standing.won} W  ·  " +
                                "${standing.lost} L  ·  ${standing.tied} T",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("PTS", style = MaterialTheme.typography.labelSmall)
                        Text(
                            "${standing.points}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(
                        Modifier
                            .width(58.dp)
                            .padding(start = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("NRR", style = MaterialTheme.typography.labelSmall)
                        Text("%.2f".format(Locale.US, standing.netRunRate))
                    }
                }
            }
            HorizontalDivider()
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
    editingFixture?.let { fixture ->
        FixtureScheduleDialog(
            fixture = fixture,
            onDismiss = { editingFixture = null },
            onSave = { updated -> onUpdateFixture(updated); editingFixture = null }
        )
    }
}

@Composable
private fun FixtureScheduleDialog(
    fixture: com.fegc.gullycricket.domain.model.PersistedTournamentFixture,
    onDismiss: () -> Unit,
    onSave: (com.fegc.gullycricket.domain.model.PersistedTournamentFixture) -> Unit
) {
    var dateTime by remember(fixture.id) {
        mutableStateOf(fixture.scheduledAtMillis?.let {
            java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date(it))
        }.orEmpty())
    }
    var venue by remember(fixture.id) { mutableStateOf(fixture.venue) }
    var overs by remember(fixture.id) { mutableStateOf(fixture.overs.toString()) }
    val parsedTime = remember(dateTime) {
        runCatching {
            java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                .apply { isLenient = false }.parse(dateTime.trim())?.time
        }.getOrNull()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule match ${fixture.matchNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${fixture.homeTeam.name} vs ${fixture.awayTeam.name}", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(value = dateTime, onValueChange = { dateTime = it }, label = { Text("Date & time (yyyy-MM-dd HH:mm)") }, singleLine = true)
                OutlinedTextField(value = venue, onValueChange = { venue = it.take(120) }, label = { Text("Venue") }, singleLine = true)
                OutlinedTextField(value = overs, onValueChange = { overs = it.filter(Char::isDigit).take(2) }, label = { Text("Overs") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text("Leave date and time empty to keep this fixture unscheduled.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(fixture.copy(scheduledAtMillis = if (dateTime.isBlank()) null else parsedTime, venue = venue.trim(), overs = overs.toInt())) },
                enabled = (dateTime.isBlank() || parsedTime != null) && (overs.toIntOrNull()?.let { it in 1..50 } == true)
            ) { Text("Save schedule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RegistrationReviewDialog(
    tournamentName: String,
    registrations: List<TournamentTeamRegistration>,
    selectedFilter: String,
    onFilterChange: (String) -> Unit,
    onReview: (String, Boolean, String) -> Unit,
    onDismiss: () -> Unit
) {
    var rejectionReasons by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrations · $tournamentName") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL", "PENDING", "APPROVED", "REJECTED").forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
                val filteredRegistrations = registrations.filter {
                    selectedFilter == "ALL" || it.status.name == selectedFilter
                }
                Text("${filteredRegistrations.size} registrations", style = MaterialTheme.typography.labelLarge)
                if (registrations.isEmpty()) {
                    Text("No team registrations are available yet.")
                } else if (filteredRegistrations.isEmpty()) {
                    Text("No ${selectedFilter.lowercase()} registrations.")
                } else {
                    filteredRegistrations.forEach { item ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(item.teamName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Status: ${item.status.name.lowercase()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Submitted by ${item.submittedBy}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (item.status == TeamRegistrationStatus.REJECTED && item.rejectionReason.isNotBlank()) {
                                    Text("Rejection reason: " + item.rejectionReason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                                if (item.status == TeamRegistrationStatus.PENDING) {
                                    OutlinedTextField(
                                        value = rejectionReasons[item.teamId].orEmpty(),
                                        onValueChange = { value -> rejectionReasons = rejectionReasons + (item.teamId to value.take(240)) },
                                        label = { Text("Reason for rejection") },
                                        supportingText = { Text("Required to reject · 240 characters max") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { onReview(item.teamId, true, "") }) { Text("Approve") }
                                        TextButton(enabled = rejectionReasons[item.teamId].orEmpty().isNotBlank(), onClick = { onReview(item.teamId, false, rejectionReasons[item.teamId].orEmpty()) }) { Text("Reject") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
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
            Column(
                Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState())
            ) {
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


@Composable
private fun KnockoutRoundPreview(fixtures: List<com.fegc.gullycricket.domain.model.TournamentFixture>) {
    val rounds = fixtures.groupBy { it.round }.toSortedMap()
    if (rounds.isEmpty()) return
    Text("BRACKET PREVIEW", style = MaterialTheme.typography.labelLarge)
    Text("Generated pairings · save the schedule to track results", style = MaterialTheme.typography.bodySmall)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rounds.forEach { (round, matches) ->
            Column(Modifier.width(180.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (round == rounds.keys.last()) "Final" else "Round $round",
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                matches.forEach { fixture ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("MATCH ${fixture.matchNumber}", style = MaterialTheme.typography.labelSmall)
                            Text(fixture.homeTeam.name, style = MaterialTheme.typography.bodyMedium)
                            HorizontalDivider()
                            Text(fixture.awayTeam.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
