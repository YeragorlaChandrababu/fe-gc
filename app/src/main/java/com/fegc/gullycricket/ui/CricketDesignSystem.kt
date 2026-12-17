package com.fegc.gullycricket.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fegc.gullycricket.R
import com.fegc.gullycricket.domain.model.MatchStatus
import com.fegc.gullycricket.domain.model.MatchSession
import com.fegc.gullycricket.domain.model.PublicMatch
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalDensity
import java.util.Locale

@Composable
internal fun CricketNavigationDrawer(currentRoute: String?, cloudAvailable: Boolean, onNavigate: (String) -> Unit, onClose: () -> Unit) {
    ModalDrawerSheet(modifier = Modifier.widthIn(max = 320.dp), drawerContainerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.mipmap.ic_launcher), contentDescription = null, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close navigation") }
                    }
                    Text("Gully Cricket Pro", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Your cricket clubhouse", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Button(onClick = { onNavigate("setup") }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Create match")
            }
            DrawerGroupLabel("PLAY")
            DrawerLink("Home", "home", Icons.Default.Home, currentRoute, onNavigate)
            DrawerLink("Match centre", "public", Icons.Default.Search, currentRoute, onNavigate)
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            DrawerGroupLabel("MANAGE")
            DrawerLink("Teams & players", "teams", Icons.Default.Person, currentRoute, onNavigate)
            DrawerLink("Tournaments", "tournaments", Icons.Default.Star, currentRoute, onNavigate)
            DrawerLink("Statistics", "statistics", Icons.Default.List, currentRoute, onNavigate)
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            DrawerGroupLabel("PERSONAL")
            DrawerLink("Account", "account", Icons.Default.AccountCircle, currentRoute, onNavigate)
            com.fegc.gullycricket.ui.theme.AppearanceSettings()
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Offline-first scoring", style = MaterialTheme.typography.labelLarge)
                    Text(if (cloudAvailable) "Cloud features configured · scores saved locally" else "Local scoring available · cloud not configured",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DrawerGroupLabel(label: String) {
    Text(label, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DrawerLink(label: String, route: String, icon: ImageVector, currentRoute: String?, onNavigate: (String) -> Unit) {
    NavigationDrawerItem(label = { Text(label) }, icon = { Icon(icon, contentDescription = null) },
        selected = currentRoute == route, onClick = { onNavigate(route) })
}

@Composable
internal fun CricketHero(eyebrow: String, title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(eyebrow, style = MaterialTheme.typography.labelMedium)
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
            content()
        }
    }
}

@Composable
internal fun DashboardMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun DashboardShortcut(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(onClick = onClick, modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun MatchStatusPill(status: MatchStatus) {
    val label = when (status) {
        MatchStatus.IN_PROGRESS -> "LIVE"
        MatchStatus.AWAITING_SECOND_INNINGS -> "INNINGS BREAK"
        MatchStatus.COMPLETED -> "FINAL"
    }
    val active = status == MatchStatus.IN_PROGRESS
    Surface(color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(50)) {
        Text(label, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}


@Composable
internal fun AnimatedCricketScore(score: String, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = score,
        modifier = modifier,
        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
        label = "cricket score"
    ) { value ->
        Text(value, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
internal fun ScoreMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


/** Each side uses the same aligned score layout; unplayed innings never display a fabricated zero. */
internal data class CricketScoreLine(val team: String, val score: String?, val overs: String? = null, val active: Boolean = false)

internal fun MatchSession.scoreLines(): List<CricketScoreLine> =
    listOf(
        CricketScoreLine(firstBattingTeam, "${firstInnings.runs}/${firstInnings.wickets}", firstInnings.overs,
            status == MatchStatus.IN_PROGRESS && currentInningsNumber == 1),
        CricketScoreLine(secondBattingTeam, secondInnings?.let { "${it.runs}/${it.wickets}" }, secondInnings?.overs,
            status == MatchStatus.IN_PROGRESS && currentInningsNumber == 2)
    )

internal fun PublicMatch.scoreLines(): List<CricketScoreLine> {
    if (scorecard.isNotEmpty()) {
        val lines = scorecard.mapIndexed { index, innings ->
            CricketScoreLine(innings.battingTeam, "${innings.state.runs}/${innings.state.wickets}",
                innings.state.overs, index == scorecard.lastIndex && !innings.state.completed)
        }
        return lines + listOf(homeTeam, awayTeam).filter { team -> lines.none { it.team == team } }
            .map { CricketScoreLine(it, null) }
    }
    // Older snapshots contain formatted scores, not structured innings data.
    val lines = inningsScores.mapNotNull { raw ->
        val team = listOf(homeTeam, awayTeam).sortedByDescending { it.length }
            .firstOrNull { raw.startsWith("$it ", ignoreCase = true) } ?: return@mapNotNull null
        val value = raw.substring(team.length).trim()
        val parsed = Regex("""^(\d+(?:/\d+)?)\s*(?:\(([\d.]+)\))?$""").matchEntire(value)
        CricketScoreLine(team, parsed?.groupValues?.get(1) ?: value,
            parsed?.groupValues?.get(2)?.takeIf { it.isNotBlank() })
    }
    if (lines.size != inningsScores.size) return inningsScores.map { CricketScoreLine(it, null) }
    return lines + listOf(homeTeam, awayTeam).filter { team -> lines.none { it.team == team } }
        .map { CricketScoreLine(it, null) }
}

@Composable
internal fun CricketScoreRows(lines: List<CricketScoreLine>, compact: Boolean = false) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 10.dp)) {
        lines.forEach { line ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!compact) {
                    val initials = line.team.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                        .take(2).joinToString("") { it.take(1).uppercase(Locale.ROOT) }
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp)) {
                        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                            Text(initials, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Text(line.team + if (line.active) " *" else "", modifier = Modifier.weight(1f),
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                    color = if (line.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                Column(horizontalAlignment = Alignment.End) {
                    AnimatedContent(targetState = line.score ?: "—",
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
                        label = "team score") { score ->
                        Text(score, style = (if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.headlineSmall)
                            .copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                    }
                    line.overs?.let { Text("($it ov)", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
internal fun CricketFactRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.5f), textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun CricketMetricRow(values: List<Pair<String, String>>) {
    if (values.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = if (maxWidth < 300.dp * scale) 2 else if (values.size > 4) 3 else values.size
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            values.chunked(columns.coerceAtLeast(1)).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { (label, value) -> ScoreMetric(label, value, Modifier.weight(1f)) }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

internal data class CricketStandingRow(val name: String, val played: Int, val won: Int, val lost: Int, val tied: Int, val points: Int, val nrr: Double)

@Composable
internal fun CricketStandingsTable(rows: List<CricketStandingRow>) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val width = maxWidth.coerceAtLeast(336.dp * scale)
        Column(Modifier.horizontalScroll(rememberScrollState()).width(width)) {
            fun weights() = listOf(0.65f, 3f, 0.75f, 0.75f, 0.75f, 0.75f, 0.95f, 1.5f)
            val weights = weights()
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).background(colors.surfaceContainerHigh).padding(6.dp)) {
                listOf("#", "Team", "P", "W", "L", "T", "Pts", "NRR").forEachIndexed { i, value ->
                    Text(value, Modifier.weight(weights[i]), style = MaterialTheme.typography.labelSmall,
                        textAlign = if (i == 1) TextAlign.Start else TextAlign.End, fontWeight = FontWeight.Bold)
                }
            }
            rows.forEachIndexed { index, row ->
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf((index + 1).toString(), row.name, row.played.toString(), row.won.toString(), row.lost.toString(),
                        row.tied.toString(), row.points.toString(), "%+.2f".format(Locale.US, row.nrr)).forEachIndexed { i, value ->
                        Text(value, Modifier.weight(weights[i]).padding(end = if (i == 1) 4.dp else 0.dp),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = if (i == 1 || i == 6) FontWeight.Bold else FontWeight.Normal,
                            color = if (i == 6) colors.primary else colors.onSurface,
                            textAlign = if (i == 1) TextAlign.Start else TextAlign.End)
                    }
                }
            }
        }
    }
}


@Composable
internal fun GuestBackupNote() {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Text("You are not signed in. Data is saved on this device. Sign in to automatically back up unassigned matches, teams, players and leagues to your account. Uninstalling or clearing app data before sync may permanently remove local data.",
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
