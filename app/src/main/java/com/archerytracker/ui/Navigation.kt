package com.archerytracker.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.archerytracker.data.ArcheryDao

@Composable
fun ArcheryNavHost(dao: ArcheryDao) {
    val nav = rememberNavController()
    val idArg = listOf(navArgument("id") { type = NavType.LongType })

    NavHost(nav, startDestination = "home") {
        composable("home") {
            MainTabs(
                dao = dao,
                onNewRound = { nav.navigate("new") },
                onOpenSession = { id, complete -> nav.navigate(if (complete) "detail/$id" else "score/$id") },
            )
        }
        composable("new") {
            NewRoundScreen(
                dao = dao,
                onBack = { nav.popBackStack() },
                onStarted = { id ->
                    nav.navigate("score/$id") { popUpTo("home") }
                },
            )
        }
        composable("score/{id}", arguments = idArg) { entry ->
            val id = entry.arguments!!.getLong("id")
            ScoringScreen(
                dao = dao,
                sessionId = id,
                onBack = { nav.popBackStack() },
                onFinished = { nav.navigate("detail/$id") { popUpTo("home") } },
                onDeleted = { nav.popBackStack("home", inclusive = false) },
            )
        }
        composable("detail/{id}", arguments = idArg) { entry ->
            val id = entry.arguments!!.getLong("id")
            DetailScreen(
                dao = dao,
                sessionId = id,
                onBack = { nav.popBackStack() },
                onEditScores = { nav.navigate("score/$id") },
                onDeleted = { nav.popBackStack("home", inclusive = false) },
            )
        }
    }
}

/** The two tabs on the first screen: the list of rounds and the dashboard. */
@Composable
fun MainTabs(dao: ArcheryDao, onNewRound: () -> Unit, onOpenSession: (id: Long, complete: Boolean) -> Unit, startTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    val bar = @Composable {
        NavigationBar {
            NavigationBarItem(
                selected = tab == 0,
                onClick = { tab = 0 },
                icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                label = { Text("Rounds") },
            )
            NavigationBarItem(
                selected = tab == 1,
                onClick = { tab = 1 },
                icon = { Icon(Icons.Default.ShowChart, contentDescription = null) },
                label = { Text("Dashboard") },
            )
        }
    }
    if (tab == 0) HomeScreen(dao, onNewRound, onOpenSession, bottomBar = bar) else DashboardScreen(dao, bottomBar = bar)
}
