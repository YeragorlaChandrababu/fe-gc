package com.fegc.gullycricket.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.InningsEntity
import com.fegc.gullycricket.data.local.MatchActionEntity
import com.fegc.gullycricket.data.local.MatchEntity
import com.fegc.gullycricket.data.local.MatchWithData
import com.fegc.gullycricket.domain.model.BallType
import com.fegc.gullycricket.domain.model.canRestoreCloudMatch
import com.fegc.gullycricket.domain.model.MatchSyncResolution
import com.fegc.gullycricket.domain.model.MatchSyncSummary
import com.fegc.gullycricket.domain.model.PublishedInnings
import com.fegc.gullycricket.domain.model.PublicMatch
import com.fegc.gullycricket.domain.model.PublicTournament
import com.fegc.gullycricket.domain.model.PublicTournamentStanding
import com.fegc.gullycricket.domain.model.TossDecision
import com.fegc.gullycricket.domain.model.resolveMatchSync
import com.fegc.gullycricket.domain.repository.MatchCloudSyncRepository
import com.fegc.gullycricket.domain.repository.PublicContentRepository
import com.fegc.gullycricket.domain.scoring.BattingEnd
import com.fegc.gullycricket.domain.scoring.Delivery
import com.fegc.gullycricket.domain.scoring.DismissalType
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsAction
import com.fegc.gullycricket.domain.scoring.InningsRules
import com.fegc.gullycricket.domain.scoring.InningsState
import com.fegc.gullycricket.domain.scoring.replayActions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import javax.inject.Inject
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

