package com.fegc.gullycricket.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.MatchStatus
import com.fegc.gullycricket.domain.model.PlayerProfile
import com.fegc.gullycricket.domain.scoring.BallOutcome
import com.fegc.gullycricket.domain.scoring.BattingEnd
import com.fegc.gullycricket.domain.scoring.Delivery
import com.fegc.gullycricket.domain.scoring.DismissalType
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsAction
import com.fegc.gullycricket.domain.scoring.InningsState
import com.fegc.gullycricket.domain.scoring.estimateChaseWinProbability
import com.fegc.gullycricket.domain.scoring.projectInningsTotal
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScoringScreen(
    viewModel: ScoringViewModel,
    teamViewModel: TeamViewModel,
    publicContentViewModel: PublicContentViewModel?,
    matchId: String,
    onBack: () -> Unit,
    onScorecard: (String) -> Unit
) {
    LaunchedEffect(matchId) { viewModel.selectMatch(matchId) }
    val match by viewModel.selectedMatch.collectAsStateWithLifecycle()
    val teams by teamViewModel.teams.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val emptyPublicContentState = remember {
        MutableStateFlow(PublicContentUiState())
    }
    val publicContentState = publicContentViewModel?.state ?: emptyPublicContentState
    val publicContent by publicContentState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarHostState = rememberAppSnackbarHostState()
    ShowAppErrorSnackbar(
        error,
        snackbarHostState,
        viewModel::clearError
    )
    ShowAppErrorSnackbar(
        publicContent.error,
        snackbarHostState
    ) { publicContentViewModel?.clearError() }
    var dismissalDialog by remember(matchId) { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Live scoring") },
                navigationIcon = { BackIconButton(onBack) },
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
            val chasingTeamId = if (current.secondBattingTeam == current.homeTeam) {
                current.homeTeamId
            } else {
                current.awayTeamId
            }
            val firstBattingTeamId = if (current.firstBattingTeam == current.homeTeam) {
                current.homeTeamId
            } else {
                current.awayTeamId
            }
            val activeBatters = if (current.currentInningsNumber == 1) firstBattingTeamId else chasingTeamId
            val activeBowlers = if (current.currentInningsNumber == 1) chasingTeamId else firstBattingTeamId
            ScoringContent(
                match = current,
                activeBatters = teams.firstOrNull { it.id == activeBatters }?.players.orEmpty(),
                activeBowlers = teams.firstOrNull { it.id == activeBowlers }?.players.orEmpty(),
                chaseBatters = teams.firstOrNull { it.id == chasingTeamId }?.players.orEmpty(),
                chaseBowlers = teams.firstOrNull { it.id == firstBattingTeamId }?.players.orEmpty(),
                error = error,
                isBusy = isBusy,
                onClearError = viewModel::clearError,
                onAction = { action ->
                    viewModel.record(matchId, action) {
                        publicContentViewModel?.updateLiveScore(matchId)
                    }
                },
                onUndo = {
                    viewModel.undo(matchId) {
                        publicContentViewModel?.updateLiveScore(matchId)
                    }
                },
                onStartSecondInnings = { striker, nonStriker, bowler ->
                    viewModel.startSecondInnings(matchId, striker, nonStriker, bowler) {
                        publicContentViewModel?.updateLiveScore(matchId)
                    }
                },
                onShowDismissal = { dismissalDialog = true },
                modifier = Modifier.padding(padding)
            )
            if (dismissalDialog && !current.innings.completed) {
                DismissalDialog(
                    state = current.innings,
                    onDismiss = { dismissalDialog = false },
                    onConfirm = { delivery ->
                        viewModel.record(matchId, InningsAction.Ball(delivery)) {
                            publicContentViewModel?.updateLiveScore(matchId)
                        }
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
    activeBatters: List<PlayerProfile>,
    activeBowlers: List<PlayerProfile>,
    chaseBatters: List<PlayerProfile>,
    chaseBowlers: List<PlayerProfile>,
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
        !state.bowler.isNullOrBlank() &&
        !state.completed &&
        !overNeedsBowler
    var nextBowler by remember(match.id, state.lastOverBowler) { mutableStateOf("") }
    var nextStriker by remember(match.id, state.striker) { mutableStateOf("") }
    var nextNonStriker by remember(match.id, state.nonStriker) { mutableStateOf("") }
    var chaseStriker by remember(match.id) { mutableStateOf("") }
    var chaseNonStriker by remember(match.id) { mutableStateOf("") }
    var chaseBowler by remember(match.id) { mutableStateOf("") }
    var extraDialog by remember(match.id) { mutableStateOf(false) }
    val eligibleBatters = activeBatters.filter { player ->
        listOfNotNull(state.striker, state.nonStriker).none { it.equals(player.name, true) } &&
            state.batters.entries.none { (name, stats) ->
                name.equals(player.name, true) && (stats.isOut || stats.dismissal != DismissalType.RETIRED_HURT)
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${match.homeTeam} vs ${match.awayTeam}", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge)
            MatchStatusPill(match.status)
        }
        if (match.status == MatchStatus.AWAITING_SECOND_INNINGS) {
            SecondInningsStartCard(
                match = match,
                batters = chaseBatters,
                bowlers = chaseBowlers,
                striker = chaseStriker,
                nonStriker = chaseNonStriker,
                bowler = chaseBowler,
                error = error,
                isBusy = isBusy,
                onStrikerChange = {
                    chaseStriker = it
                    onClearError()
                },
                onNonStrikerChange = {
                    chaseNonStriker = it
                    onClearError()
                },
                onBowlerChange = {
                    chaseBowler = it
                    onClearError()
                },
                onStart = {
                    onStartSecondInnings(
                        chaseStriker.trim(),
                        chaseNonStriker.trim(),
                        chaseBowler.trim()
                    )
                }
            )
            OutlinedButton(onClick = onUndo, enabled = !isBusy && state.ballOutcomes.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()) { Text("Correct last ball of first innings") }
        }
        ScoreSummary(match, state)

        if (match.status != MatchStatus.AWAITING_SECOND_INNINGS && state.completed) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        match.result?.statement ?: "Innings complete",
                        style = MaterialTheme.typography.titleMedium
                    )
                    match.target?.let { Text("Target: $it") }
                }
            }
        } else if (match.status != MatchStatus.AWAITING_SECOND_INNINGS) {
            if (state.freeHit) {
                Text(
                    "FREE HIT",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (state.striker == null) {
                ChaseRosterChips("Available batters", eligibleBatters, nextStriker, state.nonStriker) { nextStriker = it }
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Add striker")
                }
            }
            if (state.nonStriker == null) {
                ChaseRosterChips("Available batters", eligibleBatters, nextNonStriker, state.striker) { nextNonStriker = it }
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Add non-striker")
                }
            }

            if (overNeedsBowler) {
                Text("Over complete — select the next bowler.")
                ChaseRosterChips("Available bowlers", activeBowlers, nextBowler, null) { nextBowler = it }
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Set bowler")
                }
            }

            HorizontalDivider()
            Text("RUNS OFF BAT", style = MaterialTheme.typography.titleMedium)
            listOf(0, 1, 2, 3, 4, 5, 6).chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { runs ->
                        Button(
                            onClick = {
                                onAction(InningsAction.Ball(Delivery(runsOffBat = runs)))
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 58.dp),
                            enabled = canScore,
                            shape = RoundedCornerShape(14.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = when (runs) {
                                    4 -> MaterialTheme.colorScheme.primary
                                    6 -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = when (runs) {
                                    4 -> MaterialTheme.colorScheme.onPrimary
                                    6 -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        ) {
                            Text(if (runs == 0) "Dot" else runs.toString(),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            HorizontalDivider()
            Text("EXTRAS", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onAction(InningsAction.Ball(Delivery(extraType = ExtraType.WIDE)))
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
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
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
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
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    enabled = canScore
                ) { Text("Leg bye") }
            }
            OutlinedButton(onClick = { extraDialog = true }, enabled = canScore, modifier = Modifier.fillMaxWidth()) {
                Text("More extras · multiple wides, byes or leg byes")
            }
            Text("NO-BALL (RUNS OFF BAT)", style = MaterialTheme.typography.titleSmall)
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
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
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
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    enabled = canScore
                ) { Text("Wicket") }
                OutlinedButton(
                    onClick = onUndo,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    enabled = !isBusy && state.ballOutcomes.isNotEmpty()
                ) {
                    Text("Undo")
                }
            }
        }

        if (state.overRuns.isNotEmpty() || match.firstInnings.ballOutcomes.isNotEmpty()) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Match insights", style = MaterialTheme.typography.titleLarge)
                    if (state.overRuns.isNotEmpty()) ManhattanChart(state.overRuns)
                    if (match.firstInnings.ballOutcomes.isNotEmpty()) WormChart(match)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    if (extraDialog && canScore) {
        MultipleExtrasDialog(
            onDismiss = { extraDialog = false },
            onConfirm = { delivery ->
                extraDialog = false
                onAction(InningsAction.Ball(delivery))
            }
        )
    }
}

@Composable
private fun MultipleExtrasDialog(onDismiss: () -> Unit, onConfirm: (Delivery) -> Unit) {
    var type by remember { mutableStateOf(ExtraType.WIDE) }
    var runs by remember { mutableStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record extras") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(ExtraType.WIDE, ExtraType.BYE, ExtraType.LEG_BYE).forEach { option ->
                    FilterChip(selected = type == option, onClick = { type = option },
                        label = { Text(option.name.lowercase().replace('_', ' ')) })
                }
                Text(if (type == ExtraType.WIDE) "Total wides (includes the automatic wide)" else "Runs completed")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { total ->
                        FilterChip(selected = runs == total, onClick = { runs = total }, label = { Text(total.toString()) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(Delivery(extraType = type, extraRuns = if (type == ExtraType.WIDE) runs - 1 else runs))
            }) { Text("Record $runs") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SecondInningsStartCard(
    match: MatchSession,
    batters: List<PlayerProfile>,
    bowlers: List<PlayerProfile>,
    striker: String,
    nonStriker: String,
    bowler: String,
    error: String?,
    isBusy: Boolean,
    onStrikerChange: (String) -> Unit,
    onNonStrikerChange: (String) -> Unit,
    onBowlerChange: (String) -> Unit,
    onStart: () -> Unit
) {
    val duplicateBatters = striker.isNotBlank() &&
        striker.trim().equals(nonStriker.trim(), ignoreCase = true)
    val canStart = !isBusy &&
        striker.isNotBlank() &&
        nonStriker.isNotBlank() &&
        bowler.isNotBlank() &&
        !duplicateBatters
    val chaseTarget = match.target ?: match.firstInnings.runs + 1
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SECOND INNINGS", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    Text("Time to chase", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold)
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text("INNINGS BREAK", modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("TARGET", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("$chaseTarget", style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${match.secondBattingTeam} need $chaseTarget to win",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(match.firstBattingTeam, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${match.firstInnings.runs}/${match.firstInnings.wickets}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${match.firstInnings.overs} overs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            Text("OPENING BATTERS", style = MaterialTheme.typography.labelLarge)
            ChaseRosterChips(
                title = "Striker · on strike",
                players = batters,
                selectedPlayer = striker,
                excludedPlayer = nonStriker,
                onSelect = onStrikerChange
            )
            OutlinedTextField(
                value = striker, onValueChange = onStrikerChange,
                label = { Text("Opening striker") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            ChaseRosterChips(
                title = "Non-striker",
                players = batters,
                selectedPlayer = nonStriker,
                excludedPlayer = striker,
                onSelect = onNonStrikerChange
            )
            OutlinedTextField(
                value = nonStriker, onValueChange = onNonStrikerChange,
                label = { Text("Opening non-striker") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            HorizontalDivider()
            Text("OPENING BOWLER", style = MaterialTheme.typography.labelLarge)
            ChaseRosterChips(
                title = "Choose from the fielding team",
                players = bowlers,
                selectedPlayer = bowler,
                excludedPlayer = null,
                onSelect = onBowlerChange
            )
            OutlinedTextField(
                value = bowler, onValueChange = onBowlerChange,
                label = { Text("Opening bowler") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (duplicateBatters) {
                Text("Select two different opening batters.",
                    color = MaterialTheme.colorScheme.error)
            } else if (striker.isBlank() || nonStriker.isBlank() || bowler.isBlank()) {
                Text("Choose all three players to begin the chase.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = onStart,
                enabled = canStart,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                if (isBusy) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Starting second innings…")
                } else {
                    Text("Start second innings", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ChaseRosterChips(
    title: String,
    players: List<PlayerProfile>,
    selectedPlayer: String,
    excludedPlayer: String?,
    onSelect: (String) -> Unit
) {
    if (players.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            players.forEach { player ->
                val isExcluded = excludedPlayer?.equals(player.name, ignoreCase = true) == true
                FilterChip(
                    selected = selectedPlayer.equals(player.name, ignoreCase = true),
                    enabled = !isExcluded,
                    onClick = { onSelect(player.name) },
                    label = {
                        Text(
                            player.jerseyNumber?.let { "#$it ${player.name}" } ?: player.name
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun ScoreSummary(match: MatchSession, state: InningsState) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        match.battingTeam.take(2).uppercase(Locale.getDefault()),
                        color = colors.onPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(match.battingTeam, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "INNINGS ${match.currentInningsNumber}  •  ${state.overs} / ${match.oversLimit} OVERS",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                }
                Text(
                    when (match.status) {
                        MatchStatus.IN_PROGRESS -> "LIVE"
                        MatchStatus.AWAITING_SECOND_INNINGS -> "INNINGS BREAK"
                        MatchStatus.COMPLETED -> "FINAL"
                    },
                    color = colors.primary,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            AnimatedContent(targetState = state.runs to state.wickets, label = "live-score") { score ->
                Text(
                    "${score.first}/${score.second}",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("CRR ${"%.2f".format(Locale.US, state.runRate)}")
                Text("Overs ${state.overs}")
                match.target?.let { Text("Target $it") }
            }

            if (match.currentInningsNumber == 2 && !state.completed) {
                match.target?.let { target ->
                    val ballsRemaining = (match.oversLimit * 6 - state.legalBalls).coerceAtLeast(0)
                    val runsNeeded = (target - state.runs).coerceAtLeast(0)
                    val requiredRate =
                        if (ballsRemaining == 0) 0.0 else runsNeeded * 6.0 / ballsRemaining
                    val probability = estimateChaseWinProbability(
                        target = target,
                        runs = state.runs,
                        legalBalls = state.legalBalls,
                        oversLimit = match.oversLimit,
                        wicketLimit = match.wicketLimit,
                        wickets = state.wickets
                    )
                    Text(
                        "Need $runsNeeded from $ballsRemaining balls  •  RRR ${
                            "%.2f".format(Locale.US, requiredRate)
                        }",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${(probability * 100).roundToInt()}% chase estimate",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("— heuristic", style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else if (match.currentInningsNumber == 1 && !state.completed) {
                projectInningsTotal(state.runs, state.legalBalls, match.oversLimit)?.let {
                    Text("Projected total $it", style = MaterialTheme.typography.titleSmall)
                }
            }

            if (!state.completed) {
                listOf(state.striker to true, state.nonStriker to false).forEach { (name, onStrike) ->
                    val batter = name?.let { state.batters[it] }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text((name ?: "Select batter") + if (onStrike) " *" else "",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (onStrike) colors.primary else colors.onSurface,
                            modifier = Modifier.weight(1f))
                        Text("${batter?.runs ?: 0} (${batter?.balls ?: 0})",
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                val bowlerStats = state.bowler?.let { state.bowlers[it] }
                Text("Bowler · ${state.bowler ?: "Select bowler"}  ${bowlerStats?.wickets ?: 0}/${bowlerStats?.runsConceded ?: 0}",
                    style = MaterialTheme.typography.bodyMedium)
                PartnershipSummary(state)
            }

            RecentBalls(state.ballOutcomes.takeLast(8))
 
            val extraTotal = state.extras.values.sum()
            Text(
                "Extras $extraTotal  (Wd ${state.extras[ExtraType.WIDE] ?: 0}, " +
                    "Nb ${state.extras[ExtraType.NO_BALL] ?: 0}, " +
                    "B ${state.extras[ExtraType.BYE] ?: 0}, " +
                    "Lb ${state.extras[ExtraType.LEG_BYE] ?: 0})",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            match.venue.takeIf { it.isNotBlank() }?.let {
                Text("Venue: $it", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun PartnershipSummary(state: InningsState) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("CURRENT PARTNERSHIP", style = MaterialTheme.typography.labelMedium)
            Text(
                "${state.partnershipRuns} runs  •  ${state.partnershipBalls} balls",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            val strikerRuns = state.striker?.let { state.batters[it]?.runs } ?: 0
            val nonStrikerRuns = state.nonStriker?.let { state.batters[it]?.runs } ?: 0
            Text(
                "${state.striker ?: "Batter"} $strikerRuns  ·  " +
                    "${state.nonStriker ?: "Batter"} $nonStrikerRuns",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RecentBalls(outcomes: List<BallOutcome>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("RECENT BALLS", style = MaterialTheme.typography.labelMedium)
        if (outcomes.isEmpty()) {
            Text("Ball-by-ball updates will appear here", style = MaterialTheme.typography.bodySmall)
        } else {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                outcomes.forEach { outcome ->
                    val background = when {
                        outcome.isWicket -> MaterialTheme.colorScheme.errorContainer
                        outcome.label == "4" -> MaterialTheme.colorScheme.primaryContainer
                        outcome.label == "6" -> MaterialTheme.colorScheme.tertiaryContainer
                        outcome.label.startsWith("Wd") || outcome.label.startsWith("Nb") ||
                            outcome.label.startsWith("B") || outcome.label.startsWith("Lb") ->
                            MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    }
                    Surface(
                        color = background,
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Text(
                            outcome.label,
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ManhattanChart(overRuns: List<Int>) {
    val maxRuns = overRuns.maxOrNull()?.coerceAtLeast(1) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("RUNS PER OVER", style = MaterialTheme.typography.labelMedium)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            overRuns.forEachIndexed { index, runs ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$runs", style = MaterialTheme.typography.labelSmall)
                    Box(
                        Modifier
                            .width(22.dp)
                            .height((72f * runs / maxRuns).coerceAtLeast(4f).dp)
                            .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Text("${index + 1}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun WormChart(match: MatchSession) {
    val colors = MaterialTheme.colorScheme
    val first = match.firstInnings.overRuns.runningFold(0, Int::plus).drop(1)
    val second = match.secondInnings?.overRuns?.runningFold(0, Int::plus)?.drop(1).orEmpty()
    val maxOvers = maxOf(first.size, second.size).coerceAtLeast(1)
    val maxScore = (first + second).maxOrNull()?.coerceAtLeast(1) ?: 1

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("MATCH WORM", style = MaterialTheme.typography.labelMedium)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .padding(8.dp)
        ) {
            val horizontalStep = size.width / maxOvers.coerceAtLeast(1)
            val verticalStep = size.height / 4
            for (line in 1..3) {
                val y = verticalStep * line
                drawLine(colors.outlineVariant, start = androidx.compose.ui.geometry.Offset(0f, y), end = androidx.compose.ui.geometry.Offset(size.width, y))
            }

            fun drawSeries(values: List<Int>, color: Color) {
                if (values.isEmpty()) return
                val path = Path()
                values.forEachIndexed { index, score ->
                    val x = if (maxOvers == 1) size.width else horizontalStep * index
                    val y = size.height - (score.toFloat() / maxScore * size.height)
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                if (values.size == 1) {
                    val y = size.height - (values.first().toFloat() / maxScore * size.height)
                    drawCircle(color, radius = 4.dp.toPx(), center = androidx.compose.ui.geometry.Offset(0f, y))
                } else {
                    drawPath(path, color = color, style = Stroke(width = 3.dp.toPx()))
                }
            }

            drawSeries(first, colors.primary)
            drawSeries(second, colors.tertiary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("${match.firstBattingTeam}", color = colors.primary, style = MaterialTheme.typography.labelSmall)
            if (second.isNotEmpty()) {
                Text("${match.secondBattingTeam}", color = colors.tertiary, style = MaterialTheme.typography.labelSmall)
            }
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
