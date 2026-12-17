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
        InningsScorecard(
            title = "1st innings",
            battingTeam = match.firstBattingTeam,
            bowlingTeam = match.secondBattingTeam,
            state = match.firstInnings
        )
        match.secondInnings?.let { second ->
            InningsScorecard(
                title = "2nd innings — target ${match.firstInnings.runs + 1}",
                battingTeam = match.secondBattingTeam,
                bowlingTeam = match.firstBattingTeam,
                state = second
            )
        }
        match.result?.let { Text(it.statement, style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
private fun InningsScorecard(
    title: String,
    battingTeam: String,
    bowlingTeam: String,
    state: InningsState
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(
        "$battingTeam  ${state.runs}/${state.wickets} (${state.overs} overs)",
        style = MaterialTheme.typography.headlineSmall
    )
    Text("Batting — $battingTeam", style = MaterialTheme.typography.titleSmall)
    if (state.batters.isEmpty()) {
        Text("No batting entries yet.")
    } else {
        state.batters.entries
            .sortedByDescending { it.value.runs }
            .forEach { (name, stats) -> BatterCard(name, stats) }
    }

    Text("Bowling — $bowlingTeam", style = MaterialTheme.typography.titleSmall)
    if (state.bowlers.isEmpty()) {
        Text("No bowling entries yet.")
    } else {
        state.bowlers.entries
            .sortedByDescending { it.value.legalBalls }
            .forEach { (name, stats) -> BowlerCard(name, stats) }
    }
    Text(
        "Extras: ${state.extras.values.sum()} " +
            "(Wd ${state.extras[ExtraType.WIDE] ?: 0}, " +
            "Nb ${state.extras[ExtraType.NO_BALL] ?: 0}, " +
            "B ${state.extras[ExtraType.BYE] ?: 0}, " +
            "Lb ${state.extras[ExtraType.LEG_BYE] ?: 0})"
    )
}

@Composable
private fun BatterCard(name: String, stats: BatterStats) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(
                "${when {
                    stats.dismissal == DismissalType.RETIRED_HURT -> "Retired hurt"
                    stats.isOut -> stats.dismissal?.name?.lowercase()?.replace('_', ' ') ?: "Out"
                    else -> "Not out"
                }}  •  " +
                    "${stats.runs} runs off ${stats.balls} balls"
            )
            Text(
                "${stats.fours} fours  •  ${stats.sixes} sixes  •  " +
                    "SR ${"%.2f".format(Locale.US, stats.strikeRate)}"
            )
        }
    }
}

@Composable
private fun BowlerCard(name: String, stats: BowlerStats) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("${stats.legalBalls / 6}.${stats.legalBalls % 6} overs")
                Text("M ${stats.maidens}")
                Text("R ${stats.runsConceded}")
                Text("W ${stats.wickets}")
            }
            Text("Economy ${"%.2f".format(Locale.US, stats.economy)}")
        }
    }
}
