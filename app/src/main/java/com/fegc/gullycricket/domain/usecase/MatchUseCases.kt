package com.fegc.gullycricket.domain.usecase

import com.fegc.gullycricket.domain.model.NewMatch
import com.fegc.gullycricket.domain.repository.MatchRepository
import com.fegc.gullycricket.domain.scoring.InningsAction
import javax.inject.Inject

class CreateMatchUseCase @Inject constructor(
    private val repository: MatchRepository
) {
    suspend operator fun invoke(match: NewMatch): String {
        require(match.homeTeam.isNotBlank()) { "Enter the first team name" }
        require(match.awayTeam.isNotBlank()) { "Enter the second team name" }
        require(!match.homeTeam.trim().equals(match.awayTeam.trim(), ignoreCase = true)) {
            "Team names must be different"
        }
        require(match.homeTeamId == null || match.awayTeamId == null ||
            match.homeTeamId != match.awayTeamId
        ) { "Select two different saved teams" }
        require(match.overs in 1..50) { "Overs must be between 1 and 50" }
        require(match.wicketLimit in 1..10) { "Wicket limit must be between 1 and 10" }
        require(match.striker.isNotBlank()) { "Enter the striker's name" }
        require(match.nonStriker.isNotBlank()) { "Enter the non-striker's name" }
        require(!match.striker.trim().equals(match.nonStriker.trim(), ignoreCase = true)) {
            "The opening batters must be different"
        }
        require(match.openingBowler.isNotBlank()) { "Enter the opening bowler's name" }
        require(
            match.tossWinner.trim().equals(match.homeTeam.trim(), ignoreCase = true) ||
                match.tossWinner.trim().equals(match.awayTeam.trim(), ignoreCase = true)
        ) { "Select which team won the toss" }
        return repository.createMatch(match)
    }
}

class RecordMatchActionUseCase @Inject constructor(
    private val repository: MatchRepository
) {
    suspend operator fun invoke(matchId: String, action: InningsAction) {
        require(matchId.isNotBlank()) { "Match is not selected" }
        repository.recordAction(matchId, action)
    }
}

class UndoLastBallUseCase @Inject constructor(
    private val repository: MatchRepository
) {
    suspend operator fun invoke(matchId: String) {
        require(matchId.isNotBlank()) { "Match is not selected" }
        repository.undoLastAction(matchId)
    }
}

class StartSecondInningsUseCase @Inject constructor(
    private val repository: MatchRepository
) {
    suspend operator fun invoke(
        matchId: String,
        striker: String,
        nonStriker: String,
        openingBowler: String
    ) {
        require(matchId.isNotBlank()) { "Select a match before starting the chase" }
        val trimmedStriker = striker.trim()
        val trimmedNonStriker = nonStriker.trim()
        val trimmedBowler = openingBowler.trim()
        require(trimmedStriker.isNotBlank()) { "Enter the opening striker" }
        require(trimmedNonStriker.isNotBlank()) { "Enter the opening non-striker" }
        require(!trimmedStriker.equals(trimmedNonStriker, ignoreCase = true)) {
            "The opening batters must be different"
        }
        require(trimmedBowler.isNotBlank()) { "Enter the opening bowler" }
        repository.startSecondInnings(
            matchId,
            trimmedStriker,
            trimmedNonStriker,
            trimmedBowler
        )
    }
}
