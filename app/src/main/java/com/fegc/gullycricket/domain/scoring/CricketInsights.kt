package com.fegc.gullycricket.domain.scoring

import kotlin.math.exp
import kotlin.math.roundToInt

fun estimateChaseWinProbability(
    target: Int,
    runs: Int,
    legalBalls: Int,
    oversLimit: Int,
    wicketLimit: Int,
    wickets: Int
): Double {
    require(target > 0) { "Target must be greater than zero" }
    require(runs >= 0) { "Runs cannot be negative" }
    require(legalBalls >= 0) { "Legal balls cannot be negative" }
    require(oversLimit > 0) { "Overs must be greater than zero" }
    require(wicketLimit > 0) { "Wicket limit must be greater than zero" }
    require(wickets in 0..wicketLimit) { "Wickets are outside the innings limit" }

    if (runs >= target) return 1.0
    val ballsRemaining = (oversLimit * 6 - legalBalls).coerceAtLeast(0)
    val wicketsRemaining = wicketLimit - wickets
    if (ballsRemaining == 0 || wicketsRemaining == 0) return 0.0
    if (legalBalls == 0 && runs == 0) return 0.5

    val runsNeeded = target - runs
    val requiredRate = runsNeeded * 6.0 / ballsRemaining
    val currentRate = if (legalBalls == 0) {
        requiredRate
    } else {
        runs * 6.0 / legalBalls
    }
    val rateAdvantage = (currentRate - requiredRate) / requiredRate.coerceAtLeast(1.0)
    val wicketAdvantage = wicketsRemaining.toDouble() / wicketLimit - 0.5
    val ballsAdvantage = ballsRemaining.toDouble() / (oversLimit * 6) - 0.5
    val logOdds = rateAdvantage * 2.7 + wicketAdvantage * 2.0 + ballsAdvantage * 1.1
    return (1.0 / (1.0 + exp(-logOdds))).coerceIn(0.0, 1.0)
}

fun projectInningsTotal(runs: Int, legalBalls: Int, oversLimit: Int): Int? {
    require(runs >= 0) { "Runs cannot be negative" }
    require(legalBalls >= 0) { "Legal balls cannot be negative" }
    require(oversLimit > 0) { "Overs must be greater than zero" }
    if (legalBalls == 0) return null

    val runRate = runs * 6.0 / legalBalls
    val ballsRemaining = (oversLimit * 6 - legalBalls).coerceAtLeast(0)
    return (runs + runRate * ballsRemaining / 6.0).roundToInt()
}
