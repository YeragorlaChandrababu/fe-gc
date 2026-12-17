package com.fegc.gullycricket.ui

import android.content.Intent
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.IOException
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.scoring.BatterStats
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
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MatchStatusPill(match.status)
                    Text("${match.oversLimit} overs · ${match.ballType.name.lowercase().replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.labelSmall)
                }
                CricketScoreRows(match.scoreLines())
                match.result?.let { Text(it.statement, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                CricketFactRow("Toss", "${match.tossWinner} chose ${match.tossDecision.name.lowercase()}")
                if (match.venue.isNotBlank()) CricketFactRow("Venue", match.venue)
            }
        }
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

    }
}

@Composable
internal fun InningsScorecard(
    title: String,
    battingTeam: String,
    bowlingTeam: String,
    state: InningsState
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            CricketScoreRows(listOf(CricketScoreLine(battingTeam, "${state.runs}/${state.wickets}", state.overs)))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ScoreMetric("Overs", state.overs.toString(), Modifier.weight(1f))
                ScoreMetric("Run rate", "%.2f".format(Locale.US, state.runRate), Modifier.weight(1f))
                ScoreMetric("Extras", state.extras.values.sum().toString(), Modifier.weight(1f))
            }
        }
    }
    ScorecardTable(
        title = "Batting · $battingTeam",
        nameHeading = "Batter",
        headings = listOf("R", "B", "4s", "6s", "SR"),
        numericWeights = listOf(0.85f, 0.85f, 0.65f, 0.65f, 1.2f),
        emphasizedColumn = 0,
        rows = battingRows(state),
        emptyMessage = "No batting entries yet."
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Extras", style = MaterialTheme.typography.titleSmall)
                Text(state.extras.values.sum().toString(), style = MaterialTheme.typography.titleSmall)
            }
            Text(
                "Wd ${state.extras[ExtraType.WIDE] ?: 0} · Nb ${state.extras[ExtraType.NO_BALL] ?: 0} · " +
                    "B ${state.extras[ExtraType.BYE] ?: 0} · Lb ${state.extras[ExtraType.LEG_BYE] ?: 0}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Total", style = MaterialTheme.typography.titleMedium)
                    Text("${state.overs} overs · RR ${"%.2f".format(Locale.US, state.runRate)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${state.runs}/${state.wickets}", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
    ScorecardTable(
        title = "Bowling · $bowlingTeam",
        nameHeading = "Bowler",
        headings = listOf("O", "M", "R", "W", "WD", "NB", "ECO"),
        numericWeights = listOf(0.9f, 0.65f, 0.8f, 0.7f, 0.7f, 0.7f, 1.15f),
        emphasizedColumn = 3,
        rows = state.bowlers.entries.map { (name, stats) ->
            ScorecardRow(name, null, listOf(
                "${stats.legalBalls / 6}.${stats.legalBalls % 6}",
                stats.maidens.toString(), stats.runsConceded.toString(), stats.wickets.toString(),
                stats.wides.toString(), stats.noBalls.toString(),
                if (stats.legalBalls == 0) "—" else "%.2f".format(Locale.US, stats.economy)
            ))
        },
        emptyMessage = "No bowling entries yet."
    )
    ScorecardTable(
        title = "Fall of wickets", nameHeading = "Batter",
        headings = listOf("Score", "Over"), numericWeights = listOf(1.3f, 1f),
        emphasizedColumn = 0,
        rows = state.wicketFalls.map { ScorecardRow(it.batter, null, listOf("${it.runs}-${it.wickets}", it.overs)) },
        emptyMessage = "No wickets recorded."
    )
    val currentStand = if (!state.completed && state.striker != null && state.nonStriker != null) {
        listOf(com.fegc.gullycricket.domain.scoring.Partnership(state.striker, state.nonStriker, state.partnershipRuns, state.partnershipBalls))
    } else emptyList()
    ScorecardTable(
        title = "Partnerships", nameHeading = "Batters",
        headings = listOf("Runs", "Balls"), numericWeights = listOf(1f, 1f),
        emphasizedColumn = 0,
        rows = (state.partnerships + currentStand).mapIndexed { index, stand ->
            ScorecardRow(stand.firstBatter + " & " + stand.secondBatter,
                if (index == state.partnerships.size && currentStand.isNotEmpty()) "Current stand" else null,
                listOf(stand.runs.toString(), stand.balls.toString()))
        },
        emptyMessage = "No partnerships recorded."
    )
}

private data class ScorecardRow(
    val name: String,
    val detail: String?,
    val values: List<String>,
    val highlighted: Boolean = false
)

private fun battingRows(state: InningsState): List<ScorecardRow> {
    // Preserve recorded batting order, and include an opener who has yet to face.
    val batters = state.batters.toMutableMap()
    listOfNotNull(state.striker, state.nonStriker).forEach { name ->
        if (name !in batters) batters[name] = BatterStats()
    }
    return batters.entries.map { (name, stats) ->
        val onStrike = !state.completed && name == state.striker && !stats.isOut
        ScorecardRow(
            name = if (onStrike) "$name *" else name,
            detail = when {
                stats.dismissal == DismissalType.RETIRED_HURT -> "Retired hurt"
                stats.isOut -> (stats.dismissal?.name?.lowercase()?.replace('_', ' ') ?: "Out") +
                    (stats.dismissalBowler?.let { " · b $it" } ?: "")
                else -> "Not out"
            },
            values = listOf(stats.runs.toString(), stats.balls.toString(),
                stats.fours.toString(), stats.sixes.toString(),
                if (stats.balls == 0) "—" else "%.1f".format(Locale.US, stats.strikeRate)),
            highlighted = onStrike
        )
    }
}

@Composable
private fun ScorecardTable(
    title: String,
    nameHeading: String,
    headings: List<String>,
    numericWeights: List<Float>,
    emphasizedColumn: Int,
    rows: List<ScorecardRow>,
    emptyMessage: String,
    footer: @Composable () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)) {
        Column {
            Surface(color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                Text(title, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (rows.isEmpty()) {
                Text(emptyMessage, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
            } else {
                // Keep columns aligned on every row. At narrow widths or enlarged
                // system fonts, the entire table scrolls horizontally as one unit.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                    val tableWidth = maxWidth.coerceAtLeast((if (headings.size > 5) 400.dp else 320.dp) * fontScale)
                    Column(Modifier.horizontalScroll(rememberScrollState()).width(tableWidth)) {
                        Row(
                            Modifier.fillMaxWidth().background(colors.surfaceContainerHigh)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(nameHeading, Modifier.weight(3.2f), style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold)
                            headings.forEachIndexed { index, heading ->
                                Text(heading, Modifier.weight(numericWeights[index]),
                                    textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                        rows.forEach { row ->
                            HorizontalDivider(color = colors.outlineVariant)
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(3.2f).padding(end = 6.dp)) {
                                    Text(row.name, style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (row.highlighted) colors.primary else colors.onSurface)
                                    row.detail?.let { detail ->
                                        Text(detail, style = MaterialTheme.typography.labelSmall,
                                            color = if (detail == "Not out") colors.primary else colors.onSurfaceVariant)
                                    }
                                }
                                row.values.forEachIndexed { index, value ->
                                    Text(value, Modifier.weight(numericWeights[index]),
                                        textAlign = TextAlign.End,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = if (index == emphasizedColumn) FontWeight.Bold else FontWeight.Normal,
                                        color = colors.onSurface)
                                }
                            }
                        }
                    }
                }
            }
            footer()
        }
    }
}
