package com.fegc.gullycricket.domain.repository

import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.NewMatch
import com.fegc.gullycricket.domain.scoring.InningsAction
import kotlinx.coroutines.flow.Flow

interface MatchRepository {
    fun observeMatches(): Flow<List<MatchSession>>

    fun observeMatch(matchId: String): Flow<MatchSession?>

    // Null means the implementation has not exposed a local backup queue.
    fun observeMatchBackupPending(matchId: String): Flow<Boolean?> = kotlinx.coroutines.flow.flowOf(null)

    suspend fun createMatch(match: NewMatch): String

    suspend fun claimUnassignedMatch(matchId: String)

    suspend fun recordAction(matchId: String, action: InningsAction)

    suspend fun undoLastAction(matchId: String)

    suspend fun startSecondInnings(
        matchId: String,
        striker: String,
        nonStriker: String,
        openingBowler: String
    )
}
