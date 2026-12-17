package com.fegc.gullycricket.ui

import android.content.Intent
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.IOException
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.scoring.BatterStats
import com.fegc.gullycricket.domain.scoring.BowlerStats
import com.fegc.gullycricket.domain.scoring.DismissalType
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScorecardScreen(
    viewModel: ScoringViewModel,
    matchId: String,
    onBack: () -> Unit
) {
    LaunchedEffect(matchId) { viewModel.selectMatch(matchId) }
    val match by viewModel.selectedMatch.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var exportError by remember(matchId) { mutableStateOf<String?>(null) }
    val snackbarHostState = rememberAppSnackbarHostState()
    ShowAppErrorSnackbar(exportError, snackbarHostState) { exportError = null }
    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                val selectedMatch = match?.takeIf { it.id == matchId }
                    ?: error("The selected match is no longer available")
                val output = context.contentResolver.openOutputStream(uri)
                    ?: throw IOException("Could not open the selected PDF destination")
                output.use { writeScorecardPdf(selectedMatch, it) }
                exportError = null
            } catch (error: Exception) {
                Log.e("ScorecardScreen", "Could not export PDF scorecard", error)
                exportError = error.message ?: "Could not export the scorecard PDF"
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Scorecard") },
                navigationIcon = { BackIconButton(onBack) },
                actions = {
                    if (match?.id == matchId) {
                        Row {
                            TextButton(
                                onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            matchSummary(requireNotNull(match))
                                        )
                                    }
                                    context.startActivity(
                                        Intent.createChooser(sendIntent, "Share match")
                                    )
                                }
                            ) { Text("Share") }
                            TextButton(
                                onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_SUBJECT, "Cricket scorecard")
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            requireNotNull(match).toScorecardCsv()
                                        )
                                    }
                                    context.startActivity(
                                        Intent.createChooser(sendIntent, "Export scorecard CSV")
                                    )
                                }
                            ) { Text("CSV") }
                            TextButton(
                                onClick = {
                                    val selectedMatch = match?.takeIf { it.id == matchId }
                                    if (selectedMatch != null) {
                                        val filename =
                                            "${selectedMatch.homeTeam}-${selectedMatch.awayTeam}-scorecard.pdf"
                                                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                                        pdfLauncher.launch(filename)
                                    }
                                }
                            ) { Text("PDF") }
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (match == null || match?.id != matchId) {
            Text("Loading scorecard…", modifier = Modifier.padding(padding).padding(24.dp))
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                ScorecardContent(
                    requireNotNull(match),
                    Modifier.weight(1f)
                )
            }
        }
    }
}

private fun matchSummary(match: MatchSession): String = buildString {
    appendLine("Match Summary")
    appendLine("${match.homeTeam} vs ${match.awayTeam}")
    appendLine("${match.firstBattingTeam}: ${match.firstInnings.runs}/${match.firstInnings.wickets}")
    match.secondInnings?.let {
        appendLine("${match.secondBattingTeam}: ${it.runs}/${it.wickets}")
    }
    match.result?.let { appendLine(it.statement) }
}

@Composable
private fun ScorecardContent(match: MatchSession, modifier: Modifier = Modifier) {
    var selectedInnings by rememberSaveable(match.id) { mutableStateOf(1) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CricketHero(
            "MATCH SCORECARD",
            "${match.homeTeam} vs ${match.awayTeam}",
            match.result?.statement ?: "Toss: ${match.tossWinner} chose ${match.tossDecision.name.lowercase()}"
        ) {
            DashboardMetric(match.firstBattingTeam, "${match.firstInnings.runs}/${match.firstInnings.wickets}", Modifier.fillMaxWidth())
            match.secondInnings?.let {
                DashboardMetric(match.secondBattingTeam, "${it.runs}/${it.wickets}", Modifier.fillMaxWidth())
            }
        }
        MatchStatusPill(match.status)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selectedInnings == 1, onClick = { selectedInnings = 1 },
                label = { Text("1st innings") })
            FilterChip(selected = selectedInnings == 2, onClick = { selectedInnings = 2 },
                enabled = match.secondInnings != null, label = { Text("2nd innings") })
        }
        val second = match.secondInnings
        if (selectedInnings == 2 && second != null) {
            InningsScorecard("2nd innings · Target ${match.firstInnings.runs + 1}",
                match.secondBattingTeam, match.firstBattingTeam, second)
        } else {
            InningsScorecard("1st innings", match.firstBattingTeam, match.secondBattingTeam, match.firstInnings)
        }
        match.venue.takeIf { it.isNotBlank() }?.let {
            Text("Venue · $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InningsScorecard(
    title: String,
    battingTeam: String,
    bowlingTeam: String,
    state: InningsState
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(battingTeam, style = MaterialTheme.typography.titleLarge)
            AnimatedCricketScore("${state.runs}/${state.wickets}")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ScoreMetric("Overs", state.overs.toString(), Modifier.weight(1f))
                ScoreMetric("Run rate", "%.2f".format(Locale.US, state.runRate), Modifier.weight(1f))
                ScoreMetric("Extras", state.extras.values.sum().toString(), Modifier.weight(1f))
            }
        }
    }
    Text("Batting · $battingTeam", style = MaterialTheme.typography.titleLarge)
    if (state.batters.isEmpty()) {
        Text("No batting entries yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        state.batters.entries.forEach { (name, stats) -> BatterCard(name, stats) }
    }

    Text("Bowling · $bowlingTeam", style = MaterialTheme.typography.titleLarge)
    if (state.bowlers.isEmpty()) {
        Text("No bowling entries yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        state.bowlers.entries.forEach { (name, stats) -> BowlerCard(name, stats) }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Extras · ${state.extras.values.sum()}", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScoreMetric("Wides", (state.extras[ExtraType.WIDE] ?: 0).toString(), Modifier.weight(1f))
                ScoreMetric("No balls", (state.extras[ExtraType.NO_BALL] ?: 0).toString(), Modifier.weight(1f))
                ScoreMetric("Byes", (state.extras[ExtraType.BYE] ?: 0).toString(), Modifier.weight(1f))
                ScoreMetric("Leg byes", (state.extras[ExtraType.LEG_BYE] ?: 0).toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BatterCard(name: String, stats: BatterStats) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text(when {
                        stats.dismissal == DismissalType.RETIRED_HURT -> "Retired hurt"
                        stats.isOut -> stats.dismissal?.name?.lowercase()?.replace('_', ' ') ?: "Out"
                        else -> "Not out"
                    }, style = MaterialTheme.typography.bodySmall,
                        color = if (stats.isOut) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                }
                Text("${stats.runs} (${stats.balls})", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ScoreMetric("Fours", stats.fours.toString(), Modifier.weight(1f))
                ScoreMetric("Sixes", stats.sixes.toString(), Modifier.weight(1f))
                ScoreMetric("Strike rate", "%.1f".format(Locale.US, stats.strikeRate), Modifier.weight(1.5f))
            }
        }
    }
}

@Composable
private fun BowlerCard(name: String, stats: BowlerStats) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("${stats.wickets}/${stats.runsConceded}", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ScoreMetric("Overs", "${stats.legalBalls / 6}.${stats.legalBalls % 6}", Modifier.weight(1f))
                ScoreMetric("Maidens", stats.maidens.toString(), Modifier.weight(1f))
                ScoreMetric("Economy", "%.2f".format(Locale.US, stats.economy), Modifier.weight(1.5f))
            }
        }
    }
}
