package com.fegc.gullycricket.domain.model

import com.fegc.gullycricket.domain.scoring.InningsState
import org.junit.Assert.assertEquals
import org.junit.Test

class TournamentStandingsTest {
    @Test
    fun standingsAwardTwoForWinsAndOneForTiesAndCalculateNetRunRate() {
        val tournament = TournamentProfile(
            id = "cup",
            name = "Street Cup",
            teams = listOf(
                TournamentTeam("a", "Warriors"),
                TournamentTeam("b", "Titans")
            )
        )
        val matches = listOf(
            completedMatch(
                id = "1",
                firstBatting = "Warriors",
                firstRuns = 80,
                secondRuns = 70,
                result = MatchResult.WonByRuns("Warriors", 10)
            ),
            completedMatch(
                id = "2",
                firstBatting = "Titans",
                firstRuns = 80,
                secondRuns = 80,
                result = MatchResult.Tied
            )
        )

        val standings = calculateTournamentStandings(tournament, matches)

        assertEquals("Warriors", standings[0].team.name)
        assertEquals(2, standings[0].played)
        assertEquals(1, standings[0].won)
        assertEquals(1, standings[0].tied)
        assertEquals(3, standings[0].points)
        assertEquals(2.5, standings[0].netRunRate, 0.001)
        assertEquals(1, standings[1].points)
        assertEquals(-2.5, standings[1].netRunRate, 0.001)
    }

    @Test
    fun winnerPointsAreAwardedWhenResultTeamNameDiffersOnlyByCase() {
        val tournament = TournamentProfile(
            id = "cup",
            name = "Street Cup",
            teams = listOf(
                TournamentTeam("a", "Warriors"),
                TournamentTeam("b", "Titans")
            )
        )
        val match = completedMatch(
            id = "case-insensitive",
            firstBatting = "Warriors",
            firstRuns = 80,
            secondRuns = 60,
            result = MatchResult.WonByRuns(" warriors ", 20)
        )

        val standings = calculateTournamentStandings(tournament, listOf(match))
            .associateBy { it.team.id }

        assertEquals(2, standings.getValue("a").points)
        assertEquals(1, standings.getValue("a").won)
        assertEquals(0, standings.getValue("b").points)
        assertEquals(1, standings.getValue("b").lost)
    }

    private fun completedMatch(
        id: String,
        firstBatting: String,
        firstRuns: Int,
        secondRuns: Int,
        result: MatchResult
    ): MatchSession {
        val firstInnings = InningsState(runs = firstRuns, legalBalls = 12)
        val secondInnings = InningsState(runs = secondRuns, legalBalls = 12)
        val secondBatting = if (firstBatting == "Warriors") "Titans" else "Warriors"
        return MatchSession(
            id = id,
            homeTeam = "Warriors",
            awayTeam = "Titans",
            oversLimit = 2,
            wicketLimit = 10,
            venue = "",
            ballType = BallType.TENNIS,
            createdAt = id.hashCode().toLong(),
            status = MatchStatus.COMPLETED,
            homeTeamId = "a",
            awayTeamId = "b",
            tournamentId = "cup",
            tossWinner = firstBatting,
            tossDecision = TossDecision.BAT,
            battingTeam = secondBatting,
            currentInningsNumber = 2,
            firstBattingTeam = firstBatting,
            secondBattingTeam = secondBatting,
            innings = secondInnings,
            firstInnings = firstInnings,
            secondInnings = secondInnings,
            target = firstRuns + 1,
            result = result
        )
    }

    @Test
    fun renamedTeamRetainsWinsAndNetRunRateAndDuplicatesAreNotCounted() {
        val tournament = TournamentProfile("cup", "Cup", listOf(TournamentTeam("a", "New Warriors"), TournamentTeam("b", "Titans")))
        val match = completedMatch("rename", "Warriors", 80, 60, MatchResult.WonByRuns("Warriors", 20))
        val rows = calculateTournamentStandings(tournament, listOf(match, match)).associateBy { it.team.id }
        assertEquals(1, rows.getValue("a").played)
        assertEquals(2, rows.getValue("a").points)
        assertEquals(10.0, rows.getValue("a").netRunRate, 0.001)
        assertEquals(-10.0, rows.getValue("b").netRunRate, 0.001)
    }

    @Test
    fun allOutUsesFullQuotaWhileSuccessfulChaseUsesActualLegalBalls() {
        val tournament = TournamentProfile("cup", "Cup", listOf(TournamentTeam("a", "Warriors"), TournamentTeam("b", "Titans")))
        val base = completedMatch("all-out", "Warriors", 40, 41, MatchResult.WonByWickets("Titans", 8))
        val first = base.firstInnings.copy(wickets = 10, legalBalls = 6)
        val second = requireNotNull(base.secondInnings).copy(wickets = 2, legalBalls = 9)
        val match = base.copy(firstInnings = first, secondInnings = second, innings = second)
        val rows = calculateTournamentStandings(tournament, listOf(match)).associateBy { it.team.id }
        assertEquals(20.0 - 41 * 6.0 / 9, rows.getValue("a").netRunRate, 0.001)
        assertEquals(2, rows.getValue("b").points)
    }
}
