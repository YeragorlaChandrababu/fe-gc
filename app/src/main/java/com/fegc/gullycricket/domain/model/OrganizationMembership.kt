package com.fegc.gullycricket.domain.model

enum class OrganizationType { TEAM, TOURNAMENT }
enum class MembershipStatus { INVITED, ACTIVE, SUSPENDED }
enum class TeamMemberRole { OWNER, MANAGER, CAPTAIN, PLAYER }
enum class TournamentMemberRole { OWNER, ORGANIZER, SCORER, PLAYER, SPECTATOR }
enum class TeamRegistrationStatus { PENDING, APPROVED, REJECTED }

data class OrganizationAuditEvent(
    val id: String, val action: String, val actorId: String, val targetUserId: String,
    val previousRole: String = "", val newRole: String = "",
    val previousStatus: String = "", val newStatus: String = "",
    val createdAtMillis: Long = 0L
)

data class OrganizationMembership(
    val organizationId: String,
    val organizationType: OrganizationType,
    val userId: String,
    val role: String,
    val status: MembershipStatus,
    val displayName: String = "",
    val photoUrl: String? = null
)

data class TournamentTeamRegistration(
    val teamId: String,
    val teamName: String,
    val submittedBy: String,
    val status: TeamRegistrationStatus,
    val rejectionReason: String = ""
)

fun validateOrganizationName(value: String, maxLength: Int = 60): String {
    val normalized = value.trim().replace(Regex("\\s+"), " ")
    require(normalized.isNotBlank()) { "Enter a name" }
    require(normalized.length <= maxLength) { "Name must be $maxLength characters or fewer" }
    return normalized
}

fun validateMemberUserId(value: String): String {
    val normalized = value.trim()
    require(normalized.isNotBlank()) { "Enter the member's user ID" }
    require(normalized.length <= 128) { "User ID is too long" }
    return normalized
}


data class OrganizationInvitation(val id: String, val organizationId: String, val organizationType: OrganizationType, val organizationName: String, val role: String)


data class OrganizationSyncConflict(
    val organizationId: String,
    val organizationType: OrganizationType,
    val remoteVersion: Long
)


data class JoinedOrganization(
    val organizationId: String,
    val organizationType: OrganizationType,
    val organizationName: String,
    val role: String,
    val location: String = "",
    val colorHex: String = "#2E7D32",
    val logoUrl: String? = null,
    val players: List<PlayerProfile> = emptyList(),
    val tournamentStatus: String? = null,
    val registrations: List<TournamentTeamRegistration> = emptyList(),
    val memberships: List<OrganizationMembership> = emptyList(),
    val auditEvents: List<OrganizationAuditEvent> = emptyList()
)
