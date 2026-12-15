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
    val dismissal: DismissalType? = null
) {
    val strikeRate: Double
        get() = if (balls == 0) 0.0 else runs * 100.0 / balls
}

data class BowlerStats(
    val legalBalls: Int = 0,
    val runsConceded: Int = 0,
    val wickets: Int = 0,
    val maidens: Int = 0
) {
    val economy: Double
        get() = if (legalBalls == 0) 0.0 else runsConceded * 6.0 / legalBalls
}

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
    val bowlerSelectedForOver: Boolean = false
) {
    val overs: String
        get() = "${legalBalls / 6}.${legalBalls % 6}"

    val runRate: Double
        get() = if (legalBalls == 0) 0.0 else runs * 6.0 / legalBalls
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
    val strikerStats = batterStats[striker] ?: BatterStats()
    batterStats[striker] = strikerStats.copy(
        runs = strikerStats.runs + delivery.runsOffBat,
        balls = strikerStats.balls + if (delivery.extraType != ExtraType.WIDE) 1 else 0,
        fours = strikerStats.fours + if (delivery.runsOffBat == 4) 1 else 0,
        sixes = strikerStats.sixes + if (delivery.runsOffBat == 6) 1 else 0,
        isOut = strikerStats.isOut ||
            delivery.dismissal != null &&
            delivery.dismissal != DismissalType.RETIRED_HURT &&
            delivery.dismissedBatter == striker,
        dismissal = if (delivery.dismissedBatter == striker) delivery.dismissal else strikerStats.dismissal
    )
    if (delivery.dismissal != null && delivery.dismissedBatter != striker) {
        delivery.dismissedBatter?.let { dismissedBatter ->
            val dismissedStats = batterStats[dismissedBatter] ?: BatterStats()
            batterStats[dismissedBatter] = dismissedStats.copy(
                isOut = delivery.dismissal != DismissalType.RETIRED_HURT,
                dismissal = delivery.dismissal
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
            if (overCompleted && state.currentOverBowlerRuns + delivery.runsChargedToBowler == 0) 1 else 0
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
        bowlerSelectedForOver = if (overCompleted) false else state.bowlerSelectedForOver
    )
}

private fun selectBatter(state: InningsState, action: InningsAction.BatterSelected): InningsState {
    val name = action.name.trim()
    require(name.isNotEmpty()) { "Batter name cannot be empty" }
    require(
        listOfNotNull(state.striker, state.nonStriker)
            .none { it.equals(name, ignoreCase = true) } &&
            state.batters.keys.none { it.equals(name, ignoreCase = true) }
    ) {
        "That batter has already batted"
    }
    return when (action.end) {
        BattingEnd.STRIKER -> {
            require(state.striker == null) { "Striker position is already occupied" }
            state.copy(striker = name, batters = state.batters + (name to BatterStats()))
        }
        BattingEnd.NON_STRIKER -> {
            require(state.nonStriker == null) { "Non-striker position is already occupied" }
            state.copy(nonStriker = name, batters = state.batters + (name to BatterStats()))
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
    if (rules.preventConsecutiveBowler && state.lastOverBowler == bowler) {
        throw IllegalArgumentException("The same bowler cannot bowl consecutive overs")
    }
    return state.copy(
        bowler = bowler,
        bowlers = state.bowlers + (bowler to (state.bowlers[bowler] ?: BowlerStats())),
        bowlerSelectedForOver = true
    )
}
