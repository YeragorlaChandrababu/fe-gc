package com.fegc.gullycricket.domain.model

enum class PlayerRole {
    BATTER,
    BOWLER,
    ALL_ROUNDER,
    WICKET_KEEPER
}

data class PlayerProfile(
    val id: String,
    val name: String,
    val nickname: String,
    val jerseyNumber: Int?,
    val battingStyle: String,
    val bowlingStyle: String,
    val role: PlayerRole
)

data class TeamProfile(
    val id: String,
    val name: String,
    val location: String,
    val colorHex: String,
    val captainId: String?,
    val viceCaptainId: String?,
    val players: List<PlayerProfile>
)

data class NewTeam(
    val name: String,
    val location: String = "",
    val colorHex: String = "#2E7D32"
)

data class NewPlayer(
    val teamId: String,
    val name: String,
    val nickname: String = "",
    val jerseyNumber: Int? = null,
    val battingStyle: String = "",
    val bowlingStyle: String = "",
    val role: PlayerRole = PlayerRole.ALL_ROUNDER
)
