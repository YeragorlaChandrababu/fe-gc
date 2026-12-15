package com.fegc.gullycricket.data.repository

import com.fegc.gullycricket.domain.model.MembershipStatus
import com.fegc.gullycricket.domain.model.OrganizationMembership
import com.fegc.gullycricket.domain.model.OrganizationType
import com.fegc.gullycricket.domain.model.TeamMemberRole
import com.fegc.gullycricket.domain.model.TournamentMemberRole
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirebaseOrganizationRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : OrganizationRepository {

    override fun observeMyTeamMembership(teamId: String): Flow<OrganizationMembership?> =
        observeMembership("teams", teamId, OrganizationType.TEAM)

    override fun observeMyTournamentMembership(
        tournamentId: String
    ): Flow<OrganizationMembership?> =
        observeMembership("tournaments", tournamentId, OrganizationType.TOURNAMENT)

    override suspend fun createCloudTeam(
        name: String,
        location: String,
        colorHex: String
    ): String {
        val uid = requireSignedInUser()
        val id = UUID.randomUUID().toString()
        val team = mapOf(
            "id" to id,
            "ownerId" to uid,
            "name" to name,
            "location" to location,
            "colorHex" to colorHex,
            "logoUrl" to null,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val ownerMembership = mapOf(
            "userId" to uid,
            "role" to TeamMemberRole.OWNER.name,
            "status" to MembershipStatus.ACTIVE.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val teamRef = firestore.collection(TEAMS).document(id)
        val batch = firestore.batch()
        batch.set(teamRef, team)
        batch.set(teamRef.collection(MEMBERS).document(uid), ownerMembership)
        batch.commit().await()
        return id
    }

    override suspend fun inviteTeamMember(
        teamId: String,
        userId: String,
        role: TeamMemberRole
    ) {
        require(role != TeamMemberRole.OWNER) { "Owner role cannot be assigned by invitation" }
        writeInvitation(TEAMS, teamId, userId, role.name)
    }

    override suspend fun acceptTeamInvitation(teamId: String) {
        acceptInvitation(TEAMS, teamId)
    }

    override suspend fun createCloudTournament(name: String, isPublic: Boolean): String {
        val uid = requireSignedInUser()
        val id = UUID.randomUUID().toString()
        val tournament = mapOf(
            "id" to id,
            "ownerId" to uid,
            "name" to name,
            "isPublic" to isPublic,
            "status" to "REGISTRATION",
            "logoUrl" to null,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val ownerMembership = mapOf(
            "userId" to uid,
            "role" to TournamentMemberRole.OWNER.name,
            "status" to MembershipStatus.ACTIVE.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val tournamentRef = firestore.collection(TOURNAMENTS).document(id)
        val batch = firestore.batch()
        batch.set(tournamentRef, tournament)
        batch.set(tournamentRef.collection(MEMBERS).document(uid), ownerMembership)
        batch.commit().await()
        return id
    }

    override suspend fun inviteTournamentMember(
        tournamentId: String,
        userId: String,
        role: TournamentMemberRole
    ) {
        require(role != TournamentMemberRole.OWNER) {
            "Owner role cannot be assigned by invitation"
        }
        writeInvitation(TOURNAMENTS, tournamentId, userId, role.name)
    }

    override suspend fun acceptTournamentInvitation(tournamentId: String) {
        acceptInvitation(TOURNAMENTS, tournamentId)
    }

    private fun observeMembership(
        collection: String,
        organizationId: String,
        type: OrganizationType
    ): Flow<OrganizationMembership?> = callbackFlow {
        require(organizationId.isNotBlank()) { "Organization ID is required" }
        val uid = requireSignedInUser()
        val reference = firestore.collection(collection)
            .document(organizationId)
            .collection(MEMBERS)
            .document(uid)
        val registration = reference.addSnapshotListener { snapshot, error ->
            when {
                error != null -> close(error)
                snapshot == null -> close(
                    IllegalStateException("Firestore returned an empty membership snapshot")
                )
                !snapshot.exists() -> trySend(null)
                else -> {
                    try {
                        val status = MembershipStatus.valueOf(
                            requireNotNull(snapshot.getString("status"))
                        )
                        trySend(
                            OrganizationMembership(
                                organizationId = organizationId,
                                organizationType = type,
                                userId = requireNotNull(snapshot.getString("userId")),
                                role = requireNotNull(snapshot.getString("role")),
                                status = status
                            )
                        )
                    } catch (failure: Exception) {
                        close(failure)
                    }
                }
            }
        }
        awaitClose { registration.remove() }
    }

    private suspend fun writeInvitation(
        collection: String,
        organizationId: String,
        userId: String,
        role: String
    ) {
        requireSignedInUser()
        require(organizationId.isNotBlank()) { "Organization ID is required" }
        require(userId.isNotBlank()) { "Member user ID is required" }
        require(userId != auth.currentUser?.uid) { "You cannot invite yourself" }
        val reference = firestore.collection(collection)
            .document(organizationId)
            .collection(MEMBERS)
            .document(userId)
        val existing = reference.get().await()
        require(!existing.exists() || existing.getString("status") != MembershipStatus.ACTIVE.name) {
            "This user is already an active member"
        }
        val invitation = mapOf(
            "userId" to userId,
            "role" to role,
            "status" to MembershipStatus.INVITED.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        reference.set(invitation, SetOptions.merge()).await()
    }

    private suspend fun acceptInvitation(collection: String, organizationId: String) {
        val uid = requireSignedInUser()
        require(organizationId.isNotBlank()) { "Organization ID is required" }
        val reference = firestore.collection(collection)
            .document(organizationId)
            .collection(MEMBERS)
            .document(uid)
        firestore.runTransaction { transaction ->
            val snapshot = transaction.get(reference)
            require(snapshot.exists()) { "Invitation was not found" }
            require(snapshot.getString("userId") == uid) { "Invitation belongs to another user" }
            require(snapshot.getString("status") == MembershipStatus.INVITED.name) {
                "Invitation is no longer pending"
            }
            transaction.update(
                reference,
                mapOf(
                    "status" to MembershipStatus.ACTIVE.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
    }

    private fun requireSignedInUser(): String =
        requireNotNull(auth.currentUser?.uid?.takeIf(String::isNotBlank)) {
            "Sign in to manage teams and tournaments"
        }

    private companion object {
        const val TEAMS = "teams"
        const val TOURNAMENTS = "tournaments"
        const val MEMBERS = "members"
    }
}
