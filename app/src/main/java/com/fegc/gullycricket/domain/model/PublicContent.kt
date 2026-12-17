package com.fegc.gullycricket.domain.model

data class PublicMatch(
    val id: String,
    val ownerId: String,
    val homeTeam: String,
    val awayTeam: String,
    val venue: String,
    val inningsScores: List<String>,
    val status: String,
    val result: String?,
    val updatedAt: Long,
    /** Structured winner for bracket progression; null for ties or unfinished matches. */
    val winnerName: String? = null
)

data class PublicTournament(
    val id: String,
    val ownerId: String,
    val name: String,
    val standings: List<PublicTournamentStanding>,
    val updatedAt: Long
)

data class PublicTournamentStanding(
    val teamName: String,
    val played: Int,
    val won: Int,
    val lost: Int,
    val tied: Int,
    val points: Int,
    val netRunRate: Double
)
