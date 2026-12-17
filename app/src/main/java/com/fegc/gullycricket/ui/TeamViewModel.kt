package com.fegc.gullycricket.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.NewTeam
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.OrganizationInvitation
import com.fegc.gullycricket.domain.model.JoinedOrganization
import com.fegc.gullycricket.domain.model.OrganizationSyncConflict
import com.fegc.gullycricket.domain.model.OrganizationType
import com.fegc.gullycricket.domain.usecase.ObserveMyInvitationsUseCase
import com.fegc.gullycricket.domain.usecase.AcceptOrganizationInvitationUseCase
import com.fegc.gullycricket.domain.usecase.ObserveLinkedTeamIdsUseCase
import com.fegc.gullycricket.domain.usecase.ObserveOrganizationSyncConflictsUseCase
import com.fegc.gullycricket.domain.usecase.ResolveOrganizationConflictKeepLocalUseCase
import com.fegc.gullycricket.domain.usecase.ResolveOrganizationConflictUseCloudUseCase
import com.fegc.gullycricket.domain.repository.TeamRepository
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import com.fegc.gullycricket.domain.usecase.AddPlayerUseCase
import com.fegc.gullycricket.domain.usecase.CreateTeamUseCase
import com.fegc.gullycricket.domain.usecase.PublishLocalTeamUseCase
import com.fegc.gullycricket.domain.usecase.InviteTeamMemberUseCase
import com.fegc.gullycricket.domain.usecase.AcceptTeamInvitationUseCase
import com.fegc.gullycricket.domain.usecase.SuspendOrganizationMemberUseCase
import com.fegc.gullycricket.domain.usecase.RemoveOrganizationMemberUseCase
import com.fegc.gullycricket.domain.usecase.ReinstateOrganizationMemberUseCase
import com.fegc.gullycricket.domain.usecase.UpdateOrganizationMemberRoleUseCase
import com.fegc.gullycricket.domain.model.TeamMemberRole
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

