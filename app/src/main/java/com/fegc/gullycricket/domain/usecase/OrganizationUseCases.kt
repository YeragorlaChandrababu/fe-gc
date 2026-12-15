package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.TeamMemberRole
import com.fegc.gullycricket.domain.model.TournamentMemberRole
import com.fegc.gullycricket.domain.model.validateMemberUserId
import com.fegc.gullycricket.domain.model.validateOrganizationName
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import javax.inject.Inject

class CreateCloudTeamUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(name: String, location: String, colorHex: String): String {
        val normalizedName = validateOrganizationName(name, 40)
        require(Regex("^#[0-9A-Fa-f]{6}$").matches(colorHex)) {
            "Team color must be a six-digit hex color"
        }
        require(location.length <= 80) { "Location must be 80 characters or fewer" }
        return repository.createCloudTeam(normalizedName, location.trim(), colorHex.uppercase())
    }
}

class InviteTeamMemberUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(teamId: String, userId: String, role: TeamMemberRole) {
        require(teamId.isNotBlank()) { "Select a team" }
        require(role != TeamMemberRole.OWNER) { "Owner role cannot be assigned by invitation" }
        repository.inviteTeamMember(teamId, validateMemberUserId(userId), role)
    }
}

class AcceptTeamInvitationUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(teamId: String) {
        require(teamId.isNotBlank()) { "Select a team" }
        repository.acceptTeamInvitation(teamId)
    }
}

class CreateCloudTournamentUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(name: String, isPublic: Boolean): String =
        repository.createCloudTournament(validateOrganizationName(name), isPublic)
}

class InviteTournamentMemberUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(
        tournamentId: String,
        userId: String,
        role: TournamentMemberRole
    ) {
        require(tournamentId.isNotBlank()) { "Select a tournament" }
        require(role != TournamentMemberRole.OWNER) {
            "Owner role cannot be assigned by invitation"
        }
        repository.inviteTournamentMember(
            tournamentId,
            validateMemberUserId(userId),
            role
        )
    }
}

class AcceptTournamentInvitationUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(tournamentId: String) {
        require(tournamentId.isNotBlank()) { "Select a tournament" }
        repository.acceptTournamentInvitation(tournamentId)
    }
}
