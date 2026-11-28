package com.archerytracker.ui

import androidx.compose.runtime.Composable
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
            HomeScreen(
                dao = dao,
                onNewRound = { nav.navigate("new") },
                onOpenSession = { id, complete -> nav.navigate(if (complete) "detail/$id" else "score/$id") },
                onStats = { nav.navigate("stats") },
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
        composable("stats") {
            StatsScreen(dao = dao, onBack = { nav.popBackStack() })
        }
    }
}