@HiltViewModel
class TeamViewModel @Inject constructor(
    private val repository: TeamRepository,
    private val organizationRepository: OrganizationRepository,
    private val createTeam: CreateTeamUseCase,
    private val addPlayer: AddPlayerUseCase,
    private val publishLocalTeam: PublishLocalTeamUseCase,
    private val inviteTeamMember: InviteTeamMemberUseCase,
    private val acceptTeamInvitation: AcceptTeamInvitationUseCase,
    private val suspendOrganizationMember: SuspendOrganizationMemberUseCase,
    private val removeOrganizationMember: RemoveOrganizationMemberUseCase,
    private val reinstateOrganizationMember: ReinstateOrganizationMemberUseCase,
    private val updateOrganizationMemberRole: UpdateOrganizationMemberRoleUseCase,
    observeMyInvitations: ObserveMyInvitationsUseCase,
    private val acceptOrganizationInvitation: AcceptOrganizationInvitationUseCase,
    observeLinkedTeamIds: ObserveLinkedTeamIdsUseCase,
    observeOrganizationSyncConflicts: ObserveOrganizationSyncConflictsUseCase,
    private val resolveConflictKeepLocal: ResolveOrganizationConflictKeepLocalUseCase,
    private val resolveConflictUseCloud: ResolveOrganizationConflictUseCloudUseCase
) : ViewModel() {
    private val _teams = MutableStateFlow<List<TeamProfile>>(emptyList())
    val teams: StateFlow<List<TeamProfile>> = _teams

    private val _publishedTeamIds = MutableStateFlow<Set<String>>(emptySet())
    val publishedTeamIds: StateFlow<Set<String>> = _publishedTeamIds

    private val _syncConflicts = MutableStateFlow<List<OrganizationSyncConflict>>(emptyList())
    val syncConflicts: StateFlow<List<OrganizationSyncConflict>> = _syncConflicts

    private val _publishingTeamIds = MutableStateFlow<Set<String>>(emptySet())
    val publishingTeamIds: StateFlow<Set<String>> = _publishingTeamIds

    private val _invitations = MutableStateFlow<List<OrganizationInvitation>>(emptyList())
    private val _joinedOrganizations = MutableStateFlow<List<JoinedOrganization>>(emptyList())
    val joinedOrganizations: StateFlow<List<JoinedOrganization>> = _joinedOrganizations
    val invitations: StateFlow<List<OrganizationInvitation>> = _invitations

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        observeLinkedTeamIds().onEach { _publishedTeamIds.value = it }
            .catch { error -> reportError("Could not load cloud team links", error) }
            .launchIn(viewModelScope)
        observeOrganizationSyncConflicts().onEach { conflicts -> _syncConflicts.value = conflicts.filter { it.organizationType == OrganizationType.TEAM } }
            .catch { error -> reportError("Could not load synchronization conflicts", error) }
            .launchIn(viewModelScope)
        organizationRepository.observeMyOrganizations().onEach { _joinedOrganizations.value = it }
            .catch { error -> reportError("Could not load joined organizations", error) }
            .launchIn(viewModelScope)
        observeMyInvitations().onEach { _invitations.value = it }.catch { error -> reportError("Could not load invitations", error) }.launchIn(viewModelScope)
        repository.observeTeams()
            .onEach { _teams.value = it }
            .catch { error -> reportError("Could not load teams", error) }
            .launchIn(viewModelScope)
    }

    fun create(newTeam: NewTeam) {
        viewModelScope.launch {
            clearError()
            try {
                createTeam(newTeam)
            } catch (error: Exception) {
                reportError("Could not create team", error)
            }
        }
    }

    fun add(newPlayer: NewPlayer) {
        viewModelScope.launch {
            clearError()
            try {
                addPlayer(newPlayer)
            } catch (error: Exception) {
                reportError("Could not add player", error)
            }
        }
    }

    fun publish(team: TeamProfile) {
        if (team.id in _publishingTeamIds.value || team.id in _publishedTeamIds.value) return
        viewModelScope.launch {
            clearError()
            _publishingTeamIds.value = _publishingTeamIds.value + team.id
            try {
                publishLocalTeam(team)
                _publishedTeamIds.value = _publishedTeamIds.value + team.id
            } catch (error: Exception) {
                reportError("Could not publish ${team.name}", error)
            } finally {
                _publishingTeamIds.value = _publishingTeamIds.value - team.id
            }
        }
    }

    fun acceptInboxInvitation(invitation: OrganizationInvitation) {
        viewModelScope.launch { clearError(); try { acceptOrganizationInvitation(invitation) } catch (error: Exception) { reportError("Could not accept invitation", error) } }
    }

    fun acceptInvitation(teamId: String) {
        viewModelScope.launch {
            clearError()
            try {
                acceptTeamInvitation(teamId.trim())
            } catch (error: Exception) {
                reportError("Could not accept team invitation", error)
            }
        }
    }

    fun invite(teamId: String, userId: String, role: TeamMemberRole) {
        viewModelScope.launch {
            clearError()
            try {
                inviteTeamMember(teamId, userId, role)
            } catch (error: Exception) {
                reportError("Could not invite team member", error)
            }
        }
    }

    fun suspendMember(teamId: String, userId: String) {
        viewModelScope.launch {
            clearError()
            try { suspendOrganizationMember(OrganizationType.TEAM, teamId, userId) }
            catch (error: Exception) { reportError("Could not suspend team member", error) }
        }
    }

    fun updateMemberRole(organizationId: String, userId: String, role: String) {
        viewModelScope.launch {
            clearError()
            try { updateOrganizationMemberRole(OrganizationType.TEAM, organizationId, userId, role) }
            catch (error: Exception) { reportError("Could not update member role", error) }
        }
    }

    fun reinstateMember(organizationId: String, userId: String) {
        viewModelScope.launch {
            clearError()
            try { reinstateOrganizationMember(OrganizationType.TEAM, organizationId, userId) }
            catch (error: Exception) { reportError("Could not reinstate member", error) }
        }
    }

    fun removeMember(teamId: String, userId: String) {
        viewModelScope.launch {
            clearError()
            try { removeOrganizationMember(OrganizationType.TEAM, teamId, userId) }
            catch (error: Exception) { reportError("Could not remove team member", error) }
        }
    }

    fun remove(playerId: String) {
        viewModelScope.launch {
            clearError()
            try {
                repository.removePlayer(playerId)
            } catch (error: Exception) {
                reportError("Could not remove player", error)
            }
        }
    }

    fun setCaptain(teamId: String, playerId: String) {
        updateLeadership("Could not set captain") {
            repository.setCaptain(teamId, playerId)
        }
    }

    fun setViceCaptain(teamId: String, playerId: String) {
        updateLeadership("Could not set vice-captain") {
            repository.setViceCaptain(teamId, playerId)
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

    private fun updateLeadership(context: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            clearError()
            try {
                action()
            } catch (error: Exception) {
                reportError(context, error)
            }
        }
    }

    private companion object {
        const val TAG = "TeamViewModel"
    }
}
