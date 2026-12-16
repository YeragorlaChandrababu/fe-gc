package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.model.PersistedTournamentFixture
import kotlinx.coroutines.flow.Flow

interface TournamentRepository {
    fun observeTournaments(): Flow<List<TournamentProfile>>

    suspend fun createTournament(name: String, teamIds: List<String>): String
    fun observeFixtures(): Flow<List<PersistedTournamentFixture>>
    suspend fun saveFixtures(tournamentId: String, fixtures: List<PersistedTournamentFixture>)
    suspend fun updateFixture(fixture: PersistedTournamentFixture)
    suspend fun linkFixtureMatch(fixtureId: String, matchId: String)
}
