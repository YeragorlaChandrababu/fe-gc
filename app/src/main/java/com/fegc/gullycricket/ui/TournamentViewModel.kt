package com.fegc.gullycricket.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.model.MatchStatus
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.PersistedTournamentFixture
import com.fegc.gullycricket.domain.model.isKnockoutPlaceholder
import com.fegc.gullycricket.domain.model.OrganizationInvitation
import com.fegc.gullycricket.domain.model.JoinedOrganization
import com.fegc.gullycricket.domain.model.OrganizationSyncConflict
import com.fegc.gullycricket.domain.model.OrganizationType
import com.fegc.gullycricket.domain.usecase.ObserveMyInvitationsUseCase
import com.fegc.gullycricket.domain.usecase.AcceptOrganizationInvitationUseCase
import com.fegc.gullycricket.domain.usecase.ObserveLinkedTournamentIdsUseCase
import com.fegc.gullycricket.domain.usecase.ObserveOrganizationSyncConflictsUseCase
import com.fegc.gullycricket.domain.usecase.ResolveOrganizationConflictKeepLocalUseCase
import com.fegc.gullycricket.domain.usecase.ResolveOrganizationConflictUseCloudUseCase
import com.fegc.gullycricket.domain.model.TournamentTable
import com.fegc.gullycricket.domain.model.TournamentTeamRegistration
import com.fegc.gullycricket.domain.usecase.ObserveTournamentRegistrationsUseCase
import com.fegc.gullycricket.domain.usecase.ReviewTeamRegistrationUseCase
import com.fegc.gullycricket.domain.model.calculateTournamentStandings
import com.fegc.gullycricket.domain.repository.MatchRepository
import com.fegc.gullycricket.domain.repository.TournamentRepository
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import com.fegc.gullycricket.domain.usecase.CreateTournamentUseCase
import com.fegc.gullycricket.domain.usecase.PublishLocalTournamentUseCase
import com.fegc.gullycricket.domain.usecase.InviteTournamentMemberUseCase
import com.fegc.gullycricket.domain.usecase.AcceptTournamentInvitationUseCase
import com.fegc.gullycricket.domain.usecase.SuspendOrganizationMemberUseCase
import com.fegc.gullycricket.domain.usecase.RemoveOrganizationMemberUseCase
import com.fegc.gullycricket.domain.usecase.ReinstateOrganizationMemberUseCase
import com.fegc.gullycricket.domain.usecase.UpdateOrganizationMemberRoleUseCase
import com.fegc.gullycricket.domain.model.TournamentMemberRole
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class TournamentViewModel @Inject constructor(
    private val repository: TournamentRepository,
    private val matches: MatchRepository,
    private val organizationRepository: OrganizationRepository,
    private val createTournament: CreateTournamentUseCase,
    private val publishLocalTournament: PublishLocalTournamentUseCase,
    private val inviteTournamentMember: InviteTournamentMemberUseCase,
    private val acceptTournamentInvitation: AcceptTournamentInvitationUseCase,
    private val suspendOrganizationMember: SuspendOrganizationMemberUseCase,
    private val removeOrganizationMember: RemoveOrganizationMemberUseCase,
    private val reinstateOrganizationMember: ReinstateOrganizationMemberUseCase,
    private val updateOrganizationMemberRole: UpdateOrganizationMemberRoleUseCase,
    private val observeRegistrations: ObserveTournamentRegistrationsUseCase,
    private val reviewRegistrationUseCase: ReviewTeamRegistrationUseCase,
    observeMyInvitations: ObserveMyInvitationsUseCase,
    private val acceptOrganizationInvitation: AcceptOrganizationInvitationUseCase,
    observeLinkedTournamentIds: ObserveLinkedTournamentIdsUseCase,
    observeOrganizationSyncConflicts: ObserveOrganizationSyncConflictsUseCase,
    private val resolveConflictKeepLocal: ResolveOrganizationConflictKeepLocalUseCase,
    private val resolveConflictUseCloud: ResolveOrganizationConflictUseCloudUseCase
) : ViewModel() {
    private val _tables = MutableStateFlow<List<TournamentTable>>(emptyList())
    val tables: StateFlow<List<TournamentTable>> = _tables

    private val _fixtures = MutableStateFlow<List<PersistedTournamentFixture>>(emptyList())
    val fixtures: StateFlow<List<PersistedTournamentFixture>> = _fixtures
    private val _linkedFixtureMatches = MutableStateFlow<Map<String, MatchSession>>(emptyMap())
    val linkedFixtureMatches: StateFlow<Map<String, MatchSession>> = _linkedFixtureMatches

    private val _publishedTournamentIds = MutableStateFlow<Set<String>>(emptySet())
    val publishedTournamentIds: StateFlow<Set<String>> = _publishedTournamentIds

    private val _syncConflicts = MutableStateFlow<List<OrganizationSyncConflict>>(emptyList())
    val syncConflicts: StateFlow<List<OrganizationSyncConflict>> = _syncConflicts

    private val _publishingTournamentIds = MutableStateFlow<Set<String>>(emptySet())
    val publishingTournamentIds: StateFlow<Set<String>> = _publishingTournamentIds

    private val _selectedRegistrationTournamentId = MutableStateFlow<String?>(null)
    private val _registrations = MutableStateFlow<List<TournamentTeamRegistration>>(emptyList())
    val registrations: StateFlow<List<TournamentTeamRegistration>> = _registrations

    private val _invitations = MutableStateFlow<List<OrganizationInvitation>>(emptyList())
    private val _joinedOrganizations = MutableStateFlow<List<JoinedOrganization>>(emptyList())
    val joinedOrganizations: StateFlow<List<JoinedOrganization>> = _joinedOrganizations
    val invitations: StateFlow<List<OrganizationInvitation>> = _invitations

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        combine(repository.observeFixtures(), matches.observeMatches()) { fixtures, matchList ->
            val matchById = matchList.associateBy { it.id }
            val resolvedFixtures = fixtures.groupBy { it.tournamentId }.flatMap { (tournamentId, tournamentFixtures) ->
                val winnersByMatchNumber = tournamentFixtures.mapNotNull { fixture ->
                    val match = fixture.matchId?.let(matchById::get) ?: return@mapNotNull null
                    if (match.status != MatchStatus.COMPLETED) return@mapNotNull null
                    val winnerName = match.result?.winnerName?.trim()?.takeIf(String::isNotEmpty)
                        ?: return@mapNotNull null
                    val winner = listOf(fixture.homeTeam, fixture.awayTeam)
                        .firstOrNull { it.name.trim().equals(winnerName, ignoreCase = true) }
                        ?: return@mapNotNull null
                    fixture.matchNumber to winner
                }.toMap()
                com.fegc.gullycricket.domain.model.resolveKnockoutFixtureParticipants(
                    tournamentFixtures.map { fixture ->
                        com.fegc.gullycricket.domain.model.TournamentFixture(
                            round = fixture.round,
                            matchNumber = fixture.matchNumber,
                            homeTeam = fixture.homeTeam,
                            awayTeam = fixture.awayTeam
                        )
                    },
                    winnersByMatchNumber
                ).map { Triple(tournamentId, it.round, it.matchNumber) to it }
            }.toMap()
            val displayedFixtures = fixtures.map { fixture ->
                val linkedMatch = fixture.matchId?.let(matchById::get)
                val resolved = resolvedFixtures[Triple(fixture.tournamentId, fixture.round, fixture.matchNumber)]
                fixture.copy(
                    homeTeam = resolved?.homeTeam ?: fixture.homeTeam,
                    awayTeam = resolved?.awayTeam ?: fixture.awayTeam,
                    status = when {
                        linkedMatch?.status == MatchStatus.COMPLETED ->
                            com.fegc.gullycricket.domain.model.TournamentFixtureStatus.COMPLETED
                        linkedMatch != null && fixture.status != com.fegc.gullycricket.domain.model.TournamentFixtureStatus.CANCELLED ->
                            com.fegc.gullycricket.domain.model.TournamentFixtureStatus.LIVE
                        else -> fixture.status
                    }
                )
            }
            displayedFixtures to matchById
        }.onEach { (updatedFixtures, matchById) ->
            _fixtures.value = updatedFixtures
            _linkedFixtureMatches.value = updatedFixtures.mapNotNull { fixture ->
                fixture.matchId?.let { id -> matchById[id]?.let { id to it } }
            }.toMap()
        }
            .catch { error -> reportError("Could not load fixture schedules", error) }
            .launchIn(viewModelScope)
        observeLinkedTournamentIds().onEach { _publishedTournamentIds.value = it }
            .catch { error -> reportError("Could not load cloud tournament links", error) }
            .launchIn(viewModelScope)
        observeOrganizationSyncConflicts().onEach { conflicts -> _syncConflicts.value = conflicts.filter { it.organizationType == OrganizationType.TOURNAMENT } }
            .catch { error -> reportError("Could not load synchronization conflicts", error) }
            .launchIn(viewModelScope)
        organizationRepository.observeMyOrganizations().onEach { _joinedOrganizations.value = it }
            .catch { error -> reportError("Could not load joined organizations", error) }
            .launchIn(viewModelScope)
        observeMyInvitations().onEach { _invitations.value = it }.catch { error -> reportError("Could not load invitations", error) }.launchIn(viewModelScope)
        _selectedRegistrationTournamentId
            .flatMapLatest { tournamentId ->
                if (tournamentId.isNullOrBlank()) flowOf(emptyList())
                else observeRegistrations(tournamentId)
            }
            .onEach { _registrations.value = it }
            .catch { error -> reportError("Could not load tournament registrations", error) }
            .launchIn(viewModelScope)

        combine(repository.observeTournaments(), matches.observeMatches()) { tournaments, matchList ->
            tournaments.map { tournament ->
                TournamentTable(
                    tournament = tournament,
                    standings = calculateTournamentStandings(tournament, matchList)
                )
            }
        }
            .onEach { _tables.value = it }
            .catch { error -> reportError("Could not load tournaments", error) }
            .launchIn(viewModelScope)
    }

    fun create(name: String, teamIds: List<String>) {
        viewModelScope.launch {
            clearError()
            try {
                createTournament(name, teamIds)
            } catch (error: Exception) {
                reportError("Could not create tournament", error)
            }
        }
    }

    fun saveGeneratedFixtures(tournament: TournamentProfile, generated: List<com.fegc.gullycricket.domain.model.TournamentFixture>) {
        viewModelScope.launch {
            clearError()
            try {
                val existing = _fixtures.value.filter { it.tournamentId == tournament.id }.associateBy { it.round to it.matchNumber }
                val rows = generated.map { item ->
                    val old = existing[item.round to item.matchNumber]?.takeIf {
                        it.homeTeam.id == item.homeTeam.id && it.awayTeam.id == item.awayTeam.id
                    }
                    PersistedTournamentFixture(
                        id = old?.id ?: "${tournament.id}:${item.round}:${item.matchNumber}",
                        tournamentId = tournament.id, round = item.round, matchNumber = item.matchNumber,
                        homeTeam = item.homeTeam, awayTeam = item.awayTeam,
                        status = old?.status ?: com.fegc.gullycricket.domain.model.TournamentFixtureStatus.SCHEDULED,
                        scheduledAtMillis = old?.scheduledAtMillis, venue = old?.venue.orEmpty(),
                        overs = old?.overs ?: 5, matchId = old?.matchId
                    )
                }
                val linkedFixtures = existing.values.filter { it.matchId != null }
                require(linkedFixtures.all { old ->
                    rows.any { next ->
                        next.id == old.id &&
                            next.homeTeam.id == old.homeTeam.id &&
                            next.awayTeam.id == old.awayTeam.id
                    }
                }) { "A fixture linked to a match cannot be removed or reassigned" }
                repository.saveFixtures(tournament.id, rows)
            } catch (error: Exception) { reportError("Could not save fixture schedule", error) }
        }
    }
    fun updateFixture(fixture: PersistedTournamentFixture) {
        viewModelScope.launch { clearError(); try { repository.updateFixture(fixture) } catch (error: Exception) { reportError("Could not update fixture", error) } }
    }
    fun linkFixtureMatch(fixtureId: String, matchId: String) {
        viewModelScope.launch { clearError(); try { repository.linkFixtureMatch(fixtureId, matchId) } catch (error: Exception) { reportError("Could not link fixture match", error) } }
    }

    fun observeSharedTournamentFixtures(tournamentId: String) =
        organizationRepository.observeTournamentFixtures(tournamentId)

    fun observeSharedTournamentMatchSummaries(tournamentId: String) =
        organizationRepository.observeTournamentMatchSummaries(tournamentId)

    fun saveSharedTournamentFixtures(tournamentId: String, generated: List<com.fegc.gullycricket.domain.model.TournamentFixture>) {
        viewModelScope.launch {
            clearError()
            try {
                val existing = organizationRepository.observeTournamentFixtures(tournamentId).first()
                    .associateBy { it.round to it.matchNumber }
                val fixtures = generated.map { item ->
                    val old = existing[item.round to item.matchNumber]?.takeIf {
                        it.homeTeam.id == item.homeTeam.id && it.awayTeam.id == item.awayTeam.id
                    }
                    PersistedTournamentFixture(
                        id = old?.id ?: "$tournamentId:${item.round}:${item.matchNumber}",
                        tournamentId = tournamentId, round = item.round, matchNumber = item.matchNumber,
                        homeTeam = item.homeTeam, awayTeam = item.awayTeam,
                        status = old?.status ?: com.fegc.gullycricket.domain.model.TournamentFixtureStatus.SCHEDULED,
                        scheduledAtMillis = old?.scheduledAtMillis, venue = old?.venue.orEmpty(),
                        overs = old?.overs ?: 5, matchId = old?.matchId
                    )
                }
                val linkedFixtures = existing.values.filter { it.matchId != null }
                require(linkedFixtures.all { old ->
                    fixtures.any { next ->
                        next.id == old.id &&
                            next.homeTeam.id == old.homeTeam.id &&
                            next.awayTeam.id == old.awayTeam.id
                    }
                }) { "A shared fixture linked to a match cannot be removed or reassigned" }
                organizationRepository.saveTournamentFixtures(tournamentId, fixtures)
            } catch (error: Exception) { reportError("Could not save shared tournament fixtures", error) }
        }
    }

    fun linkSharedTournamentFixtureMatch(
        tournamentId: String,
        fixtureId: String,
        matchId: String,
        onLinked: () -> Unit
    ) {
        viewModelScope.launch {
            clearError()
            try {
                organizationRepository.linkTournamentFixtureMatch(tournamentId, fixtureId, matchId)
                onLinked()
            } catch (error: Exception) {
                reportError("Match was created, but the shared fixture could not be linked: ${error.message}", error)
            }
        }
    }

    fun updateSharedTournamentFixture(fixture: PersistedTournamentFixture) {
        viewModelScope.launch {
            clearError()
            try { organizationRepository.updateTournamentFixture(fixture) }
            catch (error: Exception) { reportError("Could not update shared fixture", error) }
        }
    }

    /**
     * Persists knockout participants resolved from completed shared matches before
     * allowing a manager to create the next match. The callback only runs after
     * the cloud fixture update succeeds, preventing a match from being created
     * against participants that exist only in the local UI projection.
     */
    fun prepareSharedFixtureForStart(
        savedFixture: PersistedTournamentFixture,
        resolvedFixture: PersistedTournamentFixture,
        onReady: (PersistedTournamentFixture) -> Unit
    ) {
        viewModelScope.launch {
            clearError()
            try {
                require(savedFixture.id == resolvedFixture.id &&
                    savedFixture.tournamentId == resolvedFixture.tournamentId) {
                    "Resolved fixture does not match the saved fixture"
                }
                require(savedFixture.matchId == null && resolvedFixture.matchId == null) {
                    "This fixture is already linked to a match"
                }
                require(savedFixture.status == com.fegc.gullycricket.domain.model.TournamentFixtureStatus.SCHEDULED &&
                    resolvedFixture.status == com.fegc.gullycricket.domain.model.TournamentFixtureStatus.SCHEDULED) {
                    "Only scheduled fixtures can be started"
                }
                require(!resolvedFixture.homeTeam.isKnockoutPlaceholder() &&
                    !resolvedFixture.awayTeam.isKnockoutPlaceholder()) {
                    "Both knockout participants must be confirmed before starting"
                }
                val participantsChanged =
                    savedFixture.homeTeam.id != resolvedFixture.homeTeam.id ||
                        savedFixture.homeTeam.name != resolvedFixture.homeTeam.name ||
                        savedFixture.awayTeam.id != resolvedFixture.awayTeam.id ||
                        savedFixture.awayTeam.name != resolvedFixture.awayTeam.name
                if (participantsChanged) {
                    organizationRepository.updateTournamentFixture(resolvedFixture)
                }
                onReady(resolvedFixture)
            } catch (error: Exception) {
                reportError("Could not prepare shared fixture", error)
            }
        }
    }

    fun publish(tournament: TournamentProfile) {
        if (tournament.id in _publishingTournamentIds.value ||
            tournament.id in _publishedTournamentIds.value
        ) return
        viewModelScope.launch {
            clearError()
            _publishingTournamentIds.value = _publishingTournamentIds.value + tournament.id
            try {
                publishLocalTournament(tournament)
                _publishedTournamentIds.value = _publishedTournamentIds.value + tournament.id
            } catch (error: Exception) {
                reportError("Could not publish ${tournament.name}", error)
            } finally {
                _publishingTournamentIds.value = _publishingTournamentIds.value - tournament.id
            }
        }
    }

    fun openRegistrationReview(tournamentId: String) {
        _registrations.value = emptyList()
        _selectedRegistrationTournamentId.value = tournamentId
    }

    fun closeRegistrationReview() {
        _selectedRegistrationTournamentId.value = null
        _registrations.value = emptyList()
    }

    fun reviewRegistration(tournamentId: String, teamId: String, approved: Boolean, rejectionReason: String = "") {
        viewModelScope.launch {
            clearError()
            try {
                reviewRegistrationUseCase(tournamentId, teamId, approved, rejectionReason)
            } catch (error: Exception) {
                reportError("Could not review team registration", error)
            }
        }
    }

    fun acceptInboxInvitation(invitation: OrganizationInvitation) {
        viewModelScope.launch { clearError(); try { acceptOrganizationInvitation(invitation) } catch (error: Exception) { reportError("Could not accept invitation", error) } }
    }

    fun acceptInvitation(tournamentId: String) {
        viewModelScope.launch {
            clearError()
            try {
                acceptTournamentInvitation(tournamentId.trim())
            } catch (error: Exception) {
                reportError("Could not accept tournament invitation", error)
            }
        }
    }

    fun invite(tournamentId: String, userId: String, role: TournamentMemberRole) {
        viewModelScope.launch {
            clearError()
            try {
                inviteTournamentMember(tournamentId, userId, role)
            } catch (error: Exception) {
                reportError("Could not invite tournament member", error)
            }
        }
    }

    fun suspendMember(tournamentId: String, userId: String) {
        viewModelScope.launch {
            clearError()
            try { suspendOrganizationMember(OrganizationType.TOURNAMENT, tournamentId, userId) }
            catch (error: Exception) { reportError("Could not suspend tournament member", error) }
        }
    }

    fun updateMemberRole(organizationId: String, userId: String, role: String) {
        viewModelScope.launch {
            clearError()
            try { updateOrganizationMemberRole(OrganizationType.TOURNAMENT, organizationId, userId, role) }
            catch (error: Exception) { reportError("Could not update member role", error) }
        }
    }

    fun reinstateMember(organizationId: String, userId: String) {
        viewModelScope.launch {
            clearError()
            try { reinstateOrganizationMember(OrganizationType.TOURNAMENT, organizationId, userId) }
            catch (error: Exception) { reportError("Could not reinstate member", error) }
        }
    }

    fun removeMember(tournamentId: String, userId: String) {
        viewModelScope.launch {
            clearError()
            try { removeOrganizationMember(OrganizationType.TOURNAMENT, tournamentId, userId) }
            catch (error: Exception) { reportError("Could not remove tournament member", error) }
        }
    }

    fun resolveConflictKeepLocal(conflict: OrganizationSyncConflict) {
        viewModelScope.launch {
            clearError()
            try {
                resolveConflictKeepLocal.invoke(conflict)
            } catch (error: Exception) {
                reportError("Could not resume organization synchronization", error)
            }
        }
    }

    fun resolveConflictUseCloud(conflict: OrganizationSyncConflict) {
        viewModelScope.launch {
            clearError()
            try {
                resolveConflictUseCloud.invoke(conflict)
            } catch (error: Exception) {
                reportError("Could not restore the cloud organization", error)
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    private fun reportError(context: String, error: Throwable) {
        Log.e(TAG, context, error)
        _error.value = error.message?.takeIf { it.isNotBlank() } ?: context
    }

    private companion object {
        const val TAG = "TournamentViewModel"
    }
}
