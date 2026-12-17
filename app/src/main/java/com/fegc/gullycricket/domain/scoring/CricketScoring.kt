package com.fegc.gullycricket.domain.scoring

enum class ExtraType {
    NONE,
    WIDE,
    NO_BALL,
    BYE,
    LEG_BYE
}

enum class DismissalType {
    BOWLED,
    CAUGHT,
    RUN_OUT,
    STUMPED,
    LBW,
    HIT_WICKET,
    RETIRED_OUT,
    RETIRED_HURT
}

enum class BattingEnd {
    STRIKER,
    NON_STRIKER
}

data class InningsRules(
    val oversLimit: Int,
    val wicketLimit: Int,
    val ballsPerOver: Int = 6,
    val preventConsecutiveBowler: Boolean = false,
    val target: Int? = null
) {
    init {
        require(oversLimit > 0) { "Overs must be greater than zero" }
        require(wicketLimit > 0) { "Wicket limit must be greater than zero" }
        require(ballsPerOver > 0) { "Balls per over must be greater than zero" }
        require(target == null || target > 0) { "Target must be greater than zero" }
    }
}

data class Delivery(
    val runsOffBat: Int = 0,
    val extraType: ExtraType = ExtraType.NONE,
    val extraRuns: Int = 0,
    val dismissal: DismissalType? = null,
    val dismissedBatter: String? = null
) {
    init {
        require(runsOffBat >= 0) { "Runs off the bat cannot be negative" }
        require(extraRuns >= 0) { "Extra runs cannot be negative" }
        require(extraType != ExtraType.WIDE || runsOffBat == 0) {
            "Runs off the bat cannot be scored from a wide"
        }
        require(extraType != ExtraType.NONE || extraRuns == 0) {
            "Extra runs need an extras type"
        }
        require(dismissal == null || !dismissedBatter.isNullOrBlank()) {
            "A dismissed batter must be specified"
        }
        require(dismissal != null || dismissedBatter.isNullOrBlank()) {
            "A dismissed batter requires a dismissal"
        }
    }

    val countedExtras: Int
        get() = when (extraType) {
            ExtraType.WIDE, ExtraType.NO_BALL -> 1 + extraRuns
            ExtraType.BYE, ExtraType.LEG_BYE -> extraRuns
            ExtraType.NONE -> 0
        }

    val totalRuns: Int
        get() = runsOffBat + countedExtras

    val countsAsLegalBall: Boolean
        get() = extraType != ExtraType.WIDE && extraType != ExtraType.NO_BALL

    // Batting balls faced and valid balls in an over are different statistics.
    val countsAsBallFaced: Boolean
        get() = extraType != ExtraType.WIDE

    val runsChargedToBowler: Int
        get() = runsOffBat + if (extraType == ExtraType.WIDE || extraType == ExtraType.NO_BALL) {
            countedExtras
        } else {
            0
        }

    val runsThatRotateStrike: Int
        get() = when (extraType) {
            ExtraType.WIDE, ExtraType.NO_BALL -> runsOffBat + extraRuns
            ExtraType.BYE, ExtraType.LEG_BYE -> extraRuns
            ExtraType.NONE -> runsOffBat
        }
}

data class BatterStats(
    val runs: Int = 0,
    val balls: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val isOut: Boolean = false,
    val dismissal: DismissalType? = null,
    val dismissalBowler: String? = null
) {
    val strikeRate: Double
        get() = if (balls == 0) 0.0 else runs * 100.0 / balls
}

data class BowlerStats(
    val legalBalls: Int = 0,
    val runsConceded: Int = 0,
    val wickets: Int = 0,
    val maidens: Int = 0,
    val wides: Int = 0,
    val noBalls: Int = 0
) {
    val economy: Double
        get() = if (legalBalls == 0) 0.0 else runsConceded * 6.0 / legalBalls
}

data class BallOutcome(
    val runs: Int,
    val label: String,
    val isWicket: Boolean,
    val overNumber: Int
)

