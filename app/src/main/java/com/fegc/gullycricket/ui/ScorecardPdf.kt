package com.fegc.gullycricket.ui

import android.graphics.Canvas
import androidx.compose.ui.graphics.toArgb
import com.fegc.gullycricket.ui.theme.DarkColorScheme
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.scoring.*
import java.io.OutputStream
import java.util.Locale

internal fun writeScorecardPdf(match: MatchSession, output: OutputStream) {
    val document = PdfDocument()
    try {
        val report = ReportLayout(document, "${match.homeTeam} vs ${match.awayTeam}")
        report.heading("Match report")
        report.text("${match.oversLimit} overs | ${match.wicketLimit} wickets | ${match.ballType.name.lowercase(Locale.US)} ball")
        if (match.venue.isNotBlank()) report.text("Venue: ${match.venue}")
        report.text("Toss: ${match.tossWinner} chose ${match.tossDecision.name.lowercase(Locale.US)}")
        report.text(match.result?.statement ?: match.status.name.replace('_', ' '), true)
        report.table(listOf("Team", "Score", "Overs"), listOf(345f, 100f, 70f),
            listOf(listOf(match.firstBattingTeam, "${match.firstInnings.runs}/${match.firstInnings.wickets}", match.firstInnings.overs),
                listOf(match.secondBattingTeam, match.secondInnings?.let { "${it.runs}/${it.wickets}" } ?: "—", match.secondInnings?.overs ?: "—")))
        report.innings("1st innings", match.firstBattingTeam, match.firstInnings)
        match.secondInnings?.let { report.innings("2nd innings", match.secondBattingTeam, it) }
        report.finish()
        document.writeTo(output)
    } finally { document.close() }
}

