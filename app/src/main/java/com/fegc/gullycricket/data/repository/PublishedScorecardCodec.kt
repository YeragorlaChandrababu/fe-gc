package com.fegc.gullycricket.data.repository

import com.fegc.gullycricket.domain.model.PublishedInnings
import com.fegc.gullycricket.domain.scoring.*

/** Compact public projection, generated from replay; never includes private action logs. */
internal fun PublishedInnings.toPublishedMap(): Map<String, Any?> = mapOf(
    "team" to battingTeam, "runs" to state.runs, "wickets" to state.wickets,
    "balls" to state.legalBalls, "complete" to state.completed,
    "striker" to state.striker, "nonStriker" to state.nonStriker, "bowler" to state.bowler,
    "extras" to state.extras.mapKeys { it.key.name },
    "batters" to state.batters.entries.map { (name, b) -> mapOf(
        "name" to name, "runs" to b.runs, "balls" to b.balls, "fours" to b.fours,
        "sixes" to b.sixes, "out" to b.isOut, "dismissal" to b.dismissal?.name, "bowler" to b.dismissalBowler
    ) },
    "bowlers" to state.bowlers.entries.map { (name, b) -> mapOf(
        "name" to name, "balls" to b.legalBalls, "runs" to b.runsConceded, "wickets" to b.wickets,
        "maidens" to b.maidens, "wides" to b.wides, "noBalls" to b.noBalls
    ) },
    "recent" to state.ballOutcomes.takeLast(12).map { mapOf(
        "runs" to it.runs, "label" to it.label, "wicket" to it.isWicket, "over" to it.overNumber
    ) },
    "overTotals" to overTotals,
    "falls" to state.wicketFalls.map { mapOf("name" to it.batter, "runs" to it.runs, "wickets" to it.wickets, "overs" to it.overs) },
    "partnerships" to state.partnerships.map { mapOf(
        "first" to it.firstBatter, "second" to it.secondBatter, "runs" to it.runs, "balls" to it.balls
    ) },
    "standRuns" to state.partnershipRuns, "standBalls" to state.partnershipBalls
)

private fun Map<*, *>.number(key: String): Int = (get(key) as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
private fun Map<*, *>.name(key: String): String = (get(key) as? String).orEmpty()
private fun Map<*, *>.rows(key: String): List<Map<*, *>> = (get(key) as? List<*>)?.filterIsInstance<Map<*, *>>().orEmpty()

internal fun decodePublishedScorecard(value: Any?): List<PublishedInnings> =
    (value as? List<*>)?.filterIsInstance<Map<*, *>>()?.take(2)?.mapNotNull { row ->
        runCatching {
            val team = row.name("team").takeIf { it.isNotBlank() } ?: return@runCatching null
            val state = InningsState(
                runs = row.number("runs"), wickets = row.number("wickets"), legalBalls = row.number("balls"),
                striker = row["striker"] as? String, nonStriker = row["nonStriker"] as? String,
                bowler = row["bowler"] as? String, completed = row["complete"] == true,
                extras = ExtraType.entries.associateWith { (row["extras"] as? Map<*, *>)?.number(it.name) ?: 0 },
                batters = row.rows("batters").associate { b -> b.name("name") to BatterStats(
                    runs = b.number("runs"), balls = b.number("balls"), fours = b.number("fours"), sixes = b.number("sixes"),
                    isOut = b["out"] == true,
                    dismissal = DismissalType.entries.firstOrNull { it.name == b["dismissal"] },
                    dismissalBowler = b["bowler"] as? String
                ) },
                bowlers = row.rows("bowlers").associate { b -> b.name("name") to BowlerStats(
                    legalBalls = b.number("balls"), runsConceded = b.number("runs"), wickets = b.number("wickets"),
                    maidens = b.number("maidens"), wides = b.number("wides"), noBalls = b.number("noBalls")
                ) },
                ballOutcomes = row.rows("recent").takeLast(12).map { b ->
                    BallOutcome(b.number("runs"), b.name("label"), b["wicket"] == true, b.number("over"))
                },
                wicketFalls = row.rows("falls").map { f -> WicketFall(f.name("name"), f.number("runs"), f.number("wickets"), f.name("overs")) },
                partnerships = row.rows("partnerships").map { p ->
                    Partnership(p.name("first"), p.name("second"), p.number("runs"), p.number("balls"))
                },
                partnershipRuns = row.number("standRuns"), partnershipBalls = row.number("standBalls")
            )
            PublishedInnings(team, state, (row["overTotals"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.take(50).orEmpty())
        }.getOrNull()
    }.orEmpty()
