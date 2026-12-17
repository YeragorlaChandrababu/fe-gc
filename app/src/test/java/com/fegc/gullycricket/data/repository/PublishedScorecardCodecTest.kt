package com.fegc.gullycricket.data.repository

import com.fegc.gullycricket.domain.model.PublishedInnings
import com.fegc.gullycricket.domain.scoring.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PublishedScorecardCodecTest {
    @Test
    fun snapshotRoundTripPreservesScorecardAndProgress() {
        val state = InningsState(
            runs = 25, wickets = 1, legalBalls = 12,
            striker = "A", nonStriker = "C", bowler = "X",
            batters = linkedMapOf("A" to BatterStats(runs = 18, balls = 8), "B" to BatterStats(
                runs = 2, balls = 4, isOut = true, dismissal = DismissalType.BOWLED, dismissalBowler = "X"
            )),
            bowlers = mapOf("X" to BowlerStats(legalBalls = 12, runsConceded = 25, wickets = 1, wides = 5)),
            extras = mapOf(ExtraType.WIDE to 5),
            wicketFalls = listOf(WicketFall("B", 25, 1, "2.0")),
            partnerships = listOf(Partnership("A", "B", 25, 12)),
            ballOutcomes = List(15) { BallOutcome(1, "1", false, it / 6) }
        )
        val input = PublishedInnings("Team A", state, listOf(10, 15))
        val decoded = decodePublishedScorecard(listOf(input.toPublishedMap())).single()
        assertEquals(input.battingTeam, decoded.battingTeam)
        assertEquals(state.runs, decoded.state.runs)
        assertEquals(state.batters, decoded.state.batters)
        assertEquals(state.bowlers, decoded.state.bowlers)
        assertEquals(state.wicketFalls, decoded.state.wicketFalls)
        assertEquals(state.partnerships, decoded.state.partnerships)
        assertEquals(state.ballOutcomes.takeLast(12), decoded.state.ballOutcomes)
        assertEquals(input.overTotals, decoded.overTotals)
        assertEquals(5, decoded.state.extras[ExtraType.WIDE])
    }

    @Test
    fun legacyAndMalformedScorecardsDoNotBreakFeed() {
        assertTrue(decodePublishedScorecard(null).isEmpty())
        assertTrue(decodePublishedScorecard("old").isEmpty())
        assertTrue(decodePublishedScorecard(listOf(mapOf("runs" to 10))).isEmpty())
    }
}
