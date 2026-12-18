package com.fegc.gullycricket.data.repository

import androidx.room.withTransaction
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.TournamentEntity
import com.fegc.gullycricket.data.local.TournamentTeamEntity
import com.fegc.gullycricket.data.local.TournamentWithTeams
import com.fegc.gullycricket.data.local.TournamentFixtureEntity
import com.fegc.gullycricket.domain.model.PersistedTournamentFixture
import com.fegc.gullycricket.domain.model.TournamentFixtureStatus
import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.model.TournamentTeam
import com.fegc.gullycricket.domain.repository.TournamentRepository
import com.fegc.gullycricket.data.sync.MatchSyncScheduler
import com.google.firebase.auth.FirebaseAuth
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomTournamentRepository @Inject constructor(
    private val database: CricketDatabase,
    private val auth: FirebaseAuth,
    private val syncScheduler: MatchSyncScheduler
) : TournamentRepository {
    private val dao = database.tournamentDao()

    override fun observeTournaments(): Flow<List<TournamentProfile>> =
        dao.observeTournaments().map { tournaments ->
            tournaments.map { it.toProfile() }
        }

    override suspend fun createTournament(name: String, teamIds: List<String>): String {
        val tournamentId = UUID.randomUUID().toString()
        val distinctTeamIds = teamIds.distinct()
        val accountId = syncScheduler.currentAccountId()
        database.withTransaction {
            require(name.isNotBlank() && name.trim().length <= 60) {
                "Enter a tournament name of 1 to 60 characters"
            }
            require(dao.findTournamentByName(name.trim()) == null) {
                "A tournament with that name already exists"
            }
            require(distinctTeamIds.size >= 2) { "Select at least two different teams" }
            val teams = dao.getTeams(distinctTeamIds)
            require(teams.size == distinctTeamIds.size) { "One or more selected teams were not found" }
            dao.insertTournament(
                TournamentEntity(
                    id = tournamentId,
                    name = name.trim(),
                    createdAt = System.currentTimeMillis()
                )
            )
            dao.insertTournamentTeams(
                distinctTeamIds.map { TournamentTeamEntity(tournamentId, it) }
            )
            if (accountId != null) {
                val syncDao = database.organizationSyncDao()
                // Explicitly selected teams are dependencies of this league backup.
                distinctTeamIds.forEach { teamId ->
                    syncDao.queueInitialBackup(teamId, "TEAM", accountId, System.currentTimeMillis(), UUID.randomUUID().toString())
                }
                syncDao.queueInitialBackup(tournamentId, "TOURNAMENT", accountId, System.currentTimeMillis(), UUID.randomUUID().toString())
            }
        }
        if (accountId != null) syncScheduler.enqueueOrganizationsForCurrentAccount()
        return tournamentId
    }

    override fun observeFixtures(): Flow<List<PersistedTournamentFixture>> = dao.observeFixtures().map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveFixtures(tournamentId: String, fixtures: List<PersistedTournamentFixture>) {
        database.withTransaction {
            require(dao.getTournamentWithTeams(tournamentId) != null) { "Tournament not found" }
            require(fixtures.all { it.tournamentId == tournamentId }) { "Fixture tournament mismatch" }
            require(fixtures.map { it.id }.distinct().size == fixtures.size) { "Duplicate fixture IDs" }
            val existing = dao.getFixtures(tournamentId).filter { it.matchId != null }
            require(existing.all { saved ->
                fixtures.any { next ->
                    next.id == saved.id &&
                        next.homeTeam.id == saved.homeTeamId &&
                        next.awayTeam.id == saved.awayTeamId &&
                        next.matchId == saved.matchId
                }
            }) { "A fixture linked to a match cannot be removed or reassigned" }
            dao.deleteFixtures(tournamentId)
            dao.upsertFixtures(fixtures.map { it.toEntity() })
            markLeaguePending(tournamentId)
        }
        syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    override suspend fun updateFixture(fixture: PersistedTournamentFixture) {
        require(fixture.overs in 1..50) { "Overs must be between 1 and 50" }
        require(fixture.venue.length <= 120) { "Venue must be 120 characters or fewer" }
        database.withTransaction {
            val tournamentId = requireNotNull(dao.getTournamentIdForFixture(fixture.id)) { "Fixture no longer exists" }
            require(tournamentId == fixture.tournamentId) { "Fixture tournament mismatch" }
            require(dao.updateFixture(fixture.id, fixture.status.name, fixture.scheduledAtMillis, fixture.venue.trim(), fixture.overs) == 1) { "Fixture no longer exists" }
            markLeaguePending(tournamentId)
        }
        syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    override suspend fun linkFixtureMatch(fixtureId: String, matchId: String) {
        database.withTransaction {
            val tournamentId = requireNotNull(dao.getTournamentIdForFixture(fixtureId)) { "Fixture no longer exists" }
            require(dao.linkFixtureMatch(fixtureId, matchId) == 1) { "Fixture already has a match or no longer exists" }
            markLeaguePending(tournamentId)
        }
        syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    private suspend fun markLeaguePending(tournamentId: String) {
        val syncDao = database.organizationSyncDao()
        val link = syncDao.getLink(tournamentId, "TOURNAMENT")
        if (link == null) {
            val accountId = auth.currentUser?.uid ?: return
            val tournament = requireNotNull(dao.getTournamentWithTeams(tournamentId))
            val now = System.currentTimeMillis()
            // Older guest leagues may not have a link yet. Queue their owned
            // dependencies and current fixture snapshot together.
            tournament.teams.forEach { team ->
                syncDao.queueInitialBackup(team.id, "TEAM", accountId, now, UUID.randomUUID().toString())
            }
            syncDao.queueInitialBackup(tournamentId, "TOURNAMENT", accountId, now, UUID.randomUUID().toString())
            return
        }
        require(auth.currentUser?.uid == link.ownerUid) { "Sign in with the account that owns this league before editing it" }
        check(syncDao.markPendingIfLinked(tournamentId, "TOURNAMENT", link.ownerUid,
            System.currentTimeMillis(), UUID.randomUUID().toString()))
    }

    private fun TournamentFixtureEntity.toDomain() = PersistedTournamentFixture(
        id, tournamentId, round, matchNumber, TournamentTeam(homeTeamId, homeTeamName),
        TournamentTeam(awayTeamId, awayTeamName),
        runCatching { TournamentFixtureStatus.valueOf(status) }.getOrDefault(TournamentFixtureStatus.SCHEDULED),
        scheduledAtMillis, venue, overs, matchId
    )
    private fun PersistedTournamentFixture.toEntity() = TournamentFixtureEntity(
        id, tournamentId, round, matchNumber, homeTeam.id, homeTeam.name,
        awayTeam.id, awayTeam.name, status.name, scheduledAtMillis, venue, overs, matchId
    )

    private fun TournamentWithTeams.toProfile() = TournamentProfile(
        id = tournament.id,
        name = tournament.name,
        teams = teams.map { TournamentTeam(it.id, it.name) }
            .sortedBy { it.name.lowercase() }
    )
}
