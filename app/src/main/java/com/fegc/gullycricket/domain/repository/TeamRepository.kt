package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.NewTeam
import com.fegc.gullycricket.domain.model.TeamProfile
import kotlinx.coroutines.flow.Flow

interface TeamRepository {
    fun observeTeams(): Flow<List<TeamProfile>>

    suspend fun createTeam(team: NewTeam): String

    suspend fun addPlayer(player: NewPlayer): String

    suspend fun removePlayer(playerId: String)

    suspend fun setCaptain(teamId: String, playerId: String)

    suspend fun setViceCaptain(teamId: String, playerId: String)
}
