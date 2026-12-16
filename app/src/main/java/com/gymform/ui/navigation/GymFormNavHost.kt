package com.gymform.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gymform.ui.analyze.AnalyzeScreen
import com.gymform.ui.history.HistoryScreen
import com.gymform.ui.home.HomeScreen
import com.gymform.ui.record.RecordScreen
import com.gymform.ui.stats.StatsScreen

@Composable
fun GymFormNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val navigateTo: (GymFormDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar {
                GymFormDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = { navigateTo(destination) },
                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = GymFormDestination.HOME.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(GymFormDestination.HOME.route) {
                HomeScreen(
                    onNavigateToRecord = { navigateTo(GymFormDestination.RECORD) },
                    onNavigateToAnalyze = { navigateTo(GymFormDestination.ANALYZE) },
                    onNavigateToHistory = { navigateTo(GymFormDestination.HISTORY) },
                    onNavigateToStats = { navigateTo(GymFormDestination.STATS) }
                )
            }
            composable(GymFormDestination.RECORD.route) { RecordScreen() }
            composable(GymFormDestination.ANALYZE.route) { AnalyzeScreen() }
            composable(GymFormDestination.HISTORY.route) { HistoryScreen() }
            composable(GymFormDestination.STATS.route) { StatsScreen() }
        }
    }
}