data class WicketFall(val batter: String, val runs: Int, val wickets: Int, val overs: String)

data class Partnership(val firstBatter: String, val secondBatter: String, val runs: Int, val balls: Int)

data class InningsState(
    val runs: Int = 0,
    val wickets: Int = 0,
    val legalBalls: Int = 0,
    val striker: String? = null,
    val nonStriker: String? = null,
    val bowler: String? = null,
    val freeHit: Boolean = false,
    val completed: Boolean = false,
    val extras: Map<ExtraType, Int> = emptyMap(),
    val batters: Map<String, BatterStats> = emptyMap(),
    val bowlers: Map<String, BowlerStats> = emptyMap(),
    val currentOverBowlerRuns: Int = 0,
    val lastOverBowler: String? = null,
    val bowlerSelectedForOver: Boolean = false,
    val ballOutcomes: List<BallOutcome> = emptyList(),
    val partnershipRuns: Int = 0,
    val partnershipBalls: Int = 0,
    val wicketFalls: List<WicketFall> = emptyList(),
    val partnerships: List<Partnership> = emptyList()
) {
    val overs: String
        get() = "${legalBalls / 6}.${legalBalls % 6}"

    val runRate: Double
        get() = if (legalBalls == 0) 0.0 else runs * 6.0 / legalBalls

    val overRuns: List<Int>
        get() {
            if (ballOutcomes.isEmpty()) return emptyList()
            val totals = ballOutcomes.groupBy(BallOutcome::overNumber)
                .mapValues { (_, balls) -> balls.sumOf(BallOutcome::runs) }
            return (0..(totals.keys.maxOrNull() ?: 0)).map { totals[it] ?: 0 }
        }
}

sealed interface InningsAction {
    data class Ball(val delivery: Delivery) : InningsAction

    data class BatterSelected(
        val name: String,
        val end: BattingEnd
    ) : InningsAction

    data class BowlerSelected(val name: String) : InningsAction
}

fun applyAction(
    state: InningsState,
    action: InningsAction,
    rules: InningsRules
): InningsState {
    require(!state.completed) { "This innings is already complete" }
    return when (action) {
        is InningsAction.Ball -> applyDelivery(state, action.delivery, rules)
        is InningsAction.BatterSelected -> selectBatter(state, action)
        is InningsAction.BowlerSelected -> selectBowler(state, action.name, rules)
    }
}

fun replayActions(
    actions: Iterable<InningsAction>,
    rules: InningsRules,
    initialState: InningsState = InningsState()
): InningsState = actions.fold(initialState) { state, action -> applyAction(state, action, rules) }

