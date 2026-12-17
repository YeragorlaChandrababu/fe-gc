package com.fegc.gullycricket.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.fegc.gullycricket.domain.model.MatchSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

internal enum class ScorecardReport(val extension: String, val mimeType: String) {
    PDF("pdf", "application/pdf"), CSV("csv", "text/csv")
}

internal fun MatchSession.reportFilename(format: ScorecardReport): String =
    "$homeTeam-$awayTeam-scorecard".replace(Regex("[^A-Za-z0-9._-]"), "_").take(100) + "." + format.extension

internal fun writeMatchReport(match: MatchSession, format: ScorecardReport, output: OutputStream) {
    when (format) {
        ScorecardReport.PDF -> writeScorecardPdf(match, output)
        ScorecardReport.CSV -> output.write(match.toScorecardCsv().toByteArray(Charsets.UTF_8))
    }
}

internal suspend fun shareMatchReport(context: Context, match: MatchSession, format: ScorecardReport) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
        val file = File(dir, System.currentTimeMillis().toString() + "-" + match.reportFilename(format))
        file.outputStream().use { writeMatchReport(match, format, it) }
        file
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.reports", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = format.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "${match.homeTeam} vs ${match.awayTeam} — scorecard")
        clipData = ClipData.newRawUri("Scorecard", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share ${format.extension.uppercase()} report"))
}