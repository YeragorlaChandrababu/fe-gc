package com.fegc.gullycricket.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Junction
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "matches",
    foreignKeys = [
        ForeignKey(
            entity = TeamEntity::class,
            parentColumns = ["id"],
            childColumns = ["homeTeamId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = TeamEntity::class,
            parentColumns = ["id"],
            childColumns = ["awayTeamId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = TournamentEntity::class,
            parentColumns = ["id"],
            childColumns = ["tournamentId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        androidx.room.Index("homeTeamId"),
        androidx.room.Index("awayTeamId"),
        androidx.room.Index("tournamentId")
    ]
)
data class MatchEntity(
    @PrimaryKey val id: String,
    val homeTeam: String,
    val awayTeam: String,
    val homeTeamId: String?,
    val awayTeamId: String?,
    val tournamentId: String?,
    val oversLimit: Int,
    val wicketLimit: Int,
    val venue: String,
    val ballType: String,
    val tossWinner: String,
    val tossDecision: String,
    val currentInningsNumber: Int,
    val createdAt: Long,
    val ownerUid: String? = null
)

@Entity(
    tableName = "innings",
    primaryKeys = ["matchId", "number"],
    indices = [androidx.room.Index("matchId")]
)
data class InningsEntity(
    val matchId: String,
    val number: Int,
    val battingTeam: String,
    val striker: String,
    val nonStriker: String,
    val openingBowler: String,
    val target: Int?
)

@Entity(
    tableName = "teams",
    indices = [androidx.room.Index(value = ["name"], unique = true)]
)
data class TeamEntity(
    @PrimaryKey val id: String,
    val name: String,
    val location: String,
    val colorHex: String,
    val captainId: String?,
    val viceCaptainId: String?,
    val createdAt: Long
)

@Entity(
    tableName = "players",
    foreignKeys = [
        ForeignKey(
            entity = TeamEntity::class,
            parentColumns = ["id"],
            childColumns = ["teamId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        androidx.room.Index("teamId"),
        androidx.room.Index(value = ["teamId", "jerseyNumber"], unique = true)
    ]
)
data class PlayerEntity(
    @PrimaryKey val id: String,
    val teamId: String,
    val name: String,
    val nickname: String,
    val jerseyNumber: Int?,
    val battingStyle: String,
    val bowlingStyle: String,
    val role: String
)

@Entity(
    tableName = "match_actions",
    primaryKeys = ["matchId", "inningsNumber", "sequence"],
    indices = [androidx.room.Index("matchId")]
)
data class MatchActionEntity(
    val matchId: String,
    val inningsNumber: Int,
    val sequence: Int,
    val actionType: String,
    val runsOffBat: Int = 0,
    val extraType: String? = null,
    val extraRuns: Int = 0,
    val dismissal: String? = null,
    val dismissedBatter: String? = null,
    val batterName: String? = null,
    val batterEnd: String? = null,
    val bowlerName: String? = null
)

@Entity(
    tableName = "sync_outbox",
    foreignKeys = [
        ForeignKey(
            entity = MatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["matchId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [androidx.room.Index("updatedAt")]
)
data class SyncOutboxEntity(
    @PrimaryKey val matchId: String,
    val revision: Long,
    val updatedAt: Long
)


@Entity(tableName = "organization_sync_links", primaryKeys = ["localId", "organizationType"], indices = [androidx.room.Index("ownerUid")])
data class OrganizationSyncLinkEntity(val localId: String, val organizationType: String, val remoteId: String, val ownerUid: String, val lastSyncedRevision: Long, val linkedAt: Long, val lastSyncedAt: Long?, @androidx.room.ColumnInfo(defaultValue = "0") val remoteVersion: Long = 0L, @androidx.room.ColumnInfo(defaultValue = "0") val syncConflict: Boolean = false, val conflictRemoteVersion: Long? = null)

@Entity(tableName = "organization_sync_outbox", indices = [androidx.room.Index("updatedAt"), androidx.room.Index(value = ["ownerUid", "organizationType"])])
data class OrganizationSyncOutboxEntity(@PrimaryKey val id: String, val localId: String, val organizationType: String, val ownerUid: String, val revision: Long, val updatedAt: Long, @androidx.room.ColumnInfo(defaultValue = "''") val operationToken: String = "")

data class MatchWithData(
    @Embedded val match: MatchEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "matchId"
    )
    val innings: List<InningsEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "matchId"
    )
    val actions: List<MatchActionEntity>
)

data class TeamWithPlayers(
    @Embedded val team: TeamEntity,
    @Relation(parentColumn = "id", entityColumn = "teamId")
    val players: List<PlayerEntity>
)

@Entity(
    tableName = "tournaments",
    indices = [androidx.room.Index(value = ["name"], unique = true)]
)
data class TournamentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long
)


@Entity(tableName = "tournament_fixtures", foreignKeys = [ForeignKey(entity = TournamentEntity::class, parentColumns = ["id"], childColumns = ["tournamentId"], onDelete = ForeignKey.CASCADE)], indices = [androidx.room.Index("tournamentId"), androidx.room.Index(value = ["matchId"], unique = true)])
data class TournamentFixtureEntity(@PrimaryKey val id: String, val tournamentId: String, val round: Int, val matchNumber: Int, val homeTeamId: String, val homeTeamName: String, val awayTeamId: String, val awayTeamName: String, val status: String, val scheduledAtMillis: Long?, val venue: String, val overs: Int, val matchId: String?)

@Entity(
    tableName = "tournament_teams",
    primaryKeys = ["tournamentId", "teamId"],
    foreignKeys = [
        ForeignKey(
            entity = TournamentEntity::class,
            parentColumns = ["id"],
            childColumns = ["tournamentId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TeamEntity::class,
            parentColumns = ["id"],
            childColumns = ["teamId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [androidx.room.Index("teamId")]
)
data class TournamentTeamEntity(
    val tournamentId: String,
    val teamId: String
)

data class TournamentWithTeams(
    @Embedded val tournament: TournamentEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = TournamentTeamEntity::class,
            parentColumn = "tournamentId",
            entityColumn = "teamId"
        )
    )
    val teams: List<TeamEntity>
)

@Dao
interface MatchDao {
    @Query("SELECT id FROM matches WHERE ownerUid IS NULL")
    suspend fun getUnassignedIds(): List<String>

    @androidx.room.Transaction
    @Query("SELECT * FROM matches ORDER BY createdAt DESC")
    suspend fun getAllMatchesWithData(): List<MatchWithData>

    @androidx.room.Transaction
    @Query("SELECT * FROM matches ORDER BY createdAt DESC")
    fun observeMatchesWithData(): Flow<List<MatchWithData>>

    @androidx.room.Transaction
    @Query("SELECT * FROM matches WHERE id = :matchId")
    fun observeMatchWithData(matchId: String): Flow<MatchWithData?>

    @Query("SELECT * FROM matches WHERE id = :matchId")
    suspend fun getMatch(matchId: String): MatchEntity?

    @androidx.room.Transaction
    @Query("SELECT * FROM matches WHERE id = :matchId")
    suspend fun getMatchWithData(matchId: String): MatchWithData?

    @Query("SELECT * FROM innings WHERE matchId = :matchId ORDER BY number")
    suspend fun getInnings(matchId: String): List<InningsEntity>

    @Query("SELECT * FROM match_actions WHERE matchId = :matchId AND inningsNumber = :inningsNumber ORDER BY sequence")
    suspend fun getActions(matchId: String, inningsNumber: Int): List<MatchActionEntity>

    @Insert
    suspend fun insertMatch(match: MatchEntity)

    @androidx.room.Update
    suspend fun updateMatch(match: MatchEntity): Int

    @Insert
    suspend fun insertInnings(innings: InningsEntity)

    @Insert
    suspend fun insertAction(action: MatchActionEntity)

    @Query("DELETE FROM match_actions WHERE matchId = :matchId")
    suspend fun deleteActionsForMatch(matchId: String)

    @Query("DELETE FROM innings WHERE matchId = :matchId")
    suspend fun deleteInningsForMatch(matchId: String)

    @Query("DELETE FROM matches WHERE id = :matchId")
    suspend fun deleteMatch(matchId: String)

    @Query("DELETE FROM match_actions WHERE matchId = :matchId AND inningsNumber = :inningsNumber AND sequence >= :sequence")
    suspend fun deleteActionsFrom(matchId: String, inningsNumber: Int, sequence: Int)

    @Query("UPDATE matches SET currentInningsNumber = :inningsNumber WHERE id = :matchId")
    suspend fun setCurrentInnings(matchId: String, inningsNumber: Int)

    @Query("UPDATE matches SET homeTeamId = :homeId, awayTeamId = :awayId, tournamentId = :leagueId WHERE id = :matchId AND ownerUid = :ownerUid")
    suspend fun updateAssociations(matchId: String, ownerUid: String, homeId: String?, awayId: String?, leagueId: String?): Int

    @Query("UPDATE matches SET ownerUid = :ownerUid WHERE id = :matchId AND ownerUid IS NULL")
    suspend fun claimUnassignedMatch(matchId: String, ownerUid: String): Int
}

@Dao
interface SyncOutboxDao {
    @Query("SELECT EXISTS(SELECT 1 FROM sync_outbox WHERE matchId = :matchId)")
    fun observeMatchPending(matchId: String): Flow<Boolean>

    @Query("SELECT COUNT(*) FROM sync_outbox INNER JOIN matches ON matches.id = sync_outbox.matchId WHERE matches.ownerUid = :ownerUid")
    fun observePendingCount(ownerUid: String): Flow<Int>

    @Query(
        "UPDATE sync_outbox SET revision = revision + 1, updatedAt = :updatedAt " +
            "WHERE matchId = :matchId"
    )
    suspend fun incrementRevision(matchId: String, updatedAt: Long): Int

    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(change: SyncOutboxEntity): Long

    @androidx.room.Transaction
    suspend fun markPending(matchId: String, updatedAt: Long) {
        if (incrementRevision(matchId, updatedAt) == 0) {
            insertIfAbsent(SyncOutboxEntity(matchId, revision = 1, updatedAt))
        }
    }

    @Query(
        "SELECT sync_outbox.* FROM sync_outbox " +
            "INNER JOIN matches ON matches.id = sync_outbox.matchId " +
            "WHERE matches.ownerUid = :accountId " +
            "ORDER BY sync_outbox.updatedAt, sync_outbox.matchId"
    )
    suspend fun getPendingSyncChanges(accountId: String): List<SyncOutboxEntity>

    @Query("DELETE FROM sync_outbox WHERE matchId = :matchId AND revision = :expectedRevision")
    suspend fun acknowledgeSyncedRevision(matchId: String, expectedRevision: Long): Int

    @Query(
        "SELECT EXISTS(" +
            "SELECT 1 FROM sync_outbox " +
            "INNER JOIN matches ON matches.id = sync_outbox.matchId " +
            "WHERE matches.ownerUid = :accountId)"
    )
    suspend fun hasPendingChanges(accountId: String): Boolean
}


@Dao
interface OrganizationSyncDao {
    @Query("SELECT id FROM teams WHERE NOT EXISTS (SELECT 1 FROM organization_sync_links WHERE localId = teams.id AND organizationType = 'TEAM')")
    suspend fun getUnlinkedTeamIds(): List<String>
    @Query("SELECT id FROM tournaments WHERE NOT EXISTS (SELECT 1 FROM organization_sync_links WHERE localId = tournaments.id AND organizationType = 'TOURNAMENT')")
    suspend fun getUnlinkedTournamentIds(): List<String>
    @Query("SELECT COUNT(*) FROM organization_sync_outbox WHERE ownerUid = :ownerUid")
    fun observePendingCount(ownerUid: String): Flow<Int>

    @Query("SELECT * FROM organization_sync_links WHERE localId = :localId AND organizationType = :type LIMIT 1") suspend fun getLink(localId: String, type: String): OrganizationSyncLinkEntity?
    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE) suspend fun upsertLink(link: OrganizationSyncLinkEntity)
    @Query("UPDATE organization_sync_outbox SET revision = revision + 1, updatedAt = :updatedAt, operationToken = :operationToken WHERE id = :id AND ownerUid = :ownerUid") suspend fun incrementRevision(id: String, ownerUid: String, updatedAt: Long, operationToken: String): Int
    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE) suspend fun insertPending(change: OrganizationSyncOutboxEntity): Long
    @androidx.room.Transaction suspend fun markPendingIfLinked(localId: String, type: String, ownerUid: String, updatedAt: Long, operationToken: String): Boolean {
        val link = getLink(localId, type) ?: return false
        if (link.ownerUid != ownerUid) return false
        val id = type + ":" + localId
        if (incrementRevision(id, ownerUid, updatedAt, operationToken) == 0) insertPending(OrganizationSyncOutboxEntity(id, localId, type, ownerUid, 1, updatedAt, operationToken))
        return true
    }
    @androidx.room.Transaction suspend fun queueInitialBackup(localId: String, type: String, ownerUid: String, now: Long, token: String): Boolean {
        val existing = getLink(localId, type)
        require(existing == null || existing.ownerUid == ownerUid) { "This item belongs to another account" }
        if (existing != null) return false
        linkAndMarkPending(OrganizationSyncLinkEntity(
            localId = localId, organizationType = type, remoteId = localId,
            ownerUid = ownerUid, lastSyncedRevision = 0, linkedAt = now, lastSyncedAt = null
        ), token)
        return true
    }

    @androidx.room.Transaction suspend fun linkAndMarkPending(link: OrganizationSyncLinkEntity, operationToken: String) {
        val existing = getLink(link.localId, link.organizationType)
        require(existing == null || existing.ownerUid == link.ownerUid) { "This local organization is already linked to another account" }
        upsertLink(link)
        val id = link.organizationType + ":" + link.localId
        if (incrementRevision(id, link.ownerUid, link.linkedAt, operationToken) == 0) insertPending(OrganizationSyncOutboxEntity(id, link.localId, link.organizationType, link.ownerUid, 1, link.linkedAt, operationToken))
    }
    @Query("SELECT * FROM organization_sync_links WHERE ownerUid = :ownerUid AND syncConflict = 1 ORDER BY localId")
    fun observeConflicts(ownerUid: String): Flow<List<OrganizationSyncLinkEntity>>

    @Query("SELECT localId FROM organization_sync_links WHERE ownerUid = :ownerUid AND organizationType = :type ORDER BY localId")
    fun observeLinkedIds(ownerUid: String, type: String): Flow<List<String>>

    @Query("SELECT pending.* FROM organization_sync_outbox AS pending LEFT JOIN organization_sync_links AS links ON links.localId = pending.localId AND links.organizationType = pending.organizationType AND links.ownerUid = pending.ownerUid WHERE pending.ownerUid = :ownerUid AND COALESCE(links.syncConflict, 0) = 0 ORDER BY pending.updatedAt, pending.id") suspend fun getPending(ownerUid: String): List<OrganizationSyncOutboxEntity>
    @Query("UPDATE organization_sync_links SET syncConflict = 1, conflictRemoteVersion = :remoteVersion WHERE localId = :localId AND organizationType = :type AND ownerUid = :ownerUid") suspend fun markConflict(localId: String, type: String, ownerUid: String, remoteVersion: Long): Int
    @Query("UPDATE organization_sync_links SET remoteVersion = :remoteVersion, syncConflict = 0, conflictRemoteVersion = NULL WHERE localId = :localId AND organizationType = :type AND ownerUid = :ownerUid") suspend fun updateRemoteVersion(localId: String, type: String, ownerUid: String, remoteVersion: Long): Int
    @Query("DELETE FROM organization_sync_outbox WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deletePendingForOrganization(id: String, ownerUid: String): Int

    @androidx.room.Transaction
    suspend fun discardConflictAndPending(localId: String, type: String, ownerUid: String, remoteVersion: Long): Boolean {
        val link = getLink(localId, type) ?: return false
        if (link.ownerUid != ownerUid || !link.syncConflict || link.conflictRemoteVersion != remoteVersion) return false
        deletePendingForOrganization(type + ":" + localId, ownerUid)
        return updateRemoteVersion(localId, type, ownerUid, remoteVersion) == 1
    }

    @Query("DELETE FROM organization_sync_outbox WHERE id = :id AND revision = :revision AND ownerUid = :ownerUid") suspend fun deleteAcknowledged(id: String, revision: Long, ownerUid: String): Int
    @Query("UPDATE organization_sync_links SET lastSyncedRevision = :revision, lastSyncedAt = :syncedAt WHERE localId = :localId AND organizationType = :type AND ownerUid = :ownerUid") suspend fun updateLastSynced(localId: String, type: String, ownerUid: String, revision: Long, syncedAt: Long): Int
    @androidx.room.Transaction suspend fun acknowledge(change: OrganizationSyncOutboxEntity, syncedAt: Long) {
        if (deleteAcknowledged(change.id, change.revision, change.ownerUid) == 1) updateLastSynced(change.localId, change.organizationType, change.ownerUid, change.revision, syncedAt)
    }
}

@Dao
interface TeamDao {
    @androidx.room.Transaction
    @Query("SELECT * FROM teams ORDER BY name COLLATE NOCASE")
    fun observeTeams(): Flow<List<TeamWithPlayers>>

    @Query("SELECT * FROM teams WHERE id = :teamId")
    suspend fun getTeam(teamId: String): TeamEntity?
    @androidx.room.Transaction
    @Query("SELECT * FROM teams WHERE id = :teamId")
    suspend fun getTeamWithPlayers(teamId: String): TeamWithPlayers?

    @Query("SELECT * FROM teams WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findTeamByName(name: String): TeamEntity?

    @Query("SELECT * FROM players WHERE teamId = :teamId AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findPlayerByName(teamId: String, name: String): PlayerEntity?

    @Query("SELECT * FROM players WHERE teamId = :teamId AND id = :playerId")
    suspend fun getPlayer(teamId: String, playerId: String): PlayerEntity?

    @Query("SELECT * FROM players WHERE id = :playerId")
    suspend fun getPlayerById(playerId: String): PlayerEntity?

    @Query("SELECT * FROM players WHERE teamId = :teamId AND jerseyNumber = :jerseyNumber LIMIT 1")
    suspend fun findPlayerByJersey(teamId: String, jerseyNumber: Int): PlayerEntity?

    @Insert
    suspend fun insertTeam(team: TeamEntity)

    @androidx.room.Update
    suspend fun updateTeam(team: TeamEntity): Int

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertPlayers(players: List<PlayerEntity>)

    @Query("DELETE FROM players WHERE teamId = :teamId")
    suspend fun deletePlayersForTeam(teamId: String)

    @Insert
    suspend fun insertPlayer(player: PlayerEntity)

    @Query("DELETE FROM players WHERE id = :playerId")
    suspend fun deletePlayer(playerId: String): Int

    @Query(
        "UPDATE teams SET " +
            "captainId = CASE WHEN captainId = :playerId THEN NULL ELSE captainId END, " +
            "viceCaptainId = CASE WHEN viceCaptainId = :playerId THEN NULL ELSE viceCaptainId END"
    )
    suspend fun clearLeadershipForPlayer(playerId: String)

    @Query("UPDATE teams SET captainId = :playerId WHERE id = :teamId")
    suspend fun setCaptain(teamId: String, playerId: String): Int

    @Query("UPDATE teams SET viceCaptainId = :playerId WHERE id = :teamId")
    suspend fun setViceCaptain(teamId: String, playerId: String): Int
}

@Dao
interface TournamentDao {
    @androidx.room.Transaction
    @Query("SELECT * FROM tournaments ORDER BY createdAt DESC")
    fun observeTournaments(): Flow<List<TournamentWithTeams>>

    @Query("SELECT * FROM tournaments WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findTournamentByName(name: String): TournamentEntity?
    @androidx.room.Transaction
    @Query("SELECT * FROM tournaments WHERE id = :tournamentId")
    suspend fun getTournamentWithTeams(tournamentId: String): TournamentWithTeams?

    @Query("SELECT * FROM teams WHERE id IN (:teamIds)")
    suspend fun getTeams(teamIds: List<String>): List<TeamEntity>

    @Query(
        "SELECT COUNT(*) FROM tournament_teams " +
            "WHERE tournamentId = :tournamentId AND teamId IN (:teamIds)"
    )
    suspend fun countParticipatingTeams(tournamentId: String, teamIds: List<String>): Int

    @Insert
    suspend fun insertTournament(tournament: TournamentEntity)

    @androidx.room.Update
    suspend fun updateTournament(tournament: TournamentEntity): Int

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertTournamentTeams(teams: List<TournamentTeamEntity>)

    @Query("DELETE FROM tournament_teams WHERE tournamentId = :tournamentId")
    suspend fun deleteTournamentTeams(tournamentId: String)

    @Insert
    suspend fun insertTournamentTeams(teams: List<TournamentTeamEntity>)
    @Query("SELECT * FROM tournament_fixtures ORDER BY tournamentId, round, matchNumber")
    fun observeFixtures(): Flow<List<TournamentFixtureEntity>>
    @Query("SELECT tournamentId FROM tournament_fixtures WHERE id = :fixtureId LIMIT 1")
    suspend fun getTournamentIdForFixture(fixtureId: String): String?
    @Query("SELECT * FROM tournament_fixtures WHERE tournamentId = :tournamentId")
    suspend fun getFixtures(tournamentId: String): List<TournamentFixtureEntity>
    @Query("DELETE FROM tournament_fixtures WHERE tournamentId = :tournamentId")
    suspend fun deleteFixtures(tournamentId: String)
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertFixtures(fixtures: List<TournamentFixtureEntity>)
    @Query("UPDATE tournament_fixtures SET status = :status, scheduledAtMillis = :scheduledAtMillis, venue = :venue, overs = :overs WHERE id = :fixtureId")
    suspend fun updateFixture(fixtureId: String, status: String, scheduledAtMillis: Long?, venue: String, overs: Int): Int
    @Query("UPDATE tournament_fixtures SET matchId = :matchId, status = 'LIVE' WHERE id = :fixtureId AND matchId IS NULL")
    suspend fun linkFixtureMatch(fixtureId: String, matchId: String): Int
}

@Database(
    entities = [
        MatchEntity::class,
        InningsEntity::class,
        MatchActionEntity::class,
        TeamEntity::class,
        PlayerEntity::class,
        TournamentEntity::class,
        TournamentTeamEntity::class,
        TournamentFixtureEntity::class,
        SyncOutboxEntity::class,
        OrganizationSyncLinkEntity::class,
        OrganizationSyncOutboxEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class CricketDatabase : RoomDatabase() {
    abstract fun matchDao(): MatchDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun organizationSyncDao(): OrganizationSyncDao
    abstract fun teamDao(): TeamDao
    abstract fun tournamentDao(): TournamentDao
}
