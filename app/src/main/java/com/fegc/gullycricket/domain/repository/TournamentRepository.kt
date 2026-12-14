package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.TournamentProfile
import kotlinx.coroutines.flow.Flow

interface TournamentRepository {
    fun observeTournaments(): Flow<List<TournamentProfile>>

    suspend fun createTournament(name: String, teamIds: List<String>): String
}
