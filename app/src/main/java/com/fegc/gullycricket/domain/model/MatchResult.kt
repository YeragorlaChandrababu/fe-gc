package com.fegc.gullycricket.domain.model

sealed interface MatchResult {
    val statement: String
    val winnerName: String?

    data class WonByRuns(val winner: String, val runs: Int) : MatchResult {
        override val winnerName: String = winner
        override val statement: String = "$winner won by $runs runs"
    }

    data class WonByWickets(val winner: String, val wickets: Int) : MatchResult {
        override val winnerName: String = winner
        override val statement: String = "$winner won by $wickets " +
            if (wickets == 1) "wicket" else "wickets"
    }

    data object Tied : MatchResult {
        override val winnerName: String? = null
        override val statement: String = "Match tied"
    }
}

fun calculateMatchResult(
    firstBattingTeam: String,
    secondBattingTeam: String,
    firstInningsRuns: Int,
    secondInningsRuns: Int,
    secondInningsWickets: Int,
    wicketLimit: Int
): MatchResult {
    require(firstInningsRuns >= 0 && secondInningsRuns >= 0) { "Scores cannot be negative" }
    require(secondInningsWickets in 0..wicketLimit) { "Invalid second-innings wickets" }
    require(wicketLimit > 0) { "Wicket limit must be greater than zero" }
    return when {
        secondInningsRuns > firstInningsRuns -> MatchResult.WonByWickets(
            winner = secondBattingTeam,
            wickets = (wicketLimit - secondInningsWickets).coerceAtLeast(1)
        )
        secondInningsRuns == firstInningsRuns -> MatchResult.Tied
        else -> MatchResult.WonByRuns(
            winner = firstBattingTeam,
            runs = firstInningsRuns - secondInningsRuns
        )
    }
}
