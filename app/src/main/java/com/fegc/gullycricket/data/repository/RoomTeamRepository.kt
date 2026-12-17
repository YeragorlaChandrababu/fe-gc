package com.fegc.gullycricket.data.repository

import androidx.room.withTransaction
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.PlayerEntity
import com.fegc.gullycricket.data.local.TeamEntity
import com.fegc.gullycricket.data.local.TeamWithPlayers
import com.fegc.gullycricket.data.sync.MatchSyncScheduler
import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.NewTeam
import com.fegc.gullycricket.domain.model.PlayerProfile
import com.fegc.gullycricket.domain.model.PlayerRole
import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.repository.TeamRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomTeamRepository @Inject constructor(
    private val database: CricketDatabase,
    private val syncScheduler: MatchSyncScheduler
) : TeamRepository {
    private val dao = database.teamDao()

    override fun observeTeams(): Flow<List<TeamProfile>> =
        dao.observeTeams().map { teams -> teams.map { it.toProfile() } }

    override suspend fun createTeam(team: NewTeam): String {
        val id = UUID.randomUUID().toString()
        val accountId = syncScheduler.currentAccountId()
        database.withTransaction {
            require(dao.findTeamByName(team.name.trim()) == null) {
                "A team with that name already exists"
            }
            dao.insertTeam(TeamEntity(
                id = id, name = team.name.trim(), location = team.location.trim(),
                colorHex = team.colorHex.uppercase(), captainId = null,
                viceCaptainId = null, createdAt = System.currentTimeMillis()
            ))
            if (accountId != null) {
                database.organizationSyncDao().queueInitialBackup(id, "TEAM", accountId, System.currentTimeMillis(), UUID.randomUUID().toString())
            }
        }
        if (accountId != null) syncScheduler.enqueueOrganizationsForCurrentAccount()
        return id
    }

    override suspend fun addPlayer(player: NewPlayer): String {
        val id = UUID.randomUUID().toString()
        val teamId = player.teamId.trim()
        var enqueue = false
        database.withTransaction {
            requireNotNull(dao.getTeam(teamId)) { "Team was not found" }
            require(dao.findPlayerByName(teamId, player.name.trim()) == null) {
                "A player with that name is already on this team"
            }
            player.jerseyNumber?.let { jersey ->
                require(dao.findPlayerByJersey(teamId, jersey) == null) {
                    "That jersey number is already in use"
                }
            }
            dao.insertPlayer(PlayerEntity(
                id = id, teamId = teamId, name = player.name.trim(),
                nickname = player.nickname.trim(), jerseyNumber = player.jerseyNumber,
                battingStyle = player.battingStyle.trim(), bowlingStyle = player.bowlingStyle.trim(),
                role = player.role.name
            ))
            enqueue = markTeamPending(teamId)
        }
        if (enqueue) syncScheduler.enqueueOrganizationsForCurrentAccount()
        return id
    }

    override suspend fun removePlayer(playerId: String) {
        var enqueue = false
        database.withTransaction {
            val player = requireNotNull(dao.getPlayerById(playerId)) { "Player was not found" }
            dao.clearLeadershipForPlayer(playerId)
            require(dao.deletePlayer(playerId) == 1) { "Player was not found" }
            enqueue = markTeamPending(player.teamId)
        }
        if (enqueue) syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    override suspend fun setCaptain(teamId: String, playerId: String) {
        var enqueue = false
        database.withTransaction {
            val team = requireNotNull(dao.getTeam(teamId)) { "Team was not found" }
            require(team.viceCaptainId != playerId) { "Captain and vice-captain must differ" }
            requireNotNull(dao.getPlayer(teamId, playerId)) { "Player is not on this team" }
            require(dao.setCaptain(teamId, playerId) == 1) { "Could not update team captain" }
            enqueue = markTeamPending(teamId)
        }
        if (enqueue) syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    override suspend fun setViceCaptain(teamId: String, playerId: String) {
        var enqueue = false
        database.withTransaction {
            val team = requireNotNull(dao.getTeam(teamId)) { "Team was not found" }
            require(team.captainId != playerId) { "Captain and vice-captain must differ" }
            requireNotNull(dao.getPlayer(teamId, playerId)) { "Player is not on this team" }
            require(dao.setViceCaptain(teamId, playerId) == 1) {
                "Could not update team vice-captain"
            }
            enqueue = markTeamPending(teamId)
        }
        if (enqueue) syncScheduler.enqueueOrganizationsForCurrentAccount()
    }

    private suspend fun markTeamPending(teamId: String): Boolean {
        val syncDao = database.organizationSyncDao()
        val link = syncDao.getLink(teamId, "TEAM") ?: return false
        val accountId = syncScheduler.currentAccountId()
        require(accountId == link.ownerUid) {
            "Sign in with the account that owns this cloud-linked team before editing it"
        }
        return syncDao.markPendingIfLinked(
            localId = teamId, type = "TEAM", ownerUid = link.ownerUid,
            updatedAt = System.currentTimeMillis(), operationToken = UUID.randomUUID().toString()
        )
    }

    private fun TeamWithPlayers.toProfile() = TeamProfile(
        id = team.id, name = team.name, location = team.location,
        colorHex = team.colorHex, captainId = team.captainId,
        viceCaptainId = team.viceCaptainId,
        players = players.map { player ->
            PlayerProfile(
                id = player.id, name = player.name, nickname = player.nickname,
                jerseyNumber = player.jerseyNumber, battingStyle = player.battingStyle,
                bowlingStyle = player.bowlingStyle, role = PlayerRole.valueOf(player.role)
            )
        }
    )
}
