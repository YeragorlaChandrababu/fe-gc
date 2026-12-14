package com.fegc.gullycricket.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MatchResultTest {
    @Test
    fun chaseWinReportsWicketsRemaining() {
        val result = calculateMatchResult(
            firstBattingTeam = "Warriors",
            secondBattingTeam = "Titans",
            firstInningsRuns = 100,
            secondInningsRuns = 101,
            secondInningsWickets = 3,
            wicketLimit = 10
        )

        assertEquals(MatchResult.WonByWickets("Titans", 7), result)
        assertEquals("Titans won by 7 wickets", result.statement)
    }

    @Test
    fun defendingTeamWinsByRunMargin() {
        val result = calculateMatchResult(
            firstBattingTeam = "Warriors",
            secondBattingTeam = "Titans",
            firstInningsRuns = 100,
            secondInningsRuns = 84,
            secondInningsWickets = 10,
            wicketLimit = 10
        )

        assertEquals(MatchResult.WonByRuns("Warriors", 16), result)
    }

    @Test
    fun equalScoresAreReportedAsATie() {
        val result = calculateMatchResult(
            firstBattingTeam = "Warriors",
            secondBattingTeam = "Titans",
            firstInningsRuns = 100,
            secondInningsRuns = 100,
            secondInningsWickets = 8,
            wicketLimit = 10
        )

        assertEquals(MatchResult.Tied, result)
    }
}
