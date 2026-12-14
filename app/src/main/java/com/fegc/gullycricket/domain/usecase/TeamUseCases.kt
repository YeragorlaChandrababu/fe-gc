package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.NewPlayer
import com.fegc.gullycricket.domain.model.NewTeam
import com.fegc.gullycricket.domain.repository.TeamRepository
import com.fegc.gullycricket.domain.repository.TournamentRepository
import javax.inject.Inject

class CreateTeamUseCase @Inject constructor(
    private val repository: TeamRepository
) {
    suspend operator fun invoke(team: NewTeam): String {
        require(team.name.isNotBlank()) { "Enter a team name" }
        require(team.name.length <= 40) { "Team name must be 40 characters or fewer" }
        require(Regex("^#[0-9A-Fa-f]{6}$").matches(team.colorHex)) {
            "Team color must be a six-digit hex color"
        }
        return repository.createTeam(team)
    }
}

class AddPlayerUseCase @Inject constructor(
    private val repository: TeamRepository
) {
    suspend operator fun invoke(player: NewPlayer): String {
        require(player.teamId.isNotBlank()) { "Select a team" }
        require(player.name.isNotBlank()) { "Enter a player name" }
        require(player.name.length <= 40) { "Player name must be 40 characters or fewer" }
        require(player.jerseyNumber == null || player.jerseyNumber in 0..999) {
            "Jersey number must be between 0 and 999"
        }
        return repository.addPlayer(player)
    }
}

class CreateTournamentUseCase @Inject constructor(
    private val repository: TournamentRepository
) {
    suspend operator fun invoke(name: String, teamIds: List<String>): String {
        require(name.isNotBlank()) { "Enter a tournament name" }
        require(name.length <= 60) { "Tournament name must be 60 characters or fewer" }
        require(teamIds.distinct().size >= 2) { "Select at least two different teams" }
        return repository.createTournament(name, teamIds)
    }
}
