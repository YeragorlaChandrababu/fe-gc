package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.OrganizationMembership
import com.fegc.gullycricket.domain.model.OrganizationInvitation
import com.fegc.gullycricket.domain.model.JoinedOrganization
import com.fegc.gullycricket.domain.model.OrganizationSyncConflict
import com.fegc.gullycricket.domain.model.PlayerProfile
import com.fegc.gullycricket.domain.model.TeamMemberRole
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.model.TournamentMemberRole
import com.fegc.gullycricket.domain.model.TournamentTeamRegistration
import com.fegc.gullycricket.domain.model.PersistedTournamentFixture
import com.fegc.gullycricket.domain.model.PublicMatch
import kotlinx.coroutines.flow.Flow

interface OrganizationRepository {
    fun observeMyInvitations(): Flow<List<OrganizationInvitation>>
    fun observeMyOrganizations(): Flow<List<JoinedOrganization>>
    suspend fun acceptOrganizationInvitation(invitation: OrganizationInvitation)
    fun observeMyTeamMembership(teamId: String): Flow<OrganizationMembership?>
    fun observeMyTournamentMembership(tournamentId: String): Flow<OrganizationMembership?>
    fun observeCloudPlayers(teamId: String): Flow<List<PlayerProfile>>
    fun observeTournamentRegistrations(tournamentId: String): Flow<List<TournamentTeamRegistration>>
    fun observeTournamentFixtures(tournamentId: String): Flow<List<PersistedTournamentFixture>>
    fun observeTournamentMatchSummaries(tournamentId: String): Flow<List<PublicMatch>>
    suspend fun saveTournamentFixtures(tournamentId: String, fixtures: List<PersistedTournamentFixture>)
    suspend fun updateTournamentFixture(fixture: PersistedTournamentFixture)
    suspend fun linkTournamentFixtureMatch(tournamentId: String, fixtureId: String, matchId: String)
    suspend fun createCloudTeam(name: String, location: String, colorHex: String): String
    suspend fun publishLocalTeam(team: TeamProfile)
    suspend fun syncLinkedOrganizations(accountId: String)
    fun observeLinkedOrganizationIds(organizationType: String): Flow<Set<String>>
    fun observeOrganizationSyncConflicts(): Flow<List<OrganizationSyncConflict>>
    suspend fun resolveOrganizationConflictKeepLocal(conflict: OrganizationSyncConflict)
    suspend fun resolveOrganizationConflictUseCloud(conflict: OrganizationSyncConflict)
    suspend fun publishLocalTournament(tournament: TournamentProfile)
    suspend fun inviteTeamMember(teamId: String, userId: String, role: TeamMemberRole)
    suspend fun updateOrganizationMemberRole(type: com.fegc.gullycricket.domain.model.OrganizationType, organizationId: String, userId: String, role: String)
    suspend fun reinstateOrganizationMember(type: com.fegc.gullycricket.domain.model.OrganizationType, organizationId: String, userId: String)
    suspend fun suspendOrganizationMember(type: com.fegc.gullycricket.domain.model.OrganizationType, organizationId: String, userId: String)
    suspend fun removeOrganizationMember(type: com.fegc.gullycricket.domain.model.OrganizationType, organizationId: String, userId: String)
    suspend fun acceptTeamInvitation(teamId: String)
    suspend fun addCloudPlayer(player: NewPlayer): String
    suspend fun removeCloudPlayer(teamId: String, playerId: String)
    suspend fun createCloudTournament(name: String, isPublic: Boolean): String
    suspend fun inviteTournamentMember(
        tournamentId: String,
        userId: String,
        role: TournamentMemberRole
    )
    suspend fun acceptTournamentInvitation(tournamentId: String)
    suspend fun applyTeamToTournament(tournamentId: String, teamId: String)
    suspend fun reviewTeamRegistration(
        tournamentId: String,
        teamId: String,
        approved: Boolean,
        rejectionReason: String = ""
    )
}