private fun applyDelivery(
    state: InningsState,
    delivery: Delivery,
    rules: InningsRules
): InningsState {
    val striker = requireNotNull(state.striker) { "Select a striker before scoring" }
    require(!state.nonStriker.isNullOrBlank()) { "Select a non-striker before scoring" }
    require(!state.bowler.isNullOrBlank()) { "Select a bowler before scoring" }
    require(
        state.legalBalls == 0 ||
            state.legalBalls % rules.ballsPerOver != 0 ||
            state.bowlerSelectedForOver
    ) { "Select a bowler for the new over before scoring" }
    require(delivery.dismissal == null || !state.freeHit || delivery.dismissal == DismissalType.RUN_OUT) {
        "Only a run out is allowed on a free hit"
    }
    require(
        delivery.extraType != ExtraType.NO_BALL ||
            delivery.dismissal == null ||
            delivery.dismissal == DismissalType.RUN_OUT
    ) { "Only a run out is allowed from a no-ball" }
    require(
        delivery.extraType != ExtraType.WIDE ||
            delivery.dismissal == null ||
            delivery.dismissal == DismissalType.RUN_OUT ||
            delivery.dismissal == DismissalType.STUMPED ||
            delivery.dismissal == DismissalType.HIT_WICKET
    ) { "A wide permits run out, stumped or hit wicket among supported dismissals" }
    require(
        delivery.dismissal == null ||
            delivery.dismissedBatter == striker ||
            delivery.dismissedBatter == state.nonStriker
    ) { "The dismissed batter must be at the crease" }

    val legalBalls = state.legalBalls + if (delivery.countsAsLegalBall) 1 else 0
    val overCompleted = delivery.countsAsLegalBall &&
        legalBalls % rules.ballsPerOver == 0

    var nextStriker = state.striker
    var nextNonStriker = state.nonStriker
    if (delivery.runsThatRotateStrike % 2 == 1) {
        nextStriker = state.nonStriker
        nextNonStriker = state.striker
    }
    if (overCompleted) {
        val oldStriker = nextStriker
        nextStriker = nextNonStriker
        nextNonStriker = oldStriker
    }

    val batterStats = state.batters.toMutableMap()
    // Register both openers before the first delivery, preserving batting order.
    listOfNotNull(state.striker, state.nonStriker).forEach { name ->
        if (name !in batterStats) batterStats[name] = BatterStats()
    }
    val creditedBowler = delivery.dismissal?.takeUnless {
        it in setOf(DismissalType.RUN_OUT, DismissalType.RETIRED_OUT, DismissalType.RETIRED_HURT)
    }?.let { state.bowler }
    val strikerStats = batterStats[striker] ?: BatterStats()
    batterStats[striker] = strikerStats.copy(
        runs = strikerStats.runs + delivery.runsOffBat,
        balls = strikerStats.balls + if (delivery.countsAsBallFaced) 1 else 0,
        fours = strikerStats.fours + if (delivery.runsOffBat == 4) 1 else 0,
        sixes = strikerStats.sixes + if (delivery.runsOffBat == 6) 1 else 0,
        isOut = strikerStats.isOut ||
            delivery.dismissal != null &&
            delivery.dismissal != DismissalType.RETIRED_HURT &&
            delivery.dismissedBatter == striker,
        dismissal = if (delivery.dismissedBatter == striker) delivery.dismissal else strikerStats.dismissal,
        dismissalBowler = if (delivery.dismissedBatter == striker) creditedBowler else strikerStats.dismissalBowler
    )
    if (delivery.dismissal != null && delivery.dismissedBatter != striker) {
        delivery.dismissedBatter?.let { dismissedBatter ->
            val dismissedStats = batterStats[dismissedBatter] ?: BatterStats()
            batterStats[dismissedBatter] = dismissedStats.copy(
                isOut = delivery.dismissal != DismissalType.RETIRED_HURT,
                dismissal = delivery.dismissal,
                dismissalBowler = creditedBowler
            )
        }
    }

    val bowlerName = requireNotNull(state.bowler)
    val previousBowlerStats = state.bowlers[bowlerName] ?: BowlerStats()
    val bowlerStats = previousBowlerStats.copy(
        legalBalls = previousBowlerStats.legalBalls +
            if (delivery.countsAsLegalBall) 1 else 0,
        runsConceded = previousBowlerStats.runsConceded + delivery.runsChargedToBowler,
        wickets = previousBowlerStats.wickets +
            if (delivery.dismissal != null && delivery.dismissal !in setOf(
                DismissalType.RUN_OUT,
                DismissalType.RETIRED_OUT,
                DismissalType.RETIRED_HURT
            )) 1 else 0,
        maidens = previousBowlerStats.maidens +
            if (overCompleted && state.currentOverBowlerRuns + delivery.runsChargedToBowler == 0) 1 else 0,
        wides = previousBowlerStats.wides + if (delivery.extraType == ExtraType.WIDE) delivery.countedExtras else 0,
        noBalls = previousBowlerStats.noBalls + if (delivery.extraType == ExtraType.NO_BALL) delivery.countedExtras else 0
    )
    val nextBowlerRuns = state.currentOverBowlerRuns + delivery.runsChargedToBowler
    val nextWickets = state.wickets + if (
        delivery.dismissal != null && delivery.dismissal != DismissalType.RETIRED_HURT
    ) 1 else 0
    val nextExtras = state.extras.toMutableMap()
    if (delivery.countedExtras > 0) {
        nextExtras[delivery.extraType] =
            (nextExtras[delivery.extraType] ?: 0) + delivery.countedExtras
    }

    if (delivery.dismissal != null) {
        if (nextStriker == delivery.dismissedBatter) nextStriker = null
        if (nextNonStriker == delivery.dismissedBatter) nextNonStriker = null
    }

    val completed = nextWickets >= rules.wicketLimit ||
        legalBalls >= rules.oversLimit * rules.ballsPerOver ||
        rules.target != null && state.runs + delivery.totalRuns >= rules.target
    val partnershipEnded = delivery.dismissal != null
    val standRuns = state.partnershipRuns + delivery.totalRuns
    val standBalls = state.partnershipBalls + if (delivery.countsAsLegalBall) 1 else 0
    val wicketFalls = if (nextWickets > state.wickets) {
        state.wicketFalls + WicketFall(requireNotNull(delivery.dismissedBatter),
            state.runs + delivery.totalRuns, nextWickets, "${legalBalls / rules.ballsPerOver}.${legalBalls % rules.ballsPerOver}")
    } else state.wicketFalls
    val partnerships = if (partnershipEnded || completed) {
        state.partnerships + Partnership(striker, requireNotNull(state.nonStriker), standRuns, standBalls)
    } else state.partnerships

    return state.copy(
        runs = state.runs + delivery.totalRuns,
        wickets = nextWickets,
        legalBalls = legalBalls,
        striker = nextStriker,
        nonStriker = nextNonStriker,
        freeHit = when {
            delivery.extraType == ExtraType.NO_BALL -> true
            delivery.countsAsLegalBall -> false
            else -> state.freeHit
        },
        completed = completed,
        extras = nextExtras,
        batters = batterStats,
        bowlers = state.bowlers + (bowlerName to bowlerStats),
        currentOverBowlerRuns = if (overCompleted) 0 else nextBowlerRuns,
        lastOverBowler = if (overCompleted) bowlerName else state.lastOverBowler,
        bowlerSelectedForOver = if (overCompleted) false else state.bowlerSelectedForOver,
        ballOutcomes = state.ballOutcomes + delivery.toBallOutcome(
            runs = delivery.totalRuns,
            overNumber = state.legalBalls / rules.ballsPerOver
        ),
        wicketFalls = wicketFalls,
        partnerships = partnerships,
        partnershipRuns = if (partnershipEnded || completed) 0 else standRuns,
        partnershipBalls = if (partnershipEnded || completed) 0 else standBalls
    )
}

