package com.fegc.gullycricket.ui

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

@Composable
fun GullyCricketApp() {
    val scoringViewModel: ScoringViewModel = hiltViewModel()
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                viewModel = scoringViewModel,
                onNewMatch = { navController.navigate("setup") },
                onTeams = { navController.navigate("teams") },
                onAccount = { navController.navigate("account") },
                onStatistics = { navController.navigate("statistics") },
                onTournaments = { navController.navigate("tournaments") },
                onOpenMatch = { matchId -> navController.navigate("score/$matchId") },
                onOpenScorecard = { matchId -> navController.navigate("scorecard/$matchId") }
            )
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
        composable("teams") {
            TeamsScreen(
                viewModel = hiltViewModel(),
                onBack = { navController.popBackStack() }
            )
        }
        composable("account") {
            AccountScreen(
                viewModel = hiltViewModel(),
                onBack = { navController.popBackStack() }
            )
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
                onBack = { navController.popBackStack() }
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
