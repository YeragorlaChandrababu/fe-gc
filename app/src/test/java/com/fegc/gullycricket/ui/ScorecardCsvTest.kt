package com.fegc.gullycricket.ui

import com.fegc.gullycricket.domain.model.BallType
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.MatchStatus
import com.fegc.gullycricket.domain.model.TossDecision
import com.fegc.gullycricket.domain.scoring.BatterStats
import com.fegc.gullycricket.domain.scoring.BowlerStats
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsState
import org.junit.Assert.assertTrue
import org.junit.Test

class ScorecardCsvTest {
    @Test
    fun csvQuotesFieldsAndIncludesScorecardFigures() {
        val innings = InningsState(
            runs = 5,
            legalBalls = 1,
            batters = mapOf("Doe, \"Ace\"" to BatterStats(runs = 4, balls = 1, fours = 1)),
            bowlers = mapOf("Bowler" to BowlerStats(legalBalls = 1, runsConceded = 5)),
            extras = mapOf(ExtraType.WIDE to 1)
        )
        val match = MatchSession(
            id = "match",
            homeTeam = "Warriors",
            awayTeam = "Titans",
            oversLimit = 5,
            wicketLimit = 10,
            venue = "Park, North",
            ballType = BallType.TENNIS,
            createdAt = 0,
            status = MatchStatus.IN_PROGRESS,
            homeTeamId = null,
            awayTeamId = null,
            tournamentId = null,
            tossWinner = "Warriors",
            tossDecision = TossDecision.BAT,
            battingTeam = "Warriors",
            currentInningsNumber = 1,
            firstBattingTeam = "Warriors",
            secondBattingTeam = "Titans",
            innings = innings,
            firstInnings = innings,
            secondInnings = null,
            target = null,
            result = null
        )

        val csv = match.toScorecardCsv()

        assertTrue(csv.contains("\"Doe, \"\"Ace\"\"\""))
        assertTrue(csv.contains("\"Batter\",\"Dismissal\",\"Runs\",\"Balls\",\"4s\",\"6s\",\"Strike rate\""))
        assertTrue(csv.contains("\"Extras\",\"Total 1\",\"Wides 1\""))
        assertTrue(csv.contains("\"Venue\",\"Park, North\""))
        assertTrue(csv.contains("\"Format\",\"5 overs\",\"10 wickets\",\"TENNIS\""))
        assertTrue(csv.contains("\"Fall of wickets\",\"Score\",\"Over\""))
        assertTrue(csv.contains("\"Partnership\",\"Runs\",\"Legal balls\""))
        assertTrue(csv.contains("\"Wides\",\"No-balls\""))
    }
}
