package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.PublicMatch
import com.fegc.gullycricket.domain.model.PublicTournament
import com.fegc.gullycricket.domain.model.TournamentTable
import kotlinx.coroutines.flow.Flow

interface PublicContentRepository {
    suspend fun publishMatch(matchId: String)

    suspend fun makeMatchPrivate(matchId: String)

    fun observePublicMatches(): Flow<List<PublicMatch>>

    fun observeSharedMatches(userId: String): Flow<List<PublicMatch>>

    suspend fun observeSharedMatchRecipients(): Map<String, List<String>>

    suspend fun shareMatchWithUser(matchId: String, userId: String)

    suspend fun revokeMatchAccess(matchId: String, userId: String)

    suspend fun updateLiveMatch(matchId: String)

    suspend fun publishTournament(table: TournamentTable)

    suspend fun makeTournamentPrivate(tournamentId: String)

    suspend fun observePublicTournaments(): List<PublicTournament>
}
