package com.fegc.gullycricket.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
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
    val savedMatches by viewModel.matches.collectAsStateWithLifecycle()
    var completedOnly by rememberSaveable { mutableStateOf(false) }
    var playerQuery by rememberSaveable { mutableStateOf("") }
    val matches = if (completedOnly) savedMatches.filter { it.status == MatchStatus.COMPLETED } else savedMatches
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
    val playerNames = (batting.keys + bowling.keys).sortedWith(String.CASE_INSENSITIVE_ORDER)
    val matchingPlayers = playerNames.filter { it.contains(playerQuery.trim(), ignoreCase = true) }
    val runLeaders = batting.entries.sortedByDescending { it.value.runs }.take(10)
    val highestScores = batting.entries.sortedByDescending { it.value.highest }.take(10)
    val wicketLeaders = bowling.entries.filter { it.value.wickets > 0 }.sortedByDescending { it.value.wickets }.take(10)
    val economyLeaders = bowling.entries
        .filter { it.value.balls >= 6 }
        .sortedBy { it.value.economy }
        .take(10)
    val sixLeaders = batting.entries.filter { it.value.sixes > 0 }.sortedByDescending { it.value.sixes }.take(10)
    val fourLeaders = batting.entries.filter { it.value.fours > 0 }.sortedByDescending { it.value.fours }.take(10)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Statistics") },
                navigationIcon = { BackIconButton(onBack) }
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CricketHero("ANALYTICS", "Performance centre", "Explore team results and recorded player statistics.") { }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !completedOnly, onClick = { completedOnly = false }, label = { Text("All matches") })
                        FilterChip(selected = completedOnly, onClick = { completedOnly = true }, label = { Text("Completed only") })
                    }
                    Text("SEASON SNAPSHOT", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryMetric(
                            title = "Completed",
                            value = "${completed.size}",
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetric(
                            title = "Teams",
                            value = "${teamNames.size}",
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetric(
                            title = "Players",
                            value = "${(batting.keys + bowling.keys).size}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            item {
                StatisticsSectionHeading("Player performance", "Totals from saved matches, grouped by recorded player name")
                OutlinedTextField(
                    value = playerQuery, onValueChange = { playerQuery = it },
                    label = { Text("Search player") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)
                )
            }
            if (playerQuery.isNotBlank()) {
                if (matchingPlayers.isEmpty()) {
                    item { EmptyStatHint("No recorded player matches your search.") }
                } else {
                    items(matchingPlayers, key = { "profile-$it" }) { name ->
                        PlayerPerformanceCard(name, batting[name], bowling[name])
                    }
                }
            } else {
                item { EmptyStatHint("Search a name to view batting and bowling performance together.") }
            }
            item { StatisticsSectionHeading("Team results") }
            if (teamStats.isEmpty()) {
                item { Text("Complete matches to see team statistics.") }
            } else {
                items(teamStats, key = TeamStatistic::name) { stat ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(stat.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${"%.0f".format(Locale.US, stat.winPercentage)}% wins",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            if (stat.played > 0) {
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { (stat.winPercentage / 100.0).toFloat() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                "${stat.played} played  ·  ${stat.wins} won  ·  " +
                                    "${stat.losses} lost  ·  ${stat.ties} tied",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item { StatisticsSectionHeading("Most runs", "Career totals across saved matches") }
            if (runLeaders.isEmpty()) {
                item { EmptyStatHint("Record batting deliveries to build player totals.") }
            } else {
                items(runLeaders, key = { "runs-${it.key}" }) {
                    RankedStatRow(
                        rank = runLeaders.indexOf(it) + 1,
                        name = it.key,
                        value = "${it.value.runs} runs",
                        detail = "${it.value.balls} balls  ·  SR ${
                            "%.1f".format(
                                Locale.US,
                                if (it.value.balls == 0) 0.0 else it.value.runs * 100.0 / it.value.balls
                            )
                        }"
                    )
                }
            }
            item { StatisticsSectionHeading("Highest individual score") }
            if (highestScores.isEmpty()) {
                item { EmptyStatHint("No individual scores recorded yet.") }
            } else {
                items(highestScores, key = { "high-${it.key}" }) {
                    RankedStatRow(
                        rank = highestScores.indexOf(it) + 1,
                        name = it.key,
                        value = "${it.value.highest}",
                        detail = "Highest score"
                    )
                }
            }
            item { StatisticsSectionHeading("Most wickets") }
            if (wicketLeaders.isEmpty()) {
                item { EmptyStatHint("Wicket totals appear after bowling deliveries.") }
            } else {
                items(wicketLeaders, key = { "wickets-${it.key}" }) {
                    RankedStatRow(
                        rank = wicketLeaders.indexOf(it) + 1,
                        name = it.key,
                        value = "${it.value.wickets} wickets",
                        detail = "Career total"
                    )
                }
            }
            item {
                StatisticsSectionHeading(
                    "Best economy",
                    "Minimum 6 legal balls bowled"
                )
            }
            if (economyLeaders.isEmpty()) {
                item { EmptyStatHint("Bowl at least 6 legal balls to see economy rankings.") }
            } else {
                items(economyLeaders, key = { "econ-${it.key}" }) {
                    RankedStatRow(
                        rank = economyLeaders.indexOf(it) + 1,
                        name = it.key,
                        value = "%.2f".format(Locale.US, it.value.economy),
                        detail = "${it.value.wickets} wickets  ·  ${it.value.balls} balls"
                    )
                }
            }
            item { StatisticsSectionHeading("Most sixes") }
            if (sixLeaders.isEmpty()) {
                item { EmptyStatHint("No sixes recorded yet.") }
            } else {
                items(sixLeaders, key = { "six-${it.key}" }) {
                    RankedStatRow(
                        rank = sixLeaders.indexOf(it) + 1,
                        name = it.key,
                        value = "${it.value.sixes}",
                        detail = "Career sixes"
                    )
                }
            }
            item { StatisticsSectionHeading("Most fours") }
            if (fourLeaders.isEmpty()) {
                item { EmptyStatHint("No fours recorded yet.") }
            } else {
                items(fourLeaders, key = { "four-${it.key}" }) {
                    RankedStatRow(
                        rank = fourLeaders.indexOf(it) + 1,
                        name = it.key,
                        value = "${it.value.fours}",
                        detail = "Career boundaries"
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun StatisticsSectionHeading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        Text(title, style = MaterialTheme.typography.titleLarge)
        subtitle?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyStatHint(message: String) {
    Text(
        message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun RankedStatRow(rank: Int, name: String, value: String, detail: String) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "$rank",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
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


@Composable
private fun PlayerPerformanceCard(name: String, batting: CareerBatting?, bowling: CareerBowling?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge)
            if (batting != null) {
                Text("BATTING", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryMetric("Runs", batting.runs.toString(), Modifier.weight(1f))
                    SummaryMetric("Best", batting.highest.toString(), Modifier.weight(1f))
                    SummaryMetric("Strike rate", if (batting.balls == 0) "—" else "%.1f".format(Locale.US, batting.runs * 100.0 / batting.balls), Modifier.weight(1f))
                }
                Text("${batting.balls} balls · ${batting.fours} fours · ${batting.sixes} sixes", style = MaterialTheme.typography.bodySmall)
            }
            if (bowling != null) {
                Text("BOWLING", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryMetric("Wickets", bowling.wickets.toString(), Modifier.weight(1f))
                    SummaryMetric("Runs", bowling.runs.toString(), Modifier.weight(1f))
                    SummaryMetric("Economy", if (bowling.balls == 0) "—" else "%.2f".format(Locale.US, bowling.economy), Modifier.weight(1f))
                }
                Text("${bowling.balls / 6}.${bowling.balls % 6} overs bowled", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
