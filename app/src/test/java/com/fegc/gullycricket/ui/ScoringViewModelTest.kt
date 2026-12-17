package com.fegc.gullycricket.ui

import androidx.lifecycle.viewModelScope
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.NewMatch
import com.fegc.gullycricket.domain.repository.MatchRepository
import com.fegc.gullycricket.domain.scoring.InningsAction
import com.fegc.gullycricket.domain.usecase.CreateMatchUseCase
import com.fegc.gullycricket.domain.usecase.RecordMatchActionUseCase
import com.fegc.gullycricket.domain.usecase.StartSecondInningsUseCase
import com.fegc.gullycricket.domain.usecase.UndoLastBallUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ScoringViewModelTest {
    @Test
    fun startSecondInnings_callsRepositoryExactlyOnceAndOnlyThenNotifiesSuccess() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = RecordingMatchRepository()
        val viewModel = viewModel(repository)
        try {
            var callbacks = 0
            viewModel.startSecondInnings("match-1", " Batter A ", " Batter B ", " Bowler C ") {
                assertEquals(1, repository.starts.size)
                callbacks++
            }
            // A second tap before the coroutine runs must not start another innings.
            viewModel.startSecondInnings("match-1", "Batter A", "Batter B", "Bowler C") { callbacks++ }
            assertTrue(viewModel.isBusy.value)
            advanceUntilIdle()
            assertEquals(listOf(listOf("match-1", "Batter A", "Batter B", "Bowler C")), repository.starts)
            assertEquals(1, callbacks)
            assertFalse(viewModel.isBusy.value)
            assertNull(viewModel.error.value)
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun startSecondInnings_rejectionDoesNotReportSuccessAndAllowsRetry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = RecordingMatchRepository()
        val viewModel = viewModel(repository)
        try {
            var callbacks = 0
            viewModel.startSecondInnings("match-1", "Batter A", " batter a ", "Bowler C") { callbacks++ }
            advanceUntilIdle()
            assertTrue(repository.starts.isEmpty())
            assertEquals(0, callbacks)
            assertFalse(viewModel.isBusy.value)
            assertEquals("The opening batters must be different", viewModel.error.value)

            viewModel.startSecondInnings("match-1", "Batter A", "Batter B", "Bowler C") { callbacks++ }
            advanceUntilIdle()
            assertEquals(1, repository.starts.size)
            assertEquals(1, callbacks)
            assertNull(viewModel.error.value)
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun viewModel(repository: MatchRepository) = ScoringViewModel(
        repository,
        CreateMatchUseCase(repository),
        RecordMatchActionUseCase(repository),
        StartSecondInningsUseCase(repository),
        UndoLastBallUseCase(repository)
    )

    private class RecordingMatchRepository : MatchRepository {
        val starts = mutableListOf<List<String>>()
        override fun observeMatches(): Flow<List<MatchSession>> = flowOf(emptyList())
        override fun observeMatch(matchId: String): Flow<MatchSession?> = flowOf(null)
        override suspend fun createMatch(match: NewMatch): String = error("Not used")
        override suspend fun claimUnassignedMatch(matchId: String) = Unit
        override suspend fun recordAction(matchId: String, action: InningsAction) = Unit
        override suspend fun undoLastAction(matchId: String) = Unit
        override suspend fun startSecondInnings(matchId: String, striker: String, nonStriker: String, openingBowler: String) {
            starts += listOf(matchId, striker, nonStriker, openingBowler)
        }
    }
}
