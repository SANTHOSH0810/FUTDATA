package com.santhosh.futdata

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.santhosh.futdata.ui.home.HomeScreen
import com.santhosh.futdata.ui.logmatch.LogMatchScreen
import com.santhosh.futdata.ui.logmatch.LogMatchSetupScreen
import com.santhosh.futdata.ui.matches.MatchDetailScreen
import com.santhosh.futdata.ui.matches.MatchListScreen
import com.santhosh.futdata.ui.players.PlayerDetailScreen
import com.santhosh.futdata.ui.players.PlayerListScreen
import com.santhosh.futdata.ui.tryit.ModelScreen
import com.santhosh.futdata.ui.theme.FUTDATATheme
import com.santhosh.futdata.ui.theme.LimeAccent
import com.santhosh.futdata.ui.theme.PitchNightBackground
import com.santhosh.futdata.ui.viewmodel.FutDataViewModel

private sealed class BottomNavItem(val route: String, val label: String, val icon: ImageVector) {
    data object Home : BottomNavItem("home", "Home", Icons.Filled.Home)
    data object Matches : BottomNavItem("matches", "Matches", Icons.AutoMirrored.Filled.List)
    data object Players : BottomNavItem("players", "Players", Icons.Filled.Person)
    data object Model : BottomNavItem("model", "Model", Icons.Filled.Calculate)
}

private const val ROUTE_MATCH_DETAIL = "match_detail/{matchId}"
private const val ROUTE_PLAYER_DETAIL = "player_detail/{playerId}"
private const val ROUTE_LOG_MATCH_SETUP = "log_match_setup"
private const val ROUTE_LOG_MATCH = "log_match/{matchId}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FUTDATATheme {
                FutDataApp()
            }
        }
    }
}

@Composable
private fun FutDataApp() {
    val navController = rememberNavController()
    val viewModel: FutDataViewModel = viewModel()
    val bottomNavItems = listOf(BottomNavItem.Home, BottomNavItem.Matches, BottomNavItem.Players, BottomNavItem.Model)

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = bottomNavItems.any { it.route == currentRoute }

    PitchNightBackground {
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = Color.Transparent) {
                    bottomNavItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = { navigateToTab(navController, item.route) },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = LimeAccent,
                                selectedTextColor = LimeAccent,
                                indicatorColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BottomNavItem.Home.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(BottomNavItem.Home.route) {
                HomeScreen(
                    viewModel = viewModel,
                    onSeeAllMatches = { navigateToTab(navController, BottomNavItem.Matches.route) },
                    onSeeAllPlayers = { navigateToTab(navController, BottomNavItem.Players.route) },
                    onMatchClick = { matchId -> navController.navigate("match_detail/$matchId") },
                    onPlayerClick = { playerId -> navController.navigate("player_detail/$playerId") },
                    onLogMatch = { navController.navigate(ROUTE_LOG_MATCH_SETUP) }
                )
            }
            composable(ROUTE_LOG_MATCH_SETUP) {
                LogMatchSetupScreen(
                    viewModel = viewModel,
                    onMatchCreated = { matchId ->
                        navController.navigate("log_match/$matchId") {
                            popUpTo(ROUTE_LOG_MATCH_SETUP) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = ROUTE_LOG_MATCH,
                arguments = listOf(navArgument("matchId") { type = NavType.LongType })
            ) { entry ->
                val matchId = entry.arguments?.getLong("matchId") ?: 0L
                LogMatchScreen(
                    viewModel = viewModel,
                    matchId = matchId,
                    onFinish = {
                        navController.navigate("match_detail/$matchId") {
                            popUpTo(BottomNavItem.Home.route)
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(BottomNavItem.Matches.route) {
                MatchListScreen(
                    viewModel = viewModel,
                    onMatchClick = { matchId -> navController.navigate("match_detail/$matchId") }
                )
            }
            composable(
                route = ROUTE_MATCH_DETAIL,
                arguments = listOf(navArgument("matchId") { type = NavType.LongType })
            ) { entry ->
                val matchId = entry.arguments?.getLong("matchId") ?: 0L
                MatchDetailScreen(
                    viewModel = viewModel,
                    matchId = matchId,
                    onBack = { navController.popBackStack() },
                    onAddShots = { id -> navController.navigate("log_match/$id") }
                )
            }
            composable(BottomNavItem.Players.route) {
                PlayerListScreen(
                    viewModel = viewModel,
                    onPlayerClick = { playerId -> navController.navigate("player_detail/$playerId") }
                )
            }
            composable(
                route = ROUTE_PLAYER_DETAIL,
                arguments = listOf(navArgument("playerId") { type = NavType.LongType })
            ) { entry ->
                val playerId = entry.arguments?.getLong("playerId") ?: 0L
                PlayerDetailScreen(viewModel = viewModel, playerId = playerId, onBack = { navController.popBackStack() })
            }
            composable(BottomNavItem.Model.route) {
                ModelScreen()
            }
        }
    }
    }
}

private fun navigateToTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
