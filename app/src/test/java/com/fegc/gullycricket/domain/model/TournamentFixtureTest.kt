package com.fegc.gullycricket.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TournamentFixtureTest {
    @Test
    fun evenTeamCountSchedulesEveryPairExactlyOnce() {
        val teams = (1..4).map { TournamentTeam("t$it", "Team $it") }
        val fixtures = generateRoundRobinFixtures(teams)

        assertEquals(6, fixtures.size)
        assertEquals(3, fixtures.map { it.round }.distinct().size)
        val pairs = fixtures.map { setOf(it.homeTeam.id, it.awayTeam.id) }
        assertEquals(6, pairs.distinct().size)
        assertTrue(fixtures.all { it.homeTeam.id != it.awayTeam.id })
    }

    @Test
    fun oddTeamCountCreatesCorrectNumberOfMatchesAndRounds() {
        val teams = (1..5).map { TournamentTeam("t$it", "Team $it") }
        val fixtures = generateRoundRobinFixtures(teams)

        assertEquals(10, fixtures.size)
        assertEquals(5, fixtures.map { it.round }.distinct().size)
        assertEquals(2, fixtures.groupBy { it.round }.values.first().size)
    }

    @Test
    fun rejectsDuplicateTeamIds() {
        val teams = listOf(TournamentTeam("same", "One"), TournamentTeam("same", "Two"))
        try {
            generateRoundRobinFixtures(teams)
            throw AssertionError("Expected duplicate team IDs to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("only appear once"))
        }
    }
}


class DoubleRoundRobinFixtureTest {
    @Test
    fun everyPairPlaysTwiceWithReversedHomeAndAway() {
        val teams = (1..4).map { TournamentTeam("t$it", "Team $it") }
        val fixtures = generateDoubleRoundRobinFixtures(teams)
        assertEquals(12, fixtures.size)
        assertEquals(6, fixtures.map { it.round }.distinct().size)
        val pairCounts = fixtures.groupingBy {
            listOf(it.homeTeam.id, it.awayTeam.id).sorted().joinToString("|")
        }.eachCount()
        assertEquals(6, pairCounts.size)
        assertTrue(pairCounts.values.all { it == 2 })
        fixtures.take(6).forEach { firstLeg ->
            assertTrue(fixtures.drop(6).any { secondLeg ->
                secondLeg.homeTeam.id == firstLeg.awayTeam.id &&
                    secondLeg.awayTeam.id == firstLeg.homeTeam.id
            })
        }
    }

    @Test
    fun oddTeamCountProducesTwoCompleteLegs() {
        val teams = (1..5).map { TournamentTeam("t$it", "Team $it") }
        val fixtures = generateDoubleRoundRobinFixtures(teams)
        assertEquals(20, fixtures.size)
        assertEquals(10, fixtures.map { it.round }.distinct().size)
    }
}

class SharedKnockoutFixtureResolutionTest {
    private val alpha = TournamentTeam("alpha", "Alpha")
    private val beta = TournamentTeam("beta", "Beta")
    private val winnerOfOne = TournamentTeam("winner-of:1", "Winner of Match #1")
    private val winnerOfTwo = TournamentTeam("winner-of:2", "Winner of Match #2")

    @Test
    fun completedWinnerAdvancesButTiedMatchRemainsUnresolved() {
        val fixtures = listOf(
            PersistedTournamentFixture(
                id = "f1", tournamentId = "cup", round = 1, matchNumber = 1,
                homeTeam = alpha, awayTeam = beta, matchId = "m1"
            ),
            PersistedTournamentFixture(
                id = "f2", tournamentId = "cup", round = 2, matchNumber = 3,
                homeTeam = winnerOfOne, awayTeam = winnerOfTwo
            ),
            PersistedTournamentFixture(
                id = "f3", tournamentId = "cup", round = 1, matchNumber = 2,
                homeTeam = beta, awayTeam = alpha, matchId = "m2"
            )
        )
        val summaries = listOf(
            PublicMatch(
                id = "m1", ownerId = "owner", homeTeam = "Alpha", awayTeam = "Beta",
                venue = "", inningsScores = emptyList(), status = "Completed",
                result = "Alpha won by 4 runs", updatedAt = 1L, winnerName = " Alpha "
            ),
            PublicMatch(
                id = "m2", ownerId = "owner", homeTeam = "Beta", awayTeam = "Alpha",
                venue = "", inningsScores = emptyList(), status = "COMPLETED",
                result = "Match tied", updatedAt = 2L
            )
        )

        val resolved = resolveSharedKnockoutFixtureParticipants(fixtures, summaries)
            .first { it.id == "f2" }

        assertEquals(alpha, resolved.homeTeam)
        assertEquals(winnerOfTwo, resolved.awayTeam)
    }

    @Test
    fun cancelledMatchCannotAdvanceEvenIfItContainsStaleWinnerMetadata() {
        val fixture = PersistedTournamentFixture(
            id = "f1", tournamentId = "cup", round = 1, matchNumber = 1,
            homeTeam = alpha, awayTeam = beta, matchId = "m1"
        )
        val nextFixture = PersistedTournamentFixture(
            id = "f2", tournamentId = "cup", round = 2, matchNumber = 2,
            homeTeam = winnerOfOne, awayTeam = beta
        )
        val cancelledSummary = PublicMatch(
            id = "m1", ownerId = "owner", homeTeam = "Alpha", awayTeam = "Beta",
            venue = "", inningsScores = emptyList(), status = "CANCELLED",
            result = "Alpha won by 4 runs", updatedAt = 1L, winnerName = "Alpha"
        )

        val resolved = resolveSharedKnockoutFixtureParticipants(
            listOf(fixture, nextFixture),
            listOf(cancelledSummary)
        ).first { it.id == "f2" }

        assertEquals(winnerOfOne, resolved.homeTeam)
    }

    @Test
    fun unknownWinnerDoesNotAdvanceEitherParticipant() {
        val fixture = PersistedTournamentFixture(
            id = "f1", tournamentId = "cup", round = 1, matchNumber = 1,
            homeTeam = alpha, awayTeam = beta, matchId = "m1"
        )
        val nextFixture = PersistedTournamentFixture(
            id = "f2", tournamentId = "cup", round = 2, matchNumber = 2,
            homeTeam = winnerOfOne, awayTeam = beta
        )
        val summary = PublicMatch(
            id = "m1", ownerId = "owner", homeTeam = "Alpha", awayTeam = "Beta",
            venue = "", inningsScores = emptyList(), status = "COMPLETED",
            result = "Unknown team won by 2 runs", updatedAt = 1L,
            winnerName = "Unknown team"
        )

        val resolved = resolveSharedKnockoutFixtureParticipants(
            listOf(fixture, nextFixture),
            listOf(summary)
        ).first { it.id == "f2" }

        assertEquals(winnerOfOne, resolved.homeTeam)
    }
}

class SharedTournamentFixtureLifecycleTest {
    private val alpha = TournamentTeam("alpha", "Alpha")
    private val beta = TournamentTeam("beta", "Beta")
    private val scheduled = PersistedTournamentFixture(
        id = "fixture-1", tournamentId = "cup", round = 1, matchNumber = 1,
        homeTeam = alpha, awayTeam = beta
    )

    @Test
    fun organizerCanCancelAndRescheduleAnUnlinkedFixture() {
        validateSharedTournamentFixtureUpdate(
            scheduled,
            scheduled.copy(status = TournamentFixtureStatus.CANCELLED)
        )
        validateSharedTournamentFixtureUpdate(
            scheduled.copy(status = TournamentFixtureStatus.CANCELLED),
            scheduled
        )
    }

    @Test
    fun organizerCannotManuallyMarkUnlinkedFixtureLiveOrCompleted() {
        listOf(TournamentFixtureStatus.LIVE, TournamentFixtureStatus.COMPLETED).forEach { status ->
            try {
                validateSharedTournamentFixtureUpdate(scheduled, scheduled.copy(status = status))
                throw AssertionError("Expected $status to be rejected")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message.orEmpty().contains("scheduled or cancelled"))
            }
        }
    }

    @Test
    fun linkedFixtureCannotBeEditedEvenWhenStatusIsUnchanged() {
        val linked = scheduled.copy(matchId = "match-1", status = TournamentFixtureStatus.LIVE)
        try {
            validateSharedTournamentFixtureUpdate(linked, linked.copy(venue = "New venue"))
            throw AssertionError("Expected linked fixture edit to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("linked to a match"))
        }
    }

    @Test
    fun cancelledFixtureCannotBeReassignedDuringReschedule() {
        val cancelled = scheduled.copy(status = TournamentFixtureStatus.CANCELLED)
        try {
            validateSharedTournamentFixtureUpdate(
                cancelled,
                cancelled.copy(homeTeam = TournamentTeam("gamma", "Gamma"), status = TournamentFixtureStatus.SCHEDULED)
            )
            throw AssertionError("Expected participant reassignment to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("original participants"))
        }
    }
}

