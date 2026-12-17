package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.OrganizationInvitation
import com.fegc.gullycricket.domain.model.OrganizationSyncConflict
import com.fegc.gullycricket.domain.model.PlayerProfile
import com.fegc.gullycricket.domain.model.TeamMemberRole
import com.fegc.gullycricket.domain.model.TournamentTeamRegistration
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.model.TournamentMemberRole
import com.fegc.gullycricket.domain.model.validateMemberUserId
import com.fegc.gullycricket.domain.model.validateOrganizationName
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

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

class ObserveCloudPlayersUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    operator fun invoke(teamId: String): Flow<List<PlayerProfile>> {
        require(teamId.isNotBlank()) { "Select a team" }
        return repository.observeCloudPlayers(teamId)
    }
}

class AddCloudPlayerUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(player: NewPlayer): String {
        require(player.teamId.isNotBlank()) { "Select a team" }
        require(player.name.isNotBlank()) { "Enter a player name" }
        require(player.name.trim().length <=  40) {
            "Player name must be 40 characters or fewer"
        }
        require(player.nickname.length <= 40) { "Nickname must be 40 characters or fewer" }
        require(player.jerseyNumber == null || player.jerseyNumber in 0..999) {
            "Jersey number must be between 0 and 999"
        }
        require(player.battingStyle.length <= 40 && player.bowlingStyle.length <= 40) {
            "Batting and bowling styles must be 40 characters or fewer"
        }
        return repository.addCloudPlayer(player)
    }
}

class RemoveCloudPlayerUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(teamId: String, playerId: String) {
        require(teamId.isNotBlank() && playerId.isNotBlank()) {
            "Team and player are required"
        }
        repository.removeCloudPlayer(teamId, playerId)
    }
}

class ObserveTournamentRegistrationsUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    operator fun invoke(tournamentId: String): Flow<List<TournamentTeamRegistration>> {
        require(tournamentId.isNotBlank()) { "Select a tournament" }
        return repository.observeTournamentRegistrations(tournamentId)
    }
}

class ApplyTeamToTournamentUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(tournamentId: String, teamId: String) {
        require(tournamentId.isNotBlank() && teamId.isNotBlank()) {
            "Select a tournament and team"
        }
        repository.applyTeamToTournament(tournamentId, teamId)
    }
}

class ReviewTeamRegistrationUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(tournamentId: String, teamId: String, approved: Boolean, rejectionReason: String = "") {
        require(tournamentId.isNotBlank() && teamId.isNotBlank()) { "Select a tournament and team" }
        val reason = rejectionReason.trim()
        require(approved || reason.isNotBlank()) { "Provide a reason when rejecting a registration" }
        require(reason.length <= 240) { "Rejection reason must be 240 characters or fewer" }
        repository.reviewTeamRegistration(tournamentId, teamId, approved, reason)
    }
}

class PublishLocalTeamUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(team: TeamProfile) {
        require(team.id.isNotBlank()) { "Team ID is required" }
        repository.publishLocalTeam(team)
    }
}

class PublishLocalTournamentUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(tournament: TournamentProfile) {
        require(tournament.id.isNotBlank()) { "Tournament ID is required" }
        repository.publishLocalTournament(tournament)
    }
}


class ObserveMyInvitationsUseCase @Inject constructor(private val repository: OrganizationRepository) {
    operator fun invoke(): Flow<List<OrganizationInvitation>> = repository.observeMyInvitations()
}

class AcceptOrganizationInvitationUseCase @Inject constructor(private val repository: OrganizationRepository) {
    suspend operator fun invoke(invitation: OrganizationInvitation) {
        require(invitation.organizationId.isNotBlank()) { "Invitation is missing its organization ID" }
        repository.acceptOrganizationInvitation(invitation)
    }
}


class ObserveLinkedTeamIdsUseCase @Inject constructor(private val repository: OrganizationRepository) {
    operator fun invoke(): Flow<Set<String>> = repository.observeLinkedOrganizationIds("TEAM")
}

class ObserveLinkedTournamentIdsUseCase @Inject constructor(private val repository: OrganizationRepository) {
    operator fun invoke(): Flow<Set<String>> = repository.observeLinkedOrganizationIds("TOURNAMENT")
}


class ObserveOrganizationSyncConflictsUseCase @Inject constructor(private val repository: OrganizationRepository) {
    operator fun invoke(): Flow<List<OrganizationSyncConflict>> = repository.observeOrganizationSyncConflicts()
}


class ResolveOrganizationConflictKeepLocalUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(conflict: OrganizationSyncConflict) {
        require(conflict.organizationId.isNotBlank()) { "Organization ID is missing" }
        require(conflict.remoteVersion >= 0L) { "Remote version is invalid" }
        repository.resolveOrganizationConflictKeepLocal(conflict)
    }
}


class ResolveOrganizationConflictUseCloudUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(conflict: OrganizationSyncConflict) {
        require(conflict.organizationId.isNotBlank()) { "Organization ID is missing" }
        require(conflict.remoteVersion >= 0L) { "Remote version is invalid" }
        repository.resolveOrganizationConflictUseCloud(conflict)
    }
}


class SuspendOrganizationMemberUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(
        type: com.fegc.gullycricket.domain.model.OrganizationType,
        organizationId: String,
        userId: String
    ) {
        require(organizationId.isNotBlank() && userId.isNotBlank()) {
            "Organization and member are required"
        }
        repository.suspendOrganizationMember(type, organizationId, validateMemberUserId(userId))
    }
}

class RemoveOrganizationMemberUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(
        type: com.fegc.gullycricket.domain.model.OrganizationType,
        organizationId: String,
        userId: String
    ) {
        require(organizationId.isNotBlank() && userId.isNotBlank()) {
            "Organization and member are required"
        }
        repository.removeOrganizationMember(type, organizationId, validateMemberUserId(userId))
    }
}


class ReinstateOrganizationMemberUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(
        type: com.fegc.gullycricket.domain.model.OrganizationType,
        organizationId: String,
        userId: String
    ) {
        require(organizationId.isNotBlank() && userId.isNotBlank()) { "Organization and member are required" }
        repository.reinstateOrganizationMember(type, organizationId, validateMemberUserId(userId))
    }
}


class UpdateOrganizationMemberRoleUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(
        type: com.fegc.gullycricket.domain.model.OrganizationType,
        organizationId: String,
        userId: String,
        role: String
    ) {
        require(organizationId.isNotBlank() && userId.isNotBlank()) { "Organization and member are required" }
        val allowed = if (type == com.fegc.gullycricket.domain.model.OrganizationType.TEAM)
            setOf("MANAGER", "CAPTAIN", "PLAYER")
        else setOf("ORGANIZER", "SCORER", "PLAYER", "SPECTATOR")
        require(role in allowed) { "Select a valid role" }
        repository.updateOrganizationMemberRole(type, organizationId, validateMemberUserId(userId), role)
    }
}
