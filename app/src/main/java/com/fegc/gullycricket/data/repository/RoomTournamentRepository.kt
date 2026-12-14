package com.fegc.gullycricket.data.repository

import androidx.room.withTransaction
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.TournamentEntity
import com.fegc.gullycricket.data.local.TournamentTeamEntity
import com.fegc.gullycricket.data.local.TournamentWithTeams
import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.model.TournamentTeam
import com.fegc.gullycricket.domain.repository.TournamentRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomTournamentRepository @Inject constructor(
    private val database: CricketDatabase
) : TournamentRepository {
    private val dao = database.tournamentDao()

    override fun observeTournaments(): Flow<List<TournamentProfile>> =
        dao.observeTournaments().map { tournaments ->
            tournaments.map { it.toProfile() }
        }

    override suspend fun createTournament(name: String, teamIds: List<String>): String {
        val tournamentId = UUID.randomUUID().toString()
        val distinctTeamIds = teamIds.distinct()
        database.withTransaction {
            require(name.isNotBlank()) { "Enter a tournament name" }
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
        }
        return tournamentId
    }

    private fun TournamentWithTeams.toProfile() = TournamentProfile(
        id = tournament.id,
        name = tournament.name,
        teams = teams.map { TournamentTeam(it.id, it.name) }
            .sortedBy { it.name.lowercase() }
    )
}
