package com.vapsa.fulbazo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.vapsa.fulbazo.ui.auth.login.LoginRoute
import com.vapsa.fulbazo.ui.auth.register.RegisterRoute
import com.vapsa.fulbazo.ui.friends.FriendsRoute
import com.vapsa.fulbazo.ui.friends.group.GroupEditorRoute
import com.vapsa.fulbazo.ui.invitations.InvitationsRoute
import com.vapsa.fulbazo.ui.map.MapRoute
import com.vapsa.fulbazo.ui.match.create.CreateMatchRoute
import com.vapsa.fulbazo.ui.match.detail.MatchDetailRoute
import com.vapsa.fulbazo.ui.match.mine.MyMatchesRoute
import com.vapsa.fulbazo.ui.match.rate.RatePlayersRoute
import com.vapsa.fulbazo.ui.player.PlayerProfileRoute
import com.vapsa.fulbazo.ui.profile.ProfileRoute
import com.vapsa.fulbazo.ui.profile.edit.EditProfileRoute
import com.vapsa.fulbazo.ui.stats.MyStatsRoute
import com.vapsa.fulbazo.ui.match.chat.MatchChatRoute
import com.vapsa.fulbazo.ui.messages.ConversationRoute
import com.vapsa.fulbazo.ui.messages.MessagesRoute

@Composable
fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: String = AppRoutes.LOGIN,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = enterTransition,
        exitTransition = exitTransition,
        popEnterTransition = popEnterTransition,
        popExitTransition = popExitTransition,
    ) {
        composable(AppRoutes.LOGIN) {
            LoginRoute(
                onLoggedIn = navController::navigateToHome,
                onNavigateToRegister = { navController.navigate(AppRoutes.REGISTER) },
            )
        }
        composable(AppRoutes.REGISTER) {
            RegisterRoute(
                onRegistered = navController::navigateToHome,
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(AppRoutes.MAP) {
            MapRoute(
                onCreateMatch = { courtId -> navController.navigate(AppRoutes.createMatch(courtId)) },
                onOpenMatch = { matchId -> navController.navigate(AppRoutes.matchDetail(matchId)) },
            )
        }
        composable(AppRoutes.MATCH) {
            MyMatchesRoute(
                onOpenMatch = { matchId -> navController.navigate(AppRoutes.matchDetail(matchId)) },
                onCreateMatch = { navController.navigate(AppRoutes.createMatch()) },
                onExploreMap = {
                    navController.navigate(AppRoutes.MAP) {
                        popUpTo(AppRoutes.MAP) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onRateMatch = { matchId -> navController.navigate(AppRoutes.rate(matchId)) },
            )
        }
        composable(AppRoutes.FRIENDS) {
            FriendsRoute(
                onOpenGroup = { groupId -> navController.navigate(AppRoutes.groupEditor(groupId)) },
                onOpenPlayer = { playerId -> navController.navigate(AppRoutes.player(playerId)) },
                onOpenConversation = { key -> navController.navigate(AppRoutes.conversation(key)) },
            )
        }
        composable(AppRoutes.PROFILE) {
            ProfileRoute(
                onEditStats = { navController.navigate(AppRoutes.MY_STATS) },
                onEditProfile = { navController.navigate(AppRoutes.EDIT_PROFILE) },
                onLoggedOut = {
                    // Vuelve al Login y borra todo el historial: Atrás no regresa a la app.
                    navController.navigate(AppRoutes.LOGIN) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(AppRoutes.EDIT_PROFILE) {
            EditProfileRoute(
                onNavigateBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }
        composable(AppRoutes.MY_STATS) {
            MyStatsRoute(onNavigateBack = { navController.popBackStack() })
        }
        composable(
            route = AppRoutes.CREATE_MATCH,
            arguments = listOf(
                navArgument(AppRoutes.COURT_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            CreateMatchRoute(
                onNavigateBack = { navController.popBackStack() },
                onCreated = { navController.popBackStack() },
                initialCourtId = entry.arguments?.getString(AppRoutes.COURT_ID_ARG),
            )
        }
        composable(
            route = AppRoutes.MATCH_DETAIL,
            arguments = listOf(navArgument(AppRoutes.MATCH_ID_ARG) { type = NavType.StringType }),
        ) { entry ->
            MatchDetailRoute(
                matchId = requireNotNull(entry.arguments?.getString(AppRoutes.MATCH_ID_ARG)),
                onNavigateBack = { navController.popBackStack() },
                onOpenPlayer = { playerId -> navController.navigate(AppRoutes.player(playerId)) },
                onRatePlayers = {
                    navController.navigate(
                        AppRoutes.rate(requireNotNull(entry.arguments?.getString(AppRoutes.MATCH_ID_ARG))),
                    )
                },
                onOpenChat = {
                    navController.navigate(
                        AppRoutes.matchChat(requireNotNull(entry.arguments?.getString(AppRoutes.MATCH_ID_ARG))),
                    )
                },
            )
        }
        composable(
            route = AppRoutes.MATCH_CHAT,
            arguments = listOf(navArgument(AppRoutes.MATCH_ID_ARG) { type = NavType.StringType }),
        ) { entry ->
            MatchChatRoute(
                matchId = requireNotNull(entry.arguments?.getString(AppRoutes.MATCH_ID_ARG)),
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(
            route = AppRoutes.RATE,
            arguments = listOf(navArgument(AppRoutes.MATCH_ID_ARG) { type = NavType.StringType }),
        ) { entry ->
            RatePlayersRoute(
                matchId = requireNotNull(entry.arguments?.getString(AppRoutes.MATCH_ID_ARG)),
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(
            route = AppRoutes.PLAYER,
            arguments = listOf(navArgument(AppRoutes.PLAYER_ID_ARG) { type = NavType.StringType }),
        ) { entry ->
            PlayerProfileRoute(
                playerId = requireNotNull(entry.arguments?.getString(AppRoutes.PLAYER_ID_ARG)),
                onNavigateBack = { navController.popBackStack() },
                onOpenOwnProfile = {
                    // Mi propio perfil vive en la pestaña Perfil.
                    navController.popBackStack()
                    navController.navigate(AppRoutes.PROFILE) {
                        popUpTo(AppRoutes.MAP) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
        composable(AppRoutes.MESSAGES) {
            MessagesRoute(
                onNavigateBack = { navController.popBackStack() },
                onOpenConversation = { key -> navController.navigate(AppRoutes.conversation(key)) },
            )
        }
        composable(
            route = AppRoutes.CONVERSATION,
            arguments = listOf(navArgument(AppRoutes.CONVERSATION_KEY_ARG) { type = NavType.StringType }),
        ) { entry ->
            ConversationRoute(
                conversationKey = requireNotNull(entry.arguments?.getString(AppRoutes.CONVERSATION_KEY_ARG)),
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(AppRoutes.INVITATIONS) {
            InvitationsRoute(onNavigateBack = { navController.popBackStack() })
        }
        composable(
            route = AppRoutes.GROUP_EDITOR,
            arguments = listOf(
                navArgument(AppRoutes.GROUP_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            GroupEditorRoute(
                groupId = entry.arguments?.getString(AppRoutes.GROUP_ID_ARG),
                onDone = { navController.popBackStack() },
            )
        }
    }
}

/**
 * Va a la pantalla principal y borra Login/Registro del historial, para que el
 * botón Atrás no regrese a ellas.
 */
private fun NavHostController.navigateToHome() {
    navigate(AppRoutes.MAP) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}
