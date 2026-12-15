package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.NewMatch
import com.fegc.gullycricket.domain.repository.MatchRepository
import com.fegc.gullycricket.domain.scoring.InningsAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StartSecondInningsUseCaseTest {
    @Test
    fun trimsOpeningPlayersBeforeStartingTheChase() = runBlocking {
        val repository = RecordingMatchRepository()

        StartSecondInningsUseCase(repository).invoke(
            matchId = "match-1",
            striker = "  Alex ",
            nonStriker = " Sam  ",
            openingBowler = "  Chris "
        )

        assertEquals(listOf("match-1", "Alex", "Sam", "Chris"), repository.startedWith)
    }

    @Test
    fun rejectsDuplicateOpeningBattersAfterTrimming() {
        val repository = RecordingMatchRepository()

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                StartSecondInningsUseCase(repository).invoke(
                    matchId = "match-1",
                    striker = " Alex ",
                    nonStriker = "alex",
                    openingBowler = "Chris"
                )
            }
        }
        assertEquals(null, repository.startedWith)
    }
}

private class RecordingMatchRepository : MatchRepository {
    var startedWith: List<String>? = null

    override fun observeMatches(): Flow<List<MatchSession>> = emptyFlow()

    override fun observeMatch(matchId: String): Flow<MatchSession?> = emptyFlow()

    override suspend fun createMatch(match: NewMatch): String = error("Not used")

    override suspend fun claimUnassignedMatch(matchId: String) {
        error("Not used")
    }

    override suspend fun recordAction(matchId: String, action: InningsAction) {
        error("Not used")
    }

    override suspend fun undoLastAction(matchId: String) {
        error("Not used")
    }

    override suspend fun startSecondInnings(
        matchId: String,
        striker: String,
        nonStriker: String,
        openingBowler: String
    ) {
        startedWith = listOf(matchId, striker, nonStriker, openingBowler)
    }
}
