package com.fegc.gullycricket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.scoring.BattingEnd
import com.fegc.gullycricket.domain.scoring.Delivery
import com.fegc.gullycricket.domain.scoring.DismissalType
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsAction
import com.fegc.gullycricket.domain.scoring.InningsState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScoringScreen(
    viewModel: ScoringViewModel,
    matchId: String,
    onBack: () -> Unit,
    onScorecard: (String) -> Unit
) {
    LaunchedEffect(matchId) { viewModel.selectMatch(matchId) }
    val match by viewModel.selectedMatch.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    var dismissalDialog by remember(matchId) { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Live scoring") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    TextButton(onClick = { onScorecard(matchId) }) {
                        Text("Scorecard")
                    }
                }
            )
        }
    ) { padding ->
        if (match == null || match?.id != matchId) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("Loading saved match…")
            }
        } else {
            val current = requireNotNull(match)
            ScoringContent(
                match = current,
                error = error,
                isBusy = isBusy,
                onClearError = viewModel::clearError,
                onAction = { viewModel.record(matchId, it) },
                onUndo = { viewModel.undo(matchId) },
                onStartSecondInnings = { striker, nonStriker, bowler ->
                    viewModel.startSecondInnings(matchId, striker, nonStriker, bowler)
                },
                onShowDismissal = { dismissalDialog = true },
                modifier = Modifier.padding(padding)
            )
            if (dismissalDialog && !current.innings.completed) {
                DismissalDialog(
                    state = current.innings,
                    onDismiss = { dismissalDialog = false },
                    onConfirm = { delivery ->
                        viewModel.record(matchId, InningsAction.Ball(delivery))
                        dismissalDialog = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ScoringContent(
    match: MatchSession,
    error: String?,
    isBusy: Boolean,
    onClearError: () -> Unit,
    onAction: (InningsAction) -> Unit,
    onUndo: () -> Unit,
    onStartSecondInnings: (String, String, String) -> Unit,
    onShowDismissal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state = match.innings
    val overNeedsBowler = state.legalBalls > 0 &&
        state.legalBalls % 6 == 0 &&
        !state.bowlerSelectedForOver &&
        !state.completed
    val canScore = !isBusy &&
        state.striker != null &&
        state.nonStriker != null &&
        !overNeedsBowler
    var nextBowler by remember(match.id, state.lastOverBowler) { mutableStateOf("") }
    var nextStriker by remember(match.id, state.striker) { mutableStateOf("") }
    var nextNonStriker by remember(match.id, state.nonStriker) { mutableStateOf("") }
    var chaseStriker by remember(match.id) { mutableStateOf("") }
    var chaseNonStriker by remember(match.id) { mutableStateOf("") }
    var chaseBowler by remember(match.id) { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "${match.homeTeam} vs ${match.awayTeam}",
            style = MaterialTheme.typography.titleLarge
        )
        ScoreSummary(match, state)

        if (match.status == com.fegc.gullycricket.domain.model.MatchStatus.AWAITING_SECOND_INNINGS) {
            Text(
                "${match.firstBattingTeam} finished on " +
                    "${match.firstInnings.runs}/${match.firstInnings.wickets}. " +
                    "${match.secondBattingTeam} need ${match.target} to win.",
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedTextField(
                value = chaseStriker,
                onValueChange = { chaseStriker = it },
                label = { Text("Chase opening striker") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = chaseNonStriker,
                onValueChange = { chaseNonStriker = it },
                label = { Text("Chase opening non-striker") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = chaseBowler,
                onValueChange = { chaseBowler = it },
                label = { Text("Opening bowler") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onStartSecondInnings(chaseStriker, chaseNonStriker, chaseBowler)
                },
                enabled = !isBusy &&
                chaseStriker.isNotBlank() &&
                    chaseNonStriker.isNotBlank() &&
                    chaseBowler.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Start chase")
            }
        } else if (state.completed) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        match.result?.statement ?: "Innings complete",
                        style = MaterialTheme.typography.titleMedium
                    )
                    match.target?.let { Text("Target: $it") }
                }
            }
        } else {
            if (state.freeHit) {
                Text(
                    "FREE HIT",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (state.striker == null) {
                OutlinedTextField(
                    value = nextStriker,
                    onValueChange = { nextStriker = it },
                    label = { Text("Next striker") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onAction(InningsAction.BatterSelected(nextStriker, BattingEnd.STRIKER))
                        nextStriker = ""
                    },
                    enabled = !isBusy && nextStriker.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add striker")
                }
            }
            if (state.nonStriker == null) {
                OutlinedTextField(
                    value = nextNonStriker,
                    onValueChange = { nextNonStriker = it },
                    label = { Text("Next non-striker") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onAction(
                            InningsAction.BatterSelected(nextNonStriker, BattingEnd.NON_STRIKER)
                        )
                        nextNonStriker = ""
                    },
                    enabled = !isBusy && nextNonStriker.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add non-striker")
                }
            }

            if (overNeedsBowler) {
                Text("Over complete — select the next bowler.")
                OutlinedTextField(
                    value = nextBowler,
                    onValueChange = { nextBowler = it },
                    label = { Text("Next bowler") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onAction(InningsAction.BowlerSelected(nextBowler))
                        nextBowler = ""
                    },
                    enabled = !isBusy && nextBowler.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Set bowler")
                }
            }

            Text("Runs off the bat", style = MaterialTheme.typography.titleMedium)
            listOf(0, 1, 2, 3, 4, 5, 6).chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { runs ->
                        Button(
                            onClick = {
                                onAction(InningsAction.Ball(Delivery(runsOffBat = runs)))
                            },
                            modifier = Modifier.weight(1f),
                            enabled = canScore
                        ) {
                            Text(if (runs == 0) "Dot" else runs.toString())
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text("Extras", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onAction(InningsAction.Ball(Delivery(extraType = ExtraType.WIDE)))
                    },
                    modifier = Modifier.weight(1f),
                    enabled = canScore
                ) { Text("Wide") }
                OutlinedButton(
                    onClick = {
                        onAction(
                            InningsAction.Ball(
                                Delivery(extraType = ExtraType.BYE, extraRuns = 1)
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                    enabled = canScore
                ) { Text("Bye") }
                OutlinedButton(
                    onClick = {
                        onAction(
                            InningsAction.Ball(
                                Delivery(extraType = ExtraType.LEG_BYE, extraRuns = 1)
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                    enabled = canScore
                ) { Text("Leg bye") }
            }
            Text("No-ball (runs off bat)", style = MaterialTheme.typography.titleSmall)
            listOf(0, 1, 2, 3, 4, 5, 6).chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { runs ->
                        OutlinedButton(
                            onClick = {
                                onAction(
                                    InningsAction.Ball(
                                        Delivery(
                                            runsOffBat = runs,
                                            extraType = ExtraType.NO_BALL
                                        )
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                            enabled = canScore
                        ) {
                            Text("Nb +$runs")
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onShowDismissal,
                    modifier = Modifier.weight(1f),
                    enabled = canScore
                ) { Text("Wicket") }
                OutlinedButton(
                    onClick = onUndo,
                    modifier = Modifier.weight(1f),
                    enabled = !isBusy
                ) {
                    Text("Undo")
                }
            }
        }

        error?.let {
            TextButton(onClick = onClearError) {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ScoreSummary(match: MatchSession, state: InningsState) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Innings ${match.currentInningsNumber} — ${match.battingTeam} batting",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "${state.runs}/${state.wickets}",
                style = MaterialTheme.typography.displaySmall
            )
            Text("${state.overs} overs  •  ${match.oversLimit} overs")
            match.target?.let { Text("Target $it") }
            Text("CRR ${"%.2f".format(Locale.US, state.runRate)}")
            if (match.currentInningsNumber == 2 && !state.completed) {
                val ballsRemaining = (match.oversLimit * 6 - state.legalBalls).coerceAtLeast(0)
                val runsNeeded = ((match.target ?: 0) - state.runs).coerceAtLeast(0)
                val requiredRate = if (ballsRemaining == 0) {
                    0.0
                } else {
                    runsNeeded * 6.0 / ballsRemaining
                }
                Text("Need $runsNeeded from $ballsRemaining balls")
                Text("Required rate ${"%.2f".format(Locale.US, requiredRate)}")
            }
            Text("Batting: ${state.striker ?: "Select batter"} / ${state.nonStriker ?: "Select batter"}")
            Text("Bowling: ${state.bowler ?: "Select bowler"}")
            val extraTotal = state.extras.values.sum()
            Text(
                "Extras $extraTotal  (Wd ${state.extras[ExtraType.WIDE] ?: 0}, " +
                    "Nb ${state.extras[ExtraType.NO_BALL] ?: 0}, " +
                    "B ${state.extras[ExtraType.BYE] ?: 0}, " +
                    "Lb ${state.extras[ExtraType.LEG_BYE] ?: 0})"
            )
            match.venue.takeIf { it.isNotBlank() }?.let { Text("Venue: $it") }
        }
    }
}

@Composable
private fun DismissalDialog(
    state: InningsState,
    onDismiss: () -> Unit,
    onConfirm: (Delivery) -> Unit
) {
    val dismissalOptions = if (state.freeHit) {
        listOf(DismissalType.RUN_OUT)
    } else {
        DismissalType.entries
    }
    var dismissal by remember(state.freeHit) {
        mutableStateOf(if (state.freeHit) DismissalType.RUN_OUT else DismissalType.BOWLED)
    }
    var dismissedBatter by remember(state.striker, state.nonStriker) {
        mutableStateOf(state.striker ?: state.nonStriker.orEmpty())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record wicket") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                dismissalOptions.forEach { option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = dismissal == option,
                            onClick = { dismissal = option }
                        )
                        Text(option.name.lowercase().replace('_', ' '))
                    }
                }
                Text("Dismissed batter", style = MaterialTheme.typography.titleSmall)
                listOfNotNull(state.striker, state.nonStriker).forEach { batter ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = dismissedBatter == batter,
                            onClick = { dismissedBatter = batter }
                        )
                        Text(batter)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        Delivery(
                            dismissal = dismissal,
                            dismissedBatter = dismissedBatter
                        )
                    )
                },
                enabled = dismissedBatter.isNotBlank()
            ) { Text("Confirm") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
