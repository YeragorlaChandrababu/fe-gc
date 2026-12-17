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
            it.result != null &&
            it.secondInnings != null
    }.distinctBy { it.id }

    return tournament.teams.map { team ->
        val teamMatches = completedMatches.filter {
            it.homeTeamId == team.id || it.awayTeamId == team.id
        }
        val won = teamMatches.count { match ->
            match.result?.winnerName?.let { winner ->
                sameTournamentTeamName(winner, match.teamNameForId(team.id))
            } == true
        }
        val tied = teamMatches.count { it.result == MatchResult.Tied }
        val runsScored = teamMatches.sumOf { match ->
            match.inningsForTeamId(team.id)?.runs ?: 0
        }
        val ballsFaced = teamMatches.sumOf { match ->
            match.inningsForTeamId(team.id)?.ballsForNetRunRate(match) ?: 0
        }
        val runsConceded = teamMatches.sumOf { match ->
            match.inningsForOpponentId(team.id)?.runs ?: 0
        }
        val ballsBowled = teamMatches.sumOf { match ->
            match.inningsForOpponentId(team.id)?.ballsForNetRunRate(match) ?: 0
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

private fun sameTournamentTeamName(first: String, second: String): Boolean =
    first.trim().equals(second.trim(), ignoreCase = true)

private fun MatchSession.teamNameForId(teamId: String): String =
    if (homeTeamId == teamId) homeTeam else awayTeam

private fun MatchSession.inningsForTeamId(teamId: String) =
    if (sameTournamentTeamName(firstBattingTeam, teamNameForId(teamId))) firstInnings else secondInnings

private fun MatchSession.inningsForOpponentId(teamId: String) =
    if (sameTournamentTeamName(firstBattingTeam, teamNameForId(teamId))) secondInnings else firstInnings

private fun com.fegc.gullycricket.domain.scoring.InningsState.ballsForNetRunRate(
    match: MatchSession
): Int = if (wickets >= match.wicketLimit) {
    match.oversLimit * 6
} else {
    legalBalls
}


data class TournamentFixture(
    val round: Int,
    val matchNumber: Int,
    val homeTeam: TournamentTeam,
    val awayTeam: TournamentTeam
)

/**
 * Builds a single round-robin schedule using the circle method.
 * Every team meets every other team exactly once; odd team counts receive a bye.
 */
fun generateRoundRobinFixtures(teams: List<TournamentTeam>): List<TournamentFixture> {
    require(teams.size >= 2) { "A round-robin tournament needs at least two teams" }
    require(teams.all { it.id.isNotBlank() && it.name.isNotBlank() }) {
        "Every team must have an ID and a name"
    }
    require(teams.map { it.id }.distinct().size == teams.size) {
        "A team can only appear once in a tournament"
    }

    val rotation: MutableList<TournamentTeam?> = teams.toMutableList()
    if (rotation.size % 2 != 0) rotation.add(null)
    val fixtures = mutableListOf<TournamentFixture>()
    val rounds = rotation.size - 1
    var matchNumber = 1

    repeat(rounds) { roundIndex ->
        for (pairIndex in 0 until rotation.size / 2) {
            val first = rotation[pairIndex]
            val second = rotation[rotation.lastIndex - pairIndex]
            if (first != null && second != null) {
                val home = if ((roundIndex + pairIndex) % 2 == 0) first else second
                val away = if (home.id == first.id) second else first
                fixtures += TournamentFixture(roundIndex + 1, matchNumber++, home, away)
            }
        }
        val fixed = rotation.first()
        val moving = rotation.drop(1).toMutableList()
        moving.add(0, moving.removeAt(moving.lastIndex))
        rotation.clear()
        rotation.add(fixed)
        rotation.addAll(moving)
    }
    return fixtures
}


/**
 * Builds a double round-robin schedule: each pair meets twice, with the
 * second-leg fixture reversing the home and away teams.
 */
fun generateDoubleRoundRobinFixtures(teams: List<TournamentTeam>): List<TournamentFixture> {
    val firstLeg = generateRoundRobinFixtures(teams)
    val roundsPerLeg = teams.size - 1 + teams.size % 2
    val secondLeg = firstLeg.map { fixture ->
        fixture.copy(
            round = fixture.round + roundsPerLeg,
            matchNumber = fixture.matchNumber + firstLeg.size,
            homeTeam = fixture.awayTeam,
            awayTeam = fixture.homeTeam
        )
    }
    return firstLeg + secondLeg
}

/**
 * Converts a seeded knockout bracket into fixture rows. Later-round slots use
 * stable winner-of IDs and must not be started until the preceding match has a
 * confirmed winner.
 */
fun generateKnockoutTournamentFixtures(teams: List<TournamentTeam>): List<TournamentFixture> =
    generateKnockoutBracket(teams).flatten().map { bracketMatch ->
        fun entrantTeam(entrant: KnockoutEntrant): TournamentTeam = when (entrant) {
            is KnockoutEntrant.Team -> entrant.team
            is KnockoutEntrant.WinnerOf -> TournamentTeam(
                id = "winner-of:${entrant.matchNumber}",
                name = "Winner of Match #${entrant.matchNumber}"
            )
        }
        TournamentFixture(
            round = bracketMatch.round,
            matchNumber = bracketMatch.matchNumber,
            homeTeam = entrantTeam(bracketMatch.home),
            awayTeam = entrantTeam(bracketMatch.away)
        )
    }

fun TournamentTeam.isKnockoutPlaceholder(): Boolean = id.startsWith("winner-of:")

/**
 * Resolves a shared bracket only from completed, linked matches with an explicit
 * winner. Tied, cancelled, unfinished, or malformed results leave their slots
 * untouched so they cannot accidentally advance a team.
 */
fun resolveSharedKnockoutFixtureParticipants(
    fixtures: List<PersistedTournamentFixture>,
    matchSummaries: List<PublicMatch>
): List<PersistedTournamentFixture> {
    val summariesById = matchSummaries.associateBy(PublicMatch::id)
    val winnersByMatchNumber = fixtures.mapNotNull { fixture ->
        val summary = fixture.matchId?.let(summariesById::get) ?: return@mapNotNull null
        if (!summary.status.equals("COMPLETED", ignoreCase = true)) return@mapNotNull null
        val winnerName = summary.winnerName?.trim()?.takeIf(String::isNotEmpty)
            ?: return@mapNotNull null
        val winner = listOf(fixture.homeTeam, fixture.awayTeam).firstOrNull { team ->
            team.name.trim().equals(winnerName, ignoreCase = true)
        } ?: return@mapNotNull null
        fixture.matchNumber to winner
    }.toMap()

    val resolved = resolveKnockoutFixtureParticipants(
        fixtures.map { fixture ->
            TournamentFixture(
                round = fixture.round,
                matchNumber = fixture.matchNumber,
                homeTeam = fixture.homeTeam,
                awayTeam = fixture.awayTeam
            )
        },
        winnersByMatchNumber
    ).associateBy { it.round to it.matchNumber }

    return fixtures.map { fixture ->
        val participants = resolved[fixture.round to fixture.matchNumber]
        if (participants == null) fixture else fixture.copy(
            homeTeam = participants.homeTeam,
            awayTeam = participants.awayTeam
        )
    }
}

/**
 * Resolves future-round slots from confirmed winners keyed by the preceding
 * bracket match number. Missing winners (including tied matches) remain
 * placeholders and therefore cannot be started accidentally.
 */
fun resolveKnockoutFixtureParticipants(
    fixtures: List<TournamentFixture>,
    winnersByMatchNumber: Map<Int, TournamentTeam>
): List<TournamentFixture> {
    fun resolve(team: TournamentTeam): TournamentTeam {
        if (!team.isKnockoutPlaceholder()) return team
        val sourceMatch = team.id.removePrefix("winner-of:").toIntOrNull() ?: return team
        return winnersByMatchNumber[sourceMatch] ?: team
    }
    return fixtures.map { fixture ->
        fixture.copy(
            homeTeam = resolve(fixture.homeTeam),
            awayTeam = resolve(fixture.awayTeam)
        )
    }
}

enum class TournamentFixtureStatus { SCHEDULED, LIVE, COMPLETED, CANCELLED }
data class PersistedTournamentFixture(val id: String, val tournamentId: String, val round: Int, val matchNumber: Int, val homeTeam: TournamentTeam, val awayTeam: TournamentTeam, val status: TournamentFixtureStatus = TournamentFixtureStatus.SCHEDULED, val scheduledAtMillis: Long? = null, val venue: String = "", val overs: Int = 5, val matchId: String? = null)

/**
 * Shared fixture edits are permitted only before a match is linked. Match state
 * owns LIVE/COMPLETED transitions; organizers may schedule or cancel an
 * unlinked fixture, but cannot manually impersonate match progress.
 */
fun validateSharedTournamentFixtureUpdate(
    current: PersistedTournamentFixture,
    updated: PersistedTournamentFixture
) {
    require(current.id == updated.id && current.tournamentId == updated.tournamentId &&
        current.round == updated.round && current.matchNumber == updated.matchNumber) {
        "Fixture identity cannot be changed"
    }
    require(current.matchId == updated.matchId) {
        "A fixture can only be linked or unlinked through the match-link workflow"
    }
    require(current.matchId == null) {
        "A fixture linked to a match cannot be edited"
    }
    require(current.status in setOf(TournamentFixtureStatus.SCHEDULED, TournamentFixtureStatus.CANCELLED) &&
        updated.status in setOf(TournamentFixtureStatus.SCHEDULED, TournamentFixtureStatus.CANCELLED)) {
        "Only scheduled or cancelled fixtures can be edited before a match is linked"
    }
    if (current.status == TournamentFixtureStatus.CANCELLED) {
        require(current.homeTeam == updated.homeTeam && current.awayTeam == updated.awayTeam) {
            "A cancelled fixture must be rescheduled with its original participants"
        }
    }
}

