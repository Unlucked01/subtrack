package ru.subtrack.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.model.DeepLinks
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.ui.common.ObserveAsEvents
import ru.subtrack.app.ui.navigation.Dashboard
import ru.subtrack.app.ui.navigation.SubTrackNavHost
import ru.subtrack.app.ui.navigation.SubscriptionDetails
import ru.subtrack.app.ui.theme.FormaTheme
import ru.subtrack.app.ui.theme.SubTrackTheme

@Composable
fun SubTrackApp(
    appContainer: AppContainer,
    themeMode: ThemeMode,
    deepLinkIntents: Flow<Intent>,
) {
    SubTrackTheme(themeMode = themeMode) {
        val navController = rememberNavController()
        val dashboardSnackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()

        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { /* Permission status is re-checked on Settings resume and notification dispatch */ }

        ObserveAsEvents(deepLinkIntents) { intent ->
            val data = intent.data
            val subscriptionId = data
                ?.takeIf { it.scheme == DeepLinks.SCHEME && it.host == "subscription" }
                ?.pathSegments
                ?.firstOrNull()
                ?.takeIf { it.isNotBlank() }

            if (subscriptionId != null) {
                navController.navigate(SubscriptionDetails(subscriptionId)) {
                    popUpTo<Dashboard> { inclusive = false }
                    launchSingleTop = true
                }
            } else if (data != null) {
                navController.handleDeepLink(Intent(intent).apply { flags = 0 })
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = FormaTheme.colors.bg,
        ) {
            SubTrackNavHost(
                appContainer = appContainer,
                navController = navController,
                dashboardSnackbarHostState = dashboardSnackbarHostState,
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onNewSubscriptionSaved = { savedSubscription ->
                    coroutineScope.launch {
                        dashboardSnackbarHostState.currentSnackbarData?.dismiss()
                        val result = dashboardSnackbarHostState.showSnackbar(
                            message = "Подписка сохранена",
                            actionLabel = "В календарь",
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            val settings = appContainer.settingsRepository.getCurrent()
                            val opened = appContainer.externalAppLauncher.addToCalendar(
                                subscription = savedSubscription,
                                reminderHour = settings.reminderHour,
                                reminderMinute = settings.reminderMinute,
                            )
                            if (!opened) {
                                dashboardSnackbarHostState.showSnackbar(
                                    message = "Не найдено приложение календаря",
                                    duration = SnackbarDuration.Short,
                                )
                            }
                        }
                    }
                },
            )
        }
    }
}
