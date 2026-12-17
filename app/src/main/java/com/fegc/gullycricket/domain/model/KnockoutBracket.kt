package com.fegc.gullycricket.domain.model

/**
 * A participant in a knockout bracket. Later-round participants reference the
 * match whose winner will occupy that slot; byes are resolved during generation.
 */
sealed interface KnockoutEntrant {
    data class Team(val team: TournamentTeam) : KnockoutEntrant
    data class WinnerOf(val matchNumber: Int) : KnockoutEntrant
}

data class KnockoutBracketMatch(
    val round: Int,
    val matchNumber: Int,
    val home: KnockoutEntrant,
    val away: KnockoutEntrant
)

/**
 * Creates a seeded, single-elimination bracket. Empty seed positions are
 * automatically advanced, so no artificial fixture is created for a bye.
 * Match numbers are unique across the entire bracket.
 */
fun generateKnockoutBracket(teams: List<TournamentTeam>): List<List<KnockoutBracketMatch>> {
    require(teams.size >= 2) { "A knockout tournament needs at least two teams" }
    require(teams.all { it.id.isNotBlank() && it.name.isNotBlank() }) {
        "Every team must have an ID and a name"
    }
    require(teams.map { it.id }.distinct().size == teams.size) {
        "A team can only appear once in a tournament"
    }

    val bracketSize = Integer.highestOneBit(teams.size - 1) shl 1
    val seedOrder = seededPositions(bracketSize)
    var entrants: List<KnockoutEntrant?> = seedOrder.map { seed ->
        teams.getOrNull(seed - 1)?.let { KnockoutEntrant.Team(it) }
    }

    val rounds = mutableListOf<List<KnockoutBracketMatch>>()
    var nextMatchNumber = 1
    var roundNumber = 1
    while (entrants.size > 1) {
        val roundMatches = mutableListOf<KnockoutBracketMatch>()
        val nextEntrants = mutableListOf<KnockoutEntrant>()
        for (index in entrants.indices step 2) {
            val home = entrants[index]
            val away = entrants[index + 1]
            if (home != null && away != null) {
                val matchNumber = nextMatchNumber++
                roundMatches += KnockoutBracketMatch(roundNumber, matchNumber, home, away)
                nextEntrants += KnockoutEntrant.WinnerOf(matchNumber)
            } else {
                // A bye advances the seeded team without creating a playable match.
                nextEntrants += requireNotNull(home ?: away)
            }
        }
        if (roundMatches.isNotEmpty()) rounds += roundMatches
        entrants = nextEntrants
        roundNumber++
    }
    return rounds
}

private fun seededPositions(bracketSize: Int): List<Int> {
    var positions = listOf(1, 2)
    var size = 2
    while (size < bracketSize) {
        val nextSize = size * 2
        positions = positions.flatMap { seed -> listOf(seed, nextSize + 1 - seed) }
        size = nextSize
    }
    return positions
}
