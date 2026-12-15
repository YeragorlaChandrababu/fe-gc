package com.fegc.gullycricket.domain.model

import com.fegc.gullycricket.domain.scoring.InningsState

enum class MatchStatus {
    IN_PROGRESS,
    AWAITING_SECOND_INNINGS,
    COMPLETED
}

enum class TossDecision {
    BAT,
    BOWL
}

enum class BallType {
    TENNIS,
    RUBBER,
    LEATHER
}

data class NewMatch(
    val homeTeam: String,
    val awayTeam: String,
    val overs: Int,
    val wicketLimit: Int,
    val striker: String,
    val nonStriker: String,
    val openingBowler: String,
    val venue: String = "",
    val ballType: BallType = BallType.TENNIS,
    val tossWinner: String = homeTeam,
    val tossDecision: TossDecision = TossDecision.BAT,
    val homeTeamId: String? = null,
    val awayTeamId: String? = null,
    val tournamentId: String? = null
)

data class MatchSession(
    val id: String,
    val homeTeam: String,
    val awayTeam: String,
    val oversLimit: Int,
    val wicketLimit: Int,
    val venue: String,
    val ballType: BallType,
    val createdAt: Long,
    val status: MatchStatus,
    val homeTeamId: String?,
    val awayTeamId: String?,
    val tournamentId: String?,
    val tossWinner: String,
    val tossDecision: TossDecision,
    val battingTeam: String,
    val currentInningsNumber: Int,
    val firstBattingTeam: String,
    val secondBattingTeam: String,
    val innings: InningsState,
    val firstInnings: InningsState,
    val secondInnings: InningsState?,
    val target: Int?,
    val result: MatchResult?,
    val ownerUid: String? = null
)
