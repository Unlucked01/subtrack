package ru.subtrack.app.ui.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.model.DeepLinks
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.ui.dashboard.DashboardRoute
import ru.subtrack.app.ui.details.SubscriptionDetailsRoute
import ru.subtrack.app.ui.editor.SubscriptionEditorRoute
import ru.subtrack.app.ui.settings.SettingsRoute

@Composable
fun SubTrackNavHost(
    appContainer: AppContainer,
    navController: NavHostController,
    dashboardSnackbarHostState: SnackbarHostState,
    onNewSubscriptionSaved: (Subscription) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Dashboard,
        modifier = modifier,
    ) {
        composable<Dashboard> {
            DashboardRoute(
                appContainer = appContainer,
                snackbarHostState = dashboardSnackbarHostState,
                onNavigateToDetails = { subscriptionId ->
                    navController.navigate(SubscriptionDetails(subscriptionId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToCreate = {
                    navController.navigate(SubscriptionEditor()) {
                        launchSingleTop = true
                    }
                },
                onNavigateToSettings = {
                    navController.navigate(Settings) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<SubscriptionDetails>(
            deepLinks = listOf(
                navDeepLink<SubscriptionDetails>(
                    basePath = "${DeepLinks.SCHEME}://subscription",
                ),
            ),
        ) { backStackEntry ->
            val route = backStackEntry.toRoute<SubscriptionDetails>()
            SubscriptionDetailsRoute(
                subscriptionId = route.subscriptionId,
                appContainer = appContainer,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Dashboard) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
                onNavigateToEdit = { id ->
                    navController.navigate(SubscriptionEditor(subscriptionId = id)) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<SubscriptionEditor> { backStackEntry ->
            val route = backStackEntry.toRoute<SubscriptionEditor>()
            val isCreatingNew = route.subscriptionId == null
            SubscriptionEditorRoute(
                subscriptionId = route.subscriptionId,
                appContainer = appContainer,
                onNavigateBack = { navController.popBackStack() },
                onSaved = { subscription, shouldRequestNotificationPermission ->
                    if (shouldRequestNotificationPermission) {
                        onRequestNotificationPermission()
                    }
                    navController.popBackStack()
                    if (isCreatingNew) {
                        onNewSubscriptionSaved(subscription)
                    }
                },
                onDeleted = {
                    val popped = navController.popBackStack<Dashboard>(inclusive = false)
                    if (!popped) {
                        navController.navigate(Dashboard) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
            )
        }

        composable<Settings> {
            SettingsRoute(
                appContainer = appContainer,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