private fun Delivery.toBallOutcome(runs: Int, overNumber: Int): BallOutcome {
    val scoringLabel = when {
        extraType == ExtraType.WIDE -> if (extraRuns == 0) "Wd" else "Wd+$extraRuns"
        extraType == ExtraType.NO_BALL ->
            if (totalRuns == 1) "Nb" else "Nb+${totalRuns - 1}"
        extraType == ExtraType.BYE -> if (extraRuns == 1) "B" else "B+$extraRuns"
        extraType == ExtraType.LEG_BYE -> if (extraRuns == 1) "Lb" else "Lb+$extraRuns"
        else -> runsOffBat.toString()
    }
    return BallOutcome(
        runs = runs,
        label = when {
            dismissal == DismissalType.RETIRED_HURT -> if (totalRuns == 0) "RH" else "$scoringLabel+RH"
            dismissal != null -> if (totalRuns == 0) "W" else "$scoringLabel+W"
            else -> scoringLabel
        },
        isWicket = dismissal != null && dismissal != DismissalType.RETIRED_HURT,
        overNumber = overNumber
    )
}

private fun selectBatter(state: InningsState, action: InningsAction.BatterSelected): InningsState {
    val name = action.name.trim()
    require(name.isNotEmpty()) { "Batter name cannot be empty" }
    require(
        listOfNotNull(state.striker, state.nonStriker)
            .none { it.equals(name, ignoreCase = true) }
    ) { "That batter is already at the crease" }

    val previousName = state.batters.keys.firstOrNull { it.equals(name, ignoreCase = true) }
    val previousStats = previousName?.let(state.batters::get)
    val isReturningRetiredHurt = previousStats?.dismissal == DismissalType.RETIRED_HURT &&
        !previousStats.isOut
    require(previousName == null || isReturningRetiredHurt) {
        "That batter has already batted"
    }

    val batterName = previousName ?: name
    val batterStats = if (isReturningRetiredHurt) {
        state.batters + (batterName to requireNotNull(previousStats).copy(dismissal = null, dismissalBowler = null))
    } else {
        state.batters + (batterName to BatterStats())
    }

    return when (action.end) {
        BattingEnd.STRIKER -> {
            require(state.striker == null) { "Striker position is already occupied" }
            state.copy(striker = batterName, batters = batterStats)
        }
        BattingEnd.NON_STRIKER -> {
            require(state.nonStriker == null) { "Non-striker position is already occupied" }
            state.copy(nonStriker = batterName, batters = batterStats)
        }
    }
}

