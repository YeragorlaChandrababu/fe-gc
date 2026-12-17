package com.fegc.gullycricket.ui

import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.FirebaseApp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.onEach

@Composable
fun GullyCricketApp() {
    val scoringViewModel: ScoringViewModel = hiltViewModel()
    val context = LocalContext.current
    val firebaseAvailable = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    val publicContentViewModel = if (firebaseAvailable) {
        hiltViewModel<PublicContentViewModel>()
    } else {
        null
    }
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var matchMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var manageMenuExpanded by rememberSaveable { mutableStateOf(false) }
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.padding(24.dp)) {
                    Image(
                        painter = painterResource(com.fegc.gullycricket.R.mipmap.ic_launcher),
                        contentDescription = "Gully Cricket Pro logo",
                        modifier = Modifier.size(72.dp)
                    )
                    Text(
                        "Gully Cricket Pro",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                NavigationDrawerItem(
                    label = { Text("Home") },
                    selected = currentRoute == "home",
                    onClick = {
                        scope.launch { drawerState.close() }
                        navController.navigate("home") { launchSingleTop = true }
                    }
                )
                NavigationDrawerItem(
                    label = { Text(if (matchMenuExpanded) "Matches  ▾" else "Matches  ▸") },
                    selected = false,
                    onClick = { matchMenuExpanded = !matchMenuExpanded }
                )
                if (matchMenuExpanded) {
                    Column(Modifier.padding(start = 16.dp)) {
                        DrawerDestination(
                            label = "Create match",
                            selected = currentRoute == "setup",
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate("setup")
                            }
                        )
                        DrawerDestination(
                            label = "Public scores & tables",
                            selected = currentRoute == "public",
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate("public") { launchSingleTop = true }
                            }
                        )
                    }
                }
                NavigationDrawerItem(
                    label = { Text(if (manageMenuExpanded) "Manage  ▾" else "Manage  ▸") },
                    selected = false,
                    onClick = { manageMenuExpanded = !manageMenuExpanded }
                )
                if (manageMenuExpanded) {
                    Column(Modifier.padding(start = 16.dp)) {
                        listOf(
                            "Teams" to "teams",
                            "Tournaments" to "tournaments",
                            "Statistics" to "statistics",
                            "Account" to "account"
                        ).forEach { (label, route) ->
                            DrawerDestination(
                                label = label,
                                selected = currentRoute == route,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    navController.navigate(route) { launchSingleTop = true }
                                }
                            )
                        }
                    }
                }
            }
        }
    ) {
        val destinations = listOf(
            Triple("home", "Home", Icons.Filled.Home),
            Triple("public", "Scores", Icons.Filled.Search),
            Triple("teams", "Teams", Icons.Filled.Person),
            Triple("tournaments", "Cups", Icons.Filled.Star),
            Triple("account", "Account", Icons.Filled.AccountCircle)
        )
        Scaffold(
            bottomBar = {
                if (destinations.any { it.first == currentRoute }) {
                    NavigationBar {
                        destinations.forEach { (route, label, icon) ->
                            NavigationBarItem(
                                selected = currentRoute == route,
                                onClick = {
                                    if (currentRoute != route) {
                                        navController.navigate(route) {
                                            popUpTo("home")
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                icon = { Icon(icon, contentDescription = null) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            },
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
        ) { shellPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.fillMaxSize().padding(shellPadding).consumeWindowInsets(shellPadding)
        ) {
            composable("home") {
                HomeScreen(
                    viewModel = scoringViewModel,
                    onNewMatch = { navController.navigate("setup") },
                    onMenu = { scope.launch { drawerState.open() } },
                    onPublicContent = { navController.navigate("public") },
                    publicContentViewModel = publicContentViewModel,
                    onOpenMatch = { matchId -> navController.navigate("score/$matchId") },
                    onOpenScorecard = { matchId -> navController.navigate("scorecard/$matchId") }
                )
            }
            composable("public") {
                if (publicContentViewModel != null) {
                    PublicContentScreen(
                        viewModel = publicContentViewModel,
                        onBack = { navController.popBackStack() }
                    )
                } else {
                    CloudUnavailableScreen(
                        title = "Public scores unavailable",
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            composable("setup") {
                MatchSetupScreen(
                    viewModel = scoringViewModel,
                    teamViewModel = hiltViewModel(),
                    tournamentViewModel = hiltViewModel(),
                    onBack = { navController.popBackStack() },
                    onCreated = { matchId ->
                        navController.navigate("score/$matchId") {
                            popUpTo("home")
                        }
                    }
                )
            }
            composable(
                route = "setup/{tournamentId}/{homeTeamId}/{awayTeamId}",
                arguments = listOf(
                    navArgument("tournamentId") { type = NavType.StringType },
                    navArgument("homeTeamId") { type = NavType.StringType },
                    navArgument("awayTeamId") { type = NavType.StringType }
                )
            ) { entry ->
                MatchSetupScreen(
                    viewModel = scoringViewModel,
                    teamViewModel = hiltViewModel(),
                    tournamentViewModel = hiltViewModel(),
                    onBack = { navController.popBackStack() },
                    onCreated = { matchId ->
                        navController.navigate("score/$matchId") {
                            popUpTo("home")
                        }
                    },
                    initialTournamentId = entry.arguments?.getString("tournamentId"),
                    initialHomeTeamId = entry.arguments?.getString("homeTeamId"),
                    initialAwayTeamId = entry.arguments?.getString("awayTeamId")
                )
            }
            composable(
                route = "setup-fixture/{fixtureId}/{tournamentId}/{homeTeamId}/{awayTeamId}",
                arguments = listOf(
                    navArgument("fixtureId") { type = NavType.StringType },
                    navArgument("tournamentId") { type = NavType.StringType },
                    navArgument("homeTeamId") { type = NavType.StringType },
                    navArgument("awayTeamId") { type = NavType.StringType }
                )
            ) { entry ->
                val tournamentViewModel: TournamentViewModel = hiltViewModel()
                val savedFixtures by tournamentViewModel.fixtures.collectAsStateWithLifecycle()
                val selectedFixture = savedFixtures.firstOrNull { it.id == entry.arguments?.getString("fixtureId") }
                MatchSetupScreen(
                    viewModel = scoringViewModel,
                    teamViewModel = hiltViewModel(),
                    tournamentViewModel = tournamentViewModel,
                    onBack = { navController.popBackStack() },
                    onCreated = { matchId ->
                        entry.arguments?.getString("fixtureId")?.let { tournamentViewModel.linkFixtureMatch(it, matchId) }
                        navController.navigate("score/$matchId") { popUpTo("home") }
                    },
                    initialTournamentId = entry.arguments?.getString("tournamentId"),
                    initialHomeTeamId = entry.arguments?.getString("homeTeamId"),
                    initialAwayTeamId = entry.arguments?.getString("awayTeamId"),
                    initialOvers = selectedFixture?.overs ?: 5,
                    initialVenue = selectedFixture?.venue.orEmpty()
                )
            }
            composable(
                route = "setup-shared-fixture/{fixtureId}/{tournamentId}",
                arguments = listOf(
                    navArgument("fixtureId") { type = NavType.StringType },
                    navArgument("tournamentId") { type = NavType.StringType }
                )
            ) { entry ->
                val tournamentViewModel: TournamentViewModel = hiltViewModel()
                val fixtureId = entry.arguments?.getString("fixtureId").orEmpty()
                val tournamentId = entry.arguments?.getString("tournamentId").orEmpty()
                var fixtureSnapshotLoaded by remember(tournamentId) { mutableStateOf(false) }
                val sharedFixturesFlow = remember(tournamentId, tournamentViewModel) {
                    tournamentViewModel.observeSharedTournamentFixtures(tournamentId)
                        .onEach { fixtureSnapshotLoaded = true }
                }
                val sharedFixtures by sharedFixturesFlow.collectAsStateWithLifecycle(emptyList())
                val fixture = sharedFixtures.firstOrNull { it.id == fixtureId }
                if (fixture == null && !fixtureSnapshotLoaded) {
                    Text("Loading shared fixture…")
                } else if (fixture == null) {
                    CloudUnavailableScreen(
                        title = "Fixture unavailable",
                        onBack = { navController.popBackStack() }
                    )
                } else if (fixture.matchId != null || fixture.status == com.fegc.gullycricket.domain.model.TournamentFixtureStatus.CANCELLED) {
                    CloudUnavailableScreen(
                        title = "This fixture can no longer start a new match",
                        onBack = { navController.popBackStack() }
                    )
                } else {
                    MatchSetupScreen(
                        viewModel = scoringViewModel,
                        teamViewModel = hiltViewModel(),
                        tournamentViewModel = tournamentViewModel,
                        onBack = { navController.popBackStack() },
                        onCreated = { matchId ->
                            tournamentViewModel.linkSharedTournamentFixtureMatch(tournamentId, fixtureId, matchId) {
                                navController.navigate("score/$matchId") { popUpTo("home") }
                            }
                        },
                        initialOvers = fixture.overs,
                        initialVenue = fixture.venue,
                        initialHomeTeamName = fixture.homeTeam.name,
                        initialAwayTeamName = fixture.awayTeam.name
                    )
                }
            }
            composable("teams") {
                TeamsScreen(
                    viewModel = hiltViewModel(),
                    onBack = { navController.popBackStack() }
                )
            }
            composable("account") {
                if (firebaseAvailable) {
                    AccountScreen(
                        viewModel = hiltViewModel(),
                        onBack = { navController.popBackStack() }
                    )
                } else {
                    CloudUnavailableScreen(
                        title = "Account unavailable",
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            composable("statistics") {
                StatisticsScreen(
                    viewModel = scoringViewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable("tournaments") {
                TournamentsScreen(
                    viewModel = hiltViewModel(),
                    teamViewModel = hiltViewModel(),
                    publicContentViewModel = publicContentViewModel,
                    onBack = { navController.popBackStack() },
                    onCreateFixture = { tournamentId, homeTeamId, awayTeamId ->
                        navController.navigate("setup/$tournamentId/$homeTeamId/$awayTeamId")
                    },
                    onCreateScheduledFixture = { fixture ->
                        navController.navigate("setup-fixture/${fixture.id}/${fixture.tournamentId}/${fixture.homeTeam.id}/${fixture.awayTeam.id}")
                    },
                    onCreateSharedFixture = { fixture ->
                        navController.navigate("setup-shared-fixture/${fixture.id}/${fixture.tournamentId}")
                    }
                )
            }
            composable(
                route = "score/{matchId}",
                arguments = listOf(navArgument("matchId") { type = NavType.StringType })
            ) { entry ->
                val matchId = entry.arguments?.getString("matchId")?.takeIf(String::isNotBlank)
                    ?: return@composable
                LiveScoringScreen(
                    viewModel = scoringViewModel,
                    teamViewModel = hiltViewModel(),
                    publicContentViewModel = publicContentViewModel,
                    matchId = matchId,
                    onBack = { navController.popBackStack() },
                    onScorecard = { matchId -> navController.navigate("scorecard/$matchId") }
                )
            }
            composable(
                route = "scorecard/{matchId}",
                arguments = listOf(navArgument("matchId") { type = NavType.StringType })
            ) { entry ->
                val matchId = entry.arguments?.getString("matchId")?.takeIf(String::isNotBlank)
                    ?: return@composable
                ScorecardScreen(
                    viewModel = scoringViewModel,
                    matchId = matchId,
                    onBack = { navController.popBackStack() }
                )
            }
        }
        }
    }
}

@Composable
private fun DrawerDestination(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = { Text(label) },
        selected = selected,
        onClick = onClick
    )
}