class FirebaseMatchCloudSyncRepository @Inject constructor(
    private val database: CricketDatabase,
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    @dagger.hilt.android.qualifiers.ApplicationContext context: Context
) : MatchCloudSyncRepository, PublicContentRepository {
    private val matchDao = database.matchDao()
    private val syncOutboxDao = database.syncOutboxDao()
    private val syncPreferences = context.getSharedPreferences(
        "match-cloud-sync",
        Context.MODE_PRIVATE
    )

    override suspend fun syncMatches(): MatchSyncSummary = matchSyncMutex.withLock {
        val userId = requireNotNull(firebaseAuth.currentUser?.uid) {
            "Sign in before syncing matches"
        }
        val collection = firestore.collection("users")
            .document(userId)
            .collection("matches")
        val (localMatches, pendingChanges) = database.withTransaction {
            val matches = matchDao.getAllMatchesWithData()
                .filter { it.match.ownerUid == userId }
            val pending = syncOutboxDao.getPendingSyncChanges(userId)
                .associate { it.matchId to it.revision }
            matches to pending
        }
        val localIds = localMatches.map { it.match.id }.toSet()
        val remoteDocuments = collection.get(com.google.firebase.firestore.Source.SERVER).await().documents
        val remoteById = remoteDocuments.associateBy { it.id }
        var firstFailure: Exception? = null
        var uploaded = 0
        var restored = 0
        var unchanged = 0
        var conflicts = 0

        remoteDocuments
            .filterNot { it.id in localIds }
            .forEach { document ->
                try {
                    val backup = document.toBackup(userId)
                    if (restoreBackup(backup, replaceExisting = false, userId = userId)) {
                        storeSyncedChecksum(userId, document.id, backup.checksum)
                        restored++
                    } else {
                        conflicts++
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (firstFailure == null) firstFailure = failure
                    android.util.Log.w("MatchSync", "Could not restore one private match", failure)
                }
            }

        localMatches.forEach { local ->
            check(firebaseAuth.currentUser?.uid == userId) { "Account changed during match sync" }
            val resolution = try {
                val remote = remoteById[local.match.id]
                val checksum = local.cloudChecksum()
                val remoteFields = remote?.data?.get("match")?.asMap()
                val remoteChecksum = remote?.getString("checksum")
                val needsAssociationUpload = remoteFields != null && (
                    (local.match.homeTeamId != null && remoteFields["homeTeamId"] == null) ||
                    (local.match.awayTeamId != null && remoteFields["awayTeamId"] == null) ||
                    (local.match.tournamentId != null && remoteFields["tournamentId"] == null)
                )
                // Identical backups do not need another network transaction.
                // Still repair associations after teams/leagues finish restoring.
                if (remote?.getLong("schemaVersion") == 1L && remoteChecksum == checksum &&
                    remoteFields != null && !needsAssociationUpload) {
                    reconcileUnchangedAssociations(userId, local.match.id, remoteFields)
                    storeSyncedChecksum(userId, local.match.id, checksum)
                    MatchSyncResolution.UNCHANGED
                } else {
                    syncOne(userId, collection.document(local.match.id), local)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (firstFailure == null) firstFailure = failure
                android.util.Log.w("MatchSync", "Could not sync one private match", failure)
                return@forEach
            }
            when (resolution) {
                MatchSyncResolution.UPLOAD_LOCAL -> uploaded++
                MatchSyncResolution.RESTORE_REMOTE -> restored++
                MatchSyncResolution.UNCHANGED -> unchanged++
                MatchSyncResolution.CONFLICT -> conflicts++
            }
            if (resolution != MatchSyncResolution.CONFLICT) {
                pendingChanges[local.match.id]?.let { revision ->
                    // Only acknowledge the exact revision read for this sync pass.
                    // A concurrent local edit increments it and remains pending.
                    syncOutboxDao.acknowledgeSyncedRevision(local.match.id, revision)
                }
            }
        }

        // Do not let a single malformed or denied record block other backups.
        // Keep the failed revisions queued and let the durable worker retry them.
        firstFailure?.let { throw IllegalStateException("Some private matches could not sync", it) }
        MatchSyncSummary(
            uploaded = uploaded,
            restored = restored,
            unchanged = unchanged,
            conflicts = conflicts
        )
    }

    override suspend fun publishMatch(matchId: String) {
        val userId = requireNotNull(firebaseAuth.currentUser?.uid) {
            "Sign in before publishing a match"
        }
        val summary = localMatchSummary(matchId, userId)
        firestore.collection(PUBLIC_MATCHES)
            .document(matchId)
            .set(summary.toCloudDocument(isPublic = true))
            .await()
    }

    override suspend fun makeMatchPrivate(matchId: String) {
        val userId = requireNotNull(firebaseAuth.currentUser?.uid) {
            "Sign in before changing match visibility"
        }
        val document = firestore.collection(PUBLIC_MATCHES).document(matchId)
        val current = document.get().await()
        if (current.exists()) {
            require(current.getString("ownerId") == userId) {
                "Only the publisher can make this match private"
            }
            document.delete().await()
        }
    }

    override fun observePublicMatches(): Flow<List<PublicMatch>> =
        observeMatches(
            firestore.collection(PUBLIC_MATCHES).whereEqualTo("isPublic", true)
        )

    override fun observeSharedMatches(userId: String): Flow<List<PublicMatch>> = callbackFlow {
        if (userId.isBlank() || firebaseAuth.currentUser?.uid != userId) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        // Rules are not filters: enumerate only the recipient's index, then
        // observe individual score documents whose current ACL is checked.
        val listeners = mutableMapOf<String, ListenerRegistration>()
        val scores = mutableMapOf<String, PublicMatch>()
        fun publish() { trySend(scores.values.sortedByDescending { it.updatedAt }) }
        val index = firestore.collection(SHARED_MATCHES).document(userId)
            .collection(SHARE_INDEX).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                } else if (snapshot != null) {
                    val ids = snapshot.documents.map { it.id }.toSet()
                    (listeners.keys - ids).forEach { id ->
                        listeners.remove(id)?.remove()
                        scores.remove(id)
                    }
                    (ids - listeners.keys).forEach { id ->
                        listeners[id] = firestore.collection(SHARED_MATCHES).document(userId)
                            .collection(MATCHES).document(id).addSnapshotListener { document, failure ->
                                if (failure != null || document == null || !document.exists()) {
                                    scores.remove(id)
                                    // A stale index entry must not expose a revoked score or
                                    // terminate the other independently authorized matches.
                                    if (failure != null && failure.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                        android.util.Log.w("SharedScores", "Could not load one shared score", failure)
                                    }
                                } else if (id in listeners && firebaseAuth.currentUser?.uid == userId) {
                                    runCatching { document.toPublicMatch() }
                                        .onSuccess { scores[id] = it }
                                        .onFailure { scores.remove(id) }
                                }
                                publish()
                            }
                    }
                    publish()
                }
            }
        awaitClose {
            index.remove()
            listeners.values.forEach { it.remove() }
        }
    }

    private fun shareIndex(recipientId: String, matchId: String) =
        firestore.collection(SHARED_MATCHES).document(recipientId).collection(SHARE_INDEX).document(matchId)

    private fun shareIndexData(matchId: String, ownerId: String) =
        mapOf("matchId" to matchId, "ownerId" to ownerId)

    override suspend fun observeSharedMatchRecipients(): Map<String, List<String>> {
        val userId = firebaseAuth.currentUser?.uid ?: return emptyMap()
        val recipientsByMatch = firestore.collection(MATCH_SHARES)
            .whereEqualTo("ownerId", userId)
            .get()
            .await()
            .documents
            .associate { document ->
                val recipients = requireNotNull(document.stringList("recipientIds")) {
                    "Match ${document.id} is missing its access list"
                }
                document.id to recipients
            }
        // Backfill legacy shares once per owner/match/recipient on this device.
        // This writes only IDs, never the protected score payload.
        recipientsByMatch.forEach { (matchId, recipients) ->
            val missing = recipients.distinct().filter { recipient ->
                !syncPreferences.getBoolean("share-index-v1:$userId:$matchId:$recipient", false)
            }
            missing.chunked(MAX_BATCH_WRITES).forEach { chunk ->
                if (firebaseAuth.currentUser?.uid != userId) return emptyMap()
                try {
                    val batch = firestore.batch()
                    chunk.forEach { recipient -> batch.set(shareIndex(recipient, matchId), shareIndexData(matchId, userId)) }
                    batch.commit().await()
                    syncPreferences.edit().apply {
                        chunk.forEach { putBoolean("share-index-v1:$userId:$matchId:$it", true) }
                    }.apply()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    android.util.Log.w("SharedScores", "Could not migrate legacy share index", failure)
                }
            }
        }
        return recipientsByMatch
    }

    override suspend fun shareMatchWithUser(matchId: String, userId: String) {
        val ownerId = requireNotNull(firebaseAuth.currentUser?.uid) {
            "Sign in before sharing a match"
        }
        val recipientId = userId.trim()
        require(recipientId.isNotBlank()) { "Enter the other user's ID" }
        require(recipientId != ownerId) { "A match is already available in your own account" }
        val summary = localMatchSummary(matchId, ownerId)
        val shares = firestore.collection(MATCH_SHARES).document(matchId)
        val sharedMatch = firestore.collection(SHARED_MATCHES)
            .document(recipientId)
            .collection(MATCHES)
            .document(matchId)

        // Read and update the access list in one transaction so concurrent grants
        // cannot overwrite one another's recipient IDs.
        firestore.runTransaction { transaction ->
            val current = transaction.get(shares)
            require(!current.exists() || current.getString("ownerId") == ownerId) {
                "Only the match owner can grant access"
            }
            val recipientIds = (current.stringList("recipientIds").orEmpty() + recipientId)
                .distinct()
            require(recipientIds.size <= MAX_SHARED_USERS) {
                "A match cannot be shared with more than $MAX_SHARED_USERS users"
            }
            transaction.set(
                shares,
                mapOf(
                    "ownerId" to ownerId,
                    "recipientIds" to recipientIds,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            transaction.set(sharedMatch, summary.toCloudDocument(isPublic = false))
            transaction.set(shareIndex(recipientId, matchId), shareIndexData(matchId, ownerId))
        }.await()
    }
    override suspend fun revokeMatchAccess(matchId: String, userId: String) {
        val ownerId = requireNotNull(firebaseAuth.currentUser?.uid) {
            "Sign in before changing match access"
        }
        val recipientId = userId.trim()
        require(recipientId.isNotBlank()) { "Enter the user's ID" }
        val shares = firestore.collection(MATCH_SHARES).document(matchId)
        val sharedMatch = firestore.collection(SHARED_MATCHES)
            .document(recipientId)
            .collection(MATCHES)
            .document(matchId)

        // Keep the canonical ACL and recipient-facing copy consistent. The
        // transaction also prevents a concurrent grant from being accidentally lost.
        firestore.runTransaction { transaction ->
            val current = transaction.get(shares)
            require(current.exists() && current.getString("ownerId") == ownerId) {
                "Only the match owner can change access"
            }
            val recipientIds = current.stringList("recipientIds").orEmpty()
            if (recipientId in recipientIds) {
                transaction.update(
                    shares,
                    mapOf(
                        "recipientIds" to (recipientIds - recipientId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.delete(sharedMatch)
                transaction.delete(shareIndex(recipientId, matchId))
            }
        }.await()
    }

    override suspend fun updateLiveMatch(matchId: String) {
        val ownerId = firebaseAuth.currentUser?.uid ?: return
        val publicDocument = firestore.collection(PUBLIC_MATCHES).document(matchId)
        val publicSnapshot = publicDocument.get().await()
        if (publicSnapshot.exists() && publicSnapshot.getString("ownerId") != ownerId) return
        val isPublic = publicSnapshot.exists() &&
            publicSnapshot.getBoolean("isPublic") == true

        val shares = firestore.collection(MATCH_SHARES).document(matchId).get().await()
        if (shares.exists() && shares.getString("ownerId") != ownerId) return
        val recipientIds = shares.stringList("recipientIds").orEmpty().distinct()
        require(recipientIds.size <= MAX_SHARED_USERS) {
            "A match cannot be shared with more than $MAX_SHARED_USERS users"
        }
        val tournamentLink = firestore.collection(TOURNAMENT_MATCH_LINKS).document(matchId).get().await()
        if (tournamentLink.exists() && tournamentLink.getString("ownerId") != ownerId) return
        val tournamentId = tournamentLink.getString("tournamentId")
        if (!isPublic && recipientIds.isEmpty() && tournamentId.isNullOrBlank()) return

        val summary = localMatchSummary(matchId, ownerId)
        val updates = buildList<Pair<DocumentReference, Map<String, Any?>>> {
            if (isPublic) {
                add(publicDocument to summary.toCloudDocument(isPublic = true))
            }
            recipientIds.forEach { recipientId ->
                add(
                    firestore.collection(SHARED_MATCHES)
                        .document(recipientId)
                        .collection(MATCHES)
                        .document(matchId) to summary.toCloudDocument(isPublic = false)
                )
            }
            if (!tournamentId.isNullOrBlank()) {
                add(
                    firestore.collection("tournaments").document(tournamentId)
                        .collection("matchSummaries").document(matchId) to
                        (summary.toCloudDocument(isPublic = false, includeScorecard = false) + ("tournamentId" to tournamentId))
                )
            }
        }
        updates.chunked(MAX_BATCH_WRITES).forEach { updateChunk ->
            val batch = firestore.batch()
            updateChunk.forEach { (document, content) -> batch.set(document, content) }
            batch.commit().await()
        }
    }

    override suspend fun publishTournament(
        table: com.fegc.gullycricket.domain.model.TournamentTable
    ) {
        val userId = requireNotNull(firebaseAuth.currentUser?.uid) {
            "Sign in before publishing a tournament"
        }
        val document = mapOf(
            "ownerId" to userId,
            "isPublic" to true,
            "name" to table.tournament.name,
            "standings" to table.standings.map { standing ->
                mapOf(
                    "teamName" to standing.team.name,
                    "played" to standing.played,
                    "won" to standing.won,
                    "lost" to standing.lost,
                    "tied" to standing.tied,
                    "points" to standing.points,
                    "netRunRate" to standing.netRunRate
                )
            },
            "updatedAt" to FieldValue.serverTimestamp()
        )
        firestore.collection(PUBLIC_TOURNAMENTS)
            .document(table.tournament.id)
            .set(document)
            .await()
    }

    override suspend fun makeTournamentPrivate(tournamentId: String) {
        val userId = requireNotNull(firebaseAuth.currentUser?.uid) {
            "Sign in before changing tournament visibility"
        }
        val document = firestore.collection(PUBLIC_TOURNAMENTS).document(tournamentId)
        val current = document.get().await()
        if (current.exists()) {
            require(current.getString("ownerId") == userId) {
                "Only the publisher can make this tournament private"
            }
            document.delete().await()
        }
    }

    override suspend fun observePublicTournaments(): List<PublicTournament> =
        firestore.collection(PUBLIC_TOURNAMENTS)
            .whereEqualTo("isPublic", true)
            .get()
            .await()
            .documents
            .map { document ->
                val standings = document.get("standings").asMapList().map { fields ->
                    PublicTournamentStanding(
                        teamName = fields.requiredString("teamName"),
                        played = fields.requiredInt("played"),
                        won = fields.requiredInt("won"),
                        lost = fields.requiredInt("lost"),
                        tied = fields.requiredInt("tied"),
                        points = fields.requiredInt("points"),
                        netRunRate = fields.requiredDouble("netRunRate")
                    )
                }
                PublicTournament(
                    id = document.id,
                    ownerId = requireNotNull(document.getString("ownerId")) {
                        "Public tournament ${document.id} is missing ownerId"
                    },
                    name = requireNotNull(document.getString("name")) {
                        "Public tournament ${document.id} is missing its name"
                    },
                    standings = standings,
                    updatedAt = document.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                )
            }

    private suspend fun localMatchSummary(matchId: String, ownerId: String): PublicMatch {
        val local = requireNotNull(matchDao.getAllMatchesWithData().firstOrNull {
            it.match.id == matchId
        }) { "Match was not found on this device" }
        require(local.match.ownerUid == ownerId) {
            "Only the account that owns this match can publish or share it"
        }
        return MatchBackup(
            match = local.match,
            innings = local.innings,
            actions = local.actions,
            checksum = local.cloudChecksum()
        ).toPublicMatch(ownerId, System.currentTimeMillis())
    }

    private fun observeMatches(query: Query): Flow<List<PublicMatch>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            when {
                error != null -> close(error)
                snapshot == null -> close(
                    IllegalStateException("Firestore returned an empty match snapshot")
                )
                else -> {
                    try {
                        trySend(snapshot.documents.map(DocumentSnapshot::toPublicMatch))
                    } catch (error: Exception) {
                        close(error)
                    }
                }
            }
        }
        awaitClose { registration.remove() }
    }

    private suspend fun syncOne(
        userId: String,
        document: com.google.firebase.firestore.DocumentReference,
        local: MatchWithData
    ): MatchSyncResolution {
        val checksum = local.cloudChecksum()
        val key = preferenceKey(userId, local.match.id)
        val baseChecksum = syncPreferences.getString(key, null)
        val decision = firestore.runTransaction { transaction ->
            val remote = transaction.get(document)
            val remoteChecksum = remote.getString("checksum")
            val resolution = if (
                remote.exists() &&
                (remote.getLong("schemaVersion") != 1L || remoteChecksum.isNullOrBlank())
            ) {
                MatchSyncResolution.CONFLICT
            } else {
                resolveMatchSync(
                    localChecksum = checksum,
                    remoteChecksum = remoteChecksum,
                    lastSyncedChecksum = baseChecksum
                )
            }
            when (resolution) {
                MatchSyncResolution.UPLOAD_LOCAL -> {
                    val payload = local.toCloudDocument(checksum)
                    // Preserve previously backed-up associations when the local
                    // team/league records have not yet been restored on this device.
                    val fields = payload["match"].asMap().toMutableMap()
                    listOf("homeTeamId", "awayTeamId", "tournamentId").forEach { key ->
                        if (fields[key] == null) fields[key] = remote.getString("match.$key")
                    }
                    transaction.set(document, payload + ("match" to fields))
                }
                MatchSyncResolution.UNCHANGED -> {
                    val associations = mapOf("homeTeamId" to local.match.homeTeamId,
                        "awayTeamId" to local.match.awayTeamId, "tournamentId" to local.match.tournamentId)
                    val additions = associations.mapNotNull { (key, value) ->
                        if (value != null && remote.getString("match.$key") == null) "match.$key" to value else null
                    }.toMap()
                    if (additions.isNotEmpty()) transaction.update(document, additions)
                }
                MatchSyncResolution.RESTORE_REMOTE,
                MatchSyncResolution.CONFLICT -> Unit
            }
            SyncDecision(resolution, remote.data)
        }.await()

        when (decision.resolution) {
            MatchSyncResolution.UPLOAD_LOCAL ->
                storeSyncedChecksum(userId, local.match.id, checksum)
            MatchSyncResolution.RESTORE_REMOTE -> {
                val data = requireNotNull(decision.remoteData) {
                    "Remote match data was not available"
                }
                val backup = document.id.toBackup(data, userId)
                val restored = restoreBackup(
                    backup,
                    replaceExisting = true,
                    expectedCurrentChecksum = checksum,
                    userId = userId
                )
                if (!restored) return MatchSyncResolution.CONFLICT
                storeSyncedChecksum(userId, document.id, backup.checksum)
            }
            MatchSyncResolution.UNCHANGED -> {
                val remoteFields = decision.remoteData?.get("match")?.asMap()
                if (remoteFields != null) reconcileUnchangedAssociations(userId, local.match.id, remoteFields)
                storeSyncedChecksum(userId, local.match.id, checksum)
            }
            MatchSyncResolution.CONFLICT -> Unit
        }
        return decision.resolution
    }

    private suspend fun reconcileUnchangedAssociations(
        userId: String, matchId: String, remoteFields: Map<String, Any?>
    ) = database.withTransaction {
        val current = matchDao.getMatch(matchId) ?: return@withTransaction
        if (current.ownerUid != userId || firebaseAuth.currentUser?.uid != userId) return@withTransaction
        val linked = safeAssociations(current.copy(
            homeTeamId = current.homeTeamId ?: remoteFields.optionalString("homeTeamId"),
            awayTeamId = current.awayTeamId ?: remoteFields.optionalString("awayTeamId"),
            tournamentId = current.tournamentId ?: remoteFields.optionalString("tournamentId")
        ), userId)
        val home = current.homeTeamId ?: linked.homeTeamId
        val away = current.awayTeamId ?: linked.awayTeamId
        val league = current.tournamentId ?: linked.tournamentId
        if (home != current.homeTeamId || away != current.awayTeamId || league != current.tournamentId) {
            matchDao.updateAssociations(matchId, userId, home, away, league)
        }
    }

    private suspend fun restoreBackup(
        backup: MatchBackup,
        replaceExisting: Boolean,
        userId: String,
        expectedCurrentChecksum: String? = null
    ): Boolean = database.withTransaction {
        if (firebaseAuth.currentUser?.uid != userId) return@withTransaction false
        val existing = matchDao.getMatch(backup.match.id)
        if (expectedCurrentChecksum != null) {
            val current = matchDao.getMatchWithData(backup.match.id)
                ?: return@withTransaction false
            if (current.cloudChecksum() != expectedCurrentChecksum) {
                return@withTransaction false
            }
        }
        if (!canRestoreCloudMatch(existing != null, existing?.ownerUid, userId, replaceExisting)) {
            return@withTransaction false
        }
        val restoredMatch = safeAssociations(backup.match.copy(
            homeTeamId = existing?.homeTeamId ?: backup.match.homeTeamId,
            awayTeamId = existing?.awayTeamId ?: backup.match.awayTeamId,
            tournamentId = existing?.tournamentId ?: backup.match.tournamentId,
            ownerUid = userId
        ), userId).let { linked ->
            linked.copy(homeTeamId = existing?.homeTeamId ?: linked.homeTeamId,
                awayTeamId = existing?.awayTeamId ?: linked.awayTeamId,
                tournamentId = existing?.tournamentId ?: linked.tournamentId)
        }
        if (existing != null) {
            matchDao.deleteActionsForMatch(backup.match.id)
            matchDao.deleteInningsForMatch(backup.match.id)
            // Updating in place preserves the outbox's revision guard (the
            // matches foreign key cascades deletes to the sync outbox).
            check(matchDao.updateMatch(restoredMatch) == 1)
        } else {
            matchDao.insertMatch(restoredMatch)
        }
        backup.innings.forEach { matchDao.insertInnings(it) }
        backup.actions.forEach { matchDao.insertAction(it) }
        true
    }

    private suspend fun safeAssociations(match: MatchEntity, userId: String): MatchEntity {
        val links = database.organizationSyncDao()
        suspend fun team(id: String?): String? = id?.takeIf {
            links.getLink(it, "TEAM")?.ownerUid == userId && database.teamDao().getTeam(it) != null
        }
        val league = match.tournamentId?.takeIf {
            links.getLink(it, "TOURNAMENT")?.ownerUid == userId &&
                database.tournamentDao().getTournamentWithTeams(it) != null
        }
        return match.copy(homeTeamId = team(match.homeTeamId), awayTeamId = team(match.awayTeamId), tournamentId = league)
    }

    private suspend fun storeSyncedChecksum(userId: String, matchId: String, checksum: String) {
        withContext(Dispatchers.IO) {
            if (syncPreferences.getString(preferenceKey(userId, matchId), null) == checksum) return@withContext
            check(
                syncPreferences.edit()
                    .putString(preferenceKey(userId, matchId), checksum)
                    .commit()
            ) { "Could not save local sync state" }
        }
    }

    private fun preferenceKey(userId: String, matchId: String) = "$userId:$matchId"

    private companion object {
        val matchSyncMutex = Mutex()
        const val PUBLIC_MATCHES = "publicMatches"
        const val PUBLIC_TOURNAMENTS = "publicTournaments"
        const val MATCH_SHARES = "matchShares"
        const val SHARED_MATCHES = "sharedMatches"
        const val SHARE_INDEX = "index"
        const val MATCHES = "matches"
        const val TOURNAMENT_MATCH_LINKS = "tournamentMatchLinks"
        const val MAX_SHARED_USERS = 500
        const val MAX_BATCH_WRITES = 450
    }
}

private data class SyncDecision(
    val resolution: MatchSyncResolution,
    val remoteData: Map<String, Any>?
)

private data class MatchBackup(
    val match: MatchEntity,
    val innings: List<InningsEntity>,
    val actions: List<MatchActionEntity>,
    val checksum: String
) {
    fun asMatchWithData() = MatchWithData(match, innings, actions)
}

private fun PublicMatch.toCloudDocument(isPublic: Boolean, includeScorecard: Boolean = true): Map<String, Any?> = mapOf(
    "id" to id,
    "ownerId" to ownerId,
    "isPublic" to isPublic,
    "homeTeam" to homeTeam,
    "awayTeam" to awayTeam,
    "venue" to venue,
    "inningsScores" to inningsScores,
    "status" to status,
    "result" to result,
    "winnerName" to winnerName,
    "updatedAt" to FieldValue.serverTimestamp()
) + if (includeScorecard) mapOf("oversLimit" to oversLimit, "scorecard" to scorecard.map { it.toPublishedMap() }) else emptyMap()

private fun DocumentSnapshot.toPublicMatch(): PublicMatch {
    val ownerId = requireNotNull(getString("ownerId")) {
        "Match $id is missing ownerId"
    }
    val matchId = requireNotNull(getString("id")) {
        "Match $id is missing its ID"
    }
    require(matchId == id) { "Match ID does not match its document" }
    return PublicMatch(
        id = matchId,
        ownerId = ownerId,
        homeTeam = requireNotNull(getString("homeTeam")) {
            "Match $id is missing its first team"
        },
        awayTeam = requireNotNull(getString("awayTeam")) {
            "Match $id is missing its second team"
        },
        venue = requireNotNull(getString("venue")) {
            "Match $id is missing its venue"
        },
        inningsScores = get("inningsScores").asStringList(),
        status = requireNotNull(getString("status")) {
            "Match $id is missing its status"
        },
        result = getString("result"),
        updatedAt = getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
        // Older shared-match documents only stored the display statement.
        winnerName = getString("winnerName") ?: getString("result")
            ?.takeIf { it.contains(" won by ", ignoreCase = true) }
            ?.substringBeforeLast(" won by "),
        oversLimit = getLong("oversLimit")?.toInt()?.takeIf { it in 1..50 },
        scorecard = decodePublishedScorecard(get("scorecard"))
    )
}

private fun Any?.asStringList(): List<String> =
    (this as? List<*>)?.map { it as? String ?: error("Cloud match has an invalid score") }
        ?: error("Cloud match is missing innings scores")

private fun DocumentSnapshot.stringList(field: String): List<String>? =
    get(field)?.let { value ->
        (value as? List<*>)?.map {
            it as? String ?: error("Cloud match access list contains an invalid user ID")
        } ?: error("Cloud match access list is invalid")
    }

private fun MatchBackup.toPublicMatch(ownerId: String, updatedAt: Long): PublicMatch {
    val states = innings.associate { inning ->
        inning.number to replayActions(
            actions.filter { it.inningsNumber == inning.number }
                .sortedBy(MatchActionEntity::sequence)
                .map(MatchActionEntity::toInningsAction),
            InningsRules(
                oversLimit = match.oversLimit,
                wicketLimit = match.wicketLimit,
                target = inning.target
            ),
            InningsState(
                striker = inning.striker,
                nonStriker = inning.nonStriker,
                bowler = inning.openingBowler
            )
        )
    }
    val orderedInnings = innings.sortedBy(InningsEntity::number)
    val completed = states[2]?.completed == true
    val matchResult = if (completed) {
        val first = requireNotNull(states[1])
        val second = requireNotNull(states[2])
        com.fegc.gullycricket.domain.model.calculateMatchResult(
            firstBattingTeam = requireNotNull(orderedInnings.firstOrNull { it.number == 1 })
                .battingTeam,
            secondBattingTeam = requireNotNull(orderedInnings.firstOrNull { it.number == 2 })
                .battingTeam,
            firstInningsRuns = first.runs,
            secondInningsRuns = second.runs,
            secondInningsWickets = second.wickets,
            wicketLimit = match.wicketLimit
        )
    } else {
        null
    }
    return PublicMatch(
        id = match.id,
        ownerId = ownerId,
        homeTeam = match.homeTeam,
        awayTeam = match.awayTeam,
        venue = match.venue,
        inningsScores = orderedInnings.map { inning ->
            val state = requireNotNull(states[inning.number])
            "${inning.battingTeam} ${state.runs}/${state.wickets} (${state.overs})"
        },
        status = when {
            completed -> "COMPLETED"
            states[2] == null && states[1]?.completed == true -> "AWAITING_SECOND_INNINGS"
            else -> "IN_PROGRESS"
        },
        result = matchResult?.statement,
        updatedAt = updatedAt,
        winnerName = matchResult?.winnerName,
        oversLimit = match.oversLimit,
        scorecard = orderedInnings.map { inning ->
            val state = requireNotNull(states[inning.number])
            PublishedInnings(inning.battingTeam, state, state.overRuns)
        }
    )
}

private fun MatchWithData.toCloudDocument(checksum: String): Map<String, Any?> = mapOf(
    "schemaVersion" to 1L,
    "checksum" to checksum,
    "match" to mapOf(
        "id" to match.id,
        "homeTeam" to match.homeTeam,
        "awayTeam" to match.awayTeam,
        "homeTeamId" to match.homeTeamId,
        "awayTeamId" to match.awayTeamId,
        "tournamentId" to match.tournamentId,
        "oversLimit" to match.oversLimit,
        "wicketLimit" to match.wicketLimit,
        "venue" to match.venue,
        "ballType" to match.ballType,
        "tossWinner" to match.tossWinner,
        "tossDecision" to match.tossDecision,
        "currentInningsNumber" to match.currentInningsNumber,
        "createdAt" to match.createdAt
    ),
    "innings" to innings.sortedBy(InningsEntity::number).map { innings ->
        mapOf(
            "number" to innings.number,
            "battingTeam" to innings.battingTeam,
            "striker" to innings.striker,
            "nonStriker" to innings.nonStriker,
            "openingBowler" to innings.openingBowler,
            "target" to innings.target
        )
    },
    "actions" to actions
        .sortedWith(compareBy(MatchActionEntity::inningsNumber, MatchActionEntity::sequence))
        .map { action ->
            mapOf(
                "inningsNumber" to action.inningsNumber,
                "sequence" to action.sequence,
                "actionType" to action.actionType,
                "runsOffBat" to action.runsOffBat,
                "extraType" to action.extraType,
                "extraRuns" to action.extraRuns,
                "dismissal" to action.dismissal,
                "dismissedBatter" to action.dismissedBatter,
                "batterName" to action.batterName,
                "batterEnd" to action.batterEnd,
                "bowlerName" to action.bowlerName
            )
        },
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun MatchWithData.cloudChecksum(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    fun add(value: Any?) {
        if (value == null) {
            digest.update(0.toByte())
        } else {
            val bytes = value.toString().toByteArray(StandardCharsets.UTF_8)
            digest.update(1.toByte())
            digest.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
            digest.update(bytes)
        }
    }

    add(match.id)
    add(match.homeTeam)
    add(match.awayTeam)
    add(match.oversLimit)
    add(match.wicketLimit)
    add(match.venue)
    add(match.ballType)
    add(match.tossWinner)
    add(match.tossDecision)
    add(match.currentInningsNumber)
    add(match.createdAt)
    innings.sortedBy(InningsEntity::number).forEach {
        add(it.number)
        add(it.battingTeam)
        add(it.striker)
        add(it.nonStriker)
        add(it.openingBowler)
        add(it.target)
    }
    actions
        .sortedWith(compareBy(MatchActionEntity::inningsNumber, MatchActionEntity::sequence))
        .forEach {
            add(it.inningsNumber)
            add(it.sequence)
            add(it.actionType)
            add(it.runsOffBat)
            add(it.extraType)
            add(it.extraRuns)
            add(it.dismissal)
            add(it.dismissedBatter)
            add(it.batterName)
            add(it.batterEnd)
            add(it.bowlerName)
        }
    return digest.digest().joinToString("") { byte ->
        "%02x".format(Locale.ROOT, byte.toInt() and 0xff)
    }
}

private fun DocumentSnapshot.toBackup(ownerUid: String): MatchBackup =
    (data ?: error("Cloud match $id has no data")).let { id.toBackup(it, ownerUid) }

private fun String.toBackup(data: Map<String, Any>, ownerUid: String): MatchBackup {
    require(data["schemaVersion"].asInt() == 1) { "Unsupported cloud match format" }
    val matchMap = data["match"].asMap()
    val match = MatchEntity(
        id = matchMap.requiredString("id").also {
            require(it == this) { "Cloud match ID does not match its document" }
        },
        homeTeam = matchMap.requiredString("homeTeam"),
        awayTeam = matchMap.requiredString("awayTeam"),
        homeTeamId = matchMap.optionalString("homeTeamId"),
        awayTeamId = matchMap.optionalString("awayTeamId"),
        tournamentId = matchMap.optionalString("tournamentId"),
        oversLimit = matchMap.requiredInt("oversLimit"),
        wicketLimit = matchMap.requiredInt("wicketLimit"),
        venue = matchMap.requiredString("venue"),
        ballType = BallType.valueOf(matchMap.requiredString("ballType")).name,
        tossWinner = matchMap.requiredString("tossWinner"),
        tossDecision = TossDecision.valueOf(matchMap.requiredString("tossDecision")).name,
        currentInningsNumber = matchMap.requiredInt("currentInningsNumber"),
        createdAt = matchMap.requiredLong("createdAt"),
        ownerUid = ownerUid
    )
    require(match.oversLimit in 1..50 && match.wicketLimit in 1..10) {
        "Cloud match has invalid rules"
    }
    require(match.currentInningsNumber in 1..2) { "Cloud match has invalid innings number" }
    val innings = data["innings"].asMapList().map { fields ->
        InningsEntity(
            matchId = match.id,
            number = fields.requiredInt("number"),
            battingTeam = fields.requiredString("battingTeam"),
            striker = fields.requiredString("striker"),
            nonStriker = fields.requiredString("nonStriker"),
            openingBowler = fields.requiredString("openingBowler"),
            target = fields.optionalInt("target")
        )
    }.sortedBy(InningsEntity::number)
    require(innings.map(InningsEntity::number).distinct().size == innings.size) {
        "Cloud match contains duplicate innings"
    }
    require(innings.all { it.number in 1..2 }) { "Cloud match contains an invalid innings" }
    require(innings.any { it.number == 1 } && innings.any { it.number == match.currentInningsNumber }) {
        "Cloud match is missing an innings"
    }
    val actions = data["actions"].asMapList().map { fields ->
        MatchActionEntity(
            matchId = match.id,
            inningsNumber = fields.requiredInt("inningsNumber"),
            sequence = fields.requiredInt("sequence"),
            actionType = fields.requiredString("actionType"),
            runsOffBat = fields.requiredInt("runsOffBat"),
            extraType = fields.optionalString("extraType"),
            extraRuns = fields.requiredInt("extraRuns"),
            dismissal = fields.optionalString("dismissal"),
            dismissedBatter = fields.optionalString("dismissedBatter"),
            batterName = fields.optionalString("batterName"),
            batterEnd = fields.optionalString("batterEnd"),
            bowlerName = fields.optionalString("bowlerName")
        )
    }.sortedWith(compareBy(MatchActionEntity::inningsNumber, MatchActionEntity::sequence))
    require(actions.all { action ->
        action.inningsNumber in innings.map(InningsEntity::number) && action.sequence >= 0
    }) { "Cloud match contains an invalid scoring action" }
    val backup = MatchBackup(match, innings, actions, data.requiredString("checksum"))
    require(backup.asMatchWithData().cloudChecksum() == backup.checksum) {
        "Cloud match checksum is invalid"
    }
    backup.validateActionLog()
    return backup
}

private fun MatchBackup.validateActionLog() {
    val rules = innings.associate { inning ->
        inning.number to InningsRules(
            oversLimit = match.oversLimit,
            wicketLimit = match.wicketLimit,
            target = inning.target
        )
    }
    innings.forEach { inning ->
        val inningActions = actions
            .filter { it.inningsNumber == inning.number }
            .sortedBy(MatchActionEntity::sequence)
        require(inningActions.map(MatchActionEntity::sequence) == inningActions.indices.toList()) {
            "Cloud match has a gap in its scoring actions"
        }
        replayActions(
            inningActions.map(MatchActionEntity::toInningsAction),
            requireNotNull(rules[inning.number]),
            InningsState(
                striker = inning.striker,
                nonStriker = inning.nonStriker,
                bowler = inning.openingBowler
            )
        )
    }
}

private fun MatchActionEntity.toInningsAction(): InningsAction = when (actionType) {
    "BALL" -> InningsAction.Ball(
        Delivery(
            runsOffBat = runsOffBat,
            extraType = ExtraType.valueOf(requireNotNull(extraType)),
            extraRuns = extraRuns,
            dismissal = dismissal?.let(DismissalType::valueOf),
            dismissedBatter = dismissedBatter
        )
    )
    "BATTER" -> InningsAction.BatterSelected(
        name = requireNotNull(batterName),
        end = BattingEnd.valueOf(requireNotNull(batterEnd))
    )
    "BOWLER" -> InningsAction.BowlerSelected(requireNotNull(bowlerName))
    else -> error("Unknown cloud match action: $actionType")
}

private fun Any?.asMap(): Map<String, Any?> =
    (this as? Map<*, *>)?.entries?.associate { (key, value) ->
        (key as? String ?: error("Cloud match contains an invalid field name")) to value
    } ?: error("Cloud match contains invalid object data")

private fun Any?.asMapList(): List<Map<String, Any?>> =
    (this as? List<*>)?.map { it.asMap() } ?: error("Cloud match contains invalid list data")

private fun Map<String, Any?>.requiredString(key: String): String =
    this[key] as? String ?: error("Cloud match is missing $key")

private fun Map<String, Any?>.optionalString(key: String): String? =
    this[key]?.let { it as? String ?: error("Cloud match has invalid $key") }

private fun Map<String, Any?>.requiredInt(key: String): Int =
    this[key].asInt() ?: error("Cloud match is missing $key")

private fun Map<String, Any?>.optionalInt(key: String): Int? =
    this[key]?.asInt() ?: if (this[key] == null) null else error("Cloud match has invalid $key")

private fun Map<String, Any?>.requiredLong(key: String): Long =
    (this[key] as? Number)?.toLong() ?: error("Cloud match is missing $key")

private fun Map<String, Any?>.requiredDouble(key: String): Double =
    (this[key] as? Number)?.toDouble() ?: error("Cloud data is missing $key")

private fun Any?.asInt(): Int? = (this as? Number)?.toInt()
