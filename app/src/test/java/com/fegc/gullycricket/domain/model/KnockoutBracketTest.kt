package com.fegc.gullycricket.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KnockoutBracketTest {
    @Test
    fun fourTeamsProduceSemifinalsAndFinalWithSeededPairings() {
        val teams = teams(4)
        val rounds = generateKnockoutBracket(teams)

        assertEquals(2, rounds.size)
        assertEquals(2, rounds[0].size)
        assertEquals(1, rounds[1].size)
        assertEquals(teams[0], (rounds[0][0].home as KnockoutEntrant.Team).team)
        assertEquals(teams[3], (rounds[0][0].away as KnockoutEntrant.Team).team)
        assertEquals(KnockoutEntrant.WinnerOf(rounds[0][0].matchNumber), rounds[1][0].home)
    }

    @Test
    fun fiveTeamsAutomaticallyAdvanceThreeByesAndCreateCorrectLaterRounds() {
        val teams = teams(5)
        val rounds = generateKnockoutBracket(teams)

        assertEquals(3, rounds.size)
        assertEquals(1, rounds[0].size)
        assertEquals(2, rounds[1].size)
        assertEquals(1, rounds[2].size)
        assertEquals(KnockoutEntrant.Team(teams[0]), rounds[1][0].home)
        assertEquals(KnockoutEntrant.Team(teams[1]), rounds[1][1].home)
        assertEquals(KnockoutEntrant.Team(teams[2]), rounds[1][1].away)
        assertEquals(
            KnockoutEntrant.WinnerOf(rounds[1][0].matchNumber),
            rounds[2][0].home
        )
    }

    @Test
    fun knockoutFixturesRepresentFutureRoundSlotsAndDoNotAllowThemToBeStarted() {
        val teams = teams(4)
        val fixtures = generateKnockoutTournamentFixtures(teams)

        assertEquals(3, fixtures.size)
        assertEquals(2, fixtures.count { it.round == 1 })
        val final = fixtures.single { it.round == 2 }
        assertTrue(final.homeTeam.isKnockoutPlaceholder())
        assertTrue(final.awayTeam.isKnockoutPlaceholder())
        assertEquals("winner-of:1", final.homeTeam.id)
    }

    @Test
    fun resolvesLaterRoundSlotsOnlyWhenAConfirmedWinnerExists() {
        val teams = teams(4)
        val fixtures = generateKnockoutTournamentFixtures(teams)
        val final = fixtures.single { it.round == 2 }
        val resolved = resolveKnockoutFixtureParticipants(
            fixtures,
            mapOf(1 to teams[3])
        ).single { it.round == 2 }

        assertEquals(teams[3], resolved.homeTeam)
        assertTrue(resolved.awayTeam.isKnockoutPlaceholder())
        assertEquals(final.awayTeam.id, resolved.awayTeam.id)
    }

    @Test
    fun resolvesBothFinalistsFromConfirmedSemifinalWinners() {
        val teams = teams(4)
        val fixtures = generateKnockoutTournamentFixtures(teams)
        val resolved = resolveKnockoutFixtureParticipants(
            fixtures,
            mapOf(1 to teams[3], 2 to teams[2])
        ).single { it.round == 2 }

        assertEquals(teams[3], resolved.homeTeam)
        assertEquals(teams[2], resolved.awayTeam)
        assertTrue(!resolved.homeTeam.isKnockoutPlaceholder())
        assertTrue(!resolved.awayTeam.isKnockoutPlaceholder())
    }

    @Test
    fun rejectsDuplicateTeamIds() {
        val duplicate = listOf(TournamentTeam("x", "One"), TournamentTeam("x", "Two"))
        try {
            generateKnockoutBracket(duplicate)
            throw AssertionError("Expected duplicate IDs to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("only appear once"))
        }
    }

    @Test
    fun rejectsLessThanTwoTeams() {
        try {
            generateKnockoutBracket(listOf(TournamentTeam("x", "One")))
            throw AssertionError("Expected a minimum of two teams")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("at least two"))
        }
    }

    private fun teams(count: Int) =
        (1..count).map { TournamentTeam("team-$it", "Team $it") }
}
