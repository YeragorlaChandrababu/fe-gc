package com.fegc.gullycricket.domain.model

data class TournamentTeam(
    val id: String,
    val name: String
)

data class TournamentProfile(
    val id: String,
    val name: String,
    val teams: List<TournamentTeam>
)

data class TournamentStanding(
    val team: TournamentTeam,
    val played: Int,
    val won: Int,
    val lost: Int,
    val tied: Int,
    val points: Int,
    val netRunRate: Double
)

data class TournamentTable(
    val tournament: TournamentProfile,
    val standings: List<TournamentStanding>
)

fun calculateTournamentStandings(
    tournament: TournamentProfile,
    matches: List<MatchSession>
): List<TournamentStanding> {
    val completedMatches = matches.filter {
        it.tournamentId == tournament.id &&
            it.status == MatchStatus.COMPLETED &&
            it.result != null
    }

    return tournament.teams.map { team ->
        val teamMatches = completedMatches.filter {
            it.homeTeamId == team.id || it.awayTeamId == team.id
        }
        val won = teamMatches.count { it.result?.winnerName == team.name }
        val tied = teamMatches.count { it.result == MatchResult.Tied }
        val runsScored = teamMatches.sumOf { match ->
            match.inningsForTeam(team.name)?.runs ?: 0
        }
        val ballsFaced = teamMatches.sumOf { match ->
            match.inningsForTeam(team.name)?.ballsForNetRunRate(match) ?: 0
        }
        val runsConceded = teamMatches.sumOf { match ->
            match.inningsForOpponent(team.name)?.runs ?: 0
        }
        val ballsBowled = teamMatches.sumOf { match ->
            match.inningsForOpponent(team.name)?.ballsForNetRunRate(match) ?: 0
        }
        val nrr = if (ballsFaced == 0 || ballsBowled == 0) {
            0.0
        } else {
            runsScored * 6.0 / ballsFaced - runsConceded * 6.0 / ballsBowled
        }

        TournamentStanding(
            team = team,
            played = teamMatches.size,
            won = won,
            lost = teamMatches.size - won - tied,
            tied = tied,
            points = won * 2 + tied,
            netRunRate = nrr
        )
    }.sortedWith(
        compareByDescending<TournamentStanding> { it.points }
            .thenByDescending { it.netRunRate }
            .thenBy { it.team.name }
    )
}

private fun MatchSession.inningsForTeam(teamName: String) =
    listOfNotNull(firstInnings to firstBattingTeam, secondInnings to secondBattingTeam)
        .firstOrNull { (_, battingTeam) -> battingTeam == teamName }
        ?.first

private fun MatchSession.inningsForOpponent(teamName: String) =
    listOfNotNull(firstInnings to firstBattingTeam, secondInnings to secondBattingTeam)
        .firstOrNull { (_, battingTeam) -> battingTeam != teamName }
        ?.first

private fun com.fegc.gullycricket.domain.scoring.InningsState.ballsForNetRunRate(
    match: MatchSession
): Int = if (wickets >= match.wicketLimit) {
    match.oversLimit * 6
} else {
    legalBalls
}
