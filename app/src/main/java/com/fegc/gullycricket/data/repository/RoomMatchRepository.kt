package com.fegc.gullycricket.data.repository

import androidx.room.withTransaction
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.InningsEntity
import com.fegc.gullycricket.data.local.MatchActionEntity
import com.fegc.gullycricket.data.local.MatchEntity
import com.fegc.gullycricket.data.local.MatchWithData
import com.fegc.gullycricket.data.sync.MatchSyncScheduler
import com.fegc.gullycricket.domain.model.BallType
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.MatchStatus
import com.fegc.gullycricket.domain.model.calculateMatchResult
import com.fegc.gullycricket.domain.model.NewMatch
import com.fegc.gullycricket.domain.model.TossDecision
import com.fegc.gullycricket.domain.repository.MatchRepository
import com.fegc.gullycricket.domain.scoring.BattingEnd
import com.fegc.gullycricket.domain.scoring.Delivery
import com.fegc.gullycricket.domain.scoring.DismissalType
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsAction
import com.fegc.gullycricket.domain.scoring.InningsRules
import com.fegc.gullycricket.domain.scoring.InningsState
import com.fegc.gullycricket.domain.scoring.applyAction
import com.fegc.gullycricket.domain.scoring.replayActions
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomMatchRepository @Inject constructor(
    private val database: CricketDatabase,
    private val matchSyncScheduler: MatchSyncScheduler
) : MatchRepository {
    private val dao = database.matchDao()
    private val syncOutboxDao = database.syncOutboxDao()

    override fun observeMatches(): Flow<List<MatchSession>> =
        dao.observeMatchesWithData().map { matches ->
            matches.map(::toSession)
        }

    override fun observeMatch(matchId: String): Flow<MatchSession?> =
        dao.observeMatchWithData(matchId).map { match ->
            match?.let(::toSession)
        }

    override fun observeMatchBackupPending(matchId: String): Flow<Boolean?> =
        syncOutboxDao.observeMatchPending(matchId)

    override suspend fun createMatch(match: NewMatch): String {
        val id = UUID.randomUUID().toString()
        val homeTeam = match.homeTeam.trim()
        val awayTeam = match.awayTeam.trim()
        val tossWinner = if (match.tossWinner.trim().equals(homeTeam, ignoreCase = true)) {
            homeTeam
        } else {
            awayTeam
        }
        val battingFirst = if (match.tossDecision == TossDecision.BAT) {
            tossWinner
        } else {
            otherTeam(tossWinner, homeTeam, awayTeam)
        }
        val firstBowler = otherTeam(battingFirst, homeTeam, awayTeam)
        val ownerUid = matchSyncScheduler.currentAccountId()

        database.withTransaction {
            match.homeTeamId?.let { teamId ->
                val team = requireNotNull(database.teamDao().getTeam(teamId)) {
                    "Selected home team was not found"
                }
                require(team.name.equals(homeTeam, ignoreCase = true)) {
                    "Home team name does not match the saved team"
                }
            }
            match.awayTeamId?.let { teamId ->
                val team = requireNotNull(database.teamDao().getTeam(teamId)) {
                    "Selected away team was not found"
                }
                require(team.name.equals(awayTeam, ignoreCase = true)) {
                    "Away team name does not match the saved team"
                }
            }
            match.tournamentId?.let { tournamentId ->
                val teamIds = listOfNotNull(match.homeTeamId, match.awayTeamId).distinct()
                require(teamIds.size == 2) {
                    "Choose two saved tournament teams before creating this match"
                }
                require(
                    database.tournamentDao()
                        .countParticipatingTeams(tournamentId, teamIds) == 2
                ) { "Both teams must belong to the selected tournament" }
            }
            dao.insertMatch(
                MatchEntity(
                    id = id,
                    homeTeam = homeTeam,
                    awayTeam = awayTeam,
                    homeTeamId = match.homeTeamId,
                    awayTeamId = match.awayTeamId,
                    tournamentId = match.tournamentId,
                    oversLimit = match.overs,
                    wicketLimit = match.wicketLimit,
                    venue = match.venue.trim(),
                    ballType = match.ballType.name,
                    tossWinner = tossWinner,
                    tossDecision = match.tossDecision.name,
                    currentInningsNumber = 1,
                    createdAt = System.currentTimeMillis(),
                    ownerUid = ownerUid
                )
            )
            dao.insertInnings(
                InningsEntity(
                    matchId = id,
                    number = 1,
                    battingTeam = battingFirst,
                    striker = match.striker.trim(),
                    nonStriker = match.nonStriker.trim(),
                    openingBowler = match.openingBowler.trim().ifBlank { firstBowler },
                    target = null
                )
            )
            if (ownerUid != null) {
                syncOutboxDao.markPending(id, System.currentTimeMillis())
            }
        }
        matchSyncScheduler.enqueueForCurrentAccount()
        return id
    }

    override suspend fun claimUnassignedMatch(matchId: String) {
        val accountId = requireNotNull(matchSyncScheduler.currentAccountId()) {
            "Sign in before associating a local match with your account"
        }
        database.withTransaction {
            val match = requireNotNull(dao.getMatch(matchId)) { "Match was not found" }
            require(match.ownerUid == null || match.ownerUid == accountId) {
                "This match is already associated with another account"
            }
            if (match.ownerUid == null) {
                check(dao.claimUnassignedMatch(matchId, accountId) == 1) {
                    "Match ownership changed before it could be claimed"
                }
                syncOutboxDao.markPending(matchId, System.currentTimeMillis())
            }
        }
        matchSyncScheduler.enqueueForCurrentAccount()
    }

    override suspend fun recordAction(matchId: String, action: InningsAction) {
        database.withTransaction {
            val match = requireNotNull(dao.getMatch(matchId)) { "Match was not found" }
            val innings = dao.getInnings(matchId)
                .firstOrNull { it.number == match.currentInningsNumber }
                ?: error("The active innings was not found")
            val actions = dao.getActions(matchId, innings.number)
            val state = replayActions(
                actions.map { it.toAction() },
                rulesFor(match, innings),
                innings.toInitialState()
            )
            com.fegc.gullycricket.domain.scoring.validateNewScoringAction(state, action)
            applyAction(state, action, rulesFor(match, innings))
            val nextSequence = (actions.lastOrNull()?.sequence ?: -1) + 1
            dao.insertAction(action.toEntity(matchId, innings.number, nextSequence))
            if (match.ownerUid != null) {
                syncOutboxDao.markPending(matchId, System.currentTimeMillis())
            }
        }
        matchSyncScheduler.enqueueForCurrentAccount()
    }

    override suspend fun undoLastAction(matchId: String) {
        database.withTransaction {
            val match = requireNotNull(dao.getMatch(matchId)) { "Match was not found" }
            val actions = dao.getActions(matchId, match.currentInningsNumber)
            val lastBallSequence = actions.lastOrNull { it.actionType == ACTION_BALL }?.sequence
                ?: throw IllegalStateException("There is no ball to undo")
            dao.deleteActionsFrom(matchId, match.currentInningsNumber, lastBallSequence)
            if (match.ownerUid != null) {
                syncOutboxDao.markPending(matchId, System.currentTimeMillis())
            }
        }
        matchSyncScheduler.enqueueForCurrentAccount()
    }

    override suspend fun startSecondInnings(
        matchId: String,
        striker: String,
        nonStriker: String,
        openingBowler: String
    ) {
        database.withTransaction {
            val match = requireNotNull(dao.getMatch(matchId)) { "Match was not found" }
            require(match.currentInningsNumber == 1) { "The second innings has already started" }
            require(striker.isNotBlank()) { "Enter an opening striker" }
            require(nonStriker.isNotBlank()) { "Enter an opening non-striker" }
            require(openingBowler.isNotBlank()) { "Enter an opening bowler" }
            require(!striker.trim().equals(nonStriker.trim(), ignoreCase = true)) {
                "The opening batters must be different"
            }
            val first = dao.getInnings(matchId).firstOrNull { it.number == 1 }
                ?: error("The first innings was not found")
            val firstActions = dao.getActions(matchId, 1)
            val firstState = replayActions(
                firstActions.map { it.toAction() },
                rulesFor(match, first),
                first.toInitialState()
            )
            require(firstState.completed) { "Complete the first innings before starting the chase" }

            val chasingTeam = otherTeam(first.battingTeam, match.homeTeam, match.awayTeam)
            dao.insertInnings(
                InningsEntity(
                    matchId = matchId,
                    number = 2,
                    battingTeam = chasingTeam,
                    striker = striker.trim(),
                    nonStriker = nonStriker.trim(),
                    openingBowler = openingBowler.trim(),
                    target = firstState.runs + 1
                )
            )
            dao.setCurrentInnings(matchId, 2)
            if (match.ownerUid != null) {
                syncOutboxDao.markPending(matchId, System.currentTimeMillis())
            }
        }
        matchSyncScheduler.enqueueForCurrentAccount()
    }

    private fun toSession(matchData: MatchWithData): MatchSession {
        val match = matchData.match
        val inningsByNumber = matchData.innings.associateBy(InningsEntity::number)
        val first = requireNotNull(inningsByNumber[1]) { "The first innings was not found" }
        val second = inningsByNumber[2]
        val firstState = stateFor(match, first, matchData.actions)
        val secondState = second?.let { stateFor(match, it, matchData.actions) }
        val activeInnings = requireNotNull(inningsByNumber[match.currentInningsNumber]) {
            "The active innings was not found"
        }
        val activeState = if (match.currentInningsNumber == 1) firstState else requireNotNull(secondState)
        val status = when {
            match.currentInningsNumber == 1 && firstState.completed ->
                MatchStatus.AWAITING_SECOND_INNINGS
            match.currentInningsNumber == 2 && secondState?.completed == true ->
                MatchStatus.COMPLETED
            else -> MatchStatus.IN_PROGRESS
        }

        return MatchSession(
            id = match.id,
            homeTeam = match.homeTeam,
            awayTeam = match.awayTeam,
            oversLimit = match.oversLimit,
            wicketLimit = match.wicketLimit,
            venue = match.venue,
            ballType = BallType.valueOf(match.ballType),
            createdAt = match.createdAt,
            status = status,
            homeTeamId = match.homeTeamId,
            awayTeamId = match.awayTeamId,
            tournamentId = match.tournamentId,
            tossWinner = match.tossWinner,
            tossDecision = TossDecision.valueOf(match.tossDecision),
            battingTeam = activeInnings.battingTeam,
            currentInningsNumber = match.currentInningsNumber,
            firstBattingTeam = first.battingTeam,
            secondBattingTeam = second?.battingTeam
                ?: otherTeam(first.battingTeam, match.homeTeam, match.awayTeam),
            innings = activeState,
            firstInnings = firstState,
            secondInnings = secondState,
            target = when {
                match.currentInningsNumber == 2 -> activeInnings.target
                status == MatchStatus.AWAITING_SECOND_INNINGS -> firstState.runs + 1
                else -> null
            },
            result = if (status == MatchStatus.COMPLETED) {
                val secondInnings = requireNotNull(second)
                val completedSecond = requireNotNull(secondState)
                calculateMatchResult(
                    firstBattingTeam = first.battingTeam,
                    secondBattingTeam = secondInnings.battingTeam,
                    firstInningsRuns = firstState.runs,
                    secondInningsRuns = completedSecond.runs,
                    secondInningsWickets = completedSecond.wickets,
                    wicketLimit = match.wicketLimit
                )
            } else {
                null
            },
            ownerUid = match.ownerUid
        )
    }

    private fun stateFor(
        match: MatchEntity,
        innings: InningsEntity,
        allActions: List<MatchActionEntity>
    ): InningsState = replayActions(
        allActions
            .asSequence()
            .filter { it.inningsNumber == innings.number }
            .sortedBy(MatchActionEntity::sequence)
            .map { it.toAction() }
            .asIterable(),
        rulesFor(match, innings),
        innings.toInitialState()
    )

    private fun rulesFor(match: MatchEntity, innings: InningsEntity) = InningsRules(
        oversLimit = match.oversLimit,
        wicketLimit = match.wicketLimit,
        target = innings.target
    )

    private fun InningsEntity.toInitialState() = InningsState(
        striker = striker,
        nonStriker = nonStriker,
        bowler = openingBowler
    )

    private fun InningsAction.toEntity(
        matchId: String,
        inningsNumber: Int,
        sequence: Int
    ): MatchActionEntity = when (this) {
        is InningsAction.Ball -> MatchActionEntity(
            matchId = matchId,
            inningsNumber = inningsNumber,
            sequence = sequence,
            actionType = ACTION_BALL,
            runsOffBat = delivery.runsOffBat,
            extraType = delivery.extraType.name,
            extraRuns = delivery.extraRuns,
            dismissal = delivery.dismissal?.name,
            dismissedBatter = delivery.dismissedBatter
        )
        is InningsAction.BatterSelected -> MatchActionEntity(
            matchId = matchId,
            inningsNumber = inningsNumber,
            sequence = sequence,
            actionType = ACTION_BATTER,
            batterName = name,
            batterEnd = end.name
        )
        is InningsAction.BowlerSelected -> MatchActionEntity(
            matchId = matchId,
            inningsNumber = inningsNumber,
            sequence = sequence,
            actionType = ACTION_BOWLER,
            bowlerName = name
        )
    }

    private fun MatchActionEntity.toAction(): InningsAction = when (actionType) {
        ACTION_BALL -> InningsAction.Ball(
            Delivery(
                runsOffBat = runsOffBat,
                extraType = ExtraType.valueOf(requireNotNull(extraType)),
                extraRuns = extraRuns,
                dismissal = dismissal?.let { DismissalType.valueOf(it) },
                dismissedBatter = dismissedBatter
            )
        )
        ACTION_BATTER -> InningsAction.BatterSelected(
            name = requireNotNull(batterName),
            end = BattingEnd.valueOf(requireNotNull(batterEnd))
        )
        ACTION_BOWLER -> InningsAction.BowlerSelected(requireNotNull(bowlerName))
        else -> error("Unknown match action: $actionType")
    }

    private fun otherTeam(team: String, homeTeam: String, awayTeam: String): String =
        if (team.equals(homeTeam, ignoreCase = true)) awayTeam else homeTeam

    private companion object {
        const val ACTION_BALL = "BALL"
        const val ACTION_BATTER = "BATTER"
        const val ACTION_BOWLER = "BOWLER"
    }
}
