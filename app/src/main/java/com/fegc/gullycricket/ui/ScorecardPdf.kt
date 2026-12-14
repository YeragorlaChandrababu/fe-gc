package com.fegc.gullycricket.ui

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.scoring.DismissalType
import com.fegc.gullycricket.domain.scoring.ExtraType
import com.fegc.gullycricket.domain.scoring.InningsState
import java.io.OutputStream
import java.util.Locale

internal fun writeScorecardPdf(match: MatchSession, output: OutputStream) {
    val document = PdfDocument()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        textSize = 10f
    }
    val pageWidth = 595
    val pageHeight = 842
    val margin = 40f
    val lineHeight = 16f
    val lines = match.toPdfLines().flatMap { wrapLine(it, paint, pageWidth - margin * 2) }
    var pageNumber = 0
    var page = document.startPage(
        PdfDocument.PageInfo.Builder(pageWidth, pageHeight, ++pageNumber).create()
    )
    var y = margin

    try {
        for (line in lines) {
            if (y > pageHeight - margin) {
                document.finishPage(page)
                page = document.startPage(
                    PdfDocument.PageInfo.Builder(pageWidth, pageHeight, ++pageNumber).create()
                )
                y = margin
            }
            page.canvas.drawText(line, margin, y, paint)
            y += lineHeight
        }
        document.finishPage(page)
        document.writeTo(output)
    } finally {
        document.close()
    }
}

private fun wrapLine(line: String, paint: Paint, maxWidth: Float): List<String> {
    val result = mutableListOf<String>()
    var current = ""
    line.split(' ').forEach { word ->
        if (paint.measureText(word) > maxWidth) {
            if (current.isNotEmpty()) {
                result += current
                current = ""
            }
            var chunk = ""
            word.forEach { character ->
                if (paint.measureText(chunk + character) > maxWidth && chunk.isNotEmpty()) {
                    result += chunk
                    chunk = character.toString()
                } else {
                    chunk += character
                }
            }
            if (chunk.isNotEmpty()) result += chunk
        } else {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) > maxWidth && current.isNotEmpty()) {
                result += current
                current = word
            } else {
                current = candidate
            }
        }
    }
    if (current.isNotEmpty()) result += current
    return result.ifEmpty { listOf("") }
}

private fun MatchSession.toPdfLines(): List<String> = buildList {
    add("Gully Cricket Pro - Scorecard")
    add("$homeTeam vs $awayTeam")
    if (venue.isNotBlank()) add("Venue: $venue")
    add("Toss: $tossWinner chose ${tossDecision.name.lowercase(Locale.US)}")
    result?.let { add(it.statement) }
    add("")
    addInningsPdf("1st innings", firstBattingTeam, firstInnings)
    secondInnings?.let { state ->
        add("")
        addInningsPdf("2nd innings", secondBattingTeam, state)
    }
}

private fun MutableList<String>.addInningsPdf(
    title: String,
    battingTeam: String,
    state: InningsState
) {
    add("$title - $battingTeam: ${state.runs}/${state.wickets} (${state.overs} overs)")
    add("BATTER | DISMISSAL | R | B | 4s | 6s | SR")
    state.batters.toSortedMap().forEach { (name, stats) ->
        val dismissal = when {
            stats.dismissal == DismissalType.RETIRED_HURT -> "Retired hurt"
            stats.isOut -> stats.dismissal?.name?.lowercase(Locale.US)?.replace('_', ' ') ?: "Out"
            else -> "Not out"
        }
        add(
            "$name | $dismissal | ${stats.runs} | ${stats.balls} | " +
                "${stats.fours} | ${stats.sixes} | " +
                String.format(Locale.US, "%.2f", stats.strikeRate)
        )
    }
    add("BOWLER | O | M | R | W | ECON")
    state.bowlers.toSortedMap().forEach { (name, stats) ->
        add(
            "$name | ${stats.legalBalls / 6}.${stats.legalBalls % 6} | " +
                "${stats.maidens} | ${stats.runsConceded} | ${stats.wickets} | " +
                String.format(Locale.US, "%.2f", stats.economy)
        )
    }
    add(
        "Extras: ${state.extras.values.sum()} " +
            "(Wd ${state.extras[ExtraType.WIDE] ?: 0}, " +
            "Nb ${state.extras[ExtraType.NO_BALL] ?: 0}, " +
            "B ${state.extras[ExtraType.BYE] ?: 0}, " +
            "Lb ${state.extras[ExtraType.LEG_BYE] ?: 0})"
    )
}
