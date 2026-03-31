package dev.jasmeetsingh.livestreaming_agora.ui.screens

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument

object Routes {
    const val HOME = "home"
    const val LIVE_STREAM = "live_stream/{channelName}/{isBroadcaster}"
    const val RECORDINGS = "recordings"

    fun liveStream(channelName: String, isBroadcaster: Boolean): String {
        return "live_stream/$channelName/$isBroadcaster"
    }
}

@Composable
fun NavGraph(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Routes.HOME
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onJoinStream = { channelName, isBroadcaster ->
                    navController.navigate(Routes.liveStream(channelName, isBroadcaster))
                },
                onNavigateToRecordings = {
                    navController.navigate(Routes.RECORDINGS)
                }
            )
        }

        composable(
            route = Routes.LIVE_STREAM,
            arguments = listOf(
                navArgument("channelName") { type = NavType.StringType },
                navArgument("isBroadcaster") { type = NavType.BoolType }
            )
        ) { backStackEntry ->
            val channelName = backStackEntry.arguments?.getString("channelName") ?: ""
            val isBroadcaster = backStackEntry.arguments?.getBoolean("isBroadcaster") ?: true

            LiveStreamScreen(
                channelName = channelName,
                isBroadcaster = isBroadcaster,
                onLeave = {
                    navController.popBackStack(Routes.HOME, inclusive = false)
                }
            )
        }

        composable(Routes.RECORDINGS) {
            RecordingsScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}