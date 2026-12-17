package com.fegc.gullycricket.domain.scoring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CricketScoringTest {
    private val rules = InningsRules(oversLimit = 2, wicketLimit = 10)
    private val readyState = InningsState(
        striker = "A",
        nonStriker = "B",
        bowler = "X"
    )

    @Test
    fun wideAddsAnExtraWithoutAdvancingTheOver() {
        val state = applyAction(
            readyState,
            InningsAction.Ball(Delivery(extraType = ExtraType.WIDE)),
            rules
        )

        assertEquals(1, state.runs)
        assertEquals(0, state.legalBalls)
        assertEquals(1, state.extras[ExtraType.WIDE])
        assertEquals(1, state.bowlers.getValue("X").runsConceded)
        assertEquals("A", state.striker)
        assertEquals(0, state.batters.getValue("A").balls)
    }

    @Test
    fun noBallAddsPenaltyAndBatRunsAndSetsFreeHit() {
        val state = applyAction(
            readyState,
            InningsAction.Ball(
                Delivery(runsOffBat = 4, extraType = ExtraType.NO_BALL)
            ),
            rules
        )

        assertEquals(5, state.runs)
        assertEquals(0, state.legalBalls)
        assertEquals(5, state.bowlers.getValue("X").runsConceded)
        assertEquals(4, state.batters.getValue("A").runs)
        assertEquals(1, state.batters.getValue("A").balls)
        assertEquals(400.0, state.batters.getValue("A").strikeRate, 0.001)
        assertEquals(0, state.partnershipBalls)
        assertEquals("A", state.striker)
        assertTrue(state.freeHit)
    }

    @Test
    fun byeRotatesStrikeAndRetiredHurtDoesNotCountAsAWicket() {
        var state = applyAction(
            readyState,
            InningsAction.Ball(
                Delivery(extraType = ExtraType.BYE, extraRuns = 1)
            ),
            rules
        )
        assertEquals("B", state.striker)

        state = applyAction(
            state,
            InningsAction.Ball(
                Delivery(
                    dismissal = DismissalType.RETIRED_HURT,
                    dismissedBatter = "B"
                )
            ),
            rules
        )

        assertEquals(0, state.wickets)
        assertFalse(state.batters.getValue("B").isOut)
        assertNull(state.striker)
    }

    @Test
    fun retiredHurtBatterCanResumeAndKeepsPreviousBattingStats() {
        val retired = applyAction(
            readyState,
            InningsAction.Ball(
                Delivery(
                    runsOffBat = 2,
                    dismissal = DismissalType.RETIRED_HURT,
                    dismissedBatter = "A"
                )
            ),
            rules
        )

        val returned = applyAction(
            retired,
            InningsAction.BatterSelected("a", BattingEnd.STRIKER),
            rules
        )

        assertEquals("A", returned.striker)
        assertEquals(2, returned.batters.getValue("A").runs)
        assertEquals(1, returned.batters.getValue("A").balls)
        assertFalse(returned.batters.getValue("A").isOut)
        assertNull(returned.batters.getValue("A").dismissal)
    }

    @Test
    fun freeHitAllowsRunOutButRejectsOtherDismissals() {
        val freeHitState = applyAction(
            readyState,
            InningsAction.Ball(Delivery(extraType = ExtraType.NO_BALL)),
            rules
        )

        assertThrows(IllegalArgumentException::class.java) {
            applyAction(
                freeHitState,
                InningsAction.Ball(
                    Delivery(dismissal = DismissalType.BOWLED, dismissedBatter = "A")
                ),
                rules
            )
        }

        val runOut = applyAction(
            freeHitState,
            InningsAction.Ball(
                Delivery(
                    dismissal = DismissalType.RUN_OUT,
                    dismissedBatter = "A"
                )
            ),
            rules
        )
        assertEquals(1, runOut.wickets)
        assertNull(runOut.striker)
        assertFalse(runOut.freeHit)
    }

    @Test
    fun wideRejectsDismissalsThatCannotOccurFromAWide() {
        assertThrows(IllegalArgumentException::class.java) {
            applyAction(
                readyState,
                InningsAction.Ball(
                    Delivery(extraType = ExtraType.WIDE, dismissal = DismissalType.CAUGHT, dismissedBatter = "A")
                ),
                rules
            )
        }

        val stumping = applyAction(
            readyState,
            InningsAction.Ball(
                Delivery(extraType = ExtraType.WIDE, dismissal = DismissalType.STUMPED, dismissedBatter = "A")
            ),
            rules
        )
        assertEquals(1, stumping.wickets)
    }

    @Test
    fun bowlerCannotBeChangedDuringAnOverOrSelectedTwiceForTheSameOver() {
        val firstSelection = applyAction(readyState, InningsAction.BowlerSelected("Y"), rules)
        assertThrows(IllegalArgumentException::class.java) {
            applyAction(firstSelection, InningsAction.BowlerSelected("Z"), rules)
        }

        val afterOneBall = applyAction(readyState, InningsAction.Ball(Delivery()), rules)
        assertThrows(IllegalArgumentException::class.java) {
            applyAction(afterOneBall, InningsAction.BowlerSelected("Y"), rules)
        }

        var endOfOver = readyState
        repeat(6) { endOfOver = applyAction(endOfOver, InningsAction.Ball(Delivery()), rules) }
        val selected = applyAction(endOfOver, InningsAction.BowlerSelected("Y"), rules)
        assertThrows(IllegalArgumentException::class.java) {
            applyAction(selected, InningsAction.BowlerSelected("Z"), rules)
        }
    }

    @Test
    fun runOutDismissesTheNonStrikerWithoutCrashing() {
        val state = applyAction(
            readyState,
            InningsAction.Ball(
                Delivery(
                    dismissal = DismissalType.RUN_OUT,
                    dismissedBatter = "B"
                )
            ),
            rules
        )

        assertEquals(1, state.wickets)
        assertNull(state.nonStriker)
        assertEquals("A", state.striker)
        assertTrue(state.batters.getValue("B").isOut)
        assertEquals(DismissalType.RUN_OUT, state.batters.getValue("B").dismissal)
    }

    @Test
    fun oddRunsRotateStrikeAndStrikeRotatesAgainAtOverEnd() {
        var state = readyState
        repeat(5) {
            state = applyAction(
                state,
                InningsAction.Ball(Delivery()),
                rules
            )
        }

        val afterOver = applyAction(
            state,
            InningsAction.Ball(Delivery(runsOffBat = 1)),
            rules
        )

        assertEquals(6, afterOver.legalBalls)
        assertEquals("A", afterOver.striker)
        assertEquals("B", afterOver.nonStriker)
        assertEquals("1.0", afterOver.overs)
    }

    @Test
    fun maidenUsesBowlerConcededRunsNotByes() {
        var state = readyState
        repeat(5) {
            state = applyAction(state, InningsAction.Ball(Delivery()), rules)
        }
        state = applyAction(
            state,
            InningsAction.Ball(Delivery(extraType = ExtraType.BYE, extraRuns = 1)),
            rules
        )

        assertEquals(0, state.bowlers.getValue("X").runsConceded)
        assertEquals(1, state.bowlers.getValue("X").maidens)
        assertEquals(1, state.runs)
    }

    @Test
    fun newOverRequiresBowlerSelectionAndCanEnforceConsecutiveRule() {
        val oneOver = InningsRules(
            oversLimit = 2,
            wicketLimit = 10,
            preventConsecutiveBowler = true
        )
        var state = readyState
        repeat(6) {
            state = applyAction(state, InningsAction.Ball(Delivery()), oneOver)
        }

        assertThrows(IllegalArgumentException::class.java) {
            applyAction(state, InningsAction.Ball(Delivery()), oneOver)
        }
        assertThrows(IllegalArgumentException::class.java) {
            applyAction(state, InningsAction.BowlerSelected("X"), oneOver)
        }
        assertThrows(IllegalArgumentException::class.java) {
            applyAction(
                applyAction(state, InningsAction.BowlerSelected("Y"), oneOver),
                InningsAction.BowlerSelected("Z"),
                oneOver
            )
        }

        state = applyAction(state, InningsAction.BowlerSelected("Y"), oneOver)
        state = applyAction(state, InningsAction.Ball(Delivery()), oneOver)
        assertEquals(7, state.legalBalls)
    }

    @Test
    fun replayingActionsReconstructsTheInnings() {
        val actions = listOf(
            InningsAction.Ball(Delivery(runsOffBat = 2)),
            InningsAction.Ball(Delivery(extraType = ExtraType.WIDE)),
            InningsAction.Ball(Delivery(runsOffBat = 4))
        )

        val state = replayActions(actions, rules, readyState)
        val afterUndo = replayActions(actions.dropLast(1), rules, readyState)

        assertEquals(7, state.runs)
        assertEquals(2, state.legalBalls)
        assertEquals(3, afterUndo.runs)
    }

    @Test
    fun ballTimelineTracksExtrasWicketsOverRunsAndPartnership() {
        val state = replayActions(
            listOf(
                InningsAction.Ball(Delivery(runsOffBat = 4)),
                InningsAction.Ball(Delivery(extraType = ExtraType.WIDE)),
                InningsAction.Ball(
                    Delivery(extraType = ExtraType.NO_BALL, extraRuns = 1)
                ),
                InningsAction.Ball(
                    Delivery(
                        runsOffBat = 1,
                        dismissal = DismissalType.RUN_OUT,
                        dismissedBatter = "B"
                    )
                )
            ),
            rules,
            readyState
        )

        assertEquals(listOf("4", "Wd", "Nb+1", "1+W"), state.ballOutcomes.map { it.label })
        assertEquals(listOf(8), state.overRuns)
        assertEquals(0, state.partnershipRuns)
        assertEquals(0, state.partnershipBalls)
    }

    @Test
    fun illegalDeliveryAfterOverBoundaryBelongsToTheNextOver() {
        var state = readyState
        repeat(6) {
            state = applyAction(state, InningsAction.Ball(Delivery()), rules)
        }
        state = applyAction(state, InningsAction.BowlerSelected("Y"), rules)

        state = applyAction(
            state,
            InningsAction.Ball(Delivery(extraType = ExtraType.WIDE)),
            rules
        )

        assertEquals(1, state.ballOutcomes.last().overNumber)
        assertEquals(listOf(0, 1), state.overRuns)
    }

    @Test
    fun chaseInningsCompletesImmediatelyWhenTargetIsReached() {
        val chaseRules = InningsRules(
            oversLimit = 5,
            wicketLimit = 10,
            target = 3
        )
        val state = replayActions(
            listOf(
                InningsAction.Ball(Delivery(runsOffBat = 2)),
                InningsAction.Ball(Delivery(runsOffBat = 1))
            ),
            chaseRules,
            readyState
        )

        assertEquals(3, state.runs)
        assertTrue(state.completed)
    }

    @Test
    fun scorecardHistoryIsRebuiltFromDeliveriesAndUndo() {
        val events = listOf(
            InningsAction.Ball(Delivery(runsOffBat = 4)),
            InningsAction.Ball(Delivery(extraType = ExtraType.WIDE, extraRuns = 2)),
            InningsAction.Ball(Delivery(extraType = ExtraType.NO_BALL)),
            InningsAction.Ball(Delivery()),
            InningsAction.Ball(Delivery(dismissal = DismissalType.BOWLED, dismissedBatter = "A"))
        )
        val final = replayActions(events, rules, readyState)
        assertEquals(listOf("A", "B"), final.batters.keys.toList())
        assertEquals(3, final.bowlers.getValue("X").wides)
        assertEquals(1, final.bowlers.getValue("X").noBalls)
        assertEquals("X", final.batters.getValue("A").dismissalBowler)
        assertEquals(listOf(WicketFall("A", 8, 1, "0.3")), final.wicketFalls)
        assertEquals(listOf(Partnership("A", "B", 8, 3)), final.partnerships)
        val undone = replayActions(events.dropLast(1), rules, readyState)
        assertTrue(undone.wicketFalls.isEmpty())
        assertTrue(undone.partnerships.isEmpty())
        assertEquals(8, undone.partnershipRuns)
    }

    @Test
    fun completedInningsRecordsUnbrokenStand() {
        val state = replayActions(
            List(6) { InningsAction.Ball(Delivery(runsOffBat = 2)) },
            InningsRules(oversLimit = 1, wicketLimit = 10), readyState
        )
        assertTrue(state.completed)
        assertEquals(listOf(Partnership("A", "B", 12, 6)), state.partnerships)
        assertTrue(state.wicketFalls.isEmpty())
    }


    @Test
    fun wicketOnWideKeepsPenaltyAndDoesNotConsumeBall() {
        val action = InningsAction.Ball(Delivery(extraType = ExtraType.WIDE,
            dismissal = DismissalType.HIT_WICKET, dismissedBatter = "A"))
        validateNewScoringAction(readyState, action)
        val result = applyAction(readyState, action, rules)
        assertEquals(1, result.runs)
        assertEquals(1, result.wickets)
        assertEquals(0, result.legalBalls)
        assertEquals(0, result.batters.getValue("A").balls)
        assertEquals(1, result.bowlers.getValue("X").wickets)
        assertEquals("Wd+W", result.ballOutcomes.single().label)
    }

    @Test
    fun noBallRunOutCountsFacedBallButNotBowlerWicketAndRetainsFreeHit() {
        val action = InningsAction.Ball(Delivery(extraType = ExtraType.NO_BALL,
            dismissal = DismissalType.RUN_OUT, dismissedBatter = "B"))
        validateNewScoringAction(readyState, action)
        val result = applyAction(readyState, action, rules)
        assertEquals(1, result.runs)
        assertEquals(1, result.wickets)
        assertEquals(0, result.legalBalls)
        assertEquals(1, result.batters.getValue("A").balls)
        assertEquals(0, result.bowlers.getValue("X").wickets)
        assertTrue(result.freeHit)
        assertEquals("Nb+W", result.ballOutcomes.single().label)
    }

    @Test
    fun invalidNewDismissalsRejectedWithoutBreakingOldReplay() {
        val wrongBatter = InningsAction.Ball(Delivery(dismissal = DismissalType.BOWLED, dismissedBatter = "B"))
        assertThrows(IllegalArgumentException::class.java) { validateNewScoringAction(readyState, wrongBatter) }
        assertEquals(1, replayActions(listOf(wrongBatter), rules, readyState).wickets)
        val caughtWithRuns = InningsAction.Ball(Delivery(runsOffBat = 2, dismissal = DismissalType.CAUGHT, dismissedBatter = "A"))
        assertThrows(IllegalArgumentException::class.java) { validateNewScoringAction(readyState, caughtWithRuns) }
        val byeWithBatRuns = InningsAction.Ball(Delivery(runsOffBat = 1, extraType = ExtraType.BYE, extraRuns = 1))
        assertThrows(IllegalArgumentException::class.java) { validateNewScoringAction(readyState, byeWithBatRuns) }
    }

    @Test
    fun freeHitCarriesThroughWideAndOnlySupportedRunOutIsAvailable() {
        val noBall = applyAction(readyState, InningsAction.Ball(Delivery(extraType = ExtraType.NO_BALL)), rules)
        val wide = applyAction(noBall, InningsAction.Ball(Delivery(extraType = ExtraType.WIDE)), rules)
        assertTrue(wide.freeHit)
        assertEquals(listOf(DismissalType.RUN_OUT), supportedDismissals(ExtraType.WIDE, wide.freeHit))
        assertFalse(applyAction(wide, InningsAction.Ball(Delivery()), rules).freeHit)
    }
}
