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