private class ReportLayout(private val document: PdfDocument, private val matchName: String) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val palette = DarkColorScheme
    private val green = palette.primary.toArgb()
    private val muted = palette.onSurfaceVariant.toArgb()
    private val ink = palette.onSurface.toArgb()
    private val header = palette.primaryContainer.toArgb()
    private val headerInk = palette.onPrimaryContainer.toArgb()
    private val rowEven = palette.surfaceContainer.toArgb()
    private val rowOdd = palette.surface.toArgb()
    private val left = 40f
    private val right = 555f
    private var pageNumber = 0
    private lateinit var page: PdfDocument.Page
    private var y = 0f
    private val canvas: Canvas get() = page.canvas

    init { newPage() }

    private fun newPage() {
        if (pageNumber > 0) finishPage()
        page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
        canvas.drawColor(palette.background.toArgb())
        rect(left, 34f, right, 65f, header)
        rect(left, 34f, left + 4f, 65f, green)
        draw("GULLY CRICKET PRO", left + 12, 54f, 13f, headerInk, true)
        y = 77f
        wrap(matchName, 12f, right - left, true).take(3).forEach {
            draw(it, left, y + 12f, 12f, ink, true)
            y += 16f
        }
        y += 10f
    }

    private fun finishPage() {
        draw("Gully Cricket Pro | Match scorecard", left, 811f, 9f, muted)
        draw("Page $pageNumber", right, 811f, 9f, muted, alignRight = true)
        document.finishPage(page)
    }

    fun finish() = finishPage()
    private fun ensure(space: Float) { if (y + space > 782f) newPage() }

    private fun rect(x: Float, top: Float, end: Float, bottom: Float, color: Int) {
        paint.color = color
        canvas.drawRect(x, top, end, bottom, paint)
    }

    private fun draw(value: String, x: Float, baseline: Float, size: Float, color: Int, bold: Boolean = false, alignRight: Boolean = false) {
        paint.textSize = size
        paint.color = color
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        paint.textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
        canvas.drawText(value, x, baseline, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun wrap(value: String, size: Float, maxWidth: Float, bold: Boolean = false): List<String> {
        paint.textSize = size
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val lines = mutableListOf<String>()
        var remaining = value.replace('\n', ' ').replace('\r', ' ').trim()
        while (remaining.isNotEmpty()) {
            val n = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
            val end = if (n < remaining.length) remaining.lastIndexOf(' ', n - 1).takeIf { it > 0 } ?: n else n
            lines += remaining.take(end)
            remaining = remaining.drop(end).trimStart()
        }
        return lines.ifEmpty { listOf("") }
    }

    fun text(value: String, bold: Boolean = false) {
        wrap(value, 10f, right - left, bold).forEach { line ->
            ensure(15f)
            draw(line, left, y + 11, 10f, ink, bold)
            y += 15f
        }
    }

    fun heading(value: String) {
        ensure(50f)
        y += 8f
        wrap(value, 13f, right - left, true).forEach { line ->
            ensure(20f)
            draw(line, left, y + 13, 13f, green, true)
            y += 19f
        }
    }

    fun table(headers: List<String>, widths: List<Float>, rows: List<List<String>>) {
        if (rows.isEmpty()) { text("No entries recorded."); return }
        fun header() {
            rect(left, y, right, y + 21f, header)
            var x = left
            headers.forEachIndexed { i, label ->
                draw(label, if (i == 0) x + 5 else x + widths[i] - 5, y + 14f, 9f, headerInk, true, i > 0)
                x += widths[i]
            }
            y += 21f
        }
        ensure(47f)
        header()
        rows.forEachIndexed { rowIndex, row ->
            val cells = row.mapIndexed { i, cell -> wrap(cell, 9f, widths[i] - 10f, i == 0) }
            val lineCount = cells.maxOfOrNull { it.size } ?: 1
            var offset = 0
            while (offset < lineCount) {
                if (y + 21f > 782f) { newPage(); header() }
                val count = minOf(lineCount - offset, ((782f - y - 8f) / 12f).toInt().coerceAtLeast(1))
                val rowHeight = 8f + count * 12f
                rect(left, y, right, y + rowHeight, if (rowIndex % 2 == 0) rowEven else rowOdd)
                var x = left
                cells.forEachIndexed { i, lines ->
                    lines.drop(offset).take(count).forEachIndexed { j, line ->
                        draw(line, if (i == 0) x + 5 else x + widths[i] - 5, y + 13 + j * 12f, 9f, if (i == 1 && headers[i] == "Score") green else ink, i == 0 || headers[i] == "Score", i > 0)
                    }
                    x += widths[i]
                }
                y += rowHeight
                offset += count
            }
        }
        y += 8f
    }

    fun innings(title: String, team: String, state: InningsState) {
        heading("$title | $team")
        text("${state.runs}/${state.wickets} (${state.overs} overs) | RR ${"%.2f".format(Locale.US, state.runRate)}", true)
        table(listOf("Batter / dismissal", "R", "B", "4s", "6s", "SR"), listOf(270f, 45f, 45f, 45f, 45f, 65f),
            state.batters.map { (name, b) ->
                val dismissal = if (b.dismissal == DismissalType.RETIRED_HURT) "Retired hurt" else if (b.isOut)
                    (b.dismissal?.name?.lowercase(Locale.US)?.replace('_', ' ') ?: "Out") + (b.dismissalBowler?.let { " | b $it" } ?: "") else "Not out"
                listOf("$name — $dismissal", b.runs.toString(), b.balls.toString(), b.fours.toString(), b.sixes.toString(), "%.2f".format(Locale.US, b.strikeRate))
            })
        text("Extras: ${state.extras.values.sum()} (Wd ${state.extras[ExtraType.WIDE] ?: 0}, Nb ${state.extras[ExtraType.NO_BALL] ?: 0}, B ${state.extras[ExtraType.BYE] ?: 0}, Lb ${state.extras[ExtraType.LEG_BYE] ?: 0})")
        heading("Bowling")
        table(listOf("Bowler", "O", "M", "R", "W", "WD", "NB", "ECO"), listOf(190f, 50f, 35f, 45f, 45f, 45f, 45f, 60f),
            state.bowlers.map { (name, b) -> listOf(name, "${b.legalBalls / 6}.${b.legalBalls % 6}", b.maidens.toString(), b.runsConceded.toString(),
                b.wickets.toString(), b.wides.toString(), b.noBalls.toString(), "%.2f".format(Locale.US, b.economy)) })
        if (state.wicketFalls.isNotEmpty()) {
            heading("Fall of wickets")
            table(listOf("Batter", "Score", "Over"), listOf(345f, 100f, 70f),
                state.wicketFalls.map { listOf(it.batter, "${it.runs}-${it.wickets}", it.overs) })
        }
        val stands = state.partnerships.map { listOf("${it.firstBatter} & ${it.secondBatter}", it.runs.toString(), it.balls.toString()) }.toMutableList()
        if (!state.completed && state.striker != null && state.nonStriker != null) {
            stands += listOf("${state.striker} & ${state.nonStriker} (current)", state.partnershipRuns.toString(), state.partnershipBalls.toString())
        }
        if (stands.isNotEmpty()) {
            heading("Partnerships")
            table(listOf("Batters", "Runs", "Balls"), listOf(345f, 100f, 70f), stands)
        }
        if (state.overRuns.isNotEmpty()) {
            heading("Runs by over")
            table(listOf("Over", "Runs", "Cumulative"), listOf(345f, 80f, 90f), state.overRuns.runningFold(0) { sum, runs -> sum + runs }.drop(1).mapIndexed { i, total ->
                listOf((i + 1).toString(), state.overRuns[i].toString(), total.toString())
            })
        }
    }
}