private fun selectBowler(
    state: InningsState,
    name: String,
    rules: InningsRules
): InningsState {
    val bowler = name.trim()
    require(bowler.isNotEmpty()) { "Bowler name cannot be empty" }
    val isFirstOverSetup = state.ballOutcomes.isEmpty() && !state.bowlerSelectedForOver
    val isNewOverSetup = state.legalBalls > 0 &&
        state.legalBalls % rules.ballsPerOver == 0 &&
        !state.bowlerSelectedForOver
    require(isFirstOverSetup || isNewOverSetup) {
        "A bowler can only be selected before the first delivery or at the start of a new over"
    }
    if (rules.preventConsecutiveBowler && state.lastOverBowler.equals(bowler, ignoreCase = true)) {
        throw IllegalArgumentException("The same bowler cannot bowl consecutive overs")
    }
    return state.copy(
        bowler = bowler,
        bowlers = state.bowlers + (bowler to (state.bowlers[bowler] ?: BowlerStats())),
        bowlerSelectedForOver = true
    )
}


/** Supported delivery dismissals. Retirement is kept in the existing event model
 * for compatibility; rare non-delivery dismissals need a separate action type. */
fun supportedDismissals(extraType: ExtraType, freeHit: Boolean): List<DismissalType> = when {
    freeHit || extraType == ExtraType.NO_BALL -> listOf(DismissalType.RUN_OUT)
    extraType == ExtraType.WIDE -> listOf(DismissalType.RUN_OUT, DismissalType.STUMPED, DismissalType.HIT_WICKET)
    else -> DismissalType.entries
}

fun DismissalType.requiresStriker(): Boolean = this in setOf(
    DismissalType.BOWLED, DismissalType.CAUGHT, DismissalType.STUMPED,
    DismissalType.LBW, DismissalType.HIT_WICKET
)

/** Validate new recordings without invalidating older saved action histories. */
fun validateNewScoringAction(state: InningsState, action: InningsAction) {
    if (action !is InningsAction.Ball) return
    val delivery = action.delivery
    require(delivery.extraType !in setOf(ExtraType.BYE, ExtraType.LEG_BYE) || delivery.runsOffBat == 0) {
        "Byes and leg-byes cannot be combined with runs off the bat"
    }
    require(delivery.extraType !in setOf(ExtraType.BYE, ExtraType.LEG_BYE) || delivery.extraRuns > 0) {
        "Enter at least one bye or leg-bye"
    }
    val dismissal = delivery.dismissal ?: return
    require(dismissal in supportedDismissals(delivery.extraType, state.freeHit)) {
        "This dismissal is not supported for the selected delivery"
    }
    if (dismissal.requiresStriker()) {
        require(delivery.dismissedBatter == state.striker) { "Only the striker can be dismissed in this way" }
        require(delivery.runsOffBat == 0 && delivery.extraRuns == 0) {
            "Do not award completed runs for this dismissal"
        }
    }
}
