package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.MatchStatus
import com.fegc.gullycricket.domain.model.MatchResult
import com.fegc.gullycricket.domain.scoring.BatterStats
import com.fegc.gullycricket.domain.scoring.BowlerStats
import java.util.Locale

private data class CareerBatting(
    val runs: Int = 0,
    val balls: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val highest: Int = 0
)

private data class CareerBowling(
    val runs: Int = 0,
    val balls: Int = 0,
    val wickets: Int = 0
) {
    val economy: Double
        get() = if (balls == 0) 0.0 else runs * 6.0 / balls
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(viewModel: ScoringViewModel, onBack: () -> Unit) {
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    val batting = matches.flatMap(MatchSession::battingInnings).flatMap { state ->
        state.batters.map { (name, stats) -> name to stats }
    }.groupBy({ it.first }, { it.second }).mapValues { (_, entries) ->
        entries.fold(CareerBatting()) { career, stats -> career.add(stats) }
    }
    val bowling = matches.flatMap(MatchSession::allInnings).flatMap { state ->
        state.bowlers.map { (name, stats) -> name to stats }
    }.groupBy({ it.first }, { it.second }).mapValues { (_, entries) ->
        entries.fold(CareerBowling()) { career, stats -> career.add(stats) }
    }
    val completed = matches.filter { it.status == MatchStatus.COMPLETED }
    val teamNames = matches.flatMap { listOf(it.homeTeam, it.awayTeam) }.distinct()
    val teamStats = teamNames.map { team ->
        val played = completed.count { it.homeTeam == team || it.awayTeam == team }
        val wins = completed.count { it.result?.winnerName == team }
        val ties = completed.count {
            (it.homeTeam == team || it.awayTeam == team) && it.result == MatchResult.Tied
        }
        TeamStatistic(team, played, wins, ties, played - wins - ties)
    }.sortedWith(compareByDescending<TeamStatistic> { it.wins }.thenByDescending { it.played })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Statistics") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Team results", style = MaterialTheme.typography.titleLarge)
            }
            if (teamStats.isEmpty()) {
                item { Text("Complete matches to see team statistics.") }
            } else {
                items(teamStats, key = TeamStatistic::name) { stat ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stat.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${stat.played} played  •  ${stat.wins} won  •  " +
                                    "${stat.losses} lost  •  ${stat.ties} tied  •  " +
                                    "${"%.0f".format(Locale.US, stat.winPercentage)}%"
                            )
                        }
                    }
                }
            }
            item { Text("Most runs", style = MaterialTheme.typography.titleLarge) }
            items(batting.entries.sortedByDescending { it.value.runs }.take(10), key = { it.key }) {
                Text("${it.key} — ${it.value.runs} runs (${it.value.balls} balls)")
            }
            item { Text("Highest individual score", style = MaterialTheme.typography.titleLarge) }
            items(
                batting.entries.sortedByDescending { it.value.highest }.take(10),
                key = { "high-${it.key}" }
            ) {
                Text("${it.key} — ${it.value.highest}")
            }
            item { Text("Most wickets", style = MaterialTheme.typography.titleLarge) }
            items(
                bowling.entries.sortedByDescending { it.value.wickets }.take(10),
                key = { it.key }
            ) {
                Text("${it.key} — ${it.value.wickets} wickets")
            }
            item { Text("Best economy (minimum 6 balls)", style = MaterialTheme.typography.titleLarge) }
            items(
                bowling.entries
                    .filter { it.value.balls >= 6 }
                    .sortedBy { it.value.economy }
                    .take(10),
                key = { "econ-${it.key}" }
            ) {
                Text("${it.key} — ${"%.2f".format(Locale.US, it.value.economy)}")
            }
            item { Text("Most sixes", style = MaterialTheme.typography.titleLarge) }
            items(batting.entries.sortedByDescending { it.value.sixes }.take(10), key = { "six-${it.key}" }) {
                Text("${it.key} — ${it.value.sixes}")
            }
            item { Text("Most fours", style = MaterialTheme.typography.titleLarge) }
            items(batting.entries.sortedByDescending { it.value.fours }.take(10), key = { "four-${it.key}" }) {
                Text("${it.key} — ${it.value.fours}")
            }
        }
    }
}

private data class TeamStatistic(
    val name: String,
    val played: Int,
    val wins: Int,
    val ties: Int,
    val losses: Int
) {
    val winPercentage: Double
        get() = if (played == 0) 0.0 else wins * 100.0 / played
}

private fun MatchSession.battingInnings() = listOfNotNull(firstInnings, secondInnings)

private fun MatchSession.allInnings() = listOfNotNull(firstInnings, secondInnings)

private fun CareerBatting.add(stats: BatterStats) = copy(
    runs = runs + stats.runs,
    balls = balls + stats.balls,
    fours = fours + stats.fours,
    sixes = sixes + stats.sixes,
    highest = maxOf(highest, stats.runs)
)

private fun CareerBowling.add(stats: BowlerStats) = copy(
    runs = runs + stats.runsConceded,
    balls = balls + stats.legalBalls,
    wickets = wickets + stats.wickets
)
