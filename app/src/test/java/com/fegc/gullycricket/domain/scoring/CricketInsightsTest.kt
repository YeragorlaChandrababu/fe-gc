package com.fegc.gullycricket.domain.scoring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CricketInsightsTest {
    @Test
    fun chaseProbabilityHandlesFinishedAndStartingStates() {
        assertEquals(
            1.0,
            estimateChaseWinProbability(
                target = 10,
                runs = 10,
                legalBalls = 1,
                oversLimit = 2,
                wicketLimit = 10,
                wickets = 0
            ),
            0.0
        )
        assertEquals(
            0.0,
            estimateChaseWinProbability(
                target = 10,
                runs = 9,
                legalBalls = 12,
                oversLimit = 2,
                wicketLimit = 10,
                wickets = 0
            ),
            0.0
        )
        assertEquals(
            0.5,
            estimateChaseWinProbability(
                target = 10,
                runs = 0,
                legalBalls = 0,
                oversLimit = 2,
                wicketLimit = 10,
                wickets = 0
            ),
            0.0
        )
    }

    @Test
    fun chaseProbabilityAndProjectedScoreStayWithinUsefulRanges() {
        val probability = estimateChaseWinProbability(
            target = 120,
            runs = 76,
            legalBalls = 48,
            oversLimit = 12,
            wicketLimit = 10,
            wickets = 4
        )

        assertTrue(probability in 0.0..1.0)
        assertEquals(114, projectInningsTotal(runs = 76, legalBalls = 48, oversLimit = 12))
        assertNull(projectInningsTotal(runs = 0, legalBalls = 0, oversLimit = 12))
    }
}
