package com.fegc.gullycricket.data.repository

import com.fegc.gullycricket.domain.model.MembershipStatus
import androidx.room.withTransaction
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.PlayerEntity
import com.fegc.gullycricket.data.local.TeamEntity
import com.fegc.gullycricket.data.local.TournamentEntity
import com.fegc.gullycricket.data.local.TournamentTeamEntity
import com.fegc.gullycricket.data.local.TournamentFixtureEntity
import com.fegc.gullycricket.data.local.OrganizationSyncLinkEntity
import com.fegc.gullycricket.data.sync.MatchSyncScheduler
import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.PlayerProfile
import com.fegc.gullycricket.domain.model.PlayerRole
import com.fegc.gullycricket.domain.model.TeamRegistrationStatus
import com.fegc.gullycricket.domain.model.OrganizationMembership
import com.fegc.gullycricket.domain.model.OrganizationAuditEvent
import com.fegc.gullycricket.domain.model.OrganizationInvitation
import com.fegc.gullycricket.domain.model.JoinedOrganization
import com.fegc.gullycricket.domain.model.OrganizationSyncConflict
import com.fegc.gullycricket.domain.model.OrganizationType
import com.fegc.gullycricket.domain.model.TeamMemberRole
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.model.PersistedTournamentFixture
import com.fegc.gullycricket.domain.model.TournamentFixtureStatus
import com.fegc.gullycricket.domain.model.TournamentTeam
import com.fegc.gullycricket.domain.model.TournamentMemberRole
import com.fegc.gullycricket.domain.model.PublicMatch
import com.fegc.gullycricket.domain.model.TournamentTeamRegistration
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.ListenerRegistration
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.Source

class FirebaseOrganizationRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val database: CricketDatabase,
    private val syncScheduler: MatchSyncScheduler
) : OrganizationRepository {

    override fun observeMyInvitations(): Flow<List<OrganizationInvitation>> = callbackFlow {
        val uid = requireSignedInUser()
        val registration = firestore.collection("userInvitations").document(uid).collection("items")
            .whereEqualTo("status", MembershipStatus.INVITED.name)
            .addSnapshotListener { snapshot, error ->
                when {
                    error != null -> close(error)
                    snapshot == null -> close(IllegalStateException("Empty invitation snapshot"))
                    else -> trySend(snapshot.documents.mapNotNull { document ->
                        try { OrganizationInvitation(
                            id = requireNotNull(document.getString("id")),
                            organizationId = requireNotNull(document.getString("organizationId")),
                            organizationType = OrganizationType.valueOf(requireNotNull(document.getString("organizationType"))),
                            organizationName = requireNotNull(document.getString("organizationName")),
                            role = requireNotNull(document.getString("role"))
                        ) } catch (_: Exception) { null }
                    })
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeMyOrganizations(): Flow<List<JoinedOrganization>> = callbackFlow {
        val uid = requireSignedInUser()
        val joined = linkedMapOf<String, JoinedOrganization>()
        val childListeners = mutableMapOf<String, MutableList<ListenerRegistration>>()

        fun publish() {
            trySend(joined.values.sortedBy { it.organizationName.lowercase() })
        }

        fun update(key: String, transform: (JoinedOrganization) -> JoinedOrganization) {
            val current = joined[key] ?: return
            joined[key] = transform(current)
            publish()
        }

        fun removeOrganization(key: String) {
            childListeners.remove(key)?.forEach { it.remove() }
            joined.remove(key)
            publish()
        }

        fun attachOrganization(document: DocumentSnapshot) {
            val organizationId = document.getString("organizationId") ?: return
            val type = runCatching {
                OrganizationType.valueOf(requireNotNull(document.getString("organizationType")))
            }.getOrNull() ?: return
            val key = type.name + ":" + organizationId
            val role = document.getString("role") ?: return
            if (key in childListeners) {
                update(key) { it.copy(role = role) }
                return
            }

            val collection = if (type == OrganizationType.TEAM) TEAMS else TOURNAMENTS
            val base = JoinedOrganization(
                organizationId = organizationId,
                organizationType = type,
                organizationName = document.getString("organizationName").orEmpty(),
                role = role
            )
            joined[key] = base
            val listeners = mutableListOf<ListenerRegistration>()
            childListeners[key] = listeners
            val profileListeners = mutableMapOf<String, ListenerRegistration>()
            val profileCache = mutableMapOf<String, Pair<String, String?>>()
            val organizationRef = firestore.collection(collection).document(organizationId)
            listeners += organizationRef.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                } else if (snapshot == null || !snapshot.exists()) {
                    removeOrganization(key)
                } else {
                    update(key) { current ->
                        current.copy(
                            organizationName = snapshot.getString("name") ?: current.organizationName,
                            location = snapshot.getString("location").orEmpty(),
                            colorHex = snapshot.getString("colorHex") ?: current.colorHex,
                            logoUrl = snapshot.getString("logoUrl"),
                            tournamentStatus = snapshot.getString("status")
                        )
                    }
                }
            }

            val canManageMembers = if (type == OrganizationType.TEAM) {
                role in setOf(TeamMemberRole.OWNER.name, TeamMemberRole.MANAGER.name)
            } else {
                role in setOf(TournamentMemberRole.OWNER.name, TournamentMemberRole.ORGANIZER.name)
            }
            if (canManageMembers) {
                listeners += organizationRef.collection(AUDIT_LOGS)
                    .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(30).addSnapshotListener { snapshot, error ->
                        if (error != null) close(error)
                        else if (snapshot != null) {
                            val events = snapshot.documents.map { event ->
                                OrganizationAuditEvent(
                                    id = event.id, action = event.getString("action").orEmpty(),
                                    actorId = event.getString("actorId").orEmpty(),
                                    targetUserId = event.getString("targetUserId").orEmpty(),
                                    previousRole = event.getString("previousRole").orEmpty(),
                                    newRole = event.getString("newRole").orEmpty(),
                                    previousStatus = event.getString("previousStatus").orEmpty(),
                                    newStatus = event.getString("newStatus").orEmpty(),
                                    createdAtMillis = event.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                                )
                            }
                            update(key) { it.copy(auditEvents = events) }
                        }
                    }
                listeners += organizationRef.collection(MEMBERS).addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                    } else if (snapshot != null) {
                        val memberships = snapshot.documents.mapNotNull { member ->
                            val memberId = member.getString("userId") ?: member.id
                            val memberRole = member.getString("role") ?: return@mapNotNull null
                            val status = runCatching {
                                MembershipStatus.valueOf(member.getString("status") ?: return@runCatching null)
                            }.getOrNull() ?: return@mapNotNull null
                            OrganizationMembership(
                                organizationId = organizationId,
                                organizationType = type,
                                userId = memberId,
                                role = memberRole,
                                status = status,
                                displayName = profileCache[memberId]?.first.orEmpty(),
                                photoUrl = profileCache[memberId]?.second
                            )
                        }
                        val memberIds = memberships.map { it.userId }.toSet()
                        (profileListeners.keys - memberIds).forEach { removedId ->
                            profileListeners.remove(removedId)?.remove()
                            profileCache.remove(removedId)
                        }
                        memberships.forEach { member ->
                            if (member.userId !in profileListeners) {
                                profileListeners[member.userId] = firestore.collection(PUBLIC_PROFILES)
                                    .document(member.userId).addSnapshotListener { profile, profileError ->
                                        if (profileError != null) {
                                            close(profileError)
                                        } else if (profile != null) {
                                            val displayName = profile.getString("displayName").orEmpty()
                                            val photoUrl = profile.getString("photoUrl")
                                            profileCache[member.userId] = displayName to photoUrl
                                            update(key) { current ->
                                                current.copy(memberships = current.memberships.map { existing ->
                                                    if (existing.userId == member.userId) existing.copy(
                                                        displayName = displayName,
                                                        photoUrl = photoUrl
                                                    ) else existing
                                                })
                                            }
                                        }
                                    }
                            }
                        }
                        val sortedMemberships = memberships.sortedWith(
                            compareBy<OrganizationMembership> { it.role }.thenBy {
                                it.displayName.ifBlank { it.userId }.lowercase()
                            }
                        )
                        update(key) { it.copy(memberships = sortedMemberships) }
                    }
                }
            }

            listeners += object : ListenerRegistration {
                override fun remove() {
                    profileListeners.values.forEach { it.remove() }
                    profileListeners.clear()
                    profileCache.clear()
                }
            }

            if (type == OrganizationType.TEAM) {
                listeners += organizationRef.collection(PLAYERS).addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                    } else if (snapshot != null) {
                        val players = snapshot.documents.mapNotNull { it.toPlayerProfile() }
                        update(key) { it.copy(players = players) }
                    }
                }
            } else {
                listeners += organizationRef.collection(REGISTRATIONS).addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                    } else if (snapshot != null) {
                        val registrations = snapshot.documents.mapNotNull { it.toTeamRegistration() }
                        update(key) { it.copy(registrations = registrations) }
                    }
                }
            }
            publish()
        }

        val inboxListener = firestore.collection("userInvitations").document(uid)
            .collection("items")
            .whereEqualTo("status", MembershipStatus.ACTIVE.name)
            .addSnapshotListener { snapshot, error ->
                when {
                    error != null -> close(error)
                    snapshot == null -> close(IllegalStateException("Empty joined organizations snapshot"))
                    else -> {
                        val activeDocuments = snapshot.documents
                        val desiredKeys = activeDocuments.mapNotNull { item ->
                            val id = item.getString("organizationId") ?: return@mapNotNull null
                            val type = item.getString("organizationType") ?: return@mapNotNull null
                            type + ":" + id
                        }.toSet()
                        (childListeners.keys - desiredKeys).forEach(::removeOrganization)
                        activeDocuments.forEach(::attachOrganization)
                        publish()
                    }
                }
            }

        awaitClose {
            inboxListener.remove()
            childListeners.values.flatten().forEach { it.remove() }
            childListeners.clear()
        }
    }

    override suspend fun updateOrganizationMemberRole(
        type: OrganizationType,
        organizationId: String,
        userId: String,
        role: String
    ) {
        requireSignedInUser()
        val allowedRoles = if (type == OrganizationType.TEAM)
            setOf("MANAGER", "CAPTAIN", "PLAYER")
        else setOf("ORGANIZER", "SCORER", "PLAYER", "SPECTATOR")
        require(role in allowedRoles) { "Invalid member role" }
        val collection = if (type == OrganizationType.TEAM) TEAMS else TOURNAMENTS
        val member = firestore.collection(collection).document(organizationId).collection(MEMBERS).document(userId)
        val inbox = firestore.collection("userInvitations").document(userId).collection("items")
            .document(type.name + "_" + organizationId)
        firestore.runTransaction { transaction ->
            val membership = transaction.get(member)
            val invitation = transaction.get(inbox)
            require(membership.exists()) { "Member was not found" }
            require(membership.getString("role") != "OWNER") { "Owner role cannot be changed" }
            require(membership.getString("status") != MembershipStatus.SUSPENDED.name) { "Reinstate this member before changing their role" }
            val previousRole = membership.getString("role").orEmpty()
            val event = firestore.collection(collection).document(organizationId).collection(AUDIT_LOGS).document()
            transaction.update(member, mapOf("role" to role, "updatedAt" to FieldValue.serverTimestamp()))
            if (invitation.exists()) transaction.update(inbox, mapOf("role" to role, "updatedAt" to FieldValue.serverTimestamp()))
            transaction.set(event, auditPayload("ROLE_CHANGED", requireSignedInUser(), userId, previousRole, role))
        }.await()
    }

    override suspend fun reinstateOrganizationMember(
        type: OrganizationType,
        organizationId: String,
        userId: String
    ) {
        requireSignedInUser()
        val collection = if (type == OrganizationType.TEAM) TEAMS else TOURNAMENTS
        val organizationReference = firestore.collection(collection).document(organizationId)
        val organizationName = organizationReference.get().await().getString("name").orEmpty()
        val member = organizationReference.collection(MEMBERS).document(userId)
        val inbox = firestore.collection("userInvitations").document(userId).collection("items")
            .document(type.name + "_" + organizationId)
        firestore.runTransaction { transaction ->
            val membership = transaction.get(member)
            val invitation = transaction.get(inbox)
            require(membership.exists() && membership.getString("status") == MembershipStatus.SUSPENDED.name) {
                "Only suspended members can be reinstated"
            }
            val previousRole = membership.getString("role").orEmpty()
            val event = organizationReference.collection(AUDIT_LOGS).document()
            transaction.update(member, mapOf(
                "status" to MembershipStatus.ACTIVE.name,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            transaction.set(event, auditPayload(
                "MEMBER_REINSTATED", requireSignedInUser(), userId,
                previousRole, previousRole, MembershipStatus.SUSPENDED.name, MembershipStatus.ACTIVE.name
            ))
            if (invitation.exists()) transaction.update(inbox, mapOf(
                "status" to MembershipStatus.ACTIVE.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )) else transaction.set(inbox, mapOf(
                "id" to type.name + "_" + organizationId,
                "organizationId" to organizationId,
                "organizationType" to type.name,
                "organizationName" to organizationName,
                "role" to (membership.getString("role") ?: "PLAYER"),
                "status" to MembershipStatus.ACTIVE.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    override suspend fun suspendOrganizationMember(
        type: OrganizationType,
        organizationId: String,
        userId: String
    ) {
        updateOrganizationMembership(type, organizationId, userId, MembershipStatus.SUSPENDED, remove = false)
    }

    override suspend fun removeOrganizationMember(
        type: OrganizationType,
        organizationId: String,
        userId: String
    ) {
        updateOrganizationMembership(type, organizationId, userId, null, remove = true)
    }

    private suspend fun updateOrganizationMembership(
        type: OrganizationType,
        organizationId: String,
        userId: String,
        status: MembershipStatus?,
        remove: Boolean
    ) {
        requireSignedInUser()
        require(organizationId.isNotBlank() && userId.isNotBlank()) {
            "Organization and member IDs are required"
        }
        val collection = if (type == OrganizationType.TEAM) TEAMS else TOURNAMENTS
        val member = firestore.collection(collection).document(organizationId)
            .collection(MEMBERS).document(userId)
        val inbox = firestore.collection("userInvitations").document(userId)
            .collection("items").document(type.name + "_" + organizationId)
        firestore.runTransaction { transaction ->
            val membership = transaction.get(member)
            val invitation = transaction.get(inbox)
            require(membership.exists()) { "Organization membership was not found" }
            val previousRole = membership.getString("role").orEmpty()
            val previousStatus = membership.getString("status").orEmpty()
            require(previousRole !=
                if (type == OrganizationType.TEAM) TeamMemberRole.OWNER.name else TournamentMemberRole.OWNER.name
            ) { "The organization owner cannot be removed" }
            val event = firestore.collection(collection).document(organizationId).collection(AUDIT_LOGS).document()
            if (remove) {
                transaction.delete(member)
                if (invitation.exists()) transaction.delete(inbox)
            } else {
                transaction.update(member, mapOf(
                    "status" to requireNotNull(status).name,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                if (invitation.exists()) transaction.update(inbox, mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            transaction.set(event, auditPayload(
                if (remove) "MEMBER_REMOVED" else "MEMBER_SUSPENDED",
                requireSignedInUser(), userId, previousRole, if (remove) "" else previousRole,
                previousStatus, if (remove) "" else status?.name.orEmpty()
            ))
        }.await()
    }

    override suspend fun acceptOrganizationInvitation(invitation: OrganizationInvitation) {
        val collection = if (invitation.organizationType == OrganizationType.TEAM) TEAMS else TOURNAMENTS
        acceptInvitation(collection, invitation.organizationId)
    }

    override fun observeMyTeamMembership(teamId: String): Flow<OrganizationMembership?> =
        observeMembership("teams", teamId, OrganizationType.TEAM)

    override fun observeMyTournamentMembership(
        tournamentId: String
    ): Flow<OrganizationMembership?> =
        observeMembership("tournaments", tournamentId, OrganizationType.TOURNAMENT)

    override fun observeCloudPlayers(teamId: String): Flow<List<PlayerProfile>> = callbackFlow {
        require(teamId.isNotBlank()) { "Team ID is required" }
        val registration = firestore.collection(TEAMS).document(teamId)
            .collection(PLAYERS).addSnapshotListener { snapshot, error ->
                when {
                    error != null -> close(error)
                    snapshot == null -> close(
                        IllegalStateException("Firestore returned an empty player snapshot")
                    )
                    else -> trySend(snapshot.documents.mapNotNull { it.toPlayerProfile() })
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeTournamentRegistrations(
        tournamentId: String
    ): Flow<List<TournamentTeamRegistration>> = callbackFlow {
        require(tournamentId.isNotBlank()) { "Tournament ID is required" }
        val registration = firestore.collection(TOURNAMENTS).document(tournamentId)
            .collection(REGISTRATIONS).addSnapshotListener { snapshot, error ->
                when {
                    error != null -> close(error)
                    snapshot == null -> close(
                        IllegalStateException("Firestore returned an empty registration snapshot")
                    )
                    else -> trySend(snapshot.documents.mapNotNull { it.toTeamRegistration() })
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeTournamentFixtures(tournamentId: String): Flow<List<PersistedTournamentFixture>> = callbackFlow {
        require(tournamentId.isNotBlank()) { "Tournament ID is required" }
        requireSignedInUser()
        val registration = firestore.collection(TOURNAMENTS).document(tournamentId)
            .collection(FIXTURES).addSnapshotListener { snapshot, error ->
                when {
                    error != null -> close(error)
                    snapshot == null -> close(IllegalStateException("Empty tournament fixture snapshot"))
                    else -> trySend(snapshot.documents.mapNotNull { it.toTournamentFixture(tournamentId) })
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeTournamentMatchSummaries(tournamentId: String): Flow<List<PublicMatch>> = callbackFlow {
        require(tournamentId.isNotBlank()) { "Tournament ID is required" }
        requireSignedInUser()
        val registration = firestore.collection(TOURNAMENTS).document(tournamentId)
            .collection(MATCH_SUMMARIES).addSnapshotListener { snapshot, error ->
                when {
                    error != null -> close(error)
                    snapshot == null -> close(IllegalStateException("Empty tournament match summary snapshot"))
                    else -> trySend(snapshot.documents.mapNotNull { document ->
                        runCatching {
                            PublicMatch(
                                id = requireNotNull(document.getString("id")),
                                ownerId = requireNotNull(document.getString("ownerId")),
                                homeTeam = requireNotNull(document.getString("homeTeam")),
                                awayTeam = requireNotNull(document.getString("awayTeam")),
                                venue = document.getString("venue").orEmpty(),
                                inningsScores = (document.get("inningsScores") as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                                status = document.getString("status").orEmpty(),
                                result = document.getString("result"),
                                updatedAt = document.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                            )
                        }.getOrNull()
                    })
                }
            }
        awaitClose { registration.remove() }
    }

    override suspend fun saveTournamentFixtures(
        tournamentId: String,
        fixtures: List<PersistedTournamentFixture>
    ) {
        requireSignedInUser()
        require(tournamentId.isNotBlank() && fixtures.all { it.tournamentId == tournamentId }) {
            "Fixture tournament mismatch"
        }
        require(fixtures.map { it.id }.distinct().size == fixtures.size) { "Duplicate fixture IDs" }
        require(fixtures.all { it.round > 0 && it.matchNumber > 0 && it.homeTeam.id.isNotBlank() &&
            it.awayTeam.id.isNotBlank() && it.homeTeam.id != it.awayTeam.id && it.overs in 1..50 &&
            it.venue.length <= 120 }) { "Fixture details are invalid" }
        val collection = firestore.collection(TOURNAMENTS).document(tournamentId).collection(FIXTURES)
        val existing = collection.get().await().documents.associateBy { it.id }
        existing.values.filter { it.getString("matchId") != null }.forEach { saved ->
            val next = fixtures.firstOrNull { it.id == saved.id }
            require(next != null &&
                next.homeTeam.id == saved.getString("homeTeamId") &&
                next.awayTeam.id == saved.getString("awayTeamId") &&
                next.matchId == saved.getString("matchId")) {
                "A fixture linked to a match cannot be removed or reassigned"
            }
        }
        fixtures.chunked(MAX_FIXTURES_PER_BATCH).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { fixture ->
                batch.set(collection.document(fixture.id), fixture.toCloudMap())
            }
            batch.commit().await()
        }
        existing.keys.filterNot { id -> fixtures.any { it.id == id } }
            .toList().chunked(MAX_FIXTURES_PER_BATCH).forEach { staleIds ->
                val batch = firestore.batch()
                staleIds.forEach { id -> batch.delete(collection.document(id)) }
                batch.commit().await()
            }
        bumpTournamentFixtureVersion(tournamentId)
    }

    override suspend fun updateTournamentFixture(fixture: PersistedTournamentFixture) {
        requireSignedInUser()
        require(fixture.id.isNotBlank() && fixture.tournamentId.isNotBlank()) { "Fixture ID is required" }
        require(fixture.round > 0 && fixture.matchNumber > 0 &&
            fixture.homeTeam.id.isNotBlank() && fixture.awayTeam.id.isNotBlank() &&
            fixture.homeTeam.id != fixture.awayTeam.id &&
            fixture.overs in 1..50 && fixture.venue.length <= 120) {
            "Fixture settings are invalid"
        }
        val tournamentRef = firestore.collection(TOURNAMENTS).document(fixture.tournamentId)
        val fixtureRef = tournamentRef.collection(FIXTURES).document(fixture.id)
        firestore.runTransaction { transaction ->
            val current = transaction.get(fixtureRef)
            val tournament = transaction.get(tournamentRef)
            require(current.exists()) { "Fixture no longer exists" }
            require(tournament.exists()) { "Tournament no longer exists" }
            val currentFixture = requireNotNull(current.toTournamentFixture(fixture.tournamentId)) {
                "Saved fixture data is invalid"
            }
            com.fegc.gullycricket.domain.model.validateSharedTournamentFixtureUpdate(
                currentFixture,
                fixture
            )
            transaction.set(fixtureRef, fixture.toCloudMap())
            transaction.update(tournamentRef, mapOf(
                "syncVersion" to ((tournament.getLong("syncVersion") ?: 0L) + 1L),
                "lastSyncOperationId" to UUID.randomUUID().toString(),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    override suspend fun linkTournamentFixtureMatch(tournamentId: String, fixtureId: String, matchId: String) {
        val ownerId = requireSignedInUser()
        require(tournamentId.isNotBlank() && fixtureId.isNotBlank() && matchId.isNotBlank()) {
            "Tournament, fixture and match IDs are required"
        }
        val tournamentRef = firestore.collection(TOURNAMENTS).document(tournamentId)
        val fixtureRef = tournamentRef.collection(FIXTURES).document(fixtureId)
        val linkRef = firestore.collection(TOURNAMENT_MATCH_LINKS).document(matchId)
        val summaryRef = tournamentRef.collection(MATCH_SUMMARIES).document(matchId)
        firestore.runTransaction { transaction ->
            // Firestore requires every transaction read to happen before its first write.
            val fixture = transaction.get(fixtureRef)
            val tournament = transaction.get(tournamentRef)
            val existingLink = transaction.get(linkRef)
            val existingSummary = transaction.get(summaryRef)

            require(fixture.exists()) { "Fixture no longer exists" }
            require(fixture.getString("tournamentId") == tournamentId) { "Fixture belongs to another tournament" }
            val existingMatchId = fixture.getString("matchId")
            require(existingMatchId == null || existingMatchId == matchId) {
                "This fixture is already linked to another match"
            }
            require(tournament.exists()) { "Tournament no longer exists" }
            require(!existingLink.exists() ||
                (existingLink.getString("tournamentId") == tournamentId &&
                    existingLink.getString("ownerId") == ownerId)) {
                "This match is already linked to another tournament"
            }
            require(!existingSummary.exists() ||
                (existingSummary.getString("tournamentId") == tournamentId &&
                    existingSummary.getString("ownerId") == ownerId)) {
                "A different tournament summary already uses this match ID"
            }

            val fixtureNeedsUpdate = existingMatchId == null || fixture.getString("status") != "LIVE"
            val linkNeedsCreate = !existingLink.exists()
            val summaryNeedsCreate = !existingSummary.exists()
            if (!fixtureNeedsUpdate && !linkNeedsCreate && !summaryNeedsCreate) {
                // Retrying after a successful link must never replace a live score summary.
                return@runTransaction
            }

            if (fixtureNeedsUpdate) {
                transaction.update(fixtureRef, mapOf("matchId" to matchId, "status" to "LIVE"))
            }
            if (linkNeedsCreate) {
                transaction.set(linkRef, mapOf(
                    "matchId" to matchId, "tournamentId" to tournamentId,
                    "ownerId" to ownerId, "createdAt" to FieldValue.serverTimestamp()
                ))
            }
            if (summaryNeedsCreate) {
                transaction.set(summaryRef, mapOf(
                    "id" to matchId, "tournamentId" to tournamentId, "ownerId" to ownerId,
                    "homeTeam" to fixture.getString("homeTeamName").orEmpty(),
                    "awayTeam" to fixture.getString("awayTeamName").orEmpty(),
                    "venue" to fixture.getString("venue").orEmpty(),
                    "inningsScores" to emptyList<String>(), "status" to "LIVE",
                    "result" to null, "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            transaction.update(tournamentRef, mapOf(
                "syncVersion" to ((tournament.getLong("syncVersion") ?: 0L) + 1L),
                "lastSyncOperationId" to UUID.randomUUID().toString(),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    private suspend fun bumpTournamentFixtureVersion(tournamentId: String) {
        val reference = firestore.collection(TOURNAMENTS).document(tournamentId)
        firestore.runTransaction { transaction ->
            val snapshot = transaction.get(reference)
            require(snapshot.exists()) { "Tournament no longer exists in the cloud" }
            val nextVersion = (snapshot.getLong("syncVersion") ?: 0L) + 1L
            transaction.update(reference, mapOf(
                "syncVersion" to nextVersion,
                "lastSyncOperationId" to UUID.randomUUID().toString(),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    private fun PersistedTournamentFixture.toCloudMap(): Map<String, Any?> = mapOf(
        "id" to id, "tournamentId" to tournamentId, "round" to round, "matchNumber" to matchNumber,
        "homeTeamId" to homeTeam.id, "homeTeamName" to homeTeam.name,
        "awayTeamId" to awayTeam.id, "awayTeamName" to awayTeam.name,
        "status" to status.name, "scheduledAtMillis" to scheduledAtMillis,
        "venue" to venue.trim(), "overs" to overs, "matchId" to matchId
    )

    private fun DocumentSnapshot.toTournamentFixture(tournamentId: String): PersistedTournamentFixture? = try {
        val homeId = requireNotNull(getString("homeTeamId"))
        val awayId = requireNotNull(getString("awayTeamId"))
        PersistedTournamentFixture(
            id = requireNotNull(getString("id")), tournamentId = tournamentId,
            round = requireNotNull(getLong("round")).toInt(),
            matchNumber = requireNotNull(getLong("matchNumber")).toInt(),
            homeTeam = TournamentTeam(homeId, requireNotNull(getString("homeTeamName"))),
            awayTeam = TournamentTeam(awayId, requireNotNull(getString("awayTeamName"))),
            status = runCatching { TournamentFixtureStatus.valueOf(getString("status").orEmpty()) }
                .getOrDefault(TournamentFixtureStatus.SCHEDULED),
            scheduledAtMillis = getLong("scheduledAtMillis"), venue = getString("venue").orEmpty(),
            overs = getLong("overs")?.toInt() ?: 5, matchId = getString("matchId")
        )
    } catch (_: Exception) {
        null
    }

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
            "updatedAt" to FieldValue.serverTimestamp(),
            "syncVersion" to 0L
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

    override suspend fun publishLocalTeam(team: TeamProfile) {
        val uid = requireSignedInUser()
        database.organizationSyncDao().queueInitialBackup(team.id, "TEAM", uid, System.currentTimeMillis(), UUID.randomUUID().toString())
        syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    private suspend fun createTeamBackup(team: TeamProfile, uid: String) {
        require(auth.currentUser?.uid == uid) { "Account changed before backup" }
        require(team.id.isNotBlank()) { "Local team ID is missing" }
        require(team.name.isNotBlank() && team.name.trim().length <= 40) {
            "Team name must contain 1 to 40 characters"
        }
        require(team.location.trim().length <= 80) { "Team location is too long" }
        require(Regex("^#[0-9A-Fa-f]{6}$").matches(team.colorHex)) {
            "Team color is invalid"
        }
        require(team.players.size <= 450) { "A team can publish at most 450 players at once" }
        require(team.players.map { it.id }.distinct().size == team.players.size) {
            "The team contains duplicate player IDs"
        }
        val teamReference = firestore.collection(TEAMS).document(team.id)
        val batch = firestore.batch()
        batch.set(teamReference, mapOf(
            "id" to team.id, "ownerId" to uid, "name" to team.name.trim(),
            "location" to team.location.trim(), "colorHex" to team.colorHex.uppercase(),
            "captainId" to team.captainId, "viceCaptainId" to team.viceCaptainId,
            "logoUrl" to null, "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(), "syncVersion" to 0L
        ))
        batch.set(teamReference.collection(MEMBERS).document(uid), mapOf(
            "userId" to uid, "role" to TeamMemberRole.OWNER.name,
            "status" to MembershipStatus.ACTIVE.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ))
        team.players.forEach { player ->
            require(player.id.isNotBlank() && player.name.isNotBlank()) {
                "Every player needs an ID and a name"
            }
            require(player.name.trim().length <= 40 && player.nickname.trim().length <= 40) {
                "Player names and nicknames must be 40 characters or fewer"
            }
            require(player.battingStyle.trim().length <= 40 && player.bowlingStyle.trim().length <= 40) {
                "Batting and bowling styles must be 40 characters or fewer"
            }
            require(player.jerseyNumber == null || player.jerseyNumber in 0..999) {
                "Jersey numbers must be between 0 and 999"
            }
            batch.set(teamReference.collection(PLAYERS).document(player.id), mapOf(
                "id" to player.id, "teamId" to team.id, "name" to player.name.trim(),
                "nickname" to player.nickname.trim(), "jerseyNumber" to player.jerseyNumber,
                "battingStyle" to player.battingStyle.trim(),
                "bowlingStyle" to player.bowlingStyle.trim(), "role" to player.role.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }
        batch.commit().await()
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

    override suspend fun addCloudPlayer(player: NewPlayer): String {
        val uid = requireSignedInUser()
        require(player.teamId.isNotBlank()) { "Team ID is required" }
        val id = UUID.randomUUID().toString()
        val teamReference = firestore.collection(TEAMS).document(player.teamId)
        val playerReference = teamReference.collection(PLAYERS).document(id)
        val operationToken = UUID.randomUUID().toString()
        firestore.runTransaction { transaction ->
            val team = transaction.get(teamReference)
            require(team.exists()) { "Team was not found" }
            val version = team.getLong("syncVersion") ?: 0L
            transaction.update(teamReference, mapOf(
                "syncVersion" to version + 1L,
                "lastSyncOperationId" to operationToken,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            transaction.set(playerReference, mapOf(
                "id" to id,
                "teamId" to player.teamId,
                "name" to player.name.trim(),
                "nickname" to player.nickname.trim(),
                "jerseyNumber" to player.jerseyNumber,
                "battingStyle" to player.battingStyle.trim(),
                "bowlingStyle" to player.bowlingStyle.trim(),
                "role" to player.role.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }.await()
        return id
    }

    override suspend fun removeCloudPlayer(teamId: String, playerId: String) {
        requireSignedInUser()
        require(teamId.isNotBlank() && playerId.isNotBlank()) { "Team and player IDs are required" }
        val teamReference = firestore.collection(TEAMS).document(teamId)
        val playerReference = teamReference.collection(PLAYERS).document(playerId)
        val operationToken = UUID.randomUUID().toString()
        firestore.runTransaction { transaction ->
            val team = transaction.get(teamReference)
            val player = transaction.get(playerReference)
            require(team.exists()) { "Team was not found" }
            require(player.exists()) { "Player was not found" }
            val version = team.getLong("syncVersion") ?: 0L
            transaction.update(teamReference, mapOf(
                "syncVersion" to version + 1L,
                "lastSyncOperationId" to operationToken,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            transaction.delete(playerReference)
        }.await()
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
            "updatedAt" to FieldValue.serverTimestamp(),
            "syncVersion" to 0L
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

    override suspend fun publishLocalTournament(tournament: TournamentProfile) {
        val uid = requireSignedInUser()
        database.withTransaction {
            val syncDao = database.organizationSyncDao()
            tournament.teams.forEach { team ->
                syncDao.queueInitialBackup(team.id, "TEAM", uid, System.currentTimeMillis(), UUID.randomUUID().toString())
            }
            syncDao.queueInitialBackup(tournament.id, "TOURNAMENT", uid, System.currentTimeMillis(), UUID.randomUUID().toString())
        }
        syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    private suspend fun createTournamentBackup(tournament: TournamentProfile, uid: String, alreadyExists: Boolean) {
        require(auth.currentUser?.uid == uid) { "Account changed before backup" }
        require(tournament.id.isNotBlank()) { "Local tournament ID is missing" }
        require(tournament.name.isNotBlank() && tournament.name.trim().length <= 60) {
            "Tournament name must contain 1 to 60 characters"
        }
        val teams = tournament.teams.distinctBy { it.id }
        require(teams.size >= 2 && teams.size == tournament.teams.size) {
            "A tournament needs at least two different teams"
        }
        // Registrations are written in bounded batches after the owner record.
        // Large private leagues must not exceed Firestore rule-access limits.
        val tournamentReference = firestore.collection(TOURNAMENTS).document(tournament.id)
        val teamSnapshots = teams.map { team ->
            val snapshot = firestore.collection(TEAMS).document(team.id).get(Source.SERVER).await()
            require(snapshot.exists()) { "Publish team ${team.name} before publishing this tournament" }
            require(snapshot.getString("ownerId") == uid) {
                "You must own every cloud team in this tournament"
            }
            team to requireNotNull(snapshot.getString("name")) { "Cloud team name is missing" }
        }
        if (!alreadyExists) {
            val batch = firestore.batch()
            batch.set(tournamentReference, mapOf(
                "id" to tournament.id, "ownerId" to uid, "name" to tournament.name.trim(),
                "isPublic" to false, "status" to "REGISTRATION", "logoUrl" to null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(), "syncVersion" to 0L,
                "lastSyncOperationId" to "initializing:" + tournament.id
            ))
            batch.set(tournamentReference.collection(MEMBERS).document(uid), mapOf(
                "userId" to uid, "role" to TournamentMemberRole.OWNER.name,
                "status" to MembershipStatus.ACTIVE.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            batch.commit().await()
        }
        // Resume a partially uploaded initial league without overwriting any
        // registration that was already submitted or reviewed on another device.
        val registrations = tournamentReference.collection(REGISTRATIONS)
        val existingIds = registrations.get(Source.SERVER).await().documents.map { it.id }.toSet()
        teamSnapshots.filterNot { (team, _) -> team.id in existingIds }.chunked(3).forEach { chunk ->
            require(auth.currentUser?.uid == uid) { "Account changed before league registration" }
            val batch = firestore.batch()
            chunk.forEach { (team, cloudName) ->
                batch.set(registrations.document(team.id), mapOf(
                    "teamId" to team.id, "teamName" to cloudName, "submittedBy" to uid,
                    "status" to TeamRegistrationStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            batch.commit().await()
        }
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

    override suspend fun applyTeamToTournament(tournamentId: String, teamId: String) {
        val uid = requireSignedInUser()
        require(tournamentId.isNotBlank() && teamId.isNotBlank()) {
            "Tournament and team IDs are required"
        }
        val teamSnapshot = firestore.collection(TEAMS).document(teamId).get().await()
        require(teamSnapshot.exists()) { "Team was not found" }
        val teamName = requireNotNull(teamSnapshot.getString("name"))
        val registration = mapOf(
            "teamId" to teamId,
            "teamName" to teamName,
            "submittedBy" to uid,
            "status" to TeamRegistrationStatus.PENDING.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val reference = firestore.collection(TOURNAMENTS).document(tournamentId)
            .collection(REGISTRATIONS).document(teamId)
        firestore.runTransaction { transaction ->
            val existing = transaction.get(reference)
            require(
                !existing.exists() ||
                    existing.getString("status") == TeamRegistrationStatus.REJECTED.name
            ) {
                "This team already has a pending or approved registration"
            }
            transaction.set(reference, registration)
        }.await()
    }

    override suspend fun reviewTeamRegistration(
        tournamentId: String,
        teamId: String,
        approved: Boolean,
        rejectionReason: String
    ) {
        requireSignedInUser()
        require(tournamentId.isNotBlank() && teamId.isNotBlank()) {
            "Tournament and team IDs are required"
        }
        val tournamentReference = firestore.collection(TOURNAMENTS).document(tournamentId)
        val reference = tournamentReference.collection(REGISTRATIONS).document(teamId)
        val event = tournamentReference.collection(AUDIT_LOGS).document()
        val actorId = requireSignedInUser()
        val normalizedReason = rejectionReason.trim()
        require(approved || normalizedReason.isNotBlank()) { "Provide a reason when rejecting a registration" }
        require(normalizedReason.length <= 240) { "Rejection reason is too long" }
        firestore.runTransaction { transaction ->
            val snapshot = transaction.get(reference)
            require(snapshot.exists()) { "Team registration was not found" }
            val previousStatus = snapshot.getString("status")
            require(previousStatus == TeamRegistrationStatus.PENDING.name) {
                "Only pending registrations can be reviewed"
            }
            val nextStatus = if (approved) TeamRegistrationStatus.APPROVED.name
                else TeamRegistrationStatus.REJECTED.name
            transaction.update(
                reference,
                mapOf(
                    "status" to nextStatus,
                    "rejectionReason" to if (approved) "" else normalizedReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            transaction.set(event, auditPayload(
                action = if (approved) "REGISTRATION_APPROVED" else "REGISTRATION_REJECTED",
                actorId = actorId,
                targetUserId = snapshot.getString("submittedBy").orEmpty(),
                previousStatus = previousStatus.orEmpty(),
                newStatus = nextStatus
            ))
        }.await()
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

    private suspend fun writeInvitation(collection: String, organizationId: String, userId: String, role: String) {
        val inviter = requireSignedInUser()
        require(organizationId.isNotBlank()) { "Organization ID is required" }
        require(userId.isNotBlank()) { "Member user ID is required" }
        require(userId != inviter) { "You cannot invite yourself" }
        val type = if (collection == TEAMS) OrganizationType.TEAM else OrganizationType.TOURNAMENT
        val parent = firestore.collection(collection).document(organizationId)
        val member = parent.collection(MEMBERS).document(userId)
        val inbox = firestore.collection("userInvitations").document(userId).collection("items").document(type.name + "_" + organizationId)
        firestore.runTransaction { tx ->
            val org = tx.get(parent)
            val existing = tx.get(member)
            val existingInbox = tx.get(inbox)
            require(org.exists()) { "Organization was not found" }
            require(!existing.exists() || existing.getString("status") != MembershipStatus.ACTIVE.name) { "This user is already an active member" }
            val now = FieldValue.serverTimestamp()
            val membership = mapOf("userId" to userId, "role" to role, "status" to MembershipStatus.INVITED.name, "updatedAt" to now)
            if (existing.exists()) tx.update(member, membership) else tx.set(member, membership + ("createdAt" to now))
            val item = mapOf("id" to type.name + "_" + organizationId, "organizationId" to organizationId,
                "organizationType" to type.name, "organizationName" to requireNotNull(org.getString("name")),
                "role" to role, "status" to MembershipStatus.INVITED.name, "updatedAt" to now)
            tx.set(inbox, item + ("createdAt" to if (existingInbox.exists()) existingInbox.get("createdAt") else now))
        }.await()
    }

    private suspend fun acceptInvitation(collection: String, organizationId: String) {
        val uid = requireSignedInUser()
        require(organizationId.isNotBlank()) { "Organization ID is required" }
        val type = if (collection == TEAMS) OrganizationType.TEAM else OrganizationType.TOURNAMENT
        val member = firestore.collection(collection).document(organizationId).collection(MEMBERS).document(uid)
        val inbox = firestore.collection("userInvitations").document(uid).collection("items").document(type.name + "_" + organizationId)
        firestore.runTransaction { tx ->
            val membership = tx.get(member)
            val item = tx.get(inbox)
            require(membership.exists()) { "Invitation was not found" }
            require(membership.getString("userId") == uid) { "Invitation belongs to another user" }
            require(membership.getString("status") == MembershipStatus.INVITED.name) { "Invitation is no longer pending" }
            val update = mapOf("status" to MembershipStatus.ACTIVE.name, "updatedAt" to FieldValue.serverTimestamp())
            tx.update(member, update)
            if (item.exists()) tx.update(inbox, update)
        }.await()
    }


    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeLinkedOrganizationIds(organizationType: String): Flow<Set<String>> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth -> trySend(firebaseAuth.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.flatMapLatest { accountId ->
        if (accountId.isNullOrBlank()) flowOf(emptySet())
        else database.organizationSyncDao().observeLinkedIds(accountId, organizationType).map { it.toSet() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeOrganizationSyncConflicts(): Flow<List<OrganizationSyncConflict>> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth -> trySend(firebaseAuth.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.flatMapLatest { accountId ->
        if (accountId.isNullOrBlank()) flowOf(emptyList())
        else database.organizationSyncDao().observeConflicts(accountId).map { links ->
            links.mapNotNull { link ->
                val type = runCatching { OrganizationType.valueOf(link.organizationType) }.getOrNull()
                    ?: return@mapNotNull null
                OrganizationSyncConflict(
                    organizationId = link.localId,
                    organizationType = type,
                    remoteVersion = link.conflictRemoteVersion ?: link.remoteVersion
                )
            }
        }
    }

    private suspend fun restoreOwnedTeams(accountId: String) {
        val teamDao = database.teamDao()
        val syncDao = database.organizationSyncDao()
        val pendingIds = syncDao.getPending(accountId).map { it.id }.toSet()
        val remoteTeams = firestore.collection(TEAMS).whereEqualTo("ownerId", accountId).get(Source.SERVER).await().documents
        remoteTeams.forEach { document ->
            val teamId = document.id
            val link = syncDao.getLink(teamId, "TEAM")
            if (link != null && (link.ownerUid != accountId || link.syncConflict)) return@forEach
            val local = teamDao.getTeam(teamId)
            if (local != null && (link?.ownerUid != accountId || ("TEAM:" + teamId) in pendingIds)) return@forEach
            val name = document.getString("name")?.takeIf { it.isNotBlank() } ?: return@forEach
            val nameConflict = teamDao.findTeamByName(name)
            if (nameConflict != null && nameConflict.id != teamId) return@forEach
            val now = System.currentTimeMillis()
            val playerDocuments = firestore.collection(TEAMS).document(teamId).collection(PLAYERS).get(Source.SERVER).await().documents
            val players = playerDocuments.mapNotNull { player ->
                val playerName = player.getString("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val role = try { PlayerRole.valueOf(requireNotNull(player.getString("role"))) } catch (_: Exception) { return@mapNotNull null }
                PlayerEntity(id = player.id, teamId = teamId, name = playerName,
                    nickname = player.getString("nickname").orEmpty(), jerseyNumber = player.getLong("jerseyNumber")?.toInt(),
                    battingStyle = player.getString("battingStyle").orEmpty(),
                    bowlingStyle = player.getString("bowlingStyle").orEmpty(), role = role.name)
            }
            // Never replace a complete roster with a partially decoded snapshot.
            if (players.size != playerDocuments.size) return@forEach
            val remoteVersion = document.getLong("syncVersion") ?: 0L
            val confirmedVersion = document.reference.get(Source.SERVER).await().getLong("syncVersion") ?: 0L
            if (confirmedVersion != remoteVersion) return@forEach
            val entity = TeamEntity(id = teamId, name = name, location = document.getString("location").orEmpty(),
                colorHex = document.getString("colorHex") ?: "#2E7D32", captainId = document.getString("captainId"),
                viceCaptainId = document.getString("viceCaptainId"),
                createdAt = document.getTimestamp("createdAt")?.toDate()?.time ?: now)
            database.withTransaction {
                if (auth.currentUser?.uid != accountId) return@withTransaction
                val currentLink = syncDao.getLink(teamId, "TEAM")
                if (currentLink != null && (currentLink.ownerUid != accountId || currentLink.syncConflict || currentLink.remoteVersion > remoteVersion)) return@withTransaction
                if (syncDao.getPending(accountId).any { it.id == "TEAM:" + teamId }) return@withTransaction
                val current = teamDao.getTeam(teamId)
                if (current != null && currentLink?.ownerUid != accountId) return@withTransaction
                val conflict = teamDao.findTeamByName(name)
                if (conflict != null && conflict.id != teamId) return@withTransaction
                if (current == null) teamDao.insertTeam(entity) else teamDao.updateTeam(entity)
                teamDao.deletePlayersForTeam(teamId)
                if (players.isNotEmpty()) teamDao.insertPlayers(players)
                syncDao.upsertLink(currentLink?.copy(lastSyncedAt = now, remoteVersion = remoteVersion, syncConflict = false, conflictRemoteVersion = null) ?: OrganizationSyncLinkEntity(
                    localId = teamId, organizationType = "TEAM", remoteId = teamId, ownerUid = accountId,
                    lastSyncedRevision = 0, linkedAt = now, lastSyncedAt = now, remoteVersion = remoteVersion))
            }
        }
    }

    private suspend fun restoreOwnedTournaments(accountId: String) {
        val tournamentDao = database.tournamentDao()
        val teamDao = database.teamDao()
        val syncDao = database.organizationSyncDao()
        val pendingIds = syncDao.getPending(accountId).map { it.id }.toSet()
        val remoteTournaments = firestore.collection(TOURNAMENTS).whereEqualTo("ownerId", accountId)
            .get(Source.SERVER).await().documents
        remoteTournaments.forEach { document ->
            val tournamentId = document.id
            // An initial backup can span multiple registration batches. Wait
            // for the final atomic fixture/version commit before restoring it.
            if ((document.getLong("syncVersion") ?: 0L) == 0L &&
                document.getString("lastSyncOperationId")?.startsWith("initializing:") == true) return@forEach
            val link = syncDao.getLink(tournamentId, "TOURNAMENT")
            if (link != null && (link.ownerUid != accountId || link.syncConflict)) return@forEach
            val local = tournamentDao.getTournamentWithTeams(tournamentId)
            if (local != null && (link?.ownerUid != accountId || ("TOURNAMENT:" + tournamentId) in pendingIds)) return@forEach
            val name = document.getString("name")?.takeIf { it.isNotBlank() } ?: return@forEach
            val nameConflict = tournamentDao.findTournamentByName(name)
            if (nameConflict != null && nameConflict.id != tournamentId) return@forEach
            val registrations = firestore.collection(TOURNAMENTS).document(tournamentId).collection(REGISTRATIONS).get(Source.SERVER).await().documents
            val ids = registrations.filter { it.getString("status") == "PENDING" || it.getString("status") == "APPROVED" }
                .mapNotNull { it.getString("teamId") }.distinct()
            if (ids.isEmpty()) return@forEach
            val available = database.tournamentDao().getTeams(ids).map { it.id }.toSet()
            val localTeamIds = ids.filter { it in available }
            if (localTeamIds.size < 2 || localTeamIds.size != ids.size) return@forEach
            if (localTeamIds.any { syncDao.getLink(it, "TEAM")?.ownerUid != accountId }) return@forEach
            val now = System.currentTimeMillis()
            val remoteVersion = document.getLong("syncVersion") ?: 0L
            val entity = TournamentEntity(id = tournamentId, name = name,
                createdAt = document.getTimestamp("createdAt")?.toDate()?.time ?: now)
                val remoteFixtures = firestore.collection(TOURNAMENTS).document(tournamentId)
                    .collection(FIXTURES).get(Source.SERVER).await().documents
                val validTeamIds = localTeamIds.toSet()
                val restored = remoteFixtures.mapNotNull { fixture ->
                    val homeId = fixture.getString("homeTeamId") ?: return@mapNotNull null
                    val awayId = fixture.getString("awayTeamId") ?: return@mapNotNull null
                    val homePlaceholder = homeId.startsWith("winner-of:")
                    val awayPlaceholder = awayId.startsWith("winner-of:")
                    if ((!homePlaceholder && homeId !in validTeamIds) ||
                        (!awayPlaceholder && awayId !in validTeamIds) ||
                        homeId == awayId) return@mapNotNull null
                    val round = fixture.getLong("round")?.toInt()?.takeIf { it > 0 } ?: return@mapNotNull null
                    val matchNumber = fixture.getLong("matchNumber")?.toInt()?.takeIf { it > 0 } ?: return@mapNotNull null
                    TournamentFixtureEntity(
                        id = fixture.id, tournamentId = tournamentId, round = round, matchNumber = matchNumber,
                        homeTeamId = homeId, homeTeamName = fixture.getString("homeTeamName").orEmpty(),
                        awayTeamId = awayId, awayTeamName = fixture.getString("awayTeamName").orEmpty(),
                        status = fixture.getString("status") ?: "SCHEDULED",
                        scheduledAtMillis = fixture.getLong("scheduledAtMillis"),
                        venue = fixture.getString("venue").orEmpty(),
                        overs = fixture.getLong("overs")?.toInt()?.takeIf { it in 1..50 } ?: 5,
                        matchId = fixture.getString("matchId")
                    )
                }
            if (restored.size != remoteFixtures.size) return@forEach
            val confirmedVersion = document.reference.get(Source.SERVER).await().getLong("syncVersion") ?: 0L
            if (confirmedVersion != remoteVersion) return@forEach
            database.withTransaction {
                if (auth.currentUser?.uid != accountId) return@withTransaction
                val currentLink = syncDao.getLink(tournamentId, "TOURNAMENT")
                if (currentLink != null && (currentLink.ownerUid != accountId || currentLink.syncConflict || currentLink.remoteVersion > remoteVersion)) return@withTransaction
                if (syncDao.getPending(accountId).any { it.id == "TOURNAMENT:" + tournamentId }) return@withTransaction
                val current = tournamentDao.getTournamentWithTeams(tournamentId)
                if (current != null && currentLink?.ownerUid != accountId) return@withTransaction
                val conflict = tournamentDao.findTournamentByName(name)
                if (conflict != null && conflict.id != tournamentId) return@withTransaction
                if (current == null) tournamentDao.insertTournament(entity) else tournamentDao.updateTournament(entity)
                tournamentDao.deleteTournamentTeams(tournamentId)
                tournamentDao.insertTournamentTeams(localTeamIds.map { TournamentTeamEntity(tournamentId, it) })
                syncDao.upsertLink(currentLink?.copy(lastSyncedAt = now, remoteVersion = remoteVersion, syncConflict = false, conflictRemoteVersion = null) ?: OrganizationSyncLinkEntity(
                    localId = tournamentId, organizationType = "TOURNAMENT", remoteId = tournamentId,
                    ownerUid = accountId, lastSyncedRevision = 0, linkedAt = now, lastSyncedAt = now, remoteVersion = remoteVersion))
                tournamentDao.deleteFixtures(tournamentId)
                if (restored.isNotEmpty()) tournamentDao.upsertFixtures(restored)
            }
        }
    }

    private suspend fun linkLocalOrganization(localId: String, type: String, ownerUid: String) {
        val now = System.currentTimeMillis()
        database.organizationSyncDao().linkAndMarkPending(
            OrganizationSyncLinkEntity(
                localId = localId, organizationType = type, remoteId = localId,
                ownerUid = ownerUid, lastSyncedRevision = 0, linkedAt = now,
                lastSyncedAt = null
            ),
            operationToken = UUID.randomUUID().toString()
        )
        syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    override suspend fun syncLinkedOrganizations(accountId: String) = organizationSyncMutex.withLock {
        require(auth.currentUser?.uid == accountId) { "Account changed before organization sync" }
        var firstFailure: Exception? = null
        suspend fun attempt(operation: suspend () -> Unit) {
            try { operation() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (firstFailure == null) firstFailure = failure
                android.util.Log.w("OrganizationSync", "One organization sync operation failed", failure)
            }
        }
        attempt { restoreOwnedTeams(accountId) }
        attempt { restoreOwnedTournaments(accountId) }
        val syncDao = database.organizationSyncDao()
        // Leagues depend on their teams already existing in Firestore.
        syncDao.getPending(accountId).sortedBy { if (it.organizationType == "TEAM") 0 else 1 }.forEach { change ->
            require(auth.currentUser?.uid == accountId) { "Account changed before organization sync" }
            attempt {
                ensureOrganizationBackupExists(accountId, change.localId, change.organizationType)
                val uploaded = when (change.organizationType) {
                    "TEAM" -> syncTeamSnapshot(accountId, change)
                    "TOURNAMENT" -> syncTournamentSnapshot(accountId, change)
                    else -> error("Unsupported organization type: " + change.organizationType)
                }
                if (uploaded) syncDao.acknowledge(change, System.currentTimeMillis())
            }
        }
        firstFailure?.let { throw IllegalStateException("Some organizations could not sync", it) }
        Unit
    }

    private suspend fun ensureOrganizationBackupExists(accountId: String, localId: String, type: String) {
        val link = requireNotNull(database.organizationSyncDao().getLink(localId, type))
        require(link.ownerUid == accountId)
        if (link.lastSyncedAt != null || link.remoteVersion != 0L) return
        val collection = if (type == "TEAM") TEAMS else TOURNAMENTS
        // An owner-scoped query permits a missing document without reading other accounts' records.
        val remote = firestore.collection(collection).whereEqualTo("ownerId", accountId)
            .whereEqualTo(FieldPath.documentId(), link.remoteId).get().await()
        if (!remote.isEmpty && type != "TOURNAMENT") return
        require(auth.currentUser?.uid == accountId)
        when (type) {
            "TEAM" -> {
                val local = requireNotNull(database.teamDao().getTeamWithPlayers(localId))
                createTeamBackup(TeamProfile(
                    local.team.id, local.team.name, local.team.location, local.team.colorHex,
                    local.team.captainId, local.team.viceCaptainId,
                    local.players.map { PlayerProfile(it.id, it.name, it.nickname, it.jerseyNumber,
                        it.battingStyle, it.bowlingStyle, PlayerRole.valueOf(it.role)) }
                ), accountId)
            }
            "TOURNAMENT" -> {
                val local = requireNotNull(database.tournamentDao().getTournamentWithTeams(localId))
                createTournamentBackup(TournamentProfile(local.tournament.id, local.tournament.name,
                    local.teams.map { TournamentTeam(it.id, it.name) }), accountId, alreadyExists = !remote.isEmpty)
            }
            else -> error("Unsupported organization type")
        }
    }

    override suspend fun resolveOrganizationConflictKeepLocal(conflict: OrganizationSyncConflict) {
        val accountId = requireSignedInUser()
        val type = conflict.organizationType.name
        val syncDao = database.organizationSyncDao()
        val link = requireNotNull(syncDao.getLink(conflict.organizationId, type)) {
            "Cloud organization link was not found"
        }
        require(link.ownerUid == accountId) { "Only the owning account can resolve this conflict" }
        require(link.syncConflict && link.conflictRemoteVersion == conflict.remoteVersion) {
            "This conflict is no longer current. Refresh synchronization status."
        }
        check(syncDao.updateRemoteVersion(
            conflict.organizationId, type, accountId, conflict.remoteVersion
        ) == 1) { "Could not update the cloud version checkpoint" }
        syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    override suspend fun resolveOrganizationConflictUseCloud(conflict: OrganizationSyncConflict) {
        val accountId = requireSignedInUser()
        val type = conflict.organizationType.name
        val syncDao = database.organizationSyncDao()
        val link = requireNotNull(syncDao.getLink(conflict.organizationId, type)) {
            "Cloud organization link was not found"
        }
        require(link.ownerUid == accountId) { "Only the owning account can resolve this conflict" }
        check(syncDao.discardConflictAndPending(
            conflict.organizationId, type, accountId, conflict.remoteVersion
        )) { "This conflict is no longer current. Refresh synchronization status." }
        syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    private data class VersionClaim(val version: Long, val conflictRemoteVersion: Long? = null)

    private suspend fun claimRemoteVersion(
        reference: DocumentReference,
        accountId: String,
        change: com.fegc.gullycricket.data.local.OrganizationSyncOutboxEntity,
        link: OrganizationSyncLinkEntity,
        fields: Map<String, Any?>
    ): Long? {
        val claim = firestore.runTransaction { transaction ->
            val remote = transaction.get(reference)
            require(remote.exists() && remote.getString("ownerId") == accountId) {
                "Cloud organization is missing or belongs to another account"
            }
            val remoteVersion = remote.getLong("syncVersion") ?: 0L
            if (remote.getString("lastSyncOperationId") == change.operationToken) {
                VersionClaim(remoteVersion)
            } else if (remoteVersion != link.remoteVersion) {
                VersionClaim(remoteVersion, remoteVersion)
            } else {
                val nextVersion = remoteVersion + 1L
                transaction.update(reference, fields + mapOf(
                    "syncVersion" to nextVersion,
                    "lastSyncOperationId" to change.operationToken,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                VersionClaim(nextVersion)
            }
        }.await()
        val syncDao = database.organizationSyncDao()
        if (claim.conflictRemoteVersion != null) {
            syncDao.markConflict(change.localId, change.organizationType, accountId, claim.conflictRemoteVersion)
            return null
        }
        check(syncDao.updateRemoteVersion(change.localId, change.organizationType, accountId, claim.version) == 1) {
            "Cloud organization link changed during synchronization"
        }
        return claim.version
    }

    private suspend fun syncTeamSnapshot(
        accountId: String,
        change: com.fegc.gullycricket.data.local.OrganizationSyncOutboxEntity
    ): Boolean {
        val teamId = change.localId
        val local = requireNotNull(database.teamDao().getTeamWithPlayers(teamId)) {
            "Linked local team no longer exists"
        }
        val syncDao = database.organizationSyncDao()
        val link = requireNotNull(syncDao.getLink(teamId, "TEAM")) { "Cloud team link was not found" }
        require(link.ownerUid == accountId) { "Cloud team belongs to another account" }
        val reference = firestore.collection(TEAMS).document(link.remoteId)
        val claimedVersion = claimRemoteVersion(reference, accountId, change, link, mapOf(
            "name" to local.team.name, "location" to local.team.location,
            "colorHex" to local.team.colorHex, "captainId" to local.team.captainId,
            "viceCaptainId" to local.team.viceCaptainId
        )) ?: return false

        val remotePlayers = reference.collection(PLAYERS).get().await().documents.associateBy { it.id }
        val localPlayerIds = local.players.map { it.id }.toSet()
        val batch = firestore.batch()
        local.players.forEach { player ->
            val previous = remotePlayers[player.id]
            batch.set(reference.collection(PLAYERS).document(player.id), mapOf(
                "id" to player.id, "teamId" to teamId, "name" to player.name,
                "nickname" to player.nickname, "jerseyNumber" to player.jerseyNumber,
                "battingStyle" to player.battingStyle, "bowlingStyle" to player.bowlingStyle,
                "role" to player.role,
                "createdAt" to (previous?.get("createdAt") ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }
        if (local.players.isNotEmpty()) batch.commit().await()
        remotePlayers.keys.filterNot { it in localPlayerIds }.toList().chunked(MAX_PLAYERS_PER_TEAM).forEach { stalePlayerIds ->
            val deleteBatch = firestore.batch()
            stalePlayerIds.forEach { playerId ->
                deleteBatch.delete(reference.collection(PLAYERS).document(playerId))
            }
            deleteBatch.commit().await()
        }
        check(syncDao.updateRemoteVersion(teamId, "TEAM", accountId, claimedVersion) == 1)
        return true
    }

    private suspend fun syncTournamentSnapshot(
        accountId: String,
        change: com.fegc.gullycricket.data.local.OrganizationSyncOutboxEntity
    ): Boolean {
        val tournamentId = change.localId
        val (local, localFixtures) = database.withTransaction {
            requireNotNull(database.tournamentDao().getTournamentWithTeams(tournamentId)) {
                "Linked local tournament no longer exists"
            } to database.tournamentDao().getFixtures(tournamentId)
        }
        val syncDao = database.organizationSyncDao()
        val link = requireNotNull(syncDao.getLink(tournamentId, "TOURNAMENT")) {
            "Cloud tournament link was not found"
        }
        require(link.ownerUid == accountId) { "Cloud tournament belongs to another account" }
        val reference = firestore.collection(TOURNAMENTS).document(link.remoteId)
        val fixtureCollection = reference.collection(FIXTURES)
        val existing = fixtureCollection.get(Source.SERVER).await().documents.associateBy { it.id }
        val localIds = localFixtures.map { it.id }.toSet()
        val staleIds = existing.keys.filterNot { it in localIds }
        val changedFixtures = localFixtures.map { fixture ->
            fixture.id to mapOf<String, Any?>(
                "id" to fixture.id, "tournamentId" to tournamentId,
                "round" to fixture.round, "matchNumber" to fixture.matchNumber,
                "homeTeamId" to fixture.homeTeamId, "homeTeamName" to fixture.homeTeamName,
                "awayTeamId" to fixture.awayTeamId, "awayTeamName" to fixture.awayTeamName,
                "status" to fixture.status, "scheduledAtMillis" to fixture.scheduledAtMillis,
                "venue" to fixture.venue, "overs" to fixture.overs, "matchId" to fixture.matchId
            )
        }.filter { (id, fields) ->
            val previous = existing[id] ?: return@filter true
            fields.any { (key, value) ->
                val old = previous.get(key)
                if (old is Number && value is Number) old.toLong() != value.toLong() else old != value
            }
        }
        val changesLinkedFixture = staleIds.any { existing[it]?.getString("matchId") != null } ||
            localFixtures.any { fixture ->
                existing[fixture.id]?.getString("matchId")?.let { it != fixture.matchId } == true
            }
        // The actual changed fixtures and their version become visible together.
        // Re-uploading identical fixtures is unnecessary on large schedules.
        require(changedFixtures.size + staleIds.size <= MAX_FIXTURES_PER_BATCH) {
            "This league schedule exceeds the atomic backup limit of $MAX_FIXTURES_PER_BATCH fixture changes"
        }
        val claim = firestore.runTransaction { transaction ->
            val remote = transaction.get(reference)
            require(remote.exists() && remote.getString("ownerId") == accountId) {
                "Cloud tournament is missing or belongs to another account"
            }
            val version = remote.getLong("syncVersion") ?: 0L
            if (remote.getString("lastSyncOperationId") == change.operationToken) {
                VersionClaim(version)
            } else if (version != link.remoteVersion || changesLinkedFixture) {
                VersionClaim(version, version)
            } else {
                val nextVersion = version + 1L
                changedFixtures.forEach { (id, fields) ->
                    transaction.set(fixtureCollection.document(id), fields)
                }
                staleIds.forEach { transaction.delete(fixtureCollection.document(it)) }
                transaction.update(reference, mapOf(
                    "name" to local.tournament.name,
                    "syncVersion" to nextVersion,
                    "lastSyncOperationId" to change.operationToken,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                VersionClaim(nextVersion)
            }
        }.await()
        if (claim.conflictRemoteVersion != null) {
            syncDao.markConflict(tournamentId, "TOURNAMENT", accountId, claim.conflictRemoteVersion)
            return false
        }
        check(syncDao.updateRemoteVersion(tournamentId, "TOURNAMENT", accountId, claim.version) == 1)
        return true
    }

    private fun DocumentSnapshot.toPlayerProfile(): PlayerProfile? = try {
        PlayerProfile(
            id = requireNotNull(getString("id")),
            name = requireNotNull(getString("name")),
            nickname = getString("nickname").orEmpty(),
            jerseyNumber = getLong("jerseyNumber")?.toInt(),
            battingStyle = getString("battingStyle").orEmpty(),
            bowlingStyle = getString("bowlingStyle").orEmpty(),
            role = PlayerRole.valueOf(requireNotNull(getString("role")))
        )
    } catch (_: Exception) {
        null
    }

    private fun DocumentSnapshot.toTeamRegistration(): TournamentTeamRegistration? = try {
        TournamentTeamRegistration(
            teamId = requireNotNull(getString("teamId")),
            teamName = requireNotNull(getString("teamName")),
            submittedBy = requireNotNull(getString("submittedBy")),
            status = TeamRegistrationStatus.valueOf(requireNotNull(getString("status"))),
            rejectionReason = getString("rejectionReason").orEmpty()
        )
    } catch (_: Exception) {
        null
    }

    private fun auditPayload(
        action: String, actorId: String, targetUserId: String,
        previousRole: String = "", newRole: String = "",
        previousStatus: String = "", newStatus: String = ""
    ): Map<String, Any> = mapOf(
        "action" to action, "actorId" to actorId, "targetUserId" to targetUserId,
        "previousRole" to previousRole, "newRole" to newRole,
        "previousStatus" to previousStatus, "newStatus" to newStatus,
        "createdAt" to FieldValue.serverTimestamp()
    )

    private fun requireSignedInUser(): String =
        requireNotNull(auth.currentUser?.uid?.takeIf(String::isNotBlank)) {
            "Sign in to manage teams and tournaments"
        }

    private companion object {
        val organizationSyncMutex = Mutex()
        const val TEAMS = "teams"
        const val TOURNAMENTS = "tournaments"
        const val MEMBERS = "members"
        const val AUDIT_LOGS = "auditLogs"
        const val PUBLIC_PROFILES = "publicProfiles"
        const val PLAYERS = "players"
        const val REGISTRATIONS = "registrations"
        const val FIXTURES = "fixtures"
        const val MATCH_SUMMARIES = "matchSummaries"
        const val TOURNAMENT_MATCH_LINKS = "tournamentMatchLinks"
        const val MAX_FIXTURES_PER_BATCH = 400
        const val MAX_PLAYERS_PER_TEAM = 450
    }
}
