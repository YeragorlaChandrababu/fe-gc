package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.TeamProfile
import com.fegc.gullycricket.domain.model.TournamentProfile
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import javax.inject.Inject

class PublishLocalTeamUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(team: TeamProfile) {
        require(team.id.isNotBlank()) { "Team ID is required" }
        repository.publishLocalTeam(team)
    }
}

class PublishLocalTournamentUseCase @Inject constructor(
    private val repository: OrganizationRepository
) {
    suspend operator fun invoke(tournament: TournamentProfile) {
        require(tournament.id.isNotBlank()) { "Tournament ID is required" }
        repository.publishLocalTournament(tournament)
    }
}
