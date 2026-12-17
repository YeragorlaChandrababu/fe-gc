package com.fegc.gullycricket.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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

@Composable
internal fun CricketNavigationDrawer(currentRoute: String?, cloudAvailable: Boolean, onNavigate: (String) -> Unit, onClose: () -> Unit) {
    ModalDrawerSheet(modifier = Modifier.widthIn(max = 320.dp), drawerContainerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
