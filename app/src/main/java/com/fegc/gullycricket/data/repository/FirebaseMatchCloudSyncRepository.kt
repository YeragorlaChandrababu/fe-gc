package com.fegc.gullycricket.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.InningsEntity
import com.fegc.gullycricket.data.local.MatchActionEntity
import com.fegc.gullycricket.data.local.MatchEntity
import com.fegc.gullycricket.data.local.MatchWithData
import com.fegc.gullycricket.domain.model.BallType
import com.fegc.gullycricket.domain.model.MatchSyncResolution
import com.fegc.gullycricket.domain.model.MatchSyncSummary
import com.fegc.gullycricket.domain.model.TossDecision
import com.fegc.gullycricket.domain.model.resolveMatchSync
import com.fegc.gullycricket.domain.repository.MatchCloudSyncRepository
import com.fegc.gullycricket.domain.scoring.BattingEnd
import com.fegc.gullycricket.domain.scoring.Delivery
import com.fegc.gullycricket.domain.scoring.DismissalType
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsAction
import com.fegc.gullycricket.domain.scoring.InningsRules
import com.fegc.gullycricket.domain.scoring.InningsState
import com.fegc.gullycricket.domain.scoring.replayActions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import javax.inject.Inject
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

class FirebaseMatchCloudSyncRepository @Inject constructor(
    private val database: CricketDatabase,
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    @dagger.hilt.android.qualifiers.ApplicationContext context: Context
) : MatchCloudSyncRepository {
    private val matchDao = database.matchDao()
    private val syncPreferences = context.getSharedPreferences(
        "match-cloud-sync",
        Context.MODE_PRIVATE
    )

    override suspend fun syncMatches(): MatchSyncSummary {
        val userId = requireNotNull(firebaseAuth.currentUser?.uid) {
            "Sign in before syncing matches"
        }
        val collection = firestore.collection("users")
            .document(userId)
            .collection("matches")
        val localMatches = matchDao.getAllMatchesWithData()
        val localIds = localMatches.map { it.match.id }.toSet()
        val remoteDocuments = collection.get().await().documents
        var uploaded = 0
        var restored = 0
        var unchanged = 0
        var conflicts = 0

        remoteDocuments
            .filterNot { it.id in localIds }
            .forEach { document ->
                val backup = document.toBackup()
                if (restoreBackup(backup, replaceExisting = false)) {
                    storeSyncedChecksum(userId, document.id, backup.checksum)
                    restored++
                }
            }

        localMatches.forEach { local ->
            when (syncOne(userId, collection.document(local.match.id), local)) {
                MatchSyncResolution.UPLOAD_LOCAL -> uploaded++
                MatchSyncResolution.RESTORE_REMOTE -> restored++
                MatchSyncResolution.UNCHANGED -> unchanged++
                MatchSyncResolution.CONFLICT -> conflicts++
            }
        }

        return MatchSyncSummary(
            uploaded = uploaded,
            restored = restored,
            unchanged = unchanged,
            conflicts = conflicts
        )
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
                MatchSyncResolution.UPLOAD_LOCAL ->
                    transaction.set(document, local.toCloudDocument(checksum))
                MatchSyncResolution.RESTORE_REMOTE,
                MatchSyncResolution.UNCHANGED,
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
                val backup = document.id.toBackup(data)
                require(restoreBackup(backup, replaceExisting = true)) {
                    "Could not restore remote match ${document.id}"
                }
                storeSyncedChecksum(userId, document.id, backup.checksum)
            }
            MatchSyncResolution.UNCHANGED ->
                storeSyncedChecksum(userId, local.match.id, checksum)
            MatchSyncResolution.CONFLICT -> Unit
        }
        return decision.resolution
    }

    private suspend fun restoreBackup(
        backup: MatchBackup,
        replaceExisting: Boolean
    ): Boolean = database.withTransaction {
        val existing = matchDao.getMatch(backup.match.id)
        if (existing != null && !replaceExisting) return@withTransaction false
        val restoredMatch = existing?.let {
            backup.match.copy(
                homeTeamId = it.homeTeamId,
                awayTeamId = it.awayTeamId,
                tournamentId = it.tournamentId
            )
        } ?: backup.match
        if (existing != null) {
            matchDao.deleteActionsForMatch(backup.match.id)
            matchDao.deleteInningsForMatch(backup.match.id)
            matchDao.deleteMatch(backup.match.id)
        }
        matchDao.insertMatch(restoredMatch)
        backup.innings.forEach { matchDao.insertInnings(it) }
        backup.actions.forEach { matchDao.insertAction(it) }
        true
    }

    private suspend fun storeSyncedChecksum(userId: String, matchId: String, checksum: String) {
        withContext(Dispatchers.IO) {
            check(
                syncPreferences.edit()
                    .putString(preferenceKey(userId, matchId), checksum)
                    .commit()
            ) { "Could not save local sync state" }
        }
    }

    private fun preferenceKey(userId: String, matchId: String) = "$userId:$matchId"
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

private fun MatchWithData.toCloudDocument(checksum: String): Map<String, Any?> = mapOf(
    "schemaVersion" to 1L,
    "checksum" to checksum,
    "match" to mapOf(
        "id" to match.id,
        "homeTeam" to match.homeTeam,
        "awayTeam" to match.awayTeam,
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

private fun DocumentSnapshot.toBackup(): MatchBackup =
    (data ?: error("Cloud match $id has no data")).let { id.toBackup(it) }

private fun String.toBackup(data: Map<String, Any>): MatchBackup {
    require(data["schemaVersion"].asInt() == 1) { "Unsupported cloud match format" }
    val matchMap = data["match"].asMap()
    val match = MatchEntity(
        id = matchMap.requiredString("id").also {
            require(it == this) { "Cloud match ID does not match its document" }
        },
        homeTeam = matchMap.requiredString("homeTeam"),
        awayTeam = matchMap.requiredString("awayTeam"),
        homeTeamId = null,
        awayTeamId = null,
        tournamentId = null,
        oversLimit = matchMap.requiredInt("oversLimit"),
        wicketLimit = matchMap.requiredInt("wicketLimit"),
        venue = matchMap.requiredString("venue"),
        ballType = BallType.valueOf(matchMap.requiredString("ballType")).name,
        tossWinner = matchMap.requiredString("tossWinner"),
        tossDecision = TossDecision.valueOf(matchMap.requiredString("tossDecision")).name,
        currentInningsNumber = matchMap.requiredInt("currentInningsNumber"),
        createdAt = matchMap.requiredLong("createdAt")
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

private fun Any?.asInt(): Int? = (this as? Number)?.toInt()
