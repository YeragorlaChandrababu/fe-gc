package com.fegc.gullycricket.ui

import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.scoring.BatterStats
import com.fegc.gullycricket.domain.scoring.DismissalType
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsState

internal fun MatchSession.toScorecardCsv(): String = buildString {
    appendCsvRow("Match", "$homeTeam vs $awayTeam")
    appendCsvRow("Result", result?.statement ?: status.name)
    appendCsvRow("Venue", venue)
    appendLine()
    appendInningsCsv("1st innings", firstBattingTeam, firstInnings)
    secondInnings?.let { state ->
        appendLine()
        appendInningsCsv("2nd innings", secondBattingTeam, state)
    }
}

private fun StringBuilder.appendInningsCsv(
    title: String,
    battingTeam: String,
    state: InningsState
) {
    appendCsvRow(title, battingTeam, "${state.runs}/${state.wickets}", "${state.overs} overs")
    appendCsvRow("Batter", "Dismissal", "Runs", "Balls", "4s", "6s", "Strike rate")
    state.batters.toSortedMap().forEach { (name, stats) ->
        appendCsvRow(
            name,
            stats.dismissalLabel(),
            stats.runs.toString(),
            stats.balls.toString(),
            stats.fours.toString(),
            stats.sixes.toString(),
            "%.2f".format(java.util.Locale.US, stats.strikeRate)
        )
    }
    appendCsvRow("Bowler", "Overs", "Maidens", "Runs", "Wickets", "Economy")
    state.bowlers.toSortedMap().forEach { (name, stats) ->
        appendCsvRow(
            name,
            "${stats.legalBalls / 6}.${stats.legalBalls % 6}",
            stats.maidens.toString(),
            stats.runsConceded.toString(),
            stats.wickets.toString(),
            "%.2f".format(java.util.Locale.US, stats.economy)
        )
    }
    appendCsvRow(
        "Extras",
        "Total ${state.extras.values.sum()}",
        "Wides ${state.extras[ExtraType.WIDE] ?: 0}",
        "No-balls ${state.extras[ExtraType.NO_BALL] ?: 0}",
        "Byes ${state.extras[ExtraType.BYE] ?: 0}",
        "Leg-byes ${state.extras[ExtraType.LEG_BYE] ?: 0}"
    )
}

private fun BatterStats.dismissalLabel(): String = when {
    dismissal == DismissalType.RETIRED_HURT -> "Retired hurt"
    isOut -> dismissal?.name?.lowercase()?.replace('_', ' ') ?: "Out"
    else -> "Not out"
}

private fun StringBuilder.appendCsvRow(vararg values: String) {
    appendLine(values.joinToString(",") { value ->
        "\"${value.replace("\"", "\"\"")}\""
    })
}
