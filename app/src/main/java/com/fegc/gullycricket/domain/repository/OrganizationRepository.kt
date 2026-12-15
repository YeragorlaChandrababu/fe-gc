package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.OrganizationMembership
import com.fegc.gullycricket.domain.model.TeamMemberRole
import com.fegc.gullycricket.domain.model.TournamentMemberRole
import kotlinx.coroutines.flow.Flow

interface OrganizationRepository {
    fun observeMyTeamMembership(teamId: String): Flow<OrganizationMembership?>
    fun observeMyTournamentMembership(tournamentId: String): Flow<OrganizationMembership?>
    suspend fun createCloudTeam(name: String, location: String, colorHex: String): String
    suspend fun inviteTeamMember(teamId: String, userId: String, role: TeamMemberRole)
    suspend fun acceptTeamInvitation(teamId: String)
    suspend fun createCloudTournament(name: String, isPublic: Boolean): String
    suspend fun inviteTournamentMember(
        tournamentId: String,
        userId: String,
        role: TournamentMemberRole
    )
    suspend fun acceptTournamentInvitation(tournamentId: String)
}
